package com.anisequel.ui.poster

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterTheme
import kotlin.math.roundToInt

/**
 * The poster's small, reusable drawing pieces.
 *
 * A layout is a sequence of these calls at an x/y cursor, which is why the four
 * layouts can share all of the type and chip work without sharing their
 * composition. Each returns the height it occupied, so a layout can decide what
 * still fits without measuring anything twice.
 */
internal fun PosterFrame.measurePosterText(
    text: String,
    style: TextStyle,
    maxWidth: Float,
    maxLines: Int = Int.MAX_VALUE,
    align: PosterAlignment = design.alignment
): TextLayoutResult = measurer.measure(
    text = AnnotatedString(text),
    style = style.copy(textAlign = align.toTextAlign()),
    overflow = TextOverflow.Ellipsis,
    maxLines = maxLines,
    constraints = Constraints(maxWidth = maxWidth.roundToInt().coerceAtLeast(1))
)

/**
 * Where a measured block starts inside the slot `x .. x + width`.
 *
 * `TextMeasurer.measure` returns a layout only as wide as its *text*, so a
 * `TextAlign.End` inside it aligns the glyphs to the right of a box that is already
 * exactly the width of the glyphs - which is to say it does nothing. Every
 * right- or centre-aligned block on the poster therefore drew flush left, and the
 * alignment control was a switch that only changed wrapped paragraphs.
 *
 * The kicker and the chip rows had each noticed this and pushed their own x by
 * hand; this is the same correction for the blocks that had not.
 */
internal fun PosterFrame.alignedX(layout: TextLayoutResult, x: Float, width: Float): Float {
    val slack = (width - layout.size.width).coerceAtLeast(0f)
    return when (design.alignment) {
        PosterAlignment.START -> x
        PosterAlignment.CENTER -> x + slack / 2f
        PosterAlignment.END -> x + slack
    }
}

internal fun PosterAlignment.toTextAlign(): TextAlign = when (this) {
    PosterAlignment.START -> TextAlign.Start
    PosterAlignment.CENTER -> TextAlign.Center
    PosterAlignment.END -> TextAlign.End
}

/** Draws the title, with the theme's own case and face. */
internal fun DrawScope.drawPosterTitle(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    baseSize: Float,
    maxLines: Int = 4
): Float {
    if (!frame.shows(PosterElement.TITLE)) return 0f
    val title = frame.content.title.takeIf { it.isNotBlank() && it != "Unknown Title" } ?: return 0f
    val uppercase = frame.design.theme == PosterTheme.CINEMATIC ||
        frame.design.theme == PosterTheme.COLORFUL
    val style = frame.typography.display(baseSize * frame.unit).copy(
        color = frame.palette.ink,
        letterSpacing = if (uppercase) (baseSize * frame.unit * 0.015f).sp else
            androidx.compose.ui.unit.TextUnit.Unspecified
    )
    val layout = frame.measurePosterText(
        text = if (uppercase) title.uppercase(java.util.Locale.ROOT) else title,
        style = style,
        maxWidth = width,
        maxLines = maxLines
    )
    drawPosterText(layout, frame.alignedX(layout, x, width), y)
    return layout.size.height.toFloat()
}

/** The alternate spelling, one quiet step below the title. */
internal fun DrawScope.drawPosterSubtitle(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float
): Float {
    if (!frame.shows(PosterElement.TITLE)) return 0f
    val subtitle = frame.content.subtitle ?: frame.content.nativeTitle ?: return 0f
    val style = frame.typography.italicBody(27f * frame.unit).copy(
        color = frame.palette.inkMuted
    )
    val layout = frame.measurePosterText(subtitle, style, width, maxLines = 2)
    drawPosterText(layout, frame.alignedX(layout, x, width), y)
    return layout.size.height.toFloat()
}

