package com.anisequel

import com.anisequel.ui.screens.settings.SettingsLevelMove
import com.anisequel.ui.screens.settings.SettingsPage
import com.anisequel.ui.screens.settings.settingsLevelMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Which kind of move a Settings level change is.
 *
 * The transition used to branch on `targetState != null`, which is true both
 * when a page opens *and* when one page replaces another at the same depth -
 * so a search hop from Appearance to Account took the push animation as though
 * Account were a level deeper than Appearance, and neither page was. It also
 * had only two shapes, so Back was the push reversed: a sideways pair the
 * screen's own KDoc calls the failure, because a pop must drop the page away
 * and leave the shelf put.
 *
 * [settingsLevelMove] is the pure half of that decision - the transition pairs
 * themselves are Compose objects a JVM test cannot introspect - so the table
 * is pinned here, and the drop the CLOSE branch draws is pinned at the source
 * like the other motion rules in `AnimationDisciplineTest`.
 */
class SettingsTransitionsTest {

    @Test
    fun `opening a page from the shelf is an open`() {
        assertEquals(
            SettingsLevelMove.OPEN,
            settingsLevelMove(initialState = null, targetState = SettingsPage.APPEARANCE)
        )
    }

    @Test
    fun `closing a page back to the shelf is a close`() {
        assertEquals(
            SettingsLevelMove.CLOSE,
            settingsLevelMove(initialState = SettingsPage.APPEARANCE, targetState = null)
        )
    }

    @Test
    fun `a hop between two pages is a peer, not an open`() {
        assertEquals(
            "Appearance -> Account are both pages, so neither is deeper: the " +
                "old targetState != null test classified this as an opening and " +
                "gave it the push animation",
            SettingsLevelMove.PEER,
            settingsLevelMove(
                initialState = SettingsPage.APPEARANCE,
                targetState = SettingsPage.ACCOUNT
            )
        )
        assertEquals(
            SettingsLevelMove.PEER,
            settingsLevelMove(initialState = SettingsPage.ACCOUNT, targetState = SettingsPage.APPEARANCE)
        )
    }

    @Test
    fun `no move is a peer, because there is no depth change to draw`() {
        assertEquals(
            SettingsLevelMove.PEER,
            settingsLevelMove(initialState = null, targetState = null)
        )
    }

    /**
     * The close branch drops the page; it must not slide it sideways.
     *
     * This is the regression that reached a build: the shelf returned from the
     * left while the page left to the right, so Back read as another push from
     * the other edge. The drop is a vertical exit, and the shelf returning in
     * place draws underneath it (a negative target z-index), not over it.
     */
    @Test
    fun `the close branch drops the page down and uncovers the shelf`() {
        val code = codeOnly(
            File(
                findProjectRoot(),
                "app/src/main/java/com/anisequel/ui/screens/settings/SettingsTransitions.kt"
            ).readText()
        )
        val close = code.substringAfter("SettingsLevelMove.CLOSE ->")
            .substringBefore("SettingsLevelMove.PEER ->")

        assertTrue(
            "a Settings pop must drop the page off the bottom edge; a horizontal " +
                "exit is Back dressed as a push the other way",
            close.contains("slideOutVertically")
        )
        assertFalse(
            "the close branch must not slide the page out sideways",
            close.contains("slideOutHorizontally")
        )
        assertTrue(
            "the shelf being uncovered must draw under the falling page, or it " +
                "fades in over the top of the drop it is meant to reveal",
            close.contains("targetContentZIndex = -1f")
        )
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }
}
