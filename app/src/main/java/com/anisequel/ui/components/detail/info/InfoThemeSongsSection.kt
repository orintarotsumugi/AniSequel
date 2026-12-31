package com.anisequel.ui.components.detail.info

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.rememberShapeMorphProgress

/**
 * "Theme Songs": the one row on the title page fed by a second service.
 *
 * The data comes from AnimeThemes (see AnimeThemesApi); everything about
 * its absence is handled above this composable, which draws only a
 * non-empty list. That split is deliberate: a section that renders its own
 * spinner would need the page to give it a LazyColumn slot before it knows
 * whether it has anything to show, and an empty slot still costs the page
 * 14dp gap. A settled empty answer draws nothing at all — a title with no
 * listed themes keeps a clean page, not a heading over a hole.
 *
 * ## Rail, detail, browser — three depths, one tap each
 *
 * The rail previews: cards carry the badge, the song, and a play glyph
 * that plays the suggested source immediately (the habit this section has
 * always had). Tapping the card body opens the theme detail — versions,
 * sources, episode coverage — where the choice can be changed before
 * anything plays. "See all" opens the browsing sheet. Quick play and
 * detail are different gestures because they are different intents:
 * hearing the opening now, versus inspecting which opening there is.
 *
 * Cards are themes, not versions: OP1 with two broadcast runs is one card
 * saying so ("2 versions"), and the runs themselves live in the detail.
 * The previous model collapsed them into one card with the first run's
 * file, which is how the wrong version got played under the right name.
 */
