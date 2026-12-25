package com.anisequel.ui.poster

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.ExpressiveShapes

private val PANEL_CORNER = RoundedCornerShape(topStart = ExpressiveShapes.ExtraLargeCorner, topEnd = ExpressiveShapes.ExtraLargeCorner)

@Composable
internal fun PosterControlsPanel(
    state: PosterExporterUiState,
    viewModel: PosterExporterViewModel,
    /**
     * The tallest the scrolling tab content may be.
     *
     * Handed down rather than derived here because only the caller knows what the
     * dialog has left, and the caller now nets everything out of it before it
     * arrives: the navigation-bar inset (owned by the dialog's foot spacer, for
     * the minimized state as much as this one), the fixed chrome and the preview's
     * floor. The panel used to take the inset out of its own height, which left
     * the minimized studio's status line under a 3-button navigation bar, and
     * either way a panel that adds its own inset on top of a budget already net
     * of it leaves a dead strip of panel colour above the bar.
     */
    contentMaxHeight: Dp = 240.dp,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // No shared scroll state: one `ScrollState` for all four tabs meant the
    // incoming page composed at the outgoing page's offset for its first
    // frame, and the effect that reset it ran after that frame had drawn - a
    // one-frame jump to wherever the last tab was scrolled. Each page now
    // remembers its own inside the AnimatedContent, starting at the top.
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PANEL_CORNER,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // No navigation-bar padding here: the dialog's foot spacer owns
                // that inset (see `contentMaxHeight`), and the keyboard's is the
                // one inset that belongs to this panel alone, because the fields
                // it must lift are in it.
                .imePadding()
                .testTag("poster_controls")
        ) {
            // A grabber-sized pill marks the panel as something the reader can
            // dismiss with Customize, without implying a swipe gesture the docked
            // panel does not have. It is only 4dp tall and the strip's own
            // padding was trimmed to keep the tab bar at the height the dialog's
            // budget (PANEL_TAB_BAR_HEIGHT) was measured against.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .background(
                            MaterialTheme.colorScheme.outlineVariant,
                            CircleShape
                        )
                )
            }
            // One segmented strip: the tabs are one choice (which page of
            // controls is showing), so they sit in one capsule on one surface
            // instead of reading as independent buttons that happen to be in a
            // row. Four pages now: Design, Text (placement), Content, Output.
            Surface(
                shape = ExpressiveShapes.full,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Design", "Text", "Content", "Output").forEachIndexed { index, label ->
                        ExpressiveStateChip(
                            label = label,
                            selected = tab == index,
                            onClick = { tab = index },
                            modifier = Modifier.weight(1f),
                            minTouchTargetHeight = 44.dp,
                            role = Role.Tab,
                            onClickLabel = "Show $label controls"
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    fadeIn(ExpressiveMotion.FastEffects) togetherWith
                        fadeOut(ExpressiveMotion.FastEffects)
                },
                label = "poster_controls_tab"
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = contentMaxHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (page) {
                        0 -> DesignTab(state, viewModel)
                        1 -> TextTab(state, viewModel)
                        2 -> ContentTab(state, viewModel)
                        else -> OutputTab(state, viewModel)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
internal fun ControlSection(
    title: String,
    hint: String? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            hint?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        content()
    }
}

/**
 * "This is not on the poster, and here is the switch that puts it there."
 *
 * The tagline and the episode-count styling both had a sentence like this written
 * out as a bare paragraph, in two different sections, saying the reader's words or
 * number were not being drawn - with no way to fix it from where they read it. The
 * reader had to know that the tagline lives under "Other title" in Content and
 * that the episode styling lives under "Episodes", find the switch, and come back.
 * One component, so the two notices cannot drift apart, and the action sits where
 * the sentence is: a text button, not a second switch that would duplicate the one
 * in the element list.
 */
@Composable
internal fun ControlNotice(
    text: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            // Asymmetric on purpose: the button carries its own 48dp touch target
            // and 10dp of content padding, so the card would be visibly padded
            // twice on the trailing edge.
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = AppVectorIcons.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            // The Material button keeps its 48dp minimum touch target on its own,
            // so this row's control is at least as easy to hit as a chip.
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
