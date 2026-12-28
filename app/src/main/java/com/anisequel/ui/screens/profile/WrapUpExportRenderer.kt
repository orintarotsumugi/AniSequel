/*
 * Renders the Wrap-Up share card to a PNG. The export formats (Standard auto
 * height, Square, Portrait, Story), tone/background options, caption and full
 * content fitting are adapted from AniSync (https://github.com/Marco-9456/AniSync)
 * by Marco-9456 / Mohammed.Aldakhil (https://github.com/Marco-9456), licensed
 * under the GNU General Public License v3.0. Upstream references:
 * presentation/share/studio/ShareStudioScreen.kt, StudioCapture.kt and
 * presentation/share/cards/ShareCardScaffold.kt (CardSize.fixedHeight, the
 * ChatCorner 84px-equivalent rounded frame, fixed-size fitting and caption
 * reserve). Unlike AniSync's composable capture, AniSequel keeps its offline
 * 1080px bitmap renderer and re-lays the content instead. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/**
 * Renders the Wrap-Up share card to a PNG in the format chosen in the export
 * sheet.
 *
 * ## Why a fixed width and deterministic content
 *
 * A shared recap is a document, not a screenshot. Capturing the screen would
 * carry the reader's display size, light/dark theme and what happened to be
 * scrolled into view; a fixed 1080px canvas gives every reader the same exported
 * file whatever their phone is doing. The chosen template supplies a fixed
 * palette and drawn motifs, so the renderer never needs the network or cover
 * images - the card only prints numbers and titles the Wrap-Up already computed.
 *
 * ## Why every format lays the content out first
 *
 * Standard is as tall as its content, with 84px rounded transparent corners.
 * Square, Portrait and Story have fixed heights: when the complete content fits
 * the footer is pinned to the bottom, and when it does not the whole page is
 * uniformly scaled rather than dropping a section or clipping the footer.
 *
 * ## Why native text
 *
 * The same reason the poster renderer uses [CanvasDrawScope]: the compose draw
 * calls work into a bitmap with a Density(1f, 1f) and the platform's own text
 * paint places the glyphs at exact pixel coordinates. Measurement happens here
 * rather than by the layout system because this canvas never reflows.
 */
internal suspend fun renderWrapUpBitmap(
    card: WrapUpShareCard,
    options: WrapUpExportOptions = WrapUpExportOptions()
): Bitmap {
    // A cancellation can land on the switch back from Dispatchers.Default
    // after the bitmap was drawn but before it is returned, at which point the
    // caller never receives a reference to recycle. Track it out here so the
    // prompt-cancellation path releases it too, not just a throw inside the
    // draw block.
    var bitmap: Bitmap? = null
    try {
        return withContext(Dispatchers.Default) {
            val width = WRAP_UP_SHARE_WIDTH
            val pageHeight = wrapUpExportHeight(card, options)
            val created = Bitmap.createBitmap(width, pageHeight, Bitmap.Config.ARGB_8888)
            bitmap = created
            try {
                val layout = layoutWrapUpPage(card, options, pageHeight.toFloat())
                val canvas = androidx.compose.ui.graphics.Canvas(created.asImageBitmap())
                CanvasDrawScope().draw(
                    density = Density(1f, 1f),
                    layoutDirection = LayoutDirection.Ltr,
                    canvas = canvas,
                    size = Size(width.toFloat(), pageHeight.toFloat())
                ) {
                    drawWrapUpShareCard(card, options, layout)
                }
            } catch (failure: Throwable) {
                // Same ownership rule as the poster: a failed render must not
                // leak its multi-megabyte bitmap.
                if (!created.isRecycled) created.recycle()
                bitmap = null
                throw failure
            }
            created
        }
    } catch (cancellation: CancellationException) {
        bitmap?.let { if (!it.isRecycled) it.recycle() }
        bitmap = null
        throw cancellation
    }
}

internal const val WRAP_UP_SHARE_WIDTH = 1080
internal const val WRAP_UP_SHARE_HEIGHT = 1920

/** The rounded corner of the Standard (chat) format, equal to AniSync's 28dp at 360dp. */
internal const val WRAP_UP_STANDARD_CORNER = 84f

private const val SHARE_HEADER_BADGE_HEIGHT = 44f

/**
 * The page height a render will produce. Standard measures its full content;
 * fixed formats always use their exact height so the file matches the label in
 * the sheet and the store/chat preview ratio.
 */
