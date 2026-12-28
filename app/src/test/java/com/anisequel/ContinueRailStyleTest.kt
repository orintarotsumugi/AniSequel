package com.anisequel

import com.anisequel.domain.ui.ContinueRailStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Continue rail has several styles and two surfaces that must agree about
 * them: Home draws them, Settings previews them, and the skeleton mirrors the
 * chosen shape while Home loads.
 *
 * None of those can be composed in a JVM unit test, so these pins read the
 * source the same way [SequelStyleSwitchTest] does: they catch a style that is
 * offered in Settings with no card branch, a style preview that drifts into
 * its own drawing, and the local turning static again - which would rebuild
 * Home and replay its opening animations on every style tap.
 */
class ContinueRailStyleTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()

    private fun code(path: String): String = source(path)
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `every style round-trips through storage and unknown values fall back`() {
        ContinueRailStyle.entries.forEach { style ->
            assertEquals(
                "storageValue must be unique and round-trip: ${style.storageValue}",
                style,
                ContinueRailStyle.fromStorage(style.storageValue)
            )
        }
        assertEquals(
            "an unknown stored value must land on the shipped poster card",
            ContinueRailStyle.DEFAULT,
            ContinueRailStyle.fromStorage("not-a-style")
        )
        assertEquals(ContinueRailStyle.POSTER, ContinueRailStyle.DEFAULT)
    }

    /**
     * Glass shipped in 3.6.0 and was removed in 3.6.1. An install that had it
     * selected still has "glass" in its preferences, so the fallback has to land
     * on the shipped poster card rather than an empty choice or a crash.
     */
    @Test
    fun `the retired glass style falls back to the poster card`() {
        assertTrue(
            "GLASS was removed from ContinueRailStyle; its storage value must be gone",
            ContinueRailStyle.entries.none { it.storageValue == "glass" }
        )
        assertEquals(
            "a stored glass preference must fall back to the default poster card",
            ContinueRailStyle.POSTER,
            ContinueRailStyle.fromStorage("glass")
        )
    }

    @Test
    fun `the style local is dynamic, not static`() {
        val locals = code("app/src/main/java/com/anisequel/ui/theme/LayoutLocals.kt")
        assertTrue(
            "LocalContinueRailStyle must use compositionLocalOf so a style tap " +
                "invalidates the cards rather than the Home root",
            locals.contains("val LocalContinueRailStyle = compositionLocalOf")
        )
        assertFalse(
            "LocalContinueRailStyle is static again - switching styles would restart Home",
            locals.contains("val LocalContinueRailStyle = staticCompositionLocalOf")
        )
    }

    @Test
    fun `the style is read inside the rail item, not the page scope`() {
        val rail = code("app/src/main/java/com/anisequel/ui/screens/nova/NovaHomePieces.kt")
        val read = rail.indexOf("style = LocalContinueRailStyle.current")
        val items = rail.indexOf("items(")
        assertTrue("NovaContinueRail no longer reads LocalContinueRailStyle", read >= 0)
        assertTrue(
            "the style read must sit inside the LazyRow item so a style tap does " +
                "not recompose the rail heading or Home around it",
            items >= 0 && read > items
        )
        assertTrue(
            "the rail still needs its item placement animation",
            rail.contains(".animateItem(")
        )
    }

    @Test
    fun `every style has a card, a skeleton and a preview height`() {
        val cards = code("app/src/main/java/com/anisequel/ui/screens/nova/NovaContinueCards.kt")
        val skeleton = code("app/src/main/java/com/anisequel/ui/screens/nova/NovaHomeSkeleton.kt")
        val preview = code("app/src/main/java/com/anisequel/ui/screens/settings/ContinueRailStylePreview.kt")
        ContinueRailStyle.entries.forEach { style ->
            assertTrue(
                "ContinueRailStyle.$style has no card branch in NovaContinueCards.kt",
                cards.contains("ContinueRailStyle.$style ->")
            )
            assertTrue(
                "ContinueRailStyle.$style has no skeleton branch so loading Home " +
                    "would jump to a different shape",
                skeleton.contains("ContinueRailStyle.$style ->")
            )
            assertTrue(
                "ContinueRailStyle.$style has no preview frame height",
                preview.contains("ContinueRailStyle.$style ->")
            )
        }
        assertTrue(
            "the wide cards no longer use the Material 3 wavy progress line",
            cards.contains("WavyProgressBar(")
        )
    }

    @Test
    fun `the Settings preview mounts the real card quietly and writes the preference`() {
        val cards = code("app/src/main/java/com/anisequel/ui/screens/nova/NovaContinueCards.kt")
        val preview = code("app/src/main/java/com/anisequel/ui/screens/settings/ContinueRailStylePreview.kt")
        val section = code("app/src/main/java/com/anisequel/ui/screens/settings/InterfaceSections.kt")
        val prefs = code("app/src/main/java/com/anisequel/data/repository/InterfacePreferences.kt")
        assertTrue(
            "the style preview stopped mounting the real NovaContinueCard",
            preview.contains("NovaContinueCard(") && preview.contains("interactive = false")
        )
        assertTrue(
            "NovaContinueCard lost the quiet mode the Settings preview asks for",
            cards.contains("interactive: Boolean = true")
        )
        assertTrue(
            "the rail style chips are missing from Interface > Continue Watching rail",
            section.contains("continue_rail_style_row") &&
                section.contains("setContinueRailStyle(option)")
        )
        assertTrue(
            "InterfacePreferences no longer stores the continue rail style",
            prefs.contains("CONTINUE_RAIL_STYLE") &&
                prefs.contains("fun setContinueRailStyle(") &&
                prefs.contains("ContinueRailStyle.fromStorage(")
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
