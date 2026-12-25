package app.kurozora.ui.screens.feed.compose.expression

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.glyphs.BundledKuroChanGlyphSource
import app.kurozora.core.feed.glyphs.EmojiCategoryId
import app.kurozora.core.feed.glyphs.FeedGlyph
import app.kurozora.core.feed.glyphs.GlyphSearch
import app.kurozora.core.feed.glyphs.GlyphSource
import app.kurozora.core.feed.glyphs.RecentGlyphStore
import app.kurozora.core.feed.glyphs.UnicodeEmoji
import app.kurozora.core.feed.glyphs.UnicodeEmojiCatalog
import app.kurozora.ui.R
import app.kurozora.ui.screens.feed.compose.ExpressionTab
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/** What the panel inserts; the view model applies it to the text and remembers it. */
class ExpressionPanelActions(
    val onEmoji: (String) -> Unit,
    val onGlyph: (FeedGlyph) -> Unit,
    val onRecent: (String) -> Unit,
    val onTabChange: (ExpressionTab) -> Unit,
    /** A search field took or lost focus, so the keyboard may come up over the panel. */
    val onSearchFocusChange: (Boolean) -> Unit = {},
)

/**
 * The GIF, sticker and emoji panel, shown where the keyboard was, as in Discord. It fills the
 * space it is given; the caller keeps it clear of the navigation bar.
 */
@Composable
fun ExpressionPanel(
    tab: ExpressionTab,
    recent: List<String>,
    actions: ExpressionPanelActions,
    modifier: Modifier = Modifier,
    glyphs: GlyphSource = BundledKuroChanGlyphSource,
) {
    val colors = LocalKurozoraColors.current
    Column(modifier = modifier.background(colors.bgSecondary)) {
        ExpressionTabs(selected = tab, onSelect = actions.onTabChange)
        when (tab) {
            ExpressionTab.Gifs -> GifsUnavailable(Modifier.weight(1f))
            ExpressionTab.Stickers -> StickerTab(glyphs.stickers, actions.onGlyph, actions.onSearchFocusChange, Modifier.weight(1f))
            ExpressionTab.Emoji -> EmojiTab(recent, actions, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ExpressionTabs(selected: ExpressionTab, onSelect: (ExpressionTab) -> Unit) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(colors.bgTertiary, shape)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        ExpressionTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Text(
                text = stringResource(tab.label),
                color = if (isSelected) colors.btnTintedText else colors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .background(if (isSelected) colors.tint else Color.Transparent, shape)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tab) })
                    .padding(vertical = 6.dp),
            )
        }
    }
}

private val ExpressionTab.label: Int
    get() = when (this) {
        ExpressionTab.Gifs -> R.string.feed_composer_tab_gifs
        ExpressionTab.Stickers -> R.string.feed_composer_tab_stickers
        ExpressionTab.Emoji -> R.string.feed_composer_tab_emoji
    }

@Composable
private fun PanelSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    onFocusChange: (Boolean) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 14.sp),
        cursorBrush = SolidColor(colors.tint),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .semantics { contentDescription = placeholder },
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .background(colors.bgTertiary, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(placeholder, color = colors.textSecondary, fontSize = 14.sp)
                    field()
                }
            }
        },
    )
}

