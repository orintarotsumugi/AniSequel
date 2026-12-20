package com.anisequel.ui.components.novamarkdown

/**
 * Does this document's text still speak Markdown?
 *
 * Split out of NovaHtmlParser.kt so the HTML converter stays under the
 * repository's 900-line ceiling while each file keeps one job: the converter
 * turns HTML into NovaBlock/NovaInline nodes, and this file decides whether
 * the converted document is trustworthy enough to display or should fall back
 * to the Markdown parser.
 *
 * The tells are unambiguous in running text and vanishingly rare in prose
 * that was actually converted: heading/list/fence markers at a line start,
 * links and media shorthands, spoilers and paired emphasis. Code blocks and
 * inline code are exempt - Markdown inside code is literal content, not
 * residue (an HTML `<code># x</code>` must not send a valid document back
 * through the Markdown parser).
 */
internal fun List<NovaBlock>.hasUnconvertedMarkdownResidue(): Boolean {
    val texts = mutableListOf<String>()
    fun collectInlineText(inlines: List<NovaInline>, into: StringBuilder) {
        for (inline in inlines) {
            when (inline) {
                is NovaInline.Text -> into.append(inline.text)
                // Code is literal by definition: `# x` inside `<code>` is the
                // author's text, not an unconverted heading.
                is NovaInline.Code -> Unit
                is NovaInline.Mono -> Unit
                is NovaInline.Bold -> collectInlineText(inline.children, into)
                is NovaInline.Italic -> collectInlineText(inline.children, into)
                is NovaInline.BoldItalic -> collectInlineText(inline.children, into)
                is NovaInline.Underline -> collectInlineText(inline.children, into)
                is NovaInline.Strike -> collectInlineText(inline.children, into)
                is NovaInline.Accent -> collectInlineText(inline.children, into)
                is NovaInline.Link -> collectInlineText(inline.children, into)
                is NovaInline.Spoiler -> collectInlineText(inline.children, into)
                is NovaInline.MediaLink -> Unit
                is NovaInline.Mention -> into.append(inline.username)
                is NovaInline.Image -> Unit
            }
        }
    }

    fun collect(blocks: List<NovaBlock>) {
        for (block in blocks) {
            when (block) {
                is NovaBlock.Paragraph -> texts += buildString { collectInlineText(block.inlines, this) }
                is NovaBlock.Heading -> texts += buildString { collectInlineText(block.inlines, this) }
                is NovaBlock.Subtext -> texts += buildString { collectInlineText(block.inlines, this) }
                is NovaBlock.BulletList -> block.items.forEach { collect(it.blocks) }
                is NovaBlock.Quote -> collect(block.blocks)
                is NovaBlock.Spoiler -> collect(block.blocks)
                is NovaBlock.Table -> {
                    (block.headers + block.rows.flatten()).forEach { cell ->
                        texts += buildString { collectInlineText(cell.inlines, this) }
                    }
                }
                // A code block, image, video, preview or rule carries no
                // markdown prose that could be left unconverted.
                is NovaBlock.Code,
                is NovaBlock.Image,
                is NovaBlock.Video,
                is NovaBlock.Preview,
                NovaBlock.Rule -> Unit
            }
        }
    }
    collect(this)
    return texts.any { text ->
        RESIDUE_HEADING.containsMatchIn(text) ||
            RESIDUE_FENCE.containsMatchIn(text) ||
            RESIDUE_LINK.containsMatchIn(text) ||
            RESIDUE_SIZED_IMAGE.containsMatchIn(text) ||
            RESIDUE_MEDIA_SHORTHAND.containsMatchIn(text) ||
            RESIDUE_SPOILER.containsMatchIn(text) ||
            RESIDUE_BOLD.containsMatchIn(text) ||
            RESIDUE_STRIKE.containsMatchIn(text) ||
            RESIDUE_EMPHASIS.containsMatchIn(text) ||
            RESIDUE_LIST_OR_QUOTE.containsMatchIn(text) ||
            RESIDUE_SETEXT.containsMatchIn(text)
    }
}

private val RESIDUE_HEADING = Regex("(?m)^ {0,3}#{1,6}[ \\t]+\\S")
private val RESIDUE_FENCE = Regex("(?m)^ {0,3}(?:`{3,}|~{3,})")
private val RESIDUE_LINK = Regex("\\]\\(\\s*[^\\s)]")
private val RESIDUE_SIZED_IMAGE =
    Regex("(?i)\\bimg\\d*%?\\(\\s*(?:https?://|//|/|data:image/)")
private val RESIDUE_MEDIA_SHORTHAND =
    Regex("(?i)\\b(?:youtube|webm)\\(\\s*(?:https?://|//|[A-Za-z0-9_-]{3,})\\s*\\)")
private val RESIDUE_SPOILER = Regex("~![^\\n]+?!~|\\|\\|[^|\\n]+\\|\\|")
private val RESIDUE_BOLD =
    Regex("\\*\\*[^*\\n]+\\*\\*|(?<![A-Za-z0-9_])__[^_\\n]+__(?![A-Za-z0-9_])")
private val RESIDUE_STRIKE = Regex("~~[^~\\n]+~~")
private val RESIDUE_EMPHASIS =
    Regex("(?<![A-Za-z0-9_*])\\*(?!\\s|\\*)[^*\\n]*[^\\s*]\\*(?![A-Za-z0-9_*])")
private val RESIDUE_LIST_OR_QUOTE =
    Regex("(?m)^ {0,3}(?:[-*+]|\\d{1,9}[.)])[ \\t]+\\S|^ {0,3}>[ \\t]?\\S")
private val RESIDUE_SETEXT = Regex("(?m)^ {0,3}(?:=+|-{2,})[ \\t]*$")
