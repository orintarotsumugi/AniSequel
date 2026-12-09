package com.anisequel.ui.components.refresh

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.anisequel.domain.ui.RefreshAnimationStyle
import com.anisequel.ui.theme.LocalRefreshAnimationStyle

/**
 * The app's one pull-to-refresh container.
 *
 * Every refreshable page used to hand `PullToRefreshBox` its stock indicator,
 * which is why a personalization setting had nowhere to land: four call
 * sites, four chances for one of them to be missed. They now call this, and
 * the indicator inside is the reader's [LocalRefreshAnimationStyle] - the
 * pick in Settings applies to the next pull on any of those pages, with no
 * restart and no per-screen wiring to forget.
 *
 * The gesture, threshold and refresh plumbing are still Material's
 * `PullToRefreshBox` doing exactly what they did before this existed: nested
 * scrolling, the settle at the threshold and the hand-back when the refresh
 * finishes are unchanged, because only the *drawing* of the indicator is
 * custom. A decorative reimplementation of the gesture would be a second
 * refresh system beside the real one - the failure this wrapper exists to
 * prevent.
 *
 * The indicator's travel is the stock one's arithmetic, redrawn: it rides
 * `distanceFraction` down from one threshold-height above its resting place
 * and sits at rest while refreshing (the box holds the fraction at 1 for the
 * duration). Reading the fraction inside `graphicsLayer` keeps the whole
 * pull in the draw phase - no layout, no recomposition per frame - and the
 * pill fades with the fraction's first stretch so a cancelled pull never
 * flashes a resting figure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AniSequelPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalRefreshAnimationStyle.current
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier,
        enabled = enabled,
        indicator = {
            RefreshIndicator(
                style = style,
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        },
        content = content
    )
}

/**
 * The pill the figure rides in.
 *
 * A circle on `surfaceContainer` with a soft shadow, sized to the stock
 * indicator's footprint so existing pages keep their geometry: the figure
 * inside is 36dp of a 48dp pill, which is the figure's whole stage at any
 * pull. The pill itself never changes shape between styles - only the
 * drawing inside it does - so switching styles in Settings cannot shift a
 * list under the reader's finger.
 */
@Composable
internal fun RefreshIndicator(
    style: RefreshAnimationStyle,
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier
) {
    val travelPx = with(LocalDensity.current) { INDICATOR_TRAVEL.dp.toPx() }
    Box(
        modifier = modifier
            .graphicsLayer {
                val fraction = state.distanceFraction
                // At rest with nothing pulling, the pill is parked one travel
                // above its place and transparent - the same hidden pose the
                // stock indicator uses - so it slides in with the pull
                // instead of popping. While refreshing the fraction is held
                // at 1 by the box, which is exactly the resting pose.
                val pull01 = fraction.coerceIn(0f, 1f)
                translationY = (pull01 - 1f) * travelPx
                alpha = when {
                    isRefreshing -> 1f
                    pull01 <= 0f -> 0f
                    pull01 < 0.25f -> pull01 / 0.25f
                    else -> 1f
                }
                val settle = 0.82f + 0.18f * pull01
                scaleX = settle
                scaleY = settle
            }
            .size(INDICATOR_SIZE.dp)
            .shadow(elevation = 4.dp, shape = CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        RefreshAnimationRenderer(
            style = style,
            progress = { state.distanceFraction },
            refreshing = { isRefreshing },
            modifier = Modifier.size(FIGURE_SIZE.dp)
        )
    }
}

/** The stock indicator's footprint, kept so pages keep their geometry. */
private const val INDICATOR_SIZE = 48
private const val FIGURE_SIZE = 36

/** How far above its resting place the pill parks at fraction 0. */
private const val INDICATOR_TRAVEL = 56
