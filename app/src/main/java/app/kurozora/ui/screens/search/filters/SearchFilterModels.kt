package app.kurozora.ui.screens.search.filters

import app.kurozora.core.util.TriState
import kurozorakit.data.enums.AstrologicalSign
import kurozorakit.data.enums.CharacterStatus
import kurozorakit.data.enums.CountryOfOrigin
import kurozorakit.data.enums.DayOfWeek
import kurozorakit.data.enums.GameStatus
import kurozorakit.data.enums.GameType
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.KKSearchFilter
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
import kurozorakit.data.models.search.filters.CharacterFilter
import kurozorakit.data.models.search.filters.EpisodeFilter
import kurozorakit.data.models.search.filters.FilterValue
import kurozorakit.data.models.search.filters.GameFilter
import kurozorakit.data.models.search.filters.LiteratureFilter
import kurozorakit.data.models.search.filters.PersonFilter
import kurozorakit.data.models.search.filters.ShowFilter
import kurozorakit.data.models.search.filters.StudioFilter
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Returns `true` ONLY when the user is signed in AND has explicitly opted into the `R18+`
 * TV rating preference. Used to gate the "NSFW Only" search filter option for Google Play compliance.
 */
fun canShowNsfwFilter(
    isAuthenticated: Boolean,
    selectedTvRating: String,
): Boolean = isAuthenticated && selectedTvRating.trim().startsWith("R18+", ignoreCase = true)

/**
 * Converts a synchronous [TriState] selection map into an SDK [FilterValue]
 * containing comma-separated include/exclude IDs, or `null` when nothing is selected.
 */
fun <E> triStateToFilterValue(
    map: Map<E, TriState>,
    idSelector: (E) -> String,
): FilterValue? {
    val include = map.entries
        .filter { it.value == TriState.INCLUDE }
        .map { idSelector(it.key) }
    val exclude = map.entries
        .filter { it.value == TriState.EXCLUDE }
        .map { idSelector(it.key) }
    return if (include.isEmpty() && exclude.isEmpty()) {
        null
    } else {
        FilterValue(
            include = include.takeIf { it.isNotEmpty() }?.joinToString(","),
            exclude = exclude.takeIf { it.isNotEmpty() }?.joinToString(","),
        )
    }
}

/**
 * Cycles an item inside a [TriState] map synchronously (`NONE -> INCLUDE -> EXCLUDE -> NONE`),
 * removing `NONE` entries so empty maps remain cleanly equal to `emptyMap()`.
 */
fun <E> Map<E, TriState>.cycleTriState(item: E): Map<E, TriState> {
    val next = (this[item] ?: TriState.NONE).next()
    return if (next == TriState.NONE) this - item else this + (item to next)
}

/**
 * Toggles an item inside a multi-select [Set] synchronously.
 */
fun <E> Set<E>.toggleMembership(item: E): Set<E> =
    if (item in this) this - item else this + item

private fun parseStartYearEpochSeconds(yearText: String): Long? {
    val year = yearText.trim().toIntOrNull()?.takeIf { it in 1900..2100 } ?: return null
    return LocalDate.of(year, 1, 1).atStartOfDay(ZoneOffset.UTC).toEpochSecond()
}

private fun parseEndYearEpochSeconds(yearText: String): Long? {
    val year = yearText.trim().toIntOrNull()?.takeIf { it in 1900..2100 } ?: return null
    return LocalDate.of(year, 12, 31).atTime(23, 59, 59).toEpochSecond(ZoneOffset.UTC)
}

