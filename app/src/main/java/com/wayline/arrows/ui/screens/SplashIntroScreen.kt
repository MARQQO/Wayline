package com.wayline.arrows.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlinx.coroutines.delay

@Composable
fun SplashIntroScreen(
    isRepeatLaunch: Boolean,
    onFinished: () -> Unit
) {
    val colors = LocalWaylineColors.current
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val duration = if (isRepeatLaunch) 650 else 1350
        progress.animateTo(1f, tween(duration, easing = FastOutSlowInEasing))
        delay(if (isRepeatLaunch) 120L else 280L)
        onFinished()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.size(112.dp)) {
                val p = progress.value
                val step = size.width / 4f
                val gridAlpha = (p * 1.4f).coerceIn(0f, 0.25f)
                for (i in 0..4) {
                    val pos = i * step
                    drawLine(colors.arrowPrimary.copy(alpha = gridAlpha), Offset(pos, 0f), Offset(pos, size.height), 1.5f)
                    drawLine(colors.arrowPrimary.copy(alpha = gridAlpha), Offset(0f, pos), Offset(size.width, pos), 1.5f)
                }
                val path = Path().apply {
                    moveTo(step * 0.8f, step * 3.1f)
                    lineTo(step * 0.8f, step * 1.6f)
                    lineTo(step * 2.2f, step * 1.6f)
                    lineTo(step * 2.2f, step * 0.9f)
                    lineTo(step * (2.2f + 1.1f * p), step * 0.9f)
                }
                drawPath(
                    path = path,
                    color = colors.arrowPrimary.copy(alpha = p),
                    style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "WAYLINE",
                color = colors.textPrimary.copy(alpha = progress.value),
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 6.sp
            )
        }
    }
}
