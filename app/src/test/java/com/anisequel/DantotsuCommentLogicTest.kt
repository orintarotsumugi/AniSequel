package com.anisequel

import com.anisequel.domain.comments.CommentSortOrder
import com.anisequel.domain.comments.DantotsuAutoTag
import com.anisequel.domain.comments.DantotsuCommentLimits
import com.anisequel.domain.comments.DantotsuCommunityRules
import com.anisequel.domain.comments.DantotsuVoteMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DantotsuCommentLogicTest {

    @Test
    fun `autoTagFor uses viewer progress automatically without prompting`() {
        assertEquals(
            7,
            DantotsuAutoTag.autoTagFor(
                userProgress = 7,
                totalUnits = 12,
                isManga = false,
                mediaStatus = "FINISHED"
            )
        )
    }

    @Test
    fun `autoTagFor returns null when viewer has zero or unset progress`() {
        assertNull(
            DantotsuAutoTag.autoTagFor(
                userProgress = 0,
                totalUnits = 12,
                isManga = false,
                mediaStatus = "FINISHED"
            )
        )
        assertNull(
            DantotsuAutoTag.autoTagFor(
                userProgress = null,
                totalUnits = 12,
                isManga = false,
                mediaStatus = "FINISHED"
            )
        )
    }

    @Test
    fun `autoTagFor clamps finished media progress to known total`() {
        assertEquals(
            12,
            DantotsuAutoTag.autoTagFor(
                userProgress = 14,
                totalUnits = 12,
                isManga = false,
                mediaStatus = "FINISHED"
            )
        )
    }

    @Test
    fun `autoTagFor does not clamp ongoing manga progress`() {
        assertEquals(
            142,
            DantotsuAutoTag.autoTagFor(
                userProgress = 142,
                totalUnits = 100,
                isManga = true,
                mediaStatus = "RELEASING"
            )
        )
    }

    @Test
    fun `manual tag validation checks numeric range and allows clearing`() {
        assertEquals(
            DantotsuAutoTag.TagValidation.Valid(null),
            DantotsuAutoTag.validateManualTag("   ", 12, false, "FINISHED")
        )
        assertEquals(
            DantotsuAutoTag.TagValidation.Valid(5),
            DantotsuAutoTag.validateManualTag("5", 12, false, "FINISHED")
        )
        assertEquals(
            DantotsuAutoTag.TagValidation.ExceedsTotal(12, "episode"),
            DantotsuAutoTag.validateManualTag("13", 12, false, "FINISHED")
        )
        assertEquals(
            DantotsuAutoTag.TagValidation.InvalidNumber,
            DantotsuAutoTag.validateManualTag("0", 12, false, "FINISHED")
        )
    }

    @Test
    fun `comment limits clip cleanly at 300 chars and preserve surrogate pairs`() {
        assertEquals(DantotsuCommentLimits.Verdict.Blank, DantotsuCommentLimits.check("   "))
        assertEquals(DantotsuCommentLimits.Verdict.Valid, DantotsuCommentLimits.check("Great episode!"))
        val over = "a".repeat(305)
        assertEquals(DantotsuCommentLimits.Verdict.TooLong, DantotsuCommentLimits.check(over))
        assertEquals(300, DantotsuCommentLimits.clip(over).length)

        val emoji = "\uD83D\uDD25" // 2 UTF-16 chars
        val boundary = "x".repeat(299) + emoji
        val clipped = DantotsuCommentLimits.clip(boundary)
        assertEquals(299, clipped.length)
    }

    @Test
    fun `vote math toggles and switches upvote and downvote accurately`() {
        val up = DantotsuVoteMath.applyVote(upvotes = 10, downvotes = 2, currentVote = 0, tappedVote = 1)
        assertEquals(DantotsuVoteMath.VoteOutcome(11, 2, 1), up)

        val clearUp = DantotsuVoteMath.applyVote(upvotes = 11, downvotes = 2, currentVote = 1, tappedVote = 1)
        assertEquals(DantotsuVoteMath.VoteOutcome(10, 2, 0), clearUp)

        val flipToDown = DantotsuVoteMath.applyVote(upvotes = 11, downvotes = 2, currentVote = 1, tappedVote = -1)
        assertEquals(DantotsuVoteMath.VoteOutcome(10, 3, -1), flipToDown)

        val clearDown = DantotsuVoteMath.applyVote(upvotes = 10, downvotes = 3, currentVote = -1, tappedVote = -1)
        assertEquals(DantotsuVoteMath.VoteOutcome(10, 2, 0), clearDown)
    }

    @Test
    fun `community rules list contains all ten rules in order`() {
        assertEquals((1..10).toList(), DantotsuCommunityRules.rules.map { it.number })
        assertTrue(DantotsuCommunityRules.ENFORCEMENT_POLICY.isNotBlank())
        assertEquals(CommentSortOrder.HIGHEST_RATED, CommentSortOrder.fromApiValue("highest_rated"))
    }
}
