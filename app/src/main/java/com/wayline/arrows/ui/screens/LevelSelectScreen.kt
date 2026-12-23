package com.wayline.arrows.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.model.SaveState
import com.wayline.arrows.ui.theme.LocalWaylineColors

private data class TierTab(val label: String, val start: Int, val end: Int, val isCpp: Boolean = false)

private val TIER_TABS = listOf(
    TierTab("1–50 · Mastery", 1, 50),
    TierTab("51–200 · Swarm", 51, 200),
    TierTab("201–500 · Lab", 201, 500),
    TierTab("501–750 · C++", 501, 750, isCpp = true),
    TierTab("751–1K · Apex C++", 751, 1000, isCpp = true)
)

private fun isMilestone(n: Int): Boolean = if (n <= 200) n % 25 == 0 else n % 50 == 0

@Composable
fun LevelSelectScreen(
    save: SaveState,
    totalLevels: Int,
    onSelectLevel: (Int) -> Unit,
    onGenerateCustomCpp: (Int) -> Unit,
    onOpenCodex: () -> Unit,
    onBack: () -> Unit
) {
    val colors = LocalWaylineColors.current
    var selectedTab by remember {
        mutableIntStateOf(
            TIER_TABS.indexOfFirst { save.highestUnlockedLevel in it.start..it.end }.coerceAtLeast(0)
        )
    }
    val tab = TIER_TABS[selectedTab]
    val endClamped = tab.end.coerceAtMost(totalLevels)
    val count = (endClamped - tab.start + 1).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                Spacer(Modifier.width(4.dp))
                Column {
                    Text("1,000 Levels", color = colors.titleAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${ObstacleCatalog.unlockedAt(save.highestUnlockedLevel).size}/39 obstacles unlocked",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
            TextButton(onClick = onOpenCodex) {
                Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.titleAccent)
                Spacer(Modifier.width(4.dp))
                Text("Codex", color = colors.titleAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        HorizontalDivider(color = colors.divider)

        // Tier jump bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TIER_TABS.forEachIndexed { idx, t ->
                val active = idx == selectedTab
                Surface(
                    onClick = { selectedTab = idx },
                    color = if (active) (if (t.isCpp) colors.primaryAction else colors.titleAccent) else colors.surfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.border(
                        1.dp,
                        if (active) colors.primaryAction.copy(alpha = 0f) else colors.divider,
                        RoundedCornerShape(14.dp)
                    )
                ) {
                    Text(
                        text = t.label,
                        color = if (active) colors.primaryActionText else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Live C++ Hard Swarm Generator Banner on C++ tiers
        if (tab.isCpp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.primaryAction.copy(alpha = 0.12f))
                    .border(1.dp, colors.primaryAction.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { onGenerateCustomCpp(if (selectedTab == 4) 5 else 3) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live C++20 Swarm Generator", color = colors.primaryAction, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    Text("Tap to synthesize a fresh ultra-hard sculpted swarm", color = colors.textSecondary, fontSize = 11.sp)
                }
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = colors.primaryAction)
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(count, key = { tab.start + it }) { idx ->
                val levelNum = tab.start + idx
                val unlocked = levelNum <= save.highestUnlockedLevel
                val stars = save.completedStars[levelNum] ?: 0
                val milestone = isMilestone(levelNum)
                val hasNewObs = levelNum <= 50 && ObstacleCatalog.newlyUnlockedOn(levelNum).isNotEmpty()

                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (unlocked) colors.surfaceElevated else colors.divider.copy(alpha = 0.42f))
                        .border(
                            width = if (milestone) 2.dp else 1.dp,
                            color = if (milestone) colors.titleAccent else if (hasNewObs && unlocked) colors.primaryAction.copy(alpha = 0.55f) else colors.divider,
                            shape = RoundedCornerShape(15.dp)
                        )
                        .clickable(enabled = unlocked) { onSelectLevel(levelNum) },
                    contentAlignment = Alignment.Center
                ) {
                    if (unlocked) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$levelNum",
                                color = if (milestone) colors.titleAccent else colors.textPrimary,
                                fontSize = if (levelNum >= 1000) 15.sp else 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (hasNewObs) {
                                Text("NEW", color = colors.primaryAction, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
                            } else {
                                Spacer(Modifier.height(3.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                for (s in 1..3) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = if (s <= stars) colors.starGold else colors.divider,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "Locked",
                                tint = colors.textSecondary.copy(alpha = 0.50f),
                                modifier = Modifier.size(17.dp)
                            )
                            Text("$levelNum", color = colors.textSecondary.copy(alpha = 0.45f), fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}
