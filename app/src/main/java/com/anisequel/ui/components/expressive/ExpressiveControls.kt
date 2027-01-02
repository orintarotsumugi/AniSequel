package com.anisequel.ui.components.expressive

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val EXPRESSIVE_TAG = "expressive_"

/**
 * One segment item of [ExpressivePolygonSegmentedBar].
 *
 * [testTag] overrides the default `expressive_polygon_segment_<label>` tag
 * when a caller has an established tag that tests or automation already name.
 */
data class SegmentedOption(
    val label: String,
    val icon: ImageVector? = null,
    val testTag: String? = null
)

/**
 * Material 3 Expressive tab bar with lively spring physics and morphing pill shapes.
 */
@Composable
fun ExpressiveTabBar(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?> = List(tabs.size) { null }
) {
    Row(
        // No container tag: `modifier` comes first in the chain, and a second
        // `testTag` applied after it makes which tag wins a question about
        // semantics-merge order rather than something a call site can rely on.
        // The caller names its own bar; the items below are tagged here because
        // they are this component's.
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        tabs.forEachIndexed { index, label ->
            val selected = index == selectedIndex

            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()

            val selectionScale: State<Float> = animateFloatAsState(
                targetValue = if (selected) 1f else 0.95f,
                animationSpec = ExpressiveMotion.SelectionScale,
                label = "tab_scale_$label"
            )
            // Press feedback taken from the tab's own `clickable` and multiplied
            // into the same draw-phase `graphicsLayer` as the selection scale, so
            // both stay off the composition and layout phases. The ripple is
            // suppressed at the `clickable` below for the same reason
            // `ExpressiveNavigationBar` suppresses it: a bounded ripple spreading
            // across a capsule that is simultaneously springing and changing
            // colour fights the spring, and the scale is the feedback instead.
            val pressScale: State<Float> = animateFloatAsState(
                targetValue = if (pressed) 0.94f else 1f,
                animationSpec = if (pressed) ExpressiveMotion.PressSpatialIn else ExpressiveMotion.PressSpatialOut,
                label = "tab_press_scale_$label"
            )
            // One progress with endpoints read live, not a colour spring aimed at a
            // scheme role: a theme change moves every role on every frame, so the
            // old target never settled and the tab arrived after the page it sits
            // on. See `rememberStateColor`.
            val container = rememberStateColor(
                active = selected,
                whenInactive = Color.Transparent,
                whenActive = MaterialTheme.colorScheme.secondaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "tab_container_$label"
            )
            val content = rememberStateColor(
                active = selected,
                whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
                whenActive = MaterialTheme.colorScheme.onSecondaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "tab_content_$label"
            )

            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

            Box(
                modifier = Modifier
                    .weight(1f)
                    // A minimum, not a fixed height: the tab label scales with
                    // the reader's Text size and a 44dp box clipped enlarged
                    // text instead of growing to fit it.
                    .heightIn(min = 48.dp)
                    .graphicsLayer {
                        val combined = pressScale.value * selectionScale.value
                        scaleX = combined
                        scaleY = combined
                    }
                    .clip(ExpressiveShapes.pill)
                    .background(container)
                    .selectable(
                        selected = selected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Tab,
                        onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onSelect(index)
                        }
                    )
                    .testTag("${EXPRESSIVE_TAG}tab_$label"),
                contentAlignment = Alignment.Center
            ) {
                val icon = icons.getOrNull(index)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = content,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = content,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * The app's segmented bar: one equal-weight strip, vector glyphs, and a press
 * spring on each segment.
 *
 * The claim here used to be that it is "styled with MaterialShapes polygons". It
 * is not - it rounds each segment with `RoundedCornerShape`, and that distinction
 * is the whole reason. `RoundedPolygon.toShape()` is authored on a square
 * perimeter and stretched onto whatever `Size` it is given, so handing a segment's
 * wide, short cell a `MaterialShapes.Pill` outlines a 38dp-tall ellipse with a
 * polygon's worth of corners in it (AGENTS.md §3, and `ExpressiveShapesTest`).
 * Anyone tempted to put the expressive shapes back should read that first.
 */
@Composable
fun ExpressivePolygonSegmentedBar(
    options: List<SegmentedOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * False for a picker the current state makes irrelevant.
     *
     * The caller already dims the control with `alpha`; this is the other half.
     * A dimmed segment still had a click action and a radio role, so TalkBack
     * offered a choice whose callback did nothing. `clickable(enabled = false)`
     * removes the action and [disabled] tells the reader why it is unavailable.
     */
    enabled: Boolean = true
) {
    // A segmented choice moves a filled pill across the bar; without a tick the
    // only evidence of the tap is an animation already in progress. This is the
    // shared control behind Theme and Motion, so one line gives the family the
    // same feedback.
    val haptics = LocalHapticFeedback.current
    Row(
        // Same reason as `ExpressiveTabBar`: no tag of its own, so the call site's
        // `theme_mode_row` / `motion_style_row` is the only tag on the node rather
        // than one of two competing for it.
        modifier = modifier
            .fillMaxWidth()
            // Every segment is measured against the tallest label, so a bar whose
            // text has been enlarged grows as one control instead of clipping two of
            // its three choices.
            .height(IntrinsicSize.Min)
            .clip(ExpressiveShapes.pill)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val interactionSource = remember { MutableInteractionSource() }

            // Same rationale as `ExpressiveTabBar` above: the decision animates,
            // the scheme roles are read every frame.
            val container = rememberStateColor(
                active = selected,
                whenInactive = Color.Transparent,
                whenActive = MaterialTheme.colorScheme.secondaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "segment_container_${option.label}"
            )
            val content = rememberStateColor(
                active = selected,
                whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
                whenActive = MaterialTheme.colorScheme.onSecondaryContainer,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "segment_content_${option.label}"
            )
            val scale: State<Float> = animateFloatAsState(
                targetValue = if (selected) 1f else 0.95f,
                animationSpec = ExpressiveMotion.SelectionScale,
                label = "segment_scale_${option.label}"
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    // `heightIn(min = ...)`, not a fixed 44dp. The segment's label is
                    // `labelLarge`, which the reader's Text size setting scales - so
                    // at 175% two lines of it are ~70sp in a 44dp box and the bar cut
                    // the second line through the middle. The bar grows instead; the
                    // outer row's `IntrinsicSize.Min` is what keeps every segment the
                    // same height while one of them needs two lines. The floor is
                    // 48dp so the segment meets the touch-target minimum.
                    .heightIn(min = 48.dp)
                    .fillMaxHeight()
                    .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
                    .graphicsLayer {
                        val current = scale.value
                        scaleX = current
                        scaleY = current
                    }
                    .clip(ExpressiveShapes.pillSoft)
                    .background(container)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        enabled = enabled
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(index)
                    }
                    .semantics {
                        this.selected = selected
                        role = Role.RadioButton
                        if (!enabled) disabled()
                    }
                    .testTag(option.testTag ?: "${EXPRESSIVE_TAG}polygon_segment_${option.label}"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = content,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    // Two lines, not one, and deliberately with no `overflow`.
                    //
                    // This was `maxLines = 1` and nothing else, which is
                    // `TextOverflow.Clip` - so a label too long for its segment
                    // was cut through the middle of a letter rather than
                    // shortened with an ellipsis. The segment has a fixed 44dp
                    // height, so it could not simply grow either, which is what
                    // made it a clip and not a wrap in the first place.
                    //
                    // Two `labelLarge` lines fit inside 44dp, so the full name
                    // is shown and the bar keeps the height it is designed
                    // around. The alternative - an ellipsis - tells the user
                    // nothing about which option they were looking at, on a
                    // control where being wrong means editing the wrong setting.
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    // A factor of the style's own leading rather than a literal: the
                    // 16sp this used to pin is right for 100% and wrong at every
                    // larger size, where the two lines overlapped each other.
                    lineHeight = MaterialTheme.typography.labelLarge.lineHeight *
                        SEGMENT_LEADING_FACTOR
                )
            }
        }
    }
}

/**
 * Segmented control with outer rounded edges and inner joint shapes.
 */
@Composable
fun ExpressiveSegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Optional tags for call sites with an established segment tag.
     *
     * The segment's own tag is applied after the caller's modifier, so a
     * `Modifier.testTag` on the bar cannot rename one segment without also
     * naming the whole strip. Missing or shorter lists fall back to the
     * default `expressive_segment_<label>` tag.
     */
    testTags: List<String>? = null
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Every segment is measured against the tallest label, so a bar
            // whose text has been enlarged grows as one control instead of
            // clipping its longer choices. This is the same fix the polygon bar
            // above already carries; this one kept its fixed 38dp and cut the
            // second line of "Upcoming" through the middle at the app's own
            // 175% Text size setting - on the dashboard, where the bar is the
            // first control under the top app bar.
            .height(IntrinsicSize.Min)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(4.dp)
            .testTag("${EXPRESSIVE_TAG}segmented_bar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interactionSource = remember { MutableInteractionSource() }
            val scale: State<Float> = animateFloatAsState(
                targetValue = if (selected) 1f else 0.96f,
                animationSpec = ExpressiveMotion.SelectionScale,
                label = "segmented_scale_$label"
            )
            val morphProgress: State<Float> = rememberShapeMorphProgress(
                active = selected,
                label = "segmented_morph_$label"
            )
            // The two endpoint shapes are fixed per segment position; only the
            // progress between them animates. Built once here rather than per
            // frame in the layer below.
            val restingShape = remember(index, options.size) {
                segmentCornerShape(
                    index = index,
                    count = options.size,
                    outer = ExpressiveShapes.MediumCorner,
                    inner = ExpressiveShapes.ExtraSmallCorner
                )
            }
            val selectedShape = remember(index, options.size) {
                segmentCornerShape(
                    index = index,
                    count = options.size,
                    outer = ExpressiveShapes.LargeCorner,
                    inner = ExpressiveShapes.SmallCorner
                )
            }
            val containerColor = rememberStateColor(
                active = selected,
                whenInactive = MaterialTheme.colorScheme.surfaceContainer,
                whenActive = MaterialTheme.colorScheme.primary,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "segmented_container_$label"
            )
            val textColor = rememberStateColor(
                active = selected,
                whenInactive = MaterialTheme.colorScheme.onSurfaceVariant,
                whenActive = MaterialTheme.colorScheme.onPrimary,
                animationSpec = ExpressiveMotion.FastEffects,
                label = "segmented_text_$label"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    // A minimum, not a height: the segment grows with its label
                    // and the outer row's intrinsic height keeps the strip
                    // even. See the outer Row above for why 38dp was wrong, and
                    // the 48dp floor is the touch-target minimum.
                    .heightIn(min = 48.dp)
                    .fillMaxHeight()
                    .bouncyPress(pressedScale = 0.94f, interactionSource = interactionSource)
                    .graphicsLayer {
                        val current = scale.value
                        scaleX = current
                        scaleY = current
                        // The morph progress is read in the layer's shape, not
                        // in composition: a segment settling its corners
                        // invalidates this layer instead of rebuilding the row.
                        shape = ExpressiveShapes.morph(
                            from = restingShape,
                            to = selectedShape,
                            progress = morphProgress.value
                        )
                        clip = true
                    }
                    .background(containerColor)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(index)
                    }
                    .semantics {
                        this.selected = selected
                        // RadioButton, not Tab: this control filters a list
                        // (status, sort, a pair of settings) and exactly one
                        // option is ever active. TalkBack announced "tab" for
                        // a choice that is not navigation, and the polygon
                        // bar's own segments already answer RadioButton.
                        role = Role.RadioButton
                    }
                    .testTag(testTags?.getOrNull(index) ?: "${EXPRESSIVE_TAG}segment_$label"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    // Two lines, like the polygon bar: a label too long for its
                    // segment should wrap rather than be lost to a metric, and
                    // the leading follows the style instead of pinning a sp value
                    // that is right at 100% and wrong at everything above it.
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    lineHeight = MaterialTheme.typography.labelLarge.lineHeight *
                        SEGMENT_LEADING_FACTOR
                )
            }
        }
    }
}

