package app.kurozora.ui.screens.profile.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.LocalTopBannerState
import app.kurozora.ui.components.cards.AppThemeCard
import app.kurozora.ui.components.rememberKurozoraHaptics
import app.kurozora.ui.components.themeStoreGridColumns
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraColorTokens
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.KurozoraThemes
import app.kurozora.ui.theme.LocalKurozoraColors
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

/**
 * `ThemeStoreScreen` (`/theme-store`) and `ThemeStoreCreateScreen` (`/theme-store/create`)
 * wired to live `KurozoraKit.themeStore()`, responsive multi-column grid layout,
 * and the interactive Custom Theme Studio with HSV color picker & `.kztheme` export.
 */
@Composable
fun ThemeStoreScreen(
    appState: KurozoraAppState,
    viewModel: SettingsViewModel = kurozoraViewModel(),
) {
    LaunchedEffect(Unit) {
        viewModel.fetchThemeStore()
    }

    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val locale = currentAppLocale()
    val state by viewModel.state.collectAsState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = themeStoreGridColumns(maxWidth.value)

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 80.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "theme_store_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_theme_store),
                            color = colors.textPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.theme_store_subtitle),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable {
                                haptics.tap()
                                appState.navigate("/theme-store/create")
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.theme_store_create),
                            color = colors.btnTintedText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (state.isLoadingThemeStore && state.storeThemes.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "theme_store_loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = colors.tint,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.theme_store_loading),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else if (state.themeStoreError != null && state.storeThemes.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "theme_store_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeXl)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = state.themeStoreError ?: stringResource(R.string.error_unknown),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                        )
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { viewModel.fetchThemeStore(forceRefresh = true) }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_retry).uppercase(locale),
                                color = colors.btnTintedText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else if (state.storeThemes.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "theme_store_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.theme_store_empty),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = state.storeThemes,
                    key = { index, theme -> "${theme.id}_$index" },
                ) { _, appTheme ->
                    val tokens = state.storeThemeTokensById[appTheme.id]
                        ?: viewModel.deriveTokensForStoreTheme(appTheme)
                    val isCurrent = appState.currentTheme.id == tokens.id
                    AppThemeCard(
                        theme = tokens,
                        isActive = isCurrent,
                        version = appTheme.attributes.version,
                        downloadCount = appTheme.attributes.downloadCount,
                        screenshotUrls = appTheme.attributes.screenshots.map { it.url },
                        isApplying = state.downloadingThemeId == appTheme.id,
                        onSelect = {
                            haptics.confirm()
                            viewModel.applyStoreTheme(appTheme) { appliedTokens ->
                                appState.selectTheme(appliedTokens, showPremiumPrompt = false)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }, key = "theme_store_footer") {
                KurozoraGlobalFooter(
                    onNavigate = { appState.navigate(it) },
                    onExternalLink = { title, url ->
                        if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                            appState.presentAlert("Unable to Open $title", "No app was found to open:\n$url")
                        }
                    },
                )
            }
        }
    }
}

private data class ThemeColorRoleSpec(
    val slotKey: String,
    val label: String,
    val color: Color,
    val pairedColor: Color,
)

private val QuickColorSwatches = listOf(
    Color(0xFFFF9300),
    Color(0xFFFF5A5F),
    Color(0xFFF472B6),
    Color(0xFF8B5CF6),
    Color(0xFF3B82F6),
    Color(0xFF38BDF8),
    Color(0xFF34D399),
    Color(0xFFF59E0B),
    Color(0xFF353A50),
    Color(0xFF12131A),
    Color(0xFF000000),
    Color(0xFFF5F6FA),
)

