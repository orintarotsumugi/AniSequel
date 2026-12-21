package com.anisequel.data.storage

import android.content.Context
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class AppStorageKind { SAVED, CACHE, TEMPORARY }

/**
 * Which private folder an entry measures.
 *
 * The area is what a per-folder clear acts on. It is separate from [label] and
 * [detail] because those are copy, and copy must not be the key a delete uses: a
 * reworded label would silently detach its button from the folder it clears.
 */
enum class AppStorageArea {
    PREFERENCES,
    SNAPSHOTS,
    FONTS,
    CUSTOM_LOGO,
    CUSTOM_REFRESH_GIF,
    DIAGNOSTICS,
    POSTER_IDS,
    UPDATES,
    COVER_ARTWORK,
    WIDGET_COVERS,
    SVG_CACHE,
    TEMPORARY,
    OTHER
}

data class AppStorageEntry(
    val label: String,
    val detail: String,
    val bytes: Long,
    val kind: AppStorageKind,
    val area: AppStorageArea = AppStorageArea.OTHER
) {
    /**
     * Whether clearing this folder is safe and meaningful from the storage UI.
     *
     * Saved preferences, snapshots, fonts, the logo and the imported GIF are user
     * data, not disposable copies - an accidental tap must not delete them. Cache
     * entries and diagnostics are reproducible or explicitly removable.
     */
    val clearable: Boolean
        get() = when (area) {
            AppStorageArea.DIAGNOSTICS,
            AppStorageArea.POSTER_IDS,
            AppStorageArea.UPDATES,
            AppStorageArea.COVER_ARTWORK,
            AppStorageArea.WIDGET_COVERS,
            AppStorageArea.SVG_CACHE,
            AppStorageArea.TEMPORARY -> true
            else -> false
        }
}

data class AppStorageSnapshot(
    val entries: List<AppStorageEntry>,
    val savedBytes: Long,
    val cacheBytes: Long,
    val temporaryBytes: Long
) {
    val totalBytes: Long get() = savedBytes + cacheBytes + temporaryBytes

    /** The share of on-disk bytes that is app-owned data rather than a cache. */
    val savedFraction: Float
        get() = if (totalBytes <= 0L) 0f else (savedBytes.toDouble() / totalBytes).toFloat()
}

/**
 * Measures the folders the app owns, without asking Android for a whole-device
 * storage figure.
 *
 * ## Why every folder is listed separately
 *
 * The first version collapsed "everything in filesDir that is not settings or
 * fonts" into one "Settings & local data" row, and counted `datastore` twice:
 * once in `preferences` and again through `otherSaved`, because `otherSaved` was
 * computed as `filesRoot - datastore - fonts` and then added to `preferences`.
 * The same file is now assigned to exactly one area, and a destination the app
 * can clear gets its own entry so the reader can see what a clear will remove
 * before tapping it.
 *
 * Nothing outside filesDir, shared_prefs, noBackupFilesDir and cacheDir is
 * counted: those are the roots the features actually write to.
 */
object AppStorageManager {

    @OptIn(ExperimentalCoilApi::class)
    suspend fun read(context: Context): AppStorageSnapshot = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val filesRoot = app.filesDir
        val noBackupRoot = app.noBackupFilesDir
        val cacheRoot = app.cacheDir
        val sharedPrefs = File(filesRoot.parentFile, "shared_prefs")

        val datastore = File(filesRoot, "datastore")
        val fonts = File(filesRoot, "fonts")
        val logo = File(filesRoot, "logo")
        val refreshGifs = File(filesRoot, "refresh_gifs")
        val diagnostics = File(filesRoot, "diagnostics")
        val updates = File(filesRoot, "updates")
        val posterIds = File(filesRoot, "better_posters_ids.json")

        val snapshots = File(noBackupRoot, "anilist_snapshots")
        val coverArtwork = File(noBackupRoot, "anilist_cover_cache")
        val widgetCovers = File(noBackupRoot, "widget_cover_cache")
        val svgCache = File(noBackupRoot, "nova_svg_cache")

