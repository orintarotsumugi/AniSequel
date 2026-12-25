package com.anisequel

import com.anisequel.data.model.AniListErrorEnvelope
import com.anisequel.data.model.GraphQLError
import com.anisequel.data.network.AniListErrorKind
import com.anisequel.data.network.aniListHttpError
import com.anisequel.data.network.parseAniListErrorBody
import com.anisequel.data.network.toAniListException
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract shapes the live AniList schema and docs promise beyond the basic
 * status mapping: mutation validation maps, the severe-outage 403, and error
 * wording that mentions "token" without being an auth failure.
 */
class AniListErrorContractTest {

    @Test
    fun `mutation validation messages replace the bare word validation`() {
        val error = GraphQLError(
            message = "validation",
            status = 400,
            validation = mapOf(
                "score" to listOf("The score may not be greater than 100."),
                "status" to listOf("The status is invalid.")
            )
        ).toAniListException()

        assertEquals(AniListErrorKind.INVALID_REQUEST, error.kind)
        val message = error.message.orEmpty()
        assertFalse("the user should not just see 'validation'", message == "validation")
        assertTrue(message.contains("score: The score may not be greater than 100."))
        assertTrue(message.contains("status: The status is invalid."))
    }

    @Test
    fun `a validation envelope parses its per-field messages`() {
        val envelope = Moshi.Builder().build()
            .adapter(AniListErrorEnvelope::class.java)
            .fromJson(
                """{"errors":[{"message":"validation","status":400,"validation":{"notes":["Too long."]}}]}"""
            )

        assertEquals(
            listOf("Too long."),
            envelope?.errors?.single()?.validation?.get("notes")
        )
        // The same body read through the HTTP path keeps the field details.
        val reported = parseAniListErrorBody(
            """{"errors":[{"message":"validation","status":400,"validation":{"notes":["Too long."]}}]}"""
        )?.errors?.firstOrNull()
        val mapped = aniListHttpError(code = 400, reportedError = reported)
        assertTrue(mapped.message.orEmpty().contains("notes: Too long."))
    }

    @Test
    fun `a temporarily disabled API reported as HTTP 403 is a server outage`() {
        val body = """{"errors":[{"message":"The AniList API has been temporarily disabled due to severe stability issues.","status":403}],"data":null}"""
        val reported = parseAniListErrorBody(body)?.errors?.firstOrNull()

        val error = aniListHttpError(code = 403, reportedError = reported)

        assertEquals(AniListErrorKind.SERVER, error.kind)
    }

    @Test
    fun `a temporarily disabled API carried on a GraphQL error is a server outage`() {
        val error = GraphQLError(
            message = "The AniList API has been temporarily disabled due to severe stability issues.",
            status = 403
        ).toAniListException()

        assertEquals(AniListErrorKind.SERVER, error.kind)
    }

    @Test
    fun `a query error that merely mentions token is not a dead session`() {
        val error = GraphQLError(
            message = "Cannot query field \"token\" on type \"Query\".",
            status = 400
        ).toAniListException()

        assertEquals(AniListErrorKind.INVALID_REQUEST, error.kind)
    }
}
