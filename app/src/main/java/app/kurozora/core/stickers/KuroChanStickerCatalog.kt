package app.kurozora.core.stickers

import app.kurozora.ui.model.StickerItem

/**
 * Authoritative local catalog and metadata for the official Kuro-chan sticker pack.
 *
 * Matches `kurozora-web/public/stickers/whatsapp/kurochan/manifest.json` 1:1.
 * All 24 stickers are bundled as 512x512 WebP assets (each <= 100 KB) alongside the
 * 96x96 PNG tray icon under `assets/stickers/kurochan/`.
 */
object KuroChanStickerCatalog {

    const val ASSET_DIR = "stickers/kurochan"
    const val PACK_IDENTIFIER = "app.kurozora.stickers.kurochan"
    const val PACK_NAME = "Kuro-chan"
    const val PUBLISHER = "Kurozora"
    const val PUBLISHER_EMAIL = "support@kurozora.app"
    const val PUBLISHER_WEBSITE = "https://kurozora.app"
    const val PRIVACY_POLICY_WEBSITE = "https://kurozora.app/legal/privacy-policy"
    const val LICENSE_AGREEMENT_WEBSITE = "https://kurozora.app/legal/terms-of-service"
    const val TRAY_IMAGE_FILE = "tray.png"
    const val IMAGE_DATA_VERSION = "1"
    const val ANIMATED_STICKER_PACK = false
    const val AVOID_CACHE = false

    const val ANDROID_PLAY_STORE_LINK = "https://play.google.com/store/apps/details?id=app.kurozora.android"
    const val IOS_APP_STORE_LINK = "https://apps.apple.com/us/app/kurozora/id1476153872"

    /** Official Kuro-chan sticker pack URL for Signal. */
    const val SIGNAL_STICKER_URL =
        "https://signal.art/addstickers/#pack_id=a132f9a6b200d8978a5f5396decefdde&pack_key=db8680ea74e6f0fcb294bbad8dee75b9f27735a3cf81eb98f9c362a322df3177"

    /** Official Kuro-chan sticker pack URL for Telegram. */
    const val TELEGRAM_STICKER_URL = "https://t.me/addstickers/KuroChanVT"

