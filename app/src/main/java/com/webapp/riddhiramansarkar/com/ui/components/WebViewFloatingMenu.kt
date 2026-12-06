package com.webapp.riddhiramansarkar.com.ui.components

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.IconButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Custom floating WebView controls menu built from scratch:
 * - Collapsed: single tap passes through to [targetView], double tap opens the menu,
 *   long-press + drag repositions the icon anywhere on the WebView (saved via [onPositionSaved]),
 *   and idle alpha respects [maxTransparencyPercent] after 2 seconds idle.
 * - Expanded: single tap on the trigger button (or outside scrim) closes the menu immediately.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun WebViewFloatingMenu(
    targetView: View,
    isDarkTheme: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isRefreshing: Boolean,
    totalAppRamMb: Int,
    maxTransparencyPercent: Int = 78,
    savedXFraction: Float = 1f,
    savedYFraction: Float = 1f,
    onPositionSaved: (xFraction: Float, yFraction: Float) -> Unit = { _, _ -> },
    onExitHome: () -> Unit,
    onCloseSite: () -> Unit = {},
    siteIconBitmap: ImageBitmap? = null,
    siteBadgeText: String = "",
    siteAccentColorHex: Long = 0xFF6750A4,
    onGoToSiteHomeUrl: () -> Unit = {},
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    showYouTubeControls: Boolean = false,
    youTubeMenuTitle: String = "YouTube",
    ytForceQuality: String = "off",
    ytAvailableQualities: List<Pair<String, String>> = emptyList(),
    ytAudioStreamInfo: String = "",
    ytHideVideoInBackground: Boolean = false,
    ytForceHideVideo: Boolean = false,
    onSelectYtForceQuality: (String) -> Unit = {},
    onToggleYtHideVideoInBackground: (Boolean) -> Unit = {},
    onToggleYtForceHideVideo: (Boolean) -> Unit = {},
    onRefreshYtQualities: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val triggerSizeDp = 56.dp
    val edgeMarginDp = 16.dp
    val cardGapDp = 10.dp
    val triggerSizePx = with(density) { triggerSizeDp.toPx() }
    val marginPx = with(density) { edgeMarginDp.toPx() }
    val gapPx = with(density) { cardGapDp.toPx().roundToInt() }

    var expanded by remember { mutableStateOf(false) }
    var isIdleTransparent by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var triggerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var offsetXPx by remember { mutableFloatStateOf(0f) }
    var offsetYPx by remember { mutableFloatStateOf(0f) }

    val currentOnPositionSaved by rememberUpdatedState(onPositionSaved)

    LaunchedEffect(containerSize, savedXFraction, savedYFraction, navBottomPx, isDragging) {
        if (!isDragging && containerSize.width > 0 && containerSize.height > 0) {
            val (rx, ry) = resolveFloatingMenuOffsetPx(
                containerWidthPx = containerSize.width.toFloat(),
                containerHeightPx = containerSize.height.toFloat(),
                triggerSizePx = triggerSizePx,
                marginPx = marginPx,
                bottomInsetPx = navBottomPx,
                xFraction = savedXFraction,
                yFraction = savedYFraction
            )
            offsetXPx = rx
            offsetYPx = ry
        }
    }

    val cardBgColor = if (isDarkTheme) Color.Black else Color.White
    val cardContentColor = if (isDarkTheme) Color.White else Color.Black
    val cardBorder = BorderStroke(
        width = 1.dp,
        color = if (isDarkTheme) Color.White.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.2f)
    )

    LaunchedEffect(expanded, isDragging) {
        if (expanded || isDragging) {
            isIdleTransparent = false
        } else {
            isIdleTransparent = false
            delay(2000L)
            isIdleTransparent = true
        }
    }

    val idleAlpha = (1f - maxTransparencyPercent.coerceIn(0, 100) / 100f).coerceIn(0f, 1f)
    val triggerAlpha by animateFloatAsState(
        targetValue = when {
            expanded || isDragging -> 1f
            isIdleTransparent -> idleAlpha
            else -> 0.85f
        },
        animationSpec = tween(durationMillis = 400),
        label = "floatingMenuAlpha"
    )
    val triggerScale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1f,
        animationSpec = tween(durationMillis = 140),
        label = "floatingMenuDragScale"
    )

    val triggerCenterX = offsetXPx + triggerSizePx / 2f
    val triggerCenterY = offsetYPx + triggerSizePx / 2f
    val (expandUpward, alignEnd) = resolveFloatingMenuExpandDirection(
        triggerCenterX = triggerCenterX,
        triggerCenterY = triggerCenterY,
        containerWidthPx = containerSize.width.toFloat(),
        containerHeightPx = containerSize.height.toFloat()
    )
    val transformOrigin = TransformOrigin(
        pivotFractionX = if (alignEnd) 1f else 0f,
        pivotFractionY = if (expandUpward) 1f else 0f
    )
    val expandOrigin = if (expandUpward) Alignment.Bottom else Alignment.Top
    val cardAlignment = if (alignEnd) Alignment.End else Alignment.Start

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
    ) {
        // Single-tap scrim outside the menu closes it cleanly
        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { expanded = false }
                        )
                    }
            )
        }

        if (containerSize.width > 0 && containerSize.height > 0) {
            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    // Child 0: Fixed Box wrapper so measurables always contains menu + trigger slots
                    Box {
                        AnimatedVisibility(
                            visible = expanded,
                            enter = fadeIn(tween(180)) +
                                scaleIn(
                                    initialScale = 0.86f,
                                    transformOrigin = transformOrigin,
                                    animationSpec = tween(200)
                                ) +
                                expandVertically(expandFrom = expandOrigin),
                            exit = fadeOut(tween(140)) +
                                scaleOut(
                                    targetScale = 0.88f,
                                    transformOrigin = transformOrigin,
                                    animationSpec = tween(150)
                                ) +
                                shrinkVertically(shrinkTowards = expandOrigin)
                        ) {
                            Column(
                                horizontalAlignment = cardAlignment,
                                verticalArrangement = Arrangement.spacedBy(cardGapDp)
                            ) {
                                // Top Section: YouTube Controls (only shown on YouTube)
                                if (showYouTubeControls) {
                                    YouTubeFloatingControlsCard(
                                        title = youTubeMenuTitle,
                                        cardBgColor = cardBgColor,
                                        cardContentColor = cardContentColor,
                                        cardBorder = cardBorder,
                                        ytForceQuality = ytForceQuality,
                                        ytAvailableQualities = ytAvailableQualities,
                                        ytAudioStreamInfo = ytAudioStreamInfo,
                                        ytHideVideoInBackground = ytHideVideoInBackground,
                                        ytForceHideVideo = ytForceHideVideo,
                                        onSelectYtForceQuality = onSelectYtForceQuality,
                                        onToggleYtHideVideoInBackground = onToggleYtHideVideoInBackground,
                                        onToggleYtForceHideVideo = onToggleYtForceHideVideo,
                                        onRefreshYtQualities = onRefreshYtQualities
                                    )
                                }

                                // Card 1: Current Active WebView Memory Usage
                                FloatingMenuCard(
                                    containerColor = cardBgColor,
                                    border = cardBorder
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        RamChipIcon(
                                            tint = cardContentColor,
                                            size = 18.dp
                                        )
                                        Text(
                                            text = "$totalAppRamMb MB",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = cardContentColor
                                        )
                                    }
                                }

                                // Card 2: Page Controls (Site Home URL, Reload, App Home & Close Site)
                                FloatingMenuCard(
                                    containerColor = cardBgColor,
                                    border = cardBorder
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                expanded = false
                                                onGoToSiteHomeUrl()
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            if (siteIconBitmap != null) {
                                                Image(
                                                    bitmap = siteIconBitmap,
                                                    contentDescription = "Go to Site Home URL",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                )
                                            } else {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .background(
                                                            color = Color(siteAccentColorHex),
                                                            shape = CircleShape
                                                        )
                                                ) {
                                                    Text(
                                                        text = siteBadgeText.take(2),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }
                                            }
                                        }
                                        ReloadIconButton(
                                            tint = cardContentColor,
                                            isRefreshing = isRefreshing,
                                            description = "Reload Page",
                                            onClick = onReload
                                        )
                                        HomeIconButton(
                                            tint = cardContentColor,
                                            description = "Exit to Home",
                                            onClick = {
                                                expanded = false
                                                onExitHome()
                                            }
                                        )
                                        IconButton(
                                            onClick = {
                                                expanded = false
                                                onCloseSite()
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            CloseCrossIcon(
                                                tint = cardContentColor,
                                                size = 18.dp
                                            )
                                        }
                                    }
                                }

                                // Card 3: Navigation Controls (Back & Forward)
                                FloatingMenuCard(
                                    containerColor = cardBgColor,
                                    border = cardBorder
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        ChevronButton(
                                            isLeft = true,
                                            enabled = canGoBack,
                                            tint = cardContentColor,
                                            description = "Go Back",
                                            onClick = onBack
                                        )
                                        ChevronButton(
                                            isLeft = false,
                                            enabled = canGoForward,
                                            tint = cardContentColor,
                                            description = "Go Forward",
                                            onClick = onForward
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Child 1: Draggable Trigger Button
                    Surface(
                        shape = CircleShape,
                        color = cardBgColor,
                        border = cardBorder,
                        shadowElevation = if (isDragging) 12.dp else 6.dp,
                        modifier = Modifier
                            .size(triggerSizeDp)
                            .graphicsLayer {
                                alpha = triggerAlpha
                                scaleX = triggerScale
                                scaleY = triggerScale
                            }
                            .onGloballyPositioned { coords -> triggerCoords = coords }
                            .semantics {
                                contentDescription = if (expanded) {
                                    "Close WebView Controls Menu"
                                } else {
                                    "WebView Controls Trigger"
                                }
                            }
                            .pointerInput(expanded, targetView, containerSize, navBottomPx) {
                                if (expanded) {
                                    detectTapGestures(
                                        onTap = { expanded = false }
                                    )
                                } else {
                                    coroutineScope {
                                        var pendingTapJob: Job? = null
                                        var lastTapReleaseUptime = 0L

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val now = SystemClock.uptimeMillis()
                                            val isSecondTap =
                                                pendingTapJob?.isActive == true &&
                                                    (now - lastTapReleaseUptime) <= viewConfiguration.doubleTapTimeoutMillis

                                            if (isSecondTap) {
                                                pendingTapJob?.cancel()
                                                pendingTapJob = null
                                                var movedTooFar = false
                                                var totalSlop = Offset.Zero
                                                val touchSlop = viewConfiguration.touchSlop
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                        ?: break
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    totalSlop += change.positionChange()
                                                    if (totalSlop.getDistance() > touchSlop) {
                                                        movedTooFar = true
                                                    }
                                                }
                                                if (!movedTooFar) {
                                                    isIdleTransparent = false
                                                    expanded = true
                                                }
                                                return@awaitEachGesture
                                            }

                                            val touchSlop = viewConfiguration.touchSlop
                                            var totalSlop = Offset.Zero
                                            var longPressTriggered = false
                                            var movedBeforeLongPress = false
                                            var lastPointerPos = down.position

                                            val releasedQuickly =
                                                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                                    while (true) {
                                                        val event = awaitPointerEvent()
                                                        val change = event.changes.firstOrNull { it.id == down.id }
                                                            ?: return@withTimeoutOrNull true
                                                        if (!change.pressed) {
                                                            return@withTimeoutOrNull true
                                                        }
                                                        lastPointerPos = change.position
                                                        totalSlop += change.positionChange()
                                                        if (totalSlop.getDistance() > touchSlop) {
                                                            movedBeforeLongPress = true
                                                            return@withTimeoutOrNull false
                                                        }
                                                    }
                                                    false
                                                } ?: run {
                                                    longPressTriggered = true
                                                    false
                                                }

                                            if (longPressTriggered) {
                                                pendingTapJob?.cancel()
                                                pendingTapJob = null
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                isIdleTransparent = false
                                                isDragging = true

                                                val maxX = (containerSize.width - triggerSizePx - marginPx)
                                                    .coerceAtLeast(marginPx)
                                                val maxY = (containerSize.height - navBottomPx - triggerSizePx - marginPx)
                                                    .coerceAtLeast(marginPx)
                                                var lastRoot = triggerCoords?.localToRoot(lastPointerPos)

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id }
                                                        ?: break
                                                    if (!change.pressed) {
                                                        change.consume()
                                                        break
                                                    }
                                                    change.consume()
                                                    val coords = triggerCoords
                                                    if (coords != null && coords.isAttached) {
                                                        val currentRoot = coords.localToRoot(change.position)
                                                        val prev = lastRoot
                                                        if (prev != null) {
                                                            val delta = currentRoot - prev
                                                            offsetXPx = (offsetXPx + delta.x).coerceIn(marginPx, maxX)
                                                            offsetYPx = (offsetYPx + delta.y).coerceIn(marginPx, maxY)
                                                        }
                                                        lastRoot = currentRoot
                                                    }
                                                }

                                                isDragging = false
                                                val (newXFrac, newYFrac) = computeFloatingMenuFractions(
                                                    offsetX = offsetXPx,
                                                    offsetY = offsetYPx,
                                                    containerWidthPx = containerSize.width.toFloat(),
                                                    containerHeightPx = containerSize.height.toFloat(),
                                                    triggerSizePx = triggerSizePx,
                                                    marginPx = marginPx,
                                                    bottomInsetPx = navBottomPx
                                                )
                                                currentOnPositionSaved(newXFrac, newYFrac)
                                            } else if (releasedQuickly && !movedBeforeLongPress) {
                                                val coords = triggerCoords
                                                val tapInWindow = if (coords != null && coords.isAttached) {
                                                    coords.localToWindow(down.position)
                                                } else {
                                                    null
                                                }
                                                lastTapReleaseUptime = SystemClock.uptimeMillis()
                                                pendingTapJob?.cancel()
                                                pendingTapJob = launch {
                                                    delay(viewConfiguration.doubleTapTimeoutMillis)
                                                    if (tapInWindow != null) {
                                                        dispatchPassThroughTap(targetView, tapInWindow)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (expanded) {
                                CloseCrossIcon(
                                    tint = cardContentColor,
                                    size = 20.dp
                                )
                            } else {
                                GearIcon(
                                    tint = cardContentColor,
                                    size = 22.dp
                                )
                            }
                        }
                    }
                }
            ) { measurables, constraints ->
                val loose = constraints.copy(minWidth = 0, minHeight = 0)
                val menuPlaceable = if (measurables.size >= 2) measurables[0].measure(loose) else null
                val triggerPlaceable = measurables.last().measure(loose)

                val minX = marginPx.roundToInt()
                val minY = marginPx.roundToInt()
                val maxTriggerX = (constraints.maxWidth - triggerPlaceable.width - minX).coerceAtLeast(minX)
                val maxTriggerY = (constraints.maxHeight - navBottomPx.roundToInt() - triggerPlaceable.height - minY)
                    .coerceAtLeast(minY)
                val triggerX = offsetXPx.roundToInt().coerceIn(minX, maxTriggerX)
                val triggerY = offsetYPx.roundToInt().coerceIn(minY, maxTriggerY)

                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (menuPlaceable != null && menuPlaceable.width > 0 && menuPlaceable.height > 0) {
                        val rawMenuX = if (alignEnd) {
                            triggerX + triggerPlaceable.width - menuPlaceable.width
                        } else {
                            triggerX
                        }
                        val rawMenuY = if (expandUpward) {
                            triggerY - menuPlaceable.height - gapPx
                        } else {
                            triggerY + triggerPlaceable.height + gapPx
                        }
                        val maxMenuX = (constraints.maxWidth - menuPlaceable.width - minX).coerceAtLeast(minX)
                        val maxMenuY = (constraints.maxHeight - navBottomPx.roundToInt() - menuPlaceable.height - minY)
                            .coerceAtLeast(minY)
                        menuPlaceable.placeRelative(
                            x = rawMenuX.coerceIn(minX, maxMenuX),
                            y = rawMenuY.coerceIn(minY, maxMenuY)
                        )
                    }
                    triggerPlaceable.placeRelative(x = triggerX, y = triggerY)
                }
            }
        }
    }
}

