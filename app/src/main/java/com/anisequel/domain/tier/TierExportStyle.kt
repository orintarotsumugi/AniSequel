package com.anisequel.domain.tier

/**
 * How an exported tier list is dressed: its paper, and what colours its rows wear.
 *
 * The PNG exporter used to hard-code one dark palette (`0xFF14110F` and friends),
 * so every exported board looked like the app's dark theme whether the reader
 * wanted that or not, and there was no way to say "same list, lighter paper" the
 * way the poster studio lets a poster change theme. These types are that choice,
 * kept in the domain beside [TierListSvg.Palette] because both exporters - the
 * PNG canvas and the SVG writer - read the same palette, and a theme the two
 * renderers disagreed about would export a different document depending on the
 * format picked.
 *
 * [TierExportTheme.ANISEQUEL_DARK] is byte-for-byte the palette that was
 * hard-coded, so the default export does not change: a theme is an offer, not a
 * restyle of what already ships. The newer papers deliberately sit beside it
 * rather than replacing it.
 */

/**
 * The paper an export is drawn on, with the inks that stay legible on it.
 *
 * [TierListSvg.Palette.labelText] stays null in every theme: the tier gutter ink
 * is chosen per row by [tierLabelInk] from the row's own colour, and pinning one
 * ink to the paper would put it back under the contrast floor on amber rows.
 *
 * [tagline] is shown under the theme's name in the picker card. It is not sent
 * into the document; it only helps someone pick a paper without decoding a
 * colour swatch.
 */
enum class TierExportTheme(
    val displayName: String,
    val tagline: String,
    val palette: TierListSvg.Palette
) {
    ANISEQUEL_DARK(
        "AniSequel",
        "The app's original dark paper",
        TierListSvg.Palette(
            background = 0xFF14110F,
            headingText = 0xFFFFFFFF,
            subheadingText = 0xB3FFFFFF,
            captionText = 0xE6FFFFFF,
            tileFill = 0xFF2A2522,
            tileStroke = 0x33FFFFFF
        )
    ),
    PAPER(
        "Paper",
        "Warm cream with espresso ink",
        TierListSvg.Palette(
            background = 0xFFF5ECDF,
            headingText = 0xFF1D1711,
            subheadingText = 0xB31D1711,
            captionText = 0xE61D1711,
            tileFill = 0xFFE7D9C4,
            tileStroke = 0x261D1711
        )
    ),
    NOIR(
        "Noir",
        "Deep black, bright ink",
        TierListSvg.Palette(
            background = 0xFF08090B,
            headingText = 0xFFF7F7F8,
            subheadingText = 0x99F7F7F8,
            captionText = 0xE6F7F7F8,
            tileFill = 0xFF191B20,
            tileStroke = 0x33FFFFFF
        )
    ),
    PORCELAIN(
        "Porcelain",
        "Clean white with cool grey tiles",
        TierListSvg.Palette(
            background = 0xFFFFFEFB,
            headingText = 0xFF14151A,
            subheadingText = 0x8014151A,
            captionText = 0xE614151A,
            tileFill = 0xFFEEF0F4,
            tileStroke = 0x1F14151A
        )
    ),
    MIDNIGHT(
        "Midnight",
        "Deep navy for late-night boards",
        TierListSvg.Palette(
            background = 0xFF091026,
            headingText = 0xFFF0F5FF,
            subheadingText = 0xB3F0F5FF,
            captionText = 0xE6F0F5FF,
            tileFill = 0xFF152242,
            tileStroke = 0x334E7BFF
        )
    ),
    SAKURA(
        "Sakura",
        "Soft blush pink and plum ink",
        TierListSvg.Palette(
            background = 0xFFFFEEF4,
            headingText = 0xFF431325,
            subheadingText = 0x99431325,
            captionText = 0xE6431325,
            tileFill = 0xFFF9D8E4,
            tileStroke = 0x26431325
        )
    ),
    OCEAN(
        "Ocean",
        "Deep sea teal with bright foam",
        TierListSvg.Palette(
            background = 0xFF04232E,
            headingText = 0xFFE9FCFF,
            subheadingText = 0xB3E9FCFF,
            captionText = 0xE6E9FCFF,
            tileFill = 0xFF0B3A4A,
            tileStroke = 0x336BE4FF
        )
    ),
    SUNSET(
        "Sunset",
        "Dusky red and an amber glow",
        TierListSvg.Palette(
            background = 0xFF2B110D,
            headingText = 0xFFFFEEDC,
            subheadingText = 0xB3FFEEDC,
            captionText = 0xE6FFEEDC,
            tileFill = 0xFF492218,
            tileStroke = 0x33FFC58A
        )
    ),
    LAVENDER(
        "Lavender",
        "Pale lilac with violet ink",
        TierListSvg.Palette(
            background = 0xFFF1ECFF,
            headingText = 0xFF291A4D,
            subheadingText = 0xB3291A4D,
            captionText = 0xE6291A4D,
            tileFill = 0xFFE2D9FA,
            tileStroke = 0x26291A4D
        )
    ),
    AURORA(
        "Aurora",
        "Night teal with a mint shimmer",
        TierListSvg.Palette(
            background = 0xFF071B22,
            headingText = 0xFFE9FFF8,
            subheadingText = 0xB3E9FFF8,
            captionText = 0xE6E9FFF8,
            tileFill = 0xFF10343C,
            tileStroke = 0x3364F5C8
        )
    ),
    EMBER(
        "Ember",
        "Charcoal warmed by orange light",
        TierListSvg.Palette(
            background = 0xFF1B0F0A,
            headingText = 0xFFFFEEE2,
            subheadingText = 0xB3FFEEE2,
            captionText = 0xE6FFEEE2,
            tileFill = 0xFF372014,
            tileStroke = 0x33FF9E5E
        )
    ),
    MATCHA(
        "Matcha",
        "Soft green paper and forest ink",
        TierListSvg.Palette(
            background = 0xFFF0F4E7,
            headingText = 0xFF1F3119,
            subheadingText = 0xB31F3119,
            captionText = 0xE61F3119,
            tileFill = 0xFFDEE9D0,
            tileStroke = 0x261F3119
        )
    )
}

