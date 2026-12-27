package com.anisequel.ui.screens.nova

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.ui.ContinueRailStyle
import com.anisequel.domain.ui.NovaHomeSection
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaSurface
import com.anisequel.ui.components.rememberShimmerPhase
import com.anisequel.ui.navigation.mainBarClearance
import com.anisequel.ui.screens.recommend.MadeForYouPlaceholders
import com.anisequel.ui.theme.LocalContinueRailStyle
import com.anisequel.ui.theme.LocalHomeSequelStyle
import com.anisequel.ui.theme.LocalMadeForYouStyle
import com.anisequel.ui.theme.LocalNovaHomeSectionOrder
import com.anisequel.ui.theme.LocalShowHomeGreeting
import com.anisequel.ui.theme.LocalShowContinueRail
import com.anisequel.ui.theme.LocalShowRecommendationRail

/**
 * What the new Home draws while its first answer is in flight.
 *
 * The skeleton follows the same section order, visibility switches, selected
 * sequel style and selected recommendation style as the loaded page. The old
 * placeholder was a greeting with no vertical padding, two flat shortcut bars,
 * one anonymous rail and three identical rows; when the new Continue and
 * Arriving cards landed it described a different page and the whole shelf
 * jumped down at once. Every block here uses the real card's shell, cover
 * ratio, inset and caption reserve so the first answer replaces placeholders
 * in place.
 *
 * One shimmer clock for the whole page, and no scrolling - there is nothing to
 * scroll to yet, and a skeleton that can be dragged implies content behind it.
 */
