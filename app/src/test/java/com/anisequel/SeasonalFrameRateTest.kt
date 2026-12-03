package com.anisequel

import com.anisequel.domain.seasonal.MAX_SEASONAL_FRAME_HZ
import com.anisequel.domain.seasonal.MIN_SEASONAL_FRAME_HZ
import com.anisequel.domain.seasonal.SeasonalFrameRate
import com.anisequel.domain.seasonal.availableSeasonalFrameRates
import com.anisequel.domain.seasonal.seasonalFrameHz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The arithmetic behind the Seasonal page's frame-rate pills.
 *
 * Two questions are pinned here because both are answered by a number the app only
 * learns from a phone it cannot look at: what rate a choice turns into on a given
 * panel, and which choices a given panel is even allowed to be offered. Getting the
 * first wrong is a sky that asks for frames that never arrive; getting the second
 * wrong is a control that does nothing.
 *
 * The 30 Hz pill is deliberately not part of this list. Auto follows the panel, so
 * a 120/144/165 Hz phone is no longer held at the low tier's old 30 Hz clock.
 */
class SeasonalFrameRateTest {

    @Test
    fun autoUsesTheFastestModeThePhoneReports() {
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = 60f))
        assertEquals(120, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = 119.81f))
        assertEquals(144, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = 143.98f))
        assertEquals(165, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = 165f))
        assertEquals(240, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = 240f))
    }

    @Test
    fun autoNeverOutrunsANarrowerPanel() {
        // Auto asking for the panel's rate means a 120Hz phone gets 120, but the
        // rate still has to be pulled down when the panel is the narrower one.
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = 60f))
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 60f))
        assertEquals(120, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 120f))
    }

    @Test
    fun aCapAboveThePanelIsPulledDownToIt() {
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 60f))
        // A 120 Hz panel is reported as 119.81 or 120.01 depending on the ROM, and
        // both are the same screen. Truncating would pace at 119 against a 120
        // budget and skip a step once every second and a half.
        assertEquals(120, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 119.81f))
        assertEquals(120, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 120.01f))
        assertEquals(120, seasonalFrameHz(SeasonalFrameRate.ONE_FORTY_FOUR, deviceHz = 120f))
    }

    @Test
    fun aCapBelowThePanelIsHonoured() {
        // The reason the setting exists: sixty on a 144 panel is a choice, not a
        // failure to reach the ceiling. There is no thirty option any more.
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.SIXTY, deviceHz = 144f))
        assertEquals(120, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 144f))
    }

    @Test
    fun aDeviceThatReportsNothingIsTreatedAsSixty() {
        // A context with no display, a stub, a fold mid-transition. The answer must
        // not be "no ceiling" - that is the case where the overlay asks a 60 Hz
        // screen for 144 frames it will never hand over.
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.ONE_TWENTY, deviceHz = 0f))
        assertEquals(60, seasonalFrameHz(SeasonalFrameRate.AUTO, deviceHz = -1f))
    }

    @Test
    fun theResolvedRateStaysInsideTheRangeTheLoopCanBePacedAt() {
        listOf(0f, 1f, 240f, 1_000f).forEach { device ->
            SeasonalFrameRate.entries.forEach { rate ->
                val hz = seasonalFrameHz(rate, deviceHz = device)
                assertTrue("$rate on a $device panel gave $hz, below the floor", hz >= MIN_SEASONAL_FRAME_HZ)
                assertTrue("$rate on a $device panel gave $hz, above the ceiling", hz <= MAX_SEASONAL_FRAME_HZ)
            }
        }
    }

    @Test
    fun onlyTheRatesThisScreenCanRunAtAreOffered() {
        val sixty = availableSeasonalFrameRates(currentHz = 60f, supportedHz = listOf(60f))
        assertEquals(listOf(SeasonalFrameRate.AUTO, SeasonalFrameRate.SIXTY), sixty)
        assertFalse(sixty.contains(SeasonalFrameRate.ONE_TWENTY))
        assertFalse(sixty.contains(SeasonalFrameRate.ONE_FORTY_FOUR))

        val hundredTwenty = availableSeasonalFrameRates(
            currentHz = 59.94f,
            supportedHz = listOf(59.94f, 119.81f)
        )
        assertTrue(
            "a panel that supports 120 offers it even while the system is set to 60",
            hundredTwenty.contains(SeasonalFrameRate.ONE_TWENTY)
        )
        assertFalse(hundredTwenty.contains(SeasonalFrameRate.ONE_FORTY_FOUR))

        val gaming = availableSeasonalFrameRates(currentHz = 143.98f, supportedHz = listOf(143.98f))
        assertTrue(gaming.contains(SeasonalFrameRate.ONE_FORTY_FOUR))
        // No thirty pill on any panel: that is the option this change removed.
        assertFalse(gaming.any { it.requestedHz == 30 })
    }

    @Test
    fun aScreenThatReportsNothingIsOfferedThePlainList() {
        val none = availableSeasonalFrameRates(currentHz = 0f, supportedHz = emptyList())
        assertEquals(listOf(SeasonalFrameRate.AUTO, SeasonalFrameRate.SIXTY), none)
    }

    @Test
    fun theStorageValuesRoundTripAndAnUnknownOneFallsBack() {
        SeasonalFrameRate.entries.forEach { rate ->
            assertEquals(rate, SeasonalFrameRate.fromStorage(rate.storageValue))
        }
        assertEquals(
            "a value from a future build must not become a rate the app cannot draw",
            SeasonalFrameRate.DEFAULT,
            SeasonalFrameRate.fromStorage("240")
        )
        assertEquals(
            "a saved thirty cap is lifted on update rather than left at a rate that no longer exists",
            SeasonalFrameRate.AUTO,
            SeasonalFrameRate.fromStorage("30")
        )
        assertEquals(SeasonalFrameRate.DEFAULT, SeasonalFrameRate.fromStorage(null))
    }
}
