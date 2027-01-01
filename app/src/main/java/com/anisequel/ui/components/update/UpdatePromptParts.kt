package com.anisequel.ui.components.update

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.update.ReleaseNoteTone
import com.anisequel.data.update.formatBytes
import com.anisequel.ui.components.ReleaseToneColors
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.releaseToneColors
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.AniSequelTheme

/**
 * The update prompt's shared pieces: arrival motion, the colour-coded hero and
 * the equal-weight action pair.
 *
 * The prompt used to be a stock [androidx.compose.material3.AlertDialog] with a
 * grey icon, a single line of body copy and two text buttons. That is the M3
 * basic dialog, and it is fine as a confirmation, but an update is the one moment
 * the app asks the reader to read a list and commit to a transfer: the release's
 * first tone should colour the surface before a word is read, the size and
 * version should be visible metadata instead of a trailing body line, and the
 * primary action should carry the same press spring and shape morph as every
 * other primary action in the app. Extracted here so the optional prompt, the
 * required screen and the permission guide cannot drift apart.
 *
 * The arrival reads the animated value inside `graphicsLayer` rather than as a
 * layout parameter: a scale/translation read by layout would re-run measure on
 * every frame of the spring.
 */
@Composable
internal fun rememberUpdateEntrance(key: Any? = Unit): State<Float> {
    val instant = ExpressiveMotion.speed == MotionStyle.INSTANT
    val resumed = rememberIsResumed()
    val entrance = remember(key) { Animatable(if (instant) 1f else 0f) }
    LaunchedEffect(key, instant, resumed) {
        if (instant) {
            entrance.snapTo(1f)
            return@LaunchedEffect
        }
        if (!resumed) return@LaunchedEffect
        entrance.animateTo(1f, ExpressiveMotion.DefaultSpatial)
    }
    return entrance.asState()
}

/**
 * Applies the arrival in the draw phase. [ExpressiveMotion.DefaultSpatial] can
 * overshoot past 1, so alpha is clamped while the scale is allowed its small
 * overshoot - the same split `StateColour` makes for colour.
 */
internal fun Modifier.updateEntrance(entrance: State<Float>): Modifier = graphicsLayer {
    val progress = entrance.value
    alpha = progress.coerceIn(0f, 1f)
    val scale = 0.94f + (0.06f * progress)
    scaleX = scale
    scaleY = scale
    translationY = (1f - progress) * 18.dp.toPx()
}

