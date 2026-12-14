package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The cover accent has to be chosen by the same darkness flag as the scheme.
 *
 * `DynamicThemeBuilder.accentColor` picks tone 40 in light and tone 80 in dark, so
 * it is only the accent the buttons are using if the caller asks about the same
 * mode the theme resolved. Two surfaces asked the *phone* instead
 * (`isSystemInDarkTheme()`): the title page's backdrop and the Settings swatch. A
 * reader who forces Dark on a light phone got the light tone over a dark sheet -
 * the exact mismatch the accent pipeline exists to avoid, and invisible in a
 * screenshot taken on the default setting.
 *
 * A JVM test cannot compose the theme, but this failure is structural: the two
 * call sites read a different question. So the source is what is pinned.
 */
class ThemeDarknessTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private val hero = "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoHero.kt"
    private val section = "app/src/main/java/com/anisequel/ui/screens/settings/AnimeColourSection.kt"

    @Test
    fun `the theme provides its resolved darkness to the pages`() {
        val theme = source("app/src/main/java/com/anisequel/ui/theme/Theme.kt")

        assertTrue(
            "AniSequelTheme must provide the resolved mode; without the provider " +
                "every reader of LocalAppDarkTheme silently gets the default",
            theme.contains("LocalAppDarkTheme provides darkTheme")
        )
    }

    @Test
    fun `the cover accent reads the app's mode rather than the phone's`() {
        listOf(hero, section).forEach { path ->
            val code = source(path)

            assertTrue(
                "$path must read LocalAppDarkTheme for the accent tone",
                code.contains("LocalAppDarkTheme.current")
            )
            assertFalse(
                "$path must not pick the tone from the system theme: a reader who " +
                    "forced Dark in Settings would still be shown the light accent",
                code.contains("isSystemInDarkTheme")
            )
        }
    }

    /**
     * The accent card's status line names the retained colour as retained, not
     * as a custom hue. The retained marker writes into the same stored key a
     * picked hue uses, so the `customColorHex != null` arm fired for a kept
     * title colour and told the reader it was their own pick - the mislabel
     * the chip selection already guards against, one composable over.
     */
    @Test
    fun `the accent status line names a retained colour as retained`() {
        val code = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/AccentColourSection.kt"
        )
        val retainedArm = code.indexOf("settings.retainedAnimeColorHex != null ->")
        val customArm = code.indexOf("settings.customColorHex != null ->")

        assertTrue(
            "the status line has no retained-colour arm",
            retainedArm >= 0
        )
        assertTrue(
            "the retained arm must be tested before the custom-hue arm, or a " +
                "kept title colour is labelled as the reader's own hue",
            customArm < 0 || retainedArm < customArm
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
