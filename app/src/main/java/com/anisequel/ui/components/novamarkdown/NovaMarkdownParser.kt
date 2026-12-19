package com.anisequel.ui.components.novamarkdown

import java.util.Locale

/**
 * The AniList Markdown parser for NovaMarkdown.
 *
 * ## What this is written against
 *
 * AniList's own editor output and the community's AniFlavored Markdown guide
 * (`files.kiniro.uk/anilist-flavored-markdown-v1.md`), not GitHub Flavored
 * Markdown. The differences that matter are all here:
 *
 *  - a single newline is a line break, so paragraph lines are kept rather than
 *    joined into one line;
 *  - `~~~…~~~` centres, and so does `<center>` plus `align="…"` on `<p>`/`<div>`;
 *  - `img420(url)` and `img50%(url)` size an image;
 *  - `~!…!~` is a spoiler, as are `<span class="markdown-spoiler">` and
 *    `<div rel="spoiler">`;
 *  - `youtube(id)` and `webm(url)` are embeds;
 *  - `__text__` is bold (not underlined), and `<u>` is not allowed on the site;
 *  - AniList entity links become preview cards.
 *
 * Five forms are here because people write Discord in their bios, not because
 * AniList has them: `||spoiler||`, `-# subtext`, `>>> ` (quote to the end), and the
 * `youtube` embed's poster frame. They are read only where AniList has no meaning of
 * its own to protect - `__text__` stays bold, because that is what the site renders
 * and what its own editor inserts, and Dantotsu's editor offering `<u></u>` for
 * underline is exactly the trap this dialect note exists to avoid: the site strips
 * the tag, so the comment posts the markup.
 *
 * ## Why the parser is hand-written
 *
 * Every regex-first implementation of this dialect hits the same two walls: a
 * link label may itself contain a bold run or an image, and an emphasis run may
 * contain a link. The parser below is a small recursive-descent scanner: blocks
 * first, then inline tokens left to right with an explicit nesting cap. Every
 * loop advances, which is the property that matters on a public bio - a parse
 * runs on the Compose main thread, so a non-advancing branch is an ANR.
 */


internal const val MAX_INLINE_DEPTH = 6
internal const val MAX_BLOCK_DEPTH = 8
internal const val MAX_SPOILER_DEPTH = 4

internal fun parseNovaMarkdown(source: String): List<NovaBlock> {
    if (source.isBlank()) return emptyList()
    val normalized = normalizeNovaSource(source)
    return parseNovaBlocks(normalized.lines(), NovaAlign.Start, 0)
}

// ---------------------------------------------------------------------------
// Normalisation
// ---------------------------------------------------------------------------

internal val HTML_COMMENT = Regex("""<!--[\s\S]*?(?:-->|$)""")
internal val HTML_SCRIPT = Regex("""<script\b[\s\S]*?(?:</script\s*>|$)""", RegexOption.IGNORE_CASE)
internal val HTML_STYLE = Regex("""<style\b[\s\S]*?(?:</style\s*>|$)""", RegexOption.IGNORE_CASE)
internal val HTML_BREAK = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
// `#[xX]?`: the hexadecimal marker is case-insensitive in HTML, and the
// lowercase-only spelling left `&#X42;` undecoded as literal text.
internal val HTML_ENTITY = Regex("""&(#[xX]?[0-9A-Fa-f]+|[A-Za-z][A-Za-z0-9]+);""")

/** Collapses 4+ blank lines to one break, per [normalizeNovaSource]. Hoisted: the parser runs per rendered document, and a compiled pattern was rebuilt on every call. */
internal val NEWLINE_RUN = Regex("""\n{4,}""")

internal val NAMED_ENTITIES = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
    "nbsp" to " ", "ensp" to " ", "emsp" to " ", "thinsp" to " ",
    "lpar" to "(", "rpar" to ")", "lsqb" to "[", "rsqb" to "]",
    "lcub" to "{", "rcub" to "}", "verbar" to "|", "vert" to "|",
    "tilde" to "~", "excl" to "!", "num" to "#", "dollar" to "$",
    "percnt" to "%", "ast" to "*", "plus" to "+", "comma" to ",",
    "period" to ".", "sol" to "/", "colon" to ":", "semi" to ";",
    "equals" to "=", "quest" to "?", "commat" to "@", "lowbar" to "_",
    "hyphen" to "-", "dash" to "-", "ndash" to "–", "mdash" to "—",
    "hellip" to "…", "copy" to "©", "reg" to "®", "trade" to "™",
    "deg" to "°", "middot" to "·", "bull" to "•", "laquo" to "«",
    "raquo" to "»", "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘",
    "rsquo" to "’", "hearts" to "♥", "star" to "☆", "check" to "✓",
)

/**
 * One pass over the raw document.
 *
 * HTML that has no block meaning is removed here rather than in the inline
 * walk because a bio may carry a `<script>` or a `<style>` from a pasted widget,
 * and neither should ever reach a renderer. `<br>` becomes a newline, which is
 * what AniList itself does with it. Entities are decoded once, here, so a URL
 * captured later (`&amp;` in a query string) is the URL the author wrote.
 */
