package com.music.hellomusic.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.hellomusic.data.OFFICIAL_CREDIT_UNAVAILABLE
import com.music.hellomusic.data.OFFICIAL_RELEASE_DATE_UNAVAILABLE
import com.music.hellomusic.data.OfficialSongMetadata
import com.music.hellomusic.data.SongInfoRepository
import com.music.hellomusic.data.compactCount
import com.music.hellomusic.data.model.Song
import com.music.hellomusic.ui.haptics.Haptic
import com.music.hellomusic.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState

/**
 * Premium OTT-style Song Information drawer opened directly from Now Playing.
 */
@Composable
internal fun OfficialSongInfoSheet(
    song: Song,
    hazeState: HazeState,
    onDismiss: () -> Unit,
) {
    PlayerDrawer(
        hazeState = hazeState,
        title = "Song Information",
        onDismiss = onDismiss,
        lightFrost = true,
    ) {
        OfficialSongInfoContent(song = song, lightFrost = true)
    }
}

/**
 * Reusable OTT-style verified 15-field Official Song Information content.
 * Shared between Now Playing's [OfficialSongInfoSheet] and the track menu's [SongInfoDialog].
 */
@Composable
fun OfficialSongInfoContent(
    song: Song,
    modifier: Modifier = Modifier,
    lightFrost: Boolean = false,
) {
    val primaryInk = if (lightFrost) Color(0xFF141416) else Color.White
    val secondaryInk = primaryInk.copy(alpha = if (lightFrost) 0.58f else 0.55f)
    val rowIconColor = if (lightFrost) Color(0xFF141416) else Color.White.copy(alpha = 0.88f)
    var refreshCount by remember(song.videoId) { mutableIntStateOf(0) }
    var metadata by remember(song.videoId) { mutableStateOf(SongInfoRepository.peekOfficial(song)) }
    var loading by remember(song.videoId) { mutableStateOf(metadata == null) }
    var fullCreditsExpanded by remember(song.videoId) { mutableStateOf(false) }

    LaunchedEffect(song.videoId, song.albumName, refreshCount) {
        val force = refreshCount > 0
        if (!force) {
            val cached = SongInfoRepository.peekOfficial(song)
            if (cached != null) {
                metadata = cached
                loading = false
                return@LaunchedEffect
            }
        }
        loading = true
        metadata = runCatching { SongInfoRepository.loadOfficial(song, forceRefresh = force) }
            .getOrElse {
                OfficialSongMetadata(
                    trackId = song.videoId,
                    title = song.title,
                    albumOrMovie = song.albumName,
                    failed = true,
                )
            }
        loading = false
    }

    val info = metadata
    val displayTitle = info?.title?.takeIf(String::isNotBlank) ?: song.title
    val sourceCount = info?.sources?.size ?: 0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header strip: title, verified badge, refresh button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    color = primaryInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (sourceCount > 0) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (lightFrost) Color.Black.copy(alpha = 0.06f)
                                    else Color(0xFF10B981).copy(alpha = 0.2f),
                                )
                                .border(
                                    0.75.dp,
                                    if (lightFrost) Color.Black.copy(alpha = 0.10f)
                                    else Color(0xFF34D399).copy(alpha = 0.35f),
                                    CircleShape,
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = if (lightFrost) Color(0xFF141416) else Color(0xFF6EE7B7),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Officially Verified",
                                color = if (lightFrost) Color(0xFF141416) else Color(0xFFA7F3D0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else if (loading) {
                        Text(
                            text = "Verifying official sources…",
                            color = secondaryInk,
                            fontSize = 11.5.sp,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (lightFrost) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.1f))
                    .clickable(enabled = !loading) { refreshCount++ },
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        color = rowIconColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh song information",
                        tint = rowIconColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Section 1: SONG INFORMATION
        InfoSectionHeader("SONG INFORMATION", lightFrost = lightFrost)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OttMetaRow(
                icon = Icons.Rounded.MusicNote,
                label = "Song",
                value = displayTitle,
                loading = false,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.CalendarMonth,
                label = "Release Date",
                value = info?.formattedReleaseDate,
                fallback = OFFICIAL_RELEASE_DATE_UNAVAILABLE,
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Movie,
                label = "Movie / Album",
                value = info?.albumOrMovie ?: song.albumName,
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Language,
                label = "Language",
                value = info?.language,
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
        }

        // Section 2: ARTISTS & CREDITS
        InfoSectionHeader("ARTISTS & CREDITS", lightFrost = lightFrost)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OttMetaRow(
                icon = Icons.Rounded.Mic,
                label = "Singers / Vocalists",
                value = info?.singers?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.MusicNote,
                label = "Music Composer",
                value = info?.composers?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Star,
                label = "Music Director",
                value = info?.musicDirectors?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Create,
                label = "Lyricist",
                value = info?.lyricists?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Tune,
                label = "Music Producer",
                value = info?.musicProducers?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Groups,
                label = "Featuring Artists",
                value = info?.featuringArtists?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
        }

        // Section 3: ADDITIONAL DETAILS
        InfoSectionHeader("ADDITIONAL DETAILS", lightFrost = lightFrost)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OttMetaRow(
                icon = Icons.Rounded.Business,
                label = "Record Label",
                value = info?.recordLabel,
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Movie,
                label = "Production House",
                value = info?.productionHouse,
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Style,
                label = "Genre",
                value = info?.genre,
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
            OttMetaRow(
                icon = Icons.Rounded.Schedule,
                label = "Duration",
                value = info?.formattedDuration ?: song.durationText?.takeIf(String::isNotBlank),
                loading = loading && info == null,
                lightFrost = lightFrost,
            )
        }

        // Section 4: EXPANDABLE FULL CREDITS & VERIFIED SOURCES (flat on glass, no outer rectangle)
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .height(1.dp)
                    .background(if (lightFrost) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.10f)),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { fullCreditsExpanded = !fullCreditsExpanded }
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = rowIconColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Full Credits",
                    color = primaryInk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "$sourceCount ${if (sourceCount == 1) "source" else "sources"}",
                    color = secondaryInk,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (fullCreditsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = rowIconColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            AnimatedVisibility(
                visible = fullCreditsExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    OttMetaRow(
                        icon = Icons.Rounded.Memory,
                        label = "Arranger / Programmer",
                        value = info?.arrangersProgrammers?.takeIf { it.isNotEmpty() }?.joinToString(", "),
                        loading = loading && info == null,
                        lightFrost = lightFrost,
                    )
                    OttMetaRow(
                        icon = Icons.Rounded.Style,
                        label = "Release Version",
                        value = info?.releaseVersion ?: "Original",
                        loading = false,
                        lightFrost = lightFrost,
                    )
                    OttMetaRow(
                        icon = Icons.Rounded.Verified,
                        label = "ISRC",
                        value = info?.isrc,
                        loading = loading && info == null,
                        lightFrost = lightFrost,
                    )
                    if (info != null && (!info.views.isNullOrBlank() || !info.likes.isNullOrBlank())) {
                        val stats = listOfNotNull(
                            info.views?.let { "${compactCount(it)} views" },
                            info.likes?.let { "$it likes" },
                            info.comments?.let { "$it comments" },
                        ).joinToString(" • ")
                        if (stats.isNotBlank()) {
                            OttMetaRow(
                                icon = Icons.Rounded.Info,
                                label = "Track Stats",
                                value = stats,
                                loading = false,
                                lightFrost = lightFrost,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "OFFICIAL VERIFICATION SOURCES",
                            color = secondaryInk,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                        val sources = info?.sources.orEmpty()
                        if (sources.isNotEmpty()) {
                            sources.forEach { src ->
                                Text(
                                    text = "• ${src.name}",
                                    color = primaryInk.copy(alpha = 0.84f),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        } else {
                            Text(
                                text = if (loading) {
                                    "Checking official catalogs and distribution credits…"
                                } else {
                                    "No external official catalog sources verified yet."
                                },
                                color = secondaryInk,
                                fontSize = 12.sp,
                                fontStyle = FontStyle.Italic,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoSectionHeader(title: String, lightFrost: Boolean = false) {
    Text(
        text = title,
        color = if (lightFrost) Color(0xFF141416).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.58f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun OttMetaRow(
    icon: ImageVector,
    label: String,
    value: String?,
    loading: Boolean,
    fallback: String = OFFICIAL_CREDIT_UNAVAILABLE,
    lightFrost: Boolean = false,
) {
    val primaryInk = if (lightFrost) Color(0xFF141416) else Color.White
    val iconColor = if (lightFrost) Color(0xFF141416) else Color.White.copy(alpha = 0.88f)
    val available = !value.isNullOrBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .padding(top = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(19.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = label.uppercase(),
                color = primaryInk.copy(alpha = if (lightFrost) 0.54f else 0.55f),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
            )
            Spacer(Modifier.height(2.dp))
            if (loading) {
                CircularProgressIndicator(
                    color = primaryInk.copy(alpha = 0.5f),
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                Text(
                    text = if (available) value else fallback,
                    color = if (available) {
                        primaryInk.copy(alpha = 0.95f)
                    } else {
                        primaryInk.copy(alpha = if (lightFrost) 0.44f else 0.45f)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = if (available) FontWeight.Medium else FontWeight.Normal,
                        fontStyle = if (available) FontStyle.Normal else FontStyle.Italic,
                    ),
                )
            }
        }
    }
}
