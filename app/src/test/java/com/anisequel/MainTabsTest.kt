package com.anisequel

import com.anisequel.ui.navigation.AppRoutes
import com.anisequel.ui.navigation.MainTab
import com.anisequel.ui.navigation.ProfileRoutes
import com.anisequel.ui.navigation.StudioRoutes
import com.anisequel.ui.navigation.WrapUpRoutes
import com.anisequel.ui.navigation.enabledMainTabs
import com.anisequel.ui.navigation.mainTabDestinations
import com.anisequel.ui.navigation.mainTabForRoute
import com.anisequel.ui.navigation.mainTabTarget
import com.anisequel.ui.navigation.showsMainBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The contract the main bottom bar rests on.
 *
 * Three things are pure facts here, and all of them fail silently at runtime if
 * they drift:
 *
 *  - **Which routes are the bar's pages.** `mainTabForRoute` is the whole
 *    visibility rule for everything *pushed* from a tab - a route that answers
 *    `null` gets no bar - so a new top-level page that forgets to answer hides the
 *    bar on itself, and a pushed screen that answers wrongly draws the bar (with a
 *    selected tab the reader never chose) over somebody else's dashboard or a
 *    Settings page.
 *  - **Which of those pages draw the bar.** `showsMainBar` is the exception the
 *    tier list needs: that page draws no bar at all, because its shelf, its board
 *    and the board's tray already own the bottom edge.
 *  - **The order of the destinations matches the list `MainBar` indexes.** `MainBar`
 *    passes `selectedIndex = tabs.indexOf(selected)` and turns the bar's index back
 *    into a `MainTab` with `tabs[index]`; the two only agree while the destination
 *    list is derived from the same list. A hand-written list that reordered two
 *    entries would not compile wrong anywhere - it would just select the wrong tab.
 *    This is also why the index cannot come from `MainTab.ordinal`: the tier tab can
 *    be switched off, and an ordinal would then point one slot too far right.
 *
 * The profile case is named rather than left to the general rule because it is the
 * one that looks like a literal and is not: `NavDestination.route` reports the
 * registered *pattern* (`profile?tab={tab}`), so a mapping written against
 * `ProfileRoutes.OWN_DEFAULT` (`profile?tab=`) would silently never match - the bar
 * would hide exactly on the tab that is the viewer's own profile.
 */
class MainTabsTest {

    @Test
    fun `every page of the bar answers with its tab`() {
        assertEquals(MainTab.HOME, mainTabForRoute(AppRoutes.DASHBOARD))
        // The demo runs without a session; to the reader it is the same page.
        assertEquals(MainTab.HOME, mainTabForRoute(AppRoutes.DASHBOARD_DEMO))
        assertEquals(MainTab.LIBRARY, mainTabForRoute(AppRoutes.LIBRARY))
        assertEquals(MainTab.SEARCH, mainTabForRoute(AppRoutes.SEARCH))
        assertEquals(MainTab.TIERS, mainTabForRoute(AppRoutes.TIER_LIST))
        assertEquals(MainTab.PROFILE, mainTabForRoute(ProfileRoutes.OWN_ROUTE))
    }

    @Test
    fun `a screen pushed from a tab gets no bar`() {
        val pushed = listOf(
            AppRoutes.LOGIN,
            AppRoutes.SETTINGS,
            // Somebody else's dashboard, reached by scanning a name - not the
            // viewer's Home.
            AppRoutes.DASHBOARD_USER,
            // The pattern, not a built route: this is what `currentDestination.route`
            // reports, and building one here would call `android.net.Uri` - a stub,
            // not an implementation, in a plain JVM test.
            StudioRoutes.ROUTE,
            ProfileRoutes.BY_USERNAME,
            ProfileRoutes.BY_ID,
            // The route the profile is *navigated* with, as opposed to the pattern
            // `currentDestination.route` reports. Reaching this string from the
            // mapper would mean matching on a literal that never appears.
            ProfileRoutes.OWN_DEFAULT,
            WrapUpRoutes.ROUTE
        )

        pushed.forEach { route ->
            assertNull(
                "$route is not one of the bar's pages, so the bar must not be " +
                    "drawn over it",
                mainTabForRoute(route)
            )
        }
    }

    @Test
    fun `a route the bar does not know about gets no bar`() {
        assertNull(mainTabForRoute(null))
        assertNull(mainTabForRoute("somewhere_new"))
    }

    /**
     * The tier list is still one of the bar's *pages* - it is a tab, and the joke
     * rule and the tab-change announcement read it as one - but it draws no bar.
     *
     * Both directions of this have been wrong and shipped. It once hid the bar only
     * while a board was open, on the theory that the shelf was an ordinary page; the
     * shelf then reserved the bar's clearance and drew the bar over its own bottom
     * edge. Before that it was a bare route test, and the argument against it was
     * that the shelf became the one page you cannot leave by the bar - true, and
     * accepted: the shelf has a Back arrow in its own top bar and the system back
     * gesture, and a floating tab pill under a board being dragged is a second set
     * of controls in the same strip.
     */
    @Test
    fun `the tier list is one of the bar's pages and draws no bar`() {
        assertEquals(MainTab.TIERS, mainTabForRoute(AppRoutes.TIER_LIST))
        assertFalse(
            "the tier list owns its own bottom edge: its shelf, its board and the " +
                "board's tray are all drawn there",
            showsMainBar(mainTabForRoute(AppRoutes.TIER_LIST))
        )
    }

