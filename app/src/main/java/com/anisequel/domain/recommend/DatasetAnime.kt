package com.anisequel.domain.recommend

/**
 * One catalogue title, in the shape the recommendation engine needs.
 *
 * Deliberately independent of AniList's `MediaNode`: the engine and its tests
 * must run with no Android, Retrofit or Compose on the classpath. The repository
 * maps AniList's answer into this type with [toRecommendationDataset].
 *
 * ## `source` is not `dataSource`
 *
 * `source` is the title's original material (MANGA, LIGHT_NOVEL, ORIGINAL…) and
 * comes from AniList's `source` field. `dataSource` is which provider supplied
 * the row, `AniList` today. They are two properties rather than one overloaded
 * string; only `source` has filter chips, because there is one provider.
 */
data class DatasetAnime(
    val id: Int,
    val title: String,
    val englishTitle: String? = null,
    val japaneseTitle: String? = null,
    val coverImage: String? = null,
    val bannerImage: String? = null,
    val type: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val source: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val studios: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val rating: String? = null,
    /** AniList's 0–100 average score, or its mean score fallback. Null when never scored. */
    val score: Double? = null,
    val popularity: Int? = null,
    val members: Int? = null,
    val countryOfOrigin: String? = null,
    /**
     * Adult / explicitly restricted content.
     *
     * Carried so the engine can exclude it — never so a caller can opt in. The
     * reference's `include_adult=True` default is deliberately not reproduced;
     * see [RecommendationEngine].
     */
    val isAdult: Boolean = false,
    val dataSource: String? = null,
    val synopsis: String? = null,
    val siteUrl: String? = null,
    /**
     * The viewer's own AniList status for this title, when the candidate query
     * carried it. Null means "not on the list, or not asked as a signed-in user".
     *
     * The card uses it to name the current status instead of offering a second
     * add, and the repository uses it as a safety net for the `excludeLibrary`
     * setting. It is never a ranking signal.
     */
    val libraryStatus: String? = null
) {
    /** The title a card should print, preferring the romanised one. */
    val displayTitle: String get() = title.ifBlank { englishTitle.orEmpty() }
}
