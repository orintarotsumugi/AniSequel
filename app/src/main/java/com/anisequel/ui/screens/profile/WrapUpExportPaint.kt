/*
 * Text measuring, fitting and drawing helpers for the exported Wrap-Up card.
 * Split out of WrapUpExportRenderer.kt so the renderer stays under the 900-line
 * ceiling, and because an export now re-lays its content for four formats.
 *
 * This file was written for AniSequel; the page re-layout and the export studio
 * behaviour it supports are adapted from AniSync
 * (https://github.com/Marco-9456/AniSync) by Marco-9456 / Mohammed.Aldakhil
 * (https://github.com/Marco-9456), licensed under the GNU General Public
 * License v3.0. See THIRD_PARTY_NOTICES.md.
 */

package com.anisequel.ui.screens.profile

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

internal fun sharePaint(size: Float, color: Color, bold: Boolean = false): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color.toArgb()
        typeface = Typeface.create(
            Typeface.DEFAULT,
            if (bold) Typeface.BOLD else Typeface.NORMAL
        )
    }

/** Small tracked uppercase label used above the card's content sections. */
internal fun shareEyebrowPaint(size: Float, color: Color): Paint =
    sharePaint(size, color, bold = true).apply {
        letterSpacing = 0.12f
    }

internal fun shareLineHeight(paint: Paint): Float {
    val metrics = paint.fontMetrics
    return metrics.descent - metrics.ascent + 6f
}

internal fun DrawScope.drawShareTextTop(text: String, x: Float, top: Float, paint: Paint) {
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val baseline = top - paint.fontMetrics.ascent
        native.drawText(text, x, baseline, paint)
    }
}

internal fun DrawScope.drawShareRightText(
    text: String,
    right: Float,
    top: Float,
    paint: Paint,
    maxWidth: Float
) {
    val fitted = fitShareText(text, paint, maxWidth)
    val x = right - paint.measureText(fitted)
    drawShareTextTop(fitted, x, top, paint)
}

internal fun DrawScope.drawShareFittedText(
    text: String,
    x: Float,
    top: Float,
    paint: Paint,
    maxWidth: Float
) {
    drawShareTextTop(fitShareText(text, paint, maxWidth), x, top, paint)
}

internal fun fitShareText(text: String, paint: Paint, maxWidth: Float): String {
    if (maxWidth <= 0f) return ""
    if (paint.measureText(text) <= maxWidth) return text
    val ellipsis = "…"
    var end = text.length
    while (end > 0) {
        val candidate = text.substring(0, end).trimEnd() + ellipsis
        if (paint.measureText(candidate) <= maxWidth) return candidate
        end -= 1
    }
    return ellipsis
}

internal fun wrapShareLines(
    text: String,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int
): List<String> {
    if (maxWidth <= 0f) return emptyList()
    val words = text.split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val lines = mutableListOf<String>()
    var current = ""
    words.forEach { word ->
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
            current = candidate
        } else {
            lines += current
            current = word
        }
    }
    if (current.isNotEmpty()) lines += current
    val limit = maxLines.coerceAtLeast(1)
    val shown = lines.take(limit)
    return shown.mapIndexed { index, line ->
        if (index == shown.lastIndex && lines.size > shown.size) {
            fitShareText("$line…", paint, maxWidth)
        } else {
            fitShareText(line, paint, maxWidth)
        }
    }
}
