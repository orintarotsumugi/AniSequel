package com.anisequel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Details page editor's wiring and layout contract.
 *
 * These are source checks because the unit-test source set has no Compose
 * harness: a missing preference callback or a test tag passed through the wrong
 * modifier slot still compiles and fails only as a control that does nothing or
 * cannot be found at runtime.
 */
class InfoAppearanceEditorTest {

    @Test
    fun `the details editor changes progress bar style through the shared preference`() {
        val editor = code(EDITOR)
        val layer = code(LAYER)
        val choices = code(STYLE_CHOICES)

        assertTrue(
            "the editor must take the current bar style and its write callback",
            editor.contains("progressStyle: ProgressBarStyle") &&
                editor.contains("onSelectProgressStyle: (ProgressBarStyle) -> Unit")
        )
        assertTrue(
            "the editor must reuse the three-style picker",
            editor.contains("ProgressStyleOptions(") &&
                editor.contains("optionTagPrefix = \"info_appearance_progress\"")
        )
        assertTrue(
            "the preview must draw the selected style without replaying animation",
            editor.contains("style = progressStyle") &&
                editor.contains("animate = false")
        )
        assertTrue(
            "the layer must read and write the app-wide progress style locals",
            layer.contains("LocalProgressBarStyle.current") &&
                layer.contains("LocalSetProgressBarStyle.current") &&
                layer.contains("progressStyle = progressStyle") &&
                layer.contains("onSelectProgressStyle = setProgressBarStyle")
        )
        assertTrue(
            "Reset this page must restore the default Wave style too",
            layer.contains("setProgressBarStyle(ProgressBarStyle.DEFAULT)")
        )
        assertTrue(
            "the shared picker must expose the optional editor test-tag prefix",
            choices.contains("optionTagPrefix: String? = null") &&
                choices.contains("optionTagPrefix")
        )
    }

    @Test
    fun `the style cards expose selection semantics and a usable test tag slot`() {
        val choices = code(STYLE_CHOICES)

        assertTrue(
            "the option cards must announce radio role and selected state",
            choices.contains("role = Role.RadioButton") &&
                choices.contains("this.selected = active")
        )
        assertTrue(
            "the option tag must be applied after the prefix is built",
            choices.contains("Modifier.testTag(") &&
                choices.contains("optionTagPrefix") &&
                choices.contains("style.storageValue")
        )
    }

    @Test
    fun `the details editor has one bottom Done action and clear section groups`() {
        val editor = code(EDITOR)

        assertEquals(
            "Done must appear once, as the bottom primary action",
            1,
            editor.split("text = \"Done\"").size - 1
        )
        assertTrue(editor.contains("info_appearance_primary_done"))
        assertFalse(
            "the old duplicate top-bar Done tag must be gone",
            editor.contains("info_appearance_done")
        )
        assertTrue(
            "the editor must group its controls under section headings",
            editor.contains("AppearanceSectionHeading(") &&
                editor.contains("\"Page artwork\"") &&
                editor.contains("\"Progress\"") &&
                editor.contains("\"Page sections\"")
        )
        assertTrue(
            "the chip row must wrap at large font scales instead of clipping",
            editor.contains("FlowRow(")
        )
    }

    @Test
    fun `the hero close control is flat glass with no border or shadow`() {
        val hero = source(HERO)

        val closeBlock = hero
            .substringAfter("testTag(\"nova_detail_back\")")
            .substringBefore("BoxWithConstraints")

        assertTrue(
            "the close control must draw its own flat Surface",
            closeBlock.contains("Surface(") &&
                closeBlock.contains("color = HERO_CHROME")
        )
        assertFalse(
            "the close circle must not inherit the action capsule's bordered, shadowed chrome",
            closeBlock.contains("HeroChrome(") ||
                closeBlock.contains("shadowElevation") ||
                closeBlock.contains("HERO_CHROME_BORDER")
        )
    }

    private fun code(path: String): String = source(path)
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private fun source(path: String): String = File(findProjectRoot(), path).readText()

    private fun findProjectRoot(): File {
        var directory = File("").absoluteFile
        while (!File(directory, "gradle.properties").isFile) {
            directory = directory.parentFile
                ?: error("Could not find the project root from ${File("").absoluteFile}")
        }
        return directory
    }

    private companion object {
        const val EDITOR =
            "app/src/main/java/com/anisequel/ui/components/detail/info/InfoAppearanceEditor.kt"
        const val LAYER =
            "app/src/main/java/com/anisequel/ui/components/detail/info/DetailAppearanceLayer.kt"
        const val STYLE_CHOICES =
            "app/src/main/java/com/anisequel/ui/components/detail/info/ProgressStyleChoices.kt"
        const val HERO =
            "app/src/main/java/com/anisequel/ui/components/detail/info/NovaInfoHero.kt"
    }
}
