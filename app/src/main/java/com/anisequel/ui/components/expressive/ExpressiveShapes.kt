package com.anisequel.ui.components.expressive

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.max
import kotlin.math.min

/**
 * Shape tokens and utilities for Material 3 Expressive surfaces.
 *
 * Two families live here, and which one a shape comes from matters:
 *
 *  - The [RoundedPolygon] token below is *decorative*. It is authored on a
 *    square perimeter and is only used on an element that is itself square
 *    (`ExpressiveEmptyOrb`, a fixed `size(80.dp)`).
 *  - The capsule tokens are *structural* - they outline tabs and segmented
 *    controls, which are wide and short and change size with their content.
 *
 * Those two must not be mixed. See [pill].
 *
 * ## Why there is only one polygon token
 *
 * There used to be five - `orb`, `burst`, `diamond`, `cookie4` and `flower` -
 * and four of them had no call sites anywhere in the app. Every one is a `get()`
 * property that calls straight into `MaterialShapes`, so each one is a live
 * reference the shrinker has to consider reachable, and each one is a shape
 * somebody could reach for by name without ever learning the square-perimeter
 * caveat above. The token set is now the smallest set the UI actually draws
 * with; adding one back means adding a call site, not just a property.
 */
object ExpressiveShapes {
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val orb: RoundedPolygon get() = MaterialShapes.Cookie9Sided

    // --- Decorative tokens for fixed-square tiles -------------------------------
    //
    // The Settings icon tile is a fixed 34dp square, which is the one place a
    // RoundedPolygon may be drawn: it is authored on a square perimeter, so it is
    // stretched only by the aspect ratio the layout gives it - and a square is the
    // one ratio that leaves it alone. Each token below has a real call site on a
    // SectionCard tile; the rule from the top of this file holds, so a token
    // added here without a tile to draw it on is still shrinker weight.

    /** A four-sided cookie: a soft square with four rounded lobes. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val cookie: RoundedPolygon get() = MaterialShapes.Cookie4Sided

    /** A burst: a ring of soft points, which reads as a badge at tile size. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val burst: RoundedPolygon get() = MaterialShapes.Burst

    /** A diamond: a rounded rhombus. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val diamond: RoundedPolygon get() = MaterialShapes.Diamond

    /**
     * A gem: the faceted, flat-sided rhombus Material uses for a subject that
     * is being *watched* rather than drained.
     *
     * Its call site is the pull-to-refresh stage's header tile, which is a fixed
     * 40dp square - the only bounds a `RoundedPolygon` may be drawn in.
     */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val gem: RoundedPolygon get() = MaterialShapes.Gem

    /** A flower: petals around a round centre. */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val flower: RoundedPolygon get() = MaterialShapes.Flower

    /**
     * A softer burst than [burst]: the points are rounder and the silhouette
     * reads as an alert badge rather than a star. Call site: the Wrap-Up
     * milestone tiles, which cycle the decorative slots.
     */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val softBurst: RoundedPolygon get() = MaterialShapes.SoftBurst

    /**
     * A four-leaf clover: the Material loading sequence's "clover" endpoint and
     * the rounded-square relative of [flower]. Call site: the Wrap-Up trophy
     * header tile after a completed milestone.
     */
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    val clover: RoundedPolygon get() = MaterialShapes.Clover4Leaf

    /**
     * A true capsule: straight sides, semicircular ends, at any size.
     *
     * This used to be `MaterialShapes.Pill` converted through
     * `RoundedPolygon.toShape()`, which is what produced the eggs and blobs this
     * replaced. `RoundedPolygon` is authored on a square perimeter, and
     * `toShape()` maps that square onto whatever `Size` the layout happens to
     * hand it - scaling x and y independently. On a tab measured 120x44 the
     * "pill" came out as a 120x44 *ellipse*, so the selected tab was an oval
     * rather than a capsule.
     *
     * `pillSoft` was worse still: it pointed at `Cookie7Sided`, a seven-sided
     * cookie rather than a pill at all, which is the blob the selected segment
     * of the theme picker was drawn as.
     *
     * `RoundedCornerShape(percent = 50)` recomputes the corner radius as
     * `min(width, height) / 2` on every draw, so it is a correct capsule at any
     * size and any aspect ratio - which matters because these elements are
     * measured from their label and change width with it and with font scale.
     *
     * Percent rather than `RoundedCornerShape(50.dp)`: a fixed radius only
     * reads as a capsule while the box is exactly 100dp tall, and quietly stops
     * being one the moment the height or the text size changes.
     */
    val pill: RoundedCornerShape = RoundedCornerShape(percent = 50)

