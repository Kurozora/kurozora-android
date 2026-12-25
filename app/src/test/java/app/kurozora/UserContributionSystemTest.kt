package app.kurozora

import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.core.util.categoryLabel
import app.kurozora.core.util.targetRoute
import app.kurozora.test.MainDispatcherRule
import app.kurozora.test.awaitUntil
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.UserBadgeType
import app.kurozora.ui.components.resolveUserBadges
import app.kurozora.ui.screens.contribution.CommunityReviewViewModel
import app.kurozora.ui.screens.contribution.MyContributionsViewModel
import app.kurozora.ui.screens.contribution.components.DiffTokenKind
import app.kurozora.ui.screens.contribution.components.computeWordDiff
import app.kurozora.ui.screens.contribution.editor.CatalogEditorTarget
import app.kurozora.ui.screens.contribution.editor.CatalogEditorTranslationKey
import app.kurozora.ui.screens.contribution.editor.CatalogEditorViewModel
import app.kurozora.ui.screens.contribution.editor.CatalogImageProcessor
import app.kurozora.ui.screens.contribution.editor.ImageMetadataDraft
import app.kurozora.ui.screens.contribution.staff.DeletedEntriesViewModel
import app.kurozora.ui.screens.contribution.staff.EntryHistoryViewModel
import app.kurozora.ui.screens.contribution.staff.EntryLocksViewModel
import app.kurozora.ui.screens.contribution.staff.EntryRemovalViewModel
import app.kurozora.ui.screens.contribution.staff.EpisodeToolsViewModel
import app.kurozora.ui.screens.contribution.staff.ImporterSuggestionsViewModel
import app.kurozora.ui.screens.contribution.staff.RefreshSourcesViewModel
import app.kurozora.ui.screens.contribution.staff.RenumberEpisodesViewModel
import app.kurozora.ui.screens.contribution.staff.StaffReviewViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kurozorakit.api.IdentityCredential
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.EditableFieldKind
import kurozorakit.data.enums.UserNotificationType
import kurozorakit.data.enums.UserRole
import kurozorakit.data.models.contribution.ContributionValue
import kurozorakit.data.models.contribution.EditableField
import kurozorakit.data.models.contribution.EditableMatch
import kurozorakit.data.models.user.User
import kurozorakit.data.models.user.notification.UserNotification
import kurozorakit.shared.KurozoraError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class UserContributionSystemTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun mockKit(): KurozoraKit = KurozoraKit.mock {
        latencyMs = 0L
        jitterMs = 0L
        requireAuthForMeEndpoints = false
    }

    private fun userWith(attrs: User.Attributes): User = User(
        id = "1001",
        attributes = attrs,
    )

    @Test
    fun `permission matrix gates contributor, reviewer, editor, admin, and superAdmin accurately`() {
        // Guest
        val guest = KurozoraAppState(initialAuthenticated = false)
        assertFalse(guest.canContribute)
        assertFalse(guest.canReviewContributions)
        assertFalse(guest.canEditCatalog)
        assertFalse(guest.canAdminister)
        assertFalse(guest.canEditEntryKind(ContributionEntryKind.SHOW))

        // Basic contributor (only Your Contributions)
        val contributor = KurozoraAppState(initialAuthenticated = true).apply {
            currentUser = userWith(User.Attributes(canContribute = true))
        }
        assertTrue(contributor.canContribute)
        assertFalse(contributor.canReviewContributions)
        assertFalse(contributor.hasContributionHubExtraItems)
        assertEquals("/profile/contributions", contributor.contributionsLandingRoute)
        assertTrue(contributor.canEditEntryKind(ContributionEntryKind.SHOW))
        assertFalse(contributor.canEditEntryKind(ContributionEntryKind.GENRE))
        assertFalse(contributor.canEditEntryKind(ContributionEntryKind.PROVIDER))

        // Community reviewer (non-staff)
        val reviewer = KurozoraAppState(initialAuthenticated = true).apply {
            currentUser = userWith(User.Attributes(canContribute = true, canReviewContributions = true))
        }
        assertTrue(reviewer.canReviewContributions)
        assertTrue(reviewer.hasContributionHubExtraItems)
        assertEquals("/contributions", reviewer.contributionsLandingRoute)

        // Editor / Staff (Community Review hidden; Staff tools & editor-only kinds unlocked)
        val editor = KurozoraAppState(initialAuthenticated = true).apply {
            currentUser = userWith(
                User.Attributes(
                    canContribute = true,
                    canReviewContributions = true,
                    canEditCatalog = true,
                ),
            )
        }
        assertFalse(editor.canReviewContributions)
        assertTrue(editor.canEditCatalog)
        assertTrue(editor.canEditEntryKind(ContributionEntryKind.GENRE))
        assertFalse(editor.canEditEntryKind(ContributionEntryKind.PROVIDER))
        assertEquals("/contributions", editor.contributionsLandingRoute)

        // SuperAdmin unlocks owner-only kinds
        val owner = KurozoraAppState(initialAuthenticated = true).apply {
            currentUser = userWith(
                User.Attributes(
                    canContribute = true,
                    canEditCatalog = true,
                    canAdminister = true,
                    role = UserRole.superAdmin,
                ),
            )
        }
        assertTrue(owner.isSuperAdmin)
        assertTrue(owner.canEditEntryKind(ContributionEntryKind.PROVIDER))
    }

    @Test
    fun `contributor badge, notification routing, deep-link security, and detailed errors work`() {
        val badges = resolveUserBadges(User.Attributes(isContributor = true, isVerified = true))
        assertTrue(badges.any { it.type == UserBadgeType.CONTRIBUTOR })

        val notif = UserNotification(
            id = "n-1",
            attributes = UserNotification.Attributes(type = UserNotificationType.ContributionReviewed),
        )
        assertEquals("CONTRIBUTIONS", notif.categoryLabel)
        assertEquals("/profile/contributions", notif.targetRoute)

        // Trusted notification routes allowed; privileged edit/staff routes blocked from untrusted intents
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/profile/contributions"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/contributions"))
        assertFalse(KurozoraDeepLinkParser.isTrustedInternalRoute("/anime/1/edit"))
        assertFalse(KurozoraDeepLinkParser.isTrustedInternalRoute("/staff/review"))

        // Detailed server messages preserved on 403/409/422/423/429
        assertEquals(
            "Confirm your email address to suggest changes.",
            ErrorMessageProvider.getDetailedMessage(KurozoraError.AuthenticationError("Confirm your email address to suggest changes.")),
        )
        assertEquals(
            "Someone changed this since you opened it.",
            ErrorMessageProvider.getDetailedMessage(KurozoraError.ApiError("40009", "Someone changed this since you opened it.")),
        )
    }

    @Test
    fun `MyContributionsViewModel loads progress for non-staff, hides for staff, and withdraws pending`() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(MyContributionsViewModel(kit))

        vm.load(includeProgress = true)
        awaitUntil { vm.state.value.progress != null && vm.state.value.paged.items.isNotEmpty() }
        assertNotNull(vm.state.value.progress)
        assertTrue(vm.state.value.paged.items.isNotEmpty())

        val changeId = vm.state.value.paged.items.first().attributes.changes.first().id
        vm.withdrawChange(changeId)
        awaitUntil { changeId in vm.state.value.withdrawnChangeIds }
        assertTrue(changeId in vm.state.value.withdrawnChangeIds)

        // Staff reload hides progress
        vm.load(includeProgress = false, forceRefresh = true)
        awaitUntil { !vm.state.value.isRefreshing && vm.state.value.progress == null }
        assertNull(vm.state.value.progress)
    }

    @Test
    fun `CommunityReviewViewModel requires a note to reject and removes the voted change`() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(CommunityReviewViewModel(kit))

        vm.load()
        awaitUntil { vm.state.value.paged.items.isNotEmpty() }
        val initialCount = vm.state.value.paged.items.size
        assertTrue(initialCount > 0)

        val changeId = vm.state.value.paged.items.first().attributes.changes.first().id
        vm.openRejectPrompt(changeId)
        assertEquals(changeId, vm.state.value.pendingRejectChangeId)

        // The server rejects a reject without a note (422), so none is sent.
        vm.vote(changeId, isApproved = false, note = "   ")
        assertEquals(changeId, vm.state.value.pendingRejectChangeId)
        assertFalse(changeId in vm.state.value.votingChangeIds)
        assertEquals(initialCount, vm.state.value.paged.items.size)

        vm.vote(changeId, isApproved = false, note = "The episode count is wrong.")
        awaitUntil { vm.state.value.paged.items.size == initialCount - 1 }
        assertNull(vm.state.value.pendingRejectChangeId)
        assertEquals(initialCount - 1, vm.state.value.paged.items.size)
    }

    @Test
    fun `CatalogEditorViewModel handles edits, translations, rows, images, seenValues, and 409 conflict`() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(CatalogEditorViewModel(kit))

        vm.load(CatalogEditorTarget.Entry(ContributionEntryKind.SHOW, "1"))
        awaitUntil { !vm.state.value.isLoading && vm.state.value.fields.isNotEmpty() }
        assertFalse(vm.state.value.isLoading)
        assertTrue(vm.state.value.fields.isNotEmpty())
        assertTrue(vm.state.value.sections.size >= 2)

        // Translation card add & remove language
        val transCard = vm.state.value.sections.flatMap { it.cards }.first { it.isTranslationCard }
        vm.addTranslationLocale(transCard.id, "tr")
        assertTrue("tr" in vm.state.value.addedTranslationLocales)
        vm.setFieldValue("translations.tr.title", ContributionValue.of("Frieren"))
        assertTrue(vm.state.value.hasChanges)
        vm.removeAddedTranslationLocale(transCard.id, "tr")
        assertFalse("tr" in vm.state.value.addedTranslationLocales)

        // Scalar edit + list edit + image staging + image metadata + reorder
        vm.setFieldValue("duration", ContributionValue.of(25))
        vm.addListItem("synonym_titles", "Frieren TV")
        vm.stageImages("media.poster", listOf(CatalogImageProcessor.EncodedImage(byteArrayOf(1, 2, 3), "image/jpeg")))
        awaitUntil { vm.state.value.stagedImagesByField["media.poster"].orEmpty().size == 1 }
        assertEquals(1, vm.state.value.stagedImagesByField["media.poster"].orEmpty().size)

        vm.updateImageMetadata(
            "img-poster-1",
            ImageMetadataDraft("#111111", "#FFFFFF", null, null, null, 1000, 1426),
        )
        val (valuesPayload, seenPayload) = vm.buildSubmissionPayloads()
        assertEquals(ContributionValue.of(25), valuesPayload["duration"])
        assertTrue("duration" in seenPayload)
        assertTrue("media.poster" in valuesPayload)
        assertTrue("media.poster" in seenPayload)

        // 409 Conflict triggers conflictError state and reload clears it
        kit.mockState!!.contributions.failNextSubmitWithConflict = true
        vm.submit(note = "Updated duration", sourceURL = "https://frieren-anime.jp")
        awaitUntil { !vm.state.value.isSubmitting && vm.state.value.conflictError != null }
        assertNotNull(vm.state.value.conflictError)
        assertNull(vm.state.value.submissionResult)

        // The editor re-reads the entry and keeps the draft instead of discarding it.
        awaitUntil { vm.state.value.isConflictRebased && !vm.state.value.isLoading }
        assertEquals(ContributionValue.of(25), vm.state.value.values["duration"])
        assertEquals(1, vm.state.value.stagedImagesByField["media.poster"].orEmpty().size)

        // Submit cleanly
        vm.submit(note = "Updated duration", sourceURL = "https://frieren-anime.jp")
        awaitUntil { !vm.state.value.isSubmitting && vm.state.value.submissionResult != null }
        assertNotNull(vm.state.value.submissionResult)
        assertNull(vm.state.value.conflictError)
    }

    @Test
    fun `word diff and image dimension scaling utilities are deterministic`() {
        val tokens = computeWordDiff("The old quick fox", "The new quick fox")
        assertTrue(tokens.any { it.kind == DiffTokenKind.REMOVED && it.text == "old" })
        assertTrue(tokens.any { it.kind == DiffTokenKind.ADDED && it.text == "new" })

        val (w, h) = CatalogImageProcessor.computeScaledDimensions(
            srcWidth = 4000,
            srcHeight = 2000,
            maxSize = EditableField.ImageSize(width = 2000, height = 2000),
        )
        assertEquals(2000, w)
        assertEquals(1000, h)

        assertEquals("Title", CatalogEditorTranslationKey.stripLanguageSuffix("Title (English)"))
    }

    @Test
    fun `Staff and Admin ViewModels execute review, suggestions, history, locks, refresh, episode tools, and removal`() = runBlocking {
        val kit = mockKit()

        // Staff Review
        val staffVm = mainDispatcherRule.track(StaffReviewViewModel(kit))
        staffVm.load()
        awaitUntil { staffVm.state.value.paged.items.isNotEmpty() }
        assertTrue(staffVm.state.value.paged.items.isNotEmpty())
        staffVm.approve(staffVm.state.value.paged.items.first().id)
        awaitUntil { staffVm.state.value.paged.items.isEmpty() }
        assertTrue(staffVm.state.value.paged.items.isEmpty())

        // Importer Suggestions
        val sugVm = mainDispatcherRule.track(ImporterSuggestionsViewModel(kit))
        sugVm.load()
        awaitUntil { sugVm.state.value.paged.items.isNotEmpty() }
        assertTrue(sugVm.state.value.paged.items.isNotEmpty())
        sugVm.accept(sugVm.state.value.paged.items.first().id)
        awaitUntil { sugVm.state.value.paged.items.isEmpty() }
        assertTrue(sugVm.state.value.paged.items.isEmpty())

        // Entry History & Revert
        val histVm = mainDispatcherRule.track(EntryHistoryViewModel(kit))
        histVm.load(ContributionEntryKind.SHOW, "1")
        awaitUntil { histVm.state.value.paged.items.isNotEmpty() }
        val histChangeId = histVm.state.value.paged.items.first().attributes.changes.first().id
        histVm.openRevertPrompt(histChangeId)
        histVm.confirmRevert("Reverting incorrect edit")
        awaitUntil { histChangeId in histVm.state.value.revertedChangeIds }
        assertTrue(histChangeId in histVm.state.value.revertedChangeIds)

        // Locks
        val lockVm = mainDispatcherRule.track(EntryLocksViewModel(kit))
        lockVm.load(ContributionEntryKind.SHOW, "1")
        awaitUntil { lockVm.state.value.lockableFields.isNotEmpty() }
        var lockedOk = false
        lockVm.lockField(null, blocksImporters = true, blocksContributors = true, reason = "Freeze", identity = IdentityCredential.Passkey("{}")) {
            lockedOk = true
        }
        awaitUntil { lockedOk && !lockVm.state.value.isLoading }
        assertTrue(lockedOk)

        // Refresh Sources (only missing==null pre-selected)
        val refreshVm = mainDispatcherRule.track(RefreshSourcesViewModel(kit))
        refreshVm.load(ContributionEntryKind.SHOW, "1")
        awaitUntil { refreshVm.state.value.sources.isNotEmpty() }
        assertEquals(setOf("anidb", "mal"), refreshVm.state.value.selectedKeys)
        refreshVm.submit()
        awaitUntil { refreshVm.state.value.submitted }
        assertTrue(refreshVm.state.value.submitted)

        // Episode Tools & Renumbering
        val epToolsVm = mainDispatcherRule.track(EpisodeToolsViewModel(kit))
        epToolsVm.load("1")
        awaitUntil { epToolsVm.state.value.form != null }
        assertNotNull(epToolsVm.state.value.form)
        epToolsVm.updateOption("count", "3")
        delay(500L)
        epToolsVm.apply()
        awaitUntil { epToolsVm.state.value.applied }
        assertTrue(epToolsVm.state.value.applied)

        val renumVm = mainDispatcherRule.track(RenumberEpisodesViewModel(kit))
        renumVm.load("1")
        awaitUntil { renumVm.state.value.preview.isNotEmpty() }
        assertTrue(renumVm.state.value.preview.isNotEmpty())
        renumVm.updateNote("Fix episode order")
        renumVm.submit()
        awaitUntil { renumVm.state.value.applied }
        assertTrue(renumVm.state.value.applied)

        // Merge Plan (self-merge blocked; distinct keeper allowed) + Merge submit & DeletedEntries list
        val mergeVm = mainDispatcherRule.track(EntryRemovalViewModel(kit))
        mergeVm.load(ContributionEntryKind.SHOW, "1")
        awaitUntil { !mergeVm.state.value.isLoading }
        mergeVm.selectKeeper(EditableMatch(ContributionValue.of(1), "Self"))
        awaitUntil { mergeVm.state.value.mergePlan != null }
        assertTrue(mergeVm.state.value.mergePlan!!.blockers.isNotEmpty())
        mergeVm.selectKeeper(EditableMatch(ContributionValue.of(2), "Other"))
        awaitUntil { mergeVm.state.value.mergePlan != null && mergeVm.state.value.mergePlan!!.blockers.isEmpty() }
        assertTrue(mergeVm.state.value.mergePlan!!.blockers.isEmpty())
        mergeVm.updateNote("Duplicate entry")
        mergeVm.submit(IdentityCredential.Password("pw"))
        awaitUntil { mergeVm.state.value.completed }
        assertTrue(mergeVm.state.value.completed)

        val deletedListVm = mainDispatcherRule.track(DeletedEntriesViewModel(kit))
        deletedListVm.load()
        awaitUntil { deletedListVm.state.value.paged.items.isNotEmpty() }
        assertTrue(deletedListVm.state.value.paged.items.isNotEmpty())

        // Verify one-shot completion flags clear cleanly on consume (preventing re-entry auto-pop)
        refreshVm.consumeSubmitted()
        assertFalse(refreshVm.state.value.submitted)
        epToolsVm.consumeApplied()
        assertFalse(epToolsVm.state.value.applied)
        renumVm.consumeApplied()
        assertFalse(renumVm.state.value.applied)
        mergeVm.consumeCompleted()
        assertFalse(mergeVm.state.value.completed)
    }

    @Test
    fun `CatalogEditorViewModel resets cleanly on discard and submit, reloads on new session, and handles decimal and image undo`() = runBlocking {
        val kit = mockKit()
        val vm = mainDispatcherRule.track(CatalogEditorViewModel(kit))
        val target = CatalogEditorTarget.Entry(ContributionEntryKind.SHOW, "1")

        // 1. Load session A, mutate, then Discard -> state must be completely reset
        vm.load(target, sessionId = "entry:0:1:/anime/1/edit")
        awaitUntil { !vm.state.value.isLoading && vm.state.value.fields.isNotEmpty() }
        val gen1 = vm.state.value.loadGeneration
        assertTrue(gen1 >= 1)

        vm.setFieldValue("duration", ContributionValue.of(99))
        assertTrue(vm.state.value.hasChanges)

        var doneCalled = false
        vm.discardAndCleanup { doneCalled = true }
        assertTrue(doneCalled)
        assertTrue(vm.state.value.fields.isEmpty())
        assertFalse(vm.state.value.hasChanges)

        // 2. Re-enter with session B -> reloads fresh from server without discarded value
        vm.load(target, sessionId = "entry:0:2:/anime/1/edit")
        awaitUntil { !vm.state.value.isLoading && vm.state.value.fields.isNotEmpty() }
        val gen2 = vm.state.value.loadGeneration
        assertTrue(gen2 > gen1)
        assertFalse(vm.state.value.hasChanges)
        assertTrue(vm.state.value.values["duration"] != ContributionValue.of(99))

        // 3. Same session preserves unsaved edits (e.g. returning from overflow History/Locks)
        vm.setFieldValue("duration", ContributionValue.of(42))
        vm.load(target, sessionId = "entry:0:2:/anime/1/edit")
        assertEquals(ContributionValue.of(42), vm.state.value.values["duration"])
        assertEquals(gen2, vm.state.value.loadGeneration)

        // 4. DECIMAL draft preserves partial input like "1." while still parsing numeric values
        vm.setNumericTextDraft("rating", EditableFieldKind.DECIMAL, "1.")
        assertEquals("1.", vm.state.value.rawTextDrafts["rating"])
        assertEquals(ContributionValue.DoubleVal(1.0), vm.state.value.values["rating"])
        vm.setNumericTextDraft("rating", EditableFieldKind.DECIMAL, "1.25")
        assertEquals("1.25", vm.state.value.rawTextDrafts["rating"])
        assertEquals(ContributionValue.DoubleVal(1.25), vm.state.value.values["rating"])
        vm.undoField("rating")
        assertNull(vm.state.value.rawTextDrafts["rating"])

        // 5. Image staging + undo removes staged images cleanly
        vm.stageImages("media.poster", listOf(CatalogImageProcessor.EncodedImage(byteArrayOf(4, 5, 6), "image/jpeg")))
        awaitUntil { vm.state.value.stagedImagesByField["media.poster"].orEmpty().size == 1 }
        vm.undoField("media.poster")
        assertTrue(vm.state.value.stagedImagesByField["media.poster"].orEmpty().isEmpty())

        // 6. Submit + consumeSubmissionResult resets state; re-entering loads fresh server state
        vm.submit(note = "Verified duration", sourceURL = null)
        awaitUntil { !vm.state.value.isSubmitting && vm.state.value.submissionResult != null }
        vm.consumeSubmissionResult()
        assertTrue(vm.state.value.fields.isEmpty())
        assertFalse(vm.state.value.hasChanges)

        vm.load(target, sessionId = "entry:0:3:/anime/1/edit")
        awaitUntil { !vm.state.value.isLoading && vm.state.value.fields.isNotEmpty() }
        assertTrue(vm.state.value.loadGeneration > gen2)
        assertFalse(vm.state.value.hasChanges)

        // 7. KurozoraAppState catalog revision tracks both route slug and resolved numeric ID
        val appState = KurozoraAppState(initialAuthenticated = true)
        assertEquals(0, appState.catalogRevisionFor(ContributionEntryKind.SHOW, "frieren", resolvedId = "1"))
        appState.notifyCatalogMutated(ContributionEntryKind.SHOW, "1")
        assertEquals(1, appState.catalogRevisionFor(ContributionEntryKind.SHOW, "frieren", resolvedId = "1"))
        assertEquals(1, appState.catalogRevisionFor(ContributionEntryKind.SHOW, "1"))
    }
}
