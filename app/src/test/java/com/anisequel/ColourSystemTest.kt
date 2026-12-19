package com.anisequel

import com.anisequel.domain.color.Contrast
import com.anisequel.domain.color.MaterialColorSchemes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Contrast and animation invariants of the shared colour surfaces.
 *
 * A screenshot cannot show the frame where a status chip has snapped a mode
 * ahead of the surfaces around it, and it cannot measure one stop of a gradient
 * when the eye lands on another. These pin the rules that were wrong in ways the
 * default palette hid.
 */
class ColourSystemTest {

    private val seeds = listOf(
        "red" to 0xFFD32F2F.toInt(),
        "green" to 0xFF2E7D32.toInt(),
        "yellow" to 0xFFFBC02D.toInt(),
        "blue" to 0xFF1565C0.toInt(),
        "violet" to 0xFF7B1FA2.toInt(),
        "grey" to 0xFF808080.toInt()
    )

    /**
     * The theme preview's band ink must clear AA on every stop of the gradient,
     * whatever the scheme's mode or hue.
     *
     * It used to key white ink and a flat scrim to the mode. In the dark scheme
     * the primary/secondary/tertiary stops are tone-80 pastels, so white text over
     * a 16% black scrim was far under 4.5:1 in the middle of the band. The
     * treatment is now measured from the stops themselves.
     */
    @Test
    fun `preview band ink clears AA on every gradient stop in both modes`() {
        seeds.forEach { (name, seed) ->
            listOf(false, true).forEach { dark ->
                val scheme = MaterialColorSchemes.tonalSpot(seed, dark = dark, tintSurfaces = true)
                val stops = listOf(scheme.primary, scheme.secondary, scheme.tertiary)
                val treatment = Contrast.overlayFor(stops)
                val mode = if (dark) "dark" else "light"
                stops.forEachIndexed { index, stop ->
                    val backdrop = Contrast.blend(stop, treatment.scrim, treatment.scrimAlpha)
                    val ratio = Contrast.ratio(treatment.ink, backdrop)
                    assertTrue(
                        "$name $mode stop $index: preview ink %.2f:1 after scrim".format(ratio),
                        ratio >= Contrast.AA_TEXT
                    )
                }
            }
        }
    }

    /** A pastel band wants dark ink or a real scrim, not white at 16%. */
    @Test
    fun `a light gradient does not settle for white ink`() {
        val pastel = listOf(0xFFF3D7FF.toInt(), 0xFFFFD9E2.toInt(), 0xFFFFF4D6.toInt())
        val treatment = Contrast.overlayFor(pastel)
        assertTrue(
            "a light gradient should choose black ink, not white",
            treatment.ink == 0xFF000000.toInt()
        )
        pastel.forEach { stop ->
            val backdrop = Contrast.blend(stop, treatment.scrim, treatment.scrimAlpha)
            assertTrue(
                "pastel stop is only %.2f:1".format(Contrast.ratio(treatment.ink, backdrop)),
                Contrast.ratio(treatment.ink, backdrop) >= Contrast.AA_TEXT
            )
        }
    }

    /**
     * Status colours are part of the cross-fade, carried by a dynamic local.
     *
     * They used to be a straight `if (darkTheme)` switch through a static local:
     * during a light/dark change every scheme role was mid-blend while the status
     * chips already showed their destination set, and each animation frame
     * recomposed the whole provider content through the static local.
     */
    @Test
    fun `status colours animate through a dynamic local`() {
        val theme = code("app/src/main/java/com/anisequel/ui/theme/Theme.kt")
        val animated = code("app/src/main/java/com/anisequel/ui/theme/AnimatedColorScheme.kt")

        assertTrue(
            "LocalStatusColors must be dynamic so per-frame status changes only " +
                "invalidate the composables that read a status colour",
            theme.contains("private val LocalStatusColors = compositionLocalOf { LightStatusColors }")
        )
        assertFalse(
            "LocalStatusColors is back to staticCompositionLocalOf",
            theme.contains("LocalStatusColors = staticCompositionLocalOf")
        )
        assertTrue(
            "AniSequelTheme must derive the status colours through the animated helper",
            theme.contains("rememberAnimatedStatusColors(")
        )
        assertFalse(
            "the status colours are back to an unanimated mode switch",
            theme.contains("LocalStatusColors provides if (darkTheme)")
        )
        assertTrue(
            "rememberAnimatedStatusColors must exist in AnimatedColorScheme.kt",
            animated.contains("internal fun rememberAnimatedStatusColors(")
        )
        assertTrue(
            "each status role must be animated, including its container",
            animated.contains("status_success_container") &&
                animated.contains("status_info_container") &&
                animated.contains("status_warning_container")
        )
    }

    /**
     * Palette cards draw one mode's scheme, not a dark/light/dark blend.
     *
     * The swatch used to be `dark.primary, light.primary, dark.secondary`, which
     * ran tone 80 to tone 40 to tone 80 and selected with the dark primary in both
     * modes - a pale border on a light card and a gradient that matched no scheme
     * the palette actually produces.
     */
    @Test
    fun `palette swatches use the resolved mode's own scheme`() {
        val accent = code(
            "app/src/main/java/com/anisequel/ui/screens/settings/AccentColourSection.kt"
        )
        assertTrue(
            "PaletteCard must read the resolved mode",
            accent.contains("LocalAppDarkTheme.current")
        )
        assertTrue(
            "PaletteCard must pick the same-mode scheme",
            accent.contains("val swatchScheme = if (dark) palette.dark else palette.light")
        )
        assertTrue(
            "the swatch gradient must start from the resolved scheme's roles",
            accent.contains("swatchScheme.primary") &&
                accent.contains("swatchScheme.secondary") &&
                accent.contains("swatchScheme.tertiary")
        )
        assertFalse(
            "the mixed dark/light swatch gradient is back",
            accent.contains("listOf(palette.dark.primary, palette.light.primary")
        )
    }

    /** The preview band must keep measuring its own gradient, not the mode. */
    @Test
    fun `the preview band measures its gradient stops rather than keying the scrim to the mode`() {
        val preview = code(
            "app/src/main/java/com/anisequel/ui/screens/settings/ThemePreviewCard.kt"
        )
        assertTrue(
            "ThemePreviewCard must derive ink and scrim from its gradient stops",
            preview.contains("Contrast.overlayFor(")
        )
        assertFalse(
            "the mode-keyed 0.16/0.34 scrim is back",
            preview.contains("if (LocalAppDarkTheme.current) 0.16f else 0.34f")
        )
    }

    private fun code(path: String): String =
        File(findProjectRoot(), path).readText()
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .replace(Regex("""//[^\n]*"""), "")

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
