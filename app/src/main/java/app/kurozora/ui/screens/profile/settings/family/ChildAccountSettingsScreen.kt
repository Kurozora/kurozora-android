package app.kurozora.ui.screens.profile.settings.family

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.auth.AndroidPasskeyCredentialClient
import app.kurozora.core.auth.PasskeyCredentialClient
import app.kurozora.core.settings.SettingsManager
import app.kurozora.core.util.isolateLtr
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.KurozoraCircularPortrait
import app.kurozora.ui.components.security.IdentityConfirmationDialog
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kurozorakit.data.enums.RatingStyle
import kurozorakit.data.models.user.family.ChildAccountUpdate
import org.koin.core.context.GlobalContext

private val CHILD_LANGUAGES = listOf(
    "en" to "English",
    "tr" to "Türkçe",
    "ja" to "日本語",
    "es" to "Español",
    "de" to "Deutsch",
    "fr" to "Français",
    "ar" to "العربية",
)

private val COMMON_TIMEZONES = listOf(
    "UTC",
    "America/New_York",
    "America/Chicago",
    "America/Los_Angeles",
    "Europe/London",
    "Europe/Berlin",
    "Europe/Paris",
    "Europe/Istanbul",
    "Asia/Tokyo",
    "Asia/Seoul",
    "Australia/Sydney",
)

/**
 * Native Child Account Settings screen (`/settings/account/family/{childId}`)
 * for managing a child account's TV rating, language, timezone, rating style, or disconnecting it.
 */
