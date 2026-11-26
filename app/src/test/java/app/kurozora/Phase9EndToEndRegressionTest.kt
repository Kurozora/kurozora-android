package app.kurozora

import androidx.compose.ui.graphics.Color
import app.kurozora.core.config.AppConfig
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.PagedState
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.model.UiCatalogData
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kotlinx.coroutines.runBlocking
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.user.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Phase 9 Final Cross-Phase End-to-End Regression Suite.
 *
 * Verifies core architectural invariants across Phases 1–8:
 * 1. Navigation & route normalization (ID-based profile routing, never broken slug routes)
 * 2. PagedState multi-page append, deduplication, concurrent guard & non-destructive retry
 * 3. SettingsManager cold-restart persistence & KurozoraAppState restoration
 * 4. Target-scoped review & private-note isolation (no cross-entity leaks)
 * 5. Guest auth guards across protected routes and mutations (0 doomed 401 network calls)
 * 6. Source-tree stub regression guard (0 demo mode / TODO / hardcoded XML / broken slug routes)
 */
class Phase9EndToEndRegressionTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    // -------------------------------------------------------------------------
    // 1. Navigation, Entity Routing & ID-Based Profile Resolution
    // -------------------------------------------------------------------------

    @Test
    fun navigation_resolvesAllMajorRoutesAndUsesUserIdNeverSlug() {
        val store = InMemoryKeyValueStore()
        val settingsManager = SettingsManager(store)
        val accountManager = AccountManager(settingsManager)
        val appState = KurozoraAppState(
            initialAuthenticated = false,
            accountManager = accountManager,
            settingsManager = settingsManager,
        )

        val liveUser = User(
            id = "42069",
            type = "users",
            href = "/v1/users/42069",
            attributes = User.Attributes(
                slug = "monkey-d-luffy",
                username = "Luffy",
                email = "luffy@kurozora.test",
                biography = "King of the Pirates",
            )
        )
        appState.applyAuthenticatedUser(liveUser, token = "valid-session-token")

        // `/me` and library aliases must resolve using numeric/UUID userId (NEVER username slug)
        appState.navigate("/me")
        assertEquals("/profile/42069", appState.currentRoute)
        assertFalse(appState.currentRoute.contains("monkey-d-luffy"))

        appState.navigate("/library")
        assertEquals("/profile/42069/anime", appState.currentRoute)

        appState.navigate("/mangalist")
        assertEquals("/profile/42069/manga", appState.currentRoute)

        appState.navigate("/gamelist")
        assertEquals("/profile/42069/games", appState.currentRoute)

        // Direct User entity navigation must use user.id, never user.attributes.slug
        val otherUser = User(
            id = "9001",
            type = "users",
            href = "/v1/users/9001",
            attributes = User.Attributes(slug = "zoro-slug", username = "Zoro")
        )
        appState.navigateToEntity(otherUser)
        assertEquals("/profile/9001", appState.currentRoute)

        // Full kurozora.app URLs normalize cleanly
        appState.navigate("https://kurozora.app/anime/12345")
        assertEquals("/anime/12345", appState.currentRoute)

        // Search query encoding & back navigation
        appState.navigateToSearch("One Piece")
        assertTrue(appState.currentRoute.startsWith("/search?q="))
        assertTrue(appState.canNavigateBack())
        assertTrue(appState.navigateBack())
        assertEquals("/anime/12345", appState.currentRoute)

        // Protected routes resolve cleanly when authenticated
        val authProtectedRoutes = listOf(
            "/profile/settings",
            "/profile/settings/sessions",
            "/notifications",
            "/recap",
            "/feed",
            "/charts/anime",
            "/schedule",
            "/air-season",
            "/leaderboard",
            "/theme-store",
            "/privacy-policy",
        )
        authProtectedRoutes.forEach { route ->
            appState.navigate(route)
            assertEquals("Authenticated route failed to resolve: $route", route, appState.currentRoute)
        }

        // navigateReplacingCurrent replaces top of history stack cleanly
        appState.navigate("/random/anime")
        appState.navigateReplacingCurrent("/anime/777")
        assertEquals("/anime/777", appState.currentRoute)
        assertTrue(appState.navigateBack())
        assertEquals("/privacy-policy", appState.currentRoute)
    }

    // -------------------------------------------------------------------------
    // 2. PagedState Multi-Page Append, Dedup, Guard & Error Retry
    // -------------------------------------------------------------------------

    @Test
    fun pagedState_preservesPage1DeduplicatesAndRecoversFromLoadMoreError() {
        data class Entry(val id: String, val label: String)

        var state = PagedState<Entry>().startInitialLoad(clearExisting = true)
        assertTrue(state.isLoading)
        assertFalse(state.canLoadMore)

        // Page 1 with an intra-page duplicate
        state = state.replaceItems(
            newItems = listOf(Entry("1", "Ep 1"), Entry("2", "Ep 2"), Entry("1", "Ep 1 dup")),
            newNext = "/v1/items?page=2",
            keySelector = { it.id }
        )
        assertEquals(2, state.items.size)
        assertTrue(state.canLoadMore)
        assertEquals("/v1/items?page=2", state.nextUrl)

        // Begin Page 2 -> concurrent loadMore must be guarded off
        state = state.startLoadMore()
        assertTrue(state.isLoadingMore)
        assertFalse(state.canLoadMore)

        // Simulate transient Page 2 error -> Page 1 MUST stay intact and cursor remains retryable
        state = state.withLoadMoreError("Network timeout", offline = true)
        assertEquals(2, state.items.size)
        assertEquals("Network timeout", state.loadMoreError)
        assertTrue(state.isOffline)
        assertTrue(state.canLoadMore)

        // Retry Page 2 with overlapping item "2" -> deduplicated & appended cleanly without wiping Page 1
        state = state.startLoadMore().appendItems(
            newItems = listOf(Entry("2", "Ep 2 overlap"), Entry("3", "Ep 3"), Entry("4", "Ep 4")),
            newNext = null,
            keySelector = { it.id }
        )
        assertEquals(listOf("1", "2", "3", "4"), state.items.map { it.id })
        assertNull(state.loadMoreError)
        assertFalse(state.hasMore)
        assertFalse(state.canLoadMore)

        // Identity ID pagination invariant
        var idState = PagedState<String>().replaceIds(listOf("10", "20", "10"), "/v1/ids?page=2")
        assertEquals(listOf("10", "20"), idState.ids)
        idState = idState.appendIds(listOf("20", "30", "40", ""), null)
        assertEquals(listOf("10", "20", "30", "40"), idState.ids)
        assertFalse(idState.hasMore)
    }

    // -------------------------------------------------------------------------
    // 3. Cold-Restart Persistence Across SettingsManager & KurozoraAppState
    // -------------------------------------------------------------------------

    @Test
    fun settingsManager_persistsThemeCustomColorsIconAndRestoresAfterColdRestart() {
        val backingStore = InMemoryKeyValueStore()

        // Session 1: user selects a preset theme, custom icon, and custom theme color
        val manager1 = SettingsManager(backingStore)
        val appState1 = KurozoraAppState(settingsManager = manager1)

        val chosenTheme = KurozoraThemes.Sakura
        val chosenIcon = UiCatalogData.appIcons.last()

        appState1.selectTheme(chosenTheme, showPremiumPrompt = false)
        appState1.selectAppIcon(chosenIcon, showPremiumPrompt = false)

        // Simulate cold restart with fresh SettingsManager & KurozoraAppState backed by same store
        val manager2 = SettingsManager(backingStore)
        val appState2 = KurozoraAppState(settingsManager = manager2)

        assertEquals(chosenTheme.id, appState2.currentTheme.id)
        assertEquals(chosenIcon.name, appState2.selectedAppIcon.name)

        // Now customize accent tint color and verify cold restart restores custom theme tokens
        val customTint = Color(0xFF3366FF)
        appState2.updateCustomThemeColor("tint", customTint)

        val manager3 = SettingsManager(backingStore)
        val appState3 = KurozoraAppState(settingsManager = manager3)

        assertEquals("custom", appState3.currentTheme.id)
        assertEquals(customTint, appState3.currentTheme.tint)
        assertEquals(customTint, appState3.customThemeTokens.tint)
    }

    // -------------------------------------------------------------------------
    // 4. Target-Scoped Review & Private-Note Isolation
    // -------------------------------------------------------------------------

    @Test
    fun submittedReviews_areStrictlyScopedByEntityKindAndId() {
        val appState = KurozoraAppState(initialAuthenticated = true)

        appState.submitReview(
            targetId = "100",
            targetKind = "anime",
            score = 5.0,
            reviewText = "Peak anime adventure!",
            recommendation = "Recommended",
            hasSpoiler = false,
            privateNotes = "Watch with friends"
        )
        appState.submitReview(
            targetId = "100",
            targetKind = "manga",
            score = 4.5,
            reviewText = "Amazing manga paneling.",
            recommendation = "Recommended",
            hasSpoiler = true,
            privateNotes = "Chapter 1044 bookmark"
        )
        appState.submitReview(
            targetId = "200",
            targetKind = "anime",
            score = 3.5,
            reviewText = "Solid filler arc.",
            recommendation = "Mixed Feelings",
            hasSpoiler = false,
            privateNotes = ""
        )

        val anime100Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "100")
        val manga100Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.LITERATURES, "100")
        val anime200Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "200")
        val game100Reviews = appState.getSubmittedReviewsFor(KKLibrary.Kind.GAMES, "100")

        assertEquals(1, anime100Reviews.size)
        assertEquals("Peak anime adventure!", anime100Reviews.first().attributes.description)
        assertEquals("Watch with friends", appState.getPrivateNoteFor(KKLibrary.Kind.SHOWS, "100"))

        assertEquals(1, manga100Reviews.size)
        assertEquals("Amazing manga paneling.", manga100Reviews.first().attributes.description)
        assertEquals("Chapter 1044 bookmark", appState.getPrivateNoteFor(KKLibrary.Kind.LITERATURES, "100"))

        assertEquals(1, anime200Reviews.size)
        assertEquals("Solid filler arc.", anime200Reviews.first().attributes.description)
        assertEquals("", appState.getPrivateNoteFor(KKLibrary.Kind.SHOWS, "200"))

        // Same numeric ID under Games must NOT inherit Anime/Manga reviews
        assertTrue(game100Reviews.isEmpty())
        assertEquals("", appState.getPrivateNoteFor(KKLibrary.Kind.GAMES, "100"))

        // Removing Anime 100 review leaves Manga 100 & Anime 200 untouched
        appState.removeSubmittedReview(KKLibrary.Kind.SHOWS, "100", anime100Reviews.first().id)
        assertTrue(appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "100").isEmpty())
        assertEquals(1, appState.getSubmittedReviewsFor(KKLibrary.Kind.LITERATURES, "100").size)
        assertEquals(1, appState.getSubmittedReviewsFor(KKLibrary.Kind.SHOWS, "200").size)
    }

    // -------------------------------------------------------------------------
    // 5. Guest Auth Guard Invariant (Zero Doomed 401 Network Calls)
    // -------------------------------------------------------------------------

    @Test
    fun guestMode_guardsProtectedRoutesAndMutationsWithoutFiringApiCalls() = runBlocking {
        val networkHits = AtomicInteger(0)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me") { _, _ ->
                networkHits.incrementAndGet()
                MockRouteResponse(401, """{"errors":[{"status":"401","title":"Unauthorized"}]}""")
            }
            onRoute("shows/1/rate") { _, _ ->
                networkHits.incrementAndGet()
                MockRouteResponse(401, """{"errors":[{"status":"401","title":"Unauthorized"}]}""")
            }
            onRoute("reviews/55/report") { _, _ ->
                networkHits.incrementAndGet()
                MockRouteResponse(401, """{"errors":[{"status":"401","title":"Unauthorized"}]}""")
            }
        }

        val settingsManager = SettingsManager(InMemoryKeyValueStore())
        val accountManager = AccountManager(settingsManager)
        // Explicitly simulate Live API guest mode (`useMockKit = false`, unauthenticated, no token)
        val liveGuestConfig = AppConfig(
            apiKey = "",
            useMockKit = false,
        )
        val guestState = KurozoraAppState(
            initialAuthenticated = false,
            kurozoraKit = kit,
            accountManager = accountManager,
            appConfig = liveGuestConfig,
            settingsManager = settingsManager,
        )

        // syncAuthenticatedUserFromKit must be a no-op for guests
        guestState.syncAuthenticatedUserFromKit()
        assertEquals(0, networkHits.get())

        // Protected routes redirect cleanly to /sign-in with an informative alert
        listOf("/me", "/profile/settings/sessions", "/notifications", "/recap").forEach { protectedRoute ->
            guestState.activeAlert = null
            guestState.navigate(protectedRoute)
            assertEquals("/sign-in", guestState.currentRoute)
            assertNotNull("Expected sign-in alert for $protectedRoute", guestState.activeAlert)
        }

        // Guest mode never shows stale pre-sign-out library/favorite/reminder fallback badges
        assertEquals(
            KKLibrary.Status.NONE,
            guestState.getLibraryStatus(KKLibrary.Kind.SHOWS, "1", fallback = KKLibrary.Status.PLANNING)
        )
        assertFalse(guestState.isFavorited("1", fallback = true))
        assertFalse(guestState.isReminded("1", fallback = true))

        // Guest mutations must redirect to /sign-in and NOT mutate local caches
        guestState.setLibraryStatus(KKLibrary.Kind.SHOWS, "1", KKLibrary.Status.INPROGRESS)
        assertTrue(guestState.localLibrary.isEmpty())
        assertEquals("/sign-in", guestState.currentRoute)

        assertFalse(guestState.toggleFavorite("1"))
        assertTrue(guestState.favoritedIds.isEmpty())

        assertFalse(guestState.toggleReminder("1"))
        assertTrue(guestState.remindedIds.isEmpty())

        assertFalse(guestState.toggleEpisodeWatched("99"))
        assertTrue(guestState.watchedEpisodes.isEmpty())

        // Async review/report guards return friendly error string without hitting network
        val reviewErr = guestState.submitReviewAsync("1", "anime", 5.0, "Test", "Recommended", false)
        assertNotNull(reviewErr)
        assertTrue(reviewErr.orEmpty().contains("sign in", ignoreCase = true))

        val reportErr = guestState.reportReviewAsync("55", "Spam", "Details")
        assertNotNull(reportErr)
        assertTrue(reportErr.orEmpty().contains("sign in", ignoreCase = true))

        assertEquals("Guest guards must prevent doomed 401 network calls", 0, networkHits.get())
    }

    // -------------------------------------------------------------------------
    // 6. Source-Tree Stub & Anti-Pattern Regression Guard
    // -------------------------------------------------------------------------

    @Test
    fun mainSourceTree_containsZeroStubsHardcodedXmlOrBrokenProfileSlugRoutes() {
        val candidateRoots = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
        )
        val sourceRoot = candidateRoots.firstOrNull { it.exists() && it.isDirectory }
        assertNotNull("Could not locate app/src/main/java for regression scan", sourceRoot)

        val forbiddenPatterns = listOf(
            Regex("""demo\s+mode""", RegexOption.IGNORE_CASE),
            Regex("""demo@kurozora\.app""", RegexOption.IGNORE_CASE),
            Regex("""not\s+implemented""", RegexOption.IGNORE_CASE),
            Regex("""TODO\("""),
            Regex("""<myanimelist>""", RegexOption.IGNORE_CASE),
            Regex("/profile/\\\$handle"),
            Regex("/profile/\\\$\\{appState\\.userHandle\\}"),
            Regex("""GNU/Linux\s+192\.0\.2\.1"""),
            Regex("""2026\s*/\s*November"""),
            Regex("""2025\s+One\s+Piece"""),
        )

        val violations = mutableListOf<String>()
        sourceRoot!!.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                forbiddenPatterns.forEach { regex ->
                    if (regex.containsMatchIn(text)) {
                        violations.add("${file.path} matched forbidden pattern: ${regex.pattern}")
                    }
                }
            }

        assertTrue(
            "Found forbidden stub/anti-pattern remnants in main source tree:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
