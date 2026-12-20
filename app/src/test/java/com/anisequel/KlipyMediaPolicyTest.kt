package com.anisequel

import com.anisequel.data.network.KlipyFailureKind
import com.anisequel.data.network.KlipyGifs
import com.anisequel.data.network.KlipyResponse
import com.anisequel.data.network.KlipySearchFailure
import com.anisequel.data.network.GifMediaSafetyInterceptor
import com.anisequel.data.network.NetworkClient
import com.anisequel.data.network.isKlipyApiUrl
import com.anisequel.data.network.isKlipyMediaUrl
import com.anisequel.data.network.isKlipyRootRelativeUrl
import com.anisequel.data.network.klipyDiagnostic
import com.anisequel.data.network.toGifPage
import com.anisequel.domain.gif.GifProvider
import com.anisequel.domain.gif.gifSearchPlaceholder
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * KLIPY's response URLs are untrusted input and its media terms forbid
 * re-hosting or durable independent caching. These tests pin the validation
 * that keeps a response row from becoming a request to an arbitrary host, the
 * diagnostics that must never leak the key (it lives in the request path), the
 * redirect check that runs before OkHttp follows a 3xx, and the mapper that
 * keeps only animated image renditions in the provider's original order.
 */
class KlipyMediaPolicyTest {

    private class FakeChain(
        private val original: Request,
        private val code: Int = 200,
        private val location: String? = null,
        private val body: String = "",
        private val contentType: String = "application/json",
        private val failWith: IOException? = null
    ) : Interceptor.Chain {
        var proceeded = 0

        override fun request(): Request = original

        override fun proceed(request: Request): Response {
            proceeded++
            failWith?.let { throw it }
            val builder = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("test")
                .body(body.toResponseBody(contentType.toMediaType()))
            if (location != null) builder.header("Location", location)
            return builder.build()
        }

        override fun connection(): Connection? = null
        override fun call(): Call = throw NotImplementedError("no call needed")
        override fun connectTimeoutMillis(): Int = 0
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 0
        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 0
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }

    @Test
    fun `media urls are accepted only on the three documented https hosts with a file path`() {
        listOf(
            "https://static.klipy.com/a/b.gif",
            "https://static1.klipy.com/a.webp",
            "https://static2.klipy.com/x.gif"
        ).forEach { assertTrue(it, isKlipyMediaUrl(it)) }

        listOf(
            "http://static.klipy.com/a.gif",
            "https://evil.example/a.gif",
            "https://static.klipy.com.evil.example/a.gif",
            "https://static.klipy.com/",
            "https://static.klipy.com",
            "https://static.klipy.com:8443/a.gif",
            "https://user:pass@static.klipy.com/a.gif",
            "https://static.klipy.com/a b.gif",
            "https://static.klipy.com/a\tb.gif",
            "https://static.klipy.com/a.jpg",
            "https://static.klipy.com/a.mp4",
            "https://static.klipy.com/a",
            "/a.gif",
            "//static.klipy.com/a.gif",
            ""
        ).forEach { assertFalse(it, isKlipyMediaUrl(it)) }
    }

    @Test
    fun `a klipy gif rendition whose url is a still is dropped`() {
        val json = """
            {"result":true,"data":{"data":[
              {"id":1,"file":{"hd":{"gif":{"url":"https://static.klipy.com/a.jpg"}}}},
              {"id":2,"file":{"hd":{"gif":{"url":"https://static.klipy.com/b.gif"}}}}
            ],"current_page":1,"has_next":false}}
        """.trimIndent()
        val page = NetworkClient.json.adapter(KlipyResponse::class.java).fromJson(json)!!
            .toGifPage(fallbackPage = 1)
        assertEquals("the still URL is dropped even though it sits in the gif slot", 1, page.results.size)
        assertEquals("https://static.klipy.com/b.gif", page.results.single().embedUrl)
    }

