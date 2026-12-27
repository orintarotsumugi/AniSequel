package com.anisequel.ui.components

import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.anisequel.data.network.RateLimitNotice
import com.anisequel.domain.notices.RateLimitCooldown
import com.anisequel.ui.components.expressive.ExpressiveMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * The Activity-scoped state for one rate-limit episode.
 *
 * The toast outlives a rotation: the deadline is an elapsed-realtime instant,
 * not a coroutine delay, so a configuration change or a trip to the background
 * resumes on the right second instead of restarting the countdown. The ViewModel
 * is scoped to the Activity by the host's `viewModel()` call, which is what
 * carries that across the recreation.
 *
 * ## Two taps
 *
 * The first tap collapses the card to the compact clock pill; the second hides
 * it. [collapsed] is kept through the hide so the exit animation slides away the
 * small pill rather than expanding back to the card it replaced. A newer
 * accepted report extends the deadline when it is longer; a shorter one is
 * ignored by [RateLimitCooldown.mergedDeadline]. A report inside an already
 * running episode does not undo the reader's collapse or dismissal - only a new
 * episode opens expanded again.
 */
internal class RateLimitToastViewModel : ViewModel() {

    var visible by mutableStateOf(false)
        private set
    var collapsed by mutableStateOf(false)
        private set
    var remainingSeconds by mutableIntStateOf(0)
        private set
    var progress by mutableFloatStateOf(0f)
        private set

    private var startedAtMillis = 0L
    private var deadlineMillis = 0L
    private var ticker: Job? = null

    fun onRateLimitReported(retryAfterSeconds: Int?) {
        val now = SystemClock.elapsedRealtime()
        val activeDeadline = if (deadlineMillis > now) deadlineMillis else null
        if (activeDeadline == null) {
            startedAtMillis = now
            collapsed = false
            visible = true
        }
        deadlineMillis = RateLimitCooldown.mergedDeadline(
            activeDeadlineMillis = activeDeadline,
            nowMillis = now,
            retryAfterSeconds = retryAfterSeconds
        )
        // Publish the first value before the ticker's coroutine is dispatched.
        // With only the loop below, the card's first composed frame read the
        // default `0` seconds and flashed "0:00" until the coroutine ran.
        publish(now)
        restartTicker()
    }

    /** First tap shrinks; the second tap on the compact pill hides it. */
    fun onToastTapped() {
        if (!visible) return
        if (!collapsed) {
            collapsed = true
        } else {
            visible = false
        }
    }

    private fun publish(nowMillis: Long) {
        val remaining = RateLimitCooldown.remainingMillis(deadlineMillis, nowMillis)
        val total = RateLimitCooldown.remainingMillis(deadlineMillis, startedAtMillis)
        remainingSeconds = RateLimitCooldown.remainingSeconds(remaining)
        progress = RateLimitCooldown.progress(remaining, total)
    }

    private fun restartTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val remaining = RateLimitCooldown.remainingMillis(deadlineMillis, now)
                if (remaining <= 0L) {
                    remainingSeconds = 0
                    progress = 0f
                    visible = false
                    break
                }
                publish(now)
                delay(RateLimitCooldown.nextTickDelayMillis(deadlineMillis, now))
            }
        }
    }

    override fun onCleared() {
        ticker?.cancel()
        ticker = null
    }
}

/**
 * Draws the in-app rate-limit countdown wherever the Activity is.
 *
 * Mounted once at the composition root beside the other app-wide dialogs, for
 * the same reason the system notices are: a 429 can arrive from a request no
 * screen owns, including a silent refresh or paging request on an open
 * `ModalBottomSheet`. A `Dialog` is its own window, so it draws above those
 * sheets; `FLAG_NOT_FOCUSABLE` and `FLAG_NOT_TOUCH_MODAL` plus a transparent
 * background keep it from stealing keyboard focus.
 *
 * In the compact state the dialog window itself shrinks to wrap the pill at the
 * top end of the screen. That is what makes touches outside the pill reach the
 * content underneath: a Wrap-Content window with `FLAG_NOT_TOUCH_MODAL` passes
 * every event outside its bounds straight through, while a match-parent window
 * can still swallow touches in its transparent area.
 */
