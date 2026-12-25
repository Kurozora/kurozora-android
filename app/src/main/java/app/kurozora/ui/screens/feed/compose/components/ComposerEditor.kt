package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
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
 * shortcuts on a hardware keyboard; every change goes through the view model, which may answer
 * with different text, such as the next list item after Enter.
 */
@Composable
internal fun ComposerTextField(
    requestId: Long,
    value: ComposerText,
    placeholder: String,
    onValueChange: (ComposerText) -> Unit,
    actions: ComposerEditorActions,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    val colors = LocalKurozoraColors.current
    var field by remember(requestId) { mutableStateOf(value.toFieldValue()) }
    // Kept while the view model agrees, so the keyboard's composing word survives; replaced when
    // the view model changed the text, as after a formatting command or undo.
    if (field.text != value.text || field.selection != TextRange(value.selectionStart, value.selectionEnd)) {
        field = value.toFieldValue()
    }
    val transformation = remember(colors) { MarkdownVisualTransformation(colors) }

    LaunchedEffect(requestId) { focusRequester.requestFocus() }

    BasicTextField(
        value = field,
        onValueChange = {
            field = it
            onValueChange(ComposerText(it.text, it.selection.start, it.selection.end))
        },
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 17.sp, lineHeight = 24.sp),
        cursorBrush = SolidColor(colors.tint),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        visualTransformation = transformation,
        modifier = modifier
            .heightIn(min = 120.dp)
            .padding(top = 8.dp)
            .focusRequester(focusRequester)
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
        decorationBox = { inner ->
            Box {
                if (field.text.isEmpty()) {
                    Text(text = placeholder, color = colors.textSecondary, fontSize = 17.sp, lineHeight = 24.sp)
                }
                inner()
            }
        },
    )
}

private fun ComposerText.toFieldValue() = TextFieldValue(text, TextRange(selectionStart, selectionEnd))

/** Draws [FeedMarkdownStyler]'s spans; the text and its offsets stay the same. */
private class MarkdownVisualTransformation(private val colors: KurozoraColorTokens) : VisualTransformation {
    private var lastText: String? = null
    private var lastResult: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        lastResult?.takeIf { lastText == text.text }?.let { return it }
        val styled = buildAnnotatedString {
            append(text.text)
            FeedMarkdownStyler.spans(text.text).forEach { span ->
                if (span.end > span.start) addStyle(editorSpanStyle(span.style, colors), span.start, span.end)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity).also {
            lastText = text.text
            lastResult = it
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
}
