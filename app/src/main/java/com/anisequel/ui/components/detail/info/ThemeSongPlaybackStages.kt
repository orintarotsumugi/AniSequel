package com.anisequel.ui.components.detail.info

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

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
 * [ThemeSongPlaybackState] is the only way audio-only playback - which has no
 * platform controller at all - gets seeking rather than one play button.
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
 * The video half: a framework `VideoView`, and the app's transport over it in the
 * theatre and under it in the sheet.
 *
 * `VideoView` rather than a hand-built `MediaPlayer` plus surface: it already owns
 * the surface attach/detach dance, and the one thing that would go wrong here - a
 * video plane that never attaches and plays sound over black - is the failure this
 * whole section exists to avoid. The view itself is never hidden, faded or given a
 * layer, and it is one `AndroidView` call site in both layouts: the frame's size
 * changes, the composition does not, so opening the theatre cannot build a second
 * player or restart the track.
 *
 * ## Why the theatre's transport is not under the picture
 *
 * It used to be, and the landscape stage paid for it twice. The transport strip
 * took roughly a fifth of a phone's height, so the 16:9 frame was measured against
 * what was left and the picture arrived smaller than the screen could hold; the
 * header sat above that and took another row. The theatre now gives the whole
 * stage to the picture and floats the chrome over it, which is what "full screen"
 * has to mean for a video. The sheet keeps the transport directly under the
 * picture, because there the stage is tall and a strip at the bottom would be
 * nowhere near what it controls.
 *
 * ## What the wait looks like
 *
 * Opening a CDN stream takes a moment, and an empty `SurfaceView` is a black
 * rectangle that reads as a broken player. Until the platform reports the first
 * rendered frame - or while it reports buffering - a sibling scrim shows the page's
 * artwork and the app's loading indicator over the frame. It leaves on the
 * frame-rendered event, so it cannot sit between the reader and a picture that is
 * playing.
 */
@Composable
internal fun ThemeSongVideoStage(
    url: String,
    artworkUrl: String?,
    fullscreen: Boolean,
    paused: Boolean,
    chromeVisible: Boolean = true,
    onToggleChrome: () -> Unit = {},
    onChromeInteraction: () -> Unit = {},
    onPlayingChange: (Boolean) -> Unit = {},
    onFailure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val holder = remember(url) { ThemeSongVideoHolder() }
    val playback = remember(url) { ThemeSongPlaybackState() }
    // The factory below runs once and keeps the lambda it was handed, so a captured
    // `paused` would be the value from the frame the view was built. The state object
    // is what the dialog writes; the lambda reads it when it is called.
    val pausedNow = rememberUpdatedState(paused)
    // The frame is a black plane until something is drawn on it. Its first-frame flag
    // starts false so the artwork covers that plane from the first composable, and the
    // platform tells us when the picture is actually there.
    val frame = remember(url) { ThemeSongVideoFrame() }
    LaunchedEffect(playback.isReady) {
        if (!playback.isReady || frame.firstFrame) return@LaunchedEffect
        // The rendering-start event is the honest signal, but not every decoder
        // delivers it; a spinner that outlives the picture is the worse failure.
        delay(1_500)
        frame.firstFrame = true
    }

    // Keyed on `hasEnded` as well as the URL: a finished track has nothing left
    // to report, so the poll stops instead of waking every tick until the dialog
    // closes - and replaying flips `hasEnded` back and restarts it. The effect
    // key reads snapshot state, so the flip is what restarts this, not a re-poll.
    LaunchedEffect(url, playback.hasEnded) {
        if (playback.hasEnded) return@LaunchedEffect
        while (true) {
            holder.view?.let { view -> syncThemeSongVideo(view, playback) }
            delay(THEME_SONG_PLAYBACK_TICK_MILLIS)
        }
    }

    LaunchedEffect(paused) {
        if (!paused) return@LaunchedEffect
        holder.view?.let { view ->
            runCatching { view.pause() }
            syncThemeSongVideo(view, playback)
        }
    }

    // The theatre hides its chrome while the track plays, so the window has to know
    // whether it is playing at all - and it has to be told when this stage goes
    // away, or a stale `true` keeps the header hidden over the audio stage.
    LaunchedEffect(playback.isPlaying) { onPlayingChange(playback.isPlaying) }
    DisposableEffect(Unit) {
        onDispose { onPlayingChange(false) }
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
        holder.view?.let { view -> toggleThemeSongVideo(view, playback, onFailure) }
    }

    val seek: (Float) -> Unit = { seconds ->
        holder.view?.let { view -> seekThemeSongVideo(view, playback, seconds) }
    }

    val chromeTaps = remember { MutableInteractionSource() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // The sheet's transport sits directly under the picture, not at the bottom
        // of a tall empty stage. The picture is width-locked at 16:9 and centred, so
        // its height is the stage's width times nine sixteenths - which is exactly
        // where its bottom edge lands. The clamp is the compact-window case: in a
        // stage too short to hold the picture and the controls, the controls may
        // overlap the bottom of the picture rather than fall off the stage.
        val sheetFrameHeight = maxWidth * 9f / 16f
        val sheetTransportTop = minOf(
            maxHeight / 2 + sheetFrameHeight / 2 + THEME_SONG_TRANSPORT_GAP,
            (maxHeight - THEME_SONG_TRANSPORT_LANE).coerceAtLeast(0.dp)
        )

        ThemeSongVideoSurface(
            fullscreen = fullscreen,
            url = url,
            artworkUrl = artworkUrl,
            holder = holder,
            playback = playback,
            frame = frame,
            pausedNow = pausedNow,
            onFailure = onFailure
        )

        ThemeSongVideoChromeTap(
            fullscreen = fullscreen,
            chromeVisible = chromeVisible,
            chromeTaps = chromeTaps,
            onToggleChrome = onToggleChrome
        )

        ThemeSongVideoTransportOverlay(
            fullscreen = fullscreen,
            chromeVisible = chromeVisible,
            sheetTransportTop = sheetTransportTop,
            playback = playback,
            toggle = toggle,
            seek = seek,
            onChromeInteraction = onChromeInteraction
        )
    }
}

