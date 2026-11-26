package app.kurozora.ui.screens.auth

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * `SignUpChildScreen` (`/sign-up/child`) faithfully matching `sign-up-child__desktop-1440x900__initial.png`:
 * - Full-width `Kurozora Account` header bar (`bgSecondary`)
 * - Centered open form directly on `bgPrimary` (no card box), compact centered `JOIN 🤗` button
 * - 6 vivid solid squircle feature icons (Red, Coral, Orange, Green, Blue, Purple)
 * - Exact privacy copy + underlined orange `See how your data is managed...`.
 */
@Composable
fun SignUpChildScreen(
    appState: KurozoraAppState
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Full-width Kurozora Account top bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSecondary)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Kurozora Account",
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.child_invite_family), color = colors.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                text = stringResource(R.string.child_invite_subtitle),
                color = colors.textPrimary.copy(alpha = 0.85f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            AuthInputField(stringResource(R.string.auth_username), stringResource(R.string.auth_username), username) { username = it }
            AuthInputField(stringResource(R.string.auth_email), stringResource(R.string.auth_email), email, keyboardType = KeyboardType.Email) { email = it }
            AuthInputField(stringResource(R.string.auth_password), stringResource(R.string.auth_password), password, isPassword = true) { password = it }
            AuthInputField(stringResource(R.string.auth_confirm_password), stringResource(R.string.auth_confirm_password), confirmPassword, isPassword = true) { confirmPassword = it }

            Spacer(modifier = Modifier.height(6.dp))

            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.tint)
                    .clickable {
                        if (username.isBlank() || email.isBlank() || password.isBlank()) {
                            appState.presentAlert(
                                title = "Missing Information",
                                message = "Please fill in username, email, and password before continuing."
                            )
                        } else if (password != confirmPassword) {
                            appState.presentAlert(
                                title = "Passwords Do Not Match",
                                message = "Please make sure both password fields match."
                            )
                        } else if (!ExternalLinkUtils.openExternalUrl(context, "https://kurozora.app/sign-up/child")) {
                            appState.presentAlert(
                                title = "Continue on Web",
                                message = "Complete family child account registration at https://kurozora.app/sign-up/child."
                            )
                        }
                    }
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.child_continue_web), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 6 Vivid Solid Squircle Feature Icons (matching sign-up-child__desktop-1440x900__initial.png)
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

            Spacer(modifier = Modifier.height(8.dp))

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
            onExternalLink = { t, u -> appState.presentAlert(t, "External destination: $u") }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}
