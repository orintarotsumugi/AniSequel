package com.anisequel.data.network

import com.anisequel.data.model.AniListErrorEnvelope
import com.anisequel.data.model.GraphQLError
import com.squareup.moshi.Moshi
import okhttp3.ResponseBody
import okio.Buffer

/**
 * Why a call to AniList failed, as something the UI can branch on.
 *
 * The screen used to decide what to show by looking for words in an exception
 * message (`contains("invalid")`, `contains("token")`), which meant any error
 * that happened to include the word "invalid" was treated as a dead session and
 * offered a "Sign in again" button. Classifying at the boundary keeps that
 * decision honest.
 */
enum class AniListErrorKind {
    /** The stored token was rejected. Re-authenticating is the only fix. */
    INVALID_SESSION,

    /** AniList's rate limiter (or burst limiter) rejected the request. */
    RATE_LIMITED,

    /** The device has no usable connection. */
    OFFLINE,

    /** AniList returned 5xx. */
    SERVER,

    /** The requested user or media does not exist. */
    NOT_FOUND,

    /**
     * The profile exists, but AniList withholds its list and statistics.
     *
     * Its own kind rather than [NOT_FOUND], because the two tell the reader
     * different things: a private account is not a typo, and signing in again
     * will not reveal it. It is also deliberately **not** [INVALID_SESSION]: the
     * privacy overhaul (2026-11-23) makes a blocked account look private, and
     * before this kind existed a 403 on somebody's profile was classified as a
     * dead token - so browsing a stranger's page offered to sign the reader out
     * of their own working session.
     */
    PRIVATE_PROFILE,

    /** The server rejected the query or the mutation. */
    INVALID_REQUEST,

    /**
     * AniList answered successfully with a body this build cannot parse.
     *
     * Its own kind because it is neither a dead session nor a transport
     * failure: retrying re-sends the same request and gets the same body, and
     * "Sign in again" cannot help. What helps is a build whose models match
     * the API.
     */
    MALFORMED_RESPONSE,

    UNKNOWN
}

class AniListException(
    val kind: AniListErrorKind,
    message: String,
    /** Seconds to wait, from the `Retry-After` header, when [kind] is [AniListErrorKind.RATE_LIMITED]. */
    val retryAfterSeconds: Int? = null,
    cause: Throwable? = null
) : Exception(message, cause)

private val errorEnvelopeMoshi: Moshi = Moshi.Builder().build()

/**
 * How much of an error body is ever read into memory.
 *
 * AniList's error envelope is a few hundred bytes. The cap is not about that
 * answer - it is about every answer that is not one: a proxy's HTML error page,
 * a misconfigured CDN, or a hostile response can be arbitrarily large, and
 * `ResponseBody.string()` reads all of it before the classifier gets a chance to
 * decide it is not JSON. On a device already low on memory during a failed
 * request, that is how an error becomes a crash. Sixty-four kilobytes is far
 * more than any real envelope and small enough to be free.
 *
 * A body larger than the cap is truncated, and the truncation makes it
 * unparseable - which the classifier already treats as "no usable reason", the
 * same as an absent body. That is the correct outcome: the HTTP status still
 * classifies the failure, and the body was never trusted to begin with.
 */
internal const val MAX_ERROR_BODY_BYTES = 64 * 1024

/**
 * Reads at most [MAX_ERROR_BODY_BYTES] of this body as text.
 *
 * `source.read(buffer, limit)` reads up to the limit rather than "all but the
 * last byte", so a 10 MB body costs 64 KB of heap and then stops. Every failure
 * here is null: an error body that cannot be read is not a reason to replace
 * the failure the caller already has.
 */
internal fun ResponseBody.readCapped(maxBytes: Int = MAX_ERROR_BODY_BYTES): String? =
    runCatching {
        val buffer = Buffer()
        source().read(buffer, maxBytes.toLong())
        buffer.readUtf8()
    }.getOrNull()

/**
 * Reads the `errors` array out of an AniList error response body.
 *
 * AniList returns a GraphQL error with a non-2xx status, and Retrofit never
 * gives that body to a suspend function whose return type is not
 * `Response<T>` - it throws `HttpException` and the reason is lost unless it is
 * read here. A body that is absent, empty or not this envelope parses to null
 * rather than throwing, because a failure to *classify* must never replace the
 * failure the user actually had.
 */
internal fun parseAniListErrorBody(body: String?): AniListErrorEnvelope? {
    if (body.isNullOrBlank()) return null
    return runCatching {
        errorEnvelopeMoshi.adapter(AniListErrorEnvelope::class.java).fromJson(body)
    }.getOrNull()
}

/**
 * Classifies an AniList GraphQL error by what it says.
 *
 * [GraphQLError.status] is preferred over the message wherever the two can be
 * trusted, but **400 is deliberately not one of those statuses**: AniList uses
 * it for a rejected token *and* for a malformed query, so on its own it says
 * nothing. Only the message separates them - "Invalid token" versus
 * "Cannot query field ... on type ..." - and signing a working user out over a
 * typo in a query would be worse than the misclassification being fixed here.
 */
