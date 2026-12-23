package com.wayline.arrows.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.model.SaveState
import com.wayline.arrows.ui.theme.LocalWaylineColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun isMilestone(n: Int): Boolean = if (n <= 200) n % 25 == 0 else n % 50 == 0

@Composable
fun MainMenuScreen(
    save: SaveState,
    totalLevels: Int,
    dailyDateKey: String,
    nativeEngineLabel: String,
    onContinue: () -> Unit,
    onOpenLevels: () -> Unit,
    onStartDaily: () -> Unit,
    onStartCustomCpp: () -> Unit,
    onOpenCodex: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalWaylineColors.current
    val totalStars = save.completedStars.values.sum()
    val dailyDone = dailyDateKey in save.completedDailyDates
    val formattedDate = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d"))
    val currentLevel = save.activeSession?.takeIf { !it.isDaily }?.levelId ?: save.highestUnlockedLevel
    val hasResume = save.activeSession != null && !save.activeSession.isDaily
    val unlockedObs = ObstacleCatalog.unlockedAt(save.highestUnlockedLevel).size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Star, contentDescription = "Stars", tint = colors.starGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(text = "$totalStars", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceElevated)
                        .clickable(onClick = onOpenCodex)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = "Obstacles", tint = colors.titleAccent, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(text = "$unlockedObs/39", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(colors.surfaceElevated)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = colors.textPrimary)
            }
        }

        Spacer(Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.linearGradient(listOf(colors.dailyCardStart, colors.dailyCardEnd)))
                .clickable(onClick = onStartDaily)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daily Swarm Challenge", color = Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(formattedDate, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 23.sp)
                    Spacer(Modifier.height(10.dp))
                    Surface(color = Color.White.copy(alpha = 0.94f), shape = RoundedCornerShape(12.dp)) {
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
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(58.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        Text("WAYLINE", color = colors.textPrimary, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 5.sp)
        Spacer(Modifier.height(5.dp))
        Text("1,000 Swarm Levels · 39 Obstacles", color = colors.textSecondary, fontSize = 13.sp, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(6.dp))
        Surface(color = colors.primaryAction.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp)) {
            Text(
                text = nativeEngineLabel,
                color = colors.primaryAction,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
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

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAction, contentColor = colors.primaryActionText)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasResume) "Continue Level $currentLevel" else "Play Level $currentLevel",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onOpenLevels,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
            ) {
                Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Levels (1K)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = onStartCustomCpp,
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primaryAction)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("C++ Swarm", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
