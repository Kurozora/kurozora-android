package app.kurozora.ui.screens.feed.compose

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import app.kurozora.ui.screens.feed.compose.components.ComposerEditorActions
import app.kurozora.ui.screens.feed.compose.components.ComposerFormatBar
import app.kurozora.ui.screens.feed.compose.components.ComposerLinkDialog
import app.kurozora.ui.screens.feed.compose.components.ComposerTextField
import app.kurozora.ui.screens.feed.compose.components.FeedMarkdownPreview
import kotlinx.coroutines.delay
import app.kurozora.ui.components.messages.parseFeedMessageContent
import app.kurozora.ui.components.messages.FeedAttachmentCards
import app.kurozora.ui.screens.feed.compose.components.CatalogMentionFilters
import app.kurozora.core.feed.mentions.MentionTriggerKind
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.Image
import androidx.compose.ui.platform.LocalContext
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.media.ComposerMediaRules
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.ui.screens.feed.compose.components.ComposerAltTextSheet
import app.kurozora.ui.screens.feed.compose.components.ComposerBlockedNotice
import app.kurozora.ui.screens.feed.compose.components.ComposerPollEditor
import app.kurozora.ui.screens.feed.compose.components.ComposerMentionSuggestions
import androidx.compose.ui.input.key.Key
import androidx.compose.material.icons.outlined.Poll
import app.kurozora.ui.screens.feed.compose.components.ComposerMediaRow
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Keyboard
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import app.kurozora.ui.screens.feed.compose.expression.ExpressionPanel
import app.kurozora.ui.screens.feed.compose.expression.ExpressionPanelActions
import app.kurozora.ui.screens.feed.compose.expression.KeyboardOrPanel
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Surface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.util.displayContent
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.core.feed.markdown.FeedMarkdownPlainText
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.user.User
import kurozorakit.shared.KurozoraError

/** Width from which the composer opens as a centered card instead of filling the screen. */
private const val WIDE_LAYOUT_MIN_WIDTH_DP = 840

/**
 * Shows the full-screen composer for [request]. It opens in a window of its own, so it also
 * covers the replies thread, which is a dialog too.
 */
@Composable
fun FeedComposerHost(
    appState: KurozoraAppState,
    request: FeedComposerRequest,
    viewModel: FeedComposerViewModel = kurozoraViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var confirmDiscard by rememberSaveable(request.id) { mutableStateOf(false) }

    LaunchedEffect(request.id) { viewModel.open(request) }

    val close: () -> Unit = {
        appState.closeFeedComposer()
        viewModel.reset()
    }
    val topBannerState = LocalTopBannerState.current
    LaunchedEffect(state.isFinished) {
        if (state.isFinished) {
            state.successMessage?.let { topBannerState?.showSuccess(it) }
            close()
        }
    }
    LaunchedEffect(state.timedOutErrorToken) {
        if (state.timedOutErrorToken != 0L) {
            viewModel.consumeTimedOutError()
            appState.handleAccountTimedOutError(KurozoraError.ApiError(code = "40023", message = ""))
        }
    }

    // Wait until the view model has taken this request, so an old draft never flashes.
    if (state.request?.id != request.id) return

    val requestClose: () -> Unit = {
        when {
            state.isPosting -> Unit
            state.hasChanges -> confirmDiscard = true
            else -> close()
        }
    }
    val isWide = LocalConfiguration.current.screenWidthDp >= WIDE_LAYOUT_MIN_WIDTH_DP

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val colors = LocalKurozoraColors.current
        if (isWide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.modalScrim)
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                FeedComposerScreen(
                    state = state,
                    currentUser = appState.currentUser,
                    viewModel = viewModel,
                    onClose = requestClose,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .heightIn(max = 720.dp)
                        .background(colors.bgPrimary, RoundedCornerShape(16.dp)),
                )
            }
        } else {
            FeedComposerScreen(
                state = state,
                currentUser = appState.currentUser,
                viewModel = viewModel,
                onClose = requestClose,
                managesKeyboard = true,
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.bgPrimary)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            )
        }

        state.altTextUri?.let { uri ->
            state.media.firstOrNull { it.uri == uri }?.let { media ->
                ComposerAltTextSheet(
                    media = media,
                    onSave = { viewModel.saveAltText(uri, it) },
                    onDismiss = viewModel::dismissAltText,
                )
            }
        }

        state.linkDraft?.let { draft ->
            ComposerLinkDialog(
                draft = draft,
                onConfirm = viewModel::confirmLink,
                onDismiss = viewModel::dismissLinkDialog,
                onClearInvalid = viewModel::clearLinkInvalid,
            )
        }

        if (confirmDiscard) {
            if (state.canSaveDraft) {
                FeedComposerDraftDialog(
                    hasImages = state.media.isNotEmpty(),
                    onSave = {
                        confirmDiscard = false
                        viewModel.keepDraft()
                        close()
                    },
                    onDiscard = {
                        confirmDiscard = false
                        viewModel.discardDraft()
                        close()
                    },
                    onKeepEditing = { confirmDiscard = false },
                )
            } else {
                FeedComposerDiscardDialog(
                    onDiscard = {
                        confirmDiscard = false
                        close()
                    },
                    onKeepEditing = { confirmDiscard = false },
                )
            }
        }
    }
}

