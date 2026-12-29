package com.anisequel.ui.screens.settings

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.ui.unit.IntOffset
import com.anisequel.data.repository.MotionStudioSettings
import com.anisequel.data.repository.UiPageTransition
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.expressive.PageMotionTokens
import com.anisequel.ui.navigation.motionStudioCloseSpeed
import com.anisequel.ui.navigation.motionStudioOpenSpeed
import com.anisequel.ui.navigation.motionStudioTransitionKind

/**
 * The motion of going one level deeper in Settings, of coming back out, and of
 * hopping between pages at the same level.
 *
 * Split out of `SettingsScreen.kt` because it changes for a different reason:
 * that file is the shelf and its pages, this one is how a level move reads. The
 * screen itself reached the size ceiling AGENTS.md sets with the helper still
 * inlined, and `ThemeTab` and the Interface shelf share the same helper, so it
 * belongs to none of them.
 *
 * One definition rather than one per level: the Interface page opens its own
 * sub-pages (`InterfaceTab`), and a page that pushed sideways into a part which
 * then faded in place would read as two different navigations on the way in and
 * back out of the same settings screen.
 *
 * Branched on the move rather than by negating one pair: a push travels
 * sideways, a pop drops away, and a hop between two pages at the same depth is
 * neither. The old single pair - and the `targetState != null` test that chose
 * its halves - made Back a second push that happened to run the other way, and
 * made every same-level hop (a search result jumping Appearance -> Account,
 * both non-null) take the deeper animation. See [settingsLevelMove].
 *
 * Height snaps (`sizeTransform = null`) in every branch: a page settling its
 * scroll while the container animated its height caused crashes in the past.
 * These pages are scrollable columns whose size does not change between
 * levels, so the default transform would remeasure both trees every frame for
 * a height that never moves.
 *
 * Every scale settles ([ExpressiveMotion.SettleSpatial]) rather than bouncing:
 * these pages are full-screen, so an overshooting scale-in crosses the display
 * edge and shrinks back - the same failure the route transitions and the cover
 * viewer already fixed with this token.
 */
internal enum class SettingsLevelMove { OPEN, CLOSE, PEER }

/**
 * Which kind of level move a pair of states is.
 *
 * Depth is a property of the *pair*, not of the destination: [SettingsLevelMove.OPEN]
 * is null -> page, [SettingsLevelMove.CLOSE] is page -> null, and anything else
 * - page -> other page, or null -> null, which `AnimatedContent` never animates
 * because the content key is unchanged - is a [SettingsLevelMove.PEER] hop at
 * one depth.
 *
 * This used to read `targetState != null`, which is true for a peer hop as well
 * as for an opening, so a hop always took the push animation: the destination
 * arrived as though it were a level deeper than the page it replaced, and the
 * page it replaced left as though it had been covered, when neither happened.
 * Pure over the two states so `SettingsTransitionsTest` can pin the table.
 */
internal fun settingsLevelMove(initialState: Any?, targetState: Any?): SettingsLevelMove = when {
    initialState == null && targetState != null -> SettingsLevelMove.OPEN
    initialState != null && targetState == null -> SettingsLevelMove.CLOSE
    else -> SettingsLevelMove.PEER
}

/**
 * The transition for [settingsLevelMove], at every depth the shelves share it.
 *
 * Going back is deliberately *not* the push reversed. A pop drops the page off
 * the bottom edge as it fades while the shelf stays put, settling back to full
 * size in place: the page is a sheet being lifted away, not a second card
 * sliding in from the opposite side. A reversed horizontal pair - shelf in
 * from the left, page out to the right - made Back look like another push that
 * happened to be going the other way, which is the one thing a back gesture
 * must never look like. This drop is the design the Settings KDoc always
 * described; an earlier polish pass replaced it with the reversed pair and
 * left the description behind, so both halves are restored here.
 *
 * The dropped page also stays *on top* while it leaves
 * (`targetContentZIndex = -1` on the returning shelf): the shelf is what is
 * being uncovered, so it must draw underneath the falling page and be revealed
 * by it, not fade in over it. The push is the opposite - the arriving page is
 * on top, which is the default.
 */
