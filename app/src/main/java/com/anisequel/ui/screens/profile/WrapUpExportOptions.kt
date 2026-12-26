/*
 * Export-studio options, tone palettes, format sizes and background modes are
 * adapted behaviour from AniSync (https://github.com/Marco-9456/AniSync) by
 * Marco-9456 / Mohammed.Aldakhil (https://github.com/Marco-9456), licensed
 * under the GNU General Public License v3.0. Upstream references:
 * presentation/share/studio/ShareStudioScreen.kt, StudioPanels.kt,
 * ShareStudioUiState.kt, share/cards/ShareCardModels.kt and
 * share/cards/ShareCardScaffold.kt. The enum names, labels and defaults were
 * rewritten for AniSequel's custom offline bitmap renderer; Clear forces the
 * Standard (auto-height, rounded) format as it does in AniSync's studio
 * reducer. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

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

/** Light, dark and pure-black polarities, mirroring AniSync's CardTone. */
internal enum class WrapUpExportTone(
    val label: String,
    val description: String
) {
    DARK(label = "Dark", description = "Coloured dark background with light text."),
    LIGHT(label = "Light", description = "Pastel background with dark text."),
    PURE_BLACK(label = "Pure black", description = "True black background with the template accents.")
}

/**
 * Resolves a template's colours for the chosen tone.
 *
 * Light is derived from the template's own palette rather than a second table of
 * four hand-tuned palettes: the same colour roles are lightened for the page,
 * darkened for readable text and darkened accents, so a template cannot have a
 * light look that forgets one role. Pure black keeps the template's accent and
 * text roles and only flattens the page to black.
 */
internal fun WrapUpExportTemplate.paletteFor(tone: WrapUpExportTone): WrapUpExportPalette = when (tone) {
    WrapUpExportTone.DARK -> palette
    WrapUpExportTone.PURE_BLACK -> palette.copy(
        backgroundTop = Color.Black,
        backgroundBottom = Color.Black,
        surface = Color(0x14FFFFFF),
        track = Color(0x2EFFFFFF)
    )
    WrapUpExportTone.LIGHT -> WrapUpExportPalette(
        backgroundTop = lerp(palette.backgroundBottom, Color.White, 0.88f),
        backgroundBottom = lerp(palette.backgroundTop, Color.White, 0.80f),
        surface = Color(0xCCFFFFFF),
        onSurface = Color(0xFF1D1728),
        muted = lerp(palette.muted, Color(0xFF4B4358), 0.72f),
        accent = lerp(palette.accent, Color.Black, 0.22f),
        accentWarm = lerp(palette.accentWarm, Color.Black, 0.30f),
        accentMint = lerp(palette.accentMint, Color.Black, 0.42f),
        track = Color(0x1F000000)
    )
}

/** Output formats, mirroring AniSync's CardSize list. */
internal enum class WrapUpExportFormat(
    val label: String,
    val description: String,
    val fixedHeight: Int?
) {
    STANDARD(
        label = "Standard",
        description = "Auto height with rounded transparent corners. Best for chats.",
        fixedHeight = null
    ),
    SQUARE(
        label = "Square",
        description = "1:1 post · 1080 × 1080 px",
        fixedHeight = 1080
    ),
    PORTRAIT(
        label = "Portrait",
        description = "4:5 post · 1080 × 1350 px",
        fixedHeight = 1350
    ),
    STORY(
        label = "Story",
        description = "9:16 story · 1080 × 1920 px",
        fixedHeight = 1920
    );

    val width: Int get() = WRAP_UP_SHARE_WIDTH
    val pixelLabel: String
        get() = if (fixedHeight == null) {
            "$width px wide · auto height"
        } else {
            "$width × $fixedHeight px"
        }
    val aspectRatio: Float
        get() = width.toFloat() / (fixedHeight ?: 1560).toFloat()
}

