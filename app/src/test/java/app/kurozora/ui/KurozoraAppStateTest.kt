package app.kurozora.ui

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.auth.AuthViewModel
import app.kurozora.ui.screens.detail.episode.EpisodeDetailViewModel
import app.kurozora.ui.screens.detail.season.SeasonDetailViewModel
import app.kurozora.ui.screens.library.LibraryViewModel
import app.kurozora.ui.screens.notification.NotificationViewModel
import app.kurozora.ui.screens.profile.settings.ActiveSessionsViewModel
import app.kurozora.ui.screens.profile.settings.SettingsViewModel
import app.kurozora.ui.screens.recap.RecapItemViewModel
import app.kurozora.ui.screens.welcome.WelcomeViewModel
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.song.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests verifying state transitions, ID-based navigation history, authenticated vs guest routing,
 * direct SDK `KKLibrary.Kind`/`KKLibrary.Status` tracking, `Song` playback, theme switching,
 * and ViewModel StateFlows.
 */
class KurozoraAppStateTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createMockKit(): KurozoraKit = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
        requireAuthForMeEndpoints = false
    }

    @Test
    fun navigationAndBackStackMirrorHistoryManager() {
        val state = KurozoraAppState()
        assertEquals("/", state.currentRoute)
        assertFalse(state.canNavigateBack())

        state.navigate("/schedule")
        assertEquals("/schedule", state.currentRoute)
        assertTrue(state.canNavigateBack())

        state.navigate("/anime/1")
        assertEquals("/anime/1", state.currentRoute)

        assertTrue(state.navigateBack())
        assertEquals("/schedule", state.currentRoute)

        assertTrue(state.navigateBack())
        assertEquals("/", state.currentRoute)
        assertFalse(state.canNavigateBack())
    }

    @Test
    fun guestAuthGatedRoutesRedirectToSignInAndPresentAlert() {
        val state = KurozoraAppState(initialAuthenticated = false)
        listOf("/me", "/settings/sessions", "/profile/settings/sessions", "/notifications", "/recap", "/sign-up/child", "/anime/1/edit").forEach { gated ->
            state.navigate(gated)
            assertEquals("/sign-in", state.currentRoute)
            assertNotNull(state.activeAlert)
            state.activeAlert = null
        }
    }

    @Test
    fun authenticatedRoutesResolveDirectlyAndSupportSignOut() {
        val kit = createMockKit()
        val accountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val state = KurozoraAppState(initialAuthenticated = false, kurozoraKit = kit, accountManager = accountManager)
        state.applyAuthenticatedUser(kit.mockState!!.currentUser(), "mock-token")

        state.navigate("/me")
        assertEquals("/profile/1001", state.currentRoute)

        state.navigate("/library")
        assertEquals("/profile/1001/anime", state.currentRoute)

        state.navigate("/profile/settings")
        assertEquals("/profile/settings", state.currentRoute)

        state.navigate("/profile/settings/sessions")
        assertEquals("/profile/settings/sessions", state.currentRoute)

        state.navigate("/notifications")
        assertEquals("/notifications", state.currentRoute)

        state.navigate("/recap")
        assertEquals("/recap", state.currentRoute)

        state.navigate("/sign-up/child")
        assertEquals("/sign-up/child", state.currentRoute)

        // Authenticated /edit stays on page and presents catalog editor alert
        state.navigate("/anime/1/edit")
        assertEquals("/sign-up/child", state.currentRoute)
        assertNotNull(state.activeAlert)
        state.activeAlert = null

        // Sign out switches back to guest mode
        state.signOut()
        assertFalse(state.isAuthenticated)
        assertEquals("/", state.currentRoute)
    }

    @Test
    fun profileEditsReviewsReportsRemindersAndFavoritesUpdateState() {
        val state = KurozoraAppState()
        state.updateProfileInfo("Kirito Updated", "Updated bio")
        assertEquals("Kirito Updated", state.currentUserDisplayName)
        assertEquals("Updated bio", state.currentUserBio)

        assertTrue(state.toggleReminder("1"))
        assertTrue(state.isReminded("1"))

        assertTrue(state.toggleFavorite("2"))
        assertTrue(state.isFavorited("2"))

        state.submitReview(
            targetId = "1",
            targetKind = "Anime",
            score = 5.0,
            reviewText = "Masterpiece!",
            recommendation = "Recommended",
            hasSpoiler = false
        )
        assertEquals(1, state.submittedReviews.size)
        assertTrue(state.submittedReviews.first().attributes.description.orEmpty().contains("Masterpiece!"))

        state.reportReview("rev-1", "Unmarked spoilers")
        assertEquals("Unmarked spoilers", state.reportedReviewIds["rev-1"])
        assertNotNull(state.activeAlert)
    }

    @Test
    fun libraryStatusButtonPersistsLocallyAndSupportsRemoval() {
        val state = KurozoraAppState()
        state.setLibraryStatus(KKLibrary.Kind.SHOWS, "42", KKLibrary.Status.PLANNING)
        assertEquals(KKLibrary.Status.PLANNING, state.getLibraryStatus(KKLibrary.Kind.SHOWS, "42"))

        state.setLibraryStatus(KKLibrary.Kind.SHOWS, "42", KKLibrary.Status.NONE)
        assertEquals(KKLibrary.Status.NONE, state.getLibraryStatus(KKLibrary.Kind.SHOWS, "42"))
    }

    @Test
    fun songPlaybackOpensFloatingPlayerSupportsSeekAndStopWithoutWebPrompt() {
        val state = KurozoraAppState()
        val testSong = Song(
            id = "601",
            type = "songs",
            href = "/v1/songs/601",
            attributes = Song.Attributes(
                title = "Otonoke",
                artist = "Creepy Nuts",
            )
        )
        assertNull(state.nowPlayingSong)
        assertFalse(state.isSongPlaying)

        state.playOrPauseSong(testSong)
        assertEquals("601", state.nowPlayingSong?.id)
        assertTrue(state.isSongPlaying)
        assertNull(state.songPlaybackError)

        state.seekSongTo(12_500L)
        assertEquals(12_500L, state.playbackPositionMs)

        state.playOrPauseSong(testSong)
        assertFalse(state.isSongPlaying)

        state.stopSongPlayback()
        assertNull(state.nowPlayingSong)
        assertFalse(state.isSongPlaying)
        assertEquals(0L, state.playbackPositionMs)
    }

    @Test
    fun themeSelectionUpdatesLiveTokensAndTriggersSubscriptionSheetOnPremium() {
        val state = KurozoraAppState()
        state.selectTheme(KurozoraThemes.DayLight)
        assertEquals("day", state.currentTheme.id)
        assertNull(state.activeSubscriptionSheet)

        state.selectTheme(KurozoraThemes.Sakura)
        assertEquals("sakura", state.currentTheme.id)
        assertNotNull(state.activeSubscriptionSheet)
    }

    @Test
    fun viewModelsUpdateStateFlowsDeterministically() {
        val kit = createMockKit()
        val fetcher = ItemBatchFetcher(kit)

        val authVm = AuthViewModel(kit)
        authVm.setMode("sign-up")
        authVm.updateUsername("kirito")
        authVm.updateEmail("kirito@kurozora.app")
        authVm.updatePassword("secret123")
        assertEquals("sign-up", authVm.state.value.mode)
        assertEquals("kirito", authVm.state.value.username)
        assertEquals("kirito@kurozora.app", authVm.state.value.email)
        assertEquals("secret123", authVm.state.value.password)

        val libraryVm = LibraryViewModel(kit)
        libraryVm.selectKind(KKLibrary.Kind.LITERATURES)
        libraryVm.selectStatus(KKLibrary.Status.COMPLETED)
        assertEquals(KKLibrary.Kind.LITERATURES, libraryVm.state.value.selectedKind)
        assertEquals(KKLibrary.Status.COMPLETED, libraryVm.state.value.selectedStatus)

        val settingsVm = SettingsViewModel(kit)
        settingsVm.selectLetter("S")
        settingsVm.setActiveEditingSlot("tint")
        settingsVm.toggleSoundEffects()
        settingsVm.toggleShowSpoilersByDefault()
        assertEquals("S", settingsVm.state.value.selectedLetter)
        assertEquals("tint", settingsVm.state.value.activeEditingSlot)
        assertFalse(settingsVm.state.value.soundEffectsEnabled)
        assertTrue(settingsVm.state.value.showSpoilersByDefault)

        val sessionsVm = ActiveSessionsViewModel(kit)
        sessionsVm.toggleSelectMode()
        assertTrue(sessionsVm.state.value.isSelectMode)

        val notifVm = NotificationViewModel(kit)
        notifVm.toggleSelectMode()
        assertTrue(notifVm.state.value.isSelectMode)

        val recapVm = RecapItemViewModel(kit)
        recapVm.setArchiveMode(true)
        assertTrue(recapVm.state.value.isArchiveMode)

        val seasonVm = SeasonDetailViewModel(kit, fetcher)
        seasonVm.selectCanonFilter("FILLER")
        assertEquals("FILLER", seasonVm.state.value.selectedCanonFilter)

        val epVm = EpisodeDetailViewModel(kit, fetcher)
        assertFalse(epVm.state.value.isVideoPlaying)
        epVm.toggleVideoPlaying()
        assertTrue(epVm.state.value.isVideoPlaying)

        val welcomeVm = WelcomeViewModel(kit)
        welcomeVm.setPageSlug("compare")
        welcomeVm.toggleFaq(0)
        assertEquals("compare", welcomeVm.state.value.pageSlug)
        assertNull(welcomeVm.state.value.expandedFaqIndex)
    }
}
