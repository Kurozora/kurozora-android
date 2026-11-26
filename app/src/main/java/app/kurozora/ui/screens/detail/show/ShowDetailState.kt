package app.kurozora.ui.screens.detail.show

import app.kurozora.ui.screens.detail.DetailData

sealed class ShowDetailState {
    data object Loading : ShowDetailState()
    data class Success(val detail: DetailData) : ShowDetailState()
    data class Error(val message: String, val isOffline: Boolean = false) : ShowDetailState()
}
