package com.anisequel.ui.components.refresh

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationEndReason
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.graphics.shapes.Morph
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.anisequel.data.repository.CustomRefreshGifStore
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.domain.ui.shouldPlayCustomGif
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.writeSilhouette
import com.anisequel.ui.components.rememberIsResumed
import com.anisequel.ui.theme.LocalCustomRefreshGif
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Draws the chosen pull-to-refresh figure itself - no pill, no list, no
 * gesture. [AniSequelPullToRefreshBox] puts it over a real list; the Settings
 * preview puts it on a stage. One drawing, two hosts, so the preview cannot
 * promise a figure the indicator does not draw (the same rule the motion
 * sample states for its springs).
 *
 * ## Why the inputs are lambdas read in the draw phase
 *
 * Pull progress changes every frame of a pull. Read in composition it would
 * recompose this figure - and everything sharing its parent - per frame;
 * read in `Canvas`'s draw block it invalidates only the draw pass, which is
 * the pass that consumes it. The caller hands over `state.distanceFraction`
 * (or a preview's `Animatable`) behind a lambda for exactly that reason, the
 * same shape `WavyProgressBar`'s progress lambda already uses. The refresh
 * clock is passed the same way: see [RefreshClock].
 *
 * ## One reading of the pull, one Material 3 clock
 *
 * All figures get their pull reading from `RefreshFigureMotion`, and while a
 * refresh runs their rotation follows Material 3's `LoadingIndicator`: a
 * spring morph step every 650ms (a quarter turn wound on per completed step)
 * over a continuous 4,666ms global rotation. [AnimatedRefreshFigure] is that
 * clock; [StaticRefreshFigure] is the zero clock, used at rest and under
 * Instant motion.
 *
 * ## The spin is a branch, not a conditional clock
 *
 * While a refresh runs, the figures turn. That phase comes from a
 * `rememberInfiniteTransition` plus the step coroutine, and a transition
 * cannot be started conditionally inside one composable - the composition
 * shape would change whenever the refresh toggles. So this is two
 * composables, [StaticRefreshFigure] and [AnimatedRefreshFigure], chosen at
 * this level, exactly as the empty orb splits its still and morphing forms:
 * heading for the background or picking Instant motion swaps the animated
 * branch for the static one and *deallocates* the clock instead of pausing
 * work nobody can see. The static branch still reads pull progress, so a pull
 * under Instant motion moves the figure with the finger and stops dead at
 * rest - which is what Instant means everywhere else in the app.
 *
 * [refreshing] is read in composition only to pick the branch; a toggle is
 * one recomposition of a 36dp figure, not a per-frame cost.
 */
@Composable
fun RefreshAnimationRenderer(
    style: RefreshAnimationStyle,
    progress: () -> Float,
    refreshing: () -> Boolean,
    modifier: Modifier = Modifier,
    customGifScale: Float? = null,
    customGifRetryKey: Int = 0,
    customGifPlaybackEnabled: Boolean = true,
    onCustomGifLoadState: ((RefreshGifLoadState) -> Unit)? = null,
    /**
     * A pose this figure is drawn at and never leaves, for a caller that only
     * wants the arrived shape as a picture - a picker chip's glyph.
     *
     * It buys the draw-phase cache [SilhouetteCache] explains, which is what
     * stops the chips' silhouettes being rebuilt on every frame of a scroll.
     * Null means "follow the pull", which is what every indicator wants.
     */
    stillPose: Float? = null
) {
    // Read unconditionally, before the branch below: `rememberIsResumed`
    // owns remembered state, and a `remember` reached only when the
    // short-circuit lets it through changes the composition shape between
    // refreshes. The gate is a value, never a conditional call.
    val resumed = rememberIsResumed()
    val hostView = LocalView.current
    var visibleInWindow by remember { mutableStateOf(false) }
    val visibilityModifier = Modifier.onGloballyPositioned { coordinates ->
        if (!coordinates.isAttached || hostView.width <= 0 || hostView.height <= 0) {
            return@onGloballyPositioned
        }
        val bounds = coordinates.boundsInWindow()
        val visible = bounds.right > 0f &&
            bounds.left < hostView.width &&
            bounds.bottom > 0f &&
            bounds.top < hostView.height
        if (visibleInWindow != visible) visibleInWindow = visible
    }
    val isRefreshing = stillPose == null && refreshing()
    val accessibilityModifier = if (stillPose == null) {
        Modifier.semantics {
            contentDescription = if (isRefreshing) "Refreshing" else "Pull down to refresh"
        }
    } else {
        Modifier
    }
    val visibleModifier = modifier.then(visibilityModifier).then(accessibilityModifier)
    if (stillPose != null) {
        // Every still caller - the picker's chips - comes here first,
        // including the custom-GIF chip.
        //
        // A GIF has no still pose of its own, so its chip wears the morph
        // silhouette every GIF fallback already uses, which is the figure the
        // pill shows until the GIF is ready.
        RefreshFigureCanvas(
            style = if (style == RefreshAnimationStyle.CUSTOM_GIF) {
                RefreshAnimationStyle.MORPH
            } else {
                style
            },
            progress = { stillPose },
            refreshing = { false },
            clock = StillClock,
            modifier = visibleModifier,
            stillPose = stillPose
        )
        return
    }
    if (style == RefreshAnimationStyle.CUSTOM_GIF) {
        CustomRefreshGifOrFallback(
            progress = progress,
            refreshing = refreshing,
            visibleModifier = visibleModifier,
            customGifScale = customGifScale,
            customGifRetryKey = customGifRetryKey,
            customGifPlaybackEnabled = customGifPlaybackEnabled,
            onCustomGifLoadState = onCustomGifLoadState,
            resumed = resumed
        )
        return
    }
    val animated = refreshing() &&
        ExpressiveMotion.speed != MotionStyle.INSTANT &&
        resumed &&
        visibleInWindow
    if (animated) {
        AnimatedRefreshFigure(style, progress, refreshing, visibleModifier)
    } else {
        StaticRefreshFigure(style, progress, refreshing, visibleModifier)
    }
}

/**
 * The custom-GIF branch of [RefreshAnimationRenderer].
 *
 * Kept out of the renderer so its three-way selection (no selection, paused,
 * playing) does not push the main composable over the complexity ceiling that
 * CodeFactor enforces. The null check stays beside the gate (not inside it) so
 * `selection` smart-casts for the figure; shouldPlayCustomGif owns the
 * resumed/instant half of the decision and its fallback matrix.
 */
@Composable
private fun CustomRefreshGifOrFallback(
    progress: () -> Float,
    refreshing: () -> Boolean,
    visibleModifier: Modifier,
    customGifScale: Float?,
    customGifRetryKey: Int,
    customGifPlaybackEnabled: Boolean,
    onCustomGifLoadState: ((RefreshGifLoadState) -> Unit)?,
    resumed: Boolean
) {
    val config = LocalCustomRefreshGif.current
    val selection = config.selection
    when {
        selection == null -> {
            ReportCustomRefreshGifLoadState(RefreshGifLoadState.NO_SELECTION, onCustomGifLoadState)
            StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, visibleModifier)
        }
        !customGifPlaybackEnabled || !shouldPlayCustomGif(
            selection = selection,
            resumed = resumed,
            instantMotion = ExpressiveMotion.speed == MotionStyle.INSTANT
        ) -> {
            ReportCustomRefreshGifLoadState(RefreshGifLoadState.PAUSED, onCustomGifLoadState)
            StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, visibleModifier)
        }
        else -> CustomRefreshGifFigure(
            selection = selection,
            userScale = customGifScale ?: config.scale,
            progress = progress,
            refreshing = refreshing,
            modifier = visibleModifier,
            retryKey = customGifRetryKey,
            onLoadState = onCustomGifLoadState
        )
    }
}

