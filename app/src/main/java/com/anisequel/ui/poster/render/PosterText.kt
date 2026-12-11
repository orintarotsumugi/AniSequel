package com.anisequel.ui.poster.render

import com.anisequel.domain.poster.PosterAlignment
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Text metrics for the poster, in design pixels.
 *
 * ## Why the poster cannot use `TextMeasurer` to lay itself out
 *
 * A layout has to *measure* before it draws - "does this title fit in three
 * lines", "does the count still sit beside the score", "how tall is the story" -
 * and every one of those questions used to be answered by running the drawing
 * code: draw the block at y = 0, rewind the cursor, draw it again for real.
 * Resetting a cursor does not undo canvas commands, so every probe left a copy
 * of the headline on the poster. `TextMeasurer` was the reason the measuring and
 * the drawing had to be the same code; it is a UI-thread, drawing-time API. The
 * planner therefore measures with the advance table below, which is pure, and
 * the renderer draws each planned line at the planned position with the real
 * font (see [PosterTextPainter]). A drawn line is never wider than its planned
 * slot, so it cannot push through the next block either way.
 *
 * ## Why an estimate and not a font table
 *
 * Neither Android's font metrics nor Compose's measurer is reachable off the UI
 * thread, and the geometry a reader sees - line counts, overlaps, collisions -
 * depends on how many characters fit a column far more than on the last pixel of
 * a glyph. These are average advances of Roboto and Noto Serif per
 * typographic class, which is what this media actually contains: English prose,
 * Latin titles and CJK names.
 *
 * Everything here is pure, which is what lets every layout be checked for
 * overlaps, off-canvas blocks and duplicate text in a JVM test.
 */
enum class PosterTextFace(val widthFactor: Float) {
    /** Roboto. */
    SANS(1f),
    /** Noto Serif runs a touch wider than Roboto at the same size. */
    SERIF(1.05f);

    companion object {
        fun from(family: PosterFontFamily): PosterTextFace =
            if (family == PosterFontFamily.SERIF) SERIF else SANS
    }
}

/** One typographic class of the poster, as size and spacing, with no colour. */
data class PosterTextStyle(
    val face: PosterTextFace,
    val size: Float,
    val weight: Int = 400,
    /** Extra advance per character, as a fraction of the size. */
    val tracking: Float = 0f,
    val lineHeightFactor: Float = 1.2f,
    val upperCase: Boolean = false
) {
    /** The height one line occupies, leading included. */
    val lineHeight: Float get() = size * lineHeightFactor
}

/**
 * Every text block the planner places.
 *
 * The renderer takes a list of these and draws each one exactly once, so "the
 * title appears twice" is a plan with two title blocks in it, never one plan
 * drawn twice - and a test can count blocks instead of pixels.
 */
enum class PosterBlock {
    MASTHEAD,
    KICKER,
    ISSUE,
    TITLE,
    SUBTITLE,
    META,
    SCORE_VALUE,
    SCORE_LABEL,
    RANK,
    EPISODE_VALUE,
    EPISODE_LABEL,
    SYNOPSIS,
    CREDIT_LABEL,
    CREDIT_VALUE,
    CUSTOM_TEXT,
    // One per genre chip: a poster with four genres has four chip labels.
    CHIP,
    RAIL_LABEL,
    RAIL_VALUE,
    FOOTLINE,
    SEAL
}

/** Horizontal placement of a block inside its own slot. */
enum class PosterBlockAlign { START, CENTER, END }

/** One wrapped line and the width it needs. */
data class PosterTextLine(
    val text: String,
    val width: Float,
    val truncated: Boolean = false
)

/** A block the planner has measured but not yet placed. */
data class PosterTextLayout(
    val text: String,
    val style: PosterTextStyle,
    val maxWidth: Float,
    val maxLines: Int = Int.MAX_VALUE,
    val align: PosterBlockAlign = PosterBlockAlign.START
) {
    val lines: List<PosterTextLine> = PosterText.wrap(text, style, maxWidth, maxLines)
    val width: Float = lines.maxOfOrNull { it.width } ?: 0f
    val height: Float = lines.size * style.lineHeight
}

object PosterText {

    /**
     * The smallest headline size fitting will ever choose, in design units.
     *
     * Below this a title stops being readable at poster sizes, so truncation is
     * the honest outcome; above it, a complete title at a small size beats a
     * clipped one at a preferred size.
     */
    const val HARD_MIN_SIZE = 18f

    /** Average advance of lowercase prose, as a fraction of the size, at weight 400. */
    private const val LOWER_CASE_ADVANCE = 0.50f

    private fun weightLift(style: PosterTextStyle): Float =
        (style.weight - 400).coerceAtLeast(0) / 100 * 0.012f

    private fun averageAdvance(style: PosterTextStyle): Float =
        (LOWER_CASE_ADVANCE + weightLift(style)) * style.face.widthFactor + style.tracking

