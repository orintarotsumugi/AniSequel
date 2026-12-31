package com.anisequel.ui.components.detail

import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.anisequel.ui.components.cards.LocalCardDesign
import com.anisequel.ui.components.cards.unseamedCover
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.MotionStudioRuntime
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * How long the page may take to lay out its hero before the flight gives up.
 *
 * The wait returns as soon as the hero reports its rectangle; this is only the
 * ceiling for a cold first layout. It used to be four frames - 67ms at 60Hz and
 * 33ms at 120Hz - which the high-refresh panel could miss, abandoning the flight
 * and cutting straight to the page. A couple of hundred milliseconds covers a
 * cold layout without ever delaying a warm one.
 */
private const val TARGET_WAIT_MILLIS = 200L

/**
 * How long the copy gets to decode its picture before the flight is called off.
 *
 * A poster the reader just tapped is usually in Coil's disk cache, so this still
 * returns in a handful of frames; the cap exists for the cold case - a first open
 * after a process start, or a slow disk - where waiting would turn "the cover
 * flies" into "the page takes a moment to open". It used to be six frames, then
 * 100ms, both of which could expire before a cold decode landed and make the page
 * snap in without its poster moving; 220ms is long enough to let the flight happen
 * while still staying under the point where the tap reads as unanswered.
 */
private const val COPY_WAIT_MILLIS = 220L

/**
 * The poster rectangle a press started from, remembered across the window gap.
 *
 * The title page is a `Dialog`, and a dialog is a separate window: the list's
 * poster and the page's poster are laid out by two different compositions, so
 * there is no shared bounds, no `SharedTransitionLayout`, and no target the list
 * can animate toward. What both windows do share is the screen, and
 * [boundsInWindow] is measured against it, so the only thing that has to cross
 * the gap is two rectangles.
 *
 * The list writes its poster's rectangle on the press that opens the page, and
 * the page takes it back on its first composition. A press, not the click, for
 * the same reason the Info hero records bounds at all: the rect is where the
 * finger was, and by the time the click fires the sheet is already composing.
 *
 * Entries are short-lived and capped. A deep link or a notification opens the
 * page with no press behind it, and a stale rectangle from a poster the reader
 * tapped a minute ago is worse than no flight at all - it would fly in from
 * wherever that poster used to be.
 */
internal object DetailCoverFlight {
    private const val FRESH_MILLIS = 2_000L
    // Narrower than [FRESH_MILLIS]: this window has to contain the press that
    // opened the page and nothing else, because it is used when no URL matches.
    private const val RECENT_MILLIS = 750L
    private const val CAPACITY = 24

    internal class Origin(
        val rect: Rect,
        /** The pressed cover's own corner radius in px; null when its shape is not a rounded rect. */
        val cornerRadiusPx: Float?,
        /** The full pressed shape; one radius cannot rebuild a circle, mixed corners or a polygon. */
        val shape: Shape?,
        val atMillis: Long
    )

    private val origins = LinkedHashMap<String, Origin>()

    fun record(url: String?, rect: Rect, cornerRadiusPx: Float? = null, shape: Shape? = null) {
        if (url.isNullOrBlank() || rect.width <= 0f || rect.height <= 0f) return
        val now = SystemClock.uptimeMillis()
        synchronized(origins) {
            origins.entries.removeAll { now - it.value.atMillis > FRESH_MILLIS }
            origins[url] = Origin(rect, cornerRadiusPx, shape, now)
            while (origins.size > CAPACITY) {
                val oldest = origins.entries.minByOrNull { it.value.atMillis } ?: break
                origins.remove(oldest.key)
            }
        }
    }

