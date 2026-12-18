package com.anisequel.domain.tier

import java.util.Locale

/**
 * Where a title is drawn relative to its poster.
 *
 * [UNDER_COVER] keeps the caption band the board was built with. [ON_COVER]
 * overlays the name on the artwork's top edge with a scrim, which is how a
 * spreadsheet of covers stays legible when the names are the only thing between
 * you and a wall of faces.
 */
enum class TierTitlePosition {
    UNDER_COVER,
    ON_COVER
}

/**
 * How much of a title the caption shows before it is cut.
 *
 * A caption is drawn in a tile the width of a small postage stamp, so the full
 * name is frequently twice the space it has. Two lines and an ellipsis already
 * bound it on screen, but the exports draw one line - and a long name there used
 * to be truncated by a character count that was the same whatever the person had
 * chosen. The lengths are a preference now, and all three renderers read the same
 * one.
 *
 * [maxChars] is the complete caption including the ellipsis, or null for "do not
 * cut it here" - the width-aware ellipsis each renderer applies still applies.
 */
enum class TierTitleLength(val label: String, val maxChars: Int?) {
    SHORT("Short", 14),
    STANDARD("Standard", 24),
    FULL("Full", null)
}

/**
 * How a poster's artwork fills the tile's poster area.
 *
 * [CROP] is the board's original behaviour: the longer axis is cropped so the
 * tile is filled edge to edge. [FIT] keeps the whole artwork visible and lets
 * the tile's own fill show as letterboxing. Both the screen and both exporters
 * read this from one place so an export cannot crop what the board fitted.
 */
enum class TierPosterFit(val label: String) {
    CROP("Crop"),
    FIT("Fit")
}

/** Whether captions are centred in the tile or start at its left edge. */
enum class TierCaptionAlign(val label: String) {
    CENTER("Centre"),
    START("Left")
}

/** Whether poster tiles keep the board's softened corners or draw square. */
enum class TierTileCorners(val label: String) {
    ROUNDED("Rounded"),
    SQUARE("Square")
}

/**
 * The caption for [title] at [length].
 *
 * Shared by the board, the PNG exporter and the SVG writer. It used to live in
 * the SVG file alone, as a 22-character `truncate` the other two renderers never
 * called - so the same long title was cut in the vector export and merely
 * ellipsized by width everywhere else.
 */
fun tierCaption(title: String, length: TierTitleLength): String {
    val trimmed = title.trim()
    val max = length.maxChars ?: return trimmed
    if (max <= 0 || trimmed.length <= max) return trimmed
    return trimmed.take(max - 1).trimEnd() + "…"
}

/**
 * The drawing preferences of one list.
 *
 * Defaults match the board as it was before these existed, so a document saved by
 * an older build opens looking exactly as it did. [zoom] is stored as-is and
 * clamped by the board: the valid range is a UI fact, and a value outside it from
 * a future build should not make this one crash on open.
 */
data class TierDisplay(
    val showTitles: Boolean = true,
    val titlePosition: TierTitlePosition = TierTitlePosition.UNDER_COVER,
    /**
     * How much of each name the caption shows.
     *
     * Independent of [titlePosition]: a board with the names on the artwork can
     * still ask for the short form, which is what keeps a dense wall of covers
     * readable instead of overlaying half a title per poster.
     */
    val titleLength: TierTitleLength = TierTitleLength.STANDARD,
    val zoom: Float = 1f,
    /**
     * Whether the AniList score badge is drawn on each poster.
     *
     * On by default: it is part of how the board has always been read, and an
     * export that omitted it was the one renderer not carrying the number. The
     * SVG writer now draws the same badge when this is on, so turning it off is
     * one decision honored by the screen and both files.
     */
    val showScores: Boolean = true,
    /**
     * Whether the number of titles in a row sits under its label.
     *
     * On by default, for the same reason: the count is a fact about the row, and
     * hiding it is a display choice rather than a missing export detail. The
     * layout still counts its members either way - this only suppresses the label.
     */
    val showRowCounts: Boolean = true,
    /** How poster artwork fills its tile; crop by default, as the board always did. */
    val posterFit: TierPosterFit = TierPosterFit.CROP,
    /** Where captions sit inside a tile; centred unless the reader chooses left. */
    val captionAlign: TierCaptionAlign = TierCaptionAlign.CENTER,
    /** Tile corner treatment; the original rounded corners unless squared off. */
    val tileCorners: TierTileCorners = TierTileCorners.ROUNDED
) {
    /**
     * Whether the layout should reserve the caption band below each poster.
     *
     * A name on the cover or no name at all means no band, and the row gets
     * shorter instead of leaving a strip of empty background under every poster.
     * The board's geometry is recomputed from this, so the two renderers agree.
     */
    val hasCaptionBand: Boolean
        get() = showTitles && titlePosition == TierTitlePosition.UNDER_COVER
}

