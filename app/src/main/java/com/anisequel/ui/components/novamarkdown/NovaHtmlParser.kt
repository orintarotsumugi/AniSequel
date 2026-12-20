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
 * Changes on 2026-12-20: legacy `<div class="youtube" id="…">` recognition
 * follows `convertYoutubeToHtml()` / `getYoutubeId()` in Dantotsu's
 * `AniMarkdown.kt` and `TextUtils.kt`, reimplemented with jsoup and
 * AniSequel's safe YouTube id/URL gates. Raw spoiler markers left in converted
 * HTML text are recognized from Dantotsu's `sanitizeBioAndConvertRawSpoilers()`
 * and `RAW_SPOILER_REGEX` but become `NovaInline.Spoiler` nodes directly, with
 * `<code>` exempt. The rest of the converter is AniSequel's own.
 */

package com.anisequel.ui.components.novamarkdown

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser

/**
 * AniList's published HTML (`about(asHtml: true, htmlVersion: 2)`) as a
 * [NovaBlock] document.
 *
 * ## Why the profile displays HTML and edits Markdown
 *
 * The two representations are not two spellings of one parse. In the HTML,
 * AniList has already resolved the things a Markdown reader has to guess
 * at: `~~~…~~~` is a `<center>`, a sized image is `<img width="17">`, an
 * entity link is an anchor to a canonical URL, and `[card](url)` crushing
 * its label is the server's flattened text rather than our slug
 * reconstruction. Guessing at those from Markdown is how a centred title
 * came out struck through with its tildes showing: `~~~` the centring
 * fence and `~~` the strikethrough marker are one character apart, and a
 * reader that hesitates between them gets the screenshot wrong.
 *
 * So the display pipeline is explicit about which format it holds:
 * [com.anisequel.data.model.UserOverview.aboutHtml] is parsed here,
 * [com.anisequel.data.model.UserOverview.about] (Markdown) remains the
 * editing source and the fallback when the HTML is absent or yields
 * nothing - and never the other way round. HTML never reaches the
 * Markdown parser, and Markdown never reaches this one.
 *
 * ## The converter
 *
 * The document is parsed into a real DOM (jsoup) and walked recursively -
 * blocks and inlines separately, the shape Dartotsu's `AniHtml` proved -
 * into the same [NovaBlock]/[NovaInline] model the Markdown parser emits,
 * so one renderer draws both and the cover collector works on either.
 * Alignment is *inherited down the tree* at parse time (`<center>`,
 * `align=""`, `text-align:`), nearest ancestor winning, and stamped onto
 * every block it produces: centring then positions whole blocks - images
 * and preview cards included - because each block renderer already
 * honours its own [NovaBlock.align].
 *
 * The input is untrusted public content. Only the documented safe subset
 * is converted; scripts and styles are dropped with their subtrees,
 * unsafe URL schemes are unwrapped or refused, unknown tags are
 * transparent (AniList bios carry invented tags like `<b4>`), and
 * recursion is depth-bounded so a nesting bomb flattens to text instead
 * of hanging the profile screen. AniList's own sanitiser runs first;
 * this is defence in depth, not the only line.
 */
object NovaHtml {

    private const val CACHE_ENTRIES = 32

    private val cache = NovaParseCache(CACHE_ENTRIES)

    /**
     * Parses AniList-published HTML into renderable blocks.
     *
     * A document that yields nothing - malformed beyond conversion, or a
     * converter failure on some shape nobody has met yet - answers an
     * empty list rather than throwing: the caller falls back to the
     * Markdown representation, and a bio must never be able to crash the
     * profile screen it decorates.
     */
    @Synchronized
    fun parse(source: String): List<NovaBlock> {
        if (source.isBlank()) return emptyList()
        cache[source]?.let { return it }
        val parsed = try {
            NovaHtmlConverter.convert(source)
        } catch (failure: RuntimeException) {
            emptyList()
        }
        cache[source] = parsed
        return parsed
    }
}

