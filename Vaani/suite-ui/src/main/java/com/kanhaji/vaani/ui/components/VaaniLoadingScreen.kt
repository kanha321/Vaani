package com.kanhaji.vaani.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A themed initial-loading state. The caller replaces it as soon as data arrives. */
@Composable
fun VaaniLoadingScreen(label: String, modifier: Modifier = Modifier) {
    if (!com.kanhaji.vaani.design.rememberDelayedLoading(true)) return
    val context = LocalContext.current
    val icon = remember(context) {
        context.resources.getIdentifier("ic_launcher_monochrome", "mipmap", context.packageName)
    }
    val pulse by rememberInfiniteTransition(label = "loading icon").animateFloat(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "icon scale"
    )
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        VaaniOutlinedCard(cornerRadius = 28.dp) {
            Column(
                Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (icon != 0) Image(painterResource(icon), contentDescription = null,
                    modifier = Modifier.size(84.dp).scale(pulse), colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary))
                Text(label, style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            }
        }
    }
}
