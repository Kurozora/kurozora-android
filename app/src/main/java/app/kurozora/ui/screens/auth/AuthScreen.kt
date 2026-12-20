package app.kurozora.ui.screens.auth

import android.net.Uri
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.media.CropAspectPreset
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraAppIconSquircle
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.media.ImageCropperDialog
import app.kurozora.ui.components.media.ProfileImageStudioSheet
import app.kurozora.ui.components.media.StudioImageTarget
import app.kurozora.ui.components.security.PasswordRequirementsChecklist
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * `AuthScreen` (`/sign-in`, `/sign-up`, `/forgot-password`) wired to `KurozoraKit.auth()`,
 * including Two-Factor Authentication (`SignInResult.RequiresTwoFactor`) OTP / Recovery Code flow.
 */
@Composable
fun AuthScreen(
    mode: String,
    appState: KurozoraAppState,
    viewModel: AuthViewModel = kurozoraViewModel(),
) {
    LaunchedEffect(mode) {
        viewModel.setMode(mode)
    }

    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    var isAvatarStudioOpen by remember { mutableStateOf(false) }
    var cropperSourceUri by remember { mutableStateOf<Uri?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            KurozoraAppIconSquircle(icon = appState.selectedAppIcon, size = 56.dp)

            val activeTwoFactor = state.twoFactorChallenge
            val topLevelError = resolveTwoFactorErrorMessage(state.errorType, state.errorMessage)
            val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)
            val statusTextColor = if (colors.isLight) Color(0xFF15803D) else Color(0xFF86EFAC)

            if (activeTwoFactor == null) {
                topLevelError?.let { err ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(10.dp),
                    ) {
                        Text(err, color = errorTextColor, fontSize = 12.sp)
                    }
                }

                state.statusMessage?.let { status ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.successGreen.copy(alpha = 0.14f))
                            .border(1.dp, colors.successGreen.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(10.dp),
                    ) {
                        Text(status, color = statusTextColor, fontSize = 12.sp)
                    }
                }
            }

            when {
                activeTwoFactor != null -> {
                    TwoFactorChallengeSection(
                        challenge = activeTwoFactor,
                        onInputChange = { viewModel.updateTwoFactorInput(it) },
                        onToggleMode = { viewModel.toggleUseRecoveryCode() },
                        onSubmit = {
                            viewModel.submitTwoFactor { user, token ->
                                appState.applyAuthenticatedUser(user, token)
                                if (state.email.isNotBlank()) {
                                    appState.currentUserEmail = state.email.trim()
                                }
                                appState.navigate("/")
                            }
                        },
                        onCancel = { viewModel.cancelTwoFactor() },
                    )
                }

                state.mode == "sign-up" -> {
                    Text(
                        text = stringResource(R.string.auth_sign_up_title),
                        color = colors.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.auth_sign_up_subtitle),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    AuthInputField(
                        label = stringResource(R.string.auth_username),
                        placeholder = stringResource(R.string.auth_placeholder_username),
                        value = state.username,
                    ) { viewModel.updateUsername(it) }
                    AuthInputField(
                        label = stringResource(R.string.auth_email),
                        placeholder = stringResource(R.string.auth_placeholder_email),
                        value = state.email,
                        keyboardType = KeyboardType.Email,
                    ) { viewModel.updateEmail(it) }
                    AuthInputField(
                        label = stringResource(R.string.auth_password),
                        placeholder = stringResource(R.string.auth_placeholder_password),
                        value = state.password,
                        isPassword = true,
                    ) { viewModel.updatePassword(it) }
                    if (state.password.isNotEmpty()) {
                        PasswordRequirementsChecklist(password = state.password)
                    }
                    AuthInputField(
                        label = stringResource(R.string.auth_confirm_password),
                        placeholder = stringResource(R.string.auth_placeholder_confirm_password),
                        value = state.confirmPassword,
                        isPassword = true,
                    ) { viewModel.updateConfirmPassword(it) }

                    // Optional profile picture upload during Sign-Up
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.bgPrimary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .clickable(enabled = !state.isLoading) {
                                isAvatarStudioOpen = true
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddAPhoto,
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (state.profileImageBytes != null) {
                                stringResource(R.string.auth_avatar_selected)
                            } else {
                                stringResource(R.string.auth_avatar_optional)
                            },
                            color = if (state.profileImageBytes != null) colors.textPrimary else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.profileImageBytes != null) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { viewModel.updateProfileImage(null, null) },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable(enabled = !state.isLoading) {
                                viewModel.signUp { user, token ->
                                    appState.applyAuthenticatedUser(user, token)
                                    if (state.email.isNotBlank()) {
                                        appState.currentUserEmail = state.email.trim()
                                    }
                                    appState.navigate("/")
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.isLoading) {
                                stringResource(R.string.auth_creating_account)
                            } else {
                                stringResource(R.string.nav_create_account)
                            },
                            color = colors.btnTintedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (viewModel.isPasskeySupported) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                                .clickable(enabled = !state.isLoading) {
                                    viewModel.signUpWithPasskey(context) { user, token ->
                                        appState.applyAuthenticatedUser(user, token)
                                        if (state.email.isNotBlank()) {
                                            appState.currentUserEmail = state.email.trim()
                                        }
                                        appState.navigate("/")
                                    }
                                }
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.auth_sign_up_with_passkey),
                                color = colors.tint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    val termsLabel = stringResource(R.string.settings_about_terms_of_use)
                    val privacyLabel = stringResource(R.string.settings_about_privacy_policy)
                    val legalNoticeTemplate = stringResource(R.string.auth_signup_legal_notice, termsLabel, privacyLabel)
                    val linkStyles = TextLinkStyles(
                        style = SpanStyle(
                            color = colors.tint,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline,
                        )
                    )
                    val legalAnnotated = buildAnnotatedString {
                        val termsIdx = legalNoticeTemplate.indexOf(termsLabel)
                        val privacyIdx = legalNoticeTemplate.indexOf(privacyLabel)
                        if (termsIdx >= 0 && privacyIdx >= 0) {
                            val firstIsTerms = termsIdx <= privacyIdx
                            val firstIdx = if (firstIsTerms) termsIdx else privacyIdx
                            val firstText = if (firstIsTerms) termsLabel else privacyLabel
                            val firstRoute = if (firstIsTerms) "/legal/terms-of-use" else "/legal/privacy-policy"
                            val secondIdx = if (firstIsTerms) privacyIdx else termsIdx
                            val secondText = if (firstIsTerms) privacyLabel else termsLabel
                            val secondRoute = if (firstIsTerms) "/legal/privacy-policy" else "/legal/terms-of-use"

                            append(legalNoticeTemplate.substring(0, firstIdx))
                            withLink(LinkAnnotation.Clickable(tag = firstRoute, styles = linkStyles) { appState.navigate(firstRoute) }) {
                                append(firstText)
                            }
                            append(legalNoticeTemplate.substring(firstIdx + firstText.length, secondIdx))
                            withLink(LinkAnnotation.Clickable(tag = secondRoute, styles = linkStyles) { appState.navigate(secondRoute) }) {
                                append(secondText)
                            }
                            append(legalNoticeTemplate.substring(secondIdx + secondText.length))
                        } else {
                            append(legalNoticeTemplate)
                        }
                    }
                    Text(
                        text = legalAnnotated,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                    )

                    Text(
                        text = stringResource(R.string.auth_switch_to_sign_in),
                        color = colors.tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clickable { appState.navigate("/sign-in") },
                    )
                }

                state.mode == "forgot-password" -> {
                    Text(
                        text = stringResource(R.string.auth_forgot_password),
                        color = colors.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.auth_forgot_subtitle),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    AuthInputField(
                        label = stringResource(R.string.auth_email),
                        placeholder = stringResource(R.string.auth_placeholder_email),
                        value = state.email,
                        keyboardType = KeyboardType.Email,
                    ) { viewModel.updateEmail(it) }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable(enabled = !state.isLoading) { viewModel.resetPassword() }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.isLoading) {
                                stringResource(R.string.auth_sending)
                            } else {
                                stringResource(R.string.auth_send_reset_link)
                            },
                            color = colors.btnTintedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    Row(
                        modifier = Modifier.clickable { appState.navigate("/sign-in") },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.auth_back_to_sign_in),
                            color = colors.tint,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                else -> {
                    Text(
                        text = stringResource(R.string.auth_sign_in_title),
                        color = colors.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.auth_sign_in_cta),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                    AuthInputField(
                        label = stringResource(R.string.auth_email),
                        placeholder = stringResource(R.string.auth_placeholder_email),
                        value = state.email,
                        keyboardType = KeyboardType.Email,
                    ) { viewModel.updateEmail(it) }
                    AuthInputField(
                        label = stringResource(R.string.auth_password),
                        placeholder = stringResource(R.string.auth_placeholder_password),
                        value = state.password,
                        isPassword = true,
                    ) { viewModel.updatePassword(it) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.auth_forgot_password),
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { appState.navigate("/forgot-password") },
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable(enabled = !state.isLoading) {
                                viewModel.signIn { user, token ->
                                    appState.applyAuthenticatedUser(user, token)
                                    if (state.email.isNotBlank()) {
                                        appState.currentUserEmail = state.email.trim()
                                    }
                                    appState.navigate("/")
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.isLoading) {
                                stringResource(R.string.auth_signing_in)
                            } else {
                                stringResource(R.string.nav_sign_in)
                            },
                            color = colors.btnTintedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    if (viewModel.isPasskeySupported) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                                .clickable(enabled = !state.isLoading) {
                                    viewModel.signInWithPasskey(context) { user, token ->
                                        appState.applyAuthenticatedUser(user, token)
                                        appState.navigate("/")
                                    }
                                }
                                .padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.auth_sign_in_with_passkey),
                                color = colors.tint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.auth_switch_to_sign_up),
                        color = colors.tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.clickable { appState.navigate("/sign-up") },
                    )
                }
            }

            Text(
                text = stringResource(R.string.auth_privacy_notice),
                color = colors.textSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable { appState.navigate("/legal/privacy-policy") },
            )
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { title, url ->
                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                    appState.presentAlert(
                        resources.getString(R.string.external_link_open_failed_title, title),
                        resources.getString(R.string.external_link_open_failed_message, url),
                    )
                }
            },
        )
        Spacer(modifier = Modifier.height(80.dp))
    }

    if (isAvatarStudioOpen) {
        ProfileImageStudioSheet(
            target = StudioImageTarget.AVATAR,
            kurozoraKit = viewModel.kit,
            allowAnimatedGif = false,
            initialDisplayName = state.username.ifBlank { state.email.substringBefore('@') },
            onDismiss = { isAvatarStudioOpen = false },
            onPickPhotoUri = { uri ->
                isAvatarStudioOpen = false
                cropperSourceUri = uri
            },
            onApplyRenderedBytes = { bytes ->
                isAvatarStudioOpen = false
                viewModel.updateProfileImage(bytes, "avatar.jpg")
            },
        )
    }

    cropperSourceUri?.let { uri ->
        ImageCropperDialog(
            sourceUri = uri,
            preset = CropAspectPreset.AVATAR,
            allowAnimatedGif = false,
            onDismiss = { cropperSourceUri = null },
            onCropped = { bytes ->
                cropperSourceUri = null
                viewModel.updateProfileImage(bytes, "avatar.jpg")
            },
        )
    }
}

@Composable
fun AuthInputField(
    label: String,
    placeholder: String,
    value: String,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    onValueChange: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var passwordVisible by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, color = colors.textSecondary, fontSize = 13.sp)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(colors.tint),
                    visualTransformation = if (isPassword && !passwordVisible) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (isPassword) {
                Icon(
                    imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (passwordVisible) {
                        stringResource(R.string.auth_hide_password)
                    } else {
                        stringResource(R.string.auth_show_password)
                    },
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { passwordVisible = !passwordVisible },
                )
            }
        }
    }
}
