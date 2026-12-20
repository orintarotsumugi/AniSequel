/*
 * Portions of this file are adapted from Dantotsu
 * (https://github.com/itsmechinmoy/Dantotsu) by itsmechinmoy
 * (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: the raw `~!{label}…!~` spoiler marker regex and
 * optional-label split in `NOVA_RAW_SPOILER_MARKERS` and
 * `splitNovaRawSpoilerContent()` follow `RAW_SPOILER_REGEX` and
 * `convertRawSpoilersToHtml()` in Dantotsu's `AniMarkdown.kt`; the label is
 * validated through AniSequel's `sanitizeNovaSpoilerLabel` instead of being
 * escaped into an HTML attribute, and the block spoiler path reuses the split
 * so it can label a `~!{label}…!~` block too. The rest of this file is
 * AniSequel's own.
 */

package com.anisequel.ui.components.novamarkdown

import java.util.Locale

/**
 * The larger AniList constructs: spoilers, lists, tables, whole-line media and
 * the HTML attribute reader they share.
 *
 * Kept apart from `parseNovaBlocks` so each file has one job: this one knows how
 * a construct is shaped and where it ends, while the block parser only decides
 * which construct owns a line.
 */


// ---------------------------------------------------------------------------
// Spoilers
// ---------------------------------------------------------------------------

/** Whitespace runs in a `class` attribute, split per spoiler element the parser meets. Hoisted for the same reason as the inline parser's patterns. */
private val CLASS_SPLIT = Regex("""\s+""")

internal fun isLegacySpoilerStart(trimmed: String): Boolean =
    trimmed.startsWith("~!") &&
        // `~!!~` is the editor's empty spoiler template (`~!|!~`), not a block.
        // Excluding every `~!!` prefix also rejected a Markdown image as the
        // spoiler body (`~!![image](url)!~`), which then rendered inline inside
        // a paragraph instead of as the whole-line spoiler chip.
        !trimmed.startsWith("~!!~") &&
        !trimmed.startsWith("~!~")

/**
 * Splits AniList's optional `{label}` prefix off a raw `~!…!~` spoiler body.
 *
 * Dantotsu's `RAW_SPOILER_REGEX` in `AniMarkdown.kt` accepts
 * `~!{label}body!~` and drops an unclosed or malformed brace run into the body;
 * this keeps the same shape but routes the label through
 * [sanitizeNovaSpoilerLabel] instead of HTML-escaping it into an attribute. The
 * parser, not the renderer, owns the syntax, so the Markdown block and inline
 * paths and the HTML text converter all read one definition.
 */
internal fun splitNovaRawSpoilerContent(content: String): Pair<String?, String> {
    if (!content.startsWith("{")) return null to content
    val close = content.indexOf('}')
    if (close <= 1) return null to content
    val label = sanitizeNovaSpoilerLabel(content.substring(1, close))
        ?: return null to content
    val body = content.substring(close + 1)
    if (body.isEmpty()) return null to content
    return label to body
}

/**
 * The raw spoiler markers that AniList's HTML can leave inside a text node.
 *
 * The site usually emits `<span class="markdown-spoiler">`, but some bios keep
 * the editor's literal `~!…!~` or `~!{label}…!~` in the converted HTML (the
 * same residue Dantotsu converts with `sanitizeBioAndConvertRawSpoilers`). The
 * converter recognises it there as well, with [splitNovaRawSpoilerContent]
 * deciding the optional label, so it does not have to send the whole document
 * back through Markdown just to hide one word.
 */
internal val NOVA_RAW_SPOILER_MARKERS =
    Regex("""~!(?:\{([^}\r\n<>]*)\})?([\s\S]+?)!~""")

