package com.anisequel.data.model

/**
 * The units an entry's `progress` counts, and how far it can go.
 *
 * Split out of `MediaAiring.kt` rather than added beside [watchFraction] because
 * the inline editor needs to answer questions that file never had to: what the
 * unit is *called*, what the ceiling is when AniList has supplied a total, and
 * what one step of the stepper should write. Keeping those here means the card
 * and its pure tests cannot disagree about the clamp.
 */

/**
 * The number of units AniList has listed for this title, or null when it has not.
 *
 * A manga's progress counts chapters, not volumes: `progressVolumes` is a second
 * field the entry carries and the form has no column for, so it is preserved by
 * the save rather than drawn as the main count. Zero is AniList's "not announced
 * yet" for both [MediaNode.chapters] and [MediaNode.episodes], which is why it is
 * treated as unknown rather than as a ceiling of zero.
 */
val MediaNode.progressTotalUnits: Int?
    get() = (if (isManga) chapters else episodes)?.takeIf { it > 0 }

/** The singular unit the stepper edits: "episode" for anime, "chapter" for manga. */
val MediaNode.progressUnitNoun: String
    get() = if (isManga) "chapter" else "episode"

/**
 * The count the inline editor prints: "7 watched", "9 / 12 watched",
 * "15 read", "15 / 30 chapters read".
 *
 * The total is omitted when AniList has not supplied one. Printing "7 / 0" or
 * "7 / null" was the obvious failure here: a missing total is not a number, and
 * a bar with no ceiling is not a fraction of one.
 */
fun MediaNode.quickProgressLabel(progress: Int): String {
    val watched = clampedProgress(progress)
    val total = progressTotalUnits
    return if (isManga) {
        if (total != null) "$watched / $total chapters read" else "$watched read"
    } else {
        if (total != null) "$watched / $total watched" else "$watched watched"
    }
}

/**
 * What to tell the reader when the stepper has no ceiling.
 *
 * Explicitly not a zero percent bar and not "0 / 0": AniList genuinely has no
 * episode or chapter total for some airing shows and ongoing manga, and a
 * progress count is still meaningful for them. The line is the reason the plus
 * control does not stop at an imagined total.
 */
fun MediaNode.missingProgressTotalMessage(): String? {
    if (progressTotalUnits != null) return null
    return if (isManga) {
        "AniList hasn't listed a chapter total for this series."
    } else {
        "AniList hasn't listed an episode total for this series."
    }
}

/**
 * One step of the inline stepper, or null when the control must not be offered.
 *
 * Decrement stops at zero and never pushes a value up. Increment stops at a
 * known total and never writes past it. An unknown total still steps one unit
 * at a time, because the absence of a ceiling is not a reason to refuse a
 * change the viewer asked for; the same [Int.MAX_VALUE] guard the full editor
 * uses stops the arithmetic from overflowing into the negative.
 *
 * An unaired or cancelled title returns null for both directions. The full
 * editor hides this control entirely in that case; the inline editor keeps the
 * predicate here so UI and tests cannot make opposite decisions.
 */
fun MediaNode.steppedProgress(current: Int, delta: Int): Int? {
    if (hasNotAired) return null
    val safe = clampedProgress(current)
    return when {
        delta > 0 -> {
            val ceiling = progressTotalUnits
            if (ceiling != null && safe >= ceiling) {
                ceiling
            } else {
                (safe.toLong() + delta.toLong())
                    .coerceAtMost((ceiling ?: Int.MAX_VALUE).toLong())
                    .toInt()
            }
        }
        delta < 0 -> (safe.toLong() + delta.toLong()).coerceAtLeast(0L).toInt()
        else -> safe
    }
}

/**
 * [current] as a count this title can actually hold: never negative, and never
 * past a knowable total.
 *
 * The entry can carry a value the series cannot - a stale total that shrank
 * after a re-count, or a cached count from a malformed response - and the card
 * must not render or save "13 / 12". Clamping here means the display, the
 * stepper and the whole-entry save all read the same corrected number rather
 * than each rounding in a different direction.
 */
