package com.anisequel.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import com.anisequel.R
import com.anisequel.domain.usecase.MediaAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

enum class LogoShape {
    CIRCLE,
    SQUARE
}

class GifLogoNotSupportedException : IllegalStateException("gif")

object CustomLogoStore {

    private const val OUTPUT_SIZE = 512
    private const val MAX_DECODE_DIMENSION = 2048
    private const val MAX_PICK_BYTES = 32L * 1024 * 1024
    private const val PREFS_NAME = "anisequel_custom_logo"
    private const val KEY_SHAPE = "shape"
    private const val FILE_NAME = "custom_logo.png"
    private const val TEMP_NAME = "custom_logo.png.tmp"

    fun directory(context: Context): File =
        File(context.filesDir, "logo").apply { if (!exists()) runCatching { mkdirs() } }

    fun customFile(context: Context): File = File(directory(context), FILE_NAME)

    fun hasCustomLogo(context: Context): Boolean =
        runCatching { customFile(context).length() > 0L }.getOrDefault(false)

    fun shape(context: Context): LogoShape {
        val saved = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SHAPE, null)
        return runCatching { LogoShape.valueOf(saved ?: "") }.getOrDefault(LogoShape.CIRCLE)
    }

    private fun saveShape(context: Context, shape: LogoShape) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_SHAPE, shape.name).apply()
    }

    fun reset(context: Context) {
        runCatching { customFile(context).delete() }
        runCatching { File(directory(context), TEMP_NAME).delete() }
        runCatching {
            directory(context).listFiles()
                ?.filter { it.name.startsWith("custom_logo_") && it.name.endsWith(".tmp") }
                ?.forEach { it.delete() }
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_SHAPE).apply()
    }

    suspend fun decodePicked(context: Context, uri: Uri): Result<Bitmap> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(decodePickedBlocking(context, uri))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: OutOfMemoryError) {
                Result.failure(IllegalStateException("image too large", failure))
            } catch (failure: Exception) {
                Result.failure(failure)
            }
        }

    private fun decodePickedBlocking(context: Context, uri: Uri): Bitmap {
        val resolver = context.contentResolver
        val declaredType = runCatching { resolver.getType(uri) }.getOrNull()?.lowercase()
        if (declaredType == "image/gif") throw GifLogoNotSupportedException()

        val bytes = readCapped(context, uri)
        if (bytes.isEmpty()) throw IllegalStateException("empty image")
        if (MediaAttachment.sniffMimeType(bytes) == "image/gif") {
            throw GifLogoNotSupportedException()
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("unreadable image")
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_DECODE_DIMENSION)
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw IllegalStateException("unreadable image")

        return applyExifOrientation(decoded, bytes)
    }

    private fun readCapped(context: Context, uri: Uri): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("unreadable image")
        input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_PICK_BYTES) throw IllegalStateException("image too large")
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun sampleSizeFor(width: Int, height: Int, maxDimension: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= maxDimension || height / (sample * 2) >= maxDimension) {
            sample *= 2
        }
        if (width / sample > maxDimension || height / sample > maxDimension) {
            while (width / sample > maxDimension || height / sample > maxDimension) {
                sample *= 2
            }
        }
        return sample
    }

    private fun applyExifOrientation(source: Bitmap, bytes: ByteArray): Bitmap {
        val degrees = runCatching {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (degrees == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    suspend fun save(
        context: Context,
        source: Bitmap,
        effectiveScale: Float,
        tx: Float,
        ty: Float,
        containerPx: Float,
        shape: LogoShape
    ): Result<Unit> = withContext(Dispatchers.IO) {
        // Unique per save: a fixed temp name meant two quick saves raced over
        // one file and the loser could delete the winner's temp before it moved.
        val temp = File.createTempFile("custom_logo_", ".tmp", directory(context))
        var rendered: Bitmap? = null
        try {
            val bitmap = render(source, effectiveScale, tx, ty, containerPx, shape)
            rendered = bitmap
            FileOutputStream(temp).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw IllegalStateException("write failed")
                }
                out.flush()
            }
            val target = customFile(context)
            try {
                Files.move(
                    temp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                )
            } catch (unsupported: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            saveShape(context, shape)
            Result.success(Unit)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Result.failure(failure)
        } catch (failure: OutOfMemoryError) {
            Result.failure(IllegalStateException("image too large", failure))
        } finally {
            // The move consumes the temp; anything left behind (a cancellation or
            // a failed compress) must not sit in the logo folder until reset.
            runCatching { temp.delete() }
            rendered?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun render(
        source: Bitmap,
        effectiveScale: Float,
        tx: Float,
        ty: Float,
        containerPx: Float,
        shape: LogoShape
    ): Bitmap {
        val factor = OUTPUT_SIZE.toFloat() / containerPx
        val output = Bitmap.createBitmap(OUTPUT_SIZE, OUTPUT_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        if (shape == LogoShape.CIRCLE) {
            val clip = Path().apply {
                addOval(RectF(0f, 0f, OUTPUT_SIZE.toFloat(), OUTPUT_SIZE.toFloat()), Path.Direction.CW)
            }
            canvas.clipPath(clip)
        }
        val matrix = Matrix().apply {
            setScale(effectiveScale * factor, effectiveScale * factor)
            postTranslate(tx * factor, ty * factor)
        }
        canvas.drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        return output
    }

    suspend fun loadCustomBitmap(context: Context): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val file = customFile(context)
            if (file.length() <= 0L) {
                null
            } else {
                BitmapFactory.decodeFile(file.absolutePath)
            }
        } catch (failure: OutOfMemoryError) {
            null
        } catch (failure: Exception) {
            null
        }
    }

    fun defaultLogoBitmap(context: Context): Bitmap? {
        return try {
            val foreground = BitmapFactory.decodeResource(
                context.resources, R.drawable.ic_launcher_foreground
            ) ?: return null
            val output = Bitmap.createBitmap(OUTPUT_SIZE, OUTPUT_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawColor(Color.BLACK)
            val scale = OUTPUT_SIZE.toFloat() / foreground.width.toFloat()
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(0f, (OUTPUT_SIZE - foreground.height * scale) / 2f)
            }
            canvas.drawBitmap(foreground, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            foreground.recycle()
            output
        } catch (failure: OutOfMemoryError) {
            null
        } catch (failure: Exception) {
            null
        }
    }

    suspend fun currentLogoBitmap(context: Context): Bitmap? =
        loadCustomBitmap(context) ?: withContext(Dispatchers.IO) { defaultLogoBitmap(context) }
}
