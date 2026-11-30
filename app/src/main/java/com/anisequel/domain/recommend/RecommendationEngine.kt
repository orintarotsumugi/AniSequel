package com.anisequel.domain.recommend

/**
 * The reference recommendation rule, reproduced as a pure function.
 *
 * This is `get_similar_anime()` from `src/tools.py` of `LeoRigasaki/Anime-dataset`,
 * with the same order of operations and the same thresholds:
 *
 *  1. never the seed itself;
 *  2. adult content excluded (unconditionally — see below);
 *  3. the candidate's score must be at least [RecommendationSettings.minScore];
 *  4. at least one shared genre;
 *  5. likely sequels skipped by the two-shared-title-words heuristic;
 *  6. genre 60% + tag 40%, and the raw score must be *above* the similarity floor;
 *  7. descending similarity, then the requested limit.
 *
 * ## The one deliberate difference from the reference
 *
 * `get_similar_anime(include_adult=True)` defaults to *including* adult titles.
 * AniSequel never does, and this engine exposes no way to: [DatasetAnime.isAdult]
 * is checked before any other rule. The prompt for this feature is explicit that
 * server-side filtering must hold, so the client repeats it rather than trusting
 * a query parameter.
 *
 * ## What is *not* reproduced
 *
 * `src/recommend_anime.py` is an older, different ranking (`final_score`,
 * priority tiers, shared-element proportions) that the reference repository
 * still ships. Mixing it in would produce percentages that mean something else.
 * Only `get_similar_anime()` is implemented here.
 */
class RecommendationEngine(
    private val similarityCalculator: SimilarityCalculator = SimilarityCalculator()
) {

    /**
     * Ranks [candidates] against [target].
     *
     * Returns an empty list when the target carries no genres and no tags: with
     * nothing to measure, "at least one shared genre" is unsatisfiable and every
     * similarity would be 0. A caller showing that as "no results" is honest;
     * showing every title at 0% is not.
     */
    fun rank(
        target: RecommendationTarget,
        candidates: List<DatasetAnime>,
        settings: RecommendationSettings = RecommendationSettings.Default,
        filters: RecommendationFilters = RecommendationFilters()
    ): List<RecommendationResult> {
        if (target.isEmpty) return emptyList()

        val effective = settings.sanitized()
        val targetGenres = RecommendationText.normalizeAll(target.genres)
        val targetTags = RecommendationText.normalizeAll(target.tags)
        val targetTitleWords = RecommendationText.titleWords(target.title)
        val minimumOverall = effective.minSimilarityPercentage / 100.0

        val ranked = ArrayList<RecommendationResult>(candidates.size)
        for (candidate in candidates) {
            // The reference's first rule, and the only one no caller can relax.
            if (candidate.isAdult) continue

            if (target.seedAnimeId != null && candidate.id == target.seedAnimeId) continue
            if (!filters.matches(candidate)) continue

            val score = candidate.score ?: 0.0
            if (score < effective.minScore) continue

            if (effective.excludeSequels && isLikelyRelated(targetTitleWords, candidate.title)) {
                continue
            }

            val breakdown = similarityCalculator.score(
                targetGenres = targetGenres,
                targetTags = targetTags,
                candidateGenres = RecommendationText.normalizeAll(candidate.genres),
                candidateTags = RecommendationText.normalizeAll(candidate.tags)
            )

            // `if not shared_genres: continue` — a shared tag alone is not enough.
            if (!breakdown.hasSharedGenre) continue

            // `if overall_similarity > 0.3` — strict, and on the raw fraction.
            if (breakdown.overall <= minimumOverall) continue

            ranked.add(
                RecommendationResult(
                    anime = candidate,
                    similarity = breakdown,
                    explanation = MatchExplanation.describe(breakdown, target.title)
                )
            )
        }

        return ranked
            .sortedWith(comparatorFor(effective.sort))
            .take(effective.limit)
    }

    /**
     * The reference's sequel heuristic: two or more shared title words.
     *
     * "Solo Leveling Season 2" shares "solo" and "leveling" with "Solo Leveling",
     * so it is skipped. It is a heuristic and it over-matches — a film and a
     * series called "Perfect Blue" would collide if they were two words — which is
     * why it stays switchable through [RecommendationSettings.excludeSequels].
     */
    private fun isLikelyRelated(targetWords: Set<String>, candidateTitle: String?): Boolean {
        if (targetWords.isEmpty()) return false
        val candidateWords = RecommendationText.titleWords(candidateTitle)
        if (candidateWords.isEmpty()) return false
        var shared = 0
        for (word in targetWords) {
            if (word in candidateWords) {
                shared++
                if (shared >= RELATED_TITLE_WORD_THRESHOLD) return true
            }
        }
        return false
    }

    /**
     * Orders one page of already-scored results.
     *
     * Every arm falls back to similarity and then to the dataset id, so the order
     * is total: without the final key, two 90.0% matches with the same score could
     * swap places between two identical requests, which looks like the list
     * reshuffling itself during pagination.
     */
    private fun comparatorFor(sort: RecommendationSort): Comparator<RecommendationResult> =
        when (sort) {
            RecommendationSort.SIMILARITY ->
                compareByDescending<RecommendationResult> { it.similarity.overall }
                    .thenBy { it.anime.id }

            RecommendationSort.SCORE ->
                compareByDescending<RecommendationResult> { it.anime.score ?: 0.0 }
                    .thenByDescending { it.similarity.overall }
                    .thenBy { it.anime.id }

            RecommendationSort.POPULARITY ->
                compareByDescending<RecommendationResult> { it.anime.popularity ?: 0 }
                    .thenByDescending { it.similarity.overall }
                    .thenBy { it.anime.id }

            RecommendationSort.MATCH_COUNT ->
                compareByDescending<RecommendationResult> { it.similarity.sharedGenres.size }
                    .thenByDescending { it.similarity.sharedTags.size }
                    .thenByDescending { it.similarity.overall }
                    .thenBy { it.anime.id }
        }

    private companion object {
        /** `len(target_title_words.intersection(anime_title_words)) >= 2`. */
        const val RELATED_TITLE_WORD_THRESHOLD = 2
    }
}
