package com.anisequel.ui.screens.tier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierCaptionAlign
import com.anisequel.domain.tier.TierItemBox
import com.anisequel.domain.tier.TierPosterFit
import com.anisequel.domain.tier.tierCaption
import com.anisequel.domain.tier.tierLabelInk
import com.anisequel.domain.tier.tierTileCornerRadius
import com.anisequel.ui.components.cards.PosterImage
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The export sheet's preview: the board the exporters will draw, at miniature
 * size, from the same [planTierExport] the render runs.
 *
 * ## Why the plan and not a sample
 *
 * The sheet used to preview the *style* - a heading and three grey rectangles
 * per row - which answered "what paper is this?" and nothing else. It could
 * not show whether a row preset's colours fought the covers, whether the
 * heading at Large ran past the margin, or how many posters a tier actually
 * held, because none of the board was in it. This draws the plan itself: the
 * real rows at their real positions, each row's label and count in the ink
 * [tierLabelInk] picks for it, and the reader's own covers (capped per row,
 * with an overflow tile for the rest) in the tiles the layout reserved. What
 * is sampled here is what is rendered - the geometry, the dressed tiers, the
 * resolved palette and the heading options all arrive through the one plan
 * both exporters share.
 *
 * Two deliberate omissions, both invisible at this size rather than lied
 * about: score badges (10pt on a 72-unit tile is a few units here) and the
 * on-cover scrim's exact gradient stop. A tall board scales to the preview's
 * height cap with its proportions intact instead of scrolling the sheet for
 * a thousand units - the export is still the full board.
 */

/** How far above the layout size a preview tile is decoded - it is drawn once. */
private const val PREVIEW_TILES_PER_ROW = 5

/** The gutter the plan lays rows out with (`planTierExport`'s labelGutter). */
private const val PREVIEW_LABEL_GUTTER = 84f

/** The tallest the miniature may grow, in dp, before it scales down instead. */
private val PREVIEW_MAX_HEIGHT = 340.dp

/** The taller cap used when the reader taps to enlarge the preview. */
internal val TIER_EXPORT_PREVIEW_HEIGHT_COLLAPSED = PREVIEW_MAX_HEIGHT
internal val TIER_EXPORT_PREVIEW_HEIGHT_EXPANDED = 640.dp

