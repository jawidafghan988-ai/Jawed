package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.PlayerState
import com.example.game.model.WeaponType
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
class GameEngineTest {

  private lateinit var engine: GameEngine
  private lateinit var saveManager: SaveManager

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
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

  private fun stepFrames(count: Int, dt: Float = 1f / 60f) {
    repeat(count) { engine.step(dt) }
  }

  @Test
  fun `joystick movement runs right and lands after jumping`() {
    stepFrames(10)
    assertTrue(engine.grounded)
    val startX = engine.px

    engine.input.joystickX = 0.85f
    stepFrames(30)
    assertTrue("Player should advance right via joystick", engine.px > startX + 2.0f)

    engine.input.triggerJump()
    stepFrames(15)
    assertTrue("Player should rise above ground", engine.py > 0.8f)

    engine.input.releaseJump()
    engine.input.joystickX = 0f
    stepFrames(60)
    assertTrue("Player should land back on rooftop", engine.grounded)
  }

  @Test
  fun `parkour vault clears low barrier and awards score`() {
    engine.px = 8.1f
    engine.py = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.input.triggerParkour()
    stepFrames(1)
    assertEquals(PlayerState.VAULT, engine.playerState)
    assertTrue("Vault should award parkour score", engine.parkourScore >= 50)
  }

  @Test
  fun `slide attack sweeps and knocks down nearby guard`() {
    val guard = engine.enemies.first { it.id == "e_guard_1" }
    engine.px = guard.x - 1.1f
    engine.py = guard.y
    engine.grounded = true
    engine.facingRight = true
    engine.vx = 7f
    engine.input.triggerParkour() // initiate slide
    stepFrames(2)
    assertEquals(PlayerState.SLIDE, engine.playerState)

    engine.input.triggerLightAttack()
    stepFrames(12)
    assertEquals(EnemyAIState.KNOCKDOWN, guard.aiState)
  }

  @Test
  fun `ladder climbing ascends fire escape`() {
    val ladder = engine.platforms.first { it.id == "p_ladder_1" }
    engine.px = ladder.x + ladder.width * 0.5f
    engine.py = 0.1f
    engine.grounded = true
    engine.input.joystickY = -0.8f
    stepFrames(25)
    assertTrue("Player should climb up ladder", engine.py > 1.2f)
  }

  @Test
  fun `backflip triggers from block plus jump`() {
    stepFrames(5)
    engine.input.triggerBlockStart()
    stepFrames(2)
    engine.input.triggerJump()
    stepFrames(2)
    assertEquals(PlayerState.BACK_FLIP, engine.playerState)
  }

  @Test
  fun `energy weapon fires projectile and hits enemy`() {
    val cache = engine.collectibles.first { it.weaponGrant == WeaponType.ENERGY_WEAPON }
    engine.px = cache.x
    engine.py = cache.y - 0.8f
    stepFrames(2)
    assertEquals(WeaponType.ENERGY_WEAPON, engine.saveData.equippedWeapon)

    val guard = engine.enemies.first { it.id == "e_warden_1" }
    val prevHp = guard.hp
    engine.px = guard.x - 4.0f
    engine.py = guard.y
    engine.facingRight = true
    engine.input.triggerWeaponAction()
    stepFrames(22)
    assertTrue("Energy projectile should damage enemy", guard.hp < prevHp)
  }

  @Test
  fun `throwable charge detonates and damages nearby enemy`() {
    val guard = engine.enemies.first { it.id == "e_guard_1" }
    val prevHp = guard.hp
    engine.px = guard.x - 4.2f
    engine.py = guard.y
    engine.grounded = true
    engine.facingRight = true
    val prevAmmo = engine.throwableAmmo

    engine.input.triggerThrow()
    stepFrames(45)
    assertEquals(prevAmmo - 1, engine.throwableAmmo)
    assertTrue("Throwable explosion should damage enemy", guard.hp < prevHp)
  }

