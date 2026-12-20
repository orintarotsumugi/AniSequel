package com.anisequel

import com.anisequel.data.network.GifMediaSafetyInterceptor
import com.anisequel.data.network.isAnyGifProviderMediaUrl
import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaHtml
import com.anisequel.ui.components.novamarkdown.NovaImageLoadResult
import com.anisequel.ui.components.novamarkdown.NovaImageSourceKind
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.NovaSvgAsset
import com.anisequel.ui.components.novamarkdown.NovaSvgDiskCache
import com.anisequel.ui.components.novamarkdown.loadNovaImage
import com.anisequel.ui.components.novamarkdown.nestedInlines
import com.anisequel.ui.components.novamarkdown.novaDisplayDocument
import com.anisequel.ui.components.novamarkdown.novaImageSourceKind
import com.anisequel.ui.components.novamarkdown.svgClient
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GIF-provider pictures in profile bios.
 *
 * Comments got provider-host validation, redirect refusal, animated-only
 * handling and the no-durable-cache rule first. A bio is the other place a
 * large part of the app's Tenor, GIPHY and KLIPY media is shown, and it has a
 * second fetch path the comment renderer does not: the extensionless probe
 * (`loadNovaImage`/`svgClient`) and the full-screen viewer. These tests pin
 * that every provider's bio image is parsed from both representations, stays
 * on the raster/ImageDecoder path, and never becomes a durable disk copy or
 * follows a provider redirect off its documented hosts.
 */
class BioGifProviderMediaTest {

    private val providerUrls = listOf(
        "https://safebooru.org/images/1/a.gif",
        "https://nekos.best/api/v2/hug/x.gif",
        "https://cdn.gifukai.com/hug/x.gif",
        "https://media0.giphy.com/media/x/giphy.gif",
        "https://media.tenor.com/giU9QtwVZg4AAAAM/anime-fran.gif",
        "https://static2.klipy.com/ii/806058dc2bb1252215f5013346b7dd2c/d3/10/Z5qxxYSDOKHG8.gif"
    )

    private fun urlsIn(blocks: List<NovaBlock>): List<String> {
        val out = mutableListOf<String>()

        fun inlines(tokens: List<NovaInline>) {
            tokens.forEach { token ->
                if (token is NovaInline.Image) {
                    out += token.url
                } else {
                    inlines(token.nestedInlines())
                }
            }
        }

        fun walk(nodes: List<NovaBlock>) {
            nodes.forEach { node ->
                when (node) {
                    is NovaBlock.Image -> out += node.url
                    is NovaBlock.Paragraph -> inlines(node.inlines)
                    is NovaBlock.Heading -> inlines(node.inlines)
                    is NovaBlock.Subtext -> inlines(node.inlines)
                    is NovaBlock.Quote -> walk(node.blocks)
                    is NovaBlock.Spoiler -> walk(node.blocks)
                    is NovaBlock.BulletList -> node.items.forEach { walk(it.blocks) }
                    is NovaBlock.Table -> {
                        node.headers.forEach { inlines(it.inlines) }
                        node.rows.forEach { row -> row.forEach { inlines(it.inlines) } }
                    }
                    else -> Unit
                }
            }
        }

        walk(blocks)
        return out
    }

    @Test
    fun `every provider GIF parses from bio markdown and HTML image forms`() {
        providerUrls.forEach { url ->
            assertTrue("$url should be recognized as provider media", isAnyGifProviderMediaUrl(url))

            val markdownForms = listOf(
                "img($url)",
                "~~~img220($url)~~~",
                "before ![gif]($url) after"
            )
            markdownForms.forEach { markdown ->
                assertEquals(
                    "markdown bio form should keep $url",
                    listOf(url),
                    urlsIn(NovaMarkdown.parse(markdown))
                )
            }

            val htmlForms = listOf(
                "<center><img width='' src='$url'></center>",
                "<p><img width='230' src=' $url'></p>",
                "&lt;img src='$url'&gt;"
            )
            htmlForms.forEach { html ->
                assertEquals(
                    "HTML bio form should keep $url",
                    listOf(url),
                    urlsIn(NovaHtml.parse(html))
                )
            }
        }
    }

