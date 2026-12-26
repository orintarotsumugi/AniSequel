package com.anisequel.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.launch

/**
 * A flat Settings page in the new layout: a pinned row of section chips above the
 * page's existing single scroll.
 *
 * The chips are filtered against the [SectionCard]s that actually registered an
 * anchor while the page is composed. That matters on pages with conditional cards
 * - the account page swaps its demo card for the profile when signed in - so the
 * index never offers a jump to a section that is not on screen.
 *
 * The page body itself is unchanged: it still owns its scroll, drafts and actions,
 * and this shell only supplies the anchor registry and the jump control.
 */
@Composable
internal fun SettingsV2Studio(
    page: SettingsPage,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val registry = remember(page) { SettingsV2AnchorRegistry() }
    val scope = rememberCoroutineScope()
    val available = SettingsV2Catalog.studioSections(page)
        .filter { title -> registry.anchors.containsKey(title) }

    CompositionLocalProvider(LocalSettingsV2Anchors provides registry) {
        Column(modifier = modifier.fillMaxSize()) {
            if (available.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                        .testTag("settings_v2_section_index"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    available.forEach { title ->
                        SettingsV2IndexChip(
                            title = title,
                            onClick = {
                                scope.launch {
                                    registry.requesterFor(title)?.bringIntoView()
                                }
                            }
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsV2IndexChip(
    title: String,
    onClick: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    // `full` rather than the legacy `pill` alias: Material 3 Expressive renamed
    // the capsule to full, and this is a new control. The border is the control
    // boundary tone (as on the shared choice chip); cards use `divider` because
    // their edge is a quiet surface boundary rather than an actionable outline.
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .bouncyPress(pressedScale = 0.95f, interactionSource = interactionSource)
            .clip(ExpressiveShapes.full)
            .background(scheme.surfaceContainerHigh)
            .border(
                BorderStroke(1.dp, AniSequelTheme.emphasis.boundary),
                ExpressiveShapes.full
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Jump to $title"
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("settings_v2_index_${title.lowercase().replace(' ', '_')}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
