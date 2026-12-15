package com.music.hellomusic.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandFlowTest {

    private val flow = IslandFlow()

    private fun run(seconds: Float, sounding: Boolean, bass: Float = 0.5f, fps: Int = 60): Boolean {
        var moving = false
        repeat((seconds * fps).toInt()) { moving = flow.step(1f / fps, sounding, bass) }
        return moving
    }

    @Test
    fun nothingMovesBeforeThereIsSound() {
        assertFalse(run(1f, sounding = false))
        assertEquals(0f, flow.phase, 0f)
    }

    @Test
    fun coloursFlowWithTheMusic() {
        run(1f, sounding = true)
        val first = flow.phase
        run(1f, sounding = true)
        assertTrue(first > 0.2f)
        assertTrue(flow.phase > first + 0.5f)
    }

    @Test
    fun bassPushesThemHarder() {
        val quiet = IslandFlow()
        repeat(120) {
            quiet.step(1f / 60, sounding = true, bass = 0f)
            flow.step(1f / 60, sounding = true, bass = 1f)
        }
        assertTrue(flow.phase > quiet.phase * 1.5f)
        assertTrue(flow.swell > 0.9f && quiet.swell == 0f)
    }

    /** It must come to a full stop, or a paused card would keep the screen drawing. */
    @Test
    fun pauseCoastsToACompleteStopAndPlayCarriesOn() {
        run(2f, sounding = true)
        val paused = flow.phase
        assertTrue(flow.step(1f / 60, sounding = false, bass = 0f))
        assertFalse(run(3f, sounding = false))
        val rested = flow.phase
        assertTrue(rested > paused && rested < paused + 1f)
        run(1f, sounding = false)
        assertEquals(rested, flow.phase, 0f)
        run(1f, sounding = true)
        assertTrue(flow.phase > rested)
    }

    @Test
    fun sameAtEveryRefreshRate() {
        val fast = IslandFlow()
        repeat(240) { fast.step(1f / 120, sounding = true, bass = 0.5f) }
        run(2f, sounding = true)
        assertEquals(fast.phase, flow.phase, 0.03f)
    }
}
