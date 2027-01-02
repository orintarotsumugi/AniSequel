@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.anisequel.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.network.ApiReachability
import com.anisequel.data.network.friendlyCopy
import com.anisequel.ui.components.ApiStatusCard
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.HeartRepairScene
import com.anisequel.ui.components.HeartbreakScene
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.theme.AniSequelTheme
import com.anisequel.ui.viewmodel.ApiStatusProbeState
import com.anisequel.ui.viewmodel.ApiStatusUi
import kotlinx.coroutines.delay

/**
 * The Settings-side reachability check, with the same heart as the error screen.
 *
 * ## Why a sheet rather than a row that silently updates
 *
 * The check is a request and, when it fails, a *moment*: the heart breaks, the
 * status explains itself, and there are exactly two honest things to do - try
 * again or go outside. Hiding that behind a row whose text quietly changes would
 * waste the one place the app explains an outage that no other screen is showing
 * yet. It was a fixed centered dialog first; the drawer gives the verdict the
 * width its status strip needs, keeps the actions pinned clear of the navigation
 * bar, and matches every other transient surface in the app. The public name
 * stays [ConnectionCheckDialog] because the Settings host and its tag predate
 * the sheet.
 *
 * ## Why the check has no random jokes
 *
 * It used to borrow the failure copy's quip pool, so opening Settings and asking
 * a direct diagnostic question could be answered with a joke about naps. The
 * ambient toast already owns the app's random voice; a check the reader started
 * on purpose is a moment for the verdict, not for a reroll. Every line here is
 * fixed copy that says what happened, and "go touch grass" stays because it is
 * an exit rather than a punchline.
 *
 * ## Why the repair animation only plays on a recovery
 *
 * Opening this dialog on a healthy API should not pretend there was a crisis.
 * [seenProblem] makes the glue a celebration of a transition: the first result is
 * shown as it is, and only a later green result *after a red one* gets the
 * animation. That is the "quick thing for when the server comes back" - it costs
 * no request of its own, because the reader's own retry is what triggers it.
 */
