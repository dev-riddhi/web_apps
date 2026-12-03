package com.webapp.riddhiramansarkar.com.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ChevronButton(
    isLeft: Boolean,
    enabled: Boolean,
    tint: Color,
    description: String,
    onClick: () -> Unit
) {
    val iconColor = if (enabled) tint else tint.copy(alpha = 0.32f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 42.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            val path = Path().apply {
                if (isLeft) {
                    moveTo(size.width * 0.68f, size.height * 0.14f)
                    lineTo(size.width * 0.26f, size.height * 0.5f)
                    lineTo(size.width * 0.68f, size.height * 0.86f)
                } else {
                    moveTo(size.width * 0.32f, size.height * 0.14f)
                    lineTo(size.width * 0.74f, size.height * 0.5f)
                    lineTo(size.width * 0.32f, size.height * 0.86f)
                }
            }
            drawPath(
                path = path,
                color = iconColor,
                style = Stroke(
                    width = 2.4.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
fun HomeIconButton(
    tint: Color,
    description: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 42.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Canvas(modifier = Modifier.size(20.dp)) {
            val strokeWidth = 2.1.dp.toPx()
            val roofAndBody = Path().apply {
                moveTo(size.width * 0.14f, size.height * 0.48f)
                lineTo(size.width * 0.50f, size.height * 0.14f)
                lineTo(size.width * 0.86f, size.height * 0.48f)
                moveTo(size.width * 0.24f, size.height * 0.42f)
                lineTo(size.width * 0.24f, size.height * 0.86f)
                lineTo(size.width * 0.76f, size.height * 0.86f)
                lineTo(size.width * 0.76f, size.height * 0.42f)
            }
            drawPath(
                path = roofAndBody,
                color = tint,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
fun ReloadIconButton(
    tint: Color,
    isRefreshing: Boolean,
    description: String,
    onClick: () -> Unit
) {
    val rotation = if (isRefreshing) {
        val transition = rememberInfiniteTransition(label = "reloadSpin")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "reloadAngle"
        )
        anim
    } else {
        0f
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 38.dp)
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Canvas(
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { rotationZ = rotation }
        ) {
            val strokeWidth = 2.0.dp.toPx()
            val inset = strokeWidth * 0.65f
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            drawArc(
                color = tint,
                startAngle = -35f,
                sweepAngle = 295f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Arrowhead at the top-right end of the arc (-35 deg)
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = arcSize.width / 2f
            val rad = Math.toRadians(-35.0)
            val tipX = cx + (r * cos(rad)).toFloat()
            val tipY = cy + (r * sin(rad)).toFloat()
            val arrowLen = size.minDimension * 0.24f
            val arrowPath = Path().apply {
                moveTo(tipX - arrowLen * 0.95f, tipY - arrowLen * 0.10f)
                lineTo(tipX, tipY)
                lineTo(tipX + arrowLen * 0.05f, tipY - arrowLen * 0.95f)
            }
            drawPath(
                path = arrowPath,
                color = tint,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
fun RamChipIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 1.9.dp.toPx()
        val bodyLeft = this.size.width * 0.22f
        val bodyTop = this.size.height * 0.22f
        val bodySize = this.size.width * 0.56f

        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodySize, bodySize),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(this.size.width * 0.37f, this.size.height * 0.37f),
            size = Size(this.size.width * 0.26f, this.size.height * 0.26f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            style = Stroke(width = stroke * 0.85f)
        )

        val pinOffsets = floatArrayOf(0.35f, 0.50f, 0.65f)
        for (p in pinOffsets) {
            drawLine(
                tint,
                Offset(this.size.width * p, this.size.height * 0.08f),
                Offset(this.size.width * p, bodyTop),
                stroke,
                StrokeCap.Round
            )
            drawLine(
                tint,
                Offset(this.size.width * p, bodyTop + bodySize),
                Offset(this.size.width * p, this.size.height * 0.92f),
                stroke,
                StrokeCap.Round
            )
            drawLine(
                tint,
                Offset(this.size.width * 0.08f, this.size.height * p),
                Offset(bodyLeft, this.size.height * p),
                stroke,
                StrokeCap.Round
            )
            drawLine(
                tint,
                Offset(bodyLeft + bodySize, this.size.height * p),
                Offset(this.size.width * 0.92f, this.size.height * p),
                stroke,
                StrokeCap.Round
            )
        }
    }
}

@Composable
fun PlusIcon(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 2.2.dp.toPx()
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val arm = this.size.minDimension * 0.34f
        drawLine(
            tint,
            Offset(cx - arm, cy),
            Offset(cx + arm, cy),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            tint,
            Offset(cx, cy - arm),
            Offset(cx, cy + arm),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun GearIcon(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 1.9.dp.toPx()
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val innerR = this.size.minDimension * 0.17f
        val outerR = this.size.minDimension * 0.32f
        val toothTip = this.size.minDimension * 0.43f
        drawCircle(
            color = tint,
            radius = innerR,
            center = Offset(cx, cy),
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = tint,
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = stroke)
        )
        for (i in 0 until 6) {
            val angle = Math.toRadians(i * 60.0)
            val sx = cx + (outerR * cos(angle)).toFloat()
            val sy = cy + (outerR * sin(angle)).toFloat()
            val ex = cx + (toothTip * cos(angle)).toFloat()
            val ey = cy + (toothTip * sin(angle)).toFloat()
            drawLine(
                tint,
                Offset(sx, sy),
                Offset(ex, ey),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun TasksWindowIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 2.0.dp.toPx()
        val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
        drawRoundRect(
            color = tint.copy(alpha = 0.65f),
            topLeft = Offset(this.size.width * 0.10f, this.size.height * 0.10f),
            size = Size(this.size.width * 0.60f, this.size.height * 0.60f),
            cornerRadius = corner,
            style = Stroke(width = stroke)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(this.size.width * 0.30f, this.size.height * 0.30f),
            size = Size(this.size.width * 0.60f, this.size.height * 0.60f),
            cornerRadius = corner,
            style = Stroke(width = stroke)
        )
    }
}

@Composable
fun CloseCrossIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 2.2.dp.toPx()
        drawLine(
            color = tint,
            start = Offset(this.size.width * 0.22f, this.size.height * 0.22f),
            end = Offset(this.size.width * 0.78f, this.size.height * 0.78f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(this.size.width * 0.78f, this.size.height * 0.22f),
            end = Offset(this.size.width * 0.22f, this.size.height * 0.78f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun HiddenLockIcon(tint: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = 2.0.dp.toPx()
        val bodyTop = this.size.height * 0.44f
        val bodyHeight = this.size.height * 0.44f
        val bodyLeft = this.size.width * 0.18f
        val bodyWidth = this.size.width * 0.64f
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx()),
            style = Stroke(width = stroke)
        )
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(this.size.width * 0.28f, this.size.height * 0.14f),
            size = Size(this.size.width * 0.44f, this.size.height * 0.56f),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
    }
}
