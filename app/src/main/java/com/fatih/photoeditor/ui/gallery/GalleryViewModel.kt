package com.fatih.photoeditor.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fatih.photoeditor.PhotoEditorApp
import com.fatih.photoeditor.data.Album
import com.fatih.photoeditor.data.MediaRepository
import com.fatih.photoeditor.data.PhotoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface GalleryUiState {
    data object Loading : GalleryUiState
    data object Failed : GalleryUiState
    data class Ready(val photos: List<PhotoItem>, val albums: List<Album>) : GalleryUiState
}

class GalleryViewModel(private val repository: MediaRepository) : ViewModel() {

    private val _state = MutableStateFlow<GalleryUiState>(GalleryUiState.Loading)
    val state: StateFlow<GalleryUiState> = _state.asStateFlow()

    private var loading: Job? = null

    /** Safe to call on every resume; the old list stays visible while reloading. */
    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            _state.value = try {
                val photos = repository.loadPhotos()
                GalleryUiState.Ready(photos, repository.albumsOf(photos))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Providers differ per vendor; any failure becomes a retry screen.
                GalleryUiState.Failed
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PhotoEditorApp
                GalleryViewModel(app.container.mediaRepository)
            }
        }
    }
}
