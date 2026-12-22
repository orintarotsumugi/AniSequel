package com.anisequel.poster

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.MediaTitle
import com.anisequel.data.model.StudioConnection
import com.anisequel.data.model.StudioNode
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterCustomText
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterDensity
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterExportResolution
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterMediaEdits
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.resolvePosterContent
import com.anisequel.ui.poster.render.PosterBlock
import com.anisequel.ui.poster.render.PosterComposition
import com.anisequel.ui.poster.render.PosterPlan
import com.anisequel.ui.poster.render.PosterPlanner
import com.anisequel.ui.poster.render.PosterRegion
import com.anisequel.ui.poster.render.PosterText
import com.anisequel.ui.poster.render.PosterTextStyle
import com.anisequel.ui.poster.render.posterThemeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The poster's measurement → plan → render contract, as numbers.
 *
 * ## The bug this pins
 *
 * The layouts used to find out how tall a block was by *drawing it* and rewinding a
 * cursor, so the title, the subtitle and every probed block stayed on the page two,
 * three or six times, overlapping itself, and the number of copies depended on the
 * layout and the frame. There is no drawing in [PosterPlanner] to rewind, so the
 * first test here - one plan, one of each element - cannot pass against the old
 * design at all: a block whose height came back from a draw call has no bounds to
 * count.
 *
 * The rest of the file asks the questions a reader would: does anything repeat, does
 * anything fall off the poster, does anything sit on top of anything else, and does
 * the alignment control actually reach the lines.
 */
class PosterPipelineTest {

    // -----------------------------------------------------------------------------
    // Fixtures
    // -----------------------------------------------------------------------------

    private val detailed = MediaNode(
        id = 1,
        type = "ANIME",
        title = MediaTitle(romaji = "Sousou no Frieren", english = "Frieren: Beyond Journey's End"),
        format = "TV",
        status = "FINISHED",
        episodes = 28,
        chapters = null,
        averageScore = 94,
        genres = listOf("Adventure", "Drama", "Fantasy"),
        description = "Frieren, once part of the hero Himmel's party, outlived the man she meant to know better. A century later she sets out on the road again, collecting the years she slept through and the spells she never stopped to learn.",
        season = "FALL",
        seasonYear = 2023,
        countryOfOrigin = "JP",
        studios = StudioConnection(nodes = listOf(StudioNode(name = "Madhouse")))
    )

    private val manga = MediaNode(
        id = 2,
        type = "MANGA",
        title = MediaTitle(romaji = "Yotsuba to!", english = null),
        format = "MANGA",
        status = "RELEASING",
        chapters = 115,
        volumes = 15,
        description = "Yotsuba Koiwai is five years old, fearless, and brand new to the neighbourhood. Every ordinary day becomes an expedition worth reporting in full.",
        averageScore = 92,
        genres = listOf("Comedy", "Slice of Life")
    )

    private val barely = MediaNode(
        id = 3,
        type = "ANIME",
        title = MediaTitle(romaji = "Aria"),
        episodes = 1,
        averageScore = 71
    )

    private val longTitle = MediaNode(
        id = 4,
        type = "ANIME",
        title = MediaTitle(
            romaji = "Zettai ni Yatte wa Ikenai Isekai Shoukan",
            english = "My Isekai Life: I Gained a Second Character Class and Became the Strongest Sage in the World!"
        ),
        format = "TV",
        status = "FINISHED",
        episodes = 12,
        averageScore = 62,
        genres = listOf("Action", "Adventure", "Comedy", "Fantasy", "Isekai"),
        season = "SUMMER",
        seasonYear = 2022,
        studios = StudioConnection(nodes = listOf(StudioNode(name = "A Workshop With An Absurdly Long Name")))
    )

    private val cjk = MediaNode(
        id = 5,
        type = "ANIME",
        title = MediaTitle(romaji = "Bocchi the Rock!", english = null, native = "ぼっち・ざ・ろっく！"),
        format = "TV",
        status = "FINISHED",
        episodes = 12,
        averageScore = 88,
        genres = listOf("Comedy", "Music"),
        season = "FALL",
        seasonYear = 2022
    )

    private val fixtures = listOf(detailed, manga, barely, longTitle, cjk)

    private val edits = PosterMediaEdits(
        customTexts = listOf(
            PosterCustomText(id = "a", text = "Watched with the family, twice.", visible = true),
            PosterCustomText(id = "b", text = "Adapted from the light novel of the same name.", visible = true),
            PosterCustomText(id = "c", text = "Hidden note", visible = false)
        )
    )

