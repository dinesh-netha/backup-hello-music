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
 */
internal data class IslandLayout(
    val compact: IslandRect,
    val expanded: IslandRect,
    val compactWindow: IslandRect,
    val expandedWindow: IslandRect,
    val expandedTight: IslandRect,
    val aroundCamera: Boolean,
    val expandedRadius: Float,
    val compactArt: IslandRect,
    val compactWave: IslandRect,
    val art: IslandRect,
    val text: IslandRect,
    val wave: IslandRect,
    val lyric: IslandRect?,
    val progress: IslandRect,
    val previous: IslandRect,
    val play: IslandRect,
    val next: IslandRect,
    val like: IslandRect?,
    val shuffle: IslandRect?,
    val repeat: IslandRect?,
)

internal object IslandGeometry {

    fun layout(
        screen: IslandScreen,
        belowStatusBar: Boolean,
        config: IslandConfig = IslandConfig(),
    ): IslandLayout {
        val dp = screen.density
        val camera = screen.camera?.takeIf { !belowStatusBar && it.canHostIsland(screen) }

        val lengthScale = config.pillLength.coerceIn(MIN_PILL_LENGTH, MAX_PILL_LENGTH)
        val heightScale = config.pillHeight.coerceIn(MIN_PILL_HEIGHT, MAX_PILL_HEIGHT)
        val widthScale = config.cardWidth.coerceIn(MIN_CARD_WIDTH_SCALE, MAX_CARD_WIDTH_SCALE)
        val roundness = config.cornerRoundness.coerceIn(MIN_CORNER_ROUNDNESS, MAX_CORNER_ROUNDNESS)
        val vOffsetPx = config.verticalOffsetDp.coerceIn(MIN_VERTICAL_OFFSET_DP, MAX_VERTICAL_OFFSET_DP) * dp

        val clockBatteryReserve = CLOCK_BATTERY_RESERVE_DP * dp

        val compact = if (camera != null) {
            var height = max(MIN_HEIGHT_DP * dp * heightScale, camera.height + 2 * CAMERA_RING_DP * dp)
            val maxHeight = max(height, screen.statusBarHeight + 12f * dp)
            height = min(height, maxHeight)

            val edge = SCREEN_EDGE_DP * dp
            val rawTop = camera.centerY - height / 2f + vOffsetPx
            var top = max(edge, rawTop)
            // Keep the camera covered inside the pill when wrapping around it.
            if (top > camera.top - CAMERA_RING_DP * dp) {
                top = max(edge, camera.top - CAMERA_RING_DP * dp)
            }
            if (top + height < camera.bottom + CAMERA_RING_DP * dp) {
                height = max(height, camera.bottom + CAMERA_RING_DP * dp - top)
            }

            val baseWing = sideWidth(height, dp)
            val scaledWing = baseWing * lengthScale
            val minPillWidth = camera.width + 2 * baseWing
            // Limit width so pill never reaches clock or battery on either side.
            val maxSymmetricHalf = max(
                minPillWidth / 2f,
                min(camera.centerX - clockBatteryReserve, screen.width - clockBatteryReserve - camera.centerX),
            )
            val width = (camera.width + 2 * scaledWing).coerceIn(minPillWidth, maxSymmetricHalf * 2f)
            IslandRect(camera.centerX - width / 2f, top, width, height)
        } else {
            val height = (MIN_HEIGHT_DP * dp * heightScale).coerceIn(28f * dp, 44f * dp)
            val baseWidth = FREE_GAP_DP * dp + 2 * sideWidth(height, dp)
            val maxFreeWidth = max(baseWidth, screen.width - 2 * clockBatteryReserve)
            val width = (baseWidth * lengthScale).coerceIn(baseWidth * 0.85f, maxFreeWidth)
            val minTop = screen.statusBarHeight + 2f * dp
            val top = max(minTop, screen.statusBarHeight + BELOW_BAR_GAP_DP * dp + vOffsetPx)
            IslandRect((screen.width - width) / 2f, top, width, height)
        }

        val inset = COMPACT_INSET_DP * dp
        val slot = (compact.height - 2 * inset).coerceAtLeast(12f * dp)
        val sidePad = inset + COMPACT_SIDE_DP * dp
        val waveWidth = COMPACT_WAVE_WIDTH_DP * dp

        // Keep cover and waveform strictly clear of the camera cutout.
        val maxLeftArtX = if (camera != null) {
            max(sidePad, camera.left - compact.left - CAMERA_CLEARANCE_DP * dp - slot)
        } else {
            sidePad
        }
        val compactArt = IslandRect(min(sidePad, maxLeftArtX), inset, slot, slot)

        val defaultWaveLeft = compact.width - inset - COMPACT_SIDE_DP * dp - (slot + waveWidth) / 2f
        val minRightWaveX = if (camera != null) {
            max(defaultWaveLeft, camera.right - compact.left + CAMERA_CLEARANCE_DP * dp)
        } else {
            defaultWaveLeft
        }
        val compactWaveLeft = min(compact.width - sidePad - waveWidth, minRightWaveX)
        val compactWave = IslandRect(compactWaveLeft, inset, waveWidth, slot)

        // ---- expanded, measured from the body's own corner ----
        val expandedTopPos = if (camera != null) {
            max(
                compact.top + OPEN_DROP_DP * dp,
                screen.statusBarHeight + OPEN_BELOW_BAR_DP * dp + max(0f, vOffsetPx),
            )
        } else {
            compact.top + OPEN_DROP_DP * dp
        }
        val pad = PADDING_DP * dp
        val maxCardWidth = screen.width - 2 * SCREEN_MARGIN_DP * dp
        val minCardWidth = min(maxCardWidth, MIN_CARD_WIDTH_DP * dp)
        val width = (min(maxCardWidth, MAX_WIDTH_DP * dp) * widthScale).coerceIn(minCardWidth, maxCardWidth)
        val artSize = ART_DP * dp
        val contentTop = max(pad, screen.statusBarHeight + BAR_CLEARANCE_DP * dp - expandedTopPos)
        val art = IslandRect(pad, contentTop, artSize, artSize)
        val waveW = WAVE_WIDTH_DP * dp
        val waveH = WAVE_HEIGHT_DP * dp
        val textLeft = art.right + TEXT_GAP_DP * dp
        val textHeight = TEXT_HEIGHT_DP * dp
        val cameraBottom = camera?.let { max(0f, it.bottom - expandedTopPos + CAMERA_CLEARANCE_DP * dp) } ?: 0f
        val textTop = max(art.centerY - textHeight / 2f, cameraBottom)
        val text = IslandRect(
            textLeft,
            textTop,
            (width - pad - waveW - TEXT_GAP_DP * dp - textLeft).coerceAtLeast(80f * dp),
            textHeight,
        )
        val wave = IslandRect(width - pad - waveW, text.centerY - waveH / 2f, waveW, waveH)

        val lyric = if (config.showLyrics) {
            val lyricTop = max(art.bottom, text.bottom) + LYRIC_TOP_GAP_DP * dp
            IslandRect(pad, lyricTop, width - 2 * pad, LYRIC_HEIGHT_DP * dp)
        } else {
            null
        }

        val progressTop = (lyric?.bottom ?: max(art.bottom, text.bottom)) + ROW_GAP_DP * dp
        val progress = IslandRect(pad, progressTop, width - 2 * pad, PROGRESS_HEIGHT_DP * dp)
        val buttonTop = progress.bottom + BUTTON_GAP_DP * dp
        val button = BUTTON_DP * dp
        val play = IslandRect((width - button) / 2f, buttonTop, button, button)
        val spread = button + BUTTON_SPREAD_DP * dp
        val previous = play.offset(-spread, 0f)
        val next = play.offset(spread, 0f)

        val sideBtnSize = SECONDARY_BUTTON_DP * dp
        val sideBtnTop = play.centerY - sideBtnSize / 2f
        val like = if (config.showLike) {
            IslandRect(pad, sideBtnTop, sideBtnSize, sideBtnSize)
        } else {
            null
        }
        val repeat = if (config.showRepeat) {
            IslandRect(width - pad - sideBtnSize, sideBtnTop, sideBtnSize, sideBtnSize)
        } else {
            null
        }
        val shuffle = if (config.showShuffle) {
            val x = if (repeat != null) {
                repeat.left - sideBtnSize - SECONDARY_GAP_DP * dp
            } else {
                width - pad - sideBtnSize
            }
            IslandRect(x, sideBtnTop, sideBtnSize, sideBtnSize)
        } else {
            null
        }

        val height = play.bottom + BOTTOM_PADDING_DP * dp
        val expanded = IslandRect((screen.width - width) / 2f, expandedTopPos, width, height)
        val expandedRadius = (EXPANDED_RADIUS_DP * dp * roundness).coerceIn(14f * dp, min(width, height) / 2f)

        val margin = WINDOW_MARGIN_DP * dp
        val lip = if (compact.top < screen.statusBarHeight) screen.statusBarHeight + TOUCH_LIP_DP * dp else 0f
        val compactTop = max(0f, compact.top - margin)
        val compactWindow = IslandRect(
            compact.left - margin,
            compactTop,
            compact.width + 2 * margin,
            max(compact.bottom + margin, lip) - compactTop,
        )
        val shadow = SHADOW_ROOM_DP * dp
        val expandedLeft = max(0f, expanded.left - shadow)
        val expandedWindowTop = max(0f, min(compact.top, expanded.top) - margin)
        val expandedWindow = IslandRect(
            expandedLeft,
            expandedWindowTop,
            min(screen.width.toFloat(), expanded.right + shadow) - expandedLeft,
            expanded.bottom + shadow - expandedWindowTop,
        )

        return IslandLayout(
            compact = compact,
            expanded = expanded,
            compactWindow = compactWindow.snapped(),
            expandedWindow = expandedWindow.snapped(),
            expandedTight = expanded.snapped(),
            aroundCamera = camera != null,
            expandedRadius = expandedRadius,
            compactArt = compactArt,
            compactWave = compactWave,
            art = art,
            text = text,
            wave = wave,
            lyric = lyric,
            progress = progress,
            previous = previous,
            play = play,
            next = next,
            like = like,
            shuffle = shuffle,
            repeat = repeat,
        )
    }

