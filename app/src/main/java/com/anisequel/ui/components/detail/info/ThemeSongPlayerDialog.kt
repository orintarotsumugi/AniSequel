package com.anisequel.ui.components.detail.info

import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anisequel.data.model.ThemePlaybackSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.findActivity
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.theme.LocalImmersiveMode
import kotlinx.coroutines.delay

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
 * API 31+.
 *
 * ## The transport is the app's, and one of them
 *
 * The video stage used to attach a `MediaController`, which brought a seek bar and
 * a play/pause drawn in the platform's own colours, and the audio stage had a
 * single play button because `MediaController` only anchors to a video surface. A
 * six-second theme could be paused but not scrubbed, and the two tracks offered
 * different controls for the same song. `ThemeSongPlaybackStages.kt` now drives both
 * from one `ThemeSongPlaybackState`, so the timeline, the clock and the glyph are
 * the same objects whichever track is up - and the dialog's portrait sheet has the
 * same controls the theatre does.
 *
 * ## The theatre's chrome rides over the picture
 *
 * In landscape the stage is the whole window and the title row and transport are
 * overlays over the video, with a scrim under each. They fade out a few seconds
 * into playback and a tap on the picture brings them back. The sheet keeps its
 * transport directly under the picture. The frame is the same `AndroidView` in
 * both, so asking for the theatre resizes the player instead of building a second
 * one and restarting the track.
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
 * playback starts. That check is remembered per stream for the life of the
 * process, so a replay opens straight onto the track the device already proved,
 * and the checking phase is only the first open of a stream. When a stream the
 * probe could not read is refused by the player anyway, the fallback switches to
 * the audio track itself: it is the same answer, and the reader has already
 * tapped once.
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
 * No auto-advance, no queue, no PiP and no background playback. The dialog starts
 * the track the user tapped and stops when it closes - including when the screen it
 * was on goes away, which the platform never tells a dialog on its own. Playback
 * state is local to this surface; nothing here outlives it.
 */