/** The "TV · 12 eps · Spring 2023" running line. */
internal fun DrawScope.drawPosterMeta(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    exclude: Set<PosterElement> = emptySet(),
    maxLines: Int = 2
): Float {
    val text = frame.metaLine(exclude)
    if (text.isBlank()) return 0f
    val style = frame.typography.label(24f * frame.unit).copy(
        color = frame.palette.inkMuted,
        letterSpacing = (if (frame.design.theme == PosterTheme.MINIMAL) {
            1.2f * frame.unit
        } else {
            2.4f * frame.unit
        }).sp
    )
    val layout = frame.measurePosterText(
        text = if (frame.design.theme == PosterTheme.MAGAZINE) text else text.uppercase(),
        style = style,
        maxWidth = width,
        maxLines = maxLines
    )
    drawPosterText(layout, frame.alignedX(layout, x, width), y)
    return layout.size.height.toFloat()
}

/** The story. [maxLines] is the layout's decision about how much room is left. */
internal fun DrawScope.drawPosterSynopsis(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    maxLines: Int,
    baseSize: Float = 30f
): Float {
    if (!frame.shows(PosterElement.SYNOPSIS) || maxLines <= 0) return 0f
    val synopsis = frame.content.synopsis ?: return 0f
    val style = frame.typography.body(baseSize * frame.unit).copy(
        color = frame.palette.inkMuted
    )
    val layout = frame.measurePosterText(synopsis, style, width, maxLines = maxLines)
    drawPosterText(layout, frame.alignedX(layout, x, width), y)
    return layout.size.height.toFloat()
}

/** A large score and, under it, the ranking when both are available. */
internal fun DrawScope.drawPosterScore(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    baseSize: Float = 76f
): Float {
    val score = frame.scoreText()
    val rank = frame.rankText()
    if (score == null && rank == null) return 0f
    var cursor = y
    if (score != null) {
        val style = frame.typography.display(baseSize * frame.unit).copy(
            color = frame.palette.accent,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
        )
        val layout = frame.measurePosterText(score, style, width, maxLines = 1)
        drawPosterText(layout, frame.alignedX(layout, x, width), cursor)
        cursor += layout.size.height.toFloat()
        val labelStyle = frame.typography.label(18f * frame.unit).copy(
            color = frame.palette.inkMuted
        )
        val label = frame.measurePosterText("SCORE", labelStyle, width, maxLines = 1)
        drawPosterText(label, frame.alignedX(label, x, width), cursor)
        cursor += label.size.height.toFloat() + 4f * frame.unit
    }
    if (rank != null) {
        val style = frame.typography.label(22f * frame.unit).copy(
            color = frame.palette.accent
        )
        val layout = frame.measurePosterText(rank, style, width, maxLines = 1)
        drawPosterText(layout, frame.alignedX(layout, x, width), cursor)
        cursor += layout.size.height.toFloat()
    }
    return cursor - y
}

/** Filled or outlined genre chips, wrapped to [width]. */
internal fun DrawScope.drawPosterGenres(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float
): Float {
    if (!frame.shows(PosterElement.GENRES)) return 0f
    val genres = frame.content.genres
    if (genres.isEmpty()) return 0f
    return drawPosterChips(frame, genres, x, y, width)
}

/** The studio and the two crew credits, as small label/value pairs. */
internal fun DrawScope.drawPosterCredits(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float
): Float {
    val credits = frame.credits()
    if (credits.isEmpty()) return 0f
    var cursor = y
    credits.forEach { (label, value) ->
        val labelStyle = frame.typography.label(17f * frame.unit).copy(
            color = frame.palette.accent
        )
        val labelLayout = frame.measurePosterText(
            label.uppercase(),
            labelStyle,
            width,
            maxLines = 1
        )
        drawPosterText(labelLayout, frame.alignedX(labelLayout, x, width), cursor)
        cursor += labelLayout.size.height.toFloat() + 2f * frame.unit
        val valueStyle = frame.typography.body(24f * frame.unit).copy(
            color = frame.palette.ink
        )
        val valueLayout = frame.measurePosterText(value, valueStyle, width, maxLines = 1)
        drawPosterText(valueLayout, frame.alignedX(valueLayout, x, width), cursor)
        cursor += valueLayout.size.height.toFloat() + 12f * frame.unit
    }
    return cursor - y
}

/**
 * The reader's own lines.
 *
 * The accent rule on the left is deliberate: custom text is not metadata, and a
 * block that looks exactly like the synopsis would read as something AniList
 * said. The rule is the one visual difference that survives every theme.
 */
