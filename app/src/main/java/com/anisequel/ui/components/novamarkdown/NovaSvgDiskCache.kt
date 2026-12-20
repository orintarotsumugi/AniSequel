package com.anisequel.ui.components.novamarkdown

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The markup cache for sanitised SVG cards, on disk.
 *
 * ## Why a disk cache on top of [NovaByteCache]
 *
 * The in-memory markup and raster caches make scrolling cheap, but they die with
 * the process. Reopening the app - or coming back after Android reclaimed the
 * bitmap cache - refetched every banner and spun up Chromium for every static
 * card all over again. Keeping the sanitised documents under `noBackupFilesDir` lets
 * the next launch draw from the same cache the previous one filled, while the
 * 12-hour freshness window stops live stat cards from showing yesterday's numbers.
 *
 * It is deliberately small and self-pruning: a cache that silently grows past its
 * budget is the bug that comes back as low-storage warnings, not as a wrong
 * picture. Writes go through a temporary file and are moved into place so a
 * process death cannot leave a half-written document that decodes as corrupt.
 */
internal const val NOVA_SVG_DISK_CACHE_DIRECTORY = "nova_svg_cache"
internal const val NOVA_SVG_DISK_CACHE_MAX_BYTES = 16L * 1024 * 1024
internal const val NOVA_SVG_DISK_CACHE_TTL_MS = 12L * 60 * 60 * 1000

internal class NovaSvgDiskCache(
    private val directory: File,
    private val maxBytes: Long = NOVA_SVG_DISK_CACHE_MAX_BYTES,
    private val ttlMillis: Long = NOVA_SVG_DISK_CACHE_TTL_MS,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    /**
     * Reads [url], or null when missing, expired, or unreadable.
     *
     * The stored document is validated through [decodeNovaSvgAsset] again: the
     * file is private to the app, but a truncated write or an older cache format
     * must behave as a miss rather than hand an unsanitised string to a WebView.
     */
    @Synchronized
    fun get(url: String): NovaSvgAsset? {
        val file = fileFor(url)
        if (!file.isFile) return null
        val stored = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        if (stored == null) {
            discard(file)
            return null
        }
        val first = stored.indexOf('\n')
        val second = if (first < 0) -1 else stored.indexOf('\n', first + 1)
        if (!stored.startsWith(HEADER + "\n") || first < 0 || second < 0) {
            discard(file)
            return null
        }
        val fetchedAt = stored.substring(first + 1, second).toLongOrNull()
        val currentTime = now()
        // A timestamp in the future is as untrustworthy as a very old one: a
        // clock change or restored backup used to leave `now - fetchedAt`
        // negative, so the entry never expired and a live stat card stayed
        // frozen on its old numbers for as long as the skew lasted.
        if (fetchedAt == null || fetchedAt <= 0L ||
            fetchedAt > currentTime || currentTime - fetchedAt > ttlMillis
        ) {
            discard(file)
            return null
        }
        val markup = stored.substring(second + 1)
        val asset = decodeNovaSvgAsset(markup.toByteArray(Charsets.UTF_8), "image/svg+xml")
        if (asset == null) {
            discard(file)
            return null
        }
        // The stored timestamp owns freshness; the file mtime only orders
        // eviction, so touching an access must not extend the TTL forever.
        runCatching { file.setLastModified(currentTime) }
        return asset
    }

    /** Writes [asset] for [url], replacing any previous entry and pruning the budget. */
    @Synchronized
    fun put(url: String, asset: NovaSvgAsset) {
        val target = fileFor(url)
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) return
        val payload = buildString {
            append(HEADER).append('\n')
            append(now()).append('\n')
            append(asset.markup)
        }
        // Anything older than the write we are about to make is a leftover from
        // a previous interrupted process. Reap it while we are already touching
        // the directory; the age threshold keeps sibling concurrent writers safe.
        val staleBefore = now() - ttlMillis
        tempFiles().forEach { stale ->
            if (stale.name != target.name && stale.lastModified() in 1 until staleBefore) {
                discard(stale)
            }
        }
        val temp = File(directory, "${target.name}.${System.nanoTime()}$TEMP_SUFFIX")
        try {
            temp.writeText(payload, Charsets.UTF_8)
            moveIntoPlace(temp, target)
            runCatching { target.setLastModified(now()) }
            pruneLocked(keep = target)
        } catch (_: Exception) {
            runCatching { temp.delete() }
        }
    }

    /** Bytes currently used by cache entries, for tests and diagnostics. */
    @Synchronized
    fun totalBytes(): Long =
        cacheFiles().sumOf { it.length() }

    /** Removes every entry. Used by tests and by a future "clear downloaded cards" action. */
    @Synchronized
    fun clear() {
        cacheFiles().forEach { discard(it) }
        // A write interrupted by a process death leaves a `.tmp` sibling behind.
        // `clear()` and `pruneLocked` only ever looked at `.svgc` files, so those
        // partial documents accumulated in private storage forever.
        tempFiles().forEach { discard(it) }
    }

    private fun cacheFiles(): List<File> =
        directory.listFiles()
            ?.filter { file -> file.isFile && file.name.endsWith(SUFFIX) }
            .orEmpty()

    private fun tempFiles(): List<File> =
        directory.listFiles()
            ?.filter { file -> file.isFile && file.name.endsWith(TEMP_SUFFIX) }
            .orEmpty()

    private fun pruneLocked(keep: File?) {
        val files = cacheFiles()
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total <= maxBytes) return
            // Never evict the entry that was just paid for. A single entry is
            // capped by MAX_SVG_BYTES well under the cache budget anyway.
            if (file == keep) return@forEach
            val length = file.length()
            if (discard(file)) total -= length
        }
    }

    private fun discard(file: File): Boolean =
        runCatching { file.delete() }.getOrDefault(false)

    private fun moveIntoPlace(temp: File, target: File) {
        runCatching {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        }.recoverCatching {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
        }.onFailure {
            runCatching { temp.delete() }
        }.getOrThrow()
    }

    private fun fileFor(url: String): File = File(directory, "${sha256(url)}$SUFFIX")

    private companion object {
        const val HEADER = "NOVA_SVG_V1"
        const val SUFFIX = ".svgc"
        const val TEMP_SUFFIX = ".tmp"
        const val HEX = "0123456789abcdef"

        fun sha256(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
            val builder = StringBuilder(digest.size * 2)
            for (byte in digest) {
                val number = byte.toInt() and 0xff
                builder.append(HEX[number ushr 4])
                builder.append(HEX[number and 0x0f])
            }
            return builder.toString()
        }
    }
}
