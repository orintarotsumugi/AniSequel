package com.anisequel.data.repository

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.domain.recommend.DatasetAnime

/**
 * An AniList media node as the pure engine's row type.
 *
 * The recommendation domain deliberately does not depend on AniList models, so
 * this is the one adapter between them. Every field that the engine scores or
 * explains is carried. Display-only extras (banner, synopsis, site url) are
 * carried when the node came from a detail query; the candidate query omits them
 * because the title sheet fetches its own full node.
 *
 * `averageScore` is AniList's 0-100 score, which is exactly the scale the
 * existing engine's minimum-score floor expects. `meanScore` is the fallback when
 * AniList has no average yet, not an additional signal.
 */
internal fun MediaNode.toRecommendationDataset(): DatasetAnime = DatasetAnime(
    id = id,
    title = displayName,
    englishTitle = title?.english?.takeIf { it.isNotBlank() },
    japaneseTitle = title?.native?.takeIf { it.isNotBlank() },
    coverImage = coverImage?.extraLarge ?: coverImage?.large ?: coverImage?.medium,
    bannerImage = bannerImage,
    type = format,
    episodes = episodes,
    status = status,
    source = source,
    season = season,
    seasonYear = seasonYear,
    studios = studios?.edges
        .orEmpty()
        .filter { it.isMain == true }
        .mapNotNull { it.node?.name?.trim()?.takeIf(String::isNotEmpty) },
    genres = genres.orEmpty().filter { it.isNotBlank() },
    tags = tags
        .orEmpty()
        .filterNot { it.isMediaSpoiler == true }
        .mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) },
    score = averageScore?.toDouble() ?: meanScore?.toDouble(),
    popularity = popularity,
    countryOfOrigin = countryOfOrigin,
    isAdult = isAdult,
    dataSource = "AniList",
    synopsis = description,
    siteUrl = siteUrl,
    libraryStatus = mediaListEntry?.status
)
