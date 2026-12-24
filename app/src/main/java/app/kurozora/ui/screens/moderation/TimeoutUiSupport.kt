package app.kurozora.ui.screens.moderation

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import app.kurozora.ui.R
import kurozorakit.data.enums.TimeoutDuration
import kurozorakit.data.enums.TimeoutReason
import kurozorakit.data.enums.UserRole
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.timeout.Timeout
import kurozorakit.data.models.user.timeout.TimeoutAppeal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

const val DEFAULT_COMMUNITY_GUIDELINES_URL = "https://kurozora.app/kb/guidelines"
const val TIMEOUT_APPEAL_MIN_LENGTH = 10
const val TIMEOUT_APPEAL_MAX_LENGTH = 2000
const val TIMEOUT_ISSUE_NOTE_MAX_LENGTH = 2000

/**
 * Target mode for the global [TimeoutDetailsModal].
 */
sealed interface TimeoutDetailsTarget {
    val timeout: Timeout

    data class Self(override val timeout: Timeout) : TimeoutDetailsTarget

    data class Staff(
        val user: User,
        override val timeout: Timeout,
    ) : TimeoutDetailsTarget
}

/**
 * Pure-JVM validation outcomes for [ContestTimeoutSheet].
 */
enum class AppealValidationError {
    TOO_SHORT,
    TOO_LONG,
}

/**
 * Pure-JVM countdown state matching `kurozora-app`'s `UserTimeout+UIKit.swift` intervals.
 */
enum class TimeoutCountdownUnit {
    PERMANENT,
    GENERIC,
    ENDING,
    DAYS,
    HOURS,
    MINUTES,
    SECONDS,
}

data class TimeoutCountdown(
    val unit: TimeoutCountdownUnit,
    val amount: Long = 0L,
)

@PluralsRes
fun TimeoutCountdownUnit.pluralRes(): Int? = when (this) {
    TimeoutCountdownUnit.DAYS -> R.plurals.timeout_banner_days
    TimeoutCountdownUnit.HOURS -> R.plurals.timeout_banner_hours
    TimeoutCountdownUnit.MINUTES -> R.plurals.timeout_banner_minutes
    TimeoutCountdownUnit.SECONDS -> R.plurals.timeout_banner_seconds
    else -> null
}

/**
 * Time window options for Staff Roll Back / Freeze endpoints (`sinceEpochSeconds`).
 */
