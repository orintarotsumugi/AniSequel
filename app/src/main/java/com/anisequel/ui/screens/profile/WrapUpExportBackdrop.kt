/*
 * Export backdrop drawing: motif layers, gradient, solid and clear backgrounds
 * with the dim slider. Split from WrapUpExportRenderer.kt to keep each file
 * focused on one job.
 *
 * Background modes, the clear/standard coupling and the dim curve are adapted
 * behaviour from AniSync (https://github.com/Marco-9456/AniSync) by Marco-9456 /
 * Mohammed.Aldakhil (https://github.com/Marco-9456), licensed under the GNU
 * General Public License v3.0. Upstream reference:
 * presentation/share/cards/ShareCardScaffold.kt (CardBackdrop, dimmed(),
 * GradientMidMix and the scrim constants). The motif layers themselves are
 * AniSequel's own offline artwork, since the animated/live backgrounds here do
 * not need a cover image from the network. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import kotlin.math.pow

/**
 * Scales a darkening drawn at the default dim to [dim]. Applying it twice is the
 * same as dimming the result again, so the AniSync default of 0.4 gives the
 * frames exactly and the slider moves smoothly on either side.
 */
internal fun shareDimmed(atDefault: Float, dim: Float): Float =
    (1f - (1f - atDefault).pow(dim / WRAP_UP_DEFAULT_DIM)).coerceIn(0f, 1f)

/** The template's own fill: the colour Solid shows and Gradient fades into. */
private fun WrapUpExportPalette.solidFill(): Color = backgroundBottom

internal fun DrawScope.drawShareBackground(
    options: WrapUpExportOptions,
    width: Float,
    height: Float
) {
    val palette = options.palette
    when (options.background) {
        WrapUpExportBackground.CLEAR -> Unit
        WrapUpExportBackground.SOLID -> drawRect(
            color = palette.solidFill(),
            topLeft = Offset.Zero,
            size = Size(width, height)
        )

        WrapUpExportBackground.GRADIENT -> drawShareGradientBackground(
            palette = palette,
            dim = options.dim,
            width = width,
            height = height
        )

        WrapUpExportBackground.MOTIF -> {
            drawShareMotifBackground(options.template, palette, width, height)
            // Scrim over the motifs, scaled with the dim slider. The solid colour
            // is the template's own fill, so dimming darkens dark cards and
            // lightens light cards without a second tone table.
            val solid = palette.solidFill()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to solid.copy(alpha = shareDimmed(MOTIF_SCRIM_TOP, options.dim)),
                    0.5f to solid.copy(alpha = shareDimmed(MOTIF_SCRIM_MIDDLE, options.dim)),
                    1f to solid.copy(alpha = shareDimmed(MOTIF_SCRIM_BOTTOM, options.dim)),
                    startY = 0f,
                    endY = height
                ),
                topLeft = Offset.Zero,
                size = Size(width, height)
            )
        }
    }
}

private fun DrawScope.drawShareGradientBackground(
    palette: WrapUpExportPalette,
    dim: Float,
    width: Float,
    height: Float
) {
    val solid = palette.solidFill()
    val top = lerp(solid, palette.accent, GRADIENT_TOP_MIX)
    // The dim slider moves the midpoint toward the solid colour, mirroring
    // AniSync's dimmed(GradientMidMix, dim): higher dim = quieter accent wash.
    val middle = lerp(top, solid, shareDimmed(GRADIENT_MID_MIX, dim))
    drawRect(
        brush = Brush.verticalGradient(
            0f to top,
            0.5f to middle,
            1f to solid,
            startY = 0f,
            endY = height
        ),
        topLeft = Offset.Zero,
        size = Size(width, height)
    )
}

