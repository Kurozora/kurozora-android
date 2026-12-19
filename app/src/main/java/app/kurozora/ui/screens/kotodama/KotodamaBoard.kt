package app.kurozora.ui.screens.kotodama

import kurozorakit.data.enums.KotodamaTileState
import kurozorakit.data.models.kotodama.KotodamaGame

/** Answer length used when the backend omits the word relationship (`Word::LENGTH`). */
const val KOTODAMA_WORD_LENGTH = 5

/** Guess count used when the backend omits `maxGuesses` (`Game::MAX_GUESSES`). */
const val KOTODAMA_MAX_GUESSES = 6

/**
 * A single cell of the Kotodama board.
 */
sealed interface KotodamaTile {
    /** A cell nothing has been typed into. */
    data object Empty : KotodamaTile

    /** A letter typed into the active row but not yet submitted. */
    data class Pending(val letter: Char) : KotodamaTile

    /** A submitted letter with the server's feedback. */
    data class Revealed(val letter: Char, val state: KotodamaTileState) : KotodamaTile
}

/**
 * Pure, JVM-testable layout of a Kotodama game: the board rows, the strongest feedback per
 * keyboard letter, and the row currently accepting input (mirrors iOS `KotodamaBoardState`).
 *
 * @property rows Board rows from the first guess to the last, always `maxGuesses` long.
 * @property keyboard Strongest feedback (`hit > present > miss`) received for each uppercase letter.
 * @property activeRowIndex The row accepting input, or `null` once the game is over.
 * @property wordLength Number of letters per row.
 */
data class KotodamaBoardState(
    val rows: List<List<KotodamaTile>>,
    val keyboard: Map<Char, KotodamaTileState>,
    val activeRowIndex: Int?,
    val wordLength: Int,
) {
    companion object {
        /** Lays out [game] with the [pendingGuess] letters typed but not yet submitted. */
        fun from(game: KotodamaGame, pendingGuess: String): KotodamaBoardState {
            val length = game.wordLength.coerceAtLeast(1)
            val maxGuesses = game.attributes.maxGuesses.takeIf { it > 0 } ?: KOTODAMA_MAX_GUESSES
            val submitted = game.attributes.guesses.sortedBy { it.position }.take(maxGuesses)

            val rows = ArrayList<List<KotodamaTile>>(maxGuesses)
            val keyboard = LinkedHashMap<Char, KotodamaTileState>()

            submitted.forEach { guess ->
                val letters = guess.guess.uppercase()
                val feedback = guess.tileStates
                rows += List(length) { index ->
                    val letter = letters.getOrNull(index)
                    val state = feedback.getOrNull(index)
                    if (letter == null || state == null) {
                        KotodamaTile.Empty
                    } else {
                        val existing = keyboard[letter]
                        if (existing == null || state.priority > existing.priority) {
                            keyboard[letter] = state
                        }
                        KotodamaTile.Revealed(letter, state)
                    }
                }
            }

            val activeRowIndex = if (game.isFinished || rows.size >= maxGuesses) null else rows.size
            val pending = pendingGuess.uppercase()

            while (rows.size < maxGuesses) {
                val isActive = rows.size == activeRowIndex
                rows += List(length) { index ->
                    val letter = pending.getOrNull(index)
                    if (isActive && letter != null) KotodamaTile.Pending(letter) else KotodamaTile.Empty
                }
            }

            return KotodamaBoardState(
                rows = rows,
                keyboard = keyboard,
                activeRowIndex = activeRowIndex,
                wordLength = length,
            )
        }
    }
}

/** QWERTY keyboard rows used by the on-screen Kotodama keyboard. */
val KotodamaKeyboardRows: List<String> = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")

/**
 * Formats a remaining duration in seconds as `HH:MM:SS` for the next-puzzle countdown.
 */
fun formatKotodamaCountdown(remainingSeconds: Long): String {
    val clamped = remainingSeconds.coerceAtLeast(0L)
    val hours = clamped / 3600
    val minutes = (clamped % 3600) / 60
    val seconds = clamped % 60
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}

/**
 * Maps a revealed subject identity's API `type` to its in-app route, or `null` when unknown.
 */
fun kotodamaSubjectRoute(type: String?, id: String?): String? {
    val cleanId = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when (type?.trim()?.lowercase()) {
        "shows", "anime" -> "/anime/$cleanId"
        "literatures", "manga" -> "/manga/$cleanId"
        "games" -> "/games/$cleanId"
        "characters" -> "/characters/$cleanId"
        "people", "persons" -> "/people/$cleanId"
        "studios" -> "/studios/$cleanId"
        "songs" -> "/songs/$cleanId"
        else -> null
    }
}

/**
 * Validates a Kotodama archive date path segment (`YYYY-MM-DD`), matching the API route constraint.
 */
fun isValidKotodamaDate(value: String?): Boolean =
    value != null && Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)
