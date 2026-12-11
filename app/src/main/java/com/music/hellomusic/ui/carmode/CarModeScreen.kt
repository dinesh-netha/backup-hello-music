package com.music.hellomusic.ui.carmode

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.hellomusic.data.model.LibraryPage
import com.music.hellomusic.data.model.PLAYER_ART_PX
import com.music.hellomusic.data.model.Song
import com.music.hellomusic.data.model.UiState
import com.music.hellomusic.data.model.UserPlaylist
import com.music.hellomusic.data.model.artworkAt
import com.music.hellomusic.playback.PlaybackPosition
import com.music.hellomusic.ui.components.rememberRemoteArtworkUrl
import com.music.hellomusic.ui.player.MeshGradientBackground
import com.music.hellomusic.ui.player.MeshPalette
import com.music.hellomusic.ui.player.rememberArtworkColors
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Date

// ---- What Car Mode is handed --------------------------------------------------------------

/** The player's state, read from the same [com.music.hellomusic.playback.PlayerState] the phone player draws. */
@Immutable
data class CarPlayback(
    val song: Song?,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    /** The live playhead; read inside Car Mode's own progress row only. */
    val position: PlaybackPosition,
    val durationMs: Long,
    val queue: List<Song>,
    val queueIndex: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    /** A Media3 repeat mode. */
    val repeatMode: Int,
    val shuffle: Boolean,
    val autoplay: Boolean,
    /** Whether the like button can do anything for this track. */
    val canLike: Boolean,
    val liked: Boolean,
)

/** Every command goes through the same controller calls the phone player uses. */
@Stable
class CarControls(
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekFraction: (Float) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onToggleAutoplay: () -> Unit,
    val onToggleLike: () -> Unit,
    val onJumpTo: (Int) -> Unit,
    /** Plays [songs] from [index], with [title] as where it was played from. */
    val onPlaySongs: (songs: List<Song>, index: Int, title: String) -> Unit,
)

/** The account's music, from the same view model the Library tab reads. */
@Stable
class CarLibrary(
    val signedIn: Boolean,
    val history: UiState<List<Song>>,
    val onLoadHistory: () -> Unit,
    val library: UiState<LibraryPage>,
    val onLoadLibrary: () -> Unit,
    val playlists: List<UserPlaylist>,
    val playlistsLoading: Boolean,
    val onLoadPlaylists: () -> Unit,
    val loadPlaylist: (UserPlaylist, (Result<List<Song>>) -> Unit) -> Unit,
)

// ---- Colours ------------------------------------------------------------------------------

@Immutable
private data class CarColors(
    val dark: Boolean,
    val fg: Color,
    val fg2: Color,
    val fg3: Color,
    val glass: Color,
    val glassHigh: Color,
    val accent: Color,
    val activeFill: Color,
    val activeContent: Color,
    val track: Color,
)

private fun carColors(dark: Boolean) = if (dark) {
    CarColors(
        dark = true,
        fg = Color.White,
        fg2 = Color.White.copy(alpha = 0.72f),
        fg3 = Color.White.copy(alpha = 0.5f),
        glass = Color.Black.copy(alpha = 0.30f),
        glassHigh = Color.White.copy(alpha = 0.16f),
        accent = Color(0xFF64C8FF),
        activeFill = Color.White,
        activeContent = Color(0xFF111111),
        track = Color.White.copy(alpha = 0.24f),
    )
} else {
    CarColors(
        dark = false,
        fg = Color(0xFF101010),
        fg2 = Color(0xFF101010).copy(alpha = 0.70f),
        fg3 = Color(0xFF101010).copy(alpha = 0.5f),
        glass = Color.White.copy(alpha = 0.55f),
        glassHigh = Color.White.copy(alpha = 0.75f),
        accent = Color(0xFF0A63D6),
        activeFill = Color(0xFF101010),
        activeContent = Color.White,
        track = Color(0xFF101010).copy(alpha = 0.18f),
    )
}

private val LocalCarColors = staticCompositionLocalOf { carColors(dark = true) }

/** The places the sidebar goes. */
private enum class CarScreen { HOME, LIBRARY, NOW_PLAYING, FAVORITES, PLAYLISTS, QUEUE }

private val SidebarScreens = listOf(
    CarScreen.HOME,
    CarScreen.LIBRARY,
    CarScreen.NOW_PLAYING,
    CarScreen.FAVORITES,
    CarScreen.PLAYLISTS,
)

