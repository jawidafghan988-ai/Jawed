package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.ui.ChapterSelectModal
import com.example.game.ui.CreditsModal
import com.example.game.ui.GameScreen
import com.example.game.ui.MainMenuScreen
import com.example.game.ui.SettingsModal
import com.example.game.ui.SkillsModal
import com.example.game.ui.WeaponsModal
import com.example.ui.theme.ShadowTheme

private enum class AppDestination {
  MAIN_MENU,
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
        var destination by remember { mutableStateOf(AppDestination.MAIN_MENU) }
        var showChapters by remember { mutableStateOf(false) }
        var showWeapons by remember { mutableStateOf(false) }
        var showSkills by remember { mutableStateOf(false) }
        var showSettings by remember { mutableStateOf(false) }
        var showCredits by remember { mutableStateOf(false) }
        var saveVersion by remember { mutableLongStateOf(0L) }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
          val observer = LifecycleEventObserver { _, event ->
            when (event) {
              Lifecycle.Event.ON_RESUME -> soundEngine.startAmbient()
              Lifecycle.Event.ON_PAUSE -> {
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

        val currentSave = remember(saveVersion) { gameEngine.saveData }

        when (destination) {
          AppDestination.MAIN_MENU -> {
            MainMenuScreen(
              saveData = currentSave,
              onNewGame = {
                gameEngine.startChapter(1, fromCheckpoint = false)
                destination = AppDestination.PLAYING
              },
              onContinue = {
                gameEngine.startChapter(currentSave.currentChapter, fromCheckpoint = true)
                destination = AppDestination.PLAYING
              },
              onOpenChapters = { showChapters = true },
              onOpenWeapons = { showWeapons = true },
              onOpenSkills = { showSkills = true },
              onOpenSettings = { showSettings = true },
              onOpenCredits = { showCredits = true },
            )
            if (showChapters) {
              ChapterSelectModal(
                unlockedChapters = currentSave.unlockedChapters,
                completedChapters = currentSave.completedChapters,
                onDeployChapter = { chIndex ->
                  showChapters = false
                  gameEngine.startChapter(chIndex, fromCheckpoint = false)
                  destination = AppDestination.PLAYING
                },
                onDismiss = { showChapters = false },
              )
            }
            if (showWeapons) {
              WeaponsModal(
                unlockedWeapons = currentSave.unlockedWeapons,
                equippedWeapon = currentSave.equippedWeapon,
                onEquip = { weapon ->
                  if (gameEngine.equipWeapon(weapon)) saveVersion++
                },
                onDismiss = { showWeapons = false },
              )
            }
            if (showSkills) {
              SkillsModal(
                upgrades = currentSave.upgrades,
                onPurchase = { kind ->
                  if (gameEngine.purchaseUpgrade(kind)) saveVersion++
                },
                onDismiss = { showSkills = false },
              )
            }
            if (showSettings) {
              SettingsModal(
                settings = currentSave.settings,
                onUpdate = { fn ->
                  gameEngine.updateSettings(fn)
                  saveVersion++
                },
                onDismiss = { showSettings = false },
              )
            }
            if (showCredits) {
              CreditsModal(onDismiss = { showCredits = false })
            }
          }
          AppDestination.PLAYING -> {
            GameScreen(
              engine = gameEngine,
              onExitToMenu = {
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
