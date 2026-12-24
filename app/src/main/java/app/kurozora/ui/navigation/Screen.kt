package app.kurozora.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * `Screen` sealed hierarchy matching `kurozora-android` `ui/navigation/Screen.kt`
 * while preserving direct 1:1 URL compatibility with `https://kurozora.app` routes (`ROUTES.md`).
 */
sealed class Screen(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector? = null,
    val unselectedIcon: ImageVector? = null,
) {
    fun createRoute(vararg args: String): String {
        var result = route
        args.forEach { arg ->
            val start = result.indexOf('{')
            val end = result.indexOf('}', start)
            if (start != -1 && end != -1) {
                result = result.substring(0, start) + arg + result.substring(end + 1)
            }
        }
        return result
    }

    data object Explore : Screen("/", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore)
    data object Schedule : Screen("/schedule", "Schedule", Icons.Filled.CalendarMonth, Icons.Filled.CalendarMonth)
    data object Charts : Screen("/charts", "Charts", Icons.Filled.Leaderboard, Icons.Filled.Leaderboard)
    data object Library : Screen("/animelist", "Library", Icons.AutoMirrored.Filled.LibraryBooks, Icons.AutoMirrored.Outlined.LibraryBooks)
    data object Search : Screen("/search", "Search", Icons.Filled.Search, Icons.Outlined.Search)
    data object Feed : Screen("/feed", "Feed", Icons.Filled.DynamicFeed, Icons.Outlined.DynamicFeed)
    data object Profile : Screen("/profile/{userId}", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    data object Notification : Screen("/notifications", "Notifications", Icons.Filled.Notifications, Icons.Outlined.Notifications)

    data object Login : Screen("/sign-in", "Sign In")
    data object SignUp : Screen("/sign-up", "Sign Up")
    data object SignUpChild : Screen("/sign-up/child", "Invite Family")
    data object ForgotPassword : Screen("/forgot-password", "Forgot Password")

    data object Favorite : Screen("/profile/{userId}/anime/favorites", "Favorites")
    data object Reminder : Screen("/profile/{userId}/anime/reminders", "Reminders")
    data object AirSeason : Screen("/anime/seasons/{year}/{season}", "Air Season")
    data object Settings : Screen("/profile/settings", "Settings")
    data object PersonalInformation : Screen("/settings/account/personal-info", "Personal Information")
    data object EmailVerification : Screen("/settings/account/email-verification", "Verify Email")
    data object ChangePassword : Screen("/settings/account/password", "Change Password")
    data object TwoFactorSettings : Screen("/settings/account/two-factor", "Two-Factor Authentication")
    data object PasskeysSettings : Screen("/settings/account/passkeys", "Passkeys")
    data object FamilySettings : Screen("/settings/account/family", "Family")
    data object CreateChildAccount : Screen("/settings/account/family/create", "Create Child Account")
    data object ChildAccountSettings : Screen("/settings/account/family/{childId}", "Child Account")
    data object ActiveSessions : Screen("/profile/settings/sessions", "Active Sessions")
    data object BlockedAccounts : Screen("/profile/settings/blocked", "Blocked Accounts")
    data object ThemeStore : Screen("/theme-store", "Theme Store")
    data object ThemeStoreCreate : Screen("/theme-store/create", "Create Theme")
    data object AppIcons : Screen("/app-icons", "App Icons")
    data object Stickers : Screen("/stickers", "Kuro-chan Stickers")
    data object RecapDetail : Screen("/recap", "Re:CAP")
    data object ExploreRecap : Screen("/explore/recap", "Re:CAP Archive")
    data object Leaderboard : Screen("/leaderboards/reputation", "Leaderboard")
    data object Kotodama : Screen("/kotodama", "Kotodama")
    data object KotodamaDaily : Screen("/kotodama/daily", "Kotodama Daily")
    data object KotodamaUnlimited : Screen("/kotodama/unlimited", "Kotodama Unlimited")
    data object KotodamaArchive : Screen("/kotodama/archive", "Kotodama Archive")
    data object KotodamaArchivePuzzle : Screen("/kotodama/archive/{date}", "Kotodama Archive Puzzle")
    data object KotodamaVersus : Screen("/kotodama/versus/{seed}", "Kotodama Versus")
    data object KotodamaLeaderboards : Screen("/kotodama/leaderboards", "Kotodama Leaderboards")
    data object KotodamaStats : Screen("/kotodama/me/stats", "Kotodama Stats")

    data object AnimeCatalog : Screen("/anime", "Anime")
    data object MangaCatalog : Screen("/manga", "Manga")
    data object GameCatalog : Screen("/games", "Games")
    data object SongCatalog : Screen("/songs", "Songs")
    data object CharacterCatalog : Screen("/characters", "Characters")
    data object PeopleCatalog : Screen("/people", "People")
    data object StudioCatalog : Screen("/studios", "Studios")
    data object GenreCatalog : Screen("/genres", "Genres")
    data object ThemeCatalog : Screen("/themes", "Themes")

    data object AnimeDetail : Screen("/anime/{showId}", "Anime Detail")
    data object MangaDetail : Screen("/manga/{litId}", "Manga Detail")
    data object GameDetail : Screen("/games/{gameId}", "Game Detail")
    data object CharacterDetail : Screen("/characters/{characterId}", "Character Detail")
    data object EpisodeDetail : Screen("/episodes/{episodeId}", "Episode Detail")
    data object PersonDetail : Screen("/people/{personId}", "Person Detail")
    data object StudioDetail : Screen("/studios/{studioId}", "Studio Detail")
    data object SongDetail : Screen("/songs/{songId}", "Song Detail")
    data object SeasonDetail : Screen("/seasons/{seasonId}/episodes", "Season Detail")
    data object ExploreCategoryDetail : Screen("/explore/{categoryId}", "Explore Category")

    data object ShowSeasonList : Screen("/anime/{showId}/seasons", "Show Season List")
    data object ShowCastList : Screen("/anime/{showId}/cast", "Show Cast List")
    data object ShowStaffList : Screen("/anime/{showId}/staff", "Show Staff List")
    data object ShowSongList : Screen("/anime/{showId}/songs", "Show Song List")
    data object ShowStudioList : Screen("/anime/{showId}/studios", "Show Studio List")
    data object ShowReviewList : Screen("/anime/{showId}/reviews", "Show Review List")
    data object ShowParentalGuide : Screen("/anime/{showId}/parentalguide", "Parents Guide")

    data object Welcome : Screen("/welcome", "Welcome")
    data object Compare : Screen("/compare", "Compare")
    data object KurozoraPlus : Screen("/kurozora-plus", "Kurozora+")
    data object TipJar : Screen("/tip-jar", "Tip Jar")

    // --- User Contributions & Catalog Editing ---
    data object ContributionsHub : Screen("/contributions", "Contributions")
    data object MyContributions : Screen("/profile/contributions", "Your Contributions")
    data object CommunityReview : Screen("/contributions/review", "Review Changes")
    data object NewContributionEntry : Screen("/contributions/new/{kind}", "Suggest New Entry")
    data object EditCatalogEntry : Screen("/{kind}/{entryId}/edit", "Suggest an Edit")
    data object NewSeasonEntry : Screen("/anime/{showId}/seasons/new", "Suggest a New Season")
    data object NewEpisodeEntry : Screen("/seasons/{seasonId}/episodes/new", "Suggest a New Episode")

    // --- Staff & Admin Contribution Tools ---
    data object StaffReviewQueue : Screen("/staff/review", "Review Queue")
    data object ImporterSuggestions : Screen("/staff/suggestions", "Suggestions")
    data object DeletedEntries : Screen("/staff/deleted", "Deleted Entries")
    data object EntryHistory : Screen("/{kind}/{entryId}/history", "History")
    data object EntryLocks : Screen("/{kind}/{entryId}/locks", "Locks")
    data object RefreshSources : Screen("/{kind}/{entryId}/refresh", "Refresh from Sources")
    data object EpisodeTools : Screen("/seasons/{seasonId}/episodes/tools", "Episode Tools")
    data object RenumberEpisodes : Screen("/seasons/{seasonId}/episodes/renumber", "Renumber Episodes")
    data object MergeEntry : Screen("/{kind}/{entryId}/merge", "Merge Entry")

    // --- Moderation & Timeout ---
    data object AccountTimeout : Screen("/account/timeout", "Account Suspension")
    data object StaffUserModeration : Screen("/staff/users/{userId}/moderation", "User Moderation")
}