    /**
     * The same capsule as [pill].
     *
     * Kept as a separate name because the call sites mean different things by
     * it - the outer track of a segmented bar versus its selected segment - and
     * the two are free to diverge later. They are identical today because both
     * want a capsule, and the bug was having them be anything else.
     */
    val pillSoft: RoundedCornerShape = RoundedCornerShape(percent = 50)

    // --- The official Material 3 corner radius scale ---------------------------
    //
    // These are *numbers*, not shapes: a corner radius in dp to hand to
    // `RoundedCornerShape(...)`. Every one matches the ten-step Material 3
    // shape scale documented at
    // https://m3.material.io/styles/shape/corner-radius-scale
    //
    // The app previously invented its own 6 / 10 / 14 / 18 / 24 scale and left
    // hundreds of literals (5, 6, 10, 12, 14, 16, 18, 20, 22, 24, 26, ...) beside
    // it, which is why unrelated screens read as different shape families. The
    // official steps are 0 / 4 / 8 / 12 / 16 / 20 / 28 / 32 / 48dp plus a fully
    // rounded full shape, so UI code reads these tokens instead of inventing
    // radii. See MATERIAL3_SHAPES.md for the source table and update checklist.
    //
    // Naming them here is what stops drift coming back: a new literal cannot be
    // spelled next to an existing one without the mismatch being visible.
    //
    // `full` is deliberately absent from the dp scale - it is a percentage, not
    // a radius, and is defined below as [pill] / [full].

    /** 0dp — the `none` step. Sharp-cornered surfaces only where intended. */
    val NoneCorner = 0.dp

    /** 4dp — the `extraSmall` step. Chips, badges and dense list rows. */
    val ExtraSmallCorner = 4.dp

    /** 8dp — the `small` step. Small cards, menus and controls. */
    val SmallCorner = 8.dp

    /** 12dp — the `medium` step. Cards, list items and dialogs. */
    val MediumCorner = 12.dp

    /** 16dp — the `large` step. Panels and larger cards. */
    val LargeCorner = 16.dp

    /** 20dp — the `largeIncreased` step. Added by M3 Expressive. */
    val LargeIncreasedCorner = 20.dp

    /** 28dp — the `extraLarge` step. Prominent sheets and hero cards. */
    val ExtraLargeCorner = 28.dp

    /** 32dp — the `extraLargeIncreased` step. Added by M3 Expressive. */
    val ExtraLargeIncreasedCorner = 32.dp

    /** 48dp — the `extraExtraLarge` step. Added by M3 Expressive. */
    val ExtraExtraLargeCorner = 48.dp

    /**
     * 24dp — half of a 48dp button, the radius an indicator needs to read as a
     * capsule when it is half as tall as the control it fills.
     *
     * This is not a Material scale step and is kept as a fixed `Dp` for the few
     * call sites whose height is pinned (or which pass a `Dp` radius directly).
     * Controls that can grow - segmented bars, chips, press morphs - animate to
     * [full] instead, because a fixed radius only reads as a capsule at one
     * measured height.
     */
    val PillCorner = 24.dp

