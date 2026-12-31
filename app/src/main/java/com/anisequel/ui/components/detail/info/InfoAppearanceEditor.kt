package com.anisequel.ui.components.detail.info

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.anisequel.ui.components.icons.Icons
import com.anisequel.ui.components.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.data.model.displayName
import com.anisequel.data.model.formatLabel
import com.anisequel.data.model.isManga
import com.anisequel.data.model.posterColor
import com.anisequel.data.repository.InfoBackdropBlur
import com.anisequel.data.repository.InfoBackdropSource
import com.anisequel.data.repository.InfoBackdropTint
import com.anisequel.domain.ui.ProgressBarStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.BackdropFit
import com.anisequel.ui.components.PannableBackdrop
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.cards.toCoverColorOrNull
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.immersiveDisplayInsets
import java.util.Locale

/**
 * The Info page's appearance, edited on the page it changes.
 *
 * ## Why the palette is here and not only in Settings
 *
 * Settings has the same three choices, and that is the right place to *set them
 * up*. It is the wrong place to *try them*: the thing being blurred, tinted and
 * sourced is the title the reader is looking at, and a switch three screens away
 * that changes a page you cannot see is a guess. The palette opens this editor
 * over the live page, so the preview is the answer rather than a picture of it.
 *
 * ## The preview is a miniature of the page, not a swatch
 *
 * A blurred rectangle in a settings row tells the reader the blur radius. This
 * preview also puts the title, its poster, a chip row and a translucent card on
 * the artwork, which is the combination that decides whether the page is readable.
 * The card surface is the same translucent `surface` the real page uses, and the
 * tint sits below the scrim for the same reason it does there.
 *
 * ## State is owned by the caller
 *
 * Every control calls a callback; nothing here writes a preference. That is what
 * lets the same composable preview an unsaved arm later, and it keeps the editor
 * from needing a `ThemePreferences` of its own when the sheet already has one.
 */
