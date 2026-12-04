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
    fun `loading is unlocked only by the player's ready event`() {
        val playing = TrailerPlayerState().onStateChanged(NOVA_TRAILER_STATE_PLAYING)
        assertEquals(TrailerPhase.Loading, playing.phase)
        assertEquals(NOVA_TRAILER_STATE_PLAYING, playing.playerState)
        assertFalse(playing.controlsEnabled)
        assertFalse(playing.seekEnabled)

        val ready = TrailerPlayerState().onReady(120f)
        assertEquals(TrailerPhase.Ready, ready.phase)
        assertEquals(120f, ready.durationSeconds)
        assertTrue(ready.controlsEnabled)
        assertTrue(ready.seekEnabled)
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
            .onSnapshot(NovaTrailerSnapshot(42f, 120f, NOVA_TRAILER_STATE_PAUSED, false))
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
    fun `console signals are parsed only in the app's own grammar`() {
        assertEquals(NovaTrailerSignal.Ready(212.5f), parseNovaTrailerSignal("anisequel:trailer-ready:212.5"))
        assertEquals(NovaTrailerSignal.Ready(0f), parseNovaTrailerSignal("anisequel:trailer-ready:"))
        assertEquals(NovaTrailerSignal.StateChanged(1), parseNovaTrailerSignal("anisequel:trailer-state:1"))
        assertEquals(NovaTrailerSignal.Failed(150), parseNovaTrailerSignal("anisequel:trailer-error:150"))
        assertEquals(NovaTrailerSignal.Failed(-2), parseNovaTrailerSignal("anisequel:trailer-error:-2"))

        assertNull(parseNovaTrailerSignal("[YT] something happened"))
        assertNull(parseNovaTrailerSignal("anisequel:trailer-state:"))
        assertNull(parseNovaTrailerSignal("anisequel:trailer-state:99"))
        assertNull(parseNovaTrailerSignal("anisequel:trailer-ready:soon"))
        assertNull(parseNovaTrailerSignal("anisequel:trailer-something-else:1"))
        assertNull(parseNovaTrailerSignal(""))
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
