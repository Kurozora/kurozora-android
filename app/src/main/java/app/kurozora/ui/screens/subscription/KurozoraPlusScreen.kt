package app.kurozora.ui.screens.subscription

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import app.kurozora.core.billing.BillingError
import app.kurozora.core.billing.PlusPlan
import app.kurozora.core.billing.PurchaseFlowState
import app.kurozora.core.billing.messageRes
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

private data class PlusSubscriptionTierRowData(
    val title: String,
    val subtitle: String,
    val pricePill: String,
    @param:DrawableRes val artworkRes: Int,
    val isBestValue: Boolean = false,
    val enabled: Boolean = true,
)

private enum class PlusShowcaseKind {
    UNIFIED_LINKING,
    CALENDAR,
    DYNAMIC_THEMES,
    APP_ICONS,
    GET_ANIMATED,
    CHANGE_IDENTITY,
    CHARACTER_LIMIT,
    SUBSCRIBER_BADGE,
    SUPPORT_COMMUNITY,
}

private data class PlusFeatureShowcaseItem(
    val kind: PlusShowcaseKind,
    val title: String,
    val description: String,
    val artworkUrl: String? = null,
)

private data class MiniThemePreviewSpec(
    val label: String,
    val bgPrimary: Color,
    val bgCard: Color,
    val accent: Color,
    val textPrimary: Color,
    val textMuted: Color,
)

private data class SubscriberBadgeSpec(
    val caption: String,
    @param:DrawableRes val drawableRes: Int,
)

/**
 * Responsive column count for the Kurozora+ 10-card visual showcase grid:
 * 1 column on phones (`< 600dp`), 2 columns on tablets (`600–999dp`), 3 columns on desktop (`>= 1000dp`).
 */
internal fun kurozoraPlusGridColumns(maxWidthDp: Float): Int = when {
    maxWidthDp >= 1000f -> 3
    maxWidthDp >= 600f -> 2
    else -> 1
}

/**
 * Faithful Kurozora+ screen (`/kurozora-plus`) matching `https://kurozora.app/kurozora-plus`:
 * 1. Centered Hero Header with static `R.drawable.kurozora_logo`, `KUROZORA+` pill, title & description.
 * 2. Purchase status card and 3 subscription rows (`1 Month`, `6 Months`, `12 Months`) priced by Google Play
 *    through [PurchaseStoreViewModel]; purchases are verified by the backend (docs/play-billing-plan.md).
 * 3. Responsive 10-card visual showcase grid (`BoxWithConstraints`: 1 / 2 / 3 columns) with native
 *    Compose showcases + verified official Kurozora+ imagery.
 * 4. Sync Purchases button, localized auto-renewal disclosure, inline Terms/Privacy routes, and footer.
 */
