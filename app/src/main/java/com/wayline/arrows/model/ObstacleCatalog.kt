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
        // Family A: Mirrors & Optics (8)
        ObstacleInfo("/",  "Prism Mirror /",    ObstacleFamily.OPTICS,   1, 0xFF2D9CDB, "Reflects rays 90° along the slash."),
        ObstacleInfo("\\", "Prism Mirror \\",   ObstacleFamily.OPTICS,   2, 0xFF2D9CDB, "Reflects rays 90° along the backslash."),
        ObstacleInfo("MD", "Flip Mirror",       ObstacleFamily.OPTICS,   4, 0xFF00ACC1, "Swaps / ↔ \\ every time an arrow bounces off."),
        ObstacleInfo("VN", "CW Vane",           ObstacleFamily.OPTICS,   5, 0xFF0288D1, "Always turns entering arrows 90° clockwise."),
        ObstacleInfo("VW", "CCW Vane",          ObstacleFamily.OPTICS,   6, 0xFF039BE5, "Always turns entering arrows 90° counter-clockwise."),
        ObstacleInfo("PM", "One-Way Mirror",    ObstacleFamily.OPTICS,   8, 0xFF26C6DA, "Passes left/right straight; bends up→right, down→left."),
        ObstacleInfo("SL", "Side-Step Lens",    ObstacleFamily.OPTICS,  10, 0xFF4DD0E1, "Shifts the ray 1 cell sideways, then resumes direction."),
        ObstacleInfo("CM", "Spin Mirror",       ObstacleFamily.OPTICS,  12, 0xFF00838F, "Rotates 90° on every arrow exit across the board."),

        // Family B: Holes, Portals & Warps (7)
        ObstacleInfo("P",  "Void Hole",         ObstacleFamily.PORTALS,  2, 0xFF8E63C9, "Absorbs any arrow reaching it cleanly."),
        ObstacleInfo("WH", "Cyan Wormhole",     ObstacleFamily.PORTALS,  7, 0xFF00BCD4, "Teleports arrow to its paired cyan portal."),
        ObstacleInfo("SP", "Sealing Sink",      ObstacleFamily.PORTALS, 11, 0xFF6A4C93, "Single-use hole that seals into stone after 1 arrow."),
        ObstacleInfo("BH", "Gravity Sink",      ObstacleFamily.PORTALS, 14, 0xFF4A148C, "Absorbs arrow and shatters adjacent ice/seals."),
        ObstacleInfo("WB", "Amber Wormhole",    ObstacleFamily.PORTALS, 16, 0xFFFF9800, "Teleports to paired portal and turns 90° clockwise."),
        ObstacleInfo("RW", "Mirror Rift",       ObstacleFamily.PORTALS, 18, 0xFFEC407A, "Teleports to paired rift and reverses 180°."),
        ObstacleInfo("VS", "Awakening Vortex",  ObstacleFamily.PORTALS, 20, 0xFF7E57C2, "Starts dormant; opens permanently after 1 exit."),

        // Family C: Walls, Gates & Breakables (9)
        ObstacleInfo("ST", "Obsidian Block",    ObstacleFamily.BARRIERS, 3, 0xFF546E7A, "Solid barrier that blocks rays permanently."),
        ObstacleInfo("OG", "Gate East",         ObstacleFamily.BARRIERS, 9, 0xFF43A047, "Allows only right-moving arrows through."),
        ObstacleInfo("CG", "Brittle Pane",      ObstacleFamily.BARRIERS,13, 0xFF90CAF9, "Arrow passes right through and shatters it."),
        ObstacleInfo("IC", "Frost Block",       ObstacleFamily.BARRIERS,15, 0xFF4FC3F7, "Blocks rays until an adjacent arrow escapes."),
        ObstacleInfo("CR", "Seal (2)",          ObstacleFamily.BARRIERS,19, 0xFF8D6E63, "Opens automatically after 2 arrow exits."),
        ObstacleInfo("DL", "Heavy Seal (4)",    ObstacleFamily.BARRIERS,23, 0xFF5D4037, "Vault barrier that opens after 4 arrow exits."),
        ObstacleInfo("OL", "Gate West",         ObstacleFamily.BARRIERS,25, 0xFF43A047, "Allows only left-moving arrows through."),
        ObstacleInfo("OU", "Gate North",        ObstacleFamily.BARRIERS,27, 0xFF43A047, "Allows only upward-moving arrows through."),
        ObstacleInfo("OD", "Gate South",        ObstacleFamily.BARRIERS,29, 0xFF43A047, "Allows only downward-moving arrows through."),

        // Family D: Switches, Keys & Toggle Logic (6)
        ObstacleInfo("SW", "Toggle Switch",     ObstacleFamily.LOGIC,   21, 0xFFFFB300, "Arrow passing over toggles all Phase Gates."),
        ObstacleInfo("BG", "Phase Gate Open",   ObstacleFamily.LOGIC,   22, 0xFF66BB6A, "Starts open; closes when a Toggle Switch fires."),
        ObstacleInfo("BR", "Phase Gate Shut",   ObstacleFamily.LOGIC,   24, 0xFFEF5350, "Starts shut; opens when a Toggle Switch fires."),
        ObstacleInfo("KY", "Golden Key",        ObstacleFamily.LOGIC,   26, 0xFFFFCA28, "Collect by passing over to open all Vault Locks."),
        ObstacleInfo("LK", "Vault Lock",        ObstacleFamily.LOGIC,   28, 0xFFD4A017, "Solid until a Golden Key is collected."),
        ObstacleInfo("TM", "Pulse Gate",        ObstacleFamily.LOGIC,   30, 0xFFAB47BC, "Alternates open/closed every arrow exit."),

        // Family E: Conveyors & Dials (5)
        ObstacleInfo("FR", "Conveyor East",     ObstacleFamily.KINETICS,32, 0xFF26A69A, "Redirects every entering arrow right (→)."),
        ObstacleInfo("FL", "Conveyor West",     ObstacleFamily.KINETICS,34, 0xFF26A69A, "Redirects every entering arrow left (←)."),
        ObstacleInfo("FU", "Conveyor North",    ObstacleFamily.KINETICS,36, 0xFF26A69A, "Redirects every entering arrow up (↑)."),
        ObstacleInfo("FD", "Conveyor South",    ObstacleFamily.KINETICS,38, 0xFF26A69A, "Redirects every entering arrow down (↓)."),
        ObstacleInfo("TR", "Turntable",         ObstacleFamily.KINETICS,40, 0xFF00897B, "Steers ray along dial, then turns 90° clockwise."),

        // Family F: Energy & Special Field Obstacles (4)
        ObstacleInfo("BM", "Shock Charge",      ObstacleFamily.ENERGY,  42, 0xFFE53935, "Absorbs arrow and blasts 3×3 barriers/locks."),
        ObstacleInfo("MG", "Magnet Sink",       ObstacleFamily.ENERGY,  44, 0xFF5C6BC0, "Absorbs arrows within 3 steps; farther fly over."),
        ObstacleInfo("SZ", "Ghost Veil",        ObstacleFamily.ENERGY,  46, 0xFF7C4DFF, "Grants phase sight to pass through 1 blocking arrow."),
        ObstacleInfo("FX", "Hyper Bridge",      ObstacleFamily.ENERGY,  48, 0xFFFF7043, "Leaps 2 cells forward, skipping 1 block or arrow.")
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
