package com.anisequel.ui.poster

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveStateChip

private val PANEL_CORNER = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

@Composable
internal fun PosterControlsPanel(
    state: PosterExporterUiState,
    viewModel: PosterExporterViewModel,
    /**
     * The tallest the scrolling tab content may be.
     *
     * Handed down rather than derived here because only the caller knows what the
     * dialog has left: this panel used to size itself from the whole window and
     * then add the navigation-bar inset on top, which is how it ran past the bottom
     * edge on a short screen.
     */
    contentMaxHeight: Dp = 240.dp,
    modifier: Modifier = Modifier
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // No shared scroll state: one `ScrollState` for all three tabs meant the
    // incoming page composed at the outgoing page's offset for its first
    // frame, and the effect that reset it ran after that frame had drawn - a
    // one-frame jump to wherever the last tab was scrolled. Each page now
    // remembers its own inside the AnimatedContent, starting at the top.
    // The bar inset is taken out of the caller's budget rather than added to it, so
    // the last line of the tab content is above the navigation bar and not under
    // it. That is what makes the panel's bottom row reachable at all.
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabMax = (contentMaxHeight - bottomInset).coerceAtLeast(120.dp)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PANEL_CORNER,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The inset is taken out of the panel's own height, not added after
                // it: the tab content used to be capped at half the *window* and the
                // bar padding then added on top, so the panel was taller than the
                // room it had and its last line sat under the navigation bar.
                .padding(bottom = bottomInset)
                .imePadding()
                .testTag("poster_controls")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf("Design", "Content", "Output").forEachIndexed { index, label ->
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
                        .heightIn(max = tabMax)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (page) {
                        0 -> DesignTab(state, viewModel)
                        1 -> ContentTab(state, viewModel)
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
