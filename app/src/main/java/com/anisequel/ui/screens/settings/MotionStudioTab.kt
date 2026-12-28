@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.anisequel.ui.screens.settings

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.CoverFlightPreset
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.data.repository.UiPageTransition
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.GuardedAnimatedContent
import com.anisequel.ui.components.detail.applyTo
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Motion studio: the one page where every animated feel is edited beside a live
 * sample of itself.
 *
 * ## Why this is its own Settings page, below Interface
 *
 * The motion style picker lived on Interface and the cover flight had no editor
 * at all - its curve, shadow, wake, blur and fold were constants in the flight
 * code. A single preset row could change how the app feels globally, but not the
 * thing the user watches most (a cover opening), and the page's own card had to
 * explain that a "Paper closing" path was not a UI instruction. Motion studio
 * gathers the three halves of the app's movement in one scroll:
 *
 *  - **Cover flight** - the path one cover takes between a card and the page or
 *    viewer, with presets plus every curve number;
 *  - **Smoothness** - shadow, poster-coloured wake, edge blur, corner glow and
 *    fold depth, read by the real flights and [CoverFlightPreview] alike;
 *  - **Page transitions** - the Settings push/pop/hop style and the open/close
 *    speed, plus the global spring stiffness/bounce that every shared token reads.
 *
 * ## Why the drafts are kept here and committed on release
 *
 * Every slider drives a draft value that the preview reads directly, and writes
 * DataStore only when the finger lifts. A write per frame would put a disk round
 * trip inside the animation the thumb is driving; committing on release is also
 * what lets the preview replay the new value once, instead of restarting on every
 * tick. Chips commit immediately because a tap is already one answer.
 *
 * ## Why the page has no header of its own
 *
 * It is a flat single-scroll studio page like Seasonal: `SettingsScreen` draws the
 * shared header and back arrow, and the new-layout section index is supplied by
 * [SettingsV2Studio] from [SettingsV2Catalog.studioSections]. Keeping the titles
 * below in sync with that catalog is what makes the jump chips land on real cards.
 */
@Composable
internal fun MotionStudioTab(
    themePreferences: ThemePreferences,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val settings by themePreferences.settings.collectAsStateWithLifecycle(
        initialValue = ThemeSettings(
            themeMode = ThemeMode.DEFAULT,
            useDynamicColor = true
        )
    )
    // Re-seeded whenever the stored value changes from elsewhere (Reset, a write
    // from another screen), while a drag edits the draft without a write.
    var draft by remember(settings.motionStudio) { mutableStateOf(settings.motionStudio) }
    // One counter shared by the cover-flight preview and the motion sample's
    // replay: any committed answer replays the flight once, and a tap on the stage
    // or the named Replay button goes through the same counter.
    var previewRun by remember { mutableIntStateOf(0) }

    val commit: (MotionStudioSettings) -> Unit = { updated ->
        val normalized = updated.normalized()
        draft = normalized
        previewRun++
        scope.launch { themePreferences.setMotionStudio(normalized) }
    }
    val replay: () -> Unit = { previewRun++ }

    SettingsScrollColumn(modifier) {
        LivePreviewCard(
            draft = draft,
            run = previewRun,
            onReplay = replay,
            onReset = { commit(MotionStudioSettings.DEFAULT) }
        )

        PageTransitionsCard(
            draft = draft,
            onDraft = { draft = it.normalized() },
            onCommit = commit,
            onReplay = replay
        )

        CoverFlightCard(
            draft = draft,
            onDraft = { draft = it.normalized() },
            onCommit = commit,
            onReplay = replay
        )

        SmoothnessCard(
            draft = draft,
            onDraft = { draft = it.normalized() },
            onCommit = commit
        )

        // The pre-existing motion-style picker and sample, unchanged: its card's
        // title ("Style and sample") is the fifth real anchor the studio index lists.
        MotionSection(
            themePreferences = themePreferences,
            settings = settings,
            scope = scope
        )
    }
}

