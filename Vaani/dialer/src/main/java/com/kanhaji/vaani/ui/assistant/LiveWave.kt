package com.kanhaji.vaani.ui.assistant

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun LiveWave(active: Boolean) {
    val colors = MaterialTheme.colorScheme
    val phase = rememberInfiniteTransition(label = "Live wave").animateFloat(
        0f, (PI * 2).toFloat(), infiniteRepeatable(tween(4200, easing = LinearEasing)), label = "Drift"
    )
    val amplitude by animateFloatAsState(if (active) 0.32f else 0.12f, tween(550), label = "Voice motion")
    Canvas(Modifier.fillMaxWidth().height(128.dp)) {
        val gradient = Brush.horizontalGradient(listOf(Color.Transparent, colors.tertiary, colors.primary,
            colors.secondary, Color.Transparent))
        drawRect(Brush.radialGradient(listOf(colors.primary.copy(alpha = 0.13f), Color.Transparent),
            center = center, radius = size.width * 0.48f))
        for (layer in 0 until 9) {
            val path = Path()
            for (step in 0..96) {
                val u = step / 96f
                val envelope = sin(PI * u).toFloat()
                val wave = sin(u * 7f + phase.value + layer * 0.22f) +
                    0.4f * sin(u * 13f - phase.value + layer * 0.17f)
                val point = Offset(u * size.width, center.y + size.height * amplitude * envelope * wave)
                if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, gradient, alpha = 0.35f + layer * 0.07f, style = Stroke(1.8.dp.toPx()))
        }
    }
}
