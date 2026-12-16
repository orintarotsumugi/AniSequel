package com.anisequel.ui.components.refresh

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.anisequel.domain.ui.RefreshAnimationStyle

/**
 * The mark inside each silhouette figure, sized from the canvas so it stays
 * fixed to the figure's body, and answering the same two things as the
 * figure itself: `seated` (how far the pull has come) and the refresh clock.
 *
 * No figure carries a face. The sun used to draw two pupils and a smile, and
 * the removed pixel pets had eyes; the requested look is Material's own
 * shapes, so Sunny keeps only its halo ring.
 *
 * [bodyScale] is the scale the silhouette was just drawn at. A mark at the
 * centre does not need it, an *offset* mark does: its place has to travel with
 * the body, or a cookie still growing toward the line wears its chips out in
 * the space around it. See [cookieChipPose].
 */
internal fun DrawScope.drawFigureDetail(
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
        // A soft halo ring that breathes with the refresh clock and closes
        // toward the sun as the finger nears the line - no face.
        RefreshAnimationStyle.SUNNY -> {
            drawCircle(
                color = highlight.copy(alpha = 0.25f + 0.3f * motion.breath),
                radius = radius * 0.32f * seat,
                center = centre,
                style = Stroke(width = radius * 0.035f)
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
        // The newer Material shapes are drawn as their own clean silhouettes:
        // no extra marks over them.
        RefreshAnimationStyle.CLAMSHELL,
        RefreshAnimationStyle.GHOST,
        RefreshAnimationStyle.BUN,
        RefreshAnimationStyle.PUFFY,
        RefreshAnimationStyle.FAN,
        RefreshAnimationStyle.ARCH,
        RefreshAnimationStyle.CUSTOM_GIF -> Unit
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
