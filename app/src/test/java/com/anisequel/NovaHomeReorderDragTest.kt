package com.anisequel

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Nova home shelf reorder: the row sticks under the finger, the page does
 * not scroll instead.
 *
 * ## The failure these two pins are
 *
 * Dragging a shelf row used to scroll the Settings page rather than move the
 * row, and an upward drag read as the shelf refusing to move. Two halves,
 * either of which alone brings it back:
 *
 * 1. The rows were keyed by position. The moment a swap moved a row, the row
 *    landing in its slot inherited a different section - and its
 *    `pointerInput(section, ...)` restarted mid-gesture. A restarted drag
 *    detector misses the pointer stream it was already following, so the drag
 *    died on the spot ("it doesn't stick").
 * 2. Nothing stopped the page itself from claiming the same finger. Once the
 *    row's detector died, the column's vertical scroll took the gesture
 *    ("it always scrolls the UI").
 *
 * Keying each row on its section makes the composition - detector included -
 * travel with the row; turning the page's scroll off for the length of a
 * drag removes the competing claim. Pin both, because fixing only one still
 * leaves the reader fighting their own settings page.
 */
class NovaHomeReorderDragTest {

    private fun source(path: String): String =
        Regex("""/[*][\s\S]*?[*]/""")
            .replace(File(findProjectRoot(), path).readText()) { "" }
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")

    @Test
    fun `each shelf row is keyed on its section, not its slot`() {
        val page = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/InterfaceNovaHome.kt"
        )

        assertTrue(
            "rows are keyed by position, so a swap restarts the dragged row's " +
                "pointerInput mid-gesture and the drag dies",
            page.contains("key(section.storageValue)")
        )
    }

    @Test
    fun `the settings page does not scroll while a shelf is being dragged`() {
        val page = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/InterfaceNovaHome.kt"
        )
        val components = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/SettingsComponents.kt"
        )

        assertTrue(
            "the reorder page never turns its own scroll off, so the page " +
                "still claims the dragging finger",
            page.contains("scrollEnabled = dragged == null")
        )
        assertTrue(
            "the shared settings column cannot be told not to scroll, so the " +
                "fix above has nothing to hold",
            components.contains("scrollEnabled: Boolean = true") &&
                components.contains("verticalScroll(rememberScrollState(), enabled = scrollEnabled)")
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