    @Test
    fun `root-relative values are recognised but never turned into a guessed host`() {
        assertTrue(isKlipyRootRelativeUrl("/media/a.gif"))
        assertFalse(isKlipyRootRelativeUrl("//static.klipy.com/a.gif"))
        assertFalse(isKlipyRootRelativeUrl("https://static.klipy.com/a.gif"))

        val json = """
            {"result":true,"data":{"data":[
              {"id":1,"file":{"hd":{"gif":{"url":"/media/a.gif"}}}},
              {"id":2,"file":{"hd":{"gif":{"url":"https://static.klipy.com/b.gif"}}}}
            ],"current_page":1,"has_next":false}}
        """.trimIndent()
        val page = NetworkClient.json.adapter(KlipyResponse::class.java).fromJson(json)!!
            .toGifPage(fallbackPage = 1)
        assertEquals("the root-relative row is dropped, not resolved", 1, page.results.size)
        assertEquals("https://static.klipy.com/b.gif", page.results.single().embedUrl)
    }

    @Test
    fun `the api url must stay on api klipy com over https with no credentials`() {
        assertTrue(isKlipyApiUrl("https://api.klipy.com/api/v1/key/gifs/search"))
        assertFalse(isKlipyApiUrl("http://api.klipy.com/api/v1/key/gifs/search"))
        assertFalse(isKlipyApiUrl("https://evil.example/api/v1/key/gifs/search"))
        assertFalse(isKlipyApiUrl("https://user@api.klipy.com/api/v1/key/gifs/search"))
        assertFalse(isKlipyApiUrl("https://api.klipy.com:8443/api/v1/key/gifs/search"))
        assertFalse(isKlipyApiUrl("https://api.klipy.com/x y"))
    }

    @Test
    fun `a diagnostic carries status content type and host and never the key or query`() {
        val line = klipyDiagnostic(401, "text/html; charset=utf-8", "api.klipy.com")
        assertEquals("KLIPY diagnostic: status=401, contentType=text/html, host=api.klipy.com", line)
        assertFalse(line.contains("secret-key"))
        assertFalse(line.contains("search"))
    }

    @Test
    fun `the mapper keeps only animated renditions, in order, and prefers hd for embed with sm for grid`() {
        val json = """
            {"result":true,"data":{"data":[
              {"id":1,"title":"first","file":{
                "hd":{"gif":{"url":"https://static.klipy.com/1-hd.gif","width":480,"height":270},
                      "jpg":{"url":"https://static.klipy.com/1-hd.jpg"}},
                "sm":{"gif":{"url":"https://static.klipy.com/1-sm.gif","width":220,"height":124}}
              }},
              {"id":2,"title":"still only","file":{"hd":{"jpg":{"url":"https://static.klipy.com/2.jpg"}}}},
              {"id":3,"title":"video only","file":{"hd":{"mp4":{"url":"https://static.klipy.com/3.mp4"}}}},
              {"id":4,"title":"webp row","type":"webp","file":{
                "md":{"webp":{"url":"https://static2.klipy.com/4.webp","width":320,"height":180}}
              }},
              {"id":5,"title":"bad host","file":{"hd":{"gif":{"url":"https://evil.example/5.gif"}}}},
              {"id":6,"title":"second","file":{"hd":{"gif":{"url":"https://static1.klipy.com/6.gif","width":100,"height":100}}}}
            ],"current_page":1,"has_next":true}}
        """.trimIndent()
        val page = NetworkClient.json.adapter(KlipyResponse::class.java).fromJson(json)!!
            .toGifPage(fallbackPage = 1)

        assertEquals(listOf("first", "webp row", "second"), page.results.map { it.title })
        assertEquals("https://static.klipy.com/1-hd.gif", page.results[0].embedUrl)
        assertEquals("https://static.klipy.com/1-sm.gif", page.results[0].gridUrl)
        assertEquals(480, page.results[0].width)
        assertEquals("https://static2.klipy.com/4.webp", page.results[1].embedUrl)
        assertEquals("https://static1.klipy.com/6.gif", page.results[2].embedUrl)
        assertEquals("2", page.next)
    }

