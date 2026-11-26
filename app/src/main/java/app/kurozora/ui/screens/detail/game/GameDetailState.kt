package app.kurozora.ui.screens.detail.game

import app.kurozora.ui.screens.detail.DetailData

sealed class GameDetailState {
    data object Loading : GameDetailState()
    data class Success(val detail: DetailData) : GameDetailState()
    data class Error(val message: String, val isOffline: Boolean = false) : GameDetailState()
}
