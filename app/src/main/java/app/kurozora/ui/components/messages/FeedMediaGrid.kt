package app.kurozora.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

/** One picture of a post: what Coil loads, and what TalkBack reads for it. */
data class FeedMediaItem(val model: Any, val description: String? = null)

/**
 * Up to four pictures of a post, tiled as X tiles them: one wide, two side by side, one tall
 * beside two stacked, or a 2×2 grid. [onOpen], when given, opens the tapped one.
 */
@Composable
fun FeedMediaGrid(
    items: List<FeedMediaItem>,
    modifier: Modifier = Modifier,
    onOpen: ((Int) -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val gap = 2.dp
    @Composable
    fun Tile(index: Int, tileModifier: Modifier) {
        val colors = LocalKurozoraColors.current
        val item = items[index]
        AsyncImage(
            model = item.model,
            contentDescription = item.description?.takeIf { it.isNotBlank() },
            contentScale = ContentScale.Crop,
            modifier = tileModifier
                .background(colors.bgSecondary)
                .then(if (onOpen != null) Modifier.clickable { onOpen(index) } else Modifier),
        )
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
