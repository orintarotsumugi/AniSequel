package com.anisequel.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.changelog.ChangelogRepository
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.model.ViewerProfile
import com.anisequel.data.network.ApiReachability
import com.anisequel.data.network.ApiStatusSnapshot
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
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.GuardedAnimatedContent
import com.anisequel.ui.viewmodel.AuthViewModel
import com.anisequel.ui.viewmodel.rememberApiStatusProbe
/** The key the [rememberSaveableStateHolder] files the shelf under. */
private const val HUB_SAVEABLE_KEY = "settings_hub"

/**
 * The pages behind the Settings hub.
 *
 * They are an enum rather than a nested navigation graph because they are not
 * destinations a link or a back stack should be able to reach on their own: the
 * hub is the only entrance, and `BackHandler` stepping out of a page is the whole
 * navigation contract.
 */
internal enum class SettingsPage(
    val title: String,
    val subtitle: String,
    /** The tile the shelf draws, reused by the search result for this page. */
    val icon: ImageVector,
    /**
     * Whether the page draws its own header, including any header for a sub-screen.
     *
     * Theme and Interface are shelves with a level below them. Drawing this screen's
     * header *around* them meant a reader two levels in saw three titles stacked - the
     * page, the part, the part's part - with the content pushed under the third. Those
     * two pages now own the whole screen (`Column` + one header), and Back still steps
     * out one level at a time because their handlers are registered after this one.
     */
    val ownsHeader: Boolean = false
) {
    APPEARANCE(
        "Appearance",
        "Colours, cover-based themes and screen backgrounds",
        AppVectorIcons.SectionAppearance,
        ownsHeader = true
    ),
    // How the app is laid out, kept apart from what colour it is: the card style
    // changes the shape of every grid in the app, and a reader choosing it wants a
    // preview of the card, not a palette.
    // Its parts each have a sub-page of their own - see [InterfaceTab].
    UI("Interface", "Home, library, navigation, card layouts and gestures", AppVectorIcons.ViewGrid, ownsHeader = true),
    // A studio page like Seasonal: cover-flight curve, smoothness and page
    // transition controls are only judgeable next to a live sample, and the old
    // single Motion row on Interface could change the style but not the flight.
    // Flat (ownsHeader = false) so the shared header and v2 section index wrap it.
    MOTION(
        "Motion studio",
        "Cover flights, page transitions and spring physics",
        AppVectorIcons.SectionMotion
    ),
    // Its own page rather than rows on Appearance: font, size and title motion
    // change how reading feels on every screen, and each one needs a sample to be
    // judged by - which is a page, not a switch.
    TYPE_AND_DISPLAY(
        "Type & display",
        "Fonts, saved typefaces, text size and how large the app draws",
        AppVectorIcons.TextBold,
        ownsHeader = true
    ),
    APP_LOGO(
        "App icon & logo",
        "Launcher icon, in-app logo and home-screen shortcut",
        AppVectorIcons.PhotoUpload
    ),
    JOKES(
        "Jokes",
        "Ani-chan's lines, timing, topics and where she appears",
        AppVectorIcons.Comment,
        ownsHeader = true
    ),
    // The one page in Settings that draws something rather than switching it: the
    // shape, density, size and speed are only judgeable next to the sky they
    // produce, so it is a page with a preview and not four rows on Appearance.
    //
    // It stays one scroll rather than becoming a shelf for the same reason: its
    // sliders and its preview are one control. Moving the sliders a level down
    // would leave a preview with nothing to follow and sliders with nothing to
    // show - the failure its whole design exists to avoid.
    SEASONAL(
        "Seasonal effects",
        "Seasonal particles, their appearance and performance limits",
        AppVectorIcons.Seasonal
    ),
    LIBRARY(
        "Library & dashboard",
        "Navigation bars, the library view and how fresh the list is",
        AppVectorIcons.Library,
        ownsHeader = true
    ),
    // The device-shaped choices were in four different pages because each was
    // written beside the feature that first needed it - the frame-rate ceiling under
    // the sky, the app lock under the session, the hold duration under the cards it
    // acts on. Full-screen mode now lives with the display density controls on Type
    // & display, where screen-size questions already belong.
    DEVICE(
        "Device Manager",
        "App lock, performance limits and cover storage",
        AppVectorIcons.DevicePhone
    ),
    NOTIFICATIONS(
        "Notifications",
        "Inbox read tracking and which activity, media and submission events appear",
        AppVectorIcons.MessageReceived
    ),
    ACCOUNT("AniList account", "Connect AniList, manage the session and sign out", AppVectorIcons.SectionAniList),
    // Updates is its own page rather than the top of About: the update check and
    // the release notes are the two cards a reader comes back to, and they were
    // sharing a scroll with the crash report and the privacy policy. Diagnostics
    // live on About; this page is the check and the notes.
    UPDATES(
        "Updates",
        "App updates and release notes",
        AppVectorIcons.SystemUpdate
    ),
    // "and links" is not padding: the page carries the repository and the issue
    // tracker, which is where a bug report actually goes. A subtitle that stopped
    // at "privacy" would describe three of its four cards.
    ABOUT(
        "About & support",
        "App details, privacy, support links and the people behind it",
        AppVectorIcons.SectionAbout,
        ownsHeader = true
    )
}

