package com.anisequel.ui.components.expressive

import androidx.compose.animation.core.Spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.anisequel.data.repository.MotionStudioSettings

/**
 * The Motion studio settings the running app is animating with.
 *
 * The same shape as [ExpressiveMotion.speed]: snapshot state written once by
 * `AniSequelTheme` from the stored [MotionStudioSettings] and read by every
 * token, transition and cover flight. A screen's live preview passes its draft
 * values explicitly instead of writing this object, so dragging a slider cannot
 * re-animate the whole app until the value is stored.
 */
object MotionStudioRuntime {
    var settings: MotionStudioSettings by mutableStateOf(MotionStudioSettings.DEFAULT)

    /** Shared spring stiffness scaled by the studio's multiplier. */
    fun stiffness(base: Float): Float =
        (base * settings.springStiffness).coerceAtLeast(1f)

    /**
     * Shared spring damping mapped from the 0..1 bounce slider.
     *
     * 0.5 leaves the shipped damping untouched; 1 lowers it to a fifth (a
     * visible overshoot), 0 raises it to overdamped. `noOvershoot` always wins:
     * the press-down half and every alpha/colour spring must stay non-bouncy
     * regardless of what the studio asks for.
     */
    fun damping(base: Float, noOvershoot: Boolean = false): Float {
        if (noOvershoot) return Spring.DampingRatioNoBouncy
        val factor = 1f - (settings.springBounce - 0.5f) * 1.6f
        return (base * factor).coerceIn(0.15f, 1f)
    }
}
