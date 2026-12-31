package com.anisequel.ui.components.detail

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.CoverFlightPreset
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.ui.components.expressive.MotionStudioRuntime
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * The visual-smoothness half of Motion studio's cover flight.
 *
 * The curve controls where the cover goes; these control how the copy looks on
 * the way there. Kept together so the real flights (card -> hero, viewer reveal)
 * and the Motion studio preview read the same five numbers from one value rather
 * than each growing its own shadow/trail/edge math.
 */
internal data class CoverFlightVisuals(
    /** Multiplier on the carried shadow during the flight; 1 is the shipped lift. */
    val shadowStrength: Float = 1f,
    /** Multiplier on the poster-coloured wake behind the copy; 0 hides it. */
    val trailStrength: Float = 1f,
    /** Softness at the edges of the moving copy, 0..1 of the maximum blur radius. */
    val edgeBlur: Float = 0f,
    /** Warm glow at the corners of the moving copy, 0..1. */
    val cornerBloom: Float = 0f,
    /** Fold/crease shading depth for the Paper closing look, 0..1. */
    val foldDepth: Float = 0f
) {
    fun normalized(): CoverFlightVisuals = copy(
        shadowStrength = shadowStrength.coerceIn(0f, 1f),
        trailStrength = trailStrength.coerceIn(0f, 1f),
        edgeBlur = edgeBlur.coerceIn(0f, 1f),
        cornerBloom = cornerBloom.coerceIn(0f, 1f),
        foldDepth = foldDepth.coerceIn(0f, 1f)
    )

    companion object {
        val Default = CoverFlightVisuals()

        /** Reads the committed value; previews pass their draft explicitly instead. */
        val current: CoverFlightVisuals
            get() = from(MotionStudioRuntime.settings)

        fun from(settings: MotionStudioSettings): CoverFlightVisuals = CoverFlightVisuals(
            shadowStrength = settings.shadowStrength,
            trailStrength = settings.trailStrength,
            edgeBlur = settings.edgeBlur,
            cornerBloom = settings.cornerBloom,
            foldDepth = settings.foldDepth
        ).normalized()
    }
}

/**
 * The curve each named preset installs before variation is applied.
 *
 * "Paper closing" is a path, not a UI instruction: a shallow side bow with a
 * much larger pitch/yaw so the poster tips like a sheet being folded shut, and
 * the editor also turns on fold shading for it. "Straight" is the identity.
 */
internal fun CoverFlightPreset.baseCurve(): CoverFlightCurve = when (this) {
    CoverFlightPreset.ARC -> CoverFlightCurve(
        side = 0.07f, drift = 0.01f, lift = 0.015f, zoom = 0.03f,
        tilt = 1.5f, swing = 0f, pitch = 1.5f, yaw = 2f
    )
    CoverFlightPreset.S_BEND -> CoverFlightCurve(
        side = 0.04f, drift = 0.008f, lift = 0.012f, zoom = 0.03f,
        tilt = 1.2f, swing = 0.032f, pitch = 1.5f, yaw = 2.2f
    )
    CoverFlightPreset.STRAIGHT -> CoverFlightCurve.Straight
    CoverFlightPreset.FLOATY -> CoverFlightCurve(
        side = 0.045f, drift = 0.012f, lift = 0.04f, zoom = 0.05f,
        tilt = 1f, swing = 0.012f, pitch = 1f, yaw = 1.5f
    )
    CoverFlightPreset.SPRINGY -> CoverFlightCurve(
        side = 0.09f, drift = 0.018f, lift = 0.025f, zoom = 0.04f,
        tilt = 2.8f, swing = 0.034f, pitch = 3f, yaw = 4f
    )
    CoverFlightPreset.PAPER_CLOSING -> CoverFlightCurve(
        side = 0.025f, drift = 0.006f, lift = 0.02f, zoom = 0.02f,
        tilt = 2f, swing = 0.018f, pitch = 9f, yaw = 6f
    )
    CoverFlightPreset.CUSTOM -> CoverFlightCurve.Straight
}

/**
 * Chooses [preset] and copies its numbers into the editable fields.
 *
 * Variation is kept because it is a separate axis from shape: a reader who
 * turned variation to zero for repeatable opens should not get randomness back
 * by picking another path. [CoverFlightPreset.CUSTOM] only changes the chip.
 */
internal fun CoverFlightPreset.applyTo(settings: MotionStudioSettings): MotionStudioSettings {
    if (this == CoverFlightPreset.CUSTOM) return settings.copy(coverPreset = CoverFlightPreset.CUSTOM)
    val curve = baseCurve()
    return settings.copy(
        coverPreset = this,
        side = curve.side,
        drift = curve.drift,
        lift = curve.lift,
        zoom = curve.zoom,
        tilt = curve.tilt,
        swing = curve.swing,
        pitch = curve.pitch,
        yaw = curve.yaw,
        foldDepth = if (this == CoverFlightPreset.PAPER_CLOSING) 0.85f else 0f
    ).normalized()
}

/**
 * The actual flight curve for one open: the stored numbers plus per-open
 * variation derived only from [seed].
 *
 * Endpoint exactness does not depend on the numbers: [CoverFlightCurve] zeroes
 * its arc and S-bend envelopes at both ends, so every preset and every seed still
 * takes off and lands on the exact rectangle. Straight ignores variation so that
 * choosing it is a promise of a straight line.
 */
