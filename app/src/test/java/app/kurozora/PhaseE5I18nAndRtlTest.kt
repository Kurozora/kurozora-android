package app.kurozora

import app.kurozora.core.i18n.AppLocaleManager
import app.kurozora.core.settings.InMemoryKeyValueStore
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.formatByteSize
import app.kurozora.core.util.formatDisplayDate
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.formatPersonDateParts
import app.kurozora.core.util.isolateLtr
import app.kurozora.ui.components.UserBadgeType
import app.kurozora.ui.components.resolveUserBadges
import app.kurozora.ui.screens.schedule.ScheduleViewModel
import app.kurozora.ui.state.KurozoraAppState
import kotlinx.datetime.Instant as KxInstant
import kotlinx.datetime.LocalDate as KxLocalDate
import kurozorakit.data.models.user.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.time.LocalDate
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class PhaseE5I18nAndRtlTest {

    private val placeholderRegex = Regex("""%(?:\d+\$)?(?:\.\d+)?[sdfoxXeEgGaA]""")

    private fun findMainDir(): File =
        listOf(File("src/main"), File("app/src/main")).first { it.exists() }

    private fun extractPlaceholders(value: String): List<String> =
        placeholderRegex.findAll(value.replace("%%", "")).map { it.value }.sorted().toList()

    // -------------------------------------------------------------------------
    // 1. 7-Locale XML Parity (<string>, <plurals>, Placeholders, Arabic Arrows)
    // -------------------------------------------------------------------------

    @Test
    fun allSevenLocaleStringsXmlFiles_haveExactStringPluralAndPlaceholderParity() {
        val resRoot = File(findMainDir(), "res")
        assertTrue("Expected Android res directory to exist", resRoot.exists())

        val localeDirs = listOf(
            "values",
            "values-tr",
            "values-ja",
            "values-es",
            "values-de",
            "values-fr",
            "values-ar",
        )

        val stringsByLocale = linkedMapOf<String, Map<String, String>>()
        val pluralsByLocale = linkedMapOf<String, Map<String, Map<String, String>>>()

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()

        localeDirs.forEach { dirName ->
            val xmlFile = File(resRoot, "$dirName/strings.xml")
            assertTrue("Missing ${xmlFile.path}", xmlFile.exists())

            val document = docBuilder.parse(xmlFile)
            document.documentElement.normalize()

            val stringNodes = document.getElementsByTagName("string")
            val stringEntries = linkedMapOf<String, String>()
            for (i in 0 until stringNodes.length) {
                val element = stringNodes.item(i) as Element
                val key = element.getAttribute("name").trim()
                val value = element.textContent.orEmpty().trim()
                assertTrue("Blank string key in $dirName/strings.xml", key.isNotEmpty())
                assertTrue("Blank string value for '$key' in $dirName/strings.xml", value.isNotEmpty())
                assertFalse("Duplicate string key '$key' in $dirName/strings.xml", stringEntries.containsKey(key))
                stringEntries[key] = value
            }
            stringsByLocale[dirName] = stringEntries

            val pluralNodes = document.getElementsByTagName("plurals")
            val pluralEntries = linkedMapOf<String, Map<String, String>>()
            for (i in 0 until pluralNodes.length) {
                val element = pluralNodes.item(i) as Element
                val key = element.getAttribute("name").trim()
                assertTrue("Blank plurals key in $dirName/strings.xml", key.isNotEmpty())
                assertFalse("Duplicate plurals key '$key' in $dirName/strings.xml", pluralEntries.containsKey(key))

                val items = linkedMapOf<String, String>()
                val itemNodes = element.getElementsByTagName("item")
                for (j in 0 until itemNodes.length) {
                    val item = itemNodes.item(j) as Element
                    val quantity = item.getAttribute("quantity").trim()
                    val text = item.textContent.orEmpty().trim()
                    assertTrue("Blank quantity in plurals '$key' ($dirName)", quantity.isNotEmpty())
                    assertTrue("Blank plural text for '$key'[$quantity] ($dirName)", text.isNotEmpty())
                    items[quantity] = text
                }
                assertTrue("Plurals '$key' in $dirName must include quantity='other'", items.containsKey("other"))
                pluralEntries[key] = items
            }
            pluralsByLocale[dirName] = pluralEntries
        }

        val englishStrings = stringsByLocale["values"]!!
        val englishPlurals = pluralsByLocale["values"]!!

        val removedUploadKeys = listOf("settings_upload_avatar", "settings_upload_banner")
        val accountCopyKeys = listOf(
            "settings_two_factor",
            "settings_two_factor_subtitle",
            "settings_manage_family",
            "family_manage_row_sub",
        )
        val webIndicators = listOf("web", "browser", "website", "ويب", "الويب", "ウェブ", "ブラウザ")
        localeDirs.forEach { dirName ->
            val localeStrings = stringsByLocale[dirName]!!
            removedUploadKeys.forEach { key ->
                assertFalse("Removed upload string '$key' must not remain in $dirName/strings.xml", localeStrings.containsKey(key))
            }
            accountCopyKeys.forEach { key ->
                val value = localeStrings[key]!!
                assertFalse("Account string '$key' must not contain external arrows in $dirName", value.contains("↗") || value.contains("↖"))
                webIndicators.forEach { indicator ->
                    assertFalse(
                        "Account string '$key' must not mention web/browser in $dirName: $value",
                        value.contains(indicator, ignoreCase = true),
                    )
                }
            }
        }

        assertTrue("Expected at least 700 localized string keys, found ${englishStrings.size}", englishStrings.size >= 700)
        assertTrue("Expected at least 9 <plurals> keys, found ${englishPlurals.size}", englishPlurals.size >= 9)

        val expectedPluralKeys = setOf(
            "plural_offline_actions",
            "plural_unread_notifications",
            "plural_episodes",
            "plural_days",
            "plural_scheduled_reminders",
            "plural_syncing_offline_actions",
            "plural_synced_offline_changes",
            "plural_pending_offline_back_online",
            "plural_months",
        )
        assertTrue(
            "Missing required plural keys in values/strings.xml: ${expectedPluralKeys - englishPlurals.keys}",
            englishPlurals.keys.containsAll(expectedPluralKeys),
        )

        localeDirs.drop(1).forEach { dirName ->
            val localeStrings = stringsByLocale[dirName]!!
            assertEquals(
                "Missing string keys in $dirName/strings.xml",
                emptySet<String>(),
                englishStrings.keys - localeStrings.keys,
            )
            assertEquals(
                "Extra string keys in $dirName/strings.xml",
                emptySet<String>(),
                localeStrings.keys - englishStrings.keys,
            )

            // Format specifier parity for every <string>
            englishStrings.forEach { (key, enVal) ->
                val expectedSpecs = extractPlaceholders(enVal)
                val actualSpecs = extractPlaceholders(localeStrings[key]!!)
                assertEquals(
                    "Placeholder mismatch for string '$key' in $dirName/strings.xml",
                    expectedSpecs,
                    actualSpecs,
                )
            }

            // <plurals> parity + format specifier parity
            val localePlurals = pluralsByLocale[dirName]!!
            assertEquals(
                "Missing plurals keys in $dirName/strings.xml",
                emptySet<String>(),
                englishPlurals.keys - localePlurals.keys,
            )
            assertEquals(
                "Extra plurals keys in $dirName/strings.xml",
                emptySet<String>(),
                localePlurals.keys - englishPlurals.keys,
            )
            englishPlurals.forEach { (key, enQuantities) ->
                val expectedSpecs = extractPlaceholders(enQuantities["other"]!!)
                localePlurals[key]!!.forEach { (quantity, translatedVal) ->
                    val actualSpecs = extractPlaceholders(translatedVal)
                    // Arabic zero/one/two forms may omit %1$d when idiomatic (e.g. "يوم واحد" / "يومان"),
                    // while 'other'/'few'/'many' must match the numeric placeholder cleanly.
                    val allowOmittedCountInArabic = dirName == "values-ar" &&
                        quantity in setOf("zero", "one", "two") &&
                        expectedSpecs == listOf("%1\$d") &&
                        actualSpecs.isEmpty()
                    if (!allowOmittedCountInArabic) {
                        assertEquals(
                            "Placeholder mismatch for plural '$key'[$quantity] in $dirName/strings.xml",
                            expectedSpecs,
                            actualSpecs,
                        )
                    }
                }
            }
        }

        // Arabic RTL directional arrow mirroring check: external arrows must use "↖" rather than "↗"
        val arabicStrings = stringsByLocale["values-ar"]!!
        listOf(
            "contact_send_email",
            "legal_open_on_web",
            "player_view_on_service",
            "player_open_service",
            "settings_support_patreon",
            "child_continue_web",
        ).forEach { key ->
            val arValue = arabicStrings[key]!!
            assertTrue("Expected Arabic RTL arrow '↖' in '$key', got: $arValue", arValue.contains("↖"))
            assertFalse("Unexpected LTR arrow '↗' in Arabic '$key': $arValue", arValue.contains("↗"))
        }

        // Idiomatic French & Arabic translation spot checks
        val frenchStrings = stringsByLocale["values-fr"]!!
        assertEquals("Explorer", frenchStrings["nav_explore"])
        assertEquals("Bibliothèque", frenchStrings["nav_library"])
        assertEquals("Traduire", frenchStrings["translate_post"])
        assertEquals("استكشف", arabicStrings["nav_explore"])
        assertEquals("المكتبة", arabicStrings["nav_library"])
        assertEquals("ترجمة", arabicStrings["translate_post"])
    }

    // -------------------------------------------------------------------------
    // 2. AppLocaleManager 7-Language Support, RTL Detection & Persistence
    // -------------------------------------------------------------------------

    @Test
    fun appLocaleManager_supportsSevenLanguagesAndDetectsRtlAccurately() {
        assertEquals(7, AppLocaleManager.supportedLanguages.size)
        assertEquals(
            setOf("en", "tr", "ja", "es", "de", "fr", "ar"),
            AppLocaleManager.supportedResourceLanguageCodes,
        )

        // French & Arabic normalization across codes, BCP-47 tags, native & English labels
        assertEquals("fr", AppLocaleManager.normalizeLanguageSetting("fr"))
        assertEquals("fr", AppLocaleManager.normalizeLanguageSetting("fr-CA"))
        assertEquals("fr", AppLocaleManager.normalizeLanguageSetting("Français"))
        assertEquals("fr", AppLocaleManager.normalizeLanguageSetting("French"))

        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("ar"))
        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("ar-SA"))
        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("ar_EG"))
        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("العربية"))
        assertEquals("ar", AppLocaleManager.normalizeLanguageSetting("Arabic"))

        // Pure-JVM RTL detection
        assertTrue(AppLocaleManager.isRtlLanguage("ar"))
        assertTrue(AppLocaleManager.isRtlLanguage("ar-SA"))
        assertTrue(AppLocaleManager.isRtlLanguage("ar_EG"))
        assertFalse(AppLocaleManager.isRtlLanguage("en"))
        assertFalse(AppLocaleManager.isRtlLanguage("fr"))
        assertFalse(AppLocaleManager.isRtlLanguage("tr"))
        assertFalse(AppLocaleManager.isRtlLanguage("ja"))

        // Setting-aware RTL detection
        val arLocale = Locale.forLanguageTag("ar-SA")
        assertTrue(AppLocaleManager.isRtlSetting("ar", Locale.US))
        assertFalse(AppLocaleManager.isRtlSetting("fr", arLocale))
        assertTrue(AppLocaleManager.isRtlSetting("system", arLocale))
        assertFalse(AppLocaleManager.isRtlSetting("system", Locale.FRANCE))

        // Cold-restart persistence for French & Arabic
        val store = InMemoryKeyValueStore()
        val state1 = KurozoraAppState(settingsManager = SettingsManager(store))
        state1.updateAppLanguage("ar")
        assertEquals("ar", state1.appLanguageCode)
        assertEquals("ar", state1.effectiveLanguageCode(Locale.US))

        val state2 = KurozoraAppState(settingsManager = SettingsManager(store))
        assertEquals("ar", state2.appLanguageCode)
        assertTrue(AppLocaleManager.isRtlSetting(state2.appLanguageCode, Locale.US))

        state2.updateAppLanguage("fr")
        val state3 = KurozoraAppState(settingsManager = SettingsManager(store))
        assertEquals("fr", state3.appLanguageCode)
        assertFalse(AppLocaleManager.isRtlSetting(state3.appLanguageCode, arLocale))
    }

    // -------------------------------------------------------------------------
    // 3. Dynamic Locale-Aware Formatters & LTR Isolation Helper
    // -------------------------------------------------------------------------

    @Test
    fun personDateParts_formatPartialDatesAndFallbackAcrossSupportedLocales() {
        val legacyDate = KxInstant.parse("2025-06-05T00:00:00Z")
        assertEquals("Jun 5, 2025", formatPersonDateParts(2025, 6, 5, locale = Locale.US))
        assertEquals("Jun 2025", formatPersonDateParts(2025, 6, null, locale = Locale.US))
        assertEquals("2025", formatPersonDateParts(2025, null, null, locale = Locale.US))
        assertEquals("Jun 5", formatPersonDateParts(null, 6, 5, locale = Locale.US))
        assertEquals("June", formatPersonDateParts(null, 6, null, locale = Locale.US))

        val locales = listOf(
            Locale.US,
            Locale.forLanguageTag("tr"),
            Locale.JAPAN,
            Locale.forLanguageTag("es"),
            Locale.GERMANY,
            Locale.FRANCE,
            Locale.forLanguageTag("ar"),
        )
        locales.forEach { locale ->
            assertNotNull(formatPersonDateParts(2025, 6, 5, locale = locale))
            assertNotNull(formatPersonDateParts(2025, 6, null, locale = locale))
            assertNotNull(formatPersonDateParts(2025, null, null, locale = locale))
            assertNotNull(formatPersonDateParts(null, 6, 5, locale = locale))
            assertNotNull(formatPersonDateParts(null, 6, null, locale = locale))
        }

        assertEquals(formatDisplayDate(legacyDate, Locale.US), formatPersonDateParts(null, null, null, legacyDate, Locale.US))
        assertEquals("2025", formatPersonDateParts(2025, null, null, legacyDate, Locale.US))
    }

    @Test
    fun personDateParts_rejectInvalidOrDayOnlyInputsWithoutInventingDates() {
        assertNull(formatPersonDateParts(null, null, 5, locale = Locale.US))
        assertNull(formatPersonDateParts(2025, null, 5, locale = Locale.US))
        assertNull(formatPersonDateParts(2025, 13, null, locale = Locale.US))
        assertNull(formatPersonDateParts(null, 0, 5, locale = Locale.US))
        assertNull(formatPersonDateParts(null, 4, 31, locale = Locale.US))
        assertNull(formatPersonDateParts(2025, 2, 29, locale = Locale.US))
        assertNotNull(formatPersonDateParts(null, 2, 29, locale = Locale.US))
    }

    @Test
    fun dynamicFormatters_adaptToActiveLocaleWithoutMutatingDefaultLocale() {
        // Number formatting
        assertEquals("12,345", formatNumber(12345, Locale.US))
        assertEquals("12.345", formatNumber(12345, Locale.GERMANY))
        assertNotEquals(formatNumber(12345, Locale.US), formatNumber(12345, Locale.GERMANY))

        // Display date formatting across locales
        val isoDate = "2025-06-05"
        val dateUs = formatDisplayDate(isoDate, Locale.US)
        val dateFr = formatDisplayDate(isoDate, Locale.FRANCE)
        val dateDe = formatDisplayDate(isoDate, Locale.GERMANY)
        val dateTr = formatDisplayDate(isoDate, Locale.forLanguageTag("tr-TR"))
        val dateAr = formatDisplayDate(isoDate, Locale.forLanguageTag("ar-SA"))
        assertNotNull(dateUs)
        assertNotNull(dateFr)
        assertNotNull(dateDe)
        assertNotNull(dateTr)
        assertNotNull(dateAr)
        assertNotEquals(dateUs, dateFr)
        assertNotEquals(dateUs, dateDe)

        // Byte size formatting
        assertEquals("12.4 MB", formatByteSize(12_980_000L, Locale.US))
        assertEquals("12,4 MB", formatByteSize(12_980_000L, Locale.GERMANY))

        // Subscriber badge date respects explicit locale
        val attrs = User.Attributes(
            slug = "kurozora",
            username = "Kurozora",
            isSubscribed = true,
            subscribedAt = KxLocalDate(2018, 4, 18),
        )
        val badgesEn = resolveUserBadges(attrs, today = LocalDate.of(2026, 4, 18), locale = Locale.US)
        val badgesFr = resolveUserBadges(attrs, today = LocalDate.of(2026, 4, 18), locale = Locale.FRANCE)
        val subEn = badgesEn.first { it.type == UserBadgeType.SUBSCRIBER }
        val subFr = badgesFr.first { it.type == UserBadgeType.SUBSCRIBER }
        assertTrue("Expected English month 'April' in: ${subEn.description}", subEn.description.contains("April"))
        assertTrue("Expected French month 'avril' in: ${subFr.description}", subFr.description.lowercase(Locale.FRANCE).contains("avril"))

        // Schedule weekday/month labels adapt to explicit locale
        val monday = KxLocalDate(2026, 4, 13)
        val weekEn = ScheduleViewModel.buildWeekOptions(monday, Locale.US)
        val weekFr = ScheduleViewModel.buildWeekOptions(monday, Locale.FRANCE)
        val weekTr = ScheduleViewModel.buildWeekOptions(monday, Locale.forLanguageTag("tr-TR"))
        val weekAr = ScheduleViewModel.buildWeekOptions(monday, Locale.forLanguageTag("ar-SA"))
        assertEquals("Monday", weekEn.first().fullLabel)
        assertEquals("Lundi", weekFr.first().fullLabel)
        assertEquals("Pazartesi", weekTr.first().fullLabel)
        assertNotEquals(weekEn.first().fullLabel, weekAr.first().fullLabel)

        // Unicode LRM isolation wraps inherently LTR tokens cleanly for Arabic RTL prose
        val isolatedHandle = isolateLtr("@kirito")
        assertTrue(isolatedHandle.startsWith("\u200E"))
        assertTrue(isolatedHandle.endsWith("\u200E"))
        assertTrue(isolatedHandle.contains("@kirito"))
    }

    // -------------------------------------------------------------------------
    // 4. locales_config.xml & AndroidManifest.xml Verification
    // -------------------------------------------------------------------------

    @Test
    fun localesConfigAndManifest_declareAllSevenLocalesAndPreserveGeneratedAliasesMarker() {
        val mainDir = findMainDir()
        val localesConfigFile = File(mainDir, "res/xml/locales_config.xml")
        assertTrue("Missing ${localesConfigFile.path}", localesConfigFile.exists())

        val docBuilder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val document = docBuilder.parse(localesConfigFile)
        document.documentElement.normalize()
        val localeNodes = document.getElementsByTagName("locale")
        val declaredCodes = buildSet {
            for (i in 0 until localeNodes.length) {
                val element = localeNodes.item(i) as Element
                val name = element.getAttribute("android:name").trim()
                if (name.isNotEmpty()) add(name)
            }
        }
        assertEquals(
            setOf("en", "tr", "ja", "es", "de", "fr", "ar"),
            declaredCodes,
        )

        val manifestFile = File(mainDir, "AndroidManifest.xml")
        assertTrue("Missing ${manifestFile.path}", manifestFile.exists())
        val manifestText = manifestFile.readText()
        assertTrue(
            "AndroidManifest.xml must declare android:localeConfig=\"@xml/locales_config\"",
            manifestText.contains("android:localeConfig=\"@xml/locales_config\""),
        )
        assertTrue(
            "AndroidManifest.xml must preserve <!-- GENERATED_APP_ICON_ALIASES --> marker",
            manifestText.contains("<!-- GENERATED_APP_ICON_ALIASES -->"),
        )
    }
}
