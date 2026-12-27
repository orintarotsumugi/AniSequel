package com.anisequel.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.mainTabsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "anisequel_main_tabs"
)

/**
 * Which pages the bottom bar offers.
 *
 * The tier list was a page pushed from the Library and the Profile, which meant
 * two doors into it and no door back that did not depend on which one the reader
 * used. It is one of the bar's pages now, so all three ways in agree about where
 * Back goes - but it is also the one page in the app that owns the whole screen:
 * a board is dragged, and the tray pinned over its bottom edge is the page's own
 * control. Hence a switch rather than a decision. A reader who ranks nothing
 * never meets a tab for it, and a reader who ranks everything gets one without a
 * trip through the Library.
 *
 * Off by default. The tab was on by default for one release, on the argument that
 * a feature nobody can find is a feature that does not exist. That argument holds
 * for the feature and not for the tab: the trophy in the Library and the row in the
 * profile are two visible doors into the same page, and the bar is the app's most
 * contended strip of screen. A reader who ranks nothing gets four tabs instead of
 * five and can turn the fifth on in Settings > Library > Bottom bar.
 *
 * Read through a [Flow] rather than a stored value so a flip in Settings reaches
 * the bar in the same session, without the app's root being rebuilt - the bar is
 * drawn by the host, and the host is what collects this.
 *
 * ## The top bar and the bottom bar are two answers, not one
 *
 * The shortcut switches and the tab switches used to write each other: turning a
 * top-bar shortcut on also turned its tab on, and turning a tab off also took the
 * shortcut away. A reader who wanted the trophy beside Settings without a fifth
 * tab could not have it, and a reader who turned the tab off lost a shortcut they
 * had chosen separately. They are independent surfaces and each switch now writes
 * only its own key. A page opened by a shortcut whose tab is hidden is still a
 * real page; the bottom bar simply draws no selected tab while it is on screen.
 */
class MainTabPreferences(private val context: Context) {

    private object Keys {
        val TIER_LIST_TAB = booleanPreferencesKey("tier_list_tab")
        val SEARCH_TAB = booleanPreferencesKey("search_tab")
        val SEARCH_ANIME = booleanPreferencesKey("search_anime")
        val SEARCH_MANGA = booleanPreferencesKey("search_manga")
        val SEARCH_TOP_BAR = booleanPreferencesKey("search_top_bar")
        val TIER_TOP_BAR = booleanPreferencesKey("tier_top_bar")
        val NOTIFICATIONS_TOP_BAR = booleanPreferencesKey("notifications_top_bar")
        val TOP_BAR_MARK = booleanPreferencesKey("top_bar_mark")
        val TOP_BAR_TITLE = booleanPreferencesKey("top_bar_title")
        val SEARCH_DEFAULTS_ENABLED = booleanPreferencesKey("search_defaults_enabled")
    }

