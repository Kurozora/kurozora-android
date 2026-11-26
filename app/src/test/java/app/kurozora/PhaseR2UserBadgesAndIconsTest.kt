package app.kurozora

import androidx.compose.ui.graphics.Color
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.ui.R
import app.kurozora.ui.components.UserBadgeType
import app.kurozora.ui.components.resolveSubscriberTenureMilestone
import app.kurozora.ui.components.resolveUserBadges
import app.kurozora.ui.components.subscriberBadgeDrawableRes
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.datetime.LocalDate as KxLocalDate
import kurozorakit.data.models.user.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PhaseR2UserBadgesAndIconsTest {

    @Test
    fun resolveUserBadges_allSixFlagsEnabled_returnsExactOfficialOrderDrawablesAndTints() {
        val attrs = User.Attributes(
            username = "Kirito",
            slug = "kirito",
            isVerified = true,
            isStaff = true,
            isDeveloper = true,
            isEarlySupporter = true,
            isPro = true,
            isSubscribed = true,
            subscribedAt = KxLocalDate(2018, 4, 18),
        )
        val today = LocalDate.of(2026, 11, 24)

        val badges = resolveUserBadges(attrs, today = today)

        assertEquals(
            listOf(
                UserBadgeType.VERIFIED,
                UserBadgeType.STAFF,
                UserBadgeType.DEVELOPER,
                UserBadgeType.EARLY_SUPPORTER,
                UserBadgeType.PRO,
                UserBadgeType.SUBSCRIBER,
            ),
            badges.map { it.type },
        )

        // Exact drawable IDs
        assertEquals(R.drawable.ic_badge_verified, badges[0].drawableRes)
        assertEquals(R.drawable.ic_badge_staff, badges[1].drawableRes)
        assertEquals(R.drawable.ic_badge_developer, badges[2].drawableRes)
        assertEquals(R.drawable.ic_badge_early_supporter, badges[3].drawableRes)
        assertEquals(R.drawable.ic_badge_pro, badges[4].drawableRes)
        assertEquals(R.drawable.badge_sub_24_months, badges[5].drawableRes)

        // Exact non-null tint colors for the 5 vector badges and null tint for full-color WebP
        assertEquals(Color(0xFFF97316), badges[0].tintColor)
        assertEquals(Color(0xFFF472B6), badges[1].tintColor)
        assertEquals(Color(0xFF22C55E), badges[2].tintColor)
        assertEquals(Color(0xFF38BDF8), badges[3].tintColor)
        assertEquals(Color(0xFF8B5CF6), badges[4].tintColor)
        assertNull("Subscriber WebP badge must not be tinted", badges[5].tintColor)

        // Titles and descriptions
        assertEquals("Verified", badges[0].title)
        assertEquals("Kurozora Staff", badges[1].title)
        assertEquals("Developer", badges[2].title)
        assertEquals("Early Supporter", badges[3].title)
        assertEquals("Kurozora Pro", badges[4].title)
        assertEquals("Kurozora+ (24 Months)", badges[5].title)
        assertEquals(
            "This account is a Kurozora+ subscriber since 18 April, 2018.",
            badges[5].description,
        )
    }

    @Test
    fun resolveUserBadges_allDisabledAndPartialSubsets_returnsExactExpectedSubsets() {
        val plainUser = User.Attributes(username = "GuestUser", slug = "guest")
        assertTrue(resolveUserBadges(plainUser, today = LocalDate.of(2026, 11, 24)).isEmpty())

        val devSupporter = User.Attributes(
            username = "Builder",
            slug = "builder",
            isDeveloper = true,
            isEarlySupporter = true,
        )
        val subsetBadges = resolveUserBadges(devSupporter, today = LocalDate.of(2026, 11, 24))
        assertEquals(
            listOf(UserBadgeType.DEVELOPER, UserBadgeType.EARLY_SUPPORTER),
            subsetBadges.map { it.type },
        )
        assertEquals(R.drawable.ic_badge_developer, subsetBadges[0].drawableRes)
        assertEquals(R.drawable.ic_badge_early_supporter, subsetBadges[1].drawableRes)
        assertNotNull(subsetBadges[0].tintColor)
        assertNotNull(subsetBadges[1].tintColor)

        val verifiedSubscriberOnly = User.Attributes(
            username = "Member",
            slug = "member",
            isVerified = true,
            isSubscribed = true,
            subscribedAt = null,
        )
        val vsBadges = resolveUserBadges(verifiedSubscriberOnly, today = LocalDate.of(2026, 11, 24))
        assertEquals(
            listOf(UserBadgeType.VERIFIED, UserBadgeType.SUBSCRIBER),
            vsBadges.map { it.type },
        )
        assertEquals("Kurozora+ (1 Month)", vsBadges[1].title)
        assertEquals("This account is a Kurozora+ subscriber.", vsBadges[1].description)
        assertEquals(R.drawable.badge_sub_1_month, vsBadges[1].drawableRes)
        assertNull(vsBadges[1].tintColor)
    }

    @Test
    fun subscriberTenureMilestones_allThresholdsAndDateFormatting_matchOfficialRules() {
        val expectedByMonths = listOf(
            0L to (1 to R.drawable.badge_sub_1_month),
            1L to (1 to R.drawable.badge_sub_1_month),
            2L to (2 to R.drawable.badge_sub_2_months),
            3L to (3 to R.drawable.badge_sub_3_months),
            5L to (3 to R.drawable.badge_sub_3_months),
            6L to (6 to R.drawable.badge_sub_6_months),
            9L to (9 to R.drawable.badge_sub_9_months),
            12L to (12 to R.drawable.badge_sub_12_months),
            15L to (15 to R.drawable.badge_sub_15_months),
            18L to (18 to R.drawable.badge_sub_18_months),
            24L to (24 to R.drawable.badge_sub_24_months),
            60L to (24 to R.drawable.badge_sub_24_months),
        )

        val today = LocalDate.of(2026, 11, 24)
        expectedByMonths.forEach { (months, expected) ->
            val (expectedMilestone, expectedDrawable) = expected
            assertEquals("Milestone mismatch for $months months", expectedMilestone, resolveSubscriberTenureMilestone(months))
            assertEquals("Drawable mismatch for $expectedMilestone milestone", expectedDrawable, subscriberBadgeDrawableRes(expectedMilestone))

            val subJavaDate = today.minusMonths(months)
            val attrs = User.Attributes(
                username = "Sub_$months",
                isSubscribed = true,
                subscribedAt = KxLocalDate(subJavaDate.year, subJavaDate.monthValue, subJavaDate.dayOfMonth),
            )
            val resolved = resolveUserBadges(attrs, today = today).single()
            assertEquals(UserBadgeType.SUBSCRIBER, resolved.type)
            assertEquals(expectedDrawable, resolved.drawableRes)
            assertNull(resolved.tintColor)
            val expectedTitle = if (expectedMilestone == 1) "Kurozora+ (1 Month)" else "Kurozora+ ($expectedMilestone Months)"
            assertEquals(expectedTitle, resolved.title)
        }

        // Exact formatted date check ("since 18 April, 2018")
        val aprilSubscriber = User.Attributes(
            username = "Veteran",
            isSubscribed = true,
            subscribedAt = KxLocalDate(2018, 4, 18),
        )
        val aprilBadge = resolveUserBadges(aprilSubscriber, today = LocalDate.of(2026, 11, 24)).single()
        assertTrue(aprilBadge.description.contains("since 18 April, 2018"))
        assertEquals("This account is a Kurozora+ subscriber since 18 April, 2018.", aprilBadge.description)

        // Null date check defaults safely to 1 Month without date suffix
        val nullDateSubscriber = User.Attributes(
            username = "NoDateSub",
            isSubscribed = true,
            subscribedAt = null,
        )
        val nullDateBadge = resolveUserBadges(nullDateSubscriber, today = today).single()
        assertEquals("Kurozora+ (1 Month)", nullDateBadge.title)
        assertEquals("This account is a Kurozora+ subscriber.", nullDateBadge.description)
        assertEquals(R.drawable.badge_sub_1_month, nullDateBadge.drawableRes)
    }

    @Test
    fun uiCatalogAppIcons_all78IconsAnd10Categories_areValidUniqueAndPersistable() {
        val icons = UiCatalogData.appIcons
        assertEquals("Expected exact 78 official app icons", 78, icons.size)

        val expectedCategories = setOf(
            "Default",
            "Anime",
            "Apple",
            "Desserts",
            "Event",
            "Gems",
            "Nature",
            "Premium",
            "Special Edition",
            "Trends",
        )
        assertEquals(expectedCategories, icons.map { it.category }.toSet())

        val aliasRegex = Regex("^[a-z0-9_]+$")
        val ids = icons.map { it.id }
        assertEquals("All app icon IDs must be unique", icons.size, ids.toSet().size)
        icons.forEach { icon ->
            assertTrue("Invalid Android alias id '${icon.id}'", aliasRegex.matches(icon.id))
            assertNotNull("Icon '${icon.id}' must have a non-null drawableRes", icon.drawableRes)
            assertTrue("Icon '${icon.id}' must have a non-blank name", icon.name.isNotBlank())
        }

        val first = icons.first()
        assertEquals("default", first.id)
        assertEquals("Kurozora", first.name)

        // Persistence round-trip through SettingsManager + KurozoraAppState (pure JVM, context = null)
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val targetIcon = icons.first { it.id == "sakura" }
        val appState = KurozoraAppState(settingsManager = settingsManager)
        appState.selectAppIcon(targetIcon, showPremiumPrompt = false)
        assertEquals("sakura", appState.selectedAppIcon.id)

        val restoredAppState = KurozoraAppState(settingsManager = settingsManager)
        assertEquals("sakura", restoredAppState.selectedAppIcon.id)
        assertEquals("Sakura", restoredAppState.selectedAppIcon.name)
    }
}
