package com.anisequel.domain.discovery

import kotlin.random.Random

/** Which promise "pick something" is making. */
enum class DiscoveryPickMode(val label: String) {
    NEXT_IN_QUEUE("Next in queue"),
    SURPRISE_ME("Surprise me")
}

enum class DiscoveryPickSource { QUEUE, RANDOM }

enum class DiscoveryPickStatus {
    PICKED,

    /** Every eligible title has already been picked this session. */
    EXHAUSTED,

    /** Nothing in the filtered pool is left undecided. */
    EMPTY,

    /** Queue mode was asked for, but the queue itself has no entries. */
    EMPTY_QUEUE
}

data class DiscoveryPickResult(
    val media: DiscoveryMedia? = null,
    val source: DiscoveryPickSource? = null,
    val status: DiscoveryPickStatus,
    val picked: List<DiscoveryKey> = emptyList(),
    val lastPicked: DiscoveryKey? = null
)

/**
 * The shared random picker.
 *
 * `Random` is injected so a test can pin the sequence; production passes the
 * ViewModel's one instance. The picker never owns the pool, the queue or the
 * document - it answers one question and the caller persists the returned
 * session, which keeps undo and account isolation in one place.
 */
object DiscoveryPicker {
    fun pick(
        /** The planning pool after filters, including decided titles (the queue needs them). */
        pool: List<DiscoveryMedia>,
        /** Queue entries in display order, already limited to this media type. */
        queue: List<DiscoveryKey>,
        /** Saved + queued + not-interested keys. */
        decided: Set<DiscoveryKey>,
        /** Keys picked in this session, oldest first. */
        picked: List<DiscoveryKey>,
        lastPicked: DiscoveryKey?,
        mode: DiscoveryPickMode,
        random: Random = Random.Default
    ): DiscoveryPickResult {
        val byKey = pool.associateBy { it.key }
        val pickedSet = picked.toSet()

        if (mode == DiscoveryPickMode.NEXT_IN_QUEUE) {
            if (queue.isEmpty()) {
                return DiscoveryPickResult(status = DiscoveryPickStatus.EMPTY_QUEUE)
            }
            val next = queue.asSequence()
                .filterNot { it in pickedSet }
                .mapNotNull(byKey::get)
                .firstOrNull()
            return if (next == null) {
                // Either every queue entry was picked this session, or the
                // remaining ones do not pass the active filters. Both mean this
                // session cannot deal from the queue; neither is a silent
                // fallback to a random title.
                DiscoveryPickResult(
                    status = DiscoveryPickStatus.EXHAUSTED,
                    picked = picked,
                    lastPicked = lastPicked
                )
            } else {
                result(next, DiscoveryPickSource.QUEUE, picked)
            }
        }

        val undecided = pool.filterNot { it.key in decided }
        val eligible = undecided.filterNot { it.key in pickedSet }
        if (eligible.isEmpty()) {
            return DiscoveryPickResult(
                status = if (undecided.isEmpty()) {
                    DiscoveryPickStatus.EMPTY
                } else {
                    DiscoveryPickStatus.EXHAUSTED
                },
                picked = picked,
                lastPicked = lastPicked
            )
        }

        // On the first draw after "start over", avoid dealing the title that was
        // just on screen. It is a preference, not a rule: with one candidate the
        // repeat is the only honest answer.
        val candidates = if (picked.isEmpty() &&
            lastPicked != null &&
            eligible.size > 1
        ) {
            eligible.filterNot { it.key == lastPicked }
        } else {
            eligible
        }
        val chosen = candidates[random.nextInt(candidates.size)]
        return result(chosen, DiscoveryPickSource.RANDOM, picked)
    }

    private fun result(
        media: DiscoveryMedia,
        source: DiscoveryPickSource,
        picked: List<DiscoveryKey>
    ): DiscoveryPickResult = DiscoveryPickResult(
        media = media,
        source = source,
        status = DiscoveryPickStatus.PICKED,
        picked = (picked + media.key).distinct(),
        lastPicked = media.key
    )
}
