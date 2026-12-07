package com.anisequel.ui.poster

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterElement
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
 */

internal fun DrawScope.drawStackLayout(frame: PosterFrame) {
    val bottom = frame.height - frame.margin
    var contentTop = frame.margin
    if (frame.showsCoverArt) {
        val image = frame.coverImage
        if (image != null) {
            val artRect = if (frame.isCinematic) {
                Rect(0f, 0f, frame.width, frame.height * 0.52f)
            } else {
                val x = frame.margin
                val width = frame.width - frame.margin * 2f
                val height = min(frame.height * 0.44f, width * 1.18f)
                Rect(x, frame.margin, x + width, frame.margin + height)
            }
            if (frame.isColorful) {
                drawRoundRect(
                    color = frame.palette.accent,
                    topLeft = Offset(artRect.left + 14f * frame.unit, artRect.top + 14f * frame.unit),
                    size = Size(artRect.width, artRect.height),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                        30f * frame.unit,
                        30f * frame.unit
                    )
                )
            }
            if (frame.isMagazine) {
                drawRect(
                    color = frame.palette.ink,
                    topLeft = Offset(artRect.left + 10f * frame.unit, artRect.top + 10f * frame.unit),
                    size = Size(artRect.width, artRect.height)
                )
            }
            drawPosterArt(
                image = image,
                rect = artRect,
                corner = when (frame.design.theme) {
                    PosterTheme.COLORFUL -> 28f * frame.unit
                    PosterTheme.MINIMAL -> 3f * frame.unit
                    else -> 0f
                }
            )
            if (frame.isCinematic) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.58f to Color.Transparent,
                        1f to frame.palette.paper
                    ),
                    topLeft = Offset(0f, artRect.top),
                    size = Size(artRect.width, artRect.height)
                )
            }
            contentTop = artRect.bottom + frame.gutter
        }
    }
    if (!frame.showsCoverArt) contentTop = frame.margin

    val column = PosterColumn(
        scope = this,
        frame = frame,
        x = frame.margin,
        width = frame.width - frame.margin * 2f,
        gap = frame.gutter * 0.88f,
        startY = contentTop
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
    val lineHeight = 30f * frame.unit * 1.45f
    val synopsisLines = ((bottom - column.y - reserved) / lineHeight)
        .toInt()
        .coerceIn(0, 6)
    column.synopsis(maxLines = synopsisLines)
    if (frame.visibleCustomTexts.isNotEmpty()) {
        column.customTexts(maxLines = 2)
    }
    if (column.canDraw(bottom, frame.unit * 40f)) column.genres()
    if (column.canDraw(bottom, frame.unit * 50f)) column.credits()
}

