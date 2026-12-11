package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * The canvas operations a poster is made of, all of them taking a finished
 * geometry.
 *
 * None of these measures anything or returns a height: a caller that wants to
 * know how tall a rule or a chip is reads the plan, which computed it before
 * anything was drawn. That is the division the whole renderer now rests on -
 * `PosterPlan` positions, `PosterRenderer` paints, and painting never decides
 * where anything goes.
 */

/** Draws [image] cropped to [rect] with its aspect ratio intact. */
fun DrawScope.drawPosterArt(
    image: ImageBitmap,
    rect: Rect,
    corner: Float = 0f,
    alpha: Float = 1f,
    /** 0 = top of the source, 0.5 = centre, 1 = bottom. */
    focusY: Float = 0.5f,
    filterQuality: FilterQuality = FilterQuality.High
) {
    if (rect.width <= 0f || rect.height <= 0f) return
    if (corner <= 0f) {
        drawPosterArtCropped(image, rect, alpha, focusY, filterQuality)
    } else {
        val path = Path().apply { addRoundRect(RoundRect(rect, CornerRadius(corner, corner))) }
        clipPath(path) { drawPosterArtCropped(image, rect, alpha, focusY, filterQuality) }
    }
}

/**
 * The largest source rectangle with the destination's ratio, positioned by focus.
 *
 * A poster must never stretch a face to fill a slot: a wide banner in a square
 * slot loses its edges, not its proportions. A floating-point destination is
 * fine here because [DrawScope.drawImage] takes integer pixel offsets and sizes.
 */
private fun DrawScope.drawPosterArtCropped(
    image: ImageBitmap,
    rect: Rect,
    alpha: Float,
    focusY: Float,
    filterQuality: FilterQuality
) {
    val destinationRatio = rect.width / rect.height
    val sourceRatio = image.width.toFloat() / image.height.toFloat()
    val sourceWidth: Int
    val sourceHeight: Int
    if (sourceRatio > destinationRatio) {
        sourceHeight = image.height
        sourceWidth = (image.height * destinationRatio).roundToInt().coerceAtLeast(1)
    } else {
        sourceWidth = image.width
        sourceHeight = (image.width / destinationRatio).roundToInt().coerceAtLeast(1)
    }
    val sourceX = (image.width - sourceWidth) / 2
    val maxSourceY = (image.height - sourceHeight).coerceAtLeast(0)
    val sourceY = (maxSourceY * focusY.coerceIn(0f, 1f)).roundToInt()
    drawImage(
        image = image,
        srcOffset = IntOffset(sourceX, sourceY),
        srcSize = IntSize(sourceWidth.coerceAtMost(image.width), sourceHeight.coerceAtMost(image.height)),
        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
        dstSize = IntSize(
            rect.width.roundToInt().coerceAtLeast(1),
            rect.height.roundToInt().coerceAtLeast(1)
        ),
        alpha = alpha,
        filterQuality = filterQuality
    )
}

/**
 * [text] on one line, left-aligned at [x].
 *
 * The plan placed every line, so this draws the one line it was given at the
 * position it was given, with no wrapping and no measurement.
 */
fun DrawScope.drawLineOfText(text: String, x: Float, y: Float, paint: PosterPaint) {
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val androidPaint = paint.textPaint
        // `Paint` places a line's glyphs from its left edge and ignores the y it is
        // given beyond the baseline offset, so the top of the line box is where the
        // plan put it.
        native.drawText(text, x, y + androidPaint.fontMetrics.ascent.let { -it }, androidPaint)
    }
}

/** A solid, dashed or dotted horizontal rule. */
fun DrawScope.drawPosterRule(
    x: Float,
    y: Float,
    width: Float,
    color: Color,
    thickness: Float,
    dashed: Boolean = false
) {
    drawLine(
        color = color,
        start = Offset(x, y),
        end = Offset(x + width, y),
        strokeWidth = thickness,
        pathEffect = if (dashed) {
            PathEffect.dashPathEffect(floatArrayOf(thickness * 3f, thickness * 2.5f))
        } else {
            null
        }
    )
}

/** A filled (or, when [fill] is off, outlined) capsule for a genre chip. */
fun DrawScope.drawPosterChip(
    rect: Rect,
    fill: Color?,
    outline: Color?,
    corner: Float,
    outlineWidth: Float = 1.1f
) {
    fill?.takeIf { it != Color.Transparent }?.let {
        drawRoundRect(
            color = it,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(corner, corner)
        )
    }
    outline?.takeIf { it != Color.Transparent }?.let {
        drawRoundRect(
            color = it,
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = outlineWidth)
        )
    }
}

fun DrawScope.drawPosterRect(rect: Rect, color: Color) {
    drawRect(color = color, topLeft = rect.topLeft, size = rect.size)
}

fun DrawScope.drawPosterGradient(rect: Rect, brush: Brush) {
    drawRect(brush = brush, topLeft = rect.topLeft, size = rect.size)
}

fun DrawScope.drawPosterPolygon(points: List<Offset>, color: Color) {
    if (points.size < 3) return
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    drawPath(path, color)
}

/** A circle clipped to [bounds], for the themes that print a spot colour. */
fun DrawScope.drawPosterCircle(bounds: Rect, center: Offset, radius: Float, color: Color) {
    clipPath(Path().apply { addRect(bounds) }) {
        drawCircle(color = color, radius = radius, center = center)
    }
}

fun Rect.insetBy(amount: Float): Rect = Rect(left + amount, top + amount, right - amount, bottom - amount)

fun rectOf(x: Float, y: Float, width: Float, height: Float): Rect =
    Rect(x, y, x + width.coerceAtLeast(0f), y + height.coerceAtLeast(0f))

fun sizeOf(rect: Rect): Size = Size(rect.width, rect.height)
