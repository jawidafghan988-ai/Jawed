package com.example.game.renderer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.PlayerState
import com.example.game.model.WeaponType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

data class StickPose(
  val hipX: Float = 0f,
  val hipY: Float = 0.88f,
  val torsoLean: Float = 0.08f,
  val upperSpineBend: Float = 0f,
  val headTilt: Float = 0f,
  val twistYaw: Float = 0f,
  val bodyRot: Float = 0f,
  val shoulderL: Float = 0.35f,
  val elbowL: Float = 0.65f,
  val shoulderR: Float = -0.35f,
  val elbowR: Float = 0.55f,
  val hipL: Float = 0.25f,
  val kneeL: Float = -0.25f,
  val hipR: Float = -0.25f,
  val kneeR: Float = -0.25f,
  val clampFeetToGround: Boolean = false,
) {
  companion object {
    private fun wrapAngle(a: Float): Float {
      val twoPi = (2.0 * PI).toFloat()
      var r = a % twoPi
      if (r > PI.toFloat()) r -= twoPi
      if (r < -PI.toFloat()) r += twoPi
      return r
    }

    fun lerp(a: StickPose, b: StickPose, t: Float, preserveContinuousRot: Boolean = false): StickPose {
      val k = t.coerceIn(0f, 1f)
      val rot =
        if (preserveContinuousRot) {
          b.bodyRot
        } else {
          val cur = wrapAngle(a.bodyRot)
          val tgt = wrapAngle(b.bodyRot)
          val diff = wrapAngle(tgt - cur)
          cur + diff * k
        }
      return StickPose(
        hipX = a.hipX + (b.hipX - a.hipX) * k,
        hipY = a.hipY + (b.hipY - a.hipY) * k,
        torsoLean = a.torsoLean + (b.torsoLean - a.torsoLean) * k,
        upperSpineBend = a.upperSpineBend + (b.upperSpineBend - a.upperSpineBend) * k,
        headTilt = a.headTilt + (b.headTilt - a.headTilt) * k,
        twistYaw = a.twistYaw + (b.twistYaw - a.twistYaw) * k,
        bodyRot = rot,
        shoulderL = a.shoulderL + (b.shoulderL - a.shoulderL) * k,
        elbowL = a.elbowL + (b.elbowL - a.elbowL) * k,
        shoulderR = a.shoulderR + (b.shoulderR - a.shoulderR) * k,
        elbowR = a.elbowR + (b.elbowR - a.elbowR) * k,
        hipL = a.hipL + (b.hipL - a.hipL) * k,
        kneeL = a.kneeL + (b.kneeL - a.kneeL) * k,
        hipR = a.hipR + (b.hipR - a.hipR) * k,
        kneeR = a.kneeR + (b.kneeR - a.kneeR) * k,
        clampFeetToGround = b.clampFeetToGround,
      )
    }
  }
}

object StickmanRig {

  private val poseCache = HashMap<String, StickPose>()
  private val reusableScarfPath = Path()

  private val flipStates =
    setOf(
      PlayerState.FRONT_FLIP,
      PlayerState.BACK_FLIP,
      PlayerState.SIDE_FLIP,
      PlayerState.LANDING_ROLL,
      PlayerState.DIVE_ROLL,
    )

  fun clearPoseCache() {
    poseCache.clear()
  }

  fun blendedPoseForPlayer(
    state: PlayerState,
    t: Float,
    vx: Float,
    vy: Float,
    dt: Float = 1f / 60f,
    weapon: WeaponType = WeaponType.UNARMED,
  ): StickPose {
    val target = poseForPlayer(state, t, vx, vy, weapon)
    val prev = poseCache["player"] ?: target
    val blendSpeed =
      when (state) {
        PlayerState.ATTACK_1,
        PlayerState.ATTACK_2,
        PlayerState.ATTACK_3,
        PlayerState.HEAVY_ATTACK,
        PlayerState.SLIDE_ATTACK,
        PlayerState.ENERGY_SHOT,
        PlayerState.THROW_GRENADE -> 28f
        PlayerState.FRONT_FLIP,
        PlayerState.BACK_FLIP,
        PlayerState.SIDE_FLIP,
        PlayerState.LANDING_ROLL,
        PlayerState.DIVE_ROLL -> 34f
        PlayerState.VAULT,
        PlayerState.VAULT_TWO_HAND,
        PlayerState.PRECISION_LAND,
        PlayerState.DECEL_STOP,
        PlayerState.PIVOT_TURN -> 24f
        else -> 18f
      }
    val alpha = (1f - exp(-blendSpeed * dt.coerceIn(0.001f, 0.05f))).coerceIn(0.08f, 1f)
    val blended = StickPose.lerp(prev, target, alpha, preserveContinuousRot = state in flipStates)
    poseCache["player"] = blended
    return blended
  }

  fun blendedPoseForEnemy(e: Enemy, dt: Float = 1f / 60f): StickPose {
    val target = poseForEnemy(e)
    val prev = poseCache[e.id] ?: target
    val alpha = (1f - exp(-16f * dt.coerceIn(0.001f, 0.05f))).coerceIn(0.08f, 1f)
    val blended = StickPose.lerp(prev, target, alpha)
    poseCache[e.id] = blended
    return blended
  }

