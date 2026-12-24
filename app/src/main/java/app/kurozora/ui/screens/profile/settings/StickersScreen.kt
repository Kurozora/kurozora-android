package app.kurozora.ui.screens.profile.settings

import androidx.annotation.StringRes
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.stickers.KuroChanStickerCatalog
import app.kurozora.core.stickers.WhatsAppStickerInstaller
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.model.StickerItem
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * Kuro-chan Stickers screen (`/stickers` and `/stickers/whatsapp`).
 *
 * Displays official messaging app actions (WhatsApp native Android sticker pack provider,
 * Telegram, and Signal) and the full 24-sticker Kuro-chan WebP preview grid with tap-to-preview
 * and native sticker sharing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StickersScreen(
    appState: KurozoraAppState,
    autoInstallWhatsApp: Boolean = false,
    viewModel: SettingsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    val whatsAppNotInstalledTitle = stringResource(R.string.stickers_whatsapp_not_installed_title)
    val whatsAppNotInstalledMessage = stringResource(R.string.stickers_whatsapp_not_installed_message)
    val whatsAppInstallFailedTitle = stringResource(R.string.stickers_whatsapp_install_failed_title)
    val whatsAppInstallFailedMessage = stringResource(R.string.stickers_whatsapp_install_failed_message)
    val shareTitle = stringResource(R.string.stickers_share)
    val shareFailedMessage = stringResource(R.string.stickers_share_failed)

    var isWhatsAppAdded by remember {
        mutableStateOf(WhatsAppStickerInstaller.isWhitelistedInAnyWhatsApp(context))
    }
    var selectedSticker by remember { mutableStateOf<StickerItem?>(null) }

    val whatsAppLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        isWhatsAppAdded = WhatsAppStickerInstaller.isWhitelistedInAnyWhatsApp(context)
        if (result.resultCode == Activity.RESULT_CANCELED) {
            val validationError = result.data?.getStringExtra(WhatsAppStickerInstaller.EXTRA_VALIDATION_ERROR)
            if (!validationError.isNullOrBlank()) {
                appState.presentAlert(
                    whatsAppInstallFailedTitle,
                    "$whatsAppInstallFailedMessage ($validationError)",
                )
            }
        }
    }

    val launchWhatsAppInstall: () -> Unit = remember(context) {
        {
            val intent = WhatsAppStickerInstaller.buildAddStickerPackIntent(context)
            if (intent == null) {
                appState.presentAlert(whatsAppNotInstalledTitle, whatsAppNotInstalledMessage)
            } else {
                runCatching {
                    AndroidAppIconManager.suppressNextBackgroundApply()
                    whatsAppLauncher.launch(intent)
                }.onFailure {
                    appState.presentAlert(whatsAppInstallFailedTitle, whatsAppInstallFailedMessage)
                }
            }
        }
    }

    // Handle `kurozora://stickers/whatsapp` deep link parity with iOS & kurozora.app/stickers.
    var didTriggerAutoInstall by remember { mutableStateOf(false) }
    LaunchedEffect(autoInstallWhatsApp) {
        if (autoInstallWhatsApp && !didTriggerAutoInstall) {
            didTriggerAutoInstall = true
            launchWhatsAppInstall()
        }
    }

    val stickers = state.stickers.ifEmpty { KuroChanStickerCatalog.stickers }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.settings_stickers),
                    color = colors.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.stickers_subtitle),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.stickers_add_heading),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MessagingAppStickerCard(
                        appName = "WhatsApp",
                        iconRes = R.drawable.ic_sticker_whatsapp,
                        badgeText = if (isWhatsAppAdded) stringResource(R.string.stickers_whatsapp_added) else null,
                        onClick = launchWhatsAppInstall,
                    )
                    MessagingAppStickerCard(
                        appName = "Telegram",
                        iconRes = R.drawable.ic_sticker_telegram,
                        badgeText = null,
                        onClick = {
                            if (!ExternalLinkUtils.openExternalUrl(context, KuroChanStickerCatalog.TELEGRAM_STICKER_URL)) {
                                appState.presentAlert("Telegram", KuroChanStickerCatalog.TELEGRAM_STICKER_URL)
                            }
                        },
                    )
                    MessagingAppStickerCard(
                        appName = "Signal",
                        iconRes = R.drawable.ic_sticker_signal,
                        badgeText = null,
                        onClick = {
                            if (!ExternalLinkUtils.openExternalUrl(context, KuroChanStickerCatalog.SIGNAL_STICKER_URL)) {
                                appState.presentAlert("Signal", KuroChanStickerCatalog.SIGNAL_STICKER_URL)
                            }
                        },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.stickers_preview_count, stickers.size),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.stickers_tap_hint),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                stickers.forEach { sticker ->
                    StickerPreviewTile(
                        sticker = sticker,
                        onClick = { selectedSticker = sticker },
                    )
                }
            }
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { title, url ->
                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                    appState.presentAlert(title, url)
                }
            },
        )
        Spacer(modifier = Modifier.height(80.dp))
    }

    selectedSticker?.let { sticker ->
        StickerDetailDialog(
            sticker = sticker,
            onDismiss = { selectedSticker = null },
            onShare = {
                val ok = WhatsAppStickerInstaller.shareSticker(context, sticker, shareTitle)
                if (!ok) {
                    appState.presentAlert(shareTitle, shareFailedMessage)
                }
            },
        )
    }
}

