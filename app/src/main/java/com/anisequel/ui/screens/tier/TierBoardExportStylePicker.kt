package com.anisequel.ui.screens.tier

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anisequel.domain.tier.TierExportBackgroundMode
import com.anisequel.domain.tier.TierExportBackgrounds
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.domain.tier.TierExportTone
import com.anisequel.domain.tier.tierLabelInk
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.rememberStateColor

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
 *
 * The pickers use expressive card and capsule choices rather than plain chips:
 * a theme card carries its own paper, ink and row stripes so choosing a look
 * does not require tapping through all of them to compare, and every control
 * springs its colour and press scale through the shared tokens.
 */

/** The file the export is written as: a rasterised PNG, or the vector document. */
enum class TierExportFormat {
    PNG, SVG
}

/**
 * The format cards, with what each format is for under them.
 *
 * PNG is the picture to post; SVG is the document to keep - text stays text, the
 * file is sharp at any size, and the posters are embedded rather than linked, so
 * it opens whole in a browser or an editor with nothing fetched. Resolution only
 * means something to the raster, which is why the quality picker leaves the
 * sheet when SVG is picked.
 */
@Composable
internal fun TierExportFormatPicker(
    selected: TierExportFormat,
    onSelect: (TierExportFormat) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TierExportFormat.entries.forEach { option ->
            val isSelected = option == selected
            val interaction = remember { MutableInteractionSource() }
            val container = rememberStateColor(
                active = isSelected,
                whenInactive = MaterialTheme.colorScheme.surfaceContainerHigh,
                whenActive = MaterialTheme.colorScheme.secondaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "tier_export_format_bg_${option.name}"
            )
            val content = rememberStateColor(
                active = isSelected,
                whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
                whenActive = MaterialTheme.colorScheme.onSecondaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "tier_export_format_fg_${option.name}"
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .bouncyPress(pressedScale = 0.96f, interactionSource = interaction)
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                    .background(container)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(option) }
                    )
                    .semantics {
                        this.selected = isSelected
                        this.role = Role.RadioButton
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("tier_export_format_${option.name.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (option == TierExportFormat.PNG) {
                        AppVectorIcons.Export
                    } else {
                        AppVectorIcons.TextCode
                    },
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = option.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = content
                    )
                    Text(
                        text = if (option == TierExportFormat.PNG) {
                            "Raster image"
                        } else {
                            "Vector file"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isSelected) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = AppVectorIcons.CheckCircle,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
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
 * these controls only choose. The theme row is horizontally scrollable with a
 * miniature of each paper, because ten visible swatches do not fit a phone
 * column and a wrapped grid would bury the controls below it.
 */
@Composable
internal fun TierExportStylePicker(
    style: TierExportStyleOptions,
    onThemeChange: (TierExportTheme) -> Unit,
    onBackgroundChange: (Long?) -> Unit,
    onRowPresetChange: (TierExportRowPreset) -> Unit,
    onToneChange: (TierExportTone) -> Unit,
    onBackgroundModeChange: (TierExportBackgroundMode) -> Unit,
    onBackgroundStrengthChange: (Float) -> Unit
) {
    val themeSampleRows = remember(style.rowPreset) {
        style.rowPreset.colors.take(3).ifEmpty {
            TierExportRowPreset.CLASSIC.colors.take(3)
        }
    }
    TierExportSubheading(text = "Paper theme")
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TierExportTheme.entries.forEach { option ->
            TierExportThemeCard(
                theme = option,
                selected = option == style.theme,
                sampleRowColors = themeSampleRows,
                onClick = { onThemeChange(option) },
                modifier = Modifier.testTag("tier_export_theme_${option.name.lowercase()}")
            )
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    TierExportSubheading(text = "Custom background")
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

    TierExportSurfacePicker(
        style = style,
        onToneChange = onToneChange,
        onBackgroundModeChange = onBackgroundModeChange,
        onBackgroundStrengthChange = onBackgroundStrengthChange
    )

    Spacer(modifier = Modifier.height(16.dp))
    TierExportSubheading(text = "Tier colours")
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TierExportRowPreset.entries.forEach { option ->
            TierExportRowPresetCard(
                preset = option,
                selected = option == style.rowPreset,
                onClick = { onRowPresetChange(option) },
                modifier = Modifier.testTag("tier_export_rows_${option.name.lowercase()}")
            )
        }
    }
}

@Composable
internal fun TierExportSubheading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * A theme card: the paper, a heading sample and three row stripes in one
 * miniature, with the name and tagline underneath.
 *
 * The miniature deliberately uses the chosen row preset instead of a fixed
 * sample so the theme and the tier colours can be judged together. It does not
 * draw the reader's covers - that is the preview's job below, from the real
 * export plan - so this remains a style choice rather than a sample board.
 */
@Composable
private fun TierExportThemeCard(
    theme: TierExportTheme,
    selected: Boolean,
    sampleRowColors: List<Long>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHigh,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_export_theme_bg_${theme.name}"
    )
    val shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    val palette = theme.palette
    Column(
        modifier = modifier
            .width(158.dp)
            .bouncyPress(pressedScale = 0.96f, interactionSource = interaction)
            .clip(shape)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                this.role = Role.RadioButton
            }
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                .background(tierRowColor(palette.background))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        tierRowColor(palette.headingText).copy(alpha = 0.18f)
                    },
                    shape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
                )
                .padding(9.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Aa",
                        color = tierRowColor(palette.headingText),
                        fontSize = 16.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (selected) {
                        Icon(
                            imageVector = AppVectorIcons.CheckCircle,
                            contentDescription = null,
                            tint = tierRowColor(palette.headingText),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(7.dp))
                sampleRowColors.take(3).forEachIndexed { index, color ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (index == 0) 0.dp else 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 16.dp, height = 8.dp)
                                .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                                .background(tierRowColor(color))
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                                .background(tierRowColor(palette.tileFill))
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = theme.displayName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
        Text(
            text = theme.tagline,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 1.dp, bottom = 2.dp)
        )
    }
}

