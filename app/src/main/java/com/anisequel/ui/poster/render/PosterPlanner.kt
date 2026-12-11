package com.anisequel.ui.poster.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.anisequel.domain.poster.PosterDensity
import com.anisequel.domain.poster.PosterDesign
import com.anisequel.domain.poster.PosterElement
import com.anisequel.domain.poster.PosterEpisodeEffect
import com.anisequel.domain.poster.PosterLayout

/**
 * Turns a design into a finished [PosterPlan]: where every element goes.
 *
 * No canvas, no `TextMeasurer`, no probing. This is the answer to the bug the rest
 * of the package exists to prevent - the layouts used to *measure by drawing*, and
 * the copies stayed on the page. Here a block's height is arithmetic over
 * [PosterText], known before anything is painted, so the renderer only has to put
 * each planned line where the plan says.
 *
 * ## The coordinate system
 *
 * Everything is in "design units": a poster is [CANONICAL_WIDTH] units wide and its
 * height follows the design's ratio. The renderer multiplies by its own unit, which
 * is what makes the 1080 preview and the 3840 export the same layout rather than two
 * drawings that happen to agree. Density and the spacing slider are applied here,
 * once, because applying them at both the margin and the gap is how the spacing
 * slider once moved the margins twice as far as the gaps.
 */
class PosterPlanner(private val composition: PosterComposition) {

    internal val design: PosterDesign = composition.design
    internal val spec: PosterThemeSpec = posterThemeSpec(design.theme, composition.content.accentArgb)
    internal val facts: PosterFacts = PosterFacts(composition)
    private val palette: PosterPaletteSpec = spec.palette

    /** Density times the spacing slider: one multiplier, read by every gap. */
    val spacing: Float = (SPACING[design.density] ?: 1f) * design.spacing

    /** Plans the poster at the design's own output ratio. */
    fun plan(): PosterPlan {
        val output = design.outputSize()
        val height = CANONICAL_WIDTH * output.height.toFloat() / output.width.toFloat()
        return plan(CANONICAL_WIDTH, height)
    }

    /** Plans the poster for a frame whose width is [CANONICAL_WIDTH] units. */
    fun plan(width: Float, height: Float): PosterPlan {
        val scene = PosterScene(
            size = PosterSize(width, height),
            planner = this,
            theme = spec,
            facts = facts,
            art = composition.art
        )
        when (design.layout) {
            PosterLayout.STACK -> stack(scene, this)
            PosterLayout.SPLIT -> split(scene, this)
            PosterLayout.SPOTLIGHT -> spotlight(scene, this)
            PosterLayout.EDITORIAL -> editorial(scene, this)
            PosterLayout.BANNER -> banner(scene, this)
        }
        return scene.finish()
    }

    // -----------------------------------------------------------------------------
    // Type
    // -----------------------------------------------------------------------------

    private val align: PosterBlockAlign = design.alignment.toBlockAlign()

    val displayFace: PosterTextFace = PosterTextFace.from(spec.type.display)
    val bodyFace: PosterTextFace = PosterTextFace.from(spec.type.bodyFamily)
    val labelFace: PosterTextFace = PosterTextFace.from(spec.type.label)

    /**
     * A role's style at [size] design units.
     *
     * The line heights are the ones the *estimate* has to agree with, so they live
     * here rather than at the call sites: a headline set at one leading and measured
     * at another is an overlap that only shows up on the tallest theme.
     */
    fun display(size: Float, weight: Int? = null): PosterTextStyle = PosterTextStyle(
        face = displayFace,
        size = size,
        weight = weight ?: spec.type.displayWeight,
        tracking = spec.type.displayTracking,
        lineHeightFactor = 1.1f,
        upperCase = spec.uppercaseHeadline
    )

    fun body(size: Float): PosterTextStyle = PosterTextStyle(
        face = bodyFace,
        size = size,
        weight = 400,
        lineHeightFactor = 1.42f
    )

    fun label(size: Float, tight: Boolean = false): PosterTextStyle = PosterTextStyle(
        face = labelFace,
        size = size,
        weight = 500,
        tracking = if (tight) spec.type.labelTracking * 0.35f else spec.type.labelTracking,
        lineHeightFactor = 1.25f,
        upperCase = true
    )

    // -----------------------------------------------------------------------------
    // The kit the five layouts are built from
    // -----------------------------------------------------------------------------

    /** Every block placed so far, in the order it was planned. */
    private val blocks = mutableListOf<PosterTextBlock>()

    /** Fixes a block's style, so its height is known before its lines are placed. */
    private val blockStyles = LinkedHashMap<PosterBlock, PosterTextStyle>()
    private val blockColors = LinkedHashMap<PosterBlock, Color>()

    /** The block's own style, for the caller that has to know its line height. */
    fun styleOf(block: PosterBlock): PosterTextStyle = checkNotNull(blockStyles[block]) {
        "block $block has no style; measure() paints it in a colour"
    }

    /**
     * Whether [block] is already in the plan.
     *
     * Blocks that are a single string are planned once; chips, credits and the
     * reader's custom texts are a list and are planned per row. Both ask this
     * question through [placeRepeated], so "already placed" is only ever a reason
     * to go unmeasured, never a reason to check twice.
     */
    fun has(block: PosterBlock): Boolean = block in blockStyles

