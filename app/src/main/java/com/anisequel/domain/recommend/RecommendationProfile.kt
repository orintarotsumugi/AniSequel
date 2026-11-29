package com.anisequel.domain.recommend

/**
 * Everything the reader has chosen, in one value.
 *
 * The screen edits this and nothing else, the repository turns it into one
 * request, and the preference store writes it back verbatim. Keeping it a single
 * value is what makes "reopen the app and your last applied preferences are
 * still there" a one-object round trip instead of twenty keys that can get out of
 * step.
 *
 * [filters] holds the categories that do not change the similarity target
 * (format, season, studio…). Genres and tags are stored separately because they
 * do double duty: they are the target in taste mode and a narrowing in seed
 * mode. [toFilters] is the one place those two roles are joined, so the request
 * and the client-side engine cannot disagree about it.
 */
data class RecommendationProfile(
    val mode: RecommendationMode = RecommendationMode.TASTE,
    val seed: DatasetAnime? = null,
    val genres: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val excludedGenres: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val filters: RecommendationFilters = RecommendationFilters(),
    val settings: RecommendationSettings = RecommendationSettings.Default
) {

    val hasTarget: Boolean
        get() = when (mode) {
            RecommendationMode.SEED -> seed != null
            RecommendationMode.TASTE -> genres.isNotEmpty() || tags.isNotEmpty()
        }

    /** The filters with the reader's genre/tag choices folded in. */
    fun toFilters(): RecommendationFilters = filters.copy(
        includeGenres = genres,
        includeTags = tags,
        excludeGenres = excludedGenres,
        excludeTags = excludedTags
    )

    fun toQuery(offset: Int = 0): RecommendationQuery = when (mode) {
        RecommendationMode.SEED -> RecommendationQuery(
            seedAnimeId = seed?.id,
            settings = settings,
            filters = toFilters(),
            offset = offset
        )

        RecommendationMode.TASTE -> RecommendationQuery(
            tasteGenres = genres.sorted(),
            tasteTags = tags.sorted(),
            settings = settings,
            filters = toFilters(),
            offset = offset
        )
    }
}
