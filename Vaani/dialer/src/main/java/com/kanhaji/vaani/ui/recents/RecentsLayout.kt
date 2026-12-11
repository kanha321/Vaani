package com.kanhaji.vaani.ui.recents

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val KeypadTransitionMillis = 260

internal val KeypadHeaderEnter =
    fadeIn(tween(KeypadTransitionMillis / 2, delayMillis = KeypadTransitionMillis / 2)) +
        expandVertically(tween(KeypadTransitionMillis), expandFrom = Alignment.Top)

internal val KeypadHeaderExit =
    fadeOut(tween(KeypadTransitionMillis / 2)) +
        shrinkVertically(tween(KeypadTransitionMillis), shrinkTowards = Alignment.Top)

@Composable
internal fun RecentsLayout(
    modifier: Modifier,
    padding: PaddingValues,
    keypadOpen: Boolean,
    filters: @Composable () -> Unit,
    keypad: @Composable (Dp) -> Unit,
    list: @Composable (topPadding: Dp, bottomPadding: Dp) -> Unit
) {
    val transition = updateTransition(keypadOpen, label = "Inline keypad")
    val progress by transition.animateFloat(
        transitionSpec = { tween(KeypadTransitionMillis, easing = FastOutSlowInEasing) },
        label = "Keypad layout progress"
    ) { open -> if (open) 1f else 0f }
    val top = padding.calculateTopPadding()
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = maxOf(padding.calculateBottomPadding(), navBar)
    Column(modifier.fillMaxSize().padding(top = top * progress, bottom = bottom * progress)) {
        transition.AnimatedVisibility(
            visible = { it },
            enter = KeypadHeaderEnter,
            exit = KeypadHeaderExit
        ) { filters() }
        BoxWithConstraints(Modifier.weight(1f)) {
            val keypadMaxHeight = maxHeight * 0.82f
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    list(
                        top * (1f - progress) + 8.dp - 4.dp * progress,
                        bottom * (1f - progress) + 142.dp - 134.dp * progress
                    )
                }
                transition.AnimatedVisibility(
                    visible = { it },
                    enter = expandVertically(tween(KeypadTransitionMillis), expandFrom = Alignment.Bottom),
                    exit = shrinkVertically(tween(KeypadTransitionMillis), shrinkTowards = Alignment.Bottom)
                ) {
                    keypad(keypadMaxHeight)
                }
            }
        }
    }
}
