package com.anisequel.ui.screens.profile

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.graphics.Color

/** Colours used by one exported-image template. */
internal data class WrapUpExportPalette(
    val backgroundTop: Color,
    val backgroundBottom: Color,
    val surface: Color,
    val onSurface: Color,
    val muted: Color,
    val accent: Color,
    val accentWarm: Color,
    val accentMint: Color,
    val track: Color
)

/**
 * Background looks the exported Wrap-Up can be drawn on.
 *
 * The renderer owns the actual motifs; this enum is the one list shared by the
 * picker, the renderer and the tests, so a new background cannot exist in the UI
 * without a palette for the bitmap. [AURORA] keeps the original purple card as
 * the default so existing exports and the renderer's baseline stay unchanged.
 */
internal enum class WrapUpExportTemplate(
    val label: String,
    val description: String,
    val palette: WrapUpExportPalette
) {
    AURORA(
        label = "Aurora",
        description = "Original purple night with soft violet and warm glows.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF161226),
            backgroundBottom = Color(0xFF2A1A3D),
            surface = Color(0x1FFFFFFF),
            onSurface = Color(0xFFF7F2FF),
            muted = Color(0xFFB9AECF),
            accent = Color(0xFF9C7CFF),
            accentWarm = Color(0xFFFF9F6E),
            accentMint = Color(0xFF6FE3C1),
            track = Color(0x2EFFFFFF)
        )
    ),
    MIDNIGHT(
        label = "Midnight",
        description = "Deep blue with a star field and electric blue accents.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF06111F),
            backgroundBottom = Color(0xFF12304A),
            surface = Color(0x1FFFFFFF),
            onSurface = Color(0xFFF1F8FF),
            muted = Color(0xFFA6BCD4),
            accent = Color(0xFF5CB8FF),
            accentWarm = Color(0xFFFFD166),
            accentMint = Color(0xFF70E1C4),
            track = Color(0x2EFFFFFF)
        )
    ),
    SUNSET(
        label = "Sunset",
        description = "Warm coral dusk with a glowing sun and ring highlights.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF2B1120),
            backgroundBottom = Color(0xFF5B2433),
            surface = Color(0x24FFFFFF),
            onSurface = Color(0xFFFFF3E8),
            muted = Color(0xFFE7BDB4),
            accent = Color(0xFFFF7A59),
            accentWarm = Color(0xFFFFC857),
            accentMint = Color(0xFF9DE8D0),
            track = Color(0x2EFFFFFF)
        )
    ),
    SAKURA(
        label = "Sakura",
        description = "Plum twilight with drifting blossom petals and pink accents.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF23122C),
            backgroundBottom = Color(0xFF4A2348),
            surface = Color(0x24FFFFFF),
            onSurface = Color(0xFFFFF3FA),
            muted = Color(0xFFDAB9D0),
            accent = Color(0xFFFF8DBB),
            accentWarm = Color(0xFFFFD3A2),
            accentMint = Color(0xFFA7F0D0),
            track = Color(0x30FFFFFF)
        )
    )
}

/** One content block that can be left out of the exported image. */
internal enum class WrapUpExportSection(
    val label: String,
    val testKey: String
) {
    STATS(label = "Stats", testKey = "stats"),
    SPOTLIGHTS(label = "Spotlights", testKey = "spotlights"),
    TITLES(label = "Top titles", testKey = "titles"),
    BREAKDOWNS(label = "Breakdowns", testKey = "breakdowns"),
    HIGHLIGHTS(label = "Highlights", testKey = "highlights")
}

/**
 * Choices for one export render.
 *
 * Defaults describe the complete card, so every existing call site that omits
 * options keeps the original file. The header and footer are always drawn - they
 * identify whose recap this is and where it came from.
 */
internal data class WrapUpExportOptions(
    val template: WrapUpExportTemplate = WrapUpExportTemplate.AURORA,
    val showStats: Boolean = true,
    val showSpotlights: Boolean = true,
    val showTitles: Boolean = true,
    val showBreakdowns: Boolean = true,
    val showHighlights: Boolean = true
)

internal fun WrapUpExportOptions.isSectionEnabled(section: WrapUpExportSection): Boolean = when (section) {
    WrapUpExportSection.STATS -> showStats
    WrapUpExportSection.SPOTLIGHTS -> showSpotlights
    WrapUpExportSection.TITLES -> showTitles
    WrapUpExportSection.BREAKDOWNS -> showBreakdowns
    WrapUpExportSection.HIGHLIGHTS -> showHighlights
}

internal fun WrapUpExportOptions.withSection(
    section: WrapUpExportSection,
    enabled: Boolean
): WrapUpExportOptions = when (section) {
    WrapUpExportSection.STATS -> copy(showStats = enabled)
    WrapUpExportSection.SPOTLIGHTS -> copy(showSpotlights = enabled)
    WrapUpExportSection.TITLES -> copy(showTitles = enabled)
    WrapUpExportSection.BREAKDOWNS -> copy(showBreakdowns = enabled)
    WrapUpExportSection.HIGHLIGHTS -> copy(showHighlights = enabled)
}

/**
 * Survives sheet recreation and rotation without making the options class
 * Parcelable. Stored as strings because a Bundle saver handles a homogeneous
 * list without reflection; an unknown template name falls back to the default
 * rather than crashing a restored sheet.
 */
internal val WrapUpExportOptionsSaver = listSaver<WrapUpExportOptions, String>(
    save = { options ->
        listOf(
            options.template.name,
            options.showStats.toString(),
            options.showSpotlights.toString(),
            options.showTitles.toString(),
            options.showBreakdowns.toString(),
            options.showHighlights.toString()
        )
    },
    restore = { values ->
        WrapUpExportOptions(
            template = WrapUpExportTemplate.entries.firstOrNull {
                it.name == values.getOrNull(0)
            } ?: WrapUpExportTemplate.AURORA,
            showStats = values.getOrNull(1)?.toBooleanStrictOrNull() ?: true,
            showSpotlights = values.getOrNull(2)?.toBooleanStrictOrNull() ?: true,
            showTitles = values.getOrNull(3)?.toBooleanStrictOrNull() ?: true,
            showBreakdowns = values.getOrNull(4)?.toBooleanStrictOrNull() ?: true,
            showHighlights = values.getOrNull(5)?.toBooleanStrictOrNull() ?: true
        )
    }
)
