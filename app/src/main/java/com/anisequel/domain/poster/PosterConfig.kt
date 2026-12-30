package com.anisequel.domain.poster

import kotlin.math.sqrt

/**
 * The built-in looks. Each one changes the poster's type and composition, not only
 * its colours.
 *
 * ## Why there are six and what they are for
 *
 * The first four were four variations on "warm paper with dark ink", and a reader
 * picking between them was really picking a colour. They are now spread across the
 * jobs a poster actually does: a print piece on cream paper ([MINIMAL]), a film
 * one-sheet over key art ([CINEMATIC]), a loud feed post ([COLORFUL]), a magazine
 * spread ([MAGAZINE]), a small screen at night ([NOIR]) and a fanzine cover printed
 * in two inks ([ZINE]).
 *
 * [NOIR] and [ZINE] are the two the set was missing, and they are missing for a
 * reason rather than an oversight: every early theme was light-paper, and the one
 * dark theme leaned on the artwork being there. Noir is dark *without* a picture,
 * and Zine is what a poster looks like when it is allowed to be printed in two
 * flat inks with no gradients at all.
 */
enum class PosterTheme(val label: String, val blurb: String) {
    MINIMAL(
        label = "Minimal",
        // "A single hairline rule" was the schematic, not the poster: the frame
        // draws one above the type and one below it, whatever the layout.
        blurb = "Warm paper, quiet serif type and a pair of hairline rules."
    ),
    CINEMATIC(
        label = "Cinematic",
        // The headline is the theme's ink, not its accent - "a title in gold"
        // described a poster this theme has never drawn, and the gold is only
        // the default accent frame on a title with no cover colour.
        blurb = "Near-black paper, letterbox bars and a hairline accent frame."
    ),
    COLORFUL(
        label = "Colorful",
        blurb = "Saturated blocks, chunky type and poster-bright accents."
    ),
    MAGAZINE(
        label = "Magazine",
        blurb = "Newsstand paper, a red masthead rule and hard keylines."
    ),
    NOIR(
        label = "Noir",
        blurb = "Ink-black, one hot accent and a poster that stands without its picture."
    ),
    ZINE(
        label = "Zine",
        blurb = "Two flat inks, hard edges and a folded photocopy feel."
    )
}

/** How the same elements are arranged. */
enum class PosterLayout(val label: String, val blurb: String) {
    STACK(
        label = "Stack",
        blurb = "Art above, story below. The classic poster."
    ),
    SPLIT(
        label = "Split",
        blurb = "A full-height cover beside a quiet column of information."
    ),
    SPOTLIGHT(
        label = "Spotlight",
        blurb = "Key art fills the frame, with the title settling over it."
    ),
    EDITORIAL(
        label = "Editorial",
        blurb = "A masthead, a display title and a two-column feature."
    ),
    BANNER(
        label = "Banner",
        blurb = "A wide key-art header with the facts set as a rail beneath it."
    )
}

enum class PosterAlignment(val label: String) {
    START("Start"),
    CENTER("Center"),
    END("End")
}

/**
 * The physical size the file is drawn at, from the phone in a hand to a desk.
 *
 * Two dials, not one: [preset] is the shape of the page and [export] is how many
 * pixels it is drawn with, so the same square poster can leave as 1080px or as
 * 4K. They used to be one list, which meant "Square 1080" and "Square 4K" could
 * not both exist, and Landscape - the one shape whose width is not 1080 - could
 * not be exported at 1080 at all: it asked for a 1920-wide file and got one, and
 * there was no way to scale it down for a chat app.
 *
 * The widths are the tier list exporter's, so the two exports in the app name a
 * resolution the same way and 2K means 2560 rather than 2160. The number is the
 * *longer* side, whichever way the poster stands: a 4K landscape is 3840 x 2161
 * and a 4K story poster is 2160 x 3840. Keyed on width, that story poster was 4K
 * wide and 6827 tall - a file no screen has a name for.
 */
enum class PosterExportResolution(
    val label: String,
    val detail: String,
    val longSide: Int
) {
    STANDARD("1080p", "Phone screens and chat apps", 1080),
    // Not "Retina": this is an Android app, and the word names another
    // manufacturer's display rather than the pixel density it means here.
    HIGH("2K", "High-density phones and tablets", 2560),
    ULTRA("4K", "Monitors, TV walls and printing", 3840);
}

enum class PosterDensity(val label: String) {
    COMPACT("Compact"),
    BALANCED("Balanced"),
    ROOMY("Roomy")
}

