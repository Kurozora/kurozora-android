package app.kurozora.ui.screens.feed.compose.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import app.kurozora.core.feed.contracts.FeedMediaUploadState
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.feed.media.ComposerMedia
import app.kurozora.core.feed.media.ComposerMediaRules
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage

/** Badges kept in Latin letters, as X and the web show them in every language. */
private const val ALT_BADGE = "ALT"
private const val GIF_BADGE = "GIF"

/**
 * The picked images in a row, as X shows them: tap one to describe it, ✕ to remove it. A
 * described image shows a filled ALT badge.
 */
@Composable
internal fun ComposerMediaRow(
    media: List<ComposerMedia>,
    onRemove: (String) -> Unit,
    onDescribe: (String) -> Unit,
    modifier: Modifier = Modifier,
    uploadStates: Map<String, FeedMediaUploadState> = emptyMap(),
    onRetryUpload: (String) -> Unit = {},
    onMove: ((from: Int, to: Int) -> Unit)? = null,
) {
    val tileHeight = if (media.size == 1) 200.dp else 156.dp
    LazyRow(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(media, key = { _, item -> item.uri }) { index, item ->
            MediaTile(
                media = item,
                position = index + 1,
                totalCount = media.size,
                height = tileHeight,
                uploadState = uploadStates[item.uri],
                onRemove = { onRemove(item.uri) },
                onDescribe = { onDescribe(item.uri) },
                onRetryUpload = { onRetryUpload(item.uri) },
                onMoveLeft = if (onMove != null && index > 0) ({ onMove(index, index - 1) }) else null,
                onMoveRight = if (onMove != null && index < media.lastIndex) ({ onMove(index, index + 1) }) else null,
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun MediaTile(
    media: ComposerMedia,
    position: Int,
    totalCount: Int,
    height: androidx.compose.ui.unit.Dp,
    uploadState: FeedMediaUploadState?,
    onRemove: () -> Unit,
    onDescribe: () -> Unit,
    onRetryUpload: () -> Unit,
    onMoveLeft: (() -> Unit)?,
    onMoveRight: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalKurozoraColors.current
    val shape = RoundedCornerShape(12.dp)
    val label = stringResource(R.string.feed_composer_image_n, position)
    val describe = stringResource(R.string.feed_composer_alt_edit)
    val widthModifier = if (totalCount == 1) {
        Modifier.widthIn(min = 140.dp, max = 280.dp)
    } else {
        Modifier.widthIn(min = 112.dp, max = 210.dp)
    }
    Box(
        modifier = modifier
            .height(height)
            .then(widthModifier)
            .clip(shape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, shape),
    ) {
        AsyncImage(
            model = media.uri,
            contentDescription = media.altText.ifBlank { label },
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .height(height)
                .then(widthModifier)
                .clickable(role = Role.Button, onClickLabel = describe, onClick = onDescribe),
        )
        when (uploadState) {
            is FeedMediaUploadState.Queued -> Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            is FeedMediaUploadState.Uploading -> Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { uploadState.fraction.coerceIn(0f, 1f) },
                    color = colors.tint,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                )
            }
            is FeedMediaUploadState.Failed -> Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(role = Role.Button, onClick = onRetryUpload),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.action_retry), tint = Color.White, modifier = Modifier.size(24.dp))
                    Text(stringResource(R.string.action_retry), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            else -> Unit
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(role = Role.Button, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.feed_composer_remove_image),
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        if (onMoveLeft != null || onMoveRight != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onMoveLeft != null) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .clickable(role = Role.Button, onClick = onMoveLeft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                if (onMoveRight != null) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .clickable(role = Role.Button, onClick = onMoveRight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Badge(
                text = if (media.hasAltText) "$ALT_BADGE ✓" else "+$ALT_BADGE",
                filled = media.hasAltText,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onDescribe)
                    .semantics { contentDescription = describe },
            )
            if (media.isGif) Badge(GIF_BADGE, filled = false)
        }
    }
}

@Composable
private fun Badge(text: String, filled: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    Text(
        text = text,
        color = if (filled) colors.btnTintedText else Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (filled) colors.tint else Color.Black.copy(alpha = 0.6f))
            .then(modifier)
            .heightIn(min = 24.dp)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Why the post cannot go out, such as an attachment the API does not take, and what to do about it. */
@Composable
internal fun ComposerBlockedNotice(message: String, modifier: Modifier = Modifier) {
    val colors = LocalKurozoraColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.bgSecondary, RoundedCornerShape(10.dp))
            .border(1.dp, colors.borderPrimary, RoundedCornerShape(10.dp))
            .padding(12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        Text(
            text = message,
            color = colors.textSecondary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Writing the description of [media], with the image above the field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComposerAltTextSheet(
    media: ComposerMedia,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    var text by rememberSaveable(media.uri) { mutableStateOf(media.altText) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.bgPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel), color = colors.textPrimary)
                }
                Text(
                    text = stringResource(R.string.feed_composer_alt_title),
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onSave(text) }) {
                    Text(stringResource(R.string.action_save), color = colors.tint, fontWeight = FontWeight.Bold)
                }
            }
            AsyncImage(
                model = media.uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(ComposerMediaRules.MAX_ALT_TEXT_LENGTH) },
                placeholder = { Text(stringResource(R.string.feed_composer_alt_hint)) },
                minLines = 3,
                maxLines = 6,
                supportingText = {
                    Text("${text.length}/${ComposerMediaRules.MAX_ALT_TEXT_LENGTH}", color = colors.textSecondary)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.tint,
                    unfocusedBorderColor = colors.borderPrimary,
                    cursorColor = colors.tint,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}
