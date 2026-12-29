package com.anisequel.ui.screens.settings

import android.animation.ValueAnimator
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.ThemeMode
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.icons.motionGlyph
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Full-screen mode, and the system bars it hides.
 *
 * Its own card rather than a row inside Appearance: the switch does not change
 * how the app looks, it changes how much of the screen the app is given, and the
 * window applies it from `MainActivity` rather than from the theme.
 *
 * Moved from Device Manager to Type & display: "how much of the screen the app
 * is given" is a display question, not a device-performance one, and sitting
 * beside the display-density controls keeps every screen-size choice together.
 */
@Composable
internal fun DisplaySection(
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
    SectionCard(
        title = "Display",
        icon = AppVectorIcons.FullscreenExpand,
        subtitle = "Full screen and the system bars",
        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
        iconContent = MaterialTheme.colorScheme.onSecondaryContainer,
        // A Material burst on the tile: it is a fixed 34dp square, the one shape of
        // surface a RoundedPolygon is authored for - see ExpressiveShapes.
        iconShape = expressiveShape(ExpressiveShapes.burst),
        modifier = modifier
    ) {
        SwitchRow(
            title = "Full-screen mode",
            subtitle = "Hide the status and navigation bars. Swipe from an edge " +
                "to bring them back for a moment.",
            checked = settings.immersive,
            onCheckedChange = { enabled ->
                scope.launch { themePreferences.setImmersive(enabled) }
            },
            modifier = Modifier.testTag("immersive_mode_row")
        )
    }
}

