package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.leaderboard.LeaderboardViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Phase AA-2 verification tests:
 * 1. Episode Detail has no fake video player / transport controls and renders a centered
 *    Watch Trailer button routing to `/anime/trailers?showId=...&videoUrl=...`.
 * 2. Leaderboard calls `kurozoraKit.leaderboard().getReputationLeaderboard(...)` with no
 *    multi-type `LeaderboardSort` selector or `searchUsers` / `query = "a"` workaround.
 * 3. `KurozoraDeepLinkParser.isTrustedInternalRoute` accepts `/leaderboards` and `/leaderboards/reputation`.
 * 4. Exact 7-locale `strings.xml` key parity and cleanup verification.
 */
class PhaseAAEpisodeTrailerAndLeaderboardTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) {
                delay(15L)
            }
        }
    }

    @Test
    fun episodeDetail_hasNoFakeVideoPlayerAndProvidesCenteredWatchTrailerButton() {
        val mainDir = findMainDir()
        val epDir = File(mainDir, "java/app/kurozora/ui/screens/detail/episode")
        val screenSrc = File(epDir, "EpisodeDetailScreen.kt").readText()
        val stateSrc = File(epDir, "EpisodeDetailState.kt").readText()
        val vmSrc = File(epDir, "EpisodeDetailViewModel.kt").readText()

        val forbiddenTokens = listOf(
            "isVideoPlaying",
            "toggleVideoPlaying",
            "08:12",
            "FastRewind",
            "FastForward",
            "VolumeUp",
            "Fullscreen",
        )
        listOf(
            "EpisodeDetailScreen.kt" to screenSrc,
            "EpisodeDetailState.kt" to stateSrc,
            "EpisodeDetailViewModel.kt" to vmSrc,
        ).forEach { (fileName, content) ->
            forbiddenTokens.forEach { token ->
                assertFalse(
                    "$fileName must not contain fake video player token '$token'",
                    content.contains(token),
                )
            }
        }

        assertTrue(
            "EpisodeDetailScreen.kt must center hero banner content",
            screenSrc.contains("contentAlignment = Alignment.Center"),
        )
        assertTrue(
            "EpisodeDetailScreen.kt must render R.string.trailers_watch button",
            screenSrc.contains("R.string.trailers_watch"),
        )
        assertTrue(
            "EpisodeDetailScreen.kt must route Watch Trailer to /anime/trailers with showId and videoUrl",
            screenSrc.contains("/anime/trailers?showId=") && screenSrc.contains("&videoUrl="),
        )
    }

    @Test
    fun leaderboard_usesReputationLeaderboardEndpointWithoutSortChipsOrSearchFallback() = runBlocking {
        // 1. Default mock kit returns [1002 (luffy, 500 rep), 1001 (kurozora_mock, 150 rep)]
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }
        val vm = LeaderboardViewModel(kit, ItemBatchFetcher(kit))
        vm.fetchLeaderboard()
        awaitUntil { vm.state.value.entries.size == 2 && !vm.state.value.isLoading }

        val entries = vm.state.value.entries
        assertEquals(listOf("1002", "1001"), entries.map { it.id })
        assertEquals("luffy", entries[0].attributes.slug)
        assertEquals(500, entries[0].attributes.reputationCount)
        assertEquals("kurozora_mock", entries[1].attributes.slug)
        assertEquals(150, entries[1].attributes.reputationCount)

        // 2. Source contract checks: no LeaderboardSort selector, no searchUsers / query = "a" fallback
        val mainDir = findMainDir()
        val lbDir = File(mainDir, "java/app/kurozora/ui/screens/leaderboard")
        val screenSrc = File(lbDir, "LeaderboardScreen.kt").readText()
        val stateSrc = File(lbDir, "LeaderboardState.kt").readText()
        val vmSrc = File(lbDir, "LeaderboardViewModel.kt").readText()

        listOf(
            "LeaderboardScreen.kt" to screenSrc,
            "LeaderboardState.kt" to stateSrc,
            "LeaderboardViewModel.kt" to vmSrc,
        ).forEach { (fileName, content) ->
            assertFalse("$fileName must not reference LeaderboardSort", content.contains("LeaderboardSort"))
            assertFalse("$fileName must not call searchUsers", content.contains("searchUsers"))
            assertFalse("$fileName must not use query = \"a\" workaround", content.contains("query = \"a\""))
        }

        assertTrue(
            "LeaderboardViewModel.kt must call kurozoraKit.leaderboard().getReputationLeaderboard",
            vmSrc.contains("kurozoraKit.leaderboard().getReputationLeaderboard("),
        )
    }

    @Test
    fun deepLinkSupport_trustsLeaderboardsAndReputationRoutes() {
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/leaderboards"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/leaderboards/reputation"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/leaderboard"))
    }

    @Test
    fun allSevenLocaleStringsXmlFiles_maintainExactKeyParityAfterCleanup() {
        val resRoot = File(findMainDir(), "res")
        val localeDirs = listOf(
            "values",
            "values-tr",
            "values-ja",
            "values-es",
            "values-de",
            "values-fr",
            "values-ar",
        )
        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val keysByLocale = linkedMapOf<String, Set<String>>()

        localeDirs.forEach { dirName ->
            val xmlFile = File(resRoot, "$dirName/strings.xml")
            assertTrue("Missing ${xmlFile.path}", xmlFile.exists())
            val document = docBuilder.parse(xmlFile)
            document.documentElement.normalize()
            val nodes = document.getElementsByTagName("string")
            val keys = linkedSetOf<String>()
            for (i in 0 until nodes.length) {
                val element = nodes.item(i) as Element
                val key = element.getAttribute("name").trim()
                assertFalse("Duplicate key '$key' in $dirName/strings.xml", keys.contains(key))
                keys.add(key)
            }
            keysByLocale[dirName] = keys
        }

        val englishKeys = keysByLocale["values"]!!
        assertTrue("leaderboard_sort_reputation must be retained", englishKeys.contains("leaderboard_sort_reputation"))

        val removedKeys = listOf(
            "leaderboard_sort_followers",
            "leaderboard_sort_ratings",
            "cd_replay",
            "cd_rewind",
            "cd_forward",
            "cd_volume",
            "cd_fullscreen",
        )
        localeDirs.forEach { dirName ->
            val localeKeys = keysByLocale[dirName]!!
            assertEquals("Key mismatch in $dirName/strings.xml", englishKeys, localeKeys)
            removedKeys.forEach { removed ->
                assertFalse("Removed key '$removed' should not remain in $dirName/strings.xml", localeKeys.contains(removed))
            }
        }
    }
}
