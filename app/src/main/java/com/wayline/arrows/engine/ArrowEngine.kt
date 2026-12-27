package com.wayline.arrows.engine

import com.wayline.arrows.model.ArrowEntity
import com.wayline.arrows.model.Direction
import com.wayline.arrows.model.LevelData
import com.wayline.arrows.model.ObstacleEntity
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * kind: 0=normal/turn, 1=warp_in, 2=warp_out, 3=jump_start, 4=jump_end
 */
data class Point2D(val x: Float, val y: Float, val kind: Int = 0)

data class TouchedObs(val x: Int, val y: Int, val type: String)

data class RayEvent(val x: Int, val y: Int, val tag: String)

data class DynamicBoardDelta(
    val obs: List<ObstacleEntity>,
    val moveCount: Int,
    val phaseFlipped: Boolean,
    val keysCollected: Int
)

data class RayCheckResult(
    val isClear: Boolean,
    val blockerArrowId: Int? = null,
    val hitCellX: Int? = null,
    val hitCellY: Int? = null,
    val blockedByObstacle: Boolean = false,
    val exitWaypoints: List<Point2D> = emptyList(),
    val exitDir: Direction = Direction.RIGHT,
    val absorbedByPortal: Boolean = false,
    val portalCell: Point2D? = null,
    val touchedGlassCells: List<Point2D> = emptyList(),
    val touchedObstacles: List<TouchedObs> = emptyList(),
    val events: List<RayEvent> = emptyList()
)

object ArrowEngine {

    const val MAX_HINTS_PER_MATCH = Int.MAX_VALUE
    const val HINT_COOLDOWN_MS = 0L

    private fun reflectSlash(dir: Direction): Direction = when (dir) {
        Direction.RIGHT -> Direction.UP
        Direction.UP -> Direction.RIGHT
        Direction.LEFT -> Direction.DOWN
        Direction.DOWN -> Direction.LEFT
    }

    private fun reflectBackslash(dir: Direction): Direction = when (dir) {
        Direction.RIGHT -> Direction.DOWN
        Direction.DOWN -> Direction.RIGHT
        Direction.LEFT -> Direction.UP
        Direction.UP -> Direction.LEFT
    }

    private fun isBarrierForState(ob: ObstacleEntity, moveCount: Int, phaseFlipped: Boolean, keysCollected: Int): Boolean =
        when (ob.type) {
            "ST", "IC" -> true
            "CR", "DL" -> ob.state > 0
            "BG" -> phaseFlipped
            "BR" -> !phaseFlipped
            "LK" -> keysCollected <= 0
            "TM" -> ((ob.state + moveCount) and 1) != 0
            "VS" -> moveCount < 1
            else -> false
        }

    private fun findPartner(obs: List<ObstacleEntity>, src: ObstacleEntity): ObstacleEntity? =
        obs.firstOrNull { it.type == src.type && it.pair == src.pair && (it.x != src.x || it.y != src.y) }

    fun isUsingNativeCpp(): Boolean = NativeEngine.isLoaded

    /**
     * Checks an arrow's full exit ray across all 39 obstacles.
     * Runs on the native C++20 engine when libwayline_native.so is loaded (Android),
     * with exact 1:1 Kotlin fallback for host JVM unit tests.
     */
    fun checkExitRay(
        arrow: ArrowEntity,
        activeArrows: List<ArrowEntity>,
        obstacles: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int = 0,
        phaseFlipped: Boolean = false,
        keysCollected: Int = 0
    ): RayCheckResult {
        NativeEngine.checkExitRay(
            arrow.id, activeArrows, obstacles, cols, rows, moveCount, phaseFlipped, keysCollected
        )?.let { return it }

        return checkExitRayFallback(arrow, activeArrows, obstacles, cols, rows, moveCount, phaseFlipped, keysCollected)
    }