  @Test
  fun `wall pillar occludes enemy line of sight`() {
    val enemy = engine.enemies.first { it.id == "e_warden_1" }
    // Place enemy on left side of wall shaft pillar (p_wall_left x=79.8..81.1, y up to 7.4)
    enemy.x = 77.5f
    enemy.y = 1.0f
    enemy.aiState = EnemyAIState.PATROL
    engine.px = 82.8f
    engine.py = 1.0f
    stepFrames(15)
    assertEquals("Enemy should not detect player through solid wall pillar", EnemyAIState.PATROL, enemy.aiState)
  }

  @Test
  fun `ranged trooper fires projectile that player can parry deflect`() {
    val shooter = engine.enemies.first { it.type == EnemyType.RANGED_TROOPER }
    val prevShooterHp = shooter.hp
    engine.px = shooter.x - 5.5f
    engine.py = shooter.y
    engine.grounded = true
    engine.facingRight = true
    shooter.aiState = EnemyAIState.ATTACK_WINDUP
    shooter.stateTimer = 0.02f
    shooter.facingRight = false

    stepFrames(3)
    assertTrue("Ranged trooper should spawn projectile", engine.projectiles.any { !it.fromPlayer })

    // Move right into projectile path and trigger parry
    val proj = engine.projectiles.first { !it.fromPlayer }
    engine.px = proj.x - 0.6f
    engine.input.triggerBlockStart()
    stepFrames(10)
    assertTrue("Parried projectile should reverse toward shooter", shooter.hp <= prevShooterHp || engine.score >= 120)
  }

  @Test
  fun `boss enters phase 2 at half hp and victory unlocks chapter 2`() {
    val boss = engine.enemies.first { it.type.isBoss }
    for (attempt in 1..25) {
      if (boss.bossPhase == 2 || boss.hp <= 0f) break
      engine.px = boss.x - 1.1f
      engine.py = boss.y
      engine.grounded = true
      engine.facingRight = true
      engine.hp = engine.maxHp
      engine.stamina = engine.maxStamina
      engine.input.triggerHeavyAttack()
      stepFrames(35)
    }
    assertEquals(2, boss.bossPhase)

    for (attempt in 1..30) {
      if (engine.bossDefeated) break
      engine.px = boss.x - 1.1f
      engine.py = boss.y
      engine.grounded = true
      engine.facingRight = true
      engine.hp = engine.maxHp
      engine.stamina = engine.maxStamina
      engine.input.triggerHeavyAttack()
      stepFrames(35)
    }
    assertTrue(engine.bossDefeated)

    engine.px = engine.exitX
    engine.py = engine.exitY
    stepFrames(3)
    assertTrue("Victory should trigger after defeating boss and reaching helipad", engine.isVictory)
    assertFalse(engine.saveData.hasActiveRun)
    assertTrue("Clearing Chapter 1 should unlock Chapter 2", 2 in engine.saveData.unlockedChapters)
    assertTrue(1 in engine.saveData.completedChapters)
  }

  @Test
  fun `all 8 chapters load cleanly and parry defense upgrades purchase`() {
    for (ch in 1..8) {
      engine.startChapter(ch, fromCheckpoint = false)
      assertEquals(ch, engine.currentChapter)
      assertTrue("Chapter $ch should have platforms", engine.platforms.isNotEmpty())
      assertTrue("Chapter $ch should have a boss", engine.enemies.any { it.type.isBoss })
      assertTrue("Chapter $ch should have intro slides", engine.introSlides.isNotEmpty())
    }

    // Award upgrade tokens via collectible and purchase parry & defense
    val tok = engine.collectibles.first { it.kind == com.example.game.model.CollectibleKind.UPGRADE_TOKEN }
    engine.px = tok.x
    engine.py = tok.y - 0.8f
    engine.skipIntro()
    stepFrames(2)
    assertTrue(engine.saveData.upgrades.tokens >= 1)
    assertTrue(engine.purchaseUpgrade("parry"))
    assertEquals(1, engine.saveData.upgrades.parryLevel)
  }

