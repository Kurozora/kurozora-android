package app.kurozora.widget

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import app.kurozora.ui.theme.KurozoraColorTokens
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.data.models.show.Show
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Serializable
data class WidgetShowItem(
    val showId: String,
    val title: String,
    val subtitle: String = "",
    val airTimeLabel: String = "",
    val nextBroadcastEpochSeconds: Long? = null,
)

@Serializable
data class KurozoraWidgetSnapshot(
    val dateIso: String = "",
    val dateLabel: String = "Today",
    val updatedAtEpochMs: Long = 0L,
    val isAuthenticated: Boolean = false,
    val bgPrimaryArgb: Int = DEFAULT_BG_PRIMARY_ARGB,
    val bgSecondaryArgb: Int = DEFAULT_BG_SECONDARY_ARGB,
    val tintArgb: Int = DEFAULT_TINT_ARGB,
    val textPrimaryArgb: Int = DEFAULT_TEXT_PRIMARY_ARGB,
    val textSecondaryArgb: Int = DEFAULT_TEXT_SECONDARY_ARGB,
    val todaySchedule: List<WidgetShowItem> = emptyList(),
    val upNextReminders: List<WidgetShowItem> = emptyList(),
) {
    companion object {
        const val DEFAULT_BG_PRIMARY_ARGB: Int = 0xFF353A50.toInt()
        const val DEFAULT_BG_SECONDARY_ARGB: Int = 0xFF454F63.toInt()
        const val DEFAULT_TINT_ARGB: Int = 0xFFFF9300.toInt()
        const val DEFAULT_TEXT_PRIMARY_ARGB: Int = 0xFFEEEEEE.toInt()
        const val DEFAULT_TEXT_SECONDARY_ARGB: Int = 0xFFAFAFAF.toInt()
    }
}

interface WidgetSnapshotStorage {
    fun readRaw(): String?
    fun writeRawAtomic(content: String)
}

/**
 * Atomic file-backed storage writing `*.tmp` followed by `renameTo` so the Glance widget
 * never observes a half-written JSON file.
 */
class FileWidgetSnapshotStorage(
    private val file: File,
) : WidgetSnapshotStorage {
    override fun readRaw(): String? = runCatching {
        if (file.exists()) file.readText(Charsets.UTF_8) else null
    }.getOrNull()

    override fun writeRawAtomic(content: String) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(parent ?: file.absoluteFile.parentFile, "${file.name}.tmp")
        tmpFile.writeText(content, Charsets.UTF_8)
        if (!tmpFile.renameTo(file)) {
            tmpFile.copyTo(file, overwrite = true)
            tmpFile.delete()
        }
    }
}

/**
 * Pure JVM-testable local snapshot store for [KurozoraScheduleWidget].
 */
