package com.music.hellomusic.data.stats

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.music.hellomusic.data.Http
import com.music.hellomusic.data.YtMusicRepository
import com.music.hellomusic.data.canvas.SpotifyToken
import com.music.hellomusic.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

data class ImportedPlay(
    val dedupeKey: String,
    val source: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkUrl: String?,
    val durationMs: Long,
    val playedAtMs: Long,
    val monthKey: String,
    val accountKey: String,
)

data class SpotifyTopItem(
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
    val timeRangeLabel: String,
)

data class ImportedHistoryState(
    val importing: Boolean = false,
    val ytmCount: Int = 0,
    val spotifyTopTrack: SpotifyTopItem? = null,
    val spotifyTopArtist: SpotifyTopItem? = null,
    val spotifyRecentCount: Int = 0,
    val firstSeenMs: Long? = null,
    val error: String? = null,
    val revision: Long = 0L,
)

private class ImportedHistoryDb(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS imported_plays (
                dedupe_key TEXT PRIMARY KEY,
                source TEXT NOT NULL,
                track_id TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT,
                artwork_url TEXT,
                duration_ms INTEGER NOT NULL,
                played_at_ms INTEGER NOT NULL,
                month_key TEXT NOT NULL,
                account_key TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_imported_month ON imported_plays(month_key)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_imported_account ON imported_plays(account_key)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS imported_plays")
        onCreate(db)
    }

    companion object {
        private const val DB_NAME = "hello_music_imported_history.db"
        private const val DB_VERSION = 1
    }
}

/**
 * Stores imported YouTube Music & Spotify listening history in local SQLite,
 * deduplicates against existing plays, and merges cleanly into [ListeningStats].
 * Cleared completely on sign-out.
 */
object ImportedHistoryStore {

    private var dbHelper: ImportedHistoryDb? = null
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _state = MutableStateFlow(ImportedHistoryState())
    val state: StateFlow<ImportedHistoryState> = _state.asStateFlow()

    @Volatile
    private var cachedMonths: Set<YearMonth> = emptySet()

    @Volatile
    private var cachedFirstSeenMs: Long? = null

    fun init(context: Context) {
        if (dbHelper == null) {
            dbHelper = ImportedHistoryDb(context.applicationContext)
            refreshMetadataFromDb()
        }
    }

    fun months(): List<YearMonth> = cachedMonths.sorted()

    fun firstSeenMs(): Long? = cachedFirstSeenMs

    private fun refreshMetadataFromDb() {
        val db = dbHelper?.readableDatabase ?: return
        val months = HashSet<YearMonth>()
        var minMs: Long? = null
        var count = 0
        db.rawQuery("SELECT month_key, MIN(played_at_ms), COUNT(*) FROM imported_plays GROUP BY month_key", null).use { c ->
            while (c.moveToNext()) {
                val m = runCatching { YearMonth.parse(c.getString(0)) }.getOrNull()
                if (m != null) months += m
                val ts = if (!c.isNull(1)) c.getLong(1) else null
                if (ts != null && ts > 0 && (minMs == null || ts < minMs)) minMs = ts
                count += c.getInt(2)
            }
        }
        cachedMonths = months
        cachedFirstSeenMs = minMs
        _state.value = _state.value.copy(
            ytmCount = count,
            firstSeenMs = minMs,
            revision = _state.value.revision + 1L,
        )
    }

