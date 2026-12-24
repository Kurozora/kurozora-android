package app.kurozora.ui.screens.moderation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.auth.AndroidPasskeyCredentialClient
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.PaginationFooter
import app.kurozora.ui.components.security.IdentityConfirmationDialog
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.TimeoutDuration
import kurozorakit.data.enums.TimeoutReason

private data class PendingDisciplineConfirm(
    val isFreeze: Boolean,
    val window: ModerationRollbackWindow,
    val note: String,
    val duration: TimeoutDuration = TimeoutDuration.sevenDays,
    val reason: TimeoutReason = TimeoutReason.spam,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffUserModerationScreen(
    userId: String,
    appState: KurozoraAppState,
    routeSessionId: String? = null,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val topBannerState = LocalTopBannerState.current
    val viewModel: StaffUserModerationViewModel = kurozoraViewModel(key = "staff_mod_${userId}_${routeSessionId.orEmpty()}")
    val state by viewModel.state.collectAsState()
    val kit = remember {
        runCatching { org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<kurozorakit.core.KurozoraKit>() }.getOrNull()
    }
    val settingsManager = remember {
        runCatching { org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<app.kurozora.core.settings.SettingsManager>() }.getOrNull()
    }
    val passkeyClient = remember { AndroidPasskeyCredentialClient() }

    val hasAccess = appState.isModerator || appState.canEditCatalog || appState.canAdminister
    var isIssueOpen by remember { mutableStateOf(false) }
    var isRevokeOpen by remember { mutableStateOf(false) }
    var isResetTierConfirmOpen by remember { mutableStateOf(false) }
    var pendingDiscipline by remember { mutableStateOf<PendingDisciplineConfirm?>(null) }
    var rollbackWindow by remember { mutableStateOf(ModerationRollbackWindow.ONE_DAY) }
    var rollbackNote by remember { mutableStateOf("") }
    var freezeDuration by remember { mutableStateOf(TimeoutDuration.sevenDays) }
    var freezeReason by remember { mutableStateOf(TimeoutReason.spam) }

    LaunchedEffect(userId, hasAccess, appState.timeoutRevision) {
        if (hasAccess) {
            viewModel.load(
                userId = userId,
                canModerate = appState.isModerator,
                canEditCatalog = appState.canEditCatalog,
                forceRefresh = true,
            )
        }
    }

    LaunchedEffect(state.actionSuccess) {
        state.actionSuccess?.let { msg ->
            topBannerState?.showSuccess(msg)
            viewModel.clearBanners()
        }
    }
    LaunchedEffect(state.actionError) {
        state.actionError?.let { msg ->
            topBannerState?.showError(msg)
            viewModel.clearBanners()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        ContributionTopBar(
            title = stringResource(R.string.mod_user_screen_title),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        if (!hasAccess) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = stringResource(R.string.error_forbidden),
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            return@Column
        }

        val targetUser = state.targetUser
        val targetDisplayName = targetUser?.attributes?.username?.ifBlank { targetUser.attributes.slug } ?: userId
        val targetHandle = targetUser?.attributes?.slug?.ifBlank { userId } ?: userId

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                state.isLoadingProfile && targetUser == null -> {
                    item(key = "mod_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.tint)
                        }
                    }
                }
                state.profileError != null && targetUser == null -> {
                    item(key = "mod_error") {
                        ErrorState(
                            message = state.profileError.orEmpty(),
                            onRetry = {
                                viewModel.load(userId, appState.isModerator, appState.canEditCatalog, forceRefresh = true)
                            },
                        )
                    }
                }
                else -> {
                    // User identity card
                    item(key = "mod_user_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeLg)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = targetDisplayName,
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = isolateLtr("@$targetHandle · #$userId"),
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            TextButton(
                                onClick = {
                                    AndroidAppIconManager.suppressNextBackgroundApply()
                                    ExternalLinkUtils.openExternalUrl(
                                        context,
                                        "https://kurozora.app/staff/users/$userId#timeout",
                                    )
                                },
                            ) {
                                Text(stringResource(R.string.mod_open_in_web), fontSize = 12.sp)
                                Spacer(modifier = Modifier.size(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }

                    // Timeout management section (Moderator+)
                    if (appState.isModerator) {
                        item(key = "mod_timeout_section") {
                            val canIssue = canIssueTimeoutAgainst(appState.currentUser, targetUser)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeLg)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Gavel,
                                        contentDescription = null,
                                        tint = colors.dangerRed,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.mod_section_timeout),
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }

                                val activeTimeout = state.activeTimeout
                                when {
                                    state.isLoadingTimeout -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.tint,
                                        )
                                    }
                                    activeTimeout != null -> {
                                        TimeoutBanner(
                                            timeout = activeTimeout,
                                            subtitle = activeTimeout.attributes.reasonLabel,
                                            onClick = {
                                                if (targetUser != null) {
                                                    appState.activeTimeoutDetailsTarget = TimeoutDetailsTarget.Staff(
                                                        user = targetUser,
                                                        timeout = activeTimeout,
                                                    )
                                                }
                                            },
                                        )
                                        Button(
                                            modifier = Modifier.fillMaxWidth(),
                                            enabled = !state.isActionInProgress && kit != null,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.dangerRed,
                                                contentColor = Color.White,
                                            ),
                                            onClick = { isRevokeOpen = true },
                                        ) {
                                            Text(stringResource(R.string.timeout_revoke_action), fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    else -> {
                                        Text(
                                            text = if (targetUser?.holdsAnyStaffRole == true) {
                                                stringResource(R.string.mod_staff_cannot_timeout)
                                            } else if (targetUser?.id == appState.currentUserId) {
                                                stringResource(R.string.mod_self_cannot_timeout)
                                            } else {
                                                stringResource(R.string.mod_no_active_timeout)
                                            },
                                            color = colors.textSecondary,
                                            fontSize = 13.sp,
                                        )
                                        if (canIssue && kit != null) {
                                            Button(
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = colors.dangerRed,
                                                    contentColor = Color.White,
                                                ),
                                                onClick = { isIssueOpen = true },
                                            ) {
                                                Text(stringResource(R.string.timeout_issue_title), fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                state.timeoutError?.let { err ->
                                    Text(text = err, color = colors.dangerRed, fontSize = 12.sp)
                                }
                            }
                        }

                        // Reset contributor tier
                        if (targetUser != null && targetUser.id != appState.currentUserId) {
                            item(key = "mod_reset_tier") {
                                OutlinedButton(
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = !state.isActionInProgress,
                                    onClick = { isResetTierConfirmOpen = true },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(stringResource(R.string.mod_reset_tier_action))
                                }
                            }
                        }
                    }

                    // Rollback & Freeze section (Editor+ / Admin+)
                    if ((appState.canEditCatalog || appState.canAdminister) &&
                        targetUser != null &&
                        targetUser.id != appState.currentUserId &&
                        !targetUser.holdsAnyStaffRole
                    ) {
                        item(key = "mod_discipline_form") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeLg)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.mod_section_contributor_discipline),
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.mod_discipline_window_label),
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    ModerationRollbackWindow.entries.forEach { window ->
                                        FilterChip(
                                            selected = rollbackWindow == window,
                                            onClick = { rollbackWindow = window },
                                            label = { Text(stringResource(window.labelRes), fontSize = 12.sp) },
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = rollbackNote,
                                    onValueChange = { rollbackNote = it.take(1000) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(stringResource(R.string.mod_discipline_note_label)) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = colors.tint,
                                        unfocusedBorderColor = colors.borderPrimary,
                                        focusedTextColor = colors.textPrimary,
                                        unfocusedTextColor = colors.textPrimary,
                                    ),
                                )

                                if (appState.canAdminister) {
                                    Text(
                                        text = stringResource(R.string.timeout_issue_duration_label),
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        TimeoutDuration.entries.forEach { dur ->
                                            FilterChip(
                                                selected = freezeDuration == dur,
                                                onClick = { freezeDuration = dur },
                                                label = { Text(stringResource(dur.localizedLabelRes()), fontSize = 11.sp) },
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.timeout_issue_reason_label),
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        TimeoutReason.entries.forEach { reason ->
                                            FilterChip(
                                                selected = freezeReason == reason,
                                                onClick = { freezeReason = reason },
                                                label = { Text(stringResource(reason.localizedLabelRes()), fontSize = 11.sp) },
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (appState.canEditCatalog) {
                                        OutlinedButton(
                                            modifier = Modifier.weight(1f),
                                            enabled = !state.isActionInProgress && rollbackNote.trim().isNotEmpty(),
                                            onClick = {
                                                pendingDiscipline = PendingDisciplineConfirm(
                                                    isFreeze = false,
                                                    window = rollbackWindow,
                                                    note = rollbackNote.trim(),
                                                )
                                            },
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(stringResource(R.string.mod_rollback_action), fontSize = 12.sp)
                                        }
                                    }
                                    if (appState.canAdminister) {
                                        Button(
                                            modifier = Modifier.weight(1f),
                                            enabled = !state.isActionInProgress && rollbackNote.trim().isNotEmpty(),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.dangerRed,
                                                contentColor = Color.White,
                                            ),
                                            onClick = {
                                                pendingDiscipline = PendingDisciplineConfirm(
                                                    isFreeze = true,
                                                    window = rollbackWindow,
                                                    note = rollbackNote.trim(),
                                                    duration = freezeDuration,
                                                    reason = freezeReason,
                                                )
                                            },
                                        ) {
                                            Icon(Icons.Default.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(stringResource(R.string.mod_freeze_action), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recent contributions (Editor+)
                    if (appState.canEditCatalog) {
                        item(key = "mod_contribs_header") {
                            Text(
                                text = stringResource(R.string.mod_recent_contributions_title),
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        val paged = state.contributionsPaged
                        if (paged.items.isEmpty() && !paged.isLoading) {
                            item(key = "mod_contribs_empty") {
                                Text(
                                    text = paged.error ?: stringResource(R.string.mod_recent_contributions_empty),
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = paged.items,
                                key = { index, item -> "mod_contrib_${item.id}_$index" },
                            ) { _, contrib ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(KurozoraDimens.ShapeMd)
                                        .background(colors.bgSecondary)
                                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = contrib.attributes.entryName
                                            ?: contrib.attributes.note?.takeIf { it.isNotBlank() }
                                            ?: "#${contrib.id}",
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = isolateLtr("${contrib.attributes.status} · #${contrib.id}"),
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                    )
                                }
                            }
                            item(key = "mod_contribs_footer") {
                                PaginationFooter(
                                    isLoadingMore = paged.isLoadingMore,
                                    loadMoreError = paged.loadMoreError,
                                    hasMore = paged.hasMore,
                                    onRetry = { viewModel.loadContributions(userId, reset = false) },
                                    showEndReached = paged.items.isNotEmpty(),
                                )
                            }
                        }
                    }

                    item(key = "mod_bottom_spacer") {
                        Spacer(modifier = Modifier.height(72.dp))
                    }
                }
            }
        }
    }

    val targetUser = state.targetUser
    if (isIssueOpen && targetUser != null && kit != null) {
        IssueTimeoutSheet(
            targetUser = targetUser,
            kurozoraKit = kit,
            onDismiss = { isIssueOpen = false },
            onIssued = { issued ->
                isIssueOpen = false
                viewModel.onTimeoutIssued(issued)
                appState.notifyTimeoutMutated()
            },
        )
    }

    if (isRevokeOpen && targetUser != null && kit != null) {
        val displayName = targetUser.attributes.username.ifBlank { targetUser.attributes.slug }
        RevokeTimeoutConfirmDialog(
            targetUsername = displayName,
            targetUserId = targetUser.id,
            kurozoraKit = kit,
            onDismiss = { isRevokeOpen = false },
            onRevoked = {
                isRevokeOpen = false
                viewModel.onTimeoutRevoked()
                appState.notifyTimeoutMutated()
            },
            onError = { err ->
                isRevokeOpen = false
                topBannerState?.showError(err)
            },
        )
    }

    if (isResetTierConfirmOpen) {
        AlertDialog(
            onDismissRequest = { isResetTierConfirmOpen = false },
            containerColor = colors.bgSecondary,
            title = {
                Text(
                    text = stringResource(R.string.mod_reset_tier_confirm_title),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.mod_reset_tier_confirm_message),
                    color = colors.textSecondary,
                )
            },
            dismissButton = {
                TextButton(onClick = { isResetTierConfirmOpen = false }) {
                    Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    isResetTierConfirmOpen = false
                    viewModel.resetContributorTier()
                }) {
                    Text(
                        text = stringResource(R.string.mod_reset_tier_action),
                        color = colors.dangerRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }

    val discipline = pendingDiscipline
    if (discipline != null && kit != null) {
        IdentityConfirmationDialog(
            title = stringResource(
                if (discipline.isFreeze) R.string.mod_freeze_confirm_title
                else R.string.mod_rollback_confirm_title
            ),
            passwordMessage = stringResource(R.string.mod_identity_password_message),
            passkeyMessage = stringResource(R.string.mod_identity_passkey_message),
            confirmButtonLabel = stringResource(
                if (discipline.isFreeze) R.string.mod_freeze_action
                else R.string.mod_rollback_action
            ),
            passkeyIsEnabled = appState.isPasskeyEnabled,
            kurozoraKit = kit,
            passkeyClient = passkeyClient,
            settingsManager = settingsManager,
            isDestructive = true,
            isSubmitting = state.isActionInProgress,
            onDismiss = { pendingDiscipline = null },
            onConfirmed = { credential ->
                pendingDiscipline = null
                if (discipline.isFreeze) {
                    viewModel.freezeUser(
                        window = discipline.window,
                        duration = discipline.duration,
                        reason = discipline.reason,
                        note = discipline.note,
                        credential = credential,
                        onComplete = {
                            rollbackNote = ""
                            appState.notifyTimeoutMutated()
                        },
                    )
                } else {
                    viewModel.rollbackContributions(
                        window = discipline.window,
                        note = discipline.note,
                        credential = credential,
                        onComplete = {
                            rollbackNote = ""
                        },
                    )
                }
            },
        )
    }
}
