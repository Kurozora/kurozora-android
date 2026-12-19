package app.kurozora.ui.screens.contribution.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kurozorakit.data.enums.ContributionEntryKind
import kurozorakit.data.enums.EditableFieldKind
import kurozorakit.data.enums.MediaCollection
import kurozorakit.data.models.contribution.ContributionValue
import kurozorakit.data.models.contribution.EditableField
import kurozorakit.data.models.contribution.EditableImage
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Identifies the catalog editor mode and target resource.
 */
sealed interface CatalogEditorTarget {
    val entryKind: ContributionEntryKind
    val entryId: String?

    data class Entry(
        override val entryKind: ContributionEntryKind,
        override val entryId: String,
    ) : CatalogEditorTarget

    data class NewEntry(
        override val entryKind: ContributionEntryKind,
    ) : CatalogEditorTarget {
        override val entryId: String? = null
    }

    data class NewSeason(val showId: String) : CatalogEditorTarget {
        override val entryKind: ContributionEntryKind = ContributionEntryKind.SEASON
        override val entryId: String? = null
    }

    data class NewEpisode(val seasonId: String) : CatalogEditorTarget {
        override val entryKind: ContributionEntryKind = ContributionEntryKind.EPISODE
        override val entryId: String? = null
    }

    val isExistingEntry: Boolean get() = this is Entry
    val hasServerDefaults: Boolean get() = this is NewSeason || this is NewEpisode
}

/**
 * Parsed `translations.<locale>.<attribute>` field key.
 */
data class CatalogEditorTranslationKey(
    val localeCode: String,
    val attribute: String,
) {
    companion object {
        private val TRAILING_PAREN_REGEX = Regex("\\s*\\([^()]*\\)$")

        fun parse(fieldKey: String): CatalogEditorTranslationKey? {
            val parts = fieldKey.split('.')
            if (parts.size != 3 || parts[0] != "translations") return null
            if (parts[1].isBlank() || parts[2].isBlank()) return null
            return CatalogEditorTranslationKey(localeCode = parts[1], attribute = parts[2])
        }

        fun stripLanguageSuffix(label: String): String =
            label.replace(TRAILING_PAREN_REGEX, "").trim().ifEmpty { label }

        fun displayLanguageName(code: String, displayLocale: Locale = Locale.getDefault()): String {
            val loc = Locale.forLanguageTag(code)
            val name = loc.getDisplayLanguage(displayLocale)
            return if (name.isBlank() || name.equals(code, ignoreCase = true)) {
                code.uppercase(displayLocale)
            } else {
                name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(displayLocale) else it.toString() }
            }
        }
    }
}

/**
 * Section/card grouping matching `kurozora-web` and `kurozora-app` Catalog Editor layout.
 */
data class CatalogEditorCard(
    val id: String,
    val sectionKey: String,
    val sectionName: String,
    val title: String,
    val fields: List<EditableField>,
    val isTranslationCard: Boolean = false,
)

data class CatalogEditorSection(
    val key: String,
    val name: String,
    val cards: List<CatalogEditorCard>,
)

data class CatalogEditorChange(
    val fieldKey: String,
    val fieldName: String,
    val summaryOld: String?,
    val summaryNew: String?,
    val waitsForReview: Boolean,
    val isImageOrder: Boolean = false,
)

data class InFlightImageUpload(
    val id: String,
    val fieldKey: String,
    val progress: Float = 0f,
    val fileName: String = "Image",
)

data class ImageMetadataDraft(
    val backgroundColor: String?,
    val textColor1: String?,
    val textColor2: String?,
    val textColor3: String?,
    val textColor4: String?,
    val width: Int?,
    val height: Int?,
) {
    fun toContributionObject(uuid: String): ContributionValue.Obj = ContributionValue.Obj(
        buildMap {
            put("uuid", ContributionValue.Str(uuid))
            put("background_color", ContributionValue.of(backgroundColor?.trim()?.ifEmpty { null }))
            put("text_color_1", ContributionValue.of(textColor1?.trim()?.ifEmpty { null }))
            put("text_color_2", ContributionValue.of(textColor2?.trim()?.ifEmpty { null }))
            put("text_color_3", ContributionValue.of(textColor3?.trim()?.ifEmpty { null }))
            put("text_color_4", ContributionValue.of(textColor4?.trim()?.ifEmpty { null }))
            put("width", ContributionValue.of(width))
            put("height", ContributionValue.of(height))
        },
    )

    companion object {
        fun fromImage(img: EditableImage): ImageMetadataDraft = ImageMetadataDraft(
            backgroundColor = img.backgroundColor,
            textColor1 = img.textColor1,
            textColor2 = img.textColor2,
            textColor3 = img.textColor3,
            textColor4 = img.textColor4,
            width = img.width,
            height = img.height,
        )
    }
}

data class RowDraftEntry(
    val id: String,
    val rawValue: ContributionValue.Obj,
    val description: EditableField.Row,
    val isAdded: Boolean = false,
    val isRemoved: Boolean = false,
)

