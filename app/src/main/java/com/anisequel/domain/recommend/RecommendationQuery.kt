package com.anisequel.domain.recommend

/**
 * The values the dataset offers for each filter, as the backend reports them.
 *
 * Fetched, never hardcoded: the reference dataset is refreshed daily, so a
 * hardcoded genre list would drift from the rows it is meant to filter. Every
 * list here is sorted by the mapping layer for stable chip order.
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
        get() = genres.isEmpty() && tags.isEmpty() && types.isEmpty() && sources.isEmpty()

    companion object {
        val Empty = RecommendationFilterOptions()
    }
}

/** Which of the two discovery modes the screen is in. */
enum class RecommendationMode(val label: String) {
    /** Similar to one chosen title: its genres and tags are the target. */
    SEED("By anime"),

    /** Built from manually chosen genres and tags. */
    TASTE("By my taste")
}

/**
 * The genres and tags a recommendation is measured against.
 *
 * For [RecommendationMode.SEED] the backend echoes the seed row's own values;
 * for [RecommendationMode.TASTE] it echoes the preferences the app sent. Either
 * way the app scores candidates from this data with [SimilarityCalculator], so
 * the percentage on a card is always derived from values the app can show.
 */
data class RecommendationTarget(
    val seedAnimeId: Int? = null,
    /** The seed's romanised title, used for the display line and the sequel heuristic. */
    val title: String? = null,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = genres.isEmpty() && tags.isEmpty()
}

/**
 * One request to the recommendation service.
 *
 * The target is described only for [RecommendationMode.TASTE]: in seed mode the
 * backend owns the seed row, and sending its genres back to it would let a stale
 * copy on the device overwrite the dataset's current one.
 */
data class RecommendationQuery(
    val seedAnimeId: Int? = null,
    val tasteGenres: List<String> = emptyList(),
    val tasteTags: List<String> = emptyList(),
    val settings: RecommendationSettings = RecommendationSettings.Default,
    val filters: RecommendationFilters = RecommendationFilters(),
    val offset: Int = 0
)

/** One page of ranked recommendations, plus what the ranking was measured against. */
data class RecommendationPage(
    val target: RecommendationTarget,
    val items: List<RecommendationResult>,
    val total: Int,
    /** The server offset this page was requested at. */
    val offset: Int,
    /**
     * The offset of the *next* server page.
     *
     * Not [offset] plus [items]. The engine may drop candidates the service
     * returned (no shared genre, adult, below a floor), so adding the visible
     * rows would ask for an overlapping page and could never reach the end of a
     * heavily filtered result set. The repository records the raw candidate
     * count here before local ranking.
     */
    val nextOffset: Int = offset + items.size,
    val datasetVersion: String? = null
) {
    val hasMore: Boolean get() = nextOffset < total
}
