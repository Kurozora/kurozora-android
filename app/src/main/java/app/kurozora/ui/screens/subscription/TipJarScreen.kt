package app.kurozora.ui.screens.subscription

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.alpha
import app.kurozora.core.billing.PurchaseFlowState
import app.kurozora.core.billing.TipTier
import app.kurozora.core.billing.messageRes
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

private data class TipTierRowData(
    val emoji: String,
    val title: String,
    val description: String,
    val price: String,
    val accentStrength: Float = 0f,
    val tier: TipTier,
    val enabled: Boolean = true,
)

private enum class TipJarShowcaseKind {
    APP_ICONS,
    GET_ANIMATED,
    CHANGE_IDENTITY,
    CHARACTER_LIMIT_500,
    PRO_BADGE,
    SUPPORT_COMMUNITY,
}

private data class TipJarFeatureShowcaseItem(
    val kind: TipJarShowcaseKind,
    val title: String,
    val description: String,
    val artworkUrl: String? = null,
)

/**
 * Responsive column count for the Tip Jar 7-card Kurozora Pro showcase grid:
 * 1 column on phones (`< 600dp`), 2 columns on tablets (`600–999dp`), 3 columns on desktop (`>= 1000dp`).
 */
internal fun tipJarGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 1000f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Faithful Tip Jar screen (`/tip-jar`) aligned with `https://kurozora.app/tip-jar` and `KurozoraPlusScreen`:
 * 1. Centered Hero Header with static `R.drawable.kurozora_logo`, Pro supporter badge, title & 3-part story.
 * 2. 7 official horizontal tip tier rows (`Wolf` through `Eternal`) matching Kurozora's consumable tiers.
 * 3. Responsive 7-card Kurozora Pro visual showcase grid (`BoxWithConstraints`: 1 / 2 / 3 columns).
 * 4. Sync Purchases button, localized purchase disclosure, inline Terms/Privacy routes, and global footer.
 *
 * Prices come from Google Play and every tip is verified by the backend before Pro is granted.
 */
