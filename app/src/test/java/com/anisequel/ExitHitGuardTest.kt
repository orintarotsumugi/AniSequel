package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The post-Back scroll bug, pinned at the source.
 *
 * During a pop the outgoing page stays on top and hit-testable while it leaves,
 * so the first drag on the revealed page was delivered to the outgoing page's
 * scrollable and swallowed; the second attempt worked after the outgoing
 * composition was disposed. The fix moves exiting content out of hit testing by
 * placement and draws it back by the same offset, and every Settings swap and
 * navigation destination goes through it.
 */
class ExitHitGuardTest {

    private val root = findProjectRoot()

    @Test
    fun `exiting content is moved out of hit testing and drawn in place`() {
        val guard = codeOnly(source(EXIT_HIT_GUARD))

        assertTrue(
            "the guard must follow the exiting transition target",
            guard.contains("transition.targetState == EnterExitState.PostExit")
        )
        assertTrue(
            "the guard must use the parent width when bounded so touch-target " +
                "expansion near the screen edge cannot reach it",
            guard.contains("constraints.hasBoundedWidth") &&
                guard.contains("constraints.maxWidth") &&
                guard.contains("ExitHitGuardClearance.roundToPx()")
        )
        assertTrue(
            "placement must be absolute, or RTL mirrors the offset back onscreen",
            guard.contains("placeable.place(offsetX, 0)")
        )
        assertFalse(
            "placeRelative would mirror the guard in RTL",
            guard.contains("placeRelative")
        )
        assertTrue(
            "drawing must be translated back by the placement offset",
            guard.contains("translate(left = -offsetX.toFloat())")
        )
        assertTrue(
            "changing the exiting bit must invalidate measurement and draw",
            guard.contains("invalidateMeasurement()") && guard.contains("invalidateDraw()")
        )
        assertTrue(
            "the exited content must be wrapped by the guard",
            guard.contains("Box(modifier = Modifier.exitHitGuard(exiting))")
        )
    }

    @Test
    fun `the settings page swaps all use the guarded AnimatedContent`() {
        val settings = listOf(
            "SettingsScreen.kt" to "settings_page_transition",
            "SettingsShelf.kt" to "settings_shelf_transition",
            "ThemeTab.kt" to "theme_section_transition"
        )
        settings.forEach { (fileName, label) ->
            val code = codeOnly(source("app/src/main/java/com/anisequel/ui/screens/settings/$fileName"))
            assertFalse(
                "$fileName bypasses the exit guard with a plain AnimatedContent",
                Regex("(?<!Guarded)AnimatedContent\\(").containsMatchIn(code)
            )
            val callAt = code.indexOf("GuardedAnimatedContent(")
            assertTrue("$fileName lost its guarded transition", callAt >= 0)
            assertTrue(
                "$fileName lost the $label transition",
                code.indexOf("label = \"$label\"", callAt) > callAt
            )
        }
    }

    @Test
    fun `every navigation graph registers through the guarded composable`() {
        val wrapper = codeOnly(source(GUARDED_COMPOSABLE))
        assertTrue(
            "the project-local composable wrapper is gone",
            wrapper.contains("fun NavGraphBuilder.composable(")
        )
        assertTrue(
            "the wrapper must delegate to navigation-compose's transition overload",
            wrapper.contains("composeDestination(") &&
                wrapper.contains("enterTransition = null")
        )
        assertTrue(
            "the wrapper must wrap destination content in the exit guard",
            wrapper.contains("GuardedTransitionContent {") &&
                wrapper.contains("content(entry)")
        )

        val directImports = File(root, "app/src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                file.readLines().any { it.trim() == "import androidx.navigation.compose.composable" }
            }
            .toList()
        assertTrue(
            "these files import navigation-compose's composable directly and " +
                "bypass the exit guard: $directImports",
            directImports.isEmpty()
        )

        val graphs = File(root, "app/src/main/java/com/anisequel/ui/navigation")
            .listFiles { file -> file.isFile && file.name.endsWith("NavGraph.kt") }
            .orEmpty()
        assertTrue("no navigation graph files found", graphs.isNotEmpty())
        graphs.forEach { file ->
            assertTrue(
                "${file.name} registers no composable destinations",
                file.readText().contains("composable(")
            )
        }
    }

    private fun codeOnly(text: String): String =
        text.replace(Regex("/\\*[\\s\\S]*?\\*/"), "").replace(Regex("//[^\\n]*"), "")

    private fun source(path: String): String = File(root, path).readText()

    private fun findProjectRoot(): File {
        var candidate = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (!File(candidate, "gradle.properties").isFile) {
            candidate = candidate.parentFile ?: error("could not locate project root")
        }
        return candidate
    }

    private companion object {
        const val EXIT_HIT_GUARD =
            "app/src/main/java/com/anisequel/ui/components/ExitHitGuard.kt"
        const val GUARDED_COMPOSABLE =
            "app/src/main/java/com/anisequel/ui/navigation/GuardedComposable.kt"
    }
}