/**
 * The palette for this theme, or one derived from a chosen background colour.
 *
 * A custom background only overrides the paper; the inks are re-derived from it
 * rather than kept from the theme, because the theme's white heading on a cream
 * swatch is the exact illegible combination the themes exist to avoid. The ink
 * is [tierLabelInk]'s answer for that paper (whichever of black/white contrasts
 * better), the subheading and caption are the same ink at the alphas every theme
 * uses, and the tile fill/stroke step to the matching neutral family. The tier
 * label ink stays per-row: it depends on the row colour, not the paper.
 */
fun TierExportTheme.palette(backgroundOverride: Long?): TierListSvg.Palette {
    if (backgroundOverride == null) return palette
    val ink = tierLabelInk(backgroundOverride)
    val onLightPaper = ink == TIER_LABEL_INK_DARK
    return TierListSvg.Palette(
        background = backgroundOverride,
        headingText = ink,
        subheadingText = withAlpha(ink, 0xB3),
        captionText = withAlpha(ink, 0xE6),
        tileFill = if (onLightPaper) 0xFFE9E4D8 else 0xFF2A2522,
        tileStroke = if (onLightPaper) 0x261C1915 else 0x33FFFFFF
    )
}

/** [colorArgb] with its alpha byte replaced by [alpha] (0..255). */
private fun withAlpha(colorArgb: Long, alpha: Long): Long =
    (colorArgb and 0x00FFFFFFL) or (alpha shl 24)

/**
 * Blends two opaque ARGB colours channel by channel. Kept here as plain integer
 * arithmetic because the PNG canvas, the Compose preview and the SVG writer all
 * need the same two gradient stops, and a renderer that mixes its own would be
 * the one place the three exports disagreed.
 */
