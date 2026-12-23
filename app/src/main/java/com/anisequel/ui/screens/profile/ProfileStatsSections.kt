/*
 * Adapted from Dantotsu (https://github.com/itsmechinmoy/Dantotsu) by
 * itsmechinmoy (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-23: adapted the additional Years and People section groups
 * and the Anime/Manga plus Count/Hours-or-Chapters/Mean Score filter rows from
 * `profile/StatsFragment.kt`. Reimplemented with AniSequel's Material 3
 * Expressive chips; kept the existing Overview/Genres/Tags labels, counts and
 * test tags, and added radio semantics to the single-choice rows.
 *
 * Changes on 2026-12-23 (Stats redesign): replaced the chip filter rows with
 * icon-bearing Material 3 Expressive segmented selectors, gave every section an
 * icon, and moved the selection springs and colour transitions into the shared
 * draw-phase/token helpers. The existing labels, touch-target heights, radio
 * semantics and test tags are preserved. No upstream Compose code was copied.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.StatsMediaType
import com.anisequel.domain.usecase.StatsMetric
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.rememberStateColor
import java.util.Locale

/**
 * The five groups the Stats tab is read in.
 *
 * Those are AniSequel's Overview/Genres/Tags plus the Years and People sections
 * from Dantotsu's Stats screen (see THIRD_PARTY_NOTICES.md); Genres and Tags stay
 * separate here where Dantotsu combines them.
 *
 * ## Why this exists rather than one long scroll
 *
 * The tab stacked ten cards into a single column, and two of them are not like the
 * others: a genre chart runs to twenty-odd rows and a tag chart to sixty, because
 * AniList tags every entry with everything it is. So the answer to "what genres do
 * I actually watch" - the most interesting thing on the tab - sat below three
 * phone screens of year, country and episode bands, and the tag table sat below
 * that. Nothing on the page said either was there.
 *
 * Splitting them is not only tidier: the Overview keeps the distributions a reader
 * scans in one pass (score, status, format, country, years, episodes), and the two
 * long tail charts get a screen each, where their length is the whole point rather
 * than something to scroll past. It is also the arrangement the client this was
 * built from uses, and the counts on the chips say whether a section is worth
 * opening before it costs a tap - "Tags (0)" is an answer.
 *
 * The selection is held by the screen rather than by [ProfileStatsTab], because
 * the profile disposes the tab it switches away from: a section remembered here
 * would reset to Overview every time somebody looked at their Activity and came
 * back, which is exactly the bug the Library page's remembered filter was fixed for.
 */
enum class StatsSection(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", AppVectorIcons.StatSummary),
    GENRES("Genres", AppVectorIcons.StatGenre),
    TAGS("Tags", AppVectorIcons.Tag),
    YEARS("Years", AppVectorIcons.StatReleaseYear),
    PEOPLE("People", AppVectorIcons.FavouriteStaff)
}

/**
 * The Type (Anime/Manga) and View (Count/Hours-or-Chapters/Mean Score) filters.
 *
 * Same two controls as Dantotsu's Stats screen, but rendered with AniSequel's
 * Material 3 Expressive segmented surfaces: two large media capsules with their
 * own glyphs, and three stacked metric segments so the active metric reads at a
 * glance even with the font size raised. Radio semantics are explicit because
 * exactly one option is active in each row.
 */
@Composable
fun StatsFilters(
    selectedMedia: StatsMediaType,
    selectedMetric: StatsMetric,
    onSelectMedia: (StatsMediaType) -> Unit,
    onSelectMetric: (StatsMetric) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .testTag("stats_filters"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatsSelectorRow(
            options = StatsMediaType.entries.map { option ->
                StatsSelectorOption(
                    label = option.label,
                    icon = when (option) {
                        StatsMediaType.ANIME -> AppVectorIcons.FavouriteAnime
                        StatsMediaType.MANGA -> AppVectorIcons.FavouriteManga
                    },
                    selected = option == selectedMedia,
                    testTag = "stats_media_${option.name.lowercase(Locale.ROOT)}",
                    onClick = { onSelectMedia(option) }
                )
            },
            testTag = "stats_media_filter",
            minHeight = 52.dp
        )

        StatsSelectorRow(
            options = StatsMetric.entries.map { option ->
                StatsSelectorOption(
                    label = option.label(selectedMedia),
                    icon = when (option) {
                        StatsMetric.COUNT -> AppVectorIcons.List
                        StatsMetric.TIME -> if (selectedMedia == StatsMediaType.ANIME) {
                            AppVectorIcons.StatEpisodeCount
                        } else {
                            AppVectorIcons.ChapterProgress
                        }
                        StatsMetric.MEAN_SCORE -> AppVectorIcons.StatScore
                    },
                    selected = option == selectedMetric,
                    testTag = "stats_metric_${option.name.lowercase(Locale.ROOT)}",
                    onClick = { onSelectMetric(option) }
                )
            },
            testTag = "stats_metric_filter",
            minHeight = 60.dp,
            stacked = true
        )
    }
}