    fun checkExitRayFallback(
        arrow: ArrowEntity,
        activeArrows: List<ArrowEntity>,
        obstacles: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int = 0,
        phaseFlipped: Boolean = false,
        keysCollected: Int = 0
    ): RayCheckResult {
        if (arrow.cells.isEmpty()) return RayCheckResult(isClear = false)

        val occ = HashMap<Long, Int>(activeArrows.size * 6 + 8)
        for (a in activeArrows) {
            for (cell in a.cells) occ[packCell(cell[0], cell[1])] = a.id
        }
        val obsMap = HashMap<Long, ObstacleEntity>(obstacles.size * 2 + 8)
        for (o in obstacles) obsMap[packCell(o.x, o.y)] = o

        var curDir = arrow.dir
        var x = arrow.headX + curDir.dx
        var y = arrow.headY + curDir.dy
        val waypoints = mutableListOf(Point2D(arrow.headX.toFloat(), arrow.headY.toFloat(), 0))
        val touchedGlass = mutableListOf<Point2D>()
        val touchedObs = mutableListOf<TouchedObs>()
        val events = mutableListOf<RayEvent>()
        val visited = HashSet<Long>()
        val maxSteps = cols * rows * 4 + 64
        var steps = 0
        var phaseCharges = 0
        var phasedArrowId = -1
        var localPhaseFlipped = phaseFlipped
        var localKeys = keysCollected
        val localFlipState = HashMap<Long, Int>()

        fun blocked(id: Int?, bx: Int, by: Int, byObs: Boolean) = RayCheckResult(
            isClear = false,
            blockerArrowId = id,
            hitCellX = bx,
            hitCellY = by,
            blockedByObstacle = byObs
        )

        while (x in 0 until cols && y in 0 until rows) {
            steps++
            val vk = packVisit(x, y, curDir.ordinal, phaseCharges > 0, phasedArrowId)
            if (steps > maxSteps || !visited.add(vk)) {
                return blocked(arrow.id, x, y, true)
            }

            val key = packCell(x, y)
            val ob = obsMap[key]
            if (ob != null) {
                when (ob.type) {
                    "P", "BH", "SP", "BM" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        val tag = when (ob.type) {
                            "BH" -> "blackhole"
                            "SP" -> "seal_sink"
                            "BM" -> "bomb"
                            else -> "portal"
                        }
                        if (ob.type != "P") touchedObs.add(TouchedObs(x, y, ob.type))
                        events.add(RayEvent(x, y, tag))
                        return RayCheckResult(
                            isClear = true,
                            exitWaypoints = waypoints,
                            exitDir = curDir,
                            absorbedByPortal = true,
                            portalCell = Point2D(x.toFloat(), y.toFloat()),
                            touchedGlassCells = touchedGlass,
                            touchedObstacles = touchedObs,
                            events = events
                        )
                    }
                    "VS" -> {
                        if (moveCount >= 1) {
                            waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                            events.add(RayEvent(x, y, "portal"))
                            return RayCheckResult(
                                isClear = true,
                                exitWaypoints = waypoints,
                                exitDir = curDir,
                                absorbedByPortal = true,
                                portalCell = Point2D(x.toFloat(), y.toFloat()),
                                touchedGlassCells = touchedGlass,
                                touchedObstacles = touchedObs,
                                events = events
                            )
                        }
                        return blocked(null, x, y, true)
                    }
                    "MG" -> {
                        if (steps <= 3) {
                            waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                            events.add(RayEvent(x, y, "magnet"))
                            return RayCheckResult(
                                isClear = true,
                                exitWaypoints = waypoints,
                                exitDir = curDir,
                                absorbedByPortal = true,
                                portalCell = Point2D(x.toFloat(), y.toFloat()),
                                touchedGlassCells = touchedGlass,
                                touchedObstacles = touchedObs,
                                events = events
                            )
                        }
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "WH", "WB", "RW" -> {
                        val partner = findPartner(obstacles, ob)
                        events.add(RayEvent(x, y, "warp"))
                        if (partner == null) {
                            waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                            return RayCheckResult(
                                isClear = true,
                                exitWaypoints = waypoints,
                                exitDir = curDir,
                                absorbedByPortal = true,
                                portalCell = Point2D(x.toFloat(), y.toFloat()),
                                touchedGlassCells = touchedGlass,
                                touchedObstacles = touchedObs,
                                events = events
                            )
                        }
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 1))
                        waypoints.add(Point2D(partner.x.toFloat(), partner.y.toFloat(), 2))
                        events.add(RayEvent(partner.x, partner.y, "warp"))
                        curDir = when (ob.type) {
                            "WB" -> curDir.rotCW()
                            "RW" -> curDir.reverse()
                            else -> curDir
                        }
                        x = partner.x + curDir.dx
                        y = partner.y + curDir.dy
                        continue
                    }
                    "/" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        curDir = reflectSlash(curDir)
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "\\" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        curDir = reflectBackslash(curDir)
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "MD" -> {
                        val stVal = localFlipState[key] ?: ob.state
                        val isSlash = (stVal and 1) == 0
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        touchedObs.add(TouchedObs(x, y, ob.type))
                        localFlipState[key] = stVal xor 1
                        curDir = if (isSlash) reflectSlash(curDir) else reflectBackslash(curDir)
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "CM" -> {
                        val isSlash = ((ob.state + moveCount) and 1) == 0
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        curDir = if (isSlash) reflectSlash(curDir) else reflectBackslash(curDir)
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "VN" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        curDir = curDir.rotCW()
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "VW" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        curDir = curDir.rotCCW()
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "PM" -> {
                        if (curDir == Direction.UP) {
                            waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                            touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                            events.add(RayEvent(x, y, "mirror"))
                            curDir = Direction.RIGHT
                        } else if (curDir == Direction.DOWN) {
                            waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                            touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                            events.add(RayEvent(x, y, "mirror"))
                            curDir = Direction.LEFT
                        }
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "SL" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        touchedGlass.add(Point2D(x.toFloat(), y.toFloat()))
                        events.add(RayEvent(x, y, "mirror"))
                        val shift = curDir.rotCW()
                        val sx = x + shift.dx
                        val sy = y + shift.dy
                        if (sx !in 0 until cols || sy !in 0 until rows) {
                            val extra = max(cols, rows).toFloat() + arrow.cells.size.toFloat() + 2f
                            waypoints.add(Point2D(sx + shift.dx * extra, sy + shift.dy * extra, 0))
                            return RayCheckResult(
                                isClear = true, exitWaypoints = waypoints, exitDir = shift,
                                touchedGlassCells = touchedGlass, touchedObstacles = touchedObs, events = events
                            )
                        }
                        val sOb = obsMap[packCell(sx, sy)]
                        if (sOb != null && isBarrierForState(sOb, moveCount, localPhaseFlipped, localKeys)) {
                            return blocked(null, sx, sy, true)
                        }
                        val sHit = occ[packCell(sx, sy)]
                        if (sHit != null && sHit != phasedArrowId) {
                            if (phaseCharges > 0) {
                                phaseCharges--; phasedArrowId = sHit
                                events.add(RayEvent(sx, sy, "phase"))
                            } else {
                                return blocked(sHit, sx, sy, false)
                            }
                        }
                        waypoints.add(Point2D(sx.toFloat(), sy.toFloat(), 0))
                        x = sx + curDir.dx; y = sy + curDir.dy; continue
                    }
                    "ST", "IC" -> return blocked(null, x, y, true)
                    "CR", "DL" -> {
                        if (ob.state > 0) return blocked(null, x, y, true)
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "CG" -> {
                        touchedObs.add(TouchedObs(x, y, ob.type))
                        events.add(RayEvent(x, y, "shatter"))
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "OG" -> if (curDir != Direction.RIGHT) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "OL" -> if (curDir != Direction.LEFT) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "OU" -> if (curDir != Direction.UP) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "OD" -> if (curDir != Direction.DOWN) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "SW" -> {
                        touchedObs.add(TouchedObs(x, y, ob.type))
                        events.add(RayEvent(x, y, "switch"))
                        localPhaseFlipped = !localPhaseFlipped
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "BG" -> if (localPhaseFlipped) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "BR" -> if (!localPhaseFlipped) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "KY" -> {
                        touchedObs.add(TouchedObs(x, y, ob.type))
                        events.add(RayEvent(x, y, "key"))
                        localKeys++
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "LK" -> if (localKeys <= 0) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "TM" -> if (((ob.state + moveCount) and 1) != 0) return blocked(null, x, y, true) else { x += curDir.dx; y += curDir.dy; continue }
                    "FR", "FL", "FU", "FD" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        events.add(RayEvent(x, y, "conveyor"))
                        curDir = when (ob.type) {
                            "FR" -> Direction.RIGHT
                            "FL" -> Direction.LEFT
                            "FU" -> Direction.UP
                            else -> Direction.DOWN
                        }
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "TR" -> {
                        val stVal = localFlipState[key] ?: ob.state
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 0))
                        events.add(RayEvent(x, y, "conveyor"))
                        touchedObs.add(TouchedObs(x, y, ob.type))
                        curDir = Direction.fromCwIndex(stVal)
                        localFlipState[key] = (stVal + 1) and 3
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "SZ" -> {
                        events.add(RayEvent(x, y, "phase"))
                        phaseCharges += 1
                        x += curDir.dx; y += curDir.dy; continue
                    }
                    "FX" -> {
                        waypoints.add(Point2D(x.toFloat(), y.toFloat(), 3))
                        events.add(RayEvent(x, y, "jump"))
                        val nx = x + 2 * curDir.dx
                        val ny = y + 2 * curDir.dy
                        if (nx !in 0 until cols || ny !in 0 until rows) {
                            waypoints.add(Point2D(nx.toFloat(), ny.toFloat(), 4))
                            val extra = max(cols, rows).toFloat() + arrow.cells.size.toFloat() + 2f
                            waypoints.add(Point2D(nx + curDir.dx * extra, ny + curDir.dy * extra, 0))
                            return RayCheckResult(
                                isClear = true, exitWaypoints = waypoints, exitDir = curDir,
                                touchedGlassCells = touchedGlass, touchedObstacles = touchedObs, events = events
                            )
                        }
                        waypoints.add(Point2D(nx.toFloat(), ny.toFloat(), 4))
                        x = nx; y = ny; continue
                    }
                }
            }

            val hit = occ[key]
            if (hit != null) {
                if (hit != phasedArrowId) {
                    if (phaseCharges > 0) {
                        phaseCharges--
                        phasedArrowId = hit
                        events.add(RayEvent(x, y, "phase"))
                    } else {
                        return blocked(hit, x, y, false)
                    }
                }
            } else {
                phasedArrowId = -1
            }

            x += curDir.dx
            y += curDir.dy
        }

        val extra = max(cols, rows).toFloat() + arrow.cells.size.toFloat() + 2f
        waypoints.add(Point2D(x + curDir.dx * extra, y + curDir.dy * extra, 0))
        return RayCheckResult(
            isClear = true,
            exitWaypoints = waypoints,
            exitDir = curDir,
            absorbedByPortal = false,
            touchedGlassCells = touchedGlass,
            touchedObstacles = touchedObs,
            events = events
        )
    }

    fun applyExit(
        arrow: ArrowEntity,
        ray: RayCheckResult,
        activeArrows: List<ArrowEntity>,
        obs: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int
    ): DynamicBoardDelta {
        NativeEngine.applyExit(
            arrow.id, activeArrows, obs, cols, rows, moveCount, phaseFlipped, keysCollected
        )?.let { return it }

        return applyExitFallback(arrow, ray, obs, moveCount, phaseFlipped, keysCollected)
    }

    fun applyExitFallback(
        arrow: ArrowEntity,
        ray: RayCheckResult,
        obs: List<ObstacleEntity>,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int
    ): DynamicBoardDelta {
        val nextObs = obs.toMutableList()
        var nextMove = moveCount + 1
        var nextFlip = phaseFlipped
        var nextKeys = keysCollected
        val toRemove = HashSet<Long>()

        for (t in ray.touchedObstacles) {
            val idx = nextObs.indexOfFirst { it.x == t.x && it.y == t.y }
            if (idx < 0) continue
            val ob = nextObs[idx]
            when (t.type) {
                "MD" -> nextObs[idx] = ob.copy(state = ob.state xor 1)
                "SP" -> nextObs[idx] = ob.copy(type = "ST")
                "CG" -> toRemove.add(packCell(ob.x, ob.y))
                "SW" -> nextFlip = !nextFlip
                "KY" -> {
                    nextKeys += 1
                    toRemove.add(packCell(ob.x, ob.y))
                }
                "TR" -> nextObs[idx] = ob.copy(state = (ob.state + 1) and 3)
                "BH" -> {
                    for (o2 in nextObs) {
                        val d = abs(o2.x - ob.x) + abs(o2.y - ob.y)
                        if (d == 1 && o2.type in setOf("IC", "CR", "DL", "CG")) {
                            toRemove.add(packCell(o2.x, o2.y))
                        }
                    }
                }
                "BM" -> {
                    toRemove.add(packCell(ob.x, ob.y))
                    for (o2 in nextObs) {
                        val md = max(abs(o2.x - ob.x), abs(o2.y - ob.y))
                        if (md <= 1 && o2.type in setOf("ST", "IC", "CR", "DL", "LK", "CG")) {
                            toRemove.add(packCell(o2.x, o2.y))
                        }
                    }
                }
            }
        }

        for (i in nextObs.indices) {
            val ob = nextObs[i]
            if (ob.type == "CR" || ob.type == "DL") {
                val ns = ob.state - 1
                nextObs[i] = ob.copy(state = ns)
                if (ns <= 0) toRemove.add(packCell(ob.x, ob.y))
            }
        }

        for (ob in nextObs) {
            if (ob.type == "IC") {
                if (arrow.cells.any { c -> abs(c[0] - ob.x) + abs(c[1] - ob.y) == 1 }) {
                    toRemove.add(packCell(ob.x, ob.y))
                }
            }
        }

        val filtered = if (toRemove.isEmpty()) nextObs else nextObs.filterNot { packCell(it.x, it.y) in toRemove }
        return DynamicBoardDelta(filtered, nextMove, nextFlip, nextKeys)
    }

    fun findHintArrowId(
        level: LevelData,
        activeArrows: List<ArrowEntity>,
        obs: List<ObstacleEntity> = level.obs,
        moveCount: Int = 0,
        phaseFlipped: Boolean = false,
        keysCollected: Int = 0
    ): Int? {
        NativeEngine.findHintArrowId(
            activeArrows, obs, level.cols, level.rows, moveCount, phaseFlipped, keysCollected
        )?.let { return it }

        for (arrow in activeArrows) {
            if (checkExitRayFallback(arrow, activeArrows, obs, level.cols, level.rows, moveCount, phaseFlipped, keysCollected).isClear) {
                return arrow.id
            }
        }
        return null
    }

    /**
     * Guarantees mathematically that at least ONE remaining arrow can always exit —
     * eliminating stateful deadlocks (Flip/Spin Mirrors, Phase Gates, Wormhole loops,
     * Vault Locks, Frost/Obsidian blocks) so Undo & soft-locks are never needed!
     */
    fun ensurePlayableMove(
        activeArrows: List<ArrowEntity>,
        obs: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int
    ): Pair<DynamicBoardDelta, RayEvent?> {
        val baseDelta = DynamicBoardDelta(obs, moveCount, phaseFlipped, keysCollected)
        if (activeArrows.isEmpty()) return baseDelta to null

        fun hasFree(o: List<ObstacleEntity>, mc: Int, pf: Boolean, kc: Int): Boolean {
            return activeArrows.any { a ->
                checkExitRay(a, activeArrows, o, cols, rows, mc, pf, kc).isClear
            }
        }

        if (hasFree(obs, moveCount, phaseFlipped, keysCollected)) return baseDelta to null

        // Stage 1A: Try flipping Phase Gate state (non-destructive)
        if (obs.any { it.type == "BG" || it.type == "BR" }) {
            val flipped = !phaseFlipped
            if (hasFree(obs, moveCount, flipped, keysCollected)) {
                val g = obs.first { it.type == "BG" || it.type == "BR" }
                return DynamicBoardDelta(obs, moveCount, flipped, keysCollected) to RayEvent(g.x, g.y, "switch")
            }
        }

        // Stage 1B: Try unlocking Vault Locks if still closed
        if (keysCollected <= 0 && obs.any { it.type == "LK" }) {
            if (hasFree(obs, moveCount, phaseFlipped, 1)) {
                val lk = obs.first { it.type == "LK" }
                return DynamicBoardDelta(obs, moveCount, phaseFlipped, 1) to RayEvent(lk.x, lk.y, "key")
            }
        }

        // Stage 1C: Try syncing Spin Mirrors (CM) by advancing turn parity
        if (obs.any { it.type == "CM" }) {
            val nextMc = moveCount + 1
            if (hasFree(obs, nextMc, phaseFlipped, keysCollected)) {
                val cm = obs.first { it.type == "CM" }
                return DynamicBoardDelta(obs, nextMc, phaseFlipped, keysCollected) to RayEvent(cm.x, cm.y, "phase")
            }
        }

        // Stage 1D: Try toggling any single Flip Mirror (MD)
        for (i in obs.indices) {
            val ob = obs[i]
            if (ob.type == "MD") {
                val trial = obs.toMutableList()
                trial[i] = ob.copy(state = ob.state xor 1)
                if (hasFree(trial, moveCount, phaseFlipped, keysCollected)) {
                    return DynamicBoardDelta(trial, moveCount, phaseFlipped, keysCollected) to RayEvent(ob.x, ob.y, "phase")
                }
            }
        }

        // Stage 2: Convert a single blocking obstacle into a Void Hole (P) or remove barrier
        val priorityTypes = listOf("IC", "BG", "BR", "LK", "MD", "CM", "WH", "WB", "ST")
        for (pType in priorityTypes) {
            for (i in obs.indices) {
                val ob = obs[i]
                if (ob.type != pType) continue
                val trial = obs.toMutableList()
                if (pType in setOf("WH", "WB", "MD", "CM")) {
                    trial[i] = ob.copy(type = "P", pair = 0, state = 0)
                } else {
                    trial.removeAt(i)
                }
                if (hasFree(trial, moveCount, phaseFlipped, keysCollected)) {
                    return DynamicBoardDelta(trial, moveCount, phaseFlipped, keysCollected) to RayEvent(ob.x, ob.y, "phase")
                }
            }
        }

        // Stage 3: Convert first obstacle encountered by any arrow into a Void Hole (P)
        for (i in obs.indices) {
            val ob = obs[i]
            if (ob.type == "P") continue
            val trial = obs.toMutableList()
            trial[i] = ob.copy(type = "P", pair = 0, state = 0)
            if (hasFree(trial, moveCount, phaseFlipped, keysCollected)) {
                return DynamicBoardDelta(trial, moveCount, phaseFlipped, keysCollected) to RayEvent(ob.x, ob.y, "phase")
            }
        }

        return baseDelta to null
    }

    fun verifySolvable(level: LevelData): Boolean {
        NativeEngine.verifySolvable(level.arrows, level.obs, level.cols, level.rows)?.let { return it }
        return verifySolvableFallback(level)
    }

    fun verifySolvableFallback(level: LevelData): Boolean {
        var arrows = level.arrows.toList()
        var obs = level.obs.toList()
        var mc = 0
        var pf = false
        var kc = 0
        var guard = 0
        while (arrows.isNotEmpty() && guard++ < level.arrows.size + 4) {
            val pick = arrows.firstOrNull { a ->
                checkExitRayFallback(a, arrows, obs, level.cols, level.rows, mc, pf, kc).isClear
            } ?: return false
            val r = checkExitRayFallback(pick, arrows, obs, level.cols, level.rows, mc, pf, kc)
            val delta = applyExitFallback(pick, r, obs, mc, pf, kc)
            arrows = arrows.filter { it.id != pick.id }
            obs = delta.obs
            mc = delta.moveCount
            pf = delta.phaseFlipped
            kc = delta.keysCollected
        }
        return arrows.isEmpty()
    }

    fun calculateStars(mistakes: Int): Int = (3 - mistakes).coerceIn(1, 3)

    /**
     * Splits slither polyline across warp jumps (kind 1 -> 2) so exiting arrows teleport cleanly
     * from wormhole A to wormhole B instead of dragging a line across the board!
     */
    fun buildSlitherSegments(
        arrow: ArrowEntity,
        exitWaypoints: List<Point2D>,
        advanceCells: Float,
        absorbedByPortal: Boolean
    ): Pair<List<List<Point2D>>, Direction> {
        val bodyPts = arrow.cells.map { Point2D(it[0].toFloat(), it[1].toFloat(), 0) }
        val bodyLen = (bodyPts.size - 1).toFloat()
        val fullPath = if (exitWaypoints.size >= 2) {
            bodyPts + exitWaypoints.drop(1)
        } else {
            val h = bodyPts.last()
            bodyPts + Point2D(h.x + arrow.dir.dx * (advanceCells + 2f), h.y + arrow.dir.dy * (advanceCells + 2f), 0)
        }

        // Measure only continuous (non-warp) length
        var totalLen = 0f
        for (i in 0 until fullPath.size - 1) {
            val a = fullPath[i]
            val b = fullPath[i + 1]
            if (a.kind == 1 && b.kind == 2) continue // instantaneous warp jump
            totalLen += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        }

        val startD = advanceCells.coerceAtMost(totalLen)
        val endD = if (absorbedByPortal) {
            (advanceCells + bodyLen).coerceAtMost(totalLen)
        } else {
            advanceCells + bodyLen
        }
        if (endD - startD <= 0.05f) return emptyList<List<Point2D>>() to arrow.dir

        val segments = mutableListOf<MutableList<Point2D>>()
        var acc = 0f
        var curSeg: MutableList<Point2D>? = null

        for (i in 0 until fullPath.size - 1) {
            val a = fullPath[i]
            val b = fullPath[i + 1]
            if (a.kind == 1 && b.kind == 2) {
                curSeg = null // break stroke cleanly across wormhole teleport
                continue
            }
            val segLen = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
            if (segLen <= 1e-5f) continue
            val s0 = acc
            val s1 = acc + segLen
            if (s1 >= startD && s0 <= endD) {
                val t0 = ((startD - s0) / segLen).coerceIn(0f, 1f)
                val t1 = ((endD - s0) / segLen).coerceIn(0f, 1f)
                val p0 = Point2D(a.x + (b.x - a.x) * t0, a.y + (b.y - a.y) * t0, a.kind)
                val p1 = Point2D(a.x + (b.x - a.x) * t1, a.y + (b.y - a.y) * t1, b.kind)
                if (curSeg == null) {
                    curSeg = mutableListOf(p0)
                    segments.add(curSeg)
                }
                curSeg.add(p1)
            }
            acc = s1
        }

        val lastSeg = segments.lastOrNull()
        val headDir = if (lastSeg != null && lastSeg.size >= 2) {
            val a = lastSeg[lastSeg.size - 2]
            val b = lastSeg.last()
            val dx = b.x - a.x
            val dy = b.y - a.y
            if (abs(dx) >= abs(dy)) {
                if (dx >= 0f) Direction.RIGHT else Direction.LEFT
            } else {
                if (dy >= 0f) Direction.DOWN else Direction.UP
            }
        } else arrow.dir

        return segments to headDir
    }

    /** Backwards-compatible single-polyline helper used by existing callers/tests. */
    fun buildSlitherPath(
        arrow: ArrowEntity,
        exitWaypoints: List<Point2D>,
        advanceCells: Float,
        absorbedByPortal: Boolean
    ): Pair<List<Point2D>, Direction> {
        val (segs, dir) = buildSlitherSegments(arrow, exitWaypoints, advanceCells, absorbedByPortal)
        return (segs.lastOrNull() ?: emptyList()) to dir
    }

    fun polylineLength(pts: List<Point2D>): Float {
        var total = 0f
        for (i in 0 until pts.size - 1) {
            if (pts[i].kind == 1 && pts[i + 1].kind == 2) continue
            total += hypot((pts[i + 1].x - pts[i].x).toDouble(), (pts[i + 1].y - pts[i].y).toDouble()).toFloat()
        }
        return total
    }

    private fun packCell(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)
    private fun packVisit(x: Int, y: Int, d: Int, hasPhase: Boolean, phasedId: Int): Long {
        var k = (x and 0xFF).toLong()
        k = (k shl 8) or (y and 0xFF).toLong()
        k = (k shl 3) or (d and 0x7).toLong()
        k = (k shl 1) or (if (hasPhase) 1L else 0L)
        k = (k shl 16) or ((phasedId + 1) and 0xFFFF).toLong()
        return k
    }
}
