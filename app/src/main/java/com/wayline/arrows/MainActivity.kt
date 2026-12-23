package com.wayline.arrows

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wayline.arrows.model.AppScreen
import com.wayline.arrows.ui.components.ObstacleCodexDialog
import com.wayline.arrows.ui.screens.*
import com.wayline.arrows.ui.theme.WaylineTheme
import com.wayline.arrows.ui.viewmodel.GameViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val ui by viewModel.ui.collectAsState()
            WaylineTheme(theme = ui.save.theme) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (ui.screen) {
                        AppScreen.SPLASH -> SplashIntroScreen(
                            isRepeatLaunch = ui.save.hasLaunchedBefore,
                            onFinished = viewModel::finishSplash
                        )
                        AppScreen.MENU -> if (ui.isLoading) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else {
                            MainMenuScreen(
                                save = ui.save,
                                totalLevels = ui.totalLevels,
                                dailyDateKey = ui.dailyDateKey,
                                nativeEngineLabel = ui.nativeEngineLabel,
                                onContinue = viewModel::continueOrPlay,
                                onOpenLevels = viewModel::openLevelSelect,
                                onStartDaily = viewModel::startDailyChallenge,
                                onStartCustomCpp = { viewModel.startCustomCppSwarm(5) },
                                onOpenCodex = viewModel::openCodex,
                                onOpenSettings = viewModel::openSettings
                            )
                        }
                        AppScreen.LEVEL_SELECT -> LevelSelectScreen(
                            save = ui.save,
                            totalLevels = ui.totalLevels,
                            onSelectLevel = viewModel::startLevel,
                            onGenerateCustomCpp = viewModel::startCustomCppSwarm,
                            onOpenCodex = viewModel::openCodex,
                            onBack = viewModel::openMenu
                        )
                        AppScreen.GAMEPLAY -> GameplayScreen(
                            ui = ui,
                            onBack = viewModel::openMenu,
                            onArrowTap = viewModel::onArrowTapped,
                            onObstacleTap = viewModel::onObstacleTapped,
                            onClearInspected = viewModel::clearInspectedObstacle,
                            onDismissUnlock = viewModel::dismissUnlockBanner,
                            onOpenCodex = viewModel::openCodex,
                            onUndo = viewModel::undoLastMove,
                            onPruneAnims = viewModel::pruneFinishedAnimations,
                            onToggleGrid = viewModel::toggleGrid,
                            onHint = viewModel::triggerHint,
                            onClearToast = viewModel::clearToast,
                            onTogglePause = viewModel::togglePause,
                            onRestart = viewModel::restartCurrentLevel,
                            onNextLevel = viewModel::goToNextLevel,
                            hasNextLevel = viewModel.hasNextLevel(),
                            onCycleTheme = viewModel::cycleTheme,
                            onOpenSettings = viewModel::openSettings
                        )
                        AppScreen.SETTINGS -> SettingsScreen(
                            save = ui.save,
                            onSelectTheme = viewModel::setTheme,
                            onToggleVibration = viewModel::setVibration,
                            onToggleSound = viewModel::setSound,
                            onBack = viewModel::openMenu
                        )
                    }

                    if (ui.showCodex) {
                        ObstacleCodexDialog(
                            highestUnlockedLevel = maxOf(ui.save.highestUnlockedLevel, ui.currentLevel?.id ?: 1),
                            onDismiss = viewModel::closeCodex
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.persistActiveSessionIfNeeded()
    }
}