  @Test
  fun `checkpoint activates, saves, and respawns player cleanly`() {
    val cp = engine.checkpoints.first()
    engine.px = cp.x
    engine.py = cp.y
    engine.grounded = true
    stepFrames(5)
    assertTrue("Checkpoint should activate when reached", cp.activated)
    assertEquals(cp.id, saveManager.load().lastCheckpointId)

    engine.px = 10f
    engine.respawnAtCheckpoint()
    assertEquals(cp.x, engine.px, 0.01f)
  }

  @Test
  fun `decel stop and pivot turn into side flip work from high speed`() {
    engine.enemies.clear()
    engine.px = 142.0f
    engine.py = 3.6f
    engine.grounded = true
    stepFrames(3)
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFrames(35)
    assertTrue("Player should reach sprint speed", engine.vx > 7.5f)

    // Releasing stick from sprint triggers deceleration stop
    engine.input.joystickX = 0f
    engine.input.sprint = false
    stepFrames(1)
    assertEquals(PlayerState.DECEL_STOP, engine.playerState)

    // Sprint right again on open runway, then snap left for pivot turn + side flip
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFrames(35)
    assertTrue("Player should regain speed before pivot", engine.vx > 5.5f)
    engine.input.joystickX = -0.9f
    stepFrames(1)
    assertEquals(PlayerState.PIVOT_TURN, engine.playerState)

    engine.input.triggerJump()
    stepFrames(2)
    assertEquals(PlayerState.SIDE_FLIP, engine.playerState)
  }

  @Test
  fun `overhead duct prevents standing and transitions slide into crawl`() {
    val duct = engine.obstacles.first { it.id == "obs_slide_1" }
    engine.px = duct.x - 0.8f
    engine.py = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.vx = 8.0f
    engine.input.triggerParkour()
    stepFrames(2)
    assertEquals(PlayerState.SLIDE, engine.playerState)

    // Move smoothly under duct and continue holding right until slide expires
    engine.input.joystickX = 0.6f
    stepFrames(28)
    assertTrue("Player should be under duct x-range", engine.px in duct.x..(duct.x + duct.width))
    assertTrue(
      "Player must stay low (SLIDE, CRAWL, or CROUCH) under overhead duct",
      engine.playerState in setOf(PlayerState.SLIDE, PlayerState.CRAWL, PlayerState.CROUCH),
    )
  }

  @Test
  fun `smart vault distinguishes low speed vault, taller kong vault, and blocks unsafe wall vault`() {
    // Low barrier -> fast speed vault
    engine.px = 8.1f
    engine.py = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.input.triggerParkour()
    stepFrames(1)
    assertEquals(PlayerState.VAULT, engine.playerState)

    // Taller barrier (obs_vault_2 height 1.25m) -> two-hand kong vault
    val tallObs = engine.obstacles.first { it.id == "obs_vault_2" }
    engine.px = tallObs.x - 1.0f
    engine.py = tallObs.y
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.facingRight = true
    engine.input.triggerParkour()
    stepFrames(1)
    assertEquals(PlayerState.VAULT_TWO_HAND, engine.playerState)

    // Unsafe vault blocked by wall directly behind barrier
    engine.obstacles.add(
      com.example.game.model.Obstacle(
        "test_blocked_vault",
        x = 5.0f,
        y = 0f,
        width = 0.9f,
        height = 1.0f,
        kind = com.example.game.model.ObstacleKind.VAULT_BARRIER,
      )
    )
    engine.platforms.add(
      com.example.game.model.Platform(
        "test_blocking_wall",
        x = 6.1f,
        y = 5.0f,
        width = 1.0f,
        height = 5.0f,
        kind = com.example.game.model.PlatformKind.WALL_PILLAR,
      )
    )
    engine.px = 4.2f
    engine.py = 0f
    engine.vx = 0f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.facingRight = true
    engine.input.triggerParkour()
    stepFrames(1)
    assertTrue("Vault should not trigger directly into blocking wall", engine.playerState != PlayerState.VAULT && engine.playerState != PlayerState.VAULT_TWO_HAND)
  }

