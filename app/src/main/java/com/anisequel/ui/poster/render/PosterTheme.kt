package com.anisequel.ui.poster.render

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.anisequel.domain.color.Contrast
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterTone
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
fun posterThemeSpec(design: PosterDesign, accentArgb: Int?): PosterThemeSpec =
    posterThemeSpec(
        theme = design.theme,
        accentArgb = accentArgb,
        tone = design.tone,
        backgroundArgb = design.backgroundArgb
    )

/**
 * Resolves a theme with the reader's tone and paper overrides applied.
 *
 * The no-argument default path returns the theme's own palette untouched, so an
 * existing design keeps the exact colours it was drawn with. Any override goes
 * through [withSurface], which re-derives ink and accent from the new paper for
 * the same reason the tier exporter does: a fixed ink on a flipped paper is how
 * an unreadable export is born.
 */
fun posterThemeSpec(
    theme: PosterTheme,
    accentArgb: Int?,
    tone: PosterTone = PosterTone.ORIGINAL,
    backgroundArgb: Long? = null
): PosterThemeSpec {
    val base = basePosterThemeSpec(theme, accentArgb)
    if (tone == PosterTone.ORIGINAL && backgroundArgb == null) return base
    return base.withSurface(tone, backgroundArgb)
}

private fun basePosterThemeSpec(theme: PosterTheme, accentArgb: Int?): PosterThemeSpec {
    val seed = accentArgb?.let { Color(it) }
    val palette = when (theme) {
        PosterTheme.MINIMAL -> {
            val paper = Color(0xFFF6F1E8)
            // Tone 40 (the light scheme's primary), not tone 80: this paper is
            // light, and a tone-80 pastel darkened in RGB still measured only
            // 2.87:1 against it - the accent is the poster's own colour, so it
            // has to be able to be read on the paper it prints on.
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFF9A5B3C)
            val printed = ensureOnPaper(darken(accent, 0.72f), paper, Color(0xFF1C1915))
            PosterPaletteSpec(
                paper = paper,
                ink = Color(0xFF1C1915),
                inkMuted = Color(0xFF6F6558),
                accent = printed,
                accentInk = readableInk(printed),
                panel = Color(0xFFEFE8DB),
                hairline = Color(0xFF1C1915).copy(alpha = 0.16f),
                isDark = false
            )
        }
        PosterTheme.CINEMATIC -> {
            val paper = Color(0xFF0B0B0D)
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFFC9A15A)
            // Lightened further than the 0.82 this used to be (18% toward white):
            // at 18% the warmest hues sat at 4.29:1 against both the paper and
            // the dark ink on them, under the 4.5:1 a headline needs. 40%
            // toward white clears both pairs for every hue (see the poster
            // contrast sweep in PosterThemeContrastTest).
            val printed = ensureDarkInkReadable(lighten(accent, 0.60f))
            PosterPaletteSpec(
                paper = paper,
                ink = Color(0xFFF4F1EA),
                inkMuted = Color(0xFFB3B0A8),
                accent = printed,
                accentInk = readableInk(printed),
                panel = Color(0xFF15151A),
                hairline = Color.White.copy(alpha = 0.18f),
                isDark = true
            )
        }
        PosterTheme.COLORFUL -> {
            val paper = Color(0xFFFDF7EE)
            // Tone 40, as MINIMAL: the tone-80 pastel this saturated measured as
            // low as 1.59:1 against this paper (a blue-violet headline on cream
            // was a watermark, not a headline).
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFF2F6BFF)
            val pop = ensureOnPaper(saturated(accent), paper, Color(0xFF101014))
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
            val printed = ensureDarkInkReadable(brightest(accent))
            PosterPaletteSpec(
                paper = paper,
                ink = Color(0xFFF7F5F0),
                inkMuted = Color(0xFF9A9CA3),
                accent = printed,
                // Not always the dark paper: `brightest` caps the *channel*
                // value, and a saturated blue at full value is still dark in
                // luminance (0.0722 weight), so dark ink on it measured 1.70:1
                // where the light ink reads at over 8:1. Measured, as elsewhere.
                accentInk = readableInk(printed),
                panel = Color(0xFF1B1C21),
                hairline = Color.White.copy(alpha = 0.14f),
                isDark = true
            )
        }
        PosterTheme.ZINE -> {
            val paper = Color(0xFFF2EFE6)
            // Tone 40, as MINIMAL: the flattened tone-80 pastel measured 1.01:1
            // against this paper for yellow-green covers - the second ink was
            // the same colour as the page.
            val accent = seed?.let { DynamicThemeBuilder.accentColor(it, dark = false) }
                ?: Color(0xFF1B4FD8)
            val pigment = ensureOnPaper(
                if (isInkless(accent)) Color(0xFF1B4FD8) else flatten(accent),
                paper,
                Color(0xFF141414)
            )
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
 * Re-derives the theme's palette for an overridden paper.
 *
 * The theme still owns the type, the ornament and the accent's starting hue; only
 * the surface and the roles that depend on its polarity move. Ink is whichever of
 * the two poster inks measures better on the paper, muted ink is the same ink
 * pulled toward the paper, and the accent is nudged until it clears 4.5:1 on the
 * paper it will actually be printed beside.
 */
private fun PosterThemeSpec.withSurface(tone: PosterTone, backgroundArgb: Long?): PosterThemeSpec {
    val source = backgroundArgb?.let { Color(it) } ?: palette.paper
    val paper = when (tone) {
        PosterTone.ORIGINAL -> source
        PosterTone.LIGHT -> mixColors(source, Color.White, 0.88f)
        PosterTone.DARK -> mixColors(source, Color(0xFF14110F), 0.86f)
        PosterTone.PURE_BLACK -> Color.Black
    }
    val isDark = paper.luminance() < 0.5f
    val ink = readableInk(paper)
    // Mix toward the pole that reads on this paper: white on a dark page, the
    // page's own ink on a light one. Checking against the fixed dark ink instead
    // let a lighter dark swatch stop the accent before it cleared 4.5:1 on the
    // paper it is actually printed beside.
    val accent = ensureOnPaper(palette.accent, paper, if (isDark) Color.White else ink)
    return copy(
        palette = palette.copy(
            paper = paper,
            ink = ink,
            inkMuted = mixColors(ink, paper, 0.42f),
            accent = accent,
            accentInk = readableInk(accent),
            panel = if (isDark) {
                mixColors(paper, Color.White, 0.07f)
            } else {
                mixColors(paper, ink, 0.06f)
            },
            hairline = ink.copy(alpha = if (isDark) 0.18f else 0.16f),
            isDark = isDark
        )
    )
}

/** The tinted stop shared by the renderer and the preview for a gradient page. */
fun posterBackgroundGradientStop(paper: Color, ink: Color, strength: Float): Color =
    mixColors(paper, ink, 0.06f + strength.coerceIn(0f, 1f) * 0.26f)

/** The corner colour of a vignette page. */
fun posterBackgroundVignetteEdge(paper: Color, ink: Color, strength: Float): Color =
    mixColors(paper, ink, 0.10f + strength.coerceIn(0f, 1f) * 0.34f)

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
    // Measured contrast, not a luminance threshold: the old weighted sum ran
    // on *encoded* channel values with a 0.62 cutoff, which reads a saturated
    // green (encoded 0.587, WCAG luminance 0.7152) as "dark" and put near-
    // white ink on it at 2.10:1 where the dark ink reads at 8.49:1. Picking
    // the candidate with the higher measured ratio cannot lose to either.
    val dark = Color(0xFF101014)
    val light = Color(0xFFFDF7EE)
    val bg = background.toArgb()
    val lightRatio = Contrast.ratio(light.toArgb(), bg)
    val darkRatio = Contrast.ratio(dark.toArgb(), bg)
    // Both brand inks sit slightly inside pure white and black, which leaves a
    // narrow mid-dark band where neither clears 4.5:1. Fall back to the pure
    // extremes there; one of them always clears 4.58:1 on any colour.
    if (maxOf(lightRatio, darkRatio) < 4.5) {
        val whiteRatio = Contrast.ratio(Color.White.toArgb(), bg)
        val blackRatio = Contrast.ratio(Color.Black.toArgb(), bg)
        return if (whiteRatio >= blackRatio) Color.White else Color.Black
    }
    return if (lightRatio >= darkRatio) light else dark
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
internal fun saturated(color: Color): Color {
    val max = maxOf(color.red, color.green, color.blue)
    val min = minOf(color.red, color.green, color.blue)
    if (abs(max - min) > 0.18f) return color
    val lightness = (max + min) / 2f
    // Scale each channel's distance from lightness: saturation is that
    // distance, so this widens it without moving any channel across another.
    // The old form added to red and subtracted from blue (reversed for dark
    // colours), which is a hue rotation toward blue/red - a washed warm
    // accent came out blue-dominant, a different colour rather than the
    // cover's at more strength.
    val boost = 1.8f
    fun channel(value: Float): Float =
        (lightness + (value - lightness) * boost).coerceIn(0.05f, 0.95f)
    return Color(
        red = channel(color.red),
        green = channel(color.green),
        blue = channel(color.blue)
    )
}

/**
 * Darkens [accent] toward [ink] until it holds 4.5:1 on [paper].
 *
 * A light paper's accent is printed *ink* - headlines and rules on the page -
 * and several derivations above can land it a full step too light for the
 * paper (a flattened yellow pigment measured 1.01:1 on cream). Mixing toward
 * the theme's own ink keeps the hue's direction and only spends the lightness
 * the paper cannot afford; bounded because the ink itself reads on the paper
 * by a wide margin.
 */
private fun ensureOnPaper(accent: Color, paper: Color, ink: Color): Color {
    var result = accent
    var steps = 0
    while (Contrast.ratio(result.toArgb(), paper.toArgb()) < 4.5 && steps < 12) {
        result = mixColors(result, ink, 0.12f)
        steps++
    }
    return result
}

/**
 * Lightens [accent] toward white until dark ink holds 4.5:1 on it.
 *
 * A dark paper's accent is read two ways at once: as ink on the paper, and as
 * a fill under dark ink. Both are the same luminance condition (the paper and
 * the ink are both near-black), and neither a channel-value lift (`brightest`)
 * nor a fixed lightening guarantees it - a saturated blue at full channel
 * value is still only 0.0722 in luminance. Toward white is the only direction
 * that raises every hue's luminance, and the loop stops as soon as the floor
 * is met, so accents that already read are untouched.
 */
private fun ensureDarkInkReadable(accent: Color): Color {
    var result = accent
    var steps = 0
    // 4.6, not 4.5: the themes' papers are a shade lighter than the ink, so a
    // result that barely clears 4.5 against the ink measured 4.49:1 against
    // the paper it is actually printed on.
    while (Contrast.ratio(DARK_INK_ARGB, result.toArgb()) < 4.6 && steps < 16) {
        result = mixColors(result, Color.White, 0.12f)
        steps++
    }
    return result
}

private const val DARK_INK_ARGB = 0xFF101014.toInt()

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

/** The palette alone, including the design's tone and paper overrides. */
fun posterPalette(design: PosterDesign, accentArgb: Int?): PosterPaletteSpec =
    posterThemeSpec(design, accentArgb).palette
