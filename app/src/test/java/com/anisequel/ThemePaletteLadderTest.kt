package com.anisequel

import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.anisequel.ui.theme.AniBlue
import com.anisequel.ui.theme.AniBlueLight
import com.anisequel.ui.theme.DarkColorScheme
import com.anisequel.ui.theme.LightColorScheme
import com.anisequel.ui.theme.ThemePalette
import com.anisequel.ui.theme.StatusSuccessContainerDark
import com.anisequel.ui.theme.StatusSuccessContainerLight
import com.anisequel.ui.theme.StatusSuccessDark
import com.anisequel.ui.theme.StatusSuccessLight
import com.anisequel.ui.theme.StatusInfoContainerDark
import com.anisequel.ui.theme.StatusInfoContainerLight
import com.anisequel.ui.theme.StatusInfoDark
import com.anisequel.ui.theme.StatusInfoLight
import com.anisequel.ui.theme.StatusWarningContainerDark
import com.anisequel.ui.theme.StatusWarningContainerLight
import com.anisequel.ui.theme.StatusWarningDark
import com.anisequel.ui.theme.StatusWarningLight
import com.anisequel.ui.theme.staticScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The side of the palette file that is easy to leave half-finished.
 *
 * The four hand-authored palettes spell out their accents and a few surfaces,
 * then lean on `darkColorScheme` for the rest. Those defaults are Material's
 * purple-grey baseline, not "unset", so a missing role is a visible purple cast
 * under a pink, green, blue or amber accent. `withBrandDarkNeutralLadder` fills
 * the neutral roles once; this pins that every static palette actually gets it.
 */
@RunWith(RobolectricTestRunner::class)
class ThemePaletteLadderTest {

    private val handAuthored = listOf(
        ThemePalette.SAKURA,
        ThemePalette.MATCHA,
        ThemePalette.JUBITER,
        ThemePalette.AMBER
    )

    @Test
    fun `every hand-authored dark palette completes the neutral ladder`() {
        handAuthored.forEach { palette ->
            val dark = palette.dark
            assertEquals(
                "${palette.id} surfaceVariant",
                DarkColorScheme.surfaceVariant,
                dark.surfaceVariant
            )
            assertEquals(
                "${palette.id} onSurfaceVariant",
                DarkColorScheme.onSurfaceVariant,
                dark.onSurfaceVariant
            )
            assertEquals(
                "${palette.id} surfaceDim",
                DarkColorScheme.surfaceDim,
                dark.surfaceDim
            )
            assertEquals(
                "${palette.id} surfaceBright",
                DarkColorScheme.surfaceBright,
                dark.surfaceBright
            )
            assertEquals(
                "${palette.id} surfaceContainerLowest",
                DarkColorScheme.surfaceContainerLowest,
                dark.surfaceContainerLowest
            )
            assertEquals(
                "${palette.id} inverseSurface",
                DarkColorScheme.inverseSurface,
                dark.inverseSurface
            )
            assertEquals(
                "${palette.id} inverseOnSurface",
                DarkColorScheme.inverseOnSurface,
                dark.inverseOnSurface
            )
        }
    }

    @Test
    fun `the brand blue holds AA on the surfaces it is drawn on`() {
        assertTrue(
            "the light primary must carry white text",
            contrast(AniBlue.toArgb(), LightColorScheme.onPrimary.toArgb()) >= 4.5
        )
        assertTrue(
            "the light primary must also be readable on the light surface",
            contrast(AniBlue.toArgb(), LightColorScheme.surface.toArgb()) >= 4.5
        )
        assertTrue(
            "the dark primary must carry onPrimary",
            contrast(AniBlueLight.toArgb(), DarkColorScheme.onPrimary.toArgb()) >= 4.5
        )
    }