fun groupFieldsIntoSections(fields: List<EditableField>): List<CatalogEditorSection> {
    val visibleFields = fields.filter {
        it.kind != null && it.kind != EditableFieldKind.UNKNOWN && it.kind != EditableFieldKind.IMAGE_ORDER
    }
    val cards = mutableListOf<CatalogEditorCard>()
    var currentGroupKey: String? = null
    var currentFields = mutableListOf<EditableField>()

    fun flushCurrent() {
        if (currentFields.isEmpty()) return
        val first = currentFields.first()
        val isTrans = currentFields.all { CatalogEditorTranslationKey.parse(it.field) != null }
        val sectionKey = first.section?.ifBlank { "general" } ?: "general"
        val sectionName = first.sectionName?.ifBlank { sectionKey.replaceFirstChar { it.uppercase() } }
            ?: sectionKey.replaceFirstChar { it.uppercase() }
        val cardTitle = first.cardName?.ifBlank { null } ?: first.name
        cards += CatalogEditorCard(
            id = "${sectionKey}.${first.card ?: first.field}.${cards.size}",
            sectionKey = sectionKey,
            sectionName = sectionName,
            title = cardTitle,
            fields = currentFields.toList(),
            isTranslationCard = isTrans,
        )
        currentFields = mutableListOf()
        currentGroupKey = null
    }

    for (field in visibleFields) {
        val standalone = field.kind == EditableFieldKind.LIST ||
            field.kind == EditableFieldKind.RELATIONS ||
            field.kind == EditableFieldKind.ROWS
        if (standalone) {
            flushCurrent()
            val sectionKey = field.section?.ifBlank { "general" } ?: "general"
            val sectionName = field.sectionName?.ifBlank { sectionKey.replaceFirstChar { it.uppercase() } }
                ?: sectionKey.replaceFirstChar { it.uppercase() }
            cards += CatalogEditorCard(
                id = "${sectionKey}.${field.field}.${cards.size}",
                sectionKey = sectionKey,
                sectionName = sectionName,
                title = field.name,
                fields = listOf(field),
                isTranslationCard = false,
            )
            continue
        }
        val groupKey = "${field.section.orEmpty()}.${field.card.orEmpty()}"
        if (currentGroupKey != null && currentGroupKey != groupKey) {
            flushCurrent()
        }
        currentGroupKey = groupKey
        currentFields += field
    }
    flushCurrent()

    val orderedSections = linkedMapOf<String, Pair<String, MutableList<CatalogEditorCard>>>()
    for (card in cards) {
        val entry = orderedSections.getOrPut(card.sectionKey) {
            card.sectionName to mutableListOf()
        }
        entry.second += card
    }
    return orderedSections.map { (key, pair) ->
        CatalogEditorSection(key = key, name = pair.first, cards = pair.second)
    }
}

fun mediaCollectionForFieldKey(fieldKey: String): MediaCollection {
    val suffix = fieldKey.substringAfterLast('.').lowercase()
    return when (suffix) {
        "banner" -> MediaCollection.banner
        "logo" -> MediaCollection.logo
        "profile" -> MediaCollection.profile
        "screenshot" -> MediaCollection.screenshot
        "artwork" -> MediaCollection.artwork
        "symbol" -> MediaCollection.symbol
        else -> MediaCollection.poster
    }
}

fun EditableField.emptyTranslationCopy(newKey: String, newName: String): EditableField = copy(
    field = newKey,
    name = newName,
    value = ContributionValue.Null,
)

/**
 * Processes user-picked images off the main thread to respect server dimension caps and the 5 MB limit.
 */
object CatalogImageProcessor {
    const val MAX_UPLOAD_BYTES: Int = 5 * 1024 * 1024
    const val MAX_STAGED_PER_LIST: Int = 5

    data class EncodedImage(
        val bytes: ByteArray,
        val mimeType: String,
    )

    fun computeScaledDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxSize: EditableField.ImageSize?,
    ): Pair<Int, Int> {
        if (maxSize == null || srcWidth <= 0 || srcHeight <= 0) return srcWidth to srcHeight
        if (srcWidth <= maxSize.width && srcHeight <= maxSize.height) return srcWidth to srcHeight
        val ratio = min(
            maxSize.width.toDouble() / srcWidth.toDouble(),
            maxSize.height.toDouble() / srcHeight.toDouble(),
        )
        return maxOf(1, (srcWidth * ratio).roundToInt()) to maxOf(1, (srcHeight * ratio).roundToInt())
    }

    suspend fun encodeUri(
        context: Context,
        uri: Uri,
        maxSize: EditableField.ImageSize?,
    ): EncodedImage? = withContext(Dispatchers.Default) {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext null
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: return@withContext null
        try {
            val (targetW, targetH) = computeScaledDimensions(decoded.width, decoded.height, maxSize)
            val bitmap = if (targetW != decoded.width || targetH != decoded.height) {
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else decoded
            try {
                if (bitmap.hasAlpha()) {
                    val pngOut = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOut)
                    val pngBytes = pngOut.toByteArray()
                    if (pngBytes.size <= MAX_UPLOAD_BYTES) {
                        return@withContext EncodedImage(pngBytes, "image/png")
                    }
                }
                for (quality in listOf(90, 70, 50)) {
                    val jpgOut = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, jpgOut)
                    val jpgBytes = jpgOut.toByteArray()
                    if (jpgBytes.size <= MAX_UPLOAD_BYTES) {
                        return@withContext EncodedImage(jpgBytes, "image/jpeg")
                    }
                }
                null
            } finally {
                if (bitmap !== decoded) bitmap.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }
}
