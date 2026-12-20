package app.kurozora.ui.components.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import app.kurozora.core.items.ItemBatchFetcher
import app.kurozora.core.media.CropAspectPreset
import app.kurozora.core.media.CropMath
import app.kurozora.core.ml.ProfanityFilter
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.screens.explore.ItemType
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.KKSearchScope
import kurozorakit.data.enums.KKSearchType
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.media.Media
import kurozorakit.shared.Result
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Target canvas dimensions and cropper aspect preset for [ProfileImageStudioSheet].
 */
enum class StudioImageTarget(
    val widthPx: Int,
    val heightPx: Int,
    val preset: CropAspectPreset,
) {
    AVATAR(800, 800, CropAspectPreset.AVATAR),
    BANNER(1500, 500, CropAspectPreset.BANNER),
    ;

    val aspectRatio: Float
        get() = widthPx.toFloat() / heightPx.toFloat()
}

/**
 * All 5 image creation sources supported by [ProfileImageStudioSheet].
 */
enum class StudioSourceTab {
    PHOTOS,
    CHARACTERS,
    MONOGRAM,
    EMOJI,
    KAOMOJI,
}

/**
 * Four typography families for Monogram avatar & banner generation.
 */
enum class MonogramFontStyle {
    SANS,
    ROUNDED,
    SERIF,
    MONO,
}

/**
 * Gradient background preset for Monogram, Emoji, and Kaomoji renders.
 */
data class StudioGradientPreset(
    val id: String,
    val name: String,
    val startArgb: Int,
    val endArgb: Int,
    val textArgb: Int,
)

/**
 * Grouped category of Japanese emoticons (Kaomoji) for browsing.
 */
data class KaomojiCategory(
    val id: String,
    val name: String,
    val badge: String,
    val items: List<String>,
)

/**
 * 12 Kurozora-tuned gradient presets for Avatar & Banner Studio.
 */
