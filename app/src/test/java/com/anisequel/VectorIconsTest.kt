package com.anisequel

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.icons.AppActionVectors
import com.anisequel.ui.components.icons.AppCustomVectors
import com.anisequel.ui.components.icons.AppExtraVectors
import com.anisequel.ui.components.icons.MotionVectors
import com.anisequel.ui.components.icons.motionGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Method

/**
 * Guards the contract every hand-authored icon in [AppCustomVectors],
 * [AppExtraVectors], [AppActionVectors] and [MotionVectors] has to keep.
 *
 * The call sites reach these icons by property, and each one is a `by lazy`
 * `ImageVector` builder with no drawable behind it, so a rename, or a
 * copy-pasted builder whose `name` or viewport was not changed, still compiles
 * and fails only as a blank or mis-scaled glyph at runtime. This pins the parts
 * the compiler cannot see - the `name` string and the 24x24 frame - by reflecting
 * over the objects, so adding an icon automatically enrols it in the check.
 *
 * A plain JVM test is enough: `ImageVector` is a pure Kotlin value type with no
 * Android framework or Compose test rule behind it.
 */
class VectorIconsTest {

    /** The icons whose geometry was redrawn; none may be renamed away. */
    private val redesigned = listOf(
        "CalendarClock",
        "CheckDouble",
        "FranchiseBranch",
        "FullscreenExpand",
        "MotionBolt",
        "MotionDream",
        "SurfaceTones"
    )

    @Test
    fun `every custom icon declares its own name and a 24x24 frame`() {
        val icons = collectIcons(AppCustomVectors) + collectIcons(AppExtraVectors) +
            collectIcons(AppActionVectors) + collectIcons(MotionVectors)

        assertTrue(
            "reflection found no icons; the objects or their accessors changed shape",
            icons.isNotEmpty()
        )

        icons.forEach { (property, icon) ->
            assertFalse(
                "$property.name must not be blank",
                icon.name.isBlank()
            )
            assertEquals(
                "$property must set name = \"$property\" so it stays identifiable",
                property,
                icon.name
            )
            assertEquals(
                "$property.defaultWidth must stay 24.dp",
                24f,
                icon.defaultWidth.value,
                0f
            )
            assertEquals(
                "$property.defaultHeight must stay 24.dp",
                24f,
                icon.defaultHeight.value,
                0f
            )
            assertEquals(
                "$property.viewportWidth must stay 24f",
                24f,
                icon.viewportWidth,
                0f
            )
            assertEquals(
                "$property.viewportHeight must stay 24f",
                24f,
                icon.viewportHeight,
                0f
            )
        }
    }

    /**
     * Six motion styles, six marks.
     *
     * The picker drew Snappy with Smooth's waves and Floaty with Chill's bolt, so two
     * of five choices wore another choice's face - and the glyph is the only part of
     * that picker which is not a word. The names are compared rather than the objects
     * because the test above pins every custom icon's `name` to its property: two
     * different names cannot be the same drawing.
     */
    @Test
    fun `every motion style has a glyph of its own`() {
        val names = MotionStyle.entries.map { style -> motionGlyph(style).name }

        assertEquals(
            "two motion styles share a glyph: $names. A reader choosing between them " +
                "is shown the same picture for both halves of the question. Give the " +
                "style its own mark in MotionVectors and map it in motionGlyph.",
            MotionStyle.entries.size,
            names.distinct().size
        )
    }

    /**
     * Two style names are not two marks.
     *
     * The distinct-name check above passed while Dreamy was still Floaty's dot
     * trail at a smaller size: the property names differed, but the drawing was
     * the same idea. Compare the path structure as well, so a future edit cannot
     * turn one choice back into a scaled copy of the other.
     */
    @Test
    fun `the two drifting styles are not one drawing at two sizes`() {
        val floaty = MotionVectors.MotionDrift.root.filterIsInstance<VectorPath>()
        val dreamy = MotionVectors.MotionDream.root.filterIsInstance<VectorPath>()

        assertFalse(
            "Dreamy is still Floaty's dot trail at a smaller size; a reader choosing " +
                "between Floaty and Dreamy is shown the same picture twice.",
            floaty.size == dreamy.size &&
                floaty.map { it.pathData.size } == dreamy.map { it.pathData.size }
        )
    }

