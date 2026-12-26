package app.kurozora.core.util

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import app.kurozora.ui.R
import kurozorakit.data.enums.BlockStatus
import kurozorakit.data.enums.FavoriteStatus
import kurozorakit.data.enums.FollowStatus
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.enums.ParentalGuideReportReason
import kurozorakit.data.enums.ReadStatus
import kurozorakit.data.enums.ReminderStatus
import kurozorakit.data.enums.ReportReason
import kurozorakit.data.enums.ReviewRecommendation
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.episode.Episode
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.game.Game
import kurozorakit.data.models.genre.Genre
import kurozorakit.data.models.library.LibraryAttributes
import kurozorakit.data.models.literature.Literature
import kurozorakit.data.models.media.Media
import kurozorakit.data.models.museum.MuseumItem
import kurozorakit.data.models.museum.MuseumYear
import kurozorakit.data.models.person.Person
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.review.Review
import kurozorakit.data.models.season.Season
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.cast.Cast
import kurozorakit.data.models.show.related.RelatedGame
import kurozorakit.data.models.show.related.RelatedLiterature
import kurozorakit.data.models.show.related.RelatedShow
import kurozorakit.data.models.show.song.ShowSong
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.staff.Staff
import kurozorakit.data.models.studio.Studio
import kurozorakit.data.models.theme.Theme
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.notification.UserNotification
import kurozorakit.data.models.user.session.Session
import kurozorakit.data.models.video.Video
import java.text.NumberFormat
import java.time.Instant as JavaInstant
import java.time.LocalDate as JavaLocalDate
import java.time.Month
import java.time.MonthDay
import java.time.Year
import java.time.YearMonth
import java.time.chrono.IsoChronology
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.Instant as KxInstant
import kotlinx.datetime.LocalDate as KxLocalDate

/**
 * Pure presentation helpers directly extending `kurozorakit-android` SDK models and enums.
 * Replaces the old duplicate `KurozoraModels` + `KurozoraKitMappers` layer.
 */

@Composable
fun currentAppLocale(): Locale =
    LocalConfiguration.current.locales[0] ?: Locale.getDefault()

/**
 * Wraps an inherently left-to-right token (such as `@handle`, `#1`, `4.5`, or `08:12 / 24m`)
 * with Unicode Left-to-Right Marks (`\u200E`) so it renders cleanly inside Arabic RTL prose.
 */
fun isolateLtr(text: String): String = "\u200E$text\u200E"

fun parseHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color(0xFF000000L or value)
            8 -> Color(value)
            else -> fallback
        }
    }.getOrDefault(fallback)
}

fun Media?.usableImageUrl(): String? =
    this?.url?.takeIf { it.startsWith("http") && !it.contains("/mock/") }

