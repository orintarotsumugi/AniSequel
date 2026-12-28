package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.ui.components.detail.CoverFlightVisuals
import com.anisequel.ui.components.detail.coverFlightCurveFor
import com.anisequel.ui.components.detail.coverFlightEdgeBlurPx
import com.anisequel.ui.components.detail.coverFlightTrail
import com.anisequel.ui.components.detail.coverFlightVisuals
import com.anisequel.ui.components.detail.coverTravelBounds
import com.anisequel.ui.components.detail.flightShape
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.rememberIsResumed
import kotlin.math.PI
import kotlin.math.sin

/**
 * The live cover-flight preview in Motion studio.
 *
 * It is the real flight, not a drawing of one: the same [coverTravelBounds]
 * measurement, [coverFlightTrail] wake, [flightShape] morph, 3D layer transform,
 * [coverFlightEdgeBlurPx] blur and [coverFlightVisuals] fold/bloom the card-to-page
 * and viewer flights use, reading the draft [MotionStudioSettings] the sliders are
 * editing. A preview assembled from its own math would be free to look better than
 * the thing it advertises; sharing every modifier is what makes the number in the
 * editor the frame in the app.
 *
 * The copy is a locally drawn gradient instead of a network poster: the flight is
 * about geometry and light, and a preview that waited on an image request would
 * fail offline or before the first byte arrived. Tapping replays the one-shot
 * spring ([ExpressiveMotion.SettleSpatial]), and the whole preview stays gated on
 * [rememberIsResumed] so a backgrounded screen is not spending its one play on a
 * lock screen. Changing a draft while it is at rest parks the copy mid-flight so
 * the slider moves the shape under the thumb; releasing replays from take-off.
 */
@Composable
internal fun CoverFlightPreview(
    settings: MotionStudioSettings,
    run: Int,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resumed = rememberIsResumed()
    val visuals = remember(settings) { CoverFlightVisuals.from(settings) }
    val curve = remember(settings, run) {
        coverFlightCurveFor(settings, seed = 17 + run * 7919)
    }
    val progress = remember { Animatable(0.55f) }

    LaunchedEffect(run, resumed) {
        if (!resumed) {
            progress.snapTo(0.55f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, ExpressiveMotion.SettleSpatial)
    }
    // A draft change while the copy is resting (a slider being dragged) snaps it
    // back to the middle of the flight, where every curve and smoothness effect is
    // at its strongest. A running replay is left alone so committing a value does
    // not shorten the animation the release just asked to see.
    LaunchedEffect(settings) {
        if (!progress.isRunning) progress.snapTo(0.55f)
    }

    val scheme = MaterialTheme.colorScheme
    val tint = scheme.primary
    val coverBrush = remember(scheme.primary, scheme.tertiary, scheme.secondary) {
        Brush.linearGradient(
            colors = listOf(
                scheme.primary,
                scheme.tertiary,
                scheme.secondary
            )
        )
    }
    val stageShape = MaterialTheme.shapes.large
    val originShape = RoundedCornerShape(10.dp)
    val targetShape = RoundedCornerShape(18.dp)

    Surface(
        shape = stageShape,
        color = scheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .clip(stageShape)
            .clickable(
                role = Role.Button,
                onClickLabel = "Replay the cover flight"
            ) { onReplay() }
            .testTag("motion_studio_cover_preview")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        ) {
            val localDensity = LocalDensity.current
            val stageW = with(localDensity) { maxWidth.toPx() }
            val stageH = with(localDensity) { maxHeight.toPx() }
            val originW = (stageW * 0.18f).coerceAtLeast(1f)
            val originH = originW * 1.42f
            val originRect = Rect(
                left = stageW * 0.10f,
                top = (stageH - originH) / 2f,
                right = stageW * 0.10f + originW,
                bottom = (stageH - originH) / 2f + originH
            )
            val targetW = minOf(stageW * 0.40f, stageH * 0.72f / 1.42f)
                .coerceAtLeast(1f)
            val targetH = targetW * 1.42f
            val targetRect = Rect(
                left = (stageW - targetW) / 2f,
                top = (stageH - targetH) / 2f,
                right = (stageW + targetW) / 2f,
                bottom = (stageH + targetH) / 2f
            )
            val originCornerPx = with(localDensity) { 10.dp.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .coverTravelBounds(
                        origin = originRect,
                        target = targetRect,
                        progress = { progress.value },
                        curve = curve
                    )
                    .coverFlightTrail(
                        origin = originRect,
                        target = targetRect,
                        progress = { progress.value },
                        curve = curve,
                        color = tint,
                        startShape = originShape,
                        startCornerPx = originCornerPx,
                        targetShape = targetShape,
                        enabled = true,
                        trailStrength = visuals.trailStrength
                    )
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        val scale = curve.scaleAt(p)
                        scaleX = scale
                        scaleY = scale
                        rotationX = curve.pitchAt(p)
                        rotationY = curve.yawAt(p)
                        rotationZ = curve.rotationAt(p)
                        cameraDistance = 16f * density
                        shadowElevation =
                            12.dp.toPx() * sin(PI * p).toFloat() * visuals.shadowStrength
                        ambientShadowColor = tint
                        spotShadowColor = Color.Black
                        val blur = coverFlightEdgeBlurPx(visuals.edgeBlur, p, density)
                        renderEffect = if (blur > 0f) {
                            BlurEffect(blur, blur, TileMode.Clamp)
                        } else {
                            null
                        }
                        shape = flightShape(originShape, originCornerPx, targetShape, p)
                        clip = true
                    }
                    .background(coverBrush)
                    .coverFlightVisuals(
                        progress = { progress.value },
                        visuals = visuals,
                        bloomColor = tint
                    )
                    .testTag("motion_studio_flight_copy")
            )
        }
    }
}
