package app.kurozora.ui.screens.contribution.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraPullToRefreshBox
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.screens.contribution.components.ContributionEmptyCard
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.screens.contribution.components.IdentityConfirmationDialog
import app.kurozora.ui.screens.contribution.components.ReasonPromptDialog
import app.kurozora.ui.screens.contribution.components.formatContributionEpoch
import app.kurozora.ui.screens.contribution.editor.CatalogEditorSearchPickerDialog
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.ContributionKind
import kurozorakit.data.enums.ContributionStatus
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.EpisodeToolForm
import kurozorakit.data.models.contribution.LockableField
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TOKYO_ZONE: ZoneId = ZoneId.of("Asia/Tokyo")
private val TOKYO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

private fun parseInitialTokyoDateMillis(raw: String?): Long? {
    val datePart = raw?.trim()?.substringBefore('T')?.substringBefore(' ')?.take(10) ?: return null
    return runCatching {
        LocalDate.parse(datePart, TOKYO_DATE_FMT).atStartOfDay(TOKYO_ZONE).toInstant().toEpochMilli()
    }.getOrNull()
}

private fun parseInitialTokyoHourMinute(raw: String?): Pair<Int, Int> {
    val text = raw?.trim().orEmpty()
    val timePart = when {
        'T' in text -> text.substringAfter('T')
        ' ' in text -> text.substringAfter(' ')
        else -> text
    }
    val parts = timePart.split(':')
    val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 0
    val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    return hour to minute
}

// ─── Entry Locks Screen ───────────────────────────────────────────────────────

