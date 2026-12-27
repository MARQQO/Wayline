package com.wayline.arrows

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import com.wayline.arrows.ui.components.LiquidTransitionOverlay
import com.wayline.arrows.ui.components.ObstacleCodexDialog
import com.wayline.arrows.ui.screens.*
import com.wayline.arrows.ui.theme.LocalWaylineColors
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
            var liquidTriggerNonce by remember { mutableIntStateOf(0) }
            var focusYoutubeLiquid by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                if (MarqqoVideoConfig.isInternetAvailable(context)) {
                    scope.launch { MarqqoVideoConfig.warmUpCache() }
                }
                availableUpdate = AppUpdateManager.checkForUpdate(context)
            }

            WaylineTheme(theme = ui.save.theme) {
                val colors = LocalWaylineColors.current
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = ui.screen,
                        transitionSpec = {
                            (fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(260)))
                                .togetherWith(fadeOut(tween(200)))
                        },
                        label = "screenTransition"
                    ) { targetScreen ->
                        when (targetScreen) {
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
                                    onContinue = {
                                        viewModel.playUiTapSound()
                                        viewModel.continueOrPlay()
                                    },
                                    onOpenLevels = {}, // Past/future level select intentionally disabled
                                    onLiquidPortalToYoutube = {
                                        if (liquidTriggerNonce == 0) {
                                            viewModel.playLiquidSplashSound()
                                            focusYoutubeLiquid = true
                                            liquidTriggerNonce = 1
                                        }
                                    },
                                    onStartDaily = {
                                        viewModel.playUiTapSound()
                                        viewModel.startDailyChallenge()
                                    },
                                    onOpenCodex = viewModel::openCodex,
                                    onOpenSettings = {
                                        focusYoutubeLiquid = false
                                        viewModel.openSettings()
                                    }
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
                                onBack = {
                                    viewModel.playUiTapSound()
                                    viewModel.openMenu()
                                },
                                onArrowTap = viewModel::onArrowTapped,
                                onObstacleTap = viewModel::onObstacleTapped,
                                onHoldPreview = viewModel::playHoldPreviewSound,
                                onClearInspected = viewModel::clearInspectedObstacle,
                                onDismissUnlock = viewModel::dismissUnlockBanner,
                                onOpenCodex = viewModel::openCodex,
                                onPruneAnims = viewModel::pruneFinishedAnimations,
                                onToggleGrid = viewModel::toggleGrid,
                                onHint = {
                                    viewModel.playUiTapSound()
                                    if (!isLoadingHintVideo) {
                                        if (!MarqqoVideoConfig.isInternetAvailable(context)) {
                                            showNoInternetDialog = true
                                        } else {
                                            isLoadingHintVideo = true
                                            scope.launch {
                                                val videoId = try {
                                                    MarqqoVideoConfig.pickWeightedRandomVideoId()
                                                } catch (_: Exception) {
                                                    "qRZSZse-zzo"
                                                }
                                                isLoadingHintVideo = false
                                                activeHintVideoId = videoId
                                            }
                                        }
                                    }
                                },
                                onClearToast = viewModel::clearToast,
                                onTogglePause = viewModel::togglePause,
                                onRestart = {
                                    viewModel.playUiTapSound()
                                    viewModel.restartCurrentLevel()
                                },
                                onNextLevel = {
                                    viewModel.playUiTapSound()
                                    viewModel.goToNextLevel()
                                },
                                onStarPop = viewModel::playStarPopSound,
                                hasNextLevel = viewModel.hasNextLevel(),
                                isLoadingHintVideo = isLoadingHintVideo,
                                onCycleTheme = viewModel::cycleTheme,
                                onOpenSettings = {
                                    focusYoutubeLiquid = false
                                    viewModel.openSettings()
                                }
                            )
                            AppScreen.SETTINGS -> SettingsScreen(
                                save = ui.save,
                                focusYoutubeLiquid = focusYoutubeLiquid,
                                onSelectTheme = viewModel::setTheme,
                                onToggleVibration = viewModel::setVibration,
                                onToggleSound = viewModel::setSound,
                                onGridOpacityChange = viewModel::setGridOpacity,
                                onUiTapSound = viewModel::playUiTapSound,
                                onLiquidArmSound = viewModel::playLiquidSplashSound,
                                onLiquidOpenYoutubeSound = viewModel::playLiquidPopSound,
                                onBack = {
                                    focusYoutubeLiquid = false
                                    viewModel.openMenu()
                                }
                            )
                        }
                    }

                    // Full-screen organic liquid wave transition from MainMenu 5-node strip -> Settings @marqqo1
                    LiquidTransitionOverlay(
                        triggerNonce = liquidTriggerNonce,
                        primaryColor = colors.primaryAction,
                        accentColor = colors.titleAccent,
                        onPeakCovered = {
                            viewModel.openSettings()
                        },
                        onFinished = {
                            liquidTriggerNonce = 0
                        }
                    )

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
