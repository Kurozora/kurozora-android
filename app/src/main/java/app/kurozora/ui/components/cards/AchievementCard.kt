package app.kurozora.ui.components.cards

import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.models.user.achievement.Achievement

/**
 * `AchievementCard` rendering directly from `kurozorakit.data.models.user.achievement.Achievement`,
 * matching `kurozora-android`'s `140×216dp` locked/unlocked badge card.
 */
@Composable
fun AchievementCard(
    achievement: Achievement,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val attrs = achievement.attributes
    val isAchieved = attrs.achievedAt != null
    val accent = parseHexColor(attrs.symbol?.backgroundColor, colors.tint)
    val symbolUrl = attrs.symbol.usableImageUrl()
    val achievedDate = remember(attrs.achievedAt) { formatDisplayDate(attrs.achievedAt) }
    var symbolLoadFailed by remember(symbolUrl) { mutableStateOf(false) }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                colors.tint.copy(alpha = 0.16f)
            } else {
                colors.bgSecondary.copy(alpha = 0.65f)
            }
        ),
        border = if (isSelected) BorderStroke(1.5.dp, colors.tint) else null,
        modifier = modifier
            .width(140.dp)
            .height(216.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .alpha(if (isAchieved) 1f else 0.3f)
                        .background(accent.copy(alpha = 0.2f))
                        .border(0.5.dp, colors.borderPrimary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!symbolUrl.isNullOrBlank() && !symbolLoadFailed) {
                        AsyncImage(
                            model = symbolUrl,
                            contentDescription = attrs.name,
                            contentScale = ContentScale.Crop,
                            onError = { symbolLoadFailed = true },
                            onSuccess = { symbolLoadFailed = false },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = attrs.name,
                            tint = accent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                if (!isAchieved) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = stringResource(R.string.achievement_locked),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = attrs.name.ifBlank { "Achievement" },
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
            )

            if (attrs.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = attrs.description,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.sp,
                )
            }

            if (isAchieved && !achievedDate.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = achievedDate,
                    color = colors.tint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
