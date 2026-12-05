package com.anisequel.ui.components.detail.info

import android.media.AudioAttributes
import android.media.MediaPlayer

/*
 * Ported from Dantotsu `ani.dantotsu.media.MediaInfoFragment.createThemeMediaPlayer`
 * (commit ce43dee), © the Dantotsu contributors, licensed under the Unabandon Public
 * License 1.0 (GPLv3 plus the public-source requirement). Reused with the author's
 * permission; see THIRD-PARTY-NOTICES.md.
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
 * and three listeners, and that is what this is.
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
 * `setDataSource` is called here, not by the caller: a URL that cannot even be opened
 * should fail at construction, where the caller's `try` already is.
 */
internal fun createThemeSongMediaPlayer(
    url: String,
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
    setDataSource(url)
}
