package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.core.util.categoryLabel
import app.kurozora.core.util.targetRoute
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.digest.DigestItemKind
import app.kurozora.ui.screens.digest.DigestNote
import app.kurozora.ui.screens.digest.DigestStat
import app.kurozora.ui.screens.digest.DigestStatKind
import app.kurozora.ui.screens.digest.DigestViewModel
import app.kurozora.ui.screens.digest.buildDigestSections
import app.kurozora.ui.screens.digest.digestDurationParts
import app.kurozora.ui.screens.digest.digestMomentumNotes
import app.kurozora.ui.screens.digest.digestMomentumStats
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.enums.WeeklyDigestSectionKind
import kurozorakit.data.models.digest.WeeklyDigestMomentum
import kurozorakit.data.models.digest.WeeklyDigestSection
import kurozorakit.data.models.episode.EpisodeIdentity
import kurozorakit.data.models.episode.EpisodeIdentityResponse
import kurozorakit.data.models.show.ShowIdentity
import kurozorakit.data.models.show.ShowIdentityResponse
import kurozorakit.data.models.user.notification.UserNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WeeklyDigestTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun mockKit() = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
    }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) { while (!condition()) delay(15L) }
    }

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun section(
        kind: String,
        position: Int,
        subtitle: String? = null,
        shows: List<String>? = null,
        episodes: List<String>? = null,
        momentum: WeeklyDigestMomentum? = null,
    ) = WeeklyDigestSection(
        id = kind,
        type = "digestSection",
        attributes = WeeklyDigestSection.Attributes(kind = kind, title = "T $kind", subtitle = subtitle, position = position, momentum = momentum),
        relationships = WeeklyDigestSection.Relationships(
            shows = shows?.let { ids -> ShowIdentityResponse(ids.map { ShowIdentity(it, "shows", "") }) },
            episodes = episodes?.let { ids -> EpisodeIdentityResponse(ids.map { EpisodeIdentity(it, "episodes", "") }) },
        ),
    )

    @Test
    fun sectionsAreOrderedByPositionAndEmptyOrUnknownOnesAreDropped() {
        val sections = buildDigestSections(
            listOf(
                section("trending", 3, episodes = listOf("e1", "e2")),
                section("hero", 0, subtitle = "Caption", shows = listOf("s1", "s2")),
                section("newEpisodes", 1, episodes = emptyList()),
                section("someFutureKind", 2, shows = listOf("s3")),
                section("momentum", 4, momentum = WeeklyDigestMomentum(hasMomentum = false)),
                section("growth", 5, subtitle = ""),
                section("becauseYouWatched", 6, shows = listOf("s4", "", "s5")),
            )
        )

        assertEquals(
            listOf(WeeklyDigestSectionKind.hero, WeeklyDigestSectionKind.trending, WeeklyDigestSectionKind.becauseYouWatched),
            sections.map { it.kind },
        )
        // The hero shows a single title with its caption.
        assertEquals(listOf("s1"), sections[0].itemIds)
        assertEquals("Caption", sections[0].subtitle)
        assertEquals(DigestItemKind.EPISODE, sections[1].itemKind)
        assertEquals(listOf("s4", "s5"), sections[2].itemIds)
    }

    @Test
    fun momentumStatsAndNotesFollowTheIosRules() {
        val full = WeeklyDigestMomentum(
            episodesWatched = 14, secondsWatched = 20_160, finishedCount = 2,
            lifetimeEpisodes = 480, nextMilestone = 500, episodesToMilestone = 20, weekStreak = 5, hasMomentum = true,
        )
        assertEquals(
            listOf(DigestStat(DigestStatKind.EPISODES, 14), DigestStat(DigestStatKind.TIME, 20_160), DigestStat(DigestStatKind.FINISHED, 2)),
            digestMomentumStats(full),
        )
        assertEquals(listOf(DigestNote.Milestone(20, 500), DigestNote.Streak(5)), digestMomentumNotes(full))

        // Watch time only counts alongside watched episodes; a one-week streak is not shown.
        val finishedOnly = WeeklyDigestMomentum(secondsWatched = 600, finishedCount = 1, weekStreak = 1, hasMomentum = true)
        assertEquals(listOf(DigestStat(DigestStatKind.FINISHED, 1)), digestMomentumStats(finishedOnly))
        assertTrue(digestMomentumNotes(finishedOnly).isEmpty())

        assertEquals(5 to 36, digestDurationParts(20_160))
        assertEquals(0 to 45, digestDurationParts(2_700))
        assertEquals(0 to 0, digestDurationParts(-5))
    }

    @Test
    fun viewModelLoadsAndHydratesTheMockDigest() = runBlocking {
        val kit = mockKit()
        val vm = DigestViewModel(kit, ItemBatchFetcher(kit))
        vm.loadIfNeeded()
        awaitUntil { vm.state.value.hasLoaded || vm.state.value.error != null }

        val state = vm.state.value
        assertNull(state.error)
        assertFalse(state.isLoading)
        val kinds = state.sections.map { it.kind }
        assertEquals(WeeklyDigestSectionKind.hero, kinds.first())
        assertTrue(WeeklyDigestSectionKind.momentum in kinds)
        assertTrue(WeeklyDigestSectionKind.growth in kinds)
        state.sections.forEach { section ->
            val hydrated = when (section.itemKind) {
                DigestItemKind.SHOW -> state.shows.keys
                DigestItemKind.GAME -> state.games.keys
                DigestItemKind.EPISODE -> state.episodes.keys
                DigestItemKind.PERSON -> state.people.keys
                DigestItemKind.NONE -> null
            }
            if (hydrated != null) {
                assertTrue("${section.kind} items must be hydrated", section.itemIds.all { it in hydrated })
            }
        }

        // A second call does not refetch once loaded.
        vm.loadIfNeeded()
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun digestIsReachableFromNotificationsDeepLinksAndTheRouter() {
        val notif = UserNotification(id = "n-1", attributes = UserNotification.Attributes(type = UserNotificationType.NewDigest))
        assertEquals("/digest", notif.targetRoute)
        assertEquals("YOUR WEEK", notif.categoryLabel)

        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/digest"))
        assertEquals("/digest", KurozoraDeepLinkParser.parse("https://kurozora.app/digest")?.route)

        val mainDir = findMainDir()
        assertTrue(File(mainDir, "AndroidManifest.xml").readText().contains("android:pathPrefix=\"/digest\""))
        val router = File(mainDir, "java/app/kurozora/ui/navigation/KurozoraRouter.kt").readText()
        assertTrue(router.contains("segments[0] == \"digest\" -> DigestScreen"))
        assertTrue(File(mainDir, "java/app/kurozora/di/AppModule.kt").readText().contains("DigestViewModel(get(), get())"))
        assertTrue(
            File(mainDir, "java/app/kurozora/ui/screens/notification/NotificationScreen.kt").readText()
                .contains("appState.navigate(\"/digest\")")
        )
    }
}
