package app.kurozora.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

/** One picture of a post: what Coil loads, TalkBack description, optional GIF and ALT badges. */
data class FeedMediaItem(
    val model: Any,
    val description: String? = null,
    val isGif: Boolean = false,
    val altText: String? = null,
)

/**
 * Up to four pictures of a post in a fixed `16:9` collage (zero layout jump):
 * one wide, two side by side, one tall beside two stacked, or a 2×2 grid with a `"+N"`
 * overflow overlay on the 4th tile when more than 4 attachments exist.
 */
@Composable
fun FeedMediaGrid(
    items: List<FeedMediaItem>,
    modifier: Modifier = Modifier,
    onOpen: ((Int) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val gap = 2.dp
    val overflowCount = (items.size - 4).coerceAtLeast(0)

    @Composable
    fun Tile(index: Int, tileModifier: Modifier) {
        val colors = LocalKurozoraColors.current
        val item = items[index]
        val showOverflow = index == 3 && overflowCount > 0
        val badgeText = when {
            item.isGif -> "GIF"
            !item.altText.isNullOrBlank() -> "ALT"
            else -> null
        }
        Box(
            modifier = tileModifier
                .background(colors.bgSecondary)
                .then(if (onOpen != null) Modifier.clickable { onOpen(index) } else Modifier),
        ) {
            AsyncImage(
                model = item.model,
                contentDescription = item.altText?.takeIf { it.isNotBlank() }
                    ?: item.description?.takeIf { it.isNotBlank() },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (badgeText != null && !showOverflow) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    )
                }
            }
            if (showOverflow) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.56f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "+$overflowCount",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }
    }

    val frame = modifier
        .fillMaxWidth()
        .aspectRatio(16f / 9f)
        .clip(RoundedCornerShape(12.dp))
    when (items.size) {
        1 -> Tile(0, frame)
        2 -> Row(frame, horizontalArrangement = Arrangement.spacedBy(gap)) {
            Tile(0, Modifier.weight(1f).fillMaxSize())
            Tile(1, Modifier.weight(1f).fillMaxSize())
        }
        3 -> Row(frame, horizontalArrangement = Arrangement.spacedBy(gap)) {
            Tile(0, Modifier.weight(1f).fillMaxSize())
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                Tile(1, Modifier.weight(1f).fillMaxSize())
                Tile(2, Modifier.weight(1f).fillMaxSize())
            }
        }
        else -> Column(frame, verticalArrangement = Arrangement.spacedBy(gap)) {
            listOf(0, 2).forEach { first ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Tile(first, Modifier.weight(1f).fillMaxSize())
                    Tile(first + 1, Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}
