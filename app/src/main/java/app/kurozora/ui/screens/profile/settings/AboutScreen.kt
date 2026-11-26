package app.kurozora.ui.screens.profile.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.buildDeviceDiagnosticsReport
import app.kurozora.ui.BuildConfig
import app.kurozora.ui.R
import app.kurozora.ui.screens.settings.components.LogoHeader
import app.kurozora.ui.screens.settings.components.Preference
import app.kurozora.ui.screens.settings.components.PreferenceScreenContent
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.LocalKurozoraColors
import java.util.Calendar

internal data class AboutSocialLink(
    val label: String,
    val url: String,
    val icon: ImageVector? = null,
    @param:DrawableRes val drawableRes: Int? = null,
)

internal val KurozoraSocialLinks = listOf(
    AboutSocialLink("Website", "https://kurozora.app", icon = Icons.Outlined.Language),
    AboutSocialLink("Discord", "https://discord.gg/f3QFzGqsah", drawableRes = R.drawable.ic_brand_discord),
    AboutSocialLink("GitHub", "https://github.com/Kurozora", drawableRes = R.drawable.ic_brand_github),
    AboutSocialLink("X / Twitter", "https://twitter.com/KurozoraApp", drawableRes = R.drawable.ic_brand_x),
    AboutSocialLink("Reddit", "https://reddit.com/r/Kurozora", drawableRes = R.drawable.ic_brand_reddit),
    AboutSocialLink("YouTube", "https://youtube.com/@KurozoraApp", drawableRes = R.drawable.ic_brand_youtube),
    AboutSocialLink("Mastodon", "https://mastodon.social/@Kurozora", drawableRes = R.drawable.ic_brand_mastodon),
    AboutSocialLink("Instagram", "https://instagram.com/kurozoraapp", drawableRes = R.drawable.ic_brand_instagram),
)

/**
 * Mihon-exact `AboutScreen`:
 * `LogoHeader`, `Version` (tap copies full device & app diagnostics to clipboard),
 * `Legal` links, `Kurozora` directory & external links, centered primary-tinted social icon bar,
 * and subtle centered `© 2018–{year} Kurozora`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutSettingsScreen(
    appState: KurozoraAppState,
    state: SettingsState,
    viewModel: SettingsViewModel,
    highlightKey: String? = null,
    onHighlightConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR).coerceAtLeast(2026) }

    val versionSubtitle = buildString {
        append("${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
        state.appApiVersion?.takeIf { it.isNotBlank() }?.let { apiVer ->
            append(" · API v$apiVer")
        }
    }

    val openExternal: (String, String) -> Unit = { title, url ->
        if (!ExternalLinkUtils.openExternalUrl(context, url)) {
            appState.presentAlert("Unable to Open $title", "No browser or app was found to open:\n$url")
        }
    }

    val versionTitle = stringResource(R.string.settings_about_version)
    val tapDiagnosticsText = stringResource(R.string.settings_about_tap_diagnostics)
    val serverStatusTitle = stringResource(R.string.settings_about_server_status)
    val developerApiTitle = stringResource(R.string.settings_about_developer_api)

    val preferences = listOf<Preference>(
        Preference.PreferenceItem.CustomPreference(
            key = SettingsPrefKeys.ABOUT_LOGO,
            title = stringResource(R.string.app_name),
            content = {
                LogoHeader()
            },
        ),
        Preference.PreferenceItem.TextPreference(
            key = SettingsPrefKeys.ABOUT_VERSION,
            title = versionTitle,
            subtitle = "$versionSubtitle\n$tapDiagnosticsText",
            onClick = {
                val report = buildDeviceDiagnosticsReport(
                    context = context,
                    apiEndpoint = appState.appConfig?.apiEndpoint ?: "https://api.kurozora.app/v1",
                    apiVersion = state.appApiVersion,
                    useMock = appState.isMockKitMode,
                )
                val copied = ExternalLinkUtils.copyToClipboard(context, "Kurozora Diagnostics", report)
                viewModel.setStatusBanner(
                    message = if (copied) {
                        "Copied device & app diagnostics to clipboard."
                    } else {
                        "Could not access system clipboard."
                    },
                    isError = !copied,
                )
            },
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.settings_group_legal),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_PRIVACY_POLICY,
                    title = stringResource(R.string.settings_about_privacy_policy),
                    onClick = { appState.navigate("/legal/privacy-policy") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_TERMS_OF_USE,
                    title = stringResource(R.string.settings_about_terms_of_use),
                    onClick = { appState.navigate("/legal/terms-of-use") },
                ),
            ),
        ),
        Preference.PreferenceGroup(
            title = stringResource(R.string.app_name),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_TEAM,
                    title = stringResource(R.string.settings_about_team),
                    onClick = { appState.navigate("/team") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_PROJECTS,
                    title = stringResource(R.string.settings_about_open_source),
                    onClick = { appState.navigate("/projects") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_COMPARE,
                    title = stringResource(R.string.settings_about_compare),
                    onClick = { appState.navigate("/compare") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_PRESS_KIT,
                    title = stringResource(R.string.settings_about_press_kit),
                    onClick = { appState.navigate("/press-kit") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_CONTACT,
                    title = stringResource(R.string.settings_about_contact),
                    onClick = { appState.navigate("/contact") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_SERVER_STATUS,
                    title = serverStatusTitle,
                    subtitle = "status.kurozora.app",
                    widget = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open external link",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { openExternal(serverStatusTitle, "https://status.kurozora.app") },
                ),
                Preference.PreferenceItem.TextPreference(
                    key = SettingsPrefKeys.ABOUT_DEVELOPER_API,
                    title = developerApiTitle,
                    subtitle = "developer.kurozora.app",
                    widget = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open external link",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = { openExternal(developerApiTitle, "https://developer.kurozora.app") },
                ),
            ),
        ),
        Preference.PreferenceItem.CustomPreference(
            key = SettingsPrefKeys.ABOUT_SOCIAL_BAR,
            title = "Social Links",
            content = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KurozoraSocialLinks.forEach { link ->
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { openExternal(link.label, link.url) },
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    link.drawableRes != null -> Icon(
                                        painter = painterResource(link.drawableRes),
                                        contentDescription = link.label,
                                        tint = colors.tint,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    link.icon != null -> Icon(
                                        imageVector = link.icon,
                                        contentDescription = link.label,
                                        tint = colors.tint,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "© 2018–$currentYear Kurozora",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            },
        ),
    )

    PreferenceScreenContent(
        preferences = preferences,
        highlightKey = highlightKey,
        onHighlightConsumed = onHighlightConsumed,
    )
}
