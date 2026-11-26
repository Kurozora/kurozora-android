package app.kurozora.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.core.offline.LocalSnapshotCache
import app.kurozora.core.offline.OfflineSyncCoordinator
import app.kurozora.core.offline.ScheduleSnapshot
import app.kurozora.core.offline.isOfflineOrTransportError
import app.kurozora.core.settings.AccountManager
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.widget.WidgetSyncBridge
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import java.time.DayOfWeek as JavaDayOfWeek
import java.time.Month as JavaMonth
import java.time.format.TextStyle
import java.util.Locale
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKScheduleType
import kurozorakit.shared.Result

/**
 * `ScheduleViewModel` querying real daily broadcast/release schedules from
 * `kurozoraKit.schedule().getSchedule(type, date)` across Anime (`shows`),
 * Manga (`literatures`), and Games (`games`) for any selected weekday,
 * with stale-while-revalidate offline caching via [LocalSnapshotCache].
 */
class ScheduleViewModel(
    private val kurozoraKit: KurozoraKit,
    private val accountManager: AccountManager? = null,
    private val localSnapshotCache: LocalSnapshotCache? = null,
    private val offlineSyncCoordinator: OfflineSyncCoordinator? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<ScheduleState> = _state.asStateFlow()

    private var fetchJob: Job? = null

    init {
        val initial = _state.value
        fetchSchedule(date = initial.selectedDate, type = initial.selectedType)
        if (offlineSyncCoordinator != null) {
            viewModelScope.launch {
                offlineSyncCoordinator.syncCompletedEvents.collect { syncedCount ->
                    if (syncedCount > 0) {
                        refresh()
                    }
                }
            }
        }
    }

    private fun activeScope(): String =
        LocalSnapshotCache.scopeForAccount(accountManager?.activeAccount?.value?.id)

    private fun initialState(): ScheduleState {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val options = buildWeekOptions(today)
        val todayOption = options.firstOrNull { it.isToday } ?: options.first()
        return ScheduleState(
            selectedType = KKScheduleType.shows,
            selectedDay = todayOption.dayOfWeek,
            selectedDate = todayOption.dateString,
            dayOptions = options,
        )
    }

    fun selectType(type: KKScheduleType) {
        val current = _state.value
        if (current.selectedType == type && current.errorMessage == null && !current.isLoading) return
        _state.update { it.copy(selectedType = type) }
        fetchSchedule(date = current.selectedDate, type = type)
    }

    fun selectDay(day: DayOfWeek) {
        val current = _state.value
        val option = current.dayOptions.firstOrNull { it.dayOfWeek == day }
            ?: buildWeekOptions(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date)
                .first { it.dayOfWeek == day }
        if (current.selectedDay == day && current.selectedDate == option.dateString && current.errorMessage == null && !current.isLoading) {
            return
        }
        _state.update {
            it.copy(
                selectedDay = day,
                selectedDate = option.dateString,
            )
        }
        fetchSchedule(date = option.dateString, type = current.selectedType)
    }

    fun refresh() {
        val current = _state.value
        fetchSchedule(date = current.selectedDate, type = current.selectedType, isRefresh = true)
    }

    fun fetchSchedule(
        date: String = _state.value.selectedDate,
        type: KKScheduleType = _state.value.selectedType,
        isRefresh: Boolean = false,
    ) {
        val resolvedDate = date.ifBlank {
            formatIsoDate(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date)
        }
        val scope = activeScope()
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val cached = localSnapshotCache?.readSchedule(scope, type, resolvedDate)
            if (cached != null) {
                val snap = cached.data
                _state.update {
                    it.copy(
                        selectedType = type,
                        selectedDate = resolvedDate,
                        shows = if (type == KKScheduleType.shows) snap.shows else it.shows,
                        literatures = if (type == KKScheduleType.literatures) snap.literatures else it.literatures,
                        games = if (type == KKScheduleType.games) snap.games else it.games,
                        isLoading = false,
                        isRefreshing = isRefresh,
                        errorMessage = null,
                    )
                }
            } else {
                _state.update {
                    val keepContent = isRefresh && it.activeCount > 0
                    it.copy(
                        selectedType = type,
                        selectedDate = resolvedDate,
                        isLoading = !keepContent,
                        isRefreshing = isRefresh,
                        errorMessage = null,
                    )
                }
            }

            when (val result = kurozoraKit.schedule().getSchedule(type = type, date = resolvedDate)) {
                is Result.Success -> {
                    val entries = result.data.data
                    val shows = entries
                        .flatMap { it.relationships.shows?.data.orEmpty() }
                        .distinctBy { it.id }
                    val literatures = entries
                        .flatMap { it.relationships.literatures?.data.orEmpty() }
                        .distinctBy { it.id }
                    val games = entries
                        .flatMap { it.relationships.games?.data.orEmpty() }
                        .distinctBy { it.id }

                    _state.update {
                        it.copy(
                            shows = shows,
                            literatures = literatures,
                            games = games,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                    localSnapshotCache?.writeSchedule(
                        scope = scope,
                        type = type,
                        dateIso = resolvedDate,
                        snapshot = ScheduleSnapshot(
                            dateIso = resolvedDate,
                            type = type.name,
                            shows = shows,
                            literatures = literatures,
                            games = games,
                        ),
                    )
                    val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
                    val todayIso = formatIsoDate(today)
                    if (type == KKScheduleType.shows && resolvedDate == todayIso) {
                        val todayOption = _state.value.dayOptions.firstOrNull { it.dateString == todayIso }
                        val dateLabel = todayOption?.let { "${it.shortLabel.lowercase().replaceFirstChar { c -> c.uppercase() }}, ${it.displayDate}" }
                            ?: "Today"
                        WidgetSyncBridge.onTodayScheduleLoaded(
                            shows = shows,
                            dateIso = todayIso,
                            dateLabel = dateLabel,
                        )
                    }
                }
                is Result.Error -> {
                    val isOffline = result.error.isOfflineOrTransportError()
                    val hasCachedContent = cached != null || (_state.value.selectedDate == resolvedDate && _state.value.activeCount > 0)
                    if (isOffline && hasCachedContent) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = null,
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = ErrorMessageProvider.getMessage(result.error),
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        fun buildWeekOptions(
            today: LocalDate,
            locale: Locale = Locale.getDefault(),
        ): List<ScheduleDayOption> {
            val orderedDays = listOf(
                DayOfWeek.MONDAY,
                DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY,
                DayOfWeek.FRIDAY,
                DayOfWeek.SATURDAY,
                DayOfWeek.SUNDAY,
            )
            val todayOrdinal = orderedDays.indexOf(today.dayOfWeek).coerceAtLeast(0)
            return orderedDays.mapIndexed { idx, dow ->
                val deltaDays = (idx - todayOrdinal + 7) % 7
                val targetDate = today.plus(DatePeriod(days = deltaDays))
                val javaDow = JavaDayOfWeek.valueOf(dow.name)
                val full = javaDow.getDisplayName(TextStyle.FULL, locale)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
                val short = javaDow.getDisplayName(TextStyle.SHORT, locale).uppercase(locale)
                val monthShort = JavaMonth.of(targetDate.monthNumber.coerceIn(1, 12))
                    .getDisplayName(TextStyle.SHORT, locale)
                ScheduleDayOption(
                    dayOfWeek = dow,
                    shortLabel = short,
                    fullLabel = full,
                    dateString = formatIsoDate(targetDate),
                    displayDate = "$monthShort ${targetDate.dayOfMonth}",
                    isToday = deltaDays == 0,
                )
            }
        }

        fun formatIsoDate(date: LocalDate): String {
            val month = date.monthNumber.toString().padStart(2, '0')
            val day = date.dayOfMonth.toString().padStart(2, '0')
            return "${date.year}-$month-$day"
        }
    }
}
