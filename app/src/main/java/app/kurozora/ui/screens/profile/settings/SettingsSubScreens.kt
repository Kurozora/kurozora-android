package app.kurozora.ui.screens.profile.settings

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwitchAccount
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.auth.AndroidPasskeyCredentialClient
import app.kurozora.core.auth.AppLockManager
import app.kurozora.core.auth.BiometricPromptHelper
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.notifications.EpisodeNotificationChannel
import app.kurozora.core.notifications.EpisodeReminderScheduler
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.translation.OnDeviceTranslationManager
import app.kurozora.core.translation.languageNativeDisplayName
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.RatingStyleSupport
import app.kurozora.core.util.StorageStats
import app.kurozora.core.util.buildDeviceDiagnosticsReport
import app.kurozora.core.util.calculateCoilCacheSizeBytes
import app.kurozora.core.util.clearCoilImageCache
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatByteSize
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.openAppNotificationSettings
import app.kurozora.core.util.readInternalStorageStats
import app.kurozora.ui.BuildConfig
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraAppIconSquircle
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.components.focalPointAlignment
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.components.security.IdentityConfirmationDialog
import app.kurozora.ui.screens.settings.components.AppThemeCarouselPreferenceWidget
import app.kurozora.ui.screens.settings.components.Preference
import app.kurozora.ui.screens.settings.components.PreferenceScreenContent
import app.kurozora.ui.screens.settings.components.StorageInfoBar
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kurozorakit.api.AccountUser
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.models.user.User
import kurozorakit.shared.logging.LogLevel
import org.koin.core.context.GlobalContext

private val savedAccountUserJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
}

/**
 * Decodes a cached SDK [User] payload from [AccountUser.userJson] without requiring any
 * changes to `kurozorakit-android`. Returns `null` safely on blank or malformed JSON.
 */
fun decodeSavedAccountUser(userJson: String): User? {
    if (userJson.isBlank()) return null
    return runCatching { savedAccountUserJson.decodeFromString<User>(userJson) }.getOrNull()
}

internal data class SettingsSubScreenCallbacks(
    val onPickAvatar: () -> Unit,
    val onPickBanner: () -> Unit,
    val onPickImportXml: () -> Unit,
    val onExportRemindersIcs: () -> Unit,
    val onOpenBlockedModal: () -> Unit,
    val onOpenAccountSwitcher: () -> Unit,
    val onSwitchSavedAccount: (String) -> Unit,
    val onRemoveSavedAccount: (String) -> Unit,
    val onAddAccount: () -> Unit,
    val onOpenImportDialog: () -> Unit,
    val onOpenDangerAction: (String) -> Unit,
    val onOpenResetPrefsDialog: () -> Unit,
)

