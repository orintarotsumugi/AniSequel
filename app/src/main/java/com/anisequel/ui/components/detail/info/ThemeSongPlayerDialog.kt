package com.anisequel.ui.components.detail.info

import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.anisequel.data.model.ThemeSong
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.findActivity
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.theme.LocalImmersiveMode

/**
 * The in-app player behind one theme card.
 *
 * ## Why the framework and not Media3
 *
 * Media3 is the right answer for a player that owns playback for the app -
 * queueing, subtitles, background audio, a notification. This is the opposite:
 * one six-second .webm clicked from a card, with no queue and no second screen.
 * That is the threshold, and it is deliberate: when theme playback grows a
 * queue, PiP, subtitles or background audio, this dialog moves to Media3. Until
 * then ExoPlayer would put a media dependency and a second surface lifecycle
 * into a page whose whole job is reading, to replace a VideoView the platform
 * already ships. VideoView handles the WebM streams AnimeThemes serves on
 * API 31+, and MediaController supplies seek and play/pause without a custom
 * transport row.
 *
 * ## The track is chosen on evidence
 *
 * Before this dialog draws a video surface it asks
 * [ThemeSongCodecProbe.canDecodeVideo] whether the platform has a decoder for
 * that stream's video track. The old order started the video and offered audio
 * only after `onError` - a reactive fallback that turns an unsupported codec into
 * a black frame and a second tap. The probe is optimistic on an unreadable
 * header, so the `onError` fallback stays as the safety net; only a positive
 * "no video track" or "no decoder" answer steers the dialog to audio before
 * playback starts.
 *
 * It is still an in-app dialog rather than an external Intent. The old comment
 * here argued for the Intent; the failure it hid is that a browser cannot tell
 * this page that a CDN link is dead or that the codec is unsupported. The page
 * can, and the audio fallback below is only reachable because it can. The browser
 * stays as the permanent escape hatch for archival or otherwise unsupported
 * media; it is never the default.
 *
 * ## What is deliberately absent
 *
 * No auto-advance, no queue, no PiP and no background playback. The dialog
 * starts the track the user tapped and stops when it closes. Playback state is
 * local to this surface; nothing here outlives it.
 */
@Composable
internal fun ThemeSongPlayerDialog(
    theme: ThemeSong,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val video = theme.videoUrl?.takeIf { it.isNotBlank() }
    val audio = theme.audioUrl?.takeIf { it.isNotBlank() }
    var useAudio by remember(theme.label) { mutableStateOf(video == null) }
    var videoFailed by remember(theme.label) { mutableStateOf(false) }
    var audioFailed by remember(theme.label) { mutableStateOf(false) }
    // The stage stays off the video track until the device has answered whether it
    // can decode that track. Starting video first and waiting for onError is the
    // reactive fallback this check exists to remove; it stays as the safety net for
    // a stream the probe could not read.
    var checkingVideo by remember(theme.label) { mutableStateOf(video != null && audio != null) }
    LaunchedEffect(theme.label, video, audio) {
        if (video != null && audio != null) {
            if (!ThemeSongCodecProbe.canDecodeVideo(video)) useAudio = true
            checkingVideo = false
        }
    }
 val external = externalThemeUrl(video, audio, useAudio)
    // A theme no longer turns the phone sideways just because it has a picture.
    // Opening from a card lands in the portrait sheet like every other detail
    // surface; landscape is an explicit choice made with the fullscreen control.
    // The old automatic request was also the fragile part of opening the player -
    // the window was already being composed while the Activity's orientation
    // changed underneath it.
    //
    // The Activity deliberately does not pin an orientation. This is the one surface
    // that can ask for one, and it hands the previous value back when it closes: the
    // reader's own rotation lock must survive the player.
    val activity = remember(context) { context.findActivity() }
    val initialOrientation = remember(activity, theme.label) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    var theater by remember(theme.label) { mutableStateOf(false) }
    LaunchedEffect(activity, theme.label, theater, video) {
        if (activity != null) {
            activity.requestedOrientation = if (theater && video != null) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                initialOrientation
            }
        }
    }
    DisposableEffect(activity, theme.label) {
        onDispose { activity?.requestedOrientation = initialOrientation }
    }
    val downloadPlan = theme.downloadPlan(useAudio)
 val startDownload: () -> Unit = { startThemeSongDownload(context, downloadPlan) }
    ThemeSongPlayerWindow(
 state = ThemeSongPlayerWindowState(
 theme = theme,
 context = context,
 video = video,
 audio = audio,
 useAudio = useAudio,
 checkingVideo = checkingVideo,
 videoFailed = videoFailed,
 audioFailed = audioFailed,
 external = external,
 theater = theater,
 downloadPlan = downloadPlan
 ),
 onUseAudio = { useAudio = it },
 onVideoFailed = { videoFailed = true },
 onAudioFailed = { audioFailed = true },
 onTheaterChange = { theater = it },
 onDismiss = onDismiss
 )
}
/**
 * The dialog window itself: the stage, the header and the portrait facts.
 *
 * Split out of [ThemeSongPlayerDialog] because the window body is where the theatre
 * and the portrait sheet decide what to draw, and the state and orientation that
 * feed it belong to the screen rather than to the window. The window still reads
 * the same values - it just asks one state object for them.
 */
