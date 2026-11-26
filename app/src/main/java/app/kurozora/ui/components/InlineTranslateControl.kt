package app.kurozora.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.translation.OnDeviceTranslationManager
import app.kurozora.core.translation.languageDisplayName
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import java.util.Locale

/** Target ISO-639-1 language code for on-device translation (provided at app root in [app.kurozora.ui.screens.main.MainScreen]). */
val LocalTranslationTargetLanguage = staticCompositionLocalOf { "en" }

/** Whether on-device translation language models should only be downloaded over Wi-Fi. */
val LocalTranslationWifiOnly = staticCompositionLocalOf { false }

/** Optional root [TopBannerState] used to mirror first-time ML Kit model downloads in [AppStatusBar]. */
val LocalTopBannerState = staticCompositionLocalOf<TopBannerState?> { null }

/**
 * Finite state machine for an X / Twitter-style inline translation control.
 */
sealed interface InlineTranslationPhase {
    data object Idle : InlineTranslationPhase
    data object DownloadingModel : InlineTranslationPhase
    data object Translating : InlineTranslationPhase
    data class Translated(val text: String) : InlineTranslationPhase
    data object Error : InlineTranslationPhase
}

/**
 * Pure JVM-testable state holder powering [rememberInlineTranslation] and [InlineTranslateActionRow].
 *
 * - Runs on-device language identification via [OnDeviceTranslationManager.detectSourceLanguageIfTranslatable]
 *   and exposes [shouldShowControl] ONLY when the detected language differs from the active app
 *   language and is supported by ML Kit.
 * - Checks the 0ms session LRU translation cache before initiating translation or showing any
 *   download indicator.
 * - Guarantees clean `onModelDownloadStatus(false)` cleanup in `finally` on completion, error,
 *   or cancellation.
 */
@Stable
class InlineTranslationStateHolder(
    private val translationManager: OnDeviceTranslationManager?,
) {
    var sourceLanguageCode: String? by mutableStateOf(null)
        private set

    var phase: InlineTranslationPhase by mutableStateOf(InlineTranslationPhase.Idle)
        private set

    val shouldShowControl: Boolean
        get() = sourceLanguageCode != null

    fun displayedText(originalText: String): String =
        (phase as? InlineTranslationPhase.Translated)?.text ?: originalText

    suspend fun detect(
        originalText: String,
        targetLanguageCode: String,
    ) {
        phase = InlineTranslationPhase.Idle
        sourceLanguageCode = null
        val manager = translationManager ?: return
        if (originalText.isBlank()) return
        sourceLanguageCode = manager.detectSourceLanguageIfTranslatable(
            rawText = originalText,
            targetAppLangCode = targetLanguageCode,
        )
    }

    suspend fun translate(
        originalText: String,
        targetLanguageCode: String,
        wifiOnly: Boolean,
        onModelDownloadStatus: (Boolean) -> Unit = {},
    ) {
        val manager = translationManager ?: return
        val srcLang = sourceLanguageCode ?: return
        if (phase == InlineTranslationPhase.DownloadingModel || phase == InlineTranslationPhase.Translating) {
            return
        }

        val cached = manager.getCachedTranslation(
            text = originalText,
            sourceLang = srcLang,
            targetLang = targetLanguageCode,
        )
        if (cached != null) {
            phase = InlineTranslationPhase.Translated(cached)
            return
        }

        phase = InlineTranslationPhase.Translating
        var notifiedDownloading = false
        var emittedDownloadFalse = false
        try {
            val result = manager.translate(
                text = originalText,
                sourceLang = srcLang,
                targetLang = targetLanguageCode,
                wifiOnly = wifiOnly,
                onDownloadingChanged = { downloading ->
                    if (downloading) {
                        notifiedDownloading = true
                        phase = InlineTranslationPhase.DownloadingModel
                        onModelDownloadStatus(true)
                    } else {
                        if (phase == InlineTranslationPhase.DownloadingModel) {
                            phase = InlineTranslationPhase.Translating
                        }
                        if (notifiedDownloading) {
                            notifiedDownloading = false
                            emittedDownloadFalse = true
                            onModelDownloadStatus(false)
                        }
                    }
                },
            )
            phase = result.fold(
                onSuccess = { translated -> InlineTranslationPhase.Translated(translated) },
                onFailure = { InlineTranslationPhase.Error },
            )
        } catch (ce: CancellationException) {
            phase = InlineTranslationPhase.Idle
            throw ce
        } catch (_: Throwable) {
            phase = InlineTranslationPhase.Error
        } finally {
            if (notifiedDownloading || (phase == InlineTranslationPhase.Error && !emittedDownloadFalse)) {
                notifiedDownloading = false
                emittedDownloadFalse = true
                onModelDownloadStatus(false)
            }
        }
    }

    fun showOriginal() {
        phase = InlineTranslationPhase.Idle
    }
}

