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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.domain.ui.MadeForYouStyle
import com.anisequel.domain.ui.NovaHomeSection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
    interfacePreferences: InterfacePreferences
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
    val rowHeightPx = with(LocalDensity.current) { SectionRowHeight.toPx() }
    val haptics = LocalHapticFeedback.current

    fun commit() {
        val settled = order
        dragged = null
        dragOffset = 0f
        scope.launch { interfacePreferences.setNovaHomeSectionOrder(settled) }
    }

    // While a row is being dragged the page must not scroll with the same
    // finger: the handle's drag detector and this column's vertical scroll
    // are two detectors on one gesture, and the reader lost that race - the
    // page scrolled, the row did not stick, and an upward drag read as the
    // shelf refusing to move. Off for the drag's length, on at the drop.
    SettingsScrollColumn(scrollEnabled = dragged == null) {
        SectionCard(
            title = "Home shelves",
            icon = AppVectorIcons.Tune,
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
                    val isDragging = dragged == section
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SectionRowHeight - 8.dp)
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffset else 0f
                                // A lifted row reads as lifted: a breath of scale
                                // under the finger, in the draw phase, so the
                                // reorder underneath it never re-lays-out.
                                val lift = if (isDragging) 1.03f else 1f
                                scaleX = lift
                                scaleY = lift
                            }
                            .clip(RoundedCornerShape(18.dp)),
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
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("nova_home_section_${section.storageValue}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NovaSectionPreview(section = section)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = section.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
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
                                    .pointerInput(section, rowHeightPx) {
                                        detectDragGestures(
                                            onDragStart = {
                                                dragged = section
                                                dragOffset = 0f
                                                haptics.performHapticFeedback(
                                                    HapticFeedbackType.TextHandleMove
                                                )
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragOffset += amount.y
                                                val from = order.indexOf(section)
                                                if (from >= 0) {
                                                    val target = (from +
                                                        (dragOffset / rowHeightPx).roundToInt())
                                                        .coerceIn(0, order.lastIndex)
                                                    if (target != from) {
                                                        order = order.toMutableList().apply {
                                                            removeAt(from)
                                                            add(target, section)
                                                        }
                                                        // The row's layout slot just moved
                                                        // one step; cancel that much
                                                        // translation so it stays under the
                                                        // finger.
                                                        dragOffset -= (target - from) * rowHeightPx
                                                        haptics.performHapticFeedback(
                                                            HapticFeedbackType.TextHandleMove
                                                        )
                                                    }
                                                }
                                            },
                                            onDragCancel = { commit() },
                                            onDragEnd = { commit() }
                                        )
                                    }
                                    .padding(9.dp)
                            )
                        }
                    }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            SwitchRow(
                title = "Made for You rail",
                subtitle = "Show the recommendation shelf on Home. Its own close button writes this switch.",
                checked = settings.showRecommendationRail,
                onCheckedChange = { show ->
                    scope.launch { interfacePreferences.setShowRecommendationRail(show) }
                },
                modifier = Modifier.testTag("show_recommendation_rail_switch")
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        SectionCard(
            title = "Made for You style",
            icon = AppVectorIcons.ViewGrid,
            subtitle = settings.madeForYouStyle.blurb
        ) {
            MadeForYouStylePreview(style = settings.madeForYouStyle)
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("made_for_you_style_row")
            ) {
                MadeForYouStyle.entries.forEach { option ->
                    ExpressiveStateChip(
                        label = option.displayName,
                        selected = option == settings.madeForYouStyle,
                        onClick = {
                            if (option != settings.madeForYouStyle) {
                                scope.launch { interfacePreferences.setMadeForYouStyle(option) }
                            }
                        },
                        minTouchTargetHeight = 48.dp,
                        role = Role.RadioButton,
                        onClickLabel = "Draw the Made for You rail as ${option.displayName}",
                        modifier = Modifier.testTag("made_for_you_style_${option.storageValue}")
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
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/** Height of one row plus the 8dp gap below it; also the drag step. */
private val SectionRowHeight = 84.dp

/**
 * A schematic of the real shelf.
 *
 * Three miniature posters for the rails, rows for the lists: it is not a live
 * preview (that would buy four network-backed composables on a settings page),
 * but it is the *shape* of the section, which is what the reader is ordering.
 */
@Composable
private fun NovaSectionPreview(section: NovaHomeSection) {
    Box(
        modifier = Modifier
            .width(72.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(6.dp)
    ) {
        when (section) {
            NovaHomeSection.CONTINUE_WATCHING -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    )
                }
            }

            NovaHomeSection.RECOMMENDATIONS -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(0.84f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
                    )
                }
            }

            NovaHomeSection.ARRIVING -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f))
                        )
                    }
                }
            }

            NovaHomeSection.MISSED_SEQUELS -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f))
                )
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))
                    )
                }
            }
        }
    }
}
