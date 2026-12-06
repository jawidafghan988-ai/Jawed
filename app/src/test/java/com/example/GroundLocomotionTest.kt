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

    assertTrue("First frame must accelerate gently without instant snap (${velocities[0]})", velocities[0] in 0.25f..0.55f)
    for (i in 1 until velocities.size) {
      assertTrue("Velocity should ramp monotonically (${velocities[i - 1]} -> ${velocities[i]})", velocities[i] >= velocities[i - 1])
    }
    assertTrue("By 0.30s should ramp smoothly above 4.8 m/s (${velocities.last()})", velocities.last() > 4.8f)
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
    assertTrue(engine.vx > 5.4f)

    engine.input.joystickX = 0f
    var prevV = engine.vx
    var decreasedEveryMovingFrame = true
    repeat(35) {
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

    // Run stop distance
    engine.input.joystickX = 0.75f
    stepFixed(45)
    val runStopStartX = engine.px
    engine.input.joystickX = 0f
    stepFixed(40)
    val runSlideDist = engine.px - runStopStartX
    assertEquals(0f, engine.vx, 0.001f)
    assertTrue("Run stopping distance should feel natural (0.45..0.95m, actual=$runSlideDist)", runSlideDist in 0.45f..0.95f)

    // Sprint stop distance (includes DECEL_STOP state with acceleration-capped braking)
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(55)
    val sprintStopStartX = engine.px
    engine.input.joystickX = 0f
    engine.input.sprint = false
    stepFixed(50)
    val sprintSlideDist = engine.px - sprintStopStartX
    assertEquals(0f, engine.vx, 0.001f)
    assertEquals(PlayerState.IDLE, engine.playerState)
    assertTrue("Sprint stopping distance should show inertia without ice-skating (0.90..1.55m, actual=$sprintSlideDist)", sprintSlideDist in 0.90f..1.55f)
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
    assertTrue("Should accelerate smoothly left after turn (${engine.vx})", engine.vx < -1.8f)

    // High-speed reversal: PIVOT_TURN brakes smoothly without abrupt 1-frame snap and exits straight into locomotion
    clearToFlatTestStrip()
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(50)
    val sprintBeforeTurn = engine.vx
    engine.input.joystickX = -1.0f
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.PIVOT_TURN, engine.playerState)
    assertTrue("First pivot frame should retain physically bounded braking deceleration (> 85% speed)", engine.vx > sprintBeforeTurn * 0.85f)

    var flashedIdleAfterPivot = false
    var exitedPivot = false
    repeat(30) {
      val prevState = engine.playerState
      engine.step(PhysicsConfig.FIXED_DT)
      if (prevState == PlayerState.PIVOT_TURN && engine.playerState == PlayerState.IDLE) {
        flashedIdleAfterPivot = true
      }
      if (prevState == PlayerState.PIVOT_TURN && engine.playerState != PlayerState.PIVOT_TURN) {
        exitedPivot = true
      }
    }
    assertTrue("PIVOT_TURN should exit within 30 frames", exitedPivot)
    assertFalse("PIVOT_TURN must transition straight into movement without a 1-frame IDLE flash", flashedIdleAfterPivot)
    assertTrue("Should cleanly accelerate into opposite run/sprint after pivot (${engine.vx})", engine.vx < -5.5f)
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

    assertEquals("30Hz run speed must match 60Hz closely", vx60, vx30, 0.25f)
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
    stepFixed(85) // reach wall 5.7m away at calibrated RUN_SPEED and push for several frames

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
    assertTrue("Run elbow should bend sharper than relaxed walk elbow", runPose.elbowL > walkPose.elbowL - 0.05f)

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
    stepFixed(50)
    assertEquals(PlayerState.IDLE, engine.playerState)
    val restGait = engine.gaitPhase
    stepFixed(20)
    assertEquals("Gait phase must stay stationary at rest", restGait, engine.gaitPhase, 0.0001f)
  }

  @Test
  fun `11 digital run does not auto-sprint and analog tiers scale smoothly`() {
    // Full digital input (moveRight without sprint=true) and full joystickX=1.0f without sprint must run, not auto-sprint
    engine.input.moveRight = true
    stepFixed(60)
    assertEquals(PlayerState.RUN, engine.playerState)
    assertEquals("Digital moveRight without sprint must settle at RUN_SPEED", PhysicsConfig.RUN_SPEED, engine.vx, 0.10f)

    clearToFlatTestStrip()
    engine.input.joystickX = 1.0f
    engine.input.sprint = false
    stepFixed(60)
    assertEquals(PlayerState.RUN, engine.playerState)
    assertEquals("Full joystick without sprint toggle must settle at RUN_SPEED", PhysicsConfig.RUN_SPEED, engine.vx, 0.10f)

    // Slow analog creep stays distinctly slower than full walk
    clearToFlatTestStrip()
    engine.input.joystickX = 0.18f
    stepFixed(50)
    assertEquals(PlayerState.WALK, engine.playerState)
    assertTrue("Slow walk creep should be ~1.6-2.0 m/s (${engine.vx})", engine.vx in 1.55f..2.05f)

    // Explicit sprint activates SPRINT and consumes stamina down cleanly before dropping to RUN
    clearToFlatTestStrip()
    engine.stamina = 7.0f
    engine.input.moveRight = true
    engine.input.sprint = true
    stepFixed(10)
    assertTrue("Sprint should engage above threshold", engine.vx > PhysicsConfig.WALK_SPEED)
    stepFixed(75) // drains stamina cleanly below 0.5f and transitions to RUN
    assertTrue("Exhausted sprint should drop back to RUN smoothly", engine.playerState == PlayerState.RUN)
    assertEquals(PhysicsConfig.RUN_SPEED, engine.vx, 0.25f)
  }

  @Test
  fun `12 world-space stance foot stays locked to ground with zero slip and zero steady-state phase lag`() {
    val twoPi = (2.0 * kotlin.math.PI).toFloat()

    data class GaitTestCase(val label: String, val joyX: Float, val sprint: Boolean, val expectedState: PlayerState)
    val cases = listOf(
      GaitTestCase("WALK", 0.38f, false, PlayerState.WALK),
      GaitTestCase("RUN", 0.78f, false, PlayerState.RUN),
      GaitTestCase("SPRINT", 1.0f, true, PlayerState.SPRINT),
    )

    for (tc in cases) {
      clearToFlatTestStrip()
      engine.input.joystickX = tc.joyX
      engine.input.sprint = tc.sprint
      // Reach steady state and exhaust entry transition envelope
      repeat(75) {
        engine.step(PhysicsConfig.FIXED_DT)
        StickmanRig.blendedPoseForPlayer(
          state = engine.playerState,
          t = engine.animTime,
          vx = engine.vx,
          vy = engine.vy,
          dt = PhysicsConfig.FIXED_DT,
          weapon = engine.saveData.equippedWeapon,
          gaitPhase = engine.gaitPhase,
          accelX = engine.locomotionAccelX,
          facingRight = engine.facingRight,
          isBraking = engine.isGroundBraking,
        )
      }
      assertEquals("${tc.label} must be in ${tc.expectedState}", tc.expectedState, engine.playerState)

      val duty = PhysicsConfig.gaitStanceDuty(abs(engine.vx))
      var prevFootLX: Float? = null
      var prevFootRX: Float? = null
      var maxStepSlipL = 0f
      var maxStepSlipR = 0f
      var stanceSamples = 0

      repeat(90) {
        engine.step(PhysicsConfig.FIXED_DT)
        val blended = StickmanRig.blendedPoseForPlayer(
          state = engine.playerState,
          t = engine.animTime,
          vx = engine.vx,
          vy = engine.vy,
          dt = PhysicsConfig.FIXED_DT,
          weapon = engine.saveData.equippedWeapon,
          gaitPhase = engine.gaitPhase,
          accelX = engine.locomotionAccelX,
          facingRight = engine.facingRight,
          isBraking = engine.isGroundBraking,
        )
        val rawTarget = StickmanRig.poseForPlayer(
          state = engine.playerState,
          t = engine.animTime,
          vx = engine.vx,
          vy = engine.vy,
          weapon = engine.saveData.equippedWeapon,
          gaitPhase = engine.gaitPhase,
          accelX = engine.locomotionAccelX,
          facingRight = engine.facingRight,
          isBraking = engine.isGroundBraking,
        )
        // Zero steady-state phase lag: blended pose must match target pose exactly
        assertEquals("${tc.label} steady gait must have 0 lag on hipL", rawTarget.hipL, blended.hipL, 0.002f)
        assertEquals("${tc.label} steady gait must have 0 lag on hipR", rawTarget.hipR, blended.hipR, 0.002f)

        val anchors = StickmanRig.computeWorldSkeletonAnchors(engine.px, engine.py, engine.facingRight, blended)
        assertTrue("${tc.label} left foot must never clip underground (${anchors.footLY})", anchors.footLY >= 0.04f)
        assertTrue("${tc.label} right foot must never clip underground (${anchors.footRY})", anchors.footRY >= 0.04f)

        val uL = (((engine.gaitPhase / twoPi) % 1f) + 1f) % 1f
        val uR = ((((engine.gaitPhase + kotlin.math.PI.toFloat()) / twoPi) % 1f) + 1f) % 1f

        val stanceLimit = if (duty > 0.50f) 0.48f else duty * 0.72f
        if (uL in (duty * 0.08f)..stanceLimit) {
          stanceSamples++
          prevFootLX?.let { prev ->
            maxStepSlipL = maxOf(maxStepSlipL, abs(anchors.footLX - prev))
          }
          prevFootLX = anchors.footLX
        } else {
          prevFootLX = null
        }

        if (uR in (duty * 0.08f)..stanceLimit) {
          stanceSamples++
          prevFootRX?.let { prev ->
            maxStepSlipR = maxOf(maxStepSlipR, abs(anchors.footRX - prev))
          }
          prevFootRX = anchors.footRX
        } else {
          prevFootRX = null
        }
      }

      assertTrue("${tc.label} should sample multiple stance frames", stanceSamples >= 25)
      assertTrue("${tc.label} left stance foot slip per frame must stay <= 0.012m (actual=$maxStepSlipL)", maxStepSlipL <= 0.012f)
      assertTrue("${tc.label} right stance foot slip per frame must stay <= 0.012m (actual=$maxStepSlipR)", maxStepSlipR <= 0.012f)
    }
  }

  @Test
  fun `13 sprint flight phase lifts both feet cleanly without downward ground-clamp yank`() {
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(65)
    assertEquals(PlayerState.SPRINT, engine.playerState)

    var maxMinFootClearance = 0f
    var flightFrames = 0
    var minHipY = Float.MAX_VALUE
    var maxHipY = 0f
    repeat(45) {
      engine.step(PhysicsConfig.FIXED_DT)
      val pose = StickmanRig.poseForPlayer(
        state = engine.playerState,
        t = engine.animTime,
        vx = engine.vx,
        vy = engine.vy,
        gaitPhase = engine.gaitPhase,
        accelX = engine.locomotionAccelX,
        facingRight = engine.facingRight,
        isBraking = engine.isGroundBraking,
      )
      val anchors = StickmanRig.computeWorldSkeletonAnchors(engine.px, engine.py, engine.facingRight, pose)
      val minFootY = minOf(anchors.footLY, anchors.footRY)
      if (minFootY > maxMinFootClearance) maxMinFootClearance = minFootY
      if (minFootY > 0.08f) flightFrames++
      minHipY = minOf(minHipY, anchors.hipY)
      maxHipY = maxOf(maxHipY, anchors.hipY)
    }

    assertTrue("Sprint must exhibit genuine double-float flight frames (count=$flightFrames, peakMinFootY=$maxMinFootClearance)", flightFrames >= 4 && maxMinFootClearance > 0.09f)
    assertTrue("Pelvis vertical oscillation must stay natural (0.03..0.05m)", (maxHipY - minHipY) in 0.025f..0.06f)
  }

  @Test
  fun `14 blended pose continuity across full IDLE-WALK-RUN-SPRINT-PIVOT-DECEL cycle has no pops or moonwalk`() {
    var prevPose = StickmanRig.blendedPoseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, PhysicsConfig.FIXED_DT)
    var maxDeltaHip = 0f
    var maxDeltaHipY = 0f
    var negativeTwistSeenInPivot = false
    var positiveTwistSeenInPivot = false

    fun stepAndCheck(frames: Int) {
      repeat(frames) {
        engine.step(PhysicsConfig.FIXED_DT)
        val pose = StickmanRig.blendedPoseForPlayer(
          state = engine.playerState,
          t = engine.animTime,
          vx = engine.vx,
          vy = engine.vy,
          dt = PhysicsConfig.FIXED_DT,
          weapon = engine.saveData.equippedWeapon,
          progress = if (engine.stateDuration > 0.0001f) engine.stateProgress else -1f,
          gaitPhase = engine.gaitPhase,
          impactIntensity = engine.landingImpactIntensity,
          wallContactDir = engine.wallContactDir,
          accelX = engine.locomotionAccelX,
          facingRight = engine.facingRight,
          isBraking = engine.isGroundBraking,
        )
        assertFalse(pose.hipY.isNaN() || pose.hipL.isNaN() || pose.kneeL.isNaN())
        maxDeltaHip = maxOf(maxDeltaHip, abs(pose.hipL - prevPose.hipL), abs(pose.hipR - prevPose.hipR))
        maxDeltaHipY = maxOf(maxDeltaHipY, abs(pose.hipY - prevPose.hipY))
        if (engine.playerState == PlayerState.PIVOT_TURN) {
          if (pose.twistYaw < -0.15f) negativeTwistSeenInPivot = true
          if (pose.twistYaw > 0.05f) positiveTwistSeenInPivot = true
        }
        prevPose = pose
      }
    }

    engine.input.joystickX = 0.35f; stepAndCheck(30) // IDLE -> WALK
    engine.input.joystickX = 0.75f; stepAndCheck(30) // WALK -> RUN
    engine.input.joystickX = 1.0f; engine.input.sprint = true; stepAndCheck(40) // RUN -> SPRINT
    engine.input.joystickX = -1.0f; stepAndCheck(35) // SPRINT -> PIVOT_TURN -> SPRINT left
    engine.input.joystickX = 0f; engine.input.sprint = false; stepAndCheck(50) // SPRINT -> DECEL_STOP -> IDLE

    assertEquals(PlayerState.IDLE, engine.playerState)
    assertTrue("No harsh 1-frame hip snap across all transitions (maxDeltaHip=$maxDeltaHip)", maxDeltaHip < 0.36f)
    assertTrue("No harsh 1-frame pelvis vertical pop (maxDeltaHipY=$maxDeltaHipY)", maxDeltaHipY < 0.06f)
    assertTrue("PIVOT_TURN twistYaw must progressively rotate through turn instead of snapping", negativeTwistSeenInPivot && positiveTwistSeenInPivot)
  }

  @Test
  fun `15 speed upgrades and sensitivity settings preserve calibrated movement behavior`() {
    engine.collectibles.add(
      com.example.game.model.Collectible(
        id = "spd_tok",
        x = engine.px,
        y = engine.py + 0.5f,
        kind = com.example.game.model.CollectibleKind.UPGRADE_TOKEN,
        title = "Token",
      )
    )
    stepFixed(1)
    assertTrue(engine.purchaseUpgrade("speed"))
    engine.input.joystickX = 0.78f
    stepFixed(60)
    assertEquals("Level 1 speed upgrade should scale RUN_SPEED by 1.08x", PhysicsConfig.RUN_SPEED * 1.08f, engine.vx, 0.18f)

    clearToFlatTestStrip()
    engine.updateSettings { it.copy(controlSensitivity = 1.4f) }
    engine.input.joystickX = 0.78f
    stepFixed(55)
    assertEquals("Higher control sensitivity must reach identical steady RUN cap", PhysicsConfig.RUN_SPEED * 1.08f, engine.vx, 0.18f)
  }

  @Test
  fun `16 chapter 1 widest rooftop gap remains cleanly jump-clearable at calibrated RUN_SPEED`() {
    engine.enemies.clear()
    engine.obstacles.clear()
    engine.platforms.clear()
    // Simulate Chapter 1 rooftop gap (3.6m wide, +0.5m elevation)
    engine.platforms.add(Platform("roof_left", x = 0f, y = 0f, width = 20f, height = 4f, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("roof_right", x = 23.6f, y = 0.5f, width = 20f, height = 4.5f, kind = PlatformKind.ROOFTOP))
    engine.px = 16.5f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE

    engine.input.moveRight = true // pure run without sprint
    var jumped = false
    repeat(110) {
      if (!jumped && engine.px >= 19.6f) {
        engine.input.triggerJump()
        jumped = true
      }
      engine.step(PhysicsConfig.FIXED_DT)
    }
    assertTrue("Calibrated RUN_SPEED must clear 3.6m +0.5m rooftop gap cleanly (px=${engine.px}, py=${engine.py})", engine.grounded && engine.px > 23.6f && engine.py >= 0.48f)
  }
}
