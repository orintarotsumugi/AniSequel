package com.anisequel.ui.components.seasonal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.anisequel.domain.seasonal.SeasonalEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The winter snowflake family, picked by variant from one dispatcher.
 *
 * ## Design
 *
 * Real snow crystals grow on a hexagonal lattice, so every branch in these
 * drawings leaves its arm at 60° (or a multiple of it) and every flake keeps
 * strict six-fold symmetry. The set covers the shapes a reader can actually
 * name at particle size: a classic stellar dendrite, a fern with three branch
 * pairs, a flat hexagonal plate, a dense crystal with a hexagonal core, a
 * cluster of columnar needles, and the soft graupel grain that low-end quality
 * falls back to.
 *
 * ## Why the strokes are batched into paths
 *
 * The previous drawings issued one drawLine per arm segment and one drawCircle
 * per tip - up to forty draw calls per flake per frame at the busiest sky. Each
 * flake now builds its arms, branches and core outlines into the caller's
 * scratch [Path] and strokes it twice (a wide soft halo under a crisp body).
 * The silhouette is the same kind of ink with a fraction of the calls, and the
 * path is reused so the loop allocates nothing per segment.
 *
 * [strokeFloor] reaches every drawing that has arms; the graupel grain is
 * stacked discs and no lines, so it is the one snow drawing that has nothing to
 * floor and is not given it.
 */

/**
 * The flake one variant of one winter shape is.
 *
 * [path] is caller-owned scratch space: every drawing resets it before building
 * its own outline, so one path can serve the whole frame loop.
 */
internal fun DrawScope.drawSnowflake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    variant: Int,
    path: Path,
    effect: SeasonalEffect,
    highDetail: Boolean,
    strokeFloor: Float
) {
    if (!highDetail) {
        drawPowderFlake(center, radius, palette, alpha, variant)
        return
    }
    when (effect) {
        SeasonalEffect.POWDER -> drawPowderFlake(center, radius, palette, alpha, variant)
        SeasonalEffect.CRYSTAL -> when (variant % 3) {
            1 -> drawFernFlake(center, radius, palette, alpha, strokeFloor, path)
            2 -> drawPlateFlake(center, radius, palette, alpha, path, strokeFloor)
            else -> drawCrystalFlake(center, radius, palette, alpha, strokeFloor, path)
        }
        SeasonalEffect.NEEDLE -> drawNeedleFlake(
            center, radius, palette, alpha, variant, strokeFloor, path
        )
        else -> when (variant % 5) {
            1 -> drawFernFlake(center, radius, palette, alpha, strokeFloor, path)
            2 -> drawPlateFlake(center, radius, palette, alpha, path, strokeFloor)
            3 -> drawNeedleFlake(center, radius, palette, alpha, 0, strokeFloor, path)
            4 -> drawPowderFlake(center, radius, palette, alpha, variant)
            else -> drawStellarFlake(center, radius, palette, alpha, strokeFloor, path)
        }
    }
}

/**
 * The classic dendrite: six arms, two 60° branch pairs and a crisp hexagonal heart.
 *
 * The hexagonal core is what separates a snow crystal from a starfish; it sits
 * at the junction where all six arms meet and is drawn from the same batched
 * path as the branches.
 */
