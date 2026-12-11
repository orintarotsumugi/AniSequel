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

    /**
     * The line under the title printed a second spelling of the title on every
     * poster, gated on the title's own switch so there was no way to decline it,
     * and drawn from two fallbacks (`subtitle`, then the native name). It is its
     * own element now, drawn from the one resolved line.
     */
    @Test
    fun `the second title line is its own switch and one resolved line`() {
        val code = source(blocks)
        val body = code.substringAfter("internal fun DrawScope.drawPosterSubtitle(")
            .substringBefore("\n}")
        assertTrue(
            "the line under the title is gated on the title again, so hiding it " +
                "means hiding the title",
            body.contains("PosterElement.SUBTITLE")
        )
        assertFalse(
            "the native name is a second fallback line again, so one edit could " +
                "put two extra title lines under the title",
            body.contains("nativeTitle")
        )

        val content = source(
            "app/src/main/java/com/anisequel/domain/poster/PosterContent.kt"
        )
        assertTrue(
            "the resolved line is not deduped against the title, so a spelling " +
                "that only differs in case prints the title twice",
            content.contains("isSamePosterTitle")
        )
    }

    /**
     * The toggle held a Row - "Customize" plus its chevron - inside an
     * `IconButton`, whose content box is a 48dp square. The row is nearly twice
     * that wide, so it overflowed the button and the word was clipped, in the
     * state where it is the only way back to the controls. A text button sizes
     * to its label; the touch height stays explicit.
     */
    @Test
    fun `the customize toggle sizes to its label`() {
        val code = source(dialog)
        val body = code.substringAfter("private fun ControlsToggle(")
            .substringBefore("\n}")
        assertTrue(
            "the toggle is back inside a square icon button, so \"Customize\" is " +
                "clipped by the button that has to contain it",
            body.contains("TextButton(") && body.contains("heightIn(min = 48.dp)")
        )
        assertFalse(
            "the toggle's label is back in an IconButton's 48dp content box",
            body.contains("IconButton(")
        )
    }

    /**
     * Two blocks printing over each other, both invisible in a unit test:
     *
     * - Split drew its art, then gave the text column the full page width when
     *   the space beside the art was too narrow - the headline printed over the
     *   cover. The width is decided first now, and the art only drawn when the
     *   column beside it can hold the words.
     * - Editorial fitted no title at all and drew its columns and footline at
     *   fixed heights, so a long title at a large headline scale ran through
     *   both. It fits its lines against the footline now, like every other
     *   layout, and its score row is skipped rather than printed over the rule.
     * - Banner's rail listed Ranking while the band's score block already
     *   printed it underneath the score: the same ranking twice on one poster.
     * - The score row placed its count at the row's end, but a centre- or
     *   end-aligned score was drawn at the same end - the numbers printed on
     *   top of each other. Beside the count, the score is pinned to the start.
     */
    @Test
    fun `no two blocks print over each other`() {
        val layouts = source(layouts)
        val splitStart = layouts.indexOf("internal fun DrawScope.drawSplitLayout(")
        val split = layouts.substring(splitStart).substringBefore("\n}")
        assertTrue(
            "Split draws its art before deciding the column can hold it, so on " +
                "a narrow shape the headline prints over the cover",
            split.indexOf("besideWidth >= frame.unit * 160f") >= 0 &&
                split.indexOf("besideWidth >= frame.unit * 160f") <
                split.indexOf("drawSplitArt(frame")
        )

        val fittings = layouts.split("fittingTitleLines(").size - 1
        assertTrue(
            "only $fittings title fit(s) in the layouts; Editorial drew its " +
                "headline at a fixed line count and ran it through the footline",
            fittings >= 5
        )
        assertTrue(
            "Editorial sizes its plate to the page floor again, so the score " +
                "row prints over the footline rule",
            layouts.contains("bottom - rightTop")
        )

        val banner = source(
            "app/src/main/java/com/anisequel/ui/poster/PosterBannerLayout.kt"
        )
        val rail = banner.substringAfter("private fun bannerRail(")
            .substringBefore("\n}")
        assertFalse(
            "Banner's rail lists Ranking again, which the score block in the " +
                "band already prints - the same ranking twice on one poster",
            rail.contains("PosterElement.RANK")
        )

        val blocksCode = source(blocks)
        assertTrue(
            "the score row no longer pins its score to the column start, so a " +
                "centre- or end-aligned score prints over the episode count at " +
                "the row's end",
            blocksCode.contains("fromStart = true")
        )
    }

    /**
     * Banner lifts the headline by the title's height alone, but the block also
     * contains the alternate spelling and the score. Both scale with the reader's
     * text size, so at 125% the block hung below the band and the score's label
     * was printed through the rail's first line.
     */
    @Test
    fun `banner anchors the whole headline above its rail`() {
        val banner = source("app/src/main/java/com/anisequel/ui/poster/PosterBannerLayout.kt")
        assertTrue(
            "Banner is lifting only the title above the rail again, so the " +
                "subtitle and score can be drawn through it",
            banner.contains("val headlineHeight = column.estimate") &&
                banner.contains(
                    "column.moveTo((header - frame.margin - headlineHeight)"
                )
        )
        assertFalse(
            "the title-only lift is back, leaving the rest of the block below the band",
            banner.contains("column.advance(-(titleHeight")
        )
        assertTrue(
            "the rail's reserved height is a constant again, so scaled-up type " +
                "is taller than the strip the synopsis starts after",
            banner.contains("private fun bannerRailHeight(frame: PosterFrame)") &&
                banner.contains("val railRoom = bannerRailHeight(frame)")
        )
        // The rail is drawn 0.55 margins below the band, so starting the story at
        // the band plus the rail's height set it inside the rail's own cells.
        assertTrue(
            "the synopsis starts at the band's edge again instead of below the " +
                "rail, so its first line runs through the rail's values",
            banner.contains("column.moveTo(railTop + railRoom + frame.gutter * 0.4f)")
        )
        assertFalse(
            "the story counts the rail twice, once for where it starts and once " +
                "for how much room it leaves",
            banner.contains("val reserved = railRoom + reservedBelow")
        )
    }

    /**
     * Editorial's columns used to run to the footline rather than stop above it,
     * and its right column sized the cover against the page edge instead of the
     * same floor - so the score or the last credit could be set through the
     * issue line. The genre row had the same problem one block down.
     */
    @Test
    fun `editorial columns stop above the footline`() {
        val code = source(layouts)
        val layout = code.substringAfter("internal fun DrawScope.drawEditorialLayout(")
            .substringBefore("\n}")
        assertTrue(
            "the columns are no longer given a floor above the issue line",
            layout.contains("drawEditorialLeftColumn(frame, spread, bodyBottom)") &&
                layout.contains("drawEditorialRightColumn(frame, spread, bodyBottom)")
        )
        val right = code.substringAfter("private fun DrawScope.drawEditorialRightColumn(")
            .substringBefore("\n}")
        assertFalse(
            "the right column is sizing its plate against the page edge again, " +
                "so score and crew can cross the issue line",
            right.contains("frame.height - frame.margin - rightTop")
        )
        assertTrue(
            "the right column draws every credit it has, whatever room is left",
            right.contains("right.credits(bottom)")
        )
        val blockCode = source(blocks)
        assertTrue(
            "genre chips still draw every wrapped row past the floor",
            blockCode.contains("if (cursor + rowHeight > bottom) break")
        )
        assertTrue(
            "credits still draw every pair past the floor",
            blockCode.contains("if (cursor + pairHeight > bottom)")
        )
    }

    /**
     * The same fact printed twice, from two owners that never met: Cinematic's
     * background drew the key art again at 28% under every layout's own art,
     * Noir ruled a line at a fixed 42% that Stack's measured band often ends
     * above (through the headline) and that Split and Editorial cross with
     * copy, Minimal printed its top paper edge in both the background and the
     * frame pass, and Banner's rail repeated the rank the score block in its
     * band already prints. One owner per fact, one drawing per picture.
     */
    @Test
    fun `no fact or picture is drawn twice`() {
        val renderer = source("app/src/main/java/com/anisequel/ui/poster/PosterRenderer.kt")
        assertFalse(
            "the cinematic background is drawing the key art over itself again, " +
                "so the copy sits on a ghost of the layout's own picture",
            renderer.contains("alpha = 0.28f")
        )
        assertFalse(
            "a noir rule is back at a fixed share of the height, striking through " +
                "whichever layout's copy happens to cross it",
            renderer.contains("height * 0.42f")
        )
        val frameLines = renderer.substringAfter("private fun DrawScope.drawPosterFrameLines(")
        assertFalse(
            "minimal's top paper edge is drawn by the frame pass again, doubling " +
                "the line the background already drew",
            frameLines.contains("margin * 0.7f")
        )
        val banner = source("app/src/main/java/com/anisequel/ui/poster/PosterBannerLayout.kt")
        val rail = banner.substringAfter("private fun bannerRail(")
        assertFalse(
            "banner's rail carries the rank again, printing it a second time " +
                "under the score in the band",
            rail.contains("PosterElement.RANK")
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
