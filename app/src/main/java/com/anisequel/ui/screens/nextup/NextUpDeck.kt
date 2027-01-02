package com.anisequel.ui.screens.nextup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.anisequel.domain.discovery.DiscoveryCollection
import com.anisequel.domain.discovery.DiscoveryFact
import com.anisequel.domain.discovery.DiscoveryMedia
import com.anisequel.domain.discovery.FilterSuggestion
import com.anisequel.domain.discovery.FilterSummary
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveMotion
import com.anisequel.ui.components.nova.NovaSurface
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import com.anisequel.ui.components.expressive.ExpressiveShapes

@Composable
fun NextUpDeck(
    state: NextUpUiState,
    onDecide: (DiscoveryMedia, DiscoveryCollection) -> Unit,
    onUndo: () -> Unit,
    onOpenFilters: () -> Unit,
    onOpenDetail: (DiscoveryMedia) -> Unit,
    onOpenCollections: (DiscoveryCollection) -> Unit,
    onApplySuggestion: (FilterSuggestion) -> Unit,
    onClearFilters: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val current = state.current
    Column(modifier = modifier.fillMaxSize()) {
        DeckToolbar(
            remaining = state.deckCards.size,
            canUndo = current.document.undo != null,
            onUndo = onUndo
        )
        if (state.filterSummary.isNotEmpty()) {
            ActiveFilterSummary(
                summaries = state.filterSummary,
                onOpenFilters = onOpenFilters
            )
        }
        if (current.loaded) {
            current.error?.let { message ->
                NextUpRefreshFailure(
                    message = message,
                    onRetry = onRetry,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            }
        }

        when {
            !current.loaded && current.loading -> NextUpLoading(
                title = "Building your ${state.selectedType.label.lowercase()} deck",
                body = "Reading every title in Planning. Nothing is skipped or invented.",
                modifier = Modifier.weight(1f)
            )
            current.error != null && !current.loaded -> NextUpMessage(
                icon = AppVectorIcons.Warning,
                title = "Couldn't load your Planning list",
                body = current.error,
                modifier = Modifier.weight(1f),
                actionLabel = "Try again",
                onAction = onRetry
            )

            !current.loaded -> NextUpLoading(
                title = "Building your ${state.selectedType.label.lowercase()} deck",
                body = "Reading every title in Planning. Nothing is skipped or invented.",
                modifier = Modifier.weight(1f)
            )
            current.pool.isEmpty() -> NextUpMessage(
                icon = AppVectorIcons.BookmarkAdd,
                title = "Nothing planned yet",
                body = "Add titles to ${state.selectedType.label} Planning on AniList, then " +
                    "come back. Next Up only draws from that list.",
                modifier = Modifier.weight(1f),
                actionLabel = "Refresh",
                onAction = onRetry
            )

            state.matchingPool.isEmpty() && state.activeFilterCount > 0 ->
                NextUpNoMatches(
                    suggestions = current.suggestions,
                    summaries = state.filterSummary,
                    poolSize = current.pool.size,
                    onApplySuggestion = onApplySuggestion,
                    onOpenFilters = onOpenFilters,
                    onClearFilters = onClearFilters,
                    modifier = Modifier.weight(1f)
                )

            state.deckCards.isEmpty() -> NextUpMessage(
                icon = AppVectorIcons.CheckCircle,
                title = "Deck finished",
                body = "Every title that passes your filters is already in a collection. " +
                    "Restore one from Next Queue, or undo your last decision.",
                modifier = Modifier.weight(1f),
                actionLabel = "Open Next Queue",
                onAction = { onOpenCollections(DiscoveryCollection.QUEUE) },
                secondaryLabel = if (current.document.undo != null) "Undo last decision" else null,
                onSecondary = if (current.document.undo != null) onUndo else null
            )

            else -> DeckStack(
                state = state,
                onDecide = onDecide,
                onOpenDetail = onOpenDetail,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DeckToolbar(
    remaining: Int,
    canUndo: Boolean,
    onUndo: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (remaining == 1) "1 card left" else "$remaining cards left",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onUndo, enabled = canUndo) {
            Icon(
                imageVector = AppVectorIcons.Undo,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Undo")
        }
    }
}

@Composable
fun ActiveFilterSummary(
    summaries: List<FilterSummary>,
    onOpenFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 2.dp)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(
                role = Role.Button,
                onClickLabel = "Open filters",
                onClick = onOpenFilters
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppVectorIcons.Filter,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = summaries.joinToString(" · ") { "${it.label}: ${it.value}" },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = AppVectorIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun DeckStack(
    state: NextUpUiState,
    onDecide: (DiscoveryMedia, DiscoveryCollection) -> Unit,
    onOpenDetail: (DiscoveryMedia) -> Unit,
    modifier: Modifier = Modifier
) {
    val cards = state.deckCards
    val top = cards.first()
    // Held above the card so the backdrop can follow the drag without
    // recomposing the card on every pointer sample. Only the draw phase reads
    // it, and a new top card gets a fresh zero offset.
    val drag = remember(top.key) { mutableStateOf(Offset.Zero) }
    var exit by remember { mutableStateOf<ExitCard?>(null) }
    val exitToken = remember { AtomicLong() }

    fun commit(action: NextUpSwipe, startX: Float, startY: Float) {
        if (exit != null) return
        exit = ExitCard(
            media = top,
            action = action,
            startX = startX,
            startY = startY,
            token = exitToken.incrementAndGet()
        )
        onDecide(top, action.collection)
    }

    Column(modifier = modifier.padding(horizontal = 18.dp)) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val threshold = (widthPx * 0.24f).coerceAtLeast(with(density) { 64.dp.toPx() })

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // Back cards are static and non-interactive: the stack promises
                // "more where this came from", and a tap two layers down would be
                // a hidden second way to decide.
                cards.getOrNull(2)?.let { media -> StackLayer(media = media, depth = 2) }
                cards.getOrNull(1)?.let { media -> StackLayer(media = media, depth = 1) }
                TopCardLayer(
                    media = top,
                    facts = state.adapter.facts(top),
                    onClick = { onOpenDetail(top) },
                    widthPx = widthPx,
                    thresholdPx = threshold,
                    enabled = exit == null,
                    drag = drag,
                    onCommit = ::commit
                )
                // Above the card, below the exit animation: the wash reads as the
                // room lighting up the edge the card is being pulled toward.
                DeckSwipeGlow(
                    // Keep the edge lit while the card flies out: the decision
                    // has landed, but the room should finish the gesture with it.
                    drag = { exit?.let { Offset(it.startX, it.startY) } ?: drag.value },
                    thresholdPx = threshold,
                    modifier = Modifier.matchParentSize()
                )

                exit?.let { leaving ->
                    ExitOverlay(
                        exit = leaving,
                        facts = state.adapter.facts(leaving.media),
                        widthPx = widthPx,
                        heightPx = heightPx,
                        onFinished = { exit = null }
                    )
                }
            }
        }

        SwipeLegend(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
        DeckActions(
            title = top.title,
            enabled = exit == null,
            onSave = { commit(NextUpSwipe.SAVE, 0f, 0f) },
            onQueue = { commit(NextUpSwipe.QUEUE, 0f, 0f) },
            onReject = { commit(NextUpSwipe.REJECT, 0f, 0f) }
        )
        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun StackLayer(media: DiscoveryMedia, depth: Int) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = (depth * 7).dp, vertical = (depth * 5).dp)
            .graphicsLayer {
                scaleX = 1f - depth * 0.035f
                scaleY = 1f - depth * 0.035f
                translationY = depth * 8.dp.toPx()
                alpha = 1f - depth * 0.18f
            }
    ) {
        // The two cards behind the top one are deliberately poster-only. They
        // used to be full DiscoveryCards with a no-op click each: that composed
        // titles, synopses and two extra click targets underneath the real card,
        // so a screen reader could focus a card that could not be tapped.
        NovaSurface(shape = RoundedCornerShape(ExpressiveShapes.ExtraLargeIncreasedCorner)) {
            NextUpCover(
                media = media,
                modifier = Modifier.fillMaxSize(),
                corner = ExpressiveShapes.NoneCorner
            )
        }
    }
}

@Composable
private fun TopCardLayer(
    media: DiscoveryMedia,
    facts: List<DiscoveryFact>,
    onClick: () -> Unit,
    widthPx: Float,
    thresholdPx: Float,
    enabled: Boolean,
    drag: MutableState<Offset>,
    onCommit: (NextUpSwipe, Float, Float) -> Unit
) {
    val entrance = remember(media.key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(media.key) {
        entrance.animateTo(1f, ExpressiveMotion.BouncySpatial)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val entered = entrance.value
                alpha = entered
                scaleX = 0.94f + entered * 0.06f
                scaleY = 0.94f + entered * 0.06f
                translationX = drag.value.x
                translationY = drag.value.y + (1f - entered) * 24.dp.toPx()
                rotationZ = nextUpDragRotation(drag.value.x, widthPx)
            }
            .then(
                if (enabled) {
                    Modifier.pointerInput(media.key, widthPx, thresholdPx) {
                        var settleJob: Job? = null
                        fun settle() {
                            settleJob?.cancel()
                            settleJob = scope.launch {
                                val start = drag.value
                                // The effects token, not the spatial one: this fraction
                                // is a position returning to rest, and a bouncy spring
                                // (the default CHILL `FastSpatial`) overshoots past 1,
                                // which swings the card through rest to the opposite
                                // side before it settles — the cancelled-swipe settle
                                // `QuickAddGestures` already pins to `FastEffects` for.
                                animate(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = ExpressiveMotion.FastEffects
                                ) { value, _ ->
                                    drag.value = start * (1f - value.coerceIn(0f, 1f))
                                }
                            }
                        }
                        detectDragGestures(
                            onDragStart = { settleJob?.cancel() },
                            onDrag = { change, amount ->
                                change.consume()
                                // A plain state write, not a coroutine per pointer
                                // event: the old Animatable.snapTo launched one job
                                // per frame and could overtake the next drag sample.
                                drag.value += amount
                            },
                            onDragEnd = {
                                val action = nextUpSwipeDecision(
                                    dx = drag.value.x,
                                    dy = drag.value.y,
                                    thresholdPx = thresholdPx
                                )
                                if (action == NextUpSwipe.NONE) {
                                    settle()
                                } else {
                                    onCommit(action, drag.value.x, drag.value.y)
                                }
                            },
                            onDragCancel = { settle() }
                        )
                    }
                } else {
                    Modifier
                }
            )
            .testTag("next_up_deck_card")
    ) {
        DiscoveryCard(
            media = media,
            facts = facts,
            onClick = onClick,
            modifier = Modifier.fillMaxSize()
        )
        SwipeStamp(
            text = "SAVE",
            color = NextUpSaveGreen,
            contentColor = NextUpSaveInk,
            alignment = Alignment.CenterEnd,
            progress = {
                if (drag.value.x > 0f && abs(drag.value.x) > abs(drag.value.y)) {
                    nextUpSwipeProgress(drag.value.x, drag.value.y, thresholdPx)
                } else {
                    0f
                }
            }
        )
        SwipeStamp(
            text = "QUEUE",
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            alignment = Alignment.Center,
            progress = {
                if (drag.value.y < 0f && abs(drag.value.y) > abs(drag.value.x)) {
                    nextUpSwipeProgress(drag.value.x, drag.value.y, thresholdPx)
                } else {
                    0f
                }
            }
        )
        SwipeStamp(
            text = "NOT FOR ME",
            color = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            alignment = Alignment.CenterStart,
            progress = {
                if (drag.value.x < 0f && abs(drag.value.x) > abs(drag.value.y)) {
                    nextUpSwipeProgress(drag.value.x, drag.value.y, thresholdPx)
                } else {
                    0f
                }
            }
        )
    }
}

/**
 * The word the card would land on, faded and scaled in as the drag approaches
 * the threshold. The alpha is read inside `graphicsLayer` so a drag invalidates
 * the layer rather than recomposing the card on every pointer event.
 */
@Composable
private fun SwipeStamp(
    text: String,
    color: Color,
    contentColor: Color,
    alignment: Alignment,
    progress: () -> Float
) {
    // The stamps are drag feedback, not content. Without this they stayed in the
    // semantics tree at zero alpha, so TalkBack could read "SAVE QUEUE NOT FOR ME"
    // over every card even when no finger was down.
    Box(modifier = Modifier.fillMaxSize().clearAndSetSemantics {}) {
        Box(
            modifier = Modifier
                .align(alignment)
                .padding(horizontal = 22.dp)
                .graphicsLayer {
                    val value = progress()
                    alpha = value
                    scaleX = 0.86f + value * 0.14f
                    scaleY = 0.86f + value * 0.14f
                }
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = contentColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(ExpressiveShapes.MediumCorner))
                    .background(color.copy(alpha = 0.94f))
                    .padding(horizontal = 13.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun ExitOverlay(
    exit: ExitCard,
    facts: List<DiscoveryFact>,
    widthPx: Float,
    heightPx: Float,
    onFinished: () -> Unit
) {
    val progress = remember(exit.token) { Animatable(0f) }
    LaunchedEffect(exit.token) {
        progress.animateTo(1f, ExpressiveMotion.FastSpatial)
        onFinished()
    }
    val target = exit.action.target(widthPx, heightPx)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress.value
                val x = lerp(exit.startX, target.x, p)
                translationX = x
                translationY = lerp(exit.startY, target.y, p)
                rotationZ = nextUpDragRotation(x, widthPx) * 1.5f
                alpha = 1f - p
            }
    ) {
        DiscoveryCard(
            media = exit.media,
            facts = facts,
            onClick = null,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private data class ExitCard(
    val media: DiscoveryMedia,
    val action: NextUpSwipe,
    val startX: Float,
    val startY: Float,
    val token: Long
)

private val NextUpSwipe.collection: DiscoveryCollection
    get() = when (this) {
        NextUpSwipe.SAVE -> DiscoveryCollection.SAVED
        NextUpSwipe.QUEUE -> DiscoveryCollection.QUEUE
        NextUpSwipe.REJECT -> DiscoveryCollection.NOT_INTERESTED
        NextUpSwipe.NONE -> error("A settled card has no collection")
    }

private fun NextUpSwipe.target(widthPx: Float, heightPx: Float): Offset = when (this) {
    NextUpSwipe.SAVE -> Offset(widthPx * 1.25f, 0f)
    NextUpSwipe.QUEUE -> Offset(0f, -heightPx * 1.2f)
    NextUpSwipe.REJECT -> Offset(-widthPx * 1.25f, 0f)
    NextUpSwipe.NONE -> Offset.Zero
}

/**
 * A directional wash over the stack. The card carries the gesture, but the
 * room should answer it too: red gathers on the left for Not for me, green on
 * the right for Save, and the theme's primary rises from the top for Queue.
 * It is driven by the same 0..1 threshold progress as the stamp, so the two
 * cannot disagree about whether a release will decide the card.
 */
@Composable
private fun DeckSwipeGlow(
    drag: () -> Offset,
    thresholdPx: Float,
    modifier: Modifier = Modifier
) {
    val queueColor = MaterialTheme.colorScheme.primary
    val rejectColor = MaterialTheme.colorScheme.error
    Box(
        modifier = modifier.drawBehind {
            val offset = drag()
            val horizontal = abs(offset.x) > abs(offset.y)
            val progress = nextUpSwipeProgress(offset.x, offset.y, thresholdPx)
            if (progress <= 0f) return@drawBehind
            when {
                horizontal && offset.x < 0f -> drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            rejectColor.copy(alpha = 0.34f * progress),
                            rejectColor.copy(alpha = 0f)
                        ),
                        startX = 0f,
                        endX = size.width * 0.58f
                    )
                )

                horizontal && offset.x > 0f -> drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            NextUpSaveGreen.copy(alpha = 0f),
                            NextUpSaveGreen.copy(alpha = 0.34f * progress)
                        ),
                        startX = size.width * 0.42f,
                        endX = size.width
                    )
                )

                offset.y < 0f -> drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            queueColor.copy(alpha = 0.30f * progress),
                            queueColor.copy(alpha = 0f)
                        ),
                        startY = 0f,
                        endY = size.height * 0.62f
                    )
                )
            }
        }
    )
}

