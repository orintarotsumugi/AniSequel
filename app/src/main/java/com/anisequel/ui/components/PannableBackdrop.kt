package com.anisequel.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import coil.compose.AsyncImage
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.expressive.ExpressiveMotion
import kotlin.math.max
import kotlin.math.min

/**
 * How the picture is fitted into its box before any pinch is applied.
 *
 * [COVER] scales by the *larger* axis ratio: the box is filled edge to edge and
 * whichever axis has slack is cropped off. [FIT] scales by the *smaller* ratio:
 * the whole picture is inside the box, and the axis with slack letterboxes
 * against the caller's background.
 *
 * The detail sheet's hero used to be COVER unconditionally, which reads as
 * "zoomed in" on a wide AniList banner: the left and right thirds of the artwork
 * are cropped by definition, and the reader had to pinch out to see the banner
 * whole. FIT is what "show the full image" means, and COVER stays the default
 * because a profile banner letterboxed against the surface would look unfinished.
 *
 * ## Nothing passes FIT yet, and that is deliberate - say so before you hunt
 *
 * The hero this was written for stopped using [PannableBackdrop] in the same
 * release: the title page redraws its own backdrop so the parallax can be driven
 * by the page's scroll in the draw phase, and that drawing has to keep covering
 * its box as it moves - a fitted hero would expose its letterbox the moment the
 * page scrolls. The whole picture is still one tap away in the full-screen cover
 * viewer. So FIT is reachable only through its parameters and its tests today;
 * it is not dead weight to delete, it is the half of this component a caller who
 * *does* want "show the whole image" (rather than fill the box) reaches for, and
 * [BackdropTransformTest] is what currently holds the arithmetic honest.
 *
 * Public because [PannableBackdrop] is: a public function's parameter type cannot
 * be `internal` (`'public' function exposes its 'internal' parameter type`), and
 * widening the parameter's caller set is what this component is for.
 */
enum class BackdropFit {
    COVER,
    FIT
}

/** Blank URL strings are treated as missing so image loaders don't attempt bad requests. */
private fun normalizedBackdropModel(model: Any?): Any? =
    if (model is String) model.takeIf { it.isNotBlank() } else model

/**
 * A hero image that covers its box, can be pinched, and can be dragged once there
 * is somewhere to drag to.
 *
 * ## Why this computes the scale itself
 *
 * It used to hand `ContentScale.FillWidth` to Coil. That scales to the *width*, so
 * a 1920x1080 banner in a 360x280dp hero draws 360x202 - and the missing 78dp is
 * not padding, it is the hero showing through as bare background under a dark
 * scrim. Nearly a third of the top of every media sheet was an empty rectangle,
 * which reads exactly as "the top of this screen has no image on it".
 *
 * `ContentScale.Crop` covers properly but cannot be panned: it is a single static
 * fit, so the left and right thirds of the artwork were gone for good.
 *
 * So the fit is computed here - `max(w/imgW, h/imgH)`, the cover scale - and applied
 * as a transform. That covers with no gaps *and* leaves the overflow as a known
 * distance the picture can be dragged across.
 *
 * ## Why the transform is pure and separate
 *
 * [backdropTransform] has no Compose in it, so the arithmetic that decides where
 * the picture sits - and, crucially, that it can never leave a gap - is pinned by
 * unit tests. The failures it prevents are all silent: an image that slides off
 * its own edge, a zoom that outruns the pan bounds, a reset that strands the
 * picture off-centre.
 */