private data class StatsSelectorOption(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * One capsule track holding the mutually exclusive options.
 *
 * Every segment animates the decision (not the scheme role) with
 * [rememberStateColor], scales in the draw phase and uses the shared press
 * spring. The track grows with its tallest segment through `IntrinsicSize.Min`
 * so enlarged text cannot be clipped by a fixed height.
 */
@Composable
private fun StatsSelectorRow(
    options: List<StatsSelectorOption>,
    testTag: String,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    stacked: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(IntrinsicSize.Min)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(4.dp)
            .selectableGroup()
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { option ->
            val interactionSource = remember { MutableInteractionSource() }
            val container = rememberStateColor(
                active = option.selected,
                whenInactive = Color.Transparent,
                whenActive = MaterialTheme.colorScheme.primaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "stats_selector_container_${option.testTag}"
            )
            val content = rememberStateColor(
                active = option.selected,
                whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
                whenActive = MaterialTheme.colorScheme.onPrimaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "stats_selector_content_${option.testTag}"
            )
            val scale = animateFloatAsState(
                targetValue = if (option.selected) 1f else 0.94f,
                animationSpec = ExpressiveMotion.SelectionScale,
                label = "stats_selector_scale_${option.testTag}"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = minHeight)
                    .fillMaxHeight()
                    .bouncyPress(
                        pressedScale = 0.94f,
                        interactionSource = interactionSource
                    )
                    .graphicsLayer {
                        val current = scale.value
                        scaleX = current
                        scaleY = current
                    }
                    .clip(ExpressiveShapes.pillSoft)
                    .background(container)
                    .selectable(
                        selected = option.selected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.RadioButton
                    ) {
                        // Tapping the active option is a no-op; buzzing and
                        // firing the callback again re-triggers work for a
                        // choice that cannot change.
                        if (!option.selected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            option.onClick()
                        }
                    }
                    .testTag(option.testTag),
                contentAlignment = Alignment.Center
            ) {
                if (stacked) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = content,
                            fontWeight = if (option.selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            lineHeight = MaterialTheme.typography.labelLarge.lineHeight * 1.05f
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = option.icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = content,
                            fontWeight = if (option.selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * The section selector.
 *
 * A scrolling row rather than a `Row`, for the reason the Library's filter chips
 * are one: the three labels carry counts, and "Overview · Genres (24) · Tags (61)"
 * needs about 330dp of a 360dp phone before the user turns their font size up.
 * Laid out edge to edge, the chip that overflowed was simply unreachable - which is
 * the one failure a two-word control must not have, because there is no other way
 * to reach what is behind it.
 */
@Composable
fun StatsSectionRow(
    selected: StatsSection,
    genreCount: Int,
    tagCount: Int,
    onSelect: (StatsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val selectedIndex = StatsSection.entries.indexOf(selected)
    // A restored selection can sit off the right edge (font scale, narrow
    // phone); scroll it back into view so the active section is always visible.
    LaunchedEffect(selected) {
        if (selectedIndex >= 0 &&
            listState.layoutInfo.visibleItemsInfo.none { it.index == selectedIndex }
        ) {
            listState.animateScrollToItem(selectedIndex)
        }
    }
    LazyRow(
        state = listState,
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .selectableGroup()
            .testTag("stats_sections"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // Mirrors the tab's own list padding, so the first chip lines up with the
        // Summary card beneath it rather than sitting 16dp off it.
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        items(StatsSection.entries, key = { it.name }) { option ->
            val isSelected = option == selected
            val interactionSource = remember { MutableInteractionSource() }
            val container = rememberStateColor(
                active = isSelected,
                whenInactive = MaterialTheme.colorScheme.surfaceContainerHigh,
                whenActive = MaterialTheme.colorScheme.primaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "stats_section_container_${option.name}"
            )
            val content = rememberStateColor(
                active = isSelected,
                whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
                whenActive = MaterialTheme.colorScheme.onPrimaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "stats_section_content_${option.name}"
            )
            val scale = animateFloatAsState(
                targetValue = if (isSelected) 1f else 0.95f,
                animationSpec = ExpressiveMotion.SelectionScale,
                label = "stats_section_scale_${option.name}"
            )
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .bouncyPress(
                        pressedScale = 0.94f,
                        interactionSource = interactionSource
                    )
                    .graphicsLayer {
                        val current = scale.value
                        scaleX = current
                        scaleY = current
                    }
                    .clip(ExpressiveShapes.pill)
                    .background(container)
                    .selectable(
                        selected = isSelected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.RadioButton
                    ) {
                        if (!isSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(option)
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("stats_section_${option.name.lowercase(Locale.ROOT)}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    // The count is only on the two sections that can be empty. "Overview
                    // (8)" would be a count of cards, which is a fact about the layout
                    // rather than about the person.
                    text = when (option) {
                        StatsSection.GENRES -> "${option.label} ($genreCount)"
                        StatsSection.TAGS -> "${option.label} ($tagCount)"
                        else -> option.label
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