internal fun DrawScope.drawSplitLayout(frame: PosterFrame) {
    val artOnEnd = frame.design.alignment == PosterAlignment.END
    val artWidth = frame.width * 0.43f
    var textX = frame.margin
    var textWidth = frame.width - frame.margin * 2f
    if (frame.showsCoverArt) {
        val image = frame.coverImage
        if (image != null) {
            val artRect = if (artOnEnd) {
                Rect(frame.width - artWidth, 0f, frame.width, frame.height)
            } else {
                Rect(0f, 0f, artWidth, frame.height)
            }
            if (frame.isColorful) {
                drawRect(
                    color = frame.palette.accent,
                    topLeft = Offset(
                        artRect.left + if (artOnEnd) -12f * frame.unit else 12f * frame.unit,
                        12f * frame.unit
                    ),
                    size = Size(artRect.width, artRect.height - 24f * frame.unit)
                )
            }
            drawPosterArt(image = image, rect = artRect, corner = 0f)
            if (frame.isMagazine) {
                drawRect(
                    color = frame.palette.ink,
                    topLeft = Offset(artRect.left, 0f),
                    size = Size(artRect.width, frame.height),
                    style = Stroke(width = 2f * frame.unit)
                )
            }
            if (frame.isCinematic) {
                val stops = if (artOnEnd) {
                    arrayOf(
                        0f to frame.palette.paper,
                        0.38f to frame.palette.paper.copy(alpha = 0f)
                    )
                } else {
                    arrayOf(
                        0f to frame.palette.paper.copy(alpha = 0f),
                        0.38f to frame.palette.paper
                    )
                }
                drawRect(
                    brush = Brush.horizontalGradient(*stops),
                    topLeft = artRect.topLeft,
                    size = Size(artRect.width, artRect.height)
                )
            }
            textX = if (artOnEnd) frame.margin else artWidth + frame.gutter
            textWidth = frame.width - artWidth - frame.gutter - frame.margin
        }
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
    val lineHeight = 30f * frame.unit * 1.45f
    val synopsisLines = ((bottom - column.y - reserved) / lineHeight)
        .toInt()
        .coerceIn(0, 9)
    column.synopsis(maxLines = synopsisLines)
    if (frame.visibleCustomTexts.isNotEmpty()) {
        column.customTexts(maxLines = 2)
    }
    if (column.canDraw(bottom, frame.unit * 40f)) column.genres()
    if (column.canDraw(bottom, frame.unit * 50f)) column.credits()
}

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
    val reserved = frame.reservedBelow(
        includeCredits = true,
        includeGenres = true,
        includeCustom = false
    )
    val lineHeight = 30f * frame.unit * 1.45f
    val synopsisLines = ((bottom - column.y - reserved) / lineHeight)
        .toInt()
        .coerceIn(0, 6)
    column.synopsis(maxLines = synopsisLines, baseSize = 29f)
    if (frame.visibleCustomTexts.isNotEmpty()) {
        column.customTexts(maxLines = 2)
    }
    if (column.canDraw(bottom, frame.unit * 40f)) column.genres()
    if (column.canDraw(bottom, frame.unit * 50f)) column.credits()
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
        val issueLayout = frame.measurePosterText(
            issue.uppercase(),
            issueStyle,
            fullWidth,
            maxLines = 1,
            align = PosterAlignment.END
        )
        drawPosterText(issueLayout, margin, top)
    }
    posterRule(
        x = margin,
        y = top + masthead.size.height + 10f * frame.unit,
        width = fullWidth,
        color = frame.palette.accent,
        thickness = 2f * frame.unit
    )

    var cursor = top + masthead.size.height + 28f * frame.unit
    if (frame.shows(PosterElement.TITLE)) {
        val titleHeight = drawPosterTitle(
            frame = frame,
            x = margin,
            y = cursor,
            width = fullWidth,
            baseSize = 108f,
            maxLines = 3
        )
        if (titleHeight > 0f) cursor += titleHeight + frame.gutter * 0.25f
        val subtitleHeight = drawPosterSubtitle(frame, margin, cursor, fullWidth)
        if (subtitleHeight > 0f) cursor += subtitleHeight + frame.gutter * 0.4f
    }
    posterRule(
        x = margin,
        y = cursor,
        width = fullWidth,
        color = frame.palette.hairline,
        thickness = frame.unit
    )
    cursor += frame.gutter * 0.7f

    val bottomMetaY = frame.height - margin - 42f * frame.unit
    val leftWidth = (fullWidth - frame.gutter) * 0.57f
    val rightWidth = fullWidth - leftWidth - frame.gutter
    val rightX = margin + leftWidth + frame.gutter

    val left = PosterColumn(
        scope = this,
        frame = frame,
        x = margin,
        width = leftWidth,
        gap = frame.gutter * 0.8f,
        startY = cursor
    )
    val customReserve = frame.visibleCustomTexts.size * 50f * frame.unit
    val genreReserve = if (frame.shows(PosterElement.GENRES)) 80f * frame.unit else 0f
    val lineHeight = 30f * frame.unit * 1.45f
    val synopsisLines = ((bottomMetaY - left.y - customReserve - genreReserve) / lineHeight)
        .toInt()
        .coerceIn(0, 10)
    left.synopsis(maxLines = synopsisLines)
    if (frame.visibleCustomTexts.isNotEmpty()) {
        left.customTexts(maxLines = 3)
    }
    if (left.canDraw(bottomMetaY, frame.unit * 40f)) left.genres()

    var rightTop = cursor
    if (frame.showsCoverArt) {
        val image = frame.coverImage
        if (image != null) {
            val artHeight = min(frame.height * 0.34f, rightWidth * 1.28f)
            if (frame.isColorful) {
                drawRect(
                    color = frame.palette.accent,
                    topLeft = Offset(rightX + 12f * frame.unit, rightTop + 12f * frame.unit),
                    size = Size(rightWidth, artHeight)
                )
            }
            drawPosterArt(
                image = image,
                rect = Rect(rightX, rightTop, rightX + rightWidth, rightTop + artHeight),
                corner = if (frame.isColorful) 24f * frame.unit else 0f
            )
            rightTop += artHeight + frame.gutter * 0.8f
        }
    }
    val right = PosterColumn(
        scope = this,
        frame = frame,
        x = rightX,
        width = rightWidth,
        gap = frame.gutter * 0.7f,
        startY = rightTop
    )
    right.score(baseSize = 58f)
    right.credits()

    val meta = frame.metaLine(
        exclude = setOf(
            PosterElement.FORMAT,
            PosterElement.SEASON,
            PosterElement.STATUS
        )
    )
    if (meta.isNotBlank()) {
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
            exclude = setOf(
                PosterElement.FORMAT,
                PosterElement.SEASON,
                PosterElement.STATUS
            ),
            maxLines = 1
        )
    }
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