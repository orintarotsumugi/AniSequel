package com.anisequel.ui.components.seasonal

import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.seasonal.DEFAULT_SEASONAL_FRAME_HZ
import com.anisequel.domain.seasonal.DEFAULT_SEASONAL_PILE_DEPTH
import com.anisequel.domain.seasonal.DEFAULT_SEASONAL_WIND_STRENGTH
import com.anisequel.domain.seasonal.MAX_SEASONAL_FRAME_HZ
import com.anisequel.domain.seasonal.MAX_SEASONAL_PILE_DP
import com.anisequel.domain.seasonal.SeasonalEffect
import com.anisequel.domain.seasonal.SeasonalParticle
import com.anisequel.domain.seasonal.SeasonalPile
import com.anisequel.domain.seasonal.SeasonalQualityTier
import com.anisequel.domain.seasonal.isWinterSnow
import com.anisequel.domain.seasonal.particleSizeDp
import com.anisequel.domain.seasonal.particleSpeedScale
import com.anisequel.domain.seasonal.pileDepthScale
import com.anisequel.domain.seasonal.seasonalParticles
import com.anisequel.domain.seasonal.windStrengthScale
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberIsResumed
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The seed every layer shares, so the sky is the same on every launch. */
private const val SEASONAL_SEED = 20261103

private const val TAU = 6.2831855f

/** One cycle of travel is slightly taller than the screen, so nothing pops. */
private const val TRAVEL_FACTOR = 1.22f
private const val TRAVEL_MARGIN = 0.11f

/** The band inside each screen edge over which a shape fades in or out. */
private const val EDGE_FADE = 0.08f

/** Below this a flake is a rounding error on the background, not a drawn shape. */
private const val MIN_VISIBLE_ALPHA = 0.01f

/** The horizontal reach of a touch on the drift, as a fraction of screen width. */
private const val SCATTER_RADIUS = 0.16f

/** A touch this far above the crest still counts as touching the drift. */
private const val SCATTER_TOUCH_MARGIN = 0.045f

/** How many times faster than the sway a shape rolls over: one roll is two sways. */
private const val TUMBLE_RATE = 1.4f

/** The narrowest a turning shape is ever drawn, as a fraction of its own width. */
private const val MIN_FACE_RATIO = 0.24f

/** How much of its light a shape keeps once it has turned onto its back. */
private const val UNDER_FACE_LIGHT = 0.78f

/**
 * The frame budget used only when a caller does not pass its own [frameHz].
 *
 * Callers pass the resolved rate, so this is not a cap: Auto on a 120 Hz screen
 * passes 120, and the loop's floor is `MAX_SEASONAL_FRAME_HZ`, not this number.
 */
private const val FRAME_SECONDS = 1f / DEFAULT_SEASONAL_FRAME_HZ

/**
 * A step longer than this is a stall, not a frame - after a pause the clock jumps
 * by the length of the pause and every particle teleports.
 */
private const val MAX_STEP_SECONDS = 0.1f

/**
 * Tolerance for a vsync timestamp that lands a nanosecond under the budget.
 *
 * Android reports a 60Hz frame as 16,666,666ns while `1f / 60f` is 16.6666675ms.
 * Comparing those two floats exactly made every other frame "too early" and the
 * sky stepped at 30Hz on a 60Hz screen; 120, 144 and 240 lost every other frame
 * for the same reason. A microsecond is far below one frame and still covers the
 * timestamp's own rounding.
 */
private const val STEP_EPSILON_SECONDS = 1e-6f

/** How much of the layer's width a full gust from one side can displace a shape. */
private const val GUST_WIDTH = 0.14f

/** How much of the layer's height a full vertical gust can displace a shape. */
private const val GUST_HEIGHT = 0.055f

/** How far outside each side edge a wrapped particle travels while invisible. */
private const val HORIZONTAL_MARGIN = 0.12f

/** The travelling ripple a side gust adds, so the sky bends as a field, not one slab. */
private const val WIND_WAVE_WIDTH = 0.026f
private const val WIND_WAVE_HEIGHT = 0.014f

/** One radian turn as a fraction, for rotation without dividing by tau twice. */
private const val INV_TAU = 1f / TAU

