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
        val currentCount = items.matching(filters, specs).size
        if (currentCount > 0) return emptyList()

        val candidates = mutableListOf<FilterSuggestion>()

        fun add(proposal: FilterProposal) {
            if (proposal.filters == filters) return
            val count = items.matching(proposal.filters, specs).size
            if (count <= currentCount) return
            // The same resulting state can be reached by two routes (for
            // example, clearing the only selected genre and clearing all
            // genres). Keep the first, which is the most specific wording.
            if (candidates.any { it.filters == proposal.filters }) return
            candidates += FilterSuggestion(
                title = proposal.title,
                detail = proposal.detail,
                filters = proposal.filters,
                matchingCount = count
            )
        }

        val proposals = buildList {
            missingDetailsProposal(items, filters, specs)?.let { add(it) }
            addAll(genreProposals(filters))
            addAll(choiceProposals(filters, specs))
            addAll(rangeProposals(items, filters, specs))
        }
        proposals.forEach { add(it) }

        return candidates
            .sortedWith(
                compareByDescending<FilterSuggestion> { it.matchingCount }
                    .thenBy { it.title }
            )
            .take(limit)
    }

    private fun missingDetailsProposal(
        items: List<DiscoveryMedia>,
        filters: DiscoveryFilterState,
        specs: List<DiscoveryFilterSpec>
    ): FilterProposal? {
        if (filters.includeUnknown) return null
        val candidate = filters.copy(includeUnknown = true)
        val count = items.matching(candidate, specs).size
        if (count == 0) return null
        val nouns = specs
            .filter {
                it.control != DiscoveryFilterControl.CHOICES && it.isActive(filters)
            }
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
        return FilterProposal(
            title = "Include titles with missing details",
            detail = detail,
            filters = candidate
        )
    }

    private fun genreProposals(filters: DiscoveryFilterState): List<FilterProposal> {
        val selected = filters.choices(DiscoveryFilterId.GENRE)
        return buildList {
            if (filters.genreMatch == GenreMatchMode.ALL && selected.size > 1) {
                add(
                    FilterProposal(
                        title = "Match any selected genre",
                        detail = "A title would only need one of your ${selected.size} genres.",
                        filters = filters.copy(genreMatch = GenreMatchMode.ANY)
                    )
                )
            }
            selected.forEach { genre ->
                add(
                    FilterProposal(
                        title = "Remove the $genre genre",
                        detail = "Keep every other filter, but stop requiring $genre.",
                        filters = filters.withChoice(
                            DiscoveryFilterId.GENRE,
                            selected - genre
                        )
                    )
                )
            }
            if (selected.size > 1) {
                add(
                    FilterProposal(
                        title = "Clear all genres",
                        detail = "Keep the rest of your filters, including tags.",
                        filters = filters.withChoice(DiscoveryFilterId.GENRE, emptySet())
                    )
                )
            }
        }
    }

    private fun choiceProposals(
        filters: DiscoveryFilterState,
        specs: List<DiscoveryFilterSpec>
    ): List<FilterProposal> = buildList {
        val tags = filters.choices(DiscoveryFilterId.TAG)
        if (tags.isNotEmpty()) {
            add(
                FilterProposal(
                    title = "Clear the tag filter",
                    detail = if (tags.size == 1) {
                        "Stop requiring the ${tags.first()} tag."
                    } else {
                        // Tags match ANY, so "all selected tags" was a claim the
                        // engine never made and sent readers looking for a mode
                        // switch that does not exist.
                        "Stop requiring any of the ${tags.size} selected tags."
                    },
                    filters = filters.withChoice(DiscoveryFilterId.TAG, emptySet())
                )
            )
        }
        specs
            .filter { it.control == DiscoveryFilterControl.CHOICES }
            .filter { it.id != DiscoveryFilterId.GENRE && it.id != DiscoveryFilterId.TAG }
            .filter { filters.choices(it.id).isNotEmpty() }
            .forEach { spec ->
                val label = spec.label.lowercase(Locale.ROOT)
                if (spec.excludes) {
                    val noun = spec.label.removePrefix("Exclude ").lowercase(Locale.ROOT)
                    add(
                        FilterProposal(
                            title = "Stop excluding $noun",
                            detail = "Keep the rest of your filters and allow those $noun again.",
                            filters = filters.withChoice(spec.id, emptySet())
                        )
                    )
                } else {
                    add(
                        FilterProposal(
                            title = "Clear the $label filter",
                            detail = "Keep the rest of your filters and include every $label.",
                            filters = filters.withChoice(spec.id, emptySet())
                        )
                    )
                }
            }
    }

    private fun rangeProposals(
        items: List<DiscoveryMedia>,
        filters: DiscoveryFilterState,
        specs: List<DiscoveryFilterSpec>
    ): List<FilterProposal> = buildList {
        specs
            .filter { it.control != DiscoveryFilterControl.CHOICES }
            .forEach { spec ->
                val range = filters.range(spec.id) ?: return@forEach
                val bounds = spec.bounds(items)
                if (bounds.first > bounds.last) return@forEach
                val widened = minOf(bounds.first, range.first)..maxOf(bounds.last, range.last)
                if (widened == range) return@forEach
                val label = spec.label.lowercase(Locale.ROOT)
                add(
                    FilterProposal(
                        title = "Widen the $label range",
                        detail = "Include every $label in your Planning list " +
                            "(${spec.rangeLabel(widened)}).",
                        filters = filters.withRange(spec.id, widened)
                    )
                )
            }
    }

    private data class FilterProposal(
        val title: String,
        val detail: String,
        val filters: DiscoveryFilterState
    )

    private fun countPhrase(count: Int): String =
        if (count == 1) "1 title" else "$count titles"
}
