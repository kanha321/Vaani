package com.kanhaji.vaani.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kanhaji.core.designsystem.feedback.rememberHapticClick
import com.kanhaji.core.theme.monochrome.LocalMonochromeTheme
import com.kanhaji.core.theme.monochrome.MonochromeThemeDefaults

@Composable
fun VaaniOutlinedCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    cornerRadius: Dp = 16.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = Color.Transparent,
    highlightedContainerColor: Color = Color.Transparent,
    idleBorderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    highlightedBorderColor: Color = accentColor.copy(alpha = 0.78f),
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable () -> Unit
) {
    val mono = LocalMonochromeTheme.current
    val targetRaw = if (highlighted) highlightedContainerColor else containerColor
    val targetBg = if (targetRaw == Color.Transparent) Color.Transparent else MonochromeThemeDefaults.surfaceColor(targetRaw)
    val bgColor by animateColorAsState(targetBg, spring(stiffness = Spring.StiffnessMediumLow), label = "card_bg")
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) highlightedBorderColor else idleBorderColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "card_border"
    )
    val border = if (mono) null else BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor)
    val shape = RoundedCornerShape(cornerRadius)

    if (onLongClick != null) {
        val click = rememberHapticClick { onClick?.invoke() }
        Surface(modifier = modifier, shape = shape, color = bgColor,
            contentColor = MaterialTheme.colorScheme.onSurface, border = border) {
            Column(Modifier.combinedClickable(
                enabled = enabled,
                onClick = click,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick
            )) { content() }
        }
    } else if (onClick != null) {
        Surface(
            onClick = rememberHapticClick(onClick),
            enabled = enabled,
            shape = shape,
            color = bgColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border,
            modifier = modifier,
            content = content
        )
    } else {
        Surface(
            shape = shape,
            color = bgColor,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = border,
            modifier = modifier,
            content = content
        )
    }
}

@Composable
fun VaaniOutlinedIconBox(
    icon: ImageVector? = null,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 38.dp,
    cornerRadius: Dp = 12.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier,
    content: (@Composable () -> Unit)? = null
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Color.Transparent)
            .border(1.dp, tint.copy(alpha = 0.45f), shape),
        contentAlignment = Alignment.Center
    ) {
        if (content != null) {
            content()
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

@Composable
fun VaaniOutlinedIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String?,
    tint: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    cornerRadius: Dp = 12.dp,
    iconSize: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val borderColor = if (enabled) tint.copy(alpha = 0.50f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
    OutlinedIconButton(
        onClick = rememberHapticClick(onClick),
        enabled = enabled,
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, borderColor),
        colors = IconButtonDefaults.outlinedIconButtonColors(
            containerColor = Color.Transparent,
            contentColor = tint
        ),
        modifier = modifier.size(size)
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, modifier = Modifier.size(iconSize))
    }
}
