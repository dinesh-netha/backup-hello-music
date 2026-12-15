package com.music.hellomusic.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandColorsTest {

    private fun solid(colour: Int) = IntArray(32 * 32) { colour }

    /** Contrast of white text on [c], as WCAG defines it. */
    private fun contrast(c: Int) = 1.05f / (IslandColors.luminance(c) + 0.05f)

    @Test
    fun whiteTextReadsOnEveryCover() {
        val covers = listOf(
            solid(0xFFFFFFFF.toInt()), solid(0xFFFFFF00.toInt()), solid(0xFF00FFFF.toInt()),
            IntArray(32 * 32) { if (it % 32 < 16) 0xFFFFE0B0.toInt() else 0xFF101020.toInt() },
        )
        for (cover in covers) {
            val worst = IslandColors.backdrop(cover, 32, 32).minOf(::contrast)
            assertTrue("contrast $worst", worst >= 4.5f)
        }
    }

    @Test
    fun darkCoversAreLeftDark() {
        val out = IslandColors.backdrop(solid(0xFF101014.toInt()), 32, 32)
        assertTrue(IslandColors.luminance(out[0]) < 0.02f)
    }

    @Test
    fun backdropKeepsWhereTheColoursWere() {
        val cover = IntArray(32 * 32) { if (it % 32 < 16) 0xFFE02020.toInt() else 0xFF2040E0.toInt() }
        val out = IslandColors.backdrop(cover, 32, 32)
        val left = out[16 * 32 + 2]
        val right = out[16 * 32 + 29]
        assertTrue((left shr 16 and 0xFF) > (left and 0xFF))
        assertTrue((right and 0xFF) > (right shr 16 and 0xFF))
    }

    @Test
    fun accentIsTheVividColourAndLegibleOnBlack() {
        val mostlyGrey = IntArray(32 * 32) { if (it < 80) 0xFFD01818.toInt() else 0xFF808080.toInt() }
        val red = IslandColors.accent(mostlyGrey)
        assertTrue((red shr 16 and 0xFF) > (red and 0xFF))
        for (c in listOf(red, IslandColors.accent(solid(0xFF0000FF.toInt())), IslandColors.accent(solid(0xFF300040.toInt())))) {
            assertTrue(Integer.toHexString(c), (IslandColors.luminance(c) + 0.05f) / 0.05f >= 4.5f)
        }
    }

    @Test
    fun greyCoverGetsAWhiteWaveform() {
        assertEquals(IslandColors.NEUTRAL_ACCENT, IslandColors.accent(solid(0xFF777777.toInt())))
        assertEquals(IslandColors.NEUTRAL_ACCENT, IslandColors.accent(solid(0xFF000000.toInt())))
    }
}
