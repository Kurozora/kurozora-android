package app.kurozora.ui.components

import app.kurozora.core.util.currentAppLocale
import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.screens.detail.detailHeroBannerHeightDp
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

@Composable
private fun rememberShimmerBrush(): Brush {
    val colors = LocalKurozoraColors.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )
    return Brush.linearGradient(
        colors = listOf(
            colors.bgSecondary.copy(alpha = 0.55f),
            colors.bgTertiary.copy(alpha = 0.85f),
            colors.bgSecondary.copy(alpha = 0.55f),
        ),
        start = Offset.Zero,
        end = Offset(x = translateAnim, y = translateAnim)
    )
}

@Composable
fun ShimmerCard(
    modifier: Modifier = Modifier
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .width(KurozoraDimens.LockupMediaWidth)
            .height(140.dp)
            .clip(KurozoraDimens.ShapeXl)
            .background(brush)
    )
}

/**
 * Poster-shaped skeleton for `Compact` / `Big` poster grids (2:3 default, 1:1 for Games).
 */
@Composable
fun PosterShimmerCard(
    modifier: Modifier = Modifier,
    aspectRatio: Float = 2f / 3f,
    cornerRadius: Dp = 8.dp,
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

/**
 * 16:9 hero banner skeleton matching `MediaCardViewMode.Banner`.
 */
@Composable
fun BannerShimmerCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
) {
    val brush = rememberShimmerBrush()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(cornerRadius))
            .background(brush)
    )
}

/**
 * Transparent horizontal lockup skeleton matching `MediaCardViewMode.List`.
 */
@Composable
fun ListMediaShimmerCard(
    modifier: Modifier = Modifier,
) {
    val brush = rememberShimmerBrush()
    Row(
        modifier = modifier
            .width(300.dp)
            .height(156.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(brush)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brush)
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(50.dp))
                    .background(brush)
            )
        }
    }
}

@Composable
fun ShimmerDetailBanner(
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val bannerHeight = detailHeroBannerHeightDp(maxWidth.value).dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .background(colors.bgSecondary)
        )
    }
}

@Composable
fun ErrorState(
    message: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = message ?: "Something went wrong.",
            color = colors.textSecondary,
            fontSize = 14.sp
        )
        Box(
            modifier = Modifier
                .clip(KurozoraDimens.ShapeMd)
                .background(colors.tint)
                .clickable { onRetry() }
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(R.string.action_retry).uppercase(currentAppLocale()),
                color = colors.btnTintedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun OfflineState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    ErrorState(
        message = stringResource(R.string.common_offline_message),
        onRetry = onRetry,
        modifier = modifier
    )
}