internal fun normalizeNovaSource(source: String): String {
    var text = source.replace("\r\n", "\n").replace('\r', '\n')
    text = HTML_COMMENT.replace(text, "")
    text = HTML_SCRIPT.replace(text, "")
    text = HTML_STYLE.replace(text, "")
    text = decodeNovaEntities(text)
    // No second strip after decoding. A decoded `<`/`>` arrives as `\<`/`\>`
    // (see [decodeNovaEntities]), which no tag pattern matches and which the
    // inline scanner reads as the literal character - so `&lt;script&gt;` is
    // inert text the author can see, exactly as AniList shows it, instead
    // of markup. The old second pass deleted that text outright, which
    // protected against a payload this renderer could never execute while
    // silently discarding the author's words.
    // A raw HTML tag may wrap its attributes across lines. Block parsing is
    // line-oriented, so a newline inside `<img width='96%'\n src='…'>` used to
    // split the tag (and a blank line inside it turned into literal markup).
    // Collapse only newlines that are inside a quoted/angle tag, outside code
    // fences, so ordinary prose and code stay byte-for-byte as authored.
    text = collapseNovaTagLineBreaks(text)
    text = HTML_BREAK.replace(text, "\n")
    // Three or more blank lines are one paragraph break; two is already one.
    text = text.replace(NEWLINE_RUN, "\n\n\n")
    return text
}

/**
 * Joins line breaks inside HTML tags (outside backtick fences) into spaces.
 *
 * HTML treats a newline between attributes as whitespace. The line-based block
 * parser does not, and a tag split across lines was either read as literal
 * markup or split at a blank line. The join is quote-aware and only starts on
 * a plausible tag opener, so `1 < 2` prose and code fences are untouched.
 */
private fun collapseNovaTagLineBreaks(source: String): String {
    if (!source.contains('\n')) return source
    val lines = source.split('\n')
    val out = StringBuilder(source.length)
    var inFence = false
    var pending: StringBuilder? = null

    for ((index, line) in lines.withIndex()) {
        val hasNewline = index < lines.lastIndex
        val open = pending
        if (open != null) {
            pending = resumeNovaPendingTag(open, line, hasNewline, out)
            continue
        }
        if (FENCE.matches(line)) {
            inFence = !inFence
            appendNovaLine(out, line, hasNewline)
            continue
        }
        if (inFence) {
            appendNovaLine(out, line, hasNewline)
            continue
        }
        pending = scanNovaTagLine(line, hasNewline, out)
    }
    pending?.let { out.append(it) }
    return out.toString()
}

private fun appendNovaLine(out: StringBuilder, line: String, hasNewline: Boolean) {
    out.append(line)
    if (hasNewline) out.append('\n')
}

private fun looksLikeNovaTagStart(segment: String, lt: Int): Boolean {
    // `\<` is the sentinel decodeNovaEntities emits for a literal `<`; it is
    // prose, not a tag opener, and must not join the next line.
    if (lt > 0 && segment[lt - 1] == '\\') return false
    val next = segment.getOrNull(lt + 1) ?: return false
    return next.isLetter() || next == '/' || next == '!'
}

private fun scanNovaTagLine(
    segment: String,
    appendNewline: Boolean,
    out: StringBuilder
): StringBuilder? {
    var cursor = 0
    while (cursor < segment.length) {
        val lt = segment.indexOf('<', cursor)
        if (lt < 0) {
            out.append(segment, cursor, segment.length)
            break
        }
        if (!looksLikeNovaTagStart(segment, lt)) {
            out.append(segment, cursor, lt + 1)
            cursor = lt + 1
            continue
        }
        val end = findNovaHtmlTagEnd(segment, lt)
        if (end < 0) {
            out.append(segment, cursor, lt)
            return StringBuilder().append(segment.substring(lt))
        }
        out.append(segment, cursor, end + 1)
        cursor = end + 1
    }
    if (appendNewline) out.append('\n')
    return null
}

private fun resumeNovaPendingTag(
    open: StringBuilder,
    line: String,
    hasNewline: Boolean,
    out: StringBuilder
): StringBuilder? {
    open.append(' ').append(line.trim())
    val buffered = open.toString()
    val end = findNovaHtmlTagEnd(buffered, 0)
    if (end < 0) return open
    out.append(buffered, 0, end + 1)
    val suffix = buffered.substring(end + 1)
    if (suffix.isNotEmpty()) {
        return scanNovaTagLine(suffix, hasNewline, out)
    }
    if (hasNewline) out.append('\n')
    return null
}

