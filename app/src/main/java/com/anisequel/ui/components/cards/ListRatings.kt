package com.anisequel.ui.components.cards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.ui.components.detail.ScoreFormat
import com.anisequel.ui.components.detail.formatScore
import kotlin.math.roundToInt

/**
 * Whose list a library card is drawing.
 *
 * The distinction exists because the same card is drawn for two different owners -
 * the reader's own Library and somebody else's profile - and the two are configured
 * separately. It is *not* a fact about the entry: an AniList list entry carries one
 * score, and it belongs to whoever's list it came from. That is why this is a
 * parameter rather than, say, `entry.score != null` meaning "mine".
 */
enum class ListOwner {
    /** The signed-in reader's own list, on the Library page. */
    MINE,

    /** Somebody else's list, on their profile. */
    THEIRS
}

/**
 * The two rating switches, read together.
 *
 * Both default to on: the personal score is the number a reader opens a library for,
 * and the community average is the fallback that has always been drawn. Off means
 * "show the average instead", never "show nothing" - an unrated entry has no personal
 * number to hide, and a card that lost its only number would look broken.
 */
data class ListRatingVisibility(
    val showMine: Boolean = true,
    val showTheirs: Boolean = true
) {
    fun shows(owner: ListOwner): Boolean = when (owner) {
        ListOwner.MINE -> showMine
        ListOwner.THEIRS -> showTheirs
    }

    companion object {
        val DEFAULT = ListRatingVisibility()
    }
}

/**
 * Handed down from the app root, beside [LocalCardDesign].
 *
 * A composition local for the same reason the card design is one: the switch lives in
 * Settings, the cards live in two screens and four list modes, and threading a
 * boolean through every layer between them is how one caller ends up not being told.
 */
val LocalListRatings = staticCompositionLocalOf { ListRatingVisibility.DEFAULT }

/**
 * The account's score scale, handed down with the list.
 *
 * The list query asks AniList for `score(format: POINT_100)`, so every entry on
 * every grid arrives as a number out of a hundred. That is the right shape for
 * comparison and the wrong shape for a caption: a ten-point reader who chose 8
 * saw 80, and a decimal reader who chose 8.5 saw 85. The scale is a property of
 * the list owner rather than of the entry, so it travels beside
 * [LocalListRatings] instead of being copied into every row.
 *
 * Null means "not known yet" - an old cached viewer, or a profile response from
 * before the field was requested. The card then prints the normalised /100 value
 * rather than inventing a ten-point scale.
 */
internal val LocalScoreFormat = staticCompositionLocalOf<ScoreFormat?> { null }

/**
 * A rating as the card should print it.
 *
 * [label] is the text, already carrying its denominator for a personal score and
 * a percent sign for the community average. [normalized] stays on AniList's
 * 0-100 scale for the colour threshold that marks a high rating, so changing the
 * display scale cannot also change which cards look green.
 */
data class LibraryRating(
    val label: String,
    val normalized: Int
)

/**
 * The number a library card prints as its rating.
 *
 * ## Why this is one function
 *
 * The two lists used to answer this differently. The borrowed list preferred the
 * entry's own score and fell back to the community average; the new-form Library read
 * the average outright. So on your own Library "84%" was what AniList's community
 * thought, and on a follower's profile "84%" was what *they* thought - the same glyphs
 * meaning two different numbers depending on which page you were on.
 *
 * Both now read this. The entry's score is the owner's own rating, the average is
 * the fallback for an unrated entry, and the reader's switch decides whether the
 * personal number is preferred.
 *
 * The personal label includes the owner's denominator - 8/10, 80/100, 8.5/10,
 * 4/5 or 2/3 - because the list query normalises every score to POINT_100.
 * Printing the normalised number alone made an eight-out-of-ten account read
 * "80", and the card's old percent sign made it look like an eighty-percent
 * community average. The community fallback keeps its percent sign: it is a
 * percentage, and now it is the only thing on the card that is one.
 */
@Composable
fun libraryRating(entry: MediaListEntryItem, owner: ListOwner): LibraryRating? {
    val given = ownerScore(entry)
    val visible = LocalListRatings.current.shows(owner)
    return if (given != null && visible) {
        LibraryRating(
            label = formatOwnerRating(given, LocalScoreFormat.current),
            normalized = given.roundToInt().coerceIn(0, 100)
        )
    } else {
        communityRating(entry)?.let { average ->
            LibraryRating(label = "$average%", normalized = average)
        }
    }
}

/**
 * The score the entry's owner gave it, in AniList's normalised 0-100 units.
 *
 * `> 0` because AniList writes 0 for "not scored" rather than omitting the field:
 * a zero here is a missing rating, and drawing it as "0/10" would be a verdict the
 * owner never gave.
 */
fun ownerScore(entry: MediaListEntryItem): Double? = entry.score?.takeIf { it > 0.0 }

/**
 * The owner's score rounded to a whole number, for callers that only need "is
 * there a rating".
 *
 * Kept separate from [ownerScore] because the cards need the decimal a
 * decimal-ten-point account actually chose; rounding first turned 8.5 into 9.
 */
fun givenRating(entry: MediaListEntryItem): Int? =
    ownerScore(entry)?.roundToInt()?.takeIf { it > 0 }

/** The community average, or null when AniList has none for the title. */
fun communityRating(entry: MediaListEntryItem): Int? =
    entry.media.averageScore?.takeIf { it > 0 }

/**
 * [score100] written on [format]'s own scale, denominator included.
 *
 * AniList's list query forces POINT_100, so the stored number is already a
 * percentage of the owner's scale. Dividing it back is exact for the scales
 * AniList exposes: 80 becomes 8/10 and 4/5, 85 becomes 8.5/10, 67 becomes 2/3.
 * The values are rounded at the target scale rather than truncated so a 2/3
 * score does not come back as 1/3.
 *
 * Null is not a guess: the /100 value is the one thing actually known, so it is
 * printed with the only denominator that is true.
 */
internal fun formatOwnerRating(score100: Double, format: ScoreFormat?): String {
    val safe = score100.coerceIn(0.0, 100.0)
    return when (format) {
        null, ScoreFormat.POINT_100 -> "${safe.roundToInt()}/100"
        ScoreFormat.POINT_10_DECIMAL -> "${formatScore(roundToTenth(safe / 10.0))}/10"
        ScoreFormat.POINT_10 -> "${(safe / 10.0).roundToInt().coerceIn(0, 10)}/10"
        ScoreFormat.POINT_5 -> "${(safe / 20.0).roundToInt().coerceIn(0, 5)}/5"
        ScoreFormat.POINT_3 ->
            "${(safe / (100.0 / 3.0)).roundToInt().coerceIn(0, 3)}/3"
    }
}

/** Round to the one decimal place POINT_10_DECIMAL permits. */
private fun roundToTenth(value: Double): Double =
    (value * 10.0).roundToInt() / 10.0
