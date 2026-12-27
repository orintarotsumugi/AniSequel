package com.anisequel.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.AniSequelTheme

/** How much weight a settings action carries. */
enum class SettingsButtonVariant {
    /** The one action the section is actually about. */
    Filled,

    /** A real action, but not the main one - a peer of [Filled]. */
    Tonal,

    /** A legitimate action the user may decline. */
    Outlined,

    /** Tertiary: a link out, or something easily repeated. */
    Text
}

/**
 * The M3 Expressive shape pair every Settings button morphs between.
 *
 * The expressive Button overloads own the shape animation; this only names the
 * two endpoints so the settings family keeps the app's large-corner rest and
 * capsule press instead of M3's default pill-to-small-corner pair.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun settingsButtonShapes(): ButtonShapes =
    ButtonDefaults.shapes(
        shape = ExpressiveShapes.large,
        pressedShape = ExpressiveShapes.pill
    )

/** Smaller preview buttons keep the same press morph at the small corner. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun settingsSmallButtonShapes(): ButtonShapes =
    ButtonDefaults.shapes(
        shape = ExpressiveShapes.small,
        pressedShape = ExpressiveShapes.pill
    )

/** M3 Expressive icon-button shape morph for Settings' icon actions. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun settingsIconButtonShapes(): IconButtonShapes =
    IconButtonDefaults.shapes()

/**
 * The button every Settings action is drawn with.
 *
 * Settings had five hand-written buttons across three files, and they did not
 * agree with each other: heights of 50, 48 and whatever the Material default
 * happened to be, corners on `shapes.small` while every card around them used
 * `shapes.medium`, and icons at 14, 16 and 18dp. Beside cards at 18dp corners a
 * 12dp button reads as a different app that happens to be on the same screen,
 * and the ragged edge is most visible in the update card, where "Not now" and
 * "Download" sat side by side at whatever width their labels happened to be.
 *
 * One component fixes all of it at once: a single height, one corner radius
 * shared with the cards, and a 18dp icon slot. [variant] carries the emphasis,
 * so the visual hierarchy stops depending on which file a button was written
 * in.
 *
 * The height is 48dp rather than the Material default, which is the same height
 * `ExpressivePrimaryButton` already uses - so a settings action and a card
 * action now read as one control family across the app.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    variant: SettingsButtonVariant = SettingsButtonVariant.Filled,
    enabled: Boolean = true,
    /**
     * Shows the shared wavy loading indicator in the icon slot while the action
     * is in flight. The caller owns both [enabled] and the label swap so a
     * saving button can say "Saving…" and stay inert until the write lands.
     */
    loading: Boolean = false,
    /**
     * Overrides the enabled content colour for the one case the theme roles do
     * not cover: a destructive action that is still a Text link. Disabled still
     * falls back to the shared disabled content tone so it reads as inert.
     */
    contentColor: Color? = null,
    /** Stretches to the card's width. Right for a lone action, wrong for a pair. */
    fillWidth: Boolean = false,
    /**
     * Overrides the generated tag. Pass one wherever an existing test or an
     * external automation already selects this button by name, so restyling
     * cannot silently detach it.
     */
    testTag: String? = null
) {
    // A minimum height for every variant, not a fixed one. The fixed 48dp the
    // filled variants used clipped their label at a large reading scale: the
    // label is one line of `labelLarge` in sp, so at 175% it is taller than the
    // 48dp it was pinned into and the button drew a cut-off word. Text buttons
    // already grew (`heightIn`); they are links, not controls, so they grow
    // instead of fixing. One rule now: 48dp is the floor the touch target
    // stands on, and a label that needs more gets more. The old fixed 40dp
    // undercut the floor outright - and where two text buttons stack (Show /
    // Delete in Diagnostics) the targets sat 4dp apart.
    val heightModifier = Modifier.heightIn(min = 48.dp)

    // Shared with `bouncyPress` so the press comes from each button's own
    // `clickable` - which cancels the moment the gesture is claimed as a drag -
    // rather than from `bouncyPress`'s fallback pointer loop, which springs the
    // control down on the first pointer-down and holds it for the whole of a
    // scroll. One source for all four variants, since only one is ever drawn.
    val interactionSource = remember { MutableInteractionSource() }
    // M3 Expressive's own Button overloads animate the shape morph from the
    // interaction source; the app only names the two endpoints. This replaced a
    // hand-rolled `animateDpAsState` corner radius, which duplicated the
    // library's morph and could drift from its motion tokens.
    val shapes = settingsButtonShapes()
    // Baseline padding rather than contentPaddingFor(48.dp): the button grows
    // via heightIn at large text sizes, and padding computed for a fixed 48dp
    // height squeezed the label once it outgrew that assumption.
    val contentPadding = ButtonDefaults.ContentPadding
    val baseModifier = modifier
        .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
        .then(heightModifier)
        .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
        .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)

    val label: @Composable RowScope.() -> Unit = {
        if (loading) {
            ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            // Filled and tonal are the variants that have to shout across a
            // card; outlined and text are already quiet, and bolding them too
            // makes a row of them look like a row of commands.
            fontWeight = if (variant == SettingsButtonVariant.Text) {
                FontWeight.Medium
            } else {
                FontWeight.SemiBold
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    // M3's disabled container is `surface` at 12% alpha over whatever is
    // behind it. Inside a `surfaceContainerLow` card that lands within a couple
    // of points of the card's own colour, so a disabled button stops reading as
    // a button and starts reading as a rendering mistake - which is exactly how
    // "Save" looked next to its field. Naming the disabled container explicitly
    // keeps the shape legible and still clearly inert.
    val disabledContainer = MaterialTheme.colorScheme.surfaceContainerHighest
    val disabledContent = MaterialTheme.colorScheme.onSurfaceVariant

    when (variant) {
        SettingsButtonVariant.Filled -> Button(
            onClick = onClick,
            enabled = enabled,
            modifier = baseModifier,
            shapes = shapes,
            colors = ButtonDefaults.buttonColors(
                contentColor = contentColor ?: MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = disabledContainer,
                disabledContentColor = disabledContent
            ),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = label
        )

        SettingsButtonVariant.Tonal -> FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            modifier = baseModifier,
            shapes = shapes,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = contentColor ?: MaterialTheme.colorScheme.onPrimaryContainer,
                disabledContainerColor = disabledContainer,
                disabledContentColor = disabledContent
            ),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = label
        )

        SettingsButtonVariant.Outlined -> OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = baseModifier,
            shapes = shapes,
            // The boundary rung, not M3's `outlineVariant` border: on the
            // `surfaceContainerLow` cards these buttons sit in, the plain
            // outline measured ~1.4:1 and the button's edge vanished - the
            // same failure the preview-card frames already fixed by naming
            // `AniSequelTheme.emphasis.boundary` instead. The 1.5 colour
            // object carries no border colours, so the stroke is named here.
            border = BorderStroke(1.dp, AniSequelTheme.emphasis.boundary),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = contentColor ?: MaterialTheme.colorScheme.primary,
                disabledContentColor = disabledContent
            ),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = label
        )

        SettingsButtonVariant.Text -> TextButton(
            onClick = onClick,
            enabled = enabled,
            modifier = baseModifier,
            shapes = shapes,
            colors = ButtonDefaults.textButtonColors(
                contentColor = contentColor ?: MaterialTheme.colorScheme.primary,
                // The other three variants name their disabled colours; this one
                // did not, so a disabled text button fell back to M3's 38% alpha
                // while its neighbours used `onSurfaceVariant` - the same control
                // family reading as two different kinds of dead.
                disabledContentColor = disabledContent
            ),
            contentPadding = contentPadding,
            interactionSource = interactionSource,
            content = label
        )
    }
}