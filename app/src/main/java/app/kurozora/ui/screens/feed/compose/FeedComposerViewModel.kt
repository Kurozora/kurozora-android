package app.kurozora.ui.screens.feed.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.feed.markdown.FeedCharCounter
import app.kurozora.core.i18n.AppStrings
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.util.displayContent
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.screens.feed.ComposerMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageRequest
import kurozorakit.shared.Result
import kurozorakit.shared.isAccountTimedOut

/**
 * The full-screen composer: new posts, replies, quotes and edits.
 *
 * It sends the message itself and reports the outcome through [FeedComposerEvents], so the
 * screens that list messages update without sending anything again.
 */
class FeedComposerViewModel(
    private val kurozoraKit: KurozoraKit,
    private val events: FeedComposerEvents,
    private val accountManager: AccountManager? = null,
    private val strings: AppStrings = AppStrings.ResourceIds,
    private val charLimit: () -> Int = { FeedMessage.maxCharacterLimit },
) : ViewModel() {

    private val _state = MutableStateFlow(FeedComposerUiState(charLimit = charLimit()))
    val state: StateFlow<FeedComposerUiState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    /** Starts composing for [request]; does nothing if it is already the one open. */
    fun open(request: FeedComposerRequest) {
        if (_state.value.request?.id == request.id) return
        val target = request.target
        val isEdit = request.mode == ComposerMode.EDIT && target != null
        val text = if (isEdit) target?.displayContent().orEmpty() else ""
        _state.value = FeedComposerUiState(
            request = request,
            text = text,
            initialText = text,
            isNSFW = isEdit && target?.attributes?.isNSFW == true,
            isSpoiler = isEdit && target?.attributes?.isSpoiler == true,
            charCount = FeedCharCounter.count(text),
            charLimit = charLimit(),
        )
    }

    fun updateText(text: String) {
        _state.update { it.copy(text = text, charCount = FeedCharCounter.count(text), errorMessage = null) }
    }

    fun toggleNSFW() {
        _state.update { it.copy(isNSFW = !it.isNSFW) }
    }

    fun toggleSpoiler() {
        _state.update { it.copy(isSpoiler = !it.isSpoiler) }
    }

    fun consumeTimedOutError() {
        _state.update { it.copy(timedOutErrorToken = 0L) }
    }

    /** Forgets the closed composer, so the next request starts empty. */
    fun reset() {
        _state.value = FeedComposerUiState(charLimit = charLimit())
    }

    fun post() {
        val current = _state.value
        val request = current.request ?: return
        if (!current.canPost) return
        if (!hasSession()) {
            _state.update { it.copy(errorMessage = strings.get(R.string.error_sign_in_to_post)) }
            return
        }

        val text = current.text.trim()
        val target = request.target
        _state.update { it.copy(isPosting = true, errorMessage = null) }

        viewModelScope.launch {
            val result = if (request.mode == ComposerMode.EDIT && target != null) {
                edit(target, text, current)
            } else {
                publish(request.mode, target, text, current)
            }
            when (result) {
                is Result.Success -> {
                    events.emit(result.data)
                    val success = strings.get(
                        when (request.mode) {
                            ComposerMode.EDIT -> R.string.feed_composer_updated
                            ComposerMode.REPLY -> R.string.feed_composer_reply_posted
                            ComposerMode.QUOTE -> R.string.feed_composer_quote_posted
                            else -> R.string.feed_composer_posted
                        }
                    )
                    _state.update { it.copy(isPosting = false, isFinished = true, successMessage = success) }
                }
                is Result.Error -> _state.update {
                    it.copy(
                        isPosting = false,
                        errorMessage = ErrorMessageProvider.getDetailedMessage(result.error),
                        timedOutErrorToken = if (result.error.isAccountTimedOut) System.nanoTime() else it.timedOutErrorToken,
                    )
                }
            }
        }
    }

    private suspend fun edit(
        target: FeedMessage,
        text: String,
        current: FeedComposerUiState,
    ): Result<FeedComposerResult> {
        val request = FeedMessageRequest(content = text, isNSFW = current.isNSFW, isSpoiler = current.isSpoiler)
        return when (val response = kurozoraKit.feed().updateFeedMessage(target.id, request)) {
            is Result.Success -> {
                val updated = response.data.data
                Result.Success(
                    FeedComposerResult.Edited(
                        messageId = target.id,
                        content = updated.content?.takeIf { it.isNotBlank() } ?: text,
                        isNSFW = updated.isNSFW ?: current.isNSFW,
                        isSpoiler = updated.isSpoiler ?: current.isSpoiler,
                    )
                )
            }
            is Result.Error -> response
        }
    }

    private suspend fun publish(
        mode: ComposerMode,
        target: FeedMessage?,
        text: String,
        current: FeedComposerUiState,
    ): Result<FeedComposerResult> {
        val isReply = mode == ComposerMode.REPLY && target != null
        val isReShare = mode == ComposerMode.QUOTE && target != null
        val hasParent = isReply || isReShare
        val request = FeedMessageRequest(
            content = text,
            parentIdentity = if (hasParent) target?.id else null,
            isReply = if (hasParent) isReply else null,
            isReShare = if (hasParent) isReShare else null,
            isNSFW = current.isNSFW,
            isSpoiler = current.isSpoiler,
        )
        return when (val response = kurozoraKit.feed().postFeedMessage(request)) {
            is Result.Success -> Result.Success(
                FeedComposerResult.Posted(
                    mode = if (hasParent) mode else ComposerMode.NEW_MESSAGE,
                    target = target.takeIf { hasParent },
                    created = response.data.data,
                )
            )
            is Result.Error -> response
        }
    }
}
