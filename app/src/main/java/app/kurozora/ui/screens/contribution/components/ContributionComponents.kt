package app.kurozora.ui.screens.contribution.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.enums.ContributionChangeStatus
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.ContributionSourceKind
import kurozorakit.data.models.contribution.Contribution
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// ─── Pure-JVM Word Diff Helper ────────────────────────────────────────────────

enum class DiffTokenKind { SAME, REMOVED, ADDED }

data class DiffToken(val text: String, val kind: DiffTokenKind)

/**
 * Computes a lightweight word-level diff between [oldText] and [newText] using LCS.
 * Falls back cleanly to a full replace if either text is huge (> 350 words) to stay O(1) on UI threads.
 */
fun computeWordDiff(oldText: String, newText: String): List<DiffToken> {
    if (oldText == newText) return listOf(DiffToken(newText, DiffTokenKind.SAME))
    val oldWords = oldText.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val newWords = newText.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (oldWords.isEmpty()) return listOf(DiffToken(newText, DiffTokenKind.ADDED))
    if (newWords.isEmpty()) return listOf(DiffToken(oldText, DiffTokenKind.REMOVED))
    if (oldWords.size * newWords.size > 40_000) {
        return listOf(
            DiffToken(oldText, DiffTokenKind.REMOVED),
            DiffToken(newText, DiffTokenKind.ADDED),
        )
    }

    val m = oldWords.size
    val n = newWords.size
    val dp = Array(m + 1) { IntArray(n + 1) }
    for (i in m - 1 downTo 0) {
        for (j in n - 1 downTo 0) {
            dp[i][j] = if (oldWords[i] == newWords[j]) {
                dp[i + 1][j + 1] + 1
            } else {
                maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
    }

    val raw = mutableListOf<DiffToken>()
    var i = 0
    var j = 0
    while (i < m && j < n) {
        when {
            oldWords[i] == newWords[j] -> {
                raw += DiffToken(oldWords[i], DiffTokenKind.SAME)
                i++; j++
            }
            dp[i + 1][j] >= dp[i][j + 1] -> {
                raw += DiffToken(oldWords[i], DiffTokenKind.REMOVED)
                i++
            }
            else -> {
                raw += DiffToken(newWords[j], DiffTokenKind.ADDED)
                j++
            }
        }
    }
    while (i < m) raw += DiffToken(oldWords[i++], DiffTokenKind.REMOVED)
    while (j < n) raw += DiffToken(newWords[j++], DiffTokenKind.ADDED)

    // Merge consecutive tokens of the same kind for crisp rendering
    val merged = mutableListOf<DiffToken>()
    for (token in raw) {
        val last = merged.lastOrNull()
        if (last != null && last.kind == token.kind) {
            merged[merged.lastIndex] = last.copy(text = "${last.text} ${token.text}")
        } else {
            merged += token
        }
    }
    return merged
}

fun formatContributionEpoch(epochSeconds: Long?, locale: Locale = Locale.getDefault()): String {
    if (epochSeconds == null || epochSeconds <= 0L) return ""
    return runCatching {
        val dt = Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault())
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .format(dt)
    }.getOrDefault("")
}

fun entryKindDetailRoute(kind: ContributionEntryKind?, entryId: String?): String? {
    if (kind == null || entryId.isNullOrBlank()) return null
    return when (kind) {
        ContributionEntryKind.SHOW -> "/anime/$entryId"
        ContributionEntryKind.LITERATURE -> "/manga/$entryId"
        ContributionEntryKind.GAME -> "/games/$entryId"
        ContributionEntryKind.SEASON -> "/seasons/$entryId/episodes"
        ContributionEntryKind.EPISODE -> "/episodes/$entryId"
        ContributionEntryKind.PERSON -> "/people/$entryId"
        ContributionEntryKind.CHARACTER -> "/characters/$entryId"
        ContributionEntryKind.STUDIO -> "/studios/$entryId"
        ContributionEntryKind.SONG -> "/songs/$entryId"
        else -> null
    }
}

/**
 * Triggers initial detail loading and automatically forces a server refresh when returning
 * to a detail screen after a catalog edit, revert, source refresh, or episode tool mutation.
 */
@Composable
fun CatalogDetailLoadEffect(
    appState: KurozoraAppState,
    kind: ContributionEntryKind,
    entryId: String,
    resolvedId: String? = null,
    onLoad: (forceRefresh: Boolean) -> Unit,
) {
    val revision = appState.catalogRevisionFor(kind, entryId, resolvedId)
    var lastObservedRevision by rememberSaveable(kind.rawValue, entryId) { mutableIntStateOf(revision) }
    LaunchedEffect(entryId, revision) {
        val force = revision != lastObservedRevision
        lastObservedRevision = revision
        onLoad(force)
    }
}

// ─── Reusable Header & Cards ──────────────────────────────────────────────────

@Composable
fun ContributionTopBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgPrimary)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = colors.textPrimary,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
fun ContributionChangeDiffView(
    oldValue: String?,
    newValue: String?,
    oldImageURLs: List<String>? = null,
    newImageURLs: List<String>? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val noneText = stringResource(R.string.contrib_none_value)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val hasImages = !oldImageURLs.isNullOrEmpty() || !newImageURLs.isNullOrEmpty()
        if (hasImages) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                oldImageURLs.orEmpty().forEach { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 64.dp, height = 90.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .alpha(0.45f)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(8.dp)),
                    )
                }
                newImageURLs.orEmpty().forEach { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 64.dp, height = 90.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.5.dp, colors.tint, RoundedCornerShape(8.dp)),
                    )
                }
            }
        }

        val cleanOld = oldValue?.trim().orEmpty()
        val cleanNew = newValue?.trim().orEmpty()
        val useInlineWordDiff = cleanOld.isNotEmpty() && cleanNew.isNotEmpty() &&
            (cleanOld.length > 36 || cleanNew.length > 36)

        if (useInlineWordDiff) {
            val tokens = remember(cleanOld, cleanNew) { computeWordDiff(cleanOld, cleanNew) }
            val annotated: AnnotatedString = buildAnnotatedString {
                tokens.forEachIndexed { idx, token ->
                    if (idx > 0) append(" ")
                    when (token.kind) {
                        DiffTokenKind.SAME -> withStyle(SpanStyle(color = colors.textPrimary)) {
                            append(token.text)
                        }
                        DiffTokenKind.REMOVED -> withStyle(
                            SpanStyle(
                                color = colors.textSecondary,
                                textDecoration = TextDecoration.LineThrough,
                            ),
                        ) {
                            append(token.text)
                        }
                        DiffTokenKind.ADDED -> withStyle(
                            SpanStyle(
                                color = colors.tint,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        ) {
                            append(token.text)
                        }
                    }
                }
            }
            Text(text = annotated, fontSize = 13.sp, lineHeight = 19.sp)
        } else if (!hasImages || cleanOld.isNotEmpty() || cleanNew.isNotEmpty()) {
            if (cleanOld.isNotEmpty()) {
                Text(
                    text = isolateLtr(cleanOld),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    textDecoration = TextDecoration.LineThrough,
                )
            }
            Text(
                text = isolateLtr(cleanNew.ifEmpty { noneText }),
                color = if (cleanNew.isNotEmpty()) colors.textPrimary else colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (cleanNew.isNotEmpty()) FontWeight.Medium else FontWeight.Normal,
            )
        }
    }
}

