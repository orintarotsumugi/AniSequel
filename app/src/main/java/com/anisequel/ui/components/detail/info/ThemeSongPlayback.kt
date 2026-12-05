package com.anisequel.ui.components.detail.info

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Where one theme is, as far as its transport is allowed to know.
 *
 * ## Why this is not read from the view directly
 *
 * A `VideoView` and a `MediaPlayer` both answer "where are you" only on the thread
 * that owns them, and neither is Compose state: a transport that asked them during
 * composition would read a stale value and never be told when it changed. The
 * stages poll their player into this object, and the transport draws it, so the
 * play glyph, the slider and the clock cannot disagree with each other the way the
 * old platform `MediaController` disagreed with the dialog around it.
 *
 * ## Ready is not playing
 *
 * The transport stays disabled until the media source has been prepared, which is
 * the one moment a duration exists. Unlocking on "the view exists" is how a seek bar
 * ends up with no length to seek in and a play button that throws.
 */
@Stable
internal class ThemeSongPlaybackState {

    /** Where playback is, in seconds. Zero until something reports otherwise. */
    var positionSeconds by mutableStateOf(0f)
        private set

    /** How long the track is. Zero until it is prepared. */
    var durationSeconds by mutableStateOf(0f)
        private set

    /** True only while the player says sound is actually running. */
    var isPlaying by mutableStateOf(false)
        private set

    /** The source answered `onPrepared`; its length and tracks are known. */
    var isReady by mutableStateOf(false)
        private set

    /**
     * At the end of the track.
     *
     * Not `position >= duration` exactly: a player stops a few milliseconds short of
     * its own reported length, and a replay button that never appears is the one thing
     * a finished six-second theme leaves the reader staring at.
     */
    val hasEnded: Boolean
        get() = isReady && durationSeconds > 0f &&
            positionSeconds >= durationSeconds - THEME_SONG_END_TOLERANCE_SECONDS

    /** A timeline needs a length before its thumb means anything. */
    val seekEnabled: Boolean
        get() = isReady && durationSeconds > 0f

    /** The source is prepared and its duration is known. */
    fun onPrepared(durationMillis: Int) {
        val duration = themeSongMillisToSeconds(durationMillis)
        if (duration > 0f) durationSeconds = duration
        isReady = true
    }

    /**
     * One measurement from the player: where it is, how long it is, whether it runs.
     *
     * A duration of zero is ignored rather than applied: `getDuration()` returns 0 for
     * the first frames after a prepare, and writing that over a known length would
     * collapse the slider to a single point mid-playback.
     */
    fun sync(positionMillis: Int, durationMillis: Int, playing: Boolean) {
        val duration = themeSongMillisToSeconds(durationMillis)
        if (duration > 0f) durationSeconds = duration
        positionSeconds = themeSongMillisToSeconds(positionMillis).coerceIn(
            0f,
            if (durationSeconds > 0f) durationSeconds else Float.MAX_VALUE
        )
        isPlaying = playing
        if (durationSeconds > 0f) isReady = true
    }

    /** A finished track: the glyph becomes replay and the thumb rests at the end. */
    fun onCompleted() {
        isPlaying = false
        if (durationSeconds > 0f) positionSeconds = durationSeconds
    }
}

/** Milliseconds as seconds, with the player's "not yet" answers folded into zero. */
internal fun themeSongMillisToSeconds(millis: Int): Float =
    if (millis <= 0) 0f else millis / 1000f

/**
 * The second a seek should actually go to.
 *
 * The page's seek bar reports a draft, and a draft can sit one pixel outside the
 * track - a drag to the very end reports a value above the duration on some devices,
 * which a player answers with an error rather than a frame. The duration is the only
 * upper bound, and an unknown duration (before prepare) is only a floor at zero.
 */
internal fun themeSongSeekTarget(seconds: Float, durationSeconds: Float): Float {
    if (!seconds.isFinite()) return 0f
    val end = if (durationSeconds.isFinite() && durationSeconds > 0f) {
        durationSeconds
    } else {
        Float.MAX_VALUE
    }
    return seconds.coerceIn(0f, end)
}

/** Ten seconds: one comfortable step through a theme, and not so far that it skips a verse. */
internal const val THEME_SONG_SKIP_SECONDS = 10f

/** How often the stages read their player into [ThemeSongPlaybackState]. */
internal const val THEME_SONG_PLAYBACK_TICK_MILLIS = 400L

/**
 * How close to the reported end counts as finished.
 *
 * A quarter of a second: longer than the gap a decoder leaves between its last frame
 * and its own duration, shorter than anything a reader could press twice.
 */
private const val THEME_SONG_END_TOLERANCE_SECONDS = 0.25f
