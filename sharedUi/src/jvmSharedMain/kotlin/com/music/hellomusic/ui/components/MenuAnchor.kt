package com.music.hellomusic.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/**
 * Optional anchor ID supplied by a parent glass container (such as the player's
 * [com.music.hellomusic.ui.player.GlassDiscPair]) so the parent knows when its
 * trailing 3-dots trigger has detached into the morphing Liquid Glass menu.
 */
val LocalMenuAnchorId = compositionLocalOf<Int?> { null }

/**
 * Where the ⋮ or ⋯ that opened a menu sits, so the menu can morph directly out
 * of that button and collapse smoothly back into it.
 *
 * The counterpart to [LongPressOrigin] for a tap: a single slot, written when
 * a finger lands on the button and read by the menu's host in the click that
 * follows. Every ⋮ opens its menu through the same callback a hold does, so
 * the host asks [consume] rather than having bounds threaded through every
 * list. The timestamp keeps a press that never became a click — dragged off,
 * or a scroll that started on the button — from being claimed by a later,
 * unrelated opening.
 */
object MenuAnchor {
    private val nextIdCounter = AtomicInteger(1)
    private var bounds: Rect? = null
    private var recordedId: Int = 0
    private var recordedVertical: Boolean = false
    private var recordedAt: Long = 0L

    /** Metadata of the most recently consumed anchor, paired with its [Rect]. */
    var lastConsumedBounds: Rect? = null
        private set
    var lastConsumedId: Int = 0
        private set
    var lastConsumedVertical: Boolean = false
        private set

    /**
     * ID of the trigger button currently morphed into an open or closing
     * [IosMenuPopover], or `0` when none is active. Read inside `graphicsLayer`
     * so hiding and restoring the static trigger causes zero recomposition.
     */
    var activeId: Int by mutableIntStateOf(0)
        private set

    /**
     * ID of the trigger button currently pressed (or holding its press highlight
     * for ~60ms after release until the morph begins), so the glass button
     * brightens immediately on touch and stays lit until the morph takes over.
     */
    var pressedId: Int by mutableIntStateOf(0)
        private set

    fun nextId(): Int = nextIdCounter.getAndIncrement()

    internal fun record(id: Int, bounds: Rect, vertical: Boolean) {
        this.recordedId = id
        this.bounds = bounds
        this.recordedVertical = vertical
        this.recordedAt = System.nanoTime()
    }

    internal fun setPressed(id: Int) {
        pressedId = id
    }

    internal fun clearPressed(id: Int) {
        if (pressedId == id) pressedId = 0
    }

    /** The button this opening was a tap on, in window coordinates, or null. */
    fun consume(): Rect? {
        val fresh = System.nanoTime() - recordedAt < FRESH_NANOS
        val anchor = bounds?.takeIf { fresh }
        if (anchor != null) {
            lastConsumedBounds = anchor
            lastConsumedId = recordedId
            lastConsumedVertical = recordedVertical
        } else {
            lastConsumedBounds = null
            lastConsumedId = 0
            lastConsumedVertical = false
        }
        bounds = null
        return anchor
    }

    fun setActive(id: Int) {
        if (activeId != id) activeId = id
        if (pressedId == id) pressedId = 0
    }

    fun clearActive(id: Int) {
        if (id != 0 && activeId == id) activeId = 0
    }

    private const val FRESH_NANOS = 3_000_000_000L
    internal const val PRESS_HOLD_AFTER_RELEASE_MS = 65L
}

/**
 * Marks this — a ⋮ or ⋯ button — as what a menu morphs out of: its bounds go to
 * [MenuAnchor] the moment it is pressed, its glass surface brightens while
 * pressed and stays lit until the morph starts (~60ms after release), and its
 * static glyph hides in the GPU layer while the morphing Liquid Glass container
 * has taken over its circle.
 *
 * @param vertical True for vertical three-dots (`⋮`) triggers such as
 *   [RowMoreButton]; false for horizontal three-dots (`⋯`) triggers.
 */
@Composable
fun Modifier.menuAnchor(vertical: Boolean = false): Modifier {
    val inheritedId = LocalMenuAnchorId.current
    val anchorId = remember(inheritedId) { inheritedId ?: MenuAnchor.nextId() }
    val anchor = remember { AnchorCoordinates() }
    return this
        .onPlaced { anchor.coordinates = it }
        .graphicsLayer {
            val isCompactButton = size.width <= 96.dp.toPx()
            alpha = if (isCompactButton && MenuAnchor.activeId == anchorId) 0f else 1f
        }
        .drawWithContent {
            drawContent()
            if (size.width <= 96.dp.toPx() && MenuAnchor.pressedId == anchorId && MenuAnchor.activeId != anchorId) {
                // Press feedback: button glass brightens and stays lit until morph starts.
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = size.minDimension * 0.5f,
                )
            }
        }
        .pointerInput(anchorId, vertical) {
            kotlinx.coroutines.coroutineScope {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    anchor.coordinates?.takeIf { it.isAttached }?.let {
                        MenuAnchor.record(anchorId, it.boundsInWindow(), vertical)
                    }
                    MenuAnchor.setPressed(anchorId)
                    val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    if (up != null) {
                        // Keep the button lit through the ~60ms pre-morph hold after release.
                        launch {
                            delay(MenuAnchor.PRESS_HOLD_AFTER_RELEASE_MS)
                            MenuAnchor.clearPressed(anchorId)
                        }
                    } else {
                        MenuAnchor.clearPressed(anchorId)
                    }
                }
            }
        }
}

private class AnchorCoordinates {
    var coordinates: LayoutCoordinates? = null
}

/**
 * Leaves this — a row's ⋮ — out of the picture a hold takes of its row (see
 * [longPressMenuClickable]): the lifted row is the thing the menu is about,
 * and a ⋮ on it would offer the very menu already open under it.
 *
 * Not just hidden but given no width for as long as the picture is being
 * taken, so what sat beside it — a duration, a download mark — closes up to
 * the row's edge as it would on a row with no ⋮, instead of stopping short
 * of a blank space. It has to be the outermost of the button's modifiers to
 * do that: a fixed size outside it would hold the width open.
 */
@Composable
fun Modifier.leftOutOfHeldPicture(): Modifier {
    val position = remember { HeldPosition() }
    return this
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            // Only read while a hold is being captured, and only the held
            // row's own button is inside what it covers.
            val capturing = LongPressOrigin.capturing
            if (capturing != null && position.center?.let(capturing::contains) == true) {
                layout(0, placeable.height) {}
            } else {
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
        }
        // Kept from the last time it was placed: while collapsed it isn't.
        .onPlaced { position.center = it.boundsInWindow().center }
}

private class HeldPosition {
    var center: Offset? = null
}
