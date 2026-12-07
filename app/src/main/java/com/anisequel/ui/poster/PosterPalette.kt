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
 * what makes posters of different titles look like different titles rather than
 * copies of one template.
 *
 * Two themes bend that accent rather than taking it as extracted: Noir lifts it to
 * full brightness so it can sit on black, and Zine presses it into a flat second
 * ink. Both hand a cover with no colour of its own a fixed fallback instead -
 * normalising a near-grey amplifies a rounding difference into a wrong hue.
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
            // Newsstand paper rather than the same cream as Minimal: the two were
            // within a few points of each other and read as one theme twice. A
            // cooler, brighter white is what lets the black masthead sit on it.
            val paper = Color(0xFFFFFDF7)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFFC0272D)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFF0E0D0B),
                inkMuted = Color(0xFF4E4A42),
                // The masthead rule is the magazine's own red, not the cover's:
                // it is the one colour that has to survive every title.
                accent = Color(0xFFC0272D),
                accentInk = paper,
                panel = Color(0xFF0E0D0B),
                hairline = Color(0xFF0E0D0B).copy(alpha = 0.30f),
                isDark = false
            )
        }
        PosterTheme.NOIR -> {
            // Not Cinematic's warm near-black: a neutral one, so the single hot
            // accent is the only colour on the page. The accent is pushed brighter
            // than Cinematic's because it carries the whole composition here
            // instead of sitting on top of artwork.
            val paper = Color(0xFF101114)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFFE2483D)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFFF7F5F0),
                inkMuted = Color(0xFF9A9CA3),
                // Not `brightest`: a cover that lent nothing gets the fallback
                // rather than a normalised rounding error.
                accent = brightest(accent),
                accentInk = Color(0xFF101114),
                panel = Color(0xFF1B1C21),
                hairline = Color.White.copy(alpha = 0.14f),
                isDark = true
            )
        }
        PosterTheme.ZINE -> {
            // Two flat inks on uncoated stock, the way a photocopied fanzine
            // separates: a cold black and one pigment. No gradient anywhere, which
            // is what every other theme in the set relies on.
            val paper = Color(0xFFF2EFE6)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFF1B4FD8)
            // A grey cover would print as a grey field, which is not a second ink:
            // it falls back to the theme's own blue.
            val pigment = if (isInkless(accent)) Color(0xFF1B4FD8) else flatten(accent)
            PosterPalette(
                theme = theme,
                paper = paper,
                ink = Color(0xFF141414),
                inkMuted = Color(0xFF4A4A46),
                accent = pigment,
                accentInk = readableInk(pigment),
                panel = Color(0xFF141414),
                hairline = Color(0xFF141414).copy(alpha = 0.22f),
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

/**
 * The most saturated, lightest version of a colour that still reads on near-black.
 *
 * An HCT tone for a dark cover comes back as a muted brick. On Cinematic that is
 * fine - the artwork is doing the work - but Noir has nothing else on the page, so
 * the accent is pushed to a chroma a film-title red would use.
 */
private fun brightest(color: Color): Color {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    // A cover with no hue of its own - a black poster, a grey still - has nothing
    // to brighten, and normalising a nearly-grey by its own near-zero chroma is
    // how "a dark cover" used to become pure violet-blue: the smallest rounding
    // difference in three channels was amplified to a full saturation. Those fall
    // back to the theme's own red, which is the colour a title card would use.
    if (max - min < 0.10f) return NOIR_FALLBACK
    val value = max.coerceAtLeast(0.72f)
    // The hue is rebuilt from the smallest channel rather than by scaling the
    // distances from the mean. That version left the mean where it was, so a
    // saturated red came back almost white - the one thing an accent on a black
    // poster must not be.
    val peak = max - min
    fun channel(value0: Float): Float = ((value0 - min) / peak).coerceIn(0f, 1f)
    val lifted = Color(
        red = channel(color.red),
        green = channel(color.green),
        blue = channel(color.blue),
        alpha = color.alpha
    )
    val scale = value / maxOf(lifted.red, lifted.green, lifted.blue, 0.01f)
    return Color(
        red = (lifted.red * scale).coerceIn(0f, 1f),
        green = (lifted.green * scale).coerceIn(0f, 1f),
        blue = (lifted.blue * scale).coerceIn(0f, 1f),
        alpha = color.alpha
    )
}

/** Noir's own accent, for a cover that has no colour to lend it. */
private val NOIR_FALLBACK = Color(0xFFE2483D)

/** Snaps a colour to a flat, printable pigment: full-ish chroma, no pastel wash. */
private fun flatten(color: Color): Color = Color(
    red = pigment(color.red),
    green = pigment(color.green),
    blue = pigment(color.blue),
    alpha = color.alpha
)

/** Whether [color] is grey enough that printing it as a second ink says nothing. */
private fun isInkless(color: Color): Boolean {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    return max - min < 0.14f
}

/**
 * One channel of a flat ink.
 *
 * Pushed *away* from the middle rather than toward the extremes: the first version
 * spread `(v - 0.5) * 1.35 + 0.5`, which drives a channel of 0.75 up to 0.84 - a
 * colour brighter than the one the cover gave - so a mid blue came out as a
 * fluorescent one and a red as orange. A poster printed in two inks wants the
 * cover's hue at full strength, not a new one.
 */
private fun pigment(value: Float): Float = when {
    value > 0.55f -> (value + 0.18f).coerceAtMost(1f)
    value < 0.45f -> (value - 0.12f).coerceAtLeast(0f)
    else -> value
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
