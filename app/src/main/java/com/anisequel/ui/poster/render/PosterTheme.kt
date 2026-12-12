package com.anisequel.ui.poster.render

import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.ui.theme.DynamicThemeBuilder
import kotlin.math.abs

/**
 * The visual language behind one of the six themes.
 *
 * A theme is not a tint: it decides type, where the artwork goes, what ornament
 * the page carries and which shapes the headline takes. Everything the planner
 * needs to answer "is this theme dark", "does the headline sit on the picture",
 * "does the masthead print the accent" is read from here rather than from a
 * `theme == PosterTheme.X` branch scattered through the layouts.
 */
data class PosterThemeSpec(
    val id: PosterTheme,
    val palette: PosterPaletteSpec,
    val type: PosterTypeSpec
) {
    /** Whether the headline is set over artwork, which needs a scrim, or under it. */
    val headlineOverArt: Boolean get() = id == PosterTheme.CINEMATIC || id == PosterTheme.NOIR
    val uppercaseHeadline: Boolean get() = id == PosterTheme.CINEMATIC || id == PosterTheme.COLORFUL
    val printsMasthead: Boolean get() = id == PosterTheme.MAGAZINE || id == PosterTheme.ZINE
    val outlinedChips: Boolean get() = id == PosterTheme.MINIMAL || id == PosterTheme.NOIR
    val denseHeadline: Boolean get() = id == PosterTheme.COLORFUL || id == PosterTheme.NOIR
}

/** The theme's palette, resolved from the title's own accent. */
data class PosterPaletteSpec(
    val paper: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentInk: Color,
    val panel: Color,
    val hairline: Color,
    val isDark: Boolean
)

/** Which of the three typefaces a theme sets each role in. */
data class PosterTypeSpec(
    val display: PosterFontFamily,
    val displayWeight: Int,
    val bodyFamily: PosterFontFamily,
    val label: PosterFontFamily,
    val displayTracking: Float,
    val labelTracking: Float
)

/**
 * Resolves one theme, for one title.
 *
 * The accent comes from the cover the app already read (see `CoverColors`), and
 * goes through `DynamicThemeBuilder` because a raw seed can be near-black on a
 * black poster: the builder answers with a tone the Material ladder considers
 * legible for the given paper. Every other ink is the theme's own, so a poster
 * is legible next to any app's background rather than only AniSequel's.
 */