@Composable
fun ThemeStoreCreateScreen(
    appState: KurozoraAppState,
    viewModel: SettingsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val clipboardManager = LocalClipboardManager.current
    val topBannerState = LocalTopBannerState.current
    val state by viewModel.state.collectAsState()
    val customTokens = appState.customThemeTokens
    val copiedBannerText = stringResource(R.string.theme_create_copied_banner)

    LaunchedEffect(Unit) {
        if (customTokens.name.isNotBlank() && state.themeNameInput != customTokens.name) {
            viewModel.updateThemeNameInput(customTokens.name)
        }
    }

    val colorRoles = listOf(
        ThemeColorRoleSpec(
            slotKey = "tint",
            label = stringResource(R.string.theme_role_tint),
            color = customTokens.tint,
            pairedColor = customTokens.btnTintedText,
        ),
        ThemeColorRoleSpec(
            slotKey = "bgPrimary",
            label = stringResource(R.string.theme_role_bg_primary),
            color = customTokens.bgPrimary,
            pairedColor = customTokens.textPrimary,
        ),
        ThemeColorRoleSpec(
            slotKey = "bgSecondary",
            label = stringResource(R.string.theme_role_bg_secondary),
            color = customTokens.bgSecondary,
            pairedColor = customTokens.textPrimary,
        ),
        ThemeColorRoleSpec(
            slotKey = "bgTertiary",
            label = stringResource(R.string.theme_role_bg_tertiary),
            color = customTokens.bgTertiary,
            pairedColor = customTokens.textPrimary,
        ),
        ThemeColorRoleSpec(
            slotKey = "textPrimary",
            label = stringResource(R.string.theme_role_text_primary),
            color = customTokens.textPrimary,
            pairedColor = customTokens.bgPrimary,
        ),
        ThemeColorRoleSpec(
            slotKey = "textSecondary",
            label = stringResource(R.string.theme_role_text_secondary),
            color = customTokens.textSecondary,
            pairedColor = customTokens.bgSecondary,
        ),
    )

    val quickStartPresets = listOf(
        "Kurozora" to KurozoraThemes.KurozoraDefault,
        "Day" to KurozoraThemes.DayLight,
        "Night" to KurozoraThemes.NightDark,
        "Black OLED" to KurozoraThemes.BlackOLED,
        "Sakura" to KurozoraThemes.Sakura,
        "Sky" to KurozoraThemes.Sky,
        "Grass" to KurozoraThemes.Grass,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.clickable { appState.navigate("/theme-store") },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = colors.tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = stringResource(R.string.settings_theme_store),
                color = colors.tint,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.settings_create_custom_theme),
                color = colors.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.theme_create_subtitle),
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        }

        // 1. Theme Name Input
        OutlinedTextField(
            value = state.themeNameInput,
            onValueChange = { updatedName ->
                viewModel.updateThemeNameInput(updatedName)
                appState.updateCustomThemeName(updatedName)
            },
            label = { Text(stringResource(R.string.theme_create_name_label)) },
            placeholder = { Text(stringResource(R.string.theme_create_name_placeholder)) },
            singleLine = true,
            shape = KurozoraDimens.ShapeXl,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedContainerColor = colors.bgSecondary,
                unfocusedContainerColor = colors.bgSecondary,
                focusedBorderColor = colors.tint,
                unfocusedBorderColor = colors.borderPrimary,
                focusedLabelColor = colors.tint,
                unfocusedLabelColor = colors.textSecondary,
                cursorColor = colors.tint,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // 2. Base Preset Quick-Starts + Dark/Light Switch + Randomize
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.theme_create_presets_title),
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickStartPresets.forEach { (label, preset) ->
                    Row(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                            .clickable {
                                haptics.tap()
                                appState.applyCustomThemeBase(preset)
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(preset.bgPrimary)
                                .border(2.dp, preset.tint, CircleShape),
                        )
                        Text(
                            text = label,
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Dark / Light Segmented Switch
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val darkSelected = !customTokens.isLight
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (darkSelected) colors.tint else Color.Transparent)
                            .clickable {
                                haptics.tap()
                                appState.setCustomThemeLightMode(false)
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DarkMode,
                            contentDescription = null,
                            tint = if (darkSelected) colors.btnTintedText else colors.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.theme_create_mode_dark),
                            color = if (darkSelected) colors.btnTintedText else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (!darkSelected) colors.tint else Color.Transparent)
                            .clickable {
                                haptics.tap()
                                appState.setCustomThemeLightMode(true)
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LightMode,
                            contentDescription = null,
                            tint = if (!darkSelected) colors.btnTintedText else colors.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.theme_create_mode_light),
                            color = if (!darkSelected) colors.btnTintedText else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Randomize Harmony Button
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                        .clickable {
                            haptics.confirm()
                            val randomTheme = generateHarmoniousRandomTheme(
                                isLight = customTokens.isLight,
                                name = customTokens.name,
                            )
                            appState.applyCustomThemeBase(randomTheme)
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shuffle,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.theme_create_randomize),
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        // 3. Rich Live Multi-Surface Preview Card
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.theme_create_preview_title),
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            CustomThemeLivePreviewCard(
                tokens = customTokens,
                onTapSlot = { slot ->
                    haptics.tap()
                    viewModel.setActiveEditingSlot(slot)
                },
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally),
            )
        }

        // 4. 6 Polished Color Role Cards in 2-Column Grid
        Text(
            text = stringResource(R.string.theme_create_tokens_title),
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            colorRoles.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { role ->
                        ColorRoleCard(
                            role = role,
                            onClick = {
                                haptics.tap()
                                viewModel.setActiveEditingSlot(role.slotKey)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // 5. Action Row: Copy .kztheme, Share .kztheme, Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.tint)
                    .clickable {
                        haptics.confirm()
                        val exported = appState.exportCustomThemeKzJson()
                        clipboardManager.setText(AnnotatedString(exported))
                        topBannerState?.showSuccess(copiedBannerText, duration = 2.seconds)
                    }
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = colors.btnTintedText,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.theme_create_copy_json),
                    color = colors.btnTintedText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                    .clickable {
                        haptics.tap()
                        val exported = appState.exportCustomThemeKzJson()
                        val shareTitle = "${customTokens.name.ifBlank { "Custom Theme" }}.kztheme"
                        if (!ExternalLinkUtils.shareText(context, shareTitle, exported)) {
                            clipboardManager.setText(AnnotatedString(exported))
                            topBannerState?.showSuccess(copiedBannerText, duration = 2.seconds)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.theme_create_share_json),
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                    .clickable {
                        haptics.tap()
                        appState.resetCustomTheme()
                        viewModel.updateThemeNameInput("Custom Theme")
                    }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = stringResource(R.string.theme_create_reset_short),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.theme_create_reset_short),
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }

        state.activeEditingSlot?.let { slotKey ->
            val roleSpec = colorRoles.firstOrNull { it.slotKey == slotKey }
            IroColorPickerModal(
                slotTitle = roleSpec?.label ?: slotKey,
                initialColor = roleSpec?.color ?: customTokens.tint,
                comparisonColor = roleSpec?.pairedColor ?: customTokens.bgPrimary,
                onColorChanged = { newColor ->
                    appState.updateCustomThemeColor(slotKey, newColor)
                },
                onDismiss = { viewModel.setActiveEditingSlot(null) },
            )
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { title, url ->
                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                    appState.presentAlert("Unable to Open $title", "No app was found to open:\n$url")
                }
            },
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}

@Composable
private fun CustomThemeLivePreviewCard(
    tokens: KurozoraColorTokens,
    onTapSlot: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(KurozoraDimens.Shape2Xl)
            .background(tokens.bgPrimary)
            .border(1.5.dp, tokens.borderPrimary, KurozoraDimens.Shape2Xl)
            .clickable { onTapSlot("bgPrimary") }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Mini App Chrome Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(tokens.tint)
                        .clickable { onTapSlot("tint") },
                )
                Text(
                    text = tokens.name.ifBlank { "Kurozora" },
                    color = tokens.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onTapSlot("textPrimary") },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(tokens.bgTertiary)
                        .clickable { onTapSlot("bgTertiary") },
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(tokens.tint)
                        .border(1.5.dp, tokens.borderPrimary, CircleShape)
                        .clickable { onTapSlot("tint") },
                )
            }
        }

        // Realistic Mini Anime Card on Secondary Surface
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(tokens.bgSecondary)
                .border(1.dp, tokens.borderPrimary, KurozoraDimens.ShapeXl)
                .clickable { onTapSlot("bgSecondary") }
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Mini Poster Placeholder + Star Badge
            Box(
                modifier = Modifier
                    .width(62.dp)
                    .height(88.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                tokens.tint.copy(alpha = 0.40f),
                                tokens.bgTertiary,
                            ),
                        ),
                    )
                    .border(1.dp, tokens.borderPrimary, KurozoraDimens.ShapeLg)
                    .clickable { onTapSlot("bgTertiary") },
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(tokens.bgPrimary.copy(alpha = 0.85f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = tokens.tint,
                        modifier = Modifier.size(10.dp),
                    )
                    Text(
                        text = "9.2",
                        color = tokens.textPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "Kurozora Chronicles",
                    color = tokens.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onTapSlot("textPrimary") },
                )
                Text(
                    text = stringResource(R.string.theme_create_preview_meta),
                    color = tokens.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onTapSlot("textSecondary") },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(tokens.tint)
                        .clickable { onTapSlot("tint") }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.theme_create_preview_watching),
                        color = tokens.btnTintedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Secondary Surface Stats / Chips Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Action", "Adventure", "Fantasy").forEach { chip ->
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(tokens.bgTertiary)
                        .clickable { onTapSlot("bgTertiary") }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = chip,
                        color = tokens.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        // Mini Bottom Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.ShapeXl)
                .background(tokens.bgSecondary)
                .border(1.dp, tokens.borderPrimary, KurozoraDimens.ShapeXl)
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val navItems = listOf(
                Icons.Outlined.Explore to stringResource(R.string.nav_explore),
                Icons.Outlined.BookmarkBorder to stringResource(R.string.nav_library),
                Icons.Outlined.Search to stringResource(R.string.action_search),
                Icons.Outlined.DynamicFeed to stringResource(R.string.nav_feed),
                Icons.Outlined.CalendarMonth to stringResource(R.string.nav_schedule),
            )
            navItems.forEachIndexed { idx, (icon, label) ->
                val isSelected = idx == 0
                val tintColor = if (isSelected) tokens.tint else tokens.textSecondary
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.clickable {
                        onTapSlot(if (isSelected) "tint" else "textSecondary")
                    },
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tintColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = label,
                        color = tintColor,
                        fontSize = 9.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorRoleCard(
    role: ThemeColorRoleSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val ratio = wcagContrastRatio(role.color, role.pairedColor)

    Column(
        modifier = modifier
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .clickable { onClick() }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(role.color)
                    .border(2.dp, colors.borderPrimary, CircleShape),
            )
            WcagContrastBadge(ratio = ratio)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = role.label,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = colorToHex(role.color),
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun WcagContrastBadge(ratio: Float) {
    val locale = currentAppLocale()
    val formatted = String.format(locale, "%.1f", ratio)
    val (bgColor, textColor, label) = when {
        ratio >= 7.0f -> Triple(
            Color(0xFF22C55E).copy(alpha = 0.18f),
            Color(0xFF22C55E),
            stringResource(R.string.theme_contrast_aaa, formatted),
        )
        ratio >= 4.5f -> Triple(
            Color(0xFF38BDF8).copy(alpha = 0.18f),
            Color(0xFF38BDF8),
            stringResource(R.string.theme_contrast_aa, formatted),
        )
        else -> Triple(
            Color(0xFFF59E0B).copy(alpha = 0.20f),
            Color(0xFFF59E0B),
            stringResource(R.string.theme_contrast_low, formatted),
        )
    }
    Box(
        modifier = Modifier
            .clip(KurozoraDimens.ShapeMd)
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun IroColorPickerModal(
    slotTitle: String,
    initialColor: Color,
    comparisonColor: Color,
    onColorChanged: (Color) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val initialHsv = remember(initialColor) { colorToHsv(initialColor) }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialColor) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialColor) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(initialColor) { mutableStateOf(colorToHex(initialColor)) }

    val currentHue by rememberUpdatedState(hue)
    val previewColor = Color.hsv(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    val contrastRatio = wcagContrastRatio(previewColor, comparisonColor)

    fun applyHsv(h: Float, s: Float, v: Float) {
        val clampedH = h.coerceIn(0f, 360f)
        val clampedS = s.coerceIn(0f, 1f)
        val clampedV = v.coerceIn(0f, 1f)
        hue = clampedH
        saturation = clampedS
        value = clampedV
        val nextColor = Color.hsv(clampedH, clampedS, clampedV)
        hexInput = colorToHex(nextColor)
        onColorChanged(nextColor)
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(KurozoraDimens.Shape2Xl)
                .background(colors.bgPrimary)
                .border(1.dp, colors.borderPrimary, KurozoraDimens.Shape2Xl)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = slotTitle,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.theme_picker_close),
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable { onDismiss() },
                )
            }

            // Live Preview Pill + WCAG Contrast Ratio
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeXl)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.theme_picker_contrast_label),
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = colorToHex(previewColor),
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                WcagContrastBadge(ratio = contrastRatio)
            }

            // Interactive 2D HSV Saturation-Value Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(KurozoraDimens.ShapeXl)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val s = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = (1f - offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                applyHsv(currentHue, s, v)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val pos = change.position
                                val s = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = (1f - pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                applyHsv(currentHue, s, v)
                            }
                        },
                ) {
                    val pureHue = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHue)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

                    val thumbX = (saturation.coerceIn(0f, 1f) * size.width)
                    val thumbY = ((1f - value.coerceIn(0f, 1f)) * size.height)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.55f),
                        radius = 11.dp.toPx(),
                        center = Offset(thumbX, thumbY),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 9.dp.toPx(),
                        center = Offset(thumbX, thumbY),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }

            // Interactive Hue Rainbow Slider (0..360°)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.theme_picker_hue),
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${hue.toInt()}°",
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(KurozoraDimens.ShapeFull)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFFFF0000),
                                        Color(0xFFFFFF00),
                                        Color(0xFF00FF00),
                                        Color(0xFF00FFFF),
                                        Color(0xFF0000FF),
                                        Color(0xFFFF00FF),
                                        Color(0xFFFF0000),
                                    ),
                                ),
                            ),
                    )
                    Slider(
                        value = hue,
                        onValueChange = { nextHue -> applyHsv(nextHue, saturation, value) },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f),
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Editable #RRGGBB HEX Input
            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase(Locale.US).filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
                    hexInput = cleaned
                    parseHexRgb(cleaned)?.let { parsed ->
                        val hsv = colorToHsv(parsed)
                        hue = hsv[0]
                        saturation = hsv[1]
                        value = hsv[2]
                        onColorChanged(parsed)
                    }
                },
                label = { Text(stringResource(R.string.theme_picker_hex)) },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                ),
                shape = KurozoraDimens.ShapeLg,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedContainerColor = colors.bgSecondary,
                    unfocusedContainerColor = colors.bgSecondary,
                    focusedBorderColor = colors.tint,
                    unfocusedBorderColor = colors.borderPrimary,
                    focusedLabelColor = colors.tint,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.tint,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // 12 Curated Quick Color Swatches
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.theme_picker_swatches),
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                QuickColorSwatches.chunked(6).forEach { rowSwatches ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        rowSwatches.forEach { swatch ->
                            val isSelected = colorToHex(swatch) == colorToHex(previewColor)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) colors.tint else colors.borderPrimary,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        val hsv = colorToHsv(swatch)
                                        applyHsv(hsv[0], hsv[1], hsv[2])
                                    },
                            )
                        }
                    }
                }
            }

            // Footer Done Button
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.tint)
                        .clickable { onDismiss() }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = stringResource(R.string.theme_picker_done),
                        color = colors.btnTintedText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private fun generateHarmoniousRandomTheme(
    isLight: Boolean,
    name: String,
): KurozoraColorTokens {
    val hue = Random.nextFloat() * 360f
    val tint = Color.hsv(hue, 0.72f + Random.nextFloat() * 0.22f, if (isLight) 0.78f else 0.96f)
    val base = if (isLight) {
        KurozoraThemes.DayLight.copy(
            bgPrimary = Color.hsv(hue, 0.06f, 0.97f),
            bgSecondary = Color.White,
            bgTertiary = Color.hsv(hue, 0.09f, 0.91f),
            textPrimary = Color(0xFF1A1F2B),
            textSecondary = Color(0xFF64748B),
        )
    } else {
        KurozoraThemes.KurozoraDefault.copy(
            bgPrimary = Color.hsv(hue, 0.26f, 0.16f),
            bgSecondary = Color.hsv(hue, 0.24f, 0.23f),
            bgTertiary = Color.hsv(hue, 0.22f, 0.31f),
            textPrimary = Color(0xFFF3F4F6),
            textSecondary = Color(0xFFAEB7C6),
        )
    }
    return base.copy(
        id = "custom",
        name = name.ifBlank { "Custom Theme" },
        tint = tint,
    )
}

private fun wcagContrastRatio(a: Color, b: Color): Float {
    val l1 = max(a.luminance(), b.luminance())
    val l2 = min(a.luminance(), b.luminance())
    return (l1 + 0.05f) / (l2 + 0.05f)
}

private fun colorToHsv(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC

    val h = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }

    val s = if (maxC == 0f) 0f else delta / maxC
    val v = maxC
    return floatArrayOf(h, s, v)
}

private fun parseHexRgb(raw: String): Color? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

private fun colorToHex(c: Color): String {
    val r = (c.red * 255f).toInt().coerceIn(0, 255)
    val g = (c.green * 255f).toInt().coerceIn(0, 255)
    val b = (c.blue * 255f).toInt().coerceIn(0, 255)
    return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
}