@Composable
private fun EmptyPanelMessage(text: String, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    Box(modifier = modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text = text, color = colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
}

/** kurozora.app finds GIFs on its server, which the API does not offer yet; say so plainly. */
@Composable
private fun GifsUnavailable(modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.GifBox, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.size(8.dp))
        Text(
            text = stringResource(R.string.feed_composer_gifs_unavailable),
            color = colors.textSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerTab(
    stickers: List<FeedGlyph>,
    onPick: (FeedGlyph) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var previewed by remember { mutableStateOf<FeedGlyph?>(null) }
    val results = remember(stickers, query) { GlyphSearch.filter(stickers, query) }

    Column(modifier) {
        PanelSearchField(query, { query = it }, stringResource(R.string.feed_composer_search_stickers), onFocusChange)
        if (results.isEmpty()) {
            EmptyPanelMessage(stringResource(R.string.feed_composer_no_stickers), Modifier.weight(1f))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(84.dp),
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                itemsIndexed(results, key = { index, glyph -> "${glyph.token}_$index" }) { _, glyph ->
                    AsyncImage(
                        model = glyph.imageModel,
                        contentDescription = glyph.alt,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .padding(4.dp)
                            .combinedClickable(
                                onClick = {
                                    previewed = null
                                    onPick(glyph)
                                },
                                onLongClick = { previewed = glyph },
                            ),
                    )
                }
            }
        }
        previewed?.let { glyph -> GlyphPreviewStrip(glyph, onDismiss = { previewed = null }) }
    }
}

/** A long-pressed sticker, larger, with the token it writes, as the web panel's footer shows. */
@Composable
private fun GlyphPreviewStrip(glyph: FeedGlyph, onDismiss: () -> Unit) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgTertiary)
            .clickable(role = Role.Button, onClick = onDismiss)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(model = glyph.imageModel, contentDescription = null, modifier = Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(glyph.markdown, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(glyph.alt, color = colors.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One cell of the emoji grid: a section title, an emoji, or something used recently. */
private sealed interface EmojiCell {
    data class Header(val section: EmojiSection) : EmojiCell
    data class Character(val emoji: UnicodeEmoji) : EmojiCell
    data class Recent(val entry: String, val glyph: FeedGlyph?) : EmojiCell
}

/** Recently used, then the catalog's categories. */
private sealed interface EmojiSection {
    data object Recent : EmojiSection
    data class Category(val id: EmojiCategoryId, val icon: String) : EmojiSection
}

@Composable
private fun EmojiTab(recent: List<String>, actions: ExpressionPanelActions, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    var query by rememberSaveable { mutableStateOf("") }
    val cells = remember(recent, query) {
        buildList {
            if (query.isBlank() && recent.isNotEmpty()) {
                add(EmojiCell.Header(EmojiSection.Recent))
                recent.forEach { entry ->
                    val glyph = if (RecentGlyphStore.isGlyphToken(entry)) {
                        BundledKuroChanGlyphSource.find(entry.trim(':'))
                    } else {
                        null
                    }
                    // A token whose image the app does not have would show as nothing; leave it out.
                    if (glyph != null || !RecentGlyphStore.isGlyphToken(entry)) add(EmojiCell.Recent(entry, glyph))
                }
            }
            UnicodeEmojiCatalog.search(query).forEach { category ->
                add(EmojiCell.Header(EmojiSection.Category(category.id, category.emoji.first().character)))
                category.emoji.forEach { add(EmojiCell.Character(it)) }
            }
        }
    }
    val headerIndices = remember(cells) {
        cells.withIndex().filter { it.value is EmojiCell.Header }.map { it.index to (it.value as EmojiCell.Header).section }
    }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val activeSection by remember(headerIndices) {
        derivedStateOf {
            // At the end of the grid the last sections can no longer reach the top; take the last one shown.
            val reference = if (gridState.canScrollForward) {
                gridState.firstVisibleItemIndex
            } else {
                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: gridState.firstVisibleItemIndex
            }
            headerIndices.lastOrNull { it.first <= reference }?.second ?: headerIndices.firstOrNull()?.second
        }
    }

    Column(modifier) {
        PanelSearchField(query, { query = it }, stringResource(R.string.feed_composer_search_emoji), actions.onSearchFocusChange)
        if (cells.isEmpty()) {
            EmptyPanelMessage(stringResource(R.string.feed_composer_no_emoji), Modifier.weight(1f))
            return@Column
        }
        if (query.isBlank()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(headerIndices, key = { index, _ -> "section_$index" }) { _, (cellIndex, section) ->
                    val isActive = section == activeSection
                    val label = stringResource(section.title)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(if (isActive) colors.bgTertiary else Color.Transparent, RoundedCornerShape(8.dp))
                            .selectable(
                                selected = isActive,
                                role = Role.Tab,
                                onClick = { scope.launch { gridState.scrollToItem(cellIndex) } },
                            )
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (section) {
                            EmojiSection.Recent -> Icon(
                                Icons.Outlined.History,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            is EmojiSection.Category -> Text(section.icon, fontSize = 18.sp)
                        }
                    }
                }
            }
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(44.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(
                cells,
                key = { index, _ -> "emoji_$index" },
                span = { _, cell -> if (cell is EmojiCell.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                contentType = { _, cell -> cell::class },
            ) { _, cell ->
                when (cell) {
                    is EmojiCell.Header -> Text(
                        text = stringResource(cell.section.title),
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(start = 4.dp, top = 10.dp, bottom = 4.dp)
                            .semantics { heading() },
                    )
                    is EmojiCell.Character -> EmojiButton(cell.emoji.name, onClick = { actions.onEmoji(cell.emoji.character) }) {
                        Text(cell.emoji.character, fontSize = 26.sp)
                    }
                    is EmojiCell.Recent -> {
                        val glyph = cell.glyph
                        EmojiButton(glyph?.alt ?: cell.entry, onClick = { actions.onRecent(cell.entry) }) {
                            if (glyph != null) {
                                AsyncImage(model = glyph.imageModel, contentDescription = null, modifier = Modifier.size(32.dp))
                            } else {
                                Text(cell.entry, fontSize = 26.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .fillMaxSize()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val EmojiSection.title: Int
    get() = when (this) {
        EmojiSection.Recent -> R.string.feed_composer_recent
        is EmojiSection.Category -> when (id) {
            EmojiCategoryId.Smileys -> R.string.feed_emoji_smileys
            EmojiCategoryId.Gestures -> R.string.feed_emoji_gestures
            EmojiCategoryId.Hearts -> R.string.feed_emoji_hearts
            EmojiCategoryId.Animals -> R.string.feed_emoji_animals
            EmojiCategoryId.Food -> R.string.feed_emoji_food
            EmojiCategoryId.Activities -> R.string.feed_emoji_activities
            EmojiCategoryId.Symbols -> R.string.feed_emoji_symbols
        }
    }
