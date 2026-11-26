package app.kurozora.ui.screens.schedule

import kotlinx.datetime.DayOfWeek
import kurozorakit.data.enums.KKScheduleType
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.show.Show

data class ScheduleDayOption(
    val dayOfWeek: DayOfWeek,
    val shortLabel: String,
    val fullLabel: String,
    val dateString: String,     // YYYY-MM-DD for API query
    val displayDate: String,    // e.g. "Nov 22"
    val isToday: Boolean = false,
)

data class ScheduleState(
    val selectedType: KKScheduleType = KKScheduleType.shows,
    val selectedDay: DayOfWeek = DayOfWeek.MONDAY,
    val selectedDate: String = "",
    val dayOptions: List<ScheduleDayOption> = emptyList(),
    val shows: List<Show> = emptyList(),
    val literatures: List<Literature> = emptyList(),
    val games: List<Game> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
) {
    val activeCount: Int
        get() = when (selectedType) {
            KKScheduleType.shows -> shows.size
            KKScheduleType.literatures -> literatures.size
            KKScheduleType.games -> games.size
        }

    val selectedDayOption: ScheduleDayOption?
        get() = dayOptions.firstOrNull { it.dayOfWeek == selectedDay }
}
