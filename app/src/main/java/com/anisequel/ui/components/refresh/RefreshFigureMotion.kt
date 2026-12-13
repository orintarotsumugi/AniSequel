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
 * The figures used to read the pull however each one felt like: Sunny turned
 * from the first pixel of a pull, Flower's heart stayed one size however far
 * it opened, the pixel figures sat at their smallest however hard they were
 * pulled, and Morph's spin started at 90° so the figure jumped the moment
 * the finger was let go. Every one of those is the same complaint wearing a
 * different costume - *the figure does not answer the finger* - and fixing
 * them one at a time is how the next figure gets it wrong again.
 *
 * So there is one reading of the pull and one refresh clock here, and each
 * style chooses only how much of them it shows:
 *
 *  - [approach] is how far the finger is toward the pull line, eased so the
 *    figure keeps pace with the list. At rest it is flat zero, which is what
 *    keeps a pill nobody is touching from drawing a figure mid-turn.
 *  - [seated] is the pull, then 1 once the finger is at the line and while
 *    the refresh runs - so the pose the pull arrives in is the pose the
 *    refresh starts from, and letting go never changes it.
 *  - [turns] is the whole rotation at this moment: the pull spends a share
 *    of one, the refresh spends it continuously on from there.
 *  - [breath] and [swing] start each loop at zero rather than halfway
 *    through a swing. A cosine starts at its resting value and a sine at
 *    its centre, so neither one jumps when the clock restarts at the end of
 *    a loop - the pulse the figures used to have was a sine, and every loop
 *    began with a visible lurch.
 *
 * Pure, so the rules that used to be prose in five figures can be tested.
 */
internal data class RefreshFigureMotion(
    /** The finger's share of the pull line. Past 1 only while dragged too far. */
    val pull01: Float,
    /** The eased approach to the line: 0 at rest, 1 at the line. */
    val approach: Float,
    /** 1 when at the line or refreshing, else [approach]. */
    val seated: Float,
    /** Whole turns turned so far, continuous across the release. */
    val turns: Float,
    /** The refresh clock in turns: exactly one per loop while refreshing. */
    val clock: Float,
    /** Where the refresh clock has left the figure, in turns. */
    val spinBase: Float
) {
    /** A slow in and out over each loop, for breathing sizes and pulses. */
    val breath: Float get() = 0.5f - 0.5f * cos((clock * 2f * PI).toFloat())

    /** -1 → 1 → -1 once per loop, for rocks and bobs. */
    val swing: Float get() = sin((clock * 2f * PI).toFloat())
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

/**
 * The one motion every figure is drawn from.
 *
 * @param pull the finger's share of the threshold, 0 at rest, 1 at the line
 * @param refreshing whether the release was accepted and the fetch is running
 * @param phaseDegrees the refresh clock's angle, 0..360 once per loop
 */
internal fun refreshFigureMotion(
    pull: Float,
    refreshing: Boolean,
    phaseDegrees: Float
): RefreshFigureMotion {
    val pull01 = pull.coerceIn(0f, 1.2f)
    val atLine = pull01.coerceIn(0f, 1f)
    // A finger dragged past the line keeps unreservedly to the line: the
    // overshoot is the pill's, and the figure has already arrived.
    val approach = approachFor(pull01)
    val clock = phaseDegrees / 360f
    // Unwrapped turns, not an angle in 0..360: a figure that turns more
    // than a full loop per refresh would jump back once per cycle.
    val pullTurns = atLine * PULL_TURNS
    return RefreshFigureMotion(
        pull01 = pull01,
        approach = approach,
        seated = if (refreshing) 1f else approach,
        turns = pullTurns + (if (refreshing) clock else 0f),
        clock = clock,
        spinBase = pullTurns
    )
}

/**
 * How much each style turns, and whether it turns or rocks.
 *
 * The only per-figure numbers left. Everything that answers the finger
 * comes from [RefreshFigureMotion].
 *
 * A spinning figure must turn a **whole** number of times per refresh loop,
 * because the clock restarts at the end of every loop: a figure that turns
 * one and a half times is one half-turn further round when the loop starts
 * again, and a burst or a flower snaps by whatever that half-turn is. The
 * rocking figures are the exception the other way - a cookie and a pixel
 * grid look the same after their own symmetry's share of a turn, so the
 * rock's small excursion is what makes them move at all.
 */
internal enum class FigureTempo(
    /** Whole turns per refresh loop, continuing from where the pull left it. */
    val turnsPerLoop: Float,
    /** Continuous turning, or a rock back and forth about the seated angle. */
    val spins: Boolean
) {
    MORPH(turnsPerLoop = 1f, spins = true),
    SUNNY(turnsPerLoop = 1f, spins = true),
    /** A cookie has four sides: past a quarter turn it is the same picture, so it rocks. */
    COOKIE(turnsPerLoop = 0.25f, spins = false),
    /**
     * A flower has five petals, so only a whole turn returns it to itself: a
     * half turn is 180° and thirty-six degrees off a petal, which is a visible
     * snap every time the clock restarts.
     */
    FLOWER(turnsPerLoop = 1f, spins = true);

    companion object {
        /**
         * The tempo for a silhouette style, or null for the pixel figures and
         * a custom GIF. Nothing is rotated there: pixel art comes off its grid
         * the moment it turns, and a GIF is the reader's own picture, so both
         * read [RefreshFigureMotion] directly (bob, tilt, blink) instead.
         */
        fun forStyle(style: RefreshAnimationStyle): FigureTempo? = when (style) {
            RefreshAnimationStyle.MORPH -> MORPH
            RefreshAnimationStyle.SUNNY -> SUNNY
            RefreshAnimationStyle.COOKIE -> COOKIE
            RefreshAnimationStyle.FLOWER -> FLOWER
            RefreshAnimationStyle.PIXEL_CAT,
            RefreshAnimationStyle.PIXEL_DOG,
            RefreshAnimationStyle.PIXEL_BALL,
            RefreshAnimationStyle.CUSTOM_GIF -> null
        }
    }
}

/**
 * Where a figure is turned to, in turns, for this moment.
 *
 * A spinning figure turns on from where the pull left it - no jump at the
 * release, and it wraps seamlessly because a whole turn is the figure
 * itself again. A rocking figure swings about its seated angle by at most
 * [ROCK_TURNS], far enough to be motion and not far enough to make a
 * four-sided cookie read as a different shape.
 */
internal fun figureTurns(motion: RefreshFigureMotion, tempo: FigureTempo): Float {
    if (!tempo.spins) {
        val rock = motion.swing * ROCK_TURNS
        return motion.spinBase + motion.clock * tempo.turnsPerLoop + rock
    }
    return motion.turns * tempo.turnsPerLoop
}

/** How far a rocking figure swings either side of its seated angle. */
private const val ROCK_TURNS = 0.035f

/** Turns to degrees, for `DrawScope.rotate`. */
internal fun turnsToDegrees(turns: Float): Float = turns * 360f