internal fun coverFlightCurveFor(
    settings: MotionStudioSettings,
    seed: Int
): CoverFlightCurve {
    if (settings.coverPreset == CoverFlightPreset.STRAIGHT) return CoverFlightCurve.Straight
    val variation = settings.variation.coerceIn(0f, 1f)
    if (variation <= 0f) {
        return CoverFlightCurve(
            side = settings.side,
            drift = settings.drift,
            lift = settings.lift,
            zoom = settings.zoom,
            tilt = settings.tilt,
            swing = settings.swing,
            pitch = settings.pitch,
            yaw = settings.yaw
        )
    }
    val random = Random(seed)
    val direction = if (random.nextBoolean()) 1f else -1f
    return CoverFlightCurve(
        side = (settings.side + direction * random.between(0f, 0.03f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_SIDE, MotionStudioSettings.MAX_SIDE),
        drift = (settings.drift + random.signed(0.012f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_DRIFT, MotionStudioSettings.MAX_DRIFT),
        lift = (settings.lift + random.signed(0.02f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_LIFT, MotionStudioSettings.MAX_LIFT),
        zoom = (settings.zoom + random.between(0f, 0.02f) * variation)
            .coerceIn(0f, MotionStudioSettings.MAX_ZOOM),
        tilt = (settings.tilt + direction * random.between(0f, 1.5f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_TILT, MotionStudioSettings.MAX_TILT),
        swing = (settings.swing + random.signed(0.02f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_SWING, MotionStudioSettings.MAX_SWING),
        pitch = (settings.pitch + random.signed(1.5f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_PITCH, MotionStudioSettings.MAX_PITCH),
        yaw = (settings.yaw + random.signed(2f) * variation)
            .coerceIn(-MotionStudioSettings.MAX_YAW, MotionStudioSettings.MAX_YAW)
    )
}

private fun Random.between(from: Float, to: Float): Float =
    from + nextFloat() * (to - from)

private fun Random.signed(amplitude: Float): Float =
    (nextFloat() * 2f - 1f) * amplitude

/**
 * Edge blur radius in pixels for a moving copy: zero at both ends so the hand-off
 * to the card/hero/pager stays pixel-exact, and scaled by [edgeBlur].
 */
internal fun coverFlightEdgeBlurPx(edgeBlur: Float, progress: Float, density: Float): Float {
    val strength = edgeBlur.coerceIn(0f, 1f)
    if (strength <= 0f) return 0f
    val p = progress.coerceIn(0f, 1f)
    if (p == 0f || p == 1f) return 0f
    return 6f * density * strength * sin(PI * p).toFloat()
}

/**
 * Draws the Paper closing fold shading and corner bloom on top of the artwork.
 *
 * Applied inside the copy's clipped layer so both effects travel with the
 * rectangle and shape, and used by the real flights and the live preview alike.
 */
internal fun Modifier.coverFlightVisuals(
    progress: () -> Float,
    visuals: CoverFlightVisuals,
    bloomColor: Color = Color.White
): Modifier = drawWithContent {
    drawContent()
    val p = progress().coerceIn(0f, 1f)
    if (p == 0f || p == 1f) return@drawWithContent
    val envelope = sin(PI * p).toFloat().coerceIn(0f, 1f)
    if (envelope <= 0f) return@drawWithContent
    // A soft specular sweep crosses the cover once while it is in the air. It is
    // drawn here rather than in one flight so the card, hero hand-off, viewer and
    // studio preview all catch the same light; zero at both ends keeps the
    // hand-off pixel-identical.
    val sweepCenter = size.width * (-0.35f + 1.7f * p)
    val sweepHalf = size.width * 0.32f
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color.White.copy(alpha = 0.10f * envelope),
                Color.Transparent
            ),
            start = Offset(sweepCenter - sweepHalf, 0f),
            end = Offset(sweepCenter + sweepHalf, size.height * 0.55f)
        )
    )
    if (visuals.foldDepth > 0f) {
        val strength = visuals.foldDepth * envelope
        val creaseStart = Offset(size.width * 0.62f, 0f)
        val creaseEnd = Offset(size.width, size.height * 0.72f)
        val fold = Path().apply {
            moveTo(creaseStart.x, creaseStart.y)
            lineTo(size.width, 0f)
            lineTo(creaseEnd.x, creaseEnd.y)
            close()
        }
        drawPath(
            path = fold,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.30f * strength),
                    Color.Black.copy(alpha = 0.04f * strength)
                ),
                start = creaseStart,
                end = creaseEnd
            )
        )
        drawLine(
            color = Color.White.copy(alpha = 0.32f * strength),
            start = creaseStart,
            end = creaseEnd,
            strokeWidth = 1.5.dp.toPx()
        )
    }
    if (visuals.cornerBloom > 0f) {
        val strength = visuals.cornerBloom * envelope
        val radius = size.minDimension * 0.65f
        val glow = bloomColor.copy(alpha = 0.42f * strength)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(glow, Color.Transparent),
                center = Offset(0f, 0f),
                radius = radius
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(glow.copy(alpha = glow.alpha * 0.7f), Color.Transparent),
                center = Offset(size.width, size.height),
                radius = radius * 0.85f
            )
        )
    }
}
