package com.music.hellomusic.island

import android.animation.ValueAnimator
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.Player
import com.music.hellomusic.MainActivity
import com.music.hellomusic.R
import com.music.hellomusic.data.settings.AppSettings
import com.music.hellomusic.playback.PlayerDeepLink
import com.music.hellomusic.playback.audio.LevelMeter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

/**
 * The Dynamic Island: the playing song around the front camera, over every app.
 *
 * Owned by [PlaybackService][com.music.hellomusic.playback.PlaybackService] and
 * alive exactly as long as it is. [player] is the one the media session shows
 * the world, so the island is another set of buttons on the session that
 * already exists: it starts no player, session or service of its own, and what
 * it does goes through the same party, Cast and crossfade handling as the
 * notification. That service is in the foreground while music plays, which is
 * also what keeps the island up once the app is closed.
 *
 * Everything here runs on the main thread, which is the player's too.
 */
internal class IslandController(
    private val context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
) : IslandControls {

    private val main = Handler(Looper.getMainLooper())
    private val session = IslandSession()
    private val displays = context.getSystemService(DisplayManager::class.java)
    private val ops = context.getSystemService(AppOpsManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    private var overlay: IslandOverlay? = null
    private var scene: IslandScene? = null
    private var screen: IslandScreen? = null
    private var settingsJob: Job? = null
    private var lingerJob: Job? = null
    private var artJob: Job? = null
    private var artUrl: String? = null
    private var artRetryAt = 0L
    private var appOpen = false

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    private val appListener = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) = setAppOpen(true)
        override fun onStop(owner: LifecycleOwner) = setAppOpen(false)

        // Perhaps back from the system's permission page, which needn't have stopped the app.
        override fun onResume(owner: LifecycleOwner) {
            IslandPermission.refresh(context)
            refresh()
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit

        // Also called for every change of refresh rate, so it stops at once
        // unless the screen has really been turned, folded or resized.
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY || overlay == null) return
            val now = shape()
            if (now == shape) return
            shape = now
            remeasure()
            // The window manager can be a step behind the display it describes.
            main.postDelayed(::remeasure, SETTLE_MS)
        }
    }

    private val permissionListener = AppOpsManager.OnOpChangedListener { _, _ ->
        main.post {
            IslandPermission.refresh(context)
            refresh()
        }
    }

    /** The screen going on, off or unlocked, and battery saver. All sent by the system alone. */
    private val phoneListener = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            overlay?.let {
                it.powerSave = power?.isPowerSaveMode == true
                it.awake = isAwake()
            }
        }
    }

    /** Lit, and past the lock screen, which is drawn over every app's overlay anyway. */
    private fun isAwake(): Boolean = power?.isInteractive != false && keyguard?.isKeyguardLocked != true

    fun start() {
        appOpen = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        IslandPermission.refresh(context)
        player.addListener(playerListener)
        ProcessLifecycleOwner.get().lifecycle.addObserver(appListener)
        displays?.registerDisplayListener(displayListener, main)
        runCatching {
            ops?.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, context.packageName, permissionListener)
        }
        ContextCompat.registerReceiver(
            context,
            phoneListener,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        settingsJob = scope.launch {
            combine(
                AppSettings.dynamicIsland,
                AppSettings.dynamicIslandInApp,
                AppSettings.dynamicIslandBelowBar,
                IslandAccessibilityService.service,
                combine(
                    AppSettings.liquidGlass,
                    AppSettings.glassPerformance,
                    AppSettings.reduceDynamicBlur,
                    AppSettings.reduceAnimation,
                ) { _, _, _, _ -> },
            ) { _, _, _, _, _ -> }.collect { refresh() }
        }
        refresh()
    }

    fun release() {
        settingsJob?.cancel()
        lingerJob?.cancel()
        artJob?.cancel()
        player.removeListener(playerListener)
        ProcessLifecycleOwner.get().lifecycle.removeObserver(appListener)
        displays?.unregisterDisplayListener(displayListener)
        runCatching { ops?.stopWatchingMode(permissionListener) }
        runCatching { context.unregisterReceiver(phoneListener) }
        main.removeCallbacksAndMessages(null)
        overlay?.release()
        overlay = null
        overlayHost = null
        scene = null
        LevelMeter.wanted = false
    }

    private fun setAppOpen(open: Boolean) {
        appOpen = open
        refresh()
    }

    /** Brings the island in line with the player, the settings and the phone. Safe to call at any time. */
    private fun refresh() {
        val item = player.currentMediaItem
        val live = session.update(
            IslandPlayback(
                hasTrack = item != null,
                playWhenReady = player.playWhenReady,
                idle = player.playbackState == Player.STATE_IDLE,
                finished = player.playbackState == Player.STATE_ENDED,
            ),
            SystemClock.elapsedRealtime(),
        )
        watchQuiet()

        val wanted = live && AppSettings.dynamicIsland.value
        // The stored answer, kept right by [permissionListener]. Android is only
        // asked while the answer is no, not on every event of every song.
        val allowed = wanted && (IslandPermission.granted.value || IslandPermission.refresh(context))
        if (wanted && !allowed && appOpen) IslandPermission.offerOnce()
        if (!allowed || (appOpen && !AppSettings.dynamicIslandInApp.value)) return hide()

        val a11yService = IslandAccessibilityService.service.value
        val overlay = ready(a11yService) ?: return
        val screen = screen ?: return
        if (screen.isPhoneOnItsSide()) return hide()
        val scene = scene ?: return

        scene.glass = AppSettings.liquidGlass.value && !AppSettings.glassPerformance.value &&
            !AppSettings.reduceDynamicBlur.value
        scene.reduceMotion = AppSettings.reduceAnimation.value || !ValueAnimator.areAnimatorsEnabled()
        // playWhenReady, not isPlaying: a track can take seconds to resolve, and
        // the button has to answer the tap. See MediaWidgetSnapshot.isPlaying.
        scene.playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        scene.sounding = player.isPlaying
        scene.canPrevious = player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS)
        scene.canNext = player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT)
        val title = item?.mediaMetadata?.title?.toString().orEmpty()
        val artist = item?.mediaMetadata?.artist?.toString().orEmpty()
        scene.setTrack(title, artist)
        loadArt(item?.mediaMetadata?.artworkUri?.toString())
        overlay.powerSave = power?.isPowerSaveMode == true
        overlay.awake = isAwake()
        overlay.spokenSong = listOf(title, artist).filter(String::isNotBlank).joinToString(", ")
        overlay.describe()
        val aboveBar = overlay.windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        val layout = IslandGeometry.layout(
            screen = screen,
            belowStatusBar = AppSettings.dynamicIslandBelowBar.value,
            aboveStatusBar = aboveBar,
        )
        if (!overlay.show(layout)) {
            // If TYPE_ACCESSIBILITY_OVERLAY was rejected by a modified ROM, fall back to TYPE_APPLICATION_OVERLAY.
            if (aboveBar && Settings.canDrawOverlays(context)) {
                val fallback = ready(a11yService = null, forceRecreate = true) ?: return
                fallback.powerSave = overlay.powerSave
                fallback.awake = overlay.awake
                fallback.spokenSong = overlay.spokenSong
                fallback.describe()
                fallback.show(
                    IslandGeometry.layout(
                        screen = screen,
                        belowStatusBar = AppSettings.dynamicIslandBelowBar.value,
                        aboveStatusBar = false,
                    ),
                )
            }
        } else if (layout.aroundCamera && layout.compact.top < screen.statusBarHeight && !aboveBar && appOpen) {
            IslandPermission.offerTouchOnce()
        }
        listen()
    }

    private fun hide() {
        overlay?.hide()
        listen()
    }

    /** The waveform's samples are only measured while there is a waveform to see. */
    private fun listen() {
        LevelMeter.wanted = overlay?.isAnimatingWave == true
    }

    private fun watchQuiet() {
        lingerJob?.cancel()
        val left = session.lingerLeft(SystemClock.elapsedRealtime()) ?: return
        lingerJob = scope.launch {
            delay(left + 1)
            refresh()
        }
    }

    /** The overlay, made the first time it is needed or rebuilt when switching to/from Accessibility overlay. */
    private fun ready(
        a11yService: IslandAccessibilityService?,
        forceRecreate: Boolean = false,
    ): IslandOverlay? {
        val windowContext = this.windowContext
            ?: runCatching { IslandDisplay.windowContext(context) }.getOrNull()
            ?: return null
        this.windowContext = windowContext

        val desiredHost: Context = a11yService ?: windowContext
        val desiredType = if (a11yService != null) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        val current = overlay
        if (!forceRecreate && current != null && overlayHost === desiredHost && current.windowType == desiredType) {
            return current
        }

        current?.release()
        overlay = null
        overlayHost = null

        val resources = context.resources
        val made = scene ?: IslandScene(
            density = windowContext.resources.displayMetrics.density,
            fontScale = resources.configuration.fontScale,
            titleFace = runCatching { resources.getFont(R.font.sf_pro_display_semibold) }.getOrNull(),
            bodyFace = runCatching { resources.getFont(R.font.sf_pro_display_medium) }.getOrNull(),
        ).also { scene = it }

        val created = IslandOverlay(desiredHost, made, this, desiredType)
        created.onVisibilityChanged = ::listen
        overlay = created
        overlayHost = desiredHost
        if (screen == null) {
            screen = runCatching { IslandDisplay.read(windowContext) }.getOrNull()
            shape = shape()
        }
        return created
    }

    private var windowContext: Context? = null
    private var overlayHost: Context? = null

    /** Which way up the phone is and how big its screen is, from what the process already knows. */
    private var shape: Triple<Int, Int, Int>? = null

    @Suppress("DEPRECATION") // the replacement is a call to the system server
    private fun shape(): Triple<Int, Int, Int>? {
        val display = displays?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val size = Point().also(display::getRealSize)
        return Triple(display.rotation, size.x, size.y)
    }

    private fun remeasure() {
        val from = windowContext ?: return
        val now = runCatching { IslandDisplay.read(from) }.getOrNull() ?: return
        if (now == screen) return
        if (now.density != screen?.density) {
            // Display size changed in system settings: every measurement the
            // scene was built with is stale, so it is built again.
            overlay?.release()
            overlay = null
            overlayHost = null
            scene = null
            artUrl = null
            artRetryAt = 0L
        }
        screen = now
        refresh()
    }

    /**
     * A phone turned sideways is a film or a game, and the camera is at the side
     * of it. A tablet is simply held that way, and keeps its island.
     */
    private fun IslandScreen.isPhoneOnItsSide(): Boolean =
        width > height && min(width, height) / density < TABLET_WIDTH_DP

    private fun loadArt(url: String?) {
        val scene = scene ?: return
        if (url == artUrl && SystemClock.elapsedRealtime() < artRetryAt) return
        artUrl = url
        artRetryAt = Long.MAX_VALUE
        artJob?.cancel()
        val known = IslandArtLoader.peek(url)
        if (known != null || url == null) {
            scene.setArt(known)
            return
        }
        // The last cover stays up while the next one loads; there is nearly
        // always something to show within a frame or two.
        artJob = scope.launch {
            val art = try {
                IslandArtLoader.load(context, url)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (artUrl != url) return@launch
            // Tried again later if it couldn't be had now, but not on every event
            // of a song whose cover is simply gone.
            if (art == null) artRetryAt = SystemClock.elapsedRealtime() + ART_RETRY_MS
            this@IslandController.scene?.setArt(art)
            overlay?.wake()
        }
    }

    // ---- controls: the same commands the notification and the widgets send ----

    override val positionMs: Long get() = max(0L, player.currentPosition)
    override val durationMs: Long get() = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
    override val canSeek: Boolean get() = player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)

    override fun togglePlay() {
        if (player.playWhenReady && player.playbackState != Player.STATE_ENDED) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            prepareIfIdle()
            player.play()
        }
    }

    override fun previous() {
        player.seekToPrevious()
        prepareIfIdle()
    }

    override fun next() {
        player.seekToNext()
        prepareIfIdle()
    }

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    /** An idle player ignores transport commands until it is prepared. */
    private fun prepareIfIdle() {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    override fun openApp() {
        // Allowed from the background because the island is on screen: holding
        // the overlay permission with a window showing is one of Android's exemptions.
        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(PlayerDeepLink.EXTRA_OPEN_PLAYER, true),
            )
        }
    }

    override fun dismissed() {
        session.dismiss()
        hide()
    }

    private companion object {
        const val TABLET_WIDTH_DP = 600f
        const val SETTLE_MS = 400L
        const val ART_RETRY_MS = 60_000L
    }
}
