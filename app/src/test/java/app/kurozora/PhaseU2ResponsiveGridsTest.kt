package app.kurozora

import app.kurozora.ui.components.castGridColumns
import app.kurozora.ui.components.gameListGridColumns
import app.kurozora.ui.components.reviewGridColumns
import app.kurozora.ui.components.songGridColumns
import app.kurozora.ui.components.studioGridColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Phase U-2 unit tests verifying:
 * 1. Responsive grid column calculators (`castGridColumns`, `studioGridColumns`, `reviewGridColumns`,
 *    `gameListGridColumns`, `songGridColumns`) across phone, tablet, wide, and desktop breakpoints.
 * 2. Source-contract invariants for `CastCard`, `GameCard`, `SearchScreen`, `ItemListScreen`,
 *    and `ProfileReviewsScreen`.
 */
class PhaseU2ResponsiveGridsTest {

    private fun srcRoot(): File =
        listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }

    @Test
    fun castGridColumnsScalesAcrossPhoneTabletAndWideScreens() {
        assertEquals(1, castGridColumns(360f))
        assertEquals(1, castGridColumns(599.9f))
        assertEquals(2, castGridColumns(600f))
        assertEquals(2, castGridColumns(839.9f))
        assertEquals(3, castGridColumns(840f))
        assertEquals(3, castGridColumns(1200f))
    }

    @Test
    fun studioGridColumnsScalesAcrossPhoneTabletAndWideScreens() {
        assertEquals(1, studioGridColumns(360f))
        assertEquals(1, studioGridColumns(599.9f))
        assertEquals(2, studioGridColumns(600f))
        assertEquals(2, studioGridColumns(839.9f))
        assertEquals(3, studioGridColumns(840f))
        assertEquals(3, studioGridColumns(1200f))
    }

    @Test
    fun reviewGridColumnsScalesAcrossPhoneTabletAndWideScreens() {
        assertEquals(1, reviewGridColumns(360f))
        assertEquals(1, reviewGridColumns(599.9f))
        assertEquals(2, reviewGridColumns(600f))
        assertEquals(2, reviewGridColumns(839.9f))
        assertEquals(3, reviewGridColumns(840f))
        assertEquals(3, reviewGridColumns(1200f))
    }

    @Test
    fun gameListGridColumnsScalesAcrossPhoneTabletAndWideScreens() {
        assertEquals(1, gameListGridColumns(360f))
        assertEquals(1, gameListGridColumns(599.9f))
        assertEquals(2, gameListGridColumns(600f))
        assertEquals(2, gameListGridColumns(839.9f))
        assertEquals(3, gameListGridColumns(840f))
        assertEquals(3, gameListGridColumns(1200f))
    }

    @Test
    fun songGridColumnsScalesAcrossPhoneTabletWideAndDesktopScreens() {
        assertEquals(2, songGridColumns(360f))
        assertEquals(2, songGridColumns(599.9f))
        assertEquals(3, songGridColumns(600f))
        assertEquals(3, songGridColumns(839.9f))
        assertEquals(4, songGridColumns(840f))
        assertEquals(4, songGridColumns(1099.9f))
        assertEquals(5, songGridColumns(1100f))
        assertEquals(5, songGridColumns(1200f))
    }

    @Test
    fun castCardUsesBoxWithConstraintsAdaptivePortraits() {
        val text = File(srcRoot(), "app/kurozora/ui/components/cards/CastCard.kt").readText()
        assertTrue("CastCard must use BoxWithConstraints", text.contains("BoxWithConstraints("))
        assertTrue(
            "CastCard must compute clamped adaptive portrait width",
            text.contains("(maxWidth * 0.25f).coerceIn(66.dp, 96.dp)")
        )
        assertTrue("CastCard must derive portraitHeight = portraitWidth * 1.4f", text.contains("portraitWidth * 1.4f"))
        assertFalse("CastCard must not hardcode 100.dp portraits", text.contains(".width(100.dp)"))
        assertFalse("CastCard must not hardcode 140.dp portrait height", text.contains(".height(140.dp)"))
    }

    @Test
    fun gameCardBigModeUsesProportionalScrimHeight() {
        val text = File(srcRoot(), "app/kurozora/ui/components/cards/GameCard.kt").readText()
        assertTrue("GameCard Big mode should use fillMaxHeight(0.68f) scrim", text.contains(".fillMaxHeight(0.68f)"))
        assertFalse("GameCard Big mode should not hardcode height(132.dp) scrim", text.contains(".height(132.dp)"))
    }

    @Test
    fun searchScreenUsesResponsiveGridCardsForSongsStudiosAndGames() {
        val text = File(srcRoot(), "app/kurozora/ui/screens/search/SearchScreen.kt").readText()

        val singleTypeSection = text.substringAfter("private fun SingleTypePaginatedResults(")
        val useWideListBlock = singleTypeSection.substringAfter("val useWideList").substringBefore("val countCaption")
        assertFalse("useWideList must not include KKSearchType.songs", useWideListBlock.contains("KKSearchType.songs"))
        assertFalse("useWideList must not include KKSearchType.studios", useWideListBlock.contains("KKSearchType.studios"))
        assertTrue("useWideList should retain KKSearchType.users", useWideListBlock.contains("KKSearchType.users"))

        assertTrue("SearchScreen must map songs to songGridColumns", singleTypeSection.contains("songGridColumns(maxWidth.value)"))
        assertTrue("SearchScreen must map studios to studioGridColumns", singleTypeSection.contains("studioGridColumns(maxWidth.value)"))
        assertTrue("SearchScreen must map games to gameListGridColumns", singleTypeSection.contains("gameListGridColumns(maxWidth.value)"))

        val singleTabCardSection = text.substringAfter("private fun SingleTabEntityCard(")
        val songsBranch = singleTabCardSection.substringAfter("KKSearchType.songs ->").substringBefore("KKSearchType.characters ->")
        assertTrue("SearchScreen Songs tab must use compactRow = false", songsBranch.contains("compactRow = false"))
        assertTrue("SearchScreen Songs tab must use 1:1 PosterShimmerCard", songsBranch.contains("PosterShimmerCard(aspectRatio = 1f"))

        val studiosBranch = singleTabCardSection.substringAfter("KKSearchType.studios ->").substringBefore("KKSearchType.users ->")
        assertTrue("SearchScreen Studios tab must use compactRow = false", studiosBranch.contains("compactRow = false"))
        assertTrue("SearchScreen Studios tab must use 16:9 shimmer", studiosBranch.contains("16f / 9f"))
    }

    @Test
    fun itemListScreenUsesResponsiveGridsAndForwardsRealReviewCallbacks() {
        val text = File(srcRoot(), "app/kurozora/ui/screens/list/ItemListScreen.kt").readText()

        val useWideListBlock = text.substringAfter("val useWideList").substringBefore("val handleVoteReview")
        assertFalse("ItemListScreen useWideList must not include ItemType.Game", useWideListBlock.contains("ItemType.Game"))
        assertFalse("ItemListScreen useWideList must not include ItemType.Song", useWideListBlock.contains("ItemType.Song"))
        assertFalse("ItemListScreen useWideList must not include ItemType.Cast", useWideListBlock.contains("ItemType.Cast"))
        assertFalse("ItemListScreen useWideList must not include ItemType.Review", useWideListBlock.contains("ItemType.Review"))

        assertTrue("ItemListScreen must use castGridColumns", text.contains("castGridColumns(maxWidth.value)"))
        assertTrue("ItemListScreen must use studioGridColumns", text.contains("studioGridColumns(maxWidth.value)"))
        assertTrue("ItemListScreen must use reviewGridColumns", text.contains("reviewGridColumns(maxWidth.value)"))
        assertTrue("ItemListScreen must use songGridColumns", text.contains("songGridColumns(maxWidth.value)"))

        assertFalse("ItemListScreen grid branch must not pass no-op onVoteReview", text.contains("onVoteReview = { _, _ -> }"))
        assertFalse("ItemListScreen grid branch must not pass no-op onDeleteReview", text.contains("onDeleteReview = { _ -> }"))
        assertFalse("ItemListScreen grid branch must not pass no-op onReportReview", text.contains("onReportReview = { _ -> }"))

        val renderSection = text.substringAfter("private fun RenderItemListEntry(")
        val songBranches = renderSection.substringAfter("is ShowSong ->").substringBefore("is Character ->")
        assertFalse("ItemListScreen songs must not use compactRow = true", songBranches.contains("compactRow = true"))
        assertTrue("ItemListScreen songs must use compactRow = false", songBranches.contains("compactRow = false"))
    }

    @Test
    fun profileReviewsScreenUsesResponsiveLazyVerticalGrid() {
        val text = File(srcRoot(), "app/kurozora/ui/screens/profile/subscreens/ProfileReviewsScreen.kt").readText()
        assertTrue("ProfileReviewsScreen must use BoxWithConstraints", text.contains("BoxWithConstraints("))
        assertTrue("ProfileReviewsScreen must use LazyVerticalGrid", text.contains("LazyVerticalGrid("))
        assertTrue("ProfileReviewsScreen must use reviewGridColumns", text.contains("reviewGridColumns(maxWidth.value)"))
        assertTrue("ProfileReviewsScreen must use InfiniteGridScrollHandler", text.contains("InfiniteGridScrollHandler("))
        assertTrue("ProfileReviewsScreen must span headers/footers across maxLineSpan", text.contains("GridItemSpan(maxLineSpan)"))
        assertFalse("ProfileReviewsScreen must not use LazyColumn", text.contains("LazyColumn("))
    }
}
