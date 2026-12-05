package com.anisequel.ui.components.detail.info

import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.rememberBoundSliderState
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * The two engines the theme player drives, and the one transport it draws over both.
 *
 * ## Why the stages are not in the dialog
 *
 * [ThemeSongPlayerDialog] decides *which* track plays - the codec probe, the
 * Video/Audio switch, the download, the orientation. A stage answers a different
 * question: given a URL, play it, report where it is, and stop when it is taken
 * away. Keeping that here is what lets the video and the audio stage offer the same
 * transport instead of one having platform controls and the other a single button.
 *
 * ## Why the transport is the app's, not the platform's
 *
 * The video stage used to attach a `MediaController`, which brought its own
 * seek bar, its own play/pause and its own contrast, all in a dialog that had
 * already decided what a control looks like. It also meant the picture and the
 * controls could disagree: the controller's play state was the view's, while the
 * dialog's facts were the dialog's. One transport reading
 * [ThemeSongPlaybackState] is the same bargain the trailer's section made, and it
 * is the only way audio-only playback - which has no platform controller at all -
 * gets seeking rather than one play button.
 *
 * ## The lifecycle rule both stages share
 *
 * A dialog is not a destination, so the platform never stops it: a theme kept
 * playing behind the home screen and behind the page it was opened from. Each stage
 * takes [paused], and pauses its own player when the dialog says the screen is gone.
 * Resuming does not restart playback - the reader asked for one play, not for a
 * track that comes back on its own - so the button is how it starts again.
 */

/**
 * The video half: a framework `VideoView` with the app's transport under it.
 *
 * `VideoView` rather than a hand-built `MediaPlayer` plus surface: it already owns
 * the surface attach/detach dance, and the one thing that would go wrong here - a
 * video plane that never attaches and plays sound over black - is the failure this
 * whole section exists to avoid. The view is never hidden, faded or given a layer;
 * the transport is composed beside it, not over it.
 */
@Composable
internal fun ThemeSongVideoStage(
    url: String,
    fullscreen: Boolean,
    paused: Boolean,
    onFailure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val holder = remember(url) { ThemeSongVideoHolder() }
    val playback = remember(url) { ThemeSongPlaybackState() }
    // The factory below runs once and keeps the lambda it was handed, so a captured
    // `paused` would be the value from the frame the view was built. The state object
    // is what the dialog writes; the lambda reads it when it is called.
    val pausedNow by rememberUpdatedState(paused)

    fun syncFrom(view: VideoView) {
        playback.sync(
            positionMillis = runCatching { view.currentPosition }.getOrDefault(0),
            durationMillis = runCatching { view.duration }.getOrDefault(0),
            playing = runCatching { view.isPlaying }.getOrDefault(false)
        )
    }

    LaunchedEffect(url) {
        while (true) {
            holder.view?.let(::syncFrom)
            delay(THEME_SONG_PLAYBACK_TICK_MILLIS)
        }
    }

    LaunchedEffect(paused) {
        if (!paused) return@LaunchedEffect
        holder.view?.let { view ->
            runCatching { view.pause() }
            syncFrom(view)
        }
    }

    DisposableEffect(url) {
        onDispose {
            // Stopping releases the decoder; dropping the reference is what keeps a
            // tick from reading a view the composition has already let go.
            holder.view?.let { view -> runCatching { view.stopPlayback() } }
            holder.view = null
        }
    }

    val toggle: () -> Unit = {
        holder.view?.let { view ->
            runCatching {
                if (runCatching { view.isPlaying }.getOrDefault(false)) {
                    view.pause()
                } else {
                    // A play call on a finished view does nothing on some devices:
                    // rewind first, then start, so the button always means "play".
                    if (playback.hasEnded) view.seekTo(0)
                    view.start()
                }
            }.onFailure { onFailure() }
            syncFrom(view)
        }
    }

    val seek: (Float) -> Unit = { seconds ->
        holder.view?.let { view ->
            val target = themeSongSeekTarget(seconds, playback.durationSeconds)
            runCatching { view.seekTo((target * 1000f).toInt()) }
            syncFrom(view)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // One layout for both modes. The column is centred in the stage, so portrait
        // puts the transport directly under the picture instead of at the bottom of a
        // tall empty area, and the theatre puts the same column under a picture that
        // has grown to the height it has. The `AndroidView` is the same call site in
        // both, so toggling fullscreen cannot build a second player or restart the
        // track.
        Column(
            modifier = if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .testTag("theme_player_video_surface"),
                factory = { context ->
                    VideoView(context).apply {
                        setOnPreparedListener { player ->
                            if (holder.view !== this) return@setOnPreparedListener
                            player.isLooping = false
                            playback.onPrepared(player.duration)
                            // The reader opened the player, so the first frame may
                            // start on its own - but never while the screen is gone.
                            if (!pausedNow) {
                                runCatching { start() }.onFailure { onFailure() }
                            }
                            syncFrom(this)
                        }
                        setOnErrorListener { _, _, _ ->
                            if (holder.view === this) onFailure()
                            true
                        }
                        setOnCompletionListener {
                            if (holder.view === this) playback.onCompleted()
                        }
                        holder.view = this
                        setVideoURI(Uri.parse(url))
                    }
                }
            )
            ThemeSongTransportBar(
                playback = playback,
                onToggle = toggle,
                onSeek = seek,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            )
        }
    }
}

