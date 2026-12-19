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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.media.CropAspectPreset
import app.kurozora.core.media.ProfileImageProcessor
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.media.ImageCropperDialog
import app.kurozora.ui.components.media.ProfileImageStudioSheet
import app.kurozora.ui.components.media.ProfileMediaActionSheet
import app.kurozora.ui.components.media.StudioImageTarget
import app.kurozora.ui.screens.settings.components.TextPreferenceWidget
import app.kurozora.ui.screens.settings.components.TwoPanelBox
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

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
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    var selectedCategorySlug by rememberSaveable(initialCategory?.slug) {
        mutableStateOf(initialCategory?.slug)
    }
    val selectedCategory: SettingsCategory? = remember(selectedCategorySlug) {
        SettingsCategory.fromSlug(selectedCategorySlug)
    }
    var isSearchOpen by rememberSaveable { mutableStateOf(false) }
    var pendingHighlightKey by rememberSaveable { mutableStateOf<String?>(null) }

    var showImportDialog by remember { mutableStateOf(false) }
    var showAccountSwitcherDialog by remember { mutableStateOf(false) }
    var pendingDangerAction by remember { mutableStateOf<String?>(null) }
    var showResetPrefsDialog by remember { mutableStateOf(false) }
    var pendingRemindersBytes by remember { mutableStateOf<ByteArray?>(null) }
    var activeActionSheetTargetName by rememberSaveable { mutableStateOf<String?>(null) }
    var activeStudioTargetName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCropUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCropPresetName by rememberSaveable { mutableStateOf<String?>(null) }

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
                hasUserObject = appState.currentUser != null,
            )
        }
    }

    // Real Android Document Picker for XML Library Import
    val xmlPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            when (val picked = withContext(Dispatchers.IO) { readUriPayload(context, uri, MAX_IMPORT_FILE_BYTES) }) {
                is UriPayloadReadResult.Success -> viewModel.onImportFileSelected(picked.displayName, picked.bytes)
                is UriPayloadReadResult.TooLarge -> {
                    val maxMb = (picked.maxBytes / (1024L * 1024L)).coerceAtLeast(1L).toInt()
                    viewModel.setStatusBanner(
                        resources.getString(R.string.settings_file_too_large, maxMb),
                        isError = true,
                    )
                }
                UriPayloadReadResult.Error -> {
                    viewModel.setStatusBanner(resources.getString(R.string.settings_msg_file_read_failed), isError = true)
                }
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

    val handleSwitchAccount: (String) -> Unit = remember(viewModel, appState, context, scope) {
        { accountId ->
            viewModel.switchSavedAccount(accountId) { activeAccount, user ->
                if (user != null) {
                    appState.applyAuthenticatedUser(user, activeAccount?.token)
                    appState.reloadPreferencesFromSettings(context = context)
                } else if (activeAccount != null) {
                    val previousUserId = appState.currentUserId.takeIf { it.isNotBlank() }
                    appState.clearUserMutationCaches()
                    appState.isAuthenticated = true
                    appState.currentUserId = activeAccount.id
                    appState.currentUserDisplayName = activeAccount.username
                    appState.reloadPreferencesFromSettings(context = context)
                    if (previousUserId != null && previousUserId != activeAccount.id) {
                        appState.resetNavigationForSessionChange()
                    }
                    scope.launch { appState.syncAuthenticatedUserFromKit() }
                }
            }
        }
    }

    val handleRemoveAccount: (String) -> Unit = remember(viewModel, appState, context) {
        { accountId ->
            val isRemovingActive = appState.currentUserId == accountId ||
                viewModel.state.value.activeAccountId == accountId
            if (isRemovingActive) {
                showAccountSwitcherDialog = false
                appState.signOut(context = context, removeAccountFromDevice = true)
            } else {
                viewModel.removeSavedAccount(accountId)
            }
        }
    }

    val callbacks = remember(viewModel, appState, handleSwitchAccount, handleRemoveAccount) {
        SettingsSubScreenCallbacks(
            onPickAvatar = {
                activeActionSheetTargetName = StudioImageTarget.AVATAR.name
            },
            onPickBanner = {
                activeActionSheetTargetName = StudioImageTarget.BANNER.name
            },
            onPickImportXml = {
                AndroidAppIconManager.suppressNextBackgroundApply()
                xmlPickerLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
            },
            onExportRemindersIcs = {
                viewModel.exportRemindersCalendarViaKit { bytes ->
                    pendingRemindersBytes = bytes
                    AndroidAppIconManager.suppressNextBackgroundApply()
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
                    selectedCategorySlug = null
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
                    selectedCategorySlug = result.category.slug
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
                                        widget = if (category == SettingsCategory.ACCOUNT && appState.needsEmailVerification) {
                                            {
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(colors.dangerRed),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = "1",
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                    )
                                                }
                                            }
                                        } else null,
                                        onClick = {
                                            selectedCategorySlug = category.slug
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
                        selectedCategorySlug = category.slug
                        pendingHighlightKey = null
                    },
                    showAccountBadge = appState.needsEmailVerification,
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    SettingsTopBar(
                        title = currentCategory.localizedTitle(),
                        onBack = {
                            selectedCategorySlug = null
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

    val allowAnimatedGif = appState.hasPremiumEntitlement
    val activeActionSheetTarget = activeActionSheetTargetName?.let { name ->
        runCatching { StudioImageTarget.valueOf(name) }.getOrNull()
    }
    if (activeActionSheetTarget != null) {
        val isBanner = activeActionSheetTarget == StudioImageTarget.BANNER
        val currentProfileUrl = state.profileImageUrl
        val hasExistingMedia = if (isBanner) {
            !state.bannerImageUrl.isNullOrBlank()
        } else {
            !currentProfileUrl.isNullOrBlank() &&
                !currentProfileUrl.contains("ui-avatars.com", ignoreCase = true)
        }
        ProfileMediaActionSheet(
            target = activeActionSheetTarget,
            allowAnimatedGif = allowAnimatedGif,
            hasExistingMedia = hasExistingMedia,
            hasPendingChange = false,
            onDismiss = { activeActionSheetTargetName = null },
            onPickPhotoUri = { uri ->
                activeActionSheetTargetName = null
                pendingCropUriString = uri.toString()
                pendingCropPresetName = activeActionSheetTarget.preset.name
            },
            onOpenStudio = {
                val target = activeActionSheetTarget
                activeActionSheetTargetName = null
                activeStudioTargetName = target.name
            },
            onRemove = {
                val target = activeActionSheetTarget
                activeActionSheetTargetName = null
                viewModel.removeProfileImage(
                    isBanner = target == StudioImageTarget.BANNER,
                    onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                )
            },
        )
    }

    val activeStudioTarget = activeStudioTargetName?.let { name ->
        runCatching { StudioImageTarget.valueOf(name) }.getOrNull()
    }
    if (activeStudioTarget != null) {
        ProfileImageStudioSheet(
            target = activeStudioTarget,
            kurozoraKit = viewModel.kit,
            allowAnimatedGif = allowAnimatedGif,
            initialDisplayName = state.displayNameInput.ifBlank { appState.currentUserDisplayName },
            currentAvatarUrl = state.profileImageUrl,
            currentBannerUrl = state.bannerImageUrl,
            usernameHandle = state.usernameInput.ifBlank { appState.currentUserHandle },
            currentAvatarFocalX = appState.currentUser?.attributes?.profile?.focalX,
            currentAvatarFocalY = appState.currentUser?.attributes?.profile?.focalY,
            currentBannerFocalX = appState.currentUser?.attributes?.banner?.focalX,
            currentBannerFocalY = appState.currentUser?.attributes?.banner?.focalY,
            onDismiss = { activeStudioTargetName = null },
            onPickPhotoUri = { uri ->
                activeStudioTargetName = null
                pendingCropUriString = uri.toString()
                pendingCropPresetName = activeStudioTarget.preset.name
            },
            onApplyRenderedBytes = { bytes ->
                val isBanner = activeStudioTarget == StudioImageTarget.BANNER
                activeStudioTargetName = null
                scope.launch {
                    val previewFile = withContext(Dispatchers.IO) {
                        runCatching {
                            ProfileImageProcessor.saveLocalPreviewBytes(
                                context = context,
                                bytes = bytes,
                                prefix = if (isBanner) "banner" else "avatar",
                            )
                        }.getOrNull()
                    }
                    viewModel.uploadProfileImage(
                        isBanner = isBanner,
                        imageBytes = bytes,
                        localPreviewPath = previewFile?.absolutePath,
                        onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                    )
                }
            },
        )
    }

    val pendingCropUri = pendingCropUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val pendingCropPreset = pendingCropPresetName?.let { name ->
        runCatching { CropAspectPreset.valueOf(name) }.getOrNull()
    }
    if (pendingCropUri != null && pendingCropPreset != null) {
        ImageCropperDialog(
            sourceUri = pendingCropUri,
            preset = pendingCropPreset,
            allowAnimatedGif = allowAnimatedGif,
            onDismiss = {
                pendingCropUriString = null
                pendingCropPresetName = null
            },
            onCropped = { bytes ->
                val isBanner = pendingCropPreset == CropAspectPreset.BANNER
                pendingCropUriString = null
                pendingCropPresetName = null
                scope.launch {
                    val previewFile = withContext(Dispatchers.IO) {
                        runCatching {
                            ProfileImageProcessor.saveLocalPreviewBytes(
                                context = context,
                                bytes = bytes,
                                prefix = if (isBanner) "banner" else "avatar",
                            )
                        }.getOrNull()
                    }
                    viewModel.uploadProfileImage(
                        isBanner = isBanner,
                        imageBytes = bytes,
                        localPreviewPath = previewFile?.absolutePath,
                        onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                    )
                }
            },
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
    showAccountBadge: Boolean = false,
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
                    widget = if (category == SettingsCategory.ACCOUNT && showAccountBadge) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(colors.dangerRed),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "1",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    } else null,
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

internal const val MAX_IMAGE_UPLOAD_BYTES: Long = 10L * 1024L * 1024L
internal const val MAX_IMPORT_FILE_BYTES: Long = 25L * 1024L * 1024L

internal sealed class BoundedReadResult {
    data class Success(val bytes: ByteArray) : BoundedReadResult()
    data class TooLarge(val maxBytes: Long) : BoundedReadResult()
    data object Error : BoundedReadResult()
}

private sealed class UriPayloadReadResult {
    data class Success(val displayName: String, val bytes: ByteArray) : UriPayloadReadResult()
    data class TooLarge(val maxBytes: Long) : UriPayloadReadResult()
    data object Error : UriPayloadReadResult()
}

/**
 * Pure-JVM bounded stream reader preventing OOM when users pick oversized images or XML exports.
 * Immediately aborts reading as soon as [maxBytes] is exceeded.
 */
internal fun readBoundedBytes(input: InputStream, maxBytes: Long): BoundedReadResult {
    if (maxBytes <= 0L) return BoundedReadResult.TooLarge(maxBytes)
    return runCatching {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var totalRead = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            totalRead += count
            if (totalRead > maxBytes) {
                return BoundedReadResult.TooLarge(maxBytes)
            }
            out.write(buffer, 0, count)
        }
        BoundedReadResult.Success(out.toByteArray())
    }.getOrElse { BoundedReadResult.Error }
}

private fun readUriPayload(
    context: Context,
    uri: Uri,
    maxBytes: Long,
): UriPayloadReadResult {
    return runCatching {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "library_export.xml"
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    val reportedSize = cursor.getLong(sizeIdx)
                    if (reportedSize > maxBytes) {
                        return UriPayloadReadResult.TooLarge(maxBytes)
                    }
                }
            }
        }
        val stream = context.contentResolver.openInputStream(uri) ?: return UriPayloadReadResult.Error
        stream.use { input ->
            when (val res = readBoundedBytes(input, maxBytes)) {
                is BoundedReadResult.Success -> UriPayloadReadResult.Success(displayName, res.bytes)
                is BoundedReadResult.TooLarge -> UriPayloadReadResult.TooLarge(res.maxBytes)
                BoundedReadResult.Error -> UriPayloadReadResult.Error
            }
        }
    }.getOrElse { UriPayloadReadResult.Error }
}
