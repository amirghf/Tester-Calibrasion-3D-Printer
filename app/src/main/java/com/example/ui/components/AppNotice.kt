package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalStatusColors

enum class MessageLevel { ERROR, WARNING, INFO }

fun messageLevel(message: String): MessageLevel {
    val errors = listOf("خطا", "ناموفق", "یافت نشد", "پایان زمان", "error", "failed")
    val warnings = listOf("ایمنی", "خارج از", "ابتدا", "تأیید نشده", "نیازمند", "نیمه‌کاره", "محدود", "قطع")
    return when {
        errors.any { message.contains(it, ignoreCase = true) } -> MessageLevel.ERROR
        warnings.any { message.contains(it) } -> MessageLevel.WARNING
        else -> MessageLevel.INFO
    }
}

@Composable
fun AppNotice(level: MessageLevel, text: String, modifier: Modifier = Modifier) {
    val color = when (level) {
        MessageLevel.ERROR -> MaterialTheme.colorScheme.error
        MessageLevel.WARNING -> LocalStatusColors.current.warning
        MessageLevel.INFO -> MaterialTheme.colorScheme.primary
    }
    val icon = when (level) {
        MessageLevel.ERROR -> Icons.Rounded.Error
        MessageLevel.WARNING -> Icons.Rounded.Warning
        MessageLevel.INFO -> Icons.Rounded.Info
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, color)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
