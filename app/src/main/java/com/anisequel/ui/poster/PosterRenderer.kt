package com.anisequel.ui.poster

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.anisequel.domain.poster.PosterDensity
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeAccent
import com.anisequel.domain.poster.PosterLayout
import com.anisequel.domain.poster.PosterTheme
import com.anisequel.domain.poster.PosterContent
import com.anisequel.domain.poster.PosterCustomText
import kotlin.math.roundToInt

/**
 * Everything the renderer needs that is not a Canvas.
 *
 * [customTexts] are the reader's extra lines for this title, filtered to visible
 * ones. The title and synopsis overrides already live in [content]; keeping them
 * there means the preview, the export and the "reset text" control all read one
 * value instead of three.
 */
internal data class PosterRenderModel(
    val content: PosterContent,
    val design: PosterDesign,
    val customTexts: List<PosterCustomText> = emptyList()
)

/**
 * The measurements shared by the five layouts.
 *
 * A poster is drawn in "design pixels": every x, y and font size is multiplied by
 * [unit], which is 1 at 1080px wide and 2 at 4K. That is what lets the same code
 * draw an 1080px preview-sized frame and a 4096px export without a second layout
 * pass. Density is separate from size - it is the reader choosing air, not the
 * output choosing resolution - so it only moves margins and gaps.
 */
internal class PosterFrame(
    val model: PosterRenderModel,
    val artwork: PosterArtwork,
    val typography: PosterTypography,
    val width: Float,
    val height: Float
) {
    val design: PosterDesign get() = model.design
    val content: PosterContent get() = model.content
    val palette: PosterPalette = posterPalette(design.theme, content.accentArgb)
    val unit: Float = width / 1080f
    /**
     * Air, as a multiplier on the shipped margins and gaps.
     *
     * Density and the spacing slider multiply here, in one place, and the layouts
     * read `margin`/`gutter` rather than reaching for `design.spacing` themselves.
     * Applying it in both spots is how the same poster ended up with a spacing
     * slider that moved its margins twice as far as its gaps.
     */
    val spacing: Float = when (design.density) {
        PosterDensity.COMPACT -> 0.78f
        PosterDensity.BALANCED -> 1f
        PosterDensity.ROOMY -> 1.24f
    } * design.spacing
    val margin: Float = width * 0.074f * spacing
    val gutter: Float = width * 0.032f * spacing
    val measurer = typography.measure()
    val isCinematic = design.theme == PosterTheme.CINEMATIC
    val isMagazine = design.theme == PosterTheme.MAGAZINE
    val isColorful = design.theme == PosterTheme.COLORFUL
    val isNoir = design.theme == PosterTheme.NOIR
    val isZine = design.theme == PosterTheme.ZINE
    /** The themes that put the title over artwork rather than under it. */
    val artOwnsFrame = design.theme == PosterTheme.CINEMATIC || isNoir

    /** The episode headline, or null when the element is off or the title has none. */
    val episodeCount: String?
        get() = content.episodeCount?.takeIf { shows(PosterElement.EPISODES) }

    /** The colour of the episode headline, before any effect is drawn behind it. */
    val episodeInk: Color
        get() = when (design.episodeAccent) {
            PosterEpisodeAccent.INK -> palette.ink
            PosterEpisodeAccent.ACCENT -> palette.accent
            // The ink that is legible *on* the accent, so a paper-coloured headline
            // is a headline on an accent swatch rather than invisible on the poster.
            PosterEpisodeAccent.PAPER -> palette.ink.takeIf { palette.accent != it } ?: palette.paper
            PosterEpisodeAccent.SECOND_INK -> palette.accentInk
        }

    /** The art a cover-shaped slot should show, if the element is on and art arrived. */
    val coverImage: ImageBitmap?
        get() = artwork.cover ?: artwork.banner
    val heroImage: ImageBitmap?
        get() = artwork.hero

    fun shows(element: PosterElement): Boolean = content.shows(element, design)

    val showsCoverArt: Boolean get() = shows(PosterElement.COVER) && coverImage != null
    val showsHeroArt: Boolean get() = shows(PosterElement.COVER) && heroImage != null

    /** The facts shown as a running line, in reading order. */
    fun metaLine(exclude: Set<PosterElement> = emptySet()): String {
        val order = listOf(
            PosterElement.EPISODES to "eps",
            PosterElement.CHAPTERS to "ch",
            PosterElement.VOLUMES to "vols",
            PosterElement.SEASON to "",
            PosterElement.RELEASE to "",
            PosterElement.STATUS to "",
            PosterElement.FORMAT to "",
            PosterElement.DURATION to "",
            PosterElement.COUNTRY to ""
        )
        return order.mapNotNull { (element, suffix) ->
            // The count is headlined beside the score, so repeating it here printed
            // "12 eps" twice on the same poster - and the run is the one place a
            // reader could not see it.
            if (element == PosterElement.EPISODES && episodeCount != null) return@mapNotNull null
            if (element in exclude || !shows(element)) return@mapNotNull null
            val value = content.facts.firstOrNull { it.element == element }?.value
                ?: return@mapNotNull null
            if (suffix.isBlank()) value else "$value $suffix"
        }.joinToString("  ·  ")
    }

    fun scoreText(): String? =
        if (shows(PosterElement.SCORE)) content.score else null

    fun rankText(): String? =
        if (!shows(PosterElement.RANK)) {
            null
        } else {
            content.facts.firstOrNull { it.element == PosterElement.RANK }?.value
        }

    fun credits(): List<Pair<String, String>> = buildList {
        if (shows(PosterElement.STUDIO)) {
            content.studio?.let { add("Studio" to it) }
        }
        if (shows(PosterElement.AUTHOR)) {
            content.author?.let { add("Author" to it) }
        }
        if (shows(PosterElement.ARTIST)) {
            content.artist?.let { add("Artist" to it) }
        }
    }

    val visibleCustomTexts: List<PosterCustomText>
        get() = model.customTexts.filter { it.visible && it.text.isNotBlank() }
}

