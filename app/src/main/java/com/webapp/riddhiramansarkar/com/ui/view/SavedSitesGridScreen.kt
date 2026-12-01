package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SavedSitesGridScreen(
    sites: List<SavedSiteEntity>,
    draggingId: String?,
    menuSiteId: String?,
    ramUsageMb: Int,
    onDismissMenu: () -> Unit,
    onOpenMenu: (String) -> Unit,
    onStartDragging: (String) -> Unit,
    onFinishDragging: () -> Unit,
    onAddClick: () -> Unit,
    onAppSettingsClick: () -> Unit,
    onSiteClick: (SavedSiteEntity) -> Unit,
    onEditSite: (SavedSiteEntity) -> Unit,
    onDeleteSite: (SavedSiteEntity) -> Unit,
    onSiteSettings: (SavedSiteEntity) -> Unit,
    onSwapPositions: (Int, Int) -> Unit
) {
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val currentSites by rememberUpdatedState(sites)
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    var fabMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 96.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val hitItem = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                down.position.x >= item.offset.x &&
                                    down.position.x <= item.offset.x + item.size.width &&
                                    down.position.y >= item.offset.y &&
                                    down.position.y <= item.offset.y + item.size.height
                            } ?: return@awaitEachGesture
                            val hitSite = currentSites.getOrNull(hitItem.index) ?: return@awaitEachGesture

                            val touchSlop = viewConfiguration.touchSlop
                            var totalSlop = Offset.Zero
                            var longPressTriggered = false

                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: break
                                    if (!change.pressed) {
                                        return@withTimeoutOrNull false
                                    }
                                    totalSlop += change.positionChange()
                                    if (totalSlop.getDistance() > touchSlop) {
                                        return@withTimeoutOrNull false
                                    }
                                }
                                false
                            } ?: run {
                                longPressTriggered = true
                            }

                            if (!longPressTriggered) return@awaitEachGesture

                            fabMenuExpanded = false
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenMenu(hitSite.id)

                            var dragStarted = false
                            var dragSlop = Offset.Zero

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val delta = change.positionChange()
                                if (!dragStarted) {
                                    dragSlop += delta
                                    if (dragSlop.getDistance() > touchSlop) {
                                        dragStarted = true
                                        onStartDragging(hitSite.id)
                                        dragDelta = dragSlop
                                        change.consume()
                                    }
                                } else {
                                    change.consume()
                                    dragDelta += delta

                                    val currentItem = gridState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.key == hitSite.id }
                                        ?: continue

                                    val centerX =
                                        currentItem.offset.x + currentItem.size.width / 2f + dragDelta.x
                                    val centerY =
                                        currentItem.offset.y + currentItem.size.height / 2f + dragDelta.y

                                    val targetItem =
                                        gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                            item.key != hitSite.id &&
                                                centerX >= item.offset.x &&
                                                centerX <= item.offset.x + item.size.width &&
                                                centerY >= item.offset.y &&
                                                centerY <= item.offset.y + item.size.height
                                        }

                                    if (targetItem != null) {
                                        dragDelta += Offset(
                                            x = (currentItem.offset.x - targetItem.offset.x).toFloat(),
                                            y = (currentItem.offset.y - targetItem.offset.y).toFloat()
                                        )
                                        onSwapPositions(currentItem.index, targetItem.index)
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }

                            if (dragStarted) {
                                onFinishDragging()
                                dragDelta = Offset.Zero
                            }
                        }
                    }
            ) {
                itemsIndexed(
                    items = sites,
                    key = { _, site -> site.id }
                ) { _, site ->
                    val isDragging = site.id == draggingId
                    val isMenuOpen = site.id == menuSiteId
                    SavedSiteGridTile(
                        site = site,
                        isDragging = isDragging,
                        isMenuOpen = isMenuOpen,
                        dragDelta = if (isDragging) dragDelta else Offset.Zero,
                        onClick = {
                            if (draggingId == null && menuSiteId == null) {
                                fabMenuExpanded = false
                                onSiteClick(site)
                            }
                        },
                        onDismissMenu = onDismissMenu,
                        onEditClick = { onEditSite(site) },
                        onDeleteClick = { onDeleteSite(site) },
                        onSettingsClick = { onSiteSettings(site) }
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 22.dp)
            ) {
                Text(
                    text = "RAM $ramUsageMb MB",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            FloatingActionButtonMenu(
                expanded = fabMenuExpanded,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = 12.dp),
                button = {
                    val iconRotation by animateFloatAsState(
                        targetValue = if (fabMenuExpanded) 45f else 0f,
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        label = "fabIconRotation"
                    )
                    ToggleFloatingActionButton(
                        checked = fabMenuExpanded,
                        onCheckedChange = { fabMenuExpanded = it },
                        modifier = Modifier.semantics {
                            traversalIndex = 0f
                            contentDescription = if (fabMenuExpanded) "Close menu" else "Open menu"
                        }
                    ) {
                        val iconTint = if (checkedProgress > 0.5f) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        }
                        Box(
                            modifier = Modifier
                                .animateIcon({ checkedProgress })
                                .graphicsLayer { rotationZ = iconRotation }
                        ) {
                            PlusIcon(tint = iconTint, size = 22.dp)
                        }
                    }
                }
            ) {
                FloatingActionButtonMenuItem(
                    onClick = {
                        fabMenuExpanded = false
                        onAppSettingsClick()
                    },
                    icon = {
                        GearIcon(
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            size = 20.dp
                        )
                    },
                    text = { Text("Settings") },
                    modifier = Modifier.semantics { traversalIndex = 1f }
                )

                FloatingActionButtonMenuItem(
                    onClick = {
                        fabMenuExpanded = false
                        onAddClick()
                    },
                    icon = {
                        PlusIcon(
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            size = 20.dp
                        )
                    },
                    text = { Text("Add website") },
                    modifier = Modifier.semantics { traversalIndex = 2f }
                )
            }
        }
    }
}
