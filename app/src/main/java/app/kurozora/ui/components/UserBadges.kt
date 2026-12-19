package app.kurozora.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.models.user.User
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Official Kurozora user role and membership badge types, in their canonical display order.
 */
enum class UserBadgeType {
    VERIFIED,
    STAFF,
    DEVELOPER,
    CONTRIBUTOR,
    EARLY_SUPPORTER,
    PRO,
    SUBSCRIBER,
}

/**
 * Resolved UI representation of a single official Kurozora user badge.
 *
 * When [tintColor] is non-null, [drawableRes] is a multi-layer monochrome VectorDrawable tinted
 * with [tintColor]. When [tintColor] is `null`, [drawableRes] is a full-color artwork asset
 * (e.g. Kurozora+ subscriber tenure badge).
 */
data class ResolvedUserBadge(
    val type: UserBadgeType,
    val title: String,
    val description: String,
    @DrawableRes val drawableRes: Int,
    val tintColor: Color?,
)

private fun subscriberDateFormatter(locale: Locale): DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMMM, yyyy", locale)

private val BadgeColorVerified = Color(0xFFF97316)
private val BadgeColorStaff = Color(0xFFF472B6)
private val BadgeColorDeveloper = Color(0xFF22C55E)
private val BadgeColorContributor = Color(0xFFF97316)
private val BadgeColorEarlySupporter = Color(0xFF38BDF8)
private val BadgeColorPro = Color(0xFF8B5CF6)

/**
 * Maps elapsed subscription months to the highest official Kurozora+ tenure milestone
 * (`1, 2, 3, 6, 9, 12, 15, 18, 24`) that is less than or equal to [elapsedMonths].
 */
fun resolveSubscriberTenureMilestone(elapsedMonths: Long): Int = when {
    elapsedMonths >= 24L -> 24
    elapsedMonths >= 18L -> 18
    elapsedMonths >= 15L -> 15
    elapsedMonths >= 12L -> 12
    elapsedMonths >= 9L -> 9
    elapsedMonths >= 6L -> 6
    elapsedMonths >= 3L -> 3
    elapsedMonths >= 2L -> 2
    else -> 1
}

/**
 * Resolves the full-color WebP drawable resource for a Kurozora+ subscriber tenure [milestoneMonths].
 */
@DrawableRes
fun subscriberBadgeDrawableRes(milestoneMonths: Int): Int = when {
    milestoneMonths >= 24 -> R.drawable.badge_sub_24_months
    milestoneMonths >= 18 -> R.drawable.badge_sub_18_months
    milestoneMonths >= 15 -> R.drawable.badge_sub_15_months
    milestoneMonths >= 12 -> R.drawable.badge_sub_12_months
    milestoneMonths >= 9 -> R.drawable.badge_sub_9_months
    milestoneMonths >= 6 -> R.drawable.badge_sub_6_months
    milestoneMonths >= 3 -> R.drawable.badge_sub_3_months
    milestoneMonths >= 2 -> R.drawable.badge_sub_2_months
    else -> R.drawable.badge_sub_1_month
}

/**
 * Resolves the ordered list of official badges for a [User.Attributes] payload using the exact
 * 6-slot Kurozora display order:
 * 1. Verified
 * 2. Kurozora Staff
 * 3. Developer
 * 4. Early Supporter
 * 5. Kurozora Pro
 * 6. Kurozora+ Subscriber (with tenure milestone and formatted start date)
 */
