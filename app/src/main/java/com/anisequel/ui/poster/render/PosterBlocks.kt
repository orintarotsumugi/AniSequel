package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterTheme
import kotlin.math.max

/**
 * The blocks a poster is made of, measured and placed but never painted.
 *
 * A layout is a sequence of these at a y cursor, which is why five compositions can
 * share all of the type and chip work. Each one returns the height it took, and
 * returns it *before* drawing, because there is no drawing to do here: the whole
 * file is arithmetic over [PosterText]. That is the difference that matters - the
 * same call used to return the height of what it had just painted at the cursor,
 * so a layout asking "does this fit" had to paint it and rewind.
 */
internal class PosterLayoutKit(
    internal val scene: PosterScene,
    internal val planner: PosterPlanner
) {
    private val palette = scene.palette
    internal val content = planner.content
    private val align = planner.alignment

    val width: Float = scene.width
    val height: Float = scene.height
    val margin: Float = scene.margin
    val gutter: Float = scene.gutter
    val columnLeft: Float = scene.columnLeft
    val columnWidth: Float = scene.columnWidth

    val ratio: Float = scene.ratio
    val wide: Boolean = scene.wide
    val landscape: Boolean = scene.landscape
    val showsTitle: Boolean = content.title != null
    val showsArt: Boolean = content.wantsArt

    companion object {
        /** The y below which nothing may be placed, the page's own margin included. */
        fun floorOf(height: Float, margin: Float): Float = height - margin
    }

    // ---------------------------------------------------------------------------
    // Headline
    // ---------------------------------------------------------------------------

    /**
     * The title, with the theme's own case, reduced until it fits [maxLines].
     *
     * The old version wrapped whatever it was given and let the layout find out how
     * tall it had turned out; a five-line headline then pushed everything under it
     * past the trim. Here the size is fitted to the line budget first, so the
     * headline's height is a number the layout can plan around.
     */
    fun title(
        left: Float,
        top: Float,
        width: Float,
        size: Float,
        maxLines: Int = 3,
        minSize: Float = size * 0.42f,
        color: Color = palette.ink,
        /** Whether the size may be reduced to fit, or must stay as asked. */
        fit: Boolean = true
    ): Float {
        val text = content.title ?: return 0f
        val fitted = if (fit) {
            PosterText.fitSize(
                text = text,
                styleAt = { planner.display(it) },
                maxWidth = width,
                maxLines = maxLines,
                maxSize = size,
                minSize = minSize
            )
        } else {
            size
        }
        // Fitting only measures; the block is reserved and placed once, here.
        val layout = PosterText.layout(text, planner.display(fitted), width, maxLines, planner.alignment)
        planner.measure(PosterBlock.TITLE, text, planner.display(fitted), width, maxLines, color)
        planner.place(PosterBlock.TITLE, layout, left, top)
        scene.claim(PosterRegion.TITLE, layout.boundsAt(left, top))
        return planner.heightOf(layout)
    }

    /** The alternate spelling, one quiet step under the title. */
    fun subtitle(
        left: Float,
        top: Float,
        width: Float,
        size: Float = 27f,
        color: Color = palette.inkMuted
    ): Float {
        val text = content.subtitle ?: return 0f
        val style = planner.body(size)
        val layout = planner.measure(PosterBlock.SUBTITLE, text, style, width, 2, color)
        planner.place(PosterBlock.SUBTITLE, layout, left, top)
        scene.claim(PosterRegion.SUBTITLE, layout.boundsAt(left, top))
        return planner.heightOf(layout)
    }

    /** The "TV · 12 eps · Spring 2023" running line. */
    fun meta(
        left: Float,
        top: Float,
        width: Float,
        exclude: Set<PosterElement> = emptySet(),
        maxLines: Int = 2,
        size: Float = 24f,
        color: Color = palette.inkMuted
    ): Float {
        val text = content.metaLine(exclude)
        if (text.isBlank()) return 0f
        val style = planner.label(size, tight = planner.spec.id == PosterTheme.MINIMAL)
        val layout = planner.measure(PosterBlock.META, text, style, width, maxLines, color)
        planner.place(PosterBlock.META, layout, left, top)
        scene.claim(PosterRegion.META, layout.boundsAt(left, top))
        return planner.heightOf(layout)
    }

    /**
     * The score and the episode count, in one row, as every layout draws them.
     *
     * ## Why this is one call and not two per layout
     *
     * The two blocks sit in the same row on every poster, and the six call sites had
     * drifted: two drew the score and never the count, one left the count in the
     * metadata run, and each set the score at a different size - so the same title's
     * score was 54, 58, 64, 72 and 92 pixels depending on the layout the reader
     * happened to pick. Sharing the row is what makes "the count is beside the
     * score" a fact about the poster rather than about one layout.
     *
     * ## Why the row measures both before it places either
     *
     * The count is placed from the right edge of the column, so the question is
     * whether the score reaches it. When it does, the count takes its own line under
     * the score rather than being dropped: the number a reader came for is the last
     * thing that should disappear when a poster gets narrow.
     */
    fun scoreRow(
        left: Float,
        top: Float,
        width: Float,
        size: Float = 76f,
        /** Off for the one layout that prints the count somewhere else. */
        withEpisodes: Boolean = true
    ): Float {
        val score = content.score
        val rank = content.rank
        val count = if (withEpisodes) content.episodeCount else null
        if (score == null && rank == null && count == null) return 0f
        val scoreBlock = measureScore(left, top, width, size, score, rank)
        val countBlock = if (count != null) measureEpisode(count, size * 0.58f) else null

        var cursor = top
        if (scoreBlock != null) {
            planner.place(PosterBlock.SCORE_VALUE, scoreBlock.value, left, cursor)
            cursor += planner.heightOf(scoreBlock.value)
            scoreBlock.label?.let {
                planner.place(PosterBlock.SCORE_LABEL, it, left, cursor + 2f)
                cursor += planner.heightOf(it) + 2f
            }
            scoreBlock.rank?.let {
                planner.place(PosterBlock.RANK, it, left, cursor + 2f)
                cursor += planner.heightOf(it) + 2f
            }
        }
        var rowHeight = cursor - top
        if (countBlock != null) {
            val besideScore = scoreBlock == null || scoreBlock.widest + countBlock.width + 16f <= width
            if (besideScore) {
                val countLeft = if (scoreBlock == null) {
                    when (align) {
                        PosterBlockAlign.START -> left
                        PosterBlockAlign.CENTER -> left + (width - countBlock.width) / 2f
                        PosterBlockAlign.END -> left + width - countBlock.width
                    }
                } else {
                    left + width - countBlock.width
                }
                val countTop = top + (planner.heightOf(scoreBlock?.value ?: countBlock.value) - countBlock.height) / 2f
                placeEpisode(countBlock, countLeft, countTop.coerceAtLeast(top))
                rowHeight = maxOf(rowHeight, countBlock.height + (countTop.coerceAtLeast(top) - top))
            } else {
                // No room for both on one line: the count takes its own line under the
                // score rather than being dropped, and it is the score that gives way.
                val gap = 10f
                placeEpisode(countBlock, left, cursor + gap)
                rowHeight = cursor - top + gap + countBlock.height
            }
            cursor = top + rowHeight
        }
        // The region is the score's row: a count standing alone under a hidden score
        // is measured and placed, but it does not claim the score's name.
        if (scoreBlock != null) {
            scene.claim(PosterRegion.SCORE_ROW, Rect(left, top, left + width, cursor))
        }
        return rowHeight
    }

    private fun placeEpisode(block: EpisodeBlocks, left: Float, top: Float) {
        planner.place(PosterBlock.EPISODE_VALUE, block.value, left, top)
        planner.place(PosterBlock.EPISODE_LABEL, block.label, left, top + block.value.style.lineHeight + 2f)
        episodeEffect(scene, block, left, top, planner.design.episodeEffect, palette)

    }

    /** The score alone, for the layout that prints the count in its own rail. */
    fun score(left: Float, top: Float, width: Float, size: Float = 54f): Float {
        val block = measureScore(left, top, width, size, content.score, content.rank) ?: return 0f
        planner.place(PosterBlock.SCORE_VALUE, block.value, left, top)
        var cursor = top + planner.heightOf(block.value) + 2f
        if (block.label != null) {
            planner.place(PosterBlock.SCORE_LABEL, block.label, left, cursor)
            cursor += planner.heightOf(block.label) + 2f
        }
        if (block.rank != null) {
            planner.place(PosterBlock.RANK, block.rank, left, cursor)
            cursor += planner.heightOf(block.rank)
        }
        scene.claim(PosterRegion.SCORE_ROW, Rect(left, top, left + width, cursor))
        return cursor - top
    }

    private class MeasuredScore(
        val value: PosterTextLayout,
        val label: PosterTextLayout?,
        val rank: PosterTextLayout?,
        val widest: Float
    )

    private fun measureScore(
        left: Float,
        top: Float,
        width: Float,
        size: Float,
        score: String?,
        rank: String?
    ): MeasuredScore? {
        if (score == null && rank == null) return null
        // The score cluster's own width, measured from its three lines.
        //
        // Each line used to be laid out against the whole column, so every line's
        // bounds claimed the column's full width - and the episode label standing
        // at the column's right edge was therefore *inside* the score value's
        // bounds, which is how a narrow poster printed the count through the
        // score. The cluster takes the widest of its lines as its slot: the value,
        // its label and the rank share that slot's left edge, and the slot ends
        // where the widest line ends.
        val valueStyle = planner.display(size, weight = 700)
        val labelStyle = planner.label(size * 0.24f)
        val rankStyle = planner.label(size * 0.29f)
        val widest = maxOf(
            if (score != null) PosterText.measure(score, valueStyle) else 0f,
            if (score != null) PosterText.measure("Score", labelStyle) else 0f,
            if (rank != null) PosterText.measure(rank, rankStyle) else 0f
        ).coerceAtMost(width).coerceAtLeast(1f)
        val value = if (score != null) {
            planner.measure(PosterBlock.SCORE_VALUE, score, valueStyle, widest, 1, palette.accent)
        } else {
            planner.measure(PosterBlock.SCORE_VALUE, "", planner.display(size), widest, 1, palette.accent)
        }
        val label = if (score != null) {
            planner.measure(PosterBlock.SCORE_LABEL, "Score", labelStyle, widest, 1, palette.inkMuted)
        } else {
            null
        }
        val rankLayout = if (rank != null) {
            planner.measure(PosterBlock.RANK, rank, rankStyle, widest, 1, palette.accent)
        } else {
            null
        }
        return MeasuredScore(value, label, rankLayout, widest)
    }

    private fun measureEpisode(count: String, size: Float): EpisodeBlocks {
        // The count's own width, for the same reason as the score cluster's: laid
        // out against the page width, the count's bounds ran from wherever it
        // stood to past the right edge, through the score above it and off the
        // poster entirely on a centre- or end-aligned design. Value and label
        // share the widest one's slot and nothing more.
        val valueStyle = planner.display(size, weight = 700)
        val labelStyle = planner.label(size * 0.4f)
        val widest = maxOf(
            PosterText.measure(count, valueStyle),
            PosterText.measure("Episodes", labelStyle)
        ).coerceAtLeast(1f)
        val value = planner.measure(
            PosterBlock.EPISODE_VALUE,
            count,
            valueStyle,
            widest,
            1,
            content.episodeInk
        )
        val label = planner.measure(
            PosterBlock.EPISODE_LABEL,
            "Episodes",
            labelStyle,
            widest,
            1,
            palette.inkMuted
        )
        return EpisodeBlocks(value, label, content.episodeInk)
    }

    // ---------------------------------------------------------------------------
    // Story
    // ---------------------------------------------------------------------------

    /**
     * The story, in the room between [top] and [bottom].
     *
     * The line count is decided by the measured line height, not by a nominal
     * estimate: a story set taller than the estimate used to run straight on under
     * the genres, and nothing clipped it - it was drawn on top of them.
     */
    fun synopsis(
        left: Float,
        top: Float,
        width: Float,
        bottom: Float,
        maxLines: Int = 6,
        size: Float = 30f,
        color: Color = palette.inkMuted
    ): Float {
        val text = content.synopsis ?: return 0f
        val style = planner.body(size)
        val room = bottom - top
        if (room <= 0f) return 0f
        val affordable = (room / style.lineHeight).toInt()
        if (affordable <= 0) return 0f
        val lines = minOf(maxLines, affordable)
        val layout = planner.measure(PosterBlock.SYNOPSIS, text, style, width, lines, color)
        planner.place(PosterBlock.SYNOPSIS, layout, left, top)
        scene.claim(PosterRegion.SYNOPSIS, layout.boundsAt(left, top))
        return planner.heightOf(layout)
    }

    // ---------------------------------------------------------------------------
    // Chips, crew and the reader's own lines
    // ---------------------------------------------------------------------------

    /**
     * Filled or outlined genre chips, wrapped to [width].
     *
     * [bottom] is the trim nothing may cross: a chip row that does not fit whole
     * is not drawn at all, because half a row of genres at the page's edge read
     * as a printing error rather than a cropped list. The row's height is known
     * from the wrap before anything is placed, so the check costs no drawing.
     * The default is the page height for the callers on a rail of known height
     * only - every column caller passes its floor explicitly.
     */
    fun genres(left: Float, top: Float, width: Float, size: Float = 21f, bottom: Float = scene.height): Float {
        val genres = content.genres
        if (genres.isEmpty() || top >= bottom) return 0f
        val rows = chipRowsHeightFor(width, genres, size)
        if (rows > bottom - top) return 0f
        val height = chips(left, top, width, genres, size)
        scene.claim(PosterRegion.GENRES, Rect(left, top, left + width, top + height))
        return height
    }

    /**
     * A row of chips, wrapped to [width].
     *
     * Every chip's box is measured before the row's alignment is decided, so a row
     * that does not fit the column moves to the next line whole rather than being
     * split across two.
     */
    fun chips(left: Float, top: Float, width: Float, labels: List<String>, size: Float = 21f): Float {
        val padH = 17f
        val padV = 9f
        val gap = 8f
        val rowGap = 8f
        val style = planner.label(size, tight = true)
        val measured = labels.mapIndexed { index, label ->
            val layout = PosterText.layout(label, style, width, 1, PosterBlockAlign.CENTER)
            MeasuredChip(
                layout = layout,
                label = label,
                printed = layout.lines.firstOrNull()?.text ?: label,
                textWidth = layout.width,
                width = layout.width + padH * 2f,
                height = layout.style.lineHeight + padV * 2f,
                index = index
            )
        }
        val rows = mutableListOf<MutableList<MeasuredChip>>()
        var row = mutableListOf<MeasuredChip>()
        var rowWidth = 0f
        measured.forEach { chip ->
            val next = if (row.isEmpty()) chip.width else rowWidth + gap + chip.width
            if (row.isNotEmpty() && next > width) {
                rows += row
                row = mutableListOf()
                rowWidth = 0f
            }
            row += chip
            rowWidth = if (row.size == 1) chip.width else rowWidth + gap + chip.width
        }
        if (row.isNotEmpty()) rows += row
        var cursor = top
        rows.forEach { chips ->
            val chipsWidth = chips.sumOf { it.width.toDouble() }.toFloat() + gap * (chips.size - 1)
            var chipLeft = when (align) {
                PosterBlockAlign.START -> left
                PosterBlockAlign.CENTER -> left + (width - chipsWidth) / 2f
                PosterBlockAlign.END -> left + width - chipsWidth
            }
            val chipHeight = chips.maxOf { it.height }
            chips.forEach { chip ->
                val look = chipStyle(chip, chipHeight)
                scene.add(
                    PosterChip(
                        rect = Rect(chipLeft, cursor, chipLeft + chip.width, cursor + chip.height),
                        fill = look.background,
                        outline = look.outline,
                        corner = look.corner
                    )
                )
                // A chip's label is centred in its own box, never in the column.
                planner.placeChipLabel(
                    text = chip.label,
                    printed = chip.printed,
                    style = chip.layout.style,
                    x = chipLeft + (chip.width - chip.textWidth) / 2f,
                    top = cursor + (chip.height - chip.layout.style.lineHeight) / 2f,
                    color = look.ink
                )
                chipLeft += chip.width + gap
            }
            cursor += chipHeight + rowGap
        }
        return (cursor - top - rowGap).coerceAtLeast(0f)
    }

    /**
     * How tall [labels] wrapped to [width] at [size] will be, measured.
     *
     * The same wrap [chips] performs, without placing any of it - the question a
     * layout asks before it decides whether the row fits above its floor.
     */
    fun chipRowsHeightFor(width: Float, labels: List<String>, size: Float): Float {
        if (labels.isEmpty()) return 0f
        val style = planner.label(size, tight = true)
        val padH = 34f
        val gap = 8f
        val rowHeight = style.lineHeight + 18f
        var rows = 1
        var rowWidth = 0f
        labels.forEach { label ->
            val chipWidth = PosterText.measure(label, style) + padH
            val next = if (rowWidth == 0f) chipWidth else rowWidth + gap + chipWidth
            if (rowWidth > 0f && next > width) {
                rows++
                rowWidth = chipWidth
            } else {
                rowWidth = next
            }
        }
        return rows * rowHeight + (rows - 1) * 8f
    }

    private class MeasuredChip(
        val layout: PosterTextLayout,
        val label: String,
        /** The label after the style's own case, which is what gets measured. */
        val printed: String,
        val textWidth: Float,
        val width: Float,
        val height: Float,
        val index: Int
    )

    private class ChipStyle(val background: Color, val outline: Color, val corner: Float, val ink: Color = Color.Unspecified)

    /**
     * How one chip is filled, inked and rounded for the current theme.
     *
     * It used to be five `when`s over the theme sitting inline in the draw loop, so
     * six themes' rules were spread over eighty lines and two of them disagreed
     * about whether the chip was a printed one. That question is answered once here.
     */
    private fun chipStyle(chip: MeasuredChip, chipHeight: Float): ChipStyle {
        // Zine prints its genres as alternating solid and knocked-out fields, like a
        // second pass of ink.
        val printed = chip.index % 2 == 0
        return when (planner.spec.id) {
            PosterTheme.COLORFUL -> {
                val background = if (printed) palette.accent else mixColors(palette.paper, palette.accent, 0.30f)
                ChipStyle(background, Color.Transparent, chipHeight / 2f, readableInk(background))
            }
            PosterTheme.MAGAZINE -> ChipStyle(palette.paper, palette.ink, 0f, palette.ink)
            PosterTheme.CINEMATIC -> ChipStyle(Color.Black.copy(alpha = 0.25f), palette.accent, 2f, palette.ink)
            PosterTheme.MINIMAL -> ChipStyle(Color.Transparent, palette.hairline, 3f, palette.ink)
            // On black a genre is a hairline outline rather than a fill: a row of solid
            // chips was the one place Noir picked up a second colour.
            PosterTheme.NOIR -> ChipStyle(Color.Transparent, palette.hairline, chipHeight / 2f, palette.ink)
            PosterTheme.ZINE -> ChipStyle(
                // Knocked out of the solid field, printed in the clear one.
                background = if (printed) palette.accent else Color.Transparent,
                outline = if (printed) Color.Transparent else palette.ink.copy(alpha = 0.5f),
                corner = 0f,
                ink = if (printed) palette.accentInk else palette.ink
            )
        }
    }

    /** The studio and the two crew credits, as small label/value pairs. */
    fun credits(left: Float, top: Float, width: Float, bottom: Float): Float {
        val credits = content.credits
        if (credits.isEmpty()) return 0f
        var cursor = top
        credits.forEachIndexed { index, (label, value) ->
            val labelLayout = PosterText.layout(label, planner.label(15f), width, 1, align)
            val valueLayout = PosterText.layout(value, planner.body(22f), width, 1, align)
            val blockHeight = labelLayout.height + 2f + valueLayout.height + 10f
            // Every credit, including the first: the first one overflowing was
            // drawn past the trim whole, value and all, on a short page.
            if (cursor + blockHeight > bottom) return cursor - top
            planner.placeRepeated(PosterBlock.CREDIT_LABEL, labelLayout, left, cursor, palette.accent)
            cursor += planner.heightOf(labelLayout) + 2f
            planner.placeRepeated(PosterBlock.CREDIT_VALUE, valueLayout, left, cursor, palette.ink)
            cursor += planner.heightOf(valueLayout) + 10f
        }
        scene.claim(PosterRegion.CREDITS, Rect(left, top, left + width, cursor))
        return cursor - top
    }

    /**
     * The reader's own lines.
     *
     * The accent rule on the left is deliberate: custom text is not metadata, and a
     * block that looked exactly like the story would read as something AniList said.
     * The rule is the one difference that survives every theme. A line is placed
     * whole or not at all, because a line drawn past the trim was clipped in half by
     * the bitmap and by nothing at all on the preview.
     */
    fun customTexts(left: Float, top: Float, width: Float, bottom: Float, size: Float = 23f): Float {
        val texts = content.customTexts
        if (texts.isEmpty()) return 0f
        val rule = 14f
        val inner = width - rule
        val style = planner.body(size)
        var cursor = top
        texts.forEachIndexed { index, custom ->
            // One line per reader note, so this block repeats by design and is laid out
            // here instead of being reserved in the plan's block table.
            val layout = PosterText.layout(custom.text, style, inner, 3, align)
            val blockHeight = layout.height
            // Every note, including the first, for the same reason as the credits:
            // a whole-line-or-nothing rule that exempted the first line was a
            // rule the shortest pages broke first.
            if (cursor + blockHeight > bottom) return cursor - top
            val blockLeft = when (align) {
                PosterBlockAlign.START -> left + rule
                PosterBlockAlign.CENTER -> left + (width - inner) / 2f + rule
                PosterBlockAlign.END -> left + width - inner
            }
            val lineX = PosterText.alignedX(blockLeft, inner, layout.width, align)
            scene.add(PosterRect(Rect(lineX - rule, cursor + 5f, lineX - rule + 3f, cursor + 5f + style.lineHeight * 0.8f), palette.accent))
            planner.placeRepeated(PosterBlock.CUSTOM_TEXT, layout, blockLeft, cursor, palette.ink)
            cursor += blockHeight + 11f
        }
        scene.claim(PosterRegion.CUSTOM_TEXT, Rect(left, top, left + width, cursor))
        return cursor - top
    }

    /**
     * A title with no picture still gets a picture's slot.
     *
     * The layout names the region, so a poster's stand-in is where its artwork would
     * have been rather than an assumption about which corner is free.
     */
    fun artSlot(region: PosterRegion, rect: Rect, corner: Float = 0f, alpha: Float = 1f, banner: Boolean = false, focusY: Float = 0.45f) {
        scene.claim(region, rect)
        scene.art(rect, corner, alpha, focusY, banner)
    }

    fun hasArt(banner: Boolean = false): Boolean = scene.image(banner) != null
}

