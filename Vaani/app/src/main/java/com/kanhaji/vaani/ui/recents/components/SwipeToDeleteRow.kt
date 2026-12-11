package com.kanhaji.vaani.ui.recents.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
fun SwipeToDeleteRow(
    itemKey: Any,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val density = LocalDensity.current

    // Ensure restored items from Undo never re-enter in a stale dismissed offset.
    LaunchedEffect(itemKey) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        modifier = modifier,
        onDismiss = { direction ->
            if (direction == SwipeToDismissBoxValue.EndToStart) onDelete()
        },
        backgroundContent = {
            val offsetPx = runCatching { dismissState.requireOffset() }.getOrDefault(0f)
            val revealedPx = if (offsetPx.isNaN()) 0f else (-offsetPx).coerceAtLeast(0f)
            if (revealedPx <= 2f) return@SwipeToDismissBox
            val revealedWidth = with(density) { revealedPx.toDp() }
            val active = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
            val bgColor by animateColorAsState(
                targetValue = if (active) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                label = "swipe_delete_bg"
            )
            val iconTint by animateColorAsState(
                targetValue = if (active) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "swipe_delete_tint"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (active) 1.15f else 0.9f,
                label = "swipe_delete_scale"
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                Box(
                    modifier = Modifier
                        .width(revealedWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(bgColor),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (revealedWidth >= 44.dp) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete",
                            tint = iconTint,
                            modifier = Modifier.padding(end = 18.dp).scale(iconScale)
                        )
                    }
                }
            }
        }
    ) {
        content()
    }
}