private fun DrawScope.drawShareMotifBackground(
    template: WrapUpExportTemplate,
    palette: WrapUpExportPalette,
    width: Float,
    height: Float
) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(palette.backgroundTop, palette.backgroundBottom),
            startY = 0f,
            endY = height
        ),
        topLeft = Offset.Zero,
        size = Size(width, height)
    )
    // Decorative points were authored against the 1080 x 1920 Story canvas.
    // Scaling their vertical positions with the page keeps a square or tall
    // standard card from leaving the motifs bunched at the top.
    val yScale = (height / WRAP_UP_SHARE_HEIGHT.toFloat()).coerceIn(0.5f, 2.5f)
    fun point(x: Float, y: Float): Offset = Offset(x, y * yScale)
    when (template) {
        WrapUpExportTemplate.AURORA -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.22f),
                radius = 360f,
                center = point(width - 60f, 120f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.14f),
                radius = 260f,
                center = Offset(80f, height - 280f)
            )
        }

        WrapUpExportTemplate.MIDNIGHT -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.18f),
                radius = 340f,
                center = point(width - 40f, 150f)
            )
            drawCircle(
                color = palette.accentMint.copy(alpha = 0.10f),
                radius = 250f,
                center = Offset(40f, height - 210f)
            )
            SHARE_STAR_FIELD.forEachIndexed { index, star ->
                drawCircle(
                    color = if (index % 3 == 0) palette.onSurface else palette.accent,
                    radius = if (index % 4 == 0) 3.5f else 2f,
                    center = point(star.x, star.y),
                    alpha = if (index % 2 == 0) 0.55f else 0.32f
                )
            }
            for (line in 0..4) {
                val y = height - 120f - line * 34f
                drawLine(
                    color = palette.accent.copy(alpha = 0.08f),
                    start = Offset(0f, y),
                    end = Offset(width, y - 70f),
                    strokeWidth = 2f
                )
            }
        }

        WrapUpExportTemplate.SUNSET -> {
            val sun = point(width - 110f, 250f)
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.16f),
                radius = 180f,
                center = sun
            )
            listOf(230f, 300f, 370f).forEachIndexed { index, radius ->
                drawCircle(
                    color = palette.accentWarm.copy(alpha = 0.14f - index * 0.03f),
                    radius = radius,
                    center = sun,
                    style = Stroke(width = 3f)
                )
            }
            drawCircle(
                color = palette.accent.copy(alpha = 0.14f),
                radius = 310f,
                center = Offset(60f, height - 210f)
            )
            for (line in 0..4) {
                val y = height - 90f - line * 30f
                drawLine(
                    color = palette.accent.copy(alpha = 0.10f),
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 2f
                )
            }
        }

        WrapUpExportTemplate.SAKURA -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.18f),
                radius = 330f,
                center = point(width - 70f, 130f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.12f),
                radius = 270f,
                center = Offset(70f, height - 220f)
            )
            SHARE_PETAL_FIELD.forEachIndexed { index, (petal, degrees) ->
                val center = point(petal.x, petal.y)
                rotate(degrees = degrees, pivot = center) {
                    drawOval(
                        color = if (index % 2 == 0) {
                            palette.accent.copy(alpha = 0.24f)
                        } else {
                            palette.accentWarm.copy(alpha = 0.18f)
                        },
                        topLeft = Offset(center.x - 28f, center.y - 11f),
                        size = Size(56f, 22f)
                    )
                }
            }
        }

        WrapUpExportTemplate.NEON_GRID -> {
            val sun = point(width - 180f, 320f)
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.12f),
                radius = 320f,
                center = point(width - 80f, 120f)
            )
            drawCircle(
                color = palette.accent.copy(alpha = 0.14f),
                radius = 280f,
                center = Offset(50f, height - 190f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.10f),
                radius = 210f,
                center = sun
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.20f),
                radius = 148f,
                center = sun
            )
            listOf(190f, 232f, 274f).forEachIndexed { index, radius ->
                drawCircle(
                    color = palette.accentWarm.copy(alpha = 0.15f - index * 0.03f),
                    radius = radius,
                    center = sun,
                    style = Stroke(width = 3f)
                )
            }
            // Perspective floor grid: horizontal rungs bunch toward the horizon
            // and vertical rails converge on the horizon's centre.
            val horizon = height * 0.62f
            drawLine(
                color = palette.accent.copy(alpha = 0.28f),
                start = Offset(0f, horizon),
                end = Offset(width, horizon),
                strokeWidth = 3f
            )
            for (line in 0..7) {
                val t = line / 7f
                val y = horizon + (height - horizon) * (t * t)
                drawLine(
                    color = palette.accent.copy(alpha = 0.14f + t * 0.07f),
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 2f
                )
            }
            for (rail in -8..8) {
                val bottomX = width / 2f + rail * (width / 8f)
                drawLine(
                    color = palette.accent.copy(alpha = 0.13f),
                    start = Offset(width / 2f, horizon),
                    end = Offset(bottomX, height),
                    strokeWidth = 2f
                )
            }
        }

        WrapUpExportTemplate.MANGA_INK -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.16f),
                radius = 330f,
                center = point(width - 80f, 150f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.08f),
                radius = 280f,
                center = Offset(50f, height - 220f)
            )
            for (line in 0..5) {
                val y = height * (0.22f + line * 0.14f)
                drawLine(
                    color = palette.accent.copy(alpha = 0.11f),
                    start = Offset(0f, y),
                    end = Offset(width, y - 48f),
                    strokeWidth = 5f
                )
            }
            drawCircle(
                color = palette.onSurface.copy(alpha = 0.09f),
                radius = 190f,
                center = point(width - 150f, 360f),
                style = Stroke(width = 4f)
            )
        }

        WrapUpExportTemplate.FOREST -> {
            drawCircle(
                color = palette.accent.copy(alpha = 0.15f),
                radius = 340f,
                center = point(width - 70f, 140f)
            )
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.10f),
                radius = 260f,
                center = Offset(60f, height - 220f)
            )
            for (line in 0..4) {
                val y = height - 110f - line * 46f
                drawLine(
                    color = palette.accent.copy(alpha = 0.10f),
                    start = Offset(0f, y),
                    end = Offset(width, y - 160f),
                    strokeWidth = 3f
                )
            }
            SHARE_STAR_FIELD.take(9).forEachIndexed { index, star ->
                drawCircle(
                    color = palette.accentMint,
                    radius = if (index % 3 == 0) 3f else 2f,
                    center = point(star.x, star.y),
                    alpha = if (index % 2 == 0) 0.28f else 0.16f
                )
            }
        }

        WrapUpExportTemplate.GILDED -> {
            val glow = point(width - 80f, 150f)
            drawCircle(
                color = palette.accentWarm.copy(alpha = 0.15f),
                radius = 350f,
                center = glow
            )
            drawCircle(
                color = palette.accent.copy(alpha = 0.11f),
                radius = 300f,
                center = Offset(50f, height - 190f)
            )
            listOf(210f, 280f, 350f, 420f).forEachIndexed { index, radius ->
                drawCircle(
                    color = palette.accent.copy(alpha = 0.17f - index * 0.03f),
                    radius = radius,
                    center = glow,
                    style = Stroke(width = 3f)
                )
            }
            // Art-deco arcs rise from the bottom-left corner while thin rays
            // fan across the page, echoing gilded print frames.
            val arcCenter = Offset(0f, height)
            listOf(300f, 410f, 520f, 630f).forEachIndexed { index, radius ->
                drawCircle(
                    color = palette.accentWarm.copy(alpha = 0.10f - index * 0.015f),
                    radius = radius,
                    center = arcCenter,
                    style = Stroke(width = 3f)
                )
            }
            for (line in 0..6) {
                val y = height * (0.28f + line * 0.09f)
                drawLine(
                    color = palette.accent.copy(alpha = 0.055f),
                    start = Offset(0f, y),
                    end = Offset(width, y - 130f),
                    strokeWidth = 2f
                )
            }
        }
    }
}

