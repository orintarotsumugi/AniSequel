package com.anisequel.ui.components.novamarkdown

import java.util.Locale

/**
 * Every pattern NovaMarkdown parses, kept in one place.
 *
 * The block parser, the inline scanner and the media readers all have to agree
 * about what a table separator, a spoiler class or an image extension is. One
 * declaration per shape is what stops two of them drifting apart.
 */

// ---------------------------------------------------------------------------
// Block patterns
// ---------------------------------------------------------------------------

internal val ATX_HEADING = Regex("""^ {0,3}(#{1,6})[ \t]+(.+?)[ \t]*#*[ \t]*$""")
internal val SETEXT_H1 = Regex("""^ {0,3}=+[ \t]*$""")
internal val SETEXT_H2 = Regex("""^ {0,3}-{2,}[ \t]*$""")
/**
 * Whether [trimmed] is a horizontal rule: three or more of one marker
 * (`*`, `-` or `_`), spaces and tabs allowed between and around.
 *
 * Hand-scanned, not a regex. The pattern this replaced -
 * `(?:\*[ \t]*){3,}` and its siblings - recursed once per marker in
 * Java's matcher (a loop group matches by recursion), so a divider of a
 * few thousand asterisks, exactly the decoration bios are spammed with,
 * overflowed the stack and took the profile screen with it. One pass,
 * constant stack, same language: `***`, `* * *`, `---`, `___`.
 */
internal fun isNovaHorizontalRule(trimmed: String): Boolean {
    if (trimmed.length < 3) return false
    var marker = '\u0000'
    var count = 0
    for (char in trimmed) {
        if (char == ' ' || char == '\t') continue
        if (char != '*' && char != '-' && char != '_') return false
        if (marker == '\u0000') {
            marker = char
        } else if (char != marker) {
            return false
        }
        count++
    }
    return count >= 3
}
internal val FENCE = Regex("""^ {0,3}(`{3,})(.*)$""")
internal val BULLET_ITEM = Regex("""^(\s*)[-*+][ \t]+(.*)$""")

/**
 * Discord's subtext: `-# written small`. Checked before [BULLET_ITEM], which cannot
 * match it anyway (`-#` has no separating space) - the order is recorded because the
 * two look alike and the next person adding a `-` form has to know which wins.
 */
internal val SUBTEXT_ITEM = Regex("""^ {0,3}-#[ \t]+(.+)$""")

/**
 * Discord's quote-the-rest form: `>>> ` opens a blockquote that runs to the end of
 * the message, newlines and blank lines included.
 */
internal val MULTILINE_QUOTE = Regex("""^ {0,3}>>>(?:[ \t]+(.*))?$""")
internal val ORDERED_ITEM = Regex("""^(\s*)(\d{1,9})[.)][ \t]+(.*)$""")
internal val TASK_ITEM = Regex("""^\[([ xX])\][ \t]+(.*)$""")
/**
 * One delimiter cell (`---`, `:--`, `-:`). At least one hyphen: requiring
 * three, as this used to, read `|-|` tables - a shape authors write by
 * hand - as a paragraph of pipes.
 */
internal val SEPARATOR_CELL = Regex(""":?-+:?""")

internal const val TILDE_CENTER = "~~~"

/**
 * Whether a trimmed line opens a `~~~` centre span.
 *
 * AniList's editor writes the span as `~~~` on its own line, but real bios
 * often start the content on the opener line (`~~~<u>hi</u>`) or put the
 * closing `~~~` at the end of a content line (`img(url)~~~`). Both are one
 * pair of markers around markdown, so both must open and close the centre.
 * Four leading tildes are left alone: the old single-line pattern required
 * `(?!~)` after the opener, and `~~~~` is not a centre marker.
 */
internal fun isNovaTildeCenterOpen(trimmed: String): Boolean =
    trimmed.startsWith(TILDE_CENTER) &&
        (trimmed.length == TILDE_CENTER.length || trimmed[TILDE_CENTER.length] != '~')
internal val ALIGN_ATTR = Regex("""\balign\s*=\s*["']?(left|center|right|justify|start|end)""", RegexOption.IGNORE_CASE)
internal val STYLE_ALIGN = Regex("""\btext-align\s*:\s*(left|center|right|justify|start|end)""", RegexOption.IGNORE_CASE)
/** `<align center>` writes its alignment as a bare token, not `align="center"`. */
internal val BARE_ALIGN_ATTR = Regex("""(?:^|\s)(left|center|right|justify|start|end)(?=\s|=|$)""", RegexOption.IGNORE_CASE)

/** Tags that open and close a link, counted by the block walk. */
internal val ANCHOR_OPEN_TAG = Regex("""<a\b[^>]*>""", RegexOption.IGNORE_CASE)
internal val ANCHOR_CLOSE_TAG = Regex("""</a\s*>""", RegexOption.IGNORE_CASE)

/**
 * AniList's literal-text wrapper. Everything between the tags is prose, even when
 * a line of it looks like a heading, an image or an entity card.
 */
internal val ESCAPE_CLOSE = Regex("""</escape\s*>""", RegexOption.IGNORE_CASE)

