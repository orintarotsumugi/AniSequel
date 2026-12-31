package com.anisequel.ui.components.detail

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.anisequel.ui.components.cards.unseamedCover
import com.anisequel.ui.components.expressive.ExpressiveMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The artwork's journey between the poster and the pager frame.
 *
 * ## Why this sits at the root of the dialog
 *
 * The pager clips its pages, so a picture scaled beyond its own page would be
 * cut off by the pager's bounds - the travelling copy has to be a sibling of the
 * pager, laid out against the window. It is drawn at the *target* rectangle and
 * measured at the travelling one, so the copy is the reader's finger's rectangle on
 * the first frame and the pager's frame on the last, which is why the hand-off to
 * the pager is invisible.
 *
 * Split from `FullScreenCoverViewer` because it is one geometry problem with one
 * input: two rectangles and a fraction, plus the entrance choreography that drives
 * it. The viewer decides *when* to run it; this file owns the reveal itself.
 *
 * ## Why the box is measured, not scaled
 *
 * It used to be laid out at the target size and scaled there by one factor per
 * axis. Two factors land exactly on the poster's rectangle but stretch the picture
 * for the whole flight whenever the frame and the poster are different shapes - a
 * wide banner, a square btttr render - and one shared factor does not stretch it but
 * lands on a letterboxed guess instead of the poster the reader pressed. Both were
 * visible on the way out, where the last frames sit over the poster itself.
 * [coverTravelBounds] measures the copy at the rectangle instead, so
 * `ContentScale.Crop` re-cuts the artwork for whatever shape it is being drawn
 * into: exact at both ends, never stretched, and the crop morphs with the box.
 *
 * ## Square, like the frame it lands on
 *
 * It used to clip to `shapes.large` while the pager's copy was a rounded card, so
 * the corners matched. The pager's artwork is now square and full bleed (see
 * [CoverArtwork]), and a rounded flying copy would visibly round its corners off at
 * the exact frame the hand-off happens - the one frame where the illusion has to be
 * perfect. The copy now starts at the pressed poster's own shape and morphs to
 * square as it lands, so the take-off matches whatever the poster is (rounded, a
 * circle, mixed corners or a decorative outline) and the landing matches the
 * square pager frame. A poster-coloured wake follows the same curve and morph
 * behind the copy, the same trail the title-page flight draws.
 *
 * [progress] is a lambda so the value is read inside the layout block. Passing the
 * `Float` would recompose this composable - and ask Coil for a painter again -
 * on every frame of a full-screen spring.
 */