/**
 * The refreshing clock, read only inside `Canvas`'s draw block.
 *
 * Every member is a lambda over snapshot state rather than a value, for the
 * same reason [RefreshAnimationRenderer] takes `progress` as a lambda: a step
 * or a frame must invalidate the draw pass, not recompose the figure.
 */
internal data class RefreshClock(
    val pulseDegrees: () -> Float,
    val step: () -> Int,
    val stepProgress: () -> Float,
    val stepDegrees: () -> Float,
    val globalDegrees: () -> Float
)

/** The zero clock: no pulse, first step, no rotation. */
private val StillClock = RefreshClock(
    pulseDegrees = { 0f },
    step = { 0 },
    stepProgress = { 0f },
    stepDegrees = { 0f },
    globalDegrees = { 0f }
)

@Composable
private fun ReportCustomRefreshGifLoadState(
    loadState: RefreshGifLoadState,
    onLoadState: ((RefreshGifLoadState) -> Unit)?
) {
    val currentCallback by rememberUpdatedState(onLoadState)
    LaunchedEffect(loadState) {
        currentCallback?.invoke(loadState)
    }
}

@Composable
private fun StaticRefreshFigure(
    style: RefreshAnimationStyle,
    progress: () -> Float,
    refreshing: () -> Boolean,
    modifier: Modifier
) {
    RefreshFigureCanvas(style, progress, refreshing, StillClock, modifier)
}

