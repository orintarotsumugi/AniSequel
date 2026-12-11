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
import com.anisequel.domain.poster.PosterEpisodeEffect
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

/**
 * The line under the title, one quiet step below it.
 *
 * Gated on its own element, not on [PosterElement.TITLE]: riding on the title's
 * switch printed a second spelling of the same name on every poster with no way
 * to decline it. The text is the one resolved line on the content (tagline, else
 * alternate spelling, else native), already deduped against the title in
 * `resolvePosterContent`; the comparison repeats here because content can be
 * built by hand.
 */
internal fun DrawScope.drawPosterSubtitle(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float
): Float {
    if (!frame.shows(PosterElement.SUBTITLE)) return 0f
    val subtitle = frame.content.subtitle?.takeIf { candidate ->
        candidate.isNotBlank() &&
            !candidate.trim().equals(frame.content.title.trim(), ignoreCase = true)
    } ?: return 0f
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

/**
 * The story. [maxLines] is the layout's decision about how much room is left.
 *
 * [bottom] is the second half of that decision and the one that was missing: the
 * layouts computed `maxLines` from the room left *above* the blocks underneath, but
 * the count was an estimate from a nominal line height, and a story set taller than
 * that estimate ran straight on under the genres and the crew. Nothing clipped it -
 * it was drawn on top of them.
 */
internal fun DrawScope.drawPosterSynopsis(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    maxLines: Int,
    baseSize: Float = 30f,
    bottom: Float = Float.MAX_VALUE
): Float {
    if (!frame.shows(PosterElement.SYNOPSIS) || maxLines <= 0) return 0f
    val synopsis = frame.content.synopsis ?: return 0f
    val style = frame.typography.body(baseSize * frame.unit).copy(
        color = frame.palette.inkMuted
    )
    val layout = frame.measurePosterText(
        synopsis,
        style,
        width,
        maxLines = maxLines.coerceAtLeast(0).let { wanted ->
            if (bottom == Float.MAX_VALUE) {
                wanted
            } else {
                // Estimated one line at a time so the block shrinks to the room it
                // actually has, rather than trusting the nominal height.
                (0..wanted).lastOrNull { lines ->
                    lines == 0 || frame.measurePosterText(
                        synopsis,
                        style,
                        width,
                        maxLines = lines
                    ).size.height <= bottom - y
                } ?: 0
            }
        }
    )
    drawPosterText(layout, frame.alignedX(layout, x, width), y)
    return layout.size.height.toFloat()
}

/**
 * The score and the episode count, side by side, as every layout draws them.
 *
 * ## Why this is one function and not two calls per layout
 *
 * The two blocks sit in the same row on every poster, and the *six* call sites had
 * drifted: two drew the score and never the count, one left the count in the
 * metadata run, and each measured the score at a different size, so the same
 * title's score was 54, 58, 64, 72 and 92 depending on the layout the reader
 * happened to pick. Sharing the row is what makes "the episode count is beside the
 * score" a fact about the poster rather than about one layout.
 *
 * ## Why the trailing block is measured, not assumed
 *
 * The count is placed from the right edge of the column, so the only question is
 * whether the score reaches it. Measuring the score twice - once to find out, once
 * to draw - costs nothing (the measurer caches) and is the difference between a
 * count placed beside a number and a count drawn through it.
 */
internal fun DrawScope.drawPosterScoreRow(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    baseSize: Float = 76f
): Float {
    val count = frame.episodeCount
    if (count == null) return drawPosterScore(frame, x, y, width, baseSize)

    val numberWidth = episodeNumberWidth(frame, count, width)
    // Half the gap between the two, and never less than a hair: on a narrow column
    // the count is the narrower block and it is the score that gives way.
    val breathing = 18f * frame.unit
    val scoreWidth = scoreWidth(frame, baseSize, width)
    // The end block is as wide as its widest line (the "EPISODES" label on a
    // short count), so the fit is judged on that, not the number alone.
    val episodeBlockWidth = maxOf(numberWidth, episodeLabelWidth(frame, width))
    val besideScore = scoreWidth <= 0f ||
        scoreWidth + episodeBlockWidth + breathing <= width

    if (!besideScore) {
        // No room for both on one line, so the count takes its own line under the
        // score rather than being dropped: the number a reader came for is the last
        // thing that should disappear when a poster gets narrow.
        val scoreHeight = drawPosterScore(frame, x, y, width, baseSize)
        val gap = if (scoreHeight > 0f) breathing else 0f
        return scoreHeight + gap + drawPosterEpisode(frame, x, y + scoreHeight + gap, width)
    }
    // From the column's start, whatever the poster's alignment: with centre or
    // end alignment the score was drawn at its aligned x - the middle or the end
    // edge, which is exactly where the count sits - so the two numbers printed
    // on top of each other and the fit check above never saw it. A shared row has
    // two ends, not one alignment: score at the start, count at the end, and the
    // alignment switch still governs every other block on the poster.
    val scoreHeight = drawPosterScore(frame, x, y, width, baseSize, fromStart = true)
    val episodeHeight = drawPosterEpisode(
        frame,
        x,
        y,
        width,
        alignEnd = true
    )
    return maxOf(scoreHeight, episodeHeight)
}

/** How wide the episode number itself is, without its label or its effect. */
private fun episodeNumberWidth(frame: PosterFrame, count: String, width: Float): Float {
    val style = frame.typography.display(46f * frame.unit)
    return frame.measurePosterText(count, style, width, maxLines = 1).size.width.toFloat()
}

/** How wide the episode block's label is, the other line the fit has to clear. */
private fun episodeLabelWidth(frame: PosterFrame, width: Float): Float {
    val style = frame.typography.label(18f * frame.unit)
    return frame.measurePosterText("EPISODES", style, width, maxLines = 1).size.width.toFloat()
}

/** How wide the score column is, or 0 when there is no score. */
private fun DrawScope.scoreWidth(frame: PosterFrame, baseSize: Float, width: Float): Float {
    val score = frame.scoreText() ?: return 0f
    val rank = frame.rankText()
    val style = frame.typography.display(baseSize * frame.unit)
    val widest = listOfNotNull(score, rank).maxOf { value ->
        frame.measurePosterText(value, style, width, maxLines = 1).size.width.toFloat()
    }
    return widest
}

/**
 * A large score and, under it, the ranking. [fromStart] pins the block to the
 * column's start edge instead of the poster's alignment, for the score row.
 */
internal fun DrawScope.drawPosterScore(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    baseSize: Float = 76f,
    fromStart: Boolean = false
): Float {
    fun startX(layout: TextLayoutResult): Float =
        if (fromStart) x else frame.alignedX(layout, x, width)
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
        drawPosterText(layout, startX(layout), cursor)
        cursor += layout.size.height.toFloat()
        val labelStyle = frame.typography.label(18f * frame.unit).copy(
            color = frame.palette.inkMuted
        )
        val label = frame.measurePosterText("SCORE", labelStyle, width, maxLines = 1)
        drawPosterText(label, startX(label), cursor)
        cursor += label.size.height.toFloat() + 4f * frame.unit
    }
    if (rank != null) {
        val style = frame.typography.label(22f * frame.unit).copy(
            color = frame.palette.accent
        )
        val layout = frame.measurePosterText(rank, style, width, maxLines = 1)
        drawPosterText(layout, startX(layout), cursor)
        cursor += layout.size.height.toFloat()
    }
    return cursor - y
}

