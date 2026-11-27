package app.kurozora.ui.screens.welcome

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.screens.auth.AuthInputField
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * `WelcomeScreen` & `EditorialAndUtilityScreen` matching `kurozora-android` `ui/screens/welcome/WelcomeScreen.kt`
 * and `https://kurozora.app/welcome`, `/compare`, `/team`, `/projects`, `/contact`, `/press-kit`,
 * `/kb/iap`, `/kb/personalization`, `/legal/privacy-policy`, `/legal/terms-of-use`, and `404`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    pageSlug: String = "welcome",
    appState: KurozoraAppState,
    viewModel: WelcomeViewModel = kurozoraViewModel()
) {
    LaunchedEffect(pageSlug) {
        viewModel.setPageSlug(pageSlug)
    }

    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (state.pageSlug) {
                "compare" -> {
                    Text(stringResource(R.string.compare_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        stringResource(R.string.compare_subtitle),
                        color = colors.textSecondary,
                        fontSize = 14.sp
                    )
                    val comparisonFeatures = listOf(
                        "Track anime episode by episode" to "Mark individual episodes or entire seasons as watched with instant air-time countdowns.",
                        "Track manga & light novels" to "3D book-cover library with reading progress and publication schedules.",
                        "Track games" to "First-class Japanese visual novel, JRPG, and game database integrated alongside anime & manga.",
                        "Synced song lyrics & Romaji" to "Word-by-word karaoke lyrics with one-tap Romaji pronunciation and translations.",
                        "Listen along with music previews & links" to "Play 30-second audio previews and synced lyrics right inside the app, or jump straight to your preferred music streaming app.",
                        "100% Open-Source & Ad-Free" to "No intrusive ads or data selling—source code publicly available on GitHub."
                    )
                    comparisonFeatures.forEachIndexed { idx, (feat, desc) ->
                        val isOpen = state.expandedFaqIndex == idx
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .clickable { viewModel.toggleFaq(idx) }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(feat, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("Kurozora: ✓", color = colors.successGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            if (isOpen) {
                                Text(desc, color = colors.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }

                "welcome" -> {
                    Text(stringResource(R.string.welcome_hero_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.welcome_hero_sub), color = colors.textSecondary, fontSize = 14.sp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.kurozora_on_device),
                            contentDescription = "Kurozora",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { appState.navigate("/") }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(stringResource(R.string.welcome_explore_btn), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                .clickable { appState.navigate("/compare") }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(stringResource(R.string.welcome_compare_btn), color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    val faqs = listOf(
                        stringResource(R.string.welcome_faq_q1) to stringResource(R.string.welcome_faq_a1),
                        stringResource(R.string.welcome_faq_q2) to stringResource(R.string.welcome_faq_a2),
                        stringResource(R.string.welcome_faq_q3) to stringResource(R.string.welcome_faq_a3)
                    )
                    faqs.forEachIndexed { idx, (q, a) ->
                        val open = state.expandedFaqIndex == idx
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .clickable { viewModel.toggleFaq(idx) }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(q, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = colors.tint)
                            }
                            if (open) {
                                Text(a, color = colors.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }

                "team" -> {
                    Text(stringResource(R.string.settings_about_team), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.team_subtitle), color = colors.textSecondary, fontSize = 14.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        data class TeamMember(val name: String, val handle: String, val role: String, val userId: String? = null)
                        listOf(
                            TeamMember("Kirito", "@kirito", "Founder, Lead iOS, Web & API Developer", userId = "2"),
                            TeamMember("Kuro-chan", "@kuro-chan", "Official Mascot & Community Assistant"),
                            TeamMember("Fejrix", "@fejrix", "Core Contributor & Moderator"),
                            TeamMember("Shiina", "@shiina", "Catalog Curator & Designer"),
                            TeamMember("Lynxes", "@lynxes", "Contributor"),
                            TeamMember("Usopp", "@usopp", "Past Contributor")
                        ).forEach { member ->
                            Column(
                                modifier = Modifier
                                    .width(220.dp)
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                    .clickable {
                                        if (member.userId != null) {
                                            appState.navigate("/profile/${member.userId}")
                                        } else {
                                            appState.navigateToSearch(member.name)
                                        }
                                    }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(member.name, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(isolateLtr(member.handle), color = colors.tint, fontSize = 12.sp)
                                Text(member.role, color = colors.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                "projects" -> {
                    Text(stringResource(R.string.projects_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    data class OpenSourceProject(val name: String, val lang: String, val desc: String, val repoUrl: String)
                    listOf(
                        OpenSourceProject("Kurozora Web", "PHP / Laravel / Livewire / Tailwind", "The public website powering https://kurozora.app.", "https://github.com/Kurozora/kurozora-web"),
                        OpenSourceProject("Kurozora Android", "Kotlin / Jetpack Compose", "Native Android client recreating the Kurozora experience.", "https://github.com/Kurozora/kurozora-android"),
                        OpenSourceProject("KurozoraKit", "Swift / Kotlin SDK", "Official API wrapper for the Kurozora v1 REST API.", "https://github.com/Kurozora/kurozorakit-android"),
                        OpenSourceProject("Kurozora Discord Bot", "TypeScript / Node.js", "Community Discord bot for anime lookups and notifications.", "https://github.com/Kurozora")
                    ).forEach { project ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .clickable {
                                    if (!ExternalLinkUtils.openExternalUrl(context, project.repoUrl)) {
                                        appState.presentAlert("Unable to Open Repository", "No browser was found to open:\n${project.repoUrl}")
                                    }
                                }
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${project.name} ↗", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text(project.lang, color = colors.tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(project.desc, color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                }

                "contact" -> {
                    Text(stringResource(R.string.contact_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.contact_kb_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            stringResource(R.string.kb_iap_title) to "/kb/iap",
                            stringResource(R.string.kb_personalization_title) to "/kb/personalization",
                            stringResource(R.string.press_kit_title) to "/press-kit",
                            stringResource(R.string.settings_about_privacy_policy) to "/legal/privacy-policy",
                            stringResource(R.string.settings_about_terms_of_use) to "/legal/terms-of-use"
                        ).forEach { (lbl, route) ->
                            Box(
                                modifier = Modifier
                                    .clip(KurozoraDimens.ShapeLg)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeLg)
                                    .clickable { appState.navigate(route) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(lbl, color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Text(stringResource(R.string.contact_email_title), color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    AuthInputField(stringResource(R.string.contact_subject), stringResource(R.string.contact_subject_placeholder), state.contactSubject) { viewModel.updateContactSubject(it) }
                    AuthInputField(stringResource(R.string.contact_body), stringResource(R.string.contact_body_placeholder), state.contactBody) { viewModel.updateContactBody(it) }
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeMd)
                            .background(colors.tint)
                            .clickable {
                                val opened = ExternalLinkUtils.openEmailComposer(
                                    context = context,
                                    recipient = "kurozoraapp@gmail.com",
                                    subject = state.contactSubject.ifBlank { "Kurozora Support Inquiry" },
                                    body = state.contactBody,
                                )
                                if (!opened) {
                                    appState.presentAlert(
                                        "No Email App Found",
                                        "You can contact Kurozora directly at kurozoraapp@gmail.com."
                                    )
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(stringResource(R.string.contact_send_email), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                "press-kit" -> {
                    Text(stringResource(R.string.press_kit_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(stringResource(R.string.press_kit_subtitle), color = colors.textSecondary, fontSize = 14.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kurozora_app_icon),
                                contentDescription = stringResource(R.string.settings_app_icon),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(KurozoraDimens.ShapeXl)
                            )
                            Text(stringResource(R.string.settings_app_icon), color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.press_kit_app_icon_sub), color = colors.textSecondary, fontSize = 11.sp)
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(KurozoraDimens.ShapeXl)
                                .background(colors.bgSecondary)
                                .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kurozora_logo),
                                contentDescription = stringResource(R.string.press_kit_brand_emblem),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(72.dp)
                            )
                            Text(stringResource(R.string.press_kit_brand_emblem), color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.press_kit_brand_emblem_sub), color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(
                            "Kurozora Slate" to "#353A50",
                            "Kurozora Secondary" to "#454F63",
                            "Kurozora Tertiary" to "#667286",
                            "Kurozora Orange Tint" to "#FF9300",
                            "Primary Text" to "#EEEEEE",
                            "Secondary Text" to "#AFAFAF"
                        ).forEach { (name, hex) ->
                            Column(
                                modifier = Modifier
                                    .width(160.dp)
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(name, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(hex, color = colors.tint, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }

                "kb-iap" -> {
                    Text(stringResource(R.string.kb_iap_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        stringResource(R.string.kb_iap_body),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }

                "kb-personalization" -> {
                    Text(stringResource(R.string.kb_personalization_title), color = colors.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        stringResource(R.string.kb_personalization_body),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 21.sp
                    )
                }

                "privacy-policy", "terms-of-use" -> {
                    val isPrivacy = state.pageSlug == "privacy-policy"
                    val docTitle = if (isPrivacy) stringResource(R.string.settings_about_privacy_policy) else stringResource(R.string.settings_about_terms_of_use)
                    Text(
                        text = docTitle,
                        color = colors.textPrimary,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    state.apiVersion?.takeIf { it.isNotBlank() }?.let { apiVer ->
                        Text(
                            text = "Kurozora API v$apiVer",
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    when {
                        state.isLegalLoading && state.legalContent.isNullOrBlank() -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                Text(stringResource(R.string.legal_loading_fmt, docTitle), color = colors.textSecondary, fontSize = 13.sp)
                            }
                        }

                        !state.legalContent.isNullOrBlank() -> {
                            val blocks = remember(state.legalContent) {
                                parseLegalBlocks(state.legalContent.orEmpty())
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                blocks.forEach { block ->
                                    when (block) {
                                        is LegalTextBlock.Heading -> Text(
                                            text = block.text,
                                            color = colors.textPrimary,
                                            fontSize = if (block.level <= 2) 17.sp else 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 22.sp,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                        is LegalTextBlock.Bullet -> Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(start = 6.dp)
                                        ) {
                                            Text("•", color = colors.tint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = block.text,
                                                color = colors.textSecondary,
                                                fontSize = 14.sp,
                                                lineHeight = 20.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        is LegalTextBlock.Paragraph -> Text(
                                            text = block.text,
                                            color = colors.textSecondary,
                                            fontSize = 14.sp,
                                            lineHeight = 21.sp
                                        )
                                    }
                                }
                            }
                        }

                        state.legalError != null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeXl)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = state.legalError ?: "Unable to load $docTitle.",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeMd)
                                            .background(colors.tint)
                                            .clickable { viewModel.retryLegalDocument() }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(stringResource(R.string.action_retry).uppercase(), color = colors.btnTintedText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(KurozoraDimens.ShapeMd)
                                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                                            .clickable {
                                                val webUrl = if (isPrivacy) "https://kurozora.app/legal/privacy-policy" else "https://kurozora.app/legal/terms-of-use"
                                                ExternalLinkUtils.openExternalUrl(context, webUrl)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(stringResource(R.string.legal_open_on_web), color = colors.tint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // 404 Not Found Template
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.kurozora_no_signal),
                            contentDescription = "404",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        )
                        Text(
                            text = "404",
                            color = colors.textPrimary,
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Black
                        )
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(4.dp)
                                .background(colors.tint)
                        )
                        Text(
                            text = stringResource(R.string.error_404_message),
                            color = colors.textSecondary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Light,
                            lineHeight = 32.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeMd)
                                .background(colors.tint)
                                .clickable { appState.navigate("/") }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.error_404_go_home),
                                color = colors.btnTintedText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) },
            onExternalLink = { title, url ->
                if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                    appState.presentAlert("Unable to Open $title", "No app was found to open:\n$url")
                }
            }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}

internal sealed class LegalTextBlock {
    data class Heading(val text: String, val level: Int = 2) : LegalTextBlock()
    data class Bullet(val text: String) : LegalTextBlock()
    data class Paragraph(val text: String) : LegalTextBlock()
}

internal fun parseLegalBlocks(rawText: String): List<LegalTextBlock> {
    if (rawText.isBlank()) return emptyList()

    // Normalize common HTML tags into line-delimited Markdown-like blocks before stripping residual tags
    val normalized = rawText
        .replace("\r\n", "\n")
        .replace(Regex("(?i)<h1[^>]*>"), "\n# ")
        .replace(Regex("(?i)<h2[^>]*>"), "\n## ")
        .replace(Regex("(?i)<h[3-6][^>]*>"), "\n### ")
        .replace(Regex("(?i)</h[1-6]>"), "\n")
        .replace(Regex("(?i)<li[^>]*>"), "\n- ")
        .replace(Regex("(?i)</li>"), "\n")
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p>|</div>|</section>"), "\n\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")

    val blocks = mutableListOf<LegalTextBlock>()
    val paragraphBuffer = StringBuilder()

    fun flushParagraph() {
        val text = cleanMarkdownInline(paragraphBuffer.toString().trim())
        if (text.isNotEmpty()) {
            blocks += LegalTextBlock.Paragraph(text)
        }
        paragraphBuffer.clear()
    }

    for (rawLine in normalized.lines()) {
        val line = rawLine.trim()
        when {
            line.isEmpty() -> flushParagraph()
            line.startsWith("### ") -> {
                flushParagraph()
                val text = cleanMarkdownInline(line.removePrefix("### ").trim())
                if (text.isNotEmpty()) blocks += LegalTextBlock.Heading(text, level = 3)
            }
            line.startsWith("## ") -> {
                flushParagraph()
                val text = cleanMarkdownInline(line.removePrefix("## ").trim())
                if (text.isNotEmpty()) blocks += LegalTextBlock.Heading(text, level = 2)
            }
            line.startsWith("# ") -> {
                flushParagraph()
                val text = cleanMarkdownInline(line.removePrefix("# ").trim())
                if (text.isNotEmpty()) blocks += LegalTextBlock.Heading(text, level = 1)
            }
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                flushParagraph()
                val text = cleanMarkdownInline(line.drop(2).trim())
                if (text.isNotEmpty()) blocks += LegalTextBlock.Bullet(text)
            }
            else -> {
                if (paragraphBuffer.isNotEmpty()) paragraphBuffer.append(' ')
                paragraphBuffer.append(line)
            }
        }
    }
    flushParagraph()

    return blocks
}

private fun cleanMarkdownInline(text: String): String = text
    .replace(Regex("\\[([^\\]]+)]\\(([^)]+)\\)"), "$1 ($2)")
    .replace("**", "")
    .replace("__", "")
    .replace(Regex("\\s{2,}"), " ")
    .trim()
