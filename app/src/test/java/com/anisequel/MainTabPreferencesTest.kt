package com.anisequel

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.anisequel.data.repository.MainTabPreferences
import com.anisequel.data.repository.mainTabsDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Whether the bottom bar offers the tier list.
 *
 * The value is entirely in what happens after the switch: `AppNavigation` builds the
 * bar's destination list from this flow, and the index the bar reports is an index
 * into *that* list rather than into `MainTab.entries`. A preference that is stored
 * but never observed would leave the switch looking alive and the bar unchanged,
 * which is the failure this class exists to pin.
 *
 * The default is part of the contract too: off, because the trophy in the Library
 * and the row in the profile are two visible doors into the same page, and the bar
 * is the app's most contended strip of screen.
 */
@RunWith(RobolectricTestRunner::class)
// A plain Application, not AniSequelApplication: its onCreate starts
// StartupWarmup, which runs migrateSearchDefaults() on a background coroutine
// against this same DataStore. In a test that writes and resets those keys,
// that launch migration can land after @Before reset and turn Search back on
// under an assertion, which is a flaky failure with no production bug behind it.
@Config(sdk = [34], application = Application::class)
class MainTabPreferencesTest {

    private fun preferences(): MainTabPreferences =
        MainTabPreferences(ApplicationProvider.getApplicationContext<Context>())

    /**
     * Robolectric hands every test in a class the same application context and this
     * preferences file lives on disk, so a test that shows the tab leaves it shown
     * for the next one. JUnit's method order is not guaranteed, which makes a shared
     * file produce failures that depend on which test ran first.
     */
    @Before
    fun clearStoredPreferences() = runTest {
        preferences().reset()
    }

    @Test
    fun `the tier tab is off out of the box`() = runTest {
        assertFalse(MainTabPreferences.DEFAULT_TIER_LIST_TAB)
        assertFalse(preferences().tierListTab.first())
    }

    @Test
    fun `the switch survives being written and read back`() = runTest {
        val preferences = preferences()

        preferences.setTierListTab(true)
        assertTrue(
            "showing the tab has to reach the flow the bar is built from",
            preferences.tierListTab.first()
        )

        preferences.setTierListTab(false)
        assertFalse(
            "and hiding it again has to travel the same way, or the switch is a " +
                "one-way door",
            preferences.tierListTab.first()
        )
    }

    /**
     * The top bar and the bottom bar are separate answers.
     *
     * A shortcut used to force its tab on and a tab switched off used to clear its
     * shortcut, so "trophy beside Settings, no fifth tab" was impossible. This pins
     * both directions of that independence: each switch writes only its own key.
     */
    @Test
    fun `top bar shortcuts and tabs change independently`() = runTest {
        val preferences = preferences()
        // Search now ships on, so the tab is turned off first to prove a
        // shortcut does not bring it back; the tier tab is already off.
        preferences.setSearchTab(false)

        preferences.setSearchTopBar(true)
        preferences.setTierTopBar(true)

        assertTrue(preferences.searchTopBar.first())
        assertTrue(preferences.tierTopBar.first())
        assertFalse(
            "a shortcut must not add a tab: the two switches are separate",
            preferences.searchTab.first()
        )
        assertFalse(preferences.tierListTab.first())

        preferences.setSearchTab(true)
        preferences.setTierListTab(true)
        assertTrue(preferences.searchTab.first())
        assertTrue(preferences.tierListTab.first())
        assertTrue(
            "turning a tab on must not change the shortcut that was already chosen",
            preferences.searchTopBar.first()
        )
        assertTrue(preferences.tierTopBar.first())

        preferences.setSearchTab(false)
        preferences.setTierListTab(false)

        assertFalse(preferences.searchTab.first())
        assertFalse(preferences.tierListTab.first())
        assertTrue(
            "turning a tab off must not take away the top-bar shortcut",
            preferences.searchTopBar.first()
        )
        assertTrue(preferences.tierTopBar.first())
    }

    @Test
    fun `search tab and shortcut default on and round-trip`() = runTest {
        val preferences = preferences()

        assertTrue(MainTabPreferences.DEFAULT_SEARCH_TAB)
        assertTrue(MainTabPreferences.DEFAULT_SEARCH_TOP_BAR)
        assertTrue(preferences.searchTab.first())
        assertTrue(preferences.searchTopBar.first())

        preferences.setSearchTab(false)
        preferences.setSearchTopBar(false)
        assertFalse(preferences.searchTab.first())
        assertFalse(preferences.searchTopBar.first())
    }

    @Test
    fun `the search migration turns old stored off values on once`() = runTest {
        val preferences = preferences()
        // @Before reset() now establishes the marker, so clear it to recreate
        // the pre-3.3.2 install this migration exists for.
        ApplicationProvider.getApplicationContext<Context>().mainTabsDataStore.edit { prefs ->
            prefs.remove(booleanPreferencesKey("search_defaults_enabled"))
        }
        // What every reader who finished the pre-3.3.2 first-run wizard had
        // stored: the wizard seeded its draft from the old off default and
        // saved it on Finish, without the reader choosing it.
        preferences.setSearchTab(false)
        preferences.setSearchTopBar(false)
        preferences.setSearchAnimeEnabled(false)
        preferences.setSearchMangaEnabled(false)

        preferences.migrateSearchDefaults()

        assertTrue(preferences.searchTab.first())
        assertTrue(preferences.searchTopBar.first())
        assertTrue(preferences.searchAnimeEnabled.first())
        assertTrue(preferences.searchMangaEnabled.first())

        preferences.setSearchTab(false)
        preferences.migrateSearchDefaults()
        assertFalse(
            "the marker must stop a second migration from overriding a new choice",
            preferences.searchTab.first()
        )
    }

    @Test
    fun `the two catalogue halves default on and round-trip independently`() = runTest {
        val preferences = preferences()

        assertTrue(preferences.searchAnimeEnabled.first())
        assertTrue(preferences.searchMangaEnabled.first())

        preferences.setSearchMangaEnabled(false)
        assertTrue(
            "turning manga off must not take anime with it; the two switches are " +
                "the point",
            preferences.searchAnimeEnabled.first()
        )
        assertFalse(preferences.searchMangaEnabled.first())

        preferences.setSearchAnimeEnabled(false)
        assertFalse(preferences.searchAnimeEnabled.first())
    }

    @Test
    fun `reset does not let the next launch re-enable search after a new choice`() = runTest {
        val preferences = preferences()
        preferences.reset()
        preferences.setSearchTab(false)
        preferences.migrateSearchDefaults()
        assertFalse(
            "reset has to record the migration, or every launch would undo the " +
                "reader's choice to hide Search",
            preferences.searchTab.first()
        )
    }

    @Test
    fun `reset brings the tab back to hidden`() = runTest {
        val preferences = preferences()
        preferences.setTierListTab(true)

        preferences.reset()

        assertFalse(
            "reset is the shipped default, which is off; a reset that turned the " +
                "tab on would be a second, hidden way to change the setting",
            preferences.tierListTab.first()
        )
    }
}