@Composable
private fun MessagingAppStickerCard(
    appName: String,
    @DrawableRes iconRes: Int,
    badgeText: String?,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = Modifier
            .width(116.dp)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = appName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(56.dp)
                .clip(KurozoraDimens.ShapeLg),
        )
        Text(
            text = appName,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (badgeText != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = badgeText,
                    color = colors.tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StickerPreviewTile(
    sticker: StickerItem,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val assetUri = remember(sticker.fileName) {
        KuroChanStickerCatalog.coilAssetUriFor(sticker.fileName)
    }

    Column(
        modifier = Modifier
            .width(112.dp)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(assetUri)
                .crossfade(true)
                .build(),
            contentDescription = sticker.accessibilityText,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(84.dp),
        )
        Text(
            text = sticker.emojiTags,
            color = colors.textSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StickerDetailDialog(
    sticker: StickerItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val assetUri = remember(sticker.fileName) {
        KuroChanStickerCatalog.coilAssetUriFor(sticker.fileName)
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = localizedStickerTitle(sticker),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.bgTertiary),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(assetUri)
                    .crossfade(true)
                    .build(),
                contentDescription = sticker.accessibilityText,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(200.dp),
            )

            Text(
                text = sticker.emojiTags,
                color = colors.textPrimary,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
            )

            Text(
                text = sticker.accessibilityText,
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.tint)
                    .clickable(onClick = onShare)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        tint = colors.btnTintedText,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.stickers_share),
                        color = colors.btnTintedText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Kuro-chan sticker names in the app language; the catalog keeps English names for the pack metadata. */
@Composable
internal fun localizedStickerTitle(sticker: StickerItem): String {
    val res = stickerTitleRes(sticker.id)
    return if (res != 0) stringResource(res) else sticker.title
}

@StringRes
internal fun stickerTitleRes(id: String): Int = when (id) {
    "heart" -> R.string.sticker_title_heart
    "angry" -> R.string.sticker_title_angry
    "confused" -> R.string.sticker_title_confused
    "embarrassed" -> R.string.sticker_title_embarrassed
    "excited" -> R.string.sticker_title_excited
    "facepalm" -> R.string.sticker_title_facepalm
    "flop" -> R.string.sticker_title_flop
    "good-morning" -> R.string.sticker_title_good_morning
    "good-night" -> R.string.sticker_title_good_night
    "hehe" -> R.string.sticker_title_hehe
    "holding-back-tears" -> R.string.sticker_title_holding_back_tears
    "kawaii" -> R.string.sticker_title_kawaii
    "meow" -> R.string.sticker_title_meow
    "pout" -> R.string.sticker_title_pout
    "salute" -> R.string.sticker_title_salute
    "shock" -> R.string.sticker_title_shock
    "shrug" -> R.string.sticker_title_shrug
    "sob" -> R.string.sticker_title_sob
    "tada" -> R.string.sticker_title_tada
    "tehe" -> R.string.sticker_title_tehe
    "thinking" -> R.string.sticker_title_thinking
    "thirsty" -> R.string.sticker_title_thirsty
    "thumbs-up" -> R.string.sticker_title_thumbs_up
    "wow" -> R.string.sticker_title_wow
    else -> 0
}