fun tierExportMixArgb(base: Long, overlay: Long, fraction: Float): Long {
    val t = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Long {
        val a = (base shr shift) and 0xFFL
        val b = (overlay shr shift) and 0xFFL
        return (a + (b - a) * t).toLong().coerceIn(0L, 255L)
    }
    return (0xFFL shl 24) or
        (channel(16) shl 16) or
        (channel(8) shl 8) or
        channel(0)
}

/** The tinted stop shared by the PNG, preview and SVG gradient backgrounds. */
fun tierExportGradientStop(palette: TierListSvg.Palette, strength: Float): Long =
    tierExportMixArgb(
        base = palette.background,
        overlay = palette.headingText,
        fraction = 0.06f + strength.coerceIn(0f, 1f) * 0.26f
    )

/** The edge colour of the vignette variant. */
fun tierExportVignetteEdge(palette: TierListSvg.Palette, strength: Float): Long =
    tierExportMixArgb(
        base = palette.background,
        overlay = palette.headingText,
        fraction = 0.10f + strength.coerceIn(0f, 1f) * 0.34f
    )

/** Which paper fill sits behind the rows, heading and posters. */
enum class TierExportBackgroundMode(
    val displayName: String,
    val description: String
) {
    SOLID(
        "Solid",
        "One flat paper colour, matching the original export."
    ),
    GRADIENT(
        "Gradient",
        "A soft top-to-bottom wash from paper into the heading ink."
    ),
    VIGNETTE(
        "Vignette",
        "Paper with a gentle edge glow that deepens toward the corners."
    )
}

/** How strongly [TierExportBackgroundMode] tints the paper. */
const val TIER_EXPORT_DEFAULT_BACKGROUND_STRENGTH = 0.55f

/**
 * Adjusts the paper's polarity without throwing away the chosen theme's inks
 * and row colours. [ORIGINAL] is the identity, so existing exports stay exact;
 * the other entries re-derive the palette's ink and tile roles for the new paper.
 */
enum class TierExportTone(
    val displayName: String,
    val description: String
) {
    ORIGINAL("Theme", "Keep the paper's original polarity."),
    DARK("Dark", "Deepen the paper toward charcoal with light ink."),
    LIGHT("Light", "Lift the paper toward cream with dark ink."),
    PURE_BLACK("Pure black", "Flatten the paper to true black with light ink.")
}

/**
 * Background colours offered beside the themes, as ARGB longs.
 *
 * A short, reviewed set rather than a colour wheel: the export sheet has no
 * colour-picker precedent for a free hue, and a swatch the reader cannot preview
 * is a guess at their own export. Every entry works with every theme because the
 * inks re-derive from the paper (see [palette]).
 */
val TierExportBackgrounds: List<Long> = listOf(
    0xFF14110F, // AniSequel ink
    0xFF08090B, // Near black
    0xFFFFFFFF, // White
    0xFFF5ECDF, // Warm paper
    0xFF091026, // Midnight navy
    0xFF04232E, // Ocean teal
    0xFF2B110D, // Sunset red
    0xFFF1ECFF, // Lavender mist
    0xFF071B22, // Aurora night
    0xFF1B0F0A, // Ember charcoal
    0xFFF0F4E7, // Matcha paper
    0xFF10271B, // Forest floor
    0xFF251431, // Plum wine
    0xFFE8DBC5, // Sand
    0xFFFFEEF4, // Sakura blush
    0xFF1E2A45, // Slate blue
    0xFF3A1E19, // Roasted brown
    0xFFE7F3F0 // Sea glass
)

/**
 * A ready-made set of row colours for the export, applied by row position.
 *
 * Recolouring every tier at once is how the desktop tier makers dress a board
 * ("Theme" in their editors), and it is the one part of an export's look the
 * paper themes cannot reach: a board ranked in a personal palette still exports
 * in that palette on Paper. [YOURS] is the identity - the document's own
 * colours, untouched - and every preset cycles by index, so a nine-row list on a
 * six-colour preset reuses the first colours rather than running out.
 */
