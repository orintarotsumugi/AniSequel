package com.anisequel.domain.recommend

/**
 * The reference weighting: genres 60%, tags 40%.
 *
 * Written as data rather than two literals inside the calculation so a test can
 * state the rule it is checking and so the weights are one fact rather than a
 * pair that drifts.
 */
data class RecommendationWeights(
    val genre: Double = DEFAULT_GENRE_WEIGHT,
    val tag: Double = DEFAULT_TAG_WEIGHT
) {
    companion object {
        const val DEFAULT_GENRE_WEIGHT = 0.60
        const val DEFAULT_TAG_WEIGHT = 0.40
    }
}

/**
 * One candidate measured against the recommendation target.
 *
 * [overall] is the raw 0..1 fraction the reference thresholds, and
 * [percentage] is the rounded number a card prints. Both are kept: applying the
 * 30% rule to the rounded value would let a 29.96% match through (it rounds to
 * 30.0) while the reference rejects it.
 */
data class SimilarityBreakdown(
    val genreSimilarity: Double,
    val tagSimilarity: Double,
    val overall: Double,
    val sharedGenres: List<String>,
    val sharedTags: List<String>
) {
    /** 0–100, one decimal place, as the reference rounds it. */
    val percentage: Double get() = RecommendationText.roundPercentage(overall * 100.0)

    val hasSharedGenre: Boolean get() = sharedGenres.isNotEmpty()
}

/**
 * The similarity calculation itself.
 *
 * Pure, allocation-light and free of Android, so the exact arithmetic the
 * reference uses is testable on the JVM:
 *
 *     genre = shared genres / target genres
 *     tag   = shared tags   / target tags
 *     score = genre * 0.60 + tag * 0.40
 *
 * The denominators are the *target's* counts, not the candidate's — a title with
 * twenty tags does not score lower because it is verbose. Empty denominators
 * score zero instead of dividing by zero, and a target with no genres and no
 * tags therefore cannot produce a recommendation (see
 * [RecommendationEngine.rank]).
 */
class SimilarityCalculator(
    private val weights: RecommendationWeights = RecommendationWeights()
) {

    fun score(
        targetGenres: Set<String>,
        targetTags: Set<String>,
        candidateGenres: Set<String>,
        candidateTags: Set<String>,
        /**
         * Optional per-trait importance. Empty keeps the reference's count rule;
         * a library-derived target supplies normalised weights so a genre the
         * viewer scores highly counts more than one they merely finished.
         */
        targetGenreWeights: Map<String, Double> = emptyMap(),
        targetTagWeights: Map<String, Double> = emptyMap()
    ): SimilarityBreakdown {
        val sharedGenres = targetGenres.intersect(candidateGenres).sorted()
        val sharedTags = targetTags.intersect(candidateTags).sorted()

        val genreSimilarity = coverage(
            target = targetGenres,
            shared = sharedGenres,
            weights = targetGenreWeights
        )
        val tagSimilarity = coverage(
            target = targetTags,
            shared = sharedTags,
            weights = targetTagWeights
        )

        return SimilarityBreakdown(
            genreSimilarity = genreSimilarity,
            tagSimilarity = tagSimilarity,
            overall = genreSimilarity * weights.genre + tagSimilarity * weights.tag,
            sharedGenres = sharedGenres,
            sharedTags = sharedTags
        )
    }

    /**
     * Weighted coverage of the target, or the reference's plain count when no
     * weights were supplied. The denominator is always the target's own mass,
     * never the candidate's, so a verbose candidate cannot dilute its match.
     */
    private fun coverage(
        target: Set<String>,
        shared: List<String>,
        weights: Map<String, Double>
    ): Double {
        if (target.isEmpty()) return 0.0
        if (weights.isEmpty()) return shared.size.toDouble() / target.size
        val total = target.sumOf { name -> weights[name] ?: 1.0 }
        if (total <= 0.0) return 0.0
        val matched = shared.sumOf { name -> weights[name] ?: 1.0 }
        return (matched / total).coerceIn(0.0, 1.0)
    }
}