/** Draws the complete poster. The preview and the export call exactly this. */
internal fun DrawScope.drawPoster(
    model: PosterRenderModel,
    artwork: PosterArtwork,
    typography: PosterTypography,
    width: Float,
    height: Float
) {
    val frame = PosterFrame(
        model = model,
        artwork = artwork,
        typography = typography,
        width = width,
        height = height
    )
    drawPosterBackground(frame)
    when (model.design.layout) {
        PosterLayout.STACK -> drawStackLayout(frame)
        PosterLayout.SPLIT -> drawSplitLayout(frame)
        PosterLayout.SPOTLIGHT -> drawSpotlightLayout(frame)
        PosterLayout.EDITORIAL -> drawEditorialLayout(frame)
        PosterLayout.BANNER -> drawBannerLayout(frame)
    }
    drawPosterFrameLines(frame)
}

private fun DrawScope.drawPosterBackground(frame: PosterFrame) {
    val palette = frame.palette
    val width = frame.width
    val height = frame.height
    when (frame.design.theme) {
        PosterTheme.MINIMAL -> {
            drawRect(palette.paper)
            // The paper's own edge, not a frame: one hairline near each end keeps
            // the empty space reading as a printed margin rather than a crop.
            drawLine(
                color = palette.hairline,
                start = Offset(frame.margin * 0.45f, frame.margin * 0.7f),
                end = Offset(width - frame.margin * 0.45f, frame.margin * 0.7f),
                strokeWidth = frame.unit.coerceAtLeast(1f)
            )
            drawLine(
                color = palette.hairline,
                start = Offset(frame.margin * 0.45f, height - frame.margin * 0.7f),
                end = Offset(width - frame.margin * 0.45f, height - frame.margin * 0.7f),
                strokeWidth = frame.unit.coerceAtLeast(1f)
            )
        }

        PosterTheme.CINEMATIC -> {
            drawRect(palette.paper)
            if (frame.showsHeroArt) {
                val hero = frame.heroImage
                if (hero != null) {
                    drawPosterArt(
                        image = hero,
                        rect = Rect(0f, 0f, width, height),
                        corner = 0f,
                        alpha = 0.28f
                    )
                }
            }
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.18f),
                    0.38f to Color.Black.copy(alpha = 0.52f),
                    0.72f to Color.Black.copy(alpha = 0.82f),
                    1f to Color.Black.copy(alpha = 0.94f)
                ),
                size = androidx.compose.ui.geometry.Size(width, height)
            )
        }

        PosterTheme.COLORFUL -> {
            val second = mix(palette.paper, palette.accent, 0.22f)
            drawRect(
                brush = Brush.linearGradient(
                    0f to palette.paper,
                    0.55f to second,
                    1f to mix(palette.paper, palette.accent, 0.38f)
                ),
                size = androidx.compose.ui.geometry.Size(width, height)
            )
            drawCircle(
                color = palette.accent.copy(alpha = 0.20f),
                radius = width * 0.38f,
                center = Offset(width * 0.92f, height * 0.10f)
            )
            drawCircle(
                color = mix(palette.paper, palette.accent, 0.55f).copy(alpha = 0.55f),
                radius = width * 0.18f,
                center = Offset(width * 0.07f, height * 0.82f)
            )
            drawRect(
                color = palette.accent,
                size = androidx.compose.ui.geometry.Size(width, 12f * frame.unit)
            )
        }

        PosterTheme.MAGAZINE -> {
            drawRect(palette.paper)
            drawRect(
                color = palette.accent,
                size = androidx.compose.ui.geometry.Size(width, 10f * frame.unit)
            )
            // Hairline column rules are what make the paper read as a spread even
            // when the active layout is not the two-column one.
            val ruleTop = height * 0.075f
            val ruleBottom = height * 0.925f
            drawLine(
                color = palette.hairline.copy(alpha = 0.5f),
                start = Offset(frame.margin, ruleTop),
                end = Offset(width - frame.margin, ruleTop)
            )
            drawLine(
                color = palette.hairline.copy(alpha = 0.5f),
                start = Offset(frame.margin, ruleBottom),
                end = Offset(width - frame.margin, ruleBottom)
            )
            drawRect(
                color = palette.accent.copy(alpha = 0.08f),
                topLeft = Offset(frame.margin, height * 0.82f),
                size = androidx.compose.ui.geometry.Size(width - frame.margin * 2f, height * 0.10f)
            )
        }

        PosterTheme.NOIR -> {
            drawRect(palette.paper)
            // A picture is a texture here, not the composition: a dimmed panel on
            // black rather than the frame's subject. Cinematic already lets the art
            // own the poster, so a second theme doing the same thing would be a
            // recolour of it.
            val hero = if (frame.showsHeroArt) frame.heroImage else null
            if (hero != null) {
                drawPosterArt(
                    image = hero,
                    rect = Rect(0f, 0f, width, height * 0.42f),
                    corner = 0f,
                    alpha = 0.34f
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.45f to Color.Transparent,
                        1f to palette.paper
                    ),
                    topLeft = Offset(0f, 0f),
                    size = androidx.compose.ui.geometry.Size(width, height * 0.42f)
                )
            }
            // One hot rule under the header, which is the only ornament it needs.
            drawRect(
                color = palette.accent,
                topLeft = Offset(0f, height * 0.42f),
                size = androidx.compose.ui.geometry.Size(width, 3f * frame.unit)
            )
        }

        PosterTheme.ZINE -> {
            drawRect(palette.paper)
            // A second ink laid down as two flat fields, no gradient: the whole
            // point of the theme is that a photocopier could have made it.
            drawRect(
                color = palette.accent.copy(alpha = 0.14f),
                topLeft = Offset(0f, 0f),
                size = androidx.compose.ui.geometry.Size(width * 0.58f, height)
            )
            drawRect(
                color = palette.accent,
                topLeft = Offset(width * 0.58f, 0f),
                size = androidx.compose.ui.geometry.Size(6f * frame.unit, height)
            )
            // A registration cross, the printer's proof mark, in the corner.
            val cross = 14f * frame.unit
            val crossX = width - frame.margin * 0.6f
            val crossY = frame.margin * 0.6f
            drawLine(
                color = palette.ink.copy(alpha = 0.35f),
                start = Offset(crossX - cross, crossY),
                end = Offset(crossX + cross, crossY),
                strokeWidth = frame.unit
            )
            drawLine(
                color = palette.ink.copy(alpha = 0.35f),
                start = Offset(crossX, crossY - cross),
                end = Offset(crossX, crossY + cross),
                strokeWidth = frame.unit
            )
        }
    }
}