/**
 * Settings, as a shelf of intentions instead of three filing tabs.
 *
 * ## What was wrong with the tabs
 *
 * "Info", "Theme" and "Edit" named the files the screen was built from, not the
 * things a reader wanted to change. The third tab carried refresh rate, quick
 * add, app lock, the Client ID and sign-out because they had nowhere else to go,
 * and the first one carried the profile, the diagnostic, the changelog and the
 * updater for the same reason. A tab that means "everything else" is a tab that
 * gets read top to bottom every time.
 *
 * The hub gives every intention a named row with a sentence under it, and the
 * detail a page of its own. The tab bodies were not thrown away - Theme and the
 * account, library and info pages were already good cards; they are now reached
 * from a row instead of a bar, and the old Edit tab was split by subject.
 *
 * ## Why a page slides sideways, and why the height still snaps
 *
 * The pages are scrollable columns, and the previous tab implementation carried
 * a comment about a crash from the default `SizeTransform` animating the
 * container's height while the outgoing page settled its scroll. That reasoning
 * still holds: the height snaps and only the draw-phase motion stays.
 *
 * The motion is a short horizontal push instead of a scale. A page that opens is
 * a level deeper, and a scale says "nearer" about both a page and its backdrop;
 * a push says which way the stack goes, so the back arrow and the animation now
 * tell the same story.
 *
 * Going back is deliberately *not* that push reversed. A pop drops the page off
 * the bottom edge as it fades while the shelf returns in place: the page is a
 * sheet being lifted away, not a second card sliding in from the opposite side.
 * Reversing the horizontal pair made Back look like another push that happened
 * to be going the other way, which is the one thing a back gesture must never
 * look like. The shelf still draws its own hover-free surface underneath, so
 * there is never a blank frame between the two.
 *
 * Both halves read the shared motion tokens, so the drop becomes `snap()` under
 * `MotionStyle.INSTANT` and loses its scale under `SMOOTH` without this file
 * needing a second switch.
 */