    @Test
    fun `a redirect on a media host to a non-klipy host is refused before it is followed`() {
        val request = Request.Builder().url("https://static.klipy.com/a.gif").build()
        val evil = FakeChain(request, code = 302, location = "https://evil.example/a.gif")
        assertThrows(IOException::class.java) {
            GifMediaSafetyInterceptor.intercept(evil)
        }
        assertEquals("the interceptor must not throw before proceeding", 1, evil.proceeded)

        val safe = FakeChain(request, code = 302, location = "https://static2.klipy.com/b.gif")
        val safeResponse = GifMediaSafetyInterceptor.intercept(safe)
        assertEquals(302, safeResponse.code)
        safeResponse.close()

        val nonKlipy = Request.Builder().url("https://cdn.example/cover.jpg").build()
        val pass = FakeChain(nonKlipy, code = 302, location = "https://other.example/x.jpg")
        val passResponse = GifMediaSafetyInterceptor.intercept(pass)
        assertEquals("non-KLIPY hosts are untouched", 302, passResponse.code)
        passResponse.close()
    }

    @Test
    fun `a cleartext request to a klipy media host is refused`() {
        val request = Request.Builder().url("http://static.klipy.com/a.gif").build()
        val chain = FakeChain(request)
        assertThrows(IOException::class.java) {
            GifMediaSafetyInterceptor.intercept(chain)
        }
        assertEquals(0, chain.proceeded)
    }

    @Test
    fun `a 401 html page reports a rejected key rather than unreadable json`() = runBlocking {
        val api = KlipyGifs(
            apiKey = "secret-key",
            client = clientReturning(401, "<html>Unauthorized</html>", "text/html")
        )
        val failure = api.search("hug", null).exceptionOrNull() as KlipySearchFailure
        assertEquals(KlipyFailureKind.RejectedKey, failure.kind)
        assertFalse(failure.diagnostic.orEmpty().contains("secret-key"))
        assertTrue(failure.diagnostic.orEmpty().contains("status=401"))
    }

    @Test
    fun `a successful non-json response is typed as unexpected content type`() = runBlocking {
        val api = KlipyGifs(
            apiKey = "secret-key",
            client = clientReturning(200, "<html>ok</html>", "text/html")
        )
        val failure = api.search("hug", null).exceptionOrNull() as KlipySearchFailure
        assertEquals(KlipyFailureKind.UnexpectedContentType, failure.kind)
    }

    @Test
    fun `a redirect response from the api is refused, not followed`() = runBlocking {
        val api = KlipyGifs(
            apiKey = "secret-key",
            client = clientReturning(302, "", "application/json", location = "https://evil.example/")
        )
        val failure = api.search("hug", null).exceptionOrNull() as KlipySearchFailure
        assertEquals(KlipyFailureKind.UnsafeRedirect, failure.kind)
    }

    @Test
    fun `a json refusal uses the provider message`() = runBlocking {
        val api = KlipyGifs(
            apiKey = "secret-key",
            client = clientReturning(200, """{"result":false,"message":"bad query"}""", "application/json")
        )
        val failure = api.search("hug", null).exceptionOrNull() as KlipySearchFailure
        assertEquals(KlipyFailureKind.Refused, failure.kind)
        assertEquals("bad query", failure.message)
    }

    @Test
    fun `only klipy uses the exact Search KLIPY placeholder`() {
        assertEquals("Search KLIPY", gifSearchPlaceholder(GifProvider.KLIPY, "Klipy", null))
        assertEquals(
            "Klipy took this search.",
            gifSearchPlaceholder(GifProvider.KLIPY, "Klipy", "Klipy took this search.")
        )
        assertFalse(
            gifSearchPlaceholder(GifProvider.GIFUKAI, "Gifukai", null) == "Search KLIPY"
        )
    }

    private fun clientReturning(
        code: Int,
        body: String,
        contentType: String,
        location: String? = null
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val builder = Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("test")
                .header("Content-Type", contentType)
                .body(body.toResponseBody(contentType.toMediaType()))
            if (location != null) builder.header("Location", location)
            builder.build()
        }
        .build()
}
