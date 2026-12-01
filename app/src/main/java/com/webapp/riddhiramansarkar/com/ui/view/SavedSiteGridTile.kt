package com.webapp.riddhiramansarkar.com.ui.view

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SavedSiteGridTile(
    site: SavedSiteEntity,
    isDragging: Boolean,
    isMenuOpen: Boolean,
    dragDelta: Offset,
    onClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val iconBitmap = remember(site.iconPng) {
        site.iconPng?.let { bytes ->
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    val tileScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.09f
            isMenuOpen -> 0.96f
            else -> 1f
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "tileScale"
    )

    Box(contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .zIndex(if (isDragging) 1f else 0f)
                .graphicsLayer {
                    translationX = dragDelta.x
                    translationY = dragDelta.y
                    scaleX = tileScale
                    scaleY = tileScale
                    alpha = if (isDragging) 0.92f else 1f
                }
                .clip(MaterialTheme.shapes.medium)
                .background(
                    if (isMenuOpen) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    } else {
                        Color.Transparent
                    }
                )
                .clickable(enabled = !isDragging && !isMenuOpen, onClick = onClick)
                .padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (iconBitmap != null) {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                } else {
                    Color(site.colorHex)
                },
                tonalElevation = if (isDragging) 8.dp else 2.dp,
                shadowElevation = if (isDragging) 12.dp else 2.dp,
                modifier = Modifier.size(66.dp)
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = site.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = site.badgeText,
                            color = Color.White,
                            fontSize = if (site.badgeText.length >= 3) 18.sp else 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = site.name,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        DropdownMenu(
            expanded = isMenuOpen,
            onDismissRequest = onDismissMenu,
            shape = MaterialTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            DropdownMenuItem(
                text = { Text("Edit") },
                onClick = onEditClick
            )
            DropdownMenuItem(
                text = { Text("Settings") },
                onClick = onSettingsClick
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Delete",
                        color = MaterialTheme.colorScheme.error
                    )
                },
                onClick = onDeleteClick
            )
        }
    }
}
