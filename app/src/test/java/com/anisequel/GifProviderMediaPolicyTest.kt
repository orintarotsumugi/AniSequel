package com.anisequel

import com.anisequel.data.network.GifSearchApi
import com.anisequel.data.network.GifSearchFailure
import com.anisequel.data.network.GifukaiGifs
import com.anisequel.data.network.GifukaiResponse
import com.anisequel.data.network.GiphyGifs
import com.anisequel.data.network.GiphyResponse
import com.anisequel.data.network.NekosBestGifs
import com.anisequel.data.network.NekosResponse
import com.anisequel.data.network.NetworkClient
import com.anisequel.data.network.SafebooruGifs
import com.anisequel.data.network.SafebooruPost
import com.anisequel.data.network.TenorGifs
import com.anisequel.data.network.TenorResponse
import com.anisequel.data.network.booruTileUrl
import com.anisequel.data.network.gifSearchApiFor
import com.anisequel.data.network.isAnyGifProviderMediaUrl
import com.anisequel.data.network.isGifProviderApiUrl
import com.anisequel.data.network.isGifProviderMediaUrl
import com.anisequel.data.network.toGifPage
import com.anisequel.data.network.toGifResult
import com.anisequel.domain.gif.GifProvider
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The same provider-safety rules that KLIPY started with now cover every GIF
 * index: documented HTTPS media hosts, byte-for-byte URLs, animated renditions
 * only, no redirect following on search requests, and an API-host check on the
 * final response. These tests pin each provider's mapping and the shared search
 * failure shapes without opening a socket.
 */
class GifProviderMediaPolicyTest {

    @Test
    fun `each provider accepts only its documented https media hosts and animated paths`() {
        val valid = mapOf(
            GifProvider.SAFEBOORU to "https://safebooru.org/images/1/a.gif",
            GifProvider.NEKOS_BEST to "https://nekos.best/api/v2/hug/x.gif",
            GifProvider.GIFUKAI to "https://cdn.gifukai.com/hug/x.gif",
            GifProvider.GIPHY to "https://media2.giphy.com/media/x/giphy.gif",
            GifProvider.TENOR to "https://media.tenor.com/x.gif",
            GifProvider.KLIPY to "https://static1.klipy.com/x.webp"
        )
        valid.forEach { (provider, url) ->
            assertTrue("$provider should accept $url", isGifProviderMediaUrl(provider, url))
        }

        GifProvider.entries.forEach { provider ->
            listOf(
                "http://evil.example/x.gif",
                "https://evil.example/x.gif",
                "https://safebooru.org.evil.example/x.gif",
                "https://safebooru.org:8443/x.gif",
                "https://user:pass@safebooru.org/x.gif",
                "/images/x.gif",
                "//safebooru.org/x.gif",
                "https://safebooru.org/a b.gif"
            ).forEach { bad ->
                assertFalse("$provider should reject $bad", isGifProviderMediaUrl(provider, bad))
            }
        }
        assertFalse(
            "a still is never an attachment embed",
            isGifProviderMediaUrl(GifProvider.SAFEBOORU, "https://safebooru.org/thumbnails/1/a.jpg")
        )
        assertFalse(
            "a KLIPY still is never an attachment embed either",
            isGifProviderMediaUrl(GifProvider.KLIPY, "https://static.klipy.com/a.jpg")
        )
        assertTrue(
            "a KLIPY still is still provider media for the cache policy",
            isAnyGifProviderMediaUrl("https://static.klipy.com/a.jpg")
        )
        assertTrue(
            "a still is allowed only as a Safebooru grid preview",
            isGifProviderMediaUrl(
                GifProvider.SAFEBOORU,
                "https://safebooru.org/thumbnails/1/a.jpg",
                allowStill = true
            )
        )
    }

    @Test
    fun `each provider api must stay on its own https host`() {
        val valid = mapOf(
            GifProvider.SAFEBOORU to "https://safebooru.org/index.php?page=dapi",
            GifProvider.NEKOS_BEST to "https://nekos.best/api/v2/hug",
            GifProvider.GIFUKAI to "https://api.gifukai.com/v1/hug",
            GifProvider.GIPHY to "https://api.giphy.com/v1/gifs/search",
            GifProvider.TENOR to "https://tenor.googleapis.com/v2/search",
            GifProvider.KLIPY to "https://api.klipy.com/api/v1/k/gifs/search"
        )
        valid.forEach { (provider, url) ->
            assertTrue("$provider should accept $url", isGifProviderApiUrl(provider, url))
        }
        GifProvider.entries.forEach { provider ->
            listOf(
                "http://api.example/x",
                "https://evil.example/x",
                "https://user@api.example/x",
                "https://api.example:8443/x"
            ).forEach { bad ->
                assertFalse("$provider should reject $bad", isGifProviderApiUrl(provider, bad))
            }
        }
    }