/**
 * The episode headline, sized to sit in the score's row.
 *
 * ## Why the row is measured, not assumed
 *
 * The score and the count are two blocks that have to share a baseline, and the
 * layouts never knew how wide either was - so whichever came second was simply
 * drawn beside the first one's *nominal* width, and a long rank line pushed it
 * out of the frame. Here both are measured and only the narrower one is placed
 * from the left; the other keeps the row's edge.
 *
 * ## Why the effect is drawn behind the number
 *
 * A poster is shared to platforms this app cannot see. An effect that *is* the
 * legibility - a cut-out number, a stroked-only number - would be unreadable
 * wherever the background is the same colour as the stroke, so every effect here
 * is decoration under fully drawn type. That is also why [PosterEpisodeEffect]
 * has no size presets: a bigger number re-flows the row and pushes the story
 * down on every poster that did not ask for it.
 */
internal fun DrawScope.drawPosterEpisode(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    baseSize: Float = 46f,
    alignEnd: Boolean = false
): Float {
    val count = frame.episodeCount ?: return 0f
    val style = frame.typography.display(baseSize * frame.unit).copy(
        color = frame.episodeInk,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
    )
    val layout = frame.measurePosterText(count, style, width, maxLines = 1)
    val labelStyle = frame.typography.label(18f * frame.unit).copy(
        color = frame.palette.inkMuted
    )
    val label = frame.measurePosterText("EPISODES", labelStyle, width, maxLines = 1)
    val blockWidth = maxOf(layout.size.width, label.size.width).toFloat()
    val left = if (alignEnd) x + width - blockWidth else frame.alignedX(layout, x, width)
    val countLeft = left + (blockWidth - layout.size.width) / 2f
    val labelLeft = left + (blockWidth - label.size.width) / 2f

    val top = y
    val countTop = top
    when (frame.design.episodeEffect) {
        PosterEpisodeEffect.NONE -> Unit
        PosterEpisodeEffect.SWATCH -> drawPosterEpisodeSwatch(
            frame,
            layout.size.width.toFloat() to layout.size.height.toFloat(),
            countLeft,
            countTop
        )
        PosterEpisodeEffect.OUTLINE -> drawPosterEpisodeOutline(
            frame,
            layout.size.width.toFloat() to layout.size.height.toFloat(),
            countLeft,
            countTop,
            style.color
        )
        PosterEpisodeEffect.GLOW -> drawPosterEpisodeGlow(
            frame,
            layout.size.width.toFloat() to layout.size.height.toFloat(),
            countLeft,
            countTop,
            style.color
        )
    }
    drawPosterText(layout, countLeft, countTop)
    val labelTop = countTop + layout.size.height.toFloat() + 2f * frame.unit
    drawPosterText(label, labelLeft, labelTop)
    return labelTop + label.size.height - top
}

