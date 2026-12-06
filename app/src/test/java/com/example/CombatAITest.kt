package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.physics.PhysicsConfig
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
class CombatAITest {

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
    engine.setRandomSeed(101L)
  }

  private fun clearToAIArena() {
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.platforms.add(Platform("ai_floor", x = -10f, y = 0f, width = 80f, height = 10f, kind = PlatformKind.ROOFTOP))
    engine.minX = -8f
    engine.maxX = 68f
    engine.px = 5f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.hp = engine.maxHp
    engine.stamina = engine.maxStamina
    engine.bossDefeated = false
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  @Test
  fun `01 patrol transitions through suspicious to chase on direct line of sight`() {
    clearToAIArena()
    val scout = Enemy("ai_scout", EnemyType.BASIC_FIGHTER, x = 14.5f, y = 0f, patrolMinX = 12f, patrolMaxX = 18f)
    engine.enemies.add(scout)
    assertEquals(EnemyAIState.PATROL, scout.aiState)

    stepFixed(5)
    assertEquals(EnemyAIState.SUSPICIOUS, scout.aiState)

    stepFixed(35)
    assertEquals(EnemyAIState.CHASE, scout.aiState)
  }

  @Test
  fun `02 solid wall occludes patrol detection until line of sight clears`() {
    clearToAIArena()
    engine.platforms.add(Platform("los_wall", x = 9.0f, y = 4.0f, width = 1.0f, height = 4.0f, kind = PlatformKind.WALL_PILLAR))
    val guard = Enemy("ai_occluded", EnemyType.BASIC_FIGHTER, x = 13.5f, y = 0f, patrolMinX = 12f, patrolMaxX = 16f)
    engine.enemies.add(guard)

    stepFixed(40)
    assertEquals("Guard behind solid pillar must remain in PATROL", EnemyAIState.PATROL, guard.aiState)
  }

  @Test
  fun `03 breaking line of sight after suspicion enters investigate search and returns to patrol`() {
    clearToAIArena()
    val guard = Enemy("ai_investigate", EnemyType.BASIC_FIGHTER, x = 14.5f, y = 0f, patrolMinX = 12f, patrolMaxX = 17f)
    engine.enemies.add(guard)
    stepFixed(4)
    assertEquals(EnemyAIState.SUSPICIOUS, guard.aiState)

    // Erect wall immediately so suspicion fails LoS check -> INVESTIGATE -> SEARCH -> PATROL
    engine.platforms.add(Platform("stealth_wall", x = 9.5f, y = 4.0f, width = 1.0f, height = 4.0f, kind = PlatformKind.WALL_PILLAR))
    stepFixed(35)
    assertEquals(EnemyAIState.INVESTIGATE, guard.aiState)

    stepFixed(160)
    assertTrue(
      "Enemy should transition through SEARCH back to PATROL after losing target",
      guard.aiState == EnemyAIState.SEARCH || guard.aiState == EnemyAIState.PATROL,
    )
    stepFixed(120)
    assertEquals(EnemyAIState.PATROL, guard.aiState)
  }

  @Test
  fun `04 melee enemy executes windup active and recovery sequence cleanly`() {
    clearToAIArena()
    val fighter = Enemy("ai_melee", EnemyType.BASIC_FIGHTER, x = 6.2f, y = 0f, patrolMinX = 2f, patrolMaxX = 12f)
    fighter.aiState = EnemyAIState.CHASE
    fighter.facingRight = false
    engine.enemies.add(fighter)

    var sawWindup = false
    var sawActive = false
    var sawRecovery = false
    repeat(90) {
      engine.step(PhysicsConfig.FIXED_DT)
      when (fighter.aiState) {
        EnemyAIState.ATTACK_WINDUP -> sawWindup = true
        EnemyAIState.ATTACK_ACTIVE -> sawActive = true
        EnemyAIState.ATTACK_RECOVERY -> sawRecovery = true
        else -> Unit
      }
    }
    assertTrue("Enemy must execute ATTACK_WINDUP", sawWindup)
    assertTrue("Enemy must execute ATTACK_ACTIVE", sawActive)
    assertTrue("Enemy must execute ATTACK_RECOVERY", sawRecovery)
  }

  @Test
  fun `05 ranged trooper retreats from close range and fires projectiles in combat band`() {
    clearToAIArena()
    engine.px = 10f
    val shooter = Enemy("ai_ranged", EnemyType.RANGED_TROOPER, x = 11.5f, y = 0f, patrolMinX = 8f, patrolMaxX = 22f)
    shooter.aiState = EnemyAIState.CHASE
    engine.enemies.add(shooter)

    stepFixed(45)
    assertTrue("Ranged trooper inside 4.2m min band must back away", shooter.x > 12.0f)

    // Place trooper squarely inside preferred fire band [4.2..9.2]
    shooter.x = 16.5f
    shooter.attackCooldown = 0f
    shooter.aiState = EnemyAIState.CHASE
    stepFixed(40)
    assertTrue("Ranged trooper inside firing band should launch projectile", engine.projectiles.any { !it.fromPlayer })
  }

  @Test
  fun `06 wall slam finishing blow on boss marks bossDefeated and unlocks extraction`() {
    clearToAIArena()
    engine.platforms.add(Platform("boss_wall", x = 12.0f, y = 5.0f, width = 1.5f, height = 5.0f, kind = PlatformKind.WALL_PILLAR))
    val boss = Enemy("ai_boss_slam", EnemyType.BOSS_ENFORCER, x = 11.25f, y = 0f, patrolMinX = 5f, patrolMaxX = 15f)
    boss.hp = PhysicsConfig.WALL_SLAM_BONUS_DAMAGE - 2f
    boss.aiState = EnemyAIState.STUNNED
    boss.stateTimer = 0.6f
    boss.vx = 11.5f
    engine.enemies.add(boss)

    stepFixed(6)
    assertEquals(EnemyAIState.DEFEATED, boss.aiState)
    assertTrue("Killing boss via wall slam must set bossDefeated=true", engine.bossDefeated)
    assertFalse("Defeated boss must stay below wall face", boss.x + boss.colliderHalfWidth > 12.05f)
  }
}
