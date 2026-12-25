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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders the Wrap-Up share card to a fixed 1080 x 1920 PNG.
 *
 * ## Why a fixed size and fixed template palettes
 *
 * A shared recap is a document, not a screenshot. Capturing the screen would
 * carry the reader's display size, light/dark theme and what happened to be
 * scrolled into view; a fixed canvas gives every reader the same exported file
 * whatever their phone is doing. The chosen template supplies a fixed palette
 * and drawn motifs, so the renderer never needs the network or cover images -
 * the card only prints numbers and titles the Wrap-Up already computed.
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
internal suspend fun renderWrapUpBitmap(
    card: WrapUpShareCard,
    options: WrapUpExportOptions = WrapUpExportOptions()
): Bitmap =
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
                drawWrapUpShareCard(card, options)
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

private fun DrawScope.drawWrapUpShareCard(
    card: WrapUpShareCard,
    options: WrapUpExportOptions
) {
    val palette = options.template.palette
    drawShareBackground(options.template)

    var cursor = 56f
    cursor = drawShareHeader(card, cursor, palette)
    var contentBottom = drawShareHero(card, cursor + 26f, palette)
    if (options.showStats && card.stats.isNotEmpty()) {
        contentBottom = drawShareStats(card, contentBottom + 24f, palette)
    }
    if (options.showSpotlights && card.spotlights.isNotEmpty()) {
        contentBottom = drawShareSpotlights(card, contentBottom + 20f, palette)
    }
    if (options.showTitles &&
        !card.topTitlesHeading.isNullOrBlank() &&
        card.topTitles.isNotEmpty()
    ) {
        contentBottom = drawShareTitles(card, contentBottom + 30f, palette)
    }
    val hasBreakdowns = card.genres.isNotEmpty() ||
        card.formats.isNotEmpty() ||
        card.statuses.isNotEmpty()
    if (options.showBreakdowns && hasBreakdowns) {
        contentBottom = drawShareBreakdowns(card, contentBottom + 32f, palette)
    }
    // Spacing is added only when the preceding section was actually drawn:
    // hiding a section used to leave a 20-32px hole and push the footer budget
    // around for no reason.
    drawShareMetaAndFooter(
        card = card,
        contentBottom = contentBottom + 28f,
        palette = palette,
        showHighlights = options.showHighlights
    )
}

private fun DrawScope.drawShareBackground(template: WrapUpExportTemplate) {
    val palette = template.palette
    val width = WRAP_UP_SHARE_WIDTH.toFloat()
    val height = WRAP_UP_SHARE_HEIGHT.toFloat()
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(palette.backgroundTop, palette.backgroundBottom),
            startY = 0f,
            endY = height
        ),
        topLeft = Offset.Zero,
        size = Size(width, height)
    )
    // Soft accent washes and template motifs behind the page; drawn as shapes
    // rather than images so the export carries no assets that could disagree
    // with the palette selected in the sheet.
    when (template) {
        WrapUpExportTemplate.AURORA -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.22f),
                radius = 360f,
                center = Offset(width - 60f, 120f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.14f),
                radius = 260f,
                center = Offset(80f, 1640f)
            )
        }

        WrapUpExportTemplate.MIDNIGHT -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.18f),
                radius = 340f,
                center = Offset(width - 40f, 150f)
            )
            drawCircle(
                color = palette.accentMint.copy(alpha = 0.10f),
                radius = 250f,
                center = Offset(40f, 1710f)
            )
            SHARE_STAR_FIELD.forEachIndexed { index, point ->
                drawCircle(
                    color = if (index % 3 == 0) palette.onSurface else palette.accent,
                    radius = if (index % 4 == 0) 3.5f else 2f,
                    center = point,
                    alpha = if (index % 2 == 0) 0.55f else 0.32f
                )
            }
            for (line in 0..4) {
                val y = height - 120f - line * 34f
                drawLine(
                    color = palette.accent.copy(alpha = 0.08f),
                    start = Offset(0f, y),
                    end = Offset(width, y - 70f),
                    strokeWidth = 2f
                )
            }
        }

        WrapUpExportTemplate.SUNSET -> {
            val sun = Offset(width - 110f, 250f)
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.16f),
                radius = 180f,
                center = sun
            )
            listOf(230f, 300f, 370f).forEachIndexed { index, radius ->
                drawCircle(
                    color = palette.accentWarm.copy(alpha = 0.14f - index * 0.03f),
                    radius = radius,
                    center = sun,
                    style = Stroke(width = 3f)
                )
            }
            drawCircle(
                color = palette.accent.copy(alpha = 0.14f),
                radius = 310f,
                center = Offset(60f, 1710f)
            )
            for (line in 0..4) {
                val y = height - 90f - line * 30f
                drawLine(
                    color = palette.accent.copy(alpha = 0.10f),
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 2f
                )
            }
        }

        WrapUpExportTemplate.SAKURA -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.18f),
                radius = 330f,
                center = Offset(width - 70f, 130f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.12f),
                radius = 270f,
                center = Offset(70f, 1700f)
            )
            SHARE_PETAL_FIELD.forEachIndexed { index, (center, degrees) ->
                rotate(degrees = degrees, pivot = center) {
                    drawOval(
                        color = if (index % 2 == 0) {
                            palette.accent.copy(alpha = 0.24f)
                        } else {
                            palette.accentWarm.copy(alpha = 0.18f)
                        },
                        topLeft = Offset(center.x - 28f, center.y - 11f),
                        size = Size(56f, 22f)
                    )
                }
            }
        }
    }
}

