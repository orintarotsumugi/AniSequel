package com.anisequel.ui.poster.render

import com.anisequel.domain.poster.PosterContent
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterCustomText
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Everything the planner needs that is not a canvas.
 *
 * The title and the synopsis overrides already live in [content]; keeping them
 * there is what makes the preview, the export and the "reset text" control read
 * one value instead of three.
 */
data class PosterComposition(
    val content: PosterContent,
    val design: PosterDesign,
    val customTexts: List<PosterCustomText> = emptyList(),
    /** The artwork the loader produced; absent art falls back to a drawn stand-in. */
    val art: PosterArtwork = PosterArtwork()
)

/** The images a poster can use, 1080-units worth of pixels each. */
data class PosterArtwork(
    val cover: ImageBitmap? = null,
    val banner: ImageBitmap? = null
) {
    /** The picture a full-bleed slot wants: the banner when there is one, else the cover. */
    val hero: ImageBitmap?
        get() = banner ?: cover
}

/** A spoke of the poster's informational wheel, resolved once. */
internal class PosterFacts(composition: PosterComposition) {
    val theme: PosterThemeSpec = posterThemeSpec(composition.design.theme, composition.content.accentArgb)
    val palette: PosterPaletteSpec get() = theme.palette

    private val content = composition.content
    private val design = composition.design
    private val art = composition.art

    fun shows(element: PosterElement): Boolean = content.shows(element, design)

    val title: String? = content.title
        .takeIf { shows(PosterElement.TITLE) }

    // The line under the title is its own element (Other title), off unless
    // the reader switched it on: it used to ride on TITLE, which printed the
    // title twice in two languages with no way to decline the second. The
    // text is resolved once in PosterContent (tagline, alternate spelling,
    // native name) and deduped against the title there; the guard repeats
    // here because a PosterContent can also be built by hand.
    val subtitle: String? = content.subtitle.takeIf { candidate ->
        shows(PosterElement.SUBTITLE) &&
            !candidate.isNullOrBlank() &&
            !candidate.trim().equals(content.title.trim(), ignoreCase = true)
    }

    val synopsis: String? = content.synopsis?.takeIf { shows(PosterElement.SYNOPSIS) }

    val episodeCount: String? = content.episodeCount?.takeIf { shows(PosterElement.EPISODES) }

    val score: String? = if (shows(PosterElement.SCORE)) content.score else null

    val rank: String? = if (shows(PosterElement.RANK)) {
        content.facts.firstOrNull { it.element == PosterElement.RANK }?.value
    } else {
        null
    }

    val genres: List<String> = content.genres.takeIf { shows(PosterElement.GENRES) }.orEmpty()

    val credits: List<Pair<String, String>> = buildList {
        if (shows(PosterElement.STUDIO)) content.studio?.let { add("Studio" to it) }
        if (shows(PosterElement.AUTHOR)) content.author?.let { add("Author" to it) }
        if (shows(PosterElement.ARTIST)) content.artist?.let { add("Artist" to it) }
    }

    val customTexts: List<PosterCustomText> =
        composition.customTexts.filter { it.visible && it.text.isNotBlank() }

    /**
     * The issue line a magazine prints beside its masthead: format, season and
     * status, in that order, for the facts the reader switched on.
     */
    val issueLine: String = listOf(
        PosterElement.FORMAT,
        PosterElement.SEASON,
        PosterElement.STATUS
    ).mapNotNull { element ->
        if (!shows(element)) null else content.facts.firstOrNull { it.element == element }?.value
    }.joinToString("  /  ")

    val coverArt: ImageBitmap? = art.cover?.takeIf { shows(PosterElement.COVER) } ?: art.banner?.takeIf {
        shows(PosterElement.COVER)
    }
    val heroArt: ImageBitmap? = art.hero.takeIf { shows(PosterElement.COVER) }

    /**
     * No artwork, but the poster still wants a picture: the initials tile.
     *
     * A poster of an empty frame is worse than a poster of a designed tile, and a
     * load that is merely slow must not be mistaken for a title without a cover.
     */
    // The reader's switch, not `shows` (which also requires a cover URL to
    // exist): the slot is chosen by the reader, and it must not vanish - and the
    // layout with it - for a title with no picture yet, or while one loads.
    val wantsArt: Boolean = PosterElement.COVER in design.visibleElements
    val initials: String = initialsOf(title)

    /** The colour of the episode headline, before any effect is drawn behind it. */
    val episodeInk: androidx.compose.ui.graphics.Color = when (design.episodeAccent) {
        PosterEpisodeAccent.INK -> palette.ink
        PosterEpisodeAccent.ACCENT -> palette.accent
        // The page's own paper colour, with ink as the fallback for a palette
        // where the accent and paper coincide. The old branch returned `ink`
        // whenever accent != ink - every shipped theme - so "Paper" and "Poster
        // ink" were the same control.
        PosterEpisodeAccent.PAPER -> palette.paper.takeIf { palette.accent != it } ?: palette.ink
        PosterEpisodeAccent.SECOND_INK -> palette.accentInk
    }

    val episodeEffect: PosterEpisodeEffect = design.episodeEffect

    /**
     * The facts shown as a running line, in reading order.
     *
     * The episode count is left out when it is headlined beside the score, because
     * the same number twice on one poster was the one repetition a reader could
     * actually see.
     */
    fun metaLine(exclude: Set<PosterElement> = emptySet()): String {
        val order = listOf(
            PosterElement.EPISODES to "eps",
            PosterElement.CHAPTERS to "ch",
            PosterElement.VOLUMES to "vols",
            PosterElement.SEASON to "",
            PosterElement.RELEASE to "",
            PosterElement.STATUS to "",
            PosterElement.FORMAT to "",
            PosterElement.DURATION to "",
            PosterElement.COUNTRY to ""
        )
        return order.mapNotNull { (element, suffix) ->
            if (element == PosterElement.EPISODES && episodeCount != null) return@mapNotNull null
            if (element in exclude || !shows(element)) return@mapNotNull null
            val value = content.facts.firstOrNull { it.element == element }?.value
                ?: return@mapNotNull null
            if (suffix.isBlank()) value else "$value $suffix"
        }.joinToString("  ·  ")
    }
}

/**
 * The one or two letters a title's placeholder tile shows.
 *
 * CJK titles take their first character, which is a word; Latin titles take the
 * initials of their first two significant words, skipping the articles that
 * would otherwise make every tile read "T".
 */
private fun initialsOf(title: String?): String {
    val trimmed = title?.trim().orEmpty()
    if (trimmed.isEmpty()) return "?"
    val first = trimmed.first()
    if (first.code >= 0x2E80) return first.toString()
    val skip = setOf("the", "a", "an", "of", "to", "in", "on", "no", "ni")
    val words = trimmed.split(' ', '-', '_', ':', '—')
        .filter { it.isNotBlank() && it.first().isLetterOrDigit() }
    val significant = words.firstOrNull { it.lowercase() !in skip } ?: words.firstOrNull()
    val second = words.dropWhile { it != significant }.drop(1)
        .firstOrNull { it.first().isUpperCase() && it.lowercase() !in skip }
    return buildString {
        significant?.firstOrNull()?.let { append(it) }
        second?.firstOrNull()?.let { append(it) }
    }.uppercase().ifEmpty { "?" }
}


/**
 * This composition with its artwork attached.
 *
 * The images arrive from Coil after the state was built, so the composition is
 * copied rather than the design model carrying a nullable picture through every
 * layer that never looks at it.
 */
fun PosterComposition.takingArtwork(artwork: PosterArtwork): PosterComposition =
    copy(art = artwork)
