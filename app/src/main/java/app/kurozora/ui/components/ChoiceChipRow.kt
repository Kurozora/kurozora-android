package app.kurozora.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/** One choice of a [ChoiceChipRow]. */
data class ChoiceChip<T>(val value: T, val label: String)

/**
 * A horizontally scrolling row of pill chips with one selected choice, such as the
 * cast language picker or a date precision picker.
 */
@Composable
fun <T> ChoiceChipRow(
    choices: List<ChoiceChip<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { choice ->
            val isSelected = choice.value == selected
            Text(
                text = choice.label,
                color = if (isSelected) colors.btnTintedText else colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .background(if (isSelected) colors.tint else colors.bgSecondary)
                    .border(1.dp, if (isSelected) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeFull)
                    .clickable(enabled = enabled && !isSelected) { onSelected(choice.value) }
                    .semantics {
                        role = Role.RadioButton
                        this.selected = isSelected
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}