/**
 * The motion picker, with a sample that plays the chosen physics on the spot.
 *
 * The old control was three named segments over a sentence. A name is not a feel:
 * "Chill" and "Floaty" read as two words for the same thing until you watch one
 * overshoot and the other drift. The sample above the picker runs the *chosen*
 * style's own spring - not a copy of its numbers - so what plays is what every
 * route, card and press in the app will do.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MotionSection(
    themePreferences: ThemePreferences,
    settings: ThemeSettings,
    scope: CoroutineScope,
    expanded: Boolean? = null,
    onToggleExpanded: (() -> Unit)? = null
) {
    // Every chip tap replays the stage, including the already-selected style:
    // the refresh stage learned this the hard way, when a first tap on a style
    // whose one-shot sample had already played unseen below the fold showed
    // nothing. This picker had no replay counter at all, so re-tapping the
    // current style - the natural "play that again" gesture - was a no-op.
    var previewRun by remember { mutableIntStateOf(0) }

    SectionCard(
        // The screen's header already says "Motion"; this card is about which feel.
        title = "Style and sample",
        icon = AppVectorIcons.SectionMotion,
        subtitle = "Pick a feel, watch it fly",
        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
        iconContent = MaterialTheme.colorScheme.onTertiaryContainer,
        iconShape = expressiveShape(ExpressiveShapes.flower),
        expanded = expanded,
        onToggleExpanded = onToggleExpanded
    ) {
        MotionSample(style = settings.motionStyle, run = previewRun)
        Spacer(modifier = Modifier.height(10.dp))

        // A wrapping row rather than a horizontally scrolling one: the scrolling
        // row hid two of the five styles off the right edge on a phone, which read
        // as "Smooth and Chill were removed" for anyone who did not think to swipe a
        // row that looks like a static control. All five are visible at once, two
        // rows at worst.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("motion_style_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MotionStyle.entries.forEach { style ->
                SettingsChoiceChip(
                    label = style.displayName,
                    selected = style == settings.motionStyle,
                    glyph = {
                        Icon(
                            imageVector = motionGlyph(style),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        if (style != settings.motionStyle) {
                            scope.launch { themePreferences.setMotionStyle(style) }
                        }
                        previewRun++
                    },
                    testTag = "motion_style_${style.storageValue}",
                    onClickLabel = "Use the ${style.displayName} motion style"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        // Crossfaded rather than swapped: changing the style retitles the sample
        // and replaces this sentence, and a hard cut on both is the one frame in
        // this card that does not move on the token it is describing.
        Crossfade(
            targetState = settings.motionStyle,
            animationSpec = ExpressiveMotion.FastEffects,
            label = "motion_description"
        ) { style ->
            Text(
                text = motionDescription(style),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        // The stage itself is tappable, but a stage that only says so in a
        // caption reads as decoration to anyone scanning the card from the
        // picker upward. A named button is the discoverable replay: re-tapping
        // the chosen chip and this button both go through the same counter, so
        // the sample cannot disagree with itself about what restarts it.
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SettingsButton(
                text = "Replay sample",
                onClick = { previewRun++ },
                icon = AppVectorIcons.Refresh,
                variant = SettingsButtonVariant.Text,
                testTag = "motion_replay_button"
            )
        }
        // The picker and the phone disagree whenever the platform's animation
        // scale is zero: the choice below is still stored, but the app is
        // drawing every token as `snap()`. Saying so is the difference between
        // "this setting is broken" and "this phone asked for no motion".
        //
        // `areAnimatorsEnabled` is a plain static read, not snapshot state, so it
        // has to sit behind the resumed state to be re-read when the reader comes
        // back from the system's Developer Options screen. Without that the notice
        // could stay on screen after they turned animations back on.
        val resumed = rememberIsResumed()
        val systemAnimationsEnabled = remember(resumed) { ValueAnimator.areAnimatorsEnabled() }
        if (!systemAnimationsEnabled) {
            Spacer(modifier = Modifier.height(8.dp))
            CollapsibleText(
                text = "Your phone's animations are turned off, so AniSequel is " +
                    "staying still. Your style is kept for when they are back on.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * One stage that plays the chosen style's own physics.
 *
 * The app's motion is two interactions, so the stage shows both: a piece flies
 * a curved track to a marked pad with a comet trail and an arrival burst, then
 * a capsule takes a press. Every driver is the style's real token -
 * [ExpressiveMotion.DefaultSpatial] for the flight,
 * [ExpressiveMotion.FastSpatial] for the arrival burst and
 * [ExpressiveMotion.PressSpatialIn] / [ExpressiveMotion.PressSpatialOut] for
 * the press - so the sample cannot flatter a style the app does not use. Only
 * the styling around the motion (trail reach, glow, burst sparks) is keyed to
 * the style; the physics is untouched.
 *
 * The flight is **not** clamped to the pad. Chill and Floaty are defined by the
 * way they pass it and come back, and the old sample clamped the dot so an
 * overshoot could not leave the card - which hid the one frame this preview
 * exists to show. The pad stops short of the stage's end instead, so the
 * overshoot has somewhere to go. Tapping replays it: one-shot, never infinite,
 * because a sample that never stops is a screen that never settles.
 */
