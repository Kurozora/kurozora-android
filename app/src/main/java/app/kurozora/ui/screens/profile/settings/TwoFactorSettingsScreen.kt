package app.kurozora.ui.screens.profile.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.auth.AndroidPasskeyCredentialClient
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.settings.SettingsManager
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.security.IdentityConfirmationDialog
import app.kurozora.ui.components.security.QrCodeImage
import app.kurozora.ui.components.security.SecureScreenEffect
import app.kurozora.ui.components.security.copySensitiveText
import app.kurozora.ui.screens.auth.TwoFactorFormatter
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

private enum class TwoFactorIdentityAction {
    ENABLE,
    VIEW_RECOVERY_CODES,
    REGENERATE_RECOVERY_CODES,
    DISABLE,
}

/**
 * Native Two-Factor Authentication management screen (`/settings/account/two-factor`):
 * - `Off`: Enrollment trigger + Staff 2FA requirement callout if applicable.
 * - `SettingUp`: `FLAG_SECURE`, ZXing QR code, `otpauth://` authenticator intent, sensitive-clipboard
 *   setup key copy, and 6-digit TOTP confirmation.
 * - `Enabled`: Recovery codes grid (`FLAG_SECURE` when visible), sensitive copy, SAF `.txt` save,
 *   regenerate recovery codes, and disable 2FA.
 */
