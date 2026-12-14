package com.anisequel.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * An accent family the user can pick instead of the brand blue.
 *
 * One line of the theme editor rather than a free colour wheel: every
 * palette below is a matched pair of light/dark role triples, so a
 * non-designer can never land on "primary that cannot hold text". The
 * dynamic-colour toggle still wins when it is on; this list is the brand path.
 */
data class ThemePalette(
    val id: String,
    val displayName: String,
    val light: ColorScheme,
    val dark: ColorScheme,
    /**
     * True when [light]/[dark] came from `DynamicThemeBuilder`, whose schemes
     * already carry fixed roles sampled from the seed palettes. The hand-authored
     * palettes above leave those twelve at Material's baseline and need them
     * derived (see `ThemePalette.staticScheme`); re-deriving a generated
     * palette's from its tone-40 primary would overwrite the generator's chroma
     * with a gamut-compressed copy of it.
     */
    val fixedRolesGenerated: Boolean = false
) {
    /**
     * Foreground used on the palette's primary chip in the picker. Matches
     * whether a scheme here is its "dark" variant or not.
     */
    val preview: ThemePalettePreview
        get() = ThemePalettePreview(
            primary = dark.primary,
            primaryContainer = dark.primaryContainer,
            secondary = dark.secondary
        )

    companion object {
        val ANISDK: ThemePalette = ThemePalette(
            id = "anisequel",
            displayName = "AniList",
            light = LightColorScheme,
            dark = DarkColorScheme
        )

        val SAKURA: ThemePalette = ThemePalette(
            id = "sakura",
            displayName = "Sakura",
            light = paletteLight(
                primary = Color(0xFFC2185B),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFD9E2),
                onPrimaryContainer = Color(0xFF3E001D),
                inversePrimary = Color(0xFFFFB3C9),
                secondary = Color(0xFF8E3A75),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFCEF0),
                onSecondaryContainer = Color(0xFF370033),
                // Darkened from #C0605B: white on it measured 4.15:1, under the
                // 4.5:1 its label needs. #B45A56 is the same hue at 94% of the
                // value and clears 4.6:1 - pinned with every other palette pair
                // in ThemePaletteLadderTest.
                tertiary = Color(0xFFB45A56),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFDAD8),
                onTertiaryContainer = Color(0xFF410003),
                surfaceTint = Color(0xFFC2185B)
            ),
            dark = darkColorScheme(
                primary = Color(0xFFFFB3C9),
                onPrimary = Color(0xFF5E122C),
                primaryContainer = Color(0xFF901C47),
                onPrimaryContainer = Color(0xFFFFD9E2),
                inversePrimary = Color(0xFFC2185B),
                secondary = Color(0xFFE8B2DA),
                onSecondary = Color(0xFF53194B),
                secondaryContainer = Color(0xFF72305F),
                onSecondaryContainer = Color(0xFFFFCEF0),
                tertiary = Color(0xFFFFADA8),
                onTertiary = Color(0xFF5E1918),
                tertiaryContainer = Color(0xFF7F2F2B),
                onTertiaryContainer = Color(0xFFFFDAD8),
                background = DarkBgMain,
                onBackground = DarkTextPrimary,
                surface = DarkSurface,
                onSurface = DarkTextPrimary,
                surfaceContainerLow = DarkSurfaceLow,
                surfaceContainer = DarkSurfaceContainer,
                surfaceContainerHigh = DarkSurfaceContainerHigh,
                surfaceContainerHighest = DarkSurfaceContainerHighest,
                surfaceTint = Color(0xFFFFB3C9),
                outline = DarkBorder,
                outlineVariant = Color(0xFF24333F),
                scrim = Color(0xFF000000)
            ).withBrandDarkNeutralLadder()
        )

        val MATCHA: ThemePalette = ThemePalette(
            id = "matcha",
            displayName = "Matcha",
            light = paletteLight(
                primary = Color(0xFF2E7D32),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC8E6C9),
                onPrimaryContainer = Color(0xFF00220A),
                inversePrimary = Color(0xFFA5D6A7),
                secondary = Color(0xFF5D7A4E),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFD2ECC2),
                onSecondaryContainer = Color(0xFF13250B),
                tertiary = Color(0xFFB75E00),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFDBC4),
                onTertiaryContainer = Color(0xFF341200),
                surfaceTint = Color(0xFF2E7D32)
            ),
            dark = darkColorScheme(
                primary = Color(0xFFA5D6A7),
                onPrimary = Color(0xFF0C3D17),
                primaryContainer = Color(0xFF145B26),
                onPrimaryContainer = Color(0xFFC8E6C9),
                inversePrimary = Color(0xFF2E7D32),
                secondary = Color(0xFFB6CC9C),
                onSecondary = Color(0xFF26361A),
                secondaryContainer = Color(0xFF3D4F34),
                onSecondaryContainer = Color(0xFFD2ECC2),
                tertiary = Color(0xFFFFB377),
                onTertiary = Color(0xFF5A2900),
                tertiaryContainer = Color(0xFF7B3F00),
                onTertiaryContainer = Color(0xFFFFDBC4),
                background = DarkBgMain,
                onBackground = DarkTextPrimary,
                surface = DarkSurface,
                onSurface = DarkTextPrimary,
                surfaceContainerLow = DarkSurfaceLow,
                surfaceContainer = DarkSurfaceContainer,
                surfaceContainerHigh = DarkSurfaceContainerHigh,
                surfaceContainerHighest = DarkSurfaceContainerHighest,
                surfaceTint = Color(0xFFA5D6A7),
                outline = DarkBorder,
                outlineVariant = Color(0xFF24333F),
                scrim = Color(0xFF000000)
            ).withBrandDarkNeutralLadder()
        )

        val JUBITER: ThemePalette = ThemePalette(
            id = "jupiter",
            displayName = "Jupiter",
            light = paletteLight(
                primary = Color(0xFF3948AB),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC5CBFF),
                onPrimaryContainer = Color(0xFF001159),
                inversePrimary = Color(0xFFB9C3FF),
                secondary = Color(0xFF5E5E81),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE1E0FF),
                onSecondaryContainer = Color(0xFF161733),
                tertiary = Color(0xFF8B4B8C),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFD7F5),
                onTertiaryContainer = Color(0xFF39003F),
                surfaceTint = Color(0xFF3948AB)
            ),
            dark = darkColorScheme(
                primary = Color(0xFFB9C3FF),
                onPrimary = Color(0xFF0A1936),
                primaryContainer = Color(0xFF263570),
                onPrimaryContainer = Color(0xFFC5CBFF),
                inversePrimary = Color(0xFF3948AB),
                secondary = Color(0xFFC5C4EA),
                onSecondary = Color(0xFF2A2B4C),
                secondaryContainer = Color(0xFF424363),
                onSecondaryContainer = Color(0xFFE1E0FF),
                tertiary = Color(0xFFF3B3F5),
                onTertiary = Color(0xFF4A0C4D),
                tertiaryContainer = Color(0xFF6D276F),
                onTertiaryContainer = Color(0xFFFFD7F5),
                background = DarkBgMain,
                onBackground = DarkTextPrimary,
                surface = DarkSurface,
                onSurface = DarkTextPrimary,
                surfaceContainerLow = DarkSurfaceLow,
                surfaceContainer = DarkSurfaceContainer,
                surfaceContainerHigh = DarkSurfaceContainerHigh,
                surfaceContainerHighest = DarkSurfaceContainerHighest,
                surfaceTint = Color(0xFFB9C3FF),
                outline = DarkBorder,
                outlineVariant = Color(0xFF24333F),
                scrim = Color(0xFF000000)
            ).withBrandDarkNeutralLadder()
        )

        val AMBER: ThemePalette = ThemePalette(
            id = "amber",
            displayName = "Sunset",
            light = paletteLight(
                primary = Color(0xFFB45309),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDDB0),
                onPrimaryContainer = Color(0xFF321801),
                inversePrimary = Color(0xFFFFBA79),
                secondary = Color(0xFF7B5900),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFFFE194),
                onSecondaryContainer = Color(0xFF231A00),
                tertiary = Color(0xFF9A452F),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFDAD1),
                onTertiaryContainer = Color(0xFF3E0500),
                surfaceTint = Color(0xFFB45309)
            ),
            dark = darkColorScheme(
                primary = Color(0xFFFFBA79),
                onPrimary = Color(0xFF4A2800),
                primaryContainer = Color(0xFF6F3A00),
                onPrimaryContainer = Color(0xFFFFDDB0),
                inversePrimary = Color(0xFFB45309),
                secondary = Color(0xFFE5C15F),
                onSecondary = Color(0xFF3D2E00),
                secondaryContainer = Color(0xFF574500),
                onSecondaryContainer = Color(0xFFFFE194),
                tertiary = Color(0xFFFFB5A3),
                onTertiary = Color(0xFF591E0D),
                tertiaryContainer = Color(0xFF7F3120),
                onTertiaryContainer = Color(0xFFFFDAD1),
                background = DarkBgMain,
                onBackground = DarkTextPrimary,
                surface = DarkSurface,
                onSurface = DarkTextPrimary,
                surfaceContainerLow = DarkSurfaceLow,
                surfaceContainer = DarkSurfaceContainer,
                surfaceContainerHigh = DarkSurfaceContainerHigh,
                surfaceContainerHighest = DarkSurfaceContainerHighest,
                surfaceTint = Color(0xFFFFBA79),
                outline = DarkBorder,
                outlineVariant = Color(0xFF24333F),
                scrim = Color(0xFF000000)
            ).withBrandDarkNeutralLadder()
        )

        val CYBER_JADE: ThemePalette by lazy {
            val (l, d) = DynamicThemeBuilder.createDynamicSchemes(Color(0xFF00BFA5))
            ThemePalette(id = "cyber_jade", displayName = "Cyber Jade", light = l, dark = d, fixedRolesGenerated = true)
        }

        val NEON_VIOLET: ThemePalette by lazy {
            val (l, d) = DynamicThemeBuilder.createDynamicSchemes(Color(0xFF9C27B0))
            ThemePalette(id = "neon_violet", displayName = "Neon Violet", light = l, dark = d, fixedRolesGenerated = true)
        }

        val CRIMSON: ThemePalette by lazy {
            val (l, d) = DynamicThemeBuilder.createDynamicSchemes(Color(0xFFE53935))
            ThemePalette(id = "crimson", displayName = "Crimson", light = l, dark = d, fixedRolesGenerated = true)
        }

        val OCEAN: ThemePalette by lazy {
            val (l, d) = DynamicThemeBuilder.createDynamicSchemes(Color(0xFF0288D1))
            ThemePalette(id = "ocean", displayName = "Deep Ocean", light = l, dark = d, fixedRolesGenerated = true)
        }

        val MIDNIGHT_NEON: ThemePalette by lazy {
            val (l, d) = DynamicThemeBuilder.createDynamicSchemes(Color(0xFF00E5FF))
            ThemePalette(id = "midnight_neon", displayName = "Midnight Neon", light = l, dark = d, fixedRolesGenerated = true)
        }

        val GOLDEN_HOUR: ThemePalette by lazy {
            val (l, d) = DynamicThemeBuilder.createDynamicSchemes(Color(0xFFFF9100))
            ThemePalette(id = "golden_hour", displayName = "Golden Hour", light = l, dark = d, fixedRolesGenerated = true)
        }

        // Built on first read, which is the palette picker in Settings. It was a
        // plain `val`, so the six generated palettes were constructed during
        // class initialisation - and constructing one now runs the HCT solver
        // twice for light and dark. Nothing at startup needs the full list; the
        // theme needs exactly the one palette that `fromStorage` selected.
        val entries: List<ThemePalette> by lazy {
            listOf(
                ANISDK,
                SAKURA,
                MIDNIGHT_NEON,
                GOLDEN_HOUR,
                CYBER_JADE,
                NEON_VIOLET,
                CRIMSON,
                OCEAN,
                MATCHA,
                JUBITER,
                AMBER
            )
        }

        /**
         * Looks a palette up by its stored id.
         *
         * Deliberately a `when` rather than `entries.firstOrNull`: `entries`
         * builds the six generated palettes, and reading this at startup for the
         * one palette the reader chose must not pay for the five they did not.
         */
        fun fromStorage(id: String?): ThemePalette = when (id) {
            SAKURA.id -> SAKURA
            MATCHA.id -> MATCHA
            JUBITER.id -> JUBITER
            AMBER.id -> AMBER
            CYBER_JADE.id -> CYBER_JADE
            NEON_VIOLET.id -> NEON_VIOLET
            CRIMSON.id -> CRIMSON
            OCEAN.id -> OCEAN
            MIDNIGHT_NEON.id -> MIDNIGHT_NEON
            GOLDEN_HOUR.id -> GOLDEN_HOUR
            else -> ANISDK
        }
    }
}