/**
 * Safely updates [TopBannerState] for an ML Kit model download without ever overwriting or
 * dismissing an active [AppStatusBarKind.OFFLINE] banner.
 */
internal fun applyTranslationModelDownloadBanner(
    topBannerState: TopBannerState?,
    downloading: Boolean,
    bannerMessage: String,
    ownedDownloadBanner: Boolean,
): Boolean {
    if (topBannerState == null) return false
    return if (downloading) {
        if (topBannerState.activeItem.value?.kind != AppStatusBarKind.OFFLINE) {
            topBannerState.showDownloading(bannerMessage)
            true
        } else {
            ownedDownloadBanner
        }
    } else {
        if (ownedDownloadBanner && topBannerState.activeItem.value?.kind == AppStatusBarKind.DOWNLOADING) {
            topBannerState.dismiss()
        }
        false
    }
}

/**
 * UI controller binding an [InlineTranslationStateHolder] to a specific piece of user-generated text.
 */
@Stable
class InlineTranslationController internal constructor(
    private val holder: InlineTranslationStateHolder,
    private val originalText: String,
    val sourceLanguageDisplayName: String,
    val onTranslate: () -> Unit,
    val onShowOriginal: () -> Unit,
) {
    val phase: InlineTranslationPhase
        get() = holder.phase

    val sourceLanguageCode: String?
        get() = holder.sourceLanguageCode

    val shouldShowControl: Boolean
        get() = holder.shouldShowControl

    val displayedText: String
        get() = holder.displayedText(originalText)
}

/**
 * Remembers an X / Twitter-style inline translation controller for [originalText].
 *
 * Automatically detects the source language whenever [originalText] or [LocalTranslationTargetLanguage]
 * changes, uses [OnDeviceTranslationManager] safely via Koin (returning a no-op controller in
 * previews/tests without Koin), and mirrors first-time ML Kit model downloads into [AppStatusBar].
 */