    private fun charAdvance(ch: Char, style: PosterTextStyle): Float {
        val base = averageAdvance(style)
        return when {
            ch.isWhitespace() -> base * 0.65f
            ch in '0'..'9' -> (0.556f + weightLift(style)) * style.face.widthFactor + style.tracking
            ch in "ilIjtfr.,;:'!|[" -> base * 0.6f
            ch in "mwMW@" -> base * 1.66f
            ch.isUpperCase() -> base * 1.26f
            ch.code >= 0x2E80 -> base * 2f
            ch in "·•/&" -> base * 1.05f
            else -> base
        }
    }

    /**
     * The advance of [text] on one line, in pixels.
     *
     * Measured as printed: a style that uppercases its text ([upperCase]) wraps
     * the uppercased string, so measuring the mixed-case original under-read
     * every label by the uppercase widening - "Episodes" measured narrower than
     * the "EPISODES" that was then laid out, and the label broke across two
     * lines (the second ellipsised) inside a slot measured for one.
     */
    fun measure(text: String, style: PosterTextStyle): Float {
        val printed = if (style.upperCase) text.uppercase() else text
        var total = 0f
        var index = 0
        while (index < printed.length) {
            val codePoint = printed.codePointAt(index)
            val chars = Character.charCount(codePoint)
            total += if (chars == 2) {
                averageAdvance(style) * 3.2f * style.size
            } else {
                charAdvance(codePoint.toChar(), style) * style.size
            }
            index += chars
        }
        return total
    }

    fun layout(
        text: String,
        style: PosterTextStyle,
        maxWidth: Float,
        maxLines: Int = Int.MAX_VALUE,
        align: PosterBlockAlign = PosterBlockAlign.START
    ): PosterTextLayout = PosterTextLayout(
        text = text,
        style = style,
        maxWidth = maxWidth,
        maxLines = maxLines,
        align = align
    )

    /**
     * Greedy wrapping at word boundaries, with an ellipsis when it overflows.
     *
     * A word wider than the column is broken inside itself rather than leaving
     * the line empty: a Japanese romaji with no spaces, or one long
     * hyphenated name, used to fill a line with nothing and lose the rest of
     * the title behind a single ellipsis.
     */
    fun wrap(
        raw: String,
        style: PosterTextStyle,
        maxWidth: Float,
        maxLines: Int = Int.MAX_VALUE
    ): List<PosterTextLine> {
        val width = maxWidth.coerceAtLeast(style.size)
        val text = if (style.upperCase) raw.uppercase() else raw
        if (text.isBlank()) return emptyList()
        val space = measure(" ", style)
        val lines = mutableListOf<PosterTextLine>()
        val current = StringBuilder()
        var currentWidth = 0f
        val words = tokenize(text)

        fun flush(truncated: Boolean = false) {
            if (current.isEmpty()) return
            lines += PosterTextLine(current.toString(), currentWidth, truncated)
            current.setLength(0)
            currentWidth = 0f
        }

        fun ellipsisOf(line: PosterTextLine): PosterTextLine {
            val fitted = ellipsize(line.text, style, width)
            return PosterTextLine(fitted.first, fitted.second, truncated = true)
        }

        // The hard line budget, applied on every exit path. The truncated
        // branches below return early, and a long word broken at a one-line
        // budget used to flush its first chunk *and* append the ellipsised rest,
        // handing back two lines for a one-line slot - the episode label set in
        // two lines under a value measured for one.
        fun capped(result: List<PosterTextLine>): List<PosterTextLine> {
            if (result.size <= maxLines) return result
            val kept = result.take(maxLines).toMutableList()
            if (kept.isNotEmpty()) {
                kept[kept.lastIndex] = ellipsisOf(kept.last())
            }
            return kept
        }

        for (index in words.indices) {
            val word = words[index]
            val wordWidth = measure(word, style)
            val candidate = if (current.isEmpty()) wordWidth else currentWidth + space + wordWidth
            val overflowing = candidate > width
            if (!overflowing) {
                currentWidth = appendWord(current, currentWidth, word, wordWidth, space)
                continue
            }
            if (current.isNotEmpty()) {
                if (lines.size + 1 >= maxLines) {
                    val (fitted, fittedWidth) = ellipsize(words.drop(index).joinToString(" "), style, width)
                    flush()
                    lines += PosterTextLine(fitted, fittedWidth, truncated = true)
                    return capped(lines)
                }
                flush()
            }
            if (wordWidth <= width) {
                current.append(word)
                currentWidth = wordWidth
                continue
            }
            val (widthAfter, budgetHit) = breakLongWord(
                word = word,
                wordsAfter = words.drop(index + 1).joinToString(" "),
                lines = lines,
                current = current,
                style = style,
                width = width,
                maxLines = maxLines,
                flush = ::flush
            )
            currentWidth = widthAfter
            if (budgetHit) return capped(lines)
        }
        flush()
        return capped(lines)
    }

    /** Appends [word] to the line being built, with its separating space. */
    private fun appendWord(
        current: StringBuilder,
        currentWidth: Float,
        word: String,
        wordWidth: Float,
        space: Float
    ): Float {
        var width = currentWidth
        if (current.isNotEmpty()) {
            current.append(' ')
            width += space
        }
        current.append(word)
        return width + wordWidth
    }

