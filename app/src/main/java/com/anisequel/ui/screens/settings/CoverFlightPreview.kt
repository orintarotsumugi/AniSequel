package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.detail.CoverFlightVisuals
import com.anisequel.ui.components.detail.coverFlightCurveFor
import com.anisequel.ui.components.detail.coverFlightEdgeBlurPx
import com.anisequel.ui.components.detail.coverFlightTrail
import com.anisequel.ui.components.detail.coverFlightVisuals
import com.anisequel.ui.components.detail.coverTravelBounds
import com.anisequel.ui.components.detail.coverTravelRect
import com.anisequel.ui.components.detail.flightShape
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.PageMotionTokens
import com.anisequel.ui.components.rememberBoundSliderState
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.AniSequelTheme
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.roundToInt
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
 * The scene is deliberately readable rather than abstract: a Library card on the
 * left, an Info page opening on the right, and a dashed path between them. The
 * cover is the reader's first list cover when Settings has one to hand, drawn over
 * the locally painted fallback. The fallback stays underneath instead of being
 * replaced: a preview that waited on a network request, or went blank offline,
 * would fail at the one job it has. No cover is invented when the list has none.
 *
 * Reactivity is the other half of the fix. Any draft edit - while the finger is
 * still on a slider - cancels a running replay and parks the copy mid-flight at
 * 0.55, where the bow, tilt, trail, blur, bloom and fold are all at their strongest
 * so the change is visible under the thumb. A committed change bumps [run], which
 * replays 0 -> 1 with [PageMotionTokens.settleSpatial] built from the draft's own
 * stiffness/bounce. The scrubber hands the same frames to the reader directly: a
 * drag freezes the flight at that progress until the next replay, and draft edits
 * keep updating the held frame instead of restarting the animation.
 */