private fun decodeNovaEntities(text: String): String {
    if (!text.contains('&')) return text
    return HTML_ENTITY.replace(text) { match ->
        val body = match.groupValues[1]
        val decoded = if (body.startsWith("#")) {
            val code = if (body.startsWith("#x") || body.startsWith("#X")) {
                body.drop(2).toIntOrNull(16)
            } else {
                body.drop(1).toIntOrNull()
            }
            if (code == null || code <= 0 || code > Character.MAX_CODE_POINT ||
                code in 0xD800..0xDFFF
            ) {
                match.value
            } else {
                String(Character.toChars(code))
            }
        } else {
            NAMED_ENTITIES[body.lowercase(Locale.ROOT)] ?: match.value
        }
        // Decoded text stays inert: a `<` an entity produced is prose, not
        // the start of a tag, so it is escaped with the same backslash the
        // inline scanner already honours (`\<` reads as a literal `<`).
        // Without this, `&lt;b&gt;bold&lt;/b&gt;` rendered bold - markup the
        // author wrote as text, which AniList shows as text. A decoded
        // backslash is escaped for the same reason: `&#92;*` must not turn
        // the following `*` into an escape sequence. Code blocks restore
        // these via [unescapeNovaCodeSentinels].
        when (decoded) {
            "<" -> "\\<"
            ">" -> "\\>"
            "\\" -> "\\\\"
            else -> decoded
        }
    }
}

/**
 * Restores the characters [decodeNovaEntities] escaped, for code content.
 *
 * A fence is literal text, so `&lt;b&gt;` in one must display as `<b>`, not
 * as `\<b\>`. An authored `\<` inside a fence is indistinguishable from a
 * decoded one after normalisation and also loses its backslash; that is
 * the one place the sentinel costs fidelity, and it only ever shows a
 * decoded character where the author typed an escape for the same one.
 */
private fun unescapeNovaCodeSentinels(text: String): String {
    if (!text.contains('\\')) return text
    val out = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val char = text[i]
        if (char == '\\' && i + 1 < text.length &&
            (text[i + 1] == '<' || text[i + 1] == '>' || text[i + 1] == '\\')
        ) {
            out.append(text[i + 1])
            i += 2
        } else {
            out.append(char)
            i++
        }
    }
    return out.toString()
}

// ---------------------------------------------------------------------------
// Block parser
// ---------------------------------------------------------------------------

/**
 * Whether the line at [index] begins a block, which ends any paragraph above it.
 *
 * Kept separate from the block handlers so the paragraph loop and the setext
 * look-ahead ask the same question. A handler that consumes a line the paragraph
 * would also have consumed is how a document loses text; a line the paragraph
 * refuses that no handler accepts is how a parser hangs. Every branch here is a
 * line a handler below owns or a line the loop skips.
 */
private fun startsNovaBlock(lines: List<String>, index: Int): Boolean {
    val raw = lines[index]
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return true
    return startsNovaTextBlock(raw, trimmed) ||
        startsNovaHtmlBlock(trimmed) ||
        startsNovaMediaBlock(lines, index, trimmed)
}

/**
 * Net anchors opened by one line.
 *
 * AniList authors routinely put an opening `<a>` on its own line, the image on
 * the next and `</a>` after that. The block walk below would otherwise end the
 * paragraph at the standalone image, leaving the opening tag as literal text -
 * which is exactly the `<a href=…>` a bio reader sees at the bottom of a profile.
 */
private fun novaAnchorDelta(line: String): Int =
    ANCHOR_OPEN_TAG.findAll(line).count() - ANCHOR_CLOSE_TAG.findAll(line).count()

/**
 * A block starter that may be swallowed into a paragraph while an anchor is open.
 *
 * AniList routinely writes `<a>`, then a picture, then `</a>` on three lines. The
 * picture looks like a media block to [startsNovaBlock], so it has to stay in the
 * link. Nothing else may cross that boundary: an unclosed `<a>` followed by a
 * heading used to turn the entire rest of the bio into one literal paragraph.
 */
private fun continuesNovaAnchor(trimmed: String): Boolean =
    standaloneNovaImage(trimmed) != null ||
        parseNovaVideo(trimmed) != null ||
        matchNovaHtmlOpenTag(trimmed, "escape") != null

private fun startsNovaTextBlock(raw: String, trimmed: String): Boolean =
    FENCE.matches(trimmed) ||
        ATX_HEADING.matches(trimmed) ||
        isNovaHorizontalRule(trimmed) ||
        HTML_HR.matches(trimmed) ||
        trimmed.startsWith(">") ||
        SUBTEXT_ITEM.matches(trimmed) ||
        BULLET_ITEM.matches(raw) ||
        ORDERED_ITEM.matches(raw) ||
        isNovaTildeCenterOpen(trimmed) ||
        matchNovaHtmlOpenTag(trimmed, "center") != null ||
        matchNovaHtmlOpenTag(trimmed, "p", "div") != null

private fun startsNovaHtmlBlock(trimmed: String): Boolean =
    matchNovaHtmlOpenTag(trimmed, "blockquote") != null ||
        matchNovaHtmlOpenTag(trimmed, "pre") != null ||
        matchNovaHtmlOpenTag(trimmed, "ul", "ol") != null ||
        isNovaHtmlImageLine(trimmed) ||
        matchNovaHtmlOpenTag(trimmed, "escape") != null ||
        isLegacySpoilerStart(trimmed) ||
        looksLikeHtmlSpoiler(trimmed)

private fun startsNovaMediaBlock(lines: List<String>, index: Int, trimmed: String): Boolean =
    standaloneNovaImage(trimmed) != null ||
        parseNovaVideo(trimmed) != null ||
        looksLikeAniListEntity(trimmed) ||
        looksLikeNovaTable(lines, index)