@Composable
fun rememberInlineTranslation(
    originalText: String,
): InlineTranslationController {
    val targetLang = LocalTranslationTargetLanguage.current
    val wifiOnly = LocalTranslationWifiOnly.current
    val topBannerState = LocalTopBannerState.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()

    val translationManager = remember {
        runCatching { GlobalContext.getOrNull()?.get<OnDeviceTranslationManager>() }.getOrNull()
    }
    val holder = remember(translationManager) {
        InlineTranslationStateHolder(translationManager)
    }

    val activeLocale = remember(configuration) {
        configuration.locales.takeIf { !it.isEmpty }?.get(0) ?: Locale.getDefault()
    }
    val sourceDisplayName = remember(holder.sourceLanguageCode, activeLocale) {
        holder.sourceLanguageCode?.let { languageDisplayName(it, activeLocale) }.orEmpty()
    }
    val downloadingBannerMsg = if (sourceDisplayName.isNotEmpty()) {
        stringResource(R.string.status_downloading_translation_model, sourceDisplayName)
    } else {
        stringResource(R.string.translate_translating)
    }

    val latestOriginalText = rememberUpdatedState(originalText)
    val latestTargetLang = rememberUpdatedState(targetLang)
    val latestWifiOnly = rememberUpdatedState(wifiOnly)
    val latestTopBannerState = rememberUpdatedState(topBannerState)
    val latestDownloadingBannerMsg = rememberUpdatedState(downloadingBannerMsg)

    var translateJob by remember(holder) { mutableStateOf<Job?>(null) }
    var ownsDownloadBanner by remember(holder) { mutableStateOf(false) }

    LaunchedEffect(originalText, targetLang, holder) {
        translateJob?.cancel()
        translateJob = null
        ownsDownloadBanner = applyTranslationModelDownloadBanner(
            topBannerState = latestTopBannerState.value,
            downloading = false,
            bannerMessage = "",
            ownedDownloadBanner = ownsDownloadBanner,
        )
        holder.detect(
            originalText = originalText,
            targetLanguageCode = targetLang,
        )
    }

    DisposableEffect(holder) {
        onDispose {
            translateJob?.cancel()
            translateJob = null
            ownsDownloadBanner = applyTranslationModelDownloadBanner(
                topBannerState = latestTopBannerState.value,
                downloading = false,
                bannerMessage = "",
                ownedDownloadBanner = ownsDownloadBanner,
            )
        }
    }

    val onTranslate = remember(holder, scope) {
        {
            translateJob?.cancel()
            translateJob = scope.launch {
                holder.translate(
                    originalText = latestOriginalText.value,
                    targetLanguageCode = latestTargetLang.value,
                    wifiOnly = latestWifiOnly.value,
                    onModelDownloadStatus = { downloading ->
                        ownsDownloadBanner = applyTranslationModelDownloadBanner(
                            topBannerState = latestTopBannerState.value,
                            downloading = downloading,
                            bannerMessage = latestDownloadingBannerMsg.value,
                            ownedDownloadBanner = ownsDownloadBanner,
                        )
                    },
                )
            }
        }
    }

    val onShowOriginal = remember(holder) {
        {
            translateJob?.cancel()
            translateJob = null
            ownsDownloadBanner = applyTranslationModelDownloadBanner(
                topBannerState = latestTopBannerState.value,
                downloading = false,
                bannerMessage = "",
                ownedDownloadBanner = ownsDownloadBanner,
            )
            holder.showOriginal()
        }
    }

    return InlineTranslationController(
        holder = holder,
        originalText = originalText,
        sourceLanguageDisplayName = sourceDisplayName,
        onTranslate = onTranslate,
        onShowOriginal = onShowOriginal,
    )
}

/**
 * Subtle X / Twitter-style inline translation trigger & status row.
 *
 * Emits zero layout when [InlineTranslationController.shouldShowControl] is `false`.
 */
@Composable
fun InlineTranslateActionRow(
    controller: InlineTranslationController,
    @StringRes translateLabelRes: Int,
    modifier: Modifier = Modifier,
) {
    if (!controller.shouldShowControl) return

    val colors = LocalKurozoraColors.current
    val touchShape = RoundedCornerShape(4.dp)

    when (controller.phase) {
        InlineTranslationPhase.Idle -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = modifier
                    .clip(touchShape)
                    .clickable(role = Role.Button, onClick = controller.onTranslate)
                    .padding(vertical = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(translateLabelRes),
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        InlineTranslationPhase.DownloadingModel -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = modifier.padding(vertical = 2.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.6.dp,
                    color = colors.tint,
                )
                Text(
                    text = stringResource(
                        R.string.translate_downloading_model,
                        controller.sourceLanguageDisplayName,
                    ),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        InlineTranslationPhase.Translating -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = modifier.padding(vertical = 2.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.6.dp,
                    color = colors.tint,
                )
                Text(
                    text = stringResource(R.string.translate_translating),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        is InlineTranslationPhase.Translated -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = modifier.padding(vertical = 2.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.translate_translated_from,
                        controller.sourceLanguageDisplayName,
                    ),
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = "·",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                )
                Text(
                    text = stringResource(R.string.translate_show_original),
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(touchShape)
                        .clickable(role = Role.Button, onClick = controller.onShowOriginal)
                        .padding(horizontal = 2.dp),
                )
            }
        }

        InlineTranslationPhase.Error -> {
            Text(
                text = stringResource(R.string.translate_unavailable_retry),
                color = colors.tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
                    .clip(touchShape)
                    .clickable(role = Role.Button, onClick = controller.onTranslate)
                    .padding(vertical = 2.dp),
            )
        }
    }
}
