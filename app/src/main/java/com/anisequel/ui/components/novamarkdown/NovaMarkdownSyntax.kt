package com.anisequel.ui.components.novamarkdown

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

internal val SINGLE_TILDE_CENTER = Regex("""^~~~(?!~)(.*?)~~~$""")
internal val CENTER_OPEN = Regex("""^<center\b[^>]*>(.*)$""", RegexOption.IGNORE_CASE)
internal val CENTER_CLOSE = "</center>"

internal val ALIGN_OPEN = Regex("""^<(p|div)\b([^>]*)>(.*)$""", RegexOption.IGNORE_CASE)
internal val ALIGN_ATTR = Regex("""\balign\s*=\s*["']?(left|center|right|justify)""", RegexOption.IGNORE_CASE)
internal val STYLE_ALIGN = Regex("""\btext-align\s*:\s*(left|center|right|justify)""", RegexOption.IGNORE_CASE)

/** Tags that open and close a link, counted by the block walk. */
internal val ANCHOR_OPEN_TAG = Regex("""<a\b[^>]*>""", RegexOption.IGNORE_CASE)
internal val ANCHOR_CLOSE_TAG = Regex("""</a\s*>""", RegexOption.IGNORE_CASE)

/**
 * AniList's literal-text wrapper. Everything between the tags is prose, even when
 * a line of it looks like a heading, an image or an entity card.
 */
internal val ESCAPE_OPEN = Regex("""^<escape\b[^>]*>(.*)$""", RegexOption.IGNORE_CASE)
internal val ESCAPE_CLOSE = Regex("""</escape\s*>""", RegexOption.IGNORE_CASE)

/** `width: 220px` or `height: 60px` inside an inline style. */
internal val STYLE_WIDTH = Regex("""(?:^|;)\s*width\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)
internal val STYLE_HEIGHT = Regex("""(?:^|;)\s*height\s*:\s*([^;]+)""", RegexOption.IGNORE_CASE)

internal val SPOILER_OPEN = Regex("""^<(div|span)\b([^>]*)>""", RegexOption.IGNORE_CASE)
internal val CLASS_ATTR = Regex("""\bclass\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
internal val REL_ATTR = Regex("""\brel\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
internal val LABEL_ATTR = Regex("""\bdata-label\s*=\s*("([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)

internal val HTML_IMAGE_LINE = Regex("""^<img\b([^>]*)>\s*$""", RegexOption.IGNORE_CASE)
internal val HTML_HR = Regex("""^<hr\b[^>]*>\s*$""", RegexOption.IGNORE_CASE)
internal val HTML_PRE = Regex("""^<pre\b[^>]*>(.*)$""", RegexOption.IGNORE_CASE)
internal val HTML_QUOTE = Regex("""^<blockquote\b[^>]*>(.*)$""", RegexOption.IGNORE_CASE)
internal val HTML_LIST = Regex("""^<(ul|ol)\b([^>]*)>(.*)$""", RegexOption.IGNORE_CASE)
internal val HTML_LI = Regex("""(?is)<li\b[^>]*>(.*?)</li\s*>""")
internal val HTML_TAG = Regex("""<[^>]*>""")

internal val MD_IMAGE_LINE =
    Regex("""^!\[([^\]]*)]\(\s*((?:https?:)?//[^\s)]+)(?:\s+["'][^"']*["'])?\s*\)$""")
internal val ANILIST_IMAGE_LINE =
    Regex("""^img(\d*%?)\(\s*((?:https?:)?//[^\s)]+)\s*\)$""", RegexOption.IGNORE_CASE)
internal val LINKED_LINE = Regex("""^\[\s*(.+?)\s*]\(\s*((?:https?:)?//[^\s)]+)\s*\)$""")
internal val PARENTHESISED_URL = Regex("""^\(\s*((?:https?:)?//[^\s)]+)\s*\)$""")
internal val IMAGE_URL = Regex(
    """^(?:(?:https?:)?//)\S+\.(?:gif|png|jpe?g|webp|bmp|avif|svg)(?:[?#]\S*)?$""",
    RegexOption.IGNORE_CASE,
)
internal val IMAGE_EXTENSION = Regex("""\.(?:gif|png|jpe?g|webp|bmp|avif|svg)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)

internal val YOUTUBE_MARK = Regex("""^youtube\(\s*([^)]+?)\s*\)$""", RegexOption.IGNORE_CASE)
internal val WEBM_MARK = Regex("""^webm\(\s*([^)]+?)\s*\)$""", RegexOption.IGNORE_CASE)
internal val BARE_URL = Regex("""^(?:(?:https?:)?//)\S+$""")
internal val YOUTUBE_HOST = Regex("""(?:youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE)
internal val VIDEO_EXTENSION =
    Regex("""\.(?:mp4|webm|ogv|mov|m4v|mp3|ogg|oga|wav)(?:[?#].*)?$""", RegexOption.IGNORE_CASE)

internal val ANILIST_ENTITY = Regex(
    """^(?:(?:https?:)?//)?(?:www\.)?anilist\.co/(anime|manga|character|staff|studio)/""" +
        """([A-Za-z0-9_-]+)(?:/([^/?#\s]+))?/?(?:[?#]\S*)?$""",
    RegexOption.IGNORE_CASE,
)