internal fun readLegacySpoiler(
    lines: List<String>,
    start: Int,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int> {
    val first = lines[start].trim().removePrefix("~!")
    val sameLine = first.indexOf("!~")
    val content: String
    var suffix = ""
    val next: Int
    if (sameLine >= 0) {
        content = first.substring(0, sameLine)
        // Prose after the close on the same line is outside the lid.
        // Dropping it made `~!secret!~ and more` end at the spoiler.
        suffix = first.substring(sameLine + 2)
        next = start + 1
    } else {
        val body = mutableListOf(first)
        var i = start + 1
        var closed = false
        while (i < lines.size) {
            val at = lines[i].indexOf("!~")
            if (at >= 0) {
                body += lines[i].substring(0, at)
                suffix = lines[i].substring(at + 2)
                closed = true
                i++
                break
            }
            body += lines[i]
            i++
        }
        content = body.joinToString("\n")
        next = if (closed) i else lines.size
    }
    val (label, body) = splitNovaRawSpoilerContent(content.trim())
    val spoiler = NovaBlock.Spoiler(
        label = label,
        blocks = parseNovaBlocks(body.trim().lines(), align, depth + 1),
        align = align
    )
    return listOf(spoiler) + novaSuffixBlocks(suffix, align, depth + 1) to next
}

internal fun readHtmlSpoiler(
    lines: List<String>,
    start: Int,
    align: NovaAlign,
    depth: Int
): Pair<List<NovaBlock>, Int>? {
    val line = lines[start].trim()
    val open = matchNovaHtmlOpenTag(line, "div", "span") ?: return null
    val tag = open.name
    val attrs = open.attrs
    if (!isNovaSpoiler(attrs)) return null

    val rest = open.rest
    val inlineClose = findClosingTag(rest, tag, 0)

    // A one-line span inside a sentence is inline. A div is always a block,
    // even one line, because that is how the site's own editor writes it.
    if (tag == "span" && inlineClose != null) return null

    val label = novaSpoilerLabel(attrs)
    if (inlineClose != null) {
        val spoiler = NovaBlock.Spoiler(
            label = label,
            blocks = parseNovaBlocks(rest.substring(0, inlineClose.first).lines(), align, depth + 1),
            align = align
        )
        val suffix = rest.substring(inlineClose.last + 1)
        return listOf(spoiler) + novaSuffixBlocks(suffix, align, depth + 1) to start + 1
    }

    val (body, suffix, next) = collectUntilClosingTag(lines, start + 1, tag)
    val content = (listOf(rest).filter { it.isNotBlank() } + body.lines()).joinToString("\n")
    val spoiler = NovaBlock.Spoiler(
        label = label,
        blocks = parseNovaBlocks(content.trim().lines(), align, depth + 1),
        align = align
    )
    return listOf(spoiler) + novaSuffixBlocks(suffix, align, depth + 1) to next
}

internal fun isNovaSpoiler(attrs: String): Boolean {
    val classes = CLASS_ATTR.find(attrs)?.let { match ->
        match.groupValues[2].ifEmpty {
            match.groupValues[3].ifEmpty { match.groupValues[4] }
        }
    }.orEmpty()
    if (classes.split(CLASS_SPLIT).any {
            it.equals("markdown-spoiler", true) || it.equals("markdown_spoiler", true)
        }
    ) {
        return true
    }
    val rel = REL_ATTR.find(attrs)?.let { match ->
        match.groupValues[2].ifEmpty {
            match.groupValues[3].ifEmpty { match.groupValues[4] }
        }
    }
    return rel?.equals("spoiler", ignoreCase = true) == true
}

/**
 * A spoiler label is a hint, not prose.
 *
 * The characters that could close the tag it sits in or start markup of its own
 * are refused whole rather than escaped: a label with half a `<b>` in it is a
 * parsing bug waiting for the next renderer, while a spoiler without a label is
 * still a spoiler.
 */
internal fun novaSpoilerLabel(attrs: String): String? {
    val raw = LABEL_ATTR.find(attrs)?.let { match ->
        match.groupValues[2].ifEmpty { match.groupValues[3] }
    } ?: return null
    return sanitizeNovaSpoilerLabel(raw)
}

/** Shared by the raw-HTML attribute reader and the jsoup converter. */
internal fun sanitizeNovaSpoilerLabel(raw: String?): String? {
    val label = raw?.trim() ?: return null
    if (label.isEmpty() || label.length > 80) return null
    if (label.any { it == '<' || it == '>' || it == '{' || it == '}' || it == '"' || it == '\'' }) {
        return null
    }
    return label
}

// ---------------------------------------------------------------------------
// Lists and tables
// ---------------------------------------------------------------------------

internal fun readNovaList(
    lines: List<String>,
    start: Int,
    ordered: Boolean,
    baseIndent: Int,
    align: NovaAlign,
    depth: Int
): Pair<NovaBlock.BulletList, Int> {
    val items = mutableListOf<NovaListItem>()
    var i = start
    var listStart = 1
    var first = true

    while (i < lines.size) {
        val match = novaListItemMatch(lines[i], ordered) ?: break
        val indent = match.groupValues[1].length
        if (indent != baseIndent) break

        val number = if (ordered) match.groupValues[2].toIntOrNull() ?: 1 else 1
        val content = if (ordered) match.groupValues[3] else match.groupValues[2]
        if (first) {
            listStart = number
            first = false
        }

        val (item, next) = readNovaListItem(
            lines = lines,
            contentStart = i + 1,
            content = content,
            ordered = ordered,
            baseIndent = baseIndent,
            align = align,
            depth = depth
        )
        items += item
        i = next
    }

    return NovaBlock.BulletList(ordered, listStart, items, align) to i
}

private fun novaListItemMatch(line: String, ordered: Boolean): MatchResult? =
    if (ordered) ORDERED_ITEM.matchEntire(line) else BULLET_ITEM.matchEntire(line)

private fun readNovaListItem(
    lines: List<String>,
    contentStart: Int,
    content: String,
    ordered: Boolean,
    baseIndent: Int,
    align: NovaAlign,
    depth: Int
): Pair<NovaListItem, Int> {
    val (itemLines, next) = collectNovaListItemLines(
        lines = lines,
        contentStart = contentStart,
        content = content,
        ordered = ordered,
        baseIndent = baseIndent
    )
    val task = TASK_ITEM.matchEntire(itemLines.first().trim())
    val checked = task?.let { it.groupValues[1].equals("x", ignoreCase = true) }
    val textLines = if (task != null) {
        listOf(task.groupValues[2]) + itemLines.drop(1)
    } else {
        itemLines
    }
    return NovaListItem(
        blocks = parseNovaBlocks(textLines, align, depth + 1),
        checked = checked
    ) to next
}

private fun collectNovaListItemLines(
    lines: List<String>,
    contentStart: Int,
    content: String,
    ordered: Boolean,
    baseIndent: Int
): Pair<List<String>, Int> {
    val itemLines = mutableListOf(content)
    var j = contentStart
    while (j < lines.size) {
        val nextLine = lines[j]
        if (nextLine.isBlank()) {
            val after = lines.getOrNull(j + 1)
            if (after != null && leadingSpaces(after) > baseIndent) {
                itemLines += ""
                j++
                continue
            }
            // A blank line between two items of the same list does not split
            // the list in AniList's renderer.
            if (after != null && sameListMarker(after, ordered, baseIndent)) {
                j++
            }
            break
        }
        val nextIndent = leadingSpaces(nextLine)
        if (nextIndent <= baseIndent) break
        val strip = minOf(nextIndent, baseIndent + 2)
        itemLines += nextLine.drop(strip.coerceAtMost(nextLine.length))
        j++
    }
    return itemLines to j
}

private fun leadingSpaces(line: String): Int {
    var count = 0
    while (count < line.length && (line[count] == ' ' || line[count] == '\t')) count++
    return count
}

private fun sameListMarker(line: String, ordered: Boolean, indent: Int): Boolean {
    val match = (
        if (ordered) ORDERED_ITEM.matchEntire(line) else BULLET_ITEM.matchEntire(line)
    ) ?: return false
    return match.groupValues[1].length == indent
}

/**
 * A GFM table, which AniList reviews and some bios use.
 *
 * Split out and taking an inline parser so the parser and the regression test
 * agree about which lines are a table. The lower-bound check is not decorative:
 * an out-of-range index here is an `IndexOutOfBoundsException`, and this function
 * is called from the main-thread block walk.
 */
internal fun parseNovaTable(
    lines: List<String>,
    startIndex: Int,
    inline: (String) -> List<NovaInline>
): Pair<NovaBlock.Table, Int>? {
    if (startIndex < 0 || startIndex + 1 >= lines.size) return null
    val headerLine = lines[startIndex].trim()
    val separatorLine = lines[startIndex + 1].trim()
    if (!headerLine.contains('|') || !separatorLine.contains('|')) return null

    val separators = splitNovaTableRow(separatorLine)
    if (separators.isEmpty()) return null
    if (separators.any { !SEPARATOR_CELL.matches(it.trim()) }) return null

    val headers = splitNovaTableRow(headerLine)
    if (headers.all { it.isBlank() }) return null

    val alignments = separators.map { cell ->
        val trimmed = cell.trim()
        when {
            trimmed.startsWith(":") && trimmed.endsWith(":") -> NovaAlign.Center
            trimmed.endsWith(":") -> NovaAlign.End
            trimmed.startsWith(":") -> NovaAlign.Start
            else -> NovaAlign.Start
        }
    }

    val rows = mutableListOf<List<NovaTableCell>>()
    var i = startIndex + 2
    while (i < lines.size) {
        val rowLine = lines[i].trim()
        if (rowLine.isEmpty() || !rowLine.contains('|')) break
        val cells = splitNovaTableRow(rowLine)
        rows += headers.indices.map { index ->
            NovaTableCell(
                inlines = inline(cells.getOrElse(index) { "" }),
                align = alignments.getOrElse(index) { NovaAlign.Start }
            )
        }
        i++
    }

    val table = NovaBlock.Table(
        headers = headers.mapIndexed { index, cell ->
            NovaTableCell(
                inline(cell),
                alignments.getOrElse(index) { NovaAlign.Start }
            )
        },
        rows = rows
    )
    return table to i
}

/** One table row, respecting `\|` and dropping the outer pipes. */
internal fun splitNovaTableRow(line: String): List<String> {
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < line.length) {
        val char = line[i]
        when {
            char == '\\' && i + 1 < line.length && line[i + 1] == '|' -> {
                current.append('|')
                i += 2
            }

            char == '|' -> {
                cells += current.toString().trim()
                current.clear()
                i++
            }

            else -> {
                current.append(char)
                i++
            }
        }
    }
    cells += current.toString().trim()

    // A leading/trailing pipe produces an empty outer cell; it is a delimiter,
    // not an empty column.
    if (cells.isNotEmpty() && cells.first().isEmpty()) cells.removeAt(0)
    if (cells.isNotEmpty() && cells.last().isEmpty()) cells.removeAt(cells.lastIndex)
    return cells
}

