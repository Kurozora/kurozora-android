package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import app.kurozora.core.feed.media.ComposerMedia
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.editing.ComposerFormat
import app.kurozora.core.feed.editing.ComposerText
import app.kurozora.core.feed.markdown.EditorStyle
import app.kurozora.core.feed.markdown.FeedMarkdownStyler
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.LocalKurozoraColors

/** What the composer's keyboard shortcuts and buttons ask the editor to do. */
internal class ComposerEditorActions(
    val onFormat: (ComposerFormat) -> Unit,
    val onLink: () -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    /** Arrows, Enter, Tab and Escape while suggestions show; true when the key was used. */
    val onSuggestionKey: (Key) -> Boolean = { false },
)

/**
 * The composer's text field. It styles markdown while it is typed and handles the kurozora.app
 * shortcuts on a hardware keyboard.
 *
 * Every edit goes through [onValueChange] before it shows, and the field takes what it returns,
 * so the view model can answer with different text, such as the next list item after Enter.
 * Images the keyboard inserts (Gboard's GIFs and stickers) or that are pasted go to [onImages]:
 * that is why the field holds a [TextFieldState], the only kind Compose lets receive content.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComposerTextField(
    requestId: Long,
    value: ComposerText,
    placeholder: String,
    onValueChange: (ComposerText) -> ComposerText,
    actions: ComposerEditorActions,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    autoFocus: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
    onImages: ((List<ComposerMedia>) -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val state = remember(requestId) { TextFieldState(value.text, TextRange(value.selectionStart, value.selectionEnd)) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestValue by rememberUpdatedState(value)
    val latestOnImages by rememberUpdatedState(onImages)

    // The view model changed the text itself, as after a format button or undo: show it.
    LaunchedEffect(state, value) {
        if (state.text.toString() != value.text || state.selection != TextRange(value.selectionStart, value.selectionEnd)) {
            state.edit {
                if (asCharSequence().toString() != value.text) replace(0, length, value.text)
                selection = TextRange(value.selectionStart.coerceIn(0, length), value.selectionEnd.coerceIn(0, length))
            }
        }
    }
    // A moved caret changes no text, so it reaches the view model here; suggestions follow it.
    LaunchedEffect(state) {
        snapshotFlow { state.selection }.collect { selection ->
            val moved = ComposerText(state.text.toString(), selection.start, selection.end)
            // Edits already went through the input transformation; only a bare move is news.
            if (moved != latestValue) latestOnChange(moved)
        }
    }
    val input = remember(state) {
        InputTransformation {
            val proposedText = asCharSequence().toString()
            val proposed = ComposerText(proposedText, selection.start, selection.end)
            val result = latestOnChange(proposed)
            if (result.text != proposedText) {
                // Apply minimal prefix/suffix delta to preserve IME composing regions wherever possible.
                var prefix = 0
                val minLen = minOf(proposedText.length, result.text.length)
                while (prefix < minLen && proposedText[prefix] == result.text[prefix]) prefix++
                var suffix = 0
                val maxSuffix = minLen - prefix
                while (
                    suffix < maxSuffix &&
                    proposedText[proposedText.lastIndex - suffix] == result.text[result.text.lastIndex - suffix]
                ) suffix++
                replace(
                    prefix,
                    length - suffix,
                    result.text.substring(prefix, result.text.length - suffix),
                )
            }
            if (result.selectionStart != proposed.selectionStart || result.selectionEnd != proposed.selectionEnd || result.text != proposedText) {
                selection = TextRange(result.selectionStart.coerceIn(0, length), result.selectionEnd.coerceIn(0, length))
            }
        }
    }
    val output = remember(colors) { MarkdownOutputTransformation(colors) }
    val receiver = remember(context) {
        ReceiveContentListener { content ->
            val onReceive = latestOnImages ?: return@ReceiveContentListener content
            if (!content.hasMediaType(MediaType.Image)) return@ReceiveContentListener content
            val images = mutableListOf<ComposerMedia>()
            val rest = content.consume { item ->
                val uri = item.uri ?: return@consume false
                val type = context.contentResolver.getType(uri)
                if (type?.startsWith("image/") != true) return@consume false
                images += ComposerMedia(uri.toString(), type)
                true
            }
            if (images.isNotEmpty()) onReceive(images)
            rest
        }
    }

    LaunchedEffect(requestId) {
        if (autoFocus) focusRequester.requestFocus()
    }

    BasicTextField(
        state = state,
        inputTransformation = input,
        outputTransformation = output,
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 17.sp, lineHeight = 24.sp),
        cursorBrush = SolidColor(colors.tint),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier
            .heightIn(min = 120.dp)
            .padding(top = 8.dp)
            .contentReceiver(receiver)
            .focusRequester(focusRequester)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (!(event.isCtrlPressed || event.isMetaPressed)) {
                    return@onPreviewKeyEvent !event.isShiftPressed && actions.onSuggestionKey(event.key)
                }
                val shift = event.isShiftPressed
                when (event.key) {
                    Key.B -> actions.onFormat(ComposerFormat.Bold)
                    Key.I -> actions.onFormat(ComposerFormat.Italic)
                    Key.U -> actions.onFormat(ComposerFormat.Underline)
                    Key.S -> actions.onFormat(ComposerFormat.Strikethrough)
                    Key.E -> actions.onFormat(ComposerFormat.Code)
                    Key.Grave -> actions.onFormat(if (shift) ComposerFormat.Subscript else ComposerFormat.Code)
                    Key.Six -> if (shift) actions.onFormat(ComposerFormat.Superscript) else return@onPreviewKeyEvent false
                    Key.Equals -> actions.onFormat(ComposerFormat.Highlight)
                    Key.K -> actions.onLink()
                    Key.Z -> if (shift) actions.onRedo() else actions.onUndo()
                    Key.Y -> actions.onRedo()
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
        decorator = { inner ->
            Box {
                if (state.text.isEmpty()) {
                    Text(text = placeholder, color = colors.textSecondary, fontSize = 17.sp, lineHeight = 24.sp)
                }
                inner()
            }
        },
    )
}

/** Draws [FeedMarkdownStyler]'s spans with text-keyed caching so caret blinks never re-parse. */
private class MarkdownOutputTransformation(private val colors: KurozoraColorTokens) : OutputTransformation {
    private var cachedText: String? = null
    private var cachedSpans: List<app.kurozora.core.feed.markdown.EditorSpan> = emptyList()

