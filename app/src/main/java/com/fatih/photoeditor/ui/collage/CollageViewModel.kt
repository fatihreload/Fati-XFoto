package com.fatih.photoeditor.ui.collage

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fatih.photoeditor.PhotoEditorApp
import com.fatih.photoeditor.domain.collage.CellAdjust
import com.fatih.photoeditor.domain.collage.CellRect
import com.fatih.photoeditor.domain.collage.CollageAspect
import com.fatih.photoeditor.domain.collage.CollageLayout
import com.fatih.photoeditor.domain.collage.CollageLayouts
import com.fatih.photoeditor.domain.collage.CollageMath
import com.fatih.photoeditor.domain.collage.CollageQuality
import com.fatih.photoeditor.domain.design.DesignDefaults
import com.fatih.photoeditor.engine.DeviceMemory
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.engine.SourceInfo
import com.fatih.photoeditor.engine.UnsupportedImageException
import com.fatih.photoeditor.export.CollageExporter
import com.fatih.photoeditor.export.CollageJob
import com.fatih.photoeditor.export.CollageSource
import com.fatih.photoeditor.export.ExportOutOfMemoryException
import com.fatih.photoeditor.export.ExportResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import kotlin.math.min

/** One chosen photo: where it came from, and a reduced copy to show in the preview. */
class CollagePhoto(val uri: Uri, val info: SourceInfo, val preview: Bitmap)

/** Something the person should know after adding photos. */
enum class CollageNotice { LIMIT_REACHED, SOME_SKIPPED }

/** Why a collage could not be saved. */
enum class CollageError { READ, MEMORY, SAVE }

/**
 * What the Kolase screen shows. [order] says which photo is in which cell (`order[cell]` is a number in
 * [photos]); [adjusts] is by photo number, so a photo keeps its zoom and position when it changes cells.
 */
data class CollageUiState(
    val photos: List<CollagePhoto> = emptyList(),
    val order: List<Int> = emptyList(),
    val adjusts: List<CellAdjust> = emptyList(),
    val layoutId: String = "",
    val aspect: CollageAspect = CollageAspect.SQUARE,
    /** Space between the photos, a fraction of the collage's shorter side (0..[CollageMath.MAX_GAP]). */
    val gap: Float = DEFAULT_GAP,
    /** Round corners of the photos, a fraction of the shorter side (0..[CollageMath.MAX_CORNER]). */
    val corner: Float = DEFAULT_CORNER,
    val background: Int = DesignDefaults.WHITE,
    val quality: CollageQuality = CollageQuality.MEDIUM,
    val selected: Int? = null,
    /** The next tap on a cell swaps it with the [selected] one. */
    val swapping: Boolean = false,
    val loading: Boolean = false,
    val notice: CollageNotice? = null,
    val saving: Boolean = false,
    val progress: Pair<Int, Int> = 0 to 0,
    val saved: ExportResult? = null,
    val error: CollageError? = null,
) {
    /** The layout in use. One photo alone fills the whole collage. */
    val layout: CollageLayout
        get() = CollageLayouts.find(layoutId) ?: SINGLE

    /** The layouts to choose from for this many photos. */
    val layouts: List<CollageLayout>
        get() = CollageLayouts.forCount(photos.size)

    val canSave: Boolean get() = photos.size >= CollageLayouts.MIN_PHOTOS && !saving && !loading
    val canAdd: Boolean get() = photos.size < CollageLayouts.MAX_PHOTOS && !saving && !loading

    companion object {
        const val DEFAULT_GAP = 0.012f
        const val DEFAULT_CORNER = 0.02f
        val SINGLE = CollageLayout("1-single", listOf(CellRect(0f, 0f, 1f, 1f)))
    }
}

