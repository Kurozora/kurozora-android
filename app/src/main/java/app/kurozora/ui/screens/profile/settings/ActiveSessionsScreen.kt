package app.kurozora.ui.screens.profile.settings

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.localizedDeviceSummaryText
import app.kurozora.core.util.localizedLocationSummaryText
import app.kurozora.core.util.localizedPlatformName
import app.kurozora.core.util.platformName
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.InfiniteListScrollHandler
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.ShimmerCard
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.user.session.Session

/**
 * `ActiveSessionsScreen` (`/profile/settings/sessions` & `/settings/sessions`) rendering
 * real SDK `Session` models with cursor pagination, real device/OS/location/IP metadata,
 * single-session revocation, and Sign Out All Other Sessions with confirmation dialog.
 */
@Composable
fun ActiveSessionsScreen(
    appState: KurozoraAppState,
    viewModel: ActiveSessionsViewModel = kurozoraViewModel()
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()
    val listState = rememberLazyListState()
    val paged = state.paged
    val currentSession = paged.items.firstOrNull()
    val otherSessions = paged.items.drop(1)

    LaunchedEffect(appState.isAuthenticated) {
        if (appState.isAuthenticated) {
            viewModel.fetchSessions()
        }
    }

    InfiniteListScrollHandler(
        listState = listState,
        hasMore = paged.hasMore,
        isLoadingMore = paged.isLoadingMore,
        isInitialLoading = paged.isLoading,
        onLoadMore = { viewModel.loadMore() }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "sessions_banner") {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Color(0xFFFAF6EE))
            ) {
                val minorStep = 16.dp.toPx()
                val minorColor = Color(0xFFEBE6DA)
                val majorColor = Color(0xFFC5C0B3)

                var x = 0f
                var col = 0
                while (x <= size.width) {
                    val isMajor = col % 5 == 0
                    drawLine(
                        color = if (isMajor) majorColor else minorColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = if (isMajor) 1.5f else 1f
                    )
                    x += minorStep
                    col++
                }
                var y = 0f
                var row = 0
                while (y <= size.height) {
                    val isMajor = row % 5 == 0
                    drawLine(
                        color = if (isMajor) majorColor else minorColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (isMajor) 1.5f else 1f
                    )
                    y += minorStep
                    row++
                }
            }
        }

        item(key = "sessions_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_active_sessions),
                        color = colors.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (appState.isAuthenticated && otherSessions.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.isSelectMode && state.selectedIds.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.sessions_sign_out_selected, state.selectedIds.size),
                                    color = colors.dangerRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable { viewModel.signOutSelected() }
                                )
                            }
                            Text(
                                text = if (state.isSelectMode) stringResource(R.string.action_done) else stringResource(R.string.action_select),
                                color = colors.tint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { viewModel.toggleSelectMode() }
                            )
                            Text(
                                text = stringResource(R.string.sessions_sign_out_others),
                                color = colors.dangerRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { viewModel.requestSignOutAllOthers() }
                            )
                        }
                    }
                }

                state.statusMessage?.let { msg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.successGreen.copy(alpha = 0.14f))
                            .border(1.dp, colors.successGreen.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, color = colors.successGreen, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_dismiss), tint = colors.successGreen, modifier = Modifier.size(16.dp).clickable { viewModel.clearBanners() })
                    }
                }

                state.actionError?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(err, color = colors.dangerRed, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_dismiss), tint = colors.dangerRed, modifier = Modifier.size(16.dp).clickable { viewModel.clearBanners() })
                    }
                }
            }
        }

        when {
            !appState.isAuthenticated -> {
                item(key = "sessions_guest") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = colors.tint, modifier = Modifier.size(32.dp))
                        Text(stringResource(R.string.sessions_guest_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = stringResource(R.string.sessions_guest_desc),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { appState.navigate("/sign-in") }
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text(stringResource(R.string.nav_sign_in).uppercase(), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            paged.isLoading && paged.items.isEmpty() -> {
                item(key = "sessions_loading") {
                    Box(modifier = Modifier.padding(horizontal = 20.dp)) { ShimmerCard() }
                }
            }
            paged.error != null && paged.items.isEmpty() -> {
                item(key = "sessions_error") {
                    ErrorState(
                        message = paged.error.orEmpty(),
                        onRetry = { viewModel.fetchSessions() }
                    )
                }
            }
            paged.items.isEmpty() -> {
                item(key = "sessions_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(stringResource(R.string.sessions_empty), color = colors.textSecondary, fontSize = 14.sp)
                    }
                }
            }
            else -> {
                currentSession?.let { sess ->
                    item(key = "current_session_${sess.id}") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(stringResource(R.string.sessions_current), color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            SessionRowCard(
                                session = sess,
                                isCurrentDevice = true,
                                isSelectMode = false,
                                isSelected = false,
                                onToggleSelect = {},
                                onSignOutClick = null,
                            )
                        }
                    }
                }

                if (otherSessions.isNotEmpty()) {
                    item(key = "other_sessions_title") {
                        Text(
                            text = stringResource(R.string.sessions_other_count, otherSessions.size),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
                        )
                    }

                    itemsIndexed(
                        items = otherSessions,
                        key = { idx, sess -> "session_${sess.id}_$idx" }
                    ) { idx, sess ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .background(colors.bgSecondary)
                        ) {
                            SessionRowCard(
                                session = sess,
                                isCurrentDevice = false,
                                isSelectMode = state.isSelectMode,
                                isSelected = sess.id in state.selectedIds,
                                onToggleSelect = { viewModel.toggleSelection(sess.id) },
                                onSignOutClick = if (!state.isSelectMode) {
                                    { viewModel.requestDeleteSession(sess) }
                                } else null,
                                embedded = true,
                            )
                            if (idx < otherSessions.lastIndex) {
                                HorizontalDivider(color = colors.borderPrimary)
                            }
                        }
                    }
                }

                item(key = "sessions_pagination_footer") {
                    PaginationFooter(
                        isLoadingMore = paged.isLoadingMore,
                        loadMoreError = paged.loadMoreError,
                        hasMore = paged.hasMore,
                        onRetry = { viewModel.loadMore() },
                        showEndReached = paged.items.size > 1
                    )
                }
            }
        }

        item(key = "sessions_footer") {
            Spacer(modifier = Modifier.height(16.dp))
            KurozoraGlobalFooter(
                onNavigate = { appState.navigate(it) },
                onExternalLink = { t, u -> appState.presentAlert(t, "External destination: $u") }
            )
            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    // Single Session Sign-Out Confirmation Dialog
    state.confirmDeleteSession?.let { target ->
        Dialog(onDismissRequest = { viewModel.dismissDeleteSession() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.sessions_sign_out_one_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = stringResource(R.string.sessions_sign_out_one_msg, target.localizedDeviceSummaryText(), target.localizedLocationSummaryText()),
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .clickable { viewModel.dismissDeleteSession() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel).uppercase(), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed)
                            .clickable { viewModel.confirmDeleteSession() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.nav_sign_out).uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Sign Out All Other Sessions Dialog
    if (state.isSignOutAllConfirmOpen) {
        var password by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }

        Dialog(onDismissRequest = { viewModel.dismissSignOutAllOthers() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .background(colors.bgPrimary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.sessions_sign_out_all_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = stringResource(R.string.sessions_sign_out_all_msg, otherSessions.size),
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.sessions_password_optional), fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) stringResource(R.string.cd_hide_password) else stringResource(R.string.cd_show_password),
                                tint = colors.textSecondary,
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.tint,
                        unfocusedBorderColor = colors.borderPrimary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                            .clickable { viewModel.dismissSignOutAllOthers() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.action_cancel).uppercase(), color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.dangerRed)
                            .clickable { viewModel.signOutAllOthers(password.trim().ifBlank { null }) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(stringResource(R.string.sessions_sign_out_all_btn), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionRowCard(
    session: Session,
    isCurrentDevice: Boolean,
    isSelectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onSignOutClick: (() -> Unit)?,
    embedded: Boolean = false
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val rawPlatform = session.platformName
    val displayPlatform = session.localizedPlatformName()
    val icon = when {
        rawPlatform.contains("Android", ignoreCase = true) -> Icons.Default.PhoneAndroid
        rawPlatform.contains("iOS", ignoreCase = true) || rawPlatform.contains("iPad", ignoreCase = true) -> Icons.Default.PhoneIphone
        else -> Icons.Default.Computer
    }
    val ipText = session.attributes.ipAddress.takeIf { it.isNotBlank() }
    val validatedDate = formatDisplayDate(session.attributes.lastValidatedAt, locale)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (embedded) Modifier
                else Modifier
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
            )
            .clickable(enabled = isSelectMode) { onToggleSelect() }
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectMode) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(KurozoraDimens.ShapeMd)
                    .background(if (isSelected) colors.tint else Color.White)
                    .border(1.dp, if (isSelected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = colors.btnTintedText, modifier = Modifier.size(13.dp))
                }
            }
        }

        Icon(icon, contentDescription = displayPlatform, tint = colors.tint, modifier = Modifier.size(26.dp))

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = session.localizedDeviceSummaryText(),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isCurrentDevice) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.successGreen.copy(alpha = 0.16f))
                            .border(1.dp, colors.successGreen.copy(alpha = 0.5f), KurozoraDimens.ShapeMd)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(stringResource(R.string.sessions_this_device), color = colors.successGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            val metaParts = listOfNotNull(
                session.localizedLocationSummaryText(),
                ipText,
                if (!isCurrentDevice) validatedDate?.let { stringResource(R.string.sessions_last_active, it) } else validatedDate?.let { stringResource(R.string.sessions_validated, it) }
            )
            Text(
                text = metaParts.joinToString(" · "),
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        }

        if (onSignOutClick != null && !isCurrentDevice) {
            IconButton(onClick = onSignOutClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = stringResource(R.string.sessions_sign_out_cd),
                    tint = colors.dangerRed,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
