package com.anisequel.domain.tier

/**
 * The domain model behind the profile's Tier List.
 *
 * Everything here is pure: no Android, no Compose, no coroutines. That is not
 * tidiness for its own sake. The same layout produced by [layoutTierList] is
 * drawn three ways - on screen by Compose, into a PNG by the board's exporter and
 * into an SVG by [tierListToSvg] - and independent arrangements of the same list
 * is exactly the situation where one of them quietly disagrees with the other.
 * One geometry, three renderers.
 */

/**
 * One tier: a row of the list, with the label and colour it is drawn with.
 *
 * [id] rather than [label] as the identity, because the standard template's
 * labels are editable - renaming "A" to "Excellent" must not orphan every entry
 * filed under it. The id is generated once and never shown.
 */
data class TierDefinition(
    val id: String,
    val label: String,
    /**
     * The row's fill, as an ARGB `Long` in the `0xAARRGGBB` layout.
     *
     * A packed long rather than a Compose `Color` on purpose: this is the layer
     * the SVG writer reads, and an `Int` that has to be masked differently by each
     * renderer is a bug waiting for the one that forgets.
     */
    val colorArgb: Long,
    /**
     * The lowest AniList score this tier accepts when seeding, or null for a tier
     * with no band.
     *
     * It lives on the tier rather than in a map keyed by id because the band is a
     * property of *this row*: it has to travel with a rename, survive a reorder,
     * and be editable per row. It used to be a module-level map of the six
     * standard ids, which meant a custom tier could never have a band at all and
     * the bands could not be changed without changing the code.
     *
     * Null is not zero: a tier with no band is never assigned by seeding, while a
     * band of 0 accepts every scored title. That is the difference between "this
     * tier is not score-based" and "everything belongs here".
     */
    val scoreFloor: Int? = null
)

/**
 * The conventional S/A/B/C/D/F template.
 *
 * The template every "anime tier list" screenshot uses, so a list built here is
 * legible to somebody who has seen a hundred of them without being told what the
 * letters mean. F rather than E, for the same reason.
 *
 * These are the *defaults*, not a fixed set - [seedFromScores] reads whatever list
 * it is handed, and the tiers are reorderable, addable and removable. The score
 * bands travel on each [TierDefinition] and are editable too; these six are only
 * the bands a fresh list starts with.
 */
val StandardTiers: List<TierDefinition> = listOf(
    TierDefinition("s", "S", 0xFFE5484D, scoreFloor = 85),
    TierDefinition("a", "A", 0xFFF76B15, scoreFloor = 75),
    TierDefinition("b", "B", 0xFFFFC53D, scoreFloor = 65),
    TierDefinition("c", "C", 0xFF30A46C, scoreFloor = 55),
    TierDefinition("d", "D", 0xFF0091FF, scoreFloor = 45),
    TierDefinition("f", "F", 0xFF8E8E93, scoreFloor = 0)
)

/**
 * The colours a tier can be given, as ARGB longs.
 *
 * One shared list rather than a picker that invents hues: the standard six are in
 * here, so recolouring "S" to the red it started as is possible, and a custom tier
 * added next gets a colour from the same family rather than a new hue nobody
 * reviewed. Ordered so that walking it gives neighbouring tiers clearly different
 * fills.
 */
val TierColorPalette: List<Long> = listOf(
    0xFFE5484D, // red
    0xFFF76B15, // orange
    0xFFFFC53D, // amber
    0xFF30A46C, // green
    0xFF0091FF, // blue
    0xFF8E4EC6, // violet
    0xFFE93D82, // pink
    0xFF12A594, // teal
    0xFF8E8E93, // grey
    0xFF6F4E37, // brown
    0xFF6366F1, // indigo
    0xFFB58900  // gold
)