    private fun IslandRect.canHostIsland(screen: IslandScreen): Boolean =
        width > 0f && height > 0f &&
            abs(centerX - screen.width / 2f) <= screen.width * MAX_OFF_CENTRE &&
            width <= screen.width * MAX_CAMERA_WIDTH

    private fun sideWidth(height: Float, dp: Float): Float =
        height - 2 * COMPACT_INSET_DP * dp + (COMPACT_INSET_DP + COMPACT_SIDE_DP + COMPACT_CENTRE_GAP_DP) * dp

    private fun IslandRect.snapped(): IslandRect {
        val l = kotlin.math.floor(left)
        val t = kotlin.math.floor(top)
        return IslandRect(l, t, kotlin.math.ceil(right) - l, kotlin.math.ceil(bottom) - t)
    }

    private const val MIN_HEIGHT_DP = 36f
    private const val CAMERA_RING_DP = 4f
    private const val SCREEN_EDGE_DP = 3f
    private const val BELOW_BAR_GAP_DP = 6f
    private const val OPEN_DROP_DP = 16f
    private const val OPEN_BELOW_BAR_DP = 16f
    private const val FREE_GAP_DP = 26f
    private const val COMPACT_INSET_DP = 5f
    private const val COMPACT_SIDE_DP = 3f
    private const val COMPACT_CENTRE_GAP_DP = 8f
    private const val COMPACT_WAVE_WIDTH_DP = 20f
    private const val CLOCK_BATTERY_RESERVE_DP = 76f

