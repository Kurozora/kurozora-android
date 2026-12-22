package app.kurozora

import app.kurozora.ui.screens.contribution.CommunityReviewViewModel
import app.kurozora.ui.screens.contribution.editor.CatalogEditorUiState
import app.kurozora.ui.screens.contribution.editor.CatalogEditorViewModel
import app.kurozora.ui.screens.contribution.editor.groupFieldsIntoSections
import app.kurozora.ui.screens.contribution.editor.isValidContributionSourceUrl
import kurozorakit.data.enums.EditableFieldKind
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.ContributionValue
import kurozorakit.data.models.contribution.EditableField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the community review grouping, conflict rebasing, and source URL rules that
 * follow kurozora-web's contribution API.
 */
class ContributionReviewAndConflictTest {

    private fun reviewItem(contributionId: String, changeId: String) = Contribution(
        id = contributionId,
        attributes = Contribution.Attributes(
            changes = listOf(Contribution.Change(id = changeId, field = "field_$changeId")),
        ),
    )

    @Test
    fun `community review keeps every change of a contribution, even across pages`() {
        // GET /v1/contributions/review returns one item per change, each with its contribution's ID.
        val firstPage = listOf(reviewItem("7", "70"), reviewItem("7", "71"), reviewItem("8", "80"))
        val secondPage = listOf(reviewItem("7", "72"), reviewItem("9", "90"))

        val grouped = CommunityReviewViewModel.groupChangesByContribution(emptyList(), firstPage)
        assertEquals(listOf("7", "8"), grouped.map { it.id })
        assertEquals(listOf("70", "71"), grouped.first().attributes.changes.map { it.id })

        val merged = CommunityReviewViewModel.groupChangesByContribution(grouped, secondPage)
        assertEquals(listOf("7", "8", "9"), merged.map { it.id })
        assertEquals(listOf("70", "71", "72"), merged.first().attributes.changes.map { it.id })

        // A repeated page does not duplicate changes.
        val repeated = CommunityReviewViewModel.groupChangesByContribution(merged, secondPage)
        assertEquals(3, repeated.first().attributes.changes.size)
    }

    @Test
    fun `voting removes only that change, and the card once it is empty`() {
        val items = CommunityReviewViewModel.groupChangesByContribution(
            emptyList(),
            listOf(reviewItem("7", "70"), reviewItem("7", "71"), reviewItem("8", "80")),
        )

        val afterFirst = CommunityReviewViewModel.removeChange(items, "70")
        assertEquals(listOf("7", "8"), afterFirst.map { it.id })
        assertEquals(listOf("71"), afterFirst.first().attributes.changes.map { it.id })

        val afterSecond = CommunityReviewViewModel.removeChange(afterFirst, "71")
        assertEquals(listOf("8"), afterSecond.map { it.id })
    }

    @Test
    fun `conflict rebase keeps the user's values and refreshes what they were based on`() {
        fun text(key: String, value: String?) = EditableField(
            field = key,
            name = key,
            value = value?.let { ContributionValue.of(it) } ?: ContributionValue.Null,
            kind = EditableFieldKind.TEXT,
        )
        val relations = EditableField(
            field = "genres",
            name = "Genres",
            value = ContributionValue.Arr(listOf(ContributionValue.of(1))),
            kind = EditableFieldKind.RELATIONS,
        )
        val opened = listOf(text("title", "Old"), text("tagline", "Tag"), text("synopsis", "Syn"), relations)
        val seen = opened.associate { it.field to it.value }
        val state = CatalogEditorUiState(
            fields = opened,
            sections = groupFieldsIntoSections(opened),
            seenValues = seen,
            values = seen + mapOf(
                "title" to ContributionValue.of("Mine"),
                "synopsis" to ContributionValue.of("Same"),
                "genres" to ContributionValue.Arr(listOf(ContributionValue.of(1), ContributionValue.of(2))),
            ),
            conflictError = "Someone changed this since you opened it.",
        )

        // Meanwhile someone changed the title and tagline, set the synopsis to the user's own value,
        // and added a genre and a new language.
        val latest = listOf(
            text("title", "Theirs"),
            text("tagline", "New tag"),
            text("synopsis", "Same"),
            relations.copy(value = ContributionValue.Arr(listOf(ContributionValue.of(1), ContributionValue.of(3)))),
            text("translations.tr.title", "Başlık"),
        )

        val rebased = CatalogEditorViewModel.rebaseOnLatest(state, latest)

        // The user's title wins on the next save and is flagged; the server's value is the new base.
        assertEquals(ContributionValue.of("Mine"), rebased.values["title"])
        assertEquals(ContributionValue.of("Theirs"), rebased.seenValues["title"])
        assertEquals("Theirs", rebased.conflictedValues["title"])
        // Untouched fields take the latest value without a flag.
        assertEquals(ContributionValue.of("New tag"), rebased.values["tagline"])
        assertFalse("tagline" in rebased.conflictedValues)
        // Both sides agree, so there is nothing to flag.
        assertFalse("synopsis" in rebased.conflictedValues)
        // Relations are sent as additions and removals, so their base stays as opened.
        assertEquals(seen["genres"], rebased.seenValues["genres"])
        assertEquals(2, rebased.values["genres"]?.arrayValue?.size)
        // New fields appear with their values.
        assertEquals(ContributionValue.of("Başlık"), rebased.values["translations.tr.title"])
        assertTrue(rebased.fields.any { it.field == "translations.tr.title" })
        assertTrue(rebased.isConflictRebased)
    }

    @Test
    fun `source URL must be an http or https link`() {
        assertTrue(isValidContributionSourceUrl("https://anidb.net/anime/17617"))
        assertTrue(isValidContributionSourceUrl(" http://example.com/a "))
        assertFalse(isValidContributionSourceUrl("anidb.net/anime/17617"))
        assertFalse(isValidContributionSourceUrl("ftp://example.com"))
        assertFalse(isValidContributionSourceUrl("javascript:alert(1)"))
        assertFalse(isValidContributionSourceUrl("https://"))
    }
}