    /**
     * The first fresh rectangle among [urls], consuming every key tried.
     *
     * More than one key because a card and the page can disagree on which URL
     * they show: a sequel row draws the AniList cover while the page prefers
     * btttr's rendering of the same poster. Either rectangle is the right place
     * to fly from - the picture's composition is unchanged.
     */
    fun take(urls: List<String?>): Origin? = synchronized(origins) {
        val now = SystemClock.uptimeMillis()
        // Blank keys have nothing recorded under them and must not fall through
        // to the recent-press fallback: a page with no poster of its own would
        // otherwise steal an unrelated press from the last few frames.
        origins.entries.removeAll { now - it.value.atMillis > FRESH_MILLIS }
        val keys = urls.mapNotNull { it?.takeIf { value -> value.isNotBlank() } }
        // A page with no poster must not leave its press behind for the next page
        // with a URL to pick up through the recent-press fallback.
        if (keys.isEmpty()) origins.entries.removeAll { now - it.value.atMillis <= RECENT_MILLIS }
        if (keys.isEmpty()) return@synchronized null
        val exact = keys.firstNotNullOfOrNull { key ->
            origins[key]?.takeIf { now - it.atMillis <= FRESH_MILLIS }
        }
        keys.forEach { origins.remove(it) }
        if (exact != null) return@synchronized exact

        // A btttr cover is resolved a frame or two after the list draws, so the
        // page can still be holding the AniList URL the card was *not* keyed on
        // when it composes. Both URLs are the same picture; the press in the last
        // few frames is the one that opened this page, and it is the only origin
        // that can be right. Without this, every btttr poster arrived by fading
        // in from nothing instead of flying.
        val recent = origins.entries
            .filter { now - it.value.atMillis <= RECENT_MILLIS }
            .maxByOrNull { it.value.atMillis }
            ?: return@synchronized null
        origins.remove(recent.key)
        recent.value
    }
}

/**
 * The page's poster place, written by whichever hero is on screen.
 *
 * Plain fields rather than `mutableStateOf` on purpose: [record] is called from
 * `onGloballyPositioned`, which runs on every scroll frame while the hero is on
 * screen, and a state write there would recompose the page for a rectangle it
 * does not draw. The sheet waits for the first frame and then reads it once.
 */
internal class DetailCoverTarget {
    var filled = false
        private set
    var rect: Rect = Rect.Zero
        private set
    var shape: Shape = RectangleShape
        private set
    var tint: Color = Color.Transparent
        private set
    // The page's poster shadow, carried by the copy so both ends of the flight
    // hand over between two posters that look the same. Without it the landing
    // swaps a shadowed poster for a flat copy and back again, which reads as a
    // flicker at exactly the moment the flight is supposed to disappear.
    var elevation: Dp = 0.dp
        private set
    // The poster's hairline. It used to be page-only, so a copy without it landed
    // on a page whose frame then appeared in one frame - the one edge of the
    // poster the flight could not make continuous.
    var borderColor: Color = Color.Transparent
        private set
    var borderWidth: Dp = 0.dp
        private set

    fun record(
        rect: Rect,
        shape: Shape,
        tint: Color,
        elevation: Dp,
        borderColor: Color,
        borderWidth: Dp
    ) {
        if (rect.width <= 0f || rect.height <= 0f) return
        this.rect = rect
        this.shape = shape
        this.tint = tint
        this.elevation = elevation
        this.borderColor = borderColor
        this.borderWidth = borderWidth
        filled = true
    }
}

/**
 * How visible the page's own poster is while the flying copy is in charge.
 *
 * The page has drawn its poster since its first frame - it is the placeholder
 * the flight lands on, and the thing the entry editor collapses around - so the
 * copy would otherwise arrive on top of an identical picture and the hand-off
 * would show a seam. Hiding it until the copy lands is the whole trick: at rest
 * the two are pixel-identical, so the swap is invisible, and the page's poster
 * (with its shadow and border, which the copy does not carry) is the one left
 * on screen.
 */
internal val LocalDetailCoverReveal = staticCompositionLocalOf<() -> Float> { { 1f } }

/** Null outside the sheet, or when the page has no poster flight to land. */
internal val LocalDetailCoverTarget = staticCompositionLocalOf<DetailCoverTarget?> { null }

private class PressBounds {
    var rect: Rect? = null
}

/**
 * Where this view's window sits on the display, in pixels.
 *
 * The app draws into more than one window - the activity's, the title page's own
 * dialog, and the person sheet's bottom-sheet dialog - and [boundsInWindow] is
 * measured from whichever one the composition is in. That matters most for the
 * person sheet, which is anchored to the bottom edge: a poster 200px down its own
 * window is well over 1000px down the display.
 *
 * ## Why this is the bug behind "the poster sometimes flies in from nowhere"
 *
 * A rectangle recorded inside the character sheet was spent by the title page as if
 * it were screen space, so the flight started a screen's height below (or above) the
 * poster the reader actually pressed - and because the sheet's window is bottom
 * anchored, "sometimes" depended on how tall the sheet was. The flight itself was
 * never wrong: the two numbers were in different frames of reference. The rectangle
 * is recorded and kept in *screen* pixels now ([toScreenRect]), and each window
 * converts once at its own edge ([toWindowRect]) - which is the only frame every
 * window in this app agrees on.
 */
