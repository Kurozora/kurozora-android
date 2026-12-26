package app.kurozora.ui.screens.feed.compose

import app.kurozora.core.feed.contracts.FeedMediaUploadState
import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.mentions.MentionCandidate
import app.kurozora.core.feed.mentions.MentionType
import app.kurozora.core.feed.mentions.MentionInsertion
import app.kurozora.core.feed.mentions.MentionRef
import app.kurozora.core.feed.mentions.MentionTrigger
import app.kurozora.core.feed.media.ComposerMediaRules
import app.kurozora.core.feed.poll.PollDraft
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
    val prefillText: String? = null,
    val prefillSelectionStart: Int? = null,
    val prefillSelectionEnd: Int? = null,
    val prefillIsNSFW: Boolean = false,
    val prefillIsSpoiler: Boolean = false,
    val prefillExpressionTab: ExpressionTab? = null,
    val openPollEditor: Boolean = false,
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

/** The expression panel's tabs, in the kurozora.app order. */
enum class ExpressionTab { Gifs, Stickers, Emoji }

/** The link dialog: [label] starts as the selected text; [isInvalid] once a bad address was tried. */
data class ComposerLinkDraft(val label: String, val isInvalid: Boolean = false)

data class FeedComposerUiState(
    val request: FeedComposerRequest? = null,
    /** The text with its selection, so formatting commands know what they apply to. */
    val value: ComposerText = ComposerText(""),
    val initialText: String = "",
    val initialIsNSFW: Boolean = false,
    val initialIsSpoiler: Boolean = false,
    val initialPoll: PollDraft? = null,
    val isNSFW: Boolean = false,
    val isSpoiler: Boolean = false,
    val isContentFlagsExpanded: Boolean = false,
    val mediaUploadStates: Map<String, FeedMediaUploadState> = emptyMap(),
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
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    /** The second toolbar row, with bold, lists, tables and links. */
    val isFormatBarVisible: Boolean = false,
    /** Showing the post as the feed will show it instead of the editor. */
    val isPreviewing: Boolean = false,
    val linkDraft: ComposerLinkDraft? = null,
    /** The open tab of the GIF, sticker and emoji panel; null while the keyboard has the space. */
    val expressionTab: ExpressionTab? = null,
    /** Emoji as themselves and glyphs as `:token:`, newest first. */
    val recentGlyphs: List<String> = emptyList(),
    /** Images picked for the post, in order. */
    val media: List<ComposerMedia> = emptyList(),
    /** Whether the API takes images; while it does not, attached ones keep the post from going out. */
    val imagesSupported: Boolean = false,
    /** The image whose description is being written. */
    val altTextUri: String? = null,
    /** Said once under the images, such as when more were picked than fit. */
    val mediaNotice: String? = null,
    /** The poll being written, or null when the post has none. */
    val poll: PollDraft? = null,
    /** Whether the API takes polls; while it does not, a poll keeps the post from going out. */
    val pollsSupported: Boolean = false,
    /** The `@` or `[[` being typed before the caret; suggestions show while it is set. */
    val mentionTrigger: MentionTrigger? = null,
    val mentionCandidates: List<MentionCandidate> = emptyList(),
    /** The suggestion Enter or Tab would pick on a hardware keyboard. */
    val mentionActiveIndex: Int = 0,
    val isSearchingMentions: Boolean = false,
    /** The kind of item the catalog suggestions keep to; null shows every kind. */
    val mentionFilter: MentionType? = null,
    val mentionError: String? = null,
    /** Catalog items picked from the suggestions, for the API's `mentions` list. */
    val mentions: List<MentionRef> = emptyList(),
    /** Whether the API takes the `mentions` list; until it does, catalog tags go out as text. */
    val mentionsSupported: Boolean = false,
    /** Whether this composer keeps a draft: new posts, replies and quotes do, edits do not. */
    val canSaveDraft: Boolean = false,
    /** The text came from a saved draft and has not been changed yet. */
    val isDraftRestored: Boolean = false,
) {
    val text: String get() = value.text

    val mode: ComposerMode get() = request?.mode ?: ComposerMode.NEW_MESSAGE
    val target: FeedMessage? get() = request?.target

    val remaining: Int get() = charLimit - charCount
    val isOverLimit: Boolean get() = charCount > charLimit

    /** The picked catalog tags still in the text. */
    val activeMentions: List<MentionRef> get() = MentionInsertion.active(mentions, text)

    /** Catalog tags will reach the feed as plain `[[slug]]` text, since the API does not link them yet. */
    val hasUnlinkedMentions: Boolean get() = !mentionsSupported && activeMentions.isNotEmpty()

    /** Closing now would lose something the user typed or picked since opening (or restoring a draft). */
    val hasChanges: Boolean
        get() = text != initialText ||
            isNSFW != initialIsNSFW ||
            isSpoiler != initialIsSpoiler ||
            media.isNotEmpty() ||
            poll != initialPoll

    val hasPendingOrFailedUploads: Boolean
        get() = media.any { item ->
            when (mediaUploadStates[item.uri]) {
                is FeedMediaUploadState.Queued,
                is FeedMediaUploadState.Uploading,
                is FeedMediaUploadState.Failed -> true
                else -> false
            }
        }

    /** An edit changes only the text, so images can be added to new posts, replies and quotes. */
    val canAttachMedia: Boolean
        get() = mode != ComposerMode.EDIT && media.size < ComposerMediaRules.MAX_ATTACHMENTS && !isPosting

    /** Like images, a poll belongs to a new post, reply or quote, never to an edit. */
    val canAddPoll: Boolean get() = mode != ComposerMode.EDIT && !isPosting

    /** A poll is added but the API cannot take it yet. */
    val isBlockedByPoll: Boolean get() = poll != null && !pollsSupported

    /** Images are attached but the API cannot take them yet. */
    val isBlockedByMedia: Boolean get() = media.isNotEmpty() && !imagesSupported

    // Sending images is not written yet; when the API takes them, post() and this rule change together.
    val canPost: Boolean
        get() = request != null && text.isNotBlank() && !isBlockedByMedia && !isBlockedByPoll &&
            !hasPendingOrFailedUploads &&
            (poll?.isValid ?: true) && !isOverLimit && !isPosting && !isFinished
}
