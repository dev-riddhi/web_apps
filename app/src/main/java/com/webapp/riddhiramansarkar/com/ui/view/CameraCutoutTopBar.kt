package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CameraCutoutTopBar(
    height: Dp,
    backgroundColor: Color,
    contentColor: Color,
    canGoBack: Boolean,
    canGoForward: Boolean,
    ramUsageMb: Int,
    onExitHome: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(backgroundColor)
            .padding(horizontal = 10.dp)
    ) {
        HomeIconButton(
            tint = contentColor,
            description = "Exit to home screen",
            onClick = onExitHome
        )
        Spacer(modifier = Modifier.width(2.dp))
        ChevronButton(
            isLeft = true,
            enabled = canGoBack,
            tint = contentColor,
            description = "Previous page",
            onClick = onBack
        )
        Spacer(modifier = Modifier.width(2.dp))
        ChevronButton(
            isLeft = false,
            enabled = canGoForward,
            tint = contentColor,
            description = "Next page",
            onClick = onForward
        )
        Spacer(modifier = Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(end = 4.dp)
                .semantics { contentDescription = "App RAM usage $ramUsageMb MB" }
        ) {
            RamChipIcon(
                tint = contentColor.copy(alpha = 0.9f),
                size = 20.dp
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$ramUsageMb MB",
                color = contentColor.copy(alpha = 0.9f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
