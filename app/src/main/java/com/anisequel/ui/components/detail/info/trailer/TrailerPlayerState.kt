package com.anisequel.ui.components.detail.info.trailer

import java.util.Locale

/**
 * Where a trailer is, as far as the viewer is allowed to know.
 *
 * The surface is visible from the first attached frame; [Loading] only means the
 * player page has not said it can play yet, so the app's controls stay disabled and
 * a spinner is drawn above the frame. A visible native view is the point: Chromium
 * cannot attach a video plane to a view the app has hidden, and the previous design
 * started playback and then revealed the view, which is exactly the audio-over-black
 * failure this replacement removes.
 */
internal sealed interface TrailerPhase {
    data object Loading : TrailerPhase
    data object Ready : TrailerPhase
    data object Ended : TrailerPhase
    data class Failed(val code: Int) : TrailerPhase
}

/** A player that never reported ready. Not a YouTube error: the controller's deadline. */
internal const val NOVA_TRAILER_CODE_TIMEOUT = -1

/** The IFrame API script itself did not load, so no player can ever appear. */
internal const val NOVA_TRAILER_CODE_NO_PLAYER = -2

/** Chromium's renderer process died; its view is dead pixels and dead scripts. */
internal const val NOVA_TRAILER_CODE_RENDERER_GONE = -3

/** The wrapper document did not arrive: no network, a refused connection or a 4xx/5xx. */
internal const val NOVA_TRAILER_CODE_LOAD_FAILED = -4

/** YouTube player state codes, named so the reducer is not a list of magic numbers. */
internal const val NOVA_TRAILER_STATE_UNSTARTED = -1
internal const val NOVA_TRAILER_STATE_ENDED = 0
internal const val NOVA_TRAILER_STATE_PLAYING = 1
internal const val NOVA_TRAILER_STATE_PAUSED = 2
internal const val NOVA_TRAILER_STATE_BUFFERING = 3
internal const val NOVA_TRAILER_STATE_CUED = 5

/**
 * The states YouTube documents. Anything else is dropped rather than trusted.
 *
 * A page can write any number to the console, and a value the player never emits
 * must not be able to make the transport show a pause glyph or an ended state.
 */
private val NOVA_TRAILER_KNOWN_STATES = setOf(
    NOVA_TRAILER_STATE_UNSTARTED,
    NOVA_TRAILER_STATE_ENDED,
    NOVA_TRAILER_STATE_PLAYING,
    NOVA_TRAILER_STATE_PAUSED,
    NOVA_TRAILER_STATE_BUFFERING,
    NOVA_TRAILER_STATE_CUED
)

/**
 * One event from the wrapper page.
 *
 * Console lines are the transport, not a scriptable bridge: a `JavascriptInterface`
 * would expose a callable surface to a frame this app does not control, and all the
 * page needs to do is say one string. Commands go the other way through
 * `evaluateJavascript`, which the page cannot call back through.
 */
internal sealed interface NovaTrailerSignal {
    /** The IFrame API's `onReady`. [durationSeconds] is 0 when the video has none. */
    data class Ready(val durationSeconds: Float) : NovaTrailerSignal

    /** `onStateChange`: -1 unstarted, 0 ended, 1 playing, 2 paused, 3 buffering, 5 cued. */
    data class StateChanged(val state: Int) : NovaTrailerSignal

    /** `onError`, or one of this app's own codes. */
    data class Failed(val code: Int) : NovaTrailerSignal
}

/** One reading of the player: where it is, how long it is, what it is doing. */
internal data class NovaTrailerSnapshot(
    val positionSeconds: Float,
    val durationSeconds: Float,
    val state: Int,
    val muted: Boolean
)

/**
 * Everything the viewer knows about the trailer, reduced in one place.
 *
 * The previous design kept the phase, the playing flag, the duration and the error
 * as separate state values written from a callback and read by the close path in a
 * different order. They could disagree. Here every page event goes through one
 * transition, so the controls and the frame are always reading the same answer, and
 * a retry resets all of it by construction.
 */
