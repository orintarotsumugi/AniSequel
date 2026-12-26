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
import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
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

private const val SHARE_MARGIN = 60f
private const val SHARE_CONTENT_WIDTH = WRAP_UP_SHARE_WIDTH - SHARE_MARGIN * 2f
private const val SHARE_TOP = 56f
private const val SHARE_FOOTER_BOTTOM = 64f
private const val SHARE_DIVIDER_GAP = 22f
private const val SHARE_META_GAP = 14f
private const val SHARE_SECTION_GAP = 28f

private const val SHARE_HEADER_BADGE_HEIGHT = 44f
private const val SHARE_HERO_HEIGHT = 172f
private const val SHARE_STAT_HEIGHT = 118f
private const val SHARE_SPOTLIGHT_HEIGHT = 104f
private const val SHARE_TITLE_BOX_HEIGHT = 68f
private const val SHARE_TITLE_PITCH = 78f
private const val SHARE_GRID_GAP = 18f
private const val SHARE_BREAKDOWN_ROW_PITCH = 48f

/**
 * The page height a render will produce. Standard measures its full content;
 * fixed formats always use their exact height so the file matches the label in
 * the sheet and the store/chat preview ratio.
 */
internal fun wrapUpExportHeight(card: WrapUpShareCard, options: WrapUpExportOptions): Int =
    options.format.fixedHeight ?: ceil(measureWrapUpNaturalLayout(card, options).naturalHeight).toInt()

private fun measureWrapUpNaturalLayout(
    card: WrapUpShareCard,
    options: WrapUpExportOptions
): WrapUpPageLayout = layoutWrapUpPage(card, options, pageHeight = 0f, naturalOnly = true)

private data class ShareMetaBlock(val lines: List<String>, val paint: Paint)

private data class WrapUpPageLayout(
    val headerTop: Float,
    val heroTop: Float,
    val statsTop: Float?,
    val spotlightsTop: Float?,
    val titlesTop: Float?,
    val breakdownsTop: Float?,
    val captionTop: Float?,
    val captionLines: List<String>,
    val metaTop: Float,
    val metaBlocks: List<ShareMetaBlock>,
    val dividerTop: Float,
    val footerTop: Float,
    val pageHeight: Float,
    val contentScale: Float,
    val horizontalOffset: Float,
    val naturalHeight: Float,
    val cornerRadius: Float
)