@Composable
internal fun MotionSample(style: MotionStyle, run: Int = 0) {
    var replay by remember(style) { mutableIntStateOf(0) }
    val resumed = rememberIsResumed()

    // Three drivers rather than one: the flight, the arrival burst and the press
    // are different springs with different jobs, and a single progress value could
    // only ever approximate one of them. All live inside the sample, so leaving
    // the page stops the animation.
    val travel = remember(style) { Animatable(0f) }
    val press = remember(style) { Animatable(1f) }
    // Starts at rest (1f = burst finished and invisible): the pad must be quiet
    // while the piece is still in the air, and the burst must not replay merely
    // because the stage recomposed.
    val impact = remember(style) { Animatable(1f) }

    // Gated on resumed like the refresh stage: a sample that plays out while
    // the app is backgrounded (or before the reader has scrolled it into view
    // and back) spends its one showing on nobody. The counter restarts it
    // when the reader returns, because `resumed` is a key.
    LaunchedEffect(style, replay, run, resumed) {
        if (!resumed) return@LaunchedEffect
        press.snapTo(1f)
        travel.snapTo(0f)
        impact.snapTo(1f)
        // The token is the preview: INSTANT snaps, SMOOTH arrives clean, SNAPPY is
        // quicker than SMOOTH, CHILL overshoots, FLOATY drifts. No bespoke spec
        // here, or the sample could flatter a style the app does not actually use.
        travel.animateTo(1f, ExpressiveMotion.DefaultSpatial)
        // The burst fires as the piece reaches the pad, in parallel with the press
        // rather than between the flight and the press: waiting for it would add a
        // third beat to a sample that is meant to show two interactions.
        if (style == MotionStyle.INSTANT) {
            impact.snapTo(1f)
        } else {
            impact.snapTo(0f)
            launch { impact.animateTo(1f, ExpressiveMotion.FastSpatial) }
        }
        // Sequenced after the travel rather than with it: two springs overlapping in
        // a card this small read as one shaky shape, not as two behaviours.
        press.animateTo(0.9f, ExpressiveMotion.PressSpatialIn)
        press.animateTo(1f, ExpressiveMotion.PressSpatialOut)
    }

    val scheme = MaterialTheme.colorScheme
    val stageBase = scheme.surfaceContainerHigh
    val stageLit = scheme.secondaryContainer
    // The rail and its markers are the *measurement* in this demo: 0.26 and 0.58 of
    // `onSurfaceVariant` measured 1.4:1 and 2.3:1 on a light card, so the two things
    // a reader is meant to compare against each other were both nearly invisible.
    // The derived rungs are 2:1 and 3.5:1 - still quiet, and ordered.
    val railColor = AniSequelTheme.emphasis.divider
    val markerColor = AniSequelTheme.emphasis.muted
    val dotColor = scheme.primary
    val haloColor = scheme.primary
    val sparkColor = scheme.tertiary
    val hrColor = scheme.secondary
    val hintColor = scheme.onSurfaceVariant
    val capsuleColor = scheme.primary
    val capsuleHalo = scheme.primary.copy(alpha = 0.22f)
    val onCapsule = scheme.onPrimary
    val badgeContainer = scheme.primaryContainer
    val badgeContent = scheme.onPrimaryContainer
    val trailColor = dotColor
    val look = remember(style) { motionSampleLook(style) }
    val stageGradient = remember(stageBase, stageLit) {
        Brush.verticalGradient(listOf(stageLit, stageBase))
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = stageBase,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            // A tap target with no role is announced as "text" on some readers
            // and skipped on others. It is a replay button, so it says so.
            .clickable(
                role = Role.Button,
                onClickLabel = "Replay the ${style.displayName} motion sample"
            ) { replay++ }
            .testTag("motion_preview")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
                // The whole stage is drawn in one pass: background, curved rail,
                // pad rings, comet tail, orb, arrival burst and sparks. The
                // geometry and the dashed rail path are cached per size; only the
                // animatable values are read in onDrawBehind, so the sample
                // animates in the draw phase instead of recomposing every frame.
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val orbRadius = 8.dp.toPx()
                    val pad = 20.dp.toPx()
                    val baseY = h * 0.47f
                    val start = Offset(pad + orbRadius, baseY)
                    // The pad stops short of the right edge so the spring's
                    // overshoot has somewhere to go.
                    val span = ((w - pad * 2f - orbRadius * 2f) * 0.76f).coerceAtLeast(1f)
                    val settle = Offset(start.x + span, baseY)
                    val lift = 34.dp.toPx()
                    val control = Offset((start.x + settle.x) / 2f, baseY - lift * 2f)
                    fun pointAt(t: Float): Offset {
                        val u = 1f - t
                        return Offset(
                            x = u * u * start.x + 2f * u * t * control.x + t * t * settle.x,
                            y = u * u * start.y + 2f * u * t * control.y + t * t * settle.y
                        )
                    }

                    // Dashed guide rail, sampled as a quadratic arc.
                    val rail = Path().apply {
                        moveTo(start.x, start.y)
                        for (i in 1..32) {
                            val p = pointAt(i / 32f)
                            lineTo(p.x, p.y)
                        }
                    }

                    onDrawBehind {
                        val raw = travel.value
                        val lit = raw.coerceIn(0f, 1f)
                        val t = raw.coerceIn(0f, 1.32f)
                        val orbPos = pointAt(t)

                        // Stage wash: the cached secondary gradient at an opacity that
                        // warms as the piece crosses the stage. Instant draws no wash,
                        // leaving the plain container colour.
                        drawRect(
                            brush = stageGradient,
                            alpha = if (look.glow <= 0f) 0f else 0.55f * lit
                        )

                        // Ambient glow that travels with the orb. Zero under Instant so
                        // the still style stays still.
                        if (look.glow > 0f) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        haloColor.copy(alpha = 0.30f * look.glow),
                                        Color.Transparent
                                    ),
                                    center = orbPos,
                                    radius = orbRadius * 5.2f
                                ),
                                radius = orbRadius * 5.2f,
                                center = orbPos
                            )
                        }

                        drawPath(
                            path = rail,
                            color = railColor,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(
                                    intervals = floatArrayOf(4.dp.toPx(), 7.dp.toPx())
                                )
                            )
                        )

                        // Start and destination pads: concentric rings at the target
                        // give the eye a fixed landing point to compare overshoot against.
                        drawCircle(
                            color = railColor,
                            radius = orbRadius * 1.35f,
                            center = start,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        drawCircle(
                            color = markerColor,
                            radius = orbRadius * 2.1f,
                            center = settle,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                        drawCircle(
                            color = markerColor.copy(alpha = 0.55f),
                            radius = orbRadius * 3.1f,
                            center = settle,
                            style = Stroke(width = 1.dp.toPx())
                        )

                        // Arrival burst: one ring and a handful of sparks expanding from
                        // the pad. `impact` starts and ends at 1f (invisible), so a
                        // recomposition never flashes a stale burst.
                        val burst = impact.value
                        if (burst < 1f) {
                            val e = burst.coerceIn(0f, 1f)
                            val fade = 1f - e
                            drawCircle(
                                color = hrColor.copy(alpha = fade * fade * 0.8f),
                                radius = orbRadius * 1.8f + orbRadius * 5.4f * e,
                                center = settle,
                                style = Stroke(width = (1f + 2f * fade).dp.toPx())
                            )
                            for (i in 0 until look.sparks) {
                                val angle = (i * 2f * Math.PI.toFloat() / look.sparks) + 0.35f
                                val dist = orbRadius * 2.2f + orbRadius * 6.6f * e
                                drawCircle(
                                    color = sparkColor.copy(alpha = fade * 0.9f),
                                    radius = orbRadius * 0.72f * (0.35f + 0.65f * fade),
                                    center = Offset(
                                        x = settle.x + kotlin.math.cos(angle) * dist,
                                        y = settle.y + kotlin.math.sin(angle) * dist
                                    )
                                )
                            }
                        }

                        // Comet tail: short thick segments sampled back along the same
                        // quadratic, fading and narrowing toward the tail. Its reach is
                        // the only part that differs by style; the springs still decide
                        // how fast the head moves and how far it overshoots.
                        if (look.trailReach > 0f && t > 0.002f) {
                            val tailStart = (t - look.trailReach).coerceAtLeast(0f)
                            if (t > tailStart) {
                                val steps = 14
                                var previous = pointAt(tailStart)
                                for (i in 1..steps) {
                                    val f = i / steps.toFloat()
                                    val sampleT = tailStart + (t - tailStart) * f
                                    val next = pointAt(sampleT)
                                    drawLine(
                                        color = trailColor.copy(alpha = look.trailAlpha * f * f),
                                        start = previous,
                                        end = next,
                                        strokeWidth = orbRadius * 1.3f * (0.35f + 0.65f * f),
                                        cap = StrokeCap.Round
                                    )
                                    previous = next
                                }
                            }
                        }

                        // The piece itself: halo, core, rim and a small highlight.
                        // The halo is part of the glow seasoning, so Instant leaves it out.
                        val orbScale = 1f + 0.07f * t
                        if (look.glow > 0f) {
                            drawCircle(
                                color = haloColor.copy(alpha = 0.34f * look.glow),
                                radius = orbRadius * 1.7f * orbScale,
                                center = orbPos
                            )
                        }
                        drawCircle(
                            color = dotColor,
                            radius = orbRadius * orbScale,
                            center = orbPos
                        )
                        drawCircle(
                            color = dotColor.copy(alpha = 0.42f),
                            radius = orbRadius * orbScale + 2.dp.toPx(),
                            center = orbPos,
                            style = Stroke(width = 1.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.55f),
                            radius = orbRadius * 0.32f,
                            center = Offset(
                                orbPos.x - orbRadius * 0.28f,
                                orbPos.y - orbRadius * 0.30f
                            )
                        )

                        // One faint highlight line across the stage, brightening slightly
                        // with the flight. It is static, not an infinite loop.
                        drawLine(
                            color = Color.White.copy(alpha = 0.05f + 0.04f * lit),
                            start = Offset(0f, h * 0.16f),
                            end = Offset(w, h * 0.16f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(ExpressiveShapes.pill)
                        .background(badgeContainer)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = motionGlyph(style),
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeContent
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Tap to replay",
                    style = MaterialTheme.typography.labelSmall,
                    color = hintColor
                )
            }

            // The press capsule: the style's own glyph on the app's pill, inside a
            // translucent halo so the press read has depth. Its squash is the
            // shared press tokens, not a scale chosen for the drawing.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .graphicsLayer {
                        scaleX = press.value
                        scaleY = press.value
                    }
                    .clip(ExpressiveShapes.pill)
                    .background(capsuleHalo)
                    .padding(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(ExpressiveShapes.pill)
                        .background(capsuleColor)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = motionGlyph(style),
                        contentDescription = null,
                        tint = onCapsule,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = "Press",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = onCapsule
                    )
                }
            }
        }
    }
}

