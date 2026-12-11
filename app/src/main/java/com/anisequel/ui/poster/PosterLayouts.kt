package com.anisequel.ui.poster

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterSynopsisLength
import com.anisequel.domain.poster.PosterTheme
import kotlin.math.min

/**
 * How tall [block] is, measured on a scratch column at the top of the page.
 *
 * The layouts that place the picture *before* the copy (Stack's art band, Split's
 * column, Spotlight's anchor) used to size the picture from the page and then
 * draw the copy into whatever was left, so on a short page - a landscape shape, a
 * long title - the copy simply ran past the bottom edge and was clipped by the
 * bitmap, with the score and the crew drawn over the margin. Measuring the copy
 * first (the probe draws it once at y=0 and rewinds, the same trick
 * [PosterColumn.estimate] uses) lets the picture take only the room the words do
 * not need, which is the right priority: the picture is decoration here, the
 * words are the poster.
 */
internal fun DrawScope.probeHeight(
    frame: PosterFrame,
    x: Float,
    width: Float,
    gap: Float,
    block: PosterColumn.() -> Unit
): Float {
    val probe = PosterColumn(scope = this, frame = frame, x = x, width = width, gap = gap, startY = 0f)
    return probe.estimate { probe.block() }.coerceAtLeast(0f)
}

/**
 * The largest title line count whose measured block fits [room].
 *
 * [measure] runs the title at the given count followed by whatever else shares
 * the block (subtitle, meta line, score row), so the fit is judged on the whole
 * headline rather than the title alone - a one-line title over a tall score row
 * can still overflow, and it is the row that then has to give. Never below one
 * line: a poster with no title at all is worse than a title that crowds.
 */
internal fun DrawScope.fittingTitleLines(
    frame: PosterFrame,
    x: Float,
    width: Float,
    gap: Float,
    maxLines: Int,
    room: Float,
    measure: PosterColumn.(lines: Int) -> Unit
): Int {
    var lines = maxLines
    while (lines > 1 && probeHeight(frame, x, width, gap) { measure(lines) } > room) {
        lines--
    }
    return lines
}

/**
 * The four compositions.
 *
 * Each one is a reading order, not a different skin: Stack puts the picture
 * first, Split gives the cover its own column, Spotlight lets the key art fill the
 * frame, and Editorial sets the title as a masthead over a two-column spread.
 * Every function draws through [PosterColumn] and the block helpers, so a title
 * wraps, ellipsizes and skips exactly the same way whichever layout is active.
 *
 * Each `draw*Layout` is the reading order and nothing else - picture, headline,
 * facts, synopsis, foot - and the theme's one decision about each of those is a
 * step of its own underneath. They used to be single functions with every theme's
 * branch inline, which made the sequence of a poster impossible to read without
 * holding every theme in your head at once.
 */

internal fun DrawScope.drawStackLayout(frame: PosterFrame) {
    val bottom = frame.height - frame.margin
    val columnWidth = frame.width - frame.margin * 2f
    val gap = frame.gutter * 0.88f
    val reserved = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    // Two lines of story held back before the picture is sized: on a short page
    // (a landscape shape is 608 units tall against a four-line headline of
    // roughly 750) the picture used to take its 44% first and the copy ran past
    // the bottom edge, clipped by the bitmap. The headline is measured first
    // now, the title gives up lines next, and the picture takes what is left -
    // in that order, because the words are the poster.
    val synopsisReserve = if (frame.shows(PosterElement.SYNOPSIS)) {
        2f * 30f * frame.unit * 1.45f
    } else {
        0f
    }
    val headlineRoom = bottom - frame.margin - synopsisReserve - reserved
    // One headline block, run three times (two probes, one draw): written once
    // so the measurement cannot drift from the drawing, which is the whole
    // point of measuring first.
    fun PosterColumn.stackHeadline(count: Int) {
        title(baseSize = 92f, maxLines = count)
        subtitle()
        if (frame.isMagazine || frame.design.theme == PosterTheme.MINIMAL) {
            rule(thickness = if (frame.isMagazine) 2f * frame.unit else frame.unit)
        }
        meta()
        scoreRow(baseSize = 72f)
    }
    val lines = fittingTitleLines(
        frame = frame, x = frame.margin, width = columnWidth, gap = gap,
        maxLines = 4, room = headlineRoom
    ) { count -> stackHeadline(count) }
    val headlineHeight = probeHeight(frame, frame.margin, columnWidth, gap) {
        stackHeadline(lines)
    }
    val artRoom = (bottom - frame.margin - headlineHeight - frame.gutter -
        synopsisReserve - reserved).coerceAtLeast(0f)
    val art = if (frame.showsCoverArt) {
        drawStackArt(frame, maxHeight = artRoom)
    } else {
        null
    }

    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = columnWidth,
        gap = gap,
        // A zero-height band (the measured headline took the whole page) starts
        // the column at the margin, not at the full-bleed band's bottom - which
        // is the top edge - plus a gutter.
        startY = art?.takeIf { it.height > 0f }?.let { it.bottom + frame.gutter } ?: frame.margin
    )
    column.stackHeadline(lines)
    column.synopsis(
        maxLines = frame.synopsisLines(bottom, column.y, reserved, cap = 6),
        bottom = frame.synopsisFloor(bottom, reserved)
    )
    column.trailingBlocks(bottom)
}