    @Test
    fun `published bio shapes keep Tenor, GIPHY and KLIPY GIFs with HTML and markdown fallback`() {
        val jzTenor = "https://media.tenor.com/giU9QtwVZg4AAAAM/anime-fran.gif"
        val nyxGiphy = "https://media0.giphy.com/media/x/giphy.gif"
        val nyxTenorWebp = "https://media.tenor.com/nq5mtWwKXbgAAAAm/chiikawa-love.webp"
        val obitoFirst = "https://media1.tenor.com/m/EWwYmIsWKroAAAAC/kaneki-tokyo-ghoul.gif"
        val obitoSecond = "https://media1.tenor.com/m/Mnct3fmGikYAAAAd/aizen-aizen-sosuke.gif"
        val klipy = "https://static2.klipy.com/ii/806058dc2bb1252215f5013346b7dd2c/d3/10/Z5qxxYSDOKHG8.gif"

        val cases = listOf(
            Triple(
                "llo\n~~~<u>hi</u>\nimg($jzTenor)~~~\nbye",
                "<p>llo</p>\n<center><u>hi</u>\n<img width='' src='$jzTenor'></center>",
                listOf(jzTenor)
            ),
            Triple(
                "~~~img230($nyxGiphy)~~~\n~~~img($nyxTenorWebp)~~~",
                "<center><img width='230' src='$nyxGiphy'></center>\n" +
                    "<center><img width='' src='$nyxTenorWebp'></center>",
                listOf(nyxGiphy, nyxTenorWebp)
            ),
            Triple(
                "img220($obitoFirst)\n img220( $obitoSecond)",
                "<center><img width='220' src='$obitoFirst'> </center>" +
                    "<center><img width='220' src=' $obitoSecond'></center>",
                listOf(obitoFirst, obitoSecond)
            ),
            Triple(
                "![x]($klipy)",
                "<p><img src='$klipy'></p>",
                listOf(klipy)
            )
        )

        cases.forEach { (markdown, html, expected) ->
            val fromHtml = novaDisplayDocument(markdown = markdown, html = html)
            assertTrue("HTML must be the display source", fromHtml.key.startsWith("html:"))
            assertEquals(expected, urlsIn(fromHtml.blocks))

            val fromMarkdown = novaDisplayDocument(markdown = markdown, html = null)
            assertTrue("missing HTML must fall back to markdown", fromMarkdown.key.startsWith("md:"))
            assertEquals(expected, urlsIn(fromMarkdown.blocks))
        }
    }

    @Test
    fun `v2 converted bio HTML keeps its GIF and is the display source`() {
        // The live shape returned by `about(asHtml: true, htmlVersion: 2)` for
        // Kaero: block Markdown is now real headings/paragraphs and the GIF is
        // an HTML image with styling. With the old default converter this bio
        // returned raw Markdown inside <center>, and some bios came back wrapped
        // in invalid <b4> tags. The converted HTML must win and keep the GIF.
        val gif = "https://i.imgur.com/KkFgSlh.gif"
        val markdown = "~~~\n# Hey, I'm Kaero!\n![fallback](https://media.tenor.com/fallback.gif)\n~~~"
        val html = """
            <center>
            <h1><strong>Hey, I'm Kaero!</strong></h1>
            <h3>Just a 30 year old Canadian guy with questionable taste.</h3>
            <img src="$gif" width="500px">
            <p>Account Birthday: May 27, 2015</p>
            <p><a href="https://simkl.com/1320245/tv/" target="_blank" rel="noopener noreferrer">TV List</a></p>
            </center>
        """.trimIndent()

        val document = novaDisplayDocument(markdown = markdown, html = html)

        assertTrue("converted v2 HTML must be the display source", document.key.startsWith("html:"))
        assertEquals(listOf(gif), urlsIn(document.blocks))
        val image = document.blocks.filterIsInstance<NovaBlock.Image>().single()
        assertEquals("500", image.width)
    }

