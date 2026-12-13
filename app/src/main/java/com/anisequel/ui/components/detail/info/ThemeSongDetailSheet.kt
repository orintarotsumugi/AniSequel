package com.anisequel.ui.components.detail.info

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.AnimeTheme
import com.anisequel.data.model.ThemePlaybackSelection
import com.anisequel.data.model.ThemeVersion
import com.anisequel.data.model.ThemeVideoSource
import com.anisequel.data.model.playbackSelection
import com.anisequel.domain.usecase.EpisodeSegment
import com.anisequel.domain.usecase.episodeCoverageFractions
import com.anisequel.domain.usecase.episodeRangesLabel
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal

/**
 * One theme, inspected: its versions, its sources, and the play action.
 *
 * ## Why a sheet, here
 *
 * The detail page this opens from is itself a sheet over the root
 * navigation (the title page is hosted, not a NavHost destination), so a
 * NavHost route for theme detail would need the nav controller threaded
 * through the media detail host and would fight the sheet's own back
 * stack. The house pattern for a full page reached from inside the detail
 * — the person profile — is a full-height sheet with its own back
 * handling, and this follows it: [BackHandler] closes this sheet first,
 * the title page second, and the dismissal animates through
 * [rememberSheetDismissal] instead of cutting.
 *
 * ## What choosing means
 *
 * Version first, then source, then playback kind — in that order, because
 * each choice narrows the next: a version owns its episode range and its
 * files, a video owns its audio track. Changing version resets the source
 * to that version's preferred video (the selection is version-scoped
 * state, keyed below, so a stale source from another version can never be
 * played under this one's name). Nothing plays from here until the reader
 * presses Play: opening a detail is browsing, not consent to sound.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemeSongDetailSheet(
    theme: AnimeTheme,
    artworkUrl: String?,
    episodeCount: Int?,
    onPlay: (ThemePlaybackSelection) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberFullHeightSheetState()
    val dismissSheet = rememberSheetDismissal(sheetState, onDismiss)
    BackHandler { dismissSheet() }

    val context = LocalContext.current
    val preferred = theme.preferredVersion
    var selectedVersionId by remember(theme.id, theme.label) {
        mutableStateOf(preferred?.id ?: preferred.hashCode())
    }
    val version = theme.versions.firstOrNull { versionKey(it) == selectedVersionId }
        ?: preferred
    var selectedVideoId by remember(theme.id, theme.label, selectedVersionId) {
        mutableStateOf(version?.preferredVideo()?.let { videoKey(it) })
    }
    val video = version?.playableVideos?.firstOrNull { videoKey(it) == selectedVideoId }
        ?: version?.preferredVideo()
    var audioOnly by remember(theme.id, theme.label, selectedVideoId) { mutableStateOf(false) }
    // Keyed on the theme, like the header below: the sheet can be handed a second
    // theme without leaving composition, and an unkeyed scroll state would carry
    // the first theme's offset into the second one's page. Saved as well as
    // keyed, so a rotation with the sheet open keeps the reader's place in the
    // lyrics instead of reopening at the top.
    val sheetScroll = rememberSaveable(theme.id, theme.label, saver = ScrollState.Saver) {
        ScrollState(0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("theme_song_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(sheetScroll)
                .padding(bottom = 20.dp)
        ) {
            // Keyed on the theme so a different theme reuses this sheet
            // without inheriting the previous one's scroll position.
            key(theme.id, theme.label) {
                ThemeDetailHeader(
                    theme = theme,
                    artworkUrl = artworkUrl,
                    onClose = dismissSheet
                )
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(modifier = Modifier.height(2.dp))

                // The performers, one per line when there are several: a
                // joined string is fine on a card and wrong here, where
                // each credit is information the reader came to read.
                if (theme.song.artists.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        theme.song.artists.forEach { artist ->
                            Text(
                                text = artist.group?.let { "${artist.name} · $it" } ?: artist.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (theme.versions.isEmpty()) {
                    Text(
                        text = "No broadcast versions are listed for this theme yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ThemeVersionPicker(
                        theme = theme,
                        selectedVersionId = selectedVersionId,
                        onSelect = { selectedVersionId = versionKey(it) }
                    )

                    AnimatedContent(
                        targetState = versionKey(version ?: theme.versions.first()),
                        transitionSpec = {
                            (fadeIn(ExpressiveMotion.FastEffects) togetherWith
                                fadeOut(ExpressiveMotion.FastEffects))
                                // Token spec, not the default — see `ThemeSongsBrowser`.
                                .using(SizeTransform(clip = false) { _, _ ->
                                    ExpressiveMotion.FastSpatialSize
                                })
                        },
                        label = "theme_detail_version"
                    ) { targetKey ->
                        // The version this layer draws is the transition's target,
                        // resolved from the key. Reading the settled `version`
                        // state here instead recomposed the outgoing layer with
                        // the incoming version's facts and sources, so the fade
                        // ran between two copies of the new content.
                        val shownVersion = theme.versions.firstOrNull { versionKey(it) == targetKey }
                            ?: version
                        val shownVideo = shownVersion?.playableVideos
                            ?.firstOrNull { videoKey(it) == selectedVideoId }
                            ?: shownVersion?.preferredVideo()
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            shownVersion?.let { ThemeVersionFacts(it, episodeCount) }

                            val sources = shownVersion?.playableVideos.orEmpty()
                            if (sources.isEmpty()) {
                                Text(
                                    text = "This version has no playable file listed.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                ThemeSourceList(
                                    sources = sources,
                                    selected = shownVideo,
                                    preferred = shownVersion?.preferredVideo(),
                                    onSelect = { selectedVideoId = videoKey(it) }
                                )
                                val audio = shownVideo?.audio
                                if (audio?.isPlayable == true) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Audio only",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Play just the song, with the artwork as the picture.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = audioOnly,
                                            onCheckedChange = { audioOnly = it },
                                            modifier = Modifier
                                                .semantics { contentDescription = "Audio only" }
                                                .testTag("theme_detail_audio_only")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val playableVersion = version
                val playableVideo = video
                Button(
                    onClick = {
                        if (playableVersion != null) {
                            onPlay(
                                theme.playbackSelection(
                                    version = playableVersion,
                                    video = playableVideo,
                                    artworkUrl = artworkUrl,
                                    audioOnly = audioOnly
                                )
                            )
                        }
                    },
                    enabled = playableVersion != null && playableVideo != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("theme_detail_play")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Play,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (audioOnly) "Play audio only" else "Play")
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Themes from AnimeThemes.moe",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { openExternalUrlOrCopy(context, theme.sourceUrl) },
                        modifier = Modifier.testTag("theme_detail_source")
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Open on AnimeThemes")
                    }
                }
            }
        }
    }
}

/**
 * Stable identity for one version row. The service id is the identity;
 * the hash fallback only fires for id-less fixtures, never for live data —
 * and it is still deterministic within one answer.
 */
