package com.anisequel.data.network

import com.anisequel.data.model.MediaNode
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/**
 * The two small envelopes the on-device recommendation pipeline needs.
 *
 * These replace the retired dataset-service contract. They carry AniList's own
 * `Media` nodes; no recommendation score, explanation, page total or version is
 * accepted from the wire. Everything the screen shows is computed locally by
 * [com.anisequel.domain.recommend.RecommendationEngine], which is the point of
 * the rewrite: the network supplies candidates, not opinions.
 */
@JsonClass(generateAdapter = true)
data class RecommendationCandidateData(
    @Json(name = "Page") val page: RecommendationCandidatePage? = null
)

@JsonClass(generateAdapter = true)
data class RecommendationCandidatePage(
    val media: List<MediaNode> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RecommendationTagCollectionData(
    @Json(name = "MediaTagCollection")
    val tags: List<RecommendationTagDto> = emptyList()
)

/** One filterable AniList tag. [rank] is AniList's usefulness rank, not a match score. */
@JsonClass(generateAdapter = true)
data class RecommendationTagDto(
    val name: String = "",
    val rank: Int? = null,
    val isAdult: Boolean = false
)
