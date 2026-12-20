package com.anisequel.ui.components.novamarkdown

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.data.model.EntityPreview
import com.anisequel.data.model.EntityPreviewKey
import com.anisequel.data.model.MediaCover
import com.anisequel.data.model.MediaCoverKey
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.openExternalUrlOrCopy
import com.anisequel.ui.theme.withLeadingFactor

/**
 * Everything a nested renderer needs from the document it belongs to.
 *
 * A quote and a spoiler re-enter the block renderer, and they must use the same
 * batched poster maps and the same line clamp as the document around them. A
 * parameter on every renderer would let one of them forget; the scope is
 * provided once by [NovaMarkdownView] and read where it is needed.
 */
internal data class NovaRenderScope(
    val mediaCovers: Map<MediaCoverKey, MediaCover>,
    val entityPreviews: Map<EntityPreviewKey, EntityPreview>,
    val maxLines: Int,
    val onOverflow: ((Boolean) -> Unit)?,
    val maxImageHeightDp: Int? = null
)

internal val LocalNovaRenderScope = compositionLocalOf {
    NovaRenderScope(emptyMap(), emptyMap(), Int.MAX_VALUE, null)
}

/** Set while drawing a blockquote, whose text AniList styles italic. */
internal val LocalNovaItalic = compositionLocalOf { false }

/**
 * The profile's AniList highlight colour, when the bio belongs to a profile.
 *
 * Dantotsu passes `options.profileColor` into its profile HTML and colours the
 * bio's links and blockquote border with it (`AniMarkdown.kt`'s
 * `getFullAniHTML()` / `resolveProfileAccent()`). NovaMarkdown draws links,
 * accents and the quote bar from the same accent; null keeps the app's theme
 * primary for comments, synopses and every other non-profile document. This is
 * an AniSequel renderer adaptation under Dantotsu's UPL; see
 * THIRD_PARTY_NOTICES.md.
 */
internal val LocalNovaProfileAccent = compositionLocalOf<Color?> { null }

/**
 * Renders a parsed NovaMarkdown document.
 *
 * [maxLines] below `Int.MAX_VALUE` is the collapsed signal: whole blocks past
 * [NOVA_MARKDOWN_COLLAPSED_BLOCK_LIMIT] are dropped as well as each paragraph
 * being clamped, because a bio of six one-line paragraphs would otherwise cost a
 * collapsed card the height of an expanded one. Callers that collapse should fade
 * the bottom edge so a dropped block does not look like the end of the bio.
 */
