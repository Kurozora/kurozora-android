package app.kurozora

import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.settings.AccountManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.deviceSummaryText
import app.kurozora.core.util.isReadUi
import app.kurozora.core.util.locationSummaryText
import app.kurozora.core.util.platformName
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.components.PrimaryNavItems
import app.kurozora.ui.components.TabletTopbarNavItems
import app.kurozora.ui.screens.feed.ComposerMode
import app.kurozora.ui.screens.feed.FeedTab
import app.kurozora.ui.screens.feed.FeedViewModel
import app.kurozora.ui.screens.leaderboard.LeaderboardViewModel
import app.kurozora.ui.screens.notification.NotificationViewModel
import app.kurozora.ui.screens.profile.settings.ActiveSessionsViewModel
import app.kurozora.ui.screens.recap.RecapItemState
import app.kurozora.ui.screens.recap.RecapItemViewModel
import app.kurozora.ui.state.KurozoraAppState
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate as KxLocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.api.Platform
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageResponse
import kurozorakit.data.models.recap.Recap
import kurozorakit.data.models.recap.RecapResponse
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.UserIdentity
import kurozorakit.data.models.user.UserIdentityResponse
import kurozorakit.data.models.user.UserResponse
import kurozorakit.data.models.user.notification.UserNotification
import kurozorakit.data.models.user.notification.UserNotificationResponse
import kurozorakit.data.models.user.session.Session
import kurozorakit.data.models.user.session.SessionIdentity
import kurozorakit.data.models.user.session.SessionIdentityResponse
import kurozorakit.data.models.user.session.SessionResponse
import kurozorakit.data.models.user.session.location.Location
import kurozorakit.data.models.user.session.location.LocationResponse
import kurozorakit.data.models.user.session.platform.Platform as SdkPlatform
import kurozorakit.data.models.user.session.platform.PlatformResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class Phase7SocialFeedNotificationsTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun testFeedMessage(
        id: String,
        content: String,
        userId: String = "1001",
        username: String = "kurozora_mock",
        heartCount: Int = 2,
        replyCount: Int = 0,
        isHearted: Boolean = false,
        isNSFW: Boolean = false,
        isSpoiler: Boolean = false,
    ): FeedMessage = FeedMessage(
        id = id,
        type = "feed-messages",
        href = "/v1/feed/messages/$id",
        attributes = FeedMessage.Attributes(
            content = content,
            contentHTML = "<p>$content</p>",
            contentMarkdown = content,
            metrics = FeedMessage.Attributes.Metrics(heartCount = heartCount, replyCount = replyCount, reShareCount = 0),
            isHearted = isHearted,
            isNSFW = isNSFW,
            isSpoiler = isSpoiler,
            createdAtTimestamp = 1_730_000_000L,
        ),
        relationships = FeedMessage.Relationships(
            users = UserResponse(
                data = listOf(
                    User(
                        id = userId,
                        attributes = User.Attributes(slug = username, username = username),
                    )
                ),
                next = null,
            )
        ),
    )

    private fun testUser(
        id: String,
        username: String,
        reputation: Int,
        followers: Int = 10,
        ratings: Int = 5,
    ): User = User(
        id = id,
        attributes = User.Attributes(
            slug = username.lowercase(),
            username = username,
            reputationCount = reputation,
            followerCount = followers,
            ratingsCount = ratings,
            achievementsCount = 4,
        ),
    )

    private fun testSession(
        id: String,
        vendor: String,
        model: String,
        os: String,
        osVersion: String,
        city: String,
        country: String,
        ip: String,
    ): Session = Session(
        id = id,
        type = "sessions",
        href = "/v1/me/sessions/$id",
        attributes = Session.Attributes(
            ipAddress = ip,
            lastValidatedAt = KxLocalDate(2026, 4, 10),
            appSource = "Kurozora Android",
        ),
        relationships = Session.Relationships(
            platform = PlatformResponse(
                listOf(
                    SdkPlatform(
                        attributes = SdkPlatform.Attributes(
                            systemName = os,
                            systemVersion = osVersion,
                            deviceVendor = vendor,
                            deviceModel = model,
                        )
                    )
                )
            ),
            location = LocationResponse(
                listOf(
                    Location(
                        attributes = Location.Attributes(
                            city = city,
                            country = country,
                        )
                    )
                )
            ),
        ),
    )

    @Test
    fun shellNavigationIncludesFeedAndKeepsLeaderboardNavigableWithoutMenuEntry() {
        assertTrue(PrimaryNavItems.any { it.label == "Feed" && it.route == "/feed" })
        assertFalse(PrimaryNavItems.any { it.label == "Leaderboard" || it.route == "/leaderboard" })
        assertTrue(TabletTopbarNavItems.any { it.label == "Feed" && it.route == "/feed" })
        assertFalse(TabletTopbarNavItems.any { it.label == "Leaderboard" || it.route == "/leaderboard" })

        val appState = KurozoraAppState(initialAuthenticated = false)
        appState.isMobileNavDrawerOpen = true
        appState.navigate("/feed")
        assertEquals("/feed", appState.currentRoute)
        assertFalse(appState.isMobileNavDrawerOpen)

        appState.isMobileNavDrawerOpen = true
        appState.navigate("/leaderboard")
        assertEquals("/leaderboard", appState.currentRoute)
        assertFalse(appState.isMobileNavDrawerOpen)

        appState.navigate("/leaderboards")
        assertEquals("/leaderboards", appState.currentRoute)
    }

    @Test
    fun feedViewModelExploreAndHomeTabsWithPaginationAndGuestGuard() = runBlocking {
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("feed/explore") { req, _ ->
                val cursor = req.queryParameters["cursor"]
                val resp = if (cursor == "page2") {
                    FeedMessageResponse(listOf(testFeedMessage("exp-2", "Explore page 2")), next = null)
                } else {
                    FeedMessageResponse(listOf(testFeedMessage("exp-1", "Explore page 1")), next = "/v1/feed/explore?cursor=page2")
                }
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("feed/home") { req, _ ->
                val cursor = req.queryParameters["cursor"]
                val resp = if (cursor == "home2") {
                    FeedMessageResponse(listOf(testFeedMessage("home-2", "Home page 2")), next = null)
                } else {
                    FeedMessageResponse(listOf(testFeedMessage("home-1", "Home page 1")), next = "/v1/feed/home?cursor=home2")
                }
                MockRouteResponse(200, json.encodeToString(resp))
            }
        }

        val vm = mainDispatcherRule.track(FeedViewModel(kit))
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.size == 1 && !vm.state.value.explorePaged.isLoading }
        assertEquals("exp-1", vm.state.value.explorePaged.items.first().id)
        assertTrue(vm.state.value.explorePaged.hasMore)

        vm.loadMore()
        awaitUntil { vm.state.value.explorePaged.items.size == 2 && !vm.state.value.explorePaged.isLoadingMore }
        assertEquals(listOf("exp-1", "exp-2"), vm.state.value.explorePaged.items.map { it.id })
        assertFalse(vm.state.value.explorePaged.hasMore)

        // Switch to Home tab (mock kit has session)
        vm.selectTab(FeedTab.HOME)
        awaitUntil { vm.state.value.homePaged.items.size == 1 && !vm.state.value.homePaged.isLoading }
        assertEquals("home-1", vm.state.value.homePaged.items.first().id)

        vm.loadMore()
        awaitUntil { vm.state.value.homePaged.items.size == 2 && !vm.state.value.homePaged.isLoadingMore }
        assertEquals(listOf("home-1", "home-2"), vm.state.value.homePaged.items.map { it.id })

        // Guest guard on live (non-mock) kit: switching to Home must NOT fire any network call
        val networkAttempts = AtomicInteger(0)
        val liveGuestKit = KurozoraKit.Builder()
            .apiEndpoint("http://127.0.0.1:1")
            .apiKey("test-key")
            .platform(object : Platform {
                override val platform = "Android"
                override val platformVersion = "14"
                override val deviceVendor = "Test"
                override val deviceModel = "UnitTest"
            })
            .isOnline {
                networkAttempts.incrementAndGet()
                false
            }
            .consoleLogging(false)
            .maxRetries(0)
            .build()
        val emptyAccountManager = AccountManager(SettingsManager(InMemoryKeyValueStore()))
        val guestVm = mainDispatcherRule.track(FeedViewModel(liveGuestKit, emptyAccountManager))
        guestVm.selectTab(FeedTab.HOME)
        delay(80L)
        assertTrue(guestVm.state.value.isHomeRequiresAuth)
        assertNull(guestVm.state.value.homePaged.error)
        assertEquals(0, networkAttempts.get())
    }

    @Test
    fun feedViewModelCrudPostHeartRollbackEditPinReplyAndDelete() = runBlocking {
        val failNextHeart = AtomicBoolean(false)
        val repliesPageCalls = AtomicInteger(0)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("heart") { _, _ ->
                if (failNextHeart.get()) {
                    MockRouteResponse(500, """{"errors":[{"id":500,"status":500,"title":"Server Error","detail":"Heart failed"}]}""")
                } else {
                    MockRouteResponse(200, """{"data":{"isHearted":true}}""")
                }
            }
            onRoute("replies") { req, _ ->
                repliesPageCalls.incrementAndGet()
                val cursor = req.queryParameters["cursor"]
                val resp = if (cursor == "r2") {
                    FeedMessageResponse(listOf(testFeedMessage("reply-2", "Second reply page")), next = null)
                } else {
                    FeedMessageResponse(listOf(testFeedMessage("reply-1", "First reply page")), next = "/v1/feed/messages/2001/replies?cursor=r2")
                }
                MockRouteResponse(200, json.encodeToString(resp))
            }
        }

        val vm = mainDispatcherRule.track(FeedViewModel(kit))
        vm.loadExploreFeed()
        awaitUntil { vm.state.value.explorePaged.items.any { it.id == "2001" } }

        // 1. Post new message with NSFW & Spoiler toggles
        vm.updateComposerContent("Hello Phase 7 Feed!")
        vm.toggleComposerNSFW()
        vm.toggleComposerSpoiler()
        vm.postMessage()
        awaitUntil { vm.state.value.explorePaged.items.any { it.attributes.content == "Hello Phase 7 Feed!" } }
        val created = vm.state.value.explorePaged.items.first { it.attributes.content == "Hello Phase 7 Feed!" }
        assertTrue(created.attributes.isNSFW)
        assertTrue(created.attributes.isSpoiler)

        // 2. Heart success
        vm.toggleHeart(created.id)
        awaitUntil {
            vm.state.value.explorePaged.items.first { it.id == created.id }.attributes.isHearted == true &&
                created.id !in vm.state.value.pendingHeartIds
        }
        val heartedCount = vm.state.value.explorePaged.items.first { it.id == created.id }.attributes.metrics.heartCount
        assertEquals(1, heartedCount)

        // 3. Heart rollback on server error
        failNextHeart.set(true)
        vm.toggleHeart(created.id)
        awaitUntil { vm.state.value.actionError != null }
        val rolledBack = vm.state.value.explorePaged.items.first { it.id == created.id }
        assertEquals(true, rolledBack.attributes.isHearted)
        assertEquals(1, rolledBack.attributes.metrics.heartCount)
        failNextHeart.set(false)

        // 4. Edit own message
        vm.openComposer(ComposerMode.EDIT, rolledBack)
        vm.updateComposerContent("Updated Phase 7 Post")
        vm.toggleComposerNSFW() // turn off NSFW
        vm.postMessage()
        awaitUntil { vm.state.value.explorePaged.items.first { it.id == created.id }.attributes.content == "Updated Phase 7 Post" }
        val edited = vm.state.value.explorePaged.items.first { it.id == created.id }
        assertFalse(edited.attributes.isNSFW)
        assertTrue(edited.attributes.isSpoiler)

        // 5. Pin message
        vm.togglePin(created.id)
        awaitUntil { vm.state.value.explorePaged.items.first { it.id == created.id }.attributes.isPinned }

        // 6. Replies modal pagination + inline reply
        vm.openRepliesSheet(edited)
        awaitUntil { vm.state.value.repliesPaged.items.size == 1 }
        assertEquals("reply-1", vm.state.value.repliesPaged.items.first().id)

        vm.loadMoreReplies()
        awaitUntil { vm.state.value.repliesPaged.items.size == 2 }
        assertEquals(listOf("reply-1", "reply-2"), vm.state.value.repliesPaged.items.map { it.id })

        vm.updateReplyDraft("Inline reply test")
        vm.postInlineReply()
        awaitUntil { vm.state.value.repliesPaged.items.any { it.attributes.content == "Inline reply test" } }
        assertEquals(1, vm.state.value.explorePaged.items.first { it.id == created.id }.attributes.metrics.replyCount)
        vm.closeRepliesSheet()

        // 7. Report message
        val reportErr = vm.submitReport("2001", "Spam or advertising", "Test details")
        assertNull(reportErr)

        // 8. Delete own message
        vm.requestDeleteMessage(edited)
        vm.confirmDeleteMessage()
        awaitUntil { vm.state.value.explorePaged.items.none { it.id == created.id } }
        assertFalse(vm.state.value.explorePaged.items.any { it.id == created.id })
    }

    @Test
    fun notificationViewModelPaginationReadToggleMarkAllDeleteAndUnreadSync() = runBlocking {
        val failReadUpdate = AtomicBoolean(false)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me/notifications") { req, _ ->
                if (req.path == "me/notifications" && req.method == "GET") {
                    val cursor = req.queryParameters["cursor"]
                    val resp = if (cursor == "n2") {
                        UserNotificationResponse(
                            data = listOf(
                                UserNotification(
                                    id = "n-2",
                                    attributes = UserNotification.Attributes(
                                        type = UserNotificationType.NewFollower,
                                        isRead = false,
                                        description = "Luffy followed you",
                                    )
                                )
                            ),
                            next = null,
                        )
                    } else {
                        UserNotificationResponse(
                            data = listOf(
                                UserNotification(
                                    id = "n-1",
                                    attributes = UserNotification.Attributes(
                                        type = UserNotificationType.NewSession,
                                        isRead = false,
                                        description = "New sign-in detected",
                                    )
                                )
                            ),
                            next = "/v1/me/notifications?cursor=n2",
                        )
                    }
                    MockRouteResponse(200, json.encodeToString(resp))
                } else if (req.path == "me/notifications/update" && failReadUpdate.get()) {
                    MockRouteResponse(500, """{"errors":[{"id":500,"status":500,"title":"Err","detail":"Update failed"}]}""")
                } else {
                    MockRouteResponse(200, """{"data":{"isRead":true}}""")
                }
            }
        }

        val vm = mainDispatcherRule.track(NotificationViewModel(kit))
        vm.fetchNotifications()
        awaitUntil { vm.state.value.notifications.size == 1 && !vm.state.value.isLoading }
        assertEquals(1, vm.state.value.unreadCount)

        // Paginate page 2
        vm.loadMore()
        awaitUntil { vm.state.value.notifications.size == 2 && !vm.state.value.paged.isLoadingMore }
        assertEquals(2, vm.state.value.unreadCount)

        // Single toggle read -> succeeds
        vm.toggleNotificationRead("n-1")
        awaitUntil { vm.state.value.notifications.first { it.id == "n-1" }.isReadUi }
        assertEquals(1, vm.state.value.unreadCount)

        // Single toggle unread -> server fails -> rolls back to read
        failReadUpdate.set(true)
        vm.toggleNotificationRead("n-1")
        awaitUntil { vm.state.value.actionError != null }
        assertTrue(vm.state.value.notifications.first { it.id == "n-1" }.isReadUi)
        failReadUpdate.set(false)

        // Mark all read -> unreadCount becomes 0
        vm.markAllRead()
        awaitUntil { vm.state.value.unreadCount == 0 }
        assertEquals(0, vm.state.value.unreadCount)

        // Single delete
        vm.deleteNotification("n-1")
        awaitUntil { vm.state.value.notifications.size == 1 }
        assertEquals("n-2", vm.state.value.notifications.single().id)

        // Clear all
        vm.requestClearAll()
        assertTrue(vm.state.value.isClearAllConfirmOpen)
        vm.confirmClearAll()
        awaitUntil { vm.state.value.notifications.isEmpty() }
        vm.viewModelScope.coroutineContext[Job]?.children?.toList()?.forEach { it.join() }
        Unit
    }

    @Test
    fun activeSessionsViewModelRealSessionParsingPaginationAndRevocation() = runBlocking {
        val sess1 = testSession("s-1", "Google", "Pixel 9", "Android", "15", "Tokyo", "Japan", "203.0.113.10")
        val sess2 = testSession("s-2", "Apple", "iPhone 16", "iOS", "18", "Osaka", "Japan", "203.0.113.20")
        val sess3 = testSession("s-3", "Samsung", "Galaxy S24", "Android", "14", "Seoul", "South Korea", "203.0.113.30")
        val allSessions = mapOf("s-1" to sess1, "s-2" to sess2, "s-3" to sess3)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me/access-tokens") { _, _ ->
                MockRouteResponse(200, """{"data":[],"next":null}""")
            }
            onRoute("me/sessions") { req, _ ->
                when {
                    req.path == "me/sessions" && req.method == "GET" -> {
                        val cursor = req.queryParameters["cursor"]
                        val resp = if (cursor == "p2") {
                            SessionIdentityResponse(listOf(SessionIdentity("s-3", "sessions", "/v1/me/sessions/s-3")), next = null)
                        } else {
                            SessionIdentityResponse(
                                listOf(
                                    SessionIdentity("s-1", "sessions", "/v1/me/sessions/s-1"),
                                    SessionIdentity("s-2", "sessions", "/v1/me/sessions/s-2"),
                                ),
                                next = "/v1/me/sessions?cursor=p2",
                            )
                        }
                        MockRouteResponse(200, json.encodeToString(resp))
                    }
                    req.path.endsWith("/delete") || req.path == "me/sessions/delete" -> MockRouteResponse(200, "{}")
                    else -> {
                        val id = req.path.substringAfterLast("/")
                        val s = allSessions[id]
                        MockRouteResponse(200, json.encodeToString(SessionResponse(listOfNotNull(s), next = null)))
                    }
                }
            }
        }

        val vm = mainDispatcherRule.track(ActiveSessionsViewModel(kit))
        vm.fetchSessions()
        awaitUntil { vm.state.value.sessions.size == 2 && !vm.state.value.isLoading }

        // Verify real device/OS/location parsing (NO fake GNU/Linux or 192.0.2.1!)
        val first = vm.state.value.sessions.first()
        assertTrue(first.deviceSummaryText.contains("Google Pixel 9"))
        assertTrue(first.platformName.contains("Android 15"))
        assertTrue(first.locationSummaryText.contains("Tokyo"))
        assertFalse(first.deviceSummaryText.contains("GNU/Linux"))
        assertFalse(first.attributes.ipAddress.contains("192.0.2.1"))

        // Paginate Page 2
        vm.loadMore()
        awaitUntil { vm.state.value.sessions.size == 3 && !vm.state.value.paged.isLoadingMore }
        assertEquals(listOf("s-1", "s-2", "s-3"), vm.state.value.sessions.map { it.id })

        // Single delete non-current session
        vm.requestDeleteSession(sess2)
        vm.confirmDeleteSession()
        awaitUntil { vm.state.value.sessions.size == 2 && !vm.state.value.isMutating }
        assertEquals(listOf("s-1", "s-3"), vm.state.value.sessions.map { it.id })

        // Sign out all other sessions
        vm.requestSignOutAllOthers()
        assertTrue(vm.state.value.isSignOutAllConfirmOpen)
        vm.signOutAllOthers()
        awaitUntil { vm.state.value.sessions.size == 1 && !vm.state.value.isMutating }
        assertEquals(listOf("s-1"), vm.state.value.sessions.map { it.id })
    }

    @Test
    fun recapItemViewModelUsesRealSystemDateAndApiRecapsWithHonestEmptyState() = runBlocking {
        val defaultState = RecapItemState()
        assertEquals(LocalDate.now().year.toString(), defaultState.currentYear)
        assertTrue(defaultState.recaps.isEmpty())

        // Case 1: Empty API recaps -> honest empty state (zero fake 2025 One Piece fallback!)
        val emptyKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("me/recap") { _, _ ->
                MockRouteResponse(200, json.encodeToString(RecapResponse(emptyList(), next = null)))
            }
        }
        val emptyVm = mainDispatcherRule.track(RecapItemViewModel(emptyKit))
        emptyVm.fetchRecaps()
        awaitUntil { !emptyVm.state.value.isLoading }
        assertTrue(emptyVm.state.value.recaps.isEmpty())
        assertNull(emptyVm.state.value.selectedRecap)
        assertTrue(emptyVm.state.value.recapItems.isEmpty())
        emptyVm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()

        // Case 2: Populated API recaps -> loads details + stats + hydrates entities
        val populatedKit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
        }
        val vm = mainDispatcherRule.track(RecapItemViewModel(populatedKit, null, ItemBatchFetcher(populatedKit)))
        vm.fetchRecaps()
        // Details load in a job started after the recap list arrives, so wait for their result,
        // not just for both loading flags to be false (they briefly are in between).
        awaitUntil(description = "recap details to load") {
            val s = vm.state.value
            s.recaps.isNotEmpty() && !s.isLoading && !s.isLoadingDetails &&
                (s.recapItems.isNotEmpty() || s.recapStats.isNotEmpty())
        }
        assertNotNull(vm.state.value.selectedRecap)
        vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
        Unit
    }

    @Test
    fun leaderboardViewModelRealLiveUsersPaginationSortingAndUserIdRouting() = runBlocking {
        val u1 = testUser("u-101", "Alpha", reputation = 950, followers = 50, ratings = 20)
        val u2 = testUser("u-102", "Beta", reputation = 420, followers = 300, ratings = 10)
        val u3 = testUser("u-103", "Gamma", reputation = 1200, followers = 20, ratings = 90)
        val u4 = testUser("u-104", "Delta", reputation = 800, followers = 150, ratings = 40)
        val userMap = mapOf("u-101" to u1, "u-102" to u2, "u-103" to u3, "u-104" to u4)

        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("leaderboards/reputation") { req, _ ->
                val cursor = req.queryParameters["cursor"]
                val resp = if (cursor == "lb2") {
                    UserIdentityResponse(
                        listOf(
                            UserIdentity("u-104", "users", "/v1/users/u-104"),
                            UserIdentity("u-102", "users", "/v1/users/u-102"),
                        ),
                        next = null,
                    )
                } else {
                    UserIdentityResponse(
                        listOf(
                            UserIdentity("u-103", "users", "/v1/users/u-103"),
                            UserIdentity("u-101", "users", "/v1/users/u-101"),
                        ),
                        next = "/v1/leaderboards/reputation?cursor=lb2",
                    )
                }
                MockRouteResponse(200, json.encodeToString(resp))
            }
            onRoute("users") { req, _ ->
                val requestedIds = req.queryParameters["ids"]?.split(",").orEmpty()
                val found = requestedIds.mapNotNull { userMap[it] }
                MockRouteResponse(200, json.encodeToString(UserResponse(found, next = null)))
            }
        }

        val vm = mainDispatcherRule.track(LeaderboardViewModel(kit, ItemBatchFetcher(kit)))
        vm.fetchLeaderboard()
        awaitUntil { vm.state.value.entries.size == 2 && !vm.state.value.isLoading }
        assertEquals(listOf("u-103", "u-101"), vm.state.value.entries.map { it.id })
        assertTrue(vm.state.value.paged.hasMore)

        // Load Page 2 -> appends in exact server-ranked order without wiping Page 1
        vm.loadMore()
        awaitUntil { vm.state.value.entries.size == 4 && !vm.state.value.paged.isLoadingMore }
        assertEquals(listOf("u-103", "u-101", "u-104", "u-102"), vm.state.value.entries.map { it.id })
        assertFalse(vm.state.value.paged.hasMore)

        // Verify profile route uses numeric/entity user.id, never slug
        val appState = KurozoraAppState()
        val topUser = vm.state.value.entries.first()
        appState.navigate("/profile/${topUser.id}")
        assertEquals("/profile/u-103", appState.currentRoute)
    }
}
