package app.kurozora.ui.screens.auth

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

internal object TotpVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val originalLength = text.text.length
        val formatted = TwoFactorFormatter.formatTotp(text.text)
        val transformedLength = formatted.length

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, originalLength)
                val mapped = if (clamped <= 3) clamped else clamped + 1
                return mapped.coerceIn(0, transformedLength)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transformedLength)
                val mapped = if (clamped <= 3) clamped else clamped - 1
                return mapped.coerceIn(0, originalLength)
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

internal object RecoveryCodeVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val originalLength = text.text.length
        val formatted = TwoFactorFormatter.formatRecoveryCode(text.text)
        val transformedLength = formatted.length
        val groupSize = TwoFactorFormatter.RECOVERY_GROUP_SIZE

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, originalLength)
                val mapped = if (clamped <= groupSize) clamped else clamped + 1
                return mapped.coerceIn(0, transformedLength)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transformedLength)
                val mapped = if (clamped <= groupSize) clamped else clamped - 1
                return mapped.coerceIn(0, originalLength)
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

@Composable
internal fun resolveTwoFactorErrorMessage(
    errorType: TwoFactorErrorType?,
    fallbackMessage: String?,
): String? = when (errorType) {
    TwoFactorErrorType.INVALID_TOTP_FORMAT -> stringResource(R.string.auth_two_factor_error_invalid_totp_format)
    TwoFactorErrorType.INVALID_RECOVERY_FORMAT -> stringResource(R.string.auth_two_factor_error_invalid_recovery_format)
    TwoFactorErrorType.INVALID_TOTP_CODE -> stringResource(R.string.auth_two_factor_error_invalid_totp)
    TwoFactorErrorType.INVALID_RECOVERY_CODE -> stringResource(R.string.auth_two_factor_error_invalid_recovery)
    TwoFactorErrorType.SESSION_EXPIRED -> stringResource(R.string.auth_two_factor_error_session_expired)
    TwoFactorErrorType.UNEXPECTED_RESPONSE -> stringResource(R.string.auth_two_factor_error_unexpected_response)
    null -> fallbackMessage
}

@Composable
fun TwoFactorChallengeSection(
    challenge: TwoFactorChallengeState,
    onInputChange: (String) -> Unit,
    onToggleMode: () -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

    val isRecovery = challenge.inputMode == TwoFactorInputMode.RECOVERY
    val maxLen = if (isRecovery) {
        TwoFactorFormatter.RECOVERY_RAW_LENGTH
    } else {
        TwoFactorFormatter.TOTP_LENGTH
    }
    val fieldLabel = if (isRecovery) {
        stringResource(R.string.auth_recovery_code)
    } else {
        stringResource(R.string.auth_otp_code)
    }
    val resolvedError = resolveTwoFactorErrorMessage(challenge.errorType, challenge.errorMessage)
    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)

    BackHandler(enabled = true) {
        onCancel()
    }

    LaunchedEffect(challenge.challengeToken, challenge.inputMode) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.auth_two_factor_title),
            color = colors.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )

        Text(
            text = if (isRecovery) {
                stringResource(R.string.auth_two_factor_recovery_desc)
            } else {
                stringResource(R.string.auth_two_factor_otp_desc)
            },
            color = colors.textSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )

        resolvedError?.let { err ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.dangerRed.copy(alpha = 0.14f))
                    .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                    .padding(10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                Text(
                    text = err,
                    color = errorTextColor,
                    fontSize = 12.sp,
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = fieldLabel,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${challenge.rawInput.length}/$maxLen",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgPrimary)
                    .border(
                        width = 1.dp,
                        color = if (resolvedError != null) {
                            colors.dangerRed.copy(alpha = 0.7f)
                        } else {
                            colors.borderPrimary
                        },
                        shape = KurozoraDimens.ShapeLg,
                    )
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (challenge.rawInput.isEmpty()) {
                        Text(
                            text = if (isRecovery) "XXXXXXXXXX-XXXXXXXXXX" else "000 000",
                            color = colors.textSecondary.copy(alpha = 0.65f),
                            fontSize = if (isRecovery) 13.sp else 17.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = if (isRecovery) 0.5.sp else 2.sp,
                        )
                    }
                    BasicTextField(
                        value = challenge.rawInput,
                        onValueChange = onInputChange,
                        enabled = !challenge.isLoading,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = colors.textPrimary,
                            fontSize = if (isRecovery) 13.sp else 17.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = if (isRecovery) 0.5.sp else 2.sp,
                        ),
                        cursorBrush = SolidColor(colors.tint),
                        visualTransformation = if (isRecovery) {
                            RecoveryCodeVisualTransformation
                        } else {
                            TotpVisualTransformation
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (isRecovery) KeyboardType.Ascii else KeyboardType.Number,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (!challenge.isLoading) {
                                    onSubmit()
                                }
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .semantics { contentDescription = fieldLabel },
                    )
                }

                IconButton(
                    onClick = {
                        if (!challenge.isLoading) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = runCatching {
                                clipboard?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                            }.getOrNull()
                            if (!clipText.isNullOrBlank()) {
                                onInputChange(clipText)
                            }
                        }
                    },
                    enabled = !challenge.isLoading,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentPaste,
                        contentDescription = stringResource(R.string.auth_two_factor_paste),
                        tint = if (challenge.isLoading) colors.textSecondary else colors.tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(KurozoraDimens.ShapeMd)
                .background(if (challenge.isLoading) colors.tint.copy(alpha = 0.75f) else colors.tint)
                .clickable(enabled = !challenge.isLoading, role = Role.Button) {
                    onSubmit()
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (challenge.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.btnTintedText,
                    )
                }
                Text(
                    text = if (challenge.isLoading) {
                        stringResource(R.string.auth_verifying)
                    } else {
                        stringResource(R.string.auth_verify_sign_in)
                    },
                    color = colors.btnTintedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(KurozoraDimens.ShapeMd)
                .clickable(enabled = !challenge.isLoading, role = Role.Button) {
                    onToggleMode()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (isRecovery) {
                    stringResource(R.string.auth_use_otp_code)
                } else {
                    stringResource(R.string.auth_use_recovery_code)
                },
                color = if (challenge.isLoading) colors.textSecondary else colors.tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }

        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(KurozoraDimens.ShapeMd)
                .clickable(enabled = true, role = Role.Button) {
                    onCancel()
                }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.auth_back_to_sign_in),
                color = colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
