package app.kurozora.ui.components.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.models.recap.Recap
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * `RecapCard` rendering directly from `kurozorakit.data.models.recap.Recap`,
 * matching `kurozora-android`'s iconic square watermark card (`'26`, `Re:CAP`, `K` emblem, uppercase period).
 */
@Composable
fun RecapCard(
    recap: Recap,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val attrs = recap.attributes
    val locale = currentAppLocale()
    val yearInReviewLabel = stringResource(R.string.recap_year_in_review)
    val bg1 = parseHexColor(attrs.backgroundColor1, Color(0xFFFF9300))
    val bg2 = parseHexColor(attrs.backgroundColor2, Color(0xFFDB2777))
    val periodLabel = remember(attrs.month, attrs.year, locale, yearInReviewLabel) {
        if (attrs.month in 1..12) {
            runCatching {
                Month.of(attrs.month).getDisplayName(TextStyle.FULL, locale).uppercase(locale)
            }.getOrDefault(attrs.month.toString())
        } else {
            yearInReviewLabel
        }
    }

    RecapCardLayout(
        year = attrs.year,
        periodLabel = periodLabel,
        headerLabel = "Re:CAP",
        bgColor1 = bg1,
        bgColor2 = bg2,
        artworkUrl = attrs.artwork.usableImageUrl(),
        contentDescription = attrs.description ?: "Re:CAP ${attrs.year}",
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * Backward-compatible overload accepting year, optional month label, subtitle, and accent color.
 */
@Composable
fun RecapCard(
    year: Int,
    month: String? = null,
    subtitle: String = "Re:CAP",
    accentColor: Color = Color(0xFFFF9300),
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val yearInReviewLabel = stringResource(R.string.recap_year_in_review)
    RecapCardLayout(
        year = year,
        periodLabel = month?.takeIf { it.isNotBlank() }?.uppercase(locale) ?: yearInReviewLabel,
        headerLabel = subtitle.ifBlank { "Re:CAP" },
        bgColor1 = colors.bgSecondary,
        bgColor2 = accentColor,
        artworkUrl = null,
        contentDescription = "$subtitle $year",
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun RecapCardLayout(
    year: Int,
    periodLabel: String,
    headerLabel: String,
    bgColor1: Color,
    bgColor2: Color,
    artworkUrl: String?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(16.dp)
    val yearSuffix = remember(year) {
        val mod = if (year > 0) year % 100 else 0
        String.format(Locale.US, "%02d", mod)
    }
    var artworkFailed by remember(artworkUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .width(220.dp)
            .aspectRatio(1f)
            .clip(shape)
            .background(Brush.verticalGradient(colors = listOf(bgColor2, bgColor1)))
            .border(0.5.dp, colors.borderPrimary, shape)
            .clickable(onClick = onClick)
    ) {
        // 1. Optional Artwork Layer
        if (!artworkUrl.isNullOrBlank() && !artworkFailed) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { artworkFailed = true },
                onSuccess = { artworkFailed = false },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.75f)
            )
        }

        // Subtle legibility scrim for bottom & top edges
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.22f),
                        0.45f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.34f),
                    )
                )
        )

        // 2. Giant Bold Year-Suffix Watermark ('26)
        Text(
            text = "'$yearSuffix",
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 128.sp,
            lineHeight = 128.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-4).sp,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 14.dp)
        )

        // 3. Top-Start: Re:CAP Header
        Text(
            text = headerLabel,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
        )

        // 4. Top-End: Official Kurozora Emblem
        Image(
            painter = painterResource(R.drawable.kurozora_logo),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
                .size(24.dp)
        )

        // 5. Bottom-Start: Uppercase Month / Period Label
        Text(
            text = periodLabel,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        )
    }
}
