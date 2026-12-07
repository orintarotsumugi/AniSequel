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
import com.anisequel.domain.poster.PosterFact
import com.anisequel.domain.poster.PosterTheme
import kotlin.math.min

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
    val art = if (frame.showsCoverArt) drawStackArt(frame) else null

    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = frame.width - frame.margin * 2f,
        gap = frame.gutter * 0.88f,
        startY = art?.let { it.bottom + frame.gutter } ?: frame.margin
    )
    column.title(baseSize = 92f, maxLines = 4)
    column.subtitle()
    if (frame.isMagazine || frame.design.theme == PosterTheme.MINIMAL) {
        column.rule(thickness = if (frame.isMagazine) 2f * frame.unit else frame.unit)
    }
    column.meta()
    column.score(baseSize = 72f)

    val reserved = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    column.synopsis(maxLines = frame.synopsisLines(bottom, column.y, reserved, cap = 6))
    column.trailingBlocks(bottom)
}

/**
 * Stack's picture, or null when the theme or the element switch leaves it off.
 *
 * The three themes that decorate the art do it differently and in a fixed order:
 * the colour block sits behind the picture, the magazine's keyline sits beside it,
 * and Cinema's gradient sits on top of it so the picture fades into the copy.
 */
private fun DrawScope.drawStackArt(frame: PosterFrame): Rect {
    val image = frame.coverImage ?: return Rect.Zero
    val rect = if (frame.artOwnsFrame) {
        // A shallower band than the others: these two themes draw the copy on
        // black underneath, and a half-frame picture left them almost no room.
        Rect(0f, 0f, frame.width, frame.height * 0.46f)
    } else {
        val x = frame.margin
        val width = frame.width - frame.margin * 2f
        val height = min(frame.height * 0.44f, width * 1.18f)
        Rect(x, frame.margin, x + width, frame.margin + height)
    }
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
    val art = if (frame.showsCoverArt && frame.coverImage != null) {
        drawSplitArt(frame, artOnEnd)
    } else {
        null
    }

    var textX = frame.margin
    var textWidth = frame.width - frame.margin * 2f
    if (art != null) {
        textX = if (artOnEnd) frame.margin else art.width + frame.gutter
        textWidth = frame.width - art.width - frame.gutter - frame.margin
    }
    if (textWidth < frame.unit * 160f) {
        textX = frame.margin
        textWidth = frame.width - frame.margin * 2f
    }

    val kickerHeight = drawPosterKicker(
        frame = frame,
        x = textX,
        y = frame.margin,
        width = textWidth,
        text = "ANISEQUEL"
    )
    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = textX,
        width = textWidth,
        gap = frame.gutter * 0.82f,
        startY = frame.margin + kickerHeight + frame.gutter * 0.65f
    )
    column.title(baseSize = 77f, maxLines = 5)
    column.subtitle()
    column.meta()
    column.score(baseSize = 64f)

    val bottom = frame.height - frame.margin
    val reserved = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    column.synopsis(maxLines = frame.synopsisLines(bottom, column.y, reserved, cap = 9))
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
    if (kicker.isNotBlank()) {
        drawPosterKicker(
            frame = frame,
            x = frame.margin,
            y = frame.margin,
            width = frame.width - frame.margin * 2f,
            text = kicker
        )
    }

    val landscape = frame.width > frame.height * 1.25f
    val start = frame.height * if (landscape) 0.43f else 0.50f
    val bottom = frame.height - frame.margin
    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = frame.width - frame.margin * 2f,
        gap = frame.gutter * 0.86f,
        startY = start
    )
    column.title(baseSize = if (landscape) 78f else 100f, maxLines = if (landscape) 2 else 3)
    column.subtitle()
    column.score(baseSize = if (landscape) 72f else 92f)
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
        baseSize = 29f
    )
    column.trailingBlocks(bottom)
}

