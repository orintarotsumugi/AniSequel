package com.anisequel

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.theme.ExpressiveShapes as ThemeShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the shape tokens that outline every tab bar and segmented control.
 *
 * Both of these used to be `RoundedPolygon`s drawn through `toShape()`, and that
 * is what produced the eggs and blobs in the released UI: a `RoundedPolygon` is
 * authored on a *square* perimeter, and `toShape()` maps that square onto
 * whatever `Size` the layout hands it, scaling x and y independently. On a tab
 * measured 120x44, `MaterialShapes.Pill` came out as a 120x44 ellipse rather
 * than a capsule, and `pillSoft` - which pointed at `Cookie7Sided`, a
 * seven-sided cookie rather than a pill at all - stretched into the blob the
 * selected theme option was drawn as.
 *
 * `RoundedCornerShape(percent = 50)` recomputes its radius as
 * `min(width, height) / 2` on every draw, so it is a correct capsule at any
 * size and any aspect ratio - which matters because these elements are measured
 * from their labels and change width with the text and with font scale.
 *
 * This asserts the *type*, not a rendered pixel, because a plain JVM test cannot
 * rasterise a Compose outline. That is enough to fail loudly if someone swaps a
 * capsule token back to a polygon: the shapes differ in runtime type, and the
 * polygon-backed one is exactly what this test exists to keep out.
 */
class ExpressiveShapesTest {

    @Test
    fun `the tab pill is a capsule and not a stretched polygon`() {
        val pill: Shape = ExpressiveShapes.pill
        assertTrue(
            "ExpressiveShapes.pill must be a RoundedCornerShape. A RoundedPolygon " +
                "drawn via toShape() is stretched from a square perimeter to the " +
                "layout bounds, so a 'pill' on a wide, short tab renders as an " +
                "ellipse. See ExpressiveShapes.pill.",
            pill is RoundedCornerShape
        )
    }

    @Test
    fun `the segmented pill is a capsule and not a stretched polygon`() {
        val pillSoft: Shape = ExpressiveShapes.pillSoft
        assertTrue(
            "ExpressiveShapes.pillSoft must be a RoundedCornerShape. This token " +
                "used to point at Cookie7Sided, a seven-sided cookie that is not a " +
                "pill at all, and stretching it is what drew the blob on the " +
                "selected theme option.",
            pillSoft is RoundedCornerShape
        )
    }

    /**
     * The two tokens are separate names for one shape today. They are kept apart
     * because the call sites mean different things by them - the outer track of a
     * segmented bar versus its selected segment - so pinning them together here
     * is only true while both genuinely want a capsule, and this says so.
     */
    @Test
    fun `both pill tokens resolve to the same capsule geometry`() {
        assertTrue(
            "ExpressiveShapes.pill and pillSoft are both meant to be capsules; " +
                "if one has diverged, update this test deliberately rather than " +
                "letting it drift",
            ExpressiveShapes.pill::class == ExpressiveShapes.pillSoft::class
        )
    }

    /**
     * The tests above assert the token *type*. This one asserts the outline the
     * shape actually produces, at the size of a real tab, because that is the
     * property that was actually broken and the type alone does not spell it out.
     *
     * `ExpressiveTabBar` measures its tabs at 44dp tall and lets the label set
     * the width, so roughly 120x44 is what a two-letter tab gets. On those bounds
     * a capsule's corner radius must be exactly half the height - the ends are
     * semicircles - which is what "percent = 50" means in practice.
     *
     * Two things are checked:
     *
     *  - The outline is `Outline.Rounded`. A `RoundedPolygon` drawn through
     *    `toShape()` returns `Outline.Generic`, because it is an arbitrary path.
     *    So this fails outright on the old implementation, which is the bug.
     *  - The radius is 22 = 44 / 2. A `RoundedCornerShape(50.dp)` would clamp to
     *    a corner pair and read as a lozenge instead of a capsule at this height.
     */
    @Test
    fun `the pill renders as a capsule at the size of a real tab`() {
        val outline = ExpressiveShapes.pill.createOutline(
            size = Size(width = 120f, height = 44f),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f)
        )

        assertTrue(
            "the pill must produce a rounded outline, not a generic path; a " +
                "Generic outline means a RoundedPolygon is being stretched to fit " +
                "the tab bounds, which is the original bug",
            outline is Outline.Rounded
        )

        val rect = (outline as Outline.Rounded).roundRect

