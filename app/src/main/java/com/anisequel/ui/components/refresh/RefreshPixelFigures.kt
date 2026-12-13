package com.anisequel.ui.components.refresh

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.anisequel.domain.ui.RefreshAnimationStyle
import kotlin.math.floor

/**
 * The pixel-art family: the cat, the pup and the segmented ball.
 *
 * Split out of `RefreshAnimationRenderer` because it is a different kind of
 * drawing, not a continuation of the same one. The silhouettes there are
 * Material shapes turned and scaled as paths; these are grids of cells drawn
 * one `drawRect` at a time, with their own fixed palette and their own rules
 * about what an eye is. Nothing here reads the theme, and nothing in the
 * renderer reads a grid.
 *
 * ## Why hand-authored grids
 *
 * There is no bitmap asset here on purpose: a PNG would have to exist in every
 * density bucket the launcher icons taught us to stop shipping, would be
 * crushed to whatever size the bucket guessed, and could not be recoloured per
 * state. The grids are two dozen strings, drawn at whatever size the pill
 * gives them, so they are exact at every density and weigh nothing in the APK.
 *
 * The palette is fixed rather than theme roles for the same reason it is fixed
 * in a picture: recolouring the cat per wallpaper would be a different picture
 * per install. The dark outline cell is what keeps every figure legible on a
 * light pill and a dark one alike.
 *
 * ## Where the motion comes from
 *
 * Everything that answers the finger or the refresh clock arrives in
 * [RefreshFigureMotion]; this file never reads a progress value of its own.
 */

/**
 * Draws the chosen pixel figure, or returns false when [style] is not one.
 *
 * All three arrive the same way: small and low until the finger starts, then
 * up to size as they approach the line. The ball has the most to say because
 * it is the one with real state - it rolls with the pull and throws sparks
 * while it refreshes. The cat and the dog close their eyes into happy arcs
 * for half of each turn, which is the one cue a 14-cell face can carry at
 * this size, and they tilt with the refresh clock rather than turning.
 *
 * The false return is how [drawRefreshFigure] knows to fall through to the
 * silhouettes; the pixel styles have no `Morph` at all.
 */
internal fun DrawScope.drawPixelRefreshFigure(
    style: RefreshAnimationStyle,
    motion: RefreshFigureMotion,
    centre: Offset
): Boolean {
    val isBall = style == RefreshAnimationStyle.PIXEL_BALL
    if (!isBall &&
        style != RefreshAnimationStyle.PIXEL_CAT &&
        style != RefreshAnimationStyle.PIXEL_DOG
    ) {
        return false
    }
    // Arrive from slightly below, as if the finger had brought them up.
    val rise = (1f - motion.approach) * size.minDimension * PIXEL_RISE_FRACTION
    val bounce = if (motion.clock > 0f) motion.swing * size.minDimension * PIXEL_BOB_FRACTION else 0f
    val scale = PIXEL_START_SCALE +
        (PIXEL_SEATED_SCALE - PIXEL_START_SCALE) * motion.approach
    val tilt = if (isBall || motion.clock <= 0f) 0f else motion.swing * PIXEL_TILT_DEGREES

    withTransform({
        translate(0f, rise + bounce)
        rotate(tilt, centre)
        scale(scale, scale, centre)
    }) {
        if (isBall) drawPixelBall(motion) else drawPixelPet(style, motion)
    }
    return true
}

/**
 * The ball: a cream dome over a coral lower half, a navy seam with a white
 * button, and a glint in the dome - an original figure, not borrowed
 * artwork. [BALL_CELLS] a side, so every cell is square.
 *
 * While it refreshes the lower half rolls: the deep-red band walks down the
 * lower half a row for every quarter of the pull and then of the clock, and
 * four sparks at the corners of its frame grow, glint and fade on the same
 * clock, so there is no second loop to gate.
 */
private fun DrawScope.drawPixelBall(motion: RefreshFigureMotion) {
    val cell = size.minDimension / BALL_CELLS
    val originX = (size.width - cell * BALL_CELLS) / 2f
    val originY = (size.height - cell * BALL_CELLS) / 2f
    drawGrid(BallTopRows, originX, originY, cell)
    drawBallBottom(originX, originY + BallTopRows.size * cell, cell, bandTopFor(motion))
    if (motion.clock > 0f) drawBallSparks(motion, originX, originY, cell)
}

/**
 * Where the band starts this frame: it walks down the lower half and back up,
 * one row per quarter of the pull-then-clock.
 *
 * It walks *back* instead of wrapping because the lower half is eight rows:
 * a two-row band at four positions is as wide as the band can get before it
 * stops reading as a stripe. At that width a wrap is a three-row jump - the
 * band leaves the bottom and lands near the top with nothing in between -
 * which looks like a glitch rather than a roll. The reverse trip has no jump
 * and the eye reads it as the ball rocking on its seam.
 */