private fun dispatchPassThroughTap(targetView: View, tapInWindow: Offset) {
    if (!targetView.isAttachedToWindow) return
    val viewLocation = IntArray(2)
    targetView.getLocationInWindow(viewLocation)
    val (localX, localY) = mapWindowTapToViewLocal(
        tapInWindowX = tapInWindow.x,
        tapInWindowY = tapInWindow.y,
        viewLeftInWindow = viewLocation[0],
        viewTopInWindow = viewLocation[1]
    )
    if (localX < 0f || localY < 0f || localX > targetView.width || localY > targetView.height) {
        return
    }

    val downTime = SystemClock.uptimeMillis()
    val downEvent = MotionEvent.obtain(
        downTime,
        downTime,
        MotionEvent.ACTION_DOWN,
        localX,
        localY,
        0
    ).apply {
        source = InputDevice.SOURCE_TOUCHSCREEN
    }
    targetView.dispatchTouchEvent(downEvent)
    downEvent.recycle()

    targetView.postDelayed({
        if (targetView.isAttachedToWindow) {
            val upTime = SystemClock.uptimeMillis()
            val upEvent = MotionEvent.obtain(
                downTime,
                upTime,
                MotionEvent.ACTION_UP,
                localX,
                localY,
                0
            ).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            targetView.dispatchTouchEvent(upEvent)
            upEvent.recycle()
        }
    }, 24L)
}

