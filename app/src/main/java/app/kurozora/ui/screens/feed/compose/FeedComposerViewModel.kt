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
import app.kurozora.ui.components.messages.parseFeedMessageContent
import app.kurozora.ui.components.messages.isGifSharePageUrl
import app.kurozora.ui.components.messages.isAnimatedMediaUrl
import app.kurozora.core.feed.gifs.UnavailableGifSource
import app.kurozora.core.feed.gifs.GifSource
import app.kurozora.core.feed.gifs.GifPicker
import app.kurozora.core.feed.gifs.FeedGif
import app.kurozora.core.feed.gifs.FavoriteGifStore
import app.kurozora.core.feed.ComposerCapabilities
import app.kurozora.core.feed.contracts.FeedMediaUploadState
import app.kurozora.core.feed.contracts.FeedMediaUploader
import app.kurozora.core.feed.contracts.UnavailableFeedMediaUploader
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.media.ComposerMediaRules
import app.kurozora.core.feed.persistence.FeedLegacyPrefsMigrator
import app.kurozora.core.feed.persistence.RoomFeedSnapshotCache
import app.kurozora.core.feed.persistence.RoomFeedStoreMirror
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import app.kurozora.core.feed.poll.PollDraft
import app.kurozora.core.feed.mentions.MentionCandidate
import app.kurozora.core.feed.mentions.MentionInsertion
import app.kurozora.core.feed.mentions.MentionSource
import app.kurozora.core.feed.mentions.MentionTrigger
import app.kurozora.core.feed.mentions.MentionType
import app.kurozora.core.feed.mentions.MentionTriggerDetector
import app.kurozora.core.feed.mentions.MentionTriggerKind
import kotlinx.coroutines.Job
import app.kurozora.core.feed.drafts.DraftMention
import app.kurozora.core.feed.drafts.FeedDraft
import app.kurozora.core.feed.drafts.FeedDraftSlot
import app.kurozora.core.feed.drafts.FeedDraftStore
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
    private val draftStore: FeedDraftStore? = null,
    private val draftSaveDelayMs: Long = 400L,
    gifSource: GifSource = UnavailableGifSource,
    private val favoriteGifs: FavoriteGifStore? = null,
    private val readKeyboardHeightPx: () -> Int = { 0 },
    private val writeKeyboardHeightPx: (Int) -> Unit = {},
    private val mediaUploader: FeedMediaUploader = UnavailableFeedMediaUploader,
    private val roomStoreMirror: RoomFeedStoreMirror? = null,
    private val legacyPrefsMigrator: FeedLegacyPrefsMigrator? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    /** The GIF tab: search, trending, categories and favourites. */
    val gifs = GifPicker(gifSource, favoriteGifs, viewModelScope)

    private var draftJob: Job? = null
    private val uploadJobs = LinkedHashMap<String, Job>()

    /** Where this composer's draft lives, and the account it belongs to; null for edits. */
    private var draftSlot: String? = null
    private var draftScope: String? = null

    private var mentionJob: Job? = null

    /** Where the suggestions were closed by hand, so they stay closed while that tag is typed. */
    private var dismissedMentionStart: Int? = null

    /** Last keyboard height seen, persisted in device preferences so panel opens without jump. */
    var keyboardHeightPx: Int = readKeyboardHeightPx()
        set(value) {
            if (value > 0 && value != field) {
                field = value
                writeKeyboardHeightPx(value)
            }
        }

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
        if (draftJob?.isActive == true) saveDraftNow()
        draftSlot = draftStore?.let { slotFor(request) }
        draftScope = draftStore?.scope?.invoke()
        val draft = if (request.hasExplicitHandoff()) null else draftSlot?.let { draftStore?.get(it) }
        val resolvedText = when {
            request.prefillText != null -> request.prefillText
            draft != null -> draft.text
            else -> text
        }
        val selStart = (request.prefillSelectionStart ?: resolvedText.length).coerceIn(0, resolvedText.length)
        val selEnd = (request.prefillSelectionEnd ?: selStart).coerceIn(0, resolvedText.length)
        val resolvedPoll = when {
            request.openPollEditor -> PollDraft()
            draft != null -> draft.restoredPoll()
            else -> null
        }
        val resolvedIsNSFW = if (request.hasExplicitHandoff()) {
            request.prefillIsNSFW
        } else {
            draft?.isNSFW ?: (isEdit && target?.attributes?.isNSFW == true)
        }
        val resolvedIsSpoiler = if (request.hasExplicitHandoff()) {
            request.prefillIsSpoiler
        } else {
            draft?.isSpoiler ?: (isEdit && target?.attributes?.isSpoiler == true)
        }
        // Restored drafts set their own baseline so closing without edits never asks to discard.
        val baselineText = if (draft != null && !request.hasExplicitHandoff()) resolvedText else text
        val baselineIsNSFW = if (draft != null && !request.hasExplicitHandoff()) resolvedIsNSFW else (isEdit && target?.attributes?.isNSFW == true)
        val baselineIsSpoiler = if (draft != null && !request.hasExplicitHandoff()) resolvedIsSpoiler else (isEdit && target?.attributes?.isSpoiler == true)
        val baselinePoll = if (draft != null && !request.hasExplicitHandoff()) resolvedPoll else null

        _state.value = FeedComposerUiState(
            request = request,
            value = ComposerText(resolvedText, selStart, selEnd),
            initialText = baselineText,
            initialIsNSFW = baselineIsNSFW,
            initialIsSpoiler = baselineIsSpoiler,
            initialPoll = baselinePoll,
            isNSFW = resolvedIsNSFW,
            isSpoiler = resolvedIsSpoiler,
            poll = resolvedPoll,
            expressionTab = request.prefillExpressionTab,
            mentions = draft?.mentions?.map { it.toRef() }.orEmpty(),
            canSaveDraft = draftSlot != null,
            isDraftRestored = draft != null,
            charCount = FeedCharCounter.count(resolvedText),
            charLimit = charLimit(),
            recentGlyphs = recentGlyphStore?.recent().orEmpty(),
            imagesSupported = capabilities.images,
            pollsSupported = capabilities.polls,
            mentionsSupported = capabilities.mentions,
        )
        runRoomMigrationAndHydration()
    }

    private fun activeAccountId(): String =
        accountManager?.activeAccount?.value?.id?.takeIf { it.isNotBlank() }
            ?: RoomFeedSnapshotCache.GUEST_ACCOUNT_ID

    private fun runRoomMigrationAndHydration() {
        val migrator = legacyPrefsMigrator
        val mirror = roomStoreMirror
        if (migrator == null && mirror == null) return
        val accountId = activeAccountId()
        viewModelScope.launch(ioDispatcher) {
            runCatching { migrator?.migrateActiveScope(accountId) }
            if (mirror != null) {
                val roomRecents = runCatching { mirror.loadRecentGlyphs(accountId) }.getOrNull()
                if (!roomRecents.isNullOrEmpty()) {
                    _state.update { cur ->
                        if (cur.recentGlyphs.isEmpty()) cur.copy(recentGlyphs = roomRecents) else cur
                    }
                }
            }
        }
    }

    private fun FeedComposerRequest.hasExplicitHandoff(): Boolean =
        prefillText != null || prefillExpressionTab != null || openPollEditor

    private fun slotFor(request: FeedComposerRequest): String? {
        val targetId = request.target?.id
        return when {
            request.mode == ComposerMode.EDIT -> null
            request.mode == ComposerMode.REPLY && targetId != null -> FeedDraftSlot.reply(targetId)
            request.mode == ComposerMode.QUOTE && targetId != null -> FeedDraftSlot.quote(targetId)
            else -> FeedDraftSlot.NEW_POST
        }
    }

    private fun FeedDraft.restoredPoll(): PollDraft? {
        val options = pollOptions ?: return null
        return runCatching { PollDraft(options, pollDurationMinutes ?: PollDraft.DEFAULT_DURATION_MINUTES) }.getOrNull()
    }

    /** Saves the draft a moment after the last change, as the web saves on every change. */
    private fun scheduleDraftSave() {
        if (draftSlot == null) return
        draftJob?.cancel()
        draftJob = viewModelScope.launch {
            delay(draftSaveDelayMs)
            saveDraftNow()
        }
    }

    private fun saveDraftNow() {
        draftJob?.cancel()
        draftJob = null
        val store = draftStore ?: return
        val slot = draftSlot ?: return
        // Another account is active now: its drafts are not this one's to write.
        if (store.scope() != draftScope) return
        val current = _state.value
        val draft = FeedDraft(
            text = current.text,
            isNSFW = current.isNSFW,
            isSpoiler = current.isSpoiler,
            pollOptions = current.poll?.options,
            pollDurationMinutes = current.poll?.durationMinutes,
            mentions = current.activeMentions.map(DraftMention::of),
        )
        store.save(slot, draft)
        roomStoreMirror?.let { mirror ->
            val accountId = activeAccountId()
            viewModelScope.launch(ioDispatcher) { runCatching { mirror.saveDraft(accountId, slot, draft) } }
        }
    }

    /** "Save draft" when closing: writes it now, so it opens again next time. */
    fun keepDraft() {
        saveDraftNow()
    }

    /** "Discard" when closing, and after posting: the draft is gone. */
    fun discardDraft() {
        draftJob?.cancel()
        draftJob = null
        val store = draftStore ?: return
        val slot = draftSlot ?: return
        if (store.scope() == draftScope) {
            store.remove(slot)
            roomStoreMirror?.let { mirror ->
                val accountId = activeAccountId()
                viewModelScope.launch(ioDispatcher) { runCatching { mirror.removeDraft(accountId, slot) } }
            }
        }
    }

    /** Starts over from an empty composer after a draft was restored; undo brings the text back. */
    fun clearRestoredDraft() {
        val before = _state.value.value
        discardDraft()
        _state.update { it.copy(isNSFW = false, isSpoiler = false, poll = null, mentions = emptyList(), isDraftRestored = false) }
        commit(before, ComposerText(""))
        draftJob?.cancel()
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
            it.copy(
                mentionTrigger = null,
                mentionCandidates = emptyList(),
                isSearchingMentions = false,
                mentionError = null,
                mentionActiveIndex = 0,
                mentionFilter = null,
            )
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
                // A new tag starts on every kind; typing on in the same tag keeps the chosen one.
                mentionFilter = if (sameTag) it.mentionFilter else null,
                mentionActiveIndex = 0,
                isSearchingMentions = true,
                mentionError = null,
            )
        }
        searchMentions(source, trigger, mentionDebounceMs)
    }

    /** Keeps the catalog suggestions to one kind of item, or to every kind with null, and searches again at once. */
    fun setMentionFilter(filter: MentionType?) {
        val source = mentionSource ?: return
        val current = _state.value
        val trigger = current.mentionTrigger ?: return
        if (trigger.kind != MentionTriggerKind.Catalog || current.mentionFilter == filter) return
        _state.update {
            it.copy(mentionFilter = filter, mentionCandidates = emptyList(), mentionActiveIndex = 0, isSearchingMentions = true, mentionError = null)
        }
        searchMentions(source, trigger, delayMs = 0L)
    }

    private fun searchMentions(source: MentionSource, trigger: MentionTrigger, delayMs: Long) {
        mentionJob?.cancel()
        mentionJob = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            val filter = _state.value.mentionFilter
            val result = source.search(trigger.kind, trigger.query, filter)
            if (_state.value.mentionTrigger != trigger || _state.value.mentionFilter != filter) return@launch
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
        scheduleDraftSave()
    }

    fun updatePollOption(index: Int, value: String) {
        _state.update { state ->
            val poll = state.poll ?: return@update state
            if (index !in poll.options.indices) return@update state
            state.copy(poll = poll.withOption(index, value))
        }
        scheduleDraftSave()
    }

    fun setPollDuration(minutes: Int) {
        _state.update { state ->
            val poll = state.poll ?: return@update state
            if (minutes !in PollDraft.DURATIONS_MINUTES) return@update state
            state.copy(poll = poll.withDuration(minutes))
        }
        scheduleDraftSave()
    }

    /** Attaches what the Photo Picker returned, up to the limit, and starts eager upload if available. */
    fun addMedia(picked: List<ComposerMedia>) {
        if (picked.isEmpty() || !_state.value.canAttachMedia) return
        val previousUris = _state.value.media.mapTo(HashSet()) { it.uri }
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
        if (mediaUploader.isAvailable) {
            result.media.filter { it.uri !in previousUris }.forEach(::startUpload)
        }
    }

    fun moveMedia(fromIndex: Int, toIndex: Int) {
        _state.update { it.copy(media = ComposerMediaRules.move(it.media, fromIndex, toIndex)) }
    }

    fun retryUpload(uri: String) {
        val item = _state.value.media.firstOrNull { it.uri == uri } ?: return
        if (mediaUploader.isAvailable) startUpload(item)
    }

    private fun startUpload(media: ComposerMedia) {
        uploadJobs[media.uri]?.cancel()
        _state.update { it.copy(mediaUploadStates = it.mediaUploadStates + (media.uri to FeedMediaUploadState.Queued)) }
        uploadJobs[media.uri] = viewModelScope.launch(ioDispatcher) {
            mediaUploader.upload(media.uri, media.mimeType).collect { uploadState ->
                _state.update { cur ->
                    if (cur.media.none { it.uri == media.uri }) cur
                    else cur.copy(mediaUploadStates = cur.mediaUploadStates + (media.uri to uploadState))
                }
            }
        }
    }

    fun removeMedia(uri: String) {
        uploadJobs.remove(uri)?.cancel()
        mediaUploader.cancel(uri)
        _state.update {
            it.copy(
                media = ComposerMediaRules.remove(it.media, uri),
                mediaUploadStates = it.mediaUploadStates - uri,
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

    fun clearLinkInvalid() {
        _state.update { cur ->
            val draft = cur.linkDraft ?: return@update cur
            if (!draft.isInvalid) cur else cur.copy(linkDraft = draft.copy(isInvalid = false))
        }
    }

    fun toggleContentFlagsExpanded() {
        _state.update { it.copy(isContentFlagsExpanded = !it.isContentFlagsExpanded) }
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
    /**
     * Puts [gif]'s address on a line of its own, which the feed shows as the GIF, and closes the
     * panel so the post shows; a post holds at most [GifSource.MAX_PER_POST] GIFs.
     */
    fun insertGif(gif: FeedGif) {
        val current = _state.value
        if (current.isPreviewing) return
        val before = current.value
        // Scan all URLs without the preview cap so 4 non-GIF links never bypass the GIF/media limit.
        val existingUrls = parseFeedMessageContent(before.text, maxAttachments = Int.MAX_VALUE).attachmentUrls
        val existingGifUrls = existingUrls.filter { isAnimatedMediaUrl(it) || isGifSharePageUrl(it) }
        val normalizedNew = gif.url.trim().lowercase()
        if (existingGifUrls.any { it.lowercase() == normalizedNew }) {
            _state.update { it.copy(expressionTab = null) }
            return
        }
        val maxTotal = minOf(GifSource.MAX_PER_POST, ComposerMediaRules.MAX_ATTACHMENTS)
        if (current.media.size + existingGifUrls.size >= maxTotal) {
            _state.update { it.copy(mediaNotice = strings.get(R.string.feed_composer_gif_limit, maxTotal)) }
            return
        }
        commit(before, MarkdownEditOps.insertBlock(before, gif.url))
        _state.update { it.copy(expressionTab = null) }
    }

    fun insertRecent(entry: String) {
        val before = _state.value.value
        commit(before, MarkdownEditOps.replaceSelection(before, entry))
        rememberRecent(entry)
    }

    private fun rememberRecent(entry: String) {
        val recent = recentGlyphStore?.record(entry)
        if (recent != null) _state.update { it.copy(recentGlyphs = recent) }
        roomStoreMirror?.let { mirror ->
            val accountId = activeAccountId()
            viewModelScope.launch(ioDispatcher) { runCatching { mirror.recordRecentGlyph(accountId, entry) } }
        }
    }

    private fun commit(before: ComposerText, after: ComposerText) {
        history.record(before, after)
        set(after)
    }

    private fun set(value: ComposerText) {
        val before = _state.value.value
        _state.update {
            it.copy(
                value = value,
                charCount = if (value.text == it.text) it.charCount else FeedCharCounter.count(value.text),
                errorMessage = if (value.text == it.text) it.errorMessage else null,
                isDraftRestored = it.isDraftRestored && value.text == it.text,
                canUndo = history.canUndo,
                canRedo = history.canRedo,
            )
        }
        refreshMentions()
        if (value.text != before.text) scheduleDraftSave()
    }

    fun toggleNSFW() {
        _state.update { it.copy(isNSFW = !it.isNSFW) }
        scheduleDraftSave()
    }

    fun toggleSpoiler() {
        _state.update { it.copy(isSpoiler = !it.isSpoiler) }
        scheduleDraftSave()
    }

    fun consumeTimedOutError() {
        _state.update { it.copy(timedOutErrorToken = 0L) }
    }

    /** Forgets the closed composer, so the next request starts empty. */
    fun reset() {
        history.clear()
        mentionJob?.cancel()
        uploadJobs.values.forEach { it.cancel() }
        uploadJobs.clear()
        dismissedMentionStart = null
        // A change still waiting to be saved is saved, such as text deleted down to nothing.
        if (draftJob?.isActive == true) saveDraftNow()
        draftSlot = null
        draftScope = null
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
                    discardDraft()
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
