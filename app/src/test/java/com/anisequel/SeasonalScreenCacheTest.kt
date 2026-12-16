package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The screen's refresh-rate reading must not be frozen at first composition.
 *
 * The host, the Device Manager page and the Seasonal page each cached
 * `detectSeasonalScreen` in a `remember` and only re-read it on resume. Picking
 * Auto or a cap can change the window's refresh-rate category, and the system
 * can switch the panel's mode while the app is open; the cached reading then
 * kept resolving the old rate until the app restarted. One helper now re-reads
 * on resume and on every display change, and all three callers use it.
 */
class SeasonalScreenCacheTest {

    private val root = findProjectRoot()

    private fun source(path: String): String = File(root, path).readText()
        .replace(Regex("""/\*[\s\S]*?\*/"""), "")
        .replace(Regex("""//[^\n]*"""), "")

    @Test
    fun `the screen reading is refreshed on resume and on display changes`() {
        val helper = source(
            "app/src/main/java/com/anisequel/ui/components/seasonal/SeasonalScreenState.kt"
        )

        assertTrue(
            "the helper does not re-read the screen on resume",
            helper.contains("LaunchedEffect(resumed)")
        )
        assertTrue(
            "the helper does not listen for display changes",
            helper.contains("DisplayManager.DisplayListener")
        )
        assertTrue(
            "the helper does not re-read on a display change",
            helper.contains("onDisplayChanged")
        )
        assertTrue(
            "the helper never unregisters its display listener",
            helper.contains("unregisterDisplayListener")
        )
    }

    @Test
    fun `every frame-rate caller uses the shared screen reading`() {
        listOf(
            "app/src/main/java/com/anisequel/ui/components/seasonal/SeasonalParticleHost.kt",
            "app/src/main/java/com/anisequel/ui/screens/settings/DeviceManagerTab.kt",
            "app/src/main/java/com/anisequel/ui/screens/settings/SeasonalSettingsTab.kt"
        ).forEach { path ->
            val code = source(path)
            assertFalse(
                "$path still caches detectSeasonalScreen directly, so a mode change " +
                    "would leave the resolved rate stale",
                code.contains("detectSeasonalScreen(context)")
            )
            assertTrue(
                "$path does not use rememberSeasonalScreen",
                code.contains("rememberSeasonalScreen()")
            )
        }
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
