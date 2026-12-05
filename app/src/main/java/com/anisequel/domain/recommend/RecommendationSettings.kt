package com.anisequel.domain.recommend

/**
 * How the results are ordered.
 *
 * The reference only ever sorted by similarity. Every other order is an
 * addition and is applied *after* the scoring rule, never folded into it: the
 * similarity percentage on a card must always mean the same 60/40 measurement
 * regardless of which order the reader picked.
 */
enum class RecommendationSort(val label: String) {
    SIMILARITY("Best match"),
    SCORE("Highest score"),
    POPULARITY("Most popular"),
    MATCH_COUNT("Most shared traits"),

    /**
     * A hybrid for library discovery: similarity still leads, but a well-rated,
     * reasonably popular title can outrank a marginally closer match. The
     * percentage on the card remains the measured similarity, never this order's
     * score; see [RecommendationEngine].
     */
    BALANCED("Best balance")
}

/**
 * The knobs the reader can turn on the engine, with the reference defaults.
 *
 * Defaults are the reference's: a minimum score of 60, its "at least 30%
 * similar" cut-off, ten results, and sequels filtered out. Keeping them as
 * constants rather than numbers written at call sites is what lets a test pin
 * the original behaviour.
 */
data class RecommendationSettings(
    val minScore: Double = DEFAULT_MIN_SCORE,
    val minSimilarityPercentage: Double = DEFAULT_MIN_SIMILARITY_PERCENTAGE,
    val limit: Int = DEFAULT_LIMIT,
    val excludeSequels: Boolean = true,
    val sort: RecommendationSort = RecommendationSort.SIMILARITY,
    /**
     * Skip titles already anywhere on the viewer's AniList list. On by default:
     * a recommendation screen whose first page is the library the reader just
     * left is not discovery. The candidate query still carries their status so a
     * reader who turns this off sees an honest "on your list" badge.
     */
    val excludeLibrary: Boolean = true,
    /**
     * Spread the top page across different genre/tag clusters instead of letting
     * one very close neighbour fill it. Only applied to the library target and
     * to the two similarity-led orders, where it cannot contradict "Highest
     * score" or "Most popular".
     */
    val diversify: Boolean = true
) {
    /** Clamps values that could only arrive from a hand-edited stored copy. */
    fun sanitized(): RecommendationSettings = copy(
        minScore = minScore.coerceIn(0.0, 100.0),
        minSimilarityPercentage = minSimilarityPercentage.coerceIn(0.0, 100.0),
        limit = limit.coerceIn(MIN_LIMIT, MAX_LIMIT)
    )

    companion object {
        /** `get_similar_anime(min_score=60)`. */
        const val DEFAULT_MIN_SCORE = 60.0

        /** `if overall_similarity > 0.3`. */
        const val DEFAULT_MIN_SIMILARITY_PERCENTAGE = 30.0

        /** `get_similar_anime(limit=10)`. */
        const val DEFAULT_LIMIT = 10

        const val MIN_LIMIT = 1
        const val MAX_LIMIT = 50

        val Default = RecommendationSettings()
    }
}