    /**
     * Measures [block] and reserves its style and ink.
     *
     * Measuring is separate from placing so a layout can know how tall the block is
     * *before* deciding what goes under it, which is what the synopsis needs: the
     * story takes the room that is left, not the room it asked for.
     */
    fun measure(
        block: PosterBlock,
        text: String,
        style: PosterTextStyle = styleOf(block),
        width: Float = 0f,
        maxLines: Int = Int.MAX_VALUE,
        color: Color = blockColors[block] ?: palette.ink
    ): PosterTextLayout {
        // Measured once unless a layout is re-planning a block it has not placed
        // yet (a squeezed frame retries the title with fewer lines).
        blockStyles[block] = style
        blockColors[block] = color
        return PosterText.layout(text, style, width, maxLines)
    }

    fun place(block: PosterBlock, layout: PosterTextLayout, start: Float, top: Float) {
        blockStyles[block] = layout.style
        val style = layout.style
        val lines = layout.lines.mapIndexed { index, line ->
            PosterTextLinePlacement(
                text = line.text,
                x = PosterText.alignedX(start, layout.maxWidth, line.width, align),
                top = top + index * style.lineHeight,
                width = line.width
            )
        }
        blocks += PosterTextBlock(
            block = block,
            lines = lines,
            bounds = Rect(
                left = start,
                top = top,
                right = start + layout.maxWidth,
                bottom = top + lines.size * style.lineHeight
            ),
            style = style,
            color = blockColors[block] ?: palette.ink
        )
    }

    /** The height [layout] will occupy once placed. */
    fun heightOf(layout: PosterTextLayout): Float = layout.lines.size * layout.style.lineHeight

    fun heightOf(block: PosterBlock): Float =
        blocks.firstOrNull { it.block == block }?.bounds?.height ?: 0f

    /**
     * Places a block that legitimately repeats: a genre chip, a reader's note.
     *
     * The plan's block table answers "was this element drawn twice"; a chip row and a
     * list of notes are the two elements that *are* many, so they are appended
     * directly rather than through [measure].
     */
    internal fun placeRepeated(
        block: PosterBlock,
        layout: PosterTextLayout,
        start: Float,
        top: Float,
        color: Color
    ) {
        blocks += PosterTextBlock(
            block = block,
            lines = layout.lines.mapIndexed { index, line ->
                PosterTextLinePlacement(
                    text = line.text,
                    x = PosterText.alignedX(start, layout.maxWidth, line.width, align),
                    top = top + index * layout.style.lineHeight,
                    width = line.width
                )
            },
            bounds = Rect(start, top, start + layout.maxWidth, top + layout.lines.size * layout.style.lineHeight),
            style = layout.style,
            color = color
        )
    }

    /** Places lines that are already where the composition wants them. */
    internal fun placeDrawn(
        block: PosterBlock,
        layout: PosterTextLayout,
        start: Float,
        top: Float,
        color: Color
    ) {
        blockStyles[block] = layout.style
        blockColors[block] = color
        val style = layout.style
        blocks += PosterTextBlock(
            block = block,
            lines = layout.lines.mapIndexed { index, line ->
                PosterTextLinePlacement(
                    text = line.text,
                    x = PosterText.alignedX(start, layout.width, line.width, align),
                    top = top + index * style.lineHeight,
                    width = line.width
                )
            },
            bounds = Rect(start, top, start + layout.width, top + layout.lines.size * style.lineHeight),
            style = style,
            color = color
        )
    }

    /**
     * A chip's own label, centred in its box rather than in the column.
     *
     * Chips are placed by their row, which has already wrapped them, so they do not
     * take a column alignment and they are not one block per poster.
     */
    internal fun placeChipLabel(text: String, printed: String, style: PosterTextStyle, x: Float, top: Float, color: Color) {
        blocks += PosterTextBlock(
            block = PosterBlock.CHIP,
            lines = listOf(
                PosterTextLinePlacement(
                    text = printed,
                    x = x,
                    top = top,
                    width = PosterText.measure(printed, style)
                )
            ),
            bounds = Rect(x, top, x + PosterText.measure(printed, style), top + style.lineHeight),
            style = style,
            color = color
        )
    }

    internal fun takeBlocks(): List<PosterTextBlock> = blocks.toList()

    /** What the reader asked for, which every block that is not a picture obeys. */
    internal val alignment: PosterBlockAlign get() = align

    /** The title's facts, for the layouts that ask conditional questions. */
    internal val content: PosterFacts get() = facts

    fun marginOf(size: PosterSize): Float = size.width * BASE_MARGIN * spacing

    fun gutterOf(size: PosterSize): Float = size.width * BASE_GUTTER * spacing

    companion object {
        /**
         * The width every plan is drawn in, exported or not.
         *
         * A 4K export is 3840 pixels of the same 1080 units, so "how many characters
         * fit this column" is answered once for every output size. Density and the
         * spacing slider are what move the margins; the resolution never does.
         */
        const val CANONICAL_WIDTH: Float = 1080f

        private const val BASE_MARGIN = 0.074f
        private const val BASE_GUTTER = 0.032f

        private val SPACING = mapOf(
            PosterDensity.COMPACT to 0.78f,
            PosterDensity.BALANCED to 1f,
            PosterDensity.ROOMY to 1.24f
        )
    }
}
