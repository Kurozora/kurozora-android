package app.kurozora.ui.screens.profile.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.SettingsManager
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.security.IdentityConfirmationDialog
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kurozorakit.data.models.passkey.Passkey
import org.koin.core.context.GlobalContext

/**
 * Native Passkey Management screen (`/settings/account/passkeys`):
 * lists registered passkeys, registers new passkeys via Android Credential Manager,
 * and deletes existing passkeys with unified identity confirmation.
 */
@Composable
fun PasskeysSettingsScreen(
    appState: KurozoraAppState,
    viewModel: PasskeysSettingsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val state by viewModel.state.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var newPasskeyName by remember { mutableStateOf(viewModel.defaultPasskeyName()) }
    var pendingDeletePasskey by remember { mutableStateOf<Passkey?>(null) }

    val settingsManager = remember {
        GlobalContext.getOrNull()?.getOrNull<SettingsManager>()
    }

    LaunchedEffect(appState.currentUserId) {
        viewModel.loadPasskeys(forceRefresh = true)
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
                    text = stringResource(R.string.passkeys_title),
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
                // Overview + Add Passkey CTA
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeXl)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.tint.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VpnKey,
                                contentDescription = null,
                                tint = colors.tint,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.passkeys_header_title),
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = stringResource(R.string.passkeys_header_desc),
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                        }
                    }

                    val isSupported = viewModel.client.isSupported
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeMd)
                            .background(if (isSupported && !state.isMutating) colors.tint else colors.tint.copy(alpha = 0.4f))
                            .clickable(enabled = isSupported && !state.isMutating) {
                                newPasskeyName = viewModel.defaultPasskeyName()
                                viewModel.clearIdentityError()
                                showAddDialog = true
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.isMutating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.btnTintedText,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = colors.btnTintedText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = if (isSupported) {
                                    stringResource(R.string.passkeys_add_btn)
                                } else {
                                    stringResource(R.string.passkey_unsupported_error)
                                },
                                color = colors.btnTintedText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeLg)
                            .background(colors.dangerRed.copy(alpha = 0.14f))
                            .border(1.dp, colors.dangerRed.copy(alpha = 0.5f), KurozoraDimens.ShapeLg)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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

                if (state.isLoading && state.passkeys.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = colors.tint,
                        )
                    }
                } else if (state.passkeys.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KurozoraDimens.ShapeXl)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.passkeys_empty_title),
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.passkeys_empty_desc),
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.passkeys.forEach { passkey ->
                            val createdDate = passkey.attributes.createdAt?.let { ts ->
                                Instant.fromEpochSeconds(ts).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
                            }
                            val lastUsedDate = passkey.attributes.lastUsedAt?.let { ts ->
                                Instant.fromEpochSeconds(ts).toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(KurozoraDimens.ShapeXl)
                                    .background(colors.bgSecondary)
                                    .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(colors.tint.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Key,
                                        contentDescription = null,
                                        tint = colors.tint,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = passkey.attributes.name.ifBlank { stringResource(R.string.passkeys_unnamed) },
                                        color = colors.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!createdDate.isNullOrBlank()) {
                                        Text(
                                            text = stringResource(R.string.passkeys_added_date, createdDate),
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Text(
                                        text = if (!lastUsedDate.isNullOrBlank()) {
                                            stringResource(R.string.passkeys_last_used_date, lastUsedDate)
                                        } else {
                                            stringResource(R.string.passkeys_never_used)
                                        },
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.clearIdentityError()
                                        pendingDeletePasskey = passkey
                                    },
                                    enabled = !state.isMutating,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = colors.dangerRed,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAddDialog) {
        IdentityConfirmationDialog(
            title = stringResource(R.string.passkeys_add_btn),
            passwordMessage = stringResource(R.string.passkeys_add_password_desc),
            passkeyMessage = stringResource(R.string.passkeys_add_passkey_desc),
            confirmButtonLabel = stringResource(R.string.action_continue),
            isDestructive = false,
            passkeyIsEnabled = appState.isPasskeyEnabled,
            kurozoraKit = viewModel.kit,
            passkeyClient = viewModel.client,
            settingsManager = settingsManager,
            isSubmitting = state.isMutating,
            externalError = state.identityErrorMessage,
            extraHeaderContent = {
                OutlinedTextField(
                    value = newPasskeyName,
                    onValueChange = { newPasskeyName = it.take(60) },
                    label = { Text(stringResource(R.string.passkeys_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedContainerColor = colors.bgPrimary,
                        unfocusedContainerColor = colors.bgPrimary,
                        cursorColor = colors.tint,
                        focusedBorderColor = colors.tint,
                        unfocusedBorderColor = colors.borderPrimary,
                        focusedLabelColor = colors.tint,
                        unfocusedLabelColor = colors.textSecondary,
                    ),
                    textStyle = TextStyle(fontSize = 14.sp, color = colors.textPrimary),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            onConfirmed = { identity ->
                viewModel.addPasskey(
                    context = context,
                    identity = identity,
                    name = newPasskeyName,
                    onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                    onAdded = { showAddDialog = false },
                )
            },
            onDismiss = {
                viewModel.clearIdentityError()
                showAddDialog = false
            },
        )
    }

    pendingDeletePasskey?.let { passkey ->
        val label = passkey.attributes.name.ifBlank { stringResource(R.string.passkeys_unnamed) }
        IdentityConfirmationDialog(
            title = stringResource(R.string.passkeys_delete_title),
            passwordMessage = stringResource(R.string.passkeys_delete_password_desc, label),
            passkeyMessage = stringResource(R.string.passkeys_delete_passkey_desc, label),
            confirmButtonLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            passkeyIsEnabled = appState.isPasskeyEnabled,
            kurozoraKit = viewModel.kit,
            passkeyClient = viewModel.client,
            settingsManager = settingsManager,
            isSubmitting = state.isMutating,
            externalError = state.identityErrorMessage,
            onConfirmed = { identity ->
                viewModel.deletePasskey(
                    credentialId = passkey.id,
                    identity = identity,
                    onSyncedUser = { appState.syncUpdatedUserProfile(it) },
                ) {
                    pendingDeletePasskey = null
                }
            },
            onDismiss = {
                viewModel.clearIdentityError()
                pendingDeletePasskey = null
            },
        )
    }
}
