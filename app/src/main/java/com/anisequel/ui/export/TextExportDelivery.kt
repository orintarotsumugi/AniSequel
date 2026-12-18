package com.anisequel.ui.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Where an exported text document (the tier board's SVG) goes: the share
 * chooser, or `Download/AniSequel`.
 *
 * The text counterpart of [shareExportImage]/[saveExportImage], with the same
 * two contracts: a shared file lives in the one `exports/` cache directory the
 * `FileProvider` publishes, and a saved file is committed to MediaStore only
 * once its bytes are complete, with the pending row taken back on every failure
 * path - the zero-byte pending row the image saver documents is just as
 * possible here.
 */

/**
 * Writes [text] into the cache and hands its URI to whatever can share [mimeType].
 *
 */
internal suspend fun shareExportText(
    context: Context,
    text: String,
    baseName: String,
    mimeType: String,
    extension: String,
    chooserTitle: String = "Share file"
): Boolean {
    val file = withContext(Dispatchers.IO) { writeExportTextFile(context, text, baseName, extension) }
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    withContext(Dispatchers.Main) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, baseName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }
    return true
}

/**
 * Writes [text] to `Download/AniSequel` through MediaStore.
 *
 * Downloads rather than Pictures: an SVG is a document, not a photograph, and
 * several gallery providers refuse or hide non-raster rows inserted into the
 * images collection. A reader who saved an SVG is looking for a file, and
 * Download is where files are looked for.
 */
internal suspend fun saveExportText(
    context: Context,
    text: String,
    baseName: String,
    mimeType: String,
    extension: String
): Boolean = withContext(Dispatchers.IO) {
    try {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "${safeExportName(baseName)}-$now.$extension")
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                "Download/AniSequel"
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri: Uri = resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            values
        ) ?: return@withContext false

        var committed = false
        try {
            val written = resolver.openOutputStream(uri)?.use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
                true
            } ?: false
            if (written) {
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                committed = resolver.update(uri, values, null, null) > 0
            }
        } finally {
            if (!committed) {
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

private fun writeExportTextFile(
    context: Context,
    text: String,
    baseName: String,
    extension: String
): File {
    val directory = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(
        directory,
        "${safeExportName(baseName)}-${System.currentTimeMillis()}.$extension"
    )
    file.writeText(text, Charsets.UTF_8)
    // Text exports share the exports directory with rendered images and used to
    // accumulate without bound - every share of the tier board SVG left another
    // copy in cacheDir. Same newest-two rule as the image path.
    pruneOldExports(directory, keep = file)
    return file
}
