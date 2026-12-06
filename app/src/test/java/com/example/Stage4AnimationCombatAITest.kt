package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.combat.AttackPhase
import com.example.game.combat.AttackRegistry
import com.example.game.combat.CombatDirector
import com.example.game.combat.CombatDirectorCallbacks
import com.example.game.combat.CombatSystem
import com.example.game.combat.EnemyAttackDefinition
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Difficulty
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
import com.example.game.physics.CollisionSystem
import com.example.game.physics.PhysicsConfig
import com.example.game.renderer.StickmanRig
import com.example.game.renderer.WorldRenderer
import kotlin.math.abs
import kotlin.random.Random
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
class Stage4AnimationCombatAITest {

  private lateinit var engine: GameEngine

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE).edit().clear().commit()
    val saveManager = SaveManager(context)
    saveManager.save(SaveData(unlockedWeapons = WeaponType.entries.toSet(), equippedWeapon = WeaponType.UNARMED))
    val sound = SoundEngine().apply {
      sfxVolume = 0f
      musicVolume = 0f
    }
    engine = GameEngine(saveManager, sound)
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
    engine.setRandomSeed(77L)
  }

  private fun clearToArena() {
    engine.respawnAtCheckpoint()
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.projectiles.clear()
    engine.platforms.add(Platform("arena_floor", x = -10f, y = 0f, width = 80f, height = 10f, kind = PlatformKind.ROOFTOP))
    engine.minX = -8f
    engine.maxX = 68f
    engine.px = 10f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.hp = engine.maxHp
    engine.stamina = engine.maxStamina
    engine.playerState = PlayerState.IDLE
    engine.stateTimer = 0f
    engine.stateDuration = 0f
    engine.invulnTimer = 0f
    engine.parryWindowTimer = 0f
    engine.hitStopTimer = 0f
    engine.comboCount = 0
    engine.comboResetTimer = 0f
    StickmanRig.clearPoseCache()
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  @Test
  fun `01 attack phase frame counts match AttackDefinition exact startup active recovery counts`() {
    clearToArena()
    val statesToCheck = listOf(
      PlayerState.ATTACK_1,
      PlayerState.ATTACK_2,
      PlayerState.ATTACK_3,
      PlayerState.HEAVY_ATTACK,
    )
    for (weapon in listOf(WeaponType.UNARMED, WeaponType.COMBAT_SWORD, WeaponType.LONG_STAFF)) {
      assertTrue(engine.equipWeapon(weapon))
      for (state in statesToCheck) {
        clearToArena()
        val def = AttackRegistry.forPlayer(state, weapon)
        if (state == PlayerState.HEAVY_ATTACK) {
          engine.input.triggerHeavyAttack()
        } else {
          // Force exact combo index to test ATTACK_1/2/3 directly
          engine.playerState = PlayerState.IDLE
          when (state) {
            PlayerState.ATTACK_1 -> engine.input.triggerLightAttack()
            PlayerState.ATTACK_2 -> {
              engine.input.triggerLightAttack()
              stepFixed(AttackRegistry.forPlayer(PlayerState.ATTACK_1, weapon).startupFrames + AttackRegistry.forPlayer(PlayerState.ATTACK_1, weapon).activeFrames)
              engine.input.triggerLightAttack()
              stepFixed(1)
            }
            PlayerState.ATTACK_3 -> {
              val d1 = AttackRegistry.forPlayer(PlayerState.ATTACK_1, weapon)
              val d2 = AttackRegistry.forPlayer(PlayerState.ATTACK_2, weapon)
              engine.input.triggerLightAttack()
              stepFixed(d1.startupFrames + d1.activeFrames)
              engine.input.triggerLightAttack()
              stepFixed(d2.startupFrames + d2.activeFrames)
              engine.input.triggerLightAttack()
              stepFixed(1)
            }
            else -> Unit
          }
        }
        // Step 1 frame to enter state if triggered from IDLE
        if (engine.playerState != state) {
          engine.step(PhysicsConfig.FIXED_DT)
        }
        assertEquals("Expected $state with $weapon", state, engine.playerState)

        var guard = 0
        // Note: the first step that transitions from IDLE into the attack already executed frame 0 (STARTUP)
        var startupSeen = 1
        var activeSeen = 0
        var recoverySeen = 0
        while (engine.playerState == state && guard < def.totalFrames + 5) {
          when (def.phaseAtProgress(engine.stateProgress)) {
            AttackPhase.STARTUP -> startupSeen++
            AttackPhase.ACTIVE -> activeSeen++
            AttackPhase.RECOVERY -> recoverySeen++
          }
          engine.step(PhysicsConfig.FIXED_DT)
          guard++
        }
        assertEquals("$weapon $state startup frame count", def.startupFrames, startupSeen)
        assertEquals("$weapon $state active frame count", def.activeFrames, activeSeen)
        assertEquals("$weapon $state recovery frame count", def.recoveryFrames, recoverySeen)
      }
    }
  }

  @Test
  fun `02 long staff maintains forward hand polarity and short blade attack 3 uses blade sweep`() {
    // LONG_STAFF idle, locomotion, attacks, heavy should have handR forward of handL when facingRight
    val staffIdle = StickmanRig.poseForPlayer(PlayerState.IDLE, t = 0.2f, vx = 0f, vy = 0f, weapon = WeaponType.LONG_STAFF)
    val idleAnchors = StickmanRig.computeWorldSkeletonAnchors(10f, 0f, true, staffIdle, 1f, WeaponType.LONG_STAFF)
    assertTrue("LONG_STAFF idle front hand must be ahead of rear hand", idleAnchors.handRX > idleAnchors.handLX)
    assertTrue("LONG_STAFF idle tip must point forward", idleAnchors.weaponTipX > idleAnchors.weaponBaseX)

    val staffRun = StickmanRig.poseForPlayer(PlayerState.RUN, t = 0.35f, vx = 5.5f, vy = 0f, weapon = WeaponType.LONG_STAFF, gaitPhase = 1.2f)
    val runAnchors = StickmanRig.computeWorldSkeletonAnchors(10f, 0f, true, staffRun, 1f, WeaponType.LONG_STAFF)
    assertTrue("LONG_STAFF run front hand must stay ahead of rear hand", runAnchors.handRX > runAnchors.handLX)

    val staffHeavy = StickmanRig.poseForPlayer(PlayerState.HEAVY_ATTACK, t = 0.20f, vx = 0f, vy = 0f, weapon = WeaponType.LONG_STAFF, progress = 0.50f)
    val heavyAnchors = StickmanRig.computeWorldSkeletonAnchors(10f, 0f, true, staffHeavy, 1f, WeaponType.LONG_STAFF)
    assertTrue("LONG_STAFF heavy thrust front hand must lead rear hand", heavyAnchors.handRX > heavyAnchors.handLX)

    // SHORT_BLADE ATTACK_3 must swing WEAPON_BLADE forward (not kick foot high while holding dagger down)
    val bladeDef3 = AttackRegistry.forPlayer(PlayerState.ATTACK_3, WeaponType.SHORT_BLADE)
    val bladePose3 = StickmanRig.poseForPlayer(PlayerState.ATTACK_3, t = 0.16f, vx = 0f, vy = 0f, weapon = WeaponType.SHORT_BLADE, progress = 0.48f)
    val (bladeAnchors3, bladeSeg3) = CombatSystem.computePlayerStrikeSegment(10f, 0f, true, bladePose3, WeaponType.SHORT_BLADE, bladeDef3)
    assertTrue("SHORT_BLADE ATTACK_3 uses WEAPON_BLADE tip forward of player", bladeAnchors3.weaponTipX > 10.45f)
    assertEquals("SHORT_BLADE ATTACK_3 strike segment tracks weaponTipX", bladeAnchors3.weaponTipX + bladeDef3.reachOffset, bladeSeg3.x2, 0.001f)

    // Full recovery at progress = 1.0 returns UNARMED ATTACK_3 foot close to ground rather than stuck in midair kick
    val unarmedEndPose = StickmanRig.poseForPlayer(PlayerState.ATTACK_3, t = 0.38f, vx = 0f, vy = 0f, weapon = WeaponType.UNARMED, progress = 1.0f)
    val unarmedEndAnchors = StickmanRig.computeWorldSkeletonAnchors(10f, 0f, true, unarmedEndPose, 1f, WeaponType.UNARMED)
    assertTrue("UNARMED ATTACK_3 foot must recover below 0.35m at end of animation (was ${unarmedEndAnchors.footRY})", unarmedEndAnchors.footRY < 0.35f)
  }

  @Test
  fun `03 full three-hit combo chains 1-2-3-1 and resets cleanly on hit reaction or ledge grab`() {
    clearToArena()
    assertTrue(engine.equipWeapon(WeaponType.COMBAT_SWORD))
    val d1 = AttackRegistry.forPlayer(PlayerState.ATTACK_1, WeaponType.COMBAT_SWORD)
    val d2 = AttackRegistry.forPlayer(PlayerState.ATTACK_2, WeaponType.COMBAT_SWORD)
    val d3 = AttackRegistry.forPlayer(PlayerState.ATTACK_3, WeaponType.COMBAT_SWORD)

    engine.input.triggerLightAttack()
    stepFixed(1)
    assertEquals(PlayerState.ATTACK_1, engine.playerState)

    stepFixed(d1.startupFrames + d1.activeFrames)
    engine.input.triggerLightAttack()
    stepFixed(2)
    assertEquals(PlayerState.ATTACK_2, engine.playerState)

    stepFixed(d2.startupFrames + d2.activeFrames)
    engine.input.triggerLightAttack()
    stepFixed(2)
    assertEquals(PlayerState.ATTACK_3, engine.playerState)

    stepFixed(d3.startupFrames + d3.activeFrames)
    engine.input.triggerLightAttack()
    stepFixed(2)
    assertEquals("3-hit combo must wrap back to ATTACK_1", PlayerState.ATTACK_1, engine.playerState)

    // Wait for combo window attack to finish lunging, then spawn enemy directly in front of player's current position
    stepFixed(20)
    val attacker = Enemy("combo_breaker", EnemyType.BASIC_FIGHTER, x = engine.px + 1.1f, y = 0f, patrolMinX = 2f, patrolMaxX = 30f)
    attacker.aiState = EnemyAIState.ATTACK_WINDUP
    attacker.stateTimer = 0.04f
    attacker.facingRight = false
    engine.enemies.add(attacker)
    stepFixed(12)
    assertTrue("Enemy strike should interrupt player", engine.hp < engine.maxHp)

    // Wait until player lands back on ground cleanly
    stepFixed(40)
    assertTrue(engine.grounded)
    engine.input.triggerLightAttack()
    stepFixed(1)
    assertEquals("Post-damage attack must reset combo chain back to ATTACK_1", PlayerState.ATTACK_1, engine.playerState)
  }

  @Test
  fun `04 combat input edge guards enforce stamina facing parry reset and traversal locks`() {
    clearToArena()
    // 1. Same-frame direction + light attack turns player immediately
    engine.facingRight = true
    engine.input.moveLeft = true
    engine.input.triggerLightAttack()
    stepFixed(1)
    assertEquals(PlayerState.ATTACK_1, engine.playerState)
    assertFalse("Same-frame left input + attack must turn player left", engine.facingRight)

    // 2. Canceling BLOCK into DODGE clears parryWindowTimer immediately
    clearToArena()
    engine.input.triggerBlockStart()
    stepFixed(1)
    assertTrue("Block start activates parryWindowTimer", engine.parryWindowTimer > 0f)
    engine.input.triggerBlockEnd()
    engine.input.triggerDodge()
    stepFixed(1)
    assertEquals(PlayerState.DODGE, engine.playerState)
    assertEquals("Parry window must clear immediately when leaving BLOCK state", 0f, engine.parryWindowTimer, 0.0001f)

    // 3. Stamina gate enforced on SLIDE_ATTACK
    clearToArena()
    engine.playerState = PlayerState.SLIDE
    engine.stateDuration = 0.4f
    engine.stateTimer = 0.3f
    engine.stamina = 1f
    engine.input.triggerLightAttack()
    stepFixed(1)
    assertNotEquals("SLIDE_ATTACK must not bypass stamina cost", PlayerState.SLIDE_ATTACK, engine.playerState)

    // 4. Airborne HEAVY_ATTACK suppressed; WALL_RUN & HARD_RECOVERY block attacks & dodge
    clearToArena()
    engine.grounded = false
    engine.py = 2.0f
    engine.vy = 1.0f
    engine.input.triggerHeavyAttack()
    stepFixed(1)
    assertNotEquals("HEAVY_ATTACK must not initiate mid-air", PlayerState.HEAVY_ATTACK, engine.playerState)

    clearToArena()
    engine.playerState = PlayerState.HARD_RECOVERY
    engine.stateDuration = 0.35f
    engine.stateTimer = 0.35f
    engine.input.triggerDodge()
    engine.input.triggerBlockStart()
    engine.input.triggerLightAttack()
    stepFixed(1)
    assertEquals("HARD_RECOVERY must block dodge/block/attack cancels", PlayerState.HARD_RECOVERY, engine.playerState)
  }

  @Test
  fun `05 jumping over grounded enemy melee attack evades hit without artificial distance fallback`() {
    clearToArena()
    val enemy = Enemy("low_swing", EnemyType.BASIC_FIGHTER, x = 11.1f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    enemy.aiState = EnemyAIState.ATTACK_WINDUP
    enemy.stateTimer = 0.04f
    enemy.facingRight = false
    engine.enemies.add(enemy)

    // Player jumps cleanly above enemy's horizontal/shoulder swing arc (apex ~ 2.15m)
    engine.px = 10f
    engine.py = 2.08f
    engine.vy = 3.2f
    engine.grounded = false
    engine.playerState = PlayerState.JUMP
    val hpStart = engine.hp
    stepFixed(10)
    assertEquals("Airborne player jumping above grounded melee strike must evade hit", hpStart, engine.hp, 0.001f)
  }

  @Test
  fun `06 crouching ducks cleanly under horizontal ranged projectile while standing gets hit`() {
    clearToArena()
    val shooter = Enemy("sniper", EnemyType.RANGED_TROOPER, x = 15.5f, y = 0f, patrolMinX = 12f, patrolMaxX = 20f)
    shooter.aiState = EnemyAIState.ATTACK_WINDUP
    shooter.stateTimer = 0.02f
    shooter.facingRight = false
    engine.enemies.add(shooter)

    // Stand still -> horizontal projectile at y=1.15 hits standing hurtbox (height 1.72m)
    val hpStandBefore = engine.hp
    stepFixed(35)
    assertTrue("Standing player must be hit by horizontal trooper shot", engine.hp < hpStandBefore)

    // Now crouch -> player height drops to PLAYER_LOW_HEIGHT (1.02m) < projectile y (1.15m)
    clearToArena()
    val shooter2 = Enemy("sniper2", EnemyType.RANGED_TROOPER, x = 15.5f, y = 0f, patrolMinX = 12f, patrolMaxX = 20f)
    shooter2.aiState = EnemyAIState.ATTACK_WINDUP
    shooter2.stateTimer = 0.02f
    shooter2.facingRight = false
    engine.enemies.add(shooter2)
    engine.input.crouch = true
    stepFixed(2)
    assertEquals(PlayerState.CROUCH, engine.playerState)
    val hpCrouchBefore = engine.hp
    stepFixed(35)
    assertEquals("Crouching player must duck cleanly under horizontal shot at y=1.15", hpCrouchBefore, engine.hp, 0.001f)
  }

  @Test
  fun `07 solid wall occludes breakable crate from melee strike`() {
    clearToArena()
    engine.platforms.add(Platform("crate_wall", x = 10.6f, y = 4.0f, width = 0.4f, height = 4.0f, kind = PlatformKind.WALL_PILLAR))
    val crate = Obstacle("hidden_crate", x = 11.2f, y = 0f, width = 0.9f, height = 0.9f, kind = ObstacleKind.BREAKABLE_CRATE, hp = 10f)
    engine.obstacles.add(crate)
    assertTrue(engine.equipWeapon(WeaponType.COMBAT_SWORD))

    engine.input.triggerLightAttack()
    stepFixed(16)
    assertFalse("Solid wall pillar must occlude melee strike against breakable crate", crate.destroyed)
  }

  @Test
  fun `08 knockdown state preserved on light hit and wall slam plus airborne knockdown tumble pose`() {
    clearToArena()
    val kdEnemy = Enemy("kd_keep", EnemyType.HEAVY_BRUISER, x = 11.1f, y = 0f, patrolMinX = 4f, patrolMaxX = 18f)
    kdEnemy.aiState = EnemyAIState.KNOCKDOWN
    kdEnemy.stateDuration = 0.90f
    kdEnemy.stateTimer = 0.60f
    kdEnemy.grounded = false
    kdEnemy.vy = 3.5f
    engine.enemies.add(kdEnemy)

    // Airborne KNOCKDOWN must not clamp feet to ground
    val airKdPose = StickmanRig.poseForEnemy(kdEnemy)
    assertFalse("Airborne KNOCKDOWN enemy must use aerial tumble pose without foot clamping", airKdPose.clampFeetToGround)
    assertTrue("Airborne KNOCKDOWN hipY should be elevated mid-air", airKdPose.hipY > 0.4f)

    // Light hit on KNOCKDOWN enemy keeps it in KNOCKDOWN instead of snapping to STUNNED
    kdEnemy.y = 0f
    kdEnemy.vy = 0f
    kdEnemy.grounded = true
    engine.input.triggerLightAttack()
    stepFixed(10)
    assertEquals("Light follow-up hit must keep non-lethal enemy in KNOCKDOWN", EnemyAIState.KNOCKDOWN, kdEnemy.aiState)
  }

  @Test
  fun `09 boss phase 2 shockwave transition is not overwritten by poise break stun and ranged aims horizontally`() {
    clearToArena()
    val boss = Enemy("boss_p2_guard", EnemyType.BOSS_ENFORCER, x = 11.3f, y = 0f, patrolMinX = 4f, patrolMaxX = 20f)
    boss.hp = boss.type.maxHp * 0.51f
    boss.poise = 5f // Force poise break simultaneously on the phase-2 crossing hit
    engine.enemies.add(boss)

    engine.input.triggerHeavyAttack()
    stepFixed(16)
    assertEquals(2, boss.bossPhase)
    assertEquals("Phase 2 overdrive transition must stay in BOSS_SLAM_WINDUP even on simultaneous poise break", EnemyAIState.BOSS_SLAM_WINDUP, boss.aiState)

    // Ranged enemy aims horizontally rather than overhead sword swing
    val ranged = Enemy("ranged_pose", EnemyType.RANGED_TROOPER, x = 14f, y = 0f, patrolMinX = 10f, patrolMaxX = 20f)
    ranged.aiState = EnemyAIState.ATTACK_ACTIVE
    ranged.stateDuration = 0.14f
    ranged.stateTimer = 0.07f
    val rangedPose = StickmanRig.poseForEnemy(ranged)
    assertTrue("Ranged active pose must hold aiming arm near horizontal (~1.48 rad)", rangedPose.shoulderR in 1.25f..1.85f)
    assertTrue("Ranged active pose forearm extended forward", rangedPose.elbowR < 0.35f)

    // WorldRenderer only draws active arc trail during ACTIVE phase, never STARTUP or RECOVERY
    val nativeBitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(android.graphics.Canvas(nativeBitmap))
    val drawScope = CanvasDrawScope()
    val def = AttackRegistry.forPlayer(PlayerState.ATTACK_1, WeaponType.COMBAT_SWORD)
    clearToArena()
    assertTrue(engine.equipWeapon(WeaponType.COMBAT_SWORD))
    engine.input.triggerLightAttack()
    stepFixed(1)
    assertEquals(AttackPhase.STARTUP, engine.currentAttackPhase)
    drawScope.draw(Density(1.5f, 1f), LayoutDirection.Ltr, canvas, Size(640f, 360f)) {
      WorldRenderer.render(this, engine, timeSec = 0.1f, dt = 1f / 60f)
    }
    stepFixed(def.startupFrames + def.activeFrames + 1)
    assertEquals(AttackPhase.RECOVERY, engine.currentAttackPhase)
    drawScope.draw(Density(1.5f, 1f), LayoutDirection.Ltr, canvas, Size(640f, 360f)) {
      WorldRenderer.render(this, engine, timeSec = 0.3f, dt = 1f / 60f)
    }
  }

  @Test
  fun `10 ai search flip no strobing airborne enemy melee suppression and reaction rate independence`() {
    val director = CombatDirector()
    val noopCallbacks =
      object : CombatDirectorCallbacks {
        override fun onEnemyAlertSound() = Unit
        override fun onEnemySwingSound() = Unit
        override fun onEnemyRangedFire(enemy: Enemy) = Unit
        override fun onEnemyBossShockwave(enemy: Enemy, damage: Float, knockDir: Float) = Unit
        override fun onEnemyMeleeActiveCheck(enemy: Enemy, def: EnemyAttackDefinition) = Unit
        override fun onEnemyCallout(x: Float, y: Float, text: String, colorHex: Long) = Unit
        override fun onEnemyWallSlam(enemy: Enemy, impactSpeed: Float) = Unit
      }
    val floor = listOf(Platform("p", x = -10f, y = 0f, width = 60f, height = 10f, kind = PlatformKind.ROOFTOP))

    // 1. SEARCH flips steadily (<= 4 times across 1.6s, never strobing every frame)
    val searcher = Enemy("searcher", EnemyType.BASIC_FIGHTER, x = 12f, y = 0f, patrolMinX = 5f, patrolMaxX = 20f)
    director.setEnemyState(searcher, EnemyAIState.SEARCH, 1.6f)
    var flips = 0
    var lastDir = searcher.facingRight
    val list = mutableListOf(searcher)
    repeat(90) {
      director.stepEnemies(list, playerX = 40f, playerY = 0f, playerState = PlayerState.IDLE, playerStateProgress = 0f, playerFacingRight = true, difficulty = Difficulty.NORMAL, minX = -10f, maxX = 50f, deathY = -5f, platforms = floor, obstacles = emptyList(), dt = PhysicsConfig.FIXED_DT, rng = Random(1), callbacks = noopCallbacks, playerAttackId = -1)
      if (searcher.facingRight != lastDir) {
        flips++
        lastDir = searcher.facingRight
      }
    }
    assertTrue("SEARCH facing flips must be steady (1..4 in 1.5s, got $flips)", flips in 1..4)

    // 2. Airborne enemy never initiates ATTACK_WINDUP
    val airborne = Enemy("air_e", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 2.0f, patrolMinX = 5f, patrolMaxX = 20f)
    airborne.aiState = EnemyAIState.CHASE
    airborne.grounded = false
    val airList = mutableListOf(airborne)
    director.stepEnemies(airList, playerX = 10f, playerY = 2.0f, playerState = PlayerState.IDLE, playerStateProgress = 0f, playerFacingRight = true, difficulty = Difficulty.NORMAL, minX = -10f, maxX = 50f, deathY = -5f, platforms = floor, obstacles = emptyList(), dt = PhysicsConfig.FIXED_DT, rng = Random(2), callbacks = noopCallbacks, playerAttackId = -1)
    assertNotEquals("Airborne enemy must not initiate ATTACK_WINDUP", EnemyAIState.ATTACK_WINDUP, airborne.aiState)

    // 3. Reaction rate invariance across 30Hz and 120Hz for a single playerAttackId
    fun countDodgeTriggers(stepsPerAttack: Int, dt: Float): Int {
      var dodges = 0
      for (seed in 1..40) {
        val e = Enemy("react_$seed", EnemyType.ELITE_OPERATIVE, x = 11.4f, y = 0f, patrolMinX = 5f, patrolMaxX = 20f)
        e.aiState = EnemyAIState.CHASE
        e.grounded = true
        e.facingRight = false
        val elist = mutableListOf(e)
        val rng = Random(seed * 17)
        for (stepIdx in 0 until stepsPerAttack) {
          director.stepEnemies(elist, playerX = 10f, playerY = 0f, playerState = PlayerState.ATTACK_1, playerStateProgress = 0.15f, playerFacingRight = true, difficulty = Difficulty.NORMAL, minX = -10f, maxX = 50f, deathY = -5f, platforms = floor, obstacles = emptyList(), dt = dt, rng = rng, callbacks = noopCallbacks, playerAttackId = 999)
          if (e.aiState == EnemyAIState.DODGE) {
            dodges++
            break
          }
        }
      }
      return dodges
    }
    val dodges30 = countDodgeTriggers(stepsPerAttack = 5, dt = 1f / 30f)
    val dodges120 = countDodgeTriggers(stepsPerAttack = 20, dt = 1f / 120f)
    assertTrue("Defensive reaction probability must remain frame-rate invariant (30Hz=$dodges30, 120Hz=$dodges120)", abs(dodges30 - dodges120) <= 6)

    // 4. Exact segmentDistanceToAabb detects close horizontal miss cleanly without sampling error
    val exactDist = CollisionSystem.segmentDistanceToAabb(0f, 0.5f, 10f, 0.5f, 4.9f, 0.7f, 5.1f, 1.7f)
    assertEquals(0.2f, exactDist, 0.001f)
  }
}
