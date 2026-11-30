package com.anisequel.domain.recommend

/**
 * The recommendation rule, as a pure function.
 *
 * The base is `get_similar_anime()` from `src/tools.py` of
 * `LeoRigasaki/Anime-dataset`, with its order of operations and thresholds:
 *
 *  1. never the seed itself;
 *  2. adult content excluded (unconditionally — see below);
 *  3. the candidate's score must be at least [RecommendationSettings.minScore];
 *  4. at least one shared genre when the target has genres (a tag-only
 *     target is allowed by the form, so it is measured on its tags);
 *  5. likely sequels skipped by the two-shared-title-words heuristic;
 *  6. genre 60% + tag 40%, and the raw score must be *above* the similarity floor;
 *  7. descending similarity, then the requested limit.
 *
 * ## What was added, and what was not
 *
 * The engine now also understands weighted traits for a library-derived target
 * and an optional diversity pass, but neither changes the meaning of the card's
 * percentage: weighting still answers "how much of the target's genre/tag mass
 * does this title cover", and diversity only reorders rows. The manual and seed
 * modes keep the original equal-count 60/40 rule because their weight maps are
 * empty.
 *
 * `src/recommend_anime.py` is an older, different ranking (`final_score`,
 * priority tiers, shared-element proportions) that the reference repository
 * still ships. It is deliberately not mixed in: its percentages measure
 * something else.
 *
 * ## The one deliberate difference from the reference
 *
 * `get_similar_anime(include_adult=True)` defaults to *including* adult titles.
 * AniSequel never does, and this engine exposes no way to: [DatasetAnime.isAdult]
 * is checked before any other rule. The AniList candidate query also always
 * carries `isAdult: false`, so the rule holds even before scoring.
 */