/**
 * Material 3's loading-indicator clock, reproduced from the library's own
 * `LoadingIndicator`:
 *
 *  - the morph spring advances every [REFRESH_MORPH_INTERVAL_MILLIS] with
 *    `dampingRatio = 0.6f`, `stiffness = 200f`, `visibilityThreshold = 0.1f`;
 *  - a completed spring winds a quarter turn onto the step angle and resets
 *    the spring, leaving the total angle unchanged;
 *  - a global rotation turns once per [REFRESH_GLOBAL_ROTATION_MILLIS], linear;
 *  - the pulse clock runs one loop per [REFRESH_PULSE_MILLIS] for breathing,
 *    hopping and the heart's beat.
 *
 * The state values are read only through the [RefreshClock] lambdas, so the
 * per-frame writes invalidate the draw pass and not composition.
 */
@Composable
private fun AnimatedRefreshFigure(
    style: RefreshAnimationStyle,
    progress: () -> Float,
    refreshing: () -> Boolean,
    modifier: Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "refresh_figure_pulse")
    // The `State` itself, not a delegated read: reading `pulse` here, while
    // building the lambda below, subscribed this composable to every frame of
    // the loop. The canvas reads `.value` in its draw lambda, which is the
    // only place a frame of this clock should invalidate.
    val pulse = pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = ExpressiveMotion.linearLoop(REFRESH_PULSE_MILLIS.toInt()),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_figure_pulse_phase"
    )
    val morphProgress = remember { Animatable(0f) }
    val globalRotation = remember { Animatable(0f) }
    var step by remember { mutableIntStateOf(0) }
    var stepDegrees by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        launch {
            // Material's morph loop: launch the spring, wait the step
            // interval, then await it. The interval is the period of the
            // rhythm; the spring is short enough to finish inside it.
            while (isActive) {
                val deferred = async {
                    val result = morphProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = ExpressiveMotion.RefreshMorphSpatial
                    )
                    if (result.endReason == AnimationEndReason.Finished) {
                        step = (step + 1) % REFRESH_STEP_COUNT
                        stepDegrees = (stepDegrees + REFRESH_STEP_DEGREES) % 360f
                        morphProgress.snapTo(0f)
                    }
                }
                delay(REFRESH_MORPH_INTERVAL_MILLIS)
                deferred.await()
            }
        }
        launch {
            while (isActive) {
                globalRotation.snapTo(0f)
                globalRotation.animateTo(
                    targetValue = 360f,
                    animationSpec = ExpressiveMotion.linearLoop(
                        REFRESH_GLOBAL_ROTATION_MILLIS.toInt()
                    )
                )
            }
        }
    }

    RefreshFigureCanvas(
        style = style,
        progress = progress,
        refreshing = refreshing,
        clock = RefreshClock(
            pulseDegrees = { pulse.value },
            step = { step },
            stepProgress = { morphProgress.value },
            stepDegrees = { stepDegrees },
            globalDegrees = { globalRotation.value }
        ),
        modifier = modifier
    )
}

