package app.kurozora

import app.kurozora.core.navigation.KurozoraDeepLinkParser
import app.kurozora.core.stickers.KuroChanStickerCatalog
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.ui.model.UiCatalogData
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KuroChanStickersTest {

    private fun resolveStickerAssetDir(): File {
        val candidates = listOf(
            File("src/main/assets/stickers/kurochan"),
            File("app/src/main/assets/stickers/kurochan"),
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate assets/stickers/kurochan from ${File(".").absolutePath}")
    }

    @Test
    fun catalogHasAll24OfficialStickersMatchingBundledManifest() {
        val assetDir = resolveStickerAssetDir()
        val manifestFile = File(assetDir, "manifest.json")
        assertTrue("manifest.json must exist", manifestFile.isFile)

        val root = Json.parseToJsonElement(manifestFile.readText()).jsonObject
        val manifestStickers = root["stickers"]!!.jsonArray

        assertEquals(24, manifestStickers.size)
        assertEquals(24, KuroChanStickerCatalog.stickers.size)
        assertEquals(KuroChanStickerCatalog.stickers, UiCatalogData.stickers)

        manifestStickers.forEachIndexed { index, element ->
            val obj = element.jsonObject
            val expectedFile = obj["image_file"]!!.jsonPrimitive.content
            val expectedEmojis = obj["emojis"]!!.jsonArray.map { it.jsonPrimitive.content }
            val expectedAccessibility = obj["accessibility_text"]!!.jsonPrimitive.content

            val actual = KuroChanStickerCatalog.stickers[index]
            assertEquals("Sticker #$index fileName mismatch", expectedFile, actual.fileName)
            assertEquals("Sticker #$index emojis mismatch", expectedEmojis, actual.emojis)
            assertEquals("Sticker #$index accessibility mismatch", expectedAccessibility, actual.accessibilityText)
        }
    }

    @Test
    fun bundledStickerAssetsMeetWhatsAppSizeConstraints() {
        val assetDir = resolveStickerAssetDir()

        val trayFile = File(assetDir, KuroChanStickerCatalog.TRAY_IMAGE_FILE)
        assertTrue("tray.png must exist", trayFile.isFile)
        assertTrue(
            "tray.png must be <= 50 KB for WhatsApp (actual=${trayFile.length()})",
            trayFile.length() in 1..50_000L,
        )

        KuroChanStickerCatalog.stickers.forEach { sticker ->
            val file = File(assetDir, sticker.fileName)
            assertTrue("${sticker.fileName} must exist in assets", file.isFile)
            assertTrue(
                "${sticker.fileName} must be <= 100 KB for WhatsApp (actual=${file.length()})",
                file.length() in 1..100_000L,
            )
            assertTrue("${sticker.fileName} must be webp", sticker.fileName.endsWith(".webp"))
            assertTrue("${sticker.id} must have at least one emoji", sticker.emojis.isNotEmpty())
        }
    }

    @Test
    fun allowlistAcceptsOfficialAssetsAndRejectsPathTraversal() {
        assertTrue(KuroChanStickerCatalog.isAllowedAssetFileName(KuroChanStickerCatalog.TRAY_IMAGE_FILE))
        KuroChanStickerCatalog.stickers.forEach { sticker ->
            assertTrue(KuroChanStickerCatalog.isAllowedAssetFileName(sticker.fileName))
        }

        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName(null))
        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName(""))
        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName("manifest.json"))
        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName("../tray.png"))
        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName("kurochan/heart.webp"))
        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName("..\\heart.webp"))
        assertFalse(KuroChanStickerCatalog.isAllowedAssetFileName("unknown.webp"))
    }

    @Test
    fun messagingAppUrlsAreValidAndSanitized() {
        assertNotNull(ExternalLinkUtils.sanitizeExternalWebUrl(KuroChanStickerCatalog.SIGNAL_STICKER_URL))
        assertNotNull(ExternalLinkUtils.sanitizeExternalWebUrl(KuroChanStickerCatalog.TELEGRAM_STICKER_URL))
        assertTrue(KuroChanStickerCatalog.SIGNAL_STICKER_URL.startsWith("https://signal.art/addstickers/"))
        assertEquals("https://t.me/addstickers/KuroChanVT", KuroChanStickerCatalog.TELEGRAM_STICKER_URL)
    }

    @Test
    fun deepLinksForStickersAndWhatsAppInstallAreParsedAndTrusted() {
        val webParsed = KurozoraDeepLinkParser.parse("https://kurozora.app/stickers")
        assertNotNull(webParsed)
        assertEquals("/stickers", webParsed?.route)

        val schemeParsed = KurozoraDeepLinkParser.parse("kurozora://stickers/whatsapp")
        assertNotNull(schemeParsed)
        assertEquals("/stickers/whatsapp", schemeParsed?.route)

        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/stickers"))
        assertTrue(KurozoraDeepLinkParser.isTrustedInternalRoute("/stickers/whatsapp"))
    }
}
