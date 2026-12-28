/*
 * AniList account-settings card adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0, with the list row-order choice from Dantotsu
 * (https://github.com/itsmechinmoy/Dantotsu) by itsmechinmoy
 * (https://github.com/itsmechinmoy) - an amazing app. Upstream references:
 * AniSync's presentation/settings/AniListOptionsScreen.kt (option labels,
 * merge presets and profile colours); Dantotsu's
 * settings/AnilistSettingsActivity.kt and connections/anilist/AnilistQueries.kt
 * (rowOrder values). Reimplemented with AniSequel's SectionCard, SwitchRow and
 * SettingsChoiceChip components; no upstream composable code was copied. See
 * THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.AccountOptionsPatch
import com.anisequel.data.model.AniListAccountOptions
import com.anisequel.data.model.AniListListActivityStatus
import com.anisequel.data.model.AniListScoreFormat
import com.anisequel.data.model.AniListStaffNameLanguage
import com.anisequel.data.model.AniListTitleLanguage
import com.anisequel.data.repository.AniListRepository
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The signed-in account's server-side AniList preferences.
 *
 * These are not local switches: every change is an `UpdateUser` mutation so the
 * choice follows the account to the AniList website. The card therefore reads
 * fresh on entry, shows a loading/error state instead of inventing defaults, and
 * disables every control while one write is in flight so two taps cannot race
 * each other. Field labels and presets follow AniSync's AniList options screen;
 * the row-order choice comes from Dantotsu's AniList settings.
 */