/** The real flight and its controls, with the system-animations notice. */
@Composable
private fun LivePreviewCard(
    draft: MotionStudioSettings,
    run: Int,
    onReplay: () -> Unit,
    onReset: () -> Unit
) {
    SectionCard(
        title = "Live preview",
        icon = AppVectorIcons.SectionMotion,
        subtitle = "The real cover flight, drawn with the values being edited"
    ) {
        CoverFlightPreview(
            settings = draft,
            run = run,
            onReplay = onReplay
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap to replay · ${draft.coverPreset.displayName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingsButton(
                    text = "Reset",
                    onClick = onReset,
                    variant = SettingsButtonVariant.Text,
                    testTag = "motion_studio_reset_button"
                )
                SettingsButton(
                    text = "Replay",
                    onClick = onReplay,
                    icon = AppVectorIcons.Refresh,
                    variant = SettingsButtonVariant.Text,
                    testTag = "motion_studio_replay_button"
                )
            }
        }
        SystemMotionNotice()
    }
}

/**
 * The notice a phone with animator scale zero needs.
 *
 * `MainActivity` forces [com.anisequel.data.repository.MotionStyle.INSTANT] while
 * the platform disables animators without overwriting the stored preference, so
 * the controls below still move their stored values while every token snaps. The
 * static read is keyed on resume so returning from Developer Options re-evaluates
 * it instead of leaving a stale sentence on screen.
 */
