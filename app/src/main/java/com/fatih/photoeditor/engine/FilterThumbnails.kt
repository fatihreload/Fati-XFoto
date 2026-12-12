package com.fatih.photoeditor.engine

import android.graphics.Bitmap
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.filter.FilterCatalog
import com.fatih.photoeditor.domain.lut.Lut3D
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.FilterSelection
import com.fatih.photoeditor.domain.model.Orientation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Small square previews of every filter on the current photo, as shown in the filter strip.
 *
 * @property original the same picture without a filter
 * @property byId one picture per filter id of [FilterCatalog]
 */
class FilterThumbnails(val original: Bitmap, val byId: Map<String, Bitmap>)

/** Builds [FilterThumbnails] from the preview bitmap; cheap enough to repeat after a turn or a crop. */
object FilterThumbnailBuilder {

    const val EDGE = 128
    private const val WORKING_EDGE = 384

    /**
     * @param preview the upright preview of the whole photo
     * @param lutFor finds the look-up tables the filters use
     */
    suspend fun build(
        preview: Bitmap,
        orientation: Orientation,
        crop: CropRect,
        lutFor: (String) -> Lut3D?,
    ): FilterThumbnails {
        val base = square(preview, orientation, crop)
        val pixels = IntArray(EDGE * EDGE)
        base.getPixels(pixels, 0, EDGE, 0, 0, EDGE, EDGE)

        val byId = LinkedHashMap<String, Bitmap>()
        for (preset in FilterCatalog.all) {
            currentCoroutineContext().ensureActive()
            val spec = RenderSpec.of(EditState(filter = FilterSelection(preset.id, FilterSelection.MAX_STRENGTH)), lutFor)
            val finished = spec.forFinishedPicture(EDGE, EDGE).processAll(pixels.copyOf(), EDGE)
            byId[preset.id] = Bitmap.createBitmap(finished, EDGE, EDGE, Bitmap.Config.ARGB_8888)
        }
        return FilterThumbnails(base, byId)
    }

    /** The turned and cropped photo, cut to its centre square. */
    private fun square(preview: Bitmap, orientation: Orientation, crop: CropRect): Bitmap {
        val longEdge = max(preview.width, preview.height)
        val small = if (longEdge > WORKING_EDGE) {
            val scale = WORKING_EDGE.toFloat() / longEdge
            Bitmap.createScaledBitmap(
                preview,
                max(1, (preview.width * scale).roundToInt()),
                max(1, (preview.height * scale).roundToInt()),
                true,
            )
        } else {
            preview
        }
        val baked = GeometryRenderer.render(small, EditState(orientation, crop))
        val side = max(1, min(baked.width, baked.height))
        val cut = Bitmap.createBitmap(baked, (baked.width - side) / 2, (baked.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(cut, EDGE, EDGE, true)
    }
}
