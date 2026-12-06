package com.example.game.combat

import com.example.game.model.EnemyType
import com.example.game.model.PlayerState
import com.example.game.model.WeaponType
import com.example.game.physics.PhysicsConfig
import kotlin.math.roundToInt

enum class AttackPhase {
  STARTUP,
  ACTIVE,
  RECOVERY,
}

enum class HitboxAnchorKind {
  FIST_RIGHT,
  FIST_LEFT,
  FOOT_RIGHT,
  FOOT_LEFT,
  WEAPON_BLADE,
  BODY_SWEEP,
}

enum class HitStopTier(val durationSeconds: Float) {
  NONE(0f),
  LIGHT(0.036f),
  HEAVY(0.072f),
  CRITICAL(0.105f),
}

data class AttackDefinition(
  val id: String,
  val state: PlayerState,
  val weaponType: WeaponType,
  val startupFrames: Int,
  val activeFrames: Int,
  val recoveryFrames: Int,
  val staminaCost: Float,
  val baseDamage: Float,
  val impulseMagnitude: Float,
  val verticalImpulse: Float,
  val poiseDamage: Float,
  val staggerDuration: Float,
  val hitboxRadius: Float,
  val reachOffset: Float,
  val anchorKind: HitboxAnchorKind,
  val isHeavy: Boolean = false,
  val breaksGuard: Boolean = false,
  val causesKnockdown: Boolean = false,
  val multiTarget: Boolean = true,
  val maxHitsPerTarget: Int = 1,
  val hitStopTier: HitStopTier = HitStopTier.LIGHT,
  val lungeSpeed: Float = 2.8f,
  val canCancelAfterActive: Boolean = true,
) {
  val totalFrames: Int get() = (startupFrames + activeFrames + recoveryFrames).coerceAtLeast(1)
  val totalDuration: Float get() = totalFrames * PhysicsConfig.FIXED_DT
  val startupFraction: Float get() = startupFrames.toFloat() / totalFrames
  val activeEndFraction: Float get() = (startupFrames + activeFrames).toFloat() / totalFrames

  fun phaseAtProgress(progress: Float): AttackPhase =
    when {
      progress < startupFraction - 1e-4f -> AttackPhase.STARTUP
      progress < activeEndFraction - 1e-4f -> AttackPhase.ACTIVE
      else -> AttackPhase.RECOVERY
    }

  fun phaseAtFrame(frameIndex: Int): AttackPhase =
    when {
      frameIndex < startupFrames -> AttackPhase.STARTUP
      frameIndex < startupFrames + activeFrames -> AttackPhase.ACTIVE
      else -> AttackPhase.RECOVERY
    }
}

data class AttackInstance(
  val attackId: Int,
  val definition: AttackDefinition,
  val attackerId: String,
  val startFacingRight: Boolean,
  val hitTargetsCount: MutableMap<String, Int> = HashMap(),
  val destroyedObstacleIds: MutableSet<String> = HashSet(),
  var prevWeaponBaseX: Float = 0f,
  var prevWeaponBaseY: Float = 0f,
  var prevWeaponTipX: Float = 0f,
  var prevWeaponTipY: Float = 0f,
  var hasPrevSample: Boolean = false,
  var frameElapsed: Int = 0,
  var elapsedSeconds: Float = 0f,
)

data class EnemyAttackDefinition(
  val id: String,
  val windupSeconds: Float,
  val activeSeconds: Float,
  val recoverySeconds: Float,
  val damage: Float,
  val impulse: Float,
  val verticalImpulse: Float,
  val poiseDamage: Float,
  val hitboxRadius: Float,
  val reach: Float,
  val isHeavy: Boolean = false,
  val breaksGuard: Boolean = false,
  val lungeSpeed: Float = 2.8f,
)

object AttackRegistry {

  private fun scaledFrames(base: Int, speedMult: Float, minFrames: Int = 2): Int =
    (base / speedMult).roundToInt().coerceAtLeast(minFrames)

