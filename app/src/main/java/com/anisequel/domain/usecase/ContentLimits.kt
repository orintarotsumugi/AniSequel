package com.anisequel.domain.usecase

/**
 * The bounds AniList enforces on text the app writes.
 *
 * ## Why these are not `maxLines`-style UI preferences
 *
 * Every one of these is a server rule. `SaveActivityReply.text` is documented
 * `Min: 2, Max: 8000`, and AniList answers a one-character comment with a
 * validation error. The composer used to enable its button on `isNotBlank()`,
 * so the shortest comment the field accepted - a single emoji, one code point -
 * was sent, refused, and printed as "Couldn't post that comment." with no hint
 * that the length was the problem. Discovering a server rule by spending a round
 * trip is the exact cost this file exists to remove, and it is why the draft is
 * checked here rather than only in the store.
 *
 * ## Why a verdict instead of a boolean
 *
 * A disabled button with no explanation reads as a broken button. The composer
 * needs to say *which* rule refused the draft - "needs at least 2 characters" is
 * something the reader can fix, and "can't post" is not - so the check returns
 * the reason rather than a `Boolean`.
 */
object ContentLimits {

    /** `SaveActivityReply.text` minimum, in characters. */
    const val REPLY_MIN = 2

    /** `SaveActivityReply.text` maximum, in characters. */
    const val REPLY_MAX = 8000

    /**
     * `SaveTextActivity.text` minimum, in characters.
     *
     * Five, not two. A text activity is a top-level post and AniList gives it a
     * stricter floor than a comment - documented as Min 5, Max 10000 on the live
     * mutation reference. Reusing [REPLY_MIN] here would enable Post on a
     * four-character status that the server refuses, which is the same round-trip
     * mistake [checkReply]'s KDoc describes.
     */
    const val STATUS_MIN = 5

    /** `SaveTextActivity.text` maximum, in characters. */
    const val STATUS_MAX = 10_000

    /**
     * `ToggleFollow.note` maximum, in characters.
     *
     * The 2026-12-23 schema added an optional note to a follow request. AniList
     * documents a 400-character cap and ignores the note unless the mutation is
     * creating a new request. The field clips on every keystroke so the counter
     * and the text cannot disagree.
     */
    const val FOLLOW_REQUEST_NOTE_MAX = 400

    /**
     * `SaveMessageActivity.message` minimum, in characters.
     *
     * Documented Min 2 on the live mutation (the same floor as a comment). The
     * composer used to allow a single character, which AniList refuses with a
     * validation error; checking it here keeps that refusal out of a round trip.
     */
    const val MESSAGE_MIN = 2

    /**
     * `SaveMessageActivity.message` maximum, in characters.
     *
     * Documented Max 10000 on the live mutation. The old 2,000 cap was a local
     * limit that rejected the long messages AniList actually accepts.
     */
    const val MESSAGE_MAX = 10_000

    /**
     * `SaveMediaListEntry.notes` maximum, in characters.
     *
     * Documented Min 0, Max 6000. The editor's note field used to accept past
     * 6,000 characters and only discover the server's cap when Save failed.
     */
    const val NOTES_MAX = 6_000

    /** Why [checkReply] refused a draft, or [Valid]. */
    enum class ReplyVerdict {
        /** Sendable. */
        Valid,

        /** Nothing but whitespace - the floor is about content, not keystrokes. */
        Blank,

        /** Trimmed text shorter than [REPLY_MIN]. */
        TooShort,

        /** Longer than [REPLY_MAX]; the field should have stopped accepting it. */
        TooLong
    }

    /**
     * Checks a reply draft against the API's window.
     *
     * Trims before measuring, because the comment store sends the trimmed text: a
     * draft of two spaces and an `a` is one character to AniList, and measuring the
     * untrimmed string would enable a button for a request the server refuses.
     */
    fun checkReply(text: String): ReplyVerdict = checkComposer(text, REPLY_MIN, REPLY_MAX)