@Composable
fun ConnectionCheckDialog(
    probe: ApiStatusProbeState,
    onDismiss: () -> Unit
) {
    val status by probe.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var seenProblem by remember { mutableStateOf(false) }
    var celebrating by remember { mutableStateOf(false) }
    var touchingGrass by remember { mutableStateOf(false) }
    // The first frame has to read as "asking", not as "unknown". The probe's
    // initial UNKNOWN would otherwise flash the broken heart for one frame
    // before the check even starts, which reads as a failure that then fixes
    // itself - exactly the false alarm this dialog exists to avoid.
    var requested by remember { mutableStateOf(false) }

    // A check that threw is the one failure the dialog cannot draw as a verdict:
    // there is no latency and no reachability to report. It used to be
    // indistinguishable from "the question has not been answered
    // yet", so a broken probe looked exactly like a slow one and the reader
    // tapped Check again with no idea anything had gone wrong. The toast says
    // the check itself failed; the dialog stays up and stays usable, because the
    // retry is `probe()` and nothing here is one-shot.
    //
    // Seeded with the count already on the clock so reopening the dialog after
    // an old failure does not toast it a second time, and keyed on the *count*
    // rather than the message because retrying the same broken check produces
    // the same message - an effect keyed on an unchanged string would stay
    // silent for exactly the tap the reader just made.
    var toastedFailures by remember { mutableIntStateOf(status.failureCount) }
    LaunchedEffect(status.failureCount) {
        val failures = status.failureCount
        if (failures <= toastedFailures) return@LaunchedEffect
        toastedFailures = failures
        // Fixed copy rather than the raw exception: the message from a probe that
        // threw is a socket or a parser talking, not something a reader can act
        // on. No random quip here - this is a diagnostic the reader asked for,
        // not an ambient joke, and a reroll would obscure whether the check ran.
        Toast.makeText(
            context,
            "The check didn't finish. Try again in a moment.",
            Toast.LENGTH_LONG
        ).show()
    }

    // Opening the dialog is asking for a fresh answer, not a cached one.
    LaunchedEffect(Unit) {
        requested = true
        probe.probe()
    }

    LaunchedEffect(status.reachability, status.isChecking) {
        if (status.isChecking || status.reachability == ApiReachability.UNKNOWN) {
            return@LaunchedEffect
        }
        val recovered = seenProblem && status.reachability.isReachable
        // Recorded before the celebration starts, so the next result is judged
        // against *this* one rather than against whatever the state was before the
        // delay below. It used to be written after the delay, which made the order
        // depend on whether the effect survived to the end of it.
        seenProblem = !status.reachability.isReachable
        if (recovered) celebrating = true
    }

    // Timed separately on purpose. Keyed on the status, the effect above is
    // cancelled the moment another check starts, and a `celebrating` flag set
    // inside it stayed true forever when that happened - the dialog then drew the
    // repair scene with no Close button and no way out of it.
    LaunchedEffect(celebrating) {
        if (!celebrating) return@LaunchedEffect
        delay(2_100)
        celebrating = false
    }

    val sheetState = rememberFullHeightSheetState()
    val dismissSheet = rememberSheetDismissal(sheetState, onDismiss)
    val stage = when {
        celebrating -> ConnectionStage.Repair
        !requested || status.isChecking -> ConnectionStage.Checking
        touchingGrass -> ConnectionStage.Grass
        // A check that never produced a verdict is not a failure. It
        // used to fall into the broken-heart branch below, so a probe
        // that could not run announced "Ani-chan is confused" beside a
        // heart breaking over a question nobody had answered yet.
        status.reachability == ApiReachability.UNKNOWN -> ConnectionStage.Unknown
        status.reachability.isReachable -> ConnectionStage.Awake
        else -> ConnectionStage.Broken
    }

    ModalBottomSheet(
        onDismissRequest = { dismissSheet() },
        sheetState = sheetState,
        // Full safeDrawing inset set: the three-button navigation bar can move
        // to the side in landscape, and a cutout can sit there too. Passing the
        // whole set keeps the body and the pinned actions clear on every
        // orientation instead of only padding the top and bottom.
        contentWindowInsets = { WindowInsets.safeDrawing },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
            )
        },
        modifier = Modifier.testTag("api_status_dialog")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // One weighted scroll region for the verdict. Short states
                    // stay compact (fill = false), while a broken state with the
                    // status strip and long explanation scrolls against the
                    // window with the actions pinned instead of being clipped.
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (stage) {
                    ConnectionStage.Repair -> RepairContent()
                    ConnectionStage.Checking -> CheckingContent()
                    ConnectionStage.Grass -> GrassContent()
                    ConnectionStage.Unknown -> UnknownContent()
                    ConnectionStage.Awake -> AwakeContent(
                        reachability = status.reachability,
                        detail = status.reachability.detail(status.latencyMillis)
                    )
                    ConnectionStage.Broken -> BrokenContent(
                        probe = probe,
                        reachability = status.reachability,
                        latencyMillis = status.latencyMillis,
                        isChecking = status.isChecking
                    )
                }
            }
            ConnectionActionFooter(
                stage = stage,
                onClose = dismissSheet,
                onCheck = { probe.probe() },
                onTouchGrass = { touchingGrass = true },
                onBack = {
                    touchingGrass = false
                    probe.probe()
                }
            )
        }
    }
}

/** Which verdict surface the sheet is currently showing. */
private enum class ConnectionStage {
    Repair,
    Checking,
    Grass,
    Unknown,
    Awake,
    Broken
}

/**
 * The sheet's pinned action footer.
 *
 * The actions used to live at the bottom of the scrolling content, which meant
 * a long failure explanation could push the one honest retry below the fold and
 * the last text button sat in the scroll region with no inset of its own. Now
 * the footer sits outside the scroll, the divider only appears when there are
 * actions, and the repair celebration keeps its short uncluttered frame.
 */
@Composable
private fun ConnectionActionFooter(
    stage: ConnectionStage,
    onClose: () -> Unit,
    onCheck: () -> Unit,
    onTouchGrass: () -> Unit,
    onBack: () -> Unit
) {
    if (stage == ConnectionStage.Repair) return
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        color = AniSequelTheme.emphasis.divider
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (stage) {
            ConnectionStage.Repair -> Unit
            ConnectionStage.Checking,
            ConnectionStage.Awake -> SettingsButton(
                text = "Close",
                variant = SettingsButtonVariant.Text,
                onClick = onClose,
                fillWidth = true
            )
            ConnectionStage.Unknown -> AdaptiveActionPair(
                primaryLabel = "Check now",
                onPrimary = onCheck,
                secondaryLabel = "Close",
                onSecondary = onClose
            )
            ConnectionStage.Broken -> {
                AdaptiveActionPair(
                    primaryLabel = "Try again",
                    onPrimary = onCheck,
                    secondaryLabel = "Go touch grass",
                    onSecondary = onTouchGrass,
                    secondaryIcon = AppVectorIcons.Grass
                )
                SettingsButton(
                    text = "Close",
                    variant = SettingsButtonVariant.Text,
                    onClick = onClose,
                    fillWidth = true
                )
            }
            ConnectionStage.Grass -> AdaptiveActionPair(
                primaryLabel = "I'm back",
                onPrimary = onBack,
                secondaryLabel = "Not now",
                onSecondary = onClose
            )
        }
    }
}

