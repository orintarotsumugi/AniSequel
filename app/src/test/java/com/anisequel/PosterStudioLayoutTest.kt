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
                // Unconditional, and always given the same slot: the state it reads
                // moved into `PosterReadiness`, the line stayed where it was.
                code.contains("PosterLoadLine(active = readiness.isPreparing)")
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

    /**
     * The controls could be opened and then not reached - in both states.
     *
     * The panel was the last child of a `Column`, capped at half the *window* with
     * the bar inset added on top of that cap, so on a short window it ran past the
     * bottom edge and carried its own scroll area off screen with it. And the way
     * back was a button that only existed while the panel was closed, so hiding
     * the controls moved the control that brings them back.
     *
     * The inset then belonged to the panel alone, which covered only the open
     * state: minimized (the state a reader is in while they look at the poster),
     * the status line and its Customize toggle sat at the foot of an edge-to-edge
     * dialog under a 48dp three-button navigation bar, unreadable and untappable.
     * The dialog now owns the inset once - a spacer at the column's foot, below
     * the panel when open and below the status line when minimized - and hands
     * the panel a budget already net of it, of the fixed chrome and of the
     * preview's floor. The floor itself is a share of the usable height, so a
     * short window shrinks the poster instead of pushing the panel off-screen.
     */
    @Test
    fun `the controls stay reachable when they are open`() {
        val panel = source("app/src/main/java/com/anisequel/ui/poster/PosterControlsPanel.kt")
        assertTrue(
            "the panel's tab content no longer takes the caller's budget as its cap, " +
                "so a short window can carry its scroll area off the bottom again",
            panel.contains(".heightIn(max = contentMaxHeight)")
        )
        assertFalse(
            "the panel is taking the navigation inset out of its own height again, " +
                "which leaves the minimized studio's status line under the bar",
            panel.contains("bottomInset")
        )
        assertTrue(
            "the navigation bar inset is back on the panel, doubling the strip the " +
                "dialog already owns",
            !panel.contains(".navigationBarsPadding()")
        )

        val code = source(dialog)
        assertTrue(
            "the dialog no longer reads the navigation inset, so the minimized " +
                "state's status line sits under a three-button bar again",
            code.contains("WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()")
        )
        assertTrue(
            "the inset spacer at the column's foot is gone, so one of the two states " +
                "loses its strip above the bar",
            code.contains("Spacer(modifier = Modifier.height(bottomInset))")
        )
        assertTrue(
            "the panel budget is no longer net of the inset, the chrome and the " +
                "preview floor, so the column's children can add up past a short window",
            code.contains("usableHeight * PANEL_HEIGHT_SHARE - PANEL_TAB_BAR_HEIGHT") &&
                code.contains("usableHeight - previewFloor - POSTER_CHROME_HEIGHT - PANEL_TAB_BAR_HEIGHT")
        )
        assertTrue(
            "the preview floor does not give way for the panel's minimum content, " +
                "so on a short window the coerced budget pushes the column past " +
                "the window and the top bar clips off it instead of the poster " +
                "shrinking",
            code.contains("panelMinimumContent") &&
                code.contains("POSTER_CHROME_HEIGHT - PANEL_TAB_BAR_HEIGHT - panelMinimumContent")
        )
        assertTrue(
            "the controls toggle is conditional again, so hiding the controls moves " +
                "the way to bring them back",
            code.contains("private fun ControlsToggle(") &&
                code.contains("onClick = { showControls = !showControls }")
        )
        assertFalse(
            "a second, differently named way of opening the controls is back",
            code.contains("onClick = { showControls = true }")
        )
        assertTrue(
            "the preview has no floor, so an open panel can squeeze the poster to a strip",
            code.contains("PREVIEW_MIN_HEIGHT")
        )
        assertTrue(
            "the preview floor is a fixed height again, which a short window cannot " +
                "honour alongside the panel, so the panel's foot leaves the screen",
            code.contains("PREVIEW_FLOOR_SHARE") && code.contains("usableHeight * PREVIEW_FLOOR_SHARE")
        )
    }

    /**
     * The layouts that place the picture before the copy used to size the picture
     * from the page and draw the copy into what was left, so on a short page the
     * copy ran past the bottom edge and was clipped by the bitmap - and Editorial,
     * having drawn everything, shifted its right column back up by the overflow
     * and printed the score over the picture. The title now gives up lines first
     * and the picture takes what the measured copy does not need, which is the
     * `probeHeight` / `fittingTitleLines` pair above the layouts.
     */
    @Test
    fun `the picture takes the room the measured copy leaves`() {
        val code = source(layouts)
        assertTrue(
            "the probe is gone, so layouts are guessing at the copy's height again",
            code.contains("fun DrawScope.probeHeight(") &&
                code.contains("fun DrawScope.fittingTitleLines(")
        )
        val fittings = code.split("fittingTitleLines(").size - 1
        assertTrue(
            "only $fittings layout(s) fit their title to the measured room; Stack, " +
                "Split and Spotlight each drew theirs into a fixed share and let the " +
                "score run past the bottom on a short page",
            fittings >= 3
        )
        assertFalse(
            "Editorial is shifting its right column up by the overflow again, which " +
                "prints the score row over the bottom of the picture",
            code.contains("advance(-overflow)")
        )

        val banner = source("app/src/main/java/com/anisequel/ui/poster/PosterBannerLayout.kt")
        assertTrue(
            "Banner's band is capped by a share again, so when the headline needs " +
                "more, the title is drawn above the top of the poster",
            banner.contains("while (lines > 1 && headroom > headerCap)")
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
