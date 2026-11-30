package com.anisequel.domain.recommend

/**
 * One row of the reference dataset, in the shape the engine needs.
 *
 * Deliberately independent of AniList's `MediaNode`: this is the *dataset's*
 * record (its adult flag, its `source` column, its `data_source` provenance),
 * and the recommendation engine must stay usable with no Android, Retrofit or
 * Compose on the classpath. The network layer maps its DTOs into this type.
 *
 * ## `source` is not `dataSource`
 *
 * `source` is the title's original material (MANGA, LIGHT_NOVEL, ORIGINAL…) and
 * comes from AniList's `source` field. `dataSource` is which provider collected
 * the row (the dataset's `data_source` column, `anilist` today). The filter sheet
 * offers both, so they are two properties rather than one overloaded string.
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
    /** The dataset's `score`, on AniList's 0–100 scale. Null when never scored. */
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
    val siteUrl: String? = null
) {
    /** The title a card should print, preferring the romanised one. */
    val displayTitle: String get() = title.ifBlank { englishTitle.orEmpty() }
}