private fun DrawScope.drawStellarFlake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    strokeFloor: Float,
    path: Path
) {
    val stroke = (radius * 0.115f).coerceAtLeast(max(0.55f, strokeFloor))
    val body = palette.base.copy(alpha = alpha)
    val soft = palette.light.copy(alpha = alpha * 0.17f)
    val detailed = radius >= 4.5f
    val core = radius * 0.27f

    path.reset()
    for (arm in 0 until 6) {
        val angle = arm * (PI.toFloat() / 3f)
        val dx = cos(angle)
        val dy = sin(angle)
        val ax = center.x + dx * radius
        val ay = center.y + dy * radius
        path.moveTo(center.x + dx * core, center.y + dy * core)
        path.lineTo(ax, ay)
        if (!detailed) continue
        for (pair in 0 until 2) {
            val jointAt = if (pair == 0) 0.48f else 0.72f
            val branchLength = radius * if (pair == 0) 0.29f else 0.18f
            val jx = center.x + dx * radius * jointAt
            val jy = center.y + dy * radius * jointAt
            for (side in -1..1 step 2) {
                val branchAngle = angle + side * (PI.toFloat() / 3f)
                path.moveTo(jx, jy)
                path.lineTo(
                    jx + cos(branchAngle) * branchLength,
                    jy + sin(branchAngle) * branchLength
                )
            }
        }
    }
    addHexagon(path, center, core)

    drawPath(
        path = path,
        color = soft,
        style = Stroke(width = stroke * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = body,
        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (detailed) {
        // Six tip beads are six tiny discs; one filled oval path costs one draw.
        path.reset()
        val tipRadius = radius * 0.048f
        for (arm in 0 until 6) {
            val angle = arm * (PI.toFloat() / 3f)
            val tipX = center.x + cos(angle) * radius
            val tipY = center.y + sin(angle) * radius
            path.addOval(
                Rect(
                    tipX - tipRadius,
                    tipY - tipRadius,
                    tipX + tipRadius,
                    tipY + tipRadius
                )
            )
        }
        drawPath(path, palette.light.copy(alpha = alpha * 0.9f))
    }
    drawCircle(palette.light.copy(alpha = alpha), radius * 0.105f, center)
    drawCircle(palette.deep.copy(alpha = alpha * 0.52f), radius * 0.048f, center)
}

/**
 * A fern: three 60° branch pairs per arm, longest near the base, with the core
 * left open so the layered canopy stays readable at small sizes.
 */
private fun DrawScope.drawFernFlake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    strokeFloor: Float,
    path: Path
) {
    val stroke = (radius * 0.095f).coerceAtLeast(max(0.5f, strokeFloor))
    val body = palette.base.copy(alpha = alpha)
    val soft = palette.light.copy(alpha = alpha * 0.15f)
    val detailed = radius >= 4.5f

    path.reset()
    for (arm in 0 until 6) {
        val angle = arm * (PI.toFloat() / 3f)
        val dx = cos(angle)
        val dy = sin(angle)
        path.moveTo(center.x, center.y)
        path.lineTo(center.x + dx * radius, center.y + dy * radius)
        if (!detailed) continue
        for (pair in 0 until 3) {
            val jointAt = 0.30f + pair * 0.21f
            val branchLength = radius * (0.32f - pair * 0.065f)
            val jx = center.x + dx * radius * jointAt
            val jy = center.y + dy * radius * jointAt
            for (side in -1..1 step 2) {
                val branchAngle = angle + side * (PI.toFloat() / 3f)
                val bx = jx + cos(branchAngle) * branchLength
                val by = jy + sin(branchAngle) * branchLength
                path.moveTo(jx, jy)
                path.lineTo(bx, by)
                // A short outward twig on the first pair is the detail that reads
                // as "fern" rather than "three plain forks" once the flake is
                // large enough to carry the extra stroke.
                if (pair == 0) {
                    val twigAngle = angle + side * (PI.toFloat() / 6f)
                    path.moveTo(jx + (bx - jx) * 0.56f, jy + (by - jy) * 0.56f)
                    path.lineTo(
                        jx + (bx - jx) * 0.56f + cos(twigAngle) * branchLength * 0.48f,
                        jy + (by - jy) * 0.56f + sin(twigAngle) * branchLength * 0.48f
                    )
                }
            }
        }
    }

    drawPath(
        path = path,
        color = soft,
        style = Stroke(width = stroke * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = body,
        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawCircle(palette.light.copy(alpha = alpha), radius * 0.085f, center)
    drawCircle(palette.deep.copy(alpha = alpha * 0.42f), radius * 0.035f, center)
}

/**
 * A plate: two nested hexagons, twelve alternating spokes and beaded vertices.
 *
 * The flattest crystal in the set, and the Snow chip's legend: a plate cannot be
 * mistaken for the dense dendrite that names Crystal two chips along the row.
 */
private fun DrawScope.drawPlateFlake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    path: Path,
    strokeFloor: Float
) {
    drawCircle(palette.light.copy(alpha = alpha * 0.07f), radius * 1.16f, center)
    val stroke = (radius * 0.085f).coerceAtLeast(max(0.5f, strokeFloor))
    val body = palette.base.copy(alpha = alpha)
    val deep = palette.deep.copy(alpha = alpha * 0.68f)
    val rimRadius = radius * 0.86f
    val innerRadius = radius * 0.43f

    buildHexagon(path, center, rimRadius)
    drawPath(path, body, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    buildHexagon(path, center, innerRadius)
    drawPath(path, deep, style = Stroke(stroke * 0.88f, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Long spokes to the corners and shorter spokes through the edge midpoints:
    // twelve directions is what turns a hexagon with a cross into a plate.
    path.reset()
    for (index in 0 until 6) {
        val corner = index * (PI.toFloat() / 3f)
        path.moveTo(
            center.x + cos(corner) * innerRadius,
            center.y + sin(corner) * innerRadius
        )
        path.lineTo(
            center.x + cos(corner) * rimRadius,
            center.y + sin(corner) * rimRadius
        )
        val edge = corner + PI.toFloat() / 6f
        path.moveTo(
            center.x + cos(edge) * innerRadius * 1.18f,
            center.y + sin(edge) * innerRadius * 1.18f
        )
        path.lineTo(
            center.x + cos(edge) * rimRadius * 0.82f,
            center.y + sin(edge) * rimRadius * 0.82f
        )
    }
    drawPath(
        path = path,
        color = body.copy(alpha = alpha * 0.72f),
        style = Stroke(stroke * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    val bead = palette.light.copy(alpha = alpha * 0.9f)
    path.reset()
    val beadRadius = radius * 0.046f
    for (index in 0 until 6) {
        val angle = index * (PI.toFloat() / 3f) + PI.toFloat() / 6f
        val beadX = center.x + cos(angle) * rimRadius * 0.94f
        val beadY = center.y + sin(angle) * rimRadius * 0.94f
        path.addOval(
            Rect(
                beadX - beadRadius,
                beadY - beadRadius,
                beadX + beadRadius,
                beadY + beadRadius
            )
        )
    }
    drawPath(path, bead)
    drawCircle(palette.light.copy(alpha = alpha), radius * 0.11f, center)
    drawCircle(deep, radius * 0.05f, center)
}

/**
 * A stellar dendrite with a third fine branch pair and a hexagonal core.
 *
 * The "look at that flake" drawing for the Crystal sky, and the one the Crystal
 * chip shows: six main arms, three 60° branch pairs and a lit hexagon at the
 * centre, all built into one path before it is stroked.
 */
private fun DrawScope.drawCrystalFlake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    strokeFloor: Float,
    path: Path
) {
    val stroke = (radius * 0.105f).coerceAtLeast(max(0.55f, strokeFloor))
    val body = palette.base.copy(alpha = alpha)
    val soft = palette.light.copy(alpha = alpha * 0.19f)
    val detailed = radius >= 4.5f
    val core = radius * 0.23f
    drawCircle(palette.light.copy(alpha = alpha * 0.085f), radius * 1.16f, center)

    path.reset()
    for (arm in 0 until 6) {
        val angle = arm * (PI.toFloat() / 3f)
        val dx = cos(angle)
        val dy = sin(angle)
        path.moveTo(center.x + dx * core, center.y + dy * core)
        path.lineTo(center.x + dx * radius, center.y + dy * radius)
        if (!detailed) continue
        for (pair in 0 until 3) {
            val jointAt = 0.36f + pair * 0.20f
            val branchLength = radius * (0.29f - pair * 0.06f)
            val jx = center.x + dx * radius * jointAt
            val jy = center.y + dy * radius * jointAt
            for (side in -1..1 step 2) {
                val branchAngle = angle + side * (PI.toFloat() / 3f)
                path.moveTo(jx, jy)
                path.lineTo(
                    jx + cos(branchAngle) * branchLength,
                    jy + sin(branchAngle) * branchLength
                )
            }
        }
    }
    addHexagon(path, center, core)

    drawPath(
        path = path,
        color = soft,
        style = Stroke(width = stroke * 2.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = body,
        style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (detailed) {
        path.reset()
        val tipRadius = radius * 0.05f
        for (arm in 0 until 6) {
            val angle = arm * (PI.toFloat() / 3f)
            val tipX = center.x + cos(angle) * radius
            val tipY = center.y + sin(angle) * radius
            path.addOval(
                Rect(
                    tipX - tipRadius,
                    tipY - tipRadius,
                    tipX + tipRadius,
                    tipY + tipRadius
                )
            )
        }
        drawPath(path, palette.light.copy(alpha = alpha * 0.92f))
    }
    drawCircle(palette.light.copy(alpha = alpha), radius * 0.115f, center)
    drawCircle(palette.deep.copy(alpha = alpha * 0.46f), radius * 0.045f, center)
}

/**
 * Columnar ice: one slim faceted prism, or a three-column cluster.
 *
 * Each column is a closed hexagonal prism path with a lit facet down one side
 * and a deeper facet down the other, rather than a plain round-capped line. At
 * particle size the pointed ends and the two-tone faces read as ice instead of a
 * scratch.
 */
private fun DrawScope.drawNeedleFlake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    variant: Int,
    strokeFloor: Float,
    path: Path
) {
    val cluster = variant % 2 == 1
    val arms = if (cluster) 3 else 1
    val startAngle = if (cluster) -0.42f else 0.18f
    val halfWidth = (radius * 0.105f).coerceAtLeast(max(strokeFloor * 0.85f, 0.7f))
    val body = palette.base.copy(alpha = alpha * 0.92f)
    val lit = palette.light.copy(alpha = alpha * 0.72f)
    val edge = palette.deep.copy(alpha = alpha * 0.55f)

    for (arm in 0 until arms) {
        val angle = startAngle + arm * 0.42f
        val ux = cos(angle)
        val uy = sin(angle)
        val nx = -uy
        val ny = ux
        val length = radius * if (cluster && arm != 1) 0.78f else 1f
        val tail = length * 0.84f
        val tipX = center.x + ux * length
        val tipY = center.y + uy * length
        val baseX = center.x - ux * tail
        val baseY = center.y - uy * tail

        path.reset()
        path.moveTo(tipX, tipY)
        path.lineTo(center.x + nx * halfWidth, center.y + ny * halfWidth)
        path.lineTo(baseX + nx * halfWidth * 0.72f, baseY + ny * halfWidth * 0.72f)
        path.lineTo(baseX - nx * halfWidth * 0.72f, baseY - ny * halfWidth * 0.72f)
        path.lineTo(center.x - nx * halfWidth, center.y - ny * halfWidth)
        path.close()
        drawPath(path, body)

        // Lit facet and shadow facet, each one open line down the prism.
        path.reset()
        path.moveTo(tipX, tipY)
        path.lineTo(center.x + nx * halfWidth * 0.36f, center.y + ny * halfWidth * 0.36f)
        path.lineTo(baseX + nx * halfWidth * 0.28f, baseY + ny * halfWidth * 0.28f)
        drawPath(
            path = path,
            color = lit,
            style = Stroke(
                width = (halfWidth * 0.34f).coerceAtLeast(0.35f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        path.reset()
        path.moveTo(center.x - nx * halfWidth * 0.92f, center.y - ny * halfWidth * 0.92f)
        path.lineTo(baseX - nx * halfWidth * 0.68f, baseY - ny * halfWidth * 0.68f)
        drawPath(
            path = path,
            color = edge,
            style = Stroke(width = halfWidth * 0.28f, cap = StrokeCap.Round)
        )
    }
    if (cluster) {
        drawCircle(palette.light.copy(alpha = alpha * 0.78f), radius * 0.075f, center)
    }
}

/**
 * Graupel: a small soft sphere made of translucent discs.
 *
 * Powder at fourteen dp cannot carry a six-armed silhouette - the arms collapse
 * into a grey smudge. A soft grain is what falling snow actually looks like
 * from a window, and it is also the cheap drawing low-end quality falls back to.
 */
private fun DrawScope.drawPowderFlake(
    center: Offset,
    radius: Float,
    palette: ParticlePalette,
    alpha: Float,
    variant: Int
) {
    val size = radius * when (variant % 3) {
        1 -> 0.72f
        2 -> 1.12f
        else -> 0.90f
    }
    drawCircle(palette.light.copy(alpha = alpha * 0.11f), size * 1.42f, center)
    drawCircle(
        palette.deep.copy(alpha = alpha * 0.22f),
        size * 0.94f,
        Offset(center.x + size * 0.15f, center.y + size * 0.17f)
    )
    drawCircle(palette.base.copy(alpha = alpha * 0.62f), size, center)
    drawCircle(palette.light.copy(alpha = alpha * 0.78f), size * 0.62f, center)
    drawCircle(
        palette.light.copy(alpha = alpha * 0.94f),
        size * 0.22f,
        Offset(center.x - size * 0.18f, center.y - size * 0.20f)
    )
}

/** Appends six hexagon edges to [path] without clearing existing subpaths. */
private fun addHexagon(path: Path, center: Offset, radius: Float) {
    for (corner in 0 until 6) {
        val angle = corner * (PI.toFloat() / 3f) + PI.toFloat() / 6f
        val x = center.x + cos(angle) * radius
        val y = center.y + sin(angle) * radius
        if (corner == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}

/** Resets [path] to one closed hexagon, for outlines drawn on their own. */
private fun buildHexagon(path: Path, center: Offset, radius: Float) {
    path.reset()
    addHexagon(path, center, radius)
}