private fun layoutWrapUpPage(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    pageHeight: Float,
    naturalOnly: Boolean = false
): WrapUpPageLayout {
    val palette = options.palette
    val headerTop = SHARE_TOP
    val headerBottom = headerTop + 64f + 86f + 48f +
        if (card.periodSubtitle.isNotBlank()) 34f else 0f

    var cursor = headerBottom
    val heroTop = cursor + 26f
    cursor = heroTop + SHARE_HERO_HEIGHT

    var statsTop: Float? = null
    if (options.showStats && card.stats.isNotEmpty()) {
        statsTop = cursor + 24f
        val shown = card.stats.take(4).size
        val rows = (shown + 1) / 2
        cursor = statsTop + rows * SHARE_STAT_HEIGHT + (rows - 1) * SHARE_GRID_GAP
    }

    var spotlightsTop: Float? = null
    if (options.showSpotlights && card.spotlights.isNotEmpty()) {
        spotlightsTop = cursor + 20f
        cursor = spotlightsTop + SHARE_SPOTLIGHT_HEIGHT
    }

    var titlesTop: Float? = null
    if (options.showTitles &&
        !card.topTitlesHeading.isNullOrBlank() &&
        card.topTitles.isNotEmpty()
    ) {
        titlesTop = cursor + 30f
        val rows = card.topTitles.take(4).size
        cursor = titlesTop + 32f + rows * SHARE_TITLE_PITCH
    }

    var breakdownsTop: Float? = null
    val hasBreakdowns = card.genres.isNotEmpty() ||
        card.formats.isNotEmpty() ||
        card.statuses.isNotEmpty()
    if (options.showBreakdowns && hasBreakdowns) {
        breakdownsTop = cursor + 32f
        val rows = maxOf(card.genres.size, card.formats.size, card.statuses.size)
            .coerceAtMost(5)
        cursor = breakdownsTop + 24f + rows * SHARE_BREAKDOWN_ROW_PITCH
    }

    var captionTop: Float? = null
    var captionLines = emptyList<String>()
    val captionText = options.caption.trim()
    if (captionText.isNotEmpty()) {
        val captionPaint = sharePaint(28f, palette.onSurface, bold = true)
        val maxLines = if (options.format == WrapUpExportFormat.STANDARD) 2 else 1
        captionLines = wrapShareLines(captionText, captionPaint, SHARE_CONTENT_WIDTH, maxLines)
        if (captionLines.isNotEmpty()) {
            captionTop = cursor + 24f
            cursor = captionTop + captionLines.size * shareLineHeight(captionPaint)
        }
    }

    val metaBlocks = buildShareMetaBlocks(card, options, palette)
    val metaHeight = shareMetaHeight(metaBlocks)
    val metaNaturalTop = cursor + SHARE_SECTION_GAP
    val naturalDividerTop = metaNaturalTop + metaHeight +
        if (metaBlocks.isNotEmpty()) SHARE_META_GAP else 0f
    val naturalFooterTop = naturalDividerTop + SHARE_DIVIDER_GAP
    val footerPaint = sharePaint(21f, palette.muted)
    val naturalHeight = naturalFooterTop + shareLineHeight(footerPaint) + 36f

    if (naturalOnly) {
        return WrapUpPageLayout(
            headerTop = headerTop,
            heroTop = heroTop,
            statsTop = statsTop,
            spotlightsTop = spotlightsTop,
            titlesTop = titlesTop,
            breakdownsTop = breakdownsTop,
            captionTop = captionTop,
            captionLines = captionLines,
            metaTop = metaNaturalTop,
            metaBlocks = metaBlocks,
            dividerTop = naturalDividerTop,
            footerTop = naturalFooterTop,
            pageHeight = naturalHeight,
            contentScale = 1f,
            horizontalOffset = 0f,
            naturalHeight = naturalHeight,
            cornerRadius = 0f
        )
    }

    val format = options.format
    val fixedHeight = format.fixedHeight
    val resolvedHeight = if (fixedHeight != null) fixedHeight.toFloat() else pageHeight
    val contentScale = if (naturalHeight > resolvedHeight) {
        resolvedHeight / naturalHeight
    } else {
        1f
    }
    // Fixed formats pin the footer to the bottom when the complete content fits,
    // so a sparse Square card does not leave the credit floating mid-page.
    val pinned = fixedHeight != null && naturalHeight <= resolvedHeight
    val footerTop = if (pinned) resolvedHeight - SHARE_FOOTER_BOTTOM else naturalFooterTop
    val dividerTop = if (pinned) footerTop - SHARE_DIVIDER_GAP else naturalDividerTop
    val metaTop = if (pinned) {
        maxOf(metaNaturalTop, dividerTop - SHARE_META_GAP - metaHeight)
    } else {
        metaNaturalTop
    }
    val horizontalOffset = if (contentScale < 1f) {
        WRAP_UP_SHARE_WIDTH * (1f - contentScale) / 2f
    } else {
        0f
    }
    return WrapUpPageLayout(
        headerTop = headerTop,
        heroTop = heroTop,
        statsTop = statsTop,
        spotlightsTop = spotlightsTop,
        titlesTop = titlesTop,
        breakdownsTop = breakdownsTop,
        captionTop = captionTop,
        captionLines = captionLines,
        metaTop = metaTop,
        metaBlocks = metaBlocks,
        dividerTop = dividerTop,
        footerTop = footerTop,
        pageHeight = resolvedHeight,
        contentScale = contentScale,
        horizontalOffset = horizontalOffset,
        naturalHeight = naturalHeight,
        cornerRadius = if (format == WrapUpExportFormat.STANDARD) WRAP_UP_STANDARD_CORNER else 0f
    )
}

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
    layout.statsTop?.let { top ->
        if (options.showStats && card.stats.isNotEmpty()) {
            drawShareStats(card, top, palette)
        }
    }
    layout.spotlightsTop?.let { top ->
        if (options.showSpotlights && card.spotlights.isNotEmpty()) {
            drawShareSpotlights(card, top, palette)
        }
    }
    layout.titlesTop?.let { top ->
        if (options.showTitles &&
            !card.topTitlesHeading.isNullOrBlank() &&
            card.topTitles.isNotEmpty()
        ) {
            drawShareTitles(card, top, palette)
        }
    }
    layout.breakdownsTop?.let { top ->
        val hasBreakdowns = card.genres.isNotEmpty() ||
            card.formats.isNotEmpty() ||
            card.statuses.isNotEmpty()
        if (options.showBreakdowns && hasBreakdowns) {
            drawShareBreakdowns(card, top, palette)
        }
    }
    layout.captionTop?.let { top ->
        val paint = sharePaint(28f, palette.onSurface, bold = true)
        var cursor = top
        layout.captionLines.forEach { line ->
            drawShareTextTop(line, SHARE_MARGIN, cursor, paint)
            cursor += shareLineHeight(paint)
        }
    }
    drawShareMetaAndFooter(card, options, layout, palette)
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
    var bottom = top
    tiles.forEachIndexed { index, stat ->
        val x = SHARE_MARGIN + index * (tileWidth + SHARE_GRID_GAP)
        drawRoundRect(
            color = palette.surface,
            topLeft = Offset(x, top),
            size = Size(tileWidth, SHARE_SPOTLIGHT_HEIGHT),
            cornerRadius = CornerRadius(26f, 26f)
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
    val headingPaint = sharePaint(27f, palette.accentWarm, bold = true)
    drawShareFittedText(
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
        drawShareTextTop(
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
    drawShareFittedText(title, x, top, headingPaint, width)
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
        drawShareFittedText(row.label, x, cursor, labelPaint, width - valueWidth)
        drawShareRightText(row.value, x + width, cursor, valuePaint, valueWidth)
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

private fun buildShareMetaBlocks(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    palette: WrapUpExportPalette
): List<ShareMetaBlock> {
    if (!options.showHighlights) return emptyList()
    val lifetimePaint = sharePaint(21f, palette.muted)
    val milestonePaint = sharePaint(21f, palette.accentMint, bold = true)
    val otakuPaint = sharePaint(23f, palette.accentWarm, bold = true)
    return buildList {
        card.lifetimeLine?.takeIf { it.isNotBlank() }?.let { line ->
            val wrapped = wrapShareLines(line, lifetimePaint, SHARE_CONTENT_WIDTH, maxLines = 2)
            if (wrapped.isNotEmpty()) add(ShareMetaBlock(wrapped, lifetimePaint))
        }
        card.milestoneLine?.takeIf { it.isNotBlank() }?.let { line ->
            add(
                ShareMetaBlock(
                    listOf(fitShareText(line, milestonePaint, SHARE_CONTENT_WIDTH)),
                    milestonePaint
                )
            )
        }
        card.otakuLine?.takeIf { it.isNotBlank() }?.let { line ->
            add(
                ShareMetaBlock(
                    listOf(fitShareText(line, otakuPaint, SHARE_CONTENT_WIDTH)),
                    otakuPaint
                )
            )
        }
    }
}

private fun shareMetaHeight(blocks: List<ShareMetaBlock>): Float {
    if (blocks.isEmpty()) return 0f
    var total = 0f
    blocks.forEachIndexed { index, block ->
        if (index > 0) total += 8f
        total += block.lines.size * shareLineHeight(block.paint)
    }
    return total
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
        start = Offset(SHARE_MARGIN, layout.dividerTop),
        end = Offset(SHARE_MARGIN + SHARE_CONTENT_WIDTH, layout.dividerTop),
        strokeWidth = 2f
    )
    drawShareRightText(
        card.footer,
        SHARE_MARGIN + SHARE_CONTENT_WIDTH,
        layout.footerTop,
        sharePaint(21f, palette.muted),
        SHARE_CONTENT_WIDTH
    )
}
