package app.kurozora.ui.screens.profile.settings.family

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.core.util.PasswordPolicyValidator
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.security.PasswordRequirementsChecklist
import app.kurozora.ui.screens.profile.edit.EditProfileValidator
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CHILD_EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

/**
 * Native Create Child Account screen (`/settings/account/family/create` and `/sign-up/child`
 * for authenticated adult accounts).
 */
@Composable
fun CreateChildAccountScreen(
    appState: KurozoraAppState,
    viewModel: FamilySettingsViewModel = kurozoraViewModel(),
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()

    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var avatarBytes by remember { mutableStateOf<ByteArray?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val data = stream.readBytes()
                        if (data.size <= 5 * 1024 * 1024) data else null
                    }
                }.getOrNull()
            }
            if (bytes != null && bytes.isNotEmpty()) {
                avatarBytes = bytes
            }
        }
    }

    val cleanUsername = username.removePrefix("@").trim()
    val cleanEmail = email.trim()
    val isUsernameValid = EditProfileValidator.isValidUsername(cleanUsername)
    val isEmailValid = CHILD_EMAIL_REGEX.matches(cleanEmail)
    val isPasswordValid = PasswordPolicyValidator.evaluate(password).isValid
    val passwordsMatch = confirmPassword.isNotEmpty() && password == confirmPassword
    val showMismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val canCreate = !state.isMutating && isUsernameValid && isEmailValid && isPasswordValid && passwordsMatch

    val errorTextColor = if (colors.isLight) Color(0xFFB91C1C) else Color(0xFFFCA5A5)
    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedContainerColor = colors.bgSecondary,
        unfocusedContainerColor = colors.bgSecondary,
        cursorColor = colors.tint,
        focusedBorderColor = colors.tint,
        unfocusedBorderColor = colors.borderPrimary,
        errorBorderColor = colors.dangerRed,
        focusedLabelColor = colors.tint,
        unfocusedLabelColor = colors.textSecondary,
        errorLabelColor = errorTextColor,
    )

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
                IconButton(
                    onClick = { appState.navigateBack() },
                    enabled = !state.isMutating,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.family_create_child_title),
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = stringResource(R.string.family_create_child_subtitle),
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )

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

                // Optional avatar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeMd)
                        .clickable(enabled = !state.isMutating) {
                            AndroidAppIconManager.suppressNextBackgroundApply()
                            avatarPicker.launch("image/*")
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddAPhoto,
                        contentDescription = null,
                        tint = colors.tint,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (avatarBytes != null) {
                            stringResource(R.string.auth_avatar_selected)
                        } else {
                            stringResource(R.string.auth_avatar_optional)
                        },
                        color = if (avatarBytes != null) colors.textPrimary else colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    if (avatarBytes != null) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = colors.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { avatarBytes = null },
                        )
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.removePrefix("@").take(30) },
                    label = { Text(stringResource(R.string.auth_username)) },
                    prefix = { Text("@", color = colors.textSecondary) },
                    singleLine = true,
                    enabled = !state.isMutating,
                    isError = username.isNotEmpty() && !isUsernameValid,
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.take(254) },
                    label = { Text(stringResource(R.string.auth_email)) },
                    singleLine = true,
                    enabled = !state.isMutating,
                    isError = email.isNotEmpty() && !isEmailValid,
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(PasswordPolicyValidator.MAX_LENGTH + 1) },
                    label = { Text(stringResource(R.string.auth_password)) },
                    singleLine = true,
                    enabled = !state.isMutating,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = colors.textSecondary,
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                PasswordRequirementsChecklist(password = password)

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it.take(PasswordPolicyValidator.MAX_LENGTH + 1) },
                    label = { Text(stringResource(R.string.auth_confirm_password)) },
                    singleLine = true,
                    enabled = !state.isMutating,
                    isError = showMismatch,
                    visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                            Icon(
                                imageVector = if (showConfirmPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null,
                                tint = colors.textSecondary,
                            )
                        }
                    },
                    supportingText = if (showMismatch) {
                        {
                            Text(
                                text = stringResource(R.string.change_password_mismatch),
                                color = errorTextColor,
                                fontSize = 12.sp,
                            )
                        }
                    } else null,
                    shape = RoundedCornerShape(12.dp),
                    colors = textFieldColors,
                    textStyle = TextStyle(fontSize = 15.sp, color = colors.textPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeMd)
                        .background(if (canCreate) colors.tint else colors.tint.copy(alpha = 0.4f))
                        .clickable(enabled = canCreate) {
                            viewModel.createChildAccount(
                                username = cleanUsername,
                                email = cleanEmail,
                                password = password,
                                profileImage = avatarBytes,
                            ) {
                                appState.navigateBack()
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
                            text = stringResource(R.string.family_create_child_btn),
                            color = colors.btnTintedText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
