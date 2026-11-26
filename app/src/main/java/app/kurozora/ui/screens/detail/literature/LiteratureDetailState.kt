package app.kurozora.ui.screens.detail.literature

import app.kurozora.ui.screens.detail.DetailData

sealed class LiteratureDetailState {
    data object Loading : LiteratureDetailState()
    data class Success(val detail: DetailData) : LiteratureDetailState()
    data class Error(val message: String, val isOffline: Boolean = false) : LiteratureDetailState()
}
