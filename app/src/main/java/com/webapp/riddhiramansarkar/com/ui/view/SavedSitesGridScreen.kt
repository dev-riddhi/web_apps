package com.webapp.riddhiramansarkar.com.ui.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.webapp.riddhiramansarkar.com.model.AppThemeMode
import com.webapp.riddhiramansarkar.com.model.AppUpdateInfo
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.UpdateCheckStatus
import com.webapp.riddhiramansarkar.com.model.UpdateDownloadProgress
import com.webapp.riddhiramansarkar.com.model.WebTaskNode
import kotlinx.coroutines.flow.StateFlow

enum class HomeNavigationTab {
    HOME,
    TASKS,
    ADD,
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
    runningTasks: List<WebTaskNode>,
    showRamCardOnHome: Boolean,
    hasNotificationPermission: Boolean,
    cameraPaddingExtraDp: Int,
    themeMode: AppThemeMode,
    currentVersionName: String,
    updateCheckStatus: UpdateCheckStatus,
    updateDownloadProgress: UpdateDownloadProgress,
    isSavingSite: Boolean,
    canRequestPackageInstalls: Boolean,
    onOpenInstallPermissionSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadAndInstallUpdate: (AppUpdateInfo) -> Unit,
    onToggleShowRamCardOnHome: (Boolean) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onIncreaseGridColumns: () -> Unit,
    onDecreaseGridColumns: () -> Unit,
    onIncreaseGridRows: () -> Unit,
    onDecreaseGridRows: () -> Unit,
    onIncreaseSiteIconSize: () -> Unit,
    onDecreaseSiteIconSize: () -> Unit,
    onIncreaseCameraPadding: () -> Unit,
    onDecreaseCameraPadding: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenTask: (siteId: String) -> Unit,
    onCloseTask: (siteId: String) -> Unit,
    onCloseAllTasks: () -> Unit,
    onSaveNewSite: (name: String, url: String) -> Unit,
    onDismissMenu: () -> Unit,
    onOpenMenu: (String) -> Unit,
    onStartDragging: (String) -> Unit,
    onFinishDragging: () -> Unit,
    onEmptySlotClick: (Int) -> Unit,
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
                    onClick = { selectedTab = HomeNavigationTab.TASKS },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (runningTasks.isNotEmpty()) {
                                    Badge { Text("${runningTasks.size}") }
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
                    selected = selectedTab == HomeNavigationTab.ADD,
                    onClick = { selectedTab = HomeNavigationTab.ADD },
                    icon = {
                        PlusIcon(
                            tint = if (selectedTab == HomeNavigationTab.ADD) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            size = 22.dp
                        )
                    },
                    label = { Text("Add") }
                )

                NavigationBarItem(
                    selected = selectedTab == HomeNavigationTab.SETTINGS,
                    onClick = { selectedTab = HomeNavigationTab.SETTINGS },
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
            when (selectedTab) {
                HomeNavigationTab.HOME -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 8.dp)
                    ) {
                        // Top Detailed RAM Usage Card
                        if (showRamCardOnHome) {
                            HomeTopRamCard(
                                ramUsageMbFlow = ramUsageMbFlow,
                                runningTasks = runningTasks,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }

                        // Spreading Grid Sectors Evenly across available space
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(safeColumns),
                            state = gridState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 16.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(if (safeColumns >= 4) 8.dp else 12.dp),
                            verticalArrangement = Arrangement.SpaceEvenly,
                            modifier = Modifier
                                .fillMaxSize()
                                .weight(1f)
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
                    }
                }
                HomeNavigationTab.TASKS -> {
                    RunningTasksScreen(
                        tasks = runningTasks,
                        onOpenTask = onOpenTask,
                        onCloseTask = onCloseTask,
                        onCloseAllTasks = onCloseAllTasks,
                        onBackToHome = { selectedTab = HomeNavigationTab.HOME }
                    )
                }
                HomeNavigationTab.ADD -> {
                    AddWebsiteScreen(
                        isSaving = isSavingSite,
                        onSave = { name, url ->
                            onSaveNewSite(name, url)
                            selectedTab = HomeNavigationTab.HOME
                        },
                        onBackToHome = { selectedTab = HomeNavigationTab.HOME }
                    )
                }
                HomeNavigationTab.SETTINGS -> {
                    AppSettingsScreen(
                        hasNotificationPermission = hasNotificationPermission,
                        cameraPaddingExtraDp = cameraPaddingExtraDp,
                        gridColumns = gridColumns,
                        gridRows = gridRows,
                        siteIconSizeDp = siteIconSizeDp,
                        showRamCardOnHome = showRamCardOnHome,
                        themeMode = themeMode,
                        currentVersionName = currentVersionName,
                        updateCheckStatus = updateCheckStatus,
                        updateDownloadProgress = updateDownloadProgress,
                        onCheckForUpdates = onCheckForUpdates,
                        onDownloadAndInstallUpdate = onDownloadAndInstallUpdate,
                        canRequestPackageInstalls = canRequestPackageInstalls,
                        onOpenInstallPermissionSettings = onOpenInstallPermissionSettings,
                        onToggleShowRamCardOnHome = onToggleShowRamCardOnHome,
                        onThemeModeChange = onThemeModeChange,
                        onIncreaseGridColumns = onIncreaseGridColumns,
                        onDecreaseGridColumns = onDecreaseGridColumns,
                        onIncreaseGridRows = onIncreaseGridRows,
                        onDecreaseGridRows = onDecreaseGridRows,
                        onIncreaseSiteIconSize = onIncreaseSiteIconSize,
                        onDecreaseSiteIconSize = onDecreaseSiteIconSize,
                        onIncreaseCameraPadding = onIncreaseCameraPadding,
                        onDecreaseCameraPadding = onDecreaseCameraPadding,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onDismiss = { selectedTab = HomeNavigationTab.HOME }
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeTopRamCard(
    ramUsageMbFlow: StateFlow<Int>,
    runningTasks: List<WebTaskNode>,
    modifier: Modifier = Modifier
) {
    val totalRamMb by ramUsageMbFlow.collectAsState()
    val baseAppRamMb = 35.dp.value.toInt()
    val totalActiveTasks = runningTasks.size.coerceAtLeast(1)
    val backgroundRamRemaining = (totalRamMb - baseAppRamMb).coerceAtLeast(12 * totalActiveTasks)
    val perTaskRamMb = (backgroundRamRemaining / totalActiveTasks).coerceAtLeast(12)

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RamChipIcon(
                        tint = MaterialTheme.colorScheme.primary,
                        size = 18.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "App Total RAM",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "$totalRamMb MB",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (runningTasks.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    runningTasks.forEach { task ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = "${task.siteName}: ~$perTaskRamMb MB",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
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
