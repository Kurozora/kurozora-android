package app.kurozora.ui.components.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.UserBadgeShelf
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.user.User

/**
 * `UserCard` rendering directly from `kurozorakit.data.models.user.User`
 * using `kurozora-android`'s clean transparent row layout (`48.dp` avatar, online indicator,
 * role/verified micro-badges, follower count, optional bio, and optional trailing action pill).
 */
@Composable
fun UserCard(
    user: User,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    actionIsDestructive: Boolean = false,
    actionIsSecondary: Boolean = false,
    onActionClick: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    val attrs = user.attributes
    val displayName = attrs.username.ifBlank { attrs.slug.ifBlank { "Kurozora Member" } }
    val avatarColor = parseHexColor(attrs.profile?.backgroundColor, colors.tint)
    val avatarUrl = attrs.profile.usableImageUrl()
    val isOnline = attrs.activityStatus.equals("Online", ignoreCase = true)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.size(48.dp)) {
            KurozoraCircularPortrait(
                name = displayName,
                imageUrl = avatarUrl,
                primaryColor = avatarColor,
                size = 48.dp,
                focalX = attrs.profile?.focalX,
                focalY = attrs.profile?.focalY,
            )
            if (isOnline) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(colors.successGreen)
                        .border(2.dp, colors.bgPrimary, CircleShape)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = displayName,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                UserBadgeShelf(
                    user = attrs,
                    iconSize = 16.dp,
                    interactive = true,
                )
            }

            val handlePart = attrs.slug.takeIf { it.isNotBlank() }?.let { "@$it · " }.orEmpty()
            Text(
                text = "${handlePart}${formatNumber(attrs.followerCount)} followers",
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!attrs.biography.isNullOrBlank()) {
                Text(
                    text = attrs.biography.orEmpty().trim(),
                    color = colors.textSecondary.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            val pillShape = RoundedCornerShape(50.dp)
            val containerColor = when {
                actionIsDestructive -> colors.dangerRed
                actionIsSecondary -> colors.bgSecondary
                else -> colors.tint
            }
            val labelColor = when {
                actionIsDestructive -> Color.White
                actionIsSecondary -> colors.textPrimary
                else -> colors.btnTintedText
            }
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(pillShape)
                    .background(containerColor)
                    .then(
                        if (actionIsSecondary) Modifier.border(1.dp, colors.borderPrimary, pillShape)
                        else Modifier
                    )
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    color = labelColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
