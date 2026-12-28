package com.anisequel.ui.components.expressive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.DurationBasedAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Standardized Material 3 Expressive motion tokens and physics specifications.
 * Defines consistent stiffness and damping ratios for spatial and effects motion.
 *
 * ## Use these, do not re-declare the numbers
 *
 * Every spring in the app is meant to be one of the six tokens below. Inline
 * `spring(...)` literals had crept in at a dozen call sites, and the ones that
 * mattered were all re-deriving a token that already existed - `AnimatedCounter`
 * spelled out `FastSpatial`'s exact stiffness and damping, and three files
 * spelled out `DefaultSpatial`. The result was motion that looked deliberate
 * and behaved inconsistently: two components animating the same interaction
 * with two different curves because neither was reading the shared token.
 *
 * New tokens are fine to add, but a call site that needs one should name it.
 *
 * The press gestures that read these tokens live in `PressModifiers.kt`: they are
 * `Modifier` extensions rather than motion constants, and keeping them here put
 * this file past the 700-line ceiling once the sixth style landed. They stayed in
 * the same package on purpose, so every `import ...expressive.bouncyPress` still
 * resolves and no call site had to move.
 */
object ExpressiveMotion {

    /**
     * How the app's custom springs and fades are scaled. Set once per theme
     * change in [com.anisequel.ui.theme.AniSequelTheme]. The Material
     * `MotionScheme` covers M3 components' built-in motion; this value covers
     * the tokens the app itself drives (route transitions, list item fades,
     * press feedback, and the morph loops).
     *
     * Snapshot state rather than a plain `var`, because every token below reads it
     * and the setting that writes it is live in Settings. As a `var` it was
     * invisible to composition: a read subscribes to nothing, so the app kept the
     * physics it was composed with and the Motion style switch only reached
     * whatever recomposed next. `Modifier.sectionReveal` is where that showed -
     * [MotionStyle.INSTANT] drops its entire entrance animation, and it can only
     * drop it if the composable reading this is invalidated when it changes.
     */
    var speed: com.anisequel.data.repository.MotionStyle by mutableStateOf(
        com.anisequel.data.repository.MotionStyle.DEFAULT
    )

    /** Snappy spatial spring for quick taps and micro-interactions. */
    val FastSpatial: FiniteAnimationSpec<Float> get() =
        spatial()

    /** Default spatial spring with fluid overshoot for smooth layout adaptations. */
    val DefaultSpatial: FiniteAnimationSpec<Float> get() =
        spatial(expressiveDamping = 0.65f, expressiveStiffness = Spring.StiffnessMediumLow)

    /**
     * A spatial spring that arrives and stays.
     *
     * For a distance where crossing the target is a glitch rather than a flourish.
     * The cover viewer's artwork grows from a poster-sized rectangle to the whole
     * display, and [DefaultSpatial]'s overshoot carried it a few percent *past* that
     * frame and back - a picture that grew larger than the screen and then shrank
     * onto it, which read as the viewer failing to settle. Same stiffness as the
     * expressive styles, no bounce: layout still moves, it just stops where it was
     * asked to.
     */
    val SettleSpatial: FiniteAnimationSpec<Float> get() =
        spatial(expressiveDamping = Spring.DampingRatioNoBouncy)

    /**
     * The louder spatial spring used inside a [MotionEmphasis.Hero] scope.
     *
     * Hero moments - the Home greeting, the Wrap-Up headline - are allowed one
     * visible flourish, while dense list and settings screens stay quiet. The
     * difference is a local scope ([LocalMotionEmphasis]) rather than a second
     * global dial: `SMOOTH` and `SNAPPY` still answer with their calm
     * no-overshoot springs, and `INSTANT` still snaps, because accessibility
     * beats flourish. The expressive styles get a higher bounce and a slightly
     * slower settle than their standard token.
     */
    val HeroSpatial: FiniteAnimationSpec<Float> get() =
        spatial(hero = true)

