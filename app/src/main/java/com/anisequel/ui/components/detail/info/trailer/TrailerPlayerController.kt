package com.anisequel.ui.components.detail.info.trailer

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Owns one adventure at a time: the WebView, the timers, and the state the viewer
 * draws.
 *
 * ## Why a plain object and not a ViewModel
 *
 * The source of truth is a native view that only the composition owns. A ViewModel
 * would outlive the dialog and could hand a state to a window that no longer exists;
 * this object lives exactly as long as the composition that created it.
 *
 * ## Why one state reducer
 *
 * Every event from the page - ready, a state change, a snapshot, a failure - goes
 * through [TrailerPlayerState]. The transport glyphs, the slider and the error panel
 * read one value, so they cannot disagree about whether the trailer is playing. A
 * command never writes "playing" optimistically: the page is the source of truth,
 * and the icon changes when the page says it did.
 *
 * ## Ownership of the view
 *
 * [createView] builds the WebView and starts the first-frame deadline; [releaseView] stops
 * its media and destroys it. A retry increments the attempt, and the composition's
 * `key(attempt)` releases the old view and attaches a new one. Callbacks carry the
 * generation they were built for, so a console line already in flight from the dead
 * page cannot reveal, pause or fail the new attempt.
 */
internal class TrailerPlayerController {
    var state by mutableStateOf(TrailerPlayerState())
        private set

    var isReleased = false
        private set

    private var webView: WebView? = null
    private var watchdogView: WebView? = null
    private var watchdog: Runnable? = null
    private var pollScheduled = false
    private var backgrounded = false
    private val handler = Handler(Looper.getMainLooper())

    private val pollRunnable = object : Runnable {
        override fun run() {
            pollScheduled = false
            if (isReleased) return
            if (state.isPlaying) {
                syncPosition()
                startPolling()
            } else {
                stopPolling()
            }
        }
    }

    /**
     * Builds the visible player and starts its deadline.
     *
     * The guards are captured here, not read from the controller later: a callback
     * belonging to a view that has been replaced must be able to tell that it is a
     * stranger without racing the replacement.
     */
    fun createView(
        context: Context,
        videoId: String,
        isDismissing: () -> Boolean
    ): WebView {
        val generation = state.attempt
        val view = createNovaTrailerPlayer(
            context = context,
            videoId = videoId,
            isDismissing = { isReleased || isDismissing() },
            isCurrentAttempt = { !isReleased && generation == state.attempt },
            onSignal = { signal ->
                if (!isReleased && generation == state.attempt) onSignal(signal)
            },
            onTransportFailure = { code ->
                if (!isReleased && generation == state.attempt) onFailure(code)
            }
        )
        attach(view, generation)
        return view
    }

    private fun attach(view: WebView, generation: Int) {
        if (isReleased) {
            view.destroy()
            return
        }
        if (webView === view) return
        webView = view
        backgrounded = false
        cancelWatchdog()
        val deadline = Runnable {
            if (!isReleased && generation == state.attempt && state.phase == TrailerPhase.Loading) {
                onFailure(NOVA_TRAILER_CODE_TIMEOUT)
            }
        }
        watchdog = deadline
        watchdogView = view
        view.postDelayed(deadline, NOVA_TRAILER_FIRST_FRAME_TIMEOUT_MILLIS)
    }

    /**
     * Stops and destroys one WebView, whichever attempt it belongs to.
     *
     * Stopping first means the platform tears down a paused decoder rather than one
     * that is mid-frame. The identity check only decides whether this was the
     * current view; a released old attempt is still destroyed.
     */
    fun releaseView(view: WebView) {
        if (watchdogView === view) cancelWatchdog()
        if (webView === view) {
            webView = null
            stopPolling()
        }
        runCatching { pauseNovaTrailer(view) }
        runCatching { view.onPause() }
        runCatching { view.stopLoading() }
        // The page's channel is dropped before the view is: Dantotsu's helper does
        // the same in its `release()`, and an interface left on a destroyed view is
        // a callable surface held by nothing that can answer it. The name is the
        // same constant the interface was added under, so the two cannot drift.
        runCatching { view.removeJavascriptInterface(TRAILER_BRIDGE_NAME) }
        runCatching { view.destroy() }
    }

    /** The close: no more commands, no more callbacks, no more audio. */
    fun release() {
        if (isReleased) return
        isReleased = true
        cancelWatchdog()
        stopPolling()
        handler.removeCallbacksAndMessages(null)
        webView?.let(::releaseView)
        webView = null
    }

