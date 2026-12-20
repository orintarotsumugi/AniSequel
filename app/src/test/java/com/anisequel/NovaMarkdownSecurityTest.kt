package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaHtml
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.novaDisplayBlocks
import com.anisequel.ui.components.novamarkdown.novaDisplayDocument
import com.anisequel.ui.components.novamarkdown.novaPlainText
import com.anisequel.ui.components.novamarkdown.novaYouTubeId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Security and display-selection pins for the NovaMarkdown audit.
 *
 * The raw Markdown parser and the HTML converter both read untrusted public
 * bios, and the two paths used to disagree about URL safety: an HTML
 * `javascript:` link was already refused while the same URL in Markdown was a
 * live link, image or video card. The tests below pin that both paths share one
 * scheme gate, and that "HTML still containing Markdown" fallback recognises
 * every construct without tripping on literal code.
 */
class NovaMarkdownSecurityTest {

    private fun allInlines(blocks: List<NovaBlock>): List<NovaInline> {
        val out = mutableListOf<NovaInline>()
        fun walkInlines(inlines: List<NovaInline>) {
            for (inline in inlines) {
                out += inline
                val children = when (inline) {
                    is NovaInline.Bold -> inline.children
                    is NovaInline.Italic -> inline.children
                    is NovaInline.BoldItalic -> inline.children
                    is NovaInline.Underline -> inline.children
                    is NovaInline.Strike -> inline.children
                    is NovaInline.Mono -> inline.children
                    is NovaInline.Accent -> inline.children
                    is NovaInline.Link -> inline.children
                    is NovaInline.Spoiler -> inline.children
                    else -> emptyList()
                }
                walkInlines(children)
            }
        }
        fun walk(blocks: List<NovaBlock>) {
            for (block in blocks) {
                when (block) {
                    is NovaBlock.Paragraph -> walkInlines(block.inlines)
                    is NovaBlock.Heading -> walkInlines(block.inlines)
                    is NovaBlock.Subtext -> walkInlines(block.inlines)
                    is NovaBlock.BulletList -> block.items.forEach { walk(it.blocks) }
                    is NovaBlock.Quote -> walk(block.blocks)
                    is NovaBlock.Spoiler -> walk(block.blocks)
                    is NovaBlock.Table -> (block.headers + block.rows.flatten())
                        .forEach { walkInlines(it.inlines) }
                    else -> Unit
                }
            }
        }
        walk(blocks)
        return out
    }

    // ---- URL safety: raw Markdown ---------------------------------------------

    @Test
    fun `unsafe markdown links unwrap to their label`() {
        listOf(
            "javascript:alert(1)",
            "data:text/html;base64,AAAA",
            "vbscript:msgbox(1)",
            "file:///etc/passwd",
            "mailto:someone@example.com"
        ).forEach { unsafe ->
            val blocks = NovaMarkdown.parse("[click]($unsafe)")
            val paragraph = blocks.single() as NovaBlock.Paragraph

            assertTrue("the label must stay readable", paragraph.inlines.novaPlainText().contains("click"))
            assertTrue(
                "no unsafe link may reach the renderer for $unsafe",
                allInlines(blocks).filterIsInstance<NovaInline.Link>().isEmpty()
            )
        }
    }

    @Test
    fun `unsafe markdown image and angle-anchor urls are refused`() {
        val image = NovaMarkdown.parse("![alt](javascript:alert(1))")
        assertTrue(allInlines(image).none { it is NovaInline.Image })
        assertTrue(image.single().let { (it as NovaBlock.Paragraph).inlines.novaPlainText() }.contains("alt"))

        val htmlImage = NovaMarkdown.parse("""<img src="javascript:alert(1)" alt="x">""")
        assertTrue(allInlines(htmlImage).none { it is NovaInline.Image })

        val anchor = NovaMarkdown.parse("""<a href="javascript:alert(1)">click</a>""")
        assertTrue(
            allInlines(anchor).filterIsInstance<NovaInline.Link>()
                .none { it.url.startsWith("javascript", ignoreCase = true) }
        )
        assertTrue(anchor.single().let { it as NovaBlock.Paragraph }.inlines.novaPlainText().contains("click"))
    }

    @Test
    fun `unsafe video shorthands and spoofed youtube hosts are not embeds`() {
        val unsafeSources = listOf(
            "youtube(javascript:alert(1))",
            "youtube(https://evil.example/watch?v=abc1234)",
            "webm(javascript:alert(1))",
            "https://evil.example/youtube.com/watch?v=abc1234",
            "https://youtube.com.evil.example/watch?v=abc1234"
        )
        unsafeSources.forEach { source ->
            assertTrue(
                "'$source' must not become a video card",
                NovaMarkdown.parse(source).none { it is NovaBlock.Video }
            )
        }
        assertNull(
            "a youtube id is only read from a real youtube host",
            novaYouTubeId("https://evil.example/youtube.com/watch?v=abc1234")
        )
        assertTrue(
            "a real youtube address still parses",
            NovaMarkdown.parse("https://youtu.be/abc1234").single() is NovaBlock.Video
        )
    }