/**
 * Stack's picture, or null when the theme or the element switch leaves it off.
 *
 * The three themes that decorate the art do it differently and in a fixed order:
 * the colour block sits behind the picture, the magazine's keyline sits beside it,
 * and Cinema's gradient sits on top of it so the picture fades into the copy.
 */
private fun DrawScope.drawStackArt(frame: PosterFrame, maxHeight: Float): Rect {
    val image = frame.coverImage ?: return Rect.Zero
    val rect = if (frame.artOwnsFrame) {
        // A shallower band than the others: these two themes draw the copy on
        // black underneath, and a half-frame picture left them almost no room.
        // `maxHeight` is the room the measured headline does not need (see
        // `drawStackLayout`): the band takes the smaller of the two.
        Rect(0f, 0f, frame.width, min(frame.height * 0.46f, maxHeight))
    } else {
        val x = frame.margin
        val width = frame.width - frame.margin * 2f
        val height = min(min(frame.height * 0.44f, width * 1.18f), maxHeight)
        Rect(x, frame.margin, x + width, frame.margin + height)
    }
    if (rect.height <= 0f) return rect
    if (frame.isColorful) {
        drawPosterOffsetBlock(frame, rect, color = frame.palette.accent, corner = 30f)
    }
    if (frame.isMagazine) {
        drawRect(
            color = frame.palette.ink,
            topLeft = Offset(rect.left + 10f * frame.unit, rect.top + 10f * frame.unit),
            size = rect.size
        )
    }
    drawPosterArt(
        image = image,
        rect = rect,
        corner = when (frame.design.theme) {
            PosterTheme.COLORFUL -> 28f * frame.unit
            PosterTheme.MINIMAL -> 3f * frame.unit
            else -> 0f
        }
    )
    // The corner brackets frame the picture on Noir, so the reader can see where
    // the artwork stops and the black begins.
    if (frame.isNoir) {
        drawNoirBrackets(frame, Rect(rect.left, rect.top, rect.right, rect.bottom))
    }
    if (frame.isCinematic) {
        drawRect(
            brush = Brush.verticalGradient(
                0.58f to Color.Transparent,
                1f to frame.palette.paper
            ),
            topLeft = rect.topLeft,
            size = rect.size
        )
    }
    return rect
}