@Composable
fun PannableBackdrop(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    colorFilter: ColorFilter? = null,
    /**
     * Artwork to draw until the request lands.
     *
     * The profile header passes the painter it last drew for this URL, so a tab
     * switch or list recycling does not flash the fallback gradient while Coil
     * re-reads its cache. Null draws nothing behind the request, as before.
     */
    placeholder: Painter? = null,
    /**
     * The source picture's own pixels when the caller already knows them.
     *
     * A remembered banner measurement lets the first frame apply the anchored
     * cover fit immediately instead of drawing a centred crop for one frame
     * and sliding once `onSuccess` reports the same size again.
     */
    initialImageSize: Size = Size.Zero,
    fit: BackdropFit = BackdropFit.COVER,
    /**
     * Sweep the picture sideways while it sits at its cover fit.
     *
     * A 1920x1080 banner in a 300dp-tall hero is cropped by definition: the cover
     * scale is the *larger* ratio, so the left and right thirds are off-screen and
     * nothing the reader does at rest can reach them - panning is deliberately shut
     * at zoom 1 (see [hasOverflow]) because opening it there ate the page's own
     * vertical scroll. Drifting is the other answer: the artwork reaches its own
     * edges on its own, slowly, and the drag stays with the scroll.
     *
     * Off by default. It is an animation that never stops, so a caller asks for it
     * for the one picture on its screen - and the transition below is not composed
     * at all unless there is sideways slack to move across, nor while the reader
     * holds a zoom of their own.
     */
    drift: Boolean = false,
    /**
     * Which part of a horizontally overflowing picture the box holds at rest.
     *
     * 0 keeps the picture's left edge, 1 its right, 0.5 centres it. Only meaningful
     * on the axis that actually overflows: a picture that already fits the width has
     * no crop to move, and the value is then an identity.
     *
     * A lambda, not a value, for the same reason the drift phase is a `State`: the
     * profile banner animates between its three positions, and reading the anchor in
     * the draw phase invalidates the layer instead of recomposing the backdrop on
     * every frame of that slide.
     */
    anchor: () -> Float = { 0.5f },
    /**
     * Reports the source picture's own pixel size once it is known, and
     * `Size.Zero` when the painter cannot measure it.
     *
     * The profile banner sizes itself from the picture it is handed (see
     * `ProfileBannerShape`), and this component is the only place that has the
     * measurement: the painter is composed here, and a caller re-creating one to
     * ask the same question would fetch and decode the image twice.
     */
    onImageSize: ((Size) -> Unit)? = null,
    /**
     * Reports the painter that just succeeded, so a host can remember it for
     * the next time this composition is disposed and recreated.
     */
    onImageLoaded: ((Painter) -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {}
) {
    var containerWidth by remember { mutableFloatStateOf(0f) }
    var containerHeight by remember { mutableFloatStateOf(0f) }
    // Keyed on the model: a different picture is a different measurement and a
    // different gesture. Without the key, a profile whose banner changed reused
    // the previous image's intrinsic size for a frame and drew the new artwork at
    // the old scale - which read as the banner flickering before it settled.
    var imageSize by remember(model) { mutableStateOf(initialImageSize) }

    // Not `rememberSaveable`: zoom and pan are meaningless against a box that has
    // been re-measured since, and restoring a stale offset would strand the picture
    // off-centre on the first frame after a rotation. Keyed on the model for the
    // same reason [imageSize] is - a new picture starts at its cover fit, not
    // wherever the last one was left.
    var zoom by remember(model) { mutableFloatStateOf(1f) }
    var offsetX by remember(model) { mutableFloatStateOf(0f) }
    var offsetY by remember(model) { mutableFloatStateOf(0f) }

    // The five conditions are the whole cost of this. `drift` is the caller's
    // choice; the zoom check stops the sweep the moment the reader takes over; and
    // the slack check is what keeps a square banner from running an infinite
    // transition whose answer is always zero - the one thing AGENTS.md §3 says an
    // indefinite animation may not be. The motion-style check is the other half of
    // that rule: the sweep used to keep drifting for a reader who had chosen Instant,
    // which is a decorative loop arguing with the setting that exists to stop it.
    //
    // The visibility check is the newest. A profile banner is the *first* thing to
    // leave a profile page when the reader scrolls, but a `rememberInfiniteTransition`
    // runs for as long as it is composed - and a page scrolls compositions away
    // without disposing them. The sweep therefore kept redrawing a hero nobody
    // could see for as long as the page stayed open, which is exactly the case the
    // empty-state orb's window gate was added for. Window coordinates rather than
    // parent-relative, so the answer is "on screen", not "inside its own column".
    val resumed = rememberIsResumed()
    val hostView = LocalView.current
    var visibleInWindow by remember { mutableStateOf(false) }
    val drifting = shouldDriftBackdrop(
        drift = drift,
        resumed = resumed,
        visibleInWindow = visibleInWindow,
        zoom = zoom,
        horizontalLimit = backdropHorizontalLimit(
            containerWidth, containerHeight, imageSize.width, imageSize.height, zoom, fit
        )
    )

    // The phase the sweep is holding when it is not running. A zoom, a scroll out
    // of the window and a trip to the background all remove the transition below;
    // without this the draw fallback was `drift = 0f`, so the picture snapped to
    // the centre of its crop at the exact moment the reader pinched it and then
    // started its next sweep from the centre again. A paused sweep should freeze
    // where it was, not rewind.
    val heldDriftPhase = remember(model) { mutableFloatStateOf(0f) }
    val driftPhase: State<Float>?
    if (drifting) {
        val transition = rememberInfiniteTransition(label = "backdrop_drift")
        driftPhase = transition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            // Reverse rather than Restart: a restart snaps the picture back to the
            // left edge every period, which reads as a stutter rather than a sweep.
            //
            // The start offset is derived from the phase the previous sweep stopped
            // at, so a zoom or a pause resumes the same crop instead of jumping back
            // to the middle. On the first run the held phase is zero, which gives
            // the half-period fast-forward the old code used: the picture starts
            // centred, where it already was, and drifts out from there.
            animationSpec = infiniteRepeatable(
                animation = tween(DRIFT_PERIOD_MILLIS, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(
                    driftStartOffsetMillis(heldDriftPhase.floatValue),
                    StartOffsetType.FastForward
                )
            ),
            label = "backdrop_drift_phase"
        )
    } else {
        driftPhase = null
    }
    // Capture the last drawn phase as the transition leaves composition. Reading
    // it in `onDispose` rather than collecting the state every frame keeps the
    // running sweep out of a per-frame coroutine; `DisposableEffect` is keyed on
    // the state itself, so it fires exactly when the transition is replaced or
    // removed.
    DisposableEffect(driftPhase) {
        val phase = driftPhase
        onDispose {
            if (phase != null) heldDriftPhase.floatValue = phase.value
        }
    }

    // `transformable` rather than a `pointerInput` with
    // `detectTransformGestures`, for one reason: the gesture detector consumes
    // single-pointer drags unconditionally, so a finger dragged on the hero panned
    // the picture instead of scrolling the sheet it sits in. Every media detail is
    // a `ModalBottomSheet` over a scrolling column, and the hero is the first thing
    // under the finger.
    //
    // `canPan` is what settles it, and it is a blunt instrument - one boolean for
    // the whole gesture, because [Modifier.transformable] cannot ask which way the
    // finger is going before it has already consumed the drag. So it is shut at the
    // cover fit, which is the state the sheet opens in, and the sheet's own
    // vertical scroll takes the drag. It opens once the picture is zoomed, where
    // panning is what the user asked for and both axes have slack. A pinch is
    // always consumed, because two fingers on a hero mean zoom and nothing else.
    // The centroid the new API hands over is taken and dropped on purpose. It is the pinch's
    // midpoint, and using it would mean zooming about that point rather than about the
    // container's centre - which is the nicer gesture, but it changes what the clamp below is
    // clamping, and a hero image that can be pinched off its own edge is a worse trade than the
    // warning in the build log this removes.
    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        val nextZoom = (zoom * zoomChange).coerceIn(BACKDROP_MIN_ZOOM, BACKDROP_MAX_ZOOM)
        zoom = nextZoom

        // Applied raw, then clamped against the bounds the *new* zoom implies.
        // Clamping first would use the old scale's bounds and strand the picture
        // when zooming back out to fit.
        val next = backdropTransform(
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            imageWidth = imageSize.width,
            imageHeight = imageSize.height,
            zoom = nextZoom,
            offsetX = offsetX + panChange.x,
            offsetY = offsetY + panChange.y,
            fit = fit
        )
        offsetX = next.offsetX
        offsetY = next.offsetY
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // The picture is drawn larger than this box on purpose - the cover fit
            // scales it up and the pinch scales it further - and every pixel of that
            // overflow used to escape the banner and paint over whatever was beside
            // it. The profile header's rounded clip hid the symptom at the bottom of
            // the artwork and nowhere else, so an anchored or drifting banner could
            // sit on top of the name block and the page margin. The clip belongs to
            // the backdrop: a hero picture is only ever allowed to show inside its
            // own viewport.
            .clipToBounds()
            .onGloballyPositioned { coordinates ->
                if (!coordinates.isAttached || hostView.width <= 0 || hostView.height <= 0) {
                    return@onGloballyPositioned
                }
                val bounds = coordinates.boundsInWindow()
                val visible = bounds.isVisibleInWindow(hostView.width, hostView.height)
                if (visibleInWindow != visible) visibleInWindow = visible
            }
            .onSizeChanged {
                val width = it.width.toFloat()
                val height = it.height.toFloat()
                // A resize invalidates the old pan, so centre it rather than
                // keeping an offset measured against a box that no longer exists.
                if (width != containerWidth || height != containerHeight) {
                    offsetX = 0f
                    offsetY = 0f
                    zoom = 1f
                }
                containerWidth = width
                containerHeight = height
            }
    ) {
        val imageModel = normalizedBackdropModel(model)
        if (imageModel != null) {
            AsyncImage(
                model = imageModel,
                contentDescription = contentDescription,
                placeholder = placeholder,
                onSuccess = { state ->
                    // The source image's own pixels - the only measurement available
                    // before the image lands, and the reason the fit can only be
                    // computed once it has.
                    //
                    // A painter may report `Size.Unspecified` (NaN components) for a
                    // picture whose intrinsic size it does not know - an SVG banner
                    // is the common one, and a few animated formats. NaN is not
                    // "small": `<= 0f` is false for it, so it used to pass every
                    // guard in `backdropTransform`, multiply out to a NaN scale and
                    // translation, and draw *nothing* - a profile whose banner was
                    // simply missing while every other profile worked. An unusable
                    // measurement is stored as unmeasured, which keeps the picture
                    // at its plain fill size instead.
                    val measured = state.painter.intrinsicSize
                    imageSize = if (measured.isUsableBackdropSize()) measured else Size.Zero
                    onImageSize?.invoke(imageSize)
                    onImageLoaded?.invoke(state.painter)
                },
                modifier = Modifier
                    .fillMaxSize()
                    // Centre origin, so a scale grows the picture about its middle -
                    // the behaviour a pinch expects - and the overflow is symmetric,
                    // which is what makes the pan bounds below simple.
                    .graphicsLayer {
                        // The drift phase is read in the draw phase. Reading
                        // `.value` above made every frame recompose this backdrop
                        // and rebuild the transform; the image only needs its layer
                        // invalidated while the sweep is moving.
                        //
                        // When the transition is gone the held phase is what the
                        // picture was last showing. Falling back to zero here was a
                        // second snap hiding behind the first: even after the paused
                        // phase was remembered, the frame that removed the transition
                        // still drew the centre crop because it read a constant.
                        //
                        // A banner with no measured size is drawn with
                        // `ContentScale.Crop` below, so this identity transform is
                        // the correct one for that frame rather than a stretched
                        // image waiting for `onSuccess` to correct it.
                        val transform = backdropTransform(
                            containerWidth = containerWidth,
                            containerHeight = containerHeight,
                            imageWidth = imageSize.width,
                            imageHeight = imageSize.height,
                            zoom = zoom,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            drift = driftPhase?.value ?: heldDriftPhase.floatValue,
                            anchor = anchor(),
                            fit = fit
                        )
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                        scaleX = transform.scale
                        scaleY = transform.scale
                        translationX = transform.offsetX
                        translationY = transform.offsetY
                    }
                    .transformable(
                        state = transformState,
                        // Opens once the picture is zoomed, not once it merely
                        // overflows. See [hasOverflow]: at the cover fit the hero
                        // declines single-pointer drags outright, because a gate
                        // that asked "is there slack?" was always open, and an
                        // open gate eats the sheet's own vertical scroll while
                        // the transform clamps the pan back to zero.
                        canPan = { hasOverflow(containerWidth, containerHeight, imageSize, zoom, fit) },
                        lockRotationOnZoomPan = true
                    ),
                // `None` because the transform above owns the fit - and because
                // the transform's numbers are in the *picture's* pixels.
                //
                // This was `FillBounds`, which is not "draw the bitmap at its own
                // size": it stretches the bitmap to the layout's bounds. The layer
                // then scaled that already-stretched picture by the cover scale,
                // which is below 1 for every real banner, so a 1920px artwork was
                // drawn into a 738px box and then shrunk to about a third of it,
                // centred, with the caller's fallback showing around the edges. The
                // anchor and the drift translate by fractions of the picture's
                // *overflow*, computed from the intrinsic size, so on the shrunken
                // picture those translations were several times too large: choosing
                // "Left" or turning drift on slid the artwork clean out of the
                // banner and left the bare fallback behind it - the bug that reads
                // as the banner going outside its own viewpoint.
                //
                // `None` draws the bitmap at its intrinsic pixel size (centred),
                // which is the coordinate space `backdropTransform` has always
                // assumed. The cover scale then fits it to the box exactly, and an
                // offset can only ever move it across its own overflow.
                //
                // Until the picture reports a usable intrinsic size the transform
                // is an identity and `None` would leave a small picture floating in
                // a large box. `Crop` is the cover fit for that one frame, so the
                // first drawn frame is already the picture's own aspect rather than
                // a stretched version of it.
                contentScale = if (imageSize.isUsableBackdropSize()) {
                    ContentScale.None
                } else {
                    ContentScale.Crop
                },
                colorFilter = colorFilter
            )
        }

        overlay()
    }
}

