package com.music.hellomusic.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SynthesizedWordTimingsTest {

    @Test
    fun `line-synced lyrics gain monotonically increasing word timings`() {
        val lines = listOf(
            LyricLine(timeMs = 1_000L, text = "Hello world"),
            LyricLine(timeMs = 3_000L, text = "Next line"),
        ).withSynthesizedWordTimings()

        assertTrue(lines[0].isWordSynced)
        assertEquals(listOf("Hello", "world"), lines[0].words.map { it.text })
        assertEquals(1_000L, lines[0].words.first().startMs)
        assertTrue(lines[0].words[0].endMs <= lines[0].words[1].startMs)
        assertEquals(3_000L, lines[0].words.last().endMs)
    }

    @Test
    fun `native word-synced lines and untimed lyrics are preserved`() {
        val nativeWord = LyricWord(1_000L, 1_500L, "Native")
        val native = listOf(LyricLine(timeMs = 1_000L, text = "Native", words = listOf(nativeWord)))
            .withSynthesizedWordTimings()
        assertEquals(listOf(nativeWord), native[0].words)

        val plain = listOf(LyricLine(timeMs = 0L, text = "Plain text"))
            .withSynthesizedWordTimings()
        assertFalse(plain[0].isWordSynced)
    }
}
