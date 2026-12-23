package com.wayline.arrows.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HeartIndicator(
    heartsRemaining: Int,
    lastBrokenIndex: Int?,
    breakNonce: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaylineColors.current
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in 0 until 3) {
            val isFull = i < heartsRemaining
            val isBreaking = (lastBrokenIndex == i && !isFull && breakNonce > 0)
            SingleAnimatedHeart(
                isFull = isFull,
                isBreaking = isBreaking,
                breakNonce = breakNonce,
                activeColor = colors.heartActive,
                emptyColor = colors.heartEmpty
            )
        }
    }
}

@Composable
private fun SingleAnimatedHeart(
    isFull: Boolean,
    isBreaking: Boolean,
    breakNonce: Int,
    activeColor: Color,
    emptyColor: Color
) {
    val breakProgress = remember { Animatable(1f) }
    LaunchedEffect(isBreaking, breakNonce) {
        if (isBreaking) {
            breakProgress.snapTo(0f)
            breakProgress.animateTo(1f, animationSpec = tween(560, easing = FastOutSlowInEasing))
        } else {
            breakProgress.snapTo(1f)
        }
    }

    Canvas(modifier = Modifier.size(26.dp)) {
        val w = size.width
        val h = size.height
        if (isFull) {
            drawHeartPath(w, h, activeColor)
        } else if (isBreaking && breakProgress.value < 0.99f) {
            val p = breakProgress.value
            val alpha = (1f - p).coerceIn(0f, 1f)
            drawHeartPath(w, h, emptyColor)

            withTransform({
                translate(left = -p * w * 0.24f, top = p * h * 0.16f)
                rotate(degrees = -p * 26f, pivot = Offset(w * 0.5f, h * 0.55f))
            }) {
                drawHalfHeart(w, h, isLeft = true, color = activeColor.copy(alpha = alpha))
            }
            withTransform({
                translate(left = p * w * 0.24f, top = p * h * 0.16f)
                rotate(degrees = p * 26f, pivot = Offset(w * 0.5f, h * 0.55f))
            }) {
                drawHalfHeart(w, h, isLeft = false, color = activeColor.copy(alpha = alpha))
            }
            val cx = w * 0.5f
            val cy = h * 0.45f
            for (k in 0 until 7) {
                val angle = (k * 51.4 + 18.0) * Math.PI / 180.0
                val dist = p * w * 0.58f
                drawCircle(
                    color = activeColor.copy(alpha = alpha * 0.85f),
                    radius = (1f - p * 0.6f) * 2.3f,
                    center = Offset(cx + (cos(angle) * dist).toFloat(), cy + (sin(angle) * dist).toFloat())
                )
            }
        } else {
            drawHeartPath(w, h, emptyColor)
        }
    }
}

private fun DrawScope.drawHeartPath(w: Float, h: Float, color: Color) {
    val path = Path().apply {
        moveTo(w * 0.5f, h * 0.86f)
        cubicTo(w * 0.14f, h * 0.62f, w * 0.05f, h * 0.34f, w * 0.26f, h * 0.19f)
        cubicTo(w * 0.39f, h * 0.10f, w * 0.50f, h * 0.22f, w * 0.50f, h * 0.32f)
        cubicTo(w * 0.50f, h * 0.22f, w * 0.61f, h * 0.10f, w * 0.74f, h * 0.19f)
        cubicTo(w * 0.95f, h * 0.34f, w * 0.86f, h * 0.62f, w * 0.5f, h * 0.86f)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawHalfHeart(w: Float, h: Float, isLeft: Boolean, color: Color) {
    val path = Path().apply {
        if (isLeft) {
            moveTo(w * 0.5f, h * 0.86f)
            cubicTo(w * 0.14f, h * 0.62f, w * 0.05f, h * 0.34f, w * 0.26f, h * 0.19f)
            cubicTo(w * 0.39f, h * 0.10f, w * 0.50f, h * 0.22f, w * 0.50f, h * 0.32f)
            lineTo(w * 0.44f, h * 0.50f)
            lineTo(w * 0.54f, h * 0.66f)
            close()
        } else {
            moveTo(w * 0.5f, h * 0.86f)
            lineTo(w * 0.54f, h * 0.66f)
            lineTo(w * 0.44f, h * 0.50f)
            lineTo(w * 0.50f, h * 0.32f)
            cubicTo(w * 0.50f, h * 0.22f, w * 0.61f, h * 0.10f, w * 0.74f, h * 0.19f)
            cubicTo(w * 0.95f, h * 0.34f, w * 0.86f, h * 0.62f, w * 0.5f, h * 0.86f)
            close()
        }
    }
    drawPath(path, color = color)
}
