package com.anisequel.ui.screens.profile

import android.graphics.Bitmap
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Draws the editable content sections in the reader's chosen order.
 *
 * Split out of `WrapUpExportRenderer.kt` so the renderer stays focused on
 * drawing primitives; each section's visibility and content guard lives in its
 * own small helper, which keeps section dispatch and the per-section checks
 * from piling into one method.
 */

internal fun DrawScope.drawShareSection(
    section: WrapUpExportSection,
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette,
    covers: Map<String, Bitmap>
) {
    when (section) {
        WrapUpExportSection.STATS -> drawShareStatsSection(card, options, top, palette)
        WrapUpExportSection.SPOTLIGHTS -> drawShareSpotlightsSection(card, options, top, palette)
        WrapUpExportSection.COVERS -> drawShareCoversSection(card, options, top, palette, covers)
        WrapUpExportSection.RHYTHM -> drawShareRhythmSection(card, options, top, palette)
        WrapUpExportSection.TITLES -> drawShareTitlesSection(card, options, top, palette, covers)
        WrapUpExportSection.TOP_RATED -> drawShareTopRatedSection(card, options, top, palette, covers)
        WrapUpExportSection.STUDIOS -> drawShareStudiosSection(card, options, top, palette)
        WrapUpExportSection.BREAKDOWNS -> drawShareBreakdownsSection(card, options, top, palette)
        WrapUpExportSection.HIGHLIGHTS -> Unit
    }
}

private fun DrawScope.drawShareStatsSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette
) {
    if (options.showStats && card.stats.isNotEmpty()) drawShareStats(card, top, palette)
}

private fun DrawScope.drawShareSpotlightsSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette
) {
    if (options.showSpotlights && card.spotlights.isNotEmpty()) {
        drawShareSpotlights(card, top, palette)
    }
}

private fun DrawScope.drawShareCoversSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette,
    covers: Map<String, Bitmap>
) {
    if (options.showCovers && card.covers.isNotEmpty()) {
        drawShareCovers(card, top, palette, covers)
    }
}

private fun DrawScope.drawShareRhythmSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette
) {
    if (options.showRhythm && card.rhythm.isNotEmpty()) {
        drawShareRhythm(card, top, palette)
    }
}

private fun DrawScope.drawShareTitlesSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette,
    covers: Map<String, Bitmap>
) {
    if (options.showTitles &&
        !card.topTitlesHeading.isNullOrBlank() &&
        card.topTitles.isNotEmpty()
    ) {
        drawShareTitles(card, options, top, palette, covers)
    }
}

private fun DrawScope.drawShareTopRatedSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette,
    covers: Map<String, Bitmap>
) {
    if (options.showTopRated && card.topRated.isNotEmpty()) {
        drawShareTopRated(card, options, top, palette, covers)
    }
}

private fun DrawScope.drawShareStudiosSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette
) {
    if (options.showStudios && (card.studios.isNotEmpty() || card.tags.isNotEmpty())) {
        drawShareStudios(card, top, palette)
    }
}

private fun DrawScope.drawShareBreakdownsSection(
    card: WrapUpShareCard,
    options: WrapUpExportOptions,
    top: Float,
    palette: WrapUpExportPalette
) {
    val hasBreakdowns = card.genres.isNotEmpty() ||
        card.formats.isNotEmpty() ||
        card.statuses.isNotEmpty()
    if (options.showBreakdowns && hasBreakdowns) {
        drawShareBreakdowns(card, top, palette)
    }
}