/**
 * A banded poster: one tall header of key art, and the facts set as a rail under it.
 *
 * The fourth layout's absence was not a gap in style, it was a gap in *use*. Stack,
 * Split, Spotlight and Editorial all lean vertically - art above copy, art beside
 * copy, art behind copy, art in a spread - and a poster that has to survive being
 * cropped to a wide card, a link preview or a TV has none of them. Banner spends
 * its top two-fifths on one picture and then sets a fixed rail of facts across the
 * full width, which is the composition that still reads when the bottom third is
 * cut off.
 *
 * The rail is deliberately not a column of label/value pairs: those stack, and a
 * stack is what gets cropped. Three facts, one line, evenly divided.
 */
/**
 * The rail's height in design pixels at 1080 wide.
 *
 * Read by both the layout that reserves the room and the rail that fills it, so a
 * taller rail cannot silently start overlapping the synopsis.
 */
private const val BANNER_RAIL_HEIGHT = 78f

internal fun DrawScope.drawBannerLayout(frame: PosterFrame) {
    // A wide page spends its extra width on fewer lines: the same headline that
    // needs three lines on a 1080-wide portrait fits in two at 1500, and every line
    // it loses is a line the band does not have to grow for.
    val wide = frame.width > frame.height
    val titleSize = if (wide) 68f else 84f
    val titleLines = if (wide) 2 else 3
    // The band is two-fifths of the page *at least*. A fixed 42% looked right for a
    // one-line title and put the score's label through the rail for every other
    // one, because the headline grows upward from the rail and the rail is placed
    // from the band's bottom edge. So the headline is measured first and the band
    // takes the room it needs - the rail and the copy below move down with it.
    val headroom = bannerHeadroom(frame, titleSize, titleLines)
    // Capped below the page so a wide, short poster still has a band and a copy
    // area rather than a band that is the whole poster.
    val header = (frame.height * 0.42f)
        .coerceAtLeast(headroom)
        .coerceAtMost(frame.height * 0.62f)
    val bottom = frame.height - frame.margin
    val band = if (frame.showsHeroArt) {
        frame.heroImage?.let { image ->
            drawPosterArt(image = image, rect = Rect(0f, 0f, frame.width, header), corner = 0f)
            frame.palette.paper.copy(alpha = when {
                frame.isCinematic -> 0.55f
                frame.isNoir -> 0.72f
                else -> 0.38f
            })
        }
    } else {
        null
    }
    // A wash rather than a gradient: the title has to be legible over any cover,
    // and a gradient's midpoint is where the worst case sits.
    if (band != null) {
        drawRect(color = band, size = Size(frame.width, header))
    }
    if (frame.isNoir) {
        drawNoirBrackets(
            frame,
            Rect(frame.margin, frame.margin, frame.width - frame.margin, header - frame.margin)
        )
    }

    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = frame.width - frame.margin * 2f,
        gap = frame.gutter * 0.8f,
        startY = header - frame.margin * 1.4f
    )
    // Bottom-anchored inside the band: the headline grows *upward* from the rail, so
    // a long title eats into the picture rather than pushing the rail down over the
    // facts. `bannerHeadroom` already reserved the room for it. The title is also
    // measured here, by drawing and rewinding the cursor, because where the block
    // *starts* depends on how tall it is: two lines need more than twice the lift of
    // one, and the last line has to land on the anchor either way.
    val titleHeight = column.estimate {
        column.title(baseSize = titleSize, maxLines = titleLines)
    }
    if (titleHeight > 0f) column.advance(-(titleHeight - frame.margin * 0.4f))
    column.title(baseSize = titleSize, maxLines = titleLines)
    column.subtitle()
    column.score(baseSize = 54f)

    drawBannerRail(frame = frame, top = header + frame.margin * 0.55f)

    val railRoom = BANNER_RAIL_HEIGHT * frame.unit
    val reserved = railRoom + frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    column.moveTo(header + railRoom + frame.gutter * 0.4f)
    column.synopsis(maxLines = frame.synopsisLines(bottom, column.y, reserved, cap = 8))
    column.trailingBlocks(bottom)
}

