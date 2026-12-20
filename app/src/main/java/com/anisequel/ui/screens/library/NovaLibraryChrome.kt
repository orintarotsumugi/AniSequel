package com.anisequel.ui.screens.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.ProfileAvatarButton
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.screens.nova.NovaSearchRow
import com.anisequel.ui.screens.profile.LibraryFilter
import com.anisequel.ui.screens.profile.LibrarySort
import com.anisequel.ui.screens.profile.LibraryType

/**
 * The fixed part of the new Library: the shelf header, the search and filter
 * controls, the active sort row and the status pills.
 *
 * Split out of [NovaLibraryScreen] so that file stays the page's state machine.
 * Nothing here owns data: every control reports, and the screen writes.
 */
@Composable
internal fun NovaLibraryHeader(
    isManga: Boolean,
    scopedSize: Int,
    username: String?,
    avatarUrl: String?,
    searchOpen: Boolean,
    type: LibraryType,
    animeCount: Int,
    mangaCount: Int,
    isLoadingManga: Boolean,
    /** Whether the anime half is still on the wire - the counts say nothing yet. */
    isLoadingAnime: Boolean,
    activeFilterCount: Int,
    scopedError: String? = null,
    onSearchOpenChange: (Boolean) -> Unit,
    onOpenFilters: () -> Unit,
    onOpenProfile: () -> Unit,
    onSelectType: (LibraryType) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    NovaSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        tonalElevation = true
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatarButton(
                    avatarUrl = avatarUrl,
                    enabled = true,
                    onClick = onOpenProfile,
                    testTag = "nova_library_profile_button"
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isManga) "Manga List" else "Anime List",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = librarySubtitle(
                            size = scopedSize,
                            username = username,
                            loading = scopedLibraryLoading(
                                isManga = isManga,
                                isLoadingManga = isLoadingManga,
                                isLoadingAnime = isLoadingAnime
                            ),
                            error = scopedError
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSearchOpenChange(!searchOpen)
                    },
                    // 48dp, not 38: this is a bare icon button in a header full
                    // of other targets, and the platform's minimum is what makes
                    // it findable without aiming. The glyph stays 19dp.
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (searchOpen) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            }
                        )
                        .testTag("nova_library_search_toggle")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Search,
                        contentDescription = if (searchOpen) "Close search" else "Search this list",
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenFilters()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (activeFilterCount > 0) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    Color.Transparent
                                }
                            )
                            .testTag("nova_library_filter_toggle")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Filter,
                            contentDescription = if (activeFilterCount > 0) {
                                "Filter and sort this list, $activeFilterCount active"
                            } else {
                                "Filter and sort this list"
                            },
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    if (activeFilterCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .heightIn(min = 18.dp)
                                .clip(ExpressiveShapes.pill)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeFilterCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            NovaTypeSwitch(
                type = type,
                animeCount = animeCount,
                mangaCount = mangaCount,
                isLoadingManga = isLoadingManga,
                isLoadingAnime = isLoadingAnime,
                onSelect = onSelectType
            )
        }
    }
}

private fun librarySubtitle(
    size: Int,
    username: String?,
    loading: Boolean,
    error: String?
): String = buildString {
    // "0 titles" is the one thing this line must never say while a fetch is in
    // flight, and it is just as false after a failed fetch. Failure is an answer
    // about the request, not a count of the list.
    when {
        loading -> append("Loading your list")
        error != null && size == 0 -> append("Couldn't load this list")
        else -> {
            append(size)
            append(if (size == 1) " title" else " titles")
        }
    }
    username?.takeIf { it.isNotBlank() }?.let {
        append(" · @")
        append(it)
    }
}

