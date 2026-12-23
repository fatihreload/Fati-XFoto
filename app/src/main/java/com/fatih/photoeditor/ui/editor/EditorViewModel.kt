package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fatih.photoeditor.PhotoEditorApp
import com.fatih.photoeditor.data.BasePhotoStore
import com.fatih.photoeditor.data.EditSessionStore
import com.fatih.photoeditor.data.LayerAssetStore
import com.fatih.photoeditor.data.LayerImportResult
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.editor.BasePhotoSwap
import com.fatih.photoeditor.domain.editor.EditorDocument
import com.fatih.photoeditor.domain.export.ExportSettings
import com.fatih.photoeditor.data.LutImportResult
import com.fatih.photoeditor.data.LutInfo
import com.fatih.photoeditor.data.LutCategory
import com.fatih.photoeditor.data.LutStore
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.geometry.NormalizedGeometry
import com.fatih.photoeditor.domain.layers.LayerGeometry
import com.fatih.photoeditor.domain.layers.PointSimplifier
import com.fatih.photoeditor.domain.layers.SelectionShapes
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.Layer
import com.fatih.photoeditor.domain.model.LayerSource
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.MaskMode
import com.fatih.photoeditor.domain.model.MaskOp
import com.fatih.photoeditor.domain.model.MaskPoint
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.retouch.HealSourceFinder
import com.fatih.photoeditor.domain.retouch.StrokeSimplifier
import com.fatih.photoeditor.domain.session.EditSession
import com.fatih.photoeditor.engine.BitmapSurface
import com.fatih.photoeditor.engine.DeviceMemory
import com.fatih.photoeditor.engine.FaceFinder
import com.fatih.photoeditor.engine.FilterThumbnailBuilder
import com.fatih.photoeditor.engine.FilterThumbnails
import com.fatih.photoeditor.engine.LayersPreview
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.engine.PreviewAdjuster
import com.fatih.photoeditor.engine.PreviewQuality
import com.fatih.photoeditor.engine.RetouchPreview
import com.fatih.photoeditor.engine.SourceInfo
import com.fatih.photoeditor.engine.UnsupportedImageException
import com.fatih.photoeditor.export.ExportOutOfMemoryException
import com.fatih.photoeditor.export.ExportResult
import com.fatih.photoeditor.export.ExportSize
import com.fatih.photoeditor.export.ExportStep
import com.fatih.photoeditor.export.ImageExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max

enum class LoadFailure { UNSUPPORTED, NO_ACCESS, OUT_OF_MEMORY }

sealed interface EditorUiState {
    data object Loading : EditorUiState
    data class Failed(val reason: LoadFailure) : EditorUiState
    /**
     * @property preview the decoded picture, never changed
     * @property display what is drawn: [preview] with the adjustments applied. Its pixel
     * size may differ from [preview] (reduced while a slider is dragged), so the canvas
     * always lays it out using the size of [preview].
     * @property displayVersion changes every time [display] is redrawn, even when the
     * same Bitmap object is reused
     */
    data class Ready(
        val preview: Bitmap,
        val info: SourceInfo,
        val document: EditorDocument,
        val display: Bitmap = preview,
        val displayVersion: Int = 0,
        val previewWarning: Boolean = false,
        /** The look-up table of the edit is gone, so the preview and export skip it. */
        val lutMissing: Boolean = false,
        /** Layers whose picture is gone (the file was deleted); the preview and export leave them out. */
        val missingLayers: Set<String> = emptySet(),
    ) : EditorUiState
}

/** Why an import of a look-up table did not work, for a message the user can read. */
sealed interface LutMessage {
    data class Invalid(val reason: String) : LutMessage
    data object Unreadable : LutMessage
    data object TooLarge : LutMessage
}

/** Something the retouching has to tell the person, for a message they can read. */
sealed interface RetouchMessage {
    /** No face was found; the detector only finds fairly clear, roughly frontal faces. */
    data object NoFaceFound : RetouchMessage

    /** The edit already holds as many brush strokes as it can keep. */
    data object LimitReached : RetouchMessage

    /** The source of a copy was the same place as where it is painted. */
    data object SameSpot : RetouchMessage

    /** The picture could not be retouched because the phone ran out of memory. */
    data object OutOfMemory : RetouchMessage
}

/** Something the layers have to tell the person, for a message they can read. */
enum class LayerMessage {
    /** The picked picture could not be opened. */
    UNREADABLE,

    /** The picked file is not a picture the phone can read. */
    UNSUPPORTED,

    /** The phone ran out of memory working on the layers. */
    OUT_OF_MEMORY,