/**
 * The picture surface: one call site, one `VideoView`, either size.
 *
 * The theatre hands the frame the whole stage - a 16:9 stream is letterboxed inside
 * it by the platform, which is as large as the screen can show - while the sheet
 * keeps the width-locked rectangle it has always drawn. Branching the composition
 * instead would move the view to a new group and rebuild the player.
 *
 * `pausedNow` arrives as the state object, not its value: the AndroidView factory
 * keeps the lambda it was handed, so it must read the current pause decision through
 * the object whenever the platform asks, not the value from the frame it was built.
 */
@Composable
private fun BoxScope.ThemeSongVideoSurface(
    fullscreen: Boolean,
    url: String,
    artworkUrl: String?,
    holder: ThemeSongVideoHolder,
    playback: ThemeSongPlaybackState,
    frame: ThemeSongVideoFrame,
    pausedNow: State<Boolean>,
    onFailure: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = if (fullscreen) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .align(Alignment.Center)
        }
    ) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("theme_player_video_surface"),
            factory = { context ->
                createThemeSongVideoView(
                    context = context,
                    url = url,
                    holder = holder,
                    playback = playback,
                    frame = frame,
                    paused = { pausedNow.value },
                    onFailure = onFailure
                )
            }
        )
        ThemeSongFrameWait(
            artworkUrl = artworkUrl,
            frame = frame,
            paused = pausedNow.value
        )
    }
}

/**
 * The invisible tap layer over the theatre picture.
 *
 * The theatre's chrome hides while the track plays and comes back on a tap, which is
 * the gesture every video player taught the reader. The layer is under the transport
 * and under the floating header, so their buttons keep their own taps; it exists
 * only over the picture, where there is nothing else to press - and only in the
 * theatre, because the sheet's chrome never hides.
 */
@Composable
private fun BoxScope.ThemeSongVideoChromeTap(
    fullscreen: Boolean,
    chromeVisible: Boolean,
    chromeTaps: MutableInteractionSource,
    onToggleChrome: () -> Unit
) {
    if (fullscreen) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(
                    interactionSource = chromeTaps,
                    indication = null,
                    role = Role.Button,
                    onClickLabel = if (chromeVisible) {
                        "Hide the controls"
                    } else {
                        "Show the controls"
                    },
                    onClick = onToggleChrome
                )
                .testTag("theme_player_chrome_toggle")
        )
    }
}

