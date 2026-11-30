package com.anisequel.ui.screens.recommend

import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.mediaCoverKey
import com.anisequel.data.model.posterUrl
import com.anisequel.domain.recommend.DatasetAnime
import kotlin.math.roundToInt

/**
 * A dataset row as the app's own media model.
 *
 * The two "Add to Planning" hosts, the title sheet and the poster pipeline all
 * speak [MediaNode] and AniList ids, and the dataset's `anime_id` *is* the
 * AniList id — that is the join between the two systems. Mapping here rather
 * than re-implementing a write path is what keeps one AniList mutation system in
 * the app: the recommendation cards call the same [com.anisequel.ui.viewmodel.PlanningAddHost]
 * the Library and the title pages do.
 *
 * The node is deliberately thin: id, titles, artwork, format and score are what
 * a card and the sheet's first frame need. The sheet's own detail request fills
 * the rest, exactly as it does for a summary node handed over by a relation row.
 */
internal fun DatasetAnime.toMediaNode(): MediaNode = MediaNode(
    id = id,
    title = MediaTitle(
        romaji = title.takeIf { it.isNotBlank() },
        english = englishTitle?.takeIf { it.isNotBlank() },
        native = japaneseTitle?.takeIf { it.isNotBlank() }
    ),
    type = "ANIME",
    format = type?.uppercase(),
    episodes = episodes,
    status = status,
    season = season,
    seasonYear = seasonYear,
    averageScore = score?.roundToInt(),
    popularity = popularity,
    genres = genres.takeIf { it.isNotEmpty() },
    siteUrl = siteUrl,
    coverImage = MediaCoverImage(
        medium = coverImage,
        large = coverImage,
        extraLarge = coverImage
    )
)

/** The key the planning store files this title under. */
internal fun DatasetAnime.planningKey() = toMediaNode().mediaCoverKey

/** The poster the app's image pipeline should load for this row. */
internal fun DatasetAnime.poster(): String? = toMediaNode().posterUrl