@Composable
internal fun ThemeSongPlayerDialog(
    selection: ThemePlaybackSelection,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val video = selection.videoUrl?.takeIf { it.isNotBlank() }
    val audio = selection.audioUrl?.takeIf { it.isNotBlank() }
    // A replay already knows its answer: the probe keeps one per stream, so the
    // dialog can open without a "Checking..." frame at all. Null means this stream
    // has not been read yet, and only then is the check worth showing.
    val knownVideoSupport = remember(selection.themeLabel, video) {
        video?.takeIf { audio != null }?.let(ThemeSongCodecProbe::cachedAnswer)
    }
    var useAudio by remember(selection.themeLabel) {
        mutableStateOf(video == null || selection.audioOnly || knownVideoSupport == false)
    }
    var videoFailed by remember(selection.themeLabel) { mutableStateOf(false) }
    var audioFailed by remember(selection.themeLabel) { mutableStateOf(false) }
    // The stage stays off the video track until the device has answered whether it
    // can decode that track. Starting video first and waiting for onError is the
    // reactive fallback this check exists to remove; it stays as the safety net for
    // a stream the probe could not read.
    var checkingVideo by remember(selection.themeLabel) {
        mutableStateOf(video != null && audio != null && !selection.audioOnly && knownVideoSupport == null)
    }
    LaunchedEffect(selection.themeLabel, video, audio) {
        if (video != null && audio != null && !selection.audioOnly) {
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
    val initialOrientation = remember(activity, selection.themeLabel) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    var theater by remember(selection.themeLabel) { mutableStateOf(false) }
    LaunchedEffect(activity, selection.themeLabel, theater, video) {
        if (activity != null) {
            activity.requestedOrientation = if (theater && video != null) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                initialOrientation
            }
        }
    }
    // The theatre's chrome hides itself after a few seconds of playback and comes
    // back on a tap over the picture. It used to sit permanently on screen, which is
    // what made "fullscreen" a picture with a header row above it and a transport
    // strip below it. The epoch is the restart signal: every tap and every transport
    // control bumps it, so the countdown begins at the last thing the reader did
    // rather than at the moment the chrome appeared.
    var chromeVisible by remember(selection.themeLabel, theater) { mutableStateOf(true) }
    var chromeEpoch by remember(selection.themeLabel) { mutableStateOf(0) }
    var playing by remember(selection.themeLabel) { mutableStateOf(false) }
    val toggleChrome: () -> Unit = {
        chromeVisible = !chromeVisible
        chromeEpoch++
    }
    val noteChromeInteraction: () -> Unit = { chromeEpoch++ }
    // Pausing brings the controls back: a paused picture with nothing to press and
    // no visible way to resume is the one state a hiding chrome must not leave.
    LaunchedEffect(playing) {
        if (!playing) chromeVisible = true
    }
    LaunchedEffect(theater, chromeVisible, playing, chromeEpoch) {
        if (!theater || !chromeVisible || !playing) return@LaunchedEffect
        delay(THEME_SONG_CHROME_TIMEOUT_MILLIS)
        chromeVisible = false
    }
    DisposableEffect(activity, selection.themeLabel) {
        onDispose { activity?.requestedOrientation = initialOrientation }
    }
    // A dialog is not a destination, so the platform never stops it: the theme used
    // to keep playing behind the home screen and behind the page it was opened from.
    // `rememberIsResumed` reads the Activity's lifecycle rather than the dialog
    // window's, which can stay RESUMED while the app is gone. The first reading is
    // not a transition, and coming back does not restart the track - the reader
    // pressed play once, and a track that resumes by itself is not something they
    // asked for.
    val resumed = rememberIsResumed()
    var allowPlayback by remember(selection.themeLabel) { mutableStateOf(true) }
    var lastResumed by remember(selection.themeLabel) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(resumed) {
        val previous = lastResumed
        lastResumed = resumed
        if (previous == null) return@LaunchedEffect
        allowPlayback = resumed
    }
    val downloadPlan = selection.downloadPlan(useAudio)
    ThemeSongPlayerWindow(
        state = ThemeSongPlayerWindowState(
            selection = selection,
            context = context,
            video = video,
            audio = audio,
            useAudio = useAudio,
            checkingVideo = checkingVideo,
            videoFailed = videoFailed,
            audioFailed = audioFailed,
            external = external,
            theater = theater,
            chromeVisible = chromeVisible,
            paused = !allowPlayback,
            downloadPlan = downloadPlan
        ),
        onUseAudio = { useAudio = it },
        onVideoFailed = { videoFailed = true },
        onAudioFailed = { audioFailed = true },
        onTheaterChange = { theater = it },
        onToggleChrome = toggleChrome,
        onChromeInteraction = noteChromeInteraction,
        onPlayingChange = { playing = it },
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
    onToggleChrome: () -> Unit,
    onChromeInteraction: () -> Unit,
    onPlayingChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val theater = state.theater
    val context = state.context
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
        ThemeSongPlayerWindowSurface(
            state = state,
            onDownload = startDownload,
            onUseAudio = onUseAudio,
            onVideoFailed = onVideoFailed,
            onAudioFailed = onAudioFailed,
            onTheaterChange = onTheaterChange,
            onToggleChrome = onToggleChrome,
            onChromeInteraction = onChromeInteraction,
            onPlayingChange = onPlayingChange,
            onDismiss = onDismiss
        )
    }
}

/** The sheet or theatre shell around the player's header and stage. */
@Composable
private fun ThemeSongPlayerWindowSurface(
    state: ThemeSongPlayerWindowState,
    onDownload: () -> Unit,
    onUseAudio: (Boolean) -> Unit,
    onVideoFailed: () -> Unit,
    onAudioFailed: () -> Unit,
    onTheaterChange: (Boolean) -> Unit,
    onToggleChrome: () -> Unit,
    onChromeInteraction: () -> Unit,
    onPlayingChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val selection = state.selection
    val theater = state.theater
    Surface(
        color = themeSongWindowSurfaceColor(theater),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // The portrait sheet carries the theme's artwork as a quiet wash
            // behind the whole surface; the theatre blackens to the video.
            if (!theater) {
                ThemeSongPlayerBackdrop(artworkUrl = selection.artworkUrl)
            }
            DialogImmersiveEffect(enabled = theater || LocalImmersiveMode.current)
            Column(
                modifier = themeSongWindowColumnModifier(theater),
                verticalArrangement = themeSongWindowArrangement(theater)
            ) {
                // The title row is the same three controls in both layouts; only
                // where it sits changes. In the sheet it is a sibling above the
                // stage, in the theatre the stage floats it over the picture - a
                // header row of its own is height the picture cannot get back.
                val header: @Composable (Modifier) -> Unit = { headerModifier ->
                    ThemeSongPlayerWindowHeader(
                        state = state,
                        onDownload = onDownload,
                        onTheaterChange = onTheaterChange,
                        onDismiss = onDismiss,
                        modifier = headerModifier
                    )
                }
                if (!theater) {
                    Spacer(modifier = Modifier.height(4.dp))
                    header(Modifier)
                }
                ThemeSongPlayerWindowStage(
                    state = state,
                    topChrome = { header(themeSongTopChromeModifier()) },
                    onToggleChrome = onToggleChrome,
                    onChromeInteraction = onChromeInteraction,
                    onPlayingChange = onPlayingChange,
                    onVideoFailed = onVideoFailed,
                    onUseAudio = onUseAudio,
                    onAudioFailed = onAudioFailed
                )
                if (!theater) {
                    ThemeSongPlayerDetails(
                        selection = selection,
                        video = state.video,
                        audio = state.audio,
                        useAudio = state.useAudio,
                        checkingVideo = state.checkingVideo,
                        videoFailed = state.videoFailed,
                        audioFailed = state.audioFailed,
                        external = state.external,
                        onUseAudio = onUseAudio,
                        onOpenExternal = { url -> openExternalUrlOrCopy(state.context, url) }
                    )
                }
            }
        }
    }
}