    /**
     * The Info page closes at 19dp, where the filled Material X closes up.
     *
     * This is a shape regression rather than a preference: the filled polygon's
     * two bars meet in a tiny knot at the hero's icon size, which read as a shape
     * inside the button. The replacement is two round-capped strokes, so a future
     * "tidy" that swaps it back for `Icons.Default.Close` fails here.
     */
    @Test
    fun `the info close is a stroked cross rather than the filled Material glyph`() {
        val paths = AppCustomVectors.InfoClose.root.filterIsInstance<VectorPath>()

        assertEquals(
            "the Info close should be one path of two crossing bars",
            1,
            paths.size
        )
        val cross = paths.single()
        assertNotNull(
            "the Info close must be stroked; a filled X is the glyph that knots at 19dp",
            cross.stroke
        )
        assertEquals(
            "two moveTo/lineTo pairs are the two bars of the cross",
            4,
            cross.pathData.size
        )
    }

    /**
     * The trailer disc's play mark is its own centred glyph, not Material's
     * PlayArrow with a padding fudge: that pushed the triangle off the circle.
     */
    @Test
    fun `the trailer play action uses the centred custom glyph`() {
        assertEquals("PlayAction", AppVectorIcons.PlayAction.name)
        assertEquals("PlayAction", AppCustomVectors.PlayAction.name)
    }

    /**
     * Four settings/profile controls used to wear a Material glyph that named
     * another feature's picture: Help wore the manga book, About and Post wore a
     * quotation mark, Export wore a photo. This pins the replacements so a future
     * tidy cannot quietly point them back at those shared glyphs.
     */
    @Test
    fun `help about post and export keep their own glyphs`() {
        assertEquals("HelpMark", AppVectorIcons.SectionHelp.name)
        assertEquals("ProfileBio", AppVectorIcons.ProfileAbout.name)
        assertEquals("TextPost", AppVectorIcons.ProfilePost.name)
        assertEquals("ExportAction", AppVectorIcons.Export.name)

        assertTrue(
            "Help must not share the manga book used by Source, Chapter progress and Favourite manga",
            AppVectorIcons.SectionHelp.name != AppVectorIcons.SourceBook.name
        )
        assertTrue(
            "Profile About must not share the quotation mark used by the comment composer",
            AppVectorIcons.ProfileAbout.name != AppVectorIcons.TextQuote.name
        )
        assertTrue(
            "Export must not share the artwork image glyph",
            AppVectorIcons.Export.name != AppVectorIcons.Artwork.name
        )
    }

    @Test
    fun `the redesigned icons are all still present`() {
        val names = (collectIcons(AppCustomVectors) + collectIcons(AppExtraVectors) +
            collectIcons(AppActionVectors) + collectIcons(MotionVectors))
            .map { it.first }
            .toSet()

        redesigned.forEach { name ->
            assertTrue(
                "$name was renamed or removed; every call site refers to it by " +
                    "this exact property name",
                names.contains(name)
            )
        }
    }

    /**
     * Reads the `ImageVector`-valued properties of a Kotlin `object` through its
     * generated `getXxx()` accessors. The backing fields are not usable directly:
     * a `val by lazy` compiles to a `X$delegate` field plus a getter, not a field
     * named `X`, so the getters are the stable JVM surface.
     */
    private fun collectIcons(container: Any): List<Pair<String, ImageVector>> =
        container::class.java.declaredMethods
            .filter { it.isIconGetter() }
            .map { method ->
                val property = method.name.removePrefix("get")
                val icon = method.invoke(container) as ImageVector
                property to icon
            }

    private fun Method.isIconGetter(): Boolean =
        parameterCount == 0 &&
            name.startsWith("get") &&
            ImageVector::class.java.isAssignableFrom(returnType)
}
