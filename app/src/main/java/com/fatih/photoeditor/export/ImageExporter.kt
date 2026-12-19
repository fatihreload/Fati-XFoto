package com.fatih.photoeditor.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.fatih.photoeditor.domain.export.ExportFileName
import com.fatih.photoeditor.domain.export.ExportFormat
import com.fatih.photoeditor.domain.export.ExportSettings
import com.fatih.photoeditor.domain.export.MemoryPlanner
import com.fatih.photoeditor.domain.geometry.RenderGeometry
import com.fatih.photoeditor.domain.geometry.RenderPlan
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.retouch.RetouchRenderer
import com.fatih.photoeditor.data.LutStore
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.engine.BitmapSurface
import com.fatih.photoeditor.engine.EffectsRenderer
import com.fatih.photoeditor.engine.OverlayExporter
import com.fatih.photoeditor.engine.DesignExporter
import com.fatih.photoeditor.engine.DeviceMemory
import com.fatih.photoeditor.engine.GeometryRenderer
import com.fatih.photoeditor.engine.LayerExporter
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.engine.SourceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportStep { DECODING, RETOUCHING, LAYERING, RENDERING, ADJUSTING, DESIGNING, SAVING }

/** Size the export will have; [reducedForMemory] means the device cannot do full size. */
data class ExportSize(val width: Int, val height: Int, val reducedForMemory: Boolean)

data class ExportResult(
    val uri: Uri,
    val fileName: String,
    val folder: String,
    val width: Int,
    val height: Int,
    val reducedForMemory: Boolean,
)

class ExportOutOfMemoryException(cause: Throwable) : IOException("Not enough memory", cause)

/**
 * Renders the edit from the original file at full resolution and saves it as a
 * new picture. The original is only ever read.
 */
