package com.anisequel.ui.screens.tier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TierExportBackgrounds
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.domain.tier.tierLabelInk
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveStateChip

/**
 * The export sheet's format and dress pickers: PNG or SVG, the paper theme and
 * background, and the row-colour preset, with the preview card sampled from the
 * palette the exporters will draw with.
 *
 * Split out of `TierBoardExportSheet` because the sheet's own job is the session
 * (request, render, delivery, outcome) and these pickers are a different reason
 * to change: how a dress is chosen and shown, against when and where the file
 * is written. The two meet only at `TierExportStyleOptions` and the format enum.
 */

/** The file the export is written as: a rasterised PNG, or the vector document. */
enum class TierExportFormat {
    PNG, SVG
}

/**
 * The format chips, with what each format is for under them.
 *
 * PNG is the picture to post; SVG is the document to keep - text stays text, the
 * file is sharp at any size, and the posters are embedded rather than linked, so
 * it opens whole in a browser or an editor with nothing fetched. Resolution only
 * means something to the raster, which is why the quality picker leaves the
 * sheet when SVG is picked.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TierExportFormatPicker(
    selected: TierExportFormat,
    onSelect: (TierExportFormat) -> Unit
) {
    Text(
        text = "Format",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportFormat.entries.forEach { option ->
            ExpressiveStateChip(
                label = option.name,
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.testTag("tier_export_format_${option.name.lowercase()}"),
                minTouchTargetHeight = 48.dp
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = if (selected == TierExportFormat.PNG) {
            "A PNG image for sharing anywhere." 
        } else {
            "A vector file with the posters embedded. Sharp at any size; opens in browsers and editors."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * The dress controls: paper theme, a chosen background colour, and a row-colour
 * preset, each with the preview card as the honest half of the choice.
 *
 * The preview is drawn from the same resolved palette and dressed tiers the
 * exporters use - sample heading in the paper's heading ink, the first rows in
 * their effective colours with the ink [tierLabelInk] would pick - so what is
 * sampled here is what is rendered, not a second opinion of it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TierExportStylePicker(
    style: TierExportStyleOptions,
    onThemeChange: (TierExportTheme) -> Unit,
    onBackgroundChange: (Long?) -> Unit,
    onRowPresetChange: (TierExportRowPreset) -> Unit,
    sampleTitle: String,
    tiers: List<TierDefinition>
) {
    Text(
        text = "Style",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "The export's paper and row colours. The board itself is untouched.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(10.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportTheme.entries.forEach { option ->
            ExpressiveStateChip(
                label = option.displayName,
                selected = option == style.theme,
                onClick = { onThemeChange(option) },
                modifier = Modifier.testTag("tier_export_theme_${option.name.lowercase()}"),
                minTouchTargetHeight = 48.dp
            )
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    TierExportStylePreview(style = style, sampleTitle = sampleTitle, tiers = tiers)

    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "Background",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    TierExportBackgroundSwatches(
        themeBackground = style.theme.palette.background,
        selected = style.backgroundArgb,
        onSelect = onBackgroundChange
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = if (style.backgroundArgb == null) {
            "The theme's own paper."
        } else {
            "Picked colour - the inks adapt to it."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(modifier = Modifier.height(14.dp))
    Text(
        text = "Tier colours",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportRowPreset.entries.forEach { option ->
            ExpressiveStateChip(
                label = option.displayName,
                selected = option == style.rowPreset,
                onClick = { onRowPresetChange(option) },
                modifier = Modifier.testTag("tier_export_rows_${option.name.lowercase()}"),
                minTouchTargetHeight = 48.dp
            )
        }
    }
}

/** A few rows of the dressed board, on the chosen paper - the style's sample. */
@Composable
internal fun TierExportStylePreview(
    style: TierExportStyleOptions,
    sampleTitle: String,
    tiers: List<TierDefinition>
) {
    val palette = style.palette
    val paper = tierRowColor(palette.background)
    val tileFill = tierRowColor(palette.tileFill)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = paper,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                MaterialTheme.shapes.medium
            )
            .testTag("tier_export_style_preview")
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = sampleTitle.ifBlank { "Your tier list" },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = tierRowColor(palette.headingText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            style.effectiveTiers(tiers).take(3).forEachIndexed { index, tier ->
                if (index > 0) Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .background(tierRowColor(tier.colorArgb))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = tier.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tierRowColor(tierLabelInk(tier.colorArgb)),
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(width = 18.dp, height = 27.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(tileFill)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                }
            }
        }
    }
}

/**
 * The chosen-paper swatches, plus the theme's own paper as the first circle.
 *
 * The selected circle carries a check in the ink that paper needs, and a ring in
 * the app's primary; the unselected ones are bare colour. Each circle is a
 * 40dp drawing inside a 48dp touch target carrying the radio role and its
 * selected state - a bare clickable circle
 * gave a screen reader nothing to hold and a thumb less than the 48dp every
 * other chip in this sheet promises. The row scrolls sideways rather than
 * wrapping because eleven circles do not fit a phone column, and a wrapped
 * grid would read as three rows of decoration.
 */
@Composable
internal fun TierExportBackgroundSwatches(
    themeBackground: Long,
    selected: Long?,
    onSelect: (Long?) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TierExportSwatch(
            argb = themeBackground,
            isSelected = selected == null,
            onClick = { onSelect(null) },
            modifier = Modifier.testTag("tier_export_background_auto"),
            label = "Theme paper"
        )
        TierExportBackgrounds.forEachIndexed { index, argb ->
            TierExportSwatch(
                argb = argb,
                isSelected = selected == argb,
                onClick = { onSelect(argb) },
                modifier = Modifier.testTag("tier_export_background_$index"),
                label = "Background colour ${index + 1}"
            )
        }
    }
}

@Composable
internal fun TierExportSwatch(
    argb: Long,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Background colour"
) {
    val ring = if (isSelected) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    } else {
        Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
    }
    // The 40dp circle inside a 48dp target: the drawing keeps the size it
    // always had, the thumb gets the sheet's 48dp promise, and the ripple is
    // clipped to the target's circle rather than the drawing's.
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics {
                selected = isSelected
                contentDescription = label
            }
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .then(ring)
                .background(tierRowColor(argb)),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = AppVectorIcons.CheckCircle,
                    contentDescription = null,
                    tint = tierRowColor(tierLabelInk(argb)),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
