package com.kanhaji.vaani.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal class ScreenLoadingState {
    private val reports = mutableStateMapOf<Any, Boolean>()
    val isLoading: Boolean get() = reports.values.any { it }

    fun report(token: Any, loading: Boolean) { reports[token] = loading }
    fun remove(token: Any) { reports.remove(token) }
}

internal val LocalScreenLoading = staticCompositionLocalOf<ScreenLoadingState?> { null }

/** Report at screen scope, outside lazy list items, so scrolling cannot cancel feedback. */
@Composable
fun ReportScreenLoading(loading: Boolean) {
    val registry = LocalScreenLoading.current ?: return
    val token = remember { Any() }
    SideEffect { registry.report(token, loading) }
    DisposableEffect(registry, token) { onDispose { registry.remove(token) } }
}

@Composable
fun rememberDelayedLoading(loading: Boolean): Boolean {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(loading) {
        if (loading) {
            delay(300)
            visible = true
        } else visible = false
    }
    return loading && visible
}

@Composable
internal fun LoadingTopBar(loading: Boolean, content: @Composable () -> Unit) {
    val visible = rememberDelayedLoading(loading)
    Box {
        content()
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomCenter) {
            AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
        }
    }
}
