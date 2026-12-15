package com.music.hellomusic.island

import com.music.hellomusic.data.settings.AppSettings
import com.music.hellomusic.data.settings.IslandCardStyle
import com.music.hellomusic.data.settings.IslandOpeningStyle
import com.music.hellomusic.data.settings.IslandWaveColor
import com.music.hellomusic.data.settings.IslandWaveStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandSettingsTest {

    @Test
    fun defaultsMatchLiquidGlassAndIslandSpec() {
        val config = IslandConfig()
        assertEquals(IslandCardStyle.ALBUM_COLOURS, config.cardStyle)
        assertEquals(AppSettings.DEFAULT_ISLAND_GLASS_BLUR_DP, config.glassBlurDp, 0.001f)
        assertEquals(8f, config.glassBlurDp, 0.001f)
        assertEquals(0.5f, config.refraction, 0.001f)
        assertEquals(0.4f, config.brightness, 0.001f)
        assertEquals(1f, config.colourStrength, 0.001f)
        assertEquals(1f, config.cornerRoundness, 0.001f)
        assertTrue(config.bgAnimation)
        assertEquals(1f, config.bgSpeed, 0.001f)
        assertTrue(config.bassReact)
        assertEquals(IslandOpeningStyle.BOUNCY, config.openingStyle)
        assertEquals(1f, config.pillLength, 0.001f)
        assertEquals(1f, config.pillHeight, 0.001f)
        assertEquals(1f, config.cardWidth, 0.001f)
        assertEquals(0f, config.verticalOffsetDp, 0.001f)
        assertFalse(config.showLike)
        assertFalse(config.showShuffle)
        assertFalse(config.showRepeat)
        assertFalse(config.showLyrics)
        assertTrue(config.marqueeTitle)
        assertEquals(IslandWaveColor.ALBUM, config.waveColor)
        assertEquals(IslandWaveStyle.BARS, config.waveStyle)
        assertTrue(config.doubleTap)
        assertTrue(config.swipeTrack)
        assertEquals(7, config.autoCloseSec)
        assertEquals(5, config.pauseLingerMin)
    }
}