private const val MOTIF_SCRIM_TOP = 0.20f
private const val MOTIF_SCRIM_MIDDLE = 0.34f
private const val MOTIF_SCRIM_BOTTOM = 0.52f
private const val GRADIENT_TOP_MIX = 0.42f
private const val GRADIENT_MID_MIX = 0.62f

private val SHARE_STAR_FIELD = listOf(
    Offset(92f, 126f), Offset(214f, 86f), Offset(340f, 170f), Offset(468f, 104f),
    Offset(612f, 196f), Offset(742f, 96f), Offset(846f, 214f), Offset(962f, 132f),
    Offset(996f, 520f), Offset(78f, 610f), Offset(930f, 780f), Offset(154f, 1040f),
    Offset(1002f, 1120f), Offset(70f, 1390f), Offset(944f, 1480f), Offset(184f, 1560f),
    Offset(840f, 1720f), Offset(516f, 1810f)
)

private val SHARE_PETAL_FIELD = listOf(
    Offset(116f, 236f) to -28f, Offset(292f, 142f) to 34f, Offset(462f, 248f) to -12f,
    Offset(650f, 118f) to 48f, Offset(836f, 234f) to -38f, Offset(980f, 382f) to 22f,
    Offset(92f, 770f) to 42f, Offset(998f, 860f) to -26f, Offset(156f, 1160f) to 18f,
    Offset(936f, 1330f) to -34f, Offset(108f, 1560f) to 30f, Offset(858f, 1718f) to -18f,
    Offset(620f, 1846f) to 42f
)
