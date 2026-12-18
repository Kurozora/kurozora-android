package app.kurozora.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.models.media.Media
import java.util.Locale
import kotlin.math.roundToInt

/**
 * RTL-invariant focal-point [Alignment] matching `kurozora-web` `Media::getFocalPointCoordinates`.
 * Centers the focal coordinate `(focalX, focalY)` inside the container and clamps the overflow
 * so no empty edges ever appear, without mirroring horizontally in RTL locales.
 */
class FocalPointAlignment(
    val focalX: Float,
    val focalY: Float,
) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        val clampedX = focalX.coerceIn(0f, 1f)
        val clampedY = focalY.coerceIn(0f, 1f)
        val x = if (size.width > space.width) {
            ((space.width / 2f) - (clampedX * size.width)).roundToInt()
                .coerceIn(space.width - size.width, 0)
        } else {
            ((space.width - size.width) / 2f).roundToInt()
        }
        val y = if (size.height > space.height) {
            ((space.height / 2f) - (clampedY * size.height)).roundToInt()
                .coerceIn(space.height - size.height, 0)
        } else {
            ((space.height - size.height) / 2f).roundToInt()
        }
        return IntOffset(x, y)
    }

    override fun equals(other: Any?): Boolean =
        other is FocalPointAlignment && focalX == other.focalX && focalY == other.focalY

    override fun hashCode(): Int = 31 * focalX.hashCode() + focalY.hashCode()
}

fun focalPointAlignment(focalX: Double?, focalY: Double?): Alignment {
    if (focalX == null && focalY == null) return Alignment.Center
    val x = (focalX ?: 0.5).toFloat().coerceIn(0f, 1f)
    val y = (focalY ?: 0.5).toFloat().coerceIn(0f, 1f)
    return FocalPointAlignment(x, y)
}

fun focalPointAlignment(media: Media?): Alignment =
    focalPointAlignment(media?.focalX, media?.focalY)

/**
 * Clean, borderless-first poster artwork matching `kurozora-android`'s crisp poster presentation:
 * - Edge-to-edge `AsyncImage` (`ContentScale.Crop`) with official Kurozora placeholder fallback
 * - Subtle `0.5.dp` hairline border so dark covers never bleed into dark backgrounds
 * - Authentic 3D book-spine lighting drawn OVER the artwork when [isBookCover] is true (Manga/Literature)
 */
@Composable
fun KurozoraPosterArtwork(
    title: String,
    posterUrl: String?,
    primaryColor: Color,
    secondaryColor: Color = Color(0xFF141824),
    accentColor: Color = Color(0xFFFF9300),
    isBookCover: Boolean = false,
    cornerRadius: Dp = 8.dp,
    @DrawableRes fallbackRes: Int = R.drawable.placeholder_anime_poster,
    modifier: Modifier = Modifier,
    focalX: Double? = null,
    focalY: Double? = null,
) {
    val colors = LocalKurozoraColors.current
    val shape = if (isBookCover) {
        RoundedCornerShape(
            topStart = 3.dp,
            bottomStart = 3.dp,
            topEnd = cornerRadius,
            bottomEnd = cornerRadius
        )
    } else {
        RoundedCornerShape(cornerRadius)
    }
    val fallbackPainter = painterResource(fallbackRes)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(colors = listOf(primaryColor, secondaryColor)))
            .border(0.5.dp, colors.borderPrimary, shape),
        contentAlignment = Alignment.Center
    ) {
        if (!posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = title,
                error = fallbackPainter,
                fallback = fallbackPainter,
                alignment = focalPointAlignment(focalX, focalY),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = fallbackPainter,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Authentic 3D book-spine lighting drawn OVER the cover image for Manga / Light Novels
        if (isBookCover) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.00f to Color.White.copy(alpha = 0.28f),
                        0.025f to Color.Black.copy(alpha = 0.36f),
                        0.055f to Color.White.copy(alpha = 0.22f),
                        0.095f to Color.Black.copy(alpha = 0.12f),
                        0.13f to Color.Transparent,
                        0.96f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.22f)
                    ),
                    size = Size(w, h)
                )
            }
        }
    }
}

/**
 * Clean landscape banner artwork with official Kurozora banner placeholder fallback and subtle hairline framing.
 */