internal fun AnimatedContentTransitionScope<*>.settingsLevelTransition(
    settings: MotionStudioSettings? = null
): ContentTransform {
    // Motion studio's live page preview passes its draft explicitly; the real
    // Settings transitions keep reading the stored runtime via null.
    val kind = settings?.uiTransition ?: motionStudioTransitionKind()
    val transition: ContentTransform = when (settingsLevelMove(initialState, targetState)) {
        SettingsLevelMove.OPEN -> {
            // The arriving page takes the larger share of the travel and the
            // shelf recedes less, so the direction reads as one page covering
            // the other rather than two cards swapping places. The shelf also
            // settles to 97%, the exact value CLOSE returns it from, so going
            // back and forth never jumps at either hand-off.
            val speed = (settings?.uiOpenSpeed ?: motionStudioOpenSpeed()).coerceIn(0.5f, 1.5f)
            val fade = settingsFade(speed, settings)
            val slide = settingsSlide(speed, settings)
            val settle = settingsScale(speed, settings)
            val slideIn = slideInHorizontally(animationSpec = slide) { width -> width / 3 }
            val slideOut = slideOutHorizontally(animationSpec = slide) { width -> -width / 5 }
            val scaleInPart = scaleIn(initialScale = 0.97f, animationSpec = settle)
            val scaleOutPart = scaleOut(targetScale = 0.97f, animationSpec = settle)
            val enter = when (kind) {
                UiPageTransition.SLIDE_SCALE -> fadeIn(fade) + slideIn + scaleInPart
                UiPageTransition.SLIDE -> fadeIn(fade) + slideIn
                UiPageTransition.SCALE -> fadeIn(fade) + scaleInPart
                UiPageTransition.FADE -> fadeIn(fade)
            }
            val exit = when (kind) {
                UiPageTransition.SLIDE_SCALE -> fadeOut(fade) + slideOut + scaleOutPart
                UiPageTransition.SLIDE -> fadeOut(fade) + slideOut
                UiPageTransition.SCALE -> fadeOut(fade) + scaleOutPart
                UiPageTransition.FADE -> fadeOut(fade)
            }
            (enter togetherWith exit) using null
        }
        SettingsLevelMove.CLOSE -> {
            // The shelf returns in place - no travel at all, only the settle
            // back from the 97% it shrank to when the page covered it, which is
            // the exact reverse of the push above. The page leaves downwards:
            // the outgoing page falls a tenth of its height, shrinks slightly
            // away from the reader and fades, so only one surface is moving and
            // the eye knows which one left.
            val speed = (settings?.uiCloseSpeed ?: motionStudioCloseSpeed()).coerceIn(0.5f, 1.5f)
            val fade = settingsFade(speed, settings)
            val slide = settingsSlide(speed, settings)
            val settle = settingsScale(speed, settings)
            val enter = if (kind == UiPageTransition.FADE || kind == UiPageTransition.SLIDE) {
                fadeIn(fade)
            } else {
                fadeIn(fade) + scaleIn(initialScale = 0.97f, animationSpec = settle)
            }
            val drop = slideOutVertically(animationSpec = slide) { height -> height / 10 }
            val leaveScale = scaleOut(targetScale = 0.96f, animationSpec = settle)
            val exit = when (kind) {
                UiPageTransition.FADE -> fadeOut(fade)
                UiPageTransition.SCALE -> fadeOut(fade) + leaveScale
                UiPageTransition.SLIDE -> fadeOut(fade) + drop
                UiPageTransition.SLIDE_SCALE -> fadeOut(fade) + drop + leaveScale
            }
            ContentTransform(
                targetContentEnter = enter,
                initialContentExit = exit,
                targetContentZIndex = -1f,
                sizeTransform = null
            )
        }
        SettingsLevelMove.PEER -> {
            // Same depth, no stack direction to claim: neither page is deeper
            // than the other, so neither pushes in nor drops away. A crossfade
            // with a small settle and a slight vertical drift says
            // "replaced" without suggesting a stack direction, which is the only
            // true thing about the move.
            val speed = (settings?.uiOpenSpeed ?: motionStudioOpenSpeed()).coerceIn(0.5f, 1.5f)
            val fade = settingsFade(speed, settings)
            val slide = settingsSlide(speed, settings)
            val settle = settingsScale(speed, settings)
            val driftIn = slideInVertically(animationSpec = slide) { height -> height / 24 }
            val driftOut = slideOutVertically(animationSpec = slide) { height -> -height / 24 }
            val scaleInPart = scaleIn(initialScale = 0.98f, animationSpec = settle)
            val scaleOutPart = scaleOut(targetScale = 0.98f, animationSpec = settle)
            val enter = when (kind) {
                UiPageTransition.SLIDE_SCALE -> fadeIn(fade) + driftIn + scaleInPart
                UiPageTransition.SLIDE -> fadeIn(fade) + driftIn
                UiPageTransition.SCALE -> fadeIn(fade) + scaleInPart
                UiPageTransition.FADE -> fadeIn(fade)
            }
            val exit = when (kind) {
                UiPageTransition.SLIDE_SCALE -> fadeOut(fade) + driftOut + scaleOutPart
                UiPageTransition.SLIDE -> fadeOut(fade) + driftOut
                UiPageTransition.SCALE -> fadeOut(fade) + scaleOutPart
                UiPageTransition.FADE -> fadeOut(fade)
            }
            (enter togetherWith exit) using null
        }
    }
    return transition
}

private fun settingsFade(
    speedScale: Float,
    settings: MotionStudioSettings?
): FiniteAnimationSpec<Float> =
    if (settings == null && speedScale == 1f) {
        ExpressiveMotion.FastEffects
    } else {
        PageMotionTokens.fade(fast = true, speedScale = speedScale, settings = settings)
    }

private fun settingsSlide(
    speedScale: Float,
    settings: MotionStudioSettings?
): FiniteAnimationSpec<IntOffset> =
    if (settings == null && speedScale == 1f) {
        ExpressiveMotion.FastSpatialOffset
    } else {
        PageMotionTokens.slide(fast = true, speedScale = speedScale, settings = settings)
    }

private fun settingsScale(
    speedScale: Float,
    settings: MotionStudioSettings?
): FiniteAnimationSpec<Float> =
    if (settings == null && speedScale == 1f) {
        ExpressiveMotion.SettleSpatial
    } else {
        PageMotionTokens.scale(speedScale, settings = settings)
    }
