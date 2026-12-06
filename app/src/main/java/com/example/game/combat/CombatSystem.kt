package com.example.game.combat

import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlayerState
import com.example.game.model.WeaponType
import com.example.game.physics.CollisionSystem
import com.example.game.physics.PhysicsConfig
import com.example.game.renderer.StickPose
import com.example.game.renderer.StickmanRig
import com.example.game.renderer.WorldRectBox
import com.example.game.renderer.WorldSkeletonAnchors
import kotlin.math.abs

enum class BufferedAction {
  LIGHT_ATTACK,
  HEAVY_ATTACK,
  DODGE,
  BLOCK_PARRY,
  PARKOUR,
  WEAPON_ACTION,
  THROW,
}

data class BufferedCommand(
  val action: BufferedAction,
  var ttlSeconds: Float,
)

class CombatInputBuffer(private val defaultWindowSeconds: Float = 0.17f) {
  private val queue = ArrayList<BufferedCommand>(6)

  fun push(action: BufferedAction, windowSeconds: Float = defaultWindowSeconds) {
    // Replace existing entry of same action so queue never duplicates
    queue.removeAll { it.action == action }
    queue.add(BufferedCommand(action, windowSeconds))
  }

  fun tick(dt: Float) {
    if (dt <= 0f || queue.isEmpty()) return
    val it = queue.iterator()
    while (it.hasNext()) {
      val cmd = it.next()
      cmd.ttlSeconds -= dt
      if (cmd.ttlSeconds <= 0f) it.remove()
    }
  }

  fun consume(action: BufferedAction): Boolean {
    val idx = queue.indexOfFirst { it.action == action }
    if (idx >= 0) {
      queue.removeAt(idx)
      return true
    }
    return false
  }

  fun hasPending(action: BufferedAction): Boolean = queue.any { it.action == action }

  fun clear() {
    queue.clear()
  }
}

data class StrikeSegment(
  val x1: Float,
  val y1: Float,
  val x2: Float,
  val y2: Float,
  val radius: Float,
)

object CombatSystem {
  const val PARRY_ACTIVE_FRAMES: Int = 9 // ~150 ms at 60Hz
  const val DODGE_IFRAME_START: Float = 0.0f // responsive immediate I-frames from frame 1 for 8 frames
  const val DODGE_IFRAME_DURATION: Float = 8 * PhysicsConfig.FIXED_DT // ~133 ms (8 frames at 60Hz)
  const val GUARD_ARC_TOLERANCE: Float = 0.14f // frontal ~120+ deg coverage tolerance

  private var nextAttackId = 1

  fun allocateAttackId(): Int = nextAttackId++

  /**
   * Checks whether an incoming attack from [attackerX] falls within the defender's frontal guard arc (~120 deg).
   * Attacks originating cleanly behind the defender's facing direction bypass block/parry.
   */
  fun isWithinFrontalGuardArc(
    defenderX: Float,
    defenderFacingRight: Boolean,
    attackerX: Float,
  ): Boolean {
    val dx = attackerX - defenderX
    return if (defenderFacingRight) {
      dx >= -GUARD_ARC_TOLERANCE
    } else {
      dx <= GUARD_ARC_TOLERANCE
    }
  }

  fun isDodgeIFrameActive(state: PlayerState, stateElapsed: Float): Boolean {
    if (state != PlayerState.DODGE && state != PlayerState.DIVE_ROLL) return false
    return stateElapsed >= DODGE_IFRAME_START && stateElapsed <= (DODGE_IFRAME_START + DODGE_IFRAME_DURATION)
  }

