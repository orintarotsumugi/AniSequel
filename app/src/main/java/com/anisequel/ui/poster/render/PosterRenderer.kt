package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontFamily
import kotlin.math.min

/**
 * Paints a finished [PosterPlan].
 *
 * There is no layout in this file: every x and y comes from the plan, and a block's
 * lines are painted in the order they were placed. That is the property the poster
 * subsystem exists to have - the drawing pass can only draw what was planned, and
 * cannot place anything, probe anything, or re-measure anything.
 *
 * The plan is in design units; a canvas is in whatever pixels the preview's layer or
 * the exporter's bitmap has. The renderer scales the plan, it does not lay it out
 * again, which is why a 1080 preview and a 3840 export are the same poster.
 */
internal fun DrawScope.drawPoster(plan: PosterPlan) {
    if (size.width <= 0f || plan.size.width <= 0f) return
    // The one place design units become pixels. The whole plan is scaled by the
    // canvas transform and every paint stays in design units, so glyphs, shapes
    // and positions all scale together exactly once. (Scaling the paints *and*
    // transforming, as the preview once did, shrank the type twice over: the
    // shapes landed at the planned size and the words a full scale further down.
    // Scaling neither and planning at output pixels, as the exporter once did,
    // left every absolute gap and font size unscaled at 4K.)
    withTransform({
        scale(
            scaleX = size.width / plan.size.width,
            scaleY = size.height / plan.size.height,
            pivot = Offset.Zero
        )
    }) {
        clipRect(0f, 0f, plan.size.width, plan.size.height) {
            plan.shapes.forEach { drawShape(it) }
            plan.blocks.forEach { block ->
                val paint = paintFor(block)
                block.lines.forEach { line ->
                    drawLineOfText(line.text, line.x, line.top, paint)
                }
            }
        }
    }
}

private fun DrawScope.drawShape(shape: PosterShape) {
    when (shape) {
        is PosterRect -> drawPosterRect(shape.rect, shape.color)
        is PosterGradient -> drawPosterGradient(shape.rect, shape.brush)
        is PosterArt -> drawPosterArt(shape.image, shape.rect, shape.corner, shape.alpha, shape.focusY)
        is PosterArtPlaceholder -> drawPosterPlaceholder(shape)
        is PosterChip -> drawPosterChip(shape.rect, shape.fill, shape.outline, shape.corner, shape.outlineWidth)
        is PosterRule -> drawPosterRule(shape.x, shape.y, shape.width, shape.color, shape.thickness, shape.dashed)
        is PosterLine -> drawLine(
            color = shape.color,
            start = shape.start,
            end = shape.end,
            strokeWidth = shape.thickness
        )
        is PosterOutline -> {
            if (shape.corner <= 0f) {
                drawRect(
                    color = shape.color,
                    topLeft = shape.rect.topLeft,
                    size = shape.rect.size,
                    style = Stroke(width = shape.thickness)
                )
            } else {
                drawRoundRect(
                    color = shape.color,
                    topLeft = shape.rect.topLeft,
                    size = shape.rect.size,
                    cornerRadius = CornerRadius(shape.corner, shape.corner),
                    style = Stroke(width = shape.thickness)
                )
            }
        }
        is PosterCircle -> drawPosterCircle(
            // Design units, like every other coordinate inside withTransform;
            // `size` here is still the canvas' pixel size and clipped the spot
            // circle to a rectangle the transform had already left behind.
            bounds = shape.clip,
            center = shape.center,
            radius = shape.radius,
            color = shape.color
        )
    }
}

/**
 * The stand-in for a title with no artwork.
 *
 * Not a grey box: a poster whose picture failed to load should still look designed,
 * so the tile carries the title's initials in the theme's own inks, with the
 * wordmark under them. It is drawn here rather than baked into a bitmap because the
 * export must not depend on what the screen happens to have rendered.
 */
