package app.kurozora.ui.screens.auth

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.screens.profile.settings.family.CreateChildAccountScreen
import app.kurozora.ui.screens.profile.settings.family.FamilySettingsScreen
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Honest informational screen for `/sign-up/child`:
 * Never collects or silently discards child credentials inside the app; instead directs parents
 * to create and manage family/child accounts directly on Kurozora Web.
 */
@Composable
fun SignUpChildScreen(
    appState: KurozoraAppState
) {
    if (appState.isAuthenticated) {
        if (appState.isChildAccount) {
            FamilySettingsScreen(appState = appState)
        } else {
            CreateChildAccountScreen(appState = appState)
        }
        return
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = LocalKurozoraColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = stringResource(R.string.child_web_info_title),
                color = colors.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        HorizontalDivider(color = colors.borderPrimary)

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.child_web_info_title),
                color = colors.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.child_web_info_desc),
                    color = colors.textPrimary.copy(alpha = 0.9f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                )

                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.tint)
                        .clickable {
                            if (!ExternalLinkUtils.openExternalUrl(context, "https://kurozora.app/sign-up/child")) {
                                appState.presentAlert(
                                    title = resources.getString(R.string.child_continue_web_title),
                                    message = resources.getString(R.string.child_continue_web_message, "https://kurozora.app/sign-up/child"),
                                )
                            }
                        }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.child_continue_web),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    Icons.Default.Notifications to Color(0xFFDC2626),
                    Icons.Default.Lock to Color(0xFFEF4444),
                    Icons.Default.Palette to Color(0xFFF59E0B),
                    Icons.Default.ChatBubble to Color(0xFF4ADE80),
                    Icons.Default.PanTool to Color(0xFF3B82F6),
                    Icons.AutoMirrored.Filled.LibraryBooks to Color(0xFF9333EA)
                ).forEach { (icon, bgColor) ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(KurozoraDimens.ShapeSquircle26)
                            .background(bgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }

            Text(
                text = stringResource(R.string.child_privacy_1),
                color = colors.textPrimary.copy(alpha = 0.9f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.child_privacy_2),
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                textAlign = TextAlign.Center
            )

            Text(
                text = stringResource(R.string.child_privacy_link),
                color = colors.tint,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable { appState.navigate("/legal/privacy-policy") }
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
            }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}
