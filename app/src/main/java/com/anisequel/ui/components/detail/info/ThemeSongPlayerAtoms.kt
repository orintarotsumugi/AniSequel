package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.expressive.rememberStateProgress

/**
 * The player's smaller surfaces, kept beside the dialog so the main file stays
 * under the size ceiling: the opening check, the failure panel, the Video/Audio
 * selector, a fact row, a header action, the portrait backdrop and the audio
 * stage's artwork and heading.
 *
 * The check and failure states borrow the stage's shape language rather than
 * painting a bare spinner on black. Sheet colours come from the anime palette
 * derived from the active Material scheme; the theatre's white-on-picture
 * treatment is selected by the `onDark` / `onPicture` flags.
 */

/**
 * The theme's artwork as an anime-tinted wash behind the portrait sheet.
 *
 * The old wash held the art at 24% and covered it with 74-97% neutral surface,
 * so barely a tenth of the cover's hue survived and the sheet read as grey. The
 * artwork now sits at 42% under the palette's single cover-tinted veil, which
 * keeps onSurface legible at the top while letting the show's colour through.
 */
@Composable
internal fun ThemeSongPlayerBackdrop(artworkUrl: String?) {
    val palette = rememberThemeSongPalette()
    Box(modifier = Modifier.fillMaxSize()) {
        artworkUrl?.let { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.42f }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.backdropVeil)
        )
    }
}

/** One circular header action, tonal on the sheet and translucent over video. */
@Composable
internal fun ThemeSongHeaderAction(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    onPicture: Boolean
) {
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    val interactionSource = remember { MutableInteractionSource() }
    val container = if (onPicture) {
        Color.White.copy(alpha = 0.16f)
    } else {
        palette.glass
    }
    val border = if (onPicture) {
        Color.White.copy(alpha = 0.12f)
    } else {
        palette.glassBorder
    }
    val content = if (onPicture) Color.White else scheme.onSurface
    Box(
        modifier = Modifier
            .padding(start = 4.dp)
            .size(48.dp)
            .bouncyPress(pressedScale = 0.90f, interactionSource = interactionSource)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, border, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = content,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * The short window between opening the dialog and knowing which track can play.
 *
 * The probe is a network read of the container header. Drawing the video surface
 * during it would start the very playback the answer is about, so the stage waits
 * with the theme's own artwork and a single progress mark. The label says what is
 * being waited on; a bare spinner over black reads as a stuck player. A replay
 * never reaches this stage - the probe remembers its answer - so this is only the
 * first open of a stream.
 */
@Composable
internal fun CheckingStage(artworkUrl: String?) {
    val palette = rememberThemeSongPalette()
    val scheme = palette.scheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scheme.surfaceContainerLowest)
            .testTag("theme_player_checking"),
        contentAlignment = Alignment.Center
    ) {
        artworkUrl?.let { art ->
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.36f }
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.checkingVeil)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = scheme.primaryContainer,
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ExpressiveLoadingIndicator(
                        modifier = Modifier.size(34.dp),
                        color = scheme.onPrimaryContainer
                    )
                }
            }
            Text(
                text = "Checking this theme's video…",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface
            )
        }
    }
}

/**
 * The failure panel, with a white-on-picture treatment in the theatre.
 *
 * In the theatre the panel sits directly on black. It used to read the active
 * scheme's `onSurface`, so a light-mode page drew dark text on black - readable
 * on the sheet and nearly invisible in fullscreen. `onDark` now selects the
 * fixed picture palette there.
 */
@Composable
internal fun ThemePlaybackFailure(
    hasAudio: Boolean,
    onPlayAudio: (() -> Unit)?,
    onOpenExternal: (() -> Unit)?,
    onDark: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    val errorContainer = if (onDark) Color.White.copy(alpha = 0.16f) else scheme.errorContainer
    val onErrorContainer = if (onDark) Color.White else scheme.onErrorContainer
    val titleColor = if (onDark) Color.White else scheme.onSurface
    val bodyColor = if (onDark) Color.White.copy(alpha = 0.76f) else scheme.onSurfaceVariant
    val linkColor = if (onDark) Color.White else scheme.primary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = errorContainer,
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = AppVectorIcons.Warning,
                    contentDescription = null,
                    tint = onErrorContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Text(
            text = "This theme could not be played here.",
            style = MaterialTheme.typography.titleMedium,
            color = titleColor,
            textAlign = TextAlign.Center
        )
        Text(
            text = "The file may be offline, or this device may not support its codec.",
            style = MaterialTheme.typography.bodySmall,
            color = bodyColor,
            textAlign = TextAlign.Center
        )
        if (hasAudio && onPlayAudio != null) {
            FilledTonalButton(
                onClick = onPlayAudio,
                modifier = Modifier.testTag("theme_player_play_audio")
            ) {
                Text("Play the audio track")
            }
        }
        onOpenExternal?.let {
            TextButton(
                onClick = it,
                modifier = Modifier.testTag("theme_player_open_external")
            ) {
                Text("Open in browser", color = linkColor)
            }
        }
    }
}