private fun DrawScope.drawPosterFrameLines(frame: PosterFrame) {
    val palette = frame.palette
    when (frame.design.theme) {
        PosterTheme.CINEMATIC -> {
            val bar = 18f * frame.unit
            drawRect(Color.Black, size = androidx.compose.ui.geometry.Size(frame.width, bar))
            drawRect(
                Color.Black,
                topLeft = Offset(0f, frame.height - bar),
                size = androidx.compose.ui.geometry.Size(frame.width, bar)
            )
            drawRect(
                color = palette.accent.copy(alpha = 0.55f),
                topLeft = Offset(24f * frame.unit, 24f * frame.unit),
                size = androidx.compose.ui.geometry.Size(
                    frame.width - 48f * frame.unit,
                    frame.height - 48f * frame.unit
                ),
                style = Stroke(width = 1.2f * frame.unit)
            )
        }

        PosterTheme.MAGAZINE -> {
            drawRect(
                color = palette.accent,
                topLeft = Offset(0f, frame.height - 5f * frame.unit),
                size = androidx.compose.ui.geometry.Size(frame.width, 5f * frame.unit)
            )
        }

        PosterTheme.MINIMAL -> {
            drawRect(
                color = palette.hairline,
                topLeft = Offset(frame.margin, frame.margin * 0.7f),
                size = androidx.compose.ui.geometry.Size(
                    frame.width - frame.margin * 2f,
                    frame.unit
                )
            )
        }

        PosterTheme.COLORFUL -> Unit

        // Noir has no border: its brackets are drawn by the layout that knows where
        // the picture is (Stack and Banner, around the art). Framing the whole page
        // as well drew two sets of arms in two different places on one poster.
        PosterTheme.NOIR -> Unit

        PosterTheme.ZINE -> {
            // A hard black frame around the trim: a printed sheet has an edge.
            drawRect(
                color = palette.ink,
                topLeft = Offset.Zero,
                size = androidx.compose.ui.geometry.Size(frame.width, frame.height),
                style = Stroke(width = 4f * frame.unit)
            )
        }
    }
}

