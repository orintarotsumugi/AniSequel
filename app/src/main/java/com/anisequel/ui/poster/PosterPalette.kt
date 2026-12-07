package com.anisequel.ui.poster

import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.ui.theme.DynamicThemeBuilder
import kotlin.math.abs

/**
 * The colours one poster is drawn with.
 *
 * ## Why a poster does not use the app's colour scheme
 *
 * The app's surface is the reader's theme; a poster is a picture someone will
 * post somewhere else. It has to be legible on its own, next to a completely
 * different app's background, so every theme brings its own ink and paper and
 * only borrows the title's *accent*. That accent is the cover's colour, which is
 * what makes four posters of four titles look like four titles rather than four
 * copies of one template.
 *
 * ## Why the accent goes through the theme builder
 *
 * A raw extracted seed can be near-black on a black poster or near-white on
 * paper. `DynamicThemeBuilder` answers with a tone the Material ladder considers
 * legible for the given darkness, which is exactly the question "can this sit on
 * this paper".
 */
data class PosterPalette(
    val theme: PosterTheme,
    val paper: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentInk: Color,
    val panel: Color,
    val hairline: Color,
    val isDark: Boolean
)

/** Resolves the palette for [theme] from the title's accent, defaulting per theme. */
fun posterPalette(theme: PosterTheme, accentArgb: Int?): PosterPalette {
    val seed = accentArgb?.let { Color(it) }
    return when (theme) {
        PosterTheme.MINIMAL -> {
            val paper = Color(0xFFF6F1E8)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFF9A5B3C)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFF1C1915),
                inkMuted = Color(0xFF6F6558),
                accent = darken(accent, 0.72f),
                accentInk = paper,
                panel = Color(0xFFEFE8DB),
                hairline = Color(0xFF1C1915).copy(alpha = 0.16f),
                isDark = false
            )
        }
        PosterTheme.CINEMATIC -> {
            val paper = Color(0xFF0B0B0D)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFFC9A15A)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFFF4F1EA),
                inkMuted = Color(0xFFB3B0A8),
                accent = lighten(accent, 0.82f),
                accentInk = paper,
                panel = Color(0xFF15151A),
                hairline = Color.White.copy(alpha = 0.18f),
                isDark = true
            )
        }
        PosterTheme.COLORFUL -> {
            val paper = Color(0xFFFDF7EE)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFF2F6BFF)
            val pop = saturated(accent)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFF101014),
                inkMuted = Color(0xFF3B3B44),
                accent = pop,
                accentInk = readableInk(pop),
                panel = pop.copy(alpha = 0.16f),
                hairline = Color(0xFF101014).copy(alpha = 0.22f),
                isDark = false
            )
        }
        PosterTheme.MAGAZINE -> {
            val paper = Color(0xFFFBF8F2)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFFC0272D)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFF14130F),
                inkMuted = Color(0xFF57534A),
                // The masthead rule is the magazine's own red, not the cover's:
                // it is the one colour that has to survive every title.
                accent = Color(0xFFC0272D),
                accentInk = paper,
                panel = accent.copy(alpha = 0.10f),
                hairline = Color(0xFF14130F).copy(alpha = 0.28f),
                isDark = false
            )
        }
    }
}

/** Whether white or near-black reads better on [background]. */
fun readableInk(background: Color): Color {
    val luminance = 0.299f * background.red + 0.587f * background.green + 0.114f * background.blue
    return if (luminance > 0.62f) Color(0xFF101014) else Color(0xFFFDF7EE)
}

private fun darken(color: Color, amount: Float): Color = Color(
    red = color.red * amount,
    green = color.green * amount,
    blue = color.blue * amount,
    alpha = color.alpha
)

private fun lighten(color: Color, amount: Float): Color = Color(
    red = color.red + (1f - color.red) * (1f - amount),
    green = color.green + (1f - color.green) * (1f - amount),
    blue = color.blue + (1f - color.blue) * (1f - amount),
    alpha = color.alpha
)

/**
 * Pulls an accent away from grey so a washed-out cover still reads as a colour.
 *
 * A poster's accent is the one place saturation matters more than fidelity, and
 * an HCT-generated tone for a grey poster is a grey rule. The chroma is scaled up
 * toward full saturation rather than replaced, so a blue stays blue.
 */
private fun saturated(color: Color): Color {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    val lightness = (max + min) / 2f
    if (abs(max - min) > 0.18f) return color
    val boost = if (lightness > 0.5f) -0.18f else 0.18f
    return Color(
        red = (color.red + boost).coerceIn(0.05f, 0.95f),
        green = color.green.coerceIn(0.05f, 0.95f),
        blue = (color.blue - boost).coerceIn(0.05f, 0.95f),
        alpha = color.alpha
    )
}
