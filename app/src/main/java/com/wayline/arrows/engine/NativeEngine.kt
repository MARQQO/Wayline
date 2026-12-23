package com.wayline.arrows.engine

import com.wayline.arrows.model.ArrowEntity
import com.wayline.arrows.model.Direction
import com.wayline.arrows.model.LevelData
import com.wayline.arrows.model.ObstacleEntity
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class NativeWp(val dummy: Int = 0)

@Serializable
private data class NativeTouched(val x: Int, val y: Int, @SerialName("t") val type: String)

@Serializable
private data class NativeEvent(val x: Int, val y: Int, @SerialName("g") val tag: String)

@Serializable
private data class NativeRayJson(
    val ok: Boolean,
    val blk: Int = -1,
    val hx: Int = -1,
    val hy: Int = -1,
    val bo: Boolean = false,
    val dir: String = "R",
    val abs: Boolean = false,
    val hpc: Boolean = false,
    val px: Float = 0f,
    val py: Float = 0f,
    val wp: List<List<Float>> = emptyList(),
    val tch: List<NativeTouched> = emptyList(),
    val ev: List<NativeEvent> = emptyList()
)

@Serializable
private data class NativeStateJson(
    val cols: Int,
    val rows: Int,
    val mc: Int = 0,
    val pf: Boolean = false,
    val kc: Int = 0,
    val obs: List<ObstacleEntity> = emptyList()
)

object NativeEngine {
    private val json = Json { ignoreUnknownKeys = true }

    val isLoaded: Boolean = try {
        System.loadLibrary("wayline_native")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    private external fun nativeGetVersion(): String
    private external fun nativeCheckExitRay(
        targetArrowId: Int,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int,
        arrowsFlat: IntArray,
        obsMetaFlat: IntArray,
        obsTypes: Array<String>
    ): String

    private external fun nativeApplyExit(
        targetArrowId: Int,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int,
        arrowsFlat: IntArray,
        obsMetaFlat: IntArray,
        obsTypes: Array<String>
    ): String

    private external fun nativeFindHint(
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int,
        arrowsFlat: IntArray,
        obsMetaFlat: IntArray,
        obsTypes: Array<String>
    ): Int

    private external fun nativeVerifySolvable(
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int,
        arrowsFlat: IntArray,
        obsMetaFlat: IntArray,
        obsTypes: Array<String>
    ): Boolean

    private external fun nativeGenerateHardLevel(seed: Long, difficulty1to5: Int): String

    fun version(): String = if (isLoaded) nativeGetVersion() else "Kotlin Fallback Engine"

    private fun packArrows(arrows: List<ArrowEntity>): IntArray {
        var total = 1
        for (a in arrows) total += 3 + a.cells.size * 2
        val buf = IntArray(total)
        var i = 0
        buf[i++] = arrows.size
        for (a in arrows) {
            buf[i++] = a.id
            buf[i++] = a.dir.ordinal
            buf[i++] = a.cells.size
            for (c in a.cells) {
                buf[i++] = c[0]
                buf[i++] = c[1]
            }
        }
        return buf
    }

    private fun packObsMeta(obs: List<ObstacleEntity>): IntArray {
        val buf = IntArray(obs.size * 4)
        for (i in obs.indices) {
            val o = obs[i]
            buf[i * 4 + 0] = o.x
            buf[i * 4 + 1] = o.y
            buf[i * 4 + 2] = o.pair
            buf[i * 4 + 3] = o.state
        }
        return buf
    }

    private fun packObsTypes(obs: List<ObstacleEntity>): Array<String> =
        Array(obs.size) { obs[it].type }

    fun checkExitRay(
        arrowId: Int,
        arrows: List<ArrowEntity>,
        obs: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int
    ): RayCheckResult? {
        if (!isLoaded) return null
        val raw = nativeCheckExitRay(
            arrowId, cols, rows, moveCount, phaseFlipped, keysCollected,
            packArrows(arrows), packObsMeta(obs), packObsTypes(obs)
        )
        val parsed = json.decodeFromString(NativeRayJson.serializer(), raw)
        val waypoints = parsed.wp.map { Point2D(it[0], it[1], it.getOrElse(2) { 0f }.toInt()) }
        val touched = parsed.tch.map { TouchedObs(it.x, it.y, it.type) }
        val events = parsed.ev.map { RayEvent(it.x, it.y, it.tag) }
        val mirrorCells = events.filter { it.tag == "mirror" }.map { Point2D(it.x.toFloat(), it.y.toFloat()) }
        return RayCheckResult(
            isClear = parsed.ok,
            blockerArrowId = if (parsed.blk >= 0) parsed.blk else null,
            hitCellX = if (parsed.hx >= 0) parsed.hx else null,
            hitCellY = if (parsed.hy >= 0) parsed.hy else null,
            blockedByObstacle = parsed.bo,
            exitWaypoints = waypoints,
            exitDir = Direction.fromChar(parsed.dir),
            absorbedByPortal = parsed.abs,
            portalCell = if (parsed.hpc) Point2D(parsed.px, parsed.py) else null,
            touchedGlassCells = mirrorCells,
            touchedObstacles = touched,
            events = events
        )
    }

    fun applyExit(
        arrowId: Int,
        arrows: List<ArrowEntity>,
        obs: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int
    ): DynamicBoardDelta? {
        if (!isLoaded) return null
        val raw = nativeApplyExit(
            arrowId, cols, rows, moveCount, phaseFlipped, keysCollected,
            packArrows(arrows), packObsMeta(obs), packObsTypes(obs)
        )
        val parsed = json.decodeFromString(NativeStateJson.serializer(), raw)
        return DynamicBoardDelta(
            obs = parsed.obs,
            moveCount = parsed.mc,
            phaseFlipped = parsed.pf,
            keysCollected = parsed.kc
        )
    }

    fun findHintArrowId(
        arrows: List<ArrowEntity>,
        obs: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int,
        phaseFlipped: Boolean,
        keysCollected: Int
    ): Int? {
        if (!isLoaded) return null
        val id = nativeFindHint(
            cols, rows, moveCount, phaseFlipped, keysCollected,
            packArrows(arrows), packObsMeta(obs), packObsTypes(obs)
        )
        return if (id >= 0) id else null
    }

    fun verifySolvable(
        arrows: List<ArrowEntity>,
        obs: List<ObstacleEntity>,
        cols: Int,
        rows: Int,
        moveCount: Int = 0,
        phaseFlipped: Boolean = false,
        keysCollected: Int = 0
    ): Boolean? {
        if (!isLoaded) return null
        return nativeVerifySolvable(
            cols, rows, moveCount, phaseFlipped, keysCollected,
            packArrows(arrows), packObsMeta(obs), packObsTypes(obs)
        )
    }

    fun generateHardLevel(seed: Long, difficulty1to5: Int): LevelData? {
        if (!isLoaded) return null
        val raw = nativeGenerateHardLevel(seed, difficulty1to5)
        return json.decodeFromString(LevelData.serializer(), raw)
    }
}
