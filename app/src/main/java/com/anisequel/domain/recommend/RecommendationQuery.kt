package com.anisequel.domain.recommend

/**
 * The values the recommendation filter sheet offers.
 *
 * Genres are AniList's fixed genre list; tags come from its own tag collection,
 * fetched once and cached because AniList adds tags over time. Formats, sources,
 * seasons, statuses and countries are AniList enums. Every list is sorted by the
 * repository for stable chip order.
 */
data class RecommendationFilterOptions(
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    val seasons: List<String> = emptyList(),
    val years: List<Int> = emptyList(),
    val studios: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val ratings: List<String> = emptyList(),
    val dataSources: List<String> = emptyList()
) {
    val isEmpty: Boolean
        get() = genres.isEmpty() && tags.isEmpty() && types.isEmpty() && sources.isEmpty() &&
            seasons.isEmpty() && years.isEmpty() && studios.isEmpty() && statuses.isEmpty() &&
            countries.isEmpty() && ratings.isEmpty() && dataSources.isEmpty()

    companion object {
        val Empty = RecommendationFilterOptions()
    }
}

/** Which of the three discovery modes the screen is in. */
enum class RecommendationMode(val label: String) {
    /** Similar to one chosen title: its genres and tags are the target. */
    SEED("By anime"),

    /** Built from manually chosen genres and tags. */
    TASTE("By my taste"),

    /**
     * Built on the device from the viewer's own AniList list.
     *
     * This is the one mode with no values to pick: the library is already the
     * opinion, and the repository reads it through the same authenticated
     * AniList client every other screen uses. It was added because the manual
     * mode could only represent the genres and tags a reader remembered to tap,
     * not the scores and completion history that say which of them they actually
     * finish.
     */
    LIBRARY("My library")
}

/**
 * The genres and tags a recommendation is measured against.
 *
 * For [RecommendationMode.SEED] the repository fills it from the seed's AniList
 * record; for [RecommendationMode.TASTE] from the chips the reader picked; for
 * [RecommendationMode.LIBRARY] from the weighted traits of their own list. The
 * app scores every candidate from this data with [SimilarityCalculator], so the
 * percentage on a card is always derived from values the app can show.
 */
data class RecommendationTarget(
    val seedAnimeId: Int? = null,
    /** The seed's romanised title, used for the display line and the sequel heuristic. */
    val title: String? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    /**
     * Per-trait importance for a library-derived target, normalised to 0..1.
     *
     * Empty in the manual and seed modes, where every chosen trait counts once.
     * The calculator uses the maps only when they are present, so the reference's
     * 60/40 count rule is untouched for the two modes that shipped first.
     */
    val genreWeights: Map<String, Double> = emptyMap(),
    val tagWeights: Map<String, Double> = emptyMap(),
    /** Main studios the profile leans toward; used for the reason line, not the denominator. */
    val studios: List<String> = emptyList(),
    /** A truthful sentence describing where the target came from, when there is one. */
    val basis: String? = null,
    /** True only for [RecommendationMode.LIBRARY], so local-only policies can opt in. */
    val fromLibrary: Boolean = false
) {
    val isEmpty: Boolean get() = genres.isEmpty() && tags.isEmpty()
}

/**
 * One local recommendation request.
 *
 * The target is not repeated here: the repository resolves it from the seed id,
 * these taste lists, or [fromLibrary], and the page returns the target it
 * actually used. That keeps the displayed target and the measured target the
 * same value instead of two copies that can drift.
 */
data class RecommendationQuery(
    val seedAnimeId: Int? = null,
    val tasteGenres: List<String> = emptyList(),
    val tasteTags: List<String> = emptyList(),
    val settings: RecommendationSettings = RecommendationSettings.Default,
    val filters: RecommendationFilters = RecommendationFilters(),
    val offset: Int = 0,
    /**
     * Build the target from the viewer's AniList list instead of the two lists
     * above. Explicit rather than inferred from empty values: a manual mode with
     * nothing selected must stay an error, not silently become "use my library".
     */
    val fromLibrary: Boolean = false
)

/** One page of ranked recommendations, plus what the ranking was measured against. */
data class RecommendationPage(
    val target: RecommendationTarget,
    val items: List<RecommendationResult>,
    /** How many rows survived the whole local ranking. */
    val total: Int,
    /** The rank offset this page was sliced at. */
    val offset: Int,
    /**
     * The rank offset of the next page.
     *
     * "Load more" reuses the ranking that produced the previous page, so this
     * offset refers to the same ordered list. [offset] plus [items] would be
     * wrong when a page returned no rows; the repository then reports the end of
     * the ranking instead of asking for the same empty slice forever.
     */
    val nextOffset: Int = offset + items.size
) {
    val hasMore: Boolean get() = nextOffset < total
}
