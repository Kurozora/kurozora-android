package app.kurozora.ui.screens.profile.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.localizedLabelFor
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ChoiceChip
import app.kurozora.ui.components.ChoiceChipRow
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.LibraryCellStyle
import kurozorakit.data.enums.LibraryEmbedAppearance
import kurozorakit.data.enums.LibraryEmbedLayout
import kurozorakit.data.models.library.embed.LibraryEmbed
import kurozorakit.data.models.library.embed.LibraryEmbedUpdate

private const val EMBEDS_ROUTE = "/settings/library/embeds"
private const val EMBEDS_VM_KEY = "library-embeds"

/**
 * `/settings/library/embeds`: the user's library embeds, with create, copy, edit, and delete.
 */
@Composable
fun LibraryEmbedsScreen(
    appState: KurozoraAppState,
    viewModel: LibraryEmbedsViewModel = kurozoraViewModel(key = "$EMBEDS_VM_KEY:${appState.activeSettingsScope}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode
    var pendingDelete by remember { mutableStateOf<LibraryEmbed?>(null) }
    var copiedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isSignedIn, appState.currentUserId) {
        if (isSignedIn) viewModel.load(force = true)
    }

    EmbedScaffold(title = stringResource(R.string.embeds_title), onBack = { appState.navigateBack() }) {
        Text(stringResource(R.string.embeds_description), color = colors.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)

        if (!isSignedIn) {
            Text(stringResource(R.string.embeds_sign_in), color = colors.textSecondary, fontSize = 14.sp)
            PrimaryButton(text = stringResource(R.string.nav_sign_in), onClick = { appState.navigate("/sign-in") })
            return@EmbedScaffold
        }

        state.actionError?.let { ErrorBanner(it, onDismiss = viewModel::clearActionError) }

        PrimaryButton(
            text = if (state.isCreating) stringResource(R.string.embeds_creating) else stringResource(R.string.embeds_create),
            enabled = state.canCreate && state.hasLoaded && state.errorMessage == null,
            onClick = {
                scope.launch {
                    viewModel.create()?.let { appState.navigate("$EMBEDS_ROUTE/${it.id}") }
                }
            },
        )
        Text(
            stringResource(R.string.embeds_count, state.embeds.size, LibraryEmbed.MAXIMUM_EMBEDS),
            color = colors.textSecondary,
            fontSize = 12.sp,
        )

        when {
            state.isLoading && state.embeds.isEmpty() -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tint)
            }
            state.errorMessage != null && state.embeds.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(state.errorMessage.orEmpty(), color = colors.textSecondary, fontSize = 14.sp)
                TextButton(onClick = { viewModel.load(force = true) }) {
                    Text(stringResource(R.string.action_retry), color = colors.tint)
                }
            }
            state.embeds.isEmpty() -> Text(
                stringResource(R.string.embeds_empty),
                color = colors.textSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            )
            else -> state.embeds.forEach { embed ->
                EmbedCard(
                    embed = embed,
                    isMutating = embed.id in state.mutatingIds,
                    copiedKey = copiedKey,
                    onCopy = { key, text ->
                        clipboard.setText(AnnotatedString(text))
                        copiedKey = key
                    },
                    onEdit = { appState.navigate("$EMBEDS_ROUTE/${embed.id}") },
                    onDelete = { pendingDelete = embed },
                )
            }
        }
    }

    pendingDelete?.let { embed ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.embeds_delete_title)) },
            text = { Text(stringResource(R.string.embeds_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { viewModel.delete(embed.id) }
                }) { Text(stringResource(R.string.action_delete), color = colors.dangerRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun EmbedCard(
    embed: LibraryEmbed,
    isMutating: Boolean,
    copiedKey: String?,
    onCopy: (key: String, text: String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val attrs = embed.attributes
    val kind = attrs.libraryKind ?: KKLibrary.Kind.SHOWS
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(enabled = !isMutating, onClick = onEdit)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = attrs.libraryTitle?.takeIf { it.isNotBlank() } ?: kindLabel(kind),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = listOf(
                kindLabel(kind),
                attrs.libraryStatus?.localizedLabelFor(kind).orEmpty(),
                layoutLabel(attrs.layout),
                pluralStringResource(R.plurals.embeds_titles_count, attrs.titleCount, attrs.titleCount),
            ).filter { it.isNotBlank() }.joinToString(" · "),
            color = colors.textSecondary,
            fontSize = 12.sp,
        )
        Text(
            text = if (attrs.websites.isEmpty()) stringResource(R.string.embeds_any_website)
            else attrs.websites.joinToString(", "),
            color = colors.textSecondary,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            attrs.embedCode?.takeIf { it.isNotBlank() }?.let { code ->
                val key = "${embed.id}:code"
                TextButton(onClick = { onCopy(key, code) }, enabled = !isMutating) {
                    Text(
                        if (copiedKey == key) stringResource(R.string.embeds_copied) else stringResource(R.string.embeds_copy_code),
                        color = colors.tint,
                        fontSize = 13.sp,
                    )
                }
            }
            attrs.embedURL?.takeIf { it.isNotBlank() }?.let { url ->
                val key = "${embed.id}:url"
                TextButton(onClick = { onCopy(key, url) }, enabled = !isMutating) {
                    Text(
                        if (copiedKey == key) stringResource(R.string.embeds_copied) else stringResource(R.string.embeds_copy_link),
                        color = colors.tint,
                        fontSize = 13.sp,
                    )
                }
            }
            Box(Modifier.weight(1f))
            if (isMutating) {
                CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.action_delete), color = colors.dangerRed, fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * `/settings/library/embeds/{id}`: edits the options of one library embed.
 */
@Composable
fun LibraryEmbedEditorScreen(
    embedId: String,
    appState: KurozoraAppState,
    viewModel: LibraryEmbedsViewModel = kurozoraViewModel(key = "$EMBEDS_VM_KEY:${appState.activeSettingsScope}"),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    val isSignedIn = appState.isAuthenticated || appState.isMockKitMode
    val embed = state.embeds.firstOrNull { it.id == embedId }

    LaunchedEffect(isSignedIn, embedId) {
        if (isSignedIn && embed == null) viewModel.load(force = state.hasLoaded)
    }

    EmbedScaffold(title = stringResource(R.string.embeds_edit_title), onBack = { appState.navigateBack() }) {
        when {
            !isSignedIn -> Text(stringResource(R.string.embeds_sign_in), color = colors.textSecondary, fontSize = 14.sp)
            embed == null && (state.isLoading || !state.hasLoaded) -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.tint)
            }
            embed == null -> Text(
                state.errorMessage ?: stringResource(R.string.embeds_not_found),
                color = colors.textSecondary,
                fontSize = 14.sp,
            )
            else -> EmbedEditor(
                embed = embed,
                isPremium = appState.isMockKitMode || appState.currentUser?.attributes?.let { it.isPro || it.isSubscribed } == true,
                isSaving = embed.id in state.mutatingIds,
                actionError = state.actionError,
                onDismissError = viewModel::clearActionError,
                onSave = { update ->
                    scope.launch {
                        if (viewModel.save(embed.id, update)) appState.navigateBack()
                    }
                },
            )
        }
    }
}

@Composable
private fun ColumnScope.EmbedEditor(
    embed: LibraryEmbed,
    isPremium: Boolean,
    isSaving: Boolean,
    actionError: String?,
    onDismissError: () -> Unit,
    onSave: (LibraryEmbedUpdate) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val a = embed.attributes
    var kind by rememberSaveable(embed.id) { mutableStateOf(a.libraryKind ?: KKLibrary.Kind.SHOWS) }
    var status by rememberSaveable(embed.id) { mutableStateOf(a.libraryStatus ?: KKLibrary.Status.INPROGRESS) }
    var sortType by rememberSaveable(embed.id) { mutableStateOf(a.librarySortType ?: KKLibrary.SortType.NONE) }
    var sortOption by rememberSaveable(embed.id) { mutableStateOf(a.librarySortOption ?: KKLibrary.Option.NONE) }
    var titleCount by rememberSaveable(embed.id) { mutableStateOf(a.titleCount.coerceIn(1, LibraryEmbed.MAXIMUM_TITLES)) }
    var layout by rememberSaveable(embed.id) { mutableStateOf(a.layout) }
    var cellStyle by rememberSaveable(embed.id) { mutableStateOf(a.cellStyle) }
    var imageColumns by rememberSaveable(embed.id) { mutableStateOf(a.imageColumnCount.coerceIn(0, LibraryEmbed.MAXIMUM_IMAGE_COLUMNS)) }
    var appearance by rememberSaveable(embed.id) { mutableStateOf(a.appearance) }
    var lightTheme by rememberSaveable(embed.id) { mutableStateOf(a.lightTheme?.id ?: "day") }
    var darkTheme by rememberSaveable(embed.id) { mutableStateOf(a.darkTheme?.id ?: "night") }
    var showsHeader by rememberSaveable(embed.id) { mutableStateOf(a.showsHeader) }
    var showsFullTitles by rememberSaveable(embed.id) { mutableStateOf(a.showsFullTitles) }
    var showsProgress by rememberSaveable(embed.id) { mutableStateOf(a.showsProgress) }
    var showsRating by rememberSaveable(embed.id) { mutableStateOf(a.showsRating) }
    var automaticHeight by rememberSaveable(embed.id) { mutableStateOf(a.hasAutomaticHeight) }
    var transparent by rememberSaveable(embed.id) { mutableStateOf(a.hasTransparentBackground) }
    var websites by rememberSaveable(embed.id) { mutableStateOf(a.websites) }
    var websiteInput by rememberSaveable(embed.id) { mutableStateOf("") }

    actionError?.let { ErrorBanner(it, onDismiss = onDismissError) }

    EditorSection(stringResource(R.string.embeds_section_library)) {
        ChoiceChipRow(
            choices = KKLibrary.Kind.entries.map { ChoiceChip(it, kindLabel(it)) },
            selected = kind,
            onSelected = { kind = it },
        )
        ChoiceChipRow(
            choices = KKLibrary.Status.all.map { ChoiceChip(it, it.localizedLabelFor(kind)) },
            selected = status,
            onSelected = { status = it },
        )
    }

    EditorSection(stringResource(R.string.library_sort)) {
        ChoiceChipRow(
            choices = (listOf(KKLibrary.SortType.NONE) + KKLibrary.SortType.all).map { ChoiceChip(it, sortTypeLabel(it)) },
            selected = sortType,
            onSelected = {
                sortType = it
                sortOption = it.optionValue.firstOrNull() ?: KKLibrary.Option.NONE
            },
        )
        if (sortType.optionValue.size >= 2) {
            ChoiceChipRow(
                choices = sortType.optionValue.map { ChoiceChip(it, sortOptionLabel(it)) },
                selected = sortOption,
                onSelected = { sortOption = it },
            )
        }
    }

    EditorSection(stringResource(R.string.embeds_section_layout)) {
        ChoiceChipRow(
            choices = LibraryEmbedLayout.entries.map { ChoiceChip(it, layoutLabel(it)) },
            selected = layout,
            onSelected = { layout = it },
        )
        ChoiceChipRow(
            choices = LibraryCellStyle.entries.map { ChoiceChip(it, cellStyleLabel(it)) },
            selected = cellStyle,
            onSelected = { cellStyle = it },
        )
        Stepper(
            label = stringResource(R.string.embeds_title_count),
            value = titleCount,
            valueText = "$titleCount",
            range = 1..LibraryEmbed.MAXIMUM_TITLES,
            onValueChange = { titleCount = it },
        )
        Stepper(
            label = stringResource(R.string.embeds_image_columns),
            value = imageColumns,
            valueText = if (imageColumns == 0) stringResource(R.string.embeds_automatic) else "$imageColumns",
            range = 0..LibraryEmbed.MAXIMUM_IMAGE_COLUMNS,
            onValueChange = { imageColumns = it },
        )
    }

    EditorSection(stringResource(R.string.embeds_section_appearance)) {
        ChoiceChipRow(
            choices = listOf(
                LibraryEmbedAppearance.DEFAULT,
                LibraryEmbedAppearance.AUTOMATIC,
                LibraryEmbedAppearance.LIGHT,
                LibraryEmbedAppearance.DARK,
            ).map { ChoiceChip(it, appearanceLabel(it)) },
            selected = appearance,
            onSelected = { appearance = it },
        )
        Text(stringResource(R.string.embeds_light_theme), color = colors.textSecondary, fontSize = 12.sp)
        ChoiceChipRow(
            choices = themeChoices(lightTheme, a.lightTheme, isPremium),
            selected = lightTheme,
            onSelected = { lightTheme = it },
        )
        Text(stringResource(R.string.embeds_dark_theme), color = colors.textSecondary, fontSize = 12.sp)
        ChoiceChipRow(
            choices = themeChoices(darkTheme, a.darkTheme, isPremium),
            selected = darkTheme,
            onSelected = { darkTheme = it },
        )
        ToggleRow(stringResource(R.string.embeds_transparent_background), transparent) { transparent = it }
    }

    EditorSection(stringResource(R.string.embeds_section_content)) {
        ToggleRow(stringResource(R.string.embeds_shows_header), showsHeader) { showsHeader = it }
        ToggleRow(stringResource(R.string.embeds_shows_full_titles), showsFullTitles) { showsFullTitles = it }
        ToggleRow(stringResource(R.string.embeds_shows_progress), showsProgress) { showsProgress = it }
        ToggleRow(stringResource(R.string.embeds_shows_rating), showsRating) { showsRating = it }
        ToggleRow(stringResource(R.string.embeds_automatic_height), automaticHeight) { automaticHeight = it }
    }

    EditorSection(stringResource(R.string.embeds_section_websites)) {
        Text(stringResource(R.string.embeds_websites_hint), color = colors.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
        websites.forEach { site ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(site, color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { websites = websites - site }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.embeds_remove_website, site), tint = colors.textSecondary)
                }
            }
        }
        if (websites.size < LibraryEmbed.MAXIMUM_WEBSITES) {
            val normalized = normalizeWebsite(websiteInput)
            val addWebsite = {
                if (normalized != null && normalized !in websites) websites = websites + normalized
                websiteInput = ""
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = websiteInput,
                    onValueChange = { websiteInput = it.take(255) },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = addWebsite, enabled = normalized != null) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.embeds_add_website), tint = if (normalized != null) colors.tint else colors.textSecondary)
                }
            }
        }
    }

    a.embedCode?.takeIf { it.isNotBlank() }?.let { code ->
        EditorSection(stringResource(R.string.embeds_code)) {
            Text(
                code,
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgTertiary)
                    .padding(10.dp),
            )
        }
    }

    PrimaryButton(
        text = if (isSaving) stringResource(R.string.embeds_saving) else stringResource(R.string.action_save),
        enabled = !isSaving,
        onClick = {
            onSave(
                LibraryEmbedUpdate(
                    kind = kind,
                    status = status,
                    sortType = sortType,
                    sortOption = sortOption,
                    titleCount = titleCount,
                    layout = layout,
                    cellStyle = cellStyle,
                    imageColumnCount = imageColumns,
                    appearance = appearance,
                    lightTheme = lightTheme,
                    darkTheme = darkTheme,
                    showsHeader = showsHeader,
                    showsFullTitles = showsFullTitles,
                    showsProgress = showsProgress,
                    showsRating = showsRating,
                    hasAutomaticHeight = automaticHeight,
                    hasTransparentBackground = transparent,
                    websites = websites,
                )
            )
        },
    )
}

