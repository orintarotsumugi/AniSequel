package com.anisequel.domain.discovery

/**
 * The three places a discovery decision can land.
 *
 * All three live on the device. Deciding "not interested" here never edits the
 * AniList Planning entry: a discovery gesture is a statement about this queue,
 * not about the reader's account, and a swipe must never silently remove a title
 * they added on the website. The collection row says when an entry is no longer
 * on Planning rather than deleting the decision.
 */
enum class DiscoveryCollection(val label: String) {
    SAVED("Saved for Later"),
    QUEUE("Next Queue"),
    NOT_INTERESTED("Not Interested")
}

/**
 * A compact snapshot of a title at decision time.
 *
 * The title, cover, format and year are copied rather than looked up live so a
 * decision survives the title leaving the Planning list, a failed refresh or an
 * offline launch. [key] remains the identity; these fields are only the label.
 */
data class NextUpEntry(
    val key: DiscoveryKey,
    val title: String,
    val coverUrl: String? = null,
    val coverColor: String? = null,
    val format: String? = null,
    val year: Int? = null,
    val decidedAt: Long = 0L
)

/**
 * The one-step undo record.
 *
 * It stores the whole collections-and-session slice, not a delta, because a
 * decision can move a title between collections and because queue order is
 * meaningful. Restoring only the moved key would put a queued title back at the
 * bottom of the queue - an undo that changes the order it claims to restore.
 */
data class NextUpUndo(
    val saved: List<NextUpEntry>,
    val queue: List<NextUpEntry>,
    val notInterested: List<NextUpEntry>,
    val picked: List<DiscoveryKey>,
    val lastPicked: DiscoveryKey?,
    val entry: NextUpEntry,
    val collection: DiscoveryCollection
)

/**
 * One media type's persisted discovery state.
 *
 * Saved and Not Interested are newest-first; Next Queue is insertion order,
 * because "next" is a position the reader can reorder. Filters and the picker
 * session share this document so an account's whole discovery state is one
 * decode and one atomic write.
 */
