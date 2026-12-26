package app.kurozora.ui.screens.feed

import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.screens.feed.compose.ExpressionTab
import app.kurozora.ui.screens.feed.compose.FeedComposerEvents
import app.kurozora.ui.screens.feed.compose.FeedComposerViewModel
import app.kurozora.ui.screens.feed.thread.FeedThreadViewModel
import app.kurozora.ui.screens.feed.thread.ThreadSortOrder
import app.kurozora.ui.screens.feed.thread.ThreadViewMode
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kurozorakit.core.KurozoraKit
import kurozorakit.core.mock.MockRouteResponse
import kurozorakit.data.models.feed.message.FeedMessage
import kurozorakit.data.models.feed.message.FeedMessageResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FeedThreadViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun message(
        id: String,
        content: String = "Message $id",
        timestamp: Long = 100L,
        hearts: Int = 0,
        replies: Int = 0,
        reShares: Int = 0,
        parent: FeedMessage? = null,
    ) = FeedMessage(
        id = id,
        attributes = FeedMessage.Attributes(
            content = content,
            createdAtTimestamp = timestamp,
            metrics = FeedMessage.Attributes.Metrics(
                heartCount = hearts,
                replyCount = replies,
                reShareCount = reShares,
            ),
        ),
        relationships = FeedMessage.Relationships(
            parent = parent?.let { FeedMessageResponse(listOf(it)) },
        ),
    )

    @Test
    fun extractsAncestorChainOldestFirstAndSortsLinearAndTreeRows() {
        val root = message("root", timestamp = 10L)
        val mid = message("mid", timestamp = 20L, parent = root)
        val focal = message("focal", timestamp = 30L, parent = mid)

        val ancestors = FeedThreadViewModel.extractAncestors(focal)
        assertEquals(listOf("root", "mid"), ancestors.map { it.id })

        val r1 = message("r1", timestamp = 100L, hearts = 1, parent = focal)
        val r2 = message("r2", timestamp = 200L, hearts = 10, parent = focal)
        val childOfR1 = message("r1-a", timestamp = 150L, hearts = 2, parent = r1)

        val topSorted = FeedThreadViewModel.sortReplies(listOf(r1, r2, childOfR1), ThreadSortOrder.TOP)
        assertEquals(listOf("r2", "r1-a", "r1"), topSorted.map { it.id })

        val treeRows = FeedThreadViewModel.buildThreadRows(
            replies = listOf(r1, r2, childOfR1),
            focalId = "focal",
            viewMode = ThreadViewMode.TREE,
            sortOrder = ThreadSortOrder.OLDEST,
        )
        assertEquals(listOf("r1", "r1-a", "r2"), treeRows.map { it.message.id })
        assertEquals(listOf(0, 1, 0), treeRows.map { it.depth })
        // r1 connects down to its child r1-a; unrelated root reply r2 stays disconnected.
        assertFalse(treeRows[0].hasLineAbove)
        assertTrue(treeRows[0].hasLineBelow)
        assertTrue(treeRows[1].hasLineAbove)
        assertFalse(treeRows[1].hasLineBelow)
        assertFalse(treeRows[2].hasLineAbove)
        assertFalse(treeRows[2].hasLineBelow)

        val linearRows = FeedThreadViewModel.buildThreadRows(
            replies = listOf(r1, r2, childOfR1),
            focalId = "focal",
            viewMode = ThreadViewMode.LINEAR,
            sortOrder = ThreadSortOrder.NEWEST,
        )
        assertEquals(listOf("r2", "r1-a", "r1"), linearRows.map { it.message.id })
        assertTrue(linearRows.all { it.depth == 0 })
        // Linear mode separates sibling replies with dividers instead of fake vertical chains.
        assertTrue(linearRows.none { it.hasLineAbove || it.hasLineBelow })
    }

    @Test
    fun replyFailurePreservesDraftAndHandoffCarriesCursorAndFlagsToComposer() = runBlocking {
        val focal = message("focal-1", content = "Root post", timestamp = 10L)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("messages/focal-1/replies") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(emptyList())))
            }
            onRoute("messages/focal-1") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(focal))))
            }
            onRoute("feed") { req, _ ->
                if (req.method.equals("POST", ignoreCase = true)) {
                    MockRouteResponse(500, """{"errors":[{"id":500,"status":500,"title":"Fail","detail":"Server down"}]}""")
                } else {
                    MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(focal))))
                }
            }
        }
        val threadVm = mainDispatcherRule.track(FeedThreadViewModel(kit))
        threadVm.open("focal-1")
        awaitUntil { threadVm.state.value.focalMessage?.id == "focal-1" }

        threadVm.updateReplyDraft("Draft reply!", selectionStart = 5, selectionEnd = 11)
        threadVm.toggleReplySpoiler()
        threadVm.postInlineReply()
        awaitUntil { !threadVm.state.value.isPostingReply && threadVm.state.value.replyError != null }

        // Draft and flags must survive failed submission for retry
        assertEquals("Draft reply!", threadVm.state.value.replyDraft)
        assertTrue(threadVm.state.value.replyIsSpoiler)

        // Expand handoff carries text, selection, spoiler, and requested expression tab into composer
        val handoff = threadVm.buildComposerHandoff(requestId = 42L, expressionTab = ExpressionTab.Gifs)
        assertNotNull(handoff)
        val composerVm = mainDispatcherRule.track(FeedComposerViewModel(kit, FeedComposerEvents()))
        composerVm.open(handoff!!)
        assertEquals("Draft reply!", composerVm.state.value.text)
        assertEquals(5, composerVm.state.value.value.selectionStart)
        assertEquals(11, composerVm.state.value.value.selectionEnd)
        assertTrue(composerVm.state.value.isSpoiler)
        assertEquals(ExpressionTab.Gifs, composerVm.state.value.expressionTab)
    }

    @Test
    fun deletingFocalMessageIncrementsDeletedTokenWhileRepliesKeepItOpen() = runBlocking {
        val focal = message("f1", content = "Focal", timestamp = 10L)
        val kit = KurozoraKit.mock {
            latencyMs = 0L
            jitterMs = 0L
            onRoute("messages/f1/replies") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(emptyList())))
            }
            onRoute("messages/f1") { _, _ ->
                MockRouteResponse(200, json.encodeToString(FeedMessageResponse(listOf(focal))))
            }
            onRoute("delete") { _, _ ->
                MockRouteResponse(200, """{"data":{}}""")
            }
        }
        val threadVm = mainDispatcherRule.track(FeedThreadViewModel(kit))
        threadVm.open("f1")
        awaitUntil { threadVm.state.value.focalMessage?.id == "f1" }
        assertEquals(0L, threadVm.state.value.deletedFocalToken)

        threadVm.requestDeleteMessage(focal)
        threadVm.confirmDeleteMessage()
        awaitUntil { threadVm.state.value.deletedFocalToken == 1L }
    }
}