fun resolveUserBadges(
    attrs: User.Attributes,
    today: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
): List<ResolvedUserBadge> = buildList {
    if (attrs.isVerified) {
        add(
            ResolvedUserBadge(
                type = UserBadgeType.VERIFIED,
                title = "Verified",
                description = "This account is verified because it’s notable in animators, voice actors, entertainment studios, or another designated category.",
                drawableRes = R.drawable.ic_badge_verified,
                tintColor = BadgeColorVerified,
            ),
        )
    }
    if (attrs.isStaff) {
        add(
            ResolvedUserBadge(
                type = UserBadgeType.STAFF,
                title = "Kurozora Staff",
                description = "This account is a staff member.",
                drawableRes = R.drawable.ic_badge_staff,
                tintColor = BadgeColorStaff,
            ),
        )
    }
    if (attrs.isDeveloper) {
        add(
            ResolvedUserBadge(
                type = UserBadgeType.DEVELOPER,
                title = "Developer",
                description = "This account is an active developer.",
                drawableRes = R.drawable.ic_badge_developer,
                tintColor = BadgeColorDeveloper,
            ),
        )
    }
    if (attrs.isContributor) {
        add(
            ResolvedUserBadge(
                type = UserBadgeType.CONTRIBUTOR,
                title = "Contributor",
                description = "This account helps keep the Kurozora catalog accurate by contributing edits.",
                drawableRes = R.drawable.ic_badge_contributor,
                tintColor = BadgeColorContributor,
            ),
        )
    }
    if (attrs.isEarlySupporter) {
        add(
            ResolvedUserBadge(
                type = UserBadgeType.EARLY_SUPPORTER,
                title = "Early Supporter",
                description = "This account is an Early Supporter of Kurozora.",
                drawableRes = R.drawable.ic_badge_early_supporter,
                tintColor = BadgeColorEarlySupporter,
            ),
        )
    }
    if (attrs.isPro) {
        add(
            ResolvedUserBadge(
                type = UserBadgeType.PRO,
                title = "Kurozora Pro",
                description = "This account is a Pro user.",
                drawableRes = R.drawable.ic_badge_pro,
                tintColor = BadgeColorPro,
            ),
        )
    }
    if (attrs.isSubscribed) {
        val subJavaDate = attrs.subscribedAt?.let { subDate ->
            runCatching {
                LocalDate.of(subDate.year, subDate.monthNumber, subDate.dayOfMonth)
            }.getOrNull()
        }
        val elapsedMonths = if (subJavaDate != null) {
            ChronoUnit.MONTHS.between(subJavaDate, today).coerceAtLeast(0L)
        } else {
            0L
        }
        val milestone = resolveSubscriberTenureMilestone(elapsedMonths)
        val formattedDate = subJavaDate?.format(subscriberDateFormatter(locale))
        val tenureLabel = if (milestone == 1) "1 Month" else "$milestone Months"
        val description = if (formattedDate != null) {
            "This account is a Kurozora+ subscriber since $formattedDate."
        } else {
            "This account is a Kurozora+ subscriber."
        }
        add(
            ResolvedUserBadge(
                type = UserBadgeType.SUBSCRIBER,
                title = "Kurozora+ ($tenureLabel)",
                description = description,
                drawableRes = subscriberBadgeDrawableRes(milestone),
                tintColor = null,
            ),
        )
    }
}

/**
 * Localized Composable resolver for official Kurozora user badges using active app locale & string resources.
 */
@Composable
fun resolveLocalizedUserBadges(
    attrs: User.Attributes,
    today: LocalDate = LocalDate.now(),
): List<ResolvedUserBadge> {
    val locale = currentAppLocale()
    val result = mutableListOf<ResolvedUserBadge>()
    if (attrs.isVerified) {
        result += ResolvedUserBadge(
            type = UserBadgeType.VERIFIED,
            title = stringResource(R.string.badge_verified_title),
            description = stringResource(R.string.badge_verified_desc),
            drawableRes = R.drawable.ic_badge_verified,
            tintColor = BadgeColorVerified,
        )
    }
    if (attrs.isStaff) {
        result += ResolvedUserBadge(
            type = UserBadgeType.STAFF,
            title = stringResource(R.string.badge_staff_title),
            description = stringResource(R.string.badge_staff_desc),
            drawableRes = R.drawable.ic_badge_staff,
            tintColor = BadgeColorStaff,
        )
    }
    if (attrs.isDeveloper) {
        result += ResolvedUserBadge(
            type = UserBadgeType.DEVELOPER,
            title = stringResource(R.string.badge_developer_title),
            description = stringResource(R.string.badge_developer_desc),
            drawableRes = R.drawable.ic_badge_developer,
            tintColor = BadgeColorDeveloper,
        )
    }
    if (attrs.isContributor) {
        result += ResolvedUserBadge(
            type = UserBadgeType.CONTRIBUTOR,
            title = stringResource(R.string.badge_contributor_title),
            description = stringResource(R.string.badge_contributor_desc),
            drawableRes = R.drawable.ic_badge_contributor,
            tintColor = BadgeColorContributor,
        )
    }
    if (attrs.isEarlySupporter) {
        result += ResolvedUserBadge(
            type = UserBadgeType.EARLY_SUPPORTER,
            title = stringResource(R.string.badge_early_supporter_title),
            description = stringResource(R.string.badge_early_supporter_desc),
            drawableRes = R.drawable.ic_badge_early_supporter,
            tintColor = BadgeColorEarlySupporter,
        )
    }
    if (attrs.isPro) {
        result += ResolvedUserBadge(
            type = UserBadgeType.PRO,
            title = stringResource(R.string.badge_pro_title),
            description = stringResource(R.string.badge_pro_desc),
            drawableRes = R.drawable.ic_badge_pro,
            tintColor = BadgeColorPro,
        )
    }
    if (attrs.isSubscribed) {
        val subJavaDate = attrs.subscribedAt?.let { subDate ->
            runCatching {
                LocalDate.of(subDate.year, subDate.monthNumber, subDate.dayOfMonth)
            }.getOrNull()
        }
        val elapsedMonths = if (subJavaDate != null) {
            ChronoUnit.MONTHS.between(subJavaDate, today).coerceAtLeast(0L)
        } else {
            0L
        }
        val milestone = resolveSubscriberTenureMilestone(elapsedMonths)
        val formattedDate = subJavaDate?.format(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale),
        )
        val tenureLabel = pluralStringResource(R.plurals.plural_months, milestone, milestone)
        val description = if (formattedDate != null) {
            stringResource(R.string.badge_subscriber_desc_since, formattedDate)
        } else {
            stringResource(R.string.badge_subscriber_desc)
        }
        result += ResolvedUserBadge(
            type = UserBadgeType.SUBSCRIBER,
            title = stringResource(R.string.badge_subscriber_title_fmt, tenureLabel),
            description = description,
            drawableRes = subscriberBadgeDrawableRes(milestone),
            tintColor = null,
        )
    }
    return result
}