fun formatNumber(value: Int?, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getNumberInstance(locale).format((value ?: 0).coerceAtLeast(0))

fun formatNumber(value: Long?, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getNumberInstance(locale).format((value ?: 0L).coerceAtLeast(0L))

private fun displayDateFormatter(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

/**
 * Formats an ISO-8601 date (`2025-06-05`), ISO timestamp (`2025-06-05T14:30:00Z`), or Unix epoch
 * seconds/millis string into a clean localized medium date (e.g. `"Jun 5, 2025"` in `en_US`).
 * Never emits raw epoch integers or raw ISO `T...Z` tails.
 */
fun formatDisplayDate(raw: String?, locale: Locale = Locale.getDefault()): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val formatter = displayDateFormatter(locale)
    // 1. Numeric Unix timestamp (seconds or milliseconds)
    trimmed.toLongOrNull()?.let { numeric ->
        val millis = if (kotlin.math.abs(numeric) < 100_000_000_000L) numeric * 1000L else numeric
        return runCatching {
            JavaInstant.ofEpochMilli(millis)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(formatter)
        }.getOrNull()
    }
    // 2. ISO-8601 Instant (e.g. 2025-06-05T14:30:00Z)
    runCatching {
        return JavaInstant.parse(trimmed)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(formatter)
    }
    // 3. ISO-8601 LocalDate prefix (e.g. 2025-06-05 or 2025-06-05T...)
    val datePart = trimmed.substringBefore('T').substringBefore(' ')
    runCatching {
        return JavaLocalDate.parse(datePart).format(formatter)
    }
    // 4. Already human-readable string (e.g. "Jun 5, 2025" or "Fall 2026")
    return if (trimmed.any { it.isLetter() }) trimmed else null
}

fun formatDisplayDate(instant: KxInstant?, locale: Locale = Locale.getDefault()): String? {
    if (instant == null) return null
    return runCatching {
        JavaInstant.ofEpochMilli(instant.toEpochMilliseconds())
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .format(displayDateFormatter(locale))
    }.getOrNull()
}

private fun partialPersonDateFormatter(locale: Locale, omittedField: Char): DateTimeFormatter? {
    val localizedPattern = runCatching {
        DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            FormatStyle.MEDIUM,
            null,
            IsoChronology.INSTANCE,
            locale,
        )
    }.getOrNull() ?: return null
    val tokens = Regex("'(?:''|[^'])*'|[A-Za-z]+|[^A-Za-z]+")
        .findAll(localizedPattern)
        .map { it.value }
        .toMutableList()
    val targetIndex = tokens.indexOfFirst { token ->
        token.isNotEmpty() && token.all { symbol ->
            when (omittedField) {
                'y' -> symbol in "yYuUr"
                'd' -> symbol in "dDFg"
                else -> false
            }
        }
    }
    if (targetIndex < 0) return null

    fun isDateField(token: String): Boolean =
        token.isNotEmpty() && token.all { it in "GyYuUrQqMLlwWdDFgEec" }

    val nextFieldIndex = (targetIndex + 1 until tokens.size).firstOrNull { isDateField(tokens[it]) }
    if (nextFieldIndex != null) {
        tokens.subList(targetIndex, nextFieldIndex).clear()
    } else {
        val previousFieldIndex = (targetIndex - 1 downTo 0).firstOrNull { isDateField(tokens[it]) }
        if (previousFieldIndex == null) return null
        val trailingLiteralHasLetters = tokens
            .subList(targetIndex + 1, tokens.size)
            .any { token -> token.any(Char::isLetter) }
        if (trailingLiteralHasLetters) {
            tokens.subList(targetIndex, tokens.size).clear()
        } else {
            tokens.subList(previousFieldIndex + 1, tokens.size).clear()
        }
    }

    return runCatching { DateTimeFormatter.ofPattern(tokens.joinToString(""), locale) }.getOrNull()
}

/** Formats the available birth/deceased date components without inventing missing calendar values. */
fun formatPersonDateParts(
    year: Int?,
    month: Int?,
    day: Int?,
    legacyDate: KxInstant? = null,
    locale: Locale = Locale.getDefault(),
): String? {
    if (year == null && month == null && day == null) return formatDisplayDate(legacyDate, locale)
    if (day != null && month == null) return null
    if (year != null && month == null) {
        if (day != null) return null
        return runCatching {
            Year.of(year).format(DateTimeFormatter.ofPattern("u", locale))
        }.getOrNull()
    }

    val monthValue = month ?: return null
    val monthOfYear = runCatching { Month.of(monthValue) }.getOrNull() ?: return null
    if (day != null) {
        val maxDay = monthOfYear.length(year?.let { Year.isLeap(it.toLong()) } ?: true)
        if (day !in 1..maxDay) return null
        if (year != null) {
            return runCatching {
                JavaLocalDate.of(year, monthValue, day).format(displayDateFormatter(locale))
            }.getOrNull()
        }
        val formatter = partialPersonDateFormatter(locale, omittedField = 'y')
            ?: DateTimeFormatter.ofPattern("MMM d", locale)
        return runCatching { MonthDay.of(monthValue, day).format(formatter) }.getOrNull()
    }

    if (year != null) {
        val formatter = partialPersonDateFormatter(locale, omittedField = 'd')
            ?: DateTimeFormatter.ofPattern("MMM u", locale)
        return runCatching { YearMonth.of(year, monthValue).format(formatter) }.getOrNull()
    }

    return monthOfYear.getDisplayName(TextStyle.FULL_STANDALONE, locale).takeIf { it.isNotBlank() }
}

fun formatDisplayDate(date: KxLocalDate?, locale: Locale = Locale.getDefault()): String? {
    if (date == null) return null
    return runCatching {
        JavaLocalDate.of(date.year, date.monthNumber, date.dayOfMonth)
            .format(displayDateFormatter(locale))
    }.getOrNull()
}

fun formatDisplayDate(timestamp: Long?, locale: Locale = Locale.getDefault()): String? {
    if (timestamp == null || timestamp == 0L) return null
    if (timestamp in 1800L..2100L) return timestamp.toString()
    val millis = if (kotlin.math.abs(timestamp) < 100_000_000_000L) timestamp * 1000L else timestamp
    return runCatching {
        JavaInstant.ofEpochMilli(millis)
            .atZone(ZoneId.of("UTC"))
            .toLocalDate()
            .format(displayDateFormatter(locale))
    }.getOrNull()
}

@Composable
fun formatRelativeOrMediumDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val locale = currentAppLocale()
    val nowSec = System.currentTimeMillis() / 1000L
    val diff = (nowSec - epochSeconds).coerceAtLeast(0L)
    return when {
        diff < 60L -> stringResource(R.string.time_just_now)
        diff < 3600L -> stringResource(R.string.time_minutes_short, (diff / 60L).toInt())
        diff < 86_400L -> stringResource(R.string.time_hours_short, (diff / 3600L).toInt())
        diff < 7 * 86_400L -> stringResource(R.string.time_days_short, (diff / 86_400L).toInt())
        else -> runCatching {
            JavaInstant.ofEpochSecond(epochSeconds)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .format(displayDateFormatter(locale))
        }.getOrDefault("")
    }
}

