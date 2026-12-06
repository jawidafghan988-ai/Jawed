package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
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
class JumpAndLandingTest {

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
    engine.coyoteTimer = 0.13f
    engine.gaitPhase = 0f
    engine.input.resetAll()
    StickmanRig.clearPoseCache()
    stepFixed(2)
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  private fun triggerJumpPressed(held: Boolean = true) {
    engine.input.triggerJump()
    engine.input.jumpHeld = held
  }

  @Test
  fun `01 consistent jump initiation launches cleanly with exact calibrated takeoff velocity`() {
    triggerJumpPressed(held = true)
    engine.step(PhysicsConfig.FIXED_DT)

    assertFalse("Player must leave ground immediately on jump initiation", engine.grounded)
    assertEquals(PlayerState.JUMP, engine.playerState)
    val expectedV0 = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_NORMAL)
    assertTrue("First step vertical velocity must reflect takeoff impulse ($expectedV0)", engine.vy > expectedV0 * 0.95f)
    assertTrue("Player Y must lift above floor on jump frame", engine.py > 0.05f)
  }

  @Test
  fun `02 stable jump height and responsive variable short-hop height`() {
    val heights = mutableListOf<Float>()
    repeat(3) {
      clearToFlatTestStrip()
      triggerJumpPressed(held = true)
      var maxY = 0f
      repeat(120) {
        engine.step(PhysicsConfig.FIXED_DT)
        if (engine.py > maxY) maxY = engine.py
        if (engine.grounded && it > 4) return@repeat
      }
      heights.add(maxY)
    }

    for (h in heights) {
      assertEquals("Full jump height must stay calibrated at 2.25m", PhysicsConfig.JUMP_HEIGHT_NORMAL, h, 0.08f)
    }
    assertEquals("Repeated jumps must reach identical apex height", heights[0], heights[2], 0.01f)

    // Variable jump height: release jump button early after ~6 frames
    clearToFlatTestStrip()
    triggerJumpPressed(held = true)
    var shortHopMaxY = 0f
    repeat(90) { frame ->
      if (frame == 5) engine.input.releaseJump()
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.py > shortHopMaxY) shortHopMaxY = engine.py
      if (engine.grounded && frame > 4) return@repeat
    }
    assertTrue(
      "Releasing jump early must produce a noticeably lower short hop ($shortHopMaxY < ${heights[0] - 0.55f})",
      shortHopMaxY in 0.85f..(heights[0] - 0.55f),
    )
  }

  @Test
  fun `03 consistent parabolic jump trajectory without snaps or mid-air reversals`() {
    triggerJumpPressed(held = true)
    val ys = mutableListOf<Float>()
    var reachedApex = false
    var apexIndex = -1
    var prevVy = Float.MAX_VALUE
    var monotonicAccel = true

    repeat(100) { idx ->
      engine.step(PhysicsConfig.FIXED_DT)
      ys.add(engine.py)
      if (idx > 0 && !engine.grounded) {
        if (engine.vy > prevVy + 0.005f) monotonicAccel = false
        if (!reachedApex && engine.vy <= 0f) {
          reachedApex = true
          apexIndex = idx
        }
      }
      prevVy = engine.vy
      if (engine.grounded && idx > 5) return@repeat
    }

    assertTrue("Vertical velocity must accelerate downward monotonically in air", monotonicAccel)
    assertTrue("Must reach a clean apex before falling", reachedApex && apexIndex > 15)
    for (i in 1..apexIndex) {
      assertTrue("Rising trajectory must strictly climb up to apex", ys[i] >= ys[i - 1] - 0.0001f)
    }
    for (i in (apexIndex + 1) until ys.size) {
      assertTrue("Falling trajectory must descend smoothly until touchdown", ys[i] <= ys[i - 1] + 0.0001f)
    }
  }

  @Test
  fun `04 frame rate independent jump apex and range across 30hz 60hz and 120hz`() {
    fun simulateJump(hz: Int): Pair<Float, Float> {
      clearToFlatTestStrip()
      engine.input.joystickX = 0.75f
      val preRunSteps = (0.35f * hz).toInt()
      val dt = 1f / hz
      repeat(preRunSteps) { engine.step(dt) }

      val takeoffX = engine.px
      triggerJumpPressed(held = true)
      var maxY = 0f
      val maxSteps = (1.6f * hz).toInt()
      repeat(maxSteps) { stepIdx ->
        engine.step(dt)
        if (engine.py > maxY) maxY = engine.py
        if (engine.grounded && stepIdx > 3) {
          return maxY to (engine.px - takeoffX)
        }
      }
      return maxY to (engine.px - takeoffX)
    }

    val (apex30, dist30) = simulateJump(30)
    val (apex60, dist60) = simulateJump(60)
    val (apex120, dist120) = simulateJump(120)

    assertEquals("30Hz jump apex must match 60Hz closely", apex60, apex30, 0.08f)
    assertEquals("120Hz jump apex must match 60Hz closely", apex60, apex120, 0.05f)
    assertEquals("30Hz jump horizontal range must match 60Hz closely", dist60, dist30, 0.25f)
    assertEquals("120Hz jump horizontal range must match 60Hz closely", dist60, dist120, 0.18f)
  }

  @Test
  fun `05 running and sprint jump preserves forward horizontal momentum`() {
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(50)
    val sprintVx = engine.vx
    assertTrue("Should be near sprint speed before jump", sprintVx > 7.4f)

    // Trigger running sprint jump while still holding forward direction
    engine.input.sprint = false // ensure releasing sprint toggle alone doesn't slam brakes mid-air
    triggerJumpPressed(held = true)
    stepFixed(12)

    assertFalse(engine.grounded)
    assertTrue(
      "Forward jump momentum should be preserved cleanly in air (${engine.vx} vs takeoff $sprintVx)",
      engine.vx > PhysicsConfig.RUN_SPEED + 0.8f,
    )
  }

  @Test
  fun `06 controlled airborne direction changes steer smoothly without instant snap`() {
    engine.input.joystickX = 0.78f
    stepFixed(45)
    val takeoffVx = engine.vx
    triggerJumpPressed(held = true)
    stepFixed(4)
    assertTrue(engine.facingRight)

    // Push opposite direction mid-air
    engine.input.joystickX = -0.78f
    engine.step(PhysicsConfig.FIXED_DT)

    assertTrue("Mid-air reversal must not snap velocity negative in 1 frame (${engine.vx})", engine.vx > takeoffVx * 0.75f)
    assertTrue("Character must not flip facing backward while still flying forward rapidly", engine.facingRight)

    // Hold opposite direction across the rest of the arc
    stepFixed(35)
    assertTrue("Sustained mid-air steering should brake and reverse momentum (${engine.vx})", engine.vx < 0f)
  }

  @Test
  fun `07 stable falling acceleration respects FALL_GRAVITY_MULT and terminal fall cap`() {
    // High drop from 40m altitude
    engine.px = 20f
    engine.py = 40f
    engine.vx = 0f
    engine.vy = -1.0f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING

    engine.step(PhysicsConfig.FIXED_DT)
    val expectedVyStep = -1.0f - PhysicsConfig.GRAVITY * PhysicsConfig.FALL_GRAVITY_MULT * PhysicsConfig.FIXED_DT
    assertEquals("Falling acceleration must use GRAVITY * FALL_GRAVITY_MULT", expectedVyStep, engine.vy, 0.02f)

    // Fall long enough to reach terminal velocity
    stepFixed(140)
    assertTrue("Must still be falling or landed gently; if airborne, capped at terminal velocity", !engine.grounded)
    assertEquals("Downward fall speed must never exceed TERMINAL_FALL_SPEED", PhysicsConfig.TERMINAL_FALL_SPEED, engine.vy, 0.01f)
  }

  @Test
  fun `08 floor collision catches fall cleanly at exact surface y=0`() {
    engine.py = 3.2f
    engine.vy = -4.0f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING

    stepFixed(60)
    assertTrue("Player must be grounded on floor", engine.grounded)
    assertEquals("Floor Y must resolve cleanly to 0f", 0f, engine.py, 0.001f)
  }

  @Test
  fun `09 platform landing supports solid rooftops and one-way fire escapes`() {
    engine.platforms.add(
      Platform(id = "mid_roof", x = 22f, y = 4.0f, width = 6f, height = 2.0f, kind = PlatformKind.ROOFTOP),
    )
    engine.platforms.add(
      Platform(id = "one_way", x = 32f, y = 3.45f, width = 5f, height = 0.25f, kind = PlatformKind.FIRE_ESCAPE),
    )

    // Solid rooftop drop
    engine.px = 25f
    engine.py = 5.5f
    engine.vy = -2f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING
    stepFixed(40)
    assertTrue(engine.grounded)
    assertEquals("Must land squarely on rooftop top (y=4.0f)", 4.0f, engine.py, 0.001f)

    // One-way fire escape drop from above
    engine.px = 34.5f
    engine.py = 5.0f
    engine.vy = -1.5f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING
    stepFixed(35)
    assertTrue(engine.grounded)
    assertEquals("Must land squarely on one-way top (y=3.45f)", 3.45f, engine.py, 0.001f)
  }

  @Test
  fun `10 no ground penetration when hitting floor at terminal fall speed`() {
    engine.px = 20f
    engine.py = 30f
    engine.vx = 0f
    engine.vy = PhysicsConfig.TERMINAL_FALL_SPEED
    engine.grounded = false
    engine.playerState = PlayerState.FALLING

    var minYObserved = Float.MAX_VALUE
    repeat(120) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.py < minYObserved) minYObserved = engine.py
    }

    assertTrue("Player must be grounded after terminal-velocity drop", engine.grounded)
    assertTrue("Continuous substep collision must prevent underground penetration (minY=$minYObserved)", minYObserved >= -0.0005f)
    assertEquals(0f, engine.py, 0.0005f)
  }

  @Test
  fun `11 vertical velocity resolves cleanly to zero on touchdown`() {
    engine.py = 2.5f
    engine.vy = -8.5f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING

    repeat(60) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.grounded) {
        assertEquals("Vertical velocity must zero out on touchdown", 0f, engine.vy, 0.0001f)
        return
      }
    }
    assertTrue("Player should have landed within 1s", engine.grounded)
  }

  @Test
  fun `12 smooth air-to-ground transitions and planted rig feet without underground clipping`() {
    // 1. Running normal jump lands smoothly in PRECISION_LAND (not forced roll) and transitions straight into RUN
    engine.input.joystickX = 0.78f
    stepFixed(45)
    triggerJumpPressed(held = true)
    var landedState: PlayerState? = null
    repeat(90) { frame ->
      engine.step(PhysicsConfig.FIXED_DT)
      if (frame > 5 && engine.grounded && landedState == null) {
        landedState = engine.playerState
      }
    }
    assertEquals("Normal running 2.25m jump should enter PRECISION_LAND cleanly", PlayerState.PRECISION_LAND, landedState)
    stepFixed(18)
    assertEquals("With run input held, PRECISION_LAND should resume RUN directly without sliding or resetting to IDLE", PlayerState.RUN, engine.playerState)
    assertEquals("Running momentum must remain intact after landing", PhysicsConfig.RUN_SPEED, engine.vx, 0.35f)

    // 2. Stationary jump landing without input stops crisply in IDLE without floating or sliding
    clearToFlatTestStrip()
    triggerJumpPressed(held = true)
    stepFixed(90)
    assertTrue(engine.grounded)
    assertEquals(PlayerState.IDLE, engine.playerState)
    assertEquals(0f, engine.vx, 0.001f)

    // 3. StickmanRig verification: RISING near apex meets FALLING smoothly & PRECISION_LAND / HARD_RECOVERY never clip ankles underground
    val risingNearApex = StickmanRig.poseForPlayer(PlayerState.RISING, 0.3f, 0f, 0.1f)
    val fallingAtApex = StickmanRig.poseForPlayer(PlayerState.FALLING, 0.3f, 0f, -0.1f)
    assertEquals("Apex leg thigh angle must match seamlessly between RISING and FALLING", risingNearApex.hipL, fallingAtApex.hipL, 0.05f)
    assertEquals("Apex knee angle must match seamlessly between RISING and FALLING", risingNearApex.kneeL, fallingAtApex.kneeL, 0.06f)

    for (prog in listOf(0.1f, 0.5f, 0.9f)) {
      val pLand = StickmanRig.poseForPlayer(PlayerState.PRECISION_LAND, 0.08f, 4f, 0f, progress = prog, impactIntensity = 1.0f)
      val anchorsLand = StickmanRig.computeWorldSkeletonAnchors(10f, 0f, true, pLand)
      assertTrue("PRECISION_LAND left foot must not clip below floor (footLY=${anchorsLand.footLY})", anchorsLand.footLY >= 0.035f)
      assertTrue("PRECISION_LAND right foot must not clip below floor (footRY=${anchorsLand.footRY})", anchorsLand.footRY >= 0.035f)

      val pHard = StickmanRig.poseForPlayer(PlayerState.HARD_RECOVERY, 0.2f, 0f, 0f, progress = prog, impactIntensity = 1.0f)
      val anchorsHard = StickmanRig.computeWorldSkeletonAnchors(10f, 0f, true, pHard)
      assertTrue("HARD_RECOVERY left foot must not clip below floor (footLY=${anchorsHard.footLY})", anchorsHard.footLY >= 0.035f)
      assertTrue("HARD_RECOVERY right foot must not clip below floor (footRY=${anchorsHard.footRY})", anchorsHard.footRY >= 0.035f)
    }
  }

  @Test
  fun `13 no repeated landing triggers when holding jump or crossing adjacent platform seams`() {
    // 1. Holding jump after landing must not pogo-jump or re-trigger landing
    triggerJumpPressed(held = true)
    stepFixed(85)
    assertTrue(engine.grounded)
    val postLandState = engine.playerState
    stepFixed(20)
    assertTrue("Holding jump continuously after touchdown must stay grounded without pogo jumps", engine.grounded)
    assertEquals(PlayerState.IDLE, engine.playerState)
    assertTrue(postLandState == PlayerState.IDLE || postLandState == PlayerState.PRECISION_LAND)

    // 2. Running across adjacent flush same-height platforms must stay continuously grounded
    engine.platforms.clear()
    engine.platforms.add(Platform("seg_a", x = 0f, y = 2f, width = 12f, height = 2f, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("seg_b", x = 12f, y = 2f, width = 12f, height = 2f, kind = PlatformKind.ROOFTOP))
    engine.px = 10f
    engine.py = 2f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.input.resetAll()
    stepFixed(2)

    engine.input.joystickX = 0.78f
    var droppedOffSeam = false
    repeat(40) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (!engine.grounded) droppedOffSeam = true
    }
    assertFalse("Crossing flush platform seam must never drop airborne or re-trigger landing", droppedOffSeam)
    assertEquals(PlayerState.RUN, engine.playerState)
  }

  @Test
  fun `14 compatibility with Stage 1 ground locomotion plus coyote time and jump buffering`() {
    // 1. Pre-landing jump buffer queued just before floor contact fires clean jump on landing
    engine.py = 0.45f
    engine.vy = -5.5f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING
    triggerJumpPressed(held = true)
    stepFixed(12)
    assertFalse("Buffered jump pressed just before floor must launch into second jump smoothly", engine.grounded)
    assertTrue("Buffered jump must send vy strongly positive (${engine.vy})", engine.vy > 4.0f)

    // 2. Coyote time allows jump briefly after walking off a ledge
    engine.platforms.clear()
    engine.platforms.add(Platform("ledge", x = 0f, y = 0f, width = 10f, height = 2f, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("lower_floor", x = -10f, y = -8f, width = 60f, height = 2f, kind = PlatformKind.ROOFTOP))
    engine.px = 9.95f
    engine.py = 2f
    engine.vx = PhysicsConfig.RUN_SPEED
    engine.vy = 0f
    engine.grounded = true
    engine.playerState = PlayerState.RUN
    engine.input.joystickX = 0.78f

    stepFixed(4) // steps past ledge right edge (x=10) within 0.13s coyote window
    assertFalse("Player has walked off ledge into air", engine.grounded)
    triggerJumpPressed(held = true)
    engine.step(PhysicsConfig.FIXED_DT)
    assertTrue("Coyote time must permit responsive jump right off ledge (vy=${engine.vy})", engine.vy > 4.5f)
  }
}
