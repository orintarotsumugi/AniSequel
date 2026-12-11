package com.anisequel.ui.poster

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterFact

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
 *
 * ## Why this is its own file
 *
 * It is the one layout that does not draw through a single column: the band and the
 * rail are two fixed regions the copy is re-anchored between, and the rail is a
 * vocabulary no other layout has. It was living at the end of `PosterLayouts.kt`
 * because that is where it was written, which took that file past the size ceiling
 * and made the reader hold two different drawing models at once.
 */

/**
 * The rail's height in design pixels at 1080 wide, for this poster's type scale.
 *
 * Read by both the layout that reserves the room and the rail that fills it, so a
 * taller rail cannot silently start overlapping the synopsis. It was a constant
 * 78 units while the two type styles under it scale with the reader's text size:
 * at 125% the label and value together were taller than the reserved strip, and
 * the value was set through the first line of the story.
 */
private fun bannerRailHeight(frame: PosterFrame): Float =
    // label at 14 units, then the value at 30 units on the same line height the
    // body style gives it, then the rail's own bottom inset.
    14f * frame.unit +
        30f * frame.unit * frame.typography.scale * 1.45f +
        20f * frame.unit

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
    val railRoom = bannerRailHeight(frame)
    val reservedBelow = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = true
    )
    // The band's height and the title line count it can afford, fitted together:
    // see `bannerHeader` for why the ceiling is derived, not a share.
    val (lines, header) = bannerHeader(frame, titleSize, titleLines, railRoom, reservedBelow)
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
    // facts. `bannerHeadroom` already reserved the room for it.
    //
    // The lift used to subtract the *title's* height alone, while the block also
    // contains the alternate spelling and the score. Those two are scaled by the
    // reader's text size and are not part of the title's measured height, so at
    // 125% the block hung below the band and the score's label was set through
    // the rail. The whole block is measured now and anchored above the rail.
    val headlineHeight = column.estimate {
        column.title(baseSize = titleSize, maxLines = lines)
        column.subtitle()
        column.score(baseSize = 54f)
    }
    column.moveTo((header - frame.margin - headlineHeight).coerceAtLeast(frame.margin))
    column.title(baseSize = titleSize, maxLines = lines)
    column.subtitle()
    // The score alone here, and the count in the rail below. Banner's whole point is
    // that the rail still reads when the bottom of the picture is cropped, so the
    // count belongs in it - but drawing the shared row put the same number in the
    // band as well, twice on one poster.
    column.score(baseSize = 54f)

    // The rail is not at the band's edge: it starts another 0.55 margins down.
    // The synopsis used to start only `railRoom` below the band, which put the
    // first line of the story about 44 units *inside* the rail, and then counted
    // the rail again in the story's reserved height. It now starts below the
    // rail's actual bottom and reserves only the blocks that follow it.
    val railTop = header + frame.margin * 0.55f
    drawBannerRail(frame = frame, top = railTop)

    column.moveTo(railTop + railRoom + frame.gutter * 0.4f)
    column.synopsis(
        maxLines = frame.synopsisLines(bottom, column.y, reservedBelow, cap = 8),
        bottom = (bottom - reservedBelow).coerceAtLeast(0f)
    )
    column.trailingBlocks(bottom)
}

/**
 * The title line count and band height fitted together.
 *
 * The band's ceiling is set by what the copy area below it needs - the rail, two
 * lines of story and the reserved blocks - not by a share of the height. A fixed
 * 62% cap failed the other way on a short page: when the headline needed more
 * than the cap, the band stayed capped and the title was drawn *above the top of
 * the poster* (the bottom-anchored advance has nowhere else to put it), clipped
 * by the bitmap edge. So the title gives up lines while the band is over its
 * ceiling, and a one-line headline is allowed the whole room it needs - the
 * synopsis below it floors to zero lines instead of the title leaving the page.
 */
private fun DrawScope.bannerHeader(
    frame: PosterFrame,
    titleSize: Float,
    titleLines: Int,
    railRoom: Float,
    reservedBelow: Float
): Pair<Int, Float> {
    val synopsisMinimum = if (frame.shows(PosterElement.SYNOPSIS)) {
        2f * 30f * frame.unit * 1.45f
    } else {
        0f
    }
    val headerCap = minOf(
        frame.height * 0.62f,
        frame.height - frame.margin - frame.margin * 0.55f - railRoom -
            frame.gutter * 0.4f - synopsisMinimum - reservedBelow
    ).coerceAtLeast(frame.height * 0.42f)
    var lines = titleLines
    var headroom = bannerHeadroom(frame, titleSize, lines)
    while (lines > 1 && headroom > headerCap) {
        lines--
        headroom = bannerHeadroom(frame, titleSize, lines)
    }
    val header = if (lines > 1) {
        (frame.height * 0.42f).coerceAtLeast(headroom).coerceAtMost(headerCap)
    } else {
        (frame.height * 0.42f).coerceAtLeast(headroom)
    }
    return lines to header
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
        // The score alone, matching the layout: the count's row would be measured
        // into a band the layout never puts it in, and an estimate that disagrees
        // with the drawing is how the rail ended up over the headline.
        column.score(baseSize = 54f)
    }
    if (headline <= 0f) return 0f
    return frame.margin * 1.4f +
        (headline - frame.margin * 0.4f).coerceAtLeast(0f) +
        frame.margin * 0.55f +
        bannerRailHeight(frame)
}

private fun DrawScope.drawBannerRail(frame: PosterFrame, top: Float) {
    val facts = bannerRail(frame)
    if (facts.isEmpty()) return
    val margin = frame.margin
    val fullWidth = frame.width - margin * 2f
    val cellWidth = fullWidth / facts.size
    val railHeight = bannerRailHeight(frame)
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
                end = Offset(x, top + railHeight - 12f * frame.unit),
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
        drawPosterText(label, x + frame.gutter * 0.3f, top + 10f * frame.unit)
        // One line, as the rail is designed: a wrapped second line is drawn past
        // the rail's reserved height and into the synopsis that starts under it,
        // because the reservation is the rail's own height, not this fact's.
        val value = frame.measurePosterText(
            fact.value,
            valueStyle,
            cellWidth - frame.gutter,
            maxLines = 1
        )
        drawPosterText(value, x + frame.gutter * 0.3f, top + 10f * frame.unit + label.size.height)
    }
}

/**
 * Which three facts the rail carries.
 *
 * The count leads because it is the one thing a banner is scanned for, and it is
 * the same number the headline draws beside the score on the four column layouts -
 * the rail is where Banner puts it instead, not a second place. Rank stays out
 * for the mirror reason: the score block in the band already prints it under the
 * score, and the rail repeating it put the same rank on the poster twice.
 */
private fun bannerRail(frame: PosterFrame): List<PosterFact> {
    val order = listOf(
        PosterElement.EPISODES,
        PosterElement.CHAPTERS,
        PosterElement.VOLUMES,
        PosterElement.FORMAT,
        PosterElement.RELEASE,
        PosterElement.STATUS
    )
    return order.mapNotNull { element ->
        if (!frame.shows(element)) {
            null
        } else {
            frame.content.facts.firstOrNull { it.element == element }
        }
    }.take(3)
}
