package com.anisequel

import com.anisequel.data.model.DantotsuAuthResponse
import com.anisequel.data.model.DantotsuCommentsPageResponse
import com.anisequel.data.model.DantotsuUser
import com.anisequel.data.model.toDomain
import com.anisequel.data.network.DantotsuCommentsClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DantotsuCommentModelsTest {

    @Test
    fun `parses auth response with integer booleans`() {
        val json = """
            {
              "authToken": "jwt-token-123",
              "user": {
                "user_id": "123456",
                "username": "ErenJaeger",
                "profile_picture_url": "https://example.com/avatar.png",
                "is_banned": 0,
                "is_mod": 1,
                "is_admin": 0,
                "total_votes": 12,
                "warnings": 0
              }
            }
        """.trimIndent()

        val parsed = DantotsuCommentsClient.moshi.adapter(DantotsuAuthResponse::class.java).fromJson(json)!!
        val user = parsed.user.toDomain()

        assertEquals("jwt-token-123", parsed.authToken)
        assertEquals("123456", user.userId)
        assertEquals("ErenJaeger", user.username)
        assertFalse(user.isBanned)
        assertTrue(user.isMod)
        assertFalse(user.isAdmin)
        assertEquals(12, user.totalVotes)
    }

    @Test
    fun `parses comment page with nested user fallback and boolean variants`() {
        val json = """
            {
              "comments": [
                {
                  "id": 99,
                  "user_id": "42",
                  "media_id": 16498,
                  "parent_comment_id": null,
                  "content": "Incredible ||spoiler||",
                  "timestamp": "2024-03-20T14:32:00.000Z",
                  "deleted": false,
                  "tag": 1,
                  "upvotes": 45,
                  "downvotes": 2,
                  "user_vote_type": 1,
                  "user": {
                    "username": "Mikasa",
                    "profile_picture_url": "https://example.com/m.png"
                  },
                  "is_mod": 0,
                  "is_admin": true,
                  "reply_count": 3,
                  "total_votes": 43
                }
              ],
              "totalPages": 5
            }
        """.trimIndent()

        val page = DantotsuCommentsClient.moshi
            .adapter(DantotsuCommentsPageResponse::class.java)
            .fromJson(json)!!
        val comment = page.comments.single().toDomain()

        assertEquals(5, page.totalPages)
        assertEquals(99, comment.id)
        assertEquals("Mikasa", comment.username)
        assertEquals("https://example.com/m.png", comment.profilePictureUrl)
        assertFalse(comment.deleted)
        assertTrue(comment.isAdmin)
        assertEquals(1, comment.tag)
        assertEquals(43, comment.score)
        assertEquals(1, comment.userVoteType)
    }

    @Test
    fun `toDomain uses fallback author when POST comments omits author fields`() {
        val fallback = DantotsuUser(
            userId = "777",
            username = "Armin",
            profilePictureUrl = "https://example.com/a.png",
            isBanned = false,
            isMod = false,
            isAdmin = false,
            totalVotes = 9,
            warnings = 0
        )
        val json = """
            {
              "comments": [
                {
                  "id": 500,
                  "user_id": "777",
                  "media_id": 1,
                  "content": "Auto-tagged comment",
                  "timestamp": "2024-03-20T14:32:00.000Z",
                  "tag": 4
                }
              ]
            }
        """.trimIndent()

        val dto = DantotsuCommentsClient.moshi
            .adapter(DantotsuCommentsPageResponse::class.java)
            .fromJson(json)!!.comments.single()
        val domain = dto.toDomain(fallbackAuthor = fallback)

        assertEquals(500, domain.id)
        assertEquals("Armin", domain.username)
        assertEquals(9, domain.totalVotes)
        assertEquals(4, domain.tag)
    }

    @Test
    fun `error parser maps 429 and JSON error message cleanly`() {
        val rateLimited = DantotsuCommentsClient.parseError(429, null)
        assertTrue(rateLimited.isRateLimited)
        assertTrue(rateLimited.message.contains("30 seconds"))

        val badRequest = DantotsuCommentsClient.parseError(400, """{"message":"Missing content"}""")
        assertEquals(400, badRequest.statusCode)
        assertEquals("400: Missing content", badRequest.message)
    }
}
