package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaAlign
import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.containsNovaImage
import com.anisequel.ui.components.novamarkdown.nestedInlines
import com.anisequel.ui.components.novamarkdown.novaCommentImageMaxHeightDp
import com.anisequel.ui.components.novamarkdown.novaImageDecodeDp
import com.anisequel.ui.components.novamarkdown.normalizeNovaImageHeight
import com.anisequel.ui.components.novamarkdown.normalizeNovaImageWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The images a profile bio carries, and the size the author gave each one.
 *
 * ## The three failures this pins
 *
 * A bio is the one piece of AniList content that is *about* its pictures: a banner
 * strip, a GIF between two headings, a spoilered reveal. Three separate defects made
 * the app the worst place to read them, and none of the three shows up as an error -
 * the bio renders, just wrong.
 *
 *  1. **The size was thrown away.** AniList's API returns a sized image as HTML -
 *     `<img width='100%' src='…'>` - and the parser read `src` and `alt` only. Every
 *     sized image therefore fell to the renderer's size-less default, so a bio built
 *     from a 100% banner and two 220px strips drew three full-column slabs.
 *  2. **An image inside formatting was not an image.** `**![banner](x.gif)**` is what
 *     a bold heading line of a bio produces, and the token tree puts the image one
 *     level below the emphasis run. The question "does this paragraph hold a bitmap"
 *     only looked at top-level tokens and at links, so it answered *no*, the paragraph
 *     took its clamped-`Text` branch, and the reader saw the alt text as a link.
 *  3. **An image in a block could be collapsed away.** The about card refuses to
 *     collapse a bio that carries an image - a clamped paragraph cannot hold a bitmap,
 *     so collapsing one deletes the thing the bio was written around - but the check
 *     walked only the top-level blocks. A banner inside a `~~~` centred span, a
 *     `~!…!~` spoiler or a quoted comment lives in a *child* list, so those bios were
 *     collapsed and the picture landed below the clip.
 *
 * All three are parser and predicate questions, which is why this is a JVM test:
 * there is no Android SDK in this environment, and "the banner is the width the author
 * asked for" is a fact about the AST, not about pixels.
 */
class BioImageLoadingTest {

    // region the size the author gave

    @Test
    fun `an HTML image keeps the width the API wrote`() {
        val image = NovaMarkdown.parse(
            "<img width='220' src='https://s4.anilist.co/file/a.jpg' alt='card'>"
        ).single() as NovaBlock.Image

        assertEquals("https://s4.anilist.co/file/a.jpg", image.url)
        assertEquals("card", image.alt)
        assertEquals("220", image.width)
    }

    @Test
    fun `a centred HTML banner keeps its percent`() {
        // The multi-line form the API uses for a profile banner. Losing `100%` is what
        // made a full-bleed banner arrive at whatever the size-less default is.
        val image = NovaMarkdown.parse(
            """
            <center>
            <img width="100%" src="https://s4.anilist.co/file/card.svg">
            </center>
            """.trimIndent()
        ).single() as NovaBlock.Image

        assertEquals("100%", image.width)
        assertEquals(NovaAlign.Center, image.align)
    }

    @Test
    fun `a banner written on one line keeps its size inside the sentence`() {
        // `<center>` and `</center>` flanking the tag on the *same* line is not the
        // block form above, so the image arrives through the single-line centre
        // branch. The size still has to survive, because block and inline images are
        // drawn through the same width rule and a lost size here is the same
        // full-column slab.
        val image = NovaMarkdown.parse(
            "<center><img width='100%' src='https://s4.anilist.co/file/card.jpg'></center>"
        ).single() as NovaBlock.Image

        assertEquals("100%", image.width)
        assertEquals(NovaAlign.Center, image.align)
    }

    @Test
    fun `a sized image between two words keeps its size too`() {
        val paragraph = NovaMarkdown.parse(
            "Look <img width=220px src='https://x/a.gif'> here"
        ).single() as NovaBlock.Paragraph
        val image = paragraph.inlines.images().single()

        // `px` is the browser's spelling and this app's sizes are dp numbers, so the
        // unit is stripped rather than carried into a clamp that cannot read it.
        assertEquals("220", image.width)
        assertEquals("https://x/a.gif", image.url)
    }

    @Test
    fun `each image in one bio keeps its own size`() {
        val bio = """
            img100%(https://x/banner.jpg)

            Look ![strip](https://x/a.gif) and <img width='220' src='https://x/b.jpg'>

            img220(https://x/c.gif)
        """.trimIndent()
        val widths = imagesIn(NovaMarkdown.parse(bio)).map { it.width }

        // The block banner at 100%, then the two in the sentence - the markdown image
        // with no size asked for, which is the file's own size, and the HTML one at
        // 220 - then the trailing strip. Four images, four answers.
        assertEquals(listOf("100%", null, "220", "220"), widths)
    }