/**
 * Every piece of metadata that can be switched on its own.
 *
 * The order is the order the Content tab offers them in: identity, image, prose,
 * facts, credits. A title that does not carry a value never offers its chip, so
 * this list is a menu rather than a promise that every poster can show all of it.
 */
enum class PosterElement(val label: String, val group: PosterElementGroup) {
    TITLE("Title", PosterElementGroup.IDENTITY),
    /**
     * The line set directly under the title: the reader's tagline, else the other
     * spelling AniList has for this title, else the native name.
     *
     * Its own switch because it was not one before: it rode on [TITLE], so a poster
     * printed the title twice in two languages with no way to turn the second one
     * off short of hiding the title itself. It is deliberately absent from
     * [DEFAULT_POSTER_ELEMENTS] - a saved design written before this element existed
     * has no `SUBTITLE` in its stored list either, so existing posters stop
     * repeating themselves on the next load and the reader opts back in from
     * Content when they actually want the second line.
     */
    SUBTITLE("Other title", PosterElementGroup.IDENTITY),
    COVER("Cover art", PosterElementGroup.IDENTITY),
    SYNOPSIS("Synopsis", PosterElementGroup.STORY),
    GENRES("Genres", PosterElementGroup.STORY),
    STUDIO("Studio", PosterElementGroup.CREDITS),
    AUTHOR("Author", PosterElementGroup.CREDITS),
    ARTIST("Artist", PosterElementGroup.CREDITS),
    SCORE("Score", PosterElementGroup.FACTS),
    RANK("Ranking", PosterElementGroup.FACTS),
    EPISODES("Episodes", PosterElementGroup.FACTS),
    CHAPTERS("Chapters", PosterElementGroup.FACTS),
    VOLUMES("Volumes", PosterElementGroup.FACTS),
    SEASON("Season", PosterElementGroup.FACTS),
    RELEASE("Release", PosterElementGroup.FACTS),
    STATUS("Status", PosterElementGroup.FACTS),
    FORMAT("Format", PosterElementGroup.FACTS),
    DURATION("Episode length", PosterElementGroup.FACTS),
    COUNTRY("Country", PosterElementGroup.FACTS)
}

enum class PosterElementGroup(val label: String) {
    IDENTITY("Identity"),
    STORY("Story"),
    FACTS("Facts"),
    CREDITS("Credits")
}

/**
 * The elements a new poster starts with. Deliberately not "everything available".
 *
 * [PosterElement.SUBTITLE] is the deliberate omission: the line under the title is
 * a second spelling of the same name, and printing it by default is what made
 * every poster read its title twice. It is offered in Content wherever this title
 * has a different spelling to offer, and stays off until the reader asks for it.
 */
val DEFAULT_POSTER_ELEMENTS: Set<PosterElement> = setOf(
    PosterElement.TITLE,
    PosterElement.COVER,
    PosterElement.SYNOPSIS,
    PosterElement.GENRES,
    PosterElement.SCORE,
    PosterElement.STUDIO,
    PosterElement.EPISODES,
    PosterElement.CHAPTERS,
    PosterElement.VOLUMES,
    PosterElement.RELEASE,
    PosterElement.FORMAT
)

enum class PosterDimensionPreset(
    val label: String,
    val ratioLabel: String,
    val width: Int,
    val height: Int
) {
    SQUARE("Square", "1:1", 1080, 1080),
    PORTRAIT("Portrait", "4:5", 1080, 1350),
    STORY("Story", "9:16", 1080, 1920),
    // 1080 tall rather than 1920 wide: the width is the export resolution's job,
    // and a shape that only existed at one size could not be exported small.
    LANDSCAPE("Landscape", "16:9", 1080, 608),
    CUSTOM("Custom", "Your size", 1080, 1350)
}

/** The user's stored design. Text that belongs to one title is not in here. */
/**
 * Where the episode headline takes its colour from.
 *
 * The episode count is the one fact people actually put a poster up for - it is the
 * first thing a reader scanning a show wants - and it was set in the same muted
 * grey as the country. Giving it the score's accent was the obvious fix and the
 * wrong one: the score is already the poster's one accent number, and two of them
 * in one row read as a tie.
 */
enum class PosterEpisodeAccent(val label: String) {
    INK("Poster ink"),
    ACCENT("Cover accent"),
    PAPER("Paper"),
    SECOND_INK("Second ink")
}