/**
 * Whether an intrinsic size can be used to compute a cover fit at all.
 *
 * Finite rather than only positive, because `Size.Unspecified` is NaN and NaN
 * compares false against every bound while poisoning every multiplication it
 * reaches. See the `onSuccess` call site for the profile whose banner vanished.
 */
/**
 * Whether the sweep should run this frame.
 *
 * Every term is a reason to hold still: the caller's choice, a paused Activity,
 * a banner scrolled out of the window, a reader who chose Instant, a picture the
 * reader has zoomed themselves, and a picture with no sideways slack to cross.
 * The clamp below the call site is what keeps a sweeping banner inside its box;
 * this only decides whether there is anything to sweep across.
 */
private fun shouldDriftBackdrop(
 drift: Boolean,
 resumed: Boolean,
 visibleInWindow: Boolean,
 zoom: Float,
 horizontalLimit: Float
): Boolean = drift &&
 resumed &&
 visibleInWindow &&
 ExpressiveMotion.speed != MotionStyle.INSTANT &&
 zoom <= BACKDROP_MIN_ZOOM &&
 horizontalLimit > 0f

/** Whether any part of this bounds rectangle is inside the window. */
private fun Rect.isVisibleInWindow(hostWidth: Int, hostHeight: Int): Boolean =
 right > 0f &&
 left < hostWidth &&
 bottom > 0f &&
 top < hostHeight

