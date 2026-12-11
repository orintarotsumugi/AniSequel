package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.anisequel.domain.poster.PosterTheme

/**
 * The plan under construction: fields, shapes and blocks in one place.
 *
 * The layouts talk to this rather than to the plan's constructor, so a layout reads
 * as a list of placements - "the headline starts here, three lines" - and the
 * question of how a style becomes paint is answered in another file. Shapes keep
 * their insertion order, which is the order the renderer paints them: fields, then
 * chips, then text, so a chip cannot end up over the label it was drawn for.
 */
internal class PosterScene(
    private val size: PosterSize,
    internal val planner: PosterPlanner,
    internal val theme: PosterThemeSpec,
    private val facts: PosterFacts,
    private val art: PosterArtwork
) {
    private val shapes = mutableListOf<PosterShape>()
    private val regions = LinkedHashMap<PosterRegion, Rect>()
    private var artPlaced = false

    val palette: PosterPaletteSpec get() = theme.palette
    val width: Float get() = size.width
    val height: Float get() = size.height
    val ratio: Float get() = size.ratio
    val wide: Boolean get() = size.wide
    val landscape: Boolean get() = size.width > size.height * 1.25f

    val margin: Float = planner.marginOf(size)
    val gutter: Float = planner.gutterOf(size)
    val columnLeft: Float = margin
    val columnWidth: Float = size.width - margin * 2f

    fun add(shape: PosterShape): PosterShape {
        if (shape.bounds.right - shape.bounds.left <= 0f || shape.bounds.bottom - shape.bounds.top <= 0f) {
            return shape
        }
        shapes += shape
        return shape
    }

    fun claim(region: PosterRegion, bounds: Rect) {
        regions[region] = bounds.intersect(Rect(0f, 0f, size.width, size.height))
    }

    fun blocks(): List<PosterTextBlock> = planner.takeBlocks()

    /**
     * A line the composition placed by hand, outside any column.
     *
     * A kicker travels with its own tick and a masthead is printed at the page's
     * masthead position, so neither takes the column alignment - they are placed at
     * the x the composition computed.
     */
    fun kickerText(): String = (facts.subtitle ?: facts.title).orEmpty()

    /**
     * The finished plan, with the trim guaranteed.
     *
     * The layouts are responsible for fitting their blocks - every height they
     * place was measured first - and this is the backstop that makes "nothing
     * outside the poster" a property of the plan rather than a hope about five
     * layouts: a line that would paint below the trim is dropped whole (never
     * clipped in half), a block left with no lines is dropped, and a shape is
     * clipped to the page or dropped if nothing of it is inside. On a frame the
     * layouts fitted well this changes nothing; on a squeezed custom frame it is
     * the difference between a shorter poster and a broken one.
     */
    fun finish(): PosterPlan {
        val keptShapes = shapes.mapNotNull { it.clippedTo(size) }
        val page = Rect(0f, 0f, size.width, size.height)
        val keptBlocks = blocks().mapNotNull { block ->
            val lines = block.lines.filter { line ->
                line.top >= 0f &&
                    line.top + block.style.lineHeight <= size.height + 1f &&
                    line.x >= -1f &&
                    line.x + line.width <= size.width + 1f
            }
            if (lines.isEmpty()) {
                null
            } else {
                block.copy(
                    lines = lines,
                    bounds = block.bounds.intersect(page).copy(
                        top = lines.minOf { it.top },
                        bottom = lines.maxOf { it.top } + block.style.lineHeight
                    )
                )
            }
        }
        return PosterPlan(
            size = size,
            theme = theme,
            layout = planner.design.layout,
            paper = palette.paper,
            background = keptShapes,
            blocks = keptBlocks,
            shapes = keptShapes,
            regions = regions
        )
    }

    // ---------------------------------------------------------------------------
    // The decorative vocabulary
    // ---------------------------------------------------------------------------

    /** A flat field, clipped to the page. */
    fun band(rect: Rect, color: Color): PosterShape = add(PosterRect(rect.clipTo(size), color))

    fun fullBand(bandHeight: Float, color: Color, top: Float = 0f): PosterShape =
        band(Rect(0f, top, width, top + bandHeight), color)

    /** A field that fades, the one fill the gradient themes need. */
    fun shade(rect: Rect, brush: Brush): PosterShape = add(PosterGradient(rect.clipTo(size), brush))

    fun rule(
        x: Float,
        y: Float,
        ruleWidth: Float,
        color: Color,
        thickness: Float,
        dashed: Boolean = false
    ): PosterShape = add(PosterRule(x, y, ruleWidth, color, thickness, dashed))

    fun line(start: Offset, end: Offset, color: Color, thickness: Float): PosterShape =
        add(PosterLine(start, end, color, thickness))

    fun outline(rect: Rect, color: Color, thickness: Float, corner: Float = 0f): PosterShape =
        add(PosterOutline(rect, color, thickness, corner))

    /** A spot colour, clipped to the trim so decoration cannot paint outside it. */
    fun spot(center: Offset, radius: Float, color: Color): PosterShape =
        add(PosterCircle(center, radius, color, Rect(0f, 0f, width, height)))

    /** The image a slot should show, if the title has one. */
    fun image(banner: Boolean): ImageBitmap? = when {
        banner -> art.banner ?: art.cover
        else -> art.cover ?: art.banner
    }

    /**
     * The picture, cropped into [rect].
     *
     * A poster must never stretch a face to fill a slot, so the crop is taken from
     * the source rather than the source being squeezed into the rectangle.
     */
    fun art(
        rect: Rect,
        corner: Float = 0f,
        alpha: Float = 1f,
        focusY: Float = 0.45f,
        /** The wide banner crop rather than the portrait cover. */
        banner: Boolean = false
    ) {
        if (rect.width <= 0f || rect.height <= 0f) return
        val image = image(banner)
        if (image != null) {
            artPlaced = true
            add(PosterArt(image, rect, corner, alpha, focusY))
        } else if (facts.wantsArt && !artPlaced) {
            // A poster of an empty frame is worse than one with a designed tile, and
            // a slow load must not read as a title with no cover.
            artPlaced = true
            add(
                PosterArtPlaceholder(
                    rect = rect,
                    initials = facts.initials,
                    ink = palette.ink,
                    paper = palette.paper,
                    accent = palette.accent,
                    corner = corner,
                    housing = placeholderHousing(),
                    focusY = focusY,
                    wordmark = theme.id != PosterTheme.MAGAZINE
                )
            )
        }
    }

    /**
     * The field an initials tile is mounted on, where the theme has one.
     *
     * A magazine prints a picture inside a ruled box; a zine mounts it in ink; the
     * rest let the artwork stand alone.
     */
    private fun placeholderHousing(): Color? = when (theme.id) {
        PosterTheme.MAGAZINE -> palette.ink.copy(alpha = 0.06f)
        PosterTheme.ZINE -> palette.accent.copy(alpha = 0.18f)
        else -> null
    }
}

