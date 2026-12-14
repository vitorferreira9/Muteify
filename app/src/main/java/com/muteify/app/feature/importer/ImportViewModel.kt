package com.muteify.app.feature.importer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.muteify.app.R
import com.muteify.app.core.common.UiText
import com.muteify.app.core.common.runCatchingCancellable
import com.muteify.app.core.common.userMessage
import com.muteify.app.data.importer.ImportLinkParser
import com.muteify.app.data.importer.ImportedPlaylist
import com.muteify.app.data.importer.LinkImporter
import com.muteify.app.data.importer.UnsupportedLinkException
import com.muteify.app.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportUiState(
    val loading: Boolean = false,
    val preview: ImportedPlaylist? = null,
    val saving: Boolean = false,
    val error: UiText? = null,
    val savedPlaylistId: Long? = null,
)

class ImportViewModel(
    private val importer: LinkImporter,
    private val library: LibraryRepository,
    /** Turns the words saved with a playlist into text, in the app's current language. */
    private val resolve: (UiText) -> String,
) : ViewModel() {
    private val _state = MutableStateFlow(ImportUiState())
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    val link = TextFieldState()
    val name = TextFieldState()
    private var loadJob: Job? = null

    fun paste(text: String) {
        link.setTextAndPlaceCursorAtEnd(text.trim())
        load()
    }

    /** The paste button was tapped with nothing copied. */
    fun clipboardEmpty() = _state.update { it.copy(error = UiText.of(R.string.import_clipboard_empty)) }

    fun load() {
        val parsed = try {
            ImportLinkParser.parse(link.text.toString())
        } catch (e: UnsupportedLinkException) {
            _state.update { it.copy(error = e.text) }
            return
        }
        loadJob?.cancel()
        _state.update { it.copy(loading = true, error = null, preview = null) }
        loadJob = viewModelScope.launch {
            try {
                val playlist = importer.import(parsed)
                name.setTextAndPlaceCursorAtEnd(playlist.title.ifBlank { resolve(UiText.of(R.string.untitled)) }.take(NAME_MAX))
                _state.update { it.copy(loading = false, preview = playlist) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.userMessage(UiText.of(R.string.import_error_read))) }
            }
        }
    }

    fun reset() {
        loadJob?.cancel()
        link.clearText()
        name.clearText()
        _state.value = ImportUiState()
    }

    fun save() {
        val current = _state.value
        val preview = current.preview ?: return
        if (current.saving) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            runCatchingCancellable {
                library.saveImportedPlaylist(
                    name = name.text.toString().trim().ifBlank { preview.title }.ifBlank { resolve(UiText.of(R.string.untitled)) },
                    provider = preview.provider,
                    sourceUrl = preview.sourceUrl,
                    items = preview.tracks,
                    description = preview.owner?.let { resolve(UiText.of(R.string.import_description, preview.provider.label, it)) },
                    artworkUrl = preview.artworkUrl,
                    own = preview.shared,
                )
            }.onSuccess { id ->
                link.clearText()
                name.clearText()
                _state.value = ImportUiState(savedPlaylistId = id)
            }.onFailure {
                _state.update { it.copy(saving = false, error = UiText.of(R.string.import_error_save)) }
            }
        }
    }

    fun consumeSaved() = _state.update { it.copy(savedPlaylistId = null) }

    companion object {
        const val NAME_MAX = 80
    }
}
