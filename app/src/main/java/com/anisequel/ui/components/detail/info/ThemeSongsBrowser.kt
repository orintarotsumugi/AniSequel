package com.anisequel.ui.components.detail.info

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemeKind
import com.anisequel.data.model.ThemePlaybackSelection
import com.anisequel.data.model.ofKind
import com.anisequel.data.model.playbackSelection
import com.anisequel.data.model.resolveThemeKindFilter
import com.anisequel.data.model.themeSongsSummary
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal

/**
 * Every theme of the title, browsable: the section's "See all" destination.
 *
 * ## Why a sheet and not a route
 *
 * The title page is a sheet hosted over the root navigation, not a NavHost
 * destination (see ThemeSongDetailSheet's note), so there is no route to
 * push. This is a full-height sheet in the person-profile pattern, with
 * its own back handling, and it reads as its own screen: header art,
 * counts, filters, grouped list. What it deliberately is not is a bigger
 * copy of the rail — the rail previews, this browses, groups and filters.
 *
 * Position is preserved across opening a theme and coming back because
 * the [androidx.compose.foundation.lazy.LazyListState] lives here, above
 * the detail sheet, and row keys are stable per theme. The filter choice
 * is saveable for the same reason the rail's tab is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemeSongsBrowserSheet(
    themes: List<AnimeTheme>,
    subjectKey: String,
    artworkUrl: String?,
    episodeCount: Int?,
    onPlay: (ThemePlaybackSelection) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberFullHeightSheetState()
    val dismissSheet = rememberSheetDismissal(sheetState, onDismiss)
    BackHandler { dismissSheet() }

    val context = LocalContext.current
    // Keyed on the title, not the list: a cache revalidation replaces the list
    // wholesale and used to clear the filter and close the detail sheet mid-use.
    var filter by rememberSaveable(subjectKey) { mutableStateOf<ThemeKind?>(null) }
    val resolvedFilter = resolveThemeKindFilter(filter, themes)
    var detailThemeId by remember(subjectKey) { mutableStateOf<String?>(null) }
    // Look the open theme up in the current list so refreshed metadata shows and
    // a disappearing theme closes the detail instead of showing a stale snapshot.
    val detailTheme = detailThemeId?.let { id -> themes.firstOrNull { it.detailIdentity() == id } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("theme_songs_browser_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            ThemeBrowserHeader(
                summary = themes.themeSongsSummary(),
                artworkUrl = artworkUrl,
                onClose = dismissSheet
            )

            // Filters. "All" is null; the saved choice resolves against the
            // kinds that exist, exactly as the rail's tab does. Scrollable for
            // the rail's reason: four chips with counts overflowed a phone's
            // width and the last one's label was cut with no way to reach it.
            val filterOptions: List<ThemeKind?> = listOf<ThemeKind?>(null) +
                ThemeKind.entries.filter { kind -> themes.any { it.type == kind } }
            val filterListState = rememberLazyListState()
            LaunchedEffect(resolvedFilter, filterOptions) {
                val index = filterOptions.indexOf(resolvedFilter).coerceAtLeast(0)
                if (filterListState.firstVisibleItemIndex != index) {
                    filterListState.animateScrollToItem(index)
                }
            }
            LazyRow(
                state = filterListState,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth()
                    .testTag("theme_browser_filters")
            ) {
                itemsIndexed(
                    items = filterOptions,
                    key = { _, kind ->
                        "theme_browser_filter_" + (kind?.apiType?.lowercase() ?: "all")
                    }
                ) { _, kind ->
                    if (kind == null) {
                        ThemeFilterChip(
                            label = "All",
                            count = themes.size,
                            selected = resolvedFilter == null,
                            testTag = "theme_browser_filter_all",
                            onClick = { filter = null }
                        )
                    } else {
                        ThemeFilterChip(
                            label = kindFilterLabel(kind),
                            count = themes.count { it.type == kind },
                            selected = resolvedFilter == kind,
                            testTag = "theme_browser_filter_" + kind.apiType.lowercase(),
                            onClick = { filter = kind }
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = resolvedFilter,
                transitionSpec = {
                    (fadeIn(ExpressiveMotion.FastEffects) togetherWith
                        fadeOut(ExpressiveMotion.FastEffects))
                        // The token spec, not the default: a bare `SizeTransform`
                        // springs the container on Material's own spec and keeps
                        // doing so under `INSTANT` — `ExpressiveButtons`' loading
                        // swap carries the same spec for the same reason.
                        .using(SizeTransform(clip = false) { _, _ ->
                            ExpressiveMotion.FastSpatialSize
                        })
                },
                label = "theme_browser_filter"
            ) { activeFilter ->
                val visible = themes.ofKind(activeFilter)
                // One list state per filter, inside the branch. A single state above
                // this let both layers of the crossfade drive one scroll position,
                // and the incoming list inherited the outgoing one's index - past
                // its own last item when the filter narrowed the themes.
                val listState = key(activeFilter) { rememberLazyListState() }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .align(Alignment.CenterHorizontally)
                        .fillMaxWidth()
                ) {
                    ThemeKind.entries.forEach { kind ->
                        val group = visible.filter { it.type == kind }
                        if (group.isNotEmpty()) {
                            item(key = "theme_browser_heading_${kind.apiType}") {
                                Text(
                                    text = kindGroupHeading(kind, group.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .padding(top = 10.dp, bottom = 2.dp)
                                        .testTag("theme_browser_heading_" + kind.apiType.lowercase())
                                )
                            }
                            itemsIndexed(
                                items = group,
                                key = { index, theme -> "theme_browser_${kind.apiType}_${theme.id ?: theme.label}#$index" }
                            ) { _, theme ->
                                ThemeBrowserRow(
                                    theme = theme,
                                    artworkUrl = artworkUrl,
                                    onOpen = { detailThemeId = theme.detailIdentity() },
                                    onPlay = {
                                        theme.preferredVersion?.let { version ->
                                            onPlay(
                                                theme.playbackSelection(
                                                    version = version,
                                                    artworkUrl = artworkUrl
                                                )
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                    item(key = "theme_browser_attribution") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 8.dp)
                        ) {
                            Text(
                                text = "Themes from AnimeThemes.moe",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    openExternalUrlOrCopy(
                                        context,
                                        themes.firstOrNull()?.sourceUrl ?: "https://animethemes.moe/"
                                    )
                                }
                            ) {
                                Text("Open on AnimeThemes")
                            }
                        }
                    }
                }
            }
        }
    }

    detailTheme?.let { theme ->
        ThemeSongDetailSheet(
            theme = theme,
            artworkUrl = artworkUrl,
            episodeCount = episodeCount,
            onPlay = onPlay,
            onDismiss = { detailThemeId = null }
        )
    }
}

@Composable
private fun ThemeBrowserHeader(
    summary: String,
    artworkUrl: String?,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
    ) {
        artworkUrl?.let { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.30f),
                        0.6f to Color.Transparent,
                        1f to MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.44f), CircleShape)
                .testTag("theme_browser_close")
        ) {
            Icon(
                imageVector = AppVectorIcons.Close,
                contentDescription = "Close theme songs",
                tint = Color.White
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Theme songs",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (summary.isNotBlank()) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * One browsable theme: thumb, identity, credit, coverage — and a play
 * button that plays the suggested source without opening the detail,
 * because a reader who tapped the circle already said what they want.
 * The row itself opens the detail, where the choice can be changed.
 */
