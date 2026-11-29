package com.anisequel.ui.components.detail.info

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.compactCount
import com.anisequel.data.model.countryLabel
import com.anisequel.data.model.hasNotAired
import com.anisequel.data.model.isManga
import com.anisequel.data.model.releaseLabel
import com.anisequel.data.model.seasonLabel
import com.anisequel.data.model.sourceLabel

/**
 * The Details grid's facts, as pure data.
 *
 * Split out of the composable so the loading state can be pinned: the summary
 * node has no episode count, so the old `remember(media, untrackedAiring)` block
 * kept the first pass's "TBA" after the detail response had supplied the number. While the
 * detail is in flight an unknown count is [PENDING_VALUE]; only a completed load
 * that still has no count is "TBA".
 *
 * A manga with volumes but no chapter count omits the Chapters row rather than
 * printing "Chapters TBA" and "Volumes 12" together - the two read as a
 * contradiction, and the volume count is the only length AniList actually gave.
 */
internal fun infoSpecFacts(
    media: MediaNode,
    airingSpecValue: String?,
    isDetailLoading: Boolean,
    showPopularity: Boolean,
    showLength: Boolean = true
): List<Pair<String, String>> = buildList {
    // Nova already states the length in its four-up strip, so its Details card
    // asks for the production facts only; the classic page has no strip and keeps
    // the length rows. The flag is also the reason the strip can say "Chapters"
    // while the grid below it does not.
    if (showLength) {
        if (media.isManga) {
            val chapters = media.chapters?.takeIf { it > 0 }
            val volumes = media.volumes?.takeIf { it > 0 }
            if (chapters != null) {
                add("Chapters" to chapters.toString())
            } else if (volumes == null) {
                add("Chapters" to if (isDetailLoading) PENDING_VALUE else "TBA")
            }
            volumes?.let { add("Volumes" to it.toString()) }
        } else {
            add("Episodes" to pendingCount(media.episodes, isDetailLoading))
            // AniList's `duration` is the length of *one episode*, not of the
            // series. The row was labelled "Duration", which read as the whole
            // runtime - a twelve-episode show said "24m" as though it were
            // twenty-four minutes long. Manga carry no episode length, so the
            // row only exists on the anime side of this branch.
            media.duration?.takeIf { it > 0 }?.let { minutes ->
                add("Episode length" to if (minutes == 1) "1 min" else "${minutes}m")
            }
        }
    }
    // The values are printed as their own helpers spell them. This grid used
    // to uppercase some of them ("WINTER 2019", "FINISHED") and not others
    // ("TV", "Original"), so one card mixed two typographic conventions -
    // and `InfoFact` already uppercases the *label*, which is where the
    // distinction belongs.
    media.seasonLabel?.let { add("Season" to it) }
    // The detail query has always carried `countryOfOrigin`; the grid never
    // read it. A raw "JP" is a database leaking, so the model spells it.
    media.countryLabel?.let { add("Country" to it) }
    // Score, status and format are deliberately absent: the hero's chips
    // already state all three, and printing them again eight lines down made
    // the page look like it had two sources that disagreed about the title.
    // `meanScore` was dropped for the same reason in the other direction: it
    // is the hero's rating a second time under a different name - and an
    // unrated title answers 0, which every row beside it already suppresses.
    // Belt and braces with the card's own gate: a manga has no episode schedule,
    // and this pure builder is also the one tests and future hosts call.
    if (!media.isManga) airingSpecValue?.let { add("Next episode" to it) }
    media.sourceLabel?.let { add("Source" to it) }
    if (showPopularity) {
        media.popularity?.takeIf { it > 0 }?.let {
            // A six-digit popularity was printed in full and wrapped the cell onto
            // a second line; "187.5K" is the same fact in the space it has.
            add("Popularity" to compactCount(it))
        }
    }
    media.releaseLabel.takeIf { it != "TBA" }?.let {
        // "Started Apr 5, 2027" is a tense the date does not have. AniList
        // reports a start date for unreleased titles too.
        add((if (media.hasNotAired) "Starts" else "Started") to it)
    }
    // When it finished, which the card could not say at all: the start date
    // was the only date in the response the grid read. The label follows the
    // status rather than the date, because "Ends" on a finished show is as
    // wrong as "Finished" on one still airing.
    media.endDate?.takeIf { it.year != null }?.let { end ->
        val label = when {
            media.status.equals("FINISHED", ignoreCase = true) -> "Finished"
            media.status.equals("RELEASING", ignoreCase = true) -> "Ends"
            // An announced title carries a planned end date just the same;
            // the `else` arm used to call it "Ended", so the grid said
            // "Starts Apr 2027" and "Ended Sep 2027" two rows apart.
            media.hasNotAired -> "Ends"
            else -> "Ended"
        }
        add(label to end.formatted)
    }
}

private fun pendingCount(value: Int?, isLoading: Boolean): String =
    value?.takeIf { it > 0 }?.toString() ?: if (isLoading) PENDING_VALUE else "TBA"

/** The one spelling of "not answered yet", shared by both length rows. */
private const val PENDING_VALUE = "…"
