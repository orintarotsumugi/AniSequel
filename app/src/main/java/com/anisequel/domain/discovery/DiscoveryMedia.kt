package com.anisequel.domain.discovery

import com.anisequel.data.model.FuzzyDate
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.posterUrl
import com.anisequel.data.model.synopsis
import java.time.LocalDate
import java.util.Locale

/**
 * Which half of an AniList Planning list a discovery session is drawing from.
 *
 * AniList numbers anime and manga independently: media id 1 is both "Cowboy
 * Bebop" and "Monster". Every key, collection and persisted document therefore
 * carries the type beside the id. A list keyed on the id alone silently lets one
 * title inherit the other's decision - the same defect `TierMediaType`
 * documents, and the reason the two pools are never concatenated before a
 * decision is written.
 */
enum class DiscoveryMediaType(
    /** The value AniList's GraphQL API expects for `MediaType`. */
    val apiValue: String,
    /** The label a segmented control and a heading use. */
    val label: String
) {
    ANIME("ANIME", "Anime"),
    MANGA("MANGA", "Manga");

    /** How copy names the list: "your Planning list" stays shared. */
    val planningLabel: String get() = if (this == MANGA) "Plan to Read" else "Plan to Watch"

    companion object {
        fun fromApi(value: String?): DiscoveryMediaType? {
            val normalized = value?.uppercase(Locale.ROOT) ?: return null
            return entries.firstOrNull { it.apiValue == normalized }
        }

        fun fromNode(node: MediaNode): DiscoveryMediaType? = fromApi(node.type)
    }
}

/** A media identity that cannot collide across the two AniList namespaces. */
data class DiscoveryKey(
    val mediaType: DiscoveryMediaType,
    val mediaId: Int
) {
    /**
     * A Bundle-safe identity for Compose's saved list state.
     *
     * `LazyColumn` validates item keys when it saves a list's scroll position,
     * and on Android it accepts only types a Bundle can hold. This data class is
     * deliberately domain-only and therefore neither `Parcelable` nor
     * `Serializable`; handing the key itself to `items(key = ...)` threw
     * "Type of the key DiscoveryKey(...) is not supported" as soon as a
     * collection opened. The media type is part of the string because AniList
     * ids collide between anime and manga.
     */
    val saveableKey: String get() = "${mediaType.name}_$mediaId"
}

/** The two pieces of metadata anime cards and filters need, kept typed. */
data class AnimeFacts(
    val episodes: Int? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val studios: List<String> = emptyList()
)

/** The two pieces of metadata manga cards and filters need, kept typed. */
data class MangaFacts(
    val chapters: Int? = null,
    val volumes: Int? = null
)

private fun FuzzyDate?.completeEpochDay(): Int? {
    val date = this ?: return null
    val year = date.year ?: return null
    val month = date.month ?: return null
    val day = date.day ?: return null
    return runCatching {
        LocalDate.of(year, month, day).toEpochDay().toInt()
    }.getOrNull()
}

/**
 * One Planning-list title in the shape the discovery engine consumes.
 *
 * [node] is kept so the existing info page can be opened from a card without a
 * second fetch; everything the engine and the filters read is exposed through
 * typed accessors here, so a manga copy path cannot accidentally ask for an
 * episode count.
 */
data class DiscoveryMedia(
    val key: DiscoveryKey,
    val node: MediaNode
) {
    val type: DiscoveryMediaType get() = key.mediaType
    val title: String get() = node.displayName
    val coverUrl: String? get() = node.posterUrl
    val coverColor: String? get() = node.coverImage?.color
    val synopsis: String? get() = node.synopsis

    val genres: List<String> get() = node.genres.orEmpty().filter { it.isNotBlank() }

    /**
     * Tags a reader is allowed to see.
     *
     * AniList marks spoiler tags per title. A filter chip that names a spoiler
     * is itself a spoiler - it reveals the twist before the show does - so the
     * discovery deck, the filter sheet and the card all read this list.
     */
    val tags: List<String>
        get() = node.tags.orEmpty()
            .filter { it.isMediaSpoiler != true }
            .mapNotNull { it.name?.takeIf(String::isNotBlank) }

    /** AniList's community score, with the API's "0 means unrated" rule applied. */
    val averageScore: Int? get() = node.averageScore?.takeIf { it > 0 }

    /**
     * The year a reader means when they filter by year.
     *
     * Anime carries `seasonYear`; manga usually does not, and its start date is
     * the publishing year. Falling back rather than returning null is what makes
     * one shared year filter honest for both media types.
     */
    val year: Int? get() = node.seasonYear ?: node.startDate?.year

    val format: String? get() = node.format
    val releaseStatus: String? get() = node.status

    /** AniList's popularity count; zero means nobody has marked it. */
    val popularity: Int? get() = node.popularity?.takeIf { it > 0 }

    /**
     * A complete release/start date as epoch days.
     *
     * Partial fuzzy dates are unknown for date filtering. Treating a year-only
     * date as January 1 would make an exact-date filter claim precision AniList
     * never supplied and silently hide titles that did start that year.
     */
    val startDateDay: Int? get() = node.startDate.completeEpochDay()

    val endDateDay: Int? get() = node.endDate.completeEpochDay()

    val anime: AnimeFacts? get() = if (type == DiscoveryMediaType.ANIME) {
        AnimeFacts(
            episodes = node.episodes?.takeIf { it > 0 },
            season = node.season,
            seasonYear = node.seasonYear,
            studios = mainStudios
        )
    } else {
        null
    }

    val manga: MangaFacts? get() = if (type == DiscoveryMediaType.MANGA) {
        MangaFacts(
            chapters = node.chapters?.takeIf { it > 0 },
            volumes = node.volumes?.takeIf { it > 0 }
        )
    } else {
        null
    }

    /**
     * Main animation studios, in the order AniList lists them.
     *
     * `isMain` is what separates the studio that made the thing from the
     * subcontractors in the credits. A title with no flagged main studio falls
     * back to every studio on the edge list rather than claiming it had none:
     * older entries predate the flag.
     */
    private val mainStudios: List<String>
        get() {
            val edges = node.studios?.edges.orEmpty()
            val main = edges.filter { it.isMain == true }.mapNotNull { it.node?.name }
            return main.ifEmpty { edges.mapNotNull { it.node?.name } }
                .filter { it.isNotBlank() }
                .distinct()
        }

    /** The compact snapshot a collection stores and keeps after Planning changes. */
    fun toEntry(decidedAt: Long): NextUpEntry = NextUpEntry(
        key = key,
        title = title,
        coverUrl = coverUrl,
        coverColor = coverColor,
        format = format,
        year = year,
        decidedAt = decidedAt
    )
}
