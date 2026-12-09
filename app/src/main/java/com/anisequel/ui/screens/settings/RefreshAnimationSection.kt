package com.anisequel.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.data.repository.ThemePreferences
import com.anisequel.data.repository.ThemeSettings
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.refresh.RefreshAnimationRenderer
import com.anisequel.ui.components.rememberIsResumed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The pull-to-refresh figure picker, with a stage that plays the whole
 * gesture on the spot.
 *
 * A name is not a figure: "Cookie" and "Flower" read as two words for the
 * same blob until you watch one roll and the other open. So the sample above
 * the picker runs the *chosen* style's own renderer through the real
 * lifecycle - pull to the threshold, refresh, settle back - rather than a
 * copy of its drawing. What plays here is what every list in the app will
 * draw on the next pull, because both hosts call
 * [RefreshAnimationRenderer]; the motion sample one page over makes the
 * same promise for its springs.
 *
 * The stage is one-shot and replay-on-tap, never an infinite loop: a sample
 * that never stops is a screen that never settles, and leaving the page
 * disposes both the driver and the renderer's clock with it. Under
 * [MotionStyle.INSTANT] there is no travel to play, so the stage shows the
 * figure at rest-full and refreshing-briefly without pretending a spring
 * ran - the same still answer the loading indicator gives that style.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RefreshAnimationSection(
    themePreferences: ThemePreferences,
    settings: ThemeSettings,
    scope: CoroutineScope
) {
    val selected = settings.refreshAnimationStyle
    SectionCard(
        title = "Pull to refresh",
        icon = AppVectorIcons.Refresh,
        subtitle = "The figure every list refreshes with",
        iconContainer = MaterialTheme.colorScheme.secondaryContainer,
        iconContent = MaterialTheme.colorScheme.onSecondaryContainer,
        iconShape = expressiveShape(ExpressiveShapes.cookie)
    ) {
        RefreshAnimationPreview(style = selected)
        Spacer(modifier = Modifier.height(10.dp))

        // A wrapping row for the reason the motion picker's is: a scrolling
        // row hides styles off the right edge on a phone, and "Pixel Dog was
        // removed" is the bug report that follows. Seven styles at chip
        // width wrap to two or three rows - all of them visible at once.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("refresh_animation_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RefreshAnimationStyle.entries.forEach { style ->
                SettingsChoiceChip(
                    label = style.displayName,
                    selected = style == selected,
                    glyph = {
                        // The figure itself at rest, not a stand-in glyph: a
                        // chip promising a cat must draw the cat the pill
                        // will. Progress is pinned at the threshold so every
                        // figure shows its arrived form, and there is no
                        // refreshing clock in a chip.
                        RefreshAnimationRenderer(
                            style = style,
                            progress = { 1f },
                            refreshing = { false },
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        if (style != selected) {
                            scope.launch { themePreferences.setRefreshAnimationStyle(style) }
                        }
                    },
                    testTag = "refresh_style_${style.storageValue}",
                    onClickLabel = "Use the ${style.displayName} pull-to-refresh animation"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Crossfade(
            targetState = selected,
            animationSpec = ExpressiveMotion.FastEffects,
            label = "refresh_animation_description"
        ) { style ->
            Text(
                text = style.blurb,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * One stage that plays pull, refresh and settle for [style].
 *
 * The driver is one [Animatable] for the pull and one boolean for the
 * refreshing leg, sequenced pull -> hold-refreshing -> release. Both are
 * read by the renderer behind lambdas, so the stage's frame-by-frame work
 * stays in the draw pass. The pill's own travel (parked above its place at
 * rest, seated at the threshold) is read in its `graphicsLayer`, mirroring
 * the real indicator's arithmetic at stage scale.
 */
@Composable
internal fun RefreshAnimationPreview(style: RefreshAnimationStyle) {
    var replay by remember(style) { mutableIntStateOf(0) }
    val pull = remember(style) { Animatable(0f) }
    var refreshing by remember(style) { mutableStateOf(false) }
    val resumed = rememberIsResumed()
    val instant = ExpressiveMotion.speed == MotionStyle.INSTANT

    LaunchedEffect(style, replay, resumed, instant) {
        if (!resumed) return@LaunchedEffect
        try {
            refreshing = false
            pull.snapTo(0f)
            if (instant) {
                // No travel to show: arrive, refresh briefly, leave. The
                // pauses keep the sequence legible as three states instead
                // of one frame flashing all of them.
                delay(PREVIEW_REST_MILLIS)
                pull.snapTo(1f)
                refreshing = true
                delay(PREVIEW_REFRESH_MILLIS)
                refreshing = false
                pull.snapTo(0f)
            } else {
                // The shared spatial tokens, not a copy of their numbers -
                // the same rule the motion sample states for its springs.
                pull.animateTo(1f, ExpressiveMotion.DefaultSpatial)
                refreshing = true
                delay(PREVIEW_REFRESH_MILLIS)
                refreshing = false
                pull.animateTo(0f, ExpressiveMotion.DefaultSpatial)
            }
        } finally {
            // A page left mid-playback cancels this effect; leaving the
            // driver parked at "refreshing" would hand the next entry a
            // stage already spinning before its first frame.
            refreshing = false
            if (pull.value != 0f) pull.snapTo(0f)
        }
    }

    val parkedPx = with(LocalDensity.current) { PREVIEW_TRAVEL.dp.toPx() }
    val skeleton = MaterialTheme.colorScheme.surfaceContainerHighest
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClickLabel = "Replay the ${style.displayName} preview") {
                replay++
            }
            .testTag("refresh_animation_preview")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        // Read in the draw phase: the pill's ride down is the
                        // pull's own progress, and a layout read would
                        // recompose the stage every frame of it.
                        val fraction = pull.value.coerceIn(0f, 1f)
                        translationY = (fraction - 1f) * parkedPx
                        alpha = when {
                            refreshing -> 1f
                            fraction <= 0f -> 0f
                            fraction < 0.25f -> fraction / 0.25f
                            else -> 1f
                        }
                    }
                    .size(48.dp)
                    .shadow(elevation = 4.dp, shape = CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                RefreshAnimationRenderer(
                    style = style,
                    progress = { pull.value },
                    refreshing = { refreshing },
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Two skeleton rows under the pill: enough of a list to read as
            // "the content this would pull", without pretending to be one.
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(12.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(skeleton)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.52f)
                    .height(12.dp)
                    .clip(ExpressiveShapes.pill)
                    .background(skeleton)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Tap to replay · ${style.displayName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private const val PREVIEW_TRAVEL = 28
private const val PREVIEW_REST_MILLIS = 350L
private const val PREVIEW_REFRESH_MILLIS = 1_250L
