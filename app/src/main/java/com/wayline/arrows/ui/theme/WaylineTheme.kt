package com.wayline.arrows.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.wayline.arrows.model.AppTheme

data class WaylineColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val titleAccent: Color,
    val primaryAction: Color,
    val primaryActionText: Color,
    val arrowPrimary: Color,
    val arrowSecondary: Color,
    val arrowMilestone: Color,
    val arrowHint: Color,
    val arrowError: Color,
    val glassFill: Color,
    val glassStroke: Color,
    val portalCore: Color,
    val portalRing: Color,
    val gridLine: Color,
    val heartActive: Color,
    val heartEmpty: Color,
    val starGold: Color,
    val dailyCardStart: Color,
    val dailyCardEnd: Color
)

val ParchmentColors = WaylineColors(
    background = Color(0xFFFAF3E8),
    surface = Color(0xFFFBF6EC),
    surfaceElevated = Color(0xFFFFFFFF),
    divider = Color(0xFFE7DAC6),
    textPrimary = Color(0xFF4E3D31),
    textSecondary = Color(0xFF8C7766),
    titleAccent = Color(0xFFC98A3A),
    primaryAction = Color(0xFFB84C3F),
    primaryActionText = Color(0xFFFFFBF5),
    arrowPrimary = Color(0xFF5C4738),
    arrowSecondary = Color(0xFFD66A5D),
    arrowMilestone = Color(0xFFC4842D),
    arrowHint = Color(0xFF2D9CDB),
    arrowError = Color(0xFFD63B3B),
    glassFill = Color(0x5280D4F6),
    glassStroke = Color(0xFF2D9CDB),
    portalCore = Color(0xFF4A3569),
    portalRing = Color(0xFF8E63C9),
    gridLine = Color(0x1D5C4738),
    heartActive = Color(0xFFD94B4B),
    heartEmpty = Color(0xFFE5D7C5),
    starGold = Color(0xFFE5A93B),
    dailyCardStart = Color(0xFFC84E43),
    dailyCardEnd = Color(0xFFE8915E)
)

val ObsidianColors = WaylineColors(
    background = Color(0xFF15181E),
    surface = Color(0xFF1D212A),
    surfaceElevated = Color(0xFF262B36),
    divider = Color(0xFF2F3542),
    textPrimary = Color(0xFFECEFF4),
    textSecondary = Color(0xFF9AA3B5),
    titleAccent = Color(0xFFF0B954),
    primaryAction = Color(0xFFE06D5D),
    primaryActionText = Color(0xFFFFFFFF),
    arrowPrimary = Color(0xFFDCE2EC),
    arrowSecondary = Color(0xFFEA8476),
    arrowMilestone = Color(0xFFF0B954),
    arrowHint = Color(0xFF4FC3F7),
    arrowError = Color(0xFFFF5252),
    glassFill = Color(0x4562D5FF),
    glassStroke = Color(0xFF62D5FF),
    portalCore = Color(0xFF281A45),
    portalRing = Color(0xFFB388FF),
    gridLine = Color(0x1BDCE2EC),
    heartActive = Color(0xFFFF5E5E),
    heartEmpty = Color(0xFF343B4A),
    starGold = Color(0xFFF5C156),
    dailyCardStart = Color(0xFF9F3D35),
    dailyCardEnd = Color(0xFFD67A4B)
)

val SageColors = WaylineColors(
    background = Color(0xFFEDF2EC),
    surface = Color(0xFFF4F7F3),
    surfaceElevated = Color(0xFFFFFFFF),
    divider = Color(0xFFD2DED1),
    textPrimary = Color(0xFF253B31),
    textSecondary = Color(0xFF647D71),
    titleAccent = Color(0xFFB88435),
    primaryAction = Color(0xFF33614E),
    primaryActionText = Color(0xFFF7FBF8),
    arrowPrimary = Color(0xFF2D483C),
    arrowSecondary = Color(0xFFC76B4B),
    arrowMilestone = Color(0xFFB88435),
    arrowHint = Color(0xFF2A8EC4),
    arrowError = Color(0xFFC93D3D),
    glassFill = Color(0x5274C8E8),
    glassStroke = Color(0xFF2A8EC4),
    portalCore = Color(0xFF304457),
    portalRing = Color(0xFF6A8CA8),
    gridLine = Color(0x1D2D483C),
    heartActive = Color(0xFFD4524C),
    heartEmpty = Color(0xFFCFDCD0),
    starGold = Color(0xFFD99E38),
    dailyCardStart = Color(0xFF356350),
    dailyCardEnd = Color(0xFF63947C)
)

val LocalWaylineColors = staticCompositionLocalOf { ParchmentColors }

fun colorsForTheme(theme: AppTheme): WaylineColors = when (theme) {
    AppTheme.PARCHMENT -> ParchmentColors
    AppTheme.OBSIDIAN -> ObsidianColors
    AppTheme.SAGE -> SageColors
}

@Composable
fun WaylineTheme(theme: AppTheme, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWaylineColors provides colorsForTheme(theme)) {
        content()
    }
}