  fun poseForPlayer(
    state: PlayerState,
    t: Float,
    vx: Float,
    vy: Float,
    weapon: WeaponType = WeaponType.UNARMED,
  ): StickPose {
    return when (state) {
      PlayerState.IDLE -> {
        val breathe = sin(t * 2.4f)
        val sway = sin(t * 1.2f) * 0.015f
        val (sL, eL, sR, eR) =
          when (weapon) {
            WeaponType.COMBAT_SWORD -> listOf(0.42f, 0.90f, 0.34f, 0.92f)
            WeaponType.LONG_STAFF -> listOf(0.85f, 0.75f, -0.15f, 0.95f)
            WeaponType.ENERGY_WEAPON -> listOf(0.55f, 1.05f, 0.25f, 0.65f)
            WeaponType.SHORT_BLADE -> listOf(0.38f, 1.05f, -0.32f, 0.95f)
            WeaponType.UNARMED -> listOf(0.28f, 0.92f, -0.24f, 0.96f)
          }
        StickPose(
          hipX = sway,
          hipY = 0.87f + breathe * 0.014f,
          torsoLean = 0.06f,
          upperSpineBend = 0.04f + breathe * 0.025f,
          headTilt = -0.04f,
          shoulderL = sL + breathe * 0.03f,
          elbowL = eL,
          shoulderR = sR - breathe * 0.03f,
          elbowR = eR,
          hipL = 0.20f,
          kneeL = -0.22f,
          hipR = -0.20f,
          kneeR = -0.22f,
          clampFeetToGround = true,
        )
      }
      PlayerState.WALK, PlayerState.RUN, PlayerState.SPRINT -> {
        val freq =
          when (state) {
            PlayerState.SPRINT -> 14.8f
            PlayerState.RUN -> 11.0f
            else -> 7.2f
          }
        val amp =
          when (state) {
            PlayerState.SPRINT -> 1.02f
            PlayerState.RUN -> 0.82f
            else -> 0.48f
          }
        val lean =
          when (state) {
            PlayerState.SPRINT -> 0.46f
            PlayerState.RUN -> 0.27f
            else -> 0.12f
          }
        val spine =
          when (state) {
            PlayerState.SPRINT -> 0.18f
            PlayerState.RUN -> 0.09f
            else -> 0.04f
          }
        val s = sin(t * freq)
        val c = cos(t * freq)
        val weapOffsetR = if (weapon == WeaponType.COMBAT_SWORD || weapon == WeaponType.LONG_STAFF) -0.22f else 0f
        StickPose(
          hipX = if (state == PlayerState.SPRINT) 0.07f else 0.02f,
          hipY = 0.84f + absSin(t * freq) * (if (state == PlayerState.SPRINT) 0.08f else 0.045f),
          torsoLean = lean,
          upperSpineBend = spine,
          headTilt = -lean * 0.45f,
          shoulderL = -s * amp * 0.85f,
          elbowL = 1.08f + c * 0.24f,
          shoulderR = s * amp * 0.82f + weapOffsetR,
          elbowR = 1.02f - c * 0.22f,
          hipL = s * amp + 0.08f,
          kneeL = -0.28f - maxOf(0f, -c) * (if (state == PlayerState.SPRINT) 1.15f else 0.85f),
          hipR = -s * amp + 0.08f,
          kneeR = -0.28f - maxOf(0f, c) * (if (state == PlayerState.SPRINT) 1.15f else 0.85f),
          clampFeetToGround = state == PlayerState.WALK,
        )
      }
      PlayerState.DECEL_STOP -> {
        val p = (t / 0.16f).coerceIn(0f, 1f)
        StickPose(
          hipX = -0.06f * (1f - p),
          hipY = 0.78f,
          torsoLean = -0.20f * (1f - p * 0.6f),
          upperSpineBend = 0.10f,
          headTilt = 0.12f,
          shoulderL = -0.45f,
          elbowL = 0.85f,
          shoulderR = 0.55f,
          elbowR = 0.65f,
          hipL = 0.52f,
          kneeL = -0.45f,
          hipR = -0.38f,
          kneeR = -0.55f,
          clampFeetToGround = true,
        )
      }
      PlayerState.PIVOT_TURN -> {
        val p = (t / 0.18f).coerceIn(0f, 1f)
        StickPose(
          hipX = -0.04f,
          hipY = 0.72f,
          torsoLean = 0.22f,
          upperSpineBend = 0.15f,
          twistYaw = sin(p * PI.toFloat()) * 0.85f,
          shoulderL = 0.95f,
          elbowL = 0.9f,
          shoulderR = -0.75f,
          elbowR = 0.75f,
          hipL = 0.62f,
          kneeL = -0.85f,
          hipR = -0.42f,
          kneeR = -0.75f,
          clampFeetToGround = true,
        )
      }
      PlayerState.JUMP, PlayerState.RISING -> {
        val lift = (vy / 12f).coerceIn(0f, 1f)
        StickPose(
          hipY = 0.90f,
          torsoLean = 0.16f,
          upperSpineBend = -0.06f,
          headTilt = -0.10f,
          shoulderL = 1.25f + lift * 0.35f,
          elbowL = 0.48f,
          shoulderR = -0.55f + lift * 0.2f,
          elbowR = 0.75f,
          hipL = 0.78f,
          kneeL = -1.12f,
          hipR = -0.35f,
          kneeR = -0.42f,
        )
      }
      PlayerState.LONG_JUMP -> StickPose(
        hipX = 0.08f,
        hipY = 0.90f,
        torsoLean = 0.44f,
        upperSpineBend = 0.12f,
        headTilt = -0.22f,
        shoulderL = 1.65f,
        elbowL = 0.25f,
        shoulderR = 1.35f,
        elbowR = 0.35f,
        hipL = 0.98f,
        kneeL = -0.52f,
        hipR = -0.88f,
        kneeR = -0.48f,
      )
      PlayerState.HIGH_JUMP -> StickPose(
        hipY = 0.93f,
        torsoLean = 0.04f,
        upperSpineBend = -0.10f,
        headTilt = -0.16f,
        shoulderL = 2.45f,
        elbowL = 0.25f,
        shoulderR = 2.35f,
        elbowR = 0.28f,
        hipL = 1.05f,
        kneeL = -1.45f,
        hipR = 0.88f,
        kneeR = -1.35f,
      )
      PlayerState.FALLING, PlayerState.DROP_DOWN -> {
        val fallStretch = ((-vy) / 16f).coerceIn(0f, 1f)
        StickPose(
          hipY = 0.90f,
          torsoLean = -0.06f,
          upperSpineBend = 0.06f,
          headTilt = 0.18f,
          shoulderL = 1.55f + sin(t * 8f) * 0.14f + fallStretch * 0.3f,
          elbowL = 0.42f,
          shoulderR = 1.25f - sin(t * 8f) * 0.14f + fallStretch * 0.25f,
          elbowR = 0.42f,
          hipL = 0.36f,
          kneeL = -0.58f,
          hipR = -0.24f,
          kneeR = -0.42f,
        )
      }
      PlayerState.PRECISION_LAND -> {
        val p = (t / 0.18f).coerceIn(0f, 1f)
        val dip = sin(p * PI.toFloat())
        StickPose(
          hipY = 0.62f - dip * 0.08f,
          torsoLean = 0.34f,
          upperSpineBend = 0.16f,
          headTilt = -0.15f,
          shoulderL = -0.55f,
          elbowL = 0.45f,
          shoulderR = -0.42f,
          elbowR = 0.55f,
          hipL = 0.92f,
          kneeL = -1.55f,
          hipR = 0.55f,
          kneeR = -1.28f,
          clampFeetToGround = true,
        )
      }
      PlayerState.HARD_RECOVERY -> {
        val p = (t / 0.42f).coerceIn(0f, 1f)
        StickPose(
          hipY = 0.42f + p * 0.34f,
          torsoLean = 0.72f * (1f - p * 0.5f),
          upperSpineBend = 0.32f * (1f - p * 0.6f),
          headTilt = 0.1f,
          shoulderL = 1.15f * (1f - p * 0.4f),
          elbowL = 0.35f,
          shoulderR = 0.95f * (1f - p * 0.4f),
          elbowR = 0.45f,
          hipL = 1.18f,
          kneeL = -1.85f,
          hipR = 0.48f,
          kneeR = -1.45f,
          clampFeetToGround = true,
        )
      }
      PlayerState.FRONT_FLIP -> StickPose(
        hipY = 0.86f,
        torsoLean = 0.42f,
        upperSpineBend = 0.38f,
        bodyRot = t * 12.56f,
        shoulderL = 0.95f,
        elbowL = 1.55f,
        shoulderR = 0.90f,
        elbowR = 1.55f,
        hipL = 1.38f,
        kneeL = -1.90f,
        hipR = 1.32f,
        kneeR = -1.85f,
      )
      PlayerState.BACK_FLIP -> StickPose(
        hipY = 0.88f,
        torsoLean = -0.35f,
        upperSpineBend = -0.38f,
        headTilt = -0.25f,
        bodyRot = -t * 12.56f,
        shoulderL = -0.95f,
        elbowL = 0.75f,
        shoulderR = -1.05f,
        elbowR = 0.75f,
        hipL = 0.75f,
        kneeL = -1.15f,
        hipR = 0.55f,
        kneeR = -1.05f,
      )
      PlayerState.SIDE_FLIP -> StickPose(
        hipY = 0.86f,
        torsoLean = 0.18f,
        upperSpineBend = 0.25f,
        twistYaw = cos(t * 10f) * 0.92f,
        bodyRot = t * 12.56f,
        shoulderL = 1.45f,
        elbowL = 1.1f,
        shoulderR = -0.65f,
        elbowR = 1.1f,
        hipL = 1.25f,
        kneeL = -1.65f,
        hipR = 0.85f,
        kneeR = -1.45f,
      )
      PlayerState.AERIAL_TWIST -> StickPose(
        hipY = 0.90f,
        torsoLean = 0.14f,
        upperSpineBend = -0.08f,
        twistYaw = sin(t * 16f) * 0.95f,
        shoulderL = 1.65f,
        elbowL = 1.2f,
        shoulderR = 1.55f,
        elbowR = 1.25f,
        hipL = 0.95f,
        kneeL = -1.35f,
        hipR = -0.35f,
        kneeR = -0.65f,
      )
      PlayerState.LANDING_ROLL -> StickPose(
        hipY = 0.48f,
        torsoLean = 0.65f,
        upperSpineBend = 0.42f,
        bodyRot = (t / 0.34f).coerceIn(0f, 1f) * (2f * PI.toFloat()),
        shoulderL = 1.1f,
        elbowL = 1.55f,
        shoulderR = 1.0f,
        elbowR = 1.55f,
        hipL = 1.38f,
        kneeL = -1.90f,
        hipR = 1.32f,
        kneeR = -1.85f,
      )
      PlayerState.DIVE_ROLL -> {
        val p = (t / 0.38f).coerceIn(0f, 1f)
        if (p < 0.32f) {
          StickPose(
            hipX = 0.10f,
            hipY = 0.68f,
            torsoLean = 1.12f,
            upperSpineBend = 0.18f,
            headTilt = -0.25f,
            shoulderL = 1.85f,
            elbowL = 0.25f,
            shoulderR = 1.75f,
            elbowR = 0.25f,
            hipL = -0.55f,
            kneeL = -0.35f,
            hipR = -0.75f,
            kneeR = -0.45f,
          )
        } else {
          val rollU = (p - 0.32f) / 0.68f
          StickPose(
            hipY = 0.44f,
            torsoLean = 0.72f,
            upperSpineBend = 0.45f,
            bodyRot = rollU * (2f * PI.toFloat()),
            shoulderL = 1.1f,
            elbowL = 1.6f,
            shoulderR = 1.0f,
            elbowR = 1.6f,
            hipL = 1.42f,
            kneeL = -1.92f,
            hipR = 1.35f,
            kneeR = -1.88f,
          )
        }
      }
      PlayerState.LEDGE_GRAB -> StickPose(
        hipY = 0.84f,
        torsoLean = 0.04f,
        upperSpineBend = -0.06f,
        headTilt = -0.25f,
        shoulderL = 2.68f,
        elbowL = 0.35f,
        shoulderR = 2.58f,
        elbowR = 0.40f,
        hipL = 0.16f,
        kneeL = -0.48f,
        hipR = -0.14f,
        kneeR = -0.32f,
      )
      PlayerState.LEDGE_CLIMB -> {
        val p = (t / 0.26f).coerceIn(0f, 1f)
        StickPose(
          hipY = 0.74f + p * 0.14f,
          torsoLean = 0.56f - p * 0.32f,
          upperSpineBend = 0.22f,
          shoulderL = 1.25f - p * 0.6f,
          elbowL = 1.25f,
          shoulderR = 1.15f - p * 0.6f,
          elbowR = 1.25f,
          hipL = 1.22f,
          kneeL = -1.62f,
          hipR = 0.28f,
          kneeR = -0.85f,
        )
      }
      PlayerState.CLIMBING -> {
        val s = sin(t * 10f)
        StickPose(
          hipY = 0.88f,
          torsoLean = 0.10f,
          upperSpineBend = 0.05f,
          shoulderL = 2.25f + s * 0.48f,
          elbowL = 0.85f,
          shoulderR = 2.25f - s * 0.48f,
          elbowR = 0.85f,
          hipL = 0.58f - s * 0.48f,
          kneeL = -1.05f,
          hipR = 0.58f + s * 0.48f,
          kneeR = -1.05f,
        )
      }
      PlayerState.CROUCH -> StickPose(
        hipY = 0.55f,
        torsoLean = 0.38f,
        upperSpineBend = 0.22f,
        headTilt = -0.18f,
        shoulderL = 0.52f,
        elbowL = 1.12f,
        shoulderR = -0.18f,
        elbowR = 1.02f,
        hipL = 1.12f,
        kneeL = -1.72f,
        hipR = 0.56f,
        kneeR = -1.42f,
        clampFeetToGround = true,
      )
      PlayerState.CRAWL -> {
        val s = sin(t * 7.5f)
        StickPose(
          hipX = 0.04f,
          hipY = 0.36f,
          torsoLean = 1.18f,
          upperSpineBend = 0.16f,
          headTilt = -0.55f,
          shoulderL = 1.32f + s * 0.36f,
          elbowL = 0.62f,
          shoulderR = 1.32f - s * 0.36f,
          elbowR = 0.62f,
          hipL = 1.42f + s * 0.24f,
          kneeL = -1.35f,
          hipR = 1.42f - s * 0.24f,
          kneeR = -1.35f,
          clampFeetToGround = true,
        )
      }
      PlayerState.SLIDE -> StickPose(
        hipY = 0.25f,
        torsoLean = -1.02f,
        upperSpineBend = 0.24f,
        headTilt = 0.35f,
        shoulderL = -0.72f,
        elbowL = 0.40f,
        shoulderR = 0.65f,
        elbowR = 0.50f,
        hipL = 1.40f,
        kneeL = -0.10f,
        hipR = 1.32f,
        kneeR = -1.55f,
        clampFeetToGround = true,
      )
      PlayerState.SLIDE_ATTACK -> StickPose(
        hipY = 0.24f,
        torsoLean = -1.12f,
        upperSpineBend = 0.22f,
        headTilt = 0.38f,
        shoulderL = -0.82f,
        elbowL = 0.40f,
        shoulderR = 0.42f,
        elbowR = 0.60f,
        hipL = 1.56f,
        kneeL = -0.04f,
        hipR = 1.28f,
        kneeR = -1.60f,
        clampFeetToGround = true,
      )
      PlayerState.VAULT -> StickPose(
        hipY = 0.92f,
        torsoLean = 0.72f,
        upperSpineBend = 0.15f,
        bodyRot = sin((t / 0.34f).coerceIn(0f, 1f) * PI.toFloat()) * 0.42f,
        shoulderL = 1.48f,
        elbowL = 0.24f,
        shoulderR = -0.42f,
        elbowR = 0.58f,
        hipL = 1.08f,
        kneeL = -1.35f,
        hipR = -0.58f,
        kneeR = -0.80f,
      )
      PlayerState.VAULT_TWO_HAND -> {
        val p = (t / 0.38f).coerceIn(0f, 1f)
        val arch = sin(p * PI.toFloat())
        StickPose(
          hipY = 0.96f + arch * 0.12f,
          torsoLean = 0.95f * arch + 0.3f,
          upperSpineBend = 0.24f,
          headTilt = -0.3f,
          shoulderL = 1.2f - p * 0.8f,
          elbowL = 0.18f,
          shoulderR = 1.15f - p * 0.8f,
          elbowR = 0.18f,
          hipL = 1.35f * arch + 0.3f,
          kneeL = -1.65f,
          hipR = 1.25f * arch + 0.2f,
          kneeR = -1.55f,
        )
      }
      PlayerState.WALL_RUN -> {
        val stride = sin(t * 14f)
        StickPose(
          hipY = 0.88f,
          torsoLean = 0.26f,
          upperSpineBend = 0.12f,
          twistYaw = 0.25f,
          shoulderL = 1.42f,
          elbowL = 0.52f,
          shoulderR = -0.45f + stride * 0.3f,
          elbowR = 0.78f,
          hipL = 0.85f + stride * 0.35f,
          kneeL = -1.25f,
          hipR = -0.25f - stride * 0.35f,
          kneeR = -0.55f,
        )
      }
      PlayerState.WALL_JUMP -> StickPose(
        hipY = 0.92f,
        torsoLean = 0.32f,
        upperSpineBend = -0.06f,
        headTilt = -0.14f,
        twistYaw = 0.30f,
        shoulderL = 1.75f,
        elbowL = 0.35f,
        shoulderR = -0.55f,
        elbowR = 0.65f,
        hipL = 1.05f,
        kneeL = -1.45f,
        hipR = -0.68f,
        kneeR = -0.22f,
      )
      PlayerState.ATTACK_1 -> {
        val p = (t / 0.25f).coerceIn(0f, 1f)
        val ext = sin(p * PI.toFloat())
        StickPose(
          hipX = 0.06f * ext,
          hipY = 0.84f,
          torsoLean = 0.28f * ext,
          upperSpineBend = 0.12f * ext,
          twistYaw = 0.35f * ext,
          shoulderL = 0.18f,
          elbowL = 1.12f,
          shoulderR = 1.48f * ext,
          elbowR = 0.08f,
          hipL = 0.48f,
          kneeL = -0.48f,
          hipR = -0.44f,
          kneeR = -0.24f,
          clampFeetToGround = true,
        )
      }
      PlayerState.ATTACK_2 -> {
        val p = (t / 0.25f).coerceIn(0f, 1f)
        val ext = sin(p * PI.toFloat())
        StickPose(
          hipX = 0.08f * ext,
          hipY = 0.83f,
          torsoLean = 0.34f * ext,
          upperSpineBend = 0.14f * ext,
          twistYaw = -0.42f * ext,
          shoulderL = 1.52f * ext,
          elbowL = 0.06f,
          shoulderR = -0.36f,
          elbowR = 1.15f,
          hipL = 0.56f,
          kneeL = -0.56f,
          hipR = -0.46f,
          kneeR = -0.20f,
          clampFeetToGround = true,
        )
      }
      PlayerState.ATTACK_3 -> {
        val p = (t / 0.36f).coerceIn(0f, 1f)
        val ext = sin(p * PI.toFloat())
        StickPose(
          hipY = 0.90f,
          torsoLean = -0.42f * ext,
          upperSpineBend = -0.16f * ext,
          twistYaw = cos(p * PI.toFloat()) * 0.7f,
          shoulderL = -0.58f,
          elbowL = 0.90f,
          shoulderR = 0.85f,
          elbowR = 0.75f,
          hipL = 0.15f,
          kneeL = -0.20f,
          hipR = 1.68f * ext,
          kneeR = -0.10f,
        )
      }
      PlayerState.HEAVY_ATTACK -> {
        val p = (t / 0.44f).coerceIn(0f, 1f)
        val swing = if (p < 0.35f) 2.45f else 2.45f - sin(((p - 0.35f) / 0.65f) * PI.toFloat()) * 1.95f
        StickPose(
          hipX = if (p < 0.35f) -0.06f else 0.10f,
          hipY = 0.81f,
          torsoLean = if (p < 0.35f) -0.22f else 0.46f,
          upperSpineBend = if (p < 0.35f) -0.15f else 0.22f,
          shoulderL = swing + 0.22f,
          elbowL = 0.22f,
          shoulderR = swing,
          elbowR = 0.18f,
          hipL = 0.60f,
          kneeL = -0.62f,
          hipR = -0.48f,
          kneeR = -0.24f,
          clampFeetToGround = true,
        )
      }
      PlayerState.ENERGY_SHOT -> StickPose(
        hipY = 0.86f,
        torsoLean = 0.12f,
        twistYaw = 0.30f,
        shoulderL = -0.25f,
        elbowL = 0.80f,
        shoulderR = 1.55f,
        elbowR = 0.05f,
        hipL = 0.38f,
        kneeL = -0.38f,
        hipR = -0.35f,
        kneeR = -0.25f,
        clampFeetToGround = true,
      )
      PlayerState.THROW_GRENADE -> StickPose(
        hipY = 0.85f,
        torsoLean = 0.32f,
        upperSpineBend = 0.14f,
        shoulderL = -0.40f,
        elbowL = 0.70f,
        shoulderR = 1.95f,
        elbowR = 0.15f,
        hipL = 0.45f,
        kneeL = -0.45f,
        hipR = -0.42f,
        kneeR = -0.25f,
        clampFeetToGround = true,
      )
      PlayerState.AIR_KICK -> StickPose(
        hipY = 0.92f,
        torsoLean = -0.46f,
        upperSpineBend = -0.12f,
        shoulderL = -0.60f,
        elbowL = 0.60f,
        shoulderR = 0.90f,
        elbowR = 0.50f,
        hipL = 0.60f,
        kneeL = -1.35f,
        hipR = 1.54f,
        kneeR = -0.06f,
      )
      PlayerState.BLOCK, PlayerState.PARRY -> StickPose(
        hipY = 0.79f,
        torsoLean = -0.06f,
        upperSpineBend = 0.14f,
        twistYaw = 0.28f,
        shoulderL = 1.08f,
        elbowL = 1.48f,
        shoulderR = 0.96f,
        elbowR = 1.56f,
        hipL = 0.40f,
        kneeL = -0.50f,
        hipR = -0.36f,
        kneeR = -0.38f,
        clampFeetToGround = true,
      )
      PlayerState.DODGE -> StickPose(
        hipX = 0.08f,
        hipY = 0.64f,
        torsoLean = 0.56f,
        upperSpineBend = 0.18f,
        shoulderL = -0.68f,
        elbowL = 0.35f,
        shoulderR = -0.45f,
        elbowR = 0.50f,
        hipL = 0.88f,
        kneeL = -0.98f,
        hipR = -0.66f,
        kneeR = -0.46f,
      )
      PlayerState.HIT_REACTION -> StickPose(
        hipX = -0.06f,
        hipY = 0.82f,
        torsoLean = -0.45f,
        upperSpineBend = -0.20f,
        shoulderL = -0.50f,
        elbowL = 0.50f,
        shoulderR = 0.40f,
        elbowR = 0.60f,
        hipL = 0.20f,
        kneeL = -0.30f,
        hipR = -0.35f,
        kneeR = -0.40f,
      )
      PlayerState.DEATH, PlayerState.KNOCKDOWN -> StickPose(
        hipY = 0.15f,
        torsoLean = -1.46f,
        upperSpineBend = -0.12f,
        shoulderL = -0.95f,
        elbowL = 0.25f,
        shoulderR = -0.75f,
        elbowR = 0.35f,
        hipL = 1.48f,
        kneeL = -0.18f,
        hipR = 1.32f,
        kneeR = -0.22f,
        clampFeetToGround = true,
      )
      PlayerState.VICTORY -> StickPose(
        hipY = 0.90f,
        torsoLean = -0.04f,
        upperSpineBend = -0.08f,
        shoulderL = 2.42f,
        elbowL = 0.25f,
        shoulderR = -0.30f,
        elbowR = 0.60f,
        hipL = 0.22f,
        kneeL = -0.22f,
        hipR = -0.22f,
        kneeR = -0.22f,
        clampFeetToGround = true,
      )
      PlayerState.LANDING -> StickPose(
        hipY = 0.70f,
        torsoLean = 0.25f,
        upperSpineBend = 0.14f,
        shoulderL = -0.35f,
        elbowL = 0.75f,
        shoulderR = 0.35f,
        elbowR = 0.75f,
        hipL = 0.72f,
        kneeL = -1.25f,
        hipR = -0.15f,
        kneeR = -0.85f,
        clampFeetToGround = true,
      )
    }
  }

