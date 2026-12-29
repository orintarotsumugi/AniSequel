package com.anisequel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.anisequel.domain.color.Contrast
import com.anisequel.ui.components.detail.info.themeSongPaletteFor
import com.anisequel.ui.theme.DynamicThemeBuilder
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The theme player keeps the anime palette and stays readable.
 *
 * The player inherits the cover-derived scheme from the Info page; these tests
 * pin that its tinted surfaces are actually mixed from the cover seed/accent
 * (rather than falling back to a plain neutral container) and that the mix does
 * not break the scheme's own text contrast. The theatre's failure panel no
 * longer reads the light scheme's onSurface on black - that path is a source
 * flag in [ThemeSongPalette]'s consumer and is covered by the contrast pair here.
 */
class ThemeSongPaletteTest {

    private val seeds = listOf(
        Color(0xFFD64B4B),
        Color(0xFF4B77D6)
    )

    private fun schemes() = seeds.flatMap { seed ->
        val (light, dark) = DynamicThemeBuilder.createDynamicSchemes(
            seed = seed,
            tintSurfaces = true,
            accent = Color(0xFFE0B84B)
        )
        listOf(light, dark)
    }

    @Test
    fun `the player's tinted surfaces follow the cover seed, not a plain container`() {
        schemes().forEach { scheme ->
            val palette = themeSongPaletteFor(scheme)
            val plain = scheme.surfaceContainerHigh
            assertNotEquals("facts card is mixed with the cover seed", plain, palette.card)
            assertNotEquals("header/skip glass is mixed with the cover seed", plain, palette.glass)
            assertNotEquals("transport panel is mixed with the cover seed", plain, palette.transport)
        }
    }

    @Test
    fun `different shows give the player different tints`() {
        val red = themeSongPaletteFor(
            DynamicThemeBuilder.createDynamicSchemes(seed = seeds[0], tintSurfaces = true).first
        )
        val blue = themeSongPaletteFor(
            DynamicThemeBuilder.createDynamicSchemes(seed = seeds[1], tintSurfaces = true).first
        )
        assertNotEquals("red and blue covers must not paint the same player card", red.card, blue.card)
        assertNotEquals("or the same transport panel", red.transport, blue.transport)
    }

    @Test
    fun `the player's tinted surfaces keep onSurface at AA contrast`() {
        schemes().forEach { scheme ->
            val palette = themeSongPaletteFor(scheme)
            listOf(
                "facts card" to palette.card,
                "header glass" to palette.glass,
                "transport panel" to palette.transport
            ).forEach { (name, background) ->
                val ratio = Contrast.ratio(scheme.onSurface.toArgb(), background.toArgb())
                assertTrue(
                    "$name fell to ${"%.2f".format(ratio)}:1 against onSurface",
                    ratio >= Contrast.AA_TEXT
                )
            }
        }
    }
}
