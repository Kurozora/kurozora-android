package app.kurozora

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DetailCollapsibleTextSectionTest {

    private fun findJavaRoot(): File {
        val candidates = listOf(
            File("src/main/java"),
            File("app/src/main/java"),
        )
        return candidates.first { it.isDirectory }
    }

    @Test
    fun `shared collapsible text uses localized actions and keeps default collapse settings`() {
        val source = File(
            findJavaRoot(),
            "app/kurozora/ui/screens/detail/DetailSharedComponents.kt",
        ).readText()

        assertTrue("More action must use the localized resource", source.contains("R.string.action_more"))
        assertTrue("Less action must use the localized resource", source.contains("R.string.action_less"))
        assertTrue("Collapsed text must remain four lines by default", source.contains("maxCollapsedLines: Int = 4"))
        assertTrue("Collapse threshold must remain 180 characters", source.contains("collapseThreshold: Int = 180"))
    }

    @Test
    fun `season synopsis uses shared collapsible section keyed by season id`() {
        val source = File(
            findJavaRoot(),
            "app/kurozora/ui/screens/detail/season/SeasonDetailScreen.kt",
        ).readText()

        assertTrue("Season synopsis must use the shared collapsible section", source.contains("DetailCollapsibleTextSection("))
        assertTrue("Season synopsis title must use the localized resource", source.contains("title = stringResource(R.string.detail_synopsis)"))
        assertTrue("Expansion state must be keyed by season id", source.contains("key = season.id"))
        assertTrue("Blank season synopsis must stay hidden", source.contains("season.attributes.synopsis?.takeIf { it.isNotBlank() }"))
    }
}