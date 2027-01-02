package com.anisequel.ui.screens.tier

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.anisequel.domain.tier.TierCandidate
import com.anisequel.domain.tier.TierCaptionAlign
import com.anisequel.domain.tier.TierItemBox
import com.anisequel.domain.tier.TierPosterFit
import com.anisequel.domain.tier.TierRowBox
import com.anisequel.domain.tier.TierTileCorners
import com.anisequel.domain.tier.TierTitleLength
import com.anisequel.domain.tier.TierTitlePosition
import com.anisequel.domain.tier.tierCaption
import com.anisequel.domain.tier.tierLabelInk
import com.anisequel.domain.tier.tierTileCornerRadius
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.rememberStateColor
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.theme.withLeadingFactor
import kotlin.math.roundToInt

/**
 * The things the board draws: a tier's row, a poster, the drop caret and the
 * poster under the finger.
 *
 * Split out of `TierBoard.kt` when the board's drag maths and its drawing grew
 * past the file limit together. The split is by responsibility: this file is
 * paint, the board is gestures and geometry, and a change to one rarely touches
 * the other.
 */

/**
 * A tier row's fill: its colour, mixed into the surface rather than painted over
 * it.
 *
 * The row used to be the tier colour at 0.92 alpha, which on six rows is a
 * screen of six saturated bars - legible as a *diagram* and unreadable as a
 * list of posters, because every cover sat on a different coloured field. The
 * colour is an identity, not the background: it now tints the surface, and the
 * solid colour is left to the label gutter where it is the only thing on screen.
 */
@Composable
internal fun tierRowFill(colorArgb: Long, highlighted: Boolean): Color {
    val base = if (highlighted) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    // A stronger tint while a poster is over the row: the row has to say "it
    // will land here" from under the finger that is covering half of it.
    return lerp(base, tierRowColor(colorArgb), if (highlighted) 0.26f else 0.14f)
}

/**
 * A tier's row: the solid colour gutter with its label, and a tinted body.
 *
 * The label is vertically centred for the same reason the SVG writer centres it:
 * a one-item row and a four-item row are different heights, and a top-aligned
 * label makes the short one read as a section header rather than as the same
 * control with less in it.
 *
 * The count under the label is the number the row holds. It is there because a
 * row of posters is countable by eye only up to about five, and the question
 * "how many are in S" is one people ask of their own list. [showMemberCount]
 * suppresses the number without pretending the row is empty, so the "Drop titles
 * here" hint still only appears on a genuinely empty tier.
 *
 * An empty row says "Drop titles here" instead of being a coloured void: it is
 * a drop target, and nothing else on the board announces that. The text sits
 * inside the poster area rather than in the gutter so it does not compete with
 * the label.
 *
 * The highlight animates colour and border width, never the row's size. Growing
 * a row while a tile is being dropped onto it would reflow every other tile in
 * that row under the finger holding the tile.
 */