internal data class TrailerPlayerState(
    val phase: TrailerPhase = TrailerPhase.Loading,
    val playerState: Int = NOVA_TRAILER_STATE_UNSTARTED,
    val positionSeconds: Float = 0f,
    val durationSeconds: Float = 0f,
    val isMuted: Boolean = false,
    val attempt: Int = 0
) {
    /** Whether a page has reported ready and the transport may be used. */
    val controlsEnabled: Boolean get() = phase == TrailerPhase.Ready || phase == TrailerPhase.Ended

    /** A duration is needed before a seek bar can mean anything. */
    val seekEnabled: Boolean get() = controlsEnabled && durationSeconds > 0f

    /** True only while the page says sound is actually running. */
    val isPlaying: Boolean get() = phase !is TrailerPhase.Failed &&
        (playerState == NOVA_TRAILER_STATE_PLAYING || playerState == NOVA_TRAILER_STATE_BUFFERING)

    val hasEnded: Boolean get() = phase == TrailerPhase.Ended

    /** The IFrame API's `onReady` is the only gate that unlocks the transport. */
    fun onReady(durationSeconds: Float): TrailerPlayerState {
        if (phase is TrailerPhase.Failed) return this
        val duration = if (durationSeconds.isFinite() && durationSeconds > 0f) {
            durationSeconds
        } else {
            this.durationSeconds
        }
        return copy(phase = TrailerPhase.Ready, durationSeconds = duration)
    }

    /**
     * Applies a state code from an event or a snapshot.
     *
     * Buffering is not a playback choice: YouTube reports it both while a playing
     * video stalls and while a paused one is being skipped, so the phase follows the
     * state but a seek cannot flip the glyph through a buffering frame.
     */
    fun onStateChanged(state: Int): TrailerPlayerState {
        if (state !in NOVA_TRAILER_KNOWN_STATES) return this
        if (phase is TrailerPhase.Failed) return this

        // `onReady` is the only gate. A state event can arrive from the player's
        // own autoplay path before the wrapper's ready line is delivered, and
        // unlocking the transport on it would put the app back to assuming a
        // player is usable because something moved. Loading stays Loading until
        // the API says ready; the watchdog is the other way out.
        val nextPhase = when {
            phase == TrailerPhase.Loading -> phase
            state == NOVA_TRAILER_STATE_ENDED -> TrailerPhase.Ended
            phase == TrailerPhase.Ended -> TrailerPhase.Ready
            else -> phase
        }
        val position = if (state == NOVA_TRAILER_STATE_ENDED) {
            durationSeconds.coerceAtLeast(0f)
        } else {
            positionSeconds
        }
        return copy(phase = nextPhase, playerState = state, positionSeconds = position)
    }

    /** A snapshot is a measurement, not a second source of truth: it uses the same reducer. */
    fun onSnapshot(snapshot: NovaTrailerSnapshot): TrailerPlayerState {
        if (phase is TrailerPhase.Failed) return this

        val duration = if (snapshot.durationSeconds.isFinite() && snapshot.durationSeconds > 0f) {
            snapshot.durationSeconds
        } else {
            durationSeconds
        }
        val limit = if (duration > 0f) duration else Float.MAX_VALUE
        val position = if (snapshot.positionSeconds.isFinite() && snapshot.positionSeconds >= 0f) {
            snapshot.positionSeconds.coerceAtMost(limit)
        } else {
            positionSeconds
        }
        return copy(
            durationSeconds = duration,
            positionSeconds = position,
            isMuted = snapshot.muted
        ).onStateChanged(snapshot.state)
    }

    /**
     * A seek target writes the thumb first, then the command is sent. The next
     * snapshot corrects it if the player disagreed: this is a draft, not a claim
     * that the seek succeeded.
     */
    fun withSeekTarget(seconds: Float): TrailerPlayerState {
        if (!seconds.isFinite()) return this
        val limit = if (durationSeconds > 0f) durationSeconds else Float.MAX_VALUE
        return copy(positionSeconds = seconds.coerceIn(0f, limit))
    }

    /** A refusal is final for this attempt; retry is what resets it. */
    fun onFailure(code: Int): TrailerPlayerState =
        if (phase is TrailerPhase.Failed) this else copy(phase = TrailerPhase.Failed(code))

    /** A fresh player, and nothing from the failed attempt carried over. */
    fun onRetry(): TrailerPlayerState = TrailerPlayerState(attempt = attempt + 1)
}

/**
 * 
 * What to tell the reader about a refused video.
 *
 * The codes are YouTube's, so the sentences are the ones a reader can act on: a
 * private video is not a bug to retry, and "the owner has turned off playback
 * outside YouTube" is the only reading of 101 and 150 that tells them to use the
 * escape hatch below. Retrying a refusal just spends the reader's data on the same
 * answer.
 */
