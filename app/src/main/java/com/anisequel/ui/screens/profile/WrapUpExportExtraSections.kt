/*
 * Drawing for the optional Wrap-Up export sections added in 3.6.4: the weekday
 * activity-rhythm chart, the top-rated leaderboard and the two-column studios
 * and tags panel, plus the shared rank badge used by the title lists.
 *
 * Split from WrapUpExportRenderer.kt to keep that file focused on the core card
 * and under the project's 900-line ceiling. Written for AniSequel on top of the
 * existing AniSync-derived page layout and section scaffolding; see
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/** Rank chip shared by the Top titles and Top rated lists. */
internal fun DrawScope.drawShareRankBadge(
    rank: Int,
    left: Float,
    top: Float,
    accent: Color,
    palette: WrapUpExportPalette,
    highlight: Boolean
) {
    drawRoundRect(
        color = if (highlight) accent else accent.copy(alpha = 0.20f),
        topLeft = Offset(left, top),
        size = Size(44f, 40f),
        cornerRadius = CornerRadius(14f, 14f)
    )
    // On a highlighted badge the page fill is the reliable contrast against an
    // accent that is bright in dark mode and darkened in light mode.
    val paint = sharePaint(
        22f,
        if (highlight) palette.backgroundBottom else accent,
        bold = true
    )
    val text = rank.toString().padStart(2, '0')
    val textWidth = paint.measureText(text)
    drawShareTextTop(text, left + (44f - textWidth) / 2f, top + 7f, paint)
}

/** Weekday bar card for the selected period's activity rhythm. */
internal fun DrawScope.drawShareRhythm(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
) {
    val days = card.rhythm.take(7)
    if (days.isEmpty()) return
    val x = SHARE_MARGIN
    drawRoundRect(
        color = palette.surface,
        topLeft = Offset(x, top),
        size = Size(SHARE_CONTENT_WIDTH, SHARE_RHYTHM_HEIGHT),
        cornerRadius = CornerRadius(30f, 30f)
    )
    drawRoundRect(
        color = palette.accent,
        topLeft = Offset(x + 34f, top),
        size = Size(64f, 5f),
        cornerRadius = CornerRadius(2.5f, 2.5f)
    )
    drawShareFittedText(
        "ACTIVITY RHYTHM",
        x + 24f,
        top + 18f,
        shareEyebrowPaint(18f, palette.accent),
        SHARE_CONTENT_WIDTH - 48f
    )
    card.rhythmCaption?.takeIf { it.isNotBlank() }?.let { caption ->
        drawShareFittedText(
            caption,
            x + 24f,
            top + 44f,
            sharePaint(19f, palette.muted),
            SHARE_CONTENT_WIDTH - 48f
        )
    }
    val chartLeft = x + 24f
    val chartWidth = SHARE_CONTENT_WIDTH - 48f
    val gap = 12f
    val columnWidth = (chartWidth - gap * (days.size - 1)) / days.size
    val trackTop = top + 78f
    val trackHeight = 46f
    val radius = CornerRadius(12f, 12f)
    days.forEachIndexed { index, day ->
        val columnX = chartLeft + index * (columnWidth + gap)
        drawRoundRect(
            color = palette.track,
            topLeft = Offset(columnX, trackTop),
            size = Size(columnWidth, trackHeight),
            cornerRadius = radius
        )
        if (day.value > 0) {
            val barHeight = (trackHeight * day.fraction.coerceIn(0.10f, 1f))
                .coerceAtLeast(10f)
            drawRoundRect(
                color = if (day.highlight) palette.accentWarm else palette.accent.copy(alpha = 0.74f),
                topLeft = Offset(columnX, trackTop + trackHeight - barHeight),
                size = Size(columnWidth, barHeight),
                cornerRadius = radius
            )
        }
        val labelPaint = sharePaint(
            19f,
            if (day.highlight) palette.accentWarm else palette.muted,
            bold = true
        )
        val labelWidth = labelPaint.measureText(day.label)
        drawShareTextTop(
            day.label,
            columnX + (columnWidth - labelWidth) / 2f,
            top + 134f,
            labelPaint
        )
    }
}

