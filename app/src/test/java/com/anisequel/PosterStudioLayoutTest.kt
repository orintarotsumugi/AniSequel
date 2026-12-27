package com.anisequel

import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioNode
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.DEFAULT_POSTER_ELEMENTS
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterOutputSize
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.resolvePosterContent
import com.anisequel.ui.poster.POSTER_CAPTION_LIMIT
import com.anisequel.ui.poster.posterDetails
import com.anisequel.ui.poster.posterShareText
import com.anisequel.ui.poster.render.PosterArtPlaceholder
import com.anisequel.ui.poster.render.PosterBlock
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterArt
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.PosterRegion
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
     *
     * The reserved height is now 12dp rather than the old flat bar's 4dp: the wavy
     * indicator has a 12dp minimum and a fixed 4dp slot squeezed and clipped its
     * crests. Reserving the full wave height keeps both promises - the poster still
     * does not move, and the wave is drawn whole.
     */
    @Test
    fun `the waiting bar holds its own line`() {
        val code = source(dialog)
        assertTrue(
            "the waiting bar is composed conditionally again, so the poster jumps " +
                "when the design finishes loading",
            code.contains("private fun PosterLoadLine(") &&
                code.contains("height(12.dp)") &&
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

    /**
     * The line under the title is its own switch now, drawn from the one
     * resolved line, and deduped against the title.
     *
     * It used to ride on TITLE and fall back from subtitle to native name, so
     * every poster printed its name twice in two languages with no way to
     * decline the second. Off (the default) it plans nothing; on, it plans
     * exactly the resolved line; a line equal to the title, or a native name
     * with no resolved line behind it, plans nothing either.
     */
    @Test
    fun `the second title line is its own switch and one resolved line`() {
        val content = resolvePosterContent(media, PosterMediaEdits())
        val resolved = content.subtitle
        assertTrue("fixture resolves no subtitle line", !resolved.isNullOrBlank())

        fun subtitleLines(
            posterContent: com.anisequel.domain.poster.PosterContent,
            design: PosterDesign
        ): List<String> = PosterPlanner(PosterComposition(posterContent, design)).plan()
            .blocksOf(PosterBlock.SUBTITLE)
            .flatMap { it.lines.map { line -> line.text } }

        val on = PosterDesign(
            layout = PosterLayout.STACK,
            visibleElements = DEFAULT_POSTER_ELEMENTS + PosterElement.SUBTITLE
        )
        val off = PosterDesign(layout = PosterLayout.STACK)
        assertTrue(
            "the second line printed with its switch off (the default), so " +
                "hiding it means hiding the title again",
            subtitleLines(content, off).isEmpty()
        )
        assertEquals(
            listOf(resolved),
            subtitleLines(content, on)
        )
        assertTrue(
            "a subtitle equal to the title printed anyway, doubling the title",
            subtitleLines(content.copy(subtitle = content.title), on).isEmpty()
        )
        assertTrue(
            "the native name came back as a second fallback line, so one edit " +
                "could put two extra title lines under the title",
            subtitleLines(content.copy(subtitle = null, nativeTitle = "Sou sou"), on).isEmpty()
        )
    }

    /**
     * Two blocks printing over each other, read off the plan:
     *
     * - Split on a narrow shape: the headline never sits over the cover - the
     *   text column is decided first, so the title's bounds clear the art.
     * - Editorial: title and columns end above the footline rule.
     * - The score row beside its episode count: value and count never overlap,
     *   at any alignment (a centre- or end-aligned score used to be drawn at
     *   the end the count occupied).
     */
    @Test
    fun `no two blocks print over each other`() {
        fun overlaps(a: androidx.compose.ui.geometry.Rect, b: androidx.compose.ui.geometry.Rect) =
            a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

        val split = plan(PosterDesign(layout = PosterLayout.SPLIT, preset = PosterDimensionPreset.LANDSCAPE))
        val art = split.shapes.firstOrNull { it is PosterArtPlaceholder || it is PosterArt }
        assertTrue("SPLIT narrow: no art was planned", art != null)
        val title = split.blocksOf(PosterBlock.TITLE).first()
        assertFalse(
            "SPLIT narrow: the headline starts over the cover",
            overlaps(title.bounds, art!!.bounds)
        )

        val editorial = plan(PosterDesign(layout = PosterLayout.EDITORIAL))
        val footline = editorial.regions[PosterRegion.FOOTLINE]
        assertTrue("EDITORIAL: no footline region was claimed", footline != null)
        editorial.blocks.filter { it.block != PosterBlock.FOOTLINE }.forEach { block ->
            assertFalse(
                "EDITORIAL: ${block.block} runs through the footline rule",
                overlaps(block.bounds, footline!!)
            )
        }

        PosterAlignment.entries.forEach { alignment ->
            val planned = plan(PosterDesign(layout = PosterLayout.STACK, alignment = alignment))
            val score = planned.blocksOf(PosterBlock.SCORE_VALUE).firstOrNull()
            val episodes = planned.blocksOf(PosterBlock.EPISODE_VALUE).firstOrNull()
            if (score != null && episodes != null) {
                assertFalse(
                    "$alignment: the score value prints over the episode count",
                    overlaps(score.bounds, episodes.bounds)
                )
            }
        }
    }

    /**
     * Banner anchors the whole headline block above its rail. The block holds
     * title, subtitle and score, all scaling with the reader's text size, so
     * anchoring on the title alone let the rest hang into the rail and the
     * story start inside the rail's cells.
     */
    @Test
    fun `banner anchors the whole headline above its rail`() {
        // With a story to print, so the rail column has to make room for it.
        val withStory = resolvePosterContent(
            media.copy(
                description = "Frieren, once part of the hero Himmel's party, outlived " +
                    "the man she meant to know better. A century later she sets out " +
                    "on the road again, collecting the years she slept through."
            ),
            PosterMediaEdits()
        )
        PosterDimensionPreset.entries.forEach { preset ->
            val planned = PosterPlanner(
                PosterComposition(withStory, PosterDesign(layout = PosterLayout.BANNER, preset = preset))
            ).plan()
            val band = planned.regions[PosterRegion.ART_BAND]
            val rail = planned.regions[PosterRegion.RAIL]
            assertTrue("$preset: no band or rail was claimed", band != null && rail != null)
            // The headline block - title, subtitle, meta - lives inside the
            // band, anchored to its foot: nothing of it crosses below the band
            // into the rail (lifting by the title alone once left the score
            // hanging through the rail's first line at large text sizes).
            listOf(PosterBlock.TITLE, PosterBlock.SUBTITLE, PosterBlock.META).forEach { kind ->
                planned.blocksOf(kind).forEach { block ->
                    assertTrue(
                        "$preset: ${block.block} ends at ${block.bounds.bottom}, below the band's foot ${band!!.bottom}",
                        block.bounds.bottom <= band.bottom + 1f
                    )
                }
            }
            // And the rail's own copy stays inside the rail panel.
            listOf(PosterBlock.SCORE_VALUE, PosterBlock.CHIP).forEach { kind ->
                planned.blocksOf(kind).forEach { block ->
                    assertTrue(
                        "$preset: ${block.block} escapes the rail",
                        block.bounds.top >= rail!!.top - 1f && block.bounds.bottom <= rail.bottom + 1f
                    )
                }
            }
        }
    }

    /**
     * Editorial's columns stop above the footline rather than running to the
     * page floor, so neither column sets type through the issue rule.
     */
    @Test
    fun `editorial columns stop above the footline`() {
        // The spread regions are claimed on the landscape spread, where the
        // two columns stand side by side above the footline.
        val planned = plan(PosterDesign(layout = PosterLayout.EDITORIAL, preset = PosterDimensionPreset.LANDSCAPE))
        val footline = planned.regions[PosterRegion.FOOTLINE]
        assertTrue("no footline region was claimed", footline != null)
        listOf(PosterRegion.SPREAD_LEFT, PosterRegion.SPREAD_RIGHT).forEach { region ->
            val claimed = planned.regions[region]
            assertTrue("$region was not claimed", claimed != null)
            assertTrue(
                "$region runs to $claimed, through the footline at $footline",
                claimed!!.bottom <= footline!!.top + 1f
            )
        }
    }

    /**
     * One owner per fact, one drawing per picture: a layout's art appears once
     * in the whole plan (the cinematic background used to draw the key art a
     * second time under the layout's own), and the title, subtitle and score
     * each plan exactly one block.
     */
    @Test
    fun `no fact or picture is drawn twice`() {
        PosterLayout.entries.forEach { layout ->
            PosterTheme.entries.forEach { theme ->
                val planned = plan(PosterDesign(theme = theme, layout = layout))
                val pictures = planned.shapes.count {
                    it is PosterArt || it is PosterArtPlaceholder
                }
                assertTrue(
                    "$theme/$layout: the picture is planned $pictures times",
                    pictures <= 1
                )
            }
        }
        val planned = plan(
            PosterDesign(
                layout = PosterLayout.STACK,
                visibleElements = DEFAULT_POSTER_ELEMENTS + PosterElement.SUBTITLE
            )
        )
        assertEquals(1, planned.blocksOf(PosterBlock.TITLE).size)
        assertEquals(1, planned.blocksOf(PosterBlock.SUBTITLE).size)
        assertEquals(1, planned.blocksOf(PosterBlock.SCORE_VALUE).size)
    }

    /**
     * A tagline the reader typed used to vanish from the poster with no word of
     * why: the line under the title shares the subtitle slot, whose own switch
     * ("Other title") starts off, and the only mention of that was one clause in
     * the field's supporting text. The field now says so in place, with the
     * action that turns the slot on.
     */
    @Test
    fun `a typed tagline says when its slot is off`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterContentControls.kt")
        assertTrue(
            "the tagline field no longer warns that Other title is off, so a line " +
                "typed there can silently never print",
            code.contains("ControlNotice(") &&
                code.contains("toggleElement(PosterElement.SUBTITLE)") &&
                code.contains("PosterElement.SUBTITLE !in state.design.visibleElements")
        )
    }

    /**
     * Clearing a synopsis override used to refill the field with the *raw* stored
     * blurb, notes and all, while the poster went on drawing the recogniser's
     * stripped body - and the field snapped to the body on the next blur. The
     * reset has to land on the one string the poster draws.
     */
    @Test
    fun `clearing a synopsis shows the story the poster draws`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterContentControls.kt")
        assertTrue(
            "clearing the synopsis no longer lands on the recogniser's stored body",
            code.contains("draft = PosterSynopsis.recognize(state.media?.synopsis).body")
        )
        assertFalse(
            "clearing the synopsis refills the field with the raw AniList blurb again",
            code.contains("draft = state.media?.synopsis.orEmpty()")
        )
    }

    /**
     * The custom size boxes hold the shape - the proportion the resolution scales
     * - not the resolved file. They were initialised from `resolvedWidth`, so a
     * 4K Custom square briefly read its file size (3840) before the effect put
     * the shape back.
     */
    @Test
    fun `the custom size boxes start from the shape`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterOutputControls.kt")
        assertTrue(
            "the custom size boxes start from the stored shape again, not the " +
                "resolved file size",
            code.contains("mutableStateOf(state.design.width.toString())") &&
                code.contains("mutableStateOf(state.design.height.toString())")
        )
        assertFalse(
            "the resolved file width is back as the boxes' first value",
            code.contains("mutableStateOf(state.design.resolvedWidth.toString())")
        )
    }

    /**
     * The rename field capped at a literal 48 while the domain stores names up to
     * MAX_TEMPLATE_NAME_LENGTH (60), so an existing name was cut on the way into
     * Rename for no rule the app had written.
     */
    @Test
    fun `the template name field uses the domain cap`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterTemplateLibrary.kt")
        assertTrue(
            "the rename field is not using MAX_TEMPLATE_NAME_LENGTH",
            code.contains("take(MAX_TEMPLATE_NAME_LENGTH)")
        )
        assertFalse(
            "the rename field is back to a hardcoded 48",
            code.contains("take(48)")
        )
    }

    /**
     * A template is a shape as well as a look, and the library said neither where
     * the row drew it (one square 64dp well for every ratio, with the poster's own
     * ratio inside it) nor what the row would do to the poster's shape (the design
     * summary named only "Custom" for a Custom template). Its miniature now fits
     * one shared frame at the plan's ratio, and the row names the ratio it brings.
     */
    @Test
    fun `template rows draw and name the poster's shape`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterTemplateLibrary.kt")
        assertTrue(
            "the template thumbnail no longer derives both sides from the plan's ratio",
            code.contains("plan.size.width * fit") &&
                code.contains("plan.size.height * fit")
        )
        assertTrue(
            "the template row no longer names the shape it applies",
            code.contains("template.design.shapeLabel")
        )
        assertFalse(
            "the template thumbnail is back to one square 64dp box for every shape",
            code.contains("size(64.dp)")
        )
    }

    /**
     * Renaming a template to a name another one already has was refused by the
     * view model with a snackbar, and the library dialog's scrim covered the
     * snackbar: the rename dialog closed and the rename appeared to do nothing.
     * The dialog has to decide it in the field, before it closes.
     */
    @Test
    fun `a taken template name is refused in the rename field`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterTemplateLibrary.kt")
        assertTrue(
            "the rename dialog no longer checks the name against the library",
            code.contains("isNameTaken = { candidate ->") &&
                code.contains("saved.name.equals(candidate, ignoreCase = true)")
        )
        assertTrue(
            "Rename can still be confirmed on a name that is already taken",
            code.contains("enabled = trimmed.isNotEmpty() && !taken")
        )
    }

    @Test
    fun `saving a template asks for but suggests a unique name`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterTemplateLibrary.kt")
        assertTrue(
            "Save current look bypasses the name dialog again",
            code.contains("onClick = { naming = state.suggestedTemplateName }") &&
                code.contains("title = \"Save template\"") &&
                code.contains("initial = suggested")
        )
        assertFalse(
            "Save current look writes a template with no chance to name it",
            code.contains("viewModel.saveAsTemplate(state.suggestedTemplateName)")
        )
    }

    /**
     * The renderer scales the canvas once and plans in design units; a spot circle
     * clipped against the canvas' raw pixel size was clipped by a rectangle that
     * had already been left behind by that transform, while the plan had the page
     * rectangle in its own units.
     */
    @Test
    fun `spot circles are clipped in design units`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/render/PosterRenderer.kt")
        assertTrue(
            "PosterCircle is clipped against canvas pixels again",
            code.contains("bounds = shape.clip")
        )
        assertFalse(
            "PosterCircle is back to the untransformed canvas rectangle",
            code.contains("bounds = Rect(0f, 0f, size.width, size.height)")
        )
    }

    @Test
    fun `the renderer applies the planner's tracking to every line`() {
        val paint = source("app/src/main/java/com/anisequel/ui/poster/render/PosterPaint.kt")
        val renderer = source("app/src/main/java/com/anisequel/ui/poster/render/PosterRenderer.kt")
        assertTrue(
            "PosterPaint no longer sets letterSpacing from tracking",
            paint.contains("letterSpacing = tracking")
        )
        assertTrue(
            "paintFor dropped the block style's tracking",
            renderer.contains("tracking = block.style.tracking")
        )
    }

    @Test
    fun `edits typed before the stored draft loads win over the draft`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterExporterViewModel.kt")
        assertTrue(
            "the initial load overwrites edits made while it was in flight",
            code.contains("if (designChanged) current.design else loadedDesign") &&
                code.contains("key in locallyEditedKeys -> current.edits") &&
                code.contains("val mergedEdits = loadedEdits + allEdits")
        )
        assertTrue(
            "flush writes untouched defaults over the stored draft",
            code.contains("if (designChanged) persistDesign(_state.value.design)") &&
                code.contains("if (key != null && key in locallyEditedKeys)")
        )
    }

    @Test
    fun `override fields stop at the domain caps`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterContentControls.kt")
        assertTrue(
            "the title field accepts past MAX_TITLE_OVERRIDE_LENGTH",
            code.contains("it.take(MAX_TITLE_OVERRIDE_LENGTH)")
        )
        assertTrue(
            "the synopsis field accepts past MAX_SYNOPSIS_OVERRIDE_LENGTH",
            code.contains("it.take(MAX_SYNOPSIS_OVERRIDE_LENGTH)")
        )
    }

    /**
     * Placement controls belong to the Text tab, not the bottom of Design.
     *
     * Alignment, spacing and text size used to be repeated behind the theme and
     * layout grids, so a reader had to scroll past ten look cards to move the
     * words - and the Design tab quietly owned settings that had nothing to do
     * with the theme. The four-tab panel keeps one owner per group of controls.
     */
    @Test
    fun `placement controls live in the Text tab`() {
        val panel = source("app/src/main/java/com/anisequel/ui/poster/PosterControlsPanel.kt")
        assertTrue(
            "the panel no longer offers the four studio pages",
            panel.contains("listOf(\"Design\", \"Text\", \"Content\", \"Output\")")
        )
        assertTrue(
            "the Text page is not wired to TextTab",
            panel.contains("1 -> TextTab(state, viewModel)")
        )
        val text = source("app/src/main/java/com/anisequel/ui/poster/PosterTextControls.kt")
        assertTrue(
            "the Text tab no longer owns alignment, spacing and text size",
            text.contains("internal fun TextTab(") &&
                text.contains("chooseAlignment") &&
                text.contains("chooseDensity") &&
                text.contains("setSpacing") &&
                text.contains("setTextScale") &&
                text.contains("setDisplayScale") &&
                text.contains("\"Reset placement\"")
        )
        val design = source("app/src/main/java/com/anisequel/ui/poster/PosterDesignControls.kt")
        assertFalse(
            "placement controls drifted back into the Design tab",
            design.contains("chooseAlignment") ||
                design.contains("chooseDensity") ||
                design.contains("setSpacing") ||
                design.contains("setTextScale") ||
                design.contains("setDisplayScale")
        )
    }

    /**
     * The gallery's detail card describes the poster the planner draws.
     *
     * A hand-written "uppercase" or "over art" label per theme is how a gallery
     * ends up advertising a treatment the theme never applies, so every trait
     * has to come from the same `posterThemeSpec` the renderer reads.
     */
    @Test
    fun `theme detail traits are read from the theme spec`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterDesignControls.kt")
        assertTrue(
            "the design tab no longer resolves the selected theme's spec",
            code.contains("posterThemeSpec(state.design.theme, accent)")
        )
        assertTrue(
            "the theme detail card no longer derives its composition traits from the spec",
            code.contains("spec.headlineOverArt") &&
                code.contains("spec.uppercaseHeadline") &&
                code.contains("spec.printsMasthead") &&
                code.contains("spec.outlinedChips") &&
                code.contains("spec.denseHeadline")
        )
        assertTrue(
            "the theme gallery and its detail card lost their tags",
            code.contains("testTag(\"poster_theme_gallery\")") &&
                code.contains("testTag(\"poster_theme_detail\")")
        )
    }

    /**
     * The saved-template library is a full-height sheet, not a capped dialog.
     *
     * It has to leave through the shared hide-then-report funnel, or Apply, Save
     * and Close would teleport the sheet away while a swipe still animates out.
     */
    @Test
    fun `the template library is a full-height sheet`() {
        val code = source("app/src/main/java/com/anisequel/ui/poster/PosterTemplateLibrary.kt")
        assertTrue(
            "the template library is no longer a Material 3 sheet with the shared state",
            code.contains("ModalBottomSheet(") &&
                code.contains("rememberFullHeightSheetState()") &&
                code.contains("rememberSheetDismissal(sheetState, onDismiss)")
        )
        assertTrue(
            "the template library lost its screen-reader tags",
            code.contains("testTag(\"poster_template_library\")") &&
                code.contains("testTag = \"poster_template_save\"") &&
                code.contains("poster_template_\${template.name}")
        )
    }

    /**
     * The poster share text mirrors the studio: a trimmed caption capped at the
     * 80-character studio limit, a blank line, then the poster details. A blank
     * caption adds no empty leading paragraph.
     */
    @Test
    fun `poster share text carries caption and details within the studio limit`() {
        val design = PosterDesign(
            theme = PosterTheme.NOIR,
            layout = PosterLayout.STACK,
            preset = PosterDimensionPreset.STORY
        )
        val size: PosterOutputSize = design.outputSize()
        val details = posterDetails("Frieren", design, size)

        assertTrue("details omit the title", details.contains("Frieren"))
        assertTrue("details omit the theme", details.contains(design.theme.label))
        assertTrue("details omit the layout", details.contains(design.layout.label))
        assertTrue("details omit the shape", details.contains(design.shapeLabel))
        assertTrue(
            "details omit the output size",
            details.contains("${size.width} × ${size.height} px")
        )

        assertEquals(
            "a blank caption left an empty paragraph before the details",
            details,
            posterShareText("Frieren", design, size, "   ")
        )
        assertEquals(
            "a typed caption was not trimmed and separated by a blank line",
            "Finished today\n\n$details",
            posterShareText("Frieren", design, size, "  Finished today  ")
        )

        val longCaption = "a".repeat(POSTER_CAPTION_LIMIT + 20)
        val limited = posterShareText("Frieren", design, size, longCaption)!!
        assertTrue(
            "the caption was not capped at POSTER_CAPTION_LIMIT",
            limited.startsWith("a".repeat(POSTER_CAPTION_LIMIT) + "\n\n")
        )
        assertFalse(
            "characters past POSTER_CAPTION_LIMIT survived",
            limited.contains("a".repeat(POSTER_CAPTION_LIMIT + 1))
        )
    }

    /**
     * The export sheet draws the real poster before export, accepts an optional
     * caption, copies details and attaches share text - without recreating the
     * render session while the caption is typed. The studio top bar resets the
     * design and offers Undo through the ViewModel.
     */
    @Test
    fun `the poster export sheet previews, captions, copies and resets with undo`() {
        val sheet = source(
            "app/src/main/java/com/anisequel/ui/poster/PosterExportSheet.kt"
        )
        assertTrue(
            "the live export preview or its planner/renderer wiring is gone",
            sheet.contains("testTag(\"poster_export_preview\")") &&
                sheet.contains("PosterPlanner(composition).plan()") &&
                sheet.contains("drawPoster(plan)")
        )
        assertTrue(
            "the export sheet lost its caption field or studio limit",
            sheet.contains("testTag(\"poster_caption_field\")") &&
                sheet.contains("POSTER_CAPTION_LIMIT")
        )
        assertTrue(
            "the Copy details action or its Copied state is gone",
            sheet.contains("testTag(\"poster_copy_details_button\")") &&
                sheet.contains("ClipData.newPlainText") &&
                sheet.contains("\"Copied\"")
        )
        assertTrue(
            "sharing no longer attaches the caption-plus-details text",
            sheet.contains("session.share(shareText)") &&
                sheet.contains("text = shareText")
        )
        assertFalse(
            "the render session is rebuilt while the caption is typed",
            sheet.contains("remember(composition, outputSize, baseName, caption)")
        )

        val studio = source(dialog)
        assertTrue(
            "the studio top bar lost the Reset design action",
            studio.contains("testTag(\"poster_reset_design\")") &&
                studio.contains("AppVectorIcons.Restore")
        )
        assertTrue(
            "Reset design does not offer an Undo that restores the design",
            studio.contains("viewModel.resetDesign()") &&
                studio.contains("SnackbarResult.ActionPerformed") &&
                studio.contains("viewModel.restoreDesign(previous)") &&
                // Undo also restores the template marker resetDesign cleared.
                studio.contains("viewModel.restoreActiveTemplate(previousTemplateId)")
        )
        val viewModel = source(
            "app/src/main/java/com/anisequel/ui/poster/PosterExporterViewModel.kt"
        )
        assertTrue(
            "the view model lost resetDesign/restoreDesign",
            viewModel.contains("fun resetDesign()") &&
                viewModel.contains("fun restoreDesign(design: PosterDesign)")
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
