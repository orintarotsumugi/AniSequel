package com.anisequel.ui.screens.nova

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.ui.HomeSequelStyle
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.nova.NovaSurface

/**
 * The skeleton for one missed-sequel row, in the shape of the style the reader
 * chose.
 *
 * Each style is a different card, so one placeholder described a page the reader
 * was not about to see: a Spotlight is a 1.6:1 still with an action strip, a
 * Shelf is a row with an 82x110 cover, and a Polaroid is a print inside a paper
 * frame. The skeleton follows the same geometry as the real card so the first
 * answer replaces placeholders in place instead of moving the list.
 */
@Composable
internal fun HomeSequelSkeleton(
    phase: State<Float>,
    maxWidth: Dp,
    style: HomeSequelStyle
) {
    val modifier = Modifier
        .widthIn(max = maxWidth)
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
    when (style) {
        HomeSequelStyle.ROWS -> HomeSequelRowSkeleton(phase, modifier)
        HomeSequelStyle.SHELF -> HomeSequelShelfSkeleton(phase, modifier)
        HomeSequelStyle.TICKET -> HomeSequelTicketSkeleton(phase, modifier)
        HomeSequelStyle.CARDS -> HomeSequelCardSkeleton(phase, modifier)
        HomeSequelStyle.POLAROID -> HomeSequelPolaroidSkeleton(phase, modifier)
        HomeSequelStyle.BANNER -> HomeSequelBannerSkeleton(phase, modifier)
        HomeSequelStyle.DECK -> HomeSequelDeckSkeleton(phase, modifier)
        HomeSequelStyle.FILMSTRIP -> HomeSequelFilmstripSkeleton(phase, modifier)
        HomeSequelStyle.SPOTLIGHT -> HomeSequelSpotlightSkeleton(phase, modifier)
    }
}

