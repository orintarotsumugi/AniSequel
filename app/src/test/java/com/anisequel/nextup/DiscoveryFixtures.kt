package com.anisequel.nextup

import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaCoverImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTag
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioEdge
import com.anisequel.data.model.StudioNode
import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.DiscoveryMediaType

internal fun anime(
    id: Int,
    title: String = "Anime $id",
    genres: List<String> = listOf("Action"),
    tags: List<String> = emptyList(),
    episodes: Int? = 12,
    year: Int? = 2020,
    score: Int? = 80,
    format: String? = "TV",
    status: String? = "FINISHED",
    season: String? = "WINTER",
    studios: List<String> = emptyList(),
    startMonth: Int? = null,
    startDay: Int? = null,
    endYear: Int? = null,
    endMonth: Int? = null,
    endDay: Int? = null,
    popularity: Int? = 1000
): DiscoveryMedia = DiscoveryMedia(
    key = DiscoveryKey(DiscoveryMediaType.ANIME, id),
    node = MediaNode(
        id = id,
        type = "ANIME",
        title = MediaTitle(romaji = title),
        format = format,
        status = status,
        episodes = episodes,
        season = season,
        seasonYear = year,
        startDate = FuzzyDate(year = year, month = startMonth, day = startDay),
        endDate = FuzzyDate(year = endYear, month = endMonth, day = endDay),
        averageScore = score,
        popularity = popularity,
        genres = genres,
        tags = tags.map { MediaTag(name = it) },
        coverImage = MediaCoverImage(extraLarge = "https://example.test/$id.jpg"),
        studios = StudioConnection(
            edges = studios.mapIndexed { index, name ->
                StudioEdge(isMain = true, node = StudioNode(id = index, name = name))
            }
        )
    )
)

internal fun manga(
    id: Int,
    title: String = "Manga $id",
    genres: List<String> = listOf("Action"),
    tags: List<String> = emptyList(),
    chapters: Int? = 50,
    volumes: Int? = 5,
    year: Int? = 2020,
    score: Int? = 80,
    format: String? = "MANGA",
    status: String? = "FINISHED",
    startMonth: Int? = null,
    startDay: Int? = null,
    endYear: Int? = null,
    endMonth: Int? = null,
    endDay: Int? = null,
    popularity: Int? = 1000
): DiscoveryMedia = DiscoveryMedia(
    key = DiscoveryKey(DiscoveryMediaType.MANGA, id),
    node = MediaNode(
        id = id,
        type = "MANGA",
        title = MediaTitle(romaji = title),
        format = format,
        status = status,
        chapters = chapters,
        volumes = volumes,
        startDate = FuzzyDate(year = year, month = startMonth, day = startDay),
        endDate = FuzzyDate(year = endYear, month = endMonth, day = endDay),
        averageScore = score,
        popularity = popularity,
        genres = genres,
        tags = tags.map { MediaTag(name = it) },
        coverImage = MediaCoverImage(extraLarge = "https://example.test/manga-$id.jpg")
    )
)
