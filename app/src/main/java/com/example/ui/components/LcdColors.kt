package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.LocalStatusColors

object LcdColors {
    private val dark: Boolean
        @Composable get() = LocalStatusColors.current.isDark

    val background: Color
        @Composable get() = if (dark) Color(0xFF1C2B3A) else Color(0xFFE8F3FA)
    val label: Color
        @Composable get() = if (dark) Color(0xFFB8C7D6) else Color(0xFF44586B)
    val value: Color
        @Composable get() = if (dark) Color(0xFF5FE3F0) else Color(0xFF006C7D)
    val target: Color
        @Composable get() = if (dark) Color(0xFFFFC46B) else Color(0xFF8A4800)
    val idle: Color
        @Composable get() = if (dark) Color(0xFF8A9BAD) else Color(0xFF6B7C8D)
}
