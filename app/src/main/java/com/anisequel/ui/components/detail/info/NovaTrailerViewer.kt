package com.anisequel.ui.components.detail.info

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.anisequel.domain.trailer.TrailerResolver
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.info.trailer.NOVA_TRAILER_CODE_NO_PLAYER
import com.anisequel.ui.components.detail.info.trailer.TrailerPhase
import com.anisequel.ui.components.detail.info.trailer.TrailerPlayerController
import com.anisequel.ui.components.detail.info.trailer.TrailerPlayerState
import com.anisequel.ui.components.detail.info.trailer.formatNovaTrailerTime
import com.anisequel.ui.components.detail.info.trailer.isNovaTrailerRetryable
import com.anisequel.ui.components.detail.info.trailer.novaTrailerFailureReason
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.WavyTrackSlider
import com.anisequel.ui.components.findActivity
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.immersiveDisplayInsets

/**
 * The trailer, playing over the page, in a window the reader can actually drive.
 *
 * ## The shape of it
 *
 * A `Dialog` and not a sheet: this is a video, and a sheet that can be dragged down to a
 * third of the screen is a way to watch a trailer in a letterbox the size of a thumbnail.
 * The window is the whole display, the page behind it is dimmed, and the frame is 16:9 in
 * the middle of the safe area with everything else *under* it rather than over it.
 *
 * The controls are below the frame on purpose, and they are the app's, not a second copy
 * of YouTube's. Drawing play/pause and a seek bar on top of the embed is what the previous
 * design did, and it put the same two controls a thumb's width apart - two pause buttons
 * that could disagree. The embed keeps its own chrome off (`controls=0` in the wrapper);
 * the app's bar adds what the embed cannot know: how much of *this* trailer is left,
 * ten-second jumps for a thumb on a phone, and one place that says why a video will not
 * play.
 *
 * ## Motion
 *
 * Open and close are one spring, run in opposite directions; the close finishes before the
 * caller is told, so the dialog never disappears on the frame the tap landed. Only the
 * chrome fades - the header, the bar, and the external link. The `WebView` is never
 * alpha-composited: see `createNovaTrailerPlayer` for the audio-with-a-black-picture
 * failure that comes from it.
 *
 * ## The window is opaque
 *
 * The platform dialog background is set to solid black, and the stage paints its own
 * black beneath the `WebView`. A translucent window is one of the ways a browser's video
 * plane stops being attached: the surface is composited through the window, and a frame
 * that the platform cannot give a video plane is a black rectangle that still sounds.
 * The dialog no longer fades its whole window in; the chrome over the black does the
 * arriving, which is also the only part that can be animated without touching the video.
 */
@Composable
internal fun NovaTrailerViewer(
    videoId: String,
    title: String,
    fallbackUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    // Saved, not remembered: a configuration change may rebuild this Activity, and the
    // orientation we must hand back is the one the reader opened with - not the
    // landscape we asked for. Reading it afresh after the rotation would pin the app
    // sideways when the dialog closes.
    val initialOrientation = rememberSaveable(videoId) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val controller = remember(videoId) { TrailerPlayerController() }
    val entrance = remember(videoId) { Animatable(0f) }
    var isClosing by rememberSaveable(videoId) { mutableStateOf(false) }
    var fullscreen by rememberSaveable(videoId) { mutableStateOf(false) }
    val playable = remember(videoId) { TrailerResolver.isVideoId(videoId) }
    val externalUrl = remember(videoId, fallbackUrl) {
        fallbackUrl.takeIf { it.isNotBlank() } ?: TrailerResolver.watchUrl(videoId)
    }

    NovaTrailerViewerEffects(
        videoId = videoId,
        activity = activity,
        initialOrientation = initialOrientation,
        entrance = entrance,
        fullscreen = fullscreen,
        playable = playable,
        isClosing = isClosing,
        controller = controller,
        onDismiss = onDismiss,
        onExitFullscreen = { fullscreen = false }
    )

    val close: () -> Unit = {
        if (!isClosing) {
            isClosing = true
            controller.pauseForBackground()
        }
    }

    val playback = controller.state
    val failed = playback.phase as? TrailerPhase.Failed
    val canFullscreen = playable && failed == null
    val toggleFullscreen: (() -> Unit)? = if (canFullscreen) {
        { fullscreen = !fullscreen }
    } else {
        null
    }

    NovaTrailerDialog(
        title = title,
        videoId = if (playable) videoId else null,
        fallbackUrl = externalUrl,
        playback = playback,
        controller = controller,
        entranceProgress = { entrance.value },
        closing = isClosing,
        fullscreen = fullscreen,
        canFullscreen = canFullscreen,
        onToggleFullscreen = toggleFullscreen,
        onClose = close,
        onOpenYouTube = {
            openTrailerExternally(context, externalUrl)
            close()
        }
    )
}