@Composable
fun SettingsScreen(
    authViewModel: AuthViewModel,
    themePreferences: ThemePreferences,
    jokePreferences: JokePreferences,
    appLockPreferences: AppLockPreferences,
    refreshIntervalPreferences: RefreshIntervalPreferences,
    arrivingPreferences: ArrivingPreferences,
    quickAddPreferences: QuickAddPreferences,
    /**
     * The Library page's remembered type, filter and sort.
     *
     * Read here only to offer the one action the Library cannot: forgetting them.
     * The Library writes these itself through the same instance, so this is one
     * DataStore reader per process rather than a second opinion about what was
     * last chosen.
     */
    libraryPreferences: LibraryPreferences,
    /**
     * Which pages the bottom bar offers.
     *
     * Settings owns the switch and the host owns the bar, so the same instance is
     * handed to both - two readers of one DataStore, so the switch cannot describe
     * a bar the app is not drawing.
     */
    mainTabPreferences: MainTabPreferences,
    changelogRepository: ChangelogRepository,
    /**
     * The seasonal overlay's shape, density, size, speed, settling and wind.
     *
     * The same instance the app root hands to `SeasonalParticleHost`, so the
     * preview on this page and the sky over the app cannot describe two different
     * settings.
     */
    seasonalPreferences: SeasonalPreferences,
    /**
     * The cover-cache ceiling the Device Manager's card reads and writes. See
     * [DeviceManagerTab].
     */
    devicePreferences: DevicePreferences,
    /**
     * The card style the Interface page writes. The same instance the app root
     * collects and hands to every card, so the picker cannot describe a layout the
     * Library grid is not drawing. See [InterfaceTab].
     */
    interfacePreferences: InterfacePreferences,
    notificationPreferencesStore: NotificationPreferencesStore,
    notificationReadStore: NotificationReadStore,
    /**
     * Background alerts: the master switch, the per-category switches, the check
     * interval and the per-account delivery cursor. Separate from
     * [notificationPreferencesStore] because these control whether Android
     * posts, not whether the inbox draws a row.
     */
    notificationAlertStore: com.anisequel.data.notifications.NotificationAlertStore,
    /**
     * Opens directly on the Notifications page.
     *
     * A boolean rather than a page enum because [SettingsPage] is internal and this
     * screen is public. It exists for the bell in the app bar, whose one job is to
     * take a reader from the inbox to the switches that shape it in one tap.
     */
    startOnNotifications: Boolean = false,
    /**
     * The repository's reachability probe, passed as a function so Settings does
     * not need the whole repository to ask one question.
     *
     * A default that reports UNKNOWN keeps every preview and every call site
     * that has no network - the demo route, screenshot tests - compiling and
     * honest rather than pretending the API is up.
     */
    checkApiReachability: suspend () -> ApiStatusSnapshot = {
        ApiStatusSnapshot(ApiReachability.UNKNOWN)
    },
    viewer: ViewerProfile?,
    onNavigateBack: () -> Unit,
    /** Opens the inbox from Notification settings, when its bell is hidden. */
    onOpenNotifications: () -> Unit = {},
    onNavigateToLogin: () -> Unit = {},
    totalWatchedCount: Int? = null,
    totalMissedCount: Int? = null,
    modifier: Modifier = Modifier,
    /**
     * Up to three of the reader's entries for the Interface page's card preview.
     * Empty is honest: demo mode has no list, and Settings can be opened before
     * Home's first load has answered. The card preview shows its empty state;
     * the layout/sequel minis fall back to labelled sample covers (samples are
     * labelled as samples - see `previewIsSample`).
     */
    cardPreviewEntries: List<MediaListEntryItem> = emptyList(),
    /**
     * The repository used by the account page to read and write AniList's
     * server-side account options. Nullable so previews and call sites with no
     * session keep compiling; the card is simply omitted when absent.
     */
    aniListRepository: AniListRepository? = null
) {
    var page by rememberSaveable {
        mutableStateOf<SettingsPage?>(
            if (startOnNotifications) SettingsPage.NOTIFICATIONS else null
        )
    }
    var showConnectionCheck by rememberSaveable { mutableStateOf(false) }
    // Search is a mode of the shelf, not a destination of its own: the field sits
    // above the shelf, a non-empty query replaces the shelf with results, and Back
    // clears the query before it closes Settings. Keeping the query in this screen
    // rather than in `SettingsHubRoot` also lets it survive opening a result and
    // coming back to the same answer list.
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // A search result can point one level below a page. One string rather than one
    // typed state per shelf: the target is the section's enum name, resolved by the
    // page that owns that enum. It used to be two typed states (an `InterfaceSection`
    // and a `ThemeSection`) with a third needed for every new shelf - the plumbing,
    // not the feature, was what a new sub-page cost. Handed to the page once, then
    // consumed; without clearing it, reopening Interface from the normal row would
    // jump to the last searched part again.
    var targetSection by rememberSaveable { mutableStateOf<String?>(null) }
    // One probe, for the one place that checks: the account card's connection chip
    // and the dialog it opens share it, so a Check tap cannot disagree with the
    // state that opened it.
    val apiProbe = rememberApiStatusProbe(checkApiReachability)
    val apiUi by apiProbe.ui.collectAsStateWithLifecycle()
    // The row values, read from the same preference instances the pages write
    // through - see `rememberSettingsSummaries` for why they are assembled here and
    // not inside the hub.
    val summaries = rememberSettingsSummaries(
        themePreferences = themePreferences,
        interfacePreferences = interfacePreferences,
        refreshIntervalPreferences = refreshIntervalPreferences,
        jokePreferences = jokePreferences,
        seasonalPreferences = seasonalPreferences,
        appLockPreferences = appLockPreferences,
        notificationPreferencesStore = notificationPreferencesStore,
        notificationAlertStore = notificationAlertStore
    )
    val connectionLabel = when {
        apiUi.isChecking -> "checking"
        else -> apiUi.reachability.shortLabel()
    }
    val settingsV2 by interfacePreferences.settingsV2.collectAsStateWithLifecycle(initialValue = false)
    // The hub passes its summaries directly. The additional row-value map is only
    // for shelves one level down in the new layout, so do not collect its extra
    // preference flows until that layout is actually on screen.
    val v2RowValues = if (settingsV2) {
        rememberSettingsV2RowValues(
            themePreferences = themePreferences,
            interfacePreferences = interfacePreferences,
            quickAddPreferences = quickAddPreferences,
            jokePreferences = jokePreferences
        )
    } else {
        emptyMap()
    }
    // The shelf and the pages are separate compositions, and `AnimatedContent`
    // disposes the outgoing one when its slide finishes - so `rememberScrollState`
    // inside a page started at the top every time the reader came back to it, and
    // the shelf did too. The holder keys each destination so scroll positions and
    // page-local drafts survive the trip out and back, the same way the profile
    // tabs keep theirs.
    val pageStateHolder = rememberSaveableStateHolder()

    SettingsBackHandler(
        page = page,
        searchQuery = searchQuery,
        startOnNotifications = startOnNotifications,
        onNavigateBack = onNavigateBack,
        onClearPage = {
            page = null
            targetSection = null
        },
        onClearSearch = { searchQuery = "" }
    )

    val connectionHealthy = if (apiUi.isChecking) null else apiUi.reachability.health()
    Scaffold(
        modifier = modifier.fillMaxSize().testTag("settings_screen"),
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            CompositionLocalProvider(
                LocalSettingsV2 provides settingsV2,
                LocalSettingsV2RowValues provides v2RowValues
            ) {
                SettingsPageTransition(
                    page = page,
                    settingsV2 = settingsV2,
                    startOnNotifications = startOnNotifications,
                    pageStateHolder = pageStateHolder,
                    onNavigateBack = onNavigateBack,
                    onClearPage = {
                        page = null
                        targetSection = null
                    },
                    hubContent = {
                        SettingsHubRoot(
                            viewer = viewer,
                            watchedCount = totalWatchedCount,
                            missedCount = totalMissedCount,
                            summaries = summaries,
                            connectionLabel = connectionLabel,
                            connectionHealthy = connectionHealthy,
                            onClose = onNavigateBack,
                            onOpen = {
                                targetSection = null
                                page = it
                            },
                            onOpenAccount = {
                                targetSection = null
                                page = SettingsPage.ACCOUNT
                            },
                            onOpenSearchResult = { result ->
                                // The typed interface/theme targets are kept so the
                                // two existing shelves need no change; every newer
                                // shelf arrives as a name and resolves it locally.
                                targetSection = result.interfaceSection?.name
                                    ?: result.themeSection?.name
                                    ?: result.sectionName
                                page = result.page
                            },
                            onCheckConnection = { showConnectionCheck = true },
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it }
                        )
                    },
                    pageContent = { destination ->
                        SettingsPageContent(
                            page = destination,
                            authViewModel = authViewModel,
                            themePreferences = themePreferences,
                            jokePreferences = jokePreferences,
                            appLockPreferences = appLockPreferences,
                            refreshIntervalPreferences = refreshIntervalPreferences,
                            arrivingPreferences = arrivingPreferences,
                            quickAddPreferences = quickAddPreferences,
                            libraryPreferences = libraryPreferences,
                            mainTabPreferences = mainTabPreferences,
                            changelogRepository = changelogRepository,
                            seasonalPreferences = seasonalPreferences,
                            devicePreferences = devicePreferences,
                            interfacePreferences = interfacePreferences,
                            notificationPreferencesStore = notificationPreferencesStore,
                            notificationReadStore = notificationReadStore,
                            notificationAlertStore = notificationAlertStore,
                            viewer = viewer,
                            onOpenNotifications = onOpenNotifications,
                            onNavigateToLogin = onNavigateToLogin,
                            totalWatchedCount = totalWatchedCount,
                            totalMissedCount = totalMissedCount,
                            cardPreviewEntries = cardPreviewEntries,
                            targetSection = targetSection,
                            onTargetConsumed = { targetSection = null },
                            onClosePage = {
                                page = null
                                targetSection = null
                            },
                            aniListRepository = aniListRepository
                        )
                    }
                )
            }

            if (showConnectionCheck) {
                ConnectionCheckDialog(
                    probe = apiProbe,
                    onDismiss = { showConnectionCheck = false }
                )
            }
        }
    }
}

