package com.wayline.arrows.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.ads.MarqqoVideoConfig
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Animated Liquid YouTube Family Card (@marqqo1):
 * - When arriving from the MainMenu 5-node strip liquid portal (`startArmed = true`),
 *   it glows with flowing dual liquid waves & rising bubbles; tapping once goes straight to YouTube!
 * - When opened normally via Settings gear icon (`startArmed = false`),
 *   the 1st tap plays a liquid splash sound + activates the glowing liquid wave morph,
 *   and the 2nd tap plays a crisp liquid pop + opens YouTube directly.
 */
@Composable
fun YoutubeFamilyCard(
    startArmed: Boolean = false,
    onLiquidArm: () -> Unit = {},
    onOpenYoutube: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalWaylineColors.current
    val isDark = colors.background.luminance() < 0.3f
    var isLiquidArmed by remember(startArmed) { mutableStateOf(startArmed) }

    val cardBg by animateColorAsState(
        targetValue = when {
            isLiquidArmed && isDark -> Color(0xFF3B1E22)
            isLiquidArmed -> Color(0xFFFFEDE9)
            isDark -> colors.surfaceElevated
            else -> Color(0xFFECEBE8)
        },
        animationSpec = tween(420),
        label = "ytCardBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isLiquidArmed) Color(0xFFFF3B30).copy(alpha = 0.72f) else Color.Transparent,
        animationSpec = tween(420),
        label = "ytBorder"
    )
    val iconBadgeBg = if (isDark) Color(0x33FF0000) else Color(0xFFEBDCDC)

    val inf = rememberInfiniteTransition(label = "liquidCard")
    val wavePhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ytWave"
    )
    val pulseScale by inf.animateFloat(
        initialValue = 1f,
        targetValue = 1.028f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ytPulse"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(20.dp))

        HorizontalDivider(
            thickness = 1.dp,
            color = colors.divider
        )

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val s = if (isLiquidArmed) pulseScale else 1f
                    scaleX = s
                    scaleY = s
                }
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .border(if (isLiquidArmed) 2.dp else 0.dp, borderColor, RoundedCornerShape(20.dp))
                .bounceClick(pressedScale = 0.95f) {
                    if (!isLiquidArmed) {
                        isLiquidArmed = true
                        onLiquidArm()
                    } else {
                        onOpenYoutube()
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(MarqqoVideoConfig.CHANNEL_URL)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            try {
                                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(MarqqoVideoConfig.CHANNEL_FALLBACK_URL)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(fallback)
                            } catch (_: Exception) {}
                        }
                    }
                }
        ) {
            // Animated flowing liquid wave fill + bubbles inside the card when armed
            if (isLiquidArmed) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    val baseY = h * 0.56f
                    val amp = 10f

                    val p1 = Path().apply {
                        moveTo(0f, h)
                        val steps = 28
                        for (i in 0..steps) {
                            val x = (i.toFloat() / steps) * w
                            val y = baseY + sin((i.toFloat() / steps) * 2.5f * PI.toFloat() + wavePhase) * amp
                            lineTo(x, y)
                        }
                        lineTo(w, h)
                        close()
                    }
                    drawPath(
                        path = p1,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFFF3B30).copy(alpha = 0.14f),
                                Color(0xFFFF9500).copy(alpha = 0.18f),
                                Color(0xFFFF2D55).copy(alpha = 0.14f)
                            )
                        )
                    )

                    val p2 = Path().apply {
                        moveTo(0f, h)
                        val steps = 28
                        for (i in 0..steps) {
                            val x = (i.toFloat() / steps) * w
                            val y = baseY + 8f + sin((i.toFloat() / steps) * 3.0f * PI.toFloat() - wavePhase * 1.2f) * (amp * 0.7f)
                            lineTo(x, y)
                        }
                        lineTo(w, h)
                        close()
                    }
                    drawPath(
                        path = p2,
                        color = Color(0xFFFF3B30).copy(alpha = 0.10f)
                    )

                    // Rising specular micro-droplets
                    for (b in 0 until 5) {
                        val bx = w * (0.14f + b * 0.18f) + sin(wavePhase + b) * 8f
                        val by = h - ((wavePhase / (2f * PI.toFloat()) + b * 0.21f) % 1f) * h
                        drawCircle(
                            color = Color(0xFFFF5E57).copy(alpha = 0.26f),
                            radius = 4f + (b % 3) * 2f,
                            center = Offset(bx, by)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Soft pinkish rounded square + Red YouTube play icon
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(iconBadgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(26.dp, 18.dp)) {
                        drawRoundRect(
                            color = Color(0xFFFF0000),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                            size = size
                        )
                        val playPath = Path().apply {
                            moveTo(size.width * 0.41f, size.height * 0.28f)
                            lineTo(size.width * 0.41f, size.height * 0.72f)
                            lineTo(size.width * 0.67f, size.height * 0.50f)
                            close()
                        }
                        drawPath(path = playPath, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                // Center: Title + handle / armed hint
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isLiquidArmed) "Tap again → Open YouTube" else "Join our YouTube family",
                        color = if (isLiquidArmed) Color(0xFFD93025) else colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val countLabel = if (MarqqoVideoConfig.cachedVideoCount >= 10) " · ${MarqqoVideoConfig.cachedVideoCount} videos" else ""
                    Text(
                        text = if (isLiquidArmed) "@marqqo1 · Liquid Ready 💧" else "@marqqo1$countLabel",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (isLiquidArmed) FontWeight.SemiBold else FontWeight.Normal,
                        lineHeight = 18.sp
                    )
                }

                // Right: External link icon
                Canvas(modifier = Modifier.size(18.dp)) {
                    val strokeColor = if (isLiquidArmed) Color(0xFFD93025) else colors.textSecondary
                    val stroke = Stroke(
                        width = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                    val w = size.width
                    val h = size.height

                    val boxPath = Path().apply {
                        moveTo(w * 0.52f, h * 0.18f)
                        lineTo(w * 0.20f, h * 0.18f)
                        lineTo(w * 0.20f, h * 0.82f)
                        lineTo(w * 0.82f, h * 0.82f)
                        lineTo(w * 0.82f, h * 0.48f)
                    }
                    drawPath(boxPath, color = strokeColor, style = stroke)

                    drawLine(
                        color = strokeColor,
                        start = Offset(w * 0.48f, h * 0.52f),
                        end = Offset(w * 0.85f, h * 0.15f),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    val arrowHead = Path().apply {
                        moveTo(w * 0.62f, h * 0.15f)
                        lineTo(w * 0.85f, h * 0.15f)
                        lineTo(w * 0.85f, h * 0.38f)
                    }
                    drawPath(arrowHead, color = strokeColor, style = stroke)
                }
            }
        }
    }
}