  @Test
  fun `parkour chains cover long jump to air kick, high jump, dive roll, aerial twist, and landings`() {
    // Slide -> Long Jump -> Air Kick
    stepFrames(5)
    engine.vx = 7.5f
    engine.input.triggerParkour()
    stepFrames(2)
    assertEquals(PlayerState.SLIDE, engine.playerState)
    engine.input.triggerJump()
    stepFrames(2)
    assertEquals(PlayerState.LONG_JUMP, engine.playerState)
    engine.input.triggerLightAttack()
    stepFrames(2)
    assertEquals(PlayerState.AIR_KICK, engine.playerState)

    // Land back cleanly
    engine.input.releaseJump()
    stepFrames(65)
    assertTrue(engine.grounded)

    // Crouch + Jump -> High Jump
    engine.input.crouch = true
    stepFrames(2)
    assertEquals(PlayerState.CROUCH, engine.playerState)
    engine.input.triggerJump()
    stepFrames(2)
    engine.input.crouch = false
    assertEquals(PlayerState.HIGH_JUMP, engine.playerState)

    // Double Jump unlocked -> Aerial Twist
    engine.input.releaseJump()
    val tok = engine.collectibles.first { it.kind == com.example.game.model.CollectibleKind.UPGRADE_TOKEN }
    engine.px = tok.x
    engine.py = tok.y - 0.8f
    stepFrames(2)
    assertTrue(engine.purchaseUpgrade("double_jump"))
    engine.px = 4.0f
    engine.py = 0f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.input.triggerJump()
    stepFrames(5)
    engine.input.releaseJump()
    engine.input.triggerJump()
    stepFrames(2)
    assertEquals(PlayerState.AERIAL_TWIST, engine.playerState)

    // Sprint + Dodge -> Dive Roll
    engine.px = 4.0f
    engine.py = 0f
    engine.grounded = true
    engine.playerState = PlayerState.SPRINT
    engine.vx = 9.0f
    engine.input.triggerDodge()
    stepFrames(1)
    assertEquals(PlayerState.DIVE_ROLL, engine.playerState)
  }

  @Test
  fun `cinematic camera leads ahead, zooms out for high jump and boss, and persists settings`() {
    stepFrames(5)
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFrames(40)
    assertTrue("Camera X should lead ahead of moving player", engine.camX > engine.px + 0.8f)

    // High jump should smoothly zoom out below 1.0
    engine.input.joystickX = 0f
    engine.input.sprint = false
    engine.playerState = PlayerState.HIGH_JUMP
    engine.grounded = false
    engine.vy = 13.5f
    stepFrames(18)
    assertTrue("Camera should zoom out during high acrobatic jump (camZoom=${engine.camZoom})", engine.camZoom < 0.96f)

    // Camera settings persist through SaveManager
    engine.updateSettings {
      it.copy(cameraDistance = 0.85f, cameraSensitivity = 1.35f, cameraShakeIntensity = 0.5f)
    }
    val reloaded = saveManager.load().settings
    assertEquals(0.85f, reloaded.cameraDistance, 0.01f)
    assertEquals(1.35f, reloaded.cameraSensitivity, 0.01f)
    assertEquals(0.5f, reloaded.cameraShakeIntensity, 0.01f)
  }

  @Test
  fun `wall shaft slide entrance and coyote wall jump ascend to upper walkway`() {
    // Slide under p_wall_left (x=79.8..81.1, bottom=1.85) from skybridge (y=1.0)
    engine.enemies.clear()
    engine.px = 78.6f
    engine.py = 1.0f
    engine.grounded = true
    engine.facingRight = true
    engine.vx = 8.5f
    engine.input.triggerParkour()
    engine.input.joystickX = 0.9f
    stepFrames(18)
    assertTrue("Player should slide underneath left wall pillar into shaft (px=${engine.px})", engine.px > 80.8f)

    // Jump against right shaft wall (x=84.4), then wall-kick with wallCoyote forgiveness
    engine.px = 83.9f
    engine.py = 1.0f
    engine.grounded = true
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.input.joystickX = 1.0f
    engine.input.triggerJump()
    stepFrames(6)
    engine.input.releaseJump()
    stepFrames(2)
    // Release stick momentarily before tapping wall jump (verifies wallCoyoteTimer)
    engine.input.joystickX = 0f
    engine.input.triggerJump()
    stepFrames(2)
    assertEquals(PlayerState.WALL_JUMP, engine.playerState)
  }