internal fun novaTrailerFailureReason(code: Int): String = when (code) {
    NOVA_TRAILER_CODE_TIMEOUT -> "YouTube did not answer in time."
    NOVA_TRAILER_CODE_NO_PLAYER -> "The YouTube player could not be loaded."
    NOVA_TRAILER_CODE_RENDERER_GONE -> "The in-app browser stopped while loading the trailer."
    NOVA_TRAILER_CODE_LOAD_FAILED ->
        "The player page could not be reached. Check the connection and try again."
    2 -> "YouTube did not recognise this video."
    5 -> "This video cannot play in the in-app player."
    100 -> "This video was removed or is private."
    101, 150 -> "The owner has turned off playback outside YouTube."
    153 -> "YouTube refused the request because it had no referrer."
    else -> "YouTube could not play this trailer here."
}

/**
 * Whether a retry could plausibly give a different answer.
 *
 * A network failure, a player that never appeared, a decoding error, a dead
 * renderer: yes. A video that is private, removed, blocked from embeds or rejected
 * for its referrer: no, and the viewer hides the button rather than offering a tap
 * that is guaranteed to fail - the escape hatch beside it is the way out.
 */
internal fun isNovaTrailerRetryable(code: Int): Boolean = code !in setOf(2, 100, 101, 150, 153)

/**
 * "1:04" and "1:02:03", with the hours dropped when there are none.
 *
 * A locale-pinned format: the reader's locale decides digit groups, and a Hindi
 * locale renders `%d` as Devanagari digits - which is correct for a date and wrong
 * for a transport clock that has to line up under a slider on every device. A
 * negative or non-finite value is "0:00".
 */
internal fun formatNovaTrailerTime(seconds: Float): String {
    if (!seconds.isFinite() || seconds <= 0f) return "0:00"
    val total = seconds.toInt()
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val remainder = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, remainder)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, remainder)
    }
}

/**
 * Reads one console line as a player event, or null for YouTube's own noise.
 *
 * Pure and separate from the WebView client because this is the part that can be
 * wrong in ways a device hides: a prefix that drifts, a payload that stops parsing,
 * a state that is not one YouTube emits. The page and the app are on opposite sides
 * of a language boundary, and this is the only place that boundary is crossed.
 */
internal fun parseNovaTrailerSignal(message: String): NovaTrailerSignal? = when {
    message.startsWith(NOVA_TRAILER_READY_PREFIX) -> {
        val payload = message.removePrefix(NOVA_TRAILER_READY_PREFIX)
        val seconds = if (payload.isEmpty()) {
            0f
        } else {
            payload.toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f }
        }
        seconds?.let { NovaTrailerSignal.Ready(it) }
    }
    message.startsWith(NOVA_TRAILER_STATE_PREFIX) -> message
        .removePrefix(NOVA_TRAILER_STATE_PREFIX)
        .toIntOrNull()
        ?.takeIf { it in NOVA_TRAILER_KNOWN_STATES }
        ?.let { NovaTrailerSignal.StateChanged(it) }
    message.startsWith(NOVA_TRAILER_ERROR_PREFIX) -> message
        .removePrefix(NOVA_TRAILER_ERROR_PREFIX)
        .toIntOrNull()
        ?.let { NovaTrailerSignal.Failed(it) }
    else -> null
}

/**
 * Parses the JSON array `snapshot()` returns, or null when the page has no reading.
 *
 * Hand-parsed rather than through `org.json`: the payload is four values this app
 * wrote, and a parser that accepts only that cannot be surprised by what a page
 * returns. A negative position is passed through as the page's "not ready" answer;
 * the state type ignores it.
 */
internal fun parseNovaTrailerSnapshot(raw: String?): NovaTrailerSnapshot? {
    val text = raw?.trim().orEmpty()
    if (!text.startsWith("[") || !text.endsWith("]")) return null
    val parts = text.substring(1, text.length - 1).split(',')
    if (parts.size != 4) return null
    val position = parts[0].trim().toFloatOrNull() ?: return null
    val duration = parts[1].trim().toFloatOrNull() ?: return null
    val state = parts[2].trim().toIntOrNull() ?: return null
    val muted = when (parts[3].trim()) {
        "true" -> true
        "false" -> false
        else -> return null
    }
    if (!position.isFinite() || !duration.isFinite()) return null
    if (state !in NOVA_TRAILER_KNOWN_STATES) return null
    return NovaTrailerSnapshot(position, duration, state, muted)
}

private const val NOVA_TRAILER_READY_PREFIX = "anisequel:trailer-ready:"
private const val NOVA_TRAILER_STATE_PREFIX = "anisequel:trailer-state:"
private const val NOVA_TRAILER_ERROR_PREFIX = "anisequel:trailer-error:"