/**
 * The episode count and its label, measured once.
 *
 * The count is not a score: it is set at the same size but in the ink the reader
 * chose for it, and the two blocks travel together - labelling one without the
 * other was the row that printed a bare number at the page edge.
 */
internal class EpisodeBlocks(
    val value: PosterTextLayout,
    val label: PosterTextLayout,
    /** The number's own ink, which the effect is drawn in. */
    val ink: Color
) {
    val width: Float = maxOf(value.width, label.width)
    val height: Float = value.height + 2f + label.height
}


/**
 * The effect drawn behind the episode number.
 *
 * A poster is shared to places this app cannot see, so an effect that *is* the
 * legibility - a cut-out number, a stroke-only number - would be unreadable
 * wherever the background matched the stroke. Every effect here is decoration under
 * fully drawn type, which is also why none of them has a size preset: a bigger
 * number re-flows the row and pushes the story down on every poster but the one the
 * reader was looking at.
 */
internal fun episodeEffect(
    scene: PosterScene,
    block: EpisodeBlocks,
    left: Float,
    top: Float,
    effect: PosterEpisodeEffect,
    palette: PosterPaletteSpec
) {
    val boxWidth = block.width
    val box = Rect(left, top, left + boxWidth, top + block.value.style.lineHeight)
    val ink: Color = block.ink
    when (effect) {
        PosterEpisodeEffect.NONE -> Unit
        PosterEpisodeEffect.SWATCH -> scene.add(
            PosterChip(
                rect = Rect(box.left - 26f, box.top - 10f, box.right + 26f, box.bottom + 10f),
                fill = palette.accent.copy(alpha = 0.22f),
                outline = null,
                corner = (box.height + 20f) / 2f
            )
        )
        PosterEpisodeEffect.OUTLINE -> scene.add(
            PosterChip(
                rect = Rect(box.left + 4f, box.top + 4f, box.right + 4f, box.bottom + 4f),
                fill = ink.copy(alpha = 0.14f),
                outline = ink.copy(alpha = 0.30f),
                corner = 12f,
                outlineWidth = 2f
            )
        )
        PosterEpisodeEffect.GLOW -> {
            scene.add(
                PosterChip(
                    rect = Rect(box.left - 26f, box.top - 26f, box.right + 26f, box.bottom + 26f),
                    fill = ink.copy(alpha = 0.18f),
                    outline = null,
                    corner = box.height / 2f + 26f
                )
            )
            scene.add(
                PosterChip(
                    rect = Rect(box.left - 13f, box.top - 13f, box.right + 13f, box.bottom + 13f),
                    fill = ink.copy(alpha = 0.12f),
                    outline = null,
                    corner = box.height / 2f + 13f
                )
            )
        }
    }
}