@Composable
fun NovaHomeSkeleton(
    arrivingEnabled: Boolean = true,
    arrivingCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val phase = rememberShimmerPhase()
    val maxWidth = 640.dp
    val sectionOrder = LocalNovaHomeSectionOrder.current
    val showContinueRail = LocalShowContinueRail.current
    val showRecommendationRail = LocalShowRecommendationRail.current
    val showHomeGreeting = LocalShowHomeGreeting.current
    val sequelStyle = LocalHomeSequelStyle.current
    val madeForYouStyle = LocalMadeForYouStyle.current
    val continueStyle = LocalContinueRailStyle.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("nova_home_skeleton"),
        contentPadding = PaddingValues(top = 8.dp, bottom = mainBarClearance() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        userScrollEnabled = false
    ) {
        if (showHomeGreeting) {
            item(key = "skeleton_greeting") {
                HomeGreetingSkeleton(phase = phase, maxWidth = maxWidth)
            }
        }
        item(key = "skeleton_shortcuts") {
            HomeShortcutsSkeleton(phase = phase, maxWidth = maxWidth)
        }

        sectionOrder.forEach { section ->
            when (section) {
                NovaHomeSection.CONTINUE_WATCHING -> {
                    if (showContinueRail) {
                        item(key = "skeleton_continue") {
                            HomeContinueSkeleton(
                                phase = phase,
                                maxWidth = maxWidth,
                                style = continueStyle
                            )
                        }
                    }
                }

                NovaHomeSection.ARRIVING -> {
                    if (arrivingEnabled) {
                        item(key = "skeleton_arriving") {
                            HomeArrivingSkeleton(
                                phase = phase,
                                maxWidth = maxWidth,
                                compact = arrivingCompact
                            )
                        }
                    }
                }

                NovaHomeSection.MISSED_SEQUELS -> {
                    item(key = "skeleton_sequels_header") {
                        SkeletonSectionHeading(
                            phase = phase,
                            maxWidth = maxWidth,
                            titleWidth = 142.dp
                        )
                    }
                    item(key = "skeleton_sequels_search") {
                        HomeSearchRowSkeleton(phase = phase, maxWidth = maxWidth)
                    }
                    item(key = "skeleton_sequels_filters") {
                        HomeFilterBarSkeleton(phase = phase, maxWidth = maxWidth)
                    }
                    items(
                        count = 3,
                        key = { "skeleton_sequel_$it" }
                    ) {
                        HomeSequelSkeleton(
                            phase = phase,
                            maxWidth = maxWidth,
                            style = sequelStyle
                        )
                    }
                }

                NovaHomeSection.RECOMMENDATIONS -> {
                    if (showRecommendationRail) {
                        item(key = "skeleton_recommendations") {
                            HomeRecommendationsSkeleton(
                                phase = phase,
                                maxWidth = maxWidth,
                                style = madeForYouStyle
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeGreetingSkeleton(phase: State<Float>, maxWidth: Dp) {
    Column(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SkeletonBar(phase, Modifier.fillMaxWidth(0.58f), 34.dp, RoundedCornerShape(ExpressiveShapes.SmallCorner))
        Spacer(Modifier.height(4.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.44f), 30.dp, RoundedCornerShape(ExpressiveShapes.SmallCorner))
        Spacer(Modifier.height(8.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.86f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(6.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.62f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
    }
}

@Composable
private fun HomeShortcutsSkeleton(phase: State<Float>, maxWidth: Dp) {
    Column(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(2) {
                NovaSurface(
                    modifier = Modifier
                        .weight(1f)
                        .height(NovaShortcutHeight),
                    tonalElevation = true
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SkeletonBar(
                                    phase,
                                    Modifier.size(12.dp),
                                    12.dp,
                                    ExpressiveShapes.full
                                )
                                Spacer(Modifier.width(5.dp))
                                SkeletonBar(phase, Modifier.weight(1f), 10.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                                Spacer(Modifier.width(2.dp))
                                SkeletonBar(
                                    phase,
                                    Modifier.size(12.dp),
                                    12.dp,
                                    ExpressiveShapes.full
                                )
                            }
                            SkeletonBar(
                                phase,
                                Modifier.fillMaxWidth(0.66f),
                                16.dp,
                                RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                            )
                        }
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.35f),
                            shape = RectangleShape,
                            phase = phase
                        )
                    }
                }
            }
        }
        NovaSurface(
            modifier = Modifier
                .fillMaxWidth()
                .height(NovaOtherShortcutHeight),
            tonalElevation = false
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SkeletonBar(
                            phase,
                            Modifier.size(14.dp),
                            14.dp,
                            ExpressiveShapes.full
                        )
                        Spacer(Modifier.width(7.dp))
                        SkeletonBar(phase, Modifier.weight(1f), 10.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                        Spacer(Modifier.width(4.dp))
                        SkeletonBar(
                            phase,
                            Modifier.size(12.dp),
                            12.dp,
                            ExpressiveShapes.full
                        )
                    }
                    SkeletonBar(phase, Modifier.fillMaxWidth(0.42f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                }
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(0.33f),
                    shape = RectangleShape,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeContinueSkeleton(
    phase: State<Float>,
    maxWidth: Dp,
    style: ContinueRailStyle
) {
    Column(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
    ) {
        SkeletonSectionHeading(phase = phase, titleWidth = 140.dp)
        Spacer(Modifier.height(8.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false
        ) {
            items(count = 3, key = { "skeleton_continue_card_$it" }) {
                ContinueCardSkeleton(phase = phase, style = style)
            }
        }
    }
}

@Composable
private fun ContinueCardSkeleton(phase: State<Float>, style: ContinueRailStyle) {
    when (style) {
        ContinueRailStyle.POSTER -> PosterContinueCardSkeleton(phase)
        ContinueRailStyle.INSIDE -> InsideContinueCardSkeleton(phase)
        ContinueRailStyle.WAVE -> WaveContinueCardSkeleton(phase)
        ContinueRailStyle.CINEMA -> CinemaContinueCardSkeleton(phase)
        ContinueRailStyle.GLASS -> GlassContinueCardSkeleton(phase)
        ContinueRailStyle.SPLIT -> SplitContinueCardSkeleton(phase)
    }
}

@Composable
private fun PosterContinueCardSkeleton(phase: State<Float>) {
    // Mirrors the shipped poster-forward card: rounded cover with the episode
    // capsule, two title lines, the thin progress track and the count row.
    Column(modifier = Modifier.width(132.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
        ) {
            ShimmerBox(
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                phase = phase
            )
            ShimmerBox(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(width = 52.dp, height = 20.dp),
                shape = ExpressiveShapes.pill,
                phase = phase
            )
        }
        Spacer(Modifier.height(7.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.92f), 14.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(8.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.72f), 14.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(12.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(), 4.dp, ExpressiveShapes.full)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonBar(phase, Modifier.weight(1f), 10.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.width(4.dp))
            SkeletonBar(phase, Modifier.width(30.dp), 10.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        }
    }
}

@Composable
private fun InsideContinueCardSkeleton(phase: State<Float>) {
    // All text lives on the cover, so the placeholder does too.
    Box(
        modifier = Modifier
            .width(132.dp)
            .aspectRatio(0.70f)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
    ) {
        ShimmerBox(
            modifier = Modifier.fillMaxSize(),
            shape = RectangleShape,
            phase = phase
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            SkeletonBar(phase, Modifier.fillMaxWidth(0.34f), 8.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(5.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.86f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(5.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.62f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(8.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.46f), 9.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(7.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(), 4.dp, ExpressiveShapes.full)
        }
    }
}

@Composable
private fun WaveContinueCardSkeleton(phase: State<Float>) {
    Column(modifier = Modifier.width(236.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
        ) {
            ShimmerBox(
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                phase = phase
            )
            ShimmerBox(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(width = 52.dp, height = 20.dp),
                shape = ExpressiveShapes.pill,
                phase = phase
            )
        }
        Spacer(Modifier.height(7.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.88f), 14.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(6.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.66f), 14.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkeletonBar(phase, Modifier.weight(1f), 10.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.width(4.dp))
            SkeletonBar(phase, Modifier.width(34.dp), 10.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        }
        Spacer(Modifier.height(7.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(), 12.dp, ExpressiveShapes.pill)
    }
}

@Composable
private fun CinemaContinueCardSkeleton(phase: State<Float>) {
    Box(
        modifier = Modifier
            .width(248.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
    ) {
        ShimmerBox(
            modifier = Modifier.fillMaxSize(),
            shape = RectangleShape,
            phase = phase
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
        ) {
            SkeletonBar(phase, Modifier.fillMaxWidth(0.28f), 8.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(4.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.76f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(4.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.52f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(8.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(), 10.dp, ExpressiveShapes.pill)
        }
    }
}

@Composable
private fun GlassContinueCardSkeleton(phase: State<Float>) {
    // Mirrors the glass card: the frosted panel sits over the lower edge of a
    // portrait cover rather than hanging below it.
    Box(
        modifier = Modifier
            .width(132.dp)
            .aspectRatio(0.70f)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
    ) {
        ShimmerBox(
            modifier = Modifier.fillMaxSize(),
            shape = RectangleShape,
            phase = phase
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            SkeletonBar(phase, Modifier.fillMaxWidth(0.32f), 8.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(5.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.88f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(4.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.64f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBar(phase, Modifier.weight(1f), 9.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.width(4.dp))
                SkeletonBar(phase, Modifier.width(28.dp), 9.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            }
            Spacer(Modifier.height(7.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(), 4.dp, ExpressiveShapes.full)
        }
    }
}

@Composable
private fun SplitContinueCardSkeleton(phase: State<Float>) {
    // Mirrors the horizontal split card: portrait cover strip on the left and
    // the details column on the right, all inside one 112dp shell.
    Row(
        modifier = Modifier
            .width(252.dp)
            .height(112.dp)
            .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
    ) {
        ShimmerBox(
            modifier = Modifier
                .width(80.dp)
                .fillMaxHeight(),
            shape = RectangleShape,
            phase = phase
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            SkeletonBar(phase, Modifier.fillMaxWidth(0.34f), 8.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(5.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.90f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(4.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(0.66f), 13.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBar(phase, Modifier.weight(1f), 9.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.width(4.dp))
                SkeletonBar(phase, Modifier.width(28.dp), 9.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            }
            Spacer(Modifier.height(7.dp))
            SkeletonBar(phase, Modifier.fillMaxWidth(), 4.dp, ExpressiveShapes.full)
        }
    }
}

@Composable
private fun HomeArrivingSkeleton(
    phase: State<Float>,
    maxWidth: Dp,
    compact: Boolean
) {
    Column(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBar(phase, Modifier.width(148.dp), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.width(8.dp))
                SkeletonBar(
                    phase,
                    Modifier.size(width = 28.dp, height = 20.dp),
                    20.dp,
                    ExpressiveShapes.pill
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBar(phase, Modifier.width(86.dp), 12.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.width(4.dp))
                ShimmerBox(
                    modifier = Modifier.size(24.dp),
                    shape = CircleShape,
                    phase = phase
                )
            }
        }
        if (compact) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(3) { index ->
                    CompactArrivingRowSkeleton(
                        phase = phase,
                        titleFraction = if (index % 2 == 0) 0.68f else 0.54f
                    )
                }
            }
        } else {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                userScrollEnabled = false
            ) {
                items(count = 3, key = { "skeleton_arriving_card_$it" }) {
                    ArrivingCardSkeleton(phase)
                }
            }
        }
    }
}

@Composable
private fun ArrivingCardSkeleton(phase: State<Float>) {
    // The same poster-forward shell as ContinueCardSkeleton: the two Home rails
    // share one card geometry, so their placeholders must too.
    Column(modifier = Modifier.width(132.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
        ) {
            ShimmerBox(
                modifier = Modifier.fillMaxSize(),
                shape = RectangleShape,
                phase = phase
            )
            ShimmerBox(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(width = 54.dp, height = 20.dp),
                shape = ExpressiveShapes.pill,
                phase = phase
            )
            ShimmerBox(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .size(width = 62.dp, height = 22.dp),
                shape = ExpressiveShapes.pill,
                phase = phase
            )
        }
        Spacer(Modifier.height(7.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.92f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(8.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.72f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(4.dp))
        SkeletonBar(phase, Modifier.fillMaxWidth(0.55f), 12.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CompactArrivingRowSkeleton(phase: State<Float>, titleFraction: Float) {
    NovaSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBox(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
                phase = phase
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                SkeletonBar(
                    phase,
                    Modifier.fillMaxWidth(titleFraction),
                    14.dp,
                    RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkeletonBar(
                        phase,
                        Modifier.width(58.dp),
                        18.dp,
                        ExpressiveShapes.pill
                    )
                    SkeletonBar(
                        phase,
                        Modifier.weight(1f),
                        10.dp,
                        RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                    )
                }
            }
        }
    }
}

@Composable
private fun SkeletonSectionHeading(
    phase: State<Float>,
    maxWidth: Dp = 0.dp,
    titleWidth: Dp
) {
    val widthModifier = if (maxWidth > 0.dp) {
        Modifier.widthIn(max = maxWidth).fillMaxWidth()
    } else {
        Modifier.fillMaxWidth()
    }
    Row(
        modifier = widthModifier
            .padding(horizontal = 20.dp, vertical = 2.dp)
            .height(24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SkeletonBar(phase, Modifier.width(titleWidth), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
        Spacer(Modifier.width(8.dp))
        SkeletonBar(
            phase,
            Modifier.size(width = 26.dp, height = 20.dp),
            20.dp,
            ExpressiveShapes.pill
        )
    }
}

@Composable
private fun HomeSearchRowSkeleton(phase: State<Float>, maxWidth: Dp) {
    Row(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ShimmerBox(
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
            shape = ExpressiveShapes.pill,
            phase = phase
        )
        ShimmerBox(
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            phase = phase
        )
    }
}

@Composable
private fun HomeFilterBarSkeleton(phase: State<Float>, maxWidth: Dp) {
    Column(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(4) {
                ShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = MaterialTheme.shapes.medium,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeRecommendationsSkeleton(
    phase: State<Float>,
    maxWidth: Dp,
    style: com.anisequel.domain.ui.MadeForYouStyle
) {
    Column(
        modifier = Modifier
            .widthIn(max = maxWidth)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SkeletonBar(phase, Modifier.fillMaxWidth(0.42f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(4.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.58f), 11.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            }
            Spacer(Modifier.width(8.dp))
            SkeletonBar(phase, Modifier.width(72.dp), 14.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            Spacer(Modifier.width(12.dp))
            ShimmerBox(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                phase = phase
            )
        }
        Spacer(Modifier.height(6.dp))
        MadeForYouPlaceholders(style = style, phase = phase)
    }
}