private fun looksLikeHtmlSpoiler(trimmed: String): Boolean {
    val open = matchNovaHtmlOpenTag(trimmed, "div", "span") ?: return false
    if (!isNovaSpoiler(open.attrs)) return false
    // A one-line `<span class="markdown-spoiler">…</span>` sits inside a sentence,
    // not between blocks. The block reader declines it (see `readHtmlSpoiler`), so
    // treating it as a block start would strand the line as unparsed text.
    if (open.name == "span" && findClosingTag(open.rest, "span", 0) != null) return false
    return true
}

private fun looksLikeAniListEntity(trimmed: String): Boolean =
    parseNovaEntityUrl(trimmed.removeSurrounding("<", ">").trim()) != null

/** A cheap table check for the paragraph loop; the real parser builds the cells. */
private fun looksLikeNovaTable(lines: List<String>, index: Int): Boolean {
    if (index + 1 >= lines.size) return false
    val header = lines[index].trim()
    val separator = lines[index + 1].trim()
    if (!header.contains('|') || !separator.contains('|')) return false
    val cells = splitNovaTableRow(separator)
    return cells.isNotEmpty() && cells.all { SEPARATOR_CELL.matches(it.trim()) }
}

internal fun parseNovaBlocks(
    lines: List<String>,
    align: NovaAlign,
    depth: Int
): List<NovaBlock> {
    val out = mutableListOf<NovaBlock>()
    var i = 0

    while (i < lines.size) {
        val trimmed = lines[i].trimEnd().trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Past the nesting cap the rest is readable text. A bio that nests
        // deeper than this is malformed, and a stack overflow is not a render.
        if (depth > MAX_BLOCK_DEPTH) {
            out += NovaBlock.Paragraph(listOf(NovaInline.Text(trimmed)), align)
            i++
            continue
        }

        val block = parseNovaHeadingBlock(lines, i, align, depth)
            ?: parseNovaHtmlBlock(lines, i, align, depth)
            ?: parseNovaStructuredBlock(lines, i, align, depth)
        if (block != null) {
            out += block.first
            i = block.second
            continue
        }

        // ---- paragraph -----------------------------------------------------
        // A paragraph normally stops at the next block. An open anchor keeps it
        // going across a picture line, because a picture between `<a>` and
        // `</a>` belongs to the link. That is the only block it may cross: a
        // stray opening tag must not eat the headings and spoilers after it.
        val paragraphLines = mutableListOf<String>()
        var openAnchors = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (startsNovaBlock(lines, i) &&
                (openAnchors == 0 || !continuesNovaAnchor(line))
            ) {
                break
            }
            paragraphLines += line
            openAnchors = (openAnchors + novaAnchorDelta(line)).coerceAtLeast(0)
            i++
        }

        if (paragraphLines.isEmpty()) {
            // A block starter that also refuses to consume its own line is the
            // one shape that can hang this loop. Emitting it as text guarantees
            // progress and keeps the author's line visible.
            out += NovaBlock.Paragraph(listOf(NovaInline.Text(trimmed)), align)
            i++
        } else {
            out += paragraphBlocks(paragraphLines.joinToString("\n"), align)
        }
    }

    return out
}

/** Tilde/centre wrappers, fences, headings and rules. */
private fun parseNovaHeadingBlock(
    lines: List<String>,
    start: Int,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val line = lines[start].trimEnd()
    val trimmed = line.trim()

    val tilde = parseNovaTildeCenterBlock(lines, start, trimmed, align, depth)
    if (tilde != null) return tilde

    val center = readNovaCenterBlock(lines, start, trimmed, align, depth)
    if (center != null) return center
    val fence = readNovaFenceBlock(lines, start, line, align)
    if (fence != null) return fence
    val setext = readNovaSetextBlock(lines, start, trimmed, align)
    if (setext != null) return setext

    val atx = ATX_HEADING.matchEntire(trimmed)
    if (atx != null) {
        val level = atx.groupValues[1].length.coerceAtMost(6)
        return listOf(
            NovaBlock.Heading(level, parseNovaInlinesNormalized(atx.groupValues[2]), align)
        ) to start + 1
    }

    if (isNovaHorizontalRule(trimmed) || HTML_HR.matches(trimmed)) {
        return listOf(NovaBlock.Rule) to start + 1
    }
    return null
}

/**
 * A `~~~…~~~` centre span whose markers may share a line with content.
 *
 * The old reader only recognised a line that was exactly `~~~` (or the
 * `~~~center` alias) or a whole-line `~~~text~~~` span. AniList's own
 * preprocessor converts every pair of markers, so `~~~<u>hi</u>` followed by
 * `img(url)~~~` - the shape profiles come back with - opened nothing: the
 * closing tildes fell through to the inline scanner and struck the body
 * through with the markers showing. Reading the opener and closer as a pair
 * around any number of lines, with the tail outside the centre, matches the
 * site's conversion.
 */
