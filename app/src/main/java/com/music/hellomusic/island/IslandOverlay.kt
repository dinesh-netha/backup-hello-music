package com.music.hellomusic.island

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import com.music.hellomusic.R
import kotlin.math.abs
import kotlin.math.hypot

/** What the island's buttons do, and the two numbers it has to ask for rather than be told. */
internal interface IslandControls {
    val positionMs: Long
    val durationMs: Long
    val canSeek: Boolean
    fun togglePlay()
    fun previous()
    fun next()
    fun seekTo(positionMs: Long)
    fun openApp()

    /** The listener swiped the island away. */
    fun dismissed()
}

/**
 * The island's windows, its touch handling and its frame clock.
 *
 * ## Why two windows
 *
 * The resting pill's window is cut close around it. One window the size of the
 * open card would be simpler, but from Android 12 the system refuses touches to
 * whatever lies under another app's opaque window, even where that window is
 * empty and would let them through: the top of every app on the phone would go
 * dead. Resizing one window is no better, since its new position can reach the
 * screen a frame before its new contents do, and the pill jumps.
 *
 * So the card has a window of its own, added as it opens and removed once it
 * has closed back onto the pill. Both draw the same [IslandScene] in screen
 * coordinates, so neither handover can be seen.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class IslandOverlay(
    private val context: Context,
    private val scene: IslandScene,
    private val controls: IslandControls,
    val windowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val choreographer = Choreographer.getInstance()

    private var pill: PillView? = null
    private var card: CardView? = null
    private var layout: IslandLayout? = null

    private var open = false
    private var leaving = false
    /** The app in front has hidden the status bar: a film, a game, the camera. */
    private var covered = false

    /** Fewer frames for the waveform, with the phone saving battery. */
    var powerSave = false

    /**
     * The screen is on and unlocked. Nothing is drawn otherwise, always-on
     * display included: it counts as a lit screen, and would run the waveform all night.
     */
    var awake = true
        set(value) {
            if (value == field) return
            field = value
            if (!value) {
                removeCard()
                choreographer.removeFrameCallback(frame)
                ticking = false
            }
            onVisibilityChanged()
            wake()
        }

    val isShowing: Boolean get() = pill != null && !leaving
    /** Whether anybody can see the waveform move. */
    val isAnimatingWave: Boolean get() = isShowing && awake && !covered && scene.sounding && !scene.reduceMotion

    /** Called when the answer to [isAnimatingWave] may have changed for a reason of the overlay's own. */
    var onVisibilityChanged: () -> Unit = {}

    /** Puts the island up, or moves it if it is already there. False if Android won't have it. */
    fun show(next: IslandLayout): Boolean {
        val attached = pill
        if (attached != null) {
            leaving = false
            scene.show()
            if (next != layout) {
                // Turned, folded or resized. Nothing sensible to animate between.
                removeCard()
                layout = next
                scene.layout = next
                runCatching { windows.updateViewLayout(attached, pillParams(next)) }
            }
            wake()
            return true
        }
        layout = next
        scene.layout = next
        scene.closeNow()
        val view = PillView(context)
        // Throws if the permission went away between being checked and used.
        if (runCatching { windows.addView(view, pillParams(next)) }.isFailure) return false
        pill = view
        leaving = false
        covered = false
        describe()
        scene.show()
        wake()
        return true
    }

    /** Shrinks the island back into the camera and takes its windows down. */
    fun hide() {
        if (pill == null || leaving) return
        // Nobody is looking, and it shouldn't be caught leaving when they next do.
        if (!awake) return release()
        leaving = true
        collapse()
        scene.hide()
        wake()
    }

    fun release() {
        choreographer.removeFrameCallback(frame)
        ticking = false
        removeCard()
        pill?.let { view ->
            view.removeCallbacks(autoClose)
            runCatching { windows.removeViewImmediate(view) }
        }
        pill = null
        leaving = false
        onVisibilityChanged()
    }

    /** The scene has something new to draw. */
    fun wake() {
        if (ticking || pill == null || !awake) return
        ticking = true
        lastFrame = 0L
        choreographer.postFrameCallback(frame)
    }

    /** Re-reads the labels a screen reader speaks. */
    fun describe() {
        pill?.contentDescription = spokenSong
        card?.describe()
    }

    /** The song as a screen reader should say it. Not called contentDescription, which every view here has its own of. */
    var spokenSong: String = ""

    // ---- frame clock ----

    private var ticking = false
    private var lastFrame = 0L

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            ticking = false
            val view = pill ?: return
            val dt = if (lastFrame == 0L) FIRST_FRAME_SECONDS else (now - lastFrame) / 1e9f
            lastFrame = now
            val opened = card
            if (opened != null) {
                scene.positionMs = controls.positionMs
                scene.durationMs = controls.durationMs
            }
            val moving = scene.step(dt)
            if (leaving && scene.isGone) {
                release()
                return
            }
            // The card has landed on the pill, so its window has nothing left to show.
            if (opened != null && !open && scene.isClosed) removeCard()
            view.invalidate()
            card?.refresh()

            val wait = when {
                moving || scene.scrub != null -> 0L
                !awake || covered -> return
                // Colours moving across a whole card show every missed frame, and the
                // card is only ever open for seconds.
                card != null && isAnimatingWave && !powerSave -> 0L
                isAnimatingWave || (card != null && scene.sounding) -> if (powerSave) SAVING_FRAME_MS else RESTING_FRAME_MS
                else -> return
            }
            ticking = true
            if (wait == 0L) choreographer.postFrameCallback(this) else choreographer.postFrameCallbackDelayed(this, wait)
        }
    }

    // ---- opening and closing ----

    private val autoClose = Runnable { collapse() }

    private fun expand() {
        val bounds = layout ?: return
        if (open || leaving || covered) return
        if (card == null) {
            val view = CardView(context, bounds)
            if (runCatching { windows.addView(view, cardParams(bounds)) }.isFailure) return
            card = view
        }
        open = true
        scene.positionMs = controls.positionMs
        scene.durationMs = controls.durationMs
        scene.open()
        touched()
        wake()
    }

    fun collapse() {
        pill?.removeCallbacks(autoClose)
        if (!open) return
        open = false
        scene.scrub = null
        scene.close()
        wake()
    }

    private fun removeCard() {
        open = false
        scene.scrub = null
        scene.closeNow()
        card?.let { view -> runCatching { windows.removeViewImmediate(view) } }
        card = null
    }

    /** Puts off closing. A listener exploring by touch is never hurried. */
    private fun touched() {
        val view = pill ?: return
        view.removeCallbacks(autoClose)
        if (!open || accessibility?.isTouchExplorationEnabled == true) return
        val wait = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            accessibility?.getRecommendedTimeoutMillis(AUTO_CLOSE_MS, AccessibilityManager.FLAG_CONTENT_CONTROLS)
        } else {
            null
        }
        view.postDelayed(autoClose, (wait ?: AUTO_CLOSE_MS).toLong())
    }

    // ---- windows ----

    private fun params(bounds: IslandRect, flags: Int) = WindowManager.LayoutParams(
        bounds.width.toInt(),
        bounds.height.toInt(),
        windowType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        // Physical left: the camera doesn't move in a right-to-left language.
        @SuppressLint("RtlHardcoded")
        gravity = Gravity.TOP or Gravity.LEFT
        x = bounds.left.toInt()
        y = bounds.top.toInt()
        title = "Hello Music island"
        // Allowed right up to, and around, the cutout and the status bar.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) setCanPlayMoveAnimation(false)
    }

    private fun pillParams(layout: IslandLayout) = params(
        layout.compactWindow,
        // Out of the way of a full-screen app, but still attached: the same
        // window is what hears the status bar come back. Invisible as well as
        // untouchable, or Android would hold back the touches beneath it.
        if (covered) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0,
    ).apply { if (covered) alpha = 0f }

    private fun cardParams(layout: IslandLayout) =
        params(layout.expandedWindow, WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply {
            // Only the card asks for the display's top rate, and only while it is open.
            preferredRefreshRate = fastestRefreshRate()
        }

    private fun fastestRefreshRate(): Float {
        val display = pill?.display ?: return 0f
        val current = display.mode ?: return 0f
        return display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxOfOrNull { it.refreshRate } ?: 0f
    }

    private fun setCovered(value: Boolean) {
        if (value == covered) return
        covered = value
        if (value) removeCard()
        val view = pill ?: return
        val bounds = layout ?: return
        runCatching { windows.updateViewLayout(view, pillParams(bounds)) }
        onVisibilityChanged()
        wake()
    }

    // ---- the resting pill ----

    private inner class PillView(context: Context) : View(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var handled = false
        private var sawStatusBar = false

        private val longPress = Runnable {
            handled = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            expand()
        }

        init {
            isClickable = true
            setOnClickListener { expand() }
        }

        override fun onDraw(canvas: Canvas) {
            val bounds = layout?.compactWindow ?: return
            scene.draw(canvas, bounds.left, bounds.top, pillOnly = true)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    handled = false
                    scene.setPressed(true)
                    postDelayed(longPress, LONG_PRESS_MS)
                }
                MotionEvent.ACTION_MOVE -> if (!handled) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (hypot(dx, dy) > slop) removeCallbacks(longPress)
                    if (abs(dx) > DISMISS_DP * density && abs(dx) > 2 * abs(dy)) {
                        finish()
                        controls.dismissed()
                    } else if (dy > PULL_DP * density && dy > abs(dx)) {
                        finish()
                        expand()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    val pad = TAP_SLOP_DP * density
                    val insideWindow = event.x >= -pad && event.x <= width + pad &&
                        event.y >= -pad && event.y <= height + pad
                    val tap = !handled && (
                        hypot(dx, dy) <= maxOf(slop * 2f, TAP_TRAVEL_DP * density) ||
                            (insideWindow && abs(dx) < DISMISS_DP * density * 0.75f)
                        )
                    finish()
                    if (tap) performClick()
                }
                MotionEvent.ACTION_CANCEL -> finish()
            }
            wake()
            return true
        }

        private fun finish() {
            handled = true
            removeCallbacks(longPress)
            scene.setPressed(false)
        }

        override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val visible = insets.isVisible(WindowInsets.Type.statusBars())
                if (visible) sawStatusBar = true
                // Believed only once it has been seen to come and go: a phone that
                // doesn't report its bar to overlays reports it as never there.
                val hidden = sawStatusBar && !visible
                // Not from inside a layout pass, which is where this is called.
                if (hidden != covered) post { if (isAttachedToWindow) setCovered(hidden) }
            }
            return super.onApplyWindowInsets(insets)
        }

        override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            info.addAction(
                AccessibilityNodeInfo.AccessibilityAction(
                    AccessibilityNodeInfo.ACTION_CLICK, context.getString(R.string.dynamic_island_expand),
                ),
            )
        }
    }

    // ---- the open card ----

    /**
     * The card's window. [picture] does all the drawing; on top of it sit plain,
     * invisible views for the controls, so taps, click sounds, focus and screen
     * readers work the way they do for any other button.
     */
    private inner class CardView(context: Context, private val bounds: IslandLayout) : FrameLayout(context) {
        private val window = bounds.expandedWindow
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f

        private val picture = object : View(context) {
            override fun onDraw(canvas: Canvas) = scene.draw(canvas, window.left, window.top, pillOnly = false)
        }
        private val previous = Target(0, bounds.previous) { controls.previous() }
        private val play = Target(1, bounds.play) { controls.togglePlay() }
        private val next = Target(2, bounds.next) { controls.next() }
        private val song = Target(
            null,
            IslandRect(0f, 0f, bounds.text.right, bounds.progress.top),
        ) {
            controls.openApp()
            collapse()
        }
        private val seek = SeekTarget()

        init {
            clipChildren = false
            clipToPadding = false
            picture.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val body = scene.body
                    if (body.isEmpty) return
                    outline.setRoundRect(
                        (body.left - window.left).toInt(),
                        (body.top - window.top).toInt(),
                        (body.right - window.left).toInt(),
                        (body.bottom - window.top).toInt(),
                        scene.bodyRadius,
                    )
                }
            }
            addView(picture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            place(song, song.box)
            place(previous, previous.box)
            place(play, play.box)
            place(next, next.box)
            place(seek, bounds.progress)
            describe()
        }

        private fun place(view: View, box: IslandRect) = addView(
            view,
            LayoutParams(box.width.toInt(), box.height.toInt(), Gravity.TOP or Gravity.LEFT).apply {
                leftMargin = (bounds.expanded.left - window.left + box.left).toInt()
                topMargin = (bounds.expanded.top - window.top + box.top).toInt()
            },
        )

        fun describe() {
            song.contentDescription = spokenSong
            previous.contentDescription = context.getString(R.string.widget_previous)
            next.contentDescription = context.getString(R.string.widget_next)
            play.contentDescription = context.getString(if (scene.playing) R.string.widget_pause else R.string.widget_play)
            previous.isEnabled = scene.canPrevious
            next.isEnabled = scene.canNext
            seek.contentDescription = context.getString(R.string.dynamic_island_position)
            seek.isEnabled = controls.canSeek
        }

        fun refresh() {
            picture.elevation = SHADOW_DP * density * scene.openness
            picture.invalidateOutline()
            picture.invalidate()
        }

        /** A flick upwards anywhere on the card closes it, even if it began on a button. */
        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    touched()
                }
                MotionEvent.ACTION_MOVE -> if (flickedUp(event)) {
                    collapse()
                    return true
                }
                MotionEvent.ACTION_UP -> touched()
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                // A touch somewhere else on the screen, which the app there also gets.
                MotionEvent.ACTION_OUTSIDE -> collapse()
                MotionEvent.ACTION_MOVE -> if (flickedUp(event)) collapse()
                MotionEvent.ACTION_UP -> {
                    // In the window but off the card: the sliver round its edge.
                    val x = event.x + window.left
                    val y = event.y + window.top
                    if (!bounds.expanded.let { x in it.left..it.right && y in it.top..it.bottom }) collapse()
                }
            }
            return true
        }

        private fun flickedUp(event: MotionEvent): Boolean {
            val up = downY - event.y
            return up > maxOf(FLICK_DP * density, slop.toFloat()) && up > abs(event.x - downX)
        }

        /** An invisible button over something [scene] draws. */
        private inner class Target(
            private val index: Int?,
            val box: IslandRect,
            onTap: () -> Unit,
        ) : View(context) {
            init {
                isClickable = true
                setOnClickListener {
                    touched()
                    onTap()
                    wake()
                }
            }

            override fun setPressed(pressed: Boolean) {
                super.setPressed(pressed)
                index?.let {
                    scene.setButtonPressed(it, pressed)
                    wake()
                }
            }

            override fun getAccessibilityClassName(): CharSequence = "android.widget.Button"
        }

        /** The progress bar's touch area: taller than the bar, and it follows the finger from the first touch. */
        private inner class SeekTarget : View(context) {
            private val span = RectF()

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (!isEnabled || scene.durationMs <= 0L) return false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        parent.requestDisallowInterceptTouchEvent(true)
                        scene.scrub = fraction(event.x)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    MotionEvent.ACTION_MOVE -> scene.scrub = fraction(event.x)
                    MotionEvent.ACTION_UP -> {
                        val target = (fraction(event.x) * scene.durationMs).toLong()
                        controls.seekTo(target)
                        // Shown where it was let go until the player catches up.
                        scene.positionMs = target
                        scene.scrub = null
                    }
                    MotionEvent.ACTION_CANCEL -> scene.scrub = null
                }
                touched()
                wake()
                return true
            }

            private fun fraction(x: Float): Float {
                scene.barSpan(bounds, span)
                return ((x + bounds.progress.left - span.left) / span.width()).coerceIn(0f, 1f)
            }

            override fun getAccessibilityClassName(): CharSequence = "android.widget.SeekBar"

            override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(info)
                val total = scene.durationMs
                if (!isEnabled || total <= 0L) return
                @Suppress("DEPRECATION") // the replacement constructor is API 30
                info.rangeInfo = AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT,
                    0f, 100f, (controls.positionMs * 100f / total).coerceIn(0f, 100f),
                )
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
            }

            override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
                val step = when (action) {
                    AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> SEEK_STEP_MS
                    AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -SEEK_STEP_MS
                    else -> return super.performAccessibilityAction(action, arguments)
                }
                if (!isEnabled || scene.durationMs <= 0L) return false
                controls.seekTo((controls.positionMs + step).coerceIn(0L, scene.durationMs))
                return true
            }
        }
    }

    private companion object {
        const val FIRST_FRAME_SECONDS = 1f / 120f

        /**
         * The waveform on its own runs at about 30 frames a second: five small
         * bars look no better at 120, and this one runs for as long as the music
         * does. Anything that moves across the screen gets every frame.
         */
        const val RESTING_FRAME_MS = 25L
        const val SAVING_FRAME_MS = 75L

        const val AUTO_CLOSE_MS = 7_000
        /** Shorter than the system's, which is tuned to keep long presses rare. Here it is half the point. */
        const val LONG_PRESS_MS = 280L
        const val SEEK_STEP_MS = 10_000L

        const val DISMISS_DP = 48f
        const val PULL_DP = 12f
        const val TAP_TRAVEL_DP = 28f
        const val TAP_SLOP_DP = 16f
        const val FLICK_DP = 28f
        const val SHADOW_DP = 14f
    }
}