/**
 * The blocks a bio should be drawn from, when AniList sent both
 * representations.
 *
 * The HTML is preferred - it is the resolved form - with one measured
 * exception: AniList's converter does not always convert. Under the default
 * `about(asHtml: true)` (without `htmlVersion: 2`), a bio written as one long
 * `~~~` span of block Markdown came back as `<center>` wrapped around the
 * untouched Markdown (verified live: Kaero's bio), and some bios came back
 * wrapped in invalid `<b4>` tags while an inline-only span like DarKCroX's was
 * converted. The profile query now asks for `htmlVersion: 2`, which converts
 * those headings, links and images to HTML, but the fallback stays for cached
 * or malformed answers: a document whose converted text still carries Markdown
 * syntax is drawn from the Markdown instead - which renders that same bio
 * correctly through its `~~~` fence.
 *
 * This is the one place the choice is made. The profile card and the
 * ViewModel's cover collector both ask here, so the posters fetched are
 * the ones the drawn document's cards need; choosing in two places is
 * how a card ends up on its placeholder.
 */
internal data class NovaDisplayDocument(
    val blocks: List<NovaBlock>,
    /** The selected representation's source text (no identity prefix). */
    val source: String,
    /** Stable identity of the representation actually selected. */
    val key: String
)

internal fun novaDisplayBlocks(markdown: String?, html: String?): List<NovaBlock> =
    novaDisplayDocument(markdown, html).blocks

internal fun novaDisplayDocument(markdown: String?, html: String?): NovaDisplayDocument {
    val htmlSource = html?.takeIf { it.isNotBlank() }
    var fallbackReason = when {
        html == null -> "html-missing"
        html.isBlank() -> "html-blank"
        else -> "html-empty"
    }
    if (htmlSource != null) {
        val parsed = NovaHtml.parse(htmlSource)
        if (parsed.isNotEmpty() && !parsed.hasUnconvertedMarkdownResidue()) {
            debugNovaBio("display=html reason=converted images=${parsed.containsNovaImage()}")
            return NovaDisplayDocument(parsed, htmlSource, "html:$htmlSource")
        }
        fallbackReason = if (parsed.isEmpty()) "html-empty" else "html-unconverted-markdown"
        debugNovaBio("display=markdown fallback=$fallbackReason htmlImages=${parsed.containsNovaImage()}")
    } else {
        debugNovaBio("display=markdown fallback=$fallbackReason")
    }
    val markdownSource = markdown.orEmpty()
    val markdownBlocks = NovaMarkdown.parse(markdownSource)
    debugNovaBio("display=markdown selected images=${markdownBlocks.containsNovaImage()} chars=${markdownSource.length}")
    return NovaDisplayDocument(markdownBlocks, markdownSource, "md:$markdownSource")
}

private object NovaHtmlConverter {

    /** Beyond this the tree flattens to text: no real bio nests this deep. */
    private const val MAX_DEPTH = 24

    /** Relative hrefs (`/user/358/`) resolve against AniList, as on the site. */
    private const val BASE_URI = "https://anilist.co/"

    private val whitespaceRun = Regex("""\s+""")

    fun convert(source: String): List<NovaBlock> {
        // AniList sometimes publishes image tags as escaped text
        // (`&lt;img ...&gt;`) inside `about(asHtml: true)` - the same shape
        // Dartotsu's `_unescapeImages()` restores before parsing. Left alone,
        // jsoup treats them as text nodes and the bio shows literal `<img ...>`
        // markup instead of a picture. Restore only escaped `img` tags, one or
        // more levels of entity escaping deep, so an escaped image becomes a
        // real element while every other escaped markup stays inert text.
        val unescaped = unescapeEscapedNovaImages(source)
        val document = Jsoup.parseBodyFragment(unescaped, BASE_URI)
        return convertBlocks(document.body().childNodes(), NovaAlign.Start, depth = 0)
    }

