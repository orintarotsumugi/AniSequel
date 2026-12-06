package com.anisequel.domain.discovery

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.formatLabelOf
import com.anisequel.data.model.scoreLabel

/**
 * Manga discovery: chapters and volumes instead of episodes and seasons.
 *
 * The AniList API exposes no serialization field, so there is deliberately no
 * "serialization" filter here. Offering a chip that can never be computed would
 * be worse than omitting it: the reader would select it and watch it match
 * nothing.
 */
object MangaDiscoveryAdapter : DiscoveryAdapter {
    override val mediaType: DiscoveryMediaType = DiscoveryMediaType.MANGA

    override fun adapt(node: MediaNode): DiscoveryMedia? {
        if (node.id <= 0 || DiscoveryMediaType.fromNode(node) != mediaType) return null
        return DiscoveryMedia(
            key = DiscoveryKey(mediaType, node.id),
            node = node
        )
    }

    override fun facts(media: DiscoveryMedia): List<DiscoveryFact> = buildList {
        val node = media.node
        val manga = media.manga ?: return@buildList
        node.formatLabel.takeIf { it.isNotBlank() }?.let {
            add(DiscoveryFact("Format", it))
        }
        manga.chapters?.let {
            add(DiscoveryFact("Chapters", it.toString()))
        }
        manga.volumes?.let {
            add(DiscoveryFact("Volumes", if (it == 1) "1 volume" else "$it volumes"))
        }
        media.year?.let { add(DiscoveryFact("Published", it.toString())) }
        media.averageScore?.let {
            add(DiscoveryFact("Score", node.scoreLabel))
        }
        add(DiscoveryFact("Status", releaseStatusLabel(node.status)))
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
            label = "Published from",
            group = DiscoveryFilterGroup.RELEASE,
            missingNoun = "start date",
            valueOf = { it.startDateDay }
        ),
        DateFilterSpec(
            id = DiscoveryFilterId.END_DATE,
            label = "Published until",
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
            display = { formatLabelOf(it, isManga = true) }
        ),
        ChoiceFilterSpec(
            id = DiscoveryFilterId.RELEASE_STATUS,
            label = "Publishing status",
            group = DiscoveryFilterGroup.RELEASE,
            optionSource = { items ->
                releaseStatusOrder.filter { status ->
                    items.any { it.releaseStatus.equals(status, ignoreCase = true) }
                }
            },
            valuesOf = { listOfNotNull(it.releaseStatus?.uppercase()).toSet() },
            display = { releaseStatusLabel(it) }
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
            id = DiscoveryFilterId.CHAPTERS,
            label = "Chapters",
            group = DiscoveryFilterGroup.LENGTH,
            missingNoun = "chapter count",
            valueOf = { it.manga?.chapters }
        ),
        RangeFilterSpec(
            id = DiscoveryFilterId.VOLUMES,
            label = "Volumes",
            group = DiscoveryFilterGroup.LENGTH,
            missingNoun = "volume count",
            valueOf = { it.manga?.volumes }
        )
    )

    override fun releaseStatusLabel(status: String?): String =
        when (status?.uppercase()) {
            "FINISHED" -> "Finished"
            // "Airing" on a book is the exact copy defect this method exists to
            // prevent; RELEASING is one AniList token and two English verbs.
            "RELEASING" -> "Publishing"
            "NOT_YET_RELEASED" -> "Upcoming"
            "CANCELLED" -> "Cancelled"
            "HIATUS" -> "On hiatus"
            null -> "Unknown"
            else -> status
        }

    private val releaseStatusOrder = listOf(
        "RELEASING",
        "NOT_YET_RELEASED",
        "FINISHED",
        "HIATUS",
        "CANCELLED"
    )
}