@Composable
fun ChildAccountSettingsScreen(
    childId: String,
    appState: KurozoraAppState,
    viewModel: FamilySettingsViewModel = kurozoraViewModel(),
) {
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    LaunchedEffect(childId) {
        if (state.children.none { it.id == childId }) {
            viewModel.loadFamily(forceRefresh = true)
        }
    }

    val child = remember(state.children, childId) {
        state.children.firstOrNull { it.id == childId }
    }

    var selectedTvRating by remember(child?.id) {
        mutableIntStateOf(child?.attributes?.preferredTVRating ?: 3)
    }
    var selectedLanguage by remember(child?.id) {
        mutableStateOf(child?.attributes?.preferredLanguage?.ifBlank { "en" } ?: "en")
    }
    var selectedTimezone by remember(child?.id) {
        mutableStateOf(child?.attributes?.preferredTimezone?.ifBlank { "UTC" } ?: "UTC")
    }
    var selectedRatingStyle by remember(child?.id) {
        mutableStateOf(child?.attributes?.ratingStyle ?: RatingStyle.standard)
    }
    var savedBannerVisible by remember { mutableStateOf(false) }
    var showDisconnectDialog by remember { mutableStateOf(false) }

    val passkeyClient = remember {
        GlobalContext.getOrNull()?.getOrNull<PasskeyCredentialClient>() ?: AndroidPasskeyCredentialClient()
    }
    val settingsManager = remember {
        GlobalContext.getOrNull()?.getOrNull<SettingsManager>()
    }

    val parentRating = appState.currentUser?.attributes?.preferredTVRating
    val allowedRatings = remember(parentRating, child?.attributes?.preferredTVRating) {
        FamilyTvRatingRules.allowedRatingsForChild(
            parentPreferredRating = parentRating,
            childCurrentRating = child?.attributes?.preferredTVRating,
        )
    }
    val timezoneOptions = remember(selectedTimezone) {
        if (selectedTimezone in COMMON_TIMEZONES) COMMON_TIMEZONES else listOf(selectedTimezone) + COMMON_TIMEZONES
    }

    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgPrimary)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(colors.bgPrimary)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { appState.navigateBack() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = child?.attributes?.username?.ifBlank { stringResource(R.string.family_child_settings_title) }
                        ?: stringResource(R.string.family_child_settings_title),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )
            }
            HorizontalDivider(color = colors.borderPrimary)
        }

        if (child == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(color = colors.tint)
                } else {
                    Text(
                        text = stringResource(R.string.family_child_not_found),
                        color = colors.textSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    KurozoraCircularPortrait(
                        imageUrl = child.attributes.profile?.url,
                        name = child.attributes.username.ifBlank { child.attributes.slug },
                        primaryColor = colors.tint,
                        size = 56.dp,
                        focalX = child.attributes.profile?.focalX,
                        focalY = child.attributes.profile?.focalY,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = child.attributes.username.ifBlank { child.attributes.slug },
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (child.attributes.emailIsVerified == false) {
                            Text(
                                text = stringResource(R.string.family_child_pending_verification),
                                color = Color(0xFFF59E0B),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        } else {
                            Text(
                                text = isolateLtr("@${child.attributes.slug}"),
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }

                if (savedBannerVisible) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.successGreen.copy(alpha = 0.14f))
                            .border(1.dp, colors.successGreen.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = colors.successGreen,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.family_child_saved),
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                        )
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = colors.dangerRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = errorTextColor,
                            fontSize = 13.sp,
                        )
                    }
                }

                // 1. TV Rating selector
                ChildDropdownField(
                    label = stringResource(R.string.settings_tv_rating),
                    selectedLabel = FamilyTvRatingRules.labelForRating(selectedTvRating),
                    options = allowedRatings.map { it to FamilyTvRatingRules.labelForRating(it) },
                    onSelect = {
                        selectedTvRating = it
                        savedBannerVisible = false
                    },
                )

                // 2. Preferred Language
                ChildDropdownField(
                    label = stringResource(R.string.settings_app_language),
                    selectedLabel = CHILD_LANGUAGES.firstOrNull { it.first == selectedLanguage }?.second ?: selectedLanguage,
                    options = CHILD_LANGUAGES,
                    onSelect = {
                        selectedLanguage = it
                        savedBannerVisible = false
                    },
                )

                // 3. Preferred Timezone
                ChildDropdownField(
                    label = stringResource(R.string.settings_timezone),
                    selectedLabel = selectedTimezone,
                    options = timezoneOptions.map { it to it },
                    onSelect = {
                        selectedTimezone = it
                        savedBannerVisible = false
                    },
                )

                // 4. Rating Style
                val ratingStyles = listOf(
                    RatingStyle.quickReaction to stringResource(R.string.rating_style_quick),
                    RatingStyle.standard to stringResource(R.string.rating_style_standard),
                    RatingStyle.detailed to stringResource(R.string.rating_style_detailed),
                )
                ChildDropdownField(
                    label = stringResource(R.string.settings_rating_style),
                    selectedLabel = ratingStyles.firstOrNull { it.first == selectedRatingStyle }?.second
                        ?: stringResource(R.string.rating_style_standard),
                    options = ratingStyles,
                    onSelect = {
                        selectedRatingStyle = it
                        savedBannerVisible = false
                    },
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (!state.isMutating) colors.tint else colors.tint.copy(alpha = 0.45f))
                        .clickable(enabled = !state.isMutating) {
                            viewModel.updateChildAccount(
                                childId = child.id,
                                update = ChildAccountUpdate(
                                    preferredLanguage = selectedLanguage,
                                    preferredTVRating = selectedTvRating,
                                    preferredTimezone = selectedTimezone,
                                    ratingStyle = selectedRatingStyle,
                                ),
                            ) {
                                savedBannerVisible = true
                            }
                        }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isMutating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.btnTintedText,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.action_save),
                            color = colors.btnTintedText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                HorizontalDivider(color = colors.borderPrimary)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .border(1.dp, colors.dangerRed.copy(alpha = 0.6f), KurozoraDimens.ShapeMd)
                        .background(colors.dangerRed.copy(alpha = 0.10f))
                        .clickable(enabled = !state.isMutating) {
                            viewModel.clearIdentityError()
                            showDisconnectDialog = true
                        }
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LinkOff,
                        contentDescription = null,
                        tint = colors.dangerRed,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.family_disconnect_btn),
                        color = colors.dangerRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    if (showDisconnectDialog && child != null) {
        val childName = child.attributes.username.ifBlank { "@${child.attributes.slug}" }
        IdentityConfirmationDialog(
            title = stringResource(R.string.family_disconnect_confirm_title),
            passwordMessage = stringResource(R.string.family_disconnect_password_desc, childName),
            passkeyMessage = stringResource(R.string.family_disconnect_passkey_desc, childName),
            confirmButtonLabel = stringResource(R.string.family_disconnect_btn),
            isDestructive = true,
            passkeyIsEnabled = appState.isPasskeyEnabled,
            kurozoraKit = viewModel.kit,
            passkeyClient = passkeyClient,
            settingsManager = settingsManager,
            isSubmitting = state.isMutating,
            externalError = state.identityErrorMessage,
            onConfirmed = { identity ->
                viewModel.disconnectChildAccount(child.id, identity) {
                    showDisconnectDialog = false
                    appState.navigateBack()
                }
            },
            onDismiss = {
                viewModel.clearIdentityError()
                showDisconnectDialog = false
            },
        )
    }
}

@Composable
private fun <T> ChildDropdownField(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KurozoraDimens.ShapeMd)
                    .background(colors.bgSecondary)
                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                    .clickable { expanded = true }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = selectedLabel,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(colors.bgSecondary),
            ) {
                options.forEach { (value, optionLabel) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = optionLabel,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
}