/** The search field, the active sort row and the status pills. */
@Composable
internal fun NovaLibraryTools(
    isManga: Boolean,
    searchOpen: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    sort: LibrarySort,
    sortAscending: Boolean,
    onToggleDirection: () -> Unit,
    filter: LibraryFilter,
    counts: Map<LibraryFilter, Int>,
    /** False while the scoped half is still downloading: the counts are not answers. */
    countsKnown: Boolean,
    onChooseFilter: (LibraryFilter) -> Unit
) {
    AnimatedVisibility(
        visible = searchOpen,
        enter = fadeIn(ExpressiveMotion.FastEffects) +
            expandVertically(ExpressiveMotion.FastSpatialSize),
        exit = fadeOut(ExpressiveMotion.FastEffects) +
            shrinkVertically(ExpressiveMotion.FastSpatialSize)
    ) {
        NovaSearchRow(
            query = query,
            onQueryChange = onQueryChange,
            onOpenFilter = onOpenFilters,
            placeholder = if (isManga) "Search your manga" else "Search your anime",
            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExpressiveStateChip(
            label = sortLabel(sort, ascending = sortAscending),
            selected = true,
            onClick = onOpenFilters,
            minTouchTargetHeight = 36.dp,
            modifier = Modifier.testTag("nova_library_sort_summary")
        )
        if (sort.isDirectional) {
            ExpressiveStateChip(
                label = if (sortAscending) "Ascending ↑" else "Descending ↓",
                selected = false,
                onClick = onToggleDirection,
                minTouchTargetHeight = 36.dp,
                modifier = Modifier.testTag("nova_library_sort_direction")
            )
        }
    }

    // `libraryCounts` omits empty buckets on purpose, so a known count map is
    // not a reason to draw every status as (0). Keep All, the active status (so
    // the reader can leave it) and only buckets that actually exist; while the
    // scope is still downloading all options stay reachable with an unknown dash.
    val options = remember(counts, countsKnown, filter) {
        if (!countsKnown) {
            LibraryFilter.entries
        } else {
            LibraryFilter.entries.filter { option ->
                option == LibraryFilter.ALL ||
                    option == filter ||
                    counts.containsKey(option)
            }
        }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items(
            items = options,
            key = { it.name },
            contentType = { "filter" }
        ) { option ->
            NovaFilterPill(
                label = option.labelFor(isManga),
                count = counts[option],
                countKnown = countsKnown,
                selected = option == filter,
                onClick = { onChooseFilter(option) },
                testTag = "nova_library_filter_${option.name.lowercase(java.util.Locale.ROOT)}"
            )
        }
    }
}

private fun sortLabel(
    option: LibrarySort,
    ascending: Boolean
): String = when {
    !option.isDirectional -> "Sort · ${option.label}"
    ascending -> "Sort · ${option.label} ↑"
    else -> "Sort · ${option.label} ↓"
}

/** Anime/Manga, as the two-way switch the new look uses instead of an "All" bucket. */
@Composable
private fun NovaTypeSwitch(
    type: LibraryType,
    animeCount: Int,
    mangaCount: Int,
    isLoadingManga: Boolean,
    isLoadingAnime: Boolean,
    onSelect: (LibraryType) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp)
    ) {
        listOf(
            LibraryType.ANIME to animeCount,
            LibraryType.MANGA to mangaCount
        ).forEach { (option, count) ->
            val selected = option == type
            // A half that is still downloading has no count to print. It used to
            // print 0 in a badge beside the word "Loading", which is both a
            // contradiction and the number a reader is least able to trust.
            val loading = scopedLibraryLoading(
                isManga = option == LibraryType.MANGA,
                isLoadingManga = isLoadingManga,
                isLoadingAnime = isLoadingAnime
            )
            // Both roles of the pill on one progress.
            //
            // The fill eased between its two roles while the word jumped at the
            // first frame, so for the length of the fade the label was already
            // `onPrimary` on a half-painted transparent background - the one
            // moment on the page where the text and the thing under it are not a
            // pair the scheme designed, and the contrast dip is exactly the
            // failure `rememberStateColor` documents. Two roles of one control
            // travel as a proportion of their two designed pairs, not on separate
            // clocks.
            val progress by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "nova_type_progress"
            )
            val container = lerp(Color.Transparent, MaterialTheme.colorScheme.primary, progress)
            val content = lerp(
                MaterialTheme.colorScheme.onSurfaceVariant,
                MaterialTheme.colorScheme.onPrimary,
                progress
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(container)
                    // One of two mutually exclusive types: a radio, not a pair
                    // of unrelated buttons. The minimum height is what keeps the
                    // control above the platform's touch target even though the
                    // icon and label together are only about 20dp. The selected
                    // flag is what makes the role a fact rather than a label:
                    // TalkBack announces "selected" for the active half.
                    .semantics {
                        this.selected = option == type
                        if (loading) stateDescription = "Loading"
                    }
                    .clickable(role = Role.RadioButton) { onSelect(option) }
                    .padding(vertical = 8.dp)
                    .testTag("nova_library_type_${option.name.lowercase(java.util.Locale.ROOT)}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (option == LibraryType.MANGA) {
                        AppVectorIcons.SourceBook
                    } else {
                        AppVectorIcons.Tv
                    },
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    // The label stays the type's name while the half downloads;
                    // loading is announced through stateDescription and the hidden
                    // count badge instead of renaming the control to "Loading".
                    text = if (option == LibraryType.MANGA) "Manga" else "Anime",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TypeCountBadge(
                    count = count,
                    visible = !loading,
                    selected = selected,
                    content = content
                )
            }
        }
    }
}

