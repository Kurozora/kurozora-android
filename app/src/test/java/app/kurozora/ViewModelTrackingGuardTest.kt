package app.kurozora

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every ViewModel a unit test creates must go through `MainDispatcherRule.track(...)`, so it is
 * cleared when the test finishes instead of leaking work into later tests. This scans the test
 * sources and fails on a construction that is not tracked.
 */
class ViewModelTrackingGuardTest {

    /** Files allowed to create ViewModels without tracking, each with its reason. */
    private val allowList = mapOf(
        "TestSupportToolsTest.kt" to "tests track() itself, so it builds ViewModels before tracking them",
        "ViewModelTrackingGuardTest.kt" to "holds sample sources for this guard's own test",
    )

    private val construction = Regex("""(?<![\w.])([A-Z]\w*ViewModel)\(""")

    /** Returns "line: text" for each untracked ViewModel construction in [source]. */
    private fun untrackedConstructions(source: String): List<String> {
        val found = mutableListOf<String>()
        for (match in construction.findAll(source)) {
            val lineStart = source.lastIndexOf('\n', match.range.first) + 1
            val lineEnd = source.indexOf('\n', match.range.first).let { if (it < 0) source.length else it }
            val line = source.substring(lineStart, lineEnd)
            val trimmed = line.trim()
            if (trimmed.startsWith("*") || trimmed.startsWith("//") || trimmed.startsWith("/*") ||
                trimmed.startsWith("import ")
            ) {
                continue
            }
            val beforeOnLine = source.substring(lineStart, match.range.first)
            if (beforeOnLine.replace("\\\"", "").count { it == '"' } % 2 == 1) continue // inside a string
            val before = source.substring(0, match.range.first).trimEnd()
            if (Regex("""(class|object|fun)\s+\S*$""").containsMatchIn(source.substring(lineStart, match.range.first)) ||
                before.endsWith(":")
            ) {
                continue // a declaration or a supertype, not a construction
            }
            if (before.endsWith("track(")) continue
            val lineNumber = source.substring(0, match.range.first).count { it == '\n' } + 1
            found += "$lineNumber: $trimmed"
        }
        return found
    }

    private fun testSourceDirs(): List<File> =
        listOf("test", "testPlay", "testFoss").flatMap { set ->
            listOf(File("src/$set"), File("app/src/$set"))
        }.filter { it.isDirectory }

    @Test
    fun everyViewModelCreatedInATestIsTracked() {
        val dirs = testSourceDirs()
        assertTrue("test sources not found", dirs.any { File(it, "java").isDirectory })
        val violations = dirs
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
            .filter { it.name !in allowList }
            .flatMap { file -> untrackedConstructions(file.readText()).map { "${file.name}:$it" } }
        assertTrue(
            "Wrap these in mainDispatcherRule.track(...) so they are cleared after the test:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun guardFlagsUntrackedConstructionsAndIgnoresTheRest() {
        val source = """
            class FooViewModel(kit: Kit) : ViewModel()
            private class Fake : BaseViewModel(kit)
            fun makeViewModel(kit: Kit) = Unit
            // ShowDetailViewModel(kit) in a comment
            val tracked = mainDispatcherRule.track(ShowDetailViewModel(kit))
            val split = mainDispatcherRule.track(
                LibraryViewModel(kit)
            )
            assertTrue(src.contains("DigestViewModel(get(), get())"))
            val leaked = SearchViewModel(kit, fetcher)
        """.trimIndent()

        assertEquals(listOf("10: val leaked = SearchViewModel(kit, fetcher)"), untrackedConstructions(source))
    }
}