/**
 * One list entry as the tier list needs it: an id to key on, a title to draw, and
 * the score the seeding rule reads.
 *
 * A projection rather than the whole `MediaListEntryItem` so this layer does not
 * depend on the data models, and so the exporters can be tested with three-field
 * literals instead of a nested AniList object graph.
 */
data class TierCandidate(
    val mediaId: Int,
    val title: String,
    val coverUrl: String? = null,
    /** AniList's 0-100 average, or null/0 when nobody has scored it. */
    val averageScore: Int? = null,
    /**
     * The viewer's own list status: `CURRENT`, `PLANNING`, `COMPLETED`, ...
     *
     * Kept as AniList's own uppercase token rather than an enum here, because the
     * filter is the only reader and an enum would need a translation layer whose
     * only job is to be wrong for the one status AniList adds next. Null means the
     * entry arrived without a status, which filters treat as "unknown" and keep
     * visible rather than silently hiding somebody's title.
     */
    val listStatus: String? = null,
    /**
     * The media's airing status: `RELEASING`, `FINISHED`, `NOT_YET_RELEASED`, ...
     *
     * Different from [listStatus] on purpose: "I dropped it" and "it finished
     * airing" are separate facts and the filter asks about both.
     */
    val airingStatus: String? = null,
    /**
     * AniList's genres for the title, as the filter sheet's genre chips.
     *
     * Defaulted to empty rather than nullable so every reader - the filter, the
     * option builder and the exporter - can treat "no genres" as an ordinary
     * value. A cached list from before the query asked for genres is the case
     * this protects: it has no field, and the filter must show an empty section
     * rather than crash on a missing list.
     */
    val genres: List<String> = emptyList(),
    /**
     * The title's main animation studios, by name.
     *
     * Only `isMain` credits are kept; AniList shares the `studios` connection
     * between the animation studio and the publishers, and a studio filter that
     * offered a publisher would be a filter that almost never matches anything
     * the viewer thinks of as "made by".
     */
    val studios: List<String> = emptyList(),
    /**
     * The other names AniList has for the same title: romaji, English, native.
     *
     * Search reads these, so a board showing "Attack on Titan" is still found by
     * typing `shingeki`. They are never drawn: [title] is the one caption, and a
     * second name under a poster would be a second spelling of the same thing.
     */
    val alternativeTitles: List<String> = emptyList(),
    /**
     * Which half of AniList this title belongs to.
     *
     * Defaulted to [TierMediaType.ANIME] so a cached list from before the tier
     * list ranked manga - and every three-field literal in the tests - keeps the
     * meaning it had. A candidate with the wrong type is never drawn on a board:
     * [TierFilter.allows] rejects it, and the ViewModel narrows the pool before
     * it gets this far.
     */
    val mediaType: TierMediaType = TierMediaType.ANIME
) {
    /**
     * The lowercased haystack the name filter searches, built once per title.
     *
     * A body property rather than a function because the filter runs over every
     * candidate on every keystroke: lowercasing a title inside `allows` was an
     * allocation per title per character typed. It is deliberately outside the
     * data class's `equals` - this is derived text, not a second field to keep in
     * step, and two candidates with the same fields are still the same candidate.
     */
    val searchKey: String = buildSearchKey(title, alternativeTitles)
}

/** The tokens a name search is matched against, in one allocation per candidate. */
private fun buildSearchKey(title: String, alternatives: List<String>): String =
    (listOf(title) + alternatives)
        .asSequence()
        .map { it.trim().lowercase(java.util.Locale.ROOT) }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" ")

/**
 * Which tier each media id sits in.
 *
 * A map from media id to tier id, deliberately not a list of pairs: the screen
 * re-reads one entry per frame while a card is being dragged, and a map answers
 * that without scanning. An entry absent from the map is unfiled, which is a
 * legitimate state - it is what an empty tier list is.
 */
