package com.music.hellomusic.island

/** The facts about the player that decide whether the island has a reason to exist. */
internal data class IslandPlayback(
    val hasTrack: Boolean,
    val playWhenReady: Boolean,
    /** The player is holding nothing: never prepared, stopped, or recovering from a failed stream. */
    val idle: Boolean,
    /** The queue has played to its end. The player still says it wants to play. */
    val finished: Boolean,
)

/**
 * Decides when a playback session starts and ends, as the island sees it.
 *
 * It starts when something is asked to play, not when a track is merely loaded:
 * the service restores the last queue every time it comes up, and an island over
 * the home screen for a song nobody pressed play on would be wrong. It ends when
 * playback is stopped or cleared, shortly after the queue runs out, or when it
 * has sat paused for [PAUSE_LINGER_MS].
 *
 * Swiping the island away ends it early, until play is next pressed.
 */
internal class IslandSession {

    var live = false
        private set

    /** When the silence now in progress began, on the caller's clock, and how long it may last. */
    private var quietSince: Long? = null
    private var quietAllowance = 0L
    private var dismissed = false

    fun update(playback: IslandPlayback, nowMs: Long, pauseLingerMs: Long = PAUSE_LINGER_MS): Boolean {
        when {
            // Idle while still meant to be playing is a track being retried or
            // replaced (the service recovers failed streams that way), not an end.
            !playback.hasTrack || (playback.idle && !playback.playWhenReady) -> {
                live = false
                dismissed = false
                quietSince = null
            }
            playback.finished -> quiet(nowMs, FINISH_LINGER_MS)
            playback.playWhenReady -> {
                quietSince = null
                if (!dismissed) live = true
            }
            else -> quiet(nowMs, pauseLingerMs.coerceAtLeast(0L))
        }
        return live
    }

    private fun quiet(nowMs: Long, allowance: Long) {
        // Silence of any kind means the next sound is a fresh press of play.
        dismissed = false
        if (quietSince == null || quietAllowance != allowance) {
            quietSince = nowMs
            quietAllowance = allowance
        }
        if (nowMs - (quietSince ?: nowMs) >= allowance) live = false
    }

    /** How long until a quiet session should be looked at again, or null if nothing is pending. */
    fun lingerLeft(nowMs: Long): Long? =
        quietSince?.takeIf { live }?.let { (quietAllowance - (nowMs - it)).coerceAtLeast(0L) }

    fun dismiss() {
        live = false
        dismissed = true
    }

    internal companion object {
        /** Long enough to take a call; short enough not to haunt the status bar. */
        const val PAUSE_LINGER_MS = 5 * 60 * 1000L

        /** AutoPlay can find the next song a moment after the last one ends. */
        const val FINISH_LINGER_MS = 4_000L
    }
}