@Composable
private fun themeSongWindowSurfaceColor(theater: Boolean): Color =
    if (theater) Color.Black else MaterialTheme.colorScheme.surface

@Composable
private fun themeSongWindowColumnModifier(theater: Boolean): Modifier = Modifier
    .fillMaxSize()
    // The theatre's picture goes to the glass; only its floating chrome keeps
    // clear of the bars and the cutout, and it pads itself. Insetting the whole
    // column here is what used to leave a black border around a "full-screen"
    // video.
    .then(
        if (theater) {
            Modifier
        } else {
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
        }
    )
    .padding(horizontal = if (theater) 0.dp else 16.dp)

private fun themeSongWindowArrangement(theater: Boolean): Arrangement.Vertical =
    Arrangement.spacedBy(if (theater) 0.dp else 14.dp)

@Composable
private fun themeSongTopChromeModifier(): Modifier = Modifier
    .windowInsetsPadding(
        WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top +
                WindowInsetsSides.Horizontal
        )
    )
    .padding(horizontal = 16.dp, vertical = 4.dp)

@Composable
private fun ThemeSongPlayerWindowHeader(
    state: ThemeSongPlayerWindowState,
    onDownload: () -> Unit,
    onTheaterChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selection = state.selection
    val theater = state.theater
    ThemeSongPlayerHeader(
        // The badge's OP1/ED2 is jargon on the card it came from; the player has
        // the room to say which half of the show this is.
        themeLabel = selection.kindLabel,
        themeTitle = selection.title,
        canDownload = state.downloadPlan != null,
        theater = theater,
        onDownload = onDownload,
        onToggleTheater = themeSongTheaterToggle(state.video, theater, onTheaterChange),
        onClose = playerHeaderClose(theater, onTheaterChange, onDismiss),
        modifier = modifier
    )
}

private fun themeSongTheaterToggle(
    video: String?,
    theater: Boolean,
    onTheaterChange: (Boolean) -> Unit
): (() -> Unit)? = if (video != null) {
    { onTheaterChange(!theater) }
} else {
    null
}

