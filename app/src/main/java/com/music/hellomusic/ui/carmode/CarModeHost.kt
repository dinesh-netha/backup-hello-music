package com.music.hellomusic.ui.carmode

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.music.hellomusic.data.model.LikeStatus
import com.music.hellomusic.data.model.Song
import com.music.hellomusic.data.settings.AppSettings
import com.music.hellomusic.playback.PlayerState
import com.music.hellomusic.playback.toggleAutoplay
import com.music.hellomusic.playback.toggleShuffle
import com.music.hellomusic.ui.MainViewModel

/** How close to the end a seek may land, so a seek never ends the track. Same guard as the phone player. */
private const val SEEK_END_GUARD_MS = 1_000L

/**
 * Car Mode as the app mounts it: the vehicle watcher, auto-launch, and the
 * screen itself wired to the one [MediaController] the phone player uses.
 *
 * A composable of its own, not inline in the app's root, because the root is
 * already at the JVM's size limit for a single method.
 */
@Composable
fun CarModeHost(
    player: PlayerState,
    controller: MediaController?,
    viewModel: MainViewModel,
    isBusy: Boolean,
    shuffle: Boolean,
    autoplay: Boolean,
    signedIn: Boolean,
    likeStatusOf: (Song) -> LikeStatus,
    toggleLikeOf: (Song) -> Unit,
    togglePlayPause: () -> Unit,
    playFrom: (songs: List<Song>, index: Int, title: String) -> Unit,
) {
    val context = LocalContext.current
    val open by CarModeSettings.open.collectAsStateWithLifecycle()
    val autoLaunch by CarModeSettings.autoLaunch.collectAsStateWithLifecycle()
    val device by VehicleConnection.device.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        CarModeSettings.init(context)
        VehicleConnection.start(context)
    }
    // Opens when a recognised car connects (if the driver asked for that), and
    // closes when it goes, but only if it was the car that opened it.
    LaunchedEffect(device?.address, device?.isVehicle, autoLaunch) {
        val vehicle = device?.takeIf { it.isVehicle }
        if (vehicle != null) {
            CarModeSettings.rememberVehicle(vehicle.address)
            if (autoLaunch) CarModeSettings.openCarMode(automatically = true)
        } else if (CarModeSettings.open.value && CarModeSettings.openedAutomatically) {
            CarModeSettings.closeCarMode()
        }
    }
    if (!open) return

    val history by viewModel.history.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playlistsLoading by viewModel.playlistsLoading.collectAsStateWithLifecycle()
    val song = player.song

    CarModeScreen(
        playback = CarPlayback(
            song = song,
            isPlaying = player.isPlaying,
            isLoading = isBusy,
            position = player.position,
            durationMs = player.durationMs,
            queue = player.queue,
            queueIndex = player.queueIndex,
            hasPrevious = player.hasPrevious,
            hasNext = player.hasNext,
            repeatMode = player.repeatMode,
            shuffle = shuffle,
            autoplay = autoplay,
            canLike = song != null && (signedIn || song.localUri != null),
            liked = song?.let { likeStatusOf(it) == LikeStatus.LIKE } == true,
        ),
        controls = CarControls(
            onPlayPause = togglePlayPause,
            onNext = { controller?.seekToNextMediaItem() },
            onPrevious = { controller?.seekToPrevious() },
            onSeekFraction = { fraction ->
                controller?.let { c ->
                    // Read at the moment of the seek, as the phone player does.
                    val duration = c.duration
                    if (duration > 0) {
                        c.seekTo(
                            (fraction * duration).toLong()
                                .coerceIn(0L, (duration - SEEK_END_GUARD_MS).coerceAtLeast(0L)),
                        )
                    }
                }
            },
            onToggleShuffle = { controller?.toggleShuffle() },
            onCycleRepeat = {
                controller?.let {
                    val next = when (it.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    AppSettings.setRepeatMode(next)
                    it.repeatMode = next
                }
            },
            onToggleAutoplay = { controller?.toggleAutoplay() },
            onToggleLike = { player.song?.let(toggleLikeOf) },
            onJumpTo = { index ->
                controller?.let { c ->
                    c.seekTo(index, 0L)
                    c.play()
                }
            },
            onPlaySongs = playFrom,
        ),
        library = CarLibrary(
            signedIn = signedIn,
            history = history,
            onLoadHistory = viewModel::loadHistory,
            library = library,
            onLoadLibrary = viewModel::loadLibrary,
            playlists = playlists,
            playlistsLoading = playlistsLoading,
            onLoadPlaylists = viewModel::loadPlaylists,
            loadPlaylist = viewModel::loadPlaylistEntries,
        ),
        onExit = CarModeSettings::closeCarMode,
    )
}
