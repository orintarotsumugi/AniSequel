package com.anisequel

import com.anisequel.domain.seasonal.SEASONAL_PILE_COLUMNS
import com.anisequel.domain.seasonal.SeasonalPile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The drift: the only part of the seasonal sky that remembers anything.
 *
 * A pile is easy to get subtly wrong in ways a screenshot cannot show. It can
 * start at zero and look broken for a minute; it can deposit at a column and
 * leave the two beside it at exactly the old height, which draws a comb; it can
 * grow past its own ceiling and become a wall. These pin the three.
 */
class SeasonalPileTest {

    @Test
    fun `a new drift already has a thin dusting rather than a flat zero`() {
        val pile = SeasonalPile(seed = 4)
        for (column in 0 until pile.columns) {
            assertTrue(
                "column $column started empty; the first half-minute looks like a bug",
                pile.column(column) > 0f
            )
            assertTrue(
                "the initial dusting is already a wall",
                pile.column(column) < 0.2f
            )
        }
    }

    @Test
    fun `a landing raises its column and its neighbours but not the whole field`() {
        val pile = SeasonalPile(seed = 4)
        val center = SeasonalPile(seed = 4)
        val before = pile.column(24)

        center.deposit(xFraction = 24.5f / SEASONAL_PILE_COLUMNS, mass = 1f)

        assertTrue("the column under the landing did not grow", center.column(24) > before)
        assertTrue(
            "the neighbours did not share the landing, so the drift would grow as spikes",
            center.column(23) > pile.column(23)
        )
        assertTrue(
            "the neighbours did not share the landing, so the drift would grow as spikes",
            center.column(25) > pile.column(25)
        )
        assertEquals(
            "a landing at the middle of the screen must not raise the far edge",
            pile.column(0),
            center.column(0),
            0.0001f
        )
    }

    @Test
    fun `the drift has a ceiling no amount of landing can pass`() {
        val pile = SeasonalPile(seed = 9)
        repeat(4_000) { pile.deposit(0.5f, mass = 1.6f) }
        for (column in 0 until pile.columns) {
            assertTrue(
                "column $column grew past the drift ceiling and would hide the page",
                pile.column(column) <= 0.98f
            )
        }
        pile.fill()
        assertEquals(0.98f, pile.column(12), 0f)
    }

    @Test
    fun `heightAt interpolates between columns rather than stepping`() {
        val pile = SeasonalPile(seed = 3)
        pile.deposit(0.25f, mass = 1.6f)
        val quarter = 0.25f * (SEASONAL_PILE_COLUMNS - 1)
        val low = quarter.toInt()
        val high = low + 1
        val blend = quarter - low
        val expected = pile.column(low) + (pile.column(high) - pile.column(low)) * blend
        assertEquals(expected, pile.heightAt(0.25f), 0.0001f)
    }

    @Test
    fun `an out-of-range fraction is clamped to an edge`() {
        val pile = SeasonalPile(seed = 3)
        assertEquals(pile.column(0), pile.heightAt(-2f), 0.0001f)
        assertEquals(pile.column(pile.columns - 1), pile.heightAt(2f), 0.0001f)
    }

    @Test
    fun `the same seed draws the same dusting`() {
        val first = SeasonalPile(seed = 17)
        val second = SeasonalPile(seed = 17)
        for (column in 0 until first.columns) {
            assertEquals(first.column(column), second.column(column), 0f)
        }
    }

    @Test
    fun `smoothing spreads a mound sideways instead of leaving a spike`() {
        // Six landings in one place, so the mound is far taller than the starting dusting
        // and the assertion does not depend on which grains the seed happened to draw.
        val pile = SeasonalPile(seed = 4)
        repeat(6) { pile.deposit(xFraction = 0.5f, mass = 1.6f, spread = 1) }
        val peak = pile.column(24)
        val beside = pile.column(23)

        pile.relax()

        assertTrue(
            "the peak survived a smoothing pass, so the drift grows combs, not banks",
            pile.column(24) < peak
        )
        assertTrue(
            "nothing moved sideways into the column beside the mound",
            pile.column(23) > beside
        )
    }