enum class ModerationRollbackWindow(
    @param:StringRes val labelRes: Int,
    val secondsAgo: Long?,
) {
    ONE_HOUR(R.string.mod_window_hour, 3_600L),
    ONE_DAY(R.string.mod_window_day, 86_400L),
    ONE_WEEK(R.string.mod_window_week, 7L * 86_400L),
    ONE_MONTH(R.string.mod_window_month, 30L * 86_400L),
    ALL(R.string.mod_window_all, null);

    fun toSinceEpochSeconds(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Long =
        secondsAgo?.let { (nowEpochSeconds - it).coerceAtLeast(0L) } ?: 0L
}

val User.isModerator: Boolean
    get() = attributes.role in MODERATOR_ROLES

val User.isAdmin: Boolean
    get() = attributes.role in ADMIN_ROLES

val User.holdsAnyStaffRole: Boolean
    get() = attributes.role != null || attributes.isStaff

val User.activeTimeout: Timeout?
    get() = relationships?.timeout?.data?.firstOrNull()?.takeIf { it.isCurrentlyActive() }

private val MODERATOR_ROLES = setOf(UserRole.superAdmin, UserRole.admin, UserRole.mod)
private val ADMIN_ROLES = setOf(UserRole.superAdmin, UserRole.admin)

fun Timeout.isCurrentlyActive(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Boolean {
    if (attributes.isPermanent) return true
    val expiresAt = attributes.expiresAtTimestamp ?: return true
    return expiresAt > nowEpochSeconds
}

val Timeout.latestAppeal: TimeoutAppeal?
    get() = relationships?.appeal?.data?.firstOrNull()

/**
 * Client-side guard matching `kurozora-web`: once a staff member has answered an appeal
 * (`respondedAt != null`), prevent further edits from the app even though the server `update()`
 * endpoint does not currently reject them.
 */
val Timeout.canEditAppeal: Boolean
    get() {
        val appeal = latestAppeal ?: return false
        return appeal.attributes.respondedAtTimestamp == null
    }

val TimeoutAppeal.isAnswered: Boolean
    get() = attributes.respondedAtTimestamp != null

fun Timeout.computeCountdown(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): TimeoutCountdown {
    if (attributes.isPermanent) {
        return TimeoutCountdown(TimeoutCountdownUnit.PERMANENT)
    }
    val expiresAt = attributes.expiresAtTimestamp
        ?: return TimeoutCountdown(TimeoutCountdownUnit.GENERIC)
    val remaining = expiresAt - nowEpochSeconds
    if (remaining <= 0L) {
        return TimeoutCountdown(TimeoutCountdownUnit.ENDING)
    }
    return when {
        remaining >= 86_400L -> TimeoutCountdown(TimeoutCountdownUnit.DAYS, remaining / 86_400L)
        remaining >= 3_600L -> TimeoutCountdown(TimeoutCountdownUnit.HOURS, remaining / 3_600L)
        remaining >= 60L -> TimeoutCountdown(TimeoutCountdownUnit.MINUTES, remaining / 60L)
        else -> TimeoutCountdown(TimeoutCountdownUnit.SECONDS, remaining)
    }
}

/**
 * Matches `kurozora-app`'s adaptive refresh cadence so live banners never waste CPU.
 */
fun Timeout.nextCountdownRefreshDelayMillis(nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): Long? {
    if (attributes.isPermanent) return null
    val expiresAt = attributes.expiresAtTimestamp ?: return null
    val remaining = expiresAt - nowEpochSeconds
    return when {
        remaining <= 0L -> null
        remaining < 60L -> 1_000L
        remaining < 3_600L -> 30_000L
        else -> 300_000L
    }
}

@StringRes
fun TimeoutDuration.localizedLabelRes(): Int = when (this) {
    TimeoutDuration.oneHour -> R.string.timeout_duration_one_hour
    TimeoutDuration.oneDay -> R.string.timeout_duration_one_day
    TimeoutDuration.threeDays -> R.string.timeout_duration_three_days
    TimeoutDuration.sevenDays -> R.string.timeout_duration_seven_days
    TimeoutDuration.thirtyDays -> R.string.timeout_duration_thirty_days
    TimeoutDuration.permanent -> R.string.timeout_duration_permanent
}

@StringRes
fun TimeoutReason.localizedLabelRes(): Int = when (this) {
    TimeoutReason.spam -> R.string.timeout_reason_spam
    TimeoutReason.harassment -> R.string.timeout_reason_harassment
    TimeoutReason.nsfw -> R.string.timeout_reason_nsfw
    TimeoutReason.impersonation -> R.string.timeout_reason_impersonation
    TimeoutReason.hate -> R.string.timeout_reason_hate
    TimeoutReason.other -> R.string.timeout_reason_other
}

fun validateAppealMessage(raw: String): AppealValidationError? {
    val trimmed = raw.trim()
    return when {
        trimmed.length < TIMEOUT_APPEAL_MIN_LENGTH -> AppealValidationError.TOO_SHORT
        trimmed.length > TIMEOUT_APPEAL_MAX_LENGTH -> AppealValidationError.TOO_LONG
        else -> null
    }
}

fun validateIssueTimeoutNote(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.isNotEmpty() && trimmed.length <= TIMEOUT_ISSUE_NOTE_MAX_LENGTH
}

fun formatTimeoutTimestamp(
    epochSeconds: Long,
    locale: Locale = Locale.getDefault(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val instant = Instant.ofEpochSecond(epochSeconds)
    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(zoneId)
    return formatter.format(instant)
}

fun canIssueTimeoutAgainst(
    actor: User?,
    target: User?,
): Boolean {
    if (actor == null || target == null) return false
    if (!actor.isModerator) return false
    if (actor.id == target.id) return false
    if (target.holdsAnyStaffRole) return false
    return true
}

fun canIssueTimeoutAgainstUserId(
    actor: User?,
    targetUserId: String?,
): Boolean {
    if (actor == null || targetUserId.isNullOrBlank()) return false
    if (!actor.isModerator) return false
    return actor.id != targetUserId
}
