package com.anisequel

import com.anisequel.data.network.RateLimitInterceptor
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rate-limit retry, and the value it must refuse to trust.
 *
 * `Retry-After` is free text from the server. A negative value used to pass the
 * `> MAX_RETRY_AFTER_SECONDS` upper-bound check - because -1 is not greater than
 * 5 - and reach `Thread.sleep(-1000)`, which throws `IllegalArgumentException`
 * out of `intercept`. That turned a "please slow down" 429 into an exception
 * thrown on an OkHttp worker thread, which is a far worse outcome than simply
 * reporting the rate limit.
 *
 * These call `intercept` directly against a fake chain rather than going through
 * a live client, so they exercise the parsing and the sleep decision without
 * actually sleeping for a real number of seconds.
 */
class RateLimitInterceptorTest {

    private class FakeChain(
        private val responses: MutableList<Response>
    ) : Interceptor.Chain {
        var proceedCalls = 0
            private set

        override fun request(): Request = Request.Builder().url("https://graphql.anilist.co/").build()

        override fun proceed(request: Request): Response {
            proceedCalls++
            return responses.removeAt(0)
        }

        override fun connection() = null
        override fun call() = throw UnsupportedOperationException()
        override fun connectTimeoutMillis() = 0
        override fun withConnectTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        override fun readTimeoutMillis() = 0
        override fun withReadTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
        override fun writeTimeoutMillis() = 0
        override fun withWriteTimeout(timeout: Int, unit: java.util.concurrent.TimeUnit) = this
    }

    private fun response(code: Int, retryAfter: String?, reset: String? = null): Response {
        val builder = Response.Builder()
            .request(Request.Builder().url("https://graphql.anilist.co/").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("test")
            .body("".toResponseBody(null))
        if (retryAfter != null) builder.header("Retry-After", retryAfter)
        if (reset != null) builder.header("X-RateLimit-Reset", reset)
        return builder.build()
    }

    @Test
    fun `a negative retry-after is handed back instead of slept on`() {
        val chain = FakeChain(mutableListOf(response(429, "-1")))

        // The bug: this used to throw IllegalArgumentException out of intercept.
        val result = RateLimitInterceptor().intercept(chain)

        assertEquals(429, result.code)
        assertEquals("a negative wait must not trigger a retry", 1, chain.proceedCalls)
    }

    @Test
    fun `a retry-after above the cap is not retried`() {
        val chain = FakeChain(mutableListOf(response(429, "60")))

        val result = RateLimitInterceptor().intercept(chain)

        assertEquals(429, result.code)
        assertEquals("a long penalty is reported, not hidden behind a retry", 1, chain.proceedCalls)
    }

    @Test
    fun `a missing retry-after is not retried`() {
        val chain = FakeChain(mutableListOf(response(429, null)))

        val result = RateLimitInterceptor().intercept(chain)

        assertEquals(429, result.code)
        assertEquals(1, chain.proceedCalls)
    }

    @Test
    fun `garbage in the retry-after header is not retried`() {
        val chain = FakeChain(mutableListOf(response(429, "later")))

        val result = RateLimitInterceptor().intercept(chain)

        assertEquals(429, result.code)
        assertEquals(1, chain.proceedCalls)
    }

    @Test
    fun `a zero-second wait retries exactly once`() {
        val chain = FakeChain(
            mutableListOf(
                response(429, "0"),
                response(200, null)
            )
        )

        val result = RateLimitInterceptor().intercept(chain)

        assertEquals(200, result.code)
        assertEquals("one extra attempt, never a loop", 2, chain.proceedCalls)
    }

    @Test
    fun `a success is passed straight through`() {
        val chain = FakeChain(mutableListOf(response(200, null)))

        val result = RateLimitInterceptor().intercept(chain)

        assertEquals(200, result.code)
        assertEquals(1, chain.proceedCalls)
    }

    @Test
    fun `a long penalty arms a cooldown that stops later requests locally`() {
        var now = 1_000_000L
        val sleeps = mutableListOf<Long>()
        val interceptor = RateLimitInterceptor(
            clockMillis = { now },
            sleepMillis = { sleeps += it }
        )

        val limitedChain = FakeChain(mutableListOf(response(429, "60")))
        val limited = interceptor.intercept(limitedChain)
        assertEquals(429, limited.code)
        assertEquals(1, limitedChain.proceedCalls)
        assertTrue("a long penalty is not slept on", sleeps.isEmpty())

        now += 10_000L
        val blockedChain = FakeChain(mutableListOf())
        val blocked = interceptor.intercept(blockedChain)
        assertEquals("the cooldown answers locally", 429, blocked.code)
        assertEquals("no request may leave during a cooldown", 0, blockedChain.proceedCalls)
        assertEquals("50", blocked.header("Retry-After"))

        // Once the deadline passes, requests go out again.
        now += 50_000L
        val recoveredChain = FakeChain(mutableListOf(response(200, null)))
        assertEquals(200, interceptor.intercept(recoveredChain).code)
        assertEquals(1, recoveredChain.proceedCalls)
    }

    @Test
    fun `a throttled retry also arms the cooldown`() {
        val now = 5_000_000L
        val sleeps = mutableListOf<Long>()
        val interceptor = RateLimitInterceptor(
            clockMillis = { now },
            sleepMillis = { sleeps += it }
        )
        val first = FakeChain(
            mutableListOf(
                response(429, "1"),
                response(429, "30")
            )
        )

        val result = interceptor.intercept(first)
        assertEquals(429, result.code)
        assertEquals(2, first.proceedCalls)
        assertEquals(listOf(1_000L), sleeps)

        val blocked = FakeChain(mutableListOf())
        val second = interceptor.intercept(blocked)
        assertEquals(429, second.code)
        assertEquals(0, blocked.proceedCalls)
        assertEquals("30", second.header("Retry-After"))
    }

    @Test
    fun `a missing retry-after falls back to X-RateLimit-Reset`() {
        val resetAt = 1_502_035_959L
        val now = (resetAt - 3) * 1_000L
        val sleeps = mutableListOf<Long>()
        val interceptor = RateLimitInterceptor(
            clockMillis = { now },
            sleepMillis = { sleeps += it }
        )
        val chain = FakeChain(
            mutableListOf(
                response(429, null, reset = resetAt.toString()),
                response(200, null)
            )
        )

        val result = interceptor.intercept(chain)
        assertEquals(200, result.code)
        assertEquals(2, chain.proceedCalls)
        assertEquals(listOf(3_000L), sleeps)
    }

    @Test
    fun `a long reset deadline is reported with a normalized retry-after`() {
        val resetAt = 1_502_035_959L
        val now = (resetAt - 30) * 1_000L
        val interceptor = RateLimitInterceptor(
            clockMillis = { now },
            sleepMillis = { error("a long wait must not sleep") }
        )
        val chain = FakeChain(mutableListOf(response(429, null, reset = resetAt.toString())))

        val result = interceptor.intercept(chain)
        assertEquals(429, result.code)
        assertEquals(1, chain.proceedCalls)
        assertEquals("30", result.header("Retry-After"))
    }
}
