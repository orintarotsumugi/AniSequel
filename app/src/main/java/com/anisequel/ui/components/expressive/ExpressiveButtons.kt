package com.anisequel.ui.components.expressive

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private const val EXPRESSIVE_TAG = "expressive_"

/**
 * High-emphasis primary action button with contained morphing loading state and tactile spring press.
 */
@Composable
fun ExpressivePrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    /**
     * The node's test tag, defaulted to the shared one.
     *
     * A parameter rather than a caller-supplied `Modifier.testTag`: test tags are
     * separate semantics properties on the same node, and this composable's own
     * `.testTag` is applied after the caller's modifier, so the last one wins. A
     * screen that needs its own tag has to be able to replace this one.
     */
    testTag: String = "${EXPRESSIVE_TAG}primary_button"
) {
    // Shared with `bouncyPress` so the press comes from the `Button`, which knows
    // the difference between a tap and a drag. Without it, `bouncyPress` installs
    // a pointer-input loop that calls this button pressed the instant a finger
    // lands and releases it when the finger travels - so a drag that started on
    // this button could spring it twice, which on the app's primary action is
    // both wrong and very visible.
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // The shape morph: the button rests as the theme's medium rounded rectangle
    // and rounds into a true capsule while it is pressed, which is Material 3
    // Expressive's press behaviour and the one shape change this control was
    // missing. The capsule endpoint is `ExpressiveShapes.full` (percent-based),
    // so it stays a true capsule at whatever height the button settles to -
    // including a button grown by the reader's text-size setting - rather than
    // needing a radius fixed to one measured height. The same endpoint is what
    // `loading` morphs to, so a tap that becomes a request is one continuous
    // change instead of two.
    val shapeProgress = animateFloatAsState(
        targetValue = if (loading || pressed) 1f else 0f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "button_shape_progress"
    )

    Button(
        onClick = onClick,
        // Disabled while a request is in flight, so a second press cannot start a
        // second one. Its *colours* stay the primary pair while loading: the
        // default disabled container is a pale `onSurface` tint, and the loader
        // is drawn in `onPrimary` - white on near-white in the light theme, which
        // is indistinguishable from no loader at all. This was wrong before the
        // content swap was animated, and the animation only made it obvious.
        enabled = enabled && !loading,
        modifier = modifier
            // A floor of 48dp, not a fixed height. This is the app's primary
            // action and its label is `labelLarge`, which the reader's Text size
            // setting scales to 175%; at that size the label plus the button's
            // content padding is taller than 48dp, and the fixed height cut the
            // words rather than growing. The press morphs to the percent-based
            // `full` capsule, so a grown button still becomes a true capsule
            // instead of losing the rounding to a fixed 48dp radius.
            .heightIn(min = 48.dp)
            .bouncyPress(pressedScale = 0.96f, interactionSource = interactionSource)
            .testTag(testTag),
        shape = ExpressiveShapes.morph(
            from = ExpressiveShapes.medium,
            to = ExpressiveShapes.full,
            progress = shapeProgress.value
        ),
        colors = if (loading) {
            ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.primary,
                disabledContentColor = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            ButtonDefaults.buttonColors()
        },
        interactionSource = interactionSource
    ) {
        // A crossfade with a scale, the same two-state swap the refresh control
        // and the board's lock use. The label and the loader are one control in
        // two states; before this they swapped in a single frame, so a button
        // that started a request visibly blinked, and a non-full-width one lost
        // its width in the same frame. `AnimatedContent` animates its own box,
        // which is what carries the width from the label to the 22dp loader.
        AnimatedContent(
            targetState = loading,
            transitionSpec = {
                // `togetherWith` binds looser than `+`, so each enter/exit pair
                // groups without parentheses around it. `using` attaches the box
                // animation to the finished transition; `AnimatedContent` itself
                // has no `sizeTransform` parameter in the Compose version this
                // repo pins - the box animation lives on the content transform.
                fadeIn(ExpressiveMotion.FastEffects) + scaleIn(
                    initialScale = 0.82f,
                    animationSpec = ExpressiveMotion.FastSpatial
                ) togetherWith
                    fadeOut(ExpressiveMotion.FastEffects) + scaleOut(
                        targetScale = 0.82f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    ) using SizeTransform(clip = false) { _, _ ->
                    ExpressiveMotion.FastSpatialSize
                }
            },
            label = "button_loading"
        ) { busy ->
            if (busy) {
                ExpressiveContainedLoadingIndicator(
                    modifier = Modifier.size(22.dp),
                    containerColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f),
                    indicatorColor = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(text, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Circular action icon button with badged count or status indicator.
 */
@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    val accessibilityLabel = if (badge != null) {
        "$contentDescription, $badge"
    } else {
        contentDescription
    }
    Box(modifier = modifier) {
        val interactionSource = remember { MutableInteractionSource() }
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .bouncyPress(pressedScale = 0.92f, interactionSource = interactionSource)
                // The badge used to be a sibling of the IconButton, so its count
                // never reached the button's own accessibility node and a screen
                // reader announced "Notifications" without saying there were 4.
                .semantics {
                    this.contentDescription = accessibilityLabel
                }
                .testTag("${EXPRESSIVE_TAG}icon_badge_$contentDescription"),
            interactionSource = interactionSource
        ) {
            Icon(imageVector = icon, contentDescription = null)
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 2.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(MaterialTheme.colorScheme.tertiary)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
