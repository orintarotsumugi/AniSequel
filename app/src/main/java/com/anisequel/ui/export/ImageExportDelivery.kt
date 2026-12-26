package com.anisequel.ui.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Where an exported image goes: the share chooser, or `Pictures/AniSequel`.
 *
 * Shared by the tier board and the poster exporter because the last step is the
 * same question with the same two failure modes. Rendering can fail because a
 * poster 404s or the bitmap does not fit the heap; delivery fails because the
 * device has no app that accepts `image/png`, or because MediaStore refused the
 * insert. A second copy for posters would be a second place for the
 * `cacheDir/exports` path and the FileProvider's published path to drift apart.
 */

/**
 * Writes a PNG into the cache and hands its URI to whatever can share images.
 *
 * The cache, not the files directory: this file exists for one chooser round
 * trip and the system may evict it afterwards. Only the `exports/` directory is
 * published by the app's `FileProvider`, so a file written anywhere else here
 * would fail `getUriForFile` at the last step - the same two-strings-must-agree
 * trap the updater's paths file documents.
 */
internal suspend fun shareExportImage(
    context: Context,
    bitmap: Bitmap,
    baseName: String,
    chooserTitle: String = "Share image",
    text: String? = null
): Boolean {
    val file = withContext(Dispatchers.IO) { writeExportImageFile(context, bitmap, baseName) }
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    withContext(Dispatchers.Main) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, baseName)
            text?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_TEXT, it) }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }
    return true
}

/** Writes a PNG to `Pictures/AniSequel` through MediaStore. */
internal suspend fun saveExportImage(
    context: Context,
    bitmap: Bitmap,
    baseName: String
): Boolean = withContext(Dispatchers.IO) {
    try {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${safeExportName(baseName)}-$now.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/AniSequel"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri: Uri = resolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: return@withContext false

        // The row is inserted pending and only becomes visible once the bytes are
        // complete. Everything between the insert and that commit has to be able to
        // take the row back: a write that throws, an encoder that returns false, a
        // commit the provider refuses, or the coroutine being cancelled because the
        // reader left the screen. Only the false-return case did that at first, so a
        // failure could leave a zero-byte, permanently pending image in the gallery
        // database - invisible to the reader, and exactly the kind of row the
        // provider never cleans up on its own.
        var committed = false
        try {
            val written = resolver.openOutputStream(uri)?.use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            } ?: false
            if (written) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                // A refused update leaves the row pending; that is a failed save
                // whatever the write did, so it is reported as one.
                committed = resolver.update(uri, values, null, null) > 0
            }
        } finally {
            if (!committed) {
                // `delete` on a cancelled coroutine must run on a context that is
                // not itself cancelled: the row is the thing being cleaned up, and
                // the work is one content-provider call.
                withContext(NonCancellable) {
                    runCatching { resolver.delete(uri, null, null) }
                }
            }
        }
        committed
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        false
    }
}

private fun writeExportImageFile(context: Context, bitmap: Bitmap, baseName: String): File {
    val directory = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(
        directory,
        "${safeExportName(baseName)}-${System.currentTimeMillis()}.png"
    )
    file.outputStream().use { output ->
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
            throw IOException("PNG encoding failed")
        }
    }
    pruneOldExports(directory, keep = file)
    return file
}

/**
 * Deletes all but the newest few exports, keeping [keep].
 *
 * The cache is not a promise to clean up after the app: Android evicts it under
 * storage pressure, but a phone with room keeps everything written to it, and a
 * 4K board is tens of megabytes. Sharing the same list five times used to leave
 * five full-size PNGs in the cache for no reason, and they are duplicates of a
 * file the person already sent.
 *
 * Two older files are kept rather than none because the share chooser may still
 * be reading the file it was handed when the next export is written - deleting
 * the one being read turns a second share into a broken first one.
 */
internal fun pruneOldExports(directory: File, keep: File) {
    val exports = directory.listFiles()
        ?.filter { it.isFile }
        ?: return
    exports.asSequence()
        .filter { it != keep }
        .sortedByDescending { it.lastModified() }
        .drop(2)
        .forEach { it.delete() }
}

/**
 * A file name that survives every filesystem without becoming a different name.
 *
 * The base name is user text: it can contain `/`, a colon, or a leading dot, and
 * a `File` built from it would write outside the cache or vanish as a hidden
 * file. Everything outside the conservative set becomes a dash, and the result
 * is bounded so the MediaStore display name stays usable.
 */
internal fun safeExportName(baseName: String): String =
    baseName.trim()
        .replace(Regex("[^A-Za-z0-9._-]+"), "-")
        .trim('-', '.')
        .take(60)
        .ifBlank { "anisequel-poster" }