    private const val SCREEN_MARGIN_DP = 12f
    private const val MIN_CARD_WIDTH_DP = 280f
    private const val MAX_WIDTH_DP = 392f
    private const val PADDING_DP = 18f
    private const val BAR_CLEARANCE_DP = 4f
    private const val ART_DP = 62f
    private const val TEXT_GAP_DP = 12f
    private const val TEXT_HEIGHT_DP = 42f
    private const val CAMERA_CLEARANCE_DP = 3f
    private const val WAVE_WIDTH_DP = 28f
    private const val WAVE_HEIGHT_DP = 26f
    private const val LYRIC_TOP_GAP_DP = 6f
    private const val LYRIC_HEIGHT_DP = 18f
    private const val ROW_GAP_DP = 10f
    private const val PROGRESS_HEIGHT_DP = 24f
    private const val BUTTON_GAP_DP = 2f
    private const val BUTTON_DP = 52f
    private const val BUTTON_SPREAD_DP = 22f
    private const val SECONDARY_BUTTON_DP = 30f
    private const val SECONDARY_GAP_DP = 6f
    private const val BOTTOM_PADDING_DP = 10f
    private const val EXPANDED_RADIUS_DP = 40f

    private const val WINDOW_MARGIN_DP = 5f
    private const val SHADOW_ROOM_DP = 26f
    private const val TOUCH_LIP_DP = 24f

    private const val MAX_OFF_CENTRE = 0.12f
    private const val MAX_CAMERA_WIDTH = 0.42f

    const val MIN_PILL_LENGTH = 0.75f
    const val MAX_PILL_LENGTH = 1.35f
    const val MIN_PILL_HEIGHT = 0.85f
    const val MAX_PILL_HEIGHT = 1.25f
    const val MIN_CARD_WIDTH_SCALE = 0.82f
    const val MAX_CARD_WIDTH_SCALE = 1.05f
    const val MIN_VERTICAL_OFFSET_DP = -8f
    const val MAX_VERTICAL_OFFSET_DP = 24f
    const val MIN_CORNER_ROUNDNESS = 0.5f
    const val MAX_CORNER_ROUNDNESS = 1.35f
}