private fun CarScreen.label() = when (this) {
    CarScreen.HOME -> "Home"
    CarScreen.LIBRARY -> "Library"
    CarScreen.NOW_PLAYING -> "Now Playing"
    CarScreen.FAVORITES -> "Favorites"
    CarScreen.PLAYLISTS -> "Playlists"
    CarScreen.QUEUE -> "Playing Next"
}

private fun CarScreen.icon(): ImageVector = when (this) {
    CarScreen.HOME -> Icons.Rounded.Home
    CarScreen.LIBRARY -> Icons.Rounded.LibraryMusic
    CarScreen.NOW_PLAYING -> Icons.Rounded.PlayCircle
    CarScreen.FAVORITES -> Icons.Rounded.Star
    CarScreen.PLAYLISTS -> Icons.AutoMirrored.Rounded.PlaylistPlay
    CarScreen.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
}

// ---- The screen ---------------------------------------------------------------------------

/**
 * Hello Music's Car Mode: a CarPlay-style layout over the player's own
 * animated artwork mesh, driving the one playback session the phone player
 * drives — no second player, nothing restarted on the way in or out.
 */
@Composable
fun CarModeScreen(
    playback: CarPlayback,
    controls: CarControls,
    library: CarLibrary,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = remember(dark) { carColors(dark) }

    val chosenMotion by CarModeSettings.motion.collectAsStateWithLifecycle()
    val parked by CarModeSettings.parked.collectAsStateWithLifecycle()
    val lowPower = remember { isLowPowerDevice(context) }
    val motion = CarModeSettings.effectiveMotion(chosenMotion, parked, lowPower)

    val history = remember { mutableStateListOf<CarScreen>() }
    var screen by remember { mutableStateOf(CarScreen.NOW_PLAYING) }
    var openPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    fun go(to: CarScreen) {
        openPlaylist = null
        if (to == screen) return
        history.add(screen)
        if (history.size > 12) history.removeAt(0)
        screen = to
    }
    fun back() {
        when {
            showSettings -> showSettings = false
            openPlaylist != null -> openPlaylist = null
            history.isNotEmpty() -> screen = history.removeAt(history.lastIndex)
            screen != CarScreen.NOW_PLAYING -> screen = CarScreen.NOW_PLAYING
            else -> onExit()
        }
    }
    BackHandler { back() }

    // Keep the display on for as long as Car Mode is up, as a head unit would.
    val view = LocalView.current
    DisposableEffect(view) {
        val before = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalCarColors provides colors) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(if (dark) Color.Black else Color.White)
                // Swallows taps so nothing under Car Mode can be reached through it.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            CarBackground(song = playback.song, motion = motion, dark = dark)

            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                val portrait = maxWidth < maxHeight
                val compact = (if (portrait) maxWidth else maxHeight) < 420.dp
                val content: @Composable (Modifier) -> Unit = { contentModifier ->
                    AnimatedContent(
                        targetState = screen to openPlaylist,
                        transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(140)) },
                        modifier = contentModifier,
                        label = "carScreen",
                    ) { (shown, playlist) ->
                        when {
                            playlist != null -> PlaylistSongs(playlist, library, controls, playback, ::back)
                            shown == CarScreen.NOW_PLAYING -> NowPlayingPane(
                                playback = playback,
                                controls = controls,
                                portrait = portrait,
                                compact = compact,
                                onBack = ::back,
                                onUpNext = { go(CarScreen.QUEUE) },
                            )
                            shown == CarScreen.QUEUE -> QueuePane(playback, controls, ::back)
                            shown == CarScreen.HOME -> HomePane(playback, library, controls, ::back)
                            shown == CarScreen.LIBRARY -> LibraryPane(playback, library, controls, ::back)
                            shown == CarScreen.FAVORITES -> FavoritesPane(playback, library, controls, ::back)
                            shown == CarScreen.PLAYLISTS -> PlaylistsPane(library, ::back) { openPlaylist = it }
                        }
                    }
                }
                val sidebar: @Composable (Boolean) -> Unit = { vertical ->
                    CarSidebar(
                        vertical = vertical,
                        selected = if (screen == CarScreen.QUEUE) CarScreen.NOW_PLAYING else screen,
                        onSelect = ::go,
                        onSettings = { showSettings = true },
                        onExit = onExit,
                    )
                }
                if (portrait) {
                    Column(Modifier.fillMaxSize()) {
                        content(Modifier.weight(1f).fillMaxWidth())
                        sidebar(false)
                    }
                } else {
                    Row(Modifier.fillMaxSize()) {
                        sidebar(true)
                        content(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            if (showSettings) {
                CarSettingsPanel(
                    chosen = chosenMotion,
                    shown = motion,
                    parked = parked,
                    lowPower = lowPower,
                    onDismiss = { showSettings = false },
                    onExit = onExit,
                )
            }
        }
    }
}