internal fun View.screenOffset(): IntOffset {
    val location = IntArray(2)
    getLocationOnScreen(location)
    return IntOffset(location[0], location[1])
}

/** A window rect, moved into the screen space every window shares. */
internal fun toScreenRect(rect: Rect, windowOrigin: IntOffset): Rect =
    rect.translate(windowOrigin.x.toFloat(), windowOrigin.y.toFloat())

/** A screen rect, moved into the coordinates of the window that sits at [windowOrigin]. */
internal fun toWindowRect(rect: Rect, windowOrigin: IntOffset): Rect =
    rect.translate(-windowOrigin.x.toFloat(), -windowOrigin.y.toFloat())

/**
 * Records this poster's window rectangle when a finger lands on it.
 *
 * The `Initial` pass runs before children and before the scrollable, and this
 * listener consumes nothing, so the card's click, its hold gesture and the drag
 * that starts on it all still see every event. Recording at press rather than
 * at click is what makes the rectangle still be here when the dialog - a window
 * added a frame later - asks for it.
 */
internal fun Modifier.detailCoverPressOrigin(url: String?, shape: Shape? = null): Modifier {
    if (url.isNullOrBlank()) return this
    return composed {
        val view = LocalView.current
        val density = LocalDensity.current
        // The card's own corner is the default because every grid card draws
        // `LocalCardDesign.cornerRadius`; a surface that clips with a different
        // shape passes it so the copy takes off with the corners the reader saw.
        val clipShape = shape ?: RoundedCornerShape(LocalCardDesign.current.cornerRadius.dp)
        val bounds = remember(url, clipShape) { PressBounds() }
        onGloballyPositioned { bounds.rect = it.boundsInWindow() }
            .pointerInput(url, clipShape) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press) {
                            val rect = bounds.rect
                            if (rect != null) {
                                // Screen space, not this window's: the page that
                                // spends it is another window. See `screenOffset`.
                                DetailCoverFlight.record(
                                    url,
                                    toScreenRect(rect, view.screenOffset()),
                                    clipShape.cornerRadiusPx(rect.size, density),
                                    clipShape
                                )
                            }
                        }
                    }
                }
            }
    }
}

/**
 * The poster in flight, drawn above the page for as long as the flight runs.
 *
 * The copy is laid out at the *travelling* rectangle - the card's at rest, the
 * page's poster at the far end - and the layer only fades it and lifts it. It used
 * to be laid out at the page's poster and scaled there by one layer factor, which
 * kept a square card's thumbnail from stretching but could not land on it: a 2:3
 * poster shrunk onto a square card covers its height and two thirds of its width,
 * so the last frames of a close showed the page's crop standing inside the card's
 * own crop and then swapped in one frame when the window went. The same mismatch
 * was the first thing an open showed, before the page's scrim had faded at all.
 *
 * Sizing the box instead of scaling the picture means `ContentScale.Crop`
 * re-cuts the artwork for whatever shape the box has on that frame: no frame is
 * stretched, and both hand-offs are exact - the copy *is* the card at one end and
 * *is* the hero at the other. The measurement is in the layout phase (see
 * [coverTravelBounds]), so a flight still never recomposes the page behind it.
 *
 * The rounded corner is the pressed cover's shape at take-off and the page's at
 * the landing, and the clip is the layer's shape, so the corners travel with the
 * frame the stroke draws; a card with a different radius gets its own corners
 * back when the copy is removed, which is a corner rather than a picture.
 */