/**
 * The default themes, plus the embed's current premium theme so it stays visible. Non-premium
 * users can keep a premium theme they already have but can't pick a new one.
 */
@Composable
private fun themeChoices(selected: String, current: LibraryEmbed.Theme?, isPremium: Boolean): List<ChoiceChip<String>> {
    val defaults = LibraryEmbed.DEFAULT_THEME_IDS.map { ChoiceChip(it, themeLabel(it)) }
    val extra = listOfNotNull(
        current?.takeIf { it.id !in LibraryEmbed.DEFAULT_THEME_IDS && (isPremium || it.id == selected) }
            ?.let { ChoiceChip(it.id, it.name.ifBlank { it.id }) }
    )
    return defaults + extra
}

/** Turns user input into an `https://host` origin, or null when it isn't a usable website. */
internal fun normalizeWebsite(input: String): String? {
    val trimmed = input.trim().trimEnd('/')
    if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) return null
    val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) trimmed else "https://$trimmed"
    val host = withScheme.substringAfter("://").substringBefore('/')
    if (!host.contains('.') && !host.startsWith("localhost")) return null
    return withScheme.substringBefore("://").lowercase() + "://" + host.lowercase()
}

// -- Labels -------------------------------------------------------------------------------------

@Composable
private fun kindLabel(kind: KKLibrary.Kind): String = when (kind) {
    KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
    KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
    KKLibrary.Kind.GAMES -> stringResource(R.string.nav_games)
}