/** A plain holder, not Compose state: the view is written in the factory. */
private class ThemeSongVideoHolder(var view: VideoView? = null)

/**
 * The audio half: an artwork card with the same transport under it.
 *
 * `MediaPlayer` rather than a second `VideoView` with no picture: this is an `.ogg`,
 * and a video surface for it is a decoder asked to do nothing. The player itself is
 * `createThemeSongMediaPlayer` - Dantotsu's `createThemeMediaPlayer`, ported with its
 * music attributes, its three listeners and its stop-then-release order - so this
 * stage only owns when it exists and when it is taken away. It is created in a
 * `DisposableEffect` keyed on the URL, so switching themes - or switching this theme
 * to its video track - stops and releases the previous session instead of leaving it
 * playing under the new one.
 */
@Composable
internal fun ThemeSongAudioStage(
    url: String,
    artworkUrl: String?,
    title: String?,
    artist: String?,
    kind: String?,
    fullscreen: Boolean,
    paused: Boolean,
    onFailure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playback = remember(url) { ThemeSongPlaybackState() }
    val player = remember(url) { mutableStateOf<MediaPlayer?>(null) }
    val pausedNow by rememberUpdatedState(paused)

    fun syncFrom(mediaPlayer: MediaPlayer) {
        playback.sync(
            positionMillis = runCatching { mediaPlayer.currentPosition }.getOrDefault(0),
            durationMillis = runCatching { mediaPlayer.duration }.getOrDefault(0),
            playing = runCatching { mediaPlayer.isPlaying }.getOrDefault(false)
        )
    }

    DisposableEffect(url) {
        // A prepare can outlive a rapid close. The callback then runs against a
        // released player, so the helper checks this flag before every delivery.
        // Dantotsu's prepared listener does the same with its `isAdded` check.
        var disposed = false
        val mediaPlayer = openThemeSongAudio(
            url = url,
            isDisposed = { disposed },
            onPrepared = { prepared ->
                playback.onPrepared(prepared.duration)
                if (!pausedNow) {
                    runCatching { prepared.start() }
                        .onSuccess { syncFrom(prepared) }
                        .onFailure { onFailure() }
                }
            },
            onCompleted = { finished ->
                playback.onCompleted()
                syncFrom(finished)
            },
            onFailed = onFailure
        )
        player.value = mediaPlayer
        if (mediaPlayer != null) {
            runCatching { mediaPlayer.prepareAsync() }.onFailure { onFailure() }
        }
        onDispose {
            disposed = true
            player.value = null
            releaseThemeSongAudio(mediaPlayer)
        }
    }

    LaunchedEffect(url) {
        while (true) {
            player.value?.let(::syncFrom)
            delay(THEME_SONG_PLAYBACK_TICK_MILLIS)
        }
    }

    LaunchedEffect(paused) {
        if (!paused) return@LaunchedEffect
        player.value?.let { mediaPlayer ->
            runCatching { mediaPlayer.pause() }
            syncFrom(mediaPlayer)
        }
    }

    val toggle: () -> Unit = {
        player.value?.let { mediaPlayer ->
            runCatching {
                if (runCatching { mediaPlayer.isPlaying }.getOrDefault(false)) {
                    mediaPlayer.pause()
                } else {
                    if (playback.hasEnded) mediaPlayer.seekTo(0)
                    mediaPlayer.start()
                }
            }.onFailure { onFailure() }
            syncFrom(mediaPlayer)
        }
    }

    val seek: (Float) -> Unit = { seconds ->
        player.value?.let { mediaPlayer ->
            val target = themeSongSeekTarget(seconds, playback.durationSeconds)
            runCatching { mediaPlayer.seekTo((target * 1000f).toInt()) }
            syncFrom(mediaPlayer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        artworkUrl?.let { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(vertical = 10.dp)
            ) {
                kind?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.62f)
                    )
                }
                title?.let {
                    Text(
                        text = it,
                        style = if (fullscreen) {
                            MaterialTheme.typography.headlineSmall
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                artist?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.74f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ThemeSongTransportBar(
                playback = playback,
                onToggle = toggle,
                onSeek = seek,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Dantotsu's player for one URL, or null when construction itself refused.
 *
 * Split out of the stage because construction is where the port's trap lives:
 * `createThemeSongMediaPlayer` starts a prepare that can finish after the screen is
 * gone, and Dantotsu's `isAdded` check has no equivalent here unless the callbacks
 * look at [isDisposed]. A prepare that outlives the stage releases the player itself,
 * because nothing else will ever call release on it.
 */
private fun openThemeSongAudio(
    url: String,
    isDisposed: () -> Boolean,
    onPrepared: (MediaPlayer) -> Unit,
    onCompleted: (MediaPlayer) -> Unit,
    onFailed: () -> Unit
): MediaPlayer? = try {
    createThemeSongMediaPlayer(
        url = url,
        onPrepared = { prepared ->
            if (isDisposed()) {
                runCatching { prepared.release() }
            } else {
                onPrepared(prepared)
            }
        },
        onCompleted = { finished -> if (!isDisposed()) onCompleted(finished) },
        onFailed = { if (!isDisposed()) onFailed() }
    )
} catch (e: Exception) {
    onFailed()
    null
}

/**
 * Dantotsu's stop-then-release order, kept.
 *
 * A released player that was still started can leave the audio session open on some
 * devices, which is audible as a track that keeps playing under a screen that says it
 * stopped.
 */
private fun releaseThemeSongAudio(mediaPlayer: MediaPlayer?) {
    if (mediaPlayer == null) return
    runCatching { mediaPlayer.stop() }
    runCatching { mediaPlayer.release() }
}

/**
 * Elapsed, a draggable track and the total, with the three transport buttons under it.
 *
 * The slider follows a draft only while it is being dragged: the thumb is what the
 * finger says and the seek is committed on release, so a slow CDN cannot fight the
 * drag. It is the bound slider state rather than the retired value-first form, for
 * the reason recorded in `BoundSliderState`: a state object that only reads its
 * initial value stops following the player, and this one is rewritten every 400 ms.
 *
 * The two skip buttons and the play glyph are the trailer's transport vocabulary at
 * the same sizes, because this is the same app asking the reader to do the same
 * thing. Only the labels differ: they say "theme", not "trailer", so a screen
 * reader is not told the wrong thing is playing.
 */
@Composable
internal fun ThemeSongTransportBar(
    playback: ThemeSongPlaybackState,
    onToggle: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var scrubSeconds by remember { mutableStateOf<Float?>(null) }
    val end = playback.durationSeconds
    val limit = if (end > 0f) end else 1f
    val shown = (scrubSeconds ?: playback.positionSeconds).coerceIn(0f, limit)
    val enabled = playback.isReady

    Column(
        modifier = modifier.testTag("theme_player_transport"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatThemeSongTime(shown),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f),
                // A fixed lane on both clocks: a digit arriving would otherwise
                // shift the track under the reader's thumb.
                modifier = Modifier.width(THEME_SONG_TIME_LANE)
            )
            Slider(
                state = rememberBoundSliderState(value = shown, trackRange = 0f..limit),
                onValueChange = { scrubSeconds = it },
                onValueChangeFinished = {
                    scrubSeconds?.let(onSeek)
                    scrubSeconds = null
                },
                enabled = playback.seekEnabled,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                    disabledThumbColor = Color.White.copy(alpha = 0.38f),
                    disabledActiveTrackColor = Color.White.copy(alpha = 0.38f),
                    disabledInactiveTrackColor = Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("theme_player_timeline")
            )
            Text(
                text = if (end > 0f) formatThemeSongTime(end) else "--:--",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.End,
                modifier = Modifier.width(THEME_SONG_TIME_LANE)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ThemeTransportSkip(
                label = "−10s",
                description = "Rewind 10 seconds",
                testTag = "theme_player_rewind",
                enabled = enabled,
                onClick = { onSeek(playback.positionSeconds - THEME_SONG_SKIP_SECONDS) }
            )
            ThemeTransportPlayPause(
                enabled = enabled,
                isPlaying = playback.isPlaying,
                hasEnded = playback.hasEnded,
                onClick = onToggle
            )
            ThemeTransportSkip(
                label = "+10s",
                description = "Forward 10 seconds",
                testTag = "theme_player_forward",
                enabled = enabled,
                onClick = { onSeek(playback.positionSeconds + THEME_SONG_SKIP_SECONDS) }
            )
        }
    }
}

@Composable
private fun ThemeTransportSkip(
    label: String,
    description: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = if (enabled) 0.14f else 0.06f),
        modifier = Modifier
            .size(44.dp)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.38f)
            )
        }
    }
}

