package com.anisequel.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisequel.BuildConfig
import com.anisequel.data.model.ViewerProfile

/**
 * The single Settings hub used by both layouts.
 *
 * The two roots this replaces had already drifted: classic kept its own copy of
 * the account card, three hard-coded row lists and every summary value, while
 * v2 drew the same destinations as a two-column tile grid. The grid was the only
 * part the new layout changed here and it was the part that made the hub stop
 * reading like the shelf the rest of the app uses. This root keeps the classic
 * grouped-card look - one [SettingsHubGroup] per section, with rows inside the
 * card and hairlines between them - and takes its order and labels from
 * [SettingsV2Catalog], so there is one definition of the shelf rather than two.
 *
 * Every title, subtitle, current value, test tag, callback and the
 * account/search/version-footer contract is unchanged from the classic shelf.
 * The top layout toggle is gone: the hub is not the place to switch presentations,
 * and the shelf always opens with the grouped-card design.
 */
@Composable
internal fun SettingsHubRoot(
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
    onSearchQueryChange: (String) -> Unit
) {
    // Hoisted out of the scroll so switching into and out of search can put the
    // reader at the top of the list they just started reading. Search results
    // replace the shelf below the pinned header and field.
    val hubScroll = rememberScrollState()
    val searching = searchQuery.isNotBlank()
    var wasSearching by remember { mutableStateOf(searching) }
    LaunchedEffect(searching, searchQuery) {
        // A refined query is a different list, not a new mode, so it snaps instead
        // of animating; the first search and leaving it move the list out of or
        // back into the field's way.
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
                // Keep this a plain `if`. Wrapping the two branches in
                // `AnimatedContent` places the shelf's direct children (account card,
                // labels, groups) on top of one another - the 2.5.4 overlap. A
                // crossfade is also wrong here: query typing replaces one list with
                // another instead of moving between two places.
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
                        // `large` first: the tile is 52dp, and AniList's medium
                        // avatar is the one sized for a 36dp row.
                        avatarUrl = viewer?.avatar?.let { it.large ?: it.medium },
                        subtitle = accountSubtitle(viewer, watchedCount, missedCount),
                        connectionLabel = connectionLabel,
                        connectionHealthy = connectionHealthy,
                        onOpenAccount = onOpenAccount,
                        onCheckConnection = onCheckConnection,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )

                    SettingsV2Catalog.hubGroups.forEach { group ->
                        SettingsSectionLabel(group.label)
                        SettingsHubGroup(
                            entries = group.pages.map { page ->
                                page.entry(
                                    testTag = page.hubTestTag(),
                                    onOpen = onOpen,
                                    value = page.summaryValue(summaries)
                                )
                            },
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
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

private fun SettingsPage.hubTestTag(): String = when (this) {
    SettingsPage.APPEARANCE -> "settings_row_appearance"
    SettingsPage.UI -> "settings_row_ui"
    SettingsPage.MOTION -> "settings_row_motion"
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
    SettingsPage.MOTION -> summaries.motion
    SettingsPage.TYPE_AND_DISPLAY -> summaries.type
    SettingsPage.LIBRARY -> summaries.library
    SettingsPage.JOKES -> summaries.jokes
    SettingsPage.SEASONAL -> summaries.seasonal
    SettingsPage.NOTIFICATIONS -> summaries.notifications
    SettingsPage.DEVICE -> summaries.device
    SettingsPage.ABOUT -> summaries.about
    else -> null
}

/**
 * The account card's second line.
 *
 * "Your list, session and sign-in" described the *page* the card opens, which the
 * chevron already promises. The counts describe the list the card is about, and
 * they are the numbers the dashboard has already loaded - a reader who came to
 * Settings to check "is this my account" gets an answer with evidence. Both are
 * absent until the list's first load answers, and an absent count draws no claim
 * rather than a zero.
 */
private fun accountSubtitle(viewer: ViewerProfile?, watched: Int?, missed: Int?): String {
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
