package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatNumber
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraDimens
import coil3.compose.AsyncImage
import java.util.Locale

/**
 * `AppThemeCard` displaying a Kurozora Theme Store theme (live `AppTheme` metadata,
 * real screenshot previews when available, version/downloads badges, color role swatches,
 * and working Apply / Using action).
 */
@Composable
fun AppThemeCard(
    theme: KurozoraColorTokens,
    isActive: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    version: String? = null,
    downloadCount: Int? = null,
    screenshotUrls: List<String> = emptyList(),
    isApplying: Boolean = false,
) {
    val locale = currentAppLocale()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.Shape2Xl)
            .background(
                Brush.verticalGradient(
                    listOf(theme.bgPrimary, theme.bgSecondary)
                )
            )
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) theme.tint else theme.borderPrimary,
                shape = KurozoraDimens.Shape2Xl
            )
            .clickable(enabled = !isApplying) { onSelect() }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = theme.name,
                        color = theme.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!version.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(theme.bgTertiary.copy(alpha = 0.7f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (version.startsWith("v", ignoreCase = true)) version else "v$version",
                                color = theme.textPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (theme.isPremium) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = stringResource(R.string.theme_store_premium),
                            tint = theme.tint,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (downloadCount != null && downloadCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = theme.tint,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = formatDownloads(downloadCount, locale),
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Text(
                            text = if (theme.descriptionRes != 0) stringResource(theme.descriptionRes) else theme.description,
                            color = theme.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .background(if (isActive) theme.bgTertiary else theme.tint)
                    .clickable(enabled = !isApplying) { onSelect() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isApplying) {
                    CircularProgressIndicator(
                        color = theme.btnTintedText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Text(
                        text = if (isActive) stringResource(R.string.theme_store_using) else stringResource(R.string.action_apply).uppercase(locale),
                        color = if (isActive) theme.textPrimary else theme.btnTintedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Live Theme Store Screenshot Previews (when returned by API)
        val visibleShots = screenshotUrls.filter { it.isNotBlank() }.take(3)
        if (visibleShots.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                visibleShots.forEach { shotUrl ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(156.dp)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(theme.bgPrimary)
                            .border(1.dp, theme.borderPrimary, KurozoraDimens.ShapeLg)
                    ) {
                        AsyncImage(
                            model = shotUrl,
                            contentDescription = "${theme.name} preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Color Role Swatches Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                theme.tint to "Tint",
                theme.bgPrimary to "Primary",
                theme.bgSecondary to "Secondary",
                theme.bgTertiary to "Tertiary",
                theme.textPrimary to "Text"
            ).forEach { (swatchColor, label) ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(1.dp, theme.borderPrimary, CircleShape)
                    )
                    Text(
                        text = label,
                        color = theme.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatDownloads(count: Int, locale: Locale = Locale.getDefault()): String = when {
    count >= 1_000_000 -> String.format(locale, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(locale, "%.1fK", count / 1_000.0)
    else -> formatNumber(count, locale)
}
