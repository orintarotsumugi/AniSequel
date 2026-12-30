package com.anisequel.ui.screens.tier

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.anisequel.domain.tier.TIER_EXPORT_DEFAULT_BACKGROUND_STRENGTH
import com.anisequel.domain.tier.TierDefinition
import com.anisequel.domain.tier.TierExportBackgroundMode
import com.anisequel.domain.tier.TierExportRowPreset
import com.anisequel.domain.tier.TierExportTheme
import com.anisequel.domain.tier.TierExportTone
import com.anisequel.domain.tier.TierListLayout
import com.anisequel.domain.tier.TierListSvg
import com.anisequel.domain.tier.applyTierExportRowPreset
import com.anisequel.domain.tier.palette
import com.anisequel.domain.tier.tierExportGradientStop
import com.anisequel.domain.tier.tierExportMixArgb
import com.anisequel.domain.tier.tierExportVignetteEdge
import com.anisequel.domain.tier.tierLabelInk

/**
 * The parts of an exported board that are not posters: its heading and its tier
 * rows.
 *
 * Split out of [com.anisequel.ui.screens.tier.TierListImageExporter] when the
 * exporter crossed the 700-line ceiling in AGENTS §1. The split is by
 * responsibility rather than by count: this file draws the document around the
 * posters, the exporter draws the posters themselves, and the caption helpers the
 * two share live here because the heading is what established them.
 */

/** White for the score badges drawn over a poster, and any other text on artwork. */
internal const val EXPORT_LABEL = 0xFFFFFFFF.toInt()

/**
 * The export's dress: a paper theme, an optional chosen background colour, and a
 * row-colour preset - the tier board's equivalent of the poster studio's theme
 * choice.
 *
 * A choice for this export rather than a stored preference, like the heading
 * options beside it: [TierExportSheet] remembers it for the visit, and the two
 * exporters (PNG and SVG) both resolve it the same way through [palette] and
 * [effectiveTiers], so the formats cannot disagree about what the reader picked.
 *
 * [backgroundArgb] is null for "the theme's own paper". The sheet stores the
 * choice as a long with -1 for that case (a saveable state cannot hold a
 * nullable long), and converts at the boundary.
 */
internal data class TierExportStyleOptions(
    val theme: TierExportTheme = TierExportTheme.ANISEQUEL_DARK,
    val backgroundArgb: Long? = null,
    val rowPreset: TierExportRowPreset = TierExportRowPreset.YOURS,
    val tone: TierExportTone = TierExportTone.ORIGINAL,
    val backgroundMode: TierExportBackgroundMode = TierExportBackgroundMode.SOLID,
    val backgroundStrength: Float = TIER_EXPORT_DEFAULT_BACKGROUND_STRENGTH
) {
    /** The colours both exporters draw with. */
    val palette: TierListSvg.Palette
        get() {
            // The original branch is kept exact: the default export must remain
            // the byte-for-byte dark palette that shipped before themes existed.
            if (tone == TierExportTone.ORIGINAL) return theme.palette(backgroundArgb)
            val sourcePaper = backgroundArgb ?: theme.palette.background
            val paper = when (tone) {
                TierExportTone.ORIGINAL -> sourcePaper
                TierExportTone.LIGHT -> tierExportMixArgb(sourcePaper, 0xFFFFFFFF, 0.88f)
                TierExportTone.DARK -> tierExportMixArgb(sourcePaper, 0xFF14110F, 0.86f)
                TierExportTone.PURE_BLACK -> 0xFF000000
            }
            return theme.palette(paper)
        }

    /** [tiers] recoloured by the preset; the document's own list under YOURS. */
    fun effectiveTiers(tiers: List<TierDefinition>): List<TierDefinition> =
        applyTierExportRowPreset(tiers, rowPreset)
}

/**
 * Paints the page fill behind the heading and rows. [width] and [height] are
 * layout units; the PNG exporter calls this before scaling the canvas so the
 * gradient covers the whole page at every output resolution.
 */
