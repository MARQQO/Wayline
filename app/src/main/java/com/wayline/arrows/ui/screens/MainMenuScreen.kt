package com.wayline.arrows.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.SaveState
import com.wayline.arrows.ui.components.AmbientParticles
import com.wayline.arrows.ui.components.ShimmerSheenOverlay
import com.wayline.arrows.ui.components.bounceClick
import com.wayline.arrows.ui.theme.LocalWaylineColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun isMilestone(n: Int): Boolean = if (n <= 200) n % 25 == 0 else n % 50 == 0

@Composable
fun MainMenuScreen(
    save: SaveState,
    totalLevels: Int,
    dailyDateKey: String,
    nativeEngineLabel: String = "",
    onContinue: () -> Unit,
    onOpenLevels: () -> Unit,
    onLiquidPortalToYoutube: () -> Unit = {},
    onStartDaily: () -> Unit,
    onStartCustomCpp: () -> Unit = {},
    onOpenCodex: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalWaylineColors.current
    val dailyDone = dailyDateKey in save.completedDailyDates
    val formattedDate = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d"))
    val currentLevel = save.activeSession?.takeIf { !it.isDaily }?.levelId ?: save.highestUnlockedLevel
    val hasResume = save.activeSession != null && !save.activeSession.isDaily

    // Staggered entrance animations on menu open
    val cardEnter = remember { Animatable(0f) }
    val titleEnter = remember { Animatable(0f) }
    val stripEnter = remember { Animatable(0f) }
    val ctaEnter = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        cardEnter.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) {
        delay(80L)
        titleEnter.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        delay(160L)
        stripEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    }
    LaunchedEffect(Unit) {
        delay(230L)
        ctaEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
    }

    val inf = rememberInfiniteTransition(label = "menuAlive")
    val nodePulse by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "nodePulse"
    )
    val trophyBob by inf.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "trophyBob"
    )
    val titleFloat by inf.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "titleFloat"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Warm floating ambient light motes
        AmbientParticles(tintPrimary = colors.titleAccent, tintAccent = colors.primaryAction, count = 20)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: Settings gear with bouncy press
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(4.dp, CircleShape)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .bounceClick(pressedScale = 0.88f, onClick = onOpenSettings),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = colors.textPrimary)
                }
            }

            Spacer(Modifier.height(18.dp))

            // Daily Swarm Challenge Card with diagonal shimmer sweep & bobbing trophy
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = cardEnter.value
                        translationY = (1f - cardEnter.value) * -28f
                        scaleX = 0.94f + 0.06f * cardEnter.value
                        scaleY = 0.94f + 0.06f * cardEnter.value
                    }
                    .shadow(10.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(colors.dailyCardStart, colors.dailyCardEnd)))
                    .bounceClick(pressedScale = 0.96f, onClick = onStartDaily)
            ) {
                ShimmerSheenOverlay(
                    color = Color.White,
                    periodMs = 4200,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Daily Swarm Challenge", color = Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(formattedDate, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 23.sp)
                        Spacer(Modifier.height(10.dp))
                        Surface(color = Color.White.copy(alpha = 0.95f), shape = RoundedCornerShape(12.dp)) {
                            Text(
                                text = if (dailyDone) "Completed ✓" else "Start",
                                color = colors.dailyCardStart,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier
                            .size(58.dp)
                            .graphicsLayer { translationY = trophyBob }
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Gently floating WAYLINE hero wordmark
            Text(
                text = "WAYLINE",
                color = colors.textPrimary,
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 6.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = titleEnter.value
                    translationY = titleFloat + (1f - titleEnter.value) * 20f
                    scaleX = 0.92f + 0.08f * titleEnter.value
                    scaleY = 0.92f + 0.08f * titleEnter.value
                }
            )

            Spacer(Modifier.weight(1f))

            // Exact same 5-node level progress UI (3 4 5 6 7) —
            // Past/future level access REMOVED! Tapping launches liquid splash animation + sound
            // straight to the @marqqo1 YouTube card inside Settings (1 more tap -> YouTube!).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = stripEnter.value
                        translationY = (1f - stripEnter.value) * 24f
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .bounceClick(pressedScale = 0.93f, onClick = onLiquidPortalToYoutube)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val startNode = (currentLevel - 1).coerceIn(1, (totalLevels - 4).coerceAtLeast(1))
                for (n in startNode..(startNode + 4).coerceAtMost(totalLevels)) {
                    val isCurrent = n == currentLevel
                    val isUnlocked = n <= save.highestUnlockedLevel
                    val milestone = isMilestone(n)
                    val nodeColor = when {
                        isCurrent -> colors.primaryAction
                        milestone -> colors.titleAccent
                        isUnlocked -> colors.textSecondary.copy(alpha = 0.25f)
                        else -> colors.divider
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 5.dp)
                            .size(if (isCurrent) 54.dp else 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isCurrent) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = colors.primaryAction.copy(alpha = (1f - nodePulse) * 0.42f),
                                    radius = size.minDimension * (0.44f + 0.14f * nodePulse),
                                    style = Stroke(width = 3.5f * (1f - nodePulse).coerceAtLeast(0.2f))
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(if (isCurrent) 48.dp else 36.dp)
                                .clip(CircleShape)
                                .background(nodeColor)
                                .border(if (milestone) 2.dp else 0.dp, if (milestone) colors.starGold else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$n",
                                color = if (isCurrent || milestone) Color.White else colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isCurrent) 14.sp else 11.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Primary Play / Continue button with shimmer sheen & bouncy spring press
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .graphicsLayer {
                        alpha = ctaEnter.value
                        translationY = (1f - ctaEnter.value) * 32f
                    }
                    .shadow(10.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.primaryAction)
                    .bounceClick(pressedScale = 0.95f, onClick = onContinue),
                contentAlignment = Alignment.Center
            ) {
                ShimmerSheenOverlay(
                    color = Color.White,
                    periodMs = 3000,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.primaryActionText)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hasResume) "Continue Level $currentLevel" else "Play Level $currentLevel",
                        color = colors.primaryActionText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
