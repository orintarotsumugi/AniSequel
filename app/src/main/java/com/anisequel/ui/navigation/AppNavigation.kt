package com.anisequel.ui.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.anisequel.data.changelog.ChangelogRepository
import com.anisequel.data.network.BetterPostersApi
import com.anisequel.domain.jokes.JokeSettings
import com.anisequel.domain.links.AniListLink
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.ui.components.cards.ListRatingVisibility
import com.anisequel.ui.components.cards.LocalBetterPosters
import com.anisequel.ui.components.cards.LocalCardDesign
import com.anisequel.ui.components.cards.LocalListRatings
import com.anisequel.ui.components.cards.LocalMediaCardStyle
import com.anisequel.ui.components.cards.LocalPosterOverlays
import com.anisequel.ui.components.cards.LocalPosterSource
import com.anisequel.ui.components.cards.LocalPosterUniqueSeasons
import com.anisequel.ui.components.cards.LocalScoreFormat
import com.anisequel.ui.components.detail.RepositoryEntryEditor
import com.anisequel.ui.components.detail.ScoreFormat
import com.anisequel.ui.components.detail.info.DetailRecommendationPagingMemory
import com.anisequel.ui.components.detail.info.LocalDetailRecommendationLoader
import com.anisequel.ui.components.detail.info.LocalDetailRecommendationPagingMemory
import com.anisequel.ui.components.detail.info.detailRecommendationLoader
import com.anisequel.ui.components.detail.info.LocalFranchiseGraphLoader
import com.anisequel.ui.components.detail.info.LocalWatchOrderLoader
import com.anisequel.ui.components.detail.info.franchiseGraphLoader
import com.anisequel.ui.components.detail.info.watchOrderLoader
import com.anisequel.ui.components.novamarkdown.ProvideNovaCovers
import com.anisequel.data.network.NetworkClient
import com.anisequel.data.repository.AniListRepositoryImpl
import com.anisequel.data.notifications.NotificationAlertStore
import com.anisequel.data.repository.NextUpPreferences
import com.anisequel.data.repository.NotificationPreferencesStore
import com.anisequel.data.repository.NotificationReadStore
import com.anisequel.data.repository.AniListSnapshots
import com.anisequel.data.repository.AppLockPreferences
import com.anisequel.data.repository.ArrivingPreferences
import com.anisequel.data.repository.AuthRepository
import com.anisequel.data.repository.HiddenSequelsPreferences
import com.anisequel.data.repository.JokePreferences
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.data.repository.MainTabPreferences
import com.anisequel.data.repository.OnboardingPreferences
import com.anisequel.data.repository.RecommendationPreferences
import com.anisequel.data.repository.RecommendationRepositoryImpl
import com.anisequel.data.repository.RefreshIntervalPreferences
import com.anisequel.data.repository.DevicePreferences
import com.anisequel.data.repository.SeasonalPreferences
import com.anisequel.data.repository.StartupWarmup
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.TierListPreferences
import com.anisequel.domain.ui.NavBarLift
import com.anisequel.domain.ui.ProgressBarStyle
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.components.seasonal.SeasonalParticleHost
import com.anisequel.ui.screens.login.FirstRunSetupHost
import com.anisequel.ui.screens.recommend.LocalRecommendationServices
import com.anisequel.ui.screens.recommend.RecommendationServices
import com.anisequel.ui.components.seasonal.rememberSeasonalAmbientModifier
import com.anisequel.ui.theme.LocalConfirmPlanningAdd
import com.anisequel.ui.theme.LocalHomeSequelStyle
import com.anisequel.ui.theme.LocalLibraryViewMode
import com.anisequel.ui.theme.LocalMadeForYouStyle
import com.anisequel.ui.theme.LocalProgressBarStyle
import com.anisequel.ui.theme.LocalSetProgressBarStyle
import com.anisequel.ui.theme.LocalMainBarLift
import com.anisequel.ui.theme.LocalNovaHomeSectionOrder
import com.anisequel.ui.theme.LocalShowHomeGreeting
import com.anisequel.ui.theme.LocalOpenUserProfile
import com.anisequel.ui.theme.LocalAniListLinkOpener
import com.anisequel.ui.theme.LocalContinueRailStyle
import com.anisequel.ui.theme.LocalShowContinueRail
import com.anisequel.ui.theme.LocalWatchOrderEnabled
import com.anisequel.ui.theme.LocalSetWatchOrderEnabled
import com.anisequel.ui.theme.LocalShowRecommendationRail
import com.anisequel.ui.theme.LocalSearchAnimeEnabled
import com.anisequel.ui.theme.LocalSearchMangaEnabled
import com.anisequel.ui.theme.LocalNotificationsTopBarShortcut
import com.anisequel.ui.theme.LocalSearchTopBarShortcut
import com.anisequel.ui.theme.LocalShowTopBarMark
import com.anisequel.ui.theme.LocalShowTopBarTitle
import com.anisequel.ui.theme.LocalTierTopBarShortcut
import com.anisequel.ui.screens.profile.LibraryType
import com.anisequel.ui.screens.profile.rememberLibrarySelection
import com.anisequel.ui.viewmodel.AuthUiState
import com.anisequel.ui.viewmodel.AuthViewModel
import com.anisequel.ui.viewmodel.DashboardUiState
import com.anisequel.ui.viewmodel.DashboardViewModel
import com.anisequel.ui.viewmodel.rememberMediaDetailHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object AppRoutes {
    const val LOGIN = "login"
    const val DASHBOARD = "dashboard"
    const val DASHBOARD_DEMO = "dashboard_demo"
    const val DASHBOARD_USER = "dashboard_user/{username}"
    const val LIBRARY = "library"

    /** The catalogue search, one of the bar's pages when its tab is enabled. */
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    const val SETTINGS_NOTIFICATIONS = "settings/notifications"
    const val NOTIFICATIONS = "notifications"
    const val NOTIFICATION_MEDIA = "notifications/media/{mediaId}?type={type}"
    const val NOTIFICATION_ACTIVITY = "notifications/activity/{activityId}"
    const val NOTIFICATION_ACTIVITY_POST = "notifications/activity_post/{activityId}"
    const val NOTIFICATION_THREAD = "notifications/thread/{threadId}?comment={comment}"
    const val NOTIFICATION_MEDIA_ID_ARG = "mediaId"
    const val NOTIFICATION_MEDIA_TYPE_ARG = "type"
    const val NOTIFICATION_ACTIVITY_ID_ARG = "activityId"
    const val NOTIFICATION_THREAD_ID_ARG = "threadId"
    const val NOTIFICATION_THREAD_COMMENT_ARG = "comment"
    const val TIER_LIST = "tier_list"

    /**
     * The local, AniList-backed recommendation destination.
     *
     * Both arguments are optional and always written by [recommendations], so a
     * plain push is one string. `seedId = -1` means "no seed": a nav argument of
     * `IntType` cannot parse an empty value, the same trap
     * [notificationThread] documents, and "absent" only defaults when the
     * parameter is not present at all.
     */
    const val RECOMMENDATIONS = "recommendations?seedId={seedId}&apply={apply}"
    const val RECOMMENDATION_SEED_ARG = "seedId"

    /**
     * Whether the page should run its stored profile immediately.
     *
     * Home's "See all" means it; "Customize" and a title page's "Find Similar
     * Anime" do not, because both open a form the reader is meant to adjust first.
     */
    const val RECOMMENDATION_APPLY_ARG = "apply"

    fun recommendations(seedId: Int? = null, apply: Boolean = false): String =
        "recommendations?seedId=${seedId ?: -1}&apply=$apply"

    /** The feature hub reached from the bar's More action. */
    const val OTHER = "other"

    /** Airing and announced titles from the viewer's list, opened from Other. */
    const val SCHEDULE = "schedule"

    /** The personalized discovery deck over the viewer's own Planning lists. */
    const val NEXT_UP = "next_up"

    /**
     * The path is encoded, not interpolated raw.
     *
     * A `composable()` route is matched exactly, so a name carrying `/`, `#`, `?`
     * or `%` produced a URI that matched no destination and the tap did nothing
     * with no error anywhere - the same silent failure [ProfileRoutes.byId]
     * documents for the query form. Navigation decodes the segment back for
     * `NavType.StringType`, so the screen still receives the name as typed.
     */
    fun userDashboard(username: String) = "dashboard_user/${Uri.encode(username)}"

    /** One title's detail sheet, opened from a notification row. */
    fun notificationMedia(mediaId: Int, type: String?) =
        "notifications/media/$mediaId?type=${Uri.encode(type.orEmpty())}"

    /** One activity's feed context, opened from a notification row. */
    fun notificationActivity(activityId: Int) =
        "notifications/activity/$activityId"

    /**
     * One activity as a standalone card, used when the profile feed cannot reach
     * the post a notification named. Back from here returns to the inbox (or
     * wherever the notification was tapped), not to the empty feed.
     */
    fun notificationActivityPost(activityId: Int) =
        "notifications/activity_post/$activityId"

    /**
     * One forum thread, optionally pointed at the comment the notification named.
     *
     * `-1` is the "no comment" value rather than an empty query parameter: a
     * `NavType.IntType` argument cannot parse an empty string, and the destination
     * would silently fall back to its default only if the parameter were absent,
     * not if it were present and blank.
     */
    fun notificationThread(threadId: Int, commentId: Int?) =
        "notifications/thread/$threadId?comment=${commentId?.takeIf { it > 0 } ?: -1}"
}

