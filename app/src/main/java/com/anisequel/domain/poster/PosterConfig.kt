package com.anisequel.domain.poster

import kotlin.math.sqrt

/** The four built-in looks. Each one changes the poster's type and composition, not only its colours. */
enum class PosterTheme(val label: String, val blurb: String) {
    MINIMAL(
        label = "Minimal",
        blurb = "Warm paper, quiet serif type and a single hairline rule."
    ),
    CINEMATIC(
        label = "Cinematic",
        blurb = "Near-black, full-bleed key art and a gold, letterboxed title."
    ),
    COLORFUL(
        label = "Colorful",
        blurb = "Saturated blocks, chunky type and poster-bright accents."
    ),
    MAGAZINE(
        label = "Magazine",
        blurb = "Editorial paper, a masthead and a two-column spread."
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
    )
}

enum class PosterAlignment(val label: String) {
    START("Start"),
    CENTER("Center"),
    END("End")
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
    FORMAT("Format", PosterElementGroup.FACTS)
}

enum class PosterElementGroup(val label: String) {
    IDENTITY("Identity"),
    STORY("Story"),
    FACTS("Facts"),
    CREDITS("Credits")
}

/** The elements a new poster starts with. Deliberately not "everything available". */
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
    LANDSCAPE("Landscape", "16:9", 1920, 1080),
    CUSTOM("Custom", "Your size", 1080, 1350)
}

/** The user's stored design. Text that belongs to one title is not in here. */
data class PosterDesign(
    val theme: PosterTheme = PosterTheme.MINIMAL,
    val layout: PosterLayout = PosterLayout.STACK,
    val alignment: PosterAlignment = PosterAlignment.START,
    val density: PosterDensity = PosterDensity.BALANCED,
    val textScale: Float = 1f,
    val preset: PosterDimensionPreset = PosterDimensionPreset.PORTRAIT,
    val width: Int = PosterDimensionPreset.PORTRAIT.width,
    val height: Int = PosterDimensionPreset.PORTRAIT.height,
    val visibleElements: Set<PosterElement> = DEFAULT_POSTER_ELEMENTS
) {
    /**
     * The size the preview and the renderer actually use.
     *
     * A preset owns its dimensions, so a design cannot keep "Story" in its label
     * while drawing a square because an old build wrote a different pair. Custom
     * is the one preset that reads the stored width and height.
     */
    val resolvedWidth: Int
        get() = if (preset == PosterDimensionPreset.CUSTOM) width else preset.width
    val resolvedHeight: Int
        get() = if (preset == PosterDimensionPreset.CUSTOM) height else preset.height

    val aspectRatio: Float
        get() = resolvedWidth.toFloat() / resolvedHeight.toFloat()

    /**
     * Pixel dimensions after the memory guard.
     *
     * A 4096 x 4096 custom poster is 64 MB as ARGB_8888 before any artwork is
     * decoded, and Android will throw `OutOfMemoryError` on a phone that has been
     * open for a while. The guard reduces both sides proportionally so the poster
     * keeps the aspect the reader chose, and [limited] lets the UI say so instead
     * of silently exporting a different file.
     */
    fun outputSize(): PosterOutputSize {
        val width = resolvedWidth.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
        val height = resolvedHeight.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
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
        width = width.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION),
        height = height.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION),
        visibleElements = visibleElements.filterTo(LinkedHashSet()) { element ->
            element in PosterElement.entries
        }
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
    val synopsisOverride: String? = null,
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
        synopsisOverride = synopsisOverride?.take(MAX_SYNOPSIS_OVERRIDE_LENGTH),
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
const val MAX_POSTER_DIMENSION: Int = 4096
const val MAX_POSTER_PIXELS: Long = 16_000_000L
const val MIN_TEXT_SCALE: Float = 0.8f
const val MAX_TEXT_SCALE: Float = 1.25f
const val MAX_CUSTOM_TEXT_LENGTH: Int = 280
const val MAX_TITLE_OVERRIDE_LENGTH: Int = 220
const val MAX_SYNOPSIS_OVERRIDE_LENGTH: Int = 4000
const val MAX_CUSTOM_TEXT_ENTRIES: Int = 6
const val MAX_TEMPLATE_NAME_LENGTH: Int = 60
