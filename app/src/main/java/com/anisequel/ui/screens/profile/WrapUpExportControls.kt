package com.anisequel.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.rememberStateColor

/**
 * The export sheet's appearance controls: background template and which content
 * sections are drawn into the PNG.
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
    Surface(
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("wrapup_export_controls")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Background template",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WrapUpExportTemplate.entries.forEach { template ->
                    WrapUpTemplateCard(
                        template = template,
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

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )

            Text(
                text = "Sections to include",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Turn off anything you do not want on the image. The remaining " +
                    "sections move up so no empty gap is left behind.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
            }
        }
    }
}

@Composable
private fun WrapUpTemplateCard(
    template: WrapUpExportTemplate,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = template.palette
    val container = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.surfaceContainerHighest,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "wrapup_template_bg_${template.name}"
    )
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .width(88.dp)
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
            .testTag("wrapup_template_${template.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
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
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.65f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp)
                    .size(14.dp)
                    .clip(CircleShape)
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
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "wrapup_section_bg_$tag"
    )
    val content = if (enabled) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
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
                .clip(CircleShape)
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
