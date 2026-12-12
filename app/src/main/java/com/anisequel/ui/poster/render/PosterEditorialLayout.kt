package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterTheme

/**
 * EDITORIAL: a spread, not a column.
 *
 * A plate of artwork above a headline that spans the page, then two columns under a
 * rule: the story at the left, the numbers and the crew at the right. It is the one
 * composition that reads like a programme rather than a poster, and the one that
 * gains the most from a tall frame.
 *
 * The columns are planned independently - each one measures what it places - so an
 * unusually long studio name in the right column cannot shorten the story in the
 * left one. Only the footline is shared: whichever column ends lower is what the
 * trim has to hold.
 */
internal fun editorial(scene: PosterScene, planner: PosterPlanner) {
    val kit = PosterLayoutKit(scene, planner)
    scene.paper()

    // The masthead first: EDITORIAL is the programme, and a programme prints its
    // name above everything else, with the issue line flush right of it on the
    // same line. The issue line is measured into the room the masthead leaves -
    // measured across the full width and drawn at the margin (the old way) it
    // printed straight through "ANISEQUEL".
    val mastBottom = editorialMasthead(scene, kit)

    // A landscape frame gets a full-bleed plate; a portrait one keeps the margins so
    // the spread reads as printed matter rather than as a photograph.
    // Capped by the page as well as by the width, and sized *after* the headline
    // is measured: on a wide frame the width-based plate height below is taller
    // than the page, and the headline was planned underneath a plate that had
    // already run past the trim, its second line dropped by the finish step.
    // The plate takes the room the measured headline and the columns leave.
    val bottom = scene.height - scene.margin
    val gutter = scene.gutter * 1.3f
    val leftWidth = if (scene.landscape) (scene.columnWidth - gutter) * 0.58f else scene.columnWidth
    val rightWidth = if (scene.landscape) scene.columnWidth - leftWidth - gutter else scene.columnWidth
    val rightLeft = scene.columnLeft + leftWidth + gutter
    val titleSize = scene.width * 0.082f
    fun headlineHeight(lines: Int): Float = kit.editorialHeadlineHeight(lines, titleSize)
    // Room the columns under the headline need at minimum: two story lines, the
    // numbers, and the trailing blocks - measured, not guessed.
    val belowHeadline = planner.body(scene.width * 0.025f).lineHeight * 2f +
        kit.scoreRowHeight(rightWidth, scene.width * 0.06f) +
        kit.trailingHeight(scene.columnLeft, scene.columnWidth, bottom, mastBottom)
    var titleLines = 2
    while (titleLines > 1 &&
        headlineHeight(titleLines) > bottom - mastBottom - belowHeadline - 18f
    ) {
        titleLines--
    }
    val headline = headlineHeight(titleLines)
    val plate = editorialPlate(scene, kit, mastBottom, bottom, headline, belowHeadline)
    val top = if (plate != null) plate.bottom + scene.margin * 0.42f else mastBottom

    // The headline spans the page: a title that only fits a narrow column is not the
    // headline of a programme.
    var y = editorialHeadline(scene, kit, top, titleSize, titleLines)

    // In one column the story is trimmed to leave the numbers their room, which is the
    // only place a portrait editorial has to trade.
    val portraitTail = if (scene.landscape) 0f else kit.scoreRowHeight(rightWidth, scene.width * 0.06f) + 30f
    val storyEnd = editorialStory(scene, kit, y, leftWidth, bottom, portraitTail)
    val right = editorialRightColumn(scene, kit, y, storyEnd, rightLeft, rightWidth, bottom)

    // The footline: the issue line of a printed programme, measured so it sits on the
    // trim rather than wherever the last block happened to end.
    editorialFootline(scene, kit, maxOf(right, storyEnd), bottom)
    scene.frame()
}

/** The masthead, its rule and the claimed masthead region. Returns the masthead's foot. */
private fun editorialMasthead(scene: PosterScene, kit: PosterLayoutKit): Float {
    val mastTop = scene.margin * 0.85f
    val mastHeight = kit.masthead(scene.columnLeft, mastTop, scene.columnWidth)
    val mastBottom = mastTop + mastHeight + 28f
    scene.rule(
        scene.columnLeft, mastTop + mastHeight + 10f, scene.columnWidth,
        scene.palette.accent, thickness = 2f
    )
    scene.claim(
        PosterRegion.MASTHEAD,
        Rect(scene.columnLeft, mastTop, scene.columnLeft + scene.columnWidth, mastBottom)
    )
    return mastBottom
}