internal fun GraphQLError.toAniListException(): AniListException {
    val text = message.orEmpty()

    // AniList's own wording for an auth failure, which never overlaps with the
    // wording it uses for a bad query.
    val reportsAuthFailure = text.contains("invalid token", ignoreCase = true) ||
        text.contains("token expired", ignoreCase = true) ||
        text.contains("token has expired", ignoreCase = true) ||
        text.contains("expired token", ignoreCase = true) ||
        text.contains("unauthorized", ignoreCase = true) ||
        text.contains("unauthenticated", ignoreCase = true) ||
        text.contains("access denied", ignoreCase = true)

    val validationMessages = validation.orEmpty()
        .flatMap { (field, messages) ->
            messages.filter { it.isNotBlank() }.map { detail -> "$field: $detail" }
        }

    return when {
        status == 429 -> rateLimitedException(
            message = "AniList is rate limiting this device. Try again in a moment."
        )
        // A withheld profile is decided before 401/403 on purpose. Since the
        // 2026-11-23 privacy overhaul a blocked account answers like a private
        // one, and treating that 403 as a dead token offered to sign the reader
        // out of a session that was working perfectly - on somebody else's page.
        reportsPrivateProfile(text) -> privateProfileException()
        // AniList's severe-outage response is a 403 whose body says the API is
        // temporarily disabled for stability reasons. It must not take the 401/403
        // branch below: that would call the reader's working token dead and offer
        // to sign them out during an AniList incident.
        reportsApiDisabled(text) -> serverException(code = status ?: 503)
        status == 401 || status == 403 -> sessionExpiredException()
        // 5xx before the wording checks, like the 429 above: a status carried on a
        // GraphQL error can arrive on an HTTP 200 (`rateLimitedException`'s note
        // records that for 429), and `Internal Server Error` on that road fell through
        // to INVALID_REQUEST - the reader was told the app had a bug, no ServerDown
        // notice was raised, and the status strip stayed pinned to ONLINE during an
        // AniList incident.
        status != null && status in 500..599 -> serverException(code = status)
        status == 404 || text.contains("not found", ignoreCase = true) ->
            AniListException(AniListErrorKind.NOT_FOUND, text)
        validationMessages.isNotEmpty() -> AniListException(
            AniListErrorKind.INVALID_REQUEST,
            "AniList rejected the request: ${validationMessages.joinToString("; ")}"
        )
        reportsAuthFailure -> sessionExpiredException()
        else -> AniListException(AniListErrorKind.INVALID_REQUEST, text)
    }
}

/**
 * Whether an error message is AniList saying it will not show a profile.
 *
 * Matched on both words the API uses rather than on a fixed sentence: the privacy
 * overhaul introduced blocks into the same answer, and a message that says
 * "blocked" is exactly as private as one that says "private". The `user`/`profile`
 * half keeps an unrelated field named `private` (a private message, say) from
 * being read as a withheld account.
 */
internal fun reportsPrivateProfile(text: String): Boolean {
    if (text.isBlank()) return false
    val namesPerson = text.contains("user", ignoreCase = true) ||
        text.contains("profile", ignoreCase = true) ||
        text.contains("account", ignoreCase = true)
    val saysWithheld = text.contains("private", ignoreCase = true) ||
        text.contains("blocked", ignoreCase = true)
    return namesPerson && saysWithheld
}

/**
 * Whether an error message is AniList's severe-outage shutdown.
 *
 * The API answers HTTP 403 with "The AniList API has been temporarily disabled
 * due to severe stability issues..." when it is taken down for stability. Treated
 * as an ordinary 403 it would be classified as a dead session, offering to sign
 * the reader out while their token is fine and no retry would help until AniList
 * comes back - a server outage is the honest classification.
 */
internal fun reportsApiDisabled(text: String): Boolean {
    if (text.isBlank()) return false
    return text.contains("temporarily disabled", ignoreCase = true) ||
        text.contains("stability issues", ignoreCase = true)
}

/**
 * Builds a [AniListErrorKind.PRIVATE_PROFILE] failure.
 *
 * No app-wide notice: unlike a dead token or a server outage, this is not a
 * problem with the session or with AniList - it is an answer about one profile,
 * and the surface that asked for it already has somewhere to say so.
 */
private fun privateProfileException(): AniListException =
    AniListException(
        kind = AniListErrorKind.PRIVATE_PROFILE,
        message = "This AniList profile is private."
    )

/**
 * Builds a [AniListErrorKind.INVALID_SESSION] failure and raises the app-wide
 * notice.
 *
 * The same one-place-for-one-behaviour rule as [rateLimitedException]: a dead
 * token is raised from the HTTP road and the GraphQL-message road, and each
 * would otherwise have to remember to notify. [SystemNotices] collapses the burst
 * of parallel auth failures a single screen produces into one notice. This is the
 * case the per-screen surfaces cannot cover on their own - a *background* refresh
 * that comes back 401 has no sheet to show "sign in again" on, so without the
 * notice it fails silently.
 */
