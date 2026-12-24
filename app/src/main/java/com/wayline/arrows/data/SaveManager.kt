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
    private val prefs = context.getSharedPreferences("wayline_save_backup", Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Synchronized
    fun load(maxLevelId: Int): SaveState {
        val loaded = tryReadFile(primaryFile)
            ?: tryReadFile(backupFile)
            ?: tryReadPrefs()
            ?: SaveState()
        return sanitize(loaded, maxLevelId)
    }

    @Synchronized
    fun save(state: SaveState) {
        try {
            val encoded = json.encodeToString(SaveState.serializer(), state)
            // Redundant mirror in SharedPreferences so saves survive file errors/kills
            prefs.edit().putString("save_json", encoded).apply()

            FileOutputStream(tempFile).use { fos ->
                fos.write(encoded.toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
            if (primaryFile.exists() && primaryFile.length() > 0L) {
                primaryFile.copyTo(backupFile, overwrite = true)
            }
            if (!tempFile.renameTo(primaryFile)) {
                tempFile.copyTo(primaryFile, overwrite = true)
                tempFile.delete()
            }
        } catch (_: Exception) {}
    }

    private fun tryReadFile(file: File): SaveState? {
        if (!file.exists() || file.length() == 0L) return null
        return try {
            json.decodeFromString(SaveState.serializer(), file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    private fun tryReadPrefs(): SaveState? {
        val raw = prefs.getString("save_json", null) ?: return null
        return try {
            json.decodeFromString(SaveState.serializer(), raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitize(state: SaveState, maxLevelId: Int): SaveState {
        val safeMax = maxLevelId.coerceAtLeast(1)
        val safeUnlocked = state.highestUnlockedLevel.coerceIn(1, safeMax)
        val safeStars = state.completedStars
            .filterKeys { it in 1..safeMax }
            .mapValues { (_, v) -> v.coerceIn(1, 3) }
        val safeSession = state.activeSession?.let { sess ->
            if (sess.heartsRemaining in 1..3 && sess.remainingArrowIds.isNotEmpty() && sess.levelId in 1..safeMax) {
                sess.copy(
                    moveCount = sess.moveCount.coerceAtLeast(0),
                    keysCollected = sess.keysCollected.coerceAtLeast(0)
                )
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
