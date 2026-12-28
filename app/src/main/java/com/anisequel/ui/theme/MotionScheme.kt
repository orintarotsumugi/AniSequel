package com.anisequel.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import com.anisequel.data.repository.MotionStyle
import com.anisequel.ui.components.expressive.MotionStudioRuntime

/**
 * Which step of a `MotionScheme` is being asked for. The Material contract has
 * three spatial and three effects slots; the app's
 * [com.anisequel.ui.components.expressive.ExpressiveMotion] tokens have a
 * matching fast/default/slow shape.
 */
private enum class MotionSlot { Fast, Default, Slow }

/**
 * A Material `MotionScheme` that actually matches the app's motion style.
 *
 * ## What this replaces
 *
 * The previous mapping sent every style to `MotionScheme.standard()` or
 * `MotionScheme.expressive()` and only `INSTANT` got a custom scheme. So
 * `SMOOTH` and `SNAPPY` were the same Material scheme, and `CHILL`, `FLOATY`
 * and `DREAMY` were all the library's one expressive preset - while every
 * app-driven spring read `ExpressiveMotion.speed` and behaved differently.
 * Built-in Material components (sheets, buttons, navigation, menus) were the half
 * of the app that ignored the Motion style preference, and the mismatch showed
 * most clearly on `SNAPPY` and `DREAMY` where the library's own curves are
 * neither as quick nor as soft as the app's tokens.
 *
 * Each style now supplies its own spatial and effects springs, derived from the
 * same damping and stiffness constants as `ExpressiveMotion`. Spatial springs
 * may bounce on the expressive styles; effects springs never do, because an
 * overshooting alpha or colour is a flicker rather than a flourish. `INSTANT`
 * remains `snap()` everywhere, so a reader who asked for reduced motion still
 * gets every library component in one frame.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class StyleMotionScheme(
    private val style: MotionStyle
) : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        spatialSpec(MotionSlot.Default)

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> =
        spatialSpec(MotionSlot.Fast)

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> =
        spatialSpec(MotionSlot.Slow)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
        effectsSpec(MotionSlot.Default)

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
        effectsSpec(MotionSlot.Fast)

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> =
        effectsSpec(MotionSlot.Slow)

    private fun <T> spatialSpec(slot: MotionSlot): FiniteAnimationSpec<T> {
        if (style == MotionStyle.INSTANT) return snap<T>()
        val (damping, stiffness) = when (style) {
            MotionStyle.SMOOTH ->
                Spring.DampingRatioNoBouncy to when (slot) {
                    MotionSlot.Slow -> Spring.StiffnessMediumLow
                    else -> Spring.StiffnessMedium
                }
            MotionStyle.SNAPPY ->
                Spring.DampingRatioNoBouncy to when (slot) {
                    MotionSlot.Slow -> Spring.StiffnessMedium
                    else -> Spring.StiffnessHigh
                }
            MotionStyle.CHILL ->
                Spring.DampingRatioMediumBouncy to when (slot) {
                    MotionSlot.Slow -> Spring.StiffnessMediumLow
                    else -> Spring.StiffnessMedium
                }
            MotionStyle.FLOATY ->
                Spring.DampingRatioLowBouncy to Spring.StiffnessLow
            MotionStyle.DREAMY ->
                Spring.DampingRatioLowBouncy to Spring.StiffnessVeryLow
            MotionStyle.INSTANT -> return snap<T>()
        }
        // Motion studio's spring mapping scales the same resolved numbers the
        // app tokens use, so M3 components and app-driven motion stay one feel.
        val studio = MotionStudioRuntime.settings
        val tunedDamping = (damping * (1f - (studio.springBounce - 0.5f) * 1.6f))
            .coerceIn(0.15f, 1f)
        val tunedStiffness = (stiffness * studio.springStiffness).coerceAtLeast(1f)
        return spring<T>(dampingRatio = tunedDamping, stiffness = tunedStiffness)
    }

    private fun <T> effectsSpec(slot: MotionSlot): FiniteAnimationSpec<T> {
        if (style == MotionStyle.INSTANT) return snap<T>()
        val stiffness = when (style) {
            MotionStyle.SMOOTH -> Spring.StiffnessMedium
            MotionStyle.SNAPPY -> Spring.StiffnessHigh
            MotionStyle.CHILL -> when (slot) {
                MotionSlot.Fast -> Spring.StiffnessMedium
                MotionSlot.Default -> Spring.StiffnessMediumLow
                MotionSlot.Slow -> Spring.StiffnessLow
            }
            MotionStyle.FLOATY -> Spring.StiffnessLow
            MotionStyle.DREAMY -> Spring.StiffnessVeryLow
            MotionStyle.INSTANT -> return snap<T>()
        }
        val tunedStiffness = (stiffness * MotionStudioRuntime.settings.springStiffness)
            .coerceAtLeast(1f)
        return spring<T>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = tunedStiffness
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun motionSchemeFor(style: MotionStyle): MotionScheme =
    StyleMotionScheme(style)