enum class TierExportRowPreset(val displayName: String, val colors: List<Long>) {
    YOURS("Yours", emptyList()),
    CLASSIC(
        "Classic",
        listOf(
            0xFFE5484D, 0xFFF76B15, 0xFFFFC53D, 0xFF30A46C, 0xFF0091FF, 0xFF8E8E93
        )
    ),
    PASTEL(
        "Pastel",
        listOf(
            0xFFF1948A, 0xFFECA35C, 0xFFF9DE8B, 0xFFA8D8B9, 0xFFA9CFF2, 0xFFC3B2F2,
            0xFFF4B8D8, 0xFFA5DBD5, 0xFFC9C9CE, 0xFFD9BC9F, 0xFFB3B8F2, 0xFFEAD9A8
        )
    ),
    NEON(
        "Neon",
        listOf(
            0xFFFF2E63, 0xFFFF7B00, 0xFFFFE600, 0xFF00E676, 0xFF00B0FF, 0xFFD500F9,
            0xFFFF4081, 0xFF00E5CC, 0xFF7C4DFF, 0xFF00E5FF
        )
    ),
    MONO(
        "Mono",
        listOf(
            0xFF3E4C63, 0xFF5B6B82, 0xFF7C8DA6, 0xFF9DB0C9, 0xFFBECFE6, 0xFF8A9BB5
        )
    ),
    SUNSET(
        "Sunset",
        listOf(
            0xFFD93A5C, 0xFFE86A2C, 0xFFFFB84D, 0xFFC7356B, 0xFF8E4FD8, 0xFFE754A6,
            0xFFFF8C42, 0xFFB81D4E
        )
    ),
    OCEAN(
        "Ocean",
        listOf(
            0xFF00A8CC, 0xFF007FA3, 0xFF43C6E0, 0xFF00D9BC, 0xFF3A5CE8, 0xFF48B8E8,
            0xFF00BF95, 0xFF0E7FA6
        )
    ),
    CANDY(
        "Candy",
        listOf(
            0xFFFF6AA2, 0xFFFFD066, 0xFF68D2FF, 0xFFAD80FF, 0xFF86E396, 0xFFFFA3A3,
            0xFF9CBFFF, 0xFFFFBCFF, 0xFFF7F7A8, 0xFFC2F7B8
        )
    ),
    VAPORWAVE(
        "Vaporwave",
        listOf(
            0xFFFF4FA3, 0xFFB14BFF, 0xFF4F8BFF, 0xFF35D6E8, 0xFFFF7E5F, 0xFFFFD166,
            0xFF9D6BFF, 0xFF38E8C2
        )
    ),
    FOREST(
        "Forest",
        listOf(
            0xFF2F6B4F, 0xFF4F8A5B, 0xFF7BA05B, 0xFFA7B56A, 0xFF3F7D6A, 0xFF6B8F71,
            0xFF8AA86E, 0xFF35695C
        )
    )
}

/**
 * The tiers as the export draws them: the document's own definitions under
 * [TierExportRowPreset.YOURS], or the same ids and labels carrying the preset's
 * colours by position.
 *
 * Only `colorArgb` changes. Ids, labels and score floors are the document's own
 * in every preset, because the export is a recolour of the reader's list, not a
 * different list: renaming or re-banding here would make the image disagree with
 * the board it claims to picture.
 */
fun applyTierExportRowPreset(
    tiers: List<TierDefinition>,
    preset: TierExportRowPreset
): List<TierDefinition> {
    if (preset == TierExportRowPreset.YOURS || preset.colors.isEmpty()) return tiers
    return tiers.mapIndexed { index, tier ->
        tier.copy(colorArgb = preset.colors[index % preset.colors.size])
    }
}