/** Editorial's headline block at [lines] title lines, gaps included. */
private fun PosterLayoutKit.editorialHeadlineHeight(lines: Int, titleSize: Float): Float {
    var total = titleHeight(columnWidth, lines, titleSize) + 6f
    val subtitle = subtitleHeight(columnWidth, width * 0.023f)
    if (subtitle > 0f) total += subtitle + 4f
    val meta = metaHeight(columnWidth, width * 0.021f)
    if (meta > 0f) total += 4f + meta + 16f
    return total
}

/**
 * The plate, sized after the measured headline and capped by the page:
 * the room the headline and columns leave, or nothing if there is no art
 * or no readable room for it.
 */
private fun editorialPlate(
    scene: PosterScene,
    kit: PosterLayoutKit,
    mastBottom: Float,
    bottom: Float,
    headline: Float,
    belowHeadline: Float
): Rect? {
    val preferredPlate = if (scene.landscape) {
        scene.height * 0.46f
    } else if (scene.wide) {
        minOf(scene.width * 0.42f, scene.height * 0.52f)
    } else {
        minOf(scene.width * 0.50f, scene.height * 0.42f)
    }
    val plateRoom = (bottom - mastBottom - scene.margin * 0.42f - headline - 18f - belowHeadline)
        .coerceAtLeast(0f)
    val plateHeight = minOf(preferredPlate, plateRoom)
    if (!kit.showsArt || plateHeight <= 0f) return null
    val plate = Rect(
        left = if (scene.landscape) 0f else scene.columnLeft,
        top = mastBottom,
        right = if (scene.landscape) scene.width else scene.columnLeft + scene.columnWidth,
        bottom = mastBottom + plateHeight
    )
    scene.claim(PosterRegion.ART_BAND, plate)
    scene.artOffsetBlock(plate)
    scene.art(plate, focusY = 0.4f, banner = scene.landscape)
    if (scene.theme.id == PosterTheme.MAGAZINE) {
        scene.add(PosterOutline(plate.insetBy(2f), scene.palette.ink.copy(alpha = 0.85f), thickness = 1.6f))
    }
    if (scene.theme.id == PosterTheme.NOIR) scene.noirBrackets(plate)
    return plate
}

/** The spanning headline and its rule. Returns the y below the rule. */
private fun editorialHeadline(
    scene: PosterScene,
    kit: PosterLayoutKit,
    top: Float,
    titleSize: Float,
    titleLines: Int
): Float {
    var y = top
    y += kit.title(scene.columnLeft, y, scene.columnWidth, size = titleSize, maxLines = titleLines) + 6f
    val subtitleHeight = kit.subtitle(scene.columnLeft, y, scene.columnWidth, size = scene.width * 0.023f)
    if (subtitleHeight > 0f) y += subtitleHeight + 4f
    val metaHeight = kit.meta(scene.columnLeft, y + 4f, scene.columnWidth, size = scene.width * 0.021f)
    if (metaHeight > 0f) y += metaHeight + 16f
    scene.claim(PosterRegion.HEADER, Rect(scene.columnLeft, top, scene.columnLeft + scene.columnWidth, y))
    scene.rule(scene.columnLeft, y, scene.columnWidth, scene.palette.ink.copy(alpha = 0.75f), thickness = 2.5f)
    return y + 18f
}

/** The story column. Returns where it ends. */
private fun editorialStory(
    scene: PosterScene,
    kit: PosterLayoutKit,
    y: Float,
    leftWidth: Float,
    bottom: Float,
    portraitTail: Float
): Float {
    val storyEnd = y + kit.synopsis(
        left = scene.columnLeft,
        top = y,
        width = leftWidth,
        bottom = bottom - portraitTail,
        maxLines = if (scene.landscape) 12 else 18,
        size = scene.width * 0.025f
    )
    if (scene.landscape) {
        scene.claim(PosterRegion.SPREAD_LEFT, Rect(scene.columnLeft, y, scene.columnLeft + leftWidth, storyEnd))
    }
    return storyEnd
}