@Composable
internal fun SettingsCategorySubScreen(
    category: SettingsCategory,
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    callbacks: SettingsSubScreenCallbacks,
    highlightKey: String? = null,
    onHighlightConsumed: () -> Unit = {},
) {
    when (category) {
        SettingsCategory.ACCOUNT -> AccountSettingsSubScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            callbacks = callbacks,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.APPEARANCE -> AppearanceSettingsSubScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.LIBRARY -> LibrarySettingsSubScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            callbacks = callbacks,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.BROWSE -> BrowseSettingsSubScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.PLAYBACK -> PlaybackSettingsSubScreen(
            appState = appState,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.NOTIFICATIONS -> NotificationsSettingsSubScreen(
            appState = appState,
            viewModel = viewModel,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.DATA_STORAGE -> DataStorageSettingsSubScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.ADVANCED -> AdvancedSettingsSubScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            callbacks = callbacks,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.EXTRAS -> ExtrasSettingsSubScreen(
            appState = appState,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        SettingsCategory.ABOUT -> AboutSettingsScreen(
            appState = appState,
            state = state,
            viewModel = viewModel,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
    }
}

// =============================================================================
// 1. Account Sub-Screen
// =============================================================================

@Composable
private fun AccountSettingsSubScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    callbacks: SettingsSubScreenCallbacks,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val locale = currentAppLocale()
    val colors = LocalKurozoraColors.current

    if (!appState.isAuthenticated) {
        val guestPrefs = listOf<Preference>(
            Preference.PreferenceItem.CustomPreference(
                key = SettingsPrefKeys.ACCOUNT_GUEST_SIGN_IN,
                title = "Sign In or Create Account",
                content = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 20.dp)
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(36.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_account_guest_title),
                                    color = colors.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.settings_account_guest_sub),
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.settings_account_guest_desc),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.tint)
                                    .clickable { appState.navigate("/sign-in") }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.nav_sign_in),
                                    color = colors.btnTintedText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KurozoraDimens.ShapeMd)
                                    .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                                    .clickable { appState.navigate("/sign-up") }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.nav_create_account),
                                    color = colors.tint,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                },
            )
        )
        PreferenceScreenContent(
            preferences = guestPrefs,
            highlightKey = highlightKey,
            onHighlightConsumed = onHighlightConsumed,
        )
        return
    }

    val usernameLabel = state.usernameInput.ifBlank { appState.currentUserHandle.ifBlank { "—" } }
    val emailLabel = state.emailInput.ifBlank { appState.currentUserEmail.ifBlank { stringResource(R.string.settings_account_email_on_web) } }
    val sessionsSubtitle = when {
        state.isLoadingSessions && state.totalActiveSessionsCount == 0 -> stringResource(R.string.settings_account_sessions_loading)
        state.totalActiveSessionsCount > 0 -> {
            val topDevice = state.activeSessionsPreview.firstOrNull()
                ?.relationships?.platform?.data?.firstOrNull()?.attributes
                ?.let { p -> listOfNotNull(p.deviceVendor, p.deviceModel).joinToString(" ").ifBlank { p.description } }
                ?.takeIf { it.isNotBlank() }
            if (topDevice != null) {
                stringResource(
                    R.string.settings_account_sessions_with_device,
                    pluralStringResource(R.plurals.plural_active_sessions, state.totalActiveSessionsCount, state.totalActiveSessionsCount),
                    topDevice,
                )
            } else {
                pluralStringResource(R.plurals.plural_active_sessions, state.totalActiveSessionsCount, state.totalActiveSessionsCount)
            }
        }
        else -> stringResource(R.string.settings_account_sessions_sub)
    }
    val blockedSubtitle = when {
        state.isLoadingBlocked && state.blockedUsers.isEmpty() -> stringResource(R.string.settings_account_blocked_loading)
        state.blockedUsers.isEmpty() -> stringResource(R.string.settings_account_blocked_none)
        else -> pluralStringResource(R.plurals.plural_blocked_users_manage, state.blockedUsers.size, state.blockedUsers.size)
    }
    val switcherSubtitle = when {
        state.savedAccounts.size > 1 -> pluralStringResource(R.plurals.plural_saved_accounts, state.savedAccounts.size, state.savedAccounts.size)
        state.savedAccounts.size == 1 -> stringResource(R.string.settings_account_switcher_single, state.savedAccounts.first().username)
        else -> stringResource(R.string.settings_account_switcher_sub)
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceItem.CustomPreference(
            key = SettingsPrefKeys.ACCOUNT_PROFILE_HEADER,
            title = "Profile Media",
            content = {
                AccountMultiCardCarousel(
                    bannerUrl = state.bannerImageUrl,
                    avatarUrl = state.profileImageUrl,
                    displayName = state.displayNameInput.ifBlank { appState.currentUserDisplayName },
                    handle = usernameLabel,
                    userAttributes = appState.currentUser?.attributes,
                    isUploading = state.isSavingMedia,
                    savedAccounts = state.savedAccounts,
                    activeAccountId = state.activeAccountId ?: appState.currentUserId.ifBlank { null },
                    onPickAvatar = callbacks.onPickAvatar,
                    onPickBanner = callbacks.onPickBanner,
                    onSwitchSavedAccount = callbacks.onSwitchSavedAccount,
                    onRemoveSavedAccount = callbacks.onRemoveSavedAccount,
                    onAddAccount = callbacks.onAddAccount,
                )
            },
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_profile),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ACCOUNT_EDIT_PROFILE,
                    title = stringResource(R.string.profile_edit_profile),
                    subtitle = stringResource(R.string.edit_profile_subtitle),
                    icon = Icons.Outlined.Edit,
                    onClick = { appState.navigate("/profile/edit") },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    key = SettingsPrefKeys.ACCOUNT_DISPLAY_NAME,
                    title = stringResource(R.string.settings_display_name),
                    subtitle = state.displayNameInput.ifBlank { appState.currentUserDisplayName },
                    value = state.displayNameInput.ifBlank { appState.currentUserDisplayName },
                    placeholder = stringResource(R.string.settings_display_name),
                    icon = Icons.Outlined.Badge,
                    enabled = !state.isSavingProfile,
                    onConfirm = { newName ->
                        viewModel.updateDisplayNameInput(newName)
                        viewModel.saveProfileViaKit(
                            onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                        ) { updatedName, updatedBio ->
                            appState.syncLocalProfileInfo(updatedName, updatedBio)
                        }
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    key = SettingsPrefKeys.ACCOUNT_BIO,
                    title = stringResource(R.string.settings_biography),
                    subtitle = state.bioInput.ifBlank { stringResource(R.string.profile_no_bio) },
                    value = state.bioInput,
                    placeholder = stringResource(R.string.settings_biography),
                    icon = Icons.Outlined.Person,
                    enabled = !state.isSavingProfile,
                    onConfirm = { newBio ->
                        viewModel.updateBioInput(newBio)
                        viewModel.saveProfileViaKit(
                            onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                        ) { updatedName, updatedBio ->
                            appState.syncLocalProfileInfo(updatedName, updatedBio)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ACCOUNT_AVATAR,
                    title = stringResource(R.string.settings_upload_avatar),
                    subtitle = if (state.isSavingMedia) "Uploading…" else "Choose a profile picture from your device",
                    icon = Icons.Outlined.Image,
                    enabled = !state.isSavingMedia,
                    onClick = callbacks.onPickAvatar,
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ACCOUNT_BANNER,
                    title = stringResource(R.string.settings_upload_banner),
                    subtitle = if (state.isSavingMedia) "Uploading…" else "Choose a profile header banner from your device",
                    icon = Icons.Outlined.Wallpaper,
                    enabled = !state.isSavingMedia,
                    onClick = callbacks.onPickBanner,
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_account_security),
            preferenceItems = buildList {
                if (appState.needsEmailVerification) {
                    add(
                        Preference.PreferenceItem.TextPreference(
                            key = SettingsPrefKeys.ACCOUNT_EMAIL_VERIFICATION,
                            title = stringResource(R.string.settings_confirm_email_title),
                            subtitle = stringResource(R.string.settings_confirm_email_sub),
                            icon = Icons.Outlined.MarkEmailUnread,
                            widget = {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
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
                            },
                            onClick = { appState.navigate("/settings/account/email-verification") },
                        )
                    )
                }
                val pendingEmail = appState.pendingEmail
                val personalInfoSubtitle = when {
                    !pendingEmail.isNullOrBlank() -> stringResource(
                        R.string.settings_personal_info_pending_sub,
                        isolateLtr(pendingEmail),
                    )
                    emailLabel.isNotBlank() -> isolateLtr(emailLabel)
                    else -> stringResource(R.string.settings_personal_info_sub)
                }
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_USERNAME_EMAIL,
                        title = stringResource(R.string.personal_info_title),
                        subtitle = "${isolateLtr("@$usernameLabel")} · $personalInfoSubtitle",
                        icon = Icons.Outlined.AccountCircle,
                        onClick = { appState.navigate("/settings/account/personal-info") },
                    )
                )
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_PASSWORD_RESET,
                        title = stringResource(R.string.change_password_title),
                        subtitle = stringResource(R.string.change_password_row_sub),
                        icon = Icons.Outlined.LockReset,
                        onClick = { appState.navigate("/settings/account/password") },
                    )
                )
                val twoFactorSub = when {
                    appState.isTwoFactorEnabled -> stringResource(R.string.settings_two_factor_on_sub)
                    appState.isStaffAccount && !appState.isPasskeyEnabled -> stringResource(R.string.settings_two_factor_staff_sub)
                    else -> stringResource(R.string.settings_two_factor_off_sub)
                }
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_2FA,
                        title = stringResource(R.string.settings_two_factor),
                        subtitle = twoFactorSub,
                        icon = Icons.Outlined.Security,
                        widget = {
                            val badgeColor = if (appState.isTwoFactorEnabled) colors.successGreen else colors.textSecondary
                            Text(
                                text = stringResource(
                                    if (appState.isTwoFactorEnabled) R.string.status_on else R.string.status_off
                                ),
                                color = badgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        onClick = { appState.navigate("/settings/account/two-factor") },
                    )
                )
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_PASSKEYS,
                        title = stringResource(R.string.passkeys_title),
                        subtitle = stringResource(
                            if (appState.isPasskeyEnabled) R.string.settings_passkeys_on_sub
                            else R.string.settings_passkeys_off_sub
                        ),
                        icon = Icons.Outlined.Key,
                        widget = {
                            val badgeColor = if (appState.isPasskeyEnabled) colors.successGreen else colors.textSecondary
                            Text(
                                text = stringResource(
                                    if (appState.isPasskeyEnabled) R.string.status_on else R.string.status_off
                                ),
                                color = badgeColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        onClick = { appState.navigate("/settings/account/passkeys") },
                    )
                )
                val appLockManager = remember { GlobalContext.getOrNull()?.getOrNull<AppLockManager>() }
                if (appLockManager != null) {
                    val appLockEnabled by appLockManager.isEnabled.collectAsState()
                    val appLockTimeoutSeconds by appLockManager.timeoutSeconds.collectAsState()
                    val canUseBiometrics = remember(context) { BiometricPromptHelper.canAuthenticate(context) }
                    val enablePromptTitle = stringResource(R.string.app_lock_prompt_title)
                    val enablePromptSub = stringResource(
                        if (appLockEnabled) R.string.app_lock_disable_prompt_sub
                        else R.string.app_lock_enable_prompt_sub
                    )
                    add(
                        Preference.PreferenceItem.SwitchPreference(
                            key = SettingsPrefKeys.ACCOUNT_APP_LOCK,
                            title = stringResource(R.string.settings_app_lock_title),
                            subtitle = stringResource(
                                if (canUseBiometrics) R.string.settings_app_lock_sub
                                else R.string.settings_app_lock_unavailable_sub
                            ),
                            icon = Icons.Outlined.Fingerprint,
                            checked = appLockEnabled,
                            enabled = canUseBiometrics || appLockEnabled,
                            onCheckedChanged = { desired ->
                                BiometricPromptHelper.authenticate(
                                    context = context,
                                    title = enablePromptTitle,
                                    subtitle = enablePromptSub,
                                    onSuccess = { appLockManager.setAppLockEnabled(desired) },
                                    onError = { err -> viewModel.setStatusBanner(err, isError = true) },
                                )
                            },
                        )
                    )
                    if (appLockEnabled) {
                        val timeoutEntries = mapOf(
                            0 to stringResource(R.string.app_lock_timeout_immediately),
                            30 to stringResource(R.string.app_lock_timeout_30s),
                            60 to stringResource(R.string.app_lock_timeout_1m),
                            120 to stringResource(R.string.app_lock_timeout_2m),
                            180 to stringResource(R.string.app_lock_timeout_3m),
                            240 to stringResource(R.string.app_lock_timeout_4m),
                            300 to stringResource(R.string.app_lock_timeout_5m),
                        )
                        add(
                            Preference.PreferenceItem.ListPreference(
                                key = SettingsPrefKeys.ACCOUNT_APP_LOCK_TIMEOUT,
                                title = stringResource(R.string.settings_app_lock_timeout_title),
                                value = appLockTimeoutSeconds,
                                entries = timeoutEntries,
                                icon = Icons.Outlined.Schedule,
                                onValueChanged = { seconds -> appLockManager.setTimeoutSeconds(seconds) },
                            )
                        )
                    }
                }
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_SWITCHER,
                        title = stringResource(R.string.settings_account_switcher),
                        subtitle = switcherSubtitle,
                        icon = Icons.Outlined.SwitchAccount,
                        onClick = callbacks.onOpenAccountSwitcher,
                    )
                )
                if (appState.canContribute) {
                    add(
                        Preference.PreferenceItem.TextPreference(
                            key = SettingsPrefKeys.ACCOUNT_CONTRIBUTIONS,
                            title = stringResource(
                                if (appState.hasContributionHubExtraItems) R.string.contrib_hub_title
                                else R.string.contrib_your_contributions_title
                            ),
                            subtitle = stringResource(R.string.contrib_hub_subtitle),
                            icon = Icons.Outlined.Verified,
                            onClick = { appState.navigate(appState.contributionsLandingRoute) },
                        )
                    )
                }
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_SESSIONS,
                        title = stringResource(R.string.settings_active_sessions),
                        subtitle = sessionsSubtitle,
                        icon = Icons.Outlined.Devices,
                        onClick = { appState.navigate("/settings/sessions") },
                    )
                )
                add(
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.ACCOUNT_BLOCKED,
                        title = stringResource(R.string.settings_blocked_accounts),
                        subtitle = blockedSubtitle,
                        icon = Icons.Outlined.Block,
                        onClick = callbacks.onOpenBlockedModal,
                    )
                )
                if (!appState.isChildAccount) {
                    add(
                        Preference.PreferenceItem.TextPreference(
                            key = SettingsPrefKeys.ACCOUNT_CHILD,
                            title = stringResource(R.string.settings_create_child_account),
                            subtitle = stringResource(R.string.family_create_child_row_sub),
                            icon = Icons.Outlined.ChildCare,
                            onClick = { appState.navigate("/settings/account/family/create") },
                        )
                    )
                    add(
                        Preference.PreferenceItem.TextPreference(
                            key = SettingsPrefKeys.ACCOUNT_FAMILY_WEB,
                            title = stringResource(R.string.settings_manage_family),
                            subtitle = stringResource(R.string.family_manage_row_sub),
                            icon = Icons.Outlined.FamilyRestroom,
                            onClick = { appState.navigate("/settings/account/family") },
                        )
                    )
                }
            },
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_session_danger),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ACCOUNT_SIGN_OUT,
                    title = stringResource(R.string.nav_sign_out),
                    subtitle = stringResource(R.string.settings_account_sign_out_sub),
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    onClick = { appState.requestSignOut() },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ACCOUNT_DELETE_ACCOUNT,
                    title = stringResource(R.string.settings_delete_account),
                    subtitle = stringResource(R.string.settings_account_delete_account_sub),
                    icon = Icons.Outlined.DeleteForever,
                    onClick = {
                        viewModel.clearDangerActionError()
                        callbacks.onOpenDangerAction("account")
                    },
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