/** A state that never emits a real dashboard, for when there is no session VM. */
private val EmptyDashboardState = MutableStateFlow<DashboardUiState?>(null)

/**
 * Whether the top bar may offer catalogue search.
 *
 * The shortcut needs both answers, not just its own switch: a reader who leaves
 * the shortcut on but turns both catalogue halves off would otherwise get a
 * magnifier into an empty page. Kept out of [AppNavigation] so the host's own
 * composition stays a routing function rather than one more place a pair of
 * booleans is combined by hand.
 */
private fun catalogueShortcutOffered(
    shortcutEnabled: Boolean,
    searchAnimeEnabled: Boolean,
    searchMangaEnabled: Boolean
): Boolean = shortcutEnabled && (searchAnimeEnabled || searchMangaEnabled)

/**
 * Draws the launch screen and answers whether [AppNavigation] should stop here.
 *
 * The decision and the sentence it implies live together so the routing function
 * keeps one branch instead of three: the gate waits for *both* stores, and which
 * of the two is still unanswered is what the reader is told.
 */
@Composable
private fun drawRestoringPlaceholder(
    authState: AuthUiState,
    onboardingCompleted: Boolean?,
    modifier: Modifier
): Boolean {
    val message = when {
        authState is AuthUiState.Restoring -> "Checking for a saved session\u2026"
        onboardingCompleted == null -> "Reading your setup\u2026"
        else -> return false
    }
    RestoringPlaceholder(modifier = modifier, message = message)
    return true
}

/**
 * Honours an inbound widget or notification tap once the app knows who is signed in.
 *
 * Both requests are deferred rather than fired on arrival. A profile needs an
 * identity: the widget's `PendingIntent` can only start the Activity, and at that
 * moment the stored session may still be restoring, or may not exist at all. The
 * test notification has the same problem and opens the real inbox rather than a
 * second toast.
 *
 * `Authenticated` is the token, not an identity. Firing on the token alone put the
 * profile through its demo fallback, so the reader landed on somebody else's
 * fixture for one round trip, or for good when that query failed. `viewerId`
 * keeps the request pending until the dashboard has answered.
 */
@Composable
private fun LaunchRequestEffects(
    navController: NavHostController,
    authState: AuthUiState,
    viewerId: Int?,
    openProfileActivityOnLaunch: Boolean,
    onProfileActivityOpened: () -> Unit,
    openNotificationsOnLaunch: Boolean,
    onNotificationsOpened: () -> Unit,
    openRouteOnLaunch: String?,
    notificationIdsToMarkRead: IntArray?,
    notificationReadStore: NotificationReadStore,
    notificationPreferencesStore: NotificationPreferencesStore,
    onRouteOpened: () -> Unit
) {
    LaunchedEffect(openProfileActivityOnLaunch, authState, viewerId) {
        if (openProfileActivityOnLaunch &&
            authState is AuthUiState.Authenticated &&
            viewerId != null
        ) {
            navController.navigateSingle(ProfileRoutes.OWN_ACTIVITY)
            onProfileActivityOpened()
        }
    }

    LaunchedEffect(openNotificationsOnLaunch, authState, viewerId) {
        if (openNotificationsOnLaunch &&
            authState is AuthUiState.Authenticated &&
            viewerId != null
        ) {
            navController.navigateSingle(AppRoutes.NOTIFICATIONS)
            onNotificationsOpened()
        }
    }

    // A real event alert carries its own destination. It waits for the same two
    // facts as the requests above; the route was validated when it was built and
    // is re-checked in `deliverNotificationRouteOnce` before it reaches the
    // NavController.
    LaunchedEffect(openRouteOnLaunch, authState, viewerId) {
        val route = openRouteOnLaunch ?: return@LaunchedEffect
        if (authState is AuthUiState.Authenticated && viewerId != null) {
            deliverNotificationRouteOnce(
                navController = navController,
                route = route,
                notificationIds = notificationIdsToMarkRead,
                viewerId = viewerId,
                readStore = notificationReadStore,
                preferencesStore = notificationPreferencesStore
            )
            onRouteOpened()
        }
    }
}

/**
 * React to auth state changes to navigate automatically.
 *
 * Kept out of [AppNavigation] itself: its size had already crossed CodeFactor's
 * complexity threshold, and the sign-in/sign-out branches below were the last
 * per-effect decision needed inside the app root. The rules are unchanged; only
 * the ownership of the effect moved.
 */
