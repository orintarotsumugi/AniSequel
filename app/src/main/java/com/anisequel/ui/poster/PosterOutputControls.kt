package com.anisequel.ui.poster

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.MAX_POSTER_DIMENSION
import com.anisequel.domain.poster.MIN_POSTER_DIMENSION
import com.anisequel.domain.poster.PosterDimensionPreset
import com.anisequel.domain.poster.PosterExportResolution
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.poster.render.posterPalette

/**
 * The Output tab: the file the reader is about to write.
 *
 * Two dials, said once each: the resolution (how many pixels) and the shape (the
 * ratio). Under them one summary card states the file those two choices make -
 * it used to be stated three times on this tab alone (a headline size under
 * Shape, the resolution's detail under Resolution, and the same size again in
 * the studio's status line under the preview), so changing a chip meant reading
 * two stale numbers to find the one that had moved.
 */
@Composable
internal fun OutputTab(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val output = state.design.outputSize()
    val palette = posterPalette(state.design.theme, state.content?.accentArgb)
    ControlSection(
        title = "Resolution",
        hint = "How many pixels the file is drawn at."
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PosterExportResolution.entries.forEach { resolution ->
                        ExpressiveStateChip(
                            label = resolution.label,
                            selected = state.design.export == resolution,
                            onClick = { viewModel.chooseExport(resolution) },
                            // The tier exporter's tag names the width; so does this, because
                            // the number is what the tests and a reader both mean.
                            modifier = Modifier
                                .weight(1f)
                                .testTag("poster_export_resolution_${resolution.longSide}"),
                            minTouchTargetHeight = 44.dp,
                            role = Role.RadioButton,
                            onClickLabel = "Export at ${resolution.label}, " +
                                resolution.detail.lowercase()
                        )
                    }
                }
                Text(
                    text = state.design.export.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    ControlSection(
        title = "Shape",
        hint = "The shape sets the ratio; the resolution sets its longer side."
    ) {
        // Two cards per row so each shape can carry a miniature of its own
        // proportion: a chip only had room for the numbers, and 4:5 against
        // 9:16 is a decision a reader makes by eye.
        PosterDimensionPreset.entries.chunked(2).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowPresets.forEach { preset ->
                    ShapeCard(
                        preset = preset,
                        selected = state.design.preset == preset,
                        paper = palette.paper,
                        ink = palette.ink,
                        accent = palette.accent,
                        ratioWidth = if (preset == PosterDimensionPreset.CUSTOM) {
                            state.design.width
                        } else {
                            preset.width
                        },
                        ratioHeight = if (preset == PosterDimensionPreset.CUSTOM) {
                            state.design.height
                        } else {
                            preset.height
                        },
                        onClick = { viewModel.choosePreset(preset) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowPresets.size < 2) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (state.design.preset == PosterDimensionPreset.CUSTOM) {
        CustomSizeFields(state, viewModel)
    }
    // The one place on this tab the file is spelled out: its size, its shape and
    // its resolution together, under the controls that set them.
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${output.width} × ${output.height} px · PNG",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${state.design.shapeLabel} · ${state.design.export.label} · " +
                    "saved to Pictures/AniSequel or sent through the share sheet. " +
                    "No storage permission is requested.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Artwork and facts come from this title's page; anything " +
                    "missing is left out rather than filled with placeholders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    // No "reduced to fit" line: nothing is reduced any more. The long side is
    // capped at 3840 for every shape, so the largest file this tab can write is
    // 14.7 MP against a 32 MP guard and `outputSize` returns exactly the size
    // stated above. `PosterContentTest` pins that, and keeping a warning that
    // cannot fire would teach the reader to ignore the ones that can.
}

@Composable
private fun ShapeCard(
    preset: PosterDimensionPreset,
    selected: Boolean,
    paper: Color,
    ink: Color,
    accent: Color,
    ratioWidth: Int,
    ratioHeight: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics {
            this.selected = selected
            role = Role.RadioButton
        },
        shape = RoundedCornerShape(18.dp),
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Canvas(modifier = Modifier.size(46.dp, 44.dp)) {
                val ratio = if (ratioWidth > 0 && ratioHeight > 0) {
                    ratioWidth.toFloat() / ratioHeight.toFloat()
                } else {
                    1f
                }
                val padding = 4.dp.toPx()
                val maxWidth = size.width - padding * 2f
                val maxHeight = size.height - padding * 2f
                val width: Float
                val height: Float
                if (ratio >= 1f) {
                    width = maxWidth
                    height = maxWidth / ratio
                } else {
                    height = maxHeight
                    width = maxHeight * ratio
                }
                val topLeft = Offset(
                    (size.width - width) / 2f,
                    (size.height - height) / 2f
                )
                drawRoundRect(
                    color = paper,
                    topLeft = topLeft,
                    size = Size(width, height),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
                drawRoundRect(
                    color = ink.copy(alpha = 0.35f),
                    topLeft = topLeft,
                    size = Size(width, height),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
                drawRoundRect(
                    color = accent.copy(alpha = 0.85f),
                    topLeft = Offset(topLeft.x + width * 0.18f, topLeft.y + height * 0.18f),
                    size = Size(width * 0.64f, height * 0.22f),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
            Text(
                text = if (preset == PosterDimensionPreset.CUSTOM) {
                    preset.label
                } else {
                    "${preset.label} ${preset.ratioLabel}"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomSizeFields(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val focus = LocalFocusManager.current
    // The shape, not the resolved file: these boxes hold the proportion and the
    // resolution derives the pixels from it. Starting them at `resolvedWidth`
    // showed the file's side for the frame before the effect below replaced it
    // with the shape, and on a 4K Custom poster that flash read "3840 x 3840"
    // for a 1080 x 1080 shape.
    var widthText by remember { mutableStateOf(state.design.width.toString()) }
    var heightText by remember { mutableStateOf(state.design.height.toString()) }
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
            // The shape, not the file: these boxes set the proportion and the
            // resolution sets the pixels, so showing `resolvedWidth` here made a
            // 2000 x 2000 Custom poster read "3840 x 3840" at 4K and commit that
            // back on blur - the reader's own size, replaced by the file's.
            widthText = state.design.width.toString()
            heightText = state.design.height.toString()
        }
    }
    // A field of its own key, not `state.design.preset`: a preset change leaves
    // these boxes showing the size of the preset they were left on, so coming
    // back to Custom started the reader again from a number that was not the
    // poster's. They follow the design, except while being typed into.
    // Keyed on the shape's own fields, not the resolved size: a resolution change
    // is a different question and must not overwrite what is being typed.
    var editingWidth by remember { mutableStateOf(false) }
    LaunchedEffect(state.design.width) {
        if (!editingWidth) widthText = state.design.width.toString()
    }
    var editingHeight by remember { mutableStateOf(false) }
    LaunchedEffect(state.design.height) {
        if (!editingHeight) heightText = state.design.height.toString()
    }
    ControlSection(
        title = "Custom shape",
        hint = "The proportion, in pixels. The resolution above sets the file's size."
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    text = "Between $MIN_POSTER_DIMENSION and $MAX_POSTER_DIMENSION px per side; " +
                        "the file is drawn bigger or smaller than this to match the resolution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