data class ShowFilterDraft(
    val mediaType: Map<ShowType, TriState> = emptyMap(),
    val status: Map<ShowStatus, TriState> = emptyMap(),
    val tvRating: Map<TVRating, TriState> = emptyMap(),
    val airSeason: Map<SeasonOfYear, TriState> = emptyMap(),
    val source: Map<SourceType, TriState> = emptyMap(),
    val countryOfOrigin: Map<CountryOfOrigin, TriState> = emptyMap(),
    val airDay: DayOfWeek? = null,
    val isNSFW: Boolean? = null,
    val startedYear: String = "",
    val endedYear: String = "",
    val libraryStatus: Map<KKLibrary.Status, TriState> = emptyMap(),
) {
    fun activeCount(includeLibrary: Boolean = false): Int {
        var count = 0
        if (mediaType.isNotEmpty()) count++
        if (status.isNotEmpty()) count++
        if (tvRating.isNotEmpty()) count++
        if (airSeason.isNotEmpty()) count++
        if (source.isNotEmpty()) count++
        if (countryOfOrigin.isNotEmpty()) count++
        if (airDay != null) count++
        if (isNSFW != null) count++
        if (parseStartYearEpochSeconds(startedYear) != null) count++
        if (parseEndYearEpochSeconds(endedYear) != null) count++
        if (includeLibrary && libraryStatus.isNotEmpty()) count++
        return count
    }

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Show? {
        val filter = ShowFilter(
            airDay = airDay?.rawValue?.toString(),
            airSeason = triStateToFilterValue(airSeason) { it.rawValue.toString() },
            countryOfOrigin = triStateToFilterValue(countryOfOrigin) { it.rawValue.toString() },
            isNSFW = isNSFW,
            startedAt = parseStartYearEpochSeconds(startedYear),
            endedAt = parseEndYearEpochSeconds(endedYear),
            mediaType = triStateToFilterValue(mediaType) { it.rawValue.toString() },
            source = triStateToFilterValue(source) { it.rawValue.toString() },
            status = triStateToFilterValue(status) { it.rawValue.toString() },
            tvRating = triStateToFilterValue(tvRating) { it.rawValue.toString() },
            libraryStatus = if (forLibrary) {
                triStateToFilterValue(libraryStatus) { it.value.toString() }
            } else {
                null
            },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Show(filter)
    }
}

data class LiteratureFilterDraft(
    val mediaType: Map<LiteratureType, TriState> = emptyMap(),
    val status: Map<LiteratureStatus, TriState> = emptyMap(),
    val tvRating: Map<TVRating, TriState> = emptyMap(),
    val publicationSeason: Map<SeasonOfYear, TriState> = emptyMap(),
    val source: Map<SourceType, TriState> = emptyMap(),
    val countryOfOrigin: Map<CountryOfOrigin, TriState> = emptyMap(),
    val isNSFW: Boolean? = null,
    val startedYear: String = "",
    val endedYear: String = "",
    val libraryStatus: Map<KKLibrary.Status, TriState> = emptyMap(),
) {
    fun activeCount(includeLibrary: Boolean = false): Int {
        var count = 0
        if (mediaType.isNotEmpty()) count++
        if (status.isNotEmpty()) count++
        if (tvRating.isNotEmpty()) count++
        if (publicationSeason.isNotEmpty()) count++
        if (source.isNotEmpty()) count++
        if (countryOfOrigin.isNotEmpty()) count++
        if (isNSFW != null) count++
        if (parseStartYearEpochSeconds(startedYear) != null) count++
        if (parseEndYearEpochSeconds(endedYear) != null) count++
        if (includeLibrary && libraryStatus.isNotEmpty()) count++
        return count
    }

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Literature? {
        val filter = LiteratureFilter(
            publicationSeason = triStateToFilterValue(publicationSeason) { it.rawValue.toString() },
            countryOfOrigin = triStateToFilterValue(countryOfOrigin) { it.rawValue.toString() },
            startedAt = parseStartYearEpochSeconds(startedYear),
            endedAt = parseEndYearEpochSeconds(endedYear),
            isNSFW = isNSFW,
            mediaType = triStateToFilterValue(mediaType) { it.rawValue.toString() },
            source = triStateToFilterValue(source) { it.rawValue.toString() },
            status = triStateToFilterValue(status) { it.rawValue.toString() },
            tvRating = triStateToFilterValue(tvRating) { it.rawValue.toString() },
            libraryStatus = if (forLibrary) {
                triStateToFilterValue(libraryStatus) { it.value.toString() }
            } else {
                null
            },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Literature(filter)
    }
}

data class GameFilterDraft(
    val mediaType: Map<GameType, TriState> = emptyMap(),
    val status: Map<GameStatus, TriState> = emptyMap(),
    val tvRating: Map<TVRating, TriState> = emptyMap(),
    val publicationSeason: Map<SeasonOfYear, TriState> = emptyMap(),
    val source: Map<SourceType, TriState> = emptyMap(),
    val countryOfOrigin: Map<CountryOfOrigin, TriState> = emptyMap(),
    val isNSFW: Boolean? = null,
    val publishedYear: String = "",
) {
    fun activeCount(): Int {
        var count = 0
        if (mediaType.isNotEmpty()) count++
        if (status.isNotEmpty()) count++
        if (tvRating.isNotEmpty()) count++
        if (publicationSeason.isNotEmpty()) count++
        if (source.isNotEmpty()) count++
        if (countryOfOrigin.isNotEmpty()) count++
        if (isNSFW != null) count++
        if (parseStartYearEpochSeconds(publishedYear) != null) count++
        return count
    }

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Game? {
        val filter = GameFilter(
            publicationSeason = triStateToFilterValue(publicationSeason) { it.rawValue.toString() },
            countryOfOrigin = triStateToFilterValue(countryOfOrigin) { it.rawValue.toString() },
            publishedAt = parseStartYearEpochSeconds(publishedYear),
            isNSFW = isNSFW,
            mediaType = triStateToFilterValue(mediaType) { it.rawValue.toString() },
            source = triStateToFilterValue(source) { it.rawValue.toString() },
            status = triStateToFilterValue(status) { it.rawValue.toString() },
            tvRating = triStateToFilterValue(tvRating) { it.rawValue.toString() },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Game(filter)
    }
}

data class EpisodeFilterDraft(
    val isFiller: Boolean? = null,
    val isSpecial: Boolean? = null,
    val isPremiere: Boolean? = null,
    val isFinale: Boolean? = null,
    val isNSFW: Boolean? = null,
    val tvRating: Set<TVRating> = emptySet(),
    val season: Set<SeasonOfYear> = emptySet(),
    val episodeNumber: String = "",
) {
    fun activeCount(): Int {
        var count = 0
        if (isFiller != null) count++
        if (isSpecial != null) count++
        if (isPremiere != null) count++
        if (isFinale != null) count++
        if (isNSFW != null) count++
        if (tvRating.isNotEmpty()) count++
        if (season.isNotEmpty()) count++
        if (episodeNumber.trim().toIntOrNull() != null) count++
        return count
    }

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Episode? {
        val filter = EpisodeFilter(
            isFiller = isFiller,
            isSpecial = isSpecial,
            isPremiere = isPremiere,
            isFinale = isFinale,
            isNSFW = isNSFW,
            number = episodeNumber.trim().toIntOrNull(),
            season = season.takeIf { it.isNotEmpty() }?.joinToString(",") { it.rawValue.toString() },
            tvRating = tvRating.takeIf { it.isNotEmpty() }?.joinToString(",") { it.rawValue.toString() },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Episode(filter)
    }
}

data class CharacterFilterDraft(
    val status: Set<CharacterStatus> = emptySet(),
    val astrologicalSign: Map<AstrologicalSign, TriState> = emptyMap(),
    val birthMonth: Month? = null,
    val birthDay: String = "",
    val age: String = "",
) {
    fun activeCount(): Int {
        var count = 0
        if (status.isNotEmpty()) count++
        if (astrologicalSign.isNotEmpty()) count++
        if (birthMonth != null) count++
        if (birthDay.trim().toIntOrNull() != null) count++
        if (age.trim().toIntOrNull() != null) count++
        return count
    }

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Character? {
        val filter = CharacterFilter(
            age = age.trim().toIntOrNull(),
            astrologicalSign = triStateToFilterValue(astrologicalSign) { it.rawValue.toString() },
            birthDay = birthDay.trim().toIntOrNull(),
            birthMonth = birthMonth?.rawValue,
            status = status.takeIf { it.isNotEmpty() }?.joinToString(",") { it.rawValue.toString() },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Character(filter)
    }
}

data class PersonFilterDraft(
    val astrologicalSign: Map<AstrologicalSign, TriState> = emptyMap(),
) {
    fun activeCount(): Int = if (astrologicalSign.isNotEmpty()) 1 else 0

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Person? {
        val filter = PersonFilter(
            astrologicalSign = triStateToFilterValue(astrologicalSign) { it.rawValue.toString() },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Person(filter)
    }
}

data class StudioFilterDraft(
    val type: Set<StudioType> = emptySet(),
    val tvRating: Set<TVRating> = emptySet(),
    val isNSFW: Boolean? = null,
    val address: String = "",
) {
    fun activeCount(): Int {
        var count = 0
        if (type.isNotEmpty()) count++
        if (tvRating.isNotEmpty()) count++
        if (isNSFW != null) count++
        if (address.isNotBlank()) count++
        return count
    }

    fun toSdkFilter(forLibrary: Boolean = false): KKSearchFilter.Studio? {
        val filter = StudioFilter(
            type = type.takeIf { it.isNotEmpty() }?.joinToString(",") { it.rawValue.toString() },
            tvRating = tvRating.takeIf { it.isNotEmpty() }?.joinToString(",") { it.rawValue.toString() },
            isNSFW = isNSFW,
            address = address.trim().ifBlank { null },
        )
        return if (filter.toFilterMap(forLibrary).isEmpty()) null else KKSearchFilter.Studio(filter)
    }
}

/**
 * Unified synchronous container for all server-side [KKSearchFilter] drafts across entity tabs.
 */
data class SearchFilterSet(
    val show: ShowFilterDraft = ShowFilterDraft(),
    val literature: LiteratureFilterDraft = LiteratureFilterDraft(),
    val game: GameFilterDraft = GameFilterDraft(),
    val episode: EpisodeFilterDraft = EpisodeFilterDraft(),
    val character: CharacterFilterDraft = CharacterFilterDraft(),
    val person: PersonFilterDraft = PersonFilterDraft(),
    val studio: StudioFilterDraft = StudioFilterDraft(),
) {
    fun supportsServerFilters(type: KKSearchType?): Boolean = when (type) {
        KKSearchType.shows,
        KKSearchType.literatures,
        KKSearchType.games,
        KKSearchType.episodes,
        KKSearchType.characters,
        KKSearchType.people,
        KKSearchType.studios -> true
        // SDK's SongFilter and UserFilter return emptyMap(); All overview spans multiple schemas.
        KKSearchType.songs,
        KKSearchType.users,
        null -> false
    }

    fun activeCountFor(type: KKSearchType?, forLibrary: Boolean = false): Int = when (type) {
        KKSearchType.shows -> show.activeCount(forLibrary)
        KKSearchType.literatures -> literature.activeCount(forLibrary)
        KKSearchType.games -> game.activeCount()
        KKSearchType.episodes -> episode.activeCount()
        KKSearchType.characters -> character.activeCount()
        KKSearchType.people -> person.activeCount()
        KKSearchType.studios -> studio.activeCount()
        KKSearchType.songs, KKSearchType.users, null -> 0
    }

    fun toSdkFilter(type: KKSearchType?, forLibrary: Boolean = false): KKSearchFilter? = when (type) {
        KKSearchType.shows -> show.toSdkFilter(forLibrary)
        KKSearchType.literatures -> literature.toSdkFilter(forLibrary)
        KKSearchType.games -> game.toSdkFilter(forLibrary)
        KKSearchType.episodes -> episode.toSdkFilter(forLibrary)
        KKSearchType.characters -> character.toSdkFilter(forLibrary)
        KKSearchType.people -> person.toSdkFilter(forLibrary)
        KKSearchType.studios -> studio.toSdkFilter(forLibrary)
        KKSearchType.songs, KKSearchType.users, null -> null
    }

    fun sanitizedForNsfwAccess(allowNsfwFilter: Boolean): SearchFilterSet =
        if (allowNsfwFilter) {
            this
        } else {
            copy(
                show = if (show.isNSFW == true) show.copy(isNSFW = null) else show,
                literature = if (literature.isNSFW == true) literature.copy(isNSFW = null) else literature,
                game = if (game.isNSFW == true) game.copy(isNSFW = null) else game,
                episode = if (episode.isNSFW == true) episode.copy(isNSFW = null) else episode,
                studio = if (studio.isNSFW == true) studio.copy(isNSFW = null) else studio,
            )
        }

    fun resetFor(type: KKSearchType?): SearchFilterSet = when (type) {
        KKSearchType.shows -> copy(show = ShowFilterDraft())
        KKSearchType.literatures -> copy(literature = LiteratureFilterDraft())
        KKSearchType.games -> copy(game = GameFilterDraft())
        KKSearchType.episodes -> copy(episode = EpisodeFilterDraft())
        KKSearchType.characters -> copy(character = CharacterFilterDraft())
        KKSearchType.people -> copy(person = PersonFilterDraft())
        KKSearchType.studios -> copy(studio = StudioFilterDraft())
        KKSearchType.songs, KKSearchType.users -> this
        null -> SearchFilterSet()
    }
}
