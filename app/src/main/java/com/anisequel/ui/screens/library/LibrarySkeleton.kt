package com.anisequel.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.card.CardDesign
import com.anisequel.domain.card.CardTitlePlacement
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.card.metaCornerFor
import com.anisequel.domain.card.scoreCornerOf
import com.anisequel.domain.ui.LibraryViewMode
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.cards.LocalCardDesign
import com.anisequel.ui.components.cards.LocalMediaCardStyle
import com.anisequel.ui.components.cards.toAlignment
import com.anisequel.ui.components.cards.cardTitleMotion
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.navigation.mainBarClearance

/**
 * The Library's waiting body, shared by the new page and the legacy loading
 * shell so the two can never describe different layouts.
 *
 * Every arm follows the loaded view mode's real geometry: rounded rows with
 * their cover and caption reserves, the Table header and score column, Grouped
 * status headings, the card design's cover ratio and caption switches, and
 * Mosaic's repeating full-width hero cells. The old resolving skeleton drew two
 * stray pills at the top, flat rows without surfaces, a flat Mosaic grid and a
 * single hero above it, so the first real frame reflowed the whole page.
 */
@Composable
internal fun LibraryBodySkeleton(
    viewMode: LibraryViewMode,
    modifier: Modifier = Modifier,
    startPadding: Dp = 16.dp,
    topPadding: Dp = 4.dp,
    bottomPadding: Dp = mainBarClearance() + 20.dp
) {
    val phase = rememberShimmerPhase()
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("library_loading_grid")
    ) {
        // The grid's content padding is what libraryColumns subtracts, so the
        // skeleton passes the same inset instead of assuming the page's 32dp -
        // LibraryLoadingView already sits inside a 16dp-padded column and passes
        // startPadding = 0, where subtracting 32dp again narrowed it early.
        val columns = libraryColumns(
            mode = viewMode,
            width = maxWidth,
            horizontalPadding = startPadding * 2f
        )
        val padding = PaddingValues(
            start = startPadding,
            end = startPadding,
            top = topPadding,
            bottom = bottomPadding
        )
        when (viewMode) {
            LibraryViewMode.LIST -> LibraryListSkeleton(
                phase = phase,
                padding = padding
            )

            LibraryViewMode.TABLE -> LibraryTableSkeleton(
                phase = phase,
                padding = padding
            )

            LibraryViewMode.GROUPED -> LibraryGroupedSkeleton(
                phase = phase,
                padding = padding
            )

            else -> LibraryGridSkeleton(
                phase = phase,
                viewMode = viewMode,
                columns = columns,
                padding = padding
            )
        }
    }
}

@Composable
private fun LibraryListSkeleton(
    phase: State<Float>,
    padding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false
    ) {
        items(count = 7, key = { "library_list_skeleton_$it" }) { index ->
            NovaLibraryRowSkeleton(
                phase = phase,
                index = index
            )
        }
    }
}

@Composable
private fun LibraryTableSkeleton(
    phase: State<Float>,
    padding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        userScrollEnabled = false
    ) {
        item(key = "library_table_header_skeleton") {
            LibraryTableHeaderSkeleton(phase)
        }
        items(count = 7, key = { "library_table_skeleton_$it" }) { index ->
            LibraryTableRowSkeleton(phase = phase, index = index)
        }
    }
}

@Composable
private fun LibraryGroupedSkeleton(
    phase: State<Float>,
    padding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        userScrollEnabled = false
    ) {
        item(key = "library_group_0") {
            LibraryGroupHeadingSkeleton(phase = phase, labelWidth = 96.dp)
        }
        items(count = 3, key = { "library_group_0_row_$it" }) { index ->
            NovaLibraryRowSkeleton(phase = phase, index = index)
        }
        item(key = "library_group_1") {
            LibraryGroupHeadingSkeleton(phase = phase, labelWidth = 82.dp)
        }
        items(count = 2, key = { "library_group_1_row_$it" }) { index ->
            NovaLibraryRowSkeleton(phase = phase, index = index + 3)
        }
    }
}

