package com.wayline.arrows.model

enum class ObstacleFamily(val label: String) {
    OPTICS("Mirrors & Optics"),
    PORTALS("Holes & Warps"),
    BARRIERS("Gates & Breakables"),
    LOGIC("Switches & Locks"),
    KINETICS("Conveyors & Dials"),
    ENERGY("Energy & Special")
}

data class ObstacleInfo(
    val code: String,
    val name: String,
    val family: ObstacleFamily,
    val unlockLevel: Int,
    val accentHex: Long,
    val description: String
)

object ObstacleCatalog {
    val all: List<ObstacleInfo> = listOf(
        // Mirrors & Optics (4)
        ObstacleInfo("/",  "Prism Mirror /",    ObstacleFamily.OPTICS,   1, 0xFF2D9CDB, "Reflects rays 90° along the slash."),
        ObstacleInfo("\\", "Prism Mirror \\",   ObstacleFamily.OPTICS,   4, 0xFF2D9CDB, "Reflects rays 90° along the backslash."),
        ObstacleInfo("MD", "Flip Mirror",       ObstacleFamily.OPTICS,  12, 0xFF00ACC1, "Swaps / ↔ \\ every time an arrow bounces off."),
        ObstacleInfo("CM", "Spin Mirror",       ObstacleFamily.OPTICS,  22, 0xFF00838F, "Rotates 90° on every arrow exit across the board."),

        // Holes & Warps (4)
        ObstacleInfo("P",  "Void Hole",         ObstacleFamily.PORTALS,  2, 0xFF8E63C9, "Absorbs any arrow reaching it cleanly."),
        ObstacleInfo("WH", "Cyan Wormhole",     ObstacleFamily.PORTALS,  8, 0xFF00BCD4, "Teleports arrow to its paired cyan portal."),
        ObstacleInfo("BH", "Gravity Sink",      ObstacleFamily.PORTALS, 16, 0xFF4A148C, "Absorbs arrow and shatters adjacent frost/locks."),
        ObstacleInfo("WB", "Amber Wormhole",    ObstacleFamily.PORTALS, 26, 0xFFFF9800, "Teleports to paired portal and turns 90° clockwise."),

        // Barriers (2)
        ObstacleInfo("ST", "Obsidian Block",    ObstacleFamily.BARRIERS, 6, 0xFF546E7A, "Solid barrier that blocks rays permanently."),
        ObstacleInfo("IC", "Frost Block",       ObstacleFamily.BARRIERS,18, 0xFF4FC3F7, "Blocks rays until an adjacent arrow escapes."),

        // Switches & Locks (4)
        ObstacleInfo("SW", "Toggle Switch",     ObstacleFamily.LOGIC,   30, 0xFFFFB300, "Arrow passing over toggles all Phase Gates."),
        ObstacleInfo("BG", "Phase Gate",        ObstacleFamily.LOGIC,   32, 0xFF66BB6A, "Toggles open/closed when a Toggle Switch fires."),
        ObstacleInfo("KY", "Golden Key",        ObstacleFamily.LOGIC,   38, 0xFFFFCA28, "Collect by passing over to open all Vault Locks."),
        ObstacleInfo("LK", "Vault Lock",        ObstacleFamily.LOGIC,   42, 0xFFD4A017, "Solid until a Golden Key is collected.")
    )

    private val byCode = all.associateBy { it.code }

    fun get(code: String): ObstacleInfo = byCode[code] ?: ObstacleInfo(
        code = code,
        name = code,
        family = ObstacleFamily.BARRIERS,
        unlockLevel = 1,
        accentHex = 0xFF607D8B,
        description = "Obstacle tile."
    )

    fun unlockedAt(levelId: Int): List<ObstacleInfo> = all.filter { it.unlockLevel <= levelId }
    fun newlyUnlockedOn(levelId: Int): List<ObstacleInfo> = all.filter { it.unlockLevel == levelId }
}
