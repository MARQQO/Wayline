package com.wayline.arrows.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.model.ObstacleEntity
import com.wayline.arrows.ui.components.ArrowBoardCanvas
import com.wayline.arrows.ui.components.CelebrationOverlay
import com.wayline.arrows.ui.components.HeartIndicator
import com.wayline.arrows.ui.components.ObstacleIconBadge
import com.wayline.arrows.ui.components.bounceClick
import com.wayline.arrows.ui.theme.LocalWaylineColors
import com.wayline.arrows.ui.viewmodel.GameUiState
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun GameplayScreen(
    ui: GameUiState,
    onBack: () -> Unit,
    onArrowTap: (Int) -> Unit,
    onObstacleTap: (ObstacleEntity) -> Unit,
    onHoldPreview: () -> Unit = {},
    onClearInspected: () -> Unit,
    onDismissUnlock: () -> Unit,
    onOpenCodex: () -> Unit,
    onUndo: () -> Unit,
    onPruneAnims: (Long) -> Unit,
    onToggleGrid: () -> Unit,
    onHint: () -> Unit,
    onClearToast: () -> Unit,
    onTogglePause: () -> Unit,
    onRestart: () -> Unit,
    onNextLevel: () -> Unit,
    onStarPop: (Int) -> Unit = {},
    hasNextLevel: Boolean,
    isLoadingHintVideo: Boolean = false,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalWaylineColors.current
    val level = ui.currentLevel ?: return

    // Clean balanced default zoom 94%, pinch-zoom 80%..300% for dense 30x30 C++ swarms
    var zoomScale by remember(level.id, ui.isDailyMode, ui.isCustomCppMode) { mutableFloatStateOf(0.94f) }
    var panOffset by remember(level.id, ui.isDailyMode, ui.isCustomCppMode) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(ui.toastMessage) {
        if (ui.toastMessage != null) {
            delay(2200L)
            onClearToast()
        }
    }

    LaunchedEffect(ui.inspectedObstacle) {
        if (ui.inspectedObstacle != null) {
            delay(3600L)
            onClearInspected()
        }
    }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Home", tint = colors.textPrimary)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when {
                                ui.isDailyMode -> "Daily Swarm"
                                ui.isCustomCppMode -> "Live C++ Swarm"
                                else -> "Level ${level.id}"
                            },
                            color = colors.titleAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        if (level.nativeHard || level.id >= 501) {
                            Surface(
                                color = colors.primaryAction.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "C++20",
                                    color = colors.primaryAction,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (level.title.isNotEmpty()) {
                        Text(
                            text = "${if (level.milestone) "★ " else ""}${level.title} · ${ui.activeArrows.size}/${level.arrows.size}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Row {
                    IconButton(onClick = onCycleTheme, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = "Theme", tint = colors.textPrimary)
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = colors.textPrimary)
                    }
                }
            }
            HorizontalDivider(color = colors.divider)

            // Smooth animated level completion progress bar
            val totalCount = level.arrows.size.coerceAtLeast(1)
            val clearedFrac by animateFloatAsState(
                targetValue = ((totalCount - ui.activeArrows.size).toFloat() / totalCount).coerceIn(0f, 1f),
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
                label = "levelProgress"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(colors.divider.copy(alpha = 0.45f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(clearedFrac)
                        .background(colors.titleAccent)
                )
            }

            // Status strip: Hearts, state indicators (key/switch), Combo, Zoom reset, Restart, Pause
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeartIndicator(
                        heartsRemaining = ui.heartsRemaining,
                        lastBrokenIndex = ui.lastBrokenHeartIndex,
                        breakNonce = ui.heartBreakNonce
                    )
                    if (ui.keysCollected > 0) {
                        Surface(color = Color(0xFFFFCA28).copy(alpha = 0.25f), shape = RoundedCornerShape(8.dp)) {
                            Text("🔑 ${ui.keysCollected}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    if (ui.phaseFlipped) {
                        Surface(color = Color(0xFFFFB300).copy(alpha = 0.25f), shape = RoundedCornerShape(8.dp)) {
                            Text("SW ON", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    AnimatedVisibility(
                        visible = ui.comboCount >= 2,
                        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioHighBouncy)) + fadeIn(),
                        exit = fadeOut()
                    ) {
                        val comboPop = remember { Animatable(1f) }
                        LaunchedEffect(ui.comboCount) {
                            comboPop.snapTo(1.32f)
                            comboPop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                        }
                        Surface(
                            color = colors.titleAccent.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.graphicsLayer {
                                scaleX = comboPop.value
                                scaleY = comboPop.value
                            }
                        ) {
                            Text(
                                "×${ui.comboCount}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.titleAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (abs(zoomScale - 0.94f) > 0.04f || panOffset != Offset.Zero) {
                        TextButton(
                            onClick = { zoomScale = 0.94f; panOffset = Offset.Zero },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("${(zoomScale * 100).toInt()}% ↺", color = colors.titleAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = onRestart, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Restart", tint = colors.textSecondary)
                    }
                    IconButton(onClick = onTogglePause, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Pause, contentDescription = "Pause", tint = colors.textSecondary)
                    }
                }
            }

            // New Obstacle Unlock Banner (Levels 1..50)
            AnimatedVisibility(
                visible = ui.newlyUnlocked.isNotEmpty(),
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut()
            ) {
                val info = ui.newlyUnlocked.firstOrNull()
                if (info != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(info.accentHex).copy(alpha = 0.14f))
                            .border(1.dp, Color(info.accentHex).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .bounceClick(pressedScale = 0.96f, onClick = onDismissUnlock)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ObstacleIconBadge(code = info.code, modifier = Modifier.size(34.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NEW OBSTACLE (${ObstacleCatalog.unlockedAt(level.id).size}/${ObstacleCatalog.all.size}): ${info.name}",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                            Text(info.description, color = colors.textSecondary, fontSize = 11.sp)
                        }
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Main Interactive Swarm Canvas
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                ArrowBoardCanvas(
                    level = level,
                    activeArrows = ui.activeArrows,
                    activeObstacles = ui.activeObstacles,
                    moveCount = ui.moveCount,
                    phaseFlipped = ui.phaseFlipped,
                    keysCollected = ui.keysCollected,
                    levelStartMs = ui.levelStartMs,
                    lastExitCenterX = ui.lastExitCenterX,
                    lastExitCenterY = ui.lastExitCenterY,
                    lastExitMs = ui.lastExitMs,
                    exitingArrows = ui.exitingArrows,
                    bursts = ui.bursts,
                    blockedAnim = ui.blockedAnim,
                    mistakedArrowIds = ui.mistakedArrowIds,
                    hintArrowId = ui.hintArrowId,
                    showGrid = ui.save.showGrid,
                    gridOpacity = ui.save.gridOpacity,
                    isPaused = ui.isPaused || ui.isOutOfHearts || ui.isLevelComplete || ui.showCodex,
                    zoomScale = zoomScale,
                    panOffset = panOffset,
                    onTransformChange = { s, p -> zoomScale = s; panOffset = p },
                    onArrowTap = onArrowTap,
                    onObstacleTap = onObstacleTap,
                    onHoldPreview = onHoldPreview,
                    onPruneAnims = onPruneAnims
                )

                // Obstacle Tap Inspector Mini-Card with smooth slide/scale pop
                androidx.compose.animation.AnimatedVisibility(
                    visible = ui.inspectedObstacle != null,
                    enter = slideInVertically { -it / 2 } + fadeIn(tween(180)) + scaleIn(initialScale = 0.92f),
                    exit = fadeOut(tween(160)),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    val ob = ui.inspectedObstacle
                    if (ob != null) {
                        val info = ObstacleCatalog.get(ob.type)
                        Surface(
                            color = colors.surfaceElevated,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                                .shadow(8.dp, RoundedCornerShape(14.dp))
                                .bounceClick(pressedScale = 0.95f, onClick = onClearInspected)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ObstacleIconBadge(code = info.code, modifier = Modifier.size(30.dp))
                                Column {
                                    Text("${info.name} (Lv ${info.unlockLevel})", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(info.description, color = colors.textSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = ui.toastMessage != null,
                    enter = slideInVertically { it } + fadeIn(tween(180)),
                    exit = slideOutVertically { it } + fadeOut(tween(160)),
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    if (ui.toastMessage != null) {
                        Surface(
                            color = colors.textPrimary.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            Text(
                                text = ui.toastMessage,
                                color = colors.surfaceElevated,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Floating Action Controls: Grid · Undo · Hint (unlimited after video ad)
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 22.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingControlCircle(
                    icon = Icons.Rounded.GridOn,
                    active = ui.save.showGrid,
                    enabled = true,
                    badge = null,
                    contentDesc = "Toggle Grid",
                    onClick = onToggleGrid
                )
                FloatingControlCircle(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    active = ui.isSoftLocked && ui.canUndo,
                    enabled = ui.canUndo,
                    badge = null,
                    contentDesc = "Undo",
                    onClick = onUndo
                )
                FloatingControlCircle(
                    icon = Icons.Rounded.Lightbulb,
                    active = ui.hintArrowId != null,
                    enabled = !isLoadingHintVideo,
                    badge = null,
                    isLoading = isLoadingHintVideo,
                    contentDesc = "Watch video for Hint",
                    onClick = onHint
                )
            }
        }

        if (ui.isPaused) {
            ModalOverlay(title = "Paused") {
                Button(
                    onClick = onTogglePause,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAction)
                ) { Text("Resume", color = colors.primaryActionText, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Restart", color = colors.textPrimary) }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                    Text("Home", color = colors.textSecondary)
                }
            }
        }

        if (ui.isOutOfHearts) {
            ModalOverlay(title = "Out of Hearts") {
                Text("All three hearts broke. Try this swarm layout again with a fresh set.", color = colors.textSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onRestart,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAction)
                ) { Text("Restart Level", color = colors.primaryActionText, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                    Text("Back to Menu", color = colors.textSecondary)
                }
            }
        }

        if (ui.isLevelComplete) {
            CelebrationOverlay(
                title = when {
                    ui.isDailyMode -> "Daily Complete!"
                    ui.isCustomCppMode -> "C++ Swarm Cleared!"
                    else -> "Level ${level.id} Cleared"
                },
                subtitle = level.title.ifBlank { null },
                earnedStars = ui.earnedStars,
                levelId = level.id,
                movesMade = ui.moveCount,
                mistakesMade = ui.mistakesMade,
                peakCombo = ui.peakCombo,
                isMegaCelebration = ui.isDailyMode || level.style == "knit_art" || level.milestone,
                isDailyMode = ui.isDailyMode,
                isCustomCppMode = ui.isCustomCppMode,
                hasNextLevel = hasNextLevel,
                onStarPop = onStarPop,
                onNextLevel = onNextLevel,
                onReplay = onRestart
            )
        }
    }
}

@Composable
private fun FloatingControlCircle(
    icon: ImageVector,
    active: Boolean,
    enabled: Boolean,
    badge: String?,
    isLoading: Boolean = false,
    contentDesc: String,
    onClick: () -> Unit
) {
    val colors = LocalWaylineColors.current
    Box(
        contentAlignment = Alignment.TopEnd,
        modifier = Modifier.bounceClick(pressedScale = 0.87f, enabled = enabled, onClick = onClick)
    ) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceElevated,
            modifier = Modifier
                .size(56.dp)
                .alpha(if (enabled || isLoading) 1f else 0.45f)
                .shadow(8.dp, CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = colors.titleAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDesc,
                        tint = if (active) colors.titleAccent else colors.textPrimary,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
        }
        if (badge != null) {
            Surface(
                color = if (badge == "0") colors.textSecondary else colors.primaryAction,
                shape = CircleShape,
                modifier = Modifier.offset(x = 4.dp, y = (-4).dp).size(22.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = badge, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun ModalOverlay(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalWaylineColors.current
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(180))
    }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f * alpha.value)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                }
                .shadow(16.dp, RoundedCornerShape(24.dp))
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = title, color = colors.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                content()
            }
        }
    }
}
