package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioNode
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.resolvePosterContent
import com.anisequel.ui.poster.render.PosterArtPlaceholder
import com.anisequel.ui.poster.render.PosterBlock
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterPlanner
import java.io.File
import org.junit.Assert.assertEquals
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

    private val dialog = "app/src/main/java/com/anisequel/ui/poster/PosterExporterDialog.kt"

    private val media = MediaNode(
        id = 1,
        type = "ANIME",
        title = MediaTitle(romaji = "Sousou no Frieren", english = "Frieren: Beyond Journey's End"),
        format = "TV",
        status = "FINISHED",
        episodes = 28,
        averageScore = 94,
        genres = listOf("Adventure", "Drama", "Fantasy"),
        season = "FALL",
        seasonYear = 2023,
        countryOfOrigin = "JP",
        studios = StudioConnection(nodes = listOf(StudioNode(name = "Madhouse")))
    )

    private fun plan(design: PosterDesign) = PosterPlanner(
        PosterComposition(resolvePosterContent(media, PosterMediaEdits()), design)
    ).plan()

    /**
     * A block's lines are offset by the alignment inside their column.
     *
     * The measured layout used to be only as wide as its text, so a block drawn at
     * the column's x was left-aligned whatever the alignment said, and the control
     * only moved wrapped paragraphs. The plan now places every line, so the offset
     * is a number: centre and end move a short line right of where start puts it,
     * and no line leaves its column.
     */
    @Test
    fun `drawn blocks are offset by the alignment`() {
        val starts = PosterAlignment.entries.map { alignment ->
            val planned = plan(PosterDesign(layout = PosterLayout.STACK, alignment = alignment))
            val title = planned.blocksOf(PosterBlock.TITLE).first()
            val line = title.lines.first()
            // Inside the title's own slot, and reaching its far edge when end-aligned.
            assertTrue("$alignment: the line starts left of its slot", line.x >= title.bounds.left - 1f)
            assertTrue(
                "$alignment: the line ends past its slot",
                line.x + line.width <= title.bounds.right + 1f
            )
            line.x
        }
        assertTrue("centre alignment did not move the line", starts[1] > starts[0] + 1f)
        assertTrue("end alignment did not move the line", starts[2] > starts[1] + 1f)
    }

    /**
     * Editorial's issue line starts after the masthead and ends at the column's
     * right edge.
     *
     * It used to be measured across the full width and drawn at the masthead's
     * origin - "TV / FALL 2023 / FINISHED" printed through "ANISEQUEL". In the
     * plan the issue line's slot begins where the masthead's text ends, and its
     * last line ends flush with the column.
     */
    @Test
    fun `the magazine issue line starts after the masthead`() {
        PosterTheme.entries.forEach { theme ->
            val planned = plan(PosterDesign(theme = theme, layout = PosterLayout.EDITORIAL))
            val masthead = planned.blocksOf(PosterBlock.MASTHEAD).firstOrNull()
            assertTrue("$theme: EDITORIAL has no masthead", masthead != null)
            val issue = planned.blocksOf(PosterBlock.ISSUE).firstOrNull()
            assertTrue("$theme: EDITORIAL has no issue line beside its masthead", issue != null)
            val mastEnd = masthead!!.lines.maxOf { it.x + it.width }
            val issueStart = issue!!.lines.minOf { it.x }
            assertTrue(
                "$theme: the issue line starts at $issueStart, through the masthead ending at $mastEnd",
                issueStart >= mastEnd
            )
            assertEquals(
                "$theme: the issue line is not flush with the column's right edge",
                planned.blocksOf(PosterBlock.TITLE).first().bounds.right,
                issue.lines.maxOf { it.x + it.width },
                2f
            )
        }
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
     * The picture takes the room the measured copy leaves - in every layout that
     * places a picture before its copy.
     *
     * The layouts used to size the picture from the page and draw the copy into
     * what was left, so on a short page the copy ran past the bottom edge and was
     * clipped by the bitmap. In the plan the copy's first block starts at or below
     * the picture's foot (Stack, Editorial), the score never sits over the picture
     * (Spotlight's anchored block ends above the trim), and the same title gives
     * the band *less* height on a short page than on a tall one: the picture is
     * the element that shrinks.
     */
    @Test
    fun `the picture takes the room the measured copy leaves`() {
        // Stack: the band is shorter on a landscape page than on a story page for
        // the same title, and the headline starts below it on both.
        val bandHeight = { preset: PosterDimensionPreset ->
            val planned = plan(PosterDesign(layout = PosterLayout.STACK, preset = preset))
            val band = planned.shapes.filterIsInstance<PosterArtPlaceholder>().firstOrNull()
            val title = planned.blocksOf(PosterBlock.TITLE).first()
            if (band != null) {
                assertTrue(
                    "$preset: the headline starts over the picture",
                    title.bounds.top >= band.rect.bottom - 1f
                )
            }
            band?.rect?.height ?: 0f
        }
        val storyBand = bandHeight(PosterDimensionPreset.STORY)
        val landscapeBand = bandHeight(PosterDimensionPreset.LANDSCAPE)
        assertTrue("STORY: no picture band was planned", storyBand > 0f)
        assertTrue(
            "the band did not shrink on the short page ($landscapeBand against $storyBand), " +
                "so the copy is what gives way there",
            landscapeBand < storyBand
        )

        // Editorial: the headline starts below the plate, never over it.
        val editorial = plan(PosterDesign(layout = PosterLayout.EDITORIAL))
        val plate = editorial.shapes.filterIsInstance<PosterArtPlaceholder>().firstOrNull()
        assertTrue("EDITORIAL: no plate was planned", plate != null)
        assertTrue(
            "EDITORIAL: the headline starts over the plate",
            editorial.blocksOf(PosterBlock.TITLE).first().bounds.top >= plate!!.rect.bottom - 1f
        )

        // Spotlight: the anchored block's last line ends above the trim (the
        // finish step guarantees the page; this pins that it is the *block's own*
        // measurement, not the trim, that kept it there on a normal page).
        PosterLayout.entries.forEach { layout ->
            val planned = plan(PosterDesign(layout = layout, preset = PosterDimensionPreset.LANDSCAPE))
            planned.blocks.forEach { block ->
                block.lines.forEach { line ->
                    assertTrue(
                        "$layout on a landscape page: ${block.block} crosses the trim",
                        line.top + block.style.lineHeight <= planned.size.height - 1f
                    )
                }
            }
        }
    }

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate the project root")
        }
        return candidate
    }
}
