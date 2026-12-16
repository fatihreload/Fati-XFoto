package com.fatih.photoeditor.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.fatih.photoeditor.domain.export.MemoryPlanner
import com.fatih.photoeditor.domain.layers.LayerImage
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.engine.GeometryRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max

sealed interface LayerImportResult {
    data class Imported(val source: LayerSource.Image) : LayerImportResult

    /** The file could not be opened or read. */
    data object Unreadable : LayerImportResult

    /** Readable, but not a picture the phone can decode. */
    data object Unsupported : LayerImportResult

    data object OutOfMemory : LayerImportResult
}

/**
 * The pictures used as layers. A picked picture is copied into app-private storage (made upright, at
 * most [MAX_EDGE] pixels on its long side) and addressed by a random key, so an edit keeps working
 * when the original file is moved or its permission ends, and never reads or changes the original again.
 *
 * Files are not deleted while an edit might still undo back to them: [collectGarbage] runs only when the
 * app starts, and keeps everything that a saved edit still uses.
 */
class LayerAssetStore(private val context: Context) {

    private val directory = File(context.filesDir, "layer_assets")

    /** The stored file for [assetId], or null when the key is not one of ours or the file is gone. */
    fun file(assetId: String): File? {
        if (!LayerSource.Image.ASSET_ID.matches(assetId)) return null
        return EXTENSIONS.map { File(directory, "$assetId.$it") }.firstOrNull { it.isFile }
    }

    fun exists(assetId: String): Boolean = file(assetId) != null

    /** Stores an AI-generated bitmap as an app-private, undo-safe layer asset. */
    suspend fun importBitmap(bitmap: Bitmap): LayerImportResult = withContext(Dispatchers.IO) {
        try {
            val scale = minOf(1f, MAX_EDGE.toFloat() / max(bitmap.width, bitmap.height))
            val stored = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
            directory.mkdirs()
            if (!directory.isDirectory) throw IOException("Cannot create layer storage")
            val id = UUID.randomUUID().toString().replace("-", "").take(ID_LENGTH)
            val target = File(directory, "$id.png")
            val temporary = File(directory, "$id.tmp")
            try {
                temporary.outputStream().use { out -> if (!stored.compress(Bitmap.CompressFormat.PNG, 100, out)) throw IOException("Could not store AI result") }
                if (!temporary.renameTo(target)) throw IOException("Could not store AI result")
            } catch (error: Exception) { temporary.delete(); target.delete(); throw error }
            val storedWidth = stored.width
            val storedHeight = stored.height
            if (stored !== bitmap) stored.recycle()
            LayerImportResult.Imported(LayerSource.Image(id, storedWidth, storedHeight))
        } catch (_: OutOfMemoryError) { LayerImportResult.OutOfMemory }
        catch (_: IOException) { LayerImportResult.Unreadable }
        catch (_: RuntimeException) { LayerImportResult.Unsupported }
    }

    suspend fun import(uri: Uri): LayerImportResult = withContext(Dispatchers.IO) {
        try {
            importBlocking(uri)
        } catch (_: OutOfMemoryError) {
            LayerImportResult.OutOfMemory
        } catch (_: IOException) {
            LayerImportResult.Unreadable
        } catch (_: SecurityException) {
            LayerImportResult.Unreadable
        } catch (_: RuntimeException) {
            // Damaged files can make platform decoders throw almost anything.
            LayerImportResult.Unsupported
        }
    }