@Composable
private fun AccountMultiCardCarousel(
    bannerUrl: String?,
    avatarUrl: String?,
    displayName: String,
    handle: String,
    userAttributes: User.Attributes?,
    isUploading: Boolean,
    savedAccounts: List<AccountUser>,
    activeAccountId: String?,
    onPickAvatar: () -> Unit,
    onPickBanner: () -> Unit,
    onSwitchSavedAccount: (String) -> Unit,
    onRemoveSavedAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val otherAccounts = remember(savedAccounts, activeAccountId) {
        savedAccounts.filter { it.id != activeAccountId }
    }
    val totalCards = 1 + otherAccounts.size + 1
    val rowState = rememberLazyListState()
    val snapFlingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)
    val cardHeight = 214.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        val cardWidth = if (totalCards > 1) {
            (maxWidth - 48.dp).coerceIn(272.dp, 360.dp)
        } else {
            (maxWidth - 32.dp)
        }

        LazyRow(
            state = rowState,
            flingBehavior = snapFlingBehavior,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            // 1. Active Account Hero Card
            item(key = "active_account_hero") {
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.5.dp, colors.tint.copy(alpha = 0.55f), KurozoraDimens.ShapeXl),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .background(colors.bgTertiary)
                                .clickable(enabled = !isUploading, onClick = onPickBanner),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!bannerUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = bannerUrl,
                                    contentDescription = stringResource(R.string.settings_account_profile_banner),
                                    alignment = focalPointAlignment(userAttributes?.banner),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                                    .clip(CircleShape)
                                    .background(colors.tint)
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_account_active_badge),
                                    color = colors.btnTintedText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.edit_profile_change_banner),
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .padding(start = 16.dp, top = 68.dp)
                                .size(64.dp),
                        ) {
                            KurozoraCircularPortrait(
                                name = displayName.ifBlank { stringResource(R.string.settings_account_default_name) },
                                imageUrl = avatarUrl,
                                primaryColor = colors.tint,
                                size = 64.dp,
                                fallbackRes = R.drawable.placeholder_user_profile,
                                focalX = userAttributes?.profile?.focalX,
                                focalY = userAttributes?.profile?.focalY,
                                modifier = Modifier
                                    .border(2.dp, colors.bgSecondary, CircleShape)
                                    .clickable(enabled = !isUploading, onClick = onPickAvatar),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(1.5.dp, colors.bgSecondary, CircleShape)
                                    .clickable(enabled = !isUploading, onClick = onPickAvatar),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.edit_profile_change_avatar),
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = displayName.ifBlank { stringResource(R.string.settings_account_default_name) },
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (userAttributes != null) {
                                UserBadgeShelf(
                                    user = userAttributes,
                                    iconSize = 17.dp,
                                    interactive = true,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_tap_avatar_banner, isolateLtr("@$handle")),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 2. Other Saved Account Hero Cards (exact same width & 214.dp height)
            items(
                items = otherAccounts,
                key = { savedAccount -> "saved_account_${savedAccount.id}" },
            ) { savedAccount ->
                val decodedUser = remember(savedAccount.userJson) {
                    decodeSavedAccountUser(savedAccount.userJson)
                }
                val savedBannerUrl = decodedUser?.attributes?.banner?.url
                val savedAvatarUrl = decodedUser?.attributes?.profile?.url ?: savedAccount.profileUrl
                val savedDisplayName = decodedUser?.attributes?.username?.takeIf { it.isNotBlank() }
                    ?: savedAccount.username.ifBlank { stringResource(R.string.settings_account_default_name) }
                val savedHandle = decodedUser?.attributes?.slug?.takeIf { it.isNotBlank() }
                    ?: savedAccount.username.ifBlank { savedAccount.id }
                val savedAttributes = decodedUser?.attributes

                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                                .background(colors.bgTertiary),
                        ) {
                            if (!savedBannerUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = savedBannerUrl,
                                    contentDescription = stringResource(R.string.settings_account_saved_banner),
                                    alignment = focalPointAlignment(savedAttributes?.banner),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .clickable { onRemoveSavedAccount(savedAccount.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .padding(start = 16.dp, top = 68.dp)
                                .size(64.dp),
                        ) {
                            KurozoraCircularPortrait(
                                name = savedDisplayName,
                                imageUrl = savedAvatarUrl,
                                primaryColor = colors.bgTertiary,
                                size = 64.dp,
                                fallbackRes = R.drawable.placeholder_user_profile,
                                focalX = savedAttributes?.profile?.focalX,
                                focalY = savedAttributes?.profile?.focalY,
                                modifier = Modifier.border(2.dp, colors.bgSecondary, CircleShape),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = savedDisplayName,
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (savedAttributes != null) {
                                    UserBadgeShelf(
                                        user = savedAttributes,
                                        iconSize = 16.dp,
                                        interactive = true,
                                    )
                                }
                            }
                            Text(
                                text = isolateLtr("@$savedHandle"),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.tint)
                                .clickable { onSwitchSavedAccount(savedAccount.id) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_account_switch_btn),
                                color = colors.btnTintedText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // 3. Final "Add Account" Card (exact same width & 214.dp height)
            item(key = "add_account_hero_card") {
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.5.dp, colors.tint.copy(alpha = 0.45f), KurozoraDimens.ShapeXl)
                        .clickable(onClick = onAddAccount)
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(colors.tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = stringResource(R.string.settings_add_account),
                            tint = colors.tint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.settings_add_account),
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_add_account_card_desc),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// =============================================================================
// 2. Appearance Sub-Screen
// =============================================================================

@Composable
private fun AppearanceSettingsSubScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val systemDefaultLabel = stringResource(R.string.settings_app_language_system_default)
    val languageEntries = remember(systemDefaultLabel) {
        linkedMapOf<String, String>().apply {
            put(AppLocaleManager.SYSTEM_CODE, systemDefaultLabel)
            AppLocaleManager.supportedLanguages.forEach { lang ->
                put(lang.code, lang.nativeLabel)
            }
        }
    }
    val timezoneEntries = remember { SettingsViewModel.TimezoneOptions.associate { it.first to it.first } }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_theme),
            preferenceItems = listOf(
                Preference.PreferenceItem.CustomPreference(
                    key = SettingsPrefKeys.APPEARANCE_THEME_CAROUSEL,
                    title = stringResource(R.string.settings_app_theme),
                    content = {
                        AppThemeCarouselPreferenceWidget(
                            selectedThemeId = appState.currentTheme.id,
                            themes = state.presetThemes,
                            onThemeSelected = { theme ->
                                appState.selectTheme(theme, showPremiumPrompt = false)
                            },
                        )
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.APPEARANCE_THEME_STORE,
                    title = stringResource(R.string.settings_theme_store),
                    subtitle = appState.currentTheme.name,
                    icon = Icons.Outlined.Palette,
                    onClick = { appState.navigate("/theme-store") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.APPEARANCE_APP_ICON,
                    title = stringResource(R.string.settings_app_icon),
                    subtitle = appState.selectedAppIcon.name,
                    icon = Icons.Outlined.Apps,
                    widget = {
                        KurozoraAppIconSquircle(icon = appState.selectedAppIcon, size = 32.dp)
                    },
                    onClick = { appState.navigate("/app-icons") },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_display),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.APPEARANCE_SHOW_SPOILERS,
                    title = stringResource(R.string.settings_show_spoilers),
                    subtitle = stringResource(R.string.settings_show_spoilers_sub),
                    checked = appState.showSpoilersByDefault,
                    onCheckedChanged = { enabled ->
                        appState.updateShowSpoilersByDefault(enabled)
                        if (state.showSpoilersByDefault != enabled) {
                            viewModel.toggleShowSpoilersByDefault()
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.APPEARANCE_HAPTICS,
                    title = stringResource(R.string.settings_haptic_feedback),
                    subtitle = stringResource(R.string.settings_haptic_feedback_sub),
                    checked = appState.hapticsEnabled,
                    onCheckedChanged = { enabled ->
                        appState.updateHapticsEnabled(enabled)
                        if (state.hapticsEnabled != enabled) {
                            viewModel.toggleHaptics()
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.APPEARANCE_IMAGE_CROSSFADE,
                    title = stringResource(R.string.settings_image_crossfade),
                    subtitle = stringResource(R.string.settings_image_crossfade_sub),
                    checked = appState.imageCrossfadeEnabled,
                    onCheckedChanged = { enabled ->
                        appState.updateImageCrossfadeEnabled(enabled)
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.APPEARANCE_LANGUAGE,
                    title = stringResource(R.string.settings_app_language),
                    value = appState.appLanguageCode,
                    entries = languageEntries,
                    onValueChanged = { code ->
                        appState.updateAppLanguage(code, context)
                        viewModel.saveLanguageViaKit(code)
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.APPEARANCE_TIMEZONE,
                    title = stringResource(R.string.settings_timezone),
                    value = state.selectedTimezone,
                    entries = timezoneEntries,
                    onValueChanged = { tz -> viewModel.saveTimezoneViaKit(tz) },
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// 3. Library Sub-Screen
// =============================================================================

@Composable
private fun LibrarySettingsSubScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    callbacks: SettingsSubScreenCallbacks,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val animeLabel = stringResource(R.string.nav_anime)
    val mangaLabel = stringResource(R.string.nav_manga)
    val gamesLabel = stringResource(R.string.nav_games)
    val compactLabel = stringResource(R.string.media_display_compact)
    val bigLabel = stringResource(R.string.media_display_big)
    val listLabel = stringResource(R.string.media_display_list)
    val quickLabel = stringResource(R.string.settings_rating_quick)
    val standardLabel = stringResource(R.string.settings_rating_standard)
    val detailedLabel = stringResource(R.string.settings_rating_detailed)

    val kindEntries = remember(animeLabel, mangaLabel, gamesLabel) {
        linkedMapOf(
            KKLibrary.Kind.SHOWS to animeLabel,
            KKLibrary.Kind.LITERATURES to mangaLabel,
            KKLibrary.Kind.GAMES to gamesLabel,
        )
    }
    val viewModeEntries = remember(compactLabel, bigLabel, listLabel) {
        linkedMapOf(
            MediaCardViewMode.Compact to compactLabel,
            MediaCardViewMode.Big to bigLabel,
            MediaCardViewMode.List to listLabel,
        )
    }
    // Keep the app-wide rating style in step with the saved/hydrated preference.
    LaunchedEffect(state.selectedRatingStyle) {
        RatingStyleSupport.fromStorage(state.selectedRatingStyle)?.let { style ->
            if (appState.ratingStyle != style) appState.updateRatingStyle(style)
        }
    }
    val ratingStyleEntries = remember(quickLabel, standardLabel, detailedLabel) {
        linkedMapOf(
            "Quick Reaction" to quickLabel,
            "Standard" to standardLabel,
            "Detailed Review" to detailedLabel,
        )
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_manage_library),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.LIBRARY_IMPORT_XML,
                    title = stringResource(R.string.settings_import_library_xml),
                    subtitle = state.selectedImportFile?.let { file ->
                        stringResource(R.string.settings_import_selected_file, file.fileName, formatByteSize(file.sizeBytes))
                    } ?: stringResource(R.string.settings_import_library_sub),
                    icon = Icons.Outlined.UploadFile,
                    onClick = callbacks.onOpenImportDialog,
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.LIBRARY_DELETE_LIBRARY,
                    title = stringResource(R.string.settings_delete_library),
                    subtitle = stringResource(R.string.settings_delete_library_sub),
                    icon = Icons.Outlined.DeleteSweep,
                    enabled = appState.isAuthenticated,
                    onClick = {
                        viewModel.clearDangerActionError()
                        callbacks.onOpenDangerAction("library")
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.LIBRARY_EMBEDS,
                    title = stringResource(R.string.embeds_title),
                    subtitle = stringResource(R.string.embeds_settings_sub),
                    icon = Icons.Outlined.Code,
                    enabled = appState.isAuthenticated || appState.isMockKitMode,
                    onClick = { appState.navigate("/settings/library/embeds") },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_display_defaults),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.LIBRARY_DEFAULT_TAB,
                    title = stringResource(R.string.settings_default_library_tab),
                    value = state.defaultLibraryKind,
                    entries = kindEntries,
                    onValueChanged = { viewModel.updateDefaultLibraryKind(it) },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.LIBRARY_DEFAULT_VIEW_MODE,
                    title = stringResource(R.string.settings_default_view_mode),
                    value = when (state.defaultLibraryViewMode) {
                        MediaCardViewMode.Big -> MediaCardViewMode.Big
                        MediaCardViewMode.List -> MediaCardViewMode.List
                        else -> MediaCardViewMode.Compact
                    },
                    entries = viewModeEntries,
                    onValueChanged = { mode ->
                        viewModel.updateDefaultLibraryViewMode(mode)
                        appState.updateDefaultLibraryViewMode(mode)
                    },
                ),
                Preference.PreferenceItem.SliderPreference(
                    key = SettingsPrefKeys.LIBRARY_GRID_COLUMNS,
                    title = stringResource(R.string.settings_default_grid_columns),
                    subtitle = stringResource(R.string.settings_default_grid_columns_sub),
                    value = state.defaultLibraryGridColumns,
                    valueString = "${state.defaultLibraryGridColumns}",
                    valueRange = 2..5,
                    steps = 2,
                    onValueChanged = { cols ->
                        viewModel.updateDefaultLibraryGridColumns(cols)
                        appState.updateDefaultLibraryGridColumns(cols)
                    },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_tracking_episodes),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.LIBRARY_RATING_STYLE,
                    title = stringResource(R.string.settings_rating_style),
                    value = state.selectedRatingStyle,
                    entries = ratingStyleEntries,
                    onValueChanged = {
                        viewModel.saveRatingStyleViaKit(it)
                        RatingStyleSupport.fromStorage(it)?.let(appState::updateRatingStyle)
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.LIBRARY_HIDE_FILLERS,
                    title = stringResource(R.string.settings_hide_fillers),
                    subtitle = stringResource(R.string.settings_hide_fillers_sub),
                    checked = state.hideFillersByDefault,
                    onCheckedChanged = { viewModel.updateHideFillersByDefault(it) },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_reminders),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.LIBRARY_EXPORT_REMINDERS_ICS,
                    title = stringResource(R.string.settings_export_reminders_ics),
                    subtitle = if (state.isExportingReminders) {
                        stringResource(R.string.settings_export_reminders_downloading)
                    } else {
                        stringResource(R.string.settings_export_reminders_sub)
                    },
                    icon = Icons.Outlined.CalendarMonth,
                    enabled = !state.isExportingReminders,
                    onClick = callbacks.onExportRemindersIcs,
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// 4. Browse & Content Sub-Screen
// =============================================================================

@Composable
private fun BrowseSettingsSubScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val tvRatingEntries = remember {
        SettingsViewModel.TvRatingOptions.associate { it.first to it.first }
    }
    val scopeKurozoraLabel = stringResource(R.string.search_scope_kurozora)
    val scopeLibraryLabel = stringResource(R.string.search_scope_library)
    val searchScopeEntries = remember(scopeKurozoraLabel, scopeLibraryLabel) {
        linkedMapOf(
            KKSearchScope.kurozora to scopeKurozoraLabel,
            KKSearchScope.library to scopeLibraryLabel,
        )
    }

    val autoLabel = stringResource(R.string.media_display_auto)
    val compactLabel = stringResource(R.string.media_display_compact)
    val bigLabel = stringResource(R.string.media_display_big)
    val listLabel = stringResource(R.string.media_display_list)
    val browseViewModeEntries = remember(autoLabel, compactLabel, bigLabel, listLabel) {
        linkedMapOf(
            "auto" to autoLabel,
            MediaCardViewMode.Compact.name to compactLabel,
            MediaCardViewMode.Big.name to bigLabel,
            MediaCardViewMode.List.name to listLabel,
        )
    }
    val browseColumnsEntries = remember(autoLabel) {
        linkedMapOf(
            0 to autoLabel,
            2 to "2",
            3 to "3",
            4 to "4",
            5 to "5",
        )
    }
    val activeBrowseViewKey = when (state.defaultBrowseViewMode) {
        MediaCardViewMode.Compact -> MediaCardViewMode.Compact.name
        MediaCardViewMode.Big -> MediaCardViewMode.Big.name
        MediaCardViewMode.List -> MediaCardViewMode.List.name
        else -> "auto"
    }

    val historySubtitle = when (state.recentSearchCount) {
        0 -> "No recent searches saved"
        1 -> "1 recent search saved"
        else -> "${state.recentSearchCount} recent searches saved"
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_browse_display_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.BROWSE_DEFAULT_VIEW_MODE,
                    title = stringResource(R.string.settings_browse_default_view_mode),
                    value = activeBrowseViewKey,
                    entries = browseViewModeEntries,
                    onValueChanged = { selectedKey ->
                        val parsed = if (selectedKey == "auto") {
                            null
                        } else {
                            runCatching { MediaCardViewMode.valueOf(selectedKey) }.getOrNull()
                        }
                        viewModel.updateDefaultBrowseViewMode(parsed)
                        appState.updateDefaultBrowseViewMode(parsed)
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.BROWSE_GRID_COLUMNS,
                    title = stringResource(R.string.settings_browse_grid_columns),
                    value = if (state.defaultBrowseGridColumns in 2..5) state.defaultBrowseGridColumns else 0,
                    entries = browseColumnsEntries,
                    onValueChanged = { cols ->
                        viewModel.updateDefaultBrowseGridColumns(cols)
                        appState.updateDefaultBrowseGridColumns(cols)
                    },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_cat_browse),
            preferenceItems = listOf(
                if (appState.isChildAccount) {
                    val parentLabel = appState.familyParent?.attributes?.let { attrs ->
                        attrs.username.ifBlank { "@${attrs.slug}" }
                    } ?: stringResource(R.string.family_parent_fallback)
                    Preference.PreferenceItem.TextPreference(
                        key = SettingsPrefKeys.BROWSE_TV_RATING,
                        title = stringResource(R.string.settings_tv_rating),
                        subtitle = stringResource(R.string.family_child_tv_rating_locked, parentLabel),
                        enabled = false,
                        onClick = {},
                    )
                } else {
                    Preference.PreferenceItem.ListPreference(
                        key = SettingsPrefKeys.BROWSE_TV_RATING,
                        title = stringResource(R.string.settings_tv_rating),
                        value = state.selectedTvRating,
                        entries = tvRatingEntries,
                        onValueChanged = {
                            viewModel.saveTvRatingViaKit(it)
                            appState.updatePreferredTvRating(it)
                        },
                    )
                },
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.BROWSE_SEARCH_SCOPE,
                    title = stringResource(R.string.settings_default_search_scope),
                    value = state.defaultSearchScope,
                    entries = searchScopeEntries,
                    onValueChanged = { viewModel.updateDefaultSearchScope(it) },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.BROWSE_CLEAR_SEARCH_HISTORY,
                    title = stringResource(R.string.settings_clear_search_history),
                    subtitle = historySubtitle,
                    icon = Icons.Outlined.History,
                    enabled = state.recentSearchCount > 0,
                    onClick = { viewModel.clearSearchHistory() },
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// 5. Playback & Media Sub-Screen
// =============================================================================

@Composable
private fun PlaybackSettingsSubScreen(
    appState: KurozoraAppState,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val offLabel = stringResource(R.string.settings_off)
    val modePreviewLabel = stringResource(R.string.settings_music_mode_preview)
    val modeYoutubeLabel = stringResource(R.string.settings_music_mode_youtube_video)
    val modeExternalLabel = stringResource(R.string.settings_music_mode_external_app)
    val musicModeEntries = remember(modePreviewLabel, modeYoutubeLabel, modeExternalLabel) {
        linkedMapOf(
            app.kurozora.core.media.MusicPlaybackMode.IN_APP_PREVIEW to modePreviewLabel,
            app.kurozora.core.media.MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO to modeYoutubeLabel,
            app.kurozora.core.media.MusicPlaybackMode.OPEN_PREFERRED_SERVICE to modeExternalLabel,
        )
    }

    val autoServiceLabel = stringResource(R.string.music_service_auto)
    val streamingServiceEntries = remember(autoServiceLabel) {
        linkedMapOf<app.kurozora.core.media.MusicStreamingService, String>().apply {
            put(app.kurozora.core.media.MusicStreamingService.AUTO, autoServiceLabel)
            app.kurozora.core.media.MusicStreamingService.ConcreteServices.forEach { svc ->
                put(svc, svc.displayName)
            }
        }
    }

    val previewAutoLabel = stringResource(R.string.settings_music_preview_auto)
    val previewSourceEntries = remember(previewAutoLabel) {
        linkedMapOf(
            app.kurozora.core.media.MusicPreviewSource.AUTO to previewAutoLabel,
            app.kurozora.core.media.MusicPreviewSource.APPLE_MUSIC to "Apple Music",
            app.kurozora.core.media.MusicPreviewSource.DEEZER to "Deezer",
        )
    }

    val translationEntries = remember(offLabel) {
        linkedMapOf(
            "" to offLabel,
            "en" to "English",
            "tr" to "Türkçe",
            "ja" to "日本語",
            "es" to "Español",
            "fr" to "Français",
            "de" to "Deutsch",
            "ko" to "한국어",
        )
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_playback_music_group),
            preferenceItems = listOf(
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.PLAYBACK_MUSIC_MODE,
                    title = stringResource(R.string.settings_music_playback_mode),
                    subtitle = musicModeEntries[appState.musicPlaybackMode]
                        ?: stringResource(R.string.settings_music_playback_mode_desc),
                    icon = Icons.Outlined.PlayCircle,
                    value = appState.musicPlaybackMode,
                    entries = musicModeEntries,
                    onValueChanged = { mode -> appState.updateMusicPlaybackMode(mode) },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.PLAYBACK_MUSIC_SERVICE,
                    title = stringResource(R.string.settings_music_preferred_service),
                    subtitle = streamingServiceEntries[appState.preferredMusicService]
                        ?: stringResource(R.string.settings_music_preferred_service_desc),
                    icon = Icons.Outlined.LibraryMusic,
                    value = appState.preferredMusicService,
                    entries = streamingServiceEntries,
                    onValueChanged = { service -> appState.updatePreferredMusicService(service) },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.PLAYBACK_PREVIEW_SOURCE,
                    title = stringResource(R.string.settings_music_preview_source),
                    subtitle = previewSourceEntries[appState.musicPreviewSource]
                        ?: stringResource(R.string.settings_music_preview_source_desc),
                    icon = Icons.Outlined.MusicNote,
                    value = appState.musicPreviewSource,
                    entries = previewSourceEntries,
                    onValueChanged = { source -> appState.updateMusicPreviewSource(source) },
                ),
                Preference.PreferenceItem.InfoPreference(
                    key = SettingsPrefKeys.PLAYBACK_MUSIC_COMPLIANCE_NOTE,
                    title = stringResource(R.string.settings_music_compliance_note),
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_trailers),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.PLAYBACK_TRAILER_AUTOPLAY,
                    title = stringResource(R.string.settings_trailer_autoplay),
                    subtitle = stringResource(R.string.settings_trailer_autoplay_sub),
                    checked = appState.trailerAutoPlay,
                    onCheckedChanged = { appState.updateTrailerAutoPlay(it) },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.PLAYBACK_WARN_CELLULAR,
                    title = stringResource(R.string.settings_warn_cellular),
                    subtitle = stringResource(R.string.settings_warn_cellular_sub),
                    checked = appState.warnTrailersOnCellular,
                    onCheckedChanged = { appState.updateWarnTrailersOnCellular(it) },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_music_lyrics),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.PLAYBACK_LYRICS_ROMAJI,
                    title = stringResource(R.string.settings_lyrics_romaji),
                    subtitle = stringResource(R.string.settings_lyrics_romaji_sub),
                    checked = appState.showLyricsRomaji,
                    onCheckedChanged = { showRomaji ->
                        appState.updateLyricsDefaults(showRomaji, appState.lyricsTranslationLanguage)
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.PLAYBACK_LYRICS_TRANSLATION,
                    title = stringResource(R.string.settings_lyrics_translation),
                    value = appState.lyricsTranslationLanguage.ifBlank { "" },
                    entries = translationEntries,
                    onValueChanged = { langCode ->
                        appState.updateLyricsDefaults(appState.showLyricsRomaji, langCode)
                    },
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// 6. Notifications Sub-Screen
// =============================================================================

@Composable
private fun NotificationsSettingsSubScreen(
    appState: KurozoraAppState,
    viewModel: SettingsViewModel,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val locale = currentAppLocale()
    val colors = LocalKurozoraColors.current
    val settingsManager = remember {
        GlobalContext.getOrNull()?.getOrNull<SettingsManager>()
    }
    var scheduledCount by remember {
        mutableStateOf(settingsManager?.getScheduledReminderCount() ?: 0)
    }
    var permissionDenied by remember { mutableStateOf(false) }

    LaunchedEffect(
        appState.currentUserId,
        appState.activeSettingsScope,
        appState.episodeReminderNotificationsEnabled,
        appState.episodeReminderLeadMinutes,
    ) {
        scheduledCount = settingsManager?.getScheduledReminderCount() ?: 0
    }

    fun enableRemindersAndSync() {
        EpisodeNotificationChannel.ensureCreated(context)
        appState.updateEpisodeReminderNotificationsEnabled(true)
        EpisodeReminderScheduler.syncPeriodicSchedule(context, enabled = true)
        if (appState.isAuthenticated || appState.isMockKitMode) {
            EpisodeReminderScheduler.triggerImmediateSync(context)
            viewModel.setStatusBanner("Episode broadcast reminders enabled. Syncing upcoming alerts…", isError = false)
        } else {
            viewModel.setStatusBanner("Episode broadcast reminders enabled. Sign in to sync your reminded anime.", isError = false)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            permissionDenied = false
            enableRemindersAndSync()
        } else {
            permissionDenied = true
            appState.updateEpisodeReminderNotificationsEnabled(false)
            EpisodeReminderScheduler.cancelAllEpisodeReminders(context)
            viewModel.setStatusBanner(
                "Notification permission denied. Enable notifications in Android system settings to receive episode alerts.",
                isError = true,
            )
        }
    }

    val timing0Label = stringResource(R.string.settings_reminder_timing_0)
    val timing15Label = stringResource(R.string.settings_reminder_timing_15)
    val timing30Label = stringResource(R.string.settings_reminder_timing_30)
    val timing60Label = stringResource(R.string.settings_reminder_timing_60)
    val timingEntries = remember(timing0Label, timing15Label, timing30Label, timing60Label) {
        linkedMapOf(
            0 to timing0Label,
            15 to timing15Label,
            30 to timing30Label,
            60 to timing60Label,
        )
    }

    val syncSubtitle = when {
        !appState.isAuthenticated && !appState.isMockKitMode ->
            stringResource(R.string.settings_sync_reminders_guest)
        !appState.episodeReminderNotificationsEnabled ->
            stringResource(R.string.settings_sync_reminders_disabled)
        scheduledCount > 0 ->
            pluralStringResource(R.plurals.plural_scheduled_reminders, scheduledCount, scheduledCount)
        else ->
            stringResource(R.string.settings_sync_reminders_none)
    }

    val reminderItems = buildList<Preference.PreferenceItem> {
        add(
            Preference.PreferenceItem.SwitchPreference(
                key = SettingsPrefKeys.NOTIFICATIONS_EPISODE_REMINDERS,
                title = stringResource(R.string.settings_episode_reminders),
                subtitle = stringResource(R.string.settings_episode_reminders_sub),
                icon = Icons.Outlined.NotificationsActive,
                checked = appState.episodeReminderNotificationsEnabled,
                onCheckedChanged = { enabled ->
                    if (!enabled) {
                        permissionDenied = false
                        appState.updateEpisodeReminderNotificationsEnabled(false)
                        settingsManager?.setScheduledReminderCount(0)
                        scheduledCount = 0
                        EpisodeReminderScheduler.cancelAllEpisodeReminders(context)
                        viewModel.setStatusBanner("Episode broadcast reminders turned off.", isError = false)
                    } else {
                        val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsRuntimePermission) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                            permissionDenied = true
                            viewModel.setStatusBanner(
                                "Notifications are blocked for Kurozora in system settings.",
                                isError = true,
                            )
                        } else {
                            permissionDenied = false
                            enableRemindersAndSync()
                        }
                    }
                },
            )
        )
        if (permissionDenied) {
            add(
                Preference.PreferenceItem.CustomPreference(
                    key = "notifications_permission_denied_banner",
                    title = stringResource(R.string.settings_perm_required_banner),
                    content = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.dangerRed.copy(alpha = 0.14f))
                                .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeLg)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = colors.dangerRed,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.settings_perm_required_banner),
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val opened = openAppNotificationSettings(context)
                                    if (!opened) {
                                        viewModel.setStatusBanner("Could not open Android notification settings.", isError = true)
                                    }
                                },
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_open_settings),
                                    color = colors.tint,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    },
                )
            )
        }
        add(
            Preference.PreferenceItem.ListPreference(
                key = SettingsPrefKeys.NOTIFICATIONS_REMINDER_TIMING,
                title = stringResource(R.string.settings_reminder_timing),
                icon = Icons.Outlined.Schedule,
                value = appState.episodeReminderLeadMinutes,
                entries = timingEntries,
                enabled = appState.episodeReminderNotificationsEnabled,
                onValueChanged = { leadMinutes ->
                    appState.updateEpisodeReminderLeadMinutes(leadMinutes)
                    if (appState.episodeReminderNotificationsEnabled && (appState.isAuthenticated || appState.isMockKitMode)) {
                        EpisodeReminderScheduler.triggerImmediateSync(context)
                    }
                },
            )
        )
        add(
            Preference.PreferenceItem.TextPreference(
                key = SettingsPrefKeys.NOTIFICATIONS_SYNC_REMINDERS_NOW,
                title = stringResource(R.string.settings_sync_reminders_now),
                subtitle = syncSubtitle,
                icon = Icons.Outlined.Sync,
                onClick = {
                    if (!appState.isAuthenticated && !appState.isMockKitMode) {
                        viewModel.setStatusBanner("Sign in to sync your episode broadcast reminders.", isError = true)
                    } else if (!appState.episodeReminderNotificationsEnabled) {
                        viewModel.setStatusBanner("Enable Episode Broadcast Reminders first.", isError = true)
                    } else {
                        EpisodeReminderScheduler.triggerImmediateSync(context)
                        scheduledCount = settingsManager?.getScheduledReminderCount() ?: scheduledCount
                        viewModel.setStatusBanner("Syncing episode broadcast reminders…", isError = false)
                    }
                },
            )
        )
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_episode_reminders),
            preferenceItems = reminderItems,
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_cat_notifications),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.NOTIFICATIONS_UNREAD_BADGE,
                    title = stringResource(R.string.settings_unread_badge),
                    subtitle = stringResource(R.string.settings_unread_badge_sub),
                    checked = appState.showUnreadNotificationBadge,
                    onCheckedChanged = { appState.updateShowUnreadNotificationBadge(it) },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.NOTIFICATIONS_ANDROID_CHANNELS,
                    title = stringResource(R.string.settings_android_channels),
                    subtitle = stringResource(R.string.settings_android_channels_sub),
                    icon = Icons.Outlined.NotificationsActive,
                    onClick = {
                        val opened = openAppNotificationSettings(context)
                        if (!opened) {
                            viewModel.setStatusBanner("Could not open Android notification settings.", isError = true)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.NOTIFICATIONS_OPEN_INBOX,
                    title = stringResource(R.string.settings_open_notifications),
                    subtitle = if (appState.isAuthenticated && appState.unreadNotificationsCount > 0) {
                        stringResource(R.string.notifications_unread, appState.unreadNotificationsCount)
                    } else {
                        stringResource(R.string.notifications_title)
                    },
                    icon = Icons.Outlined.NotificationsNone,
                    onClick = { appState.navigate("/notifications") },
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// 7. Data and Storage Sub-Screen
// =============================================================================

@Composable
private fun DataStorageSettingsSubScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val locale = currentAppLocale()
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    val translationManager = remember {
        GlobalContext.getOrNull()?.get<OnDeviceTranslationManager>() ?: OnDeviceTranslationManager()
    }
    var storageStats by remember { mutableStateOf(StorageStats(0L, 0L, 0f)) }
    var imageCacheBytes by remember { mutableLongStateOf(0L) }
    var isClearingCache by remember { mutableStateOf(false) }
    var downloadedModels by remember { mutableStateOf<List<String>>(emptyList()) }
    var showModelsDialog by remember { mutableStateOf(false) }
    var deletingModelCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val (stats, cacheSize) = withContext(Dispatchers.IO) {
            readInternalStorageStats(context) to calculateCoilCacheSizeBytes(context)
        }
        storageStats = stats
        imageCacheBytes = cacheSize
        downloadedModels = translationManager.getDownloadedLanguageModels().sorted()
        viewModel.refreshLocalDiagnostics()
    }

    val librarySyncProgress by viewModel.librarySyncProgress.collectAsState()
    val effectiveSyncing = state.isSyncingOfflineQueue || librarySyncProgress.isSyncing
    val lastLibrarySyncedAtEpoch = librarySyncProgress.lastSyncedAtEpoch?.takeIf { it > 0L }
    val pendingActionsPlural = if (state.pendingOfflineActionsCount > 0) {
        pluralStringResource(R.plurals.plural_offline_actions, state.pendingOfflineActionsCount, state.pendingOfflineActionsCount)
    } else ""
    val offlineSubtitle = if (state.pendingOfflineActionsCount == 0) {
        stringResource(R.string.settings_offline_all_synced)
    } else {
        stringResource(R.string.settings_offline_tap_clear, pendingActionsPlural)
    }
    val lastSyncedLabel = lastLibrarySyncedAtEpoch?.let { epoch ->
        val diffSec = ((System.currentTimeMillis() / 1000L) - epoch).coerceAtLeast(0L)
        when {
            diffSec < 60L -> stringResource(R.string.library_sync_status_synced_just_now)
            diffSec < 3600L -> stringResource(
                R.string.library_sync_status_synced_minutes_ago,
                (diffSec / 60L).toInt().coerceAtLeast(1),
            )
            diffSec < 86_400L -> stringResource(
                R.string.library_sync_status_synced_hours_ago,
                (diffSec / 3600L).toInt().coerceAtLeast(1),
            )
            else -> stringResource(
                R.string.library_sync_status_synced_days_ago,
                (diffSec / 86_400L).toInt().coerceAtLeast(1),
            )
        }
    }

    val modelsEmptyLabel = stringResource(R.string.settings_translation_models_empty)
    val modelsSubtitle = if (downloadedModels.isEmpty()) {
        modelsEmptyLabel
    } else {
        "${downloadedModels.joinToString(", ") { languageNativeDisplayName(it) }} (${downloadedModels.size})"
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_storage_usage),
            preferenceItems = listOf(
                Preference.PreferenceItem.CustomPreference(
                    key = SettingsPrefKeys.DATA_STORAGE_BAR,
                    title = stringResource(R.string.settings_device_storage),
                    content = {
                        StorageInfoBar(
                            availableBytes = storageStats.availableBytes,
                            totalBytes = storageStats.totalBytes,
                        )
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.DATA_CLEAR_IMAGE_CACHE,
                    title = stringResource(R.string.settings_clear_image_cache),
                    subtitle = if (isClearingCache) {
                        stringResource(R.string.settings_clearing_cache)
                    } else {
                        stringResource(R.string.settings_cache_used, formatByteSize(imageCacheBytes, locale))
                    },
                    icon = Icons.Outlined.CleaningServices,
                    onClick = {
                        if (isClearingCache) return@TextPreference
                        scope.launch {
                            isClearingCache = true
                            val freed = withContext(Dispatchers.IO) { clearCoilImageCache(context) }
                            val remaining = withContext(Dispatchers.IO) { calculateCoilCacheSizeBytes(context) }
                            imageCacheBytes = remaining
                            isClearingCache = false
                            viewModel.setStatusBanner(
                                message = "Cleared ${formatByteSize(freed, locale)} of cached images.",
                                isError = false,
                            )
                        }
                    },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_translation_section),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.DATA_TRANSLATION_WIFI_ONLY,
                    title = stringResource(R.string.settings_translation_wifi_only),
                    subtitle = stringResource(R.string.settings_translation_wifi_only_sub),
                    checked = appState.translationWifiOnly,
                    onCheckedChanged = { appState.updateTranslationWifiOnly(it) },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.DATA_TRANSLATION_MODELS,
                    title = stringResource(R.string.settings_translation_models_title),
                    subtitle = modelsSubtitle,
                    icon = Icons.Outlined.Translate,
                    onClick = {
                        scope.launch {
                            downloadedModels = translationManager.getDownloadedLanguageModels().sorted()
                        }
                        showModelsDialog = true
                    },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_offline_sync),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.DATA_SYNC_OFFLINE_QUEUE,
                    title = stringResource(R.string.settings_sync_now),
                    subtitle = when {
                        effectiveSyncing -> stringResource(R.string.library_sync_status_syncing)
                        !state.isOnline && state.pendingOfflineActionsCount > 0 ->
                            stringResource(R.string.settings_sync_now_offline, pendingActionsPlural)
                        !state.isOnline -> stringResource(R.string.library_sync_status_offline_cached)
                        state.pendingOfflineActionsCount > 0 ->
                            stringResource(R.string.settings_sync_now_ready, pendingActionsPlural)
                        lastSyncedLabel != null -> lastSyncedLabel
                        else -> stringResource(R.string.settings_sync_now_empty)
                    },
                    icon = Icons.Outlined.Sync,
                    enabled = state.isOnline && !effectiveSyncing &&
                        (state.pendingOfflineActionsCount > 0 || appState.isAuthenticated || appState.isMockKitMode),
                    onClick = { viewModel.syncOfflineQueueNow() },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.DATA_OFFLINE_QUEUE,
                    title = stringResource(R.string.settings_pending_offline_actions),
                    subtitle = offlineSubtitle,
                    icon = Icons.Outlined.CloudOff,
                    onClick = if (state.pendingOfflineActionsCount > 0) {
                        { viewModel.clearOfflineQueue() }
                    } else {
                        null
                    },
                ),
                Preference.PreferenceItem.InfoPreference(
                    key = SettingsPrefKeys.DATA_STORAGE_INFO,
                    title = stringResource(R.string.settings_storage_info),
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )

    if (showModelsDialog) {
        AlertDialog(
            onDismissRequest = { if (deletingModelCode == null) showModelsDialog = false },
            containerColor = colors.bgPrimary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = stringResource(R.string.settings_translation_models_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                if (downloadedModels.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_translation_models_empty),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        downloadedModels.forEach { langCode ->
                            val isDeletingThis = deletingModelCode == langCode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.bgSecondary)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = languageNativeDisplayName(langCode),
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = langCode.uppercase(),
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                    )
                                }
                                if (isDeletingThis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.tint,
                                    )
                                } else {
                                    IconButton(
                                        enabled = deletingModelCode == null,
                                        onClick = {
                                            scope.launch {
                                                deletingModelCode = langCode
                                                val removed = translationManager.deleteLanguageModel(langCode)
                                                downloadedModels = translationManager.getDownloadedLanguageModels().sorted()
                                                deletingModelCode = null
                                                viewModel.setStatusBanner(
                                                    message = if (removed) {
                                                        "Removed ${languageNativeDisplayName(langCode)} translation model."
                                                    } else {
                                                        "Could not remove ${languageNativeDisplayName(langCode)} translation model."
                                                    },
                                                    isError = !removed,
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.settings_translation_model_delete),
                                            tint = colors.dangerRed,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = deletingModelCode == null,
                    onClick = { showModelsDialog = false },
                ) {
                    Text(
                        text = stringResource(R.string.action_close),
                        color = colors.tint,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
        )
    }
}

// =============================================================================
// 8. Advanced Sub-Screen
// =============================================================================

@Composable
private fun AdvancedSettingsSubScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    callbacks: SettingsSubScreenCallbacks,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val logLevelEntries = remember {
        if (BuildConfig.DEBUG) {
            linkedMapOf(
                LogLevel.VERBOSE to "Verbose",
                LogLevel.DEBUG to "Debug",
                LogLevel.INFO to "Info",
                LogLevel.WARN to "Warning",
                LogLevel.ERROR to "Error",
                LogLevel.NONE to "Off",
            )
        } else {
            linkedMapOf(
                LogLevel.WARN to "Warning",
                LogLevel.ERROR to "Error",
                LogLevel.NONE to "Off",
            )
        }
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_cat_advanced),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    key = SettingsPrefKeys.ADVANCED_CRASH_REPORTING,
                    title = stringResource(R.string.settings_crash_reporting),
                    subtitle = stringResource(R.string.settings_crash_reporting_sub),
                    checked = state.crashReportingEnabled,
                    icon = Icons.Outlined.Security,
                    onCheckedChanged = { enabled ->
                        viewModel.setCrashReportingEnabled(
                            enabled = enabled,
                            application = context.applicationContext as? Application,
                        )
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    key = SettingsPrefKeys.ADVANCED_LOG_LEVEL,
                    title = stringResource(R.string.settings_sdk_log_level),
                    value = state.sdkLogLevel,
                    entries = logLevelEntries,
                    icon = Icons.Outlined.BugReport,
                    onValueChanged = { viewModel.setSdkLogLevel(it) },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ADVANCED_SHARE_LOGS,
                    title = stringResource(R.string.settings_share_debug_logs),
                    subtitle = "${state.debugLogCount} buffered log entries (tokens & API keys automatically redacted)",
                    icon = Icons.Outlined.Share,
                    onClick = {
                        val logsText = viewModel.getSanitizedDebugLogsText()
                        val shared = sharePlainText(context, "Kurozora Sanitized Debug Logs", logsText)
                        if (!shared) {
                            viewModel.setStatusBanner("Could not launch Android Share Sheet.", isError = true)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ADVANCED_CLEAR_LOGS,
                    title = stringResource(R.string.settings_clear_debug_logs),
                    subtitle = if (state.debugLogCount == 0) "Buffer is empty" else "Clear ${state.debugLogCount} buffered entries",
                    icon = Icons.Outlined.DeleteSweep,
                    enabled = state.debugLogCount > 0,
                    onClick = { viewModel.clearDebugLogs() },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ADVANCED_COPY_DIAGNOSTICS,
                    title = stringResource(R.string.settings_copy_diagnostics),
                    subtitle = "Copy version, Android OS, device model, and API info to clipboard",
                    icon = Icons.Outlined.ContentCopy,
                    onClick = {
                        val report = buildDeviceDiagnosticsReport(
                            context = context,
                            apiEndpoint = appState.appConfig?.apiEndpoint ?: "https://api.kurozora.app/v1",
                            apiVersion = state.appApiVersion,
                            useMock = appState.isMockKitMode,
                        )
                        val copied = ExternalLinkUtils.copyToClipboard(context, "Kurozora Diagnostics", report)
                        viewModel.setStatusBanner(
                            message = if (copied) "Copied device & app diagnostics to clipboard." else "Could not copy diagnostics.",
                            isError = !copied,
                        )
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ADVANCED_RESET_PREFS,
                    title = stringResource(R.string.settings_reset_local_prefs),
                    subtitle = stringResource(R.string.settings_reset_local_prefs_sub),
                    icon = Icons.Outlined.RestartAlt,
                    onClick = callbacks.onOpenResetPrefsDialog,
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// 9. Kurozora+ & Extras Sub-Screen
// =============================================================================

@Composable
private fun ExtrasSettingsSubScreen(
    appState: KurozoraAppState,
    highlightKey: String?,
    onHighlightConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val locale = currentAppLocale()
    val colors = LocalKurozoraColors.current

    val externalTrailing: @Composable () -> Unit = {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = "Open external link",
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp),
        )
    }

    val preferences = listOf<Preference>(
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_extras),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_KUROZORA_PLUS,
                    title = stringResource(R.string.settings_kurozora_plus),
                    subtitle = "Unlock supporter themes, icons, and calendar sync",
                    icon = Icons.Outlined.AutoAwesome,
                    onClick = { appState.navigate("/kurozora-plus") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_TIP_JAR,
                    title = stringResource(R.string.settings_tip_jar),
                    subtitle = stringResource(R.string.settings_tip_jar_subtitle),
                    icon = Icons.Outlined.VolunteerActivism,
                    onClick = { appState.navigate("/tip-jar") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_STICKERS,
                    title = stringResource(R.string.settings_stickers),
                    subtitle = stringResource(R.string.settings_stickers_subtitle),
                    icon = Icons.Outlined.EmojiEmotions,
                    onClick = { appState.navigate("/stickers") },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_support_us),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_PATREON,
                    title = stringResource(R.string.settings_support_patreon),
                    subtitle = "patreon.com/kurozora",
                    iconRes = R.drawable.ic_brand_patreon,
                    widget = externalTrailing,
                    onClick = { openExternalOrAlert(context, appState, "Patreon", "https://www.patreon.com/kurozora") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_KOFI,
                    title = stringResource(R.string.settings_support_kofi),
                    subtitle = "ko-fi.com/kurozora",
                    iconRes = R.drawable.ic_brand_kofi,
                    widget = externalTrailing,
                    onClick = { openExternalOrAlert(context, appState, "Ko-Fi", "https://ko-fi.com/kurozora") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_OPEN_COLLECTIVE,
                    title = stringResource(R.string.settings_support_opencollective),
                    subtitle = "opencollective.com/kurozora",
                    iconRes = R.drawable.ic_brand_opencollective,
                    widget = externalTrailing,
                    onClick = { openExternalOrAlert(context, appState, "Open Collective", "https://opencollective.com/kurozora") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.EXTRAS_PAYPAL,
                    title = stringResource(R.string.settings_support_paypal),
                    subtitle = "paypal.me/kurozora",
                    iconRes = R.drawable.ic_brand_paypal,
                    widget = externalTrailing,
                    onClick = { openExternalOrAlert(context, appState, "PayPal", "https://www.paypal.me/kurozora") },
                ),
            ),
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}

// =============================================================================
// Supporting Native Dialogs (XML Import, Blocked Accounts, Account Switcher, Danger Zone, Reset Prefs)
// =============================================================================

@Composable
internal fun LibraryImportXmlDialog(
    state: SettingsState,
    viewModel: SettingsViewModel,
    onPickXml: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    Dialog(onDismissRequest = { if (!state.isImportingLibrary) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_import_dialog_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.settings_import_dialog_desc),
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            DialogDropdownField(
                label = stringResource(R.string.settings_import_library_type),
                options = SettingsViewModel.ImportKindOptions,
                selected = state.importLibraryKind,
                onSelect = { viewModel.selectImportLibraryKind(it) },
            )
            DialogDropdownField(
                label = stringResource(R.string.settings_import_source),
                options = SettingsViewModel.ImportServiceOptions,
                selected = state.importService,
                onSelect = { viewModel.selectImportService(it) },
            )
            DialogDropdownField(
                label = stringResource(R.string.settings_import_behavior),
                options = SettingsViewModel.ImportBehaviorOptions,
                selected = state.importBehavior,
                onSelect = { viewModel.selectImportBehavior(it) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.tint.copy(alpha = 0.6f), KurozoraDimens.ShapeFull)
                        .clickable(enabled = !state.isImportingLibrary, onClick = onPickXml)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.settings_import_choose_xml), color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                val selectedFile = state.selectedImportFile
                if (selectedFile != null) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedFile.fileName,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatByteSize(selectedFile.sizeBytes, locale),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { viewModel.clearSelectedImportFile() },
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.settings_import_no_file),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    enabled = !state.isImportingLibrary,
                    onClick = onDismiss,
                ) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                val canSubmit = !state.isImportingLibrary && state.selectedImportFile != null
                TextButton(
                    enabled = canSubmit,
                    onClick = {
                        viewModel.runLibraryImportViaKit()
                        onDismiss()
                    },
                ) {
                    Text(
                        text = if (state.isImportingLibrary) stringResource(R.string.settings_import_importing) else stringResource(R.string.settings_import_action),
                        color = if (canSubmit) colors.tint else colors.textSecondary.copy(alpha = 0.5f),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AccountSwitcherDialog(
    state: SettingsState,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_accounts_saved_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            if (state.savedAccounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_accounts_saved_empty),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.savedAccounts.forEach { account ->
                        val isActive = account.id == state.activeAccountId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (isActive) colors.tint.copy(alpha = 0.14f) else colors.bgSecondary)
                                .border(
                                    1.dp,
                                    if (isActive) colors.tint else colors.borderPrimary,
                                    KurozoraDimens.ShapeLg,
                                )
                                .clickable(enabled = !isActive) {
                                    onSwitchAccount(account.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                KurozoraCircularPortrait(
                                    name = account.username.ifBlank { stringResource(R.string.settings_account_numbered, account.id) },
                                    imageUrl = account.profileUrl,
                                    primaryColor = colors.tint,
                                    size = 34.dp,
                                    fallbackRes = R.drawable.placeholder_user_profile,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = account.username.ifBlank { stringResource(R.string.settings_account_numbered, account.id) },
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isActive) stringResource(R.string.settings_accounts_active) else stringResource(R.string.settings_accounts_tap_switch),
                                        color = if (isActive) colors.tint else colors.textSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            if (!isActive) {
                                Text(
                                    text = stringResource(R.string.action_remove),
                                    color = colors.dangerRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clickable { onRemoveAccount(account.id) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.borderPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onAddAccount()
                    },
                ) {
                    Text(stringResource(R.string.settings_accounts_add), color = colors.tint, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close), color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
internal fun DangerZoneConfirmDialog(
    action: String,
    state: SettingsState,
    viewModel: SettingsViewModel,
    appState: KurozoraAppState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val passkeyClient = remember {
        GlobalContext.getOrNull()?.get<PasskeyCredentialClient>() ?: AndroidPasskeyCredentialClient()
    }
    val settingsManager = remember {
        GlobalContext.getOrNull()?.get<SettingsManager>()
    }

    val isLibrary = action == "library"
    val title = if (isLibrary) {
        stringResource(R.string.settings_danger_delete_library_title, state.deleteLibraryKind)
    } else {
        stringResource(R.string.settings_danger_delete_account_title)
    }
    val passwordMessage = if (isLibrary) {
        stringResource(R.string.settings_danger_delete_library_desc, state.deleteLibraryKind)
    } else {
        stringResource(R.string.settings_danger_delete_account_desc)
    }
    val passkeyMessage = if (isLibrary) {
        stringResource(R.string.settings_danger_delete_library_passkey_desc, state.deleteLibraryKind)
    } else {
        stringResource(R.string.settings_danger_delete_account_passkey_desc)
    }

    IdentityConfirmationDialog(
        title = title,
        passwordMessage = passwordMessage,
        passkeyMessage = passkeyMessage,
        confirmButtonLabel = stringResource(R.string.action_confirm).uppercase(),
        passkeyIsEnabled = appState.currentUser?.attributes?.passkeyIsEnabled == true,
        kurozoraKit = viewModel.kit,
        passkeyClient = passkeyClient,
        settingsManager = settingsManager,
        isDestructive = true,
        isSubmitting = state.isDangerActionLoading,
        externalError = state.dangerActionError,
        extraHeaderContent = if (isLibrary) {
            {
                DialogDropdownField(
                    label = stringResource(R.string.settings_danger_library_cat),
                    options = listOf("Anime", "Manga", "Games"),
                    selected = state.deleteLibraryKind,
                    onSelect = { viewModel.selectDeleteLibraryKind(it) },
                )
            }
        } else {
            null
        },
        onDismiss = {
            if (!state.isDangerActionLoading) {
                viewModel.clearDangerActionError()
                onDismiss()
            }
        },
        onConfirmed = { credential ->
            if (isLibrary) {
                viewModel.clearLibraryViaKit(credential) { kind ->
                    val prefix = "${kind.value}:"
                    appState.localLibrary.keys.filter { it.startsWith(prefix) }.forEach {
                        appState.localLibrary.remove(it)
                    }
                    onDismiss()
                }
            } else {
                val deletedAccountId = appState.currentUserId.takeIf { it.isNotBlank() }
                    ?: state.activeAccountId
                viewModel.deleteAccountViaKit(credential) {
                    onDismiss()
                    appState.completeAccountDeletion(deletedAccountId, context)
                }
            }
        },
    )
}

@Composable
internal fun ResetLocalPreferencesDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgSecondary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.settings_reset_dialog_title),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.settings_reset_dialog_desc),
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.action_reset), color = colors.dangerRed, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun DialogDropdownField(
    label: String,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(selected, color = colors.textPrimary, fontSize = 13.sp)
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
            ) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = opt,
                                color = if (opt == selected) colors.tint else colors.textPrimary,
                                fontSize = 13.sp,
                            )
                        },
                        onClick = {
                            onSelect(opt)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

private fun openExternalOrAlert(context: Context, appState: KurozoraAppState, title: String, url: String) {
    if (!ExternalLinkUtils.openExternalUrl(context, url)) {
        appState.presentAlert(
            context.getString(R.string.external_link_open_failed_title, title),
            context.getString(R.string.external_link_open_failed_message, url),
        )
    }
}

private fun sharePlainText(context: Context, subject: String, body: String): Boolean =
    ExternalLinkUtils.shareText(context, subject, body)