    private val ESCAPED_NOVA_IMAGE_TAG = Regex(
        """&(?:amp;)*lt;img\b.*?&(?:amp;)*gt;""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    private fun unescapeEscapedNovaImages(source: String): String {
        var current = source
        var previous: String
        do {
            previous = current
            current = ESCAPED_NOVA_IMAGE_TAG.replace(current) { match ->
                Parser.unescapeEntities(match.value, false)
            }
        } while (current != previous)
        return current
    }

    // -- blocks ---------------------------------------------------------------

    /**
     * Converts a node list into blocks. Inline runs between block elements
     * become paragraphs; a run that is a lone image or entity link becomes
     * that block outright, which is what makes a centred banner or preview
     * card a *block* a container can centre rather than text in a line.
     */
    private fun convertBlocks(
        nodes: List<Node>,
        align: NovaAlign,
        depth: Int
    ): List<NovaBlock> {
        if (depth > MAX_DEPTH) {
            val text = flattenText(nodes).trim()
            return if (text.isEmpty()) emptyList()
            else listOf(NovaBlock.Paragraph(listOf(NovaInline.Text(text)), align))
        }
        val blocks = mutableListOf<NovaBlock>()
        val run = mutableListOf<NovaInline>()

        fun flushRun() {
            val lifted = liftRun(run, align)
            run.clear()
            if (lifted != null) blocks += lifted
        }

        for (node in nodes) {
            when (node) {
                is TextNode -> run += novaTextTokens(node.wholeText)
                is Element -> {
                    val tag = node.normalName()
                    if (isBlockTag(tag)) {
                        flushRun()
                        blocks += convertBlockElement(node, tag, align, depth)
                    } else {
                        run += convertInlineElement(node, align, depth)
                    }
                }
                else -> Unit
            }
        }
        flushRun()
        return blocks
    }

    private fun isBlockTag(tag: String): Boolean = tag in BLOCK_TAGS

    private fun convertBlockElement(
        element: Element,
        tag: String,
        inherited: NovaAlign,
        depth: Int
    ): List<NovaBlock> {
        val align = alignOf(element, inherited)
        return when (tag) {
            "script", "style", "noscript", "template", "head", "title" -> emptyList()

            "center" -> convertBlocks(element.childNodes(), NovaAlign.Center, depth + 1)

            "h1", "h2", "h3", "h4", "h5", "h6" -> listOf(
                NovaBlock.Heading(
                    level = tag[1].digitToInt(),
                    inlines = convertInlines(element.childNodes(), align, depth + 1),
                    align = align
                )
            )

            "ul", "ol" -> {
                val items = element.childNodes().filterIsInstance<Element>()
                    .filter { it.normalName() == "li" }
                    .map { item ->
                        NovaListItem(
                            blocks = convertBlocks(item.childNodes(), align, depth + 1)
                        )
                    }
                if (items.isEmpty()) emptyList()
                else listOf(
                    NovaBlock.BulletList(
                        ordered = tag == "ol",
                        start = element.attr("start").toIntOrNull() ?: 1,
                        items = items,
                        align = align
                    )
                )
            }

            "blockquote" -> listOf(
                NovaBlock.Quote(
                    blocks = convertBlocks(element.childNodes(), align, depth + 1),
                    align = align
                )
            )

            "pre" -> listOf(
                NovaBlock.Code(
                    language = null,
                    code = element.wholeText().trimEnd('\n'),
                    align = align
                )
            )

            "hr" -> listOf(NovaBlock.Rule)

            "table" -> parseTable(element, align, depth)

            "details" -> {
                val summary = element.childNodes().filterIsInstance<Element>()
                    .firstOrNull { it.normalName() == "summary" }
                val rest = element.childNodes().filter { it !== summary }
                listOf(
                    NovaBlock.Spoiler(
                        label = summary?.let { flattenText(it.childNodes()).trim() }
                            ?.takeIf { it.isNotEmpty() },
                        blocks = convertBlocks(rest, align, depth + 1),
                        align = align
                    )
                )
            }

            "div" -> when {
                isSpoiler(element) -> listOf(
                    NovaBlock.Spoiler(
                        label = spoilerLabel(element),
                        blocks = convertBlocks(element.childNodes(), align, depth + 1),
                        align = align
                    )
                )

                element.hasClass("youtube") -> youtubeBlock(element, align)

                else -> convertBlocks(element.childNodes(), align, depth + 1)
            }

            "video" -> {
                val src = videoSrc(element)?.let(::novaMediaUrl) ?: return emptyList()
                if (isSafeMediaUrl(src)) {
                    listOf(NovaBlock.Video(url = src, youtube = false, align = align))
                } else {
                    emptyList()
                }
            }

            "iframe" -> {
                val src = element.absUrl("src")
                if (src.isNotEmpty() && isNovaYouTubeUrl(src)) {
                    listOf(NovaBlock.Video(url = src, youtube = true, align = align))
                } else {
                    emptyList()
                }
            }

            // Containers and every other block-level tag are transparent:
            // their children become this level's blocks, in this alignment.
            else -> convertBlocks(element.childNodes(), align, depth + 1)
        }
    }

    private fun parseTable(element: Element, align: NovaAlign, depth: Int): List<NovaBlock> {
        val rowElements = element.getElementsByTag("tr")
        // `Elements.first()` is nullable-typed in jsoup's Java signatures;
        // bind it once here rather than asserting at each call site below.
        val firstRow = rowElements.firstOrNull() ?: return emptyList()

        fun cellsOf(row: Element): List<NovaTableCell> =
            row.childNodes().filterIsInstance<Element>()
                .filter { it.normalName() == "th" || it.normalName() == "td" }
                .map { cell ->
                    // A cell with no declaration inherits the table's alignment;
                    // starting from Start made `<center><table>` left-aligned.
                    val cellAlign = alignOf(cell, align)
                    NovaTableCell(
                        inlines = convertInlines(cell.childNodes(), cellAlign, depth + 1),
                        align = cellAlign
                    )
                }

        val firstRowCells = firstRow.childNodes().filterIsInstance<Element>()
            .filter { it.normalName() == "th" || it.normalName() == "td" }
        val hasHeader = firstRowCells.any { it.normalName() == "th" }
        return if (hasHeader) {
            listOf(
                NovaBlock.Table(
                    headers = cellsOf(firstRow),
                    rows = rowElements.drop(1).map { cellsOf(it) },
                    align = align
                )
            )
        } else {
            listOf(
                NovaBlock.Table(
                    headers = emptyList(),
                    rows = rowElements.map { cellsOf(it) },
                    align = align
                )
            )
        }
    }

    /**
     * `<div class="youtube">` in both spellings AniList has published.
     *
     * The newer widget carries `data-video-id` or an `<iframe>`; older bios
     * (still returned in saved HTML) use `<div class="youtube" id="…"></div>`,
     * which Dantotsu's `convertYoutubeToHtml()` reads from `id` with
     * `getYoutubeId()`. The `id` goes through the same [validNovaYouTubeId] /
     * [isNovaYouTubeUrl] gate as the other forms so an arbitrary string cannot
     * become a watch URL.
     */
    private fun youtubeBlock(element: Element, align: NovaAlign): List<NovaBlock> {
        val iframe = element.getElementsByTag("iframe").firstOrNull()
        val iframeSrc = iframe?.absUrl("src")
            ?.takeIf { it.isNotEmpty() && isNovaYouTubeUrl(it) }
        val videoId = listOf(element.attr("data-video-id"), element.attr("id"))
            .asSequence()
            .mapNotNull(::youtubeDivVideoId)
            .firstOrNull()
            ?: iframeSrc?.let(::novaYouTubeId)
            ?: return emptyList()
        return listOf(
            NovaBlock.Video(
                url = "https://www.youtube.com/watch?v=$videoId",
                youtube = true,
                align = align
            )
        )
    }

    private fun youtubeDivVideoId(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        validNovaYouTubeId(value)?.let { return it }
        val absolute = novaMediaUrl(value)
        return if (isNovaYouTubeUrl(absolute)) novaYouTubeId(absolute) else null
    }

    private fun videoSrc(element: Element): String? {
        val own = element.absUrl("src").takeIf { it.isNotEmpty() }
        if (own != null) return own
        return element.getElementsByTag("source").firstOrNull()?.absUrl("src")
            ?.takeIf { it.isNotEmpty() }
    }

    // -- inline runs ------------------------------------------------------------

    /**
     * Lifts a finished inline run into the block it really is, when it is
     * one thing: a lone image (linked or not) is an image block, a lone
     * entity link is a preview card. Anything else is a paragraph. This
     * is the step that lets `<center><img width="660"></center>` and a
     * centred hall-of-fame card centre as blocks, not as text.
     */
    private fun liftRun(run: List<NovaInline>, align: NovaAlign): NovaBlock? {
        val meaningful = run.trimmedInlines()
        if (meaningful.isEmpty()) return null
        if (meaningful.size == 1) {
            val single = meaningful.single()
            when (single) {
                is NovaInline.MediaLink -> return NovaBlock.Preview(
                    url = single.url,
                    type = single.type,
                    id = single.id,
                    title = single.label,
                    align = align
                )

                is NovaInline.Image -> return single.toBlockImage(targetUrl = null, align = align)

                is NovaInline.Link -> {
                    val inner = single.children.trimmedInlines()
                    if (inner.size == 1 && inner.single() is NovaInline.Image) {
                        return (inner.single() as NovaInline.Image)
                            .toBlockImage(targetUrl = single.url, align = align)
                    }
                }

                else -> Unit
            }
        }
        return NovaBlock.Paragraph(meaningful, align)
    }

    private fun NovaInline.Image.toBlockImage(targetUrl: String?, align: NovaAlign): NovaBlock.Image =
        NovaBlock.Image(
            url = url,
            alt = alt,
            targetUrl = targetUrl,
            width = width,
            height = height,
            align = align
        )

    /** Leading/trailing whitespace-only text is layout noise between blocks. */
    private fun List<NovaInline>.trimmedInlines(): List<NovaInline> {
        var list = this
        while (list.isNotEmpty()) {
            val first = list.first()
            if (first is NovaInline.Text && first.text.isBlank()) {
                list = list.drop(1)
            } else break
        }
        while (list.isNotEmpty()) {
            val last = list.last()
            if (last is NovaInline.Text && last.text.isBlank()) {
                list = list.dropLast(1)
            } else break
        }
        // Edge text keeps its inner spaces trimmed: a paragraph's first
        // word does not carry the indentation the HTML source had.
        if (list.isNotEmpty()) {
            val mutable = list.toMutableList()
            (mutable.firstOrNull() as? NovaInline.Text)?.let {
                mutable[0] = NovaInline.Text(it.text.trimStart())
            }
            (mutable.lastOrNull() as? NovaInline.Text)?.let {
                mutable[mutable.lastIndex] = NovaInline.Text(it.text.trimEnd())
            }
            list = mutable.filterNot { it is NovaInline.Text && it.text.isEmpty() }
        }
        return list
    }

    // -- inlines ----------------------------------------------------------------

    private fun convertInlines(
        nodes: List<Node>,
        align: NovaAlign,
        depth: Int,
        allowRawSpoilers: Boolean = true
    ): List<NovaInline> {
        if (depth > MAX_DEPTH) {
            val text = flattenText(nodes)
            return if (text.isBlank()) emptyList() else listOf(NovaInline.Text(text))
        }
        val out = mutableListOf<NovaInline>()
        for (node in nodes) {
            when (node) {
                is TextNode -> {
                    out += if (allowRawSpoilers) {
                        novaTextTokens(node.wholeText)
                    } else {
                        listOf(novaText(node.wholeText))
                    }
                }
                is Element -> out += convertInlineElement(node, align, depth, allowRawSpoilers)
                else -> Unit
            }
        }
        return out
    }

    private fun convertInlineElement(
        element: Element,
        align: NovaAlign,
        depth: Int,
        allowRawSpoilers: Boolean = true
    ): List<NovaInline> {
        val tag = element.normalName()
        return when (tag) {
            "script", "style", "noscript", "template", "head", "title" -> emptyList()

            "br" -> listOf(NovaInline.Text("\n"))

            "strong", "b" -> wrapInline(element, align, depth, allowRawSpoilers) { children ->
                bold(children)
            }

            "em", "i" -> wrapInline(element, align, depth, allowRawSpoilers) { children ->
                italic(children)
            }

            "u" -> wrapInline(element, align, depth, allowRawSpoilers) { NovaInline.Underline(it) }
            "s", "strike", "del" -> wrapInline(
                element, align, depth, allowRawSpoilers
            ) { NovaInline.Strike(it) }
            // A code run is literal: `~!secret!~` inside `<code>` is the text the
            // author wrote, not a spoiler control, matching the Markdown scanner.
            "code" -> wrapInline(element, align, depth, allowRawSpoilers = false) {
                NovaInline.Mono(it)
            }

            "a" -> listOfNotNull(anchorInline(element, align, depth, allowRawSpoilers))

            "img" -> {
                val image = inlineImage(element)
                if (image != null) listOf(image)
                else {
                    val alt = element.attr("alt").trim()
                    if (alt.isEmpty()) emptyList() else listOf(NovaInline.Text(alt))
                }
            }

            "span" -> {
                val children = convertInlines(
                    element.childNodes(), align, depth + 1, allowRawSpoilers
                )
                if (isSpoiler(element) && children.isNotEmpty()) {
                    listOf(
                        NovaInline.Spoiler(
                            text = flattenInlines(children),
                            children = children,
                            label = spoilerLabel(element)
                        )
                    )
                } else {
                    children
                }
            }

            // Anything else (font, small, sup, invented tags like <b4>) is
            // transparent inline: keep the children, drop the wrapper.
            else -> convertInlines(element.childNodes(), align, depth + 1, allowRawSpoilers)
        }
    }

    private fun wrapInline(
        element: Element,
        align: NovaAlign,
        depth: Int,
        allowRawSpoilers: Boolean = true,
        wrap: (List<NovaInline>) -> NovaInline
    ): List<NovaInline> {
        val children = convertInlines(element.childNodes(), align, depth + 1, allowRawSpoilers)
        if (children.isEmpty()) return emptyList()
        return listOf(wrap(children))
    }

    /** `<strong>` inside `<em>` (or the reverse) is the model's BoldItalic. */
    private fun bold(children: List<NovaInline>): NovaInline {
        val single = children.singleOrNull()
        if (single is NovaInline.Italic && single.children.isNotEmpty()) {
            return NovaInline.BoldItalic(single.children)
        }
        return NovaInline.Bold(children)
    }

    private fun italic(children: List<NovaInline>): NovaInline {
        val single = children.singleOrNull()
        if (single is NovaInline.Bold && single.children.isNotEmpty()) {
            return NovaInline.BoldItalic(single.children)
        }
        return NovaInline.Italic(children)
    }

    /**
     * An anchor, in AniList's three dialects:
     *
     * - no usable href (`<a>text</a>`, `<a href="#">`) is the coloured-text
     *   trick, [NovaInline.Accent] - half the hallmarks of a fancy bio
     *   are labels written exactly this way and must not become dead links;
     * - an AniList entity URL is a [NovaInline.MediaLink], drawn as a card;
     * - anything else with a safe scheme is a plain [NovaInline.Link],
     *   and an unsafe scheme unwraps to its children as text.
     */
    private fun anchorInline(
        element: Element,
        align: NovaAlign,
        depth: Int,
        allowRawSpoilers: Boolean = true
    ): NovaInline? {
        val children = convertInlines(element.childNodes(), align, depth + 1, allowRawSpoilers)
        val href = element.attr("href").trim()
        if (href.isEmpty() || href == "#") {
            return if (children.isEmpty()) null else NovaInline.Accent(children)
        }
        val absolute = element.absUrl("href")
        if (!isSafeLinkUrl(absolute)) {
            // An unsafe scheme unwraps to its text: the words stay, the
            // handler goes. Accent keeps formatted children readable -
            // AniList has already sanitised the bio, so this is a belt
            // on braces that should never need to hold anything.
            return when {
                children.isEmpty() -> null
                children.size == 1 -> children.single()
                else -> NovaInline.Accent(children)
            }
        }
        val entity = parseNovaEntityUrl(absolute)
        // An anchor whose payload includes a picture is a linked image, not
        // a card: flattening it into a MediaLink label would drop the image.
        // Kept as a plain link, [liftRun] still lifts a lone one to an image
        // block carrying this target.
        if (entity != null && !children.containsNovaImage()) {
            val label = flattenInlines(children).trim()
                .takeIf { it.isNotEmpty() }
                ?: novaTitleFromSlug(entity.second, entity.first, entity.third)
            return NovaInline.MediaLink(
                label = label,
                url = absolute,
                type = entity.first,
                id = entity.third
            )
        }
        if (children.isEmpty()) return NovaInline.Link(absolute, listOf(NovaInline.Text(absolute)))
        return NovaInline.Link(absolute, children)
    }

    private fun inlineImage(element: Element): NovaInline.Image? {
        // Jsoup's absUrl returns "" for a data: URI because java.net.URL has no
        // handler for the data protocol. Keep the raw attribute for those so a
        // base64 GIF in an HTML bio is not silently dropped before the renderer
        // can decode it.
        val rawSrc = element.attr("src").trim()
        val src = if (rawSrc.startsWith("data:", ignoreCase = true)) {
            rawSrc
        } else {
            element.absUrl("src").takeIf { it.isNotEmpty() }?.let(::novaMediaUrl) ?: return null
        }
        if (!isSafeMediaUrl(src)) return null
        return NovaInline.Image(
            url = src,
            alt = element.attr("alt").trim().takeIf { it.isNotEmpty() },
            width = imageDimension(element, "width"),
            height = imageDimension(element, "height")
        )
    }

    /**
     * The size an image asked for, attribute first, then its inline style -
     * normalised into NovaMarkdown's spelling (`"220"`, `"50%"`) so the
     * one sizing pipeline (`novaImageSizeModifier`, decode budgets) reads
     * both representations identically. `max-width` is honoured when no
     * width was declared; the renderer already never exceeds its column.
     */
    private fun imageDimension(element: Element, attribute: String): String? {
        val attrValue = element.attr(attribute)
        val normalized = if (attribute == "width") {
            normalizeNovaImageWidth(attrValue)
        } else {
            normalizeNovaImageHeight(attrValue)
        }
        if (normalized != null) return normalized
        val style = element.attr("style")
        if (style.isBlank()) return null
        val property = if (attribute == "width") {
            styleDimension(style, "width") ?: styleDimension(style, "max-width")
        } else {
            styleDimension(style, "height")
        }
        return if (attribute == "width") {
            normalizeNovaImageWidth(property)
        } else {
            normalizeNovaImageHeight(property)
        }
    }

    private fun styleDimension(style: String, property: String): String? =
        style.split(';').firstNotNullOfOrNull { declaration ->
            val parts = declaration.split(':', limit = 2)
            if (parts.size == 2 && parts[0].trim().equals(property, ignoreCase = true)) {
                parts[1].trim().substringBefore('!').trim()
            } else {
                null
            }
        }

    // -- alignment ----------------------------------------------------------------

    /**
     * The alignment an element declares, else the one it inherited.
     * Nearest declaration wins, which is what `align="right"` on one
     * paragraph inside a centred section means.
     */
    private fun alignOf(element: Element, inherited: NovaAlign): NovaAlign {
        if (element.normalName() == "center") return NovaAlign.Center
        // Dantotsu converts `~~~…~~~` to `<align center>…</align>`, whose
        // alignment is a bare attribute token (`center`, not `align="center"`).
        // Jsoup keeps the token as a valueless attribute, so read it there.
        if (element.normalName() == "align") {
            when {
                element.hasAttr("center") -> return NovaAlign.Center
                element.hasAttr("right") || element.hasAttr("end") -> return NovaAlign.End
                element.hasAttr("justify") -> return NovaAlign.Justify
                element.hasAttr("left") || element.hasAttr("start") -> return NovaAlign.Start
            }
        }
        when (element.attr("align").trim().lowercase(java.util.Locale.ROOT)) {
            "center" -> return NovaAlign.Center
            "right", "end" -> return NovaAlign.End
            "justify" -> return NovaAlign.Justify
            "left", "start" -> return NovaAlign.Start
        }
        val style = element.attr("style").lowercase(java.util.Locale.ROOT)
        if ("text-align" in style) {
            return when {
                TEXT_ALIGN_CENTER.containsMatchIn(style) -> NovaAlign.Center
                TEXT_ALIGN_RIGHT.containsMatchIn(style) -> NovaAlign.End
                TEXT_ALIGN_JUSTIFY.containsMatchIn(style) -> NovaAlign.Justify
                TEXT_ALIGN_LEFT.containsMatchIn(style) -> NovaAlign.Start
                else -> inherited
            }
        }
        return inherited
    }

    // -- misc ---------------------------------------------------------------------

    private fun isSpoiler(element: Element): Boolean {
        if (element.attr("rel").split(whitespaceRun)
                .any { it.equals("spoiler", ignoreCase = true) }
        ) {
            return true
        }
        return element.attr("class").split(whitespaceRun).any { token ->
            token.equals("markdown-spoiler", ignoreCase = true) ||
                token.equals("markdown_spoiler", ignoreCase = true)
        }
    }

    private fun spoilerLabel(element: Element): String? =
        sanitizeNovaSpoilerLabel(element.attr("data-label"))

    private fun novaText(raw: String): NovaInline =
        NovaInline.Text(raw.replace(whitespaceRun, " "))

    /**
     * Text from converted HTML, with literal `~!…!~` / `~!{label}…!~` spoilers
     * turned into the same inline lens the Markdown scanner emits.
     *
     * AniList's v2 converter normally writes `<span class="markdown-spoiler">`,
     * but old or hand-written bios can leave the raw markers in a text node;
     * Dantotsu converts them in `sanitizeBioAndConvertRawSpoilers()`. Doing it
     * here keeps the HTML answer (alignment, sizing, entity links) instead of
     * sending the whole document through the Markdown fallback for one word.
     */
    private fun novaTextTokens(raw: String): List<NovaInline> {
        if (!raw.contains("~!")) return listOf(novaText(raw))
        val matches = NOVA_RAW_SPOILER_MARKERS.findAll(raw).toList()
        if (matches.isEmpty()) return listOf(novaText(raw))
        val out = mutableListOf<NovaInline>()
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                out += novaText(raw.substring(cursor, match.range.first))
            }
            val label = sanitizeNovaSpoilerLabel(match.groupValues[1])
            val body = match.groupValues[2].replace(whitespaceRun, " ")
            val children = parseNovaInlinesNormalized(body)
            out += NovaInline.Spoiler(
                text = children.novaPlainText(),
                children = children,
                label = label
            )
            cursor = match.range.last + 1
        }
        if (cursor < raw.length) out += novaText(raw.substring(cursor))
        return out.filterNot { it is NovaInline.Text && it.text.isEmpty() }
    }

    private fun isSafeLinkUrl(url: String): Boolean = isNovaSafeLinkUrl(url)

    private fun isSafeMediaUrl(url: String): Boolean = isNovaSafeMediaUrl(url)

    private fun flattenText(nodes: List<Node>): String = buildString {
        for (node in nodes) {
            when (node) {
                is TextNode -> append(node.wholeText)
                is Element -> {
                    if (node.normalName() == "br") append(' ')
                    else append(flattenText(node.childNodes()))
                }
                else -> Unit
            }
        }
    }.replace(whitespaceRun, " ")

    private fun flattenInlines(inlines: List<NovaInline>): String = buildString {
        for (inline in inlines) {
            when (inline) {
                is NovaInline.Text -> append(inline.text)
                is NovaInline.Code -> append(inline.code)
                is NovaInline.Bold -> append(flattenInlines(inline.children))
                is NovaInline.Italic -> append(flattenInlines(inline.children))
                is NovaInline.BoldItalic -> append(flattenInlines(inline.children))
                is NovaInline.Underline -> append(flattenInlines(inline.children))
                is NovaInline.Strike -> append(flattenInlines(inline.children))
                is NovaInline.Mono -> append(flattenInlines(inline.children))
                is NovaInline.Accent -> append(flattenInlines(inline.children))
                is NovaInline.Link -> append(flattenInlines(inline.children))
                is NovaInline.Spoiler -> append(flattenInlines(inline.children))
                is NovaInline.MediaLink -> append(inline.label)
                is NovaInline.Mention -> append(inline.username)
                is NovaInline.Image -> append(inline.alt.orEmpty())
            }
        }
    }

    private val BLOCK_TAGS = setOf(
        "p", "div", "center", "align", "section", "article", "header", "footer",
        "figure", "figcaption", "main", "address",
        "h1", "h2", "h3", "h4", "h5", "h6",
        "ul", "ol", "li", "dl", "dt", "dd",
        "blockquote", "pre", "hr", "table", "fieldset",
        "details", "summary", "video", "iframe", "picture"
        // Not "img": a sized decoration sits *inside* running text
        // (`<img width="17">` between two words). Stays inline here;
        // a lone image is lifted to a block by liftRun.
    )

    private val TEXT_ALIGN_CENTER = Regex("""text-align\s*:\s*center""")
    private val TEXT_ALIGN_RIGHT = Regex("""text-align\s*:\s*(right|end)""")
    private val TEXT_ALIGN_JUSTIFY = Regex("""text-align\s*:\s*justify""")
    private val TEXT_ALIGN_LEFT = Regex("""text-align\s*:\s*(left|start)""")
}