internal fun Size.isUsableBackdropSize(): Boolean =
    width.isFinite() && height.isFinite() && width > 0f && height > 0f

/** The same question for the two loose floats the transform functions take. */
private fun usableImageSize(width: Float, height: Float): Boolean =
    width.isFinite() && height.isFinite() && width > 0f && height > 0f

/** Zoomed-out is the cover fit; anything less would leave a gap. */
private const val BACKDROP_MIN_ZOOM = 1f

/** Far enough in to read a face, near enough that nothing is a memory test. */
private const val BACKDROP_MAX_ZOOM = 4f

/**
 * One edge-to-edge sweep, in milliseconds: 24s there, 24s back.
 *
 * Slow on purpose. AniList banners are wide and mostly scenery, and a sweep fast
 * enough to notice is fast enough to pull the eye away from the name printed over
 * it - the drift should be discovered rather than announced.
 */
private const val DRIFT_PERIOD_MILLIS = 24_000

/**
 * Fast-forward into one drift leg so the sweep starts at [phase].
 *
 * The cycle is -1 -> 1 over [DRIFT_PERIOD_MILLIS], then back. A phase in that
 * range maps to the outbound leg; stopping at the exact endpoint would ask for an
 * offset equal to the leg's duration, so it is held one millisecond short and
 * lets the transition's own reverse carry it back.
 */