internal fun DrawScope.drawSplitLayout(frame: PosterFrame) {
    val artOnEnd = frame.design.alignment == PosterAlignment.END
    // The copy decides whether the picture is drawn, not the other way round.
    // The old order drew the art column first and then, when the space left for
    // the words was under 160 units, reset the copy to the full page - which put
    // the headline and the story directly over the cover. A narrow page now
    // falls back to the single-column composition instead of two layers of text
    // and art in one slot.
    val artWidth = frame.width * 0.43f
    val besideWidth = frame.width - artWidth - frame.gutter - frame.margin
    val art = if (
        besideWidth >= frame.unit * 160f &&
        frame.showsCoverArt &&
        frame.coverImage != null
    ) {
        drawSplitArt(frame, artOnEnd)
    } else {
        null
    }

    val textX = if (art != null && !artOnEnd) art.width + frame.gutter else frame.margin
    val textWidth = if (art != null) besideWidth else frame.width - frame.margin * 2f

    val kickerHeight = drawPosterKicker(
        frame = frame,
        x = textX,
        y = frame.margin,
        width = textWidth,
        text = "ANISEQUEL"
    )
    val bottom = frame.height - frame.margin
    val reserved = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    // The column is the full height of the page, so a five-line title on a short
    // (landscape) page ran the score row and the credits past the bottom edge:
    // the synopsis floor only ever protected the story, never the blocks above
    // it. The headline is measured against the room the page actually has -
    // less two lines of story and the reserved blocks - and the title gives up
    // lines before anything is drawn off the page.
    val synopsisReserve = if (frame.shows(PosterElement.SYNOPSIS)) {
        2f * 30f * frame.unit * 1.45f
    } else {
        0f
    }
    val headlineRoom = bottom -
        (frame.margin + kickerHeight + frame.gutter * 0.65f) -
        synopsisReserve - reserved
    val lines = fittingTitleLines(
        frame = frame, x = textX, width = textWidth, gap = frame.gutter * 0.82f,
        maxLines = 5, room = headlineRoom
    ) { count ->
        title(baseSize = 77f, maxLines = count)
        subtitle()
        meta()
        scoreRow(baseSize = 64f)
    }

    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = textX,
        width = textWidth,
        gap = frame.gutter * 0.82f,
        startY = frame.margin + kickerHeight + frame.gutter * 0.65f
    )
    column.title(baseSize = 77f, maxLines = lines)
    column.subtitle()
    column.meta()
    column.scoreRow(baseSize = 64f)
    column.synopsis(
        maxLines = frame.synopsisLines(bottom, column.y, reserved, cap = 9),
        bottom = frame.synopsisFloor(bottom, reserved)
    )
    column.trailingBlocks(bottom)
}

/**
 * Split's full-height column of art, and the three themes' ways of framing it.
 *
 * The colour block hangs off the inner edge of the picture - negative when the art
 * is on the right - so the offset reads as a shadow toward the copy either way.
 */
private fun DrawScope.drawSplitArt(frame: PosterFrame, artOnEnd: Boolean): Rect {
    val artWidth = frame.width * 0.43f
    val image = frame.coverImage ?: return Rect.Zero
    val rect = if (artOnEnd) {
        Rect(frame.width - artWidth, 0f, frame.width, frame.height)
    } else {
        Rect(0f, 0f, artWidth, frame.height)
    }
    if (frame.isColorful) {
        val shift = if (artOnEnd) -12f else 12f
        drawRect(
            color = frame.palette.accent,
            topLeft = Offset(rect.left + shift * frame.unit, 12f * frame.unit),
            size = Size(rect.width, rect.height - 24f * frame.unit)
        )
    }
    drawPosterArt(image = image, rect = rect, corner = 0f)
    if (frame.isMagazine) {
        drawRect(
            color = frame.palette.ink,
            topLeft = rect.topLeft,
            size = rect.size,
            style = Stroke(width = 2f * frame.unit)
        )
    }
    if (frame.isZine) {
        // The picture is set into the ink field rather than flush to the trim: a
        // fanzine pastes its image down and the paper shows around it.
        val inset = 16f * frame.unit
        drawRect(
            color = frame.palette.paper,
            topLeft = Offset(rect.left + inset, inset),
            size = Size(rect.width - inset * 2f, rect.height - inset * 2f)
        )
        drawPosterArt(
            image = image,
            rect = Rect(
                rect.left + inset * 2f,
                inset * 3f,
                rect.right - inset * 2f,
                rect.bottom - inset * 3f
            ),
            corner = 0f
        )
    }
    if (frame.isCinematic) {
        drawRect(
            brush = splitFade(frame.palette.paper, artOnEnd = artOnEnd),
            topLeft = rect.topLeft,
            size = rect.size
        )
    }
    return rect
}

/**
 * Cinema's hand-off from the art into the copy: opaque where the copy begins, clear
 * toward the far edge of the picture.
 *
 * The condition is spelled `artOnEnd` because the copy is on the *left* whenever the
 * art is on the right, and this was briefly written the other way round during the
 * split into steps - the picture then washed into the page margin and met the text
 * at a hard edge, which is the opposite of the effect.
 */
