package app.kurozora.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Replicates section shelf header (`<h2 class="text-xl font-bold">Title</h2>`, `<p class="text-secondary">Subtitle</p>`, and `"See All"` link)
 * from `https://kurozora.app`, matching both `SectionHeader` (`kurozora-android`) and `SectionHeaderRow` signatures.
 */
@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    showSeeAll: Boolean = true,
    seeAllText: String = stringResource(R.string.action_see_all),
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = KurozoraDimens.PagePaddingHorizontal, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (showSeeAll && onSeeAllClick != null) {
            Row(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeMd)
                    .clickable { onSeeAllClick() }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = seeAllText,
                    color = colors.tint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.tint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    subtitle: String? = null,
    seeAllText: String? = stringResource(R.string.action_see_all),
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    SectionHeader(
        title = title,
        subtitle = subtitle,
        showSeeAll = onSeeAllClick != null && seeAllText != null,
        seeAllText = seeAllText ?: stringResource(R.string.action_see_all),
        onSeeAllClick = onSeeAllClick,
        modifier = modifier
    )
}
