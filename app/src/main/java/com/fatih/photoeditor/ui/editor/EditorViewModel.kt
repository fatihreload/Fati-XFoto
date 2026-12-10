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
import com.fatih.photoeditor.domain.model.Adjustments
import com.fatih.photoeditor.domain.model.EditState
import com.fatih.photoeditor.domain.session.EditSession
import com.fatih.photoeditor.engine.PhotoDecoder
import com.fatih.photoeditor.engine.PreviewAdjuster
import com.fatih.photoeditor.engine.PreviewQuality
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
    ) : EditorUiState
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

    private data class RenderRequest(val adjustments: Adjustments, val live: Boolean)

    private val renderRequests = MutableStateFlow<RenderRequest?>(null)
    private var adjuster: PreviewAdjuster? = null

    init {
        load()
        // collectLatest drops an unfinished render as soon as a newer request arrives,
        // so a fast slider drag never queues up stale work.
        viewModelScope.launch {
            renderRequests.filterNotNull().collectLatest { renderAdjusted(it) }
        }
    }

    fun load() {
        adjuster = null
        renderRequests.value = null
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
                adjuster = PreviewAdjuster(result.preview)
                _state.value = result
                // A resumed edit comes back with its sliders already set.
                val saved = result.document.effectiveAdjustments
                if (!saved.isNone) renderRequests.value = RenderRequest(saved, live = false)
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

        // Re-render when the sliders moved, or when a drag ended (full quality follows).
        val adjustments = next.effectiveAdjustments
        val live = next.adjustDraft != null
        if (adjustments != before.effectiveAdjustments || live != (before.adjustDraft != null)) {
            renderRequests.value = RenderRequest(adjustments, live)
        }
    }

    private suspend fun renderAdjusted(request: RenderRequest) {
        val ready = _state.value as? EditorUiState.Ready ?: return
        val engine = adjuster ?: return
        if (request.adjustments.isNone) {
            publish(ready.preview, warning = false)
            return
        }
        try {
            val quality = if (request.live) PreviewQuality.LIVE else PreviewQuality.FULL
            publish(engine.render(request.adjustments, quality), warning = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: OutOfMemoryError) {
            // Show the untouched picture and say so; the export is unaffected.
            publish(ready.preview, warning = true)
        }
    }

    private fun publish(bitmap: Bitmap, warning: Boolean) {
        _state.update { current ->
            if (current is EditorUiState.Ready) {
                current.copy(
                    display = bitmap,
                    displayVersion = current.displayVersion + 1,
                    previewWarning = warning,
                )
            } else {
                current
            }
        }
        // No suspension point between the render and here: a cancelled render never gets
        // this far, so the adjuster only ever hears about what the screen really shows.
        adjuster?.markShown(bitmap)
    }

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

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PhotoEditorApp
                EditorViewModel(
                    savedStateHandle = createSavedStateHandle(),
                    decoder = app.container.photoDecoder,
                    exporter = app.container.imageExporter,
                    sessions = app.container.sessionStore,
                )
            }
        }
    }
}
