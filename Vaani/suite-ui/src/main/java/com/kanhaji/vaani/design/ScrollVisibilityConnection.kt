package com.kanhaji.vaani.design

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

private val ScrollVisibilityDistance = 32.dp

@Composable
fun rememberScrollVisibilityConnection(listState: LazyListState): ScrollVisibilityConnection {
    val thresholdPx = with(LocalDensity.current) { ScrollVisibilityDistance.toPx() }
    val connection = remember(listState, thresholdPx) {
        ScrollVisibilityConnection(listState, thresholdPx)
    }
    LaunchedEffect(listState, connection) {
        snapshotFlow { listState.canScrollBackward }.collect { canScrollBackward ->
            if (!canScrollBackward) connection.showAtTop()
        }
    }
    return connection
}

class ScrollVisibilityConnection internal constructor(
    private val listState: LazyListState,
    thresholdPx: Float
) : NestedScrollConnection {
    private val threshold = ScrollVisibilityThreshold(thresholdPx)
    var visible by mutableStateOf(true)
        private set

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (listState.canScrollBackward) {
            threshold.onScroll(consumed.y)
            visible = threshold.visible
        } else {
            showAtTop()
        }
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        threshold.resetDistance()
        return Velocity.Zero
    }

    internal fun showAtTop() {
        threshold.showAtTop()
        visible = true
    }
}
