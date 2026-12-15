package com.music.hellomusic.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandSessionTest {

    private val session = IslandSession()
    private val playing = IslandPlayback(hasTrack = true, playWhenReady = true, idle = false, finished = false)
    private val paused = playing.copy(playWhenReady = false)
    private val restored = IslandPlayback(hasTrack = true, playWhenReady = false, idle = true, finished = false)
    private val cleared = IslandPlayback(hasTrack = false, playWhenReady = false, idle = true, finished = false)

    @Test
    fun restoredQueueNobodyPlayedShowsNothing() {
        assertFalse(session.update(restored, 0))
        assertFalse(session.update(paused, 10))
    }

    @Test
    fun startsWithPlayAndEndsWithStop() {
        assertTrue(session.update(playing, 0))
        assertFalse(session.update(restored, 10))
        assertTrue(session.update(playing, 20))
        assertFalse(session.update(cleared, 30))
    }

    @Test
    fun pauseLingersThenEnds() {
        session.update(playing, 0)
        assertTrue(session.update(paused, 1_000))
        assertEquals(IslandSession.PAUSE_LINGER_MS, session.lingerLeft(1_000))
        assertTrue(session.update(paused, IslandSession.PAUSE_LINGER_MS))
        assertFalse(session.update(paused, 1_000 + IslandSession.PAUSE_LINGER_MS))
        assertNull(session.lingerLeft(1_000 + IslandSession.PAUSE_LINGER_MS))
        assertTrue(session.update(playing, 2_000 + IslandSession.PAUSE_LINGER_MS))
    }

    /** At the end of a queue the player stops with playWhenReady still true. */
    @Test
    fun finishedQueueEndsSoonEvenThoughThePlayerStillWantsToPlay() {
        val finished = playing.copy(finished = true)
        session.update(playing, 0)
        assertTrue(session.update(finished, 100))
        assertFalse(session.update(finished, 100 + IslandSession.FINISH_LINGER_MS))
    }

    @Test
    fun autoplayFindingMoreKeepsItUp() {
        session.update(playing, 0)
        session.update(playing.copy(finished = true), 100)
        assertTrue(session.update(playing, 2_000))
        assertNull(session.lingerLeft(2_000))
    }

    @Test
    fun failedStreamBeingRetriedIsNotAnEnd() {
        session.update(playing, 0)
        assertTrue(session.update(playing.copy(idle = true), 100))
    }

    @Test
    fun swipedAwayStaysAwayUntilPlayIsPressedAgain() {
        session.update(playing, 0)
        session.dismiss()
        assertFalse(session.live)
        assertFalse(session.update(playing, 100))
        assertFalse(session.update(paused, 200))
        assertTrue(session.update(playing, 300))
    }
}