    override fun TextFieldBuffer.transformOutput() {
        val currentText = asCharSequence().toString()
        val spans = if (currentText == cachedText) {
            cachedSpans
        } else {
            FeedMarkdownStyler.spans(currentText).also {
                cachedText = currentText
                cachedSpans = it
            }
        }
        spans.forEach { span ->
            if (span.end > span.start && span.end <= length) {
                addStyle(editorSpanStyle(span.style, colors), span.start, span.end)
            }
        }
    }
}

internal fun editorSpanStyle(style: EditorStyle, colors: KurozoraColorTokens): SpanStyle = when (style) {
    EditorStyle.Marker -> SpanStyle(color = colors.textSecondary.copy(alpha = 0.7f))
    EditorStyle.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
    EditorStyle.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
    EditorStyle.Underline -> SpanStyle(textDecoration = TextDecoration.Underline)
    EditorStyle.Strikethrough -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    EditorStyle.Highlight -> SpanStyle(background = colors.tint.copy(alpha = 0.25f))
    EditorStyle.Spoiler -> SpanStyle(background = colors.textPrimary.copy(alpha = 0.14f))
    EditorStyle.Superscript -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.75.em)
    EditorStyle.Subscript -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.75.em)
    EditorStyle.Code, EditorStyle.CodeBlock -> SpanStyle(fontFamily = FontFamily.Monospace, background = colors.bgSecondary)
    EditorStyle.Link -> SpanStyle(color = colors.tint)
    EditorStyle.Mention, EditorStyle.Hashtag, EditorStyle.CatalogTag -> SpanStyle(color = colors.tint, fontWeight = FontWeight.SemiBold)
    EditorStyle.Emoji -> SpanStyle(color = colors.tint)
    EditorStyle.Heading1 -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.5.em)
    EditorStyle.Heading2 -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.3.em)
    EditorStyle.Heading3 -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.15.em)
    EditorStyle.Subtext -> SpanStyle(color = colors.textSecondary, fontSize = 0.8.em)
    EditorStyle.Quote -> SpanStyle(color = colors.textSecondary)
}