    @Test
    fun `every other page of the bar draws it`() {
        listOf(
            AppRoutes.DASHBOARD,
            AppRoutes.DASHBOARD_DEMO,
            AppRoutes.LIBRARY,
            AppRoutes.SEARCH,
            ProfileRoutes.OWN_ROUTE
        ).forEach { route ->
            assertTrue(
                "$route must draw the bar",
                showsMainBar(mainTabForRoute(route))
            )
        }
        assertFalse(
            "a pushed screen draws no bar",
            showsMainBar(mainTabForRoute(AppRoutes.SETTINGS))
        )
        assertFalse(showsMainBar(null))
    }

    @Test
    fun `the bar reads Home, Library, Tiers, Profile, once each`() {
        val tabs = enabledMainTabs(tierListTab = true, searchTab = false)
        val destinations = mainTabDestinations(
            tabs = tabs,
            profileAvatarUrl = null
        )

        // The order is the requirement the bar was built to - Home, the viewer's
        // own list, the ranking, then the viewer - and it is also the enum's order,
        // which is what `MainBar` indexes by. A reorder fails here rather than
        // selecting a tab nobody chose.
        assertEquals(
            listOf("Home", "Library", "Tiers", "Profile"),
            destinations.map { it.label }
        )
        assertEquals(
            listOf(
                "main_tab_home",
                "main_tab_library",
                "main_tab_tiers",
                "main_tab_profile"
            ),
            destinations.map { it.testTag }
        )
        // One destination per *enabled* tab, not per enum entry: the bar has
        // optional pages now (the tier list and the catalogue search), and
        // counting the enum would fail the moment a third optional page is added
        // for a reason that has nothing to do with this list's order.
        assertEquals(tabs.size, destinations.size)
    }

    @Test
    fun `turning the search tab on adds one slot between Library and Tiers`() {
        val tabs = enabledMainTabs(tierListTab = true, searchTab = true)

        assertEquals(
            listOf(MainTab.HOME, MainTab.LIBRARY, MainTab.SEARCH, MainTab.TIERS, MainTab.PROFILE),
            tabs
        )
        assertEquals(
            "the search page is the bar's page, so the bar stays drawn over it",
            MainTab.SEARCH,
            mainTabForRoute(AppRoutes.SEARCH)
        )
        assertEquals(
            "a search tab is an alternative to Home like every other tab",
            AppRoutes.SEARCH,
            mainTabTarget(MainTab.SEARCH, signedIn = true).route
        )
    }

    @Test
    fun `both catalogue halves off hides the search tab and its shortcut`() {
        assertFalse(
            "a Search tab with neither anime nor manga to search is an empty room",
            enabledMainTabs(
                tierListTab = false,
                searchTab = true,
                searchAnimeEnabled = false,
                searchMangaEnabled = false
            ).contains(MainTab.SEARCH)
        )
        assertTrue(
            "one half is enough; the page still has a question to answer",
            enabledMainTabs(
                tierListTab = false,
                searchTab = true,
                searchAnimeEnabled = true,
                searchMangaEnabled = false
            ).contains(MainTab.SEARCH)
        )
    }

    @Test
    fun `the search tab is on by default`() {
        assertTrue(
            "Search ships on so every reader can find the feature; the tier list " +
                "stays off because the Library and profile are two other doors into it",
            com.anisequel.data.repository.MainTabPreferences.DEFAULT_SEARCH_TAB
        )
        assertEquals(
            listOf(MainTab.HOME, MainTab.LIBRARY, MainTab.SEARCH),
            enabledMainTabs(tierListTab = false).take(3)
        )
        assertFalse(
            "turning the tab off still removes it from the bar",
            enabledMainTabs(tierListTab = false, searchTab = false).contains(MainTab.SEARCH)
        )
    }

    @Test
    fun `turning the tier tab off removes one slot and nothing else`() {
        val tabs = enabledMainTabs(tierListTab = false, searchTab = false)

        assertEquals(listOf(MainTab.HOME, MainTab.LIBRARY, MainTab.PROFILE), tabs)
        assertEquals(
            "the bar's index is an index into this list, so the Profile tab must " +
                "move from 3 to 2 rather than pointing at nothing",
            2,
            tabs.indexOf(MainTab.PROFILE)
        )
        assertEquals(
            "the setting only takes the tab off the bar; the page is still one of " +
                "the bar's pages for the joke scope and for Back",
            MainTab.TIERS,
            mainTabForRoute(AppRoutes.TIER_LIST)
        )
    }

