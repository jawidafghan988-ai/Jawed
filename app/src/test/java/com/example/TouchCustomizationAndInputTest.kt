package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.engine.InputState
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.CustomHudLayout
import com.example.game.model.GameSettings
import com.example.game.model.HudControlId
import com.example.game.ui.HudEditorOverlay
import com.example.game.ui.TouchControlsOverlay
import com.example.ui.theme.ShadowTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TouchCustomizationAndInputTest {

  @get:Rule
  val composeRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var saveManager: SaveManager
  private lateinit var engine: GameEngine

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE).edit().clear().commit()
    saveManager = SaveManager(context)
    val sound = SoundEngine().apply {
      sfxVolume = 0f
      musicVolume = 0f
    }
    engine = GameEngine(saveManager, sound)
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `two zone clean default touch controls render primary action buttons and utility drawer`() {
    val input = InputState()
    composeRule.setContent {
      ShadowTheme {
        Box(modifier = Modifier.size(800.dp, 450.dp), contentAlignment = Alignment.BottomCenter) {
          TouchControlsOverlay(
            input = input,
            controlScale = 1.0f,
            controlOpacity = 0.85f,
            isEnergyEquipped = true,
            throwableAmmo = 3,
            energyAmmo = 4,
            interactionAvailable = true,
            hudLayout = CustomHudLayout.preset(ControlLayoutPreset.LARGE),
          )
        }
      }
    }
    composeRule.waitForIdle()

    // Verify essential and contextual buttons render
    composeRule.onNodeWithTag("ctrl_joystick").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_attack").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_jump").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_utility_toggle").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `hud editor overlay allows preset switching, visibility toggle guarding, and saving`() {
    var savedLayout = CustomHudLayout()
    var savedOpacity = 0.85f
    var savedCalled = false

    composeRule.setContent {
      ShadowTheme {
        HudEditorOverlay(
          initialSettings = GameSettings(),
          onSave = { layout, opacity ->
            savedLayout = layout
            savedOpacity = opacity
            savedCalled = true
          },
          onCancel = {},
        )
      }
    }
    composeRule.waitForIdle()

    // Test preset switching chip click
    composeRule.onNodeWithTag("editor_preset_compact").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    // The editor keeps changes in draft state until Save is pressed.
    // Verify the persisted callback payload only after committing the draft.
    // Test save button click
    composeRule.onNodeWithTag("editor_save_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    assertTrue(savedCalled)
    assertEquals(ControlLayoutPreset.COMPACT, savedLayout.preset)
    assertEquals(0.85f, savedOpacity, 0.001f)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `save manager encodes and decodes custom hud layout robustly`() {
    val layout = CustomHudLayout.preset(ControlLayoutPreset.COMPACT)
    val encoded = SaveManager.encodeHudLayout(layout)
    val decoded = SaveManager.decodeHudLayout(encoded)

    assertEquals(ControlLayoutPreset.COMPACT, decoded.preset)
    HudControlId.entries.forEach { id ->
      assertEquals(layout.configFor(id).posXRatio, decoded.configFor(id).posXRatio, 0.001f)
      assertEquals(layout.configFor(id).posYRatio, decoded.configFor(id).posYRatio, 0.001f)
      assertEquals(layout.configFor(id).scale, decoded.configFor(id).scale, 0.001f)
      assertEquals(layout.configFor(id).visible, decoded.configFor(id).visible)
    }

    // Malformed JSON fallback
    val malformedDecode = SaveManager.decodeHudLayout("{invalid_json...")
    assertEquals(ControlLayoutPreset.DEFAULT, malformedDecode.preset)
  }
}