private fun sessionExpiredException(cause: Throwable? = null): AniListException {
    SystemNotices.report(SystemNotices.Notice.SessionExpired)
    return AniListException(
        kind = AniListErrorKind.INVALID_SESSION,
        message = "Session expired. Please re-authenticate.",
        cause = cause
    )
}

/**
 * Builds a [AniListErrorKind.SERVER] failure and raises the app-wide notice.
 *
 * 5xx is AniList's problem, not the reader's, and the same outage fails every
 * in-flight request at once - hence the deduped notice rather than a Toast per
 * request.
 */
private fun serverException(code: Int, cause: Throwable? = null): AniListException {
    SystemNotices.report(SystemNotices.Notice.ServerDown)
    return AniListException(
        kind = AniListErrorKind.SERVER,
        message = "AniList is having trouble right now (HTTP $code). Try again shortly.",
        cause = cause
    )
}

/**
 * Builds a [AniListErrorKind.RATE_LIMITED] failure and raises the app-wide
 * notice, so there is exactly one place a rate limit reports from.
 *
 * Both roads that classify a 429 funnel through here: the HTTP status in
 * [aniListHttpError] below, and a GraphQL error entry carrying `status == 429`
 * in [GraphQLError.toAniListException] above, which can arrive on a response
 * whose HTTP status is not itself 429. Reporting from each construction site
 * instead would put one behaviour in two places, free to drift into one road
 * notifying and the other going quiet - and any response that touched both
 * roads would produce two notices for one failed request. [RateLimitNotice]
 * then collapses the reports that a *burst* of parallel requests produces into
 * the single notice the reader needs.
 *
 * The message stays a parameter because the two roads know different amounts:
 * the HTTP road has the `Retry-After` wait, the GraphQL road only knows the
 * request was refused.
 */
private fun rateLimitedException(
    message: String,
    retryAfterSeconds: Int? = null,
    cause: Throwable? = null
): AniListException {
    RateLimitNotice.report(retryAfterSeconds)
    return AniListException(
        kind = AniListErrorKind.RATE_LIMITED,
        message = message,
        retryAfterSeconds = retryAfterSeconds,
        cause = cause
    )
}

/**
 * Turns an HTTP status into a classified failure.
 *
 * Separate from the Retrofit plumbing so the mapping can be reasoned about (and
 * tested) without constructing a network response.
 *
 * [reportedError] is the first entry of `errors` parsed out of the response
 * body. It is not an optimisation, it is the whole point: AniList answers a
 * rejected token with **HTTP 400** and
 * `{"errors":[{"message":"Invalid token","status":400}]}`, which is the same
 * status it uses for a malformed query. Classifying on the status alone made
 * every dead session an unknown error, so the dashboard offered a Retry button
 * that could never succeed instead of "Sign in again", and `AuthViewModel` -
 * which only discards a token AniList has refused - stored the refused token
 * and signed the user straight into it.
 */
fun aniListHttpError(
    code: Int,
    retryAfterSeconds: Int? = null,
    cause: Throwable? = null,
    reportedError: GraphQLError? = null
): AniListException {
    // Verdicts the body cannot overturn, decided first. 429 is also the only
    // place `Retry-After` exists, so it has to be answered here.
    //
    // A withheld profile is the one exception, and it has to come before the
    // 401/403 branch: the privacy overhaul makes a block answer like a private
    // account, and a private account's refusal is not a dead session.
    if (code == 403 && reportsPrivateProfile(reportedError?.message.orEmpty())) {
        return privateProfileException()
    }
    // A severe-outage 403 is AniList saying the whole API is down, not that the
    // reader's token is dead. Classified as a server failure so the app raises
    // ServerDown and offers a retry rather than signing the reader out.
    if (code == 403 && reportsApiDisabled(reportedError?.message.orEmpty())) {
        return serverException(code = code, cause = cause)
    }
    if (code == 401 || code == 403) {
        return sessionExpiredException(cause = cause)
    }
    if (code == 429) {
        // `Retry-After` is free text from the server, and the interceptor has
        // already refused to sleep on a negative one. It must not reach the
        // reader either: the old mapping printed "Try again in -1s.", which is
        // not an instruction, and `RateLimitNotice` now repeats the number in
        // the app-wide notice. Only negative is dropped - zero is a real "retry
        // now" that the interceptor acts on too - and a missing wait falls back
        // to the generic minute.
        val waitSeconds = retryAfterSeconds?.takeIf { it >= 0 }
        return rateLimitedException(
            message = "AniList is rate limiting this device. Try again in ${waitSeconds ?: 60}s.",
            retryAfterSeconds = waitSeconds,
            cause = cause
        )
    }
    if (code in 500..599) {
        return serverException(code = code, cause = cause)
    }

    // 400 and 404 are the statuses AniList overloads, so the body decides.
    if (reportedError != null) return reportedError.toAniListException()

    return when (code) {
        404 -> AniListException(
            kind = AniListErrorKind.NOT_FOUND,
            message = "Not found on AniList.",
            cause = cause
        )
        else -> AniListException(
            kind = AniListErrorKind.UNKNOWN,
            message = "Unexpected response from AniList (HTTP $code).",
            cause = cause
        )
    }
}
