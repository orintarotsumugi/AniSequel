package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaAlign
import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaHtml
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.novaDisplayBlocks
import com.anisequel.ui.components.novamarkdown.novaPlainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AniList's published HTML (`about(asHtml: true)`) into the Nova document.
 *
 * Written against shapes taken from live profiles (DarKCroX #358, Kaero),
 * because those are the shapes that broke: a centred `#358` heading that
 * the Markdown reader struck through, and 17px SVG decorations that have
 * to stay *inside* the paragraph they punctuate. The display-source
 * choice is pinned here too: AniList sometimes wraps unconverted Markdown
 * in `<center>` instead of converting it, and that shape must draw from
 * the Markdown representation.
 */
class NovaHtmlParserTest {

    /** The document's characters, for contains/not-contains assertions. */
    private fun List<NovaBlock>.documentText(): String = buildString {
        fun walk(blocks: List<NovaBlock>) {
            for (block in blocks) {
                when (block) {
                    is NovaBlock.Paragraph -> append(block.inlines.novaPlainText())
                    is NovaBlock.Heading -> append(block.inlines.novaPlainText())
                    is NovaBlock.Subtext -> append(block.inlines.novaPlainText())
                    is NovaBlock.BulletList -> block.items.forEach { walk(it.blocks) }
                    is NovaBlock.Quote -> walk(block.blocks)
                    is NovaBlock.Spoiler -> walk(block.blocks)
                    is NovaBlock.Table -> (block.headers + block.rows.flatten())
                        .forEach { append(it.inlines.novaPlainText()) }
                    else -> Unit
                }
            }
        }
        walk(this@documentText)
    }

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

    // ---- alignment -----------------------------------------------------------

    @Test
    fun `a centred heading stays a centred heading`() {
        // DarKCroX's opening line, malformed trailing anchor and all.
        val blocks = NovaHtml.parse(
            """<center><h1><a href ="https://anilist.co/user/358/">#358<a></h1></center>"""
        )
        val heading = blocks.filterIsInstance<NovaBlock.Heading>().single()
        assertEquals(1, heading.level)
        assertEquals(NovaAlign.Center, heading.align)
        assertTrue(heading.inlines.novaPlainText().contains("#358"))
    }

    @Test
    fun `align attributes and text-align stamp the block`() {
        val right = NovaHtml.parse("""<p align="right">last updated</p>""")
            .filterIsInstance<NovaBlock.Paragraph>().single()
        assertEquals(NovaAlign.End, right.align)

        val styled = NovaHtml.parse("""<p style="text-align:center">middle</p>""")
            .filterIsInstance<NovaBlock.Paragraph>().single()
        assertEquals(NovaAlign.Center, styled.align)
    }

    @Test
    fun `a centred banner is one centred image block at its asked size`() {
        val blocks = NovaHtml.parse(
            """<center><img src="https://i.imgur.com/KkFgSlh.gif" width=500px></center>"""
        )
        val image = blocks.filterIsInstance<NovaBlock.Image>().single()
        assertEquals(NovaAlign.Center, image.align)
        assertEquals("500", image.width)
    }

    // ---- images ---------------------------------------------------------------

    @Test
    fun `a small sized image inside running text stays inline at that size`() {
        // The decoration case: lifting this to a block image would put each
        // 17px glyph on its own line and rebuild the paragraph around it.
        val blocks = NovaHtml.parse(
            """<p><img src="https://example.com/1.svg" width="17"> Waifu: <strong>Inori</strong></p>"""
        )
        assertTrue(blocks.none { it is NovaBlock.Image })
        val paragraph = blocks.filterIsInstance<NovaBlock.Paragraph>().single()
        val image = paragraph.inlines.filterIsInstance<NovaInline.Image>().single()
        assertEquals("17", image.width)
        assertTrue(paragraph.inlines.novaPlainText().contains("Waifu"))
    }

    @Test
    fun `a lone linked image lifts to an image block carrying its target`() {
        val blocks = NovaHtml.parse(
            """<p><a href="https://example.com/full.png"><img src="https://example.com/thumb.png" width="220"></a></p>"""
        )
        val image = blocks.filterIsInstance<NovaBlock.Image>().single()
        assertEquals("https://example.com/thumb.png", image.url)
        assertEquals("https://example.com/full.png", image.targetUrl)
        assertEquals("220", image.width)
    }

    // ---- anchors ---------------------------------------------------------------

    @Test
    fun `an anchor with no href is accent text, not a dead link`() {
        val blocks = NovaHtml.parse("""<p><strong><a>Yuzuriha Inori</a></strong></p>""")
        val accents = allInlines(blocks).filterIsInstance<NovaInline.Accent>()
        assertEquals(1, accents.size)
        assertTrue(accents.single().children.novaPlainText().contains("Yuzuriha Inori"))
        assertTrue(allInlines(blocks).filterIsInstance<NovaInline.Link>().isEmpty())
    }

    @Test
    fun `an entity anchor becomes a media link`() {
        // Alone in its paragraph it lifts to a preview card block - the
        // hall-of-fame card a bio centres - so the id lives on the block.
        val lone = NovaHtml.parse(
            """<p><a href="https://anilist.co/anime/16498/Frieren/">Frieren</a></p>"""
        )
        val preview = lone.filterIsInstance<NovaBlock.Preview>().single()
        assertEquals("16498", preview.id)
        assertEquals("ANIME", preview.type)

        // Inside a sentence it stays a media link inline.
        val inline = NovaHtml.parse(
            """<p>Watch <a href="https://anilist.co/anime/16498/Frieren/">Frieren</a> now.</p>"""
        )
        val media = allInlines(inline).filterIsInstance<NovaInline.MediaLink>()
        assertEquals(1, media.size)
        assertEquals("16498", media.single().id)
    }

    @Test
    fun `an unsafe href unwraps to its text`() {
        val blocks = NovaHtml.parse("""<p><a href="javascript:alert(1)">click</a></p>""")
        assertTrue(
            allInlines(blocks).filterIsInstance<NovaInline.Link>()
                .none { it.url.startsWith("javascript") }
        )
        assertTrue(blocks.documentText().contains("click"))
    }

    // ---- blocks -----------------------------------------------------------------

    @Test
    fun `spoiler divs, lists, quotes and rules convert`() {
        val blocks = NovaHtml.parse(
            """
            <div rel="spoiler"><p>secret</p></div>
            <ul><li>one</li><li>two</li></ul>
            <blockquote><p>quoted</p></blockquote>
            <hr>
            """.trimIndent()
        )
        val spoiler = blocks.filterIsInstance<NovaBlock.Spoiler>().single()
        assertTrue(spoiler.blocks.documentText().contains("secret"))
        val list = blocks.filterIsInstance<NovaBlock.BulletList>().single()
        assertEquals(2, list.items.size)
        assertTrue(
            blocks.filterIsInstance<NovaBlock.Quote>().single().blocks.documentText()
                .contains("quoted")
        )
        assertEquals(1, blocks.count { it is NovaBlock.Rule })
    }

    @Test
    fun `scripts are dropped with their subtree`() {
        val blocks = NovaHtml.parse(
            """<p>before</p><script>alert(1)</script><p>after</p>"""
        )
        val text = blocks.documentText()
        assertTrue(text.contains("before"))
        assertTrue(text.contains("after"))
        assertFalse(text.contains("alert"))
    }

    @Test
    fun `table cell alignment comes from the cell`() {
        val blocks = NovaHtml.parse(
            """
            <table>
              <tr><th>A</th><th>B</th></tr>
              <tr><td align="right">1</td><td>2</td></tr>
            </table>
            """.trimIndent()
        )
        val table = blocks.filterIsInstance<NovaBlock.Table>().single()
        assertEquals(2, table.headers.size)
        assertEquals(NovaAlign.End, table.rows.single()[0].align)
        assertEquals(NovaAlign.Start, table.rows.single()[1].align)
    }

    @Test
    fun `table cells inherit the table alignment`() {
        val blocks = NovaHtml.parse(
            """
            <center>
              <table>
                <tr><th>A</th><th>B</th></tr>
                <tr><td>1</td><td align="right">2</td></tr>
              </table>
            </center>
            """.trimIndent()
        )
        val table = blocks.filterIsInstance<NovaBlock.Table>().single()
        assertEquals(NovaAlign.Center, table.align)
        assertTrue(table.headers.all { it.align == NovaAlign.Center })
        assertEquals(NovaAlign.Center, table.rows.single()[0].align)
        assertEquals(NovaAlign.End, table.rows.single()[1].align)
    }

    @Test
    fun `dantotsu align center wrapper stamps its blocks`() {
        val heading = NovaHtml.parse("""<align center><h1>Title</h1></align>""")
            .filterIsInstance<NovaBlock.Heading>()
            .single()
        assertEquals(NovaAlign.Center, heading.align)

        val banner = NovaHtml.parse(
            """<align center><img src="https://i.imgur.com/KkFgSlh.gif" width=500px></align>"""
        ).filterIsInstance<NovaBlock.Image>().single()
        assertEquals(NovaAlign.Center, banner.align)
    }

    // ---- the display-source choice ----------------------------------------------

    @Test
    fun `converted html is the display source`() {
        val html = """<center><h1><a href="https://anilist.co/user/358/">#358</a></h1></center>"""
        // A Markdown twin that would draw a *different* (start-aligned,
        // differently worded) heading, so the assertions can tell which
        // representation actually produced the blocks.
        val blocks = novaDisplayBlocks(markdown = "# FromMarkdown", html = html)
        val heading = blocks.filterIsInstance<NovaBlock.Heading>().single()
        assertEquals(NovaAlign.Center, heading.align)
        assertTrue(heading.inlines.novaPlainText().contains("#358"))
    }

    @Test
    fun `html still speaking markdown falls back to the markdown`() {
        // Kaero's live shape: `<center>` around untouched block Markdown.
        // Drawing this through the HTML converter prints the `#` and the
        // `[label](url)` literally; the Markdown fence renders it.
        val markdown = "~~~\n# Hey, I'm Kaero!\n\n[TV List](https://simkl.com/1/tv/)\n~~~"
        val html = """
            <center>
            # Hey, I'm Kaero!

            [TV List](https://simkl.com/1/tv/)
            </center>
        """.trimIndent()
        val blocks = novaDisplayBlocks(markdown = markdown, html = html)
        val heading = blocks.filterIsInstance<NovaBlock.Heading>().single()
        assertEquals("Hey, I'm Kaero!", heading.inlines.novaPlainText().trim())
        assertEquals(NovaAlign.Center, heading.align)
        assertFalse(blocks.documentText().contains("](https://"))
    }

    @Test
    fun `without html the markdown draws, and without either nothing does`() {
        val fromMarkdown = novaDisplayBlocks(markdown = "# Title", html = null)
        assertEquals(
            "Title",
            fromMarkdown.filterIsInstance<NovaBlock.Heading>().single()
                .inlines.novaPlainText().trim()
        )
        assertTrue(novaDisplayBlocks(markdown = null, html = null).isEmpty())
        assertTrue(novaDisplayBlocks(markdown = "", html = " ").isEmpty())
    }

    @Test
    fun `blank and garbage html never throw`() {
        assertTrue(NovaHtml.parse("").isEmpty())
        assertTrue(NovaHtml.parse("   ").isEmpty())
        // Unclosed everything: jsoup repairs it into *some* document, and
        // the contract is only that this returns (possibly with blocks)
        // instead of taking the profile screen down.
        NovaHtml.parse("<div><p><strong><a href=https://x>oops")
    }
}
