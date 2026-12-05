package com.anisequel.data.model

/**
 * One opening or ending theme, as the title page draws it.
 *
 * ## Where this comes from
 *
 * Not AniList. AniList GraphQL has no theme-song fields at all - not on Media,
 * not behind a relation - so this is the one thing on the title page fetched
 * from a second service. [com.anisequel.data.network.AnimeThemesApi] reads the
 * public AnimeThemes.moe GraphQL API, matched to the title by its AniList
 * resource mapping rather than by name.
 *
 * [label] is the theme's own slug (OP1, ED2) where the service has one; the
 * sequence number is not always present even when the slug carries it, which is
 * why the slug is preferred and a sequence fallback exists in the mapper.
 *
 * [videoUrl] and [audioUrl] are direct streams. The page plays them in its own
 * dialog rather than handing the URL to another app: an external browser leaves
 * the title page and cannot tell a dead CDN link from a codec the device
 * refuses. The player is deliberately not Media3 - see ThemeSongPlayerDialog
 * for what the framework handoff costs and saves.
 */
data class ThemeSong(
    /** OP1, ED2, and so on - the badge on the card. */
    val label: String,
    /** OP or ED. Kept apart from [label] so the header can count each. */
    val type: String,
    /** The song title, when AnimeThemes has it. */
    val title: String? = null,
    /** The performer(s), joined for one line, when the service lists any. */
    val artist: String? = null,
    /** A direct video URL, or null when the theme has no playable video. */
    val videoUrl: String? = null,
    /** The optional audio-only track. Most themes have one, some do not. */
    val audioUrl: String? = null,
    /** Card artwork: the title's own cover, or the theme's own image when it has one. */
    val artworkUrl: String? = null,
    /** The episodes the version covers, e.g. 1-13, when AnimeThemes says. */
    val episodes: String? = null,
    /** True when the entry is marked as a spoiler on AnimeThemes. */
    val spoiler: Boolean = false
) {
    val isOpening: Boolean get() = type.equals("OP", ignoreCase = true)
    val isEnding: Boolean get() = type.equals("ED", ignoreCase = true)

    /**
     * "Opening 1", "Ending 2": what the badge's OP1/ED2 means, in words.
     *
     * The card has a badge's width to say OP1 and a reader who knows the shorthand;
     * the player opens on its own screen and has the room to spell it out, which is
     * also the only way the surface says which half of the show is playing. The
     * sequence is read off the label because that is where AnimeThemes puts it: the
     * model has no separate number, and inventing one from the list position would
     * number an ending 1 as "Ending 3" when it follows two openings.
     */
    val kindLabel: String
        get() {
            val kind = if (isEnding) "Ending" else "Opening"
            val sequence = label.filter { it.isDigit() }
            return if (sequence.isEmpty()) kind else "$kind $sequence"
        }
}

/**
 * Which tab the rail can actually draw, given the reader's saved choice.
 *
 * The saved selection is a preference, not a promise that the list still has that
 * side. A refresh can take the endings away under a reader who had Endings up, and
 * the old code kept the flag and drew an empty rail with the openings one chip
 * away. Returning the only non-empty side is what makes the tab survive a list
 * that changed under it.
 */
fun List<ThemeSong>.themeSongsShowEndings(selectedEndings: Boolean): Boolean {
    val hasOpenings = any { it.isOpening }
    val hasEndings = any { it.isEnding }
    return when {
        !hasEndings -> false
        !hasOpenings -> true
        else -> selectedEndings
    }
}

/** The header second line: "2 openings · 2 endings". */
fun List<ThemeSong>.themeSongsSummary(): String {
    val openings = count { it.isOpening }
    val endings = count { it.isEnding }
    val parts = buildList {
        if (openings > 0) add(if (openings == 1) "1 opening" else "$openings openings")
        if (endings > 0) add(if (endings == 1) "1 ending" else "$endings endings")
    }
    return parts.joinToString(" · ")
}
