package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.mentions.MentionCandidate
import app.kurozora.core.feed.mentions.MentionType
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

/**
 * The suggestions for the `@` or `[[` being typed, docked above the toolbar so the keyboard
 * never covers them, as in X and Primal. Image shapes follow the web's dropdown.
 */
@Composable
internal fun ComposerMentionSuggestions(
    candidates: List<MentionCandidate>,
    activeIndex: Int,
    isSearching: Boolean,
    error: String?,
    onPick: (MentionCandidate) -> Unit,
    modifier: Modifier = Modifier,
    filters: List<MentionType>? = null,
    selectedFilter: MentionType? = null,
    onFilter: (MentionType?) -> Unit = {},
) {
    val colors = LocalKurozoraColors.current
    val listState = rememberLazyListState()
    LaunchedEffect(activeIndex, candidates.size) {
        if (activeIndex in candidates.indices) listState.animateScrollToItem(activeIndex)
    }
    val description = stringResource(R.string.feed_mention_suggestions)
    Column(modifier = modifier.fillMaxWidth().background(colors.bgPrimary)) {
        if (filters != null) {
            MentionFilterTabs(filters, selectedFilter, onFilter)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 232.dp)
                .semantics { contentDescription = description },
        ) {
            when {
                candidates.isNotEmpty() -> LazyColumn(state = listState) {
                    itemsIndexed(candidates, key = { index, item -> "${item.type}_${item.id}_$index" }) { index, candidate ->
                        MentionRow(candidate, isActive = index == activeIndex, onClick = { onPick(candidate) })
                    }
                }
                isSearching -> StatusRow {
                    CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.feed_mention_searching), color = colors.textSecondary, fontSize = 14.sp)
                }
                else -> StatusRow {
                    Text(
                        text = error ?: stringResource(R.string.feed_mention_no_matches),
                        color = if (error != null) colors.dangerRed else colors.textSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

/** The kinds a catalog tag can point to, as small tabs with icons; "All" mixes them. */
@Composable
private fun MentionFilterTabs(filters: List<MentionType>, selected: MentionType?, onFilter: (MentionType?) -> Unit) {
    val colors = LocalKurozoraColors.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) {
        val entries = listOf<MentionType?>(null) + filters
        items(entries, key = { it?.name ?: "all" }) { type ->
            val isSelected = type == selected
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSelected) colors.tint else colors.bgSecondary)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onFilter(type) })
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = filterIcon(type),
                    contentDescription = null,
                    tint = if (isSelected) colors.btnTintedText else colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(if (type == null) R.string.search_tab_all else typeLabel(type)),
                    color = if (isSelected) colors.btnTintedText else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** The kinds a `[[` tag can be narrowed to, in the order of the tabs. */
internal val CatalogMentionFilters = listOf(
    MentionType.Anime,
    MentionType.Manga,
    MentionType.Game,
    MentionType.Character,
    MentionType.Person,
    MentionType.Studio,
)

private fun filterIcon(type: MentionType?): ImageVector = when (type) {
    null -> Icons.Filled.Apps
    MentionType.Anime -> Icons.Filled.Tv
    MentionType.Manga -> Icons.AutoMirrored.Filled.MenuBook
    MentionType.Game -> Icons.Filled.SportsEsports
    MentionType.Character -> Icons.Filled.Face
    MentionType.Person -> Icons.Filled.Person
    MentionType.Studio -> Icons.Filled.Apartment
    MentionType.User -> Icons.Filled.AlternateEmail
}

@Composable
private fun StatusRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun MentionRow(candidate: MentionCandidate, isActive: Boolean, onClick: () -> Unit) {
    val colors = LocalKurozoraColors.current
    val (size, shape) = imageShape(candidate.type)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isActive) colors.bgTertiary else colors.bgPrimary)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = candidate.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(colors.bgSecondary),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.title,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (candidate.type == MentionType.User) isolateLtr("@${candidate.slug}") else stringResource(typeLabel(candidate.type)),
                color = colors.textSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun imageShape(type: MentionType): Pair<DpSize, Shape> = when (type) {
    MentionType.Anime -> DpSize(40.dp, 56.dp) to RoundedCornerShape(8.dp)
    MentionType.Manga -> DpSize(40.dp, 56.dp) to RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 6.dp, bottomEnd = 6.dp)
    MentionType.Game -> DpSize(40.dp, 40.dp) to RoundedCornerShape(10.dp)
    MentionType.User, MentionType.Character, MentionType.Person, MentionType.Studio -> DpSize(40.dp, 40.dp) to CircleShape
}

private fun typeLabel(type: MentionType): Int = when (type) {
    MentionType.Anime -> R.string.feed_mention_type_anime
    MentionType.Manga -> R.string.feed_mention_type_manga
    MentionType.Game -> R.string.feed_mention_type_game
    MentionType.Character -> R.string.feed_mention_type_character
    MentionType.Person -> R.string.feed_mention_type_person
    MentionType.Studio -> R.string.feed_mention_type_studio
    MentionType.User -> R.string.feed_mention_type_user
}
