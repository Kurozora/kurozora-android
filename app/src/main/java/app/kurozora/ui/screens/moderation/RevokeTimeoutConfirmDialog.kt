package app.kurozora.ui.screens.moderation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.Result

@Composable
fun RevokeTimeoutConfirmDialog(
    targetUsername: String,
    targetUserId: String,
    kurozoraKit: KurozoraKit,
    onDismiss: () -> Unit,
    onRevoked: () -> Unit,
    onError: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    var isSubmitting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = colors.bgSecondary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = stringResource(R.string.timeout_revoke_confirm_title, targetUsername),
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.timeout_revoke_confirm_message),
                color = colors.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss,
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = colors.textSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = {
                    isSubmitting = true
                    scope.launch {
                        val result = kurozoraKit.user().revokeUserTimeout(targetUserId)
                        isSubmitting = false
                        when (result) {
                            is Result.Success -> onRevoked()
                            is Result.Error -> onError(ErrorMessageProvider.getDetailedMessage(result.error))
                        }
                    }
                },
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.dangerRed,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.timeout_revoke_action),
                        color = colors.dangerRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
    )
}
