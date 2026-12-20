package com.anisequel.ui.components.expressive

/**
 * The two press gestures that read [ExpressiveMotion]'s springs.
 *
 * Split out of `ExpressiveMotion.kt` so that file stays under the project's
 * 700-line ceiling after the sixth motion style landed; the tokens themselves are
 * still there, and nothing here changed behaviour. Staying in the same package is
 * deliberate - every call site imports `...expressive.bouncyPress` by name, so a
 * different package would have meant editing two dozen files to move one function.
 */

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Modifier that applies a tactile bouncy spring press animation in the Draw phase.
 * Does not trigger composition or layout passes for maximum 120fps smoothness.
 *
 * ## Install it before the clip and the background
 *
 * A `graphicsLayer` transforms only what is drawn inside it. Installed after
 * `.clip(...).background(...)` - which a score of call sites had done - the press
 * layer contains the label but not the pill, so a tap squashed the text inside a
 * surface that did not move. It belongs immediately after the size, before the
 * shape and the fill, so the whole control answers the finger.
 *
 * Applied at two dozen call sites, so this is the most widely instantiated
 * modifier in the app - which is why the animated value is read inside the
 * layer block rather than passed to it. Reading a `State` inside the layer block
 * invalidates only the draw phase, so a press animates without recomposing the
 * composable it is attached to. That matters most on the Home sequel card, where
 * one of these sits on every row of a `LazyColumn`.
 *
 * ## Node, not `composed`
 *
 * This used to be built with `Modifier.composed {}`, which is never skipped and
 * allocates a composable scope for every one of those call sites. It is a
 * [ModifierNodeElement] now: the element carries the two inputs, the node owns
 * one [Animatable] and the pointer collector, and neither composition nor a
 * recomposition runs to animate a press. The node's spring still reads
 * `ExpressiveMotion.PressSpatialIn` / `PressSpatialOut` at the moment the press
 * changes, so the Motion style stays live.
 *
 * ## Pass the `clickable`'s own `InteractionSource`, and this stops listening
 *
 * Two press sources were running at once. The `MutableInteractionSource` a
 * caller passes in is read through `collectIsPressedAsState`, but when no source
 * is passed the fallback was a source nothing ever emitted into - so
 * `isInteractionPressed` was permanently `false` and *all* of the press feedback
 * came from the raw `pointerInput` loop underneath. That loop tracked "is a
 * pointer down" and nothing else: it never asked whether the gesture had turned
 * into a scroll, so flicking a `LazyColumn` with a finger resting on a card left
 * that card squashed for the whole fling, and released only once every pointer
 * had lifted. It also cost a second pointer-input node per element - on
 * `ActivityCard`, one extra coroutine per row of a scrolling feed.
 *
 * So when a caller supplies its source, the loop is not installed at all: the
 * `clickable` that shares that source emits press on down and *cancels* it the
 * moment the gesture is claimed as a drag, which is the behaviour the loop was
 * approximating badly. The loop stays for the call sites that have no source to
 * share - a bare `Button` does not expose one - so their press feedback is
 * unchanged rather than silently lost.
 *
 * ## The loop's remaining flaw, and what it now does about it
 *
 * Without a source to read, the loop has to decide for itself whether a gesture
 * is still a press, and "a pointer is down" is the wrong answer. A fling into
 * the end of a list holds the pointer down for its whole length, so anything
 * under the finger stayed depressed and then sprang back - which reads as the
 * row reacting twice, once on the way in and once on the rebound. The loop now
 * releases the press the moment the pointer travels further than touch slop,
 * because past slop the gesture has become a drag and belongs to the scrollable.
 *
 * Touch slop rather than `isConsumed` on purpose: a `clickable` sitting on the
 * same element consumes its own events, so consumption cannot distinguish "this
 * became a scroll" from "this control handled it". A long press - the heart's
 * press-and-hold for the likers sheet - does not move, so it survives.
 */
fun Modifier.bouncyPress(
    pressedScale: Float = 0.94f,
    interactionSource: InteractionSource? = null
): Modifier = this.then(BouncyPressElement(pressedScale, interactionSource))

private data class BouncyPressElement(
    val pressedScale: Float,
    val interactionSource: InteractionSource?
) : ModifierNodeElement<BouncyPressNode>() {
    override fun create(): BouncyPressNode = BouncyPressNode(pressedScale, interactionSource)

    override fun update(node: BouncyPressNode) {
        node.update(pressedScale, interactionSource)
    }
}