// ---------------------------------------------------------------------------
// Whole-line images, videos and previews
// ---------------------------------------------------------------------------

internal fun standaloneNovaImage(trimmed: String): NovaBlock.Image? {
    MD_IMAGE_LINE.matchEntire(trimmed)?.let { match ->
        val url = novaMediaUrl(match.groupValues[2])
        if (!isNovaSafeMediaUrl(url)) return null
        return NovaBlock.Image(
            url = url,
            alt = match.groupValues[1].takeIf { it.isNotBlank() }
        )
    }
    ANILIST_IMAGE_LINE.matchEntire(trimmed)?.let { match ->
        val url = novaMediaUrl(match.groupValues[2])
        if (!isNovaSafeMediaUrl(url)) return null
        return NovaBlock.Image(
            url = url,
            width = normalizeNovaImageWidth(match.groupValues[1])
        )
    }
    if (isNovaHtmlImageLine(trimmed)) {
        val end = findNovaHtmlTagEnd(trimmed, 0)
        val attrs = trimmed.substring(4, end)
        htmlNovaImage(attrs)?.let { image ->
            return NovaBlock.Image(
                url = image.url,
                alt = image.alt,
                width = image.width,
                height = image.height
            )
        }
    }
    val linked = LINKED_LINE.matchEntire(trimmed)
    if (linked != null) {
        val inner = linked.groupValues[1].trim()
        val target = novaAbsoluteUrl(linked.groupValues[2])
            .takeIf(::isNovaSafeLinkUrl)
        val image = standaloneNovaImage(inner) ?: return null
        return if (target != null) image.copy(targetUrl = target) else image
    }
    PARENTHESISED_URL.matchEntire(trimmed)?.let { match ->
        val url = match.groupValues[1]
        if (IMAGE_EXTENSION.containsMatchIn(url)) {
            val absolute = novaMediaUrl(url)
            if (isNovaSafeMediaUrl(absolute)) return NovaBlock.Image(absolute)
        }
    }
    if (IMAGE_URL.matches(trimmed)) {
        val absolute = novaMediaUrl(trimmed)
        if (isNovaSafeMediaUrl(absolute)) return NovaBlock.Image(absolute)
    }
    // A bare base64 data URI is an image line too: AniList and a few editors emit
    // one without `![](...)`, and the renderer already decodes raster data URIs
    // (including APNG) for Coil. Safety is entirely `isNovaSafeMediaUrl`.
    if (trimmed.startsWith("data:image/", ignoreCase = true) &&
        isNovaSafeMediaUrl(trimmed)
    ) {
        return NovaBlock.Image(trimmed)
    }
    return null
}

