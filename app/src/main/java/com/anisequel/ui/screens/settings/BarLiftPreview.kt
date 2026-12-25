package com.anisequel.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.anisequel.domain.ui.NavBarLift
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.navigation.MainTab
import com.anisequel.ui.navigation.enabledMainTabs
import com.anisequel.ui.navigation.mainTabDestinations
import kotlin.math.roundToInt
import com.anisequel.ui.components.expressive.ExpressiveShapes

/**
 * The bar-lift control's preview: a phone dummy with a floating bar and a
 * millimetre-style level beside it.
 *
 * ## Why this is not the old grey strip
 *
 * The old preview drew a capsule sliding inside a featureless rounded box. It
 * answered "does it move", but not "how far is 12dp" or "where is the bar
 * relative to the device's own navigation area" - the two questions the slider
 * actually asks. This draws the whole bottom of a phone: the screen, the device
 * gesture pill, and the app's bar above both. The scale beside it reads the same
 * value the slider writes, so the number is measured rather than guessed.
 *
 * ## Why the animated value is clamped
 *
 * `FastSpatial` is an expressive spring and therefore overshoots. On the way back
 * to zero it spends frames *below* zero, and a dp of padding cannot be negative:
 * Compose throws `Padding must be non-negative` and the Settings page closes.
 * That is the crash 1.9.7 shipped. The old preview passed the raw animated dp
 * straight to `padding(bottom = ...)`; this one clamps every frame with
 * [NavBarLift.clampDp] before it reaches layout. The spring still bounces; it just
 * cannot draw a position the bar does not have.
 *
 * ## Why the bar in the mock-up is the reader's bar
 *
 * It used to draw four fixed glyphs - Home, Library, Tiers, Profile - which meant a
 * reader who had turned the tier tab off still met it here, in the preview of the bar
 * they had just shortened. [tabs] is the list the real bar is built from, and the glyphs
 * come from `mainTabDestinations`, so the mock-up is the bar rather than a drawing of
 * an older one.
 */