@Composable
private fun FeedComposerScreen(
    state: FeedComposerUiState,
    currentUser: User?,
    viewModel: FeedComposerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    managesKeyboard: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val editorFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var lastTab by rememberSaveable { mutableStateOf(ExpressionTab.Emoji) }
    var awaitingKeyboard by remember { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    val haptics = rememberKurozoraHaptics()
    val panelActions = remember(viewModel, haptics, focusManager, keyboard) {
        ExpressionPanelActions(
            onEmoji = { haptics.tap(); viewModel.insertEmoji(it) },
            onGlyph = { haptics.tap(); viewModel.insertGlyph(it) },
            onRecent = { haptics.tap(); viewModel.insertRecent(it) },
            onGif = { haptics.tap(); viewModel.insertGif(it) },
            onTabChange = { tab ->
                if (isSearching) {
                    isSearching = false
                    focusManager.clearFocus()
                    keyboard?.hide()
                }
                lastTab = tab
                viewModel.showExpressionPanel(tab)
            },
            onSearchFocusChange = { isSearching = it },
        )
    }
    val showKeyboard: () -> Unit = {
        viewModel.showExpressionPanel(null)
        awaitingKeyboard = managesKeyboard
        editorFocus.requestFocus()
        keyboard?.show()
    }
    val toggleExpressions: () -> Unit = {
        if (state.expressionTab == null) {
            focusManager.clearFocus()
            keyboard?.hide()
            viewModel.showExpressionPanel(lastTab)
        } else {
            showKeyboard()
        }
    }
    BackHandler(enabled = state.expressionTab != null) { viewModel.showExpressionPanel(null) }
    BackHandler(enabled = state.mentionTrigger != null) { viewModel.dismissMentions() }

    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(ComposerMediaRules.MAX_ATTACHMENTS)
    ) { uris ->
        viewModel.addMedia(uris.map { ComposerMedia(it.toString(), context.contentResolver.getType(it)) })
    }
    val pickImages: () -> Unit = {
        AndroidAppIconManager.suppressNextBackgroundApply()
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    val actions = remember(viewModel) {
        ComposerEditorActions(
            onFormat = viewModel::applyFormat,
            onLink = viewModel::openLinkDialog,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onSuggestionKey = { key ->
                when (key) {
                    Key.DirectionDown -> viewModel.moveMentionSelection(1)
                    Key.DirectionUp -> viewModel.moveMentionSelection(-1)
                    Key.Enter, Key.NumPadEnter, Key.Tab -> viewModel.pickActiveMention()
                    Key.Escape -> viewModel.dismissMentions()
                    else -> false
                }
            },
        )
    }
    val title = stringResource(
        when (state.mode) {
            ComposerMode.NEW_MESSAGE -> R.string.feed_composer_new_post
            ComposerMode.REPLY -> R.string.action_reply
            ComposerMode.QUOTE -> R.string.action_quote
            ComposerMode.EDIT -> R.string.feed_composer_editing
        }
    )

    Column(modifier = modifier.semantics { paneTitle = title }) {
        FeedComposerTopBar(
            state = state,
            onPost = {
                if (state.canPost) haptics.confirm()
                viewModel.post()
            },
            onClose = onClose,
            onPreviewChange = viewModel::setPreviewing,
        )
        HorizontalDivider(color = colors.borderPrimary)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isDraftRestored) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.feed_draft_restored),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::clearRestoredDraft) {
                        Text(stringResource(R.string.feed_draft_clear), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            val target = state.target
            when {
                state.mode == ComposerMode.REPLY && target != null -> ReplyContext(target)
                state.mode == ComposerMode.EDIT -> Text(
                    text = stringResource(R.string.feed_composer_editing),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AuthorAvatar(currentUser, size = 40)
                if (state.isPreviewing) {
                    FeedMarkdownPreview(
                        text = state.text,
                        media = state.media,
                        poll = state.poll,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    ComposerTextField(
                        requestId = state.request?.id ?: 0L,
                        value = state.value,
                        placeholder = stringResource(
                            when (state.mode) {
                                ComposerMode.REPLY -> R.string.feed_reply_placeholder
                                ComposerMode.QUOTE -> R.string.feed_composer_quote_placeholder
                                else -> R.string.feed_compose_placeholder
                            }
                        ),
                        onValueChange = { proposed ->
                            viewModel.onEditorChange(proposed)
                            viewModel.state.value.value
                        },
                        // Gboard's GIFs and stickers, and pasted pictures, attach like picked ones.
                        onImages = viewModel::addMedia,
                        actions = actions,
                        modifier = Modifier.weight(1f),
                        focusRequester = editorFocus,
                        autoFocus = state.expressionTab == null,
                        onFocusChange = { focused ->
                            if (focused && viewModel.state.value.expressionTab != null) {
                                isSearching = false
                                awaitingKeyboard = managesKeyboard
                                viewModel.showExpressionPanel(null)
                            }
                        },
                    )
                }
            }

            if (!state.isPreviewing) {
                WritingLinkCard(state.text, Modifier.padding(start = 52.dp))
            }
            if (state.media.isNotEmpty() && !state.isPreviewing) {
                ComposerMediaRow(
                    media = state.media,
                    onRemove = viewModel::removeMedia,
                    onDescribe = viewModel::openAltText,
                    uploadStates = state.mediaUploadStates,
                    onRetryUpload = viewModel::retryUpload,
                    onMove = viewModel::moveMedia,
                    modifier = Modifier.padding(start = 52.dp),
                )
            }
            state.mediaNotice?.takeIf { !state.isPreviewing }?.let { notice ->
                Text(
                    text = notice,
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(start = 52.dp),
                )
            }
            state.poll?.takeIf { !state.isPreviewing }?.let { poll ->
                ComposerPollEditor(
                    poll = poll,
                    onOptionChange = viewModel::updatePollOption,
                    onDurationChange = viewModel::setPollDuration,
                    onRemove = viewModel::togglePoll,
                    modifier = Modifier.padding(start = 52.dp),
                )
            }
            if (state.isBlockedByMedia) {
                ComposerBlockedNotice(stringResource(R.string.feed_composer_media_blocked), Modifier.padding(start = 52.dp))
            }
            if (state.isBlockedByPoll) {
                ComposerBlockedNotice(stringResource(R.string.feed_poll_blocked), Modifier.padding(start = 52.dp))
            }
            if (state.hasUnlinkedMentions) {
                ComposerBlockedNotice(stringResource(R.string.feed_mention_unlinked), Modifier.padding(start = 52.dp))
            }

            if (state.mode == ComposerMode.QUOTE && target != null) {
                QuotedMessage(target, modifier = Modifier.padding(start = 52.dp))
            }

            state.errorMessage?.let { error ->
                Text(text = error, color = colors.dangerRed, fontSize = 13.sp)
            }
        }

        if (state.mentionTrigger != null && !state.isPreviewing) {
            HorizontalDivider(color = colors.borderPrimary)
            ComposerMentionSuggestions(
                candidates = state.mentionCandidates,
                activeIndex = state.mentionActiveIndex,
                isSearching = state.isSearchingMentions,
                error = state.mentionError,
                onPick = { haptics.tap(); viewModel.pickMention(it) },
                filters = CatalogMentionFilters.takeIf { state.mentionTrigger?.kind == MentionTriggerKind.Catalog },
                selectedFilter = state.mentionFilter,
                onFilter = { haptics.tap(); viewModel.setMentionFilter(it) },
            )
        }
        HorizontalDivider(color = colors.borderPrimary)
        if (state.isFormatBarVisible && !state.isPreviewing) {
            ComposerFormatBar(canUndo = state.canUndo, canRedo = state.canRedo, actions = actions)
            HorizontalDivider(color = colors.borderPrimary)
        }
        val showFlagsRow = state.isContentFlagsExpanded || state.isNSFW || state.isSpoiler
        AnimatedVisibility(visible = showFlagsRow && !state.isPreviewing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.feed_composer_content_flags),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
                ComposerFlagChip(stringResource(R.string.feed_nsfw), state.isNSFW, colors.dangerRed, viewModel::toggleNSFW)
                ComposerFlagChip(stringResource(R.string.feed_spoiler), state.isSpoiler, colors.tint, viewModel::toggleSpoiler)
            }
        }
        FeedComposerBottomBar(
            state = state,
            onToggleFormatBar = viewModel::toggleFormatBar,
            onToggleExpressions = toggleExpressions,
            onPickImages = pickImages,
            onTogglePoll = { haptics.tap(); viewModel.togglePoll() },
            onToggleFlags = viewModel::toggleContentFlagsExpanded,
        )
        if (managesKeyboard) {
            KeyboardOrPanel(
                tab = state.expressionTab,
                recent = state.recentGlyphs,
                actions = panelActions,
                gifs = viewModel.gifs,
                keyboardHeightPx = viewModel.keyboardHeightPx,
                onKeyboardHeight = { viewModel.keyboardHeightPx = it },
                awaitingKeyboard = awaitingKeyboard,
                onKeyboardSettled = { awaitingKeyboard = false },
                isSearching = isSearching,
            )
        } else {
            state.expressionTab?.let { tab ->
                // Wide-screen anchored popover card instead of stretching across the entire dialog.
                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 8.dp,
                        color = colors.bgSecondary,
                        modifier = Modifier
                            .widthIn(max = 384.dp)
                            .fillMaxWidth()
                            .height(384.dp)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp)),
                    ) {
                        ExpressionPanel(
                            tab = tab,
                            recent = state.recentGlyphs,
                            actions = panelActions,
                            gifs = viewModel.gifs,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedComposerTopBar(
    state: FeedComposerUiState,
    onPost: () -> Unit,
    onClose: () -> Unit,
    onPreviewChange: (Boolean) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, enabled = !state.isPosting) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = colors.textPrimary)
        }
        Spacer(Modifier.weight(1f))
        ComposerModeTabs(isPreviewing = state.isPreviewing, onPreviewChange = onPreviewChange)
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onPost,
            enabled = state.canPost,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.tint,
                contentColor = colors.btnTintedText,
                disabledContainerColor = colors.tint.copy(alpha = 0.4f),
                disabledContentColor = colors.btnTintedText.copy(alpha = 0.7f),
            ),
            modifier = Modifier.padding(end = 8.dp),
        ) {
            if (state.isPosting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.btnTintedText,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = stringResource(
                    when (state.mode) {
                        ComposerMode.NEW_MESSAGE -> R.string.action_post
                        ComposerMode.REPLY -> R.string.action_reply
                        ComposerMode.QUOTE -> R.string.action_quote
                        ComposerMode.EDIT -> R.string.action_save
                    }
                ),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Responsive bottom toolbar engineered to stay overflow-free on `360dp` (and even `320dp`) phones:
 * all icon targets are `>= 48.dp`, NSFW/Spoiler expand neatly into a dedicated strip above the row,
 * and [FeedComposerCounter] remains pinned on the trailing edge.
 */
@Composable
private fun FeedComposerBottomBar(
    state: FeedComposerUiState,
    onToggleFormatBar: () -> Unit,
    onToggleExpressions: () -> Unit,
    onPickImages: () -> Unit,
    onTogglePoll: () -> Unit,
    onToggleFlags: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val formatLabel = stringResource(R.string.feed_composer_format_toggle)
        Box(
            modifier = Modifier
                .size(48.dp)
                .toggleable(
                    value = state.isFormatBarVisible,
                    enabled = !state.isPreviewing,
                    role = Role.Switch,
                    onValueChange = { onToggleFormatBar() },
                )
                .semantics { contentDescription = formatLabel },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Aa",
                color = if (state.isFormatBarVisible) colors.btnTintedText else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .background(if (state.isFormatBarVisible) colors.tint else colors.bgSecondary, RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
        val isPanelOpen = state.expressionTab != null
        IconButton(onClick = onToggleExpressions, enabled = !state.isPreviewing, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = if (isPanelOpen) Icons.Outlined.Keyboard else Icons.Outlined.EmojiEmotions,
                contentDescription = stringResource(
                    if (isPanelOpen) R.string.feed_composer_keyboard else R.string.feed_composer_expressions
                ),
                tint = if (state.isPreviewing) colors.textSecondary.copy(alpha = 0.5f) else colors.textPrimary,
            )
        }
        if (state.mode != ComposerMode.EDIT) {
            val canPick = state.canAttachMedia && !state.isPreviewing
            IconButton(onClick = onPickImages, enabled = canPick, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Image,
                    contentDescription = stringResource(R.string.feed_composer_add_image),
                    tint = if (canPick) colors.textPrimary else colors.textSecondary.copy(alpha = 0.5f),
                )
            }
            val hasPoll = state.poll != null
            val canTogglePoll = (hasPoll || state.canAddPoll) && !state.isPreviewing
            IconButton(onClick = onTogglePoll, enabled = canTogglePoll, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Poll,
                    contentDescription = stringResource(if (hasPoll) R.string.feed_poll_remove else R.string.feed_poll_add),
                    tint = when {
                        !canTogglePoll -> colors.textSecondary.copy(alpha = 0.5f)
                        hasPoll -> colors.tint
                        else -> colors.textPrimary
                    },
                )
            }
        }
        val hasWarningFlag = state.isNSFW || state.isSpoiler
        IconButton(onClick = onToggleFlags, enabled = !state.isPreviewing, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = stringResource(R.string.feed_composer_content_flags),
                tint = when {
                    state.isPreviewing -> colors.textSecondary.copy(alpha = 0.5f)
                    state.isNSFW -> colors.dangerRed
                    hasWarningFlag || state.isContentFlagsExpanded -> colors.tint
                    else -> colors.textPrimary
                },
            )
        }
        Spacer(Modifier.weight(1f))
        Box(modifier = Modifier.padding(end = 10.dp)) {
            FeedComposerCounter(count = state.charCount, limit = state.charLimit)
        }
    }
}

