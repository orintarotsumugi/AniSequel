package com.anisequel.ui.components.refresh

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.graphics.shapes.Morph
import coil.compose.AsyncImage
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
 * same shape `WavyProgressBar`'s progress lambda already uses.
 *
 * ## One reading of the pull, one clock
 *
 * The figures used to each invent their own rules - Sunny turned from the
 * first pixel of a pull, the pixel figures sat at 68% before anyone touched
 * them, Morph jumped at the release, Cookie's chips slid off the cookie as it
 * grew. All of that now comes from `RefreshFigureMotion`, which reads the
 * finger and the refresh clock exactly once, and `FigureTempo`, which is the
 * only per-style number left (how much a style turns). Add a figure by
 * choosing a tempo, not by writing a third set of rules.
 *
 * ## The spin is a branch, not a conditional clock
 *
 * While a refresh runs, SUNNY keeps turning, COOKIE rocks and the pixel
 * figures bob with their own tempo. That phase comes from a
 * `rememberInfiniteTransition`, and a transition cannot be started
 * conditionally inside one composable - the composition shape would change
 * whenever the refresh toggles. So this is two composables,
 * [StaticRefreshFigure] and [AnimatedRefreshFigure], chosen at this level,
 * exactly as the empty orb splits its still and morphing
 * forms: heading for the background or picking Instant motion swaps the
 * animated branch for the static one and *deallocates* the clock instead of
 * pausing work nobody can see. The static branch still reads pull progress,
 * so a pull under Instant motion moves the figure with the finger and stops
 * dead at rest - which is what Instant means everywhere else in the app.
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
     * stops the picker's chips rebuilding their silhouettes on every frame of
     * a scroll. Null means "follow the pull", which is what every indicator
     * wants.
     */
    stillPose: Float? = null
) {
    // Read unconditionally, before the branch below: `rememberIsResumed`
    // owns remembered state, and a `remember` reached only when the
    // short-circuit lets it through changes the composition shape between
    // refreshes. The gate is a value, never a conditional call.
    val resumed = rememberIsResumed()
    if (stillPose != null) {
        // Every still caller - the picker's twelve chips - comes here first,
        // including the custom-GIF chip.
        //
        // It used to fall through to the GIF branch below, so a chip for
        // "My GIF" decoded the reader's whole GIF and played it in an 18dp
        // glyph, inside a scrolling column that draws its content every
        // frame. That is a video decoder, a moving target and a per-frame
        // redraw in a chip, and it contradicted what the chip is for: one
        // picture of the figure at rest. A GIF has no still pose of its own,
        // so its chip wears the morph silhouette every GIF fallback already
        // uses, which is the figure the pill shows until the GIF is ready.
        RefreshFigureCanvas(
            style = if (style == RefreshAnimationStyle.CUSTOM_GIF) {
                RefreshAnimationStyle.MORPH
            } else {
                style
            },
            progress = { stillPose },
            refreshing = { false },
            phaseDegrees = { 0f },
            modifier = modifier,
            stillPose = stillPose
        )
        return
    }
    if (style == RefreshAnimationStyle.CUSTOM_GIF) {
        val config = LocalCustomRefreshGif.current
        val selection = config.selection
        // The null check stays beside the gate (not inside it) so `selection`
        // smart-casts for the figure below; shouldPlayCustomGif owns the
        // resumed/instant half of the decision and its fallback matrix.
        when {
            selection == null -> {
                ReportCustomRefreshGifLoadState(RefreshGifLoadState.NO_SELECTION, onCustomGifLoadState)
                StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, modifier)
            }
            !customGifPlaybackEnabled || !shouldPlayCustomGif(
                selection = selection,
                resumed = resumed,
                instantMotion = ExpressiveMotion.speed == MotionStyle.INSTANT
            ) -> {
                ReportCustomRefreshGifLoadState(RefreshGifLoadState.PAUSED, onCustomGifLoadState)
                StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, modifier)
            }
            else -> CustomRefreshGifFigure(
                selection = selection,
                userScale = customGifScale ?: config.scale,
                progress = progress,
                refreshing = refreshing,
                modifier = modifier,
                retryKey = customGifRetryKey,
                onLoadState = onCustomGifLoadState
            )
        }
        return
    }
    val animated = refreshing() &&
        ExpressiveMotion.speed != MotionStyle.INSTANT &&
        resumed
    if (animated) {
        AnimatedRefreshFigure(style, progress, refreshing, modifier)
    } else {
        StaticRefreshFigure(style, progress, refreshing, modifier)
    }
}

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
    RefreshFigureCanvas(style, progress, refreshing, phaseDegrees = { 0f }, modifier)
}