@Composable
private fun layoutLabel(layout: LibraryEmbedLayout): String = when (layout) {
    LibraryEmbedLayout.ROW -> stringResource(R.string.embeds_layout_row)
    LibraryEmbedLayout.VERTICAL -> stringResource(R.string.embeds_layout_vertical)
    LibraryEmbedLayout.GRID -> stringResource(R.string.embeds_layout_grid)
}

@Composable
private fun cellStyleLabel(style: LibraryCellStyle): String = when (style) {
    LibraryCellStyle.DETAILED -> stringResource(R.string.embeds_cell_detailed)
    LibraryCellStyle.COMPACT -> stringResource(R.string.embeds_cell_compact)
    LibraryCellStyle.LIST -> stringResource(R.string.embeds_cell_list)
}

@Composable
private fun appearanceLabel(appearance: LibraryEmbedAppearance): String = when (appearance) {
    LibraryEmbedAppearance.DEFAULT -> stringResource(R.string.embeds_appearance_default)
    LibraryEmbedAppearance.AUTOMATIC -> stringResource(R.string.embeds_automatic)
    LibraryEmbedAppearance.LIGHT -> stringResource(R.string.embeds_appearance_light)
    LibraryEmbedAppearance.DARK -> stringResource(R.string.embeds_appearance_dark)
}

