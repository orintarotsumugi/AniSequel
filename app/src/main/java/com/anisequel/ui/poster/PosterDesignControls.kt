package com.anisequel.ui.poster

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.poster.DEFAULT_POSTER_BACKGROUND_STRENGTH
import com.anisequel.domain.poster.PosterBackgroundMode
import com.anisequel.domain.poster.PosterBackgroundSwatches
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterTone
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.poster.render.PosterFontFamily
import com.anisequel.ui.poster.render.PosterPaletteSpec
import com.anisequel.ui.poster.render.PosterThemeSpec
import com.anisequel.ui.poster.render.posterPalette
import com.anisequel.ui.poster.render.posterThemeSpec
import com.anisequel.ui.poster.render.readableInk
import com.anisequel.ui.components.expressive.ExpressiveShapes

private val OPTION_CORNER = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner)

/**
 * The Design tab: the look, and the layout that arranges it.
 *
 * Placement moved to its own tab (see `PosterTextControls.kt`): alignment,
 * spacing and text size used to sit at the bottom of this page under ten look
 * cards, so the controls that move the words were the last thing a reader
 * scrolled to. What is left here is what decides the page - theme, tone and
 * background, layout - plus the episode-count styling that belongs to the look.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesignTab(state: PosterExporterUiState, viewModel: PosterExporterViewModel) {
    val accent = state.content?.accentArgb
    val themePalette = posterPalette(state.design.theme, accent)
    val selectedPalette = posterPalette(state.design, accent)
    val selectedSpec = posterThemeSpec(state.design, accent)
    ControlSection(
        title = "Theme",
        hint = "Each theme is a different poster, not a different tint."
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag("poster_theme_gallery"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PosterTheme.entries.chunked(2).forEach { row ->
                // Equal heights per row: the theme blurbs wrap to different line
                // counts, and two cards of different heights side by side read as
                // a mistake rather than a grid. The intrinsic height is the
                // tallest card's; every card fills it.
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { theme ->
                        val palette = posterPalette(theme, accent)
                        LookCard(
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
                                accent = palette.accent,
                                modifier = Modifier.size(54.dp, 70.dp)
                            )
                        }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
            ThemeDetailCard(spec = selectedSpec, palette = selectedPalette)
        }
    }
    ControlSection(
        title = "Tone & background",
        hint = "Recolour the page and choose how its paper is filled."
    ) {
        Surface(
            shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().testTag("poster_surface_controls")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tone",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PosterChipRow(
                    options = PosterTone.entries.map { tone ->
                        ChipOption(
                            label = tone.label,
                            selected = state.design.tone == tone,
                            onClick = { viewModel.chooseTone(tone) },
                            onClickLabel = "Use ${tone.label.lowercase()} tone"
                        )
                    }
                )
                Text(
                    text = state.design.tone.blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Background style",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PosterChipRow(
                    options = PosterBackgroundMode.entries.map { mode ->
                        ChipOption(
                            label = mode.label,
                            selected = state.design.backgroundMode == mode,
                            onClick = { viewModel.chooseBackgroundMode(mode) },
                            onClickLabel = "Use a ${mode.label.lowercase()} background"
                        )
                    }
                )
                Text(
                    text = state.design.backgroundMode.blurb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.design.backgroundMode != PosterBackgroundMode.SOLID) {
                    PercentSlider(
                        label = if (state.design.backgroundMode == PosterBackgroundMode.GRADIENT) {
                            "Gradient strength"
                        } else {
                            "Vignette strength"
                        },
                        value = state.design.backgroundStrength,
                        range = 0f..1f,
                        steps = 9,
                        resetValue = DEFAULT_POSTER_BACKGROUND_STRENGTH,
                        onChange = viewModel::setBackgroundStrength
                    )
                }
                Text(
                    text = "Paper colour",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PosterBackgroundSwatchRow(
                    themeBackground = themePalette.paper,
                    selected = state.design.backgroundArgb,
                    onSelect = viewModel::chooseBackgroundArgb
                )
                Text(
                    text = if (state.design.backgroundArgb == null) {
                        "The theme's own paper."
                    } else {
                        "Picked colour - the ink and accent adapt to it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    ControlSection(
        title = "Layout",
        hint = "The same elements, arranged for a different job."
    ) {
        PosterLayout.entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { layout ->
                    LookCard(
                        label = layout.label,
                        blurb = layout.blurb,
                        selected = state.design.layout == layout,
                        onClick = { viewModel.chooseLayout(layout) },
                        modifier = Modifier.weight(1f)
                    ) {
                        LayoutSchematic(
                            layout = layout,
                            paper = selectedPalette.paper,
                            ink = selectedPalette.ink,
                            accent = selectedPalette.accent,
                            modifier = Modifier.size(46.dp, 60.dp)
                        )
                    }
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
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
            Surface(
                shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Colour",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PosterChipRow(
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
                    PosterChipRow(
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
            }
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
}

/**
 * The selected theme in more detail than a blurb can carry:
 *
 * Its palette as four swatches, the typeface and weight the poster will actually
 * be set in, and the composition traits read off [PosterThemeSpec] rather than
 * written per theme here. A hand-written "uppercase" or "over art" line is how a
 * gallery ends up describing a poster the planner never draws.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeDetailCard(spec: PosterThemeSpec, palette: PosterPaletteSpec) {
    val type = spec.type
    val family = when (type.display) {
        PosterFontFamily.SERIF -> "Serif"
        PosterFontFamily.SANS -> "Sans"
    }
    val weight = when {
        type.displayWeight >= 850 -> "Black"
        type.displayWeight >= 700 -> "Bold"
        type.displayWeight >= 500 -> "Medium"
        else -> "Regular"
    }
    val traits = buildList {
        add(if (spec.headlineOverArt) "Headline over art" else "Headline under art")
        add(if (palette.isDark) "Dark paper" else "Light paper")
        if (spec.uppercaseHeadline) add("Uppercase headline")
        if (spec.printsMasthead) add("Prints masthead")
        if (spec.outlinedChips) add("Outlined chips")
        if (spec.denseHeadline) add("Dense headline")
    }
    Surface(
        shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("poster_theme_detail")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${spec.id.label} · ${family} $weight",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when (type.display) {
                        PosterFontFamily.SERIF -> "Headlines are set in a serif; labels stay sans."
                        PosterFontFamily.SANS -> "Everything is set in a sans."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaletteSwatch("Paper", palette.paper, Modifier.weight(1f))
                PaletteSwatch("Ink", palette.ink, Modifier.weight(1f))
                PaletteSwatch("Accent", palette.accent, Modifier.weight(1f))
                PaletteSwatch("Panel", palette.panel, Modifier.weight(1f))
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                traits.forEach { trait ->
                    Surface(
                        shape = ExpressiveShapes.full,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = trait,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * The paper picker: the theme's own colour first, then the shared swatches.
 *
 * The auto swatch is drawn in the theme's paper rather than the current one, so
 * "theme paper" stays recognisable after a tone or another swatch has changed
 * the page. A selected swatch is ringed and ticked; the tick uses the readable
 * ink for that swatch, not a fixed white that disappears on cream.
 */