private fun isLowPowerDevice(context: Context): Boolean {
    val activityManager = context.getSystemService(ActivityManager::class.java)
    return activityManager?.isLowRamDevice == true || Runtime.getRuntime().availableProcessors() <= 4
}

// ---- Backdrop -----------------------------------------------------------------------------

/** What [rememberArtworkColors] answers before an artwork's palette is ready. */
private val PendingPalette = MeshPalette(
    listOf(Color(0xFF3A1C71), Color(0xFFD76D77), Color(0xFF2B5876), Color(0xFFFFAF7B)),
)

/**
 * The player's own animated mesh ([MeshGradientBackground] with the palette
 * [rememberArtworkColors] takes from the cover), driven harder or softer by [motion].
 *
 * The last real palette is held while the next cover's is worked out, so a
 * skip crossfades straight from one song's colours to the next instead of
 * passing through the stock gradient on the way.
 */
@Composable
private fun CarBackground(song: Song?, motion: CarBackgroundMotion, dark: Boolean) {
    val art = rememberRemoteArtworkUrl(song)
    val extracted = rememberArtworkColors(art)
    var shown by remember { mutableStateOf<MeshPalette?>(null) }
    LaunchedEffect(extracted, art) {
        if (art == null) shown = null else if (extracted != PendingPalette) shown = extracted
    }
    MeshGradientBackground(
        palette = shown ?: extracted,
        trackKey = song?.videoId,
        continuous = motion != CarBackgroundMotion.STATIC,
        driftMillis = if (motion == CarBackgroundMotion.SUBTLE) 32_000 else 9_000,
        paused = motion == CarBackgroundMotion.STATIC,
        colorFadeMillis = 1_400,
        modifier = Modifier.fillMaxSize(),
    )
    // Light appearance: the same colours, lifted so dark text reads on them.
    if (!dark) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.46f)))
}

// ---- Sidebar ------------------------------------------------------------------------------

@Composable
private fun CarSidebar(
    vertical: Boolean,
    selected: CarScreen,
    onSelect: (CarScreen) -> Unit,
    onSettings: () -> Unit,
    onExit: () -> Unit,
) {
    val c = LocalCarColors.current
    val items: @Composable () -> Unit = {
        SidebarScreens.forEach { item ->
            SidebarButton(
                icon = item.icon(),
                label = item.label(),
                selected = item == selected,
                onClick = { onSelect(item) },
            )
        }
    }
    if (vertical) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .width(88.dp)
                .background(c.glass)
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusBlock()
            Spacer(Modifier.height(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { items() }
            SidebarButton(Icons.Rounded.Tune, "Car Mode settings", selected = false, onClick = onSettings)
            Spacer(Modifier.height(6.dp))
            SidebarButton(Icons.Rounded.Close, "Exit Car Mode", selected = false, onClick = onExit)
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.glass)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            StatusBlock()
            items()
            SidebarButton(Icons.Rounded.Tune, "Car Mode settings", selected = false, onClick = onSettings)
            SidebarButton(Icons.Rounded.Close, "Exit Car Mode", selected = false, onClick = onExit)
        }
    }
}

@Composable
private fun SidebarButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalCarColors.current
    PressScale(
        onClick = onClick,
        label = label,
        modifier = Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) c.glassHigh else Color.Transparent),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) c.fg else c.fg2, modifier = Modifier.size(32.dp))
    }
}

