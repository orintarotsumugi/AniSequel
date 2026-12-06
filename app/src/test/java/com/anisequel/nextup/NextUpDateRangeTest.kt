package com.anisequel.nextup

import com.anisequel.ui.screens.nextup.nextUpDateRange
import org.junit.Assert.assertEquals
import org.junit.Test

class NextUpDateRangeTest {

    private val bounds = 100..200

    @Test
    fun `a from date keeps everything after it`() {
        assertEquals(150..200, nextUpDateRange(bounds, picked = 150, lowerBound = true))
    }

    @Test
    fun `an until date keeps everything before it`() {
        assertEquals(100..150, nextUpDateRange(bounds, picked = 150, lowerBound = false))
    }

    @Test
    fun `a date outside the pool is clamped to the pool`() {
        assertEquals(100..200, nextUpDateRange(bounds, picked = 0, lowerBound = true))
        assertEquals(100..200, nextUpDateRange(bounds, picked = 999, lowerBound = false))
    }

    @Test
    fun `an until date before the pool cannot invert the range`() {
        val range = nextUpDateRange(bounds, picked = 0, lowerBound = false)
        assertEquals(100..100, range)
    }

    @Test
    fun `an empty pool has no range`() {
        assertEquals(IntRange.EMPTY, nextUpDateRange(IntRange.EMPTY, 150, true))
    }
}
