package com.anisequel

import com.anisequel.ui.components.novamarkdown.NovaAlign
import com.anisequel.ui.components.novamarkdown.NovaBlock
import com.anisequel.ui.components.novamarkdown.NovaInline
import com.anisequel.ui.components.novamarkdown.NovaMarkdown
import com.anisequel.ui.components.novamarkdown.containsNovaImage
import com.anisequel.ui.components.novamarkdown.novaPlainText
import com.anisequel.ui.components.novamarkdown.novaYouTubeId
import com.anisequel.ui.components.novamarkdown.novaYouTubeThumbnail
import com.anisequel.ui.components.novamarkdown.isNovaSvgUrl
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The media half of NovaMarkdown: the four ways AniList writes a picture, the
 * two embed shorthands, and the preview cards that replace bare entity links.
 */
class NovaMarkdownMediaTest {

    // ---- images ---------------------------------------------------------------

    @Test
    fun `a standalone markdown image is a block image`() {
        val image = NovaMarkdown.parse("![cover](https://x/a.png)").single() as NovaBlock.Image

        assertEquals("https://x/a.png", image.url)
        assertEquals("cover", image.alt)
        assertNull(image.width)
    }

    @Test
    fun `Dantotsu style uploaded image and gif markdown parse as images`() {
        val photo = NovaMarkdown.parse("![image](https://i.ibb.co/x/a.png)")
            .single() as NovaBlock.Image
        val gif = NovaMarkdown.parse("![gif](https://files.catbox.moe/9k2p1f.gif)")
            .single() as NovaBlock.Image

        assertEquals("image", photo.alt)
        assertEquals("https://i.ibb.co/x/a.png", photo.url)
        assertEquals("gif", gif.alt)
        assertEquals("https://files.catbox.moe/9k2p1f.gif", gif.url)
        val spoilered = NovaMarkdown.parse("~!![image](https://i.ibb.co/x/a.png)!~")
            .single() as NovaBlock.Spoiler
        assertTrue(spoilered.blocks.containsNovaImage())
    }

    @Test
    fun `an anilist sized image keeps its width`() {
        val fixed = NovaMarkdown.parse("img220(https://x/a.png)").single() as NovaBlock.Image
        val percent = NovaMarkdown.parse("img100%(https://x/a.png)").single() as NovaBlock.Image

        assertEquals("220", fixed.width)
        assertEquals("100%", percent.width)
    }

    @Test
    fun `a linked image keeps the picture and the target`() {
        val image = NovaMarkdown
            .parse("[img(https://x/a.png)](https://anilist.co/anime/1)")
            .single() as NovaBlock.Image

        assertEquals("https://x/a.png", image.url)
        assertEquals("https://anilist.co/anime/1", image.targetUrl)
    }

    @Test
    fun `a bare image url is an image embed`() {
        assertTrue(NovaMarkdown.parse("https://x/a.gif").single() is NovaBlock.Image)
        assertTrue(NovaMarkdown.parse("(https://x/a.webp)").single() is NovaBlock.Image)
    }

    @Test
    fun `svg paths and format query URLs use the dynamic renderer`() {
        assertTrue(isNovaSvgUrl("https://cdn.example/card.svg"))
        assertTrue(isNovaSvgUrl("https://cdn.example/card.SVG?width=600"))
        assertTrue(isNovaSvgUrl("https://cdn.example/image?format=svg&width=600"))
        assertTrue(isNovaSvgUrl("https://cdn.example/image?width=600&format=svg"))
        assertTrue(!isNovaSvgUrl("https://cdn.example/card.png?format=png"))
    }

    @Test
    fun `a bare non-image url is a link paragraph, not an image`() {
        val blocks = NovaMarkdown.parse("https://example.com/article")

        assertTrue(blocks.single() is NovaBlock.Paragraph)
    }

    @Test
    fun `a row of linked icons stays in one paragraph`() {
        val paragraph = NovaMarkdown.parse(
            """
            <a href="https://a"><img src="https://x/a.png" width="50" height="60"></a>
            <a href="https://b"><img src="https://x/b.png" width="40" height="60"></a>
            """.trimIndent()
        ).single() as NovaBlock.Paragraph
        val links = paragraph.inlines.filterIsInstance<NovaInline.Link>()

        // The renderer draws these side by side; the parser's job is to keep them
        // as one paragraph instead of turning each linked image into a block.
        assertEquals(2, links.size)
        assertEquals(
            listOf("50", "40"),
            links.map { link ->
                link.children.filterIsInstance<NovaInline.Image>().single().width
            }
        )
    }

