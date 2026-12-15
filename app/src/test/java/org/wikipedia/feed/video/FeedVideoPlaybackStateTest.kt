package org.wikipedia.feed.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FeedVideoPlaybackStateTest {
    private lateinit var state: FeedVideoPlaybackState

    @Before
    fun setUp() {
        state = FeedVideoPlaybackState()
        state.isHostResumed = true
    }

    @Test
    fun testFirstVideoVisibleEnoughToStartBecomesActive() {
        state.onVisibilityChanged(FIRST, isVisibleEnoughToKeepPlaying = true)
        assertNull(state.activeVideoKey)

        state.onVisibilityChanged(FIRST, isVisibleEnoughToStart = true)
        state.onVisibilityChanged(SECOND, isVisibleEnoughToKeepPlaying = true, isVisibleEnoughToStart = true)
        assertEquals(FIRST, state.activeVideoKey)
        assertTrue(state.shouldPlay(FIRST))
        assertFalse(state.shouldPlay(SECOND))
    }

    @Test
    fun testSeekWithoutPlayerIsRememberedForEachVideo() {
        assertEquals(0L, state.positionOf(FIRST))

        state.seekTo(FIRST, 42_000L)
        assertEquals(42_000L, state.positionOf(FIRST))
        assertEquals(0L, state.positionOf(SECOND))
    }

    @Test
    fun testActiveVideoKeepsPlayingUntilMostlyOutOfView() {
        showFully(FIRST)
        state.onVisibilityChanged(FIRST, isVisibleEnoughToStart = false)
        assertEquals(FIRST, state.activeVideoKey)

        state.onVisibilityChanged(FIRST, isVisibleEnoughToKeepPlaying = false)
        assertNull(state.activeVideoKey)
    }

    @Test
    fun testNextVideoTakesOverOnceActiveVideoScrollsAway() {
        showFully(FIRST)
        showFully(SECOND)
        assertEquals(FIRST, state.activeVideoKey)

        state.onVisibilityChanged(FIRST, isVisibleEnoughToStart = false)
        assertEquals(SECOND, state.activeVideoKey)
    }

    @Test
    fun testRemovedVideoStopsBeingActive() {
        showFully(FIRST)
        state.onVideoRemoved(FIRST)
        assertNull(state.activeVideoKey)
    }

    @Test
    fun testNothingPlaysWhileHostIsNotResumed() {
        showFully(FIRST)
        state.isHostResumed = false
        assertFalse(state.shouldPlay(FIRST))
    }

    @Test
    fun testVideoPausedByUserStaysPausedUntilPlayedAgain() {
        showFully(FIRST)
        state.pause(FIRST)
        assertFalse(state.shouldPlay(FIRST))

        state.onVisibilityChanged(FIRST, isVisibleEnoughToStart = false, isVisibleEnoughToKeepPlaying = false)
        showFully(FIRST)
        assertFalse(state.shouldPlay(FIRST))

        state.play(FIRST)
        assertTrue(state.shouldPlay(FIRST))
    }

    @Test
    fun testPlayingVideoByHandMakesItActive() {
        showFully(FIRST)
        showFully(SECOND)
        state.play(SECOND)
        assertEquals(SECOND, state.activeVideoKey)
        assertFalse(state.shouldPlay(FIRST))
    }

    @Test
    fun testWithoutAutoplayOnlyVideosStartedByUserPlay() {
        state.isAutoplayEnabled = false
        showFully(FIRST)
        assertFalse(state.shouldPlay(FIRST))

        state.play(FIRST)
        assertTrue(state.shouldPlay(FIRST))
    }

    @Test
    fun testMuteIsToggled() {
        assertTrue(state.isMuted)
        state.toggleMute()
        assertFalse(state.isMuted)
    }

    private fun showFully(videoKey: String) {
        state.onVisibilityChanged(videoKey, isVisibleEnoughToStart = true, isVisibleEnoughToKeepPlaying = true)
    }

    companion object {
        private const val FIRST = "first"
        private const val SECOND = "second"
    }
}
