package com.anisequel.ui.components.expressive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** One destination of [ExpressiveNavigationBar]. */
data class NavigationDestination(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    /**
     * The destination's picture, when its identity is an image rather than a
     * glyph.
     *
     * Only the main bar's Profile tab sets this, to the signed-in viewer's own
     * avatar: the tab is "you", and the picture is the recognisable half of
     * that. Null everywhere else - while the avatar is still loading, and in the
     * demo, which has no session - and [icon] carries the destination instead.
     *
     * The picture takes exactly the icon's slot rather than a larger one,
     * because the bar's width arithmetic (`SELECTED_WEIGHT`) is computed against
     * a 22dp icon, a 9dp gap and the label: a bigger image would come straight
     * out of the selected label's fit, which is the width that arithmetic exists
     * to protect.
     */
    val iconUrl: String? = null
)

/**
 * A floating capsule navigation bar where the selected destination grows a label.
 *
 * ## Why not `NavigationBar`
 *
 * The stock component gives every destination an equal slot with an icon over a
 * fixed label. This screen already has an [ExpressiveTabBar] in its top app bar,
 * and putting a `NavigationBar` underneath it would draw the same control twice
 * at two sizes and make the two read as the same thing. The distinction is
 * deliberate: the top bar switches between tabs of one page, the floating
 * capsule switches between pages, and the growing label is what says so at a
 * glance - the unselected destinations are icons only, so there is exactly one
 * place on the bar where the current page is spelled out.
 *
 * ## Why the label animates rather than switching
 *
 * `AnimatedVisibility` over the label makes the capsule's width spring open and
 * shut, because a `Row` is measured from its content and the label's own width
 * is what is animating. Animating a stored width state instead would have needed
 * the width of the text before the text was laid out - one frame of the wrong
 * width, or a measured-width side channel through a subcomposition.
 *
 * The selection *scale* and press *scale* are multiplied together in one
 * `graphicsLayer`, so both are draw-phase only and neither recomposes this bar -
 * it sits over a list that is being scrolled underneath it.
 *
 * ## A page can be on screen without being one of the tabs
 *
 * `selectedIndex` may be `-1`, which means "no tab on this bar is selected". The
 * top-bar shortcut opens Search or Tiers even when their tab is switched off, and
 * coerce-as-first drew Home as selected on a page that was not Home. With `-1` the
 * bar draws icons only and no label; a hold-and-swipe still works, starting from
 * the nearest destination the finger travels towards.
 */
/**
 * How much of the bar's width the selected destination may claim.
 *
 * Picked so the **whole** label fits at the default font scale, which is the only
 * version of this that is worth having - a selected pill reading "Activ..." is
 * worse than no label at all, because it costs the width and still does not say
 * what the tab is.
 *
 * ## The arithmetic, because it is not a taste value
 *
 * Tuned on the five-slot bar the arithmetic below is worked out for - the
 * profile's tab row, before the Library left it for the main bar. Both bars this
 * component now draws are narrower (the profile's four, the main bar's three),
 * which only gives the selected label more room, so the weight stands.
 *
 * On the narrowest phone worth supporting (360dp) the bar's inner width is
 * 360 - 32 (this Row's own padding) - 10 (the pill's inner padding) - 8 (four 2dp
 * gaps) = 310dp to share. At a weight of 2.3 against four unselected items at 1.0:
 *
 * - selected slot = 310 x 2.3/6.3 = **113dp**, leaving 113 - 22 (item padding)
 *   - 22 (icon) - 9 (gap) = **60dp** of label, against the ~55dp "Activity"
 *   needs at `labelLarge`;
 * - each unselected item = 310/6.3 = **49dp**, which clears the 48dp minimum tap
 *   target with a dp to spare.
 *
 * At the old 1.6 the same phone gave the label 29dp, so every destination
 * ellipsized - "Activity" was the worst case but none of them were legible. The
 * weight was tuned against the label's *clipping* rather than its fitting.
 *
 * Past ~2.4 the unselected items drop under the 48dp minimum, and `defaultMinSize`
 * starts fighting the weight rather than helping it, so this is the ceiling as
 * well as the floor. At extreme font scales no fixed bar of this width can spell
 * every label; the `TextOverflow.Ellipsis` is the graceful degradation for that,
 * and the semantics still carry the full name to a screen reader.
 */
private const val SELECTED_WEIGHT = 2.3f