        val datastoreBytes = treeBytes(datastore)
        val sharedPrefsBytes = treeBytes(sharedPrefs)
        val fontBytes = treeBytes(fonts)
        val logoBytes = treeBytes(logo)
        val refreshGifBytes = treeBytes(refreshGifs)
        val diagnosticsBytes = treeBytes(diagnostics)
        val updatesBytes = treeBytes(updates)
        val posterIdBytes = treeBytes(posterIds)

        val filesKnown = datastoreBytes + fontBytes + logoBytes + refreshGifBytes +
            diagnosticsBytes + updatesBytes + posterIdBytes
        // Anything the app wrote directly into filesDir outside the named folders.
        // Residual rather than a second walk of each folder: every named byte is
        // subtracted once, so the saved total equals the sum of its entries.
        val filesOther = (treeBytes(filesRoot) - filesKnown).coerceAtLeast(0L)

        val snapshotBytes = treeBytes(snapshots)
        val coverBytes = treeBytes(coverArtwork)
        val widgetCoverBytes = treeBytes(widgetCovers)
        val svgCacheBytes = treeBytes(svgCache)
        val noBackupKnown = snapshotBytes + coverBytes + widgetCoverBytes + svgCacheBytes
        val noBackupOther = (treeBytes(noBackupRoot) - noBackupKnown).coerceAtLeast(0L)

        val temporaryBytes = treeBytes(cacheRoot)
        val otherBytes = filesOther + noBackupOther

        val entries = buildList {
            add(
                AppStorageEntry(
                    "Preferences & local data",
                    "DataStore and shared preferences: theme, lists, hidden titles, reads",
                    datastoreBytes + sharedPrefsBytes,
                    AppStorageKind.SAVED,
                    AppStorageArea.PREFERENCES
                )
            )
            add(
                AppStorageEntry(
                    "Profile & list snapshots",
                    "Saved offline copies used by Library and Profile",
                    snapshotBytes,
                    AppStorageKind.SAVED,
                    AppStorageArea.SNAPSHOTS
                )
            )
            add(
                AppStorageEntry(
                    "Custom fonts",
                    "Imported and downloaded font files",
                    fontBytes,
                    AppStorageKind.SAVED,
                    AppStorageArea.FONTS
                )
            )
            add(
                AppStorageEntry(
                    "Custom app logo",
                    "Your cropped in-app logo image",
                    logoBytes,
                    AppStorageKind.SAVED,
                    AppStorageArea.CUSTOM_LOGO
                )
            )
            add(
                AppStorageEntry(
                    "Imported refresh GIF",
                    "The pull-to-refresh animation you chose",
                    refreshGifBytes,
                    AppStorageKind.SAVED,
                    AppStorageArea.CUSTOM_REFRESH_GIF
                )
            )
            add(
                AppStorageEntry(
                    "Diagnostics & crash reports",
                    "Last crash trace and session health report",
                    diagnosticsBytes,
                    AppStorageKind.SAVED,
                    AppStorageArea.DIAGNOSTICS
                )
            )
            add(
                AppStorageEntry(
                    "Poster mapping cache",
                    "AniList to IMDb ids used by BetterPosters",
                    posterIdBytes,
                    AppStorageKind.CACHE,
                    AppStorageArea.POSTER_IDS
                )
            )
            add(
                AppStorageEntry(
                    "Downloaded updates",
                    "Release APKs waiting to be installed",
                    updatesBytes,
                    AppStorageKind.CACHE,
                    AppStorageArea.UPDATES
                )
            )
            add(
                AppStorageEntry(
                    "Cover artwork",
                    "Poster and banner disk cache, kept across updates",
                    coverBytes,
                    AppStorageKind.CACHE,
                    AppStorageArea.COVER_ARTWORK
                )
            )
            add(
                AppStorageEntry(
                    "Widget covers",
                    "Home-screen widget artwork saved for offline display",
                    widgetCoverBytes,
                    AppStorageKind.CACHE,
                    AppStorageArea.WIDGET_COVERS
                )
            )
            add(
                AppStorageEntry(
                    "SVG card cache",
                    "Sanitised bio SVG documents cached on disk",
                    svgCacheBytes,
                    AppStorageKind.CACHE,
                    AppStorageArea.SVG_CACHE
                )
            )
            add(
                AppStorageEntry(
                    "Temporary files",
                    "Exports, bundled GIF copies and restore staging; safe to clear",
                    temporaryBytes,
                    AppStorageKind.TEMPORARY,
                    AppStorageArea.TEMPORARY
                )
            )
            if (otherBytes > 0L) {
                add(
                    AppStorageEntry(
                        "Other app files",
                        "Files written outside the folders above",
                        otherBytes,
                        AppStorageKind.SAVED,
                        AppStorageArea.OTHER
                    )
                )
            }
        }

