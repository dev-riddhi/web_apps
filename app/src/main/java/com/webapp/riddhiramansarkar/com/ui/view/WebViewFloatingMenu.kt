package com.webapp.riddhiramansarkar.com.ui.view

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.webapp.riddhiramansarkar.com.model.AppSettingsStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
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
    ramUsageMbFlow: StateFlow<Int>,
    maxTransparencyPercent: Int = AppSettingsStore.DEFAULT_FLOATING_MENU_MAX_TRANSPARENCY_PERCENT,
    savedXFraction: Float = AppSettingsStore.DEFAULT_FLOATING_MENU_X_FRACTION,
    savedYFraction: Float = AppSettingsStore.DEFAULT_FLOATING_MENU_Y_FRACTION,
    onPositionSaved: (xFraction: Float, yFraction: Float) -> Unit = { _, _ -> },
    onExitHome: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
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
    val totalAppRamMb by ramUsageMbFlow.collectAsState()
    val webViewRamMb = (totalAppRamMb - 32).coerceAtLeast(14)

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
                                            text = "$webViewRamMb MB",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = cardContentColor
                                        )
                                    }
                                }

                                // Card 2: Page Controls (Reload & Exit Home)
                                FloatingMenuCard(
                                    containerColor = cardBgColor,
                                    border = cardBorder
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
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

@Composable
private fun FloatingMenuCard(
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