/**
 * ## Holding the bar and swiping
 *
 * A hold on the bar lifts it, and from then on the finger drags the selection: one
 * destination per destination-width of travel, with a tick each time it moves.
 * Tapping is untouched - the drag only starts after `HOLD_TO_SWIPE_MILLIS`, and
 * while it is running the items' clicks are disabled so releasing the finger after
 * a swipe cannot also fire the tap that was under it.
 *
 * The drag moves a **preview**, and the page changes once, when the finger lifts.
 * It used to call the route change on every step, which meant a swipe across three
 * tabs popped and pushed the graph three times: three page transitions played under
 * one finger, and the two tabs that were only passed through still composed and
 * started loading their data before being replaced. The bar is the thing the finger
 * is touching, so the bar is what follows it; the page underneath waits for the
 * destination to be chosen. Releasing on the tab the swipe started from is not a
 * route change at all.
 *
 * The hold is hand-rolled rather than `detectDragGesturesAfterLongPress`, which
 * waits out the platform's `longPressTimeoutMillis` - 500ms on every device this
 * app supports. On a bar 52dp tall that is long enough for the finger to feel like
 * the gesture did not register, and it was reported as exactly that. The platform
 * timeout is not ours to change, so the timer here is.
 *
 * ## A hold that does not move is nothing at all
 *
 * The bar had a shortcut for that case once - an `onHold` callback offered by the
 * main bar for the viewer's inbox - and it went. A hold is how a swipe *begins*: the finger goes
 * down, the bar lifts, and travel decides where to go. Firing a navigation on the
 * gesture that has no travel meant every press that lasted longer than the hold
 * window and was then released landed somewhere else, and the reader had not asked
 * for a destination - they had asked for the bar to lift. The swipe still needs the
 * hold, so the hold stays; what it does on its own is acknowledge itself with the
 * lift and the haptic tick and nothing more.
 *
 * The direction is the one a strip of pages has rather than the one a list has:
 * dragging to the right pulls the pages right, so the selection moves *left* to the
 * previous tab. That is the same direction as a horizontal pager, which is the
 * gesture people will have used before this one.
 *
 * The travel is measured in pixels against one destination's share of the measured
 * bar, not against a fixed dp: the selected pill is wider than the others, so a
 * fixed threshold would move two tabs in one gesture on a phone and feel stuck on a
 * tablet. The accumulator and the previewed index both live inside the pointer
 * handler - `NavBarSwipeGesture.kt`, which is that handler's own file - and the
 * preview is written back so the pill can follow the finger, but the handler must
 * not read it back: two steps inside one frame would then both start from the same
 * index and move one destination instead of two.
 */