    /** The effects counterpart to [HeroSpatial] - still non-overshooting. */
    val HeroEffects: FiniteAnimationSpec<Float> get() =
        effects(stiffness = Spring.StiffnessMediumLow)

    /** Bouncy spatial spring for celebratory interactions, buttons, and icon reveals. */
    val BouncySpatial: FiniteAnimationSpec<Float> get() =
        spatial(expressiveStiffness = Spring.StiffnessLow)

    /** Super bouncy spring with noticeable playful oscillation for hero moments. */
    val SuperBouncy: FiniteAnimationSpec<Float> get() =
        spatial(expressiveDamping = Spring.DampingRatioHighBouncy, expressiveStiffness = Spring.StiffnessVeryLow)

    /** Fast effects spring for smooth color and opacity transitions without overshoot. */
    val FastEffects: FiniteAnimationSpec<Float> get() =
        effects(stiffness = Spring.StiffnessMedium)

    /** Default effects spring for state fades and container transitions. */
    val DefaultEffects: FiniteAnimationSpec<Float> get() =
        effects(stiffness = Spring.StiffnessMediumLow)

    /**
     * The colour counterpart to [FastEffects].
     *
     * `animateColorAsState` takes an `AnimationSpec<Color>`, so the `Float`
     * tokens above cannot be passed to it at all - which is why seven colour
     * animations had each grown their own bare `spring()` call.
     *
     * Deliberately `NoBouncy`: a spring interpolates `Color` componentwise
     * through `Ulerp`, and an overshooting spring drives individual channels past
     * their endpoints on the way down. A colour that overshoots is not a colour
     * on the way to another colour - it can render out of gamut. A two-state
     * selection change wants a fast, non-overshooting curve.
     */
    val FastColorEffects: FiniteAnimationSpec<Color> get() =
        colorEffects(stiffness = Spring.StiffnessMedium)

    /**
     * The colour transition for a whole scheme.
     *
     * When the anime layer opens, every role moves at once - primary, containers,
     * surfaces, outlines. Snapping them is what made the recolour read as a flash
     * followed by the sheet arriving; Material You cross-fades the wallpaper
     * palette instead. This is the slower of the two colour tokens because it is
     * moving an entire screen's worth of roles rather than one control's state,
     * and it stays `NoBouncy` for the same reason as [FastColorEffects]: an
     * overshooting channel can leave the sRGB cube.
     *
     * Under [MotionStyle.INSTANT] the shared [colorEffects] helper returns `snap()`,
     * so the whole scheme still changes in one frame when the reader has asked for
     * no motion.
     */
    val ThemeColorEffects: FiniteAnimationSpec<Color> get() =
        colorEffects(stiffness = Spring.StiffnessLow)

    /**
     * The colour transition for the large surfaces of a scheme.
     *
     * Slower than [ThemeColorEffects] on purpose. When the anime layer opens, the
     * accent, the containers and the page all change at once; on one stiffness they
     * arrive together, which reads as a cross-fade of a single flat image. The softer
     * spring here lets the large areas trail the accent by a fraction of a second, so
     * the recolour arrives as the app *taking on* the colour - accent first, then the
     * page settling under it.
     *
     * No delay is involved, deliberately: a delay can arrive in the wrong order when a
     * second recolour interrupts the first, while two springs simply settle at their
     * own rates. [MotionStyle.INSTANT] still snaps both through [colorEffects], so a
     * reader who asked for no motion gets one frame.
     *
     * `NoBouncy` for the same reason as [ThemeColorEffects]: an overshooting channel in
     * a `Color` spring can leave the sRGB cube.
     */
    val SurfaceColorEffects: FiniteAnimationSpec<Color> get() =
        colorEffects(stiffness = Spring.StiffnessVeryLow)

