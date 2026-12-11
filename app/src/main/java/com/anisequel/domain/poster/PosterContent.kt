package com.anisequel.domain.poster

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.countryLabel
import com.anisequel.data.model.displayName
import com.anisequel.data.model.durationLabel
import com.anisequel.data.model.englishName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.genreList
import com.anisequel.data.model.isManga
import com.anisequel.data.model.nativeName
import com.anisequel.data.model.posterUrl
import com.anisequel.data.model.releaseLabel
import com.anisequel.data.model.romajiName
import com.anisequel.data.model.seasonLabel
import com.anisequel.data.model.staffList
import com.anisequel.data.model.statusLabel
import com.anisequel.data.model.studioCredits
import com.anisequel.data.model.synopsis
import com.anisequel.data.model.topRankingLabel
import java.util.Locale

/** One switchable line of the poster, already spelled for paper. */
data class PosterFact(
    val element: PosterElement,
    val label: String,
    val value: String
)

/**
 * Everything the poster draws for one title, with only what it can honestly say.
 *
 * ## Why this is resolved once, outside the renderer
 *
 * The preview and the export have to agree, and they are drawn by the same
 * functions against the same value. Resolving here also means the "is this
 * available at all?" decisions - a novel has no episodes, an unannounced title
 * has no season - are made in one place from the app's existing display helpers
 * rather than re-derived per layout.
 *
 * ## Why an absent value is null and never a placeholder
 *
 * A poster that reads "N/A" three times is a poster about missing data. An
 * element with nothing behind it is left out of [facts], and the design's
 * visibility for it becomes inert instead of printing an apology.
 */
data class PosterContent(
    val mediaId: Int,
    val isManga: Boolean,
    val title: String,
    val subtitle: String?,
    val nativeTitle: String?,
    val synopsis: String?,
    val allGenres: List<String>,
    val genres: List<String>,
    val facts: List<PosterFact>,
    val studio: String?,
    val author: String?,
    val artist: String?,
    val score: String?,
    val coverUrl: String?,
    val bannerUrl: String?,
    val accentArgb: Int?,
    /**
     * The episode count on its own, for the layouts that headline it beside the score.
     *
     * Kept apart from [facts] because it is drawn at display size in a cluster of its
     * own, not as a chip or a line of metadata - the same number, two jobs.
     */
    val episodeCount: String? = null,
    /** The story as AniList wrote it, before the layout's line provider truncates it. */
    val fullSynopsis: String? = synopsis,
    /** What the recogniser lifted off the front and the reader kept switched on. */
    val synopsisSignals: List<PosterSynopsisSignal> = emptyList(),
    /**
     * How much of the story the reader asked the poster to show.
     *
     * A layout still owns the room it can afford; this is the request it
     * answers within that room, carried on the content because the layouts
     * already read everything they draw from here.
     */
    val requestLength: PosterSynopsisLength = PosterSynopsisLength.CLIPPED
) {
    val elements: Set<PosterElement> = buildSet {
        if (title.isNotBlank() && title != "Unknown Title") add(PosterElement.TITLE)
        // The second line is offered only when it says something the title does
        // not. Resolving already refuses the title's own text (see
        // `resolvePosterContent`), and the guard repeats it here because a
        // `PosterContent` can also be built by hand: an offered switch that
        // draws the title twice is worse than no switch.
        val otherTitle = subtitle?.takeIf { candidate ->
            candidate.isNotBlank() &&
                !candidate.trim().equals(title.trim(), ignoreCase = true)
        }
        if (otherTitle != null) add(PosterElement.SUBTITLE)
        if (coverUrl != null || bannerUrl != null) add(PosterElement.COVER)
        // Null *or* blank. A cleared synopsis reaches here as the empty string since
        // `PosterSynopsis` stopped trimming it, and an element whose text is blank is
        // an element with nothing behind it - the rule the class KDoc states.
        if (!synopsis.isNullOrBlank()) add(PosterElement.SYNOPSIS)
        if (allGenres.isNotEmpty()) add(PosterElement.GENRES)
        if (studio != null) add(PosterElement.STUDIO)
        if (author != null) add(PosterElement.AUTHOR)
        if (artist != null) add(PosterElement.ARTIST)
        if (score != null) add(PosterElement.SCORE)
        facts.forEach { add(it.element) }
    }

    /** Whether the design switches [element] on *and* this title has something to show. */
    fun shows(element: PosterElement, design: PosterDesign): Boolean =
        element in design.visibleElements && element in elements
}

