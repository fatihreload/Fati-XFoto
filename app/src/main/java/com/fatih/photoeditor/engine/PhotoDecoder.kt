package com.fatih.photoeditor.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ColorSpace
import android.graphics.Rect
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.fatih.photoeditor.domain.collage.CollageMath
import com.fatih.photoeditor.domain.export.MemoryPlanner
import com.fatih.photoeditor.domain.geometry.PixelRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Orientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import kotlin.math.max

/**
 * Facts about the source file. [rawWidth]/[rawHeight] are the stored pixels;
 * [width]/[height] are the picture as it should be seen.
 */
data class SourceInfo(
    val rawWidth: Int,
    val rawHeight: Int,
    val exifOrientation: Orientation,
    val displayName: String,
) {
    val width: Int get() = if (exifOrientation.swapsAxes) rawHeight else rawWidth
    val height: Int get() = if (exifOrientation.swapsAxes) rawWidth else rawHeight
}

class LoadedPhoto(val preview: Bitmap, val info: SourceInfo)

class UnsupportedImageException : IOException("Unsupported or damaged image")

/** The only place that reads source files. It never writes to them. */
class PhotoDecoder(private val context: Context, private val memory: DeviceMemory) {

    /** Decodes one upright, screen-sized bitmap that all on-screen editing reuses. */
    suspend fun loadPreview(uri: Uri): LoadedPhoto = withContext(Dispatchers.IO) {
        val info = readInfo(uri)
        val maxEdge = memory.previewMaxEdge()
        val options = decodeOptions(
            MemoryPlanner.previewSampleSize(info.rawWidth, info.rawHeight, maxEdge),
        )
        // Let the decoder do the last bit of downscaling, avoiding a second bitmap.
        val sampledEdge = max(info.rawWidth, info.rawHeight) / options.inSampleSize
        if (sampledEdge > maxEdge) {
            options.inScaled = true
            options.inDensity = sampledEdge
            options.inTargetDensity = maxEdge
        }
        val decoded = withStream(uri) { BitmapFactory.decodeStream(it, null, options) }
            ?: throw UnsupportedImageException()
        decoded.density = Bitmap.DENSITY_NONE

        val upright = if (info.exifOrientation.isIdentity) {
            decoded
        } else {
            GeometryRenderer.render(decoded, EditState(info.exifOrientation))
                .also { decoded.recycle() }
        }
        LoadedPhoto(upright, info)
    }

    /** The facts about a file without decoding its pixels. */
    fun sourceInfo(uri: Uri): SourceInfo = readInfo(uri)

    /**
     * The picture as it should be seen (EXIF turn applied) with a longer side of about [neededLongSide] pixels:
     * never less unless the file itself is smaller. With [exact] the decoder scales it to that size, otherwise
     * it only reduces by a power of two, so the result can be up to twice as long (and decodes faster). Used by
     * the collage, which keeps many pictures at once and must not hold more pixels than it draws.
     */
    fun decodeUpright(uri: Uri, info: SourceInfo, neededLongSide: Int, exact: Boolean): Bitmap {
        val longSide = max(info.rawWidth, info.rawHeight)
        val needed = neededLongSide.coerceAtLeast(1)
        val options = decodeOptions(CollageMath.sampleSize(longSide, needed))
        val sampledEdge = longSide / options.inSampleSize
        if (exact && sampledEdge > needed) {
            options.inScaled = true
            options.inDensity = sampledEdge
            options.inTargetDensity = needed
        }
        val decoded = withStream(uri) { BitmapFactory.decodeStream(it, null, options) }
            ?: throw UnsupportedImageException()
        decoded.density = Bitmap.DENSITY_NONE
        return if (info.exifOrientation.isIdentity) {
            decoded
        } else {
            GeometryRenderer.render(decoded, EditState(info.exifOrientation)).also { decoded.recycle() }
        }
    }

    /**
     * Whole stored image at 1/[sample] resolution, without EXIF rotation. With [mutable] the pixels can be
     * painted on straight away, which saves a copy of the picture.
     */
    fun decodeFull(uri: Uri, sample: Int, mutable: Boolean = false): Bitmap =
        withStream(uri) { BitmapFactory.decodeStream(it, null, decodeOptions(sample, mutable)) }
            ?: throw UnsupportedImageException()

    /**
     * Only the requested part of the stored image, or null when this file cannot be
     * read region by region (the caller then decodes the whole image).
     */
    fun decodeRegion(uri: Uri, info: SourceInfo, region: PixelRect, sample: Int): Bitmap? =
        try {
            withStream(uri) { stream ->
                @Suppress("DEPRECATION")
                val decoder = BitmapRegionDecoder.newInstance(stream, false)
                if (decoder == null) {
                    null
                } else {
                    try {
                        if (decoder.width != info.rawWidth || decoder.height != info.rawHeight) {
                            null
                        } else {
                            decoder.decodeRegion(
                                Rect(region.left, region.top, region.right, region.bottom),
                                decodeOptions(sample),
                            )
                        }
                    } finally {
                        decoder.recycle()
                    }
                }
            }
        } catch (_: IOException) {
            null
        }

    private fun readInfo(uri: Uri): SourceInfo {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        withStream(uri) { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw UnsupportedImageException()
        // HEIF decoders already apply the file's rotation; applying EXIF would double it.
        val orientation = if (bounds.outMimeType in HEIF_TYPES) {
            Orientation.Identity
        } else {
            readExifOrientation(uri)
        }
        return SourceInfo(bounds.outWidth, bounds.outHeight, orientation, displayName(uri))
    }

    private fun readExifOrientation(uri: Uri): Orientation = try {
        withStream(uri) {
            Orientation.fromExif(
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                ),
            )
        }
    } catch (_: IOException) {
        Orientation.Identity
    }

    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        return fromProvider ?: uri.lastPathSegment ?: "photo"
    }

    private fun decodeOptions(sample: Int, mutable: Boolean = false) = BitmapFactory.Options().apply {
        inSampleSize = sample
        inMutable = mutable
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
    }

    private fun <T> withStream(uri: Uri, block: (InputStream) -> T): T {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Cannot open $uri")
        return stream.use(block)
    }

    private companion object {
        val HEIF_TYPES = setOf("image/heif", "image/heic")
    }
}
