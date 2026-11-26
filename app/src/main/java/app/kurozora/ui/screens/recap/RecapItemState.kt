package app.kurozora.ui.screens.recap

import kurozorakit.data.models.character.Character
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.recap.item.RecapItem
import kurozorakit.data.models.recap.stat.RecapStat
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

data class RecapItemState(
    val currentYear: String = LocalDate.now().year.toString(),
    val currentMonth: Int = LocalDate.now().monthValue,
    val currentMonthName: String = LocalDate.now().month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
    val nextMonthName: String = LocalDate.now().plusMonths(1).month.getDisplayName(TextStyle.FULL, Locale.getDefault()),
    val isArchiveMode: Boolean = false,
    val showingArchiveGrid: Boolean = false,
    val initialYearParam: Int? = null,
    val initialMonthParam: Int? = null,
    val selectedYear: Int? = null,
    val selectedMonth: Int? = null,
    val recaps: List<Recap> = emptyList(),
    val selectedRecap: Recap? = null,
    val recapItems: List<RecapItem> = emptyList(),
    val recapStats: List<RecapStat> = emptyList(),
    val hydratedShows: Map<String, Show> = emptyMap(),
    val hydratedLiteratures: Map<String, Literature> = emptyMap(),
    val hydratedGames: Map<String, Game> = emptyMap(),
    val hydratedGenres: Map<String, Genre> = emptyMap(),
    val hydratedThemes: Map<String, Theme> = emptyMap(),
    val hydratedStudios: Map<String, Studio> = emptyMap(),
    val hydratedCharacters: Map<String, Character> = emptyMap(),
    val hydratedPeople: Map<String, Person> = emptyMap(),
    val isLoading: Boolean = false,
    val isLoadingDetails: Boolean = false,
    val errorMessage: String? = null,
    val detailsErrorMessage: String? = null,
) {
    /**
     * Distinct years available across fetched [recaps] (sorted descending),
     * always including [selectedYear] when present.
     */
    val availableYears: List<Int>
        get() = buildSet {
            recaps.forEach { if (it.attributes.year > 0) add(it.attributes.year) }
            selectedYear?.takeIf { it > 0 }?.let { add(it) }
        }.sortedDescending()

    /** Full-year recap (`month == 0`) for [year], if available. */
    fun yearlyRecapFor(year: Int): Recap? =
        recaps.firstOrNull { it.attributes.year == year && it.attributes.month == 0 }

    /** Monthly recaps (`month in 1..12`) for [year], sorted chronologically (Jan..Dec). */
    fun monthlyRecapsFor(year: Int): List<Recap> =
        recaps.filter { it.attributes.year == year && it.attributes.month in 1..12 }
            .sortedBy { it.attributes.month }

    companion object {
        fun monthDisplayName(month: Int, locale: Locale = Locale.getDefault()): String =
            if (month in 1..12) Month.of(month).getDisplayName(TextStyle.FULL, locale) else "Year"

        fun monthShortDisplayName(month: Int, locale: Locale = Locale.getDefault()): String =
            if (month in 1..12) Month.of(month).getDisplayName(TextStyle.SHORT, locale) else "Year"
    }
}
