package com.anisequel.ui.components.detail

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The poster-coloured wake behind a cover in flight.
 *
 * A flight used to be a single rectangle crossing the screen with nothing to
 * say where it had been. The wake draws a handful of poster-coloured
 * silhouettes at the positions just behind the copy, in the same curve and
 * morphing between the same shapes, so the cover reads as an object being
 * lifted through the page rather than a screenshot being resized. It is drawn
 * behind the copy (the modifier sits outside the flight's layer) and before
 * the opaque artwork, so it never washes the poster out.
 *
 * Every sample is a pure function of progress, and the envelope is exactly
 * zero at both ends: the wake can never leave a ghost over the card at
 * take-off or over the hero/pager frame after landing, including the instant
 * `MotionStyle.INSTANT` snap where a frame can jump straight from 0 to 1.
 */
private const val TRAIL_SAMPLES = 8
private const val TRAIL_STEP = 0.026f
private const val TRAIL_MAX_ALPHA = 0.28f

/** How visible the wake is at [progress]; zero at both ends of the flight. */
internal fun coverFlightTrailEnvelope(progress: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    if (p == 0f || p == 1f) return 0f
    return sin(PI * p).toFloat().coerceIn(0f, 1f)
}

/**
 * Where a trailing sample sits, in progress space, when the copy is moving
 * with [direction] (+1 = toward the target, -1 = back toward the card).
 *
 * Subtracting the lag in the direction of travel draws the wake *behind* the
 * copy on both the open and the close. Without the direction, closing would
 * draw its wake ahead of the poster, over the card it has not reached yet.
 */
internal fun coverFlightTrailProgress(
    progress: Float,
    direction: Float,
    lag: Float
): Float = (progress - (if (direction < 0f) -1f else 1f) * lag).coerceIn(0f, 1f)

/**
 * Draws the wake at [targetShape] for a copy travelling from [origin] to
 * [target] along [curve].
 *
 * [color] is the poster's cover colour (the same tint used behind the artwork
 * and for the hero's ambient shadow), so the wake belongs to the title rather
 * than being a generic black smear. [enabled] mirrors the copy's visibility:
 * while the copy is only warming its picture up, no wake is drawn.
 */
internal fun Modifier.coverFlightTrail(
    origin: Rect,
    target: Rect,
    progress: () -> Float,
    curve: CoverFlightCurve,
    color: Color,
    startShape: Shape? = null,
    startCornerPx: Float? = null,
    targetShape: Shape = RectangleShape,
    enabled: Boolean = true,
    trailStrength: Float = 1f
): Modifier = composed {
    val state = remember(origin, target) { CoverFlightTrailState() }
    drawBehind {
        val strengthScale = trailStrength.coerceIn(0f, 1f)
        if (!enabled || color.alpha <= 0f || strengthScale <= 0f) return@drawBehind
        val p = progress().coerceIn(0f, 1f)
        val envelope = coverFlightTrailEnvelope(p)
        if (envelope <= 0f) return@drawBehind
        val direction = state.directionFor(p)
        val current = coverTravelRect(origin, target, p, curve)
        for (index in TRAIL_SAMPLES downTo 1) {
            val sample = coverFlightTrailProgress(p, direction, TRAIL_STEP * index)
            val strength = 1f - (index - 1f) / TRAIL_SAMPLES.toFloat()
            val alpha = color.alpha * envelope * TRAIL_MAX_ALPHA * strength * strength * strengthScale
            if (alpha <= 0.001f) continue
            val rect = coverTravelRect(origin, target, sample, curve)
            val width = rect.width.roundToInt().coerceAtLeast(1).toFloat()
            val height = rect.height.roundToInt().coerceAtLeast(1).toFloat()
            val shape = flightShape(startShape, startCornerPx, targetShape, sample)
            val outline = shape.createOutline(Size(width, height), layoutDirection, this)
            translate(left = rect.left - current.left, top = rect.top - current.top) {
                drawOutline(outline = outline, color = color, alpha = alpha)
            }
        }
    }
}

/**
 * Remembers which way the copy was last moving, so a decreasing progress is
 * recognised as the close rather than as a pause. Plain fields, not snapshot
 * state: this is read and written in the draw phase and must not invalidate a
 * composition frame.
 */
private class CoverFlightTrailState {
    private var lastProgress = Float.NaN
    private var direction = 1f

    fun directionFor(progress: Float): Float {
        if (lastProgress.isFinite()) {
            val delta = progress - lastProgress
            if (abs(delta) > 0.0001f) direction = if (delta > 0f) 1f else -1f
        }
        lastProgress = progress
        return direction
    }
}
