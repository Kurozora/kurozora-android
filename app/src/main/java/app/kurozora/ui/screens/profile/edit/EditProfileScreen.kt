package app.kurozora.ui.screens.profile.edit

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.media.CropAspectPreset
import app.kurozora.core.media.ProfileImageProcessor
import app.kurozora.core.util.parseHexColor
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.focalPointAlignment
import app.kurozora.ui.components.media.ImageCropperDialog
import app.kurozora.ui.components.media.ProfileImageStudioSheet
import app.kurozora.ui.components.media.ProfileMediaActionSheet
import app.kurozora.ui.components.media.StudioImageTarget
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Dedicated Edit Profile screen (`/profile/edit`, `/me/edit`, `/settings/edit-profile`)
 * with interactive live 3:1 banner & 1:1 circular avatar preview, Avatar/Banner Studio +
 * native Cropper sibling modal orchestration, deferred field validation, and unsaved-changes guard.
 */
@Composable
fun EditProfileScreen(
    appState: KurozoraAppState,
    viewModel: EditProfileViewModel = kurozoraViewModel(),
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()

    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var activeActionSheetTargetName by rememberSaveable { mutableStateOf<String?>(null) }
    var activeStudioTargetName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCropUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCropPresetName by rememberSaveable { mutableStateOf<String?>(null) }

    var nicknameWasFocused by remember { mutableStateOf(false) }
    var nicknameTouched by remember { mutableStateOf(false) }
    var usernameWasFocused by remember { mutableStateOf(false) }
    var usernameTouched by remember { mutableStateOf(false) }

    LaunchedEffect(appState.currentUserId) {
        viewModel.loadProfile(fallbackUser = appState.currentUser)
    }

    fun handleBackAction() {
        if (state.hasUnsavedChanges && !state.isSaving) {
            showDiscardDialog = true
        } else if (!state.isSaving) {
            appState.navigateBack()
        }
    }

    BackHandler(enabled = state.hasUnsavedChanges && !state.isSaving) {
        showDiscardDialog = true
    }

    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)
    val bannerFallbackColor = parseHexColor(
        state.originalUser?.attributes?.banner?.backgroundColor,
        colors.bgTertiary,
    )
    val avatarFallbackColor = parseHexColor(
        state.originalUser?.attributes?.profile?.backgroundColor,
        colors.tint,
    )

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        disabledTextColor = colors.textSecondary,
        focusedContainerColor = colors.bgSecondary,
        unfocusedContainerColor = colors.bgSecondary,
        disabledContainerColor = colors.bgSecondary.copy(alpha = 0.6f),
        cursorColor = colors.tint,
        focusedBorderColor = colors.tint,
        unfocusedBorderColor = colors.borderPrimary,
        disabledBorderColor = colors.borderPrimary.copy(alpha = 0.6f),
        errorBorderColor = colors.dangerRed,
        focusedLabelColor = colors.tint,
        unfocusedLabelColor = colors.textSecondary,
        disabledLabelColor = colors.textSecondary,
        errorLabelColor = errorTextColor,
        focusedPlaceholderColor = colors.textSecondary.copy(alpha = 0.7f),
        unfocusedPlaceholderColor = colors.textSecondary.copy(alpha = 0.7f),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        // Top App Bar
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(colors.bgPrimary)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { handleBackAction() },
                    enabled = !state.isSaving,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.profile_edit_profile),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )
                Box(
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.canSave || state.isSaving) {
                                colors.tint
                            } else {
                                colors.tint.copy(alpha = 0.35f)
                            }
                        )
                        .clickable(enabled = state.canSave) {
                            viewModel.saveProfile(
                                onSaved = { updatedUser ->
                                    appState.syncUpdatedUserProfile(updatedUser)
                                    topBannerState?.showSuccess(
                                        resources.getString(R.string.edit_profile_saved)
                                    )
                                    appState.navigateBack()
                                },
                                onBackgroundRefreshed = { refreshedUser ->
                                    appState.syncUpdatedUserProfile(refreshedUser)
                                },
                            )
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.btnTintedText,
                            )
                        }
                        Text(
                            text = if (state.isSaving) {
                                stringResource(R.string.edit_profile_saving)
                            } else {
                                stringResource(R.string.action_save)
                            },
                            color = colors.btnTintedText.copy(
                                alpha = if (state.canSave || state.isSaving) 1f else 0.72f
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.borderPrimary)
        }

        // Scrollable Interactive Preview + Form
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                // Live Interactive Header Preview (3:1 Banner + Overlapping 88.dp Circular Avatar)
                Box(modifier = Modifier.fillMaxWidth()) {
                    // 3:1 Banner with bottom 44.dp clearance for the overlapping 88.dp avatar
                    val effectiveBannerBg = if (state.pendingRemoveBanner) colors.bgTertiary else bannerFallbackColor
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 44.dp)
                            .aspectRatio(3f)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(effectiveBannerBg, colors.bgSecondary)
                                )
                            )
                            .clickable(enabled = !state.isSaving) {
                                activeActionSheetTargetName = StudioImageTarget.BANNER.name
                            }
                    ) {
                        val pendingBannerPath = state.pendingBannerPreviewPath
                        if (!state.pendingRemoveBanner) {
                            if (!pendingBannerPath.isNullOrBlank()) {
                                AsyncImage(
                                    model = File(pendingBannerPath),
                                    contentDescription = stringResource(R.string.edit_profile_change_banner),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (!state.remoteBannerImageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = state.remoteBannerImageUrl,
                                    contentDescription = stringResource(R.string.edit_profile_change_banner),
                                    alignment = focalPointAlignment(state.remoteBannerFocalX, state.remoteBannerFocalY),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        // Subtle dark gradient scrim for crisp control readability
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.28f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.24f),
                                        )
                                    )
                                )
                        )

                        // Top-end Banner controls (subtle status pill + sleek 34.dp frosted Edit icon)
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (state.hasPendingBannerChange) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (state.pendingRemoveBanner) colors.dangerRed else colors.tint)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = if (state.pendingRemoveBanner) {
                                            stringResource(R.string.edit_profile_removing_badge)
                                        } else {
                                            stringResource(R.string.edit_profile_pending_badge)
                                        },
                                        color = if (state.pendingRemoveBanner) Color.White else colors.btnTintedText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                    .clickable(enabled = !state.isSaving) {
                                        activeActionSheetTargetName = StudioImageTarget.BANNER.name
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.edit_profile_change_banner),
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }

                    // Overlapping 88.dp Circular Avatar + optional subtle unsaved status badge
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .clickable(enabled = !state.isSaving) {
                                    activeActionSheetTargetName = StudioImageTarget.AVATAR.name
                                }
                        ) {
                            val pendingAvatarPath = state.pendingAvatarPreviewPath
                            if (state.pendingRemoveAvatar) {
                                KurozoraCircularPortrait(
                                    name = state.nicknameInput.ifBlank { state.originalNickname.ifBlank { "Kurozora" } },
                                    imageUrl = null,
                                    primaryColor = colors.tint,
                                    size = 88.dp,
                                    fallbackRes = R.drawable.placeholder_user_profile,
                                    modifier = Modifier.border(3.dp, colors.bgPrimary, CircleShape),
                                )
                            } else if (!pendingAvatarPath.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(CircleShape)
                                        .background(avatarFallbackColor)
                                        .border(3.dp, colors.bgPrimary, CircleShape),
                                ) {
                                    AsyncImage(
                                        model = File(pendingAvatarPath),
                                        contentDescription = stringResource(R.string.edit_profile_change_avatar),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            } else {
                                KurozoraCircularPortrait(
                                    name = state.nicknameInput.ifBlank { state.originalNickname.ifBlank { "Kurozora" } },
                                    imageUrl = state.remoteProfileImageUrl,
                                    primaryColor = avatarFallbackColor,
                                    size = 88.dp,
                                    fallbackRes = R.drawable.placeholder_user_profile,
                                    focalX = state.remoteProfileFocalX,
                                    focalY = state.remoteProfileFocalY,
                                    modifier = Modifier.border(3.dp, colors.bgPrimary, CircleShape),
                                )
                            }

                            // Bottom-end 30.dp elevated circular edit badge
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSecondary)
                                    .border(2.dp, colors.bgPrimary, CircleShape)
                                    .clickable(enabled = !state.isSaving) {
                                        activeActionSheetTargetName = StudioImageTarget.AVATAR.name
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = stringResource(R.string.edit_profile_change_avatar),
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }

                        if (state.hasPendingAvatarChange) {
                            Box(
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .clip(CircleShape)
                                    .background(if (state.pendingRemoveAvatar) colors.dangerRed else colors.tint)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = if (state.pendingRemoveAvatar) {
                                        stringResource(R.string.edit_profile_removing_badge)
                                    } else {
                                        stringResource(R.string.edit_profile_pending_badge)
                                    },
                                    color = if (state.pendingRemoveAvatar) Color.White else colors.btnTintedText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }

                // Form Fields
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Theme-safe Error Banner
                    state.errorMessage?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.dangerRed.copy(alpha = 0.14f))
                                .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = err,
                                color = errorTextColor,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { viewModel.clearError() },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.action_dismiss),
                                    tint = errorTextColor,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    // 1. Display Name (Nickname)
                    val showNicknameError = (nicknameTouched || state.isNicknameChanged) && !state.isNicknameValid
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = state.nicknameInput,
                            onValueChange = { viewModel.updateNickname(it) },
                            label = { Text(stringResource(R.string.settings_display_name)) },
                            singleLine = true,
                            enabled = !state.isSaving,
                            isError = showNicknameError,
                            shape = RoundedCornerShape(12.dp),
                            colors = textFieldColors,
                            textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        nicknameWasFocused = true
                                    } else if (nicknameWasFocused) {
                                        nicknameTouched = true
                                    }
                                },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = if (showNicknameError) {
                                    stringResource(R.string.edit_profile_nickname_invalid)
                                } else {
                                    ""
                                },
                                color = errorTextColor,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${state.nicknameInput.trim().length}/${EditProfileValidator.MAX_NICKNAME_LENGTH}",
                                color = if (showNicknameError) errorTextColor else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    // 2. Username (@handle)
                    val showUsernameError = state.canEditUsername &&
                        (usernameTouched || state.isUsernameChanged) &&
                        !state.isUsernameValid
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = state.usernameInput,
                            onValueChange = { viewModel.updateUsername(it) },
                            label = { Text(stringResource(R.string.auth_username)) },
                            prefix = {
                                Text(
                                    text = "@",
                                    color = colors.textSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            trailingIcon = if (!state.canEditUsername) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                null
                            },
                            singleLine = true,
                            enabled = state.canEditUsername && !state.isSaving,
                            isError = showUsernameError,
                            shape = RoundedCornerShape(12.dp),
                            colors = textFieldColors,
                            textStyle = TextStyle(
                                fontSize = 15.sp,
                                color = if (state.canEditUsername) colors.textPrimary else colors.textSecondary,
                            ),
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Next,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        usernameWasFocused = true
                                    } else if (usernameWasFocused) {
                                        usernameTouched = true
                                    }
                                },
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            val usernameHelperText = when {
                                showUsernameError -> stringResource(R.string.edit_profile_username_invalid)
                                !state.canEditUsername -> stringResource(R.string.edit_profile_username_locked)
                                !state.isSubscribed && state.canChangeUsername ->
                                    stringResource(R.string.edit_profile_username_one_time)
                                else -> stringResource(R.string.edit_profile_username_hint)
                            }
                            Text(
                                text = usernameHelperText,
                                color = if (showUsernameError) errorTextColor else colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.canEditUsername) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${state.usernameInput.trim().length}/${EditProfileValidator.MAX_USERNAME_LENGTH}",
                                    color = if (showUsernameError) errorTextColor else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }

                    // 3. Biography
                    val showBioError = !state.isBiographyValid
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = state.biographyInput,
                            onValueChange = { viewModel.updateBiography(it) },
                            label = { Text(stringResource(R.string.settings_biography)) },
                            placeholder = { Text(stringResource(R.string.edit_profile_bio_placeholder)) },
                            minLines = 3,
                            maxLines = 6,
                            enabled = !state.isSaving,
                            isError = showBioError,
                            shape = RoundedCornerShape(12.dp),
                            colors = textFieldColors,
                            textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary, lineHeight = 21.sp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = if (showBioError) {
                                    stringResource(R.string.edit_profile_bio_too_long)
                                } else {
                                    ""
                                },
                                color = errorTextColor,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${state.biographyInput.length}/${EditProfileValidator.MAX_BIOGRAPHY_LENGTH}",
                                color = if (showBioError) errorTextColor else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }

                    // 4. Personal Information shortcut (Email & Verification)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .clickable(enabled = !state.isSaving) {
                                appState.navigate("/settings/account/personal-info")
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.personal_info_title),
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.edit_profile_personal_info_link),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    // Sibling Modal 0: Discord-style Media Action Sheet
    val activeActionSheetTarget = activeActionSheetTargetName?.let { name ->
        runCatching { StudioImageTarget.valueOf(name) }.getOrNull()
    }
    if (activeActionSheetTarget != null) {
        val isBanner = activeActionSheetTarget == StudioImageTarget.BANNER
        val hasExistingMedia = if (isBanner) {
            state.hasCustomBanner && !state.pendingRemoveBanner
        } else {
            state.hasCustomAvatar && !state.pendingRemoveAvatar
        }
        val hasPendingChange = if (isBanner) {
            state.hasPendingBannerChange
        } else {
            state.hasPendingAvatarChange
        }
        ProfileMediaActionSheet(
            target = activeActionSheetTarget,
            allowAnimatedGif = state.allowAnimatedGif,
            hasExistingMedia = hasExistingMedia,
            hasPendingChange = hasPendingChange,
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
                if (target == StudioImageTarget.BANNER) {
                    viewModel.markRemoveBanner()
                } else {
                    viewModel.markRemoveAvatar()
                }
            },
            onRevert = if (hasPendingChange) {
                {
                    val target = activeActionSheetTarget
                    activeActionSheetTargetName = null
                    if (target == StudioImageTarget.BANNER) {
                        viewModel.clearPendingBanner()
                    } else {
                        viewModel.clearPendingAvatar()
                    }
                }
            } else {
                null
            },
        )
    }

    // Sibling Modal 1: Avatar & Banner Studio Sheet
    val effectiveAvatarModel: String? = when {
        state.pendingRemoveAvatar -> null
        !state.pendingAvatarPreviewPath.isNullOrBlank() -> "file://${state.pendingAvatarPreviewPath}"
        else -> state.remoteProfileImageUrl
    }
    val effectiveBannerModel: String? = when {
        state.pendingRemoveBanner -> null
        !state.pendingBannerPreviewPath.isNullOrBlank() -> "file://${state.pendingBannerPreviewPath}"
        else -> state.remoteBannerImageUrl
    }
    val activeStudioTarget = activeStudioTargetName?.let { name ->
        runCatching { StudioImageTarget.valueOf(name) }.getOrNull()
    }
    if (activeStudioTarget != null) {
        ProfileImageStudioSheet(
            target = activeStudioTarget,
            kurozoraKit = viewModel.kit,
            allowAnimatedGif = state.allowAnimatedGif,
            initialDisplayName = state.nicknameInput.ifBlank { state.originalNickname },
            currentAvatarUrl = effectiveAvatarModel,
            currentBannerUrl = effectiveBannerModel,
            usernameHandle = state.usernameInput.ifBlank { state.originalUsername },
            currentAvatarFocalX = if (state.pendingRemoveAvatar || state.pendingAvatarPreviewPath != null) null else state.remoteProfileFocalX,
            currentAvatarFocalY = if (state.pendingRemoveAvatar || state.pendingAvatarPreviewPath != null) null else state.remoteProfileFocalY,
            currentBannerFocalX = if (state.pendingRemoveBanner || state.pendingBannerPreviewPath != null) null else state.remoteBannerFocalX,
            currentBannerFocalY = if (state.pendingRemoveBanner || state.pendingBannerPreviewPath != null) null else state.remoteBannerFocalY,
            onDismiss = { activeStudioTargetName = null },
            onPickPhotoUri = { uri ->
                activeStudioTargetName = null
                pendingCropUriString = uri.toString()
                pendingCropPresetName = activeStudioTarget.preset.name
            },
            onApplyRenderedBytes = { bytes ->
                val target = activeStudioTarget
                activeStudioTargetName = null
                scope.launch {
                    val previewFile = withContext(Dispatchers.IO) {
                        runCatching {
                            ProfileImageProcessor.saveLocalPreviewBytes(
                                context = context,
                                bytes = bytes,
                                prefix = if (target == StudioImageTarget.BANNER) "banner" else "avatar",
                            )
                        }.getOrNull()
                    }
                    if (target == StudioImageTarget.BANNER) {
                        viewModel.setPendingBanner(bytes, previewFile?.absolutePath)
                    } else {
                        viewModel.setPendingAvatar(bytes, previewFile?.absolutePath)
                    }
                }
            },
        )
    }

    // Sibling Modal 2: Native Image Cropper Dialog
    val pendingCropUri = pendingCropUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
    val pendingCropPreset = pendingCropPresetName?.let { name ->
        runCatching { CropAspectPreset.valueOf(name) }.getOrNull()
    }
    if (pendingCropUri != null && pendingCropPreset != null) {
        ImageCropperDialog(
            sourceUri = pendingCropUri,
            preset = pendingCropPreset,
            allowAnimatedGif = state.allowAnimatedGif,
            onDismiss = {
                pendingCropUriString = null
                pendingCropPresetName = null
            },
            onCropped = { bytes ->
                val preset = pendingCropPreset
                pendingCropUriString = null
                pendingCropPresetName = null
                scope.launch {
                    val previewFile = withContext(Dispatchers.IO) {
                        runCatching {
                            ProfileImageProcessor.saveLocalPreviewBytes(
                                context = context,
                                bytes = bytes,
                                prefix = if (preset == CropAspectPreset.BANNER) "banner" else "avatar",
                            )
                        }.getOrNull()
                    }
                    if (preset == CropAspectPreset.BANNER) {
                        viewModel.setPendingBanner(bytes, previewFile?.absolutePath)
                    } else {
                        viewModel.setPendingAvatar(bytes, previewFile?.absolutePath)
                    }
                }
            },
        )
    }

    // Sibling Modal 3: Discard Unsaved Changes Confirmation
    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.bgSecondary,
            title = {
                Text(
                    text = stringResource(R.string.edit_profile_discard_title),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.edit_profile_discard_message),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        appState.navigateBack()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.edit_profile_discard_confirm),
                        color = colors.dangerRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary,
                    )
                }
            },
        )
    }
}
