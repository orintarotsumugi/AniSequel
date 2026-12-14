package com.anisequel.ui.screens.login

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressivePrimaryButton
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.screens.settings.MaxSettingsContentWidth

/**
 * The frame of the first-run walk: the header, the progress track, the animated
 * page and the footer.
 *
 * Split from `FirstRunSetupDialog` by responsibility - that file owns the draft,
 * the batch write and the Back/Skip/Finish decisions; this one draws the walk
 * around them. It is also what keeps the wizard under AGENTS section 1's line
 * ceiling once the complexity split gave each piece its own function.
 *
 * Every entry point is `internal` because the two files are one screen.
 */

/**
 * The header: the app mark, the title and Skip.
 *
 * A composable of its own because the wizard is counted as one method, and the
 * header's Skip branch was part of what the complexity gate counted. It has a
 * second benefit that matters at runtime: a chip tapped on the page below changes
 * the draft, and the header neither reads nor draws the draft - so it does not
 * have to be rebuilt for that change.
 */
@Composable
internal fun SetupHeader(onSkip: () -> Unit, enabled: Boolean = true) {
    // Centred at the settings content width: on a tablet the header used to
    // stretch edge to edge while the page text was meant to sit narrower.
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = MaxSettingsContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.AnimeSparkle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "AniSequel setup",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onSkip,
                enabled = enabled,
                modifier = Modifier.testTag("onboarding_defaults")
            ) {
                Text("Skip")
            }
        }
    }
}

/**
 * The capsule progress track, one step fuller per page.
 *
 * The animated value is read inside `graphicsLayer`, so a frame of the spring
 * invalidates the draw pass only. It was a `fillMaxWidth(progress)`, which is a
 * layout read: every frame re-measured the track and the page under it, which is
 * the one thing AGENTS section 3 forbids and the wizard's only violation of it.
 *
 * Settle, not Fast: the fill is which step the reader is on, and an overshooting
 * spring briefly paints the next step's share before falling back. A walk with
 * four pages is short enough that the bounce is visible on every single
 * transition.
 */
@Composable
internal fun SetupProgressBar(step: Int) {
    val progress by animateFloatAsState(
        targetValue = (step + 1f) / SETUP_STEPS.size,
        animationSpec = ExpressiveMotion.SettleSpatial,
        label = "onboarding_progress"
    )

    // Capsule track rather than a `LinearProgressIndicator`: this is a walk, not
    // a download, and the shape is the app's own. The fill carries the page's
    // primary-to-tertiary pair so the bar reads as part of the expressive frame
    // rather than as a generic progress meter. The semantics carry the step:
    // the eyebrow text says it visually, and a screen reader needs the same
    // answer from the bar itself.
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
        Box(
            modifier = Modifier
                .widthIn(max = MaxSettingsContentWidth)
                .fillMaxWidth()
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = (step + 1).toFloat(),
                        range = 1f..SETUP_STEPS.size.toFloat()
                    )
                }
                .padding(horizontal = 20.dp)
                .height(5.dp)
                .clip(ExpressiveShapes.pill)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        scaleX = progress.coerceIn(0f, 1f)
                    }
                    .clip(ExpressiveShapes.pill)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiary
                            )
                        )
                    )
            )
        }
        }
}

/**
 * One page of the walk: its heading, its copy, and the question it asks.
 *
 * The page transition lives here rather than in the wizard because its direction
 * is a fact about the page changing, not about the setup state changing - every
 * chip tap on a page would otherwise rebuild the transition spec too.
 *
 * Passing the draft as one object rather than a growing list of delegated
 * variables keeps this frame stable as setup gains new choices.
 */
