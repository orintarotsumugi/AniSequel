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
 *
 * ## Why every section measures before drawing
 *
 * The old renderer hard-coded one cursor through the page and clamped the
 * footer start to a fixed offset. Once the card started carrying the persona,
 * best month, formats and balance, a long titles list and a two-line lifetime
 * summary could overlap the footer credit or run off the bottom. Each section
 * now returns its bottom edge, the meta block trims itself to the room left
 * above the footer, and every single-line value is fitted to its box.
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

private const val SHARE_MARGIN = 60f
private const val SHARE_CONTENT_WIDTH = WRAP_UP_SHARE_WIDTH - SHARE_MARGIN * 2f
private const val SHARE_FOOTER_TOP = WRAP_UP_SHARE_HEIGHT - 64f
private const val SHARE_DIVIDER_TOP = SHARE_FOOTER_TOP - 22f
private const val SHARE_META_BOTTOM = SHARE_DIVIDER_TOP - 14f

private const val SHARE_HEADER_BADGE_HEIGHT = 44f
private const val SHARE_HERO_HEIGHT = 172f
private const val SHARE_STAT_HEIGHT = 118f
private const val SHARE_SPOTLIGHT_HEIGHT = 104f
private const val SHARE_TITLE_BOX_HEIGHT = 68f
private const val SHARE_TITLE_PITCH = 78f

private val ShareBackgroundTop = Color(0xFF161226)
private val ShareBackgroundBottom = Color(0xFF2A1A3D)
private val ShareSurface = Color(0x1FFFFFFF)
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
    // Soft accent washes behind the page; drawn as circles rather than images
    // so the export carries no assets that could disagree with the theme.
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

    var cursor = 56f
    cursor = drawShareHeader(card, cursor)
    cursor = drawShareHero(card, cursor + 26f)
    cursor = drawShareStats(card, cursor + 24f)
    if (card.spotlights.isNotEmpty()) {
        cursor = drawShareSpotlights(card, cursor + 20f)
    }
    if (!card.topTitlesHeading.isNullOrBlank() && card.topTitles.isNotEmpty()) {
        cursor = drawShareTitles(card, cursor + 30f)
    }
    cursor = drawShareBreakdowns(card, cursor + 32f)
    drawShareMetaAndFooter(card, cursor + 28f)
}

private fun DrawScope.drawShareHeader(card: WrapUpShareCard, top: Float): Float {
    val badgePaint = sharePaint(22f, ShareAccent, bold = true)
    val badgeText = "ANISEQUEL WRAP-UP"
    val badgeWidth = badgePaint.measureText(badgeText) + 40f
    drawRoundRect(
        color = ShareAccent.copy(alpha = 0.24f),
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(badgeWidth, SHARE_HEADER_BADGE_HEIGHT),
        cornerRadius = CornerRadius(SHARE_HEADER_BADGE_HEIGHT / 2f, SHARE_HEADER_BADGE_HEIGHT / 2f)
    )
    drawTextTop(badgeText, SHARE_MARGIN + 20f, top + 11f, badgePaint)

    // The persona sits in the same header row instead of adding another block:
    // the card already has enough vertical work to do below it.
    card.persona?.trim()?.takeIf { it.isNotEmpty() }?.let { persona ->
        val paint = sharePaint(21f, ShareAccentWarm, bold = true)
        val maxPillWidth = (SHARE_CONTENT_WIDTH - badgeWidth - 16f).coerceAtLeast(0f)
        if (maxPillWidth >= 120f) {
            val label = fitText("Persona · $persona", paint, maxPillWidth - 36f)
            val pillWidth = (paint.measureText(label) + 36f).coerceAtMost(maxPillWidth)
            val x = SHARE_MARGIN + SHARE_CONTENT_WIDTH - pillWidth
            drawRoundRect(
                color = ShareAccentWarm.copy(alpha = 0.16f),
                topLeft = Offset(x, top),
                size = Size(pillWidth, SHARE_HEADER_BADGE_HEIGHT),
                cornerRadius = CornerRadius(
                    SHARE_HEADER_BADGE_HEIGHT / 2f,
                    SHARE_HEADER_BADGE_HEIGHT / 2f
                )
            )
            drawTextTop(label, x + 18f, top + 11f, paint)
        }
    }

    var cursor = top + 64f
    val namePaint = sharePaint(72f, ShareOnSurface, bold = true)
    drawFittedText(card.username, SHARE_MARGIN, cursor, namePaint, SHARE_CONTENT_WIDTH)
    cursor += 86f
    val periodPaint = sharePaint(36f, ShareAccentMint, bold = true)
    drawFittedText(card.periodTitle, SHARE_MARGIN, cursor, periodPaint, SHARE_CONTENT_WIDTH)
    cursor += 48f
    if (card.periodSubtitle.isNotBlank()) {
        val subPaint = sharePaint(25f, ShareMuted)
        drawFittedText(card.periodSubtitle, SHARE_MARGIN, cursor, subPaint, SHARE_CONTENT_WIDTH)
        cursor += 34f
    }
    return cursor
}