@Composable
private fun AuthNavigationEffect(
    navController: NavHostController,
    authState: AuthUiState
) {
    LaunchedEffect(authState) {
        // The first-run branch above returns before NavHost composes, so this
        // effect can be the first post-setup composition's effect while the
        // controller still has no destination. There is no page to leave and no
        // back stack to pop; the graph's own start destination is already the
        // signed-in page.
        if (navController.currentDestination == null) return@LaunchedEffect
        when (authState) {
            is AuthUiState.Authenticated -> {
                val currentRoute = navController.currentDestination?.route
                // The Library and the viewer's own profile join Settings here:
                // an auth emission that lands while the reader is reading either
                // of them is not a reason to yank them off it. The bar already
                // shows the page as current, and Home is one tap away - the
                // emission is about the session, not about where they were.
                // Every one of the bar's pages belongs to this set, including the
                // optional ones: an auth emission is not a reason to pull a
                // reader off a page the bar is currently showing as theirs.
                if (!currentRoute.isMainChromeRoute()) {
                    navController.navigate(AppRoutes.DASHBOARD) {
                        // `popUpTo(LOGIN)` does nothing when Login is not on
                        // the stack (a cold start on DASHBOARD is the usual
                        // case, because that is the start destination), which
                        // let this push a second dashboard on top of the old
                        // navigation state. Pop the session-only stack only
                        // when it actually has the login route; otherwise
                        // clear to the graph's own root the same way the
                        // sign-out branch below does.
                        val hasLogin = try {
                            navController.getBackStackEntry(AppRoutes.LOGIN)
                            true
                        } catch (_: IllegalArgumentException) {
                            false
                        }
                        if (hasLogin) {
                            popUpTo(AppRoutes.LOGIN) { inclusive = true }
                        } else {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    }
                }
            }
            is AuthUiState.Unauthenticated -> {
                val currentRoute = navController.currentDestination?.route
                // The tier list is named here for the same reason the other two
                // are. It reads one person's saved work and needs no session of
                // its own, so nothing would ever move the user off it - which is
                // precisely the failure: an AniList 401 that lands while the list
                // is open would drop the session and leave the ranking on screen
                // with no dashboard, no sign-in and no way forward but Back.
                //
                // The Library and the viewer's own profile are the same failure
                // now that the bar made them pages: both fall back to the demo
                // fixture when the session goes (`isDemo`), so nothing would move
                // the reader off them either - and a dropped session would leave
                // them looking at demo data with no dashboard, no sign-in and no
                // way forward but Back.
                if (currentRoute.isMainChromeRoute()) {
                    // `popUpTo(0)` is not a destination - it popped nothing and
                    // left the dashboard underneath the login screen, so signing
                    // out and back in replayed the old dashboard state.
                    navController.navigate(AppRoutes.LOGIN) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                }
            }
            else -> {}
        }
    }
}

@Composable
fun AppNavigation(
    authRepository: AuthRepository,
    authViewModel: AuthViewModel,
    themePreferences: ThemePreferences,
    /**
     * The app-lock choice. Settings writes it; `MainActivity` reads the same
     * DataStore to decide whether to draw the gate, so the switch and the lock
     * cannot disagree about whether the feature is on.
     */
    appLockPreferences: AppLockPreferences,
    /**
     * A tap on the home-screen widget asked for the profile's Activity tab.
     *
     * Passed in rather than read from the Activity's intent here so this stays a
     * pure function of its arguments - the widget's request arrives as an Intent
     * extra, which only `MainActivity` can see, and routing it through here is
     * what keeps the navigation graph from having to know about `Intent`s.
     */
    openProfileActivityOnLaunch: Boolean = false,
    /** Called once the request has been navigated to, so it is not replayed. */
    onProfileActivityOpened: () -> Unit = {},
    /** The test notification's tap asked for the inbox. */
    openNotificationsOnLaunch: Boolean = false,
    /** Called once the inbox request has been navigated to, so it is not replayed. */
    onNotificationsOpened: () -> Unit = {},
    /**
     * A real event alert's in-app route, when the Activity was started by one.
     *
     * A string rather than an `InboxNotification`: the tap can arrive in a new
     * process, and the payload has to be readable without the object that posted
     * it. `MainActivity` passes the extra through verbatim; validation happens
     * before navigation.
     */
    openRouteOnLaunch: String? = null,
    /** Every notification id in the tapped group, so the tap can mark them read. */
    notificationIdsToMarkRead: IntArray? = null,
    /** Called once the route has been handled, so a rotation does not replay it. */
    onRouteOpened: () -> Unit = {},
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    // Application-scoped: the hidden list is a property of the person, not of a
    // screen, and it has to survive the Settings screen and the detail sheet
    // being torn down. Without this the dashboards are built with a null store
    // and "Not interested" silently does nothing.
    val context = LocalContext.current
    val hiddenSequelsPreferences = remember(context) {
        HiddenSequelsPreferences(context.applicationContext)
    }

    // Application-scoped for the same reason: how often the list is re-fetched is
    // a property of the person, and the repository that caches the list outlives
    // any one screen. Two instances would mean two DataStore readers disagreeing
    // about the same preference.
    val refreshIntervalPreferences = remember(context) {
        RefreshIntervalPreferences(context.applicationContext)
    }

    // Application-scoped so the dashboard and Settings agree in one session:
    // the dashboard mirrors both flags and Settings writes them, and two
    // instances would read two copies of the same preference.
    val arrivingPreferences = remember(context) {
        ArrivingPreferences(context.applicationContext)
    }

    val quickAddPreferences = remember(context) {
        com.anisequel.data.repository.QuickAddPreferences(context.applicationContext)
    }

    // Application-scoped for the same reason as the rest: the toast host here and
    // the joke card in Settings are two readers of one preference. Two DataStore
    // instances would let the preview describe an edge the toast never uses.
    val jokePreferences = remember(context) {
        JokePreferences(context.applicationContext)
    }
    val jokeSettings by jokePreferences.settings.collectAsStateWithLifecycle(initialValue = JokeSettings())
    // A separate flow because saved lines are the reader's content rather than a
    // switch; the host needs them to draw the heart filled in the pill.
    val jokeFavourites by jokePreferences.favourites.collectAsStateWithLifecycle(initialValue = emptySet())

    // The Library page's remembered media type. Application-scoped and built here
    // for the same reason as the rest: one DataStore reader per process, so the
    // tab cannot disagree with itself about what was last chosen.
    val libraryPreferences = remember(context) {
        com.anisequel.data.repository.LibraryPreferences(context.applicationContext)
    }

    // Application-scoped for the same reason as the rest: the tier list is the
    // reader's own saved work, and a tier list built one visit and thrown away on
    // the next is worse than no feature at all. `remember` keyed on `context` is
    // what keeps one DataStore reader per process, so a second destination cannot
    // disagree with this one about what is filed where.
    val tierListPreferences = remember(context) {
        TierListPreferences(context.applicationContext)
    }

    // The seasonal overlay's shape, density, size and speed. Application-scoped
    // for the reason every other preference here is: the host mounted below and
    // the preview in Settings are two readers of one DataStore, so the page cannot
    // describe a sky the app is not drawing.
    val seasonalPreferences = remember(context) {
        SeasonalPreferences(context.applicationContext)
    }

    // Device facts the Seasonal page reads and writes: the cover-cache ceiling, whose
    // saved value the image loader is built from at process start. Application-scoped
    // like the rest, so the page's pill and the pipeline's ceiling are one fact.
    val devicePreferences = remember(context) {
        DevicePreferences(context.applicationContext)
    }

    // Which pages the bar offers. Application-scoped like the rest, because the
    // host draws the bar and Settings writes the switch: two DataStore readers
    // would let the switch describe a bar the host is not drawing.
    val mainTabPreferences = remember(context) {
        MainTabPreferences(context.applicationContext)
    }
    val tierListTab by mainTabPreferences.tierListTab.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_TIER_LIST_TAB
    )
    val searchTab by mainTabPreferences.searchTab.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_SEARCH_TAB
    )
    val searchAnimeEnabled by mainTabPreferences.searchAnimeEnabled.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_SEARCH_ANIME
    )
    val searchMangaEnabled by mainTabPreferences.searchMangaEnabled.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_SEARCH_MANGA
    )
    val searchTopBar by mainTabPreferences.searchTopBar.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_SEARCH_TOP_BAR
    )
    val tierTopBar by mainTabPreferences.tierTopBar.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_TIER_TOP_BAR
    )
    val notificationsTopBar by mainTabPreferences.notificationsTopBar.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_NOTIFICATIONS_TOP_BAR
    )
    val showTopBarMark by mainTabPreferences.showTopBarMark.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_TOP_BAR_MARK
    )
    val showTopBarTitle by mainTabPreferences.showTopBarTitle.collectAsStateWithLifecycle(
        initialValue = MainTabPreferences.DEFAULT_TOP_BAR_TITLE
    )

    val onboardingPreferences = remember(context) {
        OnboardingPreferences(context.applicationContext)
    }
    // Null until the answer has actually been read. Seeding `true` made a fresh
    // install paint Home and only then pop the setup wizard over it - the app's
    // first impression was a screen the reader was not allowed to use yet. The
    // gate below treats "not read" as a wait, not as "done".
    //
    // The warm read at process start is the one thing allowed to seed it, because
    // its answer *is* the stored answer: with it there, the app draws its first
    // real screen instead of a placeholder that said "Reading your setup..." for the
    // length of a file read.
    val onboardingCompleted by onboardingPreferences.completed.collectAsStateWithLifecycle(
        initialValue = StartupWarmup.onboardingCompleted
    )

    // How the media cards are drawn. Read here and handed down as a composition
    // local rather than as another parameter on every destination, because the
    // Library grid, the dashboard's sequel rows and the picker's own preview are
    // three readers of one fact - and a style passed to two of them would let the
    // preview describe a card the app does not build.
    val interfacePreferences = remember(context) {
        InterfacePreferences(context.applicationContext)
    }
    val cardStyle by interfacePreferences.cardStyle.collectAsStateWithLifecycle(
        initialValue = MediaCardStyle.DEFAULT
    )

    // The rest of the interface's answer - which layout, how dense the new
    // Library is, whether Home shows the Continue rail - in one emission. Read
    // here and provided as composition locals rather than threaded through every
    // destination: the dashboard, the Library, the bar and the Settings preview
    // have to agree, and a parameter is one more place they can disagree.
    // The bar's lift is the one preference that moves something the reader is
    // already looking at. Writing the preference on release used to snap the bar
    // and every list's bottom clearance in one frame - a jarring jump for a
    // control whose whole point is a visible amount of daylight - so the stored
    // value is interpolated once here, at the app root, and every reader of
    // `LocalMainBarLift` (the bar and the lists that reserve clearance) follows
    // the same spring. The Settings page keeps its own live draft for the thumb.
    // Clamped again on this side: DataStore can hold a value written by an older
    // build, and a lift outside the slider's range is not a layout this app draws.
    val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = StartupWarmup.interfaceSettings
            ?: InterfacePreferences.InterfaceSettings()
    )

    // One instance for the app: its answer cache is the feature (see [BetterPostersApi]).
    // The mapping is also written to a small file, so a cold start does not repeat
    // an ARM lookup for every card before a poster can be drawn.
    val betterPosters = remember {
        BetterPostersApi(cacheFile = java.io.File(context.filesDir, "better_posters_ids.json"))
    }
    // A float spring, not an int one: the local is fractional now so the bar's
    // flight is smooth, and the float spec is the one that can overshoot by the
    // pixels between two 4dp steps rather than by whole steps.
    val rawBarLift: State<Float> = animateFloatAsState(
        targetValue = NavBarLift.clamp(interfaceSettings.mainBarLift).toFloat(),
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "main_bar_lift"
    )
    // Clamped per frame, not only at the target. The spatial spring overshoots,
    // and on the way back to zero it spends a few frames below zero; that value
    // fed `Modifier.padding(bottom = ...)` and every list's `contentPadding`, and
    // Compose throws "Padding must be non-negative" on the frame it lands. A bar
    // cannot float below the screen, so zero is a hard floor.
    //
    // The ceiling is the one value this does *not* clamp to the stored range: the
    // spring is allowed a little room past the top so a lift to the maximum still
    // arrives with its own bounce instead of hitting a wall. See
    // [NavBarLift.clampAnimatedDp].
    val animatedBarLift: State<Float> = remember(rawBarLift) {
        derivedStateOf { NavBarLift.clampAnimatedDp(rawBarLift.value) }
    }

    // The planning confirmation, read once at the root for the same reason. The
    // dashboard still collects this flow for its hold/swipe settings; this read is
    // only the tick/cross switch, and it is what makes the behaviour follow the
    // reader from card to detail sheet without every host being handed it.
    val quickAddSettings by quickAddPreferences.settings.collectAsStateWithLifecycle(
        initialValue = com.anisequel.data.repository.QuickAddPreferences.QuickAddSettings()
    )
    val appScope = rememberCoroutineScope()

    // Derived from the enum, filtered by the setting - see [enabledMainTabs].
    // Remembered on the flag so the bar's list is the same instance across
    // recompositions; it is an index table for `MainBar`, not state.
    val mainTabs = remember(tierListTab, searchTab, searchAnimeEnabled, searchMangaEnabled) {
        enabledMainTabs(
            tierListTab = tierListTab,
            searchTab = searchTab,
            searchAnimeEnabled = searchAnimeEnabled,
            searchMangaEnabled = searchMangaEnabled
        )
    }

    // The disk tier under the repository's caches. Process-wide rather than
    // per-screen because the auth ViewModel's repository writes and clears the
    // same files - see [AniListSnapshots] - and it lives in private app storage
    // because everything in it can be re-fetched: Android emptying it under
    // storage pressure, or the user clearing the app's cache, costs a request
    // and never a screen. Sign-out deletes it explicitly rather than trusting
    // the OS to ever do so.
    val aniListSnapshots = remember(context) { AniListSnapshots.of(context) }

    // The cache window is a supplier rather than a value because the user can
    // change it from Settings while the app is open: reading it per lookup is
    // what makes "15 min" mean fifteen minutes from the moment it is picked,
    // rather than from the moment this repository was built.
    val aniListRepository = remember(authRepository) {
        AniListRepositoryImpl(
            apiService = NetworkClient.createApiService(authRepository),
            listCacheTtlMillis = refreshIntervalPreferences::currentStalenessMillis,
            snapshots = aniListSnapshots
        )
    }

    // The inbox preferences and its local read watermark are app-scoped because
    // the inbox and the Settings page are two readers of one answer: a Settings
    // reset that built its own store would leave the inbox still drawing dots from
    // a copy the reset never touched. DataStore is the shared file; these two
    // objects are the shared readers.
    val notificationPreferencesStore = remember(context) {
        NotificationPreferencesStore(context.applicationContext)
    }
    val notificationReadStore = remember(context) {
        NotificationReadStore(context.applicationContext)
    }

    // Background alert switches and the per-account delivery cursor. One reader
    // for the Settings page, the scheduling effect below and the worker's store;
    // two instances would mean two copies of the same cursor reasoning about the
    // same DataStore file.
    val notificationAlertStore = remember(context) {
        NotificationAlertStore(context.applicationContext)
    }

    // Application-scoped for the same reason: the notes are a property of the
    // build, and the release workflow reads the same file to write the release
    // body. Two readers of two copies is how an app claims a feature the
    // download page does not mention.
    val changelogRepository = remember(context) {
        ChangelogRepository(context.applicationContext)
    }

    // Mirrors the stored interval into the plain value the repository reads,
    // since a list-cache lookup cannot suspend. Started here rather than in the
    // preferences object because that would mean the class owning a CoroutineScope
    // it has no business having.
    LaunchedEffect(refreshIntervalPreferences) {
        refreshIntervalPreferences.observeInterval()
    }

    // Nothing is loaded until the stored session has actually been read.
    //
    // Picking a start destination from an unresolved state is what produced a
    // login screen on every cold start, and - because the OAuth round trip hands
    // the app off to the browser long enough for the process to be killed - a
    // login screen every time the user came *back* from signing in. It read as
    // the app forgetting they had asked to sign in, then signing them in anyway
    // a second later.
    //
    // A splash for the few tens of milliseconds this takes is the honest thing
    // to draw while the answer is genuinely unknown. Guessing is not.
    if (drawRestoringPlaceholder(authState, onboardingCompleted, modifier)) {
        return
    }

    // The setup is a full-screen dialog in its own window, but the navigation
    // graph used to be composed underneath it. On a fresh install that graph
    // built the dashboard, whose ViewModel starts the viewer and list requests in
    // its init, and every poster row behind an opaque screen began loading on the
    // same frames the reader was choosing their first theme. The wizard needs
    // none of that, so draw only the wizard while it is the answer; the app opens
    // after Finish or Skip writes the completion flag.
    if (onboardingCompleted == false && authState is AuthUiState.Authenticated) {
        // The setup's card preview asks for the same BetterPosters art the app
        // draws. These three are the only app providers that preview reads
        // through the card itself; the rest of the root provider block below is
        // deliberately not composed, because it is the dashboard plumbing the
        // wizard is being separated from.
        CompositionLocalProvider(
            LocalPosterOverlays provides interfaceSettings.posterOverlays,
            LocalPosterUniqueSeasons provides interfaceSettings.posterUniqueSeasons,
            LocalBetterPosters provides betterPosters
        ) {
            FirstRunSetupHost(
                completed = false,
                authState = authState,
                onboardingPreferences = onboardingPreferences,
                interfacePreferences = interfacePreferences,
                themePreferences = themePreferences,
                jokePreferences = jokePreferences,
                mainTabPreferences = mainTabPreferences,
                refreshIntervalPreferences = refreshIntervalPreferences
            )
        }
        return
    }

    // The signed-in dashboard is scoped to the activity, not to its destination,
    // for two reasons: rotating the device used to throw it away and re-fetch the
    // user's entire list, and Settings needs the same viewer profile that the
    // dashboard already holds - it used to be passed through a plain `remember`,
    // which lost the profile on every configuration change.
    //
    // Built only when there is a session, and keyed on the token. Both halves are
    // load-bearing:
    //
    // `DashboardViewModel` loads in its `init`, so constructing it while
    // unauthenticated issued the viewer query with no `Authorization` header at
    // all. AniList answers that 401 "Unauthorized.", the repository classified it
    // as a dead session, and because the ViewModel is activity-scoped the screen
    // kept that error for good - so signing in landed the user on "Session
    // expired. Please re-authenticate." having just been told their sign-in
    // succeeded. Nothing re-ran the `init`, so no retry could clear it. It read
    // as the app refusing the login it had just accepted.
    //
    // Keying on the token means signing out and back in produces a fresh
    // ViewModel whose `init` runs against the token actually in force, instead of
    // re-showing whatever the previous session left behind.
    val authenticated = authState as? AuthUiState.Authenticated

    val mainDashboardViewModel: DashboardViewModel? = if (authenticated != null) {
        viewModel(
            key = "dashboard_${authenticated.token}",
            factory = DashboardViewModel.Factory(
                aniListRepository = aniListRepository,
                hiddenSequelsPreferences = hiddenSequelsPreferences,
                refreshIntervalPreferences = refreshIntervalPreferences,
                arrivingPreferences = arrivingPreferences
            )
        )
    } else {
        null
    }

    // Collected once here, beside the session, so the profile routes have the
    // viewer's name and id without each of them re-reading the dashboard's
    // state. The id is the load-bearing half: without it the profile screen
    // looks its list up by name, misses the cache the dashboard just filled, and
    // spends AniList's most expensive request re-downloading a list it already
    // holds. See `ProfileDestination`.
    //
    // The empty flow is the same one Settings uses, for the same reason: a
    // null-propagating `?.` would hide the `collectAsState` call on the frames
    // where there is no session, and re-entering this lambda with a different
    // call sequence crashes at runtime.
    val dashboardFlow = mainDashboardViewModel?.uiState ?: EmptyDashboardState
    val dashboardState by dashboardFlow.collectAsStateWithLifecycle()

    // Derived rather than read straight off the state, because `uiState` is
    // replaced on every dashboard recompute - which includes every character
    // typed into the dashboard's search box. A plain read here subscribed this
    // composable, the app's root, to all of them, so each keystroke recomposed the
    // `NavHost`, the bar and the toast host to discover that the viewer was still
    // the same person. `derivedStateOf` compares by equality, so it invalidates
    // only when the identity actually changes.
    //
    // Keyed on the flow because signing in or out swaps the ViewModel and with it
    // the state being read; a derived state built over the old one would keep
    // reporting the previous account's viewer.
    val signedInViewer by remember(dashboardFlow) {
        derivedStateOf { (dashboardState as? DashboardUiState.Success)?.viewer }
    }

    // The local recommendation pipeline and the reader's saved profile. Both are
    // application-scoped for the reason every preference here is: Home's rail and
    // the full screen are two readers of one profile, and a second instance would
    // build a second candidate cache. Constructed after the viewer because the
    // repository needs the signed-in id for library mode; the lambda reads the
    // current delegated value, so signing in or out does not leave it stale.
    val recommendationRepository = remember(aniListRepository) {
        RecommendationRepositoryImpl(
            aniList = aniListRepository,
            viewerId = { signedInViewer?.id }
        )
    }
    val recommendationPreferences = remember(context) {
        RecommendationPreferences(context.applicationContext)
    }

    // The Next Up decisions, filters and picker session. Application-scoped so
    // leaving the page and coming back restores the same deck, and one DataStore
    // reader per process so two destinations cannot disagree about a saved row.
    val nextUpPreferences = remember(context) {
        NextUpPreferences(context.applicationContext)
    }

    // Whether the *app* is in the foreground, read once here where the lifecycle
    // owner is the Activity rather than a destination.
    //
    // It is passed down to the dashboard instead of being observed there because
    // the two resumes are not the same event: a `NavBackStackEntry` reports
    // `ON_RESUME` every time the reader returns to its page, so a freshness check
    // hung on it also ran on every Settings round trip - and on "Always", where a
    // zero-length interval is overdue the instant it is measured, each of those
    // re-downloaded the whole collection. This composition outlives every
    // destination, so `rememberIsResumed` flips only when the Activity does.
    val appResumed = rememberIsResumed()

    // The dashboard values the Library and Settings graphs read.
    //
    // They used to be handed the whole state instead, which put a read of it in
    // the root composition: every publish - including one per keystroke in the
    // dashboard's search box - gave the graphs a new state instance and
    // recomposed the root, the bar and the toast host to discover the error and
    // the two counts were unchanged. Derived states compare by equality, so
    // these invalidate only on a real change.
    val dashboardError by remember(dashboardFlow) {
        derivedStateOf { dashboardState as? DashboardUiState.Error }
    }
    val totalWatchedCount by remember(dashboardFlow) {
        derivedStateOf { (dashboardState as? DashboardUiState.Success)?.totalWatchedCount }
    }
    val totalMissedCount by remember(dashboardFlow) {
        derivedStateOf { (dashboardState as? DashboardUiState.Success)?.totalMissedCount }
    }

    // The entries Settings' card preview draws. Derived for the same reason
    // as the counts above: `uiState` is replaced on every recompute, and a plain
    // read here would subscribe the app root to all of them to discover that the
    // same covers are still on screen. `cardPreviewEntries` is memoised on
    // the collection, so this only changes when the library actually changes.
    val cardPreview by remember(dashboardFlow) {
        derivedStateOf { (dashboardState as? DashboardUiState.Success)?.cardPreview.orEmpty() }
    }

    // The Library page's remembered filters and grid position, resolved beside the
    // other app-scoped stores rather than inside the route: the route is disposed
    // when the reader switches tabs, and re-asking DataStore - or re-remembering the
    // grid - on every return is the failure this page was fixed for when it was the
    // profile's fourth tab (see `RememberedLibraryView`). One DataStore reader per
    // process, as everywhere.
    val librarySelection = rememberLibrarySelection(libraryPreferences)
    val libraryGridState = rememberLazyGridState()
    // The detail sheet's on-demand fetches, held here for the whole app rather than
    // per route: the Library, the Profile and a studio page all open the same
    // `SequelDetailSheet`, and each used to own a store of its own. That is why the
    // same title opened from two tabs was two requests and two caches, and why a
    // title the Library had already loaded could still arrive at a profile without
    // its data. One host makes the sheet the same page wherever the tap came from;
    // leaving a tab and coming back no longer re-fetches a synopsis it already has.
    //
    // The dashboard is the one exception, and it is not a second rule: its store
    // also folds each answer into the recommendation cards behind the sheet, which
    // is a dashboard-only write. See `MediaDetailHost`.
    //
    // Deliberately not gated on `authenticated`: this host now serves the studio
    // page too, whose titles are fetched live even in the demo, so a "do not
    // fetch" flag here would leave a real studio title's sheet half empty. The
    // demo's own summaries are complete already, so the fetch they trigger is
    // redundant rather than wrong.
    val detailHost = rememberMediaDetailHost(aniListRepository)

    // The one entry editor the non-dashboard hosts share: the Library and the
    // studio page open the same `SequelDetailSheet` the dashboard does, and a
    // sheet that has the "My Entry" tab in one place but not in another is two
    // different sheets over the same title. `authenticated` is the gate rather
    // than `signedInViewer`, which stays null until the dashboard answers: the
    // editor's load omits the user id when it has none and AniList resolves the
    // entry under the session, so a known id is a refinement, not a requirement.
    // A demo session has no session to write with, so it gets null and the tab is
    // left out entirely.
    val sharedEntryEditor = remember(authenticated != null, signedInViewer?.id) {
        if (authenticated == null) {
            null
        } else {
            RepositoryEntryEditor(aniListRepository, signedInViewer?.id)
        }
    }

    // One handoff for the inbox's thread destination. It is intentionally not
    // saved: a process death still has the ids and can fetch the thread's newest
    // page, while the body the row already downloaded is the part worth keeping
    // across the navigation call itself.
    val notificationThreadSeedStore = remember { NotificationThreadSeedStore() }

    AuthNavigationEffect(navController = navController, authState = authState)

    LaunchRequestEffects(
        navController = navController,
        authState = authState,
        viewerId = signedInViewer?.id,
        openProfileActivityOnLaunch = openProfileActivityOnLaunch,
        onProfileActivityOpened = onProfileActivityOpened,
        openNotificationsOnLaunch = openNotificationsOnLaunch,
        onNotificationsOpened = onNotificationsOpened,
        openRouteOnLaunch = openRouteOnLaunch,
        notificationIdsToMarkRead = notificationIdsToMarkRead,
        notificationReadStore = notificationReadStore,
        notificationPreferencesStore = notificationPreferencesStore,
        onRouteOpened = onRouteOpened
    )

    // Schedules, updates or cancels the periodic check. Kept here rather than in
    // the Settings page so signing out - which can happen from Settings or from
    // the dashboard - always stops the worker and clears the tray.
    NotificationAlertSchedulingEffect(
        context = context.applicationContext,
        store = notificationAlertStore,
        authState = authState,
        viewerId = signedInViewer?.id
    )

    // Keeps the home-screen widgets in step with the live dashboard counts.
    //
    // Called rather than inlined because nothing in this body may read the
    // dashboard state: `uiState` is replaced on every filter keystroke, and a
    // read here invalidated the app's root - the `NavHost`, the bar and the toast
    // host - once per character typed into the dashboard's search box. Hoisting
    // the sync into its own composable confines that invalidation to a scope that
    // draws nothing.
    WidgetSync(dashboardFlow = dashboardFlow, authState = authState, context = context)

    // One provider for every markdown surface in the app: a person's bio, a
    // comment, a draft preview and a title's synopsis all draw AniList link
    // cards, and each of them used to need its own cover plumbing - which is
    // how the Creator page ended up drawing badges with no posters while the
    // profile's About card beside it drew them correctly. Provided here, at
    // the app's only composition root, a surface gets covers by rendering its
    // document with `NovaMarkdownWithCovers` and nothing else.
    // Scrolls and taps from every page are observed at the root and become wind
    // for the seasonal sky. This is a *parent* observer: it never consumes the
    // gesture, so every control under it still gets the tap it always did. It is
    // installed even while the effect is off because the observers cannot be
    // added retroactively to a gesture in progress. See SeasonalWind.
    val seasonalAmbient = rememberSeasonalAmbientModifier()

    // The rail and a Nova title page's two recommendation shelves must read one
    // repository and one saved profile. Remembered so a recomposition of the app
    // root cannot hand the detail sheet a new, unconfigured client.
    val recommendationServices = remember(recommendationRepository, recommendationPreferences) {
        RecommendationServices(recommendationRepository, recommendationPreferences)
    }

    // The title page's "load more" follows the same repository the detail cache
    // uses, provided rather than threaded through eight sheet call sites.
    val detailRecommendationLoader = remember(aniListRepository) {
        detailRecommendationLoader(aniListRepository)
    }

    // The watch-order page's bounded resolver, beside the recommendation loader
    // for the same reason: provided once from the app's one repository rather
    // than threaded through every sheet host, and holding its own cache so a
    // franchise's order is resolved once per process.
    val watchOrderLoader = remember(aniListRepository) {
        watchOrderLoader(aniListRepository)
    }

    // The franchise card's wider walk, beside the order's loader and built from
    // the same repository: a title's page asks for its neighbours' relations in
    // order to show side material filed against another season.
    val franchiseGraphLoader = remember(aniListRepository) {
        franchiseGraphLoader(aniListRepository)
    }

    ProvideNovaCovers(aniListRepository) {
        CompositionLocalProvider(
            LocalMediaCardStyle provides cardStyle,
            // The card design beside the card style it belongs with. Both are facts
            // about the same card, so they are provided at the same place and read by
            // the same surfaces - a size supplied anywhere else would be the one copy
            // that disagreed.
            LocalCardDesign provides interfaceSettings.cardDesign,
            // Whose rating a card prints, provided beside the card design for the
            // same reason: it is read by the Library grid, a profile's list and the
            // Settings preview, and a value threaded by hand stops reaching one of
            // them the day a fourth surface is added.
            LocalListRatings provides ListRatingVisibility(
                showMine = interfaceSettings.showMyRatings,
                showTheirs = interfaceSettings.showTheirRatings
            ),
            // The list query asks AniList to normalise every score to POINT_100,
            // which is right for comparisons and wrong for display: an eight on a
            // ten-point account is 80 here. Handing the account's own format to
            // the cards lets them print 8/10, 80/100, 8.5/10, 4/5 or 2/3 instead
            // of a bare number that looks like a percentage.
            LocalScoreFormat provides ScoreFormat.fromApi(
                signedInViewer?.mediaListOptions?.scoreFormat
            ),
            // The art behind those captions, provided here for the same reason: one
            // picker, six card surfaces, and no way to thread it by hand that does
            // not eventually miss one of them.
            LocalPosterSource provides interfaceSettings.posterSource,
            LocalPosterOverlays provides interfaceSettings.posterOverlays,
            LocalPosterUniqueSeasons provides interfaceSettings.posterUniqueSeasons,
            LocalBetterPosters provides betterPosters,
            LocalDetailRecommendationLoader provides detailRecommendationLoader,
            LocalDetailRecommendationPagingMemory provides remember {
                DetailRecommendationPagingMemory()
            },
            LocalWatchOrderLoader provides watchOrderLoader,
            LocalFranchiseGraphLoader provides franchiseGraphLoader,
            // The progress style outlives one title: the cards are the same
            // composables on every route, so a reader who picks the rocket must
            // meet it again on the next title.
            LocalProgressBarStyle provides interfaceSettings.progressBarStyle,
            LocalSetProgressBarStyle provides remember(interfacePreferences, appScope) {
                { style: ProgressBarStyle ->
                    appScope.launch { interfacePreferences.setProgressBarStyle(style) }
                }
            },
            LocalLibraryViewMode provides interfaceSettings.libraryView,
            LocalShowContinueRail provides interfaceSettings.showContinueRail,
            LocalContinueRailStyle provides interfaceSettings.continueRailStyle,
            LocalWatchOrderEnabled provides interfaceSettings.watchOrderEnabled,
            LocalSetWatchOrderEnabled provides remember(interfacePreferences, appScope) {
                { enabled: Boolean ->
                    appScope.launch { interfacePreferences.setWatchOrderEnabled(enabled) }
                }
            },
            LocalShowHomeGreeting provides interfaceSettings.showHomeGreeting,
            LocalShowRecommendationRail provides interfaceSettings.showRecommendationRail,
            LocalMadeForYouStyle provides interfaceSettings.madeForYouStyle,
            LocalNovaHomeSectionOrder provides interfaceSettings.novaHomeSectionOrder,
            LocalHomeSequelStyle provides interfaceSettings.homeSequelStyle,
            // One door to a person's profile, supplied above the graph so the
            // title page's friends row - drawn inside a dialog window - reaches
            // the same destination as any other face in the app.
            LocalOpenUserProfile provides remember(navController) {
                { userId: Int, name: String ->
                    navController.navigateSingle(ProfileRoutes.byId(userId, name))
                }
            },
            // The same door for AniList links inside Markdown: an anime, manga,
            // person, studio or user URL opens the app's own page instead of
            // handing the reader to the browser. Anything else declines and
            // falls through to the existing external-link/copy path.
            LocalAniListLinkOpener provides remember(navController) {
                { url: String ->
                    val link = AniListLink.parse(url)
                    if (link == null) {
                        false
                    } else {
                        navController.navigateSingle(routeForAniListLink(link))
                        true
                    }
                }
            },
            LocalRecommendationServices provides recommendationServices,
            LocalMainBarLift provides animatedBarLift,
            LocalConfirmPlanningAdd provides quickAddSettings.confirmAdds,
            // Both halves off means the search page has no question left to ask,
            // so neither it nor its shortcut should still be offered. One half on
            // is enough for both: the page is still useful.
            LocalSearchTopBarShortcut provides catalogueShortcutOffered(
                shortcutEnabled = searchTopBar,
                searchAnimeEnabled = searchAnimeEnabled,
                searchMangaEnabled = searchMangaEnabled
            ),
            LocalTierTopBarShortcut provides tierTopBar,
            LocalNotificationsTopBarShortcut provides notificationsTopBar,
            LocalShowTopBarMark provides showTopBarMark,
            LocalShowTopBarTitle provides showTopBarTitle,
            LocalSearchAnimeEnabled provides searchAnimeEnabled,
            LocalSearchMangaEnabled provides searchMangaEnabled
        ) {
            // Opaque, and that is the point.
            //
            // A page arrives scaled to 94% and fading up while the page it covers
            // fades out and settles to 98%: for a few frames neither of them is
            // full-size and neither is solid, so what shows through is whatever this
            // Box is painted. With no background here it was the Activity window - and
            // the platform default is black, so a fast double tap on the Settings icon
            // (or any chained navigation) flashed the whole screen black between two
            // screens that were both perfectly themed. The fade is the app's motion
            // language and stays; the surface behind it is what was missing.
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    // Mounted once, above the graph, so every scrollable page
                    // reaches the bar's hide-on-scroll rule without a single
                    // screen having to know it exists. The connection never
                    // consumes, and it sits beside the seasonal wind rather
                    // than replacing it - both are observers of the same
                    // gesture.
                    .nestedScroll(MainBarAutoHide.connection)
                    .then(seasonalAmbient)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = if (authState is AuthUiState.Authenticated) AppRoutes.DASHBOARD else AppRoutes.LOGIN,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = {
                        enterPage(
                            from = initialState.destination.route,
                            to = targetState.destination.route
                        )
                    },
                    exitTransition = {
                        exitPage(
                            from = initialState.destination.route,
                            to = targetState.destination.route,
                            popped = false
                        )
                    },
                    popEnterTransition = {
                        popEnterPage(
                            from = initialState.destination.route,
                            to = targetState.destination.route
                        )
                    },
                    popExitTransition = {
                        exitPage(
                            from = initialState.destination.route,
                            to = targetState.destination.route,
                            popped = true
                        )
                    }
                ) {
                    authDestinations(
                        navController = navController,
                        authViewModel = authViewModel,
                        authState = authState
                    )

                    // The profile header's count tiles, on the reader's own
                    // profile: write the type the tile counts, then switch to
                    // the Library tab - the same write-then-switch the
                    // dashboard's list shortcuts below make. One definition
                    // for both profile graphs, so the two cannot scope the
                    // Library differently.
                    val openLibraryAtType: (LibraryType) -> Unit = { type ->
                        appScope.launch { libraryPreferences.setType(type.name) }
                        navController.navigateToMainTab(
                            MainTab.LIBRARY,
                            signedIn = authenticated != null
                        )
                    }

                    dashboardDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository,
                        mainDashboardViewModel = mainDashboardViewModel,
                        quickAddPreferences = quickAddPreferences,
                        hiddenSequelsPreferences = hiddenSequelsPreferences,
                        refreshIntervalPreferences = refreshIntervalPreferences,
                        arrivingPreferences = arrivingPreferences,
                        appResumed = appResumed,
                        // A list shortcut has to land on the half it named. Writing
                        // the remembered type before the tab switch is what makes
                        // "Manga List" open manga even on a first visit, when no
                        // page has chosen a type yet.
                        onOpenLibrary = { rememberedType ->
                            if (!rememberedType.isNullOrBlank()) {
                                appScope.launch {
                                    libraryPreferences.setType(rememberedType)
                                }
                            }
                            navController.navigateToMainTab(
                                MainTab.LIBRARY,
                                signedIn = authenticated != null
                            )
                        },
                        onSignInAgain = authViewModel::logout,
                        recommendationRepository = recommendationRepository,
                        recommendationPreferences = recommendationPreferences,
                        // The one hop from Home's rail (both actions) and from a
                        // title page's "Find Similar Anime". Nothing else may push
                        // this route: one destination, one spelling of it.
                        onOpenRecommendations = { seedId, apply ->
                            navController.navigateSingle(
                                AppRoutes.recommendations(seedId = seedId, apply = apply)
                            )
                        },
                        onHideRecommendations = {
                            appScope.launch {
                                interfacePreferences.setShowRecommendationRail(false)
                            }
                        }
                    )

                    recommendationDestination(
                        navController = navController,
                        recommendationRepository = recommendationRepository,
                        recommendationPreferences = recommendationPreferences,
                        aniListRepository = aniListRepository,
                        entryEditor = sharedEntryEditor
                    )

                    profileDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository,
                        detailHost = detailHost,
                        signedInViewer = signedInViewer,
                        authenticated = authenticated,
                        dashboardError = dashboardError,
                        mainDashboardViewModel = mainDashboardViewModel,
                        onSignInAgain = authViewModel::logout,
                        onOpenLibrary = openLibraryAtType
                    )

                    tierListDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository,
                        tierListPreferences = tierListPreferences,
                        signedInViewer = signedInViewer,
                        authenticated = authenticated,
                        dashboardError = dashboardError,
                        mainDashboardViewModel = mainDashboardViewModel,
                        onSignInAgain = authViewModel::logout
                    )

                    libraryDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository,
                        detailHost = detailHost,
                        sharedEntryEditor = sharedEntryEditor,
                        mainDashboardViewModel = mainDashboardViewModel,
                        dashboardError = dashboardError,
                        signedInViewer = signedInViewer,
                        authenticated = authenticated,
                        librarySelection = librarySelection,
                        libraryGridState = libraryGridState,
                        onSignInAgain = authViewModel::logout
                    )

                    studioDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository,
                        detailHost = detailHost,
                        sharedEntryEditor = sharedEntryEditor
                    )

                    personProfileDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository
                    )

                    otherDestinations(
                        navController = navController,
                        signedIn = authenticated != null,
                        viewerId = signedInViewer?.id,
                        aniListRepository = aniListRepository,
                        nextUpStore = nextUpPreferences,
                        quickAddPreferences = quickAddPreferences,
                        dashboardViewModel = mainDashboardViewModel,
                        detailHost = detailHost,
                        entryEditor = sharedEntryEditor,
                        onOpenRecommendations = {
                            navController.navigateSingle(AppRoutes.recommendations())
                        }
                    )

                    settingsDestinations(
                        navController = navController,
                        authViewModel = authViewModel,
                        themePreferences = themePreferences,
                        appLockPreferences = appLockPreferences,
                        refreshIntervalPreferences = refreshIntervalPreferences,
                        arrivingPreferences = arrivingPreferences,
                        quickAddPreferences = quickAddPreferences,
                        libraryPreferences = libraryPreferences,
                        mainTabPreferences = mainTabPreferences,
                        jokePreferences = jokePreferences,
                        changelogRepository = changelogRepository,
                        seasonalPreferences = seasonalPreferences,
                        devicePreferences = devicePreferences,
                        interfacePreferences = interfacePreferences,
                        aniListRepository = aniListRepository,
                        totalWatchedCount = totalWatchedCount,
                        totalMissedCount = totalMissedCount,
                        cardPreview = cardPreview,
                        signedInViewer = signedInViewer,
                        notificationPreferencesStore = notificationPreferencesStore,
                        notificationReadStore = notificationReadStore,
                        notificationAlertStore = notificationAlertStore
                    )

                    notificationDestinations(
                        navController = navController,
                        aniListRepository = aniListRepository,
                        notificationPreferencesStore = notificationPreferencesStore,
                        notificationReadStore = notificationReadStore,
                        signedInViewer = signedInViewer,
                        entryEditor = sharedEntryEditor,
                        threadSeedStore = notificationThreadSeedStore,
                        detailHost = detailHost,
                        onSignInAgain = authViewModel::logout,
                        onOpenLibrary = openLibraryAtType
                    )
                }

                // The seasonal sky is painted between the page and the chrome: over
                // every screen, under the bar and the joke toast. It draws no pointer
                // input, so every tap falls through to the page it covers - the one
                // property a full-screen decoration must have.
                //
                // Mounted here rather than inside a route because a screen cannot draw
                // something that outlives it, and the effect is meant to be one sky
                // over the whole app rather than a different one per page.
                SeasonalParticleHost(preferences = seasonalPreferences)

                // The bar and the joke toast float over whichever page is on screen
                // rather than living inside a route: a screen cannot draw chrome that
                // outlives it, and the pages the bar switches between should not each
                // have to remember to draw it.
                //
                // Both hosts read the current route themselves instead of being handed
                // it from here. Reading it in this scope - the same one that calls
                // `NavHost` - meant every push, pop and tab switch invalidated the call
                // site of the graph and re-ran its destination table, to move two
                // overlays that were the only things on screen which actually changed.
                // The reads now live one scope down, in `MainChrome.kt`.
                MainBarHost(
                    navController = navController,
                    tabs = mainTabs,
                    // The largest the viewer's avatar has; the bar falls back to a glyph
                    // while it is still unknown.
                    profileAvatarUrl = signedInViewer?.avatar?.large ?: signedInViewer?.avatar?.medium,
                    signedIn = authenticated != null
                )

                JokeHost(
                    navController = navController,
                    preferences = jokePreferences,
                    settings = jokeSettings,
                    favourites = jokeFavourites
                )
            }
        }
    }
}