    @Test
    fun `raster data images are allowed and svg data images are refused`() {
        val raster = NovaMarkdown.parseInlines("![a](data:image/png;base64,AAAA)")
        assertEquals("data:image/png;base64,AAAA", raster.filterIsInstance<NovaInline.Image>().single().url)

        val svg = NovaMarkdown.parseInlines("![a](data:image/svg+xml;base64,AAAA)")
        assertTrue(svg.none { it is NovaInline.Image })
    }

    @Test
    fun `a bare data image line becomes a block image and svg is still refused`() {
        val gif = "data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=="
        val parsed = NovaMarkdown.parse(gif).single()
        assertEquals(NovaBlock.Image(url = gif), parsed)

        val apng = "data:image/apng;base64,AAAA"
        assertEquals(
            "APNG data URIs are raster and renderable",
            NovaBlock.Image(url = apng),
            NovaMarkdown.parse(apng).single()
        )

        val svg = "data:image/svg+xml;base64,AAAA"
        assertTrue(
            "an SVG data URI must not become a block image",
            NovaMarkdown.parse(svg).none { it is NovaBlock.Image }
        )
    }

    // ---- URL safety and spoilers: HTML -----------------------------------------

    @Test
    fun `unsafe html media urls are dropped and spoofed youtube iframes are not embeds`() {
        assertTrue(
            allInlines(NovaHtml.parse("""<p><img src="javascript:alert(1)" alt="x"></p>"""))
                .none { it is NovaInline.Image }
        )
        assertTrue(
            allInlines(NovaHtml.parse("""<p><img src="data:image/svg+xml;base64,AAAA" alt="x"></p>"""))
                .none { it is NovaInline.Image }
        )
        assertTrue(
            allInlines(NovaHtml.parse("""<p><a href="data:text/html;base64,AAAA">click</a></p>"""))
                .none { it is NovaInline.Link }
        )
        assertTrue(NovaHtml.parse("""<iframe src="https://evil.example/youtube.com/embed/abc1234"></iframe>""").isEmpty())
        assertTrue(NovaHtml.parse("""<div class="youtube" data-video-id="abc()"></div>""").isEmpty())

        val validDiv = NovaHtml.parse("""<div class="youtube" data-video-id="abc1234"></div>""")
            .single() as NovaBlock.Video
        assertEquals("https://www.youtube.com/watch?v=abc1234", validDiv.url)

        val validFrame = NovaHtml.parse(
            """<iframe src="https://www.youtube.com/embed/abc1234"></iframe>"""
        ).single() as NovaBlock.Video
        assertEquals("abc1234", novaYouTubeId(validFrame.url))
    }

    @Test
    fun `legacy youtube div ids and urls become embeds`() {
        val rawId = NovaHtml.parse(
            """<div class="youtube" id="abc1234"></div>"""
        ).single() as NovaBlock.Video
        assertEquals("abc1234", novaYouTubeId(rawId.url))

        val url = NovaHtml.parse(
            """<div class="youtube" id="https://youtu.be/xyz9876"></div>"""
        ).single() as NovaBlock.Video
        assertEquals("xyz9876", novaYouTubeId(url.url))

        assertTrue(
            NovaHtml.parse(
                """<div class="youtube" id="javascript:alert(1)"></div>"""
            ).isEmpty()
        )
    }

    @Test
    fun `raw spoiler markers in html become spoilers with labels`() {
        val block = NovaHtml.parse(
            """<p>before ~!{Hint}secret!~ after</p>"""
        ).single() as NovaBlock.Paragraph
        val spoiler = block.inlines.filterIsInstance<NovaInline.Spoiler>().single()
        assertEquals("Hint", spoiler.label)
        assertEquals("secret", spoiler.text)
        assertTrue(block.inlines.novaPlainText().contains("before"))
        assertTrue(block.inlines.novaPlainText().contains("after"))

        val code = NovaHtml.parse(
            """<p><code>~!literal!~</code></p>"""
        ).single() as NovaBlock.Paragraph
        assertTrue(code.inlines.none { it is NovaInline.Spoiler })
        assertTrue(code.inlines.novaPlainText().contains("~!literal!~"))
    }

    @Test
    fun `html spoilers are recognised by class and keep their label`() {
        val block = NovaHtml.parse(
            """<div class="markdown-spoiler" data-label="Ending"><p>secret</p></div>"""
        ).filterIsInstance<NovaBlock.Spoiler>().single()
        assertEquals("Ending", block.label)
        assertTrue(block.blocks.single().let { (it as NovaBlock.Paragraph).inlines.novaPlainText().contains("secret") })

        val inline = NovaHtml.parse(
            """<p>before <span class="markdown_spoiler" data-label="Hint">hidden</span> after</p>"""
        ).single() as NovaBlock.Paragraph
        val spoiler = inline.inlines.filterIsInstance<NovaInline.Spoiler>().single()
        assertEquals("Hint", spoiler.label)
        assertTrue(inline.inlines.novaPlainText().contains("hidden"))
    }

