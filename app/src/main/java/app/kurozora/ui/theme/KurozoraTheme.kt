package app.kurozora.ui.theme

import app.kurozora.ui.R
import androidx.annotation.StringRes
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Built-in themes matching `kurozora-android` `ThemeType` and `https://kurozora.app/theme-store`.
 */
enum class ThemeType {
    DEFAULT,
    BLACK,
    DAY,
    GRASS,
    NIGHT,
    SAKURA,
    SKY
}

@Immutable
data class CustomTheme(
    val id: String,
    val name: String,
    val version: String = "1.0",
    val description: String = "Custom theme",
    val tokens: KurozoraColorTokens
)

sealed class ThemeConfig {
    data class BuiltIn(val type: ThemeType) : ThemeConfig()
    data class Custom(val theme: CustomTheme) : ThemeConfig()
}

/**
 * Reactive theme controller matching `kurozora-android` `ThemeController`.
 */
object ThemeController {
    var currentConfig: ThemeConfig by mutableStateOf(ThemeConfig.BuiltIn(ThemeType.DEFAULT))
        private set

    val currentTokens: KurozoraColorTokens
        get() = tokensFromConfig(currentConfig)

    fun setTheme(type: ThemeType) {
        currentConfig = ThemeConfig.BuiltIn(type)
    }

    fun setTheme(config: ThemeConfig) {
        currentConfig = config
    }

    fun setThemeByTokens(tokens: KurozoraColorTokens) {
        val builtIn = when (tokens.id) {
            "kurozora", "default" -> ThemeType.DEFAULT
            "black" -> ThemeType.BLACK
            "day" -> ThemeType.DAY
            "grass" -> ThemeType.GRASS
            "night" -> ThemeType.NIGHT
            "sakura" -> ThemeType.SAKURA
            "sky" -> ThemeType.SKY
            else -> null
        }
        currentConfig = if (builtIn != null) {
            ThemeConfig.BuiltIn(builtIn)
        } else {
            ThemeConfig.Custom(CustomTheme(tokens.id, tokens.name, "1.0", tokens.description, tokens))
        }
    }
}

fun tokensFromConfig(config: ThemeConfig): KurozoraColorTokens = when (config) {
    is ThemeConfig.BuiltIn -> when (config.type) {
        ThemeType.DEFAULT -> KurozoraThemes.KurozoraDefault
        ThemeType.BLACK -> KurozoraThemes.BlackOLED
        ThemeType.DAY -> KurozoraThemes.DayLight
        ThemeType.GRASS -> KurozoraThemes.Grass
        ThemeType.NIGHT -> KurozoraThemes.NightDark
        ThemeType.SAKURA -> KurozoraThemes.Sakura
        ThemeType.SKY -> KurozoraThemes.Sky
    }
    is ThemeConfig.Custom -> config.theme.tokens
}

fun colorSchemeFromConfig(config: ThemeConfig): ColorScheme {
    val tokens = tokensFromConfig(config)
    return if (tokens.isLight) {
        lightColorScheme(
            primary = tokens.tint,
            onPrimary = tokens.btnTintedText,
            background = tokens.bgPrimary,
            onBackground = tokens.textPrimary,
            surface = tokens.bgSecondary,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.bgTertiary,
            onSurfaceVariant = tokens.textSecondary,
            tertiaryContainer = tokens.bgTinted,
            outline = tokens.borderPrimary
        )
    } else {
        darkColorScheme(
            primary = tokens.tint,
            onPrimary = tokens.btnTintedText,
            background = tokens.bgPrimary,
            onBackground = tokens.textPrimary,
            surface = tokens.bgSecondary,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.bgTertiary,
            onSurfaceVariant = tokens.textSecondary,
            tertiaryContainer = tokens.bgTinted,
            outline = tokens.borderPrimary
        )
    }
}

/**
 * Exact Color & Visual Token Mapping from `https://kurozora.app/build/assets/app-YCF8Xfmf.css`
 * and `/theme-store` (see `design-reference/kurozora-website/DESIGN-SYSTEM.md`).
 *
 * CSS Custom Properties observed on `:root` and `.app-theme`:
 * --tint-color: #ff9300
 * --bg-primary-color: #353a50
 * --bg-secondary-color: #454f63
 * --bg-tertiary-color: #667286
 * --border-color: #afafaf26 (15% alpha of #afafaf)
 * --bg-blur-color: #353a50bf (75% alpha of #353a50)
 * --bg-tint-color: #3e435f
 * --btn-tinted-text-color: #eee
 * --primary-text-color: #eee
 * --secondary-text-color: #afafaf
 * --primary-separator-color: #c6c5c5
 * --secondary-separator-color: #5a5d6d
 * --nav-tint: #0003 (20% black)
 */
