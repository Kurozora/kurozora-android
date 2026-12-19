package app.kurozora.core.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kurozorakit.data.enums.ViewingDatePrecision
import kurozorakit.data.models.episode.viewing.EpisodeViewing

/**
 * Pure date helpers for episode viewings (watch history).
 */
object ViewingDateSupport {

    /**
     * The `watched_at` epoch seconds to send for a viewing.
     *
     * @param dateUtcMillis The picked day as a Material date picker returns it (UTC midnight).
     * @return null for [ViewingDatePrecision.UNKNOWN]. A day-only viewing is sent at local noon,
     * which the server keeps on the same day in every time zone.
     */
    fun watchedAtSeconds(
        precision: ViewingDatePrecision,
        dateUtcMillis: Long,
        hour: Int,
        minute: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val date = Instant.ofEpochMilli(dateUtcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return when (precision) {
            ViewingDatePrecision.UNKNOWN -> null
            ViewingDatePrecision.DAY -> date.atTime(LocalTime.NOON).atZone(zone).toEpochSecond()
            ViewingDatePrecision.EXACT -> LocalDateTime.of(date, LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
                .atZone(zone).toEpochSecond()
        }
    }

    /** Clamps a picked moment so it is never in the future (the server rejects it). */
    fun clampToNow(seconds: Long?, nowSeconds: Long = System.currentTimeMillis() / 1000L): Long? =
        seconds?.coerceAtMost(nowSeconds)

    /** UTC-midnight millis of the local day of [epochSeconds], for seeding a date picker. */
    fun pickerMillisFor(epochSeconds: Long?, zone: ZoneId = ZoneId.systemDefault()): Long {
        val day = epochSeconds?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() } ?: LocalDate.now(zone)
        return day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    /** Local hour and minute of [epochSeconds] (now when null). */
    fun timeOf(epochSeconds: Long?, zone: ZoneId = ZoneId.systemDefault()): Pair<Int, Int> {
        val time = epochSeconds?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalTime() } ?: LocalTime.now(zone)
        return time.hour to time.minute
    }

    /**
     * The date label of a viewing, or null when it has no known date.
     */
    fun label(viewing: EpisodeViewing, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): String? {
        val seconds = viewing.attributes.watchedAtTimestamp ?: return null
        val moment = Instant.ofEpochSecond(seconds).atZone(zone)
        return when (viewing.attributes.datePrecision) {
            ViewingDatePrecision.UNKNOWN -> null
            ViewingDatePrecision.DAY -> moment.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
            ViewingDatePrecision.EXACT -> moment.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale))
        }
    }

    /** The local day a viewing belongs to in the journal; undated viewings have none. */
    fun journalDay(viewing: EpisodeViewing, zone: ZoneId = ZoneId.systemDefault()): LocalDate? {
        if (!viewing.attributes.isDated) return null
        val seconds = viewing.attributes.watchedAtTimestamp ?: return null
        return Instant.ofEpochSecond(seconds).atZone(zone).toLocalDate()
    }
}
