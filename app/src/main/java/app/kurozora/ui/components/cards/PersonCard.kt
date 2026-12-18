package app.kurozora.ui.components.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.person.Person

/**
 * `PersonCard` rendering directly from `kurozorakit.data.models.person.Person`.
 * - Default (`compactRow = false`): borderless `96.dp` circular portrait matching `kurozora-android`.
 *   Displays [subtitle] ONLY when explicitly provided (e.g., Staff role).
 * - Compact Row (`compactRow = true`): horizontal row with `56.dp` circular portrait for ranked lists (`Charts`).
 */
@Composable
fun PersonCard(
    person: Person,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    compactRow: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val attrs = person.attributes
    val avatarColor = parseHexColor(attrs.profile?.backgroundColor, Color(0xFF7C3AED))
    val imageUrl = attrs.profile.usableImageUrl()
    val displayName = attrs.fullName.ifBlank { "Unknown" }

    if (compactRow) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KurozoraCircularPortrait(
                name = displayName,
                imageUrl = imageUrl,
                primaryColor = avatarColor,
                size = 56.dp,
                fallbackRes = R.drawable.placeholder_person_poster,
                focalX = attrs.profile?.focalX,
                focalY = attrs.profile?.focalY,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayName,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .width(116.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val portraitSize = minOf(maxWidth, 96.dp)
                KurozoraCircularPortrait(
                    name = displayName,
                    imageUrl = imageUrl,
                    primaryColor = avatarColor,
                    size = portraitSize,
                    fallbackRes = R.drawable.placeholder_person_poster,
                    focalX = attrs.profile?.focalX,
                    focalY = attrs.profile?.focalY,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = displayName,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                lineHeight = 17.sp,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
