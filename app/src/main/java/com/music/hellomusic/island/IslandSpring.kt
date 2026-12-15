package com.music.hellomusic.island

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A damped spring stepped by the display's own frame clock.
 *
 * Interruptible, which is why this is not a ValueAnimator: closing the island
 * halfway through opening it carries on from where it is, at the speed it was
 * already moving. Steps are cut to [MAX_STEP] so the motion is the same at 60,
 * 90 and 120 Hz, and after a dropped frame.
 */
internal class IslandSpring(
    value: Float = 0f,
    private var stiffness: Float = 320f,
    private var dampingRatio: Float = 0.8f,
) {
    var value: Float = value
        private set
    var target: Float = value
        private set
    var velocity: Float = 0f
        private set

    val settled: Boolean get() = value == target && velocity == 0f

    fun tune(stiffness: Float, dampingRatio: Float) {
        this.stiffness = stiffness
        this.dampingRatio = dampingRatio
    }

    fun animateTo(target: Float) {
        this.target = target
    }

    fun snapTo(value: Float) {
        this.value = value
        target = value
        velocity = 0f
    }

    /** Moves on by [seconds]. True while there is still somewhere to go. */
    fun step(seconds: Float): Boolean {
        if (settled) return false
        // A frame clock that stopped for a while resumes; it does not catch up.
        var left = min(seconds, MAX_FRAME)
        val damping = 2f * dampingRatio * sqrt(stiffness)
        while (left > 0f) {
            val dt = min(left, MAX_STEP)
            velocity += (stiffness * (target - value) - damping * velocity) * dt
            value += velocity * dt
            left -= dt
        }
        if (abs(target - value) < REST_DISTANCE && abs(velocity) < REST_VELOCITY) snapTo(target)
        return !settled
    }

    private companion object {
        const val MAX_STEP = 0.002f
        const val MAX_FRAME = 0.05f
        const val REST_DISTANCE = 0.0008f
        const val REST_VELOCITY = 0.02f
    }
}
