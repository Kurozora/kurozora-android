package app.kurozora.ui.screens.contribution.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.ui.components.ErrorMessageProvider
import app.kurozora.ui.components.TopBannerState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.data.enums.ContributionStatus
import kurozorakit.data.enums.EditableFieldKind
import kurozorakit.data.models.contribution.Contribution
import kurozorakit.data.models.contribution.ContributionValue
import kurozorakit.data.models.contribution.EditableField
import kurozorakit.data.models.contribution.EditableImage
import kurozorakit.data.models.contribution.EditableMatch
import kurozorakit.shared.Result
import kurozorakit.shared.isConflict
import java.util.UUID

data class CatalogEditorSubmissionResult(
    val contribution: Contribution?,
    val isNewEntry: Boolean,
)

data class CatalogEditorUiState(
    val target: CatalogEditorTarget? = null,
    val isLoading: Boolean = false,
    val loadGeneration: Int = 0,
    val error: String? = null,
    val conflictError: String? = null,
    /** True once the editor re-read the entry after a 409 and kept the user's own values. */
    val isConflictRebased: Boolean = false,
    /** Field key -> what someone else changed it to while this editor was open. */
    val conflictedValues: Map<String, String> = emptyMap(),
    val submitError: String? = null,
    val fields: List<EditableField> = emptyList(),
    val sections: List<CatalogEditorSection> = emptyList(),
    val seenValues: Map<String, ContributionValue> = emptyMap(),
    val values: Map<String, ContributionValue> = emptyMap(),
    /** Raw user-typed text for NUMBER/DECIMAL fields so partial inputs like "1." or "1.0" never jump cursor. */
    val rawTextDrafts: Map<String, String> = emptyMap(),
    /** Translation card ID -> currently selected ISO locale code. */
    val selectedLocaleByCard: Map<String, String> = emptyMap(),
    /** Editor-added translation locale codes (can be removed cleanly). */
    val addedTranslationLocales: Set<String> = emptySet(),
    /** Cached display labels for `.entry` and `.relations` values (valueKey -> name). */
    val relationLabels: Map<String, String> = emptyMap(),
    /** Expanded `.relations` field keys (beyond default 10 preview). */
    val expandedRelationFields: Set<String> = emptySet(),
    /** Row lists keyed by field key. */
    val rowsByField: Map<String, List<RowDraftEntry>> = emptyMap(),
    val rowTotalCountByField: Map<String, Int> = emptyMap(),
    val rowNextPageByField: Map<String, Int> = emptyMap(),
    val loadingMoreRowsFields: Set<String> = emptySet(),
    /** Images keyed by field key. */
    val originalSavedImagesByField: Map<String, List<EditableImage>> = emptyMap(),
    val savedImagesByField: Map<String, List<EditableImage>> = emptyMap(),
    val stagedImagesByField: Map<String, List<EditableImage>> = emptyMap(),
    val removedImageUuidsByField: Map<String, Set<String>> = emptyMap(),
    val editedImageMetaByUuid: Map<String, ImageMetadataDraft> = emptyMap(),
    val inFlightUploads: List<InFlightImageUpload> = emptyList(),
    /** Search picker live results. */
    val searchResults: List<EditableMatch> = emptyList(),
    val isSearchingMatches: Boolean = false,
    /** Submission & review state. */
    val isSubmitting: Boolean = false,
    val submissionResult: CatalogEditorSubmissionResult? = null,
) {
    val isUploadingImages: Boolean get() = inFlightUploads.isNotEmpty()

    fun stagedCountFor(fieldKey: String): Int =
        stagedImagesByField[fieldKey].orEmpty().size +
            inFlightUploads.count { it.fieldKey == fieldKey }

    fun remainingImageSlots(fieldKey: String): Int =
        (CatalogImageProcessor.MAX_STAGED_PER_LIST - stagedCountFor(fieldKey)).coerceAtLeast(0)

    private fun valuesEquivalent(a: ContributionValue?, b: ContributionValue?): Boolean {
        val left = a ?: ContributionValue.Null
        val right = b ?: ContributionValue.Null
        if (left.isEmpty && right.isEmpty) return true
        return left == right
    }

    fun isFieldDirty(field: EditableField): Boolean = when (field.kind) {
        EditableFieldKind.ROWS -> {
            val rows = rowsByField[field.field].orEmpty()
            rows.any { it.isAdded || it.isRemoved }
        }
        EditableFieldKind.IMAGES -> {
            val key = field.field
            val staged = stagedImagesByField[key].orEmpty().isNotEmpty()
            val removed = removedImageUuidsByField[key].orEmpty().isNotEmpty()
            val saved = savedImagesByField[key].orEmpty()
            val editedMeta = saved.any { it.uuid in editedImageMetaByUuid }
            val orderKey = "${key}_order"
            val orderDirty = values[orderKey] != null && !valuesEquivalent(values[orderKey], seenValues[orderKey])
            staged || removed || editedMeta || orderDirty
        }
        else -> !valuesEquivalent(values[field.field], seenValues[field.field])
    }

    fun dirtyCountForSection(sectionKey: String): Int =
        fields.count {
            (it.section?.ifBlank { "general" } ?: "general") == sectionKey && isFieldDirty(it)
        }

    val missingRequiredFields: List<EditableField>
        get() = fields.filter { field ->
            field.isRequired &&
                field.kind != null &&
                field.kind != EditableFieldKind.UNKNOWN &&
                field.kind != EditableFieldKind.IMAGE_ORDER &&
                field.kind != EditableFieldKind.SWITCH &&
                field.kind != EditableFieldKind.ROWS &&
                field.kind != EditableFieldKind.IMAGES &&
                (values[field.field] ?: ContributionValue.Null).isEmpty
        }

    fun computeChanges(): List<CatalogEditorChange> {
        val result = mutableListOf<CatalogEditorChange>()
        val isNew = target?.isExistingEntry == false
        for (field in fields) {
            if (field.kind == null || field.kind == EditableFieldKind.UNKNOWN || field.kind == EditableFieldKind.IMAGE_ORDER) continue
            when (field.kind) {
                EditableFieldKind.ROWS -> {
                    val rows = rowsByField[field.field].orEmpty()
                    val added = rows.filter { it.isAdded && !it.isRemoved }
                    val removed = rows.filter { !it.isAdded && it.isRemoved }
                    if (added.isNotEmpty() || removed.isNotEmpty()) {
                        val parts = buildList {
                            if (added.isNotEmpty()) add("+${added.size} added")
                            if (removed.isNotEmpty()) add("-${removed.size} removed")
                        }
                        result += CatalogEditorChange(
                            fieldKey = field.field,
                            fieldName = field.name,
                            summaryOld = if (removed.isNotEmpty()) removed.joinToString(", ") { it.description.text } else null,
                            summaryNew = if (added.isNotEmpty()) added.joinToString(", ") { it.description.text } else parts.joinToString(", "),
                            waitsForReview = field.waitsForReview,
                        )
                    }
                }
                EditableFieldKind.IMAGES -> {
                    val key = field.field
                    val staged = stagedImagesByField[key].orEmpty()
                    val removed = removedImageUuidsByField[key].orEmpty()
                    val edited = savedImagesByField[key].orEmpty().filter { it.uuid in editedImageMetaByUuid }
                    if (staged.isNotEmpty() || removed.isNotEmpty() || edited.isNotEmpty()) {
                        val summary = buildList {
                            if (staged.isNotEmpty()) add("+${staged.size} new")
                            if (edited.isNotEmpty()) add("${edited.size} edited")
                            if (removed.isNotEmpty()) add("-${removed.size} removed")
                        }.joinToString(", ")
                        result += CatalogEditorChange(
                            fieldKey = key,
                            fieldName = field.name,
                            summaryOld = null,
                            summaryNew = summary,
                            waitsForReview = field.waitsForReview,
                        )
                    }
                    val orderKey = "${key}_order"
                    val orderField = fields.firstOrNull { it.field == orderKey }
                    if (values[orderKey] != null && !valuesEquivalent(values[orderKey], seenValues[orderKey])) {
                        result += CatalogEditorChange(
                            fieldKey = orderKey,
                            fieldName = orderField?.name ?: "${field.name} Order",
                            summaryOld = null,
                            summaryNew = "New order",
                            waitsForReview = orderField?.waitsForReview ?: field.waitsForReview,
                            isImageOrder = true,
                        )
                    }
                }
                else -> {
                    val cur = values[field.field] ?: ContributionValue.Null
                    val seen = seenValues[field.field] ?: ContributionValue.Null
                    val includeDefault = target?.hasServerDefaults == true && !cur.isEmpty
                    if (!valuesEquivalent(cur, seen) || (isNew && includeDefault)) {
                        result += CatalogEditorChange(
                            fieldKey = field.field,
                            fieldName = field.name,
                            summaryOld = if (isNew) null else formatValueForSummary(field, seen),
                            summaryNew = formatValueForSummary(field, cur),
                            waitsForReview = field.waitsForReview,
                        )
                    }
                }
            }
        }
        return result
    }

    val hasChanges: Boolean get() = computeChanges().isNotEmpty()
    val anyChangeWaitsForReview: Boolean get() = computeChanges().any { it.waitsForReview }

    internal fun formatValueForSummary(field: EditableField, value: ContributionValue): String? {
        if (value.isEmpty) return null
        return when (field.kind) {
            EditableFieldKind.CHOICE -> {
                field.choices?.firstOrNull { it.value == value }?.name ?: value.stringValue
            }
            EditableFieldKind.SWITCH -> {
                if (value.boolValue == true) "Yes" else "No"
            }
            EditableFieldKind.ENTRY -> {
                val key = value.stringValue.orEmpty()
                relationLabels["${field.field}:$key"]
                    ?: field.entries?.firstOrNull { it.value == value }?.name
                    ?: key
            }
            EditableFieldKind.LIST -> {
                value.arrayValue.orEmpty().mapNotNull { it.stringValue }.joinToString(", ")
            }
            EditableFieldKind.RELATIONS -> {
                value.arrayValue.orEmpty().mapNotNull { v ->
                    val k = v.stringValue ?: return@mapNotNull null
                    relationLabels["${field.field}:$k"]
                        ?: field.entries?.firstOrNull { it.value == v }?.name
                        ?: k
                }.joinToString(", ")
            }
            else -> value.stringValue
        }
    }
}