data class TierAssignment(
    val tierIdByMediaId: Map<Int, String> = emptyMap()
) {
    /**
     * Equality includes iteration order, unlike `Map.equals`.
     *
     * Order *is* the row order (see [withPlacement]), but `Map.equals` ignores it:
     * a same-row reorder produces a different map that compares equal to the one it
     * replaced. The preference store's `changed == current` and the ViewModel's
     * edit guard then treated the reorder as a no-op, so it was never written and
     * never entered undo history.
     */
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TierAssignment) return false
        val mine = tierIdByMediaId
        val theirs = other.tierIdByMediaId
        if (mine.size != theirs.size) return false
        val mineEntries = mine.entries.iterator()
        val theirEntries = theirs.entries.iterator()
        while (mineEntries.hasNext()) {
            val left = mineEntries.next()
            val right = theirEntries.next()
            if (left.key != right.key || left.value != right.value) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var result = 1
        for (entry in tierIdByMediaId.entries) {
            result = 31 * result + entry.hashCode()
        }
        return result
    }

    fun tierOf(mediaId: Int): String? = tierIdByMediaId[mediaId]

    /** The ids filed under [tierId], in insertion order so a drag cannot reshuffle a row. */
    fun membersOf(tierId: String): List<Int> =
        tierIdByMediaId.entries.filter { it.value == tierId }.map { it.key }

    val isEmpty: Boolean get() = tierIdByMediaId.isEmpty()
}

/**
 * The ids in [visibleIds], plus [keepIds], preserving the stored order.
 *
 * Used to keep the board honest while a filter is on: the arrangement is built
 * from the placements that survive, not from all of them, or a hidden title would
 * still hold a slot and leave a blank poster-shaped hole in its row. Order is kept
 * so a filter never reshuffles a tier.
 *
 * [keepIds] is for placements the library has no entry for - a title removed from
 * the viewer's AniList list, or a library that has not loaded yet. The filter has
 * no status to judge those by, so hiding them would both drop a placement nobody
 * filtered out and make the "hidden by filters" count blame the filter for it.
 */
fun TierAssignment.onlyFor(visibleIds: Set<Int>, keepIds: Set<Int> = emptySet()): TierAssignment {
    if (tierIdByMediaId.isEmpty()) return this
    val filtered = tierIdByMediaId.filterKeys { it in visibleIds || it in keepIds }
    if (filtered.size == tierIdByMediaId.size) return this
    return TierAssignment(filtered)
}

/**
 * One list status a filter can hide, with the label the sheet draws.
 *
 * The labels are per media type now - "Reading" is not "Watching" - and live on
 * [TierMediaType], which is the only thing that knows which list a status came
 * from. This type is just the value/label pair.
 */
data class TierStatusOption(val value: String, val label: String)

/**
 * Which candidates a tier list is currently showing.
 *
 * ## Why planning is hidden by default
 *
 * A planning list is aspirational: it is the longest list most people have, and
 * it is the one whose titles have no score to seed from and no judgement to
 * record. Drawing them first meant the board opened on a wall of things the
 * person had not watched, and every drag had to work around them. They are still
 * rankable - the chip is one tap away - but the board opens on the titles the
 * person has actually formed an opinion about.
 *
 * ## Hidden sets, not shown sets
 *
 * The state is "what is hidden" rather than "what is shown" so that a status
 * AniList adds tomorrow is visible without a code change. A new status that
 * nobody has decided to hide is not silently filtered out of somebody's list.
 *
 * Both dimensions are independent: hiding "Dropped" does not unhide "Finished".
 */