@Composable
private fun AnimatedRefreshFigure(
    style: RefreshAnimationStyle,
    progress: () -> Float,
    refreshing: () -> Boolean,
    modifier: Modifier
) {
    val transition = rememberInfiniteTransition(label = "refresh_figure_phase")
    // The `State` itself, not a delegated read: reading `phase` here, while
    // building the lambda below, subscribed this composable to every frame of
    // the loop. The canvas reads `.value` in its draw lambda, which is the
    // only place a frame of this clock should invalidate.
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = REFRESH_SPIN_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_figure_spin"
    )
    RefreshFigureCanvas(style, progress, refreshing, phaseDegrees = { phase.value }, modifier)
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
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val pull = progress().coerceIn(0f, 1f)
                val eased = 1f - (1f - pull) * (1f - pull)
                val pullScale = if (refreshing()) 1f else 0.72f + 0.28f * eased
                val scale = userScale * pullScale
                scaleX = scale
                scaleY = scale
            },
            onLoading = { loadState = RefreshGifLoadState.LOADING },
            onSuccess = {
                loaded = true
                loadState = RefreshGifLoadState.READY
            },
            onError = {
                loaded = false
                loadState = RefreshGifLoadState.FAILED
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
    phaseDegrees: () -> Float,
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
            phaseDegrees = phaseDegrees(),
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
 * `calculateBounds`, a matrix transform - and a Settings page draws twelve of
 * these at once, one per figure chip. A `verticalScroll` column places and
 * draws its whole content on every frame of a scroll (there is no layer to
 * translate), so every scroll frame rebuilt twelve outlines from scratch, none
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
    // Four more of the library's own shapes. Each one is its own silhouette
    // and its own motion (`FigureTempo`), so adding one here is half a figure
    // and the other half is its tempo and its mark - never a recolour.
    RefreshAnimationStyle.CLOVER -> Morph(MaterialShapes.Clover4Leaf, MaterialShapes.Clover4Leaf)
    RefreshAnimationStyle.HEART -> Morph(MaterialShapes.Heart, MaterialShapes.Heart)
    RefreshAnimationStyle.GEM -> Morph(MaterialShapes.Gem, MaterialShapes.Gem)
    RefreshAnimationStyle.BOOM -> Morph(MaterialShapes.SoftBoom, MaterialShapes.SoftBoom)
    // The three former hand-drawn pixel grids are Material 3 shapes now too:
    // Bun's pair of soft ears reads as a cat, Puffy's scalloped silhouette as a
    // pup, and PixelCircle is the library's own pixel-step round ball. The
    // storage keys stay `pixel_*` so existing installs keep their pick.
    RefreshAnimationStyle.PIXEL_CAT -> Morph(MaterialShapes.Bun, MaterialShapes.Bun)
    RefreshAnimationStyle.PIXEL_DOG -> Morph(MaterialShapes.Puffy, MaterialShapes.Puffy)
    RefreshAnimationStyle.PIXEL_BALL -> Morph(MaterialShapes.PixelCircle, MaterialShapes.PixelCircle)
    RefreshAnimationStyle.CUSTOM_GIF -> null
}

/**
 * The one drawing routine, read entirely in the draw pass: [pull] is the
 * finger's share of the threshold (0 at rest, 1 at the trigger, past 1 on an
 * eager pull), [phaseDegrees] the refreshing clock's angle.
 *
 * [refreshFigureMotion] reads the pull and the clock once, and
 * [drawFigureSilhouette] draws the Material shape and its marks.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun DrawScope.drawRefreshFigure(
    style: RefreshAnimationStyle,
    pull: Float,
    refreshing: Boolean,
    phaseDegrees: Float,
    accent: Color,
    detail: Color,
    highlight: Color,
    morph: Morph?,
    path: Path,
    matrix: Matrix,
    bounds: FloatArray,
    stillCache: SilhouetteCache? = null
) {
    val motion = refreshFigureMotion(pull, refreshing, phaseDegrees)
    // Nothing at all until the figure has somewhere to be. The pixel figures
    // used to sit at 68% the moment the pill appeared, which read as them
    // shrinking away from the finger.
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
    RefreshAnimationStyle.PIXEL_CAT -> 0.9f
    RefreshAnimationStyle.PIXEL_DOG -> 0.92f
    RefreshAnimationStyle.PIXEL_BALL -> 0.9f
    else -> 0.9f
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

/** What shape a style is at this moment. Only the morph actually changes shape. */
private fun silhouetteProgress(style: RefreshAnimationStyle, motion: RefreshFigureMotion): Float =
    when (style) {
        // Out to the second shape with the pull, then breathing *back* from
        // it while the refresh runs - both ends of one morph, so the breath
        // never folds through itself. The breath is a cosine starting at
        // zero, so the first frame of the refresh is exactly the pose the
        // release arrived in rather than a shape that snaps smaller.
        RefreshAnimationStyle.MORPH ->
            if (motion.clock > 0f) 1f - MORPH_BREATH * motion.breath else motion.seated
        else -> 0f
    }