private fun parseNovaTildeCenterBlock(
    lines: List<String>,
    start: Int,
    trimmed: String,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    if (!isNovaTildeCenterOpen(trimmed)) return null

    // `~~~center` is an opener alias, not the word "center" as centred text.
    val afterOpen = if (trimmed.equals("~~~center", true)) {
        ""
    } else {
        trimmed.substring(TILDE_CENTER.length)
    }

    val sameLineClose = afterOpen.indexOf(TILDE_CENTER)
    if (sameLineClose >= 0) {
        val body = afterOpen.substring(0, sameLineClose)
        val suffix = afterOpen.substring(sameLineClose + TILDE_CENTER.length)
        return parseAligned(body.trim(), NovaAlign.Center, depth + 1) +
            novaSuffixBlocks(suffix, align, depth + 1) to start + 1
    }

    val bodyLines = mutableListOf<String>()
    if (afterOpen.isNotBlank()) bodyLines += afterOpen
    val (rest, suffix, next) = collectUntilToken(lines, start + 1, TILDE_CENTER)
    if (rest.isNotEmpty()) bodyLines += rest
    return parseAligned(bodyLines.joinToString("\n"), NovaAlign.Center, depth + 1) +
        novaSuffixBlocks(suffix, align, depth + 1) to next
}

private fun readNovaCenterBlock(
    lines: List<String>,
    start: Int,
    trimmed: String,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val centerOpen = matchNovaHtmlOpenTag(trimmed, "center") ?: return null
    val first = centerOpen.rest
    val inlineClose = findClosingTag(first, "center", 0)
    if (inlineClose != null) {
        val blocks = parseAligned(
            first.substring(0, inlineClose.first),
            NovaAlign.Center,
            depth + 1
        ).toMutableList()
        val after = first.substring(inlineClose.last + 1).trim()
        if (after.isNotEmpty()) {
            // Outside the centre again: the inherited alignment, not Center.
            blocks += parseNovaBlocks(after.lines(), align, depth + 1)
        }
        return blocks to start + 1
    }
    val (body, suffix, next) = collectUntilClosingTag(lines, start + 1, "center")
    val content = listOf(first).filter { it.isNotBlank() } + body.lines()
    return parseAligned(content.joinToString("\n"), NovaAlign.Center, depth + 1) +
        novaSuffixBlocks(suffix, align, depth + 1) to next
}

private fun readNovaFenceBlock(
    lines: List<String>,
    start: Int,
    line: String,
    align: NovaAlign
): Pair<List<NovaBlock>, Int>? {
    val fence = FENCE.matchEntire(line) ?: return null
    val marker = fence.groupValues[1]
    val language = fence.groupValues[2].trim().takeIf { it.isNotEmpty() }
    val code = mutableListOf<String>()
    var j = start + 1
    while (j < lines.size && !lines[j].trimStart().startsWith(marker)) {
        code += lines[j]
        j++
    }
    val next = if (j < lines.size) j + 1 else j
    // A fence is literal: entities decoded during normalisation show as
    // the characters they mean, not as their `\<` escape sentinels.
    return listOf(
        NovaBlock.Code(language, unescapeNovaCodeSentinels(code.joinToString("\n")), align)
    ) to next
}

private fun readNovaSetextBlock(
    lines: List<String>,
    start: Int,
    trimmed: String,
    align: NovaAlign
): Pair<List<NovaBlock>, Int>? {
    val underlined = lines.getOrNull(start + 1)?.trim() ?: return null
    val isTitleLine = !startsNovaBlock(lines, start) && !isNovaHorizontalRule(trimmed)
    if (!isTitleLine) return null
    if (SETEXT_H1.matches(underlined)) {
        return listOf(
            NovaBlock.Heading(1, parseNovaInlinesNormalized(trimmed), align)
        ) to start + 2
    }
    if (SETEXT_H2.matches(underlined)) {
        return listOf(
            NovaBlock.Heading(2, parseNovaInlinesNormalized(trimmed), align)
        ) to start + 2
    }
    return null
}

/** HTML spoilers, block quotes, pre blocks, lists and align containers. */
private fun parseNovaHtmlBlock(
    lines: List<String>,
    start: Int,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val trimmed = lines[start].trimEnd().trim()

    val htmlSpoiler = readHtmlSpoiler(lines, start, align, depth)
    if (htmlSpoiler != null) {
        return htmlSpoiler
    }

    if (isLegacySpoilerStart(trimmed)) {
        return readLegacySpoiler(lines, start, align, depth)
    }

    // `<escape>` is a block here, not just an inline span. A bare AniList URL or
    // an image on its own line inside it is a block starter, so the paragraph
    // walk would otherwise peel it off and draw a card the author asked not to
    // have. Collect the whole body as literal text before the inline scanner.
    val escapeOpen = matchNovaHtmlOpenTag(trimmed, "escape")
    if (escapeOpen != null) {
        return readNovaEscapeBlock(lines, start, escapeOpen.rest, align)
    }

    return readNovaQuoteBlock(lines, start, trimmed, align, depth)
        ?: readNovaPreBlock(lines, start, trimmed, align)
        ?: readNovaHtmlListBlock(lines, start, trimmed, align)
        ?: readNovaAlignBlock(lines, start, trimmed, align, depth)
        ?: strayNovaCloseTag(start, trimmed)
}