    /**
     * Imports real YouTube Music watch/listening history using the active authenticated
     * session ([YtMusicRepository.history]) and stores deduplicated plays locally.
     */
    suspend fun refreshYtmHistory(accountKey: String) = withContext(Dispatchers.IO) {
        if (accountKey.isBlank()) return@withContext
        mutex.withLock {
            _state.value = _state.value.copy(importing = true, error = null)
            try {
                YtMusicRepository.invalidateHistoryCache()
                val result = YtMusicRepository.history()
                val songs = result.getOrElse { err ->
                    _state.value = _state.value.copy(
                        importing = false,
                        error = err.message ?: "History import failed",
                    )
                    return@withLock
                }
                val db = dbHelper?.writableDatabase ?: return@withLock
                val now = System.currentTimeMillis()
                val zone = ZoneId.systemDefault()
                val at = Instant.ofEpochMilli(now).atZone(zone)
                val dayKey = "%04d-%02d-%02d".format(Locale.ROOT, at.year, at.monthValue, at.dayOfMonth)
                val monthKey = "%04d-%02d".format(Locale.ROOT, at.year, at.monthValue)

                db.beginTransaction()
                try {
                    songs.forEachIndexed { idx, song ->
                        if (song.videoId.isBlank()) return@forEachIndexed
                        val durationMs = parseDurationTextMs(song.durationText)
                        val dedupe = song.feedbackToken?.takeIf { it.isNotBlank() }
                            ?.let { "ytm:$accountKey:$it" }
                            ?: "ytm:$accountKey:${song.videoId}:$dayKey"
                        val cv = ContentValues().apply {
                            put("dedupe_key", dedupe)
                            put("source", "ytm")
                            put("track_id", song.videoId)
                            put("title", song.title)
                            put("artist", song.artist)
                            put("album", song.albumName)
                            put("artwork_url", song.thumbnailUrl)
                            put("duration_ms", durationMs)
                            put("played_at_ms", now - idx * 1000L)
                            put("month_key", monthKey)
                            put("account_key", accountKey)
                        }
                        db.insertWithOnConflict("imported_plays", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                refreshMetadataFromDb()
                ListeningStats.invalidateImported()
                _state.value = _state.value.copy(importing = false, error = null)
            } catch (t: Throwable) {
                _state.value = _state.value.copy(importing = false, error = t.message)
            }
        }
    }

    /**
     * Fetches Spotify recently-played (up to 50) & top tracks/artists when Spotify is connected.
     * Uses Spotify Web API endpoints (`user-read-recently-played`, `user-top-read`).
     */
    suspend fun refreshSpotifyHistory() = withContext(Dispatchers.IO) {
        if (AppSettings.spotifySpdcToken.value.isBlank()) {
            _state.value = _state.value.copy(spotifyTopTrack = null, spotifyTopArtist = null, spotifyRecentCount = 0)
            return@withContext
        }
        val token = SpotifyToken.accessToken() ?: return@withContext
        val recentCount = runCatching {
            val req = Request.Builder()
                .url("https://api.spotify.com/v1/me/player/recently-played?limit=50")
                .header("Authorization", "Bearer $token")
                .build()
            Http.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use 0
                val root = json.parseToJsonElement(resp.body.string()).jsonObject
                root["items"]?.jsonArray?.size ?: 0
            }
        }.getOrDefault(0)

        val topTrack = fetchSpotifyTop(token, type = "tracks", timeRange = "medium_term")
            ?: fetchSpotifyTop(token, type = "tracks", timeRange = "long_term")
        val topArtist = fetchSpotifyTop(token, type = "artists", timeRange = "medium_term")
            ?: fetchSpotifyTop(token, type = "artists", timeRange = "long_term")

        _state.value = _state.value.copy(
            spotifyTopTrack = topTrack,
            spotifyTopArtist = topArtist,
            spotifyRecentCount = recentCount,
            revision = _state.value.revision + 1L,
        )
    }

    private fun fetchSpotifyTop(token: String, type: String, timeRange: String): SpotifyTopItem? {
        return runCatching {
            val req = Request.Builder()
                .url("https://api.spotify.com/v1/me/top/$type?time_range=$timeRange&limit=1")
                .header("Authorization", "Bearer $token")
                .build()
            Http.client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = json.parseToJsonElement(resp.body.string()).jsonObject
                val first = root["items"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
                val title = first["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
                val subtitle = if (type == "tracks") {
                    first["artists"]?.jsonArray?.joinToString(", ") {
                        it.jsonObject["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    }?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
                val artworkUrl = if (type == "tracks") {
                    first["album"]?.jsonObject?.get("images")?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                } else {
                    first["images"]?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
                }
                val rangeLabel = when (timeRange) {
                    "short_term" -> "Last 4 weeks"
                    "long_term" -> "All time"
                    else -> "Last 6 months"
                }
                SpotifyTopItem(title = title, subtitle = subtitle, artworkUrl = artworkUrl, timeRangeLabel = rangeLabel)
            }
        }.getOrNull()
    }

    /**
     * Builds a [StoredBucket] for [month] from imported plays, skipping any track IDs
     * already present in [localTrackIds] so in-app plays and imported history are never
     * double-counted.
     */
    internal fun bucketForMonth(month: YearMonth, localTrackIds: Set<String>): StoredBucket? {
        val db = dbHelper?.readableDatabase ?: return null
        val monthStr = month.toString()
        val tracks = HashMap<String, TrackEntry>()
        val artists = HashMap<String, NameEntry>()
        val albums = HashMap<String, NameEntry>()
        val hours = MutableList(24) { 0L }
        val days = HashMap<Int, Long>()
        val zone = ZoneId.systemDefault()

        db.rawQuery(
            "SELECT track_id, title, artist, album, artwork_url, duration_ms, played_at_ms FROM imported_plays WHERE month_key = ?",
            arrayOf(monthStr),
        ).use { c ->
            while (c.moveToNext()) {
                val trackId = c.getString(0) ?: continue
                if (trackId in localTrackIds) continue
                val title = c.getString(1) ?: ""
                val artist = c.getString(2) ?: ""
                val album = if (!c.isNull(3)) c.getString(3) else null
                val art = if (!c.isNull(4)) c.getString(4) else null
                val durationMs = c.getLong(5).coerceAtLeast(0L)
                val playedAtMs = c.getLong(6)

                val at = Instant.ofEpochMilli(playedAtMs).atZone(zone)
                val dayKey = "%04d-%02d-%02d".format(Locale.ROOT, at.year, at.monthValue, at.dayOfMonth)
                hours[at.hour] = hours[at.hour] + durationMs
                days[at.dayOfMonth] = (days[at.dayOfMonth] ?: 0L) + durationMs

                val te = tracks.getOrPut(trackId) {
                    TrackEntry(id = trackId, title = title, artist = artist, album = album, art = art)
                }
                te.ms += durationMs
                te.plays += 1
                val td = te.days.getOrPut(dayKey) { DayStats() }
                td.ms += durationMs
                td.plays += 1

                if (artist.isNotBlank()) {
                    val ae = artists.getOrPut(artist) { NameEntry(name = artist, art = art) }
                    ae.ms += durationMs
                    ae.plays += 1
                    val ad = ae.days.getOrPut(dayKey) { DayStats() }
                    ad.ms += durationMs
                    ad.plays += 1
                }
                if (!album.isNullOrBlank()) {
                    val alKey = "$album|$artist"
                    val ale = albums.getOrPut(alKey) { NameEntry(name = album, sub = artist.takeIf { it.isNotBlank() }, art = art) }
                    ale.ms += durationMs
                    ale.plays += 1
                    val ald = ale.days.getOrPut(dayKey) { DayStats() }
                    ald.ms += durationMs
                    ald.plays += 1
                }
            }
        }
        if (tracks.isEmpty()) return null
        return StoredBucket(
            month = monthStr,
            tracks = tracks.values.toList(),
            artists = artists.values.toList(),
            albums = albums.values.toList(),
            hours = hours,
            days = days,
        )
    }

    /** Clears all imported history on sign-out. */
    fun clear() {
        runCatching {
            dbHelper?.writableDatabase?.delete("imported_plays", null, null)
        }
        cachedMonths = emptySet()
        cachedFirstSeenMs = null
        _state.value = ImportedHistoryState(revision = _state.value.revision + 1L)
        ListeningStats.invalidateImported()
    }

    private fun parseDurationTextMs(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val parts = text.trim().split(':').mapNotNull { it.toLongOrNull() }
        if (parts.isEmpty()) return 0L
        var totalSec = 0L
        for (p in parts) totalSec = totalSec * 60L + p
        return totalSec.coerceAtLeast(0L) * 1000L
    }
}