@Composable
fun TwoFactorSettingsScreen(
    appState: KurozoraAppState,
    viewModel: TwoFactorSettingsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()

    var pendingAction by remember { mutableStateOf<TwoFactorIdentityAction?>(null) }
    var pendingSaveCodesText by remember { mutableStateOf<String?>(null) }

    val passkeyClient = remember {
        GlobalContext.getOrNull()?.getOrNull<PasskeyCredentialClient>() ?: AndroidPasskeyCredentialClient()
    }
    val settingsManager = remember {
        GlobalContext.getOrNull()?.getOrNull<SettingsManager>()
    }

    LaunchedEffect(appState.currentUserId) {
        viewModel.syncFromUser(
            user = appState.currentUser,
            refreshFromServer = true,
            onSyncedUser = { appState.syncUpdatedUserProfile(it) },
        )
    }

    // Apply FLAG_SECURE whenever TOTP setup secrets or recovery codes are visible on screen
    val isDisplayingSecrets = state.phase is TwoFactorPhase.SettingUp ||
        (state.phase as? TwoFactorPhase.Enabled)?.recoveryCodes?.isNotEmpty() == true
    SecureScreenEffect(enabled = isDisplayingSecrets)

    val saveCodesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        val payload = pendingSaveCodesText
        pendingSaveCodesText = null
        if (uri == null || payload.isNullOrBlank()) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                }.getOrDefault(false)
            }
            viewModel.setStatusMessage(
                if (saved) resources.getString(R.string.two_factor_recovery_saved)
                else resources.getString(R.string.two_factor_recovery_save_failed)
            )
        }
    }

    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)
    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.bgSecondary,
        unfocusedContainerColor = colors.bgSecondary,
        cursorColor = colors.tint,
        focusedBorderColor = colors.tint,
        unfocusedBorderColor = colors.borderPrimary,
        focusedLabelColor = colors.tint,
        unfocusedLabelColor = colors.textSecondary,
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
                IconButton(onClick = { appState.navigateBack() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_two_factor),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )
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
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!state.statusMessage.isNullOrBlank()) {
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
                            text = state.statusMessage.orEmpty(),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                        )
                    }
                }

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
                        )
                    }
                }

                when (val phase = state.phase) {
                    TwoFactorPhase.Off -> {
                        if (appState.isStaffAccount && !appState.isPasskeyEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeLg)
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.15f))
                                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), KurozoraDimens.ShapeLg)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = Color(0xFFF59E0B),
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.two_factor_staff_required_banner),
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(colors.tint.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Security,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.two_factor_off_title),
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.two_factor_off_desc),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.tint)
                                    .clickable(enabled = !state.isMutating) {
                                        viewModel.clearIdentityError()
                                        pendingAction = TwoFactorIdentityAction.ENABLE
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.two_factor_enable_btn),
                                    color = colors.btnTintedText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    is TwoFactorPhase.SettingUp -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.two_factor_setup_title),
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.two_factor_setup_step1),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )

                            QrCodeImage(
                                content = phase.setupURL,
                                contentDescription = stringResource(R.string.two_factor_setup_qr_cd),
                                size = 196.dp,
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeMd)
                                    .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                                    .clickable {
                                        val launched = runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(phase.setupURL))
                                            )
                                            true
                                        }.getOrDefault(false)
                                        if (!launched) {
                                            viewModel.setStatusMessage(
                                                resources.getString(R.string.two_factor_no_authenticator_app)
                                            )
                                        }
                                    }
                                    .padding(vertical = 11.dp, horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    text = stringResource(R.string.two_factor_open_authenticator),
                                    color = colors.tint,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }

                            // Copyable setup key
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.bgPrimary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                    .clickable {
                                        if (copySensitiveText(context, "Kurozora 2FA Setup Key", phase.setupKey)) {
                                            viewModel.setStatusMessage(
                                                resources.getString(R.string.two_factor_setup_key_copied)
                                            )
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.two_factor_manual_key_label),
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                    )
                                    Text(
                                        text = phase.setupKey,
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = stringResource(R.string.action_copy),
                                    tint = colors.tint,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            HorizontalDivider(color = colors.borderPrimary)

                            Text(
                                text = stringResource(R.string.two_factor_setup_step2),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )

                            OutlinedTextField(
                                value = phase.totpCode,
                                onValueChange = { viewModel.updateSetupTotpCode(it) },
                                label = { Text(stringResource(R.string.two_factor_code_label)) },
                                placeholder = { Text("123456") },
                                singleLine = true,
                                enabled = !state.isMutating,
                                shape = RoundedCornerShape(12.dp),
                                colors = textFieldColors,
                                textStyle = TextStyle(
                                    fontSize = 18.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = colors.textPrimary,
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            val canConfirm = TwoFactorFormatter.isValidTotp(phase.totpCode) && !state.isMutating
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(KurozoraDimens.ShapeMd)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                        .clickable(enabled = !state.isMutating) { viewModel.cancelSetup() }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_cancel),
                                        color = colors.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .clip(KurozoraDimens.ShapeMd)
                                        .background(if (canConfirm) colors.tint else colors.tint.copy(alpha = 0.4f))
                                        .clickable(enabled = canConfirm) {
                                            viewModel.confirmSetup(
                                                onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                                            )
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (state.isMutating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.btnTintedText,
                                        )
                                    } else {
                                        Text(
                                            text = stringResource(R.string.two_factor_confirm_enable_btn),
                                            color = colors.btnTintedText,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is TwoFactorPhase.Enabled -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.successGreen.copy(alpha = 0.12f))
                                .border(1.dp, colors.successGreen.copy(alpha = 0.45f), KurozoraDimens.ShapeXl)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = colors.successGreen,
                                modifier = Modifier.size(28.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.two_factor_enabled_title),
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.two_factor_enabled_desc),
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }

                        // Recovery Codes Section
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.two_factor_recovery_codes_title),
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text(
                                text = stringResource(R.string.two_factor_recovery_codes_desc),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )

                            val codes = phase.recoveryCodes
                            if (codes.isNullOrEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KurozoraDimens.ShapeMd)
                                        .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                                        .clickable(enabled = !state.isMutating) {
                                            viewModel.clearIdentityError()
                                            pendingAction = TwoFactorIdentityAction.VIEW_RECOVERY_CODES
                                        }
                                        .padding(vertical = 11.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.two_factor_view_recovery_btn),
                                        color = colors.tint,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    codes.chunked(2).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            pair.forEach { code ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(KurozoraDimens.ShapeMd)
                                                        .background(colors.bgPrimary)
                                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                                        .padding(horizontal = 8.dp, vertical = 9.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = code,
                                                        color = colors.textPrimary,
                                                        fontSize = 11.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                            if (pair.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(KurozoraDimens.ShapeMd)
                                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                            .background(colors.bgPrimary)
                                            .clickable {
                                                val allText = codes.joinToString("\n")
                                                if (copySensitiveText(context, "Kurozora Recovery Codes", allText)) {
                                                    viewModel.setStatusMessage(
                                                        resources.getString(R.string.two_factor_recovery_copied)
                                                    )
                                                }
                                            }
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = null,
                                            tint = colors.tint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(
                                            text = stringResource(R.string.two_factor_copy_all_btn),
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(KurozoraDimens.ShapeMd)
                                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                            .background(colors.bgPrimary)
                                            .clickable {
                                                pendingSaveCodesText = buildString {
                                                    appendLine("Kurozora Two-Factor Recovery Codes")
                                                    appendLine("Keep these codes in a safe place. Each code can only be used once.")
                                                    appendLine()
                                                    codes.forEach { appendLine(it) }
                                                }
                                                AndroidAppIconManager.suppressNextBackgroundApply()
                                                saveCodesLauncher.launch("kurozora-recovery-codes.txt")
                                            }
                                            .padding(vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Download,
                                            contentDescription = null,
                                            tint = colors.tint,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(
                                            text = stringResource(R.string.two_factor_save_file_btn),
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KurozoraDimens.ShapeMd)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                        .clickable(enabled = !state.isMutating) {
                                            viewModel.clearIdentityError()
                                            pendingAction = TwoFactorIdentityAction.REGENERATE_RECOVERY_CODES
                                        }
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = null,
                                        tint = colors.tint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = stringResource(R.string.two_factor_regenerate_btn),
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }

                        // Disable 2FA
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeMd)
                                .border(1.dp, colors.dangerRed.copy(alpha = 0.6f), KurozoraDimens.ShapeMd)
                                .background(colors.dangerRed.copy(alpha = 0.10f))
                                .clickable(enabled = !state.isMutating) {
                                    viewModel.clearIdentityError()
                                    pendingAction = TwoFactorIdentityAction.DISABLE
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.two_factor_disable_btn),
                                color = colors.dangerRed,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingAction?.let { action ->
        val (title, passDesc, pkDesc, confirmBtn, isDestructive) = when (action) {
            TwoFactorIdentityAction.ENABLE -> Quintuple(
                stringResource(R.string.two_factor_enable_btn),
                stringResource(R.string.two_factor_confirm_enable_password_desc),
                stringResource(R.string.two_factor_confirm_enable_passkey_desc),
                stringResource(R.string.action_continue),
                false,
            )
            TwoFactorIdentityAction.VIEW_RECOVERY_CODES -> Quintuple(
                stringResource(R.string.two_factor_view_recovery_btn),
                stringResource(R.string.two_factor_confirm_codes_password_desc),
                stringResource(R.string.two_factor_confirm_codes_passkey_desc),
                stringResource(R.string.action_confirm),
                false,
            )
            TwoFactorIdentityAction.REGENERATE_RECOVERY_CODES -> Quintuple(
                stringResource(R.string.two_factor_regenerate_btn),
                stringResource(R.string.two_factor_confirm_regen_password_desc),
                stringResource(R.string.two_factor_confirm_regen_passkey_desc),
                stringResource(R.string.two_factor_regenerate_btn),
                false,
            )
            TwoFactorIdentityAction.DISABLE -> Quintuple(
                stringResource(R.string.two_factor_disable_btn),
                stringResource(R.string.two_factor_confirm_disable_password_desc),
                stringResource(R.string.two_factor_confirm_disable_passkey_desc),
                stringResource(R.string.two_factor_disable_btn),
                true,
            )
        }
        IdentityConfirmationDialog(
            title = title,
            passwordMessage = passDesc,
            passkeyMessage = pkDesc,
            confirmButtonLabel = confirmBtn,
            isDestructive = isDestructive,
            passkeyIsEnabled = appState.isPasskeyEnabled,
            kurozoraKit = viewModel.kit,
            passkeyClient = passkeyClient,
            settingsManager = settingsManager,
            isSubmitting = state.isMutating,
            externalError = state.identityErrorMessage,
            onConfirmed = { identity ->
                when (action) {
                    TwoFactorIdentityAction.ENABLE -> viewModel.beginEnableTwoFactor(identity) {
                        pendingAction = null
                    }
                    TwoFactorIdentityAction.VIEW_RECOVERY_CODES -> viewModel.viewRecoveryCodes(identity) {
                        pendingAction = null
                    }
                    TwoFactorIdentityAction.REGENERATE_RECOVERY_CODES -> viewModel.regenerateRecoveryCodes(identity) {
                        pendingAction = null
                    }
                    TwoFactorIdentityAction.DISABLE -> viewModel.disableTwoFactor(
                        identity = identity,
                        onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                    ) {
                        pendingAction = null
                    }
                }
            },
            onDismiss = {
                viewModel.clearIdentityError()
                pendingAction = null
            },
        )
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
)
