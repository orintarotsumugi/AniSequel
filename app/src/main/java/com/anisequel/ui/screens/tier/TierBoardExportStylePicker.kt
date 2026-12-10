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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierExportBackgrounds
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.domain.tier.tierLabelInk
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveStateChip

/**
 * The export sheet's pickers: PNG or SVG, the paper theme and background, the
 * row-colour preset, the heading's size/face/ink/place, and the resolution -
 * every choice the sheet offers, and nothing else. What the choices will
 * look like is the preview's job (`TierExportActualPreview`); these controls
 * only choose.
 *
 * Split out of `TierBoardExportSheet` because the sheet's own job is the
 * layout and the session (request, render, delivery, outcome), and these
 * pickers are a different reason to change: how a choice is offered, against
 * when and where the file is written. The two meet only at
 * `TierExportStyleOptions`, the title options and the format enum.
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
 * preset.
 *
 * The preview of all three lives in the sheet itself
 * (`TierExportActualPreview`), drawn from the same plan the exporters run -
 * these chips only choose, they do not illustrate. The miniature used to sit
 * here between the theme chips and the backgrounds, sampled from three empty
 * tiles per row: it answered "what paper is this" while the reader was
 * trying to judge the paper against their actual covers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TierExportStylePicker(
    style: TierExportStyleOptions,
    onThemeChange: (TierExportTheme) -> Unit,
    onBackgroundChange: (Long?) -> Unit,
    onRowPresetChange: (TierExportRowPreset) -> Unit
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

/**
 * The heading's own controls: whether it shows, how big, in which face, in
 * which ink, and where it sits.
 *
 * There is no sample line under the chips any more: the sheet's preview draws
 * the reader's own name at exactly these settings, in the export's own paper,
 * which is the sample the old surface was approximating with a grey card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TierExportTitlePicker(
    showTitle: Boolean,
    onShowTitleChange: (Boolean) -> Unit,
    size: TierExportTitleSize,
    onSizeChange: (TierExportTitleSize) -> Unit,
    font: TierExportTitleFont,
    onFontChange: (TierExportTitleFont) -> Unit,
    ink: TierExportTitleInk,
    onInkChange: (TierExportTitleInk) -> Unit,
    align: TierExportTitleAlign,
    onAlignChange: (TierExportTitleAlign) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Title",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "The list's name at the top of the image.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = showTitle,
            onCheckedChange = onShowTitleChange,
            modifier = Modifier.testTag("tier_export_title_switch")
        )
    }

    if (!showTitle) return

    TierExportTitleOptionChips(
        heading = "Size",
        options = TierExportTitleSize.entries,
        selected = size,
        label = { it.displayName },
        testTag = { "tier_export_title_size_${it.name}" },
        onSelect = onSizeChange
    )
    TierExportTitleOptionChips(
        heading = "Font",
        options = TierExportTitleFont.entries,
        selected = font,
        label = { it.displayName },
        testTag = { "tier_export_title_font_${it.name}" },
        onSelect = onFontChange
    )
    TierExportTitleOptionChips(
        heading = "Colour",
        options = TierExportTitleInk.entries,
        selected = ink,
        label = { it.displayName },
        testTag = { "tier_export_title_ink_${it.name.lowercase()}" },
        onSelect = onInkChange
    )
    TierExportTitleOptionChips(
        heading = "Position",
        options = TierExportTitleAlign.entries,
        selected = align,
        label = { it.displayName },
        testTag = { "tier_export_title_align_${it.name.lowercase()}" },
        onSelect = onAlignChange
    )
}

/** One labelled chip row of the title picker, so the four rows cannot drift apart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> TierExportTitleOptionChips(
    heading: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    testTag: (T) -> String,
    onSelect: (T) -> Unit
) {
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = heading,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            ExpressiveStateChip(
                label = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.testTag(testTag(option)),
                minTouchTargetHeight = 48.dp
            )
        }
    }
}

/**
 * The export resolutions offered, in the order a phone's screen sizes them.
 *
 * The width is the only dial: the height follows the board's aspect ratio, and
 * the exporter can still lower the scale when the whole bitmap would not fit the
 * heap. Naming the numbers instead of calling them "High"/"Highest" is deliberate
 * - a person choosing 4K is choosing a pixel count, and the caption underneath
 * says the largest file they can actually get.
 */
internal enum class TierExportQuality(val width: Int, val label: String) {
    STANDARD(TIER_EXPORT_WIDTH_STANDARD, "1080p"),
    HIGH(TIER_EXPORT_WIDTH_HIGH, "2K"),
    ULTRA(TIER_EXPORT_WIDTH_ULTRA, "4K")
}

/**
 * The resolution chips, plus the measured output size.
 *
 * The caption is the honest half of the control: the chips say what was asked
 * for, [estimate] says the size the layout implies at the full memory budget.
 * It is a ceiling rather than a promise - the renderer halves its budget when an
 * allocation fails, so a board too tall for the heap comes out smaller than
 * this - which is why the caption says "Up to". It is null for the first frame
 * while the measurement runs, and the caption simply stays out of the way rather
 * than showing a guessed number that then changes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TierExportQualityPicker(
    selected: TierExportQuality,
    onSelect: (TierExportQuality) -> Unit,
    estimate: TierExportSize?
) {
    Text(
        text = "Resolution",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportQuality.entries.forEach { option ->
            ExpressiveStateChip(
                label = option.label,
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.testTag("tier_export_quality_${option.width}"),
                minTouchTargetHeight = 48.dp
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = estimate?.let { "Up to ${it.width} x ${it.height} px PNG" }
            ?: "Measuring the board...",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
