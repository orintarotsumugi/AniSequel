package com.anisequel.domain.recommend

/**
 * One ranked recommendation and the sentence that explains it.
 *
 * [explanation] is only ever built from values that are on the card too — the
 * shared genres and tags, and the target's title. Nothing here invents a reason:
 * a result with a single shared genre says exactly that, rather than dressing a
 * weak match up as a strong one.
 */
data class RecommendationResult(
    val anime: DatasetAnime,
    val similarity: SimilarityBreakdown,
    val explanation: String
) {
    /** The reference prints at most five shared tags (`list(shared_tags)[:5]`). */
    val sharedTags: List<String> get() = similarity.sharedTags.take(MAX_SHARED_TAGS)

    val percentage: Double get() = similarity.percentage

    companion object {
        const val MAX_SHARED_TAGS = 5
    }
}

/**
 * Writes the "why this one" line.
 *
 * Short by design: a card has room for one sentence, and the genres and tags it
 * names are the same chips drawn underneath it. When there is a seed title the
 * sentence says "Because you like X"; in taste mode it says what the profile
 * asked for instead, because there is no title to point at.
 */
object MatchExplanation {

    private const val MAX_NAMED_GENRES = 3
    private const val MAX_NAMED_TAGS = 3

    fun describe(
        result: SimilarityBreakdown,
        targetTitle: String?,
        basis: String? = null,
        sharedStudio: String? = null
    ): String {
        val genres = result.sharedGenres
        val tags = result.sharedTags

        if (genres.isEmpty() && tags.isEmpty() && sharedStudio.isNullOrBlank()) {
            return "No shared genres or tags in AniList's records"
        }

        val lead = when {
            !targetTitle.isNullOrBlank() -> "Because you like ${targetTitle.trim()}"
            !basis.isNullOrBlank() -> basis.trim()
            else -> "Matches your taste profile"
        }

        val parts = buildList {
            if (genres.isNotEmpty()) {
                add(
                    if (genres.size == 1) "its genre ${genres.first()}"
                    else "genres ${joined(genres)}"
                )
            }
            if (tags.isNotEmpty()) {
                add(
                    if (tags.size == 1) "the tag ${tags.first()}"
                    else "tags ${joined(tags)}"
                )
            }
            if (!sharedStudio.isNullOrBlank()) {
                add("studio ${sharedStudio.trim()}")
            }
        }

        return "$lead · shares ${parts.joinToString(" and ")}"
    }

    private fun joined(values: List<String>): String {
        val named = values.take(MAX_NAMED_GENRES.coerceAtMost(MAX_NAMED_TAGS))
        val remainder = values.size - named.size
        val listed = named.joinToString(", ")
        return if (remainder > 0) "$listed and $remainder more" else listed
    }
}
