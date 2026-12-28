package com.anisequel.ui.components.detail.info

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Whether the page's one-time section stagger may still start.
 *
 * The page closes this the first time the list leaves the top. A section that is
 * composed after that starts at rest instead of fading in under a scrolling
 * finger; the provider lives in `NovaInfoPage`, beside the list it watches.
 */
internal val LocalInfoEntranceOpen = compositionLocalOf { true }

/** Where a section starts: settled when its reveal is over or was never opened. */
internal fun sectionRevealStart(played: Boolean, entranceOpen: Boolean): Float =
    if (played || !entranceOpen) 1f else 0f

/**
 * The staggered entrance for one section of the Info page.
 *
 * The page opens with about a dozen cards, and a page that fades in all at once
 * reads as a screenshot arriving; the same cards arriving in sequence read as a
 * page being laid out. Two details make that work rather than annoy:
 *
 * - the delay is capped, so the last card starts within a third of a second of the
 *   first. An uncapped `ordinal * stagger` on twelve sections ends half a second
 *   after the page is already scrollable, and the reader sees the tail of the
 *   animation on content they have moved past;
 * - it rises as it fades, in the draw phase. `graphicsLayer` reads the animation,
 *   so the staggering costs no layout pass per frame - which matters here, because
 *   the animation is running while the sheet is still settling.
 *
 * The spring is `DefaultSpatial`, so the motion style the user picked in Settings
 * governs it: `INSTANT` returns the receiver unchanged, adding nothing at all (an
 * entrance delay *is* motion, so skipping the spring but keeping the wait would be
 * the one style whose name is a lie), `SMOOTH` drops the overshoot, and `CHILL`
 * keeps it.
 *
 * ## It runs once per section, not once per composition of it
 *
 * `played` is `rememberSaveable`, and that is the whole subtlety: a `LazyColumn`
 * disposes the items it has scrolled past and keeps their saved state under the
 * item's key, so this flag outlives the card going off screen. With a plain
 * `remember` the entire stagger replayed on the way back up the page - a dozen
 * cards fading in again from nothing, in sequence, as though the page had
 * reloaded. The effect is unconditional and checks the flag inside itself rather
 * than being wrapped in `if (!played)`, because leaving that `LaunchedEffect` in
 * the composition would cancel the spring the moment the flag flipped.
 *
 * [entranceKey] carries *which title* the flag belongs to. The page's item keys
 * are constant strings ("synopsis", "specs"), and following a relation swaps the
 * title under the same keys - so without it the saved flag from the title the
 * reader left said "already played", and the new title's sections appeared all
 * at once instead of being laid out. `WavyProgressBar` had exactly this bug and
 * names the same fix.
 *
 * [ordinal] is the section's place among the sections the page actually added,
 * assigned by `InfoSectionScope` rather than written at each call site. Skipped
 * conditional sections therefore do not leave gaps in the stagger, and two
 * cards cannot be given the same number by hand.
 *
 * ## It belongs to the opening, not to the scroll
 *
 * A `LazyColumn` composes a section only when it nears the viewport. So the flag
 * above alone still let a card first reached ten seconds after opening start its
 * own fade-and-rise at that moment: the page animated under the reader's finger
 * and a scroll looked like a reload. [LocalInfoEntranceOpen] is closed as soon as
 * the list leaves the top, and a section first composed after that starts at rest.
 * Sections that were already composed when the page opened keep the animation
 * they started - the gate is read once, not on every scroll frame.
 */
@Composable
fun Modifier.sectionReveal(ordinal: Int, entranceKey: Any? = null): Modifier {
    if (ExpressiveMotion.speed == MotionStyle.INSTANT) return this

    val entranceOpen = LocalInfoEntranceOpen.current
    // Read once, when this section is first composed. If the gate closes while a
    // revealed section is still animating, re-reading it would cancel that spring
    // half way through; a section that was already animating keeps its answer.
    val animate = remember(entranceKey) { entranceOpen }
    var played by rememberSaveable(entranceKey) { mutableStateOf(false) }
    val progress = remember(entranceKey) {
        Animatable(sectionRevealStart(played, animate))
    }
    val resumed = rememberIsResumed()
    LaunchedEffect(entranceKey, resumed) {
        if (!resumed) return@LaunchedEffect
        if (progress.value >= 1f) {
            played = true
            return@LaunchedEffect
        }
        if (!animate) {
            played = true
            return@LaunchedEffect
        }
        if (!played) {
            delay((ordinal.coerceIn(0, MAX_STAGGERED_SECTIONS) * STAGGER_MILLIS).toLong())
        }
        // Marked before the spring rather than after it: a card can be scrolled out
        // from under a running animation, and one that comes back should know its
        // entrance is over instead of starting it again.
        played = true
        progress.animateTo(1f, ExpressiveMotion.DefaultSpatial)
    }

    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * REVEAL_RISE.toPx()
    }
}

/**
 * The highest section ordinal a first open staggers.
 *
 * Seven, because the first card is ordinal one - the hero is item zero and belongs
 * to the page's own entrance rather than to this stagger - and the last delayed
 * section then lands at 294ms ([MAX_STAGGERED_SECTIONS] x [STAGGER_MILLIS]). Past
 * that the delay between the first and the last is longer than the animation
 * itself, and a page that trickles reads as slow rather than as sequenced - so the
 * tail arrives together.
 */
