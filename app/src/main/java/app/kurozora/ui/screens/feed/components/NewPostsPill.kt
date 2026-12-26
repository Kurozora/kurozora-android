package app.kurozora.ui.screens.feed.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.screens.feed.FeedNewPostsHint
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

/** Floating pill announcing new posts pushed over realtime without disrupting scroll position. */
@Composable
fun NewPostsPill(
    hint: FeedNewPostsHint?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    AnimatedVisibility(
        visible = hint != null && hint.count > 0,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        val current = hint ?: return@AnimatedVisibility
        val label = if (current.count == 1) {
            stringResource(R.string.feed_new_posts_one, current.count)
        } else {
            stringResource(R.string.feed_new_posts_many, current.count)
        }
        val avatars = current.avatarUrls.filter { it.isNotBlank() }.take(3)
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = colors.tint,
            shadowElevation = 6.dp,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(role = Role.Button, onClick = onClick),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = null,
                    tint = colors.btnTintedText,
                    modifier = Modifier.size(16.dp),
                )
                if (avatars.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        avatars.forEachIndexed { idx, url ->
                            AsyncImage(
                                model = url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .offset(x = (-6 * idx).dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(colors.bgSecondary)
                                    .border(1.5.dp, colors.tint, CircleShape),
                            )
                        }
                    }
                }
                Text(
                    text = label,
                    color = colors.btnTintedText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}
