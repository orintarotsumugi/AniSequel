package com.anisequel.ui.components.expressive

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.rememberIsResumed

private const val EXPRESSIVE_TAG = "expressive_"

/**
 * The morphing indeterminate loader adhering to Material 3 Expressive standards.
 *
 * ## Why the loading state is wrapped at all
 *
 * `LoadingIndicator` runs an indefinite Material animation of its own. That made
 * it the one loop in the app that ignored both of the motion rules in AGENTS
 * section 3: it kept asking the frame clock to advance while the Activity was in
 * the background, and it kept morphing for a reader who had chosen
 * [MotionStyle.INSTANT]. Every other loop - the shimmer, the empty orb, the wavy
 * bars, the page backdrop - is composed only while it is allowed to run; this
 * wrapper gives the M3 component the same gate.
 *
 * The still state is a three-quarter ring, not a frozen frame of the morph: a
 * frozen blob looks like a drawing error, while a ring with a gap still reads as
 * "this is busy" without claiming to be moving.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val (visible, visibility) = rememberLoadingVisibility()
    val gated = modifier.then(visibility)
    if (rememberIsResumed() && visible && ExpressiveMotion.speed != MotionStyle.INSTANT) {
        LoadingIndicator(
            modifier = gated.testTag("${EXPRESSIVE_TAG}loading_indicator"),
            color = color
        )
    } else {
        StaticLoadingGlyph(
            modifier = gated,
            color = color,
            tag = "${EXPRESSIVE_TAG}loading_indicator"
        )
    }
}

/**
 * The contained morphing loader for buttons and busy states needing a container backdrop.
 *
 * Shares [ExpressiveLoadingIndicator]'s gate for the same reason; the still state
 * keeps the container so a disabled button does not lose the shape of its busy
 * affordance.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveContainedLoadingIndicator(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    indicatorColor: Color = MaterialTheme.colorScheme.primary
) {
    val (visible, visibility) = rememberLoadingVisibility()
    val gated = modifier.then(visibility)
    if (rememberIsResumed() && visible && ExpressiveMotion.speed != MotionStyle.INSTANT) {
        ContainedLoadingIndicator(
            modifier = gated.testTag("${EXPRESSIVE_TAG}contained_loading_indicator"),
            containerColor = containerColor,
            indicatorColor = indicatorColor
        )
    } else {
        Box(
            modifier = gated
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .background(containerColor)
                .testTag("${EXPRESSIVE_TAG}contained_loading_indicator"),
            contentAlignment = Alignment.Center
        ) {
            StaticLoadingGlyph(
                modifier = Modifier.fillMaxSize(0.58f),
                color = indicatorColor,
                // The parent already carries the public tag; a second one would
                // give the same test two nodes with the same id.
                tag = null
            )
        }
    }
}

/**
 * Whether this loading indicator is allowed to run, plus the modifier that answers it.
 *
 * The resume gate alone was not enough: a loader inside a list card stays composed
 * after the card scrolls out, so its indefinite Material animation kept asking the
 * frame clock for work with nothing on screen. The callback is attached to both the
 * moving and the still branch - if it were only on the moving one, an indicator that
 * starts offscreen could never report that it had arrived.
 *
 * This is the same window-bounds test as the empty orb's; kept local because the two
 * composables have different branches and sharing the state object would make one
 * loader's visibility decide another's.
 */
@Composable
private fun rememberLoadingVisibility(): Pair<Boolean, Modifier> {
    val hostView = LocalView.current
    var visible by remember { mutableStateOf(false) }
    val modifier = Modifier.onGloballyPositioned { coordinates ->
        if (!coordinates.isAttached || hostView.width <= 0 || hostView.height <= 0) {
            return@onGloballyPositioned
        }
        val bounds = coordinates.boundsInWindow()
        val next = bounds.right > 0f &&
            bounds.left < hostView.width &&
            bounds.bottom > 0f &&
            bounds.top < hostView.height
        if (visible != next) visible = next
    }
    return visible to modifier
}

