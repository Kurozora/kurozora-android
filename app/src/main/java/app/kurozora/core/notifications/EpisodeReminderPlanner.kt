package app.kurozora.core.notifications

import kurozorakit.data.models.show.Show
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

data class PlannedEpisodeReminder(
    val showId: String,
    val showTitle: String,
    val broadcastEpochSeconds: Long,
    val triggerDelayMs: Long,
    val dedupeKey: String,
    val leadMinutes: Int,
)

/**
 * Pure JVM-testable planner for scheduling upcoming episode broadcast reminders
 * and pruning expired notification dedupe keys.
 */
object EpisodeReminderPlanner {
    const val DEFAULT_HORIZON_HOURS = 24L
    const val PAST_GRACE_MINUTES = 15L
    const val NOTIFIED_KEY_TTL_SECONDS = 48L * 3_600L

    fun buildDedupeKey(showId: String, broadcastEpochSeconds: Long): String =
        "$showId:$broadcastEpochSeconds"

    fun planUpcomingReminders(
        shows: List<Show>,
        nowEpochMs: Long,
        leadMinutes: Int,
        alreadyNotifiedKeys: Set<String>,
        horizonHours: Long = DEFAULT_HORIZON_HOURS,
    ): List<PlannedEpisodeReminder> {
        val safeLeadMinutes = leadMinutes.coerceAtLeast(0)
        val safeHorizonHours = horizonHours.coerceAtLeast(1L)
        val leadMs = safeLeadMinutes * 60_000L
        val windowStartMs = nowEpochMs - PAST_GRACE_MINUTES * 60_000L
        val windowEndMs = nowEpochMs + safeHorizonHours * 3_600_000L

        return shows
            .distinctBy { it.id }
            .mapNotNull { show ->
                val nextBroadcast = show.attributes.nextBroadcastAt ?: return@mapNotNull null
                val broadcastEpochSeconds = nextBroadcast.epochSeconds
                val broadcastEpochMs = nextBroadcast.toEpochMilliseconds()
                val triggerAtMs = broadcastEpochMs - leadMs
                if (triggerAtMs < windowStartMs || triggerAtMs > windowEndMs) {
                    return@mapNotNull null
                }

                val dedupeKey = buildDedupeKey(show.id, broadcastEpochSeconds)
                if (dedupeKey in alreadyNotifiedKeys) {
                    return@mapNotNull null
                }

                val title = show.attributes.title.trim().ifBlank { "Episode Reminder" }
                PlannedEpisodeReminder(
                    showId = show.id,
                    showTitle = title,
                    broadcastEpochSeconds = broadcastEpochSeconds,
                    triggerDelayMs = (triggerAtMs - nowEpochMs).coerceAtLeast(0L),
                    dedupeKey = dedupeKey,
                    leadMinutes = safeLeadMinutes,
                )
            }
            .sortedWith(compareBy<PlannedEpisodeReminder> { it.broadcastEpochSeconds }.thenBy { it.showId })
    }

    /**
     * Retains only valid `"showId:epochSec"` keys whose broadcast timestamp is within the last 48 hours
     * (or in the future), preventing unbounded growth of persisted notification dedupe history.
     */
    fun pruneExpiredNotifiedKeys(
        keys: Set<String>,
        nowEpochSeconds: Long,
    ): Set<String> {
        val cutoffSeconds = nowEpochSeconds - NOTIFIED_KEY_TTL_SECONDS
        return keys.filterTo(linkedSetOf()) { rawKey ->
            val separatorIdx = rawKey.lastIndexOf(':')
            if (separatorIdx <= 0 || separatorIdx >= rawKey.lastIndex) return@filterTo false
            val epochSec = rawKey.substring(separatorIdx + 1).toLongOrNull() ?: return@filterTo false
            epochSec >= cutoffSeconds
        }
    }

    fun formatLocalBroadcastTime(
        broadcastEpochSeconds: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String {
        return runCatching {
            val formatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            Instant.ofEpochSecond(broadcastEpochSeconds).atZone(zoneId).toLocalTime().format(formatter)
        }.getOrElse {
            Instant.ofEpochSecond(broadcastEpochSeconds).toString()
        }
    }

    fun formatReminderNotificationBody(
        broadcastEpochSeconds: Long,
        leadMinutes: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String {
        val localTime = formatLocalBroadcastTime(broadcastEpochSeconds, zoneId, locale)
        return when {
            leadMinutes <= 0 -> "New episode airing now ($localTime)"
            leadMinutes == 60 -> "New episode airs in 1 hour ($localTime)"
            else -> "New episode airs in $leadMinutes min ($localTime)"
        }
    }
}
