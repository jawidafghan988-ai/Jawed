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
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EnvironmentalTraversalTest {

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
    engine.setRandomSeed(42L)
    StickmanRig.clearPoseCache()
  }

  private fun clearToFlatArena() {
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.platforms.add(Platform("flat_floor", x = -10f, y = 0f, width = 90f, height = 10f, kind = PlatformKind.ROOFTOP))
    engine.minX = -8f
    engine.maxX = 78f
    engine.px = 5f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.groundPlatformId = "flat_floor"
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.dropThroughTimer = 0f
    engine.ladderRegrabCooldown = 0f
    engine.coyoteTimer = 0.13f
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  @Test
  fun `01 overlapping surfaces resolve to highest valid walkable platform`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lower_deck", x = 8f, y = 1.6f, width = 8f, height = 0.4f, kind = PlatformKind.FIRE_ESCAPE))
    engine.platforms.add(Platform("upper_deck", x = 8f, y = 2.4f, width = 8f, height = 0.4f, kind = PlatformKind.FIRE_ESCAPE))

    engine.px = 12f
    engine.py = 3.2f
    engine.grounded = false
    engine.groundPlatformId = null
    engine.vy = 0f

    stepFixed(55)
    assertTrue("Player should land on highest overlapping surface", engine.grounded)
    assertEquals(2.4f, engine.py, 0.02f)
    assertEquals("upper_deck", engine.groundPlatformId)
  }

  @Test
  fun `02 low single step traversal climbs smoothly while preserving horizontal velocity`() {
    clearToFlatArena()
    engine.platforms.add(Platform("low_step", x = 10f, y = 0.28f, width = 12f, height = 0.28f, kind = PlatformKind.ROOFTOP))
    engine.px = 7.5f
    engine.py = 0f

    engine.input.moveRight = true
    var prevVx = 0f
    var maxStepJump = 0f
    var prevY = engine.py
    for (i in 0 until 95) {
      stepFixed(1)
      maxStepJump = maxOf(maxStepJump, abs(engine.py - prevY))
      if (engine.px in 9.5f..12.5f && prevVx > 1.5f) {
        assertTrue("Step-up should preserve horizontal momentum without stalling (vx=${engine.vx})", engine.vx > 1.0f)
      }
      prevVx = engine.vx
      prevY = engine.py
      assertTrue("Grounded flag must remain intact across low step", engine.grounded)
    }

    assertTrue("Player should advance across low step platform (px=${engine.px})", engine.px in 12.0f..21.5f)
    assertEquals(0.28f, engine.py, 0.02f)
    assertEquals("low_step", engine.groundPlatformId)
    assertTrue("Single frame vertical change should remain bounded to step height", maxStepJump <= PhysicsConfig.MAX_STEP_UP_HEIGHT + 0.02f)
  }

  @Test
  fun `03 ascending multi step staircase traverses smoothly both right and left`() {
    clearToFlatArena()
    val stepRise = 0.26f
    for (s in 1..4) {
      engine.platforms.add(
        Platform(
          id = "stair_r_$s",
          x = 10f + (s - 1) * 0.9f,
          y = s * stepRise,
          width = 2.0f,
          height = s * stepRise,
          kind = PlatformKind.ROOFTOP,
        )
      )
    }
    engine.platforms.add(Platform("stair_landing", x = 13.6f, y = 4 * stepRise, width = 14f, height = 4 * stepRise, kind = PlatformKind.ROOFTOP))

    engine.px = 8.0f
    engine.py = 0f
    engine.input.moveRight = true
    engine.input.sprint = false

    for (f in 0 until 160) {
      stepFixed(1)
      assertTrue("Stair ascent should remain grounded on step $f", engine.grounded)
      assertNotEquals("Stair ascent must not enter FALLING", PlayerState.FALLING, engine.playerState)
    }
    assertTrue("Player should reach top landing of staircase (px=${engine.px})", engine.px >= 14.2f)
    assertEquals(4 * stepRise, engine.py, 0.02f)

    // Leftward ascending test on mirrored staircase
    clearToFlatArena()
    for (s in 1..4) {
      engine.platforms.add(
        Platform(
          id = "stair_l_$s",
          x = 22f - s * 0.9f,
          y = s * stepRise,
          width = 1.4f,
          height = s * stepRise,
          kind = PlatformKind.ROOFTOP,
        )
      )
    }
    engine.platforms.add(Platform("stair_l_top", x = 5f, y = 4 * stepRise, width = 14f, height = 4 * stepRise, kind = PlatformKind.ROOFTOP))

    engine.px = 24.5f
    engine.py = 0f
    engine.input.moveRight = false
    engine.input.moveLeft = true
    for (f in 0 until 160) {
      stepFixed(1)
      assertTrue("Leftward stair ascent should remain grounded on frame $f", engine.grounded)
    }
    assertTrue("Player should reach leftward staircase top (px=${engine.px})", engine.px <= 17.5f)
    assertEquals(4 * stepRise, engine.py, 0.02f)
  }

  @Test
  fun `04 descending multi step staircase maintains ground contact without falling jitter`() {
    clearToFlatArena()
    val stepRise = 0.28f
    engine.platforms.add(Platform("top_deck", x = 6f, y = 4 * stepRise, width = 5.0f, height = 4 * stepRise, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("desc_3", x = 11.0f, y = 3 * stepRise, width = 1.1f, height = 3 * stepRise, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("desc_2", x = 12.1f, y = 2 * stepRise, width = 1.1f, height = 2 * stepRise, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("desc_1", x = 13.2f, y = 1 * stepRise, width = 1.1f, height = 1 * stepRise, kind = PlatformKind.ROOFTOP))

    engine.px = 9.5f
    engine.py = 4 * stepRise
    engine.groundPlatformId = "top_deck"
    engine.input.moveRight = true

    var sawFalling = false
    var maxAirGapFrames = 0
    var curAirFrames = 0
    for (f in 0 until 180) {
      stepFixed(1)
      if (!engine.grounded) {
        curAirFrames++
        maxAirGapFrames = maxOf(maxAirGapFrames, curAirFrames)
      } else {
        curAirFrames = 0
      }
      if (engine.playerState == PlayerState.FALLING || engine.playerState == PlayerState.PRECISION_LAND) {
        sawFalling = true
      }
    }

    assertTrue("Player should descend staircase cleanly to ground floor (px=${engine.px})", engine.px >= 15.0f)
    assertEquals(0f, engine.py, 0.02f)
    assertTrue("Grounded must stay continuous across step-down transitions (maxAirGapFrames=$maxAirGapFrames)", maxAirGapFrames == 0)
    assertFalse("Stair descent should not trigger FALLING or PRECISION_LAND jitter", sawFalling)
  }

  @Test
  fun `05 tall blocks and vertical walls remain solid without automatic wall climbing`() {
    clearToFlatArena()
    engine.platforms.add(Platform("mid_block", x = 12f, y = 0.55f, width = 2.0f, height = 0.55f, kind = PlatformKind.ROOFTOP))
    engine.obstacles.add(Obstacle("crate_block", x = 18f, y = 0f, width = 1.2f, height = 1.10f, kind = ObstacleKind.BREAKABLE_CRATE))

    engine.px = 9.0f
    engine.py = 0f
    engine.input.moveRight = true
    engine.input.sprint = true
    stepFixed(90)

    assertEquals("0.55m block must remain impassable to walking/sprinting without jump/parkour", 0f, engine.py, 0.02f)
    assertTrue("Player must stop cleanly outside 0.55m wall (px=${engine.px})", engine.px <= 12f - PhysicsConfig.PLAYER_HALF_WIDTH + 0.01f)

    // Test tall solid obstacle
    engine.input.moveRight = false
    engine.vx = 0f
    engine.px = 16.0f
    engine.py = 0f
    engine.input.moveRight = true
    stepFixed(60)
    assertEquals("1.10m solid obstacle must remain impassable on foot", 0f, engine.py, 0.02f)
    assertTrue("Player must stop cleanly against obstacle face (px=${engine.px})", engine.px <= 18f - PhysicsConfig.PLAYER_HALF_WIDTH + 0.01f)
  }

  @Test
  fun `06 overhead headroom obstruction blocks standing step up while low crouch step fits`() {
    clearToFlatArena()
    engine.platforms.add(Platform("step_low", x = 11f, y = 0.28f, width = 4f, height = 0.28f, kind = PlatformKind.ROOFTOP))
    // Ceiling bottom at 1.65f -> only 1.37m clearance above 0.28f step (standing height 1.78m won't fit, crouch height 0.98m will)
    engine.platforms.add(Platform("low_soffit", x = 10.6f, y = 2.65f, width = 5f, height = 1.0f, kind = PlatformKind.ROOFTOP))

    engine.px = 9.0f
    engine.py = 0f
    engine.input.moveRight = true
    stepFixed(90)
    assertEquals("Standing player must not step up into insufficient headroom", 0f, engine.py, 0.02f)
    assertTrue("Standing player should remain blocked before constrained step (px=${engine.px})", engine.px < 11f)

    // Now crouch/crawl: low profile height = 0.98m fits under 1.37m gap
    engine.input.crouch = true
    stepFixed(120)
    assertTrue("Crouching/crawling player should traverse low step cleanly beneath soffit (px=${engine.px}, py=${engine.py})", engine.px > 12.2f)
    assertEquals(0.28f, engine.py, 0.02f)
  }

  @Test
  fun `07 raised platform edge approach clears grounded promptly and prevents unsupported floating`() {
    clearToFlatArena()
    engine.platforms.add(Platform("elevated_roof", x = 6f, y = 2.2f, width = 6f, height = 2.2f, kind = PlatformKind.ROOFTOP))
    engine.px = 9.5f
    engine.py = 2.2f
    engine.groundPlatformId = "elevated_roof"
    engine.input.moveRight = true

    var droppedFrame = -1
    var unsupportedGrounded = false
    for (f in 0 until 150) {
      stepFixed(1)
      if (engine.grounded && engine.py > 0.1f && engine.px - (PhysicsConfig.PLAYER_HALF_WIDTH - 0.02f) >= 12.0f) {
        unsupportedGrounded = true
      }
      if (!engine.grounded && droppedFrame < 0) {
        droppedFrame = f
        assertEquals(PlayerState.FALLING, engine.playerState)
      }
    }

    assertFalse("Player must never remain grounded beyond platform edge without support", unsupportedGrounded)
    assertTrue("Player must drop off raised platform edge promptly", droppedFrame >= 0)
    assertTrue("Player should land cleanly on lower floor after leaving ledge", engine.grounded && engine.py <= 0.02f)
  }

  @Test
  fun `08 adjacent flush and stepped platform seams traverse seamlessly without snagging`() {
    clearToFlatArena()
    engine.platforms.add(Platform("seam_a", x = 8f, y = 1.5f, width = 5f, height = 0.45f, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("seam_b", x = 13f, y = 1.5f, width = 5f, height = 0.45f, kind = PlatformKind.ROOFTOP))
    engine.platforms.add(Platform("seam_c", x = 18f, y = 1.74f, width = 10f, height = 0.69f, kind = PlatformKind.ROOFTOP))

    engine.px = 9.0f
    engine.py = 1.5f
    engine.groundPlatformId = "seam_a"
    engine.input.moveRight = true
    engine.input.sprint = true

    for (f in 0 until 120) {
      stepFixed(1)
      assertTrue("Player crossing flush & stepped seams must remain grounded on frame $f", engine.grounded)
      if (f >= 4) {
        assertTrue("Velocity should remain positive across seams on frame $f (vx=${engine.vx})", engine.vx > 0.5f)
      }
    }

    assertTrue("Player should cross all three connected platforms cleanly (px=${engine.px})", engine.px in 20.5f..27.5f)
    assertEquals(1.74f, engine.py, 0.02f)
    assertEquals("seam_c", engine.groundPlatformId)
  }

  @Test
  fun `09 stair and platform traversal stays consistent across 30hz 60hz and 120hz`() {
    fun runStairTrial(dt: Float, totalTime: Float): Pair<Float, Float> {
      clearToFlatArena()
      engine.platforms.add(Platform("s1", x = 10f, y = 0.25f, width = 1.5f, height = 0.25f, kind = PlatformKind.ROOFTOP))
      engine.platforms.add(Platform("s2", x = 11.5f, y = 0.50f, width = 1.5f, height = 0.50f, kind = PlatformKind.ROOFTOP))
      engine.platforms.add(Platform("s3", x = 13.0f, y = 0.75f, width = 12.0f, height = 0.75f, kind = PlatformKind.ROOFTOP))
      engine.px = 7.0f
      engine.py = 0f
      engine.input.moveRight = true
      val steps = (totalTime / dt).toInt()
      repeat(steps) { engine.step(dt) }
      engine.input.moveRight = false
      return engine.px to engine.py
    }

    val (x30, y30) = runStairTrial(1f / 30f, 2.5f)
    val (x60, y60) = runStairTrial(1f / 60f, 2.5f)
    val (x120, y120) = runStairTrial(1f / 120f, 2.5f)

    assertEquals(0.75f, y60, 0.02f)
    assertEquals(y60, y30, 0.02f)
    assertEquals(y60, y120, 0.02f)
    assertTrue("30Hz/60Hz distance drift must stay tiny ($x30 vs $x60)", abs(x30 - x60) < 0.35f)
    assertTrue("120Hz/60Hz distance drift must stay tiny ($x120 vs $x60)", abs(x120 - x60) < 0.20f)
  }

  @Test
  fun `10 moving crane carries grounded rider without dragging unattached nearby player`() {
    clearToFlatArena()
    val crane =
      Platform(
        id = "crane_stage2",
        x = 10f,
        y = 3.0f,
        width = 5.0f,
        height = 0.6f,
        kind = PlatformKind.CRANE_MOVING,
        moveAmpX = 2.8f,
        moveAmpY = 0.45f,
        moveSpeed = 1.8f,
      )
    engine.platforms.add(crane)

    // Adjacent fixed platform right at same Y edge: standing on fixed platform must NOT be pulled by crane
    engine.platforms.add(Platform("fixed_dock", x = 7.0f, y = 3.0f, width = 3.2f, height = 3.0f, kind = PlatformKind.ROOFTOP))
    engine.px = 8.5f
    engine.py = 3.0f
    engine.groundPlatformId = "fixed_dock"
    stepFixed(20)
    assertEquals("Player standing on fixed dock must not drift with neighboring crane", 8.5f, engine.px, 0.01f)

    // Place player onto crane and track carrier motion
    val liveCrane = engine.platforms.first { it.id == "crane_stage2" }
    engine.px = liveCrane.x + liveCrane.width * 0.5f
    engine.py = liveCrane.top
    engine.groundPlatformId = "crane_stage2"
    val startPx = engine.px
    val startCraneX = liveCrane.x

    stepFixed(25)
    val endCrane = engine.platforms.first { it.id == "crane_stage2" }
    val craneDx = endCrane.x - startCraneX
    assertTrue("Moving crane should move visibly", abs(craneDx) > 0.35f)
    assertEquals("Player riding crane should match crane X delta", startPx + craneDx, engine.px, 0.05f)
    assertEquals("Player riding crane should stay flush with crane top", endCrane.top, engine.py, 0.03f)
    assertTrue(engine.grounded)
  }

  @Test
  fun `11 ladder attachment enforces proximity center alignment and rejects distant input`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lad_1", x = 14.0f, y = 3.5f, width = 1.1f, height = 3.5f, kind = PlatformKind.LADDER))

    // Distant player (well outside ladder +/-0.24m tolerance) pressing up/interact must NOT teleport onto ladder
    engine.px = 12.8f
    engine.py = 0f
    engine.input.joystickY = -0.9f
    engine.input.triggerInteract()
    stepFixed(5)
    assertNotEquals("Distant player must not snap onto ladder", PlayerState.CLIMBING, engine.playerState)

    // Near player slightly offset from center attaches smoothly without 1-frame snap
    engine.px = 14.12f
    engine.py = 0f
    engine.input.joystickY = -0.9f
    stepFixed(1)
    assertEquals(PlayerState.CLIMBING, engine.playerState)
    val ladderCenter = 14.55f
    assertTrue("First climbing frame should converge smoothly rather than teleporting to center", engine.px in 14.12f..ladderCenter)

    stepFixed(18)
    assertEquals("Climbing should align horizontally to ladder center", ladderCenter, engine.px, 0.03f)
  }

  @Test
  fun `12 ladder climbing up down and stationary rung hold freezes animation and position`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lad_climb", x = 14.0f, y = 4.0f, width = 1.1f, height = 4.0f, kind = PlatformKind.LADDER))
    engine.px = 14.55f
    engine.py = 0f

    // Climb UP
    engine.input.joystickY = -0.9f
    stepFixed(24)
    assertEquals(PlayerState.CLIMBING, engine.playerState)
    val midUpY = engine.py
    assertTrue("Player should climb cleanly upward (midUpY=$midUpY)", midUpY in 1.2f..3.0f)

    // Release input -> must hold exact rung motionless AND freeze animation pose
    engine.input.joystickY = 0f
    engine.input.crouch = false
    engine.input.releaseJump()
    stepFixed(2)
    val holdY = engine.py
    val holdPhase = engine.ladderClimbPhase
    val holdPose =
      StickmanRig.poseForPlayer(
        engine.playerState,
        engine.animTime,
        engine.vx,
        engine.vy,
        climbPhase = engine.ladderClimbPhase,
      )
    stepFixed(30)
    val afterHoldPose =
      StickmanRig.poseForPlayer(
        engine.playerState,
        engine.animTime,
        engine.vx,
        engine.vy,
        climbPhase = engine.ladderClimbPhase,
      )

    assertEquals(PlayerState.CLIMBING, engine.playerState)
    assertEquals("Stationary rung hold must keep Y exact", holdY, engine.py, 0.0001f)
    assertEquals("Stationary rung hold must freeze climbPhase", holdPhase, engine.ladderClimbPhase, 0.0001f)
    assertEquals("Stationary arm shoulder must not animate when idle on ladder", holdPose.shoulderL, afterHoldPose.shoulderL, 0.0001f)
    assertEquals("Stationary hip angle must not animate when idle on ladder", holdPose.hipR, afterHoldPose.hipR, 0.0001f)

    // Climb DOWN
    engine.input.joystickY = 0.9f
    stepFixed(15)
    assertTrue("Downward input must descend ladder (${engine.py} < $holdY)", engine.py < holdY - 0.5f)
    assertNotEquals("Climbing displacement must advance climbPhase", holdPhase, engine.ladderClimbPhase, 0.01f)
  }

  @Test
  fun `13 ladder overhead ceiling blocks upward climb cleanly without clipping`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lad_ceil", x = 14.0f, y = 4.0f, width = 1.1f, height = 4.0f, kind = PlatformKind.LADDER))
    // Solid ceiling slab spanning over ladder with underside at y = 2.60f
    engine.platforms.add(Platform("ceil_slab", x = 12.0f, y = 3.4f, width = 6.0f, height = 0.8f, kind = PlatformKind.ROOFTOP))

    engine.px = 14.55f
    engine.py = 0f
    engine.input.joystickY = -0.9f
    stepFixed(90)

    assertEquals(PlayerState.CLIMBING, engine.playerState)
    val maxHeadY = engine.py + PhysicsConfig.PLAYER_STAND_HEIGHT - PhysicsConfig.STEP_HEADROOM_MARGIN
    assertTrue("Overhead ceiling must stop upward climb cleanly (head=$maxHeadY <= bottom=2.60)", maxHeadY <= 2.61f)
  }

  @Test
  fun `14 ladder top exit lands flush on supporting platform without floating or regrab loop`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lad_top_plat", x = 13.0f, y = 2.25f, width = 1.1f, height = 2.25f, kind = PlatformKind.LADDER))
    engine.platforms.add(Platform("upper_esc", x = 13.6f, y = 2.25f, width = 6.2f, height = 0.45f, kind = PlatformKind.FIRE_ESCAPE))

    engine.px = 13.55f
    engine.py = 0f
    engine.input.joystickY = -0.9f
    stepFixed(60) // ~1.0s at 4.6 m/s exceeds 2.25m and reaches top exit

    assertTrue("Player must dismount ladder grounded onto supporting top platform", engine.grounded)
    assertEquals("Top exit Y must match platform top without +0.06m float", 2.25f, engine.py, 0.005f)
    assertEquals("upper_esc", engine.groundPlatformId)
    assertNotEquals("Holding Up briefly after top exit must not regrab immediately", PlayerState.CLIMBING, engine.playerState)

    // Hold Up a few more frames: still must not enter re-grab loop
    stepFixed(12)
    assertNotEquals("Player at platform top must not loop back into CLIMBING when holding Up", PlayerState.CLIMBING, engine.playerState)
  }

  @Test
  fun `15 open top freestanding ladder holds top rung safely without fake grounded state`() {
    clearToFlatArena()
    // Freestanding open-top ladder with no supporting platform within +/-0.18m of top (y=3.6f)
    engine.platforms.add(Platform("open_lad", x = 15.0f, y = 3.6f, width = 1.1f, height = 3.6f, kind = PlatformKind.LADDER))

    engine.px = 15.55f
    engine.py = 0f
    engine.input.joystickY = -0.9f
    stepFixed(75)

    assertEquals(PlayerState.CLIMBING, engine.playerState)
    assertFalse("Open-top ladder hold must NOT fabricate grounded=true in mid-air", engine.grounded)
    assertEquals(3.6f, engine.py, 0.02f)
  }

  @Test
  fun `16 ladder bottom exit lands grounded on floor or drops cleanly on open bottom`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lad_floor", x = 14.0f, y = 3.0f, width = 1.1f, height = 3.0f, kind = PlatformKind.LADDER))

    engine.px = 14.55f
    engine.py = 1.2f
    engine.grounded = false
    engine.playerState = PlayerState.CLIMBING
    engine.input.joystickY = 0.9f
    stepFixed(35)

    assertTrue("Bottom exit onto floor should restore grounded=true", engine.grounded)
    assertEquals(0f, engine.py, 0.01f)
    assertNotEquals(PlayerState.CLIMBING, engine.playerState)

    // Open-bottom ladder ending at y=2.0f with no floor at y=2.0f
    clearToFlatArena()
    engine.platforms.add(Platform("open_bottom_lad", x = 18.0f, y = 4.5f, width = 1.1f, height = 2.5f, kind = PlatformKind.LADDER))
    engine.px = 18.55f
    engine.py = 2.8f
    engine.grounded = false
    engine.playerState = PlayerState.CLIMBING
    engine.input.joystickY = 0.9f
    stepFixed(20)

    assertFalse("Open-bottom exit must release into air rather than floating grounded", engine.grounded)
    assertEquals(PlayerState.FALLING, engine.playerState)
    stepFixed(45)
    assertTrue("After open-bottom drop, player should fall onto lower floor cleanly", engine.grounded && engine.py <= 0.02f)
  }

  @Test
  fun `17 ladder top platform climb down attaches cleanly while crouch jump preserves one way drop through`() {
    clearToFlatArena()
    engine.platforms.add(Platform("lad_down", x = 13.0f, y = 2.25f, width = 1.1f, height = 2.25f, kind = PlatformKind.LADDER))
    engine.platforms.add(Platform("esc_top", x = 13.6f, y = 2.25f, width = 6.2f, height = 0.45f, kind = PlatformKind.FIRE_ESCAPE))

    // Climb down from top platform edge
    engine.px = 13.80f
    engine.py = 2.25f
    engine.grounded = true
    engine.groundPlatformId = "esc_top"
    engine.input.crouch = true
    stepFixed(15)

    assertEquals(PlayerState.CLIMBING, engine.playerState)
    assertTrue("Climbing down from top platform should descend below 2.25f (py=${engine.py})", engine.py < 2.0f)

    // Crouch + Jump at the same spot must still trigger one-way DROP_DOWN rather than ladder climb
    engine.input.crouch = false
    engine.px = 13.80f
    engine.py = 2.25f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.groundPlatformId = "esc_top"
    engine.playerState = PlayerState.IDLE
    engine.ladderRegrabCooldown = 0f
    engine.input.crouch = true
    engine.input.triggerJump()
    stepFixed(2)
    assertNotEquals("Crouch+Jump on one-way platform over ladder must preserve drop-through", PlayerState.CLIMBING, engine.playerState)
  }

  @Test
  fun `18 ladder horizontal step off to overlapping mid platform and jump dismount cooldown`() {
    clearToFlatArena()
    engine.platforms.add(Platform("tall_lad", x = 20.0f, y = 3.6f, width = 1.1f, height = 3.4f, kind = PlatformKind.LADDER))
    engine.platforms.add(Platform("mid_step_plat", x = 19.7f, y = 2.0f, width = 3.6f, height = 0.45f, kind = PlatformKind.FIRE_ESCAPE))

    // Horizontal step-off onto overlapping mid platform
    engine.px = 20.55f
    engine.py = 2.02f
    engine.grounded = false
    engine.playerState = PlayerState.CLIMBING
    engine.input.moveRight = true
    stepFixed(10)

    assertTrue("Horizontal push past mid platform should step off cleanly grounded", engine.grounded)
    assertEquals(2.0f, engine.py, 0.05f)
    assertEquals("mid_step_plat", engine.groundPlatformId)
    assertNotEquals(PlayerState.CLIMBING, engine.playerState)

    // Jump kick-off from ladder sets regrab cooldown so holding Up won't immediately snap back
    engine.input.moveRight = false
    engine.px = 20.55f
    engine.py = 1.4f
    engine.grounded = false
    engine.groundPlatformId = null
    engine.ladderRegrabCooldown = 0f
    engine.playerState = PlayerState.CLIMBING
    engine.input.moveRight = true
    engine.input.triggerJump()
    stepFixed(2)
    assertNotEquals(PlayerState.CLIMBING, engine.playerState)
    assertTrue("Jump kick-off from ladder should give upward & outward launch", engine.vy > 3.0f && engine.vx > 3.0f)
    assertTrue(engine.ladderRegrabCooldown > 0.1f)
  }

  @Test
  fun `19 chapter 1 real geometry ladder fire escape mid step and crane traversal`() {
    // Verify real Chapter 1 fire escape ladder (p_ladder_1 -> p_fire_esc_1)
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
    engine.enemies.clear()

    engine.px = 13.55f
    engine.py = 0f
    engine.grounded = true
    engine.input.joystickY = -0.95f
    stepFixed(60)
    assertTrue("Chapter 1 p_ladder_1 climb must place player grounded on p_fire_esc_1", engine.grounded)
    assertEquals(2.25f, engine.py, 0.02f)
    assertEquals("p_fire_esc_1", engine.groundPlatformId)

    // Verify real Chapter 1 ladder 2 (p_ladder_2) + mid fire escape (p_step_up)
    engine.input.joystickY = 0f
    engine.px = 110.05f
    engine.py = 0.2f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.ladderRegrabCooldown = 0f
    engine.input.joystickY = -0.95f
    stepFixed(65)
    assertEquals("Open-top p_ladder_2 should reach and hold top rung safely", PlayerState.CLIMBING, engine.playerState)
    assertEquals(3.6f, engine.py, 0.05f)
    assertFalse(engine.grounded)

    // Verify real Chapter 1 moving crane (p_crane) carrying
    val crane = engine.platforms.first { it.id == "p_crane" }
    engine.input.joystickY = 0f
    engine.px = crane.x + crane.width * 0.5f
    engine.py = crane.top
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.groundPlatformId = "p_crane"
    engine.playerState = PlayerState.IDLE
    val craneStartX = crane.x
    val playerStartX = engine.px
    stepFixed(25)
    val craneAfter = engine.platforms.first { it.id == "p_crane" }
    assertEquals(playerStartX + (craneAfter.x - craneStartX), engine.px, 0.06f)
    assertEquals(craneAfter.top, engine.py, 0.03f)
    assertTrue(engine.grounded)
  }
}
