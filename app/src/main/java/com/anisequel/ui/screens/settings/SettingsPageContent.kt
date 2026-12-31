package com.anisequel.ui.screens.settings

import androidx.compose.runtime.Composable
import com.anisequel.data.changelog.ChangelogRepository
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.model.displayName
import com.anisequel.data.notifications.NotificationAlertStore
import com.anisequel.data.repository.AniListRepository
import com.anisequel.data.repository.AppLockPreferences
import com.anisequel.data.repository.ArrivingPreferences
import com.anisequel.data.repository.DevicePreferences
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.data.repository.JokePreferences
import com.anisequel.data.repository.LibraryPreferences
import com.anisequel.data.repository.MainTabPreferences
import com.anisequel.data.repository.NotificationPreferencesStore
import com.anisequel.data.repository.NotificationReadStore
import com.anisequel.data.repository.QuickAddPreferences
import com.anisequel.data.repository.RefreshIntervalPreferences
import com.anisequel.data.repository.SeasonalPreferences
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.viewmodel.AuthViewModel
import kotlin.enums.enumEntries

/**
 * Resolves a search result's section name against the enum that owns it.
 *
 * The name rather than the enum instance so one `rememberSaveable` state can
 * carry a target for every shelf in Settings: an enum is not `Parcelable`, and one
 * typed state per shelf is the plumbing this replaces. An unknown name (a result
 * from a build that had a section this one dropped) resolves to null, which opens
 * the page at its shelf instead of crashing - the same honesty `SettingsSearch`
 * gives a result it cannot place.
 */
private inline fun <reified T : Enum<T>> String?.toSection(): T? =
    this?.let { name -> enumEntries<T>().firstOrNull { it.name == name } }

