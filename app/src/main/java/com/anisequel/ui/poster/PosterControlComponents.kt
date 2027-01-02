package com.anisequel.ui.poster

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.rememberBoundSliderState
import kotlin.math.abs
import kotlin.math.roundToInt
import com.anisequel.ui.components.expressive.ExpressiveShapes

/** One choice in a [PosterChipRow]. */
internal data class ChipOption(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    val onClickLabel: String
)

/**
 * An evenly divided row of exclusive chips.
 *
 * The Design and Text tabs are both built from the same three-choice controls, so
 * one implementation keeps equal weights, 44dp targets and the radio role from
 * drifting between them. More than three options wrap two per row: four equal
 * chips squeezed longer labels into ragged two-line buttons.
 */
@Composable
internal fun PosterChipRow(options: List<ChipOption>) {
    // At least one: chunked(0) throws, and an empty section should draw nothing
    // rather than crash the studio.
    val perRow = (if (options.size <= 3) options.size else 2).coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(perRow).forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowOptions.forEach { option ->
                    ExpressiveStateChip(
                        label = option.label,
                        selected = option.selected,
                        onClick = option.onClick,
                        modifier = Modifier.weight(1f),
                        minTouchTargetHeight = 48.dp,
                        role = Role.RadioButton,
                        onClickLabel = option.onClickLabel
                    )
                }
                // An odd last row keeps the widths the full rows established
                // instead of stretching its one chip across the panel.
                if (rowOptions.size < perRow) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * A selectable poster control card.
 *
 * The shape and alignment choices are the same radio-style card around different
 * drawings. Sharing the surface, border and radio semantics keeps their selected
 * state identical; only the padding and content differ.
 */
@Composable
internal fun PosterSelectableCard(
    selected: Boolean,
    onClick: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics {
            this.selected = selected
            role = Role.RadioButton
        },
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            content()
        }
    }
}

/**
 * A labelled percentage slider with a Reset action.
 *
 * Uses [rememberBoundSliderState] rather than the value-first overload: the
 * sliders are bound to stored preferences, and presets or Reset change those
 * preferences from outside the drag.
 */
@Composable
internal fun PercentSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    resetValue: Float = 1f,
    onChange: (Float) -> Unit
) {
    val slider = rememberBoundSliderState(value = value, steps = steps, trackRange = range)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(value * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Slider(state = slider, onValueChange = onChange)
        }
        Spacer(modifier = Modifier.width(4.dp))
        // Disabled rather than absent: a button that appears on the first drag
        // narrows the slider under the reader's thumb, mid-gesture.
        TextButton(
            onClick = { onChange(resetValue) },
            // Same float tolerance as the Text tab's reset: a snapped slider
            // value can sit a hair off its reset point while already reading it.
            enabled = abs(value - resetValue) > 0.0005f,
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) { Text("Reset") }
    }
}
