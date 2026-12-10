package com.fatih.photoeditor.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fatih.photoeditor.PhotoEditorApp
import com.fatih.photoeditor.data.EditSessionStore
import com.fatih.photoeditor.domain.session.EditSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(private val sessions: EditSessionStore) : ViewModel() {

    private val _recent = MutableStateFlow<List<EditSession>>(emptyList())
    val recent: StateFlow<List<EditSession>> = _recent.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _recent.value = withContext(Dispatchers.IO) { sessions.recent() }
        }
    }

    fun remove(session: EditSession) {
        sessions.forget(session.uri)
        _recent.value = _recent.value.filterNot { it.uri == session.uri }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as PhotoEditorApp
                HomeViewModel(app.container.sessionStore)
            }
        }
    }
}
