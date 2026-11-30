package com.anisequel.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.domain.ui.MadeForYouStyle

/**
 * A miniature of the shelf each [MadeForYouStyle] draws.
 *
 * Deliberately schematic: the point is the shape and the amount of detail, not a
 * fake title. The real rail uses the same enum, so the sample cannot promise a
 * poster size the Home page does not draw.
 */
@Composable
internal fun MadeForYouStylePreview(style: MadeForYouStyle) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(12.dp)
            .testTag("made_for_you_style_preview")
    ) {
        when (style) {
            MadeForYouStyle.COMPACT -> CompactPreview()
            MadeForYouStyle.ROWS -> RowsPreview()
            MadeForYouStyle.MINI -> MiniPreview()
        }
    }
}

@Composable
private fun CompactPreview() {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) {
            Column(modifier = Modifier.width(48.dp)) {
                Cover(width = 48, height = 54)
                Spacer(modifier = Modifier.height(4.dp))
                TitleBar(widthFraction = 0.9f)
                Spacer(modifier = Modifier.height(3.dp))
                TitleBar(widthFraction = 0.55f)
            }
        }
    }
}

@Composable
private fun RowsPreview() {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(2) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Cover(width = 18, height = 22, corner = 4)
                Column(modifier = Modifier.width(120.dp)) {
                    TitleBar(widthFraction = 0.85f)
                    Spacer(modifier = Modifier.height(3.dp))
                    TitleBar(widthFraction = 0.45f)
                }
            }
        }
    }
}

@Composable
private fun MiniPreview() {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(5) {
            Column(modifier = Modifier.width(34.dp)) {
                Cover(width = 34, height = 40)
                Spacer(modifier = Modifier.height(4.dp))
                TitleBar(widthFraction = 0.8f)
            }
        }
    }
}

@Composable
private fun Cover(
    width: Int,
    height: Int,
    corner: Int = 6
) {
    Box(
        modifier = Modifier
            .width(width.dp)
            .height(height.dp)
            .clip(RoundedCornerShape(corner.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(3.dp)
                .width((width / 3).dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.75f))
        )
    }
}

@Composable
private fun TitleBar(widthFraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f))
    )
}
