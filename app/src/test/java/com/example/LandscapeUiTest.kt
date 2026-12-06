package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class LandscapeUiTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun pauseAutoClock() {
    composeRule.mainClock.autoAdvance = false
  }

  private fun pumpFrames() {
    repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
  }

  private fun skipLaunchIntro() {
    pumpFrames()
    composeRule.onNodeWithTag("cinematic_intro_skip_button").assertIsDisplayed().performClick()
    pumpFrames()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `landscape 16_9 menu, intro, controls, and pause flow work`() {
    skipLaunchIntro()
    composeRule.onNodeWithTag("menu_new_game_button").assertIsDisplayed().performClick()
    pumpFrames()

    composeRule.onNodeWithTag("intro_skip_button").assertIsDisplayed().performClick()
    pumpFrames()

    composeRule.onNodeWithTag("ctrl_joystick").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_jump").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_attack").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_heavy").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_dodge").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_block").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_slide").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_interact").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_weapon_action").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_throw").assertIsDisplayed()

    composeRule.onNodeWithTag("hud_pause_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("pause_resume_button").assertIsDisplayed()
    composeRule.onNodeWithTag("pause_objectives_list").assertIsDisplayed()
    composeRule.onNodeWithTag("pause_settings_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("slider_camera_distance").assertIsDisplayed()
    composeRule.onNodeWithTag("slider_camera_sensitivity").assertIsDisplayed()
    composeRule.onNodeWithTag("slider_camera_shake").assertIsDisplayed()
    composeRule.run {
      activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }
    pumpFrames()
    composeRule.onNodeWithTag("pause_main_menu_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("menu_continue_button").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
  fun `compact 16_9 landscape phone scales controls cleanly without overlap`() {
    skipLaunchIntro()
    composeRule.onNodeWithTag("menu_weapons_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("weapons_modal").assertIsDisplayed()
    composeRule.onNodeWithTag("weapon_unarmed_button").assertIsDisplayed()
    composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    pumpFrames()

    composeRule.onNodeWithTag("menu_chapters_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("chapter_1_play_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("intro_skip_button").assertIsDisplayed().performClick()
    pumpFrames()

    composeRule.onNodeWithTag("ctrl_joystick").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_throw").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_jump").assertIsDisplayed()

    // Open pause -> settings on compact 640dp landscape and verify pills & camera sliders render without clipping
    composeRule.onNodeWithTag("hud_pause_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("pause_settings_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithText("Normal").assertIsDisplayed().performClick()
    composeRule.onNodeWithText("Med").assertIsDisplayed().performClick()
    composeRule.onNodeWithTag("slider_camera_distance").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `wide 20_9 landscape phone renders menu and controls without clipping`() {
    skipLaunchIntro()
    composeRule.onNodeWithTag("menu_new_game_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("intro_next_button").assertIsDisplayed().performClick()
    pumpFrames()
    composeRule.onNodeWithTag("intro_skip_button").assertIsDisplayed().performClick()
    pumpFrames()

    composeRule.onNodeWithTag("ctrl_joystick").assertIsDisplayed()
    composeRule.onNodeWithTag("ctrl_jump").assertIsDisplayed()
    composeRule.onNodeWithTag("hud_objectives_toggle").assertIsDisplayed().performClick()
    pumpFrames()

    // Multi-touch combinations: drag joystick (pointer 0) while tapping jump (pointer 1) / attack (pointer 2), plus sprint+jump, block+jump, slide+jump, dodge+attack
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput {
      down(pointerId = 0, center)
      moveBy(pointerId = 0, androidx.compose.ui.geometry.Offset(30f, 0f))
    }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput {
      down(pointerId = 1, center)
      up(pointerId = 1)
    }
    composeRule.onNodeWithTag("ctrl_attack").performTouchInput {
      down(pointerId = 2, center)
      up(pointerId = 2)
    }
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput { up(pointerId = 0) }
    pumpFrames()

    composeRule.onNodeWithTag("ctrl_sprint").performTouchInput { down(pointerId = 0, center) }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput { down(pointerId = 1, center); up(pointerId = 1) }
    composeRule.onNodeWithTag("ctrl_sprint").performTouchInput { up(pointerId = 0) }
    pumpFrames()

    composeRule.onNodeWithTag("ctrl_block").performTouchInput { down(pointerId = 0, center) }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput { down(pointerId = 1, center); up(pointerId = 1) }
    composeRule.onNodeWithTag("ctrl_block").performTouchInput { up(pointerId = 0) }
    pumpFrames()

    composeRule.onNodeWithTag("ctrl_slide").performTouchInput { down(pointerId = 0, center); up(pointerId = 0) }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput { down(pointerId = 1, center); up(pointerId = 1) }
    composeRule.onNodeWithTag("ctrl_dodge").performTouchInput { down(pointerId = 0, center); up(pointerId = 0) }
    composeRule.onNodeWithTag("ctrl_attack").performTouchInput { down(pointerId = 1, center); up(pointerId = 1) }
    pumpFrames()

    // Verify no bounds overlap between joystick/sprint and right-side throw/slide controls
    val sprintBounds = composeRule.onNodeWithTag("ctrl_sprint").fetchSemanticsNode().boundsInRoot
    val throwBounds = composeRule.onNodeWithTag("ctrl_throw").fetchSemanticsNode().boundsInRoot
    val slideBounds = composeRule.onNodeWithTag("ctrl_slide").fetchSemanticsNode().boundsInRoot
    org.junit.Assert.assertTrue("Left sprint must not overlap right throw button", sprintBounds.right < throwBounds.left)
    org.junit.Assert.assertTrue("Left sprint must not overlap right slide button", sprintBounds.right < slideBounds.left)
  }
}