@Composable
private fun ThemeSongPlayerWindow(
 state: ThemeSongPlayerWindowState,
 onUseAudio: (Boolean) -> Unit,
 onVideoFailed: () -> Unit,
 onAudioFailed: () -> Unit,
 onTheaterChange: (Boolean) -> Unit,
 onDismiss: () -> Unit
) {
 val theme = state.theme
 val context = state.context
 val video = state.video
 val audio = state.audio
 val useAudio = state.useAudio
 val checkingVideo = state.checkingVideo
 val videoFailed = state.videoFailed
 val audioFailed = state.audioFailed
 val external = state.external
 val theater = state.theater
 val downloadPlan = state.downloadPlan
 val startDownload: () -> Unit = { startThemeSongDownload(context, downloadPlan) }
 Dialog(
        onDismissRequest = {
            if (theater) {
                onTheaterChange(false)
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            DialogImmersiveEffect(enabled = theater || LocalImmersiveMode.current)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = if (theater) 0.dp else 16.dp),
                verticalArrangement = if (theater) {
                    Arrangement.spacedBy(0.dp)
                } else {
                    Arrangement.spacedBy(14.dp)
                }
            ) {
                if (!theater) Spacer(modifier = Modifier.height(4.dp))
                ThemeSongPlayerHeader(
                    themeLabel = theme.label,
                    themeTitle = theme.title,
                    canDownload = downloadPlan != null,
                    theater = theater,
                    onDownload = startDownload,
                    onToggleTheater = if (video != null) {
                        { onTheaterChange(!theater) }
                    } else {
                        null
                    },
                    onClose = onDismiss,
                    modifier = Modifier.padding(horizontal = if (theater) 16.dp else 0.dp)
                )
                ThemeSongPlayerStage(
                    video = video,
                    audio = audio,
                    useAudio = useAudio,
                    checkingVideo = checkingVideo,
                    videoFailed = videoFailed,
                    audioFailed = audioFailed,
                    artworkUrl = theme.artworkUrl,
                    title = theme.title,
                    artist = theme.artist,
                    external = external,
                    fullscreen = theater,
                    onVideoFailed = {
 onVideoFailed()
 if (audio == null) onAudioFailed()
                    },
 onAudioFailed = onAudioFailed,
 onPlayAudio = audio?.let { { onUseAudio(true) } },
                    onOpenExternal = { url -> openExternalUrlOrCopy(context, url) }
                )
 if (!theater) {
 ThemeSongPlayerDetails(
 theme = theme,
 video = video,
 audio = audio,
 useAudio = useAudio,
 checkingVideo = checkingVideo,
 videoFailed = videoFailed,
 audioFailed = audioFailed,
 external = external,
 onUseAudio = onUseAudio,
 onOpenExternal = { url -> openExternalUrlOrCopy(context, url) }
 )
 }
            }
        }
    }
}