data class TierFilter(
    val hiddenListStatuses: Set<String> = setOf("PLANNING"),
    val hiddenAiringStatuses: Set<String> = emptySet(),
    /**
     * Genres to keep, or empty for every genre.
     *
     * Unlike the status dimensions this is a *shown* set rather than a hidden
     * one. Statuses are a closed vocabulary AniList can extend, so "hide these"
     * keeps a new status visible; genres are an open, per-title vocabulary where
     * the useful question is "show me only these", and an empty set is the
     * natural "no genre question". Titles with no genre at all are treated as
     * passing a genre filter only when no genre is selected, because there is
     * nothing on them to match.
     */
    val genres: Set<String> = emptySet(),
    /** Studios to keep, or empty for every studio while [studiosEnabled] is on. */
    val studios: Set<String> = emptySet(),
    /**
     * Whether the studio filter is applied at all.
     *
     * Off by default, because most boards never need it and the studio list is
     * long enough to bury the genre chips. The selected set is kept while the
     * section is off, so turning it back on restores the filter rather than
     * silently forgetting it.
     */
    val studiosEnabled: Boolean = false,
    /**
     * The name search, exactly as it was typed.
     *
     * Stored raw rather than trimmed so a trailing space survives the round trip
     * through the sheet: trimming on every keystroke made it impossible to type a
     * second word, because the space between the two disappeared before the next
     * letter arrived. [allows] normalises it once per filter value instead.
     */
    val query: String = "",
    /**
     * Which pool this filter is asking about.
     *
     * Part of the filter rather than a parameter on [allows] so there is one
     * answer to "what is this board showing" and no call site can ask a manga
     * question with an anime filter. It also makes the two pools impossible to
     * mix: a candidate of the other type is rejected even if it reaches [allows].
     *
     * [forMediaType] changes only this field. The studio selection is kept while
     * a manga board is open - it is simply not applied - so going back to an
     * anime list restores the filter the reader left there instead of silently
     * clearing it because they looked at a manga ranking.
     */
    val mediaType: TierMediaType = TierMediaType.ANIME
) {
    /**
     * The query as the matcher reads it: lowercased, split on whitespace.
     *
     * Every token has to appear somewhere in [TierCandidate.searchKey], in any
     * order. That is what makes `attack titan` find "Attack on Titan" without
     * requiring the words to be adjacent - a literal substring search does not.
     * Built once per filter value, not once per candidate per keystroke.
     */
    private val queryTokens: List<String> = query
        .trim()
        .lowercase(java.util.Locale.ROOT)
        .split(TIER_SEARCH_WHITESPACE)
        .filter { it.isNotEmpty() }

    /** True when the name search is doing anything at all. */
    val hasQuery: Boolean get() = queryTokens.isNotEmpty()

    /**
     * Whether the studio section is narrowing the board.
     *
     * AniList files animation studios, publishers and magazines under the same
     * `studios` connection, and manga carry the latter. Applying an anime studio
     * filter to a manga board would hide every manga whose publisher is not one of
     * the animation studios - which is all of them - so the dimension is ignored
     * for manga while the selection itself is kept for the anime board it belongs
     * to.
     */
    val studioFilterActive: Boolean
        get() = mediaType == TierMediaType.ANIME && studiosEnabled && studios.isNotEmpty()

    /** True when [candidate] passes every dimension. */
    fun allows(candidate: TierCandidate): Boolean =
        candidate.mediaType == mediaType &&
            (candidate.listStatus == null || candidate.listStatus !in hiddenListStatuses) &&
            (candidate.airingStatus == null || candidate.airingStatus !in hiddenAiringStatuses) &&
            // Trim before matching: the facet options are built from trimmed
            // values, so a cached `" MAPPA "` would otherwise be offered as
            // "MAPPA" and then fail to match the selection it came from.
            (genres.isEmpty() || candidate.genres.any { it.trim() in genres }) &&
            (!studioFilterActive || candidate.studios.any { it.trim() in studios }) &&
            (queryTokens.isEmpty() || queryTokens.all { it in candidate.searchKey })

    fun withListStatusHidden(status: String, hidden: Boolean): TierFilter = copy(
        hiddenListStatuses = if (hidden) {
            hiddenListStatuses + status
        } else {
            hiddenListStatuses - status
        }
    )

    fun withAiringStatusHidden(status: String, hidden: Boolean): TierFilter = copy(
        hiddenAiringStatuses = if (hidden) {
            hiddenAiringStatuses + status
        } else {
            hiddenAiringStatuses - status
        }
    )

    fun withGenre(genre: String, selected: Boolean): TierFilter = copy(
        genres = if (selected) genres + genre else genres - genre
    )

    fun withStudio(studio: String, selected: Boolean): TierFilter = copy(
        studios = if (selected) studios + studio else studios - studio
    )

    fun withStudiosEnabled(enabled: Boolean): TierFilter = copy(studiosEnabled = enabled)

    /**
     * The same filter, asking about [mediaType]'s pool.
     *
     * Only the media type changes: the statuses, genres, search and the studio
     * selection carry over because they are the reader's question, and the one
     * dimension that does not apply to the other type ([studioFilterActive])
     * decides for itself whether to narrow anything. See [mediaType].
     */
    fun forMediaType(mediaType: TierMediaType): TierFilter = copy(mediaType = mediaType)

    /**
     * Replaces the name search.
     *
     * Capped here rather than in the sheet so every path - a pasted string, a
     * restored state, a future caller - hits the same ceiling, and whitespace is
     * kept as typed for the reason [query] records.
     */
    fun withQuery(value: String): TierFilter = copy(query = value.take(TIER_SEARCH_MAX_LENGTH))

    /**
     * True when nothing is actually being filtered.
     *
     * Studio selections are ignored while [studiosEnabled] is off, and on a manga
     * board where the dimension does not apply: the set is kept so switching the
     * section back on - or going back to an anime list - restores it, but a kept
     * selection that is not filtering anything must not light the filter dot on
     * the app bar. The dot is a claim about the board, not about the sheet's
     * memory.
     */
    val isDefault: Boolean
        get() = hiddenListStatuses == Default.hiddenListStatuses &&
            hiddenAiringStatuses == Default.hiddenAiringStatuses &&
            genres.isEmpty() &&
            !studioFilterActive &&
            !hasQuery

    companion object {
        val Default = TierFilter()

        /** The "Show everything" state: statuses and both facet filters cleared. */
        val ShowEverything = TierFilter(hiddenListStatuses = emptySet())
    }
}