@Composable
private fun CompactMenuSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    trackOnColor: Color,
    trackOffColor: Color,
    thumbOnColor: Color,
    thumbOffColor: Color,
    borderColor: Color
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 2.dp,
        animationSpec = tween(durationMillis = 150),
        label = "compactSwitchOffset"
    )
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .width(32.dp)
            .height(18.dp)
            .background(
                color = if (checked) trackOnColor else trackOffColor,
                shape = CircleShape
            )
            .border(
                width = 1.dp,
                color = if (checked) trackOnColor else borderColor,
                shape = CircleShape
            )
            .clickable { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(14.dp)
                .background(
                    color = if (checked) thumbOnColor else thumbOffColor,
                    shape = CircleShape
                )
        )
    }
}

@Composable
private fun YouTubeFloatingControlsCard(
    title: String,
    cardBgColor: Color,
    cardContentColor: Color,
    cardBorder: BorderStroke,
    ytForceQuality: String,
    ytAvailableQualities: List<Pair<String, String>>,
    ytAudioStreamInfo: String,
    ytHideVideoInBackground: Boolean,
    ytForceHideVideo: Boolean,
    onSelectYtForceQuality: (String) -> Unit,
    onToggleYtHideVideoInBackground: (Boolean) -> Unit,
    onToggleYtForceHideVideo: (Boolean) -> Unit,
    onRefreshYtQualities: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefreshYtQualities()
    }
    var qualityDropdownExpanded by remember { mutableStateOf(false) }
    val qualityOptions = remember(ytAvailableQualities) {
        listOf("off" to "Off") + ytAvailableQualities
    }
    val selectedQualityLabel = qualityOptions.firstOrNull { it.first == ytForceQuality }?.second
        ?: ytAvailableQualities.firstOrNull()?.second
        ?: "Off"

    FloatingMenuCard(
        containerColor = cardBgColor,
        border = cardBorder
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .widthIn(min = 176.dp, max = 198.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = cardContentColor
            )
            if (ytAudioStreamInfo.isNotBlank()) {
                Text(
                    text = "Audio: $ytAudioStreamInfo",
                    style = MaterialTheme.typography.labelSmall,
                    color = cardContentColor.copy(alpha = 0.78f)
                )
            }
            HorizontalDivider(color = cardContentColor.copy(alpha = 0.2f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.widthIn(min = 156.dp)
            ) {
                Text(
                    text = "Force Quality",
                    style = MaterialTheme.typography.labelSmall,
                    color = cardContentColor,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cardBgColor,
                        border = BorderStroke(1.dp, cardContentColor.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .height(24.dp)
                            .clickable {
                                onRefreshYtQualities()
                                qualityDropdownExpanded = true
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = "$selectedQualityLabel ▾",
                                style = MaterialTheme.typography.labelSmall,
                                color = cardContentColor
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = qualityDropdownExpanded,
                        onDismissRequest = { qualityDropdownExpanded = false },
                        containerColor = cardBgColor,
                        border = cardBorder
                    ) {
                        qualityOptions.forEach { (value, label) ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (value == ytForceQuality) FontWeight.Bold else FontWeight.Normal,
                                        color = cardContentColor
                                    )
                                },
                                colors = MenuDefaults.itemColors(textColor = cardContentColor),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                onClick = {
                                    qualityDropdownExpanded = false
                                    onSelectYtForceQuality(value)
                                }
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.widthIn(min = 156.dp)
            ) {
                Text(
                    text = "Hide Video (BG)",
                    style = MaterialTheme.typography.labelSmall,
                    color = cardContentColor,
                    modifier = Modifier.weight(1f)
                )
                CompactMenuSwitch(
                    checked = ytHideVideoInBackground,
                    onCheckedChange = onToggleYtHideVideoInBackground,
                    trackOnColor = cardContentColor,
                    trackOffColor = cardBgColor,
                    thumbOnColor = cardBgColor,
                    thumbOffColor = cardContentColor.copy(alpha = 0.8f),
                    borderColor = cardContentColor.copy(alpha = 0.4f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.widthIn(min = 156.dp)
            ) {
                Text(
                    text = "Force Hide Video",
                    style = MaterialTheme.typography.labelSmall,
                    color = cardContentColor,
                    modifier = Modifier.weight(1f)
                )
                CompactMenuSwitch(
                    checked = ytForceHideVideo,
                    onCheckedChange = onToggleYtForceHideVideo,
                    trackOnColor = cardContentColor,
                    trackOffColor = cardBgColor,
                    thumbOnColor = cardBgColor,
                    thumbOffColor = cardContentColor.copy(alpha = 0.8f),
                    borderColor = cardContentColor.copy(alpha = 0.4f)
                )
            }
        }
    }
}

internal fun resolveFloatingMenuOffsetPx(
    containerWidthPx: Float,
    containerHeightPx: Float,
    triggerSizePx: Float,
    marginPx: Float,
    bottomInsetPx: Float,
    xFraction: Float,
    yFraction: Float
): Pair<Float, Float> {
    val availWidth = (containerWidthPx - triggerSizePx - marginPx * 2f).coerceAtLeast(0f)
    val availHeight = (containerHeightPx - bottomInsetPx - triggerSizePx - marginPx * 2f).coerceAtLeast(0f)
    val x = marginPx + xFraction.coerceIn(0f, 1f) * availWidth
    val y = marginPx + yFraction.coerceIn(0f, 1f) * availHeight
    return x to y
}

internal fun computeFloatingMenuFractions(
    offsetX: Float,
    offsetY: Float,
    containerWidthPx: Float,
    containerHeightPx: Float,
    triggerSizePx: Float,
    marginPx: Float,
    bottomInsetPx: Float
): Pair<Float, Float> {
    val availWidth = (containerWidthPx - triggerSizePx - marginPx * 2f)
    val availHeight = (containerHeightPx - bottomInsetPx - triggerSizePx - marginPx * 2f)
    val xFrac = if (availWidth > 0f) ((offsetX - marginPx) / availWidth).coerceIn(0f, 1f) else 1f
    val yFrac = if (availHeight > 0f) ((offsetY - marginPx) / availHeight).coerceIn(0f, 1f) else 1f
    return xFrac to yFrac
}

internal fun resolveFloatingMenuExpandDirection(
    triggerCenterX: Float,
    triggerCenterY: Float,
    containerWidthPx: Float,
    containerHeightPx: Float
): Pair<Boolean, Boolean> {
    val expandUpward = triggerCenterY > containerHeightPx / 2f
    val alignEnd = triggerCenterX >= containerWidthPx / 2f
    return expandUpward to alignEnd
}

internal fun mapWindowTapToViewLocal(
    tapInWindowX: Float,
    tapInWindowY: Float,
    viewLeftInWindow: Int,
    viewTopInWindow: Int
): Pair<Float, Float> {
    return (tapInWindowX - viewLeftInWindow) to (tapInWindowY - viewTopInWindow)
}