val STUDIO_GRADIENT_PRESETS: List<StudioGradientPreset> = listOf(
    StudioGradientPreset("orange_dusk", "Orange Dusk", 0xFFFF9300.toInt(), 0xFFFF5E3A.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("sakura", "Sakura", 0xFFFF85B3.toInt(), 0xFFE83E8C.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("midnight", "Midnight", 0xFF1E293B.toInt(), 0xFF0F172A.toInt(), 0xFFF8FAFC.toInt()),
    StudioGradientPreset("emerald", "Emerald", 0xFF10B981.toInt(), 0xFF047857.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("violet", "Violet", 0xFF8B5CF6.toInt(), 0xFF5B21B6.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("crimson", "Crimson", 0xFFEF4444.toInt(), 0xFF991B1B.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("sky", "Sky", 0xFF38BDF8.toInt(), 0xFF0284C7.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("obsidian", "Obsidian", 0xFF27272A.toInt(), 0xFF09090B.toInt(), 0xFFFAFAFA.toInt()),
    StudioGradientPreset("gold", "Gold", 0xFFFBBF24.toInt(), 0xFFD97706.toInt(), 0xFF1F1300.toInt()),
    StudioGradientPreset("mint", "Mint", 0xFF2DD4BF.toInt(), 0xFF0D9488.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("peach", "Peach", 0xFFFB923C.toInt(), 0xFFF43F5E.toInt(), 0xFFFFFFFF.toInt()),
    StudioGradientPreset("indigo", "Indigo", 0xFF6366F1.toInt(), 0xFF3730A3.toInt(), 0xFFFFFFFF.toInt()),
)

/**
 * 56 curated anime, pop-culture, and expressive emoji presets.
 */
val STUDIO_EMOJIS: List<String> = listOf(
    "🌸", "🔥", "⚡", "✨", "🌙", "⭐", "🌊", "🦊",
    "🐱", "🐼", "🐉", "🦋", "🍀", "🌺", "🍓", "🍑",
    "🍜", "🍣", "🍙", "🍡", "🍵", "🧋", "🎮", "🎧",
    "🎸", "🎬", "📚", "🎨", "⚔️", "🛡️", "👑", "💎",
    "🚀", "🌌", "🌈", "❄️", "☀️", "☁️", "🎃", "👻",
    "🤖", "👾", "😎", "🥳", "🥰", "🤩", "😇", "🥺",
    "😈", "💀", "🫶", "✌️", "💥", "💫", "🏮", "⛩️",
)

/**
 * Categorized Kaomoji catalog across 6 expressive moods: Happy, Love, Cute, Cool, Action, Surprise.
 */
val STUDIO_KAOMOJI_CATEGORIES: List<KaomojiCategory> = listOf(
    KaomojiCategory(
        id = "happy",
        name = "Happy",
        badge = "😊",
        items = listOf(
            "^_^",
            "(◕‿◕)",
            "(⌒‿⌒)",
            "(＾▽＾)",
            "(*^▽^*)",
            "(≧◡≦)",
            "(o^▽^o)",
            "(´∀`)",
            "ヽ(>∀<☆)ノ",
            "＼(≧▽≦)／",
            "(ﾉ◕ヮ◕)ﾉ",
            "(*≧ω≦*)",
            "(☆▽☆)",
            "(✿◠‿◠)",
            "(⁀ᗢ⁀)",
            "٩(◕‿◕｡)۶",
            "ヽ(・∀・)ﾉ",
            "( ´ ▽ ` )",
            "＼(＾▽＾)／",
            "(✧∀✧)",
            "٩(｡•́‿•̀｡)۶",
            "(◠‿◠)",
        ),
    ),
    KaomojiCategory(
        id = "love",
        name = "Love",
        badge = "❤️",
        items = listOf(
            "(♥‿♥)",
            "(♡˙︶˙♡)",
            "(´｡• ω •｡`) ♡",
            "(ღ˘⌣˘ღ)",
            "(*˘︶˘*).｡.:*♡",
            "(♡°▽°♡)",
            "(灬º‿º灬)♡",
            "(づ￣ ³￣)づ",
            "( ˘ ³˘)♥",
            "(❤ω❤)",
            "(♥ω♥*)",
            "(♡μ_μ)",
            "(๑♡⌓♡๑)",
            "(´▽`)/♡",
            "♡(ŐωŐ人)",
            "(｡♥‿♥｡)",
            "(♡ >ω< ♡)",
            "(๑˃̵ᴗ˂̵)و ♡",
            "(♡´▽`♡)",
            "(´,,•ω•,,)♡",
            "(づ｡◕‿‿◕｡)づ",
            "(´▽`ʃ♡ƪ)",
        ),
    ),
    KaomojiCategory(
        id = "cute",
        name = "Cute",
        badge = "🐱",
        items = listOf(
            "(=^･ω･^=)",
            "(=^･ｪ･^=)",
            "(=^-ω-^=)",
            "(=①ω①=)",
            "ฅ^•ﻌ•^ฅ",
            "(^・ω・^ )",
            "(=^ ◡ ^=)",
            "/ᐠ｡ꞈ｡ᐟ\\",
            "ʕ•ᴥ•ʔ",
            "ʕ·ᴥ·ʔ",
            "(ᵔᴥᵔ)",
            "▼・ᴥ・▼",
            "U・ᴥ・U",
            "(⁄ ⁄•⁄ω⁄•⁄ ⁄)",
            "(*/ω＼*)",
            "(〃▽〃)",
            "(„• ֊ •„)",
            "(๑>◡<๑)",
            "(o´▽`o)",
            "( ˘ω˘ )",
            "(^._.^)ﾉ",
            "(=◉ᆽ◉=)",
        ),
    ),
    KaomojiCategory(
        id = "cool",
        name = "Cool",
        badge = "😎",
        items = listOf(
            "(⌐■_■)",
            "( •_•)>⌐■-■",
            "(▀̿Ĺ̯▀̿ ̿)",
            "(•̀ᴗ•́)و",
            "(¬‿¬)",
            "(￣ー￣)",
            "(✧ω✧)",
            "(｀・ω・´)",
            "(b ᵔ▽ᵔ)b",
            "(☞ﾟヮﾟ)☞",
            "☜(ﾟヮﾟ☜)",
            "(•_•)",
            "(¬_¬)",
            "(￣ω￣)",
            "(๑•̀ㅂ•́)و✧",
            "( •̀ ω •́ )✧",
            "(￣^￣)ゞ",
            "(｀∀´)Ψ",
            "(ಠ‿ಠ)",
            "¯\\_(ツ)_/¯",
            "┐(︶▽︶)┌",
            "ヾ(⌐■_■)ノ♪",
        ),
    ),
    KaomojiCategory(
        id = "action",
        name = "Action",
        badge = "⚡",
        items = listOf(
            "(ง •̀_•́)ง",
            "(ง'̀-'́)ง",
            "(╯°□°)╯︵ ┻━┻",
            "┬─┬ノ( º _ ºノ)",
            "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧",
            "☆*:.｡.o(≧▽≦)o.｡.:*☆",
            "✧*｡٩(ˊᗜˋ*)و✧*｡",
            "(∩^o^)⊃━☆ﾟ.*･｡ﾟ",
            "ヽ(*・ω・)ﾉ*:･ﾟ✧",
            "°˖✧◝(⁰▿⁰)◜✧˖°",
            "(ノ°益°)ノ",
            "ヽ(`Д´)ﾉ",
            "♪(´ε` )",
            "〜(￣▽￣〜)",
            "(〜￣▽￣)〜",
            "( ´ ▽ ` )ﾉ",
            "(￣▽￣)ノ",
            "(o_ _)ﾉ彡☆",
            "✧٩(•́⌄•́๑)و ✧",
            "(✧∇✧)╯",
        ),
    ),
    KaomojiCategory(
        id = "surprise",
        name = "Surprise",
        badge = "😮",
        items = listOf(
            "(°o°)",
            "(ﾟДﾟ)",
            "(O_O)",
            "(⊙_⊙)",
            "(°ロ°)",
            "Σ(°△°|||)",
            "Σ(O_O)",
            "(ﾟAﾟ;)",
            "(◎_◎;)",
            "(⊙_☉)",
            "(ﾟдﾟ)！",
            "w(°ｏ°)w",
            "ヽ(°〇°)ﾉ",
            "Σ(ﾟДﾟ)",
            "(°◇°;)",
            "＼(º □ º l|l)/",
            "(º_º)",
            "(O_O;)",
            "(°Д°)",
            "(・_・;)",
            "(ー_ー)!!",
            "(T_T)",
            "(ಥ﹏ಥ)",
            "(╥﹏╥)",
        ),
    ),
)

/**
 * Curated featured Kaomojis drawn across all 6 categories.
 */
val STUDIO_FEATURED_KAOMOJIS: List<String> = listOf(
    "^_^", "(◕‿◕)", "(⌒‿⌒)", "(＾▽＾)", "(≧◡≦)", "(☆▽☆)", "(✿◠‿◠)", "٩(◕‿◕｡)۶",
    "(♥‿♥)", "(♡˙︶˙♡)", "(ღ˘⌣˘ღ)", "(❤ω❤)", "(づ￣ ³￣)づ", "(づ｡◕‿‿◕｡)づ",
    "(=^･ω･^=)", "(=^-ω-^=)", "ฅ^•ﻌ•^ฅ", "/ᐠ｡ꞈ｡ᐟ\\", "ʕ•ᴥ•ʔ", "(ᵔᴥᵔ)", "(*/ω＼*)", "(๑>◡<๑)",
    "(⌐■_■)", "(•̀ᴗ•́)و", "(¬‿¬)", "(✧ω✧)", "(｀・ω・´)", "(☞ﾟヮﾟ)☞", "(๑•̀ㅂ•́)و✧", "¯\\_(ツ)_/¯",
    "(ง •̀_•́)ง", "(╯°□°)╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)", "(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", "✧*｡٩(ˊᗜˋ*)و✧*｡", "(∩^o^)⊃━☆ﾟ.*･｡ﾟ", "°˖✧◝(⁰▿⁰)◜✧˖°", "♪(´ε` )",
    "(°o°)", "(ﾟДﾟ)", "(O_O)", "Σ(°△°|||)", "ヽ(°〇°)ﾉ", "(T_T)", "(ಥ﹏ಥ)", "(╥﹏╥)",
)

/**
 * 18 Monogram randomize presets pairing safe 1–3 character initials with gradient indices.
 */
val STUDIO_MONOGRAM_PRESETS: List<Pair<String, Int>> = listOf(
    "KZ" to 0,
    "OP" to 1,
    "A1" to 2,
    "JP" to 3,
    "SR" to 4,
    "MK" to 5,
    "LU" to 6,
    "Z0" to 7,
    "N7" to 8,
    "RX" to 9,
    "ACE" to 10,
    "SKY" to 11,
    "NEO" to 4,
    "K" to 0,
    "V" to 5,
    "42" to 2,
    "AI" to 6,
    "ZEN" to 3,
)

/**
 * Resolves the Android [Typeface] for [fontStyle] and [fontWeight] so Compose preview and
 * bitmap export use the exact same glyph metrics and style.
 */
fun resolveMonogramTypeface(
    fontStyle: MonogramFontStyle,
    fontWeight: Int = 700,
): Typeface {
    val effectiveWeight = when (fontStyle) {
        MonogramFontStyle.ROUNDED -> fontWeight.coerceIn(600, 800)
        else -> fontWeight.coerceIn(100, 1000)
    }
    val baseTypeface = when (fontStyle) {
        MonogramFontStyle.SANS -> Typeface.SANS_SERIF
        MonogramFontStyle.ROUNDED -> Typeface.create("sans-serif-rounded", Typeface.NORMAL)
            ?: Typeface.SANS_SERIF
        MonogramFontStyle.SERIF -> Typeface.SERIF
        MonogramFontStyle.MONO -> Typeface.MONOSPACE
    }
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(baseTypeface, effectiveWeight, false)
    } else {
        val style = if (effectiveWeight >= 600) Typeface.BOLD else Typeface.NORMAL
        Typeface.create(baseTypeface, style)
    }
}

/**
 * Computes a clean compact font size in `sp` for displaying a Kaomoji inside grid cells.
 */
fun computeKaomojiFontSizeSp(
    kaomoji: String,
    maxSizeSp: Float = 80f,
    minSizeSp: Float = 10f,
): Float {
    val safeMax = max(maxSizeSp, minSizeSp)
    val safeMin = min(maxSizeSp, minSizeSp)
    val length = kaomoji.trim().length
    if (length <= 1) return safeMax
    if (length >= 24) return safeMin

    val fraction = ((length - 1).toFloat() / 23f).coerceIn(0f, 1f)
    val inverseEase = 1f - fraction
    val curvedProgress = 1f - (inverseEase * inverseEase)
    return (safeMax - (safeMax - safeMin) * curvedProgress).coerceIn(safeMin, safeMax)
}

/**
 * Computes the fitted text size in pixels for [text] inside a canvas of [widthPx] × [heightPx]
 * using real [Paint.measureText] bounds:
 * - Kaomoji fits proportionally inside `widthPx * 0.78f` and `heightPx * 0.44f` so long kaomoji
 *   never clip and medium kaomoji stay crisp on 1500×500 banners.
 * - Emoji and Monogram use true Unicode grapheme counts ([ProfanityFilter.countGraphemes]) so
 *   compound emojis (`🌸`, `⚔️`, `🦊`, ZWJ sequences) export at full crisp size matching preview.
 */
internal fun computeFittedStudioTextSizePx(
    paint: Paint,
    text: String,
    widthPx: Float,
    heightPx: Float,
    isKaomoji: Boolean,
    isEmoji: Boolean,
): Float {
    if (text.isEmpty() || widthPx <= 0f || heightPx <= 0f) return 18f

    if (isKaomoji) {
        val maxAllowedWidth = widthPx * 0.78f
        val maxAllowedHeight = heightPx * 0.44f
        val refSize = 100f
        paint.textSize = refSize
        val refWidth = paint.measureText(text).coerceAtLeast(1f)
        val refFm = paint.fontMetrics
        val refHeight = (refFm.descent - refFm.ascent).coerceAtLeast(1f)
        val widthFit = refSize * (maxAllowedWidth / refWidth)
        val heightFit = refSize * (maxAllowedHeight / refHeight)
        var fitted = min(widthFit, heightFit).coerceIn(18f, maxAllowedHeight)
        paint.textSize = fitted
        while (fitted > 18f) {
            val measuredW = paint.measureText(text)
            val fm = paint.fontMetrics
            val measuredH = fm.descent - fm.ascent
            if (measuredW <= maxAllowedWidth && measuredH <= maxAllowedHeight) break
            fitted *= 0.94f
            paint.textSize = fitted
        }
        return fitted
    }

    val graphemeCount = ProfanityFilter.countGraphemes(text)
    val initialPx = if (isEmoji) {
        when (graphemeCount) {
            1 -> heightPx * 0.56f
            2 -> heightPx * 0.44f
            else -> heightPx * 0.36f
        }
    } else {
        when (graphemeCount) {
            1 -> heightPx * 0.52f
            2 -> heightPx * 0.46f
            else -> heightPx * 0.36f
        }
    }

    val maxAllowedWidth = widthPx * if (widthPx <= heightPx * 1.1f) 0.80f else 0.84f
    val maxAllowedHeight = heightPx * 0.76f
    var fitted = initialPx.coerceAtLeast(18f)
    paint.textSize = fitted
    while (fitted > 18f) {
        val measuredW = paint.measureText(text)
        val fm = paint.fontMetrics
        val measuredH = fm.descent - fm.ascent
        if (measuredW <= maxAllowedWidth && measuredH <= maxAllowedHeight) break
        fitted *= 0.92f
        paint.textSize = fitted
    }
    return fitted
}

/**
 * Renders a Monogram, Emoji, or Kaomoji onto a crisp [Bitmap] matching [target] dimensions
 * (`800×800` for Avatar, `1500×500` for Banner) and encodes it as adaptive JPEG bytes strictly
 * within [maxBytes] (default [CropMath.MAX_UPLOAD_BYTES], 1.95 MB) by stepping quality
 * `92 -> 86 -> 80 -> 72` (and lower only if needed).
 */
fun renderStudioImageToJpegBytes(
    target: StudioImageTarget,
    text: String,
    gradient: StudioGradientPreset,
    fontStyle: MonogramFontStyle = MonogramFontStyle.ROUNDED,
    fontWeight: Int = 700,
    isKaomoji: Boolean = false,
    isEmoji: Boolean = false,
    maxBytes: Int = CropMath.MAX_UPLOAD_BYTES,
): ByteArray {
    val width = target.widthPx.coerceAtLeast(1)
    val height = target.heightPx.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    try {
        val canvas = Canvas(bitmap)

        // 1. Diagonal gradient background (matches Compose StudioPreviewCanvas 1:1)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                width.toFloat(),
                height.toFloat(),
                gradient.startArgb,
                gradient.endArgb,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // 2. Soft upper-left radial sheen (matches Compose StudioPreviewCanvas 1:1)
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                width * 0.25f,
                height * 0.20f,
                max(width, height) * 0.75f,
                0x30FFFFFF,
                0x00FFFFFF,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sheenPaint)

        // 3. Auto-fitted centered foreground glyph/text
        val displayText = text.trim()
        if (displayText.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = gradient.textArgb
                textAlign = Paint.Align.CENTER
                typeface = resolveMonogramTypeface(fontStyle, fontWeight)
            }

            val fittedSize = computeFittedStudioTextSizePx(
                paint = textPaint,
                text = displayText,
                widthPx = width.toFloat(),
                heightPx = height.toFloat(),
                isKaomoji = isKaomoji,
                isEmoji = isEmoji,
            )
            textPaint.textSize = fittedSize

            val fm = textPaint.fontMetrics
            val baselineY = (height / 2f) - ((fm.ascent + fm.descent) / 2f)
            canvas.drawText(displayText, width / 2f, baselineY, textPaint)
        }

        // 4. Adaptive JPEG compression strictly <= maxBytes (1.95 MB)
        val qualitySteps = intArrayOf(92, 86, 80, 72, 62, 50)
        var encoded = ByteArray(0)
        for (quality in qualitySteps) {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            encoded = out.toByteArray()
            if (encoded.size <= maxBytes) {
                return encoded
            }
        }
        return encoded
    } finally {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}

/**
 * Searches or browses the Kurozora character catalog for the Characters tab in
 * [ProfileImageStudioSheet], hydrating character identities in batch via [ItemBatchFetcher].
 */
suspend fun searchStudioCharacters(
    kurozoraKit: KurozoraKit,
    query: String,
    limit: Int = 24,
): List<Character> = when (val result = searchStudioCharactersResult(kurozoraKit, query, limit)) {
    is Result.Success -> result.data
    is Result.Error -> emptyList()
}

/**
 * Result-preserving variant of [searchStudioCharacters] so UI can distinguish empty results from
 * network errors and offer a retry button.
 */
internal suspend fun searchStudioCharactersResult(
    kurozoraKit: KurozoraKit,
    query: String,
    limit: Int = 24,
): Result<List<Character>> {
    val trimmed = query.trim()
    val batchFetcher = ItemBatchFetcher(kurozoraKit)

    return if (trimmed.isEmpty()) {
        when (val browseRes = kurozoraKit.character().getCharacters(next = null, limit = limit)) {
            is Result.Success -> {
                val ids = browseRes.data.data.map { it.id }.distinct()
                if (ids.isEmpty()) {
                    Result.Success(emptyList())
                } else {
                    val hydrated = batchFetcher.fetchTyped<Character>(ItemType.Character, ids)
                    Result.Success(ids.mapNotNull { hydrated[it] })
                }
            }
            is Result.Error -> Result.Error(browseRes.error)
        }
    } else {
        when (
            val searchRes = kurozoraKit.search().search(
                scope = KKSearchScope.kurozora,
                types = listOf(KKSearchType.characters),
                query = trimmed,
                next = null,
                limit = limit,
                filter = null,
            )
        ) {
            is Result.Success -> {
                val ids = searchRes.data.data.characters?.data?.map { it.id }.orEmpty().distinct()
                if (ids.isEmpty()) {
                    Result.Success(emptyList())
                } else {
                    val hydrated = batchFetcher.fetchTyped<Character>(ItemType.Character, ids)
                    Result.Success(ids.mapNotNull { hydrated[it] })
                }
            }
            is Result.Error -> Result.Error(searchRes.error)
        }
    }
}

/**
 * The most images the Characters tab asks for in one gallery request. The API caps `limit` at 100,
 * and catalog edits keep a character's profile gallery well below that, so one request is enough.
 */
internal const val STUDIO_CHARACTER_GALLERY_LIMIT = 100

/**
 * Orders a character's images for the picker: the current profile image first, then the rest of
 * the gallery, keeping only images that can be downloaded and dropping repeated URLs.
 */
internal fun mergeStudioCharacterImages(profile: Media?, gallery: List<Media>): List<Media> {
    val seenUrls = HashSet<String>()
    return (listOfNotNull(profile) + gallery).filter { media ->
        val url = media.usableImageUrl() ?: return@filter false
        seenUrls.add(url)
    }
}

/**
 * Loads every profile image of [character] for the Characters tab in [ProfileImageStudioSheet],
 * with the current profile image first (see [mergeStudioCharacterImages]).
 */
internal suspend fun loadStudioCharacterImagesResult(
    kurozoraKit: KurozoraKit,
    character: Character,
): Result<List<Media>> = when (
    val galleryRes = kurozoraKit.character().getCharacterGallery(
        characterId = character.id,
        limit = STUDIO_CHARACTER_GALLERY_LIMIT,
    )
) {
    is Result.Success -> Result.Success(
        mergeStudioCharacterImages(character.attributes.profile, galleryRes.data.data),
    )
    is Result.Error -> Result.Error(galleryRes.error)
}