@Immutable
data class KurozoraColorTokens(
    val id: String,
    val name: String,
    val description: String,
    val isLight: Boolean,
    val isPremium: Boolean,
    val tint: Color,
    val tintHover800: Color,
    val bgPrimary: Color,
    val bgSecondary: Color,
    val bgTertiary: Color,
    val bgTinted: Color,
    val bgBlur: Color,
    val navTint: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val btnTintedText: Color,
    val borderPrimary: Color,
    val primarySeparator: Color,
    val secondarySeparator: Color,
    val modalScrim: Color = Color(0xBF000000),      // bg-black opacity-75
    val promptScrim: Color = Color(0x66000000),     // bg-black/40
    val iconFrameBorder: Color = Color(0x33000000), // border-black/20
    val musicFallbackBg: Color = Color(0xFFA660B2), // listen-CrFxoBvA.js #A660B2
    val dangerRed: Color = Color(0xFFEF4444),       // hover:bg-red-500 / red-600
    val successGreen: Color = Color(0xFF22C55E),    // Online / Currently Airing badge
    val kotodamaPresent: Color = Color(0xFFA550CC), // .kotodama-tile-present
    /** Localized description for built-in themes; `0` means use [description] as is. */
    @param:StringRes val descriptionRes: Int = 0,
)

object KurozoraThemes {
    val KurozoraDefault = KurozoraColorTokens(
        id = "kurozora",
        name = "Kurozora",
        description = "",
        descriptionRes = R.string.theme_desc_kurozora,
        isLight = false,
        isPremium = false,
        tint = Color(0xFFFF9300),
        tintHover800 = Color(0xFFD97E0D),
        bgPrimary = Color(0xFF353A50),
        bgSecondary = Color(0xFF454F63),
        bgTertiary = Color(0xFF667286),
        bgTinted = Color(0xFF3E435F),
        bgBlur = Color(0xBF353A50),
        navTint = Color(0x33000000),
        textPrimary = Color(0xFFEEEEEE),
        textSecondary = Color(0xFFAFAFAF),
        btnTintedText = Color(0xFFEEEEEE),
        borderPrimary = Color(0x26AFAFAF),
        primarySeparator = Color(0xFFC6C5C5),
        secondarySeparator = Color(0xFF5A5D6D)
    )

    val DayLight = KurozoraColorTokens(
        id = "day",
        name = "Day",
        description = "",
        descriptionRes = R.string.theme_desc_day,
        isLight = true,
        isPremium = false,
        tint = Color(0xFFFF9300),
        tintHover800 = Color(0xFFD97E0D),
        bgPrimary = Color(0xFFF5F6FA),
        bgSecondary = Color(0xFFFFFFFF),
        bgTertiary = Color(0xFFE5E7EB),
        bgTinted = Color(0xFFFFF4E5),
        bgBlur = Color(0xD9F5F6FA),
        navTint = Color(0x0D000000),
        textPrimary = Color(0xFF1F2430),
        textSecondary = Color(0xFF6B7280),
        btnTintedText = Color(0xFFFFFFFF),
        borderPrimary = Color(0x266B7280),
        primarySeparator = Color(0xFFD1D5DB),
        secondarySeparator = Color(0xFFE5E7EB)
    )

    val NightDark = KurozoraColorTokens(
        id = "night",
        name = "Night",
        description = "",
        descriptionRes = R.string.theme_desc_night,
        isLight = false,
        isPremium = false,
        tint = Color(0xFFFF9300),
        tintHover800 = Color(0xFFD97E0D),
        bgPrimary = Color(0xFF12131A),
        bgSecondary = Color(0xFF1E202B),
        bgTertiary = Color(0xFF2D3142),
        bgTinted = Color(0xFF1A1D29),
        bgBlur = Color(0xBF12131A),
        navTint = Color(0x33000000),
        textPrimary = Color(0xFFF3F4F6),
        textSecondary = Color(0xFF9CA3AF),
        btnTintedText = Color(0xFFEEEEEE),
        borderPrimary = Color(0x269CA3AF),
        primarySeparator = Color(0xFF4B5563),
        secondarySeparator = Color(0xFF374151)
    )

