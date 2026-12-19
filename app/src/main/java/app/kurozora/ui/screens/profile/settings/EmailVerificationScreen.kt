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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Native Email Verification screen (`/settings/account/email-verification`)
 * allowing unverified users to resend their verification email and refresh status on return.
 */
@Composable
fun EmailVerificationScreen(
    appState: KurozoraAppState,
    viewModel: EmailVerificationViewModel = kurozoraViewModel(),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(appState.currentUser, appState.currentUserEmail) {
        viewModel.syncFromUser(appState.currentUser, appState.currentUserEmail)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus(onSyncedUser = { appState.syncUpdatedUserProfile(it) })
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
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
                    text = stringResource(R.string.email_verify_title),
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
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            (if (state.isVerified) colors.successGreen else colors.tint).copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isVerified) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                        contentDescription = null,
                        tint = if (state.isVerified) colors.successGreen else colors.tint,
                        modifier = Modifier.size(36.dp),
                    )
                }

                if (state.isVerified) {
                    Text(
                        text = stringResource(R.string.email_verify_done_title),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.email_verify_done_body, isolateLtr(state.email)),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable { appState.navigateBack() }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.action_done),
                            color = colors.btnTintedText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.settings_confirm_email_title),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(
                            R.string.email_verify_body,
                            isolateLtr(state.email.ifBlank { appState.currentUserEmail }),
                        ),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center,
                    )

                    if (state.resendSent) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.successGreen.copy(alpha = 0.14f))
                                .border(1.dp, colors.successGreen.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                                .padding(12.dp),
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
                                text = stringResource(R.string.email_verify_sent),
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                            )
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = errorTextColor,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }

                    val canResend = !state.isSending && state.cooldownSeconds == 0
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (canResend) colors.tint else colors.tint.copy(alpha = 0.45f))
                            .clickable(enabled = canResend) { viewModel.resendVerificationEmail() }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isSending) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.btnTintedText,
                            )
                        } else {
                            Text(
                                text = if (state.cooldownSeconds > 0) {
                                    stringResource(R.string.email_verify_resend_cooldown, state.cooldownSeconds)
                                } else {
                                    stringResource(R.string.email_verify_resend_btn)
                                },
                                color = colors.btnTintedText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .background(colors.bgSecondary)
                            .clickable(enabled = !state.isRefreshing) {
                                viewModel.refreshStatus(onSyncedUser = { appState.syncUpdatedUserProfile(it) })
                            }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = colors.tint,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.email_verify_refresh_btn),
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.email_verify_change_email_link),
                        color = colors.tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .clickable { appState.navigate("/settings/account/personal-info") }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
