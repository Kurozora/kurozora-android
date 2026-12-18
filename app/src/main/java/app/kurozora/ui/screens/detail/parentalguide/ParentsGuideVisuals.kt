package app.kurozora.ui.screens.detail.parentalguide

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NoAdultContent
import androidx.compose.material.icons.rounded.PersonalInjury
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WineBar
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import app.kurozora.ui.theme.KurozoraColorTokens
import kurozorakit.data.enums.ParentalGuideCategory
import kurozorakit.data.enums.ParentalGuideDepiction
import kurozorakit.data.enums.ParentalGuideFrequency
import kurozorakit.data.enums.ParentalGuideRating
import kurozorakit.data.enums.TVRating
import kurozorakit.data.models.parentalguide.ParentalGuideEntry

/**
 * Expressive Material Rounded icons for each [ParentalGuideCategory].
 */
internal fun parentalGuideCategoryIcon(category: ParentalGuideCategory): ImageVector = when (category) {
    ParentalGuideCategory.sexAndNudity -> Icons.Rounded.NoAdultContent
    ParentalGuideCategory.violenceAndGore -> Icons.Rounded.PersonalInjury
    ParentalGuideCategory.profanity -> Icons.Rounded.Explicit
    ParentalGuideCategory.alcoholDrugsAndSmoking -> Icons.Rounded.WineBar
    ParentalGuideCategory.frighteningAndIntenseScenes -> Icons.Rounded.Bolt
}

/**
 * Distinct severity badge icons for each [ParentalGuideRating].
 */
internal fun parentalGuideSeverityIcon(rating: ParentalGuideRating): ImageVector = when (rating) {
    ParentalGuideRating.none -> Icons.Rounded.VerifiedUser
    ParentalGuideRating.mild -> Icons.Rounded.Info
    ParentalGuideRating.moderate -> Icons.Rounded.WarningAmber
    ParentalGuideRating.severe -> Icons.Rounded.GppBad
}

/**
 * Neutral icon used when a category has zero community votes yet.
 */
internal fun parentalGuideUnratedIcon(): ImageVector = Icons.AutoMirrored.Outlined.HelpOutline

/**
 * Distinct icons for [ParentalGuideFrequency] metadata pills.
 */
internal fun parentalGuideFrequencyIcon(frequency: ParentalGuideFrequency): ImageVector = when (frequency) {
    ParentalGuideFrequency.brief -> Icons.Rounded.Schedule
    ParentalGuideFrequency.occasional -> Icons.Rounded.Repeat
    ParentalGuideFrequency.frequent -> Icons.Rounded.AllInclusive
}

/**
 * Distinct icons for [ParentalGuideDepiction] metadata pills.
 */
internal fun parentalGuideDepictionIcon(depiction: ParentalGuideDepiction): ImageVector = when (depiction) {
    ParentalGuideDepiction.implied -> Icons.Rounded.BlurOn
    ParentalGuideDepiction.shown -> Icons.Rounded.Visibility
    ParentalGuideDepiction.graphic -> Icons.Rounded.Flare
}

/**
 * Theme-aware severity color with guaranteed contrast on both light and dark Kurozora themes.
 * When [hasVotes] is false, returns a neutral muted color instead of a misleading green "None".
 */
internal fun parentalGuideSeverityColor(
    rating: ParentalGuideRating,
    colors: KurozoraColorTokens,
    hasVotes: Boolean = true,
): Color {
    if (!hasVotes) return colors.textSecondary
    return when (rating) {
        ParentalGuideRating.none -> colors.successGreen
        ParentalGuideRating.mild -> if (colors.isLight) Color(0xFFB45309) else Color(0xFFFACC15)
        ParentalGuideRating.moderate -> if (colors.isLight) Color(0xFFEA580C) else colors.tint
        ParentalGuideRating.severe -> colors.dangerRed
    }
}

/**
 * Resolves a human-readable description for a TV rating code when the API did not provide one.
 */
internal fun fallbackTvRatingDescription(tvRatingName: String): String {
    val trimmed = tvRatingName.trim()
    if (trimmed.isEmpty()) return ""
    return TVRating.entries.firstOrNull {
        it.displayName.equals(trimmed, ignoreCase = true)
    }?.description.orEmpty()
}

/**
 * Client-side sort orders for Parents Guide entries within each category group.
 */
enum class ParentsGuideSortOrder {
    MOST_HELPFUL,
    NEWEST,
    HIGHEST_SEVERITY,
}

/**
 * Pure deterministic sorting for [ParentalGuideEntry] lists.
 */
internal fun sortParentalGuideEntries(
    entries: List<ParentalGuideEntry>,
    sortOrder: ParentsGuideSortOrder,
): List<ParentalGuideEntry> = when (sortOrder) {
    ParentsGuideSortOrder.MOST_HELPFUL -> entries.sortedWith(
        compareByDescending<ParentalGuideEntry> { it.attributes.helpfulCount - it.attributes.unhelpfulCount }
            .thenByDescending { it.attributes.helpfulCount }
            .thenByDescending { it.attributes.createdAtTimestamp ?: 0L }
    )
    ParentsGuideSortOrder.NEWEST -> entries.sortedWith(
        compareByDescending<ParentalGuideEntry> { it.attributes.createdAtTimestamp ?: 0L }
            .thenByDescending { it.attributes.helpfulCount }
    )
    ParentsGuideSortOrder.HIGHEST_SEVERITY -> entries.sortedWith(
        compareByDescending<ParentalGuideEntry> { it.attributes.rating.rawValue }
            .thenByDescending { it.attributes.helpfulCount - it.attributes.unhelpfulCount }
            .thenByDescending { it.attributes.createdAtTimestamp ?: 0L }
    )
}

/**
 * Formats an epoch-seconds timestamp into a compact relative age string (e.g. "3h", "2d", "4mo").
 */
internal fun formatRelativeEntryAge(
    epochSeconds: Long?,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
): String? {
    if (epochSeconds == null || epochSeconds <= 0L) return null
    val diff = (nowEpochSeconds - epochSeconds).coerceAtLeast(0L)
    return when {
        diff < 60L -> "now"
        diff < 3_600L -> "${diff / 60L}m"
        diff < 86_400L -> "${diff / 3_600L}h"
        diff < 604_800L -> "${diff / 86_400L}d"
        diff < 2_592_000L -> "${diff / 604_800L}w"
        diff < 31_536_000L -> "${diff / 2_592_000L}mo"
        else -> "${diff / 31_536_000L}y"
    }
}