  fun forPlayer(state: PlayerState, weapon: WeaponType): AttackDefinition {
    val spd = weapon.speedMultiplier
    val dmgMult = weapon.damageMultiplier
    return when (state) {
      PlayerState.ATTACK_1 ->
        AttackDefinition(
          id = "player_${weapon.name}_atk1",
          state = state,
          weaponType = weapon,
          startupFrames = scaledFrames(4, spd, minFrames = 2),
          activeFrames = scaledFrames(6, spd, minFrames = 4),
          recoveryFrames = scaledFrames(6, spd, minFrames = 4),
          staminaCost = weapon.staminaCost * 0.65f,
          baseDamage = 12f * dmgMult,
          impulseMagnitude = if (weapon == WeaponType.COMBAT_SWORD) 320f else 240f,
          verticalImpulse = 40f,
          poiseDamage = if (weapon == WeaponType.COMBAT_SWORD) 24f else 16f,
          staggerDuration = 0.30f,
          hitboxRadius = if (weapon == WeaponType.UNARMED) 0.34f else 0.38f,
          reachOffset = if (weapon == WeaponType.UNARMED) 0.18f else 0.10f,
          anchorKind = if (weapon == WeaponType.UNARMED) HitboxAnchorKind.FIST_RIGHT else HitboxAnchorKind.WEAPON_BLADE,
          isHeavy = false,
          breaksGuard = false,
          hitStopTier = HitStopTier.LIGHT,
          lungeSpeed = 3.1f,
        )

      PlayerState.ATTACK_2 ->
        AttackDefinition(
          id = "player_${weapon.name}_atk2",
          state = state,
          weaponType = weapon,
          startupFrames = scaledFrames(4, spd, minFrames = 2),
          activeFrames = scaledFrames(6, spd, minFrames = 4),
          recoveryFrames = scaledFrames(7, spd, minFrames = 4),
          staminaCost = weapon.staminaCost * 0.72f,
          baseDamage = 15f * dmgMult,
          impulseMagnitude = 300f,
          verticalImpulse = 60f,
          poiseDamage = if (weapon == WeaponType.LONG_STAFF) 28f else 22f,
          staggerDuration = 0.34f,
          hitboxRadius = if (weapon == WeaponType.UNARMED) 0.36f else 0.42f,
          reachOffset = 0.16f,
          anchorKind = if (weapon == WeaponType.UNARMED) HitboxAnchorKind.FIST_LEFT else HitboxAnchorKind.WEAPON_BLADE,
          isHeavy = false,
          breaksGuard = false,
          hitStopTier = HitStopTier.LIGHT,
          lungeSpeed = 3.5f,
        )

      PlayerState.ATTACK_3 ->
        AttackDefinition(
          id = "player_${weapon.name}_atk3",
          state = state,
          weaponType = weapon,
          startupFrames = scaledFrames(6, spd, minFrames = 3),
          activeFrames = scaledFrames(8, spd, minFrames = 5),
          recoveryFrames = scaledFrames(9, spd, minFrames = 5),
          staminaCost = weapon.staminaCost * 0.90f,
          baseDamage = 21f * dmgMult,
          impulseMagnitude = 460f,
          verticalImpulse = 130f,
          poiseDamage = 40f * (if (weapon == WeaponType.COMBAT_SWORD) 1.25f else 1f),
          staggerDuration = 0.48f,
          hitboxRadius = 0.46f,
          reachOffset = 0.22f,
          anchorKind = if (weapon == WeaponType.UNARMED) HitboxAnchorKind.FOOT_RIGHT else HitboxAnchorKind.WEAPON_BLADE,
          isHeavy = true,
          breaksGuard = weapon == WeaponType.COMBAT_SWORD || weapon == WeaponType.ENERGY_WEAPON,
          causesKnockdown = false,
          hitStopTier = HitStopTier.HEAVY,
          lungeSpeed = 4.0f,
        )

      PlayerState.HEAVY_ATTACK ->
        AttackDefinition(
          id = "player_${weapon.name}_heavy",
          state = state,
          weaponType = weapon,
          startupFrames = scaledFrames(8, spd, minFrames = 4),
          activeFrames = scaledFrames(8, spd, minFrames = 5),
          recoveryFrames = scaledFrames(11, spd, minFrames = 6),
          staminaCost = 18f,
          baseDamage = 26f * dmgMult,
          impulseMagnitude = 590f,
          verticalImpulse = 190f,
          poiseDamage = 62f,
          staggerDuration = 0.56f,
          hitboxRadius = 0.50f,
          reachOffset = 0.28f,
          anchorKind = if (weapon == WeaponType.UNARMED) HitboxAnchorKind.FOOT_RIGHT else HitboxAnchorKind.WEAPON_BLADE,
          isHeavy = true,
          breaksGuard = true,
          causesKnockdown = true,
          hitStopTier = HitStopTier.CRITICAL,
          lungeSpeed = 4.6f,
          canCancelAfterActive = false,
        )

      PlayerState.AIR_KICK ->
        AttackDefinition(
          id = "player_${weapon.name}_air_kick",
          state = state,
          weaponType = weapon,
          startupFrames = 3,
          activeFrames = 10,
          recoveryFrames = 7,
          staminaCost = 10f,
          baseDamage = 16f * dmgMult,
          impulseMagnitude = 380f,
          verticalImpulse = 110f,
          poiseDamage = 28f,
          staggerDuration = 0.38f,
          hitboxRadius = 0.44f,
          reachOffset = 0.20f,
          anchorKind = HitboxAnchorKind.FOOT_RIGHT,
          isHeavy = false,
          breaksGuard = false,
          hitStopTier = HitStopTier.HEAVY,
          lungeSpeed = 8.2f,
          canCancelAfterActive = false,
        )

      PlayerState.SLIDE_ATTACK ->
        AttackDefinition(
          id = "player_${weapon.name}_slide_atk",
          state = state,
          weaponType = weapon,
          startupFrames = 3,
          activeFrames = 10,
          recoveryFrames = 7,
          staminaCost = 7f,
          baseDamage = 18f * dmgMult,
          impulseMagnitude = 480f,
          verticalImpulse = 175f,
          poiseDamage = 44f,
          staggerDuration = 0.45f,
          hitboxRadius = 0.46f,
          reachOffset = 0.24f,
          anchorKind = HitboxAnchorKind.FOOT_LEFT,
          isHeavy = true,
          breaksGuard = true,
          causesKnockdown = true,
          hitStopTier = HitStopTier.HEAVY,
          lungeSpeed = 10.2f,
          canCancelAfterActive = false,
        )

      else ->
        AttackDefinition(
          id = "player_fallback",
          state = state,
          weaponType = weapon,
          startupFrames = 4,
          activeFrames = 6,
          recoveryFrames = 6,
          staminaCost = 7f,
          baseDamage = 12f * dmgMult,
          impulseMagnitude = 240f,
          verticalImpulse = 40f,
          poiseDamage = 16f,
          staggerDuration = 0.30f,
          hitboxRadius = 0.35f,
          reachOffset = 0.15f,
          anchorKind = HitboxAnchorKind.FIST_RIGHT,
        )
    }
  }

