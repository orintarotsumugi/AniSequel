package com.anisequel.domain.recommend

/** The order AniList should use when assembling one candidate pool. */
enum class CandidateSort(val apiValue: String) {
    POPULARITY("POPULARITY_DESC"),
    SCORE("SCORE_DESC")
}

/**
 * One server-side slice of the local candidate pool.
 *
 * The names are AniList's own genre/tag strings. The repository sends several of
 * these plans, merges and de-duplicates the answers, then ranks the merged pool
 * entirely on the device. This type exists so the query document stays a data
 * concern and the plans can be tested without a Retrofit service.
 */
data class RecommendationCandidateRequest(
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val formats: List<String> = emptyList(),
    val sort: CandidateSort = CandidateSort.POPULARITY,
    val page: Int = 1,
    val perPage: Int = 50,
    /**
     * Singular on purpose. AniList's page query takes one season, year, source
     * and country; a multi-select that sent only its first value would silently
     * drop the other choices from the candidate pool. The repository therefore
     * sends these only when the reader selected exactly one, and lets the local
     * engine apply the rest of a multi-select after fetching.
     */
    val seasonYear: Int? = null,
    val season: String? = null,
    val source: String? = null,
    val country: String? = null
)