    /**
     * The bug this pins: a drift that only ever grows reaches the ceiling everywhere
     * and stops being a drift. At the busiest density the old field was a flat white
     * band at the slider's full depth inside a minute, which covered the bottom of the
     * page rather than decorating it.
     *
     * The cycle is what the layer actually runs - a landing, then one smoothing pass -
     * and the assertion is deliberately loose. It does not pin a height the reader
     * asked for; it pins that the field finds a depth at all.
     */
    @Test
    fun `landing forever finds a stable depth instead of filling to the ceiling`() {
        val pile = SeasonalPile(seed = 23)
        repeat(2_000) { index ->
            val x = index * 37 % 100 / 100f
            pile.deposit(xFraction = x, mass = 0.75f + index % 7 * 0.1f, spread = 3)
            pile.relax()
        }
        val average = (0 until pile.columns).sumOf { pile.column(it).toDouble() }.toFloat() /
            pile.columns
        assertTrue(
            "the drift reached the cap after two thousand landings; that is the white " +
                "band the compaction pass exists to prevent",
            pile.column(24) < 0.80f
        )
        assertTrue(
            "the whole field is near the ceiling, so variation no longer exists",
            average < 0.65f
        )
    }

    @Test
    fun `a touch hollows the drift under the finger and pushes material to the rims`() {
        val pile = SeasonalPile(seed = 4)
        repeat(40) { pile.deposit(xFraction = 0.5f, mass = 1.6f, spread = 2) }
        val beforeCenter = pile.column(24)
        val beforeLeftRim = pile.column(14)
        val beforeRightRim = pile.column(34)
        val beforeEdge = pile.column(0)

        val peak = pile.scatter(xFraction = 0.5f, radius = 0.16f, strength = 1f)

        assertTrue("touching the drift removed nothing", peak > 0f)
        assertTrue(
            "the touched column did not drop, so the drift ignores the finger",
            pile.column(24) < beforeCenter
        )
        assertTrue(
            "nothing was pushed to the left rim",
            pile.column(14) > beforeLeftRim
        )
        assertTrue(
            "nothing was pushed to the right rim",
            pile.column(34) > beforeRightRim
        )
        assertEquals(
            "a touch in the middle must not push the far edge",
            beforeEdge,
            pile.column(0),
            0.0001f
        )
    }

    @Test
    fun `repeated touches clear a drift without going negative or over the ceiling`() {
        val pile = SeasonalPile(seed = 7)
        pile.fill()
        var last = 1f
        repeat(20) { index ->
            last = pile.scatter(
                xFraction = (index * 37 % 100) / 100f,
                radius = 0.25f,
                strength = 1.4f
            )
            for (column in 0 until pile.columns) {
                assertTrue(
                    "column $column went negative while being scattered",
                    pile.column(column) >= 0f
                )
                assertTrue(
                    "column $column passed the ceiling while being scattered",
                    pile.column(column) <= 0.98f
                )
            }
        }
        assertTrue("a filled drift reported no material moved", last > 0f)

        // Once the touched spot is down to dust, another touch there must report 0
        // so the layer does not fire an empty burst every time the same spot is tapped.
        val dust = SeasonalPile(seed = 4)
        var peak = 1f
        repeat(10) { peak = dust.scatter(xFraction = 0.5f, radius = 0.3f, strength = 1f) }
        assertEquals(
            "a hole already cleared to dust still reports a scatter",
            0f,
            peak,
            0f
        )
    }

    @Test
    fun `a touch on a filled drift leaves its ceiling intact`() {
        val pile = SeasonalPile(seed = 11)
        pile.fill()
        pile.scatter(xFraction = 0.5f, radius = 0.12f, strength = 1f)
        for (column in 0 until pile.columns) {
            assertTrue(
                "the pushed rim passed the ceiling at column $column",
                pile.column(column) <= 0.98f
            )
        }
    }

    @Test
    fun `smoothing cannot push the drift past its own ceiling`() {
        val pile = SeasonalPile(seed = 4)
        pile.fill()
        repeat(40) {
            pile.deposit(xFraction = 0.5f, mass = 1.6f, spread = 4)
            pile.relax()
        }
        for (column in 0 until pile.columns) {
            assertTrue(
                "column $column passed the ceiling while it was being smoothed",
                pile.column(column) <= 0.98f
            )
        }
    }
}