/** A stray close is a wrapper's remainder, not a sentence. */
private fun strayNovaCloseTag(start: Int, trimmed: String): Pair<List<NovaBlock>, Int>? =
    if (trimmed.startsWith("</") && trimmed.endsWith(">")) {
        emptyList<NovaBlock>() to start + 1
    } else {
        null
    }

/** `<blockquote>` as a quote, inline or collected over the following lines. */
private fun readNovaQuoteBlock(
    lines: List<String>,
    start: Int,
    first: String,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val quote = matchNovaHtmlOpenTag(first, "blockquote") ?: return null
    val inner = quote.rest
    val inlineClose = findClosingTag(inner, "blockquote", 0)
    if (inlineClose != null) {
        val suffix = inner.substring(inlineClose.last + 1)
        return listOf(
            NovaBlock.Quote(
                parseNovaBlocks(inner.substring(0, inlineClose.first).lines(), align, depth + 1),
                align
            )
        ) + novaSuffixBlocks(suffix, align, depth + 1) to start + 1
    }
    val (body, suffix, next) = collectUntilClosingTag(lines, start + 1, "blockquote")
    val content = listOf(inner).filter { it.isNotBlank() } + body.lines()
    return listOf(
        NovaBlock.Quote(
            parseNovaBlocks(content.joinToString("\n").lines(), align, depth + 1),
            align
        )
    ) + novaSuffixBlocks(suffix, align, depth + 1) to next
}

/** `<pre>` as a plain code block, with the tags stripped from its body. */
private fun readNovaPreBlock(
    lines: List<String>,
    start: Int,
    first: String,
    align: NovaAlign
): Pair<List<NovaBlock>, Int>? {
    val pre = matchNovaHtmlOpenTag(first, "pre") ?: return null
    val inner = pre.rest
    val inlineClose = findClosingTag(inner, "pre", 0)
    if (inlineClose != null) {
        val suffix = inner.substring(inlineClose.last + 1)
        val code = unescapeNovaCodeSentinels(
            stripNovaHtmlTags(inner.substring(0, inlineClose.first))
        )
        return listOf(NovaBlock.Code(null, code, align)) +
            novaSuffixBlocks(suffix, align, 0) to start + 1
    }
    val (body, suffix, next) = collectUntilClosingTag(lines, start + 1, "pre")
    val content = (listOf(inner) + body.lines()).joinToString("\n")
    val code = unescapeNovaCodeSentinels(stripNovaHtmlTags(content))
    return listOf(NovaBlock.Code(null, code, align)) +
        novaSuffixBlocks(suffix, align, 0) to next
}

/** `<ul>`/`<ol>` as a bullet list. */
private fun readNovaHtmlListBlock(
    lines: List<String>,
    start: Int,
    first: String,
    align: NovaAlign
): Pair<List<NovaBlock>, Int>? {
    val list = matchNovaHtmlOpenTag(first, "ul", "ol") ?: return null
    val ordered = list.name == "ol"
    val inner = list.rest
    val inlineClose = findClosingTag(inner, list.name, 0)
    val (body, suffix, next) = if (inlineClose != null) {
        Triple("", inner.substring(inlineClose.last + 1), start + 1)
    } else {
        collectUntilClosingTag(lines, start + 1, list.name)
    }
    val source = (listOf(if (inlineClose != null) inner.substring(0, inlineClose.first) else inner) +
        body.lines()).joinToString("\n")
    val items = parseNovaHtmlListItems(source).map { item ->
        NovaListItem(
            listOf(NovaBlock.Paragraph(parseNovaInlinesNormalized(item.trim())))
        )
    }
    return listOf(NovaBlock.BulletList(ordered, 1, items, align)) +
        novaSuffixBlocks(suffix, align, 0) to next
}

/** The inner HTML of each `<li>` in [source], quote-aware and nesting-aware. */
private fun parseNovaHtmlListItems(source: String): List<String> {
    val items = mutableListOf<String>()
    var cursor = 0
    while (cursor < source.length) {
        val lt = source.indexOf("<li", cursor, ignoreCase = true)
        if (lt < 0) break
        val end = findNovaHtmlTagEnd(source, lt)
        if (end < 0) break
        val raw = source.substring(lt + 1, end).trimStart()
        val name = raw.takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (!name.equals("li", ignoreCase = true)) {
            cursor = end + 1
            continue
        }
        val close = findClosingTag(source, "li", end + 1)
        if (close == null) {
            cursor = end + 1
            continue
        }
        items += source.substring(end + 1, close.first)
        cursor = close.last + 1
    }
    return items
}

