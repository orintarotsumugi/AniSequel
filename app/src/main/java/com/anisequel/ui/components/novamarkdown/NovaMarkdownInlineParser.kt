/*
 * A portion of this file is adapted from Dantotsu
 * (https://github.com/itsmechinmoy/Dantotsu) by itsmechinmoy
 * (https://github.com/itsmechinmoy) - an amazing app.
 *
 * Dantotsu is licensed under the Unabandon Public License (UPL), which
 * incorporates the GNU General Public License v3. See
 * https://github.com/itsmechinmoy/Dantotsu/blob/main/LICENSE.md and
 * THIRD_PARTY_NOTICES.md in this repository.
 *
 * Changes on 2026-12-20: `readNovaInlineSpoilerToken()` splits the optional
 * `{label}` prefix using `splitNovaRawSpoilerContent()` from
 * NovaMarkdownElements.kt, following Dantotsu's `RAW_SPOILER_REGEX` in
 * `AniMarkdown.kt`, and passes the sanitized label to NovaInline.Spoiler. The
 * rest of the inline scanner is AniSequel's own.
 */

package com.anisequel.ui.components.novamarkdown

import java.util.Locale

/**
 * The inline scanner: emphasis, links, images, mentions, HTML runs and inline
 * spoilers, left to right with an explicit depth cap.
 *
 * Every loop advances, which is the property that matters for a public bio - a
 * parse runs on the Compose main thread, so a non-advancing branch is an ANR.
 */


// ---------------------------------------------------------------------------
// Inline parser
// ---------------------------------------------------------------------------

/** Hoisted so it is not recompiled on every call in the hottest loop in the markdown renderer. */
private val TAG_NAME_PATTERN = Regex("""^([A-Za-z][A-Za-z0-9]*)\b(.*)$""", RegexOption.DOT_MATCHES_ALL)

internal fun parseNovaInlineLine(source: String): List<NovaInline> =
    mergeNovaText(parseNovaInlinesAt(normalizeNovaSource(source), 0, 0))

/**
 * Inline parsing for text the block parser already normalised.
 *
 * Normalising twice decodes entities twice: `&amp;lt;` becomes `&lt;` in the
 * block pass and then `<` here, which is decoded markup the author never
 * wrote. The block parser owns the one normalisation; everything it hands
 * down (headings, cells, list items, link labels) arrives decoded exactly
 * once, so it comes here instead.
 */
internal fun parseNovaInlinesNormalized(text: String): List<NovaInline> =
    mergeNovaText(parseNovaInlinesAt(text, 0, 0))

private fun parseNovaInlinesAt(
    text: String,
    depth: Int,
    spoilerDepth: Int
): List<NovaInline> {
    if (text.isEmpty()) return emptyList()
    // Past the cap the run is readable text. AniList bios nest links in bold in
    // spoilers, but nothing legitimate nests six deep, and a stack overflow on a
    // public bio is not a render.
    if (depth > MAX_INLINE_DEPTH) return listOf(NovaInline.Text(text))
    val tokens = mutableListOf<NovaInline>()
    val plain = StringBuilder()
    var i = 0

    fun flushPlain() {
        if (plain.isNotEmpty()) {
            tokens += NovaInline.Text(plain.toString())
            plain.clear()
        }
    }

    while (i < text.length) {
        val char = text[i]

        // Escaped markdown is literal text. This check has to beat every form
        // below, or `\*not italic\*` loses its backslashes and becomes italic.
        if (char == '\\' && i + 1 < text.length) {
            plain.append(text[i + 1])
            i += 2
            continue
        }

        val token = readNovaInlineToken(text, i, depth, spoilerDepth)
        if (token != null) {
            flushPlain()
            token.first?.let(tokens::add)
            i = token.second
            continue
        }

        plain.append(char)
        i++
    }

    flushPlain()
    return mergeNovaText(tokens)
}

