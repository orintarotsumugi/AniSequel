package com.anisequel.domain.discovery

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Stable identities for filter rules.
 *
 * The id is persisted, so a rename is a data migration: append a new entry and
 * leave the old one to decode as an inactive filter rather than changing what a
 * stored string means.
 */
enum class DiscoveryFilterId {
    GENRE,
    TAG,
    YEAR,
    SCORE,
    FORMAT,
    RELEASE_STATUS,
    EPISODES,
    CHAPTERS,
    VOLUMES,
    SEASON,
    STUDIO,

    /** Negative rules: the title must carry none of these. */
    EXCLUDED_GENRE,
    EXCLUDED_TAG,
    START_DATE,
    END_DATE,
    POPULARITY
}

/** The headings the sheet groups filters under. */
enum class DiscoveryFilterGroup(val label: String) {
    STORY("Story"),
    RELEASE("Release"),
    LENGTH("Length"),
    PRODUCTION("Production"),
    AUDIENCE("Audience")
}

enum class DiscoveryFilterControl { CHOICES, RANGE, DATE_RANGE }

/** Whether two selected genres must both be present or either one is enough. */
enum class GenreMatchMode(val label: String) {
    ANY("Any selected"),
    ALL("All selected")
}

/** One line of the active-filter summary above the deck. */
data class FilterSummary(
    val label: String,
    val value: String
)

/** The result of evaluating every active filter against one title. */
data class FilterMatch(
    val failed: Set<DiscoveryFilterId> = emptySet(),
    val unknown: Set<DiscoveryFilterId> = emptySet(),
    val includeUnknown: Boolean = false
) {
    val passes: Boolean
        get() = failed.isEmpty() && (unknown.isEmpty() || includeUnknown)
}

/**
 * A declarative filter rule.
 *
 * A spec knows how to read one fact from a title and how to draw itself. The
 * evaluator, the relaxation engine and the sheet are shared for every spec, so a
 * new filter is a new instance in an adapter rather than a new branch in three
 * files.
 */
interface DiscoveryFilterSpec {
    val id: DiscoveryFilterId
    val label: String
    val group: DiscoveryFilterGroup
    val control: DiscoveryFilterControl

    /**
     * The word used in a "no … listed" explanation when this fact is missing.
     * Null for choice filters, whose empty list honestly means "none".
     */
    val missingNoun: String? get() = null

    /** Choice values offered by the sheet, before selected-but-absent values. */
    fun options(items: List<DiscoveryMedia>): List<String> = emptyList()

    /** This title's values for a choice rule. */
    fun values(item: DiscoveryMedia): Set<String> = emptySet()

    /** This title's numeric value for a range rule, or null when AniList has none. */
    fun value(item: DiscoveryMedia): Int? = null

    /** The slider or date bounds for a range rule over the current pool. */
    fun bounds(items: List<DiscoveryMedia>): IntRange = IntRange.EMPTY

    /** A human label for a stored choice value ("TV_SHORT" -> "TV Short"). */
    fun optionLabel(value: String): String = value

    /**
     * Whether the selected values are a veto instead of a requirement.
     *
     * Only the dedicated excluded-genre and excluded-tag specs set this; putting
     * it on the same chip row as positive values would make one tap mean two
     * different things.
     */
    val excludes: Boolean get() = false

    /** How a range reads in the summary and relaxation copy. */
    fun rangeLabel(range: IntRange): String = "${range.first}–${range.last}"

    fun isActive(filters: DiscoveryFilterState): Boolean =
        filters.choices[id].orEmpty().isNotEmpty() || filters.ranges[id] != null
}

/** A chip group: genres, tags, formats, statuses, seasons or studios. */
class ChoiceFilterSpec(
    override val id: DiscoveryFilterId,
    override val label: String,
    override val group: DiscoveryFilterGroup,
    private val optionSource: (List<DiscoveryMedia>) -> List<String>,
    private val valuesOf: (DiscoveryMedia) -> Set<String>,
    private val display: (String) -> String = { it },
    override val excludes: Boolean = false
) : DiscoveryFilterSpec {
    override val control: DiscoveryFilterControl = DiscoveryFilterControl.CHOICES

    override fun options(items: List<DiscoveryMedia>): List<String> = optionSource(items)

    override fun values(item: DiscoveryMedia): Set<String> = valuesOf(item)

    override fun optionLabel(value: String): String = display(value)
}