/**
 * One saved tier list, as a thing with a name and an identity of its own.
 *
 * ## Why this exists at all
 *
 * There used to be one tier list, in one pair of DataStore keys, and opening the
 * trophy went straight into the board. Two consequences followed from that, and
 * both of them are what this type is for:
 *
 *  - **The board was the entry point.** There was no way to see what you had, and
 *    starting over meant destroying the only list there was, so "start a second
 *    list" was not a thing the app could express.
 *  - **Every edit rewrote everything.** The tiers and the placements shared a
 *    fixed pair of keys, so a list was the schema. A document that travels as one
 *    value is what lets the store keep several, write only the one that changed,
 *    and give each one a name the person recognises.
 *
 * ## Pure, like the rest of `domain/tier`
 *
 * No Android, no Compose, no coroutines, no clock. [updatedAt] is a number the
 * caller supplies, which is what makes "which list did I touch last" testable
 * without waiting for a millisecond to pass.
 */
data class TierListDocument(
    /** Stable identity, and the key the store writes it under. Never shown. */
    val id: String,
    val name: String,
    /**
     * Which pool this list ranks: anime or manga.
     *
     * A property of the ranking, not of the screen that opens it. AniList numbers
     * the two namespaces independently, so a board that did not know which one it
     * was would key anime 1 and manga 1 under the same media id - one placement
     * for two titles. The default is [TierMediaType.ANIME] because every list
     * written before manga existed was one.
     */
    val mediaType: TierMediaType = TierMediaType.ANIME,
    val tiers: List<TierDefinition> = StandardTiers,
    val assignment: TierAssignment = TierAssignment(),
    /**
     * How this list is drawn, as opposed to what it contains.
     *
     * Per list rather than global, because it is part of how *this* board reads:
     * a wall of posters with no names suits a list of covers, while a list of
     * obscure titles needs the caption. Sharing one setting across every list
     * meant switching to a cover-only board and back reset it.
     */
    val display: TierDisplay = TierDisplay(),
    /**
     * Epoch millis of the last write, or 0 for a list that has never been saved.
     *
     * The library sorts on this and says "updated 2 days ago" from it. It is
     * deliberately *not* used to decide what opens: that is [lastOpenedId], and
     * mixing the two is how a list you merely edited jumps in front of the one you
     * were working in.
     */
    val updatedAt: Long = 0L
) {
    /**
     * Titles filed under a tier that still exists.
     *
     * Placements in a removed tier are orphans: they are not drawn on the board and
     * are cleaned out of the live assignment, so counting them here would make a
     * list with only orphaned placements look ranked.
     */
    val rankedCount: Int get() = assignment.withoutOrphans(tiers).tierIdByMediaId.size

    val isEmpty: Boolean get() = assignment.withoutOrphans(tiers).isEmpty
}

/**
 * The name a new list gets when the person does not choose one.
 *
 * Numbered from the second list onward, and by the smallest free number, so the
 * third list is not called "Tier List 4" because the second was deleted. Matched
 * case-insensitively: two lists differing only in case read as the same name to
 * everybody except this function.
 */
fun defaultTierListName(existingNames: Collection<String>): String {
    // Locale.ROOT so "Tier List" and "TIER LIST" compare equal on every device;
    // a locale that lowercases I differently would let two lists that read as
    // the same name both be created.
    val taken = existingNames.map { it.trim().lowercase(Locale.ROOT) }.toSet()
    if (TIER_LIST_BASE_NAME.lowercase(Locale.ROOT) !in taken) return TIER_LIST_BASE_NAME
    var suffix = 2
    while ("${TIER_LIST_BASE_NAME.lowercase(Locale.ROOT)} $suffix" in taken) suffix++
    return "$TIER_LIST_BASE_NAME $suffix"
}