private fun driftStartOffsetMillis(phase: Float): Int {
    val fraction = (phase.coerceIn(-1f, 1f) + 1f) / 2f
    return (fraction * DRIFT_PERIOD_MILLIS)
        .toInt()
        .coerceIn(0, DRIFT_PERIOD_MILLIS - 1)
}

/** Where the picture sits once the container, the image and the gesture are known. */
internal data class BackdropTransform(
    val scale: Float,
    val offsetX: Float,
    val offsetY: Float
)

/**
 * Whether the picture may take a single-pointer drag at all right now.
 *
 * ## It used to ask the wrong question, and the answer was always yes
 *
 * This was "is there anywhere to drag to", tested as
 * `width overflows || height overflows`. That is a near-tautology, because
 * [backdropCoverScale] is a `max` of the two axis ratios and the cover fit
 * over-covers the other axis *by definition* - its own doc comment says so. So
 * for essentially any image at least one axis overflows, `hasOverflow` returned
 * true, and the `canPan` gate never once declined.
 *
 * That mattered because `Modifier.transformable` consumes a single-pointer drag in
 * **both** axes when `canPan` is true, and its `canPan` is one boolean for the
 * whole gesture rather than a per-axis decision. So a hero at the top of the
 * detail sheet ate every vertical drag aimed at it - including the ones that
 * should have scrolled the sheet - and then, because the vertical pan range at
 * the fit is zero, [backdropTransform] clamped the offset straight back to 0. The
 * picture did not move and the sheet did not scroll: the gesture was consumed and
 * thrown away. On release the spring settled it, which is what read as the hero
 * bouncing twice.
 *
 * ## Why the answer is now "only once zoomed"
 *
 * `canPan` cannot be made axis-aware - the API has no way to ask which way the
 * finger is going before it has already consumed the drag. So the choice is
 * between a gate that is always open and one that is shut until the user has
 * asked for the image to be manipulated. It is shut at the fit, which is the
 * state the sheet opens in and the state a finger meets first.
 *
 * The cost is real and deliberate: at zoom 1 the banner can no longer be panned
 * sideways to reach the left and right thirds the cover fit crops off. Pinching
 * still zooms (a pinch is consumed separately, and does not consult this), and
 * panning returns the moment the picture is zoomed, where both axes genuinely
 * have slack. Losing a cosmetic pan is a better trade than a sheet that cannot be
 * scrolled from its own first row.
 */
