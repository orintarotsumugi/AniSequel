package com.anisequel

import com.anisequel.ui.components.novamarkdown.MAX_SVG_BYTES
import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaHtml
import com.anisequel.ui.components.novamarkdown.NovaImageLoadResult
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.decodeNovaSvgAsset
import com.anisequel.ui.components.novamarkdown.isNovaSvgContentType
import com.anisequel.ui.components.novamarkdown.isNovaSvgUrl
import com.anisequel.ui.components.novamarkdown.loadNovaImage
import com.anisequel.ui.components.novamarkdown.loadNovaSvg
import com.anisequel.ui.components.novamarkdown.nestedInlines
import com.anisequel.ui.components.novamarkdown.novaDataUriBytes
import com.anisequel.ui.components.novamarkdown.novaDisplayDocument
import com.anisequel.ui.components.novamarkdown.novaImageSourceKind
import com.anisequel.ui.components.novamarkdown.novaSvgLooksLikeDocument
import com.anisequel.ui.components.novamarkdown.normalizeNovaContentType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The exact shapes from the profile-bio screenshots, plus the dynamic SVG
 * endpoints that have no `.svg` suffix.
 */
class ProfileBioRegressionTest {

    private fun imagesIn(blocks: List<NovaBlock>): List<NovaInline.Image> {
        val out = mutableListOf<NovaInline.Image>()
        fun inlines(tokens: List<NovaInline>) {
            tokens.forEach { token ->
                when (token) {
                    is NovaInline.Image -> out += token
                    else -> inlines(token.nestedInlines())
                }
            }
        }
        fun walk(nodes: List<NovaBlock>) {
            nodes.forEach { node ->
                when (node) {
                    is NovaBlock.Image -> out += NovaInline.Image(
                        node.url, node.alt, node.width, node.height
                    )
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

    private fun plainText(blocks: List<NovaBlock>): String = buildString {
        fun inlines(tokens: List<NovaInline>) {
            tokens.forEach { token ->
                when (token) {
                    is NovaInline.Text -> append(token.text)
                    is NovaInline.Code -> append(token.code)
                    is NovaInline.Mention -> append(token.username)
                    else -> inlines(token.nestedInlines())
                }
            }
        }
        blocks.forEach { block ->
            when (block) {
                is NovaBlock.Paragraph -> inlines(block.inlines)
                is NovaBlock.Heading -> inlines(block.inlines)
                is NovaBlock.Subtext -> inlines(block.inlines)
                is NovaBlock.Quote -> append(plainText(block.blocks))
                is NovaBlock.Spoiler -> append(plainText(block.blocks))
                is NovaBlock.BulletList -> block.items.forEach { append(plainText(it.blocks)) }
                is NovaBlock.Code -> append(block.code)
                else -> Unit
            }
        }
    }

    // ---- bio rendering regressions ------------------------------------------

    @Test
    fun `multiline single quoted tenor images parse as images not text or code`() {
        val bio = """
            <img width='96%'
            src='https://media1.tenor.com/m/line/line-divider.webp'>
            <img width='8%'
            src='https://media1.tenor.com/m/lightning/lightning.webp'>
        """.trimIndent()

        val blocks = NovaMarkdown.parse(bio)
        val images = imagesIn(blocks)

        assertEquals(
            listOf(
                "https://media1.tenor.com/m/line/line-divider.webp",
                "https://media1.tenor.com/m/lightning/lightning.webp"
            ),
            images.map { it.url }
        )
        assertEquals(listOf("96%", "8%"), images.map { it.width })
        assertTrue("an image tag must never become a code block", blocks.none { it is NovaBlock.Code })
        assertFalse("raw img markup must not reach the text renderer", plainText(blocks).contains("<img"))
    }

    @Test
    fun `adjacent multiline images stay in one paragraph`() {
        val bio = """
            <img width='96%'
            src='https://media1.tenor.com/m/line/line-divider.webp'> <img width='8%'
            src='https://media1.tenor.com/m/lightning/lightning.webp'>
        """.trimIndent()

        val paragraph = NovaMarkdown.parse(bio).single() as NovaBlock.Paragraph
        val images = paragraph.inlines.filterIsInstance<NovaInline.Image>()

        assertEquals(2, images.size)
        assertEquals(listOf("96%", "8%"), images.map { it.width })
        assertFalse(plainText(listOf(paragraph)).contains("<img"))
    }

    @Test
    fun `linked centered and mixed markdown image bio keeps every image`() {
        val bio = """
            <center>
            <a href='https://example.com/full'>
            <img width='78%'
            src='https://capsule-render.vercel.app/api?type=waving&color=gradient&height=110&section=header'>
            </a>
            </center>

            Some **formatted** profile text.

            <img width='82%'
            src='https://readme-typing-svg.demolab.com?lines=Welcome&font=Roboto'>
        """.trimIndent()

        val blocks = NovaMarkdown.parse(bio)
        val images = imagesIn(blocks)

        assertEquals(2, images.size)
        assertEquals(listOf("78%", "82%"), images.map { it.width })
        assertTrue(blocks.any { it is NovaBlock.Paragraph && plainText(listOf(it)).contains("formatted") })
        assertTrue(blocks.none { it is NovaBlock.Code })
        assertFalse(plainText(blocks).contains("<img"))
    }

    @Test
    fun `a greater-than inside a quoted alt attribute does not truncate the tag`() {
        val image = NovaMarkdown.parse(
            "<img alt='a > b' width='8%' src='https://media1.tenor.com/m/lightning.webp'>"
        ).single() as NovaBlock.Image

        assertEquals("https://media1.tenor.com/m/lightning.webp", image.url)
        assertEquals("a > b", image.alt)
        assertEquals("8%", image.width)
    }

    @Test
    fun `a blank line inside a multiline img tag still parses as one image`() {
        val image = NovaMarkdown.parse(
            "<img width='96%'\n\nsrc='https://media1.tenor.com/m/line/line-divider.webp'>"
        ).single() as NovaBlock.Image

        assertEquals("https://media1.tenor.com/m/line/line-divider.webp", image.url)
        assertEquals("96%", image.width)
    }

    @Test
    fun `fenced code keeps its image markup literal`() {
        val code = NovaMarkdown.parse(
            "```\n<img width='96%'\nsrc='https://media1.tenor.com/line.webp'>\n```"
        ).single() as NovaBlock.Code

        assertTrue(code.code.contains("\n"))
        assertTrue(code.code.contains("<img"))
    }

    @Test
    fun `markdown GIFs work standalone inline and without an extension`() {
        val gifUrl = "https://media1.tenor.com/m/party/tenor.gif"
        val standalone = NovaMarkdown.parse("![party]($gifUrl)").single() as NovaBlock.Image
        assertEquals(gifUrl, standalone.url)
        assertEquals("party", standalone.alt)

        val inline = NovaMarkdown.parse("before ![party]($gifUrl) after")
            .single() as NovaBlock.Paragraph
        val inlineImage = inline.inlines.filterIsInstance<NovaInline.Image>().single()
        assertEquals(gifUrl, inlineImage.url)
        assertEquals("party", inlineImage.alt)

        val extensionless = NovaMarkdown.parse("![party](https://media.tenor.com/abc123)")
            .single() as NovaBlock.Image
        assertEquals("https://media.tenor.com/abc123", extensionless.url)

        val document = novaDisplayDocument(
            markdown = "![party]($gifUrl)",
            html = "<p><img width='50%' src='$gifUrl' alt='party'></p>"
        )
        assertTrue(document.key.startsWith("html:"))
        val htmlImage = imagesIn(document.blocks).single()
        assertEquals(gifUrl, htmlImage.url)
        assertEquals("50%", htmlImage.width)
    }

    @Test
    fun `http bio images are upgraded to https like AniList`() {
        val gif = "http://i.imgur.com/sV7z1WL.gif"
        val upgraded = "https://i.imgur.com/sV7z1WL.gif"

        val standalone = NovaMarkdown.parse("![party]($gif)").single() as NovaBlock.Image
        assertEquals(upgraded, standalone.url)

        val sized = NovaMarkdown.parse("img100%($gif)").single() as NovaBlock.Image
        assertEquals(upgraded, sized.url)

        val inline = (NovaMarkdown.parse("look img220($gif) here").single() as NovaBlock.Paragraph)
            .inlines.filterIsInstance<NovaInline.Image>().single()
        assertEquals(upgraded, inline.url)

        val inlineMarkdown = NovaMarkdown.parse("before ![party]($gif) after")
            .single() as NovaBlock.Paragraph
        val markdownImage = inlineMarkdown.inlines.filterIsInstance<NovaInline.Image>().single()
        assertEquals(upgraded, markdownImage.url)

        val htmlTag = NovaMarkdown.parse("<img width='50%' src='$gif'>").single() as NovaBlock.Image
        assertEquals(upgraded, htmlTag.url)

        val published = NovaHtml.parse("<p><img src='$gif'></p>")
            .filterIsInstance<NovaBlock.Image>().single()
        assertEquals(upgraded, published.url)

        val data = "data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=="
        assertEquals(data, (NovaMarkdown.parse("![x]($data)").single() as NovaBlock.Image).url)
    }

    @Test
    fun `published HTML with multiline single quoted images is the display source`() {
        val markdown = """
            <img width='96%'
            src='https://media1.tenor.com/m/line/line-divider.webp'>
            fallback text
        """.trimIndent()
        val html = """
            <p><img width='96%'
            src='https://media1.tenor.com/m/line/line-divider.webp'> <img width='8%' src='https://media1.tenor.com/m/lightning/lightning.webp'></p>
            <p>Some <strong>formatted</strong> profile text.</p>
        """.trimIndent()

        val document = novaDisplayDocument(markdown = markdown, html = html)
        val images = imagesIn(document.blocks)

        assertTrue("converted HTML must win over Markdown", document.key.startsWith("html:"))
        assertEquals(2, images.size)
        assertEquals(listOf("96%", "8%"), images.map { it.width })
        assertTrue(document.blocks.none { it is NovaBlock.Code })
        assertTrue(document.blocks.any { it is NovaBlock.Paragraph })
        assertFalse(plainText(document.blocks).contains("fallback"))
    }

    @Test
    fun `escaped html img tags render as images not literal text`() {
        val blocks = NovaHtml.parse(
            "&lt;img width='96%' src='https://media1.tenor.com/m/line/line-divider.webp'&gt;"
        )
        val images = imagesIn(blocks)

        assertEquals(1, images.size)
        assertEquals("https://media1.tenor.com/m/line/line-divider.webp", images.single().url)
        assertEquals("96%", images.single().width)
        assertFalse("escaped img markup must not reach the text renderer", plainText(blocks).contains("<img"))
    }

    @Test
    fun `double escaped html img tags render as images`() {
        val blocks = NovaHtml.parse(
            "&amp;lt;img width='8%' src='https://media1.tenor.com/m/lightning/lightning.webp'&amp;gt;"
        )
        val images = imagesIn(blocks)

        assertEquals(1, images.size)
        assertEquals("https://media1.tenor.com/m/lightning/lightning.webp", images.single().url)
        assertEquals("8%", images.single().width)
    }

    @Test
    fun `HTML parser keeps multiline single quoted image sizing`() {
        val blocks = NovaHtml.parse(
            "<p><img width='82%'\nsrc='https://readme-typing-svg.demolab.com?lines=Hi'></p>"
        )
        val image = blocks.filterIsInstance<NovaBlock.Image>().single()

        assertEquals("https://readme-typing-svg.demolab.com?lines=Hi", image.url)
        assertEquals("82%", image.width)
    }

    // ---- SVG URL, MIME and content detection --------------------------------

    @Test
    fun `svg url detection covers extensions query format and dynamic hosts`() {
        assertTrue(isNovaSvgUrl("https://cdn.example/card.svg"))
        assertTrue(isNovaSvgUrl("https://cdn.example/card.SVG?width=600"))
        assertTrue(isNovaSvgUrl("https://cdn.example/image?width=600&format=svg"))
        assertTrue(isNovaSvgUrl("https://capsule-render.vercel.app/api?type=waving"))
        assertTrue(isNovaSvgUrl("https://readme-typing-svg.demolab.com?lines=Hello"))
        assertFalse("extensionless unknown hosts are not assumed to be SVG",
            isNovaSvgUrl("https://cdn.example/image/123"))
        assertFalse(isNovaSvgUrl("https://cdn.example/photo.png"))
        assertEquals(
            com.anisequel.ui.components.novamarkdown.NovaImageSourceKind.Probe,
            novaImageSourceKind("https://cdn.example/image/123")
        )
    }

    @Test
    fun `content type normalization handles parameters and case`() {
        assertEquals("image/svg+xml", normalizeNovaContentType("image/svg+xml; charset=utf-8"))
        assertEquals("image/svg+xml", normalizeNovaContentType(" IMAGE/SVG+XML ; charset=UTF-8"))
        assertTrue(isNovaSvgContentType("image/svg+xml; charset=utf-8"))
        assertFalse(isNovaSvgContentType("image/png"))
        assertNull(normalizeNovaContentType("  "))
    }

    @Test
    fun `svg document detection distinguishes svg from raster and html`() {
        assertTrue(novaSvgLooksLikeDocument("<?xml version='1.0'?><svg viewBox='0 0 10 5'></svg>".toByteArray()))
        assertTrue(novaSvgLooksLikeDocument("\uFEFF<svg></svg>".toByteArray()))
        assertFalse(novaSvgLooksLikeDocument(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47)))
        assertFalse(novaSvgLooksLikeDocument("<html><body><svg></svg></body></html>".toByteArray()))
    }

    private fun client(
        status: Int = 200,
        contentType: String?,
        body: ByteArray,
        requests: AtomicInteger? = null,
        fail: Boolean = false
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            requests?.incrementAndGet()
            if (fail) throw IOException("offline")
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(status)
                .message(if (status == 200) "OK" else "Error")
                .apply { contentType?.let { header("Content-Type", it) } }
                .body(body.toResponseBody(contentType?.toMediaTypeOrNull()))
                .build()
        }
        .build()

    private val svgBody = """
        <svg xmlns="http://www.w3.org/2000/svg" width="600" height="200" viewBox="0 0 600 200">
          <text>Hello</text>
        </svg>
    """.trimIndent().toByteArray()

    @Test
    fun `extensionless endpoint served with svg mime is recognized and fetched once`() = runBlocking {
        val calls = AtomicInteger()
        val url = "https://probe.example/card-mime"
        val http = client(contentType = "image/svg+xml; charset=utf-8", body = svgBody, requests = calls)

        val first = loadNovaImage(url, http)
        val second = loadNovaImage(url, http)

        assertTrue(first is NovaImageLoadResult.Svg)
        assertTrue(second is NovaImageLoadResult.Svg)
        assertEquals("the cached SVG bytes must be reused", 1, calls.get())
        assertEquals(3f, (first as NovaImageLoadResult.Svg).asset.aspectRatio, 0.001f)
    }

    @Test
    fun `svg body without reliable content type is detected by content`() = runBlocking {
        val calls = AtomicInteger()
        val url = "https://probe.example/card-octet"
        val http = client(contentType = "application/octet-stream", body = svgBody, requests = calls)

        val result = loadNovaImage(url, http)

        assertTrue(result is NovaImageLoadResult.Svg)
        assertEquals(1, calls.get())
        assertNotNull(loadNovaSvg(url, http))
    }

    @Test
    fun `extensionless png stays a raster and reuses its probed bytes`() = runBlocking {
        val calls = AtomicInteger()
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val url = "https://probe.example/raster-no-extension"
        val http = client(contentType = "image/png", body = png, requests = calls)

        val result = loadNovaImage(url, http)

        assertTrue(result is NovaImageLoadResult.Raster)
        val raster = result as NovaImageLoadResult.Raster
        assertNotNull(raster.bytes)
        assertEquals("image/png", raster.mimeType)
        assertNull(decodeNovaSvgAsset(png, "image/png"))
        assertTrue(loadNovaSvg(url, http) == null)
        assertEquals("probe bytes are cached instead of requesting again", 1, calls.get())
    }

    @Test
    fun `extensionless octet-stream png is not mistaken for svg`() = runBlocking {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x00, 0x01)
        val url = "https://probe.example/raster-octet"
        val result = loadNovaImage(url, client(contentType = null, body = png))

        assertTrue(result is NovaImageLoadResult.Raster)
        assertNull(decodeNovaSvgAsset(png, null))
    }

    @Test
    fun `gif and webp urls stay on the animated raster pipeline`() {
        listOf(
            "https://media1.tenor.com/m/line/line-divider.webp",
            "https://media1.tenor.com/m/lightning/lightning.gif"
        ).forEach { url ->
            assertEquals(
                "animated artwork must not be probed or treated as SVG",
                com.anisequel.ui.components.novamarkdown.NovaImageSourceKind.Raster,
                novaImageSourceKind(url)
            )
            assertFalse(isNovaSvgUrl(url))
        }
    }

    @Test
    fun `extensionless gif and animated webp probe results keep their bytes for Coil`() = runBlocking {
        val gif = "GIF89a".toByteArray() + byteArrayOf(0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x3b)
        val gifUrl = "https://probe.example/animated-gif"
        val gifCalls = AtomicInteger()
        val gifResult = loadNovaImage(
            gifUrl,
            client(contentType = "image/gif", body = gif, requests = gifCalls)
        )

        assertTrue(gifResult is NovaImageLoadResult.Raster)
        val raster = gifResult as NovaImageLoadResult.Raster
        assertEquals("image/gif", raster.mimeType)
        assertTrue("the probed GIF bytes must reach Coil unchanged", raster.bytes!!.contentEquals(gif))
        assertNull("a GIF must never be decoded as SVG", decodeNovaSvgAsset(gif, null))
        assertEquals("the cached GIF bytes are reused", 1, gifCalls.get())

        val webp = "RIFF".toByteArray() + ByteArray(4) + "WEBPVP8 ".toByteArray() + ByteArray(4)
        val webpUrl = "https://probe.example/animated-webp"
        val webpResult = loadNovaImage(
            webpUrl,
            client(contentType = "image/webp", body = webp)
        )

        assertTrue(webpResult is NovaImageLoadResult.Raster)
        assertEquals("image/webp", (webpResult as NovaImageLoadResult.Raster).mimeType)
        assertTrue(webpResult.bytes!!.contentEquals(webp))
    }

    @Test
    fun `base64 gif data uris survive html parsing and decode to bytes for coil`() {
        val gif = "GIF89a".toByteArray() + byteArrayOf(0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x3b)
        val encoded = java.util.Base64.getEncoder().encodeToString(gif)
        val dataUri = "data:image/gif;base64,$encoded"

        val htmlImage = imagesIn(
            NovaHtml.parse("<p><img src='$dataUri' alt='party'></p>")
        ).single()
        assertEquals(dataUri, htmlImage.url)
        assertEquals("party", htmlImage.alt)

        val markdownImage = NovaMarkdown.parseInlines("![party]($dataUri)")
            .filterIsInstance<NovaInline.Image>().single()
        assertEquals(dataUri, markdownImage.url)

        assertTrue(
            "a base64 GIF must reach Coil as bytes, not as an unfetchable data: string",
            novaDataUriBytes(dataUri)!!.contentEquals(gif)
        )
        assertNull(novaDataUriBytes("https://media1.tenor.com/m/party/tenor.gif"))
        assertNull(novaDataUriBytes("data:image/gif;base64,not base64!"))
    }

    @Test
    fun `extensionless gif without a content type is not mistaken for svg`() = runBlocking {
        val gif = "GIF89a".toByteArray() + byteArrayOf(0x01, 0x00, 0x3b)
        val result = loadNovaImage(
            "https://probe.example/gif-no-mime",
            client(contentType = null, body = gif)
        )

        assertTrue(result is NovaImageLoadResult.Raster)
        assertTrue("the animated bytes are still handed to Coil", (result as NovaImageLoadResult.Raster).bytes!!.contentEquals(gif))
    }

    @Test
    fun `failed svg response is not cached as an image`() = runBlocking {
        val calls = AtomicInteger()
        val url = "https://probe.example/fails"
        val http = client(status = 500, contentType = "image/svg+xml", body = ByteArray(0), requests = calls)

        val first = loadNovaImage(url, http)
        val second = loadNovaImage(url, http)

        assertTrue(first is NovaImageLoadResult.Failed)
        assertTrue(second is NovaImageLoadResult.Failed)
        assertEquals("failures are retried, not cached as valid SVG", 2, calls.get())
    }

    @Test
    fun `network failure is reported as failed and never cached`() = runBlocking {
        val calls = AtomicInteger()
        val url = "https://probe.example/offline"
        val http = client(contentType = null, body = ByteArray(0), requests = calls, fail = true)

        assertTrue(loadNovaImage(url, http) is NovaImageLoadResult.Failed)
        assertTrue(loadNovaImage(url, http) is NovaImageLoadResult.Failed)
        assertEquals(2, calls.get())
    }

    @Test
    fun `oversized and malformed svg responses fail without poisoning caches`() = runBlocking {
        val calls = AtomicInteger()
        val oversizedUrl = "https://probe.example/oversized"
        val oversized = ByteArray((MAX_SVG_BYTES + 1).toInt()) { 'x'.code.toByte() }
        val oversizedResult = loadNovaImage(
            oversizedUrl,
            client(contentType = "image/svg+xml", body = oversized, requests = calls)
        )
        assertTrue(oversizedResult is NovaImageLoadResult.Failed)

        val malformedUrl = "https://probe.example/malformed"
        val malformed = loadNovaImage(
            malformedUrl,
            client(contentType = "image/svg+xml", body = "<svg><text>no close".toByteArray())
        )
        assertTrue(malformed is NovaImageLoadResult.Failed)
        assertEquals(1, calls.get())
    }

    @Test
    fun `unsafe svg markup is sanitized before it becomes an asset`() = runBlocking {
        val unsafe = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10" onload="bad()">
              <script>bad()</script>
              <a href="javascript:bad()"><text>safe</text></a>
              <foreignObject><iframe src="x"></iframe></foreignObject>
            </svg>
        """.trimIndent().toByteArray()
        val url = "https://probe.example/unsafe"
        val result = loadNovaImage(url, client(contentType = "image/svg+xml", body = unsafe))

        assertTrue(result is NovaImageLoadResult.Svg)
        val markup = (result as NovaImageLoadResult.Svg).asset.markup
        assertTrue(markup.contains("safe"))
        assertFalse(markup.contains("script", ignoreCase = true))
        assertFalse(markup.contains("onload", ignoreCase = true))
        assertFalse(markup.contains("javascript:", ignoreCase = true))
        assertFalse(markup.contains("foreignObject", ignoreCase = true))
    }

    @Test
    fun `concurrent loads of one svg url share a single request`() = runBlocking {
        val calls = AtomicInteger()
        val url = "https://probe.example/concurrent"
        val http = client(contentType = "image/svg+xml", body = svgBody, requests = calls)

        val results = (1..4).map { async { loadNovaImage(url, http) } }.awaitAll()

        assertTrue(results.all { it is NovaImageLoadResult.Svg })
        assertEquals(1, calls.get())
    }
}
