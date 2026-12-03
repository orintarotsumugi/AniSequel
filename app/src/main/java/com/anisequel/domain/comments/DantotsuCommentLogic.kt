package com.anisequel.domain.comments

/**
 * Sort orders supported by the Dantotsu Comment DB API (`GET /comments/:media_id/:page`).
 */
enum class CommentSortOrder(
    val apiValue: String,
    val label: String
) {
    NEWEST("newest", "Newest"),
    OLDEST("oldest", "Oldest"),
    HIGHEST_RATED("highest_rated", "Top rated"),
    LOWEST_RATED("lowest_rated", "Lowest rated");

    companion object {
        fun fromApiValue(value: String?): CommentSortOrder =
            entries.firstOrNull { it.apiValue == value } ?: NEWEST
    }
}

/**
 * Character bounds enforced by Dantotsu Comment DB (300 characters per comment).
 */
object DantotsuCommentLimits {
    const val MAX_COMMENT_LENGTH = 300

    enum class Verdict {
        Valid,
        Blank,
        TooLong
    }

    fun check(text: String): Verdict {
        val trimmed = text.trim()
        return when {
            trimmed.isEmpty() -> Verdict.Blank
            trimmed.length > MAX_COMMENT_LENGTH -> Verdict.TooLong
            else -> Verdict.Valid
        }
    }

    /** Clips [text] to [MAX_COMMENT_LENGTH] without splitting a UTF-16 surrogate pair. */
    fun clip(text: String): String {
        if (text.length <= MAX_COMMENT_LENGTH) return text
        val end = if (
            text[MAX_COMMENT_LENGTH - 1].isHighSurrogate() &&
            text[MAX_COMMENT_LENGTH].isLowSurrogate()
        ) {
            MAX_COMMENT_LENGTH - 1
        } else {
            MAX_COMMENT_LENGTH
        }
        return text.take(end)
    }
}

/**
 * Automatic episode/chapter tagging rules for top-level Dantotsu comments.
 *
 * Instead of interrupting submission with a modal "Tag episode (optional)" prompt on
 * every Send press, top-level comments are automatically tagged from the viewer's
 * current AniList progress whenever progress > 0. The user can still override or
 * clear the tag inline in the composer before posting.
 */
object DantotsuAutoTag {

    sealed interface TagValidation {
        data class Valid(val tag: Int?) : TagValidation
        data class ExceedsTotal(val total: Int, val unitLabel: String) : TagValidation
        data object InvalidNumber : TagValidation
    }

    fun effectiveTotal(totalUnits: Int?, isManga: Boolean, mediaStatus: String?): Int? {
        val isOngoing = mediaStatus.equals("RELEASING", ignoreCase = true) ||
            mediaStatus.equals("NOT_YET_RELEASED", ignoreCase = true)
        if (isManga && isOngoing) return null
        return totalUnits?.takeIf { it > 0 }
    }

    /**
     * Resolves the automatic tag for a top-level comment from the viewer's progress.
     *
     * Returns null when the title has no recorded progress (> 0), so untracked titles
     * post untagged without asking.
     */
    fun autoTagFor(
        userProgress: Int?,
        totalUnits: Int?,
        isManga: Boolean,
        mediaStatus: String?
    ): Int? {
        val progress = userProgress?.takeIf { it > 0 } ?: return null
        val total = effectiveTotal(totalUnits, isManga, mediaStatus)
        return if (total != null) progress.coerceAtMost(total) else progress
    }

    fun validateManualTag(
        rawInput: String,
        totalUnits: Int?,
        isManga: Boolean,
        mediaStatus: String?
    ): TagValidation {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return TagValidation.Valid(null)
        val parsed = trimmed.toIntOrNull()?.takeIf { it > 0 } ?: return TagValidation.InvalidNumber
        val total = effectiveTotal(totalUnits, isManga, mediaStatus)
        if (total != null && parsed > total) {
            return TagValidation.ExceedsTotal(
                total = total,
                unitLabel = if (isManga) "chapter" else "episode"
            )
        }
        return TagValidation.Valid(parsed)
    }

    fun formatChip(tag: Int, isManga: Boolean): String =
        "${if (isManga) "Ch" else "Ep"} $tag"
}

/**
 * Pure optimistic vote calculation for upvote (1), downvote (-1), and reset (0).
 */
object DantotsuVoteMath {
    data class VoteOutcome(
        val upvotes: Int,
        val downvotes: Int,
        val userVoteType: Int
    )

    fun applyVote(
        upvotes: Int,
        downvotes: Int,
        currentVote: Int?,
        tappedVote: Int
    ): VoteOutcome {
        val prev = when (currentVote) {
            1 -> 1
            -1 -> -1
            else -> 0
        }
        val tap = when (tappedVote) {
            1 -> 1
            -1 -> -1
            else -> 0
        }
        val next = if (prev == tap) 0 else tap
        var nextUps = upvotes
        var nextDowns = downvotes
        if (prev == 1) nextUps = (nextUps - 1).coerceAtLeast(0)
        if (prev == -1) nextDowns = (nextDowns - 1).coerceAtLeast(0)
        if (next == 1) nextUps += 1
        if (next == -1) nextDowns += 1
        return VoteOutcome(
            upvotes = nextUps,
            downvotes = nextDowns,
            userVoteType = next
        )
    }
}

/**
 * Community moderation rules required by Dantotsu Comment DB prior to submission.
 */
object DantotsuCommunityRules {
    data class CommunityRule(
        val number: Int,
        val title: String,
        val detail: String
    )

    const val ENFORCEMENT_POLICY =
        "Violating any of the rules below will lead to immediate comment removal. " +
            "Serious or repeat infractions will result in a permanent ban of your user ID " +
            "and connected AniList credentials."

    val rules: List<CommunityRule> = listOf(
        CommunityRule(
            1,
            "No racism, discrimination, or hate speech",
            "Zero tolerance for discrimination based on race, ethnicity, religion, gender, or orientation."
        ),
        CommunityRule(
            2,
            "No spamming or self-promotion",
            "Prohibited duplicate messages, automated bot submissions, referral links, or advertising."
        ),
        CommunityRule(
            3,
            "Absolutely no NSFW content",
            "Explicit, pornographic, sexually graphic, or gore material is strictly forbidden."
        ),
        CommunityRule(
            4,
            "English only \u2013 no exceptions",
            "All publicly posted comments must be written in English to ensure transparent moderation."
        ),
        CommunityRule(
            5,
            "No impersonation, harassment, or abuse",
            "Harassment, targeted hostility, or pretending to be team members is prohibited."
        ),
        CommunityRule(
            6,
            "No illegal content or extreme disrespect towards any fandom",
            "Discussions must remain civil and conform to applicable laws."
        ),
        CommunityRule(
            7,
            "Do not request or share repositories or extensions",
            "Conversations must remain focused on the media itself, not extension piracy or repo links."
        ),
        CommunityRule(
            8,
            "Spoilers allowed only with spoiler tags and a warning",
            "Spoilers must be enclosed within tags (~!spoiler text!~ or ||spoiler text||) and clearly prefixed with a warning."
        ),
        CommunityRule(
            9,
            "No sexualizing or inappropriate comments about minor characters",
            "Results in immediate permanent ban without appeal."
        ),
        CommunityRule(
            10,
            "If it's wrong, don't post it!",
            "Maintain common decency and appropriate conduct."
        )
    )
}