fun MediaNode.clampedProgress(current: Int): Int {
    val safe = current.coerceAtLeast(0)
    val ceiling = progressTotalUnits ?: return safe
    return safe.coerceAtMost(ceiling)
}

/**
 * How much anime this entry represents, in minutes.
 *
 * Watched episodes times the per-episode runtime, and only that: a total
 * episode count is not progress, and a manga has no runtime to multiply. Null
 * when the viewer has no positive progress, the runtime is missing or zero, or
 * the title is a manga - every one of those is a case where a number would be a
 * guess rather than an estimate.
 */
fun MediaNode.estimatedWatchTimeMinutes(entry: SimpleMediaListEntry? = mediaListEntry): Long? {
    if (isManga) return null
    val runtime = duration?.takeIf { it > 0 } ?: return null
    val watched = entry?.progress?.takeIf { it > 0 } ?: return null
    // The estimate multiplies the count on screen, not an over-total value
    // AniList would never accept: a progress past the series is a bad payload,
    // and the runtime of episodes that do not exist is not time watched.
    val capped = progressTotalUnits?.let { watched.coerceAtMost(it) } ?: watched
    return capped.toLong() * runtime.toLong()
}

/** [estimatedWatchTimeMinutes] as "2h 41m", "24m", "1h" or "28h 15m"; null when unavailable. */
fun MediaNode.estimatedWatchTimeLabel(entry: SimpleMediaListEntry? = mediaListEntry): String? =
    estimatedWatchTimeMinutes(entry)?.let(::formatWatchTime)

/**
 * How long the whole series would take at its own episode runtime.
 *
 * The denominator for the watch-time progress bar. It needs the same two facts
 * the estimate does - a positive runtime and an announced episode count - and
 * deliberately returns null rather than guessing when either is missing: a
 * progress bar with an invented total is a worse lie than no bar. Manga returns
 * null for the same reason [estimatedWatchTimeMinutes] does; chapters have no
 * runtime.
 */
fun MediaNode.estimatedTotalWatchTimeMinutes(): Long? {
    if (isManga) return null
    val runtime = duration?.takeIf { it > 0 } ?: return null
    val episodes = episodes?.takeIf { it > 0 } ?: return null
    return episodes.toLong() * runtime.toLong()
}

/**
 * [estimatedTotalWatchTimeMinutes] as the same compact label.
 *
 * Kept beside the watched label so the card cannot print "2h 41m of 2h 41m"
 * because one side formatted hours and the other did not.
 */
fun MediaNode.estimatedTotalWatchTimeLabel(): String? =
    estimatedTotalWatchTimeMinutes()?.let(::formatWatchTime)

/**
 * The watched share of the series, or null when there is no honest denominator.
 *
 * Progress is clamped to the total so a malformed over-total entry cannot draw a
 * bar past its own end, and zero is a real fraction (an empty bar) rather than
 * null: a tracked title with no progress still has an announced length, and the
 * bar's empty state is what says so.
 */
fun MediaNode.estimatedWatchTimeFraction(entry: SimpleMediaListEntry? = mediaListEntry): Float? {
    if (isManga) return null
    val total = progressTotalUnits ?: return null
    val watched = entry?.progress ?: return null
    return (watched.coerceIn(0, total)).toFloat() / total.toFloat()
}

/**
 * A minute count as the two units a person reads it in.
 *
 * Hours are dropped when there are none and minutes are dropped when they are
 * zero, so a whole-hour estimate says "1h" rather than "1h 0m". The caller never
 * passes zero - [estimatedWatchTimeMinutes] refuses it - but the formatter is
 * still defined there so a future caller cannot print a bare space.
 */
fun formatWatchTime(minutes: Long): String {
    val safe = minutes.coerceAtLeast(0)
    val hours = safe / 60
    val mins = safe % 60
    return when {
        hours == 0L -> "${mins}m"
        mins == 0L -> "${hours}h"
        else -> "${hours}h ${mins}m"
    }
}
