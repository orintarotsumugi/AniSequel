package com.anisequel.domain.usecase

/**
 * How long the app must be in the foreground before the star request is made.
 *
 * Ten minutes is long enough that the reader has actually used the app (the
 * prompt is not part of the first run) and short enough that a normal session
 * sees it once. The constant lives here rather than in the composable so the
 * threshold can be tested without a clock or a Compose host.
 */
const val STAR_PROMPT_USAGE_THRESHOLD_MS: Long = 10 * 60 * 1000L

/**
 * Whether the "star AniSequel on GitHub" prompt should be shown now.
 *
 * Kept as a pure predicate so the three reasons not to show it - a permanent
 * "never show again", an ask already made this launch, and not enough
 * foreground time - cannot drift apart between the timer and the host.
 */
fun starPromptDue(
    accumulatedForegroundMs: Long,
    dismissedForGood: Boolean,
    promptedThisRun: Boolean
): Boolean = !dismissedForGood &&
    !promptedThisRun &&
    accumulatedForegroundMs >= STAR_PROMPT_USAGE_THRESHOLD_MS