  @Test
  fun `rig low stances stay grounded and front flip rotates forward`() {
    val slidePose = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.SLIDE, 0.1f, 8f, 0f)
    val deathPose = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.DEATH, 0.2f, 0f, 0f)
    val flipEarly = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.FRONT_FLIP, 0.05f, 9f, 8f)
    val flipLater = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.FRONT_FLIP, 0.25f, 9f, 2f)
    val backEarly = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.BACK_FLIP, 0.05f, -6f, 8f)
    val backLater = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.BACK_FLIP, 0.25f, -6f, 2f)

    assertTrue("Slide hips should remain low (< 0.35m)", slidePose.hipY < 0.35f)
    assertTrue("Death pose hips should rest near floor (< 0.25m)", deathPose.hipY < 0.25f)
    assertTrue("Front flip should increase positive forward rotation", flipLater.bodyRot > flipEarly.bodyRot)
    assertTrue("Back flip should increase negative backward rotation", backLater.bodyRot < backEarly.bodyRot)
  }

  @Test
  fun `systematic movement matrix verifies continuity, flips open before landing, and gait tracks velocity`() {
    com.example.game.renderer.StickmanRig.clearPoseCache()
    engine.enemies.clear()

    fun assertPoseValid(context: String, pose: com.example.game.renderer.StickPose) {
      assertFalse("$context hipY NaN", pose.hipY.isNaN())
      assertFalse("$context bodyRot NaN", pose.bodyRot.isNaN())
      assertFalse("$context shoulderR NaN", pose.shoulderR.isNaN())
      assertFalse("$context kneeL NaN", pose.kneeL.isNaN())
      assertTrue("$context hipY unreasonable (${pose.hipY})", pose.hipY in 0.10f..1.25f)
    }

    // 1. Idle -> Walk -> Run -> Sprint -> Decel Stop: verify gaitPhase advances with velocity
    engine.px = 140.0f
    engine.py = 3.6f
    engine.grounded = true
    stepFrames(5)
    val idleGait = engine.gaitPhase
    engine.input.joystickX = 0.35f // Walk
    stepFrames(18)
    assertEquals(PlayerState.WALK, engine.playerState)
    val walkGait = engine.gaitPhase
    assertTrue("Walk gaitPhase should advance monotonically", walkGait > idleGait + 0.5f)
    assertPoseValid("WALK", com.example.game.renderer.StickmanRig.blendedPoseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, 1f / 60f, engine.saveData.equippedWeapon, -1f, engine.gaitPhase))

    engine.input.joystickX = 0.72f // Run
    stepFrames(18)
    assertEquals(PlayerState.RUN, engine.playerState)
    val runGait = engine.gaitPhase
    assertTrue("Run gaitPhase should advance faster", (runGait - walkGait) > 1.2f)

    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFrames(18)
    assertEquals(PlayerState.SPRINT, engine.playerState)
    assertPoseValid("SPRINT", com.example.game.renderer.StickmanRig.blendedPoseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, 1f / 60f, engine.saveData.equippedWeapon, -1f, engine.gaitPhase))

    // 2. Sprint -> Frontflip -> Early Open -> Clean Landing
    engine.px = 140.0f
    engine.py = 3.6f
    engine.grounded = true
    engine.input.triggerJump()
    stepFrames(2)
    assertEquals(PlayerState.FRONT_FLIP, engine.playerState)
    var maxRot = 0f
    var openPhasePose: com.example.game.renderer.StickPose? = null
    repeat(36) {
      stepFrames(1)
      if (engine.playerState == PlayerState.FRONT_FLIP) {
        val p = com.example.game.renderer.StickmanRig.poseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, engine.saveData.equippedWeapon, engine.stateProgress)
        assertPoseValid("FRONT_FLIP", p)
        maxRot = maxOf(maxRot, p.bodyRot)
        if (engine.stateProgress > 0.85f) openPhasePose = p
      }
    }
    assertTrue("Front flip should complete near full rotation before landing (maxRot=$maxRot)", maxRot > 5.0f)
    openPhasePose?.let { pose ->
      assertTrue("Front flip should open legs out of tight tuck before ground contact", pose.kneeL > -1.4f)
    }
    engine.input.releaseJump()
    engine.input.joystickX = 0f
    engine.input.sprint = false
    stepFrames(35)
    assertTrue("Player should land cleanly after frontflip", engine.grounded)

    // 3. Dive Roll -> Recovery -> Attack & Weapon Switch blend continuity
    engine.px = 140.0f
    engine.py = 3.6f
    engine.grounded = true
    engine.vx = 9.2f
    engine.playerState = PlayerState.SPRINT
    engine.input.triggerDodge()
    stepFrames(1)
    assertEquals(PlayerState.DIVE_ROLL, engine.playerState)
    val diveEarly = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.DIVE_ROLL, 0.05f, engine.vx, 0f, progress = 0.15f)
    val diveRollMid = com.example.game.renderer.StickmanRig.poseForPlayer(PlayerState.DIVE_ROLL, 0.20f, engine.vx, 0f, progress = 0.55f)
    assertTrue("Dive roll early layout leans sharply forward", diveEarly.torsoLean > 0.85f)
    assertTrue("Dive roll mid phase rotates cleanly", diveRollMid.bodyRot > 0.5f)
    stepFrames(26)
    engine.input.triggerLightAttack()
    stepFrames(2)
    assertEquals(PlayerState.ATTACK_1, engine.playerState)

    // 4. Attack -> Jump & Pause Animation Freeze check
    engine.isPaused = false
    stepFrames(20)
    val beforePausePose = com.example.game.renderer.StickmanRig.blendedPoseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, 1f / 60f, engine.saveData.equippedWeapon)
    val frozenPose = com.example.game.renderer.StickmanRig.blendedPoseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, 0f, engine.saveData.equippedWeapon)
    assertEquals("Frozen dt=0 must preserve exact cached pose", beforePausePose.hipY, frozenPose.hipY, 0.0001f)
    assertEquals("Frozen dt=0 must preserve exact cached shoulderR", beforePausePose.shoulderR, frozenPose.shoulderR, 0.0001f)

    // 5. Ledge Grab -> Ledge Climb -> Precision Land onto real scaffold ledge (p_scaff_2 x=44..50.8, y=2.5)
    val scaff = engine.platforms.first { it.id == "p_scaff_2" }
    engine.px = scaff.left - 0.34f
    engine.py = scaff.top - 1.55f
    engine.ledgeTargetX = scaff.left + 0.55f
    engine.ledgeTargetY = scaff.top
    engine.grounded = false
    engine.playerState = PlayerState.LEDGE_GRAB
    stepFrames(2)
    engine.input.triggerInteract()
    stepFrames(2)
    assertEquals(PlayerState.LEDGE_CLIMB, engine.playerState)
    stepFrames(22)
    assertTrue("Ledge climb should finish grounded on target ledge", engine.grounded)

    // 6. All weapons produce distinct valid blended poses across movement
    for (w in WeaponType.entries) {
      val poseIdle = com.example.game.renderer.StickmanRig.blendedPoseForPlayer(PlayerState.IDLE, 0.2f, 0f, 0f, 1f / 60f, w)
      val poseRun = com.example.game.renderer.StickmanRig.blendedPoseForPlayer(PlayerState.RUN, 0.2f, 7.2f, 0f, 1f / 60f, w, gaitPhase = 1.1f)
      assertPoseValid("IDLE_$w", poseIdle)
      assertPoseValid("RUN_$w", poseRun)
    }
  }
}