/** The block's own bounds inside the column it was placed in. */
internal fun PosterTextLayout.boundsAt(left: Float, top: Float): Rect =
    Rect(left, top, left + maxWidth, top + height)

/**
 * The headline, its story-note and its numbers, as a block anchored to a footline.
 *
 * Spotlight places this against the bottom of the frame, and needs its height
 * *before* it places it, so the story above it can be given the room that is left
 * rather than the room it would have liked. Measuring the block twice - once for the
 * height, once for the placement - is the point: this is arithmetic, and there is no
 * canvas to be careful of.
 */
internal fun PosterLayoutKit.bottomBlockHeight(
    width: Float,
    titleSize: Float,
    titleLines: Int,
    metaSize: Float,
    scoreSize: Float,
    storySize: Float
): Float {
    // Gap for gap the mirror of bottomBlock below: 4 after the title, then each
    // block's before-gap, its measured height and its after-gap. The previous
    // pair disagreed by some 36 units - the height was measured with one set of
    // gaps and placed with another - so the anchored block always ended lower
    // than its anchor arithmetic promised, into the bottom margin.
    var total = titleHeight(width, titleLines, titleSize) + 4f
    val subtitle = subtitleHeight(width, storySize * 1.1f)
    if (subtitle > 0f) total += 2f + subtitle + 6f
    val meta = metaHeight(width, metaSize)
    if (meta > 0f) total += 6f + meta + 10f
    val score = scoreRowHeight(width, scoreSize)
    if (score > 0f) total += 14f + score + 14f
    return total
}