/**
 * One genre or studio the filter sheet can offer.
 *
 * The count is the number of library titles carrying the value, not a watch
 * count from AniList: the list is the only data this screen has, and "how many
 * titles in my list" is the question the section answers. Sorted by that count,
 * the studios the viewer has watched most naturally come first.
 */
data class TierFacetOption(
    val value: String,
    val label: String,
    val count: Int
)

/**
 * How long a name search may be.
 *
 * Long enough for any real title, short enough that a pasted paragraph cannot
 * become a filter the sheet has to draw. Enforced by [TierFilter.withQuery].
 */
const val TIER_SEARCH_MAX_LENGTH = 64

/** Any run of whitespace splits a search into words; one shared pattern. */
private val TIER_SEARCH_WHITESPACE = Regex("\\s+")

/** Genres across [candidates], most common first, then alphabetically. */
fun genreFacetOptions(candidates: List<TierCandidate>): List<TierFacetOption> =
    facetOptions(candidates.flatMap { it.genres.normalizedFacetValues() })

/** Studios across [candidates], most common first, then alphabetically. */
fun studioFacetOptions(candidates: List<TierCandidate>): List<TierFacetOption> =
    facetOptions(candidates.flatMap { it.studios.normalizedFacetValues() })

/**
 * One value per title, trimmed and without blanks.
 *
 * This has to happen per title, before the flatten: the same value can appear
 * twice on one title (AniList has answered duplicate genre strings, and a cached
 * response can carry `" MAPPA "` beside `"MAPPA"`), and adding each occurrence
 * would inflate the count that decides the order.
 */
private fun List<String>.normalizedFacetValues(): List<String> =
    map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

