package com.music.hellomusic.playback.audio

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LevelMeterTest {

    private val levels = FloatArray(LevelMeter.BANDS)
    private val second = 1_000_000_000L
    private val rate = 48_000

    @Before
    @After
    fun reset() {
        LevelMeter.wanted = false
        // Half a minute of silence, for it to forget how loud the last test was.
        feed(FloatArray(rate * 30), 0, channels = 1)
        LevelMeter.flush()
    }

    private fun tone(hz: Double, frames: Int, gain: Float, sampleRate: Int = rate, channels: Int = 2) =
        FloatArray(frames * channels) { (sin(2 * PI * hz * (it / channels) / sampleRate) * gain).toFloat() }

    private fun feed(samples: FloatArray, startUs: Long, sampleRate: Int = rate, channels: Int = 2) =
        LevelMeter.measure(samples, samples.size / channels, channels, sampleRate, startUs)

    /** The level shown is the one whose audio is leaving the speaker, not the latest processed. */
    @Test
    fun readsWhatIsHeardNotWhatWasJustProcessed() {
        feed(tone(80.0, rate, 0.8f), 0)
        feed(FloatArray(rate * 2), 1_000_000)
        LevelMeter.clock(500_000, second)
        assertTrue(LevelMeter.read(levels, second))
        assertTrue("bass is up: ${levels[0]}", levels[0] > 0.8f)
        // A second later the same queue has reached its silence, with no new samples.
        assertTrue(LevelMeter.read(levels, 2 * second - 1))
        assertTrue("and then down: ${levels[0]}", levels[0] < 0.05f)
    }

    @Test
    fun bandsFollowPitch() {
        // Every band hears full-scale sound first, so each is judged against the same best.
        val noise = java.util.Random(7)
        feed(FloatArray(rate * 2) { noise.nextFloat() * 1.6f - 0.8f }, 0)
        feed(tone(60.0, rate, 0.25f), 1_000_000)
        LevelMeter.clock(1_500_000, second)
        assertTrue(LevelMeter.read(levels, second))
        assertEquals(0, levels.indices.maxBy { levels[it] })
        assertTrue(levels[4] < 0.1f)
        feed(tone(14_000.0, rate, 0.25f), 2_000_000)
        LevelMeter.clock(2_500_000, second)
        assertTrue(LevelMeter.read(levels, second))
        assertEquals(4, levels.indices.maxBy { levels[it] })
    }

    @Test
    fun levelsStayInRange() {
        feed(FloatArray(rate) { if (it % 2 == 0) 4f else -4f }, 0)
        LevelMeter.clock(300_000, second)
        assertTrue(LevelMeter.read(levels, second))
        for (level in levels) assertTrue(level in 0f..1f)
    }

    @Test
    fun seekForgetsWhatWasQueued() {
        feed(tone(80.0, rate, 0.8f), 0)
        LevelMeter.clock(500_000, second)
        LevelMeter.flush()
        assertFalse(LevelMeter.read(levels, second))
    }

    @Test
    fun nothingToSayOnceTheSinkGoesQuiet() {
        feed(tone(80.0, rate, 0.8f), 0)
        LevelMeter.clock(500_000, second)
        assertFalse("clock is stale", LevelMeter.read(levels, 3 * second))
        LevelMeter.clock(5_000_000, 3 * second)
        assertFalse("past the last sample", LevelMeter.read(levels, 3 * second))
    }

    @Test
    fun hiResSurroundAndMono() {
        feed(tone(80.0, 192_000, 0.5f, sampleRate = 192_000, channels = 6), 0, 192_000, channels = 6)
        LevelMeter.clock(500_000, second)
        assertTrue(LevelMeter.read(levels, second))
        assertTrue(levels[0] > 0.7f)
        LevelMeter.flush()
        feed(tone(80.0, 44_100, 0.5f, sampleRate = 44_100, channels = 1), 0, 44_100, channels = 1)
        LevelMeter.clock(500_000, second)
        assertTrue(LevelMeter.read(levels, second))
    }

    /** It listens on the way past; it must never change what is played. */
    @Test
    fun leavesTheSamplesAlone() {
        val samples = tone(440.0, 4_096, 0.5f)
        val before = samples.copyOf()
        feed(samples, 0)
        assertTrue(samples.contentEquals(before))
    }
}