/**
 * Handles Back from the system: close a page, clear an active search, or leave
 * Settings. The inbox opens this route directly on Notifications, so Back there
 * returns to the inbox rather than revealing a hub the reader never visited.
 */
@Composable
private fun SettingsBackHandler(
    page: SettingsPage?,
    searchQuery: String,
    startOnNotifications: Boolean,
    onNavigateBack: () -> Unit,
    onClearPage: () -> Unit,
    onClearSearch: () -> Unit
) {
    BackHandler {
        when {
            page != null && !(startOnNotifications && page == SettingsPage.NOTIFICATIONS) -> onClearPage()
            searchQuery.isNotBlank() -> onClearSearch()
            else -> onNavigateBack()
        }
    }
}

/**
 * Keeps the hub and the page bodies in one keyed state holder under the shared
 * page transition, so scroll positions and page-local drafts survive a round
 * trip through the shelf.
 */
@Composable
private fun SettingsPageTransition(
    page: SettingsPage?,
    settingsV2: Boolean,
    startOnNotifications: Boolean,
    pageStateHolder: SaveableStateHolder,
    onNavigateBack: () -> Unit,
    onClearPage: () -> Unit,
    hubContent: @Composable () -> Unit,
    pageContent: @Composable (SettingsPage) -> Unit
) {
    GuardedAnimatedContent(
        targetState = page,
        transitionSpec = { settingsLevelTransition() },
        label = "settings_page_transition",
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_tab_content")
    ) { destination ->
        pageStateHolder.SaveableStateProvider(
            key = destination?.name ?: HUB_SAVEABLE_KEY
        ) {
            if (destination == null) {
                hubContent()
            } else {
                SettingsDestinationPage(
                    destination = destination,
                    settingsV2 = settingsV2,
                    onBack = {
                        // The inbox opened this route on Notifications directly.
                        // Its own back button must agree with system Back and
                        // return there, not reveal an unvisited Settings hub.
                        if (startOnNotifications && destination == SettingsPage.NOTIFICATIONS) {
                            onNavigateBack()
                        } else {
                            onClearPage()
                        }
                    },
                    content = { pageContent(destination) }
                )
            }
        }
    }
}

