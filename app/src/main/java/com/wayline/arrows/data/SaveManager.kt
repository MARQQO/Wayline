package com.wayline.arrows.data

import android.content.Context
import com.wayline.arrows.model.SaveState
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

class SaveManager(context: Context) {
    private val dir = context.filesDir
    private val primaryFile = File(dir, "wayline_save.json")
    private val backupFile = File(dir, "wayline_save.bak")
    private val tempFile = File(dir, "wayline_save.tmp")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(maxLevelId: Int): SaveState {
        val loaded = tryRead(primaryFile) ?: tryRead(backupFile) ?: SaveState()
        return sanitize(loaded, maxLevelId)
    }

    @Synchronized
    fun save(state: SaveState) {
        try {
            val encoded = json.encodeToString(SaveState.serializer(), state)
            FileOutputStream(tempFile).use { fos ->
                fos.write(encoded.toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
            if (primaryFile.exists()) {
                primaryFile.copyTo(backupFile, overwrite = true)
            }
            if (!tempFile.renameTo(primaryFile)) {
                tempFile.copyTo(primaryFile, overwrite = true)
                tempFile.delete()
            }
        } catch (_: Exception) {}
    }

    private fun tryRead(file: File): SaveState? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            json.decodeFromString(SaveState.serializer(), file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitize(state: SaveState, maxLevelId: Int): SaveState {
        val safeUnlocked = state.highestUnlockedLevel.coerceIn(1, maxLevelId.coerceAtLeast(1))
        val safeStars = state.completedStars
            .filterKeys { it in 1..maxLevelId }
            .mapValues { (_, v) -> v.coerceIn(1, 3) }
        val safeSession = state.activeSession?.let { sess ->
            if (sess.heartsRemaining in 1..3 && sess.remainingArrowIds.isNotEmpty() && sess.levelId in 1..maxLevelId) {
                sess.copy(moveCount = sess.moveCount.coerceAtLeast(0), keysCollected = sess.keysCollected.coerceAtLeast(0))
            } else null
        }
        return state.copy(
            version = 4,
            highestUnlockedLevel = safeUnlocked,
            completedStars = safeStars,
            activeSession = safeSession
        )
    }
}