@Composable
private fun HomeSequelRowSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        tonalElevation = true
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShimmerBox(
                modifier = Modifier.size(width = 62.dp, height = 92.dp),
                shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
                phase = phase
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBar(
                        phase,
                        Modifier.weight(1f),
                        11.dp,
                        RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                    )
                    Spacer(Modifier.width(4.dp))
                    ShimmerBox(
                        modifier = Modifier.size(width = 40.dp, height = 18.dp),
                        shape = ExpressiveShapes.pill,
                        phase = phase
                    )
                    Spacer(Modifier.width(4.dp))
                    ShimmerBox(
                        modifier = Modifier.size(28.dp),
                        shape = MaterialTheme.shapes.extraLarge,
                        phase = phase
                    )
                }
                SkeletonBar(phase, Modifier.fillMaxWidth(0.9f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(8.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.64f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(2.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.5f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(8.dp))
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeSequelShelfSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBox(
                modifier = Modifier.size(width = 82.dp, height = 110.dp),
                shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
                phase = phase
            )
            Column(modifier = Modifier.weight(1f)) {
                SkeletonBar(phase, Modifier.fillMaxWidth(0.42f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(4.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.9f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(8.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.64f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(6.dp))
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
            ShimmerBox(
                modifier = Modifier.size(48.dp),
                shape = MaterialTheme.shapes.extraLarge,
                phase = phase
            )
        }
    }
}

@Composable
private fun HomeSequelTicketSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        shape = RoundedCornerShape(ExpressiveShapes.LargeCorner),
        tonalElevation = true
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            ShimmerBox(
                modifier = Modifier
                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                    .size(width = 76.dp, height = 108.dp),
                shape = RoundedCornerShape(ExpressiveShapes.SmallCorner),
                phase = phase
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, top = 14.dp, bottom = 12.dp)
            ) {
                SkeletonBar(phase, Modifier.fillMaxWidth(0.42f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(5.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.9f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(8.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.64f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(10.dp))
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
            Box(
                modifier = Modifier
                    .width(TicketStubWidth)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                ShimmerBox(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeSequelCardSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        tonalElevation = true
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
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
                        .size(width = 64.dp, height = 20.dp),
                    shape = ExpressiveShapes.pill,
                    phase = phase
                )
                ShimmerBox(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(30.dp),
                    shape = CircleShape,
                    phase = phase
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp)
            ) {
                SkeletonBar(phase, Modifier.fillMaxWidth(0.86f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(8.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.55f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(3.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.5f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                Spacer(Modifier.height(10.dp))
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeSequelPolaroidSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
        tonalElevation = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                    .padding(8.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.76f),
                    shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                    phase = phase
                )
                Spacer(Modifier.height(10.dp))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.8f), 20.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.5f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
            }
            Spacer(Modifier.height(10.dp))
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = MaterialTheme.shapes.extraLarge,
                phase = phase
            )
        }
    }
}

@Composable
private fun HomeSequelBannerSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
        tonalElevation = true
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 190.dp)
        ) {
            ShimmerBox(
                modifier = Modifier.matchParentSize(),
                shape = RectangleShape,
                phase = phase
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .align(Alignment.CenterStart)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                SkeletonBar(phase, Modifier.fillMaxWidth(0.36f), 16.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.86f), 28.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                SkeletonBar(phase, Modifier.fillMaxWidth(0.62f), 28.dp, RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
            ShimmerBox(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(48.dp),
                shape = CircleShape,
                phase = phase
            )
        }
    }
}

@Composable
private fun HomeSequelDeckSkeleton(phase: State<Float>, modifier: Modifier) {
    Box(modifier = modifier) {
        NovaSurface(
            modifier = Modifier
                .matchParentSize()
                .padding(start = 20.dp, top = 20.dp)
                .graphicsLayer { alpha = 0.35f },
            shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner)
        ) {}
        NovaSurface(
            modifier = Modifier
                .matchParentSize()
                .padding(start = 10.dp, top = 10.dp)
                .graphicsLayer { alpha = 0.6f },
            shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner)
        ) {}
        NovaSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
            tonalElevation = true
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    ShimmerBox(
                        modifier = Modifier.fillMaxSize(),
                        shape = RectangleShape,
                        phase = phase
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.78f)
                            .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SkeletonBar(
                            phase,
                            Modifier.fillMaxWidth(0.36f),
                            16.dp,
                            RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                        )
                        SkeletonBar(
                            phase,
                            Modifier.fillMaxWidth(0.86f),
                            24.dp,
                            RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                        )
                        SkeletonBar(
                            phase,
                            Modifier.fillMaxWidth(0.62f),
                            24.dp,
                            RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                        )
                    }
                }
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeSequelFilmstripSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
        tonalElevation = true
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .width(FilmSprocketWidth)
                        .fillMaxHeight(),
                    shape = RectangleShape,
                    phase = phase
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 7.dp)
                ) {
                    ShimmerBox(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth(0.8f)
                            .padding(start = 12.dp, end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SkeletonBar(
                            phase,
                            Modifier.fillMaxWidth(0.36f),
                            16.dp,
                            RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                        )
                        SkeletonBar(
                            phase,
                            Modifier.fillMaxWidth(0.86f),
                            20.dp,
                            RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                        )
                        SkeletonBar(
                            phase,
                            Modifier.fillMaxWidth(0.62f),
                            20.dp,
                            RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                        )
                    }
                }
                ShimmerBox(
                    modifier = Modifier
                        .width(FilmSprocketWidth)
                        .fillMaxHeight(),
                    shape = RectangleShape,
                    phase = phase
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
                ShimmerBox(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
        }
    }
}

@Composable
private fun HomeSequelSpotlightSkeleton(phase: State<Float>, modifier: Modifier) {
    NovaSurface(
        modifier = modifier,
        shape = RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner),
        tonalElevation = true
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(SpotlightArtAspect)
            ) {
                ShimmerBox(
                    modifier = Modifier.fillMaxSize(),
                    shape = RectangleShape,
                    phase = phase
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(0.82f)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    SkeletonBar(
                        phase,
                        Modifier.fillMaxWidth(0.36f),
                        16.dp,
                        RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                    )
                    SkeletonBar(
                        phase,
                        Modifier.fillMaxWidth(0.86f),
                        28.dp,
                        RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                    )
                    SkeletonBar(
                        phase,
                        Modifier.fillMaxWidth(0.62f),
                        28.dp,
                        RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
                ShimmerBox(
                    modifier = Modifier.size(48.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    phase = phase
                )
            }
        }
    }
}

@Composable
internal fun SkeletonBar(
    phase: State<Float>,
    modifier: Modifier,
    height: Dp,
    shape: Shape
) {
    ShimmerBox(
        modifier = modifier.height(height),
        shape = shape,
        phase = phase
    )
}
