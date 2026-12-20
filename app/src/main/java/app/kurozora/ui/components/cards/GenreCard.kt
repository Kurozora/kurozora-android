package app.kurozora.ui.components.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import coil3.compose.AsyncImage
import kurozorakit.data.models.genre.Genre

/**
 * `GenreCard` rendering directly from `kurozorakit.data.models.genre.Genre`
 * using `kurozora-android`'s `16:9` dual-section gradient + bottom label bar layout
 * (or optional [detailed] hero layout for genre detail headers).
 */
@Composable
fun GenreCard(
    genre: Genre,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detailed: Boolean = false,
) {
    val attrs = genre.attributes
    TaxonomyCardLayout(
        name = attrs.name.ifBlank { "Genre" },
        description = attrs.description,
        bgColor1 = parseHexColor(attrs.backgroundColor1, Color(0xFFE11D48)),
        bgColor2 = parseHexColor(attrs.backgroundColor2, Color(0xFF881337)),
        symbolUrl = attrs.symbol.usableImageUrl(),
        onClick = onClick,
        modifier = modifier,
        detailed = detailed,
    )
}

/**
 * Shared layout backing both [GenreCard] and [ThemeCard], eliminating duplication.
 */
@Composable
internal fun TaxonomyCardLayout(
    name: String,
    description: String?,
    bgColor1: Color,
    bgColor2: Color,
    symbolUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detailed: Boolean = false,
) {
    var symbolLoadFailed by remember(symbolUrl) { mutableStateOf(false) }

    // Bottom-to-top vertical gradient matching kurozora-android (bgColor2 -> bgColor1)
    val backgroundGradient = Brush.verticalGradient(
        colors = listOf(bgColor2, bgColor1),
        startY = Float.POSITIVE_INFINITY,
        endY = 0f,
    )

    if (detailed) {
        Card(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            colors = CardDefaults.cardColors(containerColor = bgColor1),
            modifier = modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(backgroundGradient)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TaxonomyBackgroundArtwork()
                    TaxonomySymbolArtwork(
                        name = name,
                        symbolUrl = symbolUrl,
                        loadFailed = symbolLoadFailed,
                        onError = { symbolLoadFailed = true },
                        onSuccess = { symbolLoadFailed = false },
                        modifier = Modifier.size(96.dp),
                        fallbackFontSize = 40.sp,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.36f))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = name.uppercase(),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!description.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = description,
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        return
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor1),
        modifier = modifier
            .width(220.dp)
            .aspectRatio(16f / 9f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundGradient)
        ) {
            TaxonomyBackgroundArtwork()
            TaxonomySymbolArtwork(
                name = name,
                symbolUrl = symbolUrl,
                loadFailed = symbolLoadFailed,
                onError = { symbolLoadFailed = true },
                onSuccess = { symbolLoadFailed = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 22.dp)
                    .size(76.dp),
                fallbackFontSize = 30.sp,
            )

            // Subtle transparent readability scrim over the full-bleed gradient
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.24f))
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.45f),
                            offset = Offset(0f, 1f),
                            blurRadius = 4f
                        )
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.TaxonomyBackgroundArtwork() {
    Image(
        painter = painterResource(R.drawable.taxonomy_pattern),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
    )
    Image(
        painter = painterResource(R.drawable.taxonomy_grain),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .matchParentSize()
            .alpha(0.45f),
    )
}

@Composable
private fun TaxonomySymbolArtwork(
    name: String,
    symbolUrl: String?,
    loadFailed: Boolean,
    onError: () -> Unit,
    onSuccess: () -> Unit,
    modifier: Modifier,
    fallbackFontSize: androidx.compose.ui.unit.TextUnit,
) {
    if (!symbolUrl.isNullOrBlank() && !loadFailed) {
        AsyncImage(
            model = symbolUrl,
            contentDescription = "$name symbol",
            contentScale = ContentScale.Fit,
            onError = { onError() },
            onSuccess = { onSuccess() },
            modifier = modifier,
        )
    } else {
        Text(
            text = name.trim().take(1).uppercase().ifBlank { "?" },
            color = Color.White.copy(alpha = 0.88f),
            fontSize = fallbackFontSize,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}