/**
 * A row-colour preset card: up to five colour bars, a name, and the same
 * selected ring the theme cards use. [TierExportRowPreset.YOURS] still shows a
 * classic sample so the empty identity preset reads as "keep my rows" rather
 * than an empty card.
 */
@Composable
private fun TierExportRowPresetCard(
    preset: TierExportRowPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHigh,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_export_rows_bg_${preset.name}"
    )
    val shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    val colors = preset.colors.take(5).ifEmpty {
        TierExportRowPreset.CLASSIC.colors.take(5)
    }
    Column(
        modifier = modifier
            .width(122.dp)
            .bouncyPress(pressedScale = 0.96f, interactionSource = interaction)
            .clip(shape)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                this.role = Role.RadioButton
            }
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.Transparent
                },
                shape = shape
            )
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            colors.forEach { color ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                        .background(tierRowColor(color))
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = preset.displayName,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
 * wrapping because the swatches do not fit a phone column, and a wrapped
 * grid would read as three rows of decoration.
 */
@Composable
internal fun TierExportBackgroundSwatches(
    themeBackground: Long,
    selected: Long?,
    onSelect: (Long?) -> Unit
) {
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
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
    val interaction = remember { MutableInteractionSource() }
    val ring = if (isSelected) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
    } else {
        Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
    }
    // The 40dp circle inside a 48dp target: the drawing keeps the size it
    // always had, the thumb gets the sheet's 48dp promise, and the spring
    // press is clipped to the target's circle rather than the drawing's.
    Box(
        modifier = modifier
            .size(48.dp)
            .bouncyPress(pressedScale = 0.92f, interactionSource = interaction)
            .clip(CircleShape)
            .semantics {
                selected = isSelected
                contentDescription = label
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            ),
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
                text = "Show heading",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "The name and title count at the top of the image.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = showTitle,
            onCheckedChange = onShowTitleChange,
            modifier = Modifier
                .testTag("tier_export_title_switch")
                .semantics { contentDescription = "Show heading" }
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
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            TierExportChoiceChip(
                label = label(option),
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.testTag(testTag(option))
            )
        }
    }
}

/**
 * A capsule choice with the shared spring feedback and radio semantics.
 *
 * The picker deliberately does not use the app's general `ExpressiveStateChip`
 * here: that component applies its own test tag after the caller's modifier, and
 * the export controls are addressed by their own tags in tests and by the
 * accessibility surface. Keeping the local chip also lets the picker grow
 * without changing a component shared with every filter sheet.
 */
@Composable
internal fun TierExportChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHigh,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_export_choice_bg_$label"
    )
    val content = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
        whenActive = MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_export_choice_fg_$label"
    )
    Box(
        modifier = modifier
            .bouncyPress(pressedScale = 0.95f, interactionSource = interaction)
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .clip(ExpressiveShapes.pill)
            .background(container)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                this.role = Role.RadioButton
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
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
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportQuality.entries.forEach { option ->
            TierExportChoiceChip(
                label = option.label,
                selected = option == selected,
                onClick = { onSelect(option) },
                modifier = Modifier.testTag("tier_export_quality_${option.width}")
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