@Composable
private fun NovaTrailerViewerEffects(
    videoId: String,
    activity: Activity?,
    initialOrientation: Int,
    entrance: Animatable<Float, AnimationVector1D>,
    fullscreen: Boolean,
    playable: Boolean,
    isClosing: Boolean,
    controller: TrailerPlayerController,
    onDismiss: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    LaunchedEffect(videoId) {
        entrance.snapTo(0f)
        entrance.animateTo(1f, ExpressiveMotion.SettleSpatial)
    }

    // A dialog is not a destination, so the platform never stops it: the trailer kept
    // playing behind the home screen. The first reading of `rememberIsResumed` is not a
    // transition - it reports false until the activity's own ON_RESUME arrives - and
    // acting on it would pause the player on the frame it was opened.
    val resumed = rememberIsResumed()
    var lastResumed by remember(videoId) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(resumed) {
        val previous = lastResumed
        lastResumed = resumed
        if (previous == null) return@LaunchedEffect
        if (resumed) controller.resumeFromBackground() else controller.pauseForBackground()
    }

    // The one close path: the button, the back gesture and the platform's dismiss all
    // land here, so the animation runs once and `onDismiss` is called once.
    LaunchedEffect(videoId, isClosing) {
        if (!isClosing) return@LaunchedEffect
        entrance.animateTo(0f, ExpressiveMotion.SettleSpatial)
        onDismiss()
    }

    LaunchedEffect(activity, fullscreen, isClosing, playable) {
        // The orientation is restored on dispose, after the dialog is gone. Asking for
        // it here while the close is running would rebuild the Activity under the
        // exit spring and cut the animation in half.
        if (isClosing) return@LaunchedEffect
        activity?.requestedOrientation = if (fullscreen && playable) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            initialOrientation
        }
    }

    BackHandler(enabled = fullscreen && playable && !isClosing) {
        onExitFullscreen()
    }

    // Releasing here covers the whole surface: the composition leaving is the one
    // moment no more commands may be sent to the page. `AndroidView`'s own release
    // destroys the view it built; this releases the controller that owns the timers.
    DisposableEffect(activity, initialOrientation) {
        onDispose {
            controller.release()
            activity?.requestedOrientation = initialOrientation
        }
    }
}

@Composable
private fun NovaTrailerDialog(
    title: String,
    videoId: String?,
    fallbackUrl: String,
    playback: TrailerPlayerState,
    controller: TrailerPlayerController,
    entranceProgress: () -> Float,
    closing: Boolean,
    fullscreen: Boolean,
    canFullscreen: Boolean,
    onToggleFullscreen: (() -> Unit)?,
    onClose: () -> Unit,
    onOpenYouTube: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = true,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        LaunchedEffect(dialogView) {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
                ?: return@LaunchedEffect
            // Zero the platform dim so this window has a single, opaque backdrop
            // rather than a dim over a translucent one.
            window.setDimAmount(0f)
            // The video plane is composited by Chromium outside Compose. A window
            // that lets the page behind it through gives the platform a translucent
            // surface to composite into, and the plane is the part that goes missing.
            // Opaque black is not decoration here; it is the viewport the player is
            // given.
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
            window.setFormat(PixelFormat.OPAQUE)
            WindowCompat.setDecorFitsSystemWindows(window, false)
        }
        DialogImmersiveEffect()
        NovaTrailerViewerContent(
            title = title,
            videoId = videoId,
            fallbackUrl = fallbackUrl,
            playback = playback,
            controller = controller,
            entranceProgress = entranceProgress,
            closing = closing,
            fullscreen = fullscreen,
            canFullscreen = canFullscreen,
            onToggleFullscreen = onToggleFullscreen,
            onClose = onClose,
            onOpenYouTube = onOpenYouTube
        )
    }
}