@Composable
internal fun TierRowStrip(
    row: TierRowBox,
    labelGutter: Float,
    memberCount: Int,
    highlighted: Boolean,
    showMemberCount: Boolean = true
) {
    val tierColor = tierRowColor(row.colorArgb)
    // Not white at every colour. The gutter is the tier's own colour, and on a
    // light one - amber, gold, the grey, or any pale custom pick - white text is
    // 1.6:1 against its own background and the label is a rumour. The ink is
    // chosen by contrast in the domain so the exporters, which draw the same
    // gutter, choose the same one.
    val labelInk = tierRowColor(tierLabelInk(row.colorArgb))
    val shape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
    // At the 35% floor the gutter is under 20dp wide. A titleMedium label in it
    // is clipped to a few pixels of a letter, and the count underneath it has
    // nowhere to go. The row still has to say which tier it is, so the label
    // drops to the smallest style and the count is omitted rather than drawn
    // half outside the row.
    val compact = labelGutter < 44f

    val fill = rememberStateColor(
        active = highlighted,
        whenInactive = tierRowFill(row.colorArgb, false),
        whenActive = tierRowFill(row.colorArgb, true),
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_row_fill"
    )
    val borderColor = rememberStateColor(
        active = highlighted,
        whenInactive = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        whenActive = tierColor,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "tier_row_border"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (highlighted) 2.dp else 1.dp,
        animationSpec = ExpressiveMotion.FastSpatialDp,
        label = "tier_row_border_width"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(fill)
            .border(borderWidth, borderColor, shape)
    ) {
        Box(
            modifier = Modifier
                .width(labelGutter.dp)
                .fillMaxHeight()
                .background(tierColor),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                Text(
                    text = row.label,
                    style = if (compact) {
                        MaterialTheme.typography.labelSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = labelInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showMemberCount && memberCount > 0 && !compact) {
                    Text(
                        text = memberCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        // Full ink, not 0.82 of it: the count is lighter because it
                        // is smaller, and at 82% violet and indigo fell back under
                        // the 4.5:1 floor that the ink was chosen to clear. The
                        // alpha was the same mistake in miniature that the ink fix
                        // exists for.
                        color = labelInk,
                        maxLines = 1
                    )
                }
            }
        }

        if (memberCount == 0) {
            Text(
                text = "Drop titles here",
                style = if (compact) {
                    MaterialTheme.typography.labelSmall
                } else {
                    MaterialTheme.typography.labelMedium
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = (labelGutter + 14f).dp, end = 12.dp)
            )
        }
    }
}

/**
 * The bar that shows where a dropped tile will land.
 *
 * The row highlight says *which* row; this says *where in it*, which is the
 * difference the positional drop introduced - dropping onto the third poster now
 * means "third", and without a mark at that seam the tile would appear somewhere
 * in the row with nothing having said where. It is a capsule rather than a
 * rectangle for the same reason every other bar in this app is: `toShape()` on a
 * stretched polygon draws an ellipse.
 *
 * It blooms in rather than appearing fully formed. The mark is only on screen for
 * the length of one drag, and a hard cut at a new x position reads as the layout
 * jumping; a short spring from nothing reads as the mark arriving where the finger
 * went. The animation is read in the draw phase, so a moving caret never
 * recomposes the board underneath it.
 */
@Composable
internal fun TierDropCaret() {
    val bloom = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        bloom.animateTo(1f, ExpressiveMotion.FastSpatial)
    }
    // One shape for both the layer's shadow and the clip: two capsules that match
    // now could drift apart, and a shadow whose shape is not the drawn shape shows
    // as a halo on only the corners.
    val caretShape = remember { RoundedCornerShape(percent = 50) }
    val fill = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = bloom.value
                scaleY = 0.55f + 0.45f * bloom.value
                alpha = bloom.value.coerceIn(0f, 1f)
                // Lifted off the artwork the way the carried ghost is, so the mark
                // reads as sitting above the row rather than being a notch in it.
                shadowElevation = 3.dp.toPx()
                shape = caretShape
            }
            .clip(caretShape)
            .background(Brush.verticalGradient(fill))
            .testTag("tier_drop_caret")
    )
}

/**
 * One poster, its caption, and - when there is one - its AniList score.
 *
 * The caption sits *under* the poster by default. `FavouriteMediaRow` records why
 * this app already tried the other way: AniList covers carry the series' own
 * typography, frequently vertical and running to the edges, and a caption over
 * that is unreadable. The board's display options offer the other placement
 * anyway, because a wall of covers with no names is a memory test; when it is on,
 * the name is drawn over a scrim that fades into the artwork rather than over the
 * cover's own lettering. The score badge moves to the opposite corner in that
 * case, so the two never overlap.
 *
 * The score badge otherwise stays on the cover because a two-digit number in the
 * top-start corner lands on padding that is empty on almost every poster, which is
 * the same reason the Library page's progress badge survives in the same corner.
 *
 * `defaultMinSize` is deliberately absent here. Every tile is measured with
 * `Constraints.fixed` at `itemWidth`, which is already above 48dp, so a minimum
 * would be a no-op that reads like a guarantee it is not enforcing - the real
 * floor is `ScreenTierOptions.itemWidth`, and it is the thing to change if it
 * ever needs to move.
 *
 * ## The corner is a share of the tile, not a constant
 *
 * The shape used to be a 12dp `RoundedCornerShape` at every zoom. At 100% that is
 * a rounded square; at the 35% floor the tile is 25dp wide and the same 12dp
 * radius is very nearly half its width, so the overview was a grid of circles -
 * the covers looked "peeled". [tierTileCornerRadius] scales the radius with the
 * drawn tile so it stays a square with a softened corner at every zoom.
 *
 * [enabled] is the board's lock. With it false the tile is drawn but nothing is
 * installed to press: drag and tap are both edits, and a locked board is for
 * looking, not for ranking.
 */