@Composable
private fun SystemMotionNotice() {
    val resumed = rememberIsResumed()
    val systemAnimationsEnabled = remember(resumed) { ValueAnimator.areAnimatorsEnabled() }
    if (!systemAnimationsEnabled) {
        Spacer(modifier = Modifier.height(8.dp))
        CollapsibleText(
            text = "Your phone's animations are turned off, so AniSequel is " +
                "staying still. Your motion studio choices are kept for when " +
                "they are back on.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** How a Settings page opens, closes and hops, with a live replay of the real pair. */
@Composable
private fun PageTransitionsCard(
    draft: MotionStudioSettings,
    onDraft: (MotionStudioSettings) -> Unit,
    onCommit: (MotionStudioSettings) -> Unit,
    onReplay: () -> Unit
) {
    SectionCard(
        title = "Page transitions",
        icon = AppVectorIcons.Tune,
        subtitle = "How Settings pages open and close, and the springs behind them"
    ) {
        PageTransitionDemo()
        Spacer(modifier = Modifier.height(12.dp))

        SettingsFieldLabel(text = "Transition style")
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ui_transition_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UiPageTransition.entries.forEach { option ->
                SettingsChoiceChip(
                    label = option.displayName,
                    selected = option == draft.uiTransition,
                    onClick = {
                        if (option != draft.uiTransition) {
                            onCommit(draft.copy(uiTransition = option))
                        } else {
                            onReplay()
                        }
                    },
                    testTag = "ui_transition_${option.storageValue}",
                    onClickLabel = "Use the ${option.displayName} page transition"
                )
            }
        }
        CollapsibleText(
            text = "Push and pop keep their direction: a page opens sideways and " +
                "drops away on Back, while a same-level hop fades and settles. " +
                "The style changes which parts of that motion are drawn.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(14.dp))
        CardDesignSlider(
            label = "Open speed",
            valueLabel = speedLabel(draft.uiOpenSpeed),
            value = draft.uiOpenSpeed,
            range = 0.5f..1.5f,
            steps = stepsBetween(0.5f..1.5f, 0.05f),
            testTag = "ui_open_speed_slider",
            supporting = "Scales the stiffness of an opening page by this value " +
                "squared while holding its damping shape, so a higher speed settles " +
                "sooner without becoming a different spring.",
            onValueChange = { onDraft(draft.copy(uiOpenSpeed = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Close speed",
            valueLabel = speedLabel(draft.uiCloseSpeed),
            value = draft.uiCloseSpeed,
            range = 0.5f..1.5f,
            steps = stepsBetween(0.5f..1.5f, 0.05f),
            testTag = "ui_close_speed_slider",
            supporting = "The same speed control for Back and the page drop, kept " +
                "separate because a pop a reader repeats all day often wants to be " +
                "quicker than a push.",
            onValueChange = { onDraft(draft.copy(uiCloseSpeed = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Spring stiffness",
            valueLabel = speedLabel(draft.springStiffness),
            value = draft.springStiffness,
            range = 0.6f..1.6f,
            steps = stepsBetween(0.6f..1.6f, 0.05f),
            testTag = "spring_stiffness_slider",
            supporting = "Multiplies the stiffness of every shared spring token - " +
                "presses, sheets, fades and page moves. 1.0x is the shipped physics.",
            onValueChange = { onDraft(draft.copy(springStiffness = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Spring bounce",
            valueLabel = "${(draft.springBounce * 100f).roundToInt()}%",
            value = draft.springBounce,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "spring_bounce_slider",
            supporting = "Lower is calmer, higher overshoots more. 50% leaves the " +
                "shipped damping alone; non-bouncing parts such as fades and " +
                "press-down stay non-bouncing at any value.",
            onValueChange = { onDraft(draft.copy(springBounce = it)) },
            onCommit = { onCommit(draft) }
        )
    }
}

/**
 * A tiny page stack that uses [settingsLevelTransition] itself.
 *
 * The demo has the same nullable-state shape as the real screen: opening is a
 * non-null target (OPEN), Back is null (CLOSE), so both halves of the studio's
 * speed sliders are exercised rather than a generic crossfade that would look the
 * same for every option.
 */
@Composable
private fun PageTransitionDemo() {
    var page by remember { mutableStateOf<Int?>(null) }
    val shape = MaterialTheme.shapes.medium
    val scheme = MaterialTheme.colorScheme
    GuardedAnimatedContent(
        targetState = page,
        transitionSpec = { settingsLevelTransition() },
        label = "motion_studio_page_transition_demo",
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(shape)
            .background(scheme.surfaceContainerHighest)
            .testTag("motion_studio_page_transition_demo")
    ) { target ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (target == null) scheme.surfaceContainerHigh else scheme.primaryContainer
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (target == null) "Settings page" else "Opened page",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (target == null) {
                        scheme.onSurface
                    } else {
                        scheme.onPrimaryContainer
                    },
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                SettingsButton(
                    text = if (target == null) "Open a page" else "Back",
                    variant = SettingsButtonVariant.Text,
                    onClick = { page = if (target == null) 0 else null },
                    testTag = if (target == null) {
                        "motion_studio_demo_open"
                    } else {
                        "motion_studio_demo_close"
                    }
                )
            }
        }
    }
}

/** Presets and every curve number for the cover's path. */
@Composable
private fun CoverFlightCard(
    draft: MotionStudioSettings,
    onDraft: (MotionStudioSettings) -> Unit,
    onCommit: (MotionStudioSettings) -> Unit,
    onReplay: () -> Unit
) {
    SectionCard(
        title = "Cover flight",
        icon = AppVectorIcons.ViewGrid,
        subtitle = "The path one cover takes between a card and the page or viewer"
    ) {
        SettingsFieldLabel(text = "Preset")
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cover_preset_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CoverFlightPreset.entries.forEach { option ->
                SettingsChoiceChip(
                    label = option.displayName,
                    selected = option == draft.coverPreset,
                    onClick = {
                        if (option != draft.coverPreset) {
                            onCommit(option.applyTo(draft))
                        } else {
                            onReplay()
                        }
                    },
                    testTag = "cover_preset_${option.storageValue}",
                    onClickLabel = "Use the ${option.displayName} cover flight"
                )
            }
        }
        CollapsibleText(
            text = "Presets copy their numbers into the sliders below. " +
                "\"Paper closing\" is an animation path - a tipped, folding sheet - " +
                "not an instruction for the app's pages. Any slider edit marks the " +
                "flight Custom rather than leaving a preset selected over numbers " +
                "it no longer describes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))
        CurveSlider(
            label = "Side bow",
            valueLabel = signedPercentLabel(draft.side),
            value = draft.side,
            range = -MotionStudioSettings.MAX_SIDE..MotionStudioSettings.MAX_SIDE,
            step = 0.01f,
            testTag = "cover_side_slider",
            supporting = "Bow away from the straight line, as a share of the " +
                "smaller cover, perpendicular to the card-to-target direction.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, side = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "Drift",
            valueLabel = signedPercentLabel(draft.drift),
            value = draft.drift,
            range = -MotionStudioSettings.MAX_DRIFT..MotionStudioSettings.MAX_DRIFT,
            step = 0.005f,
            testTag = "cover_drift_slider",
            supporting = "Horizontal sway at the midpoint, in cover widths.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, drift = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "Lift",
            valueLabel = signedPercentLabel(draft.lift),
            value = draft.lift,
            range = -MotionStudioSettings.MAX_LIFT..MotionStudioSettings.MAX_LIFT,
            step = 0.005f,
            testTag = "cover_lift_slider",
            supporting = "Vertical rise or dip at the midpoint.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, lift = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "Lift zoom",
            valueLabel = signedPercentLabel(draft.zoom, alwaysSign = false),
            value = draft.zoom,
            range = 0f..MotionStudioSettings.MAX_ZOOM,
            step = 0.005f,
            testTag = "cover_zoom_slider",
            supporting = "Extra scale at the midpoint so the cover reads as lifted " +
                "off the page.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, zoom = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "Tilt",
            valueLabel = degreeLabel(draft.tilt),
            value = draft.tilt,
            range = -MotionStudioSettings.MAX_TILT..MotionStudioSettings.MAX_TILT,
            step = 0.25f,
            testTag = "cover_tilt_slider",
            supporting = "In-plane rotation in degrees at the midpoint.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, tilt = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "S-bend",
            valueLabel = signedPercentLabel(draft.swing),
            value = draft.swing,
            range = -MotionStudioSettings.MAX_SWING..MotionStudioSettings.MAX_SWING,
            step = 0.005f,
            testTag = "cover_swing_slider",
            supporting = "A second bend that peaks either side of the midpoint, so " +
                "the path changes mind halfway.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, swing = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "Pitch",
            valueLabel = degreeLabel(draft.pitch),
            value = draft.pitch,
            range = -MotionStudioSettings.MAX_PITCH..MotionStudioSettings.MAX_PITCH,
            step = 0.5f,
            testTag = "cover_pitch_slider",
            supporting = "3D turn about the horizontal axis; the folded-sheet " +
                "tip in Paper closing is mostly this.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, pitch = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CurveSlider(
            label = "Yaw",
            valueLabel = degreeLabel(draft.yaw),
            value = draft.yaw,
            range = -MotionStudioSettings.MAX_YAW..MotionStudioSettings.MAX_YAW,
            step = 0.5f,
            testTag = "cover_yaw_slider",
            supporting = "3D turn about the vertical axis at the midpoint.",
            draft = draft,
            onDraft = onDraft,
            onCommit = { onCommit(draft) },
            apply = { copy(coverPreset = CoverFlightPreset.CUSTOM, yaw = it) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Variation",
            valueLabel = "${(draft.variation * 100f).roundToInt()}%",
            value = draft.variation,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "cover_variation_slider",
            supporting = "How much each open differs around these numbers. 0% makes " +
                "every open identical; Straight ignores variation so it stays a " +
                "straight line.",
            onValueChange = { draft.copy(variation = it).let(onDraft) },
            onCommit = { onCommit(draft) }
        )
    }
}

/** One curve slider that switches the selected preset to Custom. */
@Composable
private fun CurveSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    testTag: String,
    supporting: String,
    draft: MotionStudioSettings,
    onDraft: (MotionStudioSettings) -> Unit,
    onCommit: () -> Unit,
    apply: MotionStudioSettings.(Float) -> MotionStudioSettings
) {
    CardDesignSlider(
        label = label,
        valueLabel = valueLabel,
        value = value,
        range = range,
        steps = stepsBetween(range, step),
        testTag = testTag,
        supporting = supporting,
        onValueChange = { next -> onDraft(draft.apply(next)) },
        onCommit = onCommit
    )
}

/** Shadow, wake, blur, bloom and fold depth - the visual half of the flight. */
@Composable
private fun SmoothnessCard(
    draft: MotionStudioSettings,
    onDraft: (MotionStudioSettings) -> Unit,
    onCommit: (MotionStudioSettings) -> Unit
) {
    SectionCard(
        title = "Smoothness",
        icon = AppVectorIcons.SectionAppearance,
        subtitle = "How the moving copy is lit and blended"
    ) {
        CardDesignSlider(
            label = "Shadow strength",
            valueLabel = "${(draft.shadowStrength * 100f).roundToInt()}%",
            value = draft.shadowStrength,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "cover_shadow_slider",
            supporting = "Multiplier on the lifted shadow at the middle of the " +
                "flight. 100% is the shipped lift.",
            onValueChange = { onDraft(draft.copy(shadowStrength = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Trail",
            valueLabel = "${(draft.trailStrength * 100f).roundToInt()}%",
            value = draft.trailStrength,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "cover_trail_slider",
            supporting = "The poster-coloured wake behind the copy. 0% hides it.",
            onValueChange = { onDraft(draft.copy(trailStrength = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Edge blur",
            valueLabel = "${(draft.edgeBlur * 100f).roundToInt()}%",
            value = draft.edgeBlur,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "cover_edge_blur_slider",
            supporting = "Softness at the edges of the moving copy. It returns to " +
                "zero at both ends so the hand-off to the card and hero stays exact.",
            onValueChange = { onDraft(draft.copy(edgeBlur = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Corner glow",
            valueLabel = "${(draft.cornerBloom * 100f).roundToInt()}%",
            value = draft.cornerBloom,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "cover_corner_bloom_slider",
            supporting = "A poster-tinted glow at the corners of the moving copy.",
            onValueChange = { onDraft(draft.copy(cornerBloom = it)) },
            onCommit = { onCommit(draft) }
        )
        Spacer(modifier = Modifier.height(10.dp))
        CardDesignSlider(
            label = "Fold depth",
            valueLabel = "${(draft.foldDepth * 100f).roundToInt()}%",
            value = draft.foldDepth,
            range = 0f..1f,
            steps = stepsBetween(0f..1f, 0.05f),
            testTag = "cover_fold_depth_slider",
            supporting = "Shading for the Paper closing fold/crease look. 0% keeps " +
                "the copy flat; the preset turns it on.",
            onValueChange = { onDraft(draft.copy(foldDepth = it)) },
            onCommit = { onCommit(draft) }
        )
    }
}

/** Slider step count: both ends are excluded from Material's step count. */
private fun stepsBetween(range: ClosedFloatingPointRange<Float>, step: Float): Int =
    (((range.endInclusive - range.start) / step).roundToInt() - 1).coerceAtLeast(0)

private fun speedLabel(value: Float): String =
    "${(value * 10f).roundToInt() / 10f}×"

private fun signedPercentLabel(value: Float, alwaysSign: Boolean = true): String {
    val percent = (value * 100f).roundToInt()
    val sign = if (alwaysSign && percent > 0) "+" else ""
    return "$sign$percent%"
}

private fun degreeLabel(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    val sign = if (rounded > 0f) "+" else ""
    return "$sign$rounded°"
}