/** The time and what the phone is connected through. Both are read from the system, never assumed. */
@Composable
private fun StatusBlock() {
    val c = LocalCarColors.current
    val context = LocalContext.current
    val now by produceState(initialValue = Date()) {
        while (true) {
            value = Date()
            val calendar = Calendar.getInstance()
            delay((60 - calendar.get(Calendar.SECOND)) * 1_000L + 50)
        }
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val time = remember(now, pattern) { DateFormat.format(pattern, now).toString() }
    val network = rememberNetworkKind()
    val bluetooth by VehicleConnection.device.collectAsStateWithLifecycle()

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(time, color = c.fg, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val (netIcon, netLabel) = when (network) {
                NetworkKind.WIFI -> Icons.Rounded.Wifi to "Wi-Fi"
                NetworkKind.CELLULAR -> Icons.Rounded.SignalCellularAlt to "Mobile data"
                NetworkKind.OTHER -> Icons.Rounded.Wifi to "Online"
                NetworkKind.OFFLINE -> Icons.Rounded.CloudOff to "Offline"
            }
            Icon(
                netIcon,
                contentDescription = netLabel,
                tint = if (network == NetworkKind.OFFLINE) Color(0xFFFF6B5E) else c.fg2,
                modifier = Modifier.size(16.dp),
            )
            bluetooth?.let { device ->
                Icon(
                    if (device.isVehicle) Icons.Rounded.DirectionsCar else Icons.Rounded.BluetoothConnected,
                    contentDescription = "Connected to ${device.name}",
                    tint = c.fg2,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private enum class NetworkKind { WIFI, CELLULAR, OTHER, OFFLINE }

@Composable
private fun rememberNetworkKind(): NetworkKind {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(ConnectivityManager::class.java) }
    fun read(): NetworkKind {
        val caps = manager?.getNetworkCapabilities(manager.activeNetwork) ?: return NetworkKind.OFFLINE
        return when {
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkKind.OFFLINE
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR
            else -> NetworkKind.OTHER
        }
    }
    var kind by remember { mutableStateOf(read()) }
    DisposableEffect(manager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { kind = read() }
            override fun onLost(network: Network) { kind = read() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { kind = read() }
        }
        val registered = runCatching { manager?.registerDefaultNetworkCallback(callback) }.isSuccess
        onDispose { if (registered) runCatching { manager?.unregisterNetworkCallback(callback) } }
    }
    return kind
}

// ---- Now Playing --------------------------------------------------------------------------

@Composable
private fun NowPlayingPane(
    playback: CarPlayback,
    controls: CarControls,
    portrait: Boolean,
    compact: Boolean,
    onBack: () -> Unit,
    onUpNext: () -> Unit,
) {
    val song = playback.song
    val hPad = if (compact) 16.dp else 28.dp
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = hPad, vertical = if (compact) 8.dp else 16.dp),
    ) {
        TopBar(onBack = onBack, trailing = "Up Next", onTrailing = onUpNext)
        if (song == null) {
            Message("Nothing is playing. Pick something from Home, Library, Favorites or Playlists.")
            return@Column
        }
        if (portrait) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                CarArtwork(song, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
            }
            Credits(song, center = true, compact = compact)
            Spacer(Modifier.height(10.dp))
            Transport(playback, controls, compact)
        } else {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = if (compact) 4.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Credits(song, center = true, compact = compact)
                    Spacer(Modifier.height(if (compact) 10.dp else 22.dp))
                    Transport(playback, controls, compact)
                }
                Spacer(Modifier.width(if (compact) 16.dp else 32.dp))
                BoxWithConstraints(Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val side = minOf(maxHeight, 560.dp)
                    CarArtwork(song, Modifier.size(side))
                }
            }
        }
        CarProgress(
            position = playback.position,
            durationMs = playback.durationMs,
            isPlaying = playback.isPlaying,
            songKey = song.videoId,
            onSeek = controls.onSeekFraction,
        )
        Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
        ToggleRow(playback, controls, compact)
    }
}

@Composable
private fun TopBar(onBack: () -> Unit, trailing: String?, onTrailing: () -> Unit, title: String? = null) {
    val c = LocalCarColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A round back button, as CarPlay's current Now Playing has.
        PressScale(
            onClick = onBack,
            label = "Back",
            modifier = Modifier.size(52.dp).clip(CircleShape),
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.glassHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBackIos,
                    contentDescription = null,
                    tint = c.fg,
                    modifier = Modifier.size(20.dp).padding(start = 5.dp),
                )
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            if (title != null) {
                Text(
                    title,
                    color = c.fg,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            PressScale(
                onClick = onTrailing,
                label = trailing,
                modifier = Modifier.size(52.dp).clip(CircleShape),
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = c.fg,
                    modifier = Modifier.size(30.dp),
                )
            }
        } else {
            Spacer(Modifier.width(52.dp))
        }
    }
}