@Composable
private fun NovaTrailerViewerContent(
    title: String,
    videoId: String?,
    fallbackUrl: String,
    playback: TrailerPlayerState,
    controller: TrailerPlayerController,
    entranceProgress: () -> Float,
    closing: Boolean,
    fullscreen: Boolean,
    canFullscreen: Boolean,
    onToggleFullscreen: (() -> Unit)?,
    onClose: () -> Unit,
    onOpenYouTube: () -> Unit
) {
    val immersive = LocalImmersiveMode.current
    // The chrome fades with the window around it, in both directions. It used to be
    // drawn at full strength from the first frame over a scrim that was still
    // transparent - the header and the controls popped in before the black behind them
    // existed - and on the way out it stayed solid until the window was removed, which
    // is what made the close read as a cut.
    val chromeFade = Modifier.graphicsLayer { alpha = entranceProgress() }
    val failed = playback.phase as? TrailerPhase.Failed
    val stageVideoId = videoId
    var scrubSeconds by remember(videoId) { mutableStateOf<Float?>(null) }
    val controlsEnabled = playback.controlsEnabled && !closing
    val seekEnabled = playback.seekEnabled && !closing

    // One stage for both layouts.
    //
    // It used to be a call in each branch, and two call sites are two compositions:
    // toggling fullscreen left one and entered the other, so `AndroidView` ran its
    // factory again, the old `WebView` was released and the trailer restarted from
    // the beginning in a brand-new player. `movableContentOf` keeps the same
    // composition - and with it the same attached view and its loaded page - while
    // it moves to the other parent, which is the only way to change the frame
    // without changing the player. `dismissing` is an argument rather than a
    // capture: the lambda is remembered, so a captured flag would be the value from
    // the frame it was built.
    val stage = remember(controller, videoId) {
        movableContentOf { modifier: Modifier, dismissing: Boolean ->
            // Null only for a malformed id, which no caller opens the viewer for:
            // the card sends that tap to YouTube instead.
            if (videoId != null) {
                NovaTrailerStage(
                    videoId = videoId,
                    controller = controller,
                    closing = dismissing,
                    modifier = modifier
                )
            }
        }
    }

    if (fullscreen && stageVideoId != null && failed == null) {
        // The frame is the window. Chrome sits over it on two gradients: white
        // transport glyphs over a bright scene are otherwise unreadable, and a
        // solid bar at the top and bottom would be a letterbox of its own.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(Modifier.immersiveDisplayInsets(immersive))
                .testTag("nova_trailer_viewer")
        ) {
            stage(Modifier.fillMaxSize(), closing)
            NovaTrailerHeader(
                title = title,
                fullscreen = true,
                canFullscreen = canFullscreen,
                closing = closing,
                onToggleFullscreen = onToggleFullscreen,
                onClose = onClose,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .then(chromeFade)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .then(chromeFade),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NovaTrailerTimeline(
                    playback = playback,
                    scrubSeconds = scrubSeconds,
                    enabled = seekEnabled,
                    onScrub = { scrubSeconds = it },
                    onScrubFinished = {
                        scrubSeconds?.let(controller::seekTo)
                        scrubSeconds = null
                    }
                )
                NovaTrailerTransport(
                    playback = playback,
                    enabled = controlsEnabled,
                    onToggle = controller::togglePlayback,
                    onToggleMute = controller::toggleMute,
                    onRewind = { controller.seekBy(-NOVA_TRAILER_SKIP_SECONDS) },
                    onForward = { controller.seekBy(NOVA_TRAILER_SKIP_SECONDS) }
                )
                NovaTrailerExternalLink(onClick = onOpenYouTube)
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(Modifier.immersiveDisplayInsets(immersive))
            .padding(horizontal = 12.dp)
            .testTag("nova_trailer_viewer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NovaTrailerHeader(
                title = title,
                fullscreen = fullscreen,
                canFullscreen = canFullscreen,
                closing = closing,
                onToggleFullscreen = onToggleFullscreen,
                onClose = onClose,
                modifier = chromeFade
            )
            if (stageVideoId != null && failed == null) {
                stage(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true),
                    closing
                )
                Column(
                    modifier = chromeFade,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NovaTrailerTimeline(
                        playback = playback,
                        scrubSeconds = scrubSeconds,
                        enabled = seekEnabled,
                        onScrub = { scrubSeconds = it },
                        onScrubFinished = {
                            scrubSeconds?.let(controller::seekTo)
                            scrubSeconds = null
                        }
                    )
                    NovaTrailerTransport(
                        playback = playback,
                        enabled = controlsEnabled,
                        onToggle = controller::togglePlayback,
                        onToggleMute = controller::toggleMute,
                        onRewind = { controller.seekBy(-NOVA_TRAILER_SKIP_SECONDS) },
                        onForward = { controller.seekBy(NOVA_TRAILER_SKIP_SECONDS) }
                    )
                    NovaTrailerExternalLink(onClick = onOpenYouTube)
                }
            } else {
                NovaTrailerNotice(
                    code = failed?.code ?: NOVA_TRAILER_CODE_NO_PLAYER,
                    // A missing or malformed id is not something the page can
                    // answer differently on a second attempt; a failed trailer
                    // may still be retryable, and the notice decides.
                    onRetry = if (videoId != null && failed != null) controller::retry else null,
                    onOpenYouTube = onOpenYouTube,
                    modifier = chromeFade
                )
            }
        }
    }
}