@Composable
private fun PosterBackgroundSwatchRow(
    themeBackground: Color,
    selected: Long?,
    onSelect: (Long?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PosterSurfaceSwatch(
            color = themeBackground,
            isSelected = selected == null,
            onClick = { onSelect(null) },
            label = "Theme paper",
            modifier = Modifier.testTag("poster_background_auto")
        )
        PosterBackgroundSwatches.forEachIndexed { index, argb ->
            PosterSurfaceSwatch(
                color = Color(argb),
                isSelected = selected == argb,
                onClick = { onSelect(argb) },
                label = "Poster background colour ${index + 1}",
                modifier = Modifier.testTag("poster_background_$index")
            )
        }
    }
}

@Composable
private fun PosterSurfaceSwatch(
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(44.dp)
            .semantics {
                selected = isSelected
                contentDescription = label
                role = Role.RadioButton
            },
        shape = CircleShape,
        color = color,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            }
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isSelected) {
                Icon(
                    imageVector = AppVectorIcons.Done,
                    contentDescription = null,
                    tint = readableInk(color),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PaletteSwatch(label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .background(color, CircleShape)
                // A hairline keeps a dark paper or a pale ink visible against
                // the card it sits on; a bare circle vanished into a matching
                // surface on some themes.
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .then(
                    Modifier.semantics {
                        // The swatch is decorative beside its printed name; the
                        // name carries the meaning for TalkBack.
                        contentDescription = "$label colour"
                    }
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * One selectable look: its miniature, its name and one line on what it does.
 *
 * Theme and layout cards are the same surface, border rule and selected ring,
 * differing only in the schematic drawn inside the well at the top. The
 * selected ring comes from one place so a change to it lands on both grids.
 */
@Composable
private fun LookCard(
    label: String,
    blurb: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    schematic: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxHeight()
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            },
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
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLowest,
                        RoundedCornerShape(ExpressiveShapes.MediumCorner)
                    ),
                contentAlignment = Alignment.Center
            ) {
                schematic()
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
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
                    // Three lines: two cut the Cinematic and Zine blurbs mid-word
                    // at card width, and a truncated explanation of the theme
                    // being chosen is worse than a taller card.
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
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = paper,
            cornerRadius = CornerRadius(ExpressiveShapes.ExtraSmallCorner.toPx())
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.28f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(ExpressiveShapes.ExtraSmallCorner.toPx()),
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
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = paper,
            cornerRadius = CornerRadius(ExpressiveShapes.ExtraSmallCorner.toPx())
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.28f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, size.height),
            cornerRadius = CornerRadius(ExpressiveShapes.ExtraSmallCorner.toPx()),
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
        cornerRadius = CornerRadius(ExpressiveShapes.ExtraSmallCorner.toPx())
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
            cornerRadius = CornerRadius(ExpressiveShapes.ExtraSmallCorner.toPx())
        )
    }
}
