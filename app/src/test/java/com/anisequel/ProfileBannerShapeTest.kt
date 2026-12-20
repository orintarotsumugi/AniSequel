package com.anisequel

import com.anisequel.domain.profile.ProfileBannerShape
import com.anisequel.domain.profile.ProfileBannerSizing
import com.anisequel.domain.profile.ProfileLayout
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The profile banner's shape rule, and the wire from the editor to the header.
 *
 * ## Why the heights are pinned
 *
 * The profile header used to be one fixed height for every banner, which is right
 * only for the pictures that happen to share its ratio - and a banner's ratio is
 * whatever its owner uploaded. The rule that replaced it is a pure function with
 * three named shapes and an adaptive default, so it can be pinned exactly: a
 * square banner must be as tall as the page is wide, a portrait one must be
 * taller, and an adaptive banner must be the picture's own shape at every size.
 *
 * Adapt's extremes have now been pinned three ways, which is why the rule is
 * written down in [ProfileBannerSizing]'s KDoc: a hard clamp made it a fixed
 * height in disguise (the ordinary 4:1 banner floored to 200dp at every phone
 * width), no clamp at all made it a 90dp sliver and a 2,560dp tower, and the
 * soft knees in between pass ordinary ratios through to the dp while bending
 * the extremes. The tests below pin that middle behaviour - exact inside the
 * knees, bounded and ordered outside them, continuous at the knees - so
 * neither failure can creep back wearing the other's clothes.
 *
 * ## Why the rest is a source scan
 *
 * The preference, the segmented control and the header's callback are a page, a
 * sheet and a composable apart. Removing any one of them compiles and leaves the
 * control visibly doing nothing, which is the failure this file exists to catch.
 */
class ProfileBannerShapeTest {

    private fun source(path: String): String =
        Regex("""/[*][\s\S]*?[*]/""")
            .replace(File(findProjectRoot(), path).readText()) { "" }
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

    private fun height(shape: ProfileBannerShape, widthDp: Float, image: Pair<Float, Float>) =
        ProfileBannerSizing.adaptedHeightDp(
            shape = shape,
            widthDp = widthDp,
            imageWidth = image.first,
            imageHeight = image.second
        )

    @Test
    fun `a square banner is as tall as the page is wide`() {
        assertEquals(360f, height(ProfileBannerShape.SQUARE, 360f, 0f to 0f), 0.01f)
        assertEquals(640f, height(ProfileBannerShape.SQUARE, 640f, 0f to 0f), 0.01f)
    }

    @Test
    fun `a portrait banner is taller than it is wide`() {
        val banner = height(ProfileBannerShape.PORTRAIT, 360f, 0f to 0f)

        assertEquals(450f, banner, 0.01f)
        assertTrue("the portrait preset is not portrait: $banner", banner > 360f)
    }

    @Test
    fun `a landscape banner follows sixteen by nine`() {
        assertEquals(202.5f, height(ProfileBannerShape.LANDSCAPE, 360f, 0f to 0f), 0.01f)
    }

    @Test
    fun `adapt follows the picture it is given`() {
        assertEquals(
            "a 3:2 banner is not drawn at 3:2, so the page is still choosing the crop",
            240f,
            height(ProfileBannerShape.ADAPT, 360f, 3000f to 2000f),
            0.01f
        )
        // 4:5 is the tallest ratio the knee passes untouched, but its height
        // at 360dp (450dp) is past the height knee (1.15x the width), so the
        // drawn banner bends a little short of the picture's own height:
        // still taller than square, no longer the full 450dp. A 16:9 sits
        // inside both knees and keeps its exact height, which is the common
        // case the hard clamp used to lose.
        val fourByFive = height(ProfileBannerShape.ADAPT, 360f, 1200f to 1500f)
        assertTrue(
            "a 4:5 upload should bend just past the height knee, not pass " +
                "through or crash into a wall: $fourByFive",
            fourByFive in 420f..435f
        )
        assertEquals(
            202.5f,
            height(ProfileBannerShape.ADAPT, 360f, 1920f to 1080f),
            0.01f
        )
    }