private fun DrawScope.drawPosterPlaceholder(shape: PosterArtPlaceholder) {
    val rect = shape.rect
    val corner = shape.corner
    fun fill(color: Color) {
        if (corner > 0f) {
            drawRoundRect(
                color = color,
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = CornerRadius(corner, corner)
            )
        } else {
            drawPosterRect(rect, color)
        }
    }
    fill(shape.housing ?: shape.paper)
    val path = Path().apply {
        if (corner > 0f) {
            addRoundRect(RoundRect(rect, CornerRadius(corner, corner)))
        } else {
            addRect(rect)
        }
    }
    // Two diagonal stripes of the accent, faint enough to read as paper texture.
    clipPath(path) {
        val stripe = rect.width * 0.12f
        drawPosterPolygon(
            points = listOf(
                Offset(rect.left, rect.bottom),
                Offset(rect.left + stripe * 2.4f, rect.bottom),
                Offset(rect.left + stripe * 4.4f, rect.top),
                Offset(rect.left + stripe * 2f, rect.top)
            ),
            color = shape.accent.copy(alpha = 0.10f)
        )
        drawPosterPolygon(
            points = listOf(
                Offset(rect.right - stripe * 3.2f, rect.bottom),
                Offset(rect.right, rect.bottom),
                Offset(rect.right, rect.top),
                Offset(rect.right - stripe * 1.2f, rect.top)
            ),
            color = shape.accent.copy(alpha = 0.08f)
        )
    }
    // At the slot's focus, sized by the slot's smaller side but capped as a
    // share of its height too: on a full-page slot both were the page width,
    // and the initials came out headline-sized, standing behind the actual
    // headline (Spotlight) or under it (Banner's wordmark).
    val typeSize = (min(rect.width, rect.height) * 0.24f).coerceAtLeast(12f)
    val paint = PosterPaint(
        color = shape.ink.copy(alpha = 0.72f),
        family = FontFamily.SansSerif,
        size = typeSize,
        weight = 700
    )
    val initialsWidth = drawScopeMeasure(shape.initials, paint)
    val centreY = rect.top + rect.height * shape.focusY.coerceIn(0.18f, 0.62f)
    val initialsTop = centreY - typeSize / 2f - typeSize * 0.12f
    drawLineOfText(shape.initials, rect.left + (rect.width - initialsWidth) / 2f, initialsTop, paint)
    if (shape.wordmark && rect.height > 120f) {
        val markPaint = PosterPaint(
            color = shape.ink.copy(alpha = 0.34f),
            family = FontFamily.SansSerif,
            size = typeSize * 0.12f,
            weight = 500
        )
        val mark = "ANISEQUEL"
        val markWidth = drawScopeMeasure(mark, markPaint)
        // Under the initials, travelling with them: at the slot's foot it sat
        // exactly where Banner sets its headline.
        drawLineOfText(
            mark,
            rect.left + (rect.width - markWidth) / 2f,
            (centreY + typeSize * 0.75f).coerceAtMost(rect.bottom - typeSize * 0.3f),
            markPaint
        )
    }
}

/** The width the canvas' own font will give [text], for centring a stand-in. */
private fun DrawScope.drawScopeMeasure(text: String, paint: PosterPaint): Float =
    paint.textPaint.measureText(text)

/**
 * The font for one block, in design units.
 *
 * The canvas transform in [drawPoster] does the scaling, so the paint is sized
 * in the plan's own units: a 46-unit headline is a 46-unit paint at every output
 * size, and the transform makes it 46 pixels on a 1080 preview and 163 on a 4K
 * export. Nothing else about the plan changes with the output size, which is
 * what keeps the two drawings identical.
 */
private fun paintFor(block: PosterTextBlock): PosterPaint = PosterPaint(
    color = block.color,
    family = when (block.style.face) {
        PosterTextFace.SERIF -> FontFamily.Serif
        else -> FontFamily.SansSerif
    },
    size = block.style.size,
    weight = block.style.weight,
    // The planner measures tracking into every line's width; without it here
    // the drawn line ran narrower than its planned slot (or wider for
    // negative tracking), so labels drifted and end-aligned lines pulled in.
    tracking = block.style.tracking
)
