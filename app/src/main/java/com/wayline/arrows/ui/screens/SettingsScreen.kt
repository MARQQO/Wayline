package com.wayline.arrows.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.model.AppTheme
import com.wayline.arrows.model.SaveState
import com.wayline.arrows.ui.components.YoutubeFamilyCard
import com.wayline.arrows.ui.theme.LocalWaylineColors
import com.wayline.arrows.ui.theme.colorsForTheme

@Composable
fun SettingsScreen(
    save: SaveState,
    onSelectTheme: (AppTheme) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onToggleSound: (Boolean) -> Unit,
    onGridOpacityChange: (Float) -> Unit = {},
    onBack: () -> Unit
) {
    val colors = LocalWaylineColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
            }
            Spacer(Modifier.width(8.dp))
            Text("Settings", color = colors.titleAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider(color = colors.divider)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Theme", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

            AppTheme.entries.forEach { theme ->
                val preview = colorsForTheme(theme)
                val selected = save.theme == theme
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceElevated)
                        .border(if (selected) 2.dp else 1.dp, if (selected) colors.primaryAction else colors.divider, RoundedCornerShape(16.dp))
                        .clickable { onSelectTheme(theme) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(theme.label, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(theme.subtitle, color = colors.textSecondary, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(preview.background).border(1.dp, preview.divider, CircleShape))
                        Box(Modifier.size(22.dp).clip(CircleShape).background(preview.arrowPrimary))
                        Box(Modifier.size(22.dp).clip(CircleShape).background(preview.primaryAction))
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text("Board Grid", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Grid Opacity", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Min matches classic soft paper grid", color = colors.textSecondary, fontSize = 12.sp)
                    }
                    val pct = (save.gridOpacity.coerceIn(0f, 1f) * 100).toInt()
                    Text(
                        text = if (pct == 0) "Min" else "$pct%",
                        color = colors.titleAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(6.dp))
                Slider(
                    value = save.gridOpacity.coerceIn(0f, 1f),
                    onValueChange = onGridOpacityChange,
                    valueRange = 0f..1f
                )
            }

            Spacer(Modifier.height(4.dp))
            Text("Tactile & Audio", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Vibration", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Haptic feedback on exits & mistakes", color = colors.textSecondary, fontSize = 13.sp)
                }
                Switch(checked = save.vibrationEnabled, onCheckedChange = onToggleVibration)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Sound Effects", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Exits, glass chimes, portals & mistake thuds", color = colors.textSecondary, fontSize = 13.sp)
                }
                Switch(checked = save.soundEnabled, onCheckedChange = onToggleSound)
            }

            YoutubeFamilyCard()
        }
    }
}