@Composable
internal fun TierPosterTile(
    candidate: TierCandidate?,
    width: Float,
    posterHeight: Float,
    captionHeight: Float,
    showTitle: Boolean,
    titlePosition: TierTitlePosition,
    titleLength: TierTitleLength,
    onTap: () -> Unit,
    enabled: Boolean = true,
    showScores: Boolean = true,
    posterFit: TierPosterFit = TierPosterFit.CROP,
    captionAlign: TierCaptionAlign = TierCaptionAlign.CENTER,
    tileCorners: TierTileCorners = TierTileCorners.ROUNDED,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    // The same caption the exports draw, cut to the same length. It used to be
    // the raw title here and a 22-character `truncate` in the SVG writer, so the
    // one renderer that was not the screen chose how much of a name fitted.
    val caption = remember(candidate?.title, titleLength) {
        candidate?.title?.let { tierCaption(it, titleLength) }.orEmpty()
    }
    val placeholder = rememberVectorPainter(AppVectorIcons.List)
    val shape = remember(width, tileCorners) {
        RoundedCornerShape(tierTileCornerRadius(width, tileCorners).dp)
    }
    // The decode size, not the drawn size. See [rememberTierCoverRequest].
    val coverRequest = rememberTierCoverRequest(candidate?.coverUrl, width, posterHeight)
    val titleOnCover = showTitle && titlePosition == TierTitlePosition.ON_COVER
    val titleUnderCover = showTitle && titlePosition == TierTitlePosition.UNDER_COVER
    // The floor is 25dp a tile, and text does not scale with the board. A
    // 10sp score badge on a 25dp poster is a black blob across the artwork, and
    // an 11sp caption in a band the layout has already closed is invisible
    // anyway. Both are dropped at the same threshold that closes the caption
    // band, so the two decisions cannot disagree by a pixel.
    val compact = width < ScreenTierOptions.itemWidth * TIER_CAPTION_MIN_ZOOM

    Column(
        modifier = modifier
            .width(width.dp)
            // Before the clickable, sharing one source: sharing is what cancels
            // the press spring the moment the gesture turns into a scroll instead
            // of leaving the tile squashed under a finger that is scrolling.
            //
            // Neither is installed while the board is locked. A press spring on a
            // tile that cannot be pressed is a promise the screen does not keep.
            .then(
                if (enabled) {
                    Modifier
                        .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
                        .clickable(interactionSource = interactionSource, onClick = onTap)
                } else {
                    Modifier
                }
            )
            .testTag("tier_tile")
    ) {
        Box(
            modifier = Modifier
                .width(width.dp)
                .height(posterHeight.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            AsyncImage(
                model = coverRequest,
                contentDescription = candidate?.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = if (posterFit == TierPosterFit.FIT) {
                    ContentScale.Fit
                } else {
                    ContentScale.Crop
                },
                placeholder = placeholder,
                error = placeholder,
                fallback = placeholder
            )

            // AniList answers 0 as readily as null for "nobody has scored this",
            // and a badge reading "0" claims a title is terrible rather than
            // unrated.
            TierTileScoreBadge(
                score = candidate?.averageScore,
                showScores = showScores,
                compact = compact,
                titleOnCover = titleOnCover
            )

            if (titleOnCover && !compact) {
                TierTileOnCoverTitle(caption = caption, captionAlign = captionAlign)
            }
        }

        if (titleUnderCover && !compact) {
            TierTileUnderCoverCaption(
                caption = caption,
                captionAlign = captionAlign,
                width = width,
                captionHeight = captionHeight
            )
        }
    }
}

@Composable
private fun BoxScope.TierTileScoreBadge(
    score: Int?,
    showScores: Boolean,
    compact: Boolean,
    titleOnCover: Boolean
) {
    if (!showScores || compact || score == null || score <= 0) return
    Text(
        text = score.toString(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        modifier = Modifier
            // With the name across the top, the score moves to the
            // bottom: two badges in one corner would overlap, and the
            // name is the thing being read.
            .align(if (titleOnCover) Alignment.BottomStart else Alignment.TopStart)
            .padding(5.dp)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.66f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

@Composable
private fun BoxScope.TierTileOnCoverTitle(
    caption: String,
    captionAlign: TierCaptionAlign
) {
    // A scrim rather than a solid strip: covers are art, and a band of
    // paint across the top of every one turns a board into a table.
    // The gradient fades into the artwork so the title has a readable
    // background without a visible edge.
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = 0.78f),
                        Color.Transparent
                    )
                )
            )
            .padding(horizontal = 5.dp, vertical = 5.dp)
    ) {
        Text(
            text = caption,
            style = MaterialTheme.typography.labelSmall
                .withLeadingFactor(COVER_TITLE_LEADING_FACTOR),
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (captionAlign == TierCaptionAlign.START) {
                TextAlign.Start
            } else {
                TextAlign.Center
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tier_tile_title_on_cover")
        )
    }
}