    @Test
    fun `the tier tab is between the library and the profile`() {
        val tabs = enabledMainTabs(tierListTab = true)

        assertEquals(
            "the order is the enum's order, and the tier list was asked for " +
                "between Library and Profile",
            listOf(MainTab.HOME, MainTab.LIBRARY, MainTab.SEARCH, MainTab.TIERS, MainTab.PROFILE),
            tabs
        )
        assertEquals(
            "with Search off, Tiers still sits between Library and Profile",
            listOf(MainTab.HOME, MainTab.LIBRARY, MainTab.TIERS, MainTab.PROFILE),
            enabledMainTabs(tierListTab = true, searchTab = false)
        )
    }

    @Test
    fun `every tab is an alternative to Home, in both sessions`() {
        // Home is the page every tab is popped back to, and it is two routes
        // because the demo has no session. The profile used to replace the demo
        // dashboard instead of stacking on it, which left the profile alone on the
        // stack: its back arrow did nothing, and Home/Profile round trips pushed a
        // duplicate profile each time.
        MainTab.entries.forEach { tab ->
            val signedIn = mainTabTarget(tab, signedIn = true)
            assertEquals(
                "a signed-in tab must keep the signed-in dashboard underneath it",
                AppRoutes.DASHBOARD,
                signedIn.homeRoute
            )

            val demo = mainTabTarget(tab, signedIn = false)
            assertEquals(
                "a demo tab must keep the demo dashboard underneath it - including " +
                    "Profile, which is a tab like any other",
                AppRoutes.DASHBOARD_DEMO,
                demo.homeRoute
            )
        }

        assertEquals(AppRoutes.DASHBOARD, mainTabTarget(MainTab.HOME, signedIn = true).route)
        assertEquals(AppRoutes.DASHBOARD_DEMO, mainTabTarget(MainTab.HOME, signedIn = false).route)
        assertEquals(AppRoutes.LIBRARY, mainTabTarget(MainTab.LIBRARY, signedIn = true).route)
        assertEquals(AppRoutes.TIER_LIST, mainTabTarget(MainTab.TIERS, signedIn = false).route)
        assertEquals(
            ProfileRoutes.OWN_DEFAULT,
            mainTabTarget(MainTab.PROFILE, signedIn = false).route
        )
    }

    /**
     * The pop anchor must stay a String route or a graph id, never an `Any`.
     *
     * 3.4.0 computed one `anchor` from `String` and `Int` branches. Its static
     * type became `Any`, so `popUpTo(anchor)` resolved to Navigation's generic
     * `popUpTo<T : Any>(route: T)`, which stored the route as a type-safe
     * object. Every tab switch from a stack without Home then threw
     * `Destination with route String cannot be found in navigation graph ...`.
     *
     * This is a source check because the failing overload is selected at
     * compile time and the graph itself needs a device to run. The branches
     * are pinned too, so deleting the feature cannot make this pass vacuously.
     */
    @Test
    fun `the pop anchor keeps typed route and id branches`() {
        var dir = File(".").absoluteFile
        while (!File(dir, "settings.gradle.kts").exists()) {
            dir = dir.parentFile ?: error("no settings.gradle.kts above the working directory")
        }
        val source = File(
            dir,
            "app/src/main/java/com/anisequel/ui/navigation/MainTabs.kt"
        ).readText()
        val code = source.lines().filterNot { line ->
            val trimmed = line.trimStart()
            trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")
        }.joinToString("\n")

        assertFalse(
            "MainTabs.kt calls popUpTo(anchor); an anchor inferred from String and " +
                "Int is Any and selects Navigation's generic popUpTo<T>, which " +
                "crashes looking up the String route as a type-safe object.",
            Regex("""\bpopUpTo\s*\(\s*anchor\s*\)""").containsMatchIn(code)
        )
        assertTrue(
            "the two typed popUpTo branches must both remain",
            code.contains("popUpTo(target.homeRoute)") &&
                code.contains("popUpTo(graph.findStartDestination().id)")
        )
    }

    @Test
    fun `only the profile tab carries the avatar, and it keeps a glyph without one`() {
        val avatar = "https://s4.anilist.co/file/avatar.png"

        mainTabDestinations(
            tabs = enabledMainTabs(tierListTab = true),
            profileAvatarUrl = avatar
        ).forEach { destination ->
            val isProfile = destination.testTag == "main_tab_profile"
            assertEquals(
                "the avatar is the Profile tab's identity; drawing it on any other " +
                    "tab would make two destinations look like the same place",
                if (isProfile) avatar else null,
                destination.iconUrl
            )
        }

        val withoutAvatar = mainTabDestinations(
            tabs = enabledMainTabs(tierListTab = true),
            profileAvatarUrl = null
        ).first { it.testTag == "main_tab_profile" }
        assertTrue(
            "the bar is drawn while the viewer's avatar is still loading, and a tab " +
                "with no icon and no image is a hole in the bar",
            withoutAvatar.iconUrl == null
        )
    }
}