class WidgetSnapshotStore(
    private val storage: WidgetSnapshotStorage,
) {
    constructor(context: Context) : this(
        FileWidgetSnapshotStorage(File(context.filesDir, SNAPSHOT_FILE_NAME))
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    @Synchronized
    fun read(): KurozoraWidgetSnapshot {
        val raw = storage.readRaw()?.takeIf { it.isNotBlank() } ?: return KurozoraWidgetSnapshot()
        return runCatching {
            json.decodeFromString<KurozoraWidgetSnapshot>(raw)
        }.getOrDefault(KurozoraWidgetSnapshot())
    }

    @Synchronized
    fun write(snapshot: KurozoraWidgetSnapshot) {
        runCatching {
            storage.writeRawAtomic(json.encodeToString(snapshot))
        }
    }

    @Synchronized
    fun update(transform: (KurozoraWidgetSnapshot) -> KurozoraWidgetSnapshot): KurozoraWidgetSnapshot {
        val next = transform(read())
        write(next)
        return next
    }

    fun updateThemePalette(tokens: KurozoraColorTokens): KurozoraWidgetSnapshot = update { current ->
        current.copy(
            bgPrimaryArgb = tokens.bgPrimary.toArgb(),
            bgSecondaryArgb = tokens.bgSecondary.toArgb(),
            tintArgb = tokens.tint.toArgb(),
            textPrimaryArgb = tokens.textPrimary.toArgb(),
            textSecondaryArgb = tokens.textSecondary.toArgb(),
        )
    }

    fun updateTodaySchedule(
        shows: List<Show>,
        dateIso: String,
        dateLabel: String,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): KurozoraWidgetSnapshot = update { current ->
        current.copy(
            dateIso = dateIso,
            dateLabel = dateLabel.ifBlank { "Today" },
            updatedAtEpochMs = nowEpochMs,
            todaySchedule = buildWidgetShowItems(
                shows = shows,
                limit = MAX_TODAY_SCHEDULE_ITEMS,
                nowEpochMs = nowEpochMs,
                zoneId = zoneId,
                locale = locale,
            ),
        )
    }

    fun updateUpNextReminders(
        shows: List<Show>,
        isAuthenticated: Boolean,
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): KurozoraWidgetSnapshot = update { current ->
        current.copy(
            isAuthenticated = isAuthenticated,
            updatedAtEpochMs = nowEpochMs,
            upNextReminders = if (isAuthenticated) {
                buildWidgetShowItems(
                    shows = shows,
                    limit = MAX_UP_NEXT_REMINDER_ITEMS,
                    nowEpochMs = nowEpochMs,
                    zoneId = zoneId,
                    locale = locale,
                )
            } else {
                emptyList()
            },
        )
    }

    companion object {
        const val SNAPSHOT_FILE_NAME = "kurozora_widget_snapshot.json"
        const val MAX_TODAY_SCHEDULE_ITEMS = 6
        const val MAX_UP_NEXT_REMINDER_ITEMS = 4
    }
}

/**
 * Pure JVM-testable helper sorting shows by upcoming broadcast time and formatting clean
 * compact metadata & local air time labels for the Glance Home Screen widget.
 */
fun buildWidgetShowItems(
    shows: List<Show>,
    limit: Int,
    nowEpochMs: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): List<WidgetShowItem> {
    if (limit <= 0 || shows.isEmpty()) return emptyList()
    val nowSeconds = nowEpochMs / 1_000L
    val todayDate = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
    val timeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    val dayTimeFormatter = DateTimeFormatter.ofPattern("EEE · HH:mm", locale)

    return shows
        .distinctBy { it.id }
        .sortedWith(
            compareBy<Show>(
                { show ->
                    val ts = show.attributes.nextBroadcastAt?.epochSeconds
                    when {
                        ts != null && ts >= nowSeconds -> 0
                        ts != null -> 1
                        else -> 2
                    }
                },
                { show -> show.attributes.nextBroadcastAt?.epochSeconds ?: Long.MAX_VALUE },
                { show -> show.attributes.title.lowercase(locale) },
            )
        )
        .take(limit)
        .map { show ->
            val attrs = show.attributes
            val nextEpochSec = attrs.nextBroadcastAt?.epochSeconds
            val airTimeLabel = when {
                nextEpochSec != null -> runCatching {
                    val zoned = Instant.ofEpochSecond(nextEpochSec).atZone(zoneId)
                    if (zoned.toLocalDate() == todayDate) {
                        zoned.toLocalTime().format(timeFormatter)
                    } else {
                        zoned.format(dayTimeFormatter)
                    }
                }.getOrDefault("")
                !attrs.airDay.isNullOrBlank() -> attrs.airDay.orEmpty()
                else -> attrs.status.name.ifBlank { "" }
            }

            val subtitle = listOfNotNull(
                attrs.studio?.takeIf { it.isNotBlank() },
                attrs.type.name.takeIf { it.isNotBlank() },
                attrs.episodeCount.takeIf { it > 0 }?.let { "$it ep" },
            ).take(2).joinToString(" · ")

            WidgetShowItem(
                showId = show.id,
                title = attrs.title.trim().ifBlank { "Untitled Anime" },
                subtitle = subtitle,
                airTimeLabel = airTimeLabel,
                nextBroadcastEpochSeconds = nextEpochSec,
            )
        }
}
