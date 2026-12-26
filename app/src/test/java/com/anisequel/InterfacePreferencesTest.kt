package com.anisequel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.InterfacePreferences
import com.anisequel.domain.card.MediaCardStyle
import com.anisequel.domain.ui.DpiMode
import com.anisequel.domain.ui.NavBarLift
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the Interface page remembers about how cards are drawn.
 *
 * The failure this guards is the one a preference with a string value always has:
 * writing the display label or the ordinal instead of the stable key. An ordinal
 * makes every existing install repaint when the entries are reordered, and a label
 * makes the stored value change when somebody fixes the wording - neither of which
 * is a bug anyone would connect to a rename.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InterfacePreferencesTest {

    private fun preferences(): InterfacePreferences =
        InterfacePreferences(ApplicationProvider.getApplicationContext<Context>())

    /** The preferences file is shared by every test in this class; start clean. */
    @Before
    fun clearStoredPreferences() = runTest {
        preferences().reset()
    }

    @Test
    fun `the shipped layout is the plain one`() = runTest {
        assertEquals(
            "an install that never saw the setting keeps the card it already had",
            MediaCardStyle.DEFAULT,
            preferences().cardStyle.first()
        )
    }

    /**
     * An install that upgrades must keep drawing at the size it already had, so
     * the mode defaults to Manual. The stored value is a stable key, not the
     * display label: a wording change must not flip a reader back to Manual.
     */
    @Test
    fun `density mode defaults to manual and round trips by key`() = runTest {
        assertEquals(
            "an install that never saw the mode keeps the size it had",
            DpiMode.DEFAULT,
            preferences().settings.first().dpiMode
        )
        DpiMode.entries.forEach { mode ->
            preferences().reset()
            preferences().setDpiMode(mode)
            assertEquals("${mode.name} round trip", mode, preferences().settings.first().dpiMode)
        }
        preferences().reset()
        assertEquals(
            "Reset restores the shipped mode",
            DpiMode.DEFAULT,
            preferences().settings.first().dpiMode
        )
    }

    @Test
    fun `the new Settings layout is opt-in and resets to classic`() = runTest {
        assertFalse(
            "an install that never tapped the toggle keeps classic Settings",
            preferences().settingsV2.first()
        )
        preferences().setSettingsV2(true)
        assertTrue(preferences().settingsV2.first())
        preferences().reset()
        assertFalse(
            "Reset returns Settings to the classic layout",
            preferences().settingsV2.first()
        )
    }

    @Test
    fun `a chosen style is read back by its key, not its label or its position`() = runTest {
        MediaCardStyle.entries.forEach { style ->
            preferences().reset()
            preferences().setCardStyle(style)
            assertEquals("${style.name} round trip", style, preferences().cardStyle.first())
        }
    }

    /**
     * The slider writes whole dp; the preference has to survive a value it never
     * offered. A bar lifted past its ceiling would sit over the page it is meant to
     * navigate, and a negative lift would draw it under the device's inset - so the
     * clamp belongs at the boundary, not only in the UI that normally enforces it.
     */
    @Test
    fun `the bar lift ships at zero and clamps to its range`() = runTest {
        assertEquals(
            "an install that never touched the slider keeps the bar on the bottom edge",
            NavBarLift.DEFAULT_DP,
            preferences().settings.first().mainBarLift
        )

        preferences().setMainBarLift(NavBarLift.MAX_DP + 40)
        assertEquals(
            "a lift over the ceiling must land at the ceiling",
            NavBarLift.MAX_DP,
            preferences().settings.first().mainBarLift
        )

        preferences().setMainBarLift(-12)
        assertEquals(
            "a negative lift must land on the bottom edge, not under the inset",
            NavBarLift.MIN_DP,
            preferences().settings.first().mainBarLift
        )

        preferences().reset()
        assertEquals(
            "Reset puts the bar back on the bottom edge",
            NavBarLift.DEFAULT_DP,
            preferences().settings.first().mainBarLift
        )
    }
}
