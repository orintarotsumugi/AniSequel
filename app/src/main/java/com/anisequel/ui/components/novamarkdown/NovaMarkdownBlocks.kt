package com.anisequel.ui.components.novamarkdown

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.openExternalUrlOrCopy
import java.util.Locale

@Composable
internal fun NovaQuote(quote: NovaBlock.Quote) {
    // Dantotsu colours the profile bio's blockquote border with the profile
    // highlight; see THIRD_PARTY_NOTICES.md.
    val accent = LocalNovaProfileAccent.current ?: MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f))
            .padding(10.dp)
    ) {
        // The bar spans the quote it introduces. It was a fixed 20dp stub,
        // which on a three-line quote read as a stray dash beside the first
        // line rather than the margin of the whole block.
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(ExpressiveShapes.pill)
                .background(accent)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // AniList styles quoted text italic. The scope is inherited by the
            // nested paragraphs, so every block inside the quote reads as one.
            CompositionLocalProvider(LocalNovaItalic provides true) {
                quote.blocks.forEach { NovaBlockContent(it) }
            }
        }
    }
}

@Composable
internal fun NovaCode(code: NovaBlock.Code) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = code.code,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
internal fun NovaRule() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
internal fun NovaList(list: NovaBlock.BulletList) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        list.items.forEachIndexed { index, item ->
            Row(modifier = Modifier.fillMaxWidth()) {
                if (item.checked != null) {
                    Icon(
                        imageVector = if (item.checked) {
                            AppVectorIcons.CheckCircle
                        } else {
                            AppVectorIcons.BookmarkDone
                        },
                        contentDescription = if (item.checked) "Done" else "Not done",
                        tint = if (item.checked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(top = 3.dp)
                            .size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                } else {
                    Text(
                        text = if (list.ordered) "${list.start + index}." else "•",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.width(26.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item.blocks.forEachIndexed { blockIndex, block ->
                        val paragraph = block as? NovaBlock.Paragraph
                        if (item.checked == true && blockIndex == 0 && paragraph != null &&
                            paragraph.inlines.containsNovaImage()
                        ) {
                            // The struck-through Text below cannot hold a bitmap -
                            // it would print the alt text - so a picture in a done
                            // item flows instead, keeping the strike in its style.
                            // The picture matters more than the decoration: losing
                            // it is losing content, losing the strike is losing
                            // emphasis.
                            NovaFlowingInlines(
                                inlines = paragraph.inlines,
                                align = paragraph.align,
                                italic = LocalNovaItalic.current,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ),
                                color = MaterialTheme.colorScheme.outline
                            )
                        } else if (item.checked == true && blockIndex == 0 && paragraph != null) {
                            Text(
                                text = buildNovaAnnotatedString(
                                    paragraph.inlines,
                                    onLinkClick = { openExternalUrlOrCopy(context, it) }
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = TextDecoration.LineThrough
                                ),
                                color = MaterialTheme.colorScheme.outline,
                                // The flowing branch above passes the paragraph's
                                // alignment; this one dropped it, so a centred
                                // task item struck through left-aligned while its
                                // picture sibling stayed centred.
                                textAlign = paragraph.align.toTextAlign(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            NovaBlockContent(block)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NovaTable(table: NovaBlock.Table) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scroll)
        ) {
            Row(
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
                    )
                    .padding(vertical = 4.dp)
            ) {
                table.headers.forEach { cell ->
                    Box(
                        modifier = Modifier
                            .widthIn(min = 96.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        // A cell holding a bitmap flows like a paragraph does;
                        // the annotated Text would print its alt text instead.
                        if (cell.inlines.containsNovaImage()) {
                            NovaFlowingInlines(
                                inlines = cell.inlines,
                                align = cell.align,
                                italic = false,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Text(
                                text = buildNovaAnnotatedString(
                                    cell.inlines,
                                    onLinkClick = { openExternalUrlOrCopy(context, it) }
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = cell.align.toTextAlign()
                            )
                        }
                    }
                }
            }

            table.rows.forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier
                        .background(
                            if (rowIndex % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        )
                        .padding(vertical = 2.dp)
                ) {
                    row.forEach { cell ->
                        Box(
                            modifier = Modifier
                                .widthIn(min = 96.dp)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            if (cell.inlines.containsNovaImage()) {
                                NovaFlowingInlines(
                                    inlines = cell.inlines,
                                    align = cell.align,
                                    italic = false,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            } else {
                                Text(
                                    text = buildNovaAnnotatedString(
                                        cell.inlines,
                                        onLinkClick = { openExternalUrlOrCopy(context, it) }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = cell.align.toTextAlign()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A `~!…!~` or HTML spoiler, as a chip that opens into the full block renderer.
 *
 * ## Why the chip is centred
 *
 * It was drawn against the left edge of a full-width column, which in a bio or a
 * comment reads as the *start* of a paragraph rather than as a control over one:
 * the eye lands on it, decides it is prose, and skips the hidden block entirely.
 * Centring it makes it a button in the middle of its own line, which is the one
 * shape the renderer never uses for text.
 *
 * ## Why the chevron turns rather than swapping glyphs
 *
 * The action is already written in words ("Show spoiler" / "Hide spoiler"), so the
 * chevron is a second signal for the same fact; swapping it for a different
 * drawing mid-tap reads as a different control. It rotates in the draw phase, so
 * the turn costs no relayout while the block below it is also animating open.
 *
 * The chip is the only control and always says what the tap will do. The revealed
 * content is deliberately not a toggle: it is usually several lines with links
 * in them, and a thumb resting on the card must not hide what is being read.
 */
@Composable
internal fun NovaSpoiler(spoiler: NovaBlock.Spoiler) {
    // Keyed on the spoiler itself: unkeyed, the revealed state transferred to
    // a different document's spoiler composed at the same slot (a relation hop
    // swaps the page's content under the same call site), showing the new
    // title's spoiler without a tap. Identity is the label plus the hidden
    // blocks' structural hash; the same spoiler keeps its state across a
    // reparse because equal content hashes equal.
    var revealed by rememberSaveable("${spoiler.label}#${spoiler.blocks.hashCode()}") {
        mutableStateOf(false)
    }
    val action = if (revealed) "Hide spoiler" else "Show spoiler"
    val label = if (spoiler.label.isNullOrBlank()) {
        action
    } else {
        "$action: ${spoiler.label}"
    }
    val interactionSource = remember { MutableInteractionSource() }
    val contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    // The chevron's turn, read inside `graphicsLayer` below.
    val chevron by animateFloatAsState(
        targetValue = if (revealed) 180f else 0f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "spoiler_chevron"
    )

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        // Centred, because this is a button in prose and not the start of a line.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = ExpressiveShapes.pill,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = contentColor,
                border = BorderStroke(1.dp, contentColor.copy(alpha = if (revealed) 0.32f else 0.16f)),
                modifier = Modifier
                    .clickable(
                        interactionSource = interactionSource,
                        onClick = { revealed = !revealed }
                    )
                    .bouncyPress(pressedScale = 0.95f, interactionSource = interactionSource)
                    .testTag("nova_markdown_spoiler_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.wrapContentWidth().padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = AppVectorIcons.Visibility,
                        contentDescription = null,
                        tint = contentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = AppVectorIcons.ExpandMore,
                        contentDescription = null,
                        tint = contentColor.copy(alpha = 0.7f),
                        modifier = Modifier
                            .size(18.dp)
                            // Draw-phase: the block below is opening at the same
                            // time, and a rotation read during layout would re-measure
                            // the row on every frame of the turn.
                            .graphicsLayer { rotationZ = chevron }
                    )
                }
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
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    spoiler.blocks.forEach { NovaBlockContent(it) }
                }
            }
        }
    }
}

/**
 * One AniList entity a document linked, as a card with its artwork.
 *
 * A missing cover is a complete card: the poster frame is always reserved, with
 * the type's own icon under it, so the card does not change shape when the
 * artwork arrives and a studio - which will never have a poster - still matches
 * the row.
 */
@Composable
internal fun NovaPreview(preview: NovaBlock.Preview) {
    // As with [NovaVideo]: the card is intentionally full width, and the
    // alignment is consumed here rather than dropped, so a preview lifted
    // out of a centered paragraph ([paragraphBlocks]) stays in the justified
    // column it was written in.
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = preview.align.toContentAlignment()
    ) {
        NovaPreviewCard(preview)
    }
}

@Composable
private fun NovaPreviewCard(preview: NovaBlock.Preview) {
    val scope = LocalNovaRenderScope.current
    val context = LocalContext.current
    val cover = preview.mediaCoverKeyOrNull()?.let { scope.mediaCovers[it] }
    val entity = preview.entityPreviewKeyOrNull()?.let { scope.entityPreviews[it] }
    val title = entity?.name?.takeIf { it.isNotBlank() }
        ?: cover?.title?.takeIf { it.isNotBlank() }
        ?: preview.title
    val artUrl = entity?.imageUrl?.takeIf { it.isNotBlank() } ?: cover?.url
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .bouncyPress(interactionSource = interactionSource)
            .clickable(interactionSource = interactionSource) {
                openExternalUrlOrCopy(context, preview.url)
            }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = novaPreviewFallback(preview.type),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                artUrl?.let { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = ExpressiveShapes.pill,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Text(
                            text = preview.type.lowercase(Locale.ROOT)
                                .replaceFirstChar { it.uppercase(Locale.ROOT) },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "AniList",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Icon(
                imageVector = AppVectorIcons.OpenInNew,
                contentDescription = "Open on AniList",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun novaPreviewFallback(type: String) = when (type.uppercase(Locale.ROOT)) {
    "MANGA" -> AppVectorIcons.FavouriteManga
    "CHARACTER" -> AppVectorIcons.FavouriteCharacters
    "STAFF" -> AppVectorIcons.FavouriteStaff
    "STUDIO" -> AppVectorIcons.Studio
    "USER" -> AppVectorIcons.ProfilePerson
    else -> AppVectorIcons.FavouriteAnime
}