/**
 * How tall Banner's band has to be for the headline not to reach past the rail.
 *
 * Measured by running the same column the layout runs, so the two cannot disagree
 * about a theme's line height, how many lines the title took, or whether the title
 * is on at all. A band fixed at 42% was right for a one-line title and wrong for
 * every other case the studio can produce.
 */
private fun DrawScope.bannerHeadroom(
    frame: PosterFrame,
    titleSize: Float,
    titleLines: Int
): Float {
    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = frame.width - frame.margin * 2f,
        gap = frame.gutter * 0.8f,
        startY = 0f
    )
    val headline = column.estimate {
        column.title(baseSize = titleSize, maxLines = titleLines)
        column.subtitle()
        column.score(baseSize = 54f)
    }
    if (headline <= 0f) return 0f
    return frame.margin * 1.4f +
        (headline - frame.margin * 0.4f).coerceAtLeast(0f) +
        frame.margin * 0.55f +
        BANNER_RAIL_HEIGHT * frame.unit +
        // Not the margin alone: the rail's own bottom edge is what the synopsis
        // clears, so anything that fits by less than its line height is a collision.
        // The last term is slack for `measurePosterText` rounding its constraint
        // down and for a theme whose line height is set above the 1.06 assumed here -
        // a collision between the headline and the rail is the one failure that looks
        // like a bug in the theme rather than in this measurement.
        frame.gutter * 0.4f +
        frame.margin * 0.7f +
        12f * frame.unit
}

/**
 * Banner's rail: the facts across the full width, divided by the page's hairlines.
 *
 * It reads `metaLine`, so switching a fact off in the Content tab takes it off the
 * rail too. When the reader has switched every fact off the rail is not drawn at
 * all rather than left as an empty box.
 */
private fun DrawScope.drawBannerRail(frame: PosterFrame, top: Float) {
    val facts = bannerRail(frame)
    if (facts.isEmpty()) return
    val margin = frame.margin
    val fullWidth = frame.width - margin * 2f
    val cellWidth = fullWidth / facts.size
    posterRule(
        x = margin,
        y = top,
        width = fullWidth,
        color = frame.palette.hairline,
        thickness = 1.4f * frame.unit
    )
    facts.forEachIndexed { index, fact ->
        val x = margin + cellWidth * index
        if (index > 0) {
            drawLine(
                color = frame.palette.hairline,
                start = Offset(x, top + 10f * frame.unit),
                end = Offset(x, top + (BANNER_RAIL_HEIGHT - 12f) * frame.unit),
                strokeWidth = frame.unit
            )
        }
        val labelStyle = frame.typography.label(16f * frame.unit).copy(
            color = frame.palette.inkMuted
        )
        val valueStyle = frame.typography.body(30f * frame.unit).copy(
            color = frame.palette.ink
        )
        val label = frame.measurePosterText(
            fact.label.uppercase(),
            labelStyle,
            cellWidth - frame.gutter,
            maxLines = 1
        )
        drawPosterText(label, x + frame.gutter * 0.3f, top + 14f * frame.unit)
        val value = frame.measurePosterText(
            fact.value,
            valueStyle,
            cellWidth - frame.gutter,
            maxLines = 2
        )
        drawPosterText(value, x + frame.gutter * 0.3f, top + 14f * frame.unit + label.size.height)
    }
}

/** The three facts Banner divides its rail between, in the order a poster reads. */
private fun bannerRail(frame: PosterFrame): List<PosterFact> {
    val order = listOf(
        PosterElement.EPISODES,
        PosterElement.CHAPTERS,
        PosterElement.VOLUMES,
        PosterElement.FORMAT,
        PosterElement.RELEASE,
        PosterElement.STATUS,
        PosterElement.RANK
    )
    return order.mapNotNull { element ->
        if (!frame.shows(element)) {
            null
        } else {
            frame.content.facts.firstOrNull { it.element == element }
        }
    }.take(3)
}