@Composable
fun ExpressiveNavigationBar(
    destinations: List<NavigationDestination>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Whether hold-and-swipe runs on this bar.
     *
     * False for the sample Settings draws. The gesture is not decoration: it lifts
     * the bar, previews the tab under the finger and switches on release - so a
     * preview with `onSelect = {}` lifted under the thumb, showed where the swipe
     * would go, and then did nothing at all. A picture of the bar should be a
     * picture, and the sample draws the reader's own tabs either way.
     */
    gesturesEnabled: Boolean = true,
    /**
     * Whether a tap selects a destination at all.
     *
     * False for a sample. `onSelect = {}` already prevented navigation, but the
     * item still pressed, rippled and announced itself as a button, so a reader
     * who tapped a tab in Settings watched the bar acknowledge a tap that could
     * not do anything. Off, the pill is a picture: it keeps its measured shape and
     * its colours, and touch passes through it.
     */
    interactive: Boolean = true,
    /**
     * An optional control drawn after the last destination, inside the pill.
     *
     * For a bar that carries a switch for its own contents. It is unweighted
     * while destinations share the row by weight, and it is not a destination:
     * it never takes selection, and the hold-and-swipe step still counts
     * destinations only. The title page's capsule used it for a watch-order eye
     * and no longer does - that switch is on the Details editing page - so this
     * is the hook for the next bar that needs one.
     */
    trailingAction: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current

    // The bar's measured width, which the swipe's step is derived from. Zero until
    // the first layout; a gesture cannot start before then anyway.
    var barWidth by remember { mutableStateOf(0) }

    // The destination the held finger is over, or null when no gesture is running.
    // Null rather than a sentinel index so "holding" and "the previewed tab" cannot
    // disagree: the bar is holding exactly when there is a preview.
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    val holding = previewIndex != null
    // While the finger is down the bar shows where it would go; the page underneath
    // does not move until it lifts. See the hold-and-swipe note above.
    val shownIndex = previewIndex ?: selectedIndex

    // Read inside the pointer handler rather than captured: the handler is keyed on
    // the destination count, and a key change mid-gesture would cancel it. These
    // are the values that legitimately change while a finger is down.
    val currentIndex by rememberUpdatedState(selectedIndex)
    val selectTab by rememberUpdatedState(onSelect)
    val stepPx by rememberUpdatedState(
        // Never zero: the step is the divisor of the travel accumulator, and a
        // bar measured at zero width (before its first layout) would make the
        // swipe loop below spin forever.
        if (destinations.isEmpty()) 1f
        else (barWidth / destinations.size).toFloat().coerceAtLeast(1f)
    )
    val lastIndex = destinations.lastIndex

    // Lifting the bar is the hold's whole visual: the finger is on the bar and the
    // bar acknowledges it before anything has moved. It is a draw-phase scale, so
    // holding does not relayout the page underneath.
    //
    // In on the way up, Out on the way back - the same pairing as `bouncyPress` and
    // the tab and segment controls. It was the other way round here, which made the
    // lift itself bounce (a growth that overshoots while a finger is resting on it
    // reads as the bar being unsteady under the thumb) and the settle land dead flat
    // instead of relaxing back.
    val holdScale: State<Float> = animateFloatAsState(
        targetValue = if (holding) 1.035f else 1f,
        animationSpec = if (holding) ExpressiveMotion.PressSpatialIn
        else ExpressiveMotion.PressSpatialOut,
        label = "nav_bar_hold_scale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("expressive_navigation_bar"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 560.dp)
                // 16 rather than 20: the four dp are handed straight to the
                // selected pill, and the selected pill's whole job is to fit a
                // word. See SELECTED_WEIGHT for what that buys.
                .padding(horizontal = 16.dp, vertical = 12.dp)
                // Elevated rather than outlined: it floats over scrolling
                // content, and a hairline border on a shape with a 50% radius
                // sits exactly on the curve's own edge and reads as a smudge.
                .shadow(elevation = 8.dp, shape = ExpressiveShapes.pill, clip = false)
                .clip(ExpressiveShapes.pill)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                // The gesture region is the whole pill, the 5dp ring around the row
                // included - which is why this sits *before* that padding rather than
                // after it. With `pointerInput` inside the padding the ring was
                // neither an item nor a gesture region, so a down that landed on it
                // carried on through the floating bar to whatever it happened to be
                // covering: a message card, which opened the thread.
                .then(
                    if (gesturesEnabled) {
                        Modifier.pointerInput(destinations.size) {
                            awaitEachGesture {
                                holdThenSwipe(
                                    startIndex = { currentIndex },
                                    lastIndex = lastIndex,
                                    stepPx = stepPx,
                                    haptic = haptic,
                                    onPreview = { previewIndex = it },
                                    onSwitch = selectTab
                                )
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(5.dp)
                .onSizeChanged { barWidth = it.width }
                .graphicsLayer {
                    scaleX = holdScale.value
                    scaleY = holdScale.value
                },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            destinations.forEachIndexed { index, destination ->
                val selected = index == shownIndex
                NavigationItem(
                    destination = destination,
                    selected = selected,
                    // A tap is ignored while the bar is being held: the long press
                    // and the tap end on the same finger-up, so without this a
                    // swipe that ends on a destination would also tap it and put
                    // the selection back where the gesture started. A sample has no
                    // tap at all.
                    enabled = !holding && interactive,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(index)
                    },
                    // The selected item takes the extra width rather than every
                    // item an equal share.
                    //
                    // Equal shares look deliberate and are wrong the moment one
                    // item has to spell its label: five destinations split evenly
                    // leaves no room for a 22dp icon, a 9dp gap and "Activity" side
                    // by side, and the label was clipped to nothing. Since only one
                    // item is ever labelled, giving that item the extra width keeps
                    // the bar's overall width stable - the Row fills its parent, so
                    // this redistributes within a fixed bar rather than resizing it
                    // - while leaving the four icon-only items their tap target.
                    //
                    // [animatedItemWeight], not the constant: the redistribution
                    // itself was one frame, so the four unselected items jumped to
                    // their new places in the same frame the tap landed and the label
                    // then unfurled into a slot that had already finished growing.
                    // The width is the pill's only morph, so it moves.
                    modifier = Modifier.weight(animatedItemWeight(selected))
                )
            }
            trailingAction?.invoke()
        }
    }
}

/**
 * The selected item's share of the bar, sprung rather than stepped.
 *
 * This is the pill's half of the selection morph - `Modifier.weight` is the only
 * width the item has, so the container does not resize, it redistributes - and it
 * uses the same physics as the label's own unfurl: [ExpressiveMotion.FastSpatialSize]
 * is this spring against an `IntSize`, this is it against the `Float` a weight
 * takes. Both follow the Motion style setting, so `INSTANT` still snaps.
 *
 * The layout cost is per-frame while it runs, which is inherent to animating a
 * weight, and it is the one part of the bar that has nothing else to draw.
 */
@Composable
private fun animatedItemWeight(selected: Boolean): Float {
    val weight by animateFloatAsState(
        targetValue = if (selected) SELECTED_WEIGHT else 1f,
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "nav_item_weight"
    )
    return weight
}

@Composable
private fun NavigationItem(
    destination: NavigationDestination,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // One shared interaction source with the ripple suppressed: a ripple on a
    // capsule that is simultaneously springing wider and changing colour fights
    // the spring, and the capsule's own scale is the press feedback.
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale: State<Float> = animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        // The In/Out pair, not the symmetric `PressSpatial`: pressing and releasing
        // are different gestures here exactly as they are in `bouncyPress` and the
        // segment control, and a bar that pressed with one spring while a Settings
        // segment pressed with two read as two different kinds of control.
        animationSpec = if (pressed) {
            ExpressiveMotion.PressSpatialIn
        } else {
            ExpressiveMotion.PressSpatialOut
        },
        label = "nav_item_press_scale"
    )
    val selectionScale: State<Float> = animateFloatAsState(
        targetValue = if (selected) 1f else 0.96f,
        animationSpec = ExpressiveMotion.SelectionScale,
        label = "nav_item_selection_scale"
    )
    // The selection is the animated value; the scheme roles behind it are read
    // fresh every frame. A colour spring aimed at a role re-targets for every frame
    // of a theme change and lands after the bar it belongs to - see
    // `rememberStateColor`.
    val container = rememberStateColor(
        active = selected,
        whenInactive = Color.Transparent,
        whenActive = MaterialTheme.colorScheme.secondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "nav_item_container"
    )
    val content = rememberStateColor(
        active = selected,
        whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
        whenActive = MaterialTheme.colorScheme.onSecondaryContainer,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "nav_item_content"
    )

    Row(
        modifier = modifier
            .height(52.dp)
            .graphicsLayer {
                val combined = pressScale.value * selectionScale.value
                scaleX = combined
                scaleY = combined
            }
            .clip(ExpressiveShapes.pill)
            .background(container)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            // An icon-only item is otherwise 22dp wide plus 10dp of padding, which
            // is under the 48dp minimum tap target and gets found by a fingertip
            // rather than by the user aiming at it.
            .defaultMinSize(minWidth = 48.dp)
            // 11 rather than 13, for the same reason as the bar's own padding:
            // every dp here is a dp the selected item's label does not get.
            .padding(horizontal = 11.dp)
            .semantics {
                this.selected = selected
                role = Role.Tab
            }
            .testTag(destination.testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // A destination whose identity is a picture - the viewer's own avatar on
        // the main bar's Profile tab - draws it in the icon's slot. Not tinted by
        // the item's content colour, because it is a photograph rather than a
        // glyph; circle-clipped, because the bar's own shapes are pills and a
        // square picture inside one reads as a rendering mistake.
        // An unselected destination draws its label away, which is exactly the
        // state in which a screen reader has nothing left to read: the icon's own
        // description is null because the glyph is decorative. Put the destination
        // name on the picture only while the text is hidden, so a selected item is
        // announced once rather than twice.
        val iconDescription = if (selected) null else destination.label
        if (destination.iconUrl != null) {
            AsyncImage(
                model = destination.iconUrl,
                contentDescription = iconDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )
        } else {
            Icon(
                imageVector = destination.icon,
                contentDescription = iconDescription,
                tint = content,
                modifier = Modifier.size(22.dp)
            )
        }

        AnimatedVisibility(
            visible = selected,
            enter = expandHorizontally(animationSpec = ExpressiveMotion.FastSpatialSize) +
                fadeIn(ExpressiveMotion.FastEffects),
            exit = shrinkHorizontally(animationSpec = ExpressiveMotion.FastSpatialSize) +
                fadeOut(ExpressiveMotion.FastEffects)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = destination.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}