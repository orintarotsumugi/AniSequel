package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The poster studio's two layout promises, read off the source.
 *
 * Neither is observable in a unit test: one is where a glyph lands inside a drawn
 * canvas and the other is what a bottom bar says while a bitmap decodes. Both
 * failed in the same quiet way - the studio simply looked wrong, and only to a
 * reader who was comparing the preview to the poster they had chosen - so the
 * calls that hold them are pinned here, in the same spirit as
 * [NovaArtworkLoadingTest].
 */
class PosterStudioLayoutTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    private val blocks = "app/src/main/java/com/anisequel/ui/poster/PosterBlocks.kt"
    private val layouts = "app/src/main/java/com/anisequel/ui/poster/PosterLayouts.kt"
    private val dialog = "app/src/main/java/com/anisequel/ui/poster/PosterExporterDialog.kt"

    /**
     * `TextMeasurer.measure` returns a layout only as wide as its text, so a block
     * drawn at the column's x is left-aligned whatever `TextAlign` says. Every
     * title, subtitle, meta line, score and credit was drawn at `x` and the
     * alignment control only moved the paragraphs that wrapped.
     */
    @Test
    fun `drawn blocks are offset by the alignment`() {
        val code = source(blocks)

        assertTrue(
            "the block offset helper is gone, so right- and centre-aligned posters " +
                "draw every line flush left again",
            code.contains("fun PosterFrame.alignedX(")
        )
        listOf("drawPosterTitle", "drawPosterSubtitle", "drawPosterMeta", "drawPosterSynopsis")
            .forEach { block ->
                val body = code.substringAfter("internal fun DrawScope.$block(")
                    .substringBefore("\n}")
                assertTrue(
                    "$block draws its layout at the column's own x, so the reader's " +
                        "alignment does not reach it",
                    body.contains("frame.alignedX(")
                )
            }
    }

    /**
     * Editorial's issue line is measured across the full width, so `TextAlign.End`
     * aligned it inside a box that is the width of its own text and it was drawn at
     * the masthead's origin - "TV / WINTER 2024 / FINISHED" printed through
     * "ANISEQUEL".
     */
    @Test
    fun `the magazine issue line starts after the masthead`() {
        val code = source(layouts)
        val start = code.indexOf("drawEditorialLayout(")
        assertTrue("the editorial layout is gone", start >= 0)
        val body = code.substring(start).substringBefore("\n}")

        assertTrue(
            "the issue line is drawn at the page margin again, on top of the masthead",
            body.contains("margin + fullWidth - issueLayout.size.width")
        )
        assertTrue(
            "the issue line is measured across the whole width, so it can run into " +
                "the masthead",
            body.contains("masthead.size.width")
        )
    }

    /**
     * The progress bar used to be the item, so the preview below it moved 4dp when
     * the design landed and back when the artwork did - under the reader's eye, at
     * the moment the poster appeared.
     */
    @Test
    fun `the waiting bar holds its own line`() {
        val code = source(dialog)
        assertTrue(
            "the waiting bar is composed conditionally again, so the poster jumps " +
                "when the design finishes loading",
            code.contains("private fun PosterLoadLine(") &&
                code.contains("height(4.dp)") &&
                code.contains("PosterLoadLine(active = preparing)")
        )
    }

    /**
     * The status was a spinner over the poster and the words "Loading artwork" for
     * two unrelated waits - the design out of DataStore and the picture off the
     * network.
     */
    @Test
    fun `the two waits are named apart`() {
        val code = source(dialog)
        assertTrue(
            "a single waiting label is back, so a slow picture reads as a slow screen",
            code.contains("\"Preparing the poster…\"") &&
                code.contains("\"Loading artwork…\"")
        )
        assertTrue(
            "the studio no longer says whether the poster is ready to export",
            code.contains("private fun PosterStatusLine(") &&
                code.contains("PosterStatusTone.MISSING")
        )
        assertFalse(
            "the size is back on the controls toggle, where it appears and disappears " +
                "with the panel",
            code.contains("text = \"\${outputSize.width} × \${outputSize.height} px\",")
        )
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate the project root")
        }
        return candidate
    }
}
