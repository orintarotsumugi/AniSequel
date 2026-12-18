package com.anisequel.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.anisequel.domain.ui.RefreshGifSelection
import com.anisequel.domain.usecase.MediaAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale

object CustomRefreshGifStore {

    const val ASSET_DIRECTORY = "pull_refresh_gifs"
    const val MAX_DIMENSION = 2048

    private const val DIRECTORY_NAME = "refresh_gifs"
    private const val IMPORTED_FILE_NAME = "custom_refresh.gif"
    private const val TEMP_FILE_NAME = "custom_refresh.gif.tmp"
    private const val PREFS_NAME = "anisequel_refresh_gif"
    private const val KEY_IMPORTED_NAME = "imported_name"
    private const val COPY_BUFFER_SIZE = 64 * 1024

    fun directory(context: Context): File =
        File(context.filesDir, DIRECTORY_NAME).apply { if (!exists()) runCatching { mkdirs() } }

    fun importedFile(context: Context): File = File(directory(context), IMPORTED_FILE_NAME)

    fun hasImported(context: Context): Boolean =
        runCatching { importedFile(context).length() > 0L }.getOrDefault(false)

    fun importedName(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_IMPORTED_NAME, null)
            ?.takeIf { it.isNotBlank() }

    private fun saveImportedName(context: Context, name: String?) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
        if (name != null) prefs.putString(KEY_IMPORTED_NAME, name) else prefs.remove(KEY_IMPORTED_NAME)
        prefs.apply()
    }

    fun deleteImported(context: Context): Boolean {
        val deleted = runCatching { importedFile(context).delete() }.getOrDefault(false)
        runCatching { File(directory(context), TEMP_FILE_NAME).delete() }
        runCatching {
            directory(context).listFiles()
                ?.filter { it.name.startsWith("custom_refresh_") && it.name.endsWith(".part") }
                ?.forEach { it.delete() }
        }
        if (deleted || !hasImported(context)) saveImportedName(context, null)
        return deleted
    }

    fun bundledNames(context: Context): List<String> {
        val root = runCatching { context.assets.list("")?.toList() }.getOrNull().orEmpty()
        val nested = runCatching { context.assets.list(ASSET_DIRECTORY)?.toList() }
            .getOrNull().orEmpty()
        return (root + nested)
            .filter { it.endsWith(".gif", ignoreCase = true) }
            .distinct()
            // Locale.ROOT, for the same reason every token fold in the app
            // pins it: the default-locale lowercase is the Turkish-"I" bug
            // this codebase has already shipped and fixed elsewhere.
            .sortedBy { it.lowercase(Locale.ROOT) }
    }

    suspend fun resolveFile(context: Context, selection: RefreshGifSelection): File? =
        withContext(Dispatchers.IO) {
            try {
                when (selection) {
                    RefreshGifSelection.Imported ->
                        importedFile(context).takeIf { it.length() > 0L }
                    is RefreshGifSelection.Asset -> copyAssetToCache(context, selection.name)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                null
            } catch (failure: Exception) {
                null
            }
        }

    private fun copyAssetToCache(context: Context, name: String): File? {
        val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val cacheDirectory = File(context.cacheDir, DIRECTORY_NAME)
            .apply { if (!exists()) mkdirs() }
        val target = File(cacheDirectory, "${name.hashCode()}_$safeName")
        // Always re-copy, via a .part sibling renamed into place. The early
        // "already cached" return this replaced served stale bytes forever
        // after an app update replaced the bundled asset under the same
        // name (cacheDir survives updates), and writing the target directly
        // let a second reader decode a half-written file. Each resolver gets a
        // private sibling: two indicators can request the same bundled GIF at
        // once, and sharing one `.part` made one reader rename the other
        // reader's bytes out from under it.
        val part = File.createTempFile("refresh_gif_", ".part", cacheDirectory)
        val candidates = listOf("$ASSET_DIRECTORY/$name", name)
        for (candidate in candidates) {
            val copied = runCatching {
                context.assets.open(candidate).use { input ->
                    FileOutputStream(part).use { output -> input.copyTo(output) }
                }
                part.length() > 0L && runCatching {
                    try {
                        Files.move(
                            part.toPath(), target.toPath(),
                            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                        )
                    } catch (unsupported: AtomicMoveNotSupportedException) {
                        Files.move(
                            part.toPath(), target.toPath(),
                            StandardCopyOption.REPLACE_EXISTING
                        )
                    }
                    true
                }.getOrDefault(false)
            }.getOrDefault(false)
            if (copied) return target
            runCatching { part.delete() }
        }
        return null
    }

    suspend fun importGif(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            // Unique per import: two import calls sharing one fixed name could
            // move each other's bytes into place or delete each other's file.
            val temp = File.createTempFile("custom_refresh_", ".part", directory(context))
            try {
                copyCapped(context, uri, temp)
                verifyGif(temp)
                val displayName = displayName(context, uri) ?: "My GIF"
                moveIntoPlace(temp, importedFile(context))
                saveImportedName(context, displayName)
                Result.success(displayName)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                runCatching { temp.delete() }
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                runCatching { temp.delete() }
                Result.failure(IllegalStateException("That GIF couldn't be read — nothing was changed.", failure))
            } catch (failure: Exception) {
                runCatching { temp.delete() }
                Result.failure(failure)
            }
        }

    private fun copyCapped(context: Context, uri: Uri, target: File) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("That file couldn't be opened.")
        input.use { source ->
            FileOutputStream(target).use { output ->
                val buffer = ByteArray(COPY_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    val read = source.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MediaAttachment.MAX_GIF_BYTES) {
                        throw IllegalStateException(
                            "That GIF is over the " +
                                "${MediaAttachment.MAX_GIF_BYTES / (1024 * 1024)} MB limit for an animated GIF."
                        )
                    }
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
        if (target.length() <= 0L) throw IllegalStateException("That file was empty.")
    }

    /**
     * The six-byte GIF signature, split out so the refusal for a renamed PNG
     * or text file is testable without an Android bitmap round-trip.
     */
    internal fun hasGifHeader(header: ByteArray): Boolean {
        if (header.size < 6) return false
        val magic = String(header, 0, 6, Charsets.US_ASCII)
        return magic == "GIF87a" || magic == "GIF89a"
    }

    private fun verifyGif(file: File) {
        val header = ByteArray(6)
        FileInputStream(file).use { input ->
            // A single read() may legally return fewer bytes than asked
            // for; loop until the header is full or the file runs out.
            var offset = 0
            while (offset < header.size) {
                val read = input.read(header, offset, header.size - offset)
                if (read < 0) break
                offset += read
            }
            if (offset < 6) throw IllegalStateException("That file isn't a GIF.")
        }
        if (!hasGifHeader(header)) {
            throw IllegalStateException("That file isn't a GIF.")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("That GIF couldn't be read.")
        }
        if (maxOf(bounds.outWidth, bounds.outHeight) > MAX_DIMENSION) {
            throw IllegalStateException(
                "That GIF is ${bounds.outWidth}×${bounds.outHeight} — over " +
                    "${MAX_DIMENSION}px on a side. A smaller copy will fit the pill better anyway."
            )
        }
    }

    private fun moveIntoPlace(temp: File, target: File) {
        try {
            Files.move(
                temp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
            )
        } catch (unsupported: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun displayName(context: Context, uri: Uri): String? = runCatching {
        val projection = arrayOf<String?>(OpenableColumns.DISPLAY_NAME)
        val cursor = context.contentResolver.query(uri, projection, null, null, null)
            ?: return@runCatching null
        cursor.use {
            val column = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && it.moveToFirst()) {
                it.getString(column)?.takeIf { name -> name.isNotBlank() }
            } else {
                null
            }
        }
    }.getOrNull()
}
