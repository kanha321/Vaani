package com.kanhaji.vaani.ui.recents.components

import com.kanhaji.vaani.data.loadContactThumbnail
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun RecentCallerAvatar(photoUri: String?, name: String?, fallback: ImageVector, tint: Color) {
    val resolver = LocalContext.current.contentResolver
    val bitmap by key(photoUri) {
        produceState<Bitmap?>(null, resolver) { value = loadContactThumbnail(resolver, photoUri) }
    }
    Box(Modifier.size(40.dp).clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center) {
        val photo = bitmap
        val initials = name.orEmpty().trim().split(' ').filter(String::isNotEmpty).take(2).joinToString("") { it.take(1) }
        when {
            photo != null -> Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            initials.isNotEmpty() -> Text(initials.uppercase(), style = MaterialTheme.typography.titleSmall)
            else -> Icon(fallback, null, Modifier.size(20.dp), tint = tint)
        }
    }
}