internal fun drawTierExportBackground(
    canvas: Canvas,
    width: Float,
    height: Float,
    palette: TierListSvg.Palette,
    mode: TierExportBackgroundMode,
    strength: Float
) {
    val paper = palette.background.toInt()
    when (mode) {
        TierExportBackgroundMode.SOLID -> canvas.drawColor(paper)

        TierExportBackgroundMode.GRADIENT -> {
            val stop = tierExportGradientStop(palette, strength).toInt()
            canvas.drawRect(
                0f,
                0f,
                width,
                height,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f,
                        0f,
                        0f,
                        height.coerceAtLeast(1f),
                        intArrayOf(stop, paper),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
            )
        }

        TierExportBackgroundMode.VIGNETTE -> {
            val edge = tierExportVignetteEdge(palette, strength).toInt()
            val radius = maxOf(width, height).coerceAtLeast(1f) * 0.72f
            canvas.drawRect(
                0f,
                0f,
                width,
                height,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width / 2f,
                        height / 2f,
                        radius,
                        intArrayOf(paper, edge),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
            )
        }
    }
}

/** The heading sizes the export offers, as a multiplier on the drawn text. */
enum class TierExportTitleSize(val scale: Float, val displayName: String) {
    SMALL(0.8f, "S"),
    MEDIUM(1f, "M"),
    LARGE(1.3f, "L")
}

/**
 * The heading faces the export offers. Kept as generic platform families so
 * the image uses faces every device has rather than a font the app cannot
 * embed in a PNG: `sans-serif-condensed` and `sans-serif-black` are in
 * Android's own family list, and `cursive` falls back to the platform hand
 * face where one exists. The SVG writer emits the same family name, so the
 * two formats name the same face even where a viewer substitutes its own.
 */
enum class TierExportTitleFont(val displayName: String, val family: String) {
    SANS("Sans", "sans-serif"),
    BLACK("Black", "sans-serif-black"),
    CONDENSED("Condensed", "sans-serif-condensed"),
    SERIF("Serif", "serif"),
    MONO("Mono", "monospace"),
    CURSIVE("Hand", "cursive")
}

/**
 * The heading ink the export offers, beside the paper's own.
 *
 * [AUTO] is the resolved palette's heading ink (the theme's, or the one
 * re-derived from a picked paper). The others pin the heading - and its
 * subtitle, at the palette's own alpha - to one colour whatever the paper:
 * white on a dark board whose theme heading is dim, black on a pale one whose
 * heading is grey. The preview draws the same resolved pair, so a pin that
 * fights the paper fails in the sheet, not in the exported file.
 */
enum class TierExportTitleInk(val displayName: String, val argb: Long?) {
    AUTO("Auto", null),
    WHITE("White", 0xFFFFFFFF),
    BLACK("Black", 0xFF14110F),
    AMBER("Amber", 0xFFFFB020)
}

/** Where the heading sits on the page: at the margin, or centred over the board. */
enum class TierExportTitleAlign(val displayName: String) {
    LEFT("Left"),
    CENTER("Centre")
}

/**
 * How the list's name appears at the top of the image.
 *
 * A choice for this export rather than a stored preference: the board's own title
 * settings are about the *screen* (captions under covers), and the export's
 * heading is a different surface with a different job - a 4K PNG needs its name
 * legible when it is scaled into a chat window, which is not the size that reads
 * well on a phone. Hiding it gives the posters the whole page.
 */
data class TierExportTitleOptions(
    val showTitle: Boolean = true,
    val size: TierExportTitleSize = TierExportTitleSize.MEDIUM,
    val font: TierExportTitleFont = TierExportTitleFont.SANS,
    val ink: TierExportTitleInk = TierExportTitleInk.AUTO,
    val align: TierExportTitleAlign = TierExportTitleAlign.LEFT
) {
    /**
     * The heading ink for [palette]: the pin when one is chosen, the paper's
     * own heading ink under [TierExportTitleInk.AUTO].
     */
    fun headingColor(palette: TierListSvg.Palette): Long =
        ink.argb ?: palette.headingText

    /**
     * The subtitle's ink, following the heading pin at the palette's alphas.
     *
     * A pinned white heading over a theme-grey subtitle would draw two
     * different answers to "what colour is the heading" on consecutive
     * lines, so the pin carries the subtitle with it - at the same 0xB3 the
     * themes give their own subheadings.
     */
    fun subheadingColor(palette: TierListSvg.Palette): Long =
        ink.argb?.let { argb -> (argb and 0x00FFFFFFL) or (0xB3L shl 24) }
            ?: palette.subheadingText
    /** The heading band the layout has to reserve, in layout units. */
    val headerHeight: Float
        get() = if (showTitle) 22f + TitleLineHeight * size.scale * 2f else 24f
}

private const val TitleLineHeight = 26f

