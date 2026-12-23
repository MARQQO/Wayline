package com.wayline.arrows.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.model.ObstacleEntity
import com.wayline.arrows.model.ObstacleFamily
import com.wayline.arrows.model.ObstacleInfo
import com.wayline.arrows.ui.components.ObstacleRenderer.drawObstacleTile
import com.wayline.arrows.ui.theme.LocalWaylineColors

@Composable
fun ObstacleCodexDialog(
    highestUnlockedLevel: Int,
    onDismiss: () -> Unit
) {
    val colors = LocalWaylineColors.current
    val unlockedCount = ObstacleCatalog.unlockedAt(highestUnlockedLevel).size
    val totalCount = ObstacleCatalog.all.size

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 16.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = colors.surfaceElevated,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surface)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Obstacle Codex", color = colors.titleAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "$unlockedCount / $totalCount unlocked · All unlock by Level 50",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textPrimary)
                    }
                }
                HorizontalDivider(color = colors.divider)

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    ObstacleFamily.entries.forEach { family ->
                        val members = ObstacleCatalog.all.filter { it.family == family }
                        item(key = "hdr_${family.name}") {
                            Text(
                                text = "${family.label} (${members.size})",
                                color = colors.titleAccent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                            )
                        }
                        items(members, key = { it.code }) { info ->
                            val isUnlocked = info.unlockLevel <= highestUnlockedLevel
                            CodexItemRow(info = info, isUnlocked = isUnlocked)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ObstacleIconBadge(
    code: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaylineColors.current
    val initialState = when (code) {
        "CR" -> 2
        "DL" -> 4
        else -> 0
    }
    Canvas(modifier = modifier) {
        val cell = size.minDimension
        val ox = (size.width - cell) / 2f
        val oy = (size.height - cell) / 2f
        drawObstacleTile(
            ob = ObstacleEntity(0, 0, code, pair = 1, state = initialState),
            ox = ox,
            oy = oy,
            cell = cell,
            colors = colors,
            nowMs = 450L,
            moveCount = 1,
            phaseFlipped = false,
            keysCollected = 0
        )
    }
}

@Composable
private fun CodexItemRow(
    info: ObstacleInfo,
    isUnlocked: Boolean
) {
    val colors = LocalWaylineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isUnlocked) colors.background else colors.divider.copy(alpha = 0.28f))
            .border(1.dp, if (isUnlocked) Color(info.accentHex).copy(alpha = 0.35f) else colors.divider, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (isUnlocked) {
                ObstacleIconBadge(code = info.code, modifier = Modifier.size(38.dp))
            } else {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.textSecondary.copy(alpha = 0.5f), modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = info.name,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Surface(
                    color = Color(info.accentHex).copy(alpha = if (isUnlocked) 0.18f else 0.10f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Lv ${info.unlockLevel}",
                        color = if (isUnlocked) Color(info.accentHex) else colors.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = info.description,
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}