/**
 * An optional flourish behind the episode headline.
 *
 * Off by default and drawn *behind* the type, never instead of it: a poster is
 * printed on whatever the reader shares it to, and a number that is only legible
 * because of an effect would be a number that is not legible. Every effect is a
 * drawing, not a new font, so it costs the layout no extra height - the reason a
 * "make it bigger" preset was rejected: it would have re-flowed the row and pushed
 * the synopsis down on every poster that did not ask for it.
 */
enum class PosterEpisodeEffect(val label: String) {
    NONE("None"),
    SWATCH("Accent swatch"),
    OUTLINE("Outlined"),
    GLOW("Glow")
}

/** How far the paper is pushed toward light, dark or true black. */
enum class PosterTone(val label: String, val blurb: String) {
    ORIGINAL(
        label = "Theme",
        blurb = "Keep the theme's own paper and ink polarity."
    ),
    LIGHT(
        label = "Light",
        blurb = "Lift the paper toward cream with dark ink."
    ),
    DARK(
        label = "Dark",
        blurb = "Deepen the paper toward charcoal with light ink."
    ),
    PURE_BLACK(
        label = "Pure black",
        blurb = "Flatten the paper to true black with light ink."
    )
}

/** Which fill sits behind the poster's text, artwork and rules. */
enum class PosterBackgroundMode(val label: String, val blurb: String) {
    SOLID(
        label = "Solid",
        blurb = "One flat paper colour, matching the original poster."
    ),
    GRADIENT(
        label = "Gradient",
        blurb = "A soft top-to-bottom wash from paper into ink."
    ),
    VIGNETTE(
        label = "Vignette",
        blurb = "Paper with an edge glow that deepens toward the corners."
    )
}

/** How strongly [PosterBackgroundMode] tints the paper. */
const val DEFAULT_POSTER_BACKGROUND_STRENGTH: Float = 0.55f

/**
 * Paper colours the studio offers, shared by every design.
 *
 * Kept as opaque ARGB longs so the stored document, the Design tab swatches and
 * the renderer all compare the same value; the renderer then derives ink from
 * the chosen paper instead of trusting a fixed theme ink on it.
 */
val PosterBackgroundSwatches: List<Long> = listOf(
    0xFF14110F,
    0xFF08090B,
    0xFFFFFFFF,
    0xFFF5ECDF,
    0xFF091026,
    0xFF04232E,
    0xFF2B110D,
    0xFFF1ECFF,
    0xFF071B22,
    0xFF1B0F0A,
    0xFFF0F4E7,
    0xFF10271B,
    0xFF251431,
    0xFFE8DBC5,
    0xFFFFEEF4,
    0xFF1E2A45,
    0xFF3A1E19,
    0xFFE7F3F0
)