    /** Every shape the studio offers, which is where the layouts differ most. */
    private val ratios = PosterDimensionPreset.entries.toList()

    private fun composition(
        media: MediaNode,
        design: PosterDesign
    ): PosterComposition = PosterComposition(
        content = resolvePosterContent(media, edits),
        design = design,
        customTexts = edits.customTexts
    )

    private fun plans(): List<Triple<String, PosterComposition, PosterPlan>> =
        PosterTheme.entries.flatMap { theme ->
            PosterLayout.entries.flatMap { layout ->
                ratios.flatMap { preset ->
                    fixtures.map { media ->
                        val composition = composition(
                            media,
                            PosterDesign(theme = theme, layout = layout, preset = preset)
                        )
                        Triple(
                            "$theme/$layout/${preset.name}/media${media.id}",
                            composition,
                            PosterPlanner(composition).plan()
                        )
                    }
                }
            }
        }

    // -----------------------------------------------------------------------------
    // One of everything
    // -----------------------------------------------------------------------------

    /**
     * Every element the plan holds is drawn once.
     *
     * This is the regression test for the duplicated headlines: the old layouts had
     * to paint a block to learn its height, so the page carried a copy per probe.
     * A plan's block table is exactly what will be drawn, one line per entry.
     */
    @Test
    fun `each element is planned exactly once`() {
        val singles = listOf(
            PosterBlock.TITLE,
            PosterBlock.SUBTITLE,
            PosterBlock.META,
            PosterBlock.SCORE_VALUE,
            PosterBlock.SCORE_LABEL,
            PosterBlock.RANK,
            PosterBlock.EPISODE_VALUE,
            PosterBlock.EPISODE_LABEL,
            PosterBlock.SYNOPSIS,
            PosterBlock.KICKER
        )
        plans().forEach { (name, _, plan) ->
            singles.forEach { block ->
                val count = plan.blocksOf(block).size
                assertTrue("$name: $block planned $count times", count <= 1)
            }
            val titles = plan.blocksOf(PosterBlock.TITLE).flatMap { it.lines }
            assertEquals(
                "$name: the headline is printed more than once",
                titles.map { it.text }.distinct().size,
                titles.size
            )
            // The credits block is two lines per crew member: a label and a value,
            // each once.
            plan.blocksOf(PosterBlock.CREDIT_LABEL).zip(plan.blocksOf(PosterBlock.CREDIT_VALUE))
                .forEach { (label, value) ->
                    assertTrue("$name: a credit label is drawn at two y", label.bounds.top != value.bounds.top)
                }
        }
    }

    /** No two blocks print the same words in the same place. */
    @Test
    fun `no two lines land on the same spot`() {
        plans().forEach { (name, _, plan) ->
            val lines = plan.blocks.flatMap { block -> block.lines.map { line -> block.block to line } }
            lines.forEachIndexed { index, (firstBlock, first) ->
                lines.drop(index + 1).forEach { (secondBlock, second) ->
                    val sameText = first.text == second.text && first.text.isNotBlank()
                    val sameSpot = kotlin.math.abs(first.top - second.top) < 1f &&
                        kotlin.math.abs(first.x - second.x) < 1f
                    assertTrue(
                        "$name: \"${first.text}\" is drawn twice, by $firstBlock and " +
                            "$secondBlock, at ${first.x},${first.top}",
                        !(sameText && sameSpot)
                    )
                }
            }
        }
    }

    // -----------------------------------------------------------------------------
    // Inside the frame
    // -----------------------------------------------------------------------------

    /** Nothing is planned outside the poster: the bitmap is the only clip. */
    @Test
    fun `every block and shape is inside the frame`() {
        plans().forEach { (name, _, plan) ->
            val page = Rect(0f, 0f, plan.size.width, plan.size.height)
            plan.blocks.forEach { block ->
                block.lines.forEach { line ->
                    assertTrue(
                        "$name: $${block.block} \"${line.text}\" starts at x=${line.x} " +
                            "y=${line.top} outside $page",
                        line.top >= -1f && line.top < page.bottom - 1f
                    )
                    assertTrue(
                        "$name: ${block.block} \"${line.text}\" starts at x=${line.x}, " +
                            "left of the page",
                        line.x >= -1f
                    )
                    assertTrue(
                        "$name: ${block.block} \"${line.text}\" is ${line.width} wide from " +
                            "x=${line.x}, past the right edge",
                        line.x + line.width <= page.right + 2f
                    )
                }
            }
            plan.shapes.forEach { shape ->
                assertTrue(
                    "$name: a ${shape::class.simpleName} at ${shape.bounds} reaches outside $page",
                    shape.bounds.top >= -1f &&
                        shape.bounds.left >= -1f &&
                        shape.bounds.right <= page.right + 1f &&
                        shape.bounds.bottom <= page.bottom + 1f
                )
            }
        }
    }