    /**
     * A single word wider than the column, broken at exact-fit prefixes.
     *
     * Returns the width of whatever is left on the current line, and whether
     * the line budget ran out mid-word (the caller then returns the capped
     * lines, with the ellipsised remainder already appended).
     */
    private fun breakLongWord(
        word: String,
        wordsAfter: String,
        lines: MutableList<PosterTextLine>,
        current: StringBuilder,
        style: PosterTextStyle,
        width: Float,
        maxLines: Int,
        flush: () -> Unit
    ): Pair<Float, Boolean> {
        var rest = word
        var currentWidth = 0f
        while (rest.isNotEmpty()) {
            val fit = fitPrefix(rest, style, width).coerceAtLeast(1)
            current.append(rest, 0, fit)
            currentWidth = measure(current.toString(), style)
            rest = rest.substring(fit)
            if (rest.isEmpty()) break
            if (lines.size + 1 >= maxLines) {
                val (fitted, fittedWidth) = ellipsize(rest + " " + wordsAfter, style, width)
                flush()
                lines += PosterTextLine(fitted, fittedWidth, truncated = true)
                return currentWidth to true
            }
            flush()
            currentWidth = 0f
        }
        return currentWidth to false
    }

    private fun ellipsize(text: String, style: PosterTextStyle, width: Float): Pair<String, Float> {
        val trimmed = text.trimEnd()
        var end = trimmed.length
        while (end > 0 && measure(trimmed.substring(0, end) + "…", style) > width) end--
        val fitted = trimmed.substring(0, end).trimEnd() + "…"
        return fitted to measure(fitted, style)
    }

    /** Where a line of [width] starts inside a slot of [slotWidth] at [slotStart]. */
    fun alignedX(slotStart: Float, slotWidth: Float, width: Float, align: PosterBlockAlign): Float =
        when (align) {
            PosterBlockAlign.START -> slotStart
            PosterBlockAlign.CENTER -> slotStart + (slotWidth - width) / 2f
            PosterBlockAlign.END -> slotStart + (slotWidth - width)
        }

    /**
     * The largest size that still fits [text] in [maxLines] without an ellipsis.
     *
     * The headline is the poster's reason to exist, so when it does not fit it is
     * reduced rather than cut: a reader can forgive a small title, not half of one.
     * Not a pure binary search - a size either fits in its line budget or it does
     * not, and the answer is monotone, which is what the halving relies on. [minSize]
     * is the *preferred* floor: when even that size overflows, fitting keeps
     * shrinking to a hard floor instead of returning a size that is known to cut
     * the title off. A headline reduced a little too far is still the title; a
     * headline at a comfortable size with its second half replaced by an ellipsis
     * is not the poster's title any more. Only below the hard floor does the
     * caller get truncation, and by then the text cannot be set legibly at all.
     */
    fun fitSize(
        text: String,
        styleAt: (Float) -> PosterTextStyle,
        maxWidth: Float,
        maxLines: Int,
        maxSize: Float,
        minSize: Float
    ): Float {
        fun fits(size: Float): Boolean =
            wrap(text, styleAt(size), maxWidth, maxLines).let { lines ->
                lines.size <= maxLines && lines.none { it.truncated }
            }
        if (fits(maxSize)) return maxSize
        val floor = minOf(minSize, HARD_MIN_SIZE)
        if (!fits(floor)) return floor
        var low = if (fits(minSize)) minSize else floor
        var high = maxSize
        while (high - low > 1f) {
            val mid = (low + high) / 2f
            if (fits(mid)) low = mid else high = mid
        }
        return low
    }

    private fun fitPrefix(text: String, style: PosterTextStyle, room: Float): Int {
        var total = 0f
        var index = 0
        while (index < text.length) {
            val advance = charAdvance(text[index], style) * style.size
            if (index > 0 && total + advance > room) return index
            total += advance
            index++
        }
        return index
    }

    private fun tokenize(text: String): List<String> {
        val words = mutableListOf<String>()
        val current = StringBuilder()
        text.forEach { ch ->
            if (ch.isWhitespace()) {
                if (current.isNotEmpty()) {
                    words += current.toString()
                    current.setLength(0)
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) words += current.toString()
        return words
    }
}

/** The height of [lines] lines set in [style], rounded up so a slot always holds them. */
fun lineBlockHeight(style: PosterTextStyle, lines: Int): Float = ceil(style.lineHeight * lines)

/** Rounds [value] down to a multiple of [step]; used to keep cards on a grid. */
fun floorTo(value: Float, step: Float): Float = if (step <= 0f) value else floor(value / step) * step

/** The alignment a design asks for, as the planner spells it. */
fun PosterAlignment.toBlockAlign(): PosterBlockAlign = when (this) {
    PosterAlignment.START -> PosterBlockAlign.START
    PosterAlignment.CENTER -> PosterBlockAlign.CENTER
    PosterAlignment.END -> PosterBlockAlign.END
}
