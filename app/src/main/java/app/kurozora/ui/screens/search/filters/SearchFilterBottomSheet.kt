package app.kurozora.ui.screens.search.filters

import app.kurozora.ui.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.TriState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.AstrologicalSign
import kurozorakit.data.enums.CharacterStatus
import kurozorakit.data.enums.CountryOfOrigin
import kurozorakit.data.enums.DayOfWeek
import kurozorakit.data.enums.GameStatus
import kurozorakit.data.enums.GameType
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.enums.LiteratureStatus
import kurozorakit.data.enums.LiteratureType
import kurozorakit.data.enums.Month
import kurozorakit.data.enums.SeasonOfYear
import kurozorakit.data.enums.ShowStatus
import kurozorakit.data.enums.ShowType
import kurozorakit.data.enums.SourceType
import kurozorakit.data.enums.StudioType
import kurozorakit.data.enums.TVRating

/**
 * Responsive server-side filter bottom sheet wired directly to KurozoraKit's real [kurozorakit.data.enums.KKSearchFilter]
 * models via synchronous [SearchFilterSet] drafts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchFilterBottomSheet(
    activeType: KKSearchType?,
    activeTabLabel: String,
    scope: KKSearchScope,
    draft: SearchFilterSet,
    onUpdateDraft: ((SearchFilterSet) -> SearchFilterSet) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    onSelectEntityType: (KKSearchType) -> Unit = {},
    allowNsfwFilter: Boolean = false,
) {
    val colors = LocalKurozoraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val forLibrary = scope == KKSearchScope.library
    val draftActiveCount = draft.activeCountFor(activeType, forLibrary)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgPrimary,
        contentColor = colors.textPrimary,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (activeType == null) "Search Filters" else "Filter $activeTabLabel",
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (draftActiveCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(colors.tint)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "$draftActiveCount active",
                                color = colors.btnTintedText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.bgSecondary)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.filter_close),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

            // Scrollable Filter Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (activeType) {
                    null -> {
                        Text(
                            text = stringResource(R.string.filter_choose_category),
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                        CategoryShortcutChips(
                            scope = scope,
                            onSelect = onSelectEntityType
                        )
                    }
                    KKSearchType.shows -> {
                        TriStateLegend()
                        ShowFilterContent(
                            draft = draft.show,
                            forLibrary = forLibrary,
                            allowNsfwFilter = allowNsfwFilter,
                            onUpdate = { transform -> onUpdateDraft { it.copy(show = transform(it.show)) } }
                        )
                    }
                    KKSearchType.literatures -> {
                        TriStateLegend()
                        LiteratureFilterContent(
                            draft = draft.literature,
                            forLibrary = forLibrary,
                            allowNsfwFilter = allowNsfwFilter,
                            onUpdate = { transform -> onUpdateDraft { it.copy(literature = transform(it.literature)) } }
                        )
                    }
                    KKSearchType.games -> {
                        TriStateLegend()
                        GameFilterContent(
                            draft = draft.game,
                            allowNsfwFilter = allowNsfwFilter,
                            onUpdate = { transform -> onUpdateDraft { it.copy(game = transform(it.game)) } }
                        )
                    }
                    KKSearchType.episodes -> {
                        EpisodeFilterContent(
                            draft = draft.episode,
                            allowNsfwFilter = allowNsfwFilter,
                            onUpdate = { transform -> onUpdateDraft { it.copy(episode = transform(it.episode)) } }
                        )
                    }
                    KKSearchType.characters -> {
                        TriStateLegend()
                        CharacterFilterContent(
                            draft = draft.character,
                            onUpdate = { transform -> onUpdateDraft { it.copy(character = transform(it.character)) } }
                        )
                    }
                    KKSearchType.people -> {
                        TriStateLegend()
                        PersonFilterContent(
                            draft = draft.person,
                            onUpdate = { transform -> onUpdateDraft { it.copy(person = transform(it.person)) } }
                        )
                    }
                    KKSearchType.studios -> {
                        StudioFilterContent(
                            draft = draft.studio,
                            allowNsfwFilter = allowNsfwFilter,
                            onUpdate = { transform -> onUpdateDraft { it.copy(studio = transform(it.studio)) } }
                        )
                    }
                    KKSearchType.songs, KKSearchType.users -> {
                        Text(
                            text = stringResource(R.string.filter_none_for_category, activeTabLabel),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }

            if (draft.supportsServerFilters(activeType)) {
                HorizontalDivider(color = colors.borderPrimary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                            .clickable(onClick = onReset)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.filter_reset_all),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1.4f)
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.tint)
                            .clickable(onClick = onApply)
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (draftActiveCount > 0) "Apply Filters ($draftActiveCount)" else "Apply Filters",
                            color = colors.btnTintedText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryShortcutChips(
    scope: KKSearchScope,
    onSelect: (KKSearchType) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val options = if (scope == KKSearchScope.library) {
        listOf(
            KKSearchType.shows to "Anime",
            KKSearchType.literatures to "Manga",
            KKSearchType.games to "Games",
        )
    } else {
        listOf(
            KKSearchType.shows to "Anime",
            KKSearchType.literatures to "Manga",
            KKSearchType.games to "Games",
            KKSearchType.episodes to "Episodes",
            KKSearchType.characters to "Characters",
            KKSearchType.people to "People",
            KKSearchType.studios to "Studios",
        )
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (type, label) ->
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.tint, KurozoraDimens.ShapeMd)
                    .clickable { onSelect(type) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.filter_section_title, label),
                    color = colors.tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TriStateLegend() {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeMd)
            .background(colors.bgSecondary)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.filter_tristate_hint),
            color = colors.textSecondary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun ShowFilterContent(
    draft: ShowFilterDraft,
    forLibrary: Boolean,
    allowNsfwFilter: Boolean,
    onUpdate: ((ShowFilterDraft) -> ShowFilterDraft) -> Unit,
) {
    if (forLibrary) {
        TriStateChipGroup(
            title = stringResource(R.string.filter_library_status),
            options = KKLibrary.Status.all,
            selection = draft.libraryStatus,
            labelOf = { it.stringValue },
            onToggle = { item -> onUpdate { it.copy(libraryStatus = it.libraryStatus.cycleTriState(item)) } }
        )
    }
    TriStateChipGroup(
        title = stringResource(R.string.filter_media_type),
        options = ShowType.entries.filter { it != ShowType.UNKNOWN },
        selection = draft.mediaType,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(mediaType = it.mediaType.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_airing_status),
        options = ShowStatus.entries,
        selection = draft.status,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(status = it.status.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_tv_rating),
        options = TVRating.entries,
        selection = draft.tvRating,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(tvRating = it.tvRating.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_season_of_year),
        options = SeasonOfYear.entries,
        selection = draft.airSeason,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(airSeason = it.airSeason.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_country_of_origin),
        options = CountryOfOrigin.entries,
        selection = draft.countryOfOrigin,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(countryOfOrigin = it.countryOfOrigin.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_source),
        options = listOf(
            SourceType.ORIGINAL,
            SourceType.MANGA,
            SourceType.LIGHT_NOVEL,
            SourceType.WEB_MANGA,
            SourceType.VISUAL_NOVEL,
            SourceType.GAME,
            SourceType.NOVEL,
            SourceType.WEB_NOVEL,
        ),
        selection = draft.source,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(source = it.source.cycleTriState(item)) } }
    )
    SingleSelectChipGroup(
        title = stringResource(R.string.filter_air_day),
        options = DayOfWeek.entries,
        selected = draft.airDay,
        labelOf = { it.displayName },
        onSelect = { day -> onUpdate { it.copy(airDay = if (it.airDay == day) null else day) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_nsfw_content),
        value = if (allowNsfwFilter) draft.isNSFW else draft.isNSFW?.takeIf { !it },
        trueLabel = stringResource(R.string.filter_nsfw_only),
        falseLabel = stringResource(R.string.filter_safe_only),
        showTrueOption = allowNsfwFilter,
        onValueChange = { next -> onUpdate { it.copy(isNSFW = if (!allowNsfwFilter && next == true) null else next) } }
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        NumericFilterField(
            label = stringResource(R.string.filter_started_year),
            value = draft.startedYear,
            onValueChange = { v -> onUpdate { it.copy(startedYear = v.filter(Char::isDigit).take(4)) } },
            modifier = Modifier.weight(1f)
        )
        NumericFilterField(
            label = stringResource(R.string.filter_ended_year),
            value = draft.endedYear,
            onValueChange = { v -> onUpdate { it.copy(endedYear = v.filter(Char::isDigit).take(4)) } },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun LiteratureFilterContent(
    draft: LiteratureFilterDraft,
    forLibrary: Boolean,
    allowNsfwFilter: Boolean,
    onUpdate: ((LiteratureFilterDraft) -> LiteratureFilterDraft) -> Unit,
) {
    if (forLibrary) {
        TriStateChipGroup(
            title = stringResource(R.string.filter_library_status),
            options = KKLibrary.Status.all,
            selection = draft.libraryStatus,
            labelOf = { it.stringValue },
            onToggle = { item -> onUpdate { it.copy(libraryStatus = it.libraryStatus.cycleTriState(item)) } }
        )
    }
    TriStateChipGroup(
        title = stringResource(R.string.filter_media_type),
        options = LiteratureType.entries.filter { it != LiteratureType.UNKNOWN },
        selection = draft.mediaType,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(mediaType = it.mediaType.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_publishing_status),
        options = LiteratureStatus.entries,
        selection = draft.status,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(status = it.status.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_tv_rating),
        options = TVRating.entries,
        selection = draft.tvRating,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(tvRating = it.tvRating.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_country_of_origin),
        options = CountryOfOrigin.entries,
        selection = draft.countryOfOrigin,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(countryOfOrigin = it.countryOfOrigin.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_publication_season),
        options = SeasonOfYear.entries,
        selection = draft.publicationSeason,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(publicationSeason = it.publicationSeason.cycleTriState(item)) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_nsfw_content),
        value = if (allowNsfwFilter) draft.isNSFW else draft.isNSFW?.takeIf { !it },
        trueLabel = stringResource(R.string.filter_nsfw_only),
        falseLabel = stringResource(R.string.filter_safe_only),
        showTrueOption = allowNsfwFilter,
        onValueChange = { next -> onUpdate { it.copy(isNSFW = if (!allowNsfwFilter && next == true) null else next) } }
    )
}

@Composable
private fun GameFilterContent(
    draft: GameFilterDraft,
    allowNsfwFilter: Boolean,
    onUpdate: ((GameFilterDraft) -> GameFilterDraft) -> Unit,
) {
    TriStateChipGroup(
        title = stringResource(R.string.filter_media_type),
        options = GameType.entries,
        selection = draft.mediaType,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(mediaType = it.mediaType.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_publication_status),
        options = GameStatus.entries,
        selection = draft.status,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(status = it.status.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_tv_rating),
        options = TVRating.entries,
        selection = draft.tvRating,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(tvRating = it.tvRating.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.detail_info_country_of_origin),
        options = CountryOfOrigin.entries,
        selection = draft.countryOfOrigin,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(countryOfOrigin = it.countryOfOrigin.cycleTriState(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_publication_season),
        options = SeasonOfYear.entries,
        selection = draft.publicationSeason,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(publicationSeason = it.publicationSeason.cycleTriState(item)) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_nsfw_content),
        value = if (allowNsfwFilter) draft.isNSFW else draft.isNSFW?.takeIf { !it },
        trueLabel = stringResource(R.string.filter_nsfw_only),
        falseLabel = stringResource(R.string.filter_safe_only),
        showTrueOption = allowNsfwFilter,
        onValueChange = { next -> onUpdate { it.copy(isNSFW = if (!allowNsfwFilter && next == true) null else next) } }
    )
}

@Composable
private fun EpisodeFilterContent(
    draft: EpisodeFilterDraft,
    allowNsfwFilter: Boolean,
    onUpdate: ((EpisodeFilterDraft) -> EpisodeFilterDraft) -> Unit,
) {
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_filler_episodes),
        value = draft.isFiller,
        trueLabel = stringResource(R.string.filter_filler_only),
        falseLabel = stringResource(R.string.filter_canon_only),
        onValueChange = { next -> onUpdate { it.copy(isFiller = next) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_special_episodes),
        value = draft.isSpecial,
        trueLabel = stringResource(R.string.filter_specials_only),
        falseLabel = stringResource(R.string.filter_regular_only),
        onValueChange = { next -> onUpdate { it.copy(isSpecial = next) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_season_premiere),
        value = draft.isPremiere,
        trueLabel = stringResource(R.string.filter_premieres),
        falseLabel = stringResource(R.string.filter_non_premiere),
        onValueChange = { next -> onUpdate { it.copy(isPremiere = next) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_season_finale),
        value = draft.isFinale,
        trueLabel = stringResource(R.string.filter_finales),
        falseLabel = stringResource(R.string.filter_non_finale),
        onValueChange = { next -> onUpdate { it.copy(isFinale = next) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_nsfw_content),
        value = if (allowNsfwFilter) draft.isNSFW else draft.isNSFW?.takeIf { !it },
        trueLabel = stringResource(R.string.filter_nsfw_only),
        falseLabel = stringResource(R.string.filter_safe_only),
        showTrueOption = allowNsfwFilter,
        onValueChange = { next -> onUpdate { it.copy(isNSFW = if (!allowNsfwFilter && next == true) null else next) } }
    )
    MultiSelectChipGroup(
        title = stringResource(R.string.detail_info_tv_rating),
        options = TVRating.entries,
        selected = draft.tvRating,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(tvRating = it.tvRating.toggleMembership(item)) } }
    )
    NumericFilterField(
        label = stringResource(R.string.filter_episode_number),
        value = draft.episodeNumber,
        onValueChange = { v -> onUpdate { it.copy(episodeNumber = v.filter(Char::isDigit).take(5)) } },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CharacterFilterContent(
    draft: CharacterFilterDraft,
    onUpdate: ((CharacterFilterDraft) -> CharacterFilterDraft) -> Unit,
) {
    MultiSelectChipGroup(
        title = stringResource(R.string.filter_character_status),
        options = CharacterStatus.entries,
        selected = draft.status,
        labelOf = { it.title },
        onToggle = { item -> onUpdate { it.copy(status = it.status.toggleMembership(item)) } }
    )
    TriStateChipGroup(
        title = stringResource(R.string.filter_astrological_sign),
        options = AstrologicalSign.entries,
        selection = draft.astrologicalSign,
        labelOf = { "${it.emoji} ${it.title}" },
        onToggle = { item -> onUpdate { it.copy(astrologicalSign = it.astrologicalSign.cycleTriState(item)) } }
    )
    SingleSelectChipGroup(
        title = stringResource(R.string.filter_birth_month),
        options = Month.entries,
        selected = draft.birthMonth,
        labelOf = { it.displayName.take(3) },
        onSelect = { m -> onUpdate { it.copy(birthMonth = if (it.birthMonth == m) null else m) } }
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        NumericFilterField(
            label = stringResource(R.string.filter_birth_day),
            value = draft.birthDay,
            onValueChange = { v -> onUpdate { it.copy(birthDay = v.filter(Char::isDigit).take(2)) } },
            modifier = Modifier.weight(1f)
        )
        NumericFilterField(
            label = "Age",
            value = draft.age,
            onValueChange = { v -> onUpdate { it.copy(age = v.filter(Char::isDigit).take(4)) } },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PersonFilterContent(
    draft: PersonFilterDraft,
    onUpdate: ((PersonFilterDraft) -> PersonFilterDraft) -> Unit,
) {
    TriStateChipGroup(
        title = stringResource(R.string.filter_astrological_sign),
        options = AstrologicalSign.entries,
        selection = draft.astrologicalSign,
        labelOf = { "${it.emoji} ${it.title}" },
        onToggle = { item -> onUpdate { it.copy(astrologicalSign = it.astrologicalSign.cycleTriState(item)) } }
    )
}

@Composable
private fun StudioFilterContent(
    draft: StudioFilterDraft,
    allowNsfwFilter: Boolean,
    onUpdate: ((StudioFilterDraft) -> StudioFilterDraft) -> Unit,
) {
    MultiSelectChipGroup(
        title = stringResource(R.string.detail_info_studio_type),
        options = StudioType.entries,
        selected = draft.type,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(type = it.type.toggleMembership(item)) } }
    )
    MultiSelectChipGroup(
        title = stringResource(R.string.detail_info_tv_rating),
        options = TVRating.entries,
        selected = draft.tvRating,
        labelOf = { it.displayName },
        onToggle = { item -> onUpdate { it.copy(tvRating = it.tvRating.toggleMembership(item)) } }
    )
    NullableBooleanFilterRow(
        title = stringResource(R.string.filter_nsfw_content),
        value = if (allowNsfwFilter) draft.isNSFW else draft.isNSFW?.takeIf { !it },
        trueLabel = stringResource(R.string.filter_nsfw_only),
        falseLabel = stringResource(R.string.filter_safe_only),
        showTrueOption = allowNsfwFilter,
        onValueChange = { next -> onUpdate { it.copy(isNSFW = if (!allowNsfwFilter && next == true) null else next) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> TriStateChipGroup(
    title: String,
    options: List<T>,
    selection: Map<T, TriState>,
    labelOf: (T) -> String,
    onToggle: (T) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val state = selection[option] ?: TriState.NONE
                val bgColor = when (state) {
                    TriState.NONE -> colors.bgSecondary
                    TriState.INCLUDE -> colors.tint
                    TriState.EXCLUDE -> colors.dangerRed
                }
                val borderColor = when (state) {
                    TriState.NONE -> colors.borderPrimary
                    TriState.INCLUDE -> colors.tint
                    TriState.EXCLUDE -> colors.dangerRed
                }
                val textColor = when (state) {
                    TriState.NONE -> colors.textPrimary
                    TriState.INCLUDE -> colors.btnTintedText
                    TriState.EXCLUDE -> Color.White
                }
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(bgColor)
                        .border(1.dp, borderColor, KurozoraDimens.ShapeMd)
                        .clickable { onToggle(option) }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (state == TriState.INCLUDE) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.filter_include),
                            tint = textColor,
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (state == TriState.EXCLUDE) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = stringResource(R.string.filter_exclude),
                            tint = textColor,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = labelOf(option),
                        color = textColor,
                        fontSize = 12.sp,
                        fontWeight = if (state != TriState.NONE) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> MultiSelectChipGroup(
    title: String,
    options: List<T>,
    selected: Set<T>,
    labelOf: (T) -> String,
    onToggle: (T) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val isSelected = option in selected
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (isSelected) colors.tint else colors.bgSecondary)
                        .border(1.dp, if (isSelected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable { onToggle(option) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = labelOf(option),
                        color = if (isSelected) colors.btnTintedText else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> SingleSelectChipGroup(
    title: String,
    options: List<T>,
    selected: T?,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (isSelected) colors.tint else colors.bgSecondary)
                        .border(1.dp, if (isSelected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable { onSelect(option) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = labelOf(option),
                        color = if (isSelected) colors.btnTintedText else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun NullableBooleanFilterRow(
    title: String,
    value: Boolean?,
    trueLabel: String,
    falseLabel: String,
    onValueChange: (Boolean?) -> Unit,
    showTrueOption: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    val anyLabel = stringResource(R.string.filter_any)
    val options = buildList {
        add(null to anyLabel)
        add(false to falseLabel)
        if (showTrueOption) {
            add(true to trueLabel)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { (optionValue, label) ->
                val active = value == optionValue
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (active) colors.tint else colors.bgSecondary)
                        .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable { onValueChange(optionValue) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) colors.btnTintedText else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun NumericFilterField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(KurozoraDimens.ShapeMd)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(stringResource(R.string.filter_any), color = colors.textSecondary.copy(alpha = 0.6f), fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(color = colors.textPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(colors.tint),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