    @Test
    fun `an HTML image keeps the height the API wrote`() {
        val image = NovaMarkdown.parse(
            "<img width='50px' height='60px' src='https://x/icon.png'>"
        ).single() as NovaBlock.Image

        assertEquals("50", image.width)
        assertEquals("60", image.height)
    }

    @Test
    fun `an image style supplies both dimensions`() {
        val image = NovaMarkdown.parse(
            "<img src='https://x/icon.png' style='width: 50px; height: 60px'>"
        ).single() as NovaBlock.Image

        assertEquals("50", image.width)
        assertEquals("60", image.height)
    }

    @Test
    fun `an unreadable attribute falls back to the inline style`() {
        val image = NovaMarkdown.parse(
            "<img width='auto' style='width: 50px; height: 60px' src='https://x/icon.png'>"
        ).single() as NovaBlock.Image

        // `width="auto"` is not a size. Taking the attribute's raw value and
        // stopping there threw away a perfectly good `width: 50px` in the style.
        assertEquals("50", image.width)
        assertEquals("60", image.height)
    }

    @Test
    fun `important and spaced units are still sizes`() {
        val image = NovaMarkdown.parse(
            "<img src='https://x/icon.png' style='width: 50px !important; height: 60px'>"
        ).single() as NovaBlock.Image

        assertEquals("50", image.width)
        assertEquals("60", image.height)
        assertEquals("50%", normalizeNovaImageWidth("50 %"))
    }

    @Test
    fun `every image gets a decode budget from the container it is drawn in`() {
        // A 100% banner used to be decoded at the source resolution because only
        // plain-number widths were passed to Coil, and then at the *screen's*
        // width - so the same picture inside a sheet or a spoiler decoded for a
        // column wider than the one it was drawn in. The budget is now the
        // measured container, for percentages and size-less images too: Coil
        // downsamples to it but never upscales past the source, so a small
        // file still arrives at its own size while a huge one is decoded once,
        // at drawing width. The third argument is that measured width.
        assertEquals(360 to null, novaImageDecodeDp("100%", null, 360))
        assertEquals(90 to 60, novaImageDecodeDp("25%", "60", 360))
        assertEquals(220 to 60, novaImageDecodeDp("220", "60", 360))
        assertEquals(360 to null, novaImageDecodeDp("2300", null, 360))
        assertEquals(360 to null, novaImageDecodeDp(null, null, 360))
        // A narrow container narrows every budget with it.
        assertEquals(200 to null, novaImageDecodeDp("100%", null, 200))
        assertEquals(50 to null, novaImageDecodeDp("25%", null, 200))
        assertEquals(200 to null, novaImageDecodeDp("220", null, 200))
        assertEquals(200 to null, novaImageDecodeDp(null, null, 200))
    }

    @Test
    fun `comment images cap at forty percent screen height or 220dp`() {
        assertEquals(220, novaCommentImageMaxHeightDp(1000))
        assertEquals(220, novaCommentImageMaxHeightDp(800))
        assertEquals(180, novaCommentImageMaxHeightDp(450))
        assertEquals(160, novaCommentImageMaxHeightDp(400))
        assertEquals("a broken screen height still has a safe cap", 220, novaCommentImageMaxHeightDp(0))
    }

    @Test
    fun `a comment height cap constrains the decode budget too`() {
        assertEquals(360 to 220, novaImageDecodeDp(null, null, 360, maxHeightDp = 220))
        assertEquals(220 to 220, novaImageDecodeDp("220", "500", 360, maxHeightDp = 220))
        assertEquals(360 to 120, novaImageDecodeDp(null, "120", 360, maxHeightDp = 220))
        assertEquals("no cap leaves the existing budget untouched", 360 to null, novaImageDecodeDp(null, null, 360))
    }

    @Test
    fun `a width inside the image URL is not the image's size`() {
        // Query strings carry `width=` too, and an attribute search that takes the
        // first match in the tag reads the CDN's parameter as the author's size.
        val image = NovaMarkdown.parse(
            "<img src='https://s4.anilist.co/file/a.jpg?width=100' width='220'>"
        ).single() as NovaBlock.Image

        assertEquals("220", image.width)
        assertEquals("https://s4.anilist.co/file/a.jpg?width=100", image.url)
    }

    @Test
    fun `a width that is not a size falls back to no size`() {
        // `auto`, zero, negative and nonsense all mean "the author did not mean a
        // number here", and the renderer's size-less branch is what the site does with
        // them. Clamping `0` to `1` would draw a line of nothing and call it a picture.
        assertNull(normalizeNovaImageWidth("auto"))
        assertNull(normalizeNovaImageWidth("0"))
        assertNull(normalizeNovaImageWidth("-5"))
        assertNull(normalizeNovaImageWidth("wide"))
        assertNull(normalizeNovaImageWidth(null))
        assertNull(normalizeNovaImageWidth("   "))
        assertEquals("220", normalizeNovaImageWidth(" 220 "))
        assertEquals("220", normalizeNovaImageWidth("220PX"))
        assertEquals("50%", normalizeNovaImageWidth("50%"))

        assertEquals("60", normalizeNovaImageHeight("60px"))
        assertNull("a percentage height has no column to resolve against", normalizeNovaImageHeight("50%"))
        assertNull(normalizeNovaImageHeight("0"))
    }