    /** One event from the page, already known to belong to the current attempt. */
    fun onSignal(signal: NovaTrailerSignal) {
        if (isReleased) return
        when (signal) {
            is NovaTrailerSignal.Ready -> {
                // The page's own ten-second fallback can fire while the player is
                // still arriving, and YouTube's `onReady` autoplays. The reducer
                // ignores a ready that comes after a refusal, but the page does
                // not: without this, the trailer starts sounding underneath the
                // failure panel with no control left to stop it.
                if (state.phase is TrailerPhase.Failed) {
                    webView?.let { view -> runCatching { pauseNovaTrailer(view) } }
                    return
                }
                // The deadline is deliberately not cleared here. `onReady` fires
                // when the iframe exists, which is the state that produced a black
                // picture with working sound; it is cleared below when the reducer
                // has actually seen PLAYING or BUFFERING.
                state = state.onReady(signal.durationSeconds)
                // onReady carries the duration but not the first position; one
                // reading fills the timeline before the reader touches it.
                syncPosition()
                // A second reading shortly after: the first can land while the
                // player still reports UNSTARTED, and the first PLAYING or
                // BUFFERING state must not depend on one event arriving.
                requestSnapshot(NOVA_TRAILER_FIRST_FRAME_SNAPSHOT_MILLIS)
            }

            is NovaTrailerSignal.StateChanged -> {
                // Same late-arrival rule as `Ready`: a player that never reported
                // ready before the deadline can still start on its own afterwards,
                // and a failure the reader has already been shown must not be
                // overridden by sound from a page whose controls are unmounted.
                if (state.phase is TrailerPhase.Failed) {
                    if (signal.state == NOVA_TRAILER_STATE_PLAYING ||
                        signal.state == NOVA_TRAILER_STATE_BUFFERING
                    ) {
                        webView?.let { view -> runCatching { pauseNovaTrailer(view) } }
                    }
                    return
                }
                state = state.onStateChanged(signal.state)
                cancelWatchdogIfStarted()
                if (backgrounded) {
                    stopPolling()
                    webView?.let { runCatching { pauseNovaTrailer(it) } }
                } else if (state.isPlaying) {
                    startPolling()
                } else {
                    stopPolling()
                }
            }

            is NovaTrailerSignal.Failed -> onFailure(signal.code)
        }
    }

    private fun onFailure(code: Int) {
        if (isReleased || state.phase is TrailerPhase.Failed) return
        cancelWatchdog()
        stopPolling()
        // The page may still be sounding the moment YouTube refuses it. The view is
        // unmounted on the failure state, and this is the first request to stop.
        webView?.let { runCatching { pauseNovaTrailer(it) } }
        state = state.onFailure(code)
    }

    /**
     * The app's transport toggle.
     *
     * The page decides whether a tap means play or pause - the Kotlin mirror can be
     * one event behind the iframe, and acting on the stale mirror would turn a pause
     * into a no-op. The ended case is the exception: a play call on an ended player
     * may do nothing, so it seeks first.
     */
    fun togglePlayback() {
        val view = webView ?: return
        if (isReleased || !state.controlsEnabled) return
        if (state.hasEnded) {
            seekTo(0f)
            playNovaTrailer(view)
        } else {
            toggleNovaTrailer(view)
        }
        requestSnapshot(NOVA_TRAILER_COMMAND_SNAPSHOT_MILLIS)
    }

    /**
     * Mutes or unmutes through the page's own mute flag.
     *
     * The icon is not flipped here: a snapshot brings the page's real answer back, so
     * a player that refuses the command cannot leave the button lying.
     */
    fun toggleMute() {
        val view = webView ?: return
        if (isReleased || !state.controlsEnabled) return
        toggleMuteNovaTrailer(view)
        requestSnapshot(NOVA_TRAILER_MUTE_SNAPSHOT_MILLIS)
    }

    fun seekTo(seconds: Float) {
        if (!seconds.isFinite()) return
        if (isReleased || !state.seekEnabled) return
        val target = seconds.coerceIn(0f, state.durationSeconds)
        // The thumb follows the finger; the next snapshot is what proves the page
        // accepted the seek and corrects the value if it did not.
        state = state.withSeekTarget(target)
        webView?.let { seekNovaTrailer(it, target) }
        requestSnapshot(NOVA_TRAILER_SEEK_SNAPSHOT_MILLIS)
    }

    fun seekBy(delta: Float) {
        if (!delta.isFinite()) return
        seekTo(state.positionSeconds + delta)
    }