internal fun hasOverflow(
    containerWidth: Float,
    containerHeight: Float,
    imageSize: Size,
    zoom: Float,
    fit: BackdropFit = BackdropFit.COVER
): Boolean {
    if (containerWidth <= 0f || containerHeight <= 0f) return false
    if (!usableImageSize(imageSize.width, imageSize.height)) return false
    val clampedZoom = zoom.coerceIn(BACKDROP_MIN_ZOOM, BACKDROP_MAX_ZOOM)
    // At the fit the answer is no regardless of the geometry. See the KDoc: the
    // per-axis question below cannot be expressed through `canPan`, and asking it
    // anyway is what consumed the sheet's own scroll.
    if (clampedZoom <= BACKDROP_MIN_ZOOM) return false
    val scale = backdropBaseScale(fit, containerWidth, containerHeight, imageSize.width, imageSize.height) *
        clampedZoom
    return imageSize.width * scale > containerWidth + 0.5f ||
        imageSize.height * scale > containerHeight + 0.5f
}

/** Which axis decides the base scale: the larger ratio [COVER], the smaller [FIT]. */
private fun backdropBaseScale(
    fit: BackdropFit,
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float
): Float = when (fit) {
    BackdropFit.COVER -> backdropCoverScale(containerWidth, containerHeight, imageWidth, imageHeight)
    BackdropFit.FIT -> backdropFitScale(containerWidth, containerHeight, imageWidth, imageHeight)
}

/**
 * The scale that makes the picture cover its box on both axes.
 *
 * The larger of the two ratios, which is what "cover" means: whichever axis runs
 * out first decides the scale, and the other is then over-covered - which is
 * precisely the slack the pan consumes.
 */
internal fun backdropCoverScale(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float
): Float {
    if (containerWidth <= 0f || containerHeight <= 0f) return 1f
    if (!usableImageSize(imageWidth, imageHeight)) return 1f
    return max(containerWidth / imageWidth, containerHeight / imageHeight)
}

/**
 * The scale that makes the picture *fit inside* its box: the whole image, with
 * the slack on the longer axis left as letterbox.
 *
 * The smaller of the two ratios - [backdropCoverScale]'s twin, and the reason the
 * two live side by side: a wide banner at the cover fit is zoomed by definition,
 * because covering a 280dp-tall box with a 16:9 image means cropping its sides.
 */
internal fun backdropFitScale(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float
): Float {
    if (containerWidth <= 0f || containerHeight <= 0f) return 1f
    if (!usableImageSize(imageWidth, imageHeight)) return 1f
    return min(containerWidth / imageWidth, containerHeight / imageHeight)
}