@Composable
internal fun CoverFlightPreview(
    settings: MotionStudioSettings,
    run: Int,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    coverTitle: String? = null
) {
    val resumed = rememberIsResumed()
    val visuals = remember(settings) { CoverFlightVisuals.from(settings) }
    val curve = remember(settings, run) {
        coverFlightCurveFor(settings, seed = 17 + run * 7919)
    }
    val progress = remember { Animatable(0.55f) }
    // Frame hold state. Tied to the run it was scrubbed on, so the next Replay
    // (whether from the button, the stage or a committed setting) drops the hold
    // without needing a state write inside the animation collector.
    var heldRun by remember { mutableIntStateOf(-1) }
    var heldFrame by remember { mutableFloatStateOf(0.55f) }
    val holdingFrame = heldRun == run
    val frame: () -> Float = {
        if (heldRun == run) heldFrame else progress.value
    }

    // rememberUpdatedState so the long-lived snapshotFlow below observes new draft
    // values and new run counters instead of the values captured at first launch.
    val latestSettings by rememberUpdatedState(settings)
    val latestRun by rememberUpdatedState(run)

    LaunchedEffect(resumed) {
        if (!resumed) {
            progress.snapTo(0.55f)
            return@LaunchedEffect
        }
        var lastRun = latestRun
        var first = true
        snapshotFlow {
            Triple(
                latestSettings,
                latestRun,
                if (heldRun == latestRun) heldFrame else null
            )
        }.collectLatest { (current, currentRun, held) ->
            if (first || currentRun != lastRun) {
                first = false
                lastRun = currentRun
                progress.snapTo(0f)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = PageMotionTokens.settleSpatial(current)
                )
            } else if (held != null) {
                // Scrubbing: collectLatest cancels any running animation and the
                // draw lambdas read heldFrame directly until the next run.
            } else {
                // Draft edit (typically a drag in progress): cancel the replay
                // and park where every curve and smoothness effect is strongest.
                // Commit bumps run, which takes the replay branch above.
                progress.snapTo(0.55f)
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    val tint = scheme.primary
    val stageShape = MaterialTheme.shapes.large
    val originShape = RoundedCornerShape(10.dp)
    val targetShape = RoundedCornerShape(18.dp)
    val resolvedTitle = coverTitle ?: "Cover"

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = stageShape,
            color = scheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .clip(stageShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Replay opening the Info page cover flight"
                ) { onReplay() }
                .testTag("motion_studio_cover_preview")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(286.dp)
            ) {
                val localDensity = LocalDensity.current
                val stageW = with(localDensity) { maxWidth.toPx() }
                val stageH = with(localDensity) { maxHeight.toPx() }

                // Library card origin: left side, centred slightly low.
                val originW = minOf(stageW * 0.20f, stageH * 0.42f / 1.42f)
                    .coerceAtLeast(1f)
                val originH = originW * 1.42f
                val originLeft = stageW * 0.06f
                val originTop = stageH * 0.50f - originH / 2f
                val originRect = Rect(
                    left = originLeft,
                    top = originTop,
                    right = originLeft + originW,
                    bottom = originTop + originH
                )

                // Info page panel, with its hero frame as the landing rectangle.
                val infoLeft = stageW * 0.34f
                val infoTop = stageH * 0.08f
                val infoRight = stageW * 0.96f
                val infoBottom = stageH * 0.94f
                val infoRect = Rect(infoLeft, infoTop, infoRight, infoBottom)
                val targetW = minOf(
                    (infoRight - infoLeft) * 0.34f,
                    (infoBottom - infoTop) * 0.42f / 1.42f
                ).coerceAtLeast(1f)
                val targetH = targetW * 1.42f
                val targetCenterX = (infoLeft + infoRight) / 2f
                val targetTop = infoTop + (infoBottom - infoTop) * 0.20f
                val targetRect = Rect(
                    left = targetCenterX - targetW / 2f,
                    top = targetTop,
                    right = targetCenterX + targetW / 2f,
                    bottom = targetTop + targetH
                )

                // The Library card surface behind the pressed cover, plus a strip
                // under it for the title lines the real card carries.
                val pad = with(localDensity) { 8.dp.toPx() }
                val cardRect = Rect(
                    left = originRect.left - pad,
                    top = originRect.top - pad,
                    right = originRect.right + pad,
                    bottom = originRect.bottom + pad + with(localDensity) { 24.dp.toPx() }
                )
                val originCornerPx = with(localDensity) { 10.dp.toPx() }

                // A soft page background rather than flat grey, so the two mini pages
                // and the flying cover read as layers over the app.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    scheme.surfaceContainerHigh,
                                    scheme.surfaceContainer
                                )
                            )
                        )
                )

                // The Info page opens behind the flight: it slides in slightly and
                // fades up with the flight progress, so p=1 is the page the cover
                // lands on. The panel is clipped; the hero placeholder is separate so
                // it can sit exactly at targetRect.
                InfoPageMini(
                    panel = infoRect,
                    progress = frame,
                    modifier = Modifier.testTag("motion_studio_info_page")
                )
                HeroPlaceholder(
                    rect = targetRect,
                    progress = frame,
                    shape = targetShape,
                    coverUrl = coverUrl,
                    coverTitle = resolvedTitle,
                    modifier = Modifier.testTag("motion_studio_info_hero")
                )

                LibraryCardMini(
                    card = cardRect,
                    cover = originRect,
                    modifier = Modifier.testTag("motion_studio_library_card")
                )

                // The path guide: sampled from the real coverTravelRect so curve edits
                // bend the dashed line itself, not just the copy. Drawn behind the
                // copy over the two pages.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val guide = Path()
                            for (index in 0..48) {
                                val p = index / 48f
                                val centre = coverTravelRect(originRect, targetRect, p, curve).center
                                if (index == 0) {
                                    guide.moveTo(centre.x, centre.y)
                                } else {
                                    guide.lineTo(centre.x, centre.y)
                                }
                            }
                            drawPath(
                                path = guide,
                                color = tint.copy(alpha = 0.42f),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(7.dp.toPx(), 5.dp.toPx())
                                    ),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                                )
                            )
                            drawRect(
                                color = tint.copy(alpha = 0.55f),
                                topLeft = Offset(originRect.left, originRect.top),
                                size = originRect.size,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                            drawRect(
                                color = tint.copy(alpha = 0.55f),
                                topLeft = Offset(targetRect.left, targetRect.top),
                                size = targetRect.size,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                )

                // The real flying copy.
                Box(
                    modifier = Modifier
                        .coverTravelBounds(
                            origin = originRect,
                            target = targetRect,
                            progress = frame,
                            curve = curve
                        )
                        .coverFlightTrail(
                            origin = originRect,
                            target = targetRect,
                            progress = frame,
                            curve = curve,
                            color = tint,
                            startShape = originShape,
                            startCornerPx = originCornerPx,
                            targetShape = targetShape,
                            enabled = true,
                            trailStrength = visuals.trailStrength
                        )
                        .graphicsLayer {
                            val p = frame().coerceIn(0f, 1f)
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
                        .background(tint)
                        .coverFlightVisuals(
                            progress = frame,
                            visuals = visuals,
                            bloomColor = tint
                        )
                        .testTag("motion_studio_flight_copy")
                ) {
                    PreviewCover(
                        coverUrl = coverUrl,
                        title = resolvedTitle,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Explicit scene caption: the preview is the title page opening, not a
                // generic cover moving between two boxes.
                Surface(
                    shape = ExpressiveShapes.pill,
                    color = scheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, AniSequelTheme.emphasis.divider),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 12.dp)
                        .testTag("motion_studio_cover_caption")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppVectorIcons.Info,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Opening the Info page",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface
                        )
                    }
                }

                // A tiny "Library" tag above the origin card makes the source clear
                // even when the copy has already left it.
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                cardRect.left.roundToInt(),
                                (cardRect.top - 18.dp.toPx()).roundToInt()
                            )
                        }
                        .testTag("motion_studio_library_label")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        FlightFrameScrubber(
            frame = if (holdingFrame) heldFrame else 0.55f,
            holding = holdingFrame,
            onFrameChange = { value ->
                heldRun = run
                heldFrame = value
            }
        )
    }
}

