package com.anisequel.ui.components.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.gifMediaCachePolicy
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.theme.LocalImmersiveMode

/**
 * One portrait, full screen: the tap on a person's artwork from their own page.
 *
 * ## Why this is not [FullScreenCoverViewer]
 *
 * That viewer is a *title's* gallery - AniList poster and banner, four btttr
 * renders, LiveChart art, a source pager and a save button - and every one of
 * those answers a question a portrait has no answer to: there is exactly one
 * image here, and nothing to page between. What they share is the machinery
 * underneath: [CoverZoomState]'s pinch, pan and double-tap, [CoverViewerBackdrop]'s
 * blurred full-bleed wash behind the sharp copy, and the immersive dialog
 * chrome. This is those three with a person's picture in them, rather than a
 * second viewer grown beside the first one.
 *
 * ## Fit, and the switch to Fill
 *
 * Fit is the opening style, because a portrait cropped to fill a tall phone
 * loses its head and shoulders - the two things the picture was opened to
 * see. Fill is there for the reader who wants the artwork as a wall instead
 * of as a portrait, and switching styles resets the zoom: the pan limits
 * were measured against the frame the old style drew, so a zoom carried
 * across would open the new style already cropped past its own edges - the
 * same reason the cover viewer resets on a page change.
 *
 * A tap on the picture toggles the chrome rather than closing the viewer -
 * the cover viewer's trade, for the same reason: a reader inspecting art who
 * taps it to check a detail would lose the picture they tapped to see.
 * Closing is the button, the system back gesture, or tapping outside.
 */
@Composable
internal fun PersonPortraitViewer(
    url: String,
    /** Whose portrait this is, for the caption and the image's description. */
    name: String?,
    onDismiss: () -> Unit
) {
    // Same holder the cover viewer uses, so the pinch limits, the double-tap
    // spring and the reset are the gestures this app already has - measured
    // from this image's own frame rather than a constant.
    val zoom = remember(url) { CoverZoomState() }
    // Fit opens; Fill is the reader's choice, and the switch costs a reset
    // (see the KDoc) rather than carrying a zoom measured for the other frame.
    var fill by remember(url) { mutableStateOf(false) }
    var chromeShown by remember(url) { mutableStateOf(true) }
    val zoomScope = rememberCoroutineScope()
    val immersive = LocalImmersiveMode.current
    val context = LocalContext.current
    // Full-screen is still a provider media render: opening a bio GIF here must
    // not put it into the durable Coil disk cache, so it follows the same
    // no-disk-cache policy as the inline picture and comment embeds.
    val portraitModel = remember(context, url) {
        ImageRequest.Builder(context)
            .data(url)
            .gifMediaCachePolicy(url)
            .build()
    }

    LaunchedEffect(fill) { zoom.reset() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            // As in the cover viewer: without this the decor view keeps fitting
            // the content to the system bars and the "full screen" portrait
            // stops at the bar edges.
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        val dialogView = LocalView.current
        LaunchedEffect(Unit) {
            // The platform's hard scrim behind a dialog, zeroed for the same
            // reason the cover viewer zeroes it: the picture itself is the
            // background here, and a 60% black wash over it is a bug, not a dim.
            (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        DialogImmersiveEffect(immersive)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("person_portrait_viewer")
        ) {
            // The picture itself, blurred and full-bleed behind the sharp copy,
            // so the bands a fitted portrait leaves in a tall window are its own
            // colours rather than empty black. Presence is constant - there is
            // no entrance to stage - but the lambda keeps the read in the draw
            // phase the backdrop expects.
            CoverViewerBackdrop(
                url = url,
                coverBg = Color.Black,
                presence = { 1f },
                modifier = Modifier.matchParentSize()
            )

            AsyncImage(
                model = portraitModel,
                contentDescription = name,
                contentScale = if (fill) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { zoom.frameSize = it }
                    // One detector for tap and double-tap, as in `CoverArtwork`:
                    // it holds a single tap for the double-tap window, so a
                    // double-tap that opens the zoom never also toggles chrome.
                    .pointerInput(zoom) {
                        detectTapGestures(
                            onTap = {
                                if (zoom.isZoomed) zoom.animateReset(zoomScope) else chromeShown = !chromeShown
                            },
                            onDoubleTap = { zoom.animateDoubleTap(zoomScope) }
                        )
                    }
                    // Pinch and pan. There is no pager under this image to lose
                    // a drag to, so the plain transform detector is enough;
                    // `applyGesture` zeroes the pan at 1x itself.
                    .pointerInput(zoom) {
                        detectTransformGestures { _, pan, zoomChange, _ ->
                            zoom.applyGesture(pan, zoomChange)
                        }
                    }
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offsetX
                        translationY = zoom.offsetY
                    }
            )

            // The motion tokens, not the defaults: a bare `fadeIn()`/`fadeOut()`
            // ignores the reader's Motion style, so `INSTANT` still animated this
            // chrome — the same miss `CoverViewerDetails`' disclosure was fixed
            // for and `AnimationWiringTest` pins there.
            AnimatedVisibility(
                visible = chromeShown,
                enter = fadeIn(ExpressiveMotion.FastEffects),
                exit = fadeOut(ExpressiveMotion.FastEffects)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("portrait_viewer_close")
                        ) {
                            Icon(
                                imageVector = AppVectorIcons.Close,
                                contentDescription = "Close portrait",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        if (!name.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        // The viewing style. Two styles, because those are the
                        // two honest ones: the whole portrait, or the portrait
                        // as a full-bleed wall. Anything between them is a crop
                        // the reader cannot describe or return to.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveStateChip(
                                label = "Fit",
                                selected = !fill,
                                onClick = { fill = false },
                                minTouchTargetHeight = 40.dp,
                                modifier = Modifier.testTag("portrait_viewer_fit")
                            )
                            ExpressiveStateChip(
                                label = "Fill",
                                selected = fill,
                                onClick = { fill = true },
                                minTouchTargetHeight = 40.dp,
                                modifier = Modifier.testTag("portrait_viewer_fill")
                            )
                        }
                        Text(
                            text = "Pinch to zoom · Double-tap to reset",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}