/**
 * A tiny preview dot trio used by the palette picker.
 */
data class ThemePalettePreview(
    val primary: Color,
    val primaryContainer: Color,
    val secondary: Color
)

/**
 * Completes a hand-authored dark scheme's neutral roles.
 *
 * The four static palettes spell out their accents and the handful of surfaces
 * they were written with, and leave the rest to `darkColorScheme`. Those defaults
 * are not "unset": they are Material's purple-grey baseline, so `surfaceVariant`,
 * `onSurfaceVariant`, `surfaceDim`, `surfaceBright`, `inverseSurface` and the
 * lowest container kept a visible purple cast under Sakura, Matcha, Jupiter and
 * Sunset. Filling the whole neutral ladder from the brand scheme is the dark
 * counterpart of [paletteLight], and it means a future palette cannot forget a
 * role either.
 *
 * Accent roles are deliberately not touched here: each palette owns those, and
 * this only decides what the cards, borders and sheets around them look like.
 */
private fun ColorScheme.withBrandDarkNeutralLadder(): ColorScheme = copy(
    background = DarkColorScheme.background,
    onBackground = DarkColorScheme.onBackground,
    surface = DarkColorScheme.surface,
    onSurface = DarkColorScheme.onSurface,
    surfaceVariant = DarkColorScheme.surfaceVariant,
    onSurfaceVariant = DarkColorScheme.onSurfaceVariant,
    surfaceContainerLowest = DarkColorScheme.surfaceContainerLowest,
    surfaceContainerLow = DarkColorScheme.surfaceContainerLow,
    surfaceContainer = DarkColorScheme.surfaceContainer,
    surfaceContainerHigh = DarkColorScheme.surfaceContainerHigh,
    surfaceContainerHighest = DarkColorScheme.surfaceContainerHighest,
    surfaceDim = DarkColorScheme.surfaceDim,
    surfaceBright = DarkColorScheme.surfaceBright,
    inverseSurface = DarkColorScheme.inverseSurface,
    inverseOnSurface = DarkColorScheme.inverseOnSurface,
    outline = DarkColorScheme.outline,
    outlineVariant = DarkColorScheme.outlineVariant,
    scrim = DarkColorScheme.scrim
)

