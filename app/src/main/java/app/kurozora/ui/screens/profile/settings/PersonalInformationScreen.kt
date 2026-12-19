package app.kurozora.ui.screens.profile.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.screens.profile.edit.EditProfileValidator
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Native Personal Information screen (`/settings/account/personal-info`)
 * for editing `@username` (`slug`) and initiating dual-confirmed email changes.
 */
@Composable
fun PersonalInformationScreen(
    appState: KurozoraAppState,
    viewModel: PersonalInformationViewModel = kurozoraViewModel(),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(appState.currentUserId) {
        viewModel.load(
            fallbackUser = appState.currentUser,
            onSyncedUser = { appState.syncUpdatedUserProfile(it) },
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh(onSyncedUser = { appState.syncUpdatedUserProfile(it) })
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)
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
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        // Top Bar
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
                    onClick = { appState.navigateBack() },
                    enabled = !state.isSaving,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.personal_info_title),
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
                            if (state.canSave || state.isSaving) colors.tint else colors.tint.copy(alpha = 0.35f)
                        )
                        .clickable(enabled = state.canSave) {
                            viewModel.saveChanges(
                                onSyncedUser = { appState.syncUpdatedUserProfile(it) },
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
                            color = colors.btnTintedText.copy(alpha = if (state.canSave || state.isSaving) 1f else 0.72f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            HorizontalDivider(color = colors.borderPrimary)
        }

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
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (!state.errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = colors.dangerRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = errorTextColor,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }

                if (state.pendingEmailJustRequested || !state.statusMessage.isNullOrBlank()) {
                    val msg = if (state.pendingEmailJustRequested) {
                        stringResource(R.string.personal_info_email_pending_sent)
                    } else {
                        state.statusMessage.orEmpty()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.successGreen.copy(alpha = 0.14f))
                            .border(1.dp, colors.successGreen.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = colors.successGreen,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = msg,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }

                // 1. Username (@handle)
                val showUsernameError = state.isUsernameChanged && !state.isUsernameValid
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.auth_username),
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = state.usernameInput,
                        onValueChange = { viewModel.updateUsernameInput(it) },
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
                        } else null,
                        singleLine = true,
                        enabled = state.canEditUsername && !state.isSaving,
                        isError = showUsernameError,
                        shape = RoundedCornerShape(12.dp),
                        colors = textFieldColors,
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            color = if (state.canEditUsername) colors.textPrimary else colors.textSecondary,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        val helper = when {
                            showUsernameError -> stringResource(R.string.edit_profile_username_invalid)
                            !state.canEditUsername -> stringResource(R.string.edit_profile_username_locked)
                            !state.isSubscribed && state.canChangeUsername -> stringResource(R.string.edit_profile_username_one_time)
                            else -> stringResource(R.string.edit_profile_username_hint)
                        }
                        Text(
                            text = helper,
                            color = if (showUsernameError) errorTextColor else colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.canEditUsername) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${state.trimmedUsername.length}/${EditProfileValidator.MAX_USERNAME_LENGTH}",
                                color = if (showUsernameError) errorTextColor else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                HorizontalDivider(color = colors.borderPrimary)

                // 2. Email Address & Verification Status
                val showEmailError = state.isEmailChanged && !state.isEmailValid
                val warningAmber = Color(0xFFF59E0B)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.auth_email),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val badgeColor = if (state.emailIsVerified) colors.successGreen else warningAmber
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(badgeColor.copy(alpha = 0.16f))
                                .border(1.dp, badgeColor.copy(alpha = 0.55f), CircleShape)
                                .clickable(enabled = !state.emailIsVerified) {
                                    appState.navigate("/settings/account/email-verification")
                                }
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (state.emailIsVerified) R.string.personal_info_email_verified
                                    else R.string.personal_info_email_unverified
                                ),
                                color = if (state.emailIsVerified) colors.successGreen else colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.emailInput,
                        onValueChange = { viewModel.updateEmailInput(it) },
                        label = { Text(stringResource(R.string.auth_email)) },
                        singleLine = true,
                        enabled = !state.isSaving,
                        isError = showEmailError,
                        shape = RoundedCornerShape(12.dp),
                        colors = textFieldColors,
                        textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = if (showEmailError) {
                            stringResource(R.string.personal_info_email_invalid)
                        } else {
                            stringResource(R.string.personal_info_email_dual_confirm_hint)
                        },
                        color = if (showEmailError) errorTextColor else colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                // 3. Pending Email Change Card
                val pending = state.pendingEmail
                if (!pending.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.tint.copy(alpha = 0.10f))
                            .border(1.dp, colors.tint.copy(alpha = 0.4f), KurozoraDimens.ShapeXl)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MarkEmailUnread,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.personal_info_pending_email_title),
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = stringResource(R.string.personal_info_pending_email_body, isolateLtr(pending)),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Row(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .background(colors.bgSecondary)
                                .clickable(enabled = !state.isRefreshing) {
                                    viewModel.refresh(onSyncedUser = { appState.syncUpdatedUserProfile(it) })
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (state.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.tint,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.personal_info_refresh_status),
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // 4. Unverified Email Callout shortcut
                if (!state.emailIsVerified) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(warningAmber.copy(alpha = 0.14f))
                            .border(1.dp, warningAmber.copy(alpha = 0.55f), KurozoraDimens.ShapeXl)
                            .clickable { appState.navigate("/settings/account/email-verification") }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MarkEmailUnread,
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.settings_confirm_email_title),
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.settings_confirm_email_sub),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}