    val stickers: List<StickerItem> = listOf(
        StickerItem(
            id = "heart",
            title = "Heart",
            fileName = "heart.webp",
            emojis = listOf("❤️", "🥰"),
            accessibilityText = "Kuro-chan smiling while holding a red heart",
        ),
        StickerItem(
            id = "angry",
            title = "Angry",
            fileName = "angry.webp",
            emojis = listOf("😠", "💢"),
            accessibilityText = "Kuro-chan with a furrowed brow and an angry expression",
        ),
        StickerItem(
            id = "confused",
            title = "Confused",
            fileName = "confused.webp",
            emojis = listOf("😕", "🤔"),
            accessibilityText = "Kuro-chan tilting head with a puzzled look",
        ),
        StickerItem(
            id = "embarrassed",
            title = "Embarrassed",
            fileName = "embarrassed.webp",
            emojis = listOf("😳", "🙈"),
            accessibilityText = "Kuro-chan with flushed cheeks looking embarrassed",
        ),
        StickerItem(
            id = "excited",
            title = "Excited",
            fileName = "excited.webp",
            emojis = listOf("🤩", "✨"),
            accessibilityText = "Kuro-chan with sparkling eyes looking excited",
        ),
        StickerItem(
            id = "facepalm",
            title = "Facepalm",
            fileName = "facepalm.webp",
            emojis = listOf("🤦", "😩"),
            accessibilityText = "Kuro-chan covering face with one hand in dismay",
        ),
        StickerItem(
            id = "flop",
            title = "Flop",
            fileName = "flop.webp",
            emojis = listOf("😩", "💀"),
            accessibilityText = "Kuro-chan flopped on the ground looking exhausted",
        ),
        StickerItem(
            id = "good-morning",
            title = "Good Morning",
            fileName = "good-morning.webp",
            emojis = listOf("☀️", "🌅"),
            accessibilityText = "Kuro-chan stretching with a sunny good-morning greeting",
        ),
        StickerItem(
            id = "good-night",
            title = "Good Night",
            fileName = "good-night.webp",
            emojis = listOf("🌙", "😴"),
            accessibilityText = "Kuro-chan curled up sleepy with a crescent moon",
        ),
        StickerItem(
            id = "hehe",
            title = "Hehe",
            fileName = "hehe.webp",
            emojis = listOf("😏", "☺️"),
            accessibilityText = "Kuro-chan giggling with a sly smile",
        ),
        StickerItem(
            id = "holding-back-tears",
            title = "Holding Back Tears",
            fileName = "holding-back-tears.webp",
            emojis = listOf("🥲", "😢"),
            accessibilityText = "Kuro-chan with watery eyes holding back tears",
        ),
        StickerItem(
            id = "kawaii",
            title = "Kawaii",
            fileName = "kawaii.webp",
            emojis = listOf("🥰", "✨"),
            accessibilityText = "Kuro-chan posing cutely with sparkles",
        ),
        StickerItem(
            id = "meow",
            title = "Meow",
            fileName = "meow.webp",
            emojis = listOf("🐱", "😻"),
            accessibilityText = "Kuro-chan making a cat-like meow expression",
        ),
        StickerItem(
            id = "pout",
            title = "Pout",
            fileName = "pout.webp",
            emojis = listOf("😤", "😒"),
            accessibilityText = "Kuro-chan puffing cheeks in a pout",
        ),
        StickerItem(
            id = "salute",
            title = "Salute",
            fileName = "salute.webp",
            emojis = listOf("🫡"),
            accessibilityText = "Kuro-chan giving a crisp salute",
        ),
        StickerItem(
            id = "shock",
            title = "Shock",
            fileName = "shock.webp",
            emojis = listOf("😱", "😨"),
            accessibilityText = "Kuro-chan wide-eyed and gasping in shock",
        ),
        StickerItem(
            id = "shrug",
            title = "Shrug",
            fileName = "shrug.webp",
            emojis = listOf("🤷"),
            accessibilityText = "Kuro-chan shrugging shoulders with palms up",
        ),
        StickerItem(
            id = "sob",
            title = "Sob",
            fileName = "sob.webp",
            emojis = listOf("😭", "💔"),
            accessibilityText = "Kuro-chan crying with streaming tears",
        ),
        StickerItem(
            id = "tada",
            title = "Tada",
            fileName = "tada.webp",
            emojis = listOf("🎉", "🎊"),
            accessibilityText = "Kuro-chan cheering with arms raised in celebration",
        ),
        StickerItem(
            id = "tehe",
            title = "Tehe",
            fileName = "tehe.webp",
            emojis = listOf("😋", "😝"),
            accessibilityText = "Kuro-chan winking with a playful tehe expression",
        ),
        StickerItem(
            id = "thinking",
            title = "Thinking",
            fileName = "thinking.webp",
            emojis = listOf("🤔", "💭"),
            accessibilityText = "Kuro-chan with a hand on chin pondering",
        ),
        StickerItem(
            id = "thirsty",
            title = "Thirsty",
            fileName = "thirsty.webp",
            emojis = listOf("🥵", "🤤"),
            accessibilityText = "Kuro-chan with a flustered, thirsty expression",
        ),
        StickerItem(
            id = "thumbs-up",
            title = "Thumbs Up",
            fileName = "thumbs-up.webp",
            emojis = listOf("👍", "✨"),
            accessibilityText = "Kuro-chan giving an approving thumbs up",
        ),
        StickerItem(
            id = "wow",
            title = "Wow",
            fileName = "wow.webp",
            emojis = listOf("😮", "🤯"),
            accessibilityText = "Kuro-chan mouth agape in amazement",
        ),
    )

    private val allowedAssetFileNames: Set<String> =
        (stickers.map { it.fileName } + TRAY_IMAGE_FILE).toSet()

    /**
     * Strict allowlist check for asset filenames served via [StickerContentProvider].
     * Rejects path traversal (`..`, `/`, `\`), empty names, and unknown files.
     */
    fun isAllowedAssetFileName(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return false
        return fileName in allowedAssetFileNames
    }

    fun assetPathFor(fileName: String): String = "$ASSET_DIR/$fileName"

    fun coilAssetUriFor(fileName: String): String = "file:///android_asset/$ASSET_DIR/$fileName"
}