@Composable
private fun CustomRefreshGifFigure(
    selection: RefreshGifSelection,
    userScale: Float,
    progress: () -> Float,
    refreshing: () -> Boolean,
    modifier: Modifier,
    retryKey: Int,
    onLoadState: ((RefreshGifLoadState) -> Unit)?
) {
    val context = LocalContext.current
    var file by remember(selection, retryKey) { mutableStateOf<File?>(null) }
    var loadState by remember(selection, retryKey) {
        mutableStateOf(RefreshGifLoadState.LOADING)
    }

    LaunchedEffect(selection, retryKey) {
        loadState = RefreshGifLoadState.LOADING
        val resolved = CustomRefreshGifStore.resolveFile(context, selection)
        file = resolved
        if (resolved == null) loadState = RefreshGifLoadState.FAILED
    }
    ReportCustomRefreshGifLoadState(loadState, onLoadState)

    val resolvedFile = file
    if (loadState == RefreshGifLoadState.FAILED || resolvedFile == null) {
        StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, modifier)
        return
    }

    // Re-importing overwrites one path, and a path-only request served the
    // previous GIF from Coil's memory cache indefinitely. Length also
    // distinguishes same-tick replacements on filesystems with coarse mtimes.
    val version = resolvedFile.lastModified()
    val byteLength = resolvedFile.length()
    val request = remember(resolvedFile.absolutePath, version, byteLength) {
        ImageRequest.Builder(context)
            .data(resolvedFile)
            .memoryCacheKey("refresh-gif:${resolvedFile.absolutePath}:$version:$byteLength")
            .crossfade(false)
            .build()
    }
    var loaded by remember(resolvedFile.absolutePath, version, byteLength) { mutableStateOf(false) }
    val painter = rememberAsyncImagePainter(model = request)
    // Coil's `AsyncImage` callbacks run during composition, and these wrote
    // `loaded`/`loadState` while this same composition was reading `loadState`
    // to decide what to draw. Observe the painter state from an effect instead,
    // the way the cover flight's copy does, so the write lands after composition.
    val painterState = painter.state
    LaunchedEffect(painterState) {
        when (painterState) {
            is AsyncImagePainter.State.Loading -> loadState = RefreshGifLoadState.LOADING
            is AsyncImagePainter.State.Success -> {
                loaded = true
                loadState = RefreshGifLoadState.READY
            }
            is AsyncImagePainter.State.Error -> {
                loaded = false
                loadState = RefreshGifLoadState.FAILED
            }
            else -> Unit
        }
    }
    Box(modifier = modifier) {
        // The morph underneath until the GIF's first frame lands. Without
        // it the slot was empty for the whole decode - up to the preview's
        // entire refreshing leg for a large import - which read as "the
        // preview doesn't show my GIF" rather than "still loading". The
        // underlay drops as soon as the GIF draws, so transparent pixels
        // in a playing GIF never show the blob through them.
        if (!loaded) {
            StaticRefreshFigure(
                RefreshAnimationStyle.MORPH,
                progress,
                refreshing,
                Modifier.fillMaxSize()
            )
        }
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val pull = progress().coerceIn(0f, 1f)
                val eased = 1f - (1f - pull) * (1f - pull)
                val pullScale = if (refreshing()) 1f else 0.72f + 0.28f * eased
                val scale = userScale * pullScale
                scaleX = scale
                scaleY = scale
            }
        )
    }
}