private val SHARE_STAR_FIELD = listOf(
    Offset(92f, 126f), Offset(214f, 86f), Offset(340f, 170f), Offset(468f, 104f),
    Offset(612f, 196f), Offset(742f, 96f), Offset(846f, 214f), Offset(962f, 132f),
    Offset(996f, 520f), Offset(78f, 610f), Offset(930f, 780f), Offset(154f, 1040f),
    Offset(1002f, 1120f), Offset(70f, 1390f), Offset(944f, 1480f), Offset(184f, 1560f),
    Offset(840f, 1720f), Offset(516f, 1810f)
)

private val SHARE_PETAL_FIELD = listOf(
    Offset(116f, 236f) to -28f, Offset(292f, 142f) to 34f, Offset(462f, 248f) to -12f,
    Offset(650f, 118f) to 48f, Offset(836f, 234f) to -38f, Offset(980f, 382f) to 22f,
    Offset(92f, 770f) to 42f, Offset(998f, 860f) to -26f, Offset(156f, 1160f) to 18f,
    Offset(936f, 1330f) to -34f, Offset(108f, 1560f) to 30f, Offset(858f, 1718f) to -18f,
    Offset(620f, 1846f) to 42f
)

private fun DrawScope.drawShareHeader(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
    val badgePaint = sharePaint(22f, palette.accent, bold = true)
    val badgeText = "ANISEQUEL WRAP-UP"
    val badgeWidth = badgePaint.measureText(badgeText) + 40f
    drawRoundRect(
        color = palette.accent.copy(alpha = 0.24f),
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(badgeWidth, SHARE_HEADER_BADGE_HEIGHT),
        cornerRadius = CornerRadius(SHARE_HEADER_BADGE_HEIGHT / 2f, SHARE_HEADER_BADGE_HEIGHT / 2f)
    )
    drawTextTop(badgeText, SHARE_MARGIN + 20f, top + 11f, badgePaint)

    // The persona sits in the same header row instead of adding another block:
    // the card already has enough vertical work to do below it.
    card.persona?.trim()?.takeIf { it.isNotEmpty() }?.let { persona ->
        val paint = sharePaint(21f, palette.accentWarm, bold = true)
        val maxPillWidth = (SHARE_CONTENT_WIDTH - badgeWidth - 16f).coerceAtLeast(0f)
        if (maxPillWidth >= 120f) {
            val label = fitText("Persona · $persona", paint, maxPillWidth - 36f)
            val pillWidth = (paint.measureText(label) + 36f).coerceAtMost(maxPillWidth)
            val x = SHARE_MARGIN + SHARE_CONTENT_WIDTH - pillWidth
            drawRoundRect(
                color = palette.accentWarm.copy(alpha = 0.16f),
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
    val namePaint = sharePaint(72f, palette.onSurface, bold = true)
    drawFittedText(card.username, SHARE_MARGIN, cursor, namePaint, SHARE_CONTENT_WIDTH)
    cursor += 86f
    val periodPaint = sharePaint(36f, palette.accentMint, bold = true)
    drawFittedText(card.periodTitle, SHARE_MARGIN, cursor, periodPaint, SHARE_CONTENT_WIDTH)
    cursor += 48f
    if (card.periodSubtitle.isNotBlank()) {
        val subPaint = sharePaint(25f, palette.muted)
        drawFittedText(card.periodSubtitle, SHARE_MARGIN, cursor, subPaint, SHARE_CONTENT_WIDTH)
        cursor += 34f
    }
    return cursor
}

private fun DrawScope.drawShareHero(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
    drawRoundRect(
        color = palette.surface,
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(SHARE_CONTENT_WIDTH, SHARE_HERO_HEIGHT),
        cornerRadius = CornerRadius(36f, 36f)
    )
    val valuePaint = sharePaint(100f, palette.onSurface, bold = true)
    val periodPaint = sharePaint(24f, palette.accent, bold = true)
    val periodWidth = 360f
    val valueMaxWidth = SHARE_CONTENT_WIDTH - 80f - periodWidth
    // A five-digit change count used to run out of the hero tile; fit it to the
    // space left beside the period instead of assuming two digits.
    drawFittedText(card.heroValue, SHARE_MARGIN + 40f, top + 14f, valuePaint, valueMaxWidth)
    val labelPaint = sharePaint(26f, palette.muted)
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

private fun DrawScope.drawShareStats(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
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
            color = palette.surface,
            topLeft = Offset(x, y),
            size = Size(tileWidth, SHARE_STAT_HEIGHT),
            cornerRadius = CornerRadius(28f, 28f)
        )
        val valuePaint = sharePaint(42f, palette.onSurface, bold = true)
        drawFittedText(stat.value, x + 26f, y + 16f, valuePaint, tileWidth - 52f)
        val labelPaint = sharePaint(21f, palette.muted)
        drawFittedText(stat.label, x + 26f, y + 76f, labelPaint, tileWidth - 52f)
        bottom = y + SHARE_STAT_HEIGHT
    }
    return bottom
}

private fun DrawScope.drawShareSpotlights(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
    val tiles = card.spotlights.take(2)
    if (tiles.isEmpty()) return top
    val gap = 18f
    val tileWidth = (SHARE_CONTENT_WIDTH - gap * (tiles.size - 1)) / tiles.size
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val x = SHARE_MARGIN + index * (tileWidth + gap)
        drawRoundRect(
            color = palette.surface,
            topLeft = Offset(x, top),
            size = Size(tileWidth, SHARE_SPOTLIGHT_HEIGHT),
            cornerRadius = CornerRadius(26f, 26f)
        )
        val labelPaint = sharePaint(20f, palette.muted)
        val valuePaint = sharePaint(31f, palette.accentMint, bold = true)
        drawFittedText(stat.label, x + 24f, top + 18f, labelPaint, tileWidth - 48f)
        drawFittedText(stat.value, x + 24f, top + 52f, valuePaint, tileWidth - 48f)
        bottom = top + SHARE_SPOTLIGHT_HEIGHT
    }
    return bottom
}

private fun DrawScope.drawShareTitles(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
    var cursor = top
    val headingPaint = sharePaint(27f, palette.accentWarm, bold = true)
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
            color = palette.surface,
            topLeft = Offset(SHARE_MARGIN, cursor),
            size = Size(SHARE_CONTENT_WIDTH, SHARE_TITLE_BOX_HEIGHT),
            cornerRadius = CornerRadius(22f, 22f)
        )
        val numberPaint = sharePaint(26f, palette.accent, bold = true)
        drawTextTop(
            row.rank.toString().padStart(2, '0'),
            SHARE_MARGIN + 22f,
            cursor + 18f,
            numberPaint
        )
        val titlePaint = sharePaint(26f, palette.onSurface, bold = true)
        val metaPaint = sharePaint(20f, palette.muted)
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
            val trailingPaint = sharePaint(28f, palette.accentMint, bold = true)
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

private fun DrawScope.drawShareBreakdowns(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
    val columns = buildList {
        if (card.genres.isNotEmpty()) {
            add(ShareBreakdownColumn("TOP GENRES", card.genres, palette.accent))
        }
        if (card.formats.isNotEmpty()) {
            add(ShareBreakdownColumn("TOP FORMATS", card.formats, palette.accentWarm))
        }
        if (card.statuses.isNotEmpty()) {
            add(
                ShareBreakdownColumn(
                    title = card.completionText?.let { "STATUS · $it" } ?: "STATUS",
                    rows = card.statuses,
                    accent = palette.accentMint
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
            accent = column.accent,
            palette = palette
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
    accent: Color,
    palette: WrapUpExportPalette
): Float {
    val headingPaint = sharePaint(20f, accent, bold = true)
    drawFittedText(title, x, top, headingPaint, width)
    var cursor = top + 36f
    val labelPaint = sharePaint(20f, palette.onSurface)
    val valuePaint = sharePaint(20f, palette.muted)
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
            color = palette.track,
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

private fun DrawScope.drawShareMetaAndFooter(
    card: WrapUpShareCard,
    contentBottom: Float,
    palette: WrapUpExportPalette,
    showHighlights: Boolean
) {
    val lifetimePaint = sharePaint(21f, palette.muted)
    val milestonePaint = sharePaint(21f, palette.accentMint, bold = true)
    val otakuPaint = sharePaint(23f, palette.accentWarm, bold = true)

    var blocks = buildList {
        if (showHighlights) {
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
        color = palette.track,
        start = Offset(SHARE_MARGIN, SHARE_DIVIDER_TOP),
        end = Offset(SHARE_MARGIN + SHARE_CONTENT_WIDTH, SHARE_DIVIDER_TOP),
        strokeWidth = 2f
    )
    drawRightText(
        card.footer,
        SHARE_MARGIN + SHARE_CONTENT_WIDTH,
        SHARE_FOOTER_TOP,
        sharePaint(21f, palette.muted),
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