private fun splitFade(paper: Color, artOnEnd: Boolean): Brush = Brush.horizontalGradient(
    *if (artOnEnd) {
        arrayOf(0f to paper, 0.38f to paper.copy(alpha = 0f))
    } else {
        arrayOf(0f to paper.copy(alpha = 0f), 0.38f to paper)
    }
)

internal fun DrawScope.drawSpotlightLayout(frame: PosterFrame) {
    if (frame.showsHeroArt) {
        val image = frame.heroImage
        if (image != null) {
            drawPosterArt(
                image = image,
                rect = Rect(0f, 0f, frame.width, frame.height),
                corner = 0f
            )
            drawSpotlightScrim(frame)
        }
    }

    val kicker = spotlightKicker(frame)
    val kickerTop = frame.margin
    var kickerHeight = 0f
    if (kicker.isNotBlank()) {
        kickerHeight = drawPosterKicker(
            frame = frame,
            x = frame.margin,
            y = kickerTop,
            width = frame.width - frame.margin * 2f,
            text = kicker
        )
    }

    val landscape = frame.width > frame.height * 1.25f
    val bottom = frame.height - frame.margin
    val columnWidth = frame.width - frame.margin * 2f
    val gap = frame.gutter * 0.86f
    val titleSize = if (landscape) 78f else 100f
    val scoreSize = if (landscape) 72f else 92f
    // The copy is anchored low on the picture, but never *over* what is above it
    // and never *past* the bottom either. The start was a bare fraction of the
    // height, so a format and status line long enough to wrap - or a three-line
    // title on a short poster - ran up through the kicker and the two blocks were
    // drawn on top of each other. The anchor is a floor now, raised by the
    // kicker's measured height; and it is a ceiling too, lowered by the measured
    // headline block, because on a landscape poster (43% of 608 units above a
    // two-line title, a subtitle, a score row and a meta line) the old anchor put
    // the score's label through the bottom margin. The title gives up lines
    // before the block is allowed to cross either bound.
    val kickerFloor = kickerTop + kickerHeight + frame.gutter * 0.9f + frame.unit * 12f
    val synopsisReserve = if (frame.shows(PosterElement.SYNOPSIS)) {
        29f * frame.unit * 1.45f
    } else {
        0f
    }
    val lines = fittingTitleLines(
        frame = frame, x = frame.margin, width = columnWidth, gap = gap,
        maxLines = if (landscape) 2 else 3,
        room = (bottom - synopsisReserve - kickerFloor).coerceAtLeast(0f)
    ) { count ->
        title(baseSize = titleSize, maxLines = count)
        subtitle()
        scoreRow(baseSize = scoreSize)
        meta(exclude = setOf(PosterElement.FORMAT, PosterElement.STATUS), maxLines = 1)
    }
    val headlineHeight = probeHeight(frame, frame.margin, columnWidth, gap) {
        title(baseSize = titleSize, maxLines = lines)
        subtitle()
        scoreRow(baseSize = scoreSize)
        meta(exclude = setOf(PosterElement.FORMAT, PosterElement.STATUS), maxLines = 1)
    }
    val anchor = frame.height * if (landscape) 0.43f else 0.50f
    val start = minOf(anchor, bottom - synopsisReserve - headlineHeight)
        .coerceAtLeast(kickerFloor)
    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = columnWidth,
        gap = gap,
        startY = start
    )
    column.title(baseSize = titleSize, maxLines = lines)
    column.subtitle()
    column.scoreRow(baseSize = scoreSize)
    column.meta(
        exclude = setOf(PosterElement.FORMAT, PosterElement.STATUS),
        maxLines = 1
    )
    // The reader's own lines were left out of this estimate while
    // `trailingBlocks` still drew them, so the synopsis took the last lines of the
    // page and the lines under it were clipped by the bottom edge.
    val reserved = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    column.synopsis(
        maxLines = frame.synopsisLines(bottom, column.y, reserved, cap = 6),
        baseSize = 29f,
        bottom = frame.synopsisFloor(bottom, reserved)
    )
    column.trailingBlocks(bottom)
}

