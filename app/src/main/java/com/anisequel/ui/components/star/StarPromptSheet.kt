@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.anisequel.ui.components.star

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.screens.settings.SettingsButton
import com.anisequel.ui.screens.settings.SettingsButtonVariant
import com.anisequel.ui.theme.AniSequelTheme

/**
 * The star request, as a Material 3 Expressive bottom sheet.
 *
 * It follows the update drawer rather than a centre dialog: the app stays
 * visible behind the scrim, the ask sits in a tonal hero card, and the actions
 * are pinned to the bottom edge clear of the navigation bar. A sheet is also
 * easier to dismiss by accident than a dialog, which is the right weight for a
 * polite request - swiping it away is "Not now", not "never".
 *
 * The action pair stacks below 300dp of sheet width or at 1.5x text, the same
 * adaptive rule as the update and connection sheets, so neither label is cut
 * off on a small phone or at large accessibility text sizes. "Never show
 * again" sits below the pair as a quiet text action so it is deliberate rather
 * than the easiest way to close the sheet.
 */
@Composable
internal fun StarPromptSheet(
    onStar: () -> Unit,
    onNeverShowAgain: () -> Unit,
    onDismissed: () -> Unit
) {
    val sheetState = rememberFullHeightSheetState()
    val dismissSheet = rememberSheetDismissal(sheetState, onDismissed)

    ModalBottomSheet(
        onDismissRequest = { dismissSheet() },
        sheetState = sheetState,
        // Full safeDrawing inset set: the three-button navigation bar can move
        // to the side in landscape, and a cutout can sit there too. Passing the
        // whole set keeps the body and pinned actions clear on every orientation.
        contentWindowInsets = { WindowInsets.safeDrawing },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
            )
        },
        modifier = Modifier.testTag("star_prompt")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // One weighted scroll region keeps short copy compact
                    // (fill = false) while still letting a large text scale
                    // scroll against the cabinet instead of clipping the hero.
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                StarPromptHero()
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "You can find this link again in Settings → About & support.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = AniSequelTheme.emphasis.divider
            )
            StarPromptActions(
                onStar = {
                    onStar()
                    dismissSheet()
                },
                onNeverShowAgain = {
                    onNeverShowAgain()
                    dismissSheet()
                },
                onNotNow = { dismissSheet() }
            )
        }
    }
}

/** The tonal ask: a star tile, the request and why it matters. */
@Composable
private fun StarPromptHero() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = ExpressiveShapes.largeIncreased,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(expressiveShape(ExpressiveShapes.cookie))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Help the project",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Give AniSequel a star",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "AniSequel is free, ad-free and built in the open. A star on " +
                    "GitHub takes a second and helps other anime fans find their next sequel.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f)
            )
        }
    }
}

/** Pinned footer: decline, the primary ask, and the permanent opt-out. */
@Composable
private fun StarPromptActions(
    onStar: () -> Unit,
    onNeverShowAgain: () -> Unit,
    onNotNow: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.5f
            if (stacked) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsButton(
                        text = "Not now",
                        variant = SettingsButtonVariant.Outlined,
                        onClick = onNotNow,
                        fillWidth = true,
                        testTag = "star_prompt_not_now"
                    )
                    SettingsButton(
                        text = "Star on GitHub",
                        variant = SettingsButtonVariant.Filled,
                        onClick = onStar,
                        fillWidth = true,
                        testTag = "star_prompt_star"
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsButton(
                        text = "Not now",
                        variant = SettingsButtonVariant.Outlined,
                        onClick = onNotNow,
                        modifier = Modifier.weight(1f),
                        testTag = "star_prompt_not_now"
                    )
                    SettingsButton(
                        text = "Star on GitHub",
                        variant = SettingsButtonVariant.Filled,
                        onClick = onStar,
                        modifier = Modifier.weight(1f),
                        testTag = "star_prompt_star"
                    )
                }
            }
        }
        SettingsButton(
            text = "Never show again",
            variant = SettingsButtonVariant.Text,
            onClick = onNeverShowAgain,
            fillWidth = true,
            testTag = "star_prompt_never"
        )
    }
}