@Composable
private fun NovaTrailerHeader(
    title: String,
    fullscreen: Boolean,
    canFullscreen: Boolean,
    closing: Boolean,
    onToggleFullscreen: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        if (canFullscreen && onToggleFullscreen != null) {
            // The same capsule as the dock's controls, at the same 44dp: the header
            // and the bar are one piece of chrome over the video, not two toolbars
            // that happen to share a screen.
            NovaTrailerRoundButton(
                description = if (fullscreen) "Exit fullscreen" else "Watch fullscreen",
                testTag = "nova_trailer_fullscreen",
                enabled = !closing,
                size = NOVA_TRAILER_CHROME_TARGET,
                container = Color.White.copy(alpha = 0.10f),
                icon = if (fullscreen) {
                    AppVectorIcons.FullscreenCollapse
                } else {
                    AppVectorIcons.FullscreenExpand
                },
                onClick = onToggleFullscreen
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        NovaTrailerRoundButton(
            description = "Close the trailer",
            testTag = "nova_trailer_close",
            enabled = !closing,
            size = NOVA_TRAILER_CHROME_TARGET,
            container = Color.White.copy(alpha = 0.10f),
            icon = AppVectorIcons.Close,
            onClick = onClose
        )
    }
}

/**
 * The 16:9 hole, the ring that fills it, and the page that replaces both.
 *
 * The frame is sized before its contents: [TrailerPlayerController.createView] loads the
 * wrapper on the first layout that has a size, because the embed takes the picture's
 * dimensions from the frame it was given. [aspectRatio] with `matchHeightConstraintsFirst`
 * is what lets a phone held in landscape give the video the height it has.
 *
 * The loading ring is a *sibling above* the `AndroidView`, never a reason to make the
 * view invisible: the page is loading behind a scrim, not absent beneath one. This is the
 * structural half of the black-video fix. The other half is that nothing around this
 * `AndroidView` carries an alpha, a clip or a `graphicsLayer`: each of those gives
 * Chromium an offscreen layer to composite into, and the video plane is what goes missing.
 */
@Composable
private fun NovaTrailerStage(
    videoId: String,
    controller: TrailerPlayerController,
    closing: Boolean,
    modifier: Modifier = Modifier
) {
    // The factory below runs once and keeps the lambda it was handed, so a captured
    // `closing` would be the value from the frame the player was built - false, for the
    // rest of the dialog's life - and every reveal would be treated as "not dismissing".
    // The state object is what the close writes; the lambda reads it when it is called.
    val dismissing by rememberUpdatedState(closing)
    val playback = controller.state
    Box(
        modifier = modifier
            .background(Color.Black)
    ) {
        // Keyed on the attempt: a retry must build a new `WebView`, not reload the
        // one that just failed. The old view is released first, so its page is
        // destroyed before the new one is created.
        val attempt = playback.attempt
        key(attempt) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("nova_trailer_player"),
                factory = { context ->
                    controller.createView(
                        context = context,
                        videoId = videoId,
                        isDismissing = { dismissing }
                    )
                },
                onRelease = { view -> controller.releaseView(view) }
            )
        }
        if (playback.phase == TrailerPhase.Loading) {
            NovaTrailerLoading()
        }
    }
}

/**
 * A spinner over a scrim, not a hidden player.
 *
 * The scrim is deliberately translucent. The page may already be showing YouTube's
 * poster, and covering it completely would make the first seconds of a working trailer
 * look like the black frame the app is trying to remove. The player stays visible and
 * keeps building its surface underneath.
 */
