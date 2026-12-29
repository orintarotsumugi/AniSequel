package com.anisequel.ui.components.detail.info

import android.media.MediaPlayer
import androidx.compose.runtime.State
import kotlinx.coroutines.delay

/**
 * The audio stage's transport state helpers: prepared/completed callbacks, polling,
 * pausing, toggling and seeking keep every player transition a small focused unit.
 */

/** Reads the audio player's elapsed position and length into the transport's state. */
private fun syncThemeSongAudio(playback: ThemeSongPlaybackState, mediaPlayer: MediaPlayer) {
    playback.sync(
        positionMillis = runCatching { mediaPlayer.currentPosition }.getOrDefault(0),
        durationMillis = runCatching { mediaPlayer.duration }.getOrDefault(0),
        playing = runCatching { mediaPlayer.isPlaying }.getOrDefault(false)
    )
}

internal fun themeSongAudioPreparedCallback(
    playback: ThemeSongPlaybackState,
    paused: () -> Boolean,
    onFailure: () -> Unit
): (MediaPlayer) -> Unit = { prepared ->
    playback.onPrepared(prepared.duration)
    if (!paused()) {
        runCatching { prepared.start() }
            .onSuccess { syncThemeSongAudio(playback, prepared) }
            .onFailure { onFailure() }
    }
}

internal fun themeSongAudioCompletedCallback(
    playback: ThemeSongPlaybackState
): (MediaPlayer) -> Unit = { finished ->
    playback.onCompleted()
    syncThemeSongAudio(playback, finished)
}

internal suspend fun pollThemeSongAudio(
    playback: ThemeSongPlaybackState,
    player: State<MediaPlayer?>
) {
    if (playback.hasEnded) return
    while (true) {
        player.value?.let { syncThemeSongAudio(playback, it) }
        delay(THEME_SONG_PLAYBACK_TICK_MILLIS)
    }
}

internal fun pauseThemeSongAudioIfNeeded(
    paused: Boolean,
    playback: ThemeSongPlaybackState,
    player: State<MediaPlayer?>
) {
    if (!paused) return
    player.value?.let { mediaPlayer ->
        runCatching { mediaPlayer.pause() }
        syncThemeSongAudio(playback, mediaPlayer)
    }
}

internal fun toggleThemeSongAudio(
    mediaPlayer: MediaPlayer?,
    playback: ThemeSongPlaybackState,
    onFailure: () -> Unit
) {
    if (mediaPlayer == null) return
    runCatching {
        if (runCatching { mediaPlayer.isPlaying }.getOrDefault(false)) {
            mediaPlayer.pause()
        } else {
            if (playback.hasEnded) mediaPlayer.seekTo(0)
            mediaPlayer.start()
        }
    }.onFailure { onFailure() }
    syncThemeSongAudio(playback, mediaPlayer)
}

internal fun seekThemeSongAudio(
    mediaPlayer: MediaPlayer?,
    seconds: Float,
    playback: ThemeSongPlaybackState
) {
    if (mediaPlayer == null) return
    val target = themeSongSeekTarget(seconds, playback.durationSeconds)
    runCatching { mediaPlayer.seekTo((target * 1000f).toInt()) }
    syncThemeSongAudio(playback, mediaPlayer)
}
