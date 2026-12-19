package app.kurozora.ui.components.security

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.auth.IdentityConfirmationMethod
import app.kurozora.core.auth.PasskeyClientResult
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.Result

/**
 * Reusable identity confirmation modal supporting Passkey and Password verification
 * (remembering the user's last confirmed method per account in [SettingsManager]).
 */
@Composable
fun IdentityConfirmationDialog(
    title: String,
    passwordMessage: String,
    passkeyMessage: String,
    confirmButtonLabel: String,
    passkeyIsEnabled: Boolean,
    kurozoraKit: KurozoraKit,
    passkeyClient: PasskeyCredentialClient,
    settingsManager: SettingsManager? = null,
    isDestructive: Boolean = false,
    isSubmitting: Boolean = false,
    externalError: String? = null,
    extraHeaderContent: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    onConfirmed: (IdentityCredential) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    val availableMethods = remember(passkeyIsEnabled, passkeyClient.isSupported) {
        IdentityConfirmationMethod.available(
            passkeyIsEnabled = passkeyIsEnabled,
            deviceSupportsPasskeys = passkeyClient.isSupported,
        )
    }
    var activeMethod by remember(availableMethods) {
        mutableStateOf(
            IdentityConfirmationMethod.resolveInitial(
                available = availableMethods,
                lastSavedWireValue = settingsManager?.getIdentityConfirmationMethod(),
            )
        )
    }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isFetchingPasskey by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    // The method is remembered as "last used" only once the server accepts it: the caller closes
    // the dialog on success, while a rejected confirmation comes back as [externalError].
    var submittedMethod by remember { mutableStateOf<IdentityConfirmationMethod?>(null) }
    LaunchedEffect(externalError) {
        if (externalError != null) submittedMethod = null
    }
    DisposableEffect(Unit) {
        onDispose {
            submittedMethod?.let { settingsManager?.setIdentityConfirmationMethod(it.wireValue) }
        }
    }

    val busy = isSubmitting || isFetchingPasskey
    val displayedError = localError ?: externalError
    val accentBorder = if (isDestructive) colors.dangerRed.copy(alpha = 0.6f) else colors.borderPrimary
    val primaryBtnBg = if (isDestructive) colors.dangerRed else colors.tint
    val primaryBtnText = if (isDestructive) colors.btnTintedText else colors.btnTintedText

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, accentBorder, KurozoraDimens.ShapeXl)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (activeMethod == IdentityConfirmationMethod.PASSKEY) {
                        Icons.Outlined.Key
                    } else {
                        Icons.Outlined.Lock
                    },
                    contentDescription = null,
                    tint = if (isDestructive) colors.dangerRed else colors.tint,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            extraHeaderContent?.invoke()

            Text(
                text = if (activeMethod == IdentityConfirmationMethod.PASSKEY) {
                    passkeyMessage
                } else {
                    passwordMessage
                },
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )

            if (activeMethod == IdentityConfirmationMethod.PASSWORD) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (password.isEmpty()) {
                            Text(
                                text = stringResource(R.string.auth_password),
                                color = colors.textSecondary,
                                fontSize = 14.sp,
                            )
                        }
                        BasicTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localError = null
                            },
                            singleLine = true,
                            enabled = !busy,
                            textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
                            cursorBrush = SolidColor(colors.tint),
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentType = ContentType.Password },
                        )
                    }
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (!displayedError.isNullOrBlank()) {
                Text(
                    text = displayedError,
                    color = colors.dangerRed,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }

            val otherMethods = availableMethods.filter { it != activeMethod }
            if (otherMethods.isNotEmpty()) {
                val target = otherMethods.first()
                Text(
                    text = if (target == IdentityConfirmationMethod.PASSKEY) {
                        stringResource(R.string.identity_use_passkey)
                    } else {
                        stringResource(R.string.identity_use_password)
                    },
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .clickable(enabled = !busy) {
                            activeMethod = target
                            localError = null
                        }
                        .padding(vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !busy,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                val canConfirm = !busy && (
                    activeMethod == IdentityConfirmationMethod.PASSKEY || password.isNotBlank()
                )
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (canConfirm) primaryBtnBg else primaryBtnBg.copy(alpha = 0.45f))
                        .clickable(enabled = canConfirm) {
                            localError = null
                            when (activeMethod) {
                                IdentityConfirmationMethod.PASSWORD -> {
                                    submittedMethod = IdentityConfirmationMethod.PASSWORD
                                    onConfirmed(IdentityCredential.Password(password))
                                }
                                IdentityConfirmationMethod.PASSKEY -> {
                                    scope.launch {
                                        isFetchingPasskey = true
                                        when (val optsRes = kurozoraKit.user().getPasskeyConfirmationOptions()) {
                                            is Result.Error -> {
                                                isFetchingPasskey = false
                                                localError = ErrorMessageProvider.getMessage(optsRes.error)
                                            }
                                            is Result.Success -> {
                                                val optionsJson = optsRes.data.data.firstOrNull()?.rawRequestJson
                                                if (optionsJson.isNullOrBlank()) {
                                                    isFetchingPasskey = false
                                                    localError = resources.getString(R.string.passkey_unavailable_error)
                                                } else {
                                                    val clientRes = passkeyClient.getPasskey(
                                                        activityContext = context,
                                                        requestJson = optionsJson,
                                                    )
                                                    isFetchingPasskey = false
                                                    when (clientRes) {
                                                        is PasskeyClientResult.Success -> {
                                                            submittedMethod = IdentityConfirmationMethod.PASSKEY
                                                            onConfirmed(IdentityCredential.Passkey(clientRes.responseJson))
                                                        }
                                                        PasskeyClientResult.Cancelled -> {
                                                            // Stay on dialog cleanly so user can retry or switch method.
                                                        }
                                                        PasskeyClientResult.NoCredentialsAvailable -> {
                                                            localError = resources.getString(R.string.passkey_none_found_error)
                                                        }
                                                        PasskeyClientResult.Unsupported -> {
                                                            localError = resources.getString(R.string.passkey_unsupported_error)
                                                        }
                                                        is PasskeyClientResult.Error -> {
                                                            localError = clientRes.message
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            color = primaryBtnText,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Text(
                            text = confirmButtonLabel,
                            color = primaryBtnText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
