package com.example

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.game.data.LevelData
import com.example.game.data.SaveManager
import com.example.game.model.Difficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.example.game.model.SaveData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class MenuAndIntroTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun pauseClock() {
    composeRule.mainClock.autoAdvance = false
  }

  private fun advanceFrames(count: Int = 3) {
    repeat(count) { composeRule.mainClock.advanceTimeByFrame() }
  }

  private fun skipIntro() {
    advanceFrames()
    composeRule.onNodeWithTag("cinematic_intro_skip_button").assertIsDisplayed().performClick()
    advanceFrames()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `cinematic intro reveals game title, Jawed and Bamik Company branding, then fades cleanly into main menu`() {
    advanceFrames(2)
    composeRule.onNodeWithTag("cinematic_intro_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("cinematic_intro_skip_button").assertIsDisplayed()

    // Advance ~1.1s (68 frames @ 16ms) -> Scene 2 title reveal
    advanceFrames(68)
    composeRule.onNodeWithTag("cinematic_intro_title").assertIsDisplayed()
    composeRule.onNodeWithText("SHADOW").assertIsDisplayed()
    composeRule.onNodeWithText("THE LAST RUN").assertIsDisplayed()

    // Advance ~2.2s further (~3.3s total) -> Scene 3 Jawed & Bamik Company branding
    advanceFrames(140)
    composeRule.onNodeWithTag("cinematic_intro_credits").assertIsDisplayed()
    composeRule.onNodeWithText("CREATED BY").assertIsDisplayed()
    composeRule.onNodeWithText("JAWED").assertIsDisplayed()
    composeRule.onNodeWithText("A BAMIK COMPANY PRODUCTION").assertIsDisplayed()

    // Advance past 5.1s -> Scene 4 transitions smoothly into Main Menu
    advanceFrames(140)
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()
    composeRule.onAllNodesWithTag("cinematic_intro_screen").assertCountEquals(0)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `intro pauses on lifecycle ON_PAUSE and never replays when navigating back from subscreens or gameplay`() {
    advanceFrames(4)
    composeRule.onNodeWithTag("cinematic_intro_screen").assertIsDisplayed()

    // Move lifecycle to STARTED (triggers ON_PAUSE), advance frames -> intro remains paused before title
    composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
    advanceFrames(80)

    // Resume lifecycle -> intro has NOT skipped ahead to Scene 2 while paused
    composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    advanceFrames(2)
    composeRule.onNodeWithTag("cinematic_intro_screen").assertIsDisplayed()
    composeRule.onAllNodesWithTag("cinematic_intro_title").assertCountEquals(0)

    composeRule.onNodeWithTag("cinematic_intro_skip_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()

    // Visit Settings & Credits & Chapters -> Back never replays intro
    composeRule.onNodeWithTag("menu_settings_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("subscreen_back_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()
    composeRule.onAllNodesWithTag("cinematic_intro_screen").assertCountEquals(0)

    composeRule.onNodeWithTag("menu_credits_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("credits_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("subscreen_back_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()

    // Start New Game -> Pause -> Exit to Main Menu never replays intro
    composeRule.onNodeWithTag("menu_new_game_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("intro_skip_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("hud_pause_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("pause_main_menu_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()
    composeRule.onAllNodesWithTag("cinematic_intro_screen").assertCountEquals(0)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `main menu continue disabled initially, enables after run, and exit confirmation closes cleanly`() {
    skipIntro()

    // Continue disabled when no active run exists
    composeRule.onNodeWithTag("menu_continue_button").assertIsDisplayed().assertIsNotEnabled()
    composeRule.onNodeWithTag("menu_new_game_button").assertIsDisplayed().assertIsEnabled()

    // Verify all primary and secondary menu buttons meet 48dp accessible height
    val density = composeRule.density.density
    listOf(
      "menu_continue_button",
      "menu_new_game_button",
      "menu_chapters_button",
      "menu_settings_button",
      "menu_weapons_button",
      "menu_skills_button",
      "menu_credits_button",
      "menu_exit_button",
    ).forEach { tag ->
      val bounds = composeRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
      assertTrue("$tag height must be >= 48dp", (bounds.height / density) >= 47.5f)
    }

    // Start run and return -> Continue is now enabled
    composeRule.onNodeWithTag("menu_new_game_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("intro_skip_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("hud_pause_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("pause_main_menu_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("menu_continue_button").assertIsDisplayed().assertIsEnabled()

    // Exit confirmation dialog flow: Cancel keeps app open, Confirm finishes Activity
    composeRule.onNodeWithTag("menu_exit_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("exit_confirm_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("exit_cancel_button").performClick()
    advanceFrames()
    composeRule.onAllNodesWithTag("exit_confirm_dialog").assertCountEquals(0)
    composeRule.activityRule.scenario.onActivity { assertFalse(it.isFinishing) }

    // System back on Main Menu also prompts Exit confirmation cleanly
    composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    advanceFrames()
    composeRule.onNodeWithTag("exit_confirm_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("exit_confirm_button").performClick()
    advanceFrames()
    composeRule.activityRule.scenario.onActivity { assertTrue(it.isFinishing) }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `credits screen renders required Jawed and Bamik Company branding and returns cleanly on back`() {
    skipIntro()
    composeRule.onNodeWithTag("menu_credits_button").performClick()
    advanceFrames()

    composeRule.onNodeWithTag("credits_screen").assertIsDisplayed()
    composeRule.onNodeWithText("SHADOW: THE LAST RUN").assertIsDisplayed()
    composeRule.onNodeWithText("JAWED").assertIsDisplayed()
    composeRule.onNodeWithText("A BAMIK COMPANY PRODUCTION").assertIsDisplayed()
    composeRule.onNodeWithText("Developed by Jawed  •  Bamik Company").assertIsDisplayed()

    composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    advanceFrames()
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `chapter select enforces locked vs unlocked chapters across all 8 chapters`() {
    skipIntro()
    composeRule.onNodeWithTag("menu_chapters_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("chapter_select_screen").assertIsDisplayed()

    // Chapter 1 unlocked and deployable; Chapters 2..8 locked cleanly on fresh save
    composeRule.onNodeWithTag("chapter_1_play_button").assertIsDisplayed().assertIsEnabled()
    composeRule.onNodeWithTag("chapter_2_locked_badge").assertIsDisplayed()
    composeRule.onAllNodesWithTag("chapter_2_play_button").assertCountEquals(0)

    composeRule.onNodeWithTag("chapter_list").performScrollToIndex(7)
    advanceFrames()
    composeRule.onNodeWithTag("chapter_8_locked_badge").assertIsDisplayed()
    composeRule.onAllNodesWithTag("chapter_8_play_button").assertCountEquals(0)

    composeRule.onNodeWithTag("chapter_list").performScrollToIndex(0)
    advanceFrames()
    composeRule.onNodeWithTag("chapter_1_play_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("intro_skip_button").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `settings changes persist across navigation and reset restores defaults cleanly`() {
    skipIntro()
    composeRule.onNodeWithTag("menu_settings_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

    composeRule.onNodeWithTag("setting_difficulty_hard").performClick()
    composeRule.onNodeWithTag("setting_graphics_low").performClick()
    composeRule.onNodeWithTag("toggle_combat_assist").performClick()
    composeRule.onNodeWithTag("toggle_physics_debug").performClick()
    advanceFrames()

    // Back preserves changes
    composeRule.onNodeWithTag("subscreen_back_button").performClick()
    advanceFrames()
    val saved = SaveManager(ApplicationProvider.getApplicationContext()).load()
    assertEquals(Difficulty.HARD, saved.settings.difficulty)
    assertEquals(GraphicsQuality.LOW, saved.settings.graphicsQuality)
    assertTrue(saved.settings.combatAssist)
    assertTrue(saved.settings.debugPhysicsOverlay)

    // Re-open Settings -> Reset restores defaults cleanly
    composeRule.onNodeWithTag("menu_settings_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("settings_reset_button").performClick()
    advanceFrames()
    val reset = SaveManager(ApplicationProvider.getApplicationContext()).load()
    assertEquals(GameSettings(), reset.settings)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
  fun `compact landscape renders redesigned menu and skills screen without overlap`() {
    skipIntro()
    composeRule.onNodeWithTag("main_menu_screen").assertIsDisplayed()
    val continueBounds = composeRule.onNodeWithTag("menu_continue_button").fetchSemanticsNode().boundsInRoot
    val newGameBounds = composeRule.onNodeWithTag("menu_new_game_button").fetchSemanticsNode().boundsInRoot
    assertTrue("Continue and New Game must not horizontally overlap", continueBounds.right <= newGameBounds.left + 1f)

    composeRule.onNodeWithTag("menu_skills_button").performClick()
    advanceFrames()
    composeRule.onNodeWithTag("skills_screen").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36])
  fun `save manager recovers gracefully from corrupted, out-of-range, and NaN preferences`() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val prefs = ctx.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE)
    prefs
      .edit()
      .clear()
      .putInt("version", 3)
      .putInt("current_chapter", 99)
      .putStringSet("unlocked_chapters", setOf("0", "3", "bad", "99"))
      .putString("equipped_weapon", "UNKNOWN_WEAPON")
      .putString("difficulty", "INVALID_DIFF")
      .putFloat("master_vol", Float.NaN)
      .putFloat("cam_distance", 9.9f)
      .putFloat("ctrl_sens", -3.0f)
      .putInt("upg_tokens", -5)
      .commit()

    val loaded = SaveManager(ctx).load()
    assertEquals(LevelData.chapters.size, loaded.currentChapter)
    assertTrue(1 in loaded.unlockedChapters)
    assertTrue(3 in loaded.unlockedChapters)
    assertFalse(99 in loaded.unlockedChapters)
    assertEquals(Difficulty.NORMAL, loaded.settings.difficulty)
    assertEquals(1.0f, loaded.settings.masterVolume, 0.001f)
    assertEquals(1.28f, loaded.settings.cameraDistance, 0.001f)
    assertEquals(0.6f, loaded.settings.controlSensitivity, 0.001f)
    assertEquals(0, loaded.upgrades.tokens)

    // Write valid data and ensure round-trip save & load works
    val manager = SaveManager(ctx)
    val custom =
      SaveData(
        hasActiveRun = true,
        currentChapter = 2,
        unlockedChapters = setOf(1, 2),
        settings = GameSettings(difficulty = Difficulty.HARD, controlSensitivity = 1.35f, combatAssist = true),
      )
    manager.save(custom)
    val reloaded = manager.load()
    assertTrue(reloaded.hasActiveRun)
    assertEquals(2, reloaded.currentChapter)
    assertEquals(Difficulty.HARD, reloaded.settings.difficulty)
    assertEquals(1.35f, reloaded.settings.controlSensitivity, 0.001f)
    assertTrue(reloaded.settings.combatAssist)
  }
}
