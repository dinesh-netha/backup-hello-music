package com.music.hellomusic.island

import com.music.hellomusic.data.settings.AppSettings
import com.music.hellomusic.data.settings.IslandCardStyle
import com.music.hellomusic.data.settings.IslandOpeningStyle
import com.music.hellomusic.data.settings.IslandWaveColor
import com.music.hellomusic.data.settings.IslandWaveStyle

/**
 * Snapshot of all Dynamic Island customisation settings, read by [IslandGeometry],
 * [IslandScene], [IslandGlass], [IslandFlow] and [IslandOverlay].
 */
internal data class IslandConfig(
    val cardStyle: IslandCardStyle = IslandCardStyle.ALBUM_COLOURS,
    val glassBlurDp: Float = AppSettings.DEFAULT_ISLAND_GLASS_BLUR_DP,
    val refraction: Float = AppSettings.DEFAULT_ISLAND_REFRACTION,
    val brightness: Float = AppSettings.DEFAULT_ISLAND_BRIGHTNESS,
    val colourStrength: Float = AppSettings.DEFAULT_ISLAND_COLOUR_STRENGTH,
    val cornerRoundness: Float = AppSettings.DEFAULT_ISLAND_CORNER_ROUNDNESS,
    val bgAnimation: Boolean = true,
    val bgSpeed: Float = 1f,
    val bassReact: Boolean = true,
    val openingStyle: IslandOpeningStyle = IslandOpeningStyle.BOUNCY,
    val pillLength: Float = 1f,
    val pillHeight: Float = 1f,
    val cardWidth: Float = 1f,
    val verticalOffsetDp: Float = 0f,
    val showLike: Boolean = false,
    val showShuffle: Boolean = false,
    val showRepeat: Boolean = false,
    val showLyrics: Boolean = false,
    val marqueeTitle: Boolean = true,
    val waveColor: IslandWaveColor = IslandWaveColor.ALBUM,
    val waveStyle: IslandWaveStyle = IslandWaveStyle.BARS,
    val doubleTap: Boolean = true,
    val swipeTrack: Boolean = true,
    val autoCloseSec: Int = AppSettings.DEFAULT_ISLAND_AUTO_CLOSE_SEC,
    val pauseLingerMin: Int = AppSettings.DEFAULT_ISLAND_PAUSE_LINGER_MIN,
) {
    companion object {
        fun fromAppSettings(): IslandConfig = IslandConfig(
            cardStyle = AppSettings.dynamicIslandCardStyle.value,
            glassBlurDp = AppSettings.dynamicIslandGlassBlurDp.value,
            refraction = AppSettings.dynamicIslandRefraction.value,
            brightness = AppSettings.dynamicIslandBrightness.value,
            colourStrength = AppSettings.dynamicIslandColourStrength.value,
            cornerRoundness = AppSettings.dynamicIslandCornerRoundness.value,
            bgAnimation = AppSettings.dynamicIslandBgAnimation.value,
            bgSpeed = AppSettings.dynamicIslandBgSpeed.value,
            bassReact = AppSettings.dynamicIslandBassReact.value,
            openingStyle = AppSettings.dynamicIslandOpeningStyle.value,
            pillLength = AppSettings.dynamicIslandPillLength.value,
            pillHeight = AppSettings.dynamicIslandPillHeight.value,
            cardWidth = AppSettings.dynamicIslandCardWidth.value,
            verticalOffsetDp = AppSettings.dynamicIslandVerticalOffsetDp.value,
            showLike = AppSettings.dynamicIslandShowLike.value,
            showShuffle = AppSettings.dynamicIslandShowShuffle.value,
            showRepeat = AppSettings.dynamicIslandShowRepeat.value,
            showLyrics = AppSettings.dynamicIslandShowLyrics.value,
            marqueeTitle = AppSettings.dynamicIslandMarqueeTitle.value,
            waveColor = AppSettings.dynamicIslandWaveColor.value,
            waveStyle = AppSettings.dynamicIslandWaveStyle.value,
            doubleTap = AppSettings.dynamicIslandDoubleTap.value,
            swipeTrack = AppSettings.dynamicIslandSwipeTrack.value,
            autoCloseSec = AppSettings.dynamicIslandAutoCloseSec.value,
            pauseLingerMin = AppSettings.dynamicIslandPauseLingerMin.value,
        )
    }
}