    @Test
    fun `an adaptive panorama is softened, neither floored nor a sliver`() {
        // 4000x1000 is 4:1 - an ordinary AniList banner. Adapt used to floor
        // this to 200dp (a fixed height for the most common upload shape),
        // then to pass it through at 90dp (a sliver the avatar hangs off).
        // The soft knee lands between: wider than 3:1 still reads wider, and
        // the height is a header, not a strip.
        val banner = height(ProfileBannerShape.ADAPT, 360f, 4000f to 1000f)

        assertTrue(
            "a 4:1 panorama should draw a short header, not 90dp and not " +
                "the old 200dp floor: $banner",
            banner in 110f..135f
        )
        val aspect = ProfileBannerSizing.aspectFor(ProfileBannerShape.ADAPT, 4000f, 1000f)
        assertTrue(
            "the softened panorama ratio should sit past the 3:1 knee but " +
                "well short of 4:1: $aspect",
            aspect in 3.05f..3.4f
        )
    }

    @Test
    fun `an adaptive vertical picture is tall but bounded, at every width`() {
        // 1:4 used to draw at its honest tower - 1,440dp on a phone, 2,560dp
        // on a tablet - which is most of the picture and none of the page.
        // The height knee bends it toward a proportioned header: still the
        // tallest banner Adapt draws, still ordered (1:4 taller than 4:5),
        // and scaled by the width rather than pinned to a dp ceiling, so a
        // tablet gets a tablet's proportion of the same shape.
        val phone = height(ProfileBannerShape.ADAPT, 360f, 1000f to 4000f)
        val tablet = height(ProfileBannerShape.ADAPT, 640f, 1000f to 4000f)

        assertTrue("a 1:4 phone banner should bend below 560dp: $phone", phone < 560f)
        assertTrue(
            "a 1:4 phone banner should still tower past the 4:5 bend: $phone",
            phone > height(ProfileBannerShape.ADAPT, 360f, 1200f to 1500f)
        )
        assertTrue(
            "the tablet banner is the phone banner at tablet width, not a " +
                "fixed ceiling: $tablet vs $phone",
            tablet > phone * 1.4f && tablet < phone * 2.1f
        )
    }

    @Test
    fun `the soft knees are continuous and ordered, with no cliff`() {
        // A hard clamp's signature failure is a cliff: one dp more of upload
        // and the crop jumps. Past the knee the excess is compressed, so
        // neighbours stay neighbours - and a wider upload still draws wider.
        val atKnee = height(ProfileBannerShape.ADAPT, 360f, 3000f to 1000f)
        val pastKnee = height(ProfileBannerShape.ADAPT, 360f, 3100f to 1000f)
        assertTrue(
            "3:1 and 3.1:1 uploads should land within a few dp: $atKnee vs $pastKnee",
            kotlin.math.abs(atKnee - pastKnee) < 5f
        )
        val wider = height(ProfileBannerShape.ADAPT, 360f, 6000f to 1000f)
        assertTrue(
            "a 6:1 panorama should still draw wider (shorter) than 4:1: $wider",
            wider < height(ProfileBannerShape.ADAPT, 360f, 4000f to 1000f)
        )
        val taller = height(ProfileBannerShape.ADAPT, 360f, 1000f to 6000f)
        assertTrue(
            "a 1:6 upload should still draw taller than 1:4: $taller",
            taller > height(ProfileBannerShape.ADAPT, 360f, 1000f to 4000f)
        )
    }

