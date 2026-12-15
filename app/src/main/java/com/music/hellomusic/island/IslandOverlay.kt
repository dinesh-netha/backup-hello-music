package com.music.hellomusic.island

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import com.music.hellomusic.R
import com.music.hellomusic.data.settings.IslandCardStyle
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** What the island's buttons do, and the two numbers it has to ask for rather than be told. */
internal interface IslandControls {
    val positionMs: Long
    val durationMs: Long
    val canSeek: Boolean
    fun togglePlay()
    fun previous()
    fun next()
    fun toggleLike()
    fun toggleShuffle()
    fun toggleRepeat()
    fun seekTo(positionMs: Long)
    fun openApp()

    /** The listener swiped the island away. */
    fun dismissed()
}

/**
 * The island's windows, its touch handling and its frame clock.
 *
 * The resting pill's window is cut close around it (Android 12+ blocks touches
 * under a larger overlay). The open card uses its own overlay [Dialog] window
 * so `Window.setBackgroundBlurRadius` can be applied on Android 12+ for Clear glass
 * without using `FLAG_BLUR_BEHIND`.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class IslandOverlay(
    private val context: Context,
    private val scene: IslandScene,
    private val controls: IslandControls,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val accessibility = context.getSystemService(AccessibilityManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val choreographer = Choreographer.getInstance()
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pill: PillView? = null
    private var cardDialog: Dialog? = null
    private var card: CardView? = null
    private var cardAttachedDirect = false
    private var layout: IslandLayout? = null

    private var open = false
    private var leaving = false
    private var covered = false
    private var lastAppliedBlurPx = -1
    private var lastAppliedCornerPx = -1

    var powerSave = false
    var onPositionTick: (() -> Unit)? = null
    var onStatusBarHeight: ((Int) -> Unit)? = null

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
    val isAnimatingWave: Boolean get() = isShowing && awake && !covered && scene.sounding && !scene.reduceMotion

    var onVisibilityChanged: () -> Unit = {}

    fun show(next: IslandLayout): Boolean {
        val attached = pill
        if (attached != null) {
            leaving = false
            scene.show()
            if (next != layout) {
                layout = next
                scene.layout = next
                runCatching { windows.updateViewLayout(attached, pillParams(next)) }
                val activeCard = card
                if (activeCard != null) {
                    val activeDialog = cardDialog
                    val tight = activeDialog != null
                    activeCard.syncLayout(next, tight)
                    if (activeDialog != null) {
                        activeDialog.window?.let { win ->
                            win.attributes = cardParams(next, tight = true)
                            win.decorView.invalidateOutline()
                        }
                    } else if (cardAttachedDirect) {
                        runCatching { windows.updateViewLayout(activeCard, cardParams(next, tight = false)) }
                    }
                }
            }
            wake()
            return true
        }
        layout = next
        scene.layout = next
        scene.closeNow()
        val view = PillView(context)
        if (runCatching { windows.addView(view, pillParams(next)) }.isFailure) return false
        pill = view
        leaving = false
        covered = false
        describe()
        scene.show()
        wake()
        return true
    }

    fun hide() {
        if (pill == null || leaving) return
        if (!awake) return release()
        leaving = true
        collapse()
        scene.hide()
        wake()
    }

    fun release() {
        choreographer.removeFrameCallback(frame)
        ticking = false
        mainHandler.removeCallbacksAndMessages(null)
        removeCard()
        pill?.let { view ->
            runCatching { windows.removeViewImmediate(view) }
        }
        pill = null
        leaving = false
        onVisibilityChanged()
    }

    fun wake() {
        if (ticking || pill == null || !awake) return
        ticking = true
        lastFrame = 0L
        choreographer.postFrameCallback(frame)
    }

    fun describe() {
        pill?.contentDescription = spokenSong
        card?.describe()
    }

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
                onPositionTick?.invoke()
            }
            val moving = scene.step(dt)
            if (leaving && scene.isGone) {
                release()
                return
            }
            if (opened != null && !open && scene.isClosed) removeCard()
            updateClearGlassBlur()
            val hidePillBehindClear = card != null && scene.config.cardStyle == IslandCardStyle.CLEAR_GLASS
            val targetPillAlpha = when {
                covered -> 0f
                hidePillBehindClear -> (1f - scene.openness * 2.2f).coerceIn(0f, 1f)
                else -> 1f
            }
            if (view.alpha != targetPillAlpha) view.alpha = targetPillAlpha
            view.invalidate()
            card?.refresh()

            val wait = when {
                moving || scene.scrub != null -> 0L
                !awake || covered -> return
                card != null && isAnimatingWave && !powerSave -> 0L
                isAnimatingWave || (card != null && scene.sounding) -> if (powerSave) SAVING_FRAME_MS else RESTING_FRAME_MS
                else -> return
            }
            ticking = true
            if (wait == 0L) choreographer.postFrameCallback(this) else choreographer.postFrameCallbackDelayed(this, wait)
        }
    }

    private fun updateClearGlassBlur() {
        val win = cardDialog?.window ?: run {
            scene.clearBlurActive = false
            return
        }
        val canCrossBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            windows.isCrossWindowBlurEnabled &&
            scene.config.cardStyle == IslandCardStyle.CLEAR_GLASS &&
            open &&
            scene.isSettledOpen

        scene.clearBlurActive = canCrossBlur
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetPx = if (canCrossBlur) {
                (scene.config.glassBlurDp * density).roundToInt().coerceIn(0, 64)
            } else {
                0
            }
            val cornerPx = scene.bodyRadius.roundToInt()
            if (targetPx != lastAppliedBlurPx || (targetPx > 0 && cornerPx != lastAppliedCornerPx)) {
                lastAppliedBlurPx = targetPx
                lastAppliedCornerPx = cornerPx
                if (targetPx > 0) {
                    val shape = GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = scene.bodyRadius
                    }
                    win.setBackgroundDrawable(shape)
                    win.setBackgroundBlurRadius(targetPx)
                } else {
                    win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                    win.setBackgroundBlurRadius(0)
                }
                win.decorView.invalidateOutline()
            }
        }
    }

    // ---- opening and closing ----

    private val autoClose = Runnable { collapse() }

    private fun expand() {
        val bounds = layout ?: return
        if (open || leaving || covered) return
        if (card == null) {
            val wantBlurDialog = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                windows.isCrossWindowBlurEnabled &&
                scene.config.cardStyle == IslandCardStyle.CLEAR_GLASS
            val view = CardView(context, bounds, tight = wantBlurDialog)
            var shownInDialog = false
            if (wantBlurDialog) {
                val dialog = runCatching {
                    Dialog(context, android.R.style.Theme_Translucent_NoTitleBar).apply {
                        window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
                        setContentView(
                            view,
                            ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                        window?.let { win ->
                            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                            win.setDimAmount(0f)
                            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                            win.attributes = cardParams(bounds, tight = true)
                            win.decorView.outlineProvider = object : ViewOutlineProvider() {
                                override fun getOutline(v: View, outline: Outline) {
                                    val r = if (scene.bodyRadius > 0f) scene.bodyRadius else bounds.expandedRadius
                                    outline.setRoundRect(0, 0, v.width, v.height, r)
                                }
                            }
                            win.decorView.clipToOutline = true
                        }
                    }
                }.getOrNull()
                if (dialog != null && runCatching { dialog.show() }.isSuccess) {
                    cardDialog = dialog
                    shownInDialog = true
                } else {
                    runCatching { dialog?.dismiss() }
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.syncLayout(bounds, false)
                }
            }
            if (!shownInDialog) {
                if (runCatching { windows.addView(view, cardParams(bounds, tight = false)) }.isFailure) return
                cardAttachedDirect = true
            } else {
                cardAttachedDirect = false
            }
            scene.inTightCardWindow = shownInDialog
            card = view
            lastAppliedBlurPx = -1
            lastAppliedCornerPx = -1
        }
        open = true
        scene.positionMs = controls.positionMs
        scene.durationMs = controls.durationMs
        scene.open()
        touched()
        wake()
    }

    fun collapse() {
        mainHandler.removeCallbacks(autoClose)
        if (!open) return
        open = false
        scene.scrub = null
        scene.clearBlurActive = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            cardDialog?.window?.let { win ->
                win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                win.setBackgroundBlurRadius(0)
            }
            lastAppliedBlurPx = 0
        }
        scene.close()
        wake()
    }

    private fun removeCard() {
        mainHandler.removeCallbacks(autoClose)
        open = false
        scene.scrub = null
        scene.clearBlurActive = false
        scene.inTightCardWindow = false
        scene.closeNow()
        cardDialog?.let { dlg -> runCatching { dlg.dismiss() } }
        cardDialog = null
        if (cardAttachedDirect) {
            card?.let { view -> runCatching { windows.removeViewImmediate(view) } }
        }
        cardAttachedDirect = false
        card = null
        lastAppliedBlurPx = -1
        lastAppliedCornerPx = -1
        pill?.let { it.alpha = if (covered) 0f else 1f }
    }

    private fun touched() {
        if (pill == null) return
        mainHandler.removeCallbacks(autoClose)
        if (!open || accessibility?.isTouchExplorationEnabled == true) return
        val sec = scene.config.autoCloseSec
        if (sec <= 0) return
        val baseMs = sec * 1000
        val wait = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            accessibility?.getRecommendedTimeoutMillis(baseMs, AccessibilityManager.FLAG_CONTENT_CONTROLS)
        } else {
            null
        }
        mainHandler.postDelayed(autoClose, (wait ?: baseMs).toLong())
    }

    // ---- windows ----

    private fun params(bounds: IslandRect, flags: Int) = WindowManager.LayoutParams(
        bounds.width.toInt(),
        bounds.height.toInt(),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        @SuppressLint("RtlHardcoded")
        gravity = Gravity.TOP or Gravity.LEFT
        x = bounds.left.toInt()
        y = bounds.top.toInt()
        title = "Hello Music island"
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
        if (covered) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0,
    ).apply { if (covered) alpha = 0f }

    private fun cardParams(layout: IslandLayout, tight: Boolean = false) =
        params(
            if (tight) layout.expandedTight else layout.expandedWindow,
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        ).apply {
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
        private var lastTapAt = 0L

        private val singleTap = Runnable {
            expand()
        }

        private val longPress = Runnable {
            handled = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            expand()
        }

        init {
            isClickable = true
            setOnClickListener {
                if (!scene.config.doubleTap) {
                    expand()
                    return@setOnClickListener
                }
                val now = SystemClock.uptimeMillis()
                if (now - lastTapAt <= DOUBLE_TAP_WINDOW_MS) {
                    mainHandler.removeCallbacks(singleTap)
                    lastTapAt = 0L
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    controls.togglePlay()
                } else {
                    lastTapAt = now
                    mainHandler.removeCallbacks(singleTap)
                    mainHandler.postDelayed(singleTap, DOUBLE_TAP_WINDOW_MS)
                }
            }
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
                    mainHandler.postDelayed(longPress, LONG_PRESS_MS)
                }
                MotionEvent.ACTION_MOVE -> if (!handled) {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (hypot(dx, dy) > slop) mainHandler.removeCallbacks(longPress)
                    if (abs(dx) > DISMISS_DP * density && abs(dx) > 2 * abs(dy)) {
                        finish()
                        controls.dismissed()
                    } else if (dy > PULL_DP * density && dy > abs(dx)) {
                        finish()
                        mainHandler.removeCallbacks(singleTap)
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
            mainHandler.removeCallbacks(longPress)
            scene.setPressed(false)
        }

        override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val liveBar = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                if (liveBar > 0) mainHandler.post { onStatusBarHeight?.invoke(liveBar) }
                val visible = insets.isVisible(WindowInsets.Type.statusBars())
                if (visible) sawStatusBar = true
                val hidden = sawStatusBar && !visible
                if (hidden != covered) post { if (isAttachedToWindow) setCovered(hidden) }
            } else {
                @Suppress("DEPRECATION")
                val liveBar = insets.systemWindowInsetTop
                if (liveBar > 0) mainHandler.post { onStatusBarHeight?.invoke(liveBar) }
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

    private inner class CardView(
        context: Context,
        private var bounds: IslandLayout,
        private var tight: Boolean,
    ) : FrameLayout(context) {
        private var window = if (tight) bounds.expandedTight else bounds.expandedWindow
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var swipeHandled = false

        private val picture = object : View(context) {
            override fun onDraw(canvas: Canvas) = scene.draw(canvas, window.left, window.top, pillOnly = false)
        }
        private val previous = Target(0) { controls.previous() }
        private val play = Target(1) { controls.togglePlay() }
        private val next = Target(2) { controls.next() }
        private val like = Target(3) { controls.toggleLike() }
        private val shuffle = Target(4) { controls.toggleShuffle() }
        private val repeat = Target(5) { controls.toggleRepeat() }
        private val song = Target(null) {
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
            addView(song)
            addView(previous)
            addView(play)
            addView(next)
            addView(like)
            addView(shuffle)
            addView(repeat)
            addView(seek)
            syncLayout(bounds, tight)
            describe()
        }

        fun syncLayout(nextBounds: IslandLayout, nextTight: Boolean = tight) {
            bounds = nextBounds
            tight = nextTight
            window = if (nextTight) nextBounds.expandedTight else nextBounds.expandedWindow
            place(song, IslandRect(0f, 0f, nextBounds.text.right, nextBounds.progress.top))
            place(previous, nextBounds.previous)
            place(play, nextBounds.play)
            place(next, nextBounds.next)
            placeOptional(like, nextBounds.like)
            placeOptional(shuffle, nextBounds.shuffle)
            placeOptional(repeat, nextBounds.repeat)
            place(seek, nextBounds.progress)
        }

        private fun placeOptional(view: View, box: IslandRect?) {
            if (box == null) {
                view.visibility = GONE
            } else {
                view.visibility = VISIBLE
                place(view, box)
            }
        }

        private fun place(view: View, box: IslandRect) {
            view.layoutParams = LayoutParams(box.width.toInt().coerceAtLeast(1), box.height.toInt().coerceAtLeast(1), Gravity.TOP or Gravity.LEFT).apply {
                leftMargin = (bounds.expanded.left - window.left + box.left).toInt()
                topMargin = (bounds.expanded.top - window.top + box.top).toInt()
            }
        }

        fun describe() {
            song.contentDescription = spokenSong
            previous.contentDescription = context.getString(R.string.widget_previous)
            next.contentDescription = context.getString(R.string.widget_next)
            play.contentDescription = context.getString(if (scene.playing) R.string.widget_pause else R.string.widget_play)
            like.contentDescription = context.getString(R.string.like)
            shuffle.contentDescription = context.getString(R.string.shuffle)
            repeat.contentDescription = context.getString(R.string.repeat)
            previous.isEnabled = scene.canPrevious
            next.isEnabled = scene.canNext
            like.isEnabled = scene.canLike
            seek.contentDescription = context.getString(R.string.dynamic_island_position)
            seek.isEnabled = controls.canSeek
        }

        fun refresh() {
            picture.elevation = if (tight || scene.clearBlurActive) 0f else SHADOW_DP * density * scene.openness
            picture.invalidateOutline()
            picture.invalidate()
        }

        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    swipeHandled = false
                    touched()
                }
                MotionEvent.ACTION_MOVE -> {
                    if (flickedUp(event)) {
                        collapse()
                        return true
                    }
                    if (scene.config.swipeTrack && !swipeHandled && swipedHorizontally(event)) {
                        return true
                    }
                }
                MotionEvent.ACTION_UP -> touched()
            }
            return false
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> collapse()
                MotionEvent.ACTION_MOVE -> {
                    if (flickedUp(event)) {
                        collapse()
                    } else if (scene.config.swipeTrack && !swipeHandled && swipedHorizontally(event)) {
                        swipeHandled = true
                        val dx = event.x - downX
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        if (dx < 0f) controls.next() else controls.previous()
                        touched()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!swipeHandled) {
                        val x = event.x + window.left
                        val y = event.y + window.top
                        if (!bounds.expanded.let { x in it.left..it.right && y in it.top..it.bottom }) collapse()
                    }
                }
            }
            return true
        }

        private fun flickedUp(event: MotionEvent): Boolean {
            val up = downY - event.y
            return up > maxOf(FLICK_DP * density, slop.toFloat()) && up > abs(event.x - downX)
        }

        private fun swipedHorizontally(event: MotionEvent): Boolean {
            val dx = abs(event.x - downX)
            val dy = abs(event.y - downY)
            return dx > maxOf(SWIPE_DP * density, slop * 2f) && dx > dy * 1.5f
        }

        private inner class Target(
            private val index: Int?,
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
                @Suppress("DEPRECATION")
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
        const val RESTING_FRAME_MS = 25L
        const val SAVING_FRAME_MS = 75L
        const val DOUBLE_TAP_WINDOW_MS = 180L
        const val LONG_PRESS_MS = 280L
        const val SEEK_STEP_MS = 10_000L

        const val DISMISS_DP = 48f
        const val PULL_DP = 10f
        const val TAP_TRAVEL_DP = 28f
        const val TAP_SLOP_DP = 16f
        const val FLICK_DP = 28f
        const val SWIPE_DP = 44f
        const val SHADOW_DP = 14f
    }
}
