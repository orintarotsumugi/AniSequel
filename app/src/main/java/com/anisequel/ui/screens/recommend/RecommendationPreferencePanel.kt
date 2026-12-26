package com.anisequel.ui.screens.recommend

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.domain.recommend.DatasetAnime
import com.anisequel.domain.recommend.RecommendationFilterOptions
import com.anisequel.domain.recommend.RecommendationMode
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.cards.PosterPlaceholder
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The choosing half of the recommendation page: mode, seed, genres and tags.
 *
 * A `LazyListScope` extension for the same reason the Info page's list is one — the
 * screen owns *when* the page shows preferences and results, this owns *what* the
 * preference section contains. Adding a category is a change here; retiming the
 * page's states is a change there.
 *
 * Genre and tag chips are the reader's selection list, the similarity target in
 * taste mode, and a narrowing in seed and library modes. They are one set on
 * purpose: two lists would let a profile say "recommend me Action" while a filter
 * said "only Comedy".
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.recommendationChoiceItems(
    state: RecommendationUiState,
    options: RecommendationFilterOptions,
    onModeSelected: (RecommendationMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSeed: (DatasetAnime) -> Unit,
    onClearSeed: () -> Unit,
    onToggleGenre: (String) -> Unit,
    onToggleExcludedGenre: (String) -> Unit,
    onClearGenres: () -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleExcludedTag: (String) -> Unit,
    onClearTags: () -> Unit
) {
    item(key = "mode", contentType = "recommendation_controls") {
        RecommendationSectionCard(
            title = "Start from",
            subtitle = "One title you like, genres you pick, or the AniList library you already keep."
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecommendationMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.profile.mode == mode,
                        onClick = { onModeSelected(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("recommendation_mode_${mode.name.lowercase()}")
                    )
                }
            }
        }
    }

    if (state.profile.mode == RecommendationMode.LIBRARY) {
        item(key = "library", contentType = "recommendation_controls") {
            RecommendationSectionCard(
                title = "Your library is the profile",
                subtitle = "AniSequel reads the scores, statuses, genres and tags already on your " +
                    "AniList list, then ranks AniList's catalogue on this device. No other " +
                    "recommendation service is called."
            ) {
                Text(
                    text = "Signed out, this mode asks you to sign in. Genres and tags below " +
                        "still narrow the result if you want to steer it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("recommendation_library_note")
                )
            }
        }
    }

    if (state.profile.mode == RecommendationMode.SEED) {
        item(key = "seed", contentType = "recommendation_controls") {
            SeedSection(
                seed = state.profile.seed,
                loadingSeedId = state.loadingSeedId,
                query = state.searchQuery,
                searchState = state.seedSearch,
                onQueryChange = onSearchQueryChange,
                onSelect = onSelectSeed,
                onClear = onClearSeed
            )
        }
    }

    item(key = "genres", contentType = "recommendation_controls") {
        // Genres get the same search field as tags: AniList exposes enough of
        // them that a wall of chips was the control readers scrolled past. The
        // exclusion half stays, because "not this genre" is a real preference.
        SearchableChipSection(
            title = "Genres",
            subtitle = if (state.profile.mode == RecommendationMode.LIBRARY) {
                "Optional: selected genres narrow the library-derived list."
            } else {
                "Any selected genre matches. The search narrows the chip list."
            },
            allOptions = options.genres,
            selected = state.profile.genres,
            excluded = state.profile.excludedGenres,
            onToggle = onToggleGenre,
            onToggleExcluded = onToggleExcludedGenre,
            onClear = onClearGenres,
            searchHint = "Search genres",
            testTagPrefix = "recommendation_genre"
        )
    }

    item(key = "tags", contentType = "recommendation_controls") {
        SearchableChipSection(
            title = "Tags",
            subtitle = if (state.profile.mode == RecommendationMode.LIBRARY) {
                "Optional: selected tags narrow the library-derived list."
            } else {
                "Tags are 40% of the match score — the colour of a show, not just its category."
            },
            allOptions = options.tags,
            selected = state.profile.tags,
            excluded = state.profile.excludedTags,
            onToggle = onToggleTag,
            onToggleExcluded = onToggleExcludedTag,
            onClear = onClearTags,
            searchHint = "Search tags",
            testTagPrefix = "recommendation_tag"
        )
    }
}