@Composable
private fun TierTileUnderCoverCaption(
    caption: String,
    captionAlign: TierCaptionAlign,
    width: Float,
    captionHeight: Float
) {
    Spacer(modifier = Modifier.height(2.dp))

    Text(
        text = caption,
        // A tighter line height than `labelSmall` ships with: two lines
        // have to fit the band the layout reserved, and a clipped second
        // line reads as a missing title rather than as a long one.
        style = MaterialTheme.typography.labelSmall
            .withLeadingFactor(TITLE_BAND_LEADING_FACTOR),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = if (captionAlign == TierCaptionAlign.START) {
            TextAlign.Start
        } else {
            TextAlign.Center
        },
        modifier = Modifier
            .width(width.dp)
            .height((captionHeight - 2f).dp)
            // Same inset the PNG and SVG exporters leave for a left-
            // aligned caption, so all three start on the same edge.
            .padding(horizontal = 3.dp)
    )
}

/**
 * The poster under the finger, lifted clear of the board.
 *
 * Both the translation and the lift are read inside `graphicsLayer`, so a drag
 * invalidates the draw pass alone. Offsetting the node during layout instead would
 * re-measure and re-place the whole board on every pointer move, which is what
 * makes a drag inside a scrolling list stutter.
 *
 * Drawn as a sibling *after* `TierGeometry` so it lands on top. A `Layout` draws
 * its children in the order it emitted them and has no z-index, so the only way to
 * put the dragged tile above the row it is hovering over is not to emit it there.
 *
 * The dimensions handed in are already multiplied by `zoom`: the ghost has to be
 * the same size on screen as the slot it came out of, or releasing it lands the
 * finger on a different part of the tile than the one they picked up.
 *
 * [scrollShift] is the second half of that promise. The board moves when
 * auto-scroll runs and the finger does not, so a ghost translated by the drag
 * alone would slide away from the finger by exactly the distance the list had
 * scrolled - at the moment the person is dragging the furthest and can see the
 * least.
 */
