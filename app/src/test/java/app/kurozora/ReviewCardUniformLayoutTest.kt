package app.kurozora

import app.kurozora.ui.components.cards.DEFAULT_COLLAPSED_REVIEW_BODY_LINES
import app.kurozora.ui.components.cards.ReviewExpandMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReviewCardUniformLayoutTest {

    private fun findJavaRoot(): File {
        val candidates = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
        )
        return candidates.first { it.isDirectory }
    }

    @Test
    fun `default collapsed review body lines is 2`() {
        assertEquals(2, DEFAULT_COLLAPSED_REVIEW_BODY_LINES)
        assertEquals(listOf(ReviewExpandMode.Inline, ReviewExpandMode.BottomSheet), ReviewExpandMode.entries)
    }

    @Test
    fun `ReviewCard enforces uniform collapsed body, fixed aux row, more-less, and bottom sheet`() {
        val src = File(findJavaRoot(), "app/kurozora/ui/components/cards/ReviewCard.kt").readText()

        assertTrue("ReviewCard must clamp body with minLines", src.contains("minLines = effectiveCollapsedLines"))
        assertTrue("ReviewCard must detect visual overflow via onTextLayout", src.contains("layoutResult.hasVisualOverflow"))
        assertTrue("ReviewCard must reserve fixed collapsedBodyHeight", src.contains(".height(collapsedBodyHeight)"))
        assertTrue("ReviewCard must reserve fixed auxRowHeight even when translate is hidden", src.contains(".height(auxRowHeight)"))
        assertTrue("ReviewCard must render action_more", src.contains("R.string.action_more"))
        assertTrue("ReviewCard must render action_less", src.contains("R.string.action_less"))
        assertTrue("ReviewCard must animate inline expand/collapse", src.contains(".animateContentSize()"))
        assertTrue("ReviewCard must support ReviewDetailBottomSheet via ModalBottomSheet", src.contains("ModalBottomSheet("))
    }

    @Test
    fun `horizontal review carousels use BottomSheet expand mode`() {
        val javaRoot = findJavaRoot()
        val detailSrc = File(javaRoot, "app/kurozora/ui/screens/detail/DetailContent.kt").readText()
        val secondarySrc = File(javaRoot, "app/kurozora/ui/screens/detail/SecondaryDetailComponents.kt").readText()

        assertTrue(
            "DetailContent horizontal ReviewCard carousel must use ReviewExpandMode.BottomSheet",
            detailSrc.contains("expandMode = ReviewExpandMode.BottomSheet"),
        )
        assertTrue(
            "SecondaryDetailComponents horizontal ReviewCard carousel must use ReviewExpandMode.BottomSheet",
            secondarySrc.contains("expandMode = ReviewExpandMode.BottomSheet"),
        )
    }
}
