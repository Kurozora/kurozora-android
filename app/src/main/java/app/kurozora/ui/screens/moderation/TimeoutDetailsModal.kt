package app.kurozora.ui.screens.moderation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kurozorakit.data.models.user.timeout.Timeout

@Composable
fun TimeoutDetailsModal(
    target: TimeoutDetailsTarget,
    appState: KurozoraAppState,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val topBannerState = LocalTopBannerState.current
    val kit = remember {
        runCatching { org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<kurozorakit.core.KurozoraKit>() }.getOrNull()
    }

    val isStaffView = target is TimeoutDetailsTarget.Staff
    var displayedTimeout by remember(target) { mutableStateOf(target.timeout) }
    var isContestOpen by remember { mutableStateOf(false) }
    var isRevokeConfirmOpen by remember { mutableStateOf(false) }
    var nowEpochSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    // Keep Self view synced with server (handles silent early revokes or newly answered appeals).
    LaunchedEffect(target) {
        if (!isStaffView) {
            val refreshed = appState.refreshCurrentUserTimeout()
            if (refreshed == null && appState.isAuthenticated) {
                topBannerState?.showSuccess(resources.getString(R.string.timeout_ended_banner))
                onDismiss()
            } else if (refreshed != null) {
                displayedTimeout = refreshed
            }
        }
    }

    // Also reflect external updates to appState.activeTimeout while Self modal stays open.
    LaunchedEffect(appState.activeTimeout, isStaffView) {
        if (!isStaffView) {
            val latest = appState.activeTimeout
            if (latest != null) {
                displayedTimeout = latest
            }
        }
    }

    LaunchedEffect(displayedTimeout.id, displayedTimeout.attributes.expiresAtTimestamp) {
        while (!displayedTimeout.attributes.isPermanent && displayedTimeout.attributes.expiresAtTimestamp != null) {
            delay(60_000L)
            nowEpochSec = System.currentTimeMillis() / 1000L
        }
    }

    val attrs = displayedTimeout.attributes
    val appeal = displayedTimeout.latestAppeal
    val staffUser = (target as? TimeoutDetailsTarget.Staff)?.user
    val staffUsername = staffUser?.attributes?.username ?: staffUser?.attributes?.slug.orEmpty()
    val countdownText = formatCountdownLabel(displayedTimeout.computeCountdown(nowEpochSec))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 720.dp)
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (isStaffView) R.string.timeout_details_title_admin
                        else R.string.timeout_details_title_self
                    ),
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.textSecondary,
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.dangerRed.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Gavel,
                        contentDescription = null,
                        tint = colors.dangerRed,
                        modifier = Modifier.size(32.dp),
                    )
                }

                Text(
                    text = when {
                        isStaffView && attrs.isPermanent ->
                            stringResource(R.string.timeout_details_headline_admin_permanent, staffUsername)
                        isStaffView ->
                            stringResource(R.string.timeout_details_headline_admin_temp, staffUsername)
                        attrs.isPermanent ->
                            stringResource(R.string.timeout_details_headline_self_permanent)
                        else ->
                            stringResource(R.string.timeout_details_headline_self_temp)
                    },
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                // Core metadata card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TimeoutInfoRow(
                        label = stringResource(R.string.timeout_details_reason),
                        value = attrs.reasonLabel.ifBlank {
                            stringResource(attrs.reasonKey.localizedLabelRes())
                        },
                    )
                    attrs.issuedAtTimestamp?.let { issuedAt ->
                        TimeoutInfoRow(
                            label = stringResource(R.string.timeout_details_issued),
                            value = isolateLtr(formatTimeoutTimestamp(issuedAt)),
                        )
                    }
                    TimeoutInfoRow(
                        label = stringResource(R.string.timeout_details_ends),
                        value = if (attrs.isPermanent || attrs.expiresAtTimestamp == null) {
                            stringResource(R.string.timeout_details_no_end_date)
                        } else {
                            "${isolateLtr(formatTimeoutTimestamp(attrs.expiresAtTimestamp!!))} ($countdownText)"
                        },
                    )
                    attrs.note?.takeIf { it.isNotBlank() }?.let { modNote ->
                        HorizontalDivider(color = colors.borderPrimary)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.timeout_details_note),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = modNote,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                        }
                    }
                }

                // Appeal & Staff Response Card
                if (appeal != null) {
                    val isAnswered = appeal.isAnswered
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isStaffView) {
                                    stringResource(R.string.timeout_details_appeal_admin, staffUsername)
                                } else {
                                    stringResource(R.string.timeout_details_appeal_self)
                                },
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            val badgeColor = if (isAnswered) Color(0xFF10B981) else Color(0xFFF59E0B)
                            Text(
                                text = stringResource(
                                    if (isAnswered) R.string.timeout_details_appeal_status_answered
                                    else R.string.timeout_details_appeal_status_pending
                                ),
                                color = badgeColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeMd)
                                    .background(badgeColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Text(
                            text = appeal.attributes.message,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        val filedTs = appeal.attributes.createdAtTimestamp ?: appeal.attributes.updatedAtTimestamp
                        if (filedTs != null) {
                            Text(
                                text = stringResource(
                                    R.string.timeout_details_appeal_filed,
                                    isolateLtr(formatTimeoutTimestamp(filedTs)),
                                ),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                            )
                        }
                        val updatedTs = appeal.attributes.updatedAtTimestamp
                        if (updatedTs != null &&
                            appeal.attributes.createdAtTimestamp != null &&
                            updatedTs > appeal.attributes.createdAtTimestamp!!
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.timeout_details_appeal_updated,
                                    isolateLtr(formatTimeoutTimestamp(updatedTs)),
                                ),
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                            )
                        }

                        val staffResponse = appeal.attributes.response?.takeIf { it.isNotBlank() }
                        if (staffResponse != null) {
                            HorizontalDivider(color = colors.borderPrimary)
                            Text(
                                text = stringResource(R.string.timeout_details_appeal_response_title),
                                color = colors.tint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = staffResponse,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            )
                            appeal.attributes.respondedAtTimestamp?.let { answeredTs ->
                                Text(
                                    text = stringResource(
                                        R.string.timeout_details_appeal_answered_at,
                                        isolateLtr(formatTimeoutTimestamp(answeredTs)),
                                    ),
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Actions
                if (isStaffView && staffUser != null) {
                    if (kit != null) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            shape = KurozoraDimens.ShapeLg,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.dangerRed,
                                contentColor = Color.White,
                            ),
                            onClick = { isRevokeConfirmOpen = true },
                        ) {
                            Text(
                                text = stringResource(R.string.timeout_revoke_action),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    if (appeal == null && kit != null) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            shape = KurozoraDimens.ShapeLg,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.tint,
                                contentColor = colors.btnTintedText,
                            ),
                            onClick = { isContestOpen = true },
                        ) {
                            Text(
                                text = stringResource(R.string.timeout_details_contest),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else if (displayedTimeout.canEditAppeal && kit != null) {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            shape = KurozoraDimens.ShapeLg,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.tint,
                                contentColor = colors.btnTintedText,
                            ),
                            onClick = { isContestOpen = true },
                        ) {
                            Text(
                                text = stringResource(R.string.timeout_details_edit_appeal),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    } else if (appeal != null && appeal.isAnswered) {
                        Text(
                            text = stringResource(R.string.timeout_details_answered_readonly_hint),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        )
                    }

                    val guidelinesUrl = ExternalLinkUtils.sanitizeExternalWebUrl(
                        attrs.communityGuidelinesURL ?: DEFAULT_COMMUNITY_GUIDELINES_URL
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
                }
            }
        }
    }

    if (isContestOpen && kit != null) {
        ContestTimeoutSheet(
            existingMessage = appeal?.attributes?.message,
            kurozoraKit = kit,
            onDismiss = { isContestOpen = false },
            onSubmitted = { updated: Timeout ->
                val wasEditing = appeal != null
                isContestOpen = false
                displayedTimeout = updated
                appState.applyUpdatedSelfTimeout(updated)
                topBannerState?.showSuccess(
                    resources.getString(
                        if (wasEditing) R.string.timeout_appeal_updated_success
                        else R.string.timeout_appeal_submitted_success
                    )
                )
            },
            onTimeoutGone = {
                isContestOpen = false
                onDismiss()
                appState.triggerTimeoutRefreshAsync()
            },
        )
    }

    if (isRevokeConfirmOpen && staffUser != null && kit != null) {
        RevokeTimeoutConfirmDialog(
            targetUsername = staffUsername,
            targetUserId = staffUser.id,
            kurozoraKit = kit,
            onDismiss = { isRevokeConfirmOpen = false },
            onRevoked = {
                isRevokeConfirmOpen = false
                appState.notifyTimeoutMutated()
                topBannerState?.showSuccess(
                    resources.getString(R.string.timeout_revoke_success, staffUsername)
                )
                onDismiss()
            },
            onError = { err ->
                isRevokeConfirmOpen = false
                topBannerState?.showError(err)
            },
        )
    }
}

@Composable
private fun TimeoutInfoRow(
    label: String,
    value: String,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
