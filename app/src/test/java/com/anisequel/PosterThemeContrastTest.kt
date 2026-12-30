package com.anisequel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.anisequel.domain.color.Contrast
import com.anisequel.domain.color.Hct
import com.anisequel.domain.poster.PosterBackgroundSwatches
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterTone
import com.anisequel.ui.poster.render.posterPalette
import com.anisequel.ui.poster.render.readableInk
import com.anisequel.ui.poster.render.saturated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A poster's accent is printed ink, so it has to read on its paper and carry
 * its own ink - for every hue a cover can lend, not only the gold one the
 * themes were tuned on.
 *
 * The failures this pins were measured, not aesthetic: `readableInk` put
 * near-white on saturated green at 2.10:1 (black reads 8.49:1), the light-paper
 * themes derived their accent at tone 80 and printed pastels on cream (as low
 * as 1.01:1), and the dark-paper themes fixed the accent's ink to the paper
 * colour even when the accent's luminance made that the worse choice (1.70:1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PosterThemeContrastTest {

    private fun ratio(fg: Color, bg: Color): Double =
        Contrast.ratio(fg.toArgb(), bg.toArgb())

    @Test
    fun `every poster theme's accent reads on its paper and carries its ink`() {
        PosterTheme.entries.forEach { theme ->
            for (hue in 0 until 360 step 10) {
                val seed = Hct.from(hue.toDouble(), 70.0, 50.0).argb
                val palette = posterPalette(theme, seed)
                val onPaper = ratio(palette.accent, palette.paper)
                assertTrue(
                    "$theme hue=$hue accent on paper is %.2f:1".format(onPaper),
                    onPaper >= 4.5
                )
                val inkOnAccent = ratio(palette.accentInk, palette.accent)
                assertTrue(
                    "$theme hue=$hue accentInk on accent is %.2f:1".format(inkOnAccent),
                    inkOnAccent >= 4.5
                )
            }
            // No seed at all: the theme's own fallback must read too.
            val fallback = posterPalette(theme, null)
            assertTrue(
                "$theme fallback accent on paper is %.2f:1".format(ratio(fallback.accent, fallback.paper)),
                ratio(fallback.accent, fallback.paper) >= 4.5
            )
            assertTrue(
                "$theme fallback accentInk on accent is %.2f:1".format(ratio(fallback.accentInk, fallback.accent)),
                ratio(fallback.accentInk, fallback.accent) >= 4.5
            )
        }
    }

    /**
     * Tone and paper overrides re-derive ink and accent instead of inheriting the
     * theme's fixed pair. The default design must still equal the original theme
     * palette exactly, and every override must clear the same 4.5:1 floor.
     */
    @Test
    fun `tone and paper overrides keep the poster palette legible`() {
        val seed = Hct.from(210.0, 70.0, 50.0).argb
        val overridePapers = listOf(0xFFF5ECDF, 0xFF091026)
        PosterTheme.entries.forEach { theme ->
            val legacy = posterPalette(theme, seed)
            assertEquals(
                "$theme default design changed the shipped palette",
                legacy,
                posterPalette(PosterDesign(theme = theme), seed)
            )
            val designs = buildList {
                PosterTone.entries.forEach { tone ->
                    overridePapers.forEach { paper ->
                        add(PosterDesign(theme = theme, tone = tone, backgroundArgb = paper))
                    }
                }
                PosterBackgroundSwatches.forEach { paper ->
                    add(PosterDesign(theme = theme, backgroundArgb = paper))
                }
            }
            designs.forEach { design ->
                val palette = posterPalette(design, seed)
                val onPaper = ratio(palette.accent, palette.paper)
                assertTrue(
                    "$theme $design accent on paper is %.2f:1".format(onPaper),
                    onPaper >= 4.5
                )
                val inkOnAccent = ratio(palette.accentInk, palette.accent)
                assertTrue(
                    "$theme $design accentInk on accent is %.2f:1".format(inkOnAccent),
                    inkOnAccent >= 4.5
                )
            }
        }
    }

    @Test
    fun `readableInk picks the ink that actually contrasts more`() {
        for (hue in 0 until 360 step 15) {
            val background = Color(Hct.from(hue.toDouble(), 90.0, 50.0).argb)
            val ink = readableInk(background)
            val other = if (ink == Color(0xFF101014)) Color(0xFFFDF7EE) else Color(0xFF101014)
            assertTrue(
                "hue=$hue readableInk %.2f loses to the other candidate %.2f"
                    .format(ratio(ink, background), ratio(other, background)),
                ratio(ink, background) >= ratio(other, background)
            )
        }
        // The named failure: saturated green, where an encoded-luminance
        // threshold chose the near-white ink at 2.10:1.
        assertTrue(ratio(readableInk(Color(0xFF00C853)), Color(0xFF00C853)) >= 4.5)
    }

    /**
     * Saturation is distance from lightness, scaled - it must never move a
     * channel across another. The old form added to red and subtracted from
     * blue (reversed for dark colours): a washed warm accent came out
     * blue-dominant, a hue rotation rather than a saturation boost.
     */
    @Test
    fun `saturated widens the spread without rotating the hue`() {
        // Spread 0.16, inside the 0.18 window where boosting applies.
        val washedRed = Color(red = 0.78f, green = 0.66f, blue = 0.62f)
        val boosted = saturated(washedRed)
        assertTrue(
            "washed red became blue-dominant: r=${boosted.red} b=${boosted.blue}",
            boosted.red > boosted.green && boosted.green > boosted.blue
        )
        assertTrue(
            "spread did not widen: ${boosted.red - boosted.blue}",
            boosted.red - boosted.blue > washedRed.red - washedRed.blue
        )

        val washedBlue = Color(red = 0.62f, green = 0.66f, blue = 0.78f)
        val boostedBlue = saturated(washedBlue)
        assertTrue(
            "washed blue became red-dominant: r=${boostedBlue.red} b=${boostedBlue.blue}",
            boostedBlue.blue > boostedBlue.green && boostedBlue.green > boostedBlue.red
        )
        assertTrue(
            "spread did not widen: ${boostedBlue.blue - boostedBlue.red}",
            boostedBlue.blue - boostedBlue.red > washedBlue.blue - washedBlue.red
        )
    }
}
