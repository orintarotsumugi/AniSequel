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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.anisequel.data.repository.CustomRefreshGifStore
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.domain.ui.shouldPlayCustomGif
import com.anisequel.ui.theme.LocalCustomRefreshGif
import java.io.File
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.writeSilhouette
import com.anisequel.ui.components.rememberIsResumed
import androidx.graphics.shapes.Morph
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
 * ## The spin is a branch, not a conditional clock
 *
 * While a refresh runs, SUNNY keeps turning, COOKIE rocks and the pixel
 * figures bob. That phase comes from a `rememberInfiniteTransition`, and a
 * transition cannot be started conditionally inside one composable - the
 * composition shape would change whenever the refresh toggles. So this is
 * two composables, [StaticRefreshFigure] and [AnimatedRefreshFigure], chosen
 * at this level, exactly as the empty orb splits its still and morphing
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
    customGifScale: Float? = null
) {
    // Read unconditionally, before the branch below: `rememberIsResumed`
    // owns remembered state, and a `remember` reached only when the
    // short-circuit lets it through changes the composition shape between
    // refreshes. The gate is a value, never a conditional call.
    val resumed = rememberIsResumed()
    if (style == RefreshAnimationStyle.CUSTOM_GIF) {
        val config = LocalCustomRefreshGif.current
        val selection = config.selection
        // The null check stays beside the gate (not inside it) so `selection`
        // smart-casts for the figure below; shouldPlayCustomGif owns the
        // resumed/instant half of the decision and its fallback matrix.
        if (selection != null && shouldPlayCustomGif(
                selection = selection,
                resumed = resumed,
                instantMotion = ExpressiveMotion.speed == MotionStyle.INSTANT
            )
        ) {
            CustomRefreshGifFigure(
                selection = selection,
                userScale = customGifScale ?: config.scale,
                progress = progress,
                refreshing = refreshing,
                modifier = modifier
            )
        } else {
            StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, modifier)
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
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = REFRESH_SPIN_MILLIS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_figure_spin"
    )
    RefreshFigureCanvas(style, progress, refreshing, phaseDegrees = { phase }, modifier)
}