    /** The edit already holds as many layers as it can keep. */
    TOO_MANY_LAYERS,

    /** The mask of the layer already holds as many steps as it can keep. */
    MASK_FULL,

    /** The tapped spot of the layer could not be read for a colour. */
    PICK_FAILED,
}

sealed interface ExportUiState {
    data object Hidden : ExportUiState
    data class Configuring(val size: ExportSize) : ExportUiState
    data class Running(val step: ExportStep) : ExportUiState
    data class Done(val result: ExportResult) : ExportUiState
    data class Failed(val outOfMemory: Boolean) : ExportUiState
}

class EditorViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val decoder: PhotoDecoder,
    private val exporter: ImageExporter,
    private val sessions: EditSessionStore,
    private val luts: LutStore,
    private val layerAssets: LayerAssetStore,
    private val basePhotos: BasePhotoStore,
    memory: DeviceMemory,
) : ViewModel() {

    // Navigation normally hands the argument over already decoded. If a version of the
    // library ever delivers it still percent-encoded ("content%3A%2F%2F..."), decode it
    // here instead of failing to open every photo.
    // Not final: "Ganti foto utama" of the AI Photo Lab points the editor at the AI picture (see replaceBasePhoto).
    private var uriText: String = checkNotNull(savedStateHandle.get<String>(URI_ARGUMENT)).let {
        if ("://" in it) it else Uri.decode(it)
    }
    private var uri: Uri = Uri.parse(uriText)

    private val _state = MutableStateFlow<EditorUiState>(EditorUiState.Loading)
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _export = MutableStateFlow<ExportUiState>(ExportUiState.Hidden)
    val export: StateFlow<ExportUiState> = _export.asStateFlow()

    private val _exportSettings = MutableStateFlow(ExportSettings())
    val exportSettings: StateFlow<ExportSettings> = _exportSettings.asStateFlow()

    /**
     * @property key what the preview depends on ([RenderSpec.previewKey]); turning and cropping are
     * left out while no effect needs them, so they never cause a render
     * @property live a control is being dragged, so a reduced picture is rendered
     * @property overlay the layer whose mask is being painted, shown with its hidden part tinted
     */
    private data class RenderRequest(val key: EditState, val live: Boolean, val overlay: String? = null)

    private data class ThumbnailRequest(val orientation: Orientation, val crop: CropRect)

    private val _lutList = MutableStateFlow(lutChoices())
    val lutList: StateFlow<List<LutInfo>> = _lutList.asStateFlow()

    private val _lutMessage = MutableStateFlow<LutMessage?>(null)
    val lutMessage: StateFlow<LutMessage?> = _lutMessage.asStateFlow()

    private val _filterThumbnails = MutableStateFlow<FilterThumbnails?>(null)

    /** Small pictures of every filter on this photo; null until ready, or when memory ran short. */
    val filterThumbnails: StateFlow<FilterThumbnails?> = _filterThumbnails.asStateFlow()

    private val _retouchMessage = MutableStateFlow<RetouchMessage?>(null)
    val retouchMessage: StateFlow<RetouchMessage?> = _retouchMessage.asStateFlow()

    private val _retouchBusy = MutableStateFlow(false)

    /** A stroke or the face search is being worked out. */
    val retouchBusy: StateFlow<Boolean> = _retouchBusy.asStateFlow()

    private val layersPreview = LayersPreview(layerAssets, memory)
    private val layerThumbnails = HashMap<String, Bitmap>()

    private val _selectedLayer = MutableStateFlow<String?>(null)

    /** The layer being worked on, or null for the photo itself. */
    val selectedLayer: StateFlow<String?> = _selectedLayer.asStateFlow()

    private val _maskView = MutableStateFlow(false)

    /** The picture shows what the selected layer's mask hides, tinted. */
    val maskView: StateFlow<Boolean> = _maskView.asStateFlow()

    private val _layerMessage = MutableStateFlow<LayerMessage?>(null)
    val layerMessage: StateFlow<LayerMessage?> = _layerMessage.asStateFlow()

    private val _layerBusy = MutableStateFlow(false)

    /** A picture is being brought in, or a colour is being read. */
    val layerBusy: StateFlow<Boolean> = _layerBusy.asStateFlow()

    private val renderRequests = MutableStateFlow<RenderRequest?>(null)
    private val thumbnailRequests = MutableStateFlow<ThumbnailRequest?>(null)
    private var adjuster: PreviewAdjuster? = null
    private var adjusterSource: Bitmap? = null
    private var retouchPreview: RetouchPreview? = null

    /** Strokes are handled one after the other, so they land in the edit in the order they were drawn. */
    private val strokeLock = Mutex()

    init {
        load()
        // collectLatest drops an unfinished render as soon as a newer request arrives,
        // so a fast slider drag never queues up stale work.
        viewModelScope.launch {
            renderRequests.filterNotNull().collectLatest { renderAdjusted(it) }
        }
        viewModelScope.launch {
            thumbnailRequests.filterNotNull().collectLatest { buildThumbnails(it) }
        }
    }

    fun load() {
        adjuster = null
        adjusterSource = null
        retouchPreview = null
        layersPreview.clear()
        layerThumbnails.clear()
        _selectedLayer.value = null
        _maskView.value = false
        renderRequests.value = null
        thumbnailRequests.value = null
        _filterThumbnails.value = null
        _state.value = EditorUiState.Loading
        viewModelScope.launch {
            val result = try {
                val saved = withContext(Dispatchers.IO) {
                    sessions.keepAccess(uri)
                    sessions.find(uriText)?.state
                }
                val photo = decoder.loadPreview(uri)
                EditorUiState.Ready(
                    preview = photo.preview,
                    info = photo.info,
                    document = EditorDocument.open(photo.info.width, photo.info.height, saved),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: UnsupportedImageException) {
                EditorUiState.Failed(LoadFailure.UNSUPPORTED)
            } catch (_: IOException) {
                EditorUiState.Failed(LoadFailure.NO_ACCESS)
            } catch (_: SecurityException) {
                EditorUiState.Failed(LoadFailure.NO_ACCESS)
            } catch (_: OutOfMemoryError) {
                EditorUiState.Failed(LoadFailure.OUT_OF_MEMORY)
            } catch (_: RuntimeException) {
                // Damaged files can make platform decoders throw almost anything.
                EditorUiState.Failed(LoadFailure.UNSUPPORTED)
            }
            if (result is EditorUiState.Ready) {
                retouchPreview = RetouchPreview(result.preview)
                _state.value = result
                // A resumed edit comes back with its sliders, effects and filter already set.
                val saved = result.document.state
                if (!saved.hasNoPixelEdits) {
                    renderRequests.value = RenderRequest(RenderSpec.previewKey(saved), live = false)
                }
                thumbnailRequests.value = ThumbnailRequest(saved.orientation, saved.crop)
            } else {
                _state.value = result
            }
        }
    }

    fun onAction(action: EditAction) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val before = ready.document
        val overlayBefore = overlayFor(before)
        val next = before.reduce(action)
        _state.value = ready.copy(document = next)
        if (next.state != before.state) persist(ready.info, next.state)
        // A layer that is gone (deleted, undone, or the edit was reset) cannot stay selected.
        _selectedLayer.value?.let { id ->
            if (next.effectiveState.layers.find(id) == null) _selectedLayer.value = null
        }

        // Re-render when a control moved, or when a drag ended (full quality follows).
        val key = RenderSpec.previewKey(next.effectiveState)
        val live = next.isDragging
        val overlay = overlayFor(next)
        if (key != RenderSpec.previewKey(before.effectiveState) || live != before.isDragging || overlay != overlayBefore) {
            renderRequests.value = RenderRequest(key, live, overlay)
        }
        // The filter pictures show the photo as it is turned and cropped.
        if (next.state.orientation != before.state.orientation || next.state.crop != before.state.crop) {
            thumbnailRequests.value = ThumbnailRequest(next.state.orientation, next.state.crop)
        }
    }

    private suspend fun renderAdjusted(request: RenderRequest) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val retouched = retouchPreview ?: return
        try {
            // The photo with the brush strokes painted in; every other edit is applied on top of it.
            val source = retouched.bitmapFor(request.key.retouch)
            val ids = RenderSpec.lutIdsOf(request.key)
            val loaded = withContext(Dispatchers.IO) { ids.associateWith { luts.load(it) } }
            val spec = RenderSpec.of(request.key) { loaded[it] }
            val quality = if (request.live) PreviewQuality.LIVE else PreviewQuality.FULL
            val layers = request.key.layers
            if (layers.shown.isNotEmpty() || request.overlay != null) {
                // The layers go onto the retouched photo first, then every colour edit and effect runs on the result.
                val result = layersPreview.render(source, layers, spec, quality, request.overlay)
                publish(result.bitmap, warning = false, lutMissing = spec.lutMissing, missingLayers = result.missing, base = ready.preview)
                return
            }
            if (spec.isIdentity) {
                publish(source, warning = false, lutMissing = spec.lutMissing, base = ready.preview)
                return
            }
            publish(adjusterFor(source).render(spec, quality), warning = false, lutMissing = spec.lutMissing, base = ready.preview)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: OutOfMemoryError) {
            // Show the untouched picture and say so; the export is unaffected.
            layersPreview.clear()
            publish(ready.preview, warning = true, lutMissing = false, base = ready.preview)
        }
    }

    /** One adjuster per picture it works on: the original preview, or the current retouched copy. */
    private fun adjusterFor(source: Bitmap): PreviewAdjuster {
        val current = adjuster
        if (current != null && adjusterSource === source) return current
        return PreviewAdjuster(source).also {
            adjuster = it
            adjusterSource = source
        }
    }

    private suspend fun buildThumbnails(request: ThumbnailRequest) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        try {
            _filterThumbnails.value = withContext(Dispatchers.Default) {
                FilterThumbnailBuilder.build(ready.preview, request.orientation, request.crop) { luts.load(it) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: OutOfMemoryError) {
            // The strip then shows names only; choosing a filter still works.
            _filterThumbnails.value = null
        } catch (_: RuntimeException) {
            _filterThumbnails.value = null
        }
    }

    /**
     * Shows [bitmap]. A render that was started for another photo (the main photo was replaced while it ran)
     * passes that photo as [base] and is dropped, so it can never paint over the new photo.
     */
    private fun publish(
        bitmap: Bitmap,
        warning: Boolean,
        lutMissing: Boolean,
        missingLayers: Set<String> = emptySet(),
        base: Bitmap? = null,
    ) {
        var applied = false
        _state.update { current ->
            if (current is EditorUiState.Ready && (base == null || current.preview === base)) {
                applied = true
                current.copy(
                    display = bitmap,
                    displayVersion = current.displayVersion + 1,
                    previewWarning = warning,
                    lutMissing = lutMissing,
                    missingLayers = missingLayers,
                )
            } else {
                current
            }
        }
        if (!applied) return
        // No suspension point between the render and here: a cancelled render never gets
        // this far, so the adjuster only ever hears about what the screen really shows.
        adjuster?.markShown(bitmap)
        layersPreview.markShown(bitmap)
    }

    // ---- retouching -----------------------------------------------------------------------

    /**
     * Adds a brush stroke. [points] and [sourcePoint] are fractions of the picture as the person sees it
     * (turned, whole); they are saved relative to the upright photo, so turning the photo later does not
     * move the retouching. [sourcePoint] is where the copy comes from for the first point of the stroke
     * (clone stamp and healing brush); the blemish remover and the eraser look for their own.
     */
    fun onRetouchStroke(
        tool: RetouchTool,
        points: List<RetouchPoint>,
        radius: Float,
        strength: Int,
        sourcePoint: RetouchPoint? = null,
    ) {
        if (_state.value !is EditorUiState.Ready || tool == RetouchTool.FACE || points.isEmpty()) return
        viewModelScope.launch {
            strokeLock.withLock {
                _retouchBusy.value = true
                try {
                    addStroke(tool, points, radius, strength, sourcePoint)
                } finally {
                    _retouchBusy.value = false
                }
            }
        }
    }

    private suspend fun addStroke(
        tool: RetouchTool,
        points: List<RetouchPoint>,
        radius: Float,
        strength: Int,
        sourcePoint: RetouchPoint?,
    ) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val orientation = ready.document.state.orientation
        val width = ready.preview.width
        val height = ready.preview.height
        val upright = points.map { NormalizedGeometry.toUpright(orientation, it.x, it.y) }
        val line = StrokeSimplifier.simplify(upright, radius, width, height)
        if (line.isEmpty()) return
        if (tool == RetouchTool.RESTORE) {
            onAction(EditAction.RestoreReshape(line, radius, width, height))
            return
        }

        val offset: RetouchPoint? = when {
            !tool.usesSource -> null
            sourcePoint != null -> {
                val from = NormalizedGeometry.toUpright(orientation, sourcePoint.x, sourcePoint.y)
                RetouchPoint(from.x - line[0].x, from.y - line[0].y)
            }
            else -> {
                val base = retouchPreview?.latest ?: ready.preview
                try {
                    withContext(Dispatchers.Default) {
                        HealSourceFinder.find(BitmapSurface(base), line, radius)
                    }
                } catch (_: OutOfMemoryError) {
                    _retouchMessage.value = RetouchMessage.OutOfMemory
                    return
                }
            }
        }
        val op = try {
            RetouchOp.create(tool, line, radius, strength, offset?.x ?: 0f, offset?.y ?: 0f)
        } catch (_: IllegalArgumentException) {
            // A copy from the very spot it paints on has nothing to copy.
            _retouchMessage.value = RetouchMessage.SameSpot
            return
        }
        addRetouch(op)
    }

    /** Looks for faces and retouches every one found with the face pass at [strength]. */
    fun onRetouchFaces(strength: Int) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        viewModelScope.launch {
            strokeLock.withLock {
                _retouchBusy.value = true
                try {
                    val faces = try {
                        withContext(Dispatchers.Default) { FaceFinder.find(ready.preview) }
                    } catch (_: OutOfMemoryError) {
                        _retouchMessage.value = RetouchMessage.OutOfMemory
                        return@withLock
                    } catch (_: RuntimeException) {
                        emptyList()
                    }
                    if (faces.isEmpty()) {
                        _retouchMessage.value = RetouchMessage.NoFaceFound
                    } else {
                        addRetouch(RetouchOp.create(RetouchTool.FACE, emptyList(), FACE_OP_RADIUS, strength, faces = faces))
                    }
                } finally {
                    _retouchBusy.value = false
                }
            }
        }
    }

    private fun addRetouch(op: RetouchOp) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        if (!ready.document.state.retouch.canAdd(op)) {
            _retouchMessage.value = RetouchMessage.LimitReached
            return
        }
        onAction(EditAction.AddRetouch(op))
    }

    fun dismissRetouchMessage() {
        _retouchMessage.value = null
    }

    // ---- layers ---------------------------------------------------------------------------

    /** Chooses the layer to work on; null chooses the photo itself. Unknown ids choose nothing. */
    fun selectLayer(id: String?) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val before = overlayFor(ready.document)
        _selectedLayer.value = id?.takeIf { ready.document.effectiveState.layers.find(it) != null }
        refreshOverlay(before)
    }

    /** Shows or hides the red tint over what the selected layer's mask hides. */
    fun setMaskView(on: Boolean) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val before = overlayFor(ready.document)
        _maskView.value = on
        refreshOverlay(before)
    }

    private fun overlayFor(document: EditorDocument): String? {
        if (!_maskView.value) return null
        val id = _selectedLayer.value ?: return null
        val layer = document.effectiveState.layers.find(id) ?: return null
        return if (layer.mask?.isPlain == false) id else null
    }

    private fun refreshOverlay(before: String?) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val after = overlayFor(ready.document)
        if (after != before) {
            renderRequests.value = RenderRequest(
                RenderSpec.previewKey(ready.document.effectiveState),
                ready.document.isDragging,
                after,
            )
        }
    }

    /** Brings in a picture from the phone as a new layer on top; failures go to [layerMessage]. */
    fun addLayerFromUri(picked: Uri) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        if (!ready.document.state.layers.canAddLayer) {
            _layerMessage.value = LayerMessage.TOO_MANY_LAYERS
            return
        }
        viewModelScope.launch {
            _layerBusy.value = true
            try {
                when (val result = layerAssets.import(picked)) {
                    is LayerImportResult.Imported -> addLayer(result.source)
                    LayerImportResult.Unreadable -> _layerMessage.value = LayerMessage.UNREADABLE
                    LayerImportResult.Unsupported -> _layerMessage.value = LayerMessage.UNSUPPORTED
                    LayerImportResult.OutOfMemory -> _layerMessage.value = LayerMessage.OUT_OF_MEMORY
                }
            } finally {
                _layerBusy.value = false
            }
        }
    }

    /**
     * Adds a generated AI image as a normal editable layer without modifying the original photo.
     * [onDone] says whether the layer was added, so the caller keeps the picture when it was not.
     */
    fun addLayerFromBitmap(bitmap: Bitmap, onDone: (Boolean) -> Unit = {}) {
        val ready = _state.value as? EditorUiState.Ready
        if (ready == null) { onDone(false); return }
        if (!ready.document.state.layers.canAddLayer) { _layerMessage.value = LayerMessage.TOO_MANY_LAYERS; onDone(false); return }
        viewModelScope.launch {
            _layerBusy.value = true
            var added = false
            try {
                when (val result = layerAssets.importBitmap(bitmap)) {
                    is LayerImportResult.Imported -> { addLayer(result.source); added = true }
                    LayerImportResult.OutOfMemory -> _layerMessage.value = LayerMessage.OUT_OF_MEMORY
                    else -> _layerMessage.value = LayerMessage.UNREADABLE
                }
            } finally { _layerBusy.value = false }
            onDone(added)
        }
    }

    /**
     * Makes an AI picture the new main photo. The picture is stored as its own file and opened like a photo
     * from the phone, so the editor, the saved edit and the export all use it; the original photo and its
     * saved edit are left as they were. The edits the picture already contains are dropped and the rest is
     * kept (see [BasePhotoSwap]); the undo history starts again. [onDone] says whether it worked.
     */
    fun replaceBasePhoto(bitmap: Bitmap, onDone: (Boolean) -> Unit) {
        val ready = _state.value as? EditorUiState.Ready
        if (ready == null || _layerBusy.value) { onDone(false); return }
        viewModelScope.launch {
            _layerBusy.value = true
            val done = try {
                swapBasePhoto(ready, bitmap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: OutOfMemoryError) {
                false
            } catch (_: Exception) {
                false
            } finally {
                _layerBusy.value = false
            }
            onDone(done)
        }
    }

    private suspend fun swapBasePhoto(ready: EditorUiState.Ready, bitmap: Bitmap): Boolean {
        val carried = BasePhotoSwap.carriedState(ready.document.state)
        val newUri = withContext(Dispatchers.IO) { basePhotos.save(bitmap, ready.info.displayName) }
        val photo = try {
            decoder.loadPreview(newUri)
        } catch (error: Throwable) {
            withContext(NonCancellable + Dispatchers.IO) { basePhotos.delete(newUri) }
            throw error
        }
        val newText = newUri.toString()
        // Saved first, so the edit that is open (and what the home screen lists) points at the new photo.
        withContext(Dispatchers.IO) {
            if (carried.isOriginal) sessions.remove(newText)
            else sessions.save(EditSession(newText, photo.info.displayName, carried, System.currentTimeMillis()))
        }
        // The state may have changed while the picture was being stored; the old photo is only left once the new one is ready.
        if (_state.value !is EditorUiState.Ready) {
            withContext(NonCancellable + Dispatchers.IO) { basePhotos.delete(newUri); sessions.remove(newText) }
            return false
        }
        uri = newUri
        uriText = newText
        // Survives the app being closed in the background: the editor reopens the new photo, not the old one.
        savedStateHandle[URI_ARGUMENT] = newText

        adjuster = null
        adjusterSource = null
        layersPreview.clear()
        layerThumbnails.clear()
        _selectedLayer.value = null
        _maskView.value = false
        renderRequests.value = null
        retouchPreview = RetouchPreview(photo.preview)
        _state.value = EditorUiState.Ready(
            preview = photo.preview,
            info = photo.info,
            document = EditorDocument.open(photo.info.width, photo.info.height, carried.takeUnless { it.isOriginal }),
        )
        thumbnailRequests.value = ThumbnailRequest(carried.orientation, carried.crop)
        return true
    }

    /** A new layer that is a copy of the photo as edited so far (retouching included), for working on a part of it. */
    fun addPhotoCopy() {
        val ready = _state.value as? EditorUiState.Ready ?: return
        if (!ready.document.state.layers.canAddLayer) {
            _layerMessage.value = LayerMessage.TOO_MANY_LAYERS
            return
        }
        addLayer(LayerSource.BaseCopy)
    }

    private fun addLayer(source: LayerSource) {
        val known = (_state.value as? EditorUiState.Ready)?.document?.state?.layers?.items?.map { it.id }?.toSet() ?: return
        onAction(EditAction.AddLayer(source))
        selectNewLayer(known)
    }

    private fun selectNewLayer(known: Set<String>) {
        val layers = (_state.value as? EditorUiState.Ready)?.document?.state?.layers ?: return
        val added = layers.items.firstOrNull { it.id !in known } ?: return
        selectLayer(added.id)
    }

    fun duplicateSelectedLayer() {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val id = _selectedLayer.value ?: return
        val layers = ready.document.state.layers
        if (!layers.canAddLayer) {
            _layerMessage.value = LayerMessage.TOO_MANY_LAYERS
            return
        }
        val known = layers.items.map { it.id }.toSet()
        onAction(EditAction.DuplicateLayer(id))
        selectNewLayer(known)
    }

    fun deleteSelectedLayer() {
        val id = _selectedLayer.value ?: return
        onAction(EditAction.DeleteLayer(id))
    }

    /** Moves the selected layer up (positive) or down (negative) in the stack. */
    fun moveSelectedLayer(offset: Int) {
        val id = _selectedLayer.value ?: return
        onAction(EditAction.MoveLayer(id, offset))
    }

    fun dismissLayerMessage() {
        _layerMessage.value = null
    }

    /** A small picture of a layer for the list, or null when it cannot be read. */
    suspend fun layerThumbnail(assetId: String): Bitmap? {
        layerThumbnails[assetId]?.let { return it }
        val bitmap = withContext(Dispatchers.IO) { layerAssets.decodeThumbnail(assetId, THUMBNAIL_EDGE) } ?: return null
        layerThumbnails[assetId] = bitmap
        return bitmap
    }

    /**
     * Paints on the mask of [layerId]. [points] are fractions of the picture as the person sees it
     * (turned, whole) and [radius] is a fraction of the photo's long side; the saved step is relative to the
     * layer's own picture, so moving or turning the layer afterwards keeps the mask where it was painted.
     */
    fun onLayerMaskStroke(
        layerId: String,
        mode: MaskMode,
        points: List<RetouchPoint>,
        radius: Float,
        hardness: Int,
        strength: Int,
    ) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val layer = ready.document.state.layers.find(layerId) ?: return
        if (points.isEmpty()) return
        val photoLong = max(ready.preview.width, ready.preview.height).toFloat()
        val (srcWidth, srcHeight) = layerSize(ready, layer)
        val mapping = LayerGeometry.Mapping(layer.transform, ready.preview.width, ready.preview.height, srcWidth, srcHeight)
        val layerRadius = radius * photoLong / max(mapping.layerWidth, mapping.layerHeight)
        val onLayer = points.map { toLayerPoint(ready, layer, it) }
        val line = PointSimplifier.simplify(
            onLayer, srcWidth.toFloat(), srcHeight.toFloat(),
            tolerance = max(0.0005f, layerRadius * 0.15f),
            maxPoints = MaskOp.Stroke.MAX_POINTS,
        )
        if (line.isEmpty()) return
        addMaskStep(layerId, MaskOp.Stroke.create(mode, line, layerRadius, hardness, strength))
    }

    /** Fills a selection (a closed outline, in fractions of the picture as the person sees it) into the mask. */
    fun onLayerSelection(layerId: String, outline: List<RetouchPoint>, mode: MaskMode, feather: Float, invert: Boolean) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val layer = ready.document.state.layers.find(layerId) ?: return
        val onLayer = outline.map { toLayerPoint(ready, layer, it) }
        if (!SelectionShapes.isUsable(onLayer) || onLayer.size > MaskOp.Region.MAX_POINTS) return
        addMaskStep(layerId, MaskOp.Region.create(mode, onLayer, feather, invert))
    }

    /** Fills every pixel of the layer near [argb] into the mask. */
    fun onLayerColorRange(layerId: String, argb: Int, mode: MaskMode, tolerance: Int, softness: Int, invert: Boolean) {
        if ((_state.value as? EditorUiState.Ready)?.document?.state?.layers?.find(layerId) == null) return
        addMaskStep(
            layerId,
            MaskOp.ColorRange(
                mode,
                (argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF,
                tolerance.coerceIn(0, 100), softness.coerceIn(0, 100), invert,
            ),
        )
    }

    /** Reads the colour of the layer's picture at a tapped spot (fractions of the picture as seen) for [onPicked]. */
    fun pickLayerColor(layerId: String, at: RetouchPoint, onPicked: (Int) -> Unit) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val layer = ready.document.state.layers.find(layerId) ?: return
        val spot = toLayerPoint(ready, layer, at)
        viewModelScope.launch {
            _layerBusy.value = true
            try {
                val base = retouchPreview?.latest ?: ready.preview
                val argb = try {
                    layersPreview.colorAt(base, layer, spot.x.coerceIn(0f, 1f), spot.y.coerceIn(0f, 1f))
                } catch (_: OutOfMemoryError) {
                    null
                }
                if (argb == null) _layerMessage.value = LayerMessage.PICK_FAILED else onPicked(argb)
            } finally {
                _layerBusy.value = false
            }
        }
    }

    private fun addMaskStep(layerId: String, op: MaskOp) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        if (!ready.document.state.layers.canAddMaskOp(layerId, op)) {
            _layerMessage.value = LayerMessage.MASK_FULL
            return
        }
        onAction(EditAction.AddMaskOp(layerId, op))
    }

    /** The pixel size of a layer's own picture; a copy of the photo has the photo's. */
    private fun layerSize(ready: EditorUiState.Ready, layer: Layer): Pair<Int, Int> = when (val source = layer.source) {
        is LayerSource.Image -> source.width to source.height
        LayerSource.BaseCopy -> ready.preview.width to ready.preview.height
    }

    /** A position on the picture as the person sees it, as a position on [layer]'s own picture. */
    private fun toLayerPoint(ready: EditorUiState.Ready, layer: Layer, seen: RetouchPoint): MaskPoint {
        val upright = NormalizedGeometry.toUpright(ready.document.state.orientation, seen.x, seen.y)
        val (srcWidth, srcHeight) = layerSize(ready, layer)
        return LayerGeometry.toLayer(
            layer.transform, ready.preview.width, ready.preview.height, srcWidth, srcHeight, upright.x, upright.y,
        )
    }

    /** Copies a `.cube` file into the app and reports it through [onImported]; failures go to [lutMessage]. */
    fun importLut(uri: Uri, onImported: (LutInfo) -> Unit) {
        viewModelScope.launch {
            when (val result = luts.import(uri)) {
                is LutImportResult.Imported -> {
                    _lutList.value = lutChoices()
                    _lutMessage.value = null
                    onImported(result.info)
                }
                is LutImportResult.Invalid -> _lutMessage.value = LutMessage.Invalid(result.reason)
                LutImportResult.Unreadable -> _lutMessage.value = LutMessage.Unreadable
                LutImportResult.TooLarge -> _lutMessage.value = LutMessage.TooLarge
            }
        }
    }

    /** Uses the look-up table [id] for this edit, keeping the strength already chosen; null removes it. */
    fun selectLut(id: String?) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val grading = ready.document.effectiveGrading
        val next = id?.let { LutSelection(it, grading.lut?.strength ?: LutSelection.DEFAULT_STRENGTH) }
        onAction(EditAction.SetGrading(grading.copy(lut = next)))
    }

    /** Deletes an imported table; the edit stops using it first so nothing is left pointing at it. */
    fun removeLut(id: String) {
        val ready = _state.value as? EditorUiState.Ready
        val grading = ready?.document?.effectiveGrading
        if (grading?.lut?.id == id) onAction(EditAction.SetGrading(grading.copy(lut = null)))
        luts.remove(id)
        _lutList.value = lutChoices()
    }

    fun setLutCategory(id: String, category: LutCategory) {
        luts.setCategory(id, category)
        _lutList.value = lutChoices()
    }

    fun dismissLutMessage() {
        _lutMessage.value = null
    }

    private fun lutChoices(): List<LutInfo> =
        BuiltInLuts.ids.map { LutInfo(it, it, builtIn = true) } + luts.imported()

    fun openExport() {
        val ready = _state.value as? EditorUiState.Ready ?: return
        if (_export.value is ExportUiState.Running) return
        _export.value = ExportUiState.Configuring(
            exporter.plannedSize(ready.info, ready.document.state),
        )
    }

    fun updateExportSettings(settings: ExportSettings) {
        _exportSettings.value = settings
    }

    fun closeExport() {
        if (_export.value !is ExportUiState.Running) _export.value = ExportUiState.Hidden
    }

    fun startExport() {
        val ready = _state.value as? EditorUiState.Ready ?: return
        if (_export.value !is ExportUiState.Configuring) return
        _export.value = ExportUiState.Running(ExportStep.DECODING)
        viewModelScope.launch {
            _export.value = try {
                ExportUiState.Done(
                    exporter.export(
                        uri = uri,
                        info = ready.info,
                        state = ready.document.state,
                        settings = _exportSettings.value,
                        onStep = { _export.value = ExportUiState.Running(it) },
                    ),
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: ExportOutOfMemoryException) {
                ExportUiState.Failed(outOfMemory = true)
            } catch (_: Exception) {
                // Full storage, revoked access, vendor MediaStore quirks.
                ExportUiState.Failed(outOfMemory = false)
            }
        }
    }

    /** Saves only the parameters; the photo itself is never rewritten. */
    private fun persist(info: SourceInfo, state: EditState) {
        if (state.isOriginal) {
            sessions.remove(uriText)
        } else {
            sessions.save(
                EditSession(uriText, info.displayName, state, System.currentTimeMillis()),
            )
        }
    }

    // The preview bitmap is left to the garbage collector on purpose: recycling it
    // while Compose may still draw the closing screen would crash.

    companion object {
        const val URI_ARGUMENT = "uri"

        /** The face pass has no brush; a step still carries a valid radius. */
        private const val FACE_OP_RADIUS = 0.05f

        /** The long side of the pictures in the layer list. */
        private const val THUMBNAIL_EDGE = 160

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PhotoEditorApp
                EditorViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    decoder = app.container.photoDecoder,
                    exporter = app.container.imageExporter,
                    sessions = app.container.sessionStore,
                    luts = app.container.lutStore,
                    layerAssets = app.container.layerAssets,
                    basePhotos = app.container.basePhotos,
                    memory = app.container.deviceMemory,
                )
            }
        }
    }
}
