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
 */

package com.anisequel.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.StatsMediaType
import com.anisequel.domain.usecase.StatsMetric
import com.anisequel.ui.components.expressive.ExpressiveStateChip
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
enum class StatsSection(val label: String) {
    OVERVIEW("Overview"),
    GENRES("Genres"),
    TAGS("Tags"),
    YEARS("Years"),
    PEOPLE("People")
}

/**
 * The Type (Anime/Manga) and View (Count/Hours-or-Chapters/Mean Score) filters.
 *
 * Same two controls as Dantotsu's Stats screen, but rendered with AniSequel's
 * Material 3 Expressive chips. Radio semantics are explicit because exactly one
 * option is active in each row.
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
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().testTag("stats_media_filter"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            items(StatsMediaType.entries, key = { it.name }) { option ->
                ExpressiveStateChip(
                    label = option.label,
                    selected = option == selectedMedia,
                    onClick = { onSelectMedia(option) },
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    modifier = Modifier.testTag(
                        "stats_media_${option.name.lowercase(Locale.ROOT)}"
                    )
                )
            }
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth().testTag("stats_metric_filter"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            items(StatsMetric.entries, key = { it.name }) { option ->
                ExpressiveStateChip(
                    label = option.label(selectedMedia),
                    selected = option == selectedMetric,
                    onClick = { onSelectMetric(option) },
                    minTouchTargetHeight = 44.dp,
                    role = Role.RadioButton,
                    modifier = Modifier.testTag(
                        "stats_metric_${option.name.lowercase(Locale.ROOT)}"
                    )
                )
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
    LazyRow(
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .testTag("stats_sections"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // Mirrors the tab's own list padding, so the first chip lines up with the
        // Summary card beneath it rather than sitting 16dp off it.
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) {
        items(StatsSection.entries, key = { it.name }) { option ->
            ExpressiveStateChip(
                // The count is only on the two sections that can be empty. "Overview
                // (8)" would be a count of cards, which is a fact about the layout
                // rather than about the person.
                label = when (option) {
                    StatsSection.GENRES -> "${option.label} ($genreCount)"
                    StatsSection.TAGS -> "${option.label} ($tagCount)"
                    else -> option.label
                },
                selected = option == selected,
                onClick = { onSelect(option) },
                // 44dp, not the chip's own ~30dp: this row is the only way into the
                // sections, and a mis-tap on a phone held in one hand leaves the
                // reader on a screen they believe they asked to leave.
                minTouchTargetHeight = 44.dp,
                role = Role.RadioButton,
                modifier = Modifier.testTag("stats_section_${option.name.lowercase(Locale.ROOT)}")
            )
        }
    }
}