private fun bandTopFor(motion: RefreshFigureMotion): Int {
    val roll = (motion.pull01 + motion.clock) * BALL_BAND_ROWS
    val step = (roll % (BALL_BAND_ROWS * 2f)).toInt()
    return if (step < BALL_BAND_ROWS) step else BALL_BAND_ROWS * 2 - 1 - step
}

/**
 * The lower half, with a two-row deep-red band starting at [bandTop]. Every
 * row reads the same coral body, so moving the band is enough to say the
 * ball is rolling - the silhouette never has to change.
 */
private fun DrawScope.drawBallBottom(
    originX: Float,
    originY: Float,
    cell: Float,
    bandTop: Int
) {
    BallBottomRows.forEachIndexed { row, line ->
        val banded = row == bandTop || row == bandTop + 1
        line.forEachIndexed { col, symbol ->
            val colour = when {
                symbol == 'R' -> if (banded) PixelBallDeep else PixelBallCoral
                else -> pixelColor(symbol)
            } ?: return@forEachIndexed
            drawRect(
                colour,
                topLeft = Offset(originX + col * cell, originY + row * cell),
                size = Size(cell, cell)
            )
        }
    }
}

/**
 * Four sparks at the corners of the ball's frame, each a timer set going at
 * a different point in the loop, so the ball always has at least one spark
 * mid-grow. They are drawn in grid cells, so they scale with the ball.
 */
private fun DrawScope.drawBallSparks(
    motion: RefreshFigureMotion,
    originX: Float,
    originY: Float,
    cell: Float
) {
    BallSparkCorners.forEachIndexed { index, (col, row) ->
        val timer = (motion.clock * SPARKS_PER_LOOP + index / BallSparkCorners.size.toFloat())
        val life = timer - floor(timer)
        val arm = cell * (0.5f + 0.9f * life)
        val colour = PixelBallNavy.copy(alpha = 0.55f * (1f - life))
        val cx = originX + col * cell
        val cy = originY + row * cell
        drawLine(colour, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = cell * 0.5f)
        drawLine(colour, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = cell * 0.5f)
    }
}

/** One spark per corner, in ball grid cells. The grid is 17 cells a side. */
private val BallSparkCorners = listOf(0.5f to 0.5f, 16.5f to 0.5f, 16.5f to 16.5f, 0.5f to 16.5f)

/** Each spark grows and fades this many times per refresh loop. */
private const val SPARKS_PER_LOOP = 2f

/**
 * The cat and the pup: arrive, then close their eyes into happy arcs for half
 * of each turn. Both eyes shut together - one at a time read as the face
 * flickering at this size.
 */
private fun DrawScope.drawPixelPet(
    style: RefreshAnimationStyle,
    motion: RefreshFigureMotion
) {
    val rows = if (style == RefreshAnimationStyle.PIXEL_CAT) CatRows else DogRows
    val cell = size.minDimension / PET_GRID_SIZE
    val originX = (size.width - cell * rows.first().length) / 2f
    val originY = (size.height - cell * rows.size) / 2f
    // Closing the eyes is *removing* the dark eye cells and drawing an arc
    // in their place: the arcs sit at the same place and are wider than the
    // eyes, so the face reads as smiling rather than as two missing pixels.
    val happy = motion.clock > 0f && (motion.clock % 1f) < BLINK_CLOSED_SHARE
    rows.forEachIndexed { row, line ->
        line.forEachIndexed { col, symbol ->
            if (happy && symbol == 'E') return@forEachIndexed
            val colour = pixelColor(symbol) ?: return@forEachIndexed
            drawRect(
                colour,
                topLeft = Offset(originX + col * cell, originY + row * cell),
                size = Size(cell, cell)
            )
        }
    }
    // Whiskers, faded in as the cat arrives: drawn over the face, so they
    // are the last marks of the body pass and stay put whether the eyes are
    // open or shut.
    if (style == RefreshAnimationStyle.PIXEL_CAT) {
        val whiskerAlpha = ((motion.seated - 0.3f) / 0.7f).coerceIn(0f, 1f)
        if (whiskerAlpha > 0f) drawCatWhiskers(originX, originY, cell, whiskerAlpha)
    }
    if (!happy) return
    val span = if (style == RefreshAnimationStyle.PIXEL_CAT) 2f else 1f
    eyeCentres(style).forEach { (col, row) ->
        val width = cell * span * 1.3f
        val cx = originX + (col + span / 2f) * cell
        val cy = originY + (row + 0.5f) * cell
        drawArc(
            color = PixelInk,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(cx - width / 2f, cy - cell * 0.45f),
            size = Size(width, cell * 0.9f),
            style = Stroke(width = cell * 0.34f)
        )
    }
}

