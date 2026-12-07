package com.anisequel.ui.poster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.MAX_POSTER_DIMENSION
import com.anisequel.domain.poster.MIN_POSTER_DIMENSION
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.ui.components.expressive.ExpressiveStateChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OutputTab(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val output = state.design.outputSize()
    ControlSection(
        title = "Size",
        hint = "The file is drawn at this size, never captured from the preview."
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PosterDimensionPreset.entries.forEach { preset ->
                ExpressiveStateChip(
                    label = if (preset == PosterDimensionPreset.CUSTOM) {
                        preset.label
                    } else {
                        "${preset.label} ${preset.ratioLabel}"
                    },
                    selected = state.design.preset == preset,
                    onClick = { viewModel.choosePreset(preset) },
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    onClickLabel = "Use ${preset.label.lowercase()} size"
                )
            }
        }
        Text(
            text = "${output.width} × ${output.height} px",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (output.limited) {
            Text(
                text = "Reduced from ${state.design.resolvedWidth} × " +
                    "${state.design.resolvedHeight} to stay inside the image memory budget. " +
                    "The aspect ratio is unchanged.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
    if (state.design.preset == PosterDimensionPreset.CUSTOM) {
        CustomSizeFields(state, viewModel)
    }
    ControlSection(title = "File") {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "PNG · one complete image",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Saved to Pictures/AniSequel, or sent through the system share " +
                        "sheet. No storage permission is requested.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = "Artwork and metadata come from the Nova page already on screen. " +
                "Missing facts are left out rather than filled with placeholders.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CustomSizeFields(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val focus = LocalFocusManager.current
    var widthText by remember { mutableStateOf(state.design.resolvedWidth.toString()) }
    var heightText by remember { mutableStateOf(state.design.resolvedHeight.toString()) }
    /**
     * Takes what is in the boxes, and shows what the poster actually got.
     *
     * Both, or neither: a cleared or out-of-range box is not a size, so the pair
     * goes back to the design rather than showing a number the poster is not
     * using. A cleared box used to stay blank - Done changed nothing, the design
     * had not changed so the effect above did not refire - while the header and
     * the export went on using the old size, and a typed 5000 sat there reading
     * 5000 next to a poster clamped to 4096.
     *
     * Focus is not cleared here: this also runs when the reader moves from one box
     * to the other, and clearing it would take focus off the box they just tapped.
     */
    fun apply() {
        val width = widthText.toIntOrNull()?.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
        val height = heightText.toIntOrNull()?.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
        if (width != null && height != null) {
            viewModel.setCustomDimensions(width, height)
            widthText = width.toString()
            heightText = height.toString()
        } else {
            widthText = state.design.resolvedWidth.toString()
            heightText = state.design.resolvedHeight.toString()
        }
    }
    // A field of its own key, not `state.design.preset`: a preset change leaves
    // these boxes showing the size of the preset they were left on, so coming
    // back to Custom started the reader again from a number that was not the
    // poster's. They follow the design, except while being typed into.
    var editingWidth by remember { mutableStateOf(false) }
    LaunchedEffect(state.design.resolvedWidth) {
        if (!editingWidth) widthText = state.design.resolvedWidth.toString()
    }
    var editingHeight by remember { mutableStateOf(false) }
    LaunchedEffect(state.design.resolvedHeight) {
        if (!editingHeight) heightText = state.design.resolvedHeight.toString()
    }
    ControlSection(title = "Custom size", hint = "Width and height in pixels.") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = widthText,
                onValueChange = { value ->
                    widthText = value.filter(Char::isDigit).take(4)
                    widthText.toIntOrNull()
                        ?.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
                        ?.let { width ->
                            heightText.toIntOrNull()
                                ?.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
                                ?.let { height -> viewModel.setCustomDimensions(width, height) }
                        }
                },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged {
                        editingWidth = it.isFocused
                        if (!it.isFocused) apply()
                    },
                label = { Text("Width") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                keyboardActions = KeyboardActions(
                    onDone = {
                        apply()
                        focus.clearFocus()
                    }
                )
            )
            OutlinedTextField(
                value = heightText,
                onValueChange = { value ->
                    heightText = value.filter(Char::isDigit).take(4)
                    heightText.toIntOrNull()
                        ?.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
                        ?.let { height ->
                            widthText.toIntOrNull()
                                ?.coerceIn(MIN_POSTER_DIMENSION, MAX_POSTER_DIMENSION)
                                ?.let { width -> viewModel.setCustomDimensions(width, height) }
                        }
                },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged {
                        editingHeight = it.isFocused
                        if (!it.isFocused) apply()
                    },
                label = { Text("Height") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                keyboardActions = KeyboardActions(
                    onDone = {
                        apply()
                        focus.clearFocus()
                    }
                )
            )
        }
        Text(
            text = "Between $MIN_POSTER_DIMENSION and $MAX_POSTER_DIMENSION px per side.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}