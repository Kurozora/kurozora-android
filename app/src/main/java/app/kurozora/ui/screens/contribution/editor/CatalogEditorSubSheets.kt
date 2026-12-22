package app.kurozora.ui.screens.contribution.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.screens.contribution.components.ContributionChangeDiffView
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.enums.EditableFieldKind
import kurozorakit.data.models.contribution.ContributionValue
import kurozorakit.data.models.contribution.EditableField
import kurozorakit.data.models.contribution.EditableImage
import kurozorakit.data.models.contribution.EditableMatch
import java.util.Locale

@Composable
fun CatalogEditorSearchPickerDialog(
    title: String,
    results: List<EditableMatch>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onSelect: (EditableMatch) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        onQueryChange("")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = colors.textSecondary)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onQueryChange(it)
                },
                placeholder = { Text(stringResource(R.string.contrib_search_placeholder), color = colors.textSecondary) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.tint,
                    unfocusedBorderColor = colors.borderPrimary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            if (isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colors.tint, modifier = Modifier.size(28.dp))
                }
            } else if (results.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.contrib_search_no_matches),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(
                        items = results,
                        key = { idx, item -> "${item.value.stringValue}_$idx" },
                    ) { _, match ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelect(match) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (!match.imageURL.isNullOrBlank()) {
                                AsyncImage(
                                    model = match.imageURL,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = match.name,
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!match.detail.isNullOrBlank()) {
                                    Text(
                                        text = match.detail.orEmpty(),
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CatalogEditorRowEditorDialog(
    field: EditableField,
    existingRow: RowDraftEntry?,
    searchResults: List<EditableMatch>,
    isSearching: Boolean,
    onSearchColumn: (columnKey: String, query: String) -> Unit,
    onClearSearch: () -> Unit,
    onSave: (Map<String, ContributionValue>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val columns = field.columns.orEmpty()
    val initialMap = existingRow?.rawValue?.values.orEmpty()
    val draft = remember(existingRow?.id) {
        mutableStateMapOf<String, ContributionValue>().apply {
            columns.forEach { col ->
                put(col.key, initialMap[col.key] ?: ContributionValue.Null)
            }
        }
    }
    val entryDisplayLabels = remember(existingRow?.id) { mutableStateMapOf<String, String>() }
    var activeEntryColumn by remember { mutableStateOf<EditableField.Column?>(null) }

    val allRequiredPresent = columns.all { col ->
        !col.isRequired || !(draft[col.key] ?: ContributionValue.Null).isEmpty
    }
    val isDirty = existingRow == null || columns.any { col -> draft[col.key] != initialMap[col.key] }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existingRow == null) {
                        stringResource(R.string.contrib_add_row_fmt, field.name)
                    } else {
                        stringResource(R.string.contrib_edit_row_fmt, field.name)
                    },
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = colors.textSecondary)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                columns.forEach { col ->
                    val currentVal = draft[col.key] ?: ContributionValue.Null
                    when (col.kind) {
                        EditableFieldKind.SWITCH -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(col.name, color = colors.textPrimary, fontSize = 14.sp)
                                Switch(
                                    checked = currentVal.boolValue == true,
                                    onCheckedChange = { draft[col.key] = ContributionValue.Bool(it) },
                                )
                            }
                        }
                        EditableFieldKind.CHOICE -> {
                            var expanded by remember { mutableStateOf(false) }
                            val selectedName = col.choices?.firstOrNull { it.value == currentVal }?.name
                                ?: stringResource(R.string.contrib_none_value)
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { expanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("${col.name}: $selectedName", color = colors.textPrimary)
                                }
                                DropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false },
                                    containerColor = colors.bgSecondary,
                                ) {
                                    if (!col.isRequired) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.contrib_none_value), color = colors.textSecondary) },
                                            onClick = {
                                                draft[col.key] = ContributionValue.Null
                                                expanded = false
                                            },
                                        )
                                    }
                                    col.choices.orEmpty().forEach { ch ->
                                        DropdownMenuItem(
                                            text = { Text(ch.name, color = colors.textPrimary) },
                                            onClick = {
                                                draft[col.key] = ch.value
                                                expanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        EditableFieldKind.ENTRY -> {
                            val label = entryDisplayLabels[col.key]
                                ?: currentVal.stringValue
                                ?: stringResource(R.string.contrib_select_value)
                            OutlinedButton(
                                onClick = { activeEntryColumn = col },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("${col.name}: $label", color = colors.textPrimary)
                            }
                        }
                        else -> {
                            var numericDraft by remember(col.key, existingRow?.id) {
                                mutableStateOf(currentVal.stringValue.orEmpty())
                            }
                            val displayText = if (col.kind == EditableFieldKind.NUMBER || col.kind == EditableFieldKind.DECIMAL) {
                                numericDraft
                            } else {
                                currentVal.stringValue.orEmpty()
                            }
                            OutlinedTextField(
                                value = displayText,
                                onValueChange = { text ->
                                    if (col.kind == EditableFieldKind.NUMBER || col.kind == EditableFieldKind.DECIMAL) {
                                        numericDraft = text
                                    }
                                    draft[col.key] = when {
                                        text.isBlank() -> ContributionValue.Null
                                        col.kind == EditableFieldKind.NUMBER -> text.trim().toLongOrNull()?.let { ContributionValue.IntVal(it) } ?: ContributionValue.Str(text)
                                        col.kind == EditableFieldKind.DECIMAL -> text.trim().toDoubleOrNull()?.let { ContributionValue.DoubleVal(it) } ?: ContributionValue.Str(text)
                                        else -> ContributionValue.Str(text)
                                    }
                                },
                                label = { Text(col.name) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = when (col.kind) {
                                        EditableFieldKind.NUMBER -> KeyboardType.Number
                                        EditableFieldKind.DECIMAL -> KeyboardType.Decimal
                                        else -> KeyboardType.Text
                                    },
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.tint,
                                    unfocusedBorderColor = colors.borderPrimary,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                    focusedLabelColor = colors.tint,
                                    unfocusedLabelColor = colors.textSecondary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.size(8.dp))
                Button(
                    onClick = { onSave(draft.toMap()) },
                    enabled = allRequiredPresent && isDirty,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                ) {
                    Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    val colForSearch = activeEntryColumn
    if (colForSearch != null) {
        CatalogEditorSearchPickerDialog(
            title = colForSearch.name,
            results = searchResults,
            isSearching = isSearching,
            onQueryChange = { q -> onSearchColumn(colForSearch.key, q) },
            onSelect = { match ->
                draft[colForSearch.key] = match.value
                entryDisplayLabels[colForSearch.key] = match.name
                onClearSearch()
                activeEntryColumn = null
            },
            onDismiss = {
                onClearSearch()
                activeEntryColumn = null
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogEditorColorPickerDialog(
    title: String,
    initialHex: String?,
    onSelectHex: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val presets = listOf(
        "#FF9300", "#EF4444", "#F97316", "#F59E0B", "#22C55E", "#10B981",
        "#06B6D4", "#3B82F6", "#6366F1", "#8B5CF6", "#EC4899", "#F43F5E",
        "#111827", "#374151", "#6B7280", "#F9FAFB",
    )
    var hexInput by remember { mutableStateOf(initialHex.orEmpty()) }
    val parsedColor = parseHexColorOrNull(hexInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSecondary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        val swatchColor = parseHexColorOrNull(preset) ?: colors.tint
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (hexInput.equals(preset, ignoreCase = true)) 2.5.dp else 1.dp,
                                    color = if (hexInput.equals(preset, ignoreCase = true)) colors.textPrimary else colors.borderPrimary,
                                    shape = CircleShape,
                                )
                                .clickable { hexInput = preset },
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(parsedColor ?: colors.bgPrimary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(8.dp)),
                    )
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { if (it.length <= 7) hexInput = it.uppercase(Locale.US) },
                        label = { Text("#RRGGBB") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.tint,
                            unfocusedBorderColor = colors.borderPrimary,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = hexInput.trim()
                    onSelectHex(if (clean.isEmpty()) null else if (clean.startsWith("#")) clean else "#$clean")
                },
                enabled = hexInput.isBlank() || parsedColor != null,
                colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
            ) {
                Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

@Composable
fun CatalogEditorImageDetailsDialog(
    image: EditableImage,
    existingDraft: ImageMetadataDraft?,
    onSave: (ImageMetadataDraft) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val base = existingDraft ?: ImageMetadataDraft.fromImage(image)
    var bgColor by remember { mutableStateOf(base.backgroundColor.orEmpty()) }
    var textColor1 by remember { mutableStateOf(base.textColor1.orEmpty()) }
    var textColor2 by remember { mutableStateOf(base.textColor2.orEmpty()) }
    var textColor3 by remember { mutableStateOf(base.textColor3.orEmpty()) }
    var textColor4 by remember { mutableStateOf(base.textColor4.orEmpty()) }
    var widthStr by remember { mutableStateOf(base.width?.toString().orEmpty()) }
    var heightStr by remember { mutableStateOf(base.height?.toString().orEmpty()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.contrib_image_details_title),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = colors.textSecondary)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = image.thumbnailURL ?: image.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 64.dp, height = 90.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        image.mimeType?.let {
                            Text(text = isolateLtr(it), color = colors.textSecondary, fontSize = 12.sp)
                        }
                        image.size?.let { bytes ->
                            Text(text = isolateLtr("${bytes / 1024} KB"), color = colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                }

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.tint,
                    unfocusedBorderColor = colors.borderPrimary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedLabelColor = colors.tint,
                    unfocusedLabelColor = colors.textSecondary,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { if (it.all { c -> c.isDigit() }) widthStr = it },
                        label = { Text(stringResource(R.string.contrib_image_width)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { if (it.all { c -> c.isDigit() }) heightStr = it },
                        label = { Text(stringResource(R.string.contrib_image_height)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                }

                listOf(
                    Triple(stringResource(R.string.contrib_image_bg_color), bgColor) { v: String -> bgColor = v },
                    Triple(stringResource(R.string.contrib_image_text_color_1), textColor1) { v: String -> textColor1 = v },
                    Triple(stringResource(R.string.contrib_image_text_color_2), textColor2) { v: String -> textColor2 = v },
                    Triple(stringResource(R.string.contrib_image_text_color_3), textColor3) { v: String -> textColor3 = v },
                    Triple(stringResource(R.string.contrib_image_text_color_4), textColor4) { v: String -> textColor4 = v },
                ).forEach { (label, hex, onUpdate) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(parseHexColorOrNull(hex) ?: colors.bgPrimary)
                                .border(1.dp, colors.borderPrimary, CircleShape),
                        )
                        OutlinedTextField(
                            value = hex,
                            onValueChange = { if (it.length <= 7) onUpdate(it.uppercase(Locale.US)) },
                            label = { Text(label) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.size(8.dp))
                Button(
                    onClick = {
                        onSave(
                            ImageMetadataDraft(
                                backgroundColor = bgColor.trim().ifEmpty { null },
                                textColor1 = textColor1.trim().ifEmpty { null },
                                textColor2 = textColor2.trim().ifEmpty { null },
                                textColor3 = textColor3.trim().ifEmpty { null },
                                textColor4 = textColor4.trim().ifEmpty { null },
                                width = widthStr.toIntOrNull(),
                                height = heightStr.toIntOrNull(),
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                ) {
                    Text(stringResource(R.string.action_save), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun CatalogEditorLanguagePickerDialog(
    excludedCodes: Set<String>,
    onSelectLocale: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var query by remember { mutableStateOf("") }
    val allLanguages = remember(excludedCodes) {
        Locale.getISOLanguages()
            .filter { it.length == 2 && it !in excludedCodes }
            .map { code -> code to CatalogEditorTranslationKey.displayLanguageName(code) }
            .sortedBy { it.second }
    }
    val filtered = remember(query, allLanguages) {
        val q = query.trim()
        if (q.isEmpty()) allLanguages
        else allLanguages.filter { (code, name) ->
            name.contains(q, ignoreCase = true) || code.contains(q, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.contrib_add_language),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = colors.textSecondary)
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.contrib_search_placeholder), color = colors.textSecondary) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.tint,
                    unfocusedBorderColor = colors.borderPrimary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
            ) {
                itemsIndexed(
                    items = filtered,
                    key = { idx, item -> "${item.first}_$idx" },
                ) { _, (code, name) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLocale(code) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(text = name, color = colors.textPrimary, fontSize = 14.sp)
                        Text(text = code.uppercase(Locale.US), color = colors.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CatalogEditorReviewDialog(
    changes: List<CatalogEditorChange>,
    anyWaitsForReview: Boolean,
    isSubmitting: Boolean,
    submitError: String? = null,
    missingRequiredNames: List<String> = emptyList(),
    onUndoChange: (String) -> Unit,
    onSubmit: (note: String?, sourceURL: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var note by remember { mutableStateOf("") }
    var sourceURL by remember { mutableStateOf("") }
    // The server only accepts http(s) URLs as a source.
    val isSourceInvalid = sourceURL.isNotBlank() && !isValidContributionSourceUrl(sourceURL)

    LaunchedEffect(changes.size) {
        if (changes.isEmpty() && !isSubmitting) {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.contrib_review_changes_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss, enabled = !isSubmitting) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close), tint = colors.textSecondary)
                }
            }

            if (!submitError.isNullOrBlank()) {
                Text(
                    text = submitError,
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            if (missingRequiredNames.isNotEmpty()) {
                Text(
                    text = "${stringResource(R.string.contrib_required_label)}: ${missingRequiredNames.joinToString(", ")}",
                    color = Color(0xFFF59E0B),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            val textFieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.tint,
                unfocusedBorderColor = colors.borderPrimary,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedLabelColor = colors.tint,
                unfocusedLabelColor = colors.textSecondary,
            )

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                changes.forEachIndexed { idx, change ->
                    if (idx > 0) HorizontalDivider(color = colors.borderPrimary)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = change.fieldName,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            if (change.waitsForReview) {
                                Text(
                                    text = stringResource(R.string.contrib_needs_review),
                                    color = colors.tint,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(end = 6.dp),
                                )
                            }
                            IconButton(
                                onClick = { onUndoChange(change.fieldKey) },
                                enabled = !isSubmitting,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = stringResource(R.string.contrib_action_undo),
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        ContributionChangeDiffView(
                            oldValue = change.summaryOld,
                            newValue = change.summaryNew,
                        )
                    }
                }

                HorizontalDivider(color = colors.borderPrimary)

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 1000) note = it },
                    label = { Text(stringResource(R.string.contrib_note_label)) },
                    placeholder = { Text(stringResource(R.string.contrib_note_placeholder), color = colors.textSecondary) },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !isSubmitting,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = sourceURL,
                    onValueChange = { if (it.length <= 2048) sourceURL = it },
                    label = { Text(stringResource(R.string.contrib_source_label)) },
                    placeholder = { Text("https://...", color = colors.textSecondary) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = isSourceInvalid,
                    supportingText = if (isSourceInvalid) {
                        { Text(stringResource(R.string.contrib_source_invalid)) }
                    } else null,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (anyWaitsForReview) {
                    Text(
                        text = stringResource(R.string.contrib_source_review_help),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.contrib_keep_editing), color = colors.textPrimary)
                }
                Button(
                    onClick = { onSubmit(note.trim().ifEmpty { null }, sourceURL.trim().ifEmpty { null }) },
                    enabled = !isSubmitting && changes.isNotEmpty() && missingRequiredNames.isEmpty() && !isSourceInvalid,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                    modifier = Modifier.weight(1f),
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Text(stringResource(R.string.contrib_action_submit), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

fun parseHexColorOrNull(raw: String?): Color? {
    val clean = raw?.trim()?.removePrefix("#").orEmpty()
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

/** Whether [url] is an absolute http(s) URL with a host, as `sourceURL` requires. */
internal fun isValidContributionSourceUrl(url: String): Boolean {
    val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase()
    return (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
}
