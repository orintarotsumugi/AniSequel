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
 * restyle of what already ships.
 */

/**
 * The paper an export is drawn on, with the inks that stay legible on it.
 *
 * [TierListSvg.Palette.labelText] stays null in every theme: the tier gutter ink
 * is chosen per row by [tierLabelInk] from the row's own colour, and pinning one
 * ink to the paper would put it back under the contrast floor on amber rows.
 */
enum class TierExportTheme(
    val displayName: String,
    val palette: TierListSvg.Palette
) {
    ANISEQUEL_DARK(
        "AniSequel",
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
        TierListSvg.Palette(
            background = 0xFFF6F1E8,
            headingText = 0xFF1C1915,
            subheadingText = 0xB31C1915,
            captionText = 0xE61C1915,
            tileFill = 0xFFE7DFCE,
            tileStroke = 0x261C1915
        )
    ),
    NOIR(
        "Noir",
        TierListSvg.Palette(
            background = 0xFF000000,
            headingText = 0xFFF5F5F5,
            subheadingText = 0x99FFFFFF,
            captionText = 0xE6FFFFFF,
            tileFill = 0xFF1B1C21,
            tileStroke = 0x33FFFFFF
        )
    ),
    PORCELAIN(
        "Porcelain",
        TierListSvg.Palette(
            background = 0xFFFFFFFF,
            headingText = 0xFF101014,
            subheadingText = 0x80101014,
            captionText = 0xE6101014,
            tileFill = 0xFFECECF1,
            tileStroke = 0x1F101014
        )
    ),
    MIDNIGHT(
        "Midnight",
        TierListSvg.Palette(
            background = 0xFF0B1020,
            headingText = 0xFFEDF2FF,
            subheadingText = 0xB3EDF2FF,
            captionText = 0xE6EDF2FF,
            tileFill = 0xFF182238,
            tileStroke = 0x33FFFFFF
        )
    ),
    SAKURA(
        "Sakura",
        TierListSvg.Palette(
            background = 0xFFFBEEF2,
            headingText = 0xFF3A1420,
            subheadingText = 0x993A1420,
            captionText = 0xE63A1420,
            tileFill = 0xFFF6DCE4,
            tileStroke = 0x263A1420
        )
    ),
    OCEAN(
        "Ocean",
        TierListSvg.Palette(
            background = 0xFF06222B,
            headingText = 0xFFE6FBFF,
            subheadingText = 0xB3E6FBFF,
            captionText = 0xE6E6FBFF,
            tileFill = 0xFF0E3A47,
            tileStroke = 0x33FFFFFF
        )
    ),
    SUNSET(
        "Sunset",
        TierListSvg.Palette(
            background = 0xFF2A1210,
            headingText = 0xFFFFE8D6,
            subheadingText = 0xB3FFE8D6,
            captionText = 0xE6FFE8D6,
            tileFill = 0xFF47231C,
            tileStroke = 0x33FFFFFF
        )
    ),
    LAVENDER(
        "Lavender",
        TierListSvg.Palette(
            background = 0xFFF0EBFA,
            headingText = 0xFF2A1A4A,
            subheadingText = 0xB32A1A4A,
            captionText = 0xE62A1A4A,
            tileFill = 0xFFE2D8F5,
            tileStroke = 0x262A1A4A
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
 * Background colours offered beside the themes, as ARGB longs.
 *
 * A short, reviewed set rather than a colour wheel: the export sheet has no
 * colour-picker precedent for a free hue, and a swatch the reader cannot preview
 * is a guess at their own export. Every entry works with every theme because the
 * inks re-derive from the paper (see [palette]).
 */
val TierExportBackgrounds: List<Long> = listOf(
    0xFF14110F, // AniSequel ink
    0xFF000000, // Black
    0xFFFFFFFF, // White
    0xFFF6F1E8, // Cream
    0xFF0B1020, // Midnight
    0xFF0E2A2E, // Deep teal
    0xFF241430, // Plum
    0xFF12271C, // Forest
    0xFFE8DCC8, // Sand
    0xFFFBEEF2, // Sakura
    0xFF06222B, // Ocean deep
    0xFF2A1210, // Sunset plum
    0xFFF0EBFA, // Lavender
    0xFFFFF3D6 // Warm sand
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
            0xFFE5484D, 0xFFF76B15, 0xFFFFC53D, 0xFFD93A6E, 0xFF9B5DE5, 0xFFF15BB5,
            0xFFFF9E4F, 0xFFC9184A
        )
    ),
    OCEAN(
        "Ocean",
        listOf(
            0xFF00B4D8, 0xFF0096C7, 0xFF48CAE4, 0xFF00F5D4, 0xFF4361EE, 0xFF4CC9F0,
            0xFF06D6A0, 0xFF118AB2
        )
    ),
    CANDY(
        "Candy",
        listOf(
            0xFFFF70A6, 0xFFFFD670, 0xFF70D6FF, 0xFFB388FF, 0xFF8CE99A, 0xFFFFA8A8,
            0xFFA0C4FF, 0xFFFFC6FF, 0xFFFDFFB6, 0xFFCAFFBF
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