@Composable
private fun sortTypeLabel(type: KKLibrary.SortType): String = when (type) {
    KKLibrary.SortType.NONE -> stringResource(R.string.embeds_sort_default)
    KKLibrary.SortType.ALPHABETICALLY -> stringResource(R.string.embeds_sort_title)
    KKLibrary.SortType.POPULARITY -> stringResource(R.string.embeds_sort_popularity)
    KKLibrary.SortType.DATE -> stringResource(R.string.embeds_sort_date)
    KKLibrary.SortType.RATING -> stringResource(R.string.embeds_sort_rating)
    KKLibrary.SortType.MYRATING -> stringResource(R.string.embeds_sort_my_rating)
}

@Composable
private fun sortOptionLabel(option: KKLibrary.Option): String = when (option) {
    KKLibrary.Option.NONE -> stringResource(R.string.embeds_sort_default)
    KKLibrary.Option.ASCENDING -> stringResource(R.string.embeds_option_ascending)
    KKLibrary.Option.DESCENDING -> stringResource(R.string.embeds_option_descending)
    KKLibrary.Option.MOST -> stringResource(R.string.embeds_option_most)
    KKLibrary.Option.LEAST -> stringResource(R.string.embeds_option_least)
    KKLibrary.Option.NEWEST -> stringResource(R.string.embeds_option_newest)
    KKLibrary.Option.OLDEST -> stringResource(R.string.embeds_option_oldest)
    KKLibrary.Option.WORST -> stringResource(R.string.embeds_option_worst)
    KKLibrary.Option.BEST -> stringResource(R.string.embeds_option_best)
}

