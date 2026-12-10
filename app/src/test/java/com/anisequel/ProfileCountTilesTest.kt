package com.anisequel

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The header count tiles open the list they count, on either kind of profile.
 *
 * ## Why this is a source scan
 *
 * The tap crosses five files - header, home tab, tabs content, borrowed tab,
 * navigation - and every hop compiles fine without the next one: a tile wired
 * in the header but never forwarded, or forwarded to a tab that never takes
 * the type, leaves a control that looks alive and does nothing, which is the
 * failure this file exists to catch. The assertions are the wire, not the
 * pixels: each file must name the hand-off the next one reads.
 *
 * ## The two answers a tap can get
 *
 * Somebody else's profile: the tiles switch to the borrowed List tab, scoped
 * to the half tapped - the type travels through the tabs content because the
 * tap and the answer compose on opposite sides of a tab switch. The reader's
 * own profile: there is no such tab, so the tile goes to the bar's Library
 * page, scoped by writing the type first - the dashboard shortcut's write-
 * then-switch, not a new mechanism.
 */
class ProfileCountTilesTest {

    private fun source(path: String): String =
        Regex("""/[*][\s\S]*?[*]/""")
            .replace(File(findProjectRoot(), path).readText()) { "" }
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

    @Test
    fun `the tiles are tappable and name the half they count`() {
        val header = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderCard.kt"
        )
        val tiles = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileHeaderStats.kt"
        )

        assertTrue(
            "the Anime tile is not tagged, so nothing can find or test it",
            header.contains("profile_anime_count")
        )
        assertTrue(
            "the Manga tile is not tagged, so nothing can find or test it",
            header.contains("profile_manga_count")
        )
        assertTrue(
            "the Anime tile reports no type, so it cannot open the anime half",
            header.contains("handler(LibraryType.ANIME)")
        )
        assertTrue(
            "the Manga tile reports no type, so it cannot open the manga half",
            header.contains("handler(LibraryType.MANGA)")
        )
        assertTrue(
            "the tiles are drawn with the plain Card, so the tap has nowhere to land",
            tiles.contains("onClick = onClick,")
        )
    }

    @Test
    fun `the tap is forwarded to the header and answered by the tabs content`() {
        val homeTab = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileHomeTab.kt"
        )
        val tabs = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileTabsContent.kt"
        )
        val borrowed = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileBorrowedListTab.kt"
        )
        val library = source(
            "app/src/main/java/com/anisequel/ui/screens/profile/ProfileLibraryTab.kt"
        )

        assertTrue(
            "the Home tab never hands the tap to the header it draws",
            homeTab.contains("onOpenCount = onOpenCount")
        )
        assertTrue(
            "another person's tiles do not switch to their List tab",
            tabs.contains("onSelectTab(BORROWED_LIST_TAB)")
        )
        assertTrue(
            "the tapped half is not carried across the tab switch to the List tab",
            tabs.contains("forcedListType = type") &&
                tabs.contains("requestedType = forcedListType")
        )
        assertTrue(
            "the capsule never spends the tapped half, so it would override the " +
                "type the reader later picks with the list's own chips on every " +
                "later visit through the capsule",
            tabs.contains("forcedListType = null")
        )
        assertTrue(
            "the reader's own tiles do not go to their Library page",
            tabs.contains("onOpenOwnLibrary(type)")
        )
        assertTrue(
            "the borrowed tab drops the requested type instead of scoping to it",
            borrowed.contains("forcedType = requestedType")
        )
        assertTrue(
            "the grid never takes a forced type, so a Manga tap lands on the " +
                "borrowed ANIME default",
            library.contains("forcedType: LibraryType? = null") &&
                library.contains("forcedType ?: remembered.type") &&
                library.contains("LaunchedEffect(forcedType)")
        )
    }

    @Test
    fun `the own-profile answer writes the type and switches to the Library tab`() {
        val destination = source(
            "app/src/main/java/com/anisequel/ui/navigation/ProfileDestination.kt"
        )
        val navigation = source(
            "app/src/main/java/com/anisequel/ui/navigation/AppNavigation.kt"
        )

        assertTrue(
            "the destination never hands the Library answer to the screen",
            destination.contains("onOpenOwnLibrary = onOpenLibrary")
        )
        assertTrue(
            "the Library is opened without writing the tapped type first, so " +
                "it lands on whatever type was remembered",
            navigation.contains("libraryPreferences.setType(type.name)")
        )
        assertEquals(
            "both profile graphs must open the Library the same way",
            2,
            navigation.split("onOpenLibrary = openLibraryAtType").size - 1
        )
    }

    private fun findProjectRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".")
        var candidate: File? = start
        while (candidate != null) {
            if (File(candidate, "gradle.properties").isFile) return candidate
            candidate = candidate.parentFile
        }
        error("could not locate gradle.properties from $start")
    }
}