/** Everything right of (landscape) or below (portrait) the story. Returns where it ends. */
private fun editorialRightColumn(
    scene: PosterScene,
    kit: PosterLayoutKit,
    y: Float,
    storyEnd: Float,
    rightLeft: Float,
    rightWidth: Float,
    bottom: Float
): Float {
    if (scene.landscape) {
        var right = y
        right += kit.score(rightLeft, right, rightWidth, size = scene.width * 0.062f) + 16f
        if (right < bottom) {
            scene.rule(rightLeft, right, rightWidth, scene.palette.hairline, thickness = 1f)
            right += 14f
        }
        if (right < bottom) right += kit.credits(rightLeft, right, rightWidth, bottom) + 10f
        if (right < bottom) right += kit.customTexts(rightLeft, right, rightWidth, bottom)
        if (right < bottom) right += kit.genres(rightLeft, right + 8f, rightWidth, bottom = bottom)
        scene.claim(PosterRegion.SPREAD_RIGHT, Rect(rightLeft, y, rightLeft + rightWidth, right))
        return right
    }
    var right = storyEnd
    right += kit.scoreRow(scene.columnLeft, right + 18f, rightWidth, size = scene.width * 0.06f, withEpisodes = true)
        .let { if (it > 0f) it + 26f else 0f }
    if (right < bottom) right += kit.genres(scene.columnLeft, right, rightWidth, bottom = bottom) + 10f
    if (right < bottom) right += kit.customTexts(scene.columnLeft, right, rightWidth, bottom)
    if (right < bottom) right += kit.credits(scene.columnLeft, right, rightWidth, bottom)
    return right
}

/** The footline, when whichever column ends lower leaves it room. */
private fun editorialFootline(scene: PosterScene, kit: PosterLayoutKit, footline: Float, bottom: Float) {
    if (footline >= bottom - 20f) return
    scene.rule(scene.columnLeft, bottom - 26f, scene.columnWidth, scene.palette.hairline, thickness = 1f)
    kit.footline(scene.columnLeft, bottom - 22f, scene.columnWidth, scene.palette.inkMuted, scene.width * 0.018f)
    scene.claim(PosterRegion.FOOTLINE, Rect(scene.columnLeft, bottom - 26f, scene.columnLeft + scene.columnWidth, bottom))
}

/** How tall the story would be if nothing were cut, for the footline's decision. */
internal fun PosterLayoutKit.synopsisHeight(width: Float, size: Float): Float {
    val text = content.synopsis ?: return 0f
    return PosterText.layout(text, planner.body(size), width, 40).height
}

/**
 * The issue line: the facts a programme prints along its trim.
 *
 * Not the metadata run - that one sits under the title where a reader looks first.
 * This is the line that says what edition of what this is, so it is the facts that
 * were *not* already said, which is why the count and the score are left out.
 */
internal fun PosterLayoutKit.footline(left: Float, top: Float, width: Float, color: Color, size: Float): Float {
    val text = content.metaLine(
        exclude = setOf(
            com.anisequel.domain.poster.PosterElement.EPISODES,
            com.anisequel.domain.poster.PosterElement.SCORE,
            com.anisequel.domain.poster.PosterElement.RANK
        )
    )
    if (text.isBlank()) return 0f
    // The same words the meta line under the headline already said (the usual
    // case when format is the only fact either line has): a footline that
    // repeats the standfirst is not an issue line, it is a stutter.
    if (text == content.metaLine()) return 0f
    val style = planner.label(size)
    val layout = PosterText.layout(text, style, width, 1, planner.alignment)
    planner.measure(PosterBlock.FOOTLINE, text, style, width, 1, color)
    planner.placeDrawn(
        block = PosterBlock.FOOTLINE,
        layout = layout,
        start = PosterText.alignedX(left, width, layout.width, planner.alignment),
        top = top,
        color = color
    )
    return layout.height
}

/**
 * The masthead and its issue line, on one line.
 *
 * The masthead is the layout's own name for the page and always sits at the
 * column's left; the issue line sits flush right in whatever room the masthead
 * leaves it. Neither takes the poster's text alignment - a masthead that moved
 * with the alignment slider would be a different publication on every setting.
 * Returns the masthead line's height.
 */
internal fun PosterLayoutKit.masthead(left: Float, top: Float, width: Float): Float {
    val style = planner.label(19f)
    val layout = PosterText.layout("ANISEQUEL", style, width, 1, PosterBlockAlign.START)
    val mastWidth = layout.width
    planner.measure(PosterBlock.MASTHEAD, "ANISEQUEL", style, width, 1, scene.palette.accent)
    planner.placeDrawn(
        block = PosterBlock.MASTHEAD,
        layout = layout,
        start = left,
        top = top,
        color = scene.palette.accent
    )
    val issue = content.issueLine
    if (issue.isNotBlank()) {
        val issueStyle = planner.label(18f)
        val room = (width - mastWidth - gutter * 1.5f).coerceAtLeast(gutter)
        val issueLayout = PosterText.layout(issue, issueStyle, room, 1, PosterBlockAlign.END)
        planner.measure(PosterBlock.ISSUE, issue, issueStyle, room, 1, scene.palette.inkMuted)
        planner.placeDrawn(
            block = PosterBlock.ISSUE,
            layout = issueLayout,
            start = left + width - issueLayout.width,
            top = top,
            color = scene.palette.inkMuted
        )
    }
    return layout.height
}