    /**
     * The press spring shared by every press gesture below.
     *
     * One token rather than a literal per gesture, so `bouncyPress` and
     * `expressiveHoldGesture` cannot drift into feeling like two different
     * buttons. Previously each spelled out its own `spring(...)`, so a change
     * to the feel of one press had to be remembered in the other.
     *
     * Kept as the symmetric default so any call site still reading it keeps its
     * current behaviour. New press work should use [PressSpatialIn] and
     * [PressSpatialOut] together, which is the pair that actually feels like a
     * press rather than a fade.
     */
    val PressSpatial: FiniteAnimationSpec<Float> get() =
        spatial(expressiveDamping = Spring.DampingRatioMediumBouncy, expressiveStiffness = Spring.StiffnessMedium)

    /**
     * Going *down*: tight, and explicitly no overshoot.
     *
     * A spring's overshoot is a thing it does on the way **back** to rest. On the
     * way down it would show as the element briefly passing *below* the pressed
     * scale and recovering — a flicker at the exact moment the finger lands,
     * which is the one instant the eye is already tracking. So this half is
     * `NoBouncy` and moderately stiff: down fast, straight to the target.
     */
    val PressSpatialIn: FiniteAnimationSpec<Float> get() =
        spatial(
            noOvershoot = true,
            expressiveDamping = Spring.DampingRatioNoBouncy,
            // `High`, not `Medium`: the press is the frame the finger is watching,
            // and at Medium the squash was still arriving after the touch had
            // landed. The release keeps its calmer, bouncier spring, so the pair
            // reads as "down now, up with a little flourish" rather than one
            // symmetric fade.
            expressiveStiffness = Spring.StiffnessHigh
        )

    /**
     * Coming *back up*: past rest, then settle. This is the bounce.
     *
     * ## Why two tokens rather than one spring with a `bounce` argument
     *
     * Compose has a `bounce` parameter on `spring()` that governs overshoot only
     * on the return, which is exactly this effect. **It does not exist in the
     * Compose version this project pins** — the build fails with *"No parameter
     * with name 'bounce' found"* — so the asymmetry is expressed the other way
     * round instead: two separate specs, chosen by direction at the call site.
     *
     * The mechanism is equivalent. This one is `LowBouncy`, so *its* return leg
     * overshoots past rest; [PressSpatialIn] is `NoBouncy`, so *its* travel down
     * cannot flicker below the pressed scale. A press only ever runs one spec or
     * the other, so neither half ever sees the other's overshoot.
     *
     * `LowBouncy` (0.75) rather than `MediumBouncy` (0.5) deliberately. Past
     * about the midpoint the return starts feeling like the button is being
     * thrown at the user, and a control that overshoots visibly on every tap is
     * tiring over a long session.
     *
     * `SMOOTH` and `SNAPPY` are `NoBouncy` by design and `INSTANT` snaps, so on
     * those styles a press behaves exactly as it always has. `FLOATY` and `DREAMY`
     * keep their softer stiffness but still answer [PressSpatialIn] with
     * `NoBouncy` - see the `noOvershoot` argument of [spatial] for why that half
     * cannot be allowed to take the style's bounce.
     */
    val PressSpatialOut: FiniteAnimationSpec<Float> get() =
        spatial(
            expressiveDamping = Spring.DampingRatioLowBouncy,
            expressiveStiffness = Spring.StiffnessMediumLow
        )

