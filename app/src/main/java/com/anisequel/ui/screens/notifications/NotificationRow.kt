package com.anisequel.ui.screens.notifications

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.domain.notifications.NotificationGroup
import com.anisequel.ui.components.expressive.ExpressiveMotion
import java.time.Instant
import kotlinx.coroutines.delay

/**
 * How one inbox row moves, in one place because the list has two halves.
 *
 * ## Why the fade in is null
 *
 * [NotificationEntrance] already fades every card in, from its own alpha and on the
 * reader's motion style. `animateItem()`'s default fades it in as well, and the two
 * multiplied: a new row arrived at the *square* of the curve its neighbours were on,
 * visibly slower than the rows above it, and only for the cards new enough to still
 * be animating. The exit stays - a card on its way out has no entrance left to run,
 * the item is already gone from the list by then.
 *
 * ## Why the specs are named
 *
 * The bare `animateItem()` this replaced used its own defaults, which are inline
 * springs that know nothing about the app's motion tokens: a reader who chose Instant
 * motion still got list items sliding into place. These are the same three the rest
 * of the app uses, so an inbox row moves the way a library row does.
 */
internal fun LazyItemScope.notificationRowPlacement(): Modifier = Modifier.animateItem(
    placementSpec = ExpressiveMotion.DefaultSpatialOffset,
    fadeInSpec = null,
    fadeOutSpec = ExpressiveMotion.ListItemFadeOut
)

/**
 * One inbox row, and the entrance it plays when it is new.
 *
 * The list says where a row goes; this says how the row arrives. They are two jobs,
 * which is why they live in two files: the screen owns sections, filters and paging,
 * and a row's motion has no reason to change when any of those do.
 */
@Composable
internal fun NotificationEntrance(
    group: NotificationGroup,
    index: Int,
    now: Instant,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Saved, not merely remembered: a `LazyColumn` discards the composition of the
    // rows it scrolls past, so a plain `remember` replayed the fade-in every time a
    // card came back into view - a list that looked like it was re-arriving on every
    // scroll. The key stays the group, so a genuinely new notification still enters.
    var shown by rememberSaveable(group.key) { mutableStateOf(false) }
    // One progress for the whole entrance.
    //
    // Fade, lift and scale used to be three `animateFloatAsState`s on three
    // different tokens, so a card finished fading while it was still rising: one
    // arrival delivered in two stages, from ninety animatables for a screenful of
    // thirty rows. A single no-bounce spatial spring drives all three, so they
    // land together, and `SettleSpatial` is the token that keeps a bouncy
    // overshoot from carrying alpha past 1 or the card past its resting size.
    //
    // In dp, converted once. The lift used to be a bare `12f`, and a
    // `graphicsLayer` translation is in *pixels*: on a 3x display the card rose
    // 4dp instead of 12, so the one part of the entrance that makes it read as
    // arriving rather than appearing was very nearly absent on exactly the phones
    // with the most pixels to show it. Every other entrance in the app converts
    // (`sheetEntrance` lifts 22.dp.toPx()).
    val liftPx = with(LocalDensity.current) { 12.dp.toPx() }
    val entrance = remember(group.key) { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(group.key) {
        // The stagger is motion, so Instant skips the wait as well as the spring:
        // `SettleSpatial` is `snap()` under Instant, but the delay in front of it
        // still held each row invisible for up to 234ms after the screen it
        // belonged to had already arrived - the one style whose name is a lie.
        // The section stagger in `InfoMotion` gates the same way.
        // Recorded before the stagger and the animation: a row scrolled away
        // during its stagger delay saved `false` and replayed the entrance when
        // it came back, because the delay ran before this flag was written.
        shown = true
        val instant = ExpressiveMotion.speed == MotionStyle.INSTANT
        if (!instant && index < 10) delay(index * 26L)
        entrance.animateTo(1f, ExpressiveMotion.SettleSpatial)
    }
    NotificationCard(
        group = group,
        onClick = onOpen,
        now = now,
        modifier = modifier.graphicsLayer {
            // Draw-phase reads: the list is not re-measured on every frame.
            this.alpha = entrance.value
            translationY = (1f - entrance.value) * liftPx
            val scale = 0.965f + 0.035f * entrance.value
            scaleX = scale
            scaleY = scale
        }
    )
}
