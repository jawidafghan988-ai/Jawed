package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.game.audio.SfxType
import com.example.game.audio.SoundEngine
import com.example.game.data.LevelData
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.renderer.GameTextureLibrary
import com.example.game.ui.ChapterSelectScreen
import com.example.game.ui.CinematicIntroScreen
import com.example.game.ui.CreditsScreen
import com.example.game.ui.ExitConfirmModal
import com.example.game.ui.GameScreen
import com.example.game.ui.MainMenuScreen
import com.example.game.ui.SettingsScreen
import com.example.game.ui.SkillsScreen
import com.example.game.ui.WeaponsScreen
import com.example.ui.theme.ShadowTheme

private enum class AppDestination {
  INTRO,
  MAIN_MENU,
  CHAPTER_SELECT,
  WEAPONS,
  SKILLS,
  SETTINGS,
  CREDITS,
  PLAYING,
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val insetsController = WindowCompat.getInsetsController(window, window.decorView)
    insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    insetsController.hide(WindowInsetsCompat.Type.systemBars())

    val saveManager = SaveManager(applicationContext)
    val soundEngine = SoundEngine()
    val gameEngine = GameEngine(saveManager, soundEngine)

    setContent {
      ShadowTheme {
        val gameTextures = remember { GameTextureLibrary.load(resources) }
        var hasPlayedIntro by rememberSaveable { mutableStateOf(false) }
        var destination by rememberSaveable {
          mutableStateOf(if (hasPlayedIntro) AppDestination.MAIN_MENU else AppDestination.INTRO)
        }
        var showExitDialog by remember { mutableStateOf(false) }
        var isAppPaused by remember { mutableStateOf(false) }
        var saveVersion by remember { mutableLongStateOf(0L) }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
          val observer = LifecycleEventObserver { _, event ->
            when (event) {
              Lifecycle.Event.ON_RESUME -> {
                isAppPaused = false
                gameEngine.applyAudioFromSettings()
                soundEngine.startAmbient()
              }
              Lifecycle.Event.ON_PAUSE -> {
                isAppPaused = true
                gameEngine.input.resetAll()
                if (destination == AppDestination.PLAYING) gameEngine.isPaused = true
                soundEngine.stopAmbient()
              }
              else -> {}
            }
          }
          lifecycleOwner.lifecycle.addObserver(observer)
          onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            gameEngine.input.resetAll()
            soundEngine.stopAmbient()
          }
        }

        // Prevent residual gameplay touch/key inputs whenever outside active gameplay
        LaunchedEffect(destination) {
          if (destination != AppDestination.PLAYING) {
            gameEngine.input.resetAll()
            gameEngine.isPaused = true
          }
        }

        val currentSave = remember(saveVersion) { gameEngine.saveData }

        fun navigateTo(target: AppDestination) {
          if (destination == target) return
          if (target != AppDestination.INTRO) {
            hasPlayedIntro = true
          }
          showExitDialog = false
          soundEngine.play(SfxType.UI_CLICK)
          destination = target
        }

        fun launchGameplay(chapterIndex: Int, fromCheckpoint: Boolean) {
          if (destination == AppDestination.PLAYING) return
          val clampedIdx = chapterIndex.coerceIn(1, LevelData.chapters.size)
          val save = gameEngine.saveData
          val isUnlocked =
            clampedIdx == 1 ||
              clampedIdx in save.unlockedChapters ||
              clampedIdx in save.completedChapters
          if (!isUnlocked) return
          hasPlayedIntro = true
          showExitDialog = false
          soundEngine.play(SfxType.UI_CLICK)
          gameEngine.startChapter(clampedIdx, fromCheckpoint = fromCheckpoint)
          saveVersion++
          destination = AppDestination.PLAYING
        }