    /**
     * The spatial counterpart for `IntOffset`-based placement motion.
     *
     * List item add/remove animations in [androidx.compose.foundation.lazy.LazyItemScope.animateItem]
     * take an `AnimationSpec<IntOffset>`, so the placement spring the dashboard
     * was spelling out inline needs its own typed token. `FiniteAnimationSpec`
     * is generic on the target type, so a `Float` token cannot be passed.
     */
    val DefaultSpatialOffset: FiniteAnimationSpec<IntOffset> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMediumLow)
            )
            // Quicker than Smooth, and still no overshoot: a list item has to be at
            // rest to be read.
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = 0.65f),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMediumLow)
            )
            // The slow end of the scale: visibly softer than Chill, on purpose.
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * The [FastSpatial] counterpart for `IntOffset`-based slides.
     *
     * `slideIntoContainer`, `slideOutOfContainer`, `slideInVertically` and
     * `slideOutVertically` all take a `FiniteAnimationSpec<IntOffset>`, so the
     * `Float` tokens cannot be passed to them and the routes had only
     * [DefaultSpatialOffset] to reach for. That token is the calm one on purpose
     * - it is the spring a list item settles into place with - and a whole page
     * moving on it is still travelling when the next tap lands. Two quick tab
     * taps then put two half-finished slides on screen at once and the second
     * reads as a stutter rather than as a switch.
     *
     * Same physics as [FastSpatial]: a page should arrive as quickly as a press
     * resolves. Pushes and pops keep [DefaultSpatialOffset]; this is for moves
     * the reader can chain faster than the animation.
     */
    val FastSpatialOffset: FiniteAnimationSpec<IntOffset> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioMediumBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * Item appearance and disappearance for lazy list items.
     *
     * `LazyItemScope.animateItem` takes `fadeInSpec`/`fadeOutSpec` parameters
     * of type `FiniteAnimationSpec<Float>`. The dashboard had inlined
     * `DampingRatioMediumBouncy`/`StiffnessMedium` for the entrance — which
     * is exactly `FastSpatial` — and a separate `FastEffects`-like spring for the
     * exit. This pair pins both types together.
     */
    val ListItemFadeIn: FiniteAnimationSpec<Float> get() =
        effects(stiffness = Spring.StiffnessMedium)

    val ListItemFadeOut: FiniteAnimationSpec<Float> get() =
        effects(stiffness = Spring.StiffnessMedium)

    /**
     * The [FastSpatial] counterpart for `IntSize`-based expansion.
     *
     * `AnimatedVisibility`'s `expandVertically`, `shrinkVertically`,
     * `expandHorizontally` and `shrinkHorizontally` all take
     * `FiniteAnimationSpec<IntSize>` - the size being revealed or hidden, which
     * is why the hidden-sequels section can pass this token straight to
     * `expandVertically`. The note here used to say `IntOffset`; that is the type
     * `slideInVertically` takes, a different mechanism, and the claim sent a
     * reader after the wrong token. `FastSpatial` is the right physics: a section
     * growing open should be as quick as a press, not as slow as a list item
     * settling.
     */
    val FastSpatialSize: FiniteAnimationSpec<IntSize> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioMediumBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * Selected-tab and selected-segment scale.
     *
     * Three segmented controls and one chip rendered their selection scale
     * animation with the same inline `DampingRatioLowBouncy` +
     * `StiffnessMediumLow` spring; this is that physics, as a token.
     */
    val SelectionScale: FiniteAnimationSpec<Float> get() =
        spatial(expressiveDamping = Spring.DampingRatioLowBouncy, expressiveStiffness = Spring.StiffnessMediumLow)

    /**
     * The [FastSpatial] counterpart for `animateIntAsState`.
     *
     * Same physics, different type parameter: an `AnimationSpec<Float>` is not
     * an `AnimationSpec<Int>`, so the counter cannot be animated with the `Float`
     * token and needed its own - which it did not have, and so spelled the
     * numbers out inline instead.
     */
    val FastSpatialInt: FiniteAnimationSpec<Int> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioMediumBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * The [effects] counterpart for `animateIntAsState` - a count that may not
     * overshoot the number it is counting to.
     *
     * [FastSpatialInt] is the right spring for a position or a size, where a few
     * units past the target read as weight. A count is not a position. A spring on
     * an `Int` interpolates the number itself, so on `CHILL` and the softer styles
     * the counter visibly ticked past the true value and back - a like going
     * 41 -> 43 -> 41, a completed total briefly claiming a title the reader does
     * not have. No frame of that overshoot is true, so a count takes the effects
     * spring instead: non-overshooting on every style, and `snap()` under
     * `INSTANT` like every other token.
     */
    val FastEffectsInt: FiniteAnimationSpec<Int> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * The [FastSpatial] counterpart for `animateDpAsState` (corner radius and elevation).
     */
    val FastSpatialDp: FiniteAnimationSpec<Dp> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioMediumBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = MotionStudioRuntime.damping(base = Spring.DampingRatioLowBouncy),
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * The [SettleSpatial] counterpart for `animateDpAsState`.
     *
     * For a `Dp` that has a hard lower bound the bouncier [FastSpatialDp] cannot
     * honour. The Info page's backdrop blur is the case that exposed it: a spring
     * back to `0.dp` spends a few frames below zero, and `Modifier.blur` may not
     * receive a negative radius. The old code tested `radius > 0.dp` every frame,
     * so the blur layer was removed on the undershoot and re-added on the way back
     * - a one-frame flicker at the end of the cross-fade. No overshoot means a
     * radius reaches zero and stays there.
     */
    val SettleSpatialDp: FiniteAnimationSpec<Dp> get() =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * Material 3's loading-indicator morph spring: 650ms step rhythm with
     * `dampingRatio = 0.6`, `stiffness = 200`, and
     * `visibilityThreshold = 0.1f`.
     *
     * This is pinned to the library's own numbers rather than to one of the
     * app's style springs. The pull-to-refresh figure is reproducing the M3
     * `LoadingIndicator` clock, and the surrounding loop already gates itself on
     * `MotionStyle.INSTANT`, off-screen visibility and resume, so it does not
     * need a second style lookup here. Kept as a token so the literals live
     * beside every other spring instead of inline in the renderer.
     */
    val RefreshMorphSpatial: FiniteAnimationSpec<Float> get() = spring(
        dampingRatio = 0.6f,
        stiffness = 200f,
        visibilityThreshold = 0.1f
    )

    /**
     * The linear fill for the card hold gesture.
     *
     * The duration is the reader's configured hold length, so this is a
     * duration-taking helper rather than a single fixed spec. Keeping the
     * easing here stops the hold from quietly acquiring a different curve from
     * the progress it fills.
     */
    fun holdFill(durationMillis: Int): FiniteAnimationSpec<Float> =
        linearLoop(durationMillis)

    /**
     * One linear turn of the wavy slider's phase clock. Duration is the
     * remaining share of the cycle, so it is computed by the caller.
     */
    fun waveTurn(durationMillis: Int): FiniteAnimationSpec<Float> =
        linearLoop(durationMillis)

    /**
     * A constant-speed linear loop with the caller's duration.
     *
     * Shimmer, banner drift, wavy rings/progress and the refresh clocks are all
     * periodic sweeps whose visual meaning depends on constant speed. Keeping
     * the easing here means those loops share one definition instead of each
     * spelling out its own `tween(..., easing = LinearEasing)`.
     */
    fun linearLoop(durationMillis: Int): DurationBasedAnimationSpec<Float> = tween(
        durationMillis = durationMillis,
        easing = LinearEasing
    )

    /**
     * The empty-state orb's slow morph loop.
     *
     * This is the one spec in the file that is not a spring, for a mechanical
     * reason rather than a stylistic one. `infiniteRepeatable` takes a
     * *duration-based* spec - `tween`, `keyframes` - and a spring is not one: it
     * has no duration, it ends when the motion settles, and a repeat needs a
     * length. Extrapolating a spring would also overshoot past the morph's
     * endpoints, where the outline is no longer either shape. So the cycle is
     * keyframes with a rest at each end: the orb holds its clover, deforms into
     * the soft burst, holds that, and comes back. The rests are the part that
     * makes it read as breathing rather than as a loading spinner that never
     * lands.
     *
     * `MotionStyle.INSTANT` never reaches this spec: [ExpressiveEmptyOrb]
     * composes the static orb instead. `SMOOTH` and `CHILL` share the cycle,
     * because this is ambient artwork nobody is touching - the styles differ in
     * the interactions, not in a shape that is already at rest.
     */
    val OrbMorph: InfiniteRepeatableSpec<Float> get() = infiniteRepeatable(
        animation = keyframes {
            durationMillis = OrbMorphRestMillis + OrbMorphTravelMillis
            0f at 0
            0f at OrbMorphRestMillis
            1f at OrbMorphRestMillis + OrbMorphTravelMillis using FastOutSlowInEasing
        },
        repeatMode = RepeatMode.Reverse
    )

    /**
     * The one `Float` spatial spring, resolved against the reader's motion style.
     *
     * Every spatial token is this shape: INSTANT snaps, SMOOTH and SNAPPY are both
     * non-overshooting and differ only in stiffness, and only CHILL takes the
     * expressive damping and stiffness the caller passes. That is deliberate - the
     * styles are a single dial the whole app turns together, so a branch added here
     * changes every spring in the app at once, and a branch added at a call site is
     * the drift this file exists to prevent.
     *
     * [noOvershoot] is the one escape hatch, and only [PressSpatialIn] uses it. The
     * softer styles would otherwise hand *every* spring their own `LowBouncy`, which
     * made the press-down spring identical to the release spring - so the squash
     * dipped below its target on the landing frame, and on Floaty the two halves of a
     * press became the same motion. Keeping the style's stiffness while pinning its
     * damping to `NoBouncy` is what lets a soft style stay soft without flickering
     * under the finger.
     */
    private fun spatial(
        noOvershoot: Boolean = false,
        hero: Boolean = false,
        expressiveDamping: Float = Spring.DampingRatioMediumBouncy,
        expressiveStiffness: Float = Spring.StiffnessMedium
    ): FiniteAnimationSpec<Float> =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            // Stiffer than Smooth and still NoBouncy: the "feels immediate, but
            // still moves" style. Every spatial token reads this branch, so the
            // whole app's feel changes together.
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = MotionStudioRuntime.damping(
                    base = if (hero) Spring.DampingRatioHighBouncy else expressiveDamping,
                    noOvershoot = noOvershoot
                ),
                stiffness = MotionStudioRuntime.stiffness(
                    if (hero) Spring.StiffnessMediumLow else expressiveStiffness
                )
            )
            // Softer and slower than Chill on every axis, with a low bounce that
            // reads as floating rather than as a wobble. `noOvershoot` keeps the
            // slow stiffness and drops the bounce for the press-down half.
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = MotionStudioRuntime.damping(
                    base = if (hero) {
                        Spring.DampingRatioMediumBouncy
                    } else {
                        Spring.DampingRatioLowBouncy
                    },
                    noOvershoot = noOvershoot
                ),
                stiffness = MotionStudioRuntime.stiffness(
                    if (hero) Spring.StiffnessMedium else Spring.StiffnessLow
                )
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = MotionStudioRuntime.damping(
                    base = if (hero) {
                        Spring.DampingRatioMediumBouncy
                    } else {
                        Spring.DampingRatioLowBouncy
                    },
                    noOvershoot = noOvershoot
                ),
                stiffness = MotionStudioRuntime.stiffness(
                    if (hero) Spring.StiffnessMediumLow else Spring.StiffnessVeryLow
                )
            )
        }

    /**
     * The `Float` effects spring - alpha and progress, the half that must not
     * overshoot even in the expressive styles.
     *
     * Kept apart from [spatial] because a fade that bounces past opaque and back is
     * a visible flicker, whatever the motion style. Only the stiffness varies.
     */
    private fun effects(
        stiffness: Float
    ): FiniteAnimationSpec<Float> =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            // Effects are the non-overshooting half on every style; Snappy only
            // moves them faster.
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            // `CHILL` and the tokens are one spring: the effects tokens are the
            // calm half of the pair, even in the expressive style. NoBouncy keeps
            // alpha and colour from overshooting their target.
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(stiffness)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }

    /**
     * The [effects] spring for a `Color` target, so a colour token can be aimed at
     * the same feel as the alpha beside it.
     *
     * A separate function rather than a generic one because `spring` for `Color`
     * resolves through a different type than the `Float` overload, and the whole
     * point of these tokens is that a call site never has to think about which.
     */
    private fun colorEffects(
        stiffness: Float
    ): FiniteAnimationSpec<Color> =
        when (speed) {
            com.anisequel.data.repository.MotionStyle.INSTANT -> snap()
            com.anisequel.data.repository.MotionStyle.SMOOTH -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessMedium)
            )
            com.anisequel.data.repository.MotionStyle.SNAPPY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessHigh)
            )
            com.anisequel.data.repository.MotionStyle.CHILL -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(stiffness)
            )
            com.anisequel.data.repository.MotionStyle.FLOATY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessLow)
            )
            com.anisequel.data.repository.MotionStyle.DREAMY -> spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = MotionStudioRuntime.stiffness(Spring.StiffnessVeryLow)
            )
        }
}

