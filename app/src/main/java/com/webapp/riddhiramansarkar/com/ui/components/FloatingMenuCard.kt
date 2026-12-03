package com.webapp.riddhiramansarkar.com.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun FloatingMenuCard(
    containerColor: Color,
    border: BorderStroke,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = border,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        content = content
    )
}