        AppStorageSnapshot(
            entries = entries,
            savedBytes = entries.filter { it.kind == AppStorageKind.SAVED }.sumOf { it.bytes },
            cacheBytes = entries.filter { it.kind == AppStorageKind.CACHE }.sumOf { it.bytes },
            temporaryBytes = entries.filter { it.kind == AppStorageKind.TEMPORARY }.sumOf { it.bytes }
        )
    }

    /**
     * Clears one area from the storage shelf.
     *
     * The switch is the same list [AppStorageEntry.clearable] advertises. A
     * saved-data area reaches the `else` branch and changes nothing, so a future
     * call site cannot delete preferences or snapshots through a folder button.
     */
    suspend fun clearArea(context: Context, area: AppStorageArea): Unit =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            when (area) {
                AppStorageArea.TEMPORARY -> clearDirectory(app.cacheDir)
                AppStorageArea.COVER_ARTWORK -> clearCoverArtwork(app)
                AppStorageArea.WIDGET_COVERS ->
                    clearDirectory(File(app.noBackupFilesDir, "widget_cover_cache"))
                AppStorageArea.SVG_CACHE ->
                    clearDirectory(File(app.noBackupFilesDir, "nova_svg_cache"))
                AppStorageArea.POSTER_IDS -> {
                    val file = File(app.filesDir, "better_posters_ids.json")
                    runCatching { file.delete() }
                }
                AppStorageArea.UPDATES ->
                    clearDirectory(File(app.filesDir, "updates"))
                AppStorageArea.DIAGNOSTICS ->
                    clearDirectory(File(app.filesDir, "diagnostics"))
                else -> Unit
            }
        }

    suspend fun clearTemporary(context: Context): Unit = withContext(Dispatchers.IO) {
        // Recursive: cacheDir has nested folders (exports, refresh_gifs and the
        // restore staging directory), and deleting only the direct children on a
        // directory throws or leaves the nested files behind.
        clearDirectory(context.applicationContext.cacheDir)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun clearCoverArtwork(app: Context) {
        // Both tiers, matching the Settings clear action: the decoded memory
        // cache used to keep serving posters after the disk cache was emptied.
        runCatching { app.imageLoader.memoryCache?.clear() }
        val cleared = runCatching {
            app.imageLoader.diskCache?.clear()
            true
        }.getOrDefault(false)
        if (!cleared) {
            clearDirectory(File(app.noBackupFilesDir, "anilist_cover_cache"))
        }
    }

    private fun clearDirectory(directory: File) {
        directory.listFiles().orEmpty().forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val units = listOf("KB", "MB", "GB")
        var value = bytes.toDouble() / 1024.0
        var unit = 0
        while (value >= 1024.0 && unit < units.lastIndex) {
            value /= 1024.0
            unit += 1
        }
        return if (value >= 100.0) {
            "${value.toInt()} ${units[unit]}"
        } else {
            String.format(java.util.Locale.US, "%.1f %s", value, units[unit])
        }
    }

    private fun treeBytes(root: File): Long {
        if (!root.exists()) return 0L
        if (root.isFile) return root.length().coerceAtLeast(0L)
        return root.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length().coerceAtLeast(0L) }
    }
}
