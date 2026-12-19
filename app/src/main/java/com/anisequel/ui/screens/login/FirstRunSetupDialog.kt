package com.anisequel.ui.screens.login

import android.util.Log
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anisequel.data.backup.AppBackupManager
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.data.repository.JokePreferences
import com.anisequel.data.repository.MainTabPreferences
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.OnboardingPreferences
import com.anisequel.data.repository.RefreshInterval
import com.anisequel.data.repository.RefreshIntervalPreferences
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.domain.card.CardDesign
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.jokes.JokeFrequency
import com.anisequel.domain.ui.DpiMode
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.domain.ui.PosterSource
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.viewmodel.AuthUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Keeps the state-read gate out of the app navigation host. */
@Composable
fun FirstRunSetupHost(
    completed: Boolean,
    authState: AuthUiState,
    onboardingPreferences: OnboardingPreferences,
    interfacePreferences: InterfacePreferences,
    themePreferences: ThemePreferences,
    jokePreferences: JokePreferences,
    mainTabPreferences: MainTabPreferences,
    refreshIntervalPreferences: RefreshIntervalPreferences
) {
    if (!shouldShowFirstRunSetup(completed, authState)) return
    // The draft seeds from what is actually stored, read once with first()
    // rather than collected: collecting with a defaults initialValue raced
    // rememberSaveable, which captures its initial value on the first
    // composition - before the flows emit - so the walk would open on the
    // defaults and Finish would overwrite real choices with them. Until the
    // reads answer the host draws nothing; these stores were warmed at
    // process start, so this is a frame or two, and drawing the wizard at
    // the wrong values is worse than drawing it a beat late.
    var seed by remember { mutableStateOf<SetupSeed?>(null) }
    LaunchedEffect(Unit) {
        seed = coroutineScope {
            val theme = async { themePreferences.settings.first() }
            val inter = async { interfacePreferences.settings.first() }
            val cardStyle = async { interfacePreferences.cardStyle.first() }
            val jokes = async { jokePreferences.settings.first() }
            val interval = async { refreshIntervalPreferences.interval.first() }
            val searchTab = async { mainTabPreferences.searchTab.first() }
            val tierTab = async { mainTabPreferences.tierListTab.first() }
            val searchAnime = async { mainTabPreferences.searchAnimeEnabled.first() }
            val searchManga = async { mainTabPreferences.searchMangaEnabled.first() }
            val bell = async { mainTabPreferences.notificationsTopBar.first() }
            val themeSettings = theme.await()
            val interfaceSettings = inter.await()
            val jokeSettings = jokes.await()
            SetupSeed(
                displayDpi = interfaceSettings.displayDpi,
                posterSource = interfaceSettings.posterSource,
                themeMode = themeSettings.themeMode,
                useDynamicColor = themeSettings.useDynamicColor,
                fontScale = themeSettings.fontScale,
                previewTheme = SetupPreviewTheme(
                    paletteId = themeSettings.paletteId,
                    trueBlack = themeSettings.trueBlack,
                    systemFontStorage = themeSettings.systemFont.storageValue,
                    customFontPath = themeSettings.customFontPath,
                    customFontBoldPath = themeSettings.customFontBoldPath
                ),
                // The page's one switch is "keep a title's colour", which is
                // the feature enabled AND retaining; retain alone with the
                // feature off keeps nothing, so seeding from it would show a
                // tinted preview for a state the app never draws.
                retainAnimeColor = themeSettings.animeThemeEnabled &&
                    themeSettings.animeThemeRetainColor,
                motion = themeSettings.motionStyle,
                jokesEnabled = jokeSettings.enabled,
                jokeFrequency = jokeSettings.frequency,
                refreshInterval = interval.await(),
                searchTab = searchTab.await(),
                tierListTab = tierTab.await(),
                searchAnime = searchAnime.await(),
                searchManga = searchManga.await(),
                notificationsTopBar = bell.await(),
                cardStyle = cardStyle.await(),
                cardDesign = interfaceSettings.cardDesign,
                libraryView = interfaceSettings.libraryView
            )
        }
    }
    val resolvedSeed = seed ?: run {
        // Same page colour as the walk's own surface, so the beat before the
        // seed lands is a blank page rather than the window's default.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
        return
    }
    FirstRunSetupDialog(
        seed = resolvedSeed,
        onboardingPreferences = onboardingPreferences,
        interfacePreferences = interfacePreferences,
        themePreferences = themePreferences,
        jokePreferences = jokePreferences,
        mainTabPreferences = mainTabPreferences,
        refreshIntervalPreferences = refreshIntervalPreferences
    )
}

