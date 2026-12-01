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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.StateFlow

@Composable
fun CameraCutoutTopBar(
    height: Dp,
    backgroundColor: Color,
    contentColor: Color,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isRefreshing: Boolean,
    ramUsageMbFlow: StateFlow<Int>,
    onExitHome: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit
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
            enabled = true,
            tint = contentColor,
            description = if (canGoBack) "Previous page" else "Exit to home screen",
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
        ReloadIconButton(
            tint = contentColor,
            isRefreshing = isRefreshing,
            description = "Reload page",
            onClick = onReload
        )
        Spacer(modifier = Modifier.width(4.dp))
        TopBarRamIndicator(
            ramUsageMbFlow = ramUsageMbFlow,
            contentColor = contentColor
        )
    }
}

@Composable
private fun TopBarRamIndicator(
    ramUsageMbFlow: StateFlow<Int>,
    contentColor: Color
) {
    val ramUsageMb by ramUsageMbFlow.collectAsState()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(end = 4.dp)
            .semantics { contentDescription = "App RAM usage $ramUsageMb MB" }
    ) {
        RamChipIcon(
            tint = contentColor.copy(alpha = 0.9f),
            size = 18.dp
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "$ramUsageMb MB",
            color = contentColor.copy(alpha = 0.9f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