fun posterThemeSpec(theme: PosterTheme, accentArgb: Int?): PosterThemeSpec {
    val seed = accentArgb?.let { Color(it) }
    val palette = when (theme) {
        PosterTheme.MINIMAL -> {
            val paper = Color(0xFFF6F1E8)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFF9A5B3C)
            PosterPaletteSpec(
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
            PosterPaletteSpec(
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
            PosterPaletteSpec(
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
            // The masthead rule is the magazine's own red rather than the cover's:
            // it is the one colour that has to survive every title on a newsstand.
            PosterPaletteSpec(
                paper = Color(0xFFFFFDF7),
                ink = Color(0xFF0E0D0B),
                inkMuted = Color(0xFF4E4A42),
                accent = Color(0xFFC0272D),
                accentInk = Color(0xFFFFFDF7),
                panel = Color(0xFF0E0D0B),
                hairline = Color(0xFF0E0D0B).copy(alpha = 0.30f),
                isDark = false
            )
        }
        PosterTheme.NOIR -> {
            val paper = Color(0xFF101114)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFFE2483D)
            PosterPaletteSpec(
                paper = paper,
                ink = Color(0xFFF7F5F0),
                inkMuted = Color(0xFF9A9CA3),
                accent = brightest(accent),
                accentInk = paper,
                panel = Color(0xFF1B1C21),
                hairline = Color.White.copy(alpha = 0.14f),
                isDark = true
            )
        }
        PosterTheme.ZINE -> {
            val paper = Color(0xFFF2EFE6)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = true) }
                ?: Color(0xFF1B4FD8)
            val pigment = if (isInkless(accent)) Color(0xFF1B4FD8) else flatten(accent)
            PosterPaletteSpec(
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
    return PosterThemeSpec(id = theme, palette = palette, type = typeSpecFor(theme))
}

/**
 * The type a theme is set in.
 *
 * The weights are the platform's own integer weights (400 regular, 700 bold, 900
 * black) because [PosterPaint] hands them to `Typeface.create`, and a Compose
 * `FontWeight` would have to be mapped back anyway.
 */
private fun typeSpecFor(theme: PosterTheme): PosterTypeSpec = when (theme) {
    // A paper poster: one serif, set quiet, with wide small-caps labels.
    PosterTheme.MINIMAL -> PosterTypeSpec(
        display = PosterFontFamily.SERIF,
        displayWeight = 400,
        bodyFamily = PosterFontFamily.SERIF,
        label = PosterFontFamily.SANS,
        displayTracking = 0f,
        labelTracking = 0.09f
    )
    // A film poster: a tight grotesque title over art, a wide credit line.
    PosterTheme.CINEMATIC -> PosterTypeSpec(
        display = PosterFontFamily.SANS,
        displayWeight = 700,
        bodyFamily = PosterFontFamily.SANS,
        label = PosterFontFamily.SANS,
        displayTracking = -0.01f,
        labelTracking = 0.18f
    )
    PosterTheme.COLORFUL -> PosterTypeSpec(
        display = PosterFontFamily.SANS,
        displayWeight = 900,
        bodyFamily = PosterFontFamily.SANS,
        label = PosterFontFamily.SANS,
        displayTracking = -0.012f,
        labelTracking = 0.07f
    )
    // Newsstand: a serif headline, the masthead in the paper's own sans.
    PosterTheme.MAGAZINE -> PosterTypeSpec(
        display = PosterFontFamily.SERIF,
        displayWeight = 700,
        bodyFamily = PosterFontFamily.SERIF,
        label = PosterFontFamily.SANS,
        displayTracking = -0.008f,
        labelTracking = 0.07f
    )
    // A title card: heavy, tightly tracked sans on black, a whisper of a label.
    PosterTheme.NOIR -> PosterTypeSpec(
        display = PosterFontFamily.SANS,
        displayWeight = 900,
        bodyFamily = PosterFontFamily.SANS,
        label = PosterFontFamily.SANS,
        displayTracking = -0.02f,
        labelTracking = 0.24f
    )
    // Two inks and a photocopier: the paper's own bold sans, stencil labels.
    PosterTheme.ZINE -> PosterTypeSpec(
        display = PosterFontFamily.SANS,
        displayWeight = 700,
        bodyFamily = PosterFontFamily.SANS,
        label = PosterFontFamily.SANS,
        displayTracking = -0.006f,
        labelTracking = 0.14f
    )
}

/** Whether white or near-black reads better on [background]. */
fun readableInk(background: Color): Color {
    val luminance = 0.299f * background.red + 0.587f * background.green + 0.114f * background.blue
    return if (luminance > 0.62f) Color(0xFF101014) else Color(0xFFFDF7EE)
}

/** Noir's own accent, for a cover that has no colour to lend it. */
private val NOIR_FALLBACK = Color(0xFFE2483D)

/**
 * The most saturated, lightest version of a colour that still reads on near-black.
 *
 * An HCT tone for a dark cover comes back as a muted brick. On Cinematic that is
 * fine - the artwork does the work - but Noir has nothing else on the page, so
 * its accent is pushed to a chroma a film-title red would use. A cover with no
 * hue of its own falls back instead of normalising a rounding difference into a
 * full violet: that is what turned every grey still into the same purple.
 */
private fun brightest(color: Color): Color {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    if (max - min < 0.10f) return NOIR_FALLBACK
    val value = max.coerceAtLeast(0.72f)
    val peak = max - min
    fun channel(value0: Float): Float = ((value0 - min) / peak).coerceIn(0f, 1f)
    val lifted = Color(red = channel(color.red), green = channel(color.green), blue = channel(color.blue))
    val scale = value / maxOf(lifted.red, lifted.green, lifted.blue, 0.01f)
    return Color(
        red = (lifted.red * scale).coerceIn(0f, 1f),
        green = (lifted.green * scale).coerceIn(0f, 1f),
        blue = (lifted.blue * scale).coerceIn(0f, 1f)
    )
}

/** Snaps a colour to a flat, printable pigment: full-ish chroma, no pastel wash. */
private fun flatten(color: Color): Color = Color(
    red = pigment(color.red),
    green = pigment(color.green),
    blue = pigment(color.blue)
)

/** Whether [color] is grey enough that printing it as a second ink says nothing. */
private fun isInkless(color: Color): Boolean {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    return max - min < 0.14f
}

/**
 * One channel of a flat ink: pushed *away* from the middle, never toward the
 * extremes. Scaling from 0.5 left a mid blue fluorescent and a red orange,
 * which is a different colour rather than the cover's at full strength.
 */
private fun pigment(value: Float): Float = when {
    value > 0.55f -> (value + 0.18f).coerceAtMost(1f)
    value < 0.45f -> (value - 0.12f).coerceAtLeast(0f)
    else -> value
}

private fun darken(color: Color, amount: Float): Color = Color(
    red = color.red * amount,
    green = color.green * amount,
    blue = color.blue * amount
)

private fun lighten(color: Color, amount: Float): Color = Color(
    red = color.red + (1f - color.red) * (1f - amount),
    green = color.green + (1f - color.green) * (1f - amount),
    blue = color.blue + (1f - color.blue) * (1f - amount)
)

/**
 * Pulls an accent away from grey so a washed-out cover still reads as a colour.
 *
 * A poster's accent is the one place saturation matters more than fidelity, and
 * an HCT tone for a grey poster is a grey rule. The hue is scaled rather than
 * replaced, so a blue stays blue.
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
        blue = (color.blue - boost).coerceIn(0.05f, 0.95f)
    )
}

/** Mixes [from] toward [to] by [amount], which is how the tints are derived. */
fun mixColors(from: Color, to: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = from.alpha + (to.alpha - from.alpha) * t
    )
}

/** The palette alone, for the preview's frame and the theme picker. */
fun posterPalette(theme: PosterTheme, accentArgb: Int?): PosterPaletteSpec =
    posterThemeSpec(theme, accentArgb).palette
