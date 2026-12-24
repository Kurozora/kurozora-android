package app.kurozora.ui.screens.moderation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.R
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Dedicated `/account/timeout` screen reached from `UserTimedOut` / `UserTimeoutExpired`
 * notifications, deep links, or Account Settings.
 */
@Composable
fun AccountTimeoutScreen(
    appState: KurozoraAppState,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(appState.isAuthenticated, appState.currentUserId) {
        if (appState.isAuthenticated) {
            isRefreshing = true
            appState.refreshCurrentUserTimeout()
            isRefreshing = false
        }
    }

    val activeTimeout = appState.activeTimeout

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        ContributionTopBar(
            title = stringResource(R.string.timeout_screen_title),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isRefreshing && activeTimeout == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colors.tint)
                }
            } else if (activeTimeout != null) {
                TimeoutBanner(
                    timeout = activeTimeout,
                    subtitle = activeTimeout.attributes.reasonLabel.ifBlank {
                        stringResource(activeTimeout.attributes.reasonKey.localizedLabelRes())
                    },
                    onClick = {
                        appState.activeTimeoutDetailsTarget = TimeoutDetailsTarget.Self(activeTimeout)
                    },
                    onExpired = {
                        appState.triggerTimeoutRefreshAsync()
                    },
                )

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    shape = KurozoraDimens.ShapeLg,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.tint,
                        contentColor = colors.btnTintedText,
                    ),
                    onClick = {
                        appState.activeTimeoutDetailsTarget = TimeoutDetailsTarget.Self(activeTimeout)
                    },
                ) {
                    Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.timeout_screen_open_details),
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF10B981).copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.timeout_screen_clear_title),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.timeout_screen_clear_message),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            val guidelinesUrl = ExternalLinkUtils.sanitizeExternalWebUrl(
                activeTimeout?.attributes?.communityGuidelinesURL ?: DEFAULT_COMMUNITY_GUIDELINES_URL
            ) ?: DEFAULT_COMMUNITY_GUIDELINES_URL

            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                shape = KurozoraDimens.ShapeLg,
                onClick = {
                    AndroidAppIconManager.suppressNextBackgroundApply()
                    ExternalLinkUtils.openExternalUrl(context, guidelinesUrl)
                },
            ) {
                Text(
                    text = stringResource(R.string.timeout_details_community_guidelines),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.size(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