/** Blends two opaque ARGB colours channel by channel. */
fun posterMixArgb(base: Long, overlay: Long, fraction: Float): Long {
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

data class PosterDesign(
    val theme: PosterTheme = PosterTheme.MINIMAL,
    val layout: PosterLayout = PosterLayout.STACK,
    val alignment: PosterAlignment = PosterAlignment.START,
    val density: PosterDensity = PosterDensity.BALANCED,
    val textScale: Float = 1f,
    /**
     * How the *headline* is set against everything else, as a multiplier on
     * [textScale].
     *
     * One slider moved every line together, which is right for breathing room and
     * wrong for the thing a reader actually wants to change. A poster whose title is
     * three lines long needs a smaller title and the same synopsis; the same poster
     * on a quote card wants the opposite. Flexing the whole page to fix the title
     * was the only move available, and it made the body text follow.
     */
    val displayScale: Float = 1f,
    /**
     * The episode headline, beside the score.
     *
     * Every layout now draws the count in a row with the score rather than leaving
     * it in the metadata run, where "12 eps" sat between a release date and a
     * country in one grey line and the number a reader came for was the hardest
     * thing on the poster to find.
     */
    val episodeAccent: PosterEpisodeAccent = PosterEpisodeAccent.ACCENT,
    val episodeEffect: PosterEpisodeEffect = PosterEpisodeEffect.NONE,
    /**
     * A multiplier on every vertical gap the layouts are made of.
     *
     * Separate from [textScale] for the same reason [displayScale] is: the gaps
     * between blocks and the size of the type inside them are two decisions, and
     * one slider for both meant a poster could not breathe without its words
     * growing.
     */
    val spacing: Float = 1f,
    val preset: PosterDimensionPreset = PosterDimensionPreset.PORTRAIT,
    val export: PosterExportResolution = PosterExportResolution.STANDARD,
    val width: Int = PosterDimensionPreset.PORTRAIT.width,
    val height: Int = PosterDimensionPreset.PORTRAIT.height,
    val visibleElements: Set<PosterElement> = DEFAULT_POSTER_ELEMENTS,
    val tone: PosterTone = PosterTone.ORIGINAL,
    val backgroundMode: PosterBackgroundMode = PosterBackgroundMode.SOLID,
    val backgroundStrength: Float = DEFAULT_POSTER_BACKGROUND_STRENGTH,
    /** A chosen paper colour, or null for the theme's own paper. */
    val backgroundArgb: Long? = null
) {
    /**
     * The size the preview and the renderer actually use.
     *
     * A preset owns the shape, so a design cannot keep "Story" in its label while
     * drawing a square because an old build wrote a different pair. Custom is the
     * one preset that reads the stored width and height. The export resolution is
     * then applied to that shape's longer side, and the other side truncated.
     */
    private val custom: Boolean get() = preset == PosterDimensionPreset.CUSTOM
    private val shapeWidth: Int get() = if (custom) width else preset.width
    private val shapeHeight: Int get() = if (custom) height else preset.height

    /**
     * The shape in words, for a row that has no room to draw it.
     *
     * "Portrait" alone said nothing about the ratio, and every Custom template
     * read just "Custom" - the name of the box the reader typed into, not the
     * proportion that template gives the poster when it is applied. A template
     * is applied shape and all, so its row names the shape it brings.
     */
    val shapeLabel: String
        get() = if (custom) {
            "Custom $width × $height"
        } else {
            "${preset.label} ${preset.ratioLabel}"
        }

    // The stored pair, not `resolvedWidth`: for Custom those fields *are* the
    // shape, so asking the resolved getters here read one number twice and laid
    // every wide custom poster out as a portrait.
    private val wide: Boolean get() = shapeWidth > shapeHeight

    val resolvedWidth: Int
        get() = if (wide) export.longSide else scaledSide(shapeWidth)
    val resolvedHeight: Int
        get() = if (wide) scaledSide(shapeHeight) else export.longSide

    /**
     * One side, in the shape's own proportions.
     *
     * Truncation, and `coerceAtLeast(1)` so a very wide strip cannot become a
     * zero-high file: `3840 * 608 / 1080` is 2161.7, and rounding it produced a
     * 3840 x 2162 landscape - a shape off by two pixels, from a preset whose ratio
     * is exact.
     */
    private fun scaledSide(side: Int): Int {
        val base = maxOf(shapeWidth, shapeHeight, 1)
        return (side.toLong() * export.longSide / base).toInt().coerceAtLeast(1)
    }

    /**
     * The shape alone, as a pair a Custom field can hold.
     *
     * A preset's stored sides are not a ratio this can round-trip: 9:16 is 607.5 at
     * a 1080 long side, so the 607 x 1080 that [scaledSide] derives reads back as
     * 607 / 1080 and every later size is a pixel narrower than the poster on
     * screen. Handing back the resolved pair keeps both sides exact, because the
     * resolution is still there to derive them from next time. Every pair fits the
     * field: the widest short side a preset has is a 4K landscape's 2161.
     *
     * Custom is its own shape already and comes back untouched.
     */
    fun shapePair(): Pair<Int, Int> =
        if (custom) width to height else resolvedWidth to resolvedHeight

    val aspectRatio: Float
        get() = resolvedWidth.toFloat() / resolvedHeight.toFloat()

    /**
     * Pixel dimensions after the memory guard.
     *
     * The guard reduces both sides proportionally so the poster keeps the shape the
     * reader chose, and [limited] lets a caller say so instead of silently
     * exporting a different file.
     *
     * Since the long side is capped at [PosterExportResolution.longSide]'s largest
     * value, the biggest reachable file is 3840 x 3840 - 14.7 MP against a 32 MP
     * budget - so no choice in the studio reaches this. It is kept as the backstop
     * for a stored document this build did not write.
     */
    fun outputSize(): PosterOutputSize {
        // Against the resolution's own ceiling, not the custom text field's: a
        // 3840-wide side is the point of the 4K choice.
        val ceiling = maxOf(MAX_POSTER_DIMENSION, export.longSide)
        val width = resolvedWidth.coerceIn(MIN_POSTER_DIMENSION, ceiling)
        val height = resolvedHeight.coerceIn(MIN_POSTER_DIMENSION, ceiling)
        val pixels = width.toLong() * height.toLong()
        if (pixels <= MAX_POSTER_PIXELS) {
            return PosterOutputSize(width, height, limited = false)
        }
        val scale = sqrt(MAX_POSTER_PIXELS.toDouble() / pixels.toDouble()).toFloat()
        val safeWidth = (width * scale).toInt().coerceAtLeast(MIN_POSTER_DIMENSION)
        val safeHeight = (height * scale).toInt().coerceAtLeast(MIN_POSTER_DIMENSION)
        return PosterOutputSize(safeWidth, safeHeight, limited = true)
    }

    fun normalized(): PosterDesign = copy(
        textScale = textScale.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE),
        displayScale = displayScale.coerceIn(MIN_DISPLAY_SCALE, MAX_DISPLAY_SCALE),
        spacing = spacing.coerceIn(MIN_SPACING, MAX_SPACING),
        // This is the custom text field's ceiling, not the file's: the export
        // resolution decides the size, so a stored pair beyond it is a shape to
        // keep, not a size to correct.
        width = width.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION),
        height = height.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION),
        visibleElements = visibleElements.filterTo(LinkedHashSet()) { element ->
            element in PosterElement.entries
        },
        backgroundStrength = backgroundStrength
            .takeIf { it.isFinite() }
            ?.coerceIn(0f, 1f)
            ?: DEFAULT_POSTER_BACKGROUND_STRENGTH,
        // The swatches are opaque, and a stored translucent paper would let the
        // app surface show through a file that claims to be printed on paper.
        backgroundArgb = backgroundArgb?.let { (it and 0xFFFFFFL) or 0xFF000000L }
    )
}

