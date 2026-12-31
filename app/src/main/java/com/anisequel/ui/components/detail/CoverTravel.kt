package com.anisequel.ui.components.detail

import android.graphics.PathMeasure as AndroidPathMeasure
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.anisequel.ui.components.expressive.ExpressiveShapes
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The shape of one cover's journey, shared by the title-page flight and the
 * full-screen viewer so every cover in the app travels the same way.
 *
 * The straight line between two posters reads as a resize, not as a cover being
 * carried: every open took the identical path regardless of where the card was.
 * A curve adds a small bow away from the straight line, a little drift, a brief
 * zoom and a slight tilt, all seeded per flight so successive opens differ -
 * while [offset] and [scaleAt]/[rotationAt] are exactly zero at both ends, so
 * the copy still takes off on the card and lands on the hero / viewer frame
 * without a single pixel of mismatch.
 *
 * All the fields are fractions of the smaller cover scale rather than pixels, so
 * the same curve works for a card flight across a window and a viewer flight
 * across the display. [Straight] is the identity: the pure rectangle interpolation
 * tests and the no-motion fallback still use it.
 */
internal data class CoverFlightCurve(
    /** Signed bow away from the straight line, as a fraction of the smaller cover width. */
    val side: Float,
    /** Signed horizontal sway, as a fraction of the smaller cover width. */
    val drift: Float,
    /** Signed vertical lift, as a fraction of the smaller cover width. */
    val lift: Float,
    /** Extra scale at the midpoint (1 + zoom), so the cover feels lifted. */
    val zoom: Float,
    /** In-plane tilt in degrees at the midpoint, alternating sign with the bow. */
    val tilt: Float,
    /**
     * Second-harmonic bow: an S-bend that peaks either side of the midpoint,
     * as a fraction of the smaller cover width. Zero at both ends and at the middle.
     */
    val swing: Float = 0f,
    /** Pitch about the horizontal axis in degrees; zero at both ends. */
    val pitch: Float = 0f,
    /** Yaw about the vertical axis in degrees; zero at both ends. */
    val yaw: Float = 0f
) {
    val isStraight: Boolean
        get() = side == 0f && drift == 0f && lift == 0f && zoom == 0f && tilt == 0f &&
            swing == 0f && pitch == 0f && yaw == 0f

    /**
     * The offset from the straight-line rectangle at [progress].
     *
     * `sin(PI * p)` is 0 at both ends and 1 at the midpoint, so the arc never
     * changes where the flight starts or lands. The bow is perpendicular to the
     * card-to-target vector, which makes the curve bend naturally aside instead of
     * always sliding the same way on screen.
     */
    fun offset(origin: Rect, target: Rect, progress: Float): Offset {
        val p = progress.coerceIn(0f, 1f)
        val arc = arcAt(p)
        val bend = swingAt(p)
        if (isStraight || (arc == 0f && bend == 0f)) return Offset.Zero
        val dx = target.center.x - origin.center.x
        val dy = target.center.y - origin.center.y
        val length = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
        val perpendicularX = -dy / length
        val perpendicularY = dx / length
        // The smaller cover, not the average: a full-screen viewer's frame can be
        // ten times the card the flight started on, and averaging them let a bow
        // measured in "cover widths" grow to tens of pixels on the way in - enough
        // to read as the artwork leaving its place rather than as a flourish.
        val cover = minOf(origin.width, target.width).coerceAtLeast(1f)
        val bow = cover * side
        val sway = cover * drift
        val rise = cover * lift
        val sBend = cover * swing
        val offset = Offset(
            x = (perpendicularX * bow + sway) * arc + perpendicularX * sBend * bend,
            y = (perpendicularY * bow + rise) * arc + perpendicularY * sBend * bend
        )
        // Keep the flourish inside a corridor around the straight line. The
        // individual terms can add up on a wide cover and carry the poster over
        // unrelated controls or off the edge of the display; clamping the vector
        // keeps every seed expressive without letting one wander across the screen.
        val limit = cover * MAX_OFFSET_FRACTION
        val distance = sqrt(offset.x * offset.x + offset.y * offset.y)
        return if (distance > limit && distance > 0f) {
            Offset(offset.x * limit / distance, offset.y * limit / distance)
        } else {
            offset
        }
    }

    fun scaleAt(progress: Float): Float = 1f + zoom * arcAt(progress)

    fun rotationAt(progress: Float): Float = tilt * arcAt(progress)

    fun pitchAt(progress: Float): Float = pitch * arcAt(progress)

    fun yawAt(progress: Float): Float = yaw * arcAt(progress)

    /**
     * `sin(PI * p)`, forced to exactly zero at both ends.
     *
     * The identity says sin(PI) is zero, but in floating point it is about
     * 1.2e-16; multiplied by the tilt that gave the landed copy a non-zero
     * rotation and a bow at the endpoint that the test rightly refused to call
     * exact. The ends are the hand-off to the real card/hero, so they must be
     * bit-for-bit the identity rather than merely close.
     */
    private fun arcAt(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p == 0f || p == 1f) return 0f
        return sin(PI * p).toFloat()
    }

    /**
     * The S-bend envelope, `sin(2 PI p)`, zero at 0, 0.5 and 1.
     *
     * Endpoints are again forced exact: the floating-point sine at 1 is not
     * zero, and an S-bend offset leaked into the landing frame would put the
     * copy a fraction of a pixel off the poster it is handing over to.
     */
    private fun swingAt(progress: Float): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p == 0f || p == 0.5f || p == 1f) return 0f
        return sin(2f * PI * p).toFloat()
    }

    companion object {
        val Straight = CoverFlightCurve(side = 0f, drift = 0f, lift = 0f, zoom = 0f, tilt = 0f)

        /**
         * One flight's variation, derived only from [seed].
         *
         * Kept small on purpose: a flight is a hand-off between two rectangles,
         * not a performer. The bow stays under a tenth of the smaller cover's
         * width, the S-bend under a thirtieth, and the 3D turns under a few
         * degrees, so even the largest variation still lands exactly on the
         * poster and reads as a flourish rather than a wobble. The amplitudes
         * used to be about twice this and were scaled by the average of the two
         * covers, which on a card opening into the full-screen viewer pushed the
         * artwork far enough off its path to look like it had jumped.
         *
         * The lift and 3D bank are a little stronger than the original pass so
         * the cover visibly floats and turns as it travels; the corridor cap is
         * what keeps that flourish from wandering across the page.
         */
        fun random(seed: Int): CoverFlightCurve {
            val random = Random(seed)
            val direction = if (random.nextBoolean()) 1f else -1f
            val side = direction * random.between(0.05f, 0.10f)
            val drift = random.signed(0.03f)
            val lift = random.signed(0.055f)
            val zoom = random.between(0.025f, 0.06f)
            val tilt = direction * random.between(0.8f, 2.6f)
            // Half the opens get an S-bend, so a run of opens alternates between
            // one broad arc and an arc that changes mind halfway.
            val swing = if (random.nextBoolean()) random.signed(0.03f) else 0f
            val pitch = random.signed(3f)
            val yaw = random.signed(4f)
            return CoverFlightCurve(side, drift, lift, zoom, tilt, swing, pitch, yaw)
        }

        /**
         * The furthest any curve may stray from the straight line, as a fraction
         * of the smaller cover's width. The bow, sway, lift and S-bend are built
         * from separate random amplitudes, so without this cap a wide cover could
         * combine all of them and the flight would cross the page's controls.
         * A tenth is deliberately tighter than the individual terms can sum to:
         * the corridor, not a lucky seed, is what keeps the cover on its path.
         */
        private const val MAX_OFFSET_FRACTION = 0.10f

        private fun Random.between(from: Float, to: Float): Float =
            from + nextFloat() * (to - from)

        private fun Random.signed(amplitude: Float): Float =
            (nextFloat() * 2f - 1f) * amplitude
    }
}