/**
 * The node behind [bouncyPress].
 *
 * A single node does the layer, the spring and the fallback pointer tracking:
 * [LayoutModifierNode] places the content into a layer whose scale is read from
 * the [Animatable] inside the layer block, [PointerInputModifierNode] only runs
 * the touch-slop loop when there is no caller-supplied [InteractionSource], and
 * [CompositionLocalConsumerModifierNode] supplies touch slop from the current
 * view configuration.
 */
private class BouncyPressNode(
    private var pressedScale: Float,
    private var source: InteractionSource?
) : Modifier.Node(),
    LayoutModifierNode,
    PointerInputModifierNode,
    CompositionLocalConsumerModifierNode {

    private var scale = Animatable(1f)
    private var scaleState: State<Float> = scale.asState()

    private var isPressed = false
    private var animationJob: Job? = null
    private var collectJob: Job? = null
    private val activePresses = mutableSetOf<PressInteraction.Press>()

    // The fallback loop tracks one pointer: the one that started the press.
    private var trackedPointer: PointerId? = null
    private var downX = 0f
    private var downY = 0f
    private var pastSlop = false

    override fun onAttach() {
        bindSource()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
        animationJob?.cancel()
        animationJob = null
        // Cancelling mid-spring left the Animatable at the squashed scale; a
        // node moved to another parent and reattached stayed pressed. Replace
        // it with a resting Animatable instead of trying to snap synchronously.
        resetScale()
        activePresses.clear()
        clearPointer()
        isPressed = false
    }

    private fun resetScale() {
        scale = Animatable(1f)
        scaleState = scale.asState()
    }

    fun update(newPressedScale: Float, newSource: InteractionSource?) {
        val scaleChanged = pressedScale != newPressedScale
        pressedScale = newPressedScale
        if (source !== newSource) {
            source = newSource
            if (isAttached) bindSource()
        }
        if (scaleChanged && isPressed) animateToPressed()
    }

    private fun bindSource() {
        collectJob?.cancel()
        collectJob = null
        activePresses.clear()
        clearPointer()
        val interactionSource = source
        if (interactionSource == null) {
            // With no source the pointer loop drives the press. Starting from
            // rest is the honest state when a recycled node is handed a new
            // interactionSource-less modifier.
            setPressed(false)
            return
        }
        collectJob = coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> activePresses.add(interaction)
                    is PressInteraction.Release -> activePresses.remove(interaction.press)
                    is PressInteraction.Cancel -> activePresses.remove(interaction.press)
                }
                setPressed(activePresses.isNotEmpty())
            }
        }
    }

    private fun setPressed(pressed: Boolean) {
        if (isPressed == pressed) return
        isPressed = pressed
        animateToPressed()
    }

    private fun animateToPressed() {
        val target = if (isPressed) pressedScale else 1f
        val spec = if (isPressed) {
            ExpressiveMotion.PressSpatialIn
        } else {
            ExpressiveMotion.PressSpatialOut
        }
        animationJob?.cancel()
        animationJob = coroutineScope.launch {
            scale.animateTo(target, spec)
        }
    }

    private fun clearPointer() {
        trackedPointer = null
        pastSlop = false
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                // Read inside the layer block: a frame of the spring invalidates
                // only this layer's draw phase, never composition or layout.
                val current = scaleState.value
                scaleX = current
                scaleY = current
            }
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (source != null || pass != PointerEventPass.Main) return
        val changes = pointerEvent.changes
        val tracked = trackedPointer
        if (tracked == null) {
            val down = changes.firstOrNull { !it.previousPressed && it.pressed } ?: return
            trackedPointer = down.id
            downX = down.position.x
            downY = down.position.y
            pastSlop = false
            setPressed(true)
            return
        }
        val change = changes.firstOrNull { it.id == tracked }
        if (change == null || !change.pressed) {
            clearPointer()
            setPressed(false)
            return
        }
        if (!pastSlop) {
            val dx = change.position.x - downX
            val dy = change.position.y - downY
            val slop = currentValueOf(LocalViewConfiguration).touchSlop
            if (dx * dx + dy * dy > slop * slop) {
                // Past slop: this is a drag, so the scrollable has it now and
                // this is no longer a press.
                pastSlop = true
                setPressed(false)
            }
        }
    }

    override fun onCancelPointerInput() {
        clearPointer()
        if (source == null) setPressed(false)
    }
}