/**
 * One canvas, one remembered [Path]/[Matrix]/bounds buffer for its life.
 *
 * The buffers are remembered rather than allocated in the draw block because
 * a pull redraws this figure every frame; allocating a path and matrix per
 * frame is the allocation the draw phase runs to avoid (the empty orb's
 * silhouette note records the same arithmetic). `writeSilhouette` rewinds
 * and rewrites the one path in place.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RefreshFigureCanvas(
    style: RefreshAnimationStyle,
    progress: () -> Float,
    refreshing: () -> Boolean,
    clock: RefreshClock,
    modifier: Modifier,
    stillPose: Float? = null
) {
    val accent = MaterialTheme.colorScheme.primary
    val detail = MaterialTheme.colorScheme.surface
    val highlight = MaterialTheme.colorScheme.tertiary
    val morph = remember(style) { morphFor(style) }
    // Keyed on the style, not remembered bare: the buffers hold an outline
    // written by `morph`, and `morph` is rebuilt when the style changes - so a
    // bare `remember` left a path written by the previous figure, and a draw
    // that had no reason to rewrite it would show the old shape. The style is
    // a key here for the same reason it is part of `SilhouetteCache`'s key.
    val path = remember(style) { Path() }
    val matrix = remember(style) { Matrix() }
    val bounds = remember(style) { FloatArray(4) }
    // Only a still pose can be cached: a pull's silhouette is a different
    // shape on every frame, so a cache there would save nothing and cost a
    // comparison. See `SilhouetteCache`.
    val stillCache = remember { SilhouetteCache() }
    val cache = if (stillPose != null) stillCache else null

    Canvas(modifier = modifier) {
        drawRefreshFigure(
            style = style,
            pull = stillPose ?: progress(),
            refreshing = stillPose == null && refreshing(),
            pulseDegrees = if (stillPose == null) clock.pulseDegrees() else 0f,
            step = if (stillPose == null) clock.step() else 0,
            stepProgress = if (stillPose == null) clock.stepProgress() else 0f,
            stepDegrees = if (stillPose == null) clock.stepDegrees() else 0f,
            globalDegrees = if (stillPose == null) clock.globalDegrees() else 0f,
            accent = accent,
            detail = detail,
            highlight = highlight,
            morph = morph,
            path = path,
            matrix = matrix,
            bounds = bounds,
            stillCache = cache
        )
    }
}

/**
 * Remembers the one expensive half of a still figure's drawing: the silhouette.
 *
 * ## The failure this exists for
 *
 * `Morph.writeSilhouette` turns the pull into a polygon outline - `toPath`,
 * `calculateBounds`, a matrix transform - and a Settings page draws a dozen of
 * these at once, one per figure chip. A `verticalScroll` column places and
 * draws its whole content on every frame of a scroll (there is no layer to
 * translate), so every scroll frame rebuilt the outlines from scratch, none
 * of which had changed. That is the frame time the picker was spending while
 * the reader's finger was on it.
 *
 * A still figure's outline depends on exactly two things - the box it is drawn
 * in and the pose - so those are what this compares. When they match, the
 * [Path] the canvas already holds is drawn again without being rewritten.
 * The marks over it stay per-frame: they are a handful of circles and lines,
 * and they read values that a moving pose does change.
 *
 * Only correct for a pose that does not change between draws. A caller with a
 * finger on the screen must not pass one, which is why the renderer takes a
 * `Float?` rather than a boolean.
 */
private class SilhouetteCache {
    private var width = Float.NaN
    private var height = Float.NaN
    private var pose = Float.NaN
    private var figure: RefreshAnimationStyle? = null

    /**
     * The style is part of the key: the path in the caller's canvas was
     * written from *this* figure's morph, and a recycled composable - the
     * picker's chips are positional siblings - could otherwise be handed the
     * previous chip's outline at the same size and pose and draw the wrong
     * figure, which is a bug no size or pose check can see.
     */
    fun holds(size: Size, outlinePose: Float, style: RefreshAnimationStyle): Boolean =
        width == size.width && height == size.height &&
            pose == outlinePose && figure == style

