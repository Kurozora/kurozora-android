package app.kurozora.test

import app.kurozora.ui.R
import java.io.File

/**
 * Reads `res/<valuesDir>/strings.xml` straight from the source tree so pure-JVM tests can
 * resolve `R.string` ids to real localized text (Android resources don't load in unit tests).
 */
class ResourceStrings(valuesDir: String = "values") : (Int) -> String {
    private val byName: Map<String, String> = parse(File(resRoot(), "$valuesDir/strings.xml"))

    override fun invoke(id: Int): String {
        val name = idToName[id] ?: error("Unknown string resource id $id")
        return byName[name] ?: error("String '$name' is missing")
    }

    companion object {
        val English: ResourceStrings by lazy { ResourceStrings("values") }

        private val idToName: Map<Int, String> by lazy {
            R.string::class.java.fields.associate { it.getInt(null) to it.name }
        }

        private fun resRoot(): File =
            listOf(File("src/main/res"), File("app/src/main/res")).first { it.exists() }

        private val stringTag = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)

        private fun parse(file: File): Map<String, String> =
            stringTag.findAll(file.readText()).associate { match ->
                match.groupValues[1] to unescape(match.groupValues[2])
            }

        private fun unescape(raw: String): String = raw
            .replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .replace("\\@", "@")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }
}
