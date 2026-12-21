package com.anisequel

import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.network.NetworkClient
import com.anisequel.data.network.RateLimitNotice
import com.anisequel.data.network.AniListErrorKind
import com.anisequel.data.network.friendlyCopy
import com.anisequel.data.network.SystemNotices
import com.anisequel.data.notifications.NotificationLaunchPayload
import com.anisequel.data.notifications.SystemNotifications
import com.anisequel.data.repository.AniListRepositoryImpl
import com.anisequel.data.repository.AniListSnapshots
import com.anisequel.data.repository.AppLockPreferences
import com.anisequel.data.repository.AuthRepository
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.StartupWarmup
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.ui.components.update.UpdateController
import com.anisequel.ui.components.update.UpdatePromptHost
import com.anisequel.ui.components.update.rememberUpdateController
import com.anisequel.ui.navigation.AppNavigation
import com.anisequel.ui.screens.settings.CrashNoticeDialog
import com.anisequel.ui.navigation.RestoringPlaceholder
import com.anisequel.ui.security.AppLockGate
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.theme.LocalImmersiveMode
import com.anisequel.ui.theme.CustomRefreshGifConfig
import com.anisequel.ui.theme.LocalCustomRefreshGif
import com.anisequel.ui.theme.LocalRefreshAnimationStyle
import com.anisequel.ui.theme.applyImmersiveMode
import com.anisequel.ui.theme.immersiveDisplayInsets
import com.anisequel.ui.theme.ThemePalette
import com.anisequel.ui.viewmodel.AuthViewModel
import com.anisequel.ui.viewmodel.seedAuthState
import java.lang.ref.WeakReference
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    companion object {
        /** Extra used by the profile-activity widget to request opening the activity screen. */
        const val EXTRA_WIDGET_OPEN_ACTIVITY = "anisequel.widget.open_activity"

        /** Saved-state keys for a notification route that has not been opened yet. */
        private const val KEY_ALERT_ROUTE = "anisequel.notifications.pending_route"
        private const val KEY_ALERT_IDS = "anisequel.notifications.pending_ids"

        /**
         * The launch payload already handled, so a rotation can tell the
         * replayed intent from a new tap. See `NotificationLaunchPayload`.
         */
        private const val KEY_LAUNCH_TOKEN = "anisequel.notifications.launch_token"

        /** Requests that were still pending when the Activity was saved. */
        private const val KEY_WIDGET_REQUEST = "anisequel.widget.pending_activity"
        private const val KEY_INBOX_REQUEST = "anisequel.notifications.pending_inbox"
    }

    /**
     * Survives a configuration change but not process death.
     *
     * The lock is a field on the Activity, so a rotation built a fresh Activity
     * whose first composition armed the gate again - the reader unlocked,
     * rotated the phone, and was asked to unlock it again. This holds the
     * unlocked state across that recreation. A process death while in the
     * background creates a new ViewModel, so the gate is still armed when the
     * app comes back from the launcher.
     */
    private val appLockState: AppLockStateViewModel by viewModels()

    private lateinit var authRepository: AuthRepository
    private lateinit var themePreferences: ThemePreferences
    private lateinit var appLockPreferences: AppLockPreferences

    /**
     * Read here as well as in [com.anisequel.ui.navigation.AppNavigation], for the one
     * value that has to be in scope before a single page is composed: the display
     * density the whole theme draws at. Two readers of the same DataStore is not two
     * sources of truth - DataStore serialises them - and the alternative was threading
     * the setting down from the navigation graph, which cannot apply it *above* itself.
     */
    private lateinit var interfacePreferences: InterfacePreferences

    /**
     * The stored app-lock choice, mirrored out of the flow so `onStop` can read
     * it. The flow is collected in the composition, which is not alive when the
     * Activity is stopped.
     */
    private var appLockEnabled = false

    /**
     * The full-screen choice, mirrored out of the flow so `onWindowFocusChanged`
     * can re-apply it without composition - the focus callback can arrive before
     * the composition has a settings value, and re-applying a stale one is how the
     * bars end up back on a screen that asked for them hidden.
     */
    private var immersiveEnabled: Boolean? = null

    /**
     * False until the lock preference has actually been read.
     *
     * Without this the first frame would compose the unlocked navigation tree
     * and only then learn it should have been covered - a one-frame view of the
     * reader's list is still a view of it, and on a cold start it can be the
     * frame the system snapshots for the recents switcher.
     *
     * Seeded from [StartupWarmup] for the one answer that is safe to seed: a
     * stored *off* means there is nothing to cover, so the gate is already
     * resolved and the placeholder never draws. A stored *on* is deliberately not
     * seeded - the lock has not been drawn yet, and skipping the placeholder
     * there is the one-frame view above. It resolves on the first composition's
     * own effect instead, exactly as it did before the warm read existed.
     */
    private var appLockReady by mutableStateOf(StartupWarmup.appLockEnabled == false)

    /**
     * Whether the platform's own animation scale is non-zero.
     *
     * The app's Motion style is a preference inside the app; this is the phone's
     * accessibility switch, and it outranks it. Developer Options' "Animation
     * off" and the accessibility "Remove animations" setting both land here, and
     * a reader who asked the system for no motion did not mean "no motion except
     * AniSequel's". Read in [onResume] rather than once at launch because the
     * switch is changed in another app's Settings screen, which does not restart
     * this Activity.
     */
    private var systemAnimationsEnabled by mutableStateOf(
        // Read at construction as well as in `onResume`, so the first composed
        // frame already honours the switch instead of playing one entrance and
        // then snapping the rest of the session.
        ValueAnimator.areAnimatorsEnabled()
    )

    /** True while the lock gate is drawn over the app. */
    private var _isLocked by mutableStateOf(false)
    val isLocked: Boolean get() = _isLocked

    /**
     * True while the system credential prompt is up.
     *
     * The prompt can stop the Activity on some OEMs. Re-arming the lock from
     * that `onStop` would mark the app locked while the user is in the middle of
     * authenticating, so the prompt's own lifecycle is excluded.
     */
    private var biometricPromptVisible = false

    /**
     * Set when the home-screen widget asked to open the profile's Activity tab.
     *
     * Compose state rather than a plain `Boolean` because the widget's tap can
     * arrive at three different moments - a cold launch, a warm launch through
     * `onNewIntent`, or not at all - and only the first two of those happen during
     * a composition. A field that the composition does not observe would be read
     * once, on whichever frame happened to look at it.
     *
     * Cleared by [AppNavigation] once it has navigated, so the request is not
     * replayed on the next recomposition.
     */
    private var openProfileActivityRequest by mutableStateOf(false)

    /**
     * Set when the test notification was tapped.
     *
     * The same three arrival moments as the widget request above, and the same
     * Compose field: a plain Boolean would not wake the graph for a tap that
     * lands while the app is already composed.
     */
    private var openNotificationsRequest by mutableStateOf(false)

    /**
     * A real event alert's in-app destination, when Android started us by one.
     *
     * Held as the raw route string plus the group's ids, not as an
     * `InboxNotification`: the tap may create a new process, and the only thing
     * that survives that is what the `PendingIntent` wrote into the extras. The
     * navigation graph validates the route before using it - `MainActivity` is
     * exported, so this extra is not trusted input.
     *
     * Cleared by [com.anisequel.ui.navigation.AppNavigation] after it has
     * navigated, so a rotation does not replay the jump.
     */
    private var pendingNotificationRoute by mutableStateOf<String?>(null)
    private var pendingNotificationIds by mutableStateOf<IntArray?>(null)

    /**
     * Identity of the launch payload this Activity has already consumed.
     *
     * The notification extras stay on the intent for the Activity's whole life,
     * so something has to distinguish a rotation (same payload, already
     * handled) from a fresh tap into a recreated Activity (restored bundle,
     * new payload). [NotificationLaunchPayload] is that comparison; this is
     * only the remembered value, saved in [onSaveInstanceState].
     */
    private var handledLaunchToken: String? = null

    /**
     * Held so [onResume] can reach the updater.
     *
     * The controller is process-wide and created inside the composition, so it
     * does not exist at the time `onCreate` starts. Assigning it during
     * composition and reading it here is what lets returning from the
     * install-permission Settings screen continue straight into the installer.
     *
     * Weakly held on purpose: this field is only ever a way to reach the shared
     * singleton, never its owner. A strong reference from the Activity to a
     * process-scoped object that outlives it would keep a rotated-away Activity
     * alive, which is the leak this whole controller design exists to avoid.
     */
    private var updateControllerRef: WeakReference<UpdateController>? = null

    private val authViewModel: AuthViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AuthViewModel(
                    authRepository = authRepository,
                    // So a pasted token is checked against AniList before the app
                    // navigates to a dashboard that will only report "Session
                    // expired" if it is wrong.
                    aniListRepository = AniListRepositoryImpl(
                        apiService = NetworkClient.createApiService(authRepository),
                        // The same store the dashboards' repository writes. What
                        // this instance does on sign-in and sign-out is *clear*
                        // it, and clearing a different instance would leave the
                        // signed-out person's list and bio on disk for the next
                        // account. See [AniListSnapshots].
                        snapshots = AniListSnapshots.of(applicationContext)
                    ),
                    // The stored session, when the warm read got there first.
                    //
                    // `checkCurrentAuth` answers with this same value one dispatch
                    // later, so seeding only removes a frame - it cannot vouch for a
                    // session the flow would not. `seedAuthState` is what keeps "no
                    // session" and "not read yet" from being confused, and the
                    // property stays `Restoring` if the read has not landed.
                    initialState = seedAuthState(
                        resolved = StartupWarmup.authResolved,
                        token = StartupWarmup.authToken
                    )
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        authRepository = (application as AniSequelApplication).authRepository
        themePreferences = ThemePreferences(applicationContext)
        appLockPreferences = AppLockPreferences(applicationContext)
        interfacePreferences = InterfacePreferences(applicationContext)

        enableEdgeToEdge()

        // Handle OAuth deep link if launched via custom scheme.
        //
        // Deliberately *not* guarded on `savedInstanceState == null`, which is what
        // it used to be: that guard was written to stop a rotation replaying the
        // callback, and it also dropped the callback that matters most. The sign-in
        // round trip leaves the process in the browser long enough for Android to
        // kill it, and the redirect then arrives as a restored launch with a
        // non-null bundle - so the code the reader just earned was ignored and the
        // app went back to the login screen they had already passed.
        //
        // The replay the guard was protecting against is now impossible by
        // construction: [AuthViewModel.handleAuthRedirect] recognises an identical
        // callback URI and ignores it, which also covers `singleTask` re-delivery
        // from Recents. Idempotency belongs with the thing that is idempotent, not
        // with the lifecycle callback that happened to be running.
        handleDeepLinkIntent(intent)

        // The widget's tap, the inbox shortcut and an alert's route.
        //
        // Not guarded on `savedInstanceState` alone any more. Android hands a
        // tap into a killed process to `onCreate` as a *restored* Activity with
        // the new intent, so that guard dropped exactly the taps that matter
        // most - the same failure the OAuth callback above documents, in a
        // second place. The guard existed to stop a rotation replaying the
        // extras, and `NotificationLaunchPayload` keeps that protection by
        // comparing the payload with the one this Activity already handled.
        val launchRoute = intent?.getStringExtra(SystemNotifications.EXTRA_OPEN_ROUTE)
        val launchIds = intent?.getIntArrayExtra(SystemNotifications.EXTRA_NOTIFICATION_IDS)
        val launchWidget =
            intent?.getBooleanExtra(EXTRA_WIDGET_OPEN_ACTIVITY, false) == true
        val launchInbox =
            intent?.getBooleanExtra(SystemNotifications.EXTRA_OPEN_NOTIFICATIONS, false) == true
        if (NotificationLaunchPayload.isUnhandled(
                route = launchRoute,
                ids = launchIds,
                openInbox = launchInbox,
                openProfileActivity = launchWidget,
                handledToken = savedInstanceState?.getString(KEY_LAUNCH_TOKEN)
            )
        ) {
            readNotificationAlertIntent(intent)
            openProfileActivityRequest = launchWidget
            openNotificationsRequest = launchInbox
            handledLaunchToken = NotificationLaunchPayload.token(
                route = launchRoute,
                ids = launchIds,
                openInbox = launchInbox,
                openProfileActivity = launchWidget
            )
        } else {
            // Rotation, or a container restart with no new tap: keep the
            // request that was still waiting and do not replay a handled one.
            pendingNotificationRoute = savedInstanceState?.getString(KEY_ALERT_ROUTE)
            pendingNotificationIds = savedInstanceState?.getIntArray(KEY_ALERT_IDS)
            openProfileActivityRequest = savedInstanceState?.getBoolean(KEY_WIDGET_REQUEST) == true
            openNotificationsRequest = savedInstanceState?.getBoolean(KEY_INBOX_REQUEST) == true
            handledLaunchToken = savedInstanceState?.getString(KEY_LAUNCH_TOKEN)
        }

        setContent {
            // The app-wide rate-limit notice is collected at the composition
            // root, not on a screen. The failure can come from anywhere:
            // AniList is a shared bucket, so a request the dashboard started
            // can be refused while a media sheet is on screen - a screen-owned
            // error surface only covers its own requests, which is how the
            // reader ends up looking at a dead spinner with no explanation.
            //
            // It is a Toast rather than a Scaffold snackbar on purpose. The
            // places a 429 is most likely to land - the comment thread, a
            // title page - are ModalBottomSheets, which are drawn over the
            // host screen: a snackbar would be posted behind the sheet, where
            // the reader is not looking, while a Toast draws over everything.
            //
            // Collecting in the composition is also the visibility guard: no
            // composition means no collector, so a rate limit hit with no
            // context to show a notice in stays silent.
            LaunchedEffect(Unit) {
                RateLimitNotice.events.collect { retryAfterSeconds ->
                    Toast.makeText(
                        this@MainActivity,
                        rateLimitMessage(retryAfterSeconds, System.nanoTime().toString()),
                        // Long rather than short: this is the only place the
                        // reader is told that retrying immediately will fail,
                        // and two seconds is not enough to read the wait.
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            // The other failures and the one write confirmation that have no
            // surface of their own where they happen. Same composition-root
            // reasoning as the rate-limit notice above: a background refresh that
            // comes back on a dead token has no sheet to put "sign in again" on,
            // and a comment that lands after its sheet closed has no inline
            // confirmation left to scroll into — a Toast is the only thing that
            // reaches either. Deduplicated per kind in [SystemNotices], so one
            // outage is one notice rather than one per in-flight request.
            LaunchedEffect(Unit) {
                SystemNotices.events.collect { notice ->
                    Toast.makeText(
                        this@MainActivity,
                        systemNoticeMessage(notice),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            // Collected here rather than inside the theme so the whole tree
            // recomposes when the preference changes. Reading it inside
            // AniSequelTheme would restart only the theme's own subtree, and the
            // settings screen's switch would sit next to a preview that had
            // already repainted.
            //
            // Seeded from the warm read where there is one. The defaults are the
            // fallback for a launch where the read has not landed yet - the same
            // answer this had before, so nothing regresses; where the warm read has
            // landed, the first composed frame already wears the reader's theme
            // instead of flashing the light one and then correcting itself.
            val themeSettings by themePreferences.settings.collectAsStateWithLifecycle(
                initialValue = StartupWarmup.themeSettings ?: ThemeSettings(
                    themeMode = ThemeMode.DEFAULT,
                    useDynamicColor = true
                )
            )

            // Only the density is read at this level, and only because it has to be in
            // scope above the theme. `initial` is the shipped default when the warm
            // read has not answered: a first frame at the panel's own density and a
            // second at 447 would be a visible resize of the whole app on every
            // launch. Seeded where possible, and the gate below now waits for the real
            // answer, so the resize cannot happen at all on a launch that read the
            // file.
            val interfaceSettings by interfacePreferences.settings.collectAsStateWithLifecycle(
                initialValue = StartupWarmup.interfaceSettings
                    ?: InterfacePreferences.InterfaceSettings()
            )

            // A stall is the one failure a `.catch` cannot help with.
            //
            // Both preference reads now survive an `IOException`, but a DataStore
            // read that never completes (a wedged disk, a platform bug, a restore
            // holding the file) simply emits nothing, and this gate waits for an
            // `isLoaded` that is never coming. The screen then shows "Restoring your
            // settings..." forever, which is the one launch failure a reader cannot
            // distinguish from a slow phone. After this long the app opens with the
            // defaults it already seeded; if the lock preference arrives later, the
            // `LaunchedEffect(storedAppLock)` above still arms the gate, so this is
            // a timeout on the splash, not a way around the lock.
            var launchWatchdogElapsed by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(8_000L)
                launchWatchdogElapsed = true
            }

            // Full screen is the app's default presentation - applied by its own
            // helper so this method's branching stays about the app's screens.
            ImmersiveModeEffect(
                window = window,
                isLoaded = themeSettings.isLoaded,
                enabled = themeSettings.immersive,
                onChoice = { immersiveEnabled = it }
            )

            // `null` until the stored choice has been read, which is why the
            // initial value is not `false`: the two are different answers, and
            // treating "not read yet" as "off" is the flash this guards. The warm
            // read shortens "yet" to nothing on most launches.
            val storedAppLock: Boolean? by appLockPreferences.enabled.collectAsStateWithLifecycle(
                initialValue = StartupWarmup.appLockEnabled
            )
            LaunchedEffect(storedAppLock) {
                applyStoredAppLock(storedAppLock)
            }

            AniSequelTheme(
                themeMode = themeSettings.themeMode,
                dynamicColor = themeSettings.useDynamicColor,
                palette = ThemePalette.fromStorage(themeSettings.paletteId),
                // The phone's animation switch wins over the in-app preference:
                // it is an accessibility choice, not a taste. The Motion page
                // still stores the reader's own style for when they turn it back
                // on, so this override is deliberately not written to DataStore.
                motionStyle = if (systemAnimationsEnabled) {
                    themeSettings.motionStyle
                } else {
                    MotionStyle.INSTANT
                },
                trueBlack = themeSettings.trueBlack,
                customColorHex = themeSettings.customColorHex,
                animeThemeActive = themeSettings.animeThemeActive,
                animeThemeColorHex = themeSettings.animeThemeColorHex,
                // Retention's durability, resolved by the preferences because the
                // theme is given a colour rather than the flags: the marker only
                // tints while the feature and the retain switch are both on, so a
                // marker left by a downgrade cannot outrank the reader's palette.
                animeThemeRetainedColorHex = themeSettings.retainedAnimeColorHex,
                // The same precedence as the seed above: a live sheet's accent
                // wins, otherwise the kept one. A live seed with a stale retained
                // accent would paint a hue the artwork on screen does not have.
                animeThemeAccentHex = if (themeSettings.animeThemeActive) {
                    themeSettings.animeThemeAccentHex
                } else {
                    themeSettings.retainedAnimeAccentHex
                },
                animeTintStrength = themeSettings.retainedTint.strength,
                appBackgroundColor = themeSettings.appBackgroundColor,
                fontScale = themeSettings.fontScale,
                displayDpi = interfaceSettings.displayDpi,
                dpiMode = interfaceSettings.dpiMode,
                customFontPath = themeSettings.customFontPath,
                customFontBoldPath = themeSettings.customFontBoldPath,
                systemFont = themeSettings.systemFont,
                titleScrollDpPerSecond = themeSettings.titleScrollDpPerSecond,
                novaBackdropBlur = themeSettings.novaBackdropBlur,
                // The launch gate below holds the UI until this is true, so
                // this only affects the frame where the stored scheme replaces
                // the default: snap that one, then animate every later change.
                animateColors = themeSettings.isLoaded
            ) {
                CompositionLocalProvider(
                    LocalImmersiveMode provides themeSettings.immersive,
                    // The pull-to-refresh figure, beside the immersive flag for
                    // the same reason: both are one stored choice the whole
                    // app reads, and neither belongs to the theme's paint.
                    LocalRefreshAnimationStyle provides themeSettings.refreshAnimationStyle,
                    LocalCustomRefreshGif provides CustomRefreshGifConfig(
                        selection = themeSettings.refreshGifSelection,
                        scale = themeSettings.refreshGifScale
                    )
                ) {
                    // Full-bleed, and the breathing room applied to what is inside
                    // it rather than to the surface itself.
                    //
                    // The insets used to sit on this Surface, which shrank the
                    // painted area as well as the content: with the bars hidden the
                    // band above the page was left to the platform window
                    // background, so full-screen mode opened on an unpainted strip
                    // across the top. The same reason `LoginScreen` paints its
                    // gradient before it consumes the insets.
                    Surface(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .immersiveDisplayInsets(themeSettings.immersive)
                        ) {
                            // Held on the themed background until the stored theme and
                            // lock state are in. This used to return an empty Surface,
                            // which was the right colour but a blank first frame - the
                            // window had nothing to show and the app looked stopped.
                            // The same branded placeholder the session read uses is
                            // drawn instead, so both pre-screen waits look deliberate.
                            if (!launchGateReady(
                                    themeLoaded = themeSettings.isLoaded,
                                    interfaceLoaded = interfaceSettings.isLoaded,
                                    lockLoaded = appLockReady,
                                    watchdogElapsed = launchWatchdogElapsed
                                )
                            ) {
                                RestoringPlaceholder(message = "Restoring your settings\u2026")
                            } else {
                                AppLockGate(
                                    locked = isLocked,
                                    onUnlock = { requestUnlock() }
                                ) {
                                    val updateController = rememberUpdateController()
                                    updateControllerRef = WeakReference(updateController)

                                    // One check per launch, after the first frame.
                                    //
                                    // Keyed on a constant so it runs exactly once rather
                                    // than on every recomposition, and deliberately
                                    // *after* the app is usable: a dialog that blocks the
                                    // first screen while GitHub is slow is a worse
                                    // experience than one that arrives a moment later.
                                    LaunchedEffect(Unit) {
                                        updateController.check()
                                    }

                                    AppNavigation(
                                        authRepository = authRepository,
                                        authViewModel = authViewModel,
                                        themePreferences = themePreferences,
                                        appLockPreferences = appLockPreferences,
                                        openProfileActivityOnLaunch = openProfileActivityRequest,
                                        onProfileActivityOpened = { openProfileActivityRequest = false },
                                        openNotificationsOnLaunch = openNotificationsRequest,
                                        onNotificationsOpened = { openNotificationsRequest = false },
                                        openRouteOnLaunch = pendingNotificationRoute,
                                        notificationIdsToMarkRead = pendingNotificationIds,
                                        onRouteOpened = {
                                            pendingNotificationRoute = null
                                            pendingNotificationIds = null
                                        }
                                    )

                                    // A dialog is its own window, so it would draw *over*
                                    // the lock overlay rather than under it. The check can
                                    // still run while locked; the prompt waits until the
                                    // reader has unlocked.
                                    if (!isLocked) {
                                        UpdatePromptHost(controller = updateController)
                                    }
                                }
                            }
                            // Outside the launch gate on purpose: the notice
                            // answers "what crashed" the moment the app is
                            // back, before any restored-settings wait ends.
                            // The lock gate still covers the app itself — a
                            // dialog is its own window either way.
                            CrashNoticeDialog()
                        }
                    }
                }
            }
        }
    }

    /**
     * Applies the stored app-lock choice once it has been read.
     *
     * The recents thumbnail is captured as the task leaves the foreground,
     * which can be before `onStop` runs, so the secure flag is applied here
     * rather than at the moment the gate appears. Turning the lock off in
     * Settings releases a gate that is already up instead of waiting for the
     * next resume.
     */
    private fun applyStoredAppLock(storedAppLock: Boolean?) {
        val enabled = storedAppLock ?: return
        appLockEnabled = enabled
        applySecureFlag()

        if (!appLockReady) {
            appLockReady = true
            if (enabled && isDeviceSecurelyLocked() && !appLockState.unlockedSinceLaunch) {
                setLocked(true)
            }
        } else if (!enabled) {
            setLocked(false)
        }
    }

    /**
     * The updater's chance to notice that the install permission arrived.
     *
     * From Android 8 an app cannot open the system installer until the user has
     * granted it `REQUEST_INSTALL_PACKAGES` in Settings, which means the first
     * update has to leave the app and come back. That return is an `onResume`,
     * and it is the only place the grant can be observed: nothing in this
     * process is told when the user flips a switch in another app's settings
     * screen. So the updater is handed the resume and re-checks, and if the
     * permission has arrived it opens the installer on the APK it already has
     * rather than making the user press a third button to get what they asked
     * for two presses ago.
     *
     * A no-op unless an update is actually waiting on the permission.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // A transient edge swipe, a dialog dismissal or an OEM's own window pass can
        // re-show the system bars. Focus returning is the documented moment to put
        // the chosen state back, and doing it here rather than on a timer means the
        // bars never linger longer than the system itself showed them.
        if (hasFocus) immersiveEnabled?.let { window.applyImmersiveMode(it) }
    }

    override fun onResume() {
        super.onResume()
        // Bars re-shown by an OEM while the app was backgrounded come back hidden:
        // focus alone is not guaranteed on every device, and this is the documented
        // moment to re-assert a window flag.
        immersiveEnabled?.let { window.applyImmersiveMode(it) }
        updateControllerRef?.get()?.onAppResumed()
        // The platform's animation scale is the one motion setting this app does
        // not own, and it can change while the app is in the background. Reading
        // it here is what lets the theme honour it without a restart.
        systemAnimationsEnabled = ValueAnimator.areAnimatorsEnabled()
    }

    /**
     * Re-arms the lock as the app leaves the foreground.
     *
     * `onStop` rather than `onPause`: a permission dialog or the system
     * credential prompt pauses the Activity without taking it off screen, and
     * locking there would put the gate up over a screen the user is still
     * looking at. `onStop` is the moment the app is no longer visible, which is
     * exactly when the recents snapshot is taken.
     */
    override fun onStop() {
        super.onStop()
        // A configuration change stops the Activity without the app actually
        // leaving the foreground. Re-arming there put the lock over a rotation
        // (and over the new Activity's restored screen) for no privacy gain.
        if (!isChangingConfigurations &&
            appLockEnabled &&
            !biometricPromptVisible &&
            isDeviceSecurelyLocked()
        ) {
            setLocked(true)
        }
    }

    private fun isDeviceSecurelyLocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    /** Shows or clears the lock gate. */
    private fun setLocked(locked: Boolean) {
        _isLocked = locked
        // `unlockedSinceLaunch` is what the recreation path reads. Clearing it
        // when locking also covers the case where the old Activity is stopped
        // for a real background trip and a new one is built before the process
        // dies.
        appLockState.unlockedSinceLaunch = !locked
        applySecureFlag()
    }

    /**
     * Keeps this window out of the recents thumbnail while the lock is on.
     *
     * `FLAG_SECURE` is tied to the *preference*, not to the gate being visible:
     * the system snapshots the task as it leaves the foreground, and a flag
     * added in `onStop` can arrive after that snapshot. With the lock enabled
     * the thumbnail is permanently blank, which also means the reader cannot
     * screenshot their own list - an exchange a privacy lock is expected to
     * make, and the flag is removed the moment the lock is turned off.
     */
    private fun applySecureFlag() {
        if (isLocked || appLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    /**
     * Asks the platform for a biometric or device-credential confirmation.
     *
     * The platform prompt is used rather than `androidx.biometric`: the app's
     * floor is API 31, where `setAllowedAuthenticators` and
     * `DEVICE_CREDENTIAL` are both available, so the support library would add
     * a dependency to reproduce an API that is already present.
     *
     * `BIOMETRIC_WEAK` rather than `BIOMETRIC_STRONG`: a face unlock that the
     * platform rates weak is still the lock the owner chose, and refusing it
     * would make the feature unavailable on devices that only have one. A PIN or
     * pattern is accepted too, through `DEVICE_CREDENTIAL`.
     *
     * No secure lock means no gate: [onStop] never locks in that case, and this
     * method fails open if it is somehow reached anyway. Locking someone out of
     * their own list because their phone has no PIN would be worse than the
     * privacy the lock is for.
     */
    private fun requestUnlock() {
        if (!isDeviceSecurelyLocked()) {
            setLocked(false)
            return
        }
        if (biometricPromptVisible) return
        biometricPromptVisible = true

        val prompt = BiometricPrompt.Builder(this)
            .setTitle("Unlock AniSequel")
            .setSubtitle("Confirm it's you to see your list")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        try {
            prompt.authenticate(
                CancellationSignal(),
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(
                        result: BiometricPrompt.AuthenticationResult
                    ) {
                        biometricPromptVisible = false
                        setLocked(false)
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        // Cancelled, or the credential was wrong too many times. The
                        // gate stays up; the reader can try again or leave.
                        biometricPromptVisible = false
                    }

                    override fun onAuthenticationFailed() {
                        // One bad fingerprint. The prompt stays up on purpose.
                    }
                }
            )
        } catch (e: Exception) {
            // A prompt that cannot be shown (no enrolled credential, an OEM that
            // rejects the authenticator combination, a window that is already
            // gone) must not latch `biometricPromptVisible`: that made the Unlock
            // button silently do nothing until the Activity was recreated.
            biometricPromptVisible = false
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // The route is cleared once AppNavigation has navigated, so this can
        // only save a request that is still pending. The launch token is saved
        // even when nothing is pending: that is what tells the next `onCreate`
        // that the intent it is holding was already consumed.
        pendingNotificationRoute?.let { outState.putString(KEY_ALERT_ROUTE, it) }
        pendingNotificationIds?.let { outState.putIntArray(KEY_ALERT_IDS, it) }
        handledLaunchToken?.let { outState.putString(KEY_LAUNCH_TOKEN, it) }
        if (openProfileActivityRequest) outState.putBoolean(KEY_WIDGET_REQUEST, true)
        if (openNotificationsRequest) outState.putBoolean(KEY_INBOX_REQUEST, true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)

        // A second tap on the widget while the app is already open. MainActivity
        // is `singleTask`, so this is the only path that tap can take - it never
        // reaches `onCreate`. Assign rather than latch true: a newly delivered
        // intent replaces any earlier pending launch request, so a widget/test
        // tap cannot leave a previous alert route waiting to navigate later.
        openProfileActivityRequest = intent.getBooleanExtra(EXTRA_WIDGET_OPEN_ACTIVITY, false)
        openNotificationsRequest = intent.getBooleanExtra(SystemNotifications.EXTRA_OPEN_NOTIFICATIONS, false)
        // A second alert tap while the app is already open. `singleTask` means
        // this is the only path it can take - it never reaches `onCreate`.
        // Always consumed: this callback only runs for a newly delivered
        // intent, so there is no rotation to guard against here.
        readNotificationAlertIntent(intent)
        handledLaunchToken = NotificationLaunchPayload.token(
            route = intent.getStringExtra(SystemNotifications.EXTRA_OPEN_ROUTE),
            ids = intent.getIntArrayExtra(SystemNotifications.EXTRA_NOTIFICATION_IDS),
            openInbox = intent.getBooleanExtra(SystemNotifications.EXTRA_OPEN_NOTIFICATIONS, false),
            openProfileActivity = intent.getBooleanExtra(EXTRA_WIDGET_OPEN_ACTIVITY, false)
        )
    }

    private fun readNotificationAlertIntent(intent: Intent?) {
        val route = intent?.getStringExtra(SystemNotifications.EXTRA_OPEN_ROUTE)
            ?.takeIf { it.isNotBlank() }
        // A new intent without a route must clear the pending destination too.
        pendingNotificationRoute = route
        pendingNotificationIds =
            route?.let { intent?.getIntArrayExtra(SystemNotifications.EXTRA_NOTIFICATION_IDS) }
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        when {
            uri.scheme == "anisequel" && uri.host == "oauth" -> authViewModel.handleAuthRedirect(uri)
        }
    }
}

/** The reader-facing copy for one app-wide system notice. */
private fun systemNoticeMessage(notice: SystemNotices.Notice): String = when (notice) {
    SystemNotices.Notice.SessionExpired ->
        "Your AniList session expired. Sign in again to sync your list."
    SystemNotices.Notice.ServerDown ->
        "AniList's servers are down right now. Nothing on this device is broken."
    SystemNotices.Notice.Offline ->
        "No connection. Reconnect and it will load."
    SystemNotices.Notice.CommentPosted ->
        "Comment posted."
}

/**
 * The wording for an app-wide rate-limit notice.
 *
 * Uses the server's wait when there is one: the old copy always said "give it a
 * minute" and then appended "(about 5s)" when `Retry-After` was short, so the
 * one actionable number in the message contradicted the sentence around it.
 * Extracted from `onCreate` so that composable's collector stays a one-line
 * hand-off rather than another branch in an already busy Activity method.
 */
internal fun rateLimitMessage(retryAfterSeconds: Int?, seed: String = "rate-limit"): String {
    val wait = when {
        retryAfterSeconds == null ->
            "AniList has put us on cooldown. It will retry automatically when allowed."
        retryAfterSeconds <= 1 ->
            "AniList's cooldown is almost over. Retrying shortly."
        else ->
            "AniList asked us to wait about ${retryAfterSeconds} seconds. It will retry automatically."
    }
    val quip = AniListErrorKind.RATE_LIMITED.friendlyCopy().quipFor(seed)
    return "$wait\n$quip"
}

/**
 * Whether the launch screen may step aside.
 *
 * `watchdogElapsed` wins over every read because it exists for the day one of them
 * never answers at all. Extracted so the rule is a fact a test can pin rather than
 * a chain of `&&`s buried in a composition. The lock is not skipped: its own
 * collector calls `setLocked(true)` when a late `true` arrives.
 *
 * `interfaceLoaded` is part of the gate for one specific reason: `displayDpi` is
 * applied to the whole app *above* the theme, so composing with the default and
 * then receiving the stored value re-lays-out every screen one frame in. That is a
 * visible resize of the app on launch - not a colour arriving late - and the only
 * place it can be avoided is here, before the first frame is drawn.
 */
internal fun launchGateReady(
    themeLoaded: Boolean,
    interfaceLoaded: Boolean,
    lockLoaded: Boolean,
    watchdogElapsed: Boolean
): Boolean = watchdogElapsed || (themeLoaded && interfaceLoaded && lockLoaded)

/**
 * Only the fact that this Activity has already been unlocked, and only across a
 * configuration change; see [MainActivity.appLockState].
 */
internal class AppLockStateViewModel : ViewModel() {
    var unlockedSinceLaunch: Boolean = false
}

/**
 * Applies the full-screen choice once it is known.
 *
 * Guarded on `isLoaded` because the seeded settings cannot tell "the reader chose
 * windowed" from "nothing has been read yet"; hiding on the seed would re-hide the
 * bars for someone who turned them back on. Extracted from `onCreate` because the
 * choice is a window flag rather than a screen - the composition root does not need
 * one more branch.
 */
@Composable
private fun ImmersiveModeEffect(
    window: Window,
    isLoaded: Boolean,
    enabled: Boolean,
    onChoice: (Boolean) -> Unit
) {
    LaunchedEffect(isLoaded, enabled) {
        if (!isLoaded) return@LaunchedEffect
        onChoice(enabled)
        window.applyImmersiveMode(enabled)
    }
}