    private fun importBlocking(uri: Uri): LayerImportResult {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return LayerImportResult.Unsupported
        // HEIF decoders already apply the file's rotation; applying EXIF would double it.
        val orientation = if (bounds.outMimeType in HEIF_TYPES) Orientation.Identity else readOrientation(uri)

        val options = decodeOptions(MemoryPlanner.previewSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE))
        val sampledEdge = max(bounds.outWidth, bounds.outHeight) / options.inSampleSize
        if (sampledEdge > MAX_EDGE) {
            options.inScaled = true
            options.inDensity = sampledEdge
            options.inTargetDensity = MAX_EDGE
        }
        val decoded = open(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: return LayerImportResult.Unsupported
        decoded.density = Bitmap.DENSITY_NONE
        val upright = if (orientation.isIdentity) {
            decoded
        } else {
            GeometryRenderer.render(decoded, EditState(orientation)).also { decoded.recycle() }
        }

        directory.mkdirs()
        if (!directory.isDirectory) throw IOException("Cannot create ${directory.path}")
        val id = UUID.randomUUID().toString().replace("-", "").take(ID_LENGTH)
        val png = upright.hasAlpha()
        val target = File(directory, "$id.${if (png) "png" else "jpg"}")
        val temporary = File(directory, "$id.tmp")
        var done = false
        try {
            temporary.outputStream().use { out ->
                val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                if (!upright.compress(format, if (png) 100 else JPEG_QUALITY, out)) {
                    throw IOException("Could not store the picture")
                }
            }
            if (!temporary.renameTo(target)) throw IOException("Could not store the picture")
            done = true
        } finally {
            if (!done) {
                temporary.delete()
                target.delete()
            }
        }
        val source = LayerSource.Image(id, upright.width, upright.height)
        upright.recycle()
        return LayerImportResult.Imported(source)
    }

    /**
     * The picture with at most [maxEdge] pixels on its long side (never larger than what is stored), or
     * null when it is missing or cannot be read.
     */
    fun decodeImage(assetId: String, maxEdge: Int): LayerImage? {
        val bitmap = decodeBitmap(assetId, maxEdge) ?: return null
        return try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            LayerImage(bitmap.width, bitmap.height, pixels)
        } catch (_: RuntimeException) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    /** A small picture for the layer list: at most [maxEdge] pixels on its long side, or null. */
    fun decodeThumbnail(assetId: String, maxEdge: Int): Bitmap? = decodeBitmap(assetId, maxEdge)

    private fun decodeBitmap(assetId: String, maxEdge: Int): Bitmap? {
        val file = file(assetId) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            file.inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val edge = max(16, maxEdge)
            val options = decodeOptions(MemoryPlanner.previewSampleSize(bounds.outWidth, bounds.outHeight, edge))
            val sampledEdge = max(bounds.outWidth, bounds.outHeight) / options.inSampleSize
            if (sampledEdge > edge) {
                options.inScaled = true
                options.inDensity = sampledEdge
                options.inTargetDensity = edge
            }
            file.inputStream().use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: IOException) {
            null
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    /**
     * Deletes every stored picture that is not in [keep] and is older than [GRACE_MILLIS], so a picture
     * that was just added, but whose edit is not saved yet, is safe. Call it once when the app starts.
     */
    fun collectGarbage(keep: Set<String>, now: Long = System.currentTimeMillis()) {
        val files = directory.listFiles() ?: return
        for (file in files) {
            val id = file.name.substringBeforeLast('.')
            if (id in keep) continue
            if (now - file.lastModified() < GRACE_MILLIS) continue
            file.delete()
        }
    }

    private fun readOrientation(uri: Uri): Orientation = try {
        open(uri).use {
            Orientation.fromExif(
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL),
            )
        }
    } catch (_: IOException) {
        Orientation.Identity
    }

    private fun open(uri: Uri) =
        context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")

    private fun decodeOptions(sample: Int) = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    }

    companion object {
        /** The longest side a stored layer picture keeps. */
        const val MAX_EDGE = 2560
        private const val JPEG_QUALITY = 92
        private const val ID_LENGTH = 20
        private const val GRACE_MILLIS = 10L * 60 * 1000
        private val EXTENSIONS = listOf("jpg", "png")
        private val HEIF_TYPES = setOf("image/heif", "image/heic")
    }
}
