package app.kurozora.ui.screens.detail.parentalguide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.detail.withImmutableVote
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideReportReason
import kurozorakit.data.models.parentalguide.ParentalGuideResponseData
import kurozorakit.data.models.parentalguide.request.ParentalGuideEntryRequest
import kurozorakit.shared.Result

sealed interface ParentsGuideUiState {
    data object Loading : ParentsGuideUiState
    data class Error(val message: String) : ParentsGuideUiState
    data class Success(
        val kind: KKLibrary.Kind,
        val entityId: String,
        val entityTitle: String,
        val tvRating: String,
        val parentalGuide: ParentalGuideResponseData,
        val revision: Long = 0L,
    ) : ParentsGuideUiState
}

/**
 * Standalone [ParentsGuideViewModel] serving `/anime/{id}/parents-guide`,
 * `/manga/{id}/parents-guide`, and `/games/{id}/parents-guide`.
 */
class ParentsGuideViewModel(
    private val kurozoraKit: KurozoraKit,
) : ViewModel() {
    private val _state = MutableStateFlow<ParentsGuideUiState>(ParentsGuideUiState.Loading)
    val state: StateFlow<ParentsGuideUiState> = _state.asStateFlow()

    fun load(
        kind: KKLibrary.Kind,
        entityId: String,
        initialTitle: String? = null,
        initialTvRating: String? = null,
        forceRefresh: Boolean = false,
    ) {
        val current = _state.value
        if (!forceRefresh && current is ParentsGuideUiState.Success &&
            current.kind == kind && current.entityId == entityId
        ) {
            return
        }

        viewModelScope.launch {
            _state.value = ParentsGuideUiState.Loading

            val pgDeferred = async { fetchParentalGuide(kind, entityId) }
            val needsEntityMeta = initialTitle.isNullOrBlank() || initialTvRating.isNullOrBlank()
            val metaDeferred = if (needsEntityMeta) {
                async { fetchEntityMeta(kind, entityId) }
            } else {
                null
            }

            val pgRes = pgDeferred.await()
            val fetchedMeta = metaDeferred?.await()

            val resolvedTitle = initialTitle?.takeIf { it.isNotBlank() }
                ?: fetchedMeta?.first?.takeIf { it.isNotBlank() }
                ?: when (kind) {
                    KKLibrary.Kind.SHOWS -> "Anime #$entityId"
                    KKLibrary.Kind.LITERATURES -> "Manga #$entityId"
                    KKLibrary.Kind.GAMES -> "Game #$entityId"
                }
            val resolvedRating = initialTvRating?.takeIf { it.isNotBlank() }
                ?: fetchedMeta?.second.orEmpty()

            when (pgRes) {
                is Result.Success -> {
                    _state.value = ParentsGuideUiState.Success(
                        kind = kind,
                        entityId = entityId,
                        entityTitle = resolvedTitle,
                        tvRating = resolvedRating,
                        parentalGuide = pgRes.data.data,
                    )
                }
                is Result.Error -> {
                    _state.value = ParentsGuideUiState.Error(ErrorMessageProvider.getMessage(pgRes.error))
                }
            }
        }
    }

    suspend fun voteEntry(entryId: String, targetVote: Boolean): String? {
        val current = _state.value as? ParentsGuideUiState.Success ?: return null
        val previousPg = current.parentalGuide
        val target = previousPg.entries.firstOrNull { it.id == entryId } ?: return null
        val updatedEntry = target.withImmutableVote(targetVote)
        val desiredVote = updatedEntry.attributes.isHelpful

        _state.update { state ->
            if (state is ParentsGuideUiState.Success &&
                state.kind == current.kind &&
                state.entityId == current.entityId
            ) {
                state.copy(
                    parentalGuide = state.parentalGuide.copy(
                        entries = state.parentalGuide.entries.map { e ->
                            if (e.id == entryId) updatedEntry else e
                        }
                    ),
                    revision = state.revision + 1L,
                )
            } else state
        }

        return when (val res = kurozoraKit.parentalGuide().voteEntry(entryId, desiredVote)) {
            is Result.Success -> null
            is Result.Error -> {
                _state.update { state ->
                    if (state is ParentsGuideUiState.Success &&
                        state.kind == current.kind &&
                        state.entityId == current.entityId
                    ) {
                        state.copy(
                            parentalGuide = previousPg,
                            revision = state.revision + 1L,
                        )
                    } else state
                }
                ErrorMessageProvider.getMessage(res.error)
            }
        }
    }

    suspend fun reportEntry(
        entryId: String,
        reason: ParentalGuideReportReason,
        details: String?,
    ): String? {
        return when (val res = kurozoraKit.parentalGuide().reportEntry(entryId, reason, details?.ifBlank { null })) {
            is Result.Success -> null
            is Result.Error -> ErrorMessageProvider.getMessage(res.error)
        }
    }

    suspend fun submitEntry(request: ParentalGuideEntryRequest): String? {
        val current = _state.value as? ParentsGuideUiState.Success ?: return "Parents Guide not loaded."
        val submitRes = when (current.kind) {
            KKLibrary.Kind.SHOWS -> kurozoraKit.parentalGuide().submitShowEntry(current.entityId, request)
            KKLibrary.Kind.LITERATURES -> kurozoraKit.parentalGuide().submitLiteratureEntry(current.entityId, request)
            KKLibrary.Kind.GAMES -> kurozoraKit.parentalGuide().submitGameEntry(current.entityId, request)
        }

        return when (submitRes) {
            is Result.Success -> {
                val refreshed = fetchParentalGuide(current.kind, current.entityId)
                if (refreshed is Result.Success) {
                    _state.update { state ->
                        if (state is ParentsGuideUiState.Success &&
                            state.kind == current.kind &&
                            state.entityId == current.entityId
                        ) {
                            state.copy(
                                parentalGuide = refreshed.data.data,
                                revision = state.revision + 1L,
                            )
                        } else state
                    }
                }
                null
            }
            is Result.Error -> ErrorMessageProvider.getMessage(submitRes.error)
        }
    }

    private suspend fun fetchParentalGuide(kind: KKLibrary.Kind, entityId: String) = when (kind) {
        KKLibrary.Kind.SHOWS -> kurozoraKit.parentalGuide().getShowParentalGuide(entityId)
        KKLibrary.Kind.LITERATURES -> kurozoraKit.parentalGuide().getLiteratureParentalGuide(entityId)
        KKLibrary.Kind.GAMES -> kurozoraKit.parentalGuide().getGameParentalGuide(entityId)
    }

    private suspend fun fetchEntityMeta(kind: KKLibrary.Kind, entityId: String): Pair<String, String>? {
        return when (kind) {
            KKLibrary.Kind.SHOWS -> {
                (kurozoraKit.show().getShow(entityId) as? Result.Success)
                    ?.data?.data?.firstOrNull()
                    ?.let { it.attributes.title to it.attributes.tvRating.name }
            }
            KKLibrary.Kind.LITERATURES -> {
                (kurozoraKit.literature().getLiterature(entityId) as? Result.Success)
                    ?.data?.data?.firstOrNull()
                    ?.let { it.attributes.title to it.attributes.tvRating.name }
            }
            KKLibrary.Kind.GAMES -> {
                (kurozoraKit.game().getGame(entityId) as? Result.Success)
                    ?.data?.data?.firstOrNull()
                    ?.let { it.attributes.title to it.attributes.tvRating.name }
            }
        }
    }
}
