package com.wayline.arrows.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Tactile spring squash-and-stretch press feedback for any clickable element. */
fun Modifier.bounceClick(
    pressedScale: Float = 0.93f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "bounceScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

private data class AmbientOrb(
    val xFrac: Float,
    val yFrac: Float,
    val radius: Float,
    val speed: Float,
    val phase: Float,
    val driftAmp: Float,
    val useAccent: Boolean
)

/** Soft floating ambient light motes giving Menu & Gameplay warm living depth. */
@Composable
fun AmbientParticles(
    tintPrimary: Color,
    tintAccent: Color,
    modifier: Modifier = Modifier,
    count: Int = 18
) {
    val orbs = remember(count) {
        val rng = Random(2026)
        List(count) { idx ->
            AmbientOrb(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                radius = 3.5f + rng.nextFloat() * 14f,
                speed = 0.5f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                driftAmp = 14f + rng.nextFloat() * 26f,
                useAccent = idx % 3 == 0
            )
        }
    }

    val inf = rememberInfiniteTransition(label = "ambientOrbs")
    val t by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambientPhase"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        for (orb in orbs) {
            val angle = t * orb.speed + orb.phase
            val cx = orb.xFrac * w + sin(angle) * orb.driftAmp
            val cy = orb.yFrac * h + cos(angle * 0.7f) * orb.driftAmp * 0.8f
            val pulse = 0.55f + 0.45f * sin(angle * 1.4f)
            val base = if (orb.useAccent) tintAccent else tintPrimary
            drawCircle(
                color = base.copy(alpha = 0.045f * pulse),
                radius = orb.radius * (0.9f + 0.16f * pulse),
                center = Offset(cx, cy)
            )
        }
    }
}

/** Diagonal soft light sheen sweep for primary CTAs and feature cards. */
@Composable
fun ShimmerSheenOverlay(
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    periodMs: Int = 3400
) {
    val inf = rememberInfiniteTransition(label = "sheen")
    val progress by inf.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(periodMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sheenX"
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val bandW = w * 0.28f
        val startX = progress * w - bandW * 0.5f
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    color.copy(alpha = 0.22f),
                    Color.Transparent
                ),
                start = Offset(startX, 0f),
                end = Offset(startX + bandW, size.height)
            )
        )
    }
}
