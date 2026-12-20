package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaAlign
import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaHtml
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.novaPlainText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression pins for the AniList-flavoured Markdown audit.
 *
 * Each test names the failure it exists for. The failures here were found by
 * running the dialect's own examples through the parser and comparing the
 * document against what the author wrote - most of them are lost text, which
 * no crash report ever shows.
 */
class NovaMarkdownAuditTest {

    // ---- text after a container close -----------------------------------------
    // A container that ends mid-line used to consume the rest of the line:
    // the words after the close token were simply gone.

    @Test
    fun `prose after a same-line legacy spoiler close survives`() {
        val blocks = NovaMarkdown.parse("~!secret!~ and more")

        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is NovaBlock.Spoiler)
        assertEquals(
            "and more",
            (blocks[1] as NovaBlock.Paragraph).inlines.novaPlainText().trim()
        )
    }

    @Test
    fun `a legacy spoiler body that starts with an exclamation mark is still a block`() {
        val spoiler = NovaMarkdown.parse("~!!hello!~").single() as NovaBlock.Spoiler

        assertEquals("!hello", spoiler.blocks.single().let {
            (it as NovaBlock.Paragraph).inlines.novaPlainText()
        })
    }

    @Test
    fun `an empty spoiler template stays literal text`() {
        val block = NovaMarkdown.parse("~!!~").single() as NovaBlock.Paragraph

        assertEquals("~!!~", block.inlines.novaPlainText())
    }

    @Test
    fun `prose after a multi-line legacy spoiler close survives`() {
        val blocks = NovaMarkdown.parse("~!one\ntwo!~ tail")

        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is NovaBlock.Spoiler)
        assertEquals(
            "tail",
            (blocks[1] as NovaBlock.Paragraph).inlines.novaPlainText().trim()
        )
    }

    @Test
    fun `prose after a same-line div spoiler close survives`() {
        val blocks = NovaMarkdown.parse(
            "<div class=\"markdown-spoiler\">hidden</div> after"
        )

        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is NovaBlock.Spoiler)
        assertEquals(
            "after",
            (blocks[1] as NovaBlock.Paragraph).inlines.novaPlainText().trim()
        )
    }

    @Test
    fun `prose after an align close survives and is not aligned by it`() {
        val blocks = NovaMarkdown.parse("<p align=\"center\">mid</p> tail")

        assertEquals(2, blocks.size)
        assertEquals(NovaAlign.Center, blocks[0].align)
        val tail = blocks[1] as NovaBlock.Paragraph
        assertEquals(NovaAlign.Start, tail.align)
        assertEquals("tail", tail.inlines.novaPlainText().trim())
    }

    @Test
    fun `prose after a blockquote close survives`() {
        val blocks = NovaMarkdown.parse("<blockquote>quoted</blockquote> after")

        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is NovaBlock.Quote)
        assertEquals(
            "after",
            (blocks[1] as NovaBlock.Paragraph).inlines.novaPlainText().trim()
        )
    }

    @Test
    fun `prose after a centre close keeps the outer alignment`() {
        // The centre ends at its close tag; the old reader parsed the tail
        // as centred too, so the sentence after a centred line drifted.
        val blocks = NovaMarkdown.parse("<center>mid</center> tail")

        assertEquals(2, blocks.size)
        assertEquals(NovaAlign.Center, blocks[0].align)
        assertEquals(NovaAlign.Start, blocks[1].align)
    }

    @Test
    fun `prose after a tilde centre close survives`() {
        val blocks = NovaMarkdown.parse("~~~\nmid\n~~~ tail")

        assertEquals(2, blocks.size)
        assertEquals(NovaAlign.Center, blocks[0].align)
        assertEquals(
            "tail",
            (blocks[1] as NovaBlock.Paragraph).inlines.novaPlainText().trim()
        )
    }

    // ---- alignment inheritance -------------------------------------------------

    @Test
    fun `an explicit align inside a centre overrides the centre`() {
        // Nearest declaration wins. Stamping the parent's alignment over
        // every child made this right-aligned line centred.
        val blocks = NovaMarkdown.parse("<center><p align=\"right\">x</p></center>")

        assertEquals(NovaAlign.End, blocks.single().align)
    }

    @Test
    fun `an explicit left align inside a centre overrides the centre`() {
        // The old second alignment pass only skipped non-Start blocks, so
        // `align="left"` (Start) was re-stamped as Center by its parent.
        val blocks = NovaMarkdown.parse("<center><p align=\"left\">x</p></center>")

        assertEquals(NovaAlign.Start, blocks.single().align)
    }

    @Test
    fun `a centred section still centres everything inside it`() {
        val blocks = NovaMarkdown.parse("~~~\n# Title\n\n![a](https://x/a.png)\n~~~")

        assertTrue(blocks.all { it.align == NovaAlign.Center })
    }

    // ---- angle brackets in prose ------------------------------------------------

    @Test
    fun `a heart emoticon is text, not a tag that eats the sentence`() {
        val text = NovaMarkdown.parseInlines("i <3 you >_<").novaPlainText()

        assertEquals("i <3 you >_<", text)
    }

    @Test
    fun `a comparison keeps both sides`() {
        val text = NovaMarkdown.parseInlines("1 < 2 and 3 > 2").novaPlainText()

        assertEquals("1 < 2 and 3 > 2", text)
    }

    // ---- entities: decoded once, and inert -------------------------------------

    @Test
    fun `a double-encoded entity stays encoded`() {
        // Block normalisation decodes `&amp;` to `&`; inline parsing used to
        // normalise again and decode the result, turning `&amp;lt;` into a
        // live `<`.
        val paragraph = NovaMarkdown.parse("AT&amp;lt;B").single() as NovaBlock.Paragraph

        assertEquals("AT&lt;B", paragraph.inlines.novaPlainText())
        assertEquals("&lt;", NovaMarkdown.parseInlines("&amp;lt;").novaPlainText())
    }

    @Test
    fun `decoded angle brackets never become formatting`() {
        val inlines = NovaMarkdown.parseInlines("&lt;b&gt;bold&lt;/b&gt;")

        assertEquals("<b>bold</b>", inlines.novaPlainText())
        assertTrue(inlines.none { it is NovaInline.Bold })
    }

    @Test
    fun `entities inside a code fence display as the characters they mean`() {
        val code = NovaMarkdown.parse("```\n&lt;b&gt;\n```").single() as NovaBlock.Code

        assertEquals("<b>", code.code)
    }

    @Test
    fun `a decoded backslash is text and does not escape the next marker`() {
        // `&#92;` is an entity, not an escape character: it shows as a
        // backslash and the `*` after it still opens emphasis, which is
        // what AniList does with the same source. Decoding it to a bare
        // `\` instead made the scanner eat the asterisk as escaped text.
        val inlines = NovaMarkdown.parseInlines("&#92;*italic*")

        assertEquals("\\italic", inlines.novaPlainText())
        assertTrue(inlines.any { it is NovaInline.Italic })
    }

    // ---- linked images -----------------------------------------------------------

    @Test
    fun `an entity anchor wrapping only a picture keeps the picture`() {
        val link = NovaMarkdown.parseInlines(
            "<a href=\"https://anilist.co/anime/1\"><img src=\"https://x/a.png\" alt=\"cover\"></a>"
        ).single() as NovaInline.Link

        assertEquals("https://anilist.co/anime/1", link.url)
        assertTrue(link.children.single() is NovaInline.Image)
    }

    @Test
    fun `a lone linked picture in html lifts to an image block with its target`() {
        val blocks = NovaHtml.parse(
            "<p><a href=\"https://anilist.co/anime/1\"><img src=\"https://x/a.png\"></a></p>"
        )

        val image = blocks.single() as NovaBlock.Image
        assertEquals("https://x/a.png", image.url)
        assertEquals("https://anilist.co/anime/1", image.targetUrl)
    }

    // ---- tables and bare urls -----------------------------------------------------

    @Test
    fun `a table with single-hyphen separators is a table`() {
        val table = NovaMarkdown.parse(
            "| A | B |\n|-|-|\n| 1 | 2 |"
        ).single() as NovaBlock.Table

        assertEquals(listOf("A", "B"), table.headers.map { it.inlines.novaPlainText() })
        assertEquals("1", table.rows.single()[0].inlines.novaPlainText())
    }

    @Test
    fun `a quoted bare url does not swallow the closing quote`() {
        val link = NovaMarkdown.parseInlines("'https://example.com/a'")
            .filterIsInstance<NovaInline.Link>()
            .single()

        assertEquals("https://example.com/a", link.url)
    }

    // ---- second re-read: dividers, entities, relative addresses -------------------
    // A divider made by repeating one marker is the decoration bios are
    // spammed with. The regex that recognised it recursed once per marker
    // in Java's matcher, so a few thousand asterisks overflowed the stack
    // and took the profile screen with it. The hand scanner has no depth.

    @Test
    fun `divider spellings are rules and mixed markers are not`() {
        for (source in listOf("***", "* * *", "___", "_ _ _ _", "- - -")) {
            assertTrue(
                "$source should be a rule",
                NovaMarkdown.parse(source).single() is NovaBlock.Rule
            )
        }
        for (source in listOf("*-*", "**", "*a*")) {
            assertTrue(
                "$source should not be a rule",
                NovaMarkdown.parse(source).single() !is NovaBlock.Rule
            )
        }
    }

    @Test
    fun `a divider of four thousand markers parses without overflowing`() {
        val blocks = NovaMarkdown.parse("*".repeat(4000))

        assertTrue(blocks.single() is NovaBlock.Rule)
    }

    @Test
    fun `an uppercase hex entity decodes`() {
        assertEquals("AB", NovaMarkdown.parseInlines("A&#X42;").novaPlainText())
    }

    // A root-relative address resolves against AniList, as on the site.
    // Left bare it matched no entity (no card) and opened nothing (relative
    // URL handed to the browser intent).

    @Test
    fun `a root-relative entity link becomes a card with an absolute url`() {
        val link = NovaMarkdown.parseInlines("[x](/anime/1)")
            .filterIsInstance<NovaInline.MediaLink>()
            .single()

        assertEquals("https://anilist.co/anime/1", link.url)
    }

    @Test
    fun `a root-relative user link and image gain the AniList host`() {
        val user = NovaMarkdown.parseInlines("[x](/user/Rin)")
            .filterIsInstance<NovaInline.Link>()
            .single()
        val image = NovaMarkdown.parseInlines("![a](/x.png)")
            .filterIsInstance<NovaInline.Image>()
            .single()

        assertEquals("https://anilist.co/user/Rin", user.url)
        assertEquals("https://anilist.co/x.png", image.url)
    }

    @Test
    fun `an escaped bracket in alt text shows the bracket, not the escape`() {
        val image = NovaMarkdown.parseInlines("![a \\] b](https://x/i.png)")
            .filterIsInstance<NovaInline.Image>()
            .single()

        assertEquals("a ] b", image.alt)
    }

    @Test
    fun `an unclosed escape keeps the rest of the run literal`() {
        val inlines = NovaMarkdown.parseInlines("<escape>raw **not bold?**")

        assertEquals("raw **not bold?**", inlines.novaPlainText())
        assertTrue(inlines.none { it is NovaInline.Bold })
    }
}
