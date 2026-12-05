package com.anisequel.ui.components.detail.info

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.anisequel.data.model.ThemeSong
import com.anisequel.data.model.themeSongsShowEndings
import com.anisequel.data.model.themeSongsSummary
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress

/**
 * "Anime Themes": the one row on the title page fed by a second service.
 *
 * The data comes from AnimeThemes (see
 * [com.anisequel.data.network.AnimeThemesApi]); everything about its absence is
 * handled above this composable, which draws only a non-empty list. That split is
 * deliberate: a section that renders its own spinner would need the page to give
 * it a LazyColumn slot before it knows whether it has anything to show, and an
 * empty slot still costs the page 14dp gap.
 *
 * Openings and endings are counted separately rather than treated as one list.
 * A show with four openings and one ending is not five equivalent cards: the
 * reader looking for the ending should not scroll past the openings to find it.
 * One tab is selected by default and the row stays a horizontal rail, so the
 * section costs the same height whichever tab is up.
 *
 * ## Why the cards play in-app now
 *
 * The previous version handed a .webm URL to the system browser and could never
 * tell a dead CDN link from a codec the device refuses. [ThemeSongPlayerDialog]
 * owns the plays the user asks for, falls back to the audio track, and stops
 * when it closes. It is still not a general player: no queue, no PiP, no
 * background playback. Nothing is fetched until the card is tapped.
 *
 * ## Why the card art is the title's own
 *
 * AnimeThemes video entries carry no thumbnail and its images are the anime
 * covers, so six cards would all show the same poster. The page passes the title
 * banner (falling back to its cover), which reads as one row of this title rather
 * than a gallery of its DVD case.
 */
@Composable
internal fun InfoThemeSongsSection(
    state: ThemeSongsUiState,
    modifier: Modifier = Modifier
) {
    val load = state.state
    if (load is ThemeSongsState.NotApplicable) return
    val themes = if (load is ThemeSongsState.Loaded) load.songs else emptyList()
    // A settled empty answer is not a rail. The page's own gate already drops the
    // slot, and this guard keeps a caller that ignores the gate from drawing the
    // heading alone.
    if (load is ThemeSongsState.Loaded && themes.isEmpty()) return

    val openings = remember(themes) { themes.filter { it.isOpening } }
    val endings = remember(themes) { themes.filter { it.isEnding } }
    val hasBoth = openings.isNotEmpty() && endings.isNotEmpty()
    var showEndings by rememberSaveable(themes) {
        mutableStateOf(openings.isEmpty() && endings.isNotEmpty())
    }
    // The saved choice is a preference, not a promise that the side it names is
    // still in the list. A refresh can drop every ending under a reader who had
    // Endings up, and the old code kept the flag and drew an empty rail with the
    // openings one chip away. [themeSongsShowEndings] resolves the choice against
    // the list the page actually has.
    val showingEndings = themes.themeSongsShowEndings(showEndings)
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("info_theme_songs_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // No trailing chevron. It used to draw `SequelArrow` - the "go to the
        // next thing" glyph from the relations row - over a row that only
        // scrolls sideways, so it promised a destination that does not exist.
        InfoAccentHeading(
            title = "Anime Themes",
            // The subtitle is the only line that has an answer while the request is
            // still out or has failed. A blank or a zero count would read as a
            // settled empty row, which is the state this distinction exists to
            // keep apart.
            subtitle = when (load) {
                ThemeSongsState.Loading -> "Finding this title's openings and endings..."
                ThemeSongsState.Failed -> "Openings and endings did not load"
                else -> themes.themeSongsSummary()
            }
        )

        when (load) {
            ThemeSongsState.Loading -> ThemeSongsLoading()
            ThemeSongsState.Failed -> ThemeSongsFailure(onRetry = state.retry)
            is ThemeSongsState.Loaded -> {
                if (hasBoth) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PAGE_INSET)
                    ) {
                        ThemeFilterChip(
                            label = "Openings",
                            count = openings.size,
                            selected = !showingEndings,
                            testTag = "theme_filter_openings",
                            onClick = { showEndings = false }
                        )
                        ThemeFilterChip(
                            label = "Endings",
                            count = endings.size,
                            selected = showingEndings,
                            testTag = "theme_filter_endings",
                            onClick = { showEndings = true }
                        )
                    }
                }

                AnimatedContent(
                    targetState = showingEndings,
                    transitionSpec = {
                        // A third of the rail keeps the motion legible; a full-width slide
                        // would put the incoming cards under the reader's thumb before they
                        // settle. Enter and exit mirror, so the swap reads as one movement.
                        val direction = if (targetState) 1 else -1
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
                        ).using(SizeTransform(clip = false))
                    },
                    label = "theme_song_tab",
                    modifier = Modifier.fillMaxWidth()
                ) { endingsTab ->
                    val visible = if (endingsTab) endings else openings
                    LazyRow(
                        // Edge-to-edge, like the cast and relations rows: the artwork is the
                        // point, and a card row clipped at the page 20dp inset reads as a
                        // grid that failed to fill.
                        contentPadding = PaddingValues(horizontal = PAGE_INSET),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // The label is the card identity unless the service answers two
                        // themes with the same one - an OP whose slug is shared, or two
                        // entries with no slug and no sequence, both of which fall back to
                        // OP. A repeated key is not a doubled row: Compose throws
                        // Key "..." was already used, and the sheet that was opening the
                        // title closes the app instead. The position disambiguates without
                        // affecting anything visible, and the row is static per title.
                        itemsIndexed(
                            items = visible,
                            key = { index, theme -> "theme_${theme.label}#$index" }
                        ) { _, theme ->
                            ThemeSongCard(theme = theme, artworkUrl = state.artworkUrl)
                        }
                    }
                }
                Text(
                    text = "Themes from AnimeThemes.moe",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier
                        .padding(horizontal = PAGE_INSET)
                        .clickable {
                            openExternalUrlOrCopy(context, "https://animethemes.moe/")
                        }
                        .testTag("theme_songs_attribution")
                )
            }
            ThemeSongsState.NotApplicable -> Unit
        }
    }
}
/**
 * The rail's loading slot, at the cards' own height.
 *
 * Not a spinner and not a wavy ring: those animate indefinitely and would claim a
 * request is still moving after the answer arrived. Three static card-shaped blocks
 * hold the rail's height, and the subtitle carries the only live fact - that the
 * request is still out.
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
                        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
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
                                shape = RoundedCornerShape(percent = 50)
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.74f)
                            .height(10.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                                shape = RoundedCornerShape(percent = 50)
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(8.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f),
                                shape = RoundedCornerShape(percent = 50)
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
 * A timeout is not a refusal: the same request can answer on the next tap. The
 * card stays close to the rail's height instead of a full-size error panel, so a
 * drop in the third-party service costs the page a retry line, not a screen.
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
 * It is its own composable because a top-level [AnimatedVisibility] is shadowed by
 * the `RowScope` overload inside the chip's row, and an unqualified call there
 * cannot pick the one that is not an extension. The gutter stays measured whether
 * the dot is up or not, so selecting a tab cannot widen its chip and shove the
 * neighbour while the colour is still animating.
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

@Composable
private fun ThemeFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "theme_chip_container"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "theme_chip_border"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "theme_chip_label"
    )
    val countColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
        },
        animationSpec = ExpressiveMotion.FastColorEffects,
        label = "theme_chip_count"
    )

    Surface(
        shape = ExpressiveShapes.pill,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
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
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = labelColor
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = countColor
            )
        }
    }
}

/**
 * One theme: its artwork, its role, and the controls that play it.
 */
