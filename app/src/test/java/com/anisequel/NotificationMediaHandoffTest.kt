package com.anisequel

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The notification's media page must not leave its detail window over a studio page.
 *
 * `SequelDetailSheet` is a `Dialog`, so it is a window of its own rather than a
 * child of the notification route. Passing the studio callback straight through
 * pushed the studio route behind that window, and the reader landed on the
 * notification's title page with the studio hidden underneath it. Every other
 * host closes its sheet before navigating; this one did not.
 *
 * The screen is source-checked because the failure is a window z-order, which a
 * JVM test cannot compose. The two halves of the fix are the handoff flag and the
 * resume effect that clears it when the reader comes back.
 */
class NotificationMediaHandoffTest {

    private val screen = File(
        findProjectRoot(),
        "app/src/main/java/com/anisequel/ui/screens/notifications/NotificationMediaScreen.kt"
    ).readText()
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .replace(Regex("//[^\\n]*"), "")

    @Test
    fun `the studio opens after the detail window has been put away`() {
        val handoff = screen
            .substringAfter("onOpenStudio = { id, name ->")
            .substringBefore("}")
        val hide = handoff.indexOf("studioHandoff = true")
        val open = handoff.indexOf("onOpenStudio(id, name)")

        assertTrue("the studio callback is gone: " + handoff, open >= 0)
        assertTrue(
            "the studio is still pushed while the detail dialog is on screen: " + handoff,
            hide in 0 until open
        )
    }

    @Test
    fun `the detail window comes back when the reader returns`() {
        assertTrue(
            "the sheet is not hidden during the handoff",
            screen.contains("loaded != null && !studioHandoff -> SequelDetailSheet(")
        )
        assertTrue(
            "the route's Back handler still fires over the studio page",
            screen.contains("BackHandler(enabled = !studioHandoff, onBack = onBack)")
        )
        assertTrue(
            "nothing clears the handoff, so leaving the studio lands on a blank route",
            screen.contains("LifecycleResumeEffect(Unit) {") &&
                screen.contains("studioHandoff = false")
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