@Composable
internal fun TierDragGhost(
    box: TierItemBox,
    candidate: TierCandidate?,
    zoom: Float,
    posterHeight: Float,
    captionHeight: Float,
    showTitle: Boolean,
    titlePosition: TierTitlePosition,
    titleLength: TierTitleLength,
    travel: State<Offset>,
    scrollShift: () -> Float,
    showScores: Boolean = true,
    posterFit: TierPosterFit = TierPosterFit.CROP,
    captionAlign: TierCaptionAlign = TierCaptionAlign.CENTER,
    tileCorners: TierTileCorners = TierTileCorners.ROUNDED
) {
    // A lift, not a size change: the ghost grows a little as it is picked up,
    // which is what separates "carrying this" from "the tile is still there".
    //
    // This was `animateFloatAsState(targetValue = 1.08f)`, which is a no-op: an
    // animation whose target never changes is *created* at that target on the
    // first composition, so the ghost appeared already grown and did not pop at
    // all. An `Animatable` has a starting value to animate *from*, so the lift
    // runs once when the ghost enters the composition.
    val lift = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        lift.animateTo(1.08f, ExpressiveMotion.BouncySpatial)
    }
    // The same corner the tile it came from draws. A fixed radius here would keep
    // the shadow round while the artwork inside it has become a square, which
    // shows up as a pale halo at the corners of a zoomed-out ghost.
    val ghostShape = remember(box.width, zoom, tileCorners) {
        RoundedCornerShape(tierTileCornerRadius(box.width * zoom, tileCorners).dp)
    }

    TierPosterTile(
        candidate = candidate,
        width = box.width * zoom,
        posterHeight = posterHeight,
        captionHeight = captionHeight,
        showTitle = showTitle,
        titlePosition = titlePosition,
        titleLength = titleLength,
        showScores = showScores,
        posterFit = posterFit,
        captionAlign = captionAlign,
        tileCorners = tileCorners,
        onTap = {},
        // The ghost is a picture of the finger's cargo, not a control. A
        // clickable here would answer taps meant for the board underneath it.
        enabled = false,
        modifier = Modifier
            .offset(x = (box.x * zoom).dp, y = (box.y * zoom).dp)
            // `travel.value` is read *inside* the layer block, which is what keeps
            // a pointer move down to a draw invalidation instead of a rebuild of
            // this modifier chain every frame. The shadow is what separates the
            // carried tile from the row it is over; without it the ghost is the
            // same flat rectangle as the tile it left behind.
            .graphicsLayer {
                translationX = travel.value.x
                translationY = travel.value.y + scrollShift()
                scaleX = lift.value
                scaleY = lift.value
                // dp, not a bare px value - see the tray ghost's copy of this note.
                shadowElevation = 8.dp.toPx()
                shape = ghostShape
            }
            .testTag("tier_drag_ghost")
    )
}

/**
 * The two title leadings in a tier tile, as shares of `labelSmall`'s own line height.
 *
 * Both used to be absolute - 13sp and 14sp against the style's default 15sp - which
 * is right for two lines of 11sp text and wrong for two lines of the 19.25sp text a
 * 175% reading size produces: the lines collided inside the band that was reserved
 * for them. As factors they keep the design at 100% and grow with the text.
 */
/**
 * A cover request decoded at the size the tile is drawn, on the shared decode ladder.
 *
 * Passing a bare URL let Coil decode the full-size cover for a 64dp tray tile or a
 * 92dp search cell, and every surface built its own request with its own idea of
 * what size to ask for. One builder means the ladder, the crossfade and the memory
 * cache key cannot drift apart between the board, the tray, search and the sheets.
 *
 * The request is keyed on the *pixel* pair rather than on the continuous dp size:
 * the ladder is what keeps it stable, and keying on dp would rebuild an equal
 * request every frame of a pinch for no change in what is asked for.
 */
@Composable
internal fun rememberTierCoverRequest(
    coverUrl: String?,
    widthDp: Float,
    heightDp: Float
): ImageRequest? {
    val density = LocalDensity.current.density
    val decodeWidth = remember(widthDp, density) {
        tierCoverDecodePx((widthDp * density).roundToInt())
    }
    val decodeHeight = remember(heightDp, density) {
        tierCoverDecodePx((heightDp * density).roundToInt())
    }
    val context = LocalContext.current
    return remember(coverUrl, context, decodeWidth, decodeHeight) {
        coverUrl?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(decodeWidth, decodeHeight)
                .crossfade(TIER_COVER_CROSSFADE_MS)
                .build()
        }
    }
}

/** Short enough that a fling never waits on a cover fading in. */
private const val TIER_COVER_CROSSFADE_MS = 180

private const val COVER_TITLE_LEADING_FACTOR = 13f / 15f

private const val TITLE_BAND_LEADING_FACTOR = 14f / 15f