/**
 * Modifier that adds an expressive spring-physics press animation and triggers onHold on long press.
 *
 * Built on the same layer/spring mechanism as [bouncyPress] rather than repeating
 * it, and likewise a node now: the callbacks live in the element and are updated
 * through [ModifierNodeElement.update], so a recycled lazy row always calls the
 * lambda from the current composition (the hazard `NovaInfoHero` documents).
 */
fun Modifier.expressiveHoldGesture(
    onHold: () -> Unit,
    onClick: (() -> Unit)? = null
): Modifier = this.then(HoldGestureElement(onHold, onClick))

private data class HoldGestureElement(
    val onHold: () -> Unit,
    val onClick: (() -> Unit)?
) : ModifierNodeElement<HoldGestureNode>() {
    override fun create(): HoldGestureNode = HoldGestureNode(onHold, onClick)

    override fun update(node: HoldGestureNode) {
        node.update(onHold, onClick)
    }
}

private class HoldGestureNode(
    private var onHold: () -> Unit,
    private var onClick: (() -> Unit)?
) : Modifier.Node(),
    LayoutModifierNode,
    PointerInputModifierNode,
    CompositionLocalConsumerModifierNode {

    private var scale = Animatable(1f)
    private var scaleState: State<Float> = scale.asState()

    private var pressed = false
    private var animationJob: Job? = null
    private var longPressJob: Job? = null

    private var trackedPointer: PointerId? = null
    private var downPosition = Offset.Zero
    private var movedPastSlop = false
    private var longPressFired = false

    fun update(newOnHold: () -> Unit, newOnClick: (() -> Unit)?) {
        onHold = newOnHold
        onClick = newOnClick
    }

    override fun onDetach() {
        longPressJob?.cancel()
        longPressJob = null
        animationJob?.cancel()
        animationJob = null
        // Same reset as BouncyPressNode: a detach mid-spring must not leave the
        // recycled node holding the pressed scale.
        resetScale()
        pressed = false
        clearGesture()
    }

    private fun resetScale() {
        scale = Animatable(1f)
        scaleState = scale.asState()
    }

    private fun clearGesture() {
        trackedPointer = null
        movedPastSlop = false
        longPressFired = false
    }

    private fun setPressed(pressed: Boolean) {
        if (this.pressed == pressed) return
        this.pressed = pressed
        val target = if (pressed) 0.96f else 1f
        val spec = if (pressed) {
            ExpressiveMotion.PressSpatialIn
        } else {
            ExpressiveMotion.PressSpatialOut
        }
        animationJob?.cancel()
        animationJob = coroutineScope.launch {
            scale.animateTo(target, spec)
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val current = scaleState.value
                scaleX = current
                scaleY = current
            }
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (pass != PointerEventPass.Main) return
        val changes = pointerEvent.changes
        val tracked = trackedPointer
        if (tracked == null) {
            val down = changes.firstOrNull { !it.previousPressed && it.pressed } ?: return
            down.consume()
            trackedPointer = down.id
            downPosition = down.position
            movedPastSlop = false
            longPressFired = false
            setPressed(true)
            val viewConfiguration = currentValueOf(LocalViewConfiguration)
            longPressJob?.cancel()
            longPressJob = coroutineScope.launch {
                delay(viewConfiguration.longPressTimeoutMillis)
                if (trackedPointer == down.id && !movedPastSlop && !longPressFired && pressed) {
                    longPressFired = true
                    val haptic = currentValueOf(LocalHapticFeedback)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onHold()
                }
            }
            return
        }
        val change = changes.firstOrNull { it.id == tracked }
        if (change == null) {
            longPressJob?.cancel()
            clearGesture()
            setPressed(false)
            return
        }
        if (change.pressed && !longPressFired && !movedPastSlop) {
            val slop = currentValueOf(LocalViewConfiguration).touchSlop
            val dx = change.position.x - downPosition.x
            val dy = change.position.y - downPosition.y
            if (dx * dx + dy * dy > slop * slop) {
                movedPastSlop = true
                longPressJob?.cancel()
                setPressed(false)
            }
        }
        if (!change.pressed) {
            change.consume()
            val shouldTap = !movedPastSlop && !longPressFired
            longPressJob?.cancel()
            longPressJob = null
            clearGesture()
            setPressed(false)
            if (shouldTap) onClick?.invoke()
        } else if (longPressFired) {
            // Match detectTapGestures' consume-until-up after a long press, so
            // the release cannot also be read as a tap by another node.
            change.consume()
        }
    }

    override fun onCancelPointerInput() {
        longPressJob?.cancel()
        longPressJob = null
        clearGesture()
        setPressed(false)
    }
}