/**
 * The footer's two-action pair, dismiss on the start edge and primary on the
 * end edge on a normal sheet.
 *
 * A 320dp phone leaves under 300dp after the sheet margins, and at 1.5x text
 * the two equal-weight labels start losing their last word. Stacking keeps both
 * targets full width and above the 48dp floor; the dismiss stays first in both
 * shapes so reading and focus order do not change with the window size.
 */
@Composable
private fun AdaptiveActionPair(
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryIcon: ImageVector? = null
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stacked = maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.5f
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsButton(
                    text = secondaryLabel,
                    variant = SettingsButtonVariant.Outlined,
                    onClick = onSecondary,
                    icon = secondaryIcon,
                    fillWidth = true
                )
                SettingsButton(
                    text = primaryLabel,
                    variant = SettingsButtonVariant.Filled,
                    onClick = onPrimary,
                    fillWidth = true
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsButton(
                    text = secondaryLabel,
                    variant = SettingsButtonVariant.Outlined,
                    onClick = onSecondary,
                    icon = secondaryIcon,
                    modifier = Modifier.weight(1f)
                )
                SettingsButton(
                    text = primaryLabel,
                    variant = SettingsButtonVariant.Filled,
                    onClick = onPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** A status glyph centred on its tonal disc, shared by the verdict states. */
@Composable
private fun StatusIconBadge(
    icon: ImageVector,
    tint: Color,
    container: Color
) {
    Surface(
        shape = ExpressiveShapes.full,
        color = container,
        modifier = Modifier.size(76.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
private fun RepairContent() {
    HeartRepairScene()
    Text(
        text = "Ani-chan is back",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "The heartbeat is answered. Good as new, slightly sticky.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun CheckingContent() {
    Spacer(modifier = Modifier.height(4.dp))
    Surface(
        shape = ExpressiveShapes.full,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(76.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            ExpressiveLoadingIndicator(
                modifier = Modifier.size(40.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = "Calling AniList…",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "One tiny query. No list entries were harmed.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

/**
 * The honest "no verdict" state.
 *
 * Not the same thing as "down": the request never produced an answer the probe
 * could classify, so the dialog says so, offers the check again, and leaves the
 * heart whole. Showing the break scene here was a claim about AniList that the
 * app had not earned.
 */
@Composable
private fun UnknownContent() {
    StatusIconBadge(
        icon = AppVectorIcons.Info,
        tint = MaterialTheme.colorScheme.primary,
        container = MaterialTheme.colorScheme.primaryContainer
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = ApiReachability.UNKNOWN.label,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = ApiReachability.UNKNOWN.detail(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "Nothing is broken. The question just has not been answered yet.",
        style = MaterialTheme.typography.bodySmall,
        fontStyle = FontStyle.Italic,
        color = MaterialTheme.colorScheme.tertiary,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun AwakeContent(
    reachability: ApiReachability,
    detail: String
) {
    StatusIconBadge(
        icon = AppVectorIcons.HeartMended,
        tint = AniSequelTheme.statusColors.onSuccessContainer,
        container = AniSequelTheme.statusColors.successContainer
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = reachability.label,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = detail,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun BrokenContent(
    probe: ApiStatusProbeState,
    reachability: ApiReachability,
    latencyMillis: Long?,
    isChecking: Boolean
) {
    val copy = reachability.friendlyCopy()

    HeartbreakScene()
    Text(
        text = copy.headline,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = copy.detail,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(16.dp))
    ApiStatusCard(
        status = ApiStatusUi(
            reachability = reachability,
            latencyMillis = latencyMillis,
            isChecking = isChecking
        ),
        onCheckAgain = { probe.probe() },
        // The pinned primary below runs the same probe; drawing the strip's
        // own "Check" as well put two buttons with one job on one screen.
        showCheckButton = false,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun GrassContent() {
    StatusIconBadge(
        icon = AppVectorIcons.Grass,
        tint = AniSequelTheme.statusColors.onSuccessContainer,
        container = AniSequelTheme.statusColors.successContainer
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = "Go touch grass",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = "Ani-chan will still be here. The grass will not touch itself.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
}
