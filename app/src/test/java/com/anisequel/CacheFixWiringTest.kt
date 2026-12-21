package com.anisequel

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards for the cache fixes whose failure mode is a wiring call rather than a
 * pure value: Coil's memory clear, the widget's atomic fallback and access touch,
 * LiveChart's cached miss, and BetterPosters' snapshot ordering.
 */
class CacheFixWiringTest {

    private fun source(path: String): String {
        val file = File(findProjectRoot(), path)
        assertTrue("missing source file: $path", file.isFile)
        return file.readText()
            .replace(Regex("""/\*[\s\S]*?\*/"""), "")
            .lines()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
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

    @Test
    fun `livechart caches a dropped request as a miss`() {
        val text = source(
            "app/src/main/java/com/anisequel/data/repository/LiveChartCoverRepository.kt"
        )
        val catchBlock = text.substringAfter("catch (_: Exception)")
            .substringBefore("finally")
        assertTrue(
            "the exception path returns an empty artwork without storing the miss, " +
                "so reopening the viewer re-hits LiveChart immediately",
            catchBlock.contains("cache[key] = Cached(miss, nowMillis())")
        )
    }

    @Test
    fun `betterposters snapshot writes cannot land out of order`() {
        val text = source(
            "app/src/main/java/com/anisequel/data/network/BetterPostersApi.kt"
        )
        assertTrue(
            "snapshot capture has no version",
            text.contains("SnapshotWrite(++nextSnapshotVersion, snapshotLocked())")
        )
        assertTrue(
            "snapshot writes are not serialised by version",
            text.contains("snapshotWriteMutex.withLock") &&
                text.contains("snapshot.version <= lastWrittenSnapshotVersion")
        )
    }

    @Test
    fun `clearing cover artwork clears the coil memory cache too`() {
        val controls = source(
            "app/src/main/java/com/anisequel/ui/screens/settings/CoverCacheControls.kt"
        )
        assertTrue(
            "Settings clearCoverCache leaves every decoded cover in memory",
            controls.contains("imageLoader.memoryCache?.clear()") &&
                controls.contains("imageLoader.diskCache?.clear()")
        )

        val storage = source("app/src/main/java/com/anisequel/data/storage/AppStorageManager.kt")
        val clear = storage.substringAfter("private fun clearCoverArtwork")
            .substringBefore("private fun clearDirectory")
        assertTrue(
            "Storage shelf COVER_ARTWORK clear leaves every decoded cover in memory",
            clear.contains("app.imageLoader.memoryCache?.clear()")
        )
    }

    @Test
    fun `a saved widget cover touches access time for pruning`() {
        val widget = source("app/src/main/java/com/anisequel/ui/widget/WidgetCover.kt")
        val read = widget.substringAfter("private fun readSavedCover")
            .substringBefore("fun saveCover")
        assertTrue(
            "reading a saved cover never refreshes its mtime, so pruning deletes " +
                "the covers the launcher actually uses",
            read.contains("file.setLastModified(System.currentTimeMillis())")
        )
    }

    @Test
    fun `the old wall-clock subtraction expiry is gone`() {
        val repository = source(
            "app/src/main/java/com/anisequel/data/repository/AniListRepositoryImpl.kt"
        )
        val snapshots = source(
            "app/src/main/java/com/anisequel/data/repository/SnapshotStore.kt"
        )
        assertFalse(
            "AniListRepositoryImpl still uses a subtraction that keeps future stamps fresh",
            repository.contains("nowMillis() - entry.storedAtMillis >")
        )
        assertFalse(
            "SnapshotStore still uses a subtraction that keeps future stamps fresh",
            snapshots.contains("nowMillis() - entry.storedAtMillis >")
        )
    }
}
