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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade

private const val KUROZORA_PLUS_URL = "https://kurozora.app/kurozora-plus"
private const val IAP_IMAGE_BASE = "https://kurozora.app/images/static/in-app_purchases"

private data class PlusSubscriptionTierRowData(
    val title: String,
    val subtitle: String,
    val pricePill: String,
    val artworkUrl: String,
    val fallbackLabel: String,
    val fallbackGradient: List<Color>,
    val isBestValue: Boolean = false,
)

private enum class PlusShowcaseKind {
    UNIFIED_LINKING,
    CALENDAR,
    DYNAMIC_THEMES,
    APP_ICONS,
    STARTUP_CHIMES,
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
 * 2. 3 official horizontal subscription tier rows (`1 Month`, `6 Months`, `12 Months`).
 * 3. Responsive 10-card visual showcase grid (`BoxWithConstraints`: 1 / 2 / 3 columns) with native
 *    Compose showcases + verified official Kurozora+ imagery.
 * 4. Restore Purchase button, localized auto-renewal disclosure, inline Terms/Privacy routes, and footer.
 */
@Composable
fun KurozoraPlusScreen(
    appState: KurozoraAppState,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()

    fun openPlusSubscription() {
        haptics.confirm()
        if (!appState.isAuthenticated) {
            appState.navigate("/sign-in")
        } else if (!ExternalLinkUtils.openExternalUrl(context, KUROZORA_PLUS_URL)) {
            appState.presentAlert("Kurozora+", KUROZORA_PLUS_URL)
        }
    }

    val tierRows = listOf(
        PlusSubscriptionTierRowData(
            title = stringResource(R.string.plus_tier_title_fmt, stringResource(R.string.plus_plan_1m)),
            subtitle = stringResource(R.string.plus_badge_1m),
            pricePill = "$3.99/1m",
            artworkUrl = "$IAP_IMAGE_BASE/one_month.jpg",
            fallbackLabel = "1M",
            fallbackGradient = listOf(Color(0xFF3B82F6), Color(0xFF1E3A8A)),
        ),
        PlusSubscriptionTierRowData(
            title = stringResource(R.string.plus_tier_title_fmt, stringResource(R.string.plus_plan_6m)),
            subtitle = stringResource(R.string.plus_badge_6m),
            pricePill = "$10.99/6m",
            artworkUrl = "$IAP_IMAGE_BASE/six_months.jpg",
            fallbackLabel = "6M",
            fallbackGradient = listOf(Color(0xFFEC4899), Color(0xFF7E22CE)),
        ),
        PlusSubscriptionTierRowData(
            title = stringResource(R.string.plus_tier_title_fmt, stringResource(R.string.plus_plan_12m)),
            subtitle = stringResource(R.string.plus_badge_12m),
            pricePill = "$17.99/1y",
            artworkUrl = "$IAP_IMAGE_BASE/twelve_months.jpg",
            fallbackLabel = "1Y",
            fallbackGradient = listOf(Color(0xFFFF9300), Color(0xFFEA580C)),
            isBestValue = true,
        ),
    )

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
            kind = PlusShowcaseKind.STARTUP_CHIMES,
            title = stringResource(R.string.plus_feat_chimes_title),
            description = stringResource(R.string.plus_feat_chimes_desc),
            artworkUrl = "$IAP_IMAGE_BASE/chimes.jpg",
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

            // Section 2 — 3 Official Horizontal Subscription Tier Rows (x-purchase.button-row style)
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                tierRows.forEach { tier ->
                    PlusSubscriptionTierRow(
                        tier = tier,
                        onClick = { openPlusSubscription() },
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

            // Section 4 — Restore Purchase, Legal Disclaimer & Inline Legal Links
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.tint)
                        .clickable { openPlusSubscription() }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.plus_restore_purchase).uppercase(),
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = stringResource(R.string.plus_legal_disclaimer),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_terms_of_use),
                        color = colors.tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                haptics.tap()
                                appState.navigate("/legal/terms-of-use")
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    Text(
                        text = stringResource(R.string.plus_legal_and),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                    Text(
                        text = stringResource(R.string.settings_about_privacy_policy),
                        color = colors.tint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                haptics.tap()
                                appState.navigate("/legal/privacy-policy")
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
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
private fun PlusSubscriptionTierRow(
    tier: PlusSubscriptionTierRowData,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val rowShape = RoundedCornerShape(18.dp)
    val thumbShape = RoundedCornerShape(14.dp)
    var thumbLoaded by remember(tier.artworkUrl) { mutableStateOf(false) }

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
            .clip(rowShape)
            .background(rowBackground)
            .border(1.dp, borderColor, rowShape)
            .clickable { onClick() }
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left 64x64 rounded artwork with rich gradient + duration fallback
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(thumbShape)
                .background(Brush.linearGradient(tier.fallbackGradient))
                .border(1.dp, colors.borderPrimary, thumbShape),
            contentAlignment = Alignment.Center,
        ) {
            if (!thumbLoaded) {
                Text(
                    text = tier.fallbackLabel,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp,
                )
            }
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(tier.artworkUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = tier.title,
                contentScale = ContentScale.Crop,
                onSuccess = { thumbLoaded = true },
                onError = { thumbLoaded = false },
                modifier = Modifier.fillMaxSize(),
            )
        }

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
                .clickable { onClick() }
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
    val colors = LocalKurozoraColors.current
    val cardShape = RoundedCornerShape(24.dp)

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, cardShape),
    ) {
        // Top Visual Showcase Box (180dp)
        when (feature.kind) {
            PlusShowcaseKind.APP_ICONS -> AppIconsShowcasePreview()
            PlusShowcaseKind.SUBSCRIBER_BADGE -> SubscriberBadgesShowcasePreview()
            PlusShowcaseKind.DYNAMIC_THEMES -> DynamicThemesShowcasePreview()
            else -> RemoteArtworkWithNativeFallback(
                artworkUrl = feature.artworkUrl.orEmpty(),
                contentDescription = feature.title,
                kind = feature.kind,
            )
        }

        // Bottom Copy (centered bold title + centered description)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = feature.title,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = feature.description,
                color = colors.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun RemoteArtworkWithNativeFallback(
    artworkUrl: String,
    contentDescription: String,
    kind: PlusShowcaseKind,
) {
    val context = LocalContext.current
    var imageLoaded by remember(artworkUrl) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(Color(0xFF1F2433)),
    ) {
        if (!imageLoaded) {
            when (kind) {
                PlusShowcaseKind.UNIFIED_LINKING -> UnifiedLinkingFallbackPreview()
                PlusShowcaseKind.CALENDAR -> CalendarFallbackPreview()
                PlusShowcaseKind.STARTUP_CHIMES -> StartupChimesFallbackPreview()
                PlusShowcaseKind.GET_ANIMATED -> GetAnimatedFallbackPreview()
                PlusShowcaseKind.CHANGE_IDENTITY -> ChangeIdentityFallbackPreview()
                PlusShowcaseKind.CHARACTER_LIMIT -> CharacterLimitFallbackPreview()
                PlusShowcaseKind.SUPPORT_COMMUNITY -> SupportCommunityFallbackPreview()
                else -> Unit
            }
        }
        if (artworkUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier.fillMaxSize(),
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A1E2B), Color(0xFF282E42)),
                ),
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            appIcons.chunked(4).forEach { rowIcons ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rowIcons.forEach { iconRes ->
                        Image(
                            painter = painterResource(iconRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(KurozoraDimens.ShapeSquircle26)
                                .border(
                                    width = 0.75.dp,
                                    color = Color.White.copy(alpha = 0.16f),
                                    shape = KurozoraDimens.ShapeSquircle26,
                                ),
                        )
                    }
                }
            }
        }
    }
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
                text = "Unify 12 different services seamlessly",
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
                    text = "New Episode Reminder",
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