@Composable
private fun ColumnScope.ThemeSongPlayerWindowStage(
    state: ThemeSongPlayerWindowState,
    topChrome: @Composable () -> Unit,
    onToggleChrome: () -> Unit,
    onChromeInteraction: () -> Unit,
    onPlayingChange: (Boolean) -> Unit,
    onVideoFailed: () -> Unit,
    onUseAudio: (Boolean) -> Unit,
    onAudioFailed: () -> Unit
) {
    val selection = state.selection
    val audio = state.audio
    ThemeSongPlayerStage(
        video = state.video,
        audio = audio,
        useAudio = state.useAudio,
        checkingVideo = state.checkingVideo,
        videoFailed = state.videoFailed,
        audioFailed = state.audioFailed,
        artworkUrl = selection.artworkUrl,
        title = selection.title,
        artist = selection.artistLine,
        kind = selection.kindLabel,
        external = state.external,
        fullscreen = state.theater,
        paused = state.paused,
        chromeVisible = state.chromeVisible,
        onToggleChrome = onToggleChrome,
        onChromeInteraction = onChromeInteraction,
        onPlayingChange = onPlayingChange,
        topChrome = topChrome,
        onVideoFailed = {
            onVideoFailed()
            // A refused video is not a dead end: the theme usually has an
            // audio track, and the reader tapped once to hear it. Switching
            // here is the same promise the probe makes when it can answer
            // early, for the streams it could not read - no black frame, no
            // second tap.
            if (audio != null) onUseAudio(true) else onAudioFailed()
        },
        onAudioFailed = onAudioFailed,
        onPlayAudio = audio?.let { { onUseAudio(true) } },
        onOpenExternal = { url -> openExternalUrlOrCopy(state.context, url) }
    )
}

/**
 * One screen of the player, gathered so the window takes a value instead of ten
 * arguments. The context is the Activity that hosts the dialog; the rest is what
 * the stage and the facts read.
 */
private data class ThemeSongPlayerWindowState(
    val selection: ThemePlaybackSelection,
    val context: Context,
    val video: String?,
    val audio: String?,
    val useAudio: Boolean,
    val checkingVideo: Boolean,
    val videoFailed: Boolean,
    val audioFailed: Boolean,
    val external: String?,
    val theater: Boolean,
    val chromeVisible: Boolean,
    val paused: Boolean,
    val downloadPlan: ThemeSongDownloadPlan?
)

/**
 * The portrait facts under the stage: the playback mode, the theme details and the
 * attribution footer. Their job is to be absent while the theatre is up, so the
 * dialog body asks one question instead of carrying every row behind a check.
 */