@Composable
private fun Credits(song: Song, center: Boolean, compact: Boolean) {
    val c = LocalCarColors.current
    val align = if (center) TextAlign.Center else TextAlign.Start
    Crossfade(targetState = song, animationSpec = tween(300), label = "carCredits") { shown ->
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            Text(
                shown.title,
                color = c.fg,
                fontSize = if (compact) 24.sp else 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = align,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                shown.artist,
                color = c.fg,
                fontSize = if (compact) 19.sp else 24.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = align,
            )
            shown.albumName?.takeIf { it.isNotBlank() }?.let { album ->
                Spacer(Modifier.height(4.dp))
                Text(
                    album,
                    color = c.accent,
                    fontSize = if (compact) 19.sp else 24.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = align,
                )
            }
        }
    }
}

/**
 * The cover, from the same URL the phone player resolves for this track
 * ([rememberRemoteArtworkUrl]), at the player's own size.
 */
@Composable
private fun CarArtwork(song: Song, modifier: Modifier) {
    val c = LocalCarColors.current
    val url = rememberRemoteArtworkUrl(song)?.artworkAt(PLAYER_ART_PX)
    Box(
        modifier
            .shadow(18.dp, RoundedCornerShape(12.dp), clip = false)
            .clip(RoundedCornerShape(12.dp))
            .background(c.glass),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = c.fg3, modifier = Modifier.size(64.dp))
        Crossfade(targetState = url, animationSpec = tween(450), label = "carArtwork") { shown ->
            if (shown != null) {
                AsyncImage(
                    model = shown,
                    contentDescription = "Album artwork for ${song.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun Transport(playback: CarPlayback, controls: CarControls, compact: Boolean) {
    val c = LocalCarColors.current
    val skip = if (compact) 64.dp else 80.dp
    val play = if (compact) 76.dp else 96.dp
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(Icons.Rounded.SkipPrevious, "Previous", skip, enabled = true, onClick = controls.onPrevious)
        Box(contentAlignment = Alignment.Center) {
            RoundIconButton(
                icon = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = if (playback.isPlaying) "Pause" else "Play",
                size = play,
                enabled = true,
                onClick = controls.onPlayPause,
            )
            if (playback.isLoading) {
                CircularProgressIndicator(
                    color = c.fg2,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(play),
                )
            }
        }
        RoundIconButton(Icons.Rounded.SkipNext, "Next", skip, enabled = playback.hasNext, onClick = controls.onNext)
    }
}

@Composable
private fun RoundIconButton(icon: ImageVector, label: String, size: Dp, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalCarColors.current
    PressScale(
        onClick = onClick,
        label = label,
        enabled = enabled,
        modifier = Modifier.size(size).clip(CircleShape),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (enabled) c.fg else c.fg3,
            modifier = Modifier.size(size * 0.78f),
        )
    }
}

/**
 * Elapsed and remaining time over a seek line.
 *
 * The playhead is read here and only here, a few times a second, so the rest
 * of Car Mode never recomposes off the position.
 */
@Composable
private fun CarProgress(
    position: PlaybackPosition,
    durationMs: Long,
    isPlaying: Boolean,
    songKey: String,
    onSeek: (Float) -> Unit,
) {
    val c = LocalCarColors.current
    val live by produceState(initialValue = position.positionMs, isPlaying, songKey) {
        while (true) {
            val base = position.positionMs
            val at = position.sampledAtNanos
            value = if (isPlaying && at > 0L) base + (System.nanoTime() - at) / 1_000_000L else base
            delay(if (isPlaying) 250L else 500L)
        }
    }
    var dragging by remember(songKey) { mutableStateOf<Float?>(null) }
    var held by remember(songKey) { mutableStateOf<Float?>(null) }
    LaunchedEffect(held) {
        if (held != null) {
            delay(1_500L)
            held = null
        }
    }
    val currentSeek by rememberUpdatedState(onSeek)
    val duration = durationMs.coerceAtLeast(0L)
    val liveFraction = if (duration > 0) (live.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val fraction = dragging ?: held ?: liveFraction
    val elapsedMs = (fraction * duration).toLong()

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(clock(elapsedMs), color = c.fg, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(
                if (duration > 0) "-" + clock(duration - elapsedMs) else "--:--",
                color = c.fg,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(4.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics { contentDescription = "Seek, ${clock(elapsedMs)} of ${clock(duration)}" }
                .pointerInput(duration) {
                    if (duration <= 0) return@pointerInput
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width).coerceIn(0f, 1f)
                        held = f
                        currentSeek(f)
                    }
                }
                .pointerInput(duration) {
                    if (duration <= 0) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> dragging = (offset.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let { f ->
                                held = f
                                currentSeek(f)
                            }
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                    ) { change, _ ->
                        dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                },
        ) {
            val barHeight = if (dragging != null) 10.dp.toPx() else 6.dp.toPx()
            val top = (size.height - barHeight) / 2f
            val radius = CornerRadius(barHeight / 2f)
            drawRoundRect(c.track, Offset(0f, top), Size(size.width, barHeight), radius)
            drawRoundRect(c.fg, Offset(0f, top), Size(size.width * fraction, barHeight), radius)
        }
    }
}

private fun clock(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}

@Composable
private fun ToggleRow(playback: CarPlayback, controls: CarControls, compact: Boolean) {
    val repeatLabel = when (playback.repeatMode) {
        androidx.media3.common.Player.REPEAT_MODE_ONE -> "Repeat One"
        androidx.media3.common.Player.REPEAT_MODE_ALL -> "Repeat All"
        else -> "Repeat"
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 20.dp else 36.dp, Alignment.CenterHorizontally),
    ) {
        TogglePill(Icons.Rounded.Shuffle, "Shuffle", playback.shuffle, compact, controls.onToggleShuffle)
        TogglePill(
            if (playback.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            repeatLabel,
            playback.repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF,
            compact,
            controls.onCycleRepeat,
        )
        TogglePill(Icons.Rounded.AllInclusive, "Autoplay", playback.autoplay, compact, controls.onToggleAutoplay)
        if (playback.canLike) {
            TogglePill(
                if (playback.liked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                "Favorite",
                playback.liked,
                compact,
                controls.onToggleLike,
            )
        }
    }
}

@Composable
private fun TogglePill(icon: ImageVector, label: String, active: Boolean, compact: Boolean, onClick: () -> Unit) {
    val c = LocalCarColors.current
    PressScale(
        onClick = onClick,
        label = label,
        // Icon-only, as the reference's bottom row is; still a 56dp+ touch target.
        modifier = Modifier
            .size(if (compact) 52.dp else 60.dp)
            .clip(CircleShape)
            .background(if (active) c.activeFill else Color.Transparent)
            .semantics { stateDescription = if (active) "On" else "Off" },
    ) {
        Icon(icon, contentDescription = null, tint = if (active) c.activeContent else c.fg, modifier = Modifier.size(30.dp))
    }
}

// ---- Lists --------------------------------------------------------------------------------

@Composable
private fun QueuePane(playback: CarPlayback, controls: CarControls, onBack: () -> Unit) {
    val start = (playback.queueIndex + 1).coerceAtLeast(0)
    val upcoming = playback.queue.drop(start)
    PaneScaffold("Playing Next", onBack) {
        if (upcoming.isEmpty()) {
            Message(if (playback.autoplay) "Nothing queued yet. Autoplay will add songs like this one." else "Nothing is queued after this song.")
        } else {
            SongList(
                songs = upcoming,
                currentVideoId = null,
                onPlay = { i -> controls.onJumpTo(start + i) },
            )
        }
    }
}

@Composable
private fun HomePane(playback: CarPlayback, library: CarLibrary, controls: CarControls, onBack: () -> Unit) {
    LaunchedEffect(library.signedIn) {
        if (library.signedIn && library.history !is UiState.Success) library.onLoadHistory()
    }
    PaneScaffold("Recently Played", onBack) {
        if (!library.signedIn) {
            Message("Sign in to YouTube Music in Hello Music to see what you played recently.")
        } else {
            StateList(library.history, playback, onRetry = library.onLoadHistory) { songs, i ->
                controls.onPlaySongs(songs, i, "Recently Played")
            }
        }
    }
}

@Composable
private fun LibraryPane(playback: CarPlayback, library: CarLibrary, controls: CarControls, onBack: () -> Unit) {
    LaunchedEffect(library.signedIn) {
        if (library.signedIn && library.library !is UiState.Success) library.onLoadLibrary()
    }
    PaneScaffold("Library", onBack) {
        if (!library.signedIn) {
            Message("Sign in to YouTube Music in Hello Music to see your library.")
        } else {
            StateList(library.library.map { it.librarySongs }, playback, onRetry = library.onLoadLibrary) { songs, i ->
                controls.onPlaySongs(songs, i, "Library")
            }
        }
    }
}

@Composable
private fun FavoritesPane(playback: CarPlayback, library: CarLibrary, controls: CarControls, onBack: () -> Unit) {
    LaunchedEffect(library.signedIn) {
        if (library.signedIn && library.library !is UiState.Success) library.onLoadLibrary()
    }
    PaneScaffold("Favorites", onBack) {
        if (!library.signedIn) {
            Message("Sign in to YouTube Music in Hello Music to see your liked songs.")
        } else {
            StateList(library.library.map { it.likedSongs }, playback, onRetry = library.onLoadLibrary) { songs, i ->
                controls.onPlaySongs(songs, i, "Favorites")
            }
        }
    }
}

@Composable
private fun PlaylistsPane(library: CarLibrary, onBack: () -> Unit, onOpen: (UserPlaylist) -> Unit) {
    val c = LocalCarColors.current
    LaunchedEffect(library.signedIn) {
        if (library.signedIn && library.playlists.isEmpty()) library.onLoadPlaylists()
    }
    PaneScaffold("Playlists", onBack) {
        when {
            !library.signedIn -> Message("Sign in to YouTube Music in Hello Music to see your playlists.")
            library.playlists.isEmpty() && library.playlistsLoading -> Loading()
            library.playlists.isEmpty() -> Message("No playlists yet.")
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(170.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(library.playlists) { _, playlist ->
                    PressScale(
                        onClick = { onOpen(playlist) },
                        label = playlist.title,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.glass),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = c.fg3, modifier = Modifier.size(48.dp))
                                playlist.thumbnailUrl?.let { url ->
                                    AsyncImage(
                                        model = url.artworkAt(400),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(playlist.title, color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(playlist.subtitle, color = c.fg2, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistSongs(
    playlist: UserPlaylist,
    library: CarLibrary,
    controls: CarControls,
    playback: CarPlayback,
    onBack: () -> Unit,
) {
    var state by remember(playlist.playlistId) { mutableStateOf<UiState<List<Song>>>(UiState.Loading) }
    var attempt by remember(playlist.playlistId) { mutableStateOf(0) }
    LaunchedEffect(playlist.playlistId, attempt) {
        state = UiState.Loading
        library.loadPlaylist(playlist) { result ->
            state = result.fold(
                onSuccess = { if (it.isEmpty()) UiState.Error("This playlist is empty.") else UiState.Success(it) },
                onFailure = { UiState.Error("Couldn't load this playlist.") },
            )
        }
    }
    PaneScaffold(playlist.title, onBack) {
        StateList(state, playback, onRetry = { attempt++ }) { songs, i ->
            controls.onPlaySongs(songs, i, playlist.title)
        }
    }
}

private inline fun <T, R> UiState<T>.map(transform: (T) -> R): UiState<R> = when (this) {
    is UiState.Success -> UiState.Success(transform(data))
    is UiState.Error -> this
    UiState.Loading -> UiState.Loading
}

@Composable
private fun PaneScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
        TopBar(onBack = onBack, trailing = null, onTrailing = {}, title = title)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
private fun StateList(
    state: UiState<List<Song>>,
    playback: CarPlayback,
    onRetry: () -> Unit,
    onPlay: (List<Song>, Int) -> Unit,
) {
    when (state) {
        UiState.Loading -> Loading()
        is UiState.Error -> Message(state.message, actionLabel = "Try again", onAction = onRetry)
        is UiState.Success -> if (state.data.isEmpty()) {
            Message("Nothing here yet.")
        } else {
            SongList(state.data, playback.song?.videoId) { i -> onPlay(state.data, i) }
        }
    }
}

@Composable
private fun SongList(songs: List<Song>, currentVideoId: String?, onPlay: (Int) -> Unit) {
    val c = LocalCarColors.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        itemsIndexed(songs) { index, song ->
            val current = song.videoId == currentVideoId
            PressScale(
                onClick = { onPlay(index) },
                label = "${song.title}, ${song.artist}",
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (current) c.glassHigh else Color.Transparent),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)).background(c.glass),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = c.fg3, modifier = Modifier.size(26.dp))
                        rememberRemoteArtworkUrl(song)?.let { url ->
                            AsyncImage(
                                model = url.artworkAt(180),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.title,
                            color = if (current) c.accent else c.fg,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(song.artist, color = c.fg2, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (current) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = "Now playing", tint = c.accent, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    val c = LocalCarColors.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = c.fg)
    }
}

@Composable
private fun Message(text: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    val c = LocalCarColors.current
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, color = c.fg2, fontSize = 20.sp, textAlign = TextAlign.Center)
            if (actionLabel != null) {
                Spacer(Modifier.height(16.dp))
                PressScale(
                    onClick = onAction,
                    label = actionLabel,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(c.glassHigh).padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Text(actionLabel, color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

// ---- Settings -----------------------------------------------------------------------------

@Composable
private fun CarSettingsPanel(
    chosen: CarBackgroundMotion,
    shown: CarBackgroundMotion,
    parked: Boolean,
    lowPower: Boolean,
    onDismiss: () -> Unit,
    onExit: () -> Unit,
) {
    val c = LocalCarColors.current
    val autoLaunch by CarModeSettings.autoLaunch.collectAsStateWithLifecycle()
    val permitted by VehicleConnection.permitted.collectAsStateWithLifecycle()
    val device by VehicleConnection.device.collectAsStateWithLifecycle()
    val known by CarModeSettings.knownVehicles.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        VehicleConnection.refresh()
        if (granted) CarModeSettings.setAutoLaunch(true)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(24.dp))
                .background(if (c.dark) Color(0xF0202124) else Color(0xF5F7F7F9))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(24.dp),
        ) {
            Text("Car Mode", color = c.fg, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Text("Background", color = c.fg2, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.glass).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CarBackgroundMotion.entries.forEach { option ->
                    val selected = option == chosen
                    PressScale(
                        onClick = { CarModeSettings.setMotion(option) },
                        label = option.label(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) c.activeFill else Color.Transparent),
                    ) {
                        Text(
                            option.label(),
                            color = if (selected) c.activeContent else c.fg,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (chosen) {
                    CarBackgroundMotion.CINEMATIC -> "The player's full animated artwork colours."
                    CarBackgroundMotion.SUBTLE -> "The same colours, drifting slowly."
                    CarBackgroundMotion.STATIC -> "The artwork's colours, without motion."
                },
                color = c.fg2,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(18.dp))
            SettingSwitch(
                title = "I'm parked",
                subtitle = "Animated backgrounds run only while you're parked. Hello Music can't tell when the car " +
                    "is moving, so Car Mode starts on Static every time it opens.",
                checked = parked,
                onChange = CarModeSettings::setParked,
            )
            Text(
                "Showing now: ${shown.label()}" +
                    if (lowPower && parked && chosen == CarBackgroundMotion.CINEMATIC) " (eased for this device)" else "",
                color = c.fg3,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(18.dp))
            SettingSwitch(
                title = "Open in my car",
                subtitle = when {
                    !permitted -> "Needs the Nearby devices permission to see your car's Bluetooth."
                    device?.isVehicle == true -> "Connected to ${device?.name}."
                    known.isNotEmpty() -> "Opens when a car you've used connects."
                    else -> "Opens when a car stereo connects over Bluetooth."
                },
                checked = autoLaunch && permitted,
                onChange = { on ->
                    if (on && !permitted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    } else {
                        CarModeSettings.setAutoLaunch(on)
                    }
                },
            )
            device?.takeIf { !it.isVehicle }?.let { current ->
                Spacer(Modifier.height(8.dp))
                PressScale(
                    onClick = VehicleConnection::markCurrentAsVehicle,
                    label = "Use ${current.name} as my car",
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(c.glass).padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bluetooth, null, tint = c.fg, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Use ${current.name} as my car", color = c.fg, fontSize = 16.sp)
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PressScale(
                    onClick = onDismiss,
                    label = "Done",
                    modifier = Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(c.activeFill),
                ) { Text("Done", color = c.activeContent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                PressScale(
                    onClick = onExit,
                    label = "Exit Car Mode",
                    modifier = Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(c.glass),
                ) { Text("Exit Car Mode", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
            }
        }
    }
}

private fun CarBackgroundMotion.label() = when (this) {
    CarBackgroundMotion.CINEMATIC -> "Cinematic"
    CarBackgroundMotion.SUBTLE -> "Subtle"
    CarBackgroundMotion.STATIC -> "Static"
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalCarColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.fg2, fontSize = 15.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF34C759), checkedThumbColor = Color.White),
        )
    }
}

// ---- Shared bits --------------------------------------------------------------------------

/** A large touch target that dips slightly while pressed. */
@Composable
private fun PressScale(
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(120), label = "carPress")
    Box(
        modifier
            .scale(scale)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}
