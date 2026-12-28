package com.anisequel.ui.navigation

import com.anisequel.data.repository.UiPageTransition
import com.anisequel.ui.components.expressive.MotionStudioRuntime

/**
 * Reads Motion studio's open/close transition choices for route containers.
 *
 * The transition lambdas are called by `AnimatedContent` and `NavHost`; reading
 * the snapshot state here means changing the setting recomposes the host with
 * the new transition rather than only after a restart. Speed is clamped once
 * here so a hand-edited preference cannot make a page move impossibly fast or
 * endless.
 */
internal fun motionStudioTransitionKind(): UiPageTransition =
    MotionStudioRuntime.settings.uiTransition

/** Stiffness multiplier for a page arriving (push, or a revealed page going back). */
internal fun motionStudioOpenSpeed(): Float =
    MotionStudioRuntime.settings.uiOpenSpeed.coerceIn(0.5f, 1.5f)

/** Stiffness multiplier for a page leaving on Back. */
internal fun motionStudioCloseSpeed(): Float =
    MotionStudioRuntime.settings.uiCloseSpeed.coerceIn(0.5f, 1.5f)
