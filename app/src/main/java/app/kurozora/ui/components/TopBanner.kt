package app.kurozora.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Full Kurozora primary orange fallback constant for offline status bar banners. */
val OfflineStatusBarColor = Color(0xFFFF9300)

/**
 * Semantic category for [AppStatusBarItem], determining default color, icon, and progress behavior.
 */
enum class AppStatusBarKind {
    OFFLINE,
    SYNCING,
    DOWNLOADING,
    SUCCESS,
    ERROR,
    INFO,
}

/**
 * Extensible status bar payload supporting offline alerts, background sync, downloads with
 * determinate/indeterminate progress, errors, confirmations, and custom-colored banners.
 */
data class AppStatusBarItem(
    val message: String,
    val kind: AppStatusBarKind = AppStatusBarKind.INFO,
    val progress: Float? = null,
    val customBackgroundColor: Color? = null,
    val customContentColor: Color? = null,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
    val customIcon: ImageVector? = null,
    @param:StringRes val messageRes: Int? = null,
    val messageFormatArgs: List<Any> = emptyList(),
    @param:PluralsRes val messagePluralRes: Int? = null,
    val messagePluralQuantity: Int? = null,
    @param:StringRes val actionLabelRes: Int? = null,
)

/**
 * Legacy banner message model preserved for backward compatibility.
 */
