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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalResources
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

private data class TipTierItem(
    val emoji: String,
    val title: String,
    val price: String,
    val description: String,
)

/**
 * `TipJarScreen` (`/tip-jar`) with warm gradient supporter hero banner and
 * responsive multi-column grid of Tip Tier cards (`2 cols` phone, `3 cols` tablet, `4 cols` desktop).
 */
@Composable
fun TipJarScreen(
    appState: KurozoraAppState,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()

    val tips = listOf(
        TipTierItem("🐺", stringResource(R.string.tip_tier_wolf_title), "$0.99", stringResource(R.string.tip_tier_wolf_desc)),
        TipTierItem("🐯", stringResource(R.string.tip_tier_tiger_title), "$2.99", stringResource(R.string.tip_tier_tiger_desc)),
        TipTierItem("🦁", stringResource(R.string.tip_tier_lion_title), "$4.99", stringResource(R.string.tip_tier_lion_desc)),
        TipTierItem("🐻", stringResource(R.string.tip_tier_bear_title), "$9.99", stringResource(R.string.tip_tier_bear_desc)),
        TipTierItem("🦖", stringResource(R.string.tip_tier_trex_title), "$19.99", stringResource(R.string.tip_tier_trex_desc)),
        TipTierItem("🐋", stringResource(R.string.tip_tier_whale_title), "$49.99", stringResource(R.string.tip_tier_whale_desc)),
        TipTierItem("🐉", stringResource(R.string.tip_tier_dragon_title), "$99.99", stringResource(R.string.tip_tier_dragon_desc)),
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Warm Gradient Supporter Hero Banner
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.Shape2Xl)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                colors.tint.copy(alpha = 0.22f),
                                colors.bgSecondary,
                            ),
                        ),
                    )
                    .border(1.dp, colors.tint.copy(alpha = 0.32f), KurozoraDimens.Shape2Xl)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.kurozora_logo),
                        contentDescription = "Kurozora",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(48.dp),
                    )
                    Row(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(colors.tint.copy(alpha = 0.18f))
                            .border(1.dp, colors.tint.copy(alpha = 0.4f), KurozoraDimens.ShapeFull)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_badge_early_supporter),
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.tip_jar_pro_unlock_badge),
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.tip_jar_title),
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = stringResource(R.string.tip_jar_desc),
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }

            Text(
                text = stringResource(R.string.tip_jar_choose_tier),
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )

            // Responsive Grid of Tip Tier Cards (2 cols phone, 3 cols tablet, 4 cols desktop)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val columns = when {
                    maxWidth >= 900.dp -> 4
                    maxWidth >= 600.dp -> 3
                    else -> 2
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    tips.chunked(columns).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { tier ->
                                TipTierCard(
                                    tier = tier,
                                    onTipClick = {
                                        haptics.confirm()
                                        if (!appState.isAuthenticated) {
                                            appState.navigate("/sign-in")
                                        } else if (!ExternalLinkUtils.openExternalUrl(context, "https://kurozora.app/tip-jar")) {
                                            appState.presentAlert(
                                                resources.getString(R.string.tip_jar_title),
                                                "https://kurozora.app/tip-jar",
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowItems.size < columns) {
                                repeat(columns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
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
private fun TipTierCard(
    tier: TipTierItem,
    onTipClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable { onTipClick() }
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(colors.tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = tier.emoji,
                fontSize = 24.sp,
            )
        }
        Text(
            text = tier.title,
            color = colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = tier.description,
            color = colors.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeLg)
                .background(colors.tint)
                .clickable { onTipClick() }
                .padding(vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.tip_jar_btn, tier.price),
                color = colors.btnTintedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