@Composable
internal fun SheetCoverFlight(
    url: String,
    origin: Rect,
    target: DetailCoverTarget,
    /**
     * The pressed cover's own corner radius in px, or null when its shape is not
     * a rounded rectangle. The copy starts at this corner and lands on the
     * page's, so the flight matches whatever corner the reader chose in Settings.
     */
    originCornerPx: Float? = null,
    /** The pressed cover's full shape; morphs to [DetailCoverTarget.shape]. */
    originShape: Shape? = null,
    /**
     * False while the copy is only warming its picture up.
     *
     * The copy is composed as soon as the page's poster is measured, because that
     * is the only way its `AsyncImage` has time to decode before the flight starts.
     * It is drawn at alpha zero until then, so a request that never lands is an
     * invisible one rather than a tinted rectangle sitting on the list.
     *
     * It is also false between the landing and a close: the copy stays composed so
     * the reverse flight has a decoded picture to start from, and is simply not
     * drawn while the page's own poster is.
     */
    visible: Boolean,
    /** The copy's picture is on screen; the flight may start. */
    onReady: () -> Unit,
    /** The copy has no picture to draw; the page keeps its own entrance. */
    onFailed: () -> Unit,
    progress: () -> Float,
    /**
     * The flight's shape, shared with the viewer's reveal. Chosen once per open
     * and kept for the close, so the poster returns along the same path it took
     * in instead of picking a new one mid-flight.
     */
    curve: CoverFlightCurve = CoverFlightCurve.Straight,
    /** Shadow/trail/edge/fold choices; previews pass their draft explicitly. */
    visuals: CoverFlightVisuals = CoverFlightVisuals.current
) {
    if (!target.filled || target.rect.width <= 0f || target.rect.height <= 0f) return
    val context = LocalContext.current
    // The copy asks for the picture at the size the card's own request resolved
    // to, not at the hero's. A plain `rememberAsyncImagePainter` has no layout size
    // resolver, so the copy used to decode the poster at its original size - a
    // different cache key from the card that was on screen a frame earlier, and a
    // decode that regularly outlived the copy's wait. The open then gave up and
    // cut to the page, which is why the flight "sometimes" ran. Asking for the
    // card's rectangle is a memory-cache hit, and the small upscale to the hero is
    // the flight anyway: the same picture, growing.
    val decodeWidth = origin.width.roundToInt().coerceAtLeast(1)
    val decodeHeight = origin.height.roundToInt().coerceAtLeast(1)

    Box(
        modifier = Modifier
            // The travelling rectangle, measured in the layout phase: the card's
            // on the first frame of an open, the page's poster at the far end, and
            // the rectangle between them on every frame after. The picture is
            // measured at that size, so `ContentScale.Crop` re-cuts it for the
            // shape the box has on this frame - see the KDoc for what the old
            // one-factor layer scale did to the hand-off.
            .coverTravelBounds(
                origin = origin,
                target = target.rect,
                progress = progress,
                curve = curve
            )
            // The wake sits between layout and the copy's layer: behind the artwork, in the same moving coordinates.
            .coverFlightTrail(
                origin = origin,
                target = target.rect,
                progress = progress,
                curve = curve,
                color = target.tint,
                startShape = originShape,
                startCornerPx = originCornerPx,
                targetShape = target.shape,
                enabled = visible,
                trailStrength = visuals.trailStrength
            )
            .graphicsLayer {
                alpha = if (visible) 1f else 0f
                val p = progress().coerceIn(0f, 1f)
                // The same curve the viewer uses: a brief lift and tilt at the
                // midpoint that vanishes at both ends, so the hand-off stays
                // pixel-exact while every open takes a slightly different path.
                val scale = curve.scaleAt(p)
                scaleX = scale
                scaleY = scale
                rotationX = curve.pitchAt(p)
                rotationY = curve.yawAt(p)
                rotationZ = curve.rotationAt(p)
                // A longer lens than the layer default keeps the 3D bank gentle instead of keystoning. Zero at both ends.
                cameraDistance = 16f * density
                // The shadow ends at the page's own elevation and starts at the
                // card's, so neither hand-off changes it; the extra lift in the
                // middle is what reads as carried rather than resized. Zero over
                // the card is correct - the card's artwork is flat, and the copy
                // is that artwork, not an object hovering above it. The ambient
                // tint matches the hero's poster shadow, so the halo belongs to
                // the title rather than being neutral black.
                shadowElevation =
                    target.elevation.toPx() * p + 6.dp.toPx() * sin(p * PI).toFloat() * visuals.shadowStrength
                ambientShadowColor = target.tint
                spotShadowColor = Color.Black
                val blur = coverFlightEdgeBlurPx(visuals.edgeBlur, p, density)
                renderEffect = if (blur > 0f) {
                    BlurEffect(blur, blur, TileMode.Clamp)
                } else {
                    null
                }
                // Every corner and every shape the app can give a poster morphs from the card to the hero here.
                shape = flightShape(originShape, originCornerPx, target.shape, p)
                clip = true
            }
            .background(target.tint)
            .coverFlightVisuals(progress = progress, visuals = visuals, bloomColor = target.tint)
            // The page's hairline, carried for the whole flight. The copy used to
            // land without one, so the hero's frame appeared a frame after the
            // poster did - a flash of the only edge the flight did not draw. It is
            // drawn at the travelling rectangle and the travelling corner now, and
            // faded in with the spring so the card's own edge is not framed by a
            // line it never drew.
            .drawWithContent {
                drawContent()
                if (target.borderWidth > 0.dp && target.borderColor.alpha > 0f) {
                    val p = progress().coerceIn(0f, 1f)
                    if (p > 0f) {
                        val shape = flightShape(originShape, originCornerPx, target.shape, p)
                        drawOutline(
                            outline = shape.createOutline(size, layoutDirection, this),
                            color = target.borderColor,
                            alpha = p,
                            style = Stroke(width = target.borderWidth.toPx())
                        )
                    }
                }
            }
            .testTag("detail_cover_flight")
    ) {
        if (url.isNotBlank()) {
            val painter = rememberAsyncImagePainter(
                model = remember(url, context, decodeWidth, decodeHeight) {
                    ImageRequest.Builder(context)
                        .data(url)
                        // The card's own decode size: see [decodeWidth]. Without
                        // this the request is full-resolution and misses the cache
                        // entry the card just filled.
                        .size(decodeWidth, decodeHeight)
                        // The flight is the transition; a crossfade here would
                        // arrive with a second, half-faded copy of the poster.
                        .crossfade(false)
                        .build()
                }
            )
            // The painter's state, observed from an effect rather than through
            // `AsyncImage`'s `onSuccess`/`onError`. Coil 2 invokes those during
            // composition, and both callbacks here write the flight's state - one
            // of them (`onStage`) is read by this very composition. Writing a
            // snapshot state that the same composition is reading is how a
            // callback turns into a recomposition loop, so the answer is taken
            // after the composition instead.
            val painterState = painter.state
            LaunchedEffect(painterState) {
                when (painterState) {
                    is AsyncImagePainter.State.Success -> onReady()
                    is AsyncImagePainter.State.Error -> onFailed()
                    else -> Unit
                }
            }
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().unseamedCover()
            )
        }
    }
}