@Composable
internal fun InfoAppearanceEditor(
    media: MediaNode,
    source: InfoBackdropSource,
    blur: InfoBackdropBlur,
    tint: InfoBackdropTint,
    progressStyle: ProgressBarStyle,
    showWatchTime: Boolean,
    showWatchOrder: Boolean,
    onSelectSource: (InfoBackdropSource) -> Unit,
    onSelectBlur: (InfoBackdropBlur) -> Unit,
    onSelectTint: (InfoBackdropTint) -> Unit,
    onSelectProgressStyle: (ProgressBarStyle) -> Unit,
    onShowWatchTimeChange: (Boolean) -> Unit,
    onShowWatchOrderChange: (Boolean) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backdropOn = source != InfoBackdropSource.OFF
    val immersive = LocalImmersiveMode.current

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("info_appearance_editor"),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // The editor is a full-screen overlay inside a dialog whose
                    // window draws under the system bars. Without this, the Back
                    // control and the "Details page" title were painted over the
                    // status-bar clock - the two rows were fighting for the same
                    // pixels.
                    .statusBarsPadding()
                    .immersiveDisplayInsets(immersive)
                    .padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val backInteraction = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onClose,
                    interactionSource = backInteraction,
                    modifier = Modifier
                        .size(48.dp)
                        .bouncyPress(
                            pressedScale = 0.9f,
                            interactionSource = backInteraction
                        )
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .testTag("info_appearance_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to the title"
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Details page",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Changes save as you pick them",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    // The Done button at the bottom of this scroll was drawn under
                    // the gesture bar; the inset belongs to the viewport rather
                    // than to the button so the last control can still scroll
                    // clear of it.
                    .navigationBarsPadding()
                    .padding(bottom = if (immersive) 12.dp else 0.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live preview",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        shape = ExpressiveShapes.pill,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = "Saves instantly",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                InfoAppearancePreview(
                    media = media,
                    source = source,
                    blur = blur,
                    tint = tint,
                    progressStyle = progressStyle
                )

                Spacer(modifier = Modifier.height(24.dp))
                AppearanceSectionHeading(
                    title = "Page artwork",
                    subtitle = "What stays behind the cards as you scroll."
                )
                Spacer(modifier = Modifier.height(10.dp))

                AppearanceGroup(
                    title = "Backdrop",
                    subtitle = "Which artwork the page keeps behind its cards."
                ) {
                    ChoiceRow(
                        options = InfoBackdropSource.entries.map { it.displayName },
                        selectedIndex = InfoBackdropSource.entries.indexOf(source),
                        testTagPrefix = "info_appearance_source",
                        storageKeys = InfoBackdropSource.entries.map { it.storageValue },
                        onSelect = { index -> onSelectSource(InfoBackdropSource.entries[index]) }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (source) {
                            InfoBackdropSource.BANNER ->
                                "The wide key visual AniList stores for the title. " +
                                    "Falls back to the poster when there is none."
                            InfoBackdropSource.COVER ->
                                "The poster itself, stretched under the whole page."
                            InfoBackdropSource.OFF ->
                                "The page stays on the app surface. The hero still " +
                                    "shows the title's artwork."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                AppearanceGroup(
                    title = "Softness",
                    subtitle = if (backdropOn) {
                        "How much detail survives the blur."
                    } else {
                        "Turn a backdrop on to choose how soft it is."
                    }
                ) {
                    ChoiceRow(
                        options = InfoBackdropBlur.entries.map { it.displayName },
                        selectedIndex = InfoBackdropBlur.entries.indexOf(blur),
                        testTagPrefix = "info_appearance_blur",
                        storageKeys = InfoBackdropBlur.entries.map { it.storageValue },
                        enabled = backdropOn,
                        onSelect = { index -> onSelectBlur(InfoBackdropBlur.entries[index]) }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                AppearanceGroup(
                    title = "Colour tint",
                    subtitle = if (backdropOn) {
                        "Blend the active theme accent into the blur, or keep the " +
                            "cover's own palette."
                    } else {
                        "Turn a backdrop on to tint it."
                    }
                ) {
                    ChoiceRow(
                        options = InfoBackdropTint.entries.map { it.displayName },
                        selectedIndex = InfoBackdropTint.entries.indexOf(tint),
                        testTagPrefix = "info_appearance_tint",
                        storageKeys = InfoBackdropTint.entries.map { it.storageValue },
                        enabled = backdropOn,
                        onSelect = { index -> onSelectTint(InfoBackdropTint.entries[index]) }
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
                AppearanceSectionHeading(
                    title = "Progress",
                    subtitle = "Choose how watched-progress bars are drawn, here and on the page at once."
                )
                Spacer(modifier = Modifier.height(10.dp))
                AppearanceGroup(
                    title = "Progress bar style",
                    subtitle = "Holding a progress card on the page opens the same choice later."
                ) {
                    ProgressStyleOptions(
                        selected = progressStyle,
                        onSelect = onSelectProgressStyle,
                        optionTagPrefix = "info_appearance_progress"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = progressStyle.blurb,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                AppearanceSectionHeading(
                    title = "Page sections",
                    subtitle = "Optional blocks that live inside the Details page."
                )
                Spacer(modifier = Modifier.height(10.dp))
                AppearanceGroup(
                    title = "Watch blocks",
                    subtitle = "Everything else stays on the page."
                ) {
                    AppearanceSwitchRow(
                        title = if (showWatchTime) "Shown" else "Hidden",
                        subtitle = if (showWatchTime) {
                            "Watched episodes times the runtime, with the share of the series."
                        } else {
                            "The page keeps the rest of its stats and progress card."
                        },
                        checked = showWatchTime,
                        onCheckedChange = onShowWatchTimeChange,
                        description = "Estimated time watched",
                        rowTag = "info_appearance_watch_time",
                        switchTag = "info_appearance_watch_time_switch"
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    AppearanceSwitchRow(
                        title = if (showWatchOrder) "Shown" else "Hidden",
                        subtitle = if (showWatchOrder) {
                            "Watch Order opens from the title capsule and shows the full franchise sequence."
                        } else {
                            "The Watch Order tab is hidden. Turn it back on here any time."
                        },
                        checked = showWatchOrder,
                        onCheckedChange = onShowWatchOrderChange,
                        description = "Watch order",
                        rowTag = "info_appearance_watch_order",
                        switchTag = "info_appearance_watch_order_switch"
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                TextButton(
                    onClick = onReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("info_appearance_reset")
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset this page to default")
                }

                Spacer(modifier = Modifier.height(10.dp))
                ExpressivePrimaryButton(
                    text = "Done",
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "info_appearance_primary_done"
                )
            }
        }
    }
}

/**
 * The miniature page: artwork, scrim, lockup and one card, in the real page's
 * order. The heights are deliberately smaller, not scaled - a poster is 64dp
 * because a preview that needs a magnifying glass is not a preview.
 */
@Composable
private fun InfoAppearancePreview(
    media: MediaNode,
    source: InfoBackdropSource,
    blur: InfoBackdropBlur,
    tint: InfoBackdropTint,
    progressStyle: ProgressBarStyle
) {
    // The preview draws the source the reader chose, not the AniList cover: a
    // preview that ignores the BetterPosters setting is a picture of an app the
    // reader does not have.
    val chosenPoster = cardPosterUrl(media)
    val banner = media.bannerImage?.takeIf { it.isNotBlank() }
    val artwork = when (source) {
        InfoBackdropSource.BANNER -> banner ?: chosenPoster
        InfoBackdropSource.COVER -> chosenPoster
        InfoBackdropSource.OFF -> null
    }
    // A live radius rather than the enum's value: the three choices are far
    // enough apart that a snap reads as the artwork being replaced, and the
    // spring is the same one the real page uses.
    // The State, not the delegated value: the radius is read inside the layer
    // below, in the draw phase, so the preview does not recompose on every frame
    // of its own spring. Crisp is radius 0: no render effect, so the preview
    // pays no offscreen layer to blur an image by nothing.
    val radius = animateDpAsState(
        targetValue = blur.radiusDp.dp,
        animationSpec = ExpressiveMotion.FastSpatialDp,
        label = "info_appearance_preview_blur"
    )
    val artworkBlur = Modifier.graphicsLayer {
        val blurRadius = radius.value.coerceAtLeast(0.dp).toPx()
        renderEffect = if (blurRadius > 0f) {
            BlurEffect(blurRadius, blurRadius, TileMode.Clamp)
        } else {
            null
        }
    }
    val surface = MaterialTheme.colorScheme.surface
    // Whether the lockup sits on a picture, not a swatch: the chip contrast
    // choice reads this flag rather than comparing a Color to Color.White.
    val onArtwork = artwork != null
    val lockupColor = if (onArtwork) Color.White else MaterialTheme.colorScheme.onSurface
    val coverFallback = media.posterColor.toCoverColorOrNull()
        ?: MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .height(408.dp)
            .testTag("info_appearance_live_preview")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (artwork != null) {
                Crossfade(
                    targetState = artwork,
                    animationSpec = ExpressiveMotion.FastEffects,
                    label = "info_appearance_preview_artwork",
                    modifier = Modifier.fillMaxSize()
                ) { active ->
                    if (banner != null && active == banner) {
                        // A wide key visual used to be drawn with `Crop` into this
                        // portrait card, and Crop keeps whichever middle slice fits:
                        // the left and right thirds of the banner were simply gone
                        // from the preview, so selecting "Banner" showed a slice of
                        // the artwork rather than the artwork. `PannableBackdrop`
                        // computes the cover fit itself and sweeps the picture across
                        // its own overflow, so the whole banner is reachable without
                        // ever leaving a gap in the card - the same component the
                        // profile's banner uses.
                        PannableBackdrop(
                            model = active,
                            contentDescription = null,
                            fit = BackdropFit.COVER,
                            drift = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(artworkBlur)
                                .background(surface)
                        )
                    } else {
                        AsyncImage(
                            model = active,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(artworkBlur)
                                .background(surface)
                        )
                    }
                }

                if (tint == InfoBackdropTint.TINTED) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to surface.copy(alpha = 0.16f),
                                0.34f to surface.copy(alpha = 0.34f),
                                0.66f to surface.copy(alpha = 0.74f),
                                1f to surface.copy(alpha = 0.94f)
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    surface
                                )
                            )
                        )
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewChip("INFO", onArtwork)
                    PreviewChip(if (media.isManga) "MANGA" else "ANIME", onArtwork)
                }

                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        AsyncImage(
                            // The preview has to show the poster the page will
                            // draw, or the reader is choosing a backdrop for a
                            // picture they will not see.
                            model = cardPosterUrl(media),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(66.dp)
                                .height(100.dp)
                                .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                                .background(coverFallback)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = lockupColor,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (media.formatLabel.isNotBlank()) {
                                    PreviewChip(
                                        media.formatLabel.uppercase(Locale.ROOT),
                                        onArtwork
                                    )
                                }
                                media.averageScore?.takeIf { it > 0 }?.let { score ->
                                    PreviewChip("$score%", onArtwork)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
                        color = surface.copy(alpha = 0.82f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Progress",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "64%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            // The real bar drawing at a fixed share with animation
                            // off: changing the picker above must show the new
                            // wave, bar or rocket instantly without replaying an
                            // entrance inside the preview.
                            InfoProgressBar(
                                progress = 0.64f,
                                style = progressStyle,
                                modifier = Modifier.fillMaxWidth(),
                                height = 32.dp,
                                entranceKey = progressStyle,
                                animate = false
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "The synopsis, the genres, the cast and your " +
                                    "progress all sit on this backdrop. Soft enough to " +
                                    "read, still the title's own colour.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewChip(label: String, onArtwork: Boolean) {
    Surface(
        shape = ExpressiveShapes.pill,
        color = if (onArtwork) {
            Color.Black.copy(alpha = 0.52f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (onArtwork) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** A section heading outside the cards, so the page reads in three clear groups. */
@Composable
private fun AppearanceSectionHeading(
    title: String,
    subtitle: String
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** One labelled block of choices, with the same card language as the page. */
@Composable
private fun AppearanceGroup(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

/**
 * A label and description beside the switch that controls a page block.
 *
 * The row tag and the switch tag both survive from the old inline rows; tests and
 * the editor's own source assertions address them by name.
 */
@Composable
private fun AppearanceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String,
    rowTag: String,
    switchTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .semantics { contentDescription = description }
                .testTag(switchTag)
        )
    }
}

/**
 * A wrapping row of single-choice chips.
 *
 * The lists are short and fit on one line at normal type size, so the row still
 * reads as one answer. At a large font scale or narrow width, a fixed Row clipped
 * the last chip; FlowRow drops it onto a second line instead. The chips hug
 * rather than taking weight, because stretching a two-option row into two huge
 * targets made the choice feel like a full-width segmented control.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceRow(
    options: List<String>,
    selectedIndex: Int,
    testTagPrefix: String,
    storageKeys: List<String>,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { index, label ->
            ExpressiveStateChip(
                label = label,
                selected = index == selectedIndex,
                onClick = { if (enabled) onSelect(index) },
                minTouchTargetHeight = 48.dp,
                role = Role.RadioButton,
                onClickLabel = "Use $label",
                // Passed through the chip's own tag slot: the chip applies its
                // own testTag after the caller's modifier, so Modifier.testTag
                // here was being overwritten and the old tags never reached the
                // semantics tree.
                testTag = "${testTagPrefix}_${storageKeys[index]}"
            )
        }
    }
    if (!enabled) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Choose a backdrop first.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