@Composable
private fun SeedSection(
    seed: DatasetAnime?,
    loadingSeedId: Int?,
    query: String,
    searchState: RecommendationSeedSearchState,
    onQueryChange: (String) -> Unit,
    onSelect: (DatasetAnime) -> Unit,
    onClear: () -> Unit
) {
    RecommendationSectionCard(
        title = "Anime",
        subtitle = if (seed != null) {
            "Recommendations are measured against this title's AniList genres and tags."
        } else {
            "Search AniList for the title to start from."
        },
        onClear = if (seed != null) onClear else null
    ) {
        when {
            loadingSeedId != null -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recommendation_seed_loading")
            ) {
                com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator(
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Loading that title's AniList record…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            seed != null -> SelectedSeedCard(seed = seed)

            else -> Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text("Search anime") },
                    singleLine = true,
                    leadingIcon = {
                        Icon(
                            imageVector = AppVectorIcons.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recommendation_seed_search")
                )
                if (query.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    when (searchState) {
                        RecommendationSeedSearchState.Searching -> Text(
                            text = "Searching AniList…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        RecommendationSeedSearchState.Empty -> SectionNote("No AniList titles match that search.")

                        is RecommendationSeedSearchState.Failed -> SectionNote(searchState.message)

                        is RecommendationSeedSearchState.Results -> Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            searchState.items.take(6).forEach { anime ->
                                SeedSearchRow(anime = anime, onSelect = { onSelect(anime) })
                            }
                        }

                        RecommendationSeedSearchState.Idle -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedSeedCard(seed: DatasetAnime) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recommendation_selected_seed"),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(80.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
        ) {
            PosterPlaceholder(title = seed.displayTitle, modifier = Modifier.fillMaxSize())
            AsyncImage(
                model = seed.poster(),
                contentDescription = seed.displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = seed.displayTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = seed.genres.take(4).joinToString(" · ").ifEmpty { "No genres recorded" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${seed.tags.size} tags in AniList's records",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SeedSearchRow(anime: DatasetAnime, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
            .clickable(onClick = onSelect)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("recommendation_seed_result"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = anime.displayTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(
                    anime.type?.uppercase(),
                    anime.seasonYear?.toString(),
                    anime.score?.let { "${it.toInt()} score" }
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = AppVectorIcons.SequelArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * A card around one category.
 *
 * The Clear action appears only when there is something to clear — a Reset beside
 * an untouched category is a control that promises to do nothing, which is the
 * same rule the filter sheet's own Reset follows.
 */
@Composable
internal fun RecommendationSectionCard(
    title: String,
    subtitle: String? = null,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (onClear != null) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecommendationChipGroup(
    options: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
    /** Display only. The selected value and its test tag stay the AniList enum. */
    labelFor: (String) -> String = { it }
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option in selected,
                onClick = { onToggle(option) },
                label = { Text(labelFor(option)) },
                leadingIcon = if (option in selected) {
                    {
                        Icon(
                            imageVector = AppVectorIcons.Done,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.testTag("${testTagPrefix}_$option")
            )
        }
    }
}

/** The exclude half of a category: same options, opposite meaning. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExcludeChips(
    options: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    label: String,
    testTagPrefix: String
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    Spacer(modifier = Modifier.height(6.dp))
    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.testTag("${testTagPrefix}_toggle")
    ) {
        Text(if (expanded) "Hide $label" else "$label${if (selected.isEmpty()) "" else " (${selected.size})"}")
    }
    if (expanded) {
        RecommendationChipGroup(
            options = options,
            selected = selected,
            onToggle = onToggle,
            testTagPrefix = testTagPrefix
        )
    }
}

@Composable
internal fun SectionNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

/**
 * A category with more values than a card can draw: tags, studios.
 *
 * The search field narrows the *chips*, not the request — the request already
 * carries whatever is selected. Selected values always stay visible, because a
 * chip that scrolls out of the search results while remaining active is a filter
 * the reader can no longer see or remove.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchableChipSection(
    title: String,
    subtitle: String,
    allOptions: List<String>,
    selected: Set<String>,
    excluded: Set<String>,
    onToggle: (String) -> Unit,
    onToggleExcluded: (String) -> Unit,
    onClear: () -> Unit,
    searchHint: String,
    testTagPrefix: String,
    /** Studios have no exclusion half: "not this studio" is not a preference this screen offers. */
    showExclusion: Boolean = true
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matching = remember(allOptions, query) {
        if (query.isBlank()) {
            allOptions
        } else {
            allOptions.filter { it.contains(query.trim(), ignoreCase = true) }
        }
    }
    val visible = remember(matching, selected) {
        val pinned = matching.filter { it in selected }
        val rest = matching.filterNot { it in selected }
        pinned + rest.take((MAX_VISIBLE_OPTIONS - pinned.size).coerceAtLeast(0))
    }

    RecommendationSectionCard(
        title = title,
        subtitle = subtitle,
        onClear = if (selected.isNotEmpty() || excluded.isNotEmpty()) onClear else null
    ) {
        if (allOptions.isEmpty()) {
            SectionNote("AniList has not reported these yet.")
            return@RecommendationSectionCard
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(searchHint) },
            singleLine = true,
            leadingIcon = {
                Icon(
                    imageVector = AppVectorIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_search")
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (visible.isEmpty()) {
            SectionNote("Nothing matches \"$query\".")
        } else {
            RecommendationChipGroup(
                options = visible,
                selected = selected,
                onToggle = onToggle,
                testTagPrefix = testTagPrefix
            )
            if (matching.size > visible.size) {
                SectionNote("Showing ${visible.size} of ${matching.size}. Search to narrow the list.")
            }
        }
        if (showExclusion) {
            ExcludeChips(
                options = matching.take(MAX_VISIBLE_OPTIONS),
                selected = excluded,
                onToggle = onToggleExcluded,
                label = "Exclude",
                testTagPrefix = "${testTagPrefix}_exclude"
            )
        }
    }
}

/** How many chips a long category draws before the search field takes over. */
internal const val MAX_VISIBLE_OPTIONS = 36