@Composable
private fun NovaTrailerLoading() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NovaWavyRing(
                progress = null,
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp)
            )
            // A capsule under the ring, not loose text: the loading state is the same
            // chrome as the transport, one surface with one shape.
            Surface(
                shape = ExpressiveShapes.pill,
                color = Color.White.copy(alpha = 0.10f)
            ) {
                Text(
                    text = "Loading trailer",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

/**
 * Elapsed, a draggable track, and the total.
 *
 * The slider follows a draft only while it is being dragged: [scrubSeconds] is what the
 * finger says, and the committed seek happens on release, so a slow network cannot fight
 * the thumb. It is a Slider bound with `rememberBoundSliderState` rather than the retired
 * value-first form: Material 3 replaced that one because a state object which only reads
 * its initial value stops following an external write, and this slider is written by the
 * player four times a second.
 */
@Composable
private fun NovaTrailerTimeline(
    playback: TrailerPlayerState,
    scrubSeconds: Float?,
    enabled: Boolean,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit
) {
    val end = playback.durationSeconds
    val limit = if (end > 0f) end else 1f
    val shown = (scrubSeconds ?: playback.positionSeconds).coerceIn(0f, limit)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = formatNovaTrailerTime(shown),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.82f),
            // A fixed lane on both clocks: "0:09" growing into "0:10" while the
            // thumb is down would move the track under the finger.
            modifier = Modifier.width(NOVA_TRAILER_TIME_LANE)
        )
        // The app's own expressive track rather than a stock slider: the wave is
        // the transport's answer to a finger, and it is the one control under the
        // video that has to feel like the rest of the app. Its colours are pinned
        // to white here because the surface is the video, not the theme: a themed
        // primary track over a bright scene disappears into the picture.
        WavyTrackSlider(
            state = rememberBoundSliderState(value = shown, trackRange = 0f..limit),
            onValueChange = onScrub,
            onValueChangeFinished = onScrubFinished,
            enabled = enabled,
            activeColor = Color.White.copy(alpha = if (enabled) 1f else 0.38f),
            inactiveColor = Color.White.copy(alpha = if (enabled) 0.24f else 0.12f),
            trackHeight = 40.dp,
            modifier = Modifier
                .weight(1f)
                .testTag("nova_trailer_timeline")
        )
        Text(
            text = if (end > 0f) formatNovaTrailerTime(end) else "--:--",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.82f),
            textAlign = TextAlign.End,
            modifier = Modifier.width(NOVA_TRAILER_TIME_LANE)
        )
    }
}

/**
 * What the reader sees when YouTube refuses the video: the reason, and the ways out.
 *
 * A frame that cannot play is not left on screen with its controls live over it - that
 * was the old behaviour, and it made a refusal look like a player with a broken picture.
 * The retry is only offered when it could plausibly answer differently
 * ([isNovaTrailerRetryable]); "the owner has turned off playback outside YouTube" is the
 * one refusal that can never be retried, and the button beside it is the way that always
 * works.
 */
@Composable
private fun NovaTrailerNotice(
    code: Int,
    onRetry: (() -> Unit)?,
    onOpenYouTube: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            // Proportional on a phone, a card on a tablet: a notice stretched across
            // a landscape window is a paragraph a reader has to track with their head.
            .widthIn(max = 420.dp)
            .clip(ExpressiveShapes.large)
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), ExpressiveShapes.large)
            .padding(horizontal = 20.dp, vertical = 22.dp)
            .testTag("nova_trailer_unavailable"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // The mark of the thing that refused, in the shape the rest of the chrome
        // uses, so the panel is recognisably about YouTube and not about the app.
        Surface(shape = ExpressiveShapes.pill, color = Color.White.copy(alpha = 0.12f)) {
            Icon(
                imageVector = AppVectorIcons.YouTube,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier
                    .padding(13.dp)
                    .size(24.dp)
            )
        }
        Text(
            text = "Trailer unavailable",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Text(
            text = novaTrailerFailureReason(code),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.74f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onRetry != null && isNovaTrailerRetryable(code)) {
                NovaTrailerActionPill(
                    label = "Try again",
                    testTag = "nova_trailer_retry",
                    icon = AppVectorIcons.Refresh,
                    emphasized = false,
                    onClick = onRetry
                )
            }
            // Filled, and always the one that works: a retry can only help when the
            // failure was this attempt's, while the watch page answers a region lock,
            // an age gate and a missing WebView provider alike.
            NovaTrailerActionPill(
                label = "Watch on YouTube",
                testTag = "nova_trailer_external",
                icon = AppVectorIcons.YouTube,
                emphasized = true,
                onClick = onOpenYouTube
            )
        }
    }
}

/** The escape hatch for a working trailer the reader would rather watch elsewhere. */
@Composable
private fun NovaTrailerExternalLink(onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NovaTrailerActionPill(
            label = "Open on YouTube",
            testTag = "nova_trailer_external",
            icon = AppVectorIcons.YouTube,
            emphasized = false,
            onClick = onClick
        )
    }
}

/** Ten seconds: long enough to skip a recap, short enough to land inside a scene. */
private const val NOVA_TRAILER_SKIP_SECONDS = 10f

/** One lane for each clock, so the track does not move while a digit changes. */
private val NOVA_TRAILER_TIME_LANE: Dp = 44.dp

/** 44dp: the platform's minimum touch target, shared by the header's two controls. */
private val NOVA_TRAILER_CHROME_TARGET: Dp = 44.dp
