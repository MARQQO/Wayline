package com.wayline.arrows

import com.wayline.arrows.engine.ArrowEngine
import com.wayline.arrows.model.*
import org.junit.Assert.*
import org.junit.Test

class ArrowEngineTest {

    @Test
    fun obstacleCatalogHas14CuratedObstaclesAllUnlockedByLevel50() {
        val all = ObstacleCatalog.all
        assertTrue("Expected 10-15 curated obstacles, got ${all.size}", all.size in 10..15)
        assertEquals(14, all.size)
        assertEquals(14, all.map { it.code }.toSet().size)
        assertTrue(all.all { it.unlockLevel in 1..50 })
        assertEquals(14, ObstacleCatalog.unlockedAt(50).size)
    }

    @Test
    fun glassPrismAndFlipAndSpinMirrorsRedirectCorrectly() {
        val a1 = ArrowEntity(id = 1, cells = listOf(listOf(0, 2), listOf(1, 2)), dir = Direction.RIGHT)
        assertEquals(Direction.UP, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(3, 2, "/")), 5, 5).exitDir)
        assertEquals(Direction.DOWN, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(3, 2, "\\")), 5, 5).exitDir)

        val flip = ObstacleEntity(3, 2, "MD", state = 0)
        val r1 = ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(flip), 6, 6)
        assertEquals(Direction.UP, r1.exitDir)
        val delta = ArrowEngine.applyExitFallback(a1, r1, listOf(flip), 0, false, 0)
        assertEquals(1, delta.obs[0].state)
        assertEquals(Direction.DOWN, ArrowEngine.checkExitRayFallback(a1, listOf(a1), delta.obs, 6, 6).exitDir)

        val spin = ObstacleEntity(3, 2, "CM", state = 0)
        assertEquals(Direction.UP, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(spin), 6, 6, moveCount = 0).exitDir)
        assertEquals(Direction.DOWN, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(spin), 6, 6, moveCount = 1).exitDir)
    }

    @Test
    fun vanesOneWayMirrorAndSideStepLensWork() {
        val a1 = ArrowEntity(1, listOf(listOf(0, 2), listOf(1, 2)), Direction.RIGHT)
        assertEquals(Direction.DOWN, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(2, 2, "VN")), 6, 6).exitDir)
        assertEquals(Direction.UP, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(2, 2, "VW")), 6, 6).exitDir)
        assertEquals(Direction.RIGHT, ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(2, 2, "PM")), 6, 6).exitDir)

        val up = ArrowEntity(1, listOf(listOf(2, 4), listOf(2, 3)), Direction.UP)
        assertEquals(Direction.RIGHT, ArrowEngine.checkExitRayFallback(up, listOf(up), listOf(ObstacleEntity(2, 2, "PM")), 6, 6).exitDir)

        val blocker = ArrowEntity(2, listOf(listOf(3, 2), listOf(4, 2)), Direction.RIGHT)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1, blocker), listOf(ObstacleEntity(2, 2, "SL")), 6, 6).isClear)
    }

    @Test
    fun portalsSinksAndWormholesWork() {
        val a1 = ArrowEntity(1, listOf(listOf(0, 2), listOf(1, 2)), Direction.RIGHT)
        val blk = ArrowEntity(2, listOf(listOf(4, 1), listOf(4, 2)), Direction.DOWN)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1, blk), listOf(ObstacleEntity(2, 2, "P")), 5, 5).absorbedByPortal)

        val sp = listOf(ObstacleEntity(2, 2, "SP"))
        val spRes = ArrowEngine.checkExitRayFallback(a1, listOf(a1, blk), sp, 6, 6)
        assertTrue(spRes.absorbedByPortal)
        assertEquals("ST", ArrowEngine.applyExitFallback(a1, spRes, sp, 0, false, 0).obs[0].type)

        val vs = listOf(ObstacleEntity(2, 2, "VS"))
        assertFalse(ArrowEngine.checkExitRayFallback(a1, listOf(a1), vs, 6, 6, moveCount = 0).isClear)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1), vs, 6, 6, moveCount = 1).isClear)

        val wh = listOf(ObstacleEntity(2, 2, "WH", pair = 1), ObstacleEntity(4, 5, "WH", pair = 1))
        val whRes = ArrowEngine.checkExitRayFallback(a1, listOf(a1), wh, 7, 7)
        assertEquals(Direction.RIGHT, whRes.exitDir)
        assertTrue(whRes.exitWaypoints.any { it.kind == 1 } && whRes.exitWaypoints.any { it.kind == 2 })

        val wb = listOf(ObstacleEntity(2, 2, "WB", pair = 1), ObstacleEntity(4, 5, "WB", pair = 1))
        assertEquals(Direction.DOWN, ArrowEngine.checkExitRayFallback(a1, listOf(a1), wb, 7, 7).exitDir)

        val rw = listOf(ObstacleEntity(2, 2, "RW", pair = 1), ObstacleEntity(4, 5, "RW", pair = 1))
        assertEquals(Direction.LEFT, ArrowEngine.checkExitRayFallback(a1, listOf(a1), rw, 7, 7).exitDir)
    }

    @Test
    fun switchKeySealBombMagnetGhostAndBridgeWork() {
        val a1 = ArrowEntity(1, listOf(listOf(0, 2), listOf(1, 2)), Direction.RIGHT)
        val a2 = ArrowEntity(2, listOf(listOf(0, 4), listOf(1, 4)), Direction.RIGHT)

        val swObs = listOf(ObstacleEntity(2, 2, "SW"), ObstacleEntity(3, 4, "BR"))
        assertFalse(ArrowEngine.checkExitRayFallback(a2, listOf(a1, a2), swObs, 6, 6).isClear)
        val swDelta = ArrowEngine.applyExitFallback(a1, ArrowEngine.checkExitRayFallback(a1, listOf(a1, a2), swObs, 6, 6), swObs, 0, false, 0)
        assertTrue(swDelta.phaseFlipped)
        assertTrue(ArrowEngine.checkExitRayFallback(a2, listOf(a2), swDelta.obs, 6, 6, swDelta.moveCount, swDelta.phaseFlipped, swDelta.keysCollected).isClear)

        val kyObs = listOf(ObstacleEntity(2, 2, "KY"), ObstacleEntity(3, 4, "LK"))
        assertFalse(ArrowEngine.checkExitRayFallback(a2, listOf(a1, a2), kyObs, 6, 6).isClear)
        val kyDelta = ArrowEngine.applyExitFallback(a1, ArrowEngine.checkExitRayFallback(a1, listOf(a1, a2), kyObs, 6, 6), kyObs, 0, false, 0)
        assertEquals(1, kyDelta.keysCollected)
        assertTrue(ArrowEngine.checkExitRayFallback(a2, listOf(a2), kyDelta.obs, 6, 6, kyDelta.moveCount, kyDelta.phaseFlipped, kyDelta.keysCollected).isClear)

        val bmObs = listOf(ObstacleEntity(2, 2, "BM"), ObstacleEntity(3, 2, "ST"), ObstacleEntity(2, 3, "LK"))
        val bmDelta = ArrowEngine.applyExitFallback(a1, ArrowEngine.checkExitRayFallback(a1, listOf(a1), bmObs, 6, 6), bmObs, 0, false, 0)
        assertTrue(bmDelta.obs.isEmpty())

        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(3, 2, "MG")), 8, 8).absorbedByPortal)
        assertFalse(ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(6, 2, "MG")), 8, 8).absorbedByPortal)

        val blk = ArrowEntity(2, listOf(listOf(4, 1), listOf(4, 2)), Direction.DOWN)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1, blk), listOf(ObstacleEntity(2, 2, "SZ")), 6, 6).isClear)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1), listOf(ObstacleEntity(2, 2, "FX"), ObstacleEntity(3, 2, "ST")), 6, 6).isClear)
    }

    @Test
    fun solvableLevelPassesVerification() {
        val level = LevelData(
            id = 1,
            cols = 6,
            rows = 6,
            shape = "mandala",
            arrows = listOf(
                ArrowEntity(1, listOf(listOf(0, 0), listOf(1, 0), listOf(2, 0)), Direction.RIGHT),
                ArrowEntity(2, listOf(listOf(3, 0), listOf(3, 1), listOf(3, 2)), Direction.DOWN)
            ),
            obs = listOf(ObstacleEntity(4, 2, "P"))
        )
        assertTrue(ArrowEngine.verifySolvableFallback(level))
    }

    @Test
    fun wormholeSlitherSplitsAcrossJump() {
        val a1 = ArrowEntity(1, listOf(listOf(0, 2), listOf(1, 2)), Direction.RIGHT)
        val wh = listOf(ObstacleEntity(2, 2, "WH", pair = 1), ObstacleEntity(5, 4, "WH", pair = 1))
        val res = ArrowEngine.checkExitRayFallback(a1, listOf(a1), wh, 8, 8)
        val (segs, dir) = ArrowEngine.buildSlitherSegments(a1, res.exitWaypoints, 2.0f, false)
        assertEquals(Direction.RIGHT, dir)
        assertTrue("Expected split segment across wormhole jump", segs.size >= 2)
    }

    @Test
    fun hintsHaveNoLimitOrRechargeAndSessionTracksMistakedArrows() {
        assertEquals(Int.MAX_VALUE, ArrowEngine.MAX_HINTS_PER_MATCH)
        assertEquals(0L, ArrowEngine.HINT_COOLDOWN_MS)
        val sess = ActiveSessionState(
            levelId = 5,
            remainingArrowIds = listOf(1, 2, 3),
            mistakedArrowIds = setOf(2)
        )
        assertTrue(2 in sess.mistakedArrowIds)
        assertFalse(1 in sess.mistakedArrowIds)
    }

    @Test
    fun ensurePlayableMoveAlwaysUnlocksDeadlockedState() {
        val a1 = ArrowEntity(1, listOf(listOf(0, 2), listOf(1, 2)), Direction.RIGHT)
        // Closed Phase Gate blocking the only arrow
        val bgObs = listOf(ObstacleEntity(3, 2, "BG"))
        assertFalse(ArrowEngine.checkExitRayFallback(a1, listOf(a1), bgObs, 6, 6, phaseFlipped = true).isClear)
        val (safeBg, evBg) = ArrowEngine.ensurePlayableMove(listOf(a1), bgObs, 6, 6, 0, true, 0)
        assertNotNull(evBg)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1), safeBg.obs, 6, 6, safeBg.moveCount, safeBg.phaseFlipped, safeBg.keysCollected).isClear)

        // Closed Vault Lock blocking the only arrow
        val lkObs = listOf(ObstacleEntity(3, 2, "LK"))
        val (safeLk, evLk) = ArrowEngine.ensurePlayableMove(listOf(a1), lkObs, 6, 6, 0, false, 0)
        assertNotNull(evLk)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1), safeLk.obs, 6, 6, safeLk.moveCount, safeLk.phaseFlipped, safeLk.keysCollected).isClear)

        // Solid Obsidian Block blocking the only arrow
        val stObs = listOf(ObstacleEntity(3, 2, "ST"))
        val (safeSt, evSt) = ArrowEngine.ensurePlayableMove(listOf(a1), stObs, 6, 6, 0, false, 0)
        assertNotNull(evSt)
        assertTrue(ArrowEngine.checkExitRayFallback(a1, listOf(a1), safeSt.obs, 6, 6, safeSt.moveCount, safeSt.phaseFlipped, safeSt.keysCollected).isClear)
    }
}