/**
 * Noir's four corner arms, drawn over whatever picture is behind them.
 *
 * Shared by Stack and Banner because the theme frames a picture the same way
 * wherever it finds one; a second copy of the loop is how the two would drift.
 */
internal fun DrawScope.drawNoirBrackets(frame: PosterFrame, rect: Rect) {
    val arm = 30f * frame.unit
    val inset = 14f * frame.unit
    val stroke = 2f * frame.unit
    listOf(
        Offset(rect.left + inset, rect.top + inset),
        Offset(rect.right - inset, rect.top + inset),
        Offset(rect.left + inset, rect.bottom - inset),
        Offset(rect.right - inset, rect.bottom - inset)
    ).forEachIndexed { index, corner ->
        val sx = if (index % 2 == 0) 1f else -1f
        val sy = if (index < 2) 1f else -1f
        drawLine(
            color = frame.palette.accent,
            start = corner,
            end = Offset(corner.x + arm * sx, corner.y),
            strokeWidth = stroke
        )
        drawLine(
            color = frame.palette.accent,
            start = corner,
            end = Offset(corner.x, corner.y + arm * sy),
            strokeWidth = stroke
        )
    }
}

internal fun DrawScope.drawEditorialLayout(frame: PosterFrame) {
    val margin = frame.margin
    val fullWidth = frame.width - margin * 2f
    val top = margin * 0.85f
    // The issue line and its rule own a strip at the foot. The columns used to
    // stop at the line itself rather than above it, so a synopsis that filled
    // its measured room could print a whole row through the rule; they now stop
    // a body-clearance above it.
    val bottomMetaY = frame.height - margin - 42f * frame.unit
    val bodyBottom = bottomMetaY - 14f * frame.unit
    val mastheadStyle = frame.typography.label(19f * frame.unit).copy(
        color = frame.palette.accent
    )
    val masthead = frame.measurePosterText(
        "ANISEQUEL",
        mastheadStyle,
        fullWidth,
        maxLines = 1
    )
    drawPosterText(masthead, margin, top)
    val issue = listOfNotNull(
        frame.factValue(PosterElement.FORMAT),
        frame.factValue(PosterElement.SEASON),
        frame.factValue(PosterElement.STATUS)
    ).joinToString("  /  ")
    if (issue.isNotBlank()) {
        val issueStyle = frame.typography.label(18f * frame.unit).copy(
            color = frame.palette.inkMuted
        )
        // The room the masthead leaves, and the right edge of the page: the issue
        // line is the masthead's other half and belongs flush right of it. It used
        // to be measured across the full width and drawn at `margin`, which is the
        // masthead's own origin - so "TV / WINTER 2024 / FINISHED" was printed
        // straight through "ANISEQUEL". `TextAlign.End` did not save it, because a
        // measured layout is only as wide as its text (see `PosterFrame.alignedX`).
        val issueRoom = (fullWidth - masthead.size.width - frame.gutter * 1.5f)
            .coerceAtLeast(frame.gutter)
        val issueLayout = frame.measurePosterText(
            issue.uppercase(),
            issueStyle,
            issueRoom,
            maxLines = 1,
            align = PosterAlignment.END
        )
        drawPosterText(issueLayout, margin + fullWidth - issueLayout.size.width, top)
    }
    posterRule(
        x = margin,
        y = top + masthead.size.height + 10f * frame.unit,
        width = fullWidth,
        color = frame.palette.accent,
        thickness = 2f * frame.unit
    )

    val mastheadBottom = top + masthead.size.height + 28f * frame.unit
    // Editorial set its title at a fixed three lines and let the spread start
    // wherever it ended, so on a landscape page the three lines reached the
    // issue line and the columns were drawn off the bottom of the bitmap. The
    // headline is fitted to the room above the foot now, like every other
    // layout's.
    val titleRoom = (bodyBottom - mastheadBottom - frame.gutter * 1.2f)
        .coerceAtLeast(0f)
    val titleLines = fittingTitleLines(
        frame = frame,
        x = margin,
        width = fullWidth,
        gap = frame.gutter * 0.6f,
        maxLines = 3,
        room = titleRoom
    ) { count ->
        title(baseSize = 108f, maxLines = count)
        subtitle()
    }
    val titleBottom = drawEditorialTitle(
        frame = frame,
        x = margin,
        top = mastheadBottom,
        width = fullWidth,
        maxLines = titleLines
    )
    val spread = spreadColumns(frame, margin, fullWidth, titleBottom)
    drawEditorialLeftColumn(frame, spread, bodyBottom)
    drawEditorialRightColumn(frame, spread, bodyBottom)
    drawEditorialFootline(frame, margin, fullWidth, bottomMetaY)
}