private fun DrawScope.drawShareHero(card: WrapUpShareCard, top: Float): Float {
    drawRoundRect(
        color = ShareSurface,
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(SHARE_CONTENT_WIDTH, SHARE_HERO_HEIGHT),
        cornerRadius = CornerRadius(36f, 36f)
    )
    val valuePaint = sharePaint(100f, ShareOnSurface, bold = true)
    val periodPaint = sharePaint(24f, ShareAccent, bold = true)
    val periodWidth = 360f
    val valueMaxWidth = SHARE_CONTENT_WIDTH - 80f - periodWidth
    // A five-digit change count used to run out of the hero tile; fit it to the
    // space left beside the period instead of assuming two digits.
    drawFittedText(card.heroValue, SHARE_MARGIN + 40f, top + 14f, valuePaint, valueMaxWidth)
    val labelPaint = sharePaint(26f, ShareMuted)
    drawFittedText(
        card.heroLabel,
        SHARE_MARGIN + 42f,
        top + 128f,
        labelPaint,
        valueMaxWidth.coerceAtLeast(0f)
    )
    drawRightText(
        card.periodTitle,
        SHARE_MARGIN + SHARE_CONTENT_WIDTH - 40f,
        top + 132f,
        periodPaint,
        periodWidth
    )
    return top + SHARE_HERO_HEIGHT
}

private fun DrawScope.drawShareStats(card: WrapUpShareCard, top: Float): Float {
    val tiles = card.stats.take(4)
    if (tiles.isEmpty()) return top
    val gap = 18f
    val tileWidth = (SHARE_CONTENT_WIDTH - gap) / 2f
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val column = index % 2
        val row = index / 2
        val x = SHARE_MARGIN + column * (tileWidth + gap)
        val y = top + row * (SHARE_STAT_HEIGHT + gap)
        drawRoundRect(
            color = ShareSurface,
            topLeft = Offset(x, y),
            size = Size(tileWidth, SHARE_STAT_HEIGHT),
            cornerRadius = CornerRadius(28f, 28f)
        )
        val valuePaint = sharePaint(42f, ShareOnSurface, bold = true)
        drawFittedText(stat.value, x + 26f, y + 16f, valuePaint, tileWidth - 52f)
        val labelPaint = sharePaint(21f, ShareMuted)
        drawFittedText(stat.label, x + 26f, y + 76f, labelPaint, tileWidth - 52f)
        bottom = y + SHARE_STAT_HEIGHT
    }
    return bottom
}

private fun DrawScope.drawShareSpotlights(card: WrapUpShareCard, top: Float): Float {
    val tiles = card.spotlights.take(2)
    if (tiles.isEmpty()) return top
    val gap = 18f
    val tileWidth = (SHARE_CONTENT_WIDTH - gap * (tiles.size - 1)) / tiles.size
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val x = SHARE_MARGIN + index * (tileWidth + gap)
        drawRoundRect(
            color = ShareSurface,
            topLeft = Offset(x, top),
            size = Size(tileWidth, SHARE_SPOTLIGHT_HEIGHT),
            cornerRadius = CornerRadius(26f, 26f)
        )
        val labelPaint = sharePaint(20f, ShareMuted)
        val valuePaint = sharePaint(31f, ShareAccentMint, bold = true)
        drawFittedText(stat.label, x + 24f, top + 18f, labelPaint, tileWidth - 48f)
        drawFittedText(stat.value, x + 24f, top + 52f, valuePaint, tileWidth - 48f)
        bottom = top + SHARE_SPOTLIGHT_HEIGHT
    }
    return bottom
}