@Composable
private fun NovaLibraryRowSkeleton(
    phase: State<Float>,
    index: Int
) {
    NovaSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShimmerBox(
                modifier = Modifier.size(width = 48.dp, height = 68.dp),
                shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
                phase = phase
            )
            Column(modifier = Modifier.weight(1f)) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(if (index % 2 == 0) 0.78f else 0.58f)
                        .height(14.dp),
                    shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                    phase = phase
                )
                Spacer(Modifier.height(5.dp))
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.48f)
                        .height(12.dp),
                    shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                    phase = phase
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShimmerBox(
                        modifier = Modifier.size(width = 58.dp, height = 18.dp),
                        shape = MaterialTheme.shapes.extraSmall,
                        phase = phase
                    )
                    ShimmerBox(
                        modifier = Modifier
                            .width(40.dp)
                            .height(10.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                }
                if (index % 3 == 0) {
                    Spacer(Modifier.height(6.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                }
            }
            if (index % 2 == 0) {
                ShimmerBox(
                    modifier = Modifier.size(width = 42.dp, height = 24.dp),
                    shape = ExpressiveShapes.pill,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun LibraryTableHeaderSkeleton(phase: State<Float>) {
    val showScores = LocalCardDesign.current.showScores
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(Modifier.width(40.dp))
        ShimmerBox(
            modifier = Modifier
                .weight(1f)
                .height(12.dp),
            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
            phase = phase
        )
        Box(
            modifier = Modifier.width(64.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            ShimmerBox(
                modifier = Modifier
                    .width(40.dp)
                    .height(10.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
        }
        if (showScores) {
            Box(
                modifier = Modifier.width(44.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .width(28.dp)
                        .height(10.dp),
                    shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun LibraryTableRowSkeleton(
    phase: State<Float>,
    index: Int
) {
    val showScores = LocalCardDesign.current.showScores
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ShimmerBox(
            modifier = Modifier.size(width = 40.dp, height = 56.dp),
            shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
            phase = phase
        )
        Column(modifier = Modifier.weight(1f)) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(if (index % 3 == 0) 0.82f else 0.62f)
                    .height(14.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
            Spacer(Modifier.height(4.dp))
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.54f)
                    .height(12.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
            Spacer(Modifier.height(4.dp))
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.44f)
                    .height(10.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
        }
        Box(
            modifier = Modifier.width(64.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            ShimmerBox(
                modifier = Modifier
                    .width(38.dp)
                    .height(12.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
        }
        if (showScores) {
            Box(
                modifier = Modifier.width(44.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .width(28.dp)
                        .height(12.dp),
                    shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun LibraryGroupHeadingSkeleton(
    phase: State<Float>,
    labelWidth: Dp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ShimmerBox(
            modifier = Modifier
                .width(labelWidth)
                .height(14.dp),
            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
            phase = phase
        )
        ShimmerBox(
            modifier = Modifier.size(width = 28.dp, height = 20.dp),
            shape = ExpressiveShapes.pill,
            phase = phase
        )
    }
}

@Composable
private fun LibraryGridSkeleton(
    phase: State<Float>,
    viewMode: LibraryViewMode,
    columns: Int,
    padding: PaddingValues
) {
    val design = LocalCardDesign.current
    val showCaptions = viewMode.showsCaption && design.printsText
    val titleAnimates = cardTitleMotion(design).animates
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        if (viewMode == LibraryViewMode.GROUPED_COVERS) {
            item(
                key = "library_group_covers_0",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                LibraryGroupHeadingSkeleton(phase = phase, labelWidth = 96.dp)
            }
            items(count = columns * 2, key = { "library_group_covers_0_$it" }) { index ->
                LibraryPosterSkeleton(
                    phase = phase,
                    viewMode = viewMode,
                    design = design,
                    showCaptions = showCaptions,
                    titleAnimates = titleAnimates,
                    hero = false,
                    index = index
                )
            }
            item(
                key = "library_group_covers_1",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                LibraryGroupHeadingSkeleton(phase = phase, labelWidth = 82.dp)
            }
            items(count = columns * 2, key = { "library_group_covers_1_$it" }) { index ->
                LibraryPosterSkeleton(
                    phase = phase,
                    viewMode = viewMode,
                    design = design,
                    showCaptions = showCaptions,
                    titleAnimates = titleAnimates,
                    hero = false,
                    index = index + columns
                )
            }
        } else {
            val count = if (viewMode == LibraryViewMode.MOSAIC) 8 else columns * 3
            items(
                count = count,
                key = { "library_poster_skeleton_$it" },
                span = { index ->
                    if (viewMode == LibraryViewMode.MOSAIC && index % MOSAIC_HERO_EVERY == 0) {
                        GridItemSpan(maxLineSpan)
                    } else {
                        GridItemSpan(1)
                    }
                }
            ) { index ->
                val hero = viewMode == LibraryViewMode.MOSAIC && index % MOSAIC_HERO_EVERY == 0
                LibraryPosterSkeleton(
                    phase = phase,
                    viewMode = viewMode,
                    design = design,
                    showCaptions = showCaptions,
                    titleAnimates = titleAnimates,
                    hero = hero,
                    index = index
                )
            }
        }
    }
}

@Composable
private fun LibraryPosterSkeleton(
    phase: State<Float>,
    viewMode: LibraryViewMode,
    design: CardDesign,
    showCaptions: Boolean,
    titleAnimates: Boolean,
    hero: Boolean,
    index: Int
) {
    val style = LocalMediaCardStyle.current
    val large = viewMode == LibraryViewMode.CARDS || hero || viewMode.usesWideStill
    val aspect = posterAspectRatio(hero, viewMode.usesWideStill, large, design)
    val coverShape = RoundedCornerShape(design.cornerRadius.dp)
    val titleShown = showCaptions && design.showTitles
    val titleOverlaid = titleShown && style.titlePlacement == CardTitlePlacement.OVERLAY_BOTTOM
    val titleHidden = !titleShown || style.titlePlacement == CardTitlePlacement.HIDDEN
    Column(modifier = Modifier.fillMaxWidth()) {
        LibraryPosterCoverSkeleton(
            phase = phase,
            aspect = aspect,
            coverShape = coverShape,
            design = design,
            style = style,
            titleOverlaid = titleOverlaid
        )
        if (!titleOverlaid && !titleHidden) {
            Spacer(Modifier.height(5.dp))
            LibraryPosterTitleSkeleton(
                phase = phase,
                large = large,
                titleAnimates = titleAnimates,
                index = index
            )
        }
        // The score follows the same owner as MediaPosterCell: a poster badge is
        // drawn in the cover, and only a body score reserves a line under the title.
        if (design.showScores && scoreCornerOf(style) == null && !titleHidden) {
            Spacer(Modifier.height(if (titleOverlaid) 6.dp else 1.dp))
            ShimmerBox(
                modifier = Modifier
                    .width(42.dp)
                    .height(10.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
        }
        if (showCaptions && large && style.titlePlacement != CardTitlePlacement.HIDDEN) {
            Spacer(Modifier.height(3.dp))
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth(0.54f)
                    .height(10.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
        }
    }
}

@Composable
private fun LibraryPosterCoverSkeleton(
    phase: State<Float>,
    aspect: Float,
    coverShape: Shape,
    design: CardDesign,
    style: MediaCardStyle,
    titleOverlaid: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
    ) {
        ShimmerBox(
            modifier = Modifier.fillMaxSize(),
            shape = coverShape,
            phase = phase
        )
        if (design.showScores) {
            scoreCornerOf(style)?.let { corner ->
                ShimmerBox(
                    modifier = Modifier
                        .align(corner.toAlignment())
                        .padding(5.dp)
                        .size(width = 34.dp, height = 16.dp),
                    shape = ExpressiveShapes.pill,
                    phase = phase
                )
            }
        }
        if (titleOverlaid) {
            ShimmerBox(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .fillMaxWidth(0.72f)
                    .height(12.dp),
                shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                phase = phase
            )
        }
        ShimmerBox(
            modifier = Modifier
                .align(metaCornerFor(style).toAlignment())
                .padding(5.dp)
                .size(width = 38.dp, height = 18.dp),
            shape = ExpressiveShapes.pill,
            phase = phase
        )
    }
}

@Composable
private fun LibraryPosterTitleSkeleton(
    phase: State<Float>,
    large: Boolean,
    titleAnimates: Boolean,
    index: Int
) {
    val titleHeight = if (large) 14.dp else 12.dp
    ShimmerBox(
        modifier = Modifier
            .fillMaxWidth(if (index % 3 == 0) 0.84f else 0.66f)
            .height(titleHeight),
        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
        phase = phase
    )
    if (!titleAnimates) {
        Spacer(Modifier.height(4.dp))
        ShimmerBox(
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .height(titleHeight),
            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
            phase = phase
        )
    }
}