/** A tinted capsule behind the number: the flattest of the three effects. */
private fun DrawScope.drawPosterEpisodeSwatch(
    frame: PosterFrame,
    size: Pair<Float, Float>,
    left: Float,
    top: Float
) {
    val padX = 26f * frame.unit
    val padY = 10f * frame.unit
    with(frame) {
        drawRoundRect(
            color = palette.accent.copy(alpha = 0.22f),
            topLeft = Offset(left - padX, top - padY),
            size = Size(size.first + padX * 2f, size.second + padY * 2f),
            cornerRadius = CornerRadius((size.second + padY * 2f) / 2f)
        )
    }
}

/** The number's own shape, offset: a printer's misregistration, not a box. */
private fun DrawScope.drawPosterEpisodeOutline(
    frame: PosterFrame,
    size: Pair<Float, Float>,
    left: Float,
    top: Float,
    ink: Color
) {
    val offset = 4f * frame.unit
    with(frame) {
        drawRoundRect(
            color = ink.copy(alpha = 0.16f),
            topLeft = Offset(left + offset, top + offset),
            size = Size(size.first, size.second),
            cornerRadius = CornerRadius(12f * unit)
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.30f),
            topLeft = Offset(left + offset, top + offset),
            size = Size(size.first, size.second),
            cornerRadius = CornerRadius(12f * unit),
            style = Stroke(width = 2f * unit)
        )
    }
}

/** Two soft coats of the headline's own colour, so the number sits in a halo. */
private fun DrawScope.drawPosterEpisodeGlow(
    frame: PosterFrame,
    size: Pair<Float, Float>,
    left: Float,
    top: Float,
    ink: Color
) {
    with(frame) {
        listOf(0.18f to 26f, 0.12f to 13f).forEach { (alpha, spread) ->
            drawRoundRect(
                color = ink.copy(alpha = alpha),
                topLeft = Offset(left - spread * unit, top - spread * unit),
                size = Size(size.first + spread * 2f * unit, size.second + spread * 2f * unit),
                cornerRadius = CornerRadius(size.second / 2f + spread * unit)
            )
        }
    }
}

/**
 * Filled or outlined genre chips, wrapped to [width] and stopped at [bottom].
 *
 * The chip row is the one block that can grow after it starts: a narrow column
 * wraps four genres onto two rows, and the old loop drew every row it had. In
 * Editorial that put the second row through the issue line at the foot of the
 * page, and in the single-column layouts it pushed the crew off the bitmap. A
 * row that would cross the floor is skipped whole - half a chip is not a chip.
 */
