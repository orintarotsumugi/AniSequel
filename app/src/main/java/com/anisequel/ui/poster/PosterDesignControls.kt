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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.MAX_DISPLAY_SCALE
import com.anisequel.domain.poster.MAX_SPACING
import com.anisequel.domain.poster.MAX_TEXT_SCALE
import com.anisequel.domain.poster.MIN_DISPLAY_SCALE
import com.anisequel.domain.poster.MIN_SPACING
import com.anisequel.domain.poster.MIN_TEXT_SCALE
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterDensity
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import kotlin.math.roundToInt

private val OPTION_CORNER = RoundedCornerShape(18.dp)

@Composable
internal fun DesignTab(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val accent = state.content?.accentArgb
    ControlSection(
        title = "Theme",
        hint = "Each theme is a different poster, not a different tint."
    ) {
        PosterTheme.entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { theme ->
                    ThemeOption(
                        theme = theme,
                        selected = state.design.theme == theme,
                        accent = accent,
                        onClick = { viewModel.chooseTheme(theme) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
    ControlSection(title = "Layout") {
        PosterLayout.entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { layout ->
                    LayoutOption(
                        layout = layout,
                        selected = state.design.layout == layout,
                        theme = state.design.theme,
                        accent = accent,
                        onClick = { viewModel.chooseLayout(layout) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
    ControlSection(title = "Alignment") {
        ChipRow(
            options = PosterAlignment.entries.map { alignment ->
                ChipOption(
                    label = alignment.label,
                    selected = state.design.alignment == alignment,
                    onClick = { viewModel.chooseAlignment(alignment) },
                    onClickLabel = "Align ${alignment.label.lowercase()}"
                )
            }
        )
    }
    ControlSection(
        title = "Spacing",
        hint = "The margins and the gaps, without touching the words."
    ) {
        ChipRow(
            options = PosterDensity.entries.map { density ->
                ChipOption(
                    label = density.label,
                    selected = state.design.density == density,
                    onClick = { viewModel.chooseDensity(density) },
                    onClickLabel = "Use ${density.label.lowercase()} spacing"
                )
            }
        )
        // Density is the three starting points; this is the rest of the range. They
        // multiply, so a poster can be roomy and then opened up, and the slider
        // still reads as a percentage of the shipped spacing the chips describe.
        PercentSlider(
            label = "Fine tune",
            value = state.design.spacing,
            range = MIN_SPACING..MAX_SPACING,
            steps = 6,
            onChange = viewModel::setSpacing
        )
    }
    ControlSection(
        title = "Episode count",
        hint = "Set beside the score on every layout, because it is what a reader " +
            "scanning a poster looks for first."
    ) {
        ChipRow(
            options = PosterEpisodeAccent.entries.map { accent ->
                ChipOption(
                    label = accent.label,
                    selected = state.design.episodeAccent == accent,
                    onClick = { viewModel.chooseEpisodeAccent(accent) },
                    onClickLabel = "Colour the episode count in ${accent.label.lowercase()}"
                )
            }
        )
        ChipRow(
            options = PosterEpisodeEffect.entries.map { effect ->
                ChipOption(
                    label = effect.label,
                    selected = state.design.episodeEffect == effect,
                    onClick = { viewModel.chooseEpisodeEffect(effect) },
                    onClickLabel = "Draw the episode count ${effect.label.lowercase()}"
                )
            }
        )
    }
    ControlSection(
        title = "Text size",
        hint = "All of it, and then the headline on its own."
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
        // The two looks a reader reaches for, so neither is a drag away. Both write
        // the same two fields the sliders above do - a preset is a starting point,
        // not a third mode that then has to stay in sync with them.
        ChipRow(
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

/** One choice in a [ChipRow]. */
private data class ChipOption(
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    val onClickLabel: String
)

/**
 * An evenly divided row of exclusive chips.
 *
 * Alignment, spacing and the text-size presets are the same control three times -
 * equal weights, a 44dp target and the radio role - and had been written out three
 * times. A row also lays its chips out itself, so the copy that forgot
 * `minTouchTargetHeight` was the one that shipped a 32dp tap target.
 */
@Composable
private fun ChipRow(options: List<ChipOption>) {
    // A `Row` of its own rather than a `RowScope` extension: `ControlSection` gives
    // its content a `ColumnScope`, so an extension could not be called from there
    // at all - the three call sites are sections, not rows.
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            ExpressiveStateChip(
                label = option.label,
                selected = option.selected,
                onClick = option.onClick,
                modifier = Modifier.weight(1f),
                minTouchTargetHeight = 44.dp,
                role = Role.RadioButton,
                onClickLabel = option.onClickLabel
            )
        }
    }
}

@Composable
private fun PercentSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit
) {
    val slider = rememberBoundSliderState(value = value, steps = steps, trackRange = range)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(state = slider, onValueChange = onChange)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "${(value * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Disabled rather than absent: a button that appears on the first drag
        // narrows the slider under the reader's thumb, mid-gesture.
        TextButton(onClick = { onChange(1f) }, enabled = value != 1f) { Text("Reset") }
    }
}

@Composable
private fun ThemeOption(
    theme: PosterTheme,
    selected: Boolean,
    accent: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = posterPalette(theme, accent)
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        shape = OPTION_CORNER,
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
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(palette.paper, palette.ink, palette.accent).forEach { color ->
                    Canvas(Modifier.size(12.dp)) {
                        drawCircle(color = color, radius = size.minDimension / 2f)
                    }
                }
            }
            Text(
                text = theme.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = theme.blurb,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LayoutOption(
    layout: PosterLayout,
    selected: Boolean,
    theme: PosterTheme,
    accent: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = posterPalette(theme, accent)
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { this.selected = selected },
        shape = OPTION_CORNER,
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
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LayoutSchematic(
                layout = layout,
                paper = palette.paper,
                ink = palette.ink,
                accent = palette.accent
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = layout.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = layout.blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LayoutSchematic(
    layout: PosterLayout,
    paper: Color,
    ink: Color,
    accent: Color
) {
    Canvas(modifier = Modifier.size(36.dp, 46.dp)) {
        drawRoundRect(
            color = paper,
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.28f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
        )
        when (layout) {
            PosterLayout.STACK -> {
                drawSchematicBlock(0f, 0f, size.width, size.height * 0.44f, accent)
                schematicLines(startY = size.height * 0.53f, width = size.width * 0.74f, ink)
            }
            PosterLayout.SPLIT -> {
                drawSchematicBlock(0f, 0f, size.width * 0.44f, size.height, accent)
                schematicLines(
                    startY = size.height * 0.2f,
                    width = size.width * 0.42f,
                    ink,
                    startX = size.width * 0.53f
                )
            }
            PosterLayout.SPOTLIGHT -> {
                drawSchematicBlock(0f, 0f, size.width, size.height, accent)
                schematicLines(
                    startY = size.height * 0.62f,
                    width = size.width * 0.7f,
                    ink,
                    startX = size.width * 0.12f
                )
            }
            PosterLayout.BANNER -> {
                drawSchematicBlock(0f, 0f, size.width, size.height * 0.42f, accent)
                listOf(0f, 0.34f, 0.67f).forEach { column ->
                    drawRect(
                        color = ink.copy(alpha = 0.55f),
                        topLeft = Offset(size.width * column, size.height * 0.52f),
                        size = Size(size.width * 0.24f, 2.dp.toPx())
                    )
                }
                schematicLines(startY = size.height * 0.66f, width = size.width * 0.8f, ink)
            }
            PosterLayout.EDITORIAL -> {
                drawRect(
                    color = accent,
                    topLeft = Offset(0f, size.height * 0.05f),
                    size = Size(size.width, 3.dp.toPx())
                )
                drawSchematicBlock(
                    0f,
                    size.height * 0.2f,
                    size.width * 0.44f,
                    size.height * 0.62f,
                    accent
                )
                schematicLines(
                    startY = size.height * 0.27f,
                    width = size.width * 0.42f,
                    ink,
                    startX = size.width * 0.53f
                )
            }
        }
    }
}

private fun DrawScope.drawSchematicBlock(
    x: Float,
    y: Float,
    width: Float,
    height: Float,
    color: Color
) {
    drawRoundRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(width, height),
        cornerRadius = CornerRadius(3.dp.toPx())
    )
}

private fun DrawScope.schematicLines(
    startY: Float,
    width: Float,
    ink: Color,
    startX: Float = size.width * 0.12f
) {
    val gap = 5.dp.toPx()
    repeat(3) { index ->
        drawRoundRect(
            color = ink.copy(alpha = if (index == 0) 0.8f else 0.35f),
            topLeft = Offset(startX, startY + gap * index),
            size = Size(width * if (index == 0) 1f else 0.72f, 2.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx())
        )
    }
}