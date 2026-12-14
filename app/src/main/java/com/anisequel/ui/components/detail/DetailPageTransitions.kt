package com.anisequel.ui.components.detail

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.anisequel.ui.components.expressive.ExpressiveMotion

/** A short, directional hand-off between the title page's readable tabs. */
internal fun AnimatedContentTransitionScope<DetailPageTab>.detailTabTransition(): ContentTransform {
    val direction = detailTabDirection(initialState, targetState)
    val enter = fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
        slideInHorizontally(
            animationSpec = ExpressiveMotion.FastSpatialOffset,
            initialOffsetX = { width ->
                direction * width / 8
            }
        ) + scaleIn(
            initialScale = 0.985f,
            animationSpec = ExpressiveMotion.FastSpatial
        )
    val exit = fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
        slideOutHorizontally(
            animationSpec = ExpressiveMotion.FastSpatialOffset,
            targetOffsetX = { width ->
                -direction * width / 8
            }
        ) + scaleOut(
            targetScale = 0.99f,
            animationSpec = ExpressiveMotion.FastSpatial
        )

    // The tabs are full-screen lists. Animating their measured height made both
    // lazy lists re-layout during a swipe; only the draw-phase movement belongs here.
    return (enter togetherWith exit).using(null)
}