data class NextUpDocument(
    val saved: List<NextUpEntry> = emptyList(),
    val queue: List<NextUpEntry> = emptyList(),
    val notInterested: List<NextUpEntry> = emptyList(),
    val filters: DiscoveryFilterState = DiscoveryFilterState(),
    val picked: List<DiscoveryKey> = emptyList(),
    val lastPicked: DiscoveryKey? = null,
    val undo: NextUpUndo? = null
) {
    fun entries(collection: DiscoveryCollection): List<NextUpEntry> = when (collection) {
        DiscoveryCollection.SAVED -> saved
        DiscoveryCollection.QUEUE -> queue
        DiscoveryCollection.NOT_INTERESTED -> notInterested
    }

    /** Every decided key, across all three collections. */
    fun decidedKeys(): Set<DiscoveryKey> =
        (saved.asSequence() + queue.asSequence() + notInterested.asSequence())
            .map { it.key }
            .toSet()

    fun contains(key: DiscoveryKey): Boolean =
        saved.any { it.key == key } ||
            queue.any { it.key == key } ||
            notInterested.any { it.key == key }

    /**
     * Records a deck or picker decision and captures the one-step undo.
     *
     * The key is removed from every collection first, so a title moved from
     * Saved to Next Queue exists in exactly one place. A decision replaces the
     * previous undo record: undo is one step, not a history, and the next
     * decision is the event a reader would expect it to reverse.
     */
    fun withDecision(
        media: DiscoveryMedia,
        collection: DiscoveryCollection,
        now: Long
    ): NextUpDocument {
        val entry = media.toEntry(now)
        val withoutKey = removeEverywhere(entry.key)
        val target = when (collection) {
            DiscoveryCollection.SAVED ->
                listOf(entry) + withoutKey.saved

            DiscoveryCollection.QUEUE ->
                withoutKey.queue + entry

            DiscoveryCollection.NOT_INTERESTED ->
                listOf(entry) + withoutKey.notInterested
        }
        return withoutKey.copy(
            saved = if (collection == DiscoveryCollection.SAVED) target else withoutKey.saved,
            queue = if (collection == DiscoveryCollection.QUEUE) target else withoutKey.queue,
            notInterested = if (collection == DiscoveryCollection.NOT_INTERESTED) {
                target
            } else {
                withoutKey.notInterested
            },
            undo = NextUpUndo(
                saved = saved,
                queue = queue,
                notInterested = notInterested,
                picked = picked,
                lastPicked = lastPicked,
                entry = entry,
                collection = collection
            )
        )
    }

    /**
     * Removes a decision and returns the title to discovery.
     *
     * This is the "restore to pool" action. It clears undo for the same reason
     * every manual collection edit does: otherwise a later undo would also
     * reverse this edit, which the reader never asked it to do.
     */
    fun withoutDecision(key: DiscoveryKey): NextUpDocument =
        removeEverywhere(key).copy(
            // Returning a title to discovery must also make it eligible in the
            // picker again. Keeping it in the session's no-repeat list would
            // leave it visible in the deck but silently absent from every draw.
            picked = picked - key,
            lastPicked = lastPicked?.takeIf { it != key },
            undo = null
        )

    /** Moves an existing decision between collections, preserving its metadata. */
    fun moved(key: DiscoveryKey, target: DiscoveryCollection): NextUpDocument {
        val existing = listOf(saved, queue, notInterested)
            .asSequence()
            .flatten()
            .firstOrNull { it.key == key }
            ?: return this
        val withoutKey = removeEverywhere(key)
        return when (target) {
            DiscoveryCollection.SAVED ->
                withoutKey.copy(saved = listOf(existing) + withoutKey.saved, undo = null)

            DiscoveryCollection.QUEUE ->
                withoutKey.copy(queue = withoutKey.queue + existing, undo = null)

            DiscoveryCollection.NOT_INTERESTED ->
                withoutKey.copy(
                    notInterested = listOf(existing) + withoutKey.notInterested,
                    undo = null
                )
        }
    }

    /**
     * Moves a queued title by [offset] places, clamped to the queue.
     *
     * A no-op at either end is deliberate: the buttons disable there, and a
     * move that silently wrapped would make the last item's "down" look broken.
     */
    fun reorderQueue(key: DiscoveryKey, offset: Int): NextUpDocument {
        val index = queue.indexOfFirst { it.key == key }
        if (index < 0) return this
        val target = (index + offset).coerceIn(0, queue.lastIndex)
        if (target == index) return this
        val reordered = queue.toMutableList()
        val entry = reordered.removeAt(index)
        reordered.add(target, entry)
        return copy(queue = reordered, undo = null)
    }

    fun clearNotInterested(): NextUpDocument {
        val returned = notInterested.mapTo(mutableSetOf()) { it.key }
        return copy(
            notInterested = emptyList(),
            picked = picked.filterNot { it in returned },
            lastPicked = lastPicked?.takeIf { it !in returned },
            undo = null
        )
    }

    fun withFilters(filters: DiscoveryFilterState): NextUpDocument =
        copy(filters = filters)

    /** Records a picker pick; the session list is the no-repeat guarantee. */
    fun recordPick(key: DiscoveryKey): NextUpDocument = copy(
        picked = (picked + key).distinct(),
        lastPicked = key
    )

    /**
     * Starts a new picker session while keeping [lastPicked].
     *
     * Keeping the last pick is what lets the next draw avoid an immediate repeat
     * when more than one title is eligible; clearing it would make "start over"
     * occasionally deal the same card twice in a row.
     */
    fun clearPickSession(): NextUpDocument = copy(picked = emptyList())

    /** Restores the previous decision, or returns null when there is none. */
    fun undoLastDecision(): NextUpDocument? {
        val record = undo ?: return null
        return copy(
            saved = record.saved,
            queue = record.queue,
            notInterested = record.notInterested,
            picked = record.picked,
            lastPicked = record.lastPicked,
            undo = null
        )
    }

    /**
     * Drops every entry that does not belong to [type].
     *
     * The store is already keyed by type, but a document written by an older
     * build or a hand-edited preference file must not be trusted to respect
     * that. Filtering on load is cheaper than discovering a manga id in the
     * anime queue when the info page opens the wrong title.
     */
    fun sanitizedFor(type: DiscoveryMediaType): NextUpDocument {
        fun clean(entries: List<NextUpEntry>): List<NextUpEntry> =
            entries.filter { it.key.mediaType == type }.distinctBy { it.key }

        return copy(
            saved = clean(saved),
            queue = clean(queue),
            notInterested = clean(notInterested),
            picked = picked.filter { it.mediaType == type }.distinct(),
            lastPicked = lastPicked?.takeIf { it.mediaType == type },
            undo = undo
                ?.takeIf { it.entry.key.mediaType == type }
                ?.let { record ->
                    record.copy(
                        saved = clean(record.saved),
                        queue = clean(record.queue),
                        notInterested = clean(record.notInterested),
                        picked = record.picked.filter { it.mediaType == type }.distinct(),
                        lastPicked = record.lastPicked?.takeIf { it.mediaType == type }
                    )
                }
        )
    }

    private fun removeEverywhere(key: DiscoveryKey): NextUpDocument = copy(
        saved = saved.filterNot { it.key == key },
        queue = queue.filterNot { it.key == key },
        notInterested = notInterested.filterNot { it.key == key }
    )
}
