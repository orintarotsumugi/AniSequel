package com.anisequel.ui.components.refresh

import com.anisequel.domain.ui.RefreshAnimationStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The values every figure is drawn from, fixed once for every style.
 *
 * ## Why one model rather than a rule in each figure
 *
 * The figures used to read the pull however each one felt like: some turned
 * from the first pixel of a pull, others sat at a fixed pose, and the morph
 * jumped at the release. Every one of those is the same complaint wearing a
 * different costume - *the figure does not answer the finger* - and fixing
 * them one at a time is how the next figure gets it wrong again.
 *
 * So there is one reading of the pull and one refresh clock here, and each
 * style chooses only how much of them it shows.
 *
 * ## The refresh clock is Material 3's loading-indicator clock
 *
 * The figures used to spin on a private 1,250ms linear loop. Material 3's
 * `LoadingIndicator` does something more deliberate, and that is what this
 * reproduces (from material3 1.5's own source):
 *
 *  - every [REFRESH_MORPH_INTERVAL_MILLIS] (650ms) the figure springs toward
 *    the next shape in its sequence with `dampingRatio = 0.6`,
 *    `stiffness = 200`, `visibilityThreshold = 0.1f`;
 *  - when that spring completes, a quarter turn ([REFRESH_STEP_DEGREES], 90°)
 *    is wound onto the target angle and the spring restarts - so the bend of
 *    the morph and the quarter turn read as one gesture;
 *  - underneath, a global rotation runs continuously at one full turn per
 *    [REFRESH_GLOBAL_ROTATION_MILLIS] (4,666ms), linear.
 *
 * Both halves are continuous across their own wrap: the step angle wrapping
 * 360→0 is a whole turn, and the spring's progress resets to 0 at the same
 * instant the target advances 90°, so `1 * 90 + target` on the old step is
 * the same angle as `0 + target + 90` on the new one. Nothing snaps.
 *
 * The pulsing half - breathing scale, the heart's beat, the small hop - runs
 * on [REFRESH_PULSE_MILLIS] (two morph steps) so a pulse stays readable while
 * the rotation matches Material's timing.
 *
 * @param pull01 the finger's share of the pull line, 0..1.2
 * @param approach the eased approach to the line: 0 at rest, 1 at the line
 * @param seated 1 when at the line or refreshing, else [approach]
 * @param refreshing whether the release was accepted and the fetch is running
 * @param clock the pulse clock, 0..1 across one [REFRESH_PULSE_MILLIS] loop
 * @param step the current Material morph step index, 0 until [REFRESH_STEP_COUNT]
 * @param stepProgress the spring's progress into the current step, 0..1
 * @param stepDegrees the quarter turns wound on by completed steps
 * @param globalDegrees the continuous Material global rotation, 0..360
 */
internal data class RefreshFigureMotion(
    val pull01: Float,
    val approach: Float,
    val seated: Float,
    val refreshing: Boolean,
    val clock: Float,
    val step: Int,
    val stepProgress: Float,
    val stepDegrees: Float,
    val globalDegrees: Float
) {
    /** The share of a whole turn the finger has spent, 0..[PULL_TURNS]. */
    val pullTurns: Float get() = pull01.coerceIn(0f, 1f) * PULL_TURNS

    /** A slow in and out over each pulse loop, for breathing sizes and pulses. */
    val breath: Float get() = 0.5f - 0.5f * cos((clock * 2f * PI).toFloat())

    /** -1 → 1 → -1 once per pulse loop, for rocks and bobs. */
    val swing: Float get() = sin((clock * 2f * PI).toFloat())

    /**
     * Two soft thumps per loop, resting at exactly zero between them.
     *
     * A heart does not breathe - it beats, which is a fast attack and a rest,
     * not a cosine. `sin^4` is that shape: two peaks a loop, tangent to zero
     * between them, so the loop boundary is a beat that has already faded out
     * rather than a thump cut in half.
     */
    val beat: Float
        get() {
            val wave = sin((clock * 4f * PI).toFloat())
            val squared = wave * wave
            return squared * squared
        }
}

/**
 * How far the figure has come, from 0 at rest to 1 at the line.
 *
 * 1 - (1-p)² - a third of the pull already carries the figure more than
 * halfway - so it leads the list rather than trailing it, the same curve the
 * stock indicator's own progress circle uses.
 */
internal fun approachFor(pull: Float): Float {
    val pull01 = pull.coerceIn(0f, 1f)
    return 1f - (1f - pull01) * (1f - pull01)
}

/** The share of a whole turn the finger spends between rest and the line. */
internal const val PULL_TURNS = 0.25f

/** Material 3's morph step interval while an indicator is running. */
internal const val REFRESH_MORPH_INTERVAL_MILLIS = 650L

/** Material 3's global rotation duration - one slow full turn underneath. */
internal const val REFRESH_GLOBAL_ROTATION_MILLIS = 4666L

/** How many quarter-turn steps make the step rotation's loop. */
internal const val REFRESH_STEP_COUNT = 4

/** The quarter turn Material winds on at the completion of each morph step. */
internal const val REFRESH_STEP_DEGREES = 90f

/** The pulse/hop/beat loop: two Material morph steps, so it stays readable. */
internal const val REFRESH_PULSE_MILLIS = REFRESH_MORPH_INTERVAL_MILLIS * 2

/** How long a preview holds the refreshing leg: one full quarter-turn cycle. */
internal const val REFRESH_PREVIEW_MILLIS = REFRESH_MORPH_INTERVAL_MILLIS * REFRESH_STEP_COUNT

/**
 * The one motion every figure is drawn from.
 *
 * @param pull the finger's share of the threshold, 0 at rest, 1 at the line
 * @param refreshing whether the release was accepted and the fetch is running
 * @param pulseDegrees the pulse clock's angle, 0..360 once per pulse loop
 * @param step the current morph step index
 * @param stepProgress the current spring step's progress
 * @param stepDegrees the Material step rotation so far, in degrees
 * @param globalDegrees the Material global rotation so far, in degrees
 */
internal fun refreshFigureMotion(
    pull: Float,
    refreshing: Boolean,
    pulseDegrees: Float,
    step: Int,
    stepProgress: Float,
    stepDegrees: Float,
    globalDegrees: Float
): RefreshFigureMotion {
    val pull01 = pull.coerceIn(0f, 1.2f)
    val approach = approachFor(pull01)
    return RefreshFigureMotion(
        pull01 = pull01,
        approach = approach,
        seated = if (refreshing) 1f else approach,
        refreshing = refreshing,
        clock = pulseDegrees / 360f,
        step = step,
        stepProgress = stepProgress,
        stepDegrees = stepDegrees,
        globalDegrees = globalDegrees
    )
}

/**
 * How much each style turns, whether it turns or rocks, plus the small motion
 * it adds on top of the turn.
 *
 * The only per-figure numbers left. Everything that answers the finger comes
 * from [RefreshFigureMotion].
 *
 * A spinning figure follows Material 3's loading-indicator rotation exactly:
 * the quarter turns wound on at each morph step, the continuous global
 * rotation, and the spring progress inside the current step - all added
 * together, multiplied by [rotationScale] for a shape whose facets want a
 * slower turn. A rocking figure swings about its seated angle by at most
 * [ROCK_TURNS], far enough to be motion and not far enough to make a
 * four-sided cookie read as a different shape.
 *
 * The three amounts below are the figure's own idle motion, all of them
 * zero at rest (see the three clock functions on [RefreshFigureMotion]):
 *
 *  - [pulse] breathes the figure's scale, for a shape that should feel alive.
 *  - [beat] thumps the scale twice a loop, for the heart.
 *  - [hop] lifts the figure, as a share of its own height, for a shape that
 *    should bob rather than only spin.
 */
internal enum class FigureTempo(
    /** Continuous turning, or a rock back and forth about the seated angle. */
    val spins: Boolean,
    /** Breathing scale while the clock runs, as a share of the figure's size. */
    val pulse: Float = 0f,
    /** Two thumps per loop while the clock runs, as a share of the size. */
    val beat: Float = 0f,
    /** Vertical bob while the clock runs, as a share of the figure's height. */
    val hop: Float = 0f,
    /**
     * Whether the pull itself turns the figure by its quarter of a turn.
     *
     * False for a shape whose pull should grow and beat but not pivot: a heart
     * turned with the finger sits on its side at the line, which is a different
     * picture rather than the same one further round.
     */
    val followsPull: Boolean = true,
    /** A rate multiplier on Material's rotation, 1 = the loading indicator's pace. */
    val rotationScale: Float = 1f
) {
    MORPH(spins = true, pulse = 0.03f),
    SUNNY(spins = true, pulse = 0.05f),
    /** A cookie has four sides: past a quarter turn it is the same picture, so it rocks. */
    COOKIE(spins = false, pulse = 0.04f),
    FLOWER(spins = true, pulse = 0.06f),
    /** A four-leaf clover is four-fold, so one turn reads as four ticks of it. */
    CLOVER(spins = true, pulse = 0.02f, hop = 0.03f),
    /**
     * A heart does not turn: a heart on its side is a different picture, not
     * the same one further round. It beats in place instead.
     */
    HEART(spins = false, beat = 0.09f, hop = 0.02f, followsPull = false),
    /**
     * A gem turns slower than the rest, because it is read by its facets and
     * the loading indicator's pace loses them.
     */
    GEM(spins = true, pulse = 0.02f, rotationScale = 0.5f),
    /** A boom flashes: its rays grow with the breath and the body hops a little. */
    BOOM(spins = true, pulse = 0.05f, hop = 0.02f),
    CLAMSHELL(spins = true, pulse = 0.04f),
    GHOST(spins = true, pulse = 0.03f, hop = 0.04f),
    BUN(spins = true, pulse = 0.04f, hop = 0.02f),
    PUFFY(spins = true, pulse = 0.07f),
    FAN(spins = true, pulse = 0.05f),
    ARCH(spins = true, pulse = 0.04f, hop = 0.02f);

    companion object {
        /**
         * The tempo for a silhouette style, or null for a custom GIF. Nothing
         * is rotated there: a GIF is the reader's own picture, so it reads
         * [RefreshFigureMotion] directly through the renderer's GIF branch.
         */
        fun forStyle(style: RefreshAnimationStyle): FigureTempo? = when (style) {
            RefreshAnimationStyle.MORPH -> MORPH
            RefreshAnimationStyle.SUNNY -> SUNNY
            RefreshAnimationStyle.COOKIE -> COOKIE
            RefreshAnimationStyle.FLOWER -> FLOWER
            RefreshAnimationStyle.CLOVER -> CLOVER
            RefreshAnimationStyle.HEART -> HEART
            RefreshAnimationStyle.GEM -> GEM
            RefreshAnimationStyle.BOOM -> BOOM
            RefreshAnimationStyle.CLAMSHELL -> CLAMSHELL
            RefreshAnimationStyle.GHOST -> GHOST
            RefreshAnimationStyle.BUN -> BUN
            RefreshAnimationStyle.PUFFY -> PUFFY
            RefreshAnimationStyle.FAN -> FAN
            RefreshAnimationStyle.ARCH -> ARCH
            RefreshAnimationStyle.CUSTOM_GIF -> null
        }
    }
}

/**
 * Where a figure is turned to, in turns, for this moment.
 *
 * A spinning figure adds Material 3's three rotation pieces: the continuous
 * global rotation, the quarter turn wound on per completed morph step, and
 * the additional quarter turn the spring winds in as it settles into the next
 * shape. A rocking figure swings about its seated angle by at most
 * [ROCK_TURNS].
 */
internal fun figureTurns(motion: RefreshFigureMotion, tempo: FigureTempo): Float {
    val pullShare = if (tempo.followsPull) motion.pullTurns else 0f
    // At rest nothing but the finger's share has happened: the clock is zero.
    if (motion.clock <= 0f && !motion.refreshing) return pullShare
    val rock = if (tempo.spins) 0f else motion.swing * ROCK_TURNS
    val m3Spin = if (tempo.spins) {
        // The spring is allowed to overshoot here, exactly as Material's
        // LoadingIndicator lets it: the silhouette clamps its path progress,
        // the rotation shows the bounce.
        val springShare = motion.stepProgress * REFRESH_STEP_DEGREES
        (motion.globalDegrees + motion.stepDegrees + springShare) / 360f * tempo.rotationScale
    } else {
        0f
    }
    return pullShare + m3Spin + rock
}

/**
 * The scale multiplier a style adds to its seated scale at this moment.
 *
 * Always exactly 1 at rest, because [RefreshFigureMotion.breath] and `.beat`
 * are both zero when the clock is, so a still pill draws the pose the pull
 * arrived in and nothing else.
 */
internal fun figureScale(motion: RefreshFigureMotion, tempo: FigureTempo): Float =
    1f + tempo.pulse * motion.breath + tempo.beat * motion.beat

/**
 * How far a style lifts itself, as a share of the figure's height, at this
 * moment. Zero at rest for the same reason as [figureScale].
 */
internal fun figureLift(motion: RefreshFigureMotion, tempo: FigureTempo): Float =
    tempo.hop * motion.swing

/** How far a rocking figure swings either side of its seated angle. */
private const val ROCK_TURNS = 0.035f

/** Turns to degrees, for `DrawScope.rotate`. */
internal fun turnsToDegrees(turns: Float): Float = turns * 360f