@Composable
fun TipJarScreen(
    appState: KurozoraAppState,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()

    val viewModel: PurchaseStoreViewModel = kurozoraViewModel()
    val billing by viewModel.state.collectAsState()
    val syncResult by viewModel.syncResult.collectAsState()
    LaunchedEffect(viewModel) { viewModel.loadCatalog() }

    val isBusy = billing.purchase is PurchaseFlowState.InProgress || billing.purchase is PurchaseFlowState.Verifying
    val canBuy = canBuyTips(billing, appState.isAuthenticated) && !isBusy
    val loadingPrice = billing.catalog == null && billing.catalogError == null && billing.isAvailable != false
    val unavailablePrice = stringResource(R.string.purchase_price_unavailable)

    fun buy(tier: TipTier) {
        haptics.confirm()
        if (!appState.isAuthenticated) {
            appState.navigate("/sign-in")
            return
        }
        val offer = tipPrice(billing.catalog, tier)?.first ?: return
        if (canBuy) viewModel.buy(context.findActivity(), offer)
    }

    fun priceOf(tier: TipTier): String =
        tipPrice(billing.catalog, tier)?.second ?: if (loadingPrice) "…" else unavailablePrice

    fun enabled(tier: TipTier): Boolean =
        !appState.isAuthenticated || (canBuy && tipPrice(billing.catalog, tier) != null)

    fun syncPurchases() {
        haptics.confirm()
        if (!appState.isAuthenticated) appState.navigate("/sign-in") else viewModel.syncPurchases()
    }

    PurchaseResultDialog(billing.purchase, onDismiss = viewModel::dismissPurchaseResult)
    syncResult?.let { SyncResultDialog(it, onDismiss = viewModel::dismissSyncResult) }

    val tips = listOf(
        TipTierRowData(
            emoji = "🐺",
            title = stringResource(R.string.tip_tier_wolf_title),
            description = stringResource(R.string.tip_tier_wolf_desc),
            price = priceOf(TipTier.WOLF),
            tier = TipTier.WOLF,
            enabled = enabled(TipTier.WOLF),
        ),
        TipTierRowData(
            emoji = "🐯",
            title = stringResource(R.string.tip_tier_tiger_title),
            description = stringResource(R.string.tip_tier_tiger_desc),
            price = priceOf(TipTier.TIGER),
            tier = TipTier.TIGER,
            enabled = enabled(TipTier.TIGER),
        ),
        TipTierRowData(
            emoji = "👺",
            title = stringResource(R.string.tip_tier_demon_title),
            description = stringResource(R.string.tip_tier_demon_desc),
            price = priceOf(TipTier.DEMON),
            tier = TipTier.DEMON,
            enabled = enabled(TipTier.DEMON),
        ),
        TipTierRowData(
            emoji = "🐲",
            title = stringResource(R.string.tip_tier_dragon_title),
            description = stringResource(R.string.tip_tier_dragon_desc),
            price = priceOf(TipTier.DRAGON),
            tier = TipTier.DRAGON,
            enabled = enabled(TipTier.DRAGON),
        ),
        TipTierRowData(
            emoji = "🙏",
            title = stringResource(R.string.tip_tier_god_title),
            description = stringResource(R.string.tip_tier_god_desc),
            price = priceOf(TipTier.GOD),
            tier = TipTier.GOD,
            enabled = enabled(TipTier.GOD),
            accentStrength = 0.08f,
        ),
        TipTierRowData(
            emoji = "👽",
            title = stringResource(R.string.tip_tier_extraterrestrial_title),
            description = stringResource(R.string.tip_tier_extraterrestrial_desc),
            price = priceOf(TipTier.EXTRATERRESTRIAL),
            tier = TipTier.EXTRATERRESTRIAL,
            enabled = enabled(TipTier.EXTRATERRESTRIAL),
            accentStrength = 0.12f,
        ),
        TipTierRowData(
            emoji = "♾️",
            title = stringResource(R.string.tip_tier_eternal_title),
            description = stringResource(R.string.tip_tier_eternal_desc),
            price = priceOf(TipTier.ETERNAL),
            tier = TipTier.ETERNAL,
            enabled = enabled(TipTier.ETERNAL),
            accentStrength = 0.16f,
        ),
    )

    val appIcons = listOf(
        R.drawable.ic_app_default,
        R.drawable.ic_app_kurozora_orange,
        R.drawable.ic_app_kurozora_coral,
        R.drawable.ic_app_kurozora_yellow,
        R.drawable.ic_app_kurozora_green,
        R.drawable.ic_app_kurozora_blue,
        R.drawable.ic_app_amethyst,
        R.drawable.ic_app_sakura,
        R.drawable.ic_app_ruby,
        R.drawable.ic_app_sapphire,
        R.drawable.ic_app_emerald,
        R.drawable.ic_app_pink_lemonade,
    )

    val proShowcaseFeatures = listOf(
        TipJarFeatureShowcaseItem(
            kind = TipJarShowcaseKind.APP_ICONS,
            title = stringResource(R.string.plus_feat_icons_title),
            description = stringResource(R.string.plus_feat_icons_desc),
        ),
        TipJarFeatureShowcaseItem(
            kind = TipJarShowcaseKind.GET_ANIMATED,
            title = stringResource(R.string.plus_feat_gif_title),
            description = stringResource(R.string.plus_feat_gif_desc),
            artworkUrl = "$IAP_IMAGE_BASE/gifs.png",
        ),
        TipJarFeatureShowcaseItem(
            kind = TipJarShowcaseKind.CHANGE_IDENTITY,
            title = stringResource(R.string.plus_feat_username_title),
            description = stringResource(R.string.plus_feat_username_desc),
            artworkUrl = "$IAP_IMAGE_BASE/username.jpg",
        ),
        TipJarFeatureShowcaseItem(
            kind = TipJarShowcaseKind.CHARACTER_LIMIT_500,
            title = stringResource(R.string.tip_jar_feat_chars_title),
            description = stringResource(R.string.tip_jar_feat_chars_desc),
            artworkUrl = "$IAP_IMAGE_BASE/character_count_500.jpg",
        ),
        TipJarFeatureShowcaseItem(
            kind = TipJarShowcaseKind.PRO_BADGE,
            title = stringResource(R.string.tip_jar_feat_pro_badge_title),
            description = stringResource(R.string.tip_jar_feat_pro_badge_desc),
            artworkUrl = "$IAP_IMAGE_BASE/pro_badge.jpg",
        ),
        TipJarFeatureShowcaseItem(
            kind = TipJarShowcaseKind.SUPPORT_COMMUNITY,
            title = stringResource(R.string.plus_feat_support_title),
            description = stringResource(R.string.plus_feat_support_desc),
            artworkUrl = "$IAP_IMAGE_BASE/support.jpg",
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Section 1 — Centered Hero Header (max-w-2xl reading width)
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.kurozora_logo),
                    contentDescription = "Kurozora",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(52.dp),
                )

                val isAlreadyPro = appState.isCurrentUserPro
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(
                            if (isAlreadyPro) colors.tint else colors.tint.copy(alpha = 0.16f),
                        )
                        .border(
                            width = 1.dp,
                            color = colors.tint.copy(alpha = if (isAlreadyPro) 0.9f else 0.4f),
                            shape = KurozoraDimens.ShapeFull,
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            if (isAlreadyPro) R.drawable.ic_badge_pro else R.drawable.ic_badge_early_supporter,
                        ),
                        contentDescription = null,
                        tint = if (isAlreadyPro) colors.btnTintedText else colors.tint,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isAlreadyPro) R.string.tip_jar_pro_active_badge else R.string.tip_jar_pro_unlock_badge,
                        ),
                        color = if (isAlreadyPro) colors.btnTintedText else colors.tint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )
                }

                Text(
                    text = stringResource(R.string.tip_jar_title),
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center,
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.tip_jar_story_team),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.tip_jar_story_support),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.tip_jar_story_unlock_pro),
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Section 2 — Purchase status and the 7 tip rows priced by Google Play
            when {
                billing.isAvailable == false -> PurchaseStatusCard(
                    title = null,
                    message = stringResource(R.string.billing_error_unavailable),
                )
                !appState.isAuthenticated -> PurchaseStatusCard(
                    title = null,
                    message = stringResource(R.string.purchase_sign_in_message),
                    actionLabel = stringResource(R.string.nav_sign_in),
                    onAction = { appState.navigate("/sign-in") },
                )
                billing.catalogError != null -> PurchaseStatusCard(
                    title = null,
                    message = stringResource(billing.catalogError!!.messageRes()),
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = { viewModel.loadCatalog() },
                )
            }
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                tips.forEach { tier ->
                    TipTierRow(
                        tier = tier,
                        onClick = { buy(tier.tier) },
                    )
                }
            }

            // Section 3 — Kurozora Pro 7-Card Visual Feature Showcase Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.tip_jar_pro_features_title),
                        color = colors.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.tip_jar_pro_features_subtitle),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val cols = tipJarGridColumns(maxWidth.value)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        proShowcaseFeatures.chunked(cols).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                rowItems.forEach { feature ->
                                    TipJarFeatureShowcaseCard(
                                        feature = feature,
                                        appIcons = appIcons,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size < cols) {
                                    repeat(cols - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 4 — Restore Purchase, Legal Disclosure & Inline Legal Links
            PurchaseLegalFooter(
                restoreButtonText = stringResource(R.string.plus_restore_purchase),
                disclaimerText = stringResource(R.string.tip_jar_legal_disclaimer),
                termsLabel = stringResource(R.string.settings_about_terms_of_use),
                andLabel = stringResource(R.string.plus_legal_and),
                privacyLabel = stringResource(R.string.settings_about_privacy_policy),
                onRestoreClick = { syncPurchases() },
                onTermsClick = {
                    haptics.tap()
                    appState.navigate("/legal/terms-of-use")
                },
                onPrivacyClick = {
                    haptics.tap()
                    appState.navigate("/legal/privacy-policy")
                },
            )
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { title, url ->
                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                    appState.presentAlert("Unable to Open $title", "No app was found to open:\n$url")
                }
            },
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
private fun TipTierRow(
    tier: TipTierRowData,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val rowShape = RoundedCornerShape(18.dp)
    val badgeShape = RoundedCornerShape(14.dp)

    val rowBackground = if (tier.accentStrength > 0f) {
        Brush.linearGradient(
            listOf(
                colors.tint.copy(alpha = tier.accentStrength),
                colors.bgSecondary,
            ),
        )
    } else {
        Brush.linearGradient(listOf(colors.bgSecondary, colors.bgSecondary))
    }

    val borderColor = if (tier.accentStrength > 0f) {
        colors.tint.copy(alpha = (tier.accentStrength * 3f).coerceAtMost(0.55f))
    } else {
        colors.borderPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (tier.enabled) 1f else 0.55f)
            .clip(rowShape)
            .background(rowBackground)
            .border(1.dp, borderColor, rowShape)
            .clickable(enabled = tier.enabled) { onClick() }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left 64x64 rounded-square emoji badge matching kurozora.app/tip-jar
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(badgeShape)
                .background(
                    if (tier.accentStrength > 0f) {
                        colors.tint.copy(alpha = 0.16f)
                    } else {
                        colors.bgPrimary.copy(alpha = 0.65f)
                    },
                )
                .border(1.dp, borderColor, badgeShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = tier.emoji,
                fontSize = 32.sp,
            )
        }

        // Middle tier title & disaster-level description
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = tier.title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tier.description,
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Right high-contrast tinted price CTA pill
        Box(
            modifier = Modifier
                .clip(KurozoraDimens.ShapeFull)
                .background(colors.tint)
                .clickable(enabled = tier.enabled) { onClick() }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = tier.price,
                color = colors.btnTintedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TipJarFeatureShowcaseCard(
    feature: TipJarFeatureShowcaseItem,
    appIcons: List<Int>,
    modifier: Modifier = Modifier,
) {
    PurchaseFeatureCardShell(
        title = feature.title,
        description = feature.description,
        modifier = modifier,
    ) {
        when (feature.kind) {
            TipJarShowcaseKind.APP_ICONS -> AppIconsGridShowcasePreview(iconDrawables = appIcons)
            TipJarShowcaseKind.PRO_BADGE -> RemoteShowcaseArtwork(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                fallbackContent = { ProBadgeShowcasePreview() },
            )
            TipJarShowcaseKind.GET_ANIMATED -> RemoteShowcaseArtwork(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                fallbackContent = { GetAnimatedFallbackPreview() },
            )
            TipJarShowcaseKind.CHANGE_IDENTITY -> RemoteShowcaseArtwork(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                fallbackContent = { ChangeIdentityFallbackPreview() },
            )
            TipJarShowcaseKind.CHARACTER_LIMIT_500 -> RemoteShowcaseArtwork(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                fallbackContent = { CharacterLimitFallbackPreview(maxChars = 500, sampleCount = 342) },
            )
            TipJarShowcaseKind.SUPPORT_COMMUNITY -> RemoteShowcaseArtwork(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                fallbackContent = { SupportCommunityFallbackPreview() },
            )
        }
    }
}
