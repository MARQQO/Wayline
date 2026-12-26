package com.wayline.arrows.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

private data class ConfettiPiece(
    val x0: Float,
    val y0: Float,
    val vx: Float,
    val vy: Float,
    val rot0: Float,
    val rotSpeed: Float,
    val width: Float,
    val height: Float,
    val color: Color,
    val isCircle: Boolean
)

/**
 * Grand Match Finish Celebration Overlay!
 * - Physics confetti & golden ribbon burst (extra dense for Pixel-Art / Daily Swarms)
 * - Radial expanding shockwave rings
 * - Spring-animated card with staggered bouncing Star 1 -> 2 -> 3 synced with onStarPop callbacks
 * - Live stats chips (Moves, Peak Combo, Mistakes)
 * - Shimmering Next Level CTA
 */
@Composable
fun CelebrationOverlay(
    title: String,
    subtitle: String?,
    earnedStars: Int,
    levelId: Int,
    movesMade: Int,
    mistakesMade: Int,
    peakCombo: Int,
    isMegaCelebration: Boolean,
    isDailyMode: Boolean,
    isCustomCppMode: Boolean,
    hasNextLevel: Boolean,
    onStarPop: (Int) -> Unit,
    onNextLevel: () -> Unit,
    onReplay: () -> Unit
) {
    val colors = LocalWaylineColors.current

    val cardScale = remember { Animatable(0.65f) }
    val cardAlpha = remember { Animatable(0f) }
    val burstProgress = remember { Animatable(0f) }
    val starScales = remember { listOf(Animatable(0f), Animatable(0f), Animatable(0f)) }
    val statsAlpha = remember { Animatable(0f) }

    val confettiCount = if (isMegaCelebration) 110 else 78
    val pieces = remember(levelId, isMegaCelebration) {
        val rng = Random(levelId * 31 + earnedStars * 7 + if (isMegaCelebration) 999 else 1)
        val palette = listOf(
            Color(0xFFF2B84B), // warm gold
            Color(0xFFE06D5D), // coral crimson
            Color(0xFF43A047), // emerald
            Color(0xFF2D9CDB), // sky blue
            Color(0xFFFFD54F), // honey yellow
            Color(0xFFAB47BC), // royal plum
            Color(0xFFFFF5E1)  // ivory cream
        )
        List(confettiCount) { i ->
            val angle = (rng.nextFloat() * PI.toFloat() * 1.1f) - PI.toFloat() * 1.05f
            val speed = 280f + rng.nextFloat() * 680f
            ConfettiPiece(
                x0 = 0.5f + (rng.nextFloat() - 0.5f) * 0.28f,
                y0 = if (i % 3 == 0) 0.44f else 0.14f,
                vx = cos(angle) * speed * (if (rng.nextBoolean()) 1f else -1f),
                vy = -340f - rng.nextFloat() * 440f,
                rot0 = rng.nextFloat() * 360f,
                rotSpeed = (rng.nextFloat() - 0.5f) * 540f,
                width = 8f + rng.nextFloat() * 12f,
                height = 5f + rng.nextFloat() * 9f,
                color = palette[i % palette.size],
                isCircle = i % 4 == 0
            )
        }
    }

    LaunchedEffect(Unit) {
        cardAlpha.animateTo(1f, tween(220))
    }
    LaunchedEffect(Unit) {
        cardScale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
        )
    }
    LaunchedEffect(Unit) {
        burstProgress.animateTo(1f, tween(durationMillis = 2200, easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        delay(220L)
        for (i in 0 until 3) {
            if (i < earnedStars) {
                onStarPop(i + 1)
                starScales[i].animateTo(
                    1f,
                    spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow)
                )
            } else {
                starScales[i].animateTo(0.85f, tween(180))
            }
            delay(170L)
        }
        statsAlpha.animateTo(1f, tween(300))
    }

    val inf = rememberInfiniteTransition(label = "victoryPulse")
    val glowPulse by inf.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.54f * cardAlpha.value)),
        contentAlignment = Alignment.Center
    ) {
        // Confetti & golden shockwave rings behind/around card
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val bp = burstProgress.value
            val tSec = bp * 2.2f

            // Expanding golden shockwave rings
            for (r in 0..2) {
                val local = ((bp * 1.8f) - r * 0.22f).coerceIn(0f, 1f)
                if (local > 0f && local < 1f) {
                    val alpha = (1f - local) * (if (isMegaCelebration) 0.45f else 0.30f)
                    drawCircle(
                        color = colors.starGold.copy(alpha = alpha),
                        radius = 40f + local * min(w, h) * 0.65f,
                        center = Offset(w * 0.5f, h * 0.48f),
                        style = Stroke(width = (8f * (1f - local)).coerceAtLeast(1.5f))
                    )
                }
            }

            // Physics confetti pieces
            val gravity = 620f
            for (p in pieces) {
                val px = p.x0 * w + p.vx * tSec * 0.62f
                val py = p.y0 * h + p.vy * tSec + 0.5f * gravity * tSec * tSec
                val fade = (1f - ((bp - 0.58f) / 0.42f).coerceIn(0f, 1f))
                if (fade <= 0.01f || py > h + 40f) continue
                val rot = p.rot0 + p.rotSpeed * tSec
                if (p.isCircle) {
                    drawCircle(
                        color = p.color.copy(alpha = fade * 0.92f),
                        radius = p.width * 0.45f,
                        center = Offset(px, py)
                    )
                } else {
                    rotate(degrees = rot, pivot = Offset(px, py)) {
                        drawRect(
                            color = p.color.copy(alpha = fade * 0.94f),
                            topLeft = Offset(px - p.width / 2f, py - p.height / 2f),
                            size = Size(p.width, p.height)
                        )
                    }
                }
            }
        }

        // Bouncy Victory Card
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .graphicsLayer {
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                    alpha = cardAlpha.value
                }
                .shadow(24.dp, RoundedCornerShape(28.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isMegaCelebration) {
                    Surface(
                        color = colors.starGold.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = colors.starGold,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isDailyMode) "DAILY MASTERED" else "ARTWORK UNLOCKED",
                                color = colors.titleAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.4.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Staggered bouncing stars
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (s in 0 until 3) {
                        val earned = s < earnedStars
                        val sc = starScales[s].value
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(if (s == 1) 56.dp else 48.dp)
                                .graphicsLayer {
                                    scaleX = sc * (if (earned && sc >= 0.99f) glowPulse else 1f)
                                    scaleY = sc * (if (earned && sc >= 0.99f) glowPulse else 1f)
                                    rotationZ = (1f - sc) * (if (s == 0) -25f else if (s == 2) 25f else 0f)
                                }
                        ) {
                            if (earned) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        color = colors.starGold.copy(alpha = 0.18f),
                                        radius = size.minDimension * 0.50f
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = if (earned) colors.starGold else colors.divider,
                                modifier = Modifier.size(if (s == 1) 50.dp else 42.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Compact live stats pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = statsAlpha.value },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    VictoryStatChip("Moves", "$movesMade", colors.titleAccent)
                    VictoryStatChip("Combo", "x${peakCombo.coerceAtLeast(1)}", Color(0xFF43A047))
                    VictoryStatChip("Misses", "$mistakesMade", if (mistakesMade == 0) Color(0xFF2D9CDB) else colors.arrowError)
                }

                if (levelId < 50 && !isDailyMode && !isCustomCppMode) {
                    val nextUnlocks = ObstacleCatalog.newlyUnlockedOn(levelId + 1)
                    if (nextUnlocks.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = colors.titleAccent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                "Next unlocks: ${nextUnlocks.joinToString { it.name }}",
                                color = colors.titleAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.primaryAction)
                        .bounceClick(onClick = onNextLevel),
                    contentAlignment = Alignment.Center
                ) {
                    ShimmerSheenOverlay(
                        color = Color.White,
                        periodMs = 2600,
                        modifier = Modifier.matchParentSize()
                    )
                    Text(
                        text = when {
                            isCustomCppMode -> "Next C++ Swarm"
                            hasNextLevel -> "Next Level  →"
                            else -> "Home"
                        },
                        color = colors.primaryActionText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Spacer(Modifier.height(6.dp))

                TextButton(onClick = onReplay, modifier = Modifier.fillMaxWidth()) {
                    Text("Replay", color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun VictoryStatChip(label: String, value: String, accent: Color) {
    val colors = LocalWaylineColors.current
    Surface(
        color = colors.background,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = accent, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(label, color = colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
