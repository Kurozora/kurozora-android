package app.kurozora.ui.components.media

import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.kurozora.core.media.ProfileImageProcessor
import app.kurozora.core.ml.ProfanityFilter
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.focalPointAlignment
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kurozorakit.core.KurozoraKit
import kurozorakit.data.models.character.Character
import kurozorakit.data.models.media.Media
import kurozorakit.shared.Result
import java.util.Locale
import kotlin.math.max
import kotlin.random.Random

/**
 * Immutable snapshot rendered by [StudioPreviewCanvas] inside `AnimatedContent`.
 */
private data class StudioPreviewState(
    val text: String,
    val gradient: StudioGradientPreset,
    val fontStyle: MonogramFontStyle,
    val isKaomoji: Boolean,
    val isEmoji: Boolean,
)

private val STUDIO_CREATIVE_TABS: List<StudioSourceTab> = listOf(
    StudioSourceTab.MONOGRAM,
    StudioSourceTab.EMOJI,
    StudioSourceTab.KAOMOJI,
    StudioSourceTab.CHARACTERS,
)

/**
 * Fullscreen native Compose Avatar & Banner Studio with a pinned Discord-style live profile card
 * preview and 4 creative tabs (`MONOGRAM`, `EMOJI`, `KAOMOJI`, `CHARACTERS`) plus a 1-tap gallery
 * picker shortcut in the top bar:
 * - **Monogram**: 1–3 grapheme initials with profanity validation, 4 font styles, gradients, and presets.
 * - **Emoji**: Custom 1–2 grapheme emoji input + 56 curated presets + gradients.
 * - **Kaomoji**: Featured and categorized Japanese emoticons + gradients.
 * - **Characters**: Live Kurozora character search & browsing with focal-point previews. Picking a
 *   character opens its image gallery so any of its profile images can be chosen.
 *
 * Gallery and character selections hand a [Uri] to [onPickPhotoUri] so the caller can
 * transition cleanly into [ImageCropperDialog]. Monogram, Emoji, and Kaomoji renders export directly
 * to JPEG bytes via [onApplyRenderedBytes].
 */