    @Test
    fun `an html entity anchor holding text and a picture keeps the picture`() {
        val blocks = NovaHtml.parse(
            """<p><a href="https://anilist.co/anime/1">Watch <img src="https://x/a.png" alt="poster"></a></p>"""
        )
        val paragraph = blocks.single() as NovaBlock.Paragraph
        val link = paragraph.inlines.filterIsInstance<NovaInline.Link>().single()
        assertTrue(link.children.any { it is NovaInline.Image })
    }

    // ---- display source selection ----------------------------------------------

    @Test
    fun `markdown residue in converted html falls back to the markdown`() {
        val heading = novaDisplayBlocks(markdown = "# Heading", html = "<p># Heading</p>")
        assertTrue("heading residue must select the Markdown parser", heading.single() is NovaBlock.Heading)

        val bold = novaDisplayBlocks(markdown = "**bold**", html = "<p>**bold**</p>")
        assertTrue(
            "bold residue must select the Markdown parser",
            (bold.single() as NovaBlock.Paragraph).inlines.any { it is NovaInline.Bold }
        )
        val strike = novaDisplayBlocks(markdown = "~~strike~~", html = "<p>~~strike~~</p>")
        assertTrue(
            "strike residue must select the Markdown parser",
            (strike.single() as NovaBlock.Paragraph).inlines.any { it is NovaInline.Strike }
        )
        val italic = novaDisplayBlocks(markdown = "*italic*", html = "<p>*italic*</p>")
        assertTrue(
            "emphasis residue must select the Markdown parser",
            (italic.single() as NovaBlock.Paragraph).inlines.any { it is NovaInline.Italic }
        )
        val image = novaDisplayBlocks(
            markdown = "~~~\nimg220(https://x/a.png)\n~~~",
            html = "<p>~~~img220(https://x/a.png)~~~</p>"
        )
        assertTrue("fence and sized image residue must select the Markdown parser", image.single() is NovaBlock.Image)
        val video = novaDisplayBlocks(markdown = "youtube(abc1234)", html = "<p>youtube(abc1234)</p>")
        assertTrue("video shorthand residue must select the Markdown parser", video.single() is NovaBlock.Video)
        // Raw spoiler markers used to be left to the Markdown fallback; the HTML
        // converter now turns them into inline spoilers itself, so the HTML
        // document stays selected and keeps its own layout and links.
        val spoiler = novaDisplayBlocks(markdown = "~!secret!~", html = "<p>~!secret!~</p>")
        val spoilerParagraph = spoiler.single() as NovaBlock.Paragraph
        assertTrue(
            "raw spoilers in HTML must become an inline spoiler without fallback",
            spoilerParagraph.inlines.single() is NovaInline.Spoiler
        )
    }

    @Test
    fun `literal code in html is not mistaken for markdown residue`() {
        val inlineCode = novaDisplayBlocks(
            markdown = "# Markdown should not win",
            html = "<p><code># code</code></p>"
        )
        assertTrue("code text is literal, so the HTML is valid", inlineCode.none { it is NovaBlock.Heading })
        assertTrue(
            "the HTML code token stays",
            allInlines(inlineCode).any { it is NovaInline.Mono }
        )

        val blockCode = novaDisplayBlocks(
            markdown = "# Markdown should not win",
            html = "<pre># code\nyoutube(abc1234)</pre>"
        )
        val code = blockCode.single() as NovaBlock.Code
        assertTrue(code.code.contains("# code"))
    }

    @Test
    fun `ordinary prose containing markers is not markdown residue`() {
        val html = "<p>2*3*4 and my__var__name and img(see) are prose</p>"
        val blocks = novaDisplayBlocks(markdown = "# Markdown should not win", html = html)
        val paragraph = blocks.single() as NovaBlock.Paragraph
        assertEquals(
            "valid HTML must not be replaced just because its prose contains punctuation",
            "2*3*4 and my__var__name and img(see) are prose",
            paragraph.inlines.novaPlainText()
        )
    }

    @Test
    fun `display document identity follows the representation actually chosen`() {
        val html = novaDisplayDocument(markdown = "**m**", html = "<p>converted</p>")
        assertTrue(html.key.startsWith("html:"))
        assertEquals("converted", (html.blocks.single() as NovaBlock.Paragraph).inlines.novaPlainText())

        val fallback = novaDisplayDocument(markdown = "**m**", html = "<p>**m**</p>")
        assertTrue(fallback.key.startsWith("md:"))
        assertTrue((fallback.blocks.single() as NovaBlock.Paragraph).inlines.any { it is NovaInline.Bold })
    }
}