    /**
     * Asks the page where playback is.
     *
     * The generation is captured before the question and checked again when the
     * answer lands: `evaluateJavascript` posts its result through the view's message
     * loop, so a reading requested from an attempt a retry replaced can arrive after
     * the new attempt has started. Applying it then would write the dead page's
     * duration and position onto the new stage.
     */
    fun syncPosition() {
        if (isReleased) return
        if (state.phase is TrailerPhase.Failed) return
        val view = webView ?: return
        val generation = state.attempt
        readNovaTrailerSnapshot(view) { snapshot ->
            if (!isReleased && generation == state.attempt && webView === view) {
                onSnapshot(snapshot)
            }
        }
    }

    private fun onSnapshot(snapshot: NovaTrailerSnapshot) {
        if (isReleased) return
        state = state.onSnapshot(snapshot)
        // A snapshot is the other way the first state arrives, so it is the other
        // place the deadline has to see that the player has started.
        cancelWatchdogIfStarted()
        if (backgrounded) {
            stopPolling()
            webView?.let { runCatching { pauseNovaTrailer(it) } }
        } else if (state.isPlaying) {
            startPolling()
        } else {
            stopPolling()
        }
    }

    private fun startPolling() {
        if (pollScheduled || isReleased || !state.isPlaying) return
        pollScheduled = true
        handler.postDelayed(pollRunnable, NOVA_TRAILER_PROGRESS_TICK_MILLIS)
    }

    private fun stopPolling() {
        if (!pollScheduled) return
        pollScheduled = false
        handler.removeCallbacks(pollRunnable)
    }

    private fun requestSnapshot(delayMillis: Long) {
        handler.postDelayed({ syncPosition() }, delayMillis)
    }

    private fun cancelWatchdog() {
        watchdog?.let { runnable -> watchdogView?.removeCallbacks(runnable) }
        watchdog = null
        watchdogView = null
    }

    /**
     * Clears the deadline only once the reducer has left [TrailerPhase.Loading].
     *
     * `onReady` is not enough on its own: it proves the iframe exists, not that the
     * video plane attached, and a page in that state is a black picture with live
     * sound. The deadline is what turns it into a failure the reader can retry.
     */
    private fun cancelWatchdogIfStarted() {
        if (state.phase != TrailerPhase.Loading) cancelWatchdog()
    }

    /**
     * The screen went away: pause the media and tell the view, in that order.
     *
     * `WebView.onPause()` stops the page's timers and gives up its audio focus, but
     * it does not pause the `<video>` element - the play call was made inside the
     * iframe. Without the explicit pause the trailer kept playing behind the home
     * screen.
     */
    fun pauseForBackground() {
        if (isReleased) return
        backgrounded = true
        stopPolling()
        webView?.let { view ->
            runCatching { pauseNovaTrailer(view) }
            runCatching { view.onPause() }
        }
    }

    /** A resumed window is not a resumed trailer: the reader starts it again. */
    fun resumeFromBackground() {
        if (isReleased) return
        backgrounded = false
        webView?.let { view ->
            runCatching { view.onResume() }
            runCatching { pauseNovaTrailer(view) }
        }
        syncPosition()
    }

    /**
     * Rebuilds the player on the same video, with every field reset.
     *
     * The old view is not destroyed here: the attempt change replaces the
     * `AndroidView`, and its `onRelease` is the one place a view is destroyed. This
     * keeps a retry from tearing down a view the composition is still drawing.
     */
    fun retry() {
        if (isReleased) return
        cancelWatchdog()
        stopPolling()
        webView?.let { runCatching { pauseNovaTrailer(it) } }
        state = state.onRetry()
        webView = null
        backgrounded = false
    }
}

/**
 * How long a player that never paints a frame may keep the reader waiting.
 *
 * The deadline used to end at `onReady`, which only proves the iframe exists; the
 * reducer now also waits for the first PLAYING or BUFFERING state, so this covers
 * the ready-but-black case as well. Twenty seconds is the whole page load plus
 * YouTube's own ten-second API fallback plus a first frame on a slow connection.
 */
private const val NOVA_TRAILER_FIRST_FRAME_TIMEOUT_MILLIS = 20_000L

/** One re-check after ready, so the first painted state does not depend on one event. */
private const val NOVA_TRAILER_FIRST_FRAME_SNAPSHOT_MILLIS = 900L

/** Two readings a second while sound is running: smooth enough for a thumb. */
private const val NOVA_TRAILER_PROGRESS_TICK_MILLIS = 500L

private const val NOVA_TRAILER_COMMAND_SNAPSHOT_MILLIS = 300L
private const val NOVA_TRAILER_MUTE_SNAPSHOT_MILLIS = 120L
private const val NOVA_TRAILER_SEEK_SNAPSHOT_MILLIS = 280L
