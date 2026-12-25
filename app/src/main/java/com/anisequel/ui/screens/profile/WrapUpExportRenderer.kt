package com.anisequel.ui.screens.profile

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders the Wrap-Up share card to a fixed 1080 x 1920 PNG.
 *
 * ## Why a fixed size and fixed palette
 *
 * A shared recap is a document, not a screenshot. Capturing the screen would
 * carry the reader's display size, light/dark theme and what happened to be
 * scrolled into view; a fixed canvas gives every reader the same exported file
 * whatever their phone is doing. It also means the renderer never needs the
 * network or cover images - the card only prints numbers and titles the Wrap-Up
 * already computed.
 *
 * ## Why native text
 *
 * The same reason the poster renderer uses [CanvasDrawScope]: the compose draw
 * calls work into a bitmap with a Density(1f, 1f) and the platform's own text
 * paint places the glyphs at exact pixel coordinates. Measurement happens here
 * rather than by the layout system because this canvas never reflows.
 */
internal suspend fun renderWrapUpBitmap(card: WrapUpShareCard): Bitmap =
    withContext(Dispatchers.Default) {
        val width = WRAP_UP_SHARE_WIDTH
        val height = WRAP_UP_SHARE_HEIGHT
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap())
            CanvasDrawScope().draw(
                density = Density(1f, 1f),
                layoutDirection = LayoutDirection.Ltr,
                canvas = canvas,
                size = Size(width.toFloat(), height.toFloat())
            ) {
                drawWrapUpShareCard(card)
            }
        } catch (failure: Throwable) {
            // Same ownership rule as the poster: a failed or cancelled render
            // must not leak its multi-megabyte bitmap.
            bitmap.recycle()
            throw failure
        }
        bitmap
    }

internal const val WRAP_UP_SHARE_WIDTH = 1080
internal const val WRAP_UP_SHARE_HEIGHT = 1920

private const val SHARE_MARGIN = 72f
private const val SHARE_CONTENT_WIDTH = WRAP_UP_SHARE_WIDTH - SHARE_MARGIN * 2f

private val ShareBackgroundTop = Color(0xFF161226)
private val ShareBackgroundBottom = Color(0xFF2A1A3D)
private val ShareSurface = Color(0x1FFFFFFF)
private val ShareSurfaceStrong = Color(0x33FFFFFF)
private val ShareOnSurface = Color(0xFFF7F2FF)
private val ShareMuted = Color(0xFFB9AECF)
private val ShareAccent = Color(0xFF9C7CFF)
private val ShareAccentWarm = Color(0xFFFF9F6E)
private val ShareAccentMint = Color(0xFF6FE3C1)
private val ShareTrack = Color(0x2EFFFFFF)

private fun DrawScope.drawWrapUpShareCard(card: WrapUpShareCard) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(ShareBackgroundTop, ShareBackgroundBottom),
            startY = 0f,
            endY = WRAP_UP_SHARE_HEIGHT.toFloat()
        ),
        topLeft = Offset.Zero,
        size = Size(WRAP_UP_SHARE_WIDTH.toFloat(), WRAP_UP_SHARE_HEIGHT.toFloat())
    )
    // Soft accent wash behind the header; drawn as a circle rather than an
    // image so the export carries no assets that could disagree with the theme.
    drawCircle(
        color = ShareAccent.copy(alpha = 0.22f),
        radius = 360f,
        center = Offset(WRAP_UP_SHARE_WIDTH - 60f, 120f)
    )
    drawCircle(
        color = ShareAccentWarm.copy(alpha = 0.14f),
        radius = 260f,
        center = Offset(80f, 1640f)
    )

    var cursor = 70f
    cursor = drawShareHeader(card, cursor)
    cursor = drawShareHero(card, cursor + 34f)
    cursor = drawShareStats(card, cursor + 28f)
    if (card.topTitlesHeading != null && card.topTitles.isNotEmpty()) {
        cursor = drawShareTitles(card, cursor + 40f)
    }
    cursor = drawShareBreakdowns(card, cursor + 36f)
    drawShareFooter(card, cursor + 24f)
}

private fun DrawScope.drawShareHeader(card: WrapUpShareCard, top: Float): Float {
    val badgePaint = sharePaint(24f, ShareAccent, bold = true)
    val badgeText = "ANISEQUEL WRAP-UP"
    val badgeWidth = badgePaint.measureText(badgeText) + 48f
    drawRoundRect(
        color = ShareAccent.copy(alpha = 0.24f),
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(badgeWidth, 48f),
        cornerRadius = CornerRadius(24f, 24f)
    )
    drawTextTop(badgeText, SHARE_MARGIN + 24f, top + 11f, badgePaint)

    var cursor = top + 74f
    val namePaint = sharePaint(76f, ShareOnSurface, bold = true)
    drawFittedText(card.username, SHARE_MARGIN, cursor, namePaint, SHARE_CONTENT_WIDTH)
    cursor += 92f
    val periodPaint = sharePaint(38f, ShareAccentMint, bold = true)
    drawFittedText(card.periodTitle, SHARE_MARGIN, cursor, periodPaint, SHARE_CONTENT_WIDTH)
    cursor += 52f
    if (card.periodSubtitle.isNotBlank()) {
        val subPaint = sharePaint(27f, ShareMuted)
        drawFittedText(card.periodSubtitle, SHARE_MARGIN, cursor, subPaint, SHARE_CONTENT_WIDTH)
        cursor += 38f
    }
    return cursor
}