internal fun htmlNovaImage(attrs: String): NovaInline.Image? {
    val src = novaHtmlAttribute(attrs, "src")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val url = novaMediaUrl(src)
    if (!isNovaSafeMediaUrl(url)) return null
    return NovaInline.Image(
        url = url,
        alt = novaHtmlAttribute(attrs, "alt")?.trim()?.takeIf { it.isNotEmpty() },
        width = novaImageAttributeLength(attrs, "width", STYLE_WIDTH, allowPercent = true),
        height = novaImageAttributeLength(attrs, "height", STYLE_HEIGHT, allowPercent = false)
    )
}

/**
 * The size an `width=`/`height=` attribute or an inline style asks for.
 *
 * A declared attribute that is unreadable (`width="auto"`, `width="50 %"`) is not
 * a size, so the style still gets a say. Taking the first *raw* value instead
 * threw the style away whenever the attribute was present but useless.
 */
private fun novaImageAttributeLength(
    attrs: String,
    attribute: String,
    stylePattern: Regex,
    allowPercent: Boolean
): String? =
    normalizeNovaImageLength(novaHtmlAttribute(attrs, attribute), allowPercent)
        ?: normalizeNovaImageLength(novaHtmlStyleLength(attrs, stylePattern), allowPercent)

/** A `width:`/`height:` value in the image's inline `style`, if it has one. */
private fun novaHtmlStyleLength(attrs: String, pattern: Regex): String? {
    val style = novaHtmlAttribute(attrs, "style") ?: return null
    return pattern.find(style)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * The size a `width` attribute asked for, in NovaMarkdown's spelling.
 *
 * `220`, `220px` and `50%` mean what they say; `auto` and anything unreadable
 * mean "the file's own size", which is the same as writing no width at all. A
 * zero or negative width is not a small image, it is an invisible one, so it
 * degrades to the default rather than to a blank line.
 */
internal fun normalizeNovaImageWidth(raw: String?): String? {
    return normalizeNovaImageLength(raw, allowPercent = true)
}

/**
 * The size an HTML `height` or `style="height:…"` asked for, in dp.
 *
 * A percentage height has no column to be a percentage of in this layout, so it
 * is refused rather than guessed at; the image keeps its own aspect ratio.
 */
internal fun normalizeNovaImageHeight(raw: String?): String? {
    return normalizeNovaImageLength(raw, allowPercent = false)
}

private fun normalizeNovaImageLength(raw: String?, allowPercent: Boolean): String? {
    val value = raw?.trim()?.lowercase(Locale.ROOT)
        ?.substringBefore('!') // `width: 50px !important`
        ?.trim()
        ?.removeSuffix("px")
        ?.takeIf { it.isNotEmpty() }
        ?: return null
    if (value == "auto") return null
    val percent = value.endsWith("%")
    if (percent && !allowPercent) return null
    val number = (if (percent) value.dropLast(1) else value).trim().toIntOrNull() ?: return null
    if (number <= 0) return null
    return if (percent) "$number%" else number.toString()
}

internal fun parseNovaVideo(trimmed: String): NovaBlock.Video? {
    YOUTUBE_MARK.matchEntire(trimmed)?.let { match ->
        val target = match.groupValues[1].trim()
        val url = youtubeUrl(target)?.takeIf(::isNovaSafeLinkUrl) ?: return null
        if (!isNovaYouTubeUrl(url)) return null
        return NovaBlock.Video(url, youtube = true)
    }
    WEBM_MARK.matchEntire(trimmed)?.let { match ->
        val url = novaMediaUrl(match.groupValues[1].trim())
        if (!isNovaSafeLinkUrl(url)) return null
        return NovaBlock.Video(url, youtube = false)
    }
    PARENTHESISED_URL.matchEntire(trimmed)?.let { match ->
        val url = novaMediaUrl(match.groupValues[1])
        if (isNovaVideoUrl(url)) {
            return NovaBlock.Video(url, youtube = isNovaYouTubeUrl(url))
        }
    }
    if (BARE_URL.matches(trimmed)) {
        val url = novaMediaUrl(trimmed)
        if (isNovaVideoUrl(url)) {
            return NovaBlock.Video(url, youtube = isNovaYouTubeUrl(url))
        }
    }
    return null
}

private fun isNovaVideoUrl(url: String): Boolean {
    if (!isNovaSafeLinkUrl(url)) return false
    return isNovaYouTubeUrl(url) || VIDEO_EXTENSION.containsMatchIn(url)
}

/**
 * The wrappers a YouTube address can put in front of its id, longest first.
 *
 * `watch?v=` before `v=` matters: the plain one is a substring of the other, and
 * matching it first would read the id as `atch?v=…`.
 */
private val NOVA_YOUTUBE_ID_WRAPPERS =
    listOf("watch?v=", "youtu.be/", "embed/", "shorts/", "live/", "v=")

/**
 * The video id inside a YouTube address, or null when the address is not one.
 *
 * The embed widget needs the id twice - once for the poster frame and once for the
 * caption - and the three forms AniList users paste (`watch?v=`, `youtu.be/`,
 * `embed/`) each carry it in a different place. Pulled out as a pure function so the
 * widget never parses a URL, and so the forms are pinned by a test instead of by a
 * thumbnail that silently fails to load.
 */
internal fun novaYouTubeId(url: String): String? {
    if (!isNovaYouTubeUrl(url)) return null
    val wrapper = NOVA_YOUTUBE_ID_WRAPPERS.firstOrNull { url.contains(it, ignoreCase = true) }
        ?: return null
    val start = url.indexOf(wrapper, ignoreCase = true) + wrapper.length
    val id = url.substring(start)
        .substringBefore('&')
        .substringBefore('?')
        .substringBefore('/')
        .trim()
    // Ids are `[A-Za-z0-9_-]{11}`; anything else is a timestamp, a playlist or a
    // truncated paste, and asking YouTube for its poster would 404 into a placeholder.
    return id.takeIf { candidate ->
        candidate.isNotEmpty() && candidate.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }
}

/**
 * A raw id from `youtube(id)` or an embed snippet.
 *
 * The constructor below pastes this into a watch URL, so it is checked before
 * that interpolation rather than after: the old code only stripped the scheme
 * from `youtube(https://…)` and accepted every other string verbatim.
 */
internal fun validNovaYouTubeId(raw: String): String? {
    val value = raw.trim()
    return value.takeIf { candidate ->
        candidate.isNotEmpty() &&
            candidate.length <= 64 &&
            candidate.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }
}

/**
 * The poster frame for a YouTube video, or null when there is no id to ask for.
 *
 * `hqdefault` rather than `maxresdefault`: the latter does not exist for every
 * upload, and a missing poster is a widget that looks broken. It is 4:3 with black
 * bars above and below a 16:9 picture, which the widget's `Crop` scale removes.
 */
internal fun novaYouTubeThumbnail(url: String): String? =
    novaYouTubeId(url)?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

/** `youtube.com` / `youtu.be`, for the caption under the poster. */
internal fun novaVideoHost(url: String): String =
    url.substringAfter("//", url)
        .substringBefore('/')
        .substringBefore('?')
        .removePrefix("www.")
        .ifBlank { url }

private fun youtubeUrl(value: String): String? = when {
    value.startsWith("http://", ignoreCase = true) ||
        value.startsWith("https://", ignoreCase = true) ||
        value.startsWith("//") -> novaAbsoluteUrl(value)
    else -> validNovaYouTubeId(value)?.let { "https://www.youtube.com/watch?v=$it" }
}

/** `(type, slug, id)` for an AniList entity address, or null. */
internal fun parseNovaEntityUrl(url: String): Triple<String, String, String>? {
    val match = ANILIST_ENTITY.matchEntire(url.trim()) ?: return null
    val type = match.groupValues[1].uppercase(Locale.ROOT)
    val id = match.groupValues[2]
    val slug = match.groupValues[3]
    return Triple(type, slug, id)
}

internal fun novaTitleFromSlug(slug: String, type: String, id: String): String {
    val prettyType = type.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
    val raw = slug.ifBlank {
        id.takeIf { candidate -> candidate.any { !it.isDigit() } } ?: "$prettyType #$id"
    }
    return raw.replace('-', ' ').replace('_', ' ')
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            word.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
            }
        }
}