class CatalogEditorViewModel(
    private val kurozoraKit: KurozoraKit,
    private val topBannerState: TopBannerState? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(CatalogEditorUiState())
    val state: StateFlow<CatalogEditorUiState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private val activeUploadJobs = mutableListOf<Job>()
    private var activeSessionId: String? = null
    private var loadGenerationSeq: Int = 0

    fun load(
        target: CatalogEditorTarget,
        forceReload: Boolean = false,
        sessionId: String? = null,
    ) {
        val isNewSession = sessionId != null && sessionId != activeSessionId
        val shouldReload = forceReload || isNewSession || _state.value.target != target || _state.value.fields.isEmpty()
        if (!shouldReload) return

        activeSessionId = sessionId ?: activeSessionId
        val isFreshReset = isNewSession || _state.value.target != target
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { current ->
                if (isFreshReset) {
                    CatalogEditorUiState(
                        target = target,
                        isLoading = true,
                    )
                } else {
                    current.copy(
                        target = target,
                        isLoading = true,
                        error = null,
                        conflictError = null,
                        submitError = null,
                        submissionResult = null,
                    )
                }
            }
            val res = when (target) {
                is CatalogEditorTarget.Entry ->
                    kurozoraKit.contribution().getEditableFields(target.entryKind, target.entryId)
                is CatalogEditorTarget.NewEntry ->
                    kurozoraKit.contribution().getNewEntryFields(target.entryKind)
                is CatalogEditorTarget.NewSeason ->
                    kurozoraKit.contribution().getNewSeasonFields(target.showId)
                is CatalogEditorTarget.NewEpisode ->
                    kurozoraKit.contribution().getNewEpisodeFields(target.seasonId)
            }
            when (res) {
                is Result.Success -> applyLoadedFields(target, res.data.data)
                is Result.Error -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = ErrorMessageProvider.getDetailedMessage(res.error),
                    )
                }
            }
        }
    }

    private fun applyLoadedFields(target: CatalogEditorTarget, fields: List<EditableField>) {
        val sections = groupFieldsIntoSections(fields)
        val initialValues = linkedMapOf<String, ContributionValue>()
        val labels = linkedMapOf<String, String>()
        val rowsMap = linkedMapOf<String, List<RowDraftEntry>>()
        val rowTotals = linkedMapOf<String, Int>()
        val rowPages = linkedMapOf<String, Int>()
        val savedImages = linkedMapOf<String, List<EditableImage>>()
        val selectedLocales = linkedMapOf<String, String>()

        for (field in fields) {
            initialValues[field.field] = field.value
            field.entries.orEmpty().forEach { choice ->
                val k = choice.value.stringValue
                if (k != null) labels["${field.field}:$k"] = choice.name
            }
            if (field.kind == EditableFieldKind.ROWS) {
                val rawObjs = field.value.arrayValue.orEmpty().mapNotNull { it as? ContributionValue.Obj }
                val descs = field.rows.orEmpty()
                rowsMap[field.field] = rawObjs.mapIndexed { idx, obj ->
                    RowDraftEntry(
                        id = "${field.field}:saved:$idx",
                        rawValue = obj,
                        description = descs.getOrNull(idx) ?: EditableField.Row(text = obj.values.values.mapNotNull { it.stringValue }.joinToString(" · ")),
                    )
                }
                rowTotals[field.field] = field.rowCount ?: rawObjs.size
                rowPages[field.field] = 2
            }
            if (field.kind == EditableFieldKind.IMAGES) {
                val imgs = field.images.orEmpty()
                savedImages[field.field] = imgs
                val orderKey = "${field.field}_order"
                if (orderKey !in initialValues) {
                    initialValues[orderKey] = ContributionValue.Arr(imgs.map { ContributionValue.Str(it.uuid) })
                }
            }
        }

        sections.flatMap { it.cards }.filter { it.isTranslationCard }.forEach { card ->
            val firstLocale = card.fields.firstNotNullOfOrNull {
                CatalogEditorTranslationKey.parse(it.field)?.localeCode
            }
            if (firstLocale != null) {
                selectedLocales[card.id] = firstLocale
            }
        }

        val nextGen = ++loadGenerationSeq
        _state.update {
            CatalogEditorUiState(
                target = target,
                isLoading = false,
                loadGeneration = nextGen,
                fields = fields,
                sections = sections,
                seenValues = initialValues.toMap(),
                values = initialValues.toMap(),
                selectedLocaleByCard = selectedLocales,
                relationLabels = labels,
                rowsByField = rowsMap,
                rowTotalCountByField = rowTotals,
                rowNextPageByField = rowPages,
                originalSavedImagesByField = savedImages.toMap(),
                savedImagesByField = savedImages.toMap(),
            )
        }
    }

    // --- Scalar & Collection Field Mutations ---

    fun setFieldValue(fieldKey: String, value: ContributionValue) {
        _state.update {
            it.copy(
                values = it.values + (fieldKey to value),
                rawTextDrafts = it.rawTextDrafts - fieldKey,
                submitError = null,
            )
        }
    }

    fun setNumericTextDraft(fieldKey: String, kind: EditableFieldKind, raw: String) {
        val cleaned = raw.replace("\n", "")
        val mapped = when {
            cleaned.isBlank() -> ContributionValue.Null
            kind == EditableFieldKind.NUMBER -> cleaned.trim().toLongOrNull()?.let { ContributionValue.IntVal(it) } ?: ContributionValue.Str(cleaned)
            kind == EditableFieldKind.DECIMAL -> cleaned.trim().toDoubleOrNull()?.let { ContributionValue.DoubleVal(it) } ?: ContributionValue.Str(cleaned)
            else -> ContributionValue.Str(cleaned)
        }
        _state.update {
            it.copy(
                values = it.values + (fieldKey to mapped),
                rawTextDrafts = if (cleaned.isEmpty()) it.rawTextDrafts - fieldKey else it.rawTextDrafts + (fieldKey to cleaned),
                submitError = null,
            )
        }
    }

    fun clearSubmitError() {
        _state.update { it.copy(submitError = null) }
    }

    fun undoField(fieldKey: String) {
        val entryTarget = _state.value.target as? CatalogEditorTarget.Entry
        val stagedToRemove = _state.value.stagedImagesByField[fieldKey].orEmpty()
        if (entryTarget != null && stagedToRemove.isNotEmpty()) {
            viewModelScope.launch {
                stagedToRemove.forEach { img ->
                    runCatching {
                        kurozoraKit.contribution().removeStagedEditImage(entryTarget.entryKind, entryTarget.entryId, img.uuid)
                    }
                }
            }
        }
        _state.update { current ->
            val field = current.fields.firstOrNull { it.field == fieldKey }
            when {
                field?.kind == EditableFieldKind.ROWS -> {
                    val restored = current.rowsByField[fieldKey].orEmpty()
                        .filterNot { it.isAdded }
                        .map { it.copy(isRemoved = false) }
                    current.copy(
                        rowsByField = current.rowsByField + (fieldKey to restored),
                        submitError = null,
                    )
                }
                field?.kind == EditableFieldKind.IMAGES -> {
                    val originalSaved = current.originalSavedImagesByField[fieldKey] ?: current.savedImagesByField[fieldKey].orEmpty()
                    val savedUuids = originalSaved.map { it.uuid }.toSet()
                    val orderKey = "${fieldKey}_order"
                    val seenOrder = current.seenValues[orderKey]
                    current.copy(
                        savedImagesByField = current.savedImagesByField + (fieldKey to originalSaved),
                        stagedImagesByField = current.stagedImagesByField - fieldKey,
                        removedImageUuidsByField = current.removedImageUuidsByField - fieldKey,
                        editedImageMetaByUuid = current.editedImageMetaByUuid.filterKeys { it !in savedUuids },
                        values = if (seenOrder != null) current.values + (orderKey to seenOrder) else current.values,
                        submitError = null,
                    )
                }
                field?.kind == EditableFieldKind.IMAGE_ORDER || fieldKey.endsWith("_order") -> {
                    val baseKey = fieldKey.removeSuffix("_order")
                    val originalSaved = current.originalSavedImagesByField[baseKey]
                    val seen = current.seenValues[fieldKey] ?: ContributionValue.Null
                    current.copy(
                        savedImagesByField = if (originalSaved != null) {
                            current.savedImagesByField + (baseKey to originalSaved)
                        } else current.savedImagesByField,
                        values = current.values + (fieldKey to seen),
                        submitError = null,
                    )
                }
                else -> {
                    val seen = current.seenValues[fieldKey] ?: ContributionValue.Null
                    current.copy(
                        values = current.values + (fieldKey to seen),
                        rawTextDrafts = current.rawTextDrafts - fieldKey,
                        submitError = null,
                    )
                }
            }
        }
    }

    fun clearField(fieldKey: String) {
        setFieldValue(fieldKey, ContributionValue.Null)
    }

    fun addListItem(fieldKey: String, rawItem: String) {
        val clean = rawItem.trim()
        if (clean.isEmpty()) return
        _state.update { current ->
            val list = current.values[fieldKey]?.arrayValue.orEmpty()
            current.copy(values = current.values + (fieldKey to ContributionValue.Arr(list + ContributionValue.Str(clean))))
        }
    }

    fun removeListItem(fieldKey: String, index: Int) {
        _state.update { current ->
            val list = current.values[fieldKey]?.arrayValue.orEmpty().toMutableList()
            if (index in list.indices) list.removeAt(index)
            current.copy(values = current.values + (fieldKey to ContributionValue.Arr(list)))
        }
    }

    fun setEntryMatch(fieldKey: String, match: EditableMatch) {
        val labelKey = match.value.stringValue?.let { "$fieldKey:$it" }
        _state.update { current ->
            current.copy(
                values = current.values + (fieldKey to match.value),
                relationLabels = if (labelKey != null) current.relationLabels + (labelKey to match.name) else current.relationLabels,
            )
        }
    }

    fun addRelationMatch(fieldKey: String, match: EditableMatch) {
        val labelKey = match.value.stringValue?.let { "$fieldKey:$it" }
        _state.update { current ->
            val existing = current.values[fieldKey]?.arrayValue.orEmpty()
            if (existing.any { it == match.value }) return@update current
            current.copy(
                values = current.values + (fieldKey to ContributionValue.Arr(existing + match.value)),
                relationLabels = if (labelKey != null) current.relationLabels + (labelKey to match.name) else current.relationLabels,
                expandedRelationFields = current.expandedRelationFields + fieldKey,
            )
        }
    }

    fun removeRelationAt(fieldKey: String, index: Int) {
        _state.update { current ->
            val list = current.values[fieldKey]?.arrayValue.orEmpty().toMutableList()
            if (index in list.indices) list.removeAt(index)
            current.copy(values = current.values + (fieldKey to ContributionValue.Arr(list)))
        }
    }

    fun toggleExpandRelations(fieldKey: String) {
        _state.update { current ->
            val expanded = current.expandedRelationFields
            current.copy(
                expandedRelationFields = if (fieldKey in expanded) expanded - fieldKey else expanded + fieldKey,
            )
        }
    }

    // --- Multilingual Translations Card ---

    fun selectTranslationLocale(cardId: String, localeCode: String) {
        _state.update { current ->
            current.copy(selectedLocaleByCard = current.selectedLocaleByCard + (cardId to localeCode))
        }
    }

    fun addTranslationLocale(cardId: String, newLocaleCode: String) {
        val clean = newLocaleCode.trim().lowercase()
        if (clean.isEmpty()) return
        _state.update { current ->
            val card = current.sections.flatMap { it.cards }.firstOrNull { it.id == cardId }
                ?: return@update current
            val existingLocales = card.fields.mapNotNull {
                CatalogEditorTranslationKey.parse(it.field)?.localeCode
            }.distinct()
            if (clean in existingLocales) {
                return@update current.copy(selectedLocaleByCard = current.selectedLocaleByCard + (cardId to clean))
            }
            val templateLocale = existingLocales.firstOrNull() ?: return@update current
            val templateFields = card.fields.filter {
                CatalogEditorTranslationKey.parse(it.field)?.localeCode == templateLocale
            }
            val langDisplay = CatalogEditorTranslationKey.displayLanguageName(clean)
            val clonedFields = templateFields.map { tpl ->
                val attr = CatalogEditorTranslationKey.parse(tpl.field)!!.attribute
                val baseLabel = CatalogEditorTranslationKey.stripLanguageSuffix(tpl.name)
                tpl.emptyTranslationCopy(
                    newKey = "translations.$clean.$attr",
                    newName = "$baseLabel ($langDisplay)",
                )
            }
            val insertAfterIdx = current.fields.indexOfLast { it.field == card.fields.last().field }
            val updatedFields = current.fields.toMutableList().apply {
                if (insertAfterIdx >= 0) addAll(insertAfterIdx + 1, clonedFields) else addAll(clonedFields)
            }
            val newSeen = current.seenValues.toMutableMap()
            val newVals = current.values.toMutableMap()
            clonedFields.forEach { f ->
                newSeen[f.field] = ContributionValue.Null
                newVals[f.field] = ContributionValue.Null
            }
            val rebuiltSections = groupFieldsIntoSections(updatedFields)
            val newCardId = rebuiltSections.flatMap { it.cards }
                .firstOrNull { it.isTranslationCard && it.fields.any { f -> f.field.startsWith("translations.$clean.") } }
                ?.id ?: cardId
            current.copy(
                fields = updatedFields,
                sections = rebuiltSections,
                seenValues = newSeen,
                values = newVals,
                selectedLocaleByCard = current.selectedLocaleByCard + (newCardId to clean),
                addedTranslationLocales = current.addedTranslationLocales + clean,
            )
        }
    }

    fun removeAddedTranslationLocale(cardId: String, localeCode: String) {
        if (localeCode !in _state.value.addedTranslationLocales) return
        _state.update { current ->
            val prefix = "translations.$localeCode."
            val updatedFields = current.fields.filterNot { it.field.startsWith(prefix) }
            val rebuiltSections = groupFieldsIntoSections(updatedFields)
            val fallbackLocale = rebuiltSections.flatMap { it.cards }
                .firstOrNull { it.isTranslationCard }
                ?.fields
                ?.firstNotNullOfOrNull { CatalogEditorTranslationKey.parse(it.field)?.localeCode }
            val updatedSelection = current.selectedLocaleByCard.toMutableMap()
            val targetCardId = rebuiltSections.flatMap { it.cards }.firstOrNull { it.isTranslationCard }?.id ?: cardId
            if (fallbackLocale != null) updatedSelection[targetCardId] = fallbackLocale else updatedSelection.remove(cardId)
            current.copy(
                fields = updatedFields,
                sections = rebuiltSections,
                seenValues = current.seenValues.filterKeys { !it.startsWith(prefix) },
                values = current.values.filterKeys { !it.startsWith(prefix) },
                selectedLocaleByCard = updatedSelection,
                addedTranslationLocales = current.addedTranslationLocales - localeCode,
            )
        }
    }

    // --- Rows Pagination & Row Editor ---

    fun loadMoreRows(fieldKey: String) {
        val target = _state.value.target as? CatalogEditorTarget.Entry ?: return
        if (fieldKey in _state.value.loadingMoreRowsFields) return
        val nextPage = _state.value.rowNextPageByField[fieldKey] ?: return

        viewModelScope.launch {
            _state.update { it.copy(loadingMoreRowsFields = it.loadingMoreRowsFields + fieldKey) }
            when (val res = kurozoraKit.contribution().getEditableFields(target.entryKind, target.entryId, field = fieldKey, page = nextPage)) {
                is Result.Success -> {
                    val fetchedField = res.data.data.firstOrNull { it.field == fieldKey }
                    val newObjs = fetchedField?.value?.arrayValue.orEmpty().mapNotNull { it as? ContributionValue.Obj }
                    val newDescs = fetchedField?.rows.orEmpty()
                    _state.update { current ->
                        val existing = current.rowsByField[fieldKey].orEmpty()
                        val offset = existing.size
                        val appended = newObjs.mapIndexed { idx, obj ->
                            RowDraftEntry(
                                id = "$fieldKey:saved:${offset + idx}",
                                rawValue = obj,
                                description = newDescs.getOrNull(idx)
                                    ?: EditableField.Row(text = obj.values.values.mapNotNull { it.stringValue }.joinToString(" · ")),
                            )
                        }
                        current.copy(
                            rowsByField = current.rowsByField + (fieldKey to (existing + appended)),
                            rowTotalCountByField = current.rowTotalCountByField + (fieldKey to (fetchedField?.rowCount ?: (existing.size + appended.size))),
                            rowNextPageByField = current.rowNextPageByField + (fieldKey to (nextPage + 1)),
                            loadingMoreRowsFields = current.loadingMoreRowsFields - fieldKey,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update { it.copy(loadingMoreRowsFields = it.loadingMoreRowsFields - fieldKey) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    fun saveRow(
        fieldKey: String,
        editingRowId: String?,
        rowValues: Map<String, ContributionValue>,
        onComplete: () -> Unit,
    ) {
        val target = _state.value.target as? CatalogEditorTarget.Entry ?: return
        viewModelScope.launch {
            val previewRes = kurozoraKit.contribution().describeEditableRow(
                kind = target.entryKind,
                entryId = target.entryId,
                field = fieldKey,
                row = rowValues,
            )
            val desc = when (previewRes) {
                is Result.Success -> previewRes.data.data
                is Result.Error -> EditableField.Row(
                    text = rowValues.values.mapNotNull { it.stringValue }.joinToString(" · "),
                )
            }
            val newEntry = RowDraftEntry(
                id = "$fieldKey:added:${UUID.randomUUID()}",
                rawValue = ContributionValue.Obj(rowValues),
                description = desc,
                isAdded = true,
            )
            _state.update { current ->
                val list = current.rowsByField[fieldKey].orEmpty().mapNotNull { row ->
                    if (editingRowId != null && row.id == editingRowId) {
                        if (row.isAdded) null else row.copy(isRemoved = true)
                    } else row
                }
                current.copy(rowsByField = current.rowsByField + (fieldKey to (listOf(newEntry) + list)))
            }
            onComplete()
        }
    }

    fun removeRow(fieldKey: String, rowId: String) {
        _state.update { current ->
            val updated = current.rowsByField[fieldKey].orEmpty().mapNotNull { row ->
                if (row.id != rowId) row
                else if (row.isAdded) null
                else row.copy(isRemoved = true)
            }
            current.copy(rowsByField = current.rowsByField + (fieldKey to updated))
        }
    }

    fun undoRemoveRow(fieldKey: String, rowId: String) {
        _state.update { current ->
            val updated = current.rowsByField[fieldKey].orEmpty().map { row ->
                if (row.id == rowId) row.copy(isRemoved = false) else row
            }
            current.copy(rowsByField = current.rowsByField + (fieldKey to updated))
        }
    }

    // --- Search Matches (250ms debounce) ---

    fun searchMatches(field: String, column: String?, query: String) {
        val target = _state.value.target as? CatalogEditorTarget.Entry ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(250L)
            _state.update { it.copy(isSearchingMatches = true) }
            when (val res = kurozoraKit.contribution().searchEditableMatches(target.entryKind, target.entryId, field, query, column)) {
                is Result.Success -> _state.update {
                    it.copy(searchResults = res.data.data, isSearchingMatches = false)
                }
                is Result.Error -> _state.update {
                    it.copy(searchResults = emptyList(), isSearchingMatches = false)
                }
            }
        }
    }

    fun clearSearchMatches() {
        searchJob?.cancel()
        _state.update { it.copy(searchResults = emptyList(), isSearchingMatches = false) }
    }

    // --- Images: Staging, Reorder, Metadata & Cleanup ---

    fun stageImages(
        fieldKey: String,
        encodedImages: List<CatalogImageProcessor.EncodedImage>,
    ) {
        val target = _state.value.target as? CatalogEditorTarget.Entry ?: return
        val remaining = _state.value.remainingImageSlots(fieldKey)
        val batch = encodedImages.take(remaining)
        if (batch.isEmpty()) return
        val collection = mediaCollectionForFieldKey(fieldKey)

        val job = viewModelScope.launch {
            for (img in batch) {
                val uploadId = UUID.randomUUID().toString()
                _state.update {
                    it.copy(inFlightUploads = it.inFlightUploads + InFlightImageUpload(uploadId, fieldKey, 0.05f))
                }
                val res = kurozoraKit.contribution().stageEditImage(
                    kind = target.entryKind,
                    entryId = target.entryId,
                    collection = collection,
                    imageData = img.bytes,
                    mimeType = img.mimeType,
                    onProgress = { fraction ->
                        val mapped = (fraction * 0.95f).coerceIn(0.05f, 0.95f)
                        _state.update { cur ->
                            cur.copy(
                                inFlightUploads = cur.inFlightUploads.map { u ->
                                    if (u.id == uploadId) u.copy(progress = mapped) else u
                                },
                            )
                        }
                    },
                )
                when (res) {
                    is Result.Success -> {
                        val staged = res.data.data.firstOrNull()
                        _state.update { cur ->
                            cur.copy(
                                inFlightUploads = cur.inFlightUploads.filterNot { it.id == uploadId },
                                stagedImagesByField = if (staged != null) {
                                    cur.stagedImagesByField + (fieldKey to (cur.stagedImagesByField[fieldKey].orEmpty() + staged))
                                } else cur.stagedImagesByField,
                            )
                        }
                    }
                    is Result.Error -> {
                        _state.update { cur ->
                            cur.copy(inFlightUploads = cur.inFlightUploads.filterNot { it.id == uploadId })
                        }
                        topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                        break
                    }
                }
            }
        }
        activeUploadJobs += job
    }

    fun removeImage(fieldKey: String, image: EditableImage, isStaged: Boolean) {
        if (isStaged) {
            val target = _state.value.target as? CatalogEditorTarget.Entry
            _state.update { current ->
                current.copy(
                    stagedImagesByField = current.stagedImagesByField + (
                        fieldKey to current.stagedImagesByField[fieldKey].orEmpty().filterNot { it.uuid == image.uuid }
                    ),
                )
            }
            if (target != null) {
                viewModelScope.launch {
                    kurozoraKit.contribution().removeStagedEditImage(target.entryKind, target.entryId, image.uuid)
                }
            }
        } else {
            _state.update { current ->
                val curRemoved = current.removedImageUuidsByField[fieldKey].orEmpty()
                current.copy(
                    removedImageUuidsByField = current.removedImageUuidsByField + (fieldKey to (curRemoved + image.uuid)),
                )
            }
        }
    }

    fun undoRemoveImage(fieldKey: String, uuid: String) {
        _state.update { current ->
            val curRemoved = current.removedImageUuidsByField[fieldKey].orEmpty()
            current.copy(
                removedImageUuidsByField = current.removedImageUuidsByField + (fieldKey to (curRemoved - uuid)),
            )
        }
    }

    fun updateImageMetadata(uuid: String, draft: ImageMetadataDraft) {
        _state.update { current ->
            current.copy(editedImageMetaByUuid = current.editedImageMetaByUuid + (uuid to draft))
        }
    }

    fun moveSavedImage(fieldKey: String, fromIndex: Int, toIndex: Int) {
        _state.update { current ->
            val saved = current.savedImagesByField[fieldKey].orEmpty().toMutableList()
            if (fromIndex !in saved.indices || toIndex !in saved.indices) return@update current
            val moved = saved.removeAt(fromIndex)
            saved.add(toIndex, moved)
            val orderKey = "${fieldKey}_order"
            val orderVal = ContributionValue.Arr(saved.map { ContributionValue.Str(it.uuid) })
            current.copy(
                savedImagesByField = current.savedImagesByField + (fieldKey to saved),
                values = current.values + (orderKey to orderVal),
            )
        }
    }

    fun discardAndCleanup(onDone: () -> Unit) {
        loadJob?.cancel()
        searchJob?.cancel()
        activeUploadJobs.forEach { it.cancel() }
        activeUploadJobs.clear()
        val target = _state.value.target as? CatalogEditorTarget.Entry
        val allStaged = _state.value.stagedImagesByField.values.flatten()
        activeSessionId = null
        _state.value = CatalogEditorUiState()
        if (target != null && allStaged.isNotEmpty()) {
            viewModelScope.launch {
                allStaged.forEach { img ->
                    runCatching {
                        kurozoraKit.contribution().removeStagedEditImage(target.entryKind, target.entryId, img.uuid)
                    }
                }
            }
        }
        onDone()
    }

    // --- Submission Payload Construction & Submit ---

    internal fun buildSubmissionPayloads(): Pair<Map<String, ContributionValue>, Map<String, ContributionValue>> {
        val current = _state.value
        val valuesOut = linkedMapOf<String, ContributionValue>()
        val seenOut = linkedMapOf<String, ContributionValue>()
        val isNew = current.target?.isExistingEntry == false

        for (field in current.fields) {
            if (field.kind == null || field.kind == EditableFieldKind.UNKNOWN) continue
            when (field.kind) {
                EditableFieldKind.ROWS -> {
                    val rows = current.rowsByField[field.field].orEmpty()
                    val added = rows.filter { it.isAdded && !it.isRemoved }.map { it.rawValue }
                    val removed = rows.filter { !it.isAdded && it.isRemoved }.map { it.rawValue }
                    if (added.isNotEmpty() || removed.isNotEmpty()) {
                        valuesOut[field.field] = if (added.isNotEmpty()) ContributionValue.Arr(added) else ContributionValue.Null
                        seenOut[field.field] = if (removed.isNotEmpty()) ContributionValue.Arr(removed) else ContributionValue.Null
                    }
                }
                EditableFieldKind.IMAGES -> {
                    val key = field.field
                    val staged = current.stagedImagesByField[key].orEmpty()
                    val removedSet = current.removedImageUuidsByField[key].orEmpty()
                    val saved = current.savedImagesByField[key].orEmpty()
                    val editedSaved = saved.filter { it.uuid in current.editedImageMetaByUuid && it.uuid !in removedSet }
                    val removedSaved = saved.filter { it.uuid in removedSet }

                    if (staged.isNotEmpty() || removedSaved.isNotEmpty() || editedSaved.isNotEmpty()) {
                        val newArr = buildList<ContributionValue> {
                            editedSaved.forEach { img ->
                                val draft = current.editedImageMetaByUuid[img.uuid]!!
                                add(draft.toContributionObject(img.uuid))
                            }
                            staged.forEach { img ->
                                add(ContributionValue.Obj(mapOf("uuid" to ContributionValue.Str(img.uuid))))
                            }
                        }
                        val seenArr = buildList<ContributionValue> {
                            removedSaved.forEach { img ->
                                add(ContributionValue.Obj(mapOf("uuid" to ContributionValue.Str(img.uuid))))
                            }
                            editedSaved.forEach { img ->
                                add(ImageMetadataDraft.fromImage(img).toContributionObject(img.uuid))
                            }
                        }
                        valuesOut[key] = if (newArr.isNotEmpty()) ContributionValue.Arr(newArr) else ContributionValue.Null
                        seenOut[key] = if (seenArr.isNotEmpty()) ContributionValue.Arr(seenArr) else ContributionValue.Null
                    }
                }
                EditableFieldKind.IMAGE_ORDER -> {
                    val cur = current.values[field.field] ?: ContributionValue.Null
                    val seen = current.seenValues[field.field] ?: ContributionValue.Null
                    if (cur != seen) {
                        valuesOut[field.field] = cur
                        seenOut[field.field] = seen
                    }
                }
                else -> {
                    val cur = current.values[field.field] ?: ContributionValue.Null
                    val seen = current.seenValues[field.field] ?: ContributionValue.Null
                    val bothEmpty = cur.isEmpty && seen.isEmpty
                    val includeDefault = current.target?.hasServerDefaults == true && !cur.isEmpty
                    if ((!bothEmpty && cur != seen) || (isNew && includeDefault)) {
                        valuesOut[field.field] = cur
                        seenOut[field.field] = seen
                    }
                }
            }
        }
        return valuesOut to seenOut
    }

    fun submit(note: String?, sourceURL: String?) {
        val target = _state.value.target ?: return
        if (_state.value.isSubmitting || _state.value.isUploadingImages) return
        val (valuesPayload, seenPayload) = buildSubmissionPayloads()
        if (valuesPayload.isEmpty()) return

        viewModelScope.launch {
            _state.update {
                it.copy(isSubmitting = true, conflictError = null, isConflictRebased = false, conflictedValues = emptyMap(), submitError = null)
            }
            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
            val cleanSource = sourceURL?.trim()?.takeIf { it.isNotEmpty() }
            val res = when (target) {
                is CatalogEditorTarget.Entry -> kurozoraKit.contribution().submitEdit(
                    kind = target.entryKind,
                    entryId = target.entryId,
                    values = valuesPayload,
                    seenValues = seenPayload,
                    note = cleanNote,
                    sourceURL = cleanSource,
                )
                is CatalogEditorTarget.NewEntry -> kurozoraKit.contribution().submitNewEntry(
                    kind = target.entryKind,
                    values = valuesPayload,
                    note = cleanNote,
                    sourceURL = cleanSource,
                )
                is CatalogEditorTarget.NewSeason -> kurozoraKit.contribution().submitNewSeason(
                    showId = target.showId,
                    values = valuesPayload,
                    note = cleanNote,
                    sourceURL = cleanSource,
                )
                is CatalogEditorTarget.NewEpisode -> kurozoraKit.contribution().submitNewEpisode(
                    seasonId = target.seasonId,
                    values = valuesPayload,
                    note = cleanNote,
                    sourceURL = cleanSource,
                )
            }
            when (res) {
                is Result.Success -> _state.update {
                    it.copy(
                        isSubmitting = false,
                        submitError = null,
                        stagedImagesByField = emptyMap(),
                        submissionResult = CatalogEditorSubmissionResult(
                            contribution = res.data.data.firstOrNull(),
                            isNewEntry = !target.isExistingEntry,
                        ),
                    )
                }
                is Result.Error -> {
                    val msg = ErrorMessageProvider.getDetailedMessage(res.error)
                    if (res.error.isConflict && target is CatalogEditorTarget.Entry) {
                        _state.update {
                            it.copy(isSubmitting = false, conflictError = msg, isConflictRebased = false, submitError = null)
                        }
                        reloadAfterConflict()
                    } else {
                        _state.update { it.copy(isSubmitting = false, submitError = msg) }
                    }
                }
            }
        }
    }

    fun consumeSubmissionResult() {
        loadJob?.cancel()
        searchJob?.cancel()
        activeSessionId = null
        _state.value = CatalogEditorUiState()
    }

    /**
     * Re-reads the entry after a 409 and rebases the draft on it, like the web editor does:
     * the user's own values and staged images are kept, only the values they were based on
     * are refreshed, and each field someone else changed meanwhile is flagged.
     */
    fun reloadAfterConflict() {
        val target = _state.value.target as? CatalogEditorTarget.Entry ?: return
        if (_state.value.isLoading) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            when (val res = kurozoraKit.contribution().getEditableFields(target.entryKind, target.entryId)) {
                is Result.Success -> _state.update { rebaseOnLatest(it, res.data.data).copy(isLoading = false) }
                is Result.Error -> {
                    _state.update { it.copy(isLoading = false) }
                    topBannerState?.showError(ErrorMessageProvider.getDetailedMessage(res.error))
                }
            }
        }
    }

    companion object {
        /**
         * Rebases [current] on the entry's [latest] fields.
         *
         * Only plain values are rebased: their `seenValues` become the latest server values, so the
         * next save passes the server's conflict check, and fields the user didn't touch take the
         * latest value. Relations and rows are sent as additions and removals the server checks
         * against the live entry itself, so their drafts are left exactly as they are.
         */
        internal fun rebaseOnLatest(current: CatalogEditorUiState, latest: List<EditableField>): CatalogEditorUiState {
            val latestByKey = latest.associateBy { it.field }
            val seen = current.seenValues.toMutableMap()
            val values = current.values.toMutableMap()
            val rawDrafts = current.rawTextDrafts.toMutableMap()
            val conflicted = linkedMapOf<String, String>()
            var savedImages = current.savedImagesByField
            var originalImages = current.originalSavedImagesByField

            fun isSame(a: ContributionValue?, b: ContributionValue?): Boolean {
                val left = a ?: ContributionValue.Null
                val right = b ?: ContributionValue.Null
                return (left.isEmpty && right.isEmpty) || left == right
            }

            fun rebase(key: String, latestValue: ContributionValue, field: EditableField) {
                val oldSeen = seen[key]
                val userValue = values[key]
                val isChangedByUser = !isSame(userValue, oldSeen)
                if (isSame(latestValue, oldSeen)) return
                seen[key] = latestValue
                if (!isChangedByUser) {
                    values[key] = latestValue
                    rawDrafts.remove(key)
                } else if (!isSame(userValue, latestValue)) {
                    conflicted[key] = current.formatValueForSummary(field, latestValue).orEmpty()
                }
            }

            for (field in current.fields) {
                val latestField = latestByKey[field.field] ?: continue
                when (field.kind) {
                    EditableFieldKind.IMAGES -> {
                        val key = field.field
                        val orderKey = "${key}_order"
                        val latestImages = latestField.images.orEmpty()
                        val latestOrder = latestByKey[orderKey]?.value
                            ?: ContributionValue.Arr(latestImages.map { ContributionValue.Str(it.uuid) })
                        val isImagesTouched = current.stagedImagesByField[key].orEmpty().isNotEmpty() ||
                            current.removedImageUuidsByField[key].orEmpty().isNotEmpty() ||
                            current.savedImagesByField[key].orEmpty().any { it.uuid in current.editedImageMetaByUuid }
                        if (!isImagesTouched) {
                            savedImages = savedImages + (key to latestImages)
                            originalImages = originalImages + (key to latestImages)
                        }
                        if (orderKey !in latestByKey) rebase(orderKey, latestOrder, field)
                    }
                    EditableFieldKind.RELATIONS, EditableFieldKind.ROWS, null, EditableFieldKind.UNKNOWN -> Unit
                    else -> rebase(field.field, latestField.value, field)
                }
            }

            // Fields new to the entry, such as a language someone else added, are added as they are.
            val knownKeys = current.fields.mapTo(HashSet()) { it.field }
            val addedFields = latest.filter { it.field !in knownKeys }
            addedFields.forEach { field ->
                seen[field.field] = field.value
                values[field.field] = field.value
            }
            val fields = current.fields.map { field ->
                latestByKey[field.field]?.copy(value = seen[field.field] ?: field.value) ?: field
            } + addedFields

            return current.copy(
                fields = fields,
                sections = if (addedFields.isEmpty()) current.sections else groupFieldsIntoSections(fields),
                seenValues = seen,
                values = values,
                rawTextDrafts = rawDrafts,
                savedImagesByField = savedImages,
                originalSavedImagesByField = originalImages,
                conflictedValues = conflicted,
                isConflictRebased = true,
            )
        }

        fun submissionFeedbackRes(result: CatalogEditorSubmissionResult): Int {
            val status = result.contribution?.attributes?.status
            return if (result.isNewEntry) {
                if (status == ContributionStatus.APPLIED) app.kurozora.ui.R.string.contrib_submit_new_applied
                else app.kurozora.ui.R.string.contrib_submit_new_pending
            } else {
                when (status) {
                    ContributionStatus.PENDING -> app.kurozora.ui.R.string.contrib_submit_edit_pending
                    ContributionStatus.PARTLY_APPLIED -> app.kurozora.ui.R.string.contrib_submit_edit_partly
                    else -> app.kurozora.ui.R.string.contrib_submit_edit_saved
                }
            }
        }
    }
}