    // endregion
    // region an image inside formatting is still an image

    @Test
    fun `a GIF inside a bold run is an embedded image`() {
        // The shape a bio's bold heading line produces. Answering false here is what
        // made the paragraph print the alt text instead of the animation.
        val nodes = NovaMarkdown.parse("**![banner](https://x/a.gif)**")

        assertTrue(nodes.containsNovaImage())
        val paragraph = nodes.single() as NovaBlock.Paragraph
        assertTrue(paragraph.inlines.containsNovaImage())
        val bold = paragraph.inlines.single() as NovaInline.Bold
        assertTrue(
            "the image is one level down, inside the run",
            bold.children.any { it is NovaInline.Image }
        )
    }

    @Test
    fun `a GIF inside an italic run, a strike, a link label or beside words is an embedded image`() {
        listOf(
            "_![a](https://x/a.gif)_",
            "~~![a](https://x/a.gif)~~",
            "[![cover](https://x/a.gif)](https://anilist.co/anime/1)",
            "**![a](https://x/a.gif)** and words"
        ).forEach { bio ->
            val nodes = NovaMarkdown.parse(bio)

            assertTrue("'$bio' carries a bitmap at some depth", nodes.containsNovaImage())
        }
    }

    @Test
    fun `text without an image is still text`() {
        val nodes = NovaMarkdown.parse("**just words**, and [a link](https://x)")

        assertFalse(nodes.containsNovaImage())
    }

    // endregion
    // region an image in a block is not a top-level paragraph

    @Test
    fun `an image in a centred span, a spoiler or a quote is found by the document walk`() {
        listOf(
            "~~~\nimg220(https://x/a.gif)\n~~~",
            "~!img(https://x/a.gif)!~",
            "> ![quoted](https://x/a.gif)",
            "~~~![span](https://x/a.gif)~~~"
        ).forEach { bio ->
            val nodes = NovaMarkdown.parse(bio)

            assertTrue(
                "'$bio' hides its image in a child list, not in a top-level paragraph",
                nodes.containsNovaImage()
            )
        }
    }

    @Test
    fun `a preview card or a clip line is not a bitmap the bio has to show whole`() {
        // The walk answers "is there a bitmap". A media card is a link whose poster
        // arrives later through the cover loader, and a clip is a tap-through row -
        // neither is a `Text` that cannot hold a picture, and reporting them would drop
        // the "Show more" from a long hall-of-fame bio for no reason.
        assertFalse(
            NovaMarkdown.parse("https://anilist.co/anime/128893").containsNovaImage()
        )
        assertFalse(NovaMarkdown.parse("youtube(abc1234)").containsNovaImage())
    }

    // endregion

    /**
     * Every image in the document - block or inline - in reading order.
     *
     * A bio mixes the two: a banner on its own line and a GIF between two words. The
     * size has to survive down both paths, so this walks both. Writing the walk here
     * rather than reusing the production one is the point: if the two disagree about
     * where an image can hide, [containsNovaImage] is wrong too, and a second walk
     * is what notices.
     */
    private fun imagesIn(nodes: List<NovaBlock>): List<NovaInline.Image> {
        val out = mutableListOf<NovaInline.Image>()
        nodes.forEach { node ->
            when (node) {
                // A block image is normalised into the inline shape here, so one list
                // holds both kinds and the sizes can be compared across them.
                is NovaBlock.Image ->
                    out += NovaInline.Image(node.url, node.alt, node.width, node.height)

                is NovaBlock.Paragraph -> out += node.inlines.images()
                is NovaBlock.Heading -> out += node.inlines.images()
                is NovaBlock.Quote -> out += imagesIn(node.blocks)
                is NovaBlock.Spoiler -> out += imagesIn(node.blocks)
                is NovaBlock.BulletList -> node.items.forEach { out += imagesIn(it.blocks) }
                is NovaBlock.Table -> {
                    node.headers.forEach { out += it.inlines.images() }
                    node.rows.forEach { row -> row.forEach { out += it.inlines.images() } }
                }

                else -> Unit
            }
        }
        return out
    }

    /** The images in a token list, at any nesting depth, in order. */
    private fun List<NovaInline>.images(): List<NovaInline.Image> =
        flatMap { token ->
            when (token) {
                is NovaInline.Image -> listOf(token)
                else -> token.nestedInlines().images()
            }
        }
}
