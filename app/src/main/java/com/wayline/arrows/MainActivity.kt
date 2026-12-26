package com.wayline.arrows

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.wayline.arrows.ads.MarqqoVideoConfig
import com.wayline.arrows.ads.NoInternetHintDialog
import com.wayline.arrows.ads.YoutubeRewardAdDialog
import com.wayline.arrows.model.AppScreen
import com.wayline.arrows.ui.components.ObstacleCodexDialog
import com.wayline.arrows.ui.screens.*
import com.wayline.arrows.ui.theme.WaylineTheme
import com.wayline.arrows.ui.viewmodel.GameViewModel
import com.wayline.arrows.update.AppUpdateInfo
import com.wayline.arrows.update.AppUpdateManager
import com.wayline.arrows.update.AppUpdateOverlay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val ui by viewModel.ui.collectAsState()
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var showNoInternetDialog by remember { mutableStateOf(false) }
            var activeHintVideoId by remember { mutableStateOf<String?>(null) }
            var isLoadingHintVideo by remember { mutableStateOf(false) }
            var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }

            LaunchedEffect(Unit) {
                availableUpdate = AppUpdateManager.checkForUpdate(context)
            }

            WaylineTheme(theme = ui.save.theme) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (ui.screen) {
                        AppScreen.SPLASH -> SplashIntroScreen(
                            isRepeatLaunch = ui.save.hasLaunchedBefore,
                            soundEnabled = ui.save.soundEnabled,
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
                                onContinue = viewModel::continueOrPlay,
                                onOpenLevels = viewModel::openLevelSelect,
                                onStartDaily = viewModel::startDailyChallenge,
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
                            onHint = {
                                if (!isLoadingHintVideo) {
                                    if (!MarqqoVideoConfig.isInternetAvailable(context)) {
                                        showNoInternetDialog = true
                                    } else {
                                        isLoadingHintVideo = true
                                        scope.launch {
                                            val videoId = MarqqoVideoConfig.pickWeightedRandomVideoId()
                                            isLoadingHintVideo = false
                                            activeHintVideoId = videoId
                                        }
                                    }
                                }
                            },
                            onClearToast = viewModel::clearToast,
                            onTogglePause = viewModel::togglePause,
                            onRestart = viewModel::restartCurrentLevel,
                            onNextLevel = viewModel::goToNextLevel,
                            hasNextLevel = viewModel.hasNextLevel(),
                            isLoadingHintVideo = isLoadingHintVideo,
                            onCycleTheme = viewModel::cycleTheme,
                            onOpenSettings = viewModel::openSettings
                        )
                        AppScreen.SETTINGS -> SettingsScreen(
                            save = ui.save,
                            onSelectTheme = viewModel::setTheme,
                            onToggleVibration = viewModel::setVibration,
                            onToggleSound = viewModel::setSound,
                            onGridOpacityChange = viewModel::setGridOpacity,
                            onBack = viewModel::openMenu
                        )
                    }

                    if (ui.showCodex) {
                        ObstacleCodexDialog(
                            highestUnlockedLevel = maxOf(ui.save.highestUnlockedLevel, ui.currentLevel?.id ?: 1),
                            onDismiss = viewModel::closeCodex
                        )
                    }

                    if (showNoInternetDialog) {
                        NoInternetHintDialog(onDismiss = { showNoInternetDialog = false })
                    }

                    activeHintVideoId?.let { videoId ->
                        YoutubeRewardAdDialog(
                            initialVideoId = videoId,
                            onHintUnlocked = {
                                activeHintVideoId = null
                                viewModel.triggerHint()
                            },
                            onDismissWithoutReward = {
                                activeHintVideoId = null
                            }
                        )
                    }

                    availableUpdate?.let { info ->
                        if (ui.screen != AppScreen.SPLASH || info.isFrozen) {
                            AppUpdateOverlay(
                                info = info,
                                context = context,
                                onDismissIfAllowed = {
                                    if (!info.isFrozen) availableUpdate = null
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.persistActiveSessionIfNeeded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistActiveSessionIfNeeded()
    }
}
