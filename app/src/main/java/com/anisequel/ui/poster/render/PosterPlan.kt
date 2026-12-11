package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.anisequel.domain.poster.PosterLayout

/**
 * A finished poster: every visible element, placed.
 *
 * ## Why a plan rather than a sequence of draw calls
 *
 * The original renderer computed the layout *by drawing it*: a layout ran a block
 * to find out how tall it was, rewound a cursor, and ran it again for real. That
 * is correct only if drawing can be undone, and canvas commands cannot - so the
 * title, the subtitle and every probed block appeared two, three or six times,
 * overlapping themselves, and changing the layout changed how many copies there
 * were. A plan is built once by [PosterPlanner] with no canvas at all, and
 * [PosterRenderer] paints it exactly once. A block can appear twice in a plan
 * only if the planner deliberately placed it twice, which is a bug a test can
 * count.
 */
data class PosterPlan(
    val size: PosterSize,
    val theme: PosterThemeSpec,
    /** The composition that produced it, for diagnostics and the tests. */
    val layout: PosterLayout,
    val paper: Color,
    val background: List<PosterShape>,
    /**
     * Text blocks, each drawn once.
     *
     * A block whose lines are empty is listed anyway when it was the theme's
     * decision (a quiet theme's rule under an absent title); the renderer draws
     * nothing for it, and a test can still tell "the planner knew about the
     * subtitle" from "it was never planned".
     */
    val blocks: List<PosterTextBlock>,
    /** Chips, rules, plates: everything that is not text and not a background field. */
    val shapes: List<PosterShape>,
    /** Diagnostic bounds for tests: what each part of the poster claimed. */
    val regions: Map<PosterRegion, Rect>
) {
    fun blocksOf(block: PosterBlock): List<PosterTextBlock> = blocks.filter { it.block == block }
}

data class PosterSize(val width: Float, val height: Float) {
    val ratio: Float get() = width / height
    val wide: Boolean get() = width > height
    val landscape: Boolean get() = width > height * 1.25f
}

/** The names a test and a diagnostic message use for a planned region. */
enum class PosterRegion {
    HEADER,
    ART_BAND,
    HEADLINE,
    TITLE,
    SUBTITLE,
    META,
    SCORE_ROW,
    SYNOPSIS,
    GENRES,
    CREDITS,
    CUSTOM_TEXT,
    FOOTLINE,
    MASTHEAD,
    PLATE,
    RAIL,
    SPREAD_LEFT,
    SPREAD_RIGHT
}

/** One planned text block: *where* to draw, never *what* it costs. */
data class PosterTextBlock(
    val block: PosterBlock,
    val lines: List<PosterTextLinePlacement>,
    val bounds: Rect,
    val style: PosterTextStyle,
    val color: Color
) {
    /** Either every line is placed or the block was planned empty. */
    val lineCount: Int get() = lines.size
}

/** One line of a block, at its top-left, already aligned inside the block's slot. */
data class PosterTextLinePlacement(
    val text: String,
    val x: Float,
    /** The top of the line's box. */
    val top: Float,
    val width: Float
)

/** The three faces a theme owns; each role above picks one of them. */
enum class PosterFontFamily { SERIF, SANS }

sealed interface PosterShape {
    val bounds: Rect
}

/** A flat field: paper, a tinted panel, an ink plate, a raw stripe. */
data class PosterRect(val rect: Rect, val color: Color) : PosterShape {
    override val bounds: Rect get() = rect
}

/** A field that fades: the one kind of fill the gradient themes really need. */
data class PosterGradient(val rect: Rect, val brush: Brush) : PosterShape {
    override val bounds: Rect get() = rect
}

/** Artwork cropped to [rect], with [focusY] choosing which strip survives. */
data class PosterArt(
    val image: ImageBitmap,
    val rect: Rect,
    val corner: Float = 0f,
    val alpha: Float = 1f,
    val focusY: Float = 0.5f
) : PosterShape {
    override val bounds: Rect get() = rect
}

/** The designed stand-in for a title with no artwork: ink, initials, no request. */
data class PosterArtPlaceholder(
    val rect: Rect,
    val initials: String,
    val ink: Color,
    val paper: Color,
    val accent: Color,
    val corner: Float = 0f,
    /** Colour a theme paints behind the initials, where its housing has one. */
    val housing: Color? = null,
    /**
     * Where in the slot the initials sit, 0 = top of the source, 1 = bottom.
     *
     * The slot's own focus: a full-page spotlight slot focuses high (its copy is
     * anchored low), so the initials never stand behind the headline they share
     * the page with - centred in the page, they did exactly that.
     */
    val focusY: Float = 0.5f,
    /** Whether the tile carries the app's wordmark under its initials. */
    val wordmark: Boolean = true
) : PosterShape {
    override val bounds: Rect get() = rect
}

data class PosterChip(
    val rect: Rect,
    val fill: Color?,
    val outline: Color?,
    val corner: Float,
    val outlineWidth: Float = 1.1f,
    /** Knocked-out glyphs on [fill]; ignored when [textColor] is set. */
    val textColor: Color? = null
) : PosterShape {
    override val bounds: Rect get() = rect
}

/** The planned position of a chip's own label, so the renderer need not guess. */
data class PosterRule(
    val x: Float,
    val y: Float,
    val width: Float,
    val color: Color,
    val thickness: Float,
    val dashed: Boolean = false
) : PosterShape {
    override val bounds: Rect get() = Rect(x, y - thickness / 2f, x + width, y + thickness / 2f)
}

/** A line segment in any direction: the letterbox's frame, a printer's cross. */
data class PosterLine(
    val start: Offset,
    val end: Offset,
    val color: Color,
    val thickness: Float
) : PosterShape {
    override val bounds: Rect get() = Rect(
        left = minOf(start.x, end.x) - thickness / 2f,
        top = minOf(start.y, end.y) - thickness / 2f,
        right = maxOf(start.x, end.x) + thickness / 2f,
        bottom = maxOf(start.y, end.y) + thickness / 2f
    )
}

data class PosterOutline(
    val rect: Rect,
    val color: Color,
    val thickness: Float,
    val corner: Float = 0f
) : PosterShape {
    override val bounds: Rect get() = rect
}

data class PosterCircle(
    val center: Offset,
    val radius: Float,
    val color: Color,
    /** Clipped to the page, so a decorative spot cannot paint outside the trim. */
    val clip: Rect
) : PosterShape {
    override val bounds: Rect get() =
        Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
            .let { it.intersect(clip) }
}
