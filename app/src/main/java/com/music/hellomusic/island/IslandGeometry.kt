package com.music.hellomusic.island

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A rectangle in screen pixels. Plain Kotlin, so placement can be tested off a device. */
internal data class IslandRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f

    fun offset(dx: Float, dy: Float) = copy(left = left + dx, top = top + dy)
}

/** The screen the island is being placed on. Pixels throughout. */
internal data class IslandScreen(
    val width: Int,
    val height: Int,
    val density: Float,
    val statusBarHeight: Int,
    /** The front camera's cutout, or null where there is none or Android can't say. */
    val camera: IslandRect?,
)

/**
 * Where the island sits and how big it is in each state.
 *
 * [compact] and [expanded] are the island's own body. The two windows are what
 * Android is asked for: a little larger than the body, for the press bounce and
 * the shadow, and for [compactWindow] a lip that reaches below the status bar.
 * The lip is what makes the island tappable: the status bar is a window above
 * every app overlay, so a tap on the camera itself goes to the status bar.
 *
 * Everything from [art] down is laid out inside the expanded body, measured
 * from its top left corner.
 */
internal data class IslandLayout(
    val compact: IslandRect,
    val expanded: IslandRect,
    val compactWindow: IslandRect,
    val expandedWindow: IslandRect,
    val aroundCamera: Boolean,
    val expandedRadius: Float,
    val compactArt: IslandRect,
    val compactWave: IslandRect,
    val art: IslandRect,
    val text: IslandRect,
    val wave: IslandRect,
    val progress: IslandRect,
    val previous: IslandRect,
    val play: IslandRect,
    val next: IslandRect,
)

internal object IslandGeometry {

    fun layout(screen: IslandScreen, belowStatusBar: Boolean, aboveStatusBar: Boolean = false): IslandLayout {
        val dp = screen.density
        val camera = screen.camera?.takeIf { !belowStatusBar && it.canHostIsland(screen) }

        val compact = if (camera != null) {
            // Centred on the lens, so the ring of black is even all round it. A
            // cutout too near the top edge for that keeps a hair of screen above
            // the pill and grows downwards instead.
            var height = max(MIN_HEIGHT_DP * dp, camera.height + 2 * CAMERA_RING_DP * dp)
            var top = camera.centerY - height / 2f
            val edge = SCREEN_EDGE_DP * dp
            if (top < edge) {
                top = edge
                height = max(height, camera.bottom + CAMERA_RING_DP * dp - top)
            }
            val width = camera.width + 2 * sideWidth(height, dp)
            IslandRect(camera.centerX - width / 2f, top, width, height)
        } else {
            val height = MIN_HEIGHT_DP * dp
            val width = FREE_GAP_DP * dp + 2 * sideWidth(height, dp)
            IslandRect((screen.width - width) / 2f, screen.statusBarHeight + BELOW_BAR_GAP_DP * dp, width, height)
        }

        val inset = COMPACT_INSET_DP * dp
        val slot = compact.height - 2 * inset
        val compactArt = IslandRect(inset + COMPACT_SIDE_DP * dp, inset, slot, slot)
        val waveWidth = COMPACT_WAVE_WIDTH_DP * dp
        val compactWave = IslandRect(
            compact.width - inset - COMPACT_SIDE_DP * dp - (slot + waveWidth) / 2f,
            inset,
            waveWidth,
            slot,
        )

        // ---- expanded, measured from the body's own corner ----
        val pad = PADDING_DP * dp
        val width = min(screen.width - 2 * SCREEN_MARGIN_DP * dp, MAX_WIDTH_DP * dp)
        val artSize = ART_DP * dp
        // The status bar is drawn over the card, clock and battery and all, so
        // the card gives it the strip along its top and starts underneath.
        val contentTop = max(pad, screen.statusBarHeight + BAR_CLEARANCE_DP * dp - compact.top)
        val art = IslandRect(pad, contentTop, artSize, artSize)
        val waveW = WAVE_WIDTH_DP * dp
        val waveH = WAVE_HEIGHT_DP * dp
        val textLeft = art.right + TEXT_GAP_DP * dp
        val textHeight = TEXT_HEIGHT_DP * dp
        // Phones whose camera hangs below their status bar are rare but real.
        val cameraBottom = camera?.let { it.bottom - compact.top + CAMERA_CLEARANCE_DP * dp } ?: 0f
        val textTop = max(art.centerY - textHeight / 2f, cameraBottom)
        val text = IslandRect(
            textLeft,
            textTop,
            width - pad - waveW - TEXT_GAP_DP * dp - textLeft,
            textHeight,
        )
        val wave = IslandRect(width - pad - waveW, text.centerY - waveH / 2f, waveW, waveH)

        val progressTop = max(art.bottom, text.bottom) + ROW_GAP_DP * dp
        val progress = IslandRect(pad, progressTop, width - 2 * pad, PROGRESS_HEIGHT_DP * dp)
        val buttonTop = progress.bottom + BUTTON_GAP_DP * dp
        val button = BUTTON_DP * dp
        val play = IslandRect((width - button) / 2f, buttonTop, button, button)
        val spread = button + BUTTON_SPREAD_DP * dp
        val height = play.bottom + BOTTOM_PADDING_DP * dp

        // The card is centred on the screen, not on the lens: a lens a few
        // pixels off centre would otherwise push one side off the edge.
        val expanded = IslandRect((screen.width - width) / 2f, compact.top, width, height)

        val margin = WINDOW_MARGIN_DP * dp
        val lip = if (!aboveStatusBar && compact.top < screen.statusBarHeight) {
            screen.statusBarHeight + TOUCH_LIP_DP * dp
        } else {
            0f
        }
        val compactTop = max(0f, compact.top - margin)
        val compactWindow = IslandRect(
            compact.left - margin,
            compactTop,
            compact.width + 2 * margin,
            max(compact.bottom + margin, lip) - compactTop,
        )
        val shadow = SHADOW_ROOM_DP * dp
        val expandedLeft = max(0f, expanded.left - shadow)
        val expandedTop = max(0f, expanded.top - margin)
        val expandedWindow = IslandRect(
            expandedLeft,
            expandedTop,
            min(screen.width.toFloat(), expanded.right + shadow) - expandedLeft,
            expanded.bottom + shadow - expandedTop,
        )

        return IslandLayout(
            compact = compact,
            expanded = expanded,
            compactWindow = compactWindow.snapped(),
            expandedWindow = expandedWindow.snapped(),
            aroundCamera = camera != null,
            expandedRadius = EXPANDED_RADIUS_DP * dp,
            compactArt = compactArt,
            compactWave = compactWave,
            art = art,
            text = text,
            wave = wave,
            progress = progress,
            previous = play.offset(-spread, 0f),
            play = play,
            next = play.offset(spread, 0f),
        )
    }