/**
 * Counts the values and puts the busiest first.
 *
 * The counts decide the studio order, which is how "the studios I watch most"
 * comes first without a second source of watch counts. Ties fall back to the
 * name so the order is stable across recompositions.
 */
private fun facetOptions(values: List<String>): List<TierFacetOption> =
    values.groupingBy { it }
        .eachCount()
        .map { (value, count) -> TierFacetOption(value = value, label = value, count = count) }
        .sortedWith(
            compareByDescending<TierFacetOption> { it.count }
                .thenBy { it.label.lowercase(java.util.Locale.ROOT) }
        )


/**
 * The score bands a tier list seeds with, read off the tiers themselves.
 *
 * Keyed by id rather than being a positional list, because the two are not the
 * same thing once the tiers are customisable. A positional list paired with
 * whatever tiers it was handed silently gave a person's brand-new tier the "S"
 * band's meaning, which is not what adding a tier means. Keyed by id, a tier that
 * has no [TierDefinition.scoreFloor] simply has no band, and a custom tier starts
 * empty until the person gives it one.
 */
fun scoreFloorsOf(tiers: List<TierDefinition>): Map<String, Int> =
    tiers.mapNotNull { tier -> tier.scoreFloor?.let { tier.id to it } }.toMap()

/**
 * Files candidates into tiers by their AniList score.
 *
 * Only candidates that have actually been scored are filed. AniList answers 0
 * for a title nobody has rated and null for one it has no score for, and seeding
 * those would drop every unrated planning-list entry into the bottom tier - which
 * is not a judgement anybody made, presented in the same typography as the
 * judgements they did make. They are returned unfiled instead, and the UI can say
 * how many were skipped.
 *
 * Tiers with no floor are never assigned to: a tier the person has added but not
 * given a meaning to should stay empty rather than collect strays.
 *
 * The `floors` parameter is kept so callers that seed a *preview* against bands
 * that are not saved yet can pass them explicitly; the default is the bands the
 * tiers carry.
 */
fun seedFromScores(
    candidates: List<TierCandidate>,
    tiers: List<TierDefinition> = StandardTiers,
    floors: Map<String, Int> = scoreFloorsOf(tiers)
): TierAssignment {
    if (tiers.isEmpty()) return TierAssignment()

    // Highest floor first, because the first floor a score clears is the tier it
    // belongs to. Sorting by floor rather than by position in [tiers] means the
    // person's tier *order* is presentation - they can put "Favourite" at the top
    // without it inheriting somebody else's band.
    val bands = tiers
        .mapNotNull { tier -> floors[tier.id]?.let { tier to it } }
        .sortedByDescending { it.second }

    val assignment = LinkedHashMap<Int, String>()
    candidates.forEach { candidate ->
        val score = candidate.averageScore ?: 0
        if (score <= 0) return@forEach
        val match = bands.firstOrNull { score >= it.second } ?: return@forEach
        assignment[candidate.mediaId] = match.first.id
    }
    return TierAssignment(assignment)
}

/**
 * How many candidates [seedFromScores] would leave unfiled.
 *
 * Returned alongside rather than derivable from the assignment, because "I could
 * not place these" and "these are in no tier because the list is empty" look
 * identical from an assignment alone, and the UI needs to say which.
 */
fun unseedableCount(candidates: List<TierCandidate>): Int =
    candidates.count { (it.averageScore ?: 0) <= 0 }

/**
 * Drops every placement that names a tier which no longer exists.
 *
 * This is the invariant the whole feature rests on: a title is either in a tier
 * that exists or in none. Storage can hold the other state - a document saved
 * before a row was removed, or one written by an older build - and the fix
 * belongs here rather than in each reader, because there is more than one reader
 * now (the board, the exports, the library's counts) and two of them disagreeing
 * about whether an entry is placed is not a display bug: it is the export and the
 * screen showing different lists. [TierListViewModel.orphanedCount] still reports
 * them, so the person can see that something was dropped instead of wondering
 * where a poster went.
 */
