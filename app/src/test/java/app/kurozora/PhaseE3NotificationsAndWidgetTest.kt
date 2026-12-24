package app.kurozora

import androidx.compose.ui.graphics.toArgb
import app.kurozora.core.notifications.EpisodeReminderPlanner
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.test.MainDispatcherRule
import app.kurozora.ui.screens.profile.settings.SettingsCategory
import app.kurozora.ui.screens.profile.settings.SettingsPrefKeys
import app.kurozora.ui.screens.profile.settings.buildSettingsSearchIndex
import app.kurozora.ui.screens.profile.settings.filterSettingsSearch
import app.kurozora.test.ResourceStrings
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.widget.FileWidgetSnapshotStorage
import app.kurozora.widget.KurozoraWidgetSnapshot
import app.kurozora.widget.WidgetShowItem
import app.kurozora.widget.WidgetSnapshotStorage
import app.kurozora.widget.WidgetSnapshotStore
import app.kurozora.widget.buildWidgetShowItems
import kotlinx.datetime.Instant
import kurozorakit.data.models.show.Show
import kurozorakit.data.models.show.attributes.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneOffset
import java.util.Locale

class PhaseE3NotificationsAndWidgetTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun fakeShow(
        id: String,
        title: String,
        nextBroadcastEpochSec: Long? = null,
        studio: String? = "Toei Animation",
        mediaTypeName: String = "TV",
        episodeCount: Int = 12,
        airDay: String? = null,
    ): Show = Show(
        id = id,
        attributes = Show.Attributes(
            title = title,
            studio = studio,
            type = MediaType(name = mediaTypeName),
            episodeCount = episodeCount,
            airDay = airDay,
            nextBroadcastAt = nextBroadcastEpochSec?.let { Instant.fromEpochSeconds(it) },
        ),
    )

    // -------------------------------------------------------------------------
    // 1. EpisodeReminderPlanner: Planning, Lead Time, Dedupe & Pruning
    // -------------------------------------------------------------------------

    @Test
    fun planUpcomingReminders_filtersWindowAppliesLeadMinutesAndDedupesDeterministically() {
        val nowSec = 1_760_000_000L
        val nowMs = nowSec * 1_000L
        val leadMinutes = 15

        // Broadcast in 10 min -> trigger is 5 min ago (inside 15-min grace window) => delay clamped to 0ms
        val inGrace = fakeShow("10", "One Piece", nextBroadcastEpochSec = nowSec + 10 * 60)
        // Broadcast in 2 hours -> trigger is 105 min from now
        val inTwoHours = fakeShow("20", "Frieren", nextBroadcastEpochSec = nowSec + 120 * 60)
        // Duplicate ID of show 20 should be ignored
        val duplicateShow = fakeShow("20", "Frieren Duplicate", nextBroadcastEpochSec = nowSec + 120 * 60)
        // Already notified show (within horizon, but dedupeKey present)
        val alreadyNotified = fakeShow("30", "Dandadan", nextBroadcastEpochSec = nowSec + 60 * 60)
        // Broadcast 40 min ago -> trigger was 55 min ago (outside 15-min grace window) => filtered out
        val tooOld = fakeShow("40", "Old Episode", nextBroadcastEpochSec = nowSec - 40 * 60)
        // Broadcast in 30 hours -> trigger is 29h45m away (beyond 24h horizon) => filtered out
        val beyondHorizon = fakeShow("50", "Next Week Anime", nextBroadcastEpochSec = nowSec + 30 * 3600)
        // Show with null nextBroadcastAt => filtered out
        val noBroadcast = fakeShow("60", "TBA Anime", nextBroadcastEpochSec = null)

        val alreadyKeys = setOf(EpisodeReminderPlanner.buildDedupeKey("30", nowSec + 60 * 60))

        val planned = EpisodeReminderPlanner.planUpcomingReminders(
            shows = listOf(inTwoHours, noBroadcast, beyondHorizon, tooOld, alreadyNotified, duplicateShow, inGrace),
            nowEpochMs = nowMs,
            leadMinutes = leadMinutes,
            alreadyNotifiedKeys = alreadyKeys,
            horizonHours = 24L,
        )

        assertEquals(2, planned.size)

        // Sorted ascending by broadcastEpochSeconds
        val first = planned[0]
        assertEquals("10", first.showId)
        assertEquals("One Piece", first.showTitle)
        assertEquals(nowSec + 10 * 60, first.broadcastEpochSeconds)
        assertEquals(0L, first.triggerDelayMs)
        assertEquals("10:${nowSec + 10 * 60}", first.dedupeKey)
        assertEquals(15, first.leadMinutes)

        val second = planned[1]
        assertEquals("20", second.showId)
        assertEquals("Frieren", second.showTitle)
        assertEquals(nowSec + 120 * 60, second.broadcastEpochSeconds)
        assertEquals(105L * 60_000L, second.triggerDelayMs)
        assertEquals("20:${nowSec + 120 * 60}", second.dedupeKey)
        assertEquals(15, second.leadMinutes)
    }

    @Test
    fun pruneExpiredNotifiedKeys_removesEntriesOlderThan48HoursAndMalformedKeys() {
        val nowSec = 1_760_000_000L
        val validRecent = "10:${nowSec - 10 * 3600}"       // 10h ago -> keep
        val validBoundary = "11:${nowSec - 48 * 3600}"     // exactly 48h ago -> keep
        val validFuture = "12:${nowSec + 3600}"            // 1h ahead -> keep
        val expired = "13:${nowSec - (48 * 3600 + 1)}"     // 48h + 1s ago -> prune
        val ancient = "14:100000"                          // ancient -> prune
        val malformedNoColon = "invalidkey"                // malformed -> prune
        val malformedBadEpoch = "15:notanumber"            // malformed -> prune

        val pruned = EpisodeReminderPlanner.pruneExpiredNotifiedKeys(
            keys = setOf(validRecent, validBoundary, validFuture, expired, ancient, malformedNoColon, malformedBadEpoch),
            nowEpochSeconds = nowSec,
        )

        assertEquals(setOf(validRecent, validBoundary, validFuture), pruned)
    }

    // -------------------------------------------------------------------------
    // 2. SettingsManager, KurozoraAppState & Settings Search Index
    // -------------------------------------------------------------------------

    @Test
    fun settingsManagerAndAppState_persistEpisodeReminderPreferencesDedupeAndResetCleanly() {
        val store = InMemoryKeyValueStore()
        val settings1 = SettingsManager(store)

        // Clean defaults
        assertFalse(settings1.isEpisodeReminderNotificationsEnabled())
        assertEquals(15, settings1.getEpisodeReminderLeadMinutes())
        assertEquals(0, settings1.getScheduledReminderCount())
        assertTrue(settings1.getNotifiedBroadcastKeys().isEmpty())

        val appState1 = KurozoraAppState(settingsManager = settings1)
        assertFalse(appState1.episodeReminderNotificationsEnabled)
        assertEquals(15, appState1.episodeReminderLeadMinutes)

        // Enable notifications & update lead time to 30m
        appState1.updateEpisodeReminderNotificationsEnabled(true)
        appState1.updateEpisodeReminderLeadMinutes(30)
        settings1.setScheduledReminderCount(4)

        val nowSec = 1_760_000_000L
        settings1.setNotifiedBroadcastKeys(setOf("old:${nowSec - 72 * 3600}", "recent:${nowSec - 3600}"))
        val afterMark = settings1.markBroadcastNotified("new:${nowSec + 600}", nowSec)
        assertEquals(setOf("recent:${nowSec - 3600}", "new:${nowSec + 600}"), afterMark)

        // Invalid lead minutes safely normalize to 15
        settings1.setEpisodeReminderLeadMinutes(42)
        assertEquals(15, settings1.getEpisodeReminderLeadMinutes())
        appState1.updateEpisodeReminderLeadMinutes(60)
        assertEquals(60, appState1.episodeReminderLeadMinutes)

        // Simulated cold restart with fresh SettingsManager & KurozoraAppState
        val settings2 = SettingsManager(store)
        val appState2 = KurozoraAppState(settingsManager = settings2)
        assertTrue(appState2.episodeReminderNotificationsEnabled)
        assertEquals(60, appState2.episodeReminderLeadMinutes)
        assertEquals(4, settings2.getScheduledReminderCount())
        assertEquals(setOf("recent:${nowSec - 3600}", "new:${nowSec + 600}"), settings2.getNotifiedBroadcastKeys())

        // Reset local preferences wipes all 4 reminder keys back to clean defaults
        appState2.resetLocalPreferences()
        assertFalse(appState2.episodeReminderNotificationsEnabled)
        assertEquals(15, appState2.episodeReminderLeadMinutes)
        assertFalse(settings2.isEpisodeReminderNotificationsEnabled())
        assertEquals(15, settings2.getEpisodeReminderLeadMinutes())
        assertEquals(0, settings2.getScheduledReminderCount())
        assertTrue(settings2.getNotifiedBroadcastKeys().isEmpty())
    }

    @Test
    fun settingsSearchIndex_indexesEpisodeBroadcastRemindersUnderNotificationsCategory() {
        val index = buildSettingsSearchIndex(isAuthenticated = true)

        val reminderHit = filterSettingsSearch(index, "broadcast reminders", ResourceStrings.English)
            .firstOrNull { it.key == SettingsPrefKeys.NOTIFICATIONS_EPISODE_REMINDERS }
        assertNotNull("Expected Episode Broadcast Reminders search entry", reminderHit)
        assertEquals(SettingsCategory.NOTIFICATIONS, reminderHit!!.category)
        assertEquals("Notifications > Episode Broadcast Reminders", reminderHit.breadcrumb(ResourceStrings.English))

        val timingHit = filterSettingsSearch(index, "reminder timing", ResourceStrings.English)
            .firstOrNull { it.key == SettingsPrefKeys.NOTIFICATIONS_REMINDER_TIMING }
        assertNotNull("Expected Reminder Timing search entry", timingHit)
        assertEquals(SettingsCategory.NOTIFICATIONS, timingHit!!.category)

        val syncHit = filterSettingsSearch(index, "sync reminders", ResourceStrings.English)
            .firstOrNull { it.key == SettingsPrefKeys.NOTIFICATIONS_SYNC_REMINDERS_NOW }
        assertNotNull("Expected Sync Reminders Now search entry", syncHit)
        assertEquals(SettingsCategory.NOTIFICATIONS, syncHit!!.category)
    }

    // -------------------------------------------------------------------------
    // 3. WidgetSnapshotStore: Atomic File I/O, Corrupt Fallback, Sorting & Theme
    // -------------------------------------------------------------------------

    @Test
    fun widgetSnapshotStore_atomicFileRoundTripAndThemePaletteUpdates() {
        val snapshotFile = File(tempFolder.root, WidgetSnapshotStore.SNAPSHOT_FILE_NAME)
        val store = WidgetSnapshotStore(FileWidgetSnapshotStorage(snapshotFile))

        // Default snapshot when file does not yet exist
        val initial = store.read()
        assertEquals(KurozoraWidgetSnapshot.DEFAULT_BG_PRIMARY_ARGB, initial.bgPrimaryArgb)
        assertEquals(KurozoraWidgetSnapshot.DEFAULT_TINT_ARGB, initial.tintArgb)
        assertTrue(initial.todaySchedule.isEmpty())

        val nowMs = 1_760_000_000_000L
        val sampleShows = listOf(
            fakeShow("101", "One Piece", nextBroadcastEpochSec = 1_760_003_600L, studio = "Toei Animation"),
            fakeShow("102", "Frieren", nextBroadcastEpochSec = 1_760_001_800L, studio = "Madhouse"),
        )
        store.updateTodaySchedule(
            shows = sampleShows,
            dateIso = "2025-10-09",
            dateLabel = "Thu, Oct 9",
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
            locale = Locale.US,
        )
        store.updateUpNextReminders(
            shows = listOf(sampleShows.first()),
            isAuthenticated = true,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
            locale = Locale.US,
        )
        store.updateThemePalette(KurozoraThemes.Sakura)

        assertTrue("Snapshot JSON file must exist after atomic write", snapshotFile.exists())
        assertFalse("Atomic temp file must be cleaned up", File(tempFolder.root, "${snapshotFile.name}.tmp").exists())

        // Fresh store reading same file recovers exact state
        val reloaded = WidgetSnapshotStore(FileWidgetSnapshotStorage(snapshotFile)).read()
        assertEquals("2025-10-09", reloaded.dateIso)
        assertEquals("Thu, Oct 9", reloaded.dateLabel)
        assertTrue(reloaded.isAuthenticated)
        assertEquals(KurozoraThemes.Sakura.bgPrimary.toArgb(), reloaded.bgPrimaryArgb)
        assertEquals(KurozoraThemes.Sakura.bgSecondary.toArgb(), reloaded.bgSecondaryArgb)
        assertEquals(KurozoraThemes.Sakura.tint.toArgb(), reloaded.tintArgb)
        assertEquals(KurozoraThemes.Sakura.textPrimary.toArgb(), reloaded.textPrimaryArgb)
        assertEquals(KurozoraThemes.Sakura.textSecondary.toArgb(), reloaded.textSecondaryArgb)
        // Schedule items preserved & sorted (Frieren earlier than One Piece)
        assertEquals(listOf("102", "101"), reloaded.todaySchedule.map { it.showId })
        assertEquals(listOf("101"), reloaded.upNextReminders.map { it.showId })
    }

    @Test
    fun widgetSnapshotStore_corruptedJsonFallsBackGracefullyToDefaultSnapshot() {
        val corruptStorage = object : WidgetSnapshotStorage {
            override fun readRaw(): String = "{not valid json ::: [broken"
            override fun writeRawAtomic(content: String) = Unit
        }
        val store = WidgetSnapshotStore(corruptStorage)
        val snapshot = store.read()

        assertEquals(KurozoraWidgetSnapshot(), snapshot)
        assertEquals(KurozoraWidgetSnapshot.DEFAULT_BG_PRIMARY_ARGB, snapshot.bgPrimaryArgb)
        assertTrue(snapshot.todaySchedule.isEmpty())
        assertTrue(snapshot.upNextReminders.isEmpty())
    }

    @Test
    fun buildWidgetShowItems_sortsUpcomingFirstDedupesAndRespectsLimit() {
        val nowSec = 1_760_000_000L
        val nowMs = nowSec * 1_000L

        val shows = listOf(
            fakeShow("null_b", "Zeta Show", nextBroadcastEpochSec = null, airDay = "Sunday"),
            fakeShow("past_1", "Past Airing", nextBroadcastEpochSec = nowSec - 1_800L),
            fakeShow("up_2", "Later Today", nextBroadcastEpochSec = nowSec + 7_200L),
            fakeShow("up_1", "Soonest Show", nextBroadcastEpochSec = nowSec + 1_200L, studio = "MAPPA"),
            fakeShow("up_1", "Soonest Duplicate", nextBroadcastEpochSec = nowSec + 1_200L),
            fakeShow("up_3", "Tomorrow Show", nextBroadcastEpochSec = nowSec + 90_000L),
        )

        val items: List<WidgetShowItem> = buildWidgetShowItems(
            shows = shows,
            limit = 4,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
            locale = Locale.US,
        )

        assertEquals(4, items.size)
        // Upcoming sorted ascending first, then past, then null (limited to 4 -> up_1, up_2, up_3, past_1)
        assertEquals(listOf("up_1", "up_2", "up_3", "past_1"), items.map { it.showId })
        assertEquals("Soonest Show", items[0].title)
        assertTrue(items[0].subtitle.contains("MAPPA"))
        assertTrue(items[0].airTimeLabel.isNotBlank())
        assertEquals(nowSec + 1_200L, items[0].nextBroadcastEpochSeconds)
    }
}
