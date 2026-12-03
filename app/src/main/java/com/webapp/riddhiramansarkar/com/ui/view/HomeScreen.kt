package com.webapp.riddhiramansarkar.com.ui.view

import android.widget.Toast
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.fragment.app.FragmentActivity
import com.webapp.riddhiramansarkar.com.model.SavedSiteEntity
import com.webapp.riddhiramansarkar.com.model.SiteCookieExporter
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import com.webapp.riddhiramansarkar.com.model.SiteKeepRunningMode
import com.webapp.riddhiramansarkar.com.ui.components.EmptyGridSlotTile
import com.webapp.riddhiramansarkar.com.ui.components.HomeTopRamCard
import com.webapp.riddhiramansarkar.com.ui.components.PageTopBar
import com.webapp.riddhiramansarkar.com.ui.components.SavedSiteGridTile
import com.webapp.riddhiramansarkar.com.ui.components.WebsiteEditorDialog
import com.webapp.riddhiramansarkar.com.ui.components.WebsiteSettingsDialog
import com.webapp.riddhiramansarkar.com.viewmodel.common.BiometricAuthViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.home.HomeGridViewModel

@Composable
fun HomeScreen(
    viewModel: HomeGridViewModel,
    biometricAuthViewModel: BiometricAuthViewModel,
    onSiteClick: (SavedSiteEntity) -> Unit,
    onExportCookies: (SavedSiteEntity) -> Unit,
    onImportCookies: (SavedSiteEntity) -> Unit,
    onDeleteCookies: (SavedSiteEntity) -> Unit,
    onEnsureBackgroundNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val uiState by viewModel.uiState.collectAsState()
    val totalRamMb by viewModel.ramUsageMb.collectAsState()
    val gridState = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    var dragDelta by remember { mutableStateOf(Offset.Zero) }

    val safeColumns = uiState.gridColumns.coerceAtLeast(1)
    val safeRows = uiState.gridRows.coerceAtLeast(1)
    val totalGridSlots = safeColumns * safeRows
    val sitesBySlot = remember(uiState.sites, totalGridSlots) {
        buildSlotSiteMap(uiState.sites, totalGridSlots)
    }

    val currentSites by rememberUpdatedState(uiState.sites)
    val currentSitesBySlot by rememberUpdatedState(sitesBySlot)

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        PageTopBar(title = "Home")

        if (uiState.showRamCardOnHome) {
            HomeTopRamCard(
                totalRamMb = totalRamMb,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(safeColumns),
            state = gridState,
            userScrollEnabled = false,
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
                        viewModel.openSiteMenu(hitSite.id)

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
                                    viewModel.startDragging(hitSite.id)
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
                                    viewModel.moveOrSwapSite(currentSlot, targetItem.index)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }

                        if (dragStarted) {
                            viewModel.finishDragging()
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
                val isDraggingTile = site != null && site.id == uiState.draggingId
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDraggingTile) 10f else 0f)
                ) {
                    if (site != null) {
                        val isMenuOpen = site.id == uiState.menuSiteId
                        val iconBitmap = remember(site.id, site.iconPng) {
                            SiteIconMemoryCache.getOrDecode(site.id, site.iconPng)
                        }
                        SavedSiteGridTile(
                            site = site,
                            iconBitmap = iconBitmap,
                            iconSizeDp = uiState.siteIconSizeDp,
                            isDragging = isDraggingTile,
                            isMenuOpen = isMenuOpen,
                            dragDelta = if (isDraggingTile) dragDelta else Offset.Zero,
                            onClick = {
                                if (uiState.draggingId == null && uiState.menuSiteId == null) {
                                    if (site.lockSite || site.hideSite) {
                                        biometricAuthViewModel.authenticate(
                                            activity = activity,
                                            title = "Unlock ${site.name}",
                                            subtitle = "Authenticate to open locked site",
                                            onSuccess = {
                                                biometricAuthViewModel.markTaskUnlocked(site.id)
                                                onSiteClick(site)
                                            },
                                            onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    } else {
                                        onSiteClick(site)
                                    }
                                }
                            },
                            onDismissMenu = viewModel::dismissSiteMenu,
                            onEditClick = { viewModel.openEditDialog(site) },
                            onDeleteClick = {
                                if (site.lockSite || site.hideSite) {
                                    biometricAuthViewModel.authenticate(
                                        activity = activity,
                                        title = "Delete ${site.name}",
                                        subtitle = "Authenticate to delete locked site",
                                        onSuccess = { viewModel.deleteSite(site) },
                                        onError = { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                    viewModel.deleteSite(site)
                                }
                            },
                            onSettingsClick = { viewModel.openSiteSettings(site) }
                        )
                    } else {
                        EmptyGridSlotTile(
                            slotIndex = slotIndex,
                            iconSizeDp = uiState.siteIconSizeDp,
                            isDragActive = uiState.draggingId != null
                        )
                    }
                }
            }
        }
    }

    val editingSite = uiState.editingSite
    if (editingSite != null) {
        WebsiteEditorDialog(
            title = "Edit Website",
            initialName = editingSite.name,
            initialUrl = editingSite.url,
            isSaving = uiState.isSavingSite,
            onDismiss = viewModel::dismissEditDialog,
            onSave = { name, url -> viewModel.saveEditedSite(editingSite, name, url) }
        )
    }

    val settingsSite = uiState.settingsSite
    if (settingsSite != null) {
        WebsiteSettingsDialog(
            site = settingsSite,
            cookieFileName = SiteCookieExporter.buildExportFileName(settingsSite.url),
            onDismiss = viewModel::dismissSiteSettings,
            onExportCookies = { onExportCookies(settingsSite) },
            onImportCookies = { onImportCookies(settingsSite) },
            onDeleteCookies = { onDeleteCookies(settingsSite) },
            onSave = { adBlock, js, keepRunningMode, deviceProfile, cpuArch, lockSite, hideSite ->
                val applySave = {
                    if (keepRunningMode == SiteKeepRunningMode.KEEP_RUNNING_ON_EXIT_OR_LOCK) {
                        onEnsureBackgroundNotificationPermission()
                    }
                    viewModel.saveSiteSettings(
                        siteId = settingsSite.id,
                        adBlockEnabled = adBlock,
                        javaScriptEnabled = js,
                        keepRunningMode = keepRunningMode,
                        deviceMaskProfile = deviceProfile,
                        deviceCpuArch = cpuArch,
                        lockSite = lockSite,
                        hideSite = hideSite
                    )
                }
                val securityChanged = lockSite != settingsSite.lockSite ||
                    hideSite != settingsSite.hideSite
                if (securityChanged) {
                    biometricAuthViewModel.authenticate(
                        activity = activity,
                        title = "Security Settings",
                        subtitle = "Authenticate to change lock or hide settings for ${settingsSite.name}",
                        onSuccess = applySave,
                        onError = { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                } else {
                    applySave()
                }
            }
        )
    }
}

internal fun buildSlotSiteMap(
    sites: List<SavedSiteEntity>,
    maxSlots: Int = Int.MAX_VALUE
): Map<Int, SavedSiteEntity> {
    if (sites.isEmpty()) return emptyMap()
    val map = LinkedHashMap<Int, SavedSiteEntity>(sites.size)
    val overflow = mutableListOf<SavedSiteEntity>()
    for (site in sites) {
        if (site.position in 0 until maxSlots && site.position !in map) {
            map[site.position] = site
        } else {
            overflow.add(site)
        }
    }
    var nextSlot = 0
    for (site in overflow) {
        while (nextSlot in map) {
            nextSlot++
        }
        map[nextSlot] = site
        nextSlot++
    }
    return map
}