/**
 * Freezes the preview at one frame of the flight.
 *
 * The slider is a hold control rather than a live progress bar: reading the
 * running [Animatable] into composition would recompose the stage every frame,
 * and a scrubber that chased the animation would fight the finger holding it.
 * The thumb stays at the held frame (the midpoint while idle) and only the draw
 * lambdas read it, so inspecting the curve at its peak costs one drag, not a
 * replay race against the spring.
 */
@Composable
private fun FlightFrameScrubber(
    frame: Float,
    holding: Boolean,
    onFrameChange: (Float) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (holding) "Holding frame" else "Scrub the flight",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface
            )
            Text(
                text = if (holding) {
                    "${(frame * 100f).roundToInt()}% · tap Replay to fly"
                } else {
                    "Drag to inspect any frame"
                },
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
        Slider(
            state = rememberBoundSliderState(value = frame, trackRange = 0f..1f),
            onValueChange = onFrameChange,
            onValueChangeFinished = {},
            modifier = Modifier
                .fillMaxWidth()
                .testTag("motion_studio_cover_scrub")
        )
    }
}

/** The miniature Info page the flight lands on. */
@Composable
private fun InfoPageMini(
    panel: Rect,
    progress: () -> Float,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val borderColor = AniSequelTheme.emphasis.divider
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset { IntOffset(panel.left.roundToInt(), panel.top.roundToInt()) }
            .size(with(density) { panel.width.toDp() }, with(density) { panel.height.toDp() })
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                alpha = 0.15f + 0.85f * p
                translationX = (1f - p) * 18.dp.toPx()
            }
            .clip(MaterialTheme.shapes.large)
            .background(scheme.surface)
            .drawBehind {
                drawRect(
                    color = borderColor,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Info,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Info",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Status, updates and about",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            // Two placeholder rows below the hero area: enough to read as a page
            // without competing with the flying artwork.
            PreviewTextLine(widthFraction = 0.72f)
            Spacer(modifier = Modifier.height(7.dp))
            PreviewTextLine(widthFraction = 0.5f)
            Spacer(modifier = Modifier.height(7.dp))
            PreviewTextLine(widthFraction = 0.62f)
        }
    }
}