/**
 * How loud the motion in a subtree is allowed to be.
 *
 * The global [ExpressiveMotion.speed] preference turns motion up or down for the
 * whole app. This is a local, per-subtree override for the handful of hero
 * moments that should read louder than the dense screens around them - the Home
 * greeting, the Wrap-Up headline - without making every list row bounce. Dense
 * surfaces never provide a scope and keep [Standard].
 */
enum class MotionEmphasis {
    Standard,
    Hero
}

/**
 * The current subtree's motion emphasis. Defaults to [MotionEmphasis.Standard],
 * so a dense screen is quiet unless it explicitly opts in.
 */
val LocalMotionEmphasis = compositionLocalOf { MotionEmphasis.Standard }

/**
 * The spatial spec for a control in the current emphasis scope.
 *
 * `standard` lets a quiet screen pass its own token (for example
 * [ExpressiveMotion.SelectionScale]); inside a [MotionEmphasis.Hero] scope the
 * louder [ExpressiveMotion.HeroSpatial] wins. Both still resolve through
 * [ExpressiveMotion.speed], so `INSTANT` snaps even a hero.
 */
@Composable
fun expressiveSpatialSpec(
    standard: () -> FiniteAnimationSpec<Float> = { ExpressiveMotion.FastSpatial }
): FiniteAnimationSpec<Float> =
    if (LocalMotionEmphasis.current == MotionEmphasis.Hero) {
        ExpressiveMotion.HeroSpatial
    } else {
        standard()
    }

