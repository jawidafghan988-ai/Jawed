package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.combat.AttackPhase
import com.example.game.combat.AttackRegistry
import com.example.game.combat.CombatSystem
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Collectible
import com.example.game.model.CollectibleKind
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.model.WeaponType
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CombatSystemTest {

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

  private fun clearToDuelArena(): Unit {
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.platforms.add(Platform("duel_floor", x = -10f, y = 0f, width = 80f, height = 10f, kind = PlatformKind.ROOFTOP))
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
    engine.invulnTimer = 0f
    engine.hitStopTimer = 0f
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  @Test
  fun `01 melee attack hits target cleanly within weapon reach`() {
    clearToDuelArena()
    val target = Enemy("t_hit", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(target)
    val startHp = target.hp

    engine.input.triggerLightAttack()
    stepFixed(12)
    assertTrue("Melee strike within reach should deal damage", target.hp < startHp)
  }

  @Test
  fun `02 melee attack misses out of range enemy cleanly`() {
    clearToDuelArena()
    val farTarget = Enemy("t_far", EnemyType.BASIC_FIGHTER, x = 14.5f, y = 0f, patrolMinX = 12f, patrolMaxX = 20f)
    engine.enemies.add(farTarget)
    val startHp = farTarget.hp

    engine.input.triggerLightAttack()
    stepFixed(12)
    assertEquals("Out-of-range enemy must not take melee damage", startHp, farTarget.hp, 0.001f)
  }

  @Test
  fun `03 melee attack only hits targets in front and misses enemies behind attacker`() {
    clearToDuelArena()
    val behindEnemy = Enemy("t_behind", EnemyType.BASIC_FIGHTER, x = 8.9f, y = 0f, patrolMinX = 5f, patrolMaxX = 12f)
    engine.enemies.add(behindEnemy)
    val startHp = behindEnemy.hp
    engine.facingRight = true

    engine.input.triggerLightAttack()
    stepFixed(12)
    assertEquals("Enemy cleanly behind attacker must not be hit by forward strike", startHp, behindEnemy.hp, 0.001f)
  }

  @Test
  fun `04 damage applies exclusively during active attack phase`() {
    clearToDuelArena()
    val target = Enemy("t_phase", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(target)
    val startHp = target.hp

    engine.input.triggerLightAttack()
    stepFixed(1)
    assertEquals(AttackPhase.STARTUP, engine.currentAttackPhase)
    assertEquals("Startup frame must not deal damage yet", startHp, target.hp, 0.001f)

    // Step into active frames
    stepFixed(7)
    assertTrue("Active phase should deal damage", target.hp < startHp)
  }

  @Test
  fun `05 no damage is dealt during startup frames`() {
    clearToDuelArena()
    val def = AttackRegistry.forPlayer(PlayerState.HEAVY_ATTACK, WeaponType.UNARMED)
    val target = Enemy("t_startup", EnemyType.BASIC_FIGHTER, x = 11.3f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(target)
    val startHp = target.hp

    engine.input.triggerHeavyAttack()
    repeat(def.startupFrames - 1) {
      engine.step(PhysicsConfig.FIXED_DT)
      assertEquals(AttackPhase.STARTUP, engine.currentAttackPhase)
      assertEquals("Zero damage allowed across all startup frames", startHp, target.hp, 0.001f)
    }
  }

  @Test
  fun `06 no damage is dealt during recovery frames`() {
    clearToDuelArena()
    val def = AttackRegistry.forPlayer(PlayerState.ATTACK_1, WeaponType.UNARMED)
    engine.input.triggerLightAttack()
    // Advance past startup + active frames into recovery without hitting anything yet
    stepFixed(def.startupFrames + def.activeFrames + 1)
    assertEquals(AttackPhase.RECOVERY, engine.currentAttackPhase)

    // Spawn enemy directly in front during recovery frames
    val lateTarget = Enemy("t_recovery", EnemyType.BASIC_FIGHTER, x = engine.px + 0.9f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(lateTarget)
    val startHp = lateTarget.hp

    stepFixed(def.recoveryFrames)
    assertEquals("Recovery frames must not register new hits", startHp, lateTarget.hp, 0.001f)
  }

  @Test
  fun `07 single attack instance never applies duplicate hits to same enemy`() {
    clearToDuelArena()
    val target = Enemy("t_dedup", EnemyType.HEAVY_BRUISER, x = 11.1f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(target)
    val startHp = target.hp

    engine.input.triggerLightAttack()
    stepFixed(18)
    val def = AttackRegistry.forPlayer(PlayerState.ATTACK_1, WeaponType.UNARMED)
    val expectedDmg = def.baseDamage
    assertEquals("Enemy should receive exactly 1 hit from single attack instance", expectedDmg, startHp - target.hp, 0.05f)
  }

  @Test
  fun `08 wide weapon sweep hits multiple adjacent enemies in single swing`() {
    clearToDuelArena()
    engine.collectibles.add(Collectible("test_sword_1", engine.px, engine.py + 0.9f, CollectibleKind.WEAPON_CACHE, "Sword", weaponGrant = WeaponType.COMBAT_SWORD))
    stepFixed(1)
    assertEquals(WeaponType.COMBAT_SWORD, engine.saveData.equippedWeapon)
    val e1 = Enemy("sweep_1", EnemyType.BASIC_FIGHTER, x = 11.1f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    val e2 = Enemy("sweep_2", EnemyType.FAST_ATTACKER, x = 11.8f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.addAll(listOf(e1, e2))

    engine.input.triggerLightAttack()
    stepFixed(14)
    assertTrue("First enemy should be hit by sword sweep", e1.hp < e1.type.maxHp)
    assertTrue("Second adjacent enemy should also be hit by wide sword sweep", e2.hp < e2.type.maxHp)
  }

  @Test
  fun `09 solid wall pillar occludes melee hit between player and enemy`() {
    clearToDuelArena()
    engine.platforms.add(Platform("shield_wall", x = 10.6f, y = 4.0f, width = 0.5f, height = 4.0f, kind = PlatformKind.WALL_PILLAR))
    val behindWall = Enemy("t_occluded", EnemyType.BASIC_FIGHTER, x = 11.6f, y = 0f, patrolMinX = 11f, patrolMaxX = 18f)
    engine.enemies.add(behindWall)
    val startHp = behindWall.hp

    engine.input.triggerLightAttack()
    stepFixed(14)
    assertEquals("Solid wall pillar must block melee hit occlusion", startHp, behindWall.hp, 0.001f)
  }

  @Test
  fun `10 skeletal hitbox and weapon tip remain synchronized with StickmanRig pose`() {
    clearToDuelArena()
    val def = AttackRegistry.forPlayer(PlayerState.ATTACK_1, WeaponType.COMBAT_SWORD)
    engine.collectibles.add(Collectible("test_sword_2", engine.px, engine.py + 0.9f, CollectibleKind.WEAPON_CACHE, "Sword", weaponGrant = WeaponType.COMBAT_SWORD))
    stepFixed(1)
    assertEquals(WeaponType.COMBAT_SWORD, engine.saveData.equippedWeapon)
    engine.input.triggerLightAttack()
    stepFixed(def.startupFrames + 2)

    val pose = StickmanRig.poseForPlayer(engine.playerState, engine.animTime, engine.vx, engine.vy, WeaponType.COMBAT_SWORD, engine.stateProgress)
    val (anchors, seg) = CombatSystem.computePlayerStrikeSegment(engine.px, engine.py, engine.facingRight, pose, WeaponType.COMBAT_SWORD, def)
    assertTrue("Weapon tip must extend forward of player during active swing", anchors.weaponTipX > engine.px + 0.5f)
    assertEquals("Strike segment tip tracks weapon tip plus reachOffset", anchors.weaponTipX + def.reachOffset, seg.x2, 0.001f)
    assertEquals("Strike segment base tracks weapon hilt", anchors.weaponBaseX, seg.x1, 0.001f)
  }

  @Test
  fun `11 frontal block reduces incoming damage and consumes stamina`() {
    clearToDuelArena()
    val attacker = Enemy("e_blocker", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    attacker.aiState = EnemyAIState.ATTACK_WINDUP
    attacker.stateTimer = 0.25f
    attacker.facingRight = false
    engine.enemies.add(attacker)

    // Hold block well ahead of hit so parry window (9 frames = 0.15s) expires into sustained guard
    engine.input.triggerBlockStart()
    stepFixed(12)
    assertEquals(PlayerState.BLOCK, engine.playerState)
    val hpBefore = engine.hp
    val stamBefore = engine.stamina

    // Let enemy complete windup + active strike
    stepFixed(14)
    val damageTaken = hpBefore - engine.hp
    assertTrue("Frontal guard should allow reduced chip damage instead of full 10f hit", damageTaken in 0.5f..4.0f)
    assertTrue("Frontal guard must consume stamina", engine.stamina < stamBefore)
  }

  @Test
  fun `12 attack from behind bypasses player directional block and parry`() {
    clearToDuelArena()
    val backstabber = Enemy("e_behind", EnemyType.BASIC_FIGHTER, x = 8.9f, y = 0f, patrolMinX = 5f, patrolMaxX = 15f)
    backstabber.aiState = EnemyAIState.ATTACK_WINDUP
    backstabber.stateTimer = 0.06f
    backstabber.facingRight = true
    engine.enemies.add(backstabber)

    engine.facingRight = true // Player facing RIGHT while enemy attacks from LEFT (behind)
    engine.input.triggerBlockStart()
    val hpBefore = engine.hp
    stepFixed(12)

    assertTrue("Rear strike should bypass directional block/parry for full hit", hpBefore - engine.hp >= 9.0f)
    assertFalse("Rear strike must not trigger parry", engine.playerState == PlayerState.PARRY)
  }

  @Test
  fun `13 timed parry inside active window negates damage stuns enemy and awards score`() {
    clearToDuelArena()
    val attacker = Enemy("e_parry", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    attacker.aiState = EnemyAIState.ATTACK_WINDUP
    attacker.stateTimer = 0.05f
    attacker.facingRight = false
    engine.enemies.add(attacker)

    val hpBefore = engine.hp
    val scoreBefore = engine.score
    engine.facingRight = true
    engine.input.triggerBlockStart() // starts 9-frame (~0.15s) parry window
    stepFixed(8)

    assertEquals("Timed parry should negate all health damage", hpBefore, engine.hp, 0.001f)
    assertEquals("Parried enemy must enter STUNNED state", EnemyAIState.STUNNED, attacker.aiState)
    assertTrue("Parry should award bonus score", engine.score >= scoreBefore + 150)
  }

  @Test
  fun `14 early block outside parry window falls back to chip guard instead of parrying`() {
    clearToDuelArena()
    val attacker = Enemy("e_late_parry", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    attacker.aiState = EnemyAIState.ATTACK_WINDUP
    attacker.stateTimer = 0.30f // 18 frames until active, longer than 9-frame parry window
    attacker.facingRight = false
    engine.enemies.add(attacker)

    engine.input.triggerBlockStart()
    stepFixed(24)

    assertTrue("Block held too early must fall back to chip guard, not zero-damage parry", engine.hp < engine.maxHp)
    assertFalse("Enemy must not be parry-stunned when parry window expired", attacker.aiState == EnemyAIState.STUNNED)
  }

  @Test
  fun `15 dodge evades incoming strike during i-frame window and takes damage when mistimed`() {
    clearToDuelArena()
    val attacker = Enemy("e_dodge_good", EnemyType.BASIC_FIGHTER, x = 11.1f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    attacker.aiState = EnemyAIState.ATTACK_WINDUP
    attacker.stateTimer = 0.04f
    attacker.facingRight = false
    engine.enemies.add(attacker)

    val hpBefore = engine.hp
    engine.input.triggerDodge()
    stepFixed(6) // inside 8-frame I-frame window
    assertEquals("Dodge during early 8-frame I-frames must evade strike completely", hpBefore, engine.hp, 0.001f)

    // Now test late dodge past 8-frame I-frames
    clearToDuelArena()
    val lateAttacker = Enemy("e_dodge_late", EnemyType.BASIC_FIGHTER, x = 13.0f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    lateAttacker.aiState = EnemyAIState.ATTACK_WINDUP
    lateAttacker.stateTimer = 0.22f // active around frame 14 (well after 8-frame I-frames!)
    lateAttacker.facingRight = false
    engine.enemies.add(lateAttacker)

    engine.facingRight = true
    engine.input.triggerDodge() // dashes toward x~12
    stepFixed(16)
    assertTrue("Vulnerability after I-frame window expires must allow enemy strike to land", engine.hp < engine.maxHp)
  }

  @Test
  fun `16 stamina consumption enforced and prevents attacks when exhausted`() {
    clearToDuelArena()
    engine.stamina = 3f
    engine.input.triggerHeavyAttack()
    stepFixed(3)
    assertFalse("Exhausted player must not start heavy attack", engine.playerState == PlayerState.HEAVY_ATTACK)

    engine.stamina = 40f
    val stamStart = engine.stamina
    engine.input.triggerLightAttack()
    stepFixed(2)
    assertEquals(PlayerState.ATTACK_1, engine.playerState)
    assertTrue("Light attack must consume stamina", engine.stamina < stamStart)
  }

  @Test
  fun `17 heavy attack breaks enemy guard and staggers juggernaut on poise break`() {
    clearToDuelArena()
    val blocker = Enemy("e_blk", EnemyType.DEFENSIVE_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    blocker.aiState = EnemyAIState.BLOCK
    blocker.stateTimer = 2.0f
    blocker.facingRight = false
    engine.enemies.add(blocker)

    engine.input.triggerHeavyAttack()
    stepFixed(18)
    assertTrue("Heavy attack must break defensive guard", blocker.guardStability <= 0.1f)
    assertTrue("Broken blocker should be knocked down or stunned", blocker.aiState == EnemyAIState.KNOCKDOWN || blocker.aiState == EnemyAIState.STUNNED)
  }

  @Test
  fun `18 knockdown enters knockdown state and recovers cleanly through get up into chase`() {
    clearToDuelArena()
    val guard = Enemy("e_kd", EnemyType.BASIC_FIGHTER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(guard)

    engine.input.triggerHeavyAttack()
    stepFixed(20)
    assertEquals("Heavy attack should knock down standard enemy", EnemyAIState.KNOCKDOWN, guard.aiState)

    // Advance past knockdown duration (0.90s after critical hitstop) into GET_UP (0.36s)
    stepFixed(56)
    assertTrue("Enemy should recover through GET_UP before resuming CHASE", guard.aiState == EnemyAIState.GET_UP || guard.aiState == EnemyAIState.CHASE)

    stepFixed(35)
    assertEquals("Enemy should resume CHASE after completing GET_UP", EnemyAIState.CHASE, guard.aiState)
  }

  @Test
  fun `19 combat input buffer chains recovery cancel and survives hit stop`() {
    clearToDuelArena()
    val target = Enemy("e_buf", EnemyType.HEAVY_BRUISER, x = 11.2f, y = 0f, patrolMinX = 5f, patrolMaxX = 18f)
    engine.enemies.add(target)

    // 1. Trigger Attack 1 and connect -> enters hitStopTimer > 0
    engine.input.triggerLightAttack()
    stepFixed(7)
    assertTrue("Landing hit should engage hitStopTimer", engine.hitStopTimer > 0f || engine.playerState == PlayerState.ATTACK_1)

    // Press Light Attack DURING Hit Stop -> buffer must hold it until recovery cancel!
    engine.input.triggerLightAttack()
    stepFixed(10)
    assertEquals("Buffered light attack during hitstop/recovery must chain into ATTACK_2", PlayerState.ATTACK_2, engine.playerState)
  }

  @Test
  fun `20 combat director limits concurrent attackers and drives boss phase two shockwave`() {
    clearToDuelArena()
    val mob =
      (1..4).map { idx ->
        Enemy("mob_$idx", EnemyType.BASIC_FIGHTER, x = 12.2f + idx * 0.7f, y = 0f, patrolMinX = 5f, patrolMaxX = 25f)
      }
    engine.enemies.addAll(mob)

    stepFixed(35)
    val tokenHolders = engine.enemies.count { it.hasAttackerToken }
    assertTrue("CombatDirector must cap simultaneous melee attacker tokens to <= 2 (got $tokenHolders)", tokenHolders <= 2)

    // Test Boss Phase 1 -> Phase 2 shockwave transition & recovery
    clearToDuelArena()
    val boss = Enemy("test_boss", EnemyType.BOSS_ENFORCER, x = 11.4f, y = 0f, patrolMinX = 6f, patrolMaxX = 20f)
    boss.hp = boss.type.maxHp * 0.52f
    engine.enemies.add(boss)

    engine.input.triggerHeavyAttack()
    stepFixed(18)
    assertEquals("Dropping boss below 50% HP must trigger Phase 2 Overdrive", 2, boss.bossPhase)
    assertEquals("Boss phase 2 transition must enter shockwave windup", EnemyAIState.BOSS_SLAM_WINDUP, boss.aiState)

    // Step through 0.72s windup into BOSS_RECOVERY
    stepFixed(46)
    assertEquals("Boss must enter vulnerable BOSS_RECOVERY after shockwave slam", EnemyAIState.BOSS_RECOVERY, boss.aiState)
  }
}
