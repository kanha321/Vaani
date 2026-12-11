package com.kanhaji.vaani.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick

@Composable
fun SlidingActionButton(visible: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    SlidingActions(visible) { SuiteActionButton(icon, label, onClick) }
}

@Composable
fun SlidingActions(visible: Boolean, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val bottomInset = WindowInsets.navigationBars.getBottom(density)
    val slideDistance = bottomInset + with(density) { 16.dp.roundToPx() }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(durationMillis = 225, easing = LinearOutSlowInEasing)) {
            it + slideDistance
        },
        exit = slideOutVertically(tween(durationMillis = 180, easing = FastOutLinearInEasing)) {
            it + slideDistance
        }
    ) {
        content()
    }
}

@Composable
fun SuiteActionButton(icon: ImageVector, label: String, onClick: () -> Unit, secondary: Boolean = false) {
    FloatingActionButton(
        onClick = rememberHapticClick(onClick),
        modifier = Modifier.size(if (secondary) 48.dp else 56.dp),
        shape = RoundedCornerShape(16.dp),
        containerColor = if (secondary) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
        contentColor = if (secondary) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary
    ) {
        Icon(icon, contentDescription = label)
    }
}
