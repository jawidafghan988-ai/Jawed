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
import com.example.game.combat.AttackRegistry
import com.example.game.combat.CombatSystem
import com.example.game.combat.HitboxAnchorKind
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.PlayerState
import com.example.game.model.SaveData
import com.example.game.model.WeaponType
import com.example.game.renderer.StickmanRig
import com.example.game.renderer.WorldRenderer
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PerformanceStressTest {

  private lateinit var engine: GameEngine

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE).edit().clear().commit()
    val saveManager = SaveManager(context)
    saveManager.save(SaveData(unlockedWeapons = WeaponType.entries.toSet(), equippedWeapon = WeaponType.COMBAT_SWORD))
    val sound = SoundEngine().apply {
      sfxVolume = 0f
      musicVolume = 0f
    }
    engine = GameEngine(saveManager, sound)
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
  }

  @Test
  fun `enemy heavy combat simulation and offscreen render benchmark stay within budget`() {
    // Stage an enemy-heavy brawl near open rooftop zone (x ~ 22..38m)
    engine.px = 26f
    engine.py = 0f
    engine.grounded = true
    engine.facingRight = true
    assertTrue(engine.equipWeapon(WeaponType.COMBAT_SWORD))

    val types = listOf(
      EnemyType.BASIC_FIGHTER,
      EnemyType.FAST_ATTACKER,
      EnemyType.DEFENSIVE_FIGHTER,
      EnemyType.RANGED_TROOPER,
      EnemyType.HEAVY_BRUISER,
      EnemyType.ELITE_OPERATIVE,
      EnemyType.BASIC_FIGHTER,
      EnemyType.FAST_ATTACKER,
      EnemyType.RANGED_TROOPER,
    )
    types.forEachIndexed { idx, type ->
      val offset = if (idx % 2 == 0) 2.0f + idx * 0.45f else -2.0f - idx * 0.45f
      engine.enemies.add(
        Enemy(
          id = "stress_e_$idx",
          type = type,
          x = engine.px + offset,
          y = 0f,
          patrolMinX = 18f,
          patrolMaxX = 42f,
          facingRight = offset < 0f,
          hp = type.maxHp * 4f,
          aiState = EnemyAIState.APPROACH,
          poise = type.maxPoise,
        )
      )
    }

    // Bring boss in Phase 2 into the arena for full Boss + Minion concurrency
    val boss = engine.enemies.first { it.type.isBoss }
    boss.x = engine.px + 4.2f
    boss.y = 0f
    boss.hp = boss.type.maxHp * 0.45f
    boss.bossPhase = 2
    boss.aiState = EnemyAIState.CHASE

    // Warmup 120 ticks so JIT & caches settle before sampling
    repeat(120) { i ->
      engine.hp = engine.maxHp
      engine.stamina = engine.maxStamina
      if (i % 20 == 0) engine.input.triggerLightAttack()
      engine.step(1f / 60f)
    }

    val simSamplesNs = LongArray(1800)
    val runtime = Runtime.getRuntime()
    System.gc()
    val memBeforeBytes = runtime.totalMemory() - runtime.freeMemory()

    for (tick in simSamplesNs.indices) {
      engine.hp = engine.maxHp
      engine.stamina = engine.maxStamina
      when (tick % 90) {
        0 -> {
          engine.input.joystickX = if ((tick / 90) % 2 == 0) 0.9f else -0.9f
          engine.input.sprint = true
        }
        12 -> engine.input.triggerLightAttack()
        24 -> engine.input.triggerLightAttack()
        36 -> engine.input.triggerHeavyAttack()
        52 -> engine.input.triggerBlockStart()
        62 -> engine.input.triggerBlockEnd()
        68 -> engine.input.triggerDodge()
        76 -> engine.input.triggerJump()
        84 -> engine.input.releaseJump()
      }
      // Keep enemies alive during stress run so concurrency stays maxed
      for (e in engine.enemies) {
        if (e.id.startsWith("stress_e_") && e.hp < 25f) {
          e.hp = e.type.maxHp * 2f
          e.aiState = EnemyAIState.APPROACH
        }
      }
      if (boss.hp < 40f) boss.hp = boss.type.maxHp * 0.48f

      val t0 = System.nanoTime()
      engine.step(1f / 60f)
      simSamplesNs[tick] = System.nanoTime() - t0

      assertTrue("Player X became non-finite at tick $tick", engine.px.isFinite())
      assertTrue("Player Y became non-finite at tick $tick", engine.py.isFinite())
      assertTrue("Camera X became non-finite at tick $tick", engine.camera.camX.isFinite())
    }

    val memAfterUncollectedBytes = runtime.totalMemory() - runtime.freeMemory()
    System.gc()
    val memAfterRetainedBytes = runtime.totalMemory() - runtime.freeMemory()
    val sortedSim = simSamplesNs.sortedArray()
    val avgSimUs = simSamplesNs.sum() / (simSamplesNs.size * 1000.0)
    val p50SimUs = sortedSim[sortedSim.size / 2] / 1000.0
    val p95SimUs = sortedSim[(sortedSim.size * 95) / 100] / 1000.0
    val p99SimUs = sortedSim[(sortedSim.size * 99) / 100] / 1000.0
    val maxSimUs = sortedSim.last() / 1000.0
    val memUncollectedDeltaKb = (memAfterUncollectedBytes - memBeforeBytes) / 1024.0
    val memRetainedDeltaKb = (memAfterRetainedBytes - memBeforeBytes) / 1024.0

    // Offscreen Compose DrawScope render pass across combat & camera shake states
    val nativeBitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(android.graphics.Canvas(nativeBitmap))
    val drawScope = CanvasDrawScope()
    val density = Density(2.0f, 1.0f)
    val size = Size(1280f, 720f)

    // Warmup 10 draws
    repeat(10) { i ->
      drawScope.draw(density, LayoutDirection.Ltr, canvas, size) {
        WorldRenderer.render(this, engine, timeSec = i * 0.016f, dt = 1f / 60f)
      }
    }

    val renderSamplesNs = LongArray(120)
    for (frame in renderSamplesNs.indices) {
      if (frame % 15 == 0) engine.input.triggerLightAttack()
      engine.step(1f / 60f)
      val r0 = System.nanoTime()
      drawScope.draw(density, LayoutDirection.Ltr, canvas, size) {
        WorldRenderer.render(this, engine, timeSec = frame * 0.016f, dt = 1f / 60f)
      }
      renderSamplesNs[frame] = System.nanoTime() - r0
    }
    val sortedRender = renderSamplesNs.sortedArray()
    val avgRenderUs = renderSamplesNs.sum() / (renderSamplesNs.size * 1000.0)
    val p95RenderUs = sortedRender[(sortedRender.size * 95) / 100] / 1000.0
    val maxRenderUs = sortedRender.last() / 1000.0

    println(
      "PERF_TELEMETRY_JVM|enemies=${engine.enemies.size}|ticks=${simSamplesNs.size}|" +
        "sim_avg_us=${"%.1f".format(avgSimUs)}|sim_p50_us=${"%.1f".format(p50SimUs)}|" +
        "sim_p95_us=${"%.1f".format(p95SimUs)}|sim_p99_us=${"%.1f".format(p99SimUs)}|" +
        "sim_max_us=${"%.1f".format(maxSimUs)}|heap_uncollected_delta_kb=${"%.1f".format(memUncollectedDeltaKb)}|" +
        "heap_retained_delta_kb=${"%.1f".format(memRetainedDeltaKb)}|" +
        "render_cpu_avg_us=${"%.1f".format(avgRenderUs)}|render_cpu_p95_us=${"%.1f".format(p95RenderUs)}|" +
        "render_cpu_max_us=${"%.1f".format(maxRenderUs)}"
    )

    assertTrue("JVM sim avg (${avgSimUs}us) must stay well under 16.67ms budget", avgSimUs < 8_000.0)
    assertTrue("JVM sim p95 (${p95SimUs}us) must stay under 16.67ms budget", p95SimUs < 16_667.0)
    assertTrue("Camera shake visual offsets must stay finite", engine.camera.shakeOffsetPxX.isFinite() && engine.camera.shakeOffsetPxY.isFinite())
  }

  @Test
  fun `visual strike trails and skeletal anchors align across all attack states and weapons`() {
    val nativeBitmap = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(android.graphics.Canvas(nativeBitmap))
    val drawScope = CanvasDrawScope()
    val density = Density(2.0f, 1.0f)
    val size = Size(1280f, 720f)

    val attackStates = listOf(
      PlayerState.ATTACK_1,
      PlayerState.ATTACK_2,
      PlayerState.ATTACK_3,
      PlayerState.HEAVY_ATTACK,
      PlayerState.SLIDE_ATTACK,
      PlayerState.AIR_KICK,
    )

    for (weapon in WeaponType.entries) {
      for (state in attackStates) {
        val def = AttackRegistry.forPlayer(state, weapon)
        for (facingRight in listOf(true, false)) {
          val pose = StickmanRig.poseForPlayer(state, t = 0.14f, vx = 5f, vy = 0f, weapon = weapon, progress = 0.50f)
          val (anchors, strikeSeg) = CombatSystem.computePlayerStrikeSegment(12f, 0f, facingRight, pose, weapon, def)
          val dir = if (facingRight) 1f else -1f

          // Verify exact parity between WorldRenderer's anchor selection and CombatSystem's StrikeSegment tip
          val (expectedTipX, expectedTipY) =
            when (def.anchorKind) {
              HitboxAnchorKind.FOOT_RIGHT -> (anchors.footRX + dir * def.reachOffset) to anchors.footRY
              HitboxAnchorKind.FOOT_LEFT -> (anchors.footLX + dir * def.reachOffset) to anchors.footLY
              HitboxAnchorKind.FIST_LEFT -> (anchors.handLX + dir * def.reachOffset) to anchors.handLY
              HitboxAnchorKind.FIST_RIGHT -> (anchors.handRX + dir * def.reachOffset) to anchors.handRY
              HitboxAnchorKind.WEAPON_BLADE -> (anchors.weaponTipX + dir * def.reachOffset) to anchors.weaponTipY
              HitboxAnchorKind.BODY_SWEEP -> (anchors.handRX + dir * def.reachOffset) to anchors.chestY
            }
          assertTrue(expectedTipX.isFinite() && expectedTipY.isFinite())
          assertTrue(
            "Strike tip must match visual trail anchor for $state/$weapon",
            kotlin.math.abs(strikeSeg.x2 - expectedTipX) < 0.001f && kotlin.math.abs(strikeSeg.y2 - expectedTipY) < 0.001f
          )

          // Render frame with active state to verify DrawScope execution across all attack trails
          assertTrue(engine.equipWeapon(weapon))
          engine.playerState = state
          engine.facingRight = facingRight
          engine.stateDuration = def.totalDuration
          engine.stateTimer = def.totalDuration * 0.5f
          drawScope.draw(density, LayoutDirection.Ltr, canvas, size) {
            WorldRenderer.render(this, engine, timeSec = 1.25f, dt = 1f / 60f)
          }
        }
      }
    }
  }
}
