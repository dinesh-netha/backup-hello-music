package com.music.hellomusic.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class IslandGeometryTest {

    /** A 1080 x 2400 phone at 2.625 density with a round camera in the middle of its status bar. */
    private fun punchHole(
        centreX: Float = 540f,
        centreY: Float = 62f,
        size: Float = 72f,
        width: Int = 1080,
        density: Float = 2.625f,
        statusBar: Int = 118,
    ) = IslandScreen(
        width, 2400, density, statusBar,
        IslandRect(centreX - size / 2f, centreY - size / 2f, size, size),
    )

    private fun IslandRect.holds(other: IslandRect) =
        left <= other.left && top <= other.top && right >= other.right && bottom >= other.bottom

    private fun IslandRect.meets(other: IslandRect) =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    @Test
    fun pillWrapsAndCentresOnTheCamera() {
        val screen = punchHole()
        val layout = IslandGeometry.layout(screen, belowStatusBar = false)
        assertTrue(layout.aroundCamera)
        val camera = screen.camera!!
        assertTrue(layout.compact.holds(camera))
        assertEquals(camera.centerX, layout.compact.centerX, 0.01f)
        assertEquals(camera.centerY, layout.compact.centerY, 0.01f)
    }

    @Test
    fun coverAndWaveformStayClearOfTheCamera() {
        val screen = punchHole()
        val layout = IslandGeometry.layout(screen, belowStatusBar = false)
        val camera = screen.camera!!.offset(-layout.compact.left, -layout.compact.top)
        assertFalse(layout.compactArt.meets(camera))
        assertFalse(layout.compactWave.meets(camera))
        assertTrue(layout.compactArt.left >= 0f && layout.compactWave.right <= layout.compact.width)
    }

    @Test
    fun teardropNotchOnTheEdgeIsStillCovered() {
        val notch = IslandRect(480f, 0f, 120f, 90f)
        val screen = IslandScreen(1080, 2340, 2.625f, 96, notch)
        val layout = IslandGeometry.layout(screen, belowStatusBar = false)
        assertTrue(layout.aroundCamera)
        assertTrue(layout.compact.top > 0f)
        assertTrue(layout.compact.bottom > notch.bottom)
        assertTrue(layout.compact.left < notch.left && layout.compact.right > notch.right)
    }

    @Test
    fun cornerCameraWideNotchAndNoCameraGoBelowTheStatusBar() {
        val corner = punchHole(centreX = 90f)
        val wide = IslandScreen(1080, 2340, 2.625f, 110, IslandRect(270f, 0f, 540f, 90f))
        val none = IslandScreen(1080, 1920, 2.625f, 63, null)
        for (screen in listOf(corner, wide, none)) {
            val layout = IslandGeometry.layout(screen, belowStatusBar = false)
            assertFalse(layout.aroundCamera)
            assertTrue(layout.compact.top >= screen.statusBarHeight)
            assertEquals(screen.width / 2f, layout.compact.centerX, 0.01f)
        }
    }

    @Test
    fun settingMovesItBelowTheStatusBar() {
        val screen = punchHole()
        val layout = IslandGeometry.layout(screen, belowStatusBar = true)
        assertFalse(layout.aroundCamera)
        assertTrue(layout.compactWindow.top >= screen.statusBarHeight)
    }

    /** The status bar swallows touches above this line, so some of the window has to be under it. */
    @Test
    fun restingWindowReachesBelowTheStatusBarToBeTapped() {
        val screen = punchHole()
        val layout = IslandGeometry.layout(screen, belowStatusBar = false)
        assertTrue(layout.compactWindow.bottom - screen.statusBarHeight >= 22f * screen.density)
    }

    /** Anything bigger takes taps meant for the app underneath. */
    @Test
    fun restingWindowStaysCloseToThePill() {
        val layout = IslandGeometry.layout(punchHole(), belowStatusBar = false)
        assertTrue(layout.compactWindow.width <= layout.compact.width + 12f * 2.625f)
        assertTrue(layout.compactWindow.height <= 70f * 2.625f)
    }

    @Test
    fun cardFitsEveryScreenAndNothingOnItCollides() {
        val screens = listOf(
            punchHole(),
            punchHole(centreX = 360f, centreY = 46f, size = 54f, width = 720, density = 2f, statusBar = 80),
            punchHole(centreX = 720f, centreY = 80f, size = 96f, width = 1440, density = 3.5f, statusBar = 145),
            punchHole(centreX = 480f, centreY = 70f, size = 80f, width = 960, density = 3f, statusBar = 130),
            IslandScreen(2208, 1840, 2.625f, 63, null),
            IslandScreen(1080, 2340, 2.625f, 110, IslandRect(340f, 0f, 400f, 100f)),
        )
        for (screen in screens) {
            val layout = IslandGeometry.layout(screen, belowStatusBar = false)
            val card = layout.expanded
            assertTrue("$screen", card.left >= 8f * screen.density && card.right <= screen.width - 8f * screen.density)
            assertTrue(layout.expandedWindow.holds(card))
            val body = IslandRect(0f, 0f, card.width, card.height)
            val parts = with(layout) { listOf(art, text, wave, progress, previous, play, next) }
            for (part in parts) assertTrue("$part in $body", body.holds(part))
            for (i in parts.indices) for (j in i + 1 until parts.size) {
                assertFalse("${parts[i]} meets ${parts[j]} on $screen", parts[i].meets(parts[j]))
            }
            assertTrue(layout.text.width > 100f * screen.density)
            if (layout.aroundCamera) {
                val camera = screen.camera!!.offset(-card.left, -card.top)
                assertFalse("title under the camera on $screen", layout.text.meets(camera))
                assertFalse("cover under the camera on $screen", layout.art.meets(camera))
                // The clock and the battery are drawn over the card.
                for (part in parts) assertTrue(card.top + part.top >= screen.statusBarHeight)
            }
        }
    }

    @Test
    fun cardOpensSlightlyBelowThePillAndTightWindowHasNoOuterMargin() {
        val screen = punchHole()
        for (below in listOf(false, true)) {
            val layout = IslandGeometry.layout(screen, belowStatusBar = below)
            assertTrue(layout.expanded.top > layout.compact.top)
            assertTrue(layout.expanded.top >= screen.statusBarHeight + 12f * screen.density)
            assertTrue(layout.expandedWindow.holds(layout.compact))
            assertTrue(layout.expandedWindow.holds(layout.expanded))
            assertTrue(layout.expandedTight.holds(layout.expanded))
            assertTrue(layout.expandedTight.width - layout.expanded.width < 2f)
            assertTrue(layout.expandedTight.height - layout.expanded.height < 2f)
        }
    }

    @Test
    fun windowsAreWholePixels() {
        val layout = IslandGeometry.layout(punchHole(centreX = 541.5f), belowStatusBar = false)
        for (w in listOf(layout.compactWindow, layout.expandedWindow, layout.expandedTight)) {
            for (v in listOf(w.left, w.top, w.width, w.height)) assertEquals(0f, abs(v - v.toInt()), 0f)
        }
    }

    @Test
    fun tallCutoutBoxIsReadAsTheHoleAtItsFoot() {
        assertEquals(IslandRect(500f, 40f, 80f, 80f), IslandDisplay.lens(500f, 0f, 580f, 120f))
        assertEquals(IslandRect(500f, 0f, 120f, 90f), IslandDisplay.lens(500f, 0f, 620f, 90f))
    }

    @Test
    fun pillLengthAndHeightRespectCameraAndClockBatteryLimits() {
        val screen = punchHole()
        val camera = screen.camera!!
        val config = IslandConfig(
            pillLength = 2.5f,
            pillHeight = 2.0f,
            verticalOffsetDp = -50f,
        )
        val layout = IslandGeometry.layout(screen, belowStatusBar = false, config = config)
        assertTrue(layout.aroundCamera)
        assertTrue(layout.compact.holds(camera))
        val camInPill = camera.offset(-layout.compact.left, -layout.compact.top)
        assertFalse(layout.compactArt.meets(camInPill))
        assertFalse(layout.compactWave.meets(camInPill))
        val reservePx = 76f * screen.density
        assertTrue(layout.compact.left >= reservePx - 0.5f)
        assertTrue(layout.compact.right <= screen.width - reservePx + 0.5f)
    }

    @Test
    fun cardWidthAndExtraControlsNeverCollide() {
        val screen = punchHole()
        val config = IslandConfig(
            cardWidth = 2.0f,
            showLike = true,
            showShuffle = true,
            showRepeat = true,
            showLyrics = true,
        )
        val layout = IslandGeometry.layout(screen, belowStatusBar = false, config = config)
        val card = layout.expanded
        assertTrue(card.left >= 12f * screen.density - 0.5f)
        assertTrue(card.right <= screen.width - 12f * screen.density + 0.5f)
        val body = IslandRect(0f, 0f, card.width, card.height)
        val parts = listOfNotNull(
            layout.art, layout.text, layout.wave, layout.lyric,
            layout.progress, layout.previous, layout.play, layout.next,
            layout.like, layout.shuffle, layout.repeat,
        )
        for (part in parts) assertTrue("$part in $body", body.holds(part))
        for (i in parts.indices) for (j in i + 1 until parts.size) {
            assertFalse("${parts[i]} meets ${parts[j]}", parts[i].meets(parts[j]))
        }
    }
}