@Composable
internal fun SetupPage(
    stepIndex: Int,
    draft: SetupDraft,
    onDraftChange: (SetupDraft) -> Unit,
    onBackupRestored: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = stepIndex.coerceIn(0, SETUP_STEPS.lastIndex),
        transitionSpec = {
            // A fade with a small scale, not a slide as well.
            //
            // The slide moved both pages through layout on every frame, and the
            // page it was moving is a scrollable column full of live previews
            // and a nested theme. Onboarding is the first thing a reader sees,
            // often on a cold process, so the transition was competing with the
            // work that was still arriving underneath it. Scale and fade are
            // draw-phase effects, so the page is measured once and the frame
            // budget goes to the preview the reader is choosing.
            // Directional: forward arrives from the smaller scale, back from
            // the larger, so the two gestures do not feel like the same tap.
            // Still scale+fade only - draw phase, measured once.
            //
            // Instant snaps explicitly from the DRAFT style: the tokens read
            // the global speed, which the nested preview theme syncs with a
            // beat later, so a reader who just chose Instant would still
            // spring to the next page on the old style.
            val forward = targetState >= initialState
            val instant = MotionStyle.fromStorage(draft.motion) == MotionStyle.INSTANT
            // Settle, not DefaultSpatial: that token overshoots on Chill and
            // softer, and this is a full-screen page - the route-transition
            // overshoot past the display, in miniature.
            val enterSpec = if (instant) snap<Float>() else ExpressiveMotion.SettleSpatial
            val exitSpec = if (instant) snap<Float>() else ExpressiveMotion.SettleSpatial
            val effectsSpec = if (instant) snap<Float>() else ExpressiveMotion.FastEffects
            val enter = scaleIn(
                animationSpec = enterSpec,
                initialScale = if (forward) 0.97f else 0.99f
            ) + fadeIn(animationSpec = effectsSpec)
            val exit = scaleOut(
                animationSpec = exitSpec,
                targetScale = if (forward) 0.99f else 0.97f
            ) + fadeOut(animationSpec = effectsSpec)
            enter togetherWith exit using null
        },
        modifier = modifier,
        label = "onboarding_step"
    ) { index ->
        val page = SETUP_STEPS[index]
        // Saved per step, not remembered: a rotation halfway down a long
        // setup page used to restart it at the top, as if the walk had lost
        // the reader's place in the very first screen they ever saw. Keyed on
        // the step so each page keeps its own place across turns and steps.
        val pageScroll = rememberSaveable(index, saver = ScrollState.Saver) { ScrollState(0) }
        // Centred at the settings content width (640dp, the same cap every
        // Settings page uses): paragraphs and previews stretched the full
        // width of a tablet, which is hard to scan and unlike any other
        // screen in the app.
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = MaxSettingsContentWidth)
                    .verticalScroll(pageScroll)
                    .padding(horizontal = 20.dp)
            ) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = page.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "${index + 1} of ${SETUP_STEPS.size} · ${page.label}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = page.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))

                SetupStepChoices(
                    index = index,
                    draft = draft,
                    onDraftChange = onDraftChange,
                    onBackupRestored = onBackupRestored
                )

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

/**
 * Back on the left, Next or Finish on the right.
 *
 * The first page has no Back - the only previous step is leaving setup - so its
 * slot is an equal-width spacer rather than a shorter button. That keeps the
 * primary action in the same place on every page, which matters most where Next
 * is the one that finishes.
 */
@Composable
internal fun SetupFooter(
    isFirst: Boolean,
    isLast: Boolean,
    saving: Boolean = false,
    backSource: MutableInteractionSource,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = MaxSettingsContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isFirst) {
                Spacer(modifier = Modifier.weight(1f))
            } else {
                OutlinedButton(
                    onClick = onBack,
                    enabled = !saving,
                    modifier = Modifier
                        .weight(1f)
                        // The wizard's Back sits beside the shared primary button,
                        // which grows with the Text size setting. A fixed 48dp here
                        // clipped "Back" first and then left the two buttons at
                        // different heights in the same row.
                        .heightIn(min = 48.dp)
                        .bouncyPress(pressedScale = 0.96f, interactionSource = backSource)
                        .testTag("onboarding_back"),
                    interactionSource = backSource
                ) {
                    Text("Back")
                }
            }
            ExpressivePrimaryButton(
                text = if (isLast) "Save setup" else "Next",
                onClick = onContinue,
                modifier = Modifier.weight(1.4f),
                icon = if (isLast) AppVectorIcons.CheckCircle else AppVectorIcons.SequelArrow,
                // The morphing loader is the saving state: the label swaps to it
                // in place, and the button disables itself while it runs.
                loading = saving && isLast,
                enabled = !saving,
                testTag = if (isLast) "onboarding_save" else "onboarding_next"
            )
        }
    }
}
