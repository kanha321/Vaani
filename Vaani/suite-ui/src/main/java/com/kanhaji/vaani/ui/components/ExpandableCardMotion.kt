package com.kanhaji.vaani.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kanhaji.vaani.domain.PhoneNumberUtils

private fun expandSpringSpec() = spring<IntSize>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

@Composable
fun ExpandableContent(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            expandFrom = Alignment.Top,
            animationSpec = expandSpringSpec()
        ) + fadeIn(tween(durationMillis = 200, delayMillis = 40, easing = LinearOutSlowInEasing)),
        exit = shrinkVertically(
            shrinkTowards = Alignment.Top,
            animationSpec = expandSpringSpec()
        ) + fadeOut(tween(durationMillis = 140, easing = FastOutLinearInEasing)),
        modifier = modifier,
        content = content
    )
}

@Composable
fun MorphExpandContent(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    label: String = "morph_expand",
    content: @Composable (Boolean) -> Unit
) {
    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(tween(200, delayMillis = 50, easing = LinearOutSlowInEasing)) togetherWith
                fadeOut(tween(120, easing = FastOutLinearInEasing)))
                .using(SizeTransform(clip = true, sizeAnimationSpec = { _, _ -> expandSpringSpec() }))
        },
        modifier = modifier,
        label = label,
        content = { content(it) }
    )
}

@Composable
fun AnimatedExpandChevron(
    expanded: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "expand_chevron_rotation"
    )
    Icon(
        imageVector = Icons.Filled.ExpandMore,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(20.dp)
            .graphicsLayer { rotationZ = rotation }
    )
}

@Composable
fun RecordingPlaybackProgress(
    visible: Boolean,
    positionMs: Long,
    durationMs: Long,
    showTimeCounter: Boolean = true,
    modifier: Modifier = Modifier
) {
    ExpandableContent(visible = visible, modifier = modifier) {
        val raw = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        val animatedProgress by animateFloatAsState(
            targetValue = raw,
            animationSpec = tween(durationMillis = 180, easing = LinearOutSlowInEasing),
            label = "playback_progress"
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth()
            )
            if (showTimeCounter && durationMs > 0L) {
                Text(
                    text = "${PhoneNumberUtils.formatCallDuration(positionMs / 1_000L)} / ${PhoneNumberUtils.formatCallDuration(durationMs / 1_000L)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