private fun DrawScope.drawShareHero(card: WrapUpShareCard, top: Float): Float {
    val height = 196f
    drawRoundRect(
        color = ShareSurface,
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(SHARE_CONTENT_WIDTH, height),
        cornerRadius = CornerRadius(40f, 40f)
    )
    val valuePaint = sharePaint(118f, ShareOnSurface, bold = true)
    drawTextTop(card.heroValue, SHARE_MARGIN + 44f, top + 28f, valuePaint)
    val labelPaint = sharePaint(30f, ShareMuted)
    drawTextTop(card.heroLabel, SHARE_MARGIN + 48f, top + 142f, labelPaint)
    val periodPaint = sharePaint(25f, ShareAccent, bold = true)
    drawRightText(card.periodTitle, SHARE_MARGIN + SHARE_CONTENT_WIDTH - 44f, top + 150f, periodPaint, 420f)
    return top + height
}

private fun DrawScope.drawShareStats(card: WrapUpShareCard, top: Float): Float {
    val tiles = card.stats.take(4)
    if (tiles.isEmpty()) return top
    val gap = 20f
    val tileWidth = (SHARE_CONTENT_WIDTH - gap) / 2f
    val tileHeight = 128f
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val column = index % 2
        val row = index / 2
        val x = SHARE_MARGIN + column * (tileWidth + gap)
        val y = top + row * (tileHeight + gap)
        drawRoundRect(
            color = ShareSurface,
            topLeft = Offset(x, y),
            size = Size(tileWidth, tileHeight),
            cornerRadius = CornerRadius(32f, 32f)
        )
        val valuePaint = sharePaint(48f, ShareOnSurface, bold = true)
        drawFittedText(stat.value, x + 28f, y + 20f, valuePaint, tileWidth - 56f)
        val labelPaint = sharePaint(24f, ShareMuted)
        drawFittedText(stat.label, x + 28f, y + 82f, labelPaint, tileWidth - 56f)
        bottom = y + tileHeight
    }
    return bottom
}

private fun DrawScope.drawShareTitles(card: WrapUpShareCard, top: Float): Float {
    var cursor = top
    val headingPaint = sharePaint(30f, ShareAccentWarm, bold = true)
    drawFittedText(card.topTitlesHeading.orEmpty(), SHARE_MARGIN, cursor, headingPaint, SHARE_CONTENT_WIDTH)
    cursor += 48f
    val rows = card.topTitles.take(4)
    rows.forEach { row ->
        val rowHeight = 78f
        drawRoundRect(
            color = ShareSurface,
            topLeft = Offset(SHARE_MARGIN, cursor),
            size = Size(SHARE_CONTENT_WIDTH, rowHeight - 10f),
            cornerRadius = CornerRadius(24f, 24f)
        )
        val numberPaint = sharePaint(28f, ShareAccent, bold = true)
        drawTextTop(row.rank.toString().padStart(2, '0'), SHARE_MARGIN + 24f, cursor + 18f, numberPaint)
        val titlePaint = sharePaint(28f, ShareOnSurface, bold = true)
        val metaPaint = sharePaint(21f, ShareMuted)
        val trailingWidth = if (row.trailing != null) 92f else 24f
        val textWidth = SHARE_CONTENT_WIDTH - 110f - trailingWidth
        val titleY = if (row.meta.isBlank()) cursor + 18f else cursor + 8f
        drawFittedText(row.title, SHARE_MARGIN + 92f, titleY, titlePaint, textWidth)
        if (row.meta.isNotBlank()) {
            drawFittedText(row.meta, SHARE_MARGIN + 92f, cursor + 40f, metaPaint, textWidth)
        }
        row.trailing?.let { trailing ->
            val trailingPaint = sharePaint(30f, ShareAccentMint, bold = true)
            drawRightText(
                trailing,
                SHARE_MARGIN + SHARE_CONTENT_WIDTH - 24f,
                cursor + 20f,
                trailingPaint,
                86f
            )
        }
        cursor += rowHeight
    }
    return cursor - 10f
}