/**
 * The seasonal overlay's drawing surface.
 *
 * ## Why the clock is a draw-phase read
 *
 * Every particle's position is computed from one `Float` - seconds since the
 * layer started - and that value is read only inside the `Canvas` draw lambda.
 * A snapshot read in the draw phase invalidates the draw, not the composition, so
 * sixty frames a second cost sixty repaints of one layer and zero recompositions
 * of the page underneath. Reading it in the composable body instead would
 * recompose the entire feature tree behind the overlay on every frame.
 *
 * ## Why it stops
 *
 * Three gates. [rememberIsResumed] is false while the Activity is paused or
 * covered, so the loop does not keep drawing (or waking the display) behind
 * another app. The layer's window bounds stop a Settings preview that has
 * scrolled out of the page, and [MotionStyle.INSTANT] is the reader asking the
 * app to stop animating - the clock freezes and the particles hold exactly where
 * they are, which is a still picture rather than a feature that ignores the
 * setting.
 *
 * ## Why there is no pointer input anywhere in this file
 *
 * The overlay sits above every page. A single `clickable`, `pointerInput` or
 * gesture detector here would eat the first tap everywhere in the app. A `Canvas`
 * with only a draw block cannot consume a touch, and that is the whole contract -
 * it is pinned by a test. The gestures that *do* move this sky are observed by
 * [rememberSeasonalAmbientModifier] on the app's root, where a parent observer can
 * see them without competing with the page.
 *
 * ## What 1.8.1 added
 *
 * Three things that all read the same clock:
 *
 * - **Variants.** Each particle carries a [SeasonalParticle.variant], so a sky is
 *   a mix of three snowflakes or three oak leaves rather than one stamp.
 * - **Settling.** When [settle] is on and the shape can land, each cycle that
 *   wraps at the bottom deposits mass into a [SeasonalPile]. The drift is drawn
 *   from the same shape code, so the things lying on it are the things falling.
 * - **Forces.** A gust from scrolling shifts and tilts the sky, and a tap sends a
 *   radial pulse out from the finger. Both are gated by [reactToWind], because a
 *   reader who turned interaction off should not be able to shake the decoration.
 */