    @Test
    fun `an anchor that opens on its own line keeps its image inside the link`() {
        val blocks = NovaMarkdown.parse(
            """
            <a href="https://discord.com/users/1">
            <img src="https://x/history.png" width="500" height="60">
            </a>
            """.trimIndent()
        )

        // A line-based parser used to end the paragraph at the image, leaving
        // the opening `<a href=…>` as literal text in the bio.
        assertEquals(1, blocks.size)
        val link = (blocks.single() as NovaBlock.Paragraph)
            .inlines.filterIsInstance<NovaInline.Link>().single()
        val image = link.children.filterIsInstance<NovaInline.Image>().single()

        assertEquals("https://discord.com/users/1", link.url)
        assertEquals("500", image.width)
        assertEquals("60", image.height)
    }

    @Test
    fun `a stray anchor does not swallow the blocks after it`() {
        val blocks = NovaMarkdown.parse(
            """
            <a href="https://x">
            some text

            # Next heading
            """.trimIndent()
        )

        // Keeping a paragraph open for every unclosed `<a>` ate the blank line,
        // the heading and everything after it, printing them as one literal run.
        // Only a picture line may cross an anchor's paragraph boundary.
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is NovaBlock.Paragraph)
        assertTrue(blocks[1] is NovaBlock.Heading)
    }

    @Test
    fun `an inline image survives a sentence and keeps its size`() {
        val paragraph = NovaMarkdown.parse("before <img width='220' src='https://x/a.png'> after")
            .single() as NovaBlock.Paragraph
        val image = paragraph.inlines.filterIsInstance<NovaInline.Image>().single()

        assertEquals("https://x/a.png", image.url)
        assertEquals("220", image.width)
    }

    /**
     * AniList's sized-image spelling mid-sentence. The whole-line form was a
     * block image, but the same words between two others printed as literal
     * markup - and a GIF the author sized inline is the commonest case in a
     * comment, not an exotic one.
     */
    @Test
    fun `a sized anilist image between two words is an image with its size`() {
        val paragraph = NovaMarkdown.parse("look at img220(https://x/a.gif) here")
            .single() as NovaBlock.Paragraph
        val image = paragraph.inlines.filterIsInstance<NovaInline.Image>().single()

        assertEquals("https://x/a.gif", image.url)
        assertEquals("220", image.width)
        assertEquals("look at  here", paragraph.inlines.novaPlainText())
    }

    @Test
    fun `a percent sized image inline keeps its percent and a bare img keeps none`() {
        val percent = NovaMarkdown.parse("a img50%(https://x/a.gif) b")
            .single() as NovaBlock.Paragraph
        assertEquals(
            "50%",
            percent.inlines.filterIsInstance<NovaInline.Image>().single().width
        )

        val bare = NovaMarkdown.parse("a img(https://x/a.gif) b")
            .single() as NovaBlock.Paragraph
        assertNull(bare.inlines.filterIsInstance<NovaInline.Image>().single().width)
    }

    @Test
    fun `a linked sized image inline keeps the picture size and the target`() {
        val link = NovaMarkdown
            .parseInlines("[img220(https://x/a.png)](https://example.com/target)")
            .single() as NovaInline.Link
        val image = link.children.single() as NovaInline.Image

        assertEquals("https://x/a.png", image.url)
        assertEquals("220", image.width)
        assertEquals("https://example.com/target", link.url)
    }

    @Test
    fun `prose that merely contains img is still prose`() {
        // The boundary: a word carrying "img" inside it, and the word itself
        // followed by prose in brackets, are not pictures. Only the AniList
        // spelling - optional size, paren, address - becomes one.
        listOf(
            "this image (see the notes) is great",
            "imaging the scene from img notes"
        ).forEach { prose ->
            val paragraph = NovaMarkdown.parse(prose).single() as NovaBlock.Paragraph
            assertTrue(
                "'$prose' must not sprout a picture",
                paragraph.inlines.filterIsInstance<NovaInline.Image>().isEmpty()
            )
        }

        // Mid-word, the sized spelling does not apply: the address inside the
        // brackets is still a bare image URL, which is a picture with no size
        // asked for - never one sized by a word that happens to end in "img".
        val midWord = NovaMarkdown.parse("the ximg220(https://x/a.gif) setting")
            .single() as NovaBlock.Paragraph
        val images = midWord.inlines.filterIsInstance<NovaInline.Image>()
        assertEquals(listOf(null), images.map { it.width })
    }

    /**
     * The sizing repair, pinned at the source because there is no Compose test
     * runtime in this source set: the container is measured, the decode budget
     * comes from that measurement, a size-less block image is capped instead of
     * stretched to the column, and the two full-width cards consume alignment
     * instead of dropping it.
     */
    @Test
    fun `image sizing is measured from the container, capped not stretched`() {
        val root = findProjectRoot()
        val media = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownMedia.kt"
        ).readText()
        val blocks = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownBlocks.kt"
        ).readText()

        assertTrue(
            "the available width must be measured where the picture is drawn",
            media.contains("BoxWithConstraints")
        )
        assertTrue(
            "rendered size and decode budget must come from one measured width",
            media.contains("novaImageDecodeDp(width, height, availableWidthDp, maxHeightDp)") &&
                media.contains(
                    "novaImageSizeModifier(width, height, block, availableWidthDp, maxHeightDp)"
                )
        )
        assertTrue(
            "a size-less block image keeps its own size, capped at the container",
            media.contains("widthIn(max = availableWidthDp.dp)")
        )
        assertFalse(
            "the screen width must not size a decode again",
            media.contains("novaImageDecodeDp(width, height, screenWidthDp)")
        )
        assertTrue(
            "a centered video embed consumes its alignment",
            media.contains("video.align.toContentAlignment()")
        )
        assertTrue(
            "a centered preview card consumes its alignment",
            blocks.contains("preview.align.toContentAlignment()")
        )
    }

    /**
     * Dantotsu caps user-written comment images to min(40% of screen height, 220dp)
     * while keeping the aspect ratio. The cap must stay opt-in for comment surfaces so
     * profile bios and synopses keep their taller artwork.
     */
    @Test
    fun `comment surfaces opt into the 220dp image height cap`() {
        val root = findProjectRoot()
        val covers = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownCovers.kt"
        ).readText()
        val view = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownView.kt"
        ).readText()
        val media = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownMedia.kt"
        ).readText()

        assertTrue(
            "comment image cap must be computed from the screen height",
            covers.contains("userInputContent: Boolean = false") &&
                covers.contains("novaCommentImageMaxHeightDp(configuration.screenHeightDp)")
        )
        assertTrue(
            "the render scope must carry the opt-in cap",
            view.contains("val maxImageHeightDp: Int? = null") &&
                view.contains("maxImageHeightDp = maxImageHeightDp")
        )
        assertTrue(
            "image layout and decode budget must both receive the cap",
            media.contains("LocalNovaRenderScope.current.maxImageHeightDp") &&
                media.contains("novaImageSizeModifier(width, height, block, availableWidthDp, maxHeightDp)") &&
                media.contains("novaImageDecodeDp(width, height, availableWidthDp, maxHeightDp)")
        )
        listOf(
            "app/src/main/java/com/anisequel/ui/components/detail/comments/DantotsuCommentCard.kt",
            "app/src/main/java/com/anisequel/ui/screens/profile/CommentRows.kt",
            "app/src/main/java/com/anisequel/ui/screens/profile/CommentComposer.kt"
        ).forEach { path ->
            assertTrue(
                "$path must opt into comment image sizing",
                File(root, path).readText().contains("userInputContent = true")
            )
        }
    }

    @Test
    fun `an image inside a link label stays an image`() {
        val link = NovaMarkdown
            .parseInlines("[![cover](https://x/a.png)](https://anilist.co/anime/1)")
            .single() as NovaInline.Link
        val image = link.children.single() as NovaInline.Image

        assertEquals("https://x/a.png", image.url)
        assertEquals("https://anilist.co/anime/1", link.url)
    }

    @Test
    fun `an image block carries its alignment`() {
        val image = NovaMarkdown.parse("<center>img(https://x/a.png)</center>")
            .single() as NovaBlock.Image

        assertEquals(NovaAlign.Center, image.align)
    }

    /**
     * A picture that will not load is a line, not a warning sign.
     *
     * Coil's `error` painter was stretched by `contentScale = Fit` to the box the
     * artwork had reserved, and a block image's box is the column width - so one
     * dead GIF in a bio drew a full-bleed warning triangle, the biggest thing on
     * the page, about a missing decoration. The failure state is a sentence now,
     * and it is checked here because it is the only part of the image renderer a
     * JVM test can see at all.
     */
    @Test
    fun `a failed image says so in a line instead of a stretched painter`() {
        val source = File(
            findProjectRoot(),
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownMedia.kt"
        ).readText()

        assertTrue(
            "the image is no longer drawn through SubcomposeAsyncImage, so its " +
                "failure state is a stretched painter again",
            source.contains("SubcomposeAsyncImage(")
        )
        assertTrue(
            "nothing says what happened when an image cannot be loaded",
            source.contains("Couldn't load this image")
        )
        assertFalse(
            "an `error` painter is drawn at the artwork's own size again",
            source.contains("error = rememberVectorPainter(")
        )
    }

    // ---- video ----------------------------------------------------------------

    @Test
    fun `youtube shorthand becomes a watch url`() {
        val video = NovaMarkdown.parse("youtube(abc1234)").single() as NovaBlock.Video

        assertEquals("https://www.youtube.com/watch?v=abc1234", video.url)
        assertTrue(video.youtube)
    }

    @Test
    fun `a full youtube url is recognised`() {
        val video = NovaMarkdown.parse("https://www.youtube.com/watch?v=abc1234")
            .single() as NovaBlock.Video

        assertTrue(video.youtube)
    }

    @Test
    fun `webm shorthand becomes a clip card`() {
        val video = NovaMarkdown.parse("webm(https://x/a.webm)").single() as NovaBlock.Video

        assertEquals("https://x/a.webm", video.url)
        assertEquals(false, video.youtube)
    }

    /**
     * The poster frame the video widget draws needs the id, and the three forms a
     * reader pastes carry it in three different places.
     */
    @Test
    fun `a youtube id is read from every address shape`() {
        assertEquals("abc1234", novaYouTubeId("https://www.youtube.com/watch?v=abc1234"))
        // A timestamp after the id is not part of it, and would 404 the poster.
        assertEquals(
            "abc1234",
            novaYouTubeId("https://www.youtube.com/watch?v=abc1234&t=42s")
        )
        assertEquals("abc1234", novaYouTubeId("https://youtu.be/abc1234"))
        assertEquals("abc1234", novaYouTubeId("https://www.youtube.com/embed/abc1234"))
        assertEquals("abc1234", novaYouTubeId("https://www.youtube.com/shorts/abc1234"))
        assertNull("a non-youtube clip has no poster to ask for", novaYouTubeId("https://x/a.webm"))
    }

    @Test
    fun `the poster frame comes from the id, not the address`() {
        val video = NovaMarkdown.parse("youtube(abc1234)").single() as NovaBlock.Video

        assertEquals(
            "https://i.ytimg.com/vi/abc1234/hqdefault.jpg",
            novaYouTubeThumbnail(video.url)
        )
        assertNull(novaYouTubeThumbnail("https://x/a.webm"))
    }

    @Test
    fun `a parenthesised video url is an embed`() {
        assertTrue(NovaMarkdown.parse("(https://x/a.mp4)").single() is NovaBlock.Video)
    }

    // ---- previews -------------------------------------------------------------

    @Test
    fun `a bare entity url becomes a preview card`() {
        val preview = NovaMarkdown.parse("https://anilist.co/anime/128893")
            .single() as NovaBlock.Preview

        assertEquals("https://anilist.co/anime/128893", preview.url)
        assertEquals("ANIME", preview.type)
        assertEquals("128893", preview.id)
    }

    @Test
    fun `a labelled entity link becomes a preview card with its label`() {
        val preview = NovaMarkdown
            .parse("[Spike](https://anilist.co/character/1)")
            .single() as NovaBlock.Preview

        assertEquals("Spike", preview.title)
        assertEquals("CHARACTER", preview.type)
    }

    @Test
    fun `a card is lifted out of a bold run without leaving an empty wrapper`() {
        // The standard AniList bio shape: **#1 [Title](https://anilist.co/anime/1)**.
        // The card is drawn after the sentence, and the bold wrapper is not redrawn
        // around nothing once its link is gone.
        val blocks = NovaMarkdown.parse("**#1 [Title](https://anilist.co/anime/1)**")

        assertEquals(2, blocks.size)
        assertEquals("#1", (blocks[0] as NovaBlock.Paragraph).inlines.novaPlainText().trim())
        assertEquals("Title", (blocks[1] as NovaBlock.Preview).title)
    }

    @Test
    fun `a bold run that held only a card leaves no paragraph behind`() {
        val blocks = NovaMarkdown.parse("**[Title](https://anilist.co/anime/1)**")

        assertEquals(1, blocks.size)
        assertTrue(blocks.single() is NovaBlock.Preview)
    }

    @Test
    fun `two links in one sentence become two cards after the text`() {
        val blocks = NovaMarkdown.parse(
            "See [A](https://anilist.co/anime/1) and [B](https://anilist.co/manga/2)."
        )

        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is NovaBlock.Paragraph)
        assertEquals("A", (blocks[1] as NovaBlock.Preview).title)
        assertEquals("B", (blocks[2] as NovaBlock.Preview).title)
    }

    @Test
    fun `a media link inside a spoiler is still a card when the spoiler opens`() {
        val spoiler = NovaMarkdown.parse("~![A](https://anilist.co/anime/1)!~")
            .single() as NovaBlock.Spoiler

        assertTrue(spoiler.blocks.single() is NovaBlock.Preview)
    }

    @Test
    fun `a link inside an inline spoiler is not lifted out of it`() {
        // Lifting the card would draw it outside the lid and reveal the one thing
        // the author hid. The token stays a spoiler; the link is drawn as a link
        // only once the run is opened.
        val paragraph = NovaMarkdown
            .parse("before ~![A](https://anilist.co/anime/1)!~ after")
            .single() as NovaBlock.Paragraph

        assertTrue(paragraph.inlines.any { it is NovaInline.Spoiler })
        assertTrue(paragraph.inlines.none { it is NovaInline.MediaLink })
    }

    /**
     * The AST half of the renderer fix: a heading, a subtext line and a table
     * cell can each carry a picture inline. The renderer half is pinned by
     * source below, because there is no Compose runtime in this source set -
     * what must not regress is that these blocks route their pictures through
     * the segment flow instead of the annotated string, which prints alt text.
     */
    @Test
    fun `a heading and a table cell can carry a picture`() {
        val heading = NovaMarkdown.parse("# ![banner](https://x/a.gif)")
            .single() as NovaBlock.Heading
        assertTrue(heading.inlines.containsNovaImage())

        val table = NovaMarkdown.parse(
            "| a | b |\n|---|---|\n| ![shot](https://x/a.png) | text |"
        ).single() as NovaBlock.Table
        assertTrue(table.rows[0][0].inlines.containsNovaImage())
    }

    @Test
    fun `headings subtext cells and done items route pictures through the flow`() {
        val root = findProjectRoot()
        val view = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownView.kt"
        ).readText()
        val blocks = File(
            root,
            "app/src/main/java/com/anisequel/ui/components/novamarkdown/NovaMarkdownBlocks.kt"
        ).readText()

        assertTrue(
            "a heading carrying a bitmap must flow, not print its alt text",
            view.contains("heading.inlines.containsNovaImage()")
        )
        assertTrue(view.contains("subtext.inlines.containsNovaImage()"))
        assertTrue(
            "table cells carrying bitmaps must flow, header and body alike",
            blocks.split("cell.inlines.containsNovaImage()").size >= 3
        )
        assertTrue(
            "a done list item carrying a bitmap must flow, strike preserved",
            blocks.contains("paragraph.inlines.containsNovaImage()")
        )
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