private fun DrawScope.drawShareBreakdowns(card: WrapUpShareCard, top: Float): Float {
    if (card.genres.isEmpty() && card.statuses.isEmpty()) return top
    val gap = 32f
    val columnWidth = (SHARE_CONTENT_WIDTH - gap) / 2f
    var bottom = top
    if (card.genres.isNotEmpty()) {
        val end = drawShareBreakdownColumn(
            title = "TOP GENRES",
            rows = card.genres,
            x = SHARE_MARGIN,
            top = top,
            width = columnWidth,
            accent = ShareAccent
        )
        bottom = maxOf(bottom, end)
    }
    if (card.statuses.isNotEmpty()) {
        val end = drawShareBreakdownColumn(
            title = card.completionText?.let { "LIST STATUS · $it" } ?: "LIST STATUS",
            rows = card.statuses,
            x = SHARE_MARGIN + columnWidth + gap,
            top = top,
            width = columnWidth,
            accent = ShareAccentMint
        )
        bottom = maxOf(bottom, end)
    }
    return bottom
}

private fun DrawScope.drawShareBreakdownColumn(
    title: String,
    rows: List<WrapUpShareRow>,
    x: Float,
    top: Float,
    width: Float,
    accent: Color
): Float {
    val headingPaint = sharePaint(24f, accent, bold = true)
    drawFittedText(title, x, top, headingPaint, width)
    var cursor = top + 42f
    rows.take(5).forEach { row ->
        val labelPaint = sharePaint(22f, ShareOnSurface)
        val valuePaint = sharePaint(22f, ShareMuted)
        val valueWidth = 58f
        drawFittedText(row.label, x, cursor, labelPaint, width - valueWidth)
        drawRightText(row.value, x + width, cursor, valuePaint, valueWidth)
        cursor += 30f
        val barTop = cursor
        drawRoundRect(
            color = ShareTrack,
            topLeft = Offset(x, barTop),
            size = Size(width, 12f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        val barWidth = (width * row.fraction.coerceIn(0.04f, 1f)).coerceAtLeast(8f)
        drawRoundRect(
            color = accent,
            topLeft = Offset(x, barTop),
            size = Size(barWidth, 12f),
            cornerRadius = CornerRadius(6f, 6f)
        )
        cursor += 28f
    }
    return cursor - 10f
}

private fun DrawScope.drawShareFooter(card: WrapUpShareCard, top: Float) {
    var cursor = top.coerceAtMost(WRAP_UP_SHARE_HEIGHT - 150f)
    card.lifetimeLine?.let { line ->
        val paint = sharePaint(23f, ShareMuted)
        cursor = drawWrappedText(line, SHARE_MARGIN, cursor, paint, SHARE_CONTENT_WIDTH, maxLines = 2) + 12f
    }
    card.otakuLine?.let { line ->
        val paint = sharePaint(25f, ShareAccentWarm, bold = true)
        drawFittedText(line, SHARE_MARGIN, cursor, paint, SHARE_CONTENT_WIDTH)
        cursor += 36f
    }
    drawRightText(
        card.footer,
        SHARE_MARGIN + SHARE_CONTENT_WIDTH,
        WRAP_UP_SHARE_HEIGHT - 62f,
        sharePaint(21f, ShareMuted),
        SHARE_CONTENT_WIDTH
    )
}

private fun sharePaint(size: Float, color: Color, bold: Boolean = false): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color.toArgb()
        typeface = Typeface.create(
            Typeface.DEFAULT,
            if (bold) Typeface.BOLD else Typeface.NORMAL
        )
    }

private fun DrawScope.drawTextTop(text: String, x: Float, top: Float, paint: Paint) {
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val baseline = top - paint.fontMetrics.ascent
        native.drawText(text, x, baseline, paint)
    }
}

private fun DrawScope.drawRightText(
    text: String,
    right: Float,
    top: Float,
    paint: Paint,
    maxWidth: Float
) {
    val fitted = fitText(text, paint, maxWidth)
    val x = right - paint.measureText(fitted)
    drawTextTop(fitted, x, top, paint)
}

private fun DrawScope.drawFittedText(
    text: String,
    x: Float,
    top: Float,
    paint: Paint,
    maxWidth: Float
) {
    drawTextTop(fitText(text, paint, maxWidth), x, top, paint)
}

private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
    if (maxWidth <= 0f || paint.measureText(text) <= maxWidth) return text
    val ellipsis = "…"
    var end = text.length
    while (end > 0) {
        val candidate = text.substring(0, end).trimEnd() + ellipsis
        if (paint.measureText(candidate) <= maxWidth) return candidate
        end -= 1
    }
    return ellipsis
}

private fun DrawScope.drawWrappedText(
    text: String,
    x: Float,
    top: Float,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int
): Float {
    val words = text.split(' ')
    val lines = mutableListOf<String>()
    var current = ""
    words.forEach { word ->
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
            current = candidate
        } else {
            lines += current
            current = word
        }
    }
    if (current.isNotEmpty()) lines += current
    val shown = lines.take(maxLines)
    val lineHeight = paint.fontMetrics.descent - paint.fontMetrics.ascent + 6f
    shown.forEachIndexed { index, line ->
        val fitted = if (index == maxLines - 1 && lines.size > maxLines) {
            fitText("$line…", paint, maxWidth)
        } else {
            fitText(line, paint, maxWidth)
        }
        drawTextTop(fitted, x, top + index * lineHeight, paint)
    }
    return top + shown.size * lineHeight
}