@Composable
fun EntryLocksScreen(
    appState: KurozoraAppState,
    kind: ContributionEntryKind,
    entryId: String,
    routeSessionId: String? = null,
    viewModel: EntryLocksViewModel = kurozoraViewModel(key = "locks_${kind.rawValue}_$entryId"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    var showNewLockDialog by remember { mutableStateOf(false) }

    LaunchedEffect(kind, entryId, routeSessionId) {
        viewModel.load(kind, entryId, silent = true)
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(
            title = stringResource(R.string.contrib_locks_title),
            onBack = { appState.navigateBack() },
            actions = {
                TextButton(onClick = { showNewLockDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = colors.tint, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.contrib_locks_add), color = colors.tint, fontWeight = FontWeight.Bold)
                }
            },
        )
        HorizontalDivider(color = colors.borderPrimary)

        when {
            state.isLoading && state.locks.isEmpty() -> {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(3) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(96.dp)) }
                }
            }
            state.error != null && state.locks.isEmpty() -> {
                ErrorState(message = state.error.orEmpty(), onRetry = { viewModel.load(kind, entryId, forceRefresh = true) })
            }
            state.locks.isEmpty() -> {
                ContributionEmptyCard(
                    title = stringResource(R.string.contrib_locks_empty_title),
                    subtitle = stringResource(R.string.contrib_locks_empty_subtitle),
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "locks_top") { Spacer(modifier = Modifier.height(6.dp)) }
                    itemsIndexed(state.locks, key = { i, item -> "${item.id}_$i" }) { _, lock ->
                        val a = lock.attributes
                        val scopeText = when {
                            a.blocksImporters && a.blocksContributors -> stringResource(R.string.contrib_lock_scope_both)
                            a.blocksImporters -> stringResource(R.string.contrib_lock_scope_importers)
                            else -> stringResource(R.string.contrib_lock_scope_contributors)
                        }
                        val isReleased = a.releasedAt != null
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(a.name.ifBlank { a.field ?: stringResource(R.string.contrib_lock_whole_title) }, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                if (isReleased) {
                                    Text(stringResource(R.string.contrib_lock_released), color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                            Text(scopeText, color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            if (!a.reason.isNullOrBlank()) {
                                Text(a.reason.orEmpty(), color = colors.textSecondary, fontSize = 12.sp)
                            }
                            a.upstreamValues.forEach { uv ->
                                Text(
                                    text = "${uv.importer}: ${uv.value ?: "—"}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                            if (!isReleased) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(
                                        onClick = { viewModel.releaseLock(lock.id) },
                                        enabled = lock.id !in state.releasingIds,
                                    ) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(stringResource(R.string.contrib_lock_release), color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    item(key = "locks_bottom") { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }

    if (showNewLockDialog) {
        NewLockDialog(
            fields = state.lockableFields,
            isSubmitting = state.isSubmitting,
            identityError = state.identityError,
            onSubmit = { fieldKey, importers, contributors, reason, password ->
                viewModel.lockField(fieldKey, importers, contributors, reason, password) {
                    showNewLockDialog = false
                }
            },
            onDismiss = {
                viewModel.clearIdentityError()
                showNewLockDialog = false
            },
        )
    }
}

@Composable
private fun NewLockDialog(
    fields: List<LockableField>,
    isSubmitting: Boolean,
    identityError: String?,
    onSubmit: (fieldKey: String?, importers: Boolean, contributors: Boolean, reason: String, password: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var selected by remember(fields) { mutableStateOf(fields.firstOrNull { it.key != null } ?: fields.firstOrNull()) }
    var menuOpen by remember { mutableStateOf(false) }
    var blocksImporters by remember { mutableStateOf(true) }
    var blocksContributors by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    var askWholeTitlePassword by remember { mutableStateOf(false) }

    val canSubmit = selected != null && (blocksImporters || blocksContributors) && reason.isNotBlank() && !isSubmitting

    if (askWholeTitlePassword) {
        IdentityConfirmationDialog(
            title = stringResource(R.string.contrib_lock_whole_confirm_title),
            message = stringResource(R.string.contrib_lock_whole_confirm_message),
            confirmLabel = stringResource(R.string.contrib_locks_add),
            isDestructive = true,
            isSubmitting = isSubmitting,
            errorMessage = identityError,
            onDismiss = { askWholeTitlePassword = false },
            onConfirmPassword = { pw ->
                onSubmit(null, blocksImporters, blocksContributors, reason, pw)
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = colors.bgSecondary,
        title = { Text(stringResource(R.string.contrib_locks_add), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(selected?.name ?: stringResource(R.string.contrib_lock_whole_title), color = colors.textPrimary, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = colors.bgSecondary) {
                        fields.forEach { f ->
                            DropdownMenuItem(
                                text = { Text(f.name, color = colors.textPrimary) },
                                onClick = {
                                    selected = f
                                    menuOpen = false
                                },
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.contrib_lock_block_importers), color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = blocksImporters, onCheckedChange = { blocksImporters = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.contrib_lock_block_contributors), color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = blocksContributors, onCheckedChange = { blocksContributors = it })
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 255) reason = it },
                    label = { Text(stringResource(R.string.contrib_reason_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = colors.textSecondary) }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selected?.key == null) {
                        askWholeTitlePassword = true
                    } else {
                        onSubmit(selected?.key, blocksImporters, blocksContributors, reason, null)
                    }
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
            ) {
                Text(stringResource(R.string.contrib_locks_add), fontWeight = FontWeight.Bold)
            }
        },
    )
}

// ─── Refresh from Sources Screen ──────────────────────────────────────────────

@Composable
fun RefreshSourcesScreen(
    appState: KurozoraAppState,
    kind: ContributionEntryKind,
    entryId: String,
    routeSessionId: String? = null,
    viewModel: RefreshSourcesViewModel = kurozoraViewModel(key = "refresh_${kind.rawValue}_$entryId"),
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val state by viewModel.state.collectAsState()

    LaunchedEffect(kind, entryId, routeSessionId) { viewModel.load(kind, entryId) }
    LaunchedEffect(state.submitted) {
        if (state.submitted) {
            viewModel.consumeSubmitted()
            appState.notifyCatalogMutated(kind, entryId)
            appState.presentAlert(
                title = resources.getString(R.string.contrib_refresh_title),
                message = resources.getString(R.string.contrib_refresh_started_message),
            )
            appState.navigateBack()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(title = stringResource(R.string.contrib_refresh_title), onBack = { appState.navigateBack() })
        HorizontalDivider(color = colors.borderPrimary)

        when {
            state.isLoading -> Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(72.dp)) }
            }
            state.error != null -> ErrorState(message = state.error.orEmpty(), onRetry = { viewModel.load(kind, entryId) })
            else -> {
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "ref_top") { Spacer(modifier = Modifier.height(6.dp)) }
                    itemsIndexed(state.sources, key = { i, s -> "${s.key}_$i" }) { _, src ->
                        val available = src.missing == null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp))
                                .clickable(enabled = available) { viewModel.toggleSource(src.key) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(src.name, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = src.missing ?: src.detail,
                                    color = if (available) colors.textSecondary else Color(0xFFF59E0B),
                                    fontSize = 12.sp,
                                )
                            }
                            if (available) {
                                Checkbox(
                                    checked = src.key in state.selectedKeys,
                                    onCheckedChange = { viewModel.toggleSource(src.key) },
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = colors.borderPrimary)
                Box(modifier = Modifier.fillMaxWidth().background(colors.bgSecondary).padding(16.dp)) {
                    Button(
                        onClick = { viewModel.submit() },
                        enabled = state.selectedKeys.isNotEmpty() && !state.isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.isSubmitting) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        else Text(stringResource(R.string.contrib_refresh_action), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ─── Season Episode Tools Screen (Asia/Tokyo dateTime) ────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeToolsScreen(
    appState: KurozoraAppState,
    seasonId: String,
    routeSessionId: String? = null,
    viewModel: EpisodeToolsViewModel = kurozoraViewModel(key = "ep_tools_$seasonId"),
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val state by viewModel.state.collectAsState()
    var toolMenuOpen by remember { mutableStateOf(false) }
    var activeSearchField by remember { mutableStateOf<EpisodeToolForm.Field?>(null) }
    var activeDateField by remember { mutableStateOf<EpisodeToolForm.Field?>(null) }
    var activeTimePair by remember { mutableStateOf<Pair<EpisodeToolForm.Field, String>?>(null) }

    LaunchedEffect(seasonId, routeSessionId) { viewModel.load(seasonId) }
    LaunchedEffect(state.applied) {
        if (state.applied) {
            viewModel.consumeApplied()
            appState.notifyCatalogMutated(ContributionEntryKind.SEASON, seasonId)
            appState.presentAlert(
                title = resources.getString(R.string.contrib_episode_tools_title),
                message = resources.getString(R.string.contrib_episode_tools_applied),
            )
            appState.navigateBack()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(title = stringResource(R.string.contrib_episode_tools_title), onBack = { appState.navigateBack() })
        HorizontalDivider(color = colors.borderPrimary)

        val form = state.form
        if (state.isLoading && form == null) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(84.dp)) }
            }
        } else if (state.error != null && form == null) {
            ErrorState(message = state.error.orEmpty(), onRetry = { viewModel.load(seasonId) })
        } else if (form != null) {
            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "tool_selector") {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val toolName = form.tools.firstOrNull { it.key == state.selectedTool }?.name ?: state.selectedTool
                        OutlinedButton(onClick = { toolMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(toolName, color = colors.textPrimary, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = toolMenuOpen, onDismissRequest = { toolMenuOpen = false }, containerColor = colors.bgSecondary) {
                            form.tools.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text(t.name, color = colors.textPrimary) },
                                    onClick = {
                                        toolMenuOpen = false
                                        viewModel.selectTool(t.key)
                                    },
                                )
                            }
                        }
                    }
                    if (form.description.isNotBlank()) {
                        Text(form.description, color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }

                itemsIndexed(form.fields, key = { i, f -> "${f.key}_$i" }) { _, field ->
                    val curVal = state.options[field.key].orEmpty()
                    when (field.kind) {
                        "choice" -> {
                            var open by remember { mutableStateOf(false) }
                            val label = field.choices?.firstOrNull { it.value == curVal }?.name ?: curVal.ifEmpty { stringResource(R.string.contrib_select_value) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("${field.name}: $label", color = colors.textPrimary, modifier = Modifier.weight(1f))
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                                }
                                DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = colors.bgSecondary) {
                                    field.choices.orEmpty().forEach { ch ->
                                        DropdownMenuItem(
                                            text = { Text(ch.name, color = colors.textPrimary) },
                                            onClick = {
                                                open = false
                                                viewModel.updateOption(field.key, ch.value)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        "search" -> {
                            OutlinedButton(onClick = { activeSearchField = field }, modifier = Modifier.fillMaxWidth()) {
                                Text("${field.name}: ${curVal.ifEmpty { stringResource(R.string.contrib_select_value) }}", color = colors.textPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                        "dateTime" -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(10.dp))
                                    .clickable { activeDateField = field }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(field.name, color = colors.textSecondary, fontSize = 11.sp)
                                    Text(isolateLtr(curVal.ifEmpty { field.placeholder ?: stringResource(R.string.contrib_none_value) }), color = colors.textPrimary, fontSize = 14.sp)
                                }
                                Icon(Icons.Default.DateRange, contentDescription = null, tint = colors.tint)
                            }
                        }
                        else -> {
                            OutlinedTextField(
                                value = curVal,
                                onValueChange = { viewModel.updateOption(field.key, it) },
                                label = { Text(field.name) },
                                placeholder = field.placeholder?.let { p -> { Text(p) } },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (field.kind == "number") KeyboardType.Number else KeyboardType.Text,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (form.blockers.isNotEmpty()) {
                    item(key = "ep_blockers") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            form.blockers.forEach { b ->
                                Text(b, color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                if (form.summary.isNotBlank() || form.rows.isNotEmpty()) {
                    item(key = "ep_preview") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (form.summary.isNotBlank()) {
                                Text(form.summary, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            form.rows.forEach { r ->
                                Text(r.title, color = colors.textPrimary, fontSize = 13.sp)
                                if (!r.detail.isNullOrBlank()) {
                                    Text(r.detail.orEmpty(), color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                if (form.takesNote) {
                    item(key = "ep_note") {
                        OutlinedTextField(
                            value = state.note,
                            onValueChange = { viewModel.updateNote(it) },
                            label = { Text(stringResource(R.string.contrib_note_label)) },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item(key = "ep_bottom") { Spacer(modifier = Modifier.height(20.dp)) }
            }

            HorizontalDivider(color = colors.borderPrimary)
            Box(modifier = Modifier.fillMaxWidth().background(colors.bgSecondary).padding(16.dp)) {
                Button(
                    onClick = { viewModel.apply() },
                    enabled = form.canApply && !state.isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.isSubmitting) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    else Text(stringResource(R.string.contrib_action_apply), fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    val sf = activeSearchField
    if (sf != null) {
        CatalogEditorSearchPickerDialog(
            title = sf.name,
            results = state.searchResults,
            isSearching = state.isSearching,
            onQueryChange = { q -> viewModel.searchField(sf.key, q) },
            onSelect = { m ->
                m.value.stringValue?.let { viewModel.updateOption(sf.key, it, resetDependentChoices = true) }
                activeSearchField = null
            },
            onDismiss = { activeSearchField = null },
        )
    }

    val df = activeDateField
    if (df != null) {
        val initialMillis = remember(df.key, state.options[df.key]) {
            parseInitialTokyoDateMillis(state.options[df.key])
        }
        val dateState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { activeDateField = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ms = dateState.selectedDateMillis
                        if (ms != null) {
                            val jstDate = Instant.ofEpochMilli(ms).atZone(TOKYO_ZONE).toLocalDate().format(TOKYO_DATE_FMT)
                            activeDateField = null
                            activeTimePair = df to jstDate
                        } else activeDateField = null
                    },
                ) { Text(stringResource(R.string.action_ok), color = colors.tint) }
            },
            dismissButton = {
                TextButton(onClick = { activeDateField = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        ) { DatePicker(state = dateState) }
    }

    val tp = activeTimePair
    if (tp != null) {
        val (field, jstDate) = tp
        val (initHour, initMinute) = remember(field.key, state.options[field.key]) {
            parseInitialTokyoHourMinute(state.options[field.key])
        }
        val timeState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { activeTimePair = null },
            containerColor = colors.bgSecondary,
            title = { Text("${field.name} (JST)", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { TimePicker(state = timeState) },
            dismissButton = { TextButton(onClick = { activeTimePair = null }) { Text(stringResource(R.string.action_cancel)) } },
            confirmButton = {
                TextButton(
                    onClick = {
                        val formatted = String.format(Locale.US, "%sT%02d:%02d", jstDate, timeState.hour, timeState.minute)
                        viewModel.updateOption(field.key, formatted)
                        activeTimePair = null
                    },
                ) { Text(stringResource(R.string.action_ok), color = colors.tint, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

// ─── Renumber Episodes Screen ─────────────────────────────────────────────────

@Composable
fun RenumberEpisodesScreen(
    appState: KurozoraAppState,
    seasonId: String,
    routeSessionId: String? = null,
    viewModel: RenumberEpisodesViewModel = kurozoraViewModel(key = "renumber_$seasonId"),
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val state by viewModel.state.collectAsState()

    LaunchedEffect(seasonId, routeSessionId) { viewModel.load(seasonId) }
    LaunchedEffect(state.applied) {
        if (state.applied) {
            viewModel.consumeApplied()
            appState.notifyCatalogMutated(ContributionEntryKind.SEASON, seasonId)
            appState.presentAlert(
                title = resources.getString(R.string.contrib_renumber_title),
                message = resources.getString(R.string.contrib_renumber_applied),
            )
            appState.navigateBack()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(title = stringResource(R.string.contrib_renumber_title), onBack = { appState.navigateBack() })
        HorizontalDivider(color = colors.borderPrimary)

        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "rn_opts") {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.setOrder(false) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (!state.isAiredOrder) colors.tint.copy(alpha = 0.16f) else Color.Transparent,
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.contrib_renumber_current_order), color = colors.textPrimary) }
                        OutlinedButton(
                            onClick = { viewModel.setOrder(true) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (state.isAiredOrder) colors.tint.copy(alpha = 0.16f) else Color.Transparent,
                            ),
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.contrib_renumber_air_date), color = colors.textPrimary) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.contrib_renumber_overall), color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Switch(checked = state.isNumberingOverall, onCheckedChange = { viewModel.setNumberOverall(it) })
                    }
                }
            }

            if (state.isLoading) {
                item(key = "rn_load") { ShimmerCard(modifier = Modifier.fillMaxWidth().height(90.dp)) }
            } else if (state.preview.isEmpty()) {
                item(key = "rn_empty") {
                    Text(
                        text = stringResource(R.string.contrib_renumber_no_changes),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            } else {
                itemsIndexed(state.preview, key = { i, ep -> "${ep.episodeID}_$i" }) { _, ep ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                    ) {
                        Text(ep.title ?: ep.episodeID, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            text = isolateLtr("${ep.oldNumber ?: "?"} → ${ep.newNumber ?: "?"} · overall ${ep.oldNumberTotal ?: "?"} → ${ep.newNumberTotal ?: "?"}"),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            item(key = "rn_note") {
                OutlinedTextField(
                    value = state.note,
                    onValueChange = { viewModel.updateNote(it) },
                    label = { Text(stringResource(R.string.contrib_note_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "rn_bottom") { Spacer(modifier = Modifier.height(20.dp)) }
        }

        HorizontalDivider(color = colors.borderPrimary)
        Box(modifier = Modifier.fillMaxWidth().background(colors.bgSecondary).padding(16.dp)) {
            Button(
                onClick = { viewModel.submit() },
                enabled = state.preview.isNotEmpty() && state.note.isNotBlank() && !state.isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = colors.tint, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.contrib_action_apply), fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ─── Entry Removal (Delete / Merge) Screen ────────────────────────────────────

@Composable
fun EntryRemovalScreen(
    appState: KurozoraAppState,
    kind: ContributionEntryKind,
    entryId: String,
    mode: EntryRemovalMode,
    routeSessionId: String? = null,
    viewModel: EntryRemovalViewModel = kurozoraViewModel(key = "removal_${mode}_${kind.rawValue}_$entryId"),
) {
    val colors = LocalKurozoraColors.current
    val resources = LocalResources.current
    val state by viewModel.state.collectAsState()
    var showSearchPicker by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var approvingPending by remember { mutableStateOf(false) }

    LaunchedEffect(kind, entryId, mode, routeSessionId) { viewModel.load(kind, entryId, mode) }
    LaunchedEffect(state.completed) {
        if (state.completed) {
            viewModel.consumeCompleted()
            appState.notifyCatalogMutated(kind, entryId)
            appState.presentAlert(
                title = resources.getString(if (mode == EntryRemovalMode.DELETE) R.string.contrib_delete_title else R.string.contrib_merge_title),
                message = resources.getString(R.string.contrib_removal_submitted),
            )
            appState.navigateBack()
        }
    }

    val title = stringResource(if (mode == EntryRemovalMode.DELETE) R.string.contrib_delete_title else R.string.contrib_merge_title)

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(title = title, onBack = { appState.navigateBack() })
        HorizontalDivider(color = colors.borderPrimary)

        val pending = state.pendingContribution
        if (state.isLoading) {
            Column(modifier = Modifier.padding(16.dp)) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(120.dp)) }
        } else if (state.error != null) {
            ErrorState(message = state.error.orEmpty(), onRetry = { viewModel.load(kind, entryId, mode) })
        } else if (pending != null) {
            val requesterId = pending.relationships?.users?.data?.firstOrNull()?.id
            val isRequester = requesterId != null && requesterId == appState.currentUserId
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.contrib_removal_pending_summary, formatContributionEpoch(pending.attributes.takesEffectAt)),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
                if (!pending.attributes.note.isNullOrBlank()) {
                    Text(pending.attributes.note.orEmpty(), color = colors.textSecondary, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isRequester || appState.isSuperAdmin) {
                        OutlinedButton(onClick = { viewModel.cancelPending() }, modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRequester) stringResource(R.string.contrib_action_withdraw) else stringResource(R.string.contrib_action_reject),
                                color = colors.textPrimary,
                            )
                        }
                    }
                    if (appState.isSuperAdmin) {
                        Button(
                            onClick = {
                                approvingPending = true
                                showConfirmPassword = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = stringResource(if (mode == EntryRemovalMode.DELETE) R.string.contrib_delete_now else R.string.contrib_merge_now),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "rem_top") { Spacer(modifier = Modifier.height(6.dp)) }

                if (mode == EntryRemovalMode.DELETE) {
                    item(key = "del_dups") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.contrib_delete_duplicates_label), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            state.duplicateMatches.forEach { m ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.bgSecondary)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(m.name, color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { viewModel.removeDuplicate(m) }, modifier = Modifier.size(26.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            OutlinedButton(onClick = { showSearchPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.contrib_delete_add_duplicate), color = colors.tint)
                            }
                            Text(stringResource(R.string.contrib_delete_grace_footer), color = colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                } else {
                    item(key = "merge_keeper") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.contrib_merge_keeper_label), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            OutlinedButton(onClick = { showSearchPicker = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = state.keeperMatch?.name ?: stringResource(R.string.contrib_merge_pick_keeper),
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (state.isLoadingMergePlan) {
                                CircularProgressIndicator(color = colors.tint, modifier = Modifier.size(22.dp))
                            }
                            state.mergePlan?.let { plan ->
                                if (plan.blockers.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        plan.blockers.forEach { b ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                                                Text(b, color = Color(0xFFEF4444), fontSize = 12.sp)
                                            }
                                        }
                                    }
                                } else if (!plan.lines.isNullOrEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.bgSecondary)
                                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(stringResource(R.string.contrib_merge_what_moves), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        plan.lines.orEmpty().forEach { line ->
                                            Text("• $line", color = colors.textSecondary, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "rem_note") {
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = { viewModel.updateNote(it) },
                        label = { Text(stringResource(R.string.contrib_note_label)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val canSubmit = state.note.isNotBlank() && !state.isSubmitting && (
                mode == EntryRemovalMode.DELETE ||
                    (state.keeperMatch != null && state.mergePlan != null && state.mergePlan!!.blockers.isEmpty())
                )
            HorizontalDivider(color = colors.borderPrimary)
            Box(modifier = Modifier.fillMaxWidth().background(colors.bgSecondary).padding(16.dp)) {
                Button(
                    onClick = {
                        approvingPending = false
                        showConfirmPassword = true
                    },
                    enabled = canSubmit,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(title, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showSearchPicker) {
        CatalogEditorSearchPickerDialog(
            title = title,
            results = state.searchResults,
            isSearching = state.isSearching,
            onQueryChange = { viewModel.searchEntries(it) },
            onSelect = { m ->
                if (mode == EntryRemovalMode.DELETE) viewModel.addDuplicate(m)
                else viewModel.selectKeeper(m)
                showSearchPicker = false
            },
            onDismiss = { showSearchPicker = false },
        )
    }

    if (showConfirmPassword) {
        IdentityConfirmationDialog(
            title = title,
            message = stringResource(R.string.contrib_identity_confirm_removal),
            confirmLabel = title,
            isDestructive = true,
            isSubmitting = state.isSubmitting,
            errorMessage = state.identityError,
            onDismiss = {
                viewModel.clearIdentityError()
                showConfirmPassword = false
            },
            onConfirmPassword = { pw ->
                if (approvingPending) viewModel.approvePendingWithPassword(pw)
                else viewModel.submitWithPassword(pw)
            },
        )
    }
}

// ─── Deleted Entries Screen ───────────────────────────────────────────────────

@Composable
fun DeletedEntriesScreen(
    appState: KurozoraAppState,
    routeSessionId: String? = null,
    viewModel: DeletedEntriesViewModel = kurozoraViewModel(key = "deleted_entries_${appState.currentUserId}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    var pendingRestoreReasonFor by remember { mutableStateOf<Contribution?>(null) }
    var pendingRestoreAuthPair by remember { mutableStateOf<Pair<Contribution, String>?>(null) }
    var pendingApproveAuthFor by remember { mutableStateOf<Contribution?>(null) }

    LaunchedEffect(appState.isAuthenticated, routeSessionId) {
        if (appState.isAuthenticated) viewModel.load(silent = true)
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = state.paged.hasMore,
        isLoadingMore = state.paged.isLoadingMore,
        isInitialLoading = state.paged.isLoading,
        onLoadMore = { viewModel.loadMore() },
    )

    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        ContributionTopBar(title = stringResource(R.string.contrib_deleted_entries_title), onBack = { appState.navigateBack() })
        HorizontalDivider(color = colors.borderPrimary)

        KurozoraPullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load(forceRefresh = true) },
            enabled = appState.isAuthenticated,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "de_top") { Spacer(modifier = Modifier.height(4.dp)) }
                when {
                    state.paged.isLoading && state.paged.items.isEmpty() -> {
                        items(4) { ShimmerCard(modifier = Modifier.fillMaxWidth().height(110.dp).padding(horizontal = 16.dp)) }
                    }
                    state.paged.error != null && state.paged.items.isEmpty() -> {
                        item(key = "de_err") {
                            ErrorState(message = state.paged.error.orEmpty(), onRetry = { viewModel.load(forceRefresh = true) })
                        }
                    }
                    state.paged.items.isEmpty() -> {
                        item(key = "de_empty") {
                            ContributionEmptyCard(
                                title = stringResource(R.string.contrib_deleted_empty_title),
                                subtitle = stringResource(R.string.contrib_deleted_empty_subtitle),
                            )
                        }
                    }
                    else -> {
                        itemsIndexed(state.paged.items, key = { i, item -> "${item.id}_$i" }) { _, contrib ->
                            val attrs = contrib.attributes
                            val isMerge = attrs.kind == ContributionKind.MERGE
                            val isPending = attrs.status == ContributionStatus.PENDING
                            val requester = contrib.relationships?.users?.data?.firstOrNull()
                            val isRequester = requester?.id != null && requester.id == appState.currentUserId

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(attrs.entryName ?: stringResource(R.string.contrib_unknown_entry), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                val statusLine = buildList {
                                    if (isPending) {
                                        val whenStr = formatContributionEpoch(attrs.takesEffectAt)
                                        add(
                                            if (whenStr.isNotBlank()) whenStr
                                            else stringResource(R.string.contrib_waits_for_owner),
                                        )
                                    }
                                    requester?.attributes?.username?.takeIf { it.isNotBlank() }?.let {
                                        add(stringResource(R.string.contrib_asked_by_fmt, it))
                                    }
                                    attrs.note?.takeIf { it.isNotBlank() }?.let { add(it) }
                                }.joinToString(" · ")
                                if (statusLine.isNotBlank()) {
                                    Text(statusLine, color = colors.textSecondary, fontSize = 12.sp)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isPending) {
                                        if (isRequester || appState.isSuperAdmin) {
                                            OutlinedButton(
                                                onClick = { viewModel.cancelPending(contrib) },
                                                enabled = contrib.id !in state.busyIds,
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(if (isRequester) stringResource(R.string.contrib_action_withdraw) else stringResource(R.string.contrib_action_reject))
                                            }
                                        }
                                        if (appState.isSuperAdmin) {
                                            Button(
                                                onClick = { pendingApproveAuthFor = contrib },
                                                enabled = contrib.id !in state.busyIds,
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(stringResource(if (isMerge) R.string.contrib_merge_now else R.string.contrib_delete_now))
                                            }
                                        }
                                    } else if (attrs.status == ContributionStatus.APPLIED) {
                                        Button(
                                            onClick = { pendingRestoreReasonFor = contrib },
                                            enabled = contrib.id !in state.busyIds,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color.White),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(stringResource(if (isMerge) R.string.contrib_action_undo_merge else R.string.contrib_action_restore), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "de_footer") {
                            PaginationFooter(
                                isLoadingMore = state.paged.isLoadingMore,
                                loadMoreError = state.paged.loadMoreError,
                                hasMore = state.paged.hasMore,
                                onRetry = { viewModel.loadMore() },
                            )
                        }
                    }
                }
                item(key = "de_bottom") { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    val reasonTarget = pendingRestoreReasonFor
    if (reasonTarget != null) {
        val isMerge = reasonTarget.attributes.kind == ContributionKind.MERGE
        ReasonPromptDialog(
            title = stringResource(if (isMerge) R.string.contrib_action_undo_merge else R.string.contrib_action_restore),
            message = stringResource(R.string.contrib_restore_reason_message),
            placeholder = stringResource(R.string.contrib_reason_label),
            confirmLabel = stringResource(R.string.action_continue),
            isRequired = true,
            onDismiss = { pendingRestoreReasonFor = null },
            onConfirm = { note ->
                pendingRestoreReasonFor = null
                pendingRestoreAuthPair = reasonTarget to note
            },
        )
    }

    val restorePair = pendingRestoreAuthPair
    if (restorePair != null) {
        val (target, note) = restorePair
        val isMerge = target.attributes.kind == ContributionKind.MERGE
        IdentityConfirmationDialog(
            title = stringResource(if (isMerge) R.string.contrib_action_undo_merge else R.string.contrib_action_restore),
            message = stringResource(R.string.contrib_identity_confirm_restore),
            confirmLabel = stringResource(if (isMerge) R.string.contrib_action_undo_merge else R.string.contrib_action_restore),
            isDestructive = false,
            isSubmitting = target.id in state.busyIds,
            errorMessage = state.identityError,
            onDismiss = {
                viewModel.clearIdentityError()
                pendingRestoreAuthPair = null
            },
            onConfirmPassword = { pw ->
                viewModel.restoreOrUndo(target, note, pw) { pendingRestoreAuthPair = null }
            },
        )
    }

    val approveTarget = pendingApproveAuthFor
    if (approveTarget != null) {
        val isMerge = approveTarget.attributes.kind == ContributionKind.MERGE
        IdentityConfirmationDialog(
            title = stringResource(if (isMerge) R.string.contrib_merge_now else R.string.contrib_delete_now),
            message = stringResource(R.string.contrib_identity_confirm_removal),
            confirmLabel = stringResource(if (isMerge) R.string.contrib_merge_now else R.string.contrib_delete_now),
            isDestructive = true,
            isSubmitting = approveTarget.id in state.busyIds,
            errorMessage = state.identityError,
            onDismiss = {
                viewModel.clearIdentityError()
                pendingApproveAuthFor = null
            },
            onConfirmPassword = { pw ->
                viewModel.approvePending(approveTarget, pw) { pendingApproveAuthFor = null }
            },
        )
    }
}
