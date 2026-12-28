package com.anisequel.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anisequel.domain.usecase.ActivityWrapUp
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection
import com.anisequel.ui.components.AppVectorIcons
import com.anisequel.ui.components.expressive.ExpressivePolygonSegmentedBar
import com.anisequel.ui.components.expressive.ExpressiveShapes
import com.anisequel.ui.components.expressive.ExpressiveStateChip
import com.anisequel.ui.components.expressive.SegmentedOption
import com.anisequel.ui.components.expressive.bouncyPress
import com.anisequel.ui.components.rememberFullHeightSheetState
import com.anisequel.ui.components.rememberSheetDismissal
import com.anisequel.ui.theme.asExpressiveEmphasis

/**
 * The big period control and its pop-up picker.
 *
 * The old screen kept a segmented mode bar and a horizontal chip rail on the
 * page itself. That worked, but it pushed the recap down and made the month/year
 * choices feel like filters rather than the main decision of the screen. This
 * host folds both into one large, clearly named card and opens a full-height
 * sheet with the same Material 3 Expressive controls when tapped.
 */
@Composable
internal fun WrapUpPeriodPickerHost(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    onSelectType: (WrapUpPeriodType) -> Unit,
    onSelectSelection: (WrapUpSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    WrapUpPeriodSelectorCard(
        wrapUp = wrapUp,
        selection = selection,
        onClick = { sheetOpen = true },
        modifier = modifier
    )
    if (sheetOpen) {
        WrapUpPeriodPickerSheet(
            wrapUp = wrapUp,
            selection = selection,
            onDismiss = { sheetOpen = false },
            onSelectType = onSelectType,
            onSelectSelection = onSelectSelection
        )
    }
}

@Composable
private fun WrapUpPeriodSelectorCard(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recap = wrapUp.recap(selection)
    val accent = chartSlotColor(0)
    val accent2 = chartSlotColor(3)
    Card(
        onClick = onClick,
        modifier = modifier
            .widthIn(max = ProfileMaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .bouncyPress(pressedScale = 0.97f)
            .testTag("wrapup_period_selector"),
        shape = ExpressiveShapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.14f),
                            accent2.copy(alpha = 0.05f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(wrapUpIconShape(0))
                    .background(accent.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppVectorIcons.Calendar,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.size(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Viewing",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = recap.title,
                    style = MaterialTheme.typography.headlineSmall.asExpressiveEmphasis(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = recap.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.size(10.dp))
            Text(
                text = "Change",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .clip(ExpressiveShapes.pill)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WrapUpPeriodPickerSheet(
    wrapUp: ActivityWrapUp,
    selection: WrapUpSelection,
    onDismiss: () -> Unit,
    onSelectType: (WrapUpPeriodType) -> Unit,
    onSelectSelection: (WrapUpSelection) -> Unit
) {
    val sheetState = rememberFullHeightSheetState()
    val dismiss = rememberSheetDismissal(sheetState, onDismiss)
    val types = remember(wrapUp.months.size, wrapUp.years.size) {
        buildList {
            if (wrapUp.months.isNotEmpty()) add(WrapUpPeriodType.MONTH)
            if (wrapUp.years.isNotEmpty()) add(WrapUpPeriodType.YEAR)
            add(WrapUpPeriodType.ALL_TIME)
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("wrapup_period_sheet")
        ) {
            Text(
                text = "Choose a period",
                style = MaterialTheme.typography.headlineSmall.asExpressiveEmphasis(),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Pick a month, a year, or all time. Everything on the page updates " +
                    "to the slice you choose - totals, charts, titles and milestones.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (types.size > 1) {
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Period type",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                val selectedIndex = types.indexOf(selection.type).coerceAtLeast(0)
                ExpressivePolygonSegmentedBar(
                    options = types.map { type ->
                        when (type) {
                            WrapUpPeriodType.MONTH -> SegmentedOption(
                                label = "Month",
                                icon = AppVectorIcons.Calendar
                            )
                            WrapUpPeriodType.YEAR -> SegmentedOption(
                                label = "Year",
                                icon = AppVectorIcons.StatReleaseYear
                            )
                            WrapUpPeriodType.ALL_TIME -> SegmentedOption(
                                label = "All time",
                                icon = AppVectorIcons.Trophy
                            )
                        }
                    },
                    selectedIndex = selectedIndex,
                    onSelect = { index ->
                        val type = types.getOrNull(index)
                        if (type != null) {
                            onSelectType(type)
                            if (type == WrapUpPeriodType.ALL_TIME) dismiss()
                        }
                    },
                    modifier = Modifier.testTag("wrapup_period_type_bar")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            when (selection.type) {
                WrapUpPeriodType.MONTH -> PeriodChipGroup(
                    heading = "Month",
                    explanation = "Months with activity are listed newest first. Choose one to " +
                        "see that month's recap.",
                    options = wrapUp.months.map { it.selection to it.label },
                    selected = selection,
                    onSelect = {
                        onSelectSelection(it)
                        dismiss()
                    }
                )

                WrapUpPeriodType.YEAR -> PeriodChipGroup(
                    heading = "Year",
                    explanation = "Years are drawn from your activity history. Choose a year to " +
                        "see its twelve-month recap.",
                    options = wrapUp.years.map { WrapUpSelection.year(it) to it.toString() },
                    selected = selection,
                    onSelect = {
                        onSelectSelection(it)
                        dismiss()
                    }
                )

                WrapUpPeriodType.ALL_TIME -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ExpressiveShapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "All time",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "All time combines every month and year in your history with " +
                            "your lifetime AniList statistics, so the rankings and charts show " +
                            "the whole profile.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodChipGroup(
    heading: String,
    explanation: String,
    options: List<Pair<WrapUpSelection, String>>,
    selected: WrapUpSelection,
    onSelect: (WrapUpSelection) -> Unit
) {
    if (options.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = explanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (option, label) ->
                ExpressiveStateChip(
                    label = label,
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    minTouchTargetHeight = 48.dp,
                    role = Role.RadioButton
                )
            }
        }
    }
}
