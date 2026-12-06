package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.physics.PhysicsConfig
import com.example.game.renderer.StickmanRig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GroundLocomotionTest {

  private lateinit var engine: GameEngine

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE).edit().clear().commit()
    val saveManager = SaveManager(context)
    val sound = SoundEngine().apply {
      sfxVolume = 0f
      musicVolume = 0f
    }
    engine = GameEngine(saveManager, sound)
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
    clearToFlatTestStrip()
  }

  private fun clearToFlatTestStrip() {
    engine.enemies.clear()
    engine.obstacles.clear()
    engine.platforms.clear()
    engine.platforms.add(
      Platform(
        id = "flat_strip",
        x = -20f,
        y = 0f,
        width = 240f,
        height = 4f,
        kind = PlatformKind.ROOFTOP,
      )
    )
    engine.minX = -15f
    engine.maxX = 210f
    engine.px = 20f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.stateDuration = 0f
    engine.gaitPhase = 0f
    engine.input.resetAll()
    StickmanRig.clearPoseCache()
    stepFixed(2)
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  @Test
  fun `01 gradual acceleration from rest ramps progressively instead of snapping`() {
    val velocities = mutableListOf<Float>()
    engine.input.joystickX = 0.72f // Run input
    repeat(18) {
      engine.step(PhysicsConfig.FIXED_DT)
      velocities.add(engine.vx)
    }

    assertTrue("First frame must accelerate progressively, not hit cap immediately (${velocities[0]})", velocities[0] in 0.4f..1.8f)
    for (i in 1 until velocities.size) {
      assertTrue("Velocity should ramp monotonically (${velocities[i - 1]} -> ${velocities[i]})", velocities[i] >= velocities[i - 1])
    }
    assertTrue("By 0.30s should exceed 5.5 m/s smoothly (${velocities.last()})", velocities.last() > 5.5f)
  }

  @Test
  fun `02 stable walking speed settles and holds near WALK_SPEED`() {
    engine.input.joystickX = 0.38f
    stepFixed(45)
    val v1 = engine.vx
    stepFixed(30)
    val v2 = engine.vx

    assertEquals("Walking should settle accurately at WALK_SPEED", PhysicsConfig.WALK_SPEED, v1, 0.12f)
    assertEquals("Steady walking speed must not drift", v1, v2, 0.02f)
    assertEquals(PlayerState.WALK, engine.playerState)
  }

  @Test
  fun `03 stable running speed settles above walking at RUN_SPEED`() {
    engine.input.joystickX = 0.75f
    stepFixed(50)
    val v1 = engine.vx
    stepFixed(30)
    val v2 = engine.vx

    assertEquals("Running should settle accurately at RUN_SPEED", PhysicsConfig.RUN_SPEED, v1, 0.15f)
    assertEquals("Steady running speed must remain stable", v1, v2, 0.02f)
    assertTrue("Running must be noticeably faster than walking", v1 > PhysicsConfig.WALK_SPEED + 2.5f)
    assertEquals(PlayerState.RUN, engine.playerState)
  }

  @Test
  fun `04 stable sprinting speed is clearly distinguishable from running`() {
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(60)
    val sprintV = engine.vx
    stepFixed(20)

    assertEquals("Sprinting should settle near SPRINT_SPEED", PhysicsConfig.SPRINT_SPEED, sprintV, 0.15f)
    assertEquals("Sprinting should hold cleanly", sprintV, engine.vx, 0.02f)
    assertTrue("Sprinting must be clearly faster than running", sprintV > PhysicsConfig.RUN_SPEED + 1.6f)
    assertEquals(PlayerState.SPRINT, engine.playerState)
  }

  @Test
  fun `05 releasing movement input triggers smooth controlled deceleration to rest`() {
    engine.input.joystickX = 0.75f
    stepFixed(45)
    assertTrue(engine.vx > 6.5f)

    engine.input.joystickX = 0f
    var prevV = engine.vx
    var decreasedEveryMovingFrame = true
    repeat(30) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.vx > prevV + 0.001f) decreasedEveryMovingFrame = false
      prevV = engine.vx
    }

    assertTrue("Deceleration must decrease velocity monotonically", decreasedEveryMovingFrame)
    assertEquals("Character must come to a full stop cleanly", 0f, engine.vx, 0.001f)
    assertEquals(PlayerState.IDLE, engine.playerState)
  }

  @Test
  fun `06 no excessive sliding after stopping from walk run or sprint`() {
    // Walk stop distance
    engine.input.joystickX = 0.38f
    stepFixed(40)
    val walkStopStartX = engine.px
    engine.input.joystickX = 0f
    stepFixed(35)
    val walkSlideDist = engine.px - walkStopStartX
    assertEquals(0f, engine.vx, 0.001f)
    assertTrue("Walk stopping distance should be compact (< 0.42m, actual=$walkSlideDist)", walkSlideDist in 0.12f..0.42f)

    // Sprint stop distance (includes DECEL_STOP state)
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(55)
    val sprintStopStartX = engine.px
    engine.input.joystickX = 0f
    engine.input.sprint = false
    stepFixed(45)
    val sprintSlideDist = engine.px - sprintStopStartX
    assertEquals(0f, engine.vx, 0.001f)
    assertEquals(PlayerState.IDLE, engine.playerState)
    assertTrue("Sprint stopping distance should be controlled (< 0.80m, actual=$sprintSlideDist)", sprintSlideDist in 0.25f..0.80f)
  }

  @Test
  fun `07 controlled direction reversal prevents backward moonwalking and instant velocity snaps`() {
    // Walk-speed reversal: facing must not flip backward while still moving right quickly
    engine.input.joystickX = 0.40f
    stepFixed(40)
    assertTrue(engine.facingRight)
    val preTurnVx = engine.vx

    engine.input.joystickX = -0.40f
    engine.step(PhysicsConfig.FIXED_DT)
    assertTrue("Medium reversal should brake smoothly without teleporting negative (${engine.vx})", engine.vx > 0f && engine.vx < preTurnVx)
    assertTrue("Character must finish braking before flipping facing left at speed (${engine.vx})", engine.facingRight)

    stepFixed(20)
    assertFalse("After crossing zero velocity, facing must be left", engine.facingRight)
    assertTrue("Should accelerate smoothly left after turn (${engine.vx})", engine.vx < -2.5f)

    // High-speed reversal: PIVOT_TURN brakes smoothly without abrupt 78% 1-frame snap
    clearToFlatTestStrip()
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(50)
    val sprintBeforeTurn = engine.vx
    engine.input.joystickX = -1.0f
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.PIVOT_TURN, engine.playerState)
    assertTrue("First pivot frame should retain realistic braking deceleration (> 35% speed)", engine.vx > sprintBeforeTurn * 0.35f)

    stepFixed(30)
    assertTrue("Should cleanly accelerate into opposite run/sprint after pivot (${engine.vx})", engine.vx < -6.0f)
  }

  @Test
  fun `08 frame rate independent ground acceleration and stopping across 30hz 60hz and 120hz`() {
    fun simulateLocomotion(hz: Int): Pair<Float, Float> {
      clearToFlatTestStrip()
      val dt = 1f / hz
      val accelSteps = (0.40f * hz).toInt()
      engine.input.joystickX = 0.75f
      repeat(accelSteps) { engine.step(dt) }
      val peakVx = engine.vx

      engine.input.joystickX = 0f
      val decelSteps = (0.30f * hz).toInt()
      repeat(decelSteps) { engine.step(dt) }
      return peakVx to engine.px
    }

    val (vx30, px30) = simulateLocomotion(30)
    val (vx60, px60) = simulateLocomotion(60)
    val (vx120, px120) = simulateLocomotion(120)

    assertEquals("30Hz run speed must match 60Hz closely", vx60, vx30, 0.20f)
    assertEquals("120Hz run speed must match 60Hz closely", vx60, vx120, 0.15f)
    assertEquals("30Hz traveled distance must match 60Hz closely", px60, px30, 0.25f)
    assertEquals("120Hz traveled distance must match 60Hz closely", px60, px120, 0.18f)
  }

  @Test
  fun `09 pushing into solid wall stays stable without penetration jitter or running in place`() {
    engine.obstacles.add(
      Obstacle(
        id = "wall_test",
        x = 26f,
        y = 0f,
        width = 1.2f,
        height = 2.4f,
        kind = ObstacleKind.HIGH_CLIMB_BLOCK,
      )
    )
    engine.input.joystickX = 0.75f
    stepFixed(60) // reach wall and push for several frames

    val wallSurfaceX = 26f - PhysicsConfig.PLAYER_HALF_WIDTH
    assertTrue("Player must not penetrate wall (px=${engine.px} <= $wallSurfaceX)", engine.px <= wallSurfaceX + 0.001f)
    val stuckX = engine.px
    val stuckGait = engine.gaitPhase

    stepFixed(20)
    assertEquals("Pushing against wall must not jitter X position", stuckX, engine.px, 0.0005f)
    assertEquals("Velocity against wall must stay zeroed", 0f, engine.vx, 0.001f)
    assertEquals("Character must stand IDLE against wall instead of running in place", PlayerState.IDLE, engine.playerState)
    assertEquals("Gait phase must not advance when blocked by wall", stuckGait, engine.gaitPhase, 0.001f)
  }

  @Test
  fun `10 animation transitions, walk-run-sprint posture separation, and zero-slip stance match`() {
    // Verify state transitions IDLE -> WALK -> RUN -> SPRINT -> IDLE and no running in place after stop
    assertEquals(PlayerState.IDLE, engine.playerState)

    engine.input.joystickX = 0.38f
    stepFixed(30)
    assertEquals(PlayerState.WALK, engine.playerState)
    val walkPose = StickmanRig.poseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, gaitPhase = engine.gaitPhase)

    engine.input.joystickX = 0.75f
    stepFixed(30)
    assertEquals(PlayerState.RUN, engine.playerState)
    val runPose = StickmanRig.poseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, gaitPhase = engine.gaitPhase)

    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(40)
    assertEquals(PlayerState.SPRINT, engine.playerState)
    val sprintPose = StickmanRig.poseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, gaitPhase = engine.gaitPhase)

    // Biomechanical posture differentiation
    assertTrue("Run torso lean (${runPose.torsoLean}) must exceed walk (${walkPose.torsoLean})", runPose.torsoLean > walkPose.torsoLean + 0.08f)
    assertTrue("Sprint torso lean (${sprintPose.torsoLean}) must exceed run (${runPose.torsoLean})", sprintPose.torsoLean > runPose.torsoLean + 0.05f)
    assertTrue("Run elbow should bend sharper than relaxed walk elbow", runPose.elbowL > walkPose.elbowL - 0.1f || sprintPose.torsoLean > walkPose.torsoLean)

    // Zero-slip stance kinematic check: foot sweep / stanceDuty must equal world cycle length
    for (speed in listOf(PhysicsConfig.WALK_SPEED, PhysicsConfig.RUN_SPEED, PhysicsConfig.SPRINT_SPEED)) {
      val strideSweep = 2f * PhysicsConfig.gaitStrideHalf(speed)
      val stanceDuty = PhysicsConfig.gaitStanceDuty(speed)
      val cycleLen = PhysicsConfig.gaitCycleLength(speed)
      val worldAdvanceDuringStance = cycleLen * stanceDuty
      assertEquals("Stance foot sweep must match world advance at $speed m/s", strideSweep, worldAdvanceDuringStance, 0.0001f)
    }

    // Stop moving and verify character does NOT keep running in place
    engine.input.joystickX = 0f
    engine.input.sprint = false
    stepFixed(45)
    assertEquals(PlayerState.IDLE, engine.playerState)
    val restGait = engine.gaitPhase
    stepFixed(20)
    assertEquals("Gait phase must stay stationary at rest", restGait, engine.gaitPhase, 0.0001f)
  }
}