internal fun wrapUpExportHeight(card: WrapUpShareCard, options: WrapUpExportOptions): Int =
    options.format.fixedHeight ?: ceil(measureWrapUpNaturalLayout(card, options).naturalHeight).toInt()

private fun DrawScope.drawWrapUpShareCard(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    layout: WrapUpPageLayout
) {
    if (layout.cornerRadius > 0f) {
        val pageWidth = WRAP_UP_SHARE_WIDTH.toFloat()
        val pageHeight = layout.pageHeight
        val clicks = layout.cornerRadius
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = pageWidth,
                    bottom = pageHeight,
                    topLeftCornerRadius = CornerRadius(clicks, clicks),
                    topRightCornerRadius = CornerRadius(clicks, clicks),
                    bottomRightCornerRadius = CornerRadius(clicks, clicks),
                    bottomLeftCornerRadius = CornerRadius(clicks, clicks)
                )
            )
        }
        // The rounded clip owns the whole page, background included, so a
        // Standard export carries transparent corners into a chat bubble.
        clipPath(path) { drawWrapUpPage(card, options, layout) }
    } else {
        drawWrapUpPage(card, options, layout)
    }
}

private fun DrawScope.drawWrapUpPage(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    layout: WrapUpPageLayout
) {
    val palette = options.palette
    drawShareBackground(
        options = options,
        width = WRAP_UP_SHARE_WIDTH.toFloat(),
        height = layout.pageHeight
    )
    withTransform({
        if (layout.horizontalOffset != 0f) {
            translate(left = layout.horizontalOffset, top = 0f)
        }
        if (layout.contentScale != 1f) {
            scale(
                scaleX = layout.contentScale,
                scaleY = layout.contentScale,
                pivot = Offset.Zero
            )
        }
    }) {
        drawShareContent(card, options, layout, palette)
    }
}

private fun DrawScope.drawShareContent(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    layout: WrapUpPageLayout,
    palette: WrapUpExportPalette
) {
    drawShareHeader(card, layout.headerTop, palette)
    drawShareHero(card, layout.heroTop, palette)
    drawSharePrimarySections(card, options, layout, palette)
    drawShareSecondarySections(card, options, layout, palette)
    drawShareCaption(layout, palette)
    drawShareMetaAndFooter(card, options, layout, palette)
}

private fun DrawScope.drawSharePrimarySections(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    layout: WrapUpPageLayout,
    palette: WrapUpExportPalette
) {
    drawShareStatsSection(card, options, layout.statsTop, palette)
    drawShareSpotlightsSection(card, options, layout.spotlightsTop, palette)
    drawShareRhythmSection(card, options, layout.rhythmTop, palette)
    drawShareTitlesSection(card, options, layout.titlesTop, palette)
}

private fun DrawScope.drawShareSecondarySections(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    layout: WrapUpPageLayout,
    palette: WrapUpExportPalette
) {
    drawShareTopRatedSection(card, options, layout.topRatedTop, palette)
    drawShareStudiosSection(card, options, layout.studiosTop, palette)
    drawShareBreakdownsSection(card, options, layout.breakdownsTop, palette)
}

private fun DrawScope.drawShareStatsSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    if (options.showStats && card.stats.isNotEmpty()) {
        drawShareStats(card, y, palette)
    }
}

private fun DrawScope.drawShareSpotlightsSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    if (options.showSpotlights && card.spotlights.isNotEmpty()) {
        drawShareSpotlights(card, y, palette)
    }
}

private fun DrawScope.drawShareRhythmSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    if (options.showRhythm && card.rhythm.isNotEmpty()) {
        drawShareRhythm(card, y, palette)
    }
}

private fun DrawScope.drawShareTitlesSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    if (options.showTitles &&
        !card.topTitlesHeading.isNullOrBlank() &&
        card.topTitles.isNotEmpty()
    ) {
        drawShareTitles(card, y, palette)
    }
}

private fun DrawScope.drawShareTopRatedSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    if (options.showTopRated && card.topRated.isNotEmpty()) {
        drawShareTopRated(card, y, palette)
    }
}

private fun DrawScope.drawShareStudiosSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    if (options.showStudios && (card.studios.isNotEmpty() || card.tags.isNotEmpty())) {
        drawShareStudios(card, y, palette)
    }
}

private fun DrawScope.drawShareBreakdownsSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float?,
    palette: WrapUpExportPalette
) {
    val y = top ?: return
    val hasBreakdowns = card.genres.isNotEmpty() ||
        card.formats.isNotEmpty() ||
        card.statuses.isNotEmpty()
    if (options.showBreakdowns && hasBreakdowns) {
        drawShareBreakdowns(card, y, palette)
    }
}

