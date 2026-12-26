package com.anisequel.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.BuildConfig
import com.anisequel.data.model.ViewerProfile
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.AniSequelTheme

/**
 * The new Settings layout's root: the same destinations as classic, arranged as a
 * two-column grid of tiles under the pinned header, toggle, search and account card.
 *
 * This is presentation only. Every destination is the same [SettingsPage] enum
 * entry, every page body is the same [SettingsPageContent] dispatch, and the
 * layout toggle only writes the stored settings_v2 preference. Classic stays the
 * default so an install that never taps the toggle draws the unchanged shelf.
 */
@Composable
internal fun SettingsLayoutToggle(
    isV2: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    SettingsButton(
        text = if (isV2) "Switch to classic Settings" else "Try new Settings",
        onClick = onToggle,
        icon = AppVectorIcons.Tune,
        variant = SettingsButtonVariant.Tonal,
        fillWidth = true,
        testTag = "settings_layout_toggle",
        modifier = modifier
    )
}

@Composable
internal fun SettingsV2Root(
    viewer: ViewerProfile?,
    watchedCount: Int?,
    missedCount: Int?,
    summaries: SettingsSummaries,
    connectionLabel: String,
    connectionHealthy: Boolean?,
    onClose: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSearchResult: (SettingsSearchResult) -> Unit,
    onCheckConnection: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onToggleLayout: () -> Unit
) {
    val hubScroll = rememberScrollState()
    val searching = searchQuery.isNotBlank()
    var wasSearching by remember { mutableStateOf(searching) }
    LaunchedEffect(searching, searchQuery) {
        val refining = searching && wasSearching
        wasSearching = searching
        if (hubScroll.value != 0) {
            if (refining) hubScroll.scrollTo(0) else hubScroll.animateScrollTo(0)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = MaxSettingsContentWidth)
                .fillMaxWidth()
        ) {
            SettingsHubHeader(onClose = onClose)
            SettingsLayoutToggle(
                isV2 = true,
                onToggle = onToggleLayout,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            SettingsSearchBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(hubScroll),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = MaxSettingsContentWidth)
                    .fillMaxWidth()
            ) {
                if (searching) {
                    SettingsSearchResults(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        onOpen = onOpenSearchResult,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    SettingsAccountCard(
                        name = viewer?.name,
                        avatarUrl = viewer?.avatar?.let { it.large ?: it.medium },
                        subtitle = v2AccountSubtitle(viewer, watchedCount, missedCount),
                        connectionLabel = connectionLabel,
                        connectionHealthy = connectionHealthy,
                        onOpenAccount = onOpenAccount,
                        onCheckConnection = onCheckConnection,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )

                    SettingsV2Catalog.hubGroups.forEachIndexed { groupIndex, group ->
                        SettingsSectionLabel(group.label)
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            group.pages.chunked(2).forEachIndexed { rowIndex, rowPages ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowPages.forEachIndexed { columnIndex, page ->
                                        val index = rowIndex * 2 + columnIndex
                                        val entry = page.entry(
                                            testTag = page.hubTestTag(),
                                            onOpen = onOpen,
                                            value = page.summaryValue(summaries)
                                        )
                                        SettingsV2Tile(
                                            entry = entry,
                                            index = index,
                                            groupIndex = groupIndex,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    repeat(2 - rowPages.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                if (!searching) {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                        SettingsVersionFooter(
                            versionName = BuildConfig.VERSION_NAME,
                            versionCode = BuildConfig.VERSION_CODE
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsV2Tile(
    entry: SettingsHubEntry,
    index: Int,
    groupIndex: Int,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val palette = settingsTilePalette()
    val scheme = MaterialTheme.colorScheme
    // The same card language as the classic hub group and SectionCard (28dp
    // extraLarge surface, surfaceContainerLow, quiet divider edge), while the
    // icon tile keeps the shared palette and the position-based silhouette so a
    // group of tiles reads as one family in either layout.
    val tileShape = ExpressiveShapes.extraLarge
    Row(
        modifier = modifier
            .heightIn(min = 140.dp)
            .bouncyPress(pressedScale = 0.97f, interactionSource = interactionSource)
            .clip(tileShape)
            .background(scheme.surfaceContainerLow)
            .border(BorderStroke(1.dp, AniSequelTheme.emphasis.divider), tileShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Open ${entry.title}"
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                entry.onClick()
            }
            .testTag(entry.testTag)
            .semantics {
                if (entry.value != null) stateDescription = entry.value
            }
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(settingsTileShape(groupIndex * 2 + index))
                        .background(palette.first),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = palette.second,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (entry.value != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = entry.value,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun SettingsPage.hubTestTag(): String = when (this) {
    SettingsPage.APPEARANCE -> "settings_row_appearance"
    SettingsPage.UI -> "settings_row_ui"
    SettingsPage.TYPE_AND_DISPLAY -> "settings_row_typedisplay"
    SettingsPage.APP_LOGO -> "settings_row_applogo"
    SettingsPage.LIBRARY -> "settings_row_library"
    SettingsPage.JOKES -> "settings_row_jokes"
    SettingsPage.SEASONAL -> "settings_row_seasonal"
    SettingsPage.NOTIFICATIONS -> "settings_row_notifications"
    SettingsPage.DEVICE -> "settings_row_device"
    SettingsPage.UPDATES -> "settings_row_updates"
    SettingsPage.ABOUT -> "settings_row_about"
    SettingsPage.ACCOUNT -> "settings_row_account"
}

private fun SettingsPage.summaryValue(summaries: SettingsSummaries): String? = when (this) {
    SettingsPage.APPEARANCE -> summaries.appearance
    SettingsPage.UI -> summaries.interfaceStyle
    SettingsPage.TYPE_AND_DISPLAY -> summaries.type
    SettingsPage.LIBRARY -> summaries.library
    SettingsPage.JOKES -> summaries.jokes
    SettingsPage.SEASONAL -> summaries.seasonal
    SettingsPage.NOTIFICATIONS -> summaries.notifications
    SettingsPage.DEVICE -> summaries.device
    SettingsPage.ABOUT -> summaries.about
    else -> null
}

private fun v2AccountSubtitle(viewer: ViewerProfile?, watched: Int?, missed: Int?): String {
    if (viewer == null) return "Browsing the demo list - connect AniList to see your own"
    val watchedLine = watched?.let { count ->
        if (count == 1) "1 title in your list" else "$count titles in your list"
    }
    val missedLine = missed?.takeIf { it > 0 }?.let { count ->
        if (count == 1) "1 sequel waiting" else "$count sequels waiting"
    }
    return listOfNotNull(watchedLine, missedLine).joinToString(" · ")
        .ifEmpty { "Your list, session and sign-in" }
}