/** Compact highest-scores leaderboard. */
internal fun DrawScope.drawShareTopRated(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette,
    covers: Map<String, Bitmap>
) {
    val rows = card.topRated.take(SHARE_TOP_RATED_LIMIT)
    if (rows.isEmpty()) return
    drawShareFittedText(
        "TOP RATED",
        SHARE_MARGIN,
        top,
        shareEyebrowPaint(20f, palette.accentWarm),
        SHARE_CONTENT_WIDTH
    )
    var cursor = top + 32f
    rows.forEach { row ->
        val highlight = row.rank == 1
        drawRoundRect(
            color = palette.surface,
            topLeft = Offset(SHARE_MARGIN, cursor),
            size = Size(SHARE_CONTENT_WIDTH, SHARE_TITLE_BOX_HEIGHT),
            cornerRadius = CornerRadius(22f, 22f)
        )
        if (highlight) {
            drawRoundRect(
                color = palette.accentWarm.copy(alpha = 0.55f),
                topLeft = Offset(SHARE_MARGIN, cursor),
                size = Size(SHARE_CONTENT_WIDTH, SHARE_TITLE_BOX_HEIGHT),
                cornerRadius = CornerRadius(22f, 22f),
                style = Stroke(width = 2f)
            )
        }
        val art = row.coverUrl?.let { covers[it] }
        val showCover = options.showTopRatedCovers && art != null
        if (showCover && art != null) {
            drawShareCoverBitmap(
                bitmap = art,
                left = SHARE_MARGIN + 10f,
                top = cursor + 3f,
                width = 64f,
                height = 80f,
                radius = 16f,
                palette = palette
            )
            drawShareRankBadge(
                rank = row.rank,
                left = SHARE_MARGIN + 10f,
                top = cursor + 50f,
                accent = palette.accentWarm,
                palette = palette,
                highlight = highlight
            )
        } else {
            drawShareRankBadge(
                rank = row.rank,
                left = SHARE_MARGIN + 16f,
                top = cursor + 21f,
                accent = palette.accentWarm,
                palette = palette,
                highlight = highlight
            )
        }
        val trailingWidth = if (row.trailing != null) 118f else 22f
        val textX = if (showCover) SHARE_MARGIN + 86f else SHARE_MARGIN + 82f
        val textWidth = SHARE_MARGIN + SHARE_CONTENT_WIDTH - textX - trailingWidth
        val titlePaint = sharePaint(26f, palette.onSurface, bold = true)
        val metaPaint = sharePaint(20f, palette.muted)
        val titleY = if (row.meta.isBlank()) cursor + 28f else cursor + 15f
        drawShareFittedText(row.title, textX, titleY, titlePaint, textWidth)
        if (row.meta.isNotBlank()) {
            drawShareFittedText(row.meta, textX, cursor + 48f, metaPaint, textWidth)
        }
        row.trailing?.let { trailing ->
            drawShareRightText(
                trailing,
                SHARE_MARGIN + SHARE_CONTENT_WIDTH - 22f,
                cursor + 28f,
                sharePaint(28f, palette.accentWarm, bold = true),
                86f
            )
        }
        cursor += SHARE_TITLE_PITCH
    }
}

private data class ShareStudioColumn(
    val title: String,
    val rows: List<WrapUpShareRow>,
    val accent: Color
)

/** Two-column top studios and top tags panel. */
internal fun DrawScope.drawShareStudios(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
) {
    val columns = buildList {
        if (card.studios.isNotEmpty()) {
            add(ShareStudioColumn("TOP STUDIOS", card.studios, palette.accent))
        }
        if (card.tags.isNotEmpty()) {
            add(ShareStudioColumn("TOP TAGS", card.tags, palette.accentMint))
        }
    }
    if (columns.isEmpty()) return
    val gap = 18f
    val columnWidth = (SHARE_CONTENT_WIDTH - gap * (columns.size - 1)) / columns.size
    // Both columns share the taller row count so the paired cards end on the
    // same line even when one distribution is shorter.
    val maxRows = columns.maxOf { it.rows.size.coerceAtMost(SHARE_STUDIO_ROW_LIMIT) }
    val height = shareStudioPanelHeight(maxRows)
    columns.forEachIndexed { index, column ->
        drawShareStudioColumn(
            column = column,
            x = SHARE_MARGIN + index * (columnWidth + gap),
            top = top,
            width = columnWidth,
            height = height,
            palette = palette
        )
    }
}

private fun DrawScope.drawShareStudioColumn(
    column: ShareStudioColumn,
    x: Float,
    top: Float,
    width: Float,
    height: Float,
    palette: WrapUpExportPalette
) {
    val shownRows = column.rows.take(SHARE_STUDIO_ROW_LIMIT)
    drawRoundRect(
        color = palette.surface,
        topLeft = Offset(x, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(28f, 28f)
    )
    drawRoundRect(
        color = column.accent,
        topLeft = Offset(x + 32f, top),
        size = Size(54f, 5f),
        cornerRadius = CornerRadius(2.5f, 2.5f)
    )
    drawShareFittedText(
        column.title,
        x + 20f,
        top + 18f,
        shareEyebrowPaint(18f, column.accent),
        width - 40f
    )
    var cursor = top + SHARE_STUDIO_PANEL_HEADER
    val labelPaint = sharePaint(20f, palette.onSurface)
    val valuePaint = sharePaint(20f, palette.muted)
    val valueWidth = (shownRows.maxOfOrNull { valuePaint.measureText(it.value) } ?: 0f)
        .coerceAtLeast(42f)
        .coerceAtMost(width * 0.45f)
    val barX = x + 20f
    val barWidth = width - 40f
    shownRows.forEach { row ->
        drawShareFittedText(row.label, barX, cursor, labelPaint, barWidth - valueWidth)
        drawShareRightText(row.value, x + width - 20f, cursor, valuePaint, valueWidth)
        val barTop = cursor + SHARE_STUDIO_BAR_TOP
        drawRoundRect(
            color = palette.track,
            topLeft = Offset(barX, barTop),
            size = Size(barWidth, SHARE_STUDIO_BAR_HEIGHT),
            cornerRadius = CornerRadius(4f, 4f)
        )
        val fillWidth = (barWidth * row.fraction.coerceIn(0.05f, 1f)).coerceAtLeast(8f)
        drawRoundRect(
            color = column.accent,
            topLeft = Offset(barX, barTop),
            size = Size(fillWidth, SHARE_STUDIO_BAR_HEIGHT),
            cornerRadius = CornerRadius(4f, 4f)
        )
        cursor += SHARE_STUDIO_ROW_PITCH
    }
}
