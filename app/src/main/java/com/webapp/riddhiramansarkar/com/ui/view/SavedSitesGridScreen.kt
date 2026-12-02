package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import kotlinx.coroutines.flow.StateFlow

enum class HomeNavigationTab {
    HOME,
    TASKS,
    SETTINGS
}

@Composable
fun SavedSitesGridScreen(
    sites: List<SavedSiteEntity>,
    gridColumns: Int,
    gridRows: Int,
    siteIconSizeDp: Int,
    draggingId: String?,
    menuSiteId: String?,
    ramUsageMbFlow: StateFlow<Int>,
    runningTasksCount: Int = 0,
    onTasksClick: () -> Unit = {},
    onDismissMenu: () -> Unit,
    onOpenMenu: (String) -> Unit,
    onStartDragging: (String) -> Unit,
    onFinishDragging: () -> Unit,
    onAddClick: () -> Unit,
    onEmptySlotClick: (Int) -> Unit,
    onAppSettingsClick: () -> Unit,
    onSiteClick: (SavedSiteEntity) -> Unit,
    onEditSite: (SavedSiteEntity) -> Unit,
    onDeleteSite: (SavedSiteEntity) -> Unit,
    onSiteSettings: (SavedSiteEntity) -> Unit,
    onMoveOrSwapSlot: (fromSlot: Int, toSlot: Int) -> Unit
) {
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val safeColumns = gridColumns.coerceAtLeast(1)
    val safeRows = gridRows.coerceAtLeast(1)
    val totalGridSlots = remember(sites.size, safeColumns, safeRows) {
        val baseSlots = safeColumns * safeRows
        val siteCount = sites.size
        val neededSlots = if (siteCount > 0) {
            ((siteCount + safeColumns - 1) / safeColumns) * safeColumns
        } else {
            0
        }
        maxOf(baseSlots, neededSlots)
    }
    val sitesBySlot = remember(sites, totalGridSlots) { buildSlotSiteMap(sites, totalGridSlots) }

    val currentSites by rememberUpdatedState(sites)
    val currentSitesBySlot by rememberUpdatedState(sitesBySlot)
    var dragDelta by remember { mutableStateOf(Offset.Zero) }
    var selectedTab by remember { mutableStateOf(HomeNavigationTab.HOME) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == HomeNavigationTab.HOME,
                    onClick = { selectedTab = HomeNavigationTab.HOME },
                    icon = {
                        HomeIconButton(
                            tint = if (selectedTab == HomeNavigationTab.HOME) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            description = "Home Grid",
                            onClick = { selectedTab = HomeNavigationTab.HOME }
                        )
                    },
                    label = { Text("Home") }
                )

                NavigationBarItem(
                    selected = selectedTab == HomeNavigationTab.TASKS,
                    onClick = {
                        selectedTab = HomeNavigationTab.TASKS
                        onTasksClick()
                    },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (runningTasksCount > 0) {
                                    Badge { Text("$runningTasksCount") }
                                }
                            }
                        ) {
                            TasksWindowIcon(
                                tint = if (selectedTab == HomeNavigationTab.TASKS) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                size = 20.dp
                            )
                        }
                    },
                    label = { Text("Tasks") }
                )

                NavigationBarItem(
                    selected = false,
                    onClick = onAddClick,
                    icon = {
                        PlusIcon(
                            tint = MaterialTheme.colorScheme.primary,
                            size = 22.dp
                        )
                    },
                    label = { Text("Add") }
                )

                NavigationBarItem(
                    selected = selectedTab == HomeNavigationTab.SETTINGS,
                    onClick = {
                        selectedTab = HomeNavigationTab.SETTINGS
                        onAppSettingsClick()
                    },
                    icon = {
                        GearIcon(
                            tint = if (selectedTab == HomeNavigationTab.SETTINGS) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            size = 20.dp
                        )
                    },
                    label = { Text("Settings") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(safeColumns),
                state = gridState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 24.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(if (safeColumns >= 4) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (safeRows >= 7) 12.dp else 20.dp),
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
                            val hitSite = currentSitesBySlot[hitItem.index]
                                ?: return@awaitEachGesture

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

                                    val currentSlot = currentSites.firstOrNull { it.id == hitSite.id }
                                        ?.position
                                        ?: continue
                                    val currentItem = gridState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == currentSlot }
                                        ?: continue

                                    val centerX =
                                        currentItem.offset.x + currentItem.size.width / 2f + dragDelta.x
                                    val centerY =
                                        currentItem.offset.y + currentItem.size.height / 2f + dragDelta.y

                                    val targetItem =
                                        gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                            item.index != currentSlot &&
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
                                        onMoveOrSwapSlot(currentSlot, targetItem.index)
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
                items(
                    count = totalGridSlots,
                    key = { slotIndex -> "grid_slot_$slotIndex" }
                ) { slotIndex ->
                    val site = sitesBySlot[slotIndex]
                    val isDraggingTile = site != null && site.id == draggingId
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDraggingTile) 10f else 0f)
                    ) {
                        if (site != null) {
                            val isMenuOpen = site.id == menuSiteId
                            SavedSiteGridTile(
                                site = site,
                                iconSizeDp = siteIconSizeDp,
                                isDragging = isDraggingTile,
                                isMenuOpen = isMenuOpen,
                                dragDelta = if (isDraggingTile) dragDelta else Offset.Zero,
                                onClick = {
                                    if (draggingId == null && menuSiteId == null) {
                                        onSiteClick(site)
                                    }
                                },
                                onDismissMenu = onDismissMenu,
                                onEditClick = { onEditSite(site) },
                                onDeleteClick = { onDeleteSite(site) },
                                onSettingsClick = { onSiteSettings(site) }
                            )
                        } else {
                            EmptyGridSlotTile(
                                slotIndex = slotIndex,
                                iconSizeDp = siteIconSizeDp,
                                isDragActive = draggingId != null,
                                onClick = {
                                    if (draggingId == null && menuSiteId == null) {
                                        onEmptySlotClick(slotIndex)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            HomeRamUsagePill(
                ramUsageMbFlow = ramUsageMbFlow,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun HomeRamUsagePill(
    ramUsageMbFlow: StateFlow<Int>,
    modifier: Modifier = Modifier
) {
    val ramUsageMb by ramUsageMbFlow.collectAsState()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Text(
            text = "RAM $ramUsageMb MB",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun EmptyGridSlotTile(
    slotIndex: Int,
    iconSizeDp: Int,
    isDragActive: Boolean,
    onClick: () -> Unit
) {
    val slotContainerColor = if (isDragActive) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    } else {
        Color.Transparent
    }
    val slotBorder = if (isDragActive) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
    } else {
        null
    }
    val iconCornerDp = (iconSizeDp * 0.36f).dp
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
            .clickable(
                enabled = !isDragActive,
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick
            )
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .semantics { contentDescription = "Empty grid slot ${slotIndex + 1}" }
    ) {
        Surface(
            shape = RoundedCornerShape(iconCornerDp),
            color = slotContainerColor,
            border = slotBorder,
            modifier = Modifier
                .sizeIn(maxWidth = iconSizeDp.dp)
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            Box(contentAlignment = Alignment.Center) {}
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "",
            style = labelStyle,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

internal fun buildSlotSiteMap(sites: List<SavedSiteEntity>, maxSlots: Int): Map<Int, SavedSiteEntity> {
    val map = LinkedHashMap<Int, SavedSiteEntity>(sites.size)
    val overflow = mutableListOf<SavedSiteEntity>()
    for (site in sites.sortedBy { it.position }) {
        val pos = site.position
        if (pos in 0 until maxSlots && !map.containsKey(pos)) {
            map[pos] = site
        } else {
            overflow.add(site)
        }
    }
    var nextSlot = 0
    for (site in overflow) {
        while (map.containsKey(nextSlot)) {
            nextSlot++
        }
        map[nextSlot] = site
    }
    return map
}