/** `width: 220px` or `height: 60px` inside an inline style. */
internal val STYLE_WIDTH = Regex("""(?:^|;)\s*width\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
internal val STYLE_HEIGHT = Regex("""(?:^|;)\s*height\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)

internal val CLASS_ATTR = Regex("""\bclass\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
internal val REL_ATTR = Regex("""\brel\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
internal val LABEL_ATTR = Regex("""\bdata-label\s*=\s*("([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)

/**
 * The closing `>` of a tag that starts at [openBracket], respecting quotes.
 *
 * `indexOf('>')` is not enough for the raw HTML AniList bios contain: an
 * attribute value may be single-quoted and span lines or contain `>` itself
 * (`alt='a > b'`). Cutting at the first `>` split the tag, left `src` outside
 * it, and the leftover markup was drawn as literal text.
 */
internal fun findNovaHtmlTagEnd(text: String, openBracket: Int = 0): Int {
    var quote: Char? = null
    var i = openBracket + 1
    while (i < text.length) {
        val char = text[i]
        if (quote != null) {
            if (char == quote) quote = null
        } else {
            when (char) {
                '\'', '"' -> quote = char
                '>' -> return i
            }
        }
        i++
    }
    return -1
}

/** Whether a trimmed line is one complete `<img ...>` element and nothing else. */
internal fun isNovaHtmlImageLine(trimmed: String): Boolean {
    if (!trimmed.startsWith("<img", ignoreCase = true)) return false
    val nameEnd = 4
    if (nameEnd < trimmed.length) {
        val next = trimmed[nameEnd]
        if (!next.isWhitespace() && next != '/' && next != '>') return false
    }
    val end = findNovaHtmlTagEnd(trimmed, 0)
    if (end <= 0 || end >= trimmed.length) return false
    val trailing = trimmed.substring(end + 1).trim()
    return trailing.isEmpty() || trailing == "/"
}

/** One opening HTML tag, with its attributes and the text after `>`. */
internal data class NovaHtmlOpenTag(
    val name: String,
    val attrs: String,
    val rest: String
)

/**
 * Matches an opening tag whose name is one of [names], respecting quoted `>`.
 *
 * The old `^<tag\b[^>]*>` regexes cut a tag at a `>` inside a quoted attribute,
 * so `<div class="markdown-spoiler" data-label="a > b">` lost its label and
 * `<pre title="a > b">` was not recognised as a pre block at all.
 */
internal fun matchNovaHtmlOpenTag(line: String, vararg names: String): NovaHtmlOpenTag? {
    val trimmed = line.trimStart()
    if (!trimmed.startsWith("<")) return null
    val end = findNovaHtmlTagEnd(trimmed, 0)
    if (end < 0) return null
    val raw = trimmed.substring(1, end)
    val name = raw.takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
    if (name.isEmpty() || names.none { it.equals(name, ignoreCase = true) }) return null
    return NovaHtmlOpenTag(
        name = name.lowercase(Locale.ROOT),
        attrs = raw.substring(name.length),
        rest = trimmed.substring(end + 1)
    )
}

/** Removes HTML tags from [source] without cutting at a `>` inside a quote. */
internal fun stripNovaHtmlTags(source: String): String {
    if (!source.contains('<')) return source
    val out = StringBuilder(source.length)
    var cursor = 0
    while (cursor < source.length) {
        val lt = source.indexOf('<', cursor)
        if (lt < 0) {
            out.append(source, cursor, source.length)
            break
        }
        val end = findNovaHtmlTagEnd(source, lt)
        if (end < 0) {
            out.append(source, cursor, source.length)
            break
        }
        out.append(source, cursor, lt)
        cursor = end + 1
    }
    return out.toString()
}
internal val HTML_HR = Regex("""^<hr\b[^>]*>\s*$""", RegexOption.IGNORE_CASE)

internal val MD_IMAGE_LINE =
    Regex("""^!\[([^\]]*)]\(\s*((?:https?:)?//[^\s)]+|data:image/[^\s)]+)(?:\s+["'][^"']*["'])?\s*\)$""")
internal val ANILIST_IMAGE_LINE =
    Regex("""^img(\d*%?)\(\s*((?:https?:)?//[^\s)]+|data:image/[^\s)]+)\s*\)$""", RegexOption.IGNORE_CASE)
internal val LINKED_LINE = Regex("""^\[\s*(.+?)\s*]\(\s*((?:https?:)?//[^\s)]+)\s*\)$""")
internal val PARENTHESISED_URL = Regex("""^\(\s*((?:https?:)?//[^\s)]+)\s*\)$""")
internal val IMAGE_URL = Regex(
    """^(?:(?:https?:)?//)\S+\.(?:gif|apng|png|jpe?g|webp|bmp|avif|svg)(?:[?#]\S*)?$""",
    RegexOption.IGNORE_CASE,
)
internal val IMAGE_EXTENSION = Regex("""\.(?:gif|apng|png|jpe?g|webp|bmp|avif|svg)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)

internal val YOUTUBE_MARK = Regex("""^youtube\(\s*([^)]+?)\s*\)$""", RegexOption.IGNORE_CASE)
internal val WEBM_MARK = Regex("""^webm\(\s*([^)]+?)\s*\)$""", RegexOption.IGNORE_CASE)
internal val BARE_URL = Regex("""^(?:(?:https?:)?//)\S+$""")
internal val VIDEO_EXTENSION =
    Regex("""\.(?:mp4|webm|ogv|mov|m4v|mp3|ogg|oga|wav)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)

internal val ANILIST_ENTITY = Regex(
    """^(?:(?:https?:)?//)?(?:www\.)?anilist\.co/(anime|manga|character|staff|studio)/""" +
        """([A-Za-z0-9_-]+)(?:/([^/?#\s]+))?/?(?:[?#]\S*)?$""",
    RegexOption.IGNORE_CASE,
)


// ---------------------------------------------------------------------------
// URL safety
// ---------------------------------------------------------------------------

/**
 * The one URL-scheme gate for both input paths.
 *
 * Raw Markdown and published HTML both reach this renderer from public bios, and
 * a scheme check that exists on only one of them is not a check: the Markdown
 * path used to accept `javascript:` in links, images and video shorthands while
 * the HTML path rejected it. Links and media are both restricted to HTTP(S);
 * [isNovaSafeMediaUrl] additionally accepts a raster `data:image/...;base64,`
 * URI so inline images emitted by an editor still draw, while refusing SVG data
 * URIs and arbitrary `data:` payloads.
 */
private val NOVA_DATA_IMAGE_SUBTYPES = setOf("png", "apng", "jpeg", "jpg", "gif", "webp", "bmp", "avif")

internal fun isNovaSafeLinkUrl(url: String): Boolean {
    val trimmed = url.trim()
    if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
    if (!trimmed.startsWith("https://", ignoreCase = true) &&
        !trimmed.startsWith("http://", ignoreCase = true)
    ) {
        return false
    }
    return novaUrlHost(trimmed) != null
}

internal fun isNovaSafeMediaUrl(url: String): Boolean {
    if (isNovaSafeLinkUrl(url)) return true
    val trimmed = url.trim()
    val comma = trimmed.indexOf(',')
    if (comma <= 0 || comma == trimmed.lastIndex) return false
    val header = trimmed.substring(0, comma).lowercase(Locale.ROOT)
    if (!header.startsWith("data:image/")) return false
    val parameters = header.substring("data:image/".length).split(';')
    if (parameters.isEmpty() || !parameters.drop(1).any { it == "base64" }) return false
    val subtype = parameters.first().substringBefore('+')
    if (subtype !in NOVA_DATA_IMAGE_SUBTYPES) return false
    return trimmed.substring(comma + 1).let { payload ->
        payload.isNotEmpty() &&
            payload.length <= MAX_NOVA_DATA_URI_CHARS &&
            payload.none { it.isWhitespace() || it.isISOControl() } &&
            payload.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }
    }
}

/** Upper bound on a base64 data-URI payload, so a bio cannot decode unbounded bytes. */
private const val MAX_NOVA_DATA_URI_CHARS = 2 * 1024 * 1024

/**
 * Decodes a raster `data:image/...;base64,` URI into the bytes it carries.
 *
 * Coil 2.7 has no data-URI fetcher, so a base64 GIF in a bio reached Coil as a
 * string and failed with "Unable to create a fetcher for data:...". Decoding
 * here hands Coil the same bytes a network response would, which keeps the
 * platform ImageDecoder (and GIF animation) in the path.
 */
internal fun novaDataUriBytes(url: String): ByteArray? {
    val trimmed = url.trim()
    if (!isNovaSafeMediaUrl(trimmed)) return null
    val comma = trimmed.indexOf(',')
    if (comma <= 0 || comma == trimmed.lastIndex) return null
    val header = trimmed.substring(0, comma).lowercase(Locale.ROOT)
    if (header.split(';').drop(1).none { it == "base64" }) return null
    val payload = trimmed.substring(comma + 1)
    if (payload.isEmpty() || payload.length > MAX_NOVA_DATA_URI_CHARS) return null
    return runCatching { java.util.Base64.getDecoder().decode(payload) }.getOrNull()
}

/** The host of an HTTP(S) (or protocol-relative) address, lower-cased, or null. */
internal fun novaUrlHost(url: String): String? {
    val trimmed = url.trim()
    val rest = when {
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
        trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
        trimmed.startsWith("//") -> trimmed.substring(2)
        else -> return null
    }
    val authority = rest.substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
    if (authority.isEmpty() || authority.contains('@') || authority.contains('\\')) return null
    val host = authority.substringBefore(':').lowercase(Locale.ROOT).trimEnd('.')
    return host.takeIf { it.isNotEmpty() && !it.startsWith('.') }
}

internal fun isNovaYouTubeUrl(url: String): Boolean {
    if (!isNovaSafeLinkUrl(url)) return false
    val host = novaUrlHost(url) ?: return false
    return host == "youtu.be" || host.endsWith(".youtu.be") ||
        host == "youtube.com" || host.endsWith(".youtube.com") ||
        host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
}