    val BlackOLED = KurozoraColorTokens(
        id = "black",
        name = "Black",
        description = "",
        descriptionRes = R.string.theme_desc_oled,
        isLight = false,
        isPremium = true,
        tint = Color(0xFFFF9300),
        tintHover800 = Color(0xFFD97E0D),
        bgPrimary = Color(0xFF000000),
        bgSecondary = Color(0xFF121212),
        bgTertiary = Color(0xFF1F1F1F),
        bgTinted = Color(0xFF181818),
        bgBlur = Color(0xBF000000),
        navTint = Color(0x4D000000),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFF9E9E9E),
        btnTintedText = Color(0xFFFFFFFF),
        borderPrimary = Color(0x269E9E9E),
        primarySeparator = Color(0xFF424242),
        secondarySeparator = Color(0xFF2C2C2C)
    )

    val Grass = KurozoraColorTokens(
        id = "grass",
        name = "Grass",
        description = "",
        descriptionRes = R.string.theme_desc_grass,
        isLight = false,
        isPremium = true,
        tint = Color(0xFF34D399),
        tintHover800 = Color(0xFF10B981),
        bgPrimary = Color(0xFF1C2E26),
        bgSecondary = Color(0xFF263E34),
        bgTertiary = Color(0xFF365648),
        bgTinted = Color(0xFF22382F),
        bgBlur = Color(0xBF1C2E26),
        navTint = Color(0x33000000),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFFA7F3D0),
        btnTintedText = Color(0xFF064E3B),
        borderPrimary = Color(0x26A7F3D0),
        primarySeparator = Color(0xFF6EE7B7),
        secondarySeparator = Color(0xFF047857)
    )

    val Sky = KurozoraColorTokens(
        id = "sky",
        name = "Sky",
        description = "",
        descriptionRes = R.string.theme_desc_sky,
        isLight = false,
        isPremium = true,
        tint = Color(0xFF38BDF8),
        tintHover800 = Color(0xFF0284C7),
        bgPrimary = Color(0xFF1A283B),
        bgSecondary = Color(0xFF243750),
        bgTertiary = Color(0xFF354F70),
        bgTinted = Color(0xFF1F3047),
        bgBlur = Color(0xBF1A283B),
        navTint = Color(0x33000000),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFFBAE6FD),
        btnTintedText = Color(0xFF0C4A6E),
        borderPrimary = Color(0x26BAE6FD),
        primarySeparator = Color(0xFF7DD3FC),
        secondarySeparator = Color(0xFF0369A1)
    )

    val Sakura = KurozoraColorTokens(
        id = "sakura",
        name = "Sakura",
        description = "",
        descriptionRes = R.string.theme_desc_sakura,
        isLight = false,
        isPremium = true,
        tint = Color(0xFFF472B6),
        tintHover800 = Color(0xFFDB2777),
        bgPrimary = Color(0xFF311F2D),
        bgSecondary = Color(0xFF442B3E),
        bgTertiary = Color(0xFF5E3C56),
        bgTinted = Color(0xFF3B2536),
        bgBlur = Color(0xBF311F2D),
        navTint = Color(0x33000000),
        textPrimary = Color(0xFFFDF2F8),
        textSecondary = Color(0xFFFBCFE8),
        btnTintedText = Color(0xFF500724),
        borderPrimary = Color(0x26FBCFE8),
        primarySeparator = Color(0xFFF9A8D4),
        secondarySeparator = Color(0xFF9D174D)
    )

    val AllPresetThemes = listOf(
        KurozoraDefault,
        DayLight,
        NightDark,
        BlackOLED,
        Grass,
        Sky,
        Sakura
    )
}

/**
 * Spacing, Radii, and Breakpoint Geometry extracted from `app.css`
 */
object KurozoraDimens {
    val SidebarWidth: Dp = 288.dp          // --sidebar-width: 18rem
    val SidebarFloatingWidth: Dp = 280.dp  // calc(18rem - 0.5rem)
    val SidebarGutter: Dp = 16.dp          // --sidebar-gutter: 1rem
    val TopBarHeight: Dp = 48.dp           // h-12 (3rem)
    val PagePaddingHorizontal: Dp = 16.dp  // pl-4 pr-4
    val SectionTopPadding: Dp = 16.dp      // pt-4
    val SectionBottomPadding: Dp = 32.dp   // pb-8