@Composable
private fun ComposerFlagChip(
    label: String,
    checked: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(50)
    Text(
        text = label,
        color = if (checked) colors.btnTintedText else colors.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .heightIn(min = 32.dp)
            .background(if (checked) activeColor else colors.bgSecondary, shape)
            .border(1.dp, if (checked) activeColor else colors.borderPrimary, shape)
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onClick() })
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/** The message being replied to, joined to the composer's avatar by a line, as in a thread. */
@Composable
private fun ReplyContext(target: FeedMessage) {
    val colors = LocalKurozoraColors.current
    val author = target.relationships.users.data.firstOrNull()?.attributes
    val handle = author?.slug?.takeIf { it.isNotBlank() }.orEmpty()
    Row(
        modifier = Modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AuthorAvatar(target.relationships.users.data.firstOrNull(), size = 40)
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .width(2.dp)
                    .weight(1f)
                    .fillMaxHeight()
                    .background(colors.secondarySeparator),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AuthorLine(author?.username, handle)
            Text(
                text = remember(target.id) { FeedMarkdownPlainText.of(target.displayContent()) },
                color = colors.textPrimary,
                fontSize = 15.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (handle.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.feed_composer_replying_to, handle),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

/** The message being quoted, shown under the text as it will appear in the post. */
@Composable
private fun QuotedMessage(target: FeedMessage, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    val user = target.relationships.users.data.firstOrNull()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AuthorAvatar(user, size = 20)
            AuthorLine(user?.attributes?.username, user?.attributes?.slug.orEmpty())
        }
        Text(
            text = remember(target.id) { FeedMarkdownPlainText.of(target.displayContent()) },
            color = colors.textPrimary,
            fontSize = 14.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The card the feed will show for the post's first link, as X shows it while a post is written.
 * It waits for typing to pause, so a half-typed address is not fetched, and keeps the last card
 * meanwhile, so it does not blink.
 */
@Composable
private fun WritingLinkCard(text: String, modifier: Modifier = Modifier) {
    var firstUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(text) {
        delay(600)
        firstUrl = parseFeedMessageContent(text).attachmentUrls.firstOrNull()
    }
    firstUrl?.let { FeedAttachmentCards(listOf(it), modifier) }
}

@Composable
private fun AuthorLine(displayName: String?, handle: String) {
    val colors = LocalKurozoraColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = displayName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.member_fallback_name),
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (handle.isNotEmpty()) {
            Text(text = isolateLtr("@$handle"), color = colors.textSecondary, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun AuthorAvatar(user: User?, size: Int) {
    val colors = LocalKurozoraColors.current
    val attributes = user?.attributes
    KurozoraCircularPortrait(
        name = attributes?.username.orEmpty(),
        imageUrl = attributes?.profile.usableImageUrl(),
        primaryColor = parseHexColor(attributes?.profile?.backgroundColor, colors.tint),
        size = size.dp,
    )
}

@Composable
private fun FeedComposerDiscardDialog(onDiscard: () -> Unit, onKeepEditing: () -> Unit) {
    val colors = LocalKurozoraColors.current
    AlertDialog(
        onDismissRequest = onKeepEditing,
        containerColor = colors.bgSecondary,
        title = { Text(stringResource(R.string.feed_composer_discard_title), color = colors.textPrimary) },
        text = { Text(stringResource(R.string.feed_composer_discard_message), color = colors.textSecondary) },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.feed_composer_discard_confirm), color = colors.dangerRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text(stringResource(R.string.feed_composer_keep_editing), color = colors.textPrimary)
            }
        },
        shape = KurozoraDimens.ShapeMd,
    )
}

/** Closing with something written: save it as the draft (X's choice), throw it away, or go back. */
@Composable
private fun FeedComposerDraftDialog(
    hasImages: Boolean,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val message = stringResource(R.string.feed_draft_save_message) +
        if (hasImages) "\n\n" + stringResource(R.string.feed_draft_images_not_kept) else ""
    AlertDialog(
        onDismissRequest = onKeepEditing,
        containerColor = colors.bgSecondary,
        title = { Text(stringResource(R.string.feed_draft_save_title), color = colors.textPrimary) },
        text = { Text(message, color = colors.textSecondary) },
        // Three long labels do not fit in a row in every language, so they stack, as Android does.
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onSave) {
                    Text(stringResource(R.string.feed_draft_save), color = colors.tint, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDiscard) {
                    Text(stringResource(R.string.feed_composer_discard_confirm), color = colors.dangerRed)
                }
                TextButton(onClick = onKeepEditing) {
                    Text(stringResource(R.string.feed_composer_keep_editing), color = colors.textPrimary)
                }
            }
        },
        shape = KurozoraDimens.ShapeMd,
    )
}

/** Write or Preview, side by side in the top bar. */
@Composable
private fun ComposerModeTabs(isPreviewing: Boolean, onPreviewChange: (Boolean) -> Unit) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .background(colors.bgSecondary, shape)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        listOf(false to R.string.feed_composer_write, true to R.string.feed_composer_preview).forEach { (preview, label) ->
            val selected = isPreviewing == preview
            Text(
                text = stringResource(label),
                color = if (selected) colors.btnTintedText else colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .background(if (selected) colors.tint else Color.Transparent, shape)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onPreviewChange(preview) })
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
