package app.kurozora.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.currentAppLocale
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.LanguageSupportType
import kurozorakit.data.models.language.MediaLanguage
import java.util.Locale

data class GroupedLanguageSupport(
    val code: String,
    val iso6393: String,
    val name: String,
    val types: List<LanguageSupportType>,
    val isOriginal: Boolean,
    val isViewerLanguage: Boolean,
)

private fun normalizeLanguageTag(raw: String): String =
    raw.trim()
        .substringBefore('-')
        .substringBefore('_')
        .lowercase(Locale.ROOT)

fun groupAndSortSupportedLanguages(
    languages: List<MediaLanguage>,
    viewerLanguageCode: String,
): List<GroupedLanguageSupport> {
    if (languages.isEmpty()) return emptyList()
    val normalizedViewer = normalizeLanguageTag(viewerLanguageCode)

    val grouped = linkedMapOf<String, MutableList<MediaLanguage>>()
    languages.forEach { entry ->
        val key = normalizeLanguageTag(entry.code)
            .ifBlank { normalizeLanguageTag(entry.iso6393) }
            .ifBlank { entry.name.trim().lowercase(Locale.ROOT) }
        grouped.getOrPut(key) { mutableListOf() }.add(entry)
    }

    return grouped.values.map { entries ->
        val first = entries.first()
        val code = entries.firstNotNullOfOrNull { it.code.trim().takeIf(String::isNotBlank) } ?: first.code.trim()
        val iso6393 = entries.firstNotNullOfOrNull { it.iso6393.trim().takeIf(String::isNotBlank) } ?: first.iso6393.trim()
        val name = entries.firstNotNullOfOrNull { it.name.trim().takeIf(String::isNotBlank) }
            ?: code.ifBlank { iso6393 }
        val types = entries.map { it.type }.distinct().sortedBy { it.rawValue }
        val isOriginal = entries.any { it.isOriginal }
        val normalizedCode = normalizeLanguageTag(code)
        val normalizedIso3 = normalizeLanguageTag(iso6393)
        val isViewerLanguage = normalizedViewer.isNotBlank() &&
            (normalizedCode == normalizedViewer || normalizedIso3 == normalizedViewer)

        GroupedLanguageSupport(
            code = code,
            iso6393 = iso6393,
            name = name,
            types = types,
            isOriginal = isOriginal,
            isViewerLanguage = isViewerLanguage,
        )
    }.sortedWith(
        compareByDescending<GroupedLanguageSupport> { it.isViewerLanguage }
            .thenByDescending { it.isOriginal }
            .thenBy { it.name.lowercase(Locale.ROOT) }
    )
}

private fun languageSupportTypeIcon(type: LanguageSupportType): ImageVector = when (type) {
    LanguageSupportType.audio -> Icons.AutoMirrored.Filled.VolumeUp
    LanguageSupportType.subtitles -> Icons.Default.Subtitles
    LanguageSupportType.`interface` -> Icons.Default.Language
    LanguageSupportType.text -> Icons.AutoMirrored.Filled.MenuBook
}

@Composable
private fun languageSupportTypeLabel(type: LanguageSupportType): String = when (type) {
    LanguageSupportType.audio -> stringResource(R.string.detail_language_support_audio)
    LanguageSupportType.subtitles -> stringResource(R.string.detail_language_support_subtitles)
    LanguageSupportType.`interface` -> stringResource(R.string.detail_language_support_interface)
    LanguageSupportType.text -> stringResource(R.string.detail_language_support_text)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SupportedLanguagesSheet(
    title: String,
    languages: List<MediaLanguage>,
    fallbackLanguagesText: String,
    isLoading: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val viewerLanguageCode = currentAppLocale().language

    val grouped = remember(languages, viewerLanguageCode) {
        groupAndSortSupportedLanguages(languages, viewerLanguageCode)
    }
    val fallbackNames = remember(fallbackLanguagesText) {
        fallbackLanguagesText
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    val languageCount = if (grouped.isNotEmpty()) grouped.size else fallbackNames.size
    val subtitle = when {
        languageCount == 1 -> stringResource(R.string.detail_supported_languages_subtitle_single, title, languageCount)
        languageCount > 1 -> stringResource(R.string.detail_supported_languages_subtitle_plural, title, languageCount)
        else -> title
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgPrimary,
        contentColor = colors.textPrimary,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.detail_supported_languages_title),
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.textSecondary,
                    )
                }
            }

            HorizontalDivider(color = colors.borderPrimary)

            when {
                isLoading && grouped.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.tint,
                        )
                        Text(
                            text = stringResource(R.string.detail_supported_languages_loading),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                        )
                    }
                }

                grouped.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = grouped,
                            key = { index, item ->
                                val idPart = item.code.ifBlank { item.iso6393 }.ifBlank { item.name }
                                "lang-${idPart}_$index"
                            },
                        ) { _, item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(
                                        width = 1.dp,
                                        color = if (item.isViewerLanguage) colors.tint.copy(alpha = 0.55f) else colors.borderPrimary,
                                        shape = KurozoraDimens.ShapeXl,
                                    )
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.name,
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (item.isViewerLanguage) {
                                        Box(
                                            modifier = Modifier
                                                .clip(KurozoraDimens.ShapeFull)
                                                .background(colors.tint)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.detail_supported_languages_your_language),
                                                color = colors.btnTintedText,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                    if (item.isOriginal) {
                                        Box(
                                            modifier = Modifier
                                                .clip(KurozoraDimens.ShapeFull)
                                                .background(colors.bgTertiary)
                                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                                .padding(horizontal = 8.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.detail_supported_languages_original),
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }

                                if (item.types.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        item.types.forEach { type ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(KurozoraDimens.ShapeFull)
                                                    .background(colors.bgTertiary)
                                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeFull)
                                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = languageSupportTypeIcon(type),
                                                    contentDescription = null,
                                                    tint = colors.tint,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                                Text(
                                                    text = languageSupportTypeLabel(type),
                                                    color = colors.textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                fallbackNames.isNotEmpty() -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 520.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = fallbackNames,
                            key = { index, langName -> "fallback-lang-${langName}_$index" },
                        ) { _, langName ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = langName,
                                    color = colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.detail_supported_languages_empty),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}