@Composable
private fun CustomRefreshGifFigure(
    selection: RefreshGifSelection,
    userScale: Float,
    progress: () -> Float,
    refreshing: () -> Boolean,
    modifier: Modifier
) {
    val context = LocalContext.current
    var file by remember(selection) { mutableStateOf<File?>(null) }

    LaunchedEffect(selection) {
        file = CustomRefreshGifStore.resolveFile(context, selection)
    }

    val resolvedFile = file
    // Keyed by the resolved file's identity, not just the selection: a
    // selection-keyed failure stuck forever even after the file was
    // replaced with a good one (re-import, or the re-copied bundled asset).
    var failed by remember(selection, resolvedFile?.absolutePath, resolvedFile?.lastModified()) {
        mutableStateOf(false)
    }
    if (failed || resolvedFile == null) {
        StaticRefreshFigure(RefreshAnimationStyle.MORPH, progress, refreshing, modifier)
        return
    }

    // Keyed by the file's path *and* modification time, with the same pair
    // as the memory-cache key: re-importing a different GIF overwrites the
    // same path, and a path-only request served the previous GIF from
    // Coil's memory cache indefinitely - the pill kept playing the old
    // figure while Settings insisted the new one was playing.
    val version = resolvedFile.lastModified()
    val request = remember(resolvedFile.absolutePath, version) {
        ImageRequest.Builder(context)
            .data(resolvedFile)
            .memoryCacheKey("refresh-gif:${resolvedFile.absolutePath}:$version")
            .crossfade(false)
            .build()
    }
    var loaded by remember(resolvedFile.absolutePath, version) { mutableStateOf(false) }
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
            onSuccess = { loaded = true },
            onError = { failed = true }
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
    modifier: Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val detail = MaterialTheme.colorScheme.surface
    val morph = remember(style) { morphFor(style) }
    val path = remember { Path() }
    val matrix = remember { Matrix() }
    val bounds = remember { FloatArray(4) }

    Canvas(modifier = modifier) {
        drawRefreshFigure(
            style = style,
            pull = progress(),
            refreshing = refreshing(),
            phaseDegrees = phaseDegrees(),
            accent = accent,
            detail = detail,
            morph = morph,
            path = path,
            matrix = matrix,
            bounds = bounds
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun morphFor(style: RefreshAnimationStyle): Morph? = when (style) {
    // The adjacent pair from Material's own loading-indicator sequence - the
    // same endpoints the empty orb morphs between, which are paired because
    // their curves map one to one. A fancier pairing (cookie into flower)
    // folds through itself mid-morph; the orb's note records that failure.
    RefreshAnimationStyle.MORPH -> Morph(MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst)
    RefreshAnimationStyle.SUNNY -> Morph(MaterialShapes.Burst, MaterialShapes.Burst)
    RefreshAnimationStyle.COOKIE -> Morph(MaterialShapes.Cookie4Sided, MaterialShapes.Cookie4Sided)
    RefreshAnimationStyle.FLOWER -> Morph(MaterialShapes.Flower, MaterialShapes.Flower)
    RefreshAnimationStyle.PIXEL_CAT,
    RefreshAnimationStyle.PIXEL_DOG,
    RefreshAnimationStyle.PIXEL_BALL,
    RefreshAnimationStyle.CUSTOM_GIF -> null
}

/**
 * The one drawing routine, read entirely in the draw pass: [pull] is the
 * finger's share of the threshold (0 at rest, 1 at the trigger, past 1 on an
 * eager pull), [phaseDegrees] the refreshing spin's angle.
 *
 * Split three ways on purpose: the style choice (pixel figure or silhouette)
 * stays here, while the per-style motion (how each figure reads the pull and
 * the spin) and the per-style face detail are their own functions. One
 * 190-line routine made every figure's tweak a complexity budget the others
 * paid for (CodeFactor COMPLEXITY 18), and the same number is what kept the
 * next figure from being added beside the existing ones.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun DrawScope.drawRefreshFigure(
    style: RefreshAnimationStyle,
    pull: Float,
    refreshing: Boolean,
    phaseDegrees: Float,
    accent: Color,
    detail: Color,
    morph: Morph?,
    path: Path,
    matrix: Matrix,
    bounds: FloatArray
) {
    val centre = Offset(size.width / 2f, size.height / 2f)
    val pulled = pull.coerceIn(0f, 1.2f)
    val pull01 = pulled.coerceIn(0f, 1f)
    // Ease the finger's raw share so the figure arrives ahead of the list:
    // 1 - (1-p)^2 is already 0.75 at half-pull, which is the same "ahead of
    // the threshold" reading the stock indicator's progress circle gives.
    val eased = 1f - (1f - pull01) * (1f - pull01)
    val phaseRad = (phaseDegrees * PI / 180f).toFloat()

    if (drawPixelRefreshFigure(style, refreshing, pull01, eased, phaseRad, phaseDegrees, centre)) {
        return
    }

    val activeMorph = morph ?: return
    val motion = figureMotion(style, refreshing, pull01, eased, phaseRad, phaseDegrees) ?: return

    activeMorph.writeSilhouette(
        progress = motion.morphProgress.coerceIn(0f, 1f),
        size = size,
        target = path,
        matrix = matrix,
        bounds = bounds,
        scaleFraction = 0.94f
    )
    withTransform({
        rotate(motion.rotation, centre)
        scale(motion.scale, motion.scale, centre)
    }) {
        drawPath(path, accent)
        drawFigureDetail(style, refreshing, pull01, phaseRad, detail, centre, size.minDimension)
    }
}

/**
 * The pixel styles' own motion: a bob and tilt on the refresh clock, a roll
 * for the ball while it is still being pulled. Returns false for the
 * silhouette styles so the caller falls through to them.
 */
private fun DrawScope.drawPixelRefreshFigure(
    style: RefreshAnimationStyle,
    refreshing: Boolean,
    pull01: Float,
    eased: Float,
    phaseRad: Float,
    phaseDegrees: Float,
    centre: Offset
): Boolean {
    if (style != RefreshAnimationStyle.PIXEL_CAT &&
        style != RefreshAnimationStyle.PIXEL_DOG &&
        style != RefreshAnimationStyle.PIXEL_BALL
    ) {
        return false
    }
    val bob = if (refreshing) sin(phaseRad * 2f) * size.minDimension * 0.045f else 0f
    val tilt = when {
        refreshing -> sin(phaseRad) * 5f
        style == RefreshAnimationStyle.PIXEL_BALL -> pull01 * 40f
        else -> 0f
    }
    val scale = 0.68f + 0.32f * eased
    withTransform({
        translate(0f, bob)
        rotate(tilt, centre)
        scale(scale, scale, centre)
    }) {
        drawPixelFigure(style, refreshing, phaseDegrees)
    }
    return true
}

/** One silhouette figure's reading of the pull and the spin. */
private data class RefreshFigureMotion(
    val rotation: Float,
    val scale: Float,
    val morphProgress: Float
)

/**
 * How each silhouette figure turns, grows and (for Morph) reshapes.
 * Returns null for the pixel styles, which never reach the silhouette.
 */
private fun figureMotion(
    style: RefreshAnimationStyle,
    refreshing: Boolean,
    pull01: Float,
    eased: Float,
    phaseRad: Float,
    phaseDegrees: Float
): RefreshFigureMotion? = when (style) {
    RefreshAnimationStyle.MORPH -> {
        // 90 + a full turn per loop: the refreshing leg starts exactly
        // where the pull left the figure (no jump at the trigger) and
        // wraps seamlessly, because 360 degrees of rotation is the
        // figure itself again.
        val rotation = if (refreshing) 90f + phaseDegrees else pull01 * 90f
        // While refreshing, travel back and forth along the same pair the
        // pull rides, so the figure keeps changing shape rather than
        // spinning a frozen frame of it.
        val morphProgress = if (refreshing) 0.5f - 0.5f * cos(phaseRad) else pull01
        RefreshFigureMotion(rotation, 0.66f + 0.3f * eased, morphProgress)
    }
    RefreshAnimationStyle.SUNNY -> RefreshFigureMotion(
        rotation = pull01 * 270f + if (refreshing) phaseDegrees else 0f,
        scale = 0.7f + 0.28f * eased,
        morphProgress = 0f
    )
    RefreshAnimationStyle.COOKIE -> RefreshFigureMotion(
        // Rolling in with the pull; while refreshing it rocks on the spot
        // (a full turn would need the eye to track a square-ish cookie
        // past the pill's edge), and the chips drawn below stay readable.
        rotation = pull01 * 160f + if (refreshing) sin(phaseRad) * 14f else 0f,
        scale = 0.72f + 0.26f * eased,
        morphProgress = 0f
    )
    RefreshAnimationStyle.FLOWER -> RefreshFigureMotion(
        rotation = pull01 * 45f + if (refreshing) sin(phaseRad) * 8f else 0f,
        // The bloom: already open past resting size at the threshold,
        // with a breath of overshoot mid-pull so the flower visibly
        // unfurls rather than zooming. Never past the pill - the 0.94
        // silhouette fraction leaves the margin.
        scale = (0.58f + 0.42f * pull01) * (1f + 0.08f * sin(pull01 * PI).toFloat()),
        morphProgress = 0f
    )
    else -> null
}

/**
 * The mark inside each silhouette figure, drawn on the rotating frame so
 * the turn stays legible: a pupil for the sun, chips for the roll, a heart
 * that grows with the bloom, a breathing centre for the morph.
 */
private fun DrawScope.drawFigureDetail(
    style: RefreshAnimationStyle,
    refreshing: Boolean,
    pull01: Float,
    phaseRad: Float,
    detail: Color,
    centre: Offset,
    radius: Float
) {
    when (style) {
        // The sun's pupil: a calm dot that makes the rotation legible
        // (a rotating burst alone reads as a wobbling blob).
        RefreshAnimationStyle.SUNNY -> {
            drawCircle(detail, radius = radius * 0.13f, center = centre)
        }
        RefreshAnimationStyle.COOKIE -> {
            // The chips. Three dots on the rotating frame, so the roll is
            // visible even though the cookie's silhouette nearly repeats
            // every quarter turn.
            val chip = radius * 0.075f
            drawCircle(
                detail,
                radius = chip,
                center = Offset(centre.x - radius * 0.17f, centre.y - radius * 0.1f)
            )
            drawCircle(
                detail,
                radius = chip,
                center = Offset(centre.x + radius * 0.14f, centre.y - radius * 0.18f)
            )
            drawCircle(
                detail,
                radius = chip * 0.8f,
                center = Offset(centre.x + radius * 0.05f, centre.y + radius * 0.17f)
            )
        }
        RefreshAnimationStyle.FLOWER -> {
            // The heart of the flower, growing with the bloom.
            drawCircle(
                detail,
                radius = radius * (0.05f + 0.09f * pull01),
                center = centre
            )
        }
        RefreshAnimationStyle.MORPH -> {
            if (refreshing) {
                drawCircle(
                    detail,
                    radius = radius * 0.1f * (0.8f + 0.2f * sin(phaseRad * 2f)),
                    center = centre
                )
            }
        }
        else -> Unit
    }
}

/**
 * How long one refreshing turn takes. Named beside the drawing rather than
 * inline so the spin, the rock and the pixel bob - three readings of the
 * same phase - cannot drift to three different periods.
 */
private const val REFRESH_SPIN_MILLIS = 1_150

// ---------------------------------------------------------------------------
// The pixel figures.
//
// Original grids, drawn cell by cell on the Canvas: no bitmap asset exists
// for a density bucket to crush, and no character is copied from any
// franchise - a cat, a pup and a segmented ball are generic subjects drawn
// here for the first time. '.' is transparent; every other character is one
// palette entry below. Rows are 14 cells wide; the eyes are single cells at
// indicator size, which is why the happy state swaps them for drawn arcs
// instead of a second grid.
//
// The palette is fixed colours rather than theme roles on purpose: pixel
// art is a picture, and recolouring the cat per wallpaper would be a
// different picture per install. The dark outline cell is what keeps every
// figure legible on a light pill and a dark one alike.
// ---------------------------------------------------------------------------

private val PixelOutline = Color(0xFF3A2A20)
private val PixelCatGinger = Color(0xFFF0A04B)
private val PixelCatDeep = Color(0xFFE07B2A)
private val PixelCream = Color(0xFFFFF1DC)
private val PixelPink = Color(0xFFF49BB4)
private val PixelDogTan = Color(0xFFE8B27D)
private val PixelDogBrown = Color(0xFF8A5A3B)
private val PixelInk = Color(0xFF33231A)
private val PixelBallCoral = Color(0xFFFF6B5E)
private val PixelBallCream = Color(0xFFFFE8C9)
private val PixelBallTeal = Color(0xFF2EC4B6)
private val PixelBallNavy = Color(0xFF26324D)
private val PixelSparkle = Color(0xFFFFFFFF)

private fun pixelColor(cell: Char): Color? = when (cell) {
    '.' -> null
    'O' -> PixelOutline
    'G' -> PixelCatGinger
    'g' -> PixelCatDeep
    'W' -> PixelCream
    'p', 'P' -> PixelPink
    'E', 'N' -> PixelInk
    'T' -> PixelDogTan
    'B' -> PixelDogBrown
    'C' -> PixelCream
    'R' -> PixelBallCoral
    'K' -> PixelBallCream
    'L' -> PixelBallTeal
    'S' -> PixelSparkle
    'n' -> PixelBallNavy
    else -> null
}

/** 'L' spells the ball's teal because 'T' already means the dog's tan. */
private val CatRows = listOf(
    ".OO........OO.",
    ".OpO......OpO.",
    ".OpOOOOOOOOpO.",
    ".OGGGGGGGGGGO.",
    "OGGGGGGGGGGGGO",
    "OGGGGGGGGGGGGO",
    "OGGEEGGGGEEGGO",
    "OGGGGGGGGGGGGO",
    "OGGGGWPPWGGGGO",
    "OGGGGGggGGGGGO",
    ".OOGGGGGGGGOO.",
    "...OOOOOOOO..."
)

private val DogRows = listOf(
    "...OOOOOOOO...",
    "..OOOOOOOOOO..",
    ".OBTTTTTTTTBO.",
    ".OBTTTTTTTTBO.",
    ".OBBTTTTTTBBO.",
    ".OBBTETTETBBO.",
    ".OBBTTTTTTBBO.",
    ".OBBCCCCCCBBO.",
    ".OBBCCNNCCBBO.",
    ".OBBCCPPCCBBO.",
    "..OBBCCCCBBO..",
    "..OOBBBBBBOO.."
)

private val BallRows = listOf(
    "....nnnnnn....",
    "..nnRRRKKLLn..",
    ".nRRRRKKKLLLn.",
    "nRRRRRKKKKLLLn",
    "nRRRRRKKKKLLLn",
    "nRRRRRKKSKLLLn",
    "nRRRRRKKKKLLLn",
    "nRRRRRKKKKLLLn",
    "nRRRRRKKKKLLLn",
    "nRRRRRKKKKLLLn",
    ".nRRRRKKKLLLn.",
    "..nnRRRKKLLn..",
    "...nnnnnnnn...",
    "....nnnnnn...."
)

private fun rowsFor(style: RefreshAnimationStyle): List<String> = when (style) {
    RefreshAnimationStyle.PIXEL_CAT -> CatRows
    RefreshAnimationStyle.PIXEL_DOG -> DogRows
    else -> BallRows
}

/**
 * Eye centres as (column, row) cell coordinates, for the happy arcs.
 *
 * The cat's eyes sit in row 6 at columns 3-4 and 9-10; the dog's are single
 * cells in row 5. The ball has no face - its sparkle pulses instead.
 */
private fun eyeCentres(style: RefreshAnimationStyle): List<Pair<Float, Float>> = when (style) {
    RefreshAnimationStyle.PIXEL_CAT -> listOf(3.5f to 6f, 9.5f to 6f)
    RefreshAnimationStyle.PIXEL_DOG -> listOf(5f to 5f, 8f to 5f)
    else -> emptyList()
}

private fun DrawScope.drawPixelFigure(
    style: RefreshAnimationStyle,
    refreshing: Boolean,
    phaseDegrees: Float
) {
    val rows = rowsFor(style)
    val cols = rows.maxOf { it.length }
    val cell = size.minDimension / maxOf(cols, rows.size).toFloat()
    val originX = (size.width - cell * cols) / 2f
    val originY = (size.height - cell * rows.size) / 2f
    // While refreshing, the cat and dog close their eyes into happy arcs for
    // the first half of each turn and open them for the second - a blink
    // tied to the refresh's own clock, so there is no second loop to gate.
    val happy = refreshing && style != RefreshAnimationStyle.PIXEL_BALL &&
        phaseDegrees % 360f < 180f

    rows.forEachIndexed { row, line ->
        line.forEachIndexed { col, cellChar ->
            if (happy && cellChar == 'E') return@forEachIndexed
            val colour = pixelColor(cellChar) ?: return@forEachIndexed
            drawRect(
                color = colour,
                topLeft = Offset(originX + col * cell, originY + row * cell),
                size = androidx.compose.ui.geometry.Size(cell, cell)
            )
        }
    }

    if (happy) {
        eyeCentres(style).forEach { (col, row) ->
            val eyeCentre = Offset(
                originX + (col + 0.5f) * cell,
                originY + (row + 0.5f) * cell
            )
            drawArc(
                color = PixelInk,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(
                    eyeCentre.x - cell * 0.85f,
                    eyeCentre.y - cell * 0.45f
                ),
                size = androidx.compose.ui.geometry.Size(cell * 1.7f, cell * 0.9f),
                style = Stroke(width = cell * 0.32f)
            )
        }
    }

    if (style == RefreshAnimationStyle.PIXEL_BALL && refreshing) {
        // The sparkle breathes with the spin rather than twinkling on its
        // own clock: one phase drives the whole figure.
        val pulse = 0.75f + 0.25f * sin((phaseDegrees * PI / 180f).toFloat())
        val centre = Offset(
            originX + 8.5f * cell,
            originY + 5.5f * cell
        )
        val arm = cell * 1.3f * pulse
        // Navy, not the white the sparkle cell itself is: the cell sits on
        // the cream wedge, where white would be invisible at any size.
        val sparkleColour = PixelBallNavy.copy(alpha = 0.4f + 0.35f * pulse)
        drawLine(sparkleColour, Offset(centre.x - arm, centre.y), Offset(centre.x + arm, centre.y), strokeWidth = cell * 0.35f)
        drawLine(sparkleColour, Offset(centre.x, centre.y - arm), Offset(centre.x, centre.y + arm), strokeWidth = cell * 0.35f)
    }
}