@Composable
internal fun TierExportActualPreview(
    plan: TierExportPlan,
    candidates: List<TierCandidate>,
    titleOptions: TierExportTitleOptions,
    modifier: Modifier = Modifier,
    maxHeight: Dp = PREVIEW_MAX_HEIGHT
) {
    val layout = plan.layout
    val palette = plan.palette
    // BoxWithConstraintsScope also exposes a `maxHeight`; capture the caller's
    // cap before entering the scope so the scaling reads the intended value.
    val heightCap = maxHeight
    val candidateById = remember(candidates) { candidates.associateBy { it.mediaId } }
    val knownTierIds = remember(plan.tiers) { plan.tiers.mapTo(HashSet()) { it.id } }
    // Group tiles by the row they were laid into once, rather than scanning every
    // item for every row on each preview recomposition.
    val itemsByTier = remember(layout) {
        val grouped = if (layout.items.all { it.tierId.isNotEmpty() }) {
            layout.items.groupBy { it.tierId }
        } else {
            layout.rows.associate { row ->
                row.tierId to layout.items.filter { it.y >= row.y && it.bottom <= row.bottom }
            }
        }
        grouped.mapValues { (_, items) -> items.sortedBy { it.x } }
    }

    val frameShape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(frameShape)
            .background(tierRowColor(palette.background))
            .padding(10.dp)
            .testTag("tier_export_preview")
    ) {
        // One uniform scale for the whole board (never a squash): the width
        // decides, unless the board is so tall that the miniature would
        // swallow the sheet, in which case the height cap decides instead.
        val unit = minOf(
            maxWidth.value / layout.width,
            heightCap.value / layout.height
        )
        val boardWidth = (layout.width * unit).dp
        val boardHeight = (layout.height * unit).dp
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(width = boardWidth, height = boardHeight)
                .shadow(
                    elevation = 6.dp,
                    shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
                    clip = false
                )
                .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
                    RoundedCornerShape(ExpressiveShapes.SmallCorner)
                )
                .background(tierRowColor(palette.background))
        ) {
            if (titleOptions.showTitle) {
                TierExportPreviewHeading(
                    title = layout.title,
                    subtitle = layout.subtitle,
                    titleOptions = titleOptions,
                    headingColor = tierRowColor(palette.headingText),
                    subheadingColor = tierRowColor(palette.subheadingText),
                    unit = unit,
                    totalWidth = boardWidth
                )
            }

            layout.rows.forEach { row ->
                if (row.tierId !in knownTierIds) return@forEach
                // The layout's own tally counts what the image holds; an older
                // hand-built plan falls back to the grouped tiles.
                val rowItems = itemsByTier[row.tierId].orEmpty()
                val rowCount = layout.memberCounts[row.tierId] ?: rowItems.size
                Box(
                    modifier = Modifier
                        .offset(x = (row.x * unit).dp, y = (row.y * unit).dp)
                        .size(width = (row.width * unit).dp, height = (row.height * unit).dp)
                        .clip(RoundedCornerShape((10f * unit).dp))
                        .background(tierRowColor(row.colorArgb).copy(alpha = 0.92f))
                ) {
                    // Label and count, centred in the gutter in the ink the
                    // row's own colour needs - the pair both exporters draw.
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width((PREVIEW_LABEL_GUTTER * unit).dp)
                            .padding(horizontal = (2f * unit).dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = row.label,
                                fontSize = (20f * unit).sp,
                                lineHeight = (20f * unit).sp,
                                fontWeight = FontWeight.Bold,
                                color = tierRowColor(tierLabelInk(row.colorArgb)),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            if (plan.showRowCounts && rowCount > 0) {
                                Text(
                                    text = rowCount.toString(),
                                    fontSize = (11f * unit).sp,
                                    lineHeight = (11f * unit).sp,
                                    color = tierRowColor(tierLabelInk(row.colorArgb)),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                rowItems.take(PREVIEW_TILES_PER_ROW).forEach { item ->
                    TierExportPreviewTile(
                        item = item,
                        candidate = candidateById[item.mediaId],
                        plan = plan,
                        unit = unit
                    )
                }
                if (rowItems.size > PREVIEW_TILES_PER_ROW) {
                    TierExportPreviewOverflow(
                        after = rowItems[PREVIEW_TILES_PER_ROW - 1],
                        hidden = rowCount.coerceAtLeast(rowItems.size) - PREVIEW_TILES_PER_ROW,
                        plan = plan,
                        unit = unit
                    )
                }
            }
        }
    }
}

/** The heading at miniature size: the chosen name, face, size, ink and place. */
@Composable
private fun TierExportPreviewHeading(
    title: String,
    subtitle: String?,
    titleOptions: TierExportTitleOptions,
    headingColor: Color,
    subheadingColor: Color,
    unit: Float,
    totalWidth: androidx.compose.ui.unit.Dp
) {
    val scale = titleOptions.size.scale
    val family = titleOptions.font.previewFamily()
    // Condensed has no Compose generic family, so the miniature narrows the
    // text instead of pretending the face is the regular one.
    val condensed = Modifier.graphicsLayer { scaleX = if (titleOptions.font == TierExportTitleFont.CONDENSED) 0.82f else 1f }
    Column(
        modifier = Modifier
            .offset(
                x = if (titleOptions.align == TierExportTitleAlign.CENTER) 0.dp else (24f * unit).dp,
                y = (22f * unit).dp
            )
            .then(
                if (titleOptions.align == TierExportTitleAlign.CENTER) {
                    Modifier.width(totalWidth)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = if (titleOptions.align == TierExportTitleAlign.CENTER) (24f * unit).dp else 0.dp),
        horizontalAlignment = if (titleOptions.align == TierExportTitleAlign.CENTER) {
            Alignment.CenterHorizontally
        } else {
            Alignment.Start
        }
    ) {
        Text(
            text = title.ifBlank { "Your tier list" },
            fontFamily = family,
            fontWeight = if (titleOptions.font == TierExportTitleFont.BLACK) {
                FontWeight.Black
            } else {
                FontWeight.Bold
            },
            fontSize = (26f * scale * unit).sp,
            lineHeight = (26f * scale * unit).sp,
            color = headingColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = condensed
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                fontFamily = family,
                fontSize = (14f * scale * unit).sp,
                lineHeight = (14f * scale * unit).sp,
                color = subheadingColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .offset(y = (6f * scale * unit).dp)
                    .then(condensed)
            )
        }
    }
}

/** One poster tile at its laid-out place, with the caption the board settings ask for. */
@Composable
private fun TierExportPreviewTile(
    item: TierItemBox,
    candidate: TierCandidate?,
    plan: TierExportPlan,
    unit: Float
) {
    val tileWidth = (item.width * unit).dp
    val corner = (tierTileCornerRadius(item.width, plan.tileCorners) * unit).dp
    val captionAlign = if (plan.captionAlign == TierCaptionAlign.START) {
        TextAlign.Start
    } else {
        TextAlign.Center
    }
    Column(
        modifier = Modifier
            .offset(x = (item.x * unit).dp, y = (item.y * unit).dp)
            .width(tileWidth)
    ) {
        Box(
            modifier = Modifier
                .size(width = tileWidth, height = (item.posterHeight * unit).dp)
                .clip(RoundedCornerShape(corner))
                .background(tierRowColor(plan.palette.tileFill))
        ) {
            val url = candidate?.coverUrl
            if (!url.isNullOrBlank()) {
                PosterImage(
                    url = url,
                    contentDescription = null,
                    contentScale = if (plan.posterFit == TierPosterFit.FIT) {
                        ContentScale.Fit
                    } else {
                        ContentScale.Crop
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (plan.showOnCover && candidate != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((28f * unit).dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.77f), Color.Transparent)
                            )
                        )
                )
                Text(
                    text = tierCaption(candidate.title, plan.titleLength),
                    fontSize = (11f * unit).sp,
                    lineHeight = (11f * unit).sp,
                    color = tierRowColor(0xFFFFFFFF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = captionAlign,
                    modifier = Modifier
                        .align(
                            if (plan.captionAlign == TierCaptionAlign.START) {
                                Alignment.TopStart
                            } else {
                                Alignment.TopCenter
                            }
                        )
                        .padding(horizontal = (3f * unit).dp, vertical = (4f * unit).dp)
                )
            }
        }
        if (plan.showUnderCover && candidate != null) {
            Text(
                text = tierCaption(candidate.title, plan.titleLength),
                fontSize = (11f * unit).sp,
                lineHeight = (11f * unit).sp,
                color = tierRowColor(plan.palette.captionText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = captionAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = (3f * unit).dp)
            )
        }
    }
}

/** The tile standing in for the rest of a row the miniature does not draw. */
@Composable
private fun TierExportPreviewOverflow(
    after: TierItemBox,
    hidden: Int,
    plan: TierExportPlan,
    unit: Float
) {
    Box(
        modifier = Modifier
            .offset(
                x = ((after.right + 8f) * unit).dp,
                y = (after.y * unit).dp
            )
            .size(
                width = (after.width * unit).dp,
                height = (after.posterHeight * unit).dp
            )
            .clip(RoundedCornerShape((tierTileCornerRadius(after.width, plan.tileCorners) * unit).dp))
            .background(tierRowColor(plan.palette.tileFill)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "+$hidden",
            fontSize = (16f * unit).sp,
            lineHeight = (16f * unit).sp,
            fontWeight = FontWeight.Bold,
            color = tierRowColor(plan.palette.captionText),
            maxLines = 1
        )
    }
}

/**
 * The face a heading font draws with in the miniature.
 *
 * Compose's generic families are the honest subset of the exporter's: Black
 * is the sans face at black weight, Condensed is the sans face narrowed by
 * the caller (see the heading), and Hand is the cursive generic.
 */
private fun TierExportTitleFont.previewFamily(): FontFamily = when (this) {
    TierExportTitleFont.SANS,
    TierExportTitleFont.BLACK,
    TierExportTitleFont.CONDENSED -> FontFamily.SansSerif
    TierExportTitleFont.SERIF -> FontFamily.Serif
    TierExportTitleFont.MONO -> FontFamily.Monospace
    TierExportTitleFont.CURSIVE -> FontFamily.Cursive
}