internal fun PosterLayoutKit.bottomBlock(
    left: Float,
    top: Float,
    width: Float,
    titleSize: Float,
    titleLines: Int,
    ink: Color,
    mutedInk: Color,
    accent: Color,
    scoreSize: Float,
    metaSize: Float
): Float {
    var y = top
    y += title(left, y, width, size = titleSize, maxLines = titleLines, color = ink) + 4f
    val subtitle = subtitle(left, y + 2f, width, color = mutedInk)
    if (subtitle > 0f) y += subtitle + 6f
    val meta = meta(left, y + 6f, width, size = metaSize, color = mutedInk)
    if (meta > 0f) y += meta + 10f
    val score = scoreRow(left, y + 14f, width, size = scoreSize)
    if (score > 0f) y += score + 14f
    return y - top
}

/** How tall the headline will be once fitted to [width] and [maxLines]. */
internal fun PosterLayoutKit.titleHeight(width: Float, maxLines: Int, size: Float): Float {
    val text = content.title ?: return 0f
    val fitted = PosterText.fitSize(text, { planner.display(it) }, width, maxLines, size, size * 0.42f)
    return PosterText.layout(text, planner.display(fitted), width, maxLines).height
}

/** The story's first two lines, held back so a fitted headline leaves them room. */
internal fun PosterLayoutKit.storyReserve(storySize: Float): Float =
    if (content.synopsis != null) planner.body(storySize).lineHeight * 2f else 0f

