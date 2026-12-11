package com.kanhaji.vaani.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import com.kanhaji.core.shell.state.SmoothCollapsingTopBarDefaults
import com.kanhaji.core.shell.state.rememberCollapsingTopBarState
import com.kanhaji.core.shell.ui.ScreenScaffold
import com.kanhaji.core.shell.ui.SmoothCollapsingTopBar
import com.kanhaji.core.shell.ui.StandardTopBar
import com.kanhaji.core.shell.ui.rememberCollapsingTopBarConnection

@Composable
fun SuiteScrollScaffold(
    title: String,
    modifier: Modifier = Modifier,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    expandedHeight: Dp = SmoothCollapsingTopBarDefaults.ExpandedHeight,
    scrollKey: Any? = null,
    canExpand: () -> Boolean = { true },
    reverseLayout: Boolean = false,
    expandable: Boolean = true,
    keepCollapsed: Boolean = false,
    actions: @Composable RowScope.(compact: Boolean) -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    if (!expandable) {
        ScreenScaffold(
            modifier = modifier,
            topBar = { StandardTopBar(title, showBack, onBack, actions = { actions(false) }) },
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
            content = content
        )
        return
    }

    val state = key(scrollKey) { rememberCollapsingTopBarState(expandedHeight = expandedHeight) }
    var restoringScroll by remember(state) { mutableStateOf(false) }
    LaunchedEffect(state, keepCollapsed) {
        if (keepCollapsed) {
            restoringScroll = true
            state.snapTo(toExpanded = false)
        } else if (restoringScroll) {
            state.snapTo(toExpanded = canExpand())
            restoringScroll = false
        }
    }
    val connection = rememberCollapsingTopBarConnection(state, canExpand)
    val directionalConnection = remember(connection, reverseLayout) {
        if (reverseLayout) ReversedToolbarScrollConnection(connection) else connection
    }
    val compact by remember(state) { derivedStateOf { state.collapsedFraction >= 0.9f } }

    ScreenScaffold(
        modifier = if (keepCollapsed || restoringScroll) modifier else modifier.nestedScroll(directionalConnection),
        topBar = {
            SmoothCollapsingTopBar(
                title = title,
                showBack = showBack,
                onBack = onBack,
                state = state,
                expandedHeight = expandedHeight,
                actions = { actions(compact) }
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = floatingActionButton,
        content = content
    )
}