@Composable
private fun themeLabel(id: String): String = when (id) {
    "kurozora" -> "Kurozora"
    "day" -> stringResource(R.string.embeds_theme_day)
    "night" -> stringResource(R.string.embeds_theme_night)
    "grass" -> stringResource(R.string.embeds_theme_grass)
    "sky" -> stringResource(R.string.embeds_theme_sky)
    "sakura" -> stringResource(R.string.embeds_theme_sakura)
    "straw" -> stringResource(R.string.embeds_theme_straw)
    else -> id
}

// -- Building blocks ----------------------------------------------------------------------------

@Composable
private fun EmbedScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalKurozoraColors.current
    Column(modifier = Modifier.fillMaxSize().background(colors.bgPrimary)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = colors.textPrimary)
            }
            Text(
                title,
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
        }
        HorizontalDivider(color = colors.borderPrimary)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun EditorSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.btnTintedText,
                checkedTrackColor = colors.tint,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.bgTertiary,
            ),
        )
    }
}

@Composable
private fun Stepper(label: String, value: Int, valueText: String, range: IntRange, onValueChange: (Int) -> Unit) {
    val colors = LocalKurozoraColors.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        IconButton(onClick = { onValueChange(value - 1) }, enabled = value > range.first) {
            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.viewings_times_decrease), tint = colors.textPrimary)
        }
        Text(
            valueText,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 56.dp).semantics { contentDescription = "$label: $valueText" },
        )
        IconButton(onClick = { onValueChange(value + 1) }, enabled = value < range.last) {
            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.viewings_times_increase), tint = colors.textPrimary)
        }
    }
}

@Composable
private fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeMd)
            .background(if (enabled) colors.tint else colors.tint.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = colors.btnTintedText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.dangerRed.copy(alpha = 0.12f))
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, color = colors.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
        IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_dismiss), tint = colors.textSecondary)
        }
    }
}