data class PosterOutputSize(
    val width: Int,
    val height: Int,
    val limited: Boolean
)

/** Text edits, hidden genres and extra text that belong to *this* title. */
data class PosterMediaEdits(
    val titleOverride: String? = null,
    /**
     * The line under the title: a poster's own tagline.
     *
     * The poster already has a subtitle slot, but it is filled from AniList's
     * romaji or English spelling - a second *name*, not a line of copy. A reader
     * writing "the one everyone cried about" had nowhere to put it except the extra
     * text at the foot, which every layout sets small. This is the one field a
     * poster needs that the metadata cannot supply.
     *
     * `null` means "use the spelling AniList has"; an empty string means the reader
     * cleared it and wants the slot to stay empty.
     */
    val taglineOverride: String? = null,
    val synopsisOverride: String? = null,
    /**
     * How much of the story the poster shows.
     *
     * The synopsis is the one block a reader routinely wants more of than a poster
     * has room for, and the only way to get it was to crop the image by hand.
     */
    val synopsisLength: PosterSynopsisLength = PosterSynopsisLength.CLIPPED,
    /**
     * The notes the recogniser lifted off the front of the story.
     *
     * `null` means "not asked yet", which is not the same as "asked and wants them":
     * a reader who has never touched the control should see whatever the current
     * recogniser finds, and that answer changes as the recogniser learns. An empty
     * set is a decision that survives.
     */
    val hiddenSignals: Set<PosterSynopsisSignal>? = null,
    val hiddenGenres: Set<String> = emptySet(),
    val customTexts: List<PosterCustomText> = emptyList()
) {
    fun normalized(): PosterMediaEdits = copy(
        // A blank title is a real choice: the reader cleared the line. It stays
        // blank on the poster, and the reset control puts the stored title back;
        // dropping it here would make a cleared line pop back to the metadata.
        //
        // Only a title is taken literally. A synopsis is a paragraph, and
        // `setSynopsisOverride` stores the field on every keystroke, so trimming
        // it stored a *half-typed* "My revi" while a blank one - the reader
        // having cleared the paragraph - was dropped and the AniList blurb
        // redrawn. Both are kept exactly as typed.
        titleOverride = titleOverride?.trim()?.take(MAX_TITLE_OVERRIDE_LENGTH),
        // Trimmed, unlike the synopsis: a tagline is one line, and a trailing
        // newline from a paste would silently become a second blank line.
        taglineOverride = taglineOverride?.trim()
            ?.replace(Regex("""\s*\n\s*"""), " ")
            ?.take(MAX_TAGLINE_OVERRIDE_LENGTH),
        synopsisOverride = synopsisOverride?.take(MAX_SYNOPSIS_OVERRIDE_LENGTH),
        hiddenSignals = hiddenSignals,
        hiddenGenres = hiddenGenres.mapTo(LinkedHashSet()) { it.trim() }
            .filterTo(LinkedHashSet()) { it.isNotBlank() },
        // Capped here as well as in the controls: the stored document can outlive
        // the build that wrote it, and a poster cannot hold six lines of its own
        // plus however many a hand-edited file was given.
        customTexts = customTexts.take(MAX_CUSTOM_TEXT_ENTRIES).map { it.normalized() }
    )
}

