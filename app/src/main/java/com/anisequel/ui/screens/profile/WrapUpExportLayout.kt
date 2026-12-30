/*
 * Measures and lays out the exported Wrap-Up page: section placements,
 * caption wrapping, meta/footer heights and fixed-format fitting. Split from
 * WrapUpExportRenderer.kt to keep each file focused on one job.
 *
 * This file was written for AniSequel; the page re-layout and export formats it
 * supports are adapted from AniSync (https://github.com/Marco-9456/AniSync) by
 * Marco-9456 / Mohammed.Aldakhil (https://github.com/Marco-9456), licensed under
 * the GNU General Public License v3.0. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import android.graphics.Paint

internal const val SHARE_MARGIN = 60f
internal const val SHARE_CONTENT_WIDTH = WRAP_UP_SHARE_WIDTH - SHARE_MARGIN * 2f
private const val SHARE_TOP = 56f
private const val SHARE_FOOTER_BOTTOM = 64f
private const val SHARE_DIVIDER_GAP = 22f
private const val SHARE_META_GAP = 14f
private const val SHARE_SECTION_GAP = 28f

internal const val SHARE_HERO_HEIGHT = 172f
internal const val SHARE_STAT_HEIGHT = 118f
internal const val SHARE_SPOTLIGHT_HEIGHT = 104f
internal const val SHARE_TITLE_BOX_HEIGHT = 86f
internal const val SHARE_TITLE_PITCH = 96f
internal const val SHARE_GRID_GAP = 18f
internal const val SHARE_RHYTHM_HEIGHT = 166f
internal const val SHARE_TOP_RATED_LIMIT = 3
internal const val SHARE_STUDIO_ROW_LIMIT = 5
internal const val SHARE_BREAKDOWN_ROW_LIMIT = 5
internal const val SHARE_STUDIO_PANEL_HEADER = 54f
internal const val SHARE_STUDIO_ROW_PITCH = 42f
internal const val SHARE_STUDIO_BAR_TOP = 26f
internal const val SHARE_STUDIO_BAR_HEIGHT = 8f
internal const val SHARE_STUDIO_PANEL_BOTTOM = 14f
internal const val SHARE_BREAKDOWN_PANEL_HEADER = 52f
internal const val SHARE_BREAKDOWN_ROW_PITCH = 48f
internal const val SHARE_BREAKDOWN_BAR_TOP = 26f
internal const val SHARE_BREAKDOWN_BAR_HEIGHT = 10f
internal const val SHARE_BREAKDOWN_PANEL_BOTTOM = 16f
private const val SHARE_TITLES_HEADER_HEIGHT = 68f
private const val SHARE_TOP_RATED_HEADER_HEIGHT = 32f

internal fun shareStudioPanelHeight(rows: Int): Float =
    SHARE_STUDIO_PANEL_HEADER +
        (rows.coerceAtLeast(1) - 1) * SHARE_STUDIO_ROW_PITCH +
        SHARE_STUDIO_BAR_TOP + SHARE_STUDIO_BAR_HEIGHT + SHARE_STUDIO_PANEL_BOTTOM

internal fun shareBreakdownPanelHeight(rows: Int): Float =
    SHARE_BREAKDOWN_PANEL_HEADER +
        (rows.coerceAtLeast(1) - 1) * SHARE_BREAKDOWN_ROW_PITCH +
        SHARE_BREAKDOWN_BAR_TOP + SHARE_BREAKDOWN_BAR_HEIGHT + SHARE_BREAKDOWN_PANEL_BOTTOM

/** Height of the featured-cover row, including its eyebrow and title/meta lines. */
internal fun shareCoverSectionHeight(count: Int): Float =
    38f + shareCoverArtHeight(count) + 24f + 62f

internal fun shareCoverArtHeight(count: Int): Float = when (count.coerceAtMost(3)) {
    1 -> 540f
    2 -> 510f
    else -> 420f
}

internal fun shareCoverCardWidth(count: Int): Float = when (count.coerceAtMost(3)) {
    1 -> 380f
    2 -> 360f
    else -> 296f
}

internal fun measureWrapUpNaturalLayout(
    card: WrapUpShareCard,
    options: WrapUpExportOptions
): WrapUpPageLayout = layoutWrapUpPage(card, options, pageHeight = 0f, naturalOnly = true)

internal data class ShareMetaBlock(val lines: List<String>, val paint: Paint)

