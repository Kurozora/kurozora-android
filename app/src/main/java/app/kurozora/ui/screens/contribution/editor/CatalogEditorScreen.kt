package app.kurozora.ui.screens.contribution.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.screens.settings.components.TwoPanelBox
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.EditableFieldKind
import kurozorakit.data.models.contribution.ContributionValue
import kurozorakit.data.models.contribution.EditableField
import kurozorakit.data.models.contribution.EditableImage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val UTC_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

private fun parseInitialUtcDateMillis(raw: String?): Long? {
    val datePart = raw?.trim()?.substringBefore(' ')?.substringBefore('T')?.take(10) ?: return null
    return runCatching {
        LocalDate.parse(datePart, UTC_DATE_FMT).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }.getOrNull()
}

private fun parseInitialHourMinute(raw: String?): Pair<Int, Int> {
    val text = raw?.trim().orEmpty()
    val timePart = when {
        ' ' in text -> text.substringAfter(' ')
        'T' in text -> text.substringAfter('T')
        else -> text
    }
    val parts = timePart.split(':')
    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return hour to minute
}

private data class ActiveSearchPickerState(
    val field: EditableField,
    val isRelations: Boolean,
)

private data class ActiveRowEditorState(
    val field: EditableField,
    val existingRow: RowDraftEntry?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogEditorScreen(
    appState: KurozoraAppState,
    target: CatalogEditorTarget,
    routeSessionId: String? = null,
    viewModel: CatalogEditorViewModel = kurozoraViewModel(key = "catalog_editor_${target}"),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var activeSearchPicker by remember { mutableStateOf<ActiveSearchPickerState?>(null) }
    var activeRowEditor by remember { mutableStateOf<ActiveRowEditorState?>(null) }
    var activeColorField by remember { mutableStateOf<EditableField?>(null) }
    var activeDateField by remember { mutableStateOf<EditableField?>(null) }
    var activeTimeField by remember { mutableStateOf<Pair<EditableField, String?>?>(null) }
    var activeLanguageCardId by remember { mutableStateOf<String?>(null) }
    var activeImageDetails by remember { mutableStateOf<EditableImage?>(null) }
    var pendingPhotoPickerField by remember { mutableStateOf<EditableField?>(null) }
    var selectedSectionKey by remember { mutableStateOf<String?>(null) }

    val effectiveSessionId = routeSessionId ?: remember(target) { java.util.UUID.randomUUID().toString() }

    LaunchedEffect(target, effectiveSessionId) {
        viewModel.load(target, sessionId = effectiveSessionId)
    }

    LaunchedEffect(state.loadGeneration) {
        if (state.loadGeneration > 0) {
            selectedSectionKey = state.sections.firstOrNull()?.key
            listState.scrollToItem(0)
        }
    }

    val visibleSectionKey by remember(state.sections) {
        derivedStateOf {
            if (state.sections.isEmpty()) return@derivedStateOf null
            val firstIdx = listState.firstVisibleItemIndex
            var cursor = 1 // index 0 is editor_top_anchor
            var resolved = state.sections.first().key
            for (sec in state.sections) {
                val endIdx = cursor + 1 + sec.cards.size
                if (firstIdx < endIdx) {
                    resolved = sec.key
                    break
                }
                cursor = endIdx
            }
            resolved
        }
    }

    LaunchedEffect(visibleSectionKey) {
        if (visibleSectionKey != null) {
            selectedSectionKey = visibleSectionKey
        }
    }

    LaunchedEffect(state.conflictError) {
        if (!state.conflictError.isNullOrBlank()) {
            showReviewDialog = false
        }
    }

    val submissionResult = state.submissionResult
    LaunchedEffect(submissionResult) {
        if (submissionResult != null) {
            showReviewDialog = false
            when (target) {
                is CatalogEditorTarget.Entry -> appState.notifyCatalogMutated(target.entryKind, target.entryId)
                is CatalogEditorTarget.NewSeason -> appState.notifyCatalogMutated(ContributionEntryKind.SHOW, target.showId)
                is CatalogEditorTarget.NewEpisode -> appState.notifyCatalogMutated(ContributionEntryKind.SEASON, target.seasonId)
                is CatalogEditorTarget.NewEntry -> appState.notifyCatalogMutated(target.entryKind, null)
            }
            val msgRes = CatalogEditorViewModel.submissionFeedbackRes(submissionResult)
            appState.presentAlert(
                title = resources.getString(R.string.contrib_hub_title),
                message = resources.getString(msgRes),
            )
            viewModel.consumeSubmissionResult()
            appState.navigateBack()
        }
    }

    val requestClose: () -> Unit = {
        if (state.hasChanges || state.isUploadingImages) {
            showDiscardDialog = true
        } else {
            viewModel.discardAndCleanup { appState.navigateBack() }
        }
    }

    BackHandler(enabled = state.hasChanges || state.isUploadingImages) {
        showDiscardDialog = true
    }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(CatalogImageProcessor.MAX_STAGED_PER_LIST),
    ) { uris ->
        val field = pendingPhotoPickerField ?: return@rememberLauncherForActivityResult
        pendingPhotoPickerField = null
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val encoded = uris.mapNotNull { uri ->
                CatalogImageProcessor.encodeUri(context, uri, field.maximumImageSize)
            }
            if (encoded.isNotEmpty()) {
                viewModel.stageImages(field.field, encoded)
            }
        }
    }

    val titleText = when (target) {
        is CatalogEditorTarget.Entry -> stringResource(R.string.contrib_suggest_edit)
        is CatalogEditorTarget.NewEntry -> stringResource(R.string.contrib_suggest_new_title)
        is CatalogEditorTarget.NewSeason -> stringResource(R.string.contrib_suggest_new_season)
        is CatalogEditorTarget.NewEpisode -> stringResource(R.string.contrib_suggest_new_episode)
    }

    val scrollToSection: (String) -> Unit = { sectionKey ->
        selectedSectionKey = sectionKey
        var idx = 1 // index 0 is editor_top_anchor
        for (sec in state.sections) {
            if (sec.key == sectionKey) break
            idx += 1 + sec.cards.size
        }
        scope.launch { listState.animateScrollToItem(idx) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        ContributionTopBar(
            title = titleText,
            subtitle = target.entryKind.rawValue.replaceFirstChar { it.uppercase() },
            onBack = requestClose,
            actions = {
                if (target is CatalogEditorTarget.Entry) {
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.contrib_more_tools),
                                tint = colors.textPrimary,
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = colors.bgSecondary,
                        ) {
                            if (target.entryKind == ContributionEntryKind.SHOW) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contrib_suggest_new_season), color = colors.textPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        appState.navigate("/anime/${target.entryId}/seasons/new")
                                    },
                                )
                            }
                            if (target.entryKind == ContributionEntryKind.SEASON) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contrib_suggest_new_episode), color = colors.textPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        appState.navigate("/seasons/${target.entryId}/episodes/new")
                                    },
                                )
                                if (appState.canEditCatalog) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.contrib_episode_tools_title), color = colors.textPrimary) },
                                        onClick = {
                                            showOverflowMenu = false
                                            appState.navigate("/seasons/${target.entryId}/episodes/tools")
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.contrib_renumber_title), color = colors.textPrimary) },
                                        onClick = {
                                            showOverflowMenu = false
                                            appState.navigate("/seasons/${target.entryId}/episodes/renumber")
                                        },
                                    )
                                }
                            }
                            if (appState.canEditCatalog) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contrib_history_title), color = colors.textPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        appState.navigate("/${target.entryKind.rawValue}/${target.entryId}/history")
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contrib_locks_title), color = colors.textPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        appState.navigate("/${target.entryKind.rawValue}/${target.entryId}/locks")
                                    },
                                )
                                if (target.entryKind.isRefreshable) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.contrib_refresh_title), color = colors.textPrimary) },
                                        onClick = {
                                            showOverflowMenu = false
                                            appState.navigate("/${target.entryKind.rawValue}/${target.entryId}/refresh")
                                        },
                                    )
                                }
                            } else {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contrib_your_contributions_title), color = colors.textPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        appState.navigate("/profile/contributions")
                                    },
                                )
                            }
                            if (appState.canAdminister && target.entryKind.isRemovable) {
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.contrib_merge_title), color = colors.textPrimary) },
                                    onClick = {
                                        showOverflowMenu = false
                                        appState.navigate("/${target.entryKind.rawValue}/${target.entryId}/merge")
                                    },
                                )
                            }
                        }
                    }
                }
            },
        )
        HorizontalDivider(color = colors.borderPrimary)

        if (!state.conflictError.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                Text(
                    text = state.conflictError.orEmpty(),
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                if (state.isLoading) {
                    CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                } else if (!state.isConflictRebased) {
                    TextButton(onClick = { viewModel.reloadAfterConflict() }) {
                        Text(stringResource(R.string.contrib_reload_latest), color = colors.tint, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when {
                state.target != target || (state.fields.isEmpty() && state.error == null) -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(4) {
                            ShimmerCard(modifier = Modifier.fillMaxWidth().height(110.dp))
                        }
                    }
                }
                state.error != null && state.fields.isEmpty() -> {
                    ErrorState(
                        message = state.error.orEmpty(),
                        onRetry = { viewModel.load(target, forceReload = true, sessionId = effectiveSessionId) },
                    )
                }
                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isWide = maxWidth >= 840.dp && state.sections.size > 1
                        val formContent: @Composable () -> Unit = {
                            CatalogEditorFormList(
                                state = state,
                                listState = listState,
                                onValueChange = { key, value -> viewModel.setFieldValue(key, value) },
                                onNumericDraftChange = { key, kind, raw -> viewModel.setNumericTextDraft(key, kind, raw) },
                                onUndoField = { viewModel.undoField(it) },
                                onClearField = { viewModel.clearField(it) },
                                onAddListItem = { key, txt -> viewModel.addListItem(key, txt) },
                                onRemoveListItem = { key, idx -> viewModel.removeListItem(key, idx) },
                                onOpenEntryPicker = { field, isRelations ->
                                    activeSearchPicker = ActiveSearchPickerState(field, isRelations)
                                },
                                onRemoveRelation = { key, idx -> viewModel.removeRelationAt(key, idx) },
                                onToggleExpandRelations = { viewModel.toggleExpandRelations(it) },
                                onOpenRowEditor = { field, row -> activeRowEditor = ActiveRowEditorState(field, row) },
                                onRemoveRow = { key, rowId -> viewModel.removeRow(key, rowId) },
                                onUndoRemoveRow = { key, rowId -> viewModel.undoRemoveRow(key, rowId) },
                                onLoadMoreRows = { viewModel.loadMoreRows(it) },
                                onOpenColorPicker = { activeColorField = it },
                                onOpenDatePicker = { activeDateField = it },
                                onOpenTimePicker = { activeTimeField = it to null },
                                onSelectTranslationLocale = { cardId, loc -> viewModel.selectTranslationLocale(cardId, loc) },
                                onOpenAddLanguage = { cardId -> activeLanguageCardId = cardId },
                                onRemoveAddedLanguage = { cardId, loc -> viewModel.removeAddedTranslationLocale(cardId, loc) },
                                onPickImages = { field ->
                                    pendingPhotoPickerField = field
                                    AndroidAppIconManager.suppressNextBackgroundApply()
                                    multiPhotoLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                onRemoveImage = { key, img, staged -> viewModel.removeImage(key, img, staged) },
                                onUndoRemoveImage = { key, uuid -> viewModel.undoRemoveImage(key, uuid) },
                                onMoveSavedImage = { key, from, to -> viewModel.moveSavedImage(key, from, to) },
                                onOpenImageDetails = { img -> activeImageDetails = img },
                            )
                        }

                        if (isWide) {
                            TwoPanelBox(
                                startContent = {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .background(colors.bgSecondary)
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        itemsIndexed(
                                            items = state.sections,
                                            key = { idx, sec -> "${sec.key}_$idx" },
                                        ) { _, sec ->
                                            val active = sec.key == selectedSectionKey
                                            val dirty = state.dirtyCountForSection(sec.key)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(24.dp))
                                                    .background(if (active) colors.tint.copy(alpha = 0.16f) else Color.Transparent)
                                                    .clickable { scrollToSection(sec.key) }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = sec.name,
                                                    color = if (active) colors.tint else colors.textPrimary,
                                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 14.sp,
                                                )
                                                if (dirty > 0) {
                                                    Text(
                                                        text = dirty.toString(),
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(colors.tint)
                                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                endContent = formContent,
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (state.sections.size > 1) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .background(colors.bgSecondary)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        state.sections.forEach { sec ->
                                            val active = sec.key == selectedSectionKey
                                            val dirty = state.dirtyCountForSection(sec.key)
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(20.dp))
                                                    .background(if (active) colors.tint else colors.bgPrimary)
                                                    .border(1.dp, if (active) colors.tint else colors.borderPrimary, RoundedCornerShape(20.dp))
                                                    .clickable { scrollToSection(sec.key) }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = sec.name,
                                                    color = if (active) Color.White else colors.textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                if (dirty > 0) {
                                                    Text(
                                                        text = dirty.toString(),
                                                        color = if (active) colors.tint else Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(if (active) Color.White else colors.tint)
                                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = colors.borderPrimary)
                                }
                                Box(modifier = Modifier.weight(1f)) {
                                    formContent()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky bottom change bar
        val changes = state.computeChanges()
        HorizontalDivider(color = colors.borderPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (state.isUploadingImages) {
                        stringResource(R.string.contrib_uploading_images)
                    } else {
                        stringResource(R.string.contrib_changes_count_fmt, changes.size)
                    },
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (changes.isNotEmpty()) {
                TextButton(onClick = { showDiscardDialog = true }) {
                    Text(stringResource(R.string.contrib_action_discard), color = Color(0xFFEF4444))
                }
            }
            Button(
                onClick = {
                    viewModel.clearSubmitError()
                    showReviewDialog = true
                },
                enabled = changes.isNotEmpty() && !state.isUploadingImages && !state.isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
            ) {
                Text(stringResource(R.string.contrib_review_changes_btn), fontWeight = FontWeight.Bold)
            }
        }
    }

    // --- Dialogs & Pickers ---

    val picker = activeSearchPicker
    if (picker != null) {
        CatalogEditorSearchPickerDialog(
            title = picker.field.name,
            results = state.searchResults,
            isSearching = state.isSearchingMatches,
            onQueryChange = { q -> viewModel.searchMatches(picker.field.field, null, q) },
            onSelect = { match ->
                if (picker.isRelations) viewModel.addRelationMatch(picker.field.field, match)
                else viewModel.setEntryMatch(picker.field.field, match)
                viewModel.clearSearchMatches()
                activeSearchPicker = null
            },
            onDismiss = {
                viewModel.clearSearchMatches()
                activeSearchPicker = null
            },
        )
    }

    val rowEd = activeRowEditor
    if (rowEd != null) {
        CatalogEditorRowEditorDialog(
            field = rowEd.field,
            existingRow = rowEd.existingRow,
            searchResults = state.searchResults,
            isSearching = state.isSearchingMatches,
            onSearchColumn = { colKey, q -> viewModel.searchMatches(rowEd.field.field, colKey, q) },
            onClearSearch = { viewModel.clearSearchMatches() },
            onSave = { rowVals ->
                viewModel.saveRow(rowEd.field.field, rowEd.existingRow?.id, rowVals) {
                    activeRowEditor = null
                }
            },
            onDismiss = { activeRowEditor = null },
        )
    }

    val colorField = activeColorField
    if (colorField != null) {
        CatalogEditorColorPickerDialog(
            title = colorField.name,
            initialHex = state.values[colorField.field]?.stringValue,
            onSelectHex = { hex ->
                viewModel.setFieldValue(colorField.field, ContributionValue.of(hex))
                activeColorField = null
            },
            onDismiss = { activeColorField = null },
        )
    }

    val dateField = activeDateField
    if (dateField != null) {
        val initialMillis = remember(dateField.field, state.values[dateField.field]) {
            parseInitialUtcDateMillis(state.values[dateField.field]?.stringValue)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { activeDateField = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val millis = datePickerState.selectedDateMillis
                        if (millis != null) {
                            val dateStr = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .format(UTC_DATE_FMT)
                            if (dateField.kind == EditableFieldKind.DATE_TIME) {
                                activeDateField = null
                                activeTimeField = dateField to dateStr
                            } else {
                                viewModel.setFieldValue(dateField.field, ContributionValue.Str(dateStr))
                                activeDateField = null
                            }
                        } else {
                            activeDateField = null
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_ok), color = colors.tint)
                }
            },
            dismissButton = {
                TextButton(onClick = { activeDateField = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val timePair = activeTimeField
    if (timePair != null) {
        val (tField, datePrefix) = timePair
        val (initHour, initMinute) = remember(tField.field, state.values[tField.field]) {
            parseInitialHourMinute(state.values[tField.field]?.stringValue)
        }
        val timeState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { activeTimeField = null },
            containerColor = colors.bgSecondary,
            title = { Text(tField.name, color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { TimePicker(state = timeState) },
            dismissButton = {
                TextButton(onClick = { activeTimeField = null }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val hhmmss = String.format(Locale.US, "%02d:%02d:00", timeState.hour, timeState.minute)
                        val formatted = if (!datePrefix.isNullOrBlank()) "$datePrefix $hhmmss" else hhmmss
                        viewModel.setFieldValue(tField.field, ContributionValue.Str(formatted))
                        activeTimeField = null
                    },
                ) {
                    Text(stringResource(R.string.action_ok), color = colors.tint, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    val langCardId = activeLanguageCardId
    if (langCardId != null) {
        val card = state.sections.flatMap { it.cards }.firstOrNull { it.id == langCardId }
        val existingCodes = card?.fields.orEmpty()
            .mapNotNull { CatalogEditorTranslationKey.parse(it.field)?.localeCode }
            .toSet()
        CatalogEditorLanguagePickerDialog(
            excludedCodes = existingCodes,
            onSelectLocale = { code ->
                viewModel.addTranslationLocale(langCardId, code)
                activeLanguageCardId = null
            },
            onDismiss = { activeLanguageCardId = null },
        )
    }

    val detailImg = activeImageDetails
    if (detailImg != null) {
        CatalogEditorImageDetailsDialog(
            image = detailImg,
            existingDraft = state.editedImageMetaByUuid[detailImg.uuid],
            onSave = { draft ->
                viewModel.updateImageMetadata(detailImg.uuid, draft)
                activeImageDetails = null
            },
            onDismiss = { activeImageDetails = null },
        )
    }

    if (showReviewDialog) {
        CatalogEditorReviewDialog(
            changes = state.computeChanges(),
            anyWaitsForReview = state.anyChangeWaitsForReview,
            isSubmitting = state.isSubmitting,
            submitError = state.submitError,
            missingRequiredNames = if (target.isExistingEntry) emptyList() else state.missingRequiredFields.map { it.name },
            onUndoChange = { viewModel.undoField(it) },
            onSubmit = { note, sourceUrl -> viewModel.submit(note, sourceUrl) },
            onDismiss = {
                viewModel.clearSubmitError()
                showReviewDialog = false
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.bgSecondary,
            title = { Text(stringResource(R.string.contrib_discard_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.contrib_discard_message), color = colors.textSecondary) },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.contrib_keep_editing), color = colors.textPrimary)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        viewModel.discardAndCleanup { appState.navigateBack() }
                    },
                ) {
                    Text(stringResource(R.string.contrib_action_discard), color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun CatalogEditorFormList(
    state: CatalogEditorUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onValueChange: (String, ContributionValue) -> Unit,
    onNumericDraftChange: (String, EditableFieldKind, String) -> Unit,
    onUndoField: (String) -> Unit,
    onClearField: (String) -> Unit,
    onAddListItem: (String, String) -> Unit,
    onRemoveListItem: (String, Int) -> Unit,
    onOpenEntryPicker: (EditableField, Boolean) -> Unit,
    onRemoveRelation: (String, Int) -> Unit,
    onToggleExpandRelations: (String) -> Unit,
    onOpenRowEditor: (EditableField, RowDraftEntry?) -> Unit,
    onRemoveRow: (String, String) -> Unit,
    onUndoRemoveRow: (String, String) -> Unit,
    onLoadMoreRows: (String) -> Unit,
    onOpenColorPicker: (EditableField) -> Unit,
    onOpenDatePicker: (EditableField) -> Unit,
    onOpenTimePicker: (EditableField) -> Unit,
    onSelectTranslationLocale: (String, String) -> Unit,
    onOpenAddLanguage: (String) -> Unit,
    onRemoveAddedLanguage: (String, String) -> Unit,
    onPickImages: (EditableField) -> Unit,
    onRemoveImage: (String, EditableImage, Boolean) -> Unit,
    onUndoRemoveImage: (String, String) -> Unit,
    onMoveSavedImage: (String, Int, Int) -> Unit,
    onOpenImageDetails: (EditableImage) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val isExisting = state.target?.isExistingEntry == true

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "editor_top_anchor") {
            Spacer(modifier = Modifier.height(2.dp))
        }
        state.sections.forEach { section ->
            item(key = "sec_hdr_${section.key}") {
                Text(
                    text = section.name.uppercase(),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(top = 14.dp, start = 4.dp),
                )
            }
            itemsIndexed(
                items = section.cards,
                key = { idx, card -> "${card.id}_$idx" },
            ) { _, card ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = card.title,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    if (card.isTranslationCard) {
                        val locales = card.fields.mapNotNull {
                            CatalogEditorTranslationKey.parse(it.field)?.localeCode
                        }.distinct()
                        val activeLocale = state.selectedLocaleByCard[card.id] ?: locales.firstOrNull().orEmpty()
                        var langMenuOpen by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box {
                                OutlinedButton(onClick = { langMenuOpen = true }) {
                                    Text(
                                        text = CatalogEditorTranslationKey.displayLanguageName(activeLocale),
                                        color = colors.textPrimary,
                                    )
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.textSecondary)
                                }
                                DropdownMenu(
                                    expanded = langMenuOpen,
                                    onDismissRequest = { langMenuOpen = false },
                                    containerColor = colors.bgSecondary,
                                ) {
                                    locales.forEach { loc ->
                                        val localeDirty = card.fields.any {
                                            CatalogEditorTranslationKey.parse(it.field)?.localeCode == loc && state.isFieldDirty(it)
                                        }
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Text(CatalogEditorTranslationKey.displayLanguageName(loc), color = colors.textPrimary)
                                                    if (localeDirty) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(6.dp)
                                                                .clip(CircleShape)
                                                                .background(colors.tint),
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                onSelectTranslationLocale(card.id, loc)
                                                langMenuOpen = false
                                            },
                                        )
                                    }
                                    HorizontalDivider(color = colors.borderPrimary)
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.contrib_add_language), color = colors.tint, fontWeight = FontWeight.SemiBold) },
                                        onClick = {
                                            langMenuOpen = false
                                            onOpenAddLanguage(card.id)
                                        },
                                    )
                                }
                            }
                            if (activeLocale in state.addedTranslationLocales) {
                                TextButton(onClick = { onRemoveAddedLanguage(card.id, activeLocale) }) {
                                    Text(
                                        text = stringResource(
                                            R.string.contrib_remove_language_fmt,
                                            CatalogEditorTranslationKey.displayLanguageName(activeLocale),
                                        ),
                                        color = Color(0xFFEF4444),
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }

                        val activeFields = card.fields.filter {
                            CatalogEditorTranslationKey.parse(it.field)?.localeCode == activeLocale
                        }
                        activeFields.forEachIndexed { fIdx, field ->
                            if (fIdx > 0) HorizontalDivider(color = colors.borderPrimary)
                            EditableFieldRenderer(
                                field = field,
                                displayName = CatalogEditorTranslationKey.stripLanguageSuffix(field.name),
                                state = state,
                                isExistingEntry = isExisting,
                                onValueChange = onValueChange,
                                onNumericDraftChange = onNumericDraftChange,
                                onUndoField = onUndoField,
                                onClearField = onClearField,
                                onAddListItem = onAddListItem,
                                onRemoveListItem = onRemoveListItem,
                                onOpenEntryPicker = onOpenEntryPicker,
                                onRemoveRelation = onRemoveRelation,
                                onToggleExpandRelations = onToggleExpandRelations,
                                onOpenRowEditor = onOpenRowEditor,
                                onRemoveRow = onRemoveRow,
                                onUndoRemoveRow = onUndoRemoveRow,
                                onLoadMoreRows = onLoadMoreRows,
                                onOpenColorPicker = onOpenColorPicker,
                                onOpenDatePicker = onOpenDatePicker,
                                onOpenTimePicker = onOpenTimePicker,
                                onPickImages = onPickImages,
                                onRemoveImage = onRemoveImage,
                                onUndoRemoveImage = onUndoRemoveImage,
                                onMoveSavedImage = onMoveSavedImage,
                                onOpenImageDetails = onOpenImageDetails,
                            )
                        }
                    } else {
                        card.fields.forEachIndexed { fIdx, field ->
                            if (fIdx > 0) HorizontalDivider(color = colors.borderPrimary)
                            EditableFieldRenderer(
                                field = field,
                                displayName = field.name,
                                state = state,
                                isExistingEntry = isExisting,
                                onValueChange = onValueChange,
                                onNumericDraftChange = onNumericDraftChange,
                                onUndoField = onUndoField,
                                onClearField = onClearField,
                                onAddListItem = onAddListItem,
                                onRemoveListItem = onRemoveListItem,
                                onOpenEntryPicker = onOpenEntryPicker,
                                onRemoveRelation = onRemoveRelation,
                                onToggleExpandRelations = onToggleExpandRelations,
                                onOpenRowEditor = onOpenRowEditor,
                                onRemoveRow = onRemoveRow,
                                onUndoRemoveRow = onUndoRemoveRow,
                                onLoadMoreRows = onLoadMoreRows,
                                onOpenColorPicker = onOpenColorPicker,
                                onOpenDatePicker = onOpenDatePicker,
                                onOpenTimePicker = onOpenTimePicker,
                                onPickImages = onPickImages,
                                onRemoveImage = onRemoveImage,
                                onUndoRemoveImage = onUndoRemoveImage,
                                onMoveSavedImage = onMoveSavedImage,
                                onOpenImageDetails = onOpenImageDetails,
                            )
                        }
                    }
                }
            }
        }

        item(key = "editor_bottom_spacer") {
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}

@Composable
private fun EditableFieldRenderer(
    field: EditableField,
    displayName: String,
    state: CatalogEditorUiState,
    isExistingEntry: Boolean,
    onValueChange: (String, ContributionValue) -> Unit,
    onNumericDraftChange: (String, EditableFieldKind, String) -> Unit,
    onUndoField: (String) -> Unit,
    onClearField: (String) -> Unit,
    onAddListItem: (String, String) -> Unit,
    onRemoveListItem: (String, Int) -> Unit,
    onOpenEntryPicker: (EditableField, Boolean) -> Unit,
    onRemoveRelation: (String, Int) -> Unit,
    onToggleExpandRelations: (String) -> Unit,
    onOpenRowEditor: (EditableField, RowDraftEntry?) -> Unit,
    onRemoveRow: (String, String) -> Unit,
    onUndoRemoveRow: (String, String) -> Unit,
    onLoadMoreRows: (String) -> Unit,
    onOpenColorPicker: (EditableField) -> Unit,
    onOpenDatePicker: (EditableField) -> Unit,
    onOpenTimePicker: (EditableField) -> Unit,
    onPickImages: (EditableField) -> Unit,
    onRemoveImage: (String, EditableImage, Boolean) -> Unit,
    onUndoRemoveImage: (String, String) -> Unit,
    onMoveSavedImage: (String, Int, Int) -> Unit,
    onOpenImageDetails: (EditableImage) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val value = state.values[field.field] ?: ContributionValue.Null
    val isDirty = state.isFieldDirty(field)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Header line with field name, Needs Review tag, Undo & Clear actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (field.isRequired) "$displayName *" else displayName,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (field.waitsForReview) {
                    Text(
                        text = stringResource(R.string.contrib_needs_review),
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.bgPrimary)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isDirty) {
                    IconButton(onClick = { onUndoField(field.field) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.contrib_action_undo), tint = colors.tint, modifier = Modifier.size(16.dp))
                    }
                }
                if (!field.isRequired && !value.isEmpty && field.kind !in setOf(
                        EditableFieldKind.SWITCH,
                        EditableFieldKind.LIST,
                        EditableFieldKind.RELATIONS,
                        EditableFieldKind.ROWS,
                        EditableFieldKind.IMAGES,
                    )
                ) {
                    IconButton(onClick = { onClearField(field.field) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.contrib_action_clear), tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        val conflictedValue = state.conflictedValues[field.field]
            ?: state.conflictedValues["${field.field}_order"].takeIf { field.kind == EditableFieldKind.IMAGES }
        if (conflictedValue != null) {
            Text(
                text = stringResource(
                    R.string.contrib_conflict_field_fmt,
                    conflictedValue.ifBlank { stringResource(R.string.contrib_none_value) },
                ),
                color = Color(0xFFEF4444),
                fontSize = 12.sp,
            )
        }

        when (field.kind) {
            EditableFieldKind.TEXT,
            EditableFieldKind.NUMBER,
            EditableFieldKind.DECIMAL -> {
                val isNumeric = field.kind == EditableFieldKind.NUMBER || field.kind == EditableFieldKind.DECIMAL
                val kbType = when {
                    field.kind == EditableFieldKind.NUMBER -> KeyboardType.Number
                    field.kind == EditableFieldKind.DECIMAL -> KeyboardType.Decimal
                    field.field.lowercase().endsWith("url") -> KeyboardType.Uri
                    else -> KeyboardType.Text
                }
                val textValue = if (isNumeric) {
                    state.rawTextDrafts[field.field] ?: value.stringValue.orEmpty()
                } else {
                    value.stringValue.orEmpty()
                }
                OutlinedTextField(
                    value = textValue,
                    onValueChange = { raw ->
                        if (isNumeric) {
                            onNumericDraftChange(field.field, field.kind!!, raw)
                        } else {
                            val cleaned = raw.replace("\n", " ")
                            onValueChange(field.field, if (cleaned.isEmpty()) ContributionValue.Null else ContributionValue.Str(cleaned))
                        }
                    },
                    prefix = field.prefix?.let { p -> { Text(isolateLtr(p), color = colors.textSecondary, fontSize = 12.sp) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = kbType),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.tint,
                        unfocusedBorderColor = colors.borderPrimary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            EditableFieldKind.LONG_TEXT -> {
                OutlinedTextField(
                    value = value.stringValue.orEmpty(),
                    onValueChange = { raw ->
                        onValueChange(field.field, if (raw.isEmpty()) ContributionValue.Null else ContributionValue.Str(raw))
                    },
                    minLines = 3,
                    maxLines = 8,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.tint,
                        unfocusedBorderColor = colors.borderPrimary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            EditableFieldKind.SWITCH -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (value.boolValue == true) stringResource(R.string.contrib_switch_on) else stringResource(R.string.contrib_switch_off),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                    Switch(
                        checked = value.boolValue == true,
                        onCheckedChange = { onValueChange(field.field, ContributionValue.Bool(it)) },
                    )
                }
            }

            EditableFieldKind.CHOICE -> {
                var expanded by remember { mutableStateOf(false) }
                val selectedLabel = field.choices?.firstOrNull { it.value == value }?.name
                    ?: stringResource(R.string.contrib_none_value)
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { expanded = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(selectedLabel, color = colors.textPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.textSecondary)
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        containerColor = colors.bgSecondary,
                    ) {
                        if (!field.isRequired) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.contrib_none_value), color = colors.textSecondary) },
                                onClick = {
                                    onValueChange(field.field, ContributionValue.Null)
                                    expanded = false
                                },
                            )
                        }
                        field.choices.orEmpty().forEach { choice ->
                            DropdownMenuItem(
                                text = { Text(choice.name, color = colors.textPrimary) },
                                onClick = {
                                    onValueChange(field.field, choice.value)
                                    expanded = false
                                },
                            )
                        }
                    }
                }
            }

            EditableFieldKind.COLOR -> {
                val hex = value.stringValue
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(10.dp))
                        .clickable { onOpenColorPicker(field) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = isolateLtr(hex ?: stringResource(R.string.contrib_none_value)),
                        color = if (hex != null) colors.textPrimary else colors.textSecondary,
                        fontSize = 14.sp,
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(parseHexColorOrNull(hex) ?: colors.bgPrimary)
                            .border(1.dp, colors.borderPrimary, CircleShape),
                    )
                }
            }

            EditableFieldKind.DATE,
            EditableFieldKind.DATE_TIME,
            EditableFieldKind.TIME -> {
                val formatted = value.stringValue
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(10.dp))
                        .clickable {
                            if (field.kind == EditableFieldKind.TIME) onOpenTimePicker(field)
                            else onOpenDatePicker(field)
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = isolateLtr(formatted ?: stringResource(R.string.contrib_none_value)),
                        color = if (formatted != null) colors.textPrimary else colors.textSecondary,
                        fontSize = 14.sp,
                    )
                    Icon(Icons.Default.DateRange, contentDescription = null, tint = colors.tint, modifier = Modifier.size(18.dp))
                }
            }

            EditableFieldKind.ENTRY -> {
                val rawKey = value.stringValue
                val label = if (rawKey != null) {
                    state.relationLabels["${field.field}:$rawKey"]
                        ?: field.entries?.firstOrNull { it.value == value }?.name
                        ?: rawKey
                } else stringResource(R.string.contrib_none_value)
                OutlinedButton(
                    onClick = { if (isExistingEntry) onOpenEntryPicker(field, false) },
                    enabled = isExistingEntry,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(label, color = if (isExistingEntry) colors.textPrimary else colors.textSecondary, modifier = Modifier.weight(1f))
                }
            }

            EditableFieldKind.LIST -> {
                val items = value.arrayValue.orEmpty().mapNotNull { it.stringValue }
                var draftText by remember(field.field) { mutableStateOf("") }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgPrimary)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = isolateLtr(item), color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveListItem(field.field, idx) }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.contrib_action_remove), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = { Text(stringResource(R.string.contrib_add_to_field_fmt, displayName), color = colors.textSecondary, fontSize = 13.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (field.field.lowercase().endsWith("_urls")) KeyboardType.Uri else KeyboardType.Text,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (draftText.isNotBlank()) {
                                        onAddListItem(field.field, draftText)
                                        draftText = ""
                                    }
                                },
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.tint,
                                unfocusedBorderColor = colors.borderPrimary,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                if (draftText.isNotBlank()) {
                                    onAddListItem(field.field, draftText)
                                    draftText = ""
                                }
                            },
                        ) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.contrib_action_add), tint = colors.tint)
                        }
                    }
                }
            }

            EditableFieldKind.RELATIONS -> {
                val items = value.arrayValue.orEmpty()
                val expanded = field.field in state.expandedRelationFields
                val visible = if (expanded) items else items.take(10)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    visible.forEachIndexed { idx, item ->
                        val k = item.stringValue.orEmpty()
                        val label = state.relationLabels["${field.field}:$k"]
                            ?: field.entries?.firstOrNull { it.value == item }?.name
                            ?: k
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgPrimary)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(text = label, color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onRemoveRelation(field.field, idx) }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.contrib_action_remove), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    if (!expanded && items.size > 10) {
                        TextButton(onClick = { onToggleExpandRelations(field.field) }) {
                            Text(stringResource(R.string.contrib_show_more_fmt, items.size - 10), color = colors.tint)
                        }
                    }
                    if (isExistingEntry) {
                        OutlinedButton(
                            onClick = { onOpenEntryPicker(field, true) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.contrib_add_to_field_fmt, displayName), color = colors.tint)
                        }
                    }
                }
            }

            EditableFieldKind.ROWS -> {
                val rows = state.rowsByField[field.field].orEmpty()
                val totalCount = state.rowTotalCountByField[field.field] ?: rows.size
                val savedLoaded = rows.count { !it.isAdded }
                val loadingMore = field.field in state.loadingMoreRowsFields

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgPrimary)
                                .alpha(if (row.isRemoved) 0.5f else 1f)
                                .clickable(enabled = isExistingEntry && !row.isRemoved) {
                                    onOpenRowEditor(field, row)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!row.description.imageURL.isNullOrBlank()) {
                                AsyncImage(
                                    model = row.description.imageURL,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.description.text,
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = when {
                                    row.isRemoved -> stringResource(R.string.contrib_status_removed)
                                    row.isAdded -> stringResource(R.string.contrib_status_new)
                                    else -> row.description.detail
                                }
                                if (!subtitle.isNullOrBlank()) {
                                    Text(text = subtitle, color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (row.isRemoved) {
                                IconButton(onClick = { onUndoRemoveRow(field.field, row.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.contrib_action_undo), tint = colors.tint, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                IconButton(onClick = { onRemoveRow(field.field, row.id) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.contrib_action_remove), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    if (savedLoaded < totalCount) {
                        TextButton(
                            onClick = { onLoadMoreRows(field.field) },
                            enabled = !loadingMore,
                        ) {
                            if (loadingMore) {
                                CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Text(stringResource(R.string.contrib_show_more_fmt, totalCount - savedLoaded), color = colors.tint)
                            }
                        }
                    }

                    if (isExistingEntry) {
                        OutlinedButton(
                            onClick = { onOpenRowEditor(field, null) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.contrib_add_to_field_fmt, displayName), color = colors.tint)
                        }
                    }
                }
            }

            EditableFieldKind.IMAGES -> {
                val saved = state.savedImagesByField[field.field].orEmpty()
                val staged = state.stagedImagesByField[field.field].orEmpty()
                val removedUuids = state.removedImageUuidsByField[field.field].orEmpty()
                val inFlight = state.inFlightUploads.filter { it.fieldKey == field.field }
                val remaining = state.remainingImageSlots(field.field)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    saved.forEachIndexed { idx, img ->
                        val isRemoved = img.uuid in removedUuids
                        val isEdited = img.uuid in state.editedImageMetaByUuid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.bgPrimary)
                                .alpha(if (isRemoved) 0.5f else 1f)
                                .clickable(enabled = !isRemoved) { onOpenImageDetails(img) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AsyncImage(
                                model = img.thumbnailURL ?: img.url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 44.dp, height = 62.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = isolateLtr("${img.width ?: "?"}×${img.height ?: "?"}"),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                val status = when {
                                    isRemoved -> stringResource(R.string.contrib_status_removed)
                                    isEdited -> stringResource(R.string.contrib_status_edited)
                                    else -> img.mimeType.orEmpty()
                                }
                                if (status.isNotBlank()) {
                                    Text(text = status, color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                            if (!isRemoved && saved.size > 1) {
                                if (idx > 0) {
                                    IconButton(onClick = { onMoveSavedImage(field.field, idx, idx - 1) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                if (idx < saved.lastIndex) {
                                    IconButton(onClick = { onMoveSavedImage(field.field, idx, idx + 1) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (isRemoved) {
                                IconButton(onClick = { onUndoRemoveImage(field.field, img.uuid) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(R.string.contrib_action_undo), tint = colors.tint, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                IconButton(onClick = { onRemoveImage(field.field, img, false) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.contrib_action_remove), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    staged.forEach { img ->
                        val previewUrl = img.thumbnailURL ?: img.url
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.tint.copy(alpha = 0.08f))
                                .border(1.dp, colors.tint.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (!previewUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = previewUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 44.dp, height = 62.dp)
                                        .clip(RoundedCornerShape(6.dp)),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = stringResource(R.string.contrib_status_new), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(text = isolateLtr(img.mimeType ?: "image"), color = colors.textSecondary, fontSize = 11.sp)
                            }
                            IconButton(onClick = { onRemoveImage(field.field, img, true) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.contrib_action_remove), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    inFlight.forEach { upload ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.bgPrimary)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(text = stringResource(R.string.contrib_uploading_images), color = colors.textSecondary, fontSize = 12.sp)
                            LinearProgressIndicator(
                                progress = { upload.progress },
                                color = colors.tint,
                                trackColor = colors.borderPrimary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (isExistingEntry && remaining > 0) {
                        OutlinedButton(
                            onClick = { onPickImages(field) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = colors.tint, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.contrib_add_image_fmt, remaining), color = colors.tint)
                        }
                    }
                }
            }

            else -> Unit
        }

        if (!field.help.isNullOrBlank()) {
            Text(
                text = field.help.orEmpty(),
                color = colors.textSecondary,
                fontSize = 11.sp,
            )
        }
    }
}
