package com.wayline.arrows.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class LiquidBubble(
    val xFrac: Float,
    val yBias: Float,
    val radius: Float,
    val phase: Float,
    val speed: Float
)

/**
 * Full-screen organic liquid morph curtain.
 * Rises with layered sine-wave crests and floating specular bubbles,
 * calls [onPeakCovered] once the screen is fully submerged so navigation feels seamless,
 * then flows smoothly away to reveal the @marqqo1 YouTube card in Settings.
 */
@Composable
fun LiquidTransitionOverlay(
    triggerNonce: Int,
    primaryColor: Color,
    accentColor: Color,
    onPeakCovered: () -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (triggerNonce <= 0) return

    val progress = remember(triggerNonce) { Animatable(0f) }
    var peakFired by remember(triggerNonce) { mutableStateOf(false) }

    val bubbles = remember(triggerNonce) {
        val rng = Random(triggerNonce * 97 + 13)
        List(26) {
            LiquidBubble(
                xFrac = 0.04f + rng.nextFloat() * 0.92f,
                yBias = rng.nextFloat() * 0.85f,
                radius = 6f + rng.nextFloat() * 20f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                speed = 1.1f + rng.nextFloat() * 1.4f
            )
        }
    }

    LaunchedEffect(triggerNonce) {
        progress.snapTo(0f)
        val peakJob = launch {
            delay(500L)
            if (!peakFired) {
                peakFired = true
                onPeakCovered()
            }
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
        )
        peakJob.join()
        onFinished()
    }

    val p = progress.value

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // Phase 0..0.5: liquid surges UP from bottom to fully cover screen
        // Phase 0.5..1.0: liquid drains UP off top revealing the destination screen
        val bottomEdgeY = if (p <= 0.5f) h + 80f else h * (1f - ((p - 0.5f) / 0.5f) * 1.25f)
        val topEdgeY = if (p <= 0.5f) h * (1f - (p / 0.5f) * 1.20f) else -120f
        val waveAmp = (sin(p * PI.toFloat()) * 68f).coerceAtLeast(12f)
        val waveShift = p * 4.5f * PI.toFloat()

        // Secondary trailing silk wave (slightly offset hue)
        val backPath = Path().apply {
            moveTo(0f, bottomEdgeY + 60f)
            val steps = 32
            for (i in 0..steps) {
                val x = (i.toFloat() / steps) * w
                val crest = sin((i.toFloat() / steps) * 2.5f * PI.toFloat() + waveShift + 1.2f) * waveAmp * 1.15f
                lineTo(x, topEdgeY - 38f + crest)
            }
            lineTo(w, bottomEdgeY + 60f)
            close()
        }
        drawPath(
            path = backPath,
            color = accentColor.copy(alpha = 0.55f)
        )

        // Primary rich glossy liquid body
        val mainPath = Path().apply {
            moveTo(0f, bottomEdgeY + 20f)
            val steps = 36
            for (i in 0..steps) {
                val x = (i.toFloat() / steps) * w
                val w1 = sin((i.toFloat() / steps) * 3.0f * PI.toFloat() + waveShift) * waveAmp
                val w2 = sin((i.toFloat() / steps) * 6.0f * PI.toFloat() - waveShift * 0.6f) * (waveAmp * 0.28f)
                lineTo(x, topEdgeY + w1 + w2)
            }
            if (p > 0.5f) {
                // Organic trailing bottom wave draining upward
                for (i in steps downTo 0) {
                    val x = (i.toFloat() / steps) * w
                    val tail = sin((i.toFloat() / steps) * 2.6f * PI.toFloat() - waveShift * 0.8f) * waveAmp * 0.9f
                    lineTo(x, bottomEdgeY + tail)
                }
            } else {
                lineTo(w, bottomEdgeY + 20f)
            }
            close()
        }
        drawPath(
            path = mainPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor,
                    primaryColor,
                    Color(0xFF9C2E2E)
                ),
                startY = topEdgeY,
                endY = bottomEdgeY
            )
        )

        // Specular rising droplets / bubbles inside the liquid body
        for (b in bubbles) {
            val cy = bottomEdgeY - (bottomEdgeY - topEdgeY) * ((b.yBias + p * b.speed) % 1f)
            val cx = b.xFrac * w + sin(waveShift + b.phase) * 18f
            if (cy in (topEdgeY - 20f)..(bottomEdgeY + 20f)) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f * sin(p * PI.toFloat())),
                    radius = b.radius,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.45f * sin(p * PI.toFloat())),
                    radius = b.radius * 0.30f,
                    center = Offset(cx - b.radius * 0.28f, cy - b.radius * 0.28f)
                )
            }
        }
    }
}