    /**
     * Whether a pill can be wrapped round this cutout: near enough the middle to
     * look deliberate, and narrow enough to leave the clock and the battery
     * somewhere to be. A corner camera or a full-width notch gets the island
     * just below the status bar instead.
     */
    private fun IslandRect.canHostIsland(screen: IslandScreen): Boolean =
        width > 0f && height > 0f &&
            abs(centerX - screen.width / 2f) <= screen.width * MAX_OFF_CENTRE &&
            width <= screen.width * MAX_CAMERA_WIDTH

    /** One end of the pill: the picture or the waveform, with its breathing room. */
    private fun sideWidth(height: Float, dp: Float): Float =
        height - 2 * COMPACT_INSET_DP * dp + (COMPACT_INSET_DP + COMPACT_SIDE_DP + COMPACT_CENTRE_GAP_DP) * dp

    /**
     * Window bounds are whole pixels. Rounded outwards, so the body never loses
     * an edge to its own window.
     */
    private fun IslandRect.snapped(): IslandRect {
        val l = kotlin.math.floor(left)
        val t = kotlin.math.floor(top)
        return IslandRect(l, t, kotlin.math.ceil(right) - l, kotlin.math.ceil(bottom) - t)
    }

    private const val MIN_HEIGHT_DP = 32f
    private const val CAMERA_RING_DP = 4f
    private const val SCREEN_EDGE_DP = 3f
    /** Past [WINDOW_MARGIN_DP], so no part of the window is under the bar. */
    private const val BELOW_BAR_GAP_DP = 6f
    /** Stands in for the lens where the pill has none to make room for. */
    private const val FREE_GAP_DP = 26f
    private const val COMPACT_INSET_DP = 5f
    private const val COMPACT_SIDE_DP = 3f
    private const val COMPACT_CENTRE_GAP_DP = 8f
    private const val COMPACT_WAVE_WIDTH_DP = 20f

    private const val SCREEN_MARGIN_DP = 12f
    private const val MAX_WIDTH_DP = 392f
    private const val PADDING_DP = 18f
    private const val BAR_CLEARANCE_DP = 4f
    private const val ART_DP = 62f
    private const val TEXT_GAP_DP = 12f
    private const val TEXT_HEIGHT_DP = 42f
    private const val CAMERA_CLEARANCE_DP = 3f
    private const val WAVE_WIDTH_DP = 28f
    private const val WAVE_HEIGHT_DP = 26f
    private const val ROW_GAP_DP = 10f
    private const val PROGRESS_HEIGHT_DP = 24f
    private const val BUTTON_GAP_DP = 2f
    private const val BUTTON_DP = 52f
    private const val BUTTON_SPREAD_DP = 22f
    private const val BOTTOM_PADDING_DP = 10f
    private const val EXPANDED_RADIUS_DP = 40f

    /** Room for the press bounce round the resting pill. */
    private const val WINDOW_MARGIN_DP = 5f
    /** Room for the spring's overshoot and the shadow under the card. */
    private const val SHADOW_ROOM_DP = 26f
    /** How far the resting window reaches below the status bar to catch a tap. */
    private const val TOUCH_LIP_DP = 22f

    private const val MAX_OFF_CENTRE = 0.12f
    private const val MAX_CAMERA_WIDTH = 0.42f
}