    fun put(size: Size, outlinePose: Float, style: RefreshAnimationStyle) {
        width = size.width
        height = size.height
        pose = outlinePose
        figure = style
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun morphFor(style: RefreshAnimationStyle): Morph? = when (style) {
    // The adjacent pair from Material's own loading-indicator sequence - the
    // same endpoints the empty orb morphs between, which are paired because
    // their curves map one to one. A fancier pairing (cookie into flower)
    // folds through itself mid-morph; the orb's note records that failure.
    RefreshAnimationStyle.MORPH -> Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst)
    // The library's own sun rather than a generic burst: "Sunny" is the
    // Expressive shape whose rays are drawn for a sun, and it is the one the
    // picker's chip tile wears too.
    RefreshAnimationStyle.SUNNY -> Morph(MaterialShapes.Sunny, MaterialShapes.Sunny)
    RefreshAnimationStyle.COOKIE -> Morph(MaterialShapes.Cookie4Sided, MaterialShapes.Cookie4Sided)
    RefreshAnimationStyle.FLOWER -> Morph(MaterialShapes.Flower, MaterialShapes.Flower)
    // Each one is its own Material shape silhouette and its own motion
    // (`FigureTempo`), so adding one here is half a figure and the other half
    // is its tempo and its mark - never a recolour.
    RefreshAnimationStyle.CLOVER -> Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Clover4Leaf)
    RefreshAnimationStyle.HEART -> Morph(MaterialShapes.Heart, MaterialShapes.Heart)
    RefreshAnimationStyle.GEM -> Morph(MaterialShapes.Gem, MaterialShapes.Gem)
    RefreshAnimationStyle.BOOM -> Morph(MaterialShapes.SoftBoom, MaterialShapes.SoftBoom)
    RefreshAnimationStyle.CLAMSHELL -> Morph(MaterialShapes.ClamShell, MaterialShapes.ClamShell)
    RefreshAnimationStyle.GHOST -> Morph(MaterialShapes.Ghostish, MaterialShapes.Ghostish)
    RefreshAnimationStyle.BUN -> Morph(MaterialShapes.Bun, MaterialShapes.Bun)
    RefreshAnimationStyle.PUFFY -> Morph(MaterialShapes.Puffy, MaterialShapes.Puffy)
    RefreshAnimationStyle.FAN -> Morph(MaterialShapes.Fan, MaterialShapes.Fan)
    RefreshAnimationStyle.ARCH -> Morph(MaterialShapes.Arch, MaterialShapes.Arch)
    RefreshAnimationStyle.CUSTOM_GIF -> null
}

/**
 * The one drawing routine, read entirely in the draw pass: [pull] is the
 * finger's share of the threshold (0 at rest, 1 at the trigger, past 1 on an
 * eager pull), the `*Degrees` / `stepProgress` values are the Material 3
 * loading-indicator clock.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun DrawScope.drawRefreshFigure(
    style: RefreshAnimationStyle,
    pull: Float,
    refreshing: Boolean,
    pulseDegrees: Float,
    step: Int,
    stepProgress: Float,
    stepDegrees: Float,
    globalDegrees: Float,
    accent: Color,
    detail: Color,
    highlight: Color,
    morph: Morph?,
    path: Path,
    matrix: Matrix,
    bounds: FloatArray,
    stillCache: SilhouetteCache? = null
) {
    val motion = refreshFigureMotion(
        pull = pull,
        refreshing = refreshing,
        pulseDegrees = pulseDegrees,
        step = step,
        stepProgress = stepProgress,
        stepDegrees = stepDegrees,
        globalDegrees = globalDegrees
    )
    // Nothing at all until the figure has somewhere to be.
    if (motion.approach <= 0f) return
    val centre = Offset(size.width / 2f, size.height / 2f)
    val activeMorph = morph ?: return
    val outlinePose = silhouetteProgress(style, motion)
    val silhouetteReady = stillCache?.holds(size, outlinePose, style) == true
    if (stillCache != null && !silhouetteReady) stillCache.put(size, outlinePose, style)
    drawFigureSilhouette(
        style,
        motion,
        accent,
        detail,
        highlight,
        activeMorph,
        path,
        matrix,
        bounds,
        centre,
        silhouetteReady = silhouetteReady
    )
}

/**
 * How far each silhouette style has grown by the time it is seated at the
 * line. Bigger shapes get smaller arrivals - a flower that doubled from a
 * dot would overshoot the pill it lives in - and none of them exceed 0.94,
 * because the silhouette is written at 0.94 of the canvas and the transform
 * must not push a petal past its own edge.
 */
private fun seatedScale(style: RefreshAnimationStyle): Float = when (style) {
    RefreshAnimationStyle.MORPH -> 0.9f
    RefreshAnimationStyle.SUNNY -> 0.9f
    RefreshAnimationStyle.COOKIE -> 0.92f
    RefreshAnimationStyle.FLOWER -> 0.94f
    RefreshAnimationStyle.CLOVER -> 0.94f
    RefreshAnimationStyle.HEART -> 0.92f
    RefreshAnimationStyle.GEM -> 0.9f
    RefreshAnimationStyle.BOOM -> 0.94f
    RefreshAnimationStyle.CLAMSHELL -> 0.92f
    RefreshAnimationStyle.GHOST -> 0.92f
    RefreshAnimationStyle.BUN -> 0.92f
    RefreshAnimationStyle.PUFFY -> 0.94f
    RefreshAnimationStyle.FAN -> 0.94f
    RefreshAnimationStyle.ARCH -> 0.9f
    RefreshAnimationStyle.CUSTOM_GIF -> 0.9f
}

