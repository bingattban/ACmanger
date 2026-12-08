package com.najimwifi.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Deterministic initial avatar using the active theme tonal pairs. */
@Composable
fun CustomerAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val scheme = MaterialTheme.colorScheme
    val trimmed = name.trim()
    val (background, foreground) = when ((trimmed.hashCode() and 0x7fffffff) % 3) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier.size(size).clip(shape).background(background)
            .border(1.dp, foreground.copy(alpha = 0.14f), shape),
        contentAlignment = Alignment.Center
    ) {
        Text(trimmed.firstOrNull()?.toString() ?: "؟",
            style = MaterialTheme.typography.titleMedium,
            color = foreground, fontWeight = FontWeight.Bold)
    }
}