/**
 * Purely visual seasoning for [MotionSample], keyed to the chosen style.
 *
 * The springs themselves are the real tokens; this only changes how much light
 * and tail the stage draws so a glance at a resting sample still hints at its
 * character. Instant draws none of it so the still style stays still.
 */
private data class MotionSampleLook(
    val trailReach: Float,
    val trailAlpha: Float,
    val glow: Float,
    val sparks: Int
)

private fun motionSampleLook(style: MotionStyle): MotionSampleLook = when (style) {
    MotionStyle.INSTANT -> MotionSampleLook(trailReach = 0f, trailAlpha = 0f, glow = 0f, sparks = 0)
    MotionStyle.SMOOTH -> MotionSampleLook(trailReach = 0.10f, trailAlpha = 0.36f, glow = 0.5f, sparks = 6)
    MotionStyle.SNAPPY -> MotionSampleLook(trailReach = 0.07f, trailAlpha = 0.30f, glow = 0.4f, sparks = 5)
    MotionStyle.CHILL -> MotionSampleLook(trailReach = 0.18f, trailAlpha = 0.52f, glow = 0.85f, sparks = 8)
    MotionStyle.FLOATY -> MotionSampleLook(trailReach = 0.24f, trailAlpha = 0.58f, glow = 0.95f, sparks = 8)
    MotionStyle.DREAMY -> MotionSampleLook(trailReach = 0.30f, trailAlpha = 0.62f, glow = 1f, sparks = 9)
}

internal fun motionDescription(style: MotionStyle): String = when (style) {
    MotionStyle.INSTANT ->
        "No movement at all: screen changes, sheets and presses land where they end. " +
            "Long titles stay still and ellipsize."
    MotionStyle.SMOOTH ->
        "Clean and controlled: the flight lands on its pad and the press settles " +
            "with no overshoot."
    MotionStyle.SNAPPY ->
        "Quicker than Smooth with the same clean landing - for readers who want the " +
            "app to feel immediate but not abrupt."
    MotionStyle.CHILL ->
        "The full expressive physics: the piece springs past the pad and the press " +
            "bounces back with it."
    MotionStyle.FLOATY ->
        "Slow and buoyant: a low spring makes the flight drift past the pad and " +
            "settle softly."
    MotionStyle.DREAMY ->
        "The softest setting: very slow, very gentle travel with barely any bounce."
}