@Composable
internal fun CoverRevealOverlay(
    url: String,
    coverBg: Color,
    origin: Rect,
    target: Rect,
    progress: () -> Float,
    /** The pressed poster's corner radius in px, or null to keep the copy square. */
    originCornerPx: Float? = null,
    /** The pressed poster's full shape; morphs to the square pager frame. */
    originShape: Shape? = null,
    /**
     * The same curve the title-page flight uses, so a poster grows out of the
     * grid on the same kind of path as it flies in from a card. Defaults to the
     * straight line for callers with nothing to vary.
     */
    curve: CoverFlightCurve = CoverFlightCurve.Straight,
    /** Shadow/trail/edge/fold choices; previews pass their draft explicitly. */
    visuals: CoverFlightVisuals = CoverFlightVisuals.current
) {
    if (target.width <= 0f || target.height <= 0f) return
    Box(
        modifier = Modifier
            .coverTravelBounds(
                origin = origin,
                target = target,
                progress = progress,
                curve = curve
            )
            .coverFlightTrail(
                origin = origin,
                target = target,
                progress = progress,
                curve = curve,
                color = coverBg,
                startShape = originShape,
                startCornerPx = originCornerPx,
                targetShape = RectangleShape,
                trailStrength = visuals.trailStrength
            )
            .graphicsLayer {
                // Always clip to the travelling shape: an unknown origin gets
                // the target (square) shape rather than an unclipped layer, so
                // the landing never leaves a rounded copy over the square pager.
                val p = progress().coerceIn(0f, 1f)
                // The brief lift and tilt land exactly at 1/0 at both ends, so
                // the hand-off to the pager stays pixel-identical.
                val scale = curve.scaleAt(p)
                scaleX = scale
                scaleY = scale
                rotationX = curve.pitchAt(p)
                rotationY = curve.yawAt(p)
                rotationZ = curve.rotationAt(p)
                // Longer lens than the layer default; see SheetCoverFlight.
                cameraDistance = 16f * density
                shadowElevation = 12.dp.toPx() * sin(PI * p).toFloat() * visuals.shadowStrength
                // Match the card flight's tinted ambient halo so the shadow
                // belongs to the artwork rather than reading as neutral grey.
                ambientShadowColor = coverBg
                spotShadowColor = Color.Black
                val blur = coverFlightEdgeBlurPx(visuals.edgeBlur, p, density)
                renderEffect = if (blur > 0f) {
                    BlurEffect(blur, blur, TileMode.Clamp)
                } else {
                    null
                }
                shape = flightShape(originShape, originCornerPx, RectangleShape, p)
                clip = true
            }
            .background(coverBg)
            .coverFlightVisuals(progress = progress, visuals = visuals, bloomColor = coverBg)
            .testTag("cover_reveal_artwork")
    ) {
        val imageUrl = url.takeIf { it.isNotBlank() }
        if (imageUrl != null) {
            val context = LocalContext.current
            // Pin the decode to the viewer's measured target frame, exactly as
            // `SheetCoverFlight` pins its copy to the card's rectangle. Without a
            // size resolver Coil's `AsyncImagePainter` re-resolves the request
            // against the draw size, and this Box is re-measured at the travelling
            // rectangle every frame - so the unpinned request was torn down and
            // re-issued as the cover grew, which is what stalled and snapped the
            // viewer's flight. The target frame is also the size the pager's own
            // request resolved to, so this is a memory-cache hit rather than a
            // second decode.
            val decodeWidth = target.width.roundToInt().coerceAtLeast(1)
            val decodeHeight = target.height.roundToInt().coerceAtLeast(1)
            AsyncImage(
                model = remember(imageUrl, context, decodeWidth, decodeHeight) {
                    ImageRequest.Builder(context)
                        .data(imageUrl)
                        .size(decodeWidth, decodeHeight)
                        // The overlay is the transition itself; crossfading here would
                        // fight the reveal spring and can show a brief double image.
                        .crossfade(false)
                        .build()
                },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .unseamedCover()
            )
        }
    }
}

/** How long the reveal waits for the pager's frame before falling back to a fade. */
private const val COVER_FRAME_WAIT_MILLIS = 400L

/**
 * The reveal's entrance, and the first half of its landing.
 *
 * Separate from the close in `FullScreenCoverViewer.kt` because the two run at
 * different times and are driven by different state - the entrance waits for the
 * artwork frame to exist, the exit waits for the reader to ask - so keeping them
 * together only made one composable with two sets of launch conditions.
 */
@Composable
internal fun CoverRevealEffects(
    origin: Rect?,
    artworkFrame: Rect?,
    /** False for a title with no artwork at all: nothing will ever land. */
    hasArtwork: Boolean,
    closing: Boolean,
    presence: Animatable<Float, *>,
    reveal: Animatable<Float, *>,
    chrome: Animatable<Float, *>,
    onOverlayVisible: (Boolean) -> Unit
) {
    // Read live, not as the value this effect was launched with: the close can start
    // while the artwork is still travelling, and the code below suspends for the whole
    // of that travel.
    val currentClosing by rememberUpdatedState(closing)
    val currentFrame by rememberUpdatedState(artworkFrame)
    LaunchedEffect(Unit) {
        // The backdrop comes up first and on its own: it is the stage the artwork
        // travels over, and fading it at the same speed as everything else made the
        // entrance read as three unrelated fades.
        launch { presence.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f) }
    }
    LaunchedEffect(origin, hasArtwork) {
        if (origin != null && hasArtwork) return@LaunchedEffect
        // Nothing to grow out of, or nothing to grow into: fade the artwork and
        // the chrome in together, the way this used to enter.
        fadeCoverIn(
            origin = origin,
            reveal = reveal,
            chrome = chrome,
            onOverlayVisible = onOverlayVisible,
            isClosing = { currentClosing }
        )
    }
    LaunchedEffect(origin, hasArtwork) {
        if (origin == null || !hasArtwork || currentClosing) return@LaunchedEffect
        travelCoverIn(
            frame = { currentFrame },
            reveal = reveal,
            chrome = chrome,
            onOverlayVisible = onOverlayVisible,
            isClosing = { currentClosing }
        )
    }
}