@Composable
private fun ThemeTransportPlayPause(
    enabled: Boolean,
    isPlaying: Boolean,
    hasEnded: Boolean,
    onClick: () -> Unit
) {
    val label = when {
        hasEnded -> "Replay the theme"
        isPlaying -> "Pause the theme"
        else -> "Play the theme"
    }
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = if (enabled) 0.20f else 0.08f),
        modifier = Modifier
            .size(52.dp)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .testTag("theme_player_toggle")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) AppVectorIcons.Pause else AppVectorIcons.Play,
                contentDescription = label,
                tint = Color.White.copy(alpha = if (enabled) 1f else 0.38f),
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/** One lane for each clock, so the track does not move while a digit changes. */
private val THEME_SONG_TIME_LANE = 44.dp

/**
 * "1:04" and "1:02:03", with the hours dropped when there are none.
 *
 * A locale-pinned format: the reader's locale decides digit groups, and a Hindi
 * locale renders `%d` as Devanagari digits - correct for a date and wrong for a
 * transport clock that has to line up under a slider on every device. A negative or
 * non-finite value is "0:00".
 *
 * It used to live in the trailer player and be imported from there. The trailer
 * player is gone; the clock has to stay, so the formatter moved to its only caller.
 */
private fun formatThemeSongTime(seconds: Float): String {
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