class RecommendationEngine(
    private val similarityCalculator: SimilarityCalculator = SimilarityCalculator()
) {

    /**
     * Ranks [candidates] against [target].
     *
     * Returns an empty list when the target carries no genres and no tags: with
     * nothing to measure every similarity would be 0. A caller showing that as
     * "no results" is honest; showing every title at 0% is not.
     */
    fun rank(
        target: RecommendationTarget,
        candidates: List<DatasetAnime>,
        settings: RecommendationSettings = RecommendationSettings.Default,
        filters: RecommendationFilters = RecommendationFilters()
    ): List<RecommendationResult> = rankAll(target, candidates, settings, filters)
        .take(settings.sanitized().limit)

    /**
     * The whole ranked set, before the page limit.
     *
     * Local discovery paginates the ranked list itself rather than asking a
     * service for another page, so the page size cannot be the ranking limit:
     * slicing a ten-row ranking at offset ten would make every page after the
     * first empty.
     */
    fun rankAll(
        target: RecommendationTarget,
        candidates: List<DatasetAnime>,
        settings: RecommendationSettings = RecommendationSettings.Default,
        filters: RecommendationFilters = RecommendationFilters()
    ): List<RecommendationResult> {
        if (target.isEmpty) return emptyList()

        val effective = settings.sanitized()
        val context = RankingContext(
            targetGenres = RecommendationText.normalizeAll(target.genres),
            targetTags = RecommendationText.normalizeAll(target.tags),
            targetTitleWords = RecommendationText.titleWords(target.title),
            minimumOverall = effective.minSimilarityPercentage / 100.0
        )
        val ranked = candidates.mapNotNull { candidate ->
            evaluate(candidate, target, effective, filters, context)
        }

        val ordered = ranked.sortedWith(comparatorFor(effective.sort))
        return if (
            target.fromLibrary &&
            effective.diversify &&
            (effective.sort == RecommendationSort.SIMILARITY || effective.sort == RecommendationSort.BALANCED)
        ) {
            diversify(
                ranked = ordered,
                useBalanced = effective.sort == RecommendationSort.BALANCED
            )
        } else {
            ordered
        }
    }

    /** One candidate through every rule, or null when it does not survive. */
    private fun evaluate(
        candidate: DatasetAnime,
        target: RecommendationTarget,
        settings: RecommendationSettings,
        filters: RecommendationFilters,
        context: RankingContext
    ): RecommendationResult? {
        // The reference's first rule, and the only one no caller can relax.
        if (candidate.isAdult) return null
        if (target.seedAnimeId != null && candidate.id == target.seedAnimeId) return null
        if (!filters.matches(candidate)) return null

        val score = candidate.score ?: 0.0
        if (score < settings.minScore) return null
        if (settings.excludeSequels && isLikelyRelated(context.targetTitleWords, candidate.title)) {
            return null
        }

        val breakdown = similarityCalculator.score(
            targetGenres = context.targetGenres,
            targetTags = context.targetTags,
            candidateGenres = RecommendationText.normalizeAll(candidate.genres),
            candidateTags = RecommendationText.normalizeAll(candidate.tags),
            targetGenreWeights = target.genreWeights,
            targetTagWeights = target.tagWeights
        )

        // `if not shared_genres: continue` — but only when the target
        // actually has genres. A tag-only target is allowed by the form
        // ("at least one genre or tag"), and applying the reference's gate
        // there made that form impossible to satisfy.
        if (context.targetGenres.isNotEmpty() && !breakdown.hasSharedGenre) return null

        // `if overall_similarity > 0.3` — strict, and on the raw fraction.
        if (breakdown.overall <= context.minimumOverall) return null

        // A studio is not part of the percentage; it is a second, separately
        // measured fact that can make the reason line specific when the
        // genres and tags are broad. Normalise the candidate once per row,
        // not once per target studio.
        val candidateStudios = RecommendationText.normalizeAll(candidate.studios)
        val sharedStudio = target.studios.firstOrNull { name ->
            RecommendationText.normalize(name) in candidateStudios
        }

        // The maths lower-cases traits so "Sci-Fi" and "sci-fi" match. The
        // card should not: AniList's display casing is what the reader
        // recognises, and "slice of life" reads like a bug next to a poster.
        // Rebuild only the visible lists from the target's original spelling;
        // the numbers above stay exactly as measured.
        val displayed = breakdown.copy(
            sharedGenres = breakdown.sharedGenres.map { normalized ->
                target.genres.firstOrNull {
                    RecommendationText.normalize(it) == normalized
                } ?: normalized
            },
            sharedTags = breakdown.sharedTags.map { normalized ->
                target.tags.firstOrNull {
                    RecommendationText.normalize(it) == normalized
                } ?: normalized
            }
        )

        return RecommendationResult(
            anime = candidate,
            similarity = displayed,
            explanation = MatchExplanation.describe(
                result = displayed,
                targetTitle = target.title,
                basis = target.basis,
                sharedStudio = sharedStudio
            )
        )
    }

    /** The normalised target facts every candidate in one pass shares. */
    private data class RankingContext(
        val targetGenres: Set<String>,
        val targetTags: Set<String>,
        val targetTitleWords: Set<String>,
        val minimumOverall: Double
    )

    /**
     * Greedy max-marginal-relevance over genres and tags.
     *
     * A library profile often has one very close cluster (isekai, fantasy,
     * another world). Sorting by similarity alone can fill a ten-row page with
     * that cluster even when the profile also carries a strong mystery or slice
     * of life signal. Each next row gives up at most [DIVERSITY_PENALTY] of its
     * ranking value for overlapping a row already chosen; the match figures
     * themselves are never changed.
     */
    private fun diversify(
        ranked: List<RecommendationResult>,
        useBalanced: Boolean
    ): List<RecommendationResult> {
        if (ranked.size <= 2) return ranked
        val remaining = ranked.toMutableList()
        val selected = ArrayList<RecommendationResult>(ranked.size)
        while (remaining.isNotEmpty()) {
            var bestIndex = 0
            var bestScore = Double.NEGATIVE_INFINITY
            for (index in remaining.indices) {
                val candidate = remaining[index]
                val overlap = selected.maxOfOrNull { chosen ->
                    traitOverlap(candidate.anime, chosen.anime)
                } ?: 0.0
                // BALANCED promised quality and popularity a say in the order;
                // subtracting overlap from similarity alone would quietly undo
                // that promise on exactly the library pages it applies to.
                val base = if (useBalanced) {
                    balancedScore(candidate)
                } else {
                    candidate.similarity.overall
                }
                // Multiplicative, not a flat subtraction: the penalty is a
                // share of this row's own value, so a perfect duplicate loses
                // most of its value and a genuinely lower distinct match can
                // overtake it. Subtracting a flat 0.35 used to leave a 100%
                // duplicate at 0.65, above a distinct 60% match, so the pass
                // did nothing on exactly the strong-cluster page it exists for.
                val adjusted = base * (1.0 - DIVERSITY_PENALTY * overlap)
                if (adjusted > bestScore) {
                    bestScore = adjusted
                    bestIndex = index
                }
            }
            selected.add(remaining.removeAt(bestIndex))
        }
        return selected
    }

    private fun traitOverlap(first: DatasetAnime, second: DatasetAnime): Double {
        val firstTraits = RecommendationText.normalizeAll(first.genres + first.tags)
        val secondTraits = RecommendationText.normalizeAll(second.genres + second.tags)
        val union = firstTraits + secondTraits
        if (union.isEmpty()) return 0.0
        return firstTraits.intersect(secondTraits).size.toDouble() / union.size
    }

    /**
     * The hybrid order's score. Only the order changes: the card continues to
     * print [RecommendationResult.percentage], which is the measured similarity.
     */
    private fun balancedScore(result: RecommendationResult): Double {
        val quality = ((result.anime.score ?: 0.0) / 100.0).coerceIn(0.0, 1.0)
        val popularity = ((result.anime.popularity ?: 0) / 1_000_000.0)
            .coerceIn(0.0, 1.0)
            .let { kotlin.math.ln(1.0 + it * 999.0) / kotlin.math.ln(1000.0) }
        val traitCount = (result.similarity.sharedGenres.size + result.similarity.sharedTags.size)
            .coerceAtMost(6) / 6.0
        return result.similarity.overall * 0.65 +
            quality * 0.20 +
            popularity * 0.10 +
            traitCount * 0.05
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
     * Every arm falls back to similarity and then to the AniList id, so the order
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

            RecommendationSort.BALANCED ->
                compareByDescending<RecommendationResult> { balancedScore(it) }
                    .thenByDescending { it.similarity.overall }
                    .thenBy { it.anime.id }
        }

    private companion object {
        /** `len(target_title_words.intersection(anime_title_words)) >= 2`. */
        const val RELATED_TITLE_WORD_THRESHOLD = 2

        /** A perfect duplicate gives up most of its ranking value to an already-chosen row. */
        const val DIVERSITY_PENALTY = 0.60
    }
}