/**
 * The still indicator: one arc with a round cap, sized from the box it is given.
 *
 * `defaultMinSize` rather than `size`: callers pass their own 18-26dp size at
 * almost every site, and an inner fixed size would either be ignored or fight the
 * caller's outer constraint. With no caller size it takes the M3 loader's own
 * 48dp footprint, so a bare call still lays out.
 */
@Composable
private fun StaticLoadingGlyph(
    modifier: Modifier,
    color: Color,
    tag: String?
) {
    val tagged = if (tag != null) modifier.testTag(tag) else modifier
    Canvas(
        modifier = tagged.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
    ) {
        val stroke = (size.minDimension * 0.12f).coerceIn(1.5.dp.toPx(), 6.dp.toPx())
        val diameter = (size.minDimension - stroke).coerceAtLeast(1f)
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(
                x = (size.width - diameter) / 2f,
                y = (size.height - diameter) / 2f
            ),
            size = Size(diameter, diameter),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}

/**
 * The card-sized wave: a thin determinate track drawn by the Material 3
 * component, for a sequel row's episode progress.
 *
 * Not the title page's wave. `ui/components/detail/info/WavyProgressBar` has the
 * same name and is hand-drawn, because on that page the wave's *height* is the
 * progress; this one is the ordinary thin track and lets `LinearWavyProgressIndicator`
 * draw it. Two spellings of one name is a trap for the reader who finds the wrong
 * file first, so: if the caller is a card and the progress is 0..1 of a bar, it is
 * this one.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WavyProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    LinearWavyProgressIndicator(
        progress = progress,
        // The default sits *inside* the caller's modifier and is expressed as a
        // minimum rather than a fixed height, so a caller that sizes the bar keeps
        // its size: a `.height(6.dp)` outside it fixes the row at 6dp, while a
        // caller that passes no size still gets the 10dp the wave needs to be
        // legible. The old chain was `.height(10.dp).then(modifier)` - a fixed
        // default in *front* of the caller - and an outer size constraint is the
        // one that wins, so the 6dp sequel row silently rendered at 10dp.
        modifier = modifier
            .heightIn(min = 10.dp)
            .testTag("${EXPRESSIVE_TAG}wavy_progress"),
        color = color,
        trackColor = trackColor
    )
}

/**
 * The indeterminate counterpart to [WavyProgressBar], for work with no known
 * fraction yet: an update download starting, the storage scanner reading its
 * folders, a poster export being prepared.
 *
 * Every one of those used to be a plain `LinearProgressIndicator`. M3
 * Expressive replaces that bar with the wavy indicator, and this wrapper gives
 * the indeterminate wave the same gate [ExpressiveLoadingIndicator] has: it
 * runs only while resumed, on screen, and not under `MotionStyle.INSTANT`.
 * Without the gate the wave is another indefinite animation that keeps asking
 * the frame clock for work from a scrolled-away card or a backgrounded app.
 *
 * The still branch draws the track plus one short segment instead of freezing
 * the wave mid-crest - a frozen wave reads as a rendering bug, while a track
 * with a segment still says "busy" without claiming to move.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WavyIndeterminateProgressBar(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest
) {
    val (visible, visibility) = rememberLoadingVisibility()
    val gated = modifier
        .then(visibility)
        .heightIn(min = 10.dp)
        .testTag("${EXPRESSIVE_TAG}wavy_indeterminate")
    if (rememberIsResumed() && visible && ExpressiveMotion.speed != MotionStyle.INSTANT) {
        LinearWavyProgressIndicator(
            modifier = gated,
            color = color,
            trackColor = trackColor
        )
    } else {
        Canvas(modifier = gated) {
            val stroke = (size.height * 0.4f).coerceIn(2.dp.toPx(), 6.dp.toPx())
            val y = size.height / 2f
            drawLine(
                color = trackColor,
                start = Offset(stroke / 2f, y),
                end = Offset(size.width - stroke / 2f, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            val segmentWidth = (size.width * 0.24f).coerceAtLeast(stroke * 2f)
            drawLine(
                color = color,
                start = Offset(stroke / 2f, y),
                end = Offset((stroke / 2f + segmentWidth).coerceAtMost(size.width - stroke / 2f), y),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}
