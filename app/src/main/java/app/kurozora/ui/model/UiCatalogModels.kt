package app.kurozora.ui.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import app.kurozora.ui.R

/**
 * Purely local UI-only catalog types that have no corresponding backend entity in `kurozorakit-android`
 * (78 official Kurozora App Icons, Kuro-chan Sticker pack showcase, Episode comment draft, and global search quick links).
 *
 * All domain models (`Show`, `Literature`, `Game`, `Song`, `Character`, `Person`, `Studio`,
 * `Season`, `Episode`, `Genre`, `Theme`, `Review`, `FeedMessage`, `User`, `UserNotification`,
 * `Session`, `ExploreCategory`, `Recap`, `Achievement`, `ParentalGuideResponseData`) are used
 * directly from `kurozorakit.data.models.*`.
 */

data class AppIconOption(
    val name: String,
    val category: String,
    val isPremium: Boolean,
    val primaryColor: Color,
    val secondaryColor: Color,
    val symbolLabel: String,
    val id: String = "default",
    @DrawableRes val drawableRes: Int? = null,
)

data class StickerItem(
    val id: String,
    val title: String,
    val emojiTags: String,
    val accentColor: Color,
)

data class EpisodeComment(
    val id: String,
    val authorUsername: String,
    val authorDisplayName: String,
    val timestamp: String,
    val content: String,
    val likesCount: Int,
    val isTop: Boolean = false,
)

private fun officialIcon(
    id: String,
    name: String,
    category: String,
    isPremium: Boolean,
    @DrawableRes drawableRes: Int,
    primaryColor: Color = Color(0xFFFF9300),
    secondaryColor: Color = Color(0xFF353A50),
    symbolLabel: String = "K",
): AppIconOption = AppIconOption(
    name = name,
    category = category,
    isPremium = isPremium,
    primaryColor = primaryColor,
    secondaryColor = secondaryColor,
    symbolLabel = symbolLabel,
    id = id,
    drawableRes = drawableRes,
)

object UiCatalogData {
    val quickLinks: List<Pair<String, String>> = listOf(
        "Schedule" to "/schedule",
        "Top Charts" to "/charts",
        "Anime Seasons" to "/anime/seasons",
        "Manga" to "/manga",
        "Games" to "/games",
        "Songs" to "/songs",
        "Characters" to "/characters",
        "People" to "/people",
        "Studios" to "/studios",
        "Genres" to "/genres",
        "Themes" to "/themes",
        "Theme Store" to "/theme-store",
        "Kurozora+" to "/kurozora-plus",
    )