@Composable
fun formatRelativeOrMediumDate(instant: KxInstant?): String {
    if (instant == null) return ""
    return formatRelativeOrMediumDate(instant.epochSeconds)
}

@Composable
fun formatRelativeOrMediumDate(date: KxLocalDate?): String {
    if (date == null) return ""
    return formatDisplayDate(date, currentAppLocale()).orEmpty()
}

/**
 * Formats a studio `foundedAt` Unix timestamp (seconds or milliseconds, including pre-1970 negative epochs)
 * or a 4-digit year integer into a clean year string (e.g. `"1956"`). Never prints raw epoch numbers.
 */
fun formatFoundedYear(timestamp: Long?): String? {
    if (timestamp == null || timestamp == 0L) return null
    if (timestamp in 1800L..2100L) return timestamp.toString()
    val millis = if (kotlin.math.abs(timestamp) < 100_000_000_000L) timestamp * 1000L else timestamp
    return runCatching {
        val year = JavaInstant.ofEpochMilli(millis)
            .atZone(ZoneId.of("UTC"))
            .year
        if (year in 1800..2100) year.toString() else null
    }.getOrNull()
}

fun formatFoundedYear(date: KxLocalDate?): String? =
    date?.year?.takeIf { it in 1800..2100 }?.toString()

val KKLibrary.Kind.displayName: String
    get() = when (this) {
        KKLibrary.Kind.SHOWS -> "Anime"
        KKLibrary.Kind.LITERATURES -> "Manga"
        KKLibrary.Kind.GAMES -> "Game"
    }

@Composable
fun KKLibrary.Kind.localizedName(): String = when (this) {
    KKLibrary.Kind.SHOWS -> stringResource(R.string.nav_anime)
    KKLibrary.Kind.LITERATURES -> stringResource(R.string.nav_manga)
    KKLibrary.Kind.GAMES -> stringResource(R.string.nav_game)
}