/** Background fill modes, mirroring AniSync's CardBackground list. */
internal enum class WrapUpExportBackground(
    val label: String,
    val description: String
) {
    MOTIF(label = "Motif", description = "Template gradient with its decorative motifs and glows."),
    GRADIENT(label = "Gradient", description = "Accent gradient fading into the card colour."),
    SOLID(label = "Solid", description = "Flat card colour without motifs or a gradient."),
    CLEAR(label = "Clear", description = "Transparent page with rounded corners. Switches to Standard.")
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

internal const val WRAP_UP_CAPTION_LIMIT = 80
internal const val WRAP_UP_DEFAULT_DIM = 0.4f

/**
 * Choices for one export render.
 *
 * Defaults describe the complete 1080 × 1920 Story card, so every existing call
 * site that omits options keeps the original file. The header and footer are
 * always drawn - they identify whose recap this is and where it came from.
 */
internal data class WrapUpExportOptions(
    val template: WrapUpExportTemplate = WrapUpExportTemplate.AURORA,
    val format: WrapUpExportFormat = WrapUpExportFormat.STORY,
    val tone: WrapUpExportTone = WrapUpExportTone.DARK,
    val background: WrapUpExportBackground = WrapUpExportBackground.MOTIF,
    val dim: Float = WRAP_UP_DEFAULT_DIM,
    val caption: String = "",
    val showStats: Boolean = true,
    val showSpotlights: Boolean = true,
    val showTitles: Boolean = true,
    val showBreakdowns: Boolean = true,
    val showHighlights: Boolean = true
) {
    val palette: WrapUpExportPalette get() = template.paletteFor(tone)
    val dimAllowed: Boolean
        get() = background == WrapUpExportBackground.MOTIF ||
            background == WrapUpExportBackground.GRADIENT
    val captionLimit: Int get() = WRAP_UP_CAPTION_LIMIT
}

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

/** Clear only exists with the rounded Standard frame, so selecting it switches format. */
internal fun WrapUpExportOptions.withBackground(
    background: WrapUpExportBackground
): WrapUpExportOptions = copy(
    background = background,
    format = if (background == WrapUpExportBackground.CLEAR) {
        WrapUpExportFormat.STANDARD
    } else {
        format
    }
)

/** Leaving Standard leaves Clear behind instead of silently drawing a Clear card as Solid. */
internal fun WrapUpExportOptions.withFormat(
    format: WrapUpExportFormat
): WrapUpExportOptions = copy(
    format = format,
    background = if (format != WrapUpExportFormat.STANDARD &&
        background == WrapUpExportBackground.CLEAR
    ) {
        WrapUpExportBackground.MOTIF
    } else {
        background
    }
)

internal fun WrapUpExportOptions.withTone(tone: WrapUpExportTone): WrapUpExportOptions =
    copy(tone = tone)

internal fun WrapUpExportOptions.withDim(dim: Float): WrapUpExportOptions =
    copy(dim = dim.coerceIn(0f, 1f))

internal fun WrapUpExportOptions.withCaption(caption: String): WrapUpExportOptions =
    copy(caption = caption.take(WRAP_UP_CAPTION_LIMIT))

/**
 * Survives sheet recreation and rotation without making the options class
 * Parcelable. Stored as strings because a Bundle saver handles a homogeneous
 * list without reflection; an unknown enum name falls back to its default rather
 * than crashing a restored sheet. The first six slots are the original template
 * and section list, so a state saved by an older build still restores.
 */
internal val WrapUpExportOptionsSaver = listSaver<WrapUpExportOptions, String>(
    save = { options ->
        listOf(
            options.template.name,
            options.showStats.toString(),
            options.showSpotlights.toString(),
            options.showTitles.toString(),
            options.showBreakdowns.toString(),
            options.showHighlights.toString(),
            options.format.name,
            options.tone.name,
            options.background.name,
            options.dim.toString(),
            options.caption
        )
    },
    restore = { values ->
        val format = WrapUpExportFormat.entries.firstOrNull {
            it.name == values.getOrNull(6)
        } ?: WrapUpExportFormat.STORY
        val background = WrapUpExportBackground.entries.firstOrNull {
            it.name == values.getOrNull(8)
        } ?: WrapUpExportBackground.MOTIF
        WrapUpExportOptions(
            template = WrapUpExportTemplate.entries.firstOrNull {
                it.name == values.getOrNull(0)
            } ?: WrapUpExportTemplate.AURORA,
            format = format,
            tone = WrapUpExportTone.entries.firstOrNull {
                it.name == values.getOrNull(7)
            } ?: WrapUpExportTone.DARK,
            background = if (background == WrapUpExportBackground.CLEAR &&
                format != WrapUpExportFormat.STANDARD
            ) {
                WrapUpExportBackground.MOTIF
            } else {
                background
            },
            dim = (values.getOrNull(9)?.toFloatOrNull() ?: WRAP_UP_DEFAULT_DIM)
                .coerceIn(0f, 1f),
            caption = values.getOrNull(10).orEmpty().take(WRAP_UP_CAPTION_LIMIT),
            showStats = values.getOrNull(1)?.toBooleanStrictOrNull() ?: true,
            showSpotlights = values.getOrNull(2)?.toBooleanStrictOrNull() ?: true,
            showTitles = values.getOrNull(3)?.toBooleanStrictOrNull() ?: true,
            showBreakdowns = values.getOrNull(4)?.toBooleanStrictOrNull() ?: true,
            showHighlights = values.getOrNull(5)?.toBooleanStrictOrNull() ?: true
        )
    }
)
