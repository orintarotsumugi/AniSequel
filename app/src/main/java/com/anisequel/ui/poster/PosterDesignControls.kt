package com.anisequel.ui.poster

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.ui.poster.render.posterPalette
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
            // Equal heights per row: the theme blurbs wrap to different line
            // counts, and two cards of different heights side by side read as a
            // mistake rather than a grid. The intrinsic height is the tallest
            // card's; every card fills it.
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { theme ->
                    val palette = posterPalette(theme, accent)
                    OptionCard(
                        label = theme.label,
                        blurb = theme.blurb,
                        selected = state.design.theme == theme,
                        onClick = { viewModel.chooseTheme(theme) },
                        modifier = Modifier.weight(1f)
                    ) {
                        ThemeSchematic(
                            theme = theme,
                            paper = palette.paper,
                            ink = palette.ink,
                            accent = palette.accent
                        )
                    }
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
    ControlSection(title = "Layout") {
        PosterLayout.entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { layout ->
                    val palette = posterPalette(state.design.theme, accent)
                    OptionCard(
                        label = layout.label,
                        blurb = layout.blurb,
                        selected = state.design.layout == layout,
                        onClick = { viewModel.chooseLayout(layout) },
                        modifier = Modifier.weight(1f)
                    ) {
                        LayoutSchematic(
                            layout = layout,
                            paper = palette.paper,
                            ink = palette.ink,
                            accent = palette.accent
                        )
                    }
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
    // Offered only when there is a count to style: as two unlabelled chip rows
    // under a heading it was always there - for a manga, and with Episodes
    // switched off in Content - styling a number that is not on the poster.
    val episodeStyled = state.content?.episodeCount != null &&
        PosterElement.EPISODES in state.design.visibleElements
    if (episodeStyled) {
        ControlSection(
            title = "Episode count",
            hint = "Set beside the score on every layout, because it is what a reader " +
                "scanning a poster looks for first."
        ) {
            Text(
                text = "Colour",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
            Text(
                text = "Effect behind the number",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    } else if (state.content?.episodeCount != null) {
        // A bare sentence stood here saying styling appears once Episodes is on,
        // pointing the reader at a switch in another tab without a way to reach
        // it. The notice carries the switch instead.
        ControlNotice(
            text = "Episode count styling appears once Episodes is switched on in Content.",
            actionLabel = "Show Episodes",
            onAction = { viewModel.toggleElement(PosterElement.EPISODES) }
        )
    }
    ControlSection(
        title = "Text size",
        hint = "Every line, then the headline on its own."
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
    // More than three options wrap two to a row. Four equal-weight chips in one
    // row squeezed the long labels the studio has ("Cover accent" in the accent
    // section, the effect names) into wrapped, ragged chips; two per row keeps
    // every label on one line at the cost of one extra row of height, which the
    // panel's scroll area absorbs.
    // At least one: chunked(0) throws, and an empty section should draw
    // nothing rather than crash the studio.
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
                        minTouchTargetHeight = 44.dp,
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
            // The label and the percentage share the line above the track. All four
            // pieces used to sit in one row - label, track, percentage, Reset - and
            // the track was what gave way: about half the panel wide on a phone,
            // which is not enough travel to land on a step of a 13-step slider
            // without dragging past the value twice. The percentage belongs with
            // the name it describes, not on the far side of the control.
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
            onClick = { onChange(1f) },
            enabled = value != 1f,
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) { Text("Reset") }
    }
}

/**
 * One selectable look: its miniature, its name and one line on what it does.
 *
 * Theme and layout cards were two copies of this - same surface, same border
 * rule, same label and blurb, differing only in the schematic and in whether
 * the text sat beside it or under it - so a selected-state fix had to be made
 * twice and the two had already drifted (the layout card set no `onSurface`
 * colour on its label). One card now: schematic at the left at its own size,
 * name and blurb beside it, selected ring from the one place.
 */
@Composable
private fun OptionCard(
    label: String,
    blurb: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    schematic: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxHeight().semantics { this.selected = selected },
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
            schematic()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Three lines: two cut the Cinematic and Zine blurbs mid-word at
                    // card width, and a truncated explanation of the theme being
                    // chosen is worse than a taller card.
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * A thumbnail of one theme's poster: its paper, where the cover accent lands and
 * where the ink lines sit. Each theme puts the accent somewhere different - a
 * hairline rule, a letterbox bar, a masthead band, a flat side field - and that
 * placement, not the three hex values, is what choosing a theme means.
 */
@Composable
private fun ThemeSchematic(
    theme: PosterTheme,
    paper: Color,
    ink: Color,
    accent: Color
) {
    Canvas(modifier = Modifier.size(44.dp, 56.dp)) {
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
        when (theme) {
            PosterTheme.MINIMAL -> {
                schematicLines(startY = size.height * 0.3f, width = size.width * 0.62f, ink)
                drawRect(
                    color = accent,
                    topLeft = Offset(size.width * 0.18f, size.height * 0.62f),
                    size = Size(size.width * 0.64f, 1.5.dp.toPx())
                )
                schematicLines(startY = size.height * 0.72f, width = size.width * 0.4f, ink)
            }
            PosterTheme.CINEMATIC -> {
                drawRect(
                    color = accent,
                    topLeft = Offset(0f, 0f),
                    size = Size(size.width, size.height * 0.1f)
                )
                drawRect(
                    color = accent,
                    topLeft = Offset(0f, size.height * 0.9f),
                    size = Size(size.width, size.height * 0.1f)
                )
                schematicLines(startY = size.height * 0.68f, width = size.width * 0.66f, ink)
            }
            PosterTheme.COLORFUL -> {
                drawSchematicBlock(0f, 0f, size.width, size.height * 0.5f, accent)
                schematicLines(startY = size.height * 0.62f, width = size.width * 0.7f, ink)
            }
            PosterTheme.MAGAZINE -> {
                drawSchematicBlock(0f, 0f, size.width, size.height * 0.16f, accent)
                schematicLines(
                    startY = size.height * 0.3f, width = size.width * 0.36f, ink,
                    startX = size.width * 0.1f
                )
                schematicLines(
                    startY = size.height * 0.3f, width = size.width * 0.36f, ink,
                    startX = size.width * 0.54f
                )
            }
            PosterTheme.NOIR -> {
                drawSchematicBlock(
                    size.width * 0.16f, size.height * 0.22f,
                    size.width * 0.3f, size.height * 0.3f, accent
                )
                schematicLines(startY = size.height * 0.62f, width = size.width * 0.66f, ink)
            }
            PosterTheme.ZINE -> {
                drawSchematicBlock(
                    size.width * 0.62f, 0f,
                    size.width * 0.38f, size.height, accent
                )
                drawSchematicBlock(
                    size.width * 0.12f, size.height * 0.14f,
                    size.width * 0.36f, size.height * 0.2f, ink
                )
                schematicLines(startY = size.height * 0.48f, width = size.width * 0.38f, ink)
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