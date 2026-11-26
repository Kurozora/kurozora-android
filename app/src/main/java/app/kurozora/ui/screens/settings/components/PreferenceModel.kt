package app.kurozora.ui.screens.settings.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Mihon-inspired declarative Settings Preference DSL.
 *
 * Screens describe their settings as a flat `List<Preference>` composed of [PreferenceGroup]s and
 * typed [PreferenceItem]s, rendered uniformly by [PreferenceScreenContent] and indexed for
 * Settings Search scroll-and-highlight navigation via [findHighlightedPreferenceIndex].
 */
sealed class Preference {
    data class PreferenceGroup(
        val title: String,
        val enabled: Boolean = true,
        val preferenceItems: List<PreferenceItem>,
    ) : Preference()

    sealed class PreferenceItem : Preference() {
        abstract val key: String
        abstract val title: String
        abstract val enabled: Boolean

        data class TextPreference(
            override val key: String,
            override val title: String,
            val subtitle: String? = null,
            val icon: ImageVector? = null,
            @param:DrawableRes val iconRes: Int? = null,
            override val enabled: Boolean = true,
            val widget: (@Composable () -> Unit)? = null,
            val onClick: (() -> Unit)? = null,
        ) : PreferenceItem()

        data class SwitchPreference(
            override val key: String,
            override val title: String,
            val subtitle: String? = null,
            val icon: ImageVector? = null,
            val checked: Boolean,
            override val enabled: Boolean = true,
            val onCheckedChanged: (Boolean) -> Unit,
        ) : PreferenceItem()

        data class ListPreference<T>(
            override val key: String,
            override val title: String,
            val subtitle: String? = null,
            val icon: ImageVector? = null,
            val value: T,
            val entries: Map<T, String>,
            override val enabled: Boolean = true,
            val onValueChanged: (T) -> Unit,
        ) : PreferenceItem()

        data class MultiSelectListPreference<T>(
            override val key: String,
            override val title: String,
            val subtitle: String? = null,
            val icon: ImageVector? = null,
            val values: Set<T>,
            val entries: Map<T, String>,
            override val enabled: Boolean = true,
            val onValuesChanged: (Set<T>) -> Unit,
        ) : PreferenceItem()

        data class SliderPreference(
            override val key: String,
            override val title: String,
            val subtitle: String? = null,
            val value: Int,
            val valueString: String = value.toString(),
            val valueRange: IntRange,
            val steps: Int = (valueRange.last - valueRange.first - 1).coerceAtLeast(0),
            override val enabled: Boolean = true,
            val onValueChanged: (Int) -> Unit,
        ) : PreferenceItem()

        data class EditTextPreference(
            override val key: String,
            override val title: String,
            val subtitle: String? = null,
            val value: String,
            val placeholder: String = "",
            val icon: ImageVector? = null,
            override val enabled: Boolean = true,
            val onConfirm: (String) -> Unit,
        ) : PreferenceItem()

        data class InfoPreference(
            override val key: String,
            override val title: String,
            override val enabled: Boolean = true,
        ) : PreferenceItem()

        data class CustomPreference(
            override val key: String,
            override val title: String = "",
            override val enabled: Boolean = true,
            val content: @Composable () -> Unit,
        ) : PreferenceItem()
    }
}

internal sealed class PreferenceListEntry {
    abstract val stableKey: String

    data class GroupHeader(
        override val stableKey: String,
        val title: String,
    ) : PreferenceListEntry()

    data class Item(
        override val stableKey: String,
        val item: Preference.PreferenceItem,
    ) : PreferenceListEntry()

    data class GroupSpacer(
        override val stableKey: String,
    ) : PreferenceListEntry()
}

/**
 * Flattens a hierarchical `List<Preference>` into the exact item sequence rendered inside
 * [PreferenceScreenContent]'s `LazyColumn`:
 * - Disabled [Preference.PreferenceGroup]s are omitted completely (zero slots).
 * - Enabled [Preference.PreferenceGroup]s emit 1 [PreferenceListEntry.GroupHeader], 1 slot per
 *   child [Preference.PreferenceItem] (wrapped in `AnimatedVisibility(item.enabled)`), and 1
 *   trailing [PreferenceListEntry.GroupSpacer] when followed by another visible preference entry.
 */
internal fun flattenPreferences(preferences: List<Preference>): List<PreferenceListEntry> {
    val entries = mutableListOf<PreferenceListEntry>()
    val visiblePreferences = preferences.filter { pref ->
        when (pref) {
            is Preference.PreferenceGroup -> pref.enabled
            is Preference.PreferenceItem -> true
        }
    }

    visiblePreferences.forEachIndexed { index, pref ->
        when (pref) {
            is Preference.PreferenceGroup -> {
                entries += PreferenceListEntry.GroupHeader(
                    stableKey = "pref_group_header_${index}_${pref.title}",
                    title = pref.title,
                )
                pref.preferenceItems.forEachIndexed { childIndex, child ->
                    val keyBase = child.key.ifBlank { "child_${index}_$childIndex" }
                    entries += PreferenceListEntry.Item(
                        stableKey = "pref_item_${keyBase}_${index}_$childIndex",
                        item = child,
                    )
                }
                if (index < visiblePreferences.lastIndex) {
                    entries += PreferenceListEntry.GroupSpacer(
                        stableKey = "pref_group_spacer_$index",
                    )
                }
            }
            is Preference.PreferenceItem -> {
                val keyBase = pref.key.ifBlank { "top_$index" }
                entries += PreferenceListEntry.Item(
                    stableKey = "pref_item_${keyBase}_$index",
                    item = pref,
                )
            }
        }
    }

    return entries
}

/**
 * Computes the exact flattened `LazyColumn` index of the enabled [Preference.PreferenceItem]
 * matching [highlightKey], or `-1` if absent or disabled (including inside disabled groups).
 */
fun findHighlightedPreferenceIndex(
    preferences: List<Preference>,
    highlightKey: String?,
): Int {
    if (highlightKey.isNullOrBlank()) return -1
    return flattenPreferences(preferences).indexOfFirst { entry ->
        entry is PreferenceListEntry.Item &&
            entry.item.enabled &&
            entry.item.key == highlightKey
    }
}