/**
 * The destinations an auth emission must not yank the reader off, in either
 * direction.
 *
 * The bar's own pages are the base of the set, and the signed-in surfaces
 * pushed from them (notifications, their detail routes, the Other hub, Schedule
 * and Next Up) are here too. Without those, a session that arrived while one
 * was open navigated to Dashboard, and a session that dropped left a
 * signed-in-only page on screen instead of replacing it with Login. Naming the
 * set once keeps the two rules from drifting apart.
 */
internal fun String?.isMainChromeRoute(): Boolean =
 this == AppRoutes.DASHBOARD ||
 this == AppRoutes.LIBRARY ||
 this == AppRoutes.SEARCH ||
 this == AppRoutes.TIER_LIST ||
 this == ProfileRoutes.OWN_ROUTE ||
 // The profile's Wrap-Up child is reached from the Activity tab and would
 // otherwise be pulled back to Dashboard by an auth emission that lands on it.
 this == WrapUpRoutes.ROUTE ||
 this == AppRoutes.SETTINGS ||
 // The signed-in surfaces reached from the bar's pages. They were missing
 // from the set, so an auth emission arriving while a notification or the
 // Other hub was open either pulled the reader to Dashboard on sign-in or
 // left a signed-in-only page on screen after the session dropped.
 this == AppRoutes.SETTINGS_NOTIFICATIONS ||
 this == AppRoutes.NOTIFICATIONS ||
 this == AppRoutes.NOTIFICATION_MEDIA ||
 this == AppRoutes.NOTIFICATION_ACTIVITY ||
 this == AppRoutes.NOTIFICATION_ACTIVITY_POST ||
 this == AppRoutes.NOTIFICATION_THREAD ||
 this == PersonProfileRoutes.ROUTE ||
 this == AppRoutes.OTHER ||
 this == AppRoutes.SCHEDULE ||
 this == AppRoutes.NEXT_UP

/**
 * The demo profile's name.
 *
 * Deliberately the same name as [com.anisequel.data.repository.DemoDataProvider]
 * uses for its viewer, so the profile screen's own route and its fixture agree
 * about who "this" is.
 */
internal const val DEMO_USERNAME = "OtakuExplorer"