/**
 * The rectangle a travelling cover occupies at [progress]: the card's at 0, the
 * page's or the viewer's frame at 1, and the rectangle between them in between,
 * optionally bowed along [curve].
 *
 * A rectangle rather than a scale factor because the two ends are not the same
 * shape. A grid card can be square, a sequel card wide, the page's hero 2:3 and the
 * viewer's frame whatever the artwork is; a scale is a statement about the *size*
 * of a shape that is not changing, so any flight between two different shapes has
 * to either stretch the picture (one factor per axis) or land on a rectangle the
 * reader's finger was not on (one shared factor). The copy is measured at this
 * rectangle instead and cropped into it, which is exact at both ends and never
 * stretched in between.
 */
internal fun coverTravelRect(
    origin: Rect,
    target: Rect,
    progress: Float,
    curve: CoverFlightCurve = CoverFlightCurve.Straight
): Rect {
    val p = progress.coerceIn(0f, 1f)
    val offset = curve.offset(origin, target, p)
    return Rect(
        left = lerp(origin.left, target.left, p) + offset.x,
        top = lerp(origin.top, target.top, p) + offset.y,
        right = lerp(origin.right, target.right, p) + offset.x,
        bottom = lerp(origin.bottom, target.bottom, p) + offset.y
    )
}