/** Editorial's headline and standfirst, returning the cursor below them. */
private fun DrawScope.drawEditorialTitle(
    frame: PosterFrame,
    x: Float,
    top: Float,
    width: Float,
    maxLines: Int
): Float {
    var cursor = top
    if (frame.shows(PosterElement.TITLE)) {
        val titleHeight = drawPosterTitle(
            frame = frame,
            x = x,
            y = cursor,
            width = width,
            baseSize = 108f,
            maxLines = maxLines
        )
        if (titleHeight > 0f) cursor += titleHeight + frame.gutter * 0.25f
        val subtitleHeight = drawPosterSubtitle(frame, x, cursor, width)
        if (subtitleHeight > 0f) cursor += subtitleHeight + frame.gutter * 0.4f
    }
    posterRule(
        x = x,
        y = cursor,
        width = width,
        color = frame.palette.hairline,
        thickness = frame.unit
    )
    return cursor + frame.gutter * 0.7f
}

/** Editorial's two columns: the left holds the prose, so it is the wider one. */
private class EditorialSpread(
    val leftX: Float,
    val leftWidth: Float,
    val rightX: Float,
    val rightWidth: Float,
    val top: Float
)

private fun spreadColumns(
    frame: PosterFrame,
    margin: Float,
    fullWidth: Float,
    top: Float
): EditorialSpread {
    val leftWidth = (fullWidth - frame.gutter) * 0.57f
    val rightWidth = fullWidth - leftWidth - frame.gutter
    return EditorialSpread(
        leftX = margin,
        leftWidth = leftWidth,
        rightX = margin + leftWidth + frame.gutter,
        rightWidth = rightWidth,
        top = top
    )
}

/** The left column: the synopsis as the article, then the reader's own lines. */
private fun DrawScope.drawEditorialLeftColumn(
    frame: PosterFrame,
    spread: EditorialSpread,
    bottom: Float
) {
    val left = PosterColumn(
        scope = this,
        frame = frame,
        x = spread.leftX,
        width = spread.leftWidth,
        gap = frame.gutter * 0.8f,
        startY = spread.top
    )
    // Only what is under the prose in *this* column: the reader's own lines and the
    // genre chips. The crew credit is drawn in the right column and used to be
    // reserved here too, which took a fifth of the article's lines away.
    val customReserve = frame.visibleCustomTexts.size * 50f * frame.unit
    val genreReserve = if (frame.shows(PosterElement.GENRES)) 80f * frame.unit else 0f
    left.synopsis(
        maxLines = frame.synopsisLines(
            bottom = bottom,
            top = left.y,
            reserved = customReserve + genreReserve,
            cap = 10
        ),
        bottom = frame.synopsisFloor(bottom, customReserve + genreReserve)
    )
    if (frame.visibleCustomTexts.isNotEmpty()) {
        // The same floor the column layouts give their trailing blocks: the genre
        // chips are drawn under these lines, so they keep their own room instead
        // of being squeezed out by a reader's lines that ran to the page edge.
        val genreRoom = if (frame.shows(PosterElement.GENRES)) 80f * frame.unit else 0f
        left.customTexts(maxLines = 3, bottom = (bottom - genreRoom).coerceAtLeast(0f))
    }
    if (left.canDraw(bottom, frame.unit * 40f)) left.genres(bottom)
}

/**
 * The right column: the cover as a plate, then score and crew underneath it.
 *
 * [bottom] is the foot of the article's copy area, not the page edge. The plate
 * used to size itself against `height - margin` while the issue line was drawn
 * at `height - margin - 42 units`, so the last credit could be set through the
 * footline even when the left column stopped correctly above it.
 */