/**
 * Opts its subtree into [MotionEmphasis.Hero].
 *
 * Only the two hero moments - the Home greeting and the Wrap-Up headline card -
 * wrap themselves in this. Putting it on a screen would make every row louder
 * than a dense list should be; the point is that the flourish is local.
 */
@Composable
fun HeroMotionScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMotionEmphasis provides MotionEmphasis.Hero, content = content)
}

/** Where a hero arrival starts before its spring settles at 1f. */
private const val HERO_ARRIVAL_SCALE_START = 0.94f

/**
 * The one visible flourish a [MotionEmphasis.Hero] surface gets on arrival: a
 * small scale-up read in the draw phase, on the current emphasis spec.
 *
 * Gated exactly like the other timed motion in the app - `INSTANT` starts and
 * stays at rest instead of running a scale the reader asked not to see, and a
 * paused activity waits rather than spending a paused frame clock. Finite, so
 * there is no visibility gate; a one-shot entrance finishes even if scrolled
 * away rather than leaving a card permanently at 0.94.
 */
@Composable
fun rememberHeroArrivalScale(key: Any?): State<Float> {
    val instant = ExpressiveMotion.speed == com.anisequel.data.repository.MotionStyle.INSTANT
    val resumed = com.anisequel.ui.components.rememberIsResumed()
    val scale = remember(key) {
        Animatable(if (instant) 1f else HERO_ARRIVAL_SCALE_START)
    }
    val spec = expressiveSpatialSpec()
    LaunchedEffect(key, instant, resumed) {
        if (instant) {
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        if (!resumed) return@LaunchedEffect
        scale.animateTo(1f, spec)
    }
    return scale.asState()
}

/**
 * How long the orb rests on each silhouette before the next morph. Kept beside
 * [ExpressiveMotion.OrbMorph] rather than inline so the cycle can be tuned as
 * one pair instead of two numbers that have to add up in someone's head.
 */
private const val OrbMorphRestMillis = 650
private const val OrbMorphTravelMillis = 2650
