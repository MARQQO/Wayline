package com.wayline.arrows.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.audio.SoundController
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlinx.coroutines.delay
import kotlin.math.*

@Composable
fun SplashIntroScreen(
    isRepeatLaunch: Boolean,
    soundEnabled: Boolean = true,
    onFinished: () -> Unit
) {
    val colors = LocalWaylineColors.current
    val timeline = remember { Animatable(0f) }
    val sound = remember { SoundController() }

    LaunchedEffect(Unit) {
        sound.playSplashIntro(soundEnabled)
        // Premium ~3.0s cinematic launch sequence
        timeline.animateTo(1f, tween(durationMillis = 2700, easing = FastOutSlowInEasing))
        delay(320L)
        onFinished()
    }

    val t = timeline.value
    val ringT = ((t - 0.05f) / 0.55f).coerceIn(0f, 1f)
    val gridT = ((t - 0.10f) / 0.40f).coerceIn(0f, 1f)
    val pathT = ((t - 0.18f) / 0.48f).coerceIn(0f, 1f)
    val headT = ((t - 0.58f) / 0.22f).coerceIn(0f, 1f)
    val titleT = ((t - 0.48f) / 0.34f).coerceIn(0f, 1f)
    val subT = ((t - 0.66f) / 0.28f).coerceIn(0f, 1f)
    val fadeOut = if (t > 0.88f) (1f - (t - 0.88f) / 0.12f).coerceIn(0f, 1f) else 1f
    val shimmerX = ((t - 0.55f) / 0.38f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(colors.surfaceElevated, colors.background),
                    radius = 950f
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Subtle ambient expanding geometric aura rings behind emblem
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f - 48.dp.toPx()
            val maxR = min(size.width, size.height) * 0.46f
            for (i in 0..2) {
                val local = ((ringT - i * 0.16f) / 0.68f).coerceIn(0f, 1f)
                if (local > 0f && local < 1f) {
                    val alpha = (1f - local) * 0.16f * fadeOut
                    drawCircle(
                        color = colors.titleAccent.copy(alpha = alpha),
                        radius = 40f + local * maxR,
                        center = Offset(cx, cy),
                        style = Stroke(width = (3.5f * (1f - local)).coerceAtLeast(1f))
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer { alpha = fadeOut }
        ) {
            Canvas(modifier = Modifier.size(144.dp)) {
                val w = size.width
                val h = size.height
                val step = w / 4f

                // Precision architectural grid draw-in
                val gAlpha = (gridT * 0.24f).coerceIn(0f, 0.24f)
                for (i in 0..4) {
                    val pos = i * step
                    val len = h * gridT
                    drawLine(
                        color = colors.arrowPrimary.copy(alpha = gAlpha),
                        start = Offset(pos, (h - len) / 2f),
                        end = Offset(pos, (h + len) / 2f),
                        strokeWidth = 1.6f
                    )
                    drawLine(
                        color = colors.arrowPrimary.copy(alpha = gAlpha),
                        start = Offset((w - len) / 2f, pos),
                        end = Offset((w + len) / 2f, pos),
                        strokeWidth = 1.6f
                    )
                }

                // Soft glowing halo tile behind main mark
                if (pathT > 0.05f) {
                    drawRoundRect(
                        color = colors.titleAccent.copy(alpha = 0.09f * pathT),
                        topLeft = Offset(step * 0.35f, step * 0.35f),
                        size = androidx.compose.ui.geometry.Size(step * 3.3f, step * 3.3f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(26f, 26f)
                    )
                }

                // Iconic stepped Wayline arrow drawing progressively from tail -> head
                val pts = listOf(
                    Offset(step * 0.85f, step * 3.20f),
                    Offset(step * 0.85f, step * 1.75f),
                    Offset(step * 2.15f, step * 1.75f),
                    Offset(step * 2.15f, step * 0.85f),
                    Offset(step * 3.20f, step * 0.85f)
                )
                val segLens = FloatArray(pts.size - 1) { i ->
                    hypot(pts[i + 1].x - pts[i].x, pts[i + 1].y - pts[i].y)
                }
                val totalLen = segLens.sum().coerceAtLeast(1f)
                val targetLen = totalLen * pathT
                val p = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    var acc = 0f
                    for (i in segLens.indices) {
                        val l = segLens[i]
                        if (acc + l <= targetLen) {
                            lineTo(pts[i + 1].x, pts[i + 1].y)
                            acc += l
                        } else {
                            val f = ((targetLen - acc) / l).coerceIn(0f, 1f)
                            lineTo(
                                pts[i].x + (pts[i + 1].x - pts[i].x) * f,
                                pts[i].y + (pts[i + 1].y - pts[i].y) * f
                            )
                            break
                        }
                    }
                }

                // Outer warm glow stroke
                drawPath(
                    path = p,
                    color = colors.titleAccent.copy(alpha = 0.25f * pathT),
                    style = Stroke(width = 20f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Crisp primary golden-umber ribbon
                drawPath(
                    path = p,
                    color = colors.titleAccent.copy(alpha = 0.96f * pathT.coerceAtLeast(0.15f)),
                    style = Stroke(width = 9.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Shimmer spark riding along the drawn tip
                if (pathT in 0.05f..0.98f) {
                    var acc = 0f
                    var tipPos = pts.first()
                    for (i in segLens.indices) {
                        if (acc + segLens[i] >= targetLen) {
                            val f = ((targetLen - acc) / segLens[i]).coerceIn(0f, 1f)
                            tipPos = Offset(
                                pts[i].x + (pts[i + 1].x - pts[i].x) * f,
                                pts[i].y + (pts[i + 1].y - pts[i].y) * f
                            )
                            break
                        }
                        acc += segLens[i]
                    }
                    drawCircle(color = Color.White.copy(alpha = 0.92f), radius = 7f, center = tipPos)
                    drawCircle(color = colors.titleAccent.copy(alpha = 0.45f), radius = 16f, center = tipPos)
                }

                // Sleek crisp chevron arrowhead blossoming at the end
                if (headT > 0.01f) {
                    val tip = pts.last()
                    val arm = 20f * headT
                    val chev = Path().apply {
                        moveTo(tip.x - arm, tip.y - arm * 0.72f)
                        lineTo(tip.x, tip.y)
                        lineTo(tip.x - arm, tip.y + arm * 0.72f)
                    }
                    drawPath(
                        path = chev,
                        color = colors.titleAccent.copy(alpha = headT),
                        style = Stroke(width = 9.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            Spacer(Modifier.height(26.dp))

            // Letter-spaced WAYLINE reveal with subtle golden slide-up
            Text(
                text = "WAYLINE",
                color = colors.textPrimary.copy(alpha = titleT),
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (4f + 6f * titleT).sp,
                modifier = Modifier.graphicsLayer {
                    translationY = (1f - titleT) * 26f
                }
            )

            Spacer(Modifier.height(10.dp))

            // Accent underline shimmer bar
            Box(
                modifier = Modifier
                    .width((96f * titleT).dp)
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                colors.titleAccent.copy(alpha = 0.15f),
                                colors.titleAccent.copy(alpha = 0.85f * (0.4f + 0.6f * sin(shimmerX * PI.toFloat()))),
                                colors.titleAccent.copy(alpha = 0.15f)
                            )
                        )
                    )
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = "WAYLINE PUZZLE OFFICIAL",
                color = colors.textSecondary.copy(alpha = subT * 0.82f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.8.sp,
                modifier = Modifier.graphicsLayer {
                    translationY = (1f - subT) * 14f
                }
            )
        }
    }
}