internal fun DrawScope.drawPosterCustomTexts(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    maxLines: Int = 3,
    /**
     * The last y a line may reach, or `MAX_VALUE` when the caller has no floor.
     *
     * A line is drawn whole or not at all: the old version drew every line it was
     * given, so a long synopsis plus six of the reader's own lines put the last
     * ones below the edge of the image, where they were clipped in half by the
     * bitmap and by nothing in particular on the preview.
     */
    bottom: Float = Float.MAX_VALUE
): Float {
    val texts = frame.visibleCustomTexts
    if (texts.isEmpty() || maxLines <= 0) return 0f
    var cursor = y
    val style = frame.typography.body(24f * frame.unit).copy(
        color = frame.palette.ink
    )
    for (custom in texts) {
        val layout = frame.measurePosterText(
            custom.text,
            style,
            width - 16f * frame.unit,
            maxLines = maxLines
        )
        val height = layout.size.height.toFloat()
        if (cursor + height > bottom) break
        // The rule travels with its line: with the text right-aligned, a tick left
        // at the column's edge would point at nothing.
        val lineX = frame.alignedX(layout, x + 16f * frame.unit, width - 16f * frame.unit)
        drawRect(
            color = frame.palette.accent,
            topLeft = Offset(lineX - 16f * frame.unit, cursor + 4f * frame.unit),
            size = Size(3f * frame.unit, 20f * frame.unit)
        )
        drawPosterText(layout, lineX, cursor)
        cursor += height + 12f * frame.unit
    }
    return cursor - y
}

/** A small accent tick followed by the uppercased kicker text. */
internal fun DrawScope.drawPosterKicker(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    text: String
): Float {
    if (text.isBlank()) return 0f
    val tickWidth = 28f * frame.unit
    val style = frame.typography.label(19f * frame.unit).copy(
        color = frame.palette.accent
    )
    val layout = frame.measurePosterText(
        text.uppercase(),
        style,
        width - tickWidth - 10f * frame.unit,
        maxLines = 1,
        align = PosterAlignment.START
    )
    val atEnd = frame.design.alignment == PosterAlignment.END
    val tickX = if (atEnd) x + width - tickWidth else x
    drawRect(
        color = frame.palette.accent,
        topLeft = Offset(tickX, y + 7f * frame.unit),
        size = Size(tickWidth, 2f * frame.unit)
    )
    val textX = if (atEnd) {
        x + width - tickWidth - 10f * frame.unit - layout.size.width
    } else {
        x + tickWidth + 10f * frame.unit
    }
    drawPosterText(layout, textX, y)
    return maxOf(layout.size.height.toFloat(), 20f * frame.unit)
}

private data class MeasuredChip(
    val layout: TextLayoutResult,
    val width: Float,
    val height: Float,
    val index: Int
)

/** How one genre chip is filled, inked and rounded for the current theme. */
private data class ChipStyle(
    val background: Color,
    val ink: Color,
    val corner: Float
)

/**
 * A chip's look, decided in one place.
 *
 * It used to be five `when`s over the theme sitting inline in the draw loop -
 * background, ink, corner, outline, and the alternating print colour - which meant
 * six themes' rules were spread over an 80-line loop and adding one meant editing a
 * branch in each. Two of them disagreed: Zine's ink and its outline both branched on
 * whether the chip was a printed (even) one, and that question is answered once here.
 */
private fun chipStyle(frame: PosterFrame, chip: MeasuredChip): ChipStyle {
    val palette = frame.palette
    // Zine prints its genres as alternating solid and knocked-out fields, like a
    // second pass of ink. Everything else is either a fill or an outline.
    val printed = chip.index % 2 == 0
    return when (frame.design.theme) {
        PosterTheme.COLORFUL -> {
            val background = if (printed) palette.accent
            else mix(palette.paper, palette.accent, 0.30f)
            ChipStyle(background = background, ink = readableInk(background), corner = chip.height / 2f)
        }
        PosterTheme.MAGAZINE -> ChipStyle(palette.paper, palette.ink, 0f)
        PosterTheme.CINEMATIC -> ChipStyle(Color.Black.copy(alpha = 0.25f), palette.ink, 2f * frame.unit)
        PosterTheme.MINIMAL -> ChipStyle(Color.Transparent, palette.ink, 3f * frame.unit)
        // On black a genre is a hairline outline rather than a fill: a row of solid
        // chips was the one place Noir picked up a second colour.
        PosterTheme.NOIR -> ChipStyle(Color.Transparent, palette.ink, chip.height / 2f)
        PosterTheme.ZINE -> ChipStyle(
            background = if (printed) palette.accent else Color.Transparent,
            // Knocked out of the solid field, printed in the black one.
            ink = if (printed) palette.accentInk else palette.ink,
            corner = 0f
        )
    }
}