/**
 * The shape, turned and grown, and the mark that sits on it.
 *
 * The mark is drawn in the *unrotated* frame so a rocking figure cannot spin
 * its own features, but it is still carried by the silhouette's *scale*: a
 * mark placed in canvas units stays where a full-size figure would have it
 * while the body is still a fraction of that, so for the first third of a pull
 * the cookie's chips sat out in the empty canvas around a cookie too small to
 * reach them. Before the scale was applied, the marks were drawn inside the
 * rotated frame instead: a cookie's chips rode round with it and slid outward
 * as it scaled, which made the rocking cookie look like it was coming apart.
 * Rotation out, scale in.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun DrawScope.drawFigureSilhouette(
    style: RefreshAnimationStyle,
    motion: RefreshFigureMotion,
    accent: Color,
    detail: Color,
    highlight: Color,
    morph: Morph,
    path: Path,
    matrix: Matrix,
    bounds: FloatArray,
    centre: Offset,
    /** The [path] already carries this pose, so it must not be rewritten. */
    silhouetteReady: Boolean
) {
    val tempo = FigureTempo.forStyle(style) ?: return
    val turn = figureTurns(motion, tempo)
    val degrees = turnsToDegrees(turn)
    // The style's own idle motion rides on top of the pull's arrival: a
    // breathing scale and, for a couple of styles, a small lift. Both are
    // exactly zero at rest, and both are transform-only, so the cached
    // silhouette stays valid underneath them.
    val scale = seatedScale(style) * motion.seated * figureScale(motion, tempo)
    val lift = figureLift(motion, tempo) * size.minDimension

    if (!silhouetteReady) {
        morph.writeSilhouette(
            progress = silhouetteProgress(style, motion),
            size = size,
            target = path,
            matrix = matrix,
            bounds = bounds,
            scaleFraction = 0.94f
        )
    }
    withTransform({
        translate(0f, -lift)
        rotate(degrees, centre)
        scale(scale, scale, centre)
    }) {
        drawPath(path, accent)
        // A light inner edge gives the small M3 silhouettes a clean finish
        // on both light and dark surfaces without changing their outline.
        drawPath(
            path,
            detail.copy(alpha = 0.34f),
            style = Stroke(width = size.minDimension * FIGURE_OUTLINE_FRACTION)
        )
    }
    drawFigureDetail(
        style,
        motion,
        detail,
        highlight,
        centre,
        size.minDimension,
        bodyScale = scale
    )
}

/**
 * What shape a style is at this moment.
 *
 * Only [RefreshAnimationStyle.MORPH] changes shape: the pull takes it from
 * the nine-sided cookie to the soft burst, and while a refresh runs it plays
 * Material 3's own two-shape sequence - one shape into the other on each
 * morph step - so the silhouette keeps changing instead of sitting on one
 * pose. The parity of [RefreshFigureMotion.step] keeps the hand-off
 * continuous: step 0 starts where the pull ended (the soft burst, progress 1)
 * and steps into the cookie; step 1 starts at the cookie (progress 0) and
 * steps back into the burst.
 *
 * The spring's overshoot is clamped for the path: the spring is allowed to
 * overshoot for the rotation, but a morph past either endpoint folds through
 * itself (the empty orb's note records that failure).
 */
private fun silhouetteProgress(style: RefreshAnimationStyle, motion: RefreshFigureMotion): Float =
    when (style) {
        RefreshAnimationStyle.MORPH -> when {
            motion.refreshing -> {
                val progress = motion.stepProgress.coerceIn(0f, 1f)
                if (motion.step % 2 == 0) 1f - progress else progress
            }
            else -> motion.seated
        }
        else -> 0f
    }

private const val FIGURE_OUTLINE_FRACTION = 0.035f