/**
 * Lays its content out at [coverTravelRect] and places it there, every frame.
 *
 * The progress is read inside the layout block, so the copy is not recomposed (and
 * does not ask Coil for its painter again) for a whole spring - the same reason the
 * old layer transform read it in the draw block. [curve] is captured once with the
 * flight state, so the path itself adds no per-frame allocation beyond the offset.
 *
 * This is the one place the app animates a layout value on purpose, and it has to: a
 * layer scales the picture it was already given, so it cannot re-crop it, and
 * `ContentScale.Crop` only re-cuts the artwork for the shape it is being drawn into
 * when the box is *measured* at that shape. A layer scaling one fixed aspect carries
 * the crop it was composed with to both ends of the flight, which is what made a close
 * swap the page's crop for the card's in one frame. The cost is one relayout of one
 * image per frame, and the page is not in that subtree.
 *
 * The node still measures to the constraints it was given, and only the child moves
 * inside it. That is not cosmetic: a copy that reported the *travelling* size would be
 * placed by its parent a second time, so a parent that centres its children - the
 * viewer's root Box does - would pull the flight toward the middle of the screen on
 * the frames where the copy is small, instead of landing it on the card.
 */
internal fun Modifier.coverTravelBounds(
    origin: Rect,
    target: Rect,
    progress: () -> Float,
    curve: CoverFlightCurve = CoverFlightCurve.Straight
): Modifier = layout { measurable, constraints ->
    val rect = coverTravelRect(origin, target, progress(), curve)
    val width = rect.width.roundToInt().coerceAtLeast(1)
    val height = rect.height.roundToInt().coerceAtLeast(1)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    val nodeWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else width
    val nodeHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else height
    layout(nodeWidth, nodeHeight) {
        placeable.place(rect.left.roundToInt(), rect.top.roundToInt())
    }
}

/**
 * The corner radius a shape draws, in pixels, or null for a shape that is not a
 * rounded rectangle.
 *
 * The flight used to clip to the page's shape from its first frame, so a card
 * saved with the settings' 0dp corner took off with an 18dp corner and a 28dp
 * capsule took off with an 18dp one too: the copy was never quite the card it
 * came from. Reading the corner out of the shapes both ends already use is what
 * lets the copy start as the card and land as the hero without a second
 * per-corner setting to keep in sync.
 */
internal fun Shape.cornerRadiusPx(size: Size, density: Density): Float? = when (this) {
    is RoundedCornerShape -> topStart.toPx(size, density)
    is AbsoluteRoundedCornerShape -> topStart.toPx(size, density)
    else -> null
}

/**
 * The shape the copy draws on this frame: the card's shape at take-off, the
 * page's at the landing, and a morph between them in between.
 *
 * Rounded rectangles (including `CircleShape`, which is a percent-50 rounded
 * shape, and the per-corner shapes) take [ExpressiveShapes.morph], so every
 * corner - fixed, percent or px - is interpolated in its own units and the
 * radius is re-evaluated at the travelling size. That fixes the old flight:
 * it read only `topStart`, so a card with a different corner on the other
 * three edges snapped to the hero's shape on the first frame, and a circle
 * lost its roundness the moment it left the card.
 *
 * Any other shape pair - including `AbsoluteRoundedCornerShape`,
 * `CutCornerShape` and the Material polygon shapes - falls through to
 * [PathMorphShape]. A missing origin keeps the old fallback to the target so
 * an unknown caller still lands where it was always going to.
 */
internal fun flightShape(
    startShape: Shape?,
    startCornerPx: Float?,
    targetShape: Shape,
    progress: Float
): Shape {
    val p = progress.coerceIn(0f, 1f)
    val start = startShape ?: startCornerPx?.let { RoundedCornerShape(it) } ?: return targetShape
    if (p == 0f) return start
    if (p == 1f) return targetShape
    val fromRounded = start.roundedOrNull()
    val toRounded = targetShape.roundedOrNull()
    if (fromRounded != null && toRounded != null) {
        return ExpressiveShapes.morph(fromRounded, toRounded, p)
    }
    return PathMorphShape(start, targetShape, p)
}

/**
 * The rounded shape behind [Shape], or a square stand-in for [RectangleShape].
 *
 * The viewer's landing frame is a square `RectangleShape`; treating it as a
 * zero-corner rounded rectangle lets the same morph run all the way to square
 * instead of falling into the path sampler for the most common flight in the
 * app.
 */