/**
 * Pure gate for the first-run walk.
 *
 * It waits for the stored session to be read, and it stays off the login screen:
 * the setup is something a signed-in reader configures for their app, so it opens
 * after AniList auth completes rather than before the reader has an account to
 * land in. A demo or unauthenticated session does not count as "logged in".
 */
internal fun shouldShowFirstRunSetup(completed: Boolean, authState: AuthUiState): Boolean =
    !completed && authState is AuthUiState.Authenticated

/**
 * What the stores held when the walk opened: the draft's starting values.
 *
 * Seeding from the stores rather than from literals is the fix for Finish
 * and Skip disagreeing - the draft used to hardcode the search tab on and
 * the anime-colour feature on, so finishing setup changed two settings the
 * reader never touched while skipping changed none. It is also what makes
 * an interrupted save recoverable: the writes are sequential across four
 * stores (see the save path), so a kill part-way through leaves earlier
 * choices written; re-opening on the stored values resumes coherently
 * instead of presenting defaults as if they were the reader's choices.
 */
internal data class SetupSeed(
    val displayDpi: Int,
    val posterSource: PosterSource,
    val themeMode: ThemeMode,
    val useDynamicColor: Boolean,
    val fontScale: Float,
    val previewTheme: SetupPreviewTheme,
    val retainAnimeColor: Boolean,
    val motion: MotionStyle,
    val jokesEnabled: Boolean,
    val jokeFrequency: JokeFrequency,
    val refreshInterval: RefreshInterval,
    val searchTab: Boolean,
    val tierListTab: Boolean,
    val searchAnime: Boolean,
    val searchManga: Boolean,
    val notificationsTopBar: Boolean,
    val cardStyle: MediaCardStyle,
    val cardDesign: CardDesign,
    val libraryView: LibraryViewMode
)

/**
 * One page of the setup, as the header and footer read it.
 *
 * The icon is the page's own identity rather than a decorative repeat of the card
 * below: each step asks about a different part of the app, and the same glyph the
 * Settings section wears is the fastest way to say which part.
 */