    @Test
    fun `only provider media urls use the no-cache policy`() {
        listOf(
            "https://static.klipy.com/x.gif",
            "https://media.giphy.com/media/x/giphy.gif",
            "https://media.tenor.com/x.gif",
            "https://nekos.best/api/v2/hug/x.gif",
            "https://cdn.gifukai.com/hug/x.gif",
            "https://safebooru.org/images/1/a.gif"
        ).forEach { assertTrue(it, isAnyGifProviderMediaUrl(it)) }
        assertFalse(isAnyGifProviderMediaUrl("https://s3.anilist.co/file/x.jpg"))
        assertFalse(isAnyGifProviderMediaUrl("https://evil.example/x.gif"))
    }

    @Test
    fun `safebooru drops off-host and still embeds and never uses an unapproved preview`() {
        val page = listOf(
            SafebooruPost(
                id = 1,
                fileUrl = "https://evil.example/1.gif",
                sampleUrl = "https://safebooru.org/images/1/fallback.gif",
                previewUrl = "https://safebooru.org/thumbnails/1/ok.jpg",
                rating = "safe"
            ),
            SafebooruPost(
                id = 2,
                fileUrl = "https://safebooru.org/images/2/still.jpg",
                sampleUrl = "https://safebooru.org/images/2/still_sample.jpg",
                rating = "safe"
            ),
            SafebooruPost(
                id = 3,
                fileUrl = null,
                sampleUrl = "https://evil.example/3.gif",
                rating = "safe"
            )
        ).toGifPage()

        assertEquals("only the row with an approved animated copy survives", 1, page.results.size)
        assertEquals("https://safebooru.org/images/1/fallback.gif", page.results.single().embedUrl)
        assertNull(
            "a preview on an unapproved host is not used as a tile",
            booruTileUrl(
                SafebooruPost(
                    previewUrl = "https://evil.example/thumb.jpg"
                )
            )
        )
    }

    @Test
    fun `giphy drops off-host and still rows and falls back to a valid rendition`() {
        val json = """
            {"data":[
              {"id":"bad-host","images":{"original":{"url":"https://evil.example/a.gif"}}},
              {"id":"still","images":{"original":{"url":"https://media.giphy.com/media/s/giphy.jpg"}}},
              {"id":"fallback","images":{
                "original":{"url":"https://evil.example/b.gif"},
                "downsized":{"url":"https://media.giphy.com/media/b/giphy.gif","width":"320","height":"180"},
                "fixed_width":{"url":"https://media2.giphy.com/media/b/giphy.gif"}
              }},
              {"id":"good","images":{
                "original":{"url":"https://media.giphy.com/media/c/giphy.gif","width":"480","height":"270"},
                "fixed_width":{"url":"https://evil.example/c.gif"}
              }}
            ]}
        """.trimIndent()
        val page = NetworkClient.json.adapter(GiphyResponse::class.java).fromJson(json)!!
            .toGifPage(fallbackOffset = 0)

        assertEquals(listOf("fallback", "good"), page.results.map { it.id })
        assertEquals("https://media.giphy.com/media/b/giphy.gif", page.results[0].embedUrl)
        assertEquals("https://media2.giphy.com/media/b/giphy.gif", page.results[0].gridUrl)
        assertEquals("320", page.results[0].width.toString())
        assertEquals(
            "an invalid fixed_width falls back to the embed rather than a bad host",
            "https://media.giphy.com/media/c/giphy.gif",
            page.results[1].gridUrl
        )
    }

    @Test
    fun `tenor drops off-host and still rows and falls back to a valid format`() {
        val json = """
            {"results":[
              {"id":"bad","media_formats":{"gif":{"url":"https://evil.example/a.gif"}}},
              {"id":"still","media_formats":{"gif":{"url":"https://media.tenor.com/a.jpg"}}},
              {"id":"fallback","media_formats":{
                "gif":{"url":"https://evil.example/b.gif"},
                "tinygif":{"url":"https://media.tenor.com/b_tiny.gif","dims":[220,120]}
              }},
              {"id":"good","media_formats":{
                "gif":{"url":"https://media.tenor.com/c.gif","dims":[480,270]},
                "tinygif":{"url":"https://evil.example/c_tiny.gif"}
              }}
            ]}
        """.trimIndent()
        val page = NetworkClient.json.adapter(TenorResponse::class.java).fromJson(json)!!
            .toGifPage()

        assertEquals(listOf("fallback", "good"), page.results.map { it.id })
        assertEquals("https://media.tenor.com/b_tiny.gif", page.results[0].embedUrl)
        assertEquals("https://media.tenor.com/c.gif", page.results[1].embedUrl)
        assertEquals(
            "an invalid tile falls back to the embed",
            "https://media.tenor.com/c.gif",
            page.results[1].gridUrl
        )
    }