  fun poseForEnemy(e: Enemy): StickPose {
    val t = e.animTime
    return when (e.aiState) {
      EnemyAIState.DEFEATED, EnemyAIState.KNOCKDOWN -> StickPose(
        hipY = 0.15f,
        torsoLean = -1.46f,
        shoulderL = -0.90f,
        elbowL = 0.25f,
        shoulderR = -0.70f,
        elbowR = 0.30f,
        hipL = 1.46f,
        kneeL = -0.18f,
        hipR = 1.32f,
        kneeR = -0.22f,
        clampFeetToGround = true,
      )
      EnemyAIState.STUNNED, EnemyAIState.BOSS_RECOVERY -> StickPose(
        hipY = 0.78f,
        torsoLean = -0.28f + sin(t * 16f) * 0.08f,
        upperSpineBend = 0.16f,
        shoulderL = -0.3f,
        elbowL = 0.6f,
        shoulderR = 0.2f,
        elbowR = 0.7f,
        hipL = 0.25f,
        kneeL = -0.35f,
        hipR = -0.25f,
        kneeR = -0.35f,
        clampFeetToGround = true,
      )
      EnemyAIState.SUSPICIOUS -> StickPose(
        hipY = 0.87f,
        torsoLean = 0.14f,
        shoulderL = 0.35f,
        elbowL = 1.0f,
        shoulderR = -0.2f,
        elbowR = 0.9f,
        hipL = 0.2f,
        kneeL = -0.25f,
        hipR = -0.2f,
        kneeR = -0.25f,
        clampFeetToGround = true,
      )
      EnemyAIState.DODGE -> StickPose(
        hipY = 0.66f,
        torsoLean = -0.45f,
        shoulderL = 0.6f,
        elbowL = 0.8f,
        shoulderR = -0.4f,
        elbowR = 0.6f,
        hipL = -0.7f,
        kneeL = -0.8f,
        hipR = 0.65f,
        kneeR = -0.5f,
      )
      EnemyAIState.BLOCK -> StickPose(
        hipY = 0.80f,
        torsoLean = -0.05f,
        upperSpineBend = 0.12f,
        shoulderL = 1.1f,
        elbowL = 1.45f,
        shoulderR = 1.0f,
        elbowR = 1.55f,
        hipL = 0.35f,
        kneeL = -0.45f,
        hipR = -0.35f,
        kneeR = -0.35f,
        clampFeetToGround = true,
      )
      EnemyAIState.ATTACK_WINDUP, EnemyAIState.BOSS_SLAM_WINDUP -> StickPose(
        hipY = 0.85f,
        torsoLean = -0.32f,
        upperSpineBend = -0.14f,
        shoulderL = -0.45f,
        elbowL = 0.7f,
        shoulderR = 2.45f,
        elbowR = 0.25f,
        hipL = 0.45f,
        kneeL = -0.5f,
        hipR = -0.4f,
        kneeR = -0.3f,
        clampFeetToGround = true,
      )
      EnemyAIState.ATTACK_ACTIVE -> StickPose(
        hipY = 0.84f,
        torsoLean = 0.42f,
        upperSpineBend = 0.14f,
        shoulderL = 0.2f,
        elbowL = 1.0f,
        shoulderR = 1.55f,
        elbowR = 0.08f,
        hipL = 0.58f,
        kneeL = -0.55f,
        hipR = -0.48f,
        kneeR = -0.2f,
        clampFeetToGround = true,
      )
      EnemyAIState.CHASE, EnemyAIState.PATROL, EnemyAIState.INVESTIGATE -> {
        val freq = if (e.aiState == EnemyAIState.CHASE) 9.5f else 5.5f
        val s = sin(t * freq)
        StickPose(
          hipY = 0.83f,
          torsoLean = if (e.aiState == EnemyAIState.CHASE) 0.22f else 0.08f,
          upperSpineBend = 0.08f,
          shoulderL = -s * 0.65f,
          elbowL = 0.9f,
          shoulderR = s * 0.65f,
          elbowR = 0.9f,
          hipL = s * 0.65f,
          kneeL = -0.35f,
          hipR = -s * 0.65f,
          kneeR = -0.35f,
          clampFeetToGround = true,
        )
      }
      EnemyAIState.SEARCH -> StickPose(
        hipY = 0.86f,
        torsoLean = 0.16f,
        twistYaw = sin(t * 3.5f) * 0.45f,
        shoulderL = 0.4f,
        elbowL = 0.9f,
        shoulderR = 0.8f,
        elbowR = 0.75f,
        hipL = 0.25f,
        kneeL = -0.3f,
        hipR = -0.25f,
        kneeR = -0.3f,
        clampFeetToGround = true,
      )
      else -> StickPose(clampFeetToGround = true)
    }
  }