/**
 * Renders the official Kurozora user role & membership badge icons inline next to a display name.
 *
 * Returns immediately with zero layout footprint when [user] has no active badges.
 * When [interactive] is `true`, tapping any badge opens a Material 3 tooltip dialog displaying a
 * centered `48.dp` preview and official description of that badge.
 */
@Composable
fun UserBadgeShelf(
    user: User.Attributes,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp,
    spacing: Dp = 4.dp,
    interactive: Boolean = true,
) {
    val badges = resolveLocalizedUserBadges(user)
    if (badges.isEmpty()) return

    var inspectedBadge by remember { mutableStateOf<ResolvedUserBadge?>(null) }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badges.forEach { badge ->
            val itemModifier = Modifier
                .size(iconSize)
                .then(
                    if (interactive) {
                        Modifier
                            .clip(CircleShape)
                            .clickable { inspectedBadge = badge }
                    } else {
                        Modifier
                    },
                )
            BadgeGlyph(
                badge = badge,
                modifier = itemModifier,
            )
        }
    }

    val activeBadge = inspectedBadge
    if (interactive && activeBadge != null) {
        val colors = LocalKurozoraColors.current
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { inspectedBadge = null },
            containerColor = colors.bgSecondary,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            icon = {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BadgeGlyph(
                        badge = activeBadge,
                        modifier = Modifier.size(48.dp),
                    )
                }
            },
            title = {
                Text(
                    text = activeBadge.title,
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            text = {
                Text(
                    text = activeBadge.description,
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = if (activeBadge.type == UserBadgeType.CONTRIBUTOR) {
                {
                    TextButton(
                        onClick = {
                            inspectedBadge = null
                            AndroidAppIconManager.suppressNextBackgroundApply()
                            ExternalLinkUtils.openExternalUrl(context, "https://kurozora.app/kb/contributing")
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.badge_contributor_cta),
                            color = colors.tint,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else null,
            confirmButton = {
                TextButton(onClick = { inspectedBadge = null }) {
                    Text(
                        text = stringResource(R.string.action_ok),
                        color = colors.tint,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
        )
    }
}

@Composable
private fun BadgeGlyph(
    badge: ResolvedUserBadge,
    modifier: Modifier = Modifier,
) {
    val tintColor = badge.tintColor
    if (tintColor != null) {
        Icon(
            painter = painterResource(id = badge.drawableRes),
            contentDescription = badge.title,
            tint = tintColor,
            modifier = modifier,
        )
    } else {
        Image(
            painter = painterResource(id = badge.drawableRes),
            contentDescription = badge.title,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}
