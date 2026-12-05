package com.anisequel.data.model

import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFilterId
import com.anisequel.domain.discovery.DiscoveryFilterState
import com.anisequel.domain.discovery.DiscoveryKey
import com.anisequel.domain.discovery.DiscoveryMediaType
import com.anisequel.domain.discovery.GenreMatchMode
import com.anisequel.domain.discovery.NextUpDocument
import com.anisequel.domain.discovery.NextUpEntry
import com.anisequel.domain.discovery.NextUpUndo
import com.squareup.moshi.JsonClass

/**
 * The stored form of one media type's [NextUpDocument].
 *
 * A separate type for the same reason [StoredRecommendationPreferences] is one:
 * the domain package has no serialization dependency, and a file written by an
 * older build must be able to fail to decode without taking the engine with it.
 * Every field is defaulted, so a document written before a field existed
 * restores as "nothing selected" rather than failing the whole collection.
 *
 * The type is stored per key and per entry as well as in the DataStore key. The
 * duplication is deliberate: a copied preference file or a bug in the key
 * builder must not let a manga id into the anime queue, and [toDocument] filters
 * against the caller's expected type.
 */
@JsonClass(generateAdapter = true)
data class StoredNextUpState(
    val saved: List<StoredNextUpEntry> = emptyList(),
    val queue: List<StoredNextUpEntry> = emptyList(),
    val notInterested: List<StoredNextUpEntry> = emptyList(),
    val filters: StoredNextUpFilters = StoredNextUpFilters(),
    val picked: List<StoredNextUpKey> = emptyList(),
    val lastPicked: StoredNextUpKey? = null,
    val undo: StoredNextUpUndo? = null
) {
    fun toDocument(type: DiscoveryMediaType): NextUpDocument = NextUpDocument(
        saved = saved.mapNotNull { it.toEntry(type) },
        queue = queue.mapNotNull { it.toEntry(type) },
        notInterested = notInterested.mapNotNull { it.toEntry(type) },
        filters = filters.toState(),
        picked = picked.mapNotNull { it.toKey(type) },
        lastPicked = lastPicked?.toKey(type),
        undo = undo?.toUndo(type)
    ).sanitizedFor(type)

    companion object {
        fun from(document: NextUpDocument): StoredNextUpState = StoredNextUpState(
            saved = document.saved.map(StoredNextUpEntry::from),
            queue = document.queue.map(StoredNextUpEntry::from),
            notInterested = document.notInterested.map(StoredNextUpEntry::from),
            filters = StoredNextUpFilters.from(document.filters),
            picked = document.picked.map(StoredNextUpKey::from),
            lastPicked = document.lastPicked?.let(StoredNextUpKey::from),
            undo = document.undo?.let(StoredNextUpUndo::from)
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredNextUpKey(
    val mediaType: String? = null,
    val mediaId: Int = 0
) {
    fun toKey(expected: DiscoveryMediaType): DiscoveryKey? {
        if (mediaId <= 0) return null
        val type = DiscoveryMediaType.fromApi(mediaType) ?: return null
        if (type != expected) return null
        return DiscoveryKey(type, mediaId)
    }

    companion object {
        fun from(key: DiscoveryKey): StoredNextUpKey = StoredNextUpKey(
            mediaType = key.mediaType.apiValue,
            mediaId = key.mediaId
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredNextUpEntry(
    val key: StoredNextUpKey = StoredNextUpKey(),
    val title: String = "",
    val coverUrl: String? = null,
    val coverColor: String? = null,
    val format: String? = null,
    val year: Int? = null,
    val decidedAt: Long = 0L
) {
    fun toEntry(expected: DiscoveryMediaType): NextUpEntry? {
        val identity = key.toKey(expected) ?: return null
        val label = title.takeIf { it.isNotBlank() } ?: return null
        return NextUpEntry(
            key = identity,
            title = label,
            coverUrl = coverUrl,
            coverColor = coverColor,
            format = format,
            year = year,
            decidedAt = decidedAt
        )
    }

    companion object {
        fun from(entry: NextUpEntry): StoredNextUpEntry = StoredNextUpEntry(
            key = StoredNextUpKey.from(entry.key),
            title = entry.title,
            coverUrl = entry.coverUrl,
            coverColor = entry.coverColor,
            format = entry.format,
            year = entry.year,
            decidedAt = entry.decidedAt
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredNextUpFilters(
    val choices: Map<String, List<String>> = emptyMap(),
    val ranges: Map<String, StoredNextUpRange> = emptyMap(),
    val genreMatch: String? = GenreMatchMode.ANY.name,
    val includeUnknown: Boolean = false
) {
    fun toState(): DiscoveryFilterState {
        val decodedChoices = choices.mapNotNull { (rawId, values) ->
            val id = filterId(rawId) ?: return@mapNotNull null
            val cleaned = values.filter { it.isNotBlank() }.toSet()
            if (cleaned.isEmpty()) null else id to cleaned
        }.toMap()
        val decodedRanges = ranges.mapNotNull { (rawId, value) ->
            val id = filterId(rawId) ?: return@mapNotNull null
            val min = value.min
            val max = value.max
            if (min > max) null else id to (min..max)
        }.toMap()
        return DiscoveryFilterState(
            choices = decodedChoices,
            ranges = decodedRanges,
            genreMatch = runCatching { GenreMatchMode.valueOf(genreMatch.orEmpty()) }
                .getOrDefault(GenreMatchMode.ANY),
            includeUnknown = includeUnknown
        )
    }

    companion object {
        fun from(state: DiscoveryFilterState): StoredNextUpFilters = StoredNextUpFilters(
            choices = state.choices.entries.associate { (id, values) ->
                id.name to values.toList()
            },
            ranges = state.ranges.entries.associate { (id, range) ->
                id.name to StoredNextUpRange(range.first, range.last)
            },
            genreMatch = state.genreMatch.name,
            includeUnknown = state.includeUnknown
        )
    }
}

@JsonClass(generateAdapter = true)
data class StoredNextUpRange(
    val min: Int = 0,
    val max: Int = 0
)

@JsonClass(generateAdapter = true)
data class StoredNextUpUndo(
    val saved: List<StoredNextUpEntry> = emptyList(),
    val queue: List<StoredNextUpEntry> = emptyList(),
    val notInterested: List<StoredNextUpEntry> = emptyList(),
    val picked: List<StoredNextUpKey> = emptyList(),
    val lastPicked: StoredNextUpKey? = null,
    val entry: StoredNextUpEntry = StoredNextUpEntry(),
    val collection: String? = null
) {
    fun toUndo(type: DiscoveryMediaType): NextUpUndo? {
        val decided = entry.toEntry(type) ?: return null
        val target = runCatching { DiscoveryCollection.valueOf(collection.orEmpty()) }
            .getOrNull() ?: return null
        return NextUpUndo(
            saved = saved.mapNotNull { it.toEntry(type) },
            queue = queue.mapNotNull { it.toEntry(type) },
            notInterested = notInterested.mapNotNull { it.toEntry(type) },
            picked = picked.mapNotNull { it.toKey(type) },
            lastPicked = lastPicked?.toKey(type),
            entry = decided,
            collection = target
        )
    }

    companion object {
        fun from(undo: NextUpUndo): StoredNextUpUndo = StoredNextUpUndo(
            saved = undo.saved.map(StoredNextUpEntry::from),
            queue = undo.queue.map(StoredNextUpEntry::from),
            notInterested = undo.notInterested.map(StoredNextUpEntry::from),
            picked = undo.picked.map(StoredNextUpKey::from),
            lastPicked = undo.lastPicked?.let(StoredNextUpKey::from),
            entry = StoredNextUpEntry.from(undo.entry),
            collection = undo.collection.name
        )
    }
}

private fun filterId(raw: String): DiscoveryFilterId? =
    runCatching { DiscoveryFilterId.valueOf(raw) }.getOrNull()