@Composable
private fun ThemeBrowserRow(
    theme: AnimeTheme,
    artworkUrl: String?,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(ExpressiveShapes.large)
            .bouncyPress(pressedScale = 0.98f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${theme.kindLabel} details",
                onClick = onOpen
            )
            .semantics(mergeDescendants = true) {}
            .testTag("theme_browser_row_" + theme.label)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 92.dp, height = 58.dp)
                    .clip(ExpressiveShapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                artworkUrl?.let { art ->
                    AsyncImage(
                        model = art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Surface(
                    shape = ExpressiveShapes.pill,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                ) {
                    Text(
                        text = theme.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = theme.title ?: "Song not listed",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                theme.artistLine?.let { artist ->
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val meta = buildList {
                    theme.episodesSummary?.let { add("Ep $it") }
                    if (theme.versions.size > 1) {
                        add(if (theme.versions.size == 1) "1 version" else "${theme.versions.size} versions")
                    }
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (theme.hasSpoiler) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.TextSpoiler,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Spoiler",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (theme.isPlayable) {
                // The 40dp circle is the drawing; the 48dp box around it is the
                // target. Clicking the Surface itself made the smallest control
                // on the row also the one a thumb most often missed - and a miss
                // fell through to the card body, opening the detail instead of
                // playing. The press spring rides on the box so the circle
                // still squashes exactly as it drew.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .bouncyPress(pressedScale = 0.92f, interactionSource = playInteraction)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Play ${theme.kindLabel}",
                            onClick = onPlay
                        )
                        .testTag("theme_browser_play_" + theme.label),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppVectorIcons.Play,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(2.dp))
        }
    }
}

internal fun AnimeTheme.detailIdentity(): String = id?.toString() ?: label

private fun kindFilterLabel(kind: ThemeKind): String = when (kind) {
    ThemeKind.OPENING -> "Openings"
    ThemeKind.ENDING -> "Endings"
    ThemeKind.INSERT -> "Inserts"
}

private fun kindGroupHeading(kind: ThemeKind, count: Int): String = when (kind) {
    ThemeKind.OPENING -> if (count == 1) "Opening" else "Openings"
    ThemeKind.ENDING -> if (count == 1) "Ending" else "Endings"
    ThemeKind.INSERT -> if (count == 1) "Insert song" else "Insert songs"
}