/** How far the morph breathes back from the second shape, as a share of the morph. */
private const val MORPH_BREATH = 0.22f

/**
 * The mark inside each silhouette figure, sized from the canvas so it stays
 * fixed to the figure's body, and answering the same two things as the
 * figure itself: ``seated`` (how far the pull has come) and the refresh
 * clock - that is the whole change from the five independent curves this
 * replaced.
 *
 * [bodyScale] is the scale the silhouette was just drawn at. A mark at the
 * centre does not need it, an *offset* mark does: its place has to travel with
 * the body, or a cookie still growing toward the line wears its chips out in
 * the space around it. See [cookieChipPose].
 */
private fun DrawScope.drawFigureDetail(
    style: RefreshAnimationStyle,
    motion: RefreshFigureMotion,
    detail: Color,
    highlight: Color,
    centre: Offset,
    radius: Float,
    bodyScale: Float
) {
    val seat = motion.seated
    when (style) {
        // The sun's pupil, plus a halo that closes toward the sun as the
        // finger nears the line. The M3 burst reads as a sun now because it
        // carries a small, face-like center instead of an anonymous dot.
        RefreshAnimationStyle.SUNNY -> {
            val eyeRadius = radius * 0.045f * seat
            drawCircle(
                detail,
                radius = eyeRadius,
                center = Offset(centre.x - radius * 0.15f * seat, centre.y - radius * 0.025f * seat)
            )
            drawCircle(
                detail,
                radius = eyeRadius,
                center = Offset(centre.x + radius * 0.15f * seat, centre.y - radius * 0.025f * seat)
            )
            drawCircle(
                color = highlight.copy(alpha = 0.35f + 0.3f * motion.breath),
                radius = radius * 0.32f * seat,
                center = centre,
                style = Stroke(width = radius * 0.035f)
            )
            drawArc(
                color = detail,
                startAngle = 25f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(centre.x - radius * 0.15f * seat, centre.y - radius * 0.015f * seat),
                size = androidx.compose.ui.geometry.Size(radius * 0.3f * seat, radius * 0.22f * seat),
                style = Stroke(width = radius * 0.045f * seat, cap = StrokeCap.Round)
            )
        }
        // Three chips, fixed to the cookie. They appear one after another
        // as the cookie arrives, and all three are full size at the line -
        // the third used to stop at a third of its radius, because each
        // chip's arrival was scaled by the whole pull rather than by the
        // step that chip belongs to.
        RefreshAnimationStyle.COOKIE -> CookieChips.indices.forEach { index ->
            val chip = cookieChipPose(
                index = index,
                seated = seat,
                bodyScale = bodyScale,
                canvasRadius = radius
            ) ?: return@forEach
            val mark = Offset(centre.x + chip.offsetX, centre.y + chip.offsetY)
            val angle = CookieSprinkleAngles[index]
            val halfLength = chip.radius * 1.45f
            val dx = kotlin.math.cos(angle.toDouble()).toFloat() * halfLength
            val dy = kotlin.math.sin(angle.toDouble()).toFloat() * halfLength
            drawLine(
                color = if (index == 1) highlight else detail,
                start = Offset(mark.x - dx, mark.y - dy),
                end = Offset(mark.x + dx, mark.y + dy),
                strokeWidth = chip.radius * 1.25f,
                cap = StrokeCap.Round
            )
        }
        // The flower center grows into a jewel, with a small highlight that
        // follows the same breathing pulse as the petals.
        RefreshAnimationStyle.FLOWER -> {
            val jewel = radius * (0.12f + 0.025f * motion.breath) * seat
            drawCircle(highlight, radius = jewel, center = centre)
            drawCircle(detail, radius = jewel * 0.42f, center = centre)
        }
        // A clover reads as four leaves only if it carries the veins that
        // separate them; without them it is a scalloped circle at chip size.
        RefreshAnimationStyle.CLOVER -> {
            val reach = radius * 0.26f * seat
            for (corner in 0..3) {
                val angle = (kotlin.math.PI / 4.0 + corner * kotlin.math.PI / 2.0).toFloat()
                drawLine(
                    color = highlight.copy(alpha = 0.5f),
                    start = centre,
                    end = Offset(
                        centre.x + kotlin.math.cos(angle.toDouble()).toFloat() * reach,
                        centre.y + kotlin.math.sin(angle.toDouble()).toFloat() * reach
                    ),
                    strokeWidth = radius * 0.03f * seat,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(detail, radius = radius * 0.06f * seat, center = centre)
        }
        // The heart's whole animation: a thump on its upper-left glint and a
        // ring that opens out of it, both quiet between beats.
        RefreshAnimationStyle.HEART -> {
            val thump = motion.beat
            drawCircle(
                color = highlight.copy(alpha = 0.35f + 0.5f * thump),
                radius = radius * (0.09f + 0.05f * thump) * seat,
                center = Offset(centre.x - radius * 0.17f * seat, centre.y - radius * 0.14f * seat)
            )
            if (thump > 0.02f) {
                drawCircle(
                    color = highlight.copy(alpha = 0.3f * (1f - thump)),
                    radius = radius * (0.2f + 0.3f * thump) * seat,
                    center = centre,
                    style = Stroke(width = radius * 0.02f)
                )
            }
        }
        // The facet cross is what makes a rhombus read as a cut stone rather
        // than as a diamond, and it is the only mark the body needs.
        RefreshAnimationStyle.GEM -> {
            val facet = radius * 0.58f * seat
            val glint = 0.45f + 0.55f * motion.breath
            for (side in -1..1 step 2) {
                val s = side.toFloat()
                drawLine(
                    color = highlight.copy(alpha = 0.45f * glint),
                    start = Offset(centre.x - facet, centre.y - s * facet * 0.55f),
                    end = Offset(centre.x + facet, centre.y + s * facet * 0.55f),
                    strokeWidth = radius * 0.025f
                )
            }
            drawCircle(
                detail,
                radius = radius * 0.07f * seat,
                center = Offset(centre.x, centre.y - radius * 0.06f * seat)
            )
        }
        // Eight rays on the flat of the burst, growing with the breath so the
        // figure flashes once per refresh instead of only turning.
        RefreshAnimationStyle.BOOM -> {
            val inner = radius * 0.17f * seat
            val outer = radius * (0.29f + 0.1f * motion.breath) * seat
            val alpha = 0.4f + 0.35f * motion.breath
            for (ray in 0..7) {
                val angle = (ray * kotlin.math.PI / 4.0).toFloat()
                val dx = kotlin.math.cos(angle.toDouble()).toFloat()
                val dy = kotlin.math.sin(angle.toDouble()).toFloat()
                drawLine(
                    color = highlight.copy(alpha = alpha),
                    start = Offset(centre.x + dx * inner, centre.y + dy * inner),
                    end = Offset(centre.x + dx * outer, centre.y + dy * outer),
                    strokeWidth = radius * 0.035f,
                    cap = StrokeCap.Round
                )
            }
        }
        // Cat and Dog keep a minimal face on their Material silhouettes - two
        // eyes and, for the cat, whiskers - so the shapes read as figures.
        RefreshAnimationStyle.PIXEL_CAT -> {
            val eye = radius * 0.055f * seat
            for (side in -1..1 step 2) {
                val s = side.toFloat()
                drawCircle(detail, radius = eye, center = Offset(centre.x + s * radius * 0.16f * seat, centre.y - radius * 0.04f * seat))
                drawLine(
                    color = detail.copy(alpha = 0.75f),
                    start = Offset(centre.x + s * radius * 0.26f * seat, centre.y + radius * 0.1f * seat),
                    end = Offset(centre.x + s * radius * 0.42f * seat, centre.y + radius * 0.06f * seat),
                    strokeWidth = radius * 0.025f,
                    cap = StrokeCap.Round
                )
            }
        }
        RefreshAnimationStyle.PIXEL_DOG -> {
            val eye = radius * 0.05f * seat
            for (side in -1..1 step 2) {
                drawCircle(detail, radius = eye, center = Offset(centre.x + side * radius * 0.17f * seat, centre.y - radius * 0.07f * seat))
            }
            drawCircle(highlight, radius = radius * 0.07f * seat, center = Offset(centre.x, centre.y + radius * 0.11f * seat))
        }
        RefreshAnimationStyle.PIXEL_BALL -> {
            // Arc bounds stay inside the silhouette: the full canvas radius
            // here is the figure's diameter, not its half-width, so the first
            // version drew a smile wider than the pill and clipped it.
            val arcWidth = radius * 0.52f * seat
            val arcHeight = radius * 0.4f * seat
            drawArc(
                color = detail,
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(centre.x - arcWidth / 2f, centre.y - radius * 0.08f * seat),
                size = androidx.compose.ui.geometry.Size(arcWidth, arcHeight),
                style = Stroke(width = radius * 0.045f * seat, cap = StrokeCap.Round)
            )
            drawCircle(
                highlight.copy(alpha = 0.85f),
                radius = radius * 0.09f * seat,
                center = Offset(centre.x - radius * 0.23f * seat, centre.y - radius * 0.25f * seat)
            )
        }
        // A soft glint marks the morph's centre while its M3 outline changes.
        RefreshAnimationStyle.MORPH -> {
            drawCircle(
                highlight.copy(alpha = 0.6f),
                radius = radius * 0.1f * seat,
                center = Offset(centre.x - radius * 0.08f * seat, centre.y - radius * 0.08f * seat)
            )
            drawCircle(
                detail,
                radius = radius * 0.035f * seat,
                center = Offset(centre.x + radius * 0.1f * seat, centre.y + radius * 0.08f * seat)
            )
        }
        else -> Unit
    }
}

/** One cookie chip's place on the cookie, in canvas units from the figure's centre. */
internal data class CookieChipPose(val offsetX: Float, val offsetY: Float, val radius: Float)

/**
 * Where a chip is at this pose of the pull, or null while it has not arrived.
 *
 * The offsets are fractions of the *figure's* radius and the radius that
 * carries them is the scaled one, so the chips sit on the cookie at every
 * frame of the pull rather than at the places a full-size cookie would have
 * them. [seated] drives the arrivals - one chip per third of the pull - and
 * [bodyScale] is `seatedScale * seated`, the transform the silhouette was
 * drawn with.
 *
 * Pure and internal so the geometry has a test: a drawing that put a chip
 * outside its own cookie is invisible to a compile and to a screenshot-less
 * unit test, and that is how it stayed wrong.
 */
internal fun cookieChipPose(
    index: Int,
    seated: Float,
    bodyScale: Float,
    canvasRadius: Float
): CookieChipPose? {
    val (dx, dy) = CookieChips.getOrNull(index) ?: return null
    val appear = (seated * CookieChips.size - index).coerceIn(0f, 1f)
    if (appear <= 0f) return null
    val body = canvasRadius * bodyScale
    return CookieChipPose(
        offsetX = dx * body,
        offsetY = dy * body,
        radius = body * CHIP_RADIUS * appear
    )
}

/** Chip offsets, in fractions of the figure's radius, fixed to the cookie. */
private val CookieChips = listOf(
    -0.2f to -0.12f,
    0.16f to -0.2f,
    0.06f to 0.2f
)

/** Sprinkle directions in radians, so the marks stay distinct as the cookie rocks. */
private val CookieSprinkleAngles = listOf(-0.55f, 0.4f, -0.2f)

private const val CHIP_RADIUS = 0.075f
private const val FIGURE_OUTLINE_FRACTION = 0.035f

/**
 * How long one refreshing turn takes. Named beside the drawing rather than
 * inline so the spin, the rock and the bob - three readings of the same
 * phase - cannot drift to three different periods.
 *
 * Internal because the Settings stage times its refresh leg with it: it
 * used to hold a round 1,250ms of its own, which is 100ms off one loop, so
 * every preview ended a third of a turn past rest and the figure snapped
 * back when the settle began. A preview that plays one whole loop ends
 * exactly on the pose the still figure draws.
 */
internal const val REFRESH_SPIN_MILLIS = 1_250
