/*
 * Custom colour fields and the section-order rows for the Wrap-Up export
 * studio. Split from WrapUpExportControls.kt so that file stays focused on the
 * template, format, tone, caption and visibility panels and under 900 lines.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes

@Composable
internal fun WrapUpColorField(
    label: String,
    value: String,
    tag: String,
    onChange: (String) -> Unit
) {
    val parsed = parseWrapUpHexColor(value)
    val supporting = when {
        value.isBlank() -> "Template colour"
        parsed == null -> "Enter #RRGGBB or #AARRGGBB"
        else -> "Custom colour active"
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        singleLine = true,
        label = { Text(label) },
        placeholder = { Text("#RRGGBB") },
        supportingText = { Text(supporting) },
        leadingIcon = if (parsed != null) {
            {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(ExpressiveShapes.full)
                        .background(parsed)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, ExpressiveShapes.full)
                )
            }
        } else {
            null
        }
    )
}

@Composable
internal fun WrapUpOrderRow(
    label: String,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    tag: String,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveShapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f)
        )
        if (!enabled) {
            Text(
                text = "Hidden",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        WrapUpOrderButton(
            description = "Move $label up",
            tag = "${tag}_up",
            rotation = -90f,
            enabled = canMoveUp,
            onClick = onMoveUp
        )
        WrapUpOrderButton(
            description = "Move $label down",
            tag = "${tag}_down",
            rotation = 90f,
            enabled = canMoveDown,
            onClick = onMoveDown
        )
    }
}

@Composable
internal fun WrapUpOrderButton(
    description: String,
    tag: String,
    rotation: Float,
    enabled: Boolean,
    onClick: () -> Unit
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .size(48.dp)
            .clip(ExpressiveShapes.full)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppVectorIcons.ChevronRight,
            contentDescription = description,
            tint = if (enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer { rotationZ = rotation }
        )
    }
}