    @Test
    fun `every preset is exactly as tall as its ratio at every width`() {
        // The container height is width / aspect with no knees, so a preset
        // stays itself on a narrow foldable too: landscape at 320dp is 180dp,
        // not the old 200dp floor that cropped it to a different rectangle.
        // The knees are Adapt's alone - a reader who picks Square picked a
        // square, and softening it toward the picture would unpick the choice.
        assertEquals(180f, height(ProfileBannerShape.LANDSCAPE, 320f, 0f to 0f), 0.01f)
        assertEquals(320f, height(ProfileBannerShape.SQUARE, 320f, 0f to 0f), 0.01f)
        assertEquals(400f, height(ProfileBannerShape.PORTRAIT, 320f, 0f to 0f), 0.01f)
        // And a preset ignores the picture entirely, however extreme it is:
        // the reader's shape wins over the upload's.
        assertEquals(360f, height(ProfileBannerShape.SQUARE, 360f, 4000f to 1000f), 0.01f)
        assertEquals(450f, height(ProfileBannerShape.PORTRAIT, 360f, 4000f to 1000f), 0.01f)
    }

    @Test
    fun `an unmeasured or unusable picture is a landscape banner, not a divide by zero`() {
        assertEquals(
            ProfileBannerSizing.LANDSCAPE,
            ProfileBannerSizing.aspectFor(ProfileBannerShape.ADAPT, 0f, 0f),
            0.001f
        )
        assertEquals(
            "a NaN intrinsic size - an SVG or an animated format - poisoned the ratio " +
                "instead of falling back",
            ProfileBannerSizing.LANDSCAPE,
            ProfileBannerSizing.aspectFor(ProfileBannerShape.ADAPT, Float.NaN, Float.NaN),
            0.001f
        )
        assertEquals(
            ProfileBannerSizing.FALLBACK_HEIGHT_DP,
            ProfileBannerSizing.heightDp(0f, 1f),
            0.01f
        )
    }

    @Test
    fun `storage values are unique and unknown ones fall back to adapt`() {
        assertEquals(
            ProfileBannerShape.entries.size,
            ProfileBannerShape.entries.map { it.storageValue }.distinct().size
        )
        ProfileBannerShape.entries.forEach {
            assertEquals(it, ProfileBannerShape.fromStorage(it.storageValue))
        }
        assertEquals(ProfileBannerShape.DEFAULT, ProfileBannerShape.fromStorage(null))
        assertEquals(ProfileBannerShape.DEFAULT, ProfileBannerShape.fromStorage("nolongerhere"))
        assertEquals(
            "an upgraded install must land on the adaptive banner, not on a shape it " +
                "never chose",
            ProfileBannerShape.ADAPT,
            ProfileLayout.DEFAULT.bannerShape
        )
    }

    @Test
    fun `the shape is stored, edited and applied`() {
        val preferences = source(
            "app/src/main/java/com/anisequel/data/repository/ProfileLayoutPreferences.kt"
        )
        val sheet = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileLayoutSheet.kt"
        )
        val page = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileHomeTab.kt"
        )
        val header = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderCard.kt"
        )

        assertTrue(
            "the preference is never written, so the choice is forgotten on dismiss",
            preferences.contains("setBannerShape(") &&
                preferences.contains("profile_banner_shape")
        )
        assertTrue(
            "the editor has no control for it",
            sheet.contains("profile_layout_banner_shape") &&
                sheet.contains("onBannerShape:")
        )
        assertTrue(
            "the page draws the stored shape rather than the reader's choice",
            page.contains("bannerShape = layout.bannerShape")
        )
        assertTrue(
            "the header does not take a shape at all",
            header.contains("bannerShape: ProfileBannerShape")
        )
        assertTrue(
            "the banner never learns its picture's size, so 'Adapt' can only be a guess",
            header.contains("onImageSize = { measured ->") &&
                header.contains("imageSize = measured")
        )
        assertTrue(
            "the measurement is not remembered, so a revisit still opens at the " +
                "placeholder height and animates to the picture's own",
            header.contains("BannerAspectMemory.remember(artwork, measured)")
        )
        assertTrue(
            "the measured height is not animated, so a portrait banner snaps the whole " +
                "page down the moment its pixels land",
            header.contains("animateDpAsState(")
        )
        assertTrue(
            "the header sizes from the raw ratio instead of the softened " +
                "drawing height, so Adapt's knees never reach the page",
            header.contains("adaptedHeightDp(")
        )
    }

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
