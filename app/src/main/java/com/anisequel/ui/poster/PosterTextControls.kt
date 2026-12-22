package com.anisequel.ui.poster

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.MAX_DISPLAY_SCALE
import com.anisequel.domain.poster.MAX_SPACING
import com.anisequel.domain.poster.MAX_TEXT_SCALE
import com.anisequel.domain.poster.MIN_DISPLAY_SCALE
import com.anisequel.domain.poster.MIN_SPACING
import com.anisequel.domain.poster.MIN_TEXT_SCALE
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterDensity
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.poster.render.posterPalette
import kotlin.math.abs

/**
 * The Text tab: how type sits on the page.
 *
 * Alignment, spacing and text size used to live at the bottom of Design under the
 * theme and layout grids, so the controls that move the words were the last thing
 * a reader reached after scrolling past ten look cards. They are the same design
 * fields, gathered into their own page with a visual alignment picker and one
 * reset that puts every placement field back to its default.
 */
@Composable
internal fun TextTab(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val accent = state.content?.accentArgb
    val palette = posterPalette(state.design.theme, accent)
    ControlSection(
        title = "Alignment",
        hint = "Where every block starts inside its column."
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PosterAlignment.entries.forEach { alignment ->
                AlignmentCard(
                    alignment = alignment,
                    selected = state.design.alignment == alignment,
                    paper = palette.paper,
                    ink = palette.ink,
                    accent = palette.accent,
                    onClick = { viewModel.chooseAlignment(alignment) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
    ControlSection(
        title = "Spacing",
        hint = "The margins and the gaps, without touching the words."
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PosterChipRow(
                    options = PosterDensity.entries.map { density ->
                        ChipOption(
                            label = density.label,
                            selected = state.design.density == density,
                            onClick = { viewModel.chooseDensity(density) },
                            onClickLabel = "Use ${density.label.lowercase()} spacing"
                        )
                    }
                )
                PercentSlider(
                    label = "Fine tune",
                    value = state.design.spacing,
                    range = MIN_SPACING..MAX_SPACING,
                    steps = 6,
                    onChange = viewModel::setSpacing
                )
            }
        }
    }
    ControlSection(
        title = "Text size",
        hint = "Every line, then the headline on its own."
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PercentSlider(
                    label = "All text",
                    value = state.design.textScale,
                    range = MIN_TEXT_SCALE..MAX_TEXT_SCALE,
                    steps = 8,
                    onChange = viewModel::setTextScale
                )
                PercentSlider(
                    label = "Headline",
                    value = state.design.displayScale,
                    range = MIN_DISPLAY_SCALE..MAX_DISPLAY_SCALE,
                    steps = 12,
                    onChange = viewModel::setDisplayScale
                )
                PosterChipRow(
                    options = TEXT_SIZE_PRESETS.map { preset ->
                        ChipOption(
                            label = preset.label,
                            selected = state.design.textScale == preset.textScale &&
                                state.design.displayScale == preset.displayScale,
                            onClick = {
                                viewModel.setTextScale(preset.textScale)
                                viewModel.setDisplayScale(preset.displayScale)
                            },
                            onClickLabel = "Use the ${preset.label.lowercase()} text size"
                        )
                    }
                )
            }
        }
    }
    // Tolerance, not `!= 1f`: a slider's snapped value is float arithmetic and
    // can land a hair off 1 after a drag, which would leave this button enabled
    // on a design that already sits at its defaults.
    fun atDefault(value: Float) = abs(value - 1f) <= 0.0005f
    val placementChanged = state.design.alignment != PosterAlignment.START ||
        state.design.density != PosterDensity.BALANCED ||
        !atDefault(state.design.spacing) ||
        !atDefault(state.design.textScale) ||
        !atDefault(state.design.displayScale)
    OutlinedButton(
        onClick = {
            // One update, not five: each setter saves and clears the active
            // template, so fanning this out wrote five copies of the draft and
            // composed five intermediate designs for a single tap.
            viewModel.updateDesign { design ->
                design.copy(
                    alignment = PosterAlignment.START,
                    density = PosterDensity.BALANCED,
                    spacing = 1f,
                    textScale = 1f,
                    displayScale = 1f
                )
            }
        },
        enabled = placementChanged,
        modifier = Modifier.fillMaxWidth().testTag("poster_reset_placement"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = AppVectorIcons.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "Reset placement",
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/** One starting point for the two text-size fields. */
private data class TextSizePreset(
    val label: String,
    val textScale: Float,
    val displayScale: Float
)

private val TEXT_SIZE_PRESETS = listOf(
    TextSizePreset("Balanced", textScale = 1f, displayScale = 1f),
    TextSizePreset("Quote card", textScale = 0.9f, displayScale = 1.32f),
    TextSizePreset("Long title", textScale = 1f, displayScale = 0.74f)
)

/**
 * A visual picker for one alignment.
 *
 * Three lines inside the theme's own paper show which edge they share, rather
 * than asking the reader to translate "Start" into a poster in their head.
 */
@Composable
private fun AlignmentCard(
    alignment: PosterAlignment,
    selected: Boolean,
    paper: Color,
    ink: Color,
    accent: Color,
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Canvas(modifier = Modifier.size(48.dp, 42.dp)) {
                drawRoundRect(
                    color = paper,
                    cornerRadius = CornerRadius(6.dp.toPx())
                )
                drawRoundRect(
                    color = ink.copy(alpha = 0.25f),
                    size = size,
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
                val start = size.width * 0.16f
                val usable = size.width - start * 2f
                val widths = listOf(0.82f, 1f, 0.62f)
                widths.forEachIndexed { index, fraction ->
                    val width = usable * fraction
                    val x = when (alignment) {
                        PosterAlignment.START -> start
                        PosterAlignment.CENTER -> (size.width - width) / 2f
                        PosterAlignment.END -> size.width - start - width
                    }
                    val y = size.height * 0.26f + index * 10.dp.toPx()
                    drawRoundRect(
                        color = if (index == 0) accent else ink.copy(alpha = 0.55f),
                        topLeft = Offset(x, y),
                        size = Size(width, if (index == 0) 4.dp.toPx() else 2.5f.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx())
                    )
                }
            }
            Text(
                text = alignment.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