    // Ready-to-use shapes constructed from the official scale above. Declared
    // as the concrete `RoundedCornerShape` rather than `Shape` so they can be
    // handed to [morph] without a downcast; every `Shape` parameter still
    // accepts them unchanged.
    val none: RoundedCornerShape = RoundedCornerShape(NoneCorner)
    val extraSmall: RoundedCornerShape = RoundedCornerShape(ExtraSmallCorner)
    val small: RoundedCornerShape = RoundedCornerShape(SmallCorner)
    val medium: RoundedCornerShape = RoundedCornerShape(MediumCorner)
    val large: RoundedCornerShape = RoundedCornerShape(LargeCorner)
    val largeIncreased: RoundedCornerShape = RoundedCornerShape(LargeIncreasedCorner)
    val extraLarge: RoundedCornerShape = RoundedCornerShape(ExtraLargeCorner)
    val extraLargeIncreased: RoundedCornerShape = RoundedCornerShape(ExtraLargeIncreasedCorner)
    val extraExtraLarge: RoundedCornerShape = RoundedCornerShape(ExtraExtraLargeCorner)

    /**
     * The official `full` shape: fully rounded corners at any size.
     *
     * Material 3 Expressive renamed the old percentage-based pill to `full`.
     * Compose Material 3 adds `Shapes.full` in 1.6.0-alpha02, while this app is
     * pinned to material3 1.5.0, so the app owns this token until the
     * dependency moves. It is the same capsule as [pill].
     */
    val full: RoundedCornerShape = RoundedCornerShape(percent = 50)

    /**
     * The shape a control should have [progress] of the way from [from] to [to].
     *
     * Material 3 Expressive morphs a control's outline between two shapes - a
     * chip rounding into a capsule on selection, a button rounding while pressed
     * - instead of snapping between two fixed radii. This wraps Compose
     * foundation's `lerp` for [RoundedCornerShape] and is the one place that
     * morph is spelled out, so every control shares the same behaviour.
     *
     * [progress] is clamped to `0f..1f` because [ExpressiveMotion] springs can
     * overshoot their target on the bouncier motion styles. An overshoot is fine
     * for a scale but not for a lever between two outlines: past `1f` the corner
     * interpolation would run back out of the endpoint shape. Clamping keeps
     * the extreme frames at the destination rather than past it.
     *
     * The percent-based endpoints survive the morph because each corner is a
     * [CornerSize] evaluated at the component's *measured* size. So a `medium`
     * (12dp fixed) -> `full` (percent 50) morph stays a true capsule at whatever
     * height the control settles to, including one grown by the reader's
     * text-size setting, rather than baking a radius from one layout pass.
     *
     * The interpolation is written out here rather than calling Compose's own
     * `RoundedCornerShape` lerp: in Compose 1.12 that function is internal, so
     * importing it fails compilation with INVISIBLE_REFERENCE.
     */
    fun morph(
        from: RoundedCornerShape,
        to: RoundedCornerShape,
        progress: Float
    ): RoundedCornerShape {
        val t = progress.coerceIn(0f, 1f)
        return RoundedCornerShape(
            topStart = lerpCorner(from.topStart, to.topStart, t),
            topEnd = lerpCorner(from.topEnd, to.topEnd, t),
            bottomEnd = lerpCorner(from.bottomEnd, to.bottomEnd, t),
            bottomStart = lerpCorner(from.bottomStart, to.bottomStart, t)
        )
    }

    private fun lerpCorner(a: CornerSize, b: CornerSize, t: Float): CornerSize =
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val start = a.toPx(shapeSize, density)
                val end = b.toPx(shapeSize, density)
                return start + (end - start) * t
            }
        }
}

/**
 * A [State] driving the selection morph of a shape-shifting control.
 *
 * One shared progress value per control rather than a separate spring per
 * corner: a chip that rounds into a capsule and a segment whose outer and inner
 * corners move together need their corners to arrive as one shape, not as two
 * springs that finish at slightly different times.
 *
 * Under [MotionStyle.INSTANT][com.anisequel.data.repository.MotionStyle] the
 * default [ExpressiveMotion.FastSpatial] snaps, so a reader who asked for no
 * motion gets the endpoint shape in one frame.
 */
@Composable
fun rememberShapeMorphProgress(
    active: Boolean,
    label: String,
    animationSpec: FiniteAnimationSpec<Float> = ExpressiveMotion.FastSpatial
): State<Float> = animateFloatAsState(
    targetValue = if (active) 1f else 0f,
    animationSpec = animationSpec,
    label = label
)