        assertEquals(
            "top-left corner x must be half the height for the ends to be " +
                "semicircles",
            22f, rect.topLeftCornerRadius.x, TOLERANCE
        )
        assertEquals(
            "top-left corner y must equal its x so the corner is a true circle",
            22f, rect.topLeftCornerRadius.y, TOLERANCE
        )
        assertEquals(
            "bottom-right corner x must be half the height too",
            22f, rect.bottomRightCornerRadius.x, TOLERANCE
        )
        assertEquals(
            "bottom-right corner y must equal its x",
            22f, rect.bottomRightCornerRadius.y, TOLERANCE
        )
    }

    /**
     * The same assertion for the segmented bar's inner token, at the height that
     * component actually uses. `ExpressivePolygonSegmentedBar` measures its
     * segments at 40dp, so the capsule radius is 20 rather than 22 - which is
     * also the check that the token is genuinely being re-derived per draw
     * instead of carrying one baked-in radius.
     */
    @Test
    fun `the segmented pill renders as a capsule at its own height`() {
        val outline = ExpressiveShapes.pillSoft.createOutline(
            size = Size(width = 140f, height = 40f),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f)
        )

        assertTrue(
            "pillSoft must produce a rounded outline, not a stretched path",
            outline is Outline.Rounded
        )

        val rect = (outline as Outline.Rounded).roundRect

        assertEquals("capsule radius at 40dp tall", 20f, rect.topLeftCornerRadius.x, TOLERANCE)
        assertEquals("capsule radius must be circular", 20f, rect.topLeftCornerRadius.y, TOLERANCE)
    }

    /**
     * The corner radius scale has to be ordered, or it is just four numbers.
     *
     * It is here because the app had no scale at all - sixty-four inlined
     * literals across fourteen radii - and a scale nobody checks the order of
     * stops being a scale the moment someone adds a value in the wrong place.
     */
    @Test
    fun `the corner scale uses the official Material 3 steps in order`() {
        val scale = listOf(
            "NoneCorner" to ExpressiveShapes.NoneCorner,
            "ExtraSmallCorner" to ExpressiveShapes.ExtraSmallCorner,
            "SmallCorner" to ExpressiveShapes.SmallCorner,
            "MediumCorner" to ExpressiveShapes.MediumCorner,
            "LargeCorner" to ExpressiveShapes.LargeCorner,
            "LargeIncreasedCorner" to ExpressiveShapes.LargeIncreasedCorner,
            "ExtraLargeCorner" to ExpressiveShapes.ExtraLargeCorner,
            "ExtraLargeIncreasedCorner" to ExpressiveShapes.ExtraLargeIncreasedCorner,
            "ExtraExtraLargeCorner" to ExpressiveShapes.ExtraExtraLargeCorner
        )

        scale.zipWithNext().forEach { (lower, upper) ->
            assertTrue(
                "the corner scale must increase: ${lower.first} " +
                    "(${lower.second.value}) is not smaller than ${upper.first} " +
                    "(${upper.second.value})",
                lower.second < upper.second
            )
        }
    }

    /**
     * Pins the official Material 3 corner radius scale from
     * https://m3.material.io/styles/shape/corner-radius-scale — 0 / 4 / 8 / 12 /
     * 16 / 20 / 28 / 32 / 48dp. The app used to ship a custom 6 / 10 / 14 / 18 /
     * 24 scale and hundreds of one-off literals beside it; editing either side
     * without the other now fails here and names which side moved.
     */
    @Test
    fun `the scale carries the official Material 3 values`() {
        assertEquals("NoneCorner", 0f, ExpressiveShapes.NoneCorner.value, TOLERANCE)
        assertEquals("ExtraSmallCorner", 4f, ExpressiveShapes.ExtraSmallCorner.value, TOLERANCE)
        assertEquals("SmallCorner", 8f, ExpressiveShapes.SmallCorner.value, TOLERANCE)
        assertEquals("MediumCorner", 12f, ExpressiveShapes.MediumCorner.value, TOLERANCE)
        assertEquals("LargeCorner", 16f, ExpressiveShapes.LargeCorner.value, TOLERANCE)
        assertEquals("LargeIncreasedCorner", 20f, ExpressiveShapes.LargeIncreasedCorner.value, TOLERANCE)
        assertEquals("ExtraLargeCorner", 28f, ExpressiveShapes.ExtraLargeCorner.value, TOLERANCE)
        assertEquals(
            "ExtraLargeIncreasedCorner",
            32f,
            ExpressiveShapes.ExtraLargeIncreasedCorner.value,
            TOLERANCE
        )
        assertEquals(
            "ExtraExtraLargeCorner",
            48f,
            ExpressiveShapes.ExtraExtraLargeCorner.value,
            TOLERANCE
        )
    }

    @Test
    fun `the theme wires every Material 3 shape slot available in the pinned library`() {
        val slots = listOf(
            "extraSmall" to (ThemeShapes.extraSmall to 4f),
            "small" to (ThemeShapes.small to 8f),
            "medium" to (ThemeShapes.medium to 12f),
            "large" to (ThemeShapes.large to 16f),
            "largeIncreased" to (ThemeShapes.largeIncreased to 20f),
            "extraLarge" to (ThemeShapes.extraLarge to 28f),
            "extraLargeIncreased" to (ThemeShapes.extraLargeIncreased to 32f),
            "extraExtraLarge" to (ThemeShapes.extraExtraLarge to 48f)
        )
        slots.forEach { (name, pair) ->
            val (shape, expected) = pair
            val outline = shape.createOutline(
                size = Size(width = 100f, height = 100f),
                layoutDirection = LayoutDirection.Ltr,
                density = Density(1f)
            )
            assertTrue("$name must produce a rounded outline", outline is Outline.Rounded)
            val radius = (outline as Outline.Rounded).roundRect.topLeftCornerRadius.x
            assertEquals("$name corner radius", expected, radius, TOLERANCE)
        }
    }

    @Test
    fun `the full and none tokens carry the remaining two Material 3 steps`() {
        val fullOutline = ExpressiveShapes.full.createOutline(
            size = Size(width = 100f, height = 40f),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f)
        )
        val full: Shape = ExpressiveShapes.full
        assertTrue("full must be a RoundedCornerShape", full is RoundedCornerShape)
        assertEquals(
            "full must be a capsule at 40dp tall",
            20f,
            (fullOutline as Outline.Rounded).roundRect.topLeftCornerRadius.x,
            TOLERANCE
        )
        val noneOutline = ExpressiveShapes.none.createOutline(
            size = Size(width = 100f, height = 100f),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f)
        )
        // Compose returns a plain rectangle when every corner radius is zero,
        // rather than a rounded outline with 0 radii.
        assertTrue(
            "none must keep square corners",
            noneOutline is Outline.Rectangle
        )
    }

    /**
     * The morph helper is what a chip, a segmented segment, a pressed button and
     * a held quick-add button all call. These assertions use the real endpoints
     * those call sites use, so a broken `lerp` wiring fails here rather than as
     * a control that stays the wrong shape.
     */
    @Test
    fun `morph interpolates between its endpoint shapes`() {
        val from = ExpressiveShapes.medium
        val to = ExpressiveShapes.full
        assertEquals(
            "progress 0 must be the from shape",
            12f,
            radiusOf(ExpressiveShapes.morph(from, to, 0f), width = 120f, height = 40f),
            TOLERANCE
        )
        assertEquals(
            "the midpoint must be halfway between 12dp and the 20px capsule radius",
            16f,
            radiusOf(ExpressiveShapes.morph(from, to, 0.5f), width = 120f, height = 40f),
            TOLERANCE
        )
        assertEquals(
            "progress 1 must be the to shape",
            20f,
            radiusOf(ExpressiveShapes.morph(from, to, 1f), width = 120f, height = 40f),
            TOLERANCE
        )
    }

    /**
     * Expressive springs can overshoot their target on the bouncier motion
     * styles; the morph deliberately clamps rather than letting an overshoot
     * carry the corner back out past the destination shape.
     */
    @Test
    fun `morph clamps progress so spring overshoot cannot leave the endpoints`() {
        val from = ExpressiveShapes.medium
        val to = ExpressiveShapes.full
        assertEquals(
            "negative progress holds the from shape",
            12f,
            radiusOf(ExpressiveShapes.morph(from, to, -0.5f), width = 120f, height = 40f),
            TOLERANCE
        )
        assertEquals(
            "progress above one holds the to shape",
            20f,
            radiusOf(ExpressiveShapes.morph(from, to, 1.5f), width = 120f, height = 40f),
            TOLERANCE
        )
    }

    /**
     * The dynamic-size half of the morph: the `full` endpoint is percent-based,
     * and Compose evaluates both endpoints at the component's measured size, so
     * the same pumped morph is a true capsule at 40dp and at 80dp. A baked fixed
     * radius would stay 20 at both and stop being a capsule on a grown button.
     */
    @Test
    fun `a morph into full stays a capsule when the measured height changes`() {
        val capsule = ExpressiveShapes.morph(ExpressiveShapes.medium, ExpressiveShapes.full, 1f)
        assertEquals(
            "explicit 40dp-tall capsule",
            20f,
            radiusOf(capsule, width = 120f, height = 40f),
            TOLERANCE
        )
        assertEquals(
            "explicit 80dp-tall capsule",
            40f,
            radiusOf(capsule, width = 120f, height = 80f),
            TOLERANCE
        )
        val partial = ExpressiveShapes.morph(ExpressiveShapes.medium, ExpressiveShapes.full, 0.5f)
        assertEquals(
            "halfway between 12dp and the 40px radius at 80dp tall",
            26f,
            radiusOf(partial, width = 120f, height = 80f),
            TOLERANCE
        )
    }

    private fun radiusOf(
        shape: RoundedCornerShape,
        width: Float,
        height: Float
    ): Float {
        val outline = shape.createOutline(
            size = Size(width = width, height = height),
            layoutDirection = LayoutDirection.Ltr,
            density = Density(1f)
        )
        assertTrue("expected a rounded outline", outline is Outline.Rounded)
        return (outline as Outline.Rounded).roundRect.topLeftCornerRadius.x
    }

    private companion object {
        /**
         * Radii come back as exact halves in Compose, but the outline is built
         * through float maths, so compare with a tolerance rather than requiring
         * bit equality.
         */
        const val TOLERANCE = 0.01f
    }
}