/**
 * A hand-authored palette's light scheme, with the app's navy neutral ladder filled in.
 *
 * The four accent palettes used to pass `lightColorScheme` nothing but accents, so
 * every surface, outline, `onSurfaceVariant`, `inverseSurface` and the surface
 * container ladder stayed at Material's baseline values - and those are derived from a
 * purple-grey seed. On Sakura, Matcha, Jupiter or Sunset the sheets, chips, dividers
 * and app-bar tints therefore sat a visible hue off the palette's own accents, which is
 * the same drift `Color.kt` documents for the dark tones. Each palette's dark half
 * already spells the ladder out; this is the light half's copy of it, written once
 * instead of four times.
 *
 * Takes the accent roles by name and fills the rest in - the neutrals are the app's,
 * not the palette's, which is the whole point.
 */
private fun paletteLight(
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    inversePrimary: Color,
    secondary: Color,
    onSecondary: Color,
    secondaryContainer: Color,
    onSecondaryContainer: Color,
    tertiary: Color,
    onTertiary: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
    surfaceTint: Color
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primaryContainer,
    onPrimaryContainer = onPrimaryContainer,
    inversePrimary = inversePrimary,
    secondary = secondary,
    onSecondary = onSecondary,
    secondaryContainer = secondaryContainer,
    onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary,
    onTertiary = onTertiary,
    tertiaryContainer = tertiaryContainer,
    onTertiaryContainer = onTertiaryContainer,
    background = LightBgMain,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    surfaceDim = LightSurfaceDim,
    surfaceBright = LightSurfaceBright,
    surfaceTint = surfaceTint,
    inverseSurface = DarkSurfaceContainer,
    inverseOnSurface = DarkTextPrimary,
    outline = LightBorder,
    outlineVariant = Color(0xFFD8E1EC),
    scrim = Color(0xFF000000)
)