/**
 * One half of the Video/Audio switch. The selected chip rounds into a capsule
 * and moves to the primary container pair; the decision is animated as a scalar
 * progress with `rememberStateColor` rather than stacking a colour animation on
 * the scheme's own animated roles.
 */
@Composable
internal fun PlaybackModeButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    // The selected chip uses the cover seed's own container pair rather than the
    // lower-chroma secondary pair, so the active track reads in the show's colour.
    val containerColor = rememberStateColor(
        active = selected,
        whenInactive = Color.Transparent,
        whenActive = scheme.primaryContainer,
        label = "playback_mode_container"
    )
    val borderColor = rememberStateColor(
        active = selected,
        whenInactive = scheme.outlineVariant,
        whenActive = scheme.primary,
        label = "playback_mode_border"
    )
    val contentColor = rememberStateColor(
        active = selected,
        whenInactive = scheme.onSurfaceVariant,
        whenActive = scheme.onPrimaryContainer,
        label = "playback_mode_content"
    )
    val shapeProgress = rememberStateProgress(
        active = selected,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "playback_mode_shape"
    )
    val shape = ExpressiveShapes.morph(
        from = ExpressiveShapes.large,
        to = ExpressiveShapes.full,
        progress = shapeProgress.value
    )

    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .semantics { this.selected = selected }
            .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

@Composable
internal fun ThemeFact(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * The audio stage's artwork tile: the page picture when there is one, a
 * [AppVectorIcons.MusicNote] tile when there is not, a pill for the kind, and a
 * loading veil while the track is being fetched or prepared.
 *
 * `onDark` is the theatre's white-on-picture palette; the portrait sheet uses
 * the active Material scheme, so the tile follows the app's theme instead of
 * painting a fixed black card. The tile is a fixed square, which is why the
 * decorative shape vocabulary is safe here.
 */
@Composable
internal fun ThemeSongAudioArtwork(
    artworkUrl: String?,
    kind: String?,
    loading: Boolean,
    onDark: Boolean,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val palette = rememberThemeSongPalette()
    val colors = themeSongAudioArtworkColors(onDark, palette)
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        ThemeSongAudioArtworkTile(
            artworkUrl = artworkUrl,
            container = colors.container,
            noteTint = colors.noteTint,
            onDark = onDark,
            palette = palette,
            size = size
        )
        ThemeSongAudioKindBadge(
            kind = kind,
            container = colors.badgeContainer,
            content = colors.badgeContent
        )
        ThemeSongAudioLoadingVeil(
            loading = loading,
            veil = colors.veil,
            tint = colors.loadingTint
        )
    }
}

/** One resolved colour set for the tile, badge and loading veil. */
private data class ThemeSongAudioArtworkColors(
    val container: Color,
    val badgeContainer: Color,
    val badgeContent: Color,
    val noteTint: Color,
    val veil: Color,
    val loadingTint: Color
)

private fun themeSongAudioArtworkColors(
    onDark: Boolean,
    palette: ThemeSongPalette
): ThemeSongAudioArtworkColors {
    val scheme = palette.scheme
    return ThemeSongAudioArtworkColors(
        container = if (onDark) Color.White.copy(alpha = 0.12f) else palette.glass,
        // The kind pill carries the cover's second hue (tertiary) so it is visibly
        // the show's accent rather than another shade of the seed.
        badgeContainer = if (onDark) Color.White.copy(alpha = 0.18f) else scheme.tertiaryContainer,
        badgeContent = if (onDark) Color.White else scheme.onTertiaryContainer,
        noteTint = if (onDark) Color.White.copy(alpha = 0.82f) else scheme.primary,
        veil = if (onDark) Color.Black.copy(alpha = 0.46f) else scheme.surface.copy(alpha = 0.58f),
        loadingTint = if (onDark) Color.White.copy(alpha = 0.92f) else scheme.primary
    )
}

@Composable
private fun ThemeSongAudioArtworkTile(
    artworkUrl: String?,
    container: Color,
    noteTint: Color,
    onDark: Boolean,
    palette: ThemeSongPalette,
    size: Dp
) {
    Surface(
        shape = ExpressiveShapes.extraLarge,
        color = container,
        tonalElevation = 0.dp,
        shadowElevation = if (onDark) 0.dp else 10.dp,
        border = if (onDark) null else BorderStroke(1.5.dp, palette.artworkRing),
        modifier = Modifier.fillMaxSize()
    ) {
        if (artworkUrl != null) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = AppVectorIcons.MusicNote,
                    contentDescription = null,
                    tint = noteTint,
                    modifier = Modifier.size(size * 0.42f)
                )
            }
        }
    }
}