@Composable
internal fun AniListAccountOptionsCard(
    repository: AniListRepository,
    modifier: Modifier = Modifier
) {
    var options by remember { mutableStateOf<AniListAccountOptions?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var savedNotice by remember { mutableStateOf(false) }
    var reloadToken by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(repository, reloadToken) {
        loading = true
        loadError = null
        saveError = null
        savedNotice = false
        repository.getAccountOptions().fold(
            onSuccess = {
                options = it
                loading = false
            },
            onFailure = {
                loadError = it.message ?: "Couldn't load your AniList settings."
                loading = false
            }
        )
    }

    fun applyPatch(patch: AccountOptionsPatch) {
        if (saving) return
        saving = true
        saveError = null
        savedNotice = false
        scope.launch {
            repository.updateAccountOptions(patch).fold(
                onSuccess = {
                    options = it
                    savedNotice = true
                    saving = false
                },
                onFailure = {
                    saveError = it.message ?: "Couldn't save that to AniList."
                    saving = false
                }
            )
        }
    }

    SectionCard(
        title = "AniList account settings",
        icon = AppVectorIcons.SectionAniList,
        subtitle = "Stored on AniList and synced with the website",
        modifier = modifier
    ) {
        CollapsibleText(
            text = "These settings belong to your AniList account, not just this " +
                "device. Changing one updates AniList itself and appears on the website.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(14.dp))
        AccountOptionsBody(
            options = options,
            loading = loading,
            loadError = loadError,
            enabled = !saving,
            onRetry = { reloadToken++ },
            onPatch = { patch -> applyPatch(patch) }
        )
        if (saving) {
            Spacer(modifier = Modifier.height(12.dp))
            AccountOptionsStatusRow(text = "Saving to AniList…", tag = "account_options_saving")
        }
        if (saveError != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = saveError ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("account_options_save_error")
            )
        }
        if (savedNotice) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Saved to AniList",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AccountOptionsBody(
    options: AniListAccountOptions?,
    loading: Boolean,
    loadError: String?,
    enabled: Boolean,
    onRetry: () -> Unit,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    when {
        options == null && loading -> AccountOptionsStatusRow(
            text = "Loading your AniList settings…",
            tag = "account_options_loading",
            style = MaterialTheme.typography.bodyMedium
        )
        options == null && loadError != null -> {
            Text(
                text = loadError ?: "Couldn't load your AniList settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(10.dp))
            SettingsButton(
                text = "Retry",
                onClick = onRetry,
                variant = SettingsButtonVariant.Tonal,
                testTag = "account_options_retry"
            )
        }
        options != null -> AccountOptionsControls(
            options = options,
            enabled = enabled,
            onPatch = onPatch
        )
    }
}

@Composable
private fun AccountOptionsStatusRow(
    text: String,
    tag: String,
    style: TextStyle = MaterialTheme.typography.bodySmall
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag(tag)
    ) {
        ExpressiveLoadingIndicator(modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AccountOptionsControls(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    AdultContentSection(options, enabled, onPatch)
    SectionGap()
    TitleLanguageSection(options, enabled, onPatch)
    SectionGap()
    StaffNameSection(options, enabled, onPatch)
    SectionGap()
    ScoreFormatSection(options, enabled, onPatch)
    SectionGap()
    RowOrderSection(options, enabled, onPatch)
    SectionGap()
    SocialSection(options, enabled, onPatch)
    SectionGap()
    ActivityMergeSection(options, enabled, onPatch)
    SectionGap()
    ListActivitySection(options, enabled, onPatch)
    SectionGap()
    ProfileColorSection(options, enabled, onPatch)
}

@Composable
private fun SectionGap() {
    Spacer(modifier = Modifier.height(18.dp))
}

@Composable
private fun AccountOptionSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    SwitchRow(
        title = title,
        subtitle = subtitle,
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun AdultContentSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    SettingsFieldLabel(text = "Content")
    Spacer(modifier = Modifier.height(8.dp))
    AccountOptionSwitch(
        title = "Show 18+ content",
        subtitle = "Show titles marked as 18+ across AniSequel",
        checked = options.displayAdultContent,
        enabled = enabled,
        tag = "account_setting_display_adult",
        onCheckedChange = { onPatch(AccountOptionsPatch(displayAdultContent = it)) }
    )
    if (options.displayAdultContent) {
        Spacer(modifier = Modifier.height(8.dp))
        AccountOptionSwitch(
            title = "Include 18+ in search",
            subtitle = "Discover search shows 18+ titles unless a filter leaves them out",
            checked = options.includeAdultContentInSearch,
            enabled = enabled,
            tag = "account_setting_adult_search",
            onCheckedChange = { onPatch(AccountOptionsPatch(includeAdultContentInSearch = it)) }
        )
        Spacer(modifier = Modifier.height(8.dp))
        AccountOptionSwitch(
            title = "Include 18+ in quick search",
            subtitle = "The title pickers in threads, recommendations and forum and review filters",
            checked = options.includeAdultContentInQuickSearch,
            enabled = enabled,
            tag = "account_setting_adult_quick_search",
            onCheckedChange = {
                onPatch(AccountOptionsPatch(includeAdultContentInQuickSearch = it))
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        AccountOptionSwitch(
            title = "Show others' 18+ activity",
            subtitle = "Other people's list updates for 18+ titles, in the feed and on their profiles",
            checked = options.displayAdultActivities,
            enabled = enabled,
            tag = "account_setting_adult_activity",
            onCheckedChange = { onPatch(AccountOptionsPatch(displayAdultActivities = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleLanguageSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    val locale = Locale.ROOT
    SettingsFieldLabel(text = "Title language")
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("account_title_language_row")
    ) {
        val selected = options.titleLanguageChoice()
        AniListTitleLanguage.primaryChoices.forEach { choice ->
            SettingsChoiceChip(
                label = choice.label,
                selected = selected == choice,
                onClick = { onPatch(AccountOptionsPatch(titleLanguage = choice.apiValue)) },
                testTag = "account_title_language_${choice.apiValue.lowercase(locale)}",
                enabled = enabled
            )
        }
    }
    // A saved stylised choice is still a real server value; say so rather than
    // silently leaving every base chip unselected.
    AniListTitleLanguage.fromApi(options.titleLanguage)?.takeIf { it.base() != it }?.let { stylised ->
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Currently set to ${stylised.label} on AniList.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StaffNameSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    val locale = Locale.ROOT
    SettingsFieldLabel(text = "Staff and character names")
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("account_staff_name_row")
    ) {
        val selected = options.staffNameLanguageChoice()
        AniListStaffNameLanguage.entries.forEach { choice ->
            SettingsChoiceChip(
                label = choice.label,
                selected = selected == choice,
                onClick = { onPatch(AccountOptionsPatch(staffNameLanguage = choice.apiValue)) },
                testTag = "account_staff_name_${choice.apiValue.lowercase(locale)}",
                enabled = enabled
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoreFormatSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    val locale = Locale.ROOT
    SettingsFieldLabel(text = "Scoring system")
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("account_score_format_row")
    ) {
        val selected = options.scoreFormatChoice()
        AniListScoreFormat.entries.forEach { choice ->
            SettingsChoiceChip(
                label = choice.label,
                selected = selected == choice,
                onClick = { onPatch(AccountOptionsPatch(scoreFormat = choice.apiValue)) },
                testTag = "account_score_format_${choice.apiValue.lowercase(locale)}",
                enabled = enabled
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowOrderSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    val locale = Locale.ROOT
    SettingsFieldLabel(text = "List row order")
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("account_row_order_row")
    ) {
        AniListRowOrders.forEach { choice ->
            SettingsChoiceChip(
                label = choice.label,
                selected = options.rowOrder.equals(choice.apiValue, ignoreCase = true),
                onClick = { onPatch(AccountOptionsPatch(rowOrder = choice.apiValue)) },
                testTag = "account_row_order_${choice.apiValue.lowercase(locale)}",
                enabled = enabled
            )
        }
    }
}

@Composable
private fun SocialSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    SettingsFieldLabel(text = "Social and activity")
    Spacer(modifier = Modifier.height(8.dp))
    AccountOptionSwitch(
        title = "Airing notifications",
        subtitle = "Get a notification when a show you are watching airs an episode",
        checked = options.airingNotifications,
        enabled = enabled,
        tag = "account_setting_airing_notifications",
        onCheckedChange = { onPatch(AccountOptionsPatch(airingNotifications = it)) }
    )
    Spacer(modifier = Modifier.height(8.dp))
    AccountOptionSwitch(
        title = "Only allow messages from people you follow",
        subtitle = "Restrict direct messages to accounts you follow",
        checked = options.restrictMessagesToFollowing,
        enabled = enabled,
        tag = "account_setting_restrict_messages",
        onCheckedChange = { onPatch(AccountOptionsPatch(restrictMessagesToFollowing = it)) }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityMergeSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    SettingsFieldLabel(text = "Merge consecutive activity")
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("account_activity_merge_row")
    ) {
        ActivityMergePresets.forEach { preset ->
            SettingsChoiceChip(
                label = preset.label,
                selected = options.activityMergeTime == preset.minutes,
                onClick = { onPatch(AccountOptionsPatch(activityMergeTime = preset.minutes)) },
                testTag = "account_activity_merge_${preset.minutes}",
                enabled = enabled
            )
        }
    }
}

@Composable
private fun ListActivitySection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    val locale = Locale.ROOT
    SettingsFieldLabel(text = "Create list activity for")
    Spacer(modifier = Modifier.height(8.dp))
    AniListListActivityStatus.entries.forEach { status ->
        AccountOptionSwitch(
            title = status.label,
            subtitle = "Post an activity update when a title enters this status",
            checked = options.isListActivityEnabled(status),
            enabled = enabled,
            tag = "account_list_activity_${status.apiValue.lowercase(locale)}",
            onCheckedChange = { nextEnabled ->
                val next = options.disabledListActivity.toMutableMap().apply {
                    put(status, !nextEnabled)
                }
                onPatch(AccountOptionsPatch(disabledListActivity = next))
            }
        )
        if (status != AniListListActivityStatus.entries.last()) {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileColorSection(
    options: AniListAccountOptions,
    enabled: Boolean,
    onPatch: (AccountOptionsPatch) -> Unit
) {
    SettingsFieldLabel(text = "Profile colour")
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.testTag("account_profile_color_row")
    ) {
        AniListProfileColors.forEach { choice ->
            SettingsChoiceChip(
                label = choice.label,
                selected = options.profileColor.equals(choice.apiValue, ignoreCase = true),
                onClick = { onPatch(AccountOptionsPatch(profileColor = choice.apiValue)) },
                testTag = "account_profile_color_${choice.apiValue}",
                enabled = enabled,
                glyph = {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(choice.color)
                    )
                }
            )
        }
    }
}

private data class AniListRowOrderChoice(val apiValue: String, val label: String)

private val AniListRowOrders = listOf(
    AniListRowOrderChoice("score", "Score"),
    AniListRowOrderChoice("title", "Title"),
    AniListRowOrderChoice("updatedAt", "Last Updated"),
    AniListRowOrderChoice("id", "Last Added")
)

private data class ActivityMergePreset(val minutes: Int, val label: String)

private val ActivityMergePresets = listOf(
    ActivityMergePreset(0, "Never"),
    ActivityMergePreset(30, "30 minutes"),
    ActivityMergePreset(60, "1 hour"),
    ActivityMergePreset(120, "2 hours"),
    ActivityMergePreset(180, "3 hours"),
    ActivityMergePreset(360, "6 hours"),
    ActivityMergePreset(720, "12 hours"),
    ActivityMergePreset(1440, "1 day"),
    ActivityMergePreset(2880, "2 days"),
    ActivityMergePreset(4320, "3 days"),
    ActivityMergePreset(10080, "1 week"),
    ActivityMergePreset(20160, "2 weeks"),
    ActivityMergePreset(29160, "Always")
)

private data class AniListProfileColorChoice(
    val apiValue: String,
    val label: String,
    val color: Color
)

private val AniListProfileColors = listOf(
    AniListProfileColorChoice("blue", "Blue", Color(0xFF3DB4F2)),
    AniListProfileColorChoice("purple", "Purple", Color(0xFFC063FF)),
    AniListProfileColorChoice("pink", "Pink", Color(0xFFFC9DD6)),
    AniListProfileColorChoice("orange", "Orange", Color(0xFFEF881A)),
    AniListProfileColorChoice("red", "Red", Color(0xFFE13333)),
    AniListProfileColorChoice("green", "Green", Color(0xFF4CCB48)),
    AniListProfileColorChoice("gray", "Gray", Color(0xFF677B94))
)
