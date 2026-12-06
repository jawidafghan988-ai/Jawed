package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.physics.PhysicsConfig
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhysicsEngineTest {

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
  }

  private fun clearToFlatArena() {
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.platforms.add(Platform("flat_floor", x = -10f, y = 0f, width = 80f, height = 10f, kind = PlatformKind.ROOFTOP))
    engine.minX = -8f
    engine.maxX = 68f
    engine.px = 5f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  @Test
  fun `01 idle stability on flat ground produces zero drift`() {
    clearToFlatArena()
    val startX = engine.px
    val startY = engine.py
    stepFixed(120) // 2.0 seconds idle
    assertTrue("Player must remain grounded on flat floor", engine.grounded)
    assertEquals(startX, engine.px, 0.0001f)
    assertEquals(startY, engine.py, 0.0001f)
    assertEquals(0f, engine.vx, 0.0001f)
    assertEquals(0f, engine.vy, 0.0001f)
  }

  @Test
  fun `02 acceleration and exponential deceleration curve behaves smoothly`() {
    clearToFlatArena()
    engine.input.joystickX = 0.7f
    stepFixed(6)
    val earlySpeed = engine.vx
    stepFixed(24)
    val steadySpeed = engine.vx
    assertTrue("Speed should ramp smoothly upward", earlySpeed > 1.0f && steadySpeed > earlySpeed)
    assertTrue("Speed should approach target run velocity ($steadySpeed)", steadySpeed in 4.8f..6.0f)

    engine.input.joystickX = 0f
    stepFixed(8)
    val slowingSpeed = engine.vx
    assertTrue("Exponential damping should reduce speed smoothly without instant snap", slowingSpeed in 0.2f..(steadySpeed - 0.1f))
    stepFixed(45)
    assertTrue("Player should come cleanly to rest", abs(engine.vx) < 0.05f)
  }

  @Test
  fun `03 fixed timestep simulation matches across 30hz 60hz and 120hz`() {
    fun runArcAtRate(hz: Int): Pair<Float, Float> {
      setUp()
      clearToFlatArena()
      engine.input.moveRight = true
      engine.input.triggerJump()
      val dt = 1f / hz
      val totalSteps = hz * 2 // exactly 2.0 seconds
      repeat(totalSteps) { i ->
        if (i == hz / 4) engine.input.releaseJump()
        engine.step(dt)
      }
      return engine.px to engine.py
    }

    val (x30, y30) = runArcAtRate(30)
    val (x60, y60) = runArcAtRate(60)
    val (x120, y120) = runArcAtRate(120)

    assertEquals("30Hz vs 60Hz horizontal distance must stay consistent", x60, x30, 0.25f)
    assertEquals("120Hz vs 60Hz horizontal distance must stay consistent", x60, x120, 0.15f)
    assertEquals("30Hz landing height must match 60Hz", y60, y30, 0.02f)
    assertEquals("120Hz landing height must match 60Hz", y60, y120, 0.02f)
  }

  @Test
  fun `04 ground collision prevents falling through elevated roofs and bridges`() {
    clearToFlatArena()
    engine.platforms.add(Platform("elevated_bridge", x = 12f, y = 4.5f, width = 8f, height = 0.8f, kind = PlatformKind.BRIDGE))
    engine.px = 16f
    engine.py = 9.0f
    engine.vy = -8.0f
    engine.grounded = false
    stepFixed(75)
    assertTrue("Player must land solidly on elevated bridge", engine.grounded)
    assertEquals(4.5f, engine.py, 0.02f)
  }

  @Test
  fun `05 wall collision prevents horizontal penetration into solid pillars`() {
    clearToFlatArena()
    engine.platforms.add(Platform("solid_wall", x = 10.0f, y = 4.0f, width = 2.0f, height = 4.0f, kind = PlatformKind.WALL_PILLAR))
    engine.px = 8.0f
    engine.py = 0f
    engine.input.moveRight = true
    engine.input.sprint = true
    stepFixed(90)
    assertTrue(
      "Player collider right edge must not penetrate wall left face (x=10.0)",
      engine.px + PhysicsConfig.PLAYER_HALF_WIDTH <= 10.01f,
    )
    assertEquals(0f, engine.vx, 0.05f)
  }

  @Test
  fun `06 ceiling collision stops upward jump velocity against rooftop underside`() {
    clearToFlatArena()
    engine.platforms.add(Platform("ceiling_block", x = 3f, y = 3.6f, width = 6f, height = 1.4f, kind = PlatformKind.ROOFTOP))
    engine.px = 5f
    engine.py = 0f
    engine.input.triggerJump()
    var maxTopReached = 0f
    repeat(30) {
      engine.step(PhysicsConfig.FIXED_DT)
      maxTopReached = maxOf(maxTopReached, engine.py + PhysicsConfig.PLAYER_STAND_HEIGHT)
    }
    assertTrue("Player head must not penetrate ceiling bottom (y=2.2)", maxTopReached <= 2.23f)
  }

  @Test
  fun `07 high speed substepping continuous collision prevents tunneling through thin walls`() {
    clearToFlatArena()
    engine.platforms.add(Platform("thin_wall", x = 12.0f, y = 5.0f, width = 0.25f, height = 5.0f, kind = PlatformKind.WALL_PILLAR))
    engine.px = 11.2f
    engine.py = 0f
    engine.vx = 42.0f // 0.70m per frame > 0.25m wall thickness!
    stepFixed(5)
    assertTrue("Substepping CCD must prevent tunneling past thin wall at x=12.0", engine.px < 12.0f)
  }

  @Test
  fun `08 calibrated jump reaches expected apex height and variable jump cut shortens arc`() {
    clearToFlatArena()
    engine.input.triggerJump()
    var fullApex = 0f
    repeat(50) {
      engine.step(PhysicsConfig.FIXED_DT)
      fullApex = maxOf(fullApex, engine.py)
    }
    assertEquals("Held normal jump should reach calibrated ~2.25m apex", PhysicsConfig.JUMP_HEIGHT_NORMAL, fullApex, 0.18f)

    clearToFlatArena()
    engine.input.triggerJump()
    var shortApex = 0f
    repeat(50) { frame ->
      if (frame == 4) engine.input.releaseJump()
      engine.step(PhysicsConfig.FIXED_DT)
      shortApex = maxOf(shortApex, engine.py)
    }
    assertTrue("Released jump cut should produce noticeably shorter apex ($shortApex vs $fullApex)", shortApex < fullApex - 0.55f)
  }

  @Test
  fun `09 one way platform allows jumping up from below and landing on top`() {
    clearToFlatArena()
    engine.platforms.add(Platform("one_way_esc", x = 2f, y = 1.8f, width = 8f, height = 0.4f, kind = PlatformKind.FIRE_ESCAPE))
    engine.px = 5f
    engine.py = 0f
    engine.input.triggerJump()
    stepFixed(65)
    assertTrue("Player jumping up through one-way platform should land on top", engine.grounded)
    assertEquals(1.8f, engine.py, 0.03f)
  }

  @Test
  fun `10 one way platform drop through descends cleanly when crouch jump is pressed`() {
    clearToFlatArena()
    engine.platforms.add(Platform("one_way_esc", x = 2f, y = 2.0f, width = 8f, height = 0.4f, kind = PlatformKind.FIRE_ESCAPE))
    engine.px = 5f
    engine.py = 2.0f
    engine.grounded = true
    engine.input.crouch = true
    engine.input.triggerJump()
    stepFixed(2)
    engine.input.crouch = false
    engine.input.releaseJump()
    stepFixed(45)
    assertTrue("Player must fall through one-way platform onto lower ground", engine.grounded)
    assertEquals(0f, engine.py, 0.03f)
  }

  @Test
  fun `11 moving crane platform carries grounded player and enemy with platform delta`() {
    clearToFlatArena()
    val crane = Platform("crane_test", x = 10f, y = 3.0f, width = 5.0f, height = 0.6f, kind = PlatformKind.CRANE_MOVING, moveAmpX = 3.0f, moveAmpY = 0.5f, moveSpeed = 2.0f)
    engine.platforms.add(crane)
    engine.px = 12.5f
    engine.py = 3.0f
    engine.grounded = true

    val guard = Enemy("crane_guard", EnemyType.BASIC_FIGHTER, x = 13.5f, y = 3.0f, patrolMinX = 10f, patrolMaxX = 16f)
    guard.grounded = true
    engine.enemies.add(guard)

    val p0x = engine.px
    val e0x = guard.x
    stepFixed(20)
    val activeCrane = engine.platforms.first { it.id == "crane_test" }
    val craneDx = activeCrane.x - 10f
    assertTrue("Moving crane should translate significantly", abs(craneDx) > 0.4f)
    assertEquals("Grounded player should ride crane horizontally", p0x + craneDx, engine.px, 0.25f)
    assertEquals("Grounded player should match crane top elevation", activeCrane.top, engine.py, 0.05f)
    assertEquals("Grounded enemy should stay on moving crane", activeCrane.top, guard.y, 0.06f)
    assertTrue("Enemy X should move with crane", abs(guard.x - e0x) > 0.2f)
  }

  @Test
  fun `12 airborne enemy experiences gravity and lands solidly on platform`() {
    clearToFlatArena()
    val enemy = Enemy("air_enemy", EnemyType.BASIC_FIGHTER, x = 20f, y = 4.2f, patrolMinX = 15f, patrolMaxX = 25f)
    enemy.grounded = false
    enemy.vy = 0f
    engine.enemies.add(enemy)

    stepFixed(60)
    assertTrue("Airborne enemy should fall under gravity and ground on floor", enemy.grounded)
    assertEquals(0f, enemy.y, 0.03f)
  }

  @Test
  fun `13 enemy wall collision prevents penetration and separation prevents stacking`() {
    clearToFlatArena()
    engine.platforms.add(Platform("block_wall", x = 16.0f, y = 4.0f, width = 1.5f, height = 4.0f, kind = PlatformKind.WALL_PILLAR))
    val e1 = Enemy("sep_1", EnemyType.BASIC_FIGHTER, x = 15.1f, y = 0f, patrolMinX = 10f, patrolMaxX = 20f)
    val e2 = Enemy("sep_2", EnemyType.BASIC_FIGHTER, x = 15.12f, y = 0f, patrolMinX = 10f, patrolMaxX = 20f)
    e1.vx = 10f
    engine.enemies.addAll(listOf(e1, e2))

    stepFixed(20)
    assertTrue("Enemy must not penetrate solid wall at x=16.0", e1.x + e1.colliderHalfWidth <= 16.02f)
    assertTrue("Overlapping enemies must separate physically instead of stacking", abs(e1.x - e2.x) >= 0.35f)
  }

  @Test
  fun `14 impulse knockback scales with mass and triggers wall slam bonus`() {
    clearToFlatArena()
    engine.platforms.add(Platform("slam_wall", x = 12.0f, y = 5.0f, width = 1.5f, height = 5.0f, kind = PlatformKind.WALL_PILLAR))
    val lightEnemy = Enemy("light_e", EnemyType.FAST_ATTACKER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 15f)
    val heavyEnemy = Enemy("heavy_e", EnemyType.HEAVY_BRUISER, x = 30.0f, y = 0f, patrolMinX = 25f, patrolMaxX = 35f)
    val initialLightHp = lightEnemy.hp
    engine.enemies.addAll(listOf(lightEnemy, heavyEnemy))

    // Apply strong impulse toward slam_wall while stunned from hit
    lightEnemy.aiState = EnemyAIState.STUNNED
    lightEnemy.stateTimer = 0.5f
    lightEnemy.poise = 0f
    heavyEnemy.aiState = EnemyAIState.STUNNED
    heavyEnemy.stateTimer = 0.5f
    heavyEnemy.poise = 0f
    lightEnemy.vx = PhysicsConfig.impulseToVelocity(720f, lightEnemy.mass)
    heavyEnemy.vx = PhysicsConfig.impulseToVelocity(720f * (1f - heavyEnemy.knockbackResist), heavyEnemy.mass)
    assertTrue("Heavier resistant enemy receives smaller knockback velocity", lightEnemy.vx > heavyEnemy.vx * 1.5f)

    stepFixed(10)
    assertTrue("High-velocity impact against wall should trigger wall-slam bonus damage", lightEnemy.hp < initialLightHp)
    assertTrue("Enemy must remain outside wall face after slam", lightEnemy.x + lightEnemy.colliderHalfWidth <= 12.02f)
  }

  @Test
  fun `15 corner anti stick clears rooftop ledge edge smoothly during jump ascent`() {
    clearToFlatArena()
    // Overhanging ledge whose left edge overlaps slightly with jump ascent edge
    engine.platforms.add(Platform("overhang", x = 6.22f, y = 3.8f, width = 4.0f, height = 1.4f, kind = PlatformKind.ROOFTOP))
    engine.px = 5.95f
    engine.py = 0f
    engine.grounded = true
    engine.input.triggerJump()
    stepFixed(35)
    assertTrue("Corner forgiveness should slide character past thin overhang lip smoothly", engine.py > 1.8f)
  }

  @Test
  fun `16 physics debug overlay is disabled by default and debug snapshot exposes colliders`() {
    assertFalse("Physics debug overlay must be disabled by default", engine.saveData.settings.debugPhysicsOverlay)
    clearToFlatArena()
    val enemy = Enemy("dbg_enemy", EnemyType.BASIC_FIGHTER, x = 7.0f, y = 0f, patrolMinX = 4f, patrolMaxX = 10f)
    engine.enemies.add(enemy)
    val snap = engine.buildPhysicsDebugSnapshot()
    assertTrue("Debug snapshot should include player collider and enemy collider", snap.enemyColliders.size == 1)
    assertTrue("Debug snapshot should include skeletal hurtboxes", snap.hurtboxes.isNotEmpty())
    assertTrue("Debug snapshot should include telemetry lines", snap.statusLines.isNotEmpty())
  }

  @Test
  fun `17 pause freezes simulation across dt spikes and resumes cleanly`() {
    clearToFlatArena()
    engine.input.moveRight = true
    stepFixed(15)
    val pausedX = engine.px
    val pausedY = engine.py
    val pausedVx = engine.vx
    val pausedTime = engine.elapsedSeconds

    engine.isPaused = true
    repeat(10) { engine.step(0.5f) } // huge dt spikes while paused
    assertEquals(pausedX, engine.px, 0.0001f)
    assertEquals(pausedY, engine.py, 0.0001f)
    assertEquals(pausedVx, engine.vx, 0.0001f)
    assertEquals(pausedTime, engine.elapsedSeconds, 0.0001f)

    engine.isPaused = false
    engine.step(PhysicsConfig.FIXED_DT)
    assertTrue("Simulation should resume moving cleanly after unpause", engine.px > pausedX)
  }

  @Test
  fun `18 walk run and sprint obey calibrated speed caps and stamina drain`() {
    clearToFlatArena()
    // Walk analog stick magnitude (~0.35)
    engine.input.joystickX = 0.35f
    stepFixed(40)
    assertTrue("Walk speed should stay near WALK_SPEED (${engine.vx})", engine.vx in 2.2f..2.8f)

    // Sprint
    val stamBefore = engine.stamina
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(45)
    assertTrue("Sprint speed should approach SPRINT_SPEED (${engine.vx})", engine.vx in 7.3f..8.0f)
    assertEquals(PlayerState.SPRINT, engine.playerState)
    assertTrue("Sprinting must consume stamina", engine.stamina < stamBefore)
  }

  @Test
  fun `19 direction reversal during sprint triggers pivot turn before accelerating opposite`() {
    clearToFlatArena()
    engine.input.moveRight = true
    engine.input.sprint = true
    stepFixed(45)
    assertTrue(engine.vx > 7.5f)

    engine.input.moveRight = false
    engine.input.moveLeft = true
    stepFixed(2)
    assertEquals("Reversing from high-speed sprint should trigger PIVOT_TURN", PlayerState.PIVOT_TURN, engine.playerState)
    assertFalse("Facing direction must flip left immediately on pivot turn", engine.facingRight)

    stepFixed(35)
    assertTrue("After pivot turn completes, player accelerates smoothly to the left", engine.vx < -4.0f)
  }

  @Test
  fun `20 double jump activates mid air after unlock and caps at one air jump per takeoff`() {
    clearToFlatArena()
    // Award a token and unlock double_jump
    engine.collectibles.add(
      com.example.game.model.Collectible(
        id = "dj_tok",
        x = engine.px,
        y = engine.py + 0.6f,
        kind = com.example.game.model.CollectibleKind.UPGRADE_TOKEN,
        title = "Token",
      )
    )
    stepFixed(1)
    assertTrue(engine.purchaseUpgrade("double_jump"))

    engine.input.triggerJump()
    stepFixed(16)
    engine.input.releaseJump()
    val yBeforeDouble = engine.py
    engine.input.triggerJump()
    stepFixed(3)
    assertEquals(PlayerState.AERIAL_TWIST, engine.playerState)
    assertEquals(1, engine.airJumpsUsed)
    stepFixed(12)
    assertTrue("Double jump must boost altitude above pre-trigger height", engine.py > yBeforeDouble)

    // Attempting a third mid-air jump should be ignored
    engine.input.releaseJump()
    engine.input.triggerJump()
    stepFixed(2)
    assertEquals("Air jumps per takeoff must stay capped at 1", 1, engine.airJumpsUsed)
  }
}
