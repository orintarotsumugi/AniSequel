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
        candidateTags: Set<String>
    ): SimilarityBreakdown {
        val sharedGenres = targetGenres.intersect(candidateGenres).sorted()
        val sharedTags = targetTags.intersect(candidateTags).sorted()

        val genreSimilarity = if (targetGenres.isEmpty()) {
            0.0
        } else {
            sharedGenres.size.toDouble() / targetGenres.size
        }
        val tagSimilarity = if (targetTags.isEmpty()) {
            0.0
        } else {
            sharedTags.size.toDouble() / targetTags.size
        }

        return SimilarityBreakdown(
            genreSimilarity = genreSimilarity,
            tagSimilarity = tagSimilarity,
            overall = genreSimilarity * weights.genre + tagSimilarity * weights.tag,
            sharedGenres = sharedGenres,
            sharedTags = sharedTags
        )
    }
}