/** `<p>`/`<div>` with an alignment attribute, parsed as a sub-document. */
private fun readNovaAlignBlock(
    lines: List<String>,
    start: Int,
    first: String,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val aligned = matchNovaHtmlOpenTag(first, "p", "div") ?: return null
    val tag = aligned.name
    val innerAlign = novaAlignFrom(aligned.attrs) ?: align
    val inner = aligned.rest
    val inlineClose = findClosingTag(inner, tag, 0)
    if (inlineClose != null) {
        return parseAligned(inner.substring(0, inlineClose.first), innerAlign, depth + 1) +
            novaSuffixBlocks(inner.substring(inlineClose.last + 1), align, depth + 1) to start + 1
    }
    val (body, suffix, next) = collectUntilClosingTag(lines, start + 1, tag)
    val content = listOf(inner).filter { it.isNotBlank() } + body.lines()
    return parseAligned(content.joinToString("\n"), innerAlign, depth + 1) +
        novaSuffixBlocks(suffix, align, depth + 1) to next
}

/** Reads `<escape>…</escape>` as one literal paragraph. */
private fun readNovaEscapeBlock(
    lines: List<String>,
    start: Int,
    afterOpen: String,
    align: NovaAlign
): Pair<List<NovaBlock>, Int> {
    val literal = StringBuilder()
    var rest = ""
    var next = start + 1

    val inlineClose = ESCAPE_CLOSE.find(afterOpen)
    if (inlineClose != null) {
        literal.append(afterOpen, 0, inlineClose.range.first)
        rest = afterOpen.substring(inlineClose.range.last + 1)
    } else {
        literal.append(afterOpen)
        while (next < lines.size) {
            val line = lines[next]
            val close = ESCAPE_CLOSE.find(line)
            if (close != null) {
                literal.append('\n').append(line, 0, close.range.first)
                rest = line.substring(close.range.last + 1)
                next++
                break
            }
            literal.append('\n').append(line)
            next++
        }
    }

    val inlines = mutableListOf<NovaInline>(NovaInline.Text(literal.toString().trim('\n')))
    // Keep the leading space of text after `</escape>`: trimming it glues the
    // two halves into one word ("literaland more").
    if (rest.isNotBlank()) inlines += parseNovaInlinesNormalized(rest.trimEnd())
    return listOf(NovaBlock.Paragraph(inlines, align)) to next
}

/** Quotes, real lists, tables, media and entity cards. */
private fun parseNovaStructuredBlock(
    lines: List<String>,
    start: Int,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val line = lines[start].trimEnd()
    val trimmed = line.trim()

    // Discord's `>>> ` quotes the rest of the message, not the rest of the line: the
    // run is unmarked, and there is no closing token to look for, so the block is
    // everything from here to the end of the document. It is checked before the
    // `>` branch below, which would otherwise read it as a one-line quote of ">> ".
    val multilineQuote = MULTILINE_QUOTE.matchEntire(trimmed)
    if (multilineQuote != null) {
        val body = mutableListOf<String>()
        multilineQuote.groupValues[1].takeIf { it.isNotBlank() }?.let(body::add)
        body += lines.subList(start + 1, lines.size)
        return listOf(
            NovaBlock.Quote(parseNovaBlocks(body, align, depth + 1), align)
        ) to lines.size
    }

    val subtext = SUBTEXT_ITEM.matchEntire(trimmed)
    if (subtext != null) {
        return listOf(
            NovaBlock.Subtext(parseNovaInlinesNormalized(subtext.groupValues[1]), align)
        ) to start + 1
    }

    if (trimmed.startsWith(">")) {
        val quoteLines = mutableListOf<String>()
        var j = start
        while (j < lines.size && lines[j].trimStart().startsWith(">")) {
            quoteLines += lines[j].trimStart().removePrefix(">").removePrefix(" ")
            j++
        }
        return listOf(
            NovaBlock.Quote(parseNovaBlocks(quoteLines, align, depth + 1), align)
        ) to j
    }

    val bullet = BULLET_ITEM.matchEntire(line)
    if (bullet != null) {
        val (list, next) = readNovaList(
            lines = lines,
            start = start,
            ordered = false,
            baseIndent = bullet.groupValues[1].length,
            align = align,
            depth = depth
        )
        return listOf(list) to next
    }

    val numbered = ORDERED_ITEM.matchEntire(line)
    if (numbered != null) {
        val (list, next) = readNovaList(
            lines = lines,
            start = start,
            ordered = true,
            baseIndent = numbered.groupValues[1].length,
            align = align,
            depth = depth
        )
        return listOf(list) to next
    }

    val table = parseNovaTable(lines, start) { parseNovaInlinesNormalized(it) }
    if (table != null) {
        return listOf(table.first.copy(align = align)) to table.second
    }

    val image = standaloneNovaImage(trimmed)
    if (image != null) {
        return listOf(image.copy(align = align)) to start + 1
    }

    val video = parseNovaVideo(trimmed)
    if (video != null) {
        return listOf(video.copy(align = align)) to start + 1
    }

    val bareEntity = trimmed.removeSurrounding("<", ">").trim()
    val entity = parseNovaEntityUrl(bareEntity)
    if (entity != null) {
        return listOf(
            NovaBlock.Preview(
                url = novaEntityAbsoluteUrl(bareEntity),
                type = entity.first,
                id = entity.third,
                title = novaTitleFromSlug(entity.second, entity.first, entity.third),
                align = align
            )
        ) to start + 1
    }
    return null
}

