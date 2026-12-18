package app.kurozora.ui.components.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.media.ProfileImageProcessor
import app.kurozora.core.settings.AndroidAppIconManager
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Discord-style bottom action sheet for changing, creating, reverting, or removing
 * a user's profile avatar or banner image.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileMediaActionSheet(
    target: StudioImageTarget,
    allowAnimatedGif: Boolean,
    hasExistingMedia: Boolean,
    hasPendingChange: Boolean,
    onDismiss: () -> Unit,
    onPickPhotoUri: (Uri) -> Unit,
    onOpenStudio: () -> Unit,
    onRemove: () -> Unit,
    onRevert: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = LocalKurozoraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerErrorRes by remember { mutableStateOf<Int?>(null) }

    val pickVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickerErrorRes = null
            onPickPhotoUri(uri)
        }
    }

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            pickerErrorRes = null
            onPickPhotoUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { captured ->
        val savedUriString = pendingCameraUriString
        pendingCameraUriString = null
        if (captured && !savedUriString.isNullOrBlank()) {
            pickerErrorRes = null
            onPickPhotoUri(Uri.parse(savedUriString))
        }
    }

    val titleRes = if (target == StudioImageTarget.AVATAR) {
        R.string.media_sheet_avatar_title
    } else {
        R.string.media_sheet_banner_title
    }
    val subtitleRes = if (allowAnimatedGif) {
        R.string.studio_photos_hint_gif
    } else {
        R.string.studio_photos_hint
    }
    val removeLabelRes = if (target == StudioImageTarget.AVATAR) {
        R.string.media_sheet_remove_avatar
    } else {
        R.string.media_sheet_remove_banner
    }
    val revertLabelRes = if (target == StudioImageTarget.AVATAR) {
        R.string.media_sheet_revert_avatar
    } else {
        R.string.media_sheet_revert_banner
    }
    val destructiveColor = if (colors.isLight) Color(0xFFDC2626) else Color(0xFFF87171)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.bgPrimary,
        contentColor = colors.textPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.38f)),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        ) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(titleRes),
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(subtitleRes),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }

            pickerErrorRes?.let { errRes ->
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(destructiveColor.copy(alpha = 0.14f))
                        .border(1.dp, destructiveColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = destructiveColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(errRes),
                        color = destructiveColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 16.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary grouped action card
            Surface(
                shape = KurozoraDimens.ShapeLg,
                color = colors.bgSecondary,
                border = BorderStroke(1.dp, colors.borderPrimary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MediaActionRow(
                        icon = Icons.Outlined.PhotoLibrary,
                        iconTint = colors.tint,
                        iconBadgeBg = colors.tint.copy(alpha = 0.14f),
                        title = stringResource(R.string.media_sheet_choose_gallery),
                        titleColor = colors.textPrimary,
                        onClick = {
                            pickerErrorRes = null
                            AndroidAppIconManager.suppressNextBackgroundApply()
                            val launchedPrimary = runCatching {
                                pickVisualMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }.isSuccess
                            if (!launchedPrimary) {
                                AndroidAppIconManager.suppressNextBackgroundApply()
                                val launchedFallback = runCatching {
                                    getContentFallbackLauncher.launch("image/*")
                                }.isSuccess
                                if (!launchedFallback) {
                                    pickerErrorRes = R.string.studio_picker_unavailable
                                }
                            }
                        },
                    )

                    HorizontalDivider(color = colors.borderPrimary, thickness = 1.dp)

                    MediaActionRow(
                        icon = Icons.Outlined.PhotoCamera,
                        iconTint = colors.tint,
                        iconBadgeBg = colors.tint.copy(alpha = 0.14f),
                        title = stringResource(R.string.media_sheet_take_photo),
                        titleColor = colors.textPrimary,
                        onClick = {
                            pickerErrorRes = null
                            val capturePair = runCatching {
                                ProfileImageProcessor.createCameraCaptureUri(context)
                            }.getOrNull()
                            if (capturePair == null) {
                                pickerErrorRes = R.string.studio_picker_unavailable
                            } else {
                                val captureUri = capturePair.first
                                pendingCameraUriString = captureUri.toString()
                                AndroidAppIconManager.suppressNextBackgroundApply()
                                val launched = runCatching {
                                    takePictureLauncher.launch(captureUri)
                                }.isSuccess
                                if (!launched) {
                                    pendingCameraUriString = null
                                    pickerErrorRes = R.string.studio_picker_unavailable
                                }
                            }
                        },
                    )

                    HorizontalDivider(color = colors.borderPrimary, thickness = 1.dp)

                    MediaActionRow(
                        icon = Icons.Outlined.AutoAwesome,
                        iconTint = colors.tint,
                        iconBadgeBg = colors.tint.copy(alpha = 0.14f),
                        title = stringResource(R.string.media_sheet_open_studio),
                        subtitle = stringResource(R.string.media_sheet_open_studio_desc),
                        titleColor = colors.textPrimary,
                        trailingChevron = true,
                        onClick = onOpenStudio,
                    )
                }
            }

            // Contextual secondary card (Revert pending change OR Remove existing media)
            if (hasPendingChange && onRevert != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = KurozoraDimens.ShapeLg,
                    color = colors.bgSecondary,
                    border = BorderStroke(1.dp, colors.borderPrimary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MediaActionRow(
                        icon = Icons.AutoMirrored.Outlined.Undo,
                        iconTint = colors.textPrimary,
                        iconBadgeBg = colors.textSecondary.copy(alpha = 0.14f),
                        title = stringResource(revertLabelRes),
                        titleColor = colors.textPrimary,
                        onClick = onRevert,
                    )
                }
            } else if (hasExistingMedia) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = KurozoraDimens.ShapeLg,
                    color = colors.bgSecondary,
                    border = BorderStroke(1.dp, colors.borderPrimary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MediaActionRow(
                        icon = Icons.Outlined.DeleteOutline,
                        iconTint = destructiveColor,
                        iconBadgeBg = destructiveColor.copy(alpha = 0.14f),
                        title = stringResource(removeLabelRes),
                        titleColor = destructiveColor,
                        onClick = onRemove,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaActionRow(
    icon: ImageVector,
    iconTint: Color,
    iconBadgeBg: Color,
    title: String,
    titleColor: Color,
    subtitle: String? = null,
    trailingChevron: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalKurozoraColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBadgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailingChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
