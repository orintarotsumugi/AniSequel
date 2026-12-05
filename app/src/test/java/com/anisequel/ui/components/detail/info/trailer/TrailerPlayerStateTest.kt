package com.anisequel.ui.components.detail.info.trailer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The player's one reducer, and the console protocol that feeds it.
 *
 * The state machine used to be four separate values written from a callback and read by
 * the close path in a different order. These tests pin the properties that make the
 * single reducer trustworthy: loading is not unlocked by an event from the page, a
 * failure is final for its attempt, and a retry resets every field.
 */
class TrailerPlayerStateTest {

    @Test
    fun `a ready player is still loading until it has a stream to draw`() {
        // `onReady` fires when the IFrame API has built the iframe and started it,
        // which is before YouTube has decoded a frame. Unlocking there is the black
        // frame: live controls, no picture, and no deadline left to fail it.
        val ready = TrailerPlayerState().onReady(120f)
        assertEquals(TrailerPhase.Loading, ready.phase)
        assertEquals(120f, ready.durationSeconds)
        assertFalse(ready.controlsEnabled)
        assertFalse(ready.seekEnabled)

        // A cued or unstarted player has a poster, not the trailer.
        assertEquals(
            TrailerPhase.Loading,
            ready.onStateChanged(NOVA_TRAILER_STATE_CUED).phase
        )
        assertEquals(
            TrailerPhase.Loading,
            ready.onStateChanged(NOVA_TRAILER_STATE_UNSTARTED).phase
        )

        val playing = ready.onStateChanged(NOVA_TRAILER_STATE_PLAYING)
        assertEquals(TrailerPhase.Ready, playing.phase)
        assertTrue(playing.controlsEnabled)
        assertTrue(playing.seekEnabled)

        // Buffering is the other first state: a player fetching frames has a
        // stream to draw even while it is stalled.
        val buffering = ready.onStateChanged(NOVA_TRAILER_STATE_BUFFERING)
        assertEquals(TrailerPhase.Ready, buffering.phase)
        assertTrue(buffering.controlsEnabled)
    }

    @Test
    fun `an early playing state unlocks but leaves the duration to onReady`() {
        // The other order: a state event can arrive from the player's autoplay
        // path before the wrapper's ready line. It still proves a stream exists, so
        // it unlocks; the duration is what stays missing until onReady arrives.
        val early = TrailerPlayerState().onStateChanged(NOVA_TRAILER_STATE_PLAYING)
        assertEquals(TrailerPhase.Ready, early.phase)
        assertEquals(0f, early.durationSeconds)
        assertFalse(early.seekEnabled)

        val withDuration = early.onReady(120f)
        assertEquals(120f, withDuration.durationSeconds)
        assertTrue(withDuration.seekEnabled)
    }

    @Test
    fun `state changes drive the transport but not the phase`() {
        var state = TrailerPlayerState().onReady(120f)
        state = state.onStateChanged(NOVA_TRAILER_STATE_PLAYING)
        assertTrue(state.isPlaying)
        assertEquals(TrailerPhase.Ready, state.phase)

        state = state.onStateChanged(NOVA_TRAILER_STATE_PAUSED)
        assertFalse(state.isPlaying)
        assertEquals(TrailerPhase.Ready, state.phase)

        state = state.onStateChanged(NOVA_TRAILER_STATE_BUFFERING)
        assertTrue(state.isPlaying)
        assertEquals(TrailerPhase.Ready, state.phase)
    }

    @Test
    fun `ended is final until the reader plays again`() {
        val ended = TrailerPlayerState()
            .onReady(120f)
            .onStateChanged(NOVA_TRAILER_STATE_PLAYING)
            .onStateChanged(NOVA_TRAILER_STATE_ENDED)
        assertEquals(TrailerPhase.Ended, ended.phase)
        assertTrue(ended.hasEnded)
        assertFalse(ended.isPlaying)
        assertEquals(120f, ended.positionSeconds)

        val replaying = ended.onStateChanged(NOVA_TRAILER_STATE_PLAYING)
        assertEquals(TrailerPhase.Ready, replaying.phase)
        assertTrue(replaying.isPlaying)
    }

    @Test
    fun `a failure is final for the attempt and retry resets everything`() {
        val failed = TrailerPlayerState()
            .onReady(120f)
            .onStateChanged(NOVA_TRAILER_STATE_PLAYING)
            .onSnapshot(NovaTrailerSnapshot(42f, 120f, NOVA_TRAILER_STATE_PLAYING, true))
            .onFailure(150)
        assertEquals(TrailerPhase.Failed(150), failed.phase)
        assertEquals(0, failed.attempt)
        assertEquals(failed, failed.onReady(1f))
        assertEquals(failed, failed.onStateChanged(NOVA_TRAILER_STATE_PLAYING))
        assertEquals(failed, failed.onSnapshot(NovaTrailerSnapshot(0f, 0f, 0, false)))

        val retried = failed.onRetry()
        assertEquals(1, retried.attempt)
        assertEquals(TrailerPhase.Loading, retried.phase)
        assertEquals(NOVA_TRAILER_STATE_UNSTARTED, retried.playerState)
        assertEquals(0f, retried.positionSeconds)
        assertEquals(0f, retried.durationSeconds)
        assertFalse(retried.isMuted)
    }

