package com.wayline.arrows.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wayline.arrows.audio.SoundController
import com.wayline.arrows.data.LevelRepository
import com.wayline.arrows.data.SaveManager
import com.wayline.arrows.engine.ArrowEngine
import com.wayline.arrows.engine.NativeEngine
import com.wayline.arrows.engine.Point2D
import com.wayline.arrows.engine.RayEvent
import com.wayline.arrows.haptics.HapticController
import com.wayline.arrows.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

data class ExitingArrowAnim(
    val arrow: ArrowEntity,
    val exitWaypoints: List<Point2D>,
    val absorbedByPortal: Boolean,
    val portalCell: Point2D?,
    val touchedGlassCells: List<Point2D>,
    val events: List<RayEvent>,
    val startTimeMs: Long
)

data class BlockedArrowAnim(
    val arrowId: Int,
    val hitCellX: Int?,
    val hitCellY: Int?,
    val startTimeMs: Long
)

data class ParticleBurst(
    val x: Int,
    val y: Int,
    val tag: String,
    val startTimeMs: Long
)

data class GameUiState(
    val isLoading: Boolean = true,
    val totalLevels: Int = 1000,
    val screen: AppScreen = AppScreen.SPLASH,
    val save: SaveState = SaveState(),
    val currentLevel: LevelData? = null,
    val isDailyMode: Boolean = false,
    val isCustomCppMode: Boolean = false,
    val dailyDateKey: String = LocalDate.now().toString(),
    val activeArrows: List<ArrowEntity> = emptyList(),
    val activeObstacles: List<ObstacleEntity> = emptyList(),
    val moveCount: Int = 0,
    val phaseFlipped: Boolean = false,
    val keysCollected: Int = 0,
    val levelStartMs: Long = 0L,
    val lastExitCenterX: Float = 0f,
    val lastExitCenterY: Float = 0f,
    val lastExitMs: Long = 0L,
    val comboCount: Int = 0,
    val peakCombo: Int = 0,
    val exitingArrows: List<ExitingArrowAnim> = emptyList(),
    val bursts: List<ParticleBurst> = emptyList(),
    val blockedAnim: BlockedArrowAnim? = null,
    val mistakedArrowIds: Set<Int> = emptySet(),
    val hintArrowId: Int? = null,
    val hintsUsed: Int = 0,
    val lastHintUsedMs: Long = 0L,
    val toastMessage: String? = null,
    val newlyUnlocked: List<ObstacleInfo> = emptyList(),
    val inspectedObstacle: ObstacleEntity? = null,
    val showCodex: Boolean = false,
    val heartsRemaining: Int = 3,
    val lastBrokenHeartIndex: Int? = null,
    val heartBreakNonce: Int = 0,
    val mistakesMade: Int = 0,
    val isPaused: Boolean = false,
    val isOutOfHearts: Boolean = false,
    val isLevelComplete: Boolean = false,
    val earnedStars: Int = 0,
    val nativeEngineLabel: String = NativeEngine.version()
)

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private var repo: LevelRepository? = null
    private val saveManager = SaveManager(application)
    private val haptics = HapticController(application)
    private val sound = SoundController()

    private val _ui = MutableStateFlow(GameUiState())
    val ui: StateFlow<GameUiState> = _ui.asStateFlow()

    private var lastMistakeTimeMs: Long = 0L
    private var lastClearTimeMs: Long = 0L
    @Volatile private var isSaveLoaded: Boolean = false

    init {
        // Load save IMMEDIATELY (tiny <5KB file) so onPause/finishSplash can NEVER wipe real progress!
        val instantSave = saveManager.load(1000)
        isSaveLoaded = true
        _ui.update { it.copy(save = instantSave) }

        viewModelScope.launch {
            val loadedRepo = withContext(Dispatchers.IO) { LevelRepository(application) }
            val loadedSave = withContext(Dispatchers.IO) { saveManager.load(loadedRepo.totalLevels) }
            repo = loadedRepo
            _ui.update {
                it.copy(
                    isLoading = false,
                    totalLevels = loadedRepo.totalLevels,
                    save = loadedSave,
                    dailyDateKey = LocalDate.now().toString()
                )
            }
        }
    }

    fun finishSplash() {
        val currentSave = if (isSaveLoaded) _ui.value.save else saveManager.load(1000)
        val updatedSave = currentSave.copy(hasLaunchedBefore = true)
        if (isSaveLoaded) saveManager.save(updatedSave)
        _ui.update { it.copy(screen = AppScreen.MENU, save = updatedSave) }
    }

    fun openMenu() {
        persistActiveSessionIfNeeded()
        _ui.update {
            it.copy(
                screen = AppScreen.MENU,
                isPaused = false,
                isOutOfHearts = false,
                isLevelComplete = false,
                toastMessage = null,
                inspectedObstacle = null,
                newlyUnlocked = emptyList(),
                dailyDateKey = LocalDate.now().toString()
            )
        }
    }

    fun openLevelSelect() {
        sound.playUiTap(_ui.value.save.soundEnabled)
        _ui.update { it.copy(screen = AppScreen.LEVEL_SELECT) }
    }
    fun openSettings() {
        sound.playUiTap(_ui.value.save.soundEnabled, bright = true)
        _ui.update { it.copy(screen = AppScreen.SETTINGS) }
    }
    fun openCodex() { _ui.update { it.copy(showCodex = true) } }
    fun closeCodex() { _ui.update { it.copy(showCodex = false) } }
    fun dismissUnlockBanner() {
        sound.playUiTap(_ui.value.save.soundEnabled)
        _ui.update { it.copy(newlyUnlocked = emptyList()) }
    }
    fun clearInspectedObstacle() { _ui.update { it.copy(inspectedObstacle = null) } }
    fun clearToast() { _ui.update { it.copy(toastMessage = null) } }

    fun playUiTapSound() {
        sound.playUiTap(_ui.value.save.soundEnabled)
        haptics.onUiTick(_ui.value.save.vibrationEnabled)
    }

    fun playLiquidSplashSound() {
        sound.playLiquidSplash(_ui.value.save.soundEnabled)
        haptics.onLiquidDrop(_ui.value.save.vibrationEnabled)
    }

    fun playLiquidPopSound() {
        sound.playLiquidPop(_ui.value.save.soundEnabled)
        haptics.onUiTick(_ui.value.save.vibrationEnabled)
    }

    fun playHoldPreviewSound() {
        sound.playHoldPreview(_ui.value.save.soundEnabled)
        haptics.onUiTick(_ui.value.save.vibrationEnabled)
    }

    fun playStarPopSound(starIndex1to3: Int) {
        sound.playStarPop(_ui.value.save.soundEnabled, starIndex1to3)
        haptics.onStarPop(_ui.value.save.vibrationEnabled, starIndex1to3)
    }

    fun onObstacleTapped(ob: ObstacleEntity) {
        sound.playObstacleInspect(_ui.value.save.soundEnabled)
        haptics.onUiTick(_ui.value.save.vibrationEnabled)
        _ui.update { it.copy(inspectedObstacle = ob) }
    }

    fun continueOrPlay() {
        val r = repo ?: return
        val save = _ui.value.save
        val sess = save.activeSession
        if (sess != null && !sess.isDaily) {
            val level = r.getLevel(sess.levelId)
            val idSet = sess.remainingArrowIds.toSet()
            val restored = level.arrows.filter { it.id in idSet }
            if (restored.isNotEmpty() && sess.heartsRemaining in 1..3) {
                val now = System.currentTimeMillis()
                val rawObs = sess.dynamicObstacles ?: level.obs
                val (safe, _) = ArrowEngine.ensurePlayableMove(
                    restored, rawObs, level.cols, level.rows,
                    sess.moveCount, sess.phaseFlipped, sess.keysCollected
                )
                _ui.update {
                    it.copy(
                        screen = AppScreen.GAMEPLAY,
                        currentLevel = level,
                        isDailyMode = false,
                        isCustomCppMode = false,
                        activeArrows = restored,
                        activeObstacles = safe.obs,
                        moveCount = safe.moveCount,
                        phaseFlipped = safe.phaseFlipped,
                        keysCollected = safe.keysCollected,
                        levelStartMs = now,
                        comboCount = 0,
                        peakCombo = 0,
                        exitingArrows = emptyList(),
                        bursts = emptyList(),
                        blockedAnim = null,
                        mistakedArrowIds = sess.mistakedArrowIds.filter { it in idSet }.toSet(),
                        hintArrowId = null,
                        hintsUsed = sess.hintsUsed,
                        lastHintUsedMs = 0L,
                        toastMessage = null,
                        newlyUnlocked = emptyList(),
                        inspectedObstacle = null,
                        heartsRemaining = sess.heartsRemaining,
                        mistakesMade = sess.mistakesMade,
                        isPaused = false,
                        isOutOfHearts = false,
                        isLevelComplete = false
                    )
                }
                return
            }
        }
        startLevel(save.highestUnlockedLevel)
    }

    fun startLevel(levelId: Int) {
        val r = repo ?: return
        val level = r.getLevel(levelId)
        val now = System.currentTimeMillis()
        val (safe, _) = ArrowEngine.ensurePlayableMove(
            level.arrows, level.obs, level.cols, level.rows, 0, false, 0
        )
        val newSess = ActiveSessionState(
            levelId = level.id,
            isDaily = false,
            remainingArrowIds = level.arrows.map { it.id },
            heartsRemaining = 3,
            mistakesMade = 0,
            hintsUsed = 0,
            moveCount = safe.moveCount,
            phaseFlipped = safe.phaseFlipped,
            keysCollected = safe.keysCollected,
            dynamicObstacles = safe.obs,
            mistakedArrowIds = emptySet()
        )
        val updatedSave = _ui.value.save.copy(activeSession = newSess)
        saveManager.save(updatedSave)
        val unlocks = if (level.id <= 50) ObstacleCatalog.newlyUnlockedOn(level.id) else emptyList()
        sound.playSwarmWhoosh(updatedSave.soundEnabled)
        _ui.update {
            it.copy(
                screen = AppScreen.GAMEPLAY,
                save = updatedSave,
                currentLevel = level,
                isDailyMode = false,
                isCustomCppMode = false,
                activeArrows = level.arrows,
                activeObstacles = safe.obs,
                moveCount = safe.moveCount,
                phaseFlipped = safe.phaseFlipped,
                keysCollected = safe.keysCollected,
                levelStartMs = now,
                comboCount = 0,
                peakCombo = 0,
                exitingArrows = emptyList(),
                bursts = emptyList(),
                blockedAnim = null,
                mistakedArrowIds = emptySet(),
                hintArrowId = null,
                hintsUsed = 0,
                lastHintUsedMs = 0L,
                toastMessage = null,
                newlyUnlocked = unlocks,
                inspectedObstacle = null,
                heartsRemaining = 3,
                lastBrokenHeartIndex = null,
                mistakesMade = 0,
                isPaused = false,
                isOutOfHearts = false,
                isLevelComplete = false,
                earnedStars = 0
            )
        }
    }

    fun startDailyChallenge() {
        val r = repo ?: return
        val (dateKey, level) = r.getDailyChallenge(LocalDate.now())
        launchTransientLevel(level, isDaily = true, isCustomCpp = false, dateKey = dateKey)
    }

    fun startCustomCppSwarm(difficulty1to5: Int) {
        val r = repo ?: return
        viewModelScope.launch {
            _ui.update { it.copy(toastMessage = "Synthesizing C++20 Swarm…") }
            val seed = System.nanoTime() xor (System.currentTimeMillis() shl 11)
            val level = withContext(Dispatchers.Default) { r.generateNativeHardSwarm(seed, difficulty1to5) }
            launchTransientLevel(level, isDaily = false, isCustomCpp = true, dateKey = _ui.value.dailyDateKey)
        }
    }

    private fun launchTransientLevel(level: LevelData, isDaily: Boolean, isCustomCpp: Boolean, dateKey: String) {
        val now = System.currentTimeMillis()
        val (safe, _) = ArrowEngine.ensurePlayableMove(
            level.arrows, level.obs, level.cols, level.rows, 0, false, 0
        )
        sound.playSwarmWhoosh(_ui.value.save.soundEnabled)
        _ui.update {
            it.copy(
                screen = AppScreen.GAMEPLAY,
                currentLevel = level,
                isDailyMode = isDaily,
                isCustomCppMode = isCustomCpp,
                dailyDateKey = dateKey,
                activeArrows = level.arrows,
                activeObstacles = safe.obs,
                moveCount = safe.moveCount,
                phaseFlipped = safe.phaseFlipped,
                keysCollected = safe.keysCollected,
                levelStartMs = now,
                comboCount = 0,
                peakCombo = 0,
                exitingArrows = emptyList(),
                bursts = emptyList(),
                blockedAnim = null,
                mistakedArrowIds = emptySet(),
                hintArrowId = null,
                hintsUsed = 0,
                lastHintUsedMs = 0L,
                toastMessage = null,
                newlyUnlocked = emptyList(),
                inspectedObstacle = null,
                heartsRemaining = 3,
                lastBrokenHeartIndex = null,
                mistakesMade = 0,
                isPaused = false,
                isOutOfHearts = false,
                isLevelComplete = false,
                earnedStars = 0
            )
        }
    }

    fun onArrowTapped(arrowId: Int) {
        val state = _ui.value
        val level = state.currentLevel ?: return
        if (state.isPaused || state.isOutOfHearts || state.isLevelComplete) return

        val tapped = state.activeArrows.firstOrNull { it.id == arrowId } ?: return
        val check = ArrowEngine.checkExitRay(
            tapped, state.activeArrows, state.activeObstacles, level.cols, level.rows,
            state.moveCount, state.phaseFlipped, state.keysCollected
        )
        val now = System.currentTimeMillis()

        if (check.isClear) {
            val nextCombo = if (now - lastClearTimeMs < 2400L) state.comboCount + 1 else 1
            lastClearTimeMs = now

            val eventTags = check.events.map { it.tag }.toSet()
            val hasBigEvent = eventTags.any { it in setOf("bomb", "blackhole", "warp", "key", "switch") }
            if (hasBigEvent) haptics.onSpecialEvent(state.save.vibrationEnabled)
            else haptics.onArrowExit(state.save.vibrationEnabled, heavy = nextCombo >= 4)

            sound.playExit(
                enabled = state.save.soundEnabled,
                comboStep = nextCombo - 1,
                eventTags = eventTags,
                portalAbsorb = check.absorbedByPortal
            )

            val delta = ArrowEngine.applyExit(
                arrow = tapped,
                ray = check,
                activeArrows = state.activeArrows,
                obs = state.activeObstacles,
                cols = level.cols,
                rows = level.rows,
                moveCount = state.moveCount,
                phaseFlipped = state.phaseFlipped,
                keysCollected = state.keysCollected
            )
            val remaining = state.activeArrows.filter { it.id != arrowId }
            val newExiting = state.exitingArrows + ExitingArrowAnim(
                arrow = tapped,
                exitWaypoints = check.exitWaypoints,
                absorbedByPortal = check.absorbedByPortal,
                portalCell = check.portalCell,
                touchedGlassCells = check.touchedGlassCells,
                events = check.events,
                startTimeMs = now
            )
            val newBursts = state.bursts + check.events.map { ev -> ParticleBurst(ev.x, ev.y, ev.tag, now) }
            val clearedHint = if (state.hintArrowId == arrowId) null else state.hintArrowId
            val updatedMistaked = state.mistakedArrowIds - arrowId

            val headX = tapped.headX.toFloat()
            val headY = tapped.headY.toFloat()

            if (remaining.isEmpty()) {
                val stars = ArrowEngine.calculateStars(state.mistakesMade)
                haptics.onLevelComplete(state.save.vibrationEnabled)
                sound.playVictory(state.save.soundEnabled)
                val maxLv = repo?.totalLevels ?: 1000
                val updatedSave = when {
                    state.isDailyMode -> state.save.copy(completedDailyDates = state.save.completedDailyDates + state.dailyDateKey)
                    state.isCustomCppMode -> state.save
                    else -> {
                        val prevStars = state.save.completedStars[level.id] ?: 0
                        val nextUnlocked = (level.id + 1).coerceAtMost(maxLv)
                        state.save.copy(
                            highestUnlockedLevel = maxOf(state.save.highestUnlockedLevel, nextUnlocked),
                            completedStars = state.save.completedStars + (level.id to maxOf(prevStars, stars)),
                            activeSession = null
                        )
                    }
                }
                if (!state.isCustomCppMode) saveManager.save(updatedSave)
                _ui.update {
                    it.copy(
                        save = updatedSave,
                        activeArrows = emptyList(),
                        activeObstacles = delta.obs,
                        moveCount = delta.moveCount,
                        phaseFlipped = delta.phaseFlipped,
                        keysCollected = delta.keysCollected,
                        exitingArrows = newExiting,
                        bursts = newBursts,
                        mistakedArrowIds = emptySet(),
                        hintArrowId = null,
                        inspectedObstacle = null,
                        comboCount = nextCombo,
                        peakCombo = maxOf(it.peakCombo, nextCombo),
                        lastExitCenterX = headX,
                        lastExitCenterY = headY,
                        lastExitMs = now,
                        isLevelComplete = true,
                        earnedStars = stars
                    )
                }
            } else {
                // Guarantee mathematically that at least ONE arrow can ALWAYS move (zero deadlocks, zero Undo!)
                val (safeDelta, reliefEvent) = ArrowEngine.ensurePlayableMove(
                    remaining, delta.obs, level.cols, level.rows,
                    delta.moveCount, delta.phaseFlipped, delta.keysCollected
                )
                val finalBursts = if (reliefEvent != null) {
                    newBursts + ParticleBurst(reliefEvent.x, reliefEvent.y, reliefEvent.tag, now)
                } else newBursts
                val updatedSave = if (!state.isDailyMode && !state.isCustomCppMode) {
                    state.save.copy(
                        activeSession = ActiveSessionState(
                            levelId = level.id,
                            isDaily = false,
                            remainingArrowIds = remaining.map { it.id },
                            heartsRemaining = state.heartsRemaining,
                            mistakesMade = state.mistakesMade,
                            hintsUsed = state.hintsUsed,
                            moveCount = safeDelta.moveCount,
                            phaseFlipped = safeDelta.phaseFlipped,
                            keysCollected = safeDelta.keysCollected,
                            dynamicObstacles = safeDelta.obs,
                            mistakedArrowIds = updatedMistaked
                        )
                    )
                } else state.save
                if (!state.isDailyMode && !state.isCustomCppMode) saveManager.save(updatedSave)

                _ui.update {
                    it.copy(
                        save = updatedSave,
                        activeArrows = remaining,
                        activeObstacles = safeDelta.obs,
                        moveCount = safeDelta.moveCount,
                        phaseFlipped = safeDelta.phaseFlipped,
                        keysCollected = safeDelta.keysCollected,
                        exitingArrows = newExiting,
                        bursts = finalBursts,
                        mistakedArrowIds = updatedMistaked,
                        hintArrowId = clearedHint,
                        inspectedObstacle = null,
                        comboCount = nextCombo,
                        peakCombo = maxOf(it.peakCombo, nextCombo),
                        lastExitCenterX = headX,
                        lastExitCenterY = headY,
                        lastExitMs = now
                    )
                }
            }
        } else {
            if (now - lastMistakeTimeMs < 380L) return
            lastMistakeTimeMs = now

            // Max 1 mistake per arrow: if already marked red, bump gently without losing another heart!
            if (arrowId in state.mistakedArrowIds) {
                haptics.onArrowExit(state.save.vibrationEnabled, heavy = true)
                sound.playMistake(state.save.soundEnabled)
                _ui.update {
                    it.copy(
                        blockedAnim = BlockedArrowAnim(arrowId, check.hitCellX, check.hitCellY, now),
                        inspectedObstacle = null,
                        toastMessage = "Already marked red — clear another arrow first"
                    )
                }
                return
            }

            haptics.onBlockedMistake(state.save.vibrationEnabled)
            val newHearts = (state.heartsRemaining - 1).coerceAtLeast(0)
            val newMistakes = state.mistakesMade + 1
            val outOfHearts = newHearts == 0
            if (outOfHearts) sound.playOutOfHearts(state.save.soundEnabled)
            else sound.playMistake(state.save.soundEnabled)
            val nextMistaked = state.mistakedArrowIds + arrowId

            val updatedSave = if (!state.isDailyMode && !state.isCustomCppMode) {
                state.save.copy(
                    activeSession = if (outOfHearts) null else ActiveSessionState(
                        levelId = level.id,
                        isDaily = false,
                        remainingArrowIds = state.activeArrows.map { it.id },
                        heartsRemaining = newHearts,
                        mistakesMade = newMistakes,
                        hintsUsed = state.hintsUsed,
                        moveCount = state.moveCount,
                        phaseFlipped = state.phaseFlipped,
                        keysCollected = state.keysCollected,
                        dynamicObstacles = state.activeObstacles,
                        mistakedArrowIds = nextMistaked
                    )
                )
            } else state.save
            if (!state.isDailyMode && !state.isCustomCppMode) saveManager.save(updatedSave)

            _ui.update {
                it.copy(
                    save = updatedSave,
                    blockedAnim = BlockedArrowAnim(arrowId, check.hitCellX, check.hitCellY, now),
                    mistakedArrowIds = nextMistaked,
                    heartsRemaining = newHearts,
                    lastBrokenHeartIndex = newHearts,
                    heartBreakNonce = it.heartBreakNonce + 1,
                    mistakesMade = newMistakes,
                    comboCount = 0,
                    inspectedObstacle = null,
                    isOutOfHearts = outOfHearts
                )
            }
        }
    }

    fun pruneFinishedAnimations(nowMs: Long) {
        _ui.update { st ->
            val keptExiting = st.exitingArrows.filter { nowMs - it.startTimeMs < 760L }
            val keptBursts = st.bursts.filter { nowMs - it.startTimeMs < 720L }
            val keptBlocked = st.blockedAnim?.takeIf { nowMs - it.startTimeMs < 460L }
            if (keptExiting.size == st.exitingArrows.size && keptBursts.size == st.bursts.size && keptBlocked == st.blockedAnim) st
            else st.copy(exitingArrows = keptExiting, bursts = keptBursts, blockedAnim = keptBlocked)
        }
    }

    /**
     * Unlimited hints — gated strictly by watching a full YouTube video ad via MainActivity.
     * No per-match cap and no recharge cooldown.
     */
    fun triggerHint() {
        val st = _ui.value
        val level = st.currentLevel ?: return
        if (st.isPaused || st.isOutOfHearts || st.isLevelComplete) return

        val (safeDelta, reliefEvent) = ArrowEngine.ensurePlayableMove(
            st.activeArrows, st.activeObstacles, level.cols, level.rows,
            st.moveCount, st.phaseFlipped, st.keysCollected
        )
        val hintId = ArrowEngine.findHintArrowId(
            level, st.activeArrows, safeDelta.obs,
            safeDelta.moveCount, safeDelta.phaseFlipped, safeDelta.keysCollected
        ) ?: return

        val now = System.currentTimeMillis()
        val newHintsUsed = st.hintsUsed + 1
        val finalBursts = if (reliefEvent != null) {
            st.bursts + ParticleBurst(reliefEvent.x, reliefEvent.y, reliefEvent.tag, now)
        } else st.bursts

        val updatedSave = if (!st.isDailyMode && !st.isCustomCppMode) {
            st.save.copy(
                activeSession = ActiveSessionState(
                    levelId = level.id,
                    isDaily = false,
                    remainingArrowIds = st.activeArrows.map { it.id },
                    heartsRemaining = st.heartsRemaining,
                    mistakesMade = st.mistakesMade,
                    hintsUsed = newHintsUsed,
                    moveCount = safeDelta.moveCount,
                    phaseFlipped = safeDelta.phaseFlipped,
                    keysCollected = safeDelta.keysCollected,
                    dynamicObstacles = safeDelta.obs,
                    mistakedArrowIds = st.mistakedArrowIds
                )
            )
        } else st.save
        if (!st.isDailyMode && !st.isCustomCppMode) saveManager.save(updatedSave)

        sound.playHintReveal(st.save.soundEnabled)
        _ui.update {
            it.copy(
                save = updatedSave,
                activeObstacles = safeDelta.obs,
                moveCount = safeDelta.moveCount,
                phaseFlipped = safeDelta.phaseFlipped,
                keysCollected = safeDelta.keysCollected,
                bursts = finalBursts,
                hintArrowId = hintId,
                hintsUsed = newHintsUsed,
                lastHintUsedMs = now
            )
        }
    }

    fun togglePause() {
        val nextPaused = !_ui.value.isPaused
        sound.playPauseToggle(_ui.value.save.soundEnabled, paused = nextPaused)
        haptics.onUiTick(_ui.value.save.vibrationEnabled)
        _ui.update { it.copy(isPaused = nextPaused) }
    }

    fun restartCurrentLevel() {
        val st = _ui.value
        when {
            st.isDailyMode -> startDailyChallenge()
            st.isCustomCppMode -> startCustomCppSwarm(5)
            else -> startLevel(st.currentLevel?.id ?: st.save.highestUnlockedLevel)
        }
    }

    fun goToNextLevel() {
        val st = _ui.value
        val maxLv = repo?.totalLevels ?: 1000
        when {
            st.isDailyMode -> openMenu()
            st.isCustomCppMode -> startCustomCppSwarm(5)
            else -> {
                val curId = st.currentLevel?.id ?: 1
                if (curId < maxLv) startLevel(curId + 1) else openMenu()
            }
        }
    }

    fun hasNextLevel(): Boolean {
        val st = _ui.value
        if (st.isDailyMode) return false
        if (st.isCustomCppMode) return true
        return (st.currentLevel?.id ?: 1) < (repo?.totalLevels ?: 1000)
    }

    fun setTheme(theme: AppTheme) {
        val updated = _ui.value.save.copy(theme = theme)
        saveManager.save(updated)
        sound.playThemeSwitch(updated.soundEnabled)
        haptics.onUiTick(updated.vibrationEnabled)
        _ui.update { it.copy(save = updated) }
    }

    fun cycleTheme() {
        val themes = AppTheme.entries
        setTheme(themes[(themes.indexOf(_ui.value.save.theme) + 1) % themes.size])
    }

    fun setVibration(enabled: Boolean) {
        val updated = _ui.value.save.copy(vibrationEnabled = enabled)
        saveManager.save(updated)
        haptics.onUiTick(enabled)
        _ui.update { it.copy(save = updated) }
    }

    fun setSound(enabled: Boolean) {
        val updated = _ui.value.save.copy(soundEnabled = enabled)
        saveManager.save(updated)
        if (enabled) sound.playUiTap(true, bright = true)
        _ui.update { it.copy(save = updated) }
    }

    fun toggleGrid() {
        val updated = _ui.value.save.copy(showGrid = !_ui.value.save.showGrid)
        saveManager.save(updated)
        sound.playUiTap(updated.soundEnabled, bright = updated.showGrid)
        haptics.onUiTick(updated.vibrationEnabled)
        _ui.update { it.copy(save = updated) }
    }

    fun setGridOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0f, 1f)
        val updated = _ui.value.save.copy(gridOpacity = clamped)
        saveManager.save(updated)
        sound.playGridTick(updated.soundEnabled, clamped)
        _ui.update { it.copy(save = updated) }
    }

    fun persistActiveSessionIfNeeded() {
        if (!isSaveLoaded) return
        saveManager.save(_ui.value.save)
    }
}