private fun readNovaInlineToken(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int>? =
    readNovaMarkupToken(text, start, depth, spoilerDepth)
        ?: readNovaTextToken(text, start, depth, spoilerDepth)

private fun readNovaMarkupToken(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int>? {
    val char = text[start]
    if (char == '`') return readNovaCodeToken(text, start)
    if (char == '!' && start + 1 < text.length && text[start + 1] == '[') {
        return readNovaInlineImage(text, start)
    }
    if (char == '[') return readNovaInlineLink(text, start, depth, spoilerDepth)
    if (char == '<') return readNovaAngle(text, start, depth, spoilerDepth)
    if (char == '~' && start + 1 < text.length && text[start + 1] == '~') {
        return readNovaStrikeToken(text, start, depth, spoilerDepth)
    }
    if (char == '~' && start + 1 < text.length && text[start + 1] == '!' &&
        spoilerDepth < MAX_SPOILER_DEPTH
    ) {
        return readNovaInlineSpoilerToken(text, start, depth, spoilerDepth)
    }
    if (char == '|' && start + 1 < text.length && text[start + 1] == '|' &&
        spoilerDepth < MAX_SPOILER_DEPTH
    ) {
        return readNovaDiscordSpoilerToken(text, start, depth, spoilerDepth)
    }
    if (char == 'i' || char == 'I') return readNovaSizedImage(text, start)
    return null
}

private fun readNovaTextToken(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int>? {
    val char = text[start]
    if (char == '@' && (start == 0 || !text[start - 1].isLetterOrDigit())) {
        return readNovaMentionToken(text, start)
    }
    if (char == '*' || char == '_') {
        return readNovaEmphasis(text, start, depth, spoilerDepth)
    }
    if (startsNovaBareUrl(text, start)) {
        return readNovaBareUrl(text, start)
    }
    return null
}

private fun readNovaCodeToken(text: String, start: Int): Pair<NovaInline, Int>? {
    var ticks = 0
    while (start + ticks < text.length && text[start + ticks] == '`') ticks++
    val close = text.indexOf("`".repeat(ticks), start + ticks)
    if (close <= start + ticks) return null
    return NovaInline.Code(text.substring(start + ticks, close)) to close + ticks
}

private fun readNovaStrikeToken(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline, Int>? {
    val close = text.indexOf("~~", start + 2)
    if (close <= start + 2) return null
    return NovaInline.Strike(
        parseNovaInlinesAt(text.substring(start + 2, close), depth + 1, spoilerDepth)
    ) to close + 2
}

private fun readNovaInlineSpoilerToken(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline, Int>? {
    val close = text.indexOf("!~", start + 2)
    if (close <= start + 2) return null
    val (label, source) = splitNovaRawSpoilerContent(text.substring(start + 2, close))
    if (source.isEmpty()) return null
    val children = parseNovaInlinesAt(source, depth + 1, spoilerDepth + 1)
    return NovaInline.Spoiler(
        text = children.novaPlainText(),
        children = children,
        label = label
    ) to close + 2
}

/**
 * Discord's `||spoiler||`, the second way this app's readers write a lid.
 *
 * AniList spells it `~!…!~` and only its own editor inserts that; a person who
 * spends their day in Discord types the pipes, and the line then rendered as literal
 * `||` around the text it was meant to hide - which is worse than either outcome,
 * because the spoiler stays readable on a profile. It produces the same
 * [NovaInline.Spoiler] the AniList form does, so everything downstream (the tap to
 * reveal, the obscured run's width, the media-link lift refusing to reach inside)
 * already works.
 *
 * The closing pair must not be empty, and `|` on its own is untouched: a table row
 * never reaches this scanner (its cells are split first), and a single pipe in prose
 * stays the character the author typed.
 */
private fun readNovaDiscordSpoilerToken(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline, Int>? {
    val close = text.indexOf("||", start + 2)
    if (close <= start + 2) return null
    val source = text.substring(start + 2, close)
    if (source.isBlank()) return null
    val children = parseNovaInlinesAt(source, depth + 1, spoilerDepth + 1)
    return NovaInline.Spoiler(
        text = children.novaPlainText(),
        children = children
    ) to close + 2
}

private fun readNovaMentionToken(text: String, start: Int): Pair<NovaInline, Int>? {
    var end = start + 1
    while (end < text.length &&
        (text[end].isLetterOrDigit() || text[end] == '_' || text[end] == '-')
    ) {
        end++
    }
    if (end <= start + 1) return null
    return NovaInline.Mention(text.substring(start + 1, end)) to end
}

private fun startsNovaBareUrl(text: String, start: Int): Boolean {
    if (start > 0 && text[start - 1].isLetterOrDigit()) return false
    val char = text[start]
    return char == 'h' &&
        (text.startsWith("https://", start, true) || text.startsWith("http://", start, true)) ||
        char == 'a' && text.startsWith("anilist.co/", start, true) ||
        char == 'w' && text.startsWith("www.anilist.co/", start, true)
}

private fun mergeNovaText(tokens: List<NovaInline>): List<NovaInline> {
    if (tokens.size < 2) return tokens
    val merged = mutableListOf<NovaInline>()
    tokens.forEach { token ->
        val previous = merged.lastOrNull()
        if (token is NovaInline.Text && previous is NovaInline.Text) {
            merged[merged.lastIndex] = NovaInline.Text(previous.text + token.text)
        } else {
            merged += token
        }
    }
    return merged
}

private fun findClosingBracket(text: String, open: Int): Int {
    var depth = 1
    var i = open + 1
    while (i < text.length) {
        when (text[i]) {
            '\\' -> i += 2
            '[' -> {
                depth++
                i++
            }

            ']' -> {
                depth--
                if (depth == 0) return i
                i++
            }

            '`' -> {
                val end = text.indexOf('`', i + 1)
                i = if (end > 0) end + 1 else i + 1
            }

            else -> i++
        }
    }
    return -1
}

/**
 * AniList's sized image, inline: `img220(url)`, `img50%(url)`, plain `img(url)`.
 *
 * The whole-line form was already a block image, but the same spelling
 * mid-sentence fell through as literal text - "look at img220(…) here" printed
 * the markup. The scan is manual, not the line regex, because this runs per
 * `i` in the text: three letters, digits, an optional `%`, then `(` - anything
 * else is ordinary prose and costs one failed prefix check. The URL rules
 * mirror [ANILIST_IMAGE_LINE]: no whitespace, first `)` ends it.
 */
private fun readNovaSizedImage(text: String, start: Int): Pair<NovaInline, Int>? {
    // A word that merely contains "img" (`ximg220(url)`) is prose, not a
    // picture - the same boundary the mention reader keeps.
    if (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_')) return null
    if (!text.regionMatches(start, "img", 0, 3, ignoreCase = true)) return null
    val (size, afterOpen) = readNovaSizedImageSize(text, start + 3) ?: return null
    var i = skipNovaWhitespace(text, afterOpen)
    val urlStart = i
    while (i < text.length && !text[i].isWhitespace() && text[i] != ')') i++
    val url = novaMediaUrl(text.substring(urlStart, i).trim())
    if (url.isBlank() || !isNovaSafeMediaUrl(url)) return null
    i = skipNovaWhitespace(text, i)
    if (i >= text.length || text[i] != ')') return null
    return NovaInline.Image(url, width = normalizeNovaImageWidth(size)) to i + 1
}

private fun readNovaSizedImageSize(text: String, sizeStart: Int): Pair<String, Int>? {
    var i = sizeStart
    while (i < text.length && text[i].isDigit()) i++
    if (i < text.length && text[i] == '%') i++
    if (i >= text.length || text[i] != '(') return null
    return text.substring(sizeStart, i) to i + 1
}

private fun readNovaInlineImage(text: String, start: Int): Pair<NovaInline?, Int>? {
    val closeBracket = findClosingBracket(text, start + 1)
    if (closeBracket < 0 || closeBracket + 1 >= text.length || text[closeBracket + 1] != '(') {
        return null
    }
    val destination = readNovaDestination(text, closeBracket + 1) ?: return null
    val url = novaMediaUrl(destination.first)
    val alt = unescapeNovaAltText(text.substring(start + 2, closeBracket)).trim()
        .takeIf { it.isNotEmpty() }
    if (url.isBlank()) return null
    if (!isNovaSafeMediaUrl(url)) {
        return (alt?.let(NovaInline::Text) ?: NovaInline.Text("")) to destination.second
    }
    return NovaInline.Image(url, alt) to destination.second
}

/**
 * The escapes a bracket scan honours (`\]`, `\[`) are spelling, not
 * content: the alt text shows the character, not the backslash used to
 * smuggle it past the bracket matcher.
 */
private fun unescapeNovaAltText(raw: String): String {
    if (!raw.contains('\\')) return raw
    val out = StringBuilder(raw.length)
    var i = 0
    while (i < raw.length) {
        if (raw[i] == '\\' && i + 1 < raw.length) {
            out.append(raw[i + 1])
            i += 2
        } else {
            out.append(raw[i])
            i++
        }
    }
    return out.toString()
}

/** Keeps an unsafe scheme's label readable without making it tappable. */
private fun unwrapUnsafeNovaLink(children: List<NovaInline>): NovaInline? = when (children.size) {
    0 -> null
    1 -> children.single()
    else -> NovaInline.Accent(children)
}

private fun readNovaInlineLink(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int>? {
    val closeBracket = findClosingBracket(text, start)
    if (closeBracket < 0 || closeBracket + 1 >= text.length || text[closeBracket + 1] != '(') {
        return null
    }
    val destination = readNovaDestination(text, closeBracket + 1) ?: return null
    val url = novaAbsoluteUrl(destination.first.trim())
    if (url.isBlank()) return null

    val labelSource = text.substring(start + 1, closeBracket)
    val children = parseNovaInlinesAt(labelSource, depth + 1, spoilerDepth)
    if (!isNovaSafeLinkUrl(url)) {
        return unwrapUnsafeNovaLink(children) to destination.second
    }
    val labelHasImage = children.containsNovaImage()

    val entity = parseNovaEntityUrl(url)
    if (entity != null && !labelHasImage) {
        val label = children.novaPlainText().trim()
            .ifEmpty { novaTitleFromSlug(entity.second, entity.first, entity.third) }
        return NovaInline.MediaLink(
            label,
            novaEntityAbsoluteUrl(url),
            entity.first,
            entity.third
        ) to destination.second
    }

    return NovaInline.Link(
        url = if (entity != null) novaEntityAbsoluteUrl(url) else url,
        children = children.ifEmpty { listOf(NovaInline.Text(url)) }
    ) to destination.second
}

/**
 * The destination of a `](…)`, including a title and parentheses in the URL.
 *
 * AniList URLs are ordinary, but Wikipedia-style destinations are not: `(foo)`
 * in a path is legal and a naive `indexOf(')')` truncates the link at the first
 * one. Balanced parentheses are tracked here, and `<…>` is accepted for a URL
 * that really does contain a space.
 */
private fun readNovaDestination(text: String, openParen: Int): Pair<String, Int>? {
    var i = skipNovaWhitespace(text, openParen + 1)
    if (i >= text.length) return null

    val (url, afterUrl) = if (text[i] == '<') {
        readNovaAngleDestination(text, i) ?: return null
    } else {
        readNovaBareDestination(text, i)
    }
    i = skipNovaWhitespace(text, afterUrl)
    i = skipNovaDestinationTitle(text, i) ?: return null
    i = skipNovaWhitespace(text, i)

    if (i >= text.length || text[i] != ')') return null
    return url.trim() to i + 1
}

private fun skipNovaWhitespace(text: String, start: Int): Int {
    var i = start
    while (i < text.length && text[i].isWhitespace()) i++
    return i
}

private fun readNovaAngleDestination(text: String, start: Int): Pair<String, Int>? {
    var i = start + 1
    val url = StringBuilder()
    while (i < text.length && text[i] != '>') {
        if (text[i] == '\\' && i + 1 < text.length) {
            url.append(text[i + 1])
            i += 2
        } else {
            url.append(text[i])
            i++
        }
    }
    if (i >= text.length) return null
    return url.toString() to i + 1
}

private fun readNovaBareDestination(text: String, start: Int): Pair<String, Int> {
    var i = start
    var depth = 0
    val url = StringBuilder()
    while (i < text.length) {
        val char = text[i]
        when {
            char == '\\' -> {
                if (i + 1 < text.length) {
                    url.append(text[i + 1])
                    i += 2
                } else {
                    i++
                }
            }

            char == '(' -> {
                depth++
                url.append(char)
                i++
            }

            char == ')' -> {
                if (depth == 0) break
                depth--
                url.append(char)
                i++
            }

            char.isWhitespace() && depth == 0 -> break
            else -> {
                url.append(char)
                i++
            }
        }
    }
    return url.toString() to i
}

/** Consumes an optional `"title"`, `'title'` or `(title)` and returns its end. */
private fun skipNovaDestinationTitle(text: String, start: Int): Int? {
    var i = start
    if (i >= text.length || (text[i] != '"' && text[i] != '\'' && text[i] != '(')) return i
    val quote = if (text[i] == '(') ')' else text[i]
    i++
    while (i < text.length && text[i] != quote) {
        if (text[i] == '\\' && i + 1 < text.length) i++
        i++
    }
    if (i >= text.length) return null
    return i + 1
}

private fun readNovaAngle(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int>? {
    if (text.startsWith("<!--", start)) {
        val end = text.indexOf("-->", start + 4)
        val next = if (end >= 0) end + 3 else text.length
        return null to next
    }
    val close = findNovaHtmlTagEnd(text, start)
    if (close < 0) return null
    val raw = text.substring(start + 1, close)

    val autoLink = readNovaAngleAutolink(raw)
    if (autoLink != null) return autoLink to close + 1
    if (raw.startsWith("/")) return null to close + 1

    // No tag name means this was never markup: `<3`, or the `<` of a
    // comparison (`1 < 2 and 3 > 2`). Consuming up to `>` ate the prose
    // between them, so the `<` is literal text and the scan moves one
    // character instead.
    val nameMatch = TAG_NAME_PATTERN.matchEntire(raw) ?: return null
    val name = nameMatch.groupValues[1].lowercase(Locale.ROOT)
    val attrs = nameMatch.groupValues[2]

    return when (name) {
        "br" -> NovaInline.Text("\n") to close + 1
        "img" -> readNovaAngleImage(text, start, close, raw)
        // `<escape>…</escape>` is AniList's literal wrapper: the text inside is
        // shown as written, so a URL in it is not turned into a card and any
        // markup in it is not interpreted.
        "escape" -> readNovaAngleEscape(text, close)
        // An opening anchor with no closing tag is malformed, not visible prose.
        // Consuming the tag keeps the raw `<a href=…>` out of the bio; the block
        // walk above usually keeps the matching close in the same paragraph.
        "a" -> readNovaAngleAnchor(text, close, attrs, depth, spoilerDepth)
            ?: (null to close + 1)
        "span", "div" -> readNovaAngleSpoiler(
            text,
            close,
            name,
            attrs,
            depth,
            spoilerDepth
        )
        "b", "strong", "i", "em", "u", "s", "del", "strike", "code" ->
            readNovaAngleFormatting(text, close, name, depth, spoilerDepth)
        else -> null to close + 1
    }
}

private fun readNovaAngleAutolink(raw: String): NovaInline? {
    val autoLink = raw.trim()
    val isHttp = autoLink.startsWith("http://", true) ||
        autoLink.startsWith("https://", true)
    val isBare = autoLink.startsWith("anilist.co/", true) ||
        autoLink.startsWith("www.anilist.co/", true)
    if (!isHttp && !isBare) return null

    val url = if (isHttp) novaAbsoluteUrl(autoLink) else "https://$autoLink"
    if (!isNovaSafeLinkUrl(url)) return null
    val entity = parseNovaEntityUrl(url)
    return if (entity != null) {
        NovaInline.MediaLink(
            label = novaTitleFromSlug(entity.second, entity.first, entity.third),
            url = url,
            type = entity.first,
            id = entity.third
        )
    } else {
        NovaInline.Link(url, listOf(NovaInline.Text(autoLink)))
    }
}

private fun readNovaAngleImage(
    text: String,
    start: Int,
    close: Int,
    raw: String
): Pair<NovaInline, Int> {
    val image = htmlNovaImage(raw)
    return (image ?: NovaInline.Text(text.substring(start, close + 1))) to close + 1
}

private fun readNovaAngleEscape(text: String, close: Int): Pair<NovaInline?, Int> {
    // Search for the whole closing tag. `indexOf("</escape")` also matches
    // `</escaped>`, and a later `>` may belong to an unrelated tag; either can
    // truncate the literal run.
    //
    // Unclosed, the rest of the run is literal too - the block reader
    // already treats end-of-document as the close, and inline doing
    // otherwise formatted everything after a stray `<escape>` opener.
    val end = ESCAPE_CLOSE.find(text, close + 1)
        ?: return NovaInline.Text(text.substring(close + 1)) to text.length
    return NovaInline.Text(text.substring(close + 1, end.range.first)) to end.range.last + 1
}

private fun readNovaAngleAnchor(
    text: String,
    close: Int,
    attrs: String,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int>? {
    val end = findClosingTag(text, "a", close + 1) ?: return null
    val children = parseNovaInlinesAt(
        text.substring(close + 1, end.first),
        depth + 1,
        spoilerDepth
    )
    // Root-relative hrefs (`/anime/1`, `/user/Name`) resolve against
    // AniList, as on the site; left bare they matched no entity and
    // opened nothing.
    val href = novaHtmlAttribute(attrs, "href")?.trim()?.let(::novaAbsoluteUrl)
    val token: NovaInline? = if (href.isNullOrBlank()) {
        // `<a>text</a>` with no href is AniList's coloured text, not a link.
        // Drawing it as a link would make tapping it do nothing.
        NovaInline.Accent(children)
    } else if (!isNovaSafeLinkUrl(href)) {
        unwrapUnsafeNovaLink(children)
    } else {
        val entity = parseNovaEntityUrl(href)
        // An anchor whose payload includes a picture stays a link: turning it
        // into a card would flatten the children to text and drop the image.
        val hasImage = children.containsNovaImage()
        if (entity != null && !hasImage) {
            val label = children.novaPlainText().trim()
                .takeIf { it.isNotEmpty() }
                ?: novaTitleFromSlug(entity.second, entity.first, entity.third)
            NovaInline.MediaLink(
                label = label,
                url = novaEntityAbsoluteUrl(href),
                type = entity.first,
                id = entity.third
            )
        } else {
            NovaInline.Link(
                url = if (entity != null) novaEntityAbsoluteUrl(href) else href,
                children = children.ifEmpty { listOf(NovaInline.Text(href)) }
            )
        }
    }
    return token to end.last + 1
}

private fun readNovaAngleSpoiler(
    text: String,
    close: Int,
    name: String,
    attrs: String,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int> {
    if (!isNovaSpoiler(attrs) || spoilerDepth >= MAX_SPOILER_DEPTH) {
        return null to close + 1
    }
    val end = findClosingTag(text, name, close + 1) ?: return null to close + 1
    val children = parseNovaInlinesAt(
        text.substring(close + 1, end.first),
        depth + 1,
        spoilerDepth + 1
    )
    return NovaInline.Spoiler(
        text = children.novaPlainText(),
        children = children,
        label = novaSpoilerLabel(attrs)
    ) to end.last + 1
}

private fun readNovaAngleFormatting(
    text: String,
    close: Int,
    name: String,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline?, Int> {
    val end = findClosingTag(text, name, close + 1) ?: return null to close + 1
    val children = parseNovaInlinesAt(
        text.substring(close + 1, end.first),
        depth + 1,
        spoilerDepth
    )
    val token: NovaInline = when (name) {
        "b", "strong" -> NovaInline.Bold(children)
        "i", "em" -> NovaInline.Italic(children)
        "u" -> NovaInline.Underline(children)
        else -> if (name == "code") NovaInline.Mono(children) else NovaInline.Strike(children)
    }
    return token to end.last + 1
}

private fun readNovaEmphasis(
    text: String,
    start: Int,
    depth: Int,
    spoilerDepth: Int
): Pair<NovaInline, Int>? {
    val marker = text[start]
    var run = 1
    while (start + run < text.length && text[start + run] == marker) run++

    val size = when {
        run >= 3 -> 3
        run == 2 -> 2
        else -> 1
    }

    // `_` inside a word is a literal underscore, not emphasis. `snake_case` is
    // the shape this protects, and it is common in usernames and titles.
    if (marker == '_' && start > 0 && text[start - 1].isLetterOrDigit()) return null
    if (start + size >= text.length) return null

    val closeAt = findNovaEmphasisClose(text, start, marker, size) ?: return null
    val content = text.substring(start + size, closeAt)
    if (content.isEmpty()) return null

    val children = parseNovaInlinesAt(content, depth + 1, spoilerDepth)
    val token = when (size) {
        1 -> NovaInline.Italic(children)
        2 -> NovaInline.Bold(children)
        else -> NovaInline.BoldItalic(children)
    }
    return token to closeAt + size
}

private fun findNovaEmphasisClose(
    text: String,
    start: Int,
    marker: Char,
    size: Int
): Int? {
    var search = start + size
    while (search < text.length) {
        val close = text.indexOf(marker, search)
        if (close < 0 || close == start + size) return null

        if (close > 0 && text[close - 1] == '\\') {
            search = close + 1
            continue
        }
        if (marker == '_' && close + 1 < text.length && text[close + 1].isLetterOrDigit()) {
            search = close + 1
            continue
        }

        var closeRun = 1
        while (close + closeRun < text.length && text[close + closeRun] == marker) closeRun++

        // A single delimiter closes at the *end* of an odd run, so the two
        // remaining stars of `***` can close a nested bold run. A run of two
        // does not close italic at all: it opens bold instead.
        val valid = if (size == 1) closeRun % 2 == 1 else closeRun >= size
        if (!valid) {
            search = close + closeRun
            continue
        }

        val closeAt = if (size == 1) close + closeRun - 1 else close
        if (closeAt <= start + size) return null
        return closeAt
    }
    return null
}

private fun readNovaBareUrl(text: String, start: Int): Pair<NovaInline, Int>? {
    val end = readNovaBareUrlEnd(text, start)
    val (url, trailing) = trimNovaBareUrl(text, start, end)
    if (url.isEmpty()) return null

    val absolute = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
        url
    } else {
        "https://$url"
    }
    if (!isNovaSafeLinkUrl(absolute)) return null
    val entity = parseNovaEntityUrl(absolute)
    val token: NovaInline = when {
        entity != null -> NovaInline.MediaLink(
            label = novaTitleFromSlug(entity.second, entity.first, entity.third),
            url = absolute,
            type = entity.first,
            id = entity.third
        )

        IMAGE_EXTENSION.containsMatchIn(absolute) -> NovaInline.Image(novaMediaUrl(absolute))
        else -> NovaInline.Link(absolute, listOf(NovaInline.Text(url)))
    }
    return token to end - trailing
}

private fun readNovaBareUrlEnd(text: String, start: Int): Int {
    var i = start
    var depth = 0
    while (i < text.length) {
        val char = text[i]
        if (char.isWhitespace() || char == '<' || char == '>' || char == '"') break
        if (char == '(') depth++
        if (char == ')') {
            if (depth == 0) break
            depth--
        }
        i++
    }
    return i
}

private fun trimNovaBareUrl(text: String, start: Int, end: Int): Pair<String, Int> {
    var url = text.substring(start, end)
    var trailing = 0
    // A closing single quote is prose punctuation around the address, not
    // part of it (`'check https://x/y'`); a URL genuinely ending in one is
    // rarer than the quoted kind by orders of magnitude.
    while (url.isNotEmpty() && url.last() in ".,;:!?'") {
        url = url.dropLast(1)
        trailing++
    }
    return url to trailing
}