/**
 * Filter chip whose colour, corners and scale animate on selection.
 *
 * Callers can pass [animateSelection] false when the chip is one of several on a
 * draft page and the state change should be immediate; the tap still answers.
 *
 * [minTouchTargetHeight] opts a call site into a full-size tap target. The chip
 * is `labelMedium` inside 7dp of vertical padding, which is about 30dp - short of
 * the 48dp minimum - and it is used both as a small filter and as a *tab
 * selector*, which are not the same job: a chip that selects which of two long
 * lists you are looking at is the primary control of its tab, and a fingertip
 * finds a 30dp target rather than the user aiming at it. Defaulting it on would
 * have resized every filter in the app, so the bigger target is asked for by the
 * call sites that are actually a primary control.
 */
@Composable
fun ExpressiveStateChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    minTouchTargetHeight: Dp = 0.dp,
    /**
     * The choice model the screen reader announces.
     *
     * `Checkbox` is the default because most callers are filters, where several
     * chips can be on at once. A picker where exactly one chip is active (the
     * card-style picker in Settings) passes `RadioButton`, or the reader hears
     * "checked" about a choice that cannot be unchecked.
     */
    role: Role = Role.Checkbox,
    /**
     * Whether the chip animates its own selection.
     *
     * True in settings and filters, where a chip is a control the reader is
     * settling on. False in first-run setup: a page can hold ten of these, the
     * reader taps several in a row, and each selection used to start a colour
     * pair, a scale and a corner-radius spring on every chip in the row
     * simultaneously - while the page's live preview was also repainting. The
     * chips still answer a press; only the state change is immediate.
     */
    animateSelection: Boolean = true,
    /** What the tap will do, for a chip whose label is only a name. */
    onClickLabel: String? = null,
    /** An optional leading glyph, kept inline with the label. */
    icon: ImageVector? = null,
    /**
     * The node's test tag, replacing the default.
     *
     * The chip's own tag is applied after the caller's modifier, so a
     * `Modifier.testTag` passed by the caller was overwritten; a screen that
     * already had a tag for this control passes it here instead.
     */
    testTag: String = "${EXPRESSIVE_TAG}chip_$label"
) {
    val background = chipBackgroundColor(
        animateSelection = animateSelection,
        selected = selected,
        containerColor = containerColor,
        selectedContainerColor = selectedContainerColor
    )
    val foreground = chipContentColor(
        animateSelection = animateSelection,
        selected = selected,
        contentColor = contentColor,
        selectedContentColor = selectedContentColor
    )
    // The two transform values are kept as State and read only inside
    // graphicsLayer below. Reading the delegated values here would recompose the
    // whole chip - text, colours and semantics - on every frame of a selection
    // spring; a layer update is all that changes.
    val scale: State<Float> = chipScale(animateSelection, selected)
    val morphProgress: State<Float> = chipMorphProgress(animateSelection, selected)

    val interactionSource = remember { MutableInteractionSource() }

    // Checkbox chips are a toggle and radio chips are an exclusive choice, so
    // the semantics come from selectable/toggleable rather than a click action
    // with a role bolted on. A screen reader then announces the real state
    // instead of reading a button whose checked state never changes.
    val selectionModifier = if (role == Role.RadioButton) {
        Modifier.selectable(
            selected = selected,
            interactionSource = interactionSource,
            indication = null,
            role = Role.RadioButton,
            onClick = onClick
        )
    } else {
        Modifier.toggleable(
            value = selected,
            interactionSource = interactionSource,
            indication = null,
            role = role,
            onValueChange = { onClick() }
        )
    }

    Box(
        modifier = modifier
            .bouncyPress(pressedScale = 0.95f, interactionSource = interactionSource)
            .graphicsLayer {
                val currentScale = scale.value
                scaleX = currentScale
                scaleY = currentScale
                // The clip is the layer's shape, so the morph is also consumed
                // without a composition pass. Unselected is the medium chip
                // shape; selected rounds all the way into a capsule.
                shape = ExpressiveShapes.morph(
                    from = ExpressiveShapes.medium,
                    to = ExpressiveShapes.full,
                    progress = morphProgress.value
                )
                clip = true
            }
            // Before the click, so the minimum is inside the hit area rather than
            // padding the chip after the fact.
            .defaultMinSize(minHeight = minTouchTargetHeight)
            .background(background)
            .then(selectionModifier)
            .semantics {
                if (onClickLabel != null) {
                    onClick(label = onClickLabel) {
                        onClick()
                        true
                    }
                }
            }
            .padding(horizontal = 14.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = foreground,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

/** The chip's container, which springs between its two states when asked. */
@Composable
private fun chipBackgroundColor(
    animateSelection: Boolean,
    selected: Boolean,
    containerColor: Color,
    selectedContainerColor: Color
): Color = if (animateSelection) {
    rememberStateColor(
        active = selected,
        whenInactive = containerColor,
        whenActive = selectedContainerColor,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "chip_container"
    )
} else if (selected) {
    selectedContainerColor
} else {
    containerColor
}

/** The chip's content colour, paired with [chipBackgroundColor]. */
@Composable
private fun chipContentColor(
    animateSelection: Boolean,
    selected: Boolean,
    contentColor: Color,
    selectedContentColor: Color
): Color = if (animateSelection) {
    rememberStateColor(
        active = selected,
        whenInactive = contentColor,
        whenActive = selectedContentColor,
        animationSpec = ExpressiveMotion.FastEffects,
        label = "chip_content"
    )
} else if (selected) {
    selectedContentColor
} else {
    contentColor
}

/** The press-scale spring, or a fixed state when the chip does not animate. */
@Composable
private fun chipScale(animateSelection: Boolean, selected: Boolean): State<Float> =
    if (animateSelection) {
        animateFloatAsState(
            targetValue = if (selected) 1f else 0.97f,
            animationSpec = ExpressiveMotion.SelectionScale,
            label = "chip_scale"
        )
    } else {
        remember(selected) { mutableFloatStateOf(if (selected) 1f else 0.97f) }
    }

/** The shape-morph spring, or a fixed state when the chip does not animate. */
@Composable
private fun chipMorphProgress(animateSelection: Boolean, selected: Boolean): State<Float> =
    if (animateSelection) {
        animateFloatAsState(
            targetValue = if (selected) 1f else 0f,
            animationSpec = ExpressiveMotion.FastSpatial,
            label = "chip_morph"
        )
    } else {
        remember(selected) { mutableFloatStateOf(if (selected) 1f else 0f) }
    }

/**
 * The per-position corner shape of an [ExpressiveSegmentedBar] segment.
 *
 * The strip's outer ends keep the bar's rounded corners while the joints
 * between segments take the smaller inner radius, so a selected middle segment
 * still reads as part of one control.
 */
private fun segmentCornerShape(
    index: Int,
    count: Int,
    outer: Dp,
    inner: Dp
): RoundedCornerShape = when {
    index == 0 && count > 1 -> RoundedCornerShape(
        topStart = outer, bottomStart = outer,
        topEnd = inner, bottomEnd = inner
    )
    index == count - 1 && count > 1 -> RoundedCornerShape(
        topStart = inner, bottomStart = inner,
        topEnd = outer, bottomEnd = outer
    )
    else -> RoundedCornerShape(inner)
}

/**
 * The segmented bar's two-line leading, as a share of `labelLarge`'s own line height.
 *
 * 0.8 is the 16sp the segment drew with against the style's 20sp default, kept as a
 * ratio so the reader's Text size reaches it: a pinned 16sp is right for 14sp text
 * and overlaps it at 175%.
 */
private const val SEGMENT_LEADING_FACTOR = 16f / 20f
