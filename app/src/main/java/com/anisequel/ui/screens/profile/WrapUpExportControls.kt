/*
 * The Wrap-Up export sheet's appearance controls: template, format, tone,
 * background, dim, caption and which content sections are drawn into the PNG.
 *
 * The four-panel studio layout (template, size, tone, background, dim slider
 * and caption field) is adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. Upstream references:
 * presentation/share/studio/StudioPanels.kt and ShareStudioScreen.kt. AniSequel
 * keeps its section-card layout and its offline bitmap renderer, so the
 * artwork-blur background is replaced by the template motif background and the
 * caption lives beside the section toggles instead of in a separate panel. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ExportSectionCard
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.rememberBoundSliderState
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The export sheet's appearance controls: template, format, tone, background,
 * dim, caption and which content sections are drawn into the PNG.
 *
 * Split from the sheet for the same reason the TierBoard pickers are: choosing
 * a look is a different job from rendering, delivering and dismissing the file.
 * The miniature swatches use the exact palette colours the renderer consumes,
 * so a template cannot look one way in the picker and another in the bitmap.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WrapUpExportControls(
    options: WrapUpExportOptions,
    onOptionsChange: (WrapUpExportOptions) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("wrapup_export_controls"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WrapUpExportSectionCard(
            icon = AppVectorIcons.SectionAppearance,
            title = "Background template",
            supporting = "Pick the colours and motifs behind the card."
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WrapUpExportTemplate.entries.forEach { template ->
                    WrapUpTemplateCard(
                        template = template,
                        tone = options.tone,
                        accent = options.accent,
                        selected = template == options.template,
                        onClick = { onOptionsChange(options.copy(template = template)) }
                    )
                }
            }
            Text(
                text = options.template.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Accent palette",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            ExpressiveSegmentedBar(
                options = WrapUpExportAccent.entries.map { it.label },
                selectedIndex = options.accent.ordinal,
                onSelect = { index ->
                    onOptionsChange(
                        options.withAccent(WrapUpExportAccent.entries[index])
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapup_accent_bar")
            )
            Text(
                text = options.accent.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Custom colours",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Optional hex overrides (for example #FF7A59). Leave blank to keep the template colours.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            WrapUpColorField(
                label = "Background hex",
                value = options.customBackground,
                tag = "wrapup_custom_background_field",
                onChange = { onOptionsChange(options.withCustomBackground(it)) }
            )
            WrapUpColorField(
                label = "Accent hex",
                value = options.customAccent,
                tag = "wrapup_custom_accent_field",
                onChange = { onOptionsChange(options.withCustomAccent(it)) }
            )
            WrapUpColorField(
                label = "Text hex",
                value = options.customText,
                tag = "wrapup_custom_text_field",
                onChange = { onOptionsChange(options.withCustomText(it)) }
            )
        }

        WrapUpExportSectionCard(
            icon = AppVectorIcons.Export,
            title = "Format",
            supporting = "Standard hugs its content; fixed frames fit every section."
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WrapUpExportFormat.entries.forEach { format ->
                    WrapUpFormatTile(
                        format = format,
                        selected = format == options.format,
                        onClick = { onOptionsChange(options.withFormat(format)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = options.format.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Output resolution",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            ExpressiveSegmentedBar(
                options = WrapUpExportResolution.entries.map { it.label },
                selectedIndex = options.resolution.ordinal,
                onSelect = { index ->
                    onOptionsChange(
                        options.withResolution(WrapUpExportResolution.entries[index])
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapup_resolution_bar")
            )
            Text(
                text = "${options.resolution.description} Save and Share export " +
                    "${options.outputPixelLabel}; the live preview stays 1080p.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        WrapUpExportSectionCard(
            icon = AppVectorIcons.SectionBackground,
            title = "Tone and background",
            supporting = "Switch the polarity and what fills the page behind the card."
        ) {
            ExpressiveSegmentedBar(
                options = WrapUpExportTone.entries.map { it.label },
                selectedIndex = options.tone.ordinal,
                onSelect = { index ->
                    onOptionsChange(options.withTone(WrapUpExportTone.entries[index]))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapup_tone_bar")
            )
            Text(
                text = options.tone.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WrapUpExportBackground.entries.forEach { background ->
                    WrapUpBackgroundTile(
                        background = background,
                        palette = options.palette,
                        selected = background == options.background,
                        onClick = { onOptionsChange(options.withBackground(background)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = options.background.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            WrapUpDimSlider(
                options = options,
                onOptionsChange = onOptionsChange
            )
        }

        WrapUpExportSectionCard(
            icon = AppVectorIcons.EditEntry,
            title = "Caption",
            supporting = "Optional text drawn on the card and attached when sharing."
        ) {
            OutlinedTextField(
                value = options.caption,
                onValueChange = { onOptionsChange(options.withCaption(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapup_caption_field"),
                singleLine = true,
                label = { Text("Caption") },
                placeholder = { Text("Add a short caption…") },
                trailingIcon = {
                    Text(
                        text = "${options.caption.length}/${options.captionLimit}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("wrapup_caption_counter")
                    )
                }
            )
        }

        WrapUpExportSectionCard(
            icon = AppVectorIcons.CheckCircle,
            title = "Sections to include",
            supporting = "Turn off what you do not want; the remaining sections close the gap."
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapup_export_toggles"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WrapUpExportSection.entries.forEach { section ->
                    val enabled = options.isSectionEnabled(section)
                    WrapUpSectionChip(
                        label = section.label,
                        enabled = enabled,
                        tag = "wrapup_toggle_${section.testKey}",
                        onToggle = { checked ->
                            onOptionsChange(options.withSection(section, checked))
                        }
                    )
                }
                WrapUpSectionChip(
                    label = "Header",
                    enabled = options.showHeader,
                    tag = "wrapup_toggle_header",
                    onToggle = { onOptionsChange(options.withHeader(it)) }
                )
                WrapUpSectionChip(
                    label = "Hero total",
                    enabled = options.showHero,
                    tag = "wrapup_toggle_hero",
                    onToggle = { onOptionsChange(options.withHero(it)) }
                )
                WrapUpSectionChip(
                    label = "Footer",
                    enabled = options.showFooter,
                    tag = "wrapup_toggle_footer",
                    onToggle = { onOptionsChange(options.withFooter(it)) }
                )
                WrapUpSectionChip(
                    label = "Top titles covers",
                    enabled = options.showTitleCovers,
                    tag = "wrapup_toggle_title_covers",
                    onToggle = { onOptionsChange(options.withTitleCovers(it)) }
                )
                WrapUpSectionChip(
                    label = "Top rated covers",
                    enabled = options.showTopRatedCovers,
                    tag = "wrapup_toggle_top_rated_covers",
                    onToggle = { onOptionsChange(options.withTopRatedCovers(it)) }
                )
            }
        }

        WrapUpExportSectionCard(
            icon = AppVectorIcons.SectionAppearance,
            title = "Section order",
            supporting = "Move sections up or down; hidden sections are skipped and the rest close the gap."
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapup_section_order"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val order = options.orderedSections
                order.forEachIndexed { index, section ->
                    WrapUpOrderRow(
                        label = section.label,
                        enabled = options.isSectionEnabled(section),
                        canMoveUp = index > 0,
                        canMoveDown = index < order.lastIndex,
                        tag = "wrapup_order_${section.testKey}",
                        onMoveUp = { onOptionsChange(options.moveSection(section, -1)) },
                        onMoveDown = { onOptionsChange(options.moveSection(section, 1)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WrapUpDimSlider(
    options: WrapUpExportOptions,
    onOptionsChange: (WrapUpExportOptions) -> Unit
) {
    val slider = rememberBoundSliderState(value = options.dim)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (options.dimAllowed) 1f else 0.38f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dim",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${(options.dim * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("wrapup_dim_value")
            )
        }
        Slider(
            state = slider,
            onValueChange = { onOptionsChange(options.withDim(it)) },
            enabled = options.dimAllowed,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("wrapup_dim_slider")
        )
        if (!options.dimAllowed) {
            Text(
                text = "Dim applies to Motif and Gradient backgrounds.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WrapUpExportSectionCard(
    icon: ImageVector,
    title: String,
    supporting: String,
    content: @Composable ColumnScope.() -> Unit
) {
    ExportSectionCard(
        icon = icon,
        title = title,
        supporting = supporting,
        contentPadding = 14.dp,
        contentSpacing = 10.dp,
        content = content
    )
}

@Composable
private fun WrapUpTemplateCard(
    template: WrapUpExportTemplate,
    tone: WrapUpExportTone,
    accent: WrapUpExportAccent,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = template.paletteFor(tone, accent)
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHighest,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "wrapup_template_bg_${template.name}"
    )
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scale = animateFloatAsState(
        targetValue = if (selected) 1f else 0.97f,
        animationSpec = ExpressiveMotion.SelectionScale,
        label = "wrapup_template_scale_${template.name}"
    )
    Column(
        modifier = Modifier
            .width(88.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(ExpressiveShapes.large)
            .background(container)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = ExpressiveShapes.large
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(7.dp)
            .testTag("wrapup_template_${template.name.lowercase(Locale.ROOT)}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(ExpressiveShapes.medium)
                .background(
                    Brush.verticalGradient(
                        listOf(palette.backgroundTop, palette.backgroundBottom)
                    )
                )
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(20.dp)
                    .clip(ExpressiveShapes.full)
                    .background(palette.accent.copy(alpha = 0.65f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
                    .size(14.dp)
                    .clip(ExpressiveShapes.full)
                    .background(palette.accentWarm.copy(alpha = 0.55f))
            )
            if (selected) {
                Icon(
                    imageVector = AppVectorIcons.CheckCircle,
                    contentDescription = null,
                    tint = palette.onSurface,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(18.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = template.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class FormatSilhouette(
    val width: Dp,
    val height: Dp,
    val shape: RoundedCornerShape
)

private fun formatSilhouette(format: WrapUpExportFormat): FormatSilhouette = when (format) {
    WrapUpExportFormat.STANDARD -> FormatSilhouette(
        width = 22.dp,
        height = 28.dp,
        shape = ExpressiveShapes.small
    )

    WrapUpExportFormat.SQUARE -> FormatSilhouette(
        width = 28.dp,
        height = 28.dp,
        shape = ExpressiveShapes.extraSmall
    )

    WrapUpExportFormat.PORTRAIT -> FormatSilhouette(
        width = 25.dp,
        height = 31.dp,
        shape = ExpressiveShapes.extraSmall
    )

    WrapUpExportFormat.STORY -> FormatSilhouette(
        width = 19.dp,
        height = 34.dp,
        shape = ExpressiveShapes.extraSmall
    )
}

@Composable
private fun formatTileContentColor(selected: Boolean): Color = if (selected) {
    MaterialTheme.colorScheme.onSecondaryContainer
} else {
    MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun formatTileBorderColor(selected: Boolean): Color = if (selected) {
    MaterialTheme.colorScheme.primary
} else {
    MaterialTheme.colorScheme.outlineVariant
}

private fun formatTileBorderWidth(selected: Boolean): Dp = if (selected) 2.dp else 1.dp

private fun formatTileFontWeight(selected: Boolean): FontWeight =
    if (selected) FontWeight.Bold else FontWeight.Medium

@Composable
private fun formatSilhouetteFill(selected: Boolean): Color = if (selected) {
    MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
} else {
    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
}

@Composable
private fun formatSilhouetteOutline(selected: Boolean): Color = if (selected) {
    MaterialTheme.colorScheme.primary
} else {
    MaterialTheme.colorScheme.outline
}

@Composable
private fun WrapUpFormatSilhouette(
    format: WrapUpExportFormat,
    selected: Boolean
) {
    val silhouette = formatSilhouette(format)
    val base = Modifier
        .size(width = silhouette.width, height = silhouette.height)
        .clip(silhouette.shape)
        .background(formatSilhouetteFill(selected))
    val modifier = if (format == WrapUpExportFormat.STANDARD) {
        base.border(1.5.dp, formatSilhouetteOutline(selected), silhouette.shape)
    } else {
        base
    }
    Box(modifier = modifier)
}

@Composable
private fun WrapUpFormatTile(
    format: WrapUpExportFormat,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHighest,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "wrapup_format_bg_${format.name}"
    )
    val scale = animateFloatAsState(
        targetValue = if (selected) 1f else 0.97f,
        animationSpec = ExpressiveMotion.SelectionScale,
        label = "wrapup_format_scale_${format.name}"
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(ExpressiveShapes.large)
            .background(container)
            .border(
                width = formatTileBorderWidth(selected),
                color = formatTileBorderColor(selected),
                shape = ExpressiveShapes.large
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag("wrapup_format_${format.name.lowercase(Locale.ROOT)}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.height(36.dp),
            contentAlignment = Alignment.Center
        ) {
            WrapUpFormatSilhouette(format = format, selected = selected)
        }
        Text(
            text = format.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = formatTileFontWeight(selected),
            color = formatTileContentColor(selected),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WrapUpBackgroundTile(
    background: WrapUpExportBackground,
    palette: WrapUpExportPalette,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHighest,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "wrapup_background_bg_${background.name}"
    )
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scale = animateFloatAsState(
        targetValue = if (selected) 1f else 0.97f,
        animationSpec = ExpressiveMotion.SelectionScale,
        label = "wrapup_background_scale_${background.name}"
    )
    val shape = ExpressiveShapes.medium
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(ExpressiveShapes.large)
            .background(container)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = ExpressiveShapes.large
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag("wrapup_background_${background.name.lowercase(Locale.ROOT)}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val swatchModifier = Modifier
            .size(width = 44.dp, height = 32.dp)
            .clip(shape)
        when (background) {
            WrapUpExportBackground.MOTIF -> Box(
                modifier = swatchModifier.background(
                    Brush.verticalGradient(
                        listOf(palette.backgroundTop, palette.backgroundBottom)
                    )
                )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(12.dp)
                        .clip(ExpressiveShapes.full)
                        .background(palette.accent.copy(alpha = 0.7f))
                )
            }

            WrapUpExportBackground.GRADIENT -> Box(
                modifier = swatchModifier.background(
                    Brush.verticalGradient(
                        listOf(palette.accent, palette.backgroundBottom)
                    )
                )
            )

            WrapUpExportBackground.SOLID -> Box(
                modifier = swatchModifier
                    .background(palette.backgroundBottom)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            )

            WrapUpExportBackground.CLEAR -> Box(
                modifier = swatchModifier.border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = shape
                )
            ) {
                // A diagonal slash marks "no fill" without relying on a dashed
                // stroke, which Compose's Box border cannot express.
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(36.dp)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
        }
        Text(
            text = background.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WrapUpSectionChip(
    label: String,
    enabled: Boolean,
    tag: String,
    onToggle: (Boolean) -> Unit
) {
    val container = rememberStateColor(
        active = enabled,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHighest,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "wrapup_section_bg_$tag"
    )
    val content = if (enabled) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val scale = animateFloatAsState(
        targetValue = if (enabled) 1f else 0.97f,
        animationSpec = ExpressiveMotion.SelectionScale,
        label = "wrapup_section_scale_$tag"
    )
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(ExpressiveShapes.pill)
            .background(container)
            .border(
                width = 1.dp,
                color = if (enabled) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = ExpressiveShapes.pill
            )
            .toggleable(
                value = enabled,
                role = Role.Switch,
                onValueChange = onToggle
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(ExpressiveShapes.full)
                .background(
                    if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (enabled) {
                Icon(
                    imageVector = AppVectorIcons.Done,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
            color = content
        )
    }
}