private fun Shape.roundedOrNull(): RoundedCornerShape? = when {
    this is RoundedCornerShape -> this
    this === RectangleShape -> RoundedCornerShape(0f)
    else -> null
}

/**
 * Morphs two arbitrary shape outlines by sampling both paths at the same
 * points and interpolating those points.
 *
 * The app's cover shapes are rounded rectangles today, which have an exact
 * cheap morph. The fallback exists so a decorative Material polygon shape or
 * a cut corner used as a press origin still leaves the card as the shape the
 * reader saw, instead of the old snap to the target on frame one. Both shapes
 * are sampled with the same contour count, winding direction and start index
 * so the intermediate outline cannot fold through itself.
 */
private class PathMorphShape(
    private val from: Shape,
    private val to: Shape,
    private val progress: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val fromOutline = from.createOutline(size, layoutDirection, density)
        val toOutline = to.createOutline(size, layoutDirection, density)
        val startContours = fromOutline.sampledContours()
        val endContours = toOutline.sampledContours()
        if (startContours.isEmpty() || startContours.size != endContours.size) {
            return toOutline
        }
        val blended = Path()
        for (index in startContours.indices) {
            val first = startContours[index]
            val second = endContours[index].alignedTo(first)
            val t = progress
            blended.moveTo(lerp(first[0].x, second[0].x, t), lerp(first[0].y, second[0].y, t))
            for (point in 1 until first.size) {
                blended.lineTo(lerp(first[point].x, second[point].x, t), lerp(first[point].y, second[point].y, t))
            }
            blended.close()
        }
        return Outline.Generic(blended)
    }
}

private const val CONTOUR_SAMPLES = 64

/** Samples every contour of an outline at [CONTOUR_SAMPLES] equally spaced points. */
private fun Outline.sampledContours(): List<List<Offset>> {
    val path = when (this) {
        is Outline.Rectangle -> Path().apply { addRect(rect) }
        is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
        is Outline.Generic -> path
    }
    // Compose's PathMeasure stops at the first contour and does not expose
    // Android's nextContour(), so read the backing Android path to sample
    // every contour of a multi-contour outline.
    val measure = AndroidPathMeasure()
    measure.setPath(path.asAndroidPath(), false)
    val contours = mutableListOf<List<Offset>>()
    val position = FloatArray(2)
    do {
        val length = measure.length
        if (length > 0f) {
            contours += List(CONTOUR_SAMPLES) { index ->
                measure.getPosTan(length * index / CONTOUR_SAMPLES, position, null)
                Offset(position[0], position[1])
            }
        }
    } while (measure.nextContour())
    return contours
}

/**
 * Rotates a contour's sample ring to the index nearest the reference's start,
 * reversing winding when the two paths were authored in opposite directions.
 */
private fun List<Offset>.alignedTo(reference: List<Offset>): List<Offset> {
    val sameWinding = if (signedArea() * reference.signedArea() < 0f) reversed() else this
    val count = sameWinding.size
    var bestShift = 0
    var bestCost = Float.MAX_VALUE
    for (shift in 0 until count) {
        var cost = 0f
        for (index in 0 until count) {
            val candidate = sameWinding[(index + shift) % count]
            val target = reference[index]
            val dx = candidate.x - target.x
            val dy = candidate.y - target.y
            cost += dx * dx + dy * dy
            if (cost >= bestCost) break
        }
        if (cost < bestCost) {
            bestCost = cost
            bestShift = shift
        }
    }
    if (bestShift == 0) return sameWinding
    return List(count) { index -> sameWinding[(index + bestShift) % count] }
}

private fun List<Offset>.signedArea(): Float {
    var sum = 0f
    for (index in indices) {
        val next = this[(index + 1) % size]
        val current = this[index]
        sum += current.x * next.y - next.x * current.y
    }
    return sum
}

/**
 * The page's poster shadow, shared with the copy so the hand-off at the landing
 * does not change it. The two heroes used to spell the same 18dp literal twice;
 * a copy carrying a different number by accident is invisible in review and
 * visible on every open.
 */
internal val HERO_POSTER_ELEVATION = 18.dp

/**
 * The page's poster hairline width, shared with the copy for the same reason as
 * [HERO_POSTER_ELEVATION]: the landing used to hide the page's poster and show a
 * copy with no frame, so the frame re-appeared on the frame after the flight
 * ended. Both heroes draw one dp; both record it so the copy cannot drift.
 */
internal val HERO_POSTER_BORDER_WIDTH = 1.dp
