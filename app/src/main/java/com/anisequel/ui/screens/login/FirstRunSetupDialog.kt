package com.anisequel.ui.screens.login

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.anisequel.domain.jokes.JokeFrequency
import com.anisequel.domain.ui.AppLayout
import com.anisequel.domain.ui.DisplayDpi
import com.anisequel.domain.ui.DpiMode
import com.anisequel.domain.ui.PosterSource
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.theme.DialogImmersiveEffect
import com.anisequel.ui.viewmodel.AuthUiState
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
    FirstRunSetupDialog(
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
        label = "Interface",
        title = "Choose a home",
        subtitle = "Tap a layout. It is the same live preview, with the same sample " +
            "posters, that Settings draws.",
        icon = AppVectorIcons.ViewGrid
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
        title = "The two extra pages",
        subtitle = "The bar below adds the catalogue search and tier lists as you switch " +
            "them on, or keeps it to Home, Library and Profile.",
        icon = AppVectorIcons.Search
    ),
    SetupStep(
        label = "Backup",
        title = "Keep your setup safe",
        subtitle = "Save the parts of AniSequel you want to keep, or restore a backup " +
            "you made before. You can do this again from Device management.",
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
 * at their defaults, and the final page says Finish. The draft lives here until
 * Finish because the DataStore writes are one batch: a half-configured setup left
 * behind by a killed process would be a worse first launch than either extreme.
 *
 * ## Why a dialog and not a route
 *
 * The host draws this above the app's graph while auth is still resolving, before
 * there is a destination to be on. A route would have to be entered and left by
 * the navigation graph, and the "leave" is what tells the app the setup is done -
 * a back press that pops a route silently would count as a finish. The dialog has
 * no back-stack entry, so Back means "previous step" and nothing is completed
 * until Finish or Skip is pressed.
 */
@Composable
fun FirstRunSetupDialog(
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
    // Nova + system theme + normal jokes is the recommended first-run path: it
    // shows the app's current strengths without hiding any existing data, while
    // every choice remains editable in Settings.
    var layout by rememberSaveable { mutableStateOf(AppLayout.NOVA.storageValue) }
    var displayDpi by rememberSaveable { mutableIntStateOf(DisplayDpi.DEFAULT_DPI) }
    var posterSource by rememberSaveable { mutableStateOf(PosterSource.DEFAULT.storageValue) }
    var theme by rememberSaveable { mutableStateOf(ThemeMode.SYSTEM.storageValue) }
    var retainAnimeColor by rememberSaveable { mutableStateOf(true) }
    var motion by rememberSaveable { mutableStateOf(MotionStyle.DEFAULT.storageValue) }
    var jokesEnabled by rememberSaveable { mutableStateOf(true) }
    var jokeFrequency by rememberSaveable { mutableStateOf(JokeFrequency.NORMAL.storageValue) }
    var refreshInterval by rememberSaveable {
        mutableStateOf(RefreshInterval.DEFAULT.storageValue)
    }
    var searchShortcut by rememberSaveable { mutableStateOf(true) }
    var tiersShortcut by rememberSaveable { mutableStateOf(false) }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    // Guard against double taps on Skip/Finish writing the batch twice or racing
    // the completion flag while the dialog is still on screen.
    var finishing by remember { mutableStateOf(false) }

    val finishWithDefaults: () -> Unit = finish@{
        if (finishing) return@finish
        finishing = true
        scope.launch { onboardingPreferences.setCompleted(true) }
    }

    val saveChoices: () -> Unit = save@{
        if (finishing) return@save
        finishing = true
        scope.launch {
            interfacePreferences.setLayout(AppLayout.fromStorage(layout))
            // The size chosen here is a number, so it only takes effect in Manual.
            // Automatic stays available in Settings > Display size as an advanced
            // choice for readers on tablets and foldables.
            interfacePreferences.setDpiMode(DpiMode.MANUAL)
            interfacePreferences.setDisplayDpi(displayDpi)
            interfacePreferences.setPosterSource(PosterSource.fromStorage(posterSource))
            themePreferences.setThemeMode(ThemeMode.fromStorage(theme))
            // Retention is the whole choice here: enabling it also gives a title
            // permission to recolour the app, so the switch means what it says.
            themePreferences.setAnimeThemeEnabled(retainAnimeColor)
            themePreferences.setAnimeThemeRetainColor(retainAnimeColor)
            themePreferences.setMotionStyle(MotionStyle.fromStorage(motion))
            jokePreferences.setEnabled(jokesEnabled)
            jokePreferences.setFrequency(JokeFrequency.fromStorage(jokeFrequency))
            refreshIntervalPreferences.setInterval(RefreshInterval.fromStorage(refreshInterval))
            // The setup asks one question per page ("add this page to the bar"),
            // and the preference layer now keeps the tab and the top-bar shortcut
            // independent. Write both here so the wizard still means what its
            // switches say; Settings is where the two are separated.
            mainTabPreferences.setSearchTab(searchShortcut)
            mainTabPreferences.setSearchTopBar(searchShortcut)
            mainTabPreferences.setTierListTab(tiersShortcut)
            mainTabPreferences.setTierTopBar(tiersShortcut)
            onboardingPreferences.setCompleted(true)
        }
    }

    val isLast = stepIndex == SETUP_STEPS.lastIndex
    // One value for the page's choice controls. The page is a separate composable
    // so the eleven-way "which question is this" branch is not counted as part of
    // the wizard's own control flow, and the draft keeps its parameter list down
    // to the one object those controls read.
    val draft = SetupDraft(
        layout = layout,
        displayDpi = displayDpi,
        posterSource = posterSource,
        theme = theme,
        retainAnimeColor = retainAnimeColor,
        motion = motion,
        jokesEnabled = jokesEnabled,
        jokeFrequency = jokeFrequency,
        refreshInterval = refreshInterval,
        searchShortcut = searchShortcut,
        tiersShortcut = tiersShortcut
    )
    val onDraftChange: (SetupDraft) -> Unit = { updated ->
        layout = updated.layout
        displayDpi = updated.displayDpi
        posterSource = updated.posterSource
        theme = updated.theme
        retainAnimeColor = updated.retainAnimeColor
        motion = updated.motion
        jokesEnabled = updated.jokesEnabled
        jokeFrequency = updated.jokeFrequency
        refreshInterval = updated.refreshInterval
        searchShortcut = updated.searchShortcut
        tiersShortcut = updated.tiersShortcut
    }

    Dialog(
        // Back is the previous page, not a dismissal. The setup is not "closed"
        // until Finish or Skip says so.
        onDismissRequest = {
            if (stepIndex > 0) stepIndex -= 1 else finishWithDefaults()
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
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                SetupHeader(onSkip = finishWithDefaults)

                SetupProgressBar(step = stepIndex)

                SetupPage(
                    stepIndex = stepIndex,
                    draft = draft,
                    onDraftChange = onDraftChange,
                    onBackupRestored = {
                        scope.launch {
                            onboardingPreferences.setCompleted(true)
                            AppBackupManager.restart(context)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                SetupFooter(
                    isFirst = stepIndex == 0,
                    isLast = isLast,
                    backSource = backSource,
                    onBack = { stepIndex -= 1 },
                    onContinue = { if (isLast) saveChoices() else stepIndex += 1 }
                )
            }
        }
    }
}
