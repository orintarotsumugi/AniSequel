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
import com.anisequel.domain.poster.PosterAlignment
import com.anisequel.domain.poster.PosterDensity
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PosterAlignment.entries.forEach { alignment ->
                ExpressiveStateChip(
                    label = alignment.label,
                    selected = state.design.alignment == alignment,
                    onClick = { viewModel.chooseAlignment(alignment) },
                    modifier = Modifier.weight(1f),
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    onClickLabel = "Align ${alignment.label.lowercase()}"
                )
            }
        }
    }
    ControlSection(title = "Spacing") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PosterDensity.entries.forEach { density ->
                ExpressiveStateChip(
                    label = density.label,
                    selected = state.design.density == density,
                    onClick = { viewModel.chooseDensity(density) },
                    modifier = Modifier.weight(1f),
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    onClickLabel = "Use ${density.label.lowercase()} spacing"
                )
            }
        }
    }
    ControlSection(
        title = "Text size",
        hint = "Scales every line together so the composition stays intact."
    ) {
        val slider = rememberBoundSliderState(
            value = state.design.textScale,
            steps = 8,
            trackRange = 0.8f..1.25f
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                state = slider,
                onValueChange = viewModel::setTextScale,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "${(state.design.textScale * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (state.design.textScale != 1f) {
                TextButton(onClick = { viewModel.setTextScale(1f) }) { Text("Reset") }
            }
        }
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