private const val MAX_STAGGERED_SECTIONS = 7

/** The gap between one section's entrance and the next. */
private const val STAGGER_MILLIS = 42

/** How far a section rises as it comes in, in the draw phase. */
private val REVEAL_RISE = 20.dp

/**
 * A number that counts up to its value, once per title.
 *
 * The Info page states its score in a chip over the artwork, and a chip that reads
 * "87%" from the first frame is a label rather than a measurement - it appears with
 * the page, before the reader has looked at it, and gives no sign that anything was
 * counted. Counting it in on the page's own settle spring is the same kind of motion
 * the sections around it use, and it is what makes the number read as the *result*
 * of the page having loaded.
 *
 * Four constraints, each of which was a way to get this wrong:
 *
 * - the target is a `Float` in the `Animatable` and rounded on the way out, because
 *   an integer spring stops short of its last step and leaves "86%" on a score of
 *   87;
 * - the spring is `SettleSpatial`, not `DefaultSpatial`: an overshooting count
 *   briefly reads 88 or 89 on a score of 87, and a number the reader is meant to
 *   trust must not show a value that never existed. This is the same rule
 *   `AnimatedCounter` enforces with `FastEffectsInt`; the score keeps the spatial
 *   weight without the false frames;
 * - `played` is `rememberSaveable` and keyed on the title, for the same reason
 *   [sectionReveal] is: a recycled list item would otherwise re-count a number the
 *   reader has already watched arrive, and a new title under the same item would
 *   not count at all;
 * - it is read through a `derivedStateOf` so the *value* only changes when the
 *   rounded integer does - the `Animatable` ticks on every frame, and this is the
 *   one place in the page where a frame of motion has to recompose something
 *   (text cannot be drawn in the draw phase).
 */
@Composable
internal fun rememberCountingUp(target: Int, entranceKey: Any?): State<Int> {
    val animate = ExpressiveMotion.speed != MotionStyle.INSTANT && target > 0
    var played by rememberSaveable(entranceKey) { mutableStateOf(false) }
    val counter = remember(entranceKey) {
        Animatable(if (animate && !played) 0f else target.toFloat())
    }
    val resumed = rememberIsResumed()
    LaunchedEffect(entranceKey, target, animate, resumed) {
        if (!resumed) return@LaunchedEffect
        played = true
        if (animate) {
            counter.animateTo(target.toFloat(), ExpressiveMotion.SettleSpatial)
        } else {
            counter.snapTo(target.toFloat())
        }
    }
    return remember(counter) { derivedStateOf { counter.value.roundToInt() } }
}

/**
 * The handover between the hero's title lockup and the docked bar, as shares of
 * the Info page's collapse.
 *
 * These three live together, in one file, because they are one gesture split across
 * two: the lockup fades out across `START..END` and the bar fades in at [DOCKED_BAR_AT],
 * which sits inside that window. Changing one without the others is what would put
 * a half-strength title on screen behind a bar that is already showing the same
 * title - a bug nothing else in the app can catch, since it is a relationship
 * between two numbers in two files rather than a rule either one breaks alone.
 *
 * The window starts at half rather than at zero so the lockup keeps full strength
 * while it is still the only thing on screen, and ends at 0.8 because by then the
 * poster's top edge is reaching the bar's band.
 */
internal const val LOCKUP_FADE_FROM = 0.5f

internal const val LOCKUP_FADE_TO = 0.8f

/**
 * The lockup's opacity at a share of the collapse.
 *
 * Before [LOCKUP_FADE_FROM] the lockup is the page's only title and stays solid;
 * from there to [LOCKUP_FADE_TO] it hands over to the docked bar, which arrives at
 * [DOCKED_BAR_AT]. This was only documented for a while - the three constants
 * existed, the bar used one, and nothing read the fade - so the title stayed at
 * full strength behind the bar that was already showing the same words.
 */
internal fun lockupAlpha(collapse: Float): Float =
    ((LOCKUP_FADE_TO - collapse) / (LOCKUP_FADE_TO - LOCKUP_FADE_FROM))
        .coerceIn(0f, 1f)

/** Past this share of the collapse, the docked bar is the way out of the page. */
internal const val DOCKED_BAR_AT = 0.55f

/**
 * The layer scale a parallaxed cover needs so its top edge stays covered.
 *
 * Both parallax layers (the hero's artwork, the page backdrop) are scaled about
 * their centre and translated *down* as the page collapses. A fixed over-cover
 * scale only covers half its excess on the top side, so once the downward shift
 * passes that half, a strip of the box's background opens along the top edge:
 * the hero's 1.06 scale covers 13dp of a 430dp hero against a 34dp shift, and
 * the backdrop's 1.01 against a 38dp shift on a full-screen box left a flat
 * surface band growing to roughly 34dp at the top of the page. The scale must
 * therefore be derived from the shift it has to absorb, per frame, in the draw
 * phase where both numbers already live: `1 + 2 * shift / height` is the scale
 * whose top over-cover exactly equals the shift, and [base] remains the floor
 * for the rounding row `Crop` can land a pixel short at rest.
 */
internal fun parallaxCoverScale(base: Float, shiftPx: Float, heightPx: Float): Float {
    if (heightPx <= 0f) return base
    return maxOf(base, 1f + 2f * shiftPx / heightPx)
}
