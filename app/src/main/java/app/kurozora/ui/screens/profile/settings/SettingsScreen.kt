package app.kurozora.ui.screens.profile.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.screens.settings.components.TextPreferenceWidget
import app.kurozora.ui.screens.settings.components.TwoPanelBox
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mihon-style Settings entry host (`/settings`, `/profile/settings`, `/settings/{category}`):
 * - **Phone (`< 840.dp`)**: Single-pane `SettingsMainScreen` (flat M3 list of 10 categories, zero cards/dividers)
 *   pushing into each category sub-screen and `SettingsSearchScreen` with clean `BackHandler` pop stack.
 * - **Tablet (`>= 840.dp`)**: Mihon `TwoPanelBox` with left category navigation (active `RoundedCornerShape(24.dp)` pill)
 *   and right live preference sub-screen.
 * - Accessible to both **Guests** (zero 401 calls!) and **Authenticated** users.
 */
@Composable
fun SettingsScreen(
    appState: KurozoraAppState,
    initialCategory: SettingsCategory? = null,
    viewModel: SettingsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var isSearchOpen by remember { mutableStateOf(false) }
    var pendingHighlightKey by remember { mutableStateOf<String?>(null) }

    var showImportDialog by remember { mutableStateOf(false) }
    var showAccountSwitcherDialog by remember { mutableStateOf(false) }
    var pendingDangerAction by remember { mutableStateOf<String?>(null) }
    var showResetPrefsDialog by remember { mutableStateOf(false) }
    var pendingRemindersBytes by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshLocalDiagnostics()
        viewModel.fetchAppInfo()
    }

    LaunchedEffect(appState.isAuthenticated, appState.currentUserId) {
        if (appState.isAuthenticated) {
            viewModel.fetchAccountSettings()
        }
    }

    LaunchedEffect(
        appState.isAuthenticated,
        appState.currentUserDisplayName,
        appState.currentUserEmail,
        appState.currentUserBio,
        appState.currentUserHandle,
        appState.currentUser,
    ) {
        if (appState.isAuthenticated) {
            viewModel.syncFromProfile(
                displayName = appState.currentUserDisplayName,
                email = appState.currentUserEmail,
                bio = appState.currentUserBio,
                username = appState.currentUserHandle,
                profileUrl = appState.currentUser?.attributes?.profile?.url,
                bannerUrl = appState.currentUser?.attributes?.banner?.url,
            )
        }
    }

    // Real Android Document Picker for XML Library Import
    val xmlPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = withContext(Dispatchers.IO) { readUriPayload(context, uri) }
            if (picked != null) {
                viewModel.onImportFileSelected(picked.first, picked.second)
            } else {
                viewModel.setStatusBanner("Could not read the selected file.", isError = true)
            }
        }
    }

    // Real Android Document Creator for .ics Reminders Calendar Export
    val createIcsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri: Uri? ->
        val bytesToWrite = pendingRemindersBytes
        pendingRemindersBytes = null
        viewModel.clearExportedRemindersBytes()
        if (uri == null || bytesToWrite == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(bytesToWrite)
                        out.flush()
                    } != null
                }.getOrDefault(false)
            }
            viewModel.setStatusBanner(
                message = if (saved) {
                    "Saved kurozora-reminders.ics successfully."
                } else {
                    "Could not write the reminders calendar file."
                },
                isError = !saved,
            )
        }
    }

    // Real Android Image Pickers for Avatar and Banner
    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { readUriPayload(context, uri)?.second }
            if (bytes != null) {
                viewModel.uploadProfileImage(isBanner = false, imageBytes = bytes)
            } else {
                viewModel.setStatusBanner("Could not read the selected avatar image.", isError = true)
            }
        }
    }

    val bannerPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { readUriPayload(context, uri)?.second }
            if (bytes != null) {
                viewModel.uploadProfileImage(isBanner = true, imageBytes = bytes)
            } else {
                viewModel.setStatusBanner("Could not read the selected banner image.", isError = true)
            }
        }
    }

    val handleSwitchAccount: (String) -> Unit = remember(viewModel, appState, context, scope) {
        { accountId ->
            viewModel.switchSavedAccount(accountId) { activeAccount, user ->
                if (user != null) {
                    appState.applyAuthenticatedUser(user, activeAccount?.token)
                    appState.reloadPreferencesFromSettings(context = context)
                } else if (activeAccount != null) {
                    appState.clearUserMutationCaches()
                    appState.isAuthenticated = true
                    appState.currentUserId = activeAccount.id
                    appState.currentUserDisplayName = activeAccount.username
                    appState.reloadPreferencesFromSettings(context = context)
                    scope.launch { appState.syncAuthenticatedUserFromKit() }
                }
            }
        }
    }

    val handleRemoveAccount: (String) -> Unit = remember(viewModel, appState) {
        { accountId ->
            viewModel.removeSavedAccount(accountId) {
                appState.signOut()
            }
        }
    }

    val callbacks = remember(viewModel, appState, handleSwitchAccount, handleRemoveAccount) {
        SettingsSubScreenCallbacks(
            onPickAvatar = { avatarPickerLauncher.launch("image/*") },
            onPickBanner = { bannerPickerLauncher.launch("image/*") },
            onPickImportXml = { xmlPickerLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
            onExportRemindersIcs = {
                viewModel.exportRemindersCalendarViaKit { bytes ->
                    pendingRemindersBytes = bytes
                    createIcsLauncher.launch("kurozora-reminders.ics")
                }
            },
            onOpenBlockedModal = { appState.navigate("/profile/settings/blocked") },
            onOpenAccountSwitcher = {
                viewModel.refreshLocalDiagnostics()
                showAccountSwitcherDialog = true
            },
            onSwitchSavedAccount = handleSwitchAccount,
            onRemoveSavedAccount = handleRemoveAccount,
            onAddAccount = { appState.navigate("/sign-in") },
            onOpenImportDialog = { showImportDialog = true },
            onOpenDangerAction = { action -> pendingDangerAction = action },
            onOpenResetPrefsDialog = { showResetPrefsDialog = true },
        )
    }

    LaunchedEffect(selectedCategory) {
        viewModel.setStatusBanner(null)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        val isTablet = maxWidth >= 840.dp

        BackHandler(enabled = isSearchOpen || (!isTablet && selectedCategory != null)) {
            when {
                isSearchOpen -> isSearchOpen = false
                !isTablet && selectedCategory != null -> {
                    selectedCategory = null
                    pendingHighlightKey = null
                }
            }
        }

        if (isSearchOpen) {
            SettingsSearchScreen(
                isAuthenticated = appState.isAuthenticated,
                onBack = { isSearchOpen = false },
                onSelectResult = { result ->
                    isSearchOpen = false
                    selectedCategory = result.category
                    pendingHighlightKey = result.key
                },
            )
        } else if (isTablet) {
            val activeCategory = selectedCategory ?: SettingsCategory.ACCOUNT
            TwoPanelBox(
                startContent = {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SettingsTopBar(
                            title = stringResource(R.string.settings_title),
                            onBack = { appState.navigateBack() },
                            onSearch = { isSearchOpen = true },
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(
                                items = SettingsCategory.entries,
                                key = { it.slug },
                            ) { category ->
                                val isActive = category == activeCategory
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(
                                            if (isActive) colors.tint.copy(alpha = 0.16f) else Color.Transparent
                                        )
                                ) {
                                    TextPreferenceWidget(
                                        title = category.localizedTitle(),
                                        subtitle = category.localizedSubtitle(),
                                        icon = category.icon,
                                        onClick = {
                                            selectedCategory = category
                                            pendingHighlightKey = null
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
                endContent = {
                    Column(modifier = Modifier.fillMaxSize()) {
                        SettingsTopBar(
                            title = activeCategory.localizedTitle(),
                            onBack = null,
                            onSearch = null,
                        )
                        SettingsStatusBanner(
                            message = state.statusBannerMessage,
                            isError = state.statusBannerIsError,
                            onDismiss = { viewModel.setStatusBanner(null) },
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            SettingsCategorySubScreen(
                                category = activeCategory,
                                appState = appState,
                                state = state,
                                viewModel = viewModel,
                                callbacks = callbacks,
                                highlightKey = pendingHighlightKey,
                                onHighlightConsumed = { pendingHighlightKey = null },
                            )
                        }
                    }
                },
            )
        } else {
            val currentCategory = selectedCategory
            if (currentCategory == null) {
                SettingsMainScreen(
                    statusBannerMessage = state.statusBannerMessage,
                    statusBannerIsError = state.statusBannerIsError,
                    onDismissBanner = { viewModel.setStatusBanner(null) },
                    onBack = { appState.navigateBack() },
                    onOpenSearch = { isSearchOpen = true },
                    onSelectCategory = { category ->
                        selectedCategory = category
                        pendingHighlightKey = null
                    },
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsTopBar(
                        title = currentCategory.localizedTitle(),
                        onBack = {
                            selectedCategory = null
                            pendingHighlightKey = null
                        },
                        onSearch = { isSearchOpen = true },
                    )
                    SettingsStatusBanner(
                        message = state.statusBannerMessage,
                        isError = state.statusBannerIsError,
                        onDismiss = { viewModel.setStatusBanner(null) },
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        SettingsCategorySubScreen(
                            category = currentCategory,
                            appState = appState,
                            state = state,
                            viewModel = viewModel,
                            callbacks = callbacks,
                            highlightKey = pendingHighlightKey,
                            onHighlightConsumed = { pendingHighlightKey = null },
                        )
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        LibraryImportXmlDialog(
            state = state,
            viewModel = viewModel,
            onPickXml = callbacks.onPickImportXml,
            onDismiss = { showImportDialog = false },
        )
    }

    if (showAccountSwitcherDialog) {
        AccountSwitcherDialog(
            state = state,
            onSwitchAccount = handleSwitchAccount,
            onRemoveAccount = handleRemoveAccount,
            onAddAccount = { appState.navigate("/sign-in") },
            onDismiss = { showAccountSwitcherDialog = false },
        )
    }

    pendingDangerAction?.let { action ->
        DangerZoneConfirmDialog(
            action = action,
            state = state,
            viewModel = viewModel,
            appState = appState,
            onDismiss = { pendingDangerAction = null },
        )
    }

    if (showResetPrefsDialog) {
        ResetLocalPreferencesDialog(
            onConfirm = {
                showResetPrefsDialog = false
                appState.resetLocalPreferences(context = context)
                viewModel.syncAfterLocalPreferencesReset()
            },
            onDismiss = { showResetPrefsDialog = false },
        )
    }
}

/**
 * Mihon-style `SettingsMainScreen`:
 * Clean `TopAppBar` (Back arrow, `"Settings"`, Search icon) + flat M3 `LazyColumn` of all 10
 * [SettingsCategory] entries rendered directly with [TextPreferenceWidget] — NO card boxes or dividers.
 */
@Composable
fun SettingsMainScreen(
    statusBannerMessage: String?,
    statusBannerIsError: Boolean,
    onDismissBanner: () -> Unit,
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectCategory: (SettingsCategory) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        SettingsTopBar(
            title = stringResource(R.string.settings_title),
            onBack = onBack,
            onSearch = onOpenSearch,
        )
        SettingsStatusBanner(
            message = statusBannerMessage,
            isError = statusBannerIsError,
            onDismiss = onDismissBanner,
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
        ) {
            items(
                items = SettingsCategory.entries,
                key = { it.slug },
            ) { category ->
                TextPreferenceWidget(
                    title = category.localizedTitle(),
                    subtitle = category.localizedSubtitle(),
                    icon = category.icon,
                    onClick = { onSelectCategory(category) },
                )
            }
        }
    }
}

@Composable
private fun SettingsTopBar(
    title: String,
    onBack: (() -> Unit)?,
    onSearch: (() -> Unit)?,
) {
    val colors = LocalKurozoraColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(colors.bgPrimary)
                .padding(horizontal = if (onBack != null) 4.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                    )
                }
            }
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (onBack != null) 4.dp else 0.dp),
            )
            if (onSearch != null) {
                IconButton(onClick = onSearch) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.settings_search_placeholder),
                        tint = colors.textPrimary,
                    )
                }
            }
        }
        HorizontalDivider(color = colors.borderPrimary)
    }
}

@Composable
private fun SettingsStatusBanner(
    message: String?,
    isError: Boolean,
    onDismiss: () -> Unit,
) {
    if (message.isNullOrBlank()) return
    val colors = LocalKurozoraColors.current
    val accentColor = if (isError) colors.dangerRed else colors.successGreen
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(KurozoraDimens.ShapeLg)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor, KurozoraDimens.ShapeLg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.action_dismiss),
            color = colors.tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable(onClick = onDismiss),
        )
    }
}

private fun readUriPayload(context: Context, uri: Uri): Pair<String, ByteArray>? {
    return runCatching {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "library_export.xml"
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            }
        }
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        displayName to bytes
    }.getOrNull()
}