internal data class SetupStep(
    val label: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

internal val SETUP_STEPS = listOf(
    SetupStep(
        label = "Welcome",
        title = "Make AniSequel yours",
        subtitle = "A few quick choices, then your list is ready. Every preview is the " +
            "real Settings component, and every choice can be changed later.",
        icon = AppVectorIcons.AnimeSparkle
    ),
    SetupStep(
        label = "Size",
        title = "Set the app size",
        subtitle = "The sample text is drawn at the size you pick. You can fine-tune it " +
            "later in Settings > Type & display.",
        icon = AppVectorIcons.Tune
    ),
    SetupStep(
        label = "Posters",
        title = "Choose your poster art",
        subtitle = "The card preview reloads with the source you pick: AniList covers, or " +
            "BetterPosters art when it is available for a title.",
        icon = AppVectorIcons.SectionAppearance
    ),
    SetupStep(
        label = "Theme",
        title = "Pick a light",
        subtitle = "The theme card repaints as you choose. Follow the system, or keep the " +
            "app light or dark whatever the phone does.",
        icon = AppVectorIcons.ThemeDark
    ),
    SetupStep(
        label = "Colours",
        title = "Keep a title's colour",
        subtitle = "See an example cover colour tint the app, and keep that colour when " +
            "you leave a title's page.",
        icon = AppVectorIcons.SectionAppearance
    ),
    SetupStep(
        label = "Motion",
        title = "Set the feel",
        subtitle = "Tap the sample to replay it. How pages arrive and controls respond; " +
            "Chill keeps the spring, Instant removes it.",
        icon = AppVectorIcons.SectionMotion
    ),
    SetupStep(
        label = "Jokes",
        title = "Ani-chan's one-liners",
        subtitle = "The pill below is the real toast. An occasional line on the way " +
            "through; off is a perfectly good answer.",
        icon = AppVectorIcons.Star
    ),
    SetupStep(
        label = "Refresh",
        title = "Keep your list current",
        subtitle = "How often the app asks AniList for a fresh copy of your list. " +
            "You can change this later in Settings.",
        icon = AppVectorIcons.Refresh
    ),
    SetupStep(
        label = "Shortcuts",
        title = "Set up your bars",
        subtitle = "The phone below follows your switches for the bottom bar and top-bar " +
            "shortcuts. Search is on out of the box; turn anything off you do not need.",
        icon = AppVectorIcons.Search
    ),
    SetupStep(
        label = "Backup",
        title = "Keep your setup safe",
        subtitle = "Save the parts of AniSequel you want to keep, or restore a backup " +
            "you made before. You can do this again from Settings > Device Manager.",
        icon = AppVectorIcons.Restore
    )
)

/**
 * First-run setup, as a full-screen walk rather than one long dialog.
 *
 * ## Why it is not one scroll any more
 *
 * The old setup was an `AlertDialog` with five `SectionCard`s stacked in a
 * `verticalScroll`: on a phone that was a wall of switches where the first thing a
 * new reader saw was the fourth thing they were being asked. It also had one
 * "Save choices" button for everything, so a choice made on the first card could
 * only be undone by backing out of the whole thing.
 *
 * A step is one question. Back returns to the previous one, Skip leaves the rest
 * at their stored values, and the final page says Finish. The draft lives here
 * until Finish. The writes themselves are sequential across four DataStores -
 * there is no cross-store transaction to be had - so the completion flag is
 * written last and the walk seeds from the stores: a kill part-way through the
 * batch reopens on whatever did land, which is coherent, instead of on
 * defaults that would overwrite it.
 *
 * ## Why a dialog and not a route
 *
 * The host draws this instead of the app's graph once auth resolves and the
 * stored first-run answer is false, before there is a destination to be on. The
 * graph used to compose underneath the dialog, which started the dashboard and
 * its list request behind an opaque screen on the reader's first frames; the
 * wizard needs none of it. A route would have to be entered and left by the
 * navigation graph, and the "leave" is what tells the app the setup is done - a
 * back press that pops a route silently would count as a finish. The dialog has
 * no back-stack entry, so Back means "previous step" and nothing is completed
 * until Finish or Skip is pressed.
 */
@Composable
internal fun FirstRunSetupDialog(
    seed: SetupSeed,
    onboardingPreferences: OnboardingPreferences,
    interfacePreferences: InterfacePreferences,
    themePreferences: ThemePreferences,
    jokePreferences: JokePreferences,
    mainTabPreferences: MainTabPreferences,
    refreshIntervalPreferences: RefreshIntervalPreferences
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Shared with the Back button's own interaction source so the press spring
    // reads the platform's press state rather than a second pointer loop, and the
    // same spring the primary button beside it uses.
    val backSource = remember { MutableInteractionSource() }
    // Seeded from the stores (see SetupSeed): on a fresh install every seed IS
    // the store's own default, so first-run behaviour is unchanged, and on a
    // re-shown walk the draft starts from the reader's real choices.
    var displayDpi by rememberSaveable(seed.displayDpi) { mutableIntStateOf(seed.displayDpi) }
    var posterSource by rememberSaveable(seed.posterSource) {
        mutableStateOf(seed.posterSource.storageValue)
    }
    var theme by rememberSaveable(seed.themeMode) { mutableStateOf(seed.themeMode.storageValue) }
    var useDynamicColor by rememberSaveable(seed.useDynamicColor) {
        mutableStateOf(seed.useDynamicColor)
    }
    var fontScale by rememberSaveable(seed.fontScale) { mutableFloatStateOf(seed.fontScale) }
    var retainAnimeColor by rememberSaveable(seed.retainAnimeColor) {
        mutableStateOf(seed.retainAnimeColor)
    }
    var motion by rememberSaveable(seed.motion) { mutableStateOf(seed.motion.storageValue) }
    var jokesEnabled by rememberSaveable(seed.jokesEnabled) { mutableStateOf(seed.jokesEnabled) }
    var jokeFrequency by rememberSaveable(seed.jokeFrequency) {
        mutableStateOf(seed.jokeFrequency.storageValue)
    }
    var refreshInterval by rememberSaveable(seed.refreshInterval) {
        mutableStateOf(seed.refreshInterval.storageValue)
    }
    // The page's switches mean "tab and its shortcut together" (see the save
    // path), so they seed from the tab half - the half that decides whether
    // the page exists in the bar at all.
    var searchShortcut by rememberSaveable(seed.searchTab) { mutableStateOf(seed.searchTab) }
    var tiersShortcut by rememberSaveable(seed.tierListTab) { mutableStateOf(seed.tierListTab) }
    var searchAnime by rememberSaveable(seed.searchAnime) { mutableStateOf(seed.searchAnime) }
    var searchManga by rememberSaveable(seed.searchManga) { mutableStateOf(seed.searchManga) }
    var notificationsTopBar by rememberSaveable(seed.notificationsTopBar) {
        mutableStateOf(seed.notificationsTopBar)
    }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    // Guard against double taps on Skip/Finish writing the batch twice or racing
    // the completion flag while the dialog is still on screen. Deliberately not
    // saveable: a rotation mid-write cancels the scope's work, and a restored
    // true would leave the buttons dead with nothing running.
    var finishing by remember { mutableStateOf(false) }
    // Why the last save failed, said where the button is. Without it a failed
    // write left finishing reset with no visible reason - the tap looked dead.
    var saveError by remember { mutableStateOf<String?>(null) }

    // Skip: closes the walk writing nothing but completion, leaving every
    // stored choice exactly as the seed found it.
    val finishWithoutSaving: () -> Unit = finish@{
        if (finishing) return@finish
        finishing = true
        saveError = null
        scope.launch {
            try {
                onboardingPreferences.setCompleted(true)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Log.w("FirstRunSetup", "Completing setup without saving failed", error)
                finishing = false
                saveError = "Couldn't save that. Tap Skip again."
            }
        }
    }

    val saveChoices: () -> Unit = save@{
        if (finishing) return@save
        finishing = true
        saveError = null
        scope.launch {
            try {
                // The size chosen here is a number, so it only takes effect in Manual.
                // Automatic stays available in Settings > Display size as an advanced
                // choice for readers on tablets and foldables.
                interfacePreferences.setDpiMode(DpiMode.MANUAL)
                interfacePreferences.setDisplayDpi(displayDpi)
                interfacePreferences.setPosterSource(PosterSource.fromStorage(posterSource))
                themePreferences.setThemeMode(ThemeMode.fromStorage(theme))
                themePreferences.setUseDynamicColor(useDynamicColor)
                themePreferences.setFontScale(fontScale)
                // Retention is the whole choice here: enabling it also gives a title
                // permission to recolour the app, so the switch means what it says.
                themePreferences.setAnimeThemeEnabled(retainAnimeColor)
                themePreferences.setAnimeThemeRetainColor(retainAnimeColor)
                themePreferences.setMotionStyle(MotionStyle.fromStorage(motion))
                jokePreferences.setEnabled(jokesEnabled)
                jokePreferences.setFrequency(JokeFrequency.fromStorage(jokeFrequency))
                refreshIntervalPreferences.setInterval(
                    RefreshInterval.fromStorage(refreshInterval)
                )
                // The setup asks one question per page ("add this page to the bar"),
                // and the preference layer now keeps the tab and the top-bar shortcut
                // independent. Write both here so the wizard still means what its
                // switches say; Settings is where the two are separated.
                mainTabPreferences.setSearchTab(searchShortcut)
                mainTabPreferences.setSearchTopBar(searchShortcut)
                mainTabPreferences.setSearchAnimeEnabled(searchAnime)
                mainTabPreferences.setSearchMangaEnabled(searchManga)
                mainTabPreferences.setTierListTab(tiersShortcut)
                mainTabPreferences.setTierTopBar(tiersShortcut)
                mainTabPreferences.setNotificationsTopBar(notificationsTopBar)
                // Last, always: everything above is a choice the reader can
                // redo, this flag is the one that closes the walk. A failure
                // before it leaves the walk open on the seeded values.
                onboardingPreferences.setCompleted(true)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                // Writes before the failure point did land (the stores are
                // sequential, not transactional); the walk stays open with the
                // draft intact, and a retry rewrites the same values.
                Log.w("FirstRunSetup", "Saving setup choices failed", error)
                finishing = false
                saveError = "Couldn't save your setup. Tap Save setup again."
            }
        }
    }

    val isLast = stepIndex == SETUP_STEPS.lastIndex
    // One value for the page's choice controls. The page is a separate composable
    // so the ten-way "which question is this" branch is not counted as part of
    // the wizard's own control flow, and the draft keeps its parameter list down
    // to the one object those controls read.
    val draft = SetupDraft(
        displayDpi = displayDpi,
        posterSource = posterSource,
        theme = theme,
        useDynamicColor = useDynamicColor,
        fontScale = fontScale,
        retainAnimeColor = retainAnimeColor,
        motion = motion,
        jokesEnabled = jokesEnabled,
        jokeFrequency = jokeFrequency,
        refreshInterval = refreshInterval,
        searchShortcut = searchShortcut,
        tiersShortcut = tiersShortcut,
        searchAnimeEnabled = searchAnime,
        searchMangaEnabled = searchManga,
        notificationsTopBar = notificationsTopBar,
        previewTheme = seed.previewTheme,
        cardStyle = seed.cardStyle,
        cardDesign = seed.cardDesign,
        libraryView = seed.libraryView
    )
    val onDraftChange: (SetupDraft) -> Unit = { updated ->
        displayDpi = updated.displayDpi
        posterSource = updated.posterSource
        theme = updated.theme
        useDynamicColor = updated.useDynamicColor
        fontScale = updated.fontScale
        retainAnimeColor = updated.retainAnimeColor
        motion = updated.motion
        jokesEnabled = updated.jokesEnabled
        jokeFrequency = updated.jokeFrequency
        refreshInterval = updated.refreshInterval
        searchShortcut = updated.searchShortcut
        tiersShortcut = updated.tiersShortcut
        searchAnime = updated.searchAnimeEnabled
        searchManga = updated.searchMangaEnabled
        notificationsTopBar = updated.notificationsTopBar
    }

    Dialog(
        // Back is the previous page, not a dismissal. At the welcome page
        // there is none, and it must not complete the walk: a stray system
        // back used to mark setup done having asked nothing, with the draft
        // silently dropped. The setup is not "closed" until Finish or Skip.
        onDismissRequest = {
            if (stepIndex > 0) stepIndex -= 1
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        DialogImmersiveEffect()
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("first_run_setup"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // One union inset instead of status+navigation bars: it is
                    // the max of the system bars and the keyboard, so the
                    // footer rides above the IME instead of hiding under it
                    // (the backup page's controls need the keyboard), and the
                    // two paddings cannot double-count the navigation bar when
                    // the keyboard is up.
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                SetupHeader(onSkip = finishWithoutSaving, enabled = !finishing)

                SetupProgressBar(step = stepIndex)

                SetupPage(
                    stepIndex = stepIndex,
                    draft = draft,
                    onDraftChange = onDraftChange,
                    onBackupRestored = {
                        // Same guard as Save: a restore racing a save would
                        // restart the process between its writes.
                        if (!finishing) {
                            finishing = true
                            scope.launch {
                                // The restored archive deliberately excludes the
                                // onboarding store, so completion is written here
                                // before the restart; if even that fails, the
                                // walk simply reopens on the restored values.
                                runCatching { onboardingPreferences.setCompleted(true) }
                                AppBackupManager.restart(context)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                saveError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp)
                            .testTag("onboarding_save_error")
                    )
                }

                SetupFooter(
                    isFirst = stepIndex == 0,
                    isLast = isLast,
                    saving = finishing,
                    backSource = backSource,
                    onBack = { stepIndex -= 1 },
                    onContinue = { if (isLast) saveChoices() else stepIndex += 1 }
                )
            }
        }
    }
}