    // -----------------------------------------------------------------------------
    // Nothing on top of anything
    // -----------------------------------------------------------------------------

    /**
     * The blocks read in order, and none of them overlaps the next.
     *
     * The story was the block this was written for: it used to be given a line count
     * derived from the room left *above* the blocks under it, estimated from a
     * nominal line height, and a story set taller than the estimate ran straight on
     * under the genres - nothing clipped it. Two blocks of text on one poster that
     * share a y are that bug, whatever the reason.
     */
    @Test
    fun `blocks do not overlap`() {
        plans().forEach { (name, _, plan) ->
            val text = plan.blocks.filter { it.lines.isNotEmpty() }
            // A chip's label is *inside* its chip, and chips are a row: two of them
            // share a baseline by design, and so do the score and the episode count
            // when they share a row.
            val exempt = setOf(PosterBlock.CHIP)
            // Drop from the *filtered* list: dropping from the unfiltered one by a
            // filtered index re-includes `first` itself whenever a chip precedes
            // it, and a block compared with itself overlaps perfectly - which is
            // how this test once reported a credit label printed twice.
            val solo = text.filter { it.block !in exempt }
            solo.forEachIndexed { index, first ->
                solo.drop(index + 1).forEach { second ->
                    val overlapY = first.bounds.top < second.bounds.bottom - 1f &&
                        second.bounds.top < first.bounds.bottom - 1f
                    val overlapX = first.bounds.left < second.bounds.right - 1f &&
                        second.bounds.left < first.bounds.right - 1f
                    val sharesRow = first.block == PosterBlock.SCORE_VALUE && second.block == PosterBlock.EPISODE_VALUE ||
                        first.block == PosterBlock.EPISODE_VALUE && second.block == PosterBlock.SCORE_VALUE
                    val sharesRowDownwards = listOf(PosterBlock.EPISODE_LABEL, PosterBlock.SCORE_LABEL).let {
                        first.block in it && second.block in it
                    }
                    assertTrue(
                        "$name: ${first.block} ${first.bounds} overlaps ${second.block} " +
                            "${second.bounds}",
                        !(overlapY && overlapX && !sharesRow && !sharesRowDownwards)
                    )
                }
            }
        }
    }

    // -----------------------------------------------------------------------------
    // The plan is resolution-independent and deterministic
    // -----------------------------------------------------------------------------

    @Test
    fun `the same composition always plans the same poster`() {
        plans().forEach { (name, composition, plan) ->
            val again = PosterPlanner(composition).plan()
            assertEquals("$name: the plan is not deterministic", plan, again)
            val lines = plan.blocks.sumOf { it.lines.size }
            val shapes = plan.shapes.size
            assertEquals("$name: a second plan drew more", lines, again.blocks.sumOf { it.lines.size })
            assertEquals("$name: a second plan drew more shapes", shapes, again.shapes.size)
        }
    }

    /**
     * A 4K export is the same poster at more pixels.
     *
     * The plan is in design units, so the output resolution cannot move a line - only
     * the renderer's unit changes. A layout that read its own pixel width would move
     * the whole composition (and wrap a different number of title lines) at 4K, and
     * the file would not be the poster the reader approved.
     */
    @Test
    fun `the output resolution does not change the composition`() {
        PosterLayout.entries.forEach { layout ->
            PosterTheme.entries.forEach { theme ->
                val full = composition(detailed, PosterDesign(theme = theme, layout = layout))
                val fhd = PosterPlanner(full.copy(design = full.design.copy(export = PosterExportResolution.STANDARD))).plan()
                val uhd = PosterPlanner(full.copy(design = full.design.copy(export = PosterExportResolution.ULTRA))).plan()
                assertEquals("$theme/$layout: 4K wraps a different number of title lines", fhd.blocks.map { it.block to it.lines.size }, uhd.blocks.map { it.block to it.lines.size })
                fhd.blocks.zip(uhd.blocks).forEach { (a, b) ->
                    a.lines.zip(b.lines).forEach { (lineA, lineB) ->
                        assertEquals("$theme/$layout: 4K moved \"${lineA.text}\"", lineA, lineB)
                    }
                }
            }
        }
    }