// ---------------------------------------------------------------------------
// HTML attributes
// ---------------------------------------------------------------------------

/**
 * One attribute of an HTML tag, scanning rather than searching.
 *
 * A regex over the whole tag cannot tell an attribute name from the same word
 * inside another attribute's value: `<img src="…?width=100" width="220">` has
 * two `width=` in it, and only the second is the author's size. Values are
 * consumed as values here, so a query string can never answer for an attribute.
 */
internal fun novaHtmlAttribute(tag: String, name: String): String? {
    var i = 0
    while (i < tag.length) {
        i = skipNovaHtmlAttributeSpace(tag, i)
        if (i >= tag.length) break

        val (attribute, afterName) = readNovaHtmlAttributeName(tag, i)
        i = afterName
        i = skipNovaHtmlWhitespace(tag, i)
        if (i >= tag.length || tag[i] != '=') continue

        i++
        i = skipNovaHtmlWhitespace(tag, i)
        val (value, next) = readNovaHtmlAttributeValue(tag, i)
        i = next
        if (attribute.equals(name, ignoreCase = true)) return value
    }
    return null
}

private fun skipNovaHtmlAttributeSpace(tag: String, start: Int): Int {
    var i = start
    while (i < tag.length && (tag[i].isWhitespace() || tag[i] == '/')) i++
    return i
}

