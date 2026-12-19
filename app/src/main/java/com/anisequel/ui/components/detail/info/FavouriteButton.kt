package com.anisequel.ui.components.detail.info

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.rememberVerdictColor
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.bouncyPress

/**
 * The one favourite control, shared by the title page's hero and its docked bar.
 *
 * ## Why one composable for two surfaces
 *
 * The two controls are 300dp apart and are the same control. When they were drawn
 * separately, the failure mode is not visual: one is filled after a toggle and the
 * other is still outlined because they each held their own copy of the state. One
 * component with `isFavourite` passed in cannot disagree with itself, and the state
 * itself lives in the page's owner rather than in either control.
 *
 * ## The two states, and why the ink is a parameter
 *
 * `isFavourite` decides the glyph - filled or outlined - in both places, so the
 * *state* reads the same wherever it is drawn. Where the ink comes from cannot be
 * the same: the hero sits over arbitrary artwork, where only the chrome's own white
 * is guaranteed to read, and the docked bar sits on a themed surface where the page
 * accent can carry the state. So the caller supplies [tint] for the resting state
 * and this control uses the theme accent for the active one - with the optional
 * [activeDisc], the hero also fills the touch circle with that accent and draws the
 * heart in `onPrimary`, which is a contrast pair Material guarantees. That disc is
 * what keeps "favourited" recognisable on a white sky, and it is a state, not
 * decoration: nothing is drawn behind the heart until it is a favourite.
 *
 * ## Loading
 *
 * [isBusy] disables the tap instead of replacing the heart with a spinner: the
 * toggle is optimistic, so the reader is already looking at the state they asked
 * for, and a spinner over it would hide the answer they are waiting for. The tap
 * guard matters more than the pixels - a second tap during the request would invert
 * a state the server is still receiving.
 */
@Composable
internal fun FavouriteButton(
    isFavourite: Boolean,
    isBusy: Boolean,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeDisc: Boolean = false,
    /**
     * A circle drawn behind the heart at rest, or null for a surface that already has
     * one.
     *
     * The title page's hero and its docked bar put this control inside their own glass,
     * so it draws nothing behind itself there. A person's or a studio's page draws it
     * straight on artwork or on the app's own surface, and a white heart on a pale
     * banner is invisible - the same argument the hero's chrome makes. It is a parameter
     * rather than always-on for that reason.
     */
    container: Color? = null
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    val ink = rememberVerdictColor(
        resolved = enabled && isFavourite,
        failed = enabled && isFavourite && activeDisc,
        whenUnresolved = favouriteRestingInk(enabled, tint),
        whenPassed = accent,
        whenFailed = onAccent,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "favourite_ink"
    )
    val pressContainer = rememberStateColor(
        active = pressed,
        whenInactive = Color.Transparent,
        whenActive = tint.copy(alpha = 0.18f),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "favourite_press_container"
    )
    // Read in the draw phase by `background`, and clamped because a spring can
    // overshoot past 1 and `Color.copy` rejects an out-of-range alpha.
    val disc: State<Float> = animateFloatAsState(
        targetValue = favouriteDiscTarget(activeDisc, isFavourite),
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "favourite_disc"
    )

    val label = favouriteLabel(enabled = enabled, isFavourite = isFavourite)

    Box(
        modifier = modifier
            .size(48.dp)
            .bouncyPress(pressedScale = 0.84f, interactionSource = interactionSource)
            // Before the backgrounds, so the busy dimming covers the disc and the
            // press wash rather than only the glyph inside the layer.
            .graphicsLayer { alpha = favouriteBusyAlpha(isBusy) }
            .clip(CircleShape)
            // Every fill is inside the clip. The press wash used to be drawn before
            // it - `Modifier.background` with no shape, above the clip - so a press
            // painted a square behind a round control, one frame of a rectangle the
            // size of the button showing at its corners.
            .background(container ?: Color.Transparent)
            .background(pressContainer)
            .favouriteDisc(disc, accent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled && !isBusy,
                role = Role.Button,
                onClickLabel = label,
                onClick = {
                    // The same light tick the app's other state toggles use. Before
                    // the request, not after: the feedback belongs to the press, and
                    // the answer can be a second away.
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .favouriteSemantics(
                label = label,
                isFavourite = isFavourite,
                enabled = enabled,
                isBusy = isBusy
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isFavourite,
            // The heart pops rather than cross-fades. `scaleIn` on the bouncy token
            // is the whole animation: no particles, no loop, and it settles on the
            // frame after the state does.
            transitionSpec = {
                // Named, because `a + b togetherWith c` groups as `a + (b togetherWith
                // c)` - infix binds tighter than `+` - and the heart would cross-fade
                // while the disc scaled.
                val enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleIn(
                        initialScale = 0.6f,
                        animationSpec = ExpressiveMotion.SuperBouncy
                    )
                enter togetherWith fadeOut(animationSpec = ExpressiveMotion.FastEffects)
            },
            label = "favourite_icon"
        ) { favourite ->
            FavouriteGlyph(favourite = favourite, ink = ink)
        }
    }
}

private fun favouriteRestingInk(enabled: Boolean, tint: Color): Color =
    if (enabled) tint else tint.copy(alpha = 0.38f)

private fun favouriteDiscTarget(activeDisc: Boolean, isFavourite: Boolean): Float =
    if (activeDisc && isFavourite) 1f else 0f

private fun favouriteBusyAlpha(isBusy: Boolean): Float = if (isBusy) 0.6f else 1f

private fun Modifier.favouriteDisc(
    disc: State<Float>,
    accent: Color
): Modifier = drawBehind {
    val alpha = disc.value.coerceIn(0f, 1f)
    if (alpha > 0f) drawCircle(color = accent.copy(alpha = alpha))
}

private fun Modifier.favouriteSemantics(
    label: String,
    isFavourite: Boolean,
    enabled: Boolean,
    isBusy: Boolean
): Modifier = semantics {
    contentDescription = label
    stateDescription = if (isFavourite) {
        "In your favourites"
    } else {
        "Not in your favourites"
    }
    if (!enabled || isBusy) disabled()
}

@Composable
private fun FavouriteGlyph(favourite: Boolean, ink: Color) {
    Icon(
        imageVector = if (favourite) {
            AppVectorIcons.FavouriteOn
        } else {
            AppVectorIcons.FavouriteOff
        },
        // The control's semantics carry the name and the state; the glyph
        // must not repeat them to a screen reader.
        contentDescription = null,
        tint = ink,
        modifier = Modifier.size(20.dp)
    )
}

/**
 * What the control is called, and what its tap does.
 *
 * Disabled is its own sentence: "Add to favourites" on a title AniList blocks, or on
 * a page with no session to write with, would describe a tap that cannot happen.
 */
private fun favouriteLabel(enabled: Boolean, isFavourite: Boolean): String = when {
    !enabled -> "Favourites are unavailable for this title"
    isFavourite -> "Remove from favourites"
    else -> "Add to favourites"
}