@Composable
internal fun InfoThemeSongsSection(
    state: ThemeSongsUiState,
    modifier: Modifier = Modifier
) {
    val load = state.state
    if (load is ThemeSongsState.NotApplicable) return
    val themes = if (load is ThemeSongsState.Loaded) load.themes else emptyList()
    // A settled empty answer is not a rail. The page's own gate already drops
    // the slot, and this guard keeps a caller that ignores the gate from
    // drawing the heading alone.
    if (load is ThemeSongsState.Loaded && themes.isEmpty()) return

    // Keyed on the title, never on `themes`: the list is replaced wholesale
    // when a cache revalidation lands, and keying open state on it closed the
    // browser/detail sheets mid-use (and cleared the filter) under the reader.
    var filter by rememberSaveable(state.subjectKey) { mutableStateOf<ThemeKind?>(null) }
    // The saved choice is a preference, not a promise that the kind it names
    // is still in the list. [resolveThemeKindFilter] resolves it against
    // what the page actually has.
    val resolvedFilter = resolveThemeKindFilter(filter, themes)
    var detailThemeId by remember(state.subjectKey) { mutableStateOf<String?>(null) }
    var showBrowser by remember(state.subjectKey) { mutableStateOf(false) }
    var playingSelection by remember(state.subjectKey) { mutableStateOf<ThemePlaybackSelection?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("info_theme_songs_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        InfoAccentHeading(
            title = "Theme Songs",
            subtitle = themeSongsSubtitle(load),
            trailing = {
                if (load is ThemeSongsState.Loaded && themes.size > 1) {
                    TextButton(
                        onClick = { showBrowser = true },
                        modifier = Modifier.testTag("theme_songs_see_all")
                    ) {
                        Text("See all")
                        Icon(
                            imageVector = AppVectorIcons.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        )

        when (load) {
            ThemeSongsState.Loading -> ThemeSongsLoading()
            ThemeSongsState.Failed -> ThemeSongsFailure(onRetry = state.retry)
            is ThemeSongsState.Loaded -> ThemeSongsRail(
                state = state,
                themes = themes,
                resolvedFilter = resolvedFilter,
                onFilterChange = { filter = it },
                onOpen = { detailThemeId = it.detailIdentity() },
                onPlay = { playingSelection = it }
            )
            ThemeSongsState.NotApplicable -> Unit
        }
    }

    detailThemeId?.let { id ->
        themes.firstOrNull { it.detailIdentity() == id }?.let { theme ->
            ThemeSongDetailSheet(
                theme = theme,
                artworkUrl = state.artworkUrl,
                episodeCount = state.episodeCount,
                onPlay = { playingSelection = it },
                onDismiss = { detailThemeId = null }
            )
        }
    }
    if (showBrowser) {
        ThemeSongsBrowserSheet(
            themes = themes,
            subjectKey = state.subjectKey,
            artworkUrl = state.artworkUrl,
            episodeCount = state.episodeCount,
            onPlay = { playingSelection = it },
            onDismiss = { showBrowser = false }
        )
    }
    playingSelection?.let { selection ->
        ThemeSongPlayerDialog(
            selection = selection,
            onDismiss = { playingSelection = null }
        )
    }
}

/**
 * The heading's subtitle is the only line that has an answer while the
 * request is still out or has failed. A stale-but-present answer says it is
 * updating (or that the update missed) next to the real counts, so the
 * reader is never choosing between a skeleton and a lie.
 */
private fun themeSongsSubtitle(load: ThemeSongsState): String = when (load) {
    ThemeSongsState.Loading -> "Finding this title's songs..."
    ThemeSongsState.Failed -> "Theme songs did not load"
    is ThemeSongsState.Loaded -> buildString {
        append(load.themes.themeSongsSummary())
        // A partial answer is neither fresh nor merely stale: it is
        // incomplete, and the heading says which before it says anything
        // about updates. It carries isStale = true from the repository,
        // so this branch must win over the stale one below.
        if (load.isPartial) {
            append(" \u00b7 Incomplete")
        } else if (load.refreshFailed) {
            append(" \u00b7 Couldn't update")
        } else if (load.isStale) {
            append(" \u00b7 Updating")
        }
    }
    ThemeSongsState.NotApplicable -> ""
}

/**
 * Everything below the heading for a settled answer: the kind filter (only
 * when there is more than one kind to choose between, or a saved choice is
 * narrowing the rail), the card rail itself, and the attribution. Split out
 * of the section so the section reads as states and destinations, and this
 * reads as one list.
 */
@Composable
private fun ThemeSongsRail(
    state: ThemeSongsUiState,
    themes: List<AnimeTheme>,
    resolvedFilter: ThemeKind?,
    onFilterChange: (ThemeKind?) -> Unit,
    onOpen: (AnimeTheme) -> Unit,
    onPlay: (ThemePlaybackSelection) -> Unit
) {
    val context = LocalContext.current
    val kindsPresent = ThemeKind.entries.filter { kind ->
        themes.any { it.type == kind }
    }
    if (kindsPresent.size > 1 || resolvedFilter != null) {
        ThemeSongsFilterRow(
            kindsPresent = kindsPresent,
            themes = themes,
            resolvedFilter = resolvedFilter,
            onFilterChange = onFilterChange
        )
    }

    AnimatedContent(
        targetState = resolvedFilter,
        transitionSpec = {
            // A third of the rail keeps the motion legible; a
            // full-width slide would put the incoming cards under
            // the reader's thumb before they settle. Enter and
            // exit mirror, so the swap reads as one movement.
            val fromOrdinal = initialState?.ordinal ?: -1
            val toOrdinal = targetState?.ordinal ?: -1
            val direction = if (toOrdinal >= fromOrdinal) 1 else -1
            (
                slideInHorizontally(
                    animationSpec = ExpressiveMotion.FastSpatialOffset
                ) { width -> direction * width / 3 } +
                fadeIn(animationSpec = ExpressiveMotion.FastEffects)
            ).togetherWith(
                slideOutHorizontally(
                    animationSpec = ExpressiveMotion.FastSpatialOffset
                ) { width -> -direction * width / 3 } +
                fadeOut(animationSpec = ExpressiveMotion.FastEffects)
            // Token spec for the same reason as the browser sheet's swap: the
            // default `SizeTransform` spec ignores the motion style entirely.
            ).using(SizeTransform(clip = false) { _, _ ->
                ExpressiveMotion.FastSpatialSize
            })
        },
        label = "theme_song_filter",
        modifier = Modifier.fillMaxWidth()
    ) { activeFilter ->
        val visible = themes.ofKind(activeFilter)
        LazyRow(
            // Edge-to-edge, like the cast and relations rows: the
            // artwork is the point, and a card row clipped at the
            // page inset reads as a grid that failed to fill.
            contentPadding = PaddingValues(horizontal = PAGE_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // The label is the card identity unless the service
            // answers two themes with the same one. A repeated
            // key is not a doubled row: Compose throws, and the
            // sheet that was opening the title closes the app
            // instead. The position disambiguates.
            itemsIndexed(
                items = visible,
                key = { index, theme -> "theme_${theme.label}#$index" }
            ) { _, theme ->
                ThemeSongCard(
                    theme = theme,
                    artworkUrl = state.artworkUrl,
                    onOpen = { onOpen(theme) },
                    onPlay = {
                        theme.preferredVersion?.let { version ->
                            onPlay(
                                theme.playbackSelection(
                                    version = version,
                                    artworkUrl = state.artworkUrl
                                )
                            )
                        }
                    }
                )
            }
        }
    }
    Text(
        text = "Themes from AnimeThemes.moe",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .padding(horizontal = PAGE_INSET)
            .clickable(role = Role.Button) {
                openExternalUrlOrCopy(context, "https://animethemes.moe/")
            }
            .testTag("theme_songs_attribution")
    )
}

/**
 * All / Openings / Endings / Inserts, each with its live count.
 *
 * A scrolling row, not a fixed one: with two kinds the chips fit and the row
 * looked finished, but a title with openings, endings *and* inserts - a
 * three-digit count on the first chip, a large font scale - ran past the
 * page edge and the last chip's label was cut mid-word with no way to reach
 * it. The chips keep their intrinsic widths and the row scrolls; the
 * selected chip is scrolled into view when the filter resolves to it (a
 * saved choice landing on Endings after the list narrows), so the selection
 * is never parked off-screen where the reader cannot see it is active.
 */
@Composable
private fun ThemeSongsFilterRow(
    kindsPresent: List<ThemeKind>,
    themes: List<AnimeTheme>,
    resolvedFilter: ThemeKind?,
    onFilterChange: (ThemeKind?) -> Unit
) {
    val options: List<ThemeKind?> = listOf<ThemeKind?>(null) + kindsPresent
    val listState = rememberLazyListState()
    LaunchedEffect(resolvedFilter, options) {
        val index = options.indexOf(resolvedFilter).coerceAtLeast(0)
        if (listState.firstVisibleItemIndex != index) {
            listState.animateScrollToItem(index)
        }
    }
    LazyRow(
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = PAGE_INSET),
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup()
            .testTag("theme_filter_row")
    ) {
        itemsIndexed(
            items = options,
            key = { _, kind -> "theme_filter_" + (kind?.apiType?.lowercase() ?: "all") }
        ) { _, kind ->
            if (kind == null) {
                ThemeFilterChip(
                    label = "All",
                    count = themes.size,
                    selected = resolvedFilter == null,
                    testTag = "theme_filter_all",
                    onClick = { onFilterChange(null) }
                )
            } else {
                ThemeFilterChip(
                    label = kindSectionLabel(kind),
                    count = themes.count { it.type == kind },
                    selected = resolvedFilter == kind,
                    testTag = "theme_filter_" + kind.apiType.lowercase(),
                    onClick = { onFilterChange(kind) }
                )
            }
        }
    }
}

private fun kindSectionLabel(kind: ThemeKind): String = when (kind) {
    ThemeKind.OPENING -> "Openings"
    ThemeKind.ENDING -> "Endings"
    ThemeKind.INSERT -> "Inserts"
}

/**
 * The rail's loading slot, at the cards' own height.
 *
 * Not a spinner and not a wavy ring: those animate indefinitely and would
 * claim a request is still moving after the answer arrived. Three static
 * card-shaped blocks hold the rail's height, and the subtitle carries the
 * only live fact — that the request is still out.
 */
@Composable
private fun ThemeSongsLoading() {
    LazyRow(
        contentPadding = PaddingValues(horizontal = PAGE_INSET),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("info_theme_songs_loading")
    ) {
        items(count = 3, key = { index -> "theme_loading_$index" }) {
            Box(
                modifier = Modifier
                    .size(width = 212.dp, height = 124.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                        shape = ExpressiveShapes.medium
                    )
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 48.dp, height = 16.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                                shape = ExpressiveShapes.full
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.74f)
                            .height(10.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                                shape = ExpressiveShapes.full
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(8.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
                                shape = ExpressiveShapes.full
                            )
                    )
                }
            }
        }
    }
}

/**
 * A failed request, with the one action a failure allows.
 *
 * A timeout is not a refusal: the same request can answer on the next tap.
 * The card stays close to the rail's height instead of a full-size error
 * panel, so a drop in the third-party service costs the page a retry line,
 * not a screen.
 */
@Composable
private fun ThemeSongsFailure(onRetry: () -> Unit) {
    Surface(
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_INSET)
            .testTag("info_theme_songs_error")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Text(
                text = "Themes couldn't load.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onRetry,
                modifier = Modifier.testTag("theme_songs_retry")
            ) {
                Text("Retry")
            }
        }
    }
}