/** Parses [source] as a centred/styled sub-document. */
private fun parseAligned(source: String, align: NovaAlign, depth: Int): List<NovaBlock> =
    parseNovaBlocks(source.lines(), align, depth).map { it.novaAligned(align) }

private fun NovaBlock.novaAligned(align: NovaAlign): NovaBlock {
    // Nearest declaration wins: a block that already carries a non-default
    // alignment got it from its own `align=` inside this container, and
    // stamping the parent's over it made `<p align="right">` inside a
    // `<center>` centred - the child explicitly overriding the parent is
    // the whole point of nesting alignments. An explicit `left` reads the
    // same as the default here (Start), so that one case still inherits;
    // the HTML converter keeps it, because it stamps at conversion time.
    if (this.align != NovaAlign.Start) return this
    return novaAlignedCopy(align)
}

private fun NovaBlock.novaAlignedCopy(align: NovaAlign): NovaBlock = when (this) {
    is NovaBlock.Heading -> copy(align = align)
    is NovaBlock.Paragraph -> copy(align = align)
    is NovaBlock.Subtext -> copy(align = align)
    is NovaBlock.Quote -> copy(align = align)
    is NovaBlock.Code -> copy(align = align)
    is NovaBlock.BulletList -> copy(align = align)
    is NovaBlock.Table -> copy(align = align)
    is NovaBlock.Image -> copy(align = align)
    is NovaBlock.Video -> copy(align = align)
    is NovaBlock.Spoiler -> copy(align = align)
    is NovaBlock.Preview -> copy(align = align)
    NovaBlock.Rule -> this
}

/**
 * A paragraph plus the preview cards for any AniList links it contained.
 *
 * The cards are separate blocks rather than inline widgets: a card is a
 * full-width surface with a poster, and AniList draws it after the sentence, not
 * inside it. Centring travels with both.
 */
private fun paragraphBlocks(text: String, align: NovaAlign): List<NovaBlock> {
    if (text.isBlank()) return emptyList()
    val (kept, links) = splitNovaMediaLinks(parseNovaInlinesNormalized(text))
    val blocks = mutableListOf<NovaBlock>()
    if (kept.isNotEmpty()) {
        blocks += NovaBlock.Paragraph(kept, align)
    }
    links.forEach { link ->
        blocks += NovaBlock.Preview(link.url, link.type, link.id, link.label, align)
    }
    return blocks
}

/**
 * The lines of a container up to [token], what follows the token on its
 * line, and the index just past that line.
 *
 * The suffix matters: `</center> and a tail` carries prose after the close,
 * and dropping it because the container reader only wanted the body is how
 * a line of a bio disappears. Every container reader appends the suffix as
 * blocks in its own alignment (see [novaSuffixBlocks]).
 */
internal fun collectUntilToken(
    lines: List<String>,
    start: Int,
    token: String
): Triple<String, String, Int> {
    val body = mutableListOf<String>()
    var i = start
    while (i < lines.size) {
        val line = lines[i]
        val at = line.indexOf(token, ignoreCase = true)
        if (at >= 0) {
            if (at > 0) body += line.substring(0, at)
            return Triple(body.joinToString("\n"), line.substring(at + token.length), i + 1)
        }
        body += line
        i++
    }
    return Triple(body.joinToString("\n"), "", i)
}

/** Like [collectUntilToken], but matches a closing tag with whitespace or attributes. */
internal fun collectUntilClosingTag(
    lines: List<String>,
    start: Int,
    tag: String
): Triple<String, String, Int> {
    val body = mutableListOf<String>()
    var i = start
    while (i < lines.size) {
        val line = lines[i]
        val close = findClosingTag(line, tag, 0)
        if (close != null) {
            if (close.first > 0) body += line.substring(0, close.first)
            return Triple(body.joinToString("\n"), line.substring(close.last + 1), i + 1)
        }
        body += line
        i++
    }
    return Triple(body.joinToString("\n"), "", i)
}

/**
 * Blocks written after a container's close token, in the alignment that
 * was in force *outside* the container.
 *
 * The suffix of `<center>x</center> tail` is not centred: the centre ended
 * at its close tag. Parsing it as part of the centred body left-aligned it
 * against its neighbours in the very way the alignment suffix exists to
 * avoid, and dropping it (the older behaviour) lost the words entirely.
 */
internal fun novaSuffixBlocks(
    suffix: String,
    align: NovaAlign,
    depth: Int
): List<NovaBlock> =
    if (suffix.isBlank()) emptyList()
    else parseNovaBlocks(suffix.lines(), align, depth)

private fun novaAlignFrom(attrs: String): NovaAlign? {
    val value = ALIGN_ATTR.find(attrs)?.groupValues?.get(1)
        ?: STYLE_ALIGN.find(attrs)?.groupValues?.get(1)
        ?: return null
    return when (value.lowercase(Locale.ROOT)) {
        "center" -> NovaAlign.Center
        "right" -> NovaAlign.End
        "justify" -> NovaAlign.Justify
        else -> NovaAlign.Start
    }
}
