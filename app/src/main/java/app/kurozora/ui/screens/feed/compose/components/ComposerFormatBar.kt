package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Subscript
import androidx.compose.material.icons.filled.Superscript
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.editing.ComposerFormat
import app.kurozora.ui.R
import app.kurozora.ui.screens.feed.compose.ComposerLinkDraft
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

private data class FormatButton(val format: ComposerFormat, val icon: ImageVector, val label: Int)

private val formatButtons = listOf(
    FormatButton(ComposerFormat.Bold, Icons.Filled.FormatBold, R.string.feed_composer_format_bold),
    FormatButton(ComposerFormat.Italic, Icons.Filled.FormatItalic, R.string.feed_composer_format_italic),
    FormatButton(ComposerFormat.Underline, Icons.Filled.FormatUnderlined, R.string.feed_composer_format_underline),
    FormatButton(ComposerFormat.Strikethrough, Icons.Filled.FormatStrikethrough, R.string.feed_composer_format_strikethrough),
    FormatButton(ComposerFormat.Spoiler, Icons.Filled.VisibilityOff, R.string.feed_composer_format_spoiler),
    FormatButton(ComposerFormat.Code, Icons.Filled.Code, R.string.feed_composer_format_code),
    FormatButton(ComposerFormat.Highlight, Icons.Filled.FormatColorFill, R.string.feed_composer_format_highlight),
    FormatButton(ComposerFormat.Superscript, Icons.Filled.Superscript, R.string.feed_composer_format_superscript),
    FormatButton(ComposerFormat.Subscript, Icons.Filled.Subscript, R.string.feed_composer_format_subscript),
    FormatButton(ComposerFormat.Heading, Icons.Filled.Title, R.string.feed_composer_format_heading),
    FormatButton(ComposerFormat.Quote, Icons.Filled.FormatQuote, R.string.feed_composer_format_quote),
    FormatButton(ComposerFormat.BulletList, Icons.AutoMirrored.Filled.FormatListBulleted, R.string.feed_composer_format_bullet_list),
    FormatButton(ComposerFormat.NumberedList, Icons.Filled.FormatListNumbered, R.string.feed_composer_format_numbered_list),
    FormatButton(ComposerFormat.Checklist, Icons.Filled.Checklist, R.string.feed_composer_format_checklist),
    FormatButton(ComposerFormat.Table, Icons.Filled.TableChart, R.string.feed_composer_format_table),
)

/**
 * The "Aa" row: the web toolbar's commands plus spoiler and highlight, which the web only
 * offers as shortcuts, and undo and redo for touch screens.
 */
@Composable
internal fun ComposerFormatBar(
    canUndo: Boolean,
    canRedo: Boolean,
    actions: ComposerEditorActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Inline styles
        formatButtons.take(9).forEach { button ->
            BarButton(button.icon, stringResource(button.label)) { actions.onFormat(button.format) }
        }
        VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 4.dp), color = colors.borderPrimary)
        // Block styles
        formatButtons.drop(9).forEach { button ->
            BarButton(button.icon, stringResource(button.label)) { actions.onFormat(button.format) }
        }
        VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 4.dp), color = colors.borderPrimary)
        // Link + History
        BarButton(Icons.Filled.Link, stringResource(R.string.feed_composer_format_link), onClick = actions.onLink)
        Spacer(Modifier.width(4.dp))
        BarButton(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.feed_composer_undo), enabled = canUndo, onClick = actions.onUndo)
        BarButton(Icons.AutoMirrored.Filled.Redo, stringResource(R.string.feed_composer_redo), enabled = canRedo, onClick = actions.onRedo)
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = LocalKurozoraColors.current
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f),
        )
    }
}

/** Asks for a link's address and text; the text starts as what was selected. */
@Composable
internal fun ComposerLinkDialog(
    draft: ComposerLinkDraft,
    onConfirm: (label: String, url: String) -> Unit,
    onDismiss: () -> Unit,
    onClearInvalid: () -> Unit = {},
) {
    val colors = LocalKurozoraColors.current
    var label by rememberSaveable(draft.label) { mutableStateOf(draft.label) }
    var url by rememberSaveable(draft.label) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedBorderColor = colors.tint,
        unfocusedBorderColor = colors.borderPrimary,
        focusedLabelColor = colors.tint,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.tint,
        errorBorderColor = colors.dangerRed,
        errorLabelColor = colors.dangerRed,
        errorTextColor = colors.textPrimary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSecondary,
        shape = KurozoraDimens.ShapeMd,
        title = { Text(stringResource(R.string.feed_composer_link_title), color = colors.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        if (draft.isInvalid) onClearInvalid()
                    },
                    label = { Text(stringResource(R.string.feed_composer_link_url)) },
                    singleLine = true,
                    isError = draft.isInvalid,
                    supportingText = if (draft.isInvalid) {
                        { Text(stringResource(R.string.feed_composer_link_invalid), color = colors.dangerRed, fontSize = 12.sp) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    colors = fieldColors,
                    modifier = Modifier.focusRequester(focusRequester),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.feed_composer_link_text)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm(label, url) }),
                    colors = fieldColors,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(label, url) }, enabled = url.isNotBlank()) {
                Text(stringResource(R.string.action_add), color = if (url.isNotBlank()) colors.tint else colors.textSecondary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textPrimary)
            }
        },
    )
}