/**
 * The selected chip's dot, in a fixed 6dp gutter.
 *
 * It is its own composable because a top-level [AnimatedVisibility] is
 * shadowed by the `RowScope` overload inside the chip's row, and an
 * unqualified call there cannot pick the one that is not an extension. The
 * gutter stays measured whether the dot is up or not, so selecting a tab
 * cannot widen its chip and shove the neighbour while the colour is still
 * animating.
 */
@Composable
private fun ThemeChipDot(visible: Boolean, color: Color) {
    Box(modifier = Modifier.size(6.dp)) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                scaleIn(
                    animationSpec = ExpressiveMotion.PressSpatialOut,
                    initialScale = 0.4f
                ),
            exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                scaleOut(
                    animationSpec = ExpressiveMotion.PressSpatialIn,
                    targetScale = 0.4f
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, CircleShape)
            )
        }
    }
}

/**
 * Shared by the rail and the browsing sheet so the two filter rows are the
 * same control drawn twice, not two controls that drift.
 */
@Composable
internal fun ThemeFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = rememberStateColor(
        active = selected,
        whenInactive = Color.Transparent,
        whenActive = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "theme_chip_container"
    )
    val borderColor = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.outlineVariant,
        whenActive = MaterialTheme.colorScheme.primary.copy(alpha = 0.52f),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "theme_chip_border"
    )
    val labelColor = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
        whenActive = MaterialTheme.colorScheme.primary,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "theme_chip_label"
    )
    val countColor = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
        whenActive = MaterialTheme.colorScheme.primary,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "theme_chip_count"
    )

    Surface(
        shape = ExpressiveShapes.pill,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            ThemeChipDot(visible = selected, color = labelColor)
            // One line, never wrapped and never ellipsised: the chip's width
            // is its words' width in every row that hosts it (the rail's and
            // the browser's are both scrollable now), so neither line has
            // anywhere to wrap *to* - and a wrapped chip beside unwrapped
            // ones was how the filter row read as broken at large font scales.
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = countColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * One theme card on the rail: artwork, badge, song — tap for the detail,
 * play glyph for the suggested source.
 */
@Composable
private fun ThemeSongCard(
    theme: AnimeTheme,
    artworkUrl: String?,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    val playable = theme.isPlayable
    val interactionSource = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // The corner opens up under the finger. It is a shape morph, not a size
    // change: the card keeps its 212x124 slot while the corner grows, so the
    // rail cannot reflow around a tap. The shared helper keeps the mechanics
    // (spring token, INSTANT snap, clamped progress) identical to every other
    // shape-shifting control.
    val cornerProgress = rememberShapeMorphProgress(
        active = pressed,
        label = "theme_card_corner"
    )

    Surface(
        shape = ExpressiveShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .size(width = 212.dp, height = 124.dp)
            // The morph is read in the draw phase: reading cornerProgress.value
            // in composition re-ran the whole card layout on every spring frame.
            .graphicsLayer {
                shape = ExpressiveShapes.morph(
                    from = ExpressiveShapes.medium,
                    to = ExpressiveShapes.large,
                    progress = cornerProgress.value
                )
                clip = true
            }
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${theme.kindLabel} details",
                onClick = onOpen
            )
            .testTag("theme_song_" + theme.label)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // The live page art wins: a banner that arrives after the fetch
            // is a repaint, and cards from the cache carry no baked-in art.
            artworkUrl?.let { art ->
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // A cinematic scrim rather than a flat wash: the top keeps the
            // role badge legible, the centre keeps the play mark and the
            // art, and the bottom darkens enough for two lines of text.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.50f),
                            0.38f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.90f)
                        )
                    )
            )

            Surface(
                shape = ExpressiveShapes.pill,
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = theme.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            if (theme.hasSpoiler) {
                Surface(
                    shape = ExpressiveShapes.pill,
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.TextSpoiler,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Spoiler",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // Only when there is something to play. A play glyph over a
            // theme with no media is still a play button to a reader — it
            // was the one control on the page that looked live and did
            // nothing. This glyph plays the suggested source now; the card
            // body opens the detail where the source can be changed.
            if (playable) {
                // The 38dp circle draws; a 48dp box around it takes the tap.
                // At 38dp of touch a slightly-off thumb missed the glyph and
                // fell through to the card body, opening the detail sheet
                // instead of playing - the one miss on this page that changed
                // screens. Centered on the artwork either way.
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(48.dp)
                        .bouncyPress(pressedScale = 0.92f, interactionSource = playInteraction)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Play ${theme.kindLabel}",
                            onClick = onPlay
                        )
                        .testTag("theme_song_play_" + theme.label),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppVectorIcons.Play,
                                contentDescription = null,
                                tint = Color.Black.copy(alpha = 0.85f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Text(
                    text = theme.title ?: "Song not listed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                theme.metadataLine()?.let { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** The one metadata line a 212dp card has room for: artist, episodes, version count. */
private fun AnimeTheme.metadataLine(): String? =
    listOfNotNull(
        artistLine,
        preferredVersion?.episodes?.takeIf { it.isNotBlank() } ?: episodesSummary,
        if (versions.size > 1) "${versions.size} versions" else null
    )
        .joinToString(" · ")
        .takeIf { it.isNotBlank() }