internal data class WrapUpPageLayout(
    val headerTop: Float,
    val heroTop: Float,
    val statsTop: Float?,
    val spotlightsTop: Float?,
    val coversTop: Float?,
    val rhythmTop: Float?,
    val titlesTop: Float?,
    val topRatedTop: Float?,
    val studiosTop: Float?,
    val breakdownsTop: Float?,
    val sectionTops: Map<WrapUpExportSection, Float>,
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

private data class SectionPlacement(val top: Float?, val next: Float)

private data class CaptionPlacement(
    val top: Float?,
    val lines: List<String>,
    val next: Float
)

private data class ContentPlacement(
    val headerTop: Float,
    val heroTop: Float,
    val statsTop: Float?,
    val spotlightsTop: Float?,
    val coversTop: Float?,
    val rhythmTop: Float?,
    val titlesTop: Float?,
    val topRatedTop: Float?,
    val studiosTop: Float?,
    val breakdownsTop: Float?,
    val sectionTops: Map<WrapUpExportSection, Float>,
    val captionTop: Float?,
    val captionLines: List<String>,
    val endCursor: Float
)

private data class PageFit(
    val pageHeight: Float,
    val contentScale: Float,
    val horizontalOffset: Float,
    val footerTop: Float,
    val dividerTop: Float,
    val metaTop: Float,
    val cornerRadius: Float
)

private fun contentHeaderBottom(card: WrapUpShareCard, headerTop: Float): Float =
    headerTop + 64f + 86f + 48f +
        if (card.periodSubtitle.isNotBlank()) 34f else 0f

private fun placeStats(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    if (!options.showStats || card.stats.isEmpty()) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 24f
    val shown = card.stats.take(4).size
    val rows = (shown + 1) / 2
    return SectionPlacement(
        top = top,
        next = top + rows * SHARE_STAT_HEIGHT + (rows - 1) * SHARE_GRID_GAP
    )
}

private fun placeSpotlights(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    if (!options.showSpotlights || card.spotlights.isEmpty()) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 20f
    return SectionPlacement(top = top, next = top + SHARE_SPOTLIGHT_HEIGHT)
}

private fun placeCovers(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    val shown = card.covers.take(3)
    if (!options.showCovers || shown.isEmpty()) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 30f
    return SectionPlacement(
        top = top,
        next = top + shareCoverSectionHeight(shown.size)
    )
}

private fun placeRhythm(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    if (!options.showRhythm || card.rhythm.isEmpty()) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 32f
    return SectionPlacement(top = top, next = top + SHARE_RHYTHM_HEIGHT)
}

private fun placeTitles(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    if (!options.showTitles ||
        card.topTitlesHeading.isNullOrBlank() ||
        card.topTitles.isEmpty()
    ) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 30f
    val rows = card.topTitles.take(4).size
    val bottom = top + SHARE_TITLES_HEADER_HEIGHT +
        (rows - 1) * SHARE_TITLE_PITCH + SHARE_TITLE_BOX_HEIGHT
    return SectionPlacement(top = top, next = bottom)
}

private fun placeTopRated(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    if (!options.showTopRated || card.topRated.isEmpty()) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 32f
    val rows = card.topRated.take(SHARE_TOP_RATED_LIMIT).size
    val bottom = top + SHARE_TOP_RATED_HEADER_HEIGHT +
        (rows - 1) * SHARE_TITLE_PITCH + SHARE_TITLE_BOX_HEIGHT
    return SectionPlacement(top = top, next = bottom)
}

private fun placeStudios(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    if (!options.showStudios || (card.studios.isEmpty() && card.tags.isEmpty())) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 32f
    val rows = maxOf(card.studios.size, card.tags.size)
        .coerceAtMost(SHARE_STUDIO_ROW_LIMIT)
    return SectionPlacement(top = top, next = top + shareStudioPanelHeight(rows))
}

private fun placeBreakdowns(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement {
    val hasBreakdowns = card.genres.isNotEmpty() ||
        card.formats.isNotEmpty() ||
        card.statuses.isNotEmpty()
    if (!options.showBreakdowns || !hasBreakdowns) {
        return SectionPlacement(top = null, next = cursor)
    }
    val top = cursor + 32f
    val rows = maxOf(card.genres.size, card.formats.size, card.statuses.size)
        .coerceAtMost(SHARE_BREAKDOWN_ROW_LIMIT)
    return SectionPlacement(top = top, next = top + shareBreakdownPanelHeight(rows))
}

private fun placeCaption(
    options: WrapUpExportOptions,
    palette: WrapUpExportPalette,
    cursor: Float
): CaptionPlacement {
    val captionText = options.caption.trim()
    if (captionText.isEmpty()) {
        return CaptionPlacement(top = null, lines = emptyList(), next = cursor)
    }
    val captionPaint = sharePaint(28f, palette.onSurface, bold = true)
    val maxLines = if (options.format == WrapUpExportFormat.STANDARD) 2 else 1
    val lines = wrapShareLines(captionText, captionPaint, SHARE_CONTENT_WIDTH, maxLines)
    if (lines.isEmpty()) {
        return CaptionPlacement(top = null, lines = emptyList(), next = cursor)
    }
    val top = cursor + 24f
    return CaptionPlacement(
        top = top,
        lines = lines,
        next = top + lines.size * shareLineHeight(captionPaint)
    )
}

private fun placeSection(
    section: WrapUpExportSection,
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    cursor: Float
): SectionPlacement = when (section) {
    WrapUpExportSection.STATS -> placeStats(card, options, cursor)
    WrapUpExportSection.SPOTLIGHTS -> placeSpotlights(card, options, cursor)
    WrapUpExportSection.COVERS -> placeCovers(card, options, cursor)
    WrapUpExportSection.RHYTHM -> placeRhythm(card, options, cursor)
    WrapUpExportSection.TITLES -> placeTitles(card, options, cursor)
    WrapUpExportSection.TOP_RATED -> placeTopRated(card, options, cursor)
    WrapUpExportSection.STUDIOS -> placeStudios(card, options, cursor)
    WrapUpExportSection.BREAKDOWNS -> placeBreakdowns(card, options, cursor)
    WrapUpExportSection.HIGHLIGHTS -> SectionPlacement(top = null, next = cursor)
}

private fun layoutContent(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    palette: WrapUpExportPalette
): ContentPlacement {
    val headerTop = SHARE_TOP
    val headerBottom = if (options.showHeader) {
        contentHeaderBottom(card, headerTop)
    } else {
        headerTop
    }
    val heroTop = if (options.showHero) headerBottom + 26f else headerBottom
    var cursor = if (options.showHero) heroTop + SHARE_HERO_HEIGHT else headerBottom
    val tops = linkedMapOf<WrapUpExportSection, Float>()
    options.orderedSections.forEach { section ->
        val placement = placeSection(section, card, options, cursor)
        placement.top?.let { tops[section] = it }
        cursor = placement.next
    }
    val caption = placeCaption(options, palette, cursor)
    return ContentPlacement(
        headerTop = headerTop,
        heroTop = heroTop,
        statsTop = tops[WrapUpExportSection.STATS],
        spotlightsTop = tops[WrapUpExportSection.SPOTLIGHTS],
        coversTop = tops[WrapUpExportSection.COVERS],
        rhythmTop = tops[WrapUpExportSection.RHYTHM],
        titlesTop = tops[WrapUpExportSection.TITLES],
        topRatedTop = tops[WrapUpExportSection.TOP_RATED],
        studiosTop = tops[WrapUpExportSection.STUDIOS],
        breakdownsTop = tops[WrapUpExportSection.BREAKDOWNS],
        sectionTops = tops,
        captionTop = caption.top,
        captionLines = caption.lines,
        endCursor = caption.next
    )
}

private fun resolvePageHeight(format: WrapUpExportFormat, pageHeight: Float): Float {
    val fixedHeight = format.fixedHeight
    return if (fixedHeight != null) fixedHeight.toFloat() else pageHeight
}

private fun resolveContentScale(naturalHeight: Float, resolvedHeight: Float): Float =
    if (naturalHeight > resolvedHeight) resolvedHeight / naturalHeight else 1f

private fun isFooterPinned(
    format: WrapUpExportFormat,
    naturalHeight: Float,
    resolvedHeight: Float
): Boolean = format.fixedHeight != null && naturalHeight <= resolvedHeight

private fun resolveFooterTop(
    pinned: Boolean,
    resolvedHeight: Float,
    naturalFooterTop: Float
): Float = if (pinned) resolvedHeight - SHARE_FOOTER_BOTTOM else naturalFooterTop

private fun resolveDividerTop(
    pinned: Boolean,
    footerTop: Float,
    naturalDividerTop: Float
): Float = if (pinned) footerTop - SHARE_DIVIDER_GAP else naturalDividerTop

private fun resolveMetaTop(
    pinned: Boolean,
    metaNaturalTop: Float,
    dividerTop: Float,
    metaHeight: Float
): Float = if (pinned) {
    maxOf(metaNaturalTop, dividerTop - SHARE_META_GAP - metaHeight)
} else {
    metaNaturalTop
}

private fun resolveHorizontalOffset(contentScale: Float): Float =
    if (contentScale < 1f) WRAP_UP_SHARE_WIDTH * (1f - contentScale) / 2f else 0f

private fun resolveCornerRadius(format: WrapUpExportFormat): Float =
    if (format == WrapUpExportFormat.STANDARD) WRAP_UP_STANDARD_CORNER else 0f

// Fixed formats pin the footer to the bottom when the complete content fits,
// so a sparse Square card does not leave the credit floating mid-page.
private fun pageFit(
    format: WrapUpExportFormat,
    pageHeight: Float,
    naturalHeight: Float,
    metaNaturalTop: Float,
    metaHeight: Float,
    naturalDividerTop: Float,
    naturalFooterTop: Float
): PageFit {
    val resolvedHeight = resolvePageHeight(format, pageHeight)
    val contentScale = resolveContentScale(naturalHeight, resolvedHeight)
    val pinned = isFooterPinned(format, naturalHeight, resolvedHeight)
    val footerTop = resolveFooterTop(pinned, resolvedHeight, naturalFooterTop)
    val dividerTop = resolveDividerTop(pinned, footerTop, naturalDividerTop)
    val metaTop = resolveMetaTop(pinned, metaNaturalTop, dividerTop, metaHeight)
    return PageFit(
        pageHeight = resolvedHeight,
        contentScale = contentScale,
        horizontalOffset = resolveHorizontalOffset(contentScale),
        footerTop = footerTop,
        dividerTop = dividerTop,
        metaTop = metaTop,
        cornerRadius = resolveCornerRadius(format)
    )
}

private fun naturalPageLayout(
    content: ContentPlacement,
    metaBlocks: List<ShareMetaBlock>,
    metaTop: Float,
    dividerTop: Float,
    footerTop: Float,
    naturalHeight: Float
): WrapUpPageLayout = WrapUpPageLayout(
    headerTop = content.headerTop,
    heroTop = content.heroTop,
    statsTop = content.statsTop,
    spotlightsTop = content.spotlightsTop,
    coversTop = content.coversTop,
    rhythmTop = content.rhythmTop,
    titlesTop = content.titlesTop,
    topRatedTop = content.topRatedTop,
    studiosTop = content.studiosTop,
    breakdownsTop = content.breakdownsTop,
    sectionTops = content.sectionTops,
    captionTop = content.captionTop,
    captionLines = content.captionLines,
    metaTop = metaTop,
    metaBlocks = metaBlocks,
    dividerTop = dividerTop,
    footerTop = footerTop,
    pageHeight = naturalHeight,
    contentScale = 1f,
    horizontalOffset = 0f,
    naturalHeight = naturalHeight,
    cornerRadius = 0f
)

internal fun layoutWrapUpPage(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    pageHeight: Float,
    naturalOnly: Boolean = false
): WrapUpPageLayout {
    val palette = options.palette
    val content = layoutContent(card, options, palette)
    val metaBlocks = buildShareMetaBlocks(card, options, palette)
    val metaHeight = shareMetaHeight(metaBlocks)
    val metaNaturalTop = content.endCursor + SHARE_SECTION_GAP
    val metaBottom = metaNaturalTop + metaHeight
    val naturalDividerTop = if (options.showFooter) {
        metaBottom + if (metaBlocks.isNotEmpty()) SHARE_META_GAP else 0f
    } else {
        metaBottom
    }
    val naturalFooterTop = if (options.showFooter) {
        naturalDividerTop + SHARE_DIVIDER_GAP
    } else {
        naturalDividerTop
    }
    val footerPaint = sharePaint(21f, palette.muted)
    val naturalHeight = naturalFooterTop +
        (if (options.showFooter) shareLineHeight(footerPaint) else 0f) + 36f

    if (naturalOnly) {
        return naturalPageLayout(
            content = content,
            metaBlocks = metaBlocks,
            metaTop = metaNaturalTop,
            dividerTop = naturalDividerTop,
            footerTop = naturalFooterTop,
            naturalHeight = naturalHeight
        )
    }

    val fit = pageFit(
        format = options.format,
        pageHeight = pageHeight,
        naturalHeight = naturalHeight,
        metaNaturalTop = metaNaturalTop,
        metaHeight = metaHeight,
        naturalDividerTop = naturalDividerTop,
        naturalFooterTop = naturalFooterTop
    )
    return WrapUpPageLayout(
        headerTop = content.headerTop,
        heroTop = content.heroTop,
        statsTop = content.statsTop,
        spotlightsTop = content.spotlightsTop,
        coversTop = content.coversTop,
        rhythmTop = content.rhythmTop,
        titlesTop = content.titlesTop,
        topRatedTop = content.topRatedTop,
        studiosTop = content.studiosTop,
        breakdownsTop = content.breakdownsTop,
        sectionTops = content.sectionTops,
        captionTop = content.captionTop,
        captionLines = content.captionLines,
        metaTop = fit.metaTop,
        metaBlocks = metaBlocks,
        dividerTop = fit.dividerTop,
        footerTop = fit.footerTop,
        pageHeight = fit.pageHeight,
        contentScale = fit.contentScale,
        horizontalOffset = fit.horizontalOffset,
        naturalHeight = naturalHeight,
        cornerRadius = fit.cornerRadius
    )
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