    /**
     * Every palette the picker offers, both modes, every text pair at AA.
     *
     * Sakura's light tertiary shipped at 4.15:1 under its white label - the
     * one pair in the whole catalogue under the floor, invisible until every
     * entry is measured instead of the brand pair alone.
     */
    @Test
    fun `every palette keeps AA on every text pair in both modes`() {
        ThemePalette.entries.forEach { palette ->
            listOf(false, true).forEach { dark ->
                val scheme = palette.staticScheme(dark)
                val mode = if (dark) "dark" else "light"
                fun check(name: String, fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color) {
                    val ratio = contrast(fg.toArgb(), bg.toArgb())
                    assertTrue(
                        "${palette.id} $mode $name is %.2f:1".format(ratio),
                        ratio >= 4.5
                    )
                }
                check("onPrimary/primary", scheme.onPrimary, scheme.primary)
                check("onPrimaryContainer/primaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer)
                check("onSecondary/secondary", scheme.onSecondary, scheme.secondary)
                check("onSecondaryContainer/secondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer)
                check("onTertiary/tertiary", scheme.onTertiary, scheme.tertiary)
                check("onTertiaryContainer/tertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer)
                check("onError/error", scheme.onError, scheme.error)
                check("onErrorContainer/errorContainer", scheme.onErrorContainer, scheme.errorContainer)
                check("onSurface/surface", scheme.onSurface, scheme.surface)
                check("onSurfaceVariant/surfaceVariant", scheme.onSurfaceVariant, scheme.surfaceVariant)
                check("inverseOnSurface/inverseSurface", scheme.inverseOnSurface, scheme.inverseSurface)
            }
        }
    }

    /**
     * Fixed roles are the same colours in light and dark, by definition.
     *
     * Hand palettes used to derive them from each mode's own primary - tone 40
     * in light, tone 80 (gamut-compressed) in dark - so a date picker's selected
     * day changed colour when the reader flipped the mode. Generated palettes
     * arrive with fixed roles from the seed palettes and must keep exactly
     * those, not a re-derivation from a rendered tone.
     */
    @Test
    fun `fixed roles do not follow the mode`() {
        ThemePalette.entries.forEach { palette ->
            val light = palette.staticScheme(dark = false)
            val dark = palette.staticScheme(dark = true)
            listOf(
                "primaryFixed" to (light.primaryFixed to dark.primaryFixed),
                "primaryFixedDim" to (light.primaryFixedDim to dark.primaryFixedDim),
                "onPrimaryFixed" to (light.onPrimaryFixed to dark.onPrimaryFixed),
                "onPrimaryFixedVariant" to (light.onPrimaryFixedVariant to dark.onPrimaryFixedVariant),
                "secondaryFixed" to (light.secondaryFixed to dark.secondaryFixed),
                "secondaryFixedDim" to (light.secondaryFixedDim to dark.secondaryFixedDim),
                "onSecondaryFixed" to (light.onSecondaryFixed to dark.onSecondaryFixed),
                "onSecondaryFixedVariant" to (light.onSecondaryFixedVariant to dark.onSecondaryFixedVariant),
                "tertiaryFixed" to (light.tertiaryFixed to dark.tertiaryFixed),
                "tertiaryFixedDim" to (light.tertiaryFixedDim to dark.tertiaryFixedDim),
                "onTertiaryFixed" to (light.onTertiaryFixed to dark.onTertiaryFixed),
                "onTertiaryFixedVariant" to (light.onTertiaryFixedVariant to dark.onTertiaryFixedVariant)
            ).forEach { (role, pair) ->
                assertEquals("${palette.id} $role follows the mode", pair.first, pair.second)
            }
            if (palette.fixedRolesGenerated) {
                assertEquals(
                    "${palette.id}: generated fixed roles were re-derived",
                    palette.light.primaryFixed,
                    light.primaryFixed
                )
                assertEquals(
                    "${palette.id}: generated fixed roles were re-derived (dark)",
                    palette.dark.tertiaryFixedDim,
                    dark.tertiaryFixedDim
                )
            }
        }
    }

    /** The status chips' labels clear AA on their containers in both modes. */
    @Test
    fun `status colours clear AA on their containers`() {
        listOf(
            "light success" to (StatusSuccessLight to StatusSuccessContainerLight),
            "light warning" to (StatusWarningLight to StatusWarningContainerLight),
            "light info" to (StatusInfoLight to StatusInfoContainerLight),
            "dark success" to (StatusSuccessDark to StatusSuccessContainerDark),
            "dark warning" to (StatusWarningDark to StatusWarningContainerDark),
            "dark info" to (StatusInfoDark to StatusInfoContainerDark)
        ).forEach { (name, pair) ->
            val ratio = contrast(pair.first.toArgb(), pair.second.toArgb())
            assertTrue("$name is %.2f:1".format(ratio), ratio >= 4.5)
        }
    }

    private fun contrast(foreground: Int, background: Int): Double =
        ColorUtils.calculateContrast(foreground, background)
}