    @Test
    fun `a snapshot applies the page's position, duration, state and mute`() {
        val state = TrailerPlayerState()
            .onReady(120f)
            .onSnapshot(NovaTrailerSnapshot(42.5f, 240f, NOVA_TRAILER_STATE_PLAYING, true))

        assertEquals(42.5f, state.positionSeconds)
        assertEquals(240f, state.durationSeconds)
        assertEquals(NOVA_TRAILER_STATE_PLAYING, state.playerState)
        assertTrue(state.isPlaying)
        assertTrue(state.isMuted)
    }

    @Test
    fun `a snapshot cannot move the position backwards to a negative reading`() {
        val ready = TrailerPlayerState().onReady(120f)
            .onSnapshot(NovaTrailerSnapshot(42f, 120f, NOVA_TRAILER_STATE_PLAYING, false))
        val stale = ready.onSnapshot(NovaTrailerSnapshot(-1f, 0f, NOVA_TRAILER_STATE_UNSTARTED, false))

        assertEquals(42f, stale.positionSeconds)
        assertEquals(120f, stale.durationSeconds)
        assertEquals(TrailerPhase.Ready, stale.phase)
    }

    @Test
    fun `an unknown state is dropped rather than trusted`() {
        val ready = TrailerPlayerState().onReady(120f)
        assertEquals(ready, ready.onStateChanged(99))
        assertEquals(ready, ready.onStateChanged(4))
    }

    @Test
    fun `a seek target is clamped to the trailer and corrected by the next snapshot`() {
        val ready = TrailerPlayerState().onReady(120f)
        assertEquals(120f, ready.withSeekTarget(999f).positionSeconds)
        assertEquals(0f, ready.withSeekTarget(-4f).positionSeconds)
        assertSame(ready, ready.withSeekTarget(Float.NaN))

        val corrected = ready.withSeekTarget(90f)
            .onSnapshot(NovaTrailerSnapshot(0f, 120f, NOVA_TRAILER_STATE_PLAYING, false))
        assertEquals(0f, corrected.positionSeconds)
    }

    @Test
    fun `snapshots are four values and nothing else`() {
        assertEquals(
            NovaTrailerSnapshot(12.5f, 240f, NOVA_TRAILER_STATE_PAUSED, true),
            parseNovaTrailerSnapshot("[12.5,240,2,true]")
        )
        assertEquals(
            NovaTrailerSnapshot(0f, 0f, NOVA_TRAILER_STATE_UNSTARTED, false),
            parseNovaTrailerSnapshot("  [0,0,-1,false]  ")
        )

        assertNull(parseNovaTrailerSnapshot(null))
        assertNull(parseNovaTrailerSnapshot("null"))
        assertNull(parseNovaTrailerSnapshot("[]"))
        assertNull(parseNovaTrailerSnapshot("[1,2,3]"))
        assertNull(parseNovaTrailerSnapshot("[1,2,3,4,5]"))
        assertNull(parseNovaTrailerSnapshot("[soon,2,1,false]"))
        assertNull(parseNovaTrailerSnapshot("[1,2,99,false]"))
        assertNull(parseNovaTrailerSnapshot("[1,2,1,maybe]"))
        assertNull(parseNovaTrailerSnapshot("[NaN,2,1,false]"))
    }

    @Test
    fun `the transport clock is locale-independent`() {
        assertEquals("0:00", formatNovaTrailerTime(0f))
        assertEquals("0:59", formatNovaTrailerTime(59.9f))
        assertEquals("1:00", formatNovaTrailerTime(60f))
        assertEquals("1:02:03", formatNovaTrailerTime(3723f))
        assertEquals("0:00", formatNovaTrailerTime(-4f))
        assertEquals("0:00", formatNovaTrailerTime(Float.NaN))
    }

    @Test
    fun `refusals that cannot change hide the retry`() {
        assertTrue(isNovaTrailerRetryable(NOVA_TRAILER_CODE_TIMEOUT))
        assertTrue(isNovaTrailerRetryable(NOVA_TRAILER_CODE_RENDERER_GONE))
        assertTrue(isNovaTrailerRetryable(NOVA_TRAILER_CODE_LOAD_FAILED))
        assertFalse(isNovaTrailerRetryable(2))
        assertTrue(isNovaTrailerRetryable(5))
        assertFalse(isNovaTrailerRetryable(100))
        assertFalse(isNovaTrailerRetryable(101))
        assertFalse(isNovaTrailerRetryable(150))
        assertFalse(isNovaTrailerRetryable(153))

        assertTrue(novaTrailerFailureReason(150).contains("owner"))
        assertTrue(novaTrailerFailureReason(NOVA_TRAILER_CODE_TIMEOUT).isNotBlank())
    }
}