private fun DrawScope.drawShareCaption(
    layout: WrapUpPageLayout,
    palette: WrapUpExportPalette
) {
    val top = layout.captionTop ?: return
    val paint = sharePaint(28f, palette.onSurface, bold = true)
    var cursor = top
    layout.captionLines.forEach { line ->
        drawShareTextTop(line, SHARE_MARGIN, cursor, paint)
        cursor += shareLineHeight(paint)
    }
}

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
    drawShareTextTop(badgeText, SHARE_MARGIN + 20f, top + 11f, badgePaint)

    // The persona sits in the same header row instead of adding another block:
    // the card already has enough vertical work to do below it.
    card.persona?.trim()?.takeIf { it.isNotEmpty() }?.let { persona ->
        val paint = sharePaint(21f, palette.accentWarm, bold = true)
        val maxPillWidth = (SHARE_CONTENT_WIDTH - badgeWidth - 16f).coerceAtLeast(0f)
        if (maxPillWidth >= 120f) {
            val label = fitShareText("Persona · $persona", paint, maxPillWidth - 36f)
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
            drawShareTextTop(label, x + 18f, top + 11f, paint)
        }
    }

    var cursor = top + 64f
    val namePaint = sharePaint(72f, palette.onSurface, bold = true)
    drawShareFittedText(card.username, SHARE_MARGIN, cursor, namePaint, SHARE_CONTENT_WIDTH)
    cursor += 86f
    val periodPaint = sharePaint(36f, palette.accentMint, bold = true)
    drawShareFittedText(card.periodTitle, SHARE_MARGIN, cursor, periodPaint, SHARE_CONTENT_WIDTH)
    cursor += 48f
    if (card.periodSubtitle.isNotBlank()) {
        val subPaint = sharePaint(25f, palette.muted)
        drawShareFittedText(card.periodSubtitle, SHARE_MARGIN, cursor, subPaint, SHARE_CONTENT_WIDTH)
        cursor += 34f
    }
    return cursor
}