/**
 * One page body under its shared header. A page that owns a nested stack draws
 * its own header; drawing one here as well stacked three titles before the
 * first control on Theme and Interface.
 */
@Composable
private fun SettingsDestinationPage(
    destination: SettingsPage,
    settingsV2: Boolean,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (!destination.ownsHeader) {
            SettingsSubHeader(
                title = destination.title,
                subtitle = destination.subtitle,
                onBack = onBack
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (settingsV2 && SettingsV2Catalog.isStudio(destination)) {
                SettingsV2Studio(page = destination) { content() }
            } else {
                content()
            }
        }
    }
}

/**
 * The shelf row for this page.
 *
 * The row and the page header used to spell the title and the subtitle out twice,
 * and they had already drifted: the Jokes row promised "timing and placement"
 * while the page it opened said "timing, tone and saved lines". A row that
 * describes a different page than the one it opens is a small lie on the way in.
 * Deriving both from the enum makes the drift impossible rather than unlikely.
 *
 * An entry rather than a composable, because a group has to know how many rows it
 * holds before it draws them: the divider goes *between* them, and a lambda per row
 * cannot tell the group where the last one is.
 *
 * [value] is the page's current setting, read at the shelf - not a second
 * description of the page. It is the one thing on the row that changes while the
 * page behind it does not.
 */
internal fun SettingsPage.entry(
    testTag: String,
    onOpen: (SettingsPage) -> Unit,
    value: String? = null
): SettingsHubEntry = SettingsHubEntry(
    icon = this.icon,
    title = title,
    subtitle = subtitle,
    testTag = testTag,
    onClick = { onOpen(this) },
    value = value
)

/** The chip's short verdict, because `ApiReachability.label` is a sentence. */
private fun ApiReachability.shortLabel(): String = when (this) {
    ApiReachability.ONLINE -> "Reachable"
    ApiReachability.SLOW -> "Slow"
    ApiReachability.RATE_LIMITED -> "Rate limited"
    ApiReachability.OFFLINE -> "Unreachable"
    ApiReachability.DOWN -> "Down"
    ApiReachability.NO_ANSWER -> "No answer"
    ApiReachability.UNKNOWN -> "Not checked"
}

/**
 * True answered, false did not, null no verdict yet.
 *
 * `RATE_LIMITED` is healthy: AniList answered, it just asked for fewer requests,
 * and painting the chip as a failure would send the reader looking for a network
 * problem that is not there.
 */
private fun ApiReachability.health(): Boolean? = when (this) {
    ApiReachability.ONLINE, ApiReachability.SLOW, ApiReachability.RATE_LIMITED -> true
    ApiReachability.OFFLINE, ApiReachability.DOWN, ApiReachability.NO_ANSWER -> false
    ApiReachability.UNKNOWN -> null
}