private fun DrawScope.drawEditorialRightColumn(
    frame: PosterFrame,
    spread: EditorialSpread,
    bottom: Float
) {
    // The plate is capped so score and crew stay on the page even on a tall poster.
    // It is capped by measurement now, not by a share of the height: the score
    // row and the crew are probed first (see `probeHeight`) and the plate takes
    // only the height they do not need. The old code drew the plate at its share,
    // drew score and crew under it, and then shifted the column back up by the
    // overflow when they crossed the page floor - which put the score digits
    // *over the bottom of the picture*, the column having no background of its
    // own. Shrinking the plate on a short page keeps every block in its own
    // space; the picture is the one element that can afford to be smaller.
    val rightGap = frame.gutter * 0.7f
    val belowPlateHeight = probeHeight(frame, spread.rightX, spread.rightWidth, rightGap) {
        scoreRow(baseSize = 58f)
        credits()
    }
    var rightTop = spread.top
    if (frame.showsCoverArt) {
        val image = frame.coverImage
        if (image != null) {
            val room = (bottom - rightTop -
                frame.gutter * 0.8f - belowPlateHeight).coerceAtLeast(0f)
            val artHeight = min(
                min(frame.height * 0.34f, spread.rightWidth * 1.28f),
                room
            )
            if (frame.isColorful) {
                drawRect(
                    color = frame.palette.accent,
                    topLeft = Offset(spread.rightX + 12f * frame.unit, rightTop + 12f * frame.unit),
                    size = Size(spread.rightWidth, artHeight)
                )
            }
            drawPosterArt(
                image = image,
                rect = Rect(
                    spread.rightX,
                    rightTop,
                    spread.rightX + spread.rightWidth,
                    rightTop + artHeight
                ),
                corner = if (frame.isColorful) 24f * frame.unit else 0f
            )
            rightTop += artHeight + frame.gutter * 0.8f
        }
    }
    // Nothing under the plate when the row below it does not fit above the
    // footline: drawn anyway, the score prints over the rule and the facts
    // line along the foot. The plate's room above already shrinks for the
    // row; this is the floor case where the row alone is too tall.
    if (rightTop + belowPlateHeight > bottom) return
    val right = PosterColumn(
        scope = this,
        frame = frame,
        x = spread.rightX,
        width = spread.rightWidth,
        gap = rightGap,
        startY = rightTop
    )
    right.scoreRow(baseSize = 58f)
    right.credits(bottom)
}

/** Editorial's issue line along the foot: the facts the masthead did not carry. */
private fun DrawScope.drawEditorialFootline(
    frame: PosterFrame,
    margin: Float,
    fullWidth: Float,
    bottomMetaY: Float
) {
    // The masthead already prints these three, so the foot would be the same words
    // twice on one page.
    val footless = setOf(
        PosterElement.FORMAT,
        PosterElement.SEASON,
        PosterElement.STATUS
    )
    if (frame.metaLine(exclude = footless).isBlank()) return
    posterRule(
        x = margin,
        y = bottomMetaY - 8f * frame.unit,
        width = fullWidth,
        color = frame.palette.ink,
        thickness = 1.2f * frame.unit
    )
    drawPosterMeta(
        frame = frame,
        x = margin,
        y = bottomMetaY + 6f * frame.unit,
        width = fullWidth,
        exclude = footless,
        maxLines = 1
    )
}

/**
 * The shade the spotlight copy sits on.
 *
 * The middle stops carry the legibility: the title anchors near the middle of
 * the frame (see `drawSpotlightLayout`), which is exactly where this gradient
 * used to fall to fully transparent - so on Cinematic the headline was set
 * straight over the busiest part of the key art, and the art's own faces and
 * lettering fought the poster's words. The middle is shaded now, and the art
 * still shows through above and behind it.
 */
private fun DrawScope.drawSpotlightScrim(frame: PosterFrame) {
    val dark = frame.design.theme == PosterTheme.CINEMATIC
    val bottom = if (dark) Color.Black.copy(alpha = 0.94f) else frame.palette.paper
    drawRect(
        brush = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = if (dark) 0.30f else 0.16f),
            0.34f to bottom.copy(alpha = if (dark) 0.16f else 0.10f),
            0.58f to bottom.copy(alpha = if (dark) 0.55f else 0.40f),
            0.78f to bottom.copy(alpha = if (dark) 0.78f else 0.78f),
            1f to bottom
        ),
        size = Size(frame.width, frame.height)
    )
    if (frame.design.theme == PosterTheme.COLORFUL) {
        drawRect(
            color = frame.palette.accent,
            topLeft = Offset(frame.margin, frame.height - 8f * frame.unit),
            size = Size(frame.width - frame.margin * 2f, 3f * frame.unit)
        )
    }
}

