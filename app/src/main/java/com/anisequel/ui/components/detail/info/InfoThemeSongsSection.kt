package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.anisequel.data.model.themeSongsSummary
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.openExternalUrlOrCopy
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
fun InfoThemeSongsSection(
    themes: List<ThemeSong>,
    modifier: Modifier = Modifier
) {
    if (themes.isEmpty()) return

    val openings = remember(themes) { themes.filter { it.isOpening } }
    val endings = remember(themes) { themes.filter { it.isEnding } }
    val hasBoth = openings.isNotEmpty() && endings.isNotEmpty()
    var showEndings by rememberSaveable(themes) {
        mutableStateOf(openings.isEmpty() && endings.isNotEmpty())
    }
    val visible = if (showEndings) endings else openings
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
            subtitle = themes.themeSongsSummary()
        )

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
                    selected = !showEndings,
                    testTag = "theme_filter_openings",
                    onClick = { showEndings = false }
                )
                ThemeFilterChip(
                    label = "Endings",
                    count = endings.size,
                    selected = showEndings,
                    testTag = "theme_filter_endings",
                    onClick = { showEndings = true }
                )
            }
        }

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
                ThemeSongCard(theme = theme)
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
}

@Composable
private fun ThemeFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = ExpressiveShapes.pill,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .selectable(
                selected = selected,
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
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
                }
            )
        }
    }
}

@Composable
/**
 * One theme: its artwork, its role, and the controls that play it.
 */
private fun ThemeSongCard(theme: ThemeSong) {
    val playable = !theme.videoUrl.isNullOrBlank() || !theme.audioUrl.isNullOrBlank()
    val interactionSource = remember { MutableInteractionSource() }
    // Not saved: a dialog that outlived process death would open and start
 // a stream on a page the reader never tapped again.
 var playing by remember(theme.label) { mutableStateOf(false) }

    Surface(
        shape = ExpressiveShapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .size(width = 212.dp, height = 116.dp)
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
            theme.artworkUrl?.let { art ->
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // The scrim is black rather than a theme colour because the artwork
            // underneath is arbitrary and has to darken under every palette.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
            )

            Surface(
                shape = RoundedCornerShape(percent = 50),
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