internal fun DrawScope.drawPosterGenres(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    bottom: Float = Float.MAX_VALUE
): Float {
    if (!frame.shows(PosterElement.GENRES)) return 0f
    val genres = frame.content.genres
    if (genres.isEmpty()) return 0f
    return drawPosterChips(frame, genres, x, y, width, bottom)
}

/**
 * The studio and the two crew credits, as small label/value pairs.
 *
 * [bottom] is the page floor. A pair is measured before it is drawn and the whole
 * pair is skipped when it would cross that floor: the old loop drew every credit
 * it was given, so a scaled-up poster or a short Editorial column set the last
 * value over the issue line. A pair is kept whole for the same reason a chip row
 * is - a label with half its value under it is worse than no pair.
 */
internal fun DrawScope.drawPosterCredits(
    frame: PosterFrame,
    x: Float,
    y: Float,
    width: Float,
    bottom: Float = Float.MAX_VALUE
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
        val valueStyle = frame.typography.body(24f * frame.unit).copy(
            color = frame.palette.ink
        )
        val valueLayout = frame.measurePosterText(value, valueStyle, width, maxLines = 1)
        val pairHeight = labelLayout.size.height.toFloat() +
            2f * frame.unit +
            valueLayout.size.height.toFloat()
        if (cursor + pairHeight > bottom) return (cursor - y).coerceAtLeast(0f)
        drawPosterText(labelLayout, frame.alignedX(labelLayout, x, width), cursor)
        cursor += labelLayout.size.height.toFloat() + 2f * frame.unit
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
    width: Float,
    bottom: Float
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
    var drawnRows = 0
    for (row in rows) {
        val rowHeight = row.maxOf { it.height }
        if (cursor + rowHeight > bottom) break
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
        drawnRows++
        cursor += rowHeight + rowGap
    }
    return (cursor - y - if (drawnRows > 0) rowGap else 0f).coerceAtLeast(0f)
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

    /**
     * The score alone, for the one layout that places the count elsewhere.
     *
     * Banner keeps the count in its facts rail below the band, so the shared
     * row would print the same number twice on one poster (once in the band,
     * once in the rail). Every other layout takes [scoreRow]; this exists so
     * Banner does not fake it by drawing around the row.
     */
    fun score(baseSize: Float = 54f) {
        val height = with(scope) { drawPosterScore(frame, x, y, width, baseSize) }
        if (height > 0f) y += height + gap * 0.45f
    }

    /**
     * The score and the episode count, in one row.
     *
     * Named for the row rather than the score because the count moved into it: a
     * layout that says `score()` reads as if the count is not its business, which
     * is exactly how three of the five came to drop it.
     */
    fun scoreRow(baseSize: Float = 68f) {
        val height = with(scope) { drawPosterScoreRow(frame, x, y, width, baseSize) }
        if (height > 0f) y += height + gap * 0.45f
    }

    fun synopsis(maxLines: Int, baseSize: Float = 30f, bottom: Float = Float.MAX_VALUE) {
        val height = with(scope) {
            drawPosterSynopsis(frame, x, y, width, maxLines, baseSize, bottom)
        }
        if (height > 0f) y += height + gap * 0.65f
    }

    fun genres(bottom: Float = Float.MAX_VALUE) {
        val height = with(scope) { drawPosterGenres(frame, x, y, width, bottom) }
        if (height > 0f) y += height + gap * 0.65f
    }

    fun credits(bottom: Float = Float.MAX_VALUE) {
        val height = with(scope) { drawPosterCredits(frame, x, y, width, bottom) }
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
            // The floor is the *room left*, not the page edge: the genres and the
            // crew are drawn after this block and they have their own floor checks,
            // so a reader's two lines that ran to the very bottom of the image left
            // nothing for the crew below them.
            val roomForBelow = frame.unit * 110f
            customTexts(maxLines = 2, bottom = bottom - roomForBelow)
        }
        if (canDraw(bottom, frame.unit * 40f)) genres(bottom)
        if (canDraw(bottom, frame.unit * 50f)) credits(bottom)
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