/**
 * One page's flight: the list's rectangle, the page's poster, and the progress
 * between them.
 *
 * The page needs the same pieces in four places - the dialog's locals, the
 * close spring, the entrance modifier and the overlay - so they live in one
 * object. Passed around separately, one of them ends up wired to a different
 * flight than the others.
 */
internal class DetailCoverFlightState(
    /**
     * The press's rectangle, in **screen** pixels - see [screenOffset] for why this
     * one space and not the recording window's. Null when no press opened this page,
     * which is every deep link and notification.
     */
    private val screenOrigin: Rect?,
    private val target: DetailCoverTarget,
    private val progress: Animatable<Float, AnimationVector1D>,
    /**
     * The pressed cover's own corner radius in px, or null when its shape is not
     * a rounded rectangle. Carried to [SheetCoverFlight] so the copy takes off
     * with the corners the reader saw, whatever the Settings corner is.
     */
    private val originCornerPx: Float? = null,
    /** The pressed cover's full shape; see [DetailCoverFlight.Origin.shape]. */
    private val originShape: Shape? = null,
    /** This open's flight shape; see [CoverFlightCurve]. */
    private val curve: CoverFlightCurve = CoverFlightCurve.Straight
) {
    private val onStage = mutableStateOf(false)

    /**
     * [screenOrigin] moved into the page's own window, once that window is on screen.
     *
     * Converted after composition by [Overlay], from the dialog's own view: a
     * dialog's window is not placed on the display until it is attached, so reading
     * the window's own origin any earlier returns zero - and a flight starting from
     * the top-left corner is the same bug as one starting from the bottom of the
     * screen. Nothing draws from this until the copy is on stage, which happens after
     * the conversion, so the delay costs no frame.
     */
    private val startRect = mutableStateOf<Rect?>(null)

    // The dialog origin [startRect] was converted with, so a recomposition does not
    // rewrite an equal rectangle.
    private var anchoredAt: IntOffset? = null

    // Set when the page never measured a poster for this open - a text page, a
    // cover that failed to decode, or a hero that was more than the layout budget
    // late. There is no copy to land, so the page has to keep drawing its own
    // poster; [reveal] would otherwise hold it hidden for the page's whole life
    // and the flight's seam would be a missing picture instead of a smooth one.
    private val abandoned = mutableStateOf(false)

    // The copy has decoded its picture. The flight cannot start before this: the
    // copy is drawn at the page's poster size, and a page that faded in behind a
    // still-loading rectangle showed the tint sliding across the screen instead of
    // a poster.
    private val copyReady = mutableStateOf(false)

    // The copy on screen has a picture, as opposed to merely being composed. The
    // copy is put on stage the moment it is composed (so its request starts with
    // no flight attached), and the painter arrives empty; drawing it then would be
    // a tinted rectangle, and hiding the page's poster for it would be a hole.
    // This is the flag that keeps the two frames together: neither side is swapped
    // until the copy has something to show.
    private val painting = mutableStateOf(false)

    // The page's entrance may start immediately: there is no copy to wait for. See
    // `entranceGate`. Latched on purpose - it must never fall back to false when the
    // copy lands, or the entrance spring would be cancelled halfway and the page
    // would stay half-transparent for the rest of its life.
    private val entranceReleased = mutableStateOf(screenOrigin == null)

    // The copy is composed, invisibly, as soon as the page's poster is measured -
    // which is the only way its picture can decode before the flight starts. See
    // [SheetCoverFlight]'s `visible`.
    private val armed = mutableStateOf(false)

    // Set once the opening has handed the picture back to the page. It has to be
    // a latch rather than a read of [onStage]: the copy stays composed for the
    // reverse flight, and btttr's poster can answer after the landing. That answer
    // is a new [AsyncImagePainter.State.Success], so [onCopyReady] runs again. It
    // used to call [begin] and put the overlay back on stage, hiding the page's
    // poster while the overlay stayed at a fixed window rectangle - the page
    // scrolled underneath a cover that no longer belonged to it.
    // State rather than a plain field so Overlay can drop its pre-draw anchor
    // listener once the copy has landed; see Overlay.
    private val landed = mutableStateOf(false)

    // Set by the close before its reverse spring starts. A close can overtake the
    // opening spring (the dialog is interactive from its first frame), and when it
    // does the opening must not finish afterwards and hand the poster back to the
    // page: that would hide the copy in the middle of its flight home.
    private var closing = false

    /** No rectangle means nothing to fly, and the page keeps its own entrance. */
    val travels: Boolean get() = screenOrigin != null && !abandoned.value

    /** The page's poster place, or null when this open has no copy to land. */
    val pageTarget: DetailCoverTarget? get() = target.takeIf { travels }

    /** The progress spring, or null when this open has no flight to reverse. */
    val travel: Animatable<Float, AnimationVector1D>? get() = progress.takeIf { travels }

    /** True once the page may start its entrance; see [entranceReleased]. */
    val entranceGate: Boolean get() = entranceReleased.value

    /** Whether the copy has its picture; polled by the flight's launcher. */
    val copyIsReady: Boolean get() = copyReady.value

    /** Whether the close has already taken over the flight. */
    val isClosing: Boolean get() = closing

    /** Whether the copy should be composed at all, visible or not. */
    private val showable: Boolean
        get() = screenOrigin != null && armed.value && !abandoned.value

    /**
     * 1 while the page's own poster is the one on screen, 0 while the copy is.
     *
     * Read in the draw phase by the hero, so this changes no layout. It used to
     * follow the flight's progress, which hid the hero before the copy had a
     * picture (a slow decode showed the page background) and kept a ghost of the
     * poster after the close; tying it to [onStage] and [painting] makes the copy
     * the picture only once it can actually paint.
     */
    val reveal: () -> Float = { if (onStage.value && painting.value && !abandoned.value) 0f else 1f }

    /**
     * Puts the copy on stage before either side starts moving.
     *
     * Called on the open, and by [beginClose] before the page closes. The copy is
     * still composed and still holds its picture at that point - see [land] - so
     * this only flips which side draws, and the reverse flight starts on the very
     * frame the close does.
     */
    private fun stage() {
        if (screenOrigin != null && target.filled && copyReady.value && !abandoned.value) {
            onStage.value = true
        }
    }

    fun begin() {
        // The page's entrance and the copy's progress are released together by
        // the same effect. Releasing on the painter's Success instead started
        // the page a frame before the flight, which read as a one-frame hold at
        // the card before the poster moved.
        releaseEntrance()
        stage()
    }

    /** Stages the reverse flight, and keeps a late [land] from cancelling it. */
    fun beginClose() {
        closing = true
        stage()
    }

    /** Composes the copy invisibly so its picture can decode before anything moves. */
    fun arm() {
        if (screenOrigin != null && target.filled && !abandoned.value) armed.value = true
    }

    /**
     * Moves the press's rectangle into the page's window.
     *
     * Called by [Overlay], which is composed inside the page's dialog and reads
     * that dialog's own view. Without the conversion the copy flew toward a
     * rectangle expressed in the *card's* window, arriving from a corner of the
     * display instead of from the artwork under the finger in split screen.
     */
    fun anchor(windowOrigin: IntOffset) {
        val screen = screenOrigin ?: return
        // The overlay recomposes on its own state changes; re-anchoring to the same
        // window must not write `startRect` back every time and cause another pass.
        if (anchoredAt == windowOrigin && startRect.value != null) return
        anchoredAt = windowOrigin
        startRect.value = toWindowRect(screen, windowOrigin)
    }

    /**
     * Lets the page's entrance start — unless the close already owns the
     * page. Releasing into a closing sheet started the entrance spring
     * against the exit's, and the exit's scope (with `onDismissed`) was the
     * one that got cancelled; the entrance guard in `rememberSheetEntrance`
     * is the second half of the same fix, this is the first.
     */
    private fun releaseEntrance() {
        if (!closing) entranceReleased.value = true
    }

    /** The copy's picture is on screen: the flight may start. */
    fun onCopyReady() {
        if (screenOrigin == null || abandoned.value) return
        painting.value = true
        copyReady.value = true
        // A second Success is a replacement picture for the copy's reverse flight,
        // not another opening. Starting the opening again after [land] hides the
        // page's poster for an overlay that has nothing left to animate. A close
        // that started before the first picture still needs the copy on stage for
        // its reverse flight; the opening spring is owned by the caller, which
        // checks `isClosing` before starting it.
        if (!landed.value) stage()
    }

    /** The copy has no picture to draw: no flight, and the page opens normally. */
    fun onCopyFailed() {
        // A late failure from a painter that is still composed for the reverse
        // flight must not abandon the copy after the close or landing took over.
        if (closing || landed.value || abandoned.value) return
        abandoned.value = true
        onStage.value = false
        releaseEntrance()
    }

    /** Gives the page its poster back when there is no copy to stand in for it. */
    fun abandon() {
        // A timeout may fire after the reader already closed the page (or after
        // the copy landed). Dropping `travels` then removes the copy the reverse
        // flight needs, so only an open still waiting for its copy can abandon.
        if (closing || landed.value) return
        abandoned.value = true
        releaseEntrance()
    }

    /**
     * The copy, drawn above the page while it travels.
     *
     * It lives in the dialog's root Box rather than in the page, because the page
     * clips its content and would cut the copy off on the first half of the way
     * in. Composed as soon as [arm] is called - not when the flight starts - so
     * its picture has the whole wait to decode; [SheetCoverFlight]'s `visible`
     * keeps it off screen until then.
     */
    @Composable
    fun Overlay(url: String) {
        // This is the first composition inside the page's dialog, so `LocalView`
        // here is the dialog's view rather than the activity's. The effect runs
        // after composition, when that window has been placed on the display.
        // A split-screen or freeform window can move after that, so the anchor is
        // rechecked before each draw; `anchor` ignores an unchanged origin.
        val windowView = LocalView.current
        // Deep links have no origin to anchor, and once the copy has landed it stays
        // composed only for the reverse flight and no longer follows this window.
        // Attaching the pre-draw listener unconditionally kept a callback on every
        // frame of the dialog's life for both of those cases.
        val needsAnchor = screenOrigin != null && armed.value && !abandoned.value && !landed.value
        if (needsAnchor) {
            DisposableEffect(windowView) {
                val observer = windowView.viewTreeObserver
                val listener = ViewTreeObserver.OnPreDrawListener {
                    anchor(windowView.screenOffset())
                    true
                }
                observer.addOnPreDrawListener(listener)
                anchor(windowView.screenOffset())
                onDispose { observer.removeOnPreDrawListener(listener) }
            }
        }
        // Null until the page's window has been placed; see [anchor].
        val start = startRect.value ?: return
        if (!showable) return
        SheetCoverFlight(
            url = url,
            origin = start,
            target = target,
            originCornerPx = originCornerPx,
            originShape = originShape,
            visible = onStage.value && painting.value,
            onReady = ::onCopyReady,
            onFailed = ::onCopyFailed,
            progress = { progress.value },
            curve = curve
        )
    }

    /**
     * The copy has landed: the page draws the picture again.
     *
     * The copy stays composed, at alpha zero, and that is deliberate. v2.6.8 took it
     * out of the composition here - a second decoded poster plus an 18dp layer kept
     * alive for a session - and that was right about the decode: the copy was asking
     * Coil for the poster at its original size, a different cache key from the card
     * on screen a frame earlier. It now asks for the card's own rectangle (see
     * [SheetCoverFlight]), so the bitmap it holds is the card's cache entry, not a
     * second decode. Removing it then cost the close: [begin] had nothing to put
     * back, so the page hid its poster for a copy that no longer existed and the
     * sheet dismissed without a flight home. The layer is the price of a frame-perfect
     * reverse flight; the second bitmap is no longer part of it.
     *
     * A picture that arrives after this - btttr's answer for a URL the page resolved
     * while the flight ran - only updates what the close will fly. The [landed] latch
     * in [onCopyReady] is what keeps it from starting a second opening over a page
     * whose poster is already the authoritative one.
     */
    fun land() {
        if (closing) return
        landed.value = true
        onStage.value = false
    }
}