/**
 * Whiskers, faded in as the cat arrives: two ink strokes a side. Without
 * them the face reads as a grid of squares rather than a cat, and they are
 * the only asymmetric mark on the figure, which is what gives it a front.
 */
private fun DrawScope.drawCatWhiskers(
    originX: Float,
    originY: Float,
    cell: Float,
    alpha: Float
) {
    // Two strokes a side, walked as -1 and +1 rather than a list, because this
    // runs inside the draw block for every frame of a pull.
    for (side in -1..1 step 2) {
        for (step in 0..1) {
            val s = side.toFloat()
            val y = originY + (8.1f + step * 0.55f) * cell
            drawLine(
                color = PixelInk.copy(alpha = alpha * 0.7f),
                start = Offset(originX + (7f + s * 2.6f) * cell, y),
                end = Offset(originX + (7f + s * 4.6f) * cell, y + (step - 0.5f) * cell * 0.6f),
                strokeWidth = cell * 0.45f
            )
        }
    }
}

// The pixel figures' arrival. All three share these, so a cat and the ball
// beside it in the chip row cannot disagree about how "arrived" looks.
private const val PIXEL_START_SCALE = 0.5f
private const val PIXEL_SEATED_SCALE = 0.96f
private const val PIXEL_RISE_FRACTION = 0.16f
private const val PIXEL_BOB_FRACTION = 0.03f
private const val PIXEL_TILT_DEGREES = 2.5f

/** The first half of each turn is closed eyes, the second open. */
private const val BLINK_CLOSED_SHARE = 0.5f

// ---------------------------------------------------------------------------
// The palette and the grids.
//
// '.' is transparent and every other character is one entry of the palette
// below. The cat and the dog are 14 cells wide; the ball is 17 a side, split
// into a dome and a lower half because the lower half's band moves while the
// dome does not.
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
private val PixelBallDeep = Color(0xFFD9342B)
private val PixelBallCream = Color(0xFFFFE8C9)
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
    'S' -> PixelSparkle
    'n' -> PixelBallNavy
    else -> null
}

/** The ball's grid is square, [BALL_CELLS] a side. */
private const val BALL_CELLS = 17

/**
 * How many rows the rolling band can start on. Four, because the lower half
 * has four rows tall enough to carry a two-row band without it touching the
 * outline.
 */
private const val BALL_BAND_ROWS = 4

/**
 * The upper half of the ball: the dome, the glint, and the navy seam with the
 * button that straddles it. Every row is [BALL_CELLS] wide.
 */
private val BallTopRows = listOf(
    "......nnnnn......",
    "....nnnnnnnnn....",
    "...nnKKKKKKKnn...",
    "..nKKKKKKKKKKKn..",
    ".nKSSKKKKKKKKKKn.",
    "nKKSSKKKKKKKKKKKn",
    "nKKKKKKKKKKKKKKKn",
    "nKKKKKKnnnKKKKKKn",
    "nnnnnnnSSSnnnnnnn"
)

/**
 * The lower half. Only the coral body cells change when the band moves, so
 * the outline never has to be redrawn.
 */
private val BallBottomRows = listOf(
    "nRRRRRRnnnRRRRRRn",
    "nRRRRRRRRRRRRRRRn",
    "nRRRRRRRRRRRRRRRn",
    ".nRRRRRRRRRRRRRn.",
    "..nRRRRRRRRRRRn..",
    "...nnRRRRRRRnn...",
    "....nnRRRRRnn....",
    "......nnnnn......"
)

private const val PET_GRID_SIZE = 14f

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

/**
 * Eye centres as (column, row) cell coordinates of the eye's *first* cell,
 * for the happy arcs. The cat's eyes are two cells wide, the dog's one, so
 * the caller adds the span it knows. The ball has no face: its sparks pulse
 * instead.
 */
private fun eyeCentres(style: RefreshAnimationStyle): List<Pair<Float, Float>> = when (style) {
    RefreshAnimationStyle.PIXEL_CAT -> listOf(3f to 6f, 9f to 6f)
    RefreshAnimationStyle.PIXEL_DOG -> listOf(5f to 5f, 8f to 5f)
    else -> emptyList()
}

/** Draws a grid of cells, upper-left first, one `drawRect` per cell. */
private fun DrawScope.drawGrid(
    rows: List<String>,
    originX: Float,
    originY: Float,
    cell: Float
) {
    rows.forEachIndexed { row, line ->
        line.forEachIndexed { col, symbol ->
            val colour = pixelColor(symbol) ?: return@forEachIndexed
            drawRect(
                color = colour,
                topLeft = Offset(originX + col * cell, originY + row * cell),
                size = Size(cell, cell)
            )
        }
    }
}