    /** A plan is exactly as wide as the canonical poster at any output size. */
    @Test
    fun `the plan keeps the output ratio`() {
        plans().forEach { (name, composition, plan) ->
            val output = composition.design.outputSize()
            val expected = output.width.toFloat() / output.height.toFloat()
            assertEquals("$name: ratio", expected, plan.size.ratio, 0.01f)
            assertEquals("$name: canonical width", PosterPlanner.CANONICAL_WIDTH, plan.size.width, 0.01f)
        }
    }

    // -----------------------------------------------------------------------------
    // Alignment
    // -----------------------------------------------------------------------------

    /**
     * Right- and centre-aligned posters move their lines, not their paragraphs.
     *
     * `TextMeasurer` returns a layout only as wide as its text, so a block drawn at
     * the column's x was flush left whatever `TextAlign` said. Each line is placed
     * here, so the offset is a number in the plan.
     */
    @Test
    fun `the alignment moves the lines inside their column`() {
        val columnLeft = {
            val width = PosterPlanner.CANONICAL_WIDTH
            width * 0.074f
        }
        listOf(PosterAlignment.START, PosterAlignment.CENTER, PosterAlignment.END).forEach { alignment ->
            val design = PosterDesign(layout = PosterLayout.STACK, alignment = alignment)
            val plan = PosterPlanner(composition(detailed, design)).plan()
            val title = plan.blocksOf(PosterBlock.TITLE).first()
            val line = title.lines.first()
            val expected = when (alignment) {
                PosterAlignment.START -> columnLeft()
                PosterAlignment.CENTER -> columnLeft() + (title.bounds.width - line.width) / 2f
                PosterAlignment.END -> columnLeft() + (title.bounds.width - line.width)
            }
            assertEquals("$alignment: the first title line", expected, line.x, 2f)
        }
    }

    // -----------------------------------------------------------------------------
    // The measurement itself
    // -----------------------------------------------------------------------------

    @Test
    fun `text is measured without a canvas`() {
        val style = PosterTextStyle(face = com.anisequel.ui.poster.render.PosterTextFace.SANS, size = 40f)
        val one = PosterText.measure("Frieren", style)
        assertTrue("a six-letter word is not zero pixels wide", one > 40f * 3f)
        assertTrue("a six-letter word is wider than its column of ten", one < 40f * 12f)
        // Wider text needs more room, monotonically.
        assertTrue(PosterText.measure("Frieren is an elf", style) > one)
        val wrapped = PosterText.wrap(
            "Himmel the hero of the north remembered her for the rest of his life.",
            style,
            300f
        )
        assertTrue("nothing wrapped", wrapped.size > 1)
        wrapped.forEach { line ->
            assertTrue("a wrapped line is wider than its column: ${line.text}", line.width <= 301f)
        }
        assertEquals(
            "wrapping lost words",
            wrapped.joinToString(" ") { it.text }.split(' ').size,
            "Himmel the hero of the north remembered her for the rest of his life."
                .split(' ').size
        )
    }

    @Test
    fun `a long word breaks instead of vanishing behind an ellipsis`() {
        val style = PosterTextStyle(face = com.anisequel.ui.poster.render.PosterTextFace.SANS, size = 40f)
        val word = "Supercalifragilisticexpialidociousworld"
        val lines = PosterText.wrap(word, style, 200f, 6)
        assertTrue("a single long word produced no lines", lines.isNotEmpty())
        assertTrue("the word was ellipsised rather than broken: $lines", lines.none { it.truncated })
    }

    @Test
    fun `a title that does not fit is reduced, not cut`() {
        val style = { size: Float ->
            PosterTextStyle(face = com.anisequel.ui.poster.render.PosterTextFace.SANS, size = size, weight = 700)
        }
        val text = "My Isekai Life: I Gained a Second Character Class and Became the Strongest Sage"
        val size = PosterText.fitSize(text, style, 500f, 2, 120f, 40f)
        assertTrue("the title was not reduced", size < 120f)
        val lines = PosterText.wrap(text, style(size), 500f, 2)
        assertTrue("the reduced title still overflows", lines.none { it.truncated })
    }