/** The top line of a spotlight poster: the two facts a poster card leads with. */
private fun spotlightKicker(frame: PosterFrame): String = listOfNotNull(
    frame.factValue(PosterElement.FORMAT),
    frame.factValue(PosterElement.STATUS)
).joinToString("  ·  ")

private fun PosterFrame.factValue(element: PosterElement): String? =
    if (!shows(element)) null
    else content.facts.firstOrNull { it.element == element }?.value

/**
 * How many synopsis lines fit between [top] and [bottom] once [reserved] is set
 * aside for the blocks underneath.
 *
 * Shared rather than computed per layout: the three single-column layouts read the
 * same line height and differ only in the cap and the size the lines are drawn at,
 * and when they did it separately the caps had drifted to 4, 6 and 9 with nothing
 * to say why.
 */
/**
 * The last y the story may reach: the page edge, less the room the blocks under it
 * need. Passed to the drawing call as well as used to pick the line count, so a
 * story that renders taller than the nominal estimate stops at the same place the
 * estimate assumed it would.
 */
internal fun PosterFrame.synopsisFloor(bottom: Float, reserved: Float): Float =
    (bottom - reserved).coerceAtLeast(0f)

internal fun PosterFrame.synopsisLines(bottom: Float, top: Float, reserved: Float, cap: Int): Int {
    val lineHeight = 30f * unit * 1.45f
    // The room the page has, and then what the reader asked to spend it on. Both
    // matter: "everything" on a poster with room for four lines is still four lines,
    // and "fit the poster" on a long one is not nine.
    // Uncapped by the layout: "Everything" is allowed past the cap, which is the
    // whole difference between it and "Show more" - the two requests used to
    // resolve to the same line count here, so the third chip on the Content tab
    // changed nothing on the poster.
    val fits = ((bottom - top - reserved) / lineHeight).toInt().coerceAtLeast(0)
    // The cap is the layout's own ceiling and the smaller number wins. Clipping is
    // a fraction of the cap rather than a flat count so a Spotlight, which has
    // room for six, is not held to Stack's four - the four lines that started this
    // for a reader were "the four a long story needs", not a number every layout
    // should share.
    return when (content.requestLength) {
        PosterSynopsisLength.CLIPPED -> fits.coerceAtMost(cap * 2 / 3)
        PosterSynopsisLength.EXTENDED -> fits.coerceAtMost(cap)
        PosterSynopsisLength.FULL -> fits
    }
}

/**
 * A colour block the same size as [rect], offset by [corner] and rounded when the
 * theme is, so Colorful's art sits on a card rather than in a slab.
 */
private fun DrawScope.drawPosterOffsetBlock(
    frame: PosterFrame,
    rect: Rect,
    color: Color,
    corner: Float
) {
    val offset = 14f * frame.unit
    drawRoundRect(
        color = color,
        topLeft = Offset(rect.left + offset, rect.top + offset),
        size = rect.size,
        cornerRadius = CornerRadius(corner * frame.unit, corner * frame.unit)
    )
}

/**
 * How much room the blocks after the synopsis are expected to need.
 *
 * An estimate rather than a measurement is the right trade here: the blocks are
 * fixed-height label/value pairs and chips, and measuring them twice so the
 * synopsis could have the last pixel would replace a legible two-line gap with a
 * layout pass over every string on the poster.
 */
internal fun PosterFrame.reservedBelow(
    includeCredits: Boolean,
    includeGenres: Boolean,
    includeCustom: Boolean
): Float {
    var reserved = 0f
    if (includeGenres && shows(PosterElement.GENRES) && content.genres.isNotEmpty()) {
        reserved += 92f * unit
    }
    if (includeCredits) {
        reserved += credits().size * 62f * unit
    }
    if (includeCustom) {
        reserved += visibleCustomTexts.size * 50f * unit
    }
    return reserved
}