    /**
     * Checks a draft against an arbitrary [minLength]/[maxLength] window.
     *
     * The shared rich composer serves replies, text activities and direct messages,
     * whose three windows differ; this is the one trim-then-measure rule they all
     * follow, returning [ReplyVerdict] as the composer's generic refusal vocabulary
     * (its cases mean the same thing in every window).
     */
    fun checkComposer(text: String, minLength: Int, maxLength: Int): ReplyVerdict {
        val trimmed = text.trim()
        return when {
            trimmed.isEmpty() -> ReplyVerdict.Blank
            trimmed.length < minLength -> ReplyVerdict.TooShort
            trimmed.length > maxLength -> ReplyVerdict.TooLong
            else -> ReplyVerdict.Valid
        }
    }

    /**
     * [text] cut to at most [ceiling] `Char`s without splitting a character.
     *
     * The generic form of [clipReply]/[clipStatus] for a surface whose ceiling is
     * handed in rather than fixed here.
     */
    fun clipTo(text: String, ceiling: Int): String = clipToCeiling(text, ceiling)

    /**
     * The draft clipped to the ceiling.
     *
     * Applied on every keystroke rather than at send time so the counter and the
     * text can never disagree: a field that accepts 8,001 characters and fails on
     * send is a comment the reader wrote and cannot post.
     */
    fun clipReply(text: String): String = clipToCeiling(text, REPLY_MAX)

    /** Why [checkStatus] refused a text activity's draft, or [StatusVerdict.Valid]. */
    enum class StatusVerdict {
        /** Sendable. */
        Valid,

        /** Nothing but whitespace - the floor is about content, not keystrokes. */
        Blank,

        /** Trimmed text shorter than [STATUS_MIN]. */
        TooShort,

        /** Longer than [STATUS_MAX]; the field should have stopped accepting it. */
        TooLong
    }

    /**
     * Checks a text-activity draft against `SaveTextActivity`'s window.
     *
     * The same trim-then-measure rule [checkReply] follows, for the same reason:
     * the store sends the trimmed text, so a draft of spaces around four
     * characters is four characters to AniList.
     */
    fun checkStatus(text: String): StatusVerdict {
        val trimmed = text.trim()
        return when {
            trimmed.isEmpty() -> StatusVerdict.Blank
            trimmed.length < STATUS_MIN -> StatusVerdict.TooShort
            trimmed.length > STATUS_MAX -> StatusVerdict.TooLong
            else -> StatusVerdict.Valid
        }
    }

    /** A text-activity draft clipped to [STATUS_MAX]. See [clipReply]. */
    fun clipStatus(text: String): String = clipToCeiling(text, STATUS_MAX)

    /** A follow-request note clipped to [FOLLOW_REQUEST_NOTE_MAX]. See [clipReply]. */
    fun clipFollowRequestNote(text: String): String =
        clipToCeiling(text, FOLLOW_REQUEST_NOTE_MAX)

    /** A list-entry note clipped to [NOTES_MAX]. See [clipReply]. */
    fun clipNotes(text: String): String = clipToCeiling(text, NOTES_MAX)

    /**
     * [text] cut to at most [ceiling] `Char`s without splitting a character.
     *
     * `take(n)` counts UTF-16 units, and one emoji or one outside-the-BMP character is
     * two of them. Cutting at an odd offset therefore left a lone high surrogate at the
     * end of the draft, which is not text: it renders as the replacement glyph in the
     * field, travels to AniList as a broken escape, and the reader watches the tail of
     * their last character turn into a dark diamond. The clip only has to lose at most
     * one code point to avoid it, and the counter in the composer measures the same
     * string this returns, so the two still agree.
     */
    private fun clipToCeiling(text: String, ceiling: Int): String {
        if (ceiling <= 0) return ""
        if (text.length <= ceiling) return text
        val end = if (text[ceiling - 1].isHighSurrogate() && text[ceiling].isLowSurrogate()) {
            ceiling - 1
        } else {
            ceiling
        }
        return text.take(end)
    }
}