    /**
     * All 78 official Kurozora app icons across 10 categories, each backed by its real 512×512 PNG
     * (`res/drawable-nodpi/ic_app_<id>.png`) and matching `<activity-alias>` (`LauncherAlias_<id>`).
     */
    val appIcons: List<AppIconOption> = listOf(
        // Default (6)
        officialIcon("default", "Kurozora", "Default", false, R.drawable.ic_app_default),
        officialIcon("kurozora_day", "Day", "Default", false, R.drawable.ic_app_kurozora_day, Color(0xFFF5F5F7), Color(0xFFFF9300)),
        officialIcon("kuro_chan", "Kuro-chan", "Default", false, R.drawable.ic_app_kuro_chan),
        officialIcon("kuro_chan_dark", "Kuro-chan (Dark)", "Default", false, R.drawable.ic_app_kuro_chan_dark, Color(0xFF1F2233), Color(0xFFFF9300)),
        officialIcon("kuro_chan_tinted", "Kuro-chan (Tinted)", "Default", false, R.drawable.ic_app_kuro_chan_tinted),
        officialIcon("kurozora_night", "Night", "Default", false, R.drawable.ic_app_kurozora_night, Color(0xFF1F2233), Color(0xFFFF9300)),

        // Anime (3)
        officialIcon("monokuro", "Monokuro", "Anime", true, R.drawable.ic_app_monokuro, Color(0xFF111827), Color(0xFFE11D48)),
        officialIcon("tanjiro", "Tanjiro", "Anime", true, R.drawable.ic_app_tanjiro, Color(0xFF10B981), Color(0xFF111827)),
        officialIcon("korosensei", "Korosensei", "Anime", true, R.drawable.ic_app_korosensei, Color(0xFFFACC15), Color(0xFF1F2937)),

        // Apple (13)
        officialIcon("6_colors", "6 Colors", "Apple", true, R.drawable.ic_app_6_colors),
        officialIcon("6_colors_inverted", "6 Colors Inverted", "Apple", true, R.drawable.ic_app_6_colors_inverted),
        officialIcon("ios_6", "iOS 6", "Apple", true, R.drawable.ic_app_ios_6),
        officialIcon("ios_18", "iOS 18", "Apple", true, R.drawable.ic_app_ios_18),
        officialIcon("kurozora_connect", "Kurozora Connect", "Apple", true, R.drawable.ic_app_kurozora_connect),
        officialIcon("kurozora_connect_dark", "Kurozora Connect (Dark)", "Apple", true, R.drawable.ic_app_kurozora_connect_dark),
        officialIcon("kurozora_connect_tinted", "Kurozora Connect (Tinted)", "Apple", true, R.drawable.ic_app_kurozora_connect_tinted),
        officialIcon("kurozora_support", "Kurozora Support", "Apple", true, R.drawable.ic_app_kurozora_support),
        officialIcon("kurozora_support_inverted", "Kurozora Support Inverted", "Apple", true, R.drawable.ic_app_kurozora_support_inverted),
        officialIcon("kurozora_support_inverted_dark", "Kurozora Support Inverted (Dark)", "Apple", true, R.drawable.ic_app_kurozora_support_inverted_dark),
        officialIcon("kurozora_support_inverted_dark_1", "Kurozora Support Inverted (Dark 1)", "Apple", true, R.drawable.ic_app_kurozora_support_inverted_dark_1),
        officialIcon("kurozora_support_inverted_tinted_1", "Kurozora Support Inverted (Tinted 1)", "Apple", true, R.drawable.ic_app_kurozora_support_inverted_tinted_1),
        officialIcon("kurozora_support_inverted_tinted_2", "Kurozora Support Inverted (Tinted 2)", "Apple", true, R.drawable.ic_app_kurozora_support_inverted_tinted_2),

        // Desserts (4)
        officialIcon("cookiezora", "Cookiezora", "Desserts", true, R.drawable.ic_app_cookiezora, Color(0xFFB45309), Color(0xFF78350F)),
        officialIcon("kuro_caramel", "Kuro Caramel", "Desserts", true, R.drawable.ic_app_kuro_caramel, Color(0xFFD97706), Color(0xFF78350F)),
        officialIcon("kurolicious", "Kurolicious", "Desserts", true, R.drawable.ic_app_kurolicious, Color(0xFFEC4899), Color(0xFF831843)),
        officialIcon("pink_lemonade", "Pink Lemonade", "Desserts", true, R.drawable.ic_app_pink_lemonade, Color(0xFFF472B6), Color(0xFFFDE047)),

        // Event (12)
        officialIcon("eggatha", "Eggatha", "Event", true, R.drawable.ic_app_eggatha),
        officialIcon("eggstein", "Eggstein", "Event", true, R.drawable.ic_app_eggstein),
        officialIcon("hanabi", "Hanabi", "Event", true, R.drawable.ic_app_hanabi),
        officialIcon("john", "John", "Event", true, R.drawable.ic_app_john),
        officialIcon("john_dark", "John (Dark)", "Event", true, R.drawable.ic_app_john_dark),
        officialIcon("love_bug", "Love Bug", "Event", true, R.drawable.ic_app_love_bug),
        officialIcon("melting_kiss", "Melting Kiss", "Event", true, R.drawable.ic_app_melting_kiss),
        officialIcon("sweet_return", "Sweet Return", "Event", true, R.drawable.ic_app_sweet_return),
        officialIcon("white_of_crime", "White of Crime", "Event", true, R.drawable.ic_app_white_of_crime),
        officialIcon("meri_chri", "Meri-Chri", "Event", true, R.drawable.ic_app_meri_chri),
        officialIcon("shio_suika", "Shio Suika", "Event", true, R.drawable.ic_app_shio_suika),
        officialIcon("touching_clouds", "Touching Clouds", "Event", true, R.drawable.ic_app_touching_clouds),

        // Gems (11)
        officialIcon("amber", "Amber", "Gems", true, R.drawable.ic_app_amber, Color(0xFFF59E0B), Color(0xFF92400E)),
        officialIcon("amber_dark", "Amber (Dark)", "Gems", true, R.drawable.ic_app_amber_dark, Color(0xFFD97706), Color(0xFF451A03)),
        officialIcon("amethyst", "Amethyst", "Gems", true, R.drawable.ic_app_amethyst, Color(0xFF9333EA), Color(0xFF3B0764)),
        officialIcon("amethyst_dark", "Amethyst (Dark)", "Gems", true, R.drawable.ic_app_amethyst_dark, Color(0xFF7E22CE), Color(0xFF2E1065)),
        officialIcon("emerald", "Emerald", "Gems", true, R.drawable.ic_app_emerald, Color(0xFF10B981), Color(0xFF064E3B)),
        officialIcon("emerald_dark", "Emerald (Dark)", "Gems", true, R.drawable.ic_app_emerald_dark, Color(0xFF059669), Color(0xFF022C22)),
        officialIcon("onyx", "Onyx", "Gems", true, R.drawable.ic_app_onyx, Color(0xFF374151), Color(0xFF111827)),
        officialIcon("ruby", "Ruby", "Gems", true, R.drawable.ic_app_ruby, Color(0xFFE11D48), Color(0xFF881337)),
        officialIcon("ruby_dark", "Ruby (Dark)", "Gems", true, R.drawable.ic_app_ruby_dark, Color(0xFFBE123C), Color(0xFF4C0519)),
        officialIcon("sapphire", "Sapphire", "Gems", true, R.drawable.ic_app_sapphire, Color(0xFF2563EB), Color(0xFF1E3A8A)),
        officialIcon("sapphire_dark", "Sapphire (Dark)", "Gems", true, R.drawable.ic_app_sapphire_dark, Color(0xFF1D4ED8), Color(0xFF172554)),

        // Nature (9)
        officialIcon("eco", "Eco", "Nature", true, R.drawable.ic_app_eco, Color(0xFF22C55E), Color(0xFF14532D)),
        officialIcon("fall", "Fall", "Nature", true, R.drawable.ic_app_fall, Color(0xFFEA580C), Color(0xFF7C2D12)),
        officialIcon("flame", "Flame", "Nature", true, R.drawable.ic_app_flame, Color(0xFFEF4444), Color(0xFFF97316)),
        officialIcon("sakura", "Sakura", "Nature", true, R.drawable.ic_app_sakura, Color(0xFFF472B6), Color(0xFF831843)),
        officialIcon("spring", "Spring", "Nature", true, R.drawable.ic_app_spring, Color(0xFF86EFAC), Color(0xFF166534)),
        officialIcon("summer", "Summer", "Nature", true, R.drawable.ic_app_summer, Color(0xFF38BDF8), Color(0xFFFACC15)),
        officialIcon("thunder", "Thunder", "Nature", true, R.drawable.ic_app_thunder, Color(0xFFFACC15), Color(0xFF312E81)),
        officialIcon("wind", "Wind", "Nature", true, R.drawable.ic_app_wind, Color(0xFF7DD3FC), Color(0xFF0369A1)),
        officialIcon("winter", "Winter", "Nature", true, R.drawable.ic_app_winter, Color(0xFFBAE6FD), Color(0xFF1E3A8A)),

        // Premium (8)
        officialIcon("kurozora_blue", "Blue", "Premium", true, R.drawable.ic_app_kurozora_blue, Color(0xFF3B82F6), Color(0xFF1D4ED8)),
        officialIcon("kurozora_coral", "Coral", "Premium", true, R.drawable.ic_app_kurozora_coral, Color(0xFFFB7185), Color(0xFFE11D48)),
        officialIcon("kurozora_dutch", "Dutch Orange", "Premium", true, R.drawable.ic_app_kurozora_dutch, Color(0xFFFF6B00), Color(0xFFC2410C)),
        officialIcon("kurozora_green", "Green", "Premium", true, R.drawable.ic_app_kurozora_green, Color(0xFF22C55E), Color(0xFF15803D)),
        officialIcon("kurozora_orange", "Orange", "Premium", true, R.drawable.ic_app_kurozora_orange, Color(0xFFFF9300), Color(0xFFEA580C)),
        officialIcon("kurozora_red", "Red", "Premium", true, R.drawable.ic_app_kurozora_red, Color(0xFFEF4444), Color(0xFFB91C1C)),
        officialIcon("kurozora_rose_gold", "Rose Gold", "Premium", true, R.drawable.ic_app_kurozora_rose_gold, Color(0xFFFDA4AF), Color(0xFFBE185D)),
        officialIcon("kurozora_yellow", "Yellow", "Premium", true, R.drawable.ic_app_kurozora_yellow, Color(0xFFFACC15), Color(0xFFCA8A04)),

        // Special Edition (9)
        officialIcon("kurogram", "Kurogram", "Special Edition", true, R.drawable.ic_app_kurogram),
        officialIcon("kuromorphism", "Kuromorphism", "Special Edition", true, R.drawable.ic_app_kuromorphism),
        officialIcon("kuromorphism_dark", "Kuromorphism (Dark)", "Special Edition", true, R.drawable.ic_app_kuromorphism_dark),
        officialIcon("kuromorphism_tinted", "Kuromorphism (Tinted)", "Special Edition", true, R.drawable.ic_app_kuromorphism_tinted),
        officialIcon("kurozora_red_special", "Kurozora (RED)", "Special Edition", true, R.drawable.ic_app_kurozora_red_special, Color(0xFFDC2626), Color(0xFF7F1D1D)),
        officialIcon("kur_o_zora", "Kur 'O Zora", "Special Edition", true, R.drawable.ic_app_kur_o_zora),
        officialIcon("mini_kuroways", "Mini Kuroways", "Special Edition", true, R.drawable.ic_app_mini_kuroways),
        officialIcon("monozora", "Monozora", "Special Edition", true, R.drawable.ic_app_monozora),
        officialIcon("strikeout", "Strikeout", "Special Edition", true, R.drawable.ic_app_strikeout),

        // Trends (3)
        officialIcon("kurozora_brat", "Brat", "Trends", true, R.drawable.ic_app_kurozora_brat, Color(0xFF8ACE00), Color(0xFF4D7C0F)),
        officialIcon("gen_z", "Gen Z", "Trends", true, R.drawable.ic_app_gen_z, Color(0xFFA855F7), Color(0xFFEC4899)),
        officialIcon("millennial", "Millennial", "Trends", true, R.drawable.ic_app_millennial, Color(0xFFF9A8D4), Color(0xFF93C5FD)),
    )

    val stickers: List<StickerItem> = listOf(
        StickerItem("stk-1", "Kuro-chan Wave", "👋 Happy · Greeting", Color(0xFFFF9300)),
        StickerItem("stk-2", "Kuro-chan Hype", "🔥 Excited · Premiere", Color(0xFFEF4444)),
        StickerItem("stk-3", "Kuro-chan Cozy", "☕ Reading · Manga", Color(0xFF10B981)),
        StickerItem("stk-4", "Kuro-chan Sparkle", "✨ 5 Stars · Favorite", Color(0xFF8B5CF6)),
        StickerItem("stk-5", "Kuro-chan Shock", "😱 Plot Twist · Spoiler", Color(0xFF3B82F6)),
        StickerItem("stk-6", "Kuro-chan Sleepy", "💤 Late Night · Binge", Color(0xFF6366F1)),
    )
}