    // Lockup Card widths at >= 640px (sm)
    val LockupMediaWidth: Dp = 320.dp      // .lockup-media: 20rem
    val LockupPosterWidth: Dp = 200.dp     // vertical poster card width
    val LockupBannerWidth: Dp = 320.dp     // .lockup-banner: 20rem
    val LockupMusicWidth: Dp = 256.dp      // .lockup-music: 16rem
    val LockupCastWidth: Dp = 340.dp       // .lockup-cast: 24rem
    val LockupProfileWidth: Dp = 112.dp    // .lockup-profile: 7rem
    val LockupProfileWideWidth: Dp = 240.dp// .lockup-profile-wide: 15rem

    // Radii
    val ShapeMd = RoundedCornerShape(6.dp)   // rounded-md (.375rem)
    val ShapeLg = RoundedCornerShape(8.dp)   // rounded-lg (.5rem)
    val ShapeXl = RoundedCornerShape(12.dp)  // rounded-xl (.75rem)
    val Shape2Xl = RoundedCornerShape(16.dp) // rounded-2xl (1rem)
    val Shape3Xl = RoundedCornerShape(24.dp) // rounded-3xl (1.5rem)
    val ShapeBottomSheet = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp) // rounded-b-2xl
    val ShapeSquircle26 = RoundedCornerShape(percent = 26) // #app-icon border-radius: 26%
    val ShapeFull = RoundedCornerShape(percent = 50)       // rounded-full

    // Breakpoints matching @media (width >= 640px | 768px | 1024px | 1280px | 1536px)
    val BreakpointSm: Dp = 640.dp
    val BreakpointMd: Dp = 768.dp
    val BreakpointLg: Dp = 1024.dp
    val BreakpointXl: Dp = 1280.dp
    val Breakpoint2Xl: Dp = 1536.dp
}

val KurozoraTypography = Typography(
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 28.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

val LocalKurozoraColors = staticCompositionLocalOf { KurozoraThemes.KurozoraDefault }

object KurozoraTheme {
    val colors: KurozoraColorTokens
        @Composable
        get() = LocalKurozoraColors.current
}

@Composable
fun KurozoraTheme(
    tokens: KurozoraColorTokens = ThemeController.currentTokens,
    content: @Composable () -> Unit
) {
    val colorScheme = if (tokens.isLight) {
        lightColorScheme(
            primary = tokens.tint,
            onPrimary = tokens.btnTintedText,
            background = tokens.bgPrimary,
            onBackground = tokens.textPrimary,
            surface = tokens.bgSecondary,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.bgTertiary,
            onSurfaceVariant = tokens.textSecondary,
            tertiaryContainer = tokens.bgTinted,
            outline = tokens.borderPrimary
        )
    } else {
        darkColorScheme(
            primary = tokens.tint,
            onPrimary = tokens.btnTintedText,
            background = tokens.bgPrimary,
            onBackground = tokens.textPrimary,
            surface = tokens.bgSecondary,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.bgTertiary,
            onSurfaceVariant = tokens.textSecondary,
            tertiaryContainer = tokens.bgTinted,
            outline = tokens.borderPrimary
        )
    }

    CompositionLocalProvider(LocalKurozoraColors provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KurozoraTypography,
            content = content
        )
    }
}

/**
 * Returns `true` when [backgroundColor] is bright enough (`luminance > 0.5f`) that Android system
 * status/navigation bar icons should render in dark mode (`isAppearanceLightStatusBars = true`).
 */
fun shouldUseLightSystemBarIcons(backgroundColor: Color): Boolean =
    backgroundColor.luminance() > 0.5f

/**
 * Synchronizes Android system status bar and navigation bar icon contrast with the currently
 * rendered scrim colors (supports Dark themes, Light themes, and active custom status banners).
 */
@Composable
fun KurozoraSystemBarAppearance(
    statusBarColor: Color,
    navigationBarColor: Color,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        val isLightStatusBars = shouldUseLightSystemBarIcons(statusBarColor)
        val isLightNavigationBars = shouldUseLightSystemBarIcons(navigationBarColor)
        SideEffect {
            val window = view.context.findActivityWindow() ?: return@SideEffect
            val controller = WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = isLightStatusBars
            controller.isAppearanceLightNavigationBars = isLightNavigationBars
        }
    }
}

private tailrec fun Context.findActivityWindow(): Window? = when (this) {
    is Activity -> window
    is ContextWrapper -> baseContext.findActivityWindow()
    else -> null
}
