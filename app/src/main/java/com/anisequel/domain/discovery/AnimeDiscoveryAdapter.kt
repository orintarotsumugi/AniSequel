package com.anisequel.domain.discovery

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.episodesLabel
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.formatLabelOf
import com.anisequel.data.model.scoreLabel
import com.anisequel.data.model.statusLabel
import com.anisequel.data.model.seasonLabel

/**
 * Anime discovery: episode length, seasons and studios.
 *
 * The filters are declared here rather than in the sheet so the same rules serve
 * the deck, the picker, the summary and the relaxation engine. A filter the card
 * cannot explain still gets a chip here, because the option list is built from
 * the real Planning pool - never from a hard-coded catalogue.
 */
object AnimeDiscoveryAdapter : DiscoveryAdapter {
    override val mediaType: DiscoveryMediaType = DiscoveryMediaType.ANIME

    override fun adapt(node: MediaNode): DiscoveryMedia? {
        if (node.id <= 0 || DiscoveryMediaType.fromNode(node) != mediaType) return null
        return DiscoveryMedia(
            key = DiscoveryKey(mediaType, node.id),
            node = node
        )
    }

    override fun facts(media: DiscoveryMedia): List<DiscoveryFact> = buildList {
        val node = media.node
        val anime = media.anime ?: return@buildList
        node.formatLabel.takeIf { it.isNotBlank() }?.let {
            add(DiscoveryFact("Format", it))
        }
        anime.episodes?.let {
            add(DiscoveryFact("Episodes", node.episodesLabel))
        }
        val season = node.seasonLabel
        val year = anime.seasonYear ?: media.year
        if (season != null || year != null) {
            add(
                DiscoveryFact(
                    label = "Season",
                    // seasonLabel already carries its year; appending year again
                    // produced "Winter 2024 2024" on every seasonal title.
                    value = season ?: year.toString()
                )
            )
        }
        if (anime.studios.isNotEmpty()) {
            add(DiscoveryFact("Studio", anime.studios.take(2).joinToString(" · ")))
        }
        media.averageScore?.let {
            add(DiscoveryFact("Score", node.scoreLabel))
        }
        add(DiscoveryFact("Status", node.statusLabel))
    }

    override val filterSpecs: List<DiscoveryFilterSpec> = listOf(
        ChoiceFilterSpec(
            id = DiscoveryFilterId.GENRE,
            label = "Genres",
            group = DiscoveryFilterGroup.STORY,
            optionSource = { items -> items.flatMap { it.genres }.distinct().sorted() },
            valuesOf = { it.genres.toSet() }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.EXCLUDED_GENRE,
            label = "Exclude genres",
            group = DiscoveryFilterGroup.STORY,
            optionSource = { items -> items.flatMap { it.genres }.distinct().sorted() },
            valuesOf = { it.genres.toSet() },
            excludes = true
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.TAG,
            label = "Tags",
            group = DiscoveryFilterGroup.STORY,
            optionSource = { items -> topValues(items, limit = 40) { it.tags } },
            valuesOf = { it.tags.toSet() }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.EXCLUDED_TAG,
            label = "Exclude tags",
            group = DiscoveryFilterGroup.STORY,
            optionSource = { items -> topValues(items, limit = 40) { it.tags } },
            valuesOf = { it.tags.toSet() },
            excludes = true
        ),
        RangeFilterSpec(
            id = DiscoveryFilterId.YEAR,
            label = "Year",
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "year",
            valueOf = { it.year }
        ),
        DateFilterSpec(
            id = DiscoveryFilterId.START_DATE,
            label = "Aired from",
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "start date",
            valueOf = { it.startDateDay }
        ),
        DateFilterSpec(
            id = DiscoveryFilterId.END_DATE,
            label = "Aired until",
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "end date",
            valueOf = { it.endDateDay }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.FORMAT,
            label = "Format",
            group = DiscoveryFilterGroup.RELEASE,
            optionSource = { items ->
                items.mapNotNull { it.format }.distinct().sorted()
            },
            valuesOf = { listOfNotNull(it.format).toSet() },
            display = { formatLabelOf(it, isManga = false) }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.RELEASE_STATUS,
            label = "Airing status",
            group = DiscoveryFilterGroup.RELEASE,
            optionSource = { items ->
                releaseStatusOrder.filter { status ->
                    items.any { it.releaseStatus.equals(status, ignoreCase = true) }
                }
            },
            valuesOf = { listOfNotNull(it.releaseStatus?.uppercase()).toSet() },
            display = { releaseStatusLabel(it) }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.SEASON,
            label = "Season",
            group = DiscoveryFilterGroup.RELEASE,
            optionSource = { items ->
                seasonOrder.filter { season ->
                    items.any { it.anime?.season.equals(season, ignoreCase = true) }
                }
            },
            valuesOf = { listOfNotNull(it.anime?.season?.uppercase()).toSet() },
            display = { it.lowercase().replaceFirstChar(Char::uppercase) }
        ),
        RangeFilterSpec(
            id = DiscoveryFilterId.SCORE,
            label = "Score",
            group = DiscoveryFilterGroup.AUDIENCE,
            missingNoun = "score",
            valueOf = { it.averageScore }
        ),
        RangeFilterSpec(
            id = DiscoveryFilterId.POPULARITY,
            label = "Popularity",
            group = DiscoveryFilterGroup.AUDIENCE,
            missingNoun = "popularity",
            valueOf = { it.popularity }
        ),
        RangeFilterSpec(
            id = DiscoveryFilterId.EPISODES,
            label = "Episodes",
            group = DiscoveryFilterGroup.LENGTH,
            missingNoun = "episode count",
            valueOf = { it.anime?.episodes }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.STUDIO,
            label = "Studio",
            group = DiscoveryFilterGroup.PRODUCTION,
            optionSource = { items ->
                topValues(items, limit = 60) { it.anime?.studios.orEmpty() }
            },
            valuesOf = { it.anime?.studios.orEmpty().toSet() }
        )
    )

    override fun releaseStatusLabel(status: String?): String =
        when (status?.uppercase()) {
            "FINISHED" -> "Finished"
            "RELEASING" -> "Airing"
            "NOT_YET_RELEASED" -> "Upcoming"
            "CANCELLED" -> "Cancelled"
            "HIATUS" -> "On hiatus"
            null -> "Unknown"
            else -> status
        }

    private val seasonOrder = listOf("WINTER", "SPRING", "SUMMER", "FALL")

    private val releaseStatusOrder = listOf(
        "RELEASING",
        "NOT_YET_RELEASED",
        "FINISHED",
        "HIATUS",
        "CANCELLED"
    )
}
