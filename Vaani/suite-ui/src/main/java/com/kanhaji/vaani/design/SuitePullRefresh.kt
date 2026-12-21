package com.kanhaji.vaani.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal val LocalPullRefreshAllowed = staticCompositionLocalOf<() -> Boolean> { { true } }

internal fun canPullRefresh(collapsedFraction: Float, locked: Boolean): Boolean =
    !locked && collapsedFraction == 0f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuitePullRefresh(
    refreshing: Boolean,
    topPadding: androidx.compose.ui.unit.Dp,
    onRefresh: () -> Unit,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val toolbarAllowsRefresh = LocalPullRefreshAllowed.current
    val allowed = enabled && toolbarAllowsRefresh()
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(requested, refreshing) {
        if (requested && !refreshing) {
            // Allow the refresh callback to publish its loading state.
            kotlinx.coroutines.delay(100)
            requested = false
        }
    }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = allowed && requested && refreshing,
        enabled = allowed && !refreshing,
        onRefresh = {
            if (enabled && toolbarAllowsRefresh() && !refreshing) {
                requested = true
                onRefresh()
            }
        },
        state = state,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            if (allowed) {
                PullToRefreshDefaults.Indicator(
                    state = state, isRefreshing = requested && refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = topPadding)
                )
            }
        }
    ) {
        Box(Modifier.fillMaxSize().offset {
            val fraction = if (allowed && toolbarAllowsRefresh()) state.distanceFraction.coerceIn(0f, 1f) else 0f
            IntOffset(0, (48.dp.toPx() * fraction).roundToInt())
        }, content = content)
    }
}
