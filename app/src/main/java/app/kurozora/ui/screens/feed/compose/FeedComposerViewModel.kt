package app.kurozora.ui.screens.feed.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.feed.editing.ComposerFormat
import app.kurozora.core.feed.editing.ComposerInput
import app.kurozora.core.feed.editing.ComposerLink
import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.editing.EditHistory
import app.kurozora.core.feed.editing.MarkdownEditOps
import app.kurozora.core.feed.glyphs.FeedGlyph
import app.kurozora.core.feed.ComposerCapabilities
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.media.ComposerMediaRules
import app.kurozora.core.feed.poll.PollDraft
import app.kurozora.core.feed.mentions.MentionCandidate
import app.kurozora.core.feed.mentions.MentionInsertion
import app.kurozora.core.feed.mentions.MentionSource
import app.kurozora.core.feed.mentions.MentionTriggerDetector
import app.kurozora.core.feed.mentions.MentionTriggerKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import app.kurozora.core.feed.glyphs.RecentGlyphStore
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
    private val recentGlyphStore: RecentGlyphStore? = null,
    private val capabilities: ComposerCapabilities = ComposerCapabilities.Current,
    private val mentionSource: MentionSource? = null,
    private val mentionDebounceMs: Long = 250L,
) : ViewModel() {

    private var mentionJob: Job? = null

    /** Where the suggestions were closed by hand, so they stay closed while that tag is typed. */
    private var dismissedMentionStart: Int? = null

    /** The last keyboard height seen, in pixels, so the panel opens at the keyboard's size. */
    var keyboardHeightPx: Int = 0

    private val _state = MutableStateFlow(FeedComposerUiState(charLimit = charLimit()))
    private val history = EditHistory()
    val state: StateFlow<FeedComposerUiState> = _state.asStateFlow()

    private fun hasSession(): Boolean =
        kurozoraKit.mockState != null || !accountManager?.activeAccount?.value?.token.isNullOrBlank()

    /** Starts composing for [request]; does nothing if it is already the one open. */
    fun open(request: FeedComposerRequest) {
        if (_state.value.request?.id == request.id) return
        val target = request.target
        val isEdit = request.mode == ComposerMode.EDIT && target != null
        val text = if (isEdit) target?.displayContent().orEmpty() else ""
        history.clear()
        cancelMentions()
        dismissedMentionStart = null
        _state.value = FeedComposerUiState(
            request = request,
            value = ComposerText(text),
            initialText = text,
            isNSFW = isEdit && target?.attributes?.isNSFW == true,
            isSpoiler = isEdit && target?.attributes?.isSpoiler == true,
            charCount = FeedCharCounter.count(text),
            charLimit = charLimit(),
            recentGlyphs = recentGlyphStore?.recent().orEmpty(),
            imagesSupported = capabilities.images,
            pollsSupported = capabilities.polls,
            mentionsSupported = capabilities.mentions,
        )
    }

    /** Puts [candidate] in place of the tag being typed, as `@slug ` or `[[slug]] `. */
    fun pickMention(candidate: MentionCandidate) {
        val current = _state.value
        val trigger = current.mentionTrigger ?: return
        cancelMentions()
        _state.update { it.copy(mentions = MentionInsertion.remember(it.mentions, trigger, candidate)) }
        commit(current.value, MentionInsertion.insert(current.value, trigger, candidate))
    }

    /** Enter or Tab on a hardware keyboard; false when there is nothing to pick. */
    fun pickActiveMention(): Boolean {
        val current = _state.value
        if (current.mentionTrigger == null) return false
        val candidate = current.mentionCandidates.getOrNull(current.mentionActiveIndex) ?: return false
        pickMention(candidate)
        return true
    }

    /** The arrow keys, wrapping around as on the web; false when no suggestions show. */
    fun moveMentionSelection(delta: Int): Boolean {
        val current = _state.value
        val count = current.mentionCandidates.size
        if (current.mentionTrigger == null || count == 0) return false
        _state.update { it.copy(mentionActiveIndex = Math.floorMod(it.mentionActiveIndex + delta, count)) }
        return true
    }

    /** Hides the suggestions until another tag is started; false when none show. */
    fun dismissMentions(): Boolean {
        val trigger = _state.value.mentionTrigger ?: return false
        dismissedMentionStart = trigger.queryStart
        cancelMentions()
        return true
    }

    private fun cancelMentions() {
        mentionJob?.cancel()
        mentionJob = null
        _state.update {
            it.copy(mentionTrigger = null, mentionCandidates = emptyList(), isSearchingMentions = false, mentionError = null, mentionActiveIndex = 0)
        }
    }

    /** Follows the caret: opens, updates or closes the suggestions for the tag being typed. */
    private fun refreshMentions() {
        val source = mentionSource ?: return
        val current = _state.value
        val value = current.value
        val trigger = if (current.isPreviewing || value.start != value.end) {
            null
        } else {
            // Hashtags have no search in the API, so they get no suggestions.
            MentionTriggerDetector.detect(value.text, value.end)?.takeIf { it.kind != MentionTriggerKind.Hashtag }
        }
        if (trigger == null) {
            dismissedMentionStart = null
            if (current.mentionTrigger != null) cancelMentions()
            return
        }
        if (trigger.queryStart == dismissedMentionStart || trigger == current.mentionTrigger) return
        dismissedMentionStart = null
        val sameTag = current.mentionTrigger?.let { it.kind == trigger.kind && it.queryStart == trigger.queryStart } == true
        _state.update {
            it.copy(
                mentionTrigger = trigger,
                // Keeps the last results while the next ones load, so the list does not flicker.
                mentionCandidates = if (sameTag) it.mentionCandidates else emptyList(),
                mentionActiveIndex = 0,
                isSearchingMentions = true,
                mentionError = null,
            )
        }
        mentionJob?.cancel()
        mentionJob = viewModelScope.launch {
            delay(mentionDebounceMs)
            val result = source.search(trigger.kind, trigger.query)
            if (_state.value.mentionTrigger != trigger) return@launch
            _state.update {
                when (result) {
                    is Result.Success -> it.copy(mentionCandidates = result.data, isSearchingMentions = false)
                    is Result.Error -> it.copy(
                        mentionCandidates = emptyList(),
                        isSearchingMentions = false,
                        mentionError = ErrorMessageProvider.getDetailedMessage(result.error),
                    )
                }
            }
        }
    }

    /** Adds an empty poll, as kurozora.app does, or removes the one being written. */
    fun togglePoll() {
        _state.update {
            when {
                it.poll != null -> it.copy(poll = null)
                it.canAddPoll -> it.copy(poll = PollDraft())
                else -> it
            }
        }
    }

    fun updatePollOption(index: Int, value: String) {
        _state.update { state ->
            val poll = state.poll ?: return@update state
            if (index !in poll.options.indices) return@update state
            state.copy(poll = poll.withOption(index, value))
        }
    }

    fun setPollDuration(minutes: Int) {
        _state.update { state ->
            val poll = state.poll ?: return@update state
            if (minutes !in PollDraft.DURATIONS_MINUTES) return@update state
            state.copy(poll = poll.withDuration(minutes))
        }
    }

    /** Attaches what the Photo Picker returned, up to the limit, and says if some did not fit. */
    fun addMedia(picked: List<ComposerMedia>) {
        if (picked.isEmpty() || !_state.value.canAttachMedia) return
        val result = ComposerMediaRules.add(_state.value.media, picked)
        _state.update {
            it.copy(
                media = result.media,
                mediaNotice = if (result.dropped > 0) {
                    strings.get(R.string.feed_composer_media_limit, ComposerMediaRules.MAX_ATTACHMENTS)
                } else {
                    null
                },
            )
        }
    }

    fun removeMedia(uri: String) {
        _state.update {
            it.copy(
                media = ComposerMediaRules.remove(it.media, uri),
                mediaNotice = null,
                altTextUri = it.altTextUri.takeUnless { open -> open == uri },
            )
        }
    }

    fun openAltText(uri: String) {
        if (_state.value.media.none { it.uri == uri }) return
        _state.update { it.copy(altTextUri = uri) }
    }

    fun dismissAltText() {
        _state.update { it.copy(altTextUri = null) }
    }

    fun saveAltText(uri: String, altText: String) {
        _state.update { it.copy(media = ComposerMediaRules.withAltText(it.media, uri, altText), altTextUri = null) }
    }

    /** Replaces the whole text, with the caret at its end. */
    fun updateText(text: String) {
        onEditorChange(ComposerText(text))
    }

    /** What the text field reports: typing, deleting, pasting or moving the caret. */
    fun onEditorChange(value: ComposerText) {
        val before = _state.value.value
        commit(before, ComposerInput.apply(before, value))
    }

    fun applyFormat(format: ComposerFormat) {
        val before = _state.value.value
        commit(before, format.apply(before) { column -> strings.get(R.string.feed_composer_table_column, column) })
    }

    fun undo() {
        val current = _state.value.value
        history.undo(current)?.let { set(it) }
    }

    fun redo() {
        val current = _state.value.value
        history.redo(current)?.let { set(it) }
    }

    fun toggleFormatBar() {
        _state.update { it.copy(isFormatBarVisible = !it.isFormatBarVisible) }
    }

    fun setPreviewing(previewing: Boolean) {
        _state.update { it.copy(isPreviewing = previewing, expressionTab = if (previewing) null else it.expressionTab) }
        refreshMentions()
    }

    fun openLinkDialog() {
        _state.update { it.copy(linkDraft = ComposerLinkDraft(label = it.value.selectedText)) }
    }

    fun dismissLinkDialog() {
        _state.update { it.copy(linkDraft = null) }
    }

    /** Inserts `[label](url)`; keeps the dialog open, marked invalid, if [url] is not a web address. */
    fun confirmLink(label: String, url: String) {
        val address = ComposerLink.normalize(url)
        if (address == null) {
            _state.update { it.copy(linkDraft = ComposerLinkDraft(label = label, isInvalid = true)) }
            return
        }
        val before = _state.value.value
        _state.update { it.copy(linkDraft = null) }
        commit(before, MarkdownEditOps.insertLink(before, address, label.trim()))
    }

    /** Shows [tab] in place of the keyboard, or hides the panel when null. */
    fun showExpressionPanel(tab: ExpressionTab?) {
        _state.update { it.copy(expressionTab = tab) }
    }

    /** Types [character] over the selection, as the keyboard would. */
    fun insertEmoji(character: String) {
        val before = _state.value.value
        commit(before, MarkdownEditOps.replaceSelection(before, character))
        rememberRecent(character)
    }

    /** Writes [glyph] as its `:token:`, which the feed shows as the image. */
    fun insertGlyph(glyph: FeedGlyph) {
        val before = _state.value.value
        commit(before, MarkdownEditOps.insertGlyph(before, glyph.token))
        rememberRecent(glyph.markdown)
    }

    /** Inserts an entry of [FeedComposerUiState.recentGlyphs] as it was first picked. */
    fun insertRecent(entry: String) {
        val before = _state.value.value
        commit(before, MarkdownEditOps.replaceSelection(before, entry))
        rememberRecent(entry)
    }

    private fun rememberRecent(entry: String) {
        val recent = recentGlyphStore?.record(entry) ?: return
        _state.update { it.copy(recentGlyphs = recent) }
    }

    private fun commit(before: ComposerText, after: ComposerText) {
        history.record(before, after)
        set(after)
    }

    private fun set(value: ComposerText) {
        _state.update {
            it.copy(
                value = value,
                charCount = if (value.text == it.text) it.charCount else FeedCharCounter.count(value.text),
                errorMessage = if (value.text == it.text) it.errorMessage else null,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
        refreshMentions()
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
        history.clear()
        mentionJob?.cancel()
        dismissedMentionStart = null
        _state.value = FeedComposerUiState(
            charLimit = charLimit(),
            imagesSupported = capabilities.images,
            pollsSupported = capabilities.polls,
            mentionsSupported = capabilities.mentions,
        )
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
