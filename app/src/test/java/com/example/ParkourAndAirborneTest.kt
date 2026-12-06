package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.CollectibleKind
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.physics.CollisionSystem
import com.example.game.physics.PhysicsConfig
import com.example.game.renderer.StickmanRig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ParkourAndAirborneTest {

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
    resetFlatArena()
  }

  private fun resetFlatArena() {
    engine.enemies.clear()
    engine.obstacles.clear()
    engine.platforms.clear()
    engine.platforms.add(
      Platform(
        id = "arena_floor",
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
    engine.ledgeGrabCooldown = 0f
    engine.dropThroughTimer = 0f
    engine.gaitPhase = 0f
    engine.input.resetAll()
    StickmanRig.clearPoseCache()
    stepFixed(2)
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  private fun triggerJump(held: Boolean = true) {
    engine.input.triggerJump()
    engine.input.jumpHeld = held
  }

  @Test
  fun `01 jump initiates cleanly from WALK RUN and SPRINT while blocking locked air jump and repeated takeoff`() {
    val takeoffConfigs =
      listOf(
        Triple(0.45f, false, PlayerState.JUMP),
        Triple(0.80f, false, PlayerState.LONG_JUMP),
        Triple(1.0f, true, PlayerState.FRONT_FLIP),
      )
    for ((stick, sprint, expectedTakeoff) in takeoffConfigs) {
      resetFlatArena()
      engine.input.joystickX = stick
      engine.input.sprint = sprint
      stepFixed(45)
      val groundVx = engine.vx
      assertTrue("Player must build forward ground speed before takeoff ($groundVx)", groundVx > 1.8f)

      triggerJump(held = true)
      engine.step(PhysicsConfig.FIXED_DT)
      assertFalse("Must leave ground cleanly on takeoff", engine.grounded)
      assertEquals(expectedTakeoff, engine.playerState)
      assertTrue("Horizontal velocity must carry through takeoff", engine.vx >= groundVx * 0.90f)

      // Mid-air extra jump must be rejected when double-jump skill is locked
      stepFixed(6)
      val vyBeforeDeniedAirJump = engine.vy
      triggerJump(held = true)
      engine.step(PhysicsConfig.FIXED_DT)
      assertTrue(
        "Locked double-jump must reject secondary mid-air jump impulse (${engine.vy} vs $vyBeforeDeniedAirJump)",
        engine.vy < vyBeforeDeniedAirJump + 0.1f,
      )
    }

    // Even when double jump is unlocked, a 3rd jump in one airtime sequence must be rejected
    val tok = engine.collectibles.first { it.kind == CollectibleKind.UPGRADE_TOKEN }
    engine.px = tok.x
    engine.py = tok.y - 0.8f
    stepFixed(2)
    assertTrue(engine.purchaseUpgrade("double_jump"))
    resetFlatArena()
    triggerJump(held = true)
    stepFixed(8)
    engine.input.releaseJump()
    triggerJump(held = true) // allowed 2nd jump (airJumpsUsed = 1)
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(1, engine.airJumpsUsed)
    stepFixed(6)
    val vyBeforeThirdJump = engine.vy
    engine.input.releaseJump()
    triggerJump(held = true)
    engine.step(PhysicsConfig.FIXED_DT)
    assertTrue("Third jump in same airborne phase must never fire", engine.vy < vyBeforeThirdJump + 0.1f)
  }

  @Test
  fun `02 low overhead ceiling blocks jump initiation and mid-air ceiling collision zeroes vy cleanly`() {
    // 1. Low duct directly above player suppresses jump initiation
    engine.obstacles.add(
      Obstacle("low_duct", x = 18f, y = 1.25f, width = 4f, height = 1.2f, kind = ObstacleKind.SLIDE_OVERHEAD)
    )
    engine.input.crouch = true
    stepFixed(4)
    assertEquals(PlayerState.CROUCH, engine.playerState)
    engine.input.crouch = false
    stepFixed(2)

    triggerJump(held = true)
    engine.step(PhysicsConfig.FIXED_DT)
    assertTrue("Player under low ceiling must stay grounded instead of jumping through overhead", engine.grounded)
    assertEquals(0f, engine.vy, 0.01f)

    // 2. High overhead ceiling stops rising jump smoothly at soffit without clipping or sticking
    resetFlatArena()
    engine.platforms.add(
      Platform("high_roof", x = 17f, y = 2.8f, width = 6f, height = 1.0f, kind = PlatformKind.ROOFTOP)
    )
    val roofBottom = 2.8f - 1.0f // 1.8m overhead
    val maxHeadY = roofBottom - PhysicsConfig.PLAYER_STAND_HEIGHT
    triggerJump(held = true)
    var hitRoof = false
    var maxObservedPy = 0f
    repeat(60) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.py > maxObservedPy) maxObservedPy = engine.py
      if (!engine.grounded && engine.vy <= 0f) hitRoof = true
      if (hitRoof && engine.grounded) return@repeat
    }
    assertTrue("Must deflect downward off ceiling cleanly", hitRoof)
    assertTrue("Body must never clip above ceiling soffit (maxPy=$maxObservedPy vs $maxHeadY)", maxObservedPy <= maxHeadY + 0.02f)
    assertTrue("Must land cleanly back on floor after ceiling deflection", engine.grounded)
  }

  @Test
  fun `03 airborne momentum persists on stick release and steers smoothly unlike ground deceleration`() {
    engine.input.joystickX = 0.80f
    stepFixed(50)
    triggerJump(held = true)
    stepFixed(6)
    val airVxAtRelease = engine.vx
    assertTrue(airVxAtRelease > 5.0f)

    // Release stick mid-air: air drag preserves forward momentum (~79% over 0.2s) rather than ground-braking (~15%)
    engine.input.joystickX = 0f
    stepFixed(12)
    assertFalse(engine.grounded)
    val retainedAirVx = engine.vx
    assertTrue(
      "Releasing direction in mid-air must preserve strong inertia via gentle drag ($retainedAirVx vs $airVxAtRelease)",
      retainedAirVx > airVxAtRelease * 0.75f,
    )

    resetFlatArena()
    engine.input.joystickX = 0.80f
    stepFixed(50)
    engine.input.joystickX = 0f
    stepFixed(12)
    assertTrue(
      "Airborne inertia ($retainedAirVx) must persist far longer than grounded stopping ($engine.vx)",
      retainedAirVx > engine.vx * 2.5f,
    )

    // Compare airborne directional accel vs ground directional accel from standstill over 0.20s (12 frames)
    resetFlatArena()
    engine.input.joystickX = 0.8f
    stepFixed(12)
    val groundGain12 = engine.vx

    resetFlatArena()
    triggerJump(held = true)
    stepFixed(2)
    engine.input.joystickX = 0.8f
    stepFixed(12)
    val airGain12 = engine.vx
    assertTrue(
      "Airborne horizontal steering acceleration ($airGain12) must be noticeably gentler than grounded traction ($groundGain12)",
      airGain12 < groundGain12 * 0.86f,
    )
  }

  @Test
  fun `04 stationary high jump lands in precision land instead of uncommanded roll and extreme fall triggers hard recovery`() {
    // Stationary HIGH_JUMP (~3.05m, impact ~ -9.78 m/s): must land in PRECISION_LAND cleanly, not spontaneously roll
    engine.input.crouch = true
    stepFixed(3)
    triggerJump(held = true)
    engine.step(PhysicsConfig.FIXED_DT)
    engine.input.crouch = false
    assertEquals(PlayerState.HIGH_JUMP, engine.playerState)

    var landedState: PlayerState? = null
    repeat(120) { frame ->
      engine.step(PhysicsConfig.FIXED_DT)
      if (frame > 5 && engine.grounded && landedState == null) {
        landedState = engine.playerState
        return@repeat
      }
    }
    assertEquals(
      "Stationary vertical high jump without horizontal roll input should stabilize in PRECISION_LAND",
      PlayerState.PRECISION_LAND,
      landedState,
    )

    // Extreme stationary drop (> 6m -> impact < -12.8 m/s) triggers HARD_RECOVERY
    resetFlatArena()
    engine.py = 11.5f
    engine.vy = -1.0f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING
    var hardLanded = false
    repeat(120) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.grounded && engine.playerState == PlayerState.HARD_RECOVERY) {
        hardLanded = true
        return@repeat
      }
    }
    assertTrue("Extreme un-cushioned fall must enter HARD_RECOVERY on impact", hardLanded)

    // Low 0.35m step-off drop recovers cleanly without roll or hard recovery stun
    resetFlatArena()
    engine.py = 0.35f
    engine.vy = 0f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING
    stepFixed(30)
    assertTrue(engine.grounded)
    assertEquals(PlayerState.IDLE, engine.playerState)
  }

  @Test
  fun `05 exit from landing recovery or roll with walk run stick transitions without one-frame IDLE flash`() {
    // 1. HARD_RECOVERY -> RUN directly when holding stick
    engine.playerState = PlayerState.HARD_RECOVERY
    engine.stateDuration = 0.20f
    engine.stateTimer = 0.05f
    engine.grounded = true
    engine.vx = 1.2f
    engine.input.joystickX = 0.80f
    var flashedIdle = false
    repeat(8) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.playerState == PlayerState.IDLE) flashedIdle = true
    }
    assertFalse("Exiting HARD_RECOVERY with stick held must not flash IDLE for a frame", flashedIdle)
    assertTrue("Must exit directly into locomotion state (${engine.playerState})", engine.playerState == PlayerState.WALK || engine.playerState == PlayerState.RUN)

    // 2. LANDING_ROLL mid-roll opposite stick damps roll rather than reversing heading mid-somersault
    resetFlatArena()
    engine.playerState = PlayerState.LANDING_ROLL
    engine.stateDuration = 0.34f
    engine.stateTimer = 0.28f
    engine.facingRight = true
    engine.vx = 7.5f
    engine.input.joystickX = -0.85f
    stepFixed(4)
    assertTrue("Mid-roll opposite stick must slow roll without backward teleport flip (${engine.vx})", engine.vx >= 0f)
    assertTrue("Roll facing must stay forward during committed somersault", engine.facingRight)

    // 3. Repeated jump-land cycles preserve exact ground elevation without drift
    resetFlatArena()
    val startY = engine.py
    repeat(4) {
      triggerJump(held = true)
      stepFixed(95)
      assertTrue(engine.grounded)
      assertEquals("Repeated jump landing Y must stay exact at $startY", startY, engine.py, 0.0005f)
    }
  }

  @Test
  fun `06 vault and kong vault elevate physically over barrier tops without floor ghosting or hanging`() {
    // 1. Standard 1.05m VAULT_BARRIER -> VAULT physically clears obstacle top
    val lowObs = Obstacle("v_low", x = 22.0f, y = 0f, width = 1.1f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER)
    engine.obstacles.add(lowObs)
    engine.px = lowObs.x - 1.0f
    engine.py = 0f
    engine.input.joystickX = 0.78f
    stepFixed(4)
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.VAULT, engine.playerState)

    var maxPyDuringVault = 0f
    var exited = false
    repeat(40) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.py > maxPyDuringVault) maxPyDuringVault = engine.py
      if (engine.playerState != PlayerState.VAULT && !exited) {
        exited = true
      }
    }
    assertTrue(
      "Vault trajectory must physically clear 1.05m obstacle height (maxPy=$maxPyDuringVault)",
      maxPyDuringVault >= lowObs.y + lowObs.height - 0.08f,
    )
    assertTrue("Vault must finish within duration and clear right past obstacle (px=${engine.px})", exited && engine.px > lowObs.x + lowObs.width)
    assertNotEquals("Exiting vault while holding run stick must not flash IDLE", PlayerState.IDLE, engine.playerState)

    // 2. Taller 1.25m barrier -> VAULT_TWO_HAND (Kong vault) clears cleanly
    resetFlatArena()
    val tallObs = Obstacle("v_kong", x = 22.0f, y = 0f, width = 1.15f, height = 1.25f, kind = ObstacleKind.VAULT_BARRIER)
    engine.obstacles.add(tallObs)
    engine.px = tallObs.x - 1.0f
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.VAULT_TWO_HAND, engine.playerState)

    var maxKongPy = 0f
    repeat(45) {
      engine.step(PhysicsConfig.FIXED_DT)
      if (engine.py > maxKongPy) maxKongPy = engine.py
    }
    assertTrue("Kong vault must lift above 1.25m tall obstacle (maxKongPy=$maxKongPy)", maxKongPy >= tallObs.height - 0.08f)
    assertTrue("Player must end cleanly past tall obstacle", engine.px > tallObs.x + tallObs.width)
  }

  @Test
  fun `07 vault validation rejects invalid heights overhangs and coyote bypasses while isolating non-vaulted obstacles`() {
    // 1. Too-low curb (0.25m) or SLIDE_OVERHEAD must fall back to SLIDE rather than VAULT
    engine.obstacles.add(Obstacle("tiny_curb", x = 22.0f, y = 0f, width = 0.8f, height = 0.25f, kind = ObstacleKind.BREAKABLE_CRATE))
    engine.px = 21.1f
    engine.input.joystickX = 0.78f
    stepFixed(3)
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertNotEquals("0.25m curb is step-up geometry and must not trigger VAULT", PlayerState.VAULT, engine.playerState)

    // 2. Ceiling overhang directly above VAULT_BARRIER blocks VAULT cleanly
    resetFlatArena()
    engine.obstacles.add(Obstacle("low_obs", x = 22.0f, y = 0f, width = 1.1f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER))
    engine.platforms.add(Platform("roof_overhang", x = 21.0f, y = 2.65f, width = 3.5f, height = 0.9f, kind = PlatformKind.ROOFTOP))
    engine.px = 21.1f
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertNotEquals("Overhead clearance violation must suppress VAULT", PlayerState.VAULT, engine.playerState)

    // 3. Coyote jump cannot hijack active VAULT state, and secondary obstacle ahead still blocks player
    resetFlatArena()
    val vObs = Obstacle("v_first", x = 22.0f, y = 0f, width = 1.0f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER)
    val wallCrate = Obstacle("solid_wall_far", x = 25.2f, y = 0f, width = 1.5f, height = 2.8f, kind = ObstacleKind.HIGH_CLIMB_BLOCK)
    engine.obstacles.add(vObs)
    engine.obstacles.add(wallCrate)
    engine.px = 21.1f
    engine.coyoteTimer = 0.13f
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.VAULT, engine.playerState)
    assertEquals("Coyote timer must clear on vault entry", 0f, engine.coyoteTimer, 0.001f)

    triggerJump(held = true)
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals("Jump input mid-vault must not hijack VAULT into JUMP", PlayerState.VAULT, engine.playerState)

    // 4. Interrupted mid-vault overlap resolution keeps player non-overlapping with vaulted obstacle
    resetFlatArena()
    val stuckObs = Obstacle("v_mid", x = 22.0f, y = 0f, width = 1.4f, height = 1.05f, kind = ObstacleKind.VAULT_BARRIER)
    engine.obstacles.add(stuckObs)
    engine.px = 21.1f
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.VAULT, engine.playerState)
    // Simulate premature vault timer end right in the middle of the obstacle box
    engine.px = 22.7f
    engine.py = 0.25f
    engine.stateTimer = 0.001f
    engine.step(PhysicsConfig.FIXED_DT)
    val overlapsStuck =
      engine.px + PhysicsConfig.PLAYER_HALF_WIDTH > stuckObs.x + 0.01f &&
        engine.px - PhysicsConfig.PLAYER_HALF_WIDTH < stuckObs.x + stuckObs.width - 0.01f &&
        engine.py < stuckObs.y + stuckObs.height - 0.01f
    assertFalse("Post-vault overlap safety must push player out of interrupted obstacle box", overlapsStuck)
  }

  @Test
  fun `08 ledge grab drop-through cooldown and high-climb headroom verification work without regrab loops`() {
    // 1. Ledge grab release with down input enforces cooldown and drops cleanly without instant re-grab
    engine.platforms.add(Platform("high_ledge", x = 24.0f, y = 4.0f, width = 5.0f, height = 1.0f, kind = PlatformKind.ROOFTOP))
    engine.px = 23.45f
    engine.py = 2.48f
    engine.vy = -0.5f
    engine.grounded = false
    engine.playerState = PlayerState.FALLING
    engine.input.joystickX = 0.85f
    stepFixed(2)
    assertEquals(PlayerState.LEDGE_GRAB, engine.playerState)

    engine.input.joystickX = 0f
    engine.input.crouch = true
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.FALLING, engine.playerState)
    assertTrue("Releasing ledge must start regrab cooldown", engine.ledgeGrabCooldown > 0.1f)

    // Immediately pressing back toward ledge during cooldown must not re-snap to LEDGE_GRAB
    engine.input.crouch = false
    engine.input.joystickX = 0.9f
    stepFixed(2)
    assertNotEquals("Must not immediately re-grab ledge during release cooldown", PlayerState.LEDGE_GRAB, engine.playerState)

    // 2. HIGH_CLIMB_BLOCK validates headroom clearance above block before starting LEDGE_CLIMB
    resetFlatArena()
    val climbObs = Obstacle("hc_1", x = 22.0f, y = 0f, width = 1.4f, height = 1.7f, kind = ObstacleKind.HIGH_CLIMB_BLOCK)
    val blockingRoof = Platform("tight_cap", x = 21.5f, y = 2.95f, width = 3.0f, height = 0.6f, kind = PlatformKind.ROOFTOP) // bottom = 2.35 -> only 0.65m headroom
    engine.obstacles.add(climbObs)
    engine.platforms.add(blockingRoof)
    engine.px = climbObs.x - 0.9f
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertNotEquals("Insufficient top headroom must block HIGH_CLIMB_BLOCK climb-up", PlayerState.LEDGE_CLIMB, engine.playerState)

    // Remove blocking roof -> clean climb finishes grounded atop obstacle
    engine.platforms.remove(blockingRoof)
    engine.px = climbObs.x - 0.9f
    engine.py = 0f
    engine.playerState = PlayerState.IDLE
    engine.grounded = true
    engine.input.triggerParkour()
    engine.step(PhysicsConfig.FIXED_DT)
    assertEquals(PlayerState.LEDGE_CLIMB, engine.playerState)
    stepFixed(25)
    assertTrue("Player must land atop HIGH_CLIMB_BLOCK after LEDGE_CLIMB", engine.grounded)
    assertEquals(climbObs.y + climbObs.height, engine.py, 0.01f)
  }

  @Test
  fun `09 aerial apex arm-leg continuity and vault leg tuck alignment preserve grounded physics authority`() {
    // 1. Apex shoulder + elbow continuity between RISING (vy=0.1) and FALLING (vy=-0.1)
    val risingApex = StickmanRig.poseForPlayer(PlayerState.RISING, 0.3f, 0f, 0.1f)
    val fallingApex = StickmanRig.poseForPlayer(PlayerState.FALLING, 0.3f, 0f, -0.1f)
    assertEquals("Apex shoulderL must match seamlessly", risingApex.shoulderL, fallingApex.shoulderL, 0.08f)
    assertEquals("Apex shoulderR must transition smoothly without 1-frame snap", risingApex.shoulderR, fallingApex.shoulderR, 0.12f)
    assertEquals("Apex elbowR must transition smoothly", risingApex.elbowR, fallingApex.elbowR, 0.08f)

    // 2. VAULT & VAULT_TWO_HAND keep knees/ankles tucked high near or above hip height at mid-vault peak
    val vaultPeakPose = StickmanRig.poseForPlayer(PlayerState.VAULT, 0.18f, 8.4f, 0.5f, progress = 0.5f)
    val vaultAnchors = StickmanRig.computeWorldSkeletonAnchors(10f, 1.1f, true, vaultPeakPose)
    assertTrue("Lead foot must stay lifted well clear during VAULT peak (${vaultAnchors.footLY})", vaultAnchors.footLY > 1.25f)
    assertTrue("Trail foot must stay lifted clear during VAULT peak (${vaultAnchors.footRY})", vaultAnchors.footRY > 1.15f)

    val kongPeakPose = StickmanRig.poseForPlayer(PlayerState.VAULT_TWO_HAND, 0.20f, 7.4f, 0.5f, progress = 0.5f)
    val kongAnchors = StickmanRig.computeWorldSkeletonAnchors(10f, 1.25f, true, kongPeakPose)
    assertTrue("Kong vault feet must tuck cleanly above 1.25m barrier (${kongAnchors.footLY}, ${kongAnchors.footRY})", kongAnchors.footLY > 1.35f && kongAnchors.footRY > 1.35f)

    // 3. Physics height switches cleanly to PLAYER_VAULT_HEIGHT during vaulting
    assertEquals(PhysicsConfig.PLAYER_VAULT_HEIGHT, CollisionSystem.playerHeightForState(PlayerState.VAULT), 0.001f)
    assertEquals(PhysicsConfig.PLAYER_VAULT_HEIGHT, CollisionSystem.playerHeightForState(PlayerState.VAULT_TWO_HAND), 0.001f)
  }
}