@Composable
fun KurozoraPlusScreen(
    appState: KurozoraAppState,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()

    val viewModel: PurchaseStoreViewModel = kurozoraViewModel()
    val billing by viewModel.state.collectAsState()
    val syncResult by viewModel.syncResult.collectAsState()
    val locale = currentAppLocale()
    LaunchedEffect(viewModel) { viewModel.loadCatalog() }

    val status = plusPurchaseStatus(billing, appState.isAuthenticated, appState.isCurrentUserSubscribed)
    val isBusy = billing.purchase is PurchaseFlowState.InProgress || billing.purchase is PurchaseFlowState.Verifying
    val canBuy = status == PlusPurchaseStatus.CAN_BUY && !isBusy

    fun buy(pricing: PlusPlanPricing) {
        haptics.confirm()
        when {
            status == PlusPurchaseStatus.SIGN_IN_REQUIRED -> appState.navigate("/sign-in")
            canBuy && pricing.offer != null -> viewModel.buy(context.findActivity(), pricing.offer)
        }
    }

    fun syncPurchases() {
        haptics.confirm()
        if (!appState.isAuthenticated) appState.navigate("/sign-in") else viewModel.syncPurchases()
    }

    @Composable
    fun tierRow(plan: PlusPlan, label: Int, perPeriod: Int, renews: Int, artworkRes: Int): Pair<PlusPlanPricing, PlusSubscriptionTierRowData> {
        val pricing = plusPlanPricing(billing.catalog, plan, locale)
        val subtitle = listOfNotNull(
            pricing.freeTrial?.let { freeTrialText(it) },
            pricing.monthlyPrice?.let { monthly ->
                pricing.savingsPercent?.let { stringResource(R.string.plus_monthly_savings_fmt, monthly, it) }
            },
        ).ifEmpty { listOf(stringResource(renews)) }.joinToString(" · ")
        val pill = when {
            pricing.price != null -> stringResource(perPeriod, pricing.price)
            billing.isCatalogLoading || billing.catalog == null && billing.catalogError == null && status != PlusPurchaseStatus.UNAVAILABLE -> "…"
            else -> stringResource(R.string.purchase_price_unavailable)
        }
        return pricing to PlusSubscriptionTierRowData(
            title = stringResource(R.string.plus_tier_title_fmt, stringResource(label)),
            subtitle = subtitle,
            pricePill = pill,
            artworkRes = artworkRes,
            isBestValue = plan == PlusPlan.YEARLY,
            enabled = (canBuy && pricing.offer != null) || status == PlusPurchaseStatus.SIGN_IN_REQUIRED,
        )
    }

    val tierRows = listOf(
        tierRow(PlusPlan.MONTHLY, R.string.plus_plan_1m, R.string.plus_price_monthly_fmt, R.string.plus_renews_monthly, R.drawable.iap_one_month),
        tierRow(PlusPlan.SIX_MONTHS, R.string.plus_plan_6m, R.string.plus_price_six_months_fmt, R.string.plus_renews_six_months, R.drawable.iap_six_months),
        tierRow(PlusPlan.YEARLY, R.string.plus_plan_12m, R.string.plus_price_yearly_fmt, R.string.plus_renews_yearly, R.drawable.iap_twelve_months),
    )

    PurchaseResultDialog(billing.purchase, onDismiss = viewModel::dismissPurchaseResult)
    syncResult?.let { SyncResultDialog(it, onDismiss = viewModel::dismissSyncResult) }

    val showcaseFeatures = listOf(
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.UNIFIED_LINKING,
            title = stringResource(R.string.plus_feat_linking_title),
            description = stringResource(R.string.plus_feat_linking_desc),
            artworkUrl = "$IAP_IMAGE_BASE/unified_anime_linking.png",
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.CALENDAR,
            title = stringResource(R.string.plus_feat_ical_title),
            description = stringResource(R.string.plus_feat_ical_desc),
            artworkUrl = "$IAP_IMAGE_BASE/reminders.png",
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.DYNAMIC_THEMES,
            title = stringResource(R.string.plus_feat_themes_title),
            description = stringResource(R.string.plus_feat_themes_desc),
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.APP_ICONS,
            title = stringResource(R.string.plus_feat_icons_title),
            description = stringResource(R.string.plus_feat_icons_desc),
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.GET_ANIMATED,
            title = stringResource(R.string.plus_feat_gif_title),
            description = stringResource(R.string.plus_feat_gif_desc),
            artworkUrl = "$IAP_IMAGE_BASE/gifs.png",
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.CHANGE_IDENTITY,
            title = stringResource(R.string.plus_feat_username_title),
            description = stringResource(R.string.plus_feat_username_desc),
            artworkUrl = "$IAP_IMAGE_BASE/username.jpg",
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.CHARACTER_LIMIT,
            title = stringResource(R.string.plus_feat_chars_title),
            description = stringResource(R.string.plus_feat_chars_desc),
            artworkUrl = "$IAP_IMAGE_BASE/character_count_1000.jpg",
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.SUBSCRIBER_BADGE,
            title = stringResource(R.string.plus_feat_badge_title),
            description = stringResource(R.string.plus_feat_badge_desc),
        ),
        PlusFeatureShowcaseItem(
            kind = PlusShowcaseKind.SUPPORT_COMMUNITY,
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
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.tint)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "KUROZORA+",
                        color = colors.btnTintedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                    )
                }
                Text(
                    text = stringResource(R.string.plus_hero_title),
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.plus_hero_desc),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                )
            }

            // Section 2 — Purchase status and the 3 subscription rows priced by Google Play
            PlusStatusSection(
                status = status,
                catalogError = billing.catalogError,
                onRetry = { viewModel.loadCatalog() },
                onManage = {
                    haptics.tap()
                    val url = playSubscriptionsUrl(context.packageName)
                    if (!ExternalLinkUtils.openExternalUrl(context, url)) appState.presentAlert("Google Play", url)
                },
                onSignIn = { appState.navigate("/sign-in") },
            )
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                tierRows.forEach { (pricing, tier) ->
                    PlusSubscriptionTierRow(
                        tier = tier,
                        onClick = { buy(pricing) },
                    )
                }
            }

            // Section 3 — All 10 Official Visual Feature Showcase Cards (BoxWithConstraints Responsive Grid)
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
            ) {
                val cols = kurozoraPlusGridColumns(maxWidth.value)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    showcaseFeatures.chunked(cols).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            rowItems.forEach { feature ->
                                PlusFeatureShowcaseCard(
                                    feature = feature,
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

            // Section 4 — Restore Purchase, Legal Auto-Renewal Disclosure & Inline Legal Links
            PurchaseLegalFooter(
                restoreButtonText = stringResource(R.string.plus_restore_purchase),
                disclaimerText = stringResource(R.string.plus_legal_disclaimer),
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
private fun PlusStatusSection(
    status: PlusPurchaseStatus,
    catalogError: BillingError?,
    onRetry: () -> Unit,
    onManage: () -> Unit,
    onSignIn: () -> Unit,
) {
    when (status) {
        PlusPurchaseStatus.ACTIVE_ON_PLAY -> PurchaseStatusCard(
            title = stringResource(R.string.plus_status_active_title),
            message = stringResource(R.string.plus_status_active_play_message),
            actionLabel = stringResource(R.string.plus_manage_in_play),
            onAction = onManage,
        )
        PlusPurchaseStatus.ACTIVE_ELSEWHERE -> PurchaseStatusCard(
            title = stringResource(R.string.plus_status_active_title),
            message = stringResource(R.string.plus_status_active_elsewhere_message),
        )
        PlusPurchaseStatus.UNAVAILABLE -> PurchaseStatusCard(
            title = null,
            message = stringResource(R.string.billing_error_unavailable),
        )
        PlusPurchaseStatus.SIGN_IN_REQUIRED -> PurchaseStatusCard(
            title = null,
            message = stringResource(R.string.purchase_sign_in_message),
            actionLabel = stringResource(R.string.nav_sign_in),
            onAction = onSignIn,
        )
        PlusPurchaseStatus.OWNED_BY_OTHER_ACCOUNT -> PurchaseStatusCard(
            title = null,
            message = stringResource(R.string.plus_status_other_account_message),
        )
        PlusPurchaseStatus.CAN_BUY -> if (catalogError != null) {
            PurchaseStatusCard(
                title = null,
                message = stringResource(catalogError.messageRes()),
                actionLabel = stringResource(R.string.action_retry),
                onAction = onRetry,
            )
        }
    }
}

@Composable
private fun PlusSubscriptionTierRow(
    tier: PlusSubscriptionTierRowData,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val rowShape = RoundedCornerShape(18.dp)
    val thumbShape = RoundedCornerShape(14.dp)

    val rowBackground = if (tier.isBestValue) {
        Brush.linearGradient(
            listOf(
                colors.tint.copy(alpha = 0.14f),
                colors.bgSecondary,
            ),
        )
    } else {
        Brush.linearGradient(listOf(colors.bgSecondary, colors.bgSecondary))
    }

    val borderColor = if (tier.isBestValue) {
        colors.tint.copy(alpha = 0.55f)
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
        // Left 64x64 rounded official subscription tier artwork (bundled locally)
        Image(
            painter = painterResource(tier.artworkRes),
            contentDescription = tier.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(64.dp)
                .clip(thumbShape)
                .border(1.dp, colors.borderPrimary, thumbShape),
        )

        // Middle title & trial/savings subtitle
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
                text = tier.subtitle,
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Right tinted CTA pill
        Box(
            modifier = Modifier
                .clip(KurozoraDimens.ShapeFull)
                .background(colors.tint)
                .clickable(enabled = tier.enabled) { onClick() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = tier.pricePill,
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
private fun PlusFeatureShowcaseCard(
    feature: PlusFeatureShowcaseItem,
    modifier: Modifier = Modifier,
) {
    PurchaseFeatureCardShell(
        title = feature.title,
        description = feature.description,
        modifier = modifier,
    ) {
        when (feature.kind) {
            PlusShowcaseKind.APP_ICONS -> AppIconsShowcasePreview()
            PlusShowcaseKind.SUBSCRIBER_BADGE -> SubscriberBadgesShowcasePreview()
            PlusShowcaseKind.DYNAMIC_THEMES -> DynamicThemesShowcasePreview()
            else -> RemoteShowcaseArtwork(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                fallbackContent = {
                    when (feature.kind) {
                        PlusShowcaseKind.UNIFIED_LINKING -> UnifiedLinkingFallbackPreview()
                        PlusShowcaseKind.CALENDAR -> CalendarFallbackPreview()
                        PlusShowcaseKind.GET_ANIMATED -> GetAnimatedFallbackPreview()
                        PlusShowcaseKind.CHANGE_IDENTITY -> ChangeIdentityFallbackPreview()
                        PlusShowcaseKind.CHARACTER_LIMIT -> CharacterLimitFallbackPreview(maxChars = 1000, sampleCount = 449)
                        PlusShowcaseKind.SUPPORT_COMMUNITY -> SupportCommunityFallbackPreview()
                        else -> Unit
                    }
                },
            )
        }
    }
}

/**
 * Showcase #4 — Stylish App Icons: Native 4x3 squircle grid using 12 real local `R.drawable.ic_app_*` assets.
 */
@Composable
private fun AppIconsShowcasePreview() {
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
    AppIconsGridShowcasePreview(iconDrawables = appIcons)
}

/**
 * Showcase #9 — Unlock Subscriber Badge: Native dark rounded pill showcase displaying real local
 * `badge_sub_1_month`, `badge_sub_9_months`, and `badge_sub_24_months` drawables.
 */
@Composable
private fun SubscriberBadgesShowcasePreview() {
    val badges = listOf(
        SubscriberBadgeSpec("1M", R.drawable.badge_sub_1_month),
        SubscriberBadgeSpec("9M", R.drawable.badge_sub_9_months),
        SubscriberBadgeSpec("24M", R.drawable.badge_sub_24_months),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF282D3F), Color(0xFF1F2332)),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF141722))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            badges.forEach { badge ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = badge.caption,
                        color = Color(0xFFFFB24D),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )
                    Image(
                        painter = painterResource(badge.drawableRes),
                        contentDescription = badge.caption,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }
        }
    }
}

/**
 * Showcase #3 — Dynamic Themes: Native 3 side-by-side mini Kurozora theme preview cards
 * (`Royal Blue`, `Night OLED`, `Sakura Light`) showing mini headers, accent bars, and cards.
 */
@Composable
private fun DynamicThemesShowcasePreview() {
    val previews = listOf(
        MiniThemePreviewSpec(
            label = "Royal Blue",
            bgPrimary = Color(0xFF112A5C),
            bgCard = Color(0xFF1A3C7E),
            accent = Color(0xFF38BDF8),
            textPrimary = Color(0xFFF0F9FF),
            textMuted = Color(0xFF93C5FD),
        ),
        MiniThemePreviewSpec(
            label = "Night OLED",
            bgPrimary = Color(0xFF0A0B10),
            bgCard = Color(0xFF171A24),
            accent = Color(0xFFFF9300),
            textPrimary = Color(0xFFF3F4F6),
            textMuted = Color(0xFF9CA3AF),
        ),
        MiniThemePreviewSpec(
            label = "Sakura Light",
            bgPrimary = Color(0xFFFFF1F5),
            bgCard = Color(0xFFFFFFFF),
            accent = Color(0xFFEC4899),
            textPrimary = Color(0xFF3F1D2E),
            textMuted = Color(0xFF9D4E74),
        ),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(Color(0xFF1B1F2E))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        previews.forEach { spec ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(spec.bgPrimary)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Mini app bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(28.dp)
                            .clip(CircleShape)
                            .background(spec.textPrimary.copy(alpha = 0.85f)),
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(spec.accent),
                    )
                }
                // Mini accent hero banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(spec.accent.copy(alpha = 0.24f))
                        .border(0.75.dp, spec.accent.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                        .padding(6.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .fillMaxWidth(0.65f)
                            .clip(CircleShape)
                            .background(spec.accent),
                    )
                }
                // Mini content cards
                repeat(2) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .background(spec.bgCard)
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .height(4.dp)
                                .fillMaxWidth(0.72f)
                                .clip(CircleShape)
                                .background(spec.textPrimary.copy(alpha = 0.8f)),
                        )
                        Box(
                            modifier = Modifier
                                .height(3.dp)
                                .fillMaxWidth(0.45f)
                                .clip(CircleShape)
                                .background(spec.textMuted.copy(alpha = 0.7f)),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = spec.label,
                    color = spec.textPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun UnifiedLinkingFallbackPreview() {
    val urls = listOf(
        "mal/anime/21",
        "anidb.net/anime/69",
        "anilist.co/anime/21",
        "imdb.com/title/tt0388629",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1B1F2D))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        urls.forEach { path ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = Color(0xFF4B5563),
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "kurozora.app/$path",
                    color = Color(0xFF1F2937),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = Color(0xFF6B7280),
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF2D3348))
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.plus_showcase_services),
                color = Color(0xFFD1D5DB),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun CalendarFallbackPreview() {
    val days = listOf("21", "22", "23", "24", "25", "26", "27", "28", "29", "30")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF101218))
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                days.take(5).forEach { day ->
                    Text(
                        text = day,
                        color = Color(0xFF9CA3AF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                days.drop(5).forEach { day ->
                    val isSelected = day == "28"
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) Color(0xFFEF4444) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = day,
                            color = if (isSelected) Color.White else Color(0xFFE5E7EB),
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1C202E))
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF9300)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "One Piece · Episode 1001",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.plus_showcase_reminder_title),
                    color = Color(0xFF9CA3AF),
                    fontSize = 10.sp,
                )
            }
            Text(
                text = "1:00 AM",
                color = Color(0xFFD1D5DB),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