/**
 * The count chip inside a type half.
 *
 * Extracted from [NovaTypeSwitch] because it is the one part of that switch a loading
 * half leaves out, and writing the omission inline pushed the composable over
 * CodeFactor's complexity line - which fails the pull request's check rather than
 * warning about it.
 */
@Composable
private fun TypeCountBadge(
    count: Int,
    visible: Boolean,
    selected: Boolean,
    content: Color
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(ExpressiveMotion.FastEffects) +
            expandHorizontally(ExpressiveMotion.FastSpatialSize),
        exit = fadeOut(ExpressiveMotion.FastEffects) +
            shrinkHorizontally(ExpressiveMotion.FastSpatialSize)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(ExpressiveShapes.pill)
                    .background(content.copy(alpha = if (selected) 0.18f else 0.10f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = content,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Whether the half of the list the page is showing is still downloading.
 *
 * Named because "the count is not known yet" is asked in three places (the subtitle,
 * the type switch and the status pills), and an inline `if` at each of them took two
 * composables past CodeFactor's complexity line.
 */
internal fun scopedLibraryLoading(
    isManga: Boolean,
    isLoadingManga: Boolean,
    isLoadingAnime: Boolean
): Boolean = if (isManga) isLoadingManga else isLoadingAnime

/** One status bucket, with the count over the *whole* type scope rather than the narrowed set. */
@Composable
private fun NovaFilterPill(
    label: String,
    count: Int?,
    countKnown: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    // Same one-progress rule as the type switch above: a filter that is half
    // selected must not have its label already sitting on the destination ink.
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "nova_filter_progress"
    )
    val container = lerp(
        MaterialTheme.colorScheme.surfaceContainerHigh,
        MaterialTheme.colorScheme.primaryContainer,
        progress
    )
    val content = lerp(
        MaterialTheme.colorScheme.onSurfaceVariant,
        MaterialTheme.colorScheme.onPrimaryContainer,
        progress
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clip(ExpressiveShapes.pill)
            .background(container)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            }
            .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .heightIn(min = 22.dp)
                .clip(ExpressiveShapes.pill)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    } else {
                        content.copy(alpha = 0.12f)
                    }
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                // An em dash, not a zero: every pill reading (0) over a list that
                // had not arrived yet was the app claiming to have counted a
                // library it was still downloading. A known missing bucket is a
                // real zero; an unknown count stays a dash.
                text = when {
                    !countKnown -> "–"
                    count == null -> "0"
                    else -> count.toString()
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
                maxLines = 1
            )
        }
    }
}
