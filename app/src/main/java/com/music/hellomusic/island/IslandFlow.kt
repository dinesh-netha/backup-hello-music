package com.music.hellomusic.island

import kotlin.math.exp

/**
 * The drift of the open card's colours: how far they have flowed, and how hard
 * the music is pushing them.
 *
 * It runs on sound, not on time. Colours that went on swirling over a paused
 * song would say it was still playing, so a pause lets them coast to a stop and
 * play sets them off again from where they stopped.
 */
internal class IslandFlow {

    /** Where the colours are along their path. Only ever grows while there is sound. */
    var phase = 0f
        private set

    /** The bass, smoothed until it is a swell rather than a flicker. 0 to 1. */
    var swell = 0f
        private set

    private var pace = 0f

    /** Moves on by [dt] seconds. True while the colours are still coasting to rest. */
    fun step(
        dt: Float,
        sounding: Boolean,
        bass: Float,
        enabled: Boolean = true,
        speed: Float = 1f,
        bassReact: Boolean = true,
    ): Boolean {
        if (!enabled) {
            pace = 0f
            swell = 0f
            return false
        }
        pace += ((if (sounding) 1f else 0f) - pace) * (1f - exp(-dt / COAST_SECONDS))
        val push = if (sounding && bassReact) bass.coerceIn(0f, 1f) else 0f
        swell += (push - swell) * (1f - exp(-dt / (if (push > swell) RISE_SECONDS else FALL_SECONDS)))
        if (!sounding && pace < AT_REST) {
            pace = 0f
            swell = 0f
            return false
        }
        val effectiveSpeed = speed.coerceIn(0.25f, 2f)
        phase += dt * pace * effectiveSpeed * (DRIFT + PUSH * swell)
        return !sounding
    }

    /**
     * Starts the path again, for when nobody can see it happen. A phase left to
     * grow for days would run out of decimal places and the drift would judder.
     */
    fun rewindIfLong() {
        if (phase > LONG) phase = 0f
    }

    private companion object {
        const val COAST_SECONDS = 0.45f
        const val RISE_SECONDS = 0.07f
        const val FALL_SECONDS = 0.35f
        const val DRIFT = 0.75f
        const val PUSH = 0.9f
        const val AT_REST = 0.02f
        const val LONG = 600f
    }
}