  /**
   * 2-bone analytical Inverse Kinematics solver in character-local 2D coordinates.
   * Returns the mid-joint (elbow/knee) position and clamped end-effector (hand/foot) position.
   */
  fun solveTwoBoneIK(
    rootX: Float,
    rootY: Float,
    targetX: Float,
    targetY: Float,
    len1: Float,
    len2: Float,
    bendDir: Float,
  ): Pair<Pair<Float, Float>, Pair<Float, Float>> {
    val dx = targetX - rootX
    val dy = targetY - rootY
    val rawDist = hypot(dx, dy).coerceAtLeast(0.001f)
    val maxReach = (len1 + len2) * 0.995f
    val minReach = abs(len1 - len2) + 0.02f
    val dist = rawDist.coerceIn(minReach, maxReach)
    val baseAngle = atan2(dy, dx)
    val cosA = ((len1 * len1 + dist * dist - len2 * len2) / (2f * len1 * dist)).coerceIn(-1f, 1f)
    val angleA = acos(cosA) * bendDir
    val jointX = rootX + cos(baseAngle + angleA) * len1
    val jointY = rootY + sin(baseAngle + angleA) * len1
    val endX = rootX + (dx / rawDist) * dist
    val endY = rootY + (dy / rawDist) * dist
    return (jointX to jointY) to (endX to endY)
  }

