package app.kurozora.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.components.cards.MediaCardViewMode
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Pure JVM-testable column resolver shared across all 7 media list screens.
 * - `List` & `Detailed`: responsive horizontal card columns (`gameListGridColumns` or `episodeGridColumns`).
 * - `Banner`: always `1` full-bleed hero column.
 * - `Compact` & `Big`: user/screen preferred column count clamped to `2..5`.
 */
fun resolveMediaGridColumns(
    viewMode: MediaCardViewMode,
    preferredColumns: Int,
    maxWidthDp: Float,
    isGame: Boolean = false,
): Int = when (viewMode) {
    MediaCardViewMode.List, MediaCardViewMode.Detailed ->
        if (isGame) gameListGridColumns(maxWidthDp) else episodeGridColumns(maxWidthDp)
    MediaCardViewMode.Banner -> 1
    MediaCardViewMode.Compact, MediaCardViewMode.Big ->
        preferredColumns.coerceIn(2, 5)
}

/**
 * Pure JVM-testable resolver for Browse-category media screens (ItemList, Search, AirSeason).
 * Returns the explicit `2..5` setting when configured, or smart responsive Auto defaults (`0`)
 * tailored to phone (`< 600dp`), tablet (`600..839dp`), and desktop/wide (`>= 840dp`).
 */
fun resolveBrowseDefaultColumns(
    browseSettingCols: Int,
    viewMode: MediaCardViewMode,
    maxWidthDp: Float,
): Int {
    if (browseSettingCols in 2..5) return browseSettingCols
    return when (viewMode) {
        MediaCardViewMode.Compact -> when {
            maxWidthDp < 600f -> 3
            maxWidthDp < 840f -> 4
            else -> 5
        }
        MediaCardViewMode.Big -> when {
            maxWidthDp < 600f -> 2
            maxWidthDp < 840f -> 3
            else -> 4
        }
        else -> 1
    }
}

/**
 * Compact per-screen temporary display mode & grid column switcher button + themed Material 3 dropdown.
 * Mutates only temporary composable/screen state without overwriting persistent account settings.
 */
@Composable
fun MediaDisplayModeButton(
    viewMode: MediaCardViewMode,
    columns: Int,
    isOverridden: Boolean,
    onViewModeSelected: (MediaCardViewMode) -> Unit,
    onColumnsSelected: (Int) -> Unit,
    onResetToDefault: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    var expanded by remember { mutableStateOf(false) }

    val normalizedMode = when (viewMode) {
        MediaCardViewMode.Compact -> MediaCardViewMode.Compact
        MediaCardViewMode.Big -> MediaCardViewMode.Big
        else -> MediaCardViewMode.List
    }
    val isGridMode = normalizedMode == MediaCardViewMode.Compact || normalizedMode == MediaCardViewMode.Big
    val clampedColumns = columns.coerceIn(2, 5)

    val activeIcon: ImageVector = when (normalizedMode) {
        MediaCardViewMode.Compact -> Icons.Outlined.GridView
        MediaCardViewMode.Big -> Icons.Outlined.ViewModule
        else -> Icons.AutoMirrored.Outlined.ViewList
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .height(36.dp)
                .defaultMinSize(minWidth = 36.dp)
                .clip(KurozoraDimens.ShapeLg)
                .background(if (isOverridden) colors.tint.copy(alpha = 0.14f) else colors.bgSecondary)
                .border(
                    width = 1.dp,
                    color = if (isOverridden) colors.tint else colors.borderPrimary,
                    shape = KurozoraDimens.ShapeLg,
                )
                .clickable { expanded = true }
                .padding(horizontal = if (isGridMode) 9.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = activeIcon,
                contentDescription = stringResource(R.string.media_display_view_mode),
                tint = colors.tint,
                modifier = Modifier.size(18.dp),
            )
            if (isGridMode) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = clampedColumns.toString(),
                    color = if (isOverridden) colors.tint else colors.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = colors.bgSecondary,
            modifier = Modifier
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(12.dp)),
        ) {
            // Section 1: Card View
            Text(
                text = stringResource(R.string.media_display_view_mode).uppercase(),
                color = colors.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )

            val modeOptions = listOf(
                Triple(MediaCardViewMode.Compact, stringResource(R.string.media_display_compact), Icons.Outlined.GridView),
                Triple(MediaCardViewMode.Big, stringResource(R.string.media_display_big), Icons.Outlined.ViewModule),
                Triple(MediaCardViewMode.List, stringResource(R.string.media_display_list), Icons.AutoMirrored.Outlined.ViewList),
            )
            modeOptions.forEach { (mode, label, icon) ->
                val selected = normalizedMode == mode
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) colors.tint else colors.textSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = label,
                                color = if (selected) colors.tint else colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = colors.tint,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    onClick = {
                        onViewModeSelected(mode)
                        expanded = false
                    },
                )
            }

            HorizontalDivider(
                color = colors.borderPrimary.copy(alpha = 0.6f),
                modifier = Modifier.padding(vertical = 4.dp),
            )

            // Section 2: Grid Columns (2..5)
            Text(
                text = stringResource(R.string.media_display_grid_columns).uppercase(),
                color = colors.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .alpha(if (isGridMode) 1f else 0.45f),
            )

            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .alpha(if (isGridMode) 1f else 0.45f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                (2..5).forEach { col ->
                    val active = isGridMode && clampedColumns == col
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 32.dp)
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (active) colors.tint else colors.bgPrimary)
                            .border(
                                width = 1.dp,
                                color = if (active) colors.tint else colors.borderPrimary,
                                shape = KurozoraDimens.ShapeMd,
                            )
                            .clickable(enabled = isGridMode) {
                                onColumnsSelected(col)
                                expanded = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = col.toString(),
                            color = if (active) colors.btnTintedText else colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (isOverridden && onResetToDefault != null) {
                HorizontalDivider(
                    color = colors.borderPrimary.copy(alpha = 0.6f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.media_display_reset_default),
                                color = colors.tint,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    },
                    onClick = {
                        onResetToDefault()
                        expanded = false
                    },
                )
            }
        }
    }
}
