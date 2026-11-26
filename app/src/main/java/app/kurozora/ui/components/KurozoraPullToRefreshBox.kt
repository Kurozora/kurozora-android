package app.kurozora.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Themed Material 3 [PullToRefreshBox] wrapper styled with Kurozora color tokens
 * (`bgSecondary` container, `tint` spinner) and subtle haptic confirmation on refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KurozoraPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier, content = content)
        return
    }

    val colors = LocalKurozoraColors.current
    val haptics = rememberKurozoraHaptics()
    val state = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            haptics.confirm()
            onRefresh()
        },
        state = state,
        modifier = modifier,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = colors.bgSecondary,
                color = colors.tint,
            )
        },
        content = content,
    )
}
