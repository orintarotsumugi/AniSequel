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
 * Parses a #RRGGBB or #AARRGGBB override entered in the studio. Returning null
 * for anything else lets the field stay editable while it is half-typed instead
 * of resetting the palette on every keystroke.
 */
internal fun parseWrapUpHexColor(input: String): Color? {
    val raw = input.trim().removePrefix("#")
    if (raw.length != 6 && raw.length != 8) return null
    if (raw.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
    val value = raw.toLongOrNull(16) ?: return null
    val argb = if (raw.length == 6) 0xFF000000L or value else value
    return Color(argb.toInt())
}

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
    ),
    NEON_GRID(
        label = "Neon Grid",
        description = "Synthwave night with a glowing horizon grid and electric cyan.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF080216),
            backgroundBottom = Color(0xFF210B3B),
            surface = Color(0x1FFFFFFF),
            onSurface = Color(0xFFF8F1FF),
            muted = Color(0xFFB9A9D9),
            accent = Color(0xFF00E5FF),
            accentWarm = Color(0xFFFF2E97),
            accentMint = Color(0xFF7CFFCB),
            track = Color(0x2EFFFFFF)
        )
    ),
    GILDED(
        label = "Gilded",
        description = "Ink black and warm gold with art-deco arcs and sunburst light.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF0D0B08),
            backgroundBottom = Color(0xFF2C2112),
            surface = Color(0x1FFFFFFF),
            onSurface = Color(0xFFFFF6E0),
            muted = Color(0xFFD8C49D),
            accent = Color(0xFFD9A441),
            accentWarm = Color(0xFFF7D77A),
            accentMint = Color(0xFFB4E0C5),
            track = Color(0x30FFFFFF)
        )
    ),
    MANGA_INK(
        label = "Manga Ink",
        description = "Black ink and newsprint cream with a vermilion red accent.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF101012),
            backgroundBottom = Color(0xFF242426),
            surface = Color(0x1FFFFFFF),
            onSurface = Color(0xFFF7F2E8),
            muted = Color(0xFFC8C2B6),
            accent = Color(0xFFFF4D3A),
            accentWarm = Color(0xFFF2E7D0),
            accentMint = Color(0xFFFFB199),
            track = Color(0x33FFFFFF)
        )
    ),
    FOREST(
        label = "Forest",
        description = "Deep evergreen night with moss, leaf and lantern-like gold.",
        palette = WrapUpExportPalette(
            backgroundTop = Color(0xFF07130D),
            backgroundBottom = Color(0xFF16301F),
            surface = Color(0x1FFFFFFF),
            onSurface = Color(0xFFF2FBEF),
            muted = Color(0xFFB1CBB4),
            accent = Color(0xFF7BDF9B),
            accentWarm = Color(0xFFE9C46A),
            accentMint = Color(0xFFA8ECDD),
            track = Color(0x2EFFFFFF)
        )
    )
}

/**
 * Accent override applied on top of the template palette. [TEMPLATE] keeps the
 * template's own triad; the other entries swap only the accent roles, so the
 * page gradient and surface treatment still belong to the chosen template.
 */
