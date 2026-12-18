package app.kurozora.ui.components.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import app.kurozora.ui.components.KurozoraPosterArtwork
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.show.cast.Cast

/**
 * `CastCard` rendering directly from `kurozorakit.data.models.show.cast.Cast`.
 * Iconic `kurozora-android` 3-column split lockup:
 * Voice Actor portrait left ↔ Names middle (`weight(1f)`: VA top-start / Character bottom-end) ↔ Character portrait right.
 */
@Composable
fun CastCard(
    cast: Cast,
    onCharacterClick: () -> Unit,
    onPersonClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    val person = cast.relationships.people.data.firstOrNull()
    val character = cast.relationships.characters.data.firstOrNull()

    val personName = person?.attributes?.fullName?.ifBlank { "Unknown VA" } ?: "Unknown VA"
    val personColor = parseHexColor(person?.attributes?.profile?.backgroundColor, Color(0xFF7C3AED))
    val personUrl = person?.attributes?.profile.usableImageUrl()

    val characterName = character?.attributes?.name?.ifBlank { "Character" } ?: "Character"
    val characterColor = parseHexColor(character?.attributes?.profile?.backgroundColor, Color(0xFF2563EB))
    val characterUrl = character?.attributes?.profile.usableImageUrl()

    BoxWithConstraints(
        modifier = modifier
            .width(336.dp)
            .padding(vertical = 4.dp)
    ) {
        val portraitWidth = (maxWidth * 0.25f).coerceIn(66.dp, 96.dp)
        val portraitHeight = portraitWidth * 1.4f
        val spacerWidth = if (maxWidth < 310.dp) 8.dp else 10.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(portraitHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Left Voice Actor Portrait (adaptive 5:7 aspect ratio)
            KurozoraPosterArtwork(
                title = personName,
                posterUrl = personUrl,
                primaryColor = personColor,
                secondaryColor = Color(0xFF0F172A),
                accentColor = colors.tint,
                cornerRadius = 8.dp,
                fallbackRes = R.drawable.placeholder_person_poster,
                focalX = person?.attributes?.profile?.focalX,
                focalY = person?.attributes?.profile?.focalY,
                modifier = Modifier
                    .width(portraitWidth)
                    .height(portraitHeight)
                    .clickable(enabled = person != null, onClick = onPersonClick)
            )

            Spacer(modifier = Modifier.width(spacerWidth))

            // 2. Center Column (VA Top-Start ↔ Character Bottom-End)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top-Start: Voice Actor
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = person != null, onClick = onPersonClick),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = personName,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        lineHeight = 19.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                    cast.attributes.language?.takeIf { it.isNotBlank() }?.let { lang ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = lang,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Bottom-End: Character
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = character != null, onClick = onCharacterClick),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = characterName,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        lineHeight = 19.sp,
                        overflow = TextOverflow.Ellipsis
                    )
                    cast.attributes.role.name.takeIf { it.isNotBlank() }?.let { role ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = role,
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(spacerWidth))

            // 3. Right Character Portrait (adaptive 5:7 aspect ratio)
            KurozoraPosterArtwork(
                title = characterName,
                posterUrl = characterUrl,
                primaryColor = characterColor,
                secondaryColor = Color(0xFF0F172A),
                accentColor = colors.tint,
                cornerRadius = 8.dp,
                fallbackRes = R.drawable.placeholder_person_poster,
                focalX = character?.attributes?.profile?.focalX,
                focalY = character?.attributes?.profile?.focalY,
                modifier = Modifier
                    .width(portraitWidth)
                    .height(portraitHeight)
                    .clickable(enabled = character != null, onClick = onCharacterClick)
            )
        }
    }
}