        // Unified back navigation across Intro, Main Menu, Exit dialog, and Menu Sub-Screens
        BackHandler(enabled = destination != AppDestination.PLAYING) {
          Snapshot.withMutableSnapshot {
            when (destination) {
              AppDestination.INTRO -> {
                soundEngine.play(SfxType.UI_CLICK)
                hasPlayedIntro = true
                destination = AppDestination.MAIN_MENU
              }
              AppDestination.MAIN_MENU -> {
                soundEngine.play(SfxType.UI_CLICK)
                showExitDialog = !showExitDialog
              }
              AppDestination.CHAPTER_SELECT,
              AppDestination.WEAPONS,
              AppDestination.SKILLS,
              AppDestination.SETTINGS,
              AppDestination.CREDITS -> navigateTo(AppDestination.MAIN_MENU)
              AppDestination.PLAYING -> {}
            }
          }
          Snapshot.sendApplyNotifications()
        }

        when (destination) {
          AppDestination.INTRO -> {
            CinematicIntroScreen(
              isPaused = isAppPaused,
              onSkipClickSound = { soundEngine.play(SfxType.UI_CLICK) },
              onFinished = {
                hasPlayedIntro = true
                destination = AppDestination.MAIN_MENU
              },
            )
          }

          AppDestination.MAIN_MENU -> {
            MainMenuScreen(
              saveData = currentSave,
              textureLibrary = gameTextures,
              onNewGame = { launchGameplay(1, fromCheckpoint = false) },
              onContinue = {
                if (currentSave.hasActiveRun) {
                  launchGameplay(currentSave.currentChapter, fromCheckpoint = true)
                }
              },
              onOpenChapters = { navigateTo(AppDestination.CHAPTER_SELECT) },
              onOpenWeapons = { navigateTo(AppDestination.WEAPONS) },
              onOpenSkills = { navigateTo(AppDestination.SKILLS) },
              onOpenSettings = { navigateTo(AppDestination.SETTINGS) },
              onOpenCredits = { navigateTo(AppDestination.CREDITS) },
              onRequestExit = {
                soundEngine.play(SfxType.UI_CLICK)
                showExitDialog = true
              },
            )
            if (showExitDialog) {
              ExitConfirmModal(
                onConfirmExit = {
                  soundEngine.stopAmbient()
                  finish()
                },
                onDismiss = {
                  soundEngine.play(SfxType.UI_CLICK)
                  showExitDialog = false
                },
              )
            }
          }

          AppDestination.CHAPTER_SELECT -> {
            ChapterSelectScreen(
              unlockedChapters = currentSave.unlockedChapters,
              completedChapters = currentSave.completedChapters,
              activeChapter = currentSave.currentChapter,
              hasActiveRun = currentSave.hasActiveRun,
              onDeployChapter = { chIndex -> launchGameplay(chIndex, fromCheckpoint = false) },
              onBack = { navigateTo(AppDestination.MAIN_MENU) },
            )
          }

          AppDestination.WEAPONS -> {
            WeaponsScreen(
              unlockedWeapons = currentSave.unlockedWeapons,
              equippedWeapon = currentSave.equippedWeapon,
              onEquip = { weapon ->
                if (gameEngine.equipWeapon(weapon)) saveVersion++
              },
              onBack = { navigateTo(AppDestination.MAIN_MENU) },
            )
          }

          AppDestination.SKILLS -> {
            SkillsScreen(
              upgrades = currentSave.upgrades,
              onPurchase = { kind ->
                if (gameEngine.purchaseUpgrade(kind)) saveVersion++
              },
              onBack = { navigateTo(AppDestination.MAIN_MENU) },
            )
          }

          AppDestination.SETTINGS -> {
            SettingsScreen(
              settings = currentSave.settings,
              onUpdate = { fn ->
                gameEngine.updateSettings(fn)
                saveVersion++
              },
              onBack = { navigateTo(AppDestination.MAIN_MENU) },
            )
          }

          AppDestination.CREDITS -> {
            CreditsScreen(
              onBack = { navigateTo(AppDestination.MAIN_MENU) },
            )
          }

          AppDestination.PLAYING -> {
            GameScreen(
              engine = gameEngine,
              textureLibrary = gameTextures,
              onExitToMenu = {
                gameEngine.input.resetAll()
                saveVersion++
                destination = AppDestination.MAIN_MENU
              },
            )
          }
        }
      }
    }
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      val insetsController = WindowCompat.getInsetsController(window, window.decorView)
      insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      insetsController.hide(WindowInsetsCompat.Type.systemBars())
    }
  }
}
