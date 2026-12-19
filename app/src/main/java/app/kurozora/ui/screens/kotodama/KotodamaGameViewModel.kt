package app.kurozora.ui.screens.kotodama

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KotodamaGameMode
import kurozorakit.data.models.kotodama.KotodamaGame
import kurozorakit.data.models.kotodama.KotodamaGameResponse
import kurozorakit.data.models.kotodama.KotodamaLeaderboardEntry
import kurozorakit.data.models.kotodama.KotodamaUserStats
import kurozorakit.shared.KurozoraError
import kurozorakit.shared.Result

/**
 * The puzzle a Kotodama game screen plays.
 */
sealed interface KotodamaPuzzle {
    /** Today's shared daily puzzle (`/kotodama/daily`). Requires an account. */
    data object Daily : KotodamaPuzzle

    /** A random practice puzzle (`/kotodama/unlimited`). Guests play with a guest token. */
    data object Unlimited : KotodamaPuzzle

    /** A past daily puzzle (`/kotodama/archive/{date}`). Requires Pro or Kurozora+. */
    data class Archive(val date: String) : KotodamaPuzzle

    /** The puzzle behind a shared versus seed (`/kotodama/versus/{seed}`). */
    data class Versus(val seed: String) : KotodamaPuzzle

    /** Whether this puzzle can only be played while signed in. */
    val requiresAccount: Boolean
        get() = this is Daily || this is Archive

    /** Stable key used to scope the screen's ViewModel. */
    val key: String
        get() = when (this) {
            Daily -> "daily"
            Unlimited -> "unlimited"
            is Archive -> "archive:$date"
            is Versus -> "versus:$seed"
        }
}

/**
 * UI state of a Kotodama game.
 *
 * @property pendingGuess Letters typed into the active row, uppercase.
 * @property message A server message (for example "Not in word list.") shown under the board.
 * @property messageRes A local message shown under the board, such as an incomplete guess.
 * @property shakeCount Incremented each time the active row should shake.
 * @property loadError The error that stopped the game from loading.
 */
data class KotodamaGameState(
    val puzzle: KotodamaPuzzle = KotodamaPuzzle.Unlimited,
    val isLoading: Boolean = true,
    val game: KotodamaGame? = null,
    val pendingGuess: String = "",
    val isSubmitting: Boolean = false,
    val isStartingNewWord: Boolean = false,
    val message: String? = null,
    @param:StringRes val messageRes: Int? = null,
    val shakeCount: Int = 0,
    val loadError: KurozoraError? = null,
    val stats: KotodamaUserStats? = null,
    val topEntries: List<KotodamaLeaderboardEntry> = emptyList(),
) {
    /** Board layout for the current game and pending letters, or `null` before the game loads. */
    val board: KotodamaBoardState?
        get() = game?.let { KotodamaBoardState.from(it, pendingGuess) }

    /** Whether the loaded game is over (won, lost or abandoned). */
    val isFinished: Boolean
        get() = game?.isFinished == true

    /** Whether this game counts towards the daily streak and leaderboard. */
    val isDaily: Boolean
        get() = game?.attributes?.mode == KotodamaGameMode.daily ||
            (game == null && puzzle == KotodamaPuzzle.Daily)
}

/**
 * Plays one Kotodama game: loads or resumes it, takes typed letters, submits guesses
 * (`POST /v1/kotodama/games/{id}/guess`) and starts a fresh word in Unlimited mode.
 *
 * Signed-out players send a persistent `X-Kurozora-Guest-Token` so the backend can tie the
 * guest game to this device (`KotodamaController::guestTokenForRequest`).
 */