val KKLibrary.Kind.routePrefix: String
    get() = when (this) {
        KKLibrary.Kind.SHOWS -> "/anime"
        KKLibrary.Kind.LITERATURES -> "/manga"
        KKLibrary.Kind.GAMES -> "/games"
    }

fun KKLibrary.Status.labelFor(kind: KKLibrary.Kind): String = when (this) {
    KKLibrary.Status.NONE -> "ADD"
    KKLibrary.Status.INPROGRESS -> when (kind) {
        KKLibrary.Kind.SHOWS -> "Watching"
        KKLibrary.Kind.LITERATURES -> "Reading"
        KKLibrary.Kind.GAMES -> "Playing"
    }
    KKLibrary.Status.PLANNING -> "Planning"
    KKLibrary.Status.COMPLETED -> "Completed"
    KKLibrary.Status.ONHOLD -> "On-Hold"
    KKLibrary.Status.DROPPED -> "Dropped"
    KKLibrary.Status.INTERESTED -> "Interested"
    KKLibrary.Status.IGNORED -> "Ignored"
}

@Composable
fun KKLibrary.Status.localizedLabelFor(kind: KKLibrary.Kind): String = when (this) {
    KKLibrary.Status.NONE -> stringResource(R.string.action_add)
    KKLibrary.Status.INPROGRESS -> when (kind) {
        KKLibrary.Kind.SHOWS -> stringResource(R.string.library_status_watching)
        KKLibrary.Kind.LITERATURES -> stringResource(R.string.library_status_reading)
        KKLibrary.Kind.GAMES -> stringResource(R.string.library_status_playing)
    }
    KKLibrary.Status.PLANNING -> stringResource(R.string.library_status_planning)
    KKLibrary.Status.COMPLETED -> stringResource(R.string.library_status_completed)
    KKLibrary.Status.ONHOLD -> stringResource(R.string.library_status_on_hold)
    KKLibrary.Status.DROPPED -> stringResource(R.string.library_status_dropped)
    KKLibrary.Status.INTERESTED -> stringResource(R.string.library_status_interested)
    KKLibrary.Status.IGNORED -> stringResource(R.string.library_status_ignored)
}

val SelectableLibraryStatuses: List<KKLibrary.Status> = listOf(
    KKLibrary.Status.INPROGRESS,
    KKLibrary.Status.PLANNING,
    KKLibrary.Status.COMPLETED,
    KKLibrary.Status.ONHOLD,
    KKLibrary.Status.DROPPED,
    KKLibrary.Status.INTERESTED,
    KKLibrary.Status.IGNORED,
)

fun String.toKitRecommendation(): ReviewRecommendation {
    val lower = lowercase(Locale.ROOT)
    return when {
        "not" in lower -> ReviewRecommendation.notRecommended
        "mix" in lower -> ReviewRecommendation.mixedFeelings
        else -> ReviewRecommendation.recommended
    }
}

fun String.toKitReportReason(): ReportReason {
    val lower = lowercase(Locale.ROOT)
    return when {
        "spam" in lower -> ReportReason.spam
        "spoiler" in lower -> ReportReason.spoiler
        "abuse" in lower || "harass" in lower || "hate" in lower -> ReportReason.abuse
        "inappropriate" in lower || "nsfw" in lower -> ReportReason.inappropriate
        "piracy" in lower -> ReportReason.piracy
        "harm" in lower -> ReportReason.selfHarm
        "not" in lower -> ReportReason.notAReview
        else -> ReportReason.other
    }
}

fun String.toKitParentalGuideReportReason(): ParentalGuideReportReason {
    val lower = lowercase(Locale.ROOT)
    return when {
        "inaccur" in lower -> ParentalGuideReportReason.inaccurate
        "spoiler" in lower -> ParentalGuideReportReason.spoiler
        "spam" in lower -> ParentalGuideReportReason.spam
        "inapprop" in lower -> ParentalGuideReportReason.inappropriate
        else -> ParentalGuideReportReason.other
    }
}