/**
 * A two-ended numeric rule.
 *
 * Missing data is tracked separately from a mismatch: an unrated title is not a
 * title that failed the score filter, and the deck says so instead of silently
 * deleting it. See [DiscoveryFilterState.match].
 */
class RangeFilterSpec(
    override val id: DiscoveryFilterId,
    override val label: String,
    override val group: DiscoveryFilterGroup,
    override val missingNoun: String,
    private val valueOf: (DiscoveryMedia) -> Int?
) : DiscoveryFilterSpec {
    override val control: DiscoveryFilterControl = DiscoveryFilterControl.RANGE

    override fun value(item: DiscoveryMedia): Int? = valueOf(item)

    override fun bounds(items: List<DiscoveryMedia>): IntRange {
        val values = items.mapNotNull(valueOf)
        if (values.isEmpty()) return IntRange.EMPTY
        return values.min()..values.max()
    }
}

/**
 * A range over complete calendar dates, stored as epoch-day integers.
 *
 * AniList dates are fuzzy: a title may have only a year, or a month and year.
 * Those values are deliberately reported as unknown rather than coerced to the
 * first of the month - a "January 1" range must not claim to know a day AniList
 * never supplied. Completeness is decided by `DiscoveryMedia` before the value
 * reaches this spec.
 */
class DateFilterSpec(
    override val id: DiscoveryFilterId,
    override val label: String,
    override val group: DiscoveryFilterGroup,
    override val missingNoun: String,
    private val valueOf: (DiscoveryMedia) -> Int?
) : DiscoveryFilterSpec {
    override val control: DiscoveryFilterControl = DiscoveryFilterControl.DATE_RANGE

    override fun value(item: DiscoveryMedia): Int? = valueOf(item)

    override fun bounds(items: List<DiscoveryMedia>): IntRange {
        val values = items.mapNotNull(valueOf)
        if (values.isEmpty()) return IntRange.EMPTY
        return values.min()..values.max()
    }

    override fun rangeLabel(range: IntRange): String =
        "${formatDiscoveryDate(range.first)} – ${formatDiscoveryDate(range.last)}"
}

/** A stable, English date label for summaries and tests. */
fun formatDiscoveryDate(epochDay: Int): String =
    runCatching {
        LocalDate.ofEpochDay(epochDay.toLong()).format(DATE_FORMAT)
    }.getOrDefault(epochDay.toString())

private val DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/**
 * The active filter selection for one media type.
 *
 * Absent entries mean "no constraint", not "empty selection": a range that is
 * absent is different from a range that happens to equal the pool's bounds, and
 * only the sheet decides when the two are equivalent.
 */