class ImageExporter(
    private val context: Context,
    private val decoder: PhotoDecoder,
    private val memory: DeviceMemory,
    private val luts: LutStore,
    private val layerExporter: LayerExporter,
) {

    fun plannedSize(info: SourceInfo, state: EditState): ExportSize {
        val plan = storedPlan(info, state)
        val sample = sampleFor(info, state, plan)
        return ExportSize(
            width = (plan.outputWidth / sample).coerceAtLeast(1),
            height = (plan.outputHeight / sample).coerceAtLeast(1),
            reducedForMemory = sample > 1,
        )
    }

    suspend fun export(
        uri: Uri,
        info: SourceInfo,
        state: EditState,
        settings: ExportSettings,
        onStep: (ExportStep) -> Unit,
    ): ExportResult = withContext(Dispatchers.IO) {
        var sample = sampleFor(info, state, storedPlan(info, state))
        var retries = 0
        var result: ExportResult? = null
        while (result == null) {
            try {
                onStep(ExportStep.DECODING)
                val rendered = renderOutput(uri, info, state, settings, sample, onStep)
                val output = resizeForExport(rendered, settings)
                try {
                    ensureActive()
                    onStep(ExportStep.SAVING)
                    result = save(output, info.displayName, settings, reduced = sample > 1)
                } finally {
                    output.recycle()
                }
            } catch (error: OutOfMemoryError) {
                // The estimate was too hopeful: try again at half the resolution.
                if (++retries > MAX_MEMORY_RETRIES) throw ExportOutOfMemoryException(error)
                sample *= 2
            }
        }
        result
    }

    /**
     * Saves a finished picture that the app made itself (a collage) in the app's album, under a new name that
     * starts with [baseName].
     */
    suspend fun saveNew(bitmap: Bitmap, baseName: String, settings: ExportSettings): ExportResult =
        withContext(Dispatchers.IO) { save(bitmap, baseName, settings, reduced = false, tag = null) }

    /** Geometry against the stored pixels: camera rotation first, then the user's. */
    private fun storedPlan(info: SourceInfo, state: EditState): RenderPlan =
        RenderGeometry.plan(
            info.rawWidth,
            info.rawHeight,
            EditState(info.exifOrientation.then(state.orientation), state.crop),
        )

    private fun sampleFor(info: SourceInfo, state: EditState, plan: RenderPlan): Int {
        val whole = !state.retouch.isNone || state.layers.shown.isNotEmpty()
        val needsCopy = whole ||
            !info.exifOrientation.then(state.orientation).isIdentity ||
            !state.hasNoPixelEdits ||
            !state.design.isNone ||
            !state.overlay.isNone
        // Retouching and layers are placed on the whole photo, so the whole photo has to fit, not only the crop.
        val width = if (whole) info.rawWidth else plan.sourceRect.width
        val height = if (whole) info.rawHeight else plan.sourceRect.height
        // A layer that is a copy of the photo needs one more picture's worth of memory.
        val extraCopy = if (state.layers.shown.any { it.source is LayerSource.BaseCopy }) 1 else 0
        return MemoryPlanner.exportSampleSize(
            width = width,
            height = height,
            bitmapCopies = (if (needsCopy) 2 else 1) + extraCopy,
            budgetBytes = (memory.exportBudgetBytes() - layerReserveBytes(state))
                .coerceAtLeast(MemoryPlanner.MIN_BUDGET_BYTES),
        )
    }

    /** What the largest layer picture needs while it is laid on: its colours and its mask. */
    private fun layerReserveBytes(state: EditState): Long =
        state.layers.shown.maxOfOrNull {
            val source = it.source
            if (source is LayerSource.Image) source.width.toLong() * source.height * 5 else 0L
        } ?: 0L

    private suspend fun renderOutput(
        uri: Uri,
        info: SourceInfo,
        state: EditState,
        settings: ExportSettings,
        sample: Int,
        onStep: (ExportStep) -> Unit,
    ): Bitmap {
        val geometric = if (state.retouch.isNone && state.layers.shown.isEmpty()) {
            renderTurned(uri, info, state, settings, sample, onStep)
        } else {
            renderRetouched(uri, info, state, settings, sample, onStep)
        }
        val spec = specFor(state)
        if (spec.isIdentity && state.design.isNone && state.overlay.isNone) return geometric

        // The picture is turned and cropped first (fewer pixels), then every pixel edit is applied
        // to the finished picture, in place when possible. Effects that depend on position, such as
        // the vignette, are described relative to this finished picture.
        val target = if (geometric.isMutable) {
            geometric
        } else {
            val copy = geometric.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw OutOfMemoryError("Cannot copy the bitmap")
            geometric.recycle()
            copy
        }
        if (!spec.isIdentity) {
            onStep(ExportStep.ADJUSTING)
            EffectsRenderer.applyInPlace(target, spec.forFinishedPicture(target.width, target.height))
        }
        // The overlay and then the design are drawn last, over the finished picture, so their colours are never graded.
        if (!state.overlay.isNone || !state.design.isNone) onStep(ExportStep.DESIGNING)
        if (!state.overlay.isNone) OverlayExporter.apply(target, state.overlay)
        if (!state.design.isNone) DesignExporter.apply(target, state.design)
        return target
    }

    /** Without retouching: only the cropped part is decoded when the file allows it, then turned. */
    private fun renderTurned(
        uri: Uri,
        info: SourceInfo,
        state: EditState,
        settings: ExportSettings,
        sample: Int,
        onStep: (ExportStep) -> Unit,
    ): Bitmap {
        val orientation = info.exifOrientation.then(state.orientation)
        val plan = storedPlan(info, state)
        val region = if (state.crop.isFull) {
            null
        } else {
            decoder.decodeRegion(uri, info, plan.sourceRect, sample)
        }
        val decoded = region ?: decoder.decodeFull(uri, sample)
        // A region is already cropped; a full decode still needs the crop.
        val remaining = if (region != null) {
            EditState(orientation)
        } else {
            EditState(orientation, state.crop)
        }

        onStep(ExportStep.RENDERING)
        // JPEG has no transparency: put transparent areas on white, not black.
        val flatten = settings.format == ExportFormat.JPEG && decoded.hasAlpha()
        return if (remaining.isOriginal && !flatten) {
            decoded
        } else {
            try {
                GeometryRenderer.render(decoded, remaining, if (flatten) Color.WHITE else null)
            } finally {
                decoded.recycle()
            }
        }
    }

    /**
     * With retouching or layers: the whole photo is decoded and made upright (the camera's rotation only,
     * the same photo the editor shows), the brush strokes are painted onto it in place, the layers are laid
     * on it, and only then the person's own turning and cropping are applied. At most two copies of the
     * picture exist at once (three with a layer that is a copy of the photo).
     */
    private suspend fun renderRetouched(
        uri: Uri,
        info: SourceInfo,
        state: EditState,
        settings: ExportSettings,
        sample: Int,
        onStep: (ExportStep) -> Unit,
    ): Bitmap {
        val decoded = decoder.decodeFull(uri, sample, mutable = true)
        var upright = if (info.exifOrientation.isIdentity) {
            decoded
        } else {
            try {
                GeometryRenderer.render(decoded, EditState(info.exifOrientation))
            } finally {
                decoded.recycle()
            }
        }
        if (!upright.isMutable) {
            val copy = upright.copy(Bitmap.Config.ARGB_8888, true)
                ?: throw OutOfMemoryError("Cannot copy the bitmap")
            upright.recycle()
            upright = copy
        }

        if (!state.retouch.isNone) {
            onStep(ExportStep.RETOUCHING)
            val job = currentCoroutineContext()[Job]
            RetouchRenderer.apply(BitmapSurface(upright), state.retouch, checkCancelled = { job?.ensureActive() })
        }
        if (state.layers.shown.isNotEmpty()) {
            onStep(ExportStep.LAYERING)
            // A layer whose picture is gone is left out, as the editor says it is.
            layerExporter.apply(upright, state.layers)
        }

        onStep(ExportStep.RENDERING)
        val remaining = EditState(state.orientation, state.crop)
        val flatten = settings.format == ExportFormat.JPEG && upright.hasAlpha()
        return if (remaining.isOriginal && !flatten) {
            upright
        } else {
            try {
                GeometryRenderer.render(upright, remaining, if (flatten) Color.WHITE else null)
            } finally {
                upright.recycle()
            }
        }
    }

    /**
     * The same description the preview renders. A look-up table that is no longer there is skipped
     * here exactly as in the preview, where the editor says so.
     */
    private suspend fun specFor(state: EditState): RenderSpec {
        val ids = RenderSpec.lutIdsOf(state)
        val loaded = withContext(Dispatchers.IO) { ids.associateWith { luts.load(it) } }
        return RenderSpec.of(state) { loaded[it] }
    }

    /** Resizes only the rendered output; source pixels and edit parameters remain untouched. */
    private fun resizeForExport(bitmap: Bitmap, settings: ExportSettings): Bitmap {
        val target = settings.outputDimensions(bitmap.width, bitmap.height)
        if (target.width == bitmap.width && target.height == bitmap.height) return bitmap
        val resized = try {
            Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
        } catch (error: OutOfMemoryError) {
            bitmap.recycle()
            throw error
        }
        if (resized !== bitmap) bitmap.recycle()
        return resized
    }

    private fun save(
        bitmap: Bitmap,
        originalName: String,
        settings: ExportSettings,
        reduced: Boolean,
        tag: String? = "edit",
    ): ExportResult {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = ExportFileName.create(originalName, timestamp, settings.format, tag)
        val (uri, savedName) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToMediaStore(bitmap, fileName, settings)
        } else {
            saveToPicturesFolder(bitmap, fileName, settings)
        }
        return ExportResult(uri, savedName, FOLDER, bitmap.width, bitmap.height, reduced)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(
        bitmap: Bitmap,
        fileName: String,
        settings: ExportSettings,
    ): Pair<Uri, String> {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, settings.format.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val target = resolver.insert(collection, values)
            ?: throw IOException("MediaStore refused the new file")
        var published = false
        try {
            val stream = resolver.openOutputStream(target)
                ?: throw IOException("Cannot write the new file")
            stream.use { compress(bitmap, settings, it) }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(target, done, null, null)
            published = true
        } finally {
            // Never leave a half-written picture behind.
            if (!published) resolver.delete(target, null, null)
        }
        return target to fileName
    }

    /** Android 8 and 9, which need the storage permission. */
    @Suppress("DEPRECATION")
    private fun saveToPicturesFolder(
        bitmap: Bitmap,
        fileName: String,
        settings: ExportSettings,
    ): Pair<Uri, String> {
        val directory = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            ALBUM,
        )
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("Cannot create ${directory.path}")
        }
        var file = File(directory, fileName)
        var copy = 1
        while (file.exists()) {
            file = File(
                directory,
                "${fileName.substringBeforeLast('.')}_${copy++}.${settings.format.extension}",
            )
        }
        var published = false
        try {
            FileOutputStream(file).use { compress(bitmap, settings, it) }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DATA, file.absolutePath)
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, settings.format.mimeType)
            }
            val uri = context.contentResolver
                .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore refused the new file")
            published = true
            return uri to file.name
        } finally {
            if (!published) file.delete()
        }
    }

    private fun compress(bitmap: Bitmap, settings: ExportSettings, stream: OutputStream) {
        val format = when (settings.format) {
            ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
        if (!bitmap.compress(format, settings.quality, stream)) {
            throw IOException("Could not encode the image")
        }
    }

    private companion object {
        const val ALBUM = "Fati-X-Foto"
        const val FOLDER = "Pictures/Fati-X-Foto"
        const val MAX_MEMORY_RETRIES = 2
    }
}