/**
 * Noir's four corner arms, drawn over whatever picture is behind them.
 *
 * Shared by Stack and Banner because the theme frames a picture the same way
 * wherever it finds one; a second copy of the loop is how the two would drift.
 */
private fun DrawScope.drawNoirBrackets(frame: PosterFrame, rect: Rect) {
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
    val titleBottom = drawEditorialTitle(frame, margin, mastheadBottom, fullWidth)

    val bottomMetaY = frame.height - margin - 42f * frame.unit
    val spread = spreadColumns(frame, margin, fullWidth, titleBottom)
    drawEditorialLeftColumn(frame, spread, bottomMetaY)
    drawEditorialRightColumn(frame, spread)
    drawEditorialFootline(frame, margin, fullWidth, bottomMetaY)
}

/** Editorial's headline and standfirst, returning the cursor below them. */
private fun DrawScope.drawEditorialTitle(
    frame: PosterFrame,
    x: Float,
    top: Float,
    width: Float
): Float {
    var cursor = top
    if (frame.shows(PosterElement.TITLE)) {
        val titleHeight = drawPosterTitle(
            frame = frame,
            x = x,
            y = cursor,
            width = width,
            baseSize = 108f,
            maxLines = 3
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
        )
    )
    if (frame.visibleCustomTexts.isNotEmpty()) {
        left.customTexts(maxLines = 3, bottom = bottom)
    }
    if (left.canDraw(bottom, frame.unit * 40f)) left.genres()
}

/** The right column: the cover as a plate, then score and crew underneath it. */
private fun DrawScope.drawEditorialRightColumn(
    frame: PosterFrame,
    spread: EditorialSpread
) {
    // The plate is capped so score and crew stay on the page even on a tall poster.
    var rightTop = spread.top
    if (frame.showsCoverArt) {
        val image = frame.coverImage
        if (image != null) {
            val artHeight = min(frame.height * 0.34f, spread.rightWidth * 1.28f)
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
    val right = PosterColumn(
        scope = this,
        frame = frame,
        x = spread.rightX,
        width = spread.rightWidth,
        gap = frame.gutter * 0.7f,
        startY = rightTop
    )
    // Everything the column holds has to be on the page: this used to draw the
    // score and the crew with no floor at all, so a long title in the full-width
    // headline pushed the spread down and the credit was clipped by the bitmap -
    // at the same edge on the preview, which is why it looked like nothing.
    // The estimate is the column's own height, and the overflow is taken out here
    // rather than from the title every layout shares.
    val height = right.estimate { right.score(baseSize = 58f); right.credits() }
        .coerceAtLeast(0f)
    val floor = frame.height - frame.margin
    val overflow = (right.y + height - floor).coerceAtLeast(0f)
    if (overflow > 0f) right.advance(-overflow)
    right.score(baseSize = 58f)
    right.credits()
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

private fun DrawScope.drawSpotlightScrim(frame: PosterFrame) {
    val dark = frame.design.theme == PosterTheme.CINEMATIC
    val bottom = if (dark) Color.Black.copy(alpha = 0.94f) else frame.palette.paper
    drawRect(
        brush = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = if (dark) 0.30f else 0.16f),
            0.34f to Color.Transparent,
            0.58f to bottom.copy(alpha = if (dark) 0.35f else 0.30f),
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
private fun PosterFrame.synopsisLines(bottom: Float, top: Float, reserved: Float, cap: Int): Int {
    val lineHeight = 30f * unit * 1.45f
    return ((bottom - top - reserved) / lineHeight).toInt().coerceIn(0, cap)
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
private fun PosterFrame.reservedBelow(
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