internal fun Rect.clipTo(size: PosterSize): Rect = Rect(
    left = left.coerceIn(0f, size.width),
    top = top.coerceIn(0f, size.height),
    right = right.coerceIn(0f, size.width),
    bottom = bottom.coerceIn(0f, size.height)
)

internal fun Rect.height(): Float = bottom - top
internal fun Rect.width(): Float = right - left


/** This shape clipped to the page, or null when nothing of it is inside. */
internal fun PosterShape.clippedTo(size: PosterSize): PosterShape? {
    val page = Rect(0f, 0f, size.width, size.height)
    fun Rect.kept(): Rect? = intersect(page).takeIf { it.width > 0f && it.height > 0f }
    return when (this) {
        is PosterRect -> rect.kept()?.let { copy(rect = it) }
        is PosterGradient -> rect.kept()?.let { copy(rect = it) }
        is PosterArt -> rect.kept()?.let { copy(rect = it) }
        is PosterArtPlaceholder -> rect.kept()?.let { copy(rect = it) }
        is PosterChip -> rect.kept()?.let { copy(rect = it) }
        is PosterOutline -> rect.kept()?.let { copy(rect = it) }
        is PosterRule -> {
            // Centred half a thickness inside the trim: clamping to the very edge
            // left the stroke's outer half outside the page in the plan's bounds.
            if (size.height <= thickness) {
                null
            } else {
                val cy = y.coerceIn(thickness / 2f, size.height - thickness / 2f)
                val left = x.coerceIn(0f, size.width)
                val right = (x + width).coerceIn(0f, size.width)
                if (right <= left) null else copy(x = left, y = cy, width = right - left)
            }
        }
        is PosterLine -> if (bounds.intersect(page).isEmpty) null else this
        is PosterCircle -> this
    }
}
