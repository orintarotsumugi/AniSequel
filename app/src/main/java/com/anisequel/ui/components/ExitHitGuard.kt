package com.anisequel.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/**
 * Content of an [AnimatedContent] that is leaving stops receiving touches while
 * it animates out.
 *
 * The outgoing content is drawn on top of the content it uncovers - that is the
 * transition the app wants - but Compose's hit test visits that topmost branch
 * first, so the first swipe or drag after Back was delivered to the page that
 * was already leaving. Its scrollable consumed the gesture, and the revealed
 * page only answered the reader's second attempt, once the outgoing composition
 * had been disposed.
 *
 * Moving the outgoing layout far enough offscreen takes it out of hit testing
 * (and accessibility hit testing, which follows placement) without changing
 * what is drawn: the node draws its content back by the same offset.
 */
@Composable
fun AnimatedContentScope.GuardedTransitionContent(
    content: @Composable AnimatedContentScope.() -> Unit
) {
    // `targetState` changes once when the exit starts, not on every animation
    // frame, so this recomposes only at the transition boundary.
    val exiting = transition.targetState == EnterExitState.PostExit
    Box(modifier = Modifier.exitHitGuard(exiting)) {
        content()
    }
}

/**
 * [AnimatedContent] whose leaving content is guarded by
 * [GuardedTransitionContent].
 *
 * The Settings swaps only use these parameters; wrapping them here keeps the
 * three call sites from forgetting the guard as they change.
 */
@Composable
fun <S> GuardedAnimatedContent(
    targetState: S,
    transitionSpec: AnimatedContentTransitionScope<S>.() -> ContentTransform,
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedContentScope.(S) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        transitionSpec = transitionSpec,
        label = label,
        modifier = modifier
    ) { state ->
        GuardedTransitionContent {
            content(state)
        }
    }
}

/**
 * Moves content out of hit testing while [exiting] is true, while drawing it
 * where it was.
 *
 * The offset is the parent's full width plus [ExitHitGuardClearance], not just
 * this content's own width. Compose expands pointer hit areas to the minimum
 * touch target (up to 48dp); clearing the parent edge by a generous margin puts
 * the content beyond even that expansion, including near the right screen edge.
 * The placement is the absolute `place`, not `placeRelative`, so RTL does not
 * mirror the guard back over the screen.
 */
fun Modifier.exitHitGuard(exiting: Boolean): Modifier =
    this.then(ExitHitGuardElement(exiting))

private val ExitHitGuardClearance = 128.dp

private data class ExitHitGuardElement(
    val exiting: Boolean
) : ModifierNodeElement<ExitHitGuardNode>() {
    override fun create(): ExitHitGuardNode = ExitHitGuardNode(exiting)

    override fun update(node: ExitHitGuardNode) {
        node.update(exiting)
    }
}

private class ExitHitGuardNode(
    private var exiting: Boolean
) : Modifier.Node(), LayoutModifierNode, DrawModifierNode {

    private var offsetX = 0

    fun update(newExiting: Boolean) {
        if (exiting == newExiting) return
        exiting = newExiting
        if (!isAttached) return
        invalidateMeasurement()
        invalidateDraw()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val guardWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            placeable.width
        }
        offsetX = if (exiting) guardWidth + ExitHitGuardClearance.roundToPx() else 0
        return layout(placeable.width, placeable.height) {
            placeable.place(offsetX, 0)
        }
    }

    override fun ContentDrawScope.draw() {
        if (offsetX == 0) {
            drawContent()
        } else {
            val scope = this
            translate(left = -offsetX.toFloat()) {
                scope.drawContent()
            }
        }
    }
}
