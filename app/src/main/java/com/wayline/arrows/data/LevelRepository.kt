package com.wayline.arrows.data

import android.content.Context
import com.wayline.arrows.engine.NativeEngine
import com.wayline.arrows.model.LevelData
import com.wayline.arrows.model.LevelPack
import kotlinx.serialization.json.Json
import java.time.LocalDate

class LevelRepository(context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val pack: LevelPack

    init {
        val raw = context.assets.open("levels.json").bufferedReader().use { it.readText() }
        pack = json.decodeFromString(LevelPack.serializer(), raw)
    }

    val totalLevels: Int get() = pack.levels.size
    val totalObstacles: Int get() = pack.totalObstacles

    fun getLevel(id: Int): LevelData {
        val clamped = id.coerceIn(1, pack.levels.size)
        return pack.levels[clamped - 1]
    }

    fun getDailyChallenge(date: LocalDate = LocalDate.now()): Pair<String, LevelData> {
        val dateKey = date.toString()
        val index = Math.floorMod(date.toEpochDay(), pack.dailies.size.toLong()).toInt()
        return dateKey to pack.dailies[index]
    }

    fun generateNativeHardSwarm(seed: Long, difficulty1to5: Int): LevelData {
        NativeEngine.generateHardLevel(seed, difficulty1to5)?.let { return it }
        // Fallback if running without native .so: pick a hard tier level from 501..1000
        val base = 501 + Math.floorMod(seed, (pack.levels.size - 500).coerceAtLeast(1).toLong()).toInt()
        return getLevel(base).copy(
            title = "Swarm Challenge · T$difficulty1to5",
            nativeHard = true
        )
    }
}