@Composable
private fun ThemeSongCard(theme: ThemeSong, artworkUrl: String?) {
    val playable = !theme.videoUrl.isNullOrBlank() || !theme.audioUrl.isNullOrBlank()
    val interactionSource = remember { MutableInteractionSource() }
    // Not saved: a dialog that outlived process death would open and start
    // a stream on a page the reader never tapped again.
    var playing by remember(theme.label) { mutableStateOf(false) }
    val pressed by interactionSource.collectIsPressedAsState()
    // The corner opens up under the finger. It is a draw-time shape change, not a
    // size change: the card keeps its 212x124 slot while the corner grows, so the
    // rail cannot reflow around a tap.
    val cornerRadius by animateDpAsState(
        targetValue = if (pressed && playable) {
            ExpressiveShapes.LargeCorner
        } else {
            ExpressiveShapes.MediumCorner
        },
        animationSpec = ExpressiveMotion.FastSpatialDp,
        label = "theme_card_corner"
    )

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier
            .size(width = 212.dp, height = 124.dp)
            .then(
                if (playable) {
                    Modifier
                        .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Play theme",
                            onClick = { playing = true }
                        )
                } else {
                    Modifier
                }
            )
            // One stop per card: without this, a card that cannot be played is
            // read as two separate nodes - the OP1 badge and the song title.
            .semantics(mergeDescendants = true) {}
            .testTag("theme_song_" + theme.label)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // The live page art wins over the copy baked into the song when the
            // fetch ran: a banner that arrives after the request is a repaint.
            (artworkUrl ?: theme.artworkUrl)?.let { art ->
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // A cinematic scrim rather than a flat 48% wash: the top keeps the
            // role badge legible, the centre keeps the play mark and the art, and
            // the bottom darkens enough for two lines of white text. Black because
            // the artwork underneath is arbitrary and has to darken under every
            // palette.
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

            // Only when there is something to play. A play glyph at 40% opacity
            // over a theme with no media is still a play button to a reader - it
            // was the one control on the page that looked live and did nothing.
            if (playable) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppVectorIcons.Play,
                            // The card label and title are both Texts below;
                            // a description here announced the song twice.
                            contentDescription = null,
                            tint = Color.Black.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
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

    if (playing) {
        ThemeSongPlayerDialog(
            theme = theme,
            onDismiss = { playing = false }
        )
    }
}

/** The one metadata line a 212dp card has room for: artist first, then episodes. */
private fun ThemeSong.metadataLine(): String? =
    listOfNotNull(
        artist?.takeIf { it.isNotBlank() },
        episodes?.takeIf { it.isNotBlank() }
    )
        .joinToString(" · ")
        .takeIf { it.isNotBlank() }
