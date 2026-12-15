package com.music.hellomusic.island

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.DisplayCutout
import android.view.WindowInsets
import android.view.WindowManager
import kotlin.math.max

/** Measures the phone the island has to fit: its size, its status bar and its camera. */
internal object IslandDisplay {

    /**
     * A context that can put up windows. A service has no screen of its own, and
     * from Android 11 one that asks for a window manager without saying which is
     * told so, and is handed measurements that may be another display's.
     */
    fun windowContext(context: Context): Context? {
        val display = context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val onDisplay = context.createDisplayContext(display)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            onDisplay.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else {
            onDisplay
        }
    }

    fun read(context: Context): IslandScreen {
        val windows = context.getSystemService(WindowManager::class.java)
        val density = context.resources.displayMetrics.density
        val resBar = statusBarHeight(context)
        val minFloor = (MIN_STATUS_BAR_DP * density).toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windows.maximumWindowMetrics
            val maxInsets = metrics.windowInsets
            val curInsets = runCatching { windows.currentWindowMetrics.windowInsets }.getOrNull()
            val cutout = maxInsets.displayCutout ?: curInsets?.displayCutout
            val cam = cutout?.let(::camera)
            val maxBar = maxInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            val curBar = curInsets?.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())?.top ?: 0
            val camFloor = cam?.bottom?.let { kotlin.math.ceil(it).toInt() } ?: 0
            val bar = maxOf(maxBar, curBar, resBar, cutout?.safeInsetTop ?: 0, minFloor, camFloor)
            return IslandScreen(
                width = metrics.bounds.width(),
                height = metrics.bounds.height(),
                density = density,
                statusBarHeight = bar,
                camera = cam,
            )
        }
        @Suppress("DEPRECATION")
        val display = windows.defaultDisplay
        val size = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(size)
        // Android 9 knows about cutouts but only tells a window that is already
        // on screen, so the island sits below the status bar there.
        val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) display.cutout else null
        val cam = cutout?.let(::camera)
        val camFloor = cam?.bottom?.let { kotlin.math.ceil(it).toInt() } ?: 0
        return IslandScreen(
            width = size.widthPixels,
            height = size.heightPixels,
            density = density,
            statusBarHeight = maxOf(resBar, cutout?.safeInsetTop ?: 0, minFloor, camFloor),
            camera = cam,
        )
    }

    private fun camera(cutout: DisplayCutout): IslandRect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val reported = cutout.boundingRectTop
        if (reported.isEmpty) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // The hole itself, where the maker described it. The rectangle above
            // is padded, and usually stretched up to the edge of the screen.
            cutout.cutoutPath?.let { path ->
                val exact = RectF()
                path.computeBounds(exact, true)
                val inside = !exact.isEmpty && exact.left >= reported.left - SLACK_PX &&
                    exact.right <= reported.right + SLACK_PX && exact.bottom <= reported.bottom + SLACK_PX
                if (inside) return lens(exact.left, exact.top, exact.right, exact.bottom)
            }
        }
        return lens(reported)
    }

    private fun lens(r: Rect) = lens(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())

    /**
     * A cutout taller than it is wide is a round hole whose box was drawn up to
     * the top of the screen. The lens is the square at the bottom of it.
     */
    internal fun lens(left: Float, top: Float, right: Float, bottom: Float): IslandRect {
        val width = right - left
        val height = bottom - top
        return if (height > width * TALL) {
            IslandRect(left, bottom - width, width, width)
        } else {
            IslandRect(left, top, width, height)
        }
    }

    @Suppress("DiscouragedApi", "InternalInsetResource") // the only way to ask before Android 11
    private fun statusBarHeight(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id != 0) context.resources.getDimensionPixelSize(id) else 0
    }

    private const val SLACK_PX = 2
    private const val TALL = 1.15f
    private const val MIN_STATUS_BAR_DP = 24f
}