/** The chip's edge, transparent when the fill is already its own outline. */
private fun chipOutline(frame: PosterFrame, chip: MeasuredChip): Color {
    val palette = frame.palette
    return when (frame.design.theme) {
        PosterTheme.MINIMAL -> palette.hairline
        PosterTheme.CINEMATIC -> palette.accent.copy(alpha = 0.45f)
        PosterTheme.MAGAZINE -> palette.ink
        PosterTheme.COLORFUL -> Color.Transparent
        PosterTheme.NOIR -> palette.hairline
        // Only the knocked-out chips need an edge; a solid one is its own outline.
        PosterTheme.ZINE -> if (chip.index % 2 == 0) Color.Transparent else
            palette.ink.copy(alpha = 0.5f)
    }
}

private fun DrawScope.drawPosterChips(
    frame: PosterFrame,
    labels: List<String>,
    x: Float,
    y: Float,
    width: Float
): Float {
    val unit = frame.unit
    val paddingH = 17f * unit
    val paddingV = 9f * unit
    val gap = 8f * unit
    val rowGap = 8f * unit
    val style = frame.typography.label(21f * unit).copy(
        color = Color.Unspecified,
        letterSpacing = (0.4f * unit).sp
    )
    val measured = labels.mapIndexed { index, label ->
        val layout = frame.measurer.measure(
            text = AnnotatedString(label),
            style = style
        )
        MeasuredChip(
            layout = layout,
            width = layout.size.width + paddingH * 2f,
            height = layout.size.height + paddingV * 2f,
            index = index
        )
    }
    val rows = mutableListOf<MutableList<MeasuredChip>>()
    var current = mutableListOf<MeasuredChip>()
    var currentWidth = 0f
    measured.forEach { chip ->
        val nextWidth = if (current.isEmpty()) chip.width else currentWidth + gap + chip.width
        if (current.isNotEmpty() && nextWidth > width) {
            rows += current
            current = mutableListOf()
            currentWidth = 0f
        }
        current += chip
        currentWidth = if (current.size == 1) chip.width else currentWidth + gap + chip.width
    }
    if (current.isNotEmpty()) rows += current

    var cursor = y
    rows.forEach { row ->
        val rowWidth = row.sumOf { it.width.toDouble() }.toFloat() + gap * (row.size - 1)
        var chipX = when (frame.design.alignment) {
            PosterAlignment.START -> x
            PosterAlignment.CENTER -> x + (width - rowWidth) / 2f
            PosterAlignment.END -> x + width - rowWidth
        }
        row.forEach { chip ->
            val style = chipStyle(frame, chip)
            if (style.background != Color.Transparent) {
                drawRoundRect(
                    color = style.background,
                    topLeft = Offset(chipX, cursor),
                    size = Size(chip.width, chip.height),
                    cornerRadius = CornerRadius(style.corner, style.corner)
                )
            }
            val outline = chipOutline(frame, chip)
            if (outline != Color.Transparent) {
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(chipX, cursor),
                    size = Size(chip.width, chip.height),
                    cornerRadius = CornerRadius(style.corner, style.corner),
                    style = Stroke(width = 1.1f * unit)
                )
            }
            val textX = chipX + (chip.width - chip.layout.size.width) / 2f
            val textY = cursor + (chip.height - chip.layout.size.height) / 2f
            drawPosterText(chip.layout, textX, textY, color = style.ink)
            chipX += chip.width + gap
        }
        cursor += row.maxOf { it.height } + rowGap
    }
    return (cursor - y - rowGap).coerceAtLeast(0f)
}

