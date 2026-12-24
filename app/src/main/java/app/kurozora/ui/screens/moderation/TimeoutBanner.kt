package app.kurozora.ui.screens.moderation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.ui.R
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import kotlinx.coroutines.delay
import kurozorakit.data.models.user.timeout.Timeout

/**
 * Live countdown banner shown on a timed-out user's own profile (and to moderators viewing it),
 * as well as inside Account Settings.
 */
@Composable
fun TimeoutBanner(
    timeout: Timeout,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onExpired: (() -> Unit)? = null,
) {
    val colors = LocalKurozoraColors.current
    var nowEpochSec by remember(timeout.id, timeout.attributes.expiresAtTimestamp, timeout.attributes.isPermanent) {
        mutableLongStateOf(System.currentTimeMillis() / 1000L)
    }

    LaunchedEffect(timeout.id, timeout.attributes.expiresAtTimestamp, timeout.attributes.isPermanent) {
        while (true) {
            val current = System.currentTimeMillis() / 1000L
            nowEpochSec = current
            val nextDelay = timeout.nextCountdownRefreshDelayMillis(current)
            if (nextDelay == null) {
                if (!timeout.attributes.isPermanent && timeout.attributes.expiresAtTimestamp != null) {
                    onExpired?.invoke()
                }
                break
            }
            delay(nextDelay)
        }
    }

    val countdown = timeout.computeCountdown(nowEpochSec)
    val label = formatCountdownLabel(countdown)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(KurozoraDimens.ShapeLg)
            .background(colors.dangerRed.copy(alpha = 0.12f))
            .border(1.dp, colors.dangerRed.copy(alpha = 0.4f), KurozoraDimens.ShapeLg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Gavel,
            contentDescription = null,
            tint = colors.dangerRed,
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                color = colors.dangerRed,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle ?: stringResource(R.string.timeout_banner_tap_for_details),
                color = colors.textSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.dangerRed,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun formatCountdownLabel(countdown: TimeoutCountdown): String = when (countdown.unit) {
    TimeoutCountdownUnit.PERMANENT -> stringResource(R.string.timeout_banner_permanent)
    TimeoutCountdownUnit.GENERIC -> stringResource(R.string.timeout_banner_generic)
    TimeoutCountdownUnit.ENDING -> stringResource(R.string.timeout_banner_ending)
    TimeoutCountdownUnit.DAYS,
    TimeoutCountdownUnit.HOURS,
    TimeoutCountdownUnit.MINUTES,
    TimeoutCountdownUnit.SECONDS,
    -> {
        val pluralId = countdown.unit.pluralRes()!!
        val count = countdown.amount.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        pluralStringResource(pluralId, count, count)
    }
}
