package com.anisequel.ui.components.detail.info

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anisequel.data.model.MediaNode
import com.anisequel.ui.components.ShimmerBox
import com.anisequel.ui.components.cards.cardPosterUrl
import com.anisequel.ui.components.expressive.ExpressiveLoadingIndicator
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.rememberShimmerPhase

/**
 * The watch-order page's loading state, shaped like the list that is coming.
 *
 * The loader now walks the whole reachable franchise before the first paint so
 * the order arrives complete. That makes the wait a little longer, and it used
 * to be a lone spinner in the middle of an empty screen - the page visibly
 * changed shape when the rows landed. This reserves the subject lockup and three
 * row silhouettes, with one hoisted shimmer phase for all of them, so the list
 * grows in under the header instead of replacing a blank viewport.
 *
 * The poster is the real cover rather than a grey block: it is already cached
 * from the info page behind this one, and seeing the right title makes the wait
 * read as "building this show's order" rather than a generic fetch.
 */
@Composable
internal fun WatchOrderLoading(
    subject: MediaNode,
    modifier: Modifier = Modifier
) {
    val phase = rememberShimmerPhase()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .semantics { contentDescription = "Loading watch order" }
            .testTag("watch_order_loading"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = cardPosterUrl(subject),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(54.dp)
                    .height(76.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ShimmerBox(
                    modifier = Modifier
                        .width(148.dp)
                        .height(15.dp),
                    phase = phase
                )
                ShimmerBox(
                    modifier = Modifier
                        .width(96.dp)
                        .height(11.dp),
                    phase = phase
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveLoadingIndicator(modifier = Modifier.size(24.dp))
            Text(
                text = "Putting the seasons in order…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { index ->
                WatchOrderLoadingRow(phase = phase, index = index)
            }
        }
    }
}

@Composable
private fun WatchOrderLoadingRow(
    phase: State<Float>,
    index: Int
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBox(
                modifier = Modifier
                    .width(34.dp)
                    .height(18.dp),
                shape = ExpressiveShapes.pill,
                phase = phase
            )
            Spacer(modifier = Modifier.width(10.dp))
            ShimmerBox(
                modifier = Modifier
                    .width(46.dp)
                    .height(62.dp),
                shape = MaterialTheme.shapes.medium,
                phase = phase
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(if (index == 1) 0.58f else 0.72f)
                        .height(13.dp),
                    phase = phase
                )
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(if (index == 2) 0.36f else 0.46f)
                        .height(10.dp),
                    phase = phase
                )
            }
        }
    }
}