@Composable
fun SeasonalParticleLayer(
    effect: SeasonalEffect,
    density: Float,
    sizeScale: Float = 1f,
    speedScale: Float = 1f,
    settle: Boolean = false,
    pileDepth: Float = DEFAULT_SEASONAL_PILE_DEPTH,
    reactToWind: Boolean = false,
    windStrength: Float = DEFAULT_SEASONAL_WIND_STRENGTH,
    quality: SeasonalQualityTier = SeasonalQualityTier.HIGH,
    /**
     * How often the clock may step, in Hz, already resolved against this phone's
     * screen and the reader's cap.
     *
     * A parameter rather than something the layer reads from [quality] because the
     * two answer different questions: the tier decides how much is drawn and the
     * reader decides how often it moves. A 120 Hz sky on a 60 Hz panel is not a
     * faster sky, it is a loop that never lands the frames it asked for, so the
     * caller resolves the pair and this draws at whatever the answer was.
     */
    frameHz: Int = DEFAULT_SEASONAL_FRAME_HZ,
    /**
     * Whether a tap draws its ripple in this layer.
     *
     * True for the overlay, false for the Settings preview: the tap position is
     * normalised against the whole screen, and drawing that ring inside a card in
     * the middle of a scrolling page puts it somewhere the reader did not touch.
     */
    showTapRipple: Boolean = true,
    modifier: Modifier = Modifier,
    seed: Int = SEASONAL_SEED
) {
    val resumed = rememberIsResumed()
    // A Settings preview scrolls out of the page while its composition stays
    // alive. Without this the Canvas keeps asking the frame loop for work and
    // redrawing a card nobody can see, which is most of the point of the effect
    // being cheap at rest. The overlay is always on screen, so this is true there.
    // The modifier is a helper rather than an inline callback so this composable's
    // cyclomatic count stays a description of the layer, not of window maths.
    val hostView = LocalView.current
    var onScreen by remember { mutableStateOf(true) }
    val animating = resumed && onScreen && ExpressiveMotion.speed != MotionStyle.INSTANT

    // Regenerated only when the shape, the count or the tier changes, and never on
    // a frame. The seed is fixed, so raising the density adds flakes instead of
    // re-rolling the ones already on screen. The tier goes into the generator
    // rather than truncating afterwards: a low-end sky used to build sixty-four
    // particles and draw eighteen of them.
    val particles = remember(effect, density, seed, quality) {
        seasonalParticles(effect = effect, density = density, seed = seed, quality = quality)
    }
    val baseDp = remember(sizeScale) { particleSizeDp(sizeScale) }
    // Pixel sizes are resolved here rather than inside the draw lambda: density is
    // constant for a configuration, and converting dp on every frame was pure work
    // repeated sixty times a second.
    val localDensity = LocalDensity.current
    val basePx = remember(baseDp, localDensity) { with(localDensity) { baseDp.dp.toPx() } }
    // One palette lookup per effect, not one branch and modulo per particle per
    // frame. The shape code keeps the per-variant default for the pile and the
    // Settings glyph; the sky passes the resolved one in.
    val palettes = remember(effect) {
        particlePalettes(effect)
    }
    // Resolve each particle's palette once per sky instead of a `when` and modulo
    // inside the draw loop sixty times a second.
    val skyPalettes = remember(effect, particles) {
        particles.map { paletteAt(palettes, it.variant) }
    }
    val speed = remember(speedScale) { particleSpeedScale(speedScale) }
    val depth = remember(pileDepth) { pileDepthScale(pileDepth) }
    val strongWind = remember(windStrength) { windStrengthScale(windStrength) }
    val pileMaxHeightPx = remember(depth, localDensity) {
        with(localDensity) { (MAX_SEASONAL_PILE_DP * depth).dp.toPx() }
    }
    // One reusable sample instead of a fresh object on every frame in both the
    // settling loop and the draw callback.
    val windSample = remember { WindSample() }

    var clock by remember { mutableFloatStateOf(0f) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    // Switching the wind must clear the gust it was carrying, in both
    // directions. The ambient observers keep running (they have to, or the next
    // gesture after switching it back on would not be seen), so without this the
    // sky would snap to a stale lean the moment the switch returned.
    LaunchedEffect(reactToWind) {
        SeasonalWind.reset()
    }

    // The drift is keyed on the shape and the seed - deliberately not on the
    // depth slider or the window size. Depth is a drawing multiplier on a
    // normalised field, and the field is normalised so a rotation or a keyboard
    // resize has no reason to throw away what has already piled up.
    val pile = remember(effect, settle, seed) {
        seasonalPileFor(effect = effect, settle = settle, seed = seed)
    }
    val scatter = remember(effect, settle, seed) {
        // Start at the current tap count so an old tap from before this layer existed
        // cannot carve the fresh drift.
        PileScatter().also { it.lastTapSerial = SeasonalWind.tapSerial }
    }

    LaunchedEffect(
        animating, effect, density, speed, settle, reactToWind, windStrength, viewport,
        frameHz, seed
    ) {
        if (!animating) return@LaunchedEffect
        seasonalClock(1f / frameHz) { step, frameNanos ->
            val previous = clock
            clock += step
            if (reactToWind) SeasonalWind.decay(step, frameNanos)
            val field = pile ?: return@seasonalClock
            windSample.read(reactToWind)
            if (scatterPileAtTap(
                    pile = field,
                    scatter = scatter,
                    tapSerial = windSample.tapSerial,
                    tapX = SeasonalWind.pulseX,
                    tapY = SeasonalWind.pulseY,
                    viewportHeight = viewport.height,
                    rootHeight = SeasonalWind.viewportHeightPx(),
                    pileMaxHeightPx = pileMaxHeightPx,
                    seconds = clock
                )
            ) {
                // Settle the rims back into the hollow with the same diffusion pass a
                // landing uses; the draw shortens the burst as the mound compacts.
                field.relax(amount = if (quality.relaxPiles) 0.10f else 0f)
            }
            val landed = settlePile(
                pile = field,
                particles = particles,
                effect = effect,
                speedScale = speed,
                previousSeconds = previous,
                seconds = clock,
                viewportWidth = viewport.width,
                wind = windSample,
                windStrength = strongWind
            )
            // Only after a landing. Relaxing on every frame smoothed the drift into a
            // flat band a minute in, and spent a full pass over the columns doing it.
            // The pass also compacts, so a low-end sky still runs it with no diffusion
            // - without that it reaches the cap and turns into a white band.
            if (landed > 0) field.relax(amount = if (quality.relaxPiles) 0.16f else 0f)
        }
    }

    val settleVisible = settle && effect.settles && pile != null

    // Scratch space for the frame, held for the life of the layer. Two paths and one
    // placement object per frame used to be a steady trickle of garbage from a draw
    // callback that runs sixty times a second; none of them is allowed to escape the
    // draw, so there is no reason to build them there either.
    val path = remember { Path() }
    val glyphPath = remember { Path() }
    val placement = remember { Placement() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            .then(
                Modifier.trackWindowVisibility(hostView) { visible ->
                    onScreen = visible
                }
            )
    ) {
        // `clock` is read here, in the draw phase, and nowhere above it: the whole
        // point of the layer is that a frame costs a repaint rather than a
        // recomposition of the page behind it.
        windSample.read(reactToWind)
        drawSeasonalSky(
            effect = effect,
            particles = particles,
            pile = pile,
            palettes = skyPalettes,
            basePx = basePx,
            seconds = clock,
            speedScale = speed,
            settleVisible = settleVisible,
            showTapRipple = showTapRipple,
            wind = windSample,
            windStrength = strongWind,
            pileMaxHeightPx = pileMaxHeightPx,
            quality = quality,
            path = path,
            glyphPath = glyphPath,
            placement = placement,
            scatter = scatter
        )
    }
}

/**
 * True while any part of a layer's bounds is in the window.
 *
 * Window coordinates, not parent-relative: a Settings preview sits inside a
 * scrolling Column, so it is off screen when its bounds have left the window even
 * though it is still composed and measured. The overlay's bounds fill the window
 * and stay visible. Reporting the same value repeatedly is harmless - snapshot
 * state only invalidates on a real change.
 */
private fun Modifier.trackWindowVisibility(
    hostView: View,
    onVisibilityChange: (Boolean) -> Unit
): Modifier = onGloballyPositioned { coordinates ->
    if (hostView.height <= 0) return@onGloballyPositioned
    val bounds = coordinates.boundsInWindow()
    onVisibilityChange(bounds.bottom > 0f && bounds.top < hostView.height)
}

/** The drift for one layer, or null when settling is off or the shape cannot rest. */
private fun seasonalPileFor(
    effect: SeasonalEffect,
    settle: Boolean,
    seed: Int
): SeasonalPile? = if (!settle || !effect.settles) {
    null
} else {
    SeasonalPile(seed = seed + effect.ordinal * 97 + 17)
}

/**
 * Turns a touch on the drift into a hollow and a kick-up burst.
 *
 * Runs in the layer's clock rather than the draw so the mutation to the pile
 * happens once per tap and cannot depend on how often Compose redraws. The
 * viewport height check keeps the Settings preview from scattering every time the
 * reader taps the bottom of the app while the full-screen overlay is the layer
 * the touch actually landed on.
 */
private fun scatterPileAtTap(
    pile: SeasonalPile,
    scatter: PileScatter,
    tapSerial: Long,
    tapX: Float,
    tapY: Float,
    viewportHeight: Int,
    rootHeight: Int,
    pileMaxHeightPx: Float,
    seconds: Float
): Boolean {
    if (tapSerial == scatter.lastTapSerial) return false
    scatter.lastTapSerial = tapSerial
    if (viewportHeight <= 0 || viewportHeight != rootHeight) return false
    if (pileMaxHeightPx <= 0.5f) return false
    val x = tapX.coerceIn(0f, 1f)
    val y = tapY.coerceIn(0f, 1f)
    val level = pile.heightAt(x)
    if (level <= 0.02f) return false
    val topFraction = 1f - level * pileMaxHeightPx / viewportHeight
    if (y < topFraction - SCATTER_TOUCH_MARGIN) return false
    val peak = pile.scatter(xFraction = x, radius = SCATTER_RADIUS, strength = 1f)
    if (peak <= 0f) return false
    scatter.trigger(
        tapSerial = tapSerial,
        x = x,
        level = level,
        seconds = seconds,
        strength = (peak / 0.12f).coerceIn(0.35f, 1f),
        seed = x * 91.7f + level * 37.3f
    )
    return true
}

/** The wind's contribution to one frame, reused instead of rebuilt every frame. */
private class WindSample {
    var gust: Float = 0f
    var lift: Float = 0f
    var pulse: Float = 0f
    var travelX: Float = 0f
    var travelY: Float = 0f
    var tapSerial: Long = 0L

    /**
     * Reads the wind values together, or clears them when interaction is off.
     *
     * Read once per frame rather than at each place they are used: the draw, the drift's
     * shear and the settling all ask the same question, and separate `if (reactToWind)`
     * branches are chances for the sky and the pile to disagree about which gust they are
     * in - which shows up as the drift leaning while the flakes above it do not. Reusing
     * the holder keeps a frame loop allocation-free.
     */
    fun read(reactToWind: Boolean) {
        // Read even with interaction off: a touch on the drift should still move
        // the bank when settling is on and wind is not.
        tapSerial = SeasonalWind.tapSerial
        if (!reactToWind) {
            gust = 0f
            lift = 0f
            pulse = 0f
            travelX = 0f
            travelY = 0f
            return
        }
        gust = (SeasonalWind.gust + SeasonalWind.breeze * 0.62f).coerceIn(-1f, 1f)
        lift = SeasonalWind.lift
        pulse = SeasonalWind.pulse
        travelX = SeasonalWind.travelX
        travelY = SeasonalWind.travelY
    }
}

/**
 * Deposits the shapes whose cycle wrapped during this step.
 *
 * The wrap is the only moment a falling shape visibly reaches the floor, so it is the
 * only moment it adds to the drift: depositing every step would build a pile out of
 * particles still mid-air. A layer that has not been measured yet has no width to
 * land *across*, so it leaves the field untouched.
 *
 * Returns how many shapes landed, which is what tells the caller whether the drift
 * is worth a smoothing pass this frame.
 */
private fun settlePile(
    pile: SeasonalPile,
    particles: List<SeasonalParticle>,
    effect: SeasonalEffect,
    speedScale: Float,
    previousSeconds: Float,
    seconds: Float,
    viewportWidth: Int,
    wind: WindSample,
    windStrength: Float
): Int {
    if (viewportWidth <= 0) return 0
    // The same strength multiplier the draw uses, so a landing lands where the
    // reader saw the shape cross the edge.
    val gust = wind.gust * windStrength
    var landed = 0
    particles.forEach { particle ->
        val previousProgress = wrap(particle.y + particle.speed * speedScale * previousSeconds)
        val nextProgress = wrap(particle.y + particle.speed * speedScale * seconds)
        if (nextProgress < previousProgress) {
            val angle = seconds * particle.swayRate * TAU + particle.phase
            val sway = (
                sinWrapped(angle) +
                    sinWrapped(angle * 2.15f) * particle.flutter * 0.42f
                ) * particle.sway
            val drift = effect.windResponse * (0.78f + 0.30f * particle.flutter)
            val windX = (gust * GUST_WIDTH + wind.travelX * windStrength) * drift
            val wave = sinWrapped(
                seconds * 1.15f + particle.phase + particle.x * TAU
            ) * abs(gust) * drift * WIND_WAVE_WIDTH
            val landing = wrap(particle.x + sway + windX + wave)
            pile.deposit(
                xFraction = landing.coerceIn(0f, 1f),
                mass = particle.size,
                spread = if (effect.isWinterSnow) 3 else 2
            )
            landed++
        }
    }
    return landed
}

/**
 * One frame of sky, drawn in the layer's own space: the drift, the shapes, the ring.
 *
 * The two paths live here rather than at the call site because they are scratch
 * space for this frame only - a fresh `Path` per particle per frame is sixty-four
 * allocations sixty times a second - and the pile's resting glyphs need a second one,
 * because drawing a shape resets the path it is handed.
 *
 * [placement] is the same scratch object for every particle in the frame, filled by
 * [particlePlacement] and read immediately after: the loop used to build one small
 * object per visible flake per frame, which is thirty-six hundred of them a second at
 * the heaviest setting, and they were all garbage by the next one.
 */
private fun DrawScope.drawSeasonalSky(
    effect: SeasonalEffect,
    particles: List<SeasonalParticle>,
    pile: SeasonalPile?,
    palettes: List<ParticlePalette>,
    basePx: Float,
    seconds: Float,
    speedScale: Float,
    settleVisible: Boolean,
    showTapRipple: Boolean,
    wind: WindSample,
    windStrength: Float,
    pileMaxHeightPx: Float,
    quality: SeasonalQualityTier,
    path: Path,
    glyphPath: Path,
    placement: Placement,
    scatter: PileScatter
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    // Volatile fields, read once per frame instead of twice per particle. The
    // pulse coordinates only matter while a pulse is alive, so a still sky costs
    // no reads at all.
    val pulseActive = wind.pulse > 0.01f
    val pulseX = if (pulseActive) SeasonalWind.pulseX else 0.5f
    val pulseY = if (pulseActive) SeasonalWind.pulseY else 0.5f

    if (settleVisible && pile != null) {
        drawSeasonalPile(
            effect = effect,
            pile = pile,
            maxHeightPx = pileMaxHeightPx,
            shear = wind.gust * windStrength,
            alpha = 1f,
            path = path,
            glyphPath = glyphPath,
            glyphStep = quality.pileGlyphStep,
            highDetail = quality.detailedDrawing,
            seconds = seconds,
            scatter = scatter
        )
    }

    for (index in particles.indices) {
        val particle = particles[index]
        particlePlacement(
            particle = particle,
            effect = effect,
            seconds = seconds,
            speedScale = speedScale,
            width = width,
            height = height,
            gust = wind.gust,
            lift = wind.lift,
            windStrength = windStrength,
            travelX = wind.travelX,
            travelY = wind.travelY,
            pulse = wind.pulse,
            pulseX = pulseX,
            pulseY = pulseY,
            into = placement
        ) ?: continue
        drawSeasonalParticle(
            effect = effect,
            center = placement.center,
            radius = basePx * particle.size,
            rotationDegrees = placement.rotationDegrees,
            alpha = placement.alpha,
            variant = particle.variant,
            palette = palettes[index],
            path = path,
            flatten = placement.flatten,
            highDetail = quality.detailedDrawing
        )
    }

    if (showTapRipple && pulseActive) {
        drawTapRipple(
            effect = effect,
            pulse = wind.pulse,
            xFraction = pulseX,
            yFraction = pulseY
        )
    }
}

/**
 * A soft ring and two rings of colour leaving the point the reader touched.
 *
 * The particle displacement already answers a tap; the ring is what tells the
 * reader *why* the sky moved. It fades with the same pulse that pushes the
 * particles, so the two cannot drift apart.
 */
private fun DrawScope.drawTapRipple(
    effect: SeasonalEffect,
    pulse: Float,
    xFraction: Float,
    yFraction: Float
) {
    val palette = particlePalette(effect, 0)
    val age = (1f - pulse).coerceIn(0f, 1f)
    val center = Offset(xFraction * size.width, yFraction * size.height)
    val radius = size.minDimension * (0.05f + age * 0.30f)
    val fade = pulse * 0.38f
    drawCircle(
        color = palette.light.copy(alpha = fade * 0.7f),
        radius = radius,
        center = center,
        style = Stroke(width = 1.5f + age * 2.4f)
    )
    drawCircle(
        color = palette.base.copy(alpha = fade * 0.35f),
        radius = radius * 0.68f,
        center = center,
        style = Stroke(width = 1.1f)
    )
}

/**
 * The frame loop, paced.
 *
 * A step is handed on once enough whole `frameSeconds` intervals have accumulated.
 * The caller passes `1f / frameHz`, so a 120Hz choice is paced at 120 and Auto can
 * follow a 144/165Hz panel instead of being stuck at the old sixty default. The
 * platform's frame period is often a nanosecond under the nominal budget, so the
 * comparison allows [STEP_EPSILON_SECONDS]; without it every other frame was
 * "early" and a 60Hz sky stepped at 30. A step can cover a dropped frame or a short
 * stall, but is capped at [MAX_STEP_SECONDS] so returning from a pause, a breakpoint
 * or a cold first frame moves the particles a little rather than flinging them all
 * the way across the screen. The raw frame timestamp goes with the step because the
 * wind has to decay exactly once per step even when two layers are alive.
 */
private suspend fun seasonalClock(
    frameSeconds: Float = FRAME_SECONDS,
    onStep: (step: Float, frameNanos: Long) -> Unit
) {
    var lastFrame = 0L
    val clock = SeasonalStepClock(frameSeconds)
    while (true) {
        val frame = withFrameNanos { it }
        val elapsed = if (lastFrame == 0L) 0L else frame - lastFrame
        lastFrame = frame
        val step = clock.advance(elapsed / 1_000_000_000f) ?: continue
        onStep(step, frame)
    }
}

/**
 * The accumulator behind [seasonalClock], kept pure so the pacing rules have a
 * test that does not need a frame clock.
 *
 * The clock hands on a whole number of `budget` intervals, not the raw elapsed
 * time. That is what keeps a 120Hz sky on a 144Hz panel at 120 instead of
 * collapsing to every other frame, and it is why the remainder stays in the
 * accumulator. The old loop handed on the whole accumulator but subtracted only
 * the budget: the overshoot was counted once in that step and again in the next,
 * so one dropped frame on a 120Hz panel left the sky at double speed until a
 * long stall reset it. Here the step is exactly what is consumed, so a dropped
 * frame is delivered once and the clock does not gain speed. [maxStep] still
 * caps a genuine stall so returning from the background cannot teleport the sky.
 */
internal class SeasonalStepClock(
    frameSeconds: Float,
    private val maxStep: Float = MAX_STEP_SECONDS
) {
    private val budget = frameSeconds.coerceAtLeast(1f / MAX_SEASONAL_FRAME_HZ)
    private var accumulated = 0f

    /** Adds [elapsedSeconds] and returns the step to draw, or null before the budget. */
    fun advance(elapsedSeconds: Float): Float? {
        accumulated += elapsedSeconds
        if (accumulated + STEP_EPSILON_SECONDS < budget) return null
        // A dropped frame can cover several budgets; a real stall is capped at
        // maxStep. Consuming whole budgets, rather than the raw accumulator, is
        // what preserves the target cadence when the panel is not a multiple of it.
        val maxSteps = (maxStep / budget).toInt().coerceAtLeast(1)
        val wholeSteps = (accumulated / budget).toInt().coerceIn(1, maxSteps)
        val step = (wholeSteps * budget).coerceAtMost(minOf(accumulated, maxStep))
        accumulated -= step
        // Anything beyond the cap is the length of the pause, not animation work.
        if (accumulated > maxStep) accumulated = 0f
        return step
    }
}

/**
 * Where one particle sits and how it is turned, filled in by [particlePlacement].
 *
 * A class rather than a data class because it is scratch space: the draw loop hands
 * the same instance to every flake in the frame and reads it straight back.
 */
private class Placement {
    var center: Offset = Offset.Zero
    var alpha: Float = 0f
    var rotationDegrees: Float = 0f

    /**
     * The shape's own horizontal squeeze, negative when it has turned past edge-on.
     *
     * This is the rotation the reader actually sees on a leaf: the drawing narrows to
     * its stem axis and comes back mirrored, which is a turn over rather than a spin.
     */
    var flatten: Float = 1f
}

/**
 * One particle's place at [seconds], or null when it has faded past drawing.
 *
 * The travel is slightly taller than the screen ([TRAVEL_FACTOR]) and starts
 * [TRAVEL_MARGIN] above it, so a flake is never wrapped while visible. The
 * [EDGE_FADE] band is measured from the drawn screen edges - wind can push a
 * shape across one early - so the hand-off after a wrap is never a pop.
 *
 * Wind is layered on top of the closed-form path: the instantaneous gust, the
 * carried travel and a travelling ripple are all pure functions of the frame's
 * values, so a paused-and-resumed sky lands in the right place without storing
 * per-particle velocity.
 *
 * Pure, and outside the draw lambda, because the loop that calls it is the layer's
 * whole cost: leaving the arithmetic inline made the composable the most branchy
 * function in the app for a computation with no decisions in it.
 */
private fun particlePlacement(
    particle: SeasonalParticle,
    effect: SeasonalEffect,
    seconds: Float,
    speedScale: Float,
    width: Float,
    height: Float,
    gust: Float,
    lift: Float,
    windStrength: Float,
    travelX: Float,
    travelY: Float,
    pulse: Float,
    pulseX: Float,
    pulseY: Float,
    into: Placement
): Placement? {
    val travel = height * TRAVEL_FACTOR
    val progress = wrap(particle.y + particle.speed * speedScale * seconds)
    // A little gravity within one fall. The cycle's position is still linear in time -
    // the wrap depends on that - but the drawn height eases in, so a flake covers the
    // top of the screen slightly slower than the bottom. The screen-edge fade hides the
    // restart, so the field does not read as on rails.
    val fall = progress * (0.74f + 0.26f * progress)
    var y = fall * travel - height * TRAVEL_MARGIN
    // The sine is evaluated on a phase wrapped into one turn. `seconds` grows for as
    // long as the layer is alive, so every harmonic's argument would otherwise drift
    // into the part of a float where a fraction of a degree is below the representable
    // step. Only the argument is wrapped - the frequency stays the same, which is why
    // the harmonics each wrap their own scaled angle instead of sharing one wrapped
    // value (wrapping once and multiplying would restart the wave every cycle).
    val swayAngle = seconds * particle.swayRate * TAU + particle.phase
    val drift = effect.windResponse * windStrength * (0.78f + 0.30f * particle.flutter)
    // Gusts widen the arc a little, so a windy sky looks more agitated rather than
    // simply translated by the same offset. Bounded so strong wind never becomes a blur.
    val windFlutter = 1f + abs(gust) * drift * 0.65f
    // Primary sway plus a faster, smaller figure-eight. A single sine is a
    // pendulum; the second harmonic is what makes a leaf tumble instead of
    // slide, and a flake drift instead of march.
    var x = width * particle.x +
        sinWrapped(swayAngle) * particle.sway * width * windFlutter +
        sinWrapped(swayAngle * 2.15f) * particle.sway * particle.flutter * width * 0.42f *
        windFlutter
    y += sinWrapped(swayAngle * 0.85f + 0.6f) * height * 0.014f *
        particle.flutter * windFlutter

    // Wind is a slow carried offset plus the instantaneous gust, with a travelling
    // ripple on top. The ripple phase depends on the particle's own x and phase, so a
    // gust rolls through the field in bands instead of moving every flake in lockstep.
    val wavePhase = seconds * 1.15f + particle.phase + particle.x * TAU
    val gustX = (gust * GUST_WIDTH + travelX) * drift
    val gustY = (lift * GUST_HEIGHT + travelY) * drift
    val gustMagnitude = abs(gust)
    x += gustX * width +
        sinWrapped(wavePhase) * gustMagnitude * drift * width * WIND_WAVE_WIDTH
    y -= gustY * height +
        sinWrapped(wavePhase * 1.7f + 0.4f) * gustMagnitude * drift * height *
        WIND_WAVE_HEIGHT

    if (pulse > 0.01f && windStrength > 0.01f) {
        val originX = pulseX * width
        val originY = pulseY * height
        val dx = x - originX
        val dy = y - originY
        val distanceSquared = dx * dx + dy * dy
        val reach = width * 0.42f
        // Compare squares first: the pulse is alive for about a second, and most
        // particles are outside its reach, so their square root was pure waste.
        if (distanceSquared < reach * reach) {
            val distance = sqrt(distanceSquared)
            val falloff = 1f - distance / reach
            val push = falloff * falloff * pulse * windStrength * width * 0.085f
            val safeDistance = distance.coerceAtLeast(1f)
            x += dx / safeDistance * push
            y += dy / safeDistance * push
        }
    }

    // Wrap sideways instead of letting wind blow particles offscreen for good. The
    // invisible margin is where the wrap happens, and [xEdge] fades a shape in and out
    // across that margin so the hand-off at the opposite edge is never a pop.
    val marginPx = width * HORIZONTAL_MARGIN
    val spanPx = width + marginPx * 2f
    x = wrap((x + marginPx) / spanPx) * spanPx - marginPx
    val xEdge = min(
        (x + marginPx) / marginPx,
        (width + marginPx - x) / marginPx
    ).coerceIn(0f, 1f)

    // The turn over. A flat shape is drawn squeezed across its own axis as it rolls
    // and mirrored for the second half, so the reader sees the underside come round.
    // [SeasonalEffect.tumbleResponse] decides how far, because a six-armed flake keeps
    // the same face whichever way it drifts. Never squeezed to nothing: a particle
    // that vanishes for a frame reads as a dropped frame, not as an edge-on leaf.
    val roll = sinWrapped(swayAngle * TUMBLE_RATE + particle.phase)
    val face = (1f - effect.tumbleResponse * (1f - abs(roll))).coerceAtLeast(MIN_FACE_RATIO)
    val underside = roll < 0f

    // Fade at the screen edges, not at the cycle ends. A particle spends part of its
    // cycle off-screen above and below; tying the fade to progress meant it finished
    // fading in while still off-screen and then appeared at full opacity on the top
    // edge. Measuring the drawn y gives a real fade-in and fade-out on the glass,
    // including when wind pushes a shape across an edge early.
    val fadeHeight = height * EDGE_FADE
    val yEdge = min(y / fadeHeight, (height - y) / fadeHeight).coerceIn(0f, 1f)
    // The far half of a turn is the underside: the same silhouette, less light. The
    // squeeze alone said "turning", but a leaf coming back round was drawn as bright
    // as the face it left, which read as a mirror rather than a back side.
    val alpha = particle.alpha * yEdge * xEdge *
        if (underside) UNDER_FACE_LIGHT else 1f
    if (alpha <= MIN_VISIBLE_ALPHA) return null

    into.center = Offset(x, y)
    into.alpha = alpha
    into.rotationDegrees = wrap((particle.spin * seconds + particle.phase) * INV_TAU) * 360f +
        gust * drift * 30f +
        travelX * 46f * effect.windResponse +
        sinWrapped(swayAngle * 1.35f) * particle.flutter * 22f
    into.flatten = if (underside) -face else face
    return into
}

/** Folds a value into `0 until 1`, including a negative one. */
private fun wrap(value: Float): Float {
    val wrapped = value % 1f
    return if (wrapped < 0f) wrapped + 1f else wrapped
}

/** `sin` of an angle folded into one turn, so a long uptime cannot erode the wave. */
private fun sinWrapped(angle: Float): Float {
    var turn = angle % TAU
    if (turn < 0f) turn += TAU
    return sin(turn)
}
