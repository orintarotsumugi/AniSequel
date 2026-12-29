package com.anisequel.ui.components.detail.info

import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File

/*
 * Ported from Dantotsu `ani.dantotsu.media.MediaInfoFragment.createThemeMediaPlayer`
 * (commit ce43dee), © the Dantotsu contributors, licensed under the Unabandon Public
 * License 1.0 (GPLv3 plus the public-source requirement). Reused with the author's
 * permission.
 *
 * Dantotsu's theme-song *video* path is the part that could not come across: it hands
 * a standalone stream to `MpvPlayerActivity.launchStandaloneStream`, and this app has
 * no mpv, no second Activity and no intent-based player. That is the one component
 * replaced rather than reused, and it is replaced by `ThemeSongVideoStage`, which is
 * this app's own `VideoView` surface.
 *
 * The audio path is Dantotsu's, and it is the same problem in both apps: an `.ogg`
 * from AnimeThemes with no picture, a mini transport, and a stream that can be dead
 * or unsupported. Their player is the framework's `MediaPlayer` with music attributes
 * and three listeners, and that is what this is. The one change is the source:
 * AnimeThemes' media host rejects a request with no browser `User-Agent`, and the
 * framework player cannot supply one, so `ThemeSongAudioCache` fetches the file
 * through OkHttp first (the same identity decision AniSync's media client makes)
 * and this player opens the cached local file instead of the URL.
 */

/**
 * One `MediaPlayer` set up the way Dantotsu sets one up, ready for `prepareAsync`.
 *
 * - **Music, played as media.** The attributes are Dantotsu's, unchanged:
 *   `CONTENT_TYPE_MUSIC`/`USAGE_MEDIA`. Without them the stream is treated as an
 *   unknown sound, which on some devices means it ducks under a notification and
 *   comes back at a different volume.
 * - **A prepare can outlive the screen.** Dantotsu releases the player inside their
 *   prepared listener when the fragment is gone; the caller here does the same with
 *   its own `disposed` flag, and that guard is why the flag exists rather than the
 *   player being trusted to be alive.
 * - **`true` from the error listener.** It means "handled": without it the platform
 *   also puts up its own error dialog over the player, so one dead CDN link produced
 *   two messages in two places.
 *
 * `setDataSource` is called here, not by the caller: a file that cannot even be
 * opened should fail at construction, where the caller's `try` already is. The
 * local path is deliberate - handing this player the CDN URL is what produced the
 * silent 403, because its HTTP stack sends no browser User-Agent.
 */
internal fun createThemeSongMediaPlayer(
    file: File,
    onPrepared: (MediaPlayer) -> Unit,
    onCompleted: (MediaPlayer) -> Unit,
    onFailed: () -> Unit
): MediaPlayer = MediaPlayer().apply {
    setAudioAttributes(
        AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .build()
    )
    setOnPreparedListener { player -> onPrepared(player) }
    setOnCompletionListener { player -> onCompleted(player) }
    setOnErrorListener { _, _, _ ->
        onFailed()
        true
    }
    setDataSource(file.absolutePath)
}

/**
 * The one MediaPlayer an audio download session may construct, plus the flag the
 * prepared/error listeners check after the stage is gone.
 *
 * The player is created after a suspending cache fetch instead of inside the
 * `DisposableEffect`, so construction and disposal live in different effects. The
 * lease makes the hand-off atomic on the main thread: `install` refuses a player
 * whose stage was already disposed (the caller releases it immediately), and
 * `take` hands the installed player to the single stop-then-release path.
 */
internal class ThemeSongAudioLease {
    private var player: MediaPlayer? = null
    private var disposed = false

    val isDisposed: Boolean get() = disposed

    fun install(mediaPlayer: MediaPlayer): Boolean {
        if (disposed) return false
        player = mediaPlayer
        return true
    }

    fun take(): MediaPlayer? {
        disposed = true
        val current = player
        player = null
        return current
    }
}
