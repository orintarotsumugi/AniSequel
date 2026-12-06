package com.anisequel.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

/** The `Page.mediaList` connection used only by Next Up. */
@JsonClass(generateAdapter = true)
data class PlanningMediaData(
    @Json(name = "Page") val page: PlanningMediaPage? = null
)

@JsonClass(generateAdapter = true)
data class PlanningMediaPage(
    val pageInfo: PageInfo? = null,
    val mediaList: List<MediaListEntryItem>? = null
)
