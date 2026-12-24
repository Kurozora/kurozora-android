package app.kurozora.ui.screens.contribution

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.ui.platform.LocalContext
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.ExternalLinkUtils
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.screens.contribution.components.ContributionTopBar
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Contributions Hub (`/contributions`), dynamically surfacing:
 * - Contributions section: Your Contributions + (Community Reviewer non-staff) Review Changes
 * - Staff section (`canEditCatalog`): Review Queue + Importer Suggestions + (`canAdminister`) Deleted Entries
 */
@Composable
fun ContributionsHubScreen(
    appState: KurozoraAppState,
) {
    val colors = LocalKurozoraColors.current
    val context = LocalContext.current
    val openModWeb: (String) -> Unit = { url ->
        AndroidAppIconManager.suppressNextBackgroundApply()
        ExternalLinkUtils.openExternalUrl(context, url)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary),
    ) {
        ContributionTopBar(
            title = stringResource(R.string.contrib_hub_title),
            onBack = { appState.navigateBack() },
        )
        HorizontalDivider(color = colors.borderPrimary)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hub_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.tint.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = colors.tint,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.contrib_hub_title),
                        color = colors.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.contrib_hub_subtitle),
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item(key = "hub_contributions_section") {
                HubSectionCard(
                    title = stringResource(R.string.contrib_hub_section_contributions),
                    rows = buildList {
                        add(
                            HubRowSpec(
                                icon = Icons.Default.HistoryEdu,
                                title = stringResource(R.string.contrib_your_contributions_title),
                                subtitle = stringResource(R.string.contrib_your_contributions_subtitle),
                                onClick = { appState.navigate("/profile/contributions") },
                            ),
                        )
                        if (appState.canReviewContributions) {
                            add(
                                HubRowSpec(
                                    icon = Icons.Default.RateReview,
                                    title = stringResource(R.string.contrib_community_review_title),
                                    subtitle = stringResource(R.string.contrib_community_review_subtitle),
                                    onClick = { appState.navigate("/contributions/review") },
                                ),
                            )
                        }
                    },
                )
            }

            if (appState.canEditCatalog) {
                item(key = "hub_staff_section") {
                    HubSectionCard(
                        title = stringResource(R.string.contrib_hub_section_staff),
                        rows = buildList {
                            add(
                                HubRowSpec(
                                    icon = Icons.AutoMirrored.Filled.FactCheck,
                                    title = stringResource(R.string.contrib_staff_review_title),
                                    subtitle = stringResource(R.string.contrib_staff_review_subtitle),
                                    onClick = { appState.navigate("/staff/review") },
                                ),
                            )
                            add(
                                HubRowSpec(
                                    icon = Icons.Default.AutoFixHigh,
                                    title = stringResource(R.string.contrib_suggestions_title),
                                    subtitle = stringResource(R.string.contrib_suggestions_subtitle),
                                    onClick = { appState.navigate("/staff/suggestions") },
                                ),
                            )
                            if (appState.canAdminister) {
                                add(
                                    HubRowSpec(
                                        icon = Icons.Default.DeleteSweep,
                                        title = stringResource(R.string.contrib_deleted_entries_title),
                                        subtitle = stringResource(R.string.contrib_deleted_entries_subtitle),
                                        onClick = { appState.navigate("/staff/deleted") },
                                    ),
                                )
                            }
                        },
                    )
                }
            }

            if (appState.isModerator) {
                item(key = "hub_moderation_section") {
                    HubSectionCard(
                        title = stringResource(R.string.mod_hub_section_title),
                        rows = buildList {
                            add(
                                HubRowSpec(
                                    icon = Icons.Default.Flag,
                                    title = stringResource(R.string.mod_hub_reports_title),
                                    subtitle = stringResource(R.string.mod_hub_web_subtitle),
                                    onClick = { openModWeb("https://kurozora.app/staff/reports") },
                                ),
                            )
                            add(
                                HubRowSpec(
                                    icon = Icons.Default.Gavel,
                                    title = stringResource(R.string.mod_hub_appeals_title),
                                    subtitle = stringResource(R.string.mod_hub_web_subtitle),
                                    onClick = { openModWeb("https://kurozora.app/staff/appeals") },
                                ),
                            )
                            add(
                                HubRowSpec(
                                    icon = Icons.Default.Shield,
                                    title = stringResource(R.string.mod_hub_content_title),
                                    subtitle = stringResource(R.string.mod_hub_web_subtitle),
                                    onClick = { openModWeb("https://kurozora.app/staff/moderation/reviews") },
                                ),
                            )
                            if (appState.canAdminister) {
                                add(
                                    HubRowSpec(
                                        icon = Icons.Default.History,
                                        title = stringResource(R.string.mod_hub_staff_log_title),
                                        subtitle = stringResource(R.string.mod_hub_web_subtitle),
                                        onClick = { openModWeb("https://kurozora.app/staff/log") },
                                    ),
                                )
                            }
                        },
                    )
                }
            }

            item(key = "hub_spacer") {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

private data class HubRowSpec(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit,
)

@Composable
private fun HubSectionCard(
    title: String,
    rows: List<HubRowSpec>,
) {
    val colors = LocalKurozoraColors.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.bgSecondary)
                .border(1.dp, colors.borderPrimary, RoundedCornerShape(14.dp)),
        ) {
            rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = row.onClick)
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = row.icon,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.title,
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = row.subtitle,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                    )
                }
                if (idx < rows.lastIndex) {
                    HorizontalDivider(color = colors.borderPrimary, modifier = Modifier.padding(start = 48.dp))
                }
            }
        }
    }
}
