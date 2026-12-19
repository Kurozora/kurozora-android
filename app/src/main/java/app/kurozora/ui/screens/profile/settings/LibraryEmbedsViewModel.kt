package app.kurozora.ui.screens.profile.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.library.embed.LibraryEmbed
import kurozorakit.data.models.library.embed.LibraryEmbedUpdate
import kurozorakit.shared.Result

data class LibraryEmbedsState(
    val embeds: List<LibraryEmbed> = emptyList(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    /** Embed IDs with a save or delete in flight. */
    val mutatingIds: Set<String> = emptySet(),
    val isCreating: Boolean = false,
    val errorMessage: String? = null,
    /** Error of the last create, save, or delete, shown as a banner. */
    val actionError: String? = null,
) {
    val canCreate: Boolean get() = embeds.size < LibraryEmbed.MAXIMUM_EMBEDS && !isCreating
}

/**
 * Manages the signed-in user's library embeds (`/settings/library/embeds`): lists them,
 * creates new ones (up to [LibraryEmbed.MAXIMUM_EMBEDS]), saves option changes, and deletes them.
 */
class LibraryEmbedsViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryEmbedsState())
    val state: StateFlow<LibraryEmbedsState> = _state.asStateFlow()

    fun load(force: Boolean = false) {
        val current = _state.value
        if (current.isLoading || (current.hasLoaded && !force)) return
        _state.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = kurozoraKit.user().getMyLibraryEmbeds()) {
                is Result.Success -> _state.update {
                    it.copy(embeds = res.data.data, isLoading = false, hasLoaded = true, errorMessage = null)
                }
                is Result.Error -> _state.update {
                    it.copy(isLoading = false, hasLoaded = true, errorMessage = ErrorMessageProvider.getMessage(res.error))
                }
            }
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    /** Creates an embed and returns it, or null when it failed. */
    suspend fun create(): LibraryEmbed? {
        if (!_state.value.canCreate) return null
        _state.update { it.copy(isCreating = true, actionError = null) }
        return when (val res = kurozoraKit.user().createLibraryEmbed()) {
            is Result.Success -> {
                val created = res.data.data.firstOrNull()
                _state.update { current ->
                    current.copy(
                        embeds = if (created == null) current.embeds else current.embeds.filterNot { it.id == created.id } + created,
                        isCreating = false,
                    )
                }
                created
            }
            is Result.Error -> {
                _state.update { it.copy(isCreating = false, actionError = ErrorMessageProvider.getMessage(res.error)) }
                null
            }
        }
    }

    /** Saves [update] to the embed; returns true when the server accepted it. */
    suspend fun save(embedId: String, update: LibraryEmbedUpdate): Boolean {
        if (embedId in _state.value.mutatingIds) return false
        _state.update { it.copy(mutatingIds = it.mutatingIds + embedId, actionError = null) }
        return when (val res = kurozoraKit.user().updateLibraryEmbed(embedId, update)) {
            is Result.Success -> {
                val saved = res.data.data.firstOrNull()
                _state.update { current ->
                    current.copy(
                        embeds = if (saved == null) current.embeds else current.embeds.map { if (it.id == embedId) saved else it },
                        mutatingIds = current.mutatingIds - embedId,
                    )
                }
                true
            }
            is Result.Error -> {
                _state.update {
                    it.copy(mutatingIds = it.mutatingIds - embedId, actionError = ErrorMessageProvider.getMessage(res.error))
                }
                false
            }
        }
    }

    /** Deletes the embed; returns true on success. */
    suspend fun delete(embedId: String): Boolean {
        if (embedId in _state.value.mutatingIds) return false
        _state.update { it.copy(mutatingIds = it.mutatingIds + embedId, actionError = null) }
        return when (val res = kurozoraKit.user().deleteLibraryEmbed(embedId)) {
            is Result.Success -> {
                _state.update { current ->
                    current.copy(
                        embeds = current.embeds.filterNot { it.id == embedId },
                        mutatingIds = current.mutatingIds - embedId,
                    )
                }
                true
            }
            is Result.Error -> {
                _state.update {
                    it.copy(mutatingIds = it.mutatingIds - embedId, actionError = ErrorMessageProvider.getMessage(res.error))
                }
                false
            }
        }
    }
}