/**
 * One screen of the player, gathered so the window takes a value instead of ten
 * arguments. The context is the Activity that hosts the dialog; the rest is what
 * the stage and the facts read.
 */
private data class ThemeSongPlayerWindowState(
 val theme: ThemeSong,
 val context: Context,
 val video: String?,
 val audio: String?,
 val useAudio: Boolean,
 val checkingVideo: Boolean,
 val videoFailed: Boolean,
 val audioFailed: Boolean,
 val external: String?,
 val theater: Boolean,
 val downloadPlan: ThemeSongDownloadPlan?
)

/**
 * The portrait facts under the stage: the playback mode, the theme details and the
 * attribution footer. Their job is to be absent while the theatre is up, so the
 * dialog body asks one question instead of carrying every row behind a check.
 */
@Composable
private fun ThemeSongPlayerDetails(
 theme: ThemeSong,
 video: String?,
 audio: String?,
 useAudio: Boolean,
 checkingVideo: Boolean,
 videoFailed: Boolean,
 audioFailed: Boolean,
 external: String?,
 onUseAudio: (Boolean) -> Unit,
 onOpenExternal: (String) -> Unit
) {
                    ThemeSongPlaybackModeRow(
                        video = video,
                        audio = audio,
                        useAudio = useAudio,
                        checkingVideo = checkingVideo,
                        videoFailed = videoFailed,
                        audioFailed = audioFailed,
                        onUseAudio = onUseAudio
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ThemeFact("Song", theme.title ?: "Not listed")
                        theme.artist?.let { ThemeFact("Artist", it) }
                        theme.episodes?.let { ThemeFact("Episodes", it) }
                        if (theme.spoiler) {
                            Text(
                                text = "Marked as a spoiler on AnimeThemes",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.58f)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Themes from AnimeThemes.moe",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.52f),
                            modifier = Modifier.weight(1f)
                        )
                        external?.let { url ->
                            TextButton(
                                onClick = { onOpenExternal(url) },
                                modifier = Modifier.testTag("theme_player_external")
                            ) {
                                Text(
                                    text = "Open in browser",
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
}
/**
 * The player's title and its three controls, shared by both layouts.
 *
 * Extracted from the dialog body because the theatre and the portrait sheet draw
 * the same row at different widths, and a second copy is where the download and
 * fullscreen buttons would slowly stop agreeing about what they do. The close
 * button is last and always present: the hint does not cover a dialog, and the
 * back gesture has to commit to an exit even mid-landscape.
 */
@Composable
private fun ThemeSongPlayerHeader(
    themeLabel: String,
    themeTitle: String?,
    canDownload: Boolean,
    theater: Boolean,
    onDownload: () -> Unit,
    onToggleTheater: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = themeLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White.copy(alpha = 0.72f)
            )
            Text(
                text = themeTitle ?: "Theme song",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        onToggleTheater?.let { toggle ->
            IconButton(
                onClick = toggle,
                modifier = Modifier.testTag("theme_player_fullscreen")
            ) {
                Icon(
                    imageVector = if (theater) {
                        AppVectorIcons.FullscreenCollapse
                    } else {
                        AppVectorIcons.FullscreenExpand
                    },
                    contentDescription = if (theater) "Exit fullscreen" else "Play in landscape",
                    tint = Color.White
                )
            }
        }
        if (canDownload) {
            IconButton(
                onClick = onDownload,
                modifier = Modifier.testTag("theme_player_download")
            ) {
                Icon(
                    imageVector = AppVectorIcons.Download,
                    contentDescription = "Download the theme song",
                    tint = Color.White
                )
            }
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("theme_player_close")
        ) {
            Icon(
                imageVector = AppVectorIcons.Close,
                contentDescription = "Close player",
                tint = Color.White
            )
        }
    }
}

/**
 * The Video/Audio switch, shown only once both tracks are known to work.
 *
 * It used to sit in the dialog body beside the stage, which made the dialog's one
 * ordering rule - a control that changes the track waits for the codec probe - a
 * condition among the layout. The rule is the whole function here.
 */
@Composable
private fun ThemeSongPlaybackModeRow(
    video: String?,
    audio: String?,
    useAudio: Boolean,
    checkingVideo: Boolean,
    videoFailed: Boolean,
    audioFailed: Boolean,
    onUseAudio: (Boolean) -> Unit
) {
    if (video != null && audio != null && !videoFailed && !audioFailed && !checkingVideo) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaybackModeButton(
                label = "Video",
                selected = !useAudio,
                testTag = "theme_player_video",
                onClick = { onUseAudio(false) }
            )
            PlaybackModeButton(
                label = "Audio",
                selected = useAudio,
                testTag = "theme_player_audio",
                onClick = { onUseAudio(true) }
            )
        }
    }
}

/**
 * The media half of the theme player.
 *
 * It is separate from [ThemeSongPlayerDialog] because the dialog also owns the probe,
 * the track switch, the facts and the browser escape hatch. Keeping the four states
 * here makes the order explicit: check, video, audio, then the failure panel.
 */
@Composable
private fun ColumnScope.ThemeSongPlayerStage(
    video: String?,
    audio: String?,
    useAudio: Boolean,
    checkingVideo: Boolean,
    videoFailed: Boolean,
    audioFailed: Boolean,
    artworkUrl: String?,
    title: String?,
    artist: String?,
    external: String?,
    fullscreen: Boolean = false,
    onVideoFailed: () -> Unit,
    onAudioFailed: () -> Unit,
    onPlayAudio: (() -> Unit)?,
    onOpenExternal: (String) -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .then(if (fullscreen) Modifier else Modifier.clip(RoundedCornerShape(24.dp)))
            .background(Color.White.copy(alpha = 0.06f))
    ) {
        if (checkingVideo) {
            CheckingStage()
        } else if (!useAudio && video != null && !videoFailed) {
            VideoStage(
                url = video,
                onFailure = onVideoFailed
            )
        } else if (useAudio && audio != null && !audioFailed) {
            AudioStage(
                url = audio,
                artworkUrl = artworkUrl,
                title = title,
                artist = artist,
                onFailure = onAudioFailed
            )
        } else {
            ThemePlaybackFailure(
                hasAudio = audio != null && !audioFailed,
                onPlayAudio = onPlayAudio,
                onOpenExternal = external?.let { url ->
                    { onOpenExternal(url) }
                }
            )
        }
    }
}