/**
 * Converts a decorative [RoundedPolygon] to a Compose [Shape].
 *
 * Only for square, fixed-size artwork. The result is stretched to fit whatever
 * bounds it is drawn into, so it must not be used to outline a control whose
 * aspect ratio varies - use [ExpressiveShapes.pill] for those.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun expressiveShape(polygon: RoundedPolygon) = polygon.toShape()

/**
 * Writes [morph]'s outline at [progress] into [target], fitted to [size].
 *
 * Morphing is what makes the empty-state artwork "breathe" between two of
 * Material's iconic shapes. Doing this with an alpha crossfade would produce two
 * translucent shapes overlapping; a morph produces one shape that is between.
 *
 * The two endpoints are deliberately from Material's own loading-indicator
 * sequence (a soft burst and the nine-sided cookie) rather than any two shapes
 * with a pleasing silhouette. `Morph` matches curves by feature proximity, and
 * a 9-lobed cookie paired with an 8-petal flower made the intermediate frames
 * fold through themselves - the "torn clover" was not only the frozen frame the
 * old implementation shipped, it was also a pair whose vertices had no stable
 * correspondence. Adjacent shapes from the library's sequence are the pair the
 * Material team already animates between, and their curves map one to one.
 *
 * The result is centred and scaled to the *smaller* dimension, because a
 * `RoundedPolygon` is authored on a square perimeter: stretching it across a
 * wide/short box gives the ellipse surprise [ExpressiveShapes.pill] exists to
 * keep out of the app. That is also why this is only used for the orb's fixed
 * square. [scaleFraction] leaves a margin when the caller wants to draw a halo
 * behind the silhouette; without it the halo would be clipped by the orb's
 * bounds.
 *
 * ## Why this writes into a caller's [Path] instead of being a `Shape`
 *
 * It was a `Shape` (`MorphShape`), applied with `Modifier.clip(...)`, and that
 * is the bug this replaces: the silhouette never actually morphed. `clip` builds
 * a `graphicsLayer`, and a layer's outline is computed when the layer is
 * configured - not per frame. A `Shape` whose only animated read happens inside
 * `createOutline` therefore hands the layer one frozen outline, so the orb sat
 * on an arbitrary shape from the first frame and only jumped when something
 * else invalidated the layer. It looked like a torn, lopsided clover because it
 * *was* one frame of the morph, kept forever.
 *
 * Drawing the path from the draw phase instead makes the read happen where
 * Compose expects an animation to be read: only the draw pass is invalidated,
 * the silhouette is rebuilt every frame, and no shape instance has to guess
 * when it changed. [target] is rewound and rewritten in place, so callers can
 * remember one path and one matrix for the life of the composable - the same
 * allocation-free pattern `RoundedPolygon.toShape()` uses internally.
 *
 * The caller must invoke this from a draw scope (`Modifier.drawBehind`), which
 * is what makes reusing the path safe: the draw commands are recorded before
 * the next call rewinds it.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun Morph.writeSilhouette(
    progress: Float,
    size: Size,
    target: Path,
    matrix: Matrix,
    bounds: FloatArray = FloatArray(4),
    scaleFraction: Float = 1f
): Path {
    target.rewind()
    if (size.width <= 0f || size.height <= 0f) return target

    toPath(progress, target)

    // The bounds cover both ends of the morph, not this frame, so the silhouette
    // does not breathe in size while it changes shape. The buffer is a parameter
    // rather than a local so a composable drawing this every frame can remember
    // one instead of allocating four floats per frame.
    calculateBounds(bounds)
    val boundsLeft = bounds[0]
    val boundsTop = bounds[1]
    val boundsWidth = (bounds[2] - bounds[0]).coerceAtLeast(0.0001f)
    val boundsHeight = (bounds[3] - bounds[1]).coerceAtLeast(0.0001f)
    val scale = min(size.width, size.height) / max(boundsWidth, boundsHeight) *
        scaleFraction.coerceIn(0f, 1f)

    matrix.reset()
    matrix.translate(size.width / 2f, size.height / 2f)
    matrix.scale(scale, scale)
    matrix.translate(-(boundsLeft + boundsWidth / 2f), -(boundsTop + boundsHeight / 2f))
    target.transform(matrix)
    return target
}