/**
 * Plain entrance for a viewer with no poster to grow from or no artwork to land.
 *
 * The reveal and the chrome fade together; a close that arrives mid-fade stops the
 * chrome before it re-enters over a leaving dialog.
 */
private suspend fun CoroutineScope.fadeCoverIn(
    origin: Rect?,
    reveal: Animatable<Float, *>,
    chrome: Animatable<Float, *>,
    onOverlayVisible: (Boolean) -> Unit,
    isClosing: () -> Boolean
) {
    launch { reveal.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f) }
    if (isClosing()) return
    chrome.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f)
    // A late artwork URL must not leave an overlay hanging over a pager that
    // has already faded in.
    if (!isClosing() && origin != null) onOverlayVisible(false)
}

/**
 * Travels the copy from the origin to the pager's measured frame, then retires it.
 *
 * Waits briefly for the frame so a slow first layout still gets the full travel; if
 * it never arrives, falls back to the plain fade. Every suspension is followed by a
 * live closing check because the close may have started mid-travel.
 */
private suspend fun travelCoverIn(
    frame: () -> Rect?,
    reveal: Animatable<Float, *>,
    chrome: Animatable<Float, *>,
    onOverlayVisible: (Boolean) -> Unit,
    isClosing: () -> Boolean
) {
    val target = withTimeoutOrNull(COVER_FRAME_WAIT_MILLIS) {
        snapshotFlow { frame() }
            .filterNotNull()
            .first { it.width > 0f && it.height > 0f }
    }
    if (isClosing()) return
    if (target == null) {
        // The pager never measured a frame (a source with no image, or a layout
        // that never settled). Leaving reveal at zero and the chrome absent
        // would show an empty viewer, so fall back to the plain entrance.
        coroutineScope {
            launch {
                reveal.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f)
            }
            chrome.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f)
        }
        if (isClosing()) return
        onOverlayVisible(false)
        return
    }
    if (reveal.value < 1f) {
        // The chrome and the artwork travel together rather than the chrome
        // waiting for the landing. Sequential springs read as the page opening,
        // pausing, and only then assembling itself.
        coroutineScope {
            launch {
                chrome.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f)
            }
            // `SettleSpatial`, not the bouncier default: this travel ends on the
            // frame the picture will occupy for the rest of the session, and a
            // spring that carried it past that frame drew the artwork larger than
            // the display and then shrank it back.
            reveal.animateTo(1f, ExpressiveMotion.SettleSpatial, initialVelocity = 0f)
        }
        // A close that started mid-travel owns the values now; do not retire the
        // overlay the reverse flight needs.
        if (isClosing()) return
        // Landed. The pager has been drawing underneath the whole time; it is
        // now exactly where the overlay is, so removing the overlay is a no-op
        // on screen and stops a second full-size image being kept around.
        onOverlayVisible(false)
    } else {
        // The chrome arrives with the artwork, not before it - and only if nobody
        // has asked to leave in the meantime. This await is where the old code went
        // wrong: the close had already taken `chrome` to zero, and animating it back
        // to one here faded the header and the sheet *in* over a dialog that was
        // leaving. The flag is re-read after the suspension for that reason.
        if (isClosing()) return
        chrome.animateTo(1f, ExpressiveMotion.FastEffects, initialVelocity = 0f)
    }
}
