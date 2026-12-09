package com.anisequel.domain.usecase

/**
 * One run of episodes a theme version covers: `1-12`, a single `5`, or the
 * open-ended `13-` a still-airing show answers with.
 *
 * [end] is null for the open-ended form. It stays null all the way to the
 * screen: an open range says "from here on, as long as it runs", and closing
 * it at the last aired episode would invent coverage the service never
 * claimed.
 */
data class EpisodeSegment(val start: Int, val endInclusive: Int?) {

    /** True for `13-`: covered from [start] onward, with no stated end. */
    val isOpenEnded: Boolean get() = endInclusive == null

    /** "1–12", "5" or "13–" — the segment as a reader says it. */
    val label: String
        get() = when {
            isOpenEnded -> "$start–"
            endInclusive == start -> start.toString()
            else -> "$start–$endInclusive"
        }

    /** Whether [episode] falls inside this segment. An open end covers onward. */
    operator fun contains(episode: Int): Boolean =
        episode >= start && (endInclusive == null || episode <= endInclusive)

    /** The last episode this segment can name, or null while it is open. */
    val lastKnownEpisode: Int? get() = endInclusive
}

/**
 * Parses AnimeThemes' episode strings into merged segments.
 *
 * The service writes ranges as free text — `1-12`, `14-22, 24`, `5`, `13-` —
 * and the old model carried that text to the screen untouched, so one version
 * said "1-12" and the next said "1 - 12" and neither could be drawn as
 * coverage. Parsing here is what lets a version be shown as the episodes it
 * actually spans.
 *
 * Defensive by construction, because the text is contributor-written:
 * blank input is no segments, a token that is not a number or a number range
 * is skipped rather than guessed at, and a backwards range (`12-1`) is
 * dropped instead of swapped — the service may have meant either end, and
 * either reading could print coverage the version does not have. Overlapping
 * and adjacent closed segments merge (`1-5, 6-9` is one run), which is also
 * what makes `1-12, 12` collapse to the run it describes.
 *
 * An empty result means "unknown", never "covers nothing": a version with no
 * parseable range is displayed without coverage, not as a version that aired
 * for zero episodes.
 */
fun parseEpisodeRanges(raw: String?): List<EpisodeSegment> {
    if (raw.isNullOrBlank()) return emptyList()
    val segments = raw.split(',').mapNotNull { token ->
        val text = token.trim().replace(" ", "")
        if (text.isEmpty()) return@mapNotNull null
        val dash = text.indexOf('-')
        if (dash < 0) {
            val single = text.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            EpisodeSegment(single, single)
        } else {
            val start = text.substring(0, dash).toIntOrNull()?.takeIf { it > 0 }
                ?: return@mapNotNull null
            val tail = text.substring(dash + 1)
            if (tail.isEmpty()) {
                EpisodeSegment(start, null)
            } else {
                val end = tail.toIntOrNull()?.takeIf { it >= start } ?: return@mapNotNull null
                EpisodeSegment(start, end)
            }
        }
    }
    return mergeEpisodeSegments(segments)
}

/**
 * Overlapping or touching closed segments become one run; an open segment
 * absorbs every closed segment that starts inside it, because `13-` already
 * covers whatever follows.
 */
fun mergeEpisodeSegments(segments: List<EpisodeSegment>): List<EpisodeSegment> {
    if (segments.size < 2) return segments.sortedBy { it.start }
    val sorted = segments.sortedBy { it.start }
    val merged = mutableListOf<EpisodeSegment>()
    for (segment in sorted) {
        val last = merged.lastOrNull()
        if (last == null) {
            merged += segment
            continue
        }
        val lastEnd = last.endInclusive
        when {
            lastEnd == null -> Unit // Open-ended already covers this one.
            segment.start <= lastEnd + 1 -> {
                val segmentEnd = segment.endInclusive
                merged[merged.lastIndex] = EpisodeSegment(
                    start = last.start,
                    endInclusive = if (segmentEnd == null) null else maxOf(lastEnd, segmentEnd)
                )
            }
            else -> merged += segment
        }
    }
    return merged
}

/** "1–12, 14, 20–" — the whole list as one line, or null when nothing parsed. */
fun List<EpisodeSegment>.episodeRangesLabel(): String? =
    takeIf { it.isNotEmpty() }?.joinToString(", ") { it.label }

/**
 * Where each segment sits on a 0..1 bar ending at [totalEpisodes] (or at the
 * furthest episode any segment names, when the total is unknown).
 *
 * This is the drawing input for the coverage strip, kept beside the parser
 * because the strip's honesty rule lives here: an open-ended segment runs to
 * the end of the bar, which is the furthest thing known — never past it. A
 * show whose total is unknown and whose themes are all open-ended still gets
 * a bar that ends at the last named start, so `13-` reads as "from 13 on",
 * not as a fiction about a 13-episode series.
 *
 * Returns empty when there is nothing to draw or no positive bound exists.
 */
fun List<EpisodeSegment>.episodeCoverageFractions(totalEpisodes: Int?): List<Pair<Float, Float>> {
    if (isEmpty()) return emptyList()
    val bound = totalEpisodes?.takeIf { it > 0 }
        ?: mapNotNull { it.lastKnownEpisode ?: it.start }.maxOrNull()
        ?: return emptyList()
    if (bound <= 0) return emptyList()
    return map { segment ->
        val from = (segment.start - 1).coerceIn(0, bound) / bound.toFloat()
        val to = ((segment.endInclusive ?: bound).coerceIn(1, bound)) / bound.toFloat()
        from to maxOf(to, from)
    }
}