/**
 * The transport strip, floating over the theatre picture or parked under the sheet's.
 *
 * In the theatre it rides the bottom edge, clear of the navigation bar and the
 * cutout, and leaves with the chrome. In the sheet the chrome never hides, so the
 * strip sits directly under the picture at the offset the stage measured for it.
 */
@Composable
private fun BoxScope.ThemeSongVideoTransportOverlay(
    fullscreen: Boolean,
    chromeVisible: Boolean,
    sheetTransportTop: Dp,
    playback: ThemeSongPlaybackState,
    toggle: () -> Unit,
    seek: (Float) -> Unit,
    onChromeInteraction: () -> Unit
) {
    AnimatedVisibility(
        visible = !fullscreen || chromeVisible,
        enter = fadeIn(ExpressiveMotion.FastEffects),
        exit = fadeOut(ExpressiveMotion.FastEffects),
        modifier = if (fullscreen) {
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(ThemeSongPictureBottomScrim)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                )
        } else {
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = sheetTransportTop)
        }
    ) {
        ThemeSongTransportBar(
            playback = playback,
            onToggle = toggle,
            onSeek = seek,
            onInteraction = onChromeInteraction,
            tonal = !fullscreen,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp)
        )
    }
}

/**
 * The gap between the sheet's picture and the transport under it.
 *
 * The sheet is the one place the transport is not an overlay: its stage is tall and
 * centred, and a strip pinned to the bottom of it would sit nowhere near the
 * picture it controls.
 */
private val THEME_SONG_TRANSPORT_GAP = 6.dp

/**
 * The room the sheet's transport needs under its picture, used only to keep it on
 * the stage when the window is too short to hold both.
 *
 * An estimate rather than a measurement on purpose: the placement is computed
 * before the bar composes, and the clamp exists for the compact window where the
 * alternative is controls below the bottom edge. A few dp of error there costs a
 * slight overlap with the picture's bottom; the real heights live in
 * [ThemeSongTransportBar].
 */
private val THEME_SONG_TRANSPORT_LANE = 132.dp

/** A plain holder, not Compose state: the view is written in the factory. */
private class ThemeSongVideoHolder(var view: VideoView? = null)

/**
 * What the frame knows before it has drawn a picture.
 *
 * Kept out of the stage's own body so the player's info events and the stage read the
 * same two flags without the stage body growing a third state variable for each one.
 */
private class ThemeSongVideoFrame {
    var firstFrame by mutableStateOf(false)
    var buffering by mutableStateOf(false)
}

/** Reads the video frame's elapsed position and length into the transport's state. */
private fun syncThemeSongVideo(view: VideoView, playback: ThemeSongPlaybackState) {
    playback.sync(
        positionMillis = runCatching { view.currentPosition }.getOrDefault(0),
        durationMillis = runCatching { view.duration }.getOrDefault(0),
        playing = runCatching { view.isPlaying }.getOrDefault(false)
    )
}

/**
 * The `VideoView` and the four platform listeners, built once per session.
 *
 * `paused` is read through a lambda rather than captured as a value: the factory runs
 * once and keeps its listeners, so a captured flag would be whatever the frame said on
 * the composition that built it.
 */
