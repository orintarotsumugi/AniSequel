package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaHtml
import com.anisequel.ui.components.novamarkdown.NovaImageLoadResult
import com.anisequel.ui.components.novamarkdown.NovaImageSourceKind
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.decodeNovaSvgAsset
import com.anisequel.ui.components.novamarkdown.isNovaSvgUrl
import com.anisequel.ui.components.novamarkdown.loadNovaImage
import com.anisequel.ui.components.novamarkdown.novaImageSourceKind
import com.anisequel.ui.components.novamarkdown.novaPlainText
import com.anisequel.ui.components.novamarkdown.novaSvgAspect
import com.anisequel.ui.components.novamarkdown.sanitizeNovaSvg
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Edge cases found while re-reading the profile-bio and SVG pipeline. */
class NovaMarkdownEdgeCaseTest {

    @Test
    fun `quoted greater-than does not break block containers`() {
        val pre = NovaMarkdown.parse("<pre title='a > b'>x</pre>").single()
        assertTrue(pre is NovaBlock.Code)
        assertEquals("x", (pre as NovaBlock.Code).code)

        val quote = NovaMarkdown.parse("<blockquote title='a > b'>q</blockquote>").single()
        assertTrue(quote is NovaBlock.Quote)

        val center = NovaMarkdown.parse("<center title='a > b'>c</center>").single()
        assertTrue(center is NovaBlock.Paragraph)
        assertEquals(com.anisequel.ui.components.novamarkdown.NovaAlign.Center, center.align)

        val aligned = NovaMarkdown.parse("<p align='center' title='a > b'>p</p>").single()
        assertTrue(aligned is NovaBlock.Paragraph)
        assertEquals(com.anisequel.ui.components.novamarkdown.NovaAlign.Center, aligned.align)

        val escape = NovaMarkdown.parse("<escape title='a > b'>literal</escape>").single()
        assertTrue(escape is NovaBlock.Paragraph)
        assertTrue((escape as NovaBlock.Paragraph).inlines.novaPlainText().contains("literal"))
    }

    @Test
    fun `quoted greater-than does not break spoilers or lists`() {
        val spoiler = NovaMarkdown.parse(
            "<div class='markdown-spoiler' data-label='a > b'>secret</div>"
        ).single()
        assertTrue(spoiler is NovaBlock.Spoiler)

        val list = NovaMarkdown.parse("<ul><li title='a > b'>item</li></ul>").single()
        assertTrue(list is NovaBlock.BulletList)
        assertEquals(1, (list as NovaBlock.BulletList).items.size)

        val inline = NovaMarkdown.parse(
            "before <span class='markdown-spoiler' data-label='a > b'>hidden</span> after"
        ).single() as NovaBlock.Paragraph
        assertTrue(inline.inlines.any { it is NovaInline.Spoiler })
    }

    @Test
    fun `quoted greater-than does not break anchors`() {
        val paragraph = NovaMarkdown.parse(
            "<a href='https://example.com' title='a > b'>click</a>"
        ).single() as NovaBlock.Paragraph
        val link = paragraph.inlines.filterIsInstance<NovaInline.Link>().single()
        assertEquals("https://example.com", link.url)
        assertEquals("click", link.children.novaPlainText())
    }

    @Test
    fun `escaped entities across lines stay literal prose`() {
        val paragraph = NovaMarkdown.parse("&lt;b\n&gt;").single() as NovaBlock.Paragraph
        val text = paragraph.inlines.novaPlainText()
        assertTrue(text.contains("<b"))
        assertTrue(text.contains(">"))
        assertFalse(text.contains("<b>"))
    }

    @Test
    fun `standalone data uri images are block images`() {
        val gif = "data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=="
        val markdown = NovaMarkdown.parse("![party]($gif)").single()
        assertTrue(markdown is NovaBlock.Image)
        assertEquals(gif, (markdown as NovaBlock.Image).url)

        val sized = NovaMarkdown.parse("img50%($gif)").single()
        assertTrue(sized is NovaBlock.Image)
        assertEquals("50%", (sized as NovaBlock.Image).width)
    }

    @Test
    fun `query string extensions do not misclassify image sources`() {
        assertFalse(isNovaSvgUrl("https://cdn.example/image/123?file=foo.svg"))
        assertEquals(
            NovaImageSourceKind.Probe,
            novaImageSourceKind("https://cdn.example/image/123?file=foo.svg")
        )
        assertEquals(
            NovaImageSourceKind.Probe,
            novaImageSourceKind("https://cdn.example/image/123?file=foo.png")
        )
        assertTrue(isNovaSvgUrl("https://cdn.example/card.svg?width=600"))
    }

    @Test
    fun `svg aspect ignores stroke width and data viewbox`() {
        assertEquals(
            2f,
            novaSvgAspect("<svg stroke-width=\"10\" data-viewBox=\"0 0 10 10\"></svg>")
        )
        assertEquals(
            3f,
            novaSvgAspect("<svg viewBox=\"0 0 600 200\"></svg>")
        )
    }

    @Test
    fun `svg sanitizer removes unclosed active content and slash event handlers`() {
        val sanitized = sanitizeNovaSvg(
            "<svg/onload=\"bad()\"><script>bad()<foreignObject><iframe src='x'></iframe></svg>"
        )
        assertTrue(sanitized != null)
        assertFalse(sanitized!!.contains("onload", ignoreCase = true))
        assertFalse(sanitized.contains("script", ignoreCase = true))
        assertFalse(sanitized.contains("foreignObject", ignoreCase = true))
    }

    @Test
    fun `mislabelled svg content still reaches the svg renderer`() = runBlocking {
        val svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 5'></svg>".toByteArray()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Content-Type", "image/png")
                    .body(svg.toResponseBody("image/png".toMediaTypeOrNull()))
                    .build()
            }
            .build()
        val result = loadNovaImage("https://probe.example/mislabelled-svg", client)
        assertTrue(result is NovaImageLoadResult.Svg)
        assertNull(decodeNovaSvgAsset(svg, "image/png"))
    }

    @Test
    fun `html parser drops head and title content`() {
        val blocks = NovaHtml.parse("<head><title>secret</title></head><p>visible</p>")
        val text = blocks.filterIsInstance<NovaBlock.Paragraph>()
            .joinToString(" ") { it.inlines.novaPlainText() }
        assertTrue(text.contains("visible"))
        assertFalse(text.contains("secret"))
    }
}