internal enum class WrapUpExportAccent(
    val label: String,
    val description: String,
    val accent: Color? = null,
    val accentWarm: Color? = null,
    val accentMint: Color? = null
) {
    TEMPLATE(
        label = "Template",
        description = "Use the template's own accent colours."
    ),
    SUNRISE(
        label = "Sunrise",
        description = "Coral, gold and cream accents on any template.",
        accent = Color(0xFFFF7A59),
        accentWarm = Color(0xFFFFC857),
        accentMint = Color(0xFFFFE0A3)
    ),
    OCEAN(
        label = "Ocean",
        description = "Cyan, sea-glass and foam accents over any background.",
        accent = Color(0xFF39B5FF),
        accentWarm = Color(0xFF80E8D0),
        accentMint = Color(0xFFA9E8FF)
    ),
    MONO(
        label = "Mono",
        description = "Quiet ivory and graphite accents for a clean editorial look.",
        accent = Color(0xFFF2EFE8),
        accentWarm = Color(0xFFC8C2B8),
        accentMint = Color(0xFFDED8CE)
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
internal fun WrapUpExportTemplate.paletteFor(
    tone: WrapUpExportTone,
    accent: WrapUpExportAccent = WrapUpExportAccent.TEMPLATE
): WrapUpExportPalette {
    val base = when (tone) {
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
    if (accent == WrapUpExportAccent.TEMPLATE) return base
    val light = tone == WrapUpExportTone.LIGHT
    fun themed(color: Color, darken: Float): Color =
        if (light) lerp(color, Color.Black, darken) else color
    return base.copy(
        accent = themed(accent.accent ?: base.accent, 0.22f),
        accentWarm = themed(accent.accentWarm ?: base.accentWarm, 0.30f),
        accentMint = themed(accent.accentMint ?: base.accentMint, 0.42f)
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

/**
 * Physical output scale. The renderer lays every section out in its original
 * 1080-unit space and scales the canvas once, so 4K keeps the same composition
 * and typography proportions instead of needing a second layout table. Preview
 * stays at Full HD to keep repeated drafts cheap; Save and Share use the selected
 * resolution.
 */
internal enum class WrapUpExportResolution(
    val label: String,
    val description: String,
    val scale: Float
) {
    FULL_HD(
        label = "1080p",
        description = "Full HD · fast export and smallest file.",
        scale = 1f
    ),
    UHD_4K(
        label = "4K",
        description = "Ultra HD at 2× pixel density · sharper text and art.",
        scale = 2f
    );

    fun pixelWidth(logicalWidth: Int): Int = (logicalWidth * scale).toInt()
    fun pixelHeight(logicalHeight: Int): Int = (logicalHeight * scale).toInt()
    fun pixelLabel(format: WrapUpExportFormat): String {
        val width = pixelWidth(format.width)
        val fixed = format.fixedHeight?.let(::pixelHeight)
        return if (fixed == null) {
            "$width px wide · auto height"
        } else {
            "$width × $fixed px"
        }
    }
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
    RHYTHM(label = "Activity rhythm", testKey = "rhythm"),
    TITLES(label = "Top titles", testKey = "titles"),
    TOP_RATED(label = "Top rated", testKey = "top_rated"),
    COVERS(label = "Featured covers", testKey = "covers"),
    STUDIOS(label = "Studios & tags", testKey = "studios"),
    BREAKDOWNS(label = "Breakdowns", testKey = "breakdowns"),
    HIGHLIGHTS(label = "Highlights", testKey = "highlights")
}

internal const val WRAP_UP_CAPTION_LIMIT = 80
internal const val WRAP_UP_DEFAULT_DIM = 0.4f
internal const val WRAP_UP_CUSTOM_COLOR_LIMIT = 9

/** The initial content order; Highlights stays in the meta block below the caption. */
internal val DEFAULT_WRAP_UP_SECTION_ORDER = listOf(
    WrapUpExportSection.STATS,
    WrapUpExportSection.SPOTLIGHTS,
    WrapUpExportSection.COVERS,
    WrapUpExportSection.RHYTHM,
    WrapUpExportSection.TITLES,
    WrapUpExportSection.TOP_RATED,
    WrapUpExportSection.STUDIOS,
    WrapUpExportSection.BREAKDOWNS
)

internal val WrapUpExportSection.isMovable: Boolean
    get() = this != WrapUpExportSection.HIGHLIGHTS

/**
 * Choices for one export render.
 *
 * Defaults describe the complete 1080 × 1920 Story card, so every existing call
 * site that omits options keeps the original file. The header and footer still
 * show by default - they identify whose recap this is and where it came from -
 * and can be hidden alongside the hero total from the studio.
 */
internal data class WrapUpExportOptions(
    val template: WrapUpExportTemplate = WrapUpExportTemplate.AURORA,
    val format: WrapUpExportFormat = WrapUpExportFormat.STORY,
    val resolution: WrapUpExportResolution = WrapUpExportResolution.FULL_HD,
    val tone: WrapUpExportTone = WrapUpExportTone.DARK,
    val accent: WrapUpExportAccent = WrapUpExportAccent.TEMPLATE,
    val background: WrapUpExportBackground = WrapUpExportBackground.MOTIF,
    val dim: Float = WRAP_UP_DEFAULT_DIM,
    val caption: String = "",
    val showStats: Boolean = true,
    val showSpotlights: Boolean = true,
    val showCovers: Boolean = true,
    val showRhythm: Boolean = true,
    val showTitles: Boolean = true,
    val showTopRated: Boolean = true,
    val showStudios: Boolean = true,
    val showBreakdowns: Boolean = true,
    val showHighlights: Boolean = true,
    val showHeader: Boolean = true,
    val showHero: Boolean = true,
    val showFooter: Boolean = true,
    val customBackground: String = "",
    val customAccent: String = "",
    val customText: String = "",
    val sectionOrder: List<WrapUpExportSection> = DEFAULT_WRAP_UP_SECTION_ORDER,
    val showTitleCovers: Boolean = true,
    val showTopRatedCovers: Boolean = true
) {
    val palette: WrapUpExportPalette
        get() {
            val base = template.paletteFor(tone, accent)
            val customBg = parseWrapUpHexColor(customBackground)
            val customAcc = parseWrapUpHexColor(customAccent)
            val customInk = parseWrapUpHexColor(customText)
            if (customBg == null && customAcc == null && customInk == null) return base
            return base.copy(
                backgroundTop = customBg ?: base.backgroundTop,
                backgroundBottom = customBg ?: base.backgroundBottom,
                accent = customAcc ?: base.accent,
                onSurface = customInk ?: base.onSurface
            )
        }
    /** The saved order plus any newer movable section, without duplicates. */
    val orderedSections: List<WrapUpExportSection>
        get() {
            val movable = WrapUpExportSection.entries.filter { it.isMovable }
            val ordered = sectionOrder.filter { it.isMovable }.distinct()
            return ordered + movable.filterNot { it in ordered }
        }
    val dimAllowed: Boolean
        get() = background == WrapUpExportBackground.MOTIF ||
            background == WrapUpExportBackground.GRADIENT
    val captionLimit: Int get() = WRAP_UP_CAPTION_LIMIT
    val outputPixelLabel: String
        get() = resolution.pixelLabel(format)
}

internal fun WrapUpExportOptions.isSectionEnabled(section: WrapUpExportSection): Boolean = when (section) {
    WrapUpExportSection.STATS -> showStats
    WrapUpExportSection.SPOTLIGHTS -> showSpotlights
    WrapUpExportSection.RHYTHM -> showRhythm
    WrapUpExportSection.TITLES -> showTitles
    WrapUpExportSection.TOP_RATED -> showTopRated
    WrapUpExportSection.COVERS -> showCovers
    WrapUpExportSection.STUDIOS -> showStudios
    WrapUpExportSection.BREAKDOWNS -> showBreakdowns
    WrapUpExportSection.HIGHLIGHTS -> showHighlights
}

internal fun WrapUpExportOptions.withSection(
    section: WrapUpExportSection,
    enabled: Boolean
): WrapUpExportOptions = when (section) {
    WrapUpExportSection.STATS -> copy(showStats = enabled)
    WrapUpExportSection.SPOTLIGHTS -> copy(showSpotlights = enabled)
    WrapUpExportSection.COVERS -> copy(showCovers = enabled)
    WrapUpExportSection.RHYTHM -> copy(showRhythm = enabled)
    WrapUpExportSection.TITLES -> copy(showTitles = enabled)
    WrapUpExportSection.TOP_RATED -> copy(showTopRated = enabled)
    WrapUpExportSection.STUDIOS -> copy(showStudios = enabled)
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

internal fun WrapUpExportOptions.withResolution(
    resolution: WrapUpExportResolution
): WrapUpExportOptions = copy(resolution = resolution)

internal fun WrapUpExportOptions.withTitleCovers(show: Boolean): WrapUpExportOptions =
    copy(showTitleCovers = show)

internal fun WrapUpExportOptions.withTopRatedCovers(show: Boolean): WrapUpExportOptions =
    copy(showTopRatedCovers = show)

internal fun WrapUpExportOptions.withAccent(accent: WrapUpExportAccent): WrapUpExportOptions =
    copy(accent = accent)

internal fun WrapUpExportOptions.withDim(dim: Float): WrapUpExportOptions =
    copy(dim = dim.coerceIn(0f, 1f))

internal fun WrapUpExportOptions.withCaption(caption: String): WrapUpExportOptions =
    copy(caption = caption.take(WRAP_UP_CAPTION_LIMIT))

internal fun WrapUpExportOptions.withHero(show: Boolean): WrapUpExportOptions =
    copy(showHero = show)

internal fun WrapUpExportOptions.withHeader(show: Boolean): WrapUpExportOptions =
    copy(showHeader = show)

internal fun WrapUpExportOptions.withFooter(show: Boolean): WrapUpExportOptions =
    copy(showFooter = show)

internal fun WrapUpExportOptions.withCustomBackground(hex: String): WrapUpExportOptions =
    copy(customBackground = hex.take(WRAP_UP_CUSTOM_COLOR_LIMIT))

internal fun WrapUpExportOptions.withCustomAccent(hex: String): WrapUpExportOptions =
    copy(customAccent = hex.take(WRAP_UP_CUSTOM_COLOR_LIMIT))

internal fun WrapUpExportOptions.withCustomText(hex: String): WrapUpExportOptions =
    copy(customText = hex.take(WRAP_UP_CUSTOM_COLOR_LIMIT))

/** Moves [section] one slot earlier or later in the saved content order. */
internal fun WrapUpExportOptions.moveSection(
    section: WrapUpExportSection,
    delta: Int
): WrapUpExportOptions {
    if (!section.isMovable || delta == 0) return this
    val order = orderedSections.toMutableList()
    val from = order.indexOf(section)
    if (from < 0) return this
    val to = (from + delta).coerceIn(0, order.lastIndex)
    if (to == from) return this
    order.removeAt(from)
    order.add(to, section)
    return copy(sectionOrder = order)
}

/**
 * Survives sheet recreation and rotation without making the options class
 * Parcelable. Stored as strings because a Bundle saver handles a homogeneous
 * list without reflection; an unknown enum name falls back to its default rather
 * than crashing a restored sheet. The first six slots are the original template
 * and section list; slots 6-15 are the studio fields and the three optional
 * sections, and the 3.7.1 accent, visibility, custom colour and section-order
 * values are appended at the end. Resolution and the two independent row-cover
 * toggles append after slot 22, so every older state still restores.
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
            options.caption,
            options.accent.name,
            options.showRhythm.toString(),
            options.showTopRated.toString(),
            options.showStudios.toString(),
            options.showCovers.toString(),
            options.showHeader.toString(),
            options.showHero.toString(),
            options.showFooter.toString(),
            options.customBackground,
            options.customAccent,
            options.customText,
            options.orderedSections.joinToString(",") { it.name },
            options.resolution.name,
            options.showTitleCovers.toString(),
            options.showTopRatedCovers.toString()
        )
    },
    restore = { values ->
        val format = WrapUpExportFormat.entries.firstOrNull {
            it.name == values.getOrNull(6)
        } ?: WrapUpExportFormat.STORY
        val background = WrapUpExportBackground.entries.firstOrNull {
            it.name == values.getOrNull(8)
        } ?: WrapUpExportBackground.MOTIF
        val restoredOrder = values.getOrNull(22)
            ?.split(',')
            ?.mapNotNull { name ->
                WrapUpExportSection.entries.firstOrNull { it.name == name && it.isMovable }
            }
            .orEmpty()
        WrapUpExportOptions(
            template = WrapUpExportTemplate.entries.firstOrNull {
                it.name == values.getOrNull(0)
            } ?: WrapUpExportTemplate.AURORA,
            format = format,
            tone = WrapUpExportTone.entries.firstOrNull {
                it.name == values.getOrNull(7)
            } ?: WrapUpExportTone.DARK,
            resolution = WrapUpExportResolution.entries.firstOrNull {
                it.name == values.getOrNull(23)
            } ?: WrapUpExportResolution.FULL_HD,
            accent = WrapUpExportAccent.entries.firstOrNull {
                it.name == values.getOrNull(11)
            } ?: WrapUpExportAccent.TEMPLATE,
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
            showRhythm = values.getOrNull(12)?.toBooleanStrictOrNull() ?: true,
            showTitles = values.getOrNull(3)?.toBooleanStrictOrNull() ?: true,
            showTopRated = values.getOrNull(13)?.toBooleanStrictOrNull() ?: true,
            showStudios = values.getOrNull(14)?.toBooleanStrictOrNull() ?: true,
            showCovers = values.getOrNull(15)?.toBooleanStrictOrNull() ?: true,
            showHeader = values.getOrNull(16)?.toBooleanStrictOrNull() ?: true,
            showHero = values.getOrNull(17)?.toBooleanStrictOrNull() ?: true,
            showFooter = values.getOrNull(18)?.toBooleanStrictOrNull() ?: true,
            customBackground = values.getOrNull(19).orEmpty()
                .take(WRAP_UP_CUSTOM_COLOR_LIMIT),
            customAccent = values.getOrNull(20).orEmpty()
                .take(WRAP_UP_CUSTOM_COLOR_LIMIT),
            customText = values.getOrNull(21).orEmpty()
                .take(WRAP_UP_CUSTOM_COLOR_LIMIT),
            showBreakdowns = values.getOrNull(4)?.toBooleanStrictOrNull() ?: true,
            showHighlights = values.getOrNull(5)?.toBooleanStrictOrNull() ?: true,
            sectionOrder = if (restoredOrder.isEmpty()) {
                DEFAULT_WRAP_UP_SECTION_ORDER
            } else {
                restoredOrder
            },
            showTitleCovers = values.getOrNull(24)?.toBooleanStrictOrNull() ?: true,
            showTopRatedCovers = values.getOrNull(25)?.toBooleanStrictOrNull() ?: true
        )
    }
)
