package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.camera.CameraConfig
import com.example.game.data.LevelData
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.engine.InputState
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.model.SaveData
import com.example.game.model.WeaponType
import com.example.game.physics.PhysicsConfig
import com.example.game.renderer.WorldRenderer
import com.example.game.ui.GameScreen
import com.example.game.ui.TouchControlsOverlay
import com.example.ui.theme.ShadowTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage5CameraInputIntegrationTest {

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
    engine.setRandomSeed(1337L)
  }

  private fun clearToArena(minX: Float = -3f, maxX: Float = 95f) {
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.platforms.add(Platform("arena", x = minX - 1f, y = 0f, width = (maxX - minX) + 2f, height = 12f, kind = PlatformKind.ROOFTOP))
    engine.minX = minX
    engine.maxX = maxX
    engine.px = (minX + maxX) * 0.5f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.playerState = PlayerState.IDLE
    engine.camera.setViewportAspectRatio(16f / 9f)
    engine.camera.snapTo(engine.px, engine.py, engine.facingRight, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  // ==================== CAMERA TESTS (STAGE 5) ====================

  @Test
  fun `camera tracks ladder climb and ledge grab smoothly without vertical deadzone delay`() {
    clearToArena()
    val startCamY = engine.camY
    engine.grounded = false
    engine.playerState = PlayerState.CLIMBING
    // Climb 0.60m total (< 0.72m airborne DEAD_ZONE_UP_Y): normal airborne would stay flat at startCamY,
    // whereas CLIMBING bypasses the deadzone and lifts camera smoothly right away.
    repeat(35) { i ->
      engine.py = ((i + 1) / 35f) * 0.60f
      engine.camera.update(
        dt = PhysicsConfig.FIXED_DT,
        px = engine.px,
        py = engine.py,
        vx = 0f,
        vy = 2.0f,
        facingRight = true,
        grounded = false,
        playerState = PlayerState.CLIMBING,
        enemies = emptyList(),
        minX = engine.minX,
        maxX = engine.maxX,
        deathY = engine.deathY,
        settings = engine.saveData.settings,
      )
    }
    assertTrue("Climbing ladder inside airborne deadzone should lift camera immediately (${engine.camY} > $startCamY + 0.40f)", engine.camY > startCamY + 0.40f)
  }

  @Test
  fun `camera handles narrow arena smaller than viewport width without void or NaN`() {
    clearToArena(minX = 0f, maxX = 8f)
    engine.camera.setViewportAspectRatio(21f / 9f)
    engine.camera.snapTo(1f, 0f, false, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)
    assertTrue(engine.camX.isFinite() && engine.camY.isFinite())

    // Move across narrow room from left wall to right wall
    engine.px = 0.5f
    stepFixed(20)
    val leftCam = engine.camX
    engine.px = 7.5f
    engine.facingRight = true
    stepFixed(20)
    val rightCam = engine.camX

    // Camera should remain calmly near world center (~4.0m) because full 9.6m room fits inside 21:9 span
    assertEquals("Narrow arena camera should center stably without void panning", 4.0f, leftCam, 0.5f)
    assertEquals("Narrow arena camera should stay centered on opposite wall", 4.0f, rightCam, 0.5f)
  }

  @Test
  fun `camera preserves forward sightline during hit knockback and sprint past enemies`() {
    clearToArena()
    val preHitCamX = engine.camX
    // Hit knockback pushing backward while still facing right
    engine.facingRight = true
    engine.playerState = PlayerState.HIT_REACTION
    engine.vx = -5.5f
    repeat(10) {
      engine.camera.update(
        dt = PhysicsConfig.FIXED_DT,
        px = engine.px,
        py = 0.2f,
        vx = -5.5f,
        vy = 1.0f,
        facingRight = true,
        grounded = false,
        playerState = PlayerState.HIT_REACTION,
        enemies = emptyList(),
        minX = engine.minX,
        maxX = engine.maxX,
        deathY = engine.deathY,
        settings = engine.saveData.settings,
      )
    }
    // Look-ahead must not flip strongly left behind player during backward hitstun
    assertTrue("Knockback must keep camera ahead of facing direction (${engine.camX} >= ${engine.px - 0.5f})", engine.camX >= engine.px - 0.5f)

    // Sprint forward past a trailing enemy behind player: camera keeps strong forward look-ahead
    engine.camera.snapTo(30f, 0f, true, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)
    val trailing = Enemy("trail", EnemyType.BASIC_FIGHTER, x = 23f, y = 0f, patrolMinX = 20f, patrolMaxX = 35f).apply {
      aiState = EnemyAIState.CHASE
    }
    engine.enemies.add(trailing)
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    engine.px = 30f
    stepFixed(60)
    val leadDuringSprintAway = engine.camX - engine.px
    assertTrue("Sprinting away from trailing enemy must keep strong forward lead ($leadDuringSprintAway)", leadDuringSprintAway > 1.2f)
  }

  @Test
  fun `camera vertical framing resets accurately on shallow platform landing and handles large timeSec cleanly`() {
    clearToArena()
    val startCamY = engine.camY
    // Simulate jump apex then landing onto a small 0.16m step
    engine.camera.update(
      dt = PhysicsConfig.FIXED_DT,
      px = engine.px,
      py = 1.2f,
      vx = 0f,
      vy = 0.5f,
      facingRight = true,
      grounded = false,
      playerState = PlayerState.RISING,
      enemies = emptyList(),
      minX = engine.minX,
      maxX = engine.maxX,
      deathY = engine.deathY,
      settings = engine.saveData.settings,
    )
    repeat(35) {
      engine.camera.update(
        dt = PhysicsConfig.FIXED_DT,
        px = engine.px,
        py = 0.16f,
        vx = 0f,
        vy = 0f,
        facingRight = true,
        grounded = true,
        playerState = PlayerState.IDLE,
        enemies = emptyList(),
        minX = engine.minX,
        maxX = engine.maxX,
        deathY = engine.deathY,
        settings = engine.saveData.settings,
      )
    }
    assertEquals("Landing on shallow step should settle precisely near targetY", startCamY + 0.16f, engine.camY, 0.08f)

    // Large timeSec (e.g., long uptime) still produces finite non-degenerate shake offsets
    engine.camera.addShake(0.8f, engine.saveData.settings)
    engine.camera.updateVisualShakeOffsetPx(timeSec = 5_000_000f, pixelsPerMeter = 150f, isPaused = false)
    assertTrue(engine.camera.shakeOffsetPxX.isFinite() && engine.camera.shakeOffsetPxY.isFinite())
  }

  // ==================== TOUCH CONTROLS & MULTI-TOUCH TESTS ====================

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `virtual joystick deadzone suppresses micro-tremor, normalizes edge drag, and resets on cancel or lift`() {
    val input = InputState()
    composeRule.setContent {
      ShadowTheme {
        Box(modifier = Modifier.size(800.dp, 450.dp), contentAlignment = Alignment.BottomCenter) {
          TouchControlsOverlay(
            input = input,
            controlScale = 1.0f,
            controlOpacity = 1.0f,
            isEnergyEquipped = false,
            throwableAmmo = 3,
          )
        }
      }
    }
    composeRule.waitForIdle()

    // Micro-touch inside 9% dead zone near center must emit exact 0
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput {
      down(pointerId = 0, center)
      moveBy(pointerId = 0, Offset(1.5f, 1.0f))
    }
    composeRule.waitForIdle()
    assertEquals("Micro movement inside deadzone must emit 0 X", 0f, input.joystickX, 0.0001f)
    assertEquals("Micro movement inside deadzone must emit 0 Y", 0f, input.joystickY, 0.0001f)

    // Drag outside joystick outer radius must normalize smoothly clamped to +1.0f without losing lock
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput {
      moveBy(pointerId = 0, Offset(220f, 0f))
    }
    composeRule.waitForIdle()
    assertEquals("Outside horizontal drag should clamp cleanly to +1.0", 1.0f, input.joystickX, 0.02f)

    // System cancel clears active joystick axis cleanly
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput { cancel() }
    composeRule.waitForIdle()
    assertEquals("Cancel must zero joystickX", 0f, input.joystickX, 0.0001f)
    assertEquals("Cancel must zero joystickY", 0f, input.joystickY, 0.0001f)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `multi-touch keeps independent pointers across simultaneous hold, tap, and single-pointer cancel`() {
    val input = InputState()
    composeRule.setContent {
      ShadowTheme {
        Box(modifier = Modifier.size(800.dp, 450.dp), contentAlignment = Alignment.BottomCenter) {
          TouchControlsOverlay(
            input = input,
            controlScale = 1.0f,
            controlOpacity = 1.0f,
            isEnergyEquipped = true,
            throwableAmmo = 3,
          )
        }
      }
    }
    composeRule.waitForIdle()

    // Simultaneous 4-finger input: joystick (p0) + sprint (p1) + jump (p2) + light attack tap (p3)
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput {
      down(pointerId = 0, center)
      moveBy(pointerId = 0, Offset(45f, 0f))
    }
    composeRule.onNodeWithTag("ctrl_utility_toggle").assertIsDisplayed().performTouchInput {
      down(pointerId = 11, center)
      up(pointerId = 11)
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("ctrl_sprint").performTouchInput { down(pointerId = 1, center) }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput { down(pointerId = 2, center) }
    composeRule.onNodeWithTag("ctrl_attack").performTouchInput { down(pointerId = 3, center); up(pointerId = 3) }
    composeRule.waitForIdle()

    assertTrue("Joystick right should be active", input.joystickX > 0.5f)
    assertTrue("Sprint should remain held alongside joystick", input.sprint)
    assertTrue("Jump should remain held alongside sprint & joystick", input.jumpHeld)
    assertTrue("Light attack tap should trigger while moving and jumping", input.lightAttackPressed)

    // Release sprint pointer ONLY (up) -> joystick and jump must stay active!
    composeRule.onNodeWithTag("ctrl_sprint").performTouchInput { up(pointerId = 1) }
    composeRule.waitForIdle()
    assertFalse("Sprint release must release sprint", input.sprint)
    assertTrue("Joystick must remain active after sprint release", input.joystickX > 0.5f)
    assertTrue("Jump must remain held after sprint release", input.jumpHeld)

    // Second stray finger touching joystick edge & lifting does NOT hijack or clear active pointer 0
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput {
      down(pointerId = 12, center + Offset(-20f, 0f))
      up(pointerId = 12)
    }
    composeRule.waitForIdle()
    assertTrue("Stray second finger on joystick must not reset tracked pointer 0", input.joystickX > 0.5f)

    // Hold block + trigger dodge, heavy, slide, interact, weapon action, throwable
    input.clearTransientEdges()
    composeRule.onNodeWithTag("ctrl_block").performTouchInput { down(pointerId = 4, center) }
    composeRule.onNodeWithTag("ctrl_dodge").performTouchInput { down(pointerId = 5, center); up(pointerId = 5) }
    composeRule.onNodeWithTag("ctrl_heavy").performTouchInput { down(pointerId = 6, center); up(pointerId = 6) }
    composeRule.onNodeWithTag("ctrl_slide").performTouchInput { down(pointerId = 7, center); up(pointerId = 7) }
    composeRule.onNodeWithTag("ctrl_interact").performTouchInput { down(pointerId = 8, center); up(pointerId = 8) }
    composeRule.onNodeWithTag("ctrl_weapon_action").performTouchInput { down(pointerId = 9, center); up(pointerId = 9) }
    composeRule.onNodeWithTag("ctrl_throw").performTouchInput { down(pointerId = 10, center); up(pointerId = 10) }
    composeRule.waitForIdle()

    assertTrue(input.blockHeld)
    assertTrue(input.blockJustPressed)
    assertTrue(input.dodgePressed)
    assertTrue(input.heavyAttackPressed)
    assertTrue(input.parkourPressed)
    assertTrue(input.interactPressed)
    assertTrue(input.weaponActionPressed)
    assertTrue(input.throwPressed)

    // Release remaining held buttons
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput { up(pointerId = 0) }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput { up(pointerId = 2) }
    composeRule.onNodeWithTag("ctrl_block").performTouchInput { up(pointerId = 4) }
    composeRule.waitForIdle()
    assertEquals(0f, input.joystickX, 0.0001f)
    assertFalse(input.jumpHeld)
    assertFalse(input.blockHeld)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `removing touch controls on pause or death cleanly resets all held inputs`() {
    val input = InputState()
    var showControls by mutableStateOf(true)
    composeRule.setContent {
      ShadowTheme {
        Box(modifier = Modifier.size(800.dp, 450.dp), contentAlignment = Alignment.BottomCenter) {
          if (showControls) {
            TouchControlsOverlay(
              input = input,
              controlScale = 1.0f,
              controlOpacity = 1.0f,
              isEnergyEquipped = false,
              hudLayout = com.example.game.model.CustomHudLayout.preset(com.example.game.model.ControlLayoutPreset.LARGE),
            )
          }
        }
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput {
      down(pointerId = 0, center)
      moveBy(pointerId = 0, Offset(50f, 0f))
    }
    composeRule.onNodeWithTag("ctrl_sprint").performTouchInput { down(pointerId = 1, center) }
    composeRule.onNodeWithTag("ctrl_block").performTouchInput { down(pointerId = 2, center) }
    composeRule.onNodeWithTag("ctrl_jump").performTouchInput { down(pointerId = 3, center) }
    composeRule.waitForIdle()
    assertTrue(input.joystickX > 0.5f && input.sprint && input.blockHeld && input.jumpHeld)

    // Simulate Pause/Death removing overlay mid-hold
    showControls = false
    composeRule.waitForIdle()
    assertEquals("Disposing controls must zero joystickX", 0f, input.joystickX, 0.0001f)
    assertEquals("Disposing controls must zero joystickY", 0f, input.joystickY, 0.0001f)
    assertFalse("Disposing controls must release sprint", input.sprint)
    assertFalse("Disposing controls must release block", input.blockHeld)
    assertFalse("Disposing controls must release jump", input.jumpHeld)
  }

  // ==================== LANDSCAPE HUD & RESPONSIVE VIEWPORTS ====================

  @Test
  @Config(sdk = [36], qualifiers = "w800dp-h450dp-land")
  fun `touch controls satisfy 48dp accessibility target and non-overlap across multiple landscape sizes`() {
    val sizes = listOf(640 to 360, 800 to 450, 915 to 412, 1280 to 800)
    var currentSize by mutableStateOf(sizes.first())
    val input = InputState()

    composeRule.setContent {
      ShadowTheme {
        Box(modifier = Modifier.size(currentSize.first.dp, currentSize.second.dp), contentAlignment = Alignment.BottomCenter) {
          TouchControlsOverlay(
            input = input,
            controlScale = 1.0f,
            controlOpacity = 0.85f,
            isEnergyEquipped = true,
            throwableAmmo = 3,
            hudLayout = com.example.game.model.CustomHudLayout.preset(com.example.game.model.ControlLayoutPreset.LARGE),
          )
        }
      }
    }

    composeRule.waitForIdle()

    // Open the Utility Pod so controls intentionally hidden by the LARGE preset
    // are measured in their expanded, user-accessible state.
    composeRule.onNodeWithTag("ctrl_utility_toggle").assertIsDisplayed().performClick()
    composeRule.waitForIdle()

    val buttonTags = listOf(
      "ctrl_sprint",
      "ctrl_throw",
      "ctrl_weapon_action",
      "ctrl_interact",
      "ctrl_block",
      "ctrl_dodge",
      "ctrl_heavy",
      "ctrl_slide",
      "ctrl_attack",
      "ctrl_jump",
    )

    for (sz in sizes) {
      currentSize = sz
      composeRule.waitForIdle()
      val minExpectedPx = with(composeRule.density) { 47.5.dp.toPx() }

      for (tag in buttonTags) {
        val bounds = composeRule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(
          "Button $tag width (${bounds.width}px) < 48dp ($minExpectedPx) at ${sz.first}x${sz.second}",
          bounds.width >= minExpectedPx,
        )
        assertTrue(
          "Button $tag height (${bounds.height}px) < 48dp ($minExpectedPx) at ${sz.first}x${sz.second}",
          bounds.height >= minExpectedPx,
        )
      }

      val sprintBounds = composeRule.onNodeWithTag("ctrl_sprint").fetchSemanticsNode().boundsInRoot
      val throwBounds = composeRule.onNodeWithTag("ctrl_throw").fetchSemanticsNode().boundsInRoot
      val slideBounds = composeRule.onNodeWithTag("ctrl_slide").fetchSemanticsNode().boundsInRoot
      assertTrue("Left sprint must not overlap right throw at ${sz.first}x${sz.second}", sprintBounds.right < throwBounds.left)
      assertTrue("Left sprint must not overlap right slide at ${sz.first}x${sz.second}", sprintBounds.right < slideBounds.left)
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "w915dp-h412dp-land")
  fun `GameScreen HUD weapon switch, objectives toggle, and pause reset work cleanly`() {
    saveManager.save(SaveData(unlockedWeapons = setOf(WeaponType.UNARMED, WeaponType.SHORT_BLADE), equippedWeapon = WeaponType.UNARMED))
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
    composeRule.mainClock.autoAdvance = false

    composeRule.setContent {
      ShadowTheme {
        GameScreen(engine = engine, onExitToMenu = {})
      }
    }
    repeat(3) { composeRule.mainClock.advanceTimeByFrame() }

    composeRule.onNodeWithTag("hud_weapon_switch").assertIsDisplayed().performClick()
    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
    assertEquals("Weapon switch HUD pill should cycle to Short Blade", WeaponType.SHORT_BLADE, engine.saveData.equippedWeapon)

    composeRule.onNodeWithTag("hud_objectives_toggle").assertIsDisplayed().performClick()
    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
    composeRule.onNodeWithText("Breach Perimeter & Reach Relay 01").assertIsDisplayed()

    // Hold joystick (p0) & sprint (p1) then tap pause with independent pointer (p2) -> must clear held input immediately
    composeRule.onNodeWithTag("ctrl_joystick").performTouchInput { down(pointerId = 0, center); moveBy(pointerId = 0, Offset(45f, 0f)) }
    composeRule.onNodeWithTag("ctrl_utility_toggle").assertIsDisplayed().performTouchInput {
      down(pointerId = 11, center)
      up(pointerId = 11)
    }
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("ctrl_sprint").performTouchInput { down(pointerId = 1, center) }
    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
    composeRule.onNodeWithTag("hud_pause_button").assertIsDisplayed().performTouchInput {
      down(pointerId = 2, center)
      up(pointerId = 2)
    }
    repeat(3) { composeRule.mainClock.advanceTimeByFrame() }

    assertTrue(engine.isPaused)
    assertEquals("Pause button must reset joystickX", 0f, engine.input.joystickX, 0.0001f)
    assertFalse("Pause button must release sprint", engine.input.sprint)
    composeRule.onNodeWithTag("pause_resume_button").assertIsDisplayed().performTouchInput {
      down(pointerId = 2, center)
      up(pointerId = 2)
    }
    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
    assertFalse(engine.isPaused)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w412dp-h915dp-port")
  fun `portrait mode shows clean rotate-to-landscape safeguard instead of broken layout`() {
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      ShadowTheme {
        GameScreen(engine = engine, onExitToMenu = {})
      }
    }
    repeat(2) { composeRule.mainClock.advanceTimeByFrame() }
    composeRule.onNodeWithTag("portrait_fallback_overlay").assertIsDisplayed()
    composeRule.onNodeWithText("ROTATE DEVICE TO LANDSCAPE").assertIsDisplayed()
  }

  // ==================== FULL INTEGRATION & CAMPAIGN TESTS (STAGES 1-5) ====================

  @Test
  fun `all 8 campaign chapters initialize validly and pass gameplay plus camera plus render ticks`() {
    val nativeBitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(android.graphics.Canvas(nativeBitmap))
    val drawScope = CanvasDrawScope()
    val density = Density(2.0f, 1.0f)
    val size = Size(1280f, 720f)

    for (ch in 1..LevelData.chapters.size) {
      engine.startChapter(ch, fromCheckpoint = false)
      assertTrue("Chapter $ch must start with introActive", engine.introActive)
      engine.skipIntro()
      assertFalse(engine.introActive)
      assertTrue("Chapter $ch must spawn grounded on floor", engine.grounded)
      assertTrue("Chapter $ch must include a boss enemy", engine.enemies.any { it.type.isBoss })
      assertTrue("Chapter $ch must have checkpoints and collectibles", engine.checkpoints.isNotEmpty() && engine.collectibles.isNotEmpty())
      assertTrue("Chapter $ch minX < maxX", engine.minX < engine.maxX)

      // Exercise movement, jump, attack, pause/resume, and render on every chapter
      engine.input.joystickX = 0.85f
      stepFixed(30)
      engine.input.triggerJump()
      stepFixed(20)
      engine.input.releaseJump()
      engine.input.triggerLightAttack()
      stepFixed(40)
      engine.input.joystickX = 0f
      engine.respawnAtCheckpoint()
      stepFixed(10)

      val snap = engine.buildHudSnapshot()
      assertEquals(ch, snap.chapterIndex)
      assertTrue("Player & camera must be finite on chapter $ch", engine.px.isFinite() && engine.py.isFinite() && engine.camX.isFinite() && engine.camY.isFinite())

      drawScope.draw(density, LayoutDirection.Ltr, canvas, size) {
        WorldRenderer.render(this, engine, timeSec = ch * 1.5f, dt = PhysicsConfig.FIXED_DT)
      }
    }
  }

  @Test
  fun `integrated stages 1 to 5 vertical slice exercises traversal, combat, weapons, save persistence, and victory`() {
    saveManager.save(SaveData(unlockedWeapons = WeaponType.entries.toSet(), equippedWeapon = WeaponType.ENERGY_WEAPON))
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()

    // 1. Stage 1: Sprint toward first vault barrier -> Stage 3: Vault & jump
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(60)
    assertTrue("Player should advance across rooftop 1", engine.px > 5f)
    engine.input.triggerParkour()
    stepFixed(45)
    engine.input.sprint = false
    engine.input.joystickX = 0f

    // 2. Stage 2: Ladder climb on Sector 1 fire escape (ladder at x=13.0..14.1, y=0..2.25)
    engine.px = 13.4f
    engine.py = 0.1f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.input.joystickY = -1.0f
    engine.input.jumpHeld = true
    stepFixed(45)
    engine.input.joystickY = 0f
    engine.input.releaseJump()
    assertTrue("Player should climb onto elevated height", engine.py > 0.8f)

    // 3. Stage 4: Combat + Energy Shot + Throwable + Boss Victory + Stage 5 Save Unlock
    val boss = engine.enemies.first { it.type.isBoss }
    engine.px = boss.x - 1.6f
    engine.py = boss.y
    engine.grounded = true
    engine.facingRight = true
    engine.playerState = PlayerState.IDLE

    // Fire energy bolt
    engine.input.triggerWeaponAction()
    stepFixed(12)
    assertTrue("Energy shot should reduce ammo", engine.energyAmmo < engine.energyMaxAmmo)

    // Throw charge & finish boss via heavy/combo strikes
    engine.input.triggerThrow()
    stepFixed(10)
    assertTrue("Throwable should consume charge", engine.throwableAmmo < engine.throwableMaxAmmo)

    boss.hp = 8f
    engine.px = boss.x - 1.3f
    engine.py = boss.y
    engine.input.triggerHeavyAttack()
    stepFixed(35)
    assertTrue("Boss should be defeated cleanly", engine.bossDefeated)

    // Advance to extraction point to trigger chapter clear & SaveManager persistence
    engine.px = engine.exitX
    engine.py = engine.exitY
    engine.grounded = true
    stepFixed(10)
    assertTrue("Reaching exit after boss defeat must trigger victory", engine.isVictory)

    val reloaded = saveManager.load()
    assertTrue("Chapter 2 must be unlocked in persistent save", 2 in reloaded.unlockedChapters)
    assertTrue("Chapter 1 must be marked completed", 1 in reloaded.completedChapters)
    assertNotNull("Best score should persist positively", reloaded.bestScore > 0)
    assertTrue(reloaded.bestScore > 0)
  }

  // ==================== EXTENDED STABILITY & REGRESSION STRESS TEST ====================

  @Test
  fun `extended 3600-tick integrated run maintains finite state, bounded collections, and sub-budget perf`() {
    val nativeBitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(android.graphics.Canvas(nativeBitmap))
    val drawScope = CanvasDrawScope()
    val density = Density(2.0f, 1.0f)
    val size = Size(1280f, 720f)

    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
    engine.px = 41f
    engine.py = 0.5f
    engine.grounded = true
    engine.camera.snapTo(engine.px, engine.py, true, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)

    val stepNs = LongArray(3600)
    for (tick in stepNs.indices) {
      engine.hp = engine.maxHp
      engine.stamina = engine.maxStamina
      when (tick % 120) {
        0 -> { engine.input.joystickX = 0.9f; engine.input.sprint = true }
        25 -> engine.input.triggerLightAttack()
        40 -> engine.input.triggerHeavyAttack()
        60 -> { engine.input.joystickX = -0.9f; engine.input.triggerDodge() }
        80 -> engine.input.triggerJump()
        95 -> engine.input.releaseJump()
        105 -> { engine.input.sprint = false; engine.input.joystickX = 0f; engine.input.triggerParkour() }
      }

      val t0 = System.nanoTime()
      engine.step(PhysicsConfig.FIXED_DT)
      stepNs[tick] = System.nanoTime() - t0

      assertTrue("Finite player position at tick $tick", engine.px.isFinite() && engine.py.isFinite())
      assertTrue("Finite camera at tick $tick", engine.camX.isFinite() && engine.camY.isFinite() && engine.camZoom.isFinite())
      assertTrue("Bounded particles <= maxParticles", engine.particles.size <= engine.saveData.settings.graphicsQuality.maxParticles)

      if (tick % 30 == 0) {
        drawScope.draw(density, LayoutDirection.Ltr, canvas, size) {
          WorldRenderer.render(this, engine, timeSec = (tick * PhysicsConfig.FIXED_DT), dt = PhysicsConfig.FIXED_DT)
        }
      }
    }

    val avgUs = stepNs.sum() / (stepNs.size * 1000.0)
    val sorted = stepNs.sortedArray()
    val p95Us = sorted[(sorted.size * 95) / 100] / 1000.0
    println("STAGE5_EXTENDED_STRESS|ticks=3600|sim_avg_us=${"%.1f".format(avgUs)}|sim_p95_us=${"%.1f".format(p95Us)}|particles=${engine.particles.size}|trails=${engine.motionTrails.size}")
    assertTrue("Extended 3600-tick avg ($avgUs us) must remain well below 16.67ms frame budget", avgUs < 8_000.0)
    assertTrue("Extended 3600-tick p95 ($p95Us us) must remain below 16.67ms frame budget", p95Us < 16_667.0)
  }
}
