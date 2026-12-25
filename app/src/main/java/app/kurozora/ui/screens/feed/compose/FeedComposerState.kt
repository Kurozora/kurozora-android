package app.kurozora.ui.screens.feed.compose

import app.kurozora.ui.screens.feed.ComposerMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kurozorakit.data.models.feed.message.FeedMessage

/**
 * Asks the shell to open the full-screen composer. [id] tells two requests apart, so reopening
 * for the same message starts fresh while a rotation keeps what was typed.
 */
data class FeedComposerRequest(
    val mode: ComposerMode,
    val target: FeedMessage? = null,
    val id: Long,
)

/** What the composer did, for the screens that show feed messages. */
sealed interface FeedComposerResult {

    /** A new post, reply or quote. [created] is what the server returned. */
    data class Posted(
        val mode: ComposerMode,
        val target: FeedMessage?,
        val created: List<FeedMessage>,
    ) : FeedComposerResult

    data class Edited(
        val messageId: String,
        val content: String,
        val isNSFW: Boolean,
        val isSpoiler: Boolean,
    ) : FeedComposerResult
}

/**
 * Carries [FeedComposerResult]s from the composer, which the shell hosts, to the feed lists.
 * Results are not replayed: a list that is not alive refreshes from the server when it next loads.
 */
class FeedComposerEvents {
    private val _results = MutableSharedFlow<FeedComposerResult>(extraBufferCapacity = 16)
    val results: SharedFlow<FeedComposerResult> = _results.asSharedFlow()

    fun emit(result: FeedComposerResult) {
        _results.tryEmit(result)
    }
}

data class FeedComposerUiState(
    val request: FeedComposerRequest? = null,
    val text: String = "",
    val initialText: String = "",
    val isNSFW: Boolean = false,
    val isSpoiler: Boolean = false,
    val charCount: Int = 0,
    val charLimit: Int = FeedMessage.maxCharacterLimit,
    val isPosting: Boolean = false,
    val errorMessage: String? = null,
    /** Set when the server says the account is timed out, so the shell can explain it. */
    val timedOutErrorToken: Long = 0L,
    /** True once the post went through; the host then closes the composer. */
    val isFinished: Boolean = false,
    /** Said in a banner once the composer closes after a successful post or edit. */
    val successMessage: String? = null,
) {
    val mode: ComposerMode get() = request?.mode ?: ComposerMode.NEW_MESSAGE
    val target: FeedMessage? get() = request?.target

    val remaining: Int get() = charLimit - charCount
    val isOverLimit: Boolean get() = charCount > charLimit

    /** Closing now would lose something the user typed. */
    val hasChanges: Boolean get() = text != initialText

    val canPost: Boolean
        get() = request != null && text.isNotBlank() && !isOverLimit && !isPosting && !isFinished
}