/**
 * A full-width column used by the layouts that read top-to-bottom.
 *
 * The cursor is the whole point: a poster has one fixed frame, and every block
 * has to know where the previous one ended before it can decide whether the
 * synopsis has room for four lines or one.
 */
internal class PosterColumn(
    private val scope: DrawScope,
    private val frame: PosterFrame,
    private val x: Float,
    private val width: Float,
    private val gap: Float,
    startY: Float
) {
    var y: Float = startY
        private set

    fun title(baseSize: Float, maxLines: Int = 4) {
        val height = with(scope) { drawPosterTitle(frame, x, y, width, baseSize, maxLines) }
        if (height > 0f) y += height + gap * 0.25f
    }

    fun subtitle() {
        val height = with(scope) { drawPosterSubtitle(frame, x, y, width) }
        if (height > 0f) y += height + gap * 0.35f
    }

    fun meta(exclude: Set<PosterElement> = emptySet(), maxLines: Int = 2) {
        val height = with(scope) {
            drawPosterMeta(frame, x, y, width, exclude = exclude, maxLines = maxLines)
        }
        if (height > 0f) y += height + gap * 0.45f
    }

    fun score(baseSize: Float = 68f) {
        val height = with(scope) { drawPosterScore(frame, x, y, width, baseSize) }
        if (height > 0f) y += height + gap * 0.45f
    }

    fun synopsis(maxLines: Int, baseSize: Float = 30f) {
        val height = with(scope) { drawPosterSynopsis(frame, x, y, width, maxLines, baseSize) }
        if (height > 0f) y += height + gap * 0.65f
    }

    fun genres() {
        val height = with(scope) { drawPosterGenres(frame, x, y, width) }
        if (height > 0f) y += height + gap * 0.65f
    }

    fun credits() {
        val height = with(scope) { drawPosterCredits(frame, x, y, width) }
        if (height > 0f) y += height
    }

    fun customTexts(maxLines: Int = 3, bottom: Float = Float.MAX_VALUE) {
        val height = with(scope) {
            drawPosterCustomTexts(frame, x, y, width, maxLines, bottom)
        }
        if (height > 0f) y += height
    }

    fun rule(color: Color = frame.palette.hairline, thickness: Float = frame.unit) {
        with(scope) { posterRule(x, y, width, color, thickness) }
        y += gap * 0.75f
    }

    /**
     * The blocks under the synopsis: the reader's own lines, then genres, then crew.
     *
     * Each one is skipped when the room above [bottom] is gone rather than drawn
     * over the edge, and the estimate is a block's own height - so the check is
     * "would this fit", not "is the page nearly full". The three layouts that run a
     * single column call this so they cannot answer that question differently.
     */
    fun trailingBlocks(bottom: Float) {
        if (frame.visibleCustomTexts.isNotEmpty()) {
            customTexts(maxLines = 2, bottom = bottom)
        }
        if (canDraw(bottom, frame.unit * 40f)) genres()
        if (canDraw(bottom, frame.unit * 50f)) credits()
    }

    fun advance(amount: Float) {
        y += amount
    }

    /**
     * Drops the cursor to [top].
     *
     * Banner sets its headline inside the band and its synopsis under the rail, two
     * separate regions that do not flow into one another, so it re-anchors between
     * them rather than trying to make the vertical sequence add up. `advance` cannot
     * express this: the distance is not known until the band's height is.
     */
    fun moveTo(top: Float) {
        y = top
    }

    /**
     * How far the cursor moves while running [block].
     *
     * A block's height only comes back from drawing it, so asking "does this fit"
     * means drawing it and putting the cursor back. That is only safe because a
     * block draws at the cursor it is given: the first pass lands exactly where
     * the second one will.
     */
    fun estimate(block: () -> Unit): Float {
        val start = y
        block()
        val end = y
        y = start
        return end - start
    }

    fun remainingBottom(bottom: Float): Float = bottom - y

    fun canDraw(bottom: Float, estimate: Float = 0f): Boolean = y + estimate <= bottom
}