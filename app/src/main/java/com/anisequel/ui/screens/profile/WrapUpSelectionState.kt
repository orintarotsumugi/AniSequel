/*
 * Saveable period selection for the Wrap-Up page. Split from
 * ActivityWrapUpScreen.kt so the screen keeps only composition and wiring.
 */

package com.anisequel.ui.screens.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.anisequel.domain.usecase.WrapUpPeriodType
import com.anisequel.domain.usecase.WrapUpSelection

internal class WrapUpSelectionState(
    initialType: WrapUpPeriodType,
    initialYear: Int,
    initialMonth: Int,
    initialLastMonthYear: Int = initialYear,
    initialLastMonth: Int = initialMonth,
    initialLastYear: Int = initialYear,
    initialHasUserSelection: Boolean = false
) {
    var selectedType by mutableStateOf(initialType)
        private set
    var selectedYear by mutableIntStateOf(initialYear)
        private set
    var selectedMonth by mutableIntStateOf(initialMonth)
        private set
    var lastMonthYear by mutableIntStateOf(initialLastMonthYear)
        private set
    var lastMonth by mutableIntStateOf(initialLastMonth)
        private set
    var lastYear by mutableIntStateOf(initialLastYear)
        private set
    var hasUserSelection by mutableStateOf(initialHasUserSelection)
        private set

    val selection: WrapUpSelection
        get() = WrapUpSelection(
            type = selectedType,
            year = selectedYear.takeIf { it > 0 },
            month = selectedMonth.takeIf { it > 0 }
        )

    fun adoptDefault(next: WrapUpSelection) {
        selectedType = next.type
        selectedYear = next.year ?: -1
        selectedMonth = next.month ?: -1
        if (next.year != null) {
            if (next.type == WrapUpPeriodType.MONTH) lastMonthYear = next.year
            // The default is the fallback for Year mode too, so keep last year
            // in step with it while the reader has not chosen otherwise.
            lastYear = next.year
        }
        if (next.type == WrapUpPeriodType.MONTH && next.month != null) {
            lastMonth = next.month
        }
    }

    fun apply(next: WrapUpSelection) {
        hasUserSelection = true
        selectedType = next.type
        selectedYear = next.year ?: -1
        selectedMonth = next.month ?: -1
        if (next.type == WrapUpPeriodType.MONTH) {
            if (next.year != null) lastMonthYear = next.year
            if (next.month != null) lastMonth = next.month
        }
        // Only a Year selection is what "last year" means. Recording a month's
        // year here clobbered a Year the reader had just looked at (Year 2024 ->
        // Month Nov 2026 -> Year snapped forward to 2026).
        if (next.type == WrapUpPeriodType.YEAR && next.year != null) {
            lastYear = next.year
        }
    }

    companion object {
        val Saver = listSaver<WrapUpSelectionState, Any>(
            save = { state ->
                listOf(
                    state.selectedType.name,
                    state.selectedYear,
                    state.selectedMonth,
                    state.lastMonthYear,
                    state.lastMonth,
                    state.lastYear,
                    state.hasUserSelection
                )
            },
            restore = { values ->
                val type = WrapUpPeriodType.entries
                    .firstOrNull { it.name == values[0] }
                    ?: WrapUpPeriodType.ALL_TIME
                WrapUpSelectionState(
                    initialType = type,
                    initialYear = values[1] as Int,
                    initialMonth = values[2] as Int,
                    initialLastMonthYear = values[3] as Int,
                    initialLastMonth = values[4] as Int,
                    initialLastYear = values[5] as Int,
                    initialHasUserSelection = values[6] as Boolean
                )
            }
        )
    }
}