/**
 * An id for a new list, unique among [existingIds].
 *
 * Sequential rather than random or time-based, and that is on purpose: a document
 * is stored under a key derived from its id, and a deterministic id means the same
 * test and the same store produce the same keys, which is the only way a storage
 * test can assert anything about them without a clock or a seeded RNG. Uniqueness
 * is checked against every live list, so the smallest free index cannot collide -
 * and reuse after a delete is harmless because deleting removes the key too.
 */
fun newTierListId(existingIds: Collection<String>): String {
    val taken = existingIds.toSet()
    var index = 1
    while ("${TIER_LIST_ID_PREFIX}$index" in taken) index++
    return "$TIER_LIST_ID_PREFIX$index"
}

/**
 * The list to offer as "carry on where you left off".
 *
 * The last one *opened* wins when it still exists, because that is what the person
 * was working on, and opening a list is a deliberate act rather than a side effect
 * of scrolling past it. Falling back to the most recently edited keeps the card
 * useful for somebody who has not opened one yet this install.
 *
 * Null only when there is nothing to continue, which is what the library's
 * first-run state is: an empty screen with one button, rather than a card
 * offering to continue a list that does not exist.
 */
fun mostRecentTierList(
    lists: List<TierListDocument>,
    lastOpenedId: String?
): TierListDocument? {
    lastOpenedId?.let { id -> lists.firstOrNull { it.id == id }?.let { return it } }
    return lists.maxByOrNull { it.updatedAt }
}

/** The base name, so the numbering rule and the fallback title cannot drift apart. */
const val TIER_LIST_BASE_NAME = "Tier list"

/**
 * How long a list's name may be.
 *
 * Enforced where the name is set rather than where it is drawn, so a name that is
 * too long cannot get onto disk at all: a card that truncates its own title and a
 * stored name that is a paragraph read as two different lists, and the person sees
 * only the truncated one.
 */
const val TIER_LIST_NAME_MAX_LENGTH = 60

/** The id prefix; ids are never shown, only compared and used as keys. */
private const val TIER_LIST_ID_PREFIX = "list"

/**
 * One undone-able edit, and what to call it in the UI.
 *
 * The *whole previous document* rather than a delta. A tier list is a few hundred
 * ints and a handful of labels, so a snapshot costs less than the bug it prevents:
 * a delta has to be inverted correctly for every kind of edit - a move, a removal
 * that dropped entries filed under the removed row, a seeding - and the one that is
 * inverted wrong silently corrupts the list instead of failing.
 */
data class TierUndoEntry(val document: TierListDocument, val label: String)

/**
 * The last few edits, so a mis-drop can be taken back.
 *
 * Bounded, because this lives in memory for as long as the screen does and a drag
 * is cheap to repeat: an unbounded stack of a few hundred placements each, over an
 * afternoon of arranging, is a memory leak that looks like a feature. Ten is past
 * the point anybody reaches for undo; past that they are scrolling back through
 * their own work, which is what the list itself is for.
 */
class TierUndoStack(private val capacity: Int = DEFAULT_CAPACITY) {

    private val entries = ArrayDeque<TierUndoEntry>()

    val size: Int get() = entries.size

    val canUndo: Boolean get() = entries.isNotEmpty()

    /** The label of the edit [undo] would take back, or null when there is none. */
    val label: String? get() = entries.lastOrNull()?.label

    fun push(entry: TierUndoEntry) {
        entries.addLast(entry)
        while (entries.size > capacity) entries.removeFirst()
    }

    /** The entry to restore, removed from the stack. Null when there is nothing. */
    fun pop(): TierUndoEntry? = entries.removeLastOrNull()

    /**
     * Forgets everything, for a change that cannot be unwound by putting a
     * snapshot back: switching lists, or a list being deleted. Restoring the other
     * list's document over this one would be worse than losing the undo.
     */
    fun clear() = entries.clear()

    private companion object {
        const val DEFAULT_CAPACITY = 10
    }
}
