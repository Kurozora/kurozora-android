package app.kurozora

import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.R
import app.kurozora.ui.screens.kotodama.KotodamaArchiveViewModel
import app.kurozora.ui.screens.kotodama.KotodamaBoardState
import app.kurozora.ui.screens.kotodama.KotodamaGameViewModel
import app.kurozora.ui.screens.kotodama.KotodamaGuestTokenStore
import app.kurozora.ui.screens.kotodama.KotodamaHubViewModel
import app.kurozora.ui.screens.kotodama.KotodamaLeaderboardTab
import app.kurozora.ui.screens.kotodama.KotodamaLeaderboardsViewModel
import app.kurozora.ui.screens.kotodama.KotodamaPuzzle
import app.kurozora.ui.screens.kotodama.KotodamaStatsViewModel
import app.kurozora.ui.screens.kotodama.KotodamaTile
import app.kurozora.ui.screens.kotodama.formatKotodamaCountdown
import app.kurozora.ui.screens.kotodama.formatKotodamaDuration
import app.kurozora.ui.screens.kotodama.isValidKotodamaDate
import app.kurozora.ui.screens.kotodama.kotodamaSubjectRoute
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KotodamaGameMode
import kurozorakit.data.enums.KotodamaGameStatus
import kurozorakit.data.enums.KotodamaTileState
import kurozorakit.data.models.kotodama.KotodamaGame
import kurozorakit.data.models.kotodama.KotodamaGuess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/**
 * Kotodama minigame: pure board layout, guest token persistence, the hub/game/archive/
 * leaderboard/stats ViewModels against the SDK's stateful mock backend, and routing wiring.
 */
class KotodamaMinigameTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private suspend fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        withTimeout(timeoutMs) {
            while (!condition()) delay(15L)
        }
    }

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun KotodamaGameViewModel.type(word: String) = word.forEach { typeLetter(it) }

    // region Pure helpers

    @Test
    fun boardState_laysOutGuessesPendingRowAndStrongestKeyboardFeedback() {
        val game = KotodamaGame(
            id = "1",
            attributes = KotodamaGame.Attributes(
                guessCount = 2,
                guesses = listOf(
                    KotodamaGuess(position = 2, guess = "tatas", feedback = "HMMMM"),
                    KotodamaGuess(position = 1, guess = "saber", feedback = "MPMMM"),
                ),
            ),
        )

        val board = KotodamaBoardState.from(game, pendingGuess = "lu")

        assertEquals(6, board.rows.size)
        assertTrue(board.rows.all { it.size == 5 })
        assertEquals(2, board.activeRowIndex)
        // Rows are sorted by position, so "saber" comes first.
        assertEquals(KotodamaTile.Revealed('S', KotodamaTileState.miss), board.rows[0][0])
        assertEquals(KotodamaTile.Revealed('T', KotodamaTileState.hit), board.rows[1][0])
        assertEquals(KotodamaTile.Pending('L'), board.rows[2][0])
        assertEquals(KotodamaTile.Pending('U'), board.rows[2][1])
        assertEquals(KotodamaTile.Empty, board.rows[2][2])
        assertEquals(KotodamaTile.Empty, board.rows[3][0])
        // "A" is present in row 1 but a miss in row 2: the stronger state wins.
        assertEquals(KotodamaTileState.present, board.keyboard['A'])
        assertEquals(KotodamaTileState.hit, board.keyboard['T'])
    }

    @Test
    fun boardState_hasNoActiveRowOnceFinished() {
        val game = KotodamaGame(
            id = "1",
            attributes = KotodamaGame.Attributes(
                status = KotodamaGameStatus.won,
                guessCount = 1,
                guesses = listOf(KotodamaGuess(position = 1, guess = "luffy", feedback = "HHHHH")),
            ),
        )
        val board = KotodamaBoardState.from(game, pendingGuess = "ab")
        assertNull(board.activeRowIndex)
        assertTrue(board.rows.drop(1).flatten().all { it == KotodamaTile.Empty })
    }

    @Test
    fun helpers_formatCountdownDurationsRoutesAndDates() {
        assertEquals("01:02:03", formatKotodamaCountdown(3723))
        assertEquals("00:00:00", formatKotodamaCountdown(-5))
        assertEquals("1:05", formatKotodamaDuration(65_000))
        assertEquals("1:00:01", formatKotodamaDuration(3_601_000))
        assertNull(formatKotodamaDuration(null))
        assertNull(formatKotodamaDuration(0))

        assertEquals("/anime/2", kotodamaSubjectRoute("shows", "2"))
        assertEquals("/manga/101", kotodamaSubjectRoute("literatures", "101"))
        assertEquals("/characters/301", kotodamaSubjectRoute("characters", "301"))
        assertEquals("/people/9", kotodamaSubjectRoute("people", "9"))
        assertEquals("/songs/4", kotodamaSubjectRoute("songs", "4"))
        assertNull(kotodamaSubjectRoute("unknown", "4"))
        assertNull(kotodamaSubjectRoute("shows", " "))

        assertTrue(isValidKotodamaDate("2026-11-29"))
        assertFalse(isValidKotodamaDate("2026-11-29/../x"))
        assertFalse(isValidKotodamaDate(null))
    }

    @Test
    fun guestTokenStore_createsTokenOnceAndReusesIt() {
        val store = InMemoryKeyValueStore()
        var generated = 0
        val tokens = KotodamaGuestTokenStore(store) { generated++; "guest-$generated" }

        assertEquals("guest-1", tokens.getOrCreate())
        assertEquals("guest-1", tokens.getOrCreate())
        assertEquals("guest-1", KotodamaGuestTokenStore(store) { "other" }.getOrCreate())
        assertEquals(1, generated)
    }

    // endregion

    // region ViewModels

    @Test
    fun gameViewModel_guestUnlimited_rejectsShortGuessesThenSolvesWord() = runBlocking {
        val kit = KurozoraKit.mock()
        val store = InMemoryKeyValueStore()
        val vm = KotodamaGameViewModel(kit, KotodamaGuestTokenStore(store))

        vm.start(KotodamaPuzzle.Unlimited, isAuthenticated = false)
        awaitUntil { vm.state.value.game != null }
        val game = vm.state.value.game!!
        assertEquals(KotodamaGameMode.unlimited, game.attributes.mode)
        assertNotNull("Guests must persist a guest token", store.getStringOrNull(KotodamaGuestTokenStore.KEY))

        vm.type("ab")
        vm.submitGuess()
        assertEquals(R.string.kotodama_incomplete_guess, vm.state.value.messageRes)
        assertEquals(1, vm.state.value.shakeCount)

        vm.deleteLetter()
        vm.deleteLetter()
        vm.type("sab3er!x")
        assertEquals("SABER", vm.state.value.pendingGuess)
        vm.submitGuess()
        awaitUntil { vm.state.value.game?.attributes?.guessCount == 1 && !vm.state.value.isSubmitting }
        assertEquals("", vm.state.value.pendingGuess)
        assertFalse(vm.state.value.isFinished)

        // The mock's first unlimited word is "luffy".
        vm.type("luffy")
        vm.submitGuess()
        awaitUntil { vm.state.value.isFinished }
        val finished = vm.state.value.game!!
        assertEquals(KotodamaGameStatus.won, finished.attributes.status)
        assertEquals("luffy", finished.answer)
        assertEquals("/characters/301", kotodamaSubjectRoute(finished.subject?.type, finished.subject?.id))

        // Typing after the game ends is ignored.
        vm.type("a")
        assertEquals("", vm.state.value.pendingGuess)

        vm.startNewWord()
        awaitUntil { vm.state.value.game?.id != finished.id && !vm.state.value.isStartingNewWord }
        assertFalse(vm.state.value.isFinished)
        assertEquals(KotodamaPuzzle.Unlimited, vm.state.value.puzzle)
    }

    @Test
    fun gameViewModel_dailyLoadsPuzzleAndRefreshesStatsAfterFinishing() = runBlocking {
        val kit = KurozoraKit.mock()
        val vm = KotodamaGameViewModel(kit, KotodamaGuestTokenStore(InMemoryKeyValueStore()))

        vm.start(KotodamaPuzzle.Daily, isAuthenticated = true)
        awaitUntil { vm.state.value.game != null }
        val game = vm.state.value.game!!
        assertEquals(KotodamaGameMode.daily, game.attributes.mode)
        assertEquals(42, game.puzzleNumber)
        assertTrue(vm.state.value.isDaily)

        vm.type("luffy")
        vm.submitGuess()
        awaitUntil { vm.state.value.isFinished && vm.state.value.stats != null }
        assertEquals(KotodamaGameStatus.won, vm.state.value.game!!.attributes.status)
        assertTrue(vm.state.value.game!!.shareGrid.startsWith("Kotodama #42 1/6"))
    }

    @Test
    fun hubViewModel_guestsNeedSignInAndMembersGetDailyStatsAndPeek() = runBlocking {
        val kit = KurozoraKit.mock()
        val vm = KotodamaHubViewModel(kit)

        vm.load(isAuthenticated = false)
        assertTrue(vm.state.value.requiresSignIn)
        assertNull(vm.state.value.daily)

        vm.load(isAuthenticated = true)
        awaitUntil { vm.state.value.daily != null && !vm.state.value.isLoading }
        assertFalse(vm.state.value.requiresSignIn)
        assertEquals(42, vm.state.value.daily!!.puzzleNumber)
        assertTrue(vm.state.value.topEntries.size <= KotodamaHubViewModel.PEEK_LIMIT)
    }

    @Test
    fun archiveLeaderboardsAndStatsViewModels_loadFromKotodamaEndpoints() = runBlocking {
        val kit = KurozoraKit.mock()

        val archive = KotodamaArchiveViewModel(kit)
        archive.load()
        awaitUntil { !archive.state.value.paged.isLoading && archive.state.value.paged.items.isNotEmpty() }
        val dates = archive.state.value.paged.items.map { it.attributes.puzzleDate }
        assertEquals(listOf("2026-11-29", "2026-11-28", "2026-11-27", "2026-11-26"), dates)
        assertTrue(dates.all { isValidKotodamaDate(it) })

        val leaderboards = KotodamaLeaderboardsViewModel(kit)
        leaderboards.load()
        awaitUntil { leaderboards.state.value.daily != null }
        leaderboards.selectTab(KotodamaLeaderboardTab.STREAK)
        awaitUntil { leaderboards.state.value.streak != null }
        assertEquals(KotodamaLeaderboardTab.STREAK, leaderboards.state.value.tab)

        val stats = KotodamaStatsViewModel(kit)
        stats.load()
        awaitUntil { !stats.state.value.isLoading }
        assertNotNull(stats.state.value.stats)
    }

    // endregion

    // region Wiring

    @Test
    fun routing_deepLinksNavigationAndManifestIncludeKotodama() {
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/kotodama"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/kotodama/unlimited"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/kotodama/archive/2026-11-29"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/kotodama/versus/abc123"))
        assertFalse(KurozoraDeepLinkParser.isTrustedInternalRoute("/kotodama/../settings"))

        val mainDir = findMainDir()
        val router = File(mainDir, "java/app/kurozora/ui/navigation/KurozoraRouter.kt").readText()
        assertTrue(router.contains("segments[0] == \"kotodama\""))
        listOf("KotodamaHubScreen", "KotodamaGameScreen", "KotodamaArchiveScreen", "KotodamaLeaderboardsScreen", "KotodamaStatsScreen")
            .forEach { assertTrue("Router must render $it", router.contains(it)) }

        val shell = File(mainDir, "java/app/kurozora/ui/components/KurozoraShell.kt").readText()
        assertTrue(shell.contains("NavMenuItem(\"Kotodama\", \"/kotodama\""))

        val manifest = File(mainDir, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:pathPrefix=\"/kotodama\""))

        val module = File(mainDir, "java/app/kurozora/di/AppModule.kt").readText()
        listOf("KotodamaHubViewModel", "KotodamaGameViewModel", "KotodamaArchiveViewModel", "KotodamaLeaderboardsViewModel", "KotodamaStatsViewModel", "KotodamaGuestTokenStore")
            .forEach { assertTrue("AppModule must provide $it", module.contains(it)) }
    }

    // endregion
}