private val NextUpSaveGreen = Color(0xFF2FBF71)
private val NextUpSaveInk = Color(0xFF06301C)

@Composable
private fun SwipeLegend(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        LegendItem("Left", "Not for me", AppVectorIcons.Close, MaterialTheme.colorScheme.error)
        LegendItem("Up", "Queue", AppVectorIcons.StepUp, MaterialTheme.colorScheme.primary)
        LegendItem("Right", "Save", AppVectorIcons.BookmarkAdd, NextUpSaveGreen)
    }
}

@Composable
private fun LegendItem(direction: String, action: String, icon: ImageVector, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "$direction · $action",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun DeckActions(
    title: String,
    enabled: Boolean,
    onSave: () -> Unit,
    onQueue: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DeckAction(
            icon = AppVectorIcons.Close,
            label = "Not interested",
            description = "Not interested in $title",
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
            enabled = enabled,
            onClick = onReject
        )
        DeckAction(
            icon = AppVectorIcons.StepUp,
            label = "Next queue",
            description = "Add $title to Next Queue",
            container = MaterialTheme.colorScheme.primary,
            content = MaterialTheme.colorScheme.onPrimary,
            enabled = enabled,
            onClick = onQueue,
            large = true
        )
        DeckAction(
            icon = AppVectorIcons.BookmarkAdd,
            label = "Save",
            description = "Save $title for later",
            container = NextUpSaveGreen,
            content = NextUpSaveInk,
            enabled = enabled,
            onClick = onSave
        )
    }
}

@Composable
private fun DeckAction(
    icon: ImageVector,
    label: String,
    description: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    large: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(if (large) 64.dp else 54.dp)
                .clip(CircleShape)
                .background(if (enabled) container else container.copy(alpha = 0.4f))
                .semantics { contentDescription = description }
                .clickable(enabled = enabled, onClickLabel = description, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(if (large) 28.dp else 23.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