@Composable
internal fun BottomBarLiftPreview(
    liftDp: Int,
    modifier: Modifier = Modifier,
    /**
     * The bar to draw, in the app's order.
     *
     * Defaulted to the shipped bar so a caller with no preferences in reach - a
     * preview, a test - still gets a bar the app could produce.
     */
    tabs: List<MainTab> = enabledMainTabs(tierListTab = false),
    /**
     * The viewer's avatar for the Profile tab, as the real bar draws it; null
     * (first-run setup, no session yet) draws the fallback glyph.
     */
    profileAvatarUrl: String? = null,
    /**
     * Whether the phone dummy's header carries the Catalogue search top-bar
     * shortcut. Only first-run setup asks: its shortcut step writes the top-bar
     * shortcut and the tab from one choice, and the dummy is the one place both
     * halves can be shown together. Settings' own preview leaves it off.
     */
    showSearchShortcut: Boolean = false,
    /** The Tier lists top-bar shortcut's glyph, for the same reason as above. */
    showTierShortcut: Boolean = false
) {
    val target = NavBarLift.clamp(liftDp)
    // Held as a `State`, not read here.
    //
    // Reading `.value` in this function made every frame of the spring a
    // recomposition of the whole preview - the phone outline, its status bar, its
    // shortcut pills, its poster row and the gauge - so the one thing being
    // animated was also the thing redrawing everything around it. The value is
    // read at the three places that draw it now: the readout's text, the gauge's
    // marker, and (in the draw phase) the bar's own translation.
    val animated = animateFloatAsState(
        targetValue = target.toFloat(),
        animationSpec = ExpressiveMotion.FastSpatial,
        label = "bottom_bar_lift_preview"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Preview · bottom bar",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.weight(1f))
            LiftReadout(lift = animated)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(248.dp)
                .clip(RoundedCornerShape(ExpressiveShapes.LargeCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("bar_lift_phone_preview"),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PhoneDummy(
                lift = animated,
                tabs = tabs,
                profileAvatarUrl = profileAvatarUrl,
                showSearchShortcut = showSearchShortcut,
                showTierShortcut = showTierShortcut,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .widthIn(max = 196.dp)
            )
            LiftGauge(
                lift = animated,
                modifier = Modifier
                    .width(58.dp)
                    .fillMaxHeight()
            )
        }
    }
}

/**
 * The phone outline around the bar.
 *
 * Deliberately a sketch rather than a screenshot: three bars for a header, two
 * shortcut pills and a row of posters say "a phone screen" without pretending to
 * be the reader's actual Home, which would then be wrong for whichever layout
 * they had chosen.
 */
@Composable
private fun PhoneDummy(
    lift: State<Float>,
    tabs: List<MainTab>,
    profileAvatarUrl: String?,
    showSearchShortcut: Boolean,
    showTierShortcut: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ExpressiveShapes.ExtraLargeCorner))
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                )
            )
            .padding(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(ExpressiveShapes.LargeIncreasedCorner))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 11.dp, end = 11.dp, top = 7.dp, bottom = 16.dp)
            ) {
                PhoneStatusBar()
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        PhoneBar(fraction = 0.62f, height = 4.dp)
                        Spacer(modifier = Modifier.height(3.dp))
                        PhoneBar(fraction = 0.38f, height = 3.dp, alpha = 0.45f)
                    }
                    // The top-bar shortcuts, when the caller is previewing them
                    // (first-run setup's shortcut step writes tab and shortcut
                    // from one choice, so both halves belong in its picture).
                    if (showSearchShortcut) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = AppVectorIcons.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    if (showTierShortcut) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Icon(
                            imageVector = AppVectorIcons.TierBoard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                PhoneBar(fraction = 0.78f, height = 7.dp)
                Spacer(modifier = Modifier.height(5.dp))
                PhoneBar(fraction = 0.52f, height = 5.dp, alpha = 0.5f)
                Spacer(modifier = Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
                                .background(
                                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(ExpressiveShapes.SmallCorner))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        )
                                    )
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
            }

            // The app's bar, measured from the same screen edge as the real one.
            // Nine dp of fixed gesture lane under it: at a stored lift of zero the
            // bar still sits above the device pill instead of being drawn on top of
            // it, which is what the real bar's navigation inset buys.
            //
            // The animated lift is a `translationY` inside `graphicsLayer`, not a
            // bottom padding. A padding read in composition resized the phone's
            // inner box on every frame of the spring, which re-measured the bar
            // and everything laid out around it for an animation that only moves
            // one control; a layer translation invalidates the draw pass alone.
            // The value is clamped as it is drawn: see the file comment for the
            // shipped `Padding must be non-negative` crash, which is why the
            // guard has to hold on every frame rather than at the target.
            PhoneNavBar(
                tabs = tabs,
                profileAvatarUrl = profileAvatarUrl,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 9.dp)
                    .padding(horizontal = 10.dp)
                    .graphicsLayer {
                        translationY = -NavBarLift.clampAnimatedDp(lift.value).dp.toPx()
                    }
            )

            // The device's own gesture area, fixed to the screen edge so the
            // preview can show the daylight the lift creates above it.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .width(42.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
            )
        }
    }
}

@Composable
private fun PhoneStatusBar() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(22.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        )
        Spacer(modifier = Modifier.weight(1f))
        // A camera cutout in the middle is what makes the outline read as a phone
        // rather than a rounded card with a bar in it.
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
        )
        Spacer(modifier = Modifier.weight(1f))
        repeat(3) { index ->
            Box(
                modifier = Modifier
                    .padding(start = if (index == 0) 0.dp else 2.dp)
                    .width(if (index == 1) 8.dp else 3.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = if (index == 1) 0.7f else 0.42f)
                    )
            )
        }
    }
}

@Composable
private fun PhoneBar(
    fraction: Float,
    height: Dp,
    alpha: Float = 0.72f
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(fraction)
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
    )
}

/**
 * The app's floating capsule, drawn from the tabs the bar actually offers.
 *
 * The labels and glyphs are `mainTabDestinations`' answers, so a tab this preview draws
 * is a tab the bar draws with the same name and the same icon - including the ones the
 * reader turned off, which simply are not in the list.
 */
