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
import com.fatih.photoeditor.data.EditSessionStore
import com.fatih.photoeditor.domain.editor.EditAction
import com.fatih.photoeditor.domain.editor.EditorDocument
import com.fatih.photoeditor.domain.export.ExportSettings
import com.fatih.photoeditor.data.LutImportResult
import com.fatih.photoeditor.data.LutInfo
import com.fatih.photoeditor.data.LutStore
import com.fatih.photoeditor.domain.adjust.RenderSpec
import com.fatih.photoeditor.domain.lut.BuiltInLuts
import com.fatih.photoeditor.domain.model.CropRect
import com.fatih.photoeditor.domain.geometry.NormalizedGeometry
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.model.LutSelection
import com.fatih.photoeditor.domain.model.Orientation
import com.fatih.photoeditor.domain.model.RetouchOp
import com.fatih.photoeditor.domain.model.RetouchPoint
import com.fatih.photoeditor.domain.model.RetouchTool
import com.fatih.photoeditor.domain.retouch.HealSourceFinder
import com.fatih.photoeditor.domain.retouch.StrokeSimplifier
import com.fatih.photoeditor.domain.session.EditSession
import com.fatih.photoeditor.engine.BitmapSurface
import com.fatih.photoeditor.engine.FaceFinder
import com.fatih.photoeditor.engine.FilterThumbnailBuilder
import com.fatih.photoeditor.engine.FilterThumbnails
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

sealed interface ExportUiState {
    data object Hidden : ExportUiState
    data class Configuring(val size: ExportSize) : ExportUiState
    data class Running(val step: ExportStep) : ExportUiState
    data class Done(val result: ExportResult) : ExportUiState
    data class Failed(val outOfMemory: Boolean) : ExportUiState
}

class EditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val decoder: PhotoDecoder,
    private val exporter: ImageExporter,
    private val sessions: EditSessionStore,
    private val luts: LutStore,
) : ViewModel() {

    // Navigation normally hands the argument over already decoded. If a version of the
    // library ever delivers it still percent-encoded ("content%3A%2F%2F..."), decode it
    // here instead of failing to open every photo.
    private val uriText: String = checkNotNull(savedStateHandle.get<String>(URI_ARGUMENT)).let {
        if ("://" in it) it else Uri.decode(it)
    }
    private val uri: Uri = Uri.parse(uriText)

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
     */
    private data class RenderRequest(val key: EditState, val live: Boolean)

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
        val next = before.reduce(action)
        _state.value = ready.copy(document = next)
        if (next.state != before.state) persist(ready.info, next.state)

        // Re-render when a control moved, or when a drag ended (full quality follows).
        val key = RenderSpec.previewKey(next.effectiveState)
        val live = next.isDragging
        if (key != RenderSpec.previewKey(before.effectiveState) || live != before.isDragging) {
            renderRequests.value = RenderRequest(key, live)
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
            if (spec.isIdentity) {
                publish(source, warning = false, lutMissing = spec.lutMissing)
                return
            }
            val quality = if (request.live) PreviewQuality.LIVE else PreviewQuality.FULL
            publish(adjusterFor(source).render(spec, quality), warning = false, lutMissing = spec.lutMissing)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: OutOfMemoryError) {
            // Show the untouched picture and say so; the export is unaffected.
            publish(ready.preview, warning = true, lutMissing = false)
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

    private fun publish(bitmap: Bitmap, warning: Boolean, lutMissing: Boolean) {
        _state.update { current ->
            if (current is EditorUiState.Ready) {
                current.copy(
                    display = bitmap,
                    displayVersion = current.displayVersion + 1,
                    previewWarning = warning,
                    lutMissing = lutMissing,
                )
            } else {
                current
            }
        }
        // No suspension point between the render and here: a cancelled render never gets
        // this far, so the adjuster only ever hears about what the screen really shows.
        adjuster?.markShown(bitmap)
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

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PhotoEditorApp
                EditorViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    decoder = app.container.photoDecoder,
                    exporter = app.container.imageExporter,
                    sessions = app.container.sessionStore,
                    luts = app.container.lutStore,
                )
            }
        }
    }
}