/**
 * How tall the whole headline block will be at [lines] title lines: title,
 * second line, meta line and score row, each with the gap the layout places
 * around it. One shared measurement so Stack and Split cannot drift from
 * what they place - a measured height that disagrees with the placed one is
 * the old probe bug in arithmetic form.
 */
internal fun PosterLayoutKit.headlineHeight(
    width: Float,
    lines: Int,
    titleSize: Float,
    scoreSize: Float,
    scoreGapBefore: Float,
    scoreGapAfter: Float
): Float {
    var total = titleHeight(width, lines, titleSize) + 4f
    val subtitle = subtitleHeight(width, 27f)
    if (subtitle > 0f) total += 2f + subtitle + 8f
    val meta = metaHeight(width, 24f)
    if (meta > 0f) total += 6f + meta + 16f
    val score = scoreRowHeight(width, scoreSize)
    if (score > 0f) total += scoreGapBefore + score + scoreGapAfter
    return total
}

internal fun PosterLayoutKit.subtitleHeight(width: Float, size: Float): Float {
    val text = content.subtitle ?: return 0f
    return PosterText.layout(text, planner.body(size), width, 2).height
}

internal fun PosterLayoutKit.metaHeight(width: Float, size: Float): Float {
    val text = content.metaLine()
    if (text.isBlank()) return 0f
    return PosterText.layout(text, planner.label(size, tight = planner.spec.id == PosterTheme.MINIMAL), width, 2).height
}