private fun versionKey(version: ThemeVersion): Int =
    version.id ?: (version.version ?: 0) * 1_000_003 + version.episodes.hashCode()

private fun videoKey(video: ThemeVideoSource): Int =
    video.id ?: video.link.hashCode()

@Composable
private fun ThemeDetailHeader(
    theme: AnimeTheme,
    artworkUrl: String?,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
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
                        0f to Color.Black.copy(alpha = 0.18f),
                        0.55f to Color.Transparent,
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
                .testTag("theme_detail_close")
        ) {
            Icon(
                imageVector = AppVectorIcons.Close,
                contentDescription = "Close theme details",
                tint = Color.White
            )
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = theme.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Text(
                text = theme.title ?: "Song not listed",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = theme.kindLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ThemeVersionPicker(
    theme: AnimeTheme,
    selectedVersionId: Int,
    onSelect: (ThemeVersion) -> Unit
) {
    if (theme.versions.size == 1) {
        val only = theme.versions.first()
        Text(
            text = only.versionLabel,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Version",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            // Keyed on the theme for the sheet scroll's reason: a reused sheet
            // must not open the next theme with its version chips already scrolled.
            // Saved with it, for the same rotation.
            modifier = Modifier
                .horizontalScroll(
                    rememberSaveable(theme.id, theme.label, saver = ScrollState.Saver) {
                        ScrollState(0)
                    }
                )
                .selectableGroup()
                .testTag("theme_detail_versions")
        ) {
            theme.versions.forEach { version ->
                val selected = versionKey(version) == selectedVersionId
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    shape = ExpressiveShapes.pill,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        }
                    ),
                    modifier = Modifier
                        .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
                        .semantics { this.selected = selected }
                        .selectable(
                            selected = selected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(version) }
                        )
                        .testTag("theme_detail_version_" + versionKey(version))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = version.versionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        version.episodes?.takeIf { it.isNotBlank() }?.let { episodes ->
                            Text(
                                text = episodes,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One version's facts: coverage first (the thing a version *is*), then the
 * cautions. Spoiler/NSFW are stated as text with the spoiler glyph, never
 * as a bare icon — the reader deciding whether to open this version needs
 * the words, and a screen reader needs them more.
 */
@Composable
private fun ThemeVersionFacts(version: ThemeVersion, episodeCount: Int?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (version.parsedEpisodes.isNotEmpty()) {
            EpisodeCoverageBar(
                segments = version.parsedEpisodes,
                totalEpisodes = episodeCount,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Episodes ${version.parsedEpisodes.episodeRangesLabel()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (!version.episodes.isNullOrBlank()) {
            // The service wrote something the parser would not guess at.
            // Show its words rather than nothing: unknown stays unknown,
            // but the reader can still read what was written.
            Text(
                text = "Episodes ${version.episodes}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        version.notes?.takeIf { it.isNotBlank() }?.let { notes ->
            Text(
                text = notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (version.spoiler) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = AppVectorIcons.TextSpoiler,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Marked as a spoiler on AnimeThemes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (version.nsfw) {
            Text(
                text = "Marked as NSFW on AnimeThemes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Episode coverage as a proportion bar.
 *
 * Closed segments fill their span; an open-ended segment (`13-`) fills to
 * the bar's end with a fade, because the bar's end is the furthest episode
 * anyone has named — the drawing must not pretend the run ends there, and
 * must not run past it either (see `episodeCoverageFractions`).
 */
@Composable
internal fun EpisodeCoverageBar(
    segments: List<EpisodeSegment>,
    totalEpisodes: Int?,
    modifier: Modifier = Modifier
) {
    val fractions = remember(segments, totalEpisodes) {
        segments.episodeCoverageFractions(totalEpisodes)
    }
    if (fractions.isEmpty()) return
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val filled = MaterialTheme.colorScheme.primary
    val openIndex = segments.indexOfFirst { it.isOpenEnded }
    Canvas(
        modifier = modifier
            .height(10.dp)
            .testTag("theme_episode_coverage")
    ) {
        val barHeight = size.height
        drawRoundRect(
            color = track,
            size = Size(size.width, barHeight),
            cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
        )
        fractions.forEachIndexed { index, (from, to) ->
            val left = from * size.width
            val width = ((to - from) * size.width).coerceAtLeast(barHeight)
            if (index == openIndex) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(filled, filled.copy(alpha = 0.35f)),
                        startX = left,
                        endX = left + width
                    ),
                    topLeft = Offset(left, 0f),
                    size = Size(width, barHeight),
                    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
                )
            } else {
                drawRoundRect(
                    color = filled,
                    topLeft = Offset(left, 0f),
                    size = Size(width, barHeight),
                    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
                )
            }
        }
    }
}

@Composable
private fun ThemeSourceList(
    sources: List<ThemeVideoSource>,
    selected: ThemeVideoSource?,
    preferred: ThemeVideoSource?,
    onSelect: (ThemeVideoSource) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Source",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.selectableGroup()
        ) {
            sources.forEach { source ->
                val isSelected = videoKey(source) == selected?.let { videoKey(it) }
                val isPreferred = preferred != null && videoKey(source) == videoKey(preferred)
                val interactionSource = remember { MutableInteractionSource() }
                Surface(
                    shape = ExpressiveShapes.large,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapes.large)
                        .bouncyPress(pressedScale = 0.98f, interactionSource = interactionSource)
                        .semantics { this.selected = isSelected }
                        .selectable(
                            selected = isSelected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(source) }
                        )
                        .testTag("theme_detail_source_" + videoKey(source))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else Color.Transparent,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = AppVectorIcons.Done,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = source.sourceLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val sub = listOfNotNull(
                                if (isPreferred) "Suggested" else null,
                                source.audio?.takeIf { it.isPlayable }?.let { "Audio track included" }
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