private fun DrawScope.drawShareTitles(card: WrapUpShareCard, top: Float): Float {
    var cursor = top
    val headingPaint = sharePaint(27f, ShareAccentWarm, bold = true)
    drawFittedText(
        card.topTitlesHeading.orEmpty(),
        SHARE_MARGIN,
        cursor,
        headingPaint,
        SHARE_CONTENT_WIDTH
    )
    cursor += 42f
    val rows = card.topTitles.take(4)
    rows.forEach { row ->
        drawRoundRect(
            color = ShareSurface,
            topLeft = Offset(SHARE_MARGIN, cursor),
            size = Size(SHARE_CONTENT_WIDTH, SHARE_TITLE_BOX_HEIGHT),
            cornerRadius = CornerRadius(22f, 22f)
        )
        val numberPaint = sharePaint(26f, ShareAccent, bold = true)
        drawTextTop(
            row.rank.toString().padStart(2, '0'),
            SHARE_MARGIN + 22f,
            cursor + 18f,
            numberPaint
        )
        val titlePaint = sharePaint(26f, ShareOnSurface, bold = true)
        val metaPaint = sharePaint(20f, ShareMuted)
        // Reserve the full trailing cell: 22px right edge + 86px max text +
        // 10px gap. 92f let a long trailing value run into the title.
        val trailingWidth = if (row.trailing != null) 118f else 22f
        val textX = SHARE_MARGIN + 82f
        val textWidth = SHARE_CONTENT_WIDTH - 82f - trailingWidth
        val titleY = if (row.meta.isBlank()) cursor + 18f else cursor + 8f
        drawFittedText(row.title, textX, titleY, titlePaint, textWidth)
        if (row.meta.isNotBlank()) {
            drawFittedText(row.meta, textX, cursor + 38f, metaPaint, textWidth)
        }
        row.trailing?.let { trailing ->
            val trailingPaint = sharePaint(28f, ShareAccentMint, bold = true)
            drawRightText(
                trailing,
                SHARE_MARGIN + SHARE_CONTENT_WIDTH - 22f,
                cursor + 18f,
                trailingPaint,
                86f
            )
        }
        cursor += SHARE_TITLE_PITCH
    }
    return cursor - (SHARE_TITLE_PITCH - SHARE_TITLE_BOX_HEIGHT)
}

private data class ShareBreakdownColumn(
    val title: String,
    val rows: List<WrapUpShareRow>,
    val accent: Color
)