  fun forEnemy(type: EnemyType, isHeavy: Boolean = false, bossPhase: Int = 1): EnemyAttackDefinition {
    return when (type) {
      EnemyType.FAST_ATTACKER ->
        EnemyAttackDefinition(
          id = "enemy_fast",
          windupSeconds = 0.28f,
          activeSeconds = 0.14f,
          recoverySeconds = 0.28f,
          damage = type.attackDamage,
          impulse = 220f,
          verticalImpulse = 60f,
          poiseDamage = 14f,
          hitboxRadius = 0.34f,
          reach = type.attackRange,
          lungeSpeed = 4.6f,
        )

      EnemyType.DEFENSIVE_FIGHTER ->
        EnemyAttackDefinition(
          id = "enemy_warden",
          windupSeconds = if (isHeavy) 0.48f else 0.38f,
          activeSeconds = 0.16f,
          recoverySeconds = 0.38f,
          damage = type.attackDamage * (if (isHeavy) 1.2f else 1f),
          impulse = if (isHeavy) 420f else 280f,
          verticalImpulse = 100f,
          poiseDamage = if (isHeavy) 32f else 20f,
          hitboxRadius = 0.38f,
          reach = type.attackRange,
          isHeavy = isHeavy,
          breaksGuard = isHeavy,
          lungeSpeed = 2.6f,
        )

      EnemyType.HEAVY_BRUISER ->
        EnemyAttackDefinition(
          id = "enemy_bruiser",
          windupSeconds = 0.56f,
          activeSeconds = 0.20f,
          recoverySeconds = 0.52f,
          damage = type.attackDamage,
          impulse = 560f,
          verticalImpulse = 190f,
          poiseDamage = 48f,
          hitboxRadius = 0.48f,
          reach = type.attackRange,
          isHeavy = true,
          breaksGuard = true,
          lungeSpeed = 2.4f,
        )

      EnemyType.ELITE_OPERATIVE ->
        EnemyAttackDefinition(
          id = "enemy_hunter",
          windupSeconds = if (isHeavy) 0.38f else 0.26f,
          activeSeconds = 0.16f,
          recoverySeconds = 0.26f,
          damage = type.attackDamage,
          impulse = 320f,
          verticalImpulse = 95f,
          poiseDamage = 24f,
          hitboxRadius = 0.38f,
          reach = type.attackRange,
          isHeavy = isHeavy,
          breaksGuard = isHeavy,
          lungeSpeed = 4.9f,
        )

      EnemyType.BOSS_ENFORCER -> {
        val spd = if (bossPhase == 2) 1.18f else 1f
        EnemyAttackDefinition(
          id = if (isHeavy) "boss_heavy" else "boss_slash",
          windupSeconds = (if (isHeavy) 0.52f else 0.38f) / spd,
          activeSeconds = 0.18f,
          recoverySeconds = (if (isHeavy) 0.46f else 0.30f) / spd,
          damage = type.attackDamage * (if (isHeavy) 1.25f else 1f),
          impulse = if (isHeavy) 620f else 390f,
          verticalImpulse = if (isHeavy) 210f else 110f,
          poiseDamage = if (isHeavy) 55f else 28f,
          hitboxRadius = 0.52f,
          reach = type.attackRange,
          isHeavy = isHeavy,
          breaksGuard = isHeavy,
          lungeSpeed = 5.6f,
        )
      }

      else ->
        EnemyAttackDefinition(
          id = "enemy_basic",
          windupSeconds = 0.36f,
          activeSeconds = 0.16f,
          recoverySeconds = 0.34f,
          damage = type.attackDamage,
          impulse = 260f,
          verticalImpulse = 85f,
          poiseDamage = 18f,
          hitboxRadius = 0.35f,
          reach = type.attackRange,
          lungeSpeed = 3.0f,
        )
    }
  }
}
