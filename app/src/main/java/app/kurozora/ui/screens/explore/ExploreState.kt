package app.kurozora.ui.screens.explore

import app.kurozora.ui.screens.airseason.AirSeasonState
import java.net.URLEncoder
import kurozorakit.data.models.explore.ExploreCategory
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.theme.Theme

enum class ItemType {
    Show,
    Literature,
    Game,
    Episode,
    Season,
    Song,
    Character,
    Person,
    Studio,
    Genre,
    Theme,
    Review,
    User,
    Recap,
    Cast,
    Staff,
    Video,
    MuseumYear,
    MuseumItem,
}

data class ExploreState(
    val categories: List<ExploreCategory> = emptyList(),
    val categoryItemIdentities: Map<String, List<String>> = emptyMap(),
    val categoryItems: Map<String, Map<String, Any>> = emptyMap(),
    val featuredShows: List<Show> = emptyList(),
    val moreToExploreLinks: List<Pair<String, String>> = listOf(
        "Browse by Season" to "/anime/seasons",
        "Top Charts" to "/charts",
        "Trailers" to "/trailers",
        "Anime Museum" to "/museum/anime",
        "Surprise Me" to "/random/anime",
    ),
    val isHeroAutoPlaying: Boolean = true,
    val activeHeroSlide: Int = 0,
    val genre: Genre? = null,
    val theme: Theme? = null,
    val filterGenreId: String? = null,
    val filterThemeId: String? = null,
    val filterTitle: String? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val isOffline: Boolean = false,
)

private val SEASON_YEAR_REGEX = Regex("""(?i)\b(winter|spring|summer|fall|autumn)[-\s]+(19\d{2}|20\d{2})\b""")
private val YEAR_SEASON_REGEX = Regex("""(?i)\b(19\d{2}|20\d{2})[-\s]+(winter|spring|summer|fall|autumn)\b""")
private val SEASON_NAME_REGEX = Regex("""(?i)\b(winter|spring|summer|fall|autumn)\b""")
private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

private fun normalizeSeasonSlug(raw: String): String =
    when (raw.lowercase()) {
        "autumn" -> "fall"
        else -> raw.lowercase()
    }

private fun parseSeasonYearPair(text: String?): Pair<String, Int>? {
    if (text.isNullOrBlank()) return null
    SEASON_YEAR_REGEX.find(text)?.let { match ->
        return normalizeSeasonSlug(match.groupValues[1]) to match.groupValues[2].toInt()
    }
    YEAR_SEASON_REGEX.find(text)?.let { match ->
        return normalizeSeasonSlug(match.groupValues[2]) to match.groupValues[1].toInt()
    }
    return null
}

/**
 * Resolves the canonical in-app destination route for an [ExploreCategory] shelf's `"See All"` button:
 * 1. Genres shelf -> `/genres` (full catalog via `genre().getGenres()`)
 * 2. Themes shelf -> `/themes` (full catalog via `theme().getThemes()`)
 * 3. Seasonal shelves (`Fall 2026`, `Winter 2027`, etc.) -> `/{mediaType}/seasons/{year}/{season}` (`AirSeasonScreen`)
 * 4. All other shelves -> `/explore/{id}?title={encodedTitle}` (`ItemListScreen`)
 */
fun resolveExploreCategorySeeAllRoute(category: ExploreCategory): String {
    val attrs = category.attributes
    val rel = category.relationships

    // 1. Genres Shelf
    if (
        attrs.type.equals("genres", ignoreCase = true) ||
        attrs.slug.equals("genres", ignoreCase = true) ||
        rel?.genres?.data?.isNotEmpty() == true
    ) {
        return "/genres"
    }

    // 2. Themes Shelf
    if (
        attrs.type.equals("themes", ignoreCase = true) ||
        attrs.slug.equals("themes", ignoreCase = true) ||
        rel?.themes?.data?.isNotEmpty() == true
    ) {
        return "/themes"
    }

    // 3. Dynamic Seasonal Shelf (e.g., Fall 2026, Winter 2027, Spring 2027)
    val typeLower = attrs.type.lowercase()
    val slugLower = attrs.slug.lowercase()
    val secondarySlug = attrs.secondarySlug.orEmpty()
    val secondarySlugLower = secondarySlug.lowercase()
    val descLower = attrs.description.orEmpty().lowercase()

    val isSeasonalCategory =
        typeLower == "anime-season" ||
            typeLower == "literatures-season" ||
            typeLower == "games-season" ||
            typeLower.contains("season") ||
            slugLower.contains("season") ||
            secondarySlugLower.contains("season") ||
            SEASON_YEAR_REGEX.containsMatchIn(attrs.slug) ||
            YEAR_SEASON_REGEX.containsMatchIn(attrs.slug) ||
            (secondarySlug.isNotBlank() && (SEASON_YEAR_REGEX.containsMatchIn(secondarySlug) || YEAR_SEASON_REGEX.containsMatchIn(secondarySlug))) ||
            SEASON_YEAR_REGEX.containsMatchIn(attrs.title) ||
            YEAR_SEASON_REGEX.containsMatchIn(attrs.title) ||
            descLower.contains("a season packed") ||
            (descLower.contains("season") && SEASON_NAME_REGEX.containsMatchIn(attrs.title))

    if (isSeasonalCategory) {
        val candidates = listOf(attrs.title, attrs.slug, secondarySlug, attrs.description.orEmpty())
        val parsedPair = candidates.firstNotNullOfOrNull { parseSeasonYearPair(it) }
        val seasonSlug = parsedPair?.first
            ?: candidates.firstNotNullOfOrNull { text ->
                SEASON_NAME_REGEX.find(text)?.groupValues?.getOrNull(1)?.let(::normalizeSeasonSlug)
            }
            ?: AirSeasonState.currentCalendarSeason().name.lowercase()
        val year = parsedPair?.second
            ?: candidates.firstNotNullOfOrNull { text ->
                YEAR_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            ?: AirSeasonState.currentCalendarYear()

        val mediaType = when {
            typeLower == "literatures-season" ||
                typeLower.contains("literature") ||
                typeLower.contains("manga") ||
                rel?.literatures?.data?.isNotEmpty() == true -> "manga"
            typeLower == "games-season" ||
                typeLower.contains("game") ||
                rel?.games?.data?.isNotEmpty() == true -> "games"
            else -> "anime"
        }
        return "/$mediaType/seasons/$year/$seasonSlug"
    }

    // 4. Default Explore Category list
    val encodedTitle = URLEncoder.encode(attrs.title, "UTF-8").replace("+", "%20")
    return "/explore/${category.id}?title=$encodedTitle"
}
