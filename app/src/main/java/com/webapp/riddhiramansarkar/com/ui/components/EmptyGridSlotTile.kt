package com.webapp.riddhiramansarkar.com.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun EmptyGridSlotTile(
    slotIndex: Int,
    iconSizeDp: Int,
    isDragActive: Boolean,
    onClick: () -> Unit
) {
    val slotCornerDp = (iconSizeDp * 0.36f).dp
    val labelStyle = if (iconSizeDp < 54) {
        MaterialTheme.typography.labelMedium
    } else {
        MaterialTheme.typography.bodyMedium
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = !isDragActive, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .semantics { contentDescription = "Empty grid slot ${slotIndex + 1}" }
    ) {
        Surface(
            shape = RoundedCornerShape(slotCornerDp),
            color = if (isDragActive) {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.45f)
            },
            modifier = Modifier
                .sizeIn(maxWidth = iconSizeDp.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            Box(contentAlignment = Alignment.Center) { }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "",
            style = labelStyle,
            maxLines = 1
        )
    }
}
