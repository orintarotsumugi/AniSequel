package com.anisequel.data.network

import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Absorbs the short rate-limit spikes AniList's burst limiter produces, and stops
 * requests from hammering AniList while a longer cooldown is in force.
 *
 * AniList documents 90 requests per minute - currently degraded to 30 - plus a
 * burst limiter that rejects requests that arrive too close together. When it
 * trips, the response carries `Retry-After` with the number of seconds to wait
 * and `X-RateLimit-Reset` with the Unix timestamp when the limit resets.
 *
 * Since 2026-11-23 the budget is charged per *field* as well as per request:
 * every aliased root and every `Page` in a document counts separately, so one
 * document can spend several of the thirty. That is why the cover batch asks for
 * one `Page.media(id_in:)` field rather than one alias per link (see
 * `GraphQLQueries.getMediaCoversQuery`), and why the retry below is per document
 * rather than per alias - a 429 for the document is one answer, not one per
 * field.
 *
 * The retry here is deliberately narrow:
 *
 *  - **One** extra attempt, not a loop. A client that retries until it succeeds
 *    is indistinguishable from the hammering the limiter exists to stop.
 *  - Only when the wait is between zero and [MAX_RETRY_AFTER_SECONDS]. A
 *    60-second penalty is not something to hide behind a spinner; it is
 *    reported to the user as a rate-limit error with the wait time so they can
 *    decide.
 *
 * The cooldown is recorded for every usable 429, including the long ones that
 * are not retried. AniList's rate-limit guide warns that clients which keep
 * ignoring 429 responses can be automatically blocked, so while a cooldown is
 * active every request is answered locally with a 429 carrying the remaining
 * wait instead of being sent to spend another refusal. The deadline only ever
 * moves forward: a shorter penalty reported during an active episode cannot cut
 * the earlier promise short.
 *
 * It is registered *before* [AuthInterceptor], which makes it the outermost
 * application interceptor: the retry therefore re-enters `AuthInterceptor` and
 * re-reads the bearer token. That ordering is the difference between a retry
 * that works after a token refresh and one that replays a stale `Authorization`
 * header - see `NetworkClient.createApiService`.
 */
class RateLimitInterceptor(
    /**
     * The clock every cooldown decision reads. Injectable so the cooldown can be
     * tested at its edges without sleeping.
     */
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    /**
     * Blocks the calling worker for [millis]. Injectable so the one retry path
     * can be tested without a real one-second sleep - the production default is
     * the thread sleep this always used.
     */
    private val sleepMillis: (Long) -> Unit = { millis -> Thread.sleep(millis) }
) : Interceptor {

    /**
     * When the current rate-limit cooldown ends, or 0 before any 429.
     *
     * An [AtomicLong] rather than a plain `var`: OkHttp runs interceptors on
     * several worker threads at once, and all of them must see a report made by
     * one of them.
     */
    private val cooldownUntilMillis = AtomicLong(0L)

    override fun intercept(chain: Interceptor.Chain): Response {
        val now = clockMillis()
        val remainingMillis = cooldownUntilMillis.get() - now
        if (remainingMillis > 0L) {
            return cooldownResponse(chain.request(), remainingMillis)
        }

        val response = chain.proceed(chain.request())
        if (response.code != HTTP_TOO_MANY_REQUESTS) return response

        val waitSeconds = waitSeconds(response, now)

        // `Retry-After` is free text from the server, so it is not something to
        // sleep on blindly. A negative value used to pass the upper-bound check
        // below - -1 is not greater than 5 - and reach `Thread.sleep(-1000)`,
        // which throws `IllegalArgumentException` straight out of `intercept`,
        // turning a "please slow down" 429 into a crash on the OkHttp worker.
        //
        // A negative wait is treated as "no usable wait" and the 429 is handed
        // back to the caller to report. Zero is still a usable wait - it costs
        // nothing to retry once - and an unparseable header is never trusted.
        if (waitSeconds == null || waitSeconds < 0) {
            return response
        }

        recordCooldown(now, waitSeconds)

        if (waitSeconds > MAX_RETRY_AFTER_SECONDS) {
            return response.withRetryAfter(waitSeconds)
        }

        response.close()
        sleepMillis(TimeUnit.SECONDS.toMillis(waitSeconds.toLong()))

        val retry = chain.proceed(chain.request())
        if (retry.code == HTTP_TOO_MANY_REQUESTS) {
            // A second refusal starts a new cooldown even though this call will
            // not retry again: every other request queued behind it should see
            // the wait rather than hit the limiter too.
            val retryNow = clockMillis()
            val retryWait = waitSeconds(retry, retryNow)
            if (retryWait != null) {
                recordCooldown(retryNow, retryWait)
                return retry.withRetryAfter(retryWait)
            }
        }
        // If the retry is throttled again, the caller sees the 429 and the
        // repository turns it into a rate-limit error with the real wait time.
        return retry
    }

    /**
     * The usable wait from a 429 response, in seconds.
     *
     * `Retry-After` is preferred; when it is absent or unusable the documented
     * `X-RateLimit-Reset` Unix timestamp is used as a fallback, so a response
     * that only carries the reset header still tells the app how long to wait
     * instead of falling back to a guessed minute.
     */
    private fun waitSeconds(response: Response, nowMillis: Long): Int? {
        val retryAfter = response.header("Retry-After")?.trim()?.toIntOrNull()
        if (retryAfter != null && retryAfter >= 0) return retryAfter
        val resetAtSeconds = response.header("X-RateLimit-Reset")?.trim()?.toLongOrNull()
            ?: return null
        val remainingMillis = resetAtSeconds * 1_000L - nowMillis
        if (remainingMillis < 0L) return null
        return ((remainingMillis + 999L) / 1_000L).toInt()
    }

    private fun recordCooldown(nowMillis: Long, waitSeconds: Int) {
        val candidate = nowMillis + waitSeconds * 1_000L
        cooldownUntilMillis.updateAndGet { existing ->
            if (existing > candidate) existing else candidate
        }
    }

    /**
     * A local 429 for a request made during an active cooldown.
     *
     * Built as a real [Response] so the repository classifies it through the same
     * HTTP road as AniList's own 429: the reader gets the rate-limit error and
     * notice, and no request leaves the device to be penalised again.
     */
    private fun cooldownResponse(request: Request, remainingMillis: Long): Response {
        val seconds = ((remainingMillis + 999L) / 1_000L).coerceAtLeast(1L).toInt()
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(HTTP_TOO_MANY_REQUESTS)
            .message("Too Many Requests")
            .header("Retry-After", seconds.toString())
            .body("".toResponseBody(null))
            .build()
    }

    /**
     * Makes a wait derived from `X-RateLimit-Reset` visible in `Retry-After`, so
     * the repository's error mapping reads the same wait this interceptor used.
     */
    private fun Response.withRetryAfter(seconds: Int): Response {
        val current = header("Retry-After")?.trim()?.toIntOrNull()
        if (current != null && current >= 0) return this
        return newBuilder().header("Retry-After", seconds.toString()).build()
    }

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val MAX_RETRY_AFTER_SECONDS = 5
    }
}