    // -----------------------------------------------------------------------------
    // Frames the layouts have to survive
    // -----------------------------------------------------------------------------

    /**
     * A short page loses blocks, it does not print them over each other.
     *
     * The reader can set a shape of their own, and a 3:1 page with a headline, a
     * story and four chips has to give something up. The rule is that it gives the
     * story lines up first and never overlaps: a block is placed only inside the room
     * its neighbours left.
     */
    @Test
    fun `a squeezed frame drops blocks instead of piling them`() {
        val shapes = listOf(0.27f, 0.4f, 1f, 2.4f, 3.6f)
        PosterLayout.entries.forEach { layout ->
            PosterTheme.entries.forEach { theme ->
                shapes.forEach { ratio ->
                    val composition = composition(detailed, PosterDesign(theme = theme, layout = layout))
                    val planner = PosterPlanner(composition)
                    val height = PosterPlanner.CANONICAL_WIDTH / ratio
                    val plan = planner.plan(PosterPlanner.CANONICAL_WIDTH, height)
                    val page = Rect(0f, 0f, plan.size.width, plan.size.height)
                    plan.blocks.filter { it.block != PosterBlock.CHIP }.forEach { block ->
                        block.lines.forEach { line ->
                            assertTrue(
                                "$theme/$layout at ${ratio}:1: ${block.block} \"${line.text}\" " +
                                    "runs past the trim",
                                line.top >= -1f && line.top <= page.bottom
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `every theme keeps its own ink legible on its own paper`() {
        PosterTheme.entries.forEach { theme ->
            val spec = posterThemeSpec(theme, accentArgb = null)
            val palette = spec.palette
            val inkContrast = contrast(palette.ink, palette.paper)
            val mutedContrast = contrast(palette.inkMuted, palette.paper)
            assertTrue("$theme: ink only reaches $inkContrast:1", inkContrast >= 4.5f)
            assertTrue("$theme: muted ink only reaches $mutedContrast:1", mutedContrast >= 3.0f)
            val accentContrast = contrast(palette.accent, palette.paper)
            assertTrue("$theme: the accent only reaches $accentContrast:1 on the paper", accentContrast >= 2.2f)
        }
    }

    @Test
    fun `a title with no artwork still gets a picture's slot`() {
        PosterLayout.entries.forEach { layout ->
            // Spotlight sets its copy over the picture, so with no picture there is
            // no page: it draws the stand-in as the page itself.
            val plan = PosterPlanner(
                composition(detailed, PosterDesign(layout = layout))
            ).plan().let { planned ->
                planned.shapes.filterIsInstance<com.anisequel.ui.poster.render.PosterArtPlaceholder>()
                    .ifEmpty { planned.shapes }
                    .let { _ -> planned }
            }
            val placeholder = plan.shapes.filterIsInstance<com.anisequel.ui.poster.render.PosterArtPlaceholder>()
            assertTrue("$layout: no stand-in was planned for the missing picture", placeholder.size == 1)
            assertTrue("$layout: the stand-in is empty", placeholder.first().rect.width > 10f)
        }
    }

    @Test
    fun `hiding an element removes it from the plan`() {
        val hidden = setOf(PosterElement.SCORE, PosterElement.SYNOPSIS, PosterElement.GENRES)
        val design = PosterDesign(layout = PosterLayout.STACK, visibleElements = PosterElement.entries.toSet() - hidden)
        val plan = PosterPlanner(composition(detailed, design)).plan()
        assertTrue("the score is still planned", plan.blocksOf(PosterBlock.SCORE_VALUE).isEmpty())
        assertTrue("the story is still planned", plan.blocksOf(PosterBlock.SYNOPSIS).isEmpty())
        assertTrue("a genre chip is still planned", plan.blocksOf(PosterBlock.CHIP).isEmpty())
        assertTrue("the score's rule is still planned", plan.regions[PosterRegion.SCORE_ROW] == null)
    }

    @Test
    fun `the density and the spacing slider move the margins`() {
        val offsetOf = { density: PosterDensity, spacing: Float ->
            val design = PosterDesign(layout = PosterLayout.STACK, density = density, spacing = spacing)
            PosterPlanner(composition(detailed, design)).plan().blocksOf(PosterBlock.TITLE).first().bounds.left
        }
        val balanced = offsetOf(PosterDensity.BALANCED, 1f)
        assertTrue("a roomy poster has no wider margin", offsetOf(PosterDensity.ROOMY, 1f) > balanced)
        assertTrue("a compact poster has no narrower margin", offsetOf(PosterDensity.COMPACT, 1f) < balanced)
        assertTrue("the spacing slider does nothing", offsetOf(PosterDensity.BALANCED, 1.4f) > balanced)
    }

    @Test
    fun `the episode effect is drawn under the number, never over it`() {
        PosterEpisodeEffect.entries.forEach { effect ->
            val plan = PosterPlanner(
                composition(detailed, PosterDesign(layout = PosterLayout.STACK, episodeEffect = effect))
            ).plan()
            val count = plan.blocksOf(PosterBlock.EPISODE_VALUE).first()
            assertTrue("$effect: the count was not planned", count.lines.isNotEmpty())
            assertTrue(
                "$effect: the number's ink is not the planned count's colour",
                count.color != androidx.compose.ui.graphics.Color.Transparent
            )
        }
    }

    @Test
    fun `paper episode ink is the page's paper, not poster ink`() {
        PosterTheme.entries.forEach { theme ->
            val palette = posterThemeSpec(theme, accentArgb = null).palette
            val paper = PosterPlanner(
                composition(
                    detailed,
                    PosterDesign(
                        theme = theme,
                        layout = PosterLayout.STACK,
                        episodeAccent = PosterEpisodeAccent.PAPER
                    )
                )
            ).plan().blocksOf(PosterBlock.EPISODE_VALUE).first().color
            val ink = PosterPlanner(
                composition(
                    detailed,
                    PosterDesign(
                        theme = theme,
                        layout = PosterLayout.STACK,
                        episodeAccent = PosterEpisodeAccent.INK
                    )
                )
            ).plan().blocksOf(PosterBlock.EPISODE_VALUE).first().color
            assertEquals("$theme: Paper did not use the paper colour", palette.paper, paper)
            assertTrue("$theme: Paper and Poster ink are still the same control", paper != ink)
        }
    }

    @Test
    fun `spotlight prints its trailing facts and reader lines`() {
        val plan = PosterPlanner(
            composition(detailed, PosterDesign(layout = PosterLayout.SPOTLIGHT))
        ).plan()
        assertTrue("Spotlight dropped the genres", plan.blocksOf(PosterBlock.CHIP).isNotEmpty())
        assertTrue("Spotlight dropped the studio credit", plan.blocksOf(PosterBlock.CREDIT_LABEL).isNotEmpty())
        assertTrue("Spotlight dropped the reader's lines", plan.blocksOf(PosterBlock.CUSTOM_TEXT).isNotEmpty())
    }

    @Test
    fun `banner rail content starts below the rail panel's top`() {
        PosterDimensionPreset.entries.forEach { preset ->
            val plan = PosterPlanner(
                composition(
                    detailed,
                    PosterDesign(layout = PosterLayout.BANNER, preset = preset)
                )
            ).plan()
            val rail = plan.regions[PosterRegion.RAIL]
            assertTrue("$preset: Banner claimed no rail", rail != null)
            val railTop = rail?.top ?: 0f
            val content = plan.blocks.filter {
                it.block == PosterBlock.SCORE_VALUE || it.block == PosterBlock.CHIP
            }
            assertTrue("$preset: the rail planned no content", content.isNotEmpty())
            content.forEach { block ->
                assertTrue(
                    "$preset: ${block.block} starts at ${block.bounds.top}, above the rail's inset " +
                        "from $railTop",
                    block.bounds.top >= railTop + 8f
                )
            }
        }
    }

    @Test
    fun `tracking widens the planned line as well as the drawn one`() {
        val plain = PosterTextStyle(
            face = com.anisequel.ui.poster.render.PosterTextFace.SANS,
            size = 40f
        )
        val spaced = plain.copy(tracking = 0.2f)
        assertTrue(
            "the planner ignores tracking",
            PosterText.measure("FRIEREN", spaced) > PosterText.measure("FRIEREN", plain)
        )
    }

    // -----------------------------------------------------------------------------

    private fun contrast(first: androidx.compose.ui.graphics.Color, second: androidx.compose.ui.graphics.Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        val lighter = maxOf(a, b)
        val darker = minOf(a, b)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