val UserNotification.isReadUi: Boolean
    get() = attributes.readStatus == ReadStatus.read

val UserNotification.categoryLabel: String
    get() = when (attributes.type) {
        UserNotificationType.NewSession -> "NEW SESSION"
        UserNotificationType.NewFollower -> "NEW FOLLOWER"
        UserNotificationType.NewEpisode, UserNotificationType.NewEpisodes -> "NEW EPISODE"
        UserNotificationType.SubscriptionStatus -> "SUBSCRIPTION"
        UserNotificationType.NewFeedMessageReply,
        UserNotificationType.NewFeedMessageReShare,
        UserNotificationType.NewUserMention -> "FEED"
        UserNotificationType.ContributionReviewed -> "CONTRIBUTIONS"
        UserNotificationType.UserTimedOut,
        UserNotificationType.UserTimeoutExpired -> "MODERATION"
        UserNotificationType.NewDigest -> "YOUR WEEK"
        else -> "KUROZORA"
    }

@Composable
fun UserNotification.localizedCategoryLabel(): String = when (attributes.type) {
    UserNotificationType.NewSession -> stringResource(R.string.notif_cat_new_session)
    UserNotificationType.NewFollower -> stringResource(R.string.notif_cat_new_follower)
    UserNotificationType.NewEpisode, UserNotificationType.NewEpisodes -> stringResource(R.string.notif_cat_new_episode)
    UserNotificationType.SubscriptionStatus -> stringResource(R.string.notif_cat_subscription)
    UserNotificationType.NewFeedMessageReply,
    UserNotificationType.NewFeedMessageReShare,
    UserNotificationType.NewUserMention -> stringResource(R.string.notif_cat_feed)
    UserNotificationType.ContributionReviewed -> stringResource(R.string.notif_cat_contributions)
    UserNotificationType.UserTimedOut,
    UserNotificationType.UserTimeoutExpired -> stringResource(R.string.notif_cat_moderation)
    UserNotificationType.NewDigest -> stringResource(R.string.notif_cat_digest)
    else -> stringResource(R.string.notif_cat_kurozora)
}

val UserNotification.targetRoute: String
    get() = when (attributes.type) {
        UserNotificationType.NewSession -> "/profile/settings/sessions"
        UserNotificationType.NewFollower -> attributes.payload.userID?.takeIf { it.isNotBlank() }?.let { "/profile/$it" } ?: "/me"
        UserNotificationType.NewEpisode -> attributes.payload.episodeID?.takeIf { it.isNotBlank() }?.let { "/episodes/$it" } ?: "/schedule"
        UserNotificationType.NewEpisodes -> attributes.payload.episodes?.firstOrNull()?.episodeID?.takeIf { it.isNotBlank() }?.let { "/episodes/$it" } ?: "/schedule"
        UserNotificationType.SubscriptionStatus -> "/kurozora-plus"
        UserNotificationType.NewFeedMessageReply,
        UserNotificationType.NewFeedMessageReShare,
        UserNotificationType.NewUserMention -> "/feed"
        UserNotificationType.LibraryImportFinished,
        UserNotificationType.LibraryImportUnsupported,
        UserNotificationType.LocalLibraryImportFinished -> "/library"
        UserNotificationType.ContributionReviewed -> "/profile/contributions"
        UserNotificationType.UserTimedOut,
        UserNotificationType.UserTimeoutExpired -> "/account/timeout"
        UserNotificationType.NewDigest -> "/digest"
        else -> attributes.payload.userID?.takeIf { it.isNotBlank() }?.let { "/profile/$it" } ?: "/feed"
    }

val Session.platformName: String
    get() {
        val p = relationships.platform.data.firstOrNull()?.attributes
        return listOfNotNull(p?.systemName, p?.systemVersion)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { p?.description ?: "Unknown OS" }
    }

