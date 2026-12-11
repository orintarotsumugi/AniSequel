package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Rect
import com.anisequel.domain.poster.PosterTheme

/**
 * SPLIT: artwork on one half of the page, the type on the other.
 *
 * A proper two-column poster at every ratio: the cover gets a predictable
 * full-height column and the type gets the full height beside it. (The portrait
 * variant of this layout stacked the halves instead, which squeezed the whole
 * text column into the bottom 44% of a tall page and truncated the story to a
 * line - it read as Stack with a taller picture, not as a split.)
 *
 * The text column is narrow, so its headline is fitted to the room measured
 * before anything is placed: lines first, the column's own blocks next, and the
 * story takes what remains above the trailing reserve. The picture's column is
 * sized by the page, not by the copy, because beside the copy it costs the copy
 * nothing - which is the one layout where that order is safe.
 */
internal fun split(scene: PosterScene, planner: PosterPlanner) {
    val kit = PosterLayoutKit(scene, planner)
    val palette = scene.palette
    scene.paper()

    val bottom = scene.height - scene.margin
    val artWidth = scene.width * 0.46f
    val artHalf = Rect(0f, 0f, artWidth, scene.height)
    val hasArt = kit.showsArt
    val left = if (hasArt) artWidth + scene.gutter * 1.1f else scene.columnLeft
    val width = if (hasArt) {
        scene.width - left - scene.margin * 0.9f
    } else {
        scene.columnWidth
    }

    if (hasArt) {
        scene.claim(PosterRegion.ART_BAND, artHalf)
        scene.artOffsetBlock(artHalf)
        scene.art(artHalf, focusY = 0.4f)
        scene.artFrame(artHalf)
        // A hairline where the picture meets the type: the seam is the design.
        scene.add(
            PosterRect(
                Rect(artHalf.right - 1f, 0f, artHalf.right, scene.height),
                palette.hairline
            )
        )
    }

    val titleSize = scene.width * 0.088f
    val scoreSize = scene.width * 0.056f
    val storySize = scene.width * 0.026f
    // The headline fitted to the column's measured room, as in Stack: the tail
    // reserve and two story lines first, then the title gives up lines.
    val tail = kit.trailingHeight(left, width, bottom, scene.margin)
    val storyReserve = if (kit.content.synopsis != null) {
        planner.body(storySize).lineHeight * 2f
    } else {
        0f
    }
    fun headlineHeight(lines: Int): Float {
        var total = kit.titleHeight(width, lines, titleSize) + 4f
        val subtitle = kit.subtitleHeight(width, 27f)
        if (subtitle > 0f) total += 2f + subtitle + 8f
        val meta = kit.metaHeight(width, 24f)
        if (meta > 0f) total += 6f + meta + 16f
        val score = kit.scoreRowHeight(width, scoreSize)
        if (score > 0f) total += 18f + score + 18f + 14f
        return total
    }
    val headlineRoom = (bottom - scene.margin - tail - storyReserve - 16f).coerceAtLeast(0f)
    var titleLines = 4
    while (titleLines > 1 && headlineHeight(titleLines) > headlineRoom) titleLines--

    var y = scene.margin
    y += kit.title(left, y, width, size = titleSize, maxLines = titleLines) + 4f
    val subtitleHeight = kit.subtitle(left, y + 2f, width)
    if (subtitleHeight > 0f) y += subtitleHeight + 8f
    val metaHeight = kit.meta(left, y + 6f, width)
    if (metaHeight > 0f) y += metaHeight + 16f
    val scoreHeight = kit.scoreRow(left, y + 18f, width, size = scoreSize)
    if (scoreHeight > 0f) {
        // A rule under the row of numbers separates "what it is" from "what it is
        // about" the way a printed programme does.
        y += scoreHeight + 18f
        scene.rule(left, y, width, palette.hairline, thickness = 1f)
        y += 14f
    }

    y += kit.synopsis(left, y, width, bottom - tail - 16f, maxLines = 10, size = storySize) + 16f
    y += kit.trailing(left, y, width, bottom)

    if (hasArt && scene.theme.id == PosterTheme.NOIR) {
        scene.noirBrackets(artHalf)
    }
    scene.frame()
}