/**
 * This title's edits with [template] laid over them.
 *
 * A template is a design, and everything the reader wrote about *this* title is
 * theirs: the rewritten title, the rewritten synopsis, the genres they hid. The
 * template's own lines fill in only where this title has none, so nothing the
 * reader typed is ever deleted by picking a different look.
 *
 * It did the opposite first. Applying a template nulled the title and synopsis
 * overrides and cleared the hidden genres, which reads as safe - those fields are
 * not in the template either - but the effect was that choosing a look silently
 * restored the AniList title over a rewritten one, on the same title as well as
 * across titles, with no undo and no visible sign beyond the text changing.
 */
fun PosterMediaEdits.withTemplate(template: PosterTemplate): PosterMediaEdits = copy(
    customTexts = if (customTexts.isEmpty()) template.customTexts else customTexts
).normalized()

data class PosterCustomText(
    val id: String,
    val text: String,
    val visible: Boolean = true
) {
    fun normalized(): PosterCustomText = copy(text = text.take(MAX_CUSTOM_TEXT_LENGTH))
}

/**
 * A saved, title-independent design.
 *
 * The title and synopsis overrides are deliberately absent: those are about one
 * media item. Custom text is included because it is design content the reader
 * wrote for a template ("Now watching", "Screened at...") rather than metadata
 * copied from the last poster. What applying one does to the current title's own
 * edits is [withTemplate].
 */
data class PosterTemplate(
    val id: String,
    val name: String,
    val design: PosterDesign,
    val customTexts: List<PosterCustomText> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    fun normalized(): PosterTemplate = copy(
        name = name.trim().take(MAX_TEMPLATE_NAME_LENGTH)
            .ifBlank { "Untitled poster" },
        design = design.normalized(),
        customTexts = customTexts.map { it.normalized() }
            .filter { it.text.isNotBlank() }
    )
}

fun nextPosterTemplateName(existingNames: Collection<String>): String {
    val used = existingNames.mapTo(HashSet()) { it.trim().lowercase() }
    var index = 1
    while ("poster $index" in used) index++
    return "Poster $index"
}

const val MIN_POSTER_DIMENSION: Int = 320
/** The ceiling for a custom side as typed. The export resolutions are wider. */
const val MAX_POSTER_DIMENSION: Int = 4096

/**
 * What one bitmap can hold, as ARGB_8888.
 *
 * It was 16 MP, which is under 4K: the guard then quietly shrank the very file the
 * reader had asked for, and a 4K export was a 2K export with a warning. 32 MP is
 * the tier exporter's ceiling, and the studio's own largest size is inside it.
 */
const val MAX_POSTER_PIXELS: Long = 33_554_432L
const val MIN_TEXT_SCALE: Float = 0.8f
const val MAX_TEXT_SCALE: Float = 1.25f
/**
 * The narrowest and widest the spacing slider goes, relative to the shipped spacing.
 *
 * Narrower than [PosterDensity]'s own band at the bottom and not much wider at the
 * top: past these the margins stop reading as margins and start reading as a
 * different poster, and a slider is not the place to find that out.
 */
const val MIN_SPACING: Float = 0.7f
const val MAX_SPACING: Float = 1.3f

/**
 * The narrowest and widest a headline may be set relative to the body.
 *
 * Wider than [TextScale]'s band on purpose: this is the one control that has to
 * rescue a five-word title on a portrait poster, and 0.8 was not enough to do it.
 */
const val MIN_DISPLAY_SCALE: Float = 0.6f
const val MAX_DISPLAY_SCALE: Float = 1.6f
const val MAX_CUSTOM_TEXT_LENGTH: Int = 280
const val MAX_TITLE_OVERRIDE_LENGTH: Int = 220
const val MAX_SYNOPSIS_OVERRIDE_LENGTH: Int = 4000
const val MAX_TAGLINE_OVERRIDE_LENGTH: Int = 90
const val MAX_CUSTOM_TEXT_ENTRIES: Int = 6
const val MAX_TEMPLATE_NAME_LENGTH: Int = 60