@Composable
fun Session.localizedPlatformName(): String {
    val p = relationships.platform.data.firstOrNull()?.attributes
    return listOfNotNull(p?.systemName, p?.systemVersion)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { p?.description?.takeIf { it.isNotBlank() } ?: stringResource(R.string.session_unknown_os) }
}

val Session.deviceSummaryText: String
    get() {
        val p = relationships.platform.data.firstOrNull()?.attributes
        val device = listOfNotNull(p?.deviceVendor, p?.deviceModel)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val os = listOfNotNull(p?.systemName, p?.systemVersion)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return listOfNotNull(
            device.takeIf { it.isNotBlank() },
            os.takeIf { it.isNotBlank() },
            attributes.appSource?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
            .ifBlank { p?.description?.takeIf { it.isNotBlank() } ?: "Active Session" }
    }

@Composable
fun Session.localizedDeviceSummaryText(): String {
    val p = relationships.platform.data.firstOrNull()?.attributes
    val device = listOfNotNull(p?.deviceVendor, p?.deviceModel)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    val os = listOfNotNull(p?.systemName, p?.systemVersion)
        .filter { it.isNotBlank() }
        .joinToString(" ")
    return listOfNotNull(
        device.takeIf { it.isNotBlank() },
        os.takeIf { it.isNotBlank() },
        attributes.appSource?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
        .ifBlank { p?.description?.takeIf { it.isNotBlank() } ?: stringResource(R.string.session_active_fallback) }
}

val Session.locationSummaryText: String
    get() {
        val loc = relationships.location.data.firstOrNull()?.attributes
        return listOfNotNull(loc?.city, loc?.region, loc?.country)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .ifBlank { "Location unavailable" }
    }

@Composable
fun Session.localizedLocationSummaryText(): String {
    val loc = relationships.location.data.firstOrNull()?.attributes
    return listOfNotNull(loc?.city, loc?.region, loc?.country)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(", ")
        .ifBlank { stringResource(R.string.session_location_unavailable) }
}

fun UserNotification.withImmutableReadStatus(status: ReadStatus): UserNotification {
    val nextAttrs = attributes.copy().also { it.setReadStatus(status) }
    return copy(attributes = nextAttrs)
}

fun FeedMessage.withImmutableHeart(hearted: Boolean, heartCount: Int): FeedMessage =
    copy(
        attributes = attributes.copy(
            isHearted = hearted,
            metrics = attributes.metrics.copy(heartCount = heartCount.coerceAtLeast(0)),
        )
    )

fun FeedMessage.withImmutablePin(pinned: Boolean): FeedMessage =
    copy(attributes = attributes.copy(isPinned = pinned))

fun FeedMessage.withImmutableEdit(
    content: String,
    isNSFW: Boolean,
    isSpoiler: Boolean,
): FeedMessage = copy(
    attributes = attributes.copy(
        content = content,
        contentHTML = "<p>$content</p>",
        contentMarkdown = content,
        isNSFW = isNSFW,
        isSpoiler = isSpoiler,
    )
)

fun FeedMessage.withImmutableReplyDelta(delta: Int): FeedMessage =
    copy(
        attributes = attributes.copy(
            metrics = attributes.metrics.copy(
                replyCount = (attributes.metrics.replyCount + delta).coerceAtLeast(0)
            )
        )
    )

fun FeedMessage.withImmutableReshare(reshared: Boolean, reshareCount: Int): FeedMessage =
    copy(
        attributes = attributes.copy(
            isReShared = reshared,
            metrics = attributes.metrics.copy(reShareCount = reshareCount.coerceAtLeast(0))
        )
    )

fun FeedMessage.displayContent(): String =
    attributes.content.ifBlank { attributes.body.orEmpty() }.replace("\uFFFC", "")

fun extractSdkEntityId(item: Any): String = when (item) {
    is Show -> item.id
    is Literature -> item.id
    is Game -> item.id
    is RelatedShow -> "${item.show.id}:${item.attributes.relation.name}"
    is RelatedLiterature -> "${item.literature.id}:${item.attributes.relation.name}"
    is RelatedGame -> "${item.game.id}:${item.attributes.relation.name}"
    is Episode -> item.id
    is Season -> item.id
    is Song -> item.id
    is ShowSong -> item.id
    is Character -> item.id
    is Person -> item.id
    is Studio -> item.id
    is Genre -> item.id
    is Theme -> item.id
    is Cast -> item.id
    is Staff -> item.id
    is Review -> item.id
    is User -> item.id
    is Recap -> item.id
    is Video -> item.id
    is MuseumItem -> item.id
    is MuseumYear -> item.year.toString()
    else -> item.hashCode().toString()
}

/**
 * Immutable LibraryAttributes mutation helpers that safely instantiate a fresh
 * [LibraryAttributes] when `attributes.library == null` (preventing the legacy `library?.copy` null bug).
 */
fun LibraryAttributes?.withStatusImmutable(status: KKLibrary.Status): LibraryAttributes {
    val resolvedStatus = if (status == KKLibrary.Status.NONE) null else status
    return this?.copy(status = resolvedStatus) ?: LibraryAttributes(status = resolvedStatus)
}

fun LibraryAttributes?.withFavoriteImmutable(favorited: Boolean): LibraryAttributes {
    val favEnum = if (favorited) FavoriteStatus.favorited else FavoriteStatus.notFavorited
    return (this?.copy(isFavorited = favorited) ?: LibraryAttributes(isFavorited = favorited)).also {
        it.favoriteStatus = favEnum
    }
}

fun LibraryAttributes?.withReminderImmutable(reminded: Boolean): LibraryAttributes {
    val remEnum = if (reminded) ReminderStatus.reminded else ReminderStatus.notReminded
    return (this?.copy(isReminded = reminded) ?: LibraryAttributes(isReminded = reminded)).also {
        it.reminderStatus = remEnum
    }
}

fun Show.withLibraryStatus(status: KKLibrary.Status): Show =
    copy(attributes = attributes.copy(library = attributes.library.withStatusImmutable(status)))

fun Literature.withLibraryStatus(status: KKLibrary.Status): Literature =
    copy(attributes = attributes.copy(library = attributes.library.withStatusImmutable(status)))

fun Game.withLibraryStatus(status: KKLibrary.Status): Game =
    copy(attributes = attributes.copy(library = attributes.library.withStatusImmutable(status)))

fun Show.withFavoriteStatus(favorited: Boolean): Show =
    copy(attributes = attributes.copy(library = attributes.library.withFavoriteImmutable(favorited)))

fun Literature.withFavoriteStatus(favorited: Boolean): Literature =
    copy(attributes = attributes.copy(library = attributes.library.withFavoriteImmutable(favorited)))

fun Game.withFavoriteStatus(favorited: Boolean): Game =
    copy(attributes = attributes.copy(library = attributes.library.withFavoriteImmutable(favorited)))

fun Show.withReminderStatus(reminded: Boolean): Show =
    copy(attributes = attributes.copy(library = attributes.library.withReminderImmutable(reminded)))

fun Literature.withReminderStatus(reminded: Boolean): Literature =
    copy(attributes = attributes.copy(library = attributes.library.withReminderImmutable(reminded)))

fun Game.withReminderStatus(reminded: Boolean): Game =
    copy(attributes = attributes.copy(library = attributes.library.withReminderImmutable(reminded)))

fun User.withFollowState(followed: Boolean, followerDelta: Int = 0): User {
    val nextCount = (attributes.followerCount + followerDelta).coerceAtLeast(0)
    val nextAttrs = attributes.copy(followerCount = nextCount).also {
        it.followStatus = if (followed) FollowStatus.followed else FollowStatus.notFollowed
    }
    return copy(attributes = nextAttrs)
}

fun User.withBlockState(blocked: Boolean): User {
    val nextAttrs = attributes.copy().also {
        it.blockStatus = if (blocked) BlockStatus.BLOCKED else BlockStatus.NOT_BLOCKED
    }
    return copy(attributes = nextAttrs)
}
