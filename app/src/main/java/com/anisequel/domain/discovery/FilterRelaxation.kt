package com.anisequel.domain.discovery

import java.util.Locale

/**
 * One explicit way out of a zero-result filter combination.
 *
 * [filters] is a complete candidate state, not a patch. The sheet shows the
 * suggestion and applies it only when the reader taps it; nothing here mutates
 * the active filters, and dismissing the panel leaves the original selection
 * exactly as it was.
 */
data class FilterSuggestion(
    val title: String,
    val detail: String,
    val filters: DiscoveryFilterState,
    val matchingCount: Int
)

/**
 * Computes filter relaxations against the real Planning pool.
 *
 * The old failure mode this avoids is a generic "try fewer filters" line: it is
 * advice the reader cannot act on and it is often wrong, because the constraint
 * that emptied the list may be one of eight. Every suggestion here is a concrete
 * state change that has been evaluated against the current pool, and its count
 * is the number of titles that would actually appear.
 *
 * Missing metadata is explained separately from a mismatch. A title with no
 * episode count is excluded by an episode range, but calling it a mismatch would
 * imply AniList said it was outside the range. The "include missing details"
 * suggestion says what it really is.
 */
object FilterRelaxation {
    fun suggest(
        items: List<DiscoveryMedia>,
        filters: DiscoveryFilterState,
        specs: List<DiscoveryFilterSpec>,
        limit: Int = 5
    ): List<FilterSuggestion> {
        if (items.isEmpty()) return emptyList()
        val currentCount = items.count { filters.match(it, specs).passes }
        if (currentCount > 0) return emptyList()

        val candidates = mutableListOf<FilterSuggestion>()

        fun add(
            title: String,
            detail: String,
            candidate: DiscoveryFilterState
        ) {
            if (candidate == filters) return
            val count = items.count { candidate.match(it, specs).passes }
            if (count <= currentCount) return
            // The same resulting state can be reached by two routes (for
            // example, clearing the only selected genre and clearing all
            // genres). Keep the first, which is the most specific wording.
            if (candidates.any { it.filters == candidate }) return
            candidates += FilterSuggestion(
                title = title,
                detail = detail,
                filters = candidate,
                matchingCount = count
            )
        }

        if (!filters.includeUnknown) {
            val candidate = filters.copy(includeUnknown = true)
            val count = items.count { candidate.match(it, specs).passes }
            if (count > 0) {
                val nouns = specs
                    .filter { it.control == DiscoveryFilterControl.RANGE && it.isActive(filters) }
                    .filter { spec -> items.any { spec.value(it) == null } }
                    .map { it.missingNoun ?: it.label.lowercase(Locale.ROOT) }
                    .distinct()
                val detail = if (nouns.isEmpty()) {
                    countPhrase(count) + " would match once missing values are allowed."
                } else {
                    val verb = if (count == 1) "has" else "have"
                    countPhrase(count) + " $verb no " +
                        nouns.joinToString(" or ") +
                        " listed, so the filters were leaving them out."
                }
                candidates += FilterSuggestion(
                    title = "Include titles with missing details",
                    detail = detail,
                    filters = candidate,
                    matchingCount = count
                )
            }
        }

        val selectedGenres = filters.choices(DiscoveryFilterId.GENRE)
        if (filters.genreMatch == GenreMatchMode.ALL && selectedGenres.size > 1) {
            add(
                title = "Match any selected genre",
                detail = "A title would only need one of your ${selectedGenres.size} genres.",
                candidate = filters.copy(genreMatch = GenreMatchMode.ANY)
            )
        }
        selectedGenres.forEach { genre ->
            add(
                title = "Remove the $genre genre",
                detail = "Keep every other filter, but stop requiring $genre.",
                candidate = filters.withChoice(
                    DiscoveryFilterId.GENRE,
                    selectedGenres - genre
                )
            )
        }
        if (selectedGenres.size > 1) {
            add(
                title = "Clear all genres",
                detail = "Keep the rest of your filters, including tags.",
                candidate = filters.withChoice(DiscoveryFilterId.GENRE, emptySet())
            )
        }

        val selectedTags = filters.choices(DiscoveryFilterId.TAG)
        if (selectedTags.isNotEmpty()) {
            add(
                title = "Clear the tag filter",
                detail = if (selectedTags.size == 1) {
                    "Stop requiring the ${selectedTags.first()} tag."
                } else {
                    "Stop requiring all ${selectedTags.size} selected tags."
                },
                candidate = filters.withChoice(DiscoveryFilterId.TAG, emptySet())
            )
        }

        specs.forEach { spec ->
            if (spec.control != DiscoveryFilterControl.CHOICES) return@forEach
            if (spec.id == DiscoveryFilterId.GENRE || spec.id == DiscoveryFilterId.TAG) {
                return@forEach
            }
            if (filters.choices(spec.id).isEmpty()) return@forEach
            add(
                title = "Clear the ${spec.label.lowercase(Locale.ROOT)} filter",
                detail = "Keep the rest of your filters and include every ${spec.label.lowercase(Locale.ROOT)}.",
                candidate = filters.withChoice(spec.id, emptySet())
            )
        }

        specs.forEach { spec ->
            if (spec.control != DiscoveryFilterControl.RANGE) return@forEach
            val range = filters.range(spec.id) ?: return@forEach
            val bounds = spec.bounds(items)
            if (bounds.first > bounds.last) return@forEach
            val widened = minOf(bounds.first, range.first)..maxOf(bounds.last, range.last)
            if (widened == range) return@forEach
            add(
                title = "Widen the ${spec.label.lowercase(Locale.ROOT)} range",
                detail = "Include every ${spec.label.lowercase(Locale.ROOT)} in your Planning list " +
                    "(${widened.first}–${widened.last}).",
                candidate = filters.withRange(spec.id, widened)
            )
        }

        return candidates
            .sortedWith(
                compareByDescending<FilterSuggestion> { it.matchingCount }
                    .thenBy { it.title }
            )
            .take(limit)
    }

    private fun countPhrase(count: Int): String =
        if (count == 1) "1 title" else "$count titles"
}
