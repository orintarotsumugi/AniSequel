package com.anisequel.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.model.MediaListEntryItem
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.domain.ui.HomeSequelStyle
import com.anisequel.domain.ui.MadeForYouStyle
import com.anisequel.domain.ui.NovaHomeSection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.expressiveShape
import com.anisequel.ui.components.expressive.rememberShapeMorphProgress
import kotlinx.coroutines.launch

/**
 * The order the new Home draws its four shelves in.
 *
 * Dragging happens here, not on Home: a long press on a live shelf fights the
 * vertical scroll and the rail's own swipe targets, and the reader would be
 * arranging the page while trying to read it. The rows carry a small drawing of
 * the real shelf instead of a generic list icon, so "Move Arriving above Missed
 * Sequels" is a picture before it is a gesture.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InterfaceNovaHomeSection(
    interfacePreferences: InterfacePreferences,
    /**
     * The reader's entries the shelf thumbs draw, like every other Interface
     * preview. The thumbs used to be colour bars because this section was never
     * handed the list; a shape drawn from the reader's own covers is the one
     * answer the ordering question is asked with.
     */
    previewEntries: List<MediaListEntryItem> = emptyList()
) {
    val scope = rememberCoroutineScope()
    val settings by interfacePreferences.settings.collectAsStateWithLifecycle(
        initialValue = InterfacePreferences.InterfaceSettings()
    )
    var order by remember(settings.novaHomeSectionOrder) {
        mutableStateOf(settings.novaHomeSectionOrder)
    }
    var dragged by remember { mutableStateOf<NovaHomeSection?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    // Rows are only a minimum height: a wrapped subtitle at a large reading
    // scale makes a row taller than its neighbours. The drag geometry used to
    // assume every slot was the same 84dp (76dp row + 8dp gap), so the first
    // swap subtracted the wrong pitch, the lifted row jumped away from the
    // finger, and the next target landed on the wrong neighbour. Measure the
    // rows and compute the pitch from what was actually laid out.
    val rowHeights = remember { mutableStateMapOf<NovaHomeSection, Int>() }
    val density = LocalDensity.current
    val spacingPx = with(density) { 8.dp.toPx() }
    val fallbackRowHeightPx = with(density) { (SectionRowHeight - 8.dp).toPx() }
    val haptics = LocalHapticFeedback.current

    fun commit() {
        val settled = order
        dragged = null
        dragOffset = 0f
        scope.launch { interfacePreferences.setNovaHomeSectionOrder(settled) }
    }

    fun handleDrag(section: NovaHomeSection, amountY: Float) {
        dragOffset += amountY
        val moved = reorderShelfOnDrag(
            order = order,
            section = section,
            dragOffset = dragOffset,
            rowHeights = rowHeights,
            spacingPx = spacingPx,
            fallbackRowHeightPx = fallbackRowHeightPx
        ) ?: return
        order = moved.order
        dragOffset = moved.dragOffset
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // While a row is being dragged the page must not scroll with the same
    // finger: the handle's drag detector and this column's vertical scroll
    // are two detectors on one gesture, and the reader lost that race - the
    // page scrolled, the row did not stick, and an upward drag read as the
    // shelf refusing to move. Off for the drag's length, on at the drop.
    SettingsScrollColumn(scrollEnabled = dragged == null) {
        HomeGreetingCard(
            showGreeting = settings.showHomeGreeting,
            onShowGreetingChange = { show ->
                scope.launch { interfacePreferences.setShowHomeGreeting(show) }
            }
        )
        NovaHomeShelvesCard(
            settings = settings,
            order = order,
            dragged = dragged,
            dragOffset = dragOffset,
            previewEntries = previewEntries,
            rowHeights = rowHeights,
            spacingPx = spacingPx,
            fallbackRowHeightPx = fallbackRowHeightPx,
            onDragStart = { section ->
                dragged = section
                dragOffset = 0f
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
            onDrag = { section, amountY -> handleDrag(section, amountY) },
            onDragEnd = { commit() },
            onShowRecommendationRailChange = { show ->
                scope.launch { interfacePreferences.setShowRecommendationRail(show) }
            }
        )
        MadeForYouStyleCard(
            settings = settings,
            previewEntries = previewEntries,
            onStyleSelected = { option ->
                scope.launch { interfacePreferences.setMadeForYouStyle(option) }
            }
        )
    }
}

@Composable
private fun HomeGreetingCard(
    showGreeting: Boolean,
    onShowGreetingChange: (Boolean) -> Unit
) {
    SectionCard(
        title = "Home greeting",
        icon = AppVectorIcons.Comment,
        iconShape = expressiveShape(ExpressiveShapes.burst),
        subtitle = "Show the rotating hello above your shortcuts when Home opens."
    ) {
        HomeGreetingPreview(enabled = showGreeting)
        Spacer(modifier = Modifier.height(12.dp))
        SwitchRow(
            title = "Show greeting",
            subtitle = "Off removes only the greeting block. Your shortcuts and " +
                "shelves keep their order and place.",
            checked = showGreeting,
            onCheckedChange = onShowGreetingChange,
            modifier = Modifier.testTag("show_home_greeting_switch")
        )
    }
}

@Composable
private fun NovaHomeShelvesCard(
    settings: InterfacePreferences.InterfaceSettings,
    order: List<NovaHomeSection>,
    dragged: NovaHomeSection?,
    dragOffset: Float,
    previewEntries: List<MediaListEntryItem>,
    rowHeights: MutableMap<NovaHomeSection, Int>,
    spacingPx: Float,
    fallbackRowHeightPx: Float,
    onDragStart: (NovaHomeSection) -> Unit,
    onDrag: (NovaHomeSection, Float) -> Unit,
    onDragEnd: () -> Unit,
    onShowRecommendationRailChange: (Boolean) -> Unit
) {
    SectionCard(
        title = "Home shelves",
        icon = AppVectorIcons.Tune,
        iconShape = expressiveShape(ExpressiveShapes.cookie),
        subtitle = "Drag a row by its handle. The preview shows the shelf you are moving."
    ) {
        Text(
            text = "Home draws these shelves in this order. Changes apply immediately.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier.testTag("nova_home_section_order"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            order.forEach { section ->
                // Keyed on the section, not the slot: without this the
                // Column reuses compositions by position, so the moment a
                // swap moved a row, the row landing in its slot inherited a
                // different section - and its pointerInput, keyed on the
                // section, restarted mid-gesture. A restarted drag detector
                // misses the pointer stream it was already following, the
                // drag died on the spot, and the page scroll took the
                // finger instead. With the key the composition (and its
                // detector) travels with the row it belongs to.
                key(section.storageValue) {
                    NovaShelfRow(
                        section = section,
                        isDragging = dragged == section,
                        dragOffset = dragOffset,
                        settings = settings,
                        previewEntries = previewEntries,
                        rowHeights = rowHeights,
                        spacingPx = spacingPx,
                        fallbackRowHeightPx = fallbackRowHeightPx,
                        onDragStart = { onDragStart(section) },
                        onDrag = { amountY -> onDrag(section, amountY) },
                        onDragEnd = onDragEnd
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        SwitchRow(
            title = "Made for You rail",
            subtitle = "Show the recommendation shelf on Home. Its own close button writes this switch.",
            checked = settings.showRecommendationRail,
            onCheckedChange = onShowRecommendationRailChange,
            modifier = Modifier.testTag("show_recommendation_rail_switch")
        )
    }
}

@Composable
private fun NovaShelfRow(
    section: NovaHomeSection,
    isDragging: Boolean,
    dragOffset: Float,
    settings: InterfacePreferences.InterfaceSettings,
    previewEntries: List<MediaListEntryItem>,
    rowHeights: MutableMap<NovaHomeSection, Int>,
    spacingPx: Float,
    fallbackRowHeightPx: Float,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    // The row outline morphs instead of snapping while it is lifted, using the
    // Material 3 Expressive shape helper. The progress is read only inside
    // graphicsLayer so the spring updates the layer rather than recomposing
    // the row.
    val rowShape = rememberShapeMorphProgress(
        active = isDragging,
        label = "nova_shelf_row_shape_${section.storageValue}"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            // A floor, not a fixed height: the row used to pin 76dp
            // and clip a two-line subtitle at a large reading scale.
            .heightIn(min = SectionRowHeight - 8.dp)
            .onSizeChanged { rowHeights[section] = it.height }
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                shape = ExpressiveShapes.morph(
                    from = ExpressiveShapes.largeIncreased,
                    to = ExpressiveShapes.extraLarge,
                    progress = rowShape.value
                )
                clip = true
                translationY = if (isDragging) dragOffset else 0f
                // A lifted row reads as lifted: a breath of scale
                // under the finger, in the draw phase, so the
                // reorder underneath it never re-lays-out.
                val lift = if (isDragging) 1.03f else 1f
                scaleX = lift
                scaleY = lift
            },
        color = if (isDragging) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shadowElevation = if (isDragging) 6.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("nova_home_section_${section.storageValue}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NovaSectionPreview(
                section = section,
                entries = previewEntries,
                sequelStyle = settings.homeSequelStyle,
                madeForYouStyle = settings.madeForYouStyle
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = section.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = AppVectorIcons.List,
                contentDescription = "Drag ${section.title} to reorder",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .testTag("nova_home_section_handle_${section.storageValue}")
                    // The handle is the only drag target: the row itself
                    // stays tappable and the page can still scroll.
                    .pointerInput(section, spacingPx, fallbackRowHeightPx) {
                        detectDragGestures(
                            onDragStart = { currentOnDragStart() },
                            onDrag = { change, amount ->
                                change.consume()
                                currentOnDrag(amount.y)
                            },
                            onDragCancel = { currentOnDragEnd() },
                            onDragEnd = { currentOnDragEnd() }
                        )
                    }
                    .padding(9.dp)
            )
        }
    }
}

@Composable
private fun MadeForYouStyleCard(
    settings: InterfacePreferences.InterfaceSettings,
    previewEntries: List<MediaListEntryItem>,
    onStyleSelected: (MadeForYouStyle) -> Unit
) {
    SectionCard(
        title = "Made for You style",
        icon = AppVectorIcons.ViewGrid,
        iconShape = expressiveShape(ExpressiveShapes.flower),
        subtitle = settings.madeForYouStyle.blurb
    ) {
        MadeForYouStylePreview(style = settings.madeForYouStyle, entries = previewEntries)
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("made_for_you_style_row")
        ) {
            MadeForYouStyle.entries.forEach { option ->
                SettingsChoiceChip(
                    label = option.displayName,
                    selected = option == settings.madeForYouStyle,
                    onClick = {
                        if (option != settings.madeForYouStyle) {
                            onStyleSelected(option)
                        }
                    },
                    testTag = "made_for_you_style_${option.storageValue}",
                    onClickLabel = "Draw the Made for You rail as ${option.displayName}"
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Every style is a small shelf; none of them turns Home into a " +
                "second poster feed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The reorder result for one drag frame, or null when the dragged row has not
 * crossed into another slot yet.
 */
internal data class ShelfReorder(
    val order: List<NovaHomeSection>,
    val dragOffset: Float
)

/**
 * Finds the slot whose centre is nearest the lifted row's centre and, when it
 * differs from the row's current slot, returns the new order plus the offset
 * that keeps the row under the finger. Measured heights replace the old fixed
 * 84dp pitch that moved the row away from the finger as soon as one row wrapped.
 */
internal fun reorderShelfOnDrag(
    order: List<NovaHomeSection>,
    section: NovaHomeSection,
    dragOffset: Float,
    rowHeights: Map<NovaHomeSection, Int>,
    spacingPx: Float,
    fallbackRowHeightPx: Float
): ShelfReorder? {
    val from = order.indexOf(section)
    if (from < 0) return null
    fun height(s: NovaHomeSection): Float =
        rowHeights[s]?.toFloat() ?: fallbackRowHeightPx
    fun slotTop(list: List<NovaHomeSection>, index: Int): Float {
        var top = 0f
        for (i in 0 until index) top += height(list[i]) + spacingPx
        return top
    }

    val liftedHeight = height(section)
    // Where the lifted row's centre is in column coordinates, independent of
    // the translation a reorder applies.
    val pointerCenter = slotTop(order, from) + liftedHeight / 2f + dragOffset
    var target = from
    var bestDistance = Float.MAX_VALUE
    for (index in order.indices) {
        val center = slotTop(order, index) + height(order[index]) / 2f
        val distance = kotlin.math.abs(center - pointerCenter)
        if (distance < bestDistance) {
            bestDistance = distance
            target = index
        }
    }
    if (target == from) return null

    val reordered = order.toMutableList().apply {
        removeAt(from)
        add(target, section)
    }
    // Keep the row under the finger: its new layout slot is at a different
    // top, so offset the difference instead of assuming a fixed one-row pitch.
    val newCenter = slotTop(reordered, target) + liftedHeight / 2f
    return ShelfReorder(order = reordered, dragOffset = pointerCenter - newCenter)
}

/** Height of one row plus the 8dp gap below it; also the drag step. */
private val SectionRowHeight = 84.dp

/**
 * A small drawing of the Home greeting, dimmed when the switch is off.
 *
 * The tile is a fixed-square decorative Material shape, the one place a
 * `RoundedPolygon` may be used: the box is 40dp by 40dp so `toShape()` maps a
 * square onto a square instead of stretching it. The text stays on the settled
 * wording rather than cycling through the greeting pool, so the preview cannot
 * animate while the reader is reading the switch beside it.
 */
@Composable
private fun HomeGreetingPreview(enabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // One step below the enclosing SectionCard's extraLarge corners.
            .clip(ExpressiveShapes.largeIncreased)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(expressiveShape(ExpressiveShapes.cookie))
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppVectorIcons.Comment,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else 0.45f)
        ) {
            Text(
                text = if (enabled) "Good to see you" else "Greeting hidden",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (enabled) {
                    "ready for another episode?"
                } else {
                    "Home starts with your shortcuts."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The Material 3 Expressive silhouette each shelf thumb is masked into.
 *
 * One fixed shape per shelf, in the same family the Settings icon tiles use, so
 * the four rows read as siblings without repeating a silhouette twice. The
 * caller always draws this on a square tile: `RoundedPolygon` is authored on a
 * square perimeter and would stretch into an oval on a wide, short box.
 */
@Composable
private fun shelfPreviewShape(section: NovaHomeSection): Shape = when (section) {
    NovaHomeSection.CONTINUE_WATCHING -> expressiveShape(ExpressiveShapes.cookie)
    NovaHomeSection.ARRIVING -> expressiveShape(ExpressiveShapes.burst)
    NovaHomeSection.MISSED_SEQUELS -> expressiveShape(ExpressiveShapes.diamond)
    NovaHomeSection.RECOMMENDATIONS -> expressiveShape(ExpressiveShapes.flower)
}

/**
 * A schematic of the real shelf, in the shape that shelf is currently set to.
 *
 * Not a live preview (that would buy four network-backed composables on a
 * settings page), but no longer style-blind bars either: the Missed Sequels thumb
 * follows [HomeSequelStyle] and the Recommendations thumb follows
 * [MadeForYouStyle], drawn from the reader's own covers at the size a 60dp
 * expressive square thumb allows. The square is clipped to the shelf's Material
 * shape, so the decorative silhouette never stretches. A thumb that ignored both
 * settings showed the same picture whatever the reader had chosen one page over.
 */
@Composable
private fun NovaSectionPreview(
    section: NovaHomeSection,
    entries: List<MediaListEntryItem>,
    sequelStyle: HomeSequelStyle,
    madeForYouStyle: MadeForYouStyle
) {
    Box(
        modifier = Modifier
            // 60dp plus the row's 8dp vertical padding on each side keeps the row
            // at its 76dp measured height, so the 84dp drag step still lands on
            // the next row instead of drifting under the finger.
            .size(60.dp)
            .clip(shelfPreviewShape(section))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(8.dp)
    ) {
        when (section) {
            NovaHomeSection.CONTINUE_WATCHING -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) { index ->
                    val entry = previewEntry(entries, index)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
                        previewProgressLabel(entry)?.let { label ->
                            MiniProgressPill(
                                label = label,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(2.dp)
                            )
                        }
                    }
                }
            }

            NovaHomeSection.RECOMMENDATIONS -> when (madeForYouStyle) {
                MadeForYouStyle.ROWS -> Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(2) { index ->
                        val entry = previewEntry(entries, index)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            MiniCover(
                                entry = entry,
                                modifier = Modifier.width(14.dp).fillMaxHeight()
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                NovaThumbBar(alpha = 0.5f)
                                Spacer(modifier = Modifier.height(2.dp))
                                NovaThumbBar(alpha = 0.3f, widthFraction = 0.6f)
                            }
                        }
                    }
                }
                MadeForYouStyle.COMPACT,
                MadeForYouStyle.MINI -> Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val count = if (madeForYouStyle == MadeForYouStyle.MINI) 4 else 3
                    repeat(count) { index ->
                        MiniCover(
                            entry = previewEntry(entries, index),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }

            NovaHomeSection.ARRIVING -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(2) { index ->
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MiniCover(
                            entry = previewEntry(entries, index),
                            modifier = Modifier.width(16.dp).fillMaxHeight()
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            NovaThumbBar(alpha = 0.5f)
                            Spacer(modifier = Modifier.height(2.dp))
                            NovaThumbBar(alpha = 0.3f, widthFraction = 0.6f)
                        }
                    }
                }
            }

            NovaHomeSection.MISSED_SEQUELS -> MissedSequelThumb(
                style = sequelStyle,
                entry = previewEntry(entries, 0)
            )
        }
    }
}

/** One quiet line inside a shelf thumb. */
@Composable
private fun NovaThumbBar(alpha: Float, widthFraction: Float = 1f) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(4.dp)
            .clip(ExpressiveShapes.full)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
    )
}

/**
 * The Missed Sequels thumb in the shape the feed is set to: wide art for the
 * overlay styles, a poster-left card for Shelf/Tickets, the tilted print for
 * Polaroids, rows for Rows.
 */
@Composable
private fun MissedSequelThumb(style: HomeSequelStyle, entry: MediaListEntryItem?) {
    when (style) {
        HomeSequelStyle.ROWS -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(2) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MiniCover(
                        entry = entry,
                        modifier = Modifier.width(16.dp).fillMaxHeight()
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        NovaThumbBar(alpha = 0.5f)
                        Spacer(modifier = Modifier.height(2.dp))
                        NovaThumbBar(alpha = 0.3f, widthFraction = 0.6f)
                    }
                }
            }
        }
        HomeSequelStyle.CARDS -> Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
                MiniSequelHide(
                    onArt = true,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            NovaThumbBar(alpha = 0.55f)
            Spacer(modifier = Modifier.height(2.dp))
            NovaThumbBar(alpha = 0.3f, widthFraction = 0.62f)
        }
        HomeSequelStyle.BANNER -> Box(modifier = Modifier.fillMaxSize()) {
            MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
            )
            MiniSequelHide(
                onArt = true,
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
            )
        }
        HomeSequelStyle.SPOTLIGHT -> Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
                MiniSequelHide(
                    onArt = true,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            NovaThumbBar(alpha = 0.5f, widthFraction = 0.85f)
        }
        HomeSequelStyle.DECK -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 4.dp, top = 4.dp)
                    .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(end = 3.dp, bottom = 3.dp)
            ) {
                MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
            }
        }
        HomeSequelStyle.FILMSTRIP -> Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                .background(Color(0xFF16151A))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 5.dp, vertical = 4.dp)
            ) {
                MiniCover(entry = entry, modifier = Modifier.fillMaxSize())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Color(0xFF16151A))
            )
        }
        HomeSequelStyle.SHELF -> Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniCover(
                entry = entry,
                modifier = Modifier.width(22.dp).fillMaxHeight()
            )
            Column(modifier = Modifier.weight(1f)) {
                NovaThumbBar(alpha = 0.5f)
                Spacer(modifier = Modifier.height(2.dp))
                NovaThumbBar(alpha = 0.3f, widthFraction = 0.7f)
            }
            MiniSequelHide(onArt = false)
        }
        HomeSequelStyle.TICKET -> Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniCover(
                entry = entry,
                modifier = Modifier.width(20.dp).fillMaxHeight()
            )
            Column(modifier = Modifier.weight(1f)) {
                NovaThumbBar(alpha = 0.5f)
                Spacer(modifier = Modifier.height(2.dp))
                NovaThumbBar(alpha = 0.3f, widthFraction = 0.7f)
            }
            Column(
                modifier = Modifier.fillMaxHeight().width(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .size(2.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
        }
        HomeSequelStyle.POLAROID -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .width(30.dp)
                    .height(42.dp)
                    .graphicsLayer { rotationZ = -2f }
                    .clip(RoundedCornerShape(ExpressiveShapes.ExtraSmallCorner))
                    .background(Color(0xFFF7F3EA))
                    .padding(3.dp)
            ) {
                MiniCover(entry = entry, modifier = Modifier.fillMaxWidth().weight(1f))
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color(0xFF23211F).copy(alpha = 0.5f))
                )
            }
        }
    }
}
