package com.anisequel.ui.screens.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.expressive.ExpressiveShapes

@Composable
internal fun SkeletonSectionHeader(phase: State<Float>) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShimmerBox(Modifier.width(78.dp).height(12.dp), CircleShape, phase)
        Spacer(Modifier.width(8.dp))
        ShimmerBox(Modifier.size(26.dp, 14.dp), CircleShape, phase)
        Spacer(Modifier.weight(1f))
        ShimmerBox(Modifier.width(72.dp).height(12.dp), CircleShape, phase)
    }
}

@Composable
internal fun SkeletonCard(media: Boolean, phase: State<Float>) {
    // One shape for both card families: the loaded media row puts a poster on
    // the left and text on the right, while a social row stacks an actor row,
    // its context preview and a footer. Drawing the same split here keeps the
    // inbox from jumping when the first page replaces the skeleton.
    Surface(
        shape = ExpressiveShapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (media) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                ShimmerBox(
                    modifier = Modifier.size(width = 62.dp, height = 88.dp),
                    shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
                    phase = phase
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShimmerBox(
                            modifier = Modifier.size(15.dp),
                            shape = CircleShape,
                            phase = phase
                        )
                        Spacer(Modifier.width(7.dp))
                        ShimmerBox(
                            modifier = Modifier.width(68.dp).height(12.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        Spacer(Modifier.weight(1f))
                        ShimmerBox(
                            modifier = Modifier.size(9.dp),
                            shape = CircleShape,
                            phase = phase
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    ShimmerBox(
                        modifier = Modifier.fillMaxWidth(0.92f).height(15.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(4.dp))
                    ShimmerBox(
                        modifier = Modifier.fillMaxWidth(0.62f).height(15.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(8.dp))
                    ShimmerBox(
                        modifier = Modifier.fillMaxWidth(0.80f).height(11.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(6.dp))
                    ShimmerBox(
                        modifier = Modifier.fillMaxWidth(0.55f).height(11.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.height(8.dp))
                    ShimmerBox(
                        modifier = Modifier.width(42.dp).height(9.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShimmerBox(
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        phase = phase
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        ShimmerBox(
                            modifier = Modifier.width(62.dp).height(11.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        Spacer(Modifier.height(4.dp))
                        ShimmerBox(
                            modifier = Modifier.fillMaxWidth(0.90f).height(15.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                        Spacer(Modifier.height(4.dp))
                        ShimmerBox(
                            modifier = Modifier.fillMaxWidth(0.58f).height(15.dp),
                            shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                            phase = phase
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    ShimmerBox(
                        modifier = Modifier.size(9.dp),
                        shape = CircleShape,
                        phase = phase
                    )
                }
                Spacer(Modifier.height(10.dp))
                ShimmerBox(
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    shape = RoundedCornerShape(ExpressiveShapes.MediumCorner),
                    phase = phase
                )
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShimmerBox(
                        modifier = Modifier.width(42.dp).height(10.dp),
                        shape = RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner),
                        phase = phase
                    )
                    Spacer(Modifier.weight(1f))
                    ShimmerBox(
                        modifier = Modifier.size(15.dp),
                        shape = CircleShape,
                        phase = phase
                    )
                }
            }
        }
    }
}