  fun computePlayerStrikeSegment(
    px: Float,
    py: Float,
    facingRight: Boolean,
    pose: StickPose,
    weapon: WeaponType,
    def: AttackDefinition,
  ): Pair<WorldSkeletonAnchors, StrikeSegment> {
    val anchors = StickmanRig.computeWorldSkeletonAnchors(px, py, facingRight, pose, 1f, weapon)
    val dir = if (facingRight) 1f else -1f
    val seg =
      when (def.anchorKind) {
        HitboxAnchorKind.FIST_RIGHT ->
          StrikeSegment(
            anchors.elbowRX,
            anchors.elbowRY,
            anchors.handRX + dir * def.reachOffset,
            anchors.handRY,
            def.hitboxRadius,
          )
        HitboxAnchorKind.FIST_LEFT ->
          StrikeSegment(
            anchors.elbowLX,
            anchors.elbowLY,
            anchors.handLX + dir * def.reachOffset,
            anchors.handLY,
            def.hitboxRadius,
          )
        HitboxAnchorKind.FOOT_RIGHT ->
          StrikeSegment(
            anchors.hipX,
            anchors.hipY,
            anchors.footRX + dir * def.reachOffset,
            anchors.footRY,
            def.hitboxRadius,
          )
        HitboxAnchorKind.FOOT_LEFT ->
          StrikeSegment(
            anchors.hipX,
            anchors.hipY,
            anchors.footLX + dir * def.reachOffset,
            anchors.footLY,
            def.hitboxRadius,
          )
        HitboxAnchorKind.WEAPON_BLADE ->
          StrikeSegment(
            anchors.weaponBaseX,
            anchors.weaponBaseY,
            anchors.weaponTipX + dir * def.reachOffset,
            anchors.weaponTipY,
            def.hitboxRadius,
          )
        HitboxAnchorKind.BODY_SWEEP ->
          StrikeSegment(
            anchors.hipX,
            anchors.hipY,
            anchors.handRX + dir * def.reachOffset,
            anchors.chestY,
            def.hitboxRadius,
          )
      }
    return anchors to seg
  }

  fun computeEnemyStrikeSegment(
    e: Enemy,
    pose: StickPose,
    def: EnemyAttackDefinition,
  ): StrikeSegment {
    val enemyWeapon = if (e.type.isBoss) WeaponType.COMBAT_SWORD else WeaponType.UNARMED
    val anchors = StickmanRig.computeWorldSkeletonAnchors(e.x, e.y, e.facingRight, pose, e.type.scale, enemyWeapon)
    val dir = if (e.facingRight) 1f else -1f
    return if (e.type.isBoss) {
      StrikeSegment(
        anchors.weaponBaseX,
        anchors.weaponBaseY,
        anchors.weaponTipX + dir * 0.25f,
        anchors.weaponTipY,
        def.hitboxRadius,
      )
    } else {
      val reachTipX = anchors.handRX + dir * maxOf(0.18f, def.reach * 0.35f)
      StrikeSegment(
        anchors.chestX,
        anchors.chestY - 0.1f,
        reachTipX,
        anchors.handRY,
        def.hitboxRadius,
      )
    }
  }

  fun enemyHurtboxes(e: Enemy, pose: StickPose): List<WorldRectBox> {
    val enemyWeapon = if (e.type.isBoss) WeaponType.COMBAT_SWORD else WeaponType.UNARMED
    return StickmanRig.computeWorldSkeletonAnchors(e.x, e.y, e.facingRight, pose, e.type.scale, enemyWeapon).hurtboxes
  }

  fun playerHurtboxes(px: Float, py: Float, facingRight: Boolean, pose: StickPose, weapon: WeaponType): List<WorldRectBox> {
    return StickmanRig.computeWorldSkeletonAnchors(px, py, facingRight, pose, 1f, weapon).hurtboxes
  }

  fun doesSweptStrikeHitHurtboxes(
    seg: StrikeSegment,
    instance: AttackInstance?,
    hurtboxes: List<WorldRectBox>,
  ): Boolean {
    return if (instance != null && instance.hasPrevSample) {
      doesSweptStrikeHitHurtboxes(
        seg = seg,
        hurtboxes = hurtboxes,
        prevX1 = instance.prevWeaponBaseX,
        prevY1 = instance.prevWeaponBaseY,
        prevX2 = instance.prevWeaponTipX,
        prevY2 = instance.prevWeaponTipY,
        hasPrevSample = true,
      )
    } else {
      doesSweptStrikeHitHurtboxes(
        seg = seg,
        hurtboxes = hurtboxes,
        prevX1 = seg.x1,
        prevY1 = seg.y1,
        prevX2 = seg.x2,
        prevY2 = seg.y2,
        hasPrevSample = false,
      )
    }
  }