@Composable
private fun BoxScope.ThemeSongAudioKindBadge(
    kind: String?,
    container: Color,
    content: Color
) {
    if (kind == null) return
    Surface(
        shape = ExpressiveShapes.pill,
        color = container,
        modifier = Modifier
            .align(Alignment.TopStart)
            .padding(10.dp)
    ) {
        Text(
            text = kind,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ThemeSongAudioLoadingVeil(
    loading: Boolean,
    veil: Color,
    tint: Color
) {
    if (!loading) return
    Surface(
        shape = ExpressiveShapes.extraLarge,
        color = veil,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(contentAlignment = Alignment.Center) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(34.dp),
                color = tint
            )
        }
    }
}

/** The audio stage's title, artist and optional loading caption. */
@Composable
internal fun ThemeSongAudioHeading(
    title: String?,
    artist: String?,
    loadingLabel: String?,
    onDark: Boolean,
    fullscreen: Boolean,
    alignStart: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val primary = if (onDark) Color.White else scheme.onSurface
    val secondary = if (onDark) Color.White.copy(alpha = 0.74f) else scheme.onSurfaceVariant
    val alignment = if (alignStart) Alignment.Start else Alignment.CenterHorizontally
    val textAlignment = if (alignStart) TextAlign.Start else TextAlign.Center
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title ?: "Theme song",
            style = if (fullscreen) {
                MaterialTheme.typography.headlineSmall
            } else {
                MaterialTheme.typography.titleLarge
            },
            fontWeight = FontWeight.SemiBold,
            color = primary,
            textAlign = textAlignment,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        artist?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                textAlign = textAlignment,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        loadingLabel?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = secondary,
                textAlign = textAlignment
            )
        }
    }
}

/** Wraps the audio transport in the palette's tonal panel, or black glass over video. */
@Composable
internal fun ThemeSongAudioTransportSurface(
    tonal: Boolean,
    palette: ThemeSongPalette,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = ExpressiveShapes.extraLarge,
        color = if (tonal) palette.transport else Color.Black.copy(alpha = 0.34f),
        border = if (tonal) BorderStroke(1.dp, palette.transportBorder) else null,
        tonalElevation = 0.dp,
        modifier = modifier,
        content = content
    )
}

/** Chooses the wide artwork-beside-heading layout or the portrait stack. */
@Composable
internal fun ThemeSongAudioLayout(
    sideBySide: Boolean,
    artworkUrl: String?,
    title: String?,
    artist: String?,
    kind: String?,
    loading: Boolean,
    loadingLabel: String?,
    onDark: Boolean,
    fullscreen: Boolean,
    artSize: Dp,
    transport: @Composable (Modifier) -> Unit
) {
    if (sideBySide) {
        ThemeSongAudioWideLayout(
            artworkUrl = artworkUrl,
            title = title,
            artist = artist,
            kind = kind,
            loading = loading,
            loadingLabel = loadingLabel,
            onDark = onDark,
            artSize = artSize,
            transport = transport
        )
    } else {
        ThemeSongAudioTallLayout(
            artworkUrl = artworkUrl,
            title = title,
            artist = artist,
            kind = kind,
            loading = loading,
            loadingLabel = loadingLabel,
            onDark = onDark,
            fullscreen = fullscreen,
            artSize = artSize,
            transport = transport
        )
    }
}

@Composable
private fun ThemeSongAudioWideLayout(
    artworkUrl: String?,
    title: String?,
    artist: String?,
    kind: String?,
    loading: Boolean,
    loadingLabel: String?,
    onDark: Boolean,
    artSize: Dp,
    transport: @Composable (Modifier) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        ThemeSongAudioArtwork(
            artworkUrl = artworkUrl,
            kind = kind,
            loading = loading,
            onDark = onDark,
            size = artSize
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ThemeSongAudioHeading(
                title = title,
                artist = artist,
                loadingLabel = loadingLabel,
                onDark = onDark,
                fullscreen = true,
                alignStart = true
            )
            transport(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ThemeSongAudioTallLayout(
    artworkUrl: String?,
    title: String?,
    artist: String?,
    kind: String?,
    loading: Boolean,
    loadingLabel: String?,
    onDark: Boolean,
    fullscreen: Boolean,
    artSize: Dp,
    transport: @Composable (Modifier) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        ThemeSongAudioArtwork(
            artworkUrl = artworkUrl,
            kind = kind,
            loading = loading,
            onDark = onDark,
            size = artSize
        )
        ThemeSongAudioHeading(
            title = title,
            artist = artist,
            loadingLabel = loadingLabel,
            onDark = onDark,
            fullscreen = fullscreen
        )
        transport(Modifier.fillMaxWidth())
    }
}
