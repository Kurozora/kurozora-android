package app.kurozora.ui.components.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.formatFoundedYear
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraBannerArtwork
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kurozorakit.data.models.studio.Studio
import java.util.Locale

/**
 * `StudioCard` rendering directly from `kurozorakit.data.models.studio.Studio`.
 * - Default (`compactRow = false`): `kurozora-android` `16:9` banner with centered `80.dp` studio logo overlay,
 *   centered studio title, and formatted `"Anime · Founded 1956"` subtitle.
 * - Compact Row (`compactRow = true`): compact horizontal banner+logo lockup for `Charts` and `Search` Studios lists.
 */
@Composable
fun StudioCard(
    studio: Studio,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compactRow: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val attrs = studio.attributes
    val displayName = attrs.name.ifBlank { "Studio" }

    val bannerBgColor = parseHexColor(
        attrs.banner?.backgroundColor ?: attrs.profile?.backgroundColor ?: attrs.logo?.backgroundColor,
        Color(0xFF1E3A8A)
    )
    val rawBannerUrl = attrs.banner.usableImageUrl()
    val rawLogoUrl = attrs.logo.usableImageUrl()
    val rawProfileUrl = attrs.profile.usableImageUrl()

    val bannerUrl = rawBannerUrl ?: rawProfileUrl
    val centerLogoUrl = rawLogoUrl ?: rawProfileUrl
    val isLogoAsset = rawLogoUrl != null

    val studioType = when {
        attrs.isStudio == true -> "Anime"
        attrs.isProducer == true -> "Producer"
        attrs.isLicensor == true -> "Licensor"
        else -> "Studio"
    }
    val foundedYear = formatFoundedYear(attrs.foundedAtTimestamp)
    val score = attrs.stats?.ratingAverage ?: 0.0
    val subtitleText = buildList {
        add(studioType)
        if (!foundedYear.isNullOrBlank()) add("Founded $foundedYear")
        if (score > 0.0) add("★ ${String.format(Locale.US, "%.1f", score)}")
    }.joinToString(" · ")

    if (compactRow) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioBannerWithLogo(
                studioName = displayName,
                bannerUrl = bannerUrl,
                logoUrl = centerLogoUrl,
                isLogoAsset = isLogoAsset,
                bannerBgColor = bannerBgColor,
                cornerRadius = 10.dp,
                logoSize = 34.dp,
                logoCornerRadius = 7.dp,
                logoPadding = 4.dp,
                modifier = Modifier
                    .width(76.dp)
                    .height(48.dp)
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
                Text(
                    text = subtitleText,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .width(296.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            StudioBannerWithLogo(
                studioName = displayName,
                bannerUrl = bannerUrl,
                logoUrl = centerLogoUrl,
                isLogoAsset = isLogoAsset,
                bannerBgColor = bannerBgColor,
                cornerRadius = 10.dp,
                logoSize = 80.dp,
                logoCornerRadius = 12.dp,
                logoPadding = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = displayName,
                color = colors.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = subtitleText,
                color = colors.textSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun StudioBannerWithLogo(
    studioName: String,
    bannerUrl: String?,
    logoUrl: String?,
    isLogoAsset: Boolean,
    bannerBgColor: Color,
    cornerRadius: Dp,
    logoSize: Dp,
    logoCornerRadius: Dp,
    logoPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val outerShape = RoundedCornerShape(cornerRadius)
    val logoShape = RoundedCornerShape(logoCornerRadius)
    val studioFallbackPainter = painterResource(R.drawable.placeholder_studio_profile)

    Box(
        modifier = modifier
            .clip(outerShape)
            .border(0.5.dp, colors.borderPrimary, outerShape),
        contentAlignment = Alignment.Center
    ) {
        KurozoraBannerArtwork(
            title = studioName,
            bannerUrl = bannerUrl,
            primaryColor = bannerBgColor,
            secondaryColor = Color(0xFF0F172A),
            cornerRadius = cornerRadius,
            showHairlineBorder = false,
            fallbackRes = R.drawable.placeholder_studio_profile,
            modifier = Modifier.matchParentSize()
        )

        // Subtle contrast veil so the centered logo pops crisply against bright banners
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = 0.28f))
        )

        // Centered Studio Logo Overlay
        Box(
            modifier = Modifier
                .size(logoSize)
                .clip(logoShape)
                .background(colors.bgPrimary.copy(alpha = 0.74f))
                .border(0.5.dp, Color.White.copy(alpha = 0.20f), logoShape),
            contentAlignment = Alignment.Center
        ) {
            if (!logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = logoUrl,
                    contentDescription = "$studioName logo",
                    error = studioFallbackPainter,
                    fallback = studioFallbackPainter,
                    contentScale = if (isLogoAsset) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isLogoAsset) logoPadding else 0.dp)
                )
            } else {
                Image(
                    painter = studioFallbackPainter,
                    contentDescription = "$studioName logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