@Composable
private fun PreviewTextLine(widthFraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f))
    )
}

/** The hero frame already on the Info page, fading in as the copy lands on it. */
@Composable
private fun HeroPlaceholder(
    rect: Rect,
    progress: () -> Float,
    shape: RoundedCornerShape,
    coverUrl: String?,
    coverTitle: String,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                alpha = p
                translationX = (1f - p) * 18.dp.toPx()
            }
            .clip(shape)
    ) {
        PreviewCover(
            coverUrl = coverUrl,
            title = coverTitle,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** The Library card the flight starts from, with the cover's slot left behind. */
@Composable
private fun LibraryCardMini(
    card: Rect,
    cover: Rect,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val borderColor = AniSequelTheme.emphasis.divider
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset { IntOffset(card.left.roundToInt(), card.top.roundToInt()) }
            .size(with(density) { card.width.toDp() }, with(density) { card.height.toDp() })
            .clip(MaterialTheme.shapes.medium)
            .background(scheme.surface)
            .drawBehind {
                drawRect(
                    color = borderColor,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
    ) {
        // The empty cover slot the copy took off from.
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (cover.left - card.left).roundToInt(),
                        (cover.top - card.top).roundToInt()
                    )
                }
                .size(
                    with(density) { cover.width.toDp() },
                    with(density) { cover.height.toDp() }
                )
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.primary.copy(alpha = 0.10f))
        )
        // Two short title lines under the cover slot.
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset {
                    IntOffset(
                        (cover.left - card.left).roundToInt(),
                        0
                    )
                }
                .width(with(density) { cover.width.toDp() })
                .padding(bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PreviewTextLine(widthFraction = 0.85f)
            PreviewTextLine(widthFraction = 0.55f)
        }
    }
}

/**
 * The reader's cover over the locally painted fallback.
 *
 * Coil draws nothing when a request fails, so the painted artwork underneath
 * remains the offline and empty-list state; the two layers share one clip and
 * travel through the same flight transforms. No sample title or cover URL is
 * invented here - Settings passes the first cover from the list the reader
 * already has, and the fallback reads as artwork without pretending to be one.
 */
@Composable
private fun PreviewCover(
    coverUrl: String?,
    title: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        CoverArtwork(
            modifier = Modifier.matchParentSize(),
            title = title
        )
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/**
 * The cover artwork fallback used by the flying copy and its Info-page hand-off.
 *
 * Drawn locally with the theme's primary/tertiary/secondary gradient and a
 * couple of soft geometry marks. It is not trying to be a real poster; it is
 * trying to have edges, light and a title so the flight's morph, blur, trail and
 * fold are visible on something that reads as artwork when no list cover exists.
 */
@Composable
private fun CoverArtwork(
    modifier: Modifier = Modifier,
    title: String
) {
    val scheme = MaterialTheme.colorScheme
    val brush = remember(scheme.primary, scheme.tertiary, scheme.secondary) {
        Brush.linearGradient(
            colors = listOf(scheme.primary, scheme.tertiary, scheme.secondary)
        )
    }
    Box(modifier = modifier.background(brush)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.18f),
                        radius = size.minDimension * 0.42f,
                        center = Offset(size.width * 0.80f, size.height * 0.20f)
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.12f),
                        radius = size.minDimension * 0.55f,
                        center = Offset(size.width * 0.10f, size.height * 0.94f)
                    )
                    val band = Path().apply {
                        moveTo(0f, size.height * 0.64f)
                        lineTo(size.width, size.height * 0.34f)
                        lineTo(size.width, size.height * 0.48f)
                        lineTo(0f, size.height * 0.78f)
                        close()
                    }
                    drawPath(band, Color.White.copy(alpha = 0.10f))
                }
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
        )
    }
}