  private fun absSin(v: Float): Float {
    val s = sin(v)
    return if (s < 0f) -s else s
  }

  fun drawStickman(
    scope: DrawScope,
    worldX: Float,
    worldY: Float,
    facingRight: Boolean,
    pose: StickPose,
    scale: Float,
    pixelsPerMeter: Float,
    project: (Float, Float, Float) -> Offset,
    rimColor: Color,
    coreColor: Color = Color(0xFF04060B),
    alpha: Float = 1f,
    weapon: WeaponType = WeaponType.UNARMED,
    isAttacking: Boolean = false,
    visorColor: Color? = null,
    drawScarf: Boolean = false,
    velX: Float = 0f,
    timeSec: Float = 0f,
  ) {
    val dir = if (facingRight) 1f else -1f
    val rot = pose.bodyRot * dir
    val depthYaw = pose.twistYaw.coerceIn(-1f, 1f)
    val shoulderSpan = 0.06f * (1f - abs(depthYaw) * 0.55f)

    val torsoLowerLen = 0.27f
    val torsoUpperLen = 0.26f
    val upperArm = 0.28f
    val lowerArm = 0.26f
    val thigh = 0.42f
    val shin = 0.42f

    // Forward kinematics for spine -> mid-spine -> shoulder -> neck -> head
    val midSpineX = pose.hipX + sin(pose.torsoLean) * torsoLowerLen
    val midSpineY = pose.hipY + cos(pose.torsoLean) * torsoLowerLen
    val upperAngle = pose.torsoLean + pose.upperSpineBend
    val shoulderX = midSpineX + sin(upperAngle) * torsoUpperLen
    val shoulderY = midSpineY + cos(upperAngle) * torsoUpperLen
    val headAngle = upperAngle * 0.72f + pose.headTilt
    val headX = shoulderX + sin(headAngle) * 0.22f
    val headY = shoulderY + cos(headAngle) * 0.22f

    // Compute leg joint coordinates first so grounded IK clamp can prevent floor penetration
    fun rawLegCoords(hipAngle: Float, kneeBend: Float): Pair<Pair<Float, Float>, Pair<Float, Float>> {
      val a1 = hipAngle
      val kx = pose.hipX + sin(a1) * thigh
      val ky = pose.hipY - cos(a1) * thigh
      val a2 = a1 + kneeBend
      val fx = kx + sin(a2) * shin
      val fy = ky - cos(a2) * shin
      return (kx to ky) to (fx to fy)
    }

    var (rawKL, rawFL) = rawLegCoords(pose.hipL, pose.kneeL)
    var (rawKR, rawFR) = rawLegCoords(pose.hipR, pose.kneeR)

    var verticalGroundShift = 0f
    if (pose.clampFeetToGround && abs(rot) < 0.15f) {
      val lowestFootY = minOf(rawFL.second, rawFR.second)
      if (pose.hipY >= 0.55f) {
        if (lowestFootY < 0.0f) {
          verticalGroundShift = (-lowestFootY).coerceAtMost(0.10f)
        } else if (lowestFootY > 0.02f) {
          verticalGroundShift = -(lowestFootY - 0.01f).coerceAtMost(0.08f)
        }
      }
    }

    fun localToWorld(lx: Float, ly: Float, lz: Float = 0f): Offset {
      val ay = ly + verticalGroundShift
      val dx = lx - pose.hipX
      val dy = ay - pose.hipY
      // Forward (+X) clockwise rotation in Y-up local frame: positive rot pitches head toward +X
      val rx = dx * cos(rot) + dy * sin(rot) + pose.hipX
      val ry = -dx * sin(rot) + dy * cos(rot) + pose.hipY
      return project(worldX + rx * dir * scale, worldY + ry * scale, lz)
    }

    // Grounded foot IK refinement: clamp any below-floor foot cleanly onto y = 0 without hoisting hips
    if (pose.clampFeetToGround && abs(rot) < 0.15f) {
      if (rawFL.second + verticalGroundShift < 0f) {
        val solved = solveTwoBoneIK(pose.hipX, pose.hipY, rawFL.first, -verticalGroundShift, thigh, shin, bendDir = 1f)
        rawKL = solved.first
        rawFL = solved.second
      }
      if (rawFR.second + verticalGroundShift < 0f) {
        val solved = solveTwoBoneIK(pose.hipX, pose.hipY, rawFR.first, -verticalGroundShift, thigh, shin, bendDir = 1f)
        rawKR = solved.first
        rawFR = solved.second
      }
    }

    val hip = localToWorld(pose.hipX, pose.hipY, 0f)
    val midSpine = localToWorld(midSpineX, midSpineY, 0f)
    val shoulder = localToWorld(shoulderX, shoulderY, 0f)
    val head = localToWorld(headX, headY, 0f)

    fun armJoints(shoulderAngle: Float, elbowBend: Float, xOff: Float, zOffset: Float): Pair<Offset, Offset> {
      val sx = shoulderX + xOff
      val sy = shoulderY
      val a1 = shoulderAngle
      val ex = sx + sin(a1) * upperArm
      val ey = sy - cos(a1) * upperArm
      val a2 = a1 + elbowBend
      val hx = ex + sin(a2) * lowerArm
      val hy = ey - cos(a2) * lowerArm
      return localToWorld(ex, ey, zOffset) to localToWorld(hx, hy, zOffset)
    }

    val backZ = 0.14f + depthYaw * 0.08f
    val frontZ = -0.14f - depthYaw * 0.08f

    val (elbowL, handL) = armJoints(pose.shoulderL, pose.elbowL, -shoulderSpan, backZ)
    val (elbowR, handR) = armJoints(pose.shoulderR, pose.elbowR, shoulderSpan, frontZ)
    val kneeL = localToWorld(rawKL.first, rawKL.second, 0.12f)
    val footL = localToWorld(rawFL.first, rawFL.second, 0.12f)
    val kneeR = localToWorld(rawKR.first, rawKR.second, -0.12f)
    val footR = localToWorld(rawFR.first, rawFR.second, -0.12f)

    val strokeCore = (0.125f * scale * pixelsPerMeter).coerceAtLeast(3.6f)
    val strokeRim = strokeCore * 1.30f
    val headR = (0.145f * scale * pixelsPerMeter).coerceAtLeast(5.2f)

    val backRim = rimColor.copy(alpha = alpha * 0.45f)
    val frontRim = rimColor.copy(alpha = alpha)
    val bodyCore = coreColor.copy(alpha = alpha)
    val backCore = Color(0xFF0A0E17).copy(alpha = alpha)

    with(scope) {
      // Back limbs (recessed in Z)
      drawLine(backRim, shoulder, elbowL, strokeWidth = strokeRim, cap = StrokeCap.Round)
      drawLine(backRim, elbowL, handL, strokeWidth = strokeRim * 0.9f, cap = StrokeCap.Round)
      drawLine(backRim, hip, kneeL, strokeWidth = strokeRim * 1.05f, cap = StrokeCap.Round)
      drawLine(backRim, kneeL, footL, strokeWidth = strokeRim * 0.92f, cap = StrokeCap.Round)

      // Spine (articulated 2-segment pelvis->midSpine->shoulder) + Front limbs rim pass
      drawLine(frontRim, hip, midSpine, strokeWidth = strokeRim * 1.24f, cap = StrokeCap.Round)
      drawLine(frontRim, midSpine, shoulder, strokeWidth = strokeRim * 1.18f, cap = StrokeCap.Round)
      drawLine(frontRim, hip, kneeR, strokeWidth = strokeRim * 1.08f, cap = StrokeCap.Round)
      drawLine(frontRim, kneeR, footR, strokeWidth = strokeRim * 0.94f, cap = StrokeCap.Round)
      drawLine(frontRim, shoulder, elbowR, strokeWidth = strokeRim, cap = StrokeCap.Round)
      drawLine(frontRim, elbowR, handR, strokeWidth = strokeRim * 0.92f, cap = StrokeCap.Round)
      drawCircle(frontRim, radius = headR * 1.14f, center = head)

      // Back limbs matte core
      drawLine(backCore, shoulder, elbowL, strokeWidth = strokeCore, cap = StrokeCap.Round)
      drawLine(backCore, elbowL, handL, strokeWidth = strokeCore * 0.85f, cap = StrokeCap.Round)
      drawLine(backCore, hip, kneeL, strokeWidth = strokeCore * 1.05f, cap = StrokeCap.Round)
      drawLine(backCore, kneeL, footL, strokeWidth = strokeCore * 0.88f, cap = StrokeCap.Round)

      // Front spine + limbs matte black core
      drawLine(bodyCore, hip, midSpine, strokeWidth = strokeCore * 1.24f, cap = StrokeCap.Round)
      drawLine(bodyCore, midSpine, shoulder, strokeWidth = strokeCore * 1.18f, cap = StrokeCap.Round)
      drawLine(bodyCore, hip, kneeR, strokeWidth = strokeCore * 1.05f, cap = StrokeCap.Round)
      drawLine(bodyCore, kneeR, footR, strokeWidth = strokeCore * 0.88f, cap = StrokeCap.Round)
      drawLine(bodyCore, shoulder, elbowR, strokeWidth = strokeCore, cap = StrokeCap.Round)
      drawLine(bodyCore, elbowR, handR, strokeWidth = strokeCore * 0.88f, cap = StrokeCap.Round)
      drawCircle(bodyCore, radius = headR, center = head)

      // Flowing tactical scarf ribbon on Shadow
      if (drawScarf && alpha > 0.4f) {
        val neck = localToWorld(shoulderX, shoulderY + 0.04f, 0f)
        val trailDir = if (abs(velX) > 0.6f) (if (velX > 0f) -1f else 1f) else -dir
        val wave = sin(timeSec * 11f) * (0.08f * pixelsPerMeter)
        val mid = Offset(neck.x + trailDir * (0.15f + abs(velX) * 0.017f) * pixelsPerMeter, neck.y + 0.045f * pixelsPerMeter + wave * 0.5f)
        val tip = Offset(mid.x + trailDir * (0.17f * pixelsPerMeter), mid.y + 0.06f * pixelsPerMeter + wave)
        reusableScarfPath.reset()
        reusableScarfPath.moveTo(neck.x, neck.y)
        reusableScarfPath.quadraticTo(mid.x, mid.y, tip.x, tip.y)
        drawPath(
          reusableScarfPath,
          color = rimColor.copy(alpha = alpha * 0.78f),
          style = Stroke(width = (0.044f * pixelsPerMeter).coerceAtLeast(3.2f), cap = StrokeCap.Round),
        )
      }

      if (visorColor != null) {
        val visorStart = Offset(head.x + dir * headR * 0.25f, head.y - headR * 0.12f)
        val visorEnd = Offset(head.x + dir * headR * 0.85f, head.y - headR * 0.05f)
        drawLine(
          visorColor.copy(alpha = alpha),
          visorStart,
          visorEnd,
          strokeWidth = (headR * 0.34f).coerceAtLeast(2.2f),
          cap = StrokeCap.Round,
        )
      }

      // Weapon anchored directly to front hand joint
      if (weapon != WeaponType.UNARMED && alpha > 0.5f) {
        val armVec = handR - elbowR
        val len = hypot(armVec.x, armVec.y).coerceAtLeast(1f)
        val ux = armVec.x / len
        val uy = armVec.y / len
        val wLenPx =
          when (weapon) {
            WeaponType.SHORT_BLADE -> 0.54f * pixelsPerMeter
            WeaponType.LONG_STAFF -> 1.42f * pixelsPerMeter
            WeaponType.COMBAT_SWORD -> 0.96f * pixelsPerMeter
            WeaponType.ENERGY_WEAPON -> 0.92f * pixelsPerMeter
            WeaponType.UNARMED -> 0f
          }
        val wColor = Color(weapon.trailHex)
        val tip = Offset(handR.x + ux * wLenPx, handR.y + uy * wLenPx)
        val butt =
          if (weapon == WeaponType.LONG_STAFF) {
            Offset(handR.x - ux * wLenPx * 0.45f, handR.y - uy * wLenPx * 0.45f)
          } else {
            handR
          }
        if (weapon == WeaponType.ENERGY_WEAPON) {
          drawLine(wColor.copy(alpha = 0.45f), butt, tip, strokeWidth = (0.105f * pixelsPerMeter).coerceAtLeast(7f), cap = StrokeCap.Round)
          drawLine(Color.White.copy(alpha = 0.95f), butt, tip, strokeWidth = (0.034f * pixelsPerMeter).coerceAtLeast(2.6f), cap = StrokeCap.Round)
        } else {
          drawLine(
            wColor.copy(alpha = 0.9f),
            butt,
            tip,
            strokeWidth = ((if (weapon == WeaponType.COMBAT_SWORD) 0.052f else 0.040f) * pixelsPerMeter).coerceAtLeast(3.2f),
            cap = StrokeCap.Round,
          )
          if (isAttacking) {
            drawLine(wColor.copy(alpha = 0.42f), butt, tip, strokeWidth = (0.115f * pixelsPerMeter).coerceAtLeast(8f), cap = StrokeCap.Round)
          }
        }
      }
    }
  }
}