  fun doesSweptStrikeHitHurtboxes(
    seg: StrikeSegment,
    hurtboxes: List<WorldRectBox>,
    prevX1: Float,
    prevY1: Float,
    prevX2: Float,
    prevY2: Float,
    hasPrevSample: Boolean,
  ): Boolean {
    val r = seg.radius
    val curMidX = (seg.x1 + seg.x2) * 0.5f
    val curMidY = (seg.y1 + seg.y2) * 0.5f
    val prevMidX = (prevX1 + prevX2) * 0.5f
    val prevMidY = (prevY1 + prevY2) * 0.5f

    for (hb in hurtboxes) {
      val minX = hb.minX - r
      val minY = hb.minY - r
      val maxX = hb.maxX + r
      val maxY = hb.maxY + r
      if (CollisionSystem.segmentDistanceToAabb(seg.x1, seg.y1, seg.x2, seg.y2, minX, minY, maxX, maxY) <= 0.02f) {
        return true
      }
      if (hasPrevSample) {
        if (CollisionSystem.segmentDistanceToAabb(prevX2, prevY2, seg.x2, seg.y2, minX, minY, maxX, maxY) <= 0.02f) {
          return true
        }
        if (CollisionSystem.segmentDistanceToAabb(prevMidX, prevMidY, curMidX, curMidY, minX, minY, maxX, maxY) <= 0.02f) {
          return true
        }
        if (CollisionSystem.segmentDistanceToAabb(prevX1, prevY1, seg.x1, seg.y1, minX, minY, maxX, maxY) <= 0.02f) {
          return true
        }
      }
    }
    return false
  }

  fun doesSegmentHitBox(
    seg: StrikeSegment,
    minX: Float,
    minY: Float,
    maxX: Float,
    maxY: Float,
  ): Boolean {
    val r = seg.radius
    return CollisionSystem.segmentDistanceToAabb(seg.x1, seg.y1, seg.x2, seg.y2, minX - r, minY - r, maxX + r, maxY + r) <= 0.02f
  }

  fun isTargetInFront(
    attackerX: Float,
    facingRight: Boolean,
    targetX: Float,
    backAllowance: Float = 0.22f,
  ): Boolean {
    val signedDx = if (facingRight) (targetX - attackerX) else (attackerX - targetX)
    return signedDx >= -backAllowance
  }

  fun isTargetInMeleeRange(
    attackerX: Float,
    facingRight: Boolean,
    targetX: Float,
    maxReach: Float,
  ): Boolean {
    val signedDx = if (facingRight) (targetX - attackerX) else (attackerX - targetX)
    return signedDx in -0.22f..maxReach
  }

  fun isBlockedBySolidGeometry(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    platforms: List<Platform>,
  ): Boolean = CollisionSystem.isSegmentOccludedByWorld(x1, y1, x2, y2, platforms)

  fun findHittableObstacles(
    px: Float,
    facingRight: Boolean,
    seg: StrikeSegment,
    obstacles: List<Obstacle>,
    alreadyDestroyed: MutableSet<String>,
    platforms: List<Platform> = emptyList(),
  ): List<Obstacle> {
    val out = ArrayList<Obstacle>(2)
    for (obs in obstacles) {
      if (obs.destroyed || obs.id in alreadyDestroyed) continue
      if (obs.kind != ObstacleKind.BREAKABLE_CRATE && obs.kind != ObstacleKind.EXPLOSIVE_CANISTER) continue
      val center = obs.x + obs.width * 0.5f
      if (!isTargetInFront(px, facingRight, center, backAllowance = 0.35f)) continue
      if (platforms.isNotEmpty() && isBlockedBySolidGeometry(px, seg.y1, center, obs.y + obs.height * 0.5f, platforms)) continue
      if (doesSegmentHitBox(seg, obs.x, obs.y, obs.x + obs.width, obs.y + obs.height)) {
        out.add(obs)
      }
    }
    return out
  }
}
