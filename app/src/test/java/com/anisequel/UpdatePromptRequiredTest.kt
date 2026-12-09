package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The important-release prompt's shape, read off the source.
 *
 * None of this is observable without a device: that Back is refused, that
 * the prompt takes the whole screen, that there is no *Later* to tap.
 * Each of those failed *open* the first time - a required update that can
 * be waved away is an optional update with alarming copy - so the calls
 * that keep it shut are pinned here, in the same spirit as
 * [EnumKeepRuleTest] and the workflow pins in [UpdateManifestTest].
 *
 * What is *not* pinned is the copy's wording beyond the one sentence the
 * whole feature exists to say.
 */
class UpdatePromptRequiredTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()

    private val dialogs = source(
        "app/src/main/java/com/anisequel/ui/components/update/UpdateDialogs.kt"
    )
    private val controller = source(
        "app/src/main/java/com/anisequel/ui/components/update/UpdateController.kt"
    )

    private fun requiredScreen(): String {
        val start = dialogs.indexOf("fun RequiredUpdateScreen")
        assertTrue("the full-screen required prompt must exist", start >= 0)
        val end = dialogs.indexOf("fun performUpdateAction", start)
        assertTrue("the required screen must end before the shared helpers", end > start)
        return dialogs.substring(start, end)
    }

    @Test
    fun `the required prompt takes the whole screen and refuses dismissal`() {
        val screen = requiredScreen()
        assertTrue(
            "the prompt must ignore the platform dialog width or it is a dialog, not a screen",
            screen.contains("usePlatformDefaultWidth = false")
        )
        assertTrue(
            "Back must be refused by the dialog itself, not by an ignored callback",
            screen.contains("dismissOnBackPress = false")
        )
        assertTrue(
            "an outside tap must not be able to leave the prompt",
            screen.contains("dismissOnClickOutside = false")
        )
        assertTrue(
            "the surface must fill the screen",
            screen.contains("fillMaxSize()")
        )
    }

    @Test
    fun `the required prompt says it is important and offers no way out`() {
        val screen = requiredScreen()
        assertTrue(
            "the screen must tell the user this update is important",
            screen.contains("Important update required") &&
                screen.contains("is an important")
        )
        assertFalse(
            "a required prompt with a Later button is an optional prompt",
            screen.contains("\"Later\"")
        )
        assertFalse(
            "reset() on the required screen would un-block the build it is forcing",
            screen.contains("reset()")
        )
    }

    @Test
    fun `a re-check cannot overwrite a required prompt with a failure`() {
        // check() landing in Failed over a required Available would drop
        // the only enforcement the feature has: the prompt host draws
        // nothing for Failed, so the user is handed back to a build that
        // may not keep running because a re-check found no network.
        assertTrue(
            controller.contains("(state as? UpdateUiState.Available)?.required == true) return")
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