private fun createThemeSongVideoView(
    context: Context,
    url: String,
    holder: ThemeSongVideoHolder,
    playback: ThemeSongPlaybackState,
    frame: ThemeSongVideoFrame,
    paused: () -> Boolean,
    onFailure: () -> Unit
): VideoView = VideoView(context).apply {
    setOnPreparedListener { player ->
        if (holder.view !== this) return@setOnPreparedListener
        player.isLooping = false
        playback.onPrepared(player.duration)
        // The reader opened the player, so the first frame may start on its own -
        // but never while the screen is gone.
        if (!paused()) {
            runCatching { start() }.onFailure { onFailure() }
        }
        syncThemeSongVideo(this, playback)
    }
    setOnInfoListener { _, what, _ ->
        when (what) {
            MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> {
                frame.firstFrame = true
                frame.buffering = false
            }
            MediaPlayer.MEDIA_INFO_BUFFERING_START -> frame.buffering = true
            MediaPlayer.MEDIA_INFO_BUFFERING_END -> frame.buffering = false
        }
        true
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

/** Play or pause the view, with the rewind a finished view needs before it starts. */
private fun toggleThemeSongVideo(
    view: VideoView,
    playback: ThemeSongPlaybackState,
    onFailure: () -> Unit
) {
    runCatching {
        if (runCatching { view.isPlaying }.getOrDefault(false)) {
            view.pause()
        } else {
            // A play call on a finished view does nothing on some devices: rewind
            // first, then start, so the button always means "play".
            if (playback.hasEnded) view.seekTo(0)
            view.start()
        }
    }.onFailure { onFailure() }
    syncThemeSongVideo(view, playback)
}

/** Seek the view, clamped to the track the transport already knows. */
private fun seekThemeSongVideo(
    view: VideoView,
    playback: ThemeSongPlaybackState,
    seconds: Float
) {
    val target = themeSongSeekTarget(seconds, playback.durationSeconds)
    runCatching { view.seekTo((target * 1000f).toInt()) }
    syncThemeSongVideo(view, playback)
}

/**
 * The artwork scrim the frame wears until it has something to show.
 *
 * A plain alpha, not `AnimatedVisibility`: the call site sits in the stage's Column
 * scope, whose `@LayoutScopeMarker` hides the top-level overload. The scrim is one
 * layer over the video, so a draw-phase alpha is also the cheaper animation, and
 * `matchParentSize` keeps it exactly on the frame the transport sits under.
 */
@Composable
private fun BoxScope.ThemeSongFrameWait(
    artworkUrl: String?,
    frame: ThemeSongVideoFrame,
    paused: Boolean
) {
    val overlayAlpha = animateFloatAsState(
        targetValue = if ((frame.buffering || !frame.firstFrame) && !paused) 1f else 0f,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "theme_player_loading_alpha"
    )
    // The unmount decision reads a boolean, not the alpha: delegated, the raw
    // value recomposed this stage on every frame of its own fade. Derived, it
    // flips once at the end of the fade — and the layer below still fades on
    // the draw-phase read.
    val fadedOut by remember(overlayAlpha) {
        derivedStateOf { overlayAlpha.value <= 0.01f }
    }
    if (fadedOut) return
    Box(
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer { alpha = overlayAlpha.value }
    ) {
        artworkUrl?.let { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
        )
        ExpressiveLoadingIndicator(
            modifier = Modifier
                .align(Alignment.Center)
                .size(34.dp),
            color = Color.White.copy(alpha = 0.92f)
        )
    }
}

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
    val context = LocalContext.current
    val playback = remember(url) { ThemeSongPlaybackState() }
    val player = remember(url) { mutableStateOf<MediaPlayer?>(null) }
    val lease = remember(url) { ThemeSongAudioLease() }
    var preparing by remember(url) { mutableStateOf(true) }
    val pausedNow by rememberUpdatedState(paused)
    val failureNow by rememberUpdatedState(onFailure)

    fun syncFrom(mediaPlayer: MediaPlayer) {
        playback.sync(
            positionMillis = runCatching { mediaPlayer.currentPosition }.getOrDefault(0),
            durationMillis = runCatching { mediaPlayer.duration }.getOrDefault(0),
            playing = runCatching { mediaPlayer.isPlaying }.getOrDefault(false)
        )
    }

    DisposableEffect(url) {
        onDispose {
            // Take whatever the download coroutine installed, then stop-then-release.
            // The lease flag is what tells a prepare that outlives this disposal to
            // release itself instead of delivering to a player nobody owns any more.
            val mediaPlayer = lease.take()
            player.value = null
            releaseThemeSongAudio(mediaPlayer)
        }
    }

    // The source is fetched through OkHttp with a browser User-Agent first: the
    // CDN answers 403 to the framework player's own HTTP stack, which is the
    // silent failure this replaced. `fileFor` is suspending and cancels its call
    // when the dialog closes or the URL changes, so closing mid-download does not
    // leave an OkHttp thread writing into the cache after dispose.
    LaunchedEffect(url) {
        val file = try {
            ThemeSongAudioCache.fileFor(context, url)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            preparing = false
            if (!lease.isDisposed) failureNow()
            return@LaunchedEffect
        }
        currentCoroutineContext().ensureActive()
        val mediaPlayer = openThemeSongAudio(
            file = file,
            isDisposed = { lease.isDisposed },
            onPrepared = { prepared ->
                playback.onPrepared(prepared.duration)
                if (!pausedNow) {
                    runCatching { prepared.start() }
                        .onSuccess { syncFrom(prepared) }
                        .onFailure { failureNow() }
                }
            },
            onCompleted = { finished ->
                playback.onCompleted()
                syncFrom(finished)
            },
            onFailed = { failureNow() }
        )
        preparing = false
        if (mediaPlayer == null) return@LaunchedEffect
        if (!lease.install(mediaPlayer)) {
            releaseThemeSongAudio(mediaPlayer)
            return@LaunchedEffect
        }
        player.value = mediaPlayer
        runCatching { mediaPlayer.prepareAsync() }.onFailure {
            player.value = null
            releaseThemeSongAudio(lease.take())
            failureNow()
        }
    }

    // Stops at the end of the track for the video stage's reason: `hasEnded` in
    // the key, an early return while it holds, and a replay restarts the poll.
    LaunchedEffect(url, playback.hasEnded) {
        if (playback.hasEnded) return@LaunchedEffect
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
            }.onFailure { failureNow() }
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

    val palette = rememberThemeSongPalette()
    val onDark = fullscreen
    val loading = !playback.isReady
    val loadingLabel = themeSongAudioLoadingLabel(loading, preparing)
    val transportTonal = !fullscreen
    val transport: @Composable (Modifier) -> Unit = { transportModifier ->
        ThemeSongAudioTransportSurface(
            tonal = transportTonal,
            palette = palette,
            modifier = transportModifier
        ) {
            ThemeSongTransportBar(
                playback = playback,
                onToggle = toggle,
                onSeek = seek,
                tonal = transportTonal,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .themeSongStageBackground(palette, onDark)
    ) {
        ThemeSongAudioBackdrop(artworkUrl = artworkUrl, onDark = onDark)
        val sideBySide = maxWidth > maxHeight && maxWidth >= 560.dp
        val artSize = themeSongAudioArtSize(sideBySide, maxWidth, maxHeight)
        ThemeSongAudioLayout(
            sideBySide = sideBySide,
            artworkUrl = artworkUrl,
            title = title,
            artist = artist,
            kind = kind,
            loading = loading,
            loadingLabel = loadingLabel,
            onDark = onDark,
            fullscreen = fullscreen,
            artSize = artSize,
            transport = transport
        )
    }
}

/** The stage surface: black under the theatre picture, anime glass on the sheet. */
private fun Modifier.themeSongStageBackground(
    palette: ThemeSongPalette,
    onDark: Boolean
): Modifier = if (onDark) background(Color.Black) else background(palette.stageGlass)

private fun themeSongAudioLoadingLabel(loading: Boolean, preparing: Boolean): String? = when {
    !loading -> null
    preparing -> "Fetching the audio track…"
    else -> "Preparing the audio track…"
}

private fun themeSongAudioArtSize(sideBySide: Boolean, maxWidth: Dp, maxHeight: Dp): Dp {
    val size = if (sideBySide) {
        minOf(maxWidth * 0.32f, maxHeight * 0.64f, 212.dp)
    } else {
        minOf(maxWidth * 0.56f, 208.dp, maxHeight * 0.42f)
    }
    return size.coerceAtLeast(96.dp)
}

/** The picture behind the audio stage: dark in the theatre, tinted wash on the sheet. */
@Composable
private fun ThemeSongAudioBackdrop(artworkUrl: String?, onDark: Boolean) {
    if (!onDark) {
        ThemeSongPlayerBackdrop(artworkUrl = artworkUrl)
        return
    }
    artworkUrl?.let { art ->
        AsyncImage(
            model = art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.38f }
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.52f),
                        Color.Black.copy(alpha = 0.90f)
                    )
                )
            )
    )
}

/**
 * Dantotsu's player for one cached file, or null when construction itself refused.
 *
 * Split out of the stage because construction is where the port's trap lives:
 * `createThemeSongMediaPlayer` starts a prepare that can finish after the screen is
 * gone, and Dantotsu's `isAdded` check has no equivalent here unless the callbacks
 * look at [isDisposed]. A prepare that outlives the stage releases the player itself,
 * because nothing else will ever call release on it.
 */
private fun openThemeSongAudio(
    file: File,
    isDisposed: () -> Boolean,
    onPrepared: (MediaPlayer) -> Unit,
    onCompleted: (MediaPlayer) -> Unit,
    onFailed: () -> Unit
): MediaPlayer? = try {
    createThemeSongMediaPlayer(
        file = file,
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