    @Test
    fun `provider bio GIFs stay on the animated raster pipeline`() {
        providerUrls.forEach { url ->
            assertEquals(
                "$url must go through Coil's ImageDecoder path, not the probe or SVG path",
                NovaImageSourceKind.Raster,
                novaImageSourceKind(url)
            )
        }
    }

    @Test
    fun `provider media is never read from or written to the durable svg disk cache`() = runBlocking {
        val directory = Files.createTempDirectory("bio-provider-cache").toFile()
        try {
            val cache = NovaSvgDiskCache(directory)
            val url = "https://media.tenor.com/bio-probe-${UUID.randomUUID()}"
            val calls = AtomicInteger()
            val body = """
                <svg xmlns="http://www.w3.org/2000/svg" width="600" height="200">
                  <text>Provider</text>
                </svg>
            """.trimIndent()

            val result = loadNovaImage(
                url = url,
                client = client(body.toByteArray(), "image/svg+xml", calls),
                diskCache = cache
            )

            assertTrue(result is NovaImageLoadResult.Svg)
            assertEquals(1, calls.get())
            assertEquals("provider media must not create a disk cache entry", 0L, cache.totalBytes())
            assertNull(
                "a fresh cache instance must not find provider media on disk",
                NovaSvgDiskCache(directory).get(url)
            )

            val cachedUrl = "https://media.giphy.com/bio-cached-${UUID.randomUUID()}"
            cache.put(
                cachedUrl,
                NovaSvgAsset(
                    markup = "<svg viewBox='0 0 10 10'><text>cached</text></svg>",
                    aspectRatio = 1f,
                    animated = false
                )
            )
            assertTrue(cache.get(cachedUrl) != null)
            val networkCalls = AtomicInteger()
            val fresh = "<svg viewBox='0 0 20 10'><text>network</text></svg>"
            val fetched = loadNovaImage(
                url = cachedUrl,
                client = client(fresh.toByteArray(), "image/svg+xml", networkCalls),
                diskCache = cache
            )

            assertTrue(fetched is NovaImageLoadResult.Svg)
            assertEquals(
                "provider media must not be served from the durable disk cache",
                1,
                networkCalls.get()
            )
            assertTrue((fetched as NovaImageLoadResult.Svg).asset.markup.contains("network"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `the bio probe client applies provider redirect safety`() {
        assertTrue(
            "loadNovaImage's client must refuse provider redirects off documented hosts",
            svgClient.networkInterceptors.any { it === GifMediaSafetyInterceptor }
        )
    }

    /**
     * Coil's `ImageRequest.Builder` needs an Android `Context`, so the wiring is
     * pinned the same way [BioAnimationTest] pins decoder registration: by
     * reading the request builders that render bio pictures and the full-screen
     * viewer around them.
     */
    @Test
    fun `every bio and full-screen image request applies the provider cache policy`() {
        var root = File(".").absoluteFile
        while (!File(root, "settings.gradle.kts").exists()) {
            root = root.parentFile ?: error("no settings.gradle.kts above the working directory")
        }
        val sources = listOf(
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownMedia.kt",
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaDynamicSvg.kt",
            "app/src/main/java/com/anisequel/ui/components/detail/PersonPortraitViewer.kt",
            "app/src/main/java/com/anisequel/ui/components/detail/CoverViewerArtwork.kt"
        )
        sources.forEach { relative ->
            val source = File(root, relative).readText()
            assertTrue(
                "$relative builds an image request without gifMediaCachePolicy, so a " +
                    "bio GIF could become a durable copy or slip past provider rules",
                source.contains(".gifMediaCachePolicy(")
            )
        }
    }

    private fun client(
        body: ByteArray,
        contentType: String?,
        calls: AtomicInteger
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            calls.incrementAndGet()
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .apply { contentType?.let { header("Content-Type", it) } }
                .body(body.toResponseBody(contentType?.toMediaTypeOrNull()))
                .build()
        }
        .build()
}