/**
 * Where the picture sits: the cover scale times the pinch, and an offset clamped so
 * no edge of the picture can come inside the box.
 *
 * ## Why clamping rather than trusting the gesture
 *
 * Because the offset is cumulative, and a pinch about an arbitrary point moves the
 * picture by an arbitrary amount. Without a bound, dragging hard towards one edge
 * walks the artwork out of frame and leaves bare background where the image
 * should be - the one failure a hero image cannot have, because it looks like the
 * screen simply has no image.
 *
 * ## Why the bounds are symmetric
 *
 * The transform origin is the centre, so the overflow is equal on both sides and
 * the reachable range is `[-overflow/2, +overflow/2]`. A non-symmetric bound is what
 * would let the picture slide off on one side and stick out on the other.
 *
 * Unmeasured anything reads as an identity transform, so the first frame - before
 * the image has landed and before the box has been measured - draws nothing
 * scaled or moved rather than dividing by a zero.
 */
internal fun backdropTransform(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    drift: Float = 0f,
    anchor: Float = 0.5f,
    fit: BackdropFit = BackdropFit.COVER
): BackdropTransform {
    // Nothing measured, nothing to place. Without this the cover scale reads 1 and
    // the *zoom* is still applied on top, so a caller asking about an unmeasured
    // box got `scale = zoom` rather than an identity - a number that reads like a
    // real answer and is not one. It also means a gesture arriving before the
    // image has loaded cannot scale an invisible picture.
    if (containerWidth <= 0f || containerHeight <= 0f) return BackdropTransform(1f, 0f, 0f)
    if (!usableImageSize(imageWidth, imageHeight)) return BackdropTransform(1f, 0f, 0f)

    val base = backdropBaseScale(fit, containerWidth, containerHeight, imageWidth, imageHeight)
    val scale = base * zoom.coerceIn(BACKDROP_MIN_ZOOM, BACKDROP_MAX_ZOOM)

    val overflowX = imageWidth * scale - containerWidth
    val overflowY = imageHeight * scale - containerHeight

    // Zero when the picture does not overflow, which is the zoomed-out case on the
    // axis that was already over-covered. Clamping to zero *centres* the picture
    // on that axis, which is what dropping back to fit should do.
    val limitX = if (overflowX > 0f) overflowX / 2f else 0f
    val limitY = if (overflowY > 0f) overflowY / 2f else 0f

    // The anchor is the resting crop: 0 asks for the picture's left edge, 1 for its
    // right. A positive translation moves the picture right, which *reveals* its
    // left part, so the sign is flipped relative to the fraction the caller picks.
    // It is added before the clamp for the same reason the drift is - it only ever
    // asks for a position the bounds already allow, so the clamp stays a guard
    // rather than the answer.
    val anchoredX = (0.5f - anchor.coerceIn(0f, 1f)) * 2f * limitX

    // The drift is added *before* the clamp, not after: a sweep that could push the
    // picture past its own limit would show bare background at one edge, which is
    // the one failure this component was written to make impossible. A drift of
    // plus or minus one reaches the extremes of the reachable range, and anything
    // beyond that is a caller's arithmetic error rather than a bigger picture.
    return BackdropTransform(
        scale = scale,
        offsetX = (offsetX + anchoredX + limitX * drift.coerceIn(-1f, 1f))
            .coerceIn(-limitX, limitX),
        offsetY = offsetY.coerceIn(-limitY, limitY)
    )
}

/**
 * How far the picture may travel sideways: half the horizontal overflow, or zero.
 *
 * Split out because the caller has to ask this question *before* composing the
 * infinite transition, not after - a sweep with nothing to sweep across is an
 * animation that runs forever and changes nothing, which is exactly what
 * AGENTS.md §3 caps.
 */
internal fun backdropHorizontalLimit(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float,
    zoom: Float = BACKDROP_MIN_ZOOM,
    fit: BackdropFit = BackdropFit.COVER
): Float {
    if (containerWidth <= 0f || containerHeight <= 0f) return 0f
    if (!usableImageSize(imageWidth, imageHeight)) return 0f
    val scale = backdropBaseScale(fit, containerWidth, containerHeight, imageWidth, imageHeight) *
        zoom.coerceIn(BACKDROP_MIN_ZOOM, BACKDROP_MAX_ZOOM)
    val overflowX = imageWidth * scale - containerWidth
    return if (overflowX > 0f) overflowX / 2f else 0f
}