/**
 * The colour-coded header of an update surface.
 *
 * [tone] is the first release note's tone (or `NEW` when the manifest has no
 * notes), so the hero is the same colour family as the lede card in the list
 * below it: the reader sees what kind of release this is before reading the
 * title. Version and size are meta pills rather than a body line because they
 * are facts about the download, not prose.
 *
 * The icon tile is a fixed square so its decorative polygon is not stretched -
 * see `ExpressiveShapes`.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UpdateHero(
    tone: ReleaseNoteTone,
    icon: ImageVector,
    eyebrow: String,
    title: String,
    supporting: String,
    modifier: Modifier = Modifier,
    titleTag: String? = null,
    version: String? = null,
    sizeBytes: Long? = null
) {
    val palette: ReleaseToneColors = releaseToneColors(tone)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = ExpressiveShapes.largeIncreased,
        color = palette.container,
        contentColor = palette.onContainer
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(expressiveShape(ExpressiveShapes.cookie))
                        .background(palette.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = palette.onAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.onContainer.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.onContainer,
                        modifier = if (titleTag != null) {
                            Modifier.testTag(titleTag)
                        } else {
                            Modifier
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onContainer.copy(alpha = 0.86f)
            )
            if (version != null || sizeBytes != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (version != null) {
                        HeroMetaPill(
                            text = "Version $version",
                            container = palette.onContainer.copy(alpha = 0.12f),
                            content = palette.onContainer
                        )
                    }
                    if (sizeBytes != null) {
                        HeroMetaPill(
                            text = formatBytes(sizeBytes),
                            container = palette.onContainer.copy(alpha = 0.12f),
                            content = palette.onContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetaPill(text: String, container: Color, content: Color) {
    Surface(
        shape = ExpressiveShapes.full,
        color = container,
        contentColor = content
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * The prompt's action pair: dismiss on the start edge, primary on the end edge,
 * equal weight and a 48dp floor on a normal-width sheet; on a compact width or a
 * large font scale the pair stacks full-width instead of clipping its labels.
 *
 * The primary is the shared [ExpressivePrimaryButton] so a tap gets the app's
 * press spring, shape morph and contained loader; the dismiss is an outlined
 * M3 Expressive button with the same morph endpoints and boundary rung as
 * Settings' outlined actions. `dismissLabel` defaults to "Later" for the
 * optional prompt only - the required screen passes no dismiss at all and the
 * regression test reads that function's source to make sure it never grows one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UpdateActionRow(
    confirmLabel: String,
    onConfirm: () -> Unit,
    confirmTag: String,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    confirmLoading: Boolean = false,
    confirmIcon: ImageVector? = null,
    dismissLabel: String? = "Later",
    onDismiss: (() -> Unit)? = null,
    dismissTag: String? = null,
    dismissEnabled: Boolean = true
) {
    // Two equal-weight labels only fit one row while the sheet has room for
    // them and the text scale is near 1x. On a 320dp phone (about 280dp of
    // content after the sheet margins), in a short landscape drawer, or at
    // the larger accessibility text sizes, side-by-side labels wrap or lose
    // their last word. Stacking the pair full-width keeps both labels legible
    // and both touch targets at least 48dp; above that threshold the row
    // stays the M3 primary-on-end arrangement. The dismiss still comes first
    // in both shapes so the reading and focus order does not change with the
    // window size.
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stacked = maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.5f
        if (stacked) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (dismissLabel != null && onDismiss != null) {
                    UpdateDismissButton(
                        label = dismissLabel,
                        onDismiss = onDismiss,
                        tag = dismissTag,
                        enabled = dismissEnabled,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                UpdateConfirmButton(
                    label = confirmLabel,
                    onConfirm = onConfirm,
                    tag = confirmTag,
                    icon = confirmIcon,
                    enabled = confirmEnabled,
                    loading = confirmLoading,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (dismissLabel != null && onDismiss != null) {
                    UpdateDismissButton(
                        label = dismissLabel,
                        onDismiss = onDismiss,
                        tag = dismissTag,
                        enabled = dismissEnabled,
                        modifier = Modifier.weight(1f)
                    )
                }
                UpdateConfirmButton(
                    label = confirmLabel,
                    onConfirm = onConfirm,
                    tag = confirmTag,
                    icon = confirmIcon,
                    enabled = confirmEnabled,
                    loading = confirmLoading,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** The outlined dismissive half of [UpdateActionRow]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun UpdateDismissButton(
    label: String,
    onDismiss: () -> Unit,
    tag: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onDismiss,
        enabled = enabled,
        modifier = modifier
            .heightIn(min = 48.dp)
            .bouncyPress(pressedScale = 0.96f, interactionSource = source)
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier),
        shapes = ButtonDefaults.shapes(
            shape = ExpressiveShapes.large,
            pressedShape = ExpressiveShapes.pill
        ),
        border = BorderStroke(1.dp, AniSequelTheme.emphasis.boundary),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.primary,
            disabledContentColor = AniSequelTheme.emphasis.disabled
        ),
        contentPadding = ButtonDefaults.ContentPadding,
        interactionSource = source
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The shared expressive primary half of [UpdateActionRow]. */
@Composable
private fun UpdateConfirmButton(
    label: String,
    onConfirm: () -> Unit,
    tag: String,
    icon: ImageVector?,
    enabled: Boolean,
    loading: Boolean,
    modifier: Modifier = Modifier
) {
    ExpressivePrimaryButton(
        text = label,
        onClick = onConfirm,
        modifier = modifier,
        icon = icon,
        loading = loading,
        enabled = enabled,
        testTag = tag
    )
}