@Composable
fun RateLimitToastHost(modifier: Modifier = Modifier) {
    val viewModel: RateLimitToastViewModel = viewModel()

    LaunchedEffect(viewModel) {
        RateLimitNotice.events.collect { retryAfterSeconds ->
            viewModel.onRateLimitReported(retryAfterSeconds)
        }
    }

    // The transition state is held here rather than inside the dialog so the
    // Dialog stays composed until the exit animation actually finishes. Watching
    // `viewModel.visible` alone would tear the window down the instant the timer
    // hit zero and cut the slide-out off on its first frame.
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = viewModel.visible

    if (!visibility.currentState && !visibility.targetState) return

    RateLimitToastDialog(
        visibility = visibility,
        collapsed = viewModel.collapsed,
        remainingSeconds = viewModel.remainingSeconds,
        progress = viewModel.progress,
        onTap = viewModel::onToastTapped,
        modifier = modifier
    )
}

@Composable
private fun RateLimitToastDialog(
    visibility: MutableTransitionState<Boolean>,
    collapsed: Boolean,
    remainingSeconds: Int,
    progress: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val attributes = window.attributes
            attributes.gravity = if (collapsed) {
                Gravity.TOP or Gravity.END
            } else {
                Gravity.TOP
            }
            attributes.width = if (collapsed) {
                WindowManager.LayoutParams.WRAP_CONTENT
            } else {
                WindowManager.LayoutParams.MATCH_PARENT
            }
            attributes.height = WindowManager.LayoutParams.WRAP_CONTENT
            attributes.dimAmount = 0f
            attributes.flags = attributes.flags or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            window.attributes = attributes
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setBackgroundDrawableResource(android.R.color.transparent)
        }

        val boxModifier = if (collapsed) {
            Modifier
                .wrapContentWidth(Alignment.End)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        }

        Box(
            modifier = boxModifier,
            contentAlignment = if (collapsed) Alignment.TopEnd else Alignment.TopCenter
        ) {
            AnimatedVisibility(
                visibleState = visibility,
                enter = slideInVertically(
                    animationSpec = ExpressiveMotion.FastSpatialOffset
                ) { height -> -height / 2 } +
                    fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleIn(
                        initialScale = 0.92f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    ),
                exit = slideOutVertically(
                    animationSpec = ExpressiveMotion.FastSpatialOffset
                ) { height -> -height / 2 } +
                    fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                    scaleOut(
                        targetScale = 0.94f,
                        animationSpec = ExpressiveMotion.FastSpatial
                    )
            ) {
                AnimatedContent(
                    targetState = collapsed,
                    transitionSpec = {
                        (fadeIn(animationSpec = ExpressiveMotion.FastEffects) +
                            scaleIn(
                                initialScale = 0.9f,
                                animationSpec = ExpressiveMotion.FastSpatial
                            )) togetherWith
                            (fadeOut(animationSpec = ExpressiveMotion.FastEffects) +
                                scaleOut(
                                    targetScale = 0.94f,
                                    animationSpec = ExpressiveMotion.FastSpatial
                                ))
                    },
                    label = "rate_limit_stage"
                ) { isCompact ->
                    if (isCompact) {
                        RateLimitCompactPill(
                            remainingSeconds = remainingSeconds,
                            onDismiss = onTap,
                            modifier = modifier
                        )
                    } else {
                        RateLimitToastCard(
                            remainingSeconds = remainingSeconds,
                            progress = progress,
                            onCollapse = onTap,
                            modifier = modifier
                        )
                    }
                }
            }
        }
    }
}
