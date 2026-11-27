package app.kurozora.ui.screens.profile.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraAppIconSquircle
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * `AppIconPickerContent`, `AppIconsScreen`, and `StickersScreen` (`/app-icons` & `/stickers`)
 * matching `kurozora-android` `ui/screens/profile/settings/AppIconPickerContent.kt`
 * and `https://kurozora.app/app-icons` & `/stickers`.
 */
@Composable
fun AppIconsScreen(
    appState: KurozoraAppState,
    viewModel: SettingsViewModel = kurozoraViewModel()
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val state by viewModel.state.collectAsState()
    var confirmationMessage by remember { mutableStateOf<String?>(null) }
    var showApplyNowDialog by remember { mutableStateOf(false) }
    val hasPendingLauncherChange = appState.pendingLauncherIconId != null
    val bannerMessage = when {
        hasPendingLauncherChange -> stringResource(R.string.app_icons_deferred_notice)
        else -> confirmationMessage
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.app_icons_title),
                color = colors.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.app_icons_subtitle, state.appIconsByCategory.values.sumOf { it.size }),
                color = colors.textSecondary,
                fontSize = 13.sp
            )
        }

        AnimatedVisibility(visible = bannerMessage != null) {
            bannerMessage?.let { message ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.tint.copy(alpha = 0.14f))
                        .border(1.dp, colors.tint.copy(alpha = 0.4f), KurozoraDimens.ShapeLg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = message,
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (!hasPendingLauncherChange) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_dismiss),
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { confirmationMessage = null }
                            )
                        }
                    }
                    if (hasPendingLauncherChange) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(colors.tint)
                                    .clickable { showApplyNowDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.app_icons_apply_now),
                                    color = colors.btnTintedText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }

        state.appIconsByCategory.forEach { (category, icons) ->
            SectionHeaderRow(
                title = "$category (${icons.size})",
                seeAllText = null,
                onSeeAllClick = null
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                icons.chunked(3).forEach { rowIcons ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowIcons.forEach { icon ->
                            val isSelected = appState.selectedAppIcon.id.equals(icon.id, ignoreCase = true)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(if (isSelected) colors.tint.copy(alpha = 0.10f) else colors.bgSecondary)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) colors.tint else colors.borderPrimary,
                                        shape = KurozoraDimens.ShapeXl
                                    )
                                    .clickable {
                                        haptics.confirm()
                                        appState.selectAppIcon(
                                            icon = icon,
                                            showPremiumPrompt = false,
                                            context = context
                                        )
                                        confirmationMessage = resources.getString(R.string.app_icons_updated, icon.name)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    KurozoraAppIconSquircle(icon = icon, size = 60.dp)
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(colors.tint)
                                                .border(1.5.dp, colors.bgSecondary, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = stringResource(R.string.cd_selected),
                                                tint = colors.btnTintedText,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = icon.name,
                                    color = if (isSelected) colors.tint else colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                        repeat(3 - rowIcons.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { t, u ->
                if (!ExternalLinkUtils.openExternalUrl(context, u)) {
                    appState.presentAlert(t, u)
                }
            }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }

    if (showApplyNowDialog) {
        AlertDialog(
            onDismissRequest = { showApplyNowDialog = false },
            containerColor = colors.bgPrimary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = stringResource(R.string.app_icons_apply_now_title),
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.app_icons_apply_now_warning),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showApplyNowDialog = false
                        appState.applyPendingLauncherIconNow(context)
                        confirmationMessage = resources.getString(R.string.app_icons_updated, appState.selectedAppIcon.name)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.app_icons_apply_now),
                        color = colors.tint,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showApplyNowDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textSecondary,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickersScreen(
    appState: KurozoraAppState,
    viewModel: SettingsViewModel = kurozoraViewModel()
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.settings_stickers), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.stickers_subtitle), color = colors.textSecondary, fontSize = 13.sp)

            Text(stringResource(R.string.stickers_add_heading), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "Apple Messages" to "https://kurozora.app/stickers",
                    "Signal" to "https://kurozora.app/stickers",
                    "Telegram" to "https://kurozora.app/stickers",
                    "WhatsApp" to "https://kurozora.app/stickers",
                ).forEach { (app, url) ->
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.tint)
                            .clickable {
                                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                                    appState.presentAlert(app, url)
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(stringResource(R.string.stickers_add_to_app, app.uppercase()), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Text(stringResource(R.string.stickers_preview_count, state.stickers.size), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.stickers.forEach { st ->
                    Column(
                        modifier = Modifier
                            .width(148.dp)
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(KurozoraDimens.ShapeXl)
                                .background(st.accentColor.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(st.emojiTags.take(2), fontSize = 34.sp)
                        }
                        Text(st.title, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(st.emojiTags, color = colors.textSecondary, fontSize = 14.sp)
                    }
                }
            }
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { t, u ->
                if (!ExternalLinkUtils.openExternalUrl(context, u)) {
                    appState.presentAlert(t, u)
                }
            }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}