/** The body of a hub page, with every control the old tabs had. */
@Composable
internal fun SettingsPageContent(
    page: SettingsPage,
    authViewModel: AuthViewModel,
    themePreferences: ThemePreferences,
    jokePreferences: JokePreferences,
    appLockPreferences: AppLockPreferences,
    refreshIntervalPreferences: RefreshIntervalPreferences,
    arrivingPreferences: ArrivingPreferences,
    quickAddPreferences: QuickAddPreferences,
    libraryPreferences: LibraryPreferences,
    mainTabPreferences: MainTabPreferences,
    changelogRepository: ChangelogRepository,
    seasonalPreferences: SeasonalPreferences,
    devicePreferences: DevicePreferences,
    interfacePreferences: InterfacePreferences,
    notificationPreferencesStore: NotificationPreferencesStore,
    notificationReadStore: NotificationReadStore,
    notificationAlertStore: NotificationAlertStore,
    viewer: ViewerProfile?,
    onOpenNotifications: () -> Unit,
    onNavigateToLogin: () -> Unit,
    totalWatchedCount: Int?,
    totalMissedCount: Int?,
    cardPreviewEntries: List<MediaListEntryItem>,
    /**
     * The shelf section a search result asked for, as its enum's name.
     *
     * One string for every shelf instead of a typed state per shelf: the section
     * resolves it against its own enum, so adding a sub-page no longer costs three
     * states and two callbacks in this screen.
     */
    targetSection: String?,
    onTargetConsumed: () -> Unit,
    /** Leaves the open page for the Settings shelf; used by the pages that own theirs. */
    onClosePage: () -> Unit,
    /** Optional so previews and tests without a session still render the page. */
    aniListRepository: AniListRepository? = null
) {
    val motionPreviewEntry = cardPreviewEntries.firstOrNull()
    when (page) {
        // The account page is reached from the hero card rather than a shelf row, so
        // it does not own a header - `SettingsScreen` draws "AniList account" above
        // it like any other flat page.
        SettingsPage.ACCOUNT -> EditSettingsTab(
            authViewModel = authViewModel,
            onNavigateToLogin = onNavigateToLogin,
            viewer = viewer,
            totalWatchedCount = totalWatchedCount,
            totalMissedCount = totalMissedCount,
            aniListRepository = aniListRepository
        )
        SettingsPage.APPEARANCE -> ThemeTab(
            themePreferences = themePreferences,
            pageTitle = page.title,
            pageSubtitle = page.subtitle,
            onClosePage = onClosePage,
            initialSection = targetSection.toSection<ThemeSection>(),
            onInitialSectionConsumed = onTargetConsumed
        )
        SettingsPage.UI -> InterfaceTab(
            themePreferences = themePreferences,
            interfacePreferences = interfacePreferences,
            refreshIntervalPreferences = refreshIntervalPreferences,
            quickAddPreferences = quickAddPreferences,
            pageTitle = page.title,
            pageSubtitle = page.subtitle,
            onClosePage = onClosePage,
            previewEntries = cardPreviewEntries,
            mainTabPreferences = mainTabPreferences,
            viewerAvatarUrl = viewer?.avatar?.large ?: viewer?.avatar?.medium,
            initialSection = targetSection.toSection<InterfaceSection>(),
            onInitialSectionConsumed = onTargetConsumed
        )
        SettingsPage.MOTION -> MotionStudioTab(
            themePreferences = themePreferences,
            previewCoverUrl = motionPreviewEntry?.media?.let { cardPosterUrl(it) },
            previewCoverTitle = motionPreviewEntry?.media?.displayName
        )
        SettingsPage.TYPE_AND_DISPLAY -> TypeDisplayTab(
            themePreferences = themePreferences,
            interfacePreferences = interfacePreferences,
            pageTitle = page.title,
            pageSubtitle = page.subtitle,
            onClosePage = onClosePage,
            initialSection = targetSection.toSection<TypeSection>(),
            onInitialSectionConsumed = onTargetConsumed
        )
        SettingsPage.LIBRARY -> LibrarySettingsTab(
            refreshIntervalPreferences = refreshIntervalPreferences,
            arrivingPreferences = arrivingPreferences,
            libraryPreferences = libraryPreferences,
            mainTabPreferences = mainTabPreferences,
            viewerAvatarUrl = viewer?.avatar?.large ?: viewer?.avatar?.medium,
            pageTitle = page.title,
            pageSubtitle = page.subtitle,
            onClosePage = onClosePage,
            initialSection = targetSection.toSection<LibrarySection>(),
            onInitialSectionConsumed = onTargetConsumed
        )
        SettingsPage.JOKES -> JokeSettingsTab(
            jokePreferences = jokePreferences,
            pageTitle = page.title,
            pageSubtitle = page.subtitle,
            onClosePage = onClosePage,
            initialSection = targetSection.toSection<JokeSection>(),
            onInitialSectionConsumed = onTargetConsumed
        )
        SettingsPage.SEASONAL -> SeasonalSettingsTab(
            seasonalPreferences = seasonalPreferences
        )
        SettingsPage.DEVICE -> DeviceManagerTab(
            seasonalPreferences = seasonalPreferences,
            devicePreferences = devicePreferences,
            appLockPreferences = appLockPreferences
        )
        SettingsPage.NOTIFICATIONS -> NotificationSettingsPage(
            preferencesStore = notificationPreferencesStore,
            readStore = notificationReadStore,
            alertStore = notificationAlertStore,
            viewer = viewer,
            onOpenInbox = onOpenNotifications
        )
        SettingsPage.APP_LOGO -> AppLogoSettingsPage()
        SettingsPage.UPDATES -> UpdatesSettingsTab(changelogRepository = changelogRepository)
        SettingsPage.ABOUT -> InfoSettingsTab(
            pageTitle = page.title,
            pageSubtitle = page.subtitle,
            onClosePage = onClosePage,
            initialSection = targetSection.toSection<AboutSection>(),
            onInitialSectionConsumed = onTargetConsumed
        )
    }
}