package com.anisequel.ui.poster.render

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily

/**
 * The real font behind one planned line.
 *
 * The renderer draws each line with the platform's own text call
 * (`DrawScope.drawText(text, topLeft, style)`) at the position the plan gave it. It
 * never measures: a line that was wrapped by [PosterText] is drawn as that line, and
 * a canvas that disagreed with the planner's advance table would show a slightly
 * different letterform, not a different composition.
 *
 * A poster has one `unit`, so a paint is built per style per canvas, not per draw:
 * the same design is 1080 units wide on the phone and 3840 on a 4K export.
 */
class PosterPaint(
    val color: Color,
    private val family: FontFamily,
    private val size: Float,
    private val weight: Int,
    /** Extra advance per character, in ems, matching [PosterTextStyle.tracking]. */
    tracking: Float = 0f
) {
    /** The top of a line box, from its baseline: what the plan places. */
    val ascent: Float get() = textPaint.fontMetrics.ascent

    val textPaint: Paint = Paint().apply {
        isAntiAlias = true
        typeface = Typeface.create(
            if (family == FontFamily.Serif) Typeface.SERIF else Typeface.SANS_SERIF,
            weight,
            false
        )
        textSize = size
        letterSpacing = tracking
        this.color = this@PosterPaint.color.toArgb()
        this.style = Paint.Style.FILL
    }
}
