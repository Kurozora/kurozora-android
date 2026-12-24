package app.kurozora.ui.components.cards

import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.season.Season
import java.util.Locale

/**
 * `SeasonCard` rendering directly from `kurozorakit.data.models.season.Season`.
 * Transparent horizontal lockup matching `kurozora-android`: left `3:4` poster + right title & 3-row info table.
 */
@Composable
fun SeasonCard(
    season: Season,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPosterClick: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val attrs = season.attributes
    val posterColor = parseHexColor(attrs.poster?.backgroundColor, Color(0xFF1D4ED8))
    val accentColor = parseHexColor(attrs.poster?.textColor1, Color(0xFFFF9300))
    val posterUrl = attrs.poster.usableImageUrl()
    val premiere = formatDisplayDate(attrs.startedAt ?: attrs.firstAired) ?: "TBA"

    Row(
        modifier = modifier
            .width(300.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left ~3:4 Poster
        KurozoraPosterArtwork(
            title = attrs.title.ifBlank { "Season ${attrs.number}" },
            posterUrl = posterUrl,
            primaryColor = posterColor,
            secondaryColor = Color(0xFF0F172A),
            accentColor = accentColor,
            cornerRadius = 8.dp,
            modifier = Modifier
                .width(112.dp)
                .height(152.dp)
                .then(
                    if (onPosterClick != null && !posterUrl.isNullOrBlank()) {
                        Modifier.clickable(onClick = onPosterClick)
                    } else {
                        Modifier
                    }
                )
        )

        Spacer(modifier = Modifier.width(14.dp))

        // Right Content Column (Title Top + 3-Row Info Table Bottom)
        Column(
            modifier = Modifier
                .weight(1f)
                .height(152.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Block
            Column {
                Text(
                    text = stringResource(R.string.season_card_number, attrs.number),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = attrs.title.ifBlank { "Season ${attrs.number}" },
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    lineHeight = 21.sp,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom Block: 3-Row Info Table
            Column {
                SeasonInfoRow(
                    label = stringResource(R.string.season_card_premiere),
                    value = premiere
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    thickness = 1.dp,
                    color = colors.borderPrimary
                )
                SeasonInfoRow(
                    label = stringResource(R.string.detail_info_episodes),
                    value = "${attrs.episodeCount}"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    thickness = 1.dp,
                    color = colors.borderPrimary
                )
                SeasonScoreRow(
                    label = stringResource(R.string.season_card_score),
                    score = attrs.ratingAverage
                )
            }
        }
    }
}

@Composable
private fun SeasonInfoRow(
    label: String,
    value: String,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SeasonScoreRow(
    label: String,
    score: Double,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
        if (score > 0.0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = String.format(Locale.US, "%.1f", score),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } else {
            Text(
                text = "—",
                color = colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