/**
 * A framework VideoView, with the platform controller anchored to it.
 *
 * The controller is the reason this is not a custom transport row: it brings
 * seek, play/pause and the elapsed-time readout, and it already knows how to
 * hide itself. The view is stopped in onDispose; a dialog that closes during
 * buffering must not leave a MediaPlayer holding the decoder.
 */
@Composable
private fun VideoStage(url: String, onFailure: () -> Unit) {
    val holder = remember(url) { VideoViewHolder() }

    DisposableEffect(url) {
        onDispose {
            holder.view?.stopPlayback()
            holder.view = null
        }
    }

    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                val controller = MediaController(context)
                controller.setAnchorView(this)
                setMediaController(controller)
                setOnPreparedListener { player ->
                    if (holder.view === this) {
                        player.isLooping = false
                        start()
                        controller.show()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (holder.view === this) onFailure()
                    true
                }
                setOnCompletionListener {
                    if (holder.view === this) controller.show()
                }
                holder.view = this
                setVideoURI(Uri.parse(url))
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
    )
}

/** A plain holder, not Compose state: the view is written in the factory. */
private class VideoViewHolder(var view: VideoView? = null)

/**
 * The audio-only track, for a theme whose video is missing or refused above.
 *
 * MediaPlayer rather than a second VideoView: there is no picture, and a
 * video surface for an .ogg is a decoder asked to do nothing. The play button
 * is the only transport the audio needs; the dialog owns the lifetime and
 * releases the player on close.
 */
