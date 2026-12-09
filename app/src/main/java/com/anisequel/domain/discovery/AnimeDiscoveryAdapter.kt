package com.anisequel.domain.discovery

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.episodesLabel
import com.anisequel.data.model.formatLabel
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

    /**
     * Anime's own rules among the shared ones: episodes, seasons and studios.
     *
     * Order is reading order, so the lists are spliced rather than appended:
     * [storyChoiceFilters] is the whole Story group, the shared release group is
     * the dates and format with anime's airing status and season between them.
     */
    override val filterSpecs: List<DiscoveryFilterSpec> =
        storyChoiceFilters() +
            releaseDateFilters(fromLabel = "Aired from", untilLabel = "Aired until") +
            formatFilter(isManga = false) +
            releaseStatusFilter(
                label = "Airing status",
                order = releaseStatusOrder,
                display = { releaseStatusLabel(it) }
            ) +
            ChoiceFilterSpec(
                id = DiscoveryFilterId.SEASON,
                label = "Season",
                group = DiscoveryFilterGroup.RELEASE,
                optionSource = { items ->
                    seasonOrder.filter { season ->
                        items.any { it.anime?.season.equals(season, ignoreCase = true) }
                    }
                },
                // Locale.ROOT on both folds: the values are AniList tokens
                // matched against `seasonOrder`'s literals, and a Turkish
                // device folded "winter" to "WINTER" with a dotted I that
                // matched nothing (and read "Wınter" in the chip).
                valuesOf = {
                    listOfNotNull(it.anime?.season?.uppercase(java.util.Locale.ROOT)).toSet()
                },
                display = { it.lowercase(java.util.Locale.ROOT).replaceFirstChar(Char::uppercase) }
            ) +
            audienceFilters() +
            RangeFilterSpec(
                id = DiscoveryFilterId.EPISODES,
                label = "Episodes",
                group = DiscoveryFilterGroup.LENGTH,
                missingNoun = "episode count",
                valueOf = { it.anime?.episodes }
            ) +
            ChoiceFilterSpec(
                id = DiscoveryFilterId.STUDIO,
                label = "Studio",
                group = DiscoveryFilterGroup.PRODUCTION,
                optionSource = { items ->
                    topValues(items, limit = 60) { it.anime?.studios.orEmpty() }
                },
                valuesOf = { it.anime?.studios.orEmpty().toSet() }
            )

    override fun releaseStatusLabel(status: String?): String =
        // Locale.ROOT: on a Turkish device "releasing" uppercased to a
        // dotted-I token that matched no branch, and the raw enum printed
        // as its own label.
        when (status?.uppercase(java.util.Locale.ROOT)) {
            "FINISHED" -> "Finished"
            "RELEASING" -> "Airing"
            "NOT_YET_RELEASED" -> "Upcoming"
            "CANCELLED" -> "Cancelled"
            "HIATUS" -> "On hiatus"
            null -> "Unknown"
            else -> status
        }

    private val seasonOrder = listOf("WINTER", "SPRING", "SUMMER", "FALL")
}