private fun DrawScope.drawShareBreakdowns(card: WrapUpShareCard, top: Float): Float {
    val columns = buildList {
        if (card.genres.isNotEmpty()) {
            add(ShareBreakdownColumn("TOP GENRES", card.genres, ShareAccent))
        }
        if (card.formats.isNotEmpty()) {
            add(ShareBreakdownColumn("TOP FORMATS", card.formats, ShareAccentWarm))
        }
        if (card.statuses.isNotEmpty()) {
            add(
                ShareBreakdownColumn(
                    title = card.completionText?.let { "STATUS · $it" } ?: "STATUS",
                    rows = card.statuses,
                    accent = ShareAccentMint
                )
            )
        }
    }
    if (columns.isEmpty()) return top
    val gap = 20f
    val columnWidth = (SHARE_CONTENT_WIDTH - gap * (columns.size - 1)) / columns.size
    var bottom = top
    columns.forEachIndexed { index, column ->
        val end = drawShareBreakdownColumn(
            title = column.title,
            rows = column.rows,
            x = SHARE_MARGIN + index * (columnWidth + gap),
            top = top,
            width = columnWidth,
            accent = column.accent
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
    val headingPaint = sharePaint(20f, accent, bold = true)
    drawFittedText(title, x, top, headingPaint, width)
    var cursor = top + 36f
    val labelPaint = sharePaint(20f, ShareOnSurface)
    val valuePaint = sharePaint(20f, ShareMuted)
    val shownRows = rows.take(5)
    // Measure the widest count (e.g. 1000+) and keep 46px as the floor; the
    // fixed 46px column cut four-digit values down to an ellipsis.
    val valueWidth = (shownRows.maxOfOrNull { valuePaint.measureText(it.value) } ?: 0f)
        .coerceAtLeast(46f)
        .coerceAtMost(width * 0.55f)
    shownRows.forEach { row ->
        drawFittedText(row.label, x, cursor, labelPaint, width - valueWidth)
        drawRightText(row.value, x + width, cursor, valuePaint, valueWidth)
        cursor += 26f
        val barTop = cursor
        drawRoundRect(
            color = ShareTrack,
            topLeft = Offset(x, barTop),
            size = Size(width, 10f),
            cornerRadius = CornerRadius(5f, 5f)
        )
        val barWidth = (width * row.fraction.coerceIn(0.04f, 1f)).coerceAtLeast(8f)
        drawRoundRect(
            color = accent,
            topLeft = Offset(x, barTop),
            size = Size(barWidth, 10f),
            cornerRadius = CornerRadius(5f, 5f)
        )
        cursor += 22f
    }
    return cursor - 12f
}

private data class ShareMetaBlock(val lines: List<String>, val paint: Paint)

private fun DrawScope.drawShareMetaAndFooter(card: WrapUpShareCard, contentBottom: Float) {
    val lifetimePaint = sharePaint(21f, ShareMuted)
    val milestonePaint = sharePaint(21f, ShareAccentMint, bold = true)
    val otakuPaint = sharePaint(23f, ShareAccentWarm, bold = true)

    var blocks = buildList {
        card.lifetimeLine?.takeIf { it.isNotBlank() }?.let { line ->
            val wrapped = wrapLines(line, lifetimePaint, SHARE_CONTENT_WIDTH, maxLines = 2)
            if (wrapped.isNotEmpty()) add(ShareMetaBlock(wrapped, lifetimePaint))
        }
        card.milestoneLine?.takeIf { it.isNotBlank() }?.let { line ->
            add(
                ShareMetaBlock(
                    listOf(fitText(line, milestonePaint, SHARE_CONTENT_WIDTH)),
                    milestonePaint
                )
            )
        }
        card.otakuLine?.takeIf { it.isNotBlank() }?.let { line ->
            add(
                ShareMetaBlock(
                    listOf(fitText(line, otakuPaint, SHARE_CONTENT_WIDTH)),
                    otakuPaint
                )
            )
        }
    }

    // Keep the meta block above the footer divider. If the sections above grew
    // tall, drop the least important line(s) rather than drawing over the credit.
    // The budget is measured from the real content bottom: the old 30px clamp
    // still let an overflowing section start the meta block below the divider.
    val earliestTop = contentBottom + 6f
    val available = (SHARE_META_BOTTOM - earliestTop).coerceAtLeast(0f)
    while (blocks.isNotEmpty() && metaHeight(blocks) > available) {
        val milestoneIndex = blocks.indexOfFirst { it.paint === milestonePaint }
        val wrappedIndex = blocks.indexOfFirst { it.lines.size > 1 }
        when {
            milestoneIndex >= 0 -> blocks = blocks.toMutableList().also { it.removeAt(milestoneIndex) }
            wrappedIndex >= 0 -> blocks = blocks.toMutableList().also {
                val block = it[wrappedIndex]
                it[wrappedIndex] = block.copy(lines = block.lines.dropLast(1))
            }
            blocks.size > 1 -> blocks = blocks.dropLast(1)
            else -> blocks = emptyList()
        }
    }

    if (blocks.isNotEmpty()) {
        val height = metaHeight(blocks)
        // Pin the meta block just above the footer when there is spare room, so
        // a sparse card does not leave a void between its last section and the
        // credit; otherwise start right under the content.
        val start = maxOf(earliestTop, SHARE_META_BOTTOM - height)
        if (start + height <= SHARE_META_BOTTOM + 0.5f) {
            var cursor = start
            blocks.forEachIndexed { index, block ->
                if (index > 0) cursor += 8f
                block.lines.forEach { line ->
                    drawTextTop(line, SHARE_MARGIN, cursor, block.paint)
                    cursor += lineHeight(block.paint)
                }
            }
        }
    }

    drawLine(
        color = ShareTrack,
        start = Offset(SHARE_MARGIN, SHARE_DIVIDER_TOP),
        end = Offset(SHARE_MARGIN + SHARE_CONTENT_WIDTH, SHARE_DIVIDER_TOP),
        strokeWidth = 2f
    )
    drawRightText(
        card.footer,
        SHARE_MARGIN + SHARE_CONTENT_WIDTH,
        SHARE_FOOTER_TOP,
        sharePaint(21f, ShareMuted),
        SHARE_CONTENT_WIDTH
    )
}

private fun metaHeight(blocks: List<ShareMetaBlock>): Float {
    if (blocks.isEmpty()) return 0f
    var total = 0f
    blocks.forEachIndexed { index, block ->
        if (index > 0) total += 8f
        total += block.lines.size * lineHeight(block.paint)
    }
    return total
}

private fun lineHeight(paint: Paint): Float {
    val metrics = paint.fontMetrics
    return metrics.descent - metrics.ascent + 6f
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
    if (maxWidth <= 0f) return ""
    if (paint.measureText(text) <= maxWidth) return text
    val ellipsis = "…"
    var end = text.length
    while (end > 0) {
        val candidate = text.substring(0, end).trimEnd() + ellipsis
        if (paint.measureText(candidate) <= maxWidth) return candidate
        end -= 1
    }
    return ellipsis
}

private fun wrapLines(
    text: String,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int
): List<String> {
    if (maxWidth <= 0f) return emptyList()
    val words = text.split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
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
    val limit = maxLines.coerceAtLeast(1)
    val shown = lines.take(limit)
    return shown.mapIndexed { index, line ->
        if (index == shown.lastIndex && lines.size > shown.size) {
            fitText("$line…", paint, maxWidth)
        } else {
            fitText(line, paint, maxWidth)
        }
    }
}
