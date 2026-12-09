package com.anisequel.domain.discovery

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.formatLabel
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

    /**
     * Manga's own rules among the shared ones: chapters and volumes, in place of
     * the anime episode count.
     */
    override val filterSpecs: List<DiscoveryFilterSpec> =
        storyChoiceFilters() +
            releaseDateFilters(fromLabel = "Published from", untilLabel = "Published until") +
            formatFilter(isManga = true) +
            releaseStatusFilter(
                label = "Publishing status",
                order = releaseStatusOrder,
                display = { releaseStatusLabel(it) }
            ) +
            audienceFilters() +
            RangeFilterSpec(
                id = DiscoveryFilterId.CHAPTERS,
                label = "Chapters",
                group = DiscoveryFilterGroup.LENGTH,
                missingNoun = "chapter count",
                valueOf = { it.manga?.chapters }
            ) +
            RangeFilterSpec(
                id = DiscoveryFilterId.VOLUMES,
                label = "Volumes",
                group = DiscoveryFilterGroup.LENGTH,
                missingNoun = "volume count",
                valueOf = { it.manga?.volumes }
            )

    override fun releaseStatusLabel(status: String?): String =
        // Locale.ROOT, as in the anime adapter: a Turkish-locale fold made
        // "RELEASING" unmatchable and printed the raw token instead.
        when (status?.uppercase(java.util.Locale.ROOT)) {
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
}
