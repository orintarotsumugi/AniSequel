package com.anisequel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Schedule rows must key on the media namespace, not the id alone.
 *
 * Anime and manga number independently, so a show and a manga can share a
 * numeric id. Keying both rows on `mediaId` makes LazyColumn see duplicate
 * keys and throw during composition.
 */
class NovaScheduleLazyKeyTest {

    private val source = File(
        findProjectRoot(),
        "app/src/main/java/com/anisequel/ui/screens/nova/NovaScheduleScreen.kt"
    ).readText()

    @Test
    fun `schedule rows key on the media namespace`() {
        assertTrue(
            "airing rows keyed only by mediaId can collide with a manga row",
            source.contains("key = { \"airing_\${it.namespaceKey}\" }")
        )
        assertTrue(
            "upcoming rows keyed only by mediaId can collide with a manga row",
            source.contains("key = { \"upcoming_\${it.namespaceKey}\" }")
        )
        assertFalse(
            "a numeric media id is not unique across anime and manga",
            source.contains("key = { \"airing_\${it.mediaId}\" }") ||
                source.contains("key = { \"upcoming_\${it.mediaId}\" }")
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
