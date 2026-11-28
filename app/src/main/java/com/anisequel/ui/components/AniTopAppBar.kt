package com.anisequel.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.ViewerProfile
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveMotion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniTopAppBar(
    viewer: ViewerProfile?,
    missedCount: Int,
    onOpenFilter: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotifications: (() -> Unit)? = null,
    onOpenProfile: () -> Unit,
    isRefreshing: Boolean = false,
    hasActiveFilters: Boolean = false,
    onOpenSearch: (() -> Unit)? = null,
    onOpenTiers: (() -> Unit)? = null,
    /**
     * True while the list on screen is the device's saved copy rather than a
     * live AniList answer.
     *
     * Drawn in the subtitle line, beside the account name, instead of as a pill
     * between the bar and the list. In the content it was a LazyColumn item that
     * was added and removed as the network answered, so every item below it moved
     * by its height at the exact moment the reader's eye was on the first rows -
     * and on a cold start that happened on every launch. The bar already reserves
     * a second line for the name, so the notice costs no layout.
     */
    showingSavedCopy: Boolean = false,
    scrollBehavior: androidx.compose.material3.TopAppBarScrollBehavior? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    TopAppBar(
        modifier = modifier.testTag("ani_top_app_bar"),
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            // One step stronger than the un-scrolled container. The bar used
            // `surfaceContainer` here, which in the dark palette is barely a
            // shade off `surface`, so scrolling the feed under the bar changed
            // almost nothing and the elevation signal the scroll behavior is
            // meant to give was invisible. `surfaceContainerHigh` is the first
            // step that actually reads as "content is passing under this now".
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatarButton(
                    avatarUrl = viewer?.avatar?.medium,
                    enabled = viewer != null,
                    onClick = onOpenProfile
                )

                Spacer(modifier = Modifier.width(10.dp))

                // Plain text header - profile navigation is cleanly triggered by the avatar button
                Column {
                    Text(
                        text = "AniSequel",
                        // `titleLarge` is the M3 top-app-bar title role; the bar
                        // was rendering `titleMedium`, one step small, which is
                        // why the app's own name read as a section header rather
                        // than as the screen's title.
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1
                    )
                    if (viewer != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "@${viewer.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                // The pill keeps its full label; the name is the
                                // half that can afford an ellipsis.
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (showingSavedCopy) {
                                Spacer(modifier = Modifier.width(6.dp))
                                SavedCopyPill(visible = true)
                            }
                        }
                    } else if (showingSavedCopy) {
                        SavedCopyPill(visible = true)
                    }
                }
            }
        },
        actions = {
            // One interaction source per action, shared between the `IconButton`
            // and `bouncyPress`. Without a source `bouncyPress` falls back to
            // its own pointer loop, which springs the control down on the first
            // pointer-down and releases only once the finger travels past touch
            // slop - so a finger that lands here and starts a scroll squashes
            // the icon for the whole drag and then springs back, reading as two
            // presses. Reading the button's own source emits the press on down
            // and *cancels* it the moment the gesture is claimed as a drag.
            //
            // It also puts the ripple and the scale on the same source, so the
            // highlight bounds and the press animation cannot disagree about
            // when the button is down.
            val filterSource = remember { MutableInteractionSource() }
            val refreshSource = remember { MutableInteractionSource() }
            val settingsSource = remember { MutableInteractionSource() }
            val searchSource = remember { MutableInteractionSource() }
            val tiersSource = remember { MutableInteractionSource() }

            if (onOpenSearch != null) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier
                        .bouncyPress(interactionSource = searchSource)
                        .testTag("classic_top_search"),
                    interactionSource = searchSource
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Search,
                        contentDescription = "Search anime and manga"
                    )
                }
            }

            if (onOpenTiers != null) {
                IconButton(
                    onClick = onOpenTiers,
                    modifier = Modifier
                        .bouncyPress(interactionSource = tiersSource)
                        .testTag("classic_top_tiers"),
                    interactionSource = tiersSource
                ) {
                    Icon(
                        imageVector = AppVectorIcons.TierBoard,
                        contentDescription = "Tier lists"
                    )
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onOpenFilter()
                },
                modifier = Modifier
                    .bouncyPress(interactionSource = filterSource)
                    .testTag("filter_button"),
                interactionSource = filterSource
            ) {
                BadgedBox(
                    badge = {
                        if (missedCount > 0 && hasActiveFilters) {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ) {
                                Text(text = if (missedCount > 99) "99+" else "$missedCount")
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Filter,
                        contentDescription = "Filter and sort sequels"
                    )
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onRefresh()
                },
                enabled = !isRefreshing,
                modifier = Modifier
                    .bouncyPress(interactionSource = refreshSource)
                    .testTag("refresh_button"),
                interactionSource = refreshSource
            ) {
                // A crossfade rather than an `if`: the icon and the spinner are
                // the same control in two states, and swapping them on the frame
                // the request starts read as the button being replaced. The
                // spring is the app's own, so Instant still snaps.
                AnimatedContent(
                    targetState = isRefreshing,
                    transitionSpec = {
                        // `togetherWith` binds looser than `+`, so the enter and
                        // exit groups need no parentheses around them.
                        fadeIn(ExpressiveMotion.FastEffects) +
                            scaleIn(
                                initialScale = 0.82f,
                                animationSpec = ExpressiveMotion.FastSpatial
                            ) togetherWith
                            fadeOut(ExpressiveMotion.FastEffects) +
                            scaleOut(
                                targetScale = 0.82f,
                                animationSpec = ExpressiveMotion.FastSpatial
                            ) using null
                    },
                    label = "refresh_state"
                ) { refreshing ->
                    Box(
                        // The name lives on the box, not on the icon: while the
                        // spinner replaced the icon the only described node left the
                        // tree, so TalkBack announced an unnamed disabled button for
                        // the whole refresh.
                        modifier = Modifier
                            .size(24.dp)
                            .semantics {
                                contentDescription = if (refreshing) {
                                    "Refreshing lists"
                                } else {
                                    "Refresh lists"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (refreshing) {
                            ExpressiveLoadingIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(
                                imageVector = AppVectorIcons.Refresh,
                                contentDescription = null
                            )
                        }
                    }
                }
            }

            if (onOpenNotifications != null) {
                val inboxSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onOpenNotifications()
                    },
                    modifier = Modifier
                        .bouncyPress(interactionSource = inboxSource)
                        .testTag("notifications_button"),
                    interactionSource = inboxSource
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Notifications,
                        contentDescription = "Notifications"
                    )
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onOpenSettings()
                },
                modifier = Modifier
                    .bouncyPress(interactionSource = settingsSource)
                    .testTag("settings_button"),
                interactionSource = settingsSource
            ) {
                Icon(
                    imageVector = AppVectorIcons.Settings,
                    contentDescription = "Settings and account"
                )
            }
        }
    )
}