private fun DrawScope.drawShareHero(
    card: WrapUpShareCard,
    top: Float,
    palette: WrapUpExportPalette
): Float {
    val corner = CornerRadius(36f, 36f)
    drawRoundRect(
        color = palette.surface,
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(SHARE_CONTENT_WIDTH, SHARE_HERO_HEIGHT),
        cornerRadius = corner
    )
    // Accent wash and edge keep the hero reading as the lead card instead of a
    // flat tile. The wash sits behind text and fades out before the value.
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(palette.accent.copy(alpha = 0.26f), Color.Transparent),
            start = Offset(SHARE_MARGIN, top),
            end = Offset(SHARE_MARGIN + SHARE_CONTENT_WIDTH * 0.72f, top + SHARE_HERO_HEIGHT)
        ),
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(SHARE_CONTENT_WIDTH, SHARE_HERO_HEIGHT),
        cornerRadius = corner
    )
    drawRoundRect(
        color = palette.accent.copy(alpha = 0.42f),
        topLeft = Offset(SHARE_MARGIN, top),
        size = Size(SHARE_CONTENT_WIDTH, SHARE_HERO_HEIGHT),
        cornerRadius = corner,
        style = Stroke(width = 2f)
    )
    drawRoundRect(
        color = palette.accent,
        topLeft = Offset(SHARE_MARGIN + 22f, top + 28f),
        size = Size(6f, SHARE_HERO_HEIGHT - 56f),
        cornerRadius = CornerRadius(3f, 3f)
    )
    val valuePaint = sharePaint(100f, palette.onSurface, bold = true)
    val periodPaint = sharePaint(24f, palette.accent, bold = true)
    val periodWidth = 360f
    val valueMaxWidth = SHARE_CONTENT_WIDTH - 80f - periodWidth
    // A five-digit change count used to run out of the hero tile; fit it to the
    // space left beside the period instead of assuming two digits.
    drawShareFittedText(card.heroValue, SHARE_MARGIN + 40f, top + 14f, valuePaint, valueMaxWidth)
    val labelPaint = sharePaint(26f, palette.muted)
    drawShareFittedText(
        card.heroLabel,
        SHARE_MARGIN + 42f,
        top + 128f,
        labelPaint,
        valueMaxWidth.coerceAtLeast(0f)
    )
    drawShareRightText(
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
    val tileWidth = (SHARE_CONTENT_WIDTH - SHARE_GRID_GAP) / 2f
    val accents = listOf(palette.accent, palette.accentMint, palette.accentWarm, palette.accent)
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val column = index % 2
        val row = index / 2
        val x = SHARE_MARGIN + column * (tileWidth + SHARE_GRID_GAP)
        val y = top + row * (SHARE_STAT_HEIGHT + SHARE_GRID_GAP)
        drawRoundRect(
            color = palette.surface,
            topLeft = Offset(x, y),
            size = Size(tileWidth, SHARE_STAT_HEIGHT),
            cornerRadius = CornerRadius(28f, 28f)
        )
        drawRoundRect(
            color = accents[index % accents.size],
            topLeft = Offset(x + 32f, y),
            size = Size(42f, 5f),
            cornerRadius = CornerRadius(2.5f, 2.5f)
        )
        val valuePaint = sharePaint(42f, palette.onSurface, bold = true)
        drawShareFittedText(stat.value, x + 26f, y + 16f, valuePaint, tileWidth - 52f)
        val labelPaint = sharePaint(21f, palette.muted)
        drawShareFittedText(stat.label, x + 26f, y + 76f, labelPaint, tileWidth - 52f)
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
    val tileWidth = (SHARE_CONTENT_WIDTH - SHARE_GRID_GAP * (tiles.size - 1)) / tiles.size
    val accents = listOf(palette.accentWarm, palette.accentMint)
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val x = SHARE_MARGIN + index * (tileWidth + SHARE_GRID_GAP)
        drawRoundRect(
            color = palette.surface,
            topLeft = Offset(x, top),
            size = Size(tileWidth, SHARE_SPOTLIGHT_HEIGHT),
            cornerRadius = CornerRadius(26f, 26f)
        )
        drawRoundRect(
            color = accents[index % accents.size],
            topLeft = Offset(x + 30f, top),
            size = Size(38f, 5f),
            cornerRadius = CornerRadius(2.5f, 2.5f)
        )
        val labelPaint = sharePaint(20f, palette.muted)
        val valuePaint = sharePaint(31f, palette.accentMint, bold = true)
        drawShareFittedText(stat.label, x + 24f, top + 18f, labelPaint, tileWidth - 48f)
        drawShareFittedText(stat.value, x + 24f, top + 52f, valuePaint, tileWidth - 48f)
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
    drawShareFittedText(
        "TOP TITLES",
        SHARE_MARGIN,
        cursor,
        shareEyebrowPaint(20f, palette.accent),
        SHARE_CONTENT_WIDTH
    )
    cursor += 32f
    val headingPaint = sharePaint(26f, palette.accentWarm, bold = true)
    drawShareFittedText(
        card.topTitlesHeading.orEmpty(),
        SHARE_MARGIN,
        cursor,
        headingPaint,
        SHARE_CONTENT_WIDTH
    )
    cursor += 36f
    val rows = card.topTitles.take(4)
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
                color = palette.accent.copy(alpha = 0.55f),
                topLeft = Offset(SHARE_MARGIN, cursor),
                size = Size(SHARE_CONTENT_WIDTH, SHARE_TITLE_BOX_HEIGHT),
                cornerRadius = CornerRadius(22f, 22f),
                style = Stroke(width = 2f)
            )
        }
        drawShareRankBadge(
            rank = row.rank,
            left = SHARE_MARGIN + 16f,
            top = cursor + 14f,
            accent = palette.accent,
            palette = palette,
            highlight = highlight
        )
        val titlePaint = sharePaint(26f, palette.onSurface, bold = true)
        val metaPaint = sharePaint(20f, palette.muted)
        // Reserve the full trailing cell: 22px right edge + 86px max text +
        // 10px gap. 92f let a long trailing value run into the title.
        val trailingWidth = if (row.trailing != null) 118f else 22f
        val textX = SHARE_MARGIN + 82f
        val textWidth = SHARE_CONTENT_WIDTH - 82f - trailingWidth
        val titleY = if (row.meta.isBlank()) cursor + 18f else cursor + 8f
        drawShareFittedText(row.title, textX, titleY, titlePaint, textWidth)
        if (row.meta.isNotBlank()) {
            drawShareFittedText(row.meta, textX, cursor + 38f, metaPaint, textWidth)
        }
        row.trailing?.let { trailing ->
            val trailingPaint = sharePaint(28f, palette.accentMint, bold = true)
            drawShareRightText(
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
    // Every column card takes the tallest row count so their bottom edges line
    // up; the page layout reserves the same shared height.
    val maxRows = columns.maxOf { it.rows.size.coerceAtMost(SHARE_BREAKDOWN_ROW_LIMIT) }
    val panelHeight = shareBreakdownPanelHeight(maxRows)
    columns.forEachIndexed { index, column ->
        drawShareBreakdownColumn(
            title = column.title,
            rows = column.rows,
            x = SHARE_MARGIN + index * (columnWidth + gap),
            top = top,
            width = columnWidth,
            panelHeight = panelHeight,
            accent = column.accent,
            palette = palette
        )
    }
    return top + panelHeight
}

private fun DrawScope.drawShareBreakdownColumn(
    title: String,
    rows: List<WrapUpShareRow>,
    x: Float,
    top: Float,
    width: Float,
    panelHeight: Float,
    accent: Color,
    palette: WrapUpExportPalette
) {
    val shownRows = rows.take(SHARE_BREAKDOWN_ROW_LIMIT)
    drawRoundRect(
        color = palette.surface,
        topLeft = Offset(x, top),
        size = Size(width, panelHeight),
        cornerRadius = CornerRadius(28f, 28f)
    )
    drawRoundRect(
        color = accent,
        topLeft = Offset(x + 32f, top),
        size = Size(48f, 5f),
        cornerRadius = CornerRadius(2.5f, 2.5f)
    )
    val innerX = x + 18f
    val innerWidth = width - 36f
    val headingPaint = shareEyebrowPaint(18f, accent)
    drawShareFittedText(title, innerX, top + 18f, headingPaint, innerWidth)
    var cursor = top + SHARE_BREAKDOWN_PANEL_HEADER
    val labelPaint = sharePaint(20f, palette.onSurface)
    val valuePaint = sharePaint(20f, palette.muted)
    // Measure the widest count (e.g. 1000+) and keep 46px as the floor; the
    // fixed 46px column cut four-digit values down to an ellipsis.
    val valueWidth = (shownRows.maxOfOrNull { valuePaint.measureText(it.value) } ?: 0f)
        .coerceAtLeast(46f)
        .coerceAtMost(innerWidth * 0.55f)
    shownRows.forEach { row ->
        drawShareFittedText(row.label, innerX, cursor, labelPaint, innerWidth - valueWidth)
        drawShareRightText(row.value, innerX + innerWidth, cursor, valuePaint, valueWidth)
        val barTop = cursor + SHARE_BREAKDOWN_BAR_TOP
        drawRoundRect(
            color = palette.track,
            topLeft = Offset(innerX, barTop),
            size = Size(innerWidth, SHARE_BREAKDOWN_BAR_HEIGHT),
            cornerRadius = CornerRadius(5f, 5f)
        )
        val barWidth = (innerWidth * row.fraction.coerceIn(0.04f, 1f))
            .coerceAtLeast(8f)
        drawRoundRect(
            color = accent,
            topLeft = Offset(innerX, barTop),
            size = Size(barWidth, SHARE_BREAKDOWN_BAR_HEIGHT),
            cornerRadius = CornerRadius(5f, 5f)
        )
        cursor += SHARE_BREAKDOWN_ROW_PITCH
    }
}

private fun DrawScope.drawShareMetaAndFooter(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    layout: WrapUpPageLayout,
    palette: WrapUpExportPalette
) {
    if (layout.metaBlocks.isNotEmpty()) {
        var cursor = layout.metaTop
        layout.metaBlocks.forEachIndexed { index, block ->
            if (index > 0) cursor += 8f
            block.lines.forEach { line ->
                drawShareTextTop(line, SHARE_MARGIN, cursor, block.paint)
                cursor += shareLineHeight(block.paint)
            }
        }
    }

    drawLine(
        color = palette.track,
        start = Offset(SHARE_MARGIN + 16f, layout.dividerTop),
        end = Offset(SHARE_MARGIN + SHARE_CONTENT_WIDTH, layout.dividerTop),
        strokeWidth = 2f
    )
    drawCircle(
        color = palette.accent,
        radius = 5f,
        center = Offset(SHARE_MARGIN + 4f, layout.dividerTop)
    )
    drawShareRightText(
        card.footer,
        SHARE_MARGIN + SHARE_CONTENT_WIDTH,
        layout.footerTop,
        sharePaint(21f, palette.muted),
        SHARE_CONTENT_WIDTH
    )
}
