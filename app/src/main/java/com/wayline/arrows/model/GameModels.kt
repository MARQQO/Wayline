package com.wayline.arrows.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Direction(val dx: Int, val dy: Int) {
    @SerialName("R") RIGHT(1, 0),
    @SerialName("L") LEFT(-1, 0),
    @SerialName("D") DOWN(0, 1),
    @SerialName("U") UP(0, -1);

    fun rotCW(): Direction = when (this) {
        RIGHT -> DOWN
        DOWN -> LEFT
        LEFT -> UP
        UP -> RIGHT
    }

    fun rotCCW(): Direction = when (this) {
        RIGHT -> UP
        UP -> LEFT
        LEFT -> DOWN
        DOWN -> RIGHT
    }

    fun reverse(): Direction = when (this) {
        RIGHT -> LEFT
        LEFT -> RIGHT
        DOWN -> UP
        UP -> DOWN
    }

    companion object {
        fun fromChar(c: String): Direction = when (c) {
            "R" -> RIGHT
            "L" -> LEFT
            "D" -> DOWN
            "U" -> UP
            else -> RIGHT
        }

        // Clockwise index mapping for Turntable (TR): 0=R, 1=D, 2=L, 3=U
        fun fromCwIndex(idx: Int): Direction = when (((idx % 4) + 4) % 4) {
            0 -> RIGHT
            1 -> DOWN
            2 -> LEFT
            else -> UP
        }
    }
}

@Serializable
data class ArrowEntity(
    val id: Int,
    @SerialName("c") val cells: List<List<Int>>,
    @SerialName("d") val dir: Direction,
    @SerialName("k") val colorHex: String? = null
) {
    val headX: Int get() = cells.last()[0]
    val headY: Int get() = cells.last()[1]
}

@Serializable
data class ObstacleEntity(
    val x: Int,
    val y: Int,
    @SerialName("t") val type: String,
    @SerialName("p") val pair: Int = 0,
    @SerialName("s") val state: Int = 0
)

@Serializable
data class LevelData(
    val id: Int,
    val cols: Int,
    val rows: Int,
    val shape: String,
    val arrows: List<ArrowEntity>,
    val obs: List<ObstacleEntity> = emptyList(),
    val depth: Int = 1,
    val milestone: Boolean = false,
    val title: String = "",
    val tier: String = "mastery",
    val nativeHard: Boolean = false,
    val unlocks: List<String> = emptyList(),
    val style: String = "classic"
)

@Serializable
data class LevelPack(
    val version: Int = 5,
    val totalObstacles: Int = 14,
    val levels: List<LevelData>,
    val dailies: List<LevelData>
)

@Serializable
enum class AppTheme(val label: String, val subtitle: String) {
    PARCHMENT("Parchment", "Warm eye-comfort paper"),
    OBSIDIAN("Obsidian", "Deep night slate"),
    SAGE("Botanical Sage", "Calm forest parchment")
}

@Serializable
data class ActiveSessionState(
    val levelId: Int,
    val isDaily: Boolean = false,
    val dailyDateKey: String? = null,
    val remainingArrowIds: List<Int>,
    val heartsRemaining: Int = 3,
    val mistakesMade: Int = 0,
    val hintsUsed: Int = 0,
    val moveCount: Int = 0,
    val phaseFlipped: Boolean = false,
    val keysCollected: Int = 0,
    val dynamicObstacles: List<ObstacleEntity>? = null,
    val mistakedArrowIds: Set<Int> = emptySet()
)

@Serializable
data class SaveState(
    val version: Int = 4,
    val hasLaunchedBefore: Boolean = false,
    val highestUnlockedLevel: Int = 1,
    val completedStars: Map<Int, Int> = emptyMap(),
    val completedDailyDates: Set<String> = emptySet(),
    val activeSession: ActiveSessionState? = null,
    val theme: AppTheme = AppTheme.PARCHMENT,
    val vibrationEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val showGrid: Boolean = true,
    val gridOpacity: Float = 0f
)

enum class AppScreen {
    SPLASH,
    MENU,
    LEVEL_SELECT,
    GAMEPLAY,
    SETTINGS
}