/**
 * Draws [image] cropped to [rect], preserving its aspect ratio.
 *
 * The rectangle is the frame's aspect, the image is not, and a poster must never
 * stretch a face to fill a slot. The source rectangle is the largest centred crop
 * with the destination's ratio, so the picture loses edges rather than shape.
 */
internal fun DrawScope.drawPosterArt(
    image: ImageBitmap,
    rect: Rect,
    corner: Float,
    alpha: Float = 1f
) {
    if (rect.width <= 0f || rect.height <= 0f) return
    val path = Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(corner, corner)))
    }
    clipPath(path) {
        val destinationRatio = rect.width / rect.height
        val sourceRatio = image.width.toFloat() / image.height.toFloat()
        val sourceWidth: Int
        val sourceHeight: Int
        if (sourceRatio > destinationRatio) {
            sourceHeight = image.height
            sourceWidth = (image.height * destinationRatio).roundToInt().coerceAtLeast(1)
        } else {
            sourceWidth = image.width
            sourceHeight = (image.width / destinationRatio).roundToInt().coerceAtLeast(1)
        }
        val sourceX = (image.width - sourceWidth) / 2
        val sourceY = (image.height - sourceHeight) / 2
        drawImage(
            image = image,
            srcOffset = IntOffset(sourceX, sourceY),
            srcSize = IntSize(sourceWidth, sourceHeight),
            dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
            dstSize = IntSize(rect.width.roundToInt(), rect.height.roundToInt()),
            alpha = alpha,
            filterQuality = FilterQuality.High
        )
    }
}

/** Draws a measured text layout at its top-left corner, optionally recoloured. */
internal fun DrawScope.drawPosterText(
    layout: TextLayoutResult,
    x: Float,
    y: Float,
    color: Color = Color.Unspecified
) {
    drawText(textLayoutResult = layout, color = color, topLeft = Offset(x, y))
}

/** A solid or dashed horizontal rule. */
internal fun DrawScope.posterRule(
    x: Float,
    y: Float,
    width: Float,
    color: Color,
    thickness: Float,
    dashed: Boolean = false
) {
    drawLine(
        color = color,
        start = Offset(x, y),
        end = Offset(x + width, y),
        strokeWidth = thickness,
        pathEffect = if (dashed) {
            PathEffect.dashPathEffect(floatArrayOf(thickness * 2f, thickness * 2f))
        } else {
            null
        }
    )
}

internal fun mix(from: Color, to: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = from.alpha + (to.alpha - from.alpha) * t
    )
}