/**
 * Waits for [ready] on the frame clock, but only for [millis] of real time.
 *
 * This used to count frames, which quietly changed the budget with the display:
 * four frames is 67ms at 60Hz and 33ms at 120Hz, so a cold layout or decode that
 * missed the shorter window abandoned the flight - the page then cut in without
 * the poster moving, or popped the poster in at the end. The frame wait is kept
 * so the condition is checked after layout rather than busy-polling; the timeout
 * is what makes the budget independent of the panel.
 */
private suspend fun awaitFlightBudget(millis: Long, ready: () -> Boolean): Boolean =
    withTimeoutOrNull(millis) {
        while (!ready()) {
            withFrameNanos { }
        }
        true
    } ?: false

/**
 * Remembers this open's flight, and runs the copy in once the page has laid out.
 *
 * The hero reports its rectangle during layout, so the spring waits for it - a
 * bounded duration, because a page that never draws a poster (a text page, a
 * cover that fails to decode) must not keep the copy off stage forever.
 */
@Composable
internal fun rememberDetailCoverFlight(
    urls: List<String?>,
    flightKey: Any? = null
): DetailCoverFlightState {
    // Keyed on the title, not left unkeyed: the sheet's dialog slot survives a
    // relation hop (every neighbour state in the sheet is keyed on the shown
    // title for the same reason), so an unkeyed `remember` kept the first
    // title's consumed origin and progress for every title after it - the
    // flight either never ran again or flew from the previous title's press.
    // The key is the title rather than the urls because the page's own URL
    // resolves a frame or two later (AniList cover, then the chosen artwork);
    // keying on the urls would re-take on that resolution and could consume
    // an unrelated press's origin inside the recent window.
    // Taken in screen space; see `DetailCoverFlightState.anchor` for the conversion.
    val origin = remember(flightKey) { DetailCoverFlight.take(urls) }
    val target = remember(flightKey) { DetailCoverTarget() }
    // 1 is "landed": a page with no origin starts settled, so every reader below
    // sees the poster on its first frame instead of a hidden one.
    val progress = remember(flightKey) { Animatable(if (origin == null) 1f else 0f) }
    // One random curve per open, held for the close too. Remembered beside the
    // state (not regenerated by layout) so recomposition and the reverse spring
    // replay the same path instead of jittering.
    val curve = remember(flightKey) {
        if (origin == null) CoverFlightCurve.Straight else coverFlightCurveFor(MotionStudioRuntime.settings, Random.nextInt())
    }
    val state = remember(flightKey, origin) {
        DetailCoverFlightState(
            screenOrigin = origin?.rect,
            target = target,
            progress = progress,
            originCornerPx = origin?.cornerRadiusPx,
            originShape = origin?.shape,
            curve = curve
        )
    }
    LaunchedEffect(state) {
        if (origin == null) return@LaunchedEffect
        if (!awaitFlightBudget(TARGET_WAIT_MILLIS) { target.filled }) {
            state.abandon()
            return@LaunchedEffect
        }
        // The page's overlay anchors the press's rectangle into the dialog's own
        // window; see `DetailCoverFlightState.Overlay`. The copy is composed first
        // and given a moment to decode. Starting the flight on a request that has
        // not landed yet slid the page's tint across the screen for the whole
        // animation and then popped the poster in at the end - the one frame the
        // flight exists to avoid.
        state.arm()
        if (!awaitFlightBudget(COPY_WAIT_MILLIS) { state.copyIsReady }) {
            state.abandon()
            return@LaunchedEffect
        }
        // The dialog accepts a Back press before the copy has decoded. If the close
        // won that race, its reverse spring owns the progress now; starting the
        // opening here would cancel the exit and leave the page half-closed.
        if (state.isClosing) return@LaunchedEffect
        // Release the entrance and start the travel in the same effect so both
        // sides leave on the same frame.
        state.begin()
        progress.animateTo(1f, ExpressiveMotion.SettleSpatial, initialVelocity = 0f)
        state.land()
    }
    return state
}