    @Test
    fun `nekos and gifukai drop off-host and still responses`() {
        val nekos = NetworkClient.json.adapter(NekosResponse::class.java).fromJson(
            """
            {"results":[
              {"url":"https://evil.example/a.gif"},
              {"url":"https://nekos.best/api/v2/hug/a.jpg"},
              {"url":"https://nekos.best/api/v2/hug/b.gif","anime_name":"Hug"}
            ]}
            """.trimIndent()
        )!!.toGifPage()
        assertEquals(1, nekos.results.size)
        assertEquals("https://nekos.best/api/v2/hug/b.gif", nekos.results.single().embedUrl)

        val good = GifukaiResponse(
            anime = "Hug",
            action = "hug",
            url = "https://cdn.gifukai.com/hug/a.gif",
            contentType = "image/gif"
        )
        assertEquals(
            "https://cdn.gifukai.com/hug/a.gif",
            good.toGifResult()?.embedUrl
        )
        assertNull(
            "a still JPEG is not a GIF result",
            good.copy(contentType = "image/jpeg").toGifResult()
        )
        assertNull(
            "an off-host file is dropped",
            good.copy(url = "https://evil.example/a.gif").toGifResult()
        )
        assertEquals(
            "animated WebP is accepted",
            "https://cdn.gifukai.com/hug/a.webp",
            good.copy(
                url = "https://cdn.gifukai.com/hug/a.webp",
                contentType = "image/webp"
            ).toGifResult()?.embedUrl
        )
    }

    @Test
    fun `every search client refuses a redirect and a response from another host`() = runBlocking {
        val providers: List<Pair<GifProvider, () -> GifSearchApi>> = listOf(
            GifProvider.SAFEBOORU to { SafebooruGifs(client = fakeClient(code = 302)) },
            GifProvider.NEKOS_BEST to { NekosBestGifs(client = fakeClient(code = 302)) },
            GifProvider.GIFUKAI to { GifukaiGifs(client = fakeClient(code = 302)) },
            GifProvider.GIPHY to { GiphyGifs("key", client = fakeClient(code = 302)) },
            GifProvider.TENOR to { TenorGifs("key", client = fakeClient(code = 302)) }
        )
        val queries = mapOf(
            GifProvider.SAFEBOORU to "holo",
            GifProvider.NEKOS_BEST to "hug",
            GifProvider.GIFUKAI to "hug",
            GifProvider.GIPHY to "hug",
            GifProvider.TENOR to "hug"
        )
        providers.forEach { (provider, build) ->
            val error = build().search(queries.getValue(provider), null).exceptionOrNull()
            assertTrue(
                "$provider did not report the redirect: ${error?.message}",
                error is GifSearchFailure &&
                    error.message.orEmpty().contains("redirected somewhere this app will not fetch")
            )
        }

        val offHost = listOf(
            GifProvider.SAFEBOORU to { SafebooruGifs(client = fakeClient(code = 200, wrongHost = true)) },
            GifProvider.NEKOS_BEST to { NekosBestGifs(client = fakeClient(code = 200, wrongHost = true)) },
            GifProvider.GIFUKAI to { GifukaiGifs(client = fakeClient(code = 200, wrongHost = true)) },
            GifProvider.GIPHY to { GiphyGifs("key", client = fakeClient(code = 200, wrongHost = true)) },
            GifProvider.TENOR to { TenorGifs("key", client = fakeClient(code = 200, wrongHost = true)) }
        )
        offHost.forEach { (provider, build) ->
            val error = build().search(queries.getValue(provider), null).exceptionOrNull()
            assertTrue(
                "$provider did not reject an off-host response: ${error?.message}",
                error is GifSearchFailure &&
                    error.message.orEmpty().contains("redirected somewhere this app will not fetch")
            )
        }
    }

    private fun fakeClient(code: Int, wrongHost: Boolean = false): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(object : Interceptor {
                override fun intercept(chain: Interceptor.Chain): Response {
                    val request = if (wrongHost) {
                        Request.Builder().url("https://evil.example/steal").build()
                    } else {
                        chain.request()
                    }
                    val builder = Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("test")
                        .body("{}".toResponseBody())
                    if (code == 302) {
                        builder.header("Location", "https://evil.example/steal")
                    }
                    return builder.build()
                }
            })
            .build()
}