data class DiscoveryFilterState(
    val choices: Map<DiscoveryFilterId, Set<String>> = emptyMap(),
    val ranges: Map<DiscoveryFilterId, IntRange> = emptyMap(),
    val genreMatch: GenreMatchMode = GenreMatchMode.ANY,
    /**
     * Whether titles with a missing numeric fact should pass.
     *
     * Off by default. Turning it on is an explicit, explained relaxation - the
     * sheet and the no-results panel always say that it includes titles AniList
     * has no value for, rather than pretending the value matched.
     */
    val includeUnknown: Boolean = false
) {
    val isEmpty: Boolean
        get() = choices.values.all { it.isEmpty() } && ranges.isEmpty()

    fun choices(id: DiscoveryFilterId): Set<String> = choices[id].orEmpty()

    fun range(id: DiscoveryFilterId): IntRange? = ranges[id]

    fun withChoice(id: DiscoveryFilterId, values: Set<String>): DiscoveryFilterState {
        val cleaned = values.filter { it.isNotBlank() }.toSet()
        return copy(
            choices = if (cleaned.isEmpty()) choices - id else choices + (id to cleaned)
        )
    }

    fun withRange(id: DiscoveryFilterId, range: IntRange?): DiscoveryFilterState =
        copy(ranges = if (range == null) ranges - id else ranges + (id to range))

    fun cleared(): DiscoveryFilterState = DiscoveryFilterState()

    fun activeCount(specs: List<DiscoveryFilterSpec>): Int {
        val rules = specs.count { it.isActive(this) }
        val missingData = includeUnknown && specs.any {
            it.control != DiscoveryFilterControl.CHOICES && it.isActive(this)
        }
        return rules + if (missingData) 1 else 0
    }

    fun summary(specs: List<DiscoveryFilterSpec>): List<FilterSummary> = buildList {
        specs.forEach { spec ->
            if (!spec.isActive(this@DiscoveryFilterState)) return@forEach
            when (spec.control) {
                DiscoveryFilterControl.CHOICES -> {
                    val selected = choices(spec.id)
                    if (selected.isNotEmpty()) {
                        val label = if (spec.id == DiscoveryFilterId.GENRE) {
                            "Genres (${genreMatch.label.lowercase(Locale.ROOT)})"
                        } else {
                            spec.label
                        }
                        add(
                            FilterSummary(
                                label = label,
                                value = selected.sorted().joinToString(", ") { spec.optionLabel(it) }
                            )
                        )
                    }
                }

                DiscoveryFilterControl.RANGE, DiscoveryFilterControl.DATE_RANGE -> {
                    val range = range(spec.id) ?: return@forEach
                    add(
                        FilterSummary(
                            label = spec.label,
                            value = spec.rangeLabel(range)
                        )
                    )
                }
            }
        }
        if (includeUnknown && specs.any {
                it.control != DiscoveryFilterControl.CHOICES &&
                    it.isActive(this@DiscoveryFilterState)
            }
        ) {
            add(FilterSummary("Missing data", "Included"))
        }
    }

    /**
     * Evaluates every active rule.
     *
     * A genre selection is the one rule with two modes. With [GenreMatchMode.ALL]
     * a title missing one selected genre genuinely fails; with ANY it only needs
     * one. Tags are always ANY: a title carrying every selected tag is a much
     * narrower request than a reader means by a tag chip.
     */
    fun match(item: DiscoveryMedia, specs: List<DiscoveryFilterSpec>): FilterMatch =
        matchActive(item, specs.filter { it.isActive(this) })

    /**
     * Evaluates a pre-filtered active rule set.
     *
     * Split out so [matching] can decide which specs are active once for the
     * whole pool instead of once per title. The List page can hold two thousand
     * Planning entries; a filter slider used to re-walk every spec for each one.
     */
    internal fun matchActive(
        item: DiscoveryMedia,
        activeSpecs: List<DiscoveryFilterSpec>
    ): FilterMatch {
        val failed = mutableSetOf<DiscoveryFilterId>()
        val unknown = mutableSetOf<DiscoveryFilterId>()
        activeSpecs.forEach { spec ->
            when (spec.control) {
                DiscoveryFilterControl.CHOICES -> {
                    val selected = choices(spec.id)
                    if (selected.isEmpty()) return@forEach
                    val values = spec.values(item)
                    val matches = when {
                        spec.excludes -> values.none { it in selected }
                        spec.id == DiscoveryFilterId.GENRE &&
                            genreMatch == GenreMatchMode.ALL -> values.containsAll(selected)
                        else -> values.any { it in selected }
                    }
                    if (!matches) failed += spec.id
                }

                DiscoveryFilterControl.RANGE, DiscoveryFilterControl.DATE_RANGE -> {
                    val range = range(spec.id) ?: return@forEach
                    val value = spec.value(item)
                    when {
                        value == null -> unknown += spec.id
                        value !in range -> failed += spec.id
                    }
                }
            }
        }
        return FilterMatch(
            failed = failed,
            unknown = unknown,
            includeUnknown = includeUnknown
        )
    }
}

/** The pool after filters, with missing facts handled by the state's own policy. */
fun List<DiscoveryMedia>.matching(
    filters: DiscoveryFilterState,
    specs: List<DiscoveryFilterSpec>
): List<DiscoveryMedia> {
    val active = specs.filter { it.isActive(filters) }
    return filter { filters.matchActive(it, active).passes }
}

/** The top values for a chip filter, by frequency then name. */
internal fun topValues(
    items: List<DiscoveryMedia>,
    limit: Int,
    valuesOf: (DiscoveryMedia) -> List<String>
): List<String> = items
    .flatMap(valuesOf)
    .filter { it.isNotBlank() }
    .groupingBy { it }
    .eachCount()
    .entries
    .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    .take(limit)
    .map { it.key }
