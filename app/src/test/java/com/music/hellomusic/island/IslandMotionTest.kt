package com.music.hellomusic.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandMotionTest {

    private fun run(spring: IslandSpring, fps: Int, seconds: Float = 2f): List<Float> {
        val values = mutableListOf<Float>()
        repeat((fps * seconds).toInt()) {
            spring.step(1f / fps)
            values += spring.value
        }
        return values
    }

    @Test
    fun opensWithASmallBounceAndSettlesExactly() {
        val spring = IslandSpring(stiffness = 300f, dampingRatio = 0.74f)
        spring.animateTo(1f)
        val path = run(spring, 120)
        assertTrue("overshoots", path.max() > 1.005f)
        // The card has 12dp of screen either side to bounce into.
        assertTrue("but stays on the screen: ${path.max()}", path.max() < 1.05f)
        assertEquals(1f, spring.value, 0f)
        assertTrue(spring.settled)
        assertFalse(spring.step(0.016f))
    }

    @Test
    fun closesWithoutGoingPastThePill() {
        val spring = IslandSpring(value = 1f, stiffness = 300f, dampingRatio = 1f)
        spring.animateTo(0f)
        assertTrue(run(spring, 60).min() >= -0.002f)
        assertEquals(0f, spring.value, 0f)
    }

    @Test
    fun looksTheSameAtEveryRefreshRate() {
        fun at(fps: Int): Float {
            val spring = IslandSpring(stiffness = 300f, dampingRatio = 0.74f)
            spring.animateTo(1f)
            repeat(fps / 10) { spring.step(1f / fps) }
            return spring.value
        }
        assertEquals(at(120), at(60), 0.01f)
        assertEquals(at(120), at(90), 0.02f)
    }

    @Test
    fun interruptedHalfwayItTurnsRoundFromWhereItIs() {
        val spring = IslandSpring(stiffness = 300f, dampingRatio = 1f)
        spring.animateTo(1f)
        repeat(8) { spring.step(1f / 120f) }
        val before = spring.value
        spring.animateTo(0f)
        spring.step(1f / 120f)
        assertEquals(before, spring.value, 0.1f)
    }

    @Test
    fun survivesALongStall() {
        val spring = IslandSpring(stiffness = 800f, dampingRatio = 0.6f)
        spring.animateTo(1f)
        repeat(60) { spring.step(5f) }
        assertEquals(1f, spring.value, 0.01f)
    }

    @Test
    fun times() {
        assertEquals("0:00", formatIslandTime(-5))
        assertEquals("0:07", formatIslandTime(7_999))
        assertEquals("3:07", formatIslandTime(187_000))
        assertEquals("1:02:09", formatIslandTime(3_729_000))
    }
}