@Composable
fun NovaMarkdownView(
    blocks: List<NovaBlock>,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    mediaCovers: Map<MediaCoverKey, MediaCover> = emptyMap(),
    onOverflowChange: ((Boolean) -> Unit)? = null,
    maxImageHeightDp: Int? = null,
    profileAccent: Color? = null
) {
    // Resolved here rather than through a default argument: a default that
    // launches a request is easy to lose when this composable is called through
    // another overload, and then every character card silently draws its fallback.
    val entityPreviews = rememberNovaEntityPreviews(blocks)
    val display = if (maxLines < Int.MAX_VALUE && blocks.size > NOVA_MARKDOWN_COLLAPSED_BLOCK_LIMIT) {
        blocks.take(NOVA_MARKDOWN_COLLAPSED_BLOCK_LIMIT)
    } else {
        blocks
    }

    CompositionLocalProvider(
        LocalNovaProfileAccent provides profileAccent,
        LocalNovaRenderScope provides NovaRenderScope(
            mediaCovers = mediaCovers,
            entityPreviews = entityPreviews,
            maxLines = maxLines,
            onOverflow = onOverflowChange,
            maxImageHeightDp = maxImageHeightDp
        )
    ) {
        Column(
            modifier = modifier.testTag("nova_markdown_view"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            display.forEach { block -> NovaBlockContent(block) }
        }
    }
}

@Composable
internal fun NovaBlockContent(block: NovaBlock) {
    when (block) {
        is NovaBlock.Heading -> NovaHeading(block)
        is NovaBlock.Paragraph -> NovaParagraph(block)
        is NovaBlock.Subtext -> NovaSubtext(block)
        is NovaBlock.Quote -> NovaQuote(block)
        is NovaBlock.Code -> NovaCode(block)
        is NovaBlock.BulletList -> NovaList(block)
        is NovaBlock.Table -> NovaTable(block)
        is NovaBlock.Image -> NovaImageBlock(block)
        is NovaBlock.Video -> NovaVideo(block)
        is NovaBlock.Spoiler -> NovaSpoiler(block)
        is NovaBlock.Preview -> NovaPreview(block)
        NovaBlock.Rule -> NovaRule()
    }
}

@Composable
private fun NovaHeading(heading: NovaBlock.Heading) {
    val style = when (heading.level) {
        1 -> MaterialTheme.typography.titleLarge
        2 -> MaterialTheme.typography.titleMedium
        3 -> MaterialTheme.typography.titleSmall
        else -> MaterialTheme.typography.bodyLarge
    }.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    // A bitmap cannot live in an AnnotatedString, so a heading that carries
    // one - a banner GIF for a hall of fame is AniList's commonest heading
    // shape - flows like a paragraph does, in the heading's own style. The
    // annotated path would print the alt text and lose the picture entirely.
    if (heading.inlines.containsNovaImage()) {
        NovaFlowingInlines(
            inlines = heading.inlines,
            align = heading.align,
            italic = LocalNovaItalic.current,
            style = style,
            color = MaterialTheme.colorScheme.onSurface
        )
        return
    }
    val context = LocalContext.current
    Text(
        text = buildNovaAnnotatedString(
            heading.inlines,
            onLinkClick = { openExternalUrlOrCopy(context, it) }
        ),
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = heading.align.toTextAlign(),
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * Discord's subtext: body copy one step down, in the muted colour.
 *
 * The style is the whole block, so there is nothing to decide here beyond the
 * alignment it inherited and the links inside it. `labelLarge` rather than a custom
 * size keeps it on the app's type scale - the point is "quieter than the paragraph
 * above it", not a font nobody else uses.
 */
@Composable
private fun NovaSubtext(subtext: NovaBlock.Subtext) {
    // As in [NovaHeading]: a subtext line carrying a picture flows instead
    // of printing its alt text.
    if (subtext.inlines.containsNovaImage()) {
        NovaFlowingInlines(
            inlines = subtext.inlines,
            align = subtext.align,
            italic = LocalNovaItalic.current,
            style = MaterialTheme.typography.labelLarge
        )
        return
    }
    val context = LocalContext.current
    Text(
        text = buildNovaAnnotatedString(
            subtext.inlines,
            onLinkClick = { openExternalUrlOrCopy(context, it) }
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = subtext.align.toTextAlign(),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NovaParagraph(paragraph: NovaBlock.Paragraph) {
    val scope = LocalNovaRenderScope.current
    val italic = LocalNovaItalic.current
    val context = LocalContext.current
    val textAlign = paragraph.align.toTextAlign()

    // A bitmap cannot live inside an AnnotatedString, so an inline GIF uses the
    // segmented flow. A *clamped* paragraph cannot use the flow (an image has no
    // line to clip), and falls back to the single Text, where the image becomes
    // its alt text link. That is the one case the collapse rule deliberately
    // avoids: a bio with an image anywhere is never collapsed.
    //
    // FlowRow, not Column: a row of social icons is several pictures beside each
    // other, and a GIF between two words is not a new paragraph. The old Column
    // is what drew every icon on its own line, one under the next.
    if (paragraph.inlines.containsNovaImage() && scope.maxLines == Int.MAX_VALUE) {
        NovaFlowingInlines(
            inlines = paragraph.inlines,
            align = paragraph.align,
            italic = italic
        )
        return
    }

    Text(
        text = buildNovaAnnotatedString(
            paragraph.inlines,
            onLinkClick = { openExternalUrlOrCopy(context, it) },
            italic = italic
        ),
        style = MaterialTheme.typography.bodyMedium.withLeadingFactor(SYNOPSIS_LEADING_FACTOR),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        maxLines = scope.maxLines,
        overflow = if (scope.maxLines < Int.MAX_VALUE) {
            TextOverflow.Ellipsis
        } else {
            TextOverflow.Clip
        },
        onTextLayout = { result ->
            if (scope.maxLines < Int.MAX_VALUE) {
                scope.onOverflow?.invoke(result.hasVisualOverflow)
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * The prose and pictures of a paragraph, laid out together.
 *
 * Split out of [NovaParagraph] because a revealed inline spoiler is the same
 * problem one level down: its text and its GIF have to share the flow, and the
 * spoiler's own chip has to stay in the paragraph while the picture is hidden.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NovaFlowingInlines(
    inlines: List<NovaInline>,
    align: NovaAlign,
    italic: Boolean,
    style: TextStyle? = null,
    color: Color? = null
) {
    val context = LocalContext.current
    val textAlign = align.toTextAlign()
    // Null style/colour mean paragraph prose - the defaults every existing
    // caller gets. A heading, table cell or struck-through list item passes
    // its own, so the pictures it holds flow in that block's voice instead
    // of being dropped to alt text by the annotated-string path.
    val runStyle = style ?: MaterialTheme.typography.bodyMedium
        .withLeadingFactor(SYNOPSIS_LEADING_FACTOR)
    val runColor = color ?: MaterialTheme.colorScheme.onSurfaceVariant
    val arrangement = when (align) {
        NovaAlign.Center -> Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        NovaAlign.End -> Arrangement.spacedBy(6.dp, Alignment.End)
        else -> Arrangement.spacedBy(6.dp)
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = arrangement,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        inlines.toNovaSegments().forEach { segment ->
            when (segment) {
                is NovaSegment.Run -> if (segment.tokens.isNotEmpty()) {
                    Text(
                        text = buildNovaAnnotatedString(
                            segment.tokens,
                            onLinkClick = { openExternalUrlOrCopy(context, it) },
                            italic = italic
                        ),
                        style = runStyle,
                        color = runColor,
                        textAlign = textAlign
                    )
                }

                is NovaSegment.Picture -> NovaInlinePicture(
                    segment.image,
                    segment.targetUrl
                )

                is NovaSegment.Spoiler -> NovaInlineSpoiler(
                    spoiler = segment.spoiler,
                    align = align,
                    italic = italic
                )
            }
        }
    }
}

/**
 * An inline spoiler that hides a picture, as a chip over its own content.
 *
 * A paragraph whose spoiler holds a GIF was drawn as one `Text`, and a bitmap
 * cannot live in an `AnnotatedString`: the picture fell back to its alt text and
 * the reader saw a filename instead of the image the author hid. The segmenter
 * split it out here instead, so the chip keeps the content covered until it is
 * tapped and the revealed body can still lay a picture out beside its words.
 */
@Composable
private fun NovaInlineSpoiler(
    spoiler: NovaInline.Spoiler,
    align: NovaAlign,
    italic: Boolean
) {
    // Keyed on the spoiler itself, as NovaSpoiler: unkeyed, a revealed state
    // transferred to the next document's inline spoiler at the same slot.
    var revealed by rememberSaveable(
        "${spoiler.label}#${spoiler.text}#${spoiler.children.hashCode()}"
    ) { mutableStateOf(false) }
    val action = if (revealed) "Hide spoiler" else "Show spoiler"
    val label = if (spoiler.label.isNullOrBlank()) {
        action
    } else {
        action + ": " + spoiler.label
    }
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    val chevron by animateFloatAsState(
        targetValue = if (revealed) 180f else 0f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "inline_spoiler_chevron"
    )

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = ExpressiveShapes.pill,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = contentColor,
            border = BorderStroke(
                1.dp,
                contentColor.copy(alpha = if (revealed) 0.32f else 0.16f)
            ),
            modifier = Modifier
                .wrapContentWidth()
                .clickable(
                    interactionSource = interactionSource,
                    onClick = { revealed = !revealed }
                )
                .bouncyPress(pressedScale = 0.95f, interactionSource = interactionSource)
                .testTag("nova_markdown_inline_spoiler_chip")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .wrapContentWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = AppVectorIcons.TextSpoiler,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = AppVectorIcons.ExpandMore,
                    contentDescription = null,
                    tint = contentColor.copy(alpha = 0.7f),
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = chevron }
                )
            }
        }
        AnimatedVisibility(
            visible = revealed,
            enter = expandVertically(animationSpec = ExpressiveMotion.FastSpatialSize) +
                fadeIn(animationSpec = ExpressiveMotion.FastEffects),
            exit = shrinkVertically(animationSpec = ExpressiveMotion.FastSpatialSize) +
                fadeOut(animationSpec = ExpressiveMotion.FastEffects)
        ) {
            Surface(
                shape = ExpressiveShapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NovaFlowingInlines(
                        inlines = spoiler.children,
                        align = align,
                        italic = italic
                    )
                }
            }
        }
    }
}

private sealed interface NovaSegment {
    data class Run(val tokens: List<NovaInline>) : NovaSegment
    data class Picture(
        val image: NovaInline.Image,
        val targetUrl: String?
    ) : NovaSegment

    /**
     * A spoiler whose payload includes a picture.
     *
     * A text-only spoiler stays inside [Run], where the annotated string's
     * clickable placeholder is cheaper than a composable per link. Only the
     * picture case has to leave: a bitmap cannot be annotated, and drawing its
     * alt text in the clear would both lose the image and defeat the lid.
     */
    data class Spoiler(val spoiler: NovaInline.Spoiler) : NovaSegment
}

/**
 * Splits a paragraph into text runs and the images they contain.
 *
 * The walk descends into every container so a GIF wrapped in bold
 * (`**![banner](…gif)**`) or in a link (`[![cover](…gif)](target)`) is drawn as a
 * picture rather than printed as its alt text. A container that held only an
 * image contributes nothing else, which is why the empty run is dropped.
 */
private fun List<NovaInline>.toNovaSegments(): List<NovaSegment> {
    val segments = mutableListOf<NovaSegment>()
    val run = mutableListOf<NovaInline>()

    fun flush() {
        if (run.isNotEmpty()) {
            segments += NovaSegment.Run(run.toList())
            run.clear()
        }
    }

    fun walk(tokens: List<NovaInline>, target: String?) {
        tokens.forEach { token ->
            when {
                token is NovaInline.Image -> {
                    flush()
                    segments += NovaSegment.Picture(token, target)
                }

                // A spoiler is an inline control, not a container the segmenter may
                // open. Descending here would draw its bitmap in the clear and reveal
                // what the author hid. A text-only spoiler stays in the annotated
                // run; one holding a picture becomes its own segment, where the
                // renderer can keep the picture behind the reveal chip and still
                // lay it out as a bitmap rather than as its alt text.
                token is NovaInline.Spoiler -> if (token.children.containsNovaImage()) {
                    flush()
                    segments += NovaSegment.Spoiler(token)
                } else {
                    run += token
                }

                token.nestedInlines().containsNovaImage() -> {
                    walk(
                        token.nestedInlines(),
                        (token as? NovaInline.Link)?.url ?: target
                    )
                }

                else -> run += token
            }
        }
    }

    walk(this, null)
    flush()
    return segments.compactNovaPictureGaps()
}

/**
 * Drops whitespace-only runs between pictures.
 *
 * AniList separates a social row with regular spaces and invisible direction
 * marks. As their own `Text` items those gaps can wrap before an icon and push
 * the next picture onto a fresh line even though the pictures themselves would
 * fit. The row's own 6dp arrangement already spaces the icons, so the gap run is
 * not content; removing it lets the flow measure the pictures, not the padding.
 */
private fun List<NovaSegment>.compactNovaPictureGaps(): List<NovaSegment> {
    val first = indexOfFirst { it is NovaSegment.Picture }
    val last = indexOfLast { it is NovaSegment.Picture }
    if (first < 0 || last <= first) return this
    return filterIndexed { index, segment ->
        index !in (first + 1)..<last || !segment.isNovaPictureGap()
    }
}

private fun NovaSegment.isNovaPictureGap(): Boolean =
    this is NovaSegment.Run && tokens.all { token ->
        token is NovaInline.Text && token.text.isNotEmpty() && token.text.all { char ->
            char.isWhitespace() ||
                char == '\u200e' || char == '\u200f' ||
                char == '\u200b' || char == '\ufeff'
        }
    }

internal fun NovaAlign.toTextAlign(): TextAlign = when (this) {
    NovaAlign.Start -> TextAlign.Start
    NovaAlign.Center -> TextAlign.Center
    NovaAlign.End -> TextAlign.End
    NovaAlign.Justify -> TextAlign.Justify
}

internal fun NovaAlign.toContentAlignment(): Alignment = when (this) {
    NovaAlign.Center -> Alignment.Center
    NovaAlign.End -> Alignment.CenterEnd
    else -> Alignment.CenterStart
}

/**
 * Synopsis and comment body leading, as a share of `bodyMedium`'s own line height.
 *
 * The paragraphs are set a touch looser than the style ships with - 22sp against the
 * default 21sp - because a wall of description needs the extra air. It is a factor
 * rather than the `22.sp` literal it used to be: the literal held the default
 * size's leading while the reader's Text size setting grew the glyphs, so at 175%
 * a 24.5sp line was drawn on a 22sp line and the paragraphs overlapped.
 */
private const val SYNOPSIS_LEADING_FACTOR = 22f / 21f
