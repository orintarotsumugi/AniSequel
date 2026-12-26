package com.anisequel.ui.screens.nova

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.navigation.mainBarClearance

/** The shape of the results that are on the wire, drawn with the app's shimmer. */
@Composable
internal fun SearchSkeleton() {
    // One clock for this screen. The skeleton used to put a Material loading
    // indicator above the shimmering cards, so a wait that is already animated ran
    // two independent loops and the smaller one was the only thing moving. The
    // shimmer is the state; the spinner above it said the same thing twice.
    val phase = rememberShimmerPhase()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
            .fillMaxSize()
            .testTag("nova_search_skeleton"),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 6.dp,
            bottom = mainBarClearance() + 20.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false
    ) {
        item(
            key = "search_skeleton_summary",
            span = { GridItemSpan(maxLineSpan) },
            contentType = "search_summary"
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(14.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.34f)
                            .height(10.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                }
            }
        }
        items(count = 6, key = { "search_skeleton_$it" }, contentType = { "search_skeleton" }) {
            NovaSurface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = true,
                shape = RoundedCornerShape(ExpressiveShapes.MediumCorner)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.68f)
                    ) {
                        ShimmerBox(
                            modifier = Modifier.fillMaxSize(),
                            shape = RectangleShape,
                            phase = phase
                        )
                        // The type badge the loaded card pins to the cover's
                        // top-start corner.
                        ShimmerBox(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(7.dp)
                                .size(width = 44.dp, height = 20.dp),
                            shape = ExpressiveShapes.pill,
                            phase = phase
                        )
                    }
                    // Same fixed 108dp caption block as SearchResultCard, so
                    // every tile keeps the exact height of the card it becomes.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(108.dp)
                            .padding(horizontal = 9.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.9f)
                                .height(14.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(14.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.48f)
                                .height(10.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                    }
                }
            }
        }
    }
}