/**
 * Resolves the poster content for [media], applying this title's edits.
 *
 * [coverUrl] is handed in because the app's chosen artwork can come from a store
 * this package has no business reading; [posterUrl] is only the fallback.
 */
/**
 * The other name AniList has for this title, for the slot under it.
 *
 * Romaji first, English second - the same order AniList's own title prefers - and
 * never the title itself twice. Exposed rather than inlined because the studio's
 * tagline field starts from this line and its Clear button returns to it, and a UI
 * that guessed at the order would offer a spelling the poster does not use.
 */
fun MediaNode.alternateSpelling(title: String): String? = listOfNotNull(
    romajiName?.takeIf { !it.isSamePosterTitle(title) },
    englishName?.takeIf { !it.isSamePosterTitle(title) }
).firstOrNull()

/**
 * Whether this name is [other] again - the same words, differing only in case or
 * padding.
 *
 * The spelling check used to be exact, so a romaji name that differed from the
 * displayed title only by capitalisation was offered under it as its own
 * alternate spelling, and the poster printed the title twice in two sizes -
 * the words a reader would call a duplicate, because they are one.
 */
private fun String.isSamePosterTitle(other: String): Boolean =
    trim().equals(other.trim(), ignoreCase = true)

fun resolvePosterContent(
    media: MediaNode,
    edits: PosterMediaEdits,
    coverUrl: String? = media.posterUrl,
    bannerUrl: String? = media.bannerImage,
    accentArgb: Int? = null
): PosterContent {
    val normalized = edits.normalized()
    val title = normalized.titleOverride ?: media.displayName
    val subtitle = media.alternateSpelling(title)
    // The one line under the title, resolved as a chain and deduped against the
    // title itself: the reader's tagline first, then the other spelling, then the
    // native name. A tagline typed equal to the title (or an alternate spelling
    // that differs only in case) must not print the title twice - it falls
    // through to the next candidate, and if none is different there is no line.
    val subtitleLine = listOfNotNull(
        normalized.taglineOverride?.takeIf { it.isNotBlank() },
        subtitle,
        media.nativeName
    ).firstOrNull { candidate ->
        candidate.isNotBlank() && !candidate.isSamePosterTitle(title)
    }
    val allGenres = media.genreList
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
    val genres = allGenres.filterNot { it in normalized.hiddenGenres }
    val credits = posterCredits(media)
    // The recogniser reads the *edited* story, so a reader who rewrote the synopsis
    // gets their own words printed rather than AniList's notes about them.
    val sourceSynopsis = normalized.synopsisOverride ?: media.synopsis
    val story = PosterSynopsis.recognize(sourceSynopsis)
    // The recogniser answers `""` both for "AniList has no story" and for "the reader
    // cleared it", and those are not the same thing: the first is `null`, so the
    // element is not offered at all; the second is an empty string the poster prints
    // because the reader asked for it. Restore the distinction from the source rather
    // than from the recogniser's body.
    val storyBody = if (sourceSynopsis == null) null else story.body
    // `null` is "never asked", and the answer the recogniser found is the right one.
    // A set is the reader's decision, and an empty set - show me everything - has to
    // survive as a decision rather than turning back into `null` and re-lifting the
    // notes they just switched off.
    val hidden = normalized.hiddenSignals
    val visibleSignals = if (hidden == null) story.signals else story.signals - hidden
    return PosterContent(
        mediaId = media.id,
        isManga = media.isManga,
        title = title,
        // The reader's line replaces the alternate spelling in the same slot. A
        // template cannot carry one (it belongs to this title), so the fallback
        // stays: clear the tagline and the romaji name comes back rather than a gap.
        subtitle = subtitleLine,
        nativeTitle = media.nativeName?.takeIf { candidate ->
            !candidate.isSamePosterTitle(title)
        },
        // The recogniser already removed what it recognised off the front, so the
        // poster prints the story and not its preamble. Which notes it removed is
        // kept beside it for the Content tab, which is the only place that can say.
        synopsis = storyBody,
        fullSynopsis = storyBody,
        synopsisSignals = visibleSignals,
        requestLength = normalized.synopsisLength,
        allGenres = allGenres,
        genres = genres,
        facts = posterFacts(media),
        studio = media.studioCredits.firstOrNull { it.isMain }?.name
            ?: media.studioCredits.firstOrNull()?.name,
        author = credits.author,
        artist = credits.artist,
        score = media.averageScore?.takeIf { it > 0 }?.let { "$it%" },
        coverUrl = coverUrl,
        bannerUrl = bannerUrl,
        accentArgb = accentArgb,
        // The count on its own, for the layouts that set it beside the score. Gated
        // on the type exactly as the "Episodes" fact is, so the two cannot disagree.
        episodeCount = media.episodes?.takeIf { !media.isManga && it > 0 }?.toString()
    )
}