/** How tall the score row will be, measured: the count may take its own line. */
internal fun PosterLayoutKit.scoreRowHeight(width: Float, size: Float): Float {
    val score = content.score
    val rank = content.rank
    val count = content.episodeCount
    if (score == null && rank == null && count == null) return 0f
    var height = 0f
    if (score != null) {
        height += PosterText.layout(score, planner.display(size, weight = 700), width, 1).height
        height += 2f + PosterText.layout("Score", planner.label(size * 0.24f), width, 1).height
        rank?.let { height += 2f + PosterText.layout(it, planner.label(size * 0.29f), width, 1).height }
    } else if (rank != null) {
        height += PosterText.layout(rank, planner.label(size * 0.29f), width, 1).height
    }
    if (count != null) {
        val countHeight = 2f + PosterText.layout(count, planner.display(size * 0.58f, weight = 700), width, 1).height +
            PosterText.layout("Episodes", planner.label(size * 0.232f), width, 1).height
        // The same widest-line measure the placement makes its beside/under
        // decision with (see measureScore): the height estimate and the placed
        // row must agree, or the story below is reserved for a row that then
        // takes its own line and runs under it.
        val scoreWidth = maxOf(
            if (score != null) PosterText.measure(score, planner.display(size, weight = 700)) else 0f,
            if (score != null) PosterText.measure("Score", planner.label(size * 0.24f)) else 0f,
            if (rank != null) PosterText.measure(rank, planner.label(size * 0.29f)) else 0f
        )
        val countWidth = maxOf(
            PosterText.measure(count, planner.display(size * 0.58f, weight = 700)),
            PosterText.measure("Episodes", planner.label(size * 0.232f))
        )
        // Beside the score when both fit on the row, under it when they do not - the
        // same decision the placement makes, made here from the same measurements.
        height = if (score == null || scoreWidth + countWidth + 16f <= width) {
            maxOf(height, countHeight)
        } else {
            height + 10f + countHeight
        }
    }
    return height
}

/** The kicker: a small accent tick and one wide-tracked line. */
internal fun PosterLayoutKit.kicker(left: Float, top: Float, width: Float, text: String, color: Color): Float {
    if (text.isBlank()) return 0f
    val tick = 28f
    val gap = 10f
    val style = planner.label(19f)
    val layout = PosterText.layout(text, style, width - tick - gap, 1)
    val atEnd = planner.alignment == PosterBlockAlign.END
    planner.measure(PosterBlock.KICKER, text, style, width - tick - gap, 1, color)
    planner.placeDrawn(
        block = PosterBlock.KICKER,
        layout = layout,
        start = if (atEnd) left + width - tick - gap - layout.width else left + tick + gap,
        top = top,
        color = color
    )
    val tickX = if (atEnd) left + width - tick else left
    scene.add(PosterRect(Rect(tickX, top + 7f, tickX + tick, top + 9f), color))
    return maxOf(layout.height, 20f)
}