    /**
     * Whether the tier list is one of the bar's pages.
     *
     * The name says *tab* rather than "tier list" because the tier list itself is
     * never hidden: the trophy in the Library and the row in the profile still
     * open it, and turning this off only takes it off the bar. A switch that
     * looked like it disabled the feature would be lying about what it does.
     */
    val tierListTab: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.TIER_LIST_TAB] ?: DEFAULT_TIER_LIST_TAB
    }

    suspend fun setTierListTab(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.TIER_LIST_TAB] = enabled
        }
    }

    /**
     * Whether the catalogue search is one of the bar's pages.
     *
     * On by default: unlike the tier list, there is no second door into Search -
     * a search field on the dashboard is the thing this page exists to replace -
     * so a reader who never sees the tab never finds the feature. The switch
     * still takes it off the bar for readers who do not want it; its subtitle
     * says what stays available when it is off.
     */
    val searchTab: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.SEARCH_TAB] ?: DEFAULT_SEARCH_TAB
    }

    suspend fun setSearchTab(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.SEARCH_TAB] = enabled
        }
    }

    /**
     * Whether the catalogue search may answer with anime.
     *
     * Two switches rather than one because the namespaces are independent: a
     * reader who tracks manga but no anime should not have to see an anime half
     * of every search, and a reader who wants both should not lose the anime
     * results because they hid the manga page. Both default on; turning both off
     * leaves no catalogue half to ask, and [com.anisequel.ui.navigation.enabledMainTabs]
     * then hides the Search tab rather than opening a page with nothing in it.
     */
    val searchAnimeEnabled: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.SEARCH_ANIME] ?: DEFAULT_SEARCH_ANIME
    }

    suspend fun setSearchAnimeEnabled(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.SEARCH_ANIME] = enabled
        }
    }

    /** The manga half of [searchAnimeEnabled]; same rules and default. */
    val searchMangaEnabled: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.SEARCH_MANGA] ?: DEFAULT_SEARCH_MANGA
    }

    suspend fun setSearchMangaEnabled(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.SEARCH_MANGA] = enabled
        }
    }

    /**
     * Whether the catalogue has a direct shortcut beside the top-bar profile/settings.
     *
     * On by default beside [searchTab]: the two are separate switches in Settings
     * but ship together on so search is reachable from either surface out of the box.
     */
    val searchTopBar: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.SEARCH_TOP_BAR] ?: DEFAULT_SEARCH_TOP_BAR
    }

    suspend fun setSearchTopBar(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.SEARCH_TOP_BAR] = enabled
        }
    }

    /** Whether tier lists have a direct top-bar shortcut. */
    val tierTopBar: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.TIER_TOP_BAR] ?: DEFAULT_TIER_TOP_BAR
    }

    suspend fun setTierTopBar(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.TIER_TOP_BAR] = enabled
        }
    }

    /**
     * Whether the inbox bell sits in the dashboard's top bar.
     *
     * On by default, unlike the two shortcuts above: the bell shipped before this
     * switch and is the only door into the notification centre. Hiding it is a
     * choice to declutter the bar, not a choice to discover the feature.
     */
    val notificationsTopBar: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.NOTIFICATIONS_TOP_BAR] ?: DEFAULT_NOTIFICATIONS_TOP_BAR
    }

    suspend fun setNotificationsTopBar(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.NOTIFICATIONS_TOP_BAR] = enabled
        }
    }

    /**
     * Whether the app logo mark is drawn at the start of the top bar.
     *
     * On by default: the mark is the app's identity in the header. Hiding it
     * leaves the title and the actions, so a reader who wants a quieter bar can
     * keep the name without the logo.
     */
    val showTopBarMark: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.TOP_BAR_MARK] ?: DEFAULT_TOP_BAR_MARK
    }

    suspend fun setShowTopBarMark(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.TOP_BAR_MARK] = enabled
        }
    }

    /**
     * Whether the app name and viewer handle are drawn in the top bar.
     *
     * On by default. Turning it off leaves the mark and the shortcut icons, which
     * is the compact bar a reader wants on a narrow screen.
     */
    val showTopBarTitle: Flow<Boolean> = context.mainTabsDataStore.data.map { preferences ->
        preferences[Keys.TOP_BAR_TITLE] ?: DEFAULT_TOP_BAR_TITLE
    }

    suspend fun setShowTopBarTitle(enabled: Boolean) {
        context.mainTabsDataStore.edit { preferences ->
            preferences[Keys.TOP_BAR_TITLE] = enabled
        }
    }

    /**
     * One-time migration for installs made when Search defaulted off.
     *
     * The first-run wizard seeded its draft from the old off default and saved it
     * on Finish, so readers who completed setup had `search_tab=false` stored
     * without ever choosing it. This enables the tab, its shortcut and both
     * catalogue halves once, then records the marker so a reader who later turns
     * search off keeps that choice across launches. The marker lives beside the
     * keys in the same store, so the write is one transaction.
     */
    suspend fun migrateSearchDefaults() {
        context.mainTabsDataStore.edit { preferences ->
            if (preferences[Keys.SEARCH_DEFAULTS_ENABLED] == true) return@edit
            preferences[Keys.SEARCH_TAB] = true
            preferences[Keys.SEARCH_TOP_BAR] = true
            preferences[Keys.SEARCH_ANIME] = true
            preferences[Keys.SEARCH_MANGA] = true
            preferences[Keys.SEARCH_DEFAULTS_ENABLED] = true
        }
    }

    /** Back to the shipped defaults: the inbox bell, mark and title shown, tiers hidden. */
    suspend fun reset() {
        context.mainTabsDataStore.edit { preferences ->
            preferences.remove(Keys.TIER_LIST_TAB)
            preferences.remove(Keys.SEARCH_TAB)
            preferences.remove(Keys.SEARCH_ANIME)
            preferences.remove(Keys.SEARCH_MANGA)
            preferences.remove(Keys.SEARCH_TOP_BAR)
            preferences.remove(Keys.TIER_TOP_BAR)
            preferences.remove(Keys.NOTIFICATIONS_TOP_BAR)
            preferences.remove(Keys.TOP_BAR_MARK)
            preferences.remove(Keys.TOP_BAR_TITLE)
            // Keep (and establish) the migration marker: removing it made the
            // next launch re-enable Search after the reader turned it off
            // following a reset. Reset already restores the wanted defaults.
            preferences[Keys.SEARCH_DEFAULTS_ENABLED] = true
        }
    }

    companion object {
        const val DEFAULT_TIER_LIST_TAB = false
        const val DEFAULT_SEARCH_TAB = true

        /** Both catalogue halves are on alongside the Search tab and shortcut. */
        const val DEFAULT_SEARCH_ANIME = true
        const val DEFAULT_SEARCH_MANGA = true
        const val DEFAULT_SEARCH_TOP_BAR = true
        const val DEFAULT_TIER_TOP_BAR = false
        const val DEFAULT_NOTIFICATIONS_TOP_BAR = true
        const val DEFAULT_TOP_BAR_MARK = true
        const val DEFAULT_TOP_BAR_TITLE = true
    }
}