@Composable
private fun PhoneNavBar(
    tabs: List<MainTab>,
    profileAvatarUrl: String?,
    modifier: Modifier = Modifier
) {
    val destinations = mainTabDestinations(tabs, profileAvatarUrl = profileAvatarUrl)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(25.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Zipped rather than indexed by position, for the reason the card
        // preview's bar records: index pairing is correct only while the
        // destination mapping stays one-to-one.
        tabs.zip(destinations).forEach { (tab, destination) ->
            PhoneNavItem(
                icon = destination.icon,
                label = destination.label,
                selected = tab == MainTab.HOME
            )
        }
    }
}

@Composable
private fun PhoneNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean
) {
    Row(
        modifier = Modifier
            .then(
                if (selected) {
                    Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 3.dp)
                } else {
                    Modifier.padding(horizontal = 3.dp, vertical = 3.dp)
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            },
            modifier = Modifier.size(10.dp)
        )
        if (selected) {
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = label,
                // The one absolute sp in the previews: every neighbour goes
                // through miniSp, so this label alone grew with the reader's
                // font scale and clipped its pill at 175%.
                style = MaterialTheme.typography.labelSmall.copy(fontSize = miniSp(8f)),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

/** The number above the gauge, read from the spring rather than from the target. */
@Composable
private fun LiftReadout(lift: State<Float>) {
    Text(
        text = "${NavBarLift.clampAnimatedDp(lift.value).roundToInt()} dp",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

/**
 * A vertical level: 0 at the device edge, [NavBarLift.MAX_DP] at the top.
 *
 * The ticks and their labels are derived from the slider's own constants, not
 * written out. They used to be the literals `24`, `16`, `8`, `0` beside a Canvas
 * that scaled by `MAX_DP` and a marker that divided by it - so raising the range
 * left the scale drawing one thing and saying another. A gauge that disagrees
 * with the control it measures is worse than no gauge: it is the preview telling
 * the reader the setting did nothing.
 *
 * The number under `LEVEL` follows the spring, so it matches the bar in the phone
 * beside it during the drag and the settle, not only after both have stopped.
 */
@Composable
private fun LiftGauge(
    lift: State<Float>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "LEVEL",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LiftReadout(lift = lift)
        Spacer(modifier = Modifier.height(8.dp))
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("bar_lift_level_gauge")
        ) {
            val tickColor = MaterialTheme.colorScheme.outlineVariant
            val accent = MaterialTheme.colorScheme.primary
            // Top to bottom, and every value a third of the range. The last
            // entry is the edge, which the caption below repeats in words.
            val tickValues = listOf(
                NavBarLift.MAX_DP,
                NavBarLift.MAX_DP * 2 / 3,
                NavBarLift.MAX_DP / 3,
                0
            )
            val labels = tickValues.map { it.toString() }
            val usable = maxHeight
            Canvas(modifier = Modifier.fillMaxSize()) {
                val x = size.width * 0.3f
                drawLine(
                    color = tickColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1.dp.toPx()
                )
                tickValues.forEach { value ->
                    val y = size.height * (1f - value / NavBarLift.MAX_DP.toFloat())
                    drawLine(
                        color = tickColor,
                        start = Offset(x - 4.dp.toPx(), y),
                        end = Offset(x + 4.dp.toPx(), y),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 1.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // Read in the draw phase, not here: the gauge is drawn beside a bar
            // that uses the same rule, and a `offset(y = …)` read in composition
            // would recompose the whole level - line, ticks, four labels - on
            // every frame of the spring just to move one 2dp rule.
            val travelPx = with(LocalDensity.current) { (usable - 1.dp).toPx() }
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        val fraction =
                            (NavBarLift.clampAnimatedDp(lift.value) / NavBarLift.MAX_DP.toFloat())
                                .coerceIn(0f, 1f)
                        translationY = travelPx * (1f - fraction)
                    }
                    .height(2.dp)
                    .fillMaxWidth(0.72f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .height(2.dp)
                        .weight(1f)
                        .background(accent)
                )
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "0 = edge",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
        )
    }
}