@Composable
private fun StartupChimesFallbackPreview() {
    val chimes = listOf("Ryoiki Tenkai", "Tutturu~", "Upupupu...", "Yare Yare Daze")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2B3144))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        chimes.forEach { chime ->
            val selected = chime == "Tutturu~"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) Color(0xFF39415A) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = null,
                    tint = Color(0xFFFF9300),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = chime,
                    color = Color(0xFFEEEEEE),
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color(0xFFFF9300),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GetAnimatedFallbackPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2B3144)),
    ) {
        // GIF Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFCBD5E1), Color(0xFFE2E8F0)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "GIF",
                color = Color(0xFF334155),
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.5.sp,
            )
        }
        // Profile info row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF94A3B8))
                    .border(2.dp, Color(0xFF2B3144), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "GIF",
                    color = Color(0xFF1E293B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Kirito",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "@kirito · Animated Profile",
                    color = Color(0xFFAFAFAF),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFFF9300))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Edit",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ChangeIdentityFallbackPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF262B3C))
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF353B50))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "USERNAME",
                color = Color(0xFFAFAFAF),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF2B3144))
                    .border(1.dp, Color(0xFFFF9300).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = "no_longer_kirito",
                    color = Color(0xFFEEEEEE),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun CharacterLimitFallbackPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF262B3C))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF353B50))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.kurozora_logo),
                        contentDescription = null,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape),
                    )
                    Text(
                        text = "Kirito",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(Color(0xFFFF9300).copy(alpha = 0.22f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "449 / 1000",
                        color = Color(0xFFFFB24D),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                text = "My anime theories are way too wild for 280 characters — now there is plenty of room for full episode breakdowns!",
                color = Color(0xFFE5E7EB),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SupportCommunityFallbackPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF3B2A54), Color(0xFF6B2D5C), Color(0xFFB45309)),
                ),
            )
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.kurozora_logo),
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                )
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFF472B6),
                    modifier = Modifier.size(30.dp),
                )
            }
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .background(Color.White.copy(alpha = 0.92f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Thank You!",
                    color = Color(0xFF1F2937),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}
