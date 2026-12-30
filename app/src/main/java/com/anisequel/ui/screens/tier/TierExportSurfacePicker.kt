package com.anisequel.ui.screens.tier

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.domain.tier.TierExportBackgroundMode
import com.anisequel.domain.tier.TierExportTone
import com.anisequel.ui.components.rememberBoundSliderState
import kotlin.math.roundToInt

/**
 * The export's surface controls: tone, background style and its strength.
 *
 * Split out of [TierExportStylePicker] so the theme and row pickers stay in one
 * file while the surface choices sit on their own - they are the only controls
 * that change the whole page rather than one band of it. The choices read and
 * write the same [TierExportStyleOptions] the preview and both exporters dress
 * the board with, so what is picked here is what the PNG and SVG draw.
 */
@Composable
internal fun TierExportSurfacePicker(
    style: TierExportStyleOptions,
    onToneChange: (TierExportTone) -> Unit,
    onBackgroundModeChange: (TierExportBackgroundMode) -> Unit,
    onBackgroundStrengthChange: (Float) -> Unit
) {
    Spacer(modifier = Modifier.height(16.dp))
    TierExportSubheading(text = "Tone")
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportTone.entries.forEach { option ->
            TierExportChoiceChip(
                label = option.displayName,
                selected = option == style.tone,
                onClick = { onToneChange(option) },
                modifier = Modifier.testTag("tier_export_tone_${option.name.lowercase()}")
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = style.tone.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(modifier = Modifier.height(16.dp))
    TierExportSubheading(text = "Background style")
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TierExportBackgroundMode.entries.forEach { option ->
            TierExportChoiceChip(
                label = option.displayName,
                selected = option == style.backgroundMode,
                onClick = { onBackgroundModeChange(option) },
                modifier = Modifier.testTag(
                    "tier_export_background_mode_${option.name.lowercase()}"
                )
            )
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = style.backgroundMode.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (style.backgroundMode != TierExportBackgroundMode.SOLID) {
        Spacer(modifier = Modifier.height(8.dp))
        val strengthLabel = "${(style.backgroundStrength * 100).roundToInt()}%"
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Strength",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = strengthLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("tier_export_background_strength_value")
            )
        }
        val slider = rememberBoundSliderState(value = style.backgroundStrength)
        Slider(
            state = slider,
            onValueChange = onBackgroundStrengthChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tier_export_background_strength")
        )
    }
}