fun TierAssignment.withoutOrphans(tiers: List<TierDefinition>): TierAssignment {
    if (tierIdByMediaId.isEmpty()) return this
    val live = tiers.map { it.id }.toSet()
    val filtered = tierIdByMediaId.filterValues { it in live }
    // The same instance when nothing was dropped, which is not a micro-optimisation
    // here: this runs on every emission of the open list, and a fresh equal value
    // is a new `StateFlow` value - which recomposes the board's whole arrangement
    // for a list that did not change.
    if (filtered.size == tierIdByMediaId.size) return this
    return TierAssignment(filtered)
}

/** How many placements name a tier that no longer exists. */
fun TierAssignment.orphanedCount(tiers: List<TierDefinition>): Int {
    val live = tiers.map { it.id }.toSet()
    return tierIdByMediaId.count { it.value !in live }
}

/**
 * Files [mediaId] into [tierId] at a chosen position, or un-files it.
 *
 * ## Why this is not [moveTo]'s "put it in the tier"
 *
 * Dropping a poster *onto another poster* has to mean "here, above this one".
 * The old move only knew a tier, so the dropped title landed wherever its media id
 * happened to sit in the map - which for an id filed under that tier a year ago is
 * the top of the row, nowhere near the finger. `beforeMediaId` is the tile the drop
 * landed on top of, and the new entry goes immediately before it.
 *
 * ## Order is the storage order, deliberately
 *
 * There is no separate position field. The assignment is one ordered map, written
 * out in iteration order and read back in it, so rebuilding the map *is* the
 * reorder - and there is only one place for the order to live, which is what keeps
 * the screen and an export of it in the same order. The previous code's ordering
 * was a side effect of insertion; that is still true, it is just now deliberate.
 *
 * An anchor that is not in [tierId] (the finger was over the dragged tile itself,
 * or the tile was moved a frame earlier), or no anchor at all, means "the end of
 * that tier" - not the end of the whole map, which would file it below rows it is
 * not in.
 */
fun TierAssignment.withPlacement(
    mediaId: Int,
    tierId: String?,
    beforeMediaId: Int? = null
): TierAssignment {
    // Dropping a tile onto its own slot is a no-op rather than "move it to the end
    // of the row". The board can name the tile itself as the anchor for a frame
    // while the finger is still over it, and reordering under a stationary finger
    // reads as the board rearranging itself.
    if (beforeMediaId == mediaId) return this

    val rest = tierIdByMediaId.filterKeys { it != mediaId }
    if (tierId == null) {
        if (rest.size == tierIdByMediaId.size) return this
        return TierAssignment(rest)
    }

    val rebuilt = LinkedHashMap<Int, String>(rest.size + 1)
    var placed = false
    rest.forEach { (id, existingTier) ->
        if (!placed && id == beforeMediaId && existingTier == tierId) {
            rebuilt[mediaId] = tierId
            placed = true
        }
        rebuilt[id] = existingTier
    }

    if (!placed) {
        // The anchor was absent, so the entry goes after the last one already in
        // this tier - not at the end of the map. Appending would put it below every
        // *other* tier's entries too, which is invisible on the board (each row
        // filters by tier) and visible the moment anything walks the map in order,
        // which the exports and the "add titles" list both do.
        val entries = rest.entries.toList()
        val lastOfTier = entries.indexOfLast { it.value == tierId }
        val ordered = LinkedHashMap<Int, String>(rest.size + 1)
        entries.forEachIndexed { index, entry ->
            ordered[entry.key] = entry.value
            if (index == lastOfTier) ordered[mediaId] = tierId
        }
        // A tier with nothing in it has no "after the last entry", so this is the
        // one case that lands at the end.
        if (lastOfTier < 0) ordered[mediaId] = tierId
        return TierAssignment(ordered)
    }

    return TierAssignment(rebuilt)
}