/**
 * The list's name and its counted subtitle.
 *
 * Both are clipped to the page rather than allowed to widen it, because the title
 * is the one text in the document whose length nobody chose: a list called
 * `My very long tier list of everything I watched in 2024` would otherwise run
 * past the right edge of every export. Size and face come from the options, and a
 * hidden heading is skipped outright - the layout has already collapsed its band.
 */
internal fun drawHeading(
    canvas: Canvas,
    title: String,
    subtitle: String?,
    width: Float,
    options: TierExportTitleOptions,
    palette: TierListSvg.Palette
) {
    if (!options.showTitle) return

    val scale = options.size.scale
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // The palette handed in is already resolved by the plan (see
        // `planTierExport`), so a pinned ink needs no second answer here.
        color = palette.headingText.toInt()
        textSize = TitleLineHeight * scale
        typeface = Typeface.create(options.font.family, Typeface.BOLD)
    }
    val titleY = 22f + TitleLineHeight * scale
    val heading = ellipsize(title, paint, width - 48f)
    canvas.drawText(
        heading,
        if (options.align == TierExportTitleAlign.CENTER) {
            ((width - paint.measureText(heading)) / 2f).coerceAtLeast(0f)
        } else {
            24f
        },
        titleY,
        paint
    )

    if (subtitle != null) {
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.subheadingText.toInt()
            textSize = 14f * scale
            typeface = Typeface.create(options.font.family, Typeface.NORMAL)
        }
        val line = ellipsize(subtitle, subtitlePaint, width - 48f)
        canvas.drawText(
            line,
            if (options.align == TierExportTitleAlign.CENTER) {
                ((width - subtitlePaint.measureText(line)) / 2f).coerceAtLeast(0f)
            } else {
                24f
            },
            titleY + 22f * scale,
            subtitlePaint
        )
    }
}

/**
 * Every tier's fill, label and member count, in the order the layout stacked
 * them.
 *
 * The count comes from the layout's single-pass tally rather than `membersOf`
 * from the assignment: the exporter was handed a filtered assignment and a layout
 * built from it, so the layout is the only thing that knows what is actually in
 * the image. A hand-built layout with no tally falls back to the geometric count.
 */
internal fun drawRows(
    canvas: Canvas,
    layout: TierListLayout,
    tiers: List<TierDefinition>,
    showRowCounts: Boolean
) {
    val rows = layout.rows
    val counts = layout.memberCounts.ifEmpty {
        layout.rows.associate { row ->
            row.tierId to layout.items.count { it.y >= row.y && it.bottom <= row.bottom }
        }
    }
    val knownTiers = tiers.associateBy { it.id }
    val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = EXPORT_LABEL
        textSize = 20f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = EXPORT_LABEL
        textSize = 11f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    rows.forEach { row ->
        if (knownTiers[row.tierId] == null) return@forEach
        rowPaint.color = row.colorArgb.toInt()
        rowPaint.alpha = 235
        val rect = RectF(row.x, row.y, row.x + row.width, row.y + row.height)
        canvas.drawRoundRect(rect, 10f, 10f, rowPaint)

        // The gutter label and its count, in whichever ink the row's own colour
        // needs - the same call the board and the SVG writer make, so the three
        // agree. Full alpha for both: the count used to be drawn at 210/255 of
        // the label's white, which on violet and indigo lands under the contrast
        // floor the ink is chosen for. It is smaller, and that is the whole of its
        // quietness.
        val ink = tierLabelInk(row.colorArgb).toInt()
        labelPaint.color = ink
        countPaint.color = ink

        val count = counts[row.tierId] ?: 0
        val centerY = row.y + row.height / 2f
        val label = ellipsize(row.label, labelPaint, 76f)
        if (showRowCounts && count > 0) {
            canvas.drawText(label, row.x + 42f, centerY - 2f, labelPaint)
            canvas.drawText(count.toString(), row.x + 42f, centerY + 15f, countPaint)
        } else {
            canvas.drawText(label, row.x + 42f, centerY + 7f, labelPaint)
        }
    }
}

/**
 * One line of text cut to [maxWidth] with an ellipsis.
 *
 * Shared with the exporter's captions: a caption is bounded by the same rule as
 * the heading, and the two having separate copies is how one of them ends up
 * measuring against a different width.
 */
internal fun ellipsize(text: String, paint: Paint, maxWidth: Float): String =
    TextUtils.ellipsize(
        text,
        TextPaint(paint),
        maxWidth.coerceAtLeast(1f),
        TextUtils.TruncateAt.END
    ).toString()