@Composable
fun KurozoraBannerArtwork(
    title: String,
    bannerUrl: String?,
    primaryColor: Color,
    secondaryColor: Color = Color(0xFF141824),
    cornerRadius: Dp = 12.dp,
    showHairlineBorder: Boolean = true,
    @DrawableRes fallbackRes: Int = R.drawable.placeholder_anime_banner,
    modifier: Modifier = Modifier,
    focalX: Double? = null,
    focalY: Double? = null,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val fallbackPainter = painterResource(fallbackRes)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(colors = listOf(primaryColor, secondaryColor)))
            .then(
                if (showHairlineBorder) Modifier.border(0.5.dp, colors.borderPrimary, shape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!bannerUrl.isNullOrBlank()) {
            AsyncImage(
                model = bannerUrl,
                contentDescription = title,
                error = fallbackPainter,
                fallback = fallbackPainter,
                alignment = focalPointAlignment(focalX, focalY),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = fallbackPainter,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Crisp 5-star rating row using Material filled [Icons.Filled.Star], [Icons.AutoMirrored.Filled.StarHalf],
 * and outlined [Icons.Outlined.StarOutline] icons with optional numeric score (`4.6`).
 */
@Composable
fun KurozoraStarRating(
    score: Double,
    modifier: Modifier = Modifier,
    showNumeric: Boolean = true,
    starSize: Dp = 14.dp,
    activeColor: Color = LocalKurozoraColors.current.tint,
    inactiveColor: Color = LocalKurozoraColors.current.textSecondary.copy(alpha = 0.45f),
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showNumeric) {
            Text(
                text = String.format(Locale.US, "%.1f", score),
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            for (i in 1..5) {
                val (icon, tint) = when {
                    score >= i - 0.2 -> Icons.Filled.Star to activeColor
                    score >= i - 0.7 -> Icons.AutoMirrored.Filled.StarHalf to activeColor
                    else -> Icons.Outlined.StarOutline to inactiveColor
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(starSize)
                )
            }
        }
    }
}

/**
 * Compact translucent dark rating pill (`★ 4.6`) overlaid cleanly at the top-end corner of posters & game covers.
 */
@Composable
fun KurozoraPosterRatingBadge(
    score: Double,
    modifier: Modifier = Modifier,
) {
    if (score <= 0.0) return
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.74f))
            .border(0.5.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Star,
            contentDescription = null,
            tint = colors.tint,
            modifier = Modifier.size(11.dp)
        )
        Text(
            text = String.format(Locale.US, "%.1f", score),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Compact inline rating chip (`★ 4.6`) for horizontal lockups where a full 5-star row would crowd the action pill.
 */
@Composable
fun KurozoraCompactRatingLabel(
    score: Double,
    modifier: Modifier = Modifier,
    textColor: Color = LocalKurozoraColors.current.textSecondary,
) {
    val colors = LocalKurozoraColors.current
    if (score <= 0.0) return
    Row(
        modifier = modifier,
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
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Sleek 30dp pill button for Upcoming `Big` cards toggling `"Set Reminder"` / `"Reminded"`.
 */
@Composable
fun KurozoraReminderPillButton(
    isReminded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(50.dp)
    Row(
        modifier = modifier
            .height(30.dp)
            .widthIn(min = 104.dp)
            .clip(shape)
            .background(if (isReminded) colors.tint.copy(alpha = 0.92f) else colors.tint)
            .clickable(onClick = onClick)
            .padding(PaddingValues(horizontal = 14.dp, vertical = 4.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = if (isReminded) Icons.Filled.Check else Icons.Filled.Notifications,
            contentDescription = null,
            tint = colors.btnTintedText,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = if (isReminded) "Reminded" else "Set Reminder",
            color = colors.btnTintedText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean circular portrait artwork for Users, Characters, and People matching `kurozora-android`'s borderless
 * portrait lockups, with official placeholder fallback and a subtle `0.5.dp` hairline ring.
 */
@Composable
fun KurozoraCircularPortrait(
    name: String,
    imageUrl: String?,
    primaryColor: Color,
    size: Dp,
    @DrawableRes fallbackRes: Int = R.drawable.placeholder_user_profile,
    modifier: Modifier = Modifier,
    focalX: Double? = null,
    focalY: Double? = null,
) {
    val colors = LocalKurozoraColors.current
    val fallbackPainter = painterResource(fallbackRes)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.verticalGradient(colors = listOf(primaryColor, Color(0xFF0F172A))))
            .border(0.5.dp, colors.borderPrimary, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = name,
                error = fallbackPainter,
                fallback = fallbackPainter,
                alignment = focalPointAlignment(focalX, focalY),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Image(
                painter = fallbackPainter,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
