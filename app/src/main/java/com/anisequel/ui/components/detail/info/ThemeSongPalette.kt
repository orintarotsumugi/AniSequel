package com.anisequel.ui.components.detail.info

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * The theatre's picture scrims, shared and allocated once.
 *
 * The header and transport used to build a fresh two-stop gradient inside their
 * composables; they are constant black-to-clear ramps, so they live here as
 * top-level values and never enter composition.
 */
internal val ThemeSongPictureTopScrim = Brush.verticalGradient(
    listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
)

internal val ThemeSongPictureBottomScrim = Brush.verticalGradient(
    listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
)

/**
 * The theme player's palette, read once from the page's anime-derived scheme.
 *
 * ## Why the player needed its own palette
 *
 * The page already wraps this dialog in a [ColorScheme] built from the cover seed
 * and the cover's second hue (see `NovaInfoPage`). The player still looked flat
 * because every large surface washed the artwork and the scheme back to a nearly
 * neutral `surface` at 74-97% alpha: the seed only survived on one or two buttons.
 * Here the surfaces stay on the scheme's contrast-safe tone ladder, but they are
 * mixed a few degrees toward `primary` (the cover seed) and `tertiary` (the
 * cover accent), and the artwork wash carries both hues instead of neutral grey.
 *
 * ## Why it is one remembered object
 *
 * Each derived colour and gradient used to be rebuilt with `.copy(alpha = ...)`
 * and a new `Brush` list on every recomposition of the dialog, the audio stage,
 * the atoms and the transport. The palette is a pure function of the active
 * [ColorScheme], so it is remembered on that scheme and every surface reads the
 * same pre-built values - one allocation per palette change instead of one per
 * frame of playback or chrome animation.
 *
 * All foreground/background pairs still come from the scheme's own roles
 * (`onSurface` on `surfaceContainerHigh`, `onPrimary` on `primary`, etc.), so the
 * mix stays decorative and the contrast contract is the same one Material
 * guarantees.
 */
@Immutable
internal class ThemeSongPalette(
    val scheme: ColorScheme,
    /** Artwork wash: more visible than the old neutral veil, tinted by both cover hues. */
    val backdropVeil: Brush,
    /** Opaque anime-tinted stage glass, used behind the failure panel and fallback. */
    val stageGlass: Brush,
    /** The checking stage's artwork veil. */
    val checkingVeil: Brush,
    /** Tinted sheet controls (header actions, skip buttons). */
    val glass: Color,
    val glassBorder: Color,
    /** Tinted facts card. */
    val card: Color,
    val cardBorder: Color,
    /** Tinted transport panel. */
    val transport: Color,
    val transportBorder: Color,
    /** Gradient ring around the audio artwork tile. */
    val artworkRing: Brush,
    /** Play/pause gradient: cover seed into the cover's second hue. */
    val playBrush: Brush
)

/** Builds the player palette from the active anime scheme. */
internal fun themeSongPaletteFor(scheme: ColorScheme): ThemeSongPalette {
    val isDark = scheme.surface.luminance() < 0.5f
    val seed = scheme.primary
    val accent = scheme.tertiary
    val surface = scheme.surface
    val surfaceHigh = scheme.surfaceContainerHigh
    val surfaceLow = scheme.surfaceContainerLow

    // One wash instead of a zero-chroma surface gradient plus a separate tint:
    // the top keeps a little artwork visible while carrying the cover seed, the
    // bottom settles onto the elevated container in the cover's second hue. All
    // stops stay close enough to the scheme tones that onSurface still contrasts.
    // Light surfaces need a touch more veil to hold dark onSurface text over a
    // bright cover; both modes still let noticeably more art through than the old
    // 0.74-0.97 neutral wash did.
    val backdropVeil = Brush.verticalGradient(
        0f to lerp(surface, seed, 0.16f).copy(alpha = if (isDark) 0.64f else 0.70f),
        0.48f to lerp(surface, seed, 0.08f).copy(alpha = if (isDark) 0.80f else 0.85f),
        1f to lerp(surfaceHigh, accent, 0.12f).copy(alpha = 0.95f)
    )

    // The stage under non-picture content. High alpha keeps text contrast on the
    // scheme's own pair while the seed/accent give the panel the show's colour.
    val stageGlass = Brush.verticalGradient(
        0f to lerp(surfaceLow, seed, 0.10f).copy(alpha = 0.94f),
        0.55f to surfaceLow.copy(alpha = 0.96f),
        1f to lerp(surfaceLow, accent, 0.12f).copy(alpha = 0.98f)
    )

    val checkingVeil = Brush.verticalGradient(
        0f to lerp(surface, seed, 0.10f).copy(alpha = 0.70f),
        1f to lerp(surface, accent, 0.08f).copy(alpha = 0.96f)
    )

    val glass = lerp(surfaceHigh, seed, 0.08f)
    val glassBorder = scheme.outlineVariant.copy(alpha = 0.55f)
    val card = lerp(surfaceHigh, seed, 0.06f)
    val cardBorder = seed.copy(alpha = 0.22f)
    val transport = lerp(surfaceHigh, seed, 0.08f)
    val transportBorder = seed.copy(alpha = 0.20f)
    val artworkRing = Brush.linearGradient(listOf(seed, accent))
    val playBrush = Brush.linearGradient(
        listOf(seed, lerp(seed, accent, 0.55f))
    )

    return ThemeSongPalette(
        scheme = scheme,
        backdropVeil = backdropVeil,
        stageGlass = stageGlass,
        checkingVeil = checkingVeil,
        glass = glass,
        glassBorder = glassBorder,
        card = card,
        cardBorder = cardBorder,
        transport = transport,
        transportBorder = transportBorder,
        artworkRing = artworkRing,
        playBrush = playBrush
    )
}

/**
 * The active anime palette, cached per [ColorScheme].
 *
 * Remembered on the scheme object rather than in a long-lived store: the page
 * replaces the scheme only when the cover resolves or the mode switches, and a
 * cross-fade recomposes readers anyway. No `animateColorAsState` is stacked on
 * top of the scheme's own animated roles.
 */
@Composable
internal fun rememberThemeSongPalette(): ThemeSongPalette {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) { themeSongPaletteFor(scheme) }
}
