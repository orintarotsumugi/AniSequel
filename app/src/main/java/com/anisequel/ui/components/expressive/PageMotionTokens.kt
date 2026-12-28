package com.anisequel.ui.components.expressive

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.ui.unit.IntOffset
import com.anisequel.data.repository.MotionStyle

/**
 * Page-level motion tokens that also honour Motion studio's open/close speed.
 *
 * The ordinary [ExpressiveMotion] tokens resolve the motion style and Motion
 * studio's spring stiffness/bounce. A page push or pop additionally has its own
 * "open speed" and "close speed", so the page transitions need a spec built with
 * the style table *and* the speed multiplier. Scaling stiffness by `speed²`
 * shortens the settle without changing the curve's shape - the damping ratio is
 * held - which is what a speed slider is asking for, unlike a different spring.
 *
 * Kept in its own file because `ExpressiveMotion.kt` is near the 900-line
 * ceiling and these are used only by route and Settings transitions.
 */
internal object PageMotionTokens {

    /** Horizontal/vertical slide spring for a page move. */
    fun slide(fast: Boolean, speedScale: Float): FiniteAnimationSpec<IntOffset> {
        if (ExpressiveMotion.speed == MotionStyle.INSTANT) return snap()
        val baseDamping = when (ExpressiveMotion.speed) {
            MotionStyle.SMOOTH -> Spring.DampingRatioNoBouncy
            MotionStyle.SNAPPY -> Spring.DampingRatioNoBouncy
            MotionStyle.CHILL -> if (fast) Spring.DampingRatioMediumBouncy else 0.65f
            MotionStyle.FLOATY, MotionStyle.DREAMY -> Spring.DampingRatioLowBouncy
            MotionStyle.INSTANT -> return snap()
        }
        val baseStiffness = when (ExpressiveMotion.speed) {
            MotionStyle.SMOOTH ->
                if (fast) Spring.StiffnessMedium else Spring.StiffnessMediumLow
            MotionStyle.SNAPPY ->
                if (fast) Spring.StiffnessHigh else Spring.StiffnessMedium
            MotionStyle.CHILL ->
                if (fast) Spring.StiffnessMedium else Spring.StiffnessMediumLow
            MotionStyle.FLOATY -> Spring.StiffnessLow
            MotionStyle.DREAMY -> Spring.StiffnessVeryLow
            MotionStyle.INSTANT -> return snap()
        }
        val scale = speedScale.coerceIn(0.5f, 1.5f)
        return spring(
            dampingRatio = MotionStudioRuntime.damping(
                base = baseDamping,
                noOvershoot = baseDamping == Spring.DampingRatioNoBouncy
            ),
            stiffness = MotionStudioRuntime.stiffness(baseStiffness * scale * scale)
        )
    }

    /** Fade for a page move; never overshoots, only its speed follows the slider. */
    fun fade(fast: Boolean, speedScale: Float): FiniteAnimationSpec<Float> {
        if (ExpressiveMotion.speed == MotionStyle.INSTANT) return snap()
        val baseStiffness = when (ExpressiveMotion.speed) {
            MotionStyle.SMOOTH -> Spring.StiffnessMedium
            MotionStyle.SNAPPY -> Spring.StiffnessHigh
            MotionStyle.CHILL ->
                if (fast) Spring.StiffnessMedium else Spring.StiffnessMediumLow
            MotionStyle.FLOATY -> Spring.StiffnessLow
            MotionStyle.DREAMY -> Spring.StiffnessVeryLow
            MotionStyle.INSTANT -> return snap()
        }
        val scale = speedScale.coerceIn(0.5f, 1.5f)
        return spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = MotionStudioRuntime.stiffness(baseStiffness * scale * scale)
        )
    }

    /** Scale for a page move; settles onto the display and follows the speed slider. */
    fun scale(speedScale: Float): FiniteAnimationSpec<Float> {
        if (ExpressiveMotion.speed == MotionStyle.INSTANT) return snap()
        val baseStiffness = when (ExpressiveMotion.speed) {
            MotionStyle.SMOOTH -> Spring.StiffnessMedium
            MotionStyle.SNAPPY -> Spring.StiffnessHigh
            MotionStyle.CHILL -> Spring.StiffnessMedium
            MotionStyle.FLOATY -> Spring.StiffnessLow
            MotionStyle.DREAMY -> Spring.StiffnessVeryLow
            MotionStyle.INSTANT -> return snap()
        }
        val scale = speedScale.coerceIn(0.5f, 1.5f)
        return spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = MotionStudioRuntime.stiffness(baseStiffness * scale * scale)
        )
    }
}