private data class PosterCredits(val author: String?, val artist: String?)

/**
 * Who wrote and who drew the title, read off the crew's roles.
 *
 * AniList has no `author` field: the answer is in `staff.edges`, under roles the
 * detail query spells "Story", "Art", "Story & Art" or "Original Creator". A
 * title whose crew the app has not loaded has no roles to read, so both are null
 * rather than guessed from the first name in the list.
 */
private fun posterCredits(media: MediaNode): PosterCredits {
    // Built by a loop rather than `mapNotNull`: with the lambda ending in
    // `role to name` and a `?: return null` above it, Kotlin resolved the call
    // against this function's return type instead of the call's own, even with
    // both type arguments written out, and reported the `null` as a value for
    // `PosterCredits`.
    val staff = mutableListOf<Pair<String, String>>()
    media.staffList.forEach { edge ->
        val name = edge.node?.name?.full?.takeIf { it.isNotBlank() }
        if (name != null) staff += edge.role.orEmpty() to name
    }
    fun match(vararg roles: String): String? = staff.firstOrNull { (role, _) ->
        role.split(',', '&', '/')
            .map { it.trim().lowercase(Locale.ROOT) }
            .any { it in roles }
    }?.let { (_, name) -> name }
    if (!media.isManga) return PosterCredits(author = null, artist = null)
    val combined = match("story & art")
    val author = combined ?: match("story", "original creator", "original story")
    val artist = combined ?: match("art")
    return PosterCredits(author = author, artist = artist?.takeIf { it != author })
}

/**
 * The fact lines this title can fill, in the order a poster reads them.
 *
 * Formats and statuses are worded through the same helpers the Info page uses,
 * so a poster printed from a "TV Short" cannot disagree with the card behind it.
 */
private fun posterFacts(media: MediaNode): List<PosterFact> = buildList {
    fun add(element: PosterElement, label: String, value: String?) {
        val trimmed = value?.trim()?.takeIf { it.isNotBlank() } ?: return
        add(PosterFact(element = element, label = label, value = trimmed))
    }
    val manga = media.isManga
    add(
        PosterElement.EPISODES,
        "Episodes",
        media.episodes?.takeIf { !manga && it > 0 }?.toString()
    )
    add(
        PosterElement.CHAPTERS,
        "Chapters",
        // Gated on the type like episodes and volumes: an anime node that carries
        // a stray chapter count would otherwise print "Chapters" on a TV series.
        media.chapters?.takeIf { manga && it > 0 }?.toString()
    )
    add(
        PosterElement.VOLUMES,
        "Volumes",
        media.volumes?.takeIf { manga && it > 0 }?.toString()
    )
    add(PosterElement.SEASON, "Season", media.seasonLabel)
    add(
        PosterElement.RELEASE,
        "Release",
        media.releaseLabel.takeIf { it.isNotBlank() && it != "TBA" }
    )
    add(
        PosterElement.STATUS,
        "Status",
        media.status?.takeIf { it.isNotBlank() }?.let { media.statusLabel }
    )
    add(
        PosterElement.FORMAT,
        "Format",
        media.format?.takeIf { it.isNotBlank() }?.let { media.formatLabel }
    )
    add(
        PosterElement.DURATION,
        // Anime only, and gated on the type for the same reason chapters are: a
        // manga node carrying a stray runtime would print an episode length.
        "Episode length",
        media.durationLabel.takeIf { !media.isManga }
    )
    add(PosterElement.COUNTRY, "Country", media.countryLabel)
    add(PosterElement.RANK, "Ranking", media.topRankingLabel)
}