@Composable
private fun ThemeSongPlayerDetails(
    selection: ThemePlaybackSelection,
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
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    Surface(
        shape = ExpressiveShapes.extraLarge,
        color = palette.card,
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            ThemeFact("Song", selection.title ?: "Not listed")
            selection.artistLine?.let { ThemeFact("Artist", it) }
            selection.episodesLabel?.let { ThemeFact("Episodes", it) }
            if (selection.spoiler) {
                Text(
                    text = "Marked as a spoiler on AnimeThemes",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "Themes from AnimeThemes.moe",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        external?.let { url ->
            TextButton(
                onClick = { onOpenExternal(url) },
                modifier = Modifier.testTag("theme_player_external")
            ) {
                Text(
                    text = "Open in browser",
                    color = scheme.primary
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
}

/**
 * The header's close action: mirrors Back, leaving theater first and only
 * closing the player outside it. The glyph alone used to close the whole
 * player from theater while Back stepped down a level - two answers to the
 * same affordance on the same screen. Extracted because the branch itself
 * pushed the dialog function past the complexity gate.
 */
internal fun playerHeaderClose(
    theater: Boolean,
    onTheaterChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
): () -> Unit = if (theater) {
    { onTheaterChange(false) }
} else {
    onDismiss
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
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    val titleColor = if (theater) Color.White else scheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // The kind pill uses the cover's second hue (tertiary) in the sheet,
            // matching the audio tile's badge; the theatre keeps white on picture.
            Surface(
                shape = ExpressiveShapes.pill,
                color = if (theater) Color.White.copy(alpha = 0.18f) else scheme.tertiaryContainer
            ) {
                Text(
                    text = themeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (theater) Color.White else scheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = themeTitle ?: "Theme song",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        onToggleTheater?.let { toggle ->
            ThemeSongHeaderAction(
                icon = if (theater) {
                    AppVectorIcons.FullscreenCollapse
                } else {
                    AppVectorIcons.FullscreenExpand
                },
                contentDescription = if (theater) "Exit fullscreen" else "Play in landscape",
                testTag = "theme_player_fullscreen",
                onClick = toggle,
                onPicture = theater
            )
        }
        if (canDownload) {
            ThemeSongHeaderAction(
                icon = AppVectorIcons.Download,
                contentDescription = "Download the theme song",
                testTag = "theme_player_download",
                onClick = onDownload,
                onPicture = theater
            )
        }
        ThemeSongHeaderAction(
            icon = AppVectorIcons.Close,
            contentDescription = "Close player",
            testTag = "theme_player_close",
            onClick = onClose,
            onPicture = theater
        )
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
    kind: String?,
    external: String?,
    fullscreen: Boolean = false,
    paused: Boolean = false,
    chromeVisible: Boolean = true,
    onToggleChrome: () -> Unit = {},
    onChromeInteraction: () -> Unit = {},
    onPlayingChange: (Boolean) -> Unit = {},
    topChrome: (@Composable () -> Unit)? = null,
    onVideoFailed: () -> Unit,
    onAudioFailed: () -> Unit,
    onPlayAudio: (() -> Unit)?,
    onOpenExternal: (String) -> Unit
) {
    val palette = rememberThemeSongPalette()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .then(if (fullscreen) Modifier else Modifier.clip(RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner)))
            .then(
                if (fullscreen) {
                    Modifier.background(Color.Black)
                } else {
                    Modifier.background(palette.stageGlass)
                }
            )
    ) {
        if (checkingVideo) {
            CheckingStage(artworkUrl = artworkUrl)
        } else if (!useAudio && video != null && !videoFailed) {
            ThemeSongVideoStage(
                url = video,
                artworkUrl = artworkUrl,
                fullscreen = fullscreen,
                paused = paused,
                chromeVisible = chromeVisible,
                onToggleChrome = onToggleChrome,
                onChromeInteraction = onChromeInteraction,
                onPlayingChange = onPlayingChange,
                onFailure = onVideoFailed
            )
        } else if (useAudio && audio != null && !audioFailed) {
            ThemeSongAudioStage(
                url = audio,
                artworkUrl = artworkUrl,
                title = title,
                artist = artist,
                kind = kind,
                fullscreen = fullscreen,
                paused = paused,
                onFailure = onAudioFailed
            )
        } else {
            ThemePlaybackFailure(
                hasAudio = audio != null && !audioFailed,
                onPlayAudio = onPlayAudio,
                onOpenExternal = external?.let { url ->
                    { onOpenExternal(url) }
                },
                onDark = fullscreen
            )
        }
        // The theatre's title row rides over the picture with the same fade as the
        // transport. It lives here rather than inside the video stage so the failure
        // panel and the audio fallback - which can both be what the theatre ends up
        // showing - still carry a close button.
        if (fullscreen) {
            topChrome?.let { chrome ->
                // The `Box` above masks this function's `ColumnScope` receiver, so
                // the scoped `AnimatedVisibility` needs a `Column` of its own. It
                // keeps the header overlaid and measures to nothing while hidden.
                Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn(ExpressiveMotion.FastEffects),
                        exit = fadeOut(ExpressiveMotion.FastEffects),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ThemeSongPictureTopScrim)
                    ) {
                        Box(Modifier.fillMaxWidth()) { chrome() }
                    }
                }
            }
        }
    }
}