@Composable
fun SourceLineRow(
    sourceURL: String?,
    sourceKind: ContributionSourceKind?,
    sourceRecord: Contribution.SourceRecord? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (sourceURL.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.contrib_no_source),
                color = colors.textSecondary,
                fontSize = 12.sp,
            )
        } else {
            val badgeLabel = when (sourceKind) {
                ContributionSourceKind.OFFICIAL -> stringResource(R.string.contrib_source_official)
                ContributionSourceKind.REFERENCE -> stringResource(R.string.contrib_source_reference)
                ContributionSourceKind.UNVERIFIED, null -> stringResource(R.string.contrib_source_unverified)
            }
            val badgeColor = when (sourceKind) {
                ContributionSourceKind.OFFICIAL -> Color(0xFF22C55E)
                ContributionSourceKind.REFERENCE -> Color(0xFF38BDF8)
                ContributionSourceKind.UNVERIFIED, null -> colors.textSecondary
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        AndroidAppIconManager.suppressNextBackgroundApply()
                        ExternalLinkUtils.openExternalUrl(context, sourceURL)
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = badgeLabel,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    text = isolateLtr(sourceURL),
                    color = colors.tint,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (sourceRecord != null && sourceRecord.decided > 0 && sourceRecord.bad >= 3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.contrib_unreliable_source_fmt, sourceRecord.bad, sourceRecord.decided),
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun ChangeStatusLabel(
    change: Contribution.Change,
    isLocallyWithdrawn: Boolean = false,
    isLocallyDone: Boolean = false,
): String = when {
    isLocallyDone -> stringResource(R.string.contrib_status_done)
    isLocallyWithdrawn -> stringResource(R.string.contrib_status_withdrawn)
    !change.statusName.isNullOrBlank() -> change.statusName.orEmpty()
    change.isReverted -> stringResource(R.string.contrib_status_reverted)
    else -> when (change.status) {
        ContributionChangeStatus.PENDING -> stringResource(R.string.contrib_status_waiting_review)
        ContributionChangeStatus.APPLIED -> stringResource(R.string.contrib_status_live)
        ContributionChangeStatus.REJECTED -> stringResource(R.string.contrib_status_rejected)
        ContributionChangeStatus.WITHDRAWN -> stringResource(R.string.contrib_status_withdrawn)
        ContributionChangeStatus.EXPIRED -> stringResource(R.string.contrib_status_expired)
        ContributionChangeStatus.SUPERSEDED -> stringResource(R.string.contrib_status_replaced)
    }
}

// ─── Dialogs ──────────────────────────────────────────────────────────────────

@Composable
fun ReasonPromptDialog(
    title: String,
    message: String,
    placeholder: String,
    confirmLabel: String,
    isRequired: Boolean,
    isDestructive: Boolean = false,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var note by remember { mutableStateOf("") }
    val trimmed = note.trim()
    val canSubmit = !isSubmitting && (!isRequired || trimmed.isNotEmpty())

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = colors.bgSecondary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (message.isNotBlank()) {
                    Text(text = message, fontSize = 13.sp, color = colors.textSecondary)
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 1000) note = it },
                    placeholder = { Text(placeholder, color = colors.textSecondary, fontSize = 13.sp) },
                    minLines = 3,
                    maxLines = 6,
                    enabled = !isSubmitting,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.tint,
                        unfocusedBorderColor = colors.borderPrimary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmed) },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) Color(0xFFEF4444) else colors.tint,
                    contentColor = Color.White,
                ),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(confirmLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    )
}

@Composable
fun IdentityConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirmPassword: (String) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = colors.bgSecondary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        icon = {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = if (isDestructive) Color(0xFFEF4444) else colors.tint,
            )
        },
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = message, fontSize = 13.sp, color = colors.textSecondary)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.contrib_confirm_password_label)) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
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
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(stringResource(R.string.action_cancel), color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPassword(password) },
                enabled = !isSubmitting && password.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) Color(0xFFEF4444) else colors.tint,
                    contentColor = Color.White,
                ),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(confirmLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    )
}

@Composable
fun ContributionEmptyCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Verified,
            contentDescription = null,
            tint = colors.tint,
            modifier = Modifier.size(36.dp),
        )
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = subtitle,
            color = colors.textSecondary,
            fontSize = 13.sp,
        )
    }
}

@Composable
fun SuggestEditActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = null,
            tint = colors.tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.contrib_suggest_edit),
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