@Composable
private fun AudioStage(
    url: String,
    artworkUrl: String?,
    title: String?,
    artist: String?,
    onFailure: () -> Unit
) {
    val player = remember(url) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(url) { mutableStateOf(false) }

    DisposableEffect(url) {
        // A prepare can outlive a rapid close. The callback then runs against a
        // released player, so both it and the error path check this flag first.
        var disposed = false
        val mediaPlayer = MediaPlayer()
        try {
            mediaPlayer.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mediaPlayer.setDataSource(url)
            mediaPlayer.setOnPreparedListener { prepared ->
                if (!disposed) {
                    runCatching { prepared.start() }
                        .onSuccess { playing = true }
                        .onFailure { onFailure() }
                }
            }
            mediaPlayer.setOnCompletionListener { if (!disposed) playing = false }
            mediaPlayer.setOnErrorListener { _, _, _ ->
                if (!disposed) {
                    playing = false
                    onFailure()
                }
                true
            }
            mediaPlayer.prepareAsync()
            player.value = mediaPlayer
        } catch (e: Exception) {
            runCatching { mediaPlayer.release() }
            onFailure()
        }
        onDispose {
            disposed = true
            player.value = null
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.release() }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                    .background(Color.Black.copy(alpha = 0.66f))
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.92f),
                modifier = Modifier
                    .size(72.dp)
                    .clickable(role = Role.Button) {
                        player.value?.let { mediaPlayer ->
                            runCatching {
                                if (mediaPlayer.isPlaying) {
                                    mediaPlayer.pause()
                                    playing = false
                                } else {
                                    mediaPlayer.start()
                                    playing = true
                                }
                            }.onFailure { onFailure() }
                        }
                    }
                    .testTag("theme_player_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playing) AppVectorIcons.Pause else AppVectorIcons.Play,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = Color.Black.copy(alpha = 0.86f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            title?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
            artist?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }
}

/**
 * The short window between opening the dialog and knowing which track can play.
 *
 * The probe is a network read of the container header. Drawing the video surface
 * during it would start the very playback the answer is about, so the stage waits
 * with the dialog's own black backing and a single progress mark. The label says
 * what is being waited on; a bare spinner over black reads as a stuck player.
 */
@Composable
private fun CheckingStage() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .padding(24.dp)
            .testTag("theme_player_checking")
    ) {
        CircularProgressIndicator(
            color = Color.White.copy(alpha = 0.82f),
            strokeWidth = 3.dp,
            modifier = Modifier.size(36.dp)
        )
        Text(
            text = "Checking this theme's video…",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun ThemePlaybackFailure(
    hasAudio: Boolean,
    onPlayAudio: (() -> Unit)?,
    onOpenExternal: (() -> Unit)?
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(28.dp)
    ) {
        Text(
            text = "This theme could not be played here.",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White
        )
        Text(
            text = "The file may be offline, or this device may not support its codec.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.64f)
        )
        if (hasAudio && onPlayAudio != null) {
            TextButton(
                onClick = onPlayAudio,
                modifier = Modifier.testTag("theme_player_play_audio")
            ) {
                Text("Play the audio track", color = Color.White.copy(alpha = 0.88f))
            }
        }
        onOpenExternal?.let {
            TextButton(
                onClick = it,
                modifier = Modifier.testTag("theme_player_open_external")
            ) {
                Text("Open in browser", color = Color.White.copy(alpha = 0.88f))
            }
        }
    }
}

@Composable
private fun PlaybackModeButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent,
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "playback_mode_container"
    )
    val borderColor by animateColorAsState(
        targetValue = Color.White.copy(alpha = if (selected) 0.42f else 0.16f),
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "playback_mode_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.58f),
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "playback_mode_content"
    )

    Surface(
        shape = ExpressiveShapes.pill,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .semantics { this.selected = selected }
            .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ThemeFact(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.46f),
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.82f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