@Composable
fun ProfileImageStudioSheet(
    target: StudioImageTarget,
    kurozoraKit: KurozoraKit?,
    allowAnimatedGif: Boolean,
    initialDisplayName: String,
    currentAvatarUrl: String? = null,
    currentBannerUrl: String? = null,
    usernameHandle: String = "",
    currentAvatarFocalX: Double? = null,
    currentAvatarFocalY: Double? = null,
    currentBannerFocalX: Double? = null,
    currentBannerFocalY: Double? = null,
    onDismiss: () -> Unit,
    onPickPhotoUri: (Uri) -> Unit,
    onApplyRenderedBytes: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val initialMonogram = remember(initialDisplayName) {
        deriveInitialMonogram(initialDisplayName)
    }

    var selectedTab by rememberSaveable { mutableStateOf(StudioSourceTab.MONOGRAM) }
    var selectedGradientIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedFontStyle by rememberSaveable { mutableStateOf(MonogramFontStyle.ROUNDED) }
    var monogramText by rememberSaveable { mutableStateOf(initialMonogram) }
    var lastSafeMonogram by rememberSaveable { mutableStateOf(initialMonogram) }
    var selectedEmoji by rememberSaveable { mutableStateOf(STUDIO_EMOJIS.first()) }
    var customEmojiText by rememberSaveable { mutableStateOf("") }
    var selectedKaomojiCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedKaomoji by rememberSaveable { mutableStateOf(STUDIO_FEATURED_KAOMOJIS.first()) }

    var isBusyExporting by remember { mutableStateOf(false) }
    var exportErrorRes by remember { mutableStateOf<Int?>(null) }

    // Quick gallery picker state & launchers
    var photoPickerErrorRes by remember { mutableStateOf<Int?>(null) }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            photoPickerErrorRes = null
            onPickPhotoUri(uri)
        }
    }

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            photoPickerErrorRes = null
            onPickPhotoUri(uri)
        }
    }

    // Characters tab state
    var characterQuery by rememberSaveable { mutableStateOf("") }
    var characters by remember { mutableStateOf<List<Character>>(emptyList()) }
    var isLoadingCharacters by remember { mutableStateOf(false) }
    var characterLoadFailed by remember { mutableStateOf(false) }
    var characterReloadTick by remember { mutableIntStateOf(0) }
    var lastLoadedQuery by remember { mutableStateOf<String?>(null) }
    var lastLoadedTick by remember { mutableIntStateOf(-1) }
    var downloadingCharacterId by remember { mutableStateOf<String?>(null) }
    var characterDownloadErrorRes by remember { mutableStateOf<Int?>(null) }

    // Character image picker state (second step of the Characters tab)
    var focusedCharacter by remember { mutableStateOf<Character?>(null) }
    var characterImages by remember { mutableStateOf<List<Media>>(emptyList()) }
    var isLoadingCharacterImages by remember { mutableStateOf(false) }
    var characterImagesLoadFailed by remember { mutableStateOf(false) }
    var characterImagesReloadTick by remember { mutableIntStateOf(0) }
    var downloadingCharacterImageUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(focusedCharacter?.id, kurozoraKit, characterImagesReloadTick) {
        val character = focusedCharacter ?: return@LaunchedEffect
        // Show the current profile image right away while the rest of the gallery loads.
        if (characterImages.isEmpty()) {
            characterImages = mergeStudioCharacterImages(character.attributes.profile, emptyList())
        }
        val kit = kurozoraKit ?: return@LaunchedEffect
        isLoadingCharacterImages = true
        characterImagesLoadFailed = false
        when (val result = loadStudioCharacterImagesResult(kurozoraKit = kit, character = character)) {
            is Result.Success -> characterImages = result.data
            is Result.Error -> characterImagesLoadFailed = true
        }
        isLoadingCharacterImages = false
    }

    fun openCharacterImages(character: Character) {
        characterImages = emptyList()
        characterImagesLoadFailed = false
        characterDownloadErrorRes = null
        focusedCharacter = character
    }

    fun closeCharacterImages() {
        focusedCharacter = null
        characterImages = emptyList()
        isLoadingCharacterImages = false
        characterImagesLoadFailed = false
        characterDownloadErrorRes = null
    }

    fun downloadCharacterImage(character: Character, url: String) {
        isBusyExporting = true
        downloadingCharacterId = character.id
        downloadingCharacterImageUrl = url
        characterDownloadErrorRes = null
        coroutineScope.launch {
            val downloaded = try {
                ProfileImageProcessor.downloadRemoteImageToTempUri(
                    context = context,
                    imageUrl = url,
                )
            } catch (e: CancellationException) {
                isBusyExporting = false
                downloadingCharacterId = null
                downloadingCharacterImageUrl = null
                throw e
            } catch (_: Throwable) {
                null
            }
            isBusyExporting = false
            downloadingCharacterId = null
            downloadingCharacterImageUrl = null
            if (downloaded != null) {
                onPickPhotoUri(downloaded.first)
            } else {
                characterDownloadErrorRes = R.string.studio_character_download_error
            }
        }
    }

    LaunchedEffect(selectedTab, characterQuery, kurozoraKit, characterReloadTick) {
        if (selectedTab != StudioSourceTab.CHARACTERS) return@LaunchedEffect
        val kit = kurozoraKit
        if (kit == null) {
            characters = emptyList()
            isLoadingCharacters = false
            characterLoadFailed = false
            return@LaunchedEffect
        }
        val normalizedQuery = characterQuery.trim()
        if (
            normalizedQuery == lastLoadedQuery &&
            characterReloadTick == lastLoadedTick &&
            !characterLoadFailed
        ) {
            return@LaunchedEffect
        }
        if (normalizedQuery.isNotEmpty()) {
            delay(300L)
        }
        isLoadingCharacters = true
        characterLoadFailed = false
        when (val result = searchStudioCharactersResult(kurozoraKit = kit, query = normalizedQuery, limit = 24)) {
            is Result.Success -> {
                characters = result.data
                characterLoadFailed = false
                lastLoadedQuery = normalizedQuery
                lastLoadedTick = characterReloadTick
            }
            is Result.Error -> {
                characterLoadFailed = true
            }
        }
        isLoadingCharacters = false
    }

    // Validation & live preview derivation
    val selectedGradient = STUDIO_GRADIENT_PRESETS.getOrElse(selectedGradientIndex) {
        STUDIO_GRADIENT_PRESETS.first()
    }
    val trimmedMonogram = monogramText.trim()
    val isMonogramBlank = trimmedMonogram.isEmpty()
    val isMonogramProfane = ProfanityFilter.isProfaneMonogram(trimmedMonogram)
    val isMonogramValid = !isMonogramBlank &&
        !isMonogramProfane &&
        ProfanityFilter.countGraphemes(trimmedMonogram) <= ProfanityFilter.MAX_MONOGRAM_LENGTH

    val trimmedCustomEmoji = customEmojiText.trim()
    val isCustomEmojiInvalid = trimmedCustomEmoji.isNotEmpty() &&
        !ProfanityFilter.isValidEmojiInput(trimmedCustomEmoji)
    val isEmojiValid = !isCustomEmojiInvalid && selectedEmoji.isNotBlank()
    val isKaomojiValid = selectedKaomoji.isNotBlank()

    val activeTab = if (selectedTab == StudioSourceTab.PHOTOS) StudioSourceTab.MONOGRAM else selectedTab
    val isRenderTab = activeTab == StudioSourceTab.MONOGRAM ||
        activeTab == StudioSourceTab.EMOJI ||
        activeTab == StudioSourceTab.KAOMOJI

    val previewState = remember(
        activeTab,
        lastSafeMonogram,
        selectedEmoji,
        selectedKaomoji,
        selectedGradient,
        selectedFontStyle,
    ) {
        when (activeTab) {
            StudioSourceTab.EMOJI -> StudioPreviewState(
                text = selectedEmoji,
                gradient = selectedGradient,
                fontStyle = MonogramFontStyle.ROUNDED,
                isKaomoji = false,
                isEmoji = true,
            )
            StudioSourceTab.KAOMOJI -> StudioPreviewState(
                text = selectedKaomoji,
                gradient = selectedGradient,
                fontStyle = MonogramFontStyle.ROUNDED,
                isKaomoji = true,
                isEmoji = false,
            )
            else -> StudioPreviewState(
                text = lastSafeMonogram,
                gradient = selectedGradient,
                fontStyle = selectedFontStyle,
                isKaomoji = false,
                isEmoji = false,
            )
        }
    }

    val canApply = !isBusyExporting && when (activeTab) {
        StudioSourceTab.MONOGRAM -> isMonogramValid
        StudioSourceTab.EMOJI -> isEmojiValid
        StudioSourceTab.KAOMOJI -> isKaomojiValid
        else -> false
    }

    val titleRes = if (target == StudioImageTarget.AVATAR) {
        R.string.studio_avatar_title
    } else {
        R.string.studio_banner_title
    }
    val applyLabelRes = if (target == StudioImageTarget.AVATAR) {
        R.string.studio_apply_avatar
    } else {
        R.string.studio_apply_banner
    }
    val resolvedDisplayName = initialDisplayName.trim().ifEmpty {
        stringResource(R.string.app_name)
    }

    val launchGalleryPicker: () -> Unit = {
        if (!isBusyExporting) {
            photoPickerErrorRes = null
            AndroidAppIconManager.suppressNextBackgroundApply()
            val launchedPrimary = runCatching {
                pickVisualMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }.isSuccess
            if (!launchedPrimary) {
                AndroidAppIconManager.suppressNextBackgroundApply()
                val launchedFallback = runCatching {
                    getContentFallbackLauncher.launch("image/*")
                }.isSuccess
                if (!launchedFallback) {
                    photoPickerErrorRes = R.string.studio_picker_unavailable
                }
            }
        }
    }

    val shuffleActiveStyle: () -> Unit = {
        if (!isBusyExporting && isRenderTab) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            exportErrorRes = null
            selectedGradientIndex = pickDifferentRandomIndex(
                currentIndex = selectedGradientIndex,
                size = STUDIO_GRADIENT_PRESETS.size,
            )
            when (activeTab) {
                StudioSourceTab.MONOGRAM -> {
                    val fontEntries = MonogramFontStyle.entries
                    val nextFontIdx = pickDifferentRandomIndex(
                        currentIndex = selectedFontStyle.ordinal,
                        size = fontEntries.size,
                    )
                    selectedFontStyle = fontEntries[nextFontIdx]
                    val presetCandidates = STUDIO_MONOGRAM_PRESETS.filterNot {
                        it.first.equals(monogramText.trim(), ignoreCase = true)
                    }.ifEmpty { STUDIO_MONOGRAM_PRESETS }
                    val chosen = presetCandidates[Random.nextInt(presetCandidates.size)]
                    monogramText = chosen.first
                    lastSafeMonogram = chosen.first.uppercase(Locale.ROOT)
                }
                StudioSourceTab.EMOJI -> {
                    val emojiCandidates = STUDIO_EMOJIS.filterNot { it == selectedEmoji }
                        .ifEmpty { STUDIO_EMOJIS }
                    selectedEmoji = emojiCandidates[Random.nextInt(emojiCandidates.size)]
                    customEmojiText = ""
                }
                StudioSourceTab.KAOMOJI -> {
                    val pool = if (selectedKaomojiCategoryId == null) {
                        STUDIO_FEATURED_KAOMOJIS
                    } else {
                        STUDIO_KAOMOJI_CATEGORIES
                            .firstOrNull { it.id == selectedKaomojiCategoryId }
                            ?.items
                            ?: STUDIO_FEATURED_KAOMOJIS
                    }
                    val kaomojiCandidates = pool.filterNot { it == selectedKaomoji }
                        .ifEmpty { pool }
                    selectedKaomoji = kaomojiCandidates[Random.nextInt(kaomojiCandidates.size)]
                }
                else -> Unit
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isBusyExporting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = !isBusyExporting,
            dismissOnClickOutside = false,
        ),
    ) {
        // Inside the dialog so it runs before the dialog's own back-press dismissal.
        BackHandler(enabled = focusedCharacter != null && activeTab == StudioSourceTab.CHARACTERS) {
            if (!isBusyExporting) closeCharacterImages()
        }

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 1440.dp)
                .background(colors.bgPrimary)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bgSecondary)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(
                    onClick = { if (!isBusyExporting) onDismiss() },
                    enabled = !isBusyExporting,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.textPrimary.copy(alpha = if (isBusyExporting) 0.45f else 0.9f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Text(
                    text = stringResource(titleRes),
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = launchGalleryPicker,
                        enabled = !isBusyExporting,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = stringResource(R.string.media_sheet_choose_gallery),
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    if (isRenderTab) {
                        Button(
                            onClick = {
                                if (!canApply || isBusyExporting) return@Button
                                isBusyExporting = true
                                exportErrorRes = null
                                val snapshot = previewState
                                coroutineScope.launch {
                                    val bytes = try {
                                        withContext(Dispatchers.Default) {
                                            renderStudioImageToJpegBytes(
                                                target = target,
                                                text = snapshot.text,
                                                gradient = snapshot.gradient,
                                                fontStyle = snapshot.fontStyle,
                                                fontWeight = 700,
                                                isKaomoji = snapshot.isKaomoji,
                                                isEmoji = snapshot.isEmoji,
                                            )
                                        }
                                    } catch (e: CancellationException) {
                                        isBusyExporting = false
                                        throw e
                                    } catch (_: Throwable) {
                                        null
                                    }
                                    isBusyExporting = false
                                    if (bytes == null || bytes.isEmpty()) {
                                        exportErrorRes = R.string.crop_export_error
                                    } else {
                                        onApplyRenderedBytes(bytes)
                                    }
                                }
                            },
                            enabled = canApply,
                            shape = RoundedCornerShape(50.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.tint,
                                contentColor = colors.btnTintedText,
                                disabledContainerColor = colors.tint.copy(alpha = 0.35f),
                                disabledContentColor = colors.btnTintedText.copy(alpha = 0.65f),
                            ),
                        ) {
                            if (isBusyExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = colors.btnTintedText,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.crop_exporting),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            } else {
                                Text(
                                    text = stringResource(applyLabelRes),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.borderPrimary, thickness = 1.dp)

            // 4-Tab Creative Source Strip
            StudioSourceTabStrip(
                selectedTab = activeTab,
                enabled = !isBusyExporting,
                onSelectTab = { tab ->
                    selectedTab = tab
                    exportErrorRes = null
                    photoPickerErrorRes = null
                },
            )

            HorizontalDivider(color = colors.borderPrimary, thickness = 1.dp)

            photoPickerErrorRes?.let { errRes ->
                StudioInlineErrorBanner(
                    message = stringResource(errRes),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            val tabContent: @Composable (Modifier, Boolean) -> Unit = { contentModifier, useAdaptiveGrid ->
                Box(modifier = contentModifier.fillMaxWidth()) {
                    when (activeTab) {
                        StudioSourceTab.CHARACTERS -> {
                            val character = focusedCharacter
                            if (character != null) {
                                CharacterImagesContent(
                                    character = character,
                                    images = characterImages,
                                    useAdaptiveGrid = useAdaptiveGrid,
                                    isLoading = isLoadingCharacterImages,
                                    loadFailed = characterImagesLoadFailed,
                                    downloadingImageUrl = downloadingCharacterImageUrl,
                                    downloadErrorRes = characterDownloadErrorRes,
                                    isBusy = isBusyExporting,
                                    onBack = { if (!isBusyExporting) closeCharacterImages() },
                                    onRetry = {
                                        characterDownloadErrorRes = null
                                        characterImagesReloadTick++
                                    },
                                    onSelectImage = { media ->
                                        if (isBusyExporting) return@CharacterImagesContent
                                        val url = media.usableImageUrl()
                                        if (url.isNullOrBlank()) {
                                            characterDownloadErrorRes = R.string.studio_character_download_error
                                        } else {
                                            downloadCharacterImage(character, url)
                                        }
                                    },
                                )
                            } else {
                                CharactersTabContent(
                                    query = characterQuery,
                                    onQueryChange = { next ->
                                        characterQuery = next
                                        characterDownloadErrorRes = null
                                    },
                                    characters = characters,
                                    useAdaptiveGrid = useAdaptiveGrid,
                                    isLoading = isLoadingCharacters,
                                    loadFailed = characterLoadFailed,
                                    downloadingCharacterId = downloadingCharacterId,
                                    downloadErrorRes = characterDownloadErrorRes,
                                    isBusy = isBusyExporting,
                                    onRetry = {
                                        characterDownloadErrorRes = null
                                        characterReloadTick++
                                    },
                                    onSelectCharacter = { selected ->
                                        if (isBusyExporting) return@CharactersTabContent
                                        if (selected.attributes.profile.usableImageUrl().isNullOrBlank()) {
                                            characterDownloadErrorRes = R.string.studio_character_download_error
                                            return@CharactersTabContent
                                        }
                                        openCharacterImages(selected)
                                    },
                                )
                            }
                        }

                        StudioSourceTab.EMOJI -> {
                            EmojiTabContent(
                                customEmojiText = customEmojiText,
                                isCustomEmojiInvalid = isCustomEmojiInvalid,
                                selectedEmoji = selectedEmoji,
                                selectedGradientIndex = selectedGradientIndex,
                                isBusy = isBusyExporting,
                                onCustomEmojiChange = { raw ->
                                    val clamped = ProfanityFilter.takeGraphemes(
                                        text = raw,
                                        maxCount = ProfanityFilter.MAX_EMOJI_GRAPHEMES,
                                    )
                                    customEmojiText = clamped
                                    val trimmed = clamped.trim()
                                    if (trimmed.isNotEmpty() && ProfanityFilter.isValidEmojiInput(trimmed)) {
                                        selectedEmoji = trimmed
                                    }
                                    exportErrorRes = null
                                },
                                onSelectCuratedEmoji = { emoji ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedEmoji = emoji
                                    customEmojiText = ""
                                    exportErrorRes = null
                                },
                                onSelectGradient = { index ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedGradientIndex = index
                                    exportErrorRes = null
                                },
                            )
                        }

                        StudioSourceTab.KAOMOJI -> {
                            KaomojiTabContent(
                                selectedCategoryId = selectedKaomojiCategoryId,
                                selectedKaomoji = selectedKaomoji,
                                selectedGradientIndex = selectedGradientIndex,
                                isBusy = isBusyExporting,
                                onSelectCategory = { categoryId ->
                                    selectedKaomojiCategoryId = categoryId
                                },
                                onSelectKaomoji = { kaomoji ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedKaomoji = kaomoji
                                    exportErrorRes = null
                                },
                                onSelectGradient = { index ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedGradientIndex = index
                                    exportErrorRes = null
                                },
                            )
                        }

                        StudioSourceTab.MONOGRAM,
                        StudioSourceTab.PHOTOS,
                        -> {
                            MonogramTabContent(
                                monogramText = monogramText,
                                isProfane = isMonogramProfane,
                                selectedFontStyle = selectedFontStyle,
                                selectedGradientIndex = selectedGradientIndex,
                                isBusy = isBusyExporting,
                                onMonogramChange = { raw ->
                                    val clamped = ProfanityFilter.takeGraphemes(
                                        text = raw,
                                        maxCount = ProfanityFilter.MAX_MONOGRAM_LENGTH,
                                    )
                                    monogramText = clamped
                                    val cleaned = clamped.trim()
                                    if (cleaned.isNotEmpty() && !ProfanityFilter.isProfaneMonogram(cleaned)) {
                                        lastSafeMonogram = cleaned.uppercase(Locale.ROOT)
                                    }
                                    exportErrorRes = null
                                },
                                onSelectFontStyle = { style ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedFontStyle = style
                                    exportErrorRes = null
                                },
                                onSelectGradient = { index ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedGradientIndex = index
                                    exportErrorRes = null
                                },
                                onSelectPreset = { initials, gradientIdx ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    monogramText = initials
                                    lastSafeMonogram = initials.uppercase(Locale.ROOT)
                                    selectedGradientIndex = gradientIdx.coerceIn(0, STUDIO_GRADIENT_PRESETS.lastIndex)
                                    exportErrorRes = null
                                },
                            )
                        }
                    }
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val isWideScreen = maxWidth >= 840.dp

                if (isWideScreen && isRenderTab) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize(),
                    ) {
                        tabContent(Modifier.weight(1.1f).fillMaxHeight(), isWideScreen)

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(colors.borderPrimary),
                        )

                        Column(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxHeight()
                                .background(colors.bgSecondary.copy(alpha = 0.35f))
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            StudioLiveProfilePreviewSection(
                                target = target,
                                previewState = previewState,
                                displayName = resolvedDisplayName,
                                usernameHandle = usernameHandle,
                                currentAvatarUrl = currentAvatarUrl,
                                currentBannerUrl = currentBannerUrl,
                                currentAvatarFocalX = currentAvatarFocalX,
                                currentAvatarFocalY = currentAvatarFocalY,
                                currentBannerFocalX = currentBannerFocalX,
                                currentBannerFocalY = currentBannerFocalY,
                                shuffleEnabled = !isBusyExporting,
                                onShuffle = shuffleActiveStyle,
                            )

                            exportErrorRes?.let { errRes ->
                                StudioInlineErrorBanner(
                                    message = stringResource(errRes),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Keep the existing stacked preview on phones and use the full canvas for characters.
                        if (isRenderTab) {
                            StudioLiveProfilePreviewSection(
                                target = target,
                                previewState = previewState,
                                displayName = resolvedDisplayName,
                                usernameHandle = usernameHandle,
                                currentAvatarUrl = currentAvatarUrl,
                                currentBannerUrl = currentBannerUrl,
                                currentAvatarFocalX = currentAvatarFocalX,
                                currentAvatarFocalY = currentAvatarFocalY,
                                currentBannerFocalX = currentBannerFocalX,
                                currentBannerFocalY = currentBannerFocalY,
                                shuffleEnabled = !isBusyExporting,
                                onShuffle = shuffleActiveStyle,
                            )

                            exportErrorRes?.let { errRes ->
                                StudioInlineErrorBanner(
                                    message = stringResource(errRes),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }

                            HorizontalDivider(color = colors.borderPrimary, thickness = 1.dp)
                        }

                        tabContent(Modifier.weight(1f).fillMaxWidth(), isWideScreen)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioLiveProfilePreviewSection(
    target: StudioImageTarget,
    previewState: StudioPreviewState,
    displayName: String,
    usernameHandle: String,
    currentAvatarUrl: String?,
    currentBannerUrl: String?,
    currentAvatarFocalX: Double?,
    currentAvatarFocalY: Double?,
    currentBannerFocalX: Double?,
    currentBannerFocalY: Double?,
    shuffleEnabled: Boolean,
    onShuffle: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val formattedHandle = remember(usernameHandle) {
        val cleaned = usernameHandle.trim().removePrefix("@")
        if (cleaned.isNotEmpty()) "@$cleaned" else ""
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSecondary.copy(alpha = 0.45f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header row: Live Preview label + Shuffle pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.studio_preview_label),
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Surface(
                shape = RoundedCornerShape(50.dp),
                color = colors.bgSecondary,
                border = BorderStroke(1.dp, colors.borderPrimary),
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .clickable(
                        enabled = shuffleEnabled,
                        role = Role.Button,
                        onClick = onShuffle,
                    ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shuffle,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.studio_shuffle),
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        // Discord-style Live Mini Profile Card
        val cardShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .clip(cardShape)
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, cardShape),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top 3:1 Banner slot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    colors.tint.copy(alpha = 0.25f),
                                    colors.bgTertiary.copy(alpha = 0.65f),
                                ),
                            ),
                        ),
                ) {
                    if (target == StudioImageTarget.BANNER) {
                        AnimatedContent(
                            targetState = previewState,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(160)) togetherWith
                                    fadeOut(animationSpec = tween(140))
                            },
                            label = "studioBannerPreview",
                            modifier = Modifier.fillMaxSize(),
                        ) { state ->
                            StudioPreviewCanvas(
                                state = state,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else if (!currentBannerUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = currentBannerUrl,
                            contentDescription = null,
                            alignment = focalPointAlignment(currentBannerFocalX, currentBannerFocalY),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Compact Identity Row beside overlapping avatar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .padding(start = 94.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = displayName,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (formattedHandle.isNotEmpty()) {
                        Text(
                            text = formattedHandle,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Bottom-left Overlapping 64.dp Circular Avatar with 3.dp cutout halo + 14.dp online status dot
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(70.dp)
                        .clip(CircleShape)
                        .background(colors.bgSecondary)
                        .padding(3.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (target == StudioImageTarget.AVATAR) {
                        AnimatedContent(
                            targetState = previewState,
                            transitionSpec = {
                                fadeIn(animationSpec = tween(160)) togetherWith
                                    fadeOut(animationSpec = tween(140))
                            },
                            label = "studioAvatarPreview",
                            modifier = Modifier.fillMaxSize(),
                        ) { state ->
                            StudioPreviewCanvas(
                                state = state,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        KurozoraCircularPortrait(
                            name = displayName,
                            imageUrl = currentAvatarUrl,
                            primaryColor = colors.tint,
                            size = 64.dp,
                            focalX = currentAvatarFocalX,
                            focalY = currentAvatarFocalY,
                        )
                    }
                }

                // 14.dp green online status dot with cutout ring
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(colors.successGreen)
                        .border(2.dp, colors.bgSecondary, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun StudioSourceTabStrip(
    selectedTab: StudioSourceTab,
    enabled: Boolean,
    onSelectTab: (StudioSourceTab) -> Unit,
) {
    val colors = LocalKurozoraColors.current

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSecondary.copy(alpha = 0.72f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(STUDIO_CREATIVE_TABS, key = { it.name }) { tab ->
            val selected = tab == selectedTab
            val labelRes = when (tab) {
                StudioSourceTab.PHOTOS -> R.string.studio_tab_photos
                StudioSourceTab.CHARACTERS -> R.string.studio_tab_characters
                StudioSourceTab.MONOGRAM -> R.string.studio_tab_monogram
                StudioSourceTab.EMOJI -> R.string.studio_tab_emoji
                StudioSourceTab.KAOMOJI -> R.string.studio_tab_kaomoji
            }
            val icon: ImageVector = when (tab) {
                StudioSourceTab.PHOTOS -> Icons.Outlined.PhotoLibrary
                StudioSourceTab.CHARACTERS -> Icons.Default.Face
                StudioSourceTab.MONOGRAM -> Icons.Default.TextFields
                StudioSourceTab.EMOJI -> Icons.Default.EmojiEmotions
                StudioSourceTab.KAOMOJI -> Icons.Default.Mood
            }

            Surface(
                shape = RoundedCornerShape(50.dp),
                color = if (selected) colors.tint else colors.bgPrimary,
                border = if (selected) null else BorderStroke(1.dp, colors.borderPrimary),
                modifier = Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .clickable(enabled = enabled, role = Role.Tab) { onSelectTab(tab) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) colors.btnTintedText else colors.textSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(labelRes),
                        color = if (selected) colors.btnTintedText else colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioPreviewCanvas(
    state: StudioPreviewState,
    modifier: Modifier = Modifier,
) {
    val typeface = remember(state.fontStyle) {
        resolveMonogramTypeface(fontStyle = state.fontStyle, fontWeight = 700)
    }
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
    }

    Canvas(modifier = modifier) {
        // 1. Diagonal gradient background (matches AvatarStudioCatalog export 1:1)
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(state.gradient.startArgb), Color(state.gradient.endArgb)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )

        // 2. Soft upper-left radial sheen (matches AvatarStudioCatalog export 1:1)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x30FFFFFF), Color(0x00FFFFFF)),
                center = Offset(size.width * 0.25f, size.height * 0.20f),
                radius = max(size.width, size.height).coerceAtLeast(1f) * 0.75f,
            ),
        )

        // 3. Fitted centered text matching AvatarStudioCatalog's bitmap renderer
        val displayText = state.text.trim()
        if (displayText.isNotEmpty() && size.width > 0f && size.height > 0f) {
            textPaint.color = state.gradient.textArgb
            textPaint.typeface = typeface
            textPaint.textSize = computeFittedStudioTextSizePx(
                paint = textPaint,
                text = displayText,
                widthPx = size.width,
                heightPx = size.height,
                isKaomoji = state.isKaomoji,
                isEmoji = state.isEmoji,
            )
            val fm = textPaint.fontMetrics
            val baselineY = (size.height / 2f) - ((fm.ascent + fm.descent) / 2f)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    displayText,
                    size.width / 2f,
                    baselineY,
                    textPaint,
                )
            }
        }
    }
}

@Composable
private fun CharactersTabContent(
    query: String,
    onQueryChange: (String) -> Unit,
    characters: List<Character>,
    useAdaptiveGrid: Boolean,
    isLoading: Boolean,
    loadFailed: Boolean,
    downloadingCharacterId: String?,
    downloadErrorRes: Int?,
    isBusy: Boolean,
    onRetry: () -> Unit,
    onSelectCharacter: (Character) -> Unit,
) {
    val colors = LocalKurozoraColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            enabled = !isBusy,
            singleLine = true,
            placeholder = {
                Text(
                    text = stringResource(R.string.studio_character_search_placeholder),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = stringResource(R.string.action_search),
                    tint = colors.textSecondary,
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        enabled = !isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = colors.textSecondary,
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            shape = RoundedCornerShape(14.dp),
            colors = studioTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        downloadErrorRes?.let { resId ->
            StudioInlineErrorBanner(
                message = stringResource(resId),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading && characters.isEmpty() -> {
                    CircularProgressIndicator(
                        color = colors.tint,
                        strokeWidth = 3.dp,
                    )
                }

                loadFailed && characters.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(36.dp),
                        )
                        Text(
                            text = stringResource(R.string.studio_character_download_error),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onRetry,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.tint,
                                contentColor = colors.btnTintedText,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_retry),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                characters.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.studio_character_empty),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp),
                    )
                }

                else -> {
                    LazyVerticalGrid(
                        columns = if (useAdaptiveGrid) {
                            GridCells.Adaptive(minSize = 136.dp)
                        } else {
                            GridCells.Fixed(3)
                        },
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(characters, key = { it.id }) { character ->
                            val attrs = character.attributes
                            val imageUrl = attrs.profile.usableImageUrl()
                            val bgColor = parseHexColor(attrs.profile?.backgroundColor, colors.bgTertiary)
                            val isDownloadingThis = downloadingCharacterId == character.id
                            val canSelect = !isBusy && !imageUrl.isNullOrBlank()
                            val fallbackPainter = painterResource(R.drawable.placeholder_person_poster)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = canSelect) { onSelectCharacter(character) }
                                    .alpha(if (isBusy && !isDownloadingThis) 0.5f else 1f)
                                    .padding(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bgColor)
                                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (!imageUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = imageUrl,
                                            contentDescription = attrs.name,
                                            error = fallbackPainter,
                                            fallback = fallbackPainter,
                                            alignment = focalPointAlignment(
                                                attrs.profile?.focalX,
                                                attrs.profile?.focalY,
                                            ),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Image(
                                            painter = fallbackPainter,
                                            contentDescription = attrs.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }

                                    if (isDownloadingThis) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.55f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(24.dp),
                                                color = colors.tint,
                                                strokeWidth = 2.5.dp,
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = attrs.name,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }

                    if (isLoading) {
                        CircularProgressIndicator(
                            color = colors.tint,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Second step of the Characters tab: every profile image of [character], current one first,
 * so the person can pick which one becomes their avatar or banner.
 */
@Composable
private fun CharacterImagesContent(
    character: Character,
    images: List<Media>,
    useAdaptiveGrid: Boolean,
    isLoading: Boolean,
    loadFailed: Boolean,
    downloadingImageUrl: String?,
    downloadErrorRes: Int?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectImage: (Media) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val attrs = character.attributes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(onClick = onBack, enabled = !isBusy) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.studio_character_back),
                    tint = colors.textPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attrs.name,
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isLoading) {
                        stringResource(R.string.studio_character_images_loading)
                    } else {
                        pluralStringResource(R.plurals.studio_character_images_count, images.size, images.size)
                    },
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isLoading) {
                CircularProgressIndicator(
                    color = colors.tint,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        downloadErrorRes?.let { resId ->
            StudioInlineErrorBanner(
                message = stringResource(resId),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (loadFailed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StudioInlineErrorBanner(
                    message = stringResource(R.string.studio_character_images_error),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry, enabled = !isBusy) {
                    Text(
                        text = stringResource(R.string.action_retry),
                        color = colors.tint,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        } else if (!isLoading && images.size == 1) {
            Text(
                text = stringResource(R.string.studio_character_images_only_one),
                color = colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        LazyVerticalGrid(
            columns = if (useAdaptiveGrid) {
                GridCells.Adaptive(minSize = 136.dp)
            } else {
                GridCells.Fixed(3)
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(images, key = { _, media -> media.url }) { index, media ->
                val imageUrl = media.usableImageUrl()
                val isDownloadingThis = downloadingImageUrl != null && downloadingImageUrl == imageUrl
                val fallbackPainter = painterResource(R.drawable.placeholder_person_poster)
                val shape = RoundedCornerShape(12.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(shape)
                        .background(parseHexColor(media.backgroundColor, colors.bgTertiary))
                        .border(
                            width = if (index == 0) 2.dp else 1.dp,
                            color = if (index == 0) colors.tint else colors.borderPrimary,
                            shape = shape,
                        )
                        .clickable(
                            enabled = !isBusy && !imageUrl.isNullOrBlank(),
                            role = Role.Button,
                        ) { onSelectImage(media) }
                        .alpha(if (isBusy && !isDownloadingThis) 0.5f else 1f),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = stringResource(
                            R.string.studio_character_image_description,
                            attrs.name,
                            index + 1,
                        ),
                        error = fallbackPainter,
                        fallback = fallbackPainter,
                        alignment = focalPointAlignment(media.focalX, media.focalY),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (index == 0) {
                        Text(
                            text = stringResource(R.string.studio_character_image_current),
                            color = colors.btnTintedText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .background(colors.tint)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }

                    if (isDownloadingThis) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = colors.tint,
                                strokeWidth = 2.5.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonogramTabContent(
    monogramText: String,
    isProfane: Boolean,
    selectedFontStyle: MonogramFontStyle,
    selectedGradientIndex: Int,
    isBusy: Boolean,
    onMonogramChange: (String) -> Unit,
    onSelectFontStyle: (MonogramFontStyle) -> Unit,
    onSelectGradient: (Int) -> Unit,
    onSelectPreset: (String, Int) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val graphemeCount = ProfanityFilter.countGraphemes(monogramText.trim())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Initials Input
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.studio_monogram_label),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "$graphemeCount/${ProfanityFilter.MAX_MONOGRAM_LENGTH}",
                    color = if (isProfane) colors.dangerRed else colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            OutlinedTextField(
                value = monogramText,
                onValueChange = onMonogramChange,
                enabled = !isBusy,
                singleLine = true,
                isError = isProfane,
                placeholder = {
                    Text(
                        text = STUDIO_MONOGRAM_PRESETS.first().first,
                        color = colors.textSecondary,
                    )
                },
                trailingIcon = {
                    if (monogramText.isNotEmpty()) {
                        IconButton(
                            onClick = { onMonogramChange("") },
                            enabled = !isBusy,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = colors.textSecondary,
                            )
                        }
                    }
                },
                supportingText = if (isProfane) {
                    {
                        Text(
                            text = stringResource(R.string.studio_monogram_profanity_error),
                            color = colors.dangerRed,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Font Style Selector
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.studio_monogram_font_label),
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonogramFontStyle.entries.forEach { style ->
                    val selected = style == selectedFontStyle
                    val labelRes = when (style) {
                        MonogramFontStyle.SANS -> R.string.studio_monogram_font_sans
                        MonogramFontStyle.ROUNDED -> R.string.studio_monogram_font_rounded
                        MonogramFontStyle.SERIF -> R.string.studio_monogram_font_serif
                        MonogramFontStyle.MONO -> R.string.studio_monogram_font_mono
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) colors.tint else colors.bgSecondary,
                        border = if (selected) null else BorderStroke(1.dp, colors.borderPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isBusy) { onSelectFontStyle(style) },
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            color = if (selected) colors.btnTintedText else colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }

        // Background Gradient Swatches
        StudioGradientSwatchSection(
            selectedIndex = selectedGradientIndex,
            enabled = !isBusy,
            onSelect = onSelectGradient,
        )

        // Quick Monogram Presets
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            items(STUDIO_MONOGRAM_PRESETS, key = { "${it.first}_${it.second}" }) { (initials, gradientIdx) ->
                val presetGradient = STUDIO_GRADIENT_PRESETS.getOrElse(gradientIdx) {
                    STUDIO_GRADIENT_PRESETS.first()
                }
                val isSelected = monogramText.trim().equals(initials, ignoreCase = true) &&
                    selectedGradientIndex == gradientIdx

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(presetGradient.startArgb),
                                    Color(presetGradient.endArgb),
                                ),
                            ),
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) colors.tint else colors.borderPrimary,
                            shape = CircleShape,
                        )
                        .clickable(enabled = !isBusy) {
                            onSelectPreset(initials, gradientIdx)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        color = Color(presetGradient.textArgb),
                        fontSize = if (initials.length >= 3) 13.sp else 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmojiTabContent(
    customEmojiText: String,
    isCustomEmojiInvalid: Boolean,
    selectedEmoji: String,
    selectedGradientIndex: Int,
    isBusy: Boolean,
    onCustomEmojiChange: (String) -> Unit,
    onSelectCuratedEmoji: (String) -> Unit,
    onSelectGradient: (Int) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val emojiRows = remember { STUDIO_EMOJIS.chunked(7) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Custom Emoji Input
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.studio_custom_emoji_label),
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )

            OutlinedTextField(
                value = customEmojiText,
                onValueChange = onCustomEmojiChange,
                enabled = !isBusy,
                singleLine = true,
                isError = isCustomEmojiInvalid,
                placeholder = {
                    Text(
                        text = stringResource(R.string.studio_custom_emoji_placeholder),
                        color = colors.textSecondary,
                    )
                },
                trailingIcon = {
                    if (customEmojiText.isNotEmpty()) {
                        IconButton(
                            onClick = { onCustomEmojiChange("") },
                            enabled = !isBusy,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = colors.textSecondary,
                            )
                        }
                    }
                },
                supportingText = if (isCustomEmojiInvalid) {
                    {
                        Text(
                            text = stringResource(R.string.studio_custom_emoji_invalid),
                            color = colors.dangerRed,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Background Gradient Swatches
        StudioGradientSwatchSection(
            selectedIndex = selectedGradientIndex,
            enabled = !isBusy,
            onSelect = onSelectGradient,
        )

        // Curated Emoji Grid (56 emojis in 7-column rows)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            emojiRows.forEach { rowEmojis ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowEmojis.forEach { emoji ->
                        val isSelected = selectedEmoji == emoji && !isCustomEmojiInvalid
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) colors.bgTinted else colors.bgSecondary)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) colors.tint else colors.borderPrimary,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable(enabled = !isBusy) { onSelectCuratedEmoji(emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = emoji,
                                fontSize = 24.sp,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    repeat(7 - rowEmojis.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun KaomojiTabContent(
    selectedCategoryId: String?,
    selectedKaomoji: String,
    selectedGradientIndex: Int,
    isBusy: Boolean,
    onSelectCategory: (String?) -> Unit,
    onSelectKaomoji: (String) -> Unit,
    onSelectGradient: (Int) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val visibleKaomojis = remember(selectedCategoryId) {
        if (selectedCategoryId == null) {
            STUDIO_FEATURED_KAOMOJIS
        } else {
            STUDIO_KAOMOJI_CATEGORIES.firstOrNull { it.id == selectedCategoryId }?.items
                ?: STUDIO_FEATURED_KAOMOJIS
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Background Gradient Swatches
        StudioGradientSwatchSection(
            selectedIndex = selectedGradientIndex,
            enabled = !isBusy,
            onSelect = onSelectGradient,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        // Category Chips (Featured + 6 categories from AvatarStudioCatalog)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "all") {
                val selected = selectedCategoryId == null
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = if (selected) colors.tint else colors.bgSecondary,
                    border = if (selected) null else BorderStroke(1.dp, colors.borderPrimary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .clickable(enabled = !isBusy) { onSelectCategory(null) },
                ) {
                    Text(
                        text = stringResource(R.string.studio_kaomoji_all),
                        color = if (selected) colors.btnTintedText else colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }

            items(STUDIO_KAOMOJI_CATEGORIES, key = { it.id }) { category ->
                val selected = selectedCategoryId == category.id
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = if (selected) colors.tint else colors.bgSecondary,
                    border = if (selected) null else BorderStroke(1.dp, colors.borderPrimary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .clickable(enabled = !isBusy) { onSelectCategory(category.id) },
                ) {
                    Text(
                        text = "${category.badge} ${category.name}",
                        color = if (selected) colors.btnTintedText else colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        // Kaomoji Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(
                items = visibleKaomojis,
                key = { index, kaomoji -> "${selectedCategoryId ?: "featured"}_${index}_$kaomoji" },
            ) { _, kaomoji ->
                val isSelected = selectedKaomoji == kaomoji
                val fontSizeSp = computeKaomojiFontSizeSp(
                    kaomoji = kaomoji,
                    maxSizeSp = 18f,
                    minSizeSp = 11f,
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) colors.bgTinted else colors.bgSecondary,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) colors.tint else colors.borderPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = !isBusy) { onSelectKaomoji(kaomoji) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = kaomoji,
                            color = colors.textPrimary,
                            fontSize = fontSizeSp.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioGradientSwatchSection(
    selectedIndex: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.studio_background_label),
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            itemsIndexed(STUDIO_GRADIENT_PRESETS, key = { _, preset -> preset.id }) { index, preset ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(preset.startArgb), Color(preset.endArgb)),
                            ),
                        )
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) colors.tint else colors.borderPrimary,
                            shape = CircleShape,
                        )
                        .clickable(enabled = enabled) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = preset.name,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioInlineErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.dangerRed.copy(alpha = 0.14f))
            .border(1.dp, colors.dangerRed.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = colors.dangerRed,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = message,
            color = colors.dangerRed,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 16.sp,
        )
    }
}

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LocalKurozoraColors.current.textPrimary,
    unfocusedTextColor = LocalKurozoraColors.current.textPrimary,
    disabledTextColor = LocalKurozoraColors.current.textSecondary,
    focusedContainerColor = LocalKurozoraColors.current.bgSecondary,
    unfocusedContainerColor = LocalKurozoraColors.current.bgSecondary,
    disabledContainerColor = LocalKurozoraColors.current.bgSecondary.copy(alpha = 0.6f),
    focusedBorderColor = LocalKurozoraColors.current.tint,
    unfocusedBorderColor = LocalKurozoraColors.current.borderPrimary,
    errorBorderColor = LocalKurozoraColors.current.dangerRed,
    cursorColor = LocalKurozoraColors.current.tint,
)

private fun pickDifferentRandomIndex(currentIndex: Int, size: Int): Int {
    if (size <= 1) return 0
    val next = Random.nextInt(size - 1)
    return if (next >= currentIndex) next + 1 else next
}

private fun deriveInitialMonogram(displayName: String): String {
    val trimmed = displayName.trim()
    if (trimmed.isEmpty()) return "KZ"
    val parts = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
    val rawCandidate = if (parts.size >= 2) {
        ProfanityFilter.takeGraphemes(parts[0], 1) + ProfanityFilter.takeGraphemes(parts[1], 1)
    } else {
        ProfanityFilter.takeGraphemes(trimmed, 2)
    }
    val upper = ProfanityFilter.truncateToMaxMonogram(rawCandidate).uppercase(Locale.ROOT)
    return if (upper.isBlank() || ProfanityFilter.isProfaneMonogram(upper)) {
        "KZ"
    } else {
        upper
    }
}