private fun skipNovaHtmlWhitespace(tag: String, start: Int): Int {
    var i = start
    while (i < tag.length && tag[i].isWhitespace()) i++
    return i
}

private fun readNovaHtmlAttributeName(tag: String, start: Int): Pair<String, Int> {
    var i = start
    while (i < tag.length && tag[i] != '=' && !tag[i].isWhitespace()) i++
    return tag.substring(start, i) to i
}

private fun readNovaHtmlAttributeValue(tag: String, start: Int): Pair<String, Int> {
    var i = start
    val value = if (i < tag.length && (tag[i] == '"' || tag[i] == '\'')) {
        val quote = tag[i]
        i++
        val valueStart = i
        while (i < tag.length && tag[i] != quote) i++
        tag.substring(valueStart, i).also { if (i < tag.length) i++ }
    } else {
        val valueStart = i
        while (i < tag.length && !tag[i].isWhitespace() && tag[i] != '>') i++
        tag.substring(valueStart, i)
    }
    return value to i
}

internal fun findClosingTag(source: String, tag: String, from: Int): IntRange? {
    var depth = 1
    var cursor = from
    while (cursor < source.length) {
        val lt = source.indexOf('<', cursor)
        if (lt < 0) return null
        val end = findNovaHtmlTagEnd(source, lt)
        if (end < 0) return null
        val raw = source.substring(lt + 1, end).trimStart()
        val closing = raw.startsWith("/")
        val name = (if (closing) raw.substring(1).trimStart() else raw)
            .takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (name.equals(tag, ignoreCase = true)) {
            if (closing) {
                depth--
            } else if (!raw.trimEnd().endsWith("/")) {
                depth++
            }
            if (depth == 0) return lt..end
        }
        cursor = end + 1
    }
    return null
}