data class BannerMessage(
    val text: String,
    val showProgress: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/**
 * Resolves the `(backgroundColor, contentColor)` pair for the app status bar and synced Android
 * system status bar scrim. Returns `(defaultThemeColors.bgPrimary, defaultThemeColors.textPrimary)`
 * when [item] is `null`.
 */
fun resolveStatusBarColors(
    item: AppStatusBarItem?,
    defaultThemeColors: KurozoraColorTokens,
): Pair<Color, Color> {
    if (item == null) {
        return defaultThemeColors.bgPrimary to defaultThemeColors.textPrimary
    }
    val (kindBackground, kindContent) = when (item.kind) {
        AppStatusBarKind.ERROR -> defaultThemeColors.dangerRed to Color.White
        AppStatusBarKind.SUCCESS -> defaultThemeColors.successGreen to Color.White
        AppStatusBarKind.OFFLINE,
        AppStatusBarKind.DOWNLOADING,
        AppStatusBarKind.SYNCING,
        AppStatusBarKind.INFO -> defaultThemeColors.tint to defaultThemeColors.btnTintedText
    }
    val backgroundColor = item.customBackgroundColor ?: kindBackground
    val contentColor = item.customContentColor ?: kindContent
    return backgroundColor to contentColor
}

private fun AppStatusBarItem.toBannerMessage(): BannerMessage =
    BannerMessage(
        text = message,
        showProgress = kind == AppStatusBarKind.SYNCING || kind == AppStatusBarKind.DOWNLOADING,
        onClick = onClick ?: onAction,
    )

private fun AppStatusBarItem.resolveIcon(): ImageVector =
    customIcon ?: when (kind) {
        AppStatusBarKind.OFFLINE -> Icons.Rounded.CloudOff
        AppStatusBarKind.SYNCING -> Icons.Rounded.Sync
        AppStatusBarKind.DOWNLOADING -> Icons.Rounded.Download
        AppStatusBarKind.SUCCESS -> Icons.Rounded.CheckCircle
        AppStatusBarKind.ERROR -> Icons.Rounded.ErrorOutline
        AppStatusBarKind.INFO -> Icons.Rounded.Info
    }

class TopBannerState(
    scope: CoroutineScope? = null,
) {
    private val effectiveScope: CoroutineScope by lazy {
        scope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }

    private val _activeItem = MutableStateFlow<AppStatusBarItem?>(null)
    val activeItem: StateFlow<AppStatusBarItem?> = _activeItem.asStateFlow()

    private val _message = MutableStateFlow<BannerMessage?>(null)
    val message: StateFlow<BannerMessage?> = _message.asStateFlow()

    val isVisible: Boolean
        get() = _activeItem.value != null

    private var temporaryJob: Job? = null

    fun show(item: AppStatusBarItem) {
        temporaryJob?.cancel()
        val normalized = item.progress?.let { item.copy(progress = it.coerceIn(0f, 1f)) } ?: item
        _activeItem.value = normalized
        _message.value = normalized.toBannerMessage()
    }

    fun showOffline(message: String = "You are offline — changes will sync automatically") {
        show(
            AppStatusBarItem(
                message = message,
                kind = AppStatusBarKind.OFFLINE,
                messageRes = if (message == "You are offline — changes will sync automatically") {
                    R.string.status_offline
                } else {
                    null
                },
            )
        )
    }

    fun showSyncing(message: String) {
        show(
            AppStatusBarItem(
                message = message,
                kind = AppStatusBarKind.SYNCING,
            )
        )
    }

    fun showSyncingCount(count: Int) {
        show(
            AppStatusBarItem(
                message = "Syncing $count offline action(s)...",
                kind = AppStatusBarKind.SYNCING,
                messagePluralRes = R.plurals.plural_syncing_offline_actions,
                messagePluralQuantity = count,
                messageFormatArgs = listOf(count),
            )
        )
    }

    fun showSyncedCount(count: Int, duration: Duration? = 3.seconds) {
        val item = if (count > 0) {
            AppStatusBarItem(
                message = "Synced $count offline change(s)",
                kind = AppStatusBarKind.SUCCESS,
                messagePluralRes = R.plurals.plural_synced_offline_changes,
                messagePluralQuantity = count,
                messageFormatArgs = listOf(count),
            )
        } else {
            AppStatusBarItem(
                message = "Synced offline changes",
                kind = AppStatusBarKind.SUCCESS,
                messageRes = R.string.status_synced_offline,
            )
        }
        if (duration != null) {
            showTemporary(item, duration)
        } else {
            show(item)
        }
    }

    fun showBackOnline(pendingCount: Int = 0, duration: Duration = 3.seconds) {
        val item = if (pendingCount > 0) {
            AppStatusBarItem(
                message = "Back online ($pendingCount pending)",
                kind = AppStatusBarKind.INFO,
                messagePluralRes = R.plurals.plural_pending_offline_back_online,
                messagePluralQuantity = pendingCount,
                messageFormatArgs = listOf(pendingCount),
            )
        } else {
            AppStatusBarItem(
                message = "Back online",
                kind = AppStatusBarKind.SUCCESS,
                messageRes = R.string.status_back_online,
            )
        }
        showTemporary(item, duration)
    }

    fun showDownloading(message: String, progress: Float? = null) {
        show(
            AppStatusBarItem(
                message = message,
                kind = AppStatusBarKind.DOWNLOADING,
                progress = progress?.coerceIn(0f, 1f),
            )
        )
    }

    fun showSuccess(message: String, duration: Duration? = 3.seconds) {
        val item = AppStatusBarItem(message = message, kind = AppStatusBarKind.SUCCESS)
        if (duration != null) {
            showTemporary(item, duration)
        } else {
            show(item)
        }
    }

    fun showError(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        duration: Duration? = 4.seconds,
    ) {
        val item = AppStatusBarItem(
            message = message,
            kind = AppStatusBarKind.ERROR,
            actionLabel = actionLabel,
            onAction = onAction,
        )
        if (duration != null) {
            showTemporary(item, duration)
        } else {
            show(item)
        }
    }

    fun showInfo(
        message: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        duration: Duration? = 3.seconds,
    ) {
        val item = AppStatusBarItem(
            message = message,
            kind = AppStatusBarKind.INFO,
            actionLabel = actionLabel,
            onAction = onAction,
        )
        if (duration != null) {
            showTemporary(item, duration)
        } else {
            show(item)
        }
    }

    fun showTemporary(item: AppStatusBarItem, duration: Duration = 3.seconds) {
        temporaryJob?.cancel()
        val normalized = item.progress?.let { item.copy(progress = it.coerceIn(0f, 1f)) } ?: item
        _activeItem.value = normalized
        _message.value = normalized.toBannerMessage()
        temporaryJob = effectiveScope.launch {
            delay(duration)
            if (_activeItem.value === normalized) {
                _activeItem.value = null
                _message.value = null
            }
        }
    }

    fun show(message: BannerMessage) {
        show(
            AppStatusBarItem(
                message = message.text,
                kind = if (message.showProgress) AppStatusBarKind.SYNCING else AppStatusBarKind.OFFLINE,
                onClick = message.onClick,
            )
        )
    }

    fun show(text: String, showProgress: Boolean = false, onClick: (() -> Unit)? = null) {
        show(
            AppStatusBarItem(
                message = text,
                kind = if (showProgress) AppStatusBarKind.SYNCING else AppStatusBarKind.OFFLINE,
                onClick = onClick,
            )
        )
    }

    fun showTemporary(message: BannerMessage, duration: Duration = 3.seconds) {
        showTemporary(
            AppStatusBarItem(
                message = message.text,
                kind = if (message.showProgress) AppStatusBarKind.SYNCING else AppStatusBarKind.SUCCESS,
                onClick = message.onClick,
            ),
            duration = duration,
        )
    }

    fun showTemporary(text: String, duration: Duration = 3.seconds, showProgress: Boolean = false) {
        showTemporary(
            AppStatusBarItem(
                message = text,
                kind = if (showProgress) AppStatusBarKind.SYNCING else AppStatusBarKind.SUCCESS,
            ),
            duration = duration,
        )
    }

    fun dismiss() {
        temporaryJob?.cancel()
        _activeItem.value = null
        _message.value = null
    }

    fun hide() = dismiss()
}

/**
 * Push-down extensible app status bar placed directly below the synced Android system status bar
 * scrim inside the root [Column]. Expands and collapses vertically so all content smoothly slides
 * down and back up with zero overlap.
 */
@Composable
fun AppStatusBar(
    state: TopBannerState,
    modifier: Modifier = Modifier,
) {
    val activeItem by state.activeItem.collectAsState()
    val colors = LocalKurozoraColors.current

    // Retain the last non-null item while exit shrinkVertically + fadeOut plays.
    var lastDisplayedItem by remember { mutableStateOf(activeItem) }
    if (activeItem != null) {
        lastDisplayedItem = activeItem
    }

    val displayedItem = activeItem ?: lastDisplayedItem
    val (targetBg, targetContent) = resolveStatusBarColors(displayedItem, colors)
    val animatedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "appStatusBarBg",
    )
    val animatedContent by animateColorAsState(
        targetValue = targetContent,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "appStatusBarContent",
    )

    AnimatedVisibility(
        visible = activeItem != null,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        ) + fadeIn(animationSpec = tween(durationMillis = 200)),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        ) + fadeOut(animationSpec = tween(durationMillis = 160)),
        modifier = modifier,
    ) {
        displayedItem?.let { item ->
            val canTapToDismiss = item.onClick == null &&
                item.onAction == null &&
                item.kind in setOf(AppStatusBarKind.ERROR, AppStatusBarKind.SUCCESS, AppStatusBarKind.INFO)
            val rowClickable = when {
                item.onClick != null -> Modifier.clickable(role = Role.Button) { item.onClick.invoke() }
                canTapToDismiss -> Modifier.clickable(role = Role.Button) { state.dismiss() }
                else -> Modifier
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(animatedBg)
                    .then(rowClickable),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        imageVector = item.resolveIcon(),
                        contentDescription = null,
                        tint = animatedContent,
                        modifier = Modifier.size(16.dp),
                    )
                    val displayMessage = when {
                        item.messagePluralRes != null && item.messagePluralQuantity != null -> {
                            if (item.messageFormatArgs.isNotEmpty()) {
                                pluralStringResource(
                                    item.messagePluralRes,
                                    item.messagePluralQuantity,
                                    *item.messageFormatArgs.toTypedArray(),
                                )
                            } else {
                                pluralStringResource(
                                    item.messagePluralRes,
                                    item.messagePluralQuantity,
                                    item.messagePluralQuantity,
                                )
                            }
                        }
                        item.messageRes != null -> {
                            if (item.messageFormatArgs.isNotEmpty()) {
                                stringResource(item.messageRes, *item.messageFormatArgs.toTypedArray())
                            } else {
                                stringResource(item.messageRes)
                            }
                        }
                        item.message == "You are offline — changes will sync automatically" -> stringResource(R.string.status_offline)
                        item.message == "Back online" -> stringResource(R.string.status_back_online)
                        item.message == "Synced offline changes" -> stringResource(R.string.status_synced_offline)
                        else -> item.message
                    }
                    Text(
                        text = displayMessage,
                        color = animatedContent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val resolvedActionLabel = item.actionLabelRes?.let { stringResource(it) } ?: item.actionLabel
                    if (!resolvedActionLabel.isNullOrBlank() && item.onAction != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(animatedContent.copy(alpha = 0.18f))
                                .clickable(role = Role.Button) { item.onAction.invoke() }
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = resolvedActionLabel,
                                color = animatedContent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (item.kind == AppStatusBarKind.DOWNLOADING || item.kind == AppStatusBarKind.SYNCING) {
                    val progress = item.progress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = animatedContent,
                            trackColor = animatedContent.copy(alpha = 0.25f),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                            color = animatedContent,
                            trackColor = animatedContent.copy(alpha = 0.25f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Backward-compatible alias for [AppStatusBar].
 */
@Composable
fun TopBanner(
    state: TopBannerState,
    modifier: Modifier = Modifier,
) {
    AppStatusBar(state = state, modifier = modifier)
}