class CollageViewModel(
    private val decoder: PhotoDecoder,
    private val exporter: CollageExporter,
    private val memory: DeviceMemory,
) : ViewModel() {

    private val _state = MutableStateFlow(CollageUiState())
    val state: StateFlow<CollageUiState> = _state.asStateFlow()
    private var saveJob: Job? = null

    /** The long side of the pictures kept for the preview: enough for a cell on screen, little memory for nine. */
    private val previewEdge: Int get() = min(PREVIEW_EDGE, memory.previewMaxEdge())

    fun addPhotos(uris: List<Uri>) {
        val current = _state.value
        val room = CollageLayouts.MAX_PHOTOS - current.photos.size
        if (room <= 0 || uris.isEmpty() || current.loading) return
        val chosen = uris.distinct().take(room)
        val overflow = uris.distinct().size > room
        _state.update { it.copy(loading = true, notice = if (overflow) CollageNotice.LIMIT_REACHED else null) }
        viewModelScope.launch {
            val loaded = ArrayList<CollagePhoto>()
            var skipped = 0
            for (uri in chosen) {
                val photo = withContext(Dispatchers.IO) { loadOrNull(uri) }
                if (photo == null) skipped++ else loaded += photo
            }
            _state.update { state ->
                val photos = state.photos + loaded
                val next = state.copy(
                    photos = photos,
                    order = state.order + (state.photos.size until photos.size),
                    adjusts = state.adjusts + loaded.map { CellAdjust() },
                    loading = false,
                    notice = if (skipped > 0) CollageNotice.SOME_SKIPPED else state.notice,
                )
                next.withLayoutFor(photos.size, keep = state.photos.size == photos.size)
            }
        }
    }

    private fun loadOrNull(uri: Uri): CollagePhoto? = try {
        val info = decoder.sourceInfo(uri)
        CollagePhoto(uri, info, decoder.decodeUpright(uri, info, previewEdge, exact = true))
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** Takes the first layout that fits the number of photos, unless the one in use still fits. */
    private fun CollageUiState.withLayoutFor(count: Int, keep: Boolean): CollageUiState {
        val options = CollageLayouts.forCount(count)
        val still = options.any { it.id == layoutId }
        return when {
            options.isEmpty() -> copy(layoutId = "", selected = null, swapping = false)
            keep && still -> this
            else -> copy(layoutId = options.first().id, selected = null, swapping = false)
        }
    }

    /** Takes the photo in [cell] out of the collage. The last photo stays, so the screen always has a picture. */
    fun removeCell(cell: Int) {
        _state.update { state ->
            if (cell !in state.order.indices || state.photos.size <= 1) return@update state
            val photoNumber = state.order[cell]
            val photos = state.photos.filterIndexed { i, _ -> i != photoNumber }
            val adjusts = state.adjusts.filterIndexed { i, _ -> i != photoNumber }
            val order = state.order.filterIndexed { i, _ -> i != cell }.map { if (it > photoNumber) it - 1 else it }
            state.copy(photos = photos, adjusts = adjusts, order = order, notice = null)
                .withLayoutFor(photos.size, keep = false)
        }
    }

    fun selectLayout(id: String) {
        _state.update { state ->
            if (state.layouts.none { it.id == id }) state else state.copy(layoutId = id, selected = null, swapping = false)
        }
    }

    fun selectAspect(aspect: CollageAspect) = _state.update { it.copy(aspect = aspect) }
    fun setGap(gap: Float) = _state.update { it.copy(gap = gap.coerceIn(0f, CollageMath.MAX_GAP)) }
    fun setCorner(corner: Float) = _state.update { it.copy(corner = corner.coerceIn(0f, CollageMath.MAX_CORNER)) }
    fun setBackground(color: Int) = _state.update { it.copy(background = color or OPAQUE) }
    fun selectQuality(quality: CollageQuality) = _state.update { it.copy(quality = quality) }

    /** A tap on a cell: picks it, lets go of it, or (when swapping) trades places with the picked one. */
    fun tapCell(cell: Int) {
        _state.update { state ->
            if (cell !in state.order.indices) return@update state
            val picked = state.selected
            when {
                state.swapping && picked != null && picked != cell ->
                    state.copy(order = CollageMath.swapped(state.order, picked, cell), selected = cell, swapping = false)
                picked == cell -> state.copy(selected = null, swapping = false)
                else -> state.copy(selected = cell, swapping = false)
            }
        }
    }

    fun clearSelection() = _state.update { it.copy(selected = null, swapping = false) }

    fun toggleSwap() = _state.update { if (it.selected == null) it else it.copy(swapping = !it.swapping) }

    /** The photo in [cell] follows a finger that moved ([dx], [dy]) pixels of the collage. */
    fun panCell(cell: Int, cellWidth: Float, cellHeight: Float, dx: Float, dy: Float) {
        adjustCell(cell) { adjust, bitmap -> CollageMath.panned(adjust, bitmap.width, bitmap.height, cellWidth, cellHeight, dx, dy) }
    }

    fun zoomCell(cell: Int, factor: Float) {
        adjustCell(cell) { adjust, _ -> CollageMath.zoomed(adjust, factor) }
    }

    fun resetCell(cell: Int) {
        adjustCell(cell) { _, _ -> CellAdjust() }
    }

    private inline fun adjustCell(cell: Int, change: (CellAdjust, Bitmap) -> CellAdjust) {
        _state.update { state ->
            val photo = state.order.getOrNull(cell) ?: return@update state
            val before = state.adjusts[photo]
            val after = change(before, state.photos[photo].preview)
            if (after == before || !after.isValid) {
                state
            } else {
                state.copy(adjusts = state.adjusts.toMutableList().also { it[photo] = after })
            }
        }
    }

    fun dismissNotice() = _state.update { it.copy(notice = null) }
    fun dismissSaved() = _state.update { it.copy(saved = null) }
    fun dismissError() = _state.update { it.copy(error = null) }

    fun save() {
        val state = _state.value
        if (!state.canSave) return
        val job = CollageJob(
            sources = state.photos.map { CollageSource(it.uri, it.info) },
            order = state.order,
            adjusts = state.adjusts,
            layout = state.layout,
            aspect = state.aspect,
            quality = state.quality,
            gap = state.gap,
            corner = state.corner,
            background = state.background,
        )
        _state.update { it.copy(saving = true, progress = 0 to state.order.size, selected = null, swapping = false) }
        saveJob = viewModelScope.launch {
            try {
                val result = exporter.export(job) { done, total -> _state.update { it.copy(progress = done to total) } }
                _state.update { it.copy(saving = false, saved = result) }
            } catch (cancelled: CancellationException) {
                _state.update { it.copy(saving = false) }
                throw cancelled
            } catch (_: ExportOutOfMemoryException) {
                fail(CollageError.MEMORY)
            } catch (_: UnsupportedImageException) {
                fail(CollageError.READ)
            } catch (_: FileNotFoundException) {
                fail(CollageError.READ)
            } catch (_: SecurityException) {
                fail(CollageError.READ)
            } catch (_: Exception) {
                fail(CollageError.SAVE)
            }
        }
    }

    private fun fail(error: CollageError) = _state.update { it.copy(saving = false, error = error) }

    fun cancelSave() {
        saveJob?.cancel()
    }

    override fun onCleared() {
        // The previews are left to the garbage collector: a frame that is still on its way may draw one.
        saveJob?.cancel()
    }

    companion object {
        private const val PREVIEW_EDGE = 1024
        private const val OPAQUE = 0xFF shl 24

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PhotoEditorApp
                CollageViewModel(app.container.photoDecoder, app.container.collageExporter, app.container.deviceMemory)
            }
        }
    }
}