class KotodamaGameViewModel(
    private val kurozoraKit: KurozoraKit,
    private val guestTokenStore: KotodamaGuestTokenStore,
) : ViewModel() {
    private val _state = MutableStateFlow(KotodamaGameState())
    val state: StateFlow<KotodamaGameState> = _state.asStateFlow()

    private var isAuthenticated: Boolean = false
    private var startedPuzzle: KotodamaPuzzle? = null

    private val guestToken: String?
        get() = if (isAuthenticated) null else guestTokenStore.getOrCreate()

    /**
     * Starts [puzzle] once; later calls with the same puzzle keep the game in progress.
     */
    fun start(puzzle: KotodamaPuzzle, isAuthenticated: Boolean) {
        if (startedPuzzle == puzzle && this.isAuthenticated == isAuthenticated) return
        this.isAuthenticated = isAuthenticated
        startedPuzzle = puzzle
        _state.value = KotodamaGameState(puzzle = puzzle, isLoading = true)
        load(puzzle)
    }

    /** Retries loading the current puzzle after an error. */
    fun retry() {
        val puzzle = startedPuzzle ?: return
        _state.update { it.copy(isLoading = true, loadError = null) }
        load(puzzle)
    }

    private fun load(puzzle: KotodamaPuzzle) {
        viewModelScope.launch {
            val kotodama = kurozoraKit.kotodama()
            val result: Result<KotodamaGameResponse> = when (puzzle) {
                KotodamaPuzzle.Daily -> kotodama.getDaily()
                KotodamaPuzzle.Unlimited -> kotodama.startUnlimited(guestToken)
                is KotodamaPuzzle.Archive -> kotodama.getArchivePuzzle(puzzle.date)
                is KotodamaPuzzle.Versus -> kotodama.joinVersus(puzzle.seed, guestToken)
            }

            when (result) {
                is Result.Success -> {
                    val game = result.data.game
                    _state.update {
                        it.copy(
                            isLoading = false,
                            game = game,
                            loadError = if (game == null) KurozoraError.NotFoundError("Kotodama game not found") else null,
                        )
                    }
                    if (game?.attributes?.mode == KotodamaGameMode.daily) {
                        refreshDailySections()
                    }
                }
                is Result.Error -> _state.update {
                    it.copy(isLoading = false, loadError = result.error)
                }
            }
        }
    }

    /** Appends [letter] to the active row when there is room. */
    fun typeLetter(letter: Char) {
        val current = _state.value
        val game = current.game ?: return
        if (current.isSubmitting || game.isFinished) return
        val upper = letter.uppercaseChar()
        if (upper !in 'A'..'Z') return
        if (current.pendingGuess.length >= game.wordLength) return
        _state.update { it.copy(pendingGuess = it.pendingGuess + upper, message = null, messageRes = null) }
    }

    /** Removes the last typed letter. */
    fun deleteLetter() {
        val current = _state.value
        if (current.isSubmitting || current.pendingGuess.isEmpty()) return
        _state.update { it.copy(pendingGuess = it.pendingGuess.dropLast(1), message = null, messageRes = null) }
    }

    /** Submits the typed letters as a guess. */
    fun submitGuess() {
        val current = _state.value
        val game = current.game ?: return
        if (current.isSubmitting || game.isFinished) return

        if (current.pendingGuess.length != game.wordLength) {
            _state.update {
                it.copy(
                    messageRes = R.string.kotodama_incomplete_guess,
                    message = null,
                    shakeCount = it.shakeCount + 1,
                )
            }
            return
        }

        val guess = current.pendingGuess.lowercase()
        _state.update { it.copy(isSubmitting = true, message = null, messageRes = null) }

        viewModelScope.launch {
            when (val result = kurozoraKit.kotodama().submitGuess(game.id, guess, guestToken)) {
                is Result.Success -> {
                    val updated = result.data.game
                    if (updated == null) {
                        _state.update { it.copy(isSubmitting = false) }
                        return@launch
                    }
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            game = updated,
                            pendingGuess = "",
                        )
                    }
                    if (updated.isFinished && updated.attributes.mode == KotodamaGameMode.daily) {
                        refreshDailySections()
                    }
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isSubmitting = false,
                        message = ErrorMessageProvider.getDetailedMessage(result.error),
                        shakeCount = it.shakeCount + 1,
                    )
                }
            }
        }
    }

    /** Starts a new random word after an Unlimited or Versus game ends. */
    fun startNewWord() {
        if (_state.value.isStartingNewWord) return
        _state.update { it.copy(isStartingNewWord = true, message = null, messageRes = null) }

        viewModelScope.launch {
            when (val result = kurozoraKit.kotodama().startUnlimited(guestToken)) {
                is Result.Success -> {
                    val game = result.data.game
                    startedPuzzle = KotodamaPuzzle.Unlimited
                    _state.update {
                        it.copy(
                            puzzle = KotodamaPuzzle.Unlimited,
                            isStartingNewWord = false,
                            game = game ?: it.game,
                            pendingGuess = "",
                        )
                    }
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isStartingNewWord = false,
                        message = ErrorMessageProvider.getDetailedMessage(result.error),
                    )
                }
            }
        }
    }

    private fun refreshDailySections() {
        if (!isAuthenticated) return
        viewModelScope.launch {
            val kotodama = kurozoraKit.kotodama()
            val statsCall = async { kotodama.getMyStats() }
            val leaderboardCall = async { kotodama.getDailyLeaderboard(limit = KotodamaHubViewModel.PEEK_LIMIT) }
            val stats = (statsCall.await() as? Result.Success)?.data?.stats
            val entries = (leaderboardCall.await() as? Result.Success)?.data?.data
            _state.update {
                it.copy(
                    stats = stats ?: it.stats,
                    topEntries = entries?.take(KotodamaHubViewModel.PEEK_LIMIT) ?: it.topEntries,
                )
            }
        }
    }
}
