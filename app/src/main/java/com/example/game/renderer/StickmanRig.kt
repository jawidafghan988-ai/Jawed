package com.example.game.renderer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.PlayerState
import com.example.game.model.WeaponType
import com.example.game.physics.PhysicsConfig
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
  val pelvisTilt: Float = 0f,
  val torsoLean: Float = 0.08f,
  val upperSpineBend: Float = 0f,
  val headTilt: Float = 0f,
  val twistYaw: Float = 0f,
  val bodyRot: Float = 0f,
  // Shoulder angles are relative to upper spine/chest axis (0 = along ribcage down, +PI/2 = forward, +PI = overhead)
  val shoulderL: Float = 0.35f,
  val elbowL: Float = 0.65f,
  val shoulderR: Float = -0.35f,
  val elbowR: Float = 0.55f,
  // Hip angles are relative to pelvis vertical axis (0 = straight down, +PI/2 = forward); negative knee bends forward knee
  val hipL: Float = 0.25f,
  val kneeL: Float = -0.25f,
  val hipR: Float = -0.25f,
  val kneeR: Float = -0.25f,
  // Foot pitch relative to horizontal world floor (0 = sole flat, + = heel strike / toes up, - = toe push / kick extension)
  val footPitchL: Float = 0f,
  val footPitchR: Float = 0f,
  val clampFeetToGround: Boolean = false,
  val allowFlightClearance: Boolean = false,
) {
  companion object {
    private const val TWO_PI = (2.0 * PI).toFloat()
    private const val PI_F = PI.toFloat()

    fun wrapAngle(a: Float): Float {
      var r = a % TWO_PI
      if (r > PI_F) r -= TWO_PI
      if (r < -PI_F) r += TWO_PI
      return r
    }

    fun lerp(
      a: StickPose,
      b: StickPose,
      t: Float,
      preserveContinuousRot: Boolean = false,
    ): StickPose = lerpLayered(a, b, t, t, t, t, t, preserveContinuousRot)

    fun lerpLayered(
      a: StickPose,
      b: StickPose,
      pelvisAlpha: Float,
      spineAlpha: Float,
      armAlpha: Float,
      legAlpha: Float,
      rotAlpha: Float,
      preserveContinuousRot: Boolean = false,
    ): StickPose {
      val kp = pelvisAlpha.coerceIn(0f, 1f)
      val ks = spineAlpha.coerceIn(0f, 1f)
      val ka = armAlpha.coerceIn(0f, 1f)
      val kl = legAlpha.coerceIn(0f, 1f)
      val kr = rotAlpha.coerceIn(0f, 1f)

      val rot =
        if (preserveContinuousRot) {
          val diff = b.bodyRot - a.bodyRot
          if (abs(diff) > PI_F * 1.4f) b.bodyRot else a.bodyRot + diff * kr
        } else {
          val cur = wrapAngle(a.bodyRot)
          val tgt = wrapAngle(b.bodyRot)
          val diff = wrapAngle(tgt - cur)
          cur + diff * kr
        }

      fun blendAngle(ca: Float, cb: Float, k: Float): Float {
        val diff = wrapAngle(cb - ca)
        return ca + diff * k
      }

      return StickPose(
        hipX = a.hipX + (b.hipX - a.hipX) * kp,
        hipY = a.hipY + (b.hipY - a.hipY) * kp,
        pelvisTilt = a.pelvisTilt + (b.pelvisTilt - a.pelvisTilt) * kp,
        torsoLean = a.torsoLean + (b.torsoLean - a.torsoLean) * ks,
        upperSpineBend = a.upperSpineBend + (b.upperSpineBend - a.upperSpineBend) * ks,
        headTilt = a.headTilt + (b.headTilt - a.headTilt) * ks,
        twistYaw = a.twistYaw + (b.twistYaw - a.twistYaw) * ks,
        bodyRot = rot,
        shoulderL = blendAngle(a.shoulderL, b.shoulderL, ka),
        elbowL = a.elbowL + (b.elbowL - a.elbowL) * ka,
        shoulderR = blendAngle(a.shoulderR, b.shoulderR, ka),
        elbowR = a.elbowR + (b.elbowR - a.elbowR) * ka,
        hipL = blendAngle(a.hipL, b.hipL, kl),
        kneeL = a.kneeL + (b.kneeL - a.kneeL) * kl,
        hipR = blendAngle(a.hipR, b.hipR, kl),
        kneeR = a.kneeR + (b.kneeR - a.kneeR) * kl,
        footPitchL = a.footPitchL + (b.footPitchL - a.footPitchL) * kl,
        footPitchR = a.footPitchR + (b.footPitchR - a.footPitchR) * kl,
        clampFeetToGround = b.clampFeetToGround,
        allowFlightClearance = b.allowFlightClearance,
      )
    }
  }
}

data class WorldRectBox(
  val minX: Float,
  val minY: Float,
  val maxX: Float,
  val maxY: Float,
  val label: String,
)

data class WorldSkeletonAnchors(
  val hipX: Float,
  val hipY: Float,
  val chestX: Float,
  val chestY: Float,
  val headX: Float,
  val headY: Float,
  val elbowLX: Float,
  val elbowLY: Float,
  val handLX: Float,
  val handLY: Float,
  val elbowRX: Float,
  val elbowRY: Float,
  val handRX: Float,
  val handRY: Float,
  val footLX: Float,
  val footLY: Float,
  val footRX: Float,
  val footRY: Float,
  val weaponBaseX: Float,
  val weaponBaseY: Float,
  val weaponTipX: Float,
  val weaponTipY: Float,
  val hurtboxes: List<WorldRectBox>,
)

object StickmanRig {

  private const val PI_F = PI.toFloat()
  private const val TWO_PI = (2.0 * PI).toFloat()

  private data class CachedPoseEntry(
    val pose: StickPose,
    val lastState: PlayerState? = null,
    val lastEnemyState: EnemyAIState? = null,
    val transitionFromPose: StickPose? = null,
    val transitionWeight: Float = 0f,
    val transitionDuration: Float = 0.12f,
  )

  private val poseCache = HashMap<String, CachedPoseEntry>()
  private val reusableScarfPath = Path()
  private val weaponBladePath = Path()
  private val weaponGripPath = Path()
  private val weaponShaftPath = Path()

  private const val TORSO_LOWER_LEN = 0.25f
  private const val TORSO_UPPER_LEN = 0.27f
  private const val NECK_LEN = 0.08f
  private const val HEAD_OFFSET = 0.14f
  private const val UPPER_ARM_LEN = 0.28f
  private const val LOWER_ARM_LEN = 0.26f
  private const val THIGH_LEN = 0.42f
  private const val SHIN_LEN = 0.42f
  private const val FOOT_SOLE_CLEARANCE = 0.045f
  private const val FOOT_LEN = 0.18f
  private const val HEEL_LEN = 0.045f

  private val flipStates =
    setOf(
      PlayerState.FRONT_FLIP,
      PlayerState.BACK_FLIP,
      PlayerState.SIDE_FLIP,
      PlayerState.LANDING_ROLL,
      PlayerState.DIVE_ROLL,
    )

  private val enemyCombatFootworkStates =
    setOf(
      EnemyAIState.STRAFE,
      EnemyAIState.FLANK,
      EnemyAIState.RETREAT,
    )

  fun clearPoseCache() {
    poseCache.clear()
  }

  private fun smoothstep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
  }

  private fun smootherstep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * c * (c * (c * 6f - 15f) + 10f)
  }

  fun blendedPoseForPlayer(
    state: PlayerState,
    t: Float,
    vx: Float,
    vy: Float,
    dt: Float = 1f / 60f,
    weapon: WeaponType = WeaponType.UNARMED,
    progress: Float = -1f,
    gaitPhase: Float = -1f,
    impactIntensity: Float = 0.5f,
    wallContactDir: Int = 0,
    accelX: Float = 0f,
    facingRight: Boolean = true,
    isBraking: Boolean = false,
    climbPhase: Float = Float.NaN,
  ): StickPose {
    val target =
      poseForPlayer(
        state = state,
        t = t,
        vx = vx,
        vy = vy,
        weapon = weapon,
        progress = progress,
        gaitPhase = gaitPhase,
        impactIntensity = impactIntensity,
        wallContactDir = wallContactDir,
        accelX = accelX,
        facingRight = facingRight,
        isBraking = isBraking,
        climbPhase = climbPhase,
      )
    val entry = poseCache["player"]
    if (dt <= 0.0001f && entry != null && entry.lastState == state) {
      return entry.pose
    }
    if (entry == null) {
      poseCache["player"] = CachedPoseEntry(target, state)
      return target
    }
    val effectiveDt = dt.coerceIn(0.001f, 0.05f)
    val isSteadyGaitState = state == PlayerState.WALK || state == PlayerState.RUN || state == PlayerState.SPRINT
    val wasSteadyGaitState = entry.lastState == PlayerState.WALK || entry.lastState == PlayerState.RUN || entry.lastState == PlayerState.SPRINT
    val isContinuousGaitStep = isSteadyGaitState && wasSteadyGaitState
    val sameSpinFamily = state in flipStates && entry.lastState == state

    var fromPose = entry.transitionFromPose
    var weight = entry.transitionWeight
    var transDur = entry.transitionDuration

    if (entry.lastState != state && !isContinuousGaitStep) {
      fromPose = entry.pose
      weight = 1f
      transDur =
        when (state) {
          PlayerState.ATTACK_1,
          PlayerState.ATTACK_2,
          PlayerState.ATTACK_3,
          PlayerState.HEAVY_ATTACK,
          PlayerState.SLIDE_ATTACK,
          PlayerState.AIR_KICK,
          PlayerState.ENERGY_SHOT,
          PlayerState.THROW_GRENADE,
          PlayerState.PARRY,
          PlayerState.FRONT_FLIP,
          PlayerState.BACK_FLIP,
          PlayerState.SIDE_FLIP,
          PlayerState.AERIAL_TWIST,
          PlayerState.LANDING_ROLL,
          PlayerState.DIVE_ROLL -> 0.06f
          PlayerState.PIVOT_TURN,
          PlayerState.DECEL_STOP,
          PlayerState.PRECISION_LAND -> 0.11f
          PlayerState.WALK,
          PlayerState.RUN,
          PlayerState.SPRINT -> 0.11f
          PlayerState.IDLE -> 0.14f
          else -> 0.10f
        }
    } else if (weight > 0f) {
      weight = (weight - effectiveDt / transDur.coerceAtLeast(0.04f)).coerceAtLeast(0f)
    }

    val resultPose =
      if (weight > 0.01f && fromPose != null && !sameSpinFamily) {
        val blendAlpha = 1f - smootherstep(weight)
        StickPose.lerpLayered(
          a = fromPose,
          b = target,
          pelvisAlpha = blendAlpha,
          spineAlpha = blendAlpha,
          armAlpha = (blendAlpha * 1.12f).coerceAtMost(1f),
          legAlpha = blendAlpha,
          rotAlpha = blendAlpha,
          preserveContinuousRot = false,
        )
      } else {
        weight = 0f
        fromPose = null
        target
      }

    poseCache["player"] =
      CachedPoseEntry(
        pose = resultPose,
        lastState = state,
        transitionFromPose = fromPose,
        transitionWeight = weight,
        transitionDuration = transDur,
      )
    return resultPose
  }

  fun blendedPoseForEnemy(e: Enemy, dt: Float = 1f / 60f): StickPose {
    val target = poseForEnemy(e)
    val entry = poseCache[e.id]
    if (dt <= 0.0001f && entry != null && entry.lastEnemyState == e.aiState) return entry.pose
    if (entry == null) {
      poseCache[e.id] = CachedPoseEntry(pose = target, lastEnemyState = e.aiState)
      return target
    }
    val effectiveDt = dt.coerceIn(0.001f, 0.05f)
    var fromPose = entry.transitionFromPose
    var weight = entry.transitionWeight
    var transDur = entry.transitionDuration

    if (entry.lastEnemyState != e.aiState) {
      fromPose = entry.pose
      weight = 1f
      transDur =
        when (e.aiState) {
          EnemyAIState.ATTACK_WINDUP,
          EnemyAIState.ATTACK_ACTIVE,
          EnemyAIState.BOSS_SLAM_WINDUP,
          EnemyAIState.PARRY,
          EnemyAIState.DODGE,
          EnemyAIState.STUNNED -> 0.06f
          else -> 0.10f
        }
    } else if (weight > 0f) {
      weight = (weight - effectiveDt / transDur.coerceAtLeast(0.04f)).coerceAtLeast(0f)
    }

    val resultPose =
      if (weight > 0.01f && fromPose != null) {
        val blendAlpha = 1f - smootherstep(weight)
        StickPose.lerp(fromPose, target, blendAlpha)
      } else {
        weight = 0f
        fromPose = null
        target
      }

    poseCache[e.id] =
      CachedPoseEntry(
        pose = resultPose,
        lastEnemyState = e.aiState,
        transitionFromPose = fromPose,
        transitionWeight = weight,
        transitionDuration = transDur,
      )
    return resultPose
  }

  private fun solveLegAnglesForFoot(
    hipLocalX: Float,
    hipLocalY: Float,
    footX: Float,
    footY: Float,
  ): Pair<Float, Float> {
    val solved = solveTwoBoneIK(hipLocalX, hipLocalY, footX, footY, THIGH_LEN, SHIN_LEN, bendDir = 1f)
    val kx = solved.first.first
    val ky = solved.first.second
    val ax = solved.second.first
    val ay = solved.second.second
    val thighAngle = atan2(kx - hipLocalX, hipLocalY - ky)
    val shinAngle = atan2(ax - kx, ky - ay)
    val kneeBend = StickPose.wrapAngle(shinAngle - thighAngle).coerceIn(-2.25f, -0.04f)
    return thighAngle to kneeBend
  }

  private fun computeLocomotionPose(
    state: PlayerState,
    t: Float,
    vx: Float,
    weapon: WeaponType,
    gaitPhase: Float,
    accelX: Float = 0f,
    isBraking: Boolean = false,
  ): StickPose {
    val speedAbs = abs(vx)
    val defaultSpeed =
      when (state) {
        PlayerState.SPRINT -> PhysicsConfig.SPRINT_SPEED
        PlayerState.RUN -> PhysicsConfig.RUN_SPEED
        else -> PhysicsConfig.WALK_SPEED
      }
    val effectiveSpeed = if (speedAbs > 0.05f) speedAbs else defaultSpeed
    val walkFrac = (effectiveSpeed / PhysicsConfig.WALK_SPEED).coerceIn(0f, 1f)
    val runFrac = ((effectiveSpeed - PhysicsConfig.WALK_SPEED) / (PhysicsConfig.SPRINT_SPEED - PhysicsConfig.WALK_SPEED)).coerceIn(0f, 1f)
    val speedNorm = (effectiveSpeed / PhysicsConfig.SPRINT_SPEED).coerceIn(0f, 1.15f)
    val phase =
      if (gaitPhase >= 0f) {
        gaitPhase
      } else {
        val cycleLen = PhysicsConfig.gaitCycleLength(effectiveSpeed)
        (effectiveSpeed * t / cycleLen) * TWO_PI
      }

    // Exact shared stance sweep & duty cycle matching GameEngine's gaitPhase progression (zero foot slip)
    val strideHalf = PhysicsConfig.gaitStrideHalf(effectiveSpeed)
    val stanceDuty = PhysicsConfig.gaitStanceDuty(effectiveSpeed)
    val liftHeight = 0.040f + 0.075f * walkFrac + 0.165f * runFrac

    // Walk uses inverted-pendulum vaulting (peak at mid-stance); Run/Sprint uses spring-mass compression (lowest at mid-stance, peak in flight)
    val walkWave = absSin(phase)
    val flightPeakU = (stanceDuty + 0.5f) * 0.5f
    val runWave = 0.5f * (1f + cos(2f * (phase - flightPeakU * TWO_PI)))
    val pelvisWave = walkWave * (1f - runFrac) + runWave * runFrac

    val moveSign = if (vx >= 0f) 1f else -1f
    val signedForwardAccel = ((accelX * moveSign) / 26f).coerceIn(-0.45f, 0.35f)
    val brakingShift = if (isBraking) -0.10f else 0f
    val lean = (0.05f + 0.07f * walkFrac + 0.28f * runFrac + signedForwardAccel * 0.06f + brakingShift).coerceIn(-0.18f, 0.48f)
    val upperSpine = 0.02f + 0.03f * walkFrac + 0.11f * runFrac
    val bounceAmp = 0.018f + 0.024f * runFrac
    val hipMinY = 0.755f - 0.065f * runFrac
    val hipBaseY = hipMinY + pelvisWave * bounceAmp
    val hipFwdX = 0.012f + 0.018f * walkFrac + 0.040f * runFrac

    val toeStart = if (stanceDuty > 0.50f) 0.50f / stanceDuty else 0.74f

    fun footTrajectory(legPhase: Float): Triple<Float, Float, Float> {
      val u = (((legPhase / TWO_PI) % 1f) + 1f) % 1f
      return if (u < stanceDuty) {
        // Stance phase: foot remains planted on ground, sweeping backward at exact -vx speed relative to pelvis
        val st = u / stanceDuty
        val fx = hipFwdX + strideHalf * (1f - 2f * st)
        val heelStrike = if (st < 0.14f) (1f - st / 0.14f) * (0.20f + 0.16f * walkFrac) else 0f
        val toePush = if (st > toeStart) ((st - toeStart) / (1f - toeStart)) * (0.28f + 0.24f * speedNorm) else 0f
        val fy = FOOT_SOLE_CLEARANCE + toePush * 0.032f
        val fPitch = heelStrike - toePush
        Triple(fx, fy, fPitch)
      } else {
        // Swing phase: knee drives forward & heel clears ground cleanly
        val sw = (u - stanceDuty) / (1f - stanceDuty)
        val fx = hipFwdX - strideHalf + (2f * strideHalf) * smoothstep(sw)
        val fy = FOOT_SOLE_CLEARANCE + sin(sw * PI_F) * liftHeight
        val fPitch = -0.24f * sin(sw * PI_F) + smoothstep(sw) * 0.22f
        Triple(fx, fy, fPitch)
      }
    }

    val pelvisTilt = sin(phase) * (0.032f * walkFrac + 0.042f * runFrac)
    val twistYaw = sin(phase) * (0.08f * walkFrac + 0.19f * runFrac)
    val hipSocketSpan = 0.036f * (1f - abs(twistYaw) * 0.55f)
    val hipSocketLX = hipFwdX - cos(pelvisTilt) * hipSocketSpan
    val hipSocketLY = hipBaseY + sin(pelvisTilt) * hipSocketSpan
    val hipSocketRX = hipFwdX + cos(pelvisTilt) * hipSocketSpan
    val hipSocketRY = hipBaseY - sin(pelvisTilt) * hipSocketSpan

    val fL = footTrajectory(phase)
    val fR = footTrajectory(phase + PI_F)
    val legRawL = solveLegAnglesForFoot(hipSocketLX, hipSocketLY, fL.first, fL.second)
    val legRawR = solveLegAnglesForFoot(hipSocketRX, hipSocketRY, fR.first, fR.second)
    val hipL = legRawL.first - pelvisTilt * 0.25f
    val hipR = legRawR.first + pelvisTilt * 0.25f

    val armSwingAmp = 0.42f * walkFrac + 0.62f * runFrac
    val armSwing = sin(phase) * armSwingAmp
    val armCos = cos(phase)
    val weaponArmOffset =
      when (weapon) {
        WeaponType.COMBAT_SWORD -> -0.35f
        WeaponType.LONG_STAFF -> 0.78f
        WeaponType.ENERGY_WEAPON -> 0.18f
        WeaponType.SHORT_BLADE -> -0.15f
        WeaponType.UNARMED -> 0f
      }
    // Walk has looser relaxed elbows; Run/Sprint bends elbows sharply for athletic arm pump
    val baseElbowL = if (weapon == WeaponType.LONG_STAFF) 1.05f else 0.44f + 0.72f * runFrac
    val baseElbowR =
      when (weapon) {
        WeaponType.COMBAT_SWORD -> 0.68f + 0.26f * runFrac
        WeaponType.LONG_STAFF -> 0.92f
        else -> 0.46f + 0.70f * runFrac
      }
    val shoulderLAngle =
      if (weapon == WeaponType.LONG_STAFF) -0.22f + armSwing * 0.25f else armSwing * 0.88f
    val shoulderRAngle =
      if (weapon == WeaponType.LONG_STAFF) (-armSwing * 0.28f) + weaponArmOffset else (-armSwing * 0.84f) + weaponArmOffset

    return StickPose(
      hipX = hipFwdX,
      hipY = hipBaseY,
      pelvisTilt = pelvisTilt,
      torsoLean = lean,
      upperSpineBend = upperSpine,
      headTilt = -lean * 0.62f,
      twistYaw = twistYaw,
      shoulderL = shoulderLAngle,
      elbowL = (baseElbowL - armCos * (0.12f + 0.16f * runFrac)).coerceIn(0.28f, 1.85f),
      shoulderR = shoulderRAngle,
      elbowR = (baseElbowR + armCos * (0.12f + 0.14f * runFrac)).coerceIn(0.28f, 1.85f),
      hipL = hipL,
      kneeL = legRawL.second,
      hipR = hipR,
      kneeR = legRawR.second,
      footPitchL = fL.third,
      footPitchR = fR.third,
      clampFeetToGround = true,
      allowFlightClearance = true,
    )
  }

  fun poseForPlayer(
    state: PlayerState,
    t: Float,
    vx: Float,
    vy: Float,
    weapon: WeaponType = WeaponType.UNARMED,
    progress: Float = -1f,
    gaitPhase: Float = -1f,
    impactIntensity: Float = 0.5f,
    wallContactDir: Int = 0,
    accelX: Float = 0f,
    facingRight: Boolean = true,
    isBraking: Boolean = false,
    climbPhase: Float = Float.NaN,
  ): StickPose {
    fun normP(defaultDuration: Float): Float =
      if (progress >= 0f) progress.coerceIn(0f, 1f) else (t / defaultDuration).coerceIn(0f, 1f)

    return when (state) {
      PlayerState.IDLE -> {
        val breathe = sin(t * 2.4f)
        val sway = sin(t * 1.2f) * 0.015f
        val sL: Float
        val eL: Float
        val sR: Float
        val eR: Float
        when (weapon) {
          WeaponType.COMBAT_SWORD -> {
            sL = 0.42f; eL = 0.92f; sR = 0.28f; eR = 0.88f
          }
          WeaponType.LONG_STAFF -> {
            sL = -0.18f; eL = 1.05f; sR = 0.85f; eR = 0.95f
          }
          WeaponType.ENERGY_WEAPON -> {
            sL = 0.52f; eL = 1.05f; sR = 0.32f; eR = 0.62f
          }
          WeaponType.SHORT_BLADE -> {
            sL = 0.40f; eL = 1.08f; sR = -0.30f; eR = 0.95f
          }
          WeaponType.UNARMED -> {
            sL = 0.34f; eL = 1.15f; sR = -0.18f; eR = 1.18f
          }
        }
        StickPose(
          hipX = sway,
          hipY = 0.855f + breathe * 0.012f,
          torsoLean = 0.06f,
          upperSpineBend = 0.04f + breathe * 0.025f,
          headTilt = -0.05f,
          shoulderL = sL + breathe * 0.03f,
          elbowL = eL,
          shoulderR = sR - breathe * 0.03f,
          elbowR = eR,
          hipL = 0.22f,
          kneeL = -0.26f,
          hipR = -0.20f,
          kneeR = -0.24f,
          footPitchL = 0f,
          footPitchR = 0f,
          clampFeetToGround = true,
        )
      }

      PlayerState.WALK, PlayerState.RUN, PlayerState.SPRINT ->
        computeLocomotionPose(state, t, vx, weapon, gaitPhase, accelX, isBraking)

      PlayerState.DECEL_STOP -> {
        val p = normP(0.24f)
        val recover = smoothstep(p)
        val speedFactor = (abs(vx) / PhysicsConfig.SPRINT_SPEED).coerceIn(0.25f, 1.0f)
        val hipX = -0.045f * (1f - recover) * speedFactor
        val hipY = 0.73f + recover * 0.11f
        val pelvisTilt = -0.04f * (1f - recover)
        val hipSocketLX = hipX - cos(pelvisTilt) * 0.036f
        val hipSocketLY = hipY + sin(pelvisTilt) * 0.036f
        val hipSocketRX = hipX + cos(pelvisTilt) * 0.036f
        val hipSocketRY = hipY - sin(pelvisTilt) * 0.036f
        val legRawL = solveLegAnglesForFoot(hipSocketLX, hipSocketLY, 0.32f - recover * 0.12f, FOOT_SOLE_CLEARANCE)
        val legRawR = solveLegAnglesForFoot(hipSocketRX, hipSocketRY, -0.30f + recover * 0.12f, FOOT_SOLE_CLEARANCE)
        StickPose(
          hipX = hipX,
          hipY = hipY,
          pelvisTilt = pelvisTilt,
          torsoLean = -0.18f * (1f - recover * 0.82f),
          upperSpineBend = 0.10f * (1f - recover * 0.6f),
          headTilt = 0.11f * (1f - recover * 0.6f),
          shoulderL = -0.42f + recover * 0.62f,
          elbowL = 0.90f,
          shoulderR = 0.48f - recover * 0.56f,
          elbowR = 0.82f,
          hipL = legRawL.first - pelvisTilt * 0.25f,
          kneeL = legRawL.second,
          hipR = legRawR.first + pelvisTilt * 0.25f,
          kneeR = legRawR.second,
          footPitchL = 0.18f * (1f - recover),
          footPitchR = 0f,
          clampFeetToGround = true,
        )
      }

      PlayerState.PIVOT_TURN -> {
        val p = normP(0.24f)
        val dir = if (facingRight) 1f else -1f
        val signedLocalVx = vx * dir
        val skidFrac = ((-signedLocalVx) / PhysicsConfig.SPRINT_SPEED).coerceIn(0f, 1f)
        val turnCurve = smoothstep(p)
        val hipX = -0.04f * (1f - turnCurve)
        val hipY = 0.72f + turnCurve * 0.05f
        val twist = -0.78f * (1f - turnCurve) + 0.32f * turnCurve
        val hipSocketSpan = 0.036f * (1f - abs(twist) * 0.55f)
        val hipSocketLX = hipX - hipSocketSpan
        val hipSocketRX = hipX + hipSocketSpan
        val leadFootX = if (signedLocalVx < -0.15f) 0.28f - turnCurve * 0.06f else 0.24f
        val trailFootX = if (signedLocalVx < -0.15f) -0.26f + turnCurve * 0.04f else -0.22f
        val legRawL = solveLegAnglesForFoot(hipSocketLX, hipY, leadFootX, FOOT_SOLE_CLEARANCE)
        val legRawR = solveLegAnglesForFoot(hipSocketRX, hipY, trailFootX, FOOT_SOLE_CLEARANCE)
        StickPose(
          hipX = hipX,
          hipY = hipY,
          torsoLean = -0.10f * skidFrac + 0.24f * turnCurve,
          upperSpineBend = 0.11f,
          headTilt = -0.10f * turnCurve,
          twistYaw = twist,
          shoulderL = 0.72f * turnCurve - 0.35f * (1f - turnCurve),
          elbowL = 0.96f,
          shoulderR = -0.62f * turnCurve + 0.40f * (1f - turnCurve),
          elbowR = 0.86f,
          hipL = legRawL.first,
          kneeL = legRawL.second,
          hipR = legRawR.first,
          kneeR = legRawR.second,
          footPitchL = 0.12f * skidFrac,
          clampFeetToGround = true,
        )
      }

      PlayerState.JUMP, PlayerState.RISING -> {
        val lift = (vy / 12f).coerceIn(0f, 1f)
        StickPose(
          hipY = 0.88f + lift * 0.03f,
          torsoLean = 0.02f + lift * 0.16f,
          upperSpineBend = -0.02f - lift * 0.05f,
          headTilt = 0.04f - lift * 0.14f,
          shoulderL = 1.38f + lift * 0.26f,
          elbowL = 0.46f,
          shoulderR = -0.20f - lift * 0.35f,
          elbowR = 0.72f,
          hipL = 0.38f + lift * 0.46f,
          kneeL = -0.56f - lift * 0.64f,
          hipR = -0.24f - lift * 0.14f,
          kneeR = -0.42f - lift * 0.08f,
          footPitchL = -0.02f - lift * 0.24f,
          footPitchR = -0.14f - lift * 0.22f,
        )
      }

      PlayerState.LONG_JUMP -> {
        val p = normP(0.68f)
        val reach = smoothstep((p - 0.55f) / 0.45f)
        StickPose(
          hipX = 0.08f,
          hipY = 0.90f,
          torsoLean = 0.44f - reach * 0.20f,
          upperSpineBend = 0.12f,
          headTilt = -0.22f,
          shoulderL = 1.65f - reach * 0.35f,
          elbowL = 0.25f + reach * 0.20f,
          shoulderR = 1.35f - reach * 0.35f,
          elbowR = 0.35f + reach * 0.20f,
          hipL = 0.98f - reach * 0.35f,
          kneeL = -0.52f - reach * 0.20f,
          hipR = -0.88f + reach * 0.60f,
          kneeR = -0.48f,
          footPitchL = -0.18f + reach * 0.28f,
          footPitchR = -0.35f,
        )
      }

      PlayerState.HIGH_JUMP -> {
        val p = normP(0.75f)
        val open = smoothstep((p - 0.65f) / 0.35f)
        StickPose(
          hipY = 0.93f,
          torsoLean = 0.04f,
          upperSpineBend = -0.10f + open * 0.14f,
          headTilt = -0.16f + open * 0.20f,
          shoulderL = 2.45f - open * 0.95f,
          elbowL = 0.25f + open * 0.25f,
          shoulderR = 2.35f - open * 0.95f,
          elbowR = 0.28f + open * 0.25f,
          hipL = 1.05f - open * 0.65f,
          kneeL = -1.45f + open * 0.85f,
          hipR = 0.88f - open * 1.05f,
          kneeR = -1.35f + open * 0.90f,
          footPitchL = -0.30f,
          footPitchR = -0.30f,
        )
      }

      PlayerState.FALLING, PlayerState.DROP_DOWN -> {
        val fallStretch = ((-vy) / 16f).coerceIn(0f, 1f)
        val armSpread = smoothstep(fallStretch * 2.2f)
        StickPose(
          hipY = 0.90f - fallStretch * 0.04f,
          torsoLean = -0.02f + fallStretch * 0.16f,
          upperSpineBend = 0.04f + fallStretch * 0.06f,
          headTilt = 0.12f - fallStretch * 0.12f,
          shoulderL = 1.42f + sin(t * 7f) * 0.10f * armSpread + fallStretch * 0.22f,
          elbowL = 0.46f + fallStretch * 0.18f,
          shoulderR = -0.12f + armSpread * 1.24f - sin(t * 7f) * 0.10f * armSpread + fallStretch * 0.20f,
          elbowR = 0.70f - armSpread * 0.24f + fallStretch * 0.18f,
          hipL = 0.38f + fallStretch * 0.20f,
          kneeL = -0.56f - fallStretch * 0.36f,
          hipR = -0.24f + fallStretch * 0.18f,
          kneeR = -0.42f - fallStretch * 0.30f,
          footPitchL = 0.12f - fallStretch * 0.08f,
          footPitchR = -0.12f + fallStretch * 0.08f,
        )
      }

      PlayerState.PRECISION_LAND -> {
        val p = normP(0.18f)
        val depth = (0.12f + impactIntensity * 0.13f)
        val dip = sin(p * PI_F)
        val hipX = 0.02f * dip
        val hipY = (0.76f - dip * depth).coerceAtLeast(0.51f)
        val stanceHalf = 0.16f + impactIntensity * 0.06f
        val legL = solveLegAnglesForFoot(hipX, hipY, hipX + stanceHalf, FOOT_SOLE_CLEARANCE)
        val legR = solveLegAnglesForFoot(hipX, hipY, hipX - stanceHalf, FOOT_SOLE_CLEARANCE)
        StickPose(
          hipX = hipX,
          hipY = hipY,
          torsoLean = 0.24f + dip * 0.16f * impactIntensity,
          upperSpineBend = 0.12f + dip * 0.08f,
          headTilt = -0.14f,
          shoulderL = -0.35f - dip * 0.25f,
          elbowL = 0.54f,
          shoulderR = -0.22f - dip * 0.20f,
          elbowR = 0.60f,
          hipL = legL.first,
          kneeL = legL.second,
          hipR = legR.first,
          kneeR = legR.second,
          footPitchL = 0f,
          footPitchR = 0f,
          clampFeetToGround = true,
        )
      }

      PlayerState.HARD_RECOVERY -> {
        val p = normP(0.44f)
        val rise = smootherstep(p)
        val dropDepth = (0.50f + (1f - impactIntensity) * 0.05f).coerceAtLeast(0.50f)
        val hipX = 0.04f * (1f - rise)
        val hipY = dropDepth + rise * (0.82f - dropDepth)
        val stanceHalf = 0.24f - rise * 0.04f
        val legL = solveLegAnglesForFoot(hipX, hipY, hipX + stanceHalf, FOOT_SOLE_CLEARANCE)
        val legR = solveLegAnglesForFoot(hipX, hipY, hipX - stanceHalf * 0.9f, FOOT_SOLE_CLEARANCE)
        StickPose(
          hipX = hipX,
          hipY = hipY,
          torsoLean = (0.68f + impactIntensity * 0.14f) * (1f - rise * 0.78f),
          upperSpineBend = 0.30f * (1f - rise * 0.75f),
          headTilt = 0.10f * (1f - rise),
          shoulderL = 1.18f * (1f - rise * 0.72f),
          elbowL = 0.42f + rise * 0.45f,
          shoulderR = 0.98f * (1f - rise * 0.72f),
          elbowR = 0.48f + rise * 0.45f,
          hipL = legL.first,
          kneeL = legL.second,
          hipR = legR.first,
          kneeR = legR.second,
          footPitchL = 0f,
          footPitchR = 0f,
          clampFeetToGround = true,
        )
      }

      PlayerState.FRONT_FLIP -> {
        val p = normP(0.62f)
        // Phase 1 (0..0.14): takeoff tuck whip; Phase 2 (0.14..0.76): tight spin; Phase 3 (0.76..1.0): open for landing
        val tuck =
          when {
            p < 0.14f -> smoothstep(p / 0.14f)
            p < 0.76f -> 1f
            else -> 1f - smoothstep((p - 0.76f) / 0.24f)
          }
        val spinPhase = ((p - 0.06f) / 0.90f).coerceIn(0f, 1f)
        val rot = smootherstep(spinPhase) * TWO_PI
        StickPose(
          hipY = 0.86f,
          torsoLean = 0.04f + tuck * 0.44f,
          upperSpineBend = 0.06f + tuck * 0.38f,
          headTilt = tuck * 0.18f,
          bodyRot = rot,
          shoulderL = 1.35f - tuck * 0.45f,
          elbowL = 0.45f + tuck * 1.15f,
          shoulderR = 1.15f - tuck * 0.35f,
          elbowR = 0.45f + tuck * 1.15f,
          hipL = 0.42f + tuck * 1.02f,
          kneeL = -0.58f - tuck * 1.38f,
          hipR = -0.18f + tuck * 1.52f,
          kneeR = -0.44f - tuck * 1.42f,
          footPitchL = -0.25f * tuck,
          footPitchR = -0.25f * tuck,
        )
      }

      PlayerState.BACK_FLIP -> {
        val p = normP(0.62f)
        val tuck =
          when {
            p < 0.15f -> smoothstep(p / 0.15f)
            p < 0.78f -> 1f
            else -> 1f - smoothstep((p - 0.78f) / 0.22f)
          }
        val spinPhase = ((p - 0.05f) / 0.91f).coerceIn(0f, 1f)
        val rot = -smootherstep(spinPhase) * TWO_PI
        StickPose(
          hipY = 0.88f,
          torsoLean = -0.06f - tuck * 0.34f,
          upperSpineBend = 0.04f - tuck * 0.40f,
          headTilt = -0.22f * tuck,
          bodyRot = rot,
          shoulderL = 1.25f - tuck * 2.15f,
          elbowL = 0.45f + tuck * 0.42f,
          shoulderR = 1.15f - tuck * 2.15f,
          elbowR = 0.45f + tuck * 0.42f,
          hipL = 0.36f + tuck * 0.52f,
          kneeL = -0.55f - tuck * 0.78f,
          hipR = -0.20f + tuck * 0.82f,
          kneeR = -0.42f - tuck * 0.75f,
          footPitchL = -0.25f * tuck,
          footPitchR = -0.25f * tuck,
        )
      }

      PlayerState.SIDE_FLIP -> {
        val p = normP(0.64f)
        val tuck =
          when {
            p < 0.14f -> smoothstep(p / 0.14f)
            p < 0.78f -> 1f
            else -> 1f - smoothstep((p - 0.78f) / 0.22f)
          }
        val spinPhase = ((p - 0.05f) / 0.91f).coerceIn(0f, 1f)
        val rot = smootherstep(spinPhase) * TWO_PI
        val yaw = cos(p * TWO_PI) * 0.90f * tuck
        StickPose(
          hipY = 0.86f,
          torsoLean = 0.06f + tuck * 0.18f,
          upperSpineBend = 0.06f + tuck * 0.22f,
          twistYaw = yaw,
          bodyRot = rot,
          shoulderL = 1.38f,
          elbowL = 0.50f + tuck * 0.65f,
          shoulderR = 1.15f - tuck * 1.75f,
          elbowR = 0.50f + tuck * 0.65f,
          hipL = 0.40f + tuck * 0.88f,
          kneeL = -0.55f - tuck * 1.15f,
          hipR = -0.22f + tuck * 1.05f,
          kneeR = -0.44f - tuck * 1.02f,
        )
      }

      PlayerState.AERIAL_TWIST -> {
        val p = normP(0.58f)
        val open = smoothstep((p - 0.78f) / 0.22f)
        val twistSpin = cos(p * TWO_PI)
        StickPose(
          hipY = 0.90f,
          torsoLean = 0.10f * (1f - open),
          upperSpineBend = -0.06f * (1f - open) + 0.06f * open,
          twistYaw = twistSpin * 0.95f * (1f - open),
          shoulderL = 1.48f - twistSpin * 0.28f * (1f - open),
          elbowL = 1.25f - open * 0.80f,
          shoulderR = 1.38f + twistSpin * 0.28f * (1f - open),
          elbowR = 1.25f - open * 0.80f,
          hipL = 0.88f * (1f - open) + 0.38f * open,
          kneeL = -1.25f * (1f - open) - 0.58f * open,
          hipR = -0.32f,
          kneeR = -0.62f * (1f - open) - 0.44f * open,
        )
      }

      PlayerState.LANDING_ROLL -> {
        val p = normP(0.34f)
        val rot = smootherstep(((p - 0.10f) / 0.78f).coerceIn(0f, 1f)) * TWO_PI
        val standUp = smoothstep((p - 0.76f) / 0.24f)
        StickPose(
          hipY = 0.42f + standUp * 0.42f,
          torsoLean = 0.68f - standUp * 0.45f,
          upperSpineBend = 0.42f - standUp * 0.30f,
          bodyRot = rot,
          shoulderL = 1.10f * (1f - standUp),
          elbowL = 1.55f - standUp * 0.70f,
          shoulderR = 1.00f * (1f - standUp),
          elbowR = 1.55f - standUp * 0.70f,
          hipL = 1.38f - standUp * 0.92f,
          kneeL = -1.90f + standUp * 1.45f,
          hipR = 1.32f - standUp * 1.35f,
          kneeR = -1.85f + standUp * 1.45f,
          clampFeetToGround = p > 0.84f,
        )
      }

      PlayerState.DIVE_ROLL -> {
        val p = normP(0.38f)
        if (p < 0.30f) {
          val dp = smoothstep(p / 0.30f)
          StickPose(
            hipX = 0.12f * dp,
            hipY = 0.76f - dp * 0.26f,
            torsoLean = 0.65f + dp * 0.55f,
            upperSpineBend = 0.18f,
            headTilt = -0.25f,
            shoulderL = 1.65f + dp * 0.25f,
            elbowL = 0.25f,
            shoulderR = 1.55f + dp * 0.25f,
            elbowR = 0.25f,
            hipL = -0.45f - dp * 0.22f,
            kneeL = -0.35f,
            hipR = -0.65f - dp * 0.22f,
            kneeR = -0.42f,
          )
        } else {
          val rollU = (p - 0.30f) / 0.70f
          val standUp = smoothstep((rollU - 0.72f) / 0.28f)
          StickPose(
            hipY = 0.40f + standUp * 0.44f,
            torsoLean = 0.74f - standUp * 0.48f,
            upperSpineBend = 0.44f - standUp * 0.32f,
            bodyRot = smootherstep((rollU / 0.82f).coerceIn(0f, 1f)) * TWO_PI,
            shoulderL = 1.12f * (1f - standUp),
            elbowL = 1.60f - standUp * 0.75f,
            shoulderR = 1.02f * (1f - standUp),
            elbowR = 1.60f - standUp * 0.75f,
            hipL = 1.42f - standUp * 0.95f,
            kneeL = -1.92f + standUp * 1.48f,
            hipR = 1.35f - standUp * 1.42f,
            kneeR = -1.88f + standUp * 1.48f,
            clampFeetToGround = rollU > 0.82f,
          )
        }
      }

      PlayerState.LEDGE_GRAB -> {
        val idleBreath = sin(t * 2.5f) * 0.015f
        StickPose(
          hipY = 0.84f + idleBreath,
          torsoLean = 0.04f,
          upperSpineBend = -0.06f,
          headTilt = -0.24f,
          shoulderL = 2.74f,
          elbowL = 0.28f,
          shoulderR = 2.66f,
          elbowR = 0.34f,
          hipL = 0.16f,
          kneeL = -0.52f,
          hipR = -0.14f,
          kneeR = -0.34f,
        )
      }

      PlayerState.LEDGE_CLIMB -> {
        val p = normP(0.28f)
        val pull = smoothstep(p)
        StickPose(
          hipY = 0.74f + pull * 0.14f,
          torsoLean = 0.56f - pull * 0.32f,
          upperSpineBend = 0.22f - pull * 0.10f,
          headTilt = -0.16f,
          shoulderL = 1.45f - pull * 0.85f,
          elbowL = 1.32f - pull * 0.35f,
          shoulderR = 1.35f - pull * 0.85f,
          elbowR = 1.32f - pull * 0.35f,
          hipL = 1.24f - pull * 0.45f,
          kneeL = -1.65f + pull * 0.80f,
          hipR = 0.28f - pull * 0.25f,
          kneeR = -0.85f + pull * 0.40f,
        )
      }

      PlayerState.CLIMBING -> {
        val phase = if (!climbPhase.isNaN()) climbPhase else t * 9.5f
        val s = sin(phase)
        val c = cos(phase)
        StickPose(
          hipY = 0.88f + abs(c) * 0.025f,
          torsoLean = 0.10f,
          upperSpineBend = 0.05f,
          headTilt = -0.15f,
          shoulderL = 2.25f + s * 0.48f,
          elbowL = 0.85f - s * 0.25f,
          shoulderR = 2.25f - s * 0.48f,
          elbowR = 0.85f + s * 0.25f,
          hipL = 0.58f - s * 0.48f,
          kneeL = -1.05f + s * 0.25f,
          hipR = 0.58f + s * 0.48f,
          kneeR = -1.05f - s * 0.25f,
        )
      }

      PlayerState.CROUCH -> StickPose(
        hipY = 0.54f,
        torsoLean = 0.38f,
        upperSpineBend = 0.22f,
        headTilt = -0.20f,
        shoulderL = 0.48f,
        elbowL = 1.12f,
        shoulderR = -0.16f,
        elbowR = 1.02f,
        hipL = 1.12f,
        kneeL = -1.72f,
        hipR = 0.56f,
        kneeR = -1.42f,
        clampFeetToGround = true,
      )

      PlayerState.CRAWL -> {
        val phase = if (gaitPhase >= 0f) gaitPhase else t * 7.5f
        val s = sin(phase)
        // Contralateral crawling gait: Left arm advances with Right leg, Right arm advances with Left leg
        StickPose(
          hipX = 0.04f,
          hipY = 0.36f + absSin(phase) * 0.02f,
          torsoLean = 1.16f,
          upperSpineBend = 0.16f,
          headTilt = -0.58f,
          twistYaw = s * 0.20f,
          shoulderL = 1.32f + s * 0.38f,
          elbowL = 0.62f - s * 0.16f,
          shoulderR = 1.32f - s * 0.38f,
          elbowR = 0.62f + s * 0.16f,
          hipL = 1.42f - s * 0.28f,
          kneeL = -1.35f,
          hipR = 1.42f + s * 0.28f,
          kneeR = -1.35f,
          clampFeetToGround = true,
        )
      }

      PlayerState.SLIDE -> StickPose(
        hipY = 0.24f,
        torsoLean = -1.02f,
        upperSpineBend = 0.24f,
        headTilt = 0.38f,
        shoulderL = -0.55f,
        elbowL = 0.42f,
        shoulderR = 0.55f,
        elbowR = 0.52f,
        hipL = 1.42f,
        kneeL = -0.08f,
        hipR = 1.32f,
        kneeR = -1.55f,
        footPitchL = 0.28f,
        footPitchR = -0.18f,
        clampFeetToGround = true,
      )

      PlayerState.SLIDE_ATTACK -> StickPose(
        hipY = 0.23f,
        torsoLean = -1.12f,
        upperSpineBend = 0.22f,
        headTilt = 0.40f,
        shoulderL = -0.68f,
        elbowL = 0.40f,
        shoulderR = 0.48f,
        elbowR = 0.55f,
        hipL = 1.56f,
        kneeL = -0.04f,
        hipR = 1.28f,
        kneeR = -1.60f,
        footPitchL = -0.25f,
        footPitchR = -0.18f,
        clampFeetToGround = true,
      )

      PlayerState.VAULT -> {
        val p = normP(0.34f)
        val arch = sin(p * PI_F)
        StickPose(
          hipY = 0.92f + arch * 0.10f,
          torsoLean = 0.52f + arch * 0.36f,
          upperSpineBend = 0.16f,
          headTilt = -0.24f,
          bodyRot = arch * 0.38f,
          shoulderL = 1.42f - p * 0.55f,
          elbowL = 0.24f,
          shoulderR = -0.45f + p * 0.40f,
          elbowR = 0.58f,
          hipL = 1.12f - p * 0.28f + arch * 0.18f,
          kneeL = -1.35f + p * 0.38f - arch * 0.24f,
          hipR = -0.42f + p * 0.72f + arch * 0.26f,
          kneeR = -0.82f - arch * 0.48f,
        )
      }

      PlayerState.VAULT_TWO_HAND -> {
        val p = normP(0.38f)
        val arch = sin(p * PI_F)
        StickPose(
          hipY = 0.96f + arch * 0.14f,
          torsoLean = 0.25f + arch * 0.88f,
          upperSpineBend = 0.24f,
          headTilt = -0.32f,
          shoulderL = 1.35f - p * 0.95f,
          elbowL = 0.18f + arch * 0.18f,
          shoulderR = 1.25f - p * 0.95f,
          elbowR = 0.18f + arch * 0.18f,
          hipL = 0.25f + arch * 1.25f,
          kneeL = -0.45f - arch * 1.25f,
          hipR = 0.15f + arch * 1.15f,
          kneeR = -0.45f - arch * 1.15f,
        )
      }

      PlayerState.WALL_RUN -> {
        val stride = sin(t * 14f)
        val bankYaw = if (wallContactDir != 0) wallContactDir * 0.42f else 0.32f
        StickPose(
          hipY = 0.88f,
          torsoLean = 0.28f,
          upperSpineBend = 0.12f,
          headTilt = -0.14f,
          twistYaw = bankYaw,
          shoulderL = if (wallContactDir <= 0) 1.55f else -0.42f + stride * 0.32f,
          elbowL = 0.48f,
          shoulderR = if (wallContactDir > 0) 1.55f else -0.42f - stride * 0.32f,
          elbowR = 0.48f,
          hipL = 0.86f + stride * 0.38f,
          kneeL = -1.28f - maxOf(0f, stride) * 0.30f,
          hipR = -0.22f - stride * 0.38f,
          kneeR = -0.58f - maxOf(0f, -stride) * 0.30f,
        )
      }

      PlayerState.WALL_JUMP -> {
        val p = normP(0.36f)
        val open = smoothstep(p)
        StickPose(
          hipY = 0.92f,
          torsoLean = 0.32f - open * 0.14f,
          upperSpineBend = -0.06f,
          headTilt = -0.14f,
          twistYaw = 0.34f * (1f - open),
          shoulderL = 1.75f - open * 0.35f,
          elbowL = 0.35f,
          shoulderR = -0.55f + open * 0.65f,
          elbowR = 0.65f,
          hipL = 1.05f - open * 0.35f,
          kneeL = -1.45f + open * 0.55f,
          hipR = -0.68f + open * 0.45f,
          kneeR = -0.22f - open * 0.25f,
        )
      }

      PlayerState.ATTACK_1 -> {
        val p = normP(0.27f)
        // Kinetic chain: Rear guard & coil (0..0.24) -> Snap extension (0.24..0.60) -> Follow-through guard recovery (0.60..1.0)
        val snap =
          when {
            p < 0.24f -> -smoothstep(p / 0.24f) * 0.36f
            p < 0.58f -> -0.36f + smootherstep((p - 0.24f) / 0.34f) * 1.36f
            else -> 1.0f - smoothstep((p - 0.58f) / 0.42f) * 0.74f
          }
        val forward = maxOf(0f, snap)
        when (weapon) {
          WeaponType.SHORT_BLADE -> StickPose(
            hipX = 0.08f * snap,
            hipY = 0.82f - abs(snap) * 0.02f,
            torsoLean = 0.14f + 0.26f * snap,
            upperSpineBend = 0.08f + 0.10f * snap,
            twistYaw = 0.48f * snap,
            shoulderL = 0.36f - forward * 0.45f,
            elbowL = 1.24f,
            shoulderR = 0.28f + 1.35f * snap,
            elbowR = (0.98f - 0.88f * forward).coerceAtLeast(0.08f),
            hipL = 0.52f,
            kneeL = -0.52f,
            hipR = -0.46f,
            kneeR = -0.26f,
            clampFeetToGround = true,
          )
          WeaponType.COMBAT_SWORD -> StickPose(
            hipX = 0.10f * snap,
            hipY = 0.80f,
            torsoLean = 0.10f + 0.28f * snap,
            upperSpineBend = 0.10f + 0.12f * snap,
            twistYaw = 0.55f * snap,
            shoulderL = 0.45f - forward * 0.35f,
            elbowL = 1.05f,
            shoulderR = 2.05f - 1.10f * forward,
            elbowR = (0.48f - 0.35f * forward).coerceAtLeast(0.08f),
            hipL = 0.58f,
            kneeL = -0.56f,
            hipR = -0.48f,
            kneeR = -0.26f,
            clampFeetToGround = true,
          )
          WeaponType.LONG_STAFF -> StickPose(
            hipX = 0.12f * snap,
            hipY = 0.81f,
            torsoLean = 0.16f + 0.24f * snap,
            upperSpineBend = 0.08f,
            twistYaw = 0.38f * snap,
            shoulderL = -0.25f + 0.45f * forward,
            elbowL = (1.35f - 0.40f * forward).coerceAtLeast(0.18f),
            shoulderR = 0.68f + 0.88f * snap,
            elbowR = (0.95f - 0.88f * forward).coerceAtLeast(0.08f),
            hipL = 0.56f,
            kneeL = -0.52f,
            hipR = -0.50f,
            kneeR = -0.24f,
            clampFeetToGround = true,
          )
          WeaponType.ENERGY_WEAPON -> StickPose(
            hipX = 0.09f * snap,
            hipY = 0.82f,
            torsoLean = 0.12f + 0.24f * snap,
            upperSpineBend = 0.10f * snap,
            twistYaw = 0.52f * snap,
            shoulderL = 0.30f - forward * 0.32f,
            elbowL = 1.15f,
            shoulderR = 0.42f + 1.24f * snap,
            elbowR = (0.85f - 0.78f * forward).coerceAtLeast(0.06f),
            hipL = 0.54f,
            kneeL = -0.52f,
            hipR = -0.46f,
            kneeR = -0.24f,
            clampFeetToGround = true,
          )
          WeaponType.UNARMED -> StickPose(
            hipX = 0.08f * snap,
            hipY = 0.83f - abs(snap) * 0.02f,
            torsoLean = 0.10f + 0.24f * snap,
            upperSpineBend = 0.08f + 0.10f * snap,
            twistYaw = 0.44f * snap,
            shoulderL = 0.26f - forward * 0.32f,
            elbowL = 1.26f,
            shoulderR = 0.32f + 1.28f * snap,
            elbowR = (0.94f - 0.88f * forward).coerceAtLeast(0.06f),
            hipL = 0.50f,
            kneeL = -0.50f,
            hipR = -0.44f,
            kneeR = -0.24f,
            clampFeetToGround = true,
          )
        }
      }

      PlayerState.ATTACK_2 -> {
        val p = normP(0.28f)
        val snap =
          when {
            p < 0.22f -> -smoothstep(p / 0.22f) * 0.36f
            p < 0.58f -> -0.36f + smootherstep((p - 0.22f) / 0.36f) * 1.36f
            else -> 1.0f - smoothstep((p - 0.58f) / 0.42f) * 0.74f
          }
        val forward = maxOf(0f, snap)
        val useMainHand = weapon != WeaponType.UNARMED
        StickPose(
          hipX = 0.10f * snap,
          hipY = 0.81f,
          torsoLean = 0.14f + 0.28f * snap,
          upperSpineBend = 0.10f + 0.12f * snap,
          twistYaw = -0.56f * snap,
          shoulderL =
            when (weapon) {
              WeaponType.UNARMED -> 0.30f + 1.34f * snap
              WeaponType.LONG_STAFF -> -0.28f
              else -> 0.20f - 0.45f * forward
            },
          elbowL =
            when (weapon) {
              WeaponType.UNARMED -> (0.92f - 0.86f * forward).coerceAtLeast(0.06f)
              WeaponType.LONG_STAFF -> 1.12f
              else -> 1.08f
            },
          shoulderR = if (useMainHand) (2.05f - 1.45f * forward) else -0.36f,
          elbowR = if (useMainHand) (0.35f - 0.26f * forward).coerceAtLeast(0.08f) else 1.22f,
          hipL = 0.58f,
          kneeL = -0.56f,
          hipR = -0.48f,
          kneeR = -0.22f,
          clampFeetToGround = true,
        )
      }

      PlayerState.ATTACK_3 -> {
        val p = normP(0.38f)
        val chamber = smoothstep((p / 0.26f).coerceIn(0f, 1f))
        val strike = smootherstep(((p - 0.24f) / 0.38f).coerceIn(0f, 1f))
        val recover = smoothstep(((p - 0.64f) / 0.36f).coerceIn(0f, 1f))
        val ext = (strike * (1f - recover)).coerceIn(0f, 1f)
        when (weapon) {
          WeaponType.UNARMED -> {
            // Pivoting high roundhouse kick with supporting planted leg & counter-leaning torso
            StickPose(
              hipX = 0.05f * ext,
              hipY = 0.88f,
              pelvisTilt = 0.18f * ext,
              torsoLean = -0.40f * ext + 0.12f * (1f - ext),
              upperSpineBend = -0.14f * ext,
              twistYaw = cos(p * PI_F) * 0.78f * (1f - recover * 0.75f),
              shoulderL = -0.52f + 0.75f * recover,
              elbowL = 1.05f,
              shoulderR = 0.78f * (1f - recover) + 0.35f * chamber * (1f - recover),
              elbowR = 0.88f + 0.25f * recover,
              hipL = 0.14f,
              kneeL = -0.20f,
              hipR = (0.85f * chamber + 0.92f * ext) * (1f - recover) - 0.20f * recover,
              kneeR = ((-1.65f * chamber + 1.56f * ext) * (1f - recover) - 0.24f * recover).coerceIn(-1.75f, -0.08f),
              footPitchR = -0.42f * ext,
              clampFeetToGround = true,
            )
          }
          WeaponType.LONG_STAFF -> {
            val staffThrust =
              when {
                p < 0.26f -> 0.55f + 1.35f * chamber
                p < 0.64f -> 1.90f - 1.15f * strike
                else -> 0.75f + 0.10f * recover
              }
            StickPose(
              hipX = 0.14f * ext,
              hipY = 0.80f,
              torsoLean = -0.12f * chamber * (1f - recover) + 0.40f * ext,
              upperSpineBend = 0.14f * ext,
              twistYaw = -0.48f * chamber * (1f - recover) + 0.92f * ext,
              shoulderL = -0.20f + 0.40f * chamber * (1f - recover),
              elbowL = 1.05f,
              shoulderR = staffThrust,
              elbowR = 0.14f + 0.65f * recover,
              hipL = 0.64f,
              kneeL = -0.62f,
              hipR = -0.52f,
              kneeR = -0.24f,
              clampFeetToGround = true,
            )
          }
          else -> {
            // Short blade / Sword / Energy weapon sweeping slash finisher
            val bladeSwing =
              when {
                p < 0.26f -> 0.42f + 1.85f * chamber
                p < 0.64f -> 2.27f - 1.55f * strike
                else -> 0.72f - 0.35f * recover
              }
            StickPose(
              hipX = 0.14f * ext,
              hipY = 0.79f,
              torsoLean = -0.15f * chamber * (1f - recover) + 0.48f * ext,
              upperSpineBend = 0.16f * ext,
              twistYaw = -0.68f * chamber * (1f - recover) + 1.25f * ext,
              shoulderL = 0.40f + 0.45f * chamber * (1f - recover),
              elbowL = 0.95f,
              shoulderR = bladeSwing,
              elbowR = 0.18f + 0.62f * recover,
              hipL = 0.68f,
              kneeL = -0.68f,
              hipR = -0.54f,
              kneeR = -0.22f,
              clampFeetToGround = true,
            )
          }
        }
      }

      PlayerState.HEAVY_ATTACK -> {
        val p = normP(0.45f)
        val windUp = smoothstep((p / 0.30f).coerceIn(0f, 1f))
        val cleave = smootherstep(((p - 0.28f) / 0.32f).coerceIn(0f, 1f))
        val recover = smoothstep(((p - 0.62f) / 0.38f).coerceIn(0f, 1f))
        val swing =
          when {
            p < 0.28f -> 0.45f + windUp * 2.15f
            p < 0.62f -> 2.60f - cleave * 2.25f
            else -> 0.35f - recover * 0.12f
          }
        val lean =
          when {
            p < 0.28f -> -0.28f * windUp
            p < 0.62f -> -0.28f + cleave * 0.82f
            else -> 0.54f - recover * 0.42f
          }
        when (weapon) {
          WeaponType.UNARMED -> {
            // Explosive spinning heavy side kick
            StickPose(
              hipX = if (p < 0.28f) -0.05f * windUp else 0.12f * (1f - recover * 0.5f),
              hipY = 0.86f,
              torsoLean = lean * 0.85f,
              upperSpineBend = -0.10f,
              twistYaw = 0.82f * sin(p * PI_F),
              shoulderL = 0.95f * windUp - 0.55f * cleave,
              elbowL = 0.90f,
              shoulderR = -0.35f + 1.25f * cleave,
              elbowR = 0.85f,
              hipL = 0.22f,
              kneeL = -0.28f,
              hipR = 0.95f * windUp + 0.72f * cleave - 1.35f * recover,
              kneeR = (-1.55f * windUp + 1.46f * cleave - 0.25f * recover).coerceIn(-1.7f, -0.06f),
              footPitchR = -0.35f * cleave,
              clampFeetToGround = true,
            )
          }
          WeaponType.LONG_STAFF -> {
            val staffSwing =
              when {
                p < 0.28f -> 0.75f + windUp * 1.70f
                p < 0.62f -> 2.45f - cleave * 1.90f
                else -> 0.55f + recover * 0.22f
              }
            StickPose(
              hipX = if (p < 0.28f) -0.07f * windUp else 0.13f * (1f - recover * 0.5f),
              hipY = 0.80f,
              torsoLean = lean,
              upperSpineBend = if (p < 0.28f) -0.16f else 0.24f * (1f - recover * 0.5f),
              twistYaw = -0.38f * windUp + 0.75f * cleave * (1f - recover * 0.7f),
              shoulderL = -0.15f + 0.35f * windUp * (1f - recover),
              elbowL = 1.15f,
              shoulderR = staffSwing,
              elbowR = 0.14f + recover * 0.65f,
              hipL = 0.64f,
              kneeL = -0.66f,
              hipR = -0.50f,
              kneeR = -0.24f,
              clampFeetToGround = true,
            )
          }
          else -> {
            StickPose(
              hipX = if (p < 0.28f) -0.07f * windUp else 0.13f * (1f - recover * 0.5f),
              hipY = 0.80f,
              torsoLean = lean,
              upperSpineBend = if (p < 0.28f) -0.16f else 0.24f * (1f - recover * 0.5f),
              twistYaw = -0.38f * windUp + 0.75f * cleave * (1f - recover * 0.7f),
              shoulderL = swing + 0.22f,
              elbowL = 0.22f + recover * 0.58f,
              shoulderR = swing,
              elbowR = 0.16f + recover * 0.58f,
              hipL = 0.64f,
              kneeL = -0.66f,
              hipR = -0.50f,
              kneeR = -0.24f,
              clampFeetToGround = true,
            )
          }
        }
      }

      PlayerState.ENERGY_SHOT -> {
        val p = normP(0.24f)
        val recoil = sin(p * PI_F)
        StickPose(
          hipY = 0.85f,
          torsoLean = 0.10f - recoil * 0.12f,
          twistYaw = 0.32f,
          shoulderL = -0.25f,
          elbowL = 0.82f,
          shoulderR = 1.56f + recoil * 0.16f,
          elbowR = 0.06f,
          hipL = 0.38f,
          kneeL = -0.38f,
          hipR = -0.35f,
          kneeR = -0.25f,
          clampFeetToGround = true,
        )
      }

      PlayerState.THROW_GRENADE -> {
        val p = normP(0.24f)
        val arc = sin(p * PI_F)
        StickPose(
          hipY = 0.85f,
          torsoLean = 0.12f + 0.24f * arc,
          upperSpineBend = 0.12f * arc,
          shoulderL = -0.40f,
          elbowL = 0.70f,
          shoulderR = 2.15f - p * 0.85f,
          elbowR = 0.15f + p * 0.35f,
          hipL = 0.45f,
          kneeL = -0.45f,
          hipR = -0.42f,
          kneeR = -0.25f,
          clampFeetToGround = true,
        )
      }

      PlayerState.AIR_KICK -> {
        val p = normP(0.34f)
        val snap = sin(p * PI_F)
        StickPose(
          hipY = 0.92f,
          torsoLean = -0.15f - 0.36f * snap,
          upperSpineBend = -0.12f * snap,
          shoulderL = -0.58f,
          elbowL = 0.62f,
          shoulderR = 0.88f,
          elbowR = 0.52f,
          hipL = 0.55f,
          kneeL = -1.35f,
          hipR = 0.45f + 1.15f * snap,
          kneeR = -0.85f + 0.78f * snap,
          footPitchR = -0.38f * snap,
        )
      }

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
        headTilt = -0.22f,
        shoulderL = -0.68f,
        elbowL = 0.38f,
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
        headTilt = 0.22f,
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
        hipY = 0.88f,
        torsoLean = -0.04f,
        upperSpineBend = -0.08f,
        shoulderL = 2.42f,
        elbowL = 0.25f,
        shoulderR = -0.30f,
        elbowR = 0.60f,
        hipL = 0.22f,
        kneeL = -0.24f,
        hipR = -0.22f,
        kneeR = -0.24f,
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
    val p = if (e.stateDuration > 0.0001f) (1f - (e.stateTimer / e.stateDuration)).coerceIn(0f, 1f) else (t * 2f).coerceIn(0f, 1f)
    return when (e.aiState) {
      EnemyAIState.DEFEATED -> StickPose(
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
      EnemyAIState.KNOCKDOWN -> {
        if (!e.grounded) {
          StickPose(
            hipY = 0.62f,
            torsoLean = -0.92f,
            upperSpineBend = -0.16f,
            shoulderL = -0.65f,
            elbowL = 0.45f,
            shoulderR = 0.42f,
            elbowR = 0.40f,
            hipL = 0.95f,
            kneeL = -0.45f,
            hipR = 0.65f,
            kneeR = -0.55f,
            clampFeetToGround = false,
          )
        } else {
          StickPose(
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
        }
      }
      EnemyAIState.GET_UP -> {
        val rise = smoothstep(p)
        StickPose(
          hipY = 0.24f + rise * 0.58f,
          torsoLean = -0.95f * (1f - rise) + 0.25f * rise,
          upperSpineBend = 0.24f * (1f - rise),
          shoulderL = -0.45f + rise * 0.85f,
          elbowL = 0.65f + rise * 0.45f,
          shoulderR = -0.25f + rise * 0.65f,
          elbowR = 0.55f + rise * 0.50f,
          hipL = 1.25f - rise * 0.90f,
          kneeL = -1.35f + rise * 0.95f,
          hipR = 0.85f - rise * 1.05f,
          kneeR = -1.20f + rise * 0.85f,
          clampFeetToGround = true,
        )
      }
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
        hipY = 0.86f,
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
      EnemyAIState.BLOCK, EnemyAIState.PARRY -> StickPose(
        hipY = 0.80f,
        torsoLean = -0.05f,
        upperSpineBend = 0.12f,
        twistYaw = 0.26f,
        shoulderL = 1.12f,
        elbowL = 1.48f,
        shoulderR = 1.02f,
        elbowR = 1.56f,
        hipL = 0.38f,
        kneeL = -0.48f,
        hipR = -0.36f,
        kneeR = -0.36f,
        clampFeetToGround = true,
      )
      EnemyAIState.ATTACK_WINDUP, EnemyAIState.BOSS_SLAM_WINDUP -> {
        val wind = smoothstep(p)
        if (e.type.isRanged) {
          StickPose(
            hipY = 0.84f,
            torsoLean = 0.08f,
            upperSpineBend = 0.06f,
            twistYaw = 0.22f,
            shoulderL = 0.68f + 0.35f * wind,
            elbowL = 0.92f - 0.18f * wind,
            shoulderR = 0.85f + 0.62f * wind,
            elbowR = 0.72f - 0.56f * wind,
            hipL = 0.36f,
            kneeL = -0.36f,
            hipR = -0.34f,
            kneeR = -0.24f,
            clampFeetToGround = true,
          )
        } else {
          StickPose(
            hipX = -0.06f * wind,
            hipY = 0.83f,
            torsoLean = -0.34f * wind,
            upperSpineBend = -0.14f * wind,
            twistYaw = -0.42f * wind,
            shoulderL = -0.45f,
            elbowL = 0.78f,
            shoulderR = 0.65f + 1.85f * wind,
            elbowR = 0.80f - 0.50f * wind,
            hipL = 0.45f,
            kneeL = -0.52f,
            hipR = -0.42f,
            kneeR = -0.32f,
            clampFeetToGround = true,
          )
        }
      }
      EnemyAIState.ATTACK_ACTIVE -> {
        val snap = smoothstep(p)
        if (e.type.isRanged) {
          val recoil = sin(p * PI_F) * 0.14f
          StickPose(
            hipY = 0.84f,
            torsoLean = 0.08f - recoil,
            upperSpineBend = 0.05f,
            twistYaw = 0.24f,
            shoulderL = 1.02f,
            elbowL = 0.74f,
            shoulderR = 1.48f + recoil,
            elbowR = 0.14f,
            hipL = 0.36f,
            kneeL = -0.36f,
            hipR = -0.34f,
            kneeR = -0.24f,
            clampFeetToGround = true,
          )
        } else {
          StickPose(
            hipX = 0.10f * snap,
            hipY = 0.82f,
            torsoLean = 0.18f + 0.30f * snap,
            upperSpineBend = 0.14f,
            twistYaw = 0.56f * snap,
            shoulderL = 0.18f - 0.35f * snap,
            elbowL = 1.05f,
            shoulderR = 2.10f - 0.58f * snap,
            elbowR = (0.36f - 0.30f * snap).coerceAtLeast(0.06f),
            hipL = 0.60f,
            kneeL = -0.58f,
            hipR = -0.48f,
            kneeR = -0.22f,
            clampFeetToGround = true,
          )
        }
      }
      EnemyAIState.ATTACK_RECOVERY -> {
        val rec = smoothstep(p)
        if (e.type.isRanged) {
          StickPose(
            hipY = 0.85f,
            torsoLean = 0.06f,
            shoulderL = 0.85f - 0.45f * rec,
            elbowL = 0.82f + 0.22f * rec,
            shoulderR = 1.44f - 0.85f * rec,
            elbowR = 0.18f + 0.68f * rec,
            hipL = 0.30f,
            kneeL = -0.32f,
            hipR = -0.28f,
            kneeR = -0.24f,
            clampFeetToGround = true,
          )
        } else {
          StickPose(
            hipX = 0.08f * (1f - rec),
            hipY = 0.82f,
            torsoLean = 0.38f * (1f - rec * 0.75f),
            upperSpineBend = 0.12f * (1f - rec * 0.7f),
            twistYaw = 0.32f * (1f - rec),
            shoulderL = 0.30f,
            elbowL = 1.15f,
            shoulderR = 1.35f - rec * 1.10f,
            elbowR = 0.16f + rec * 0.92f,
            hipL = 0.48f - rec * 0.20f,
            kneeL = -0.48f,
            hipR = -0.42f + rec * 0.18f,
            kneeR = -0.26f,
            clampFeetToGround = true,
          )
        }
      }
      EnemyAIState.CHASE, EnemyAIState.APPROACH, EnemyAIState.PATROL, EnemyAIState.INVESTIGATE, EnemyAIState.STRAFE, EnemyAIState.FLANK, EnemyAIState.RETREAT -> {
        val speedAbs = abs(e.vx)
        val isCombatFootwork = e.aiState in enemyCombatFootworkStates
        val speedNorm = (speedAbs / 5.0f).coerceIn(0.22f, 1.0f)
        val freq = if (e.aiState == EnemyAIState.CHASE || e.aiState == EnemyAIState.FLANK) 9.8f else if (isCombatFootwork) 7.4f else 5.5f
        val phase = t * freq
        val s = sin(phase) * speedNorm
        val c = cos(phase) * speedNorm
        StickPose(
          hipY = 0.835f + absSin(phase) * (0.03f * speedNorm),
          torsoLean = if (e.aiState == EnemyAIState.RETREAT) -0.06f else if (e.aiState == EnemyAIState.CHASE) 0.24f else 0.10f,
          upperSpineBend = 0.08f,
          twistYaw = s * 0.16f,
          shoulderL = if (isCombatFootwork) 0.75f + s * 0.22f else -s * 0.65f,
          elbowL = if (isCombatFootwork) 1.25f else 0.92f + c * 0.18f,
          shoulderR = if (isCombatFootwork) 0.55f - s * 0.22f else s * 0.65f,
          elbowR = if (isCombatFootwork) 1.28f else 0.92f - c * 0.18f,
          hipL = s * 0.65f + 0.05f,
          kneeL = -0.28f - maxOf(0f, -c) * 0.75f,
          hipR = -s * 0.65f + 0.05f,
          kneeR = -0.28f - maxOf(0f, c) * 0.75f,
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
      EnemyAIState.IDLE, EnemyAIState.ALERT -> {
        val breathe = sin(t * 2.2f)
        StickPose(
          hipY = 0.855f + breathe * 0.01f,
          torsoLean = 0.08f,
          upperSpineBend = 0.04f + breathe * 0.02f,
          headTilt = -0.04f,
          shoulderL = 0.36f + breathe * 0.02f,
          elbowL = 1.05f,
          shoulderR = -0.18f - breathe * 0.02f,
          elbowR = 1.08f,
          hipL = 0.22f,
          kneeL = -0.25f,
          hipR = -0.20f,
          kneeR = -0.24f,
          clampFeetToGround = true,
        )
      }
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
    textureLibrary: GameTextureLibrary? = null,
  ) {
    val dir = if (facingRight) 1f else -1f
    val rot = pose.bodyRot * dir
    val depthYaw = pose.twistYaw.coerceIn(-1f, 1f)
    val shoulderSpan = 0.075f * (1f - abs(depthYaw) * 0.62f)
    val hipSocketSpan = 0.036f * (1f - abs(depthYaw) * 0.55f)

    // 1. Hierarchical Spine: Pelvis -> Lumbar -> Chest -> Neck -> Head
    val midSpineX = pose.hipX + sin(pose.torsoLean) * TORSO_LOWER_LEN
    val midSpineY = pose.hipY + cos(pose.torsoLean) * TORSO_LOWER_LEN
    val upperAngle = pose.torsoLean + pose.upperSpineBend
    val chestX = midSpineX + sin(upperAngle) * TORSO_UPPER_LEN
    val chestY = midSpineY + cos(upperAngle) * TORSO_UPPER_LEN

    val neckAngle = upperAngle * 0.76f + pose.headTilt * 0.6f
    val neckX = chestX + sin(neckAngle) * NECK_LEN
    val neckY = chestY + cos(neckAngle) * NECK_LEN
    val headAngle = upperAngle * 0.68f + pose.headTilt
    val headX = neckX + sin(headAngle) * HEAD_OFFSET
    val headY = neckY + cos(headAngle) * HEAD_OFFSET

    // Clavicle sockets offset across chest perpendicular axis & Z-twist
    val chestPerpX = cos(upperAngle)
    val chestPerpY = -sin(upperAngle)
    val shoulderSocketLX = chestX - chestPerpX * shoulderSpan - sin(depthYaw * 0.5f) * 0.02f
    val shoulderSocketLY = chestY - chestPerpY * shoulderSpan
    val shoulderSocketRX = chestX + chestPerpX * shoulderSpan + sin(depthYaw * 0.5f) * 0.02f
    val shoulderSocketRY = chestY + chestPerpY * shoulderSpan

    // Hip sockets offset across pelvis tilt
    val hipSocketLX = pose.hipX - cos(pose.pelvisTilt) * hipSocketSpan
    val hipSocketLY = pose.hipY + sin(pose.pelvisTilt) * hipSocketSpan
    val hipSocketRX = pose.hipX + cos(pose.pelvisTilt) * hipSocketSpan
    val hipSocketRY = pose.hipY - sin(pose.pelvisTilt) * hipSocketSpan

    // 2. Forward Kinematics for Legs (Pelvis -> Thigh -> Knee -> Shin -> Ankle)
    val thighAngleL = pose.hipL + pose.pelvisTilt * 0.25f
    var kneeLX = hipSocketLX + sin(thighAngleL) * THIGH_LEN
    var kneeLY = hipSocketLY - cos(thighAngleL) * THIGH_LEN
    val shinAngleL = thighAngleL + pose.kneeL
    var ankleLX = kneeLX + sin(shinAngleL) * SHIN_LEN
    var ankleLY = kneeLY - cos(shinAngleL) * SHIN_LEN

    val thighAngleR = pose.hipR - pose.pelvisTilt * 0.25f
    var kneeRX = hipSocketRX + sin(thighAngleR) * THIGH_LEN
    var kneeRY = hipSocketRY - cos(thighAngleR) * THIGH_LEN
    val shinAngleR = thighAngleR + pose.kneeR
    var ankleRX = kneeRX + sin(shinAngleR) * SHIN_LEN
    var ankleRY = kneeRY - cos(shinAngleR) * SHIN_LEN

    // 3. Ground Plane Foot Planting & 2-Bone IK Clamping (prevents floor clipping & hovering)
    var verticalGroundShift = 0f
    val isUpright = abs(StickPose.wrapAngle(rot)) < 0.22f
    if (pose.clampFeetToGround && isUpright) {
      val lowestAnkleY = minOf(ankleLY, ankleRY)
      if (pose.hipY >= 0.50f) {
        if (lowestAnkleY < FOOT_SOLE_CLEARANCE) {
          verticalGroundShift = (FOOT_SOLE_CLEARANCE - lowestAnkleY).coerceAtMost(0.10f)
        } else if (!pose.allowFlightClearance && lowestAnkleY > FOOT_SOLE_CLEARANCE + 0.025f) {
          verticalGroundShift = -(lowestAnkleY - FOOT_SOLE_CLEARANCE).coerceAtMost(0.08f)
        }
      }
      if (ankleLY + verticalGroundShift < FOOT_SOLE_CLEARANCE) {
        val solved = solveTwoBoneIK(hipSocketLX, hipSocketLY, ankleLX, FOOT_SOLE_CLEARANCE - verticalGroundShift, THIGH_LEN, SHIN_LEN, bendDir = 1f)
        kneeLX = solved.first.first
        kneeLY = solved.first.second
        ankleLX = solved.second.first
        ankleLY = solved.second.second
      }
      if (ankleRY + verticalGroundShift < FOOT_SOLE_CLEARANCE) {
        val solved = solveTwoBoneIK(hipSocketRX, hipSocketRY, ankleRX, FOOT_SOLE_CLEARANCE - verticalGroundShift, THIGH_LEN, SHIN_LEN, bendDir = 1f)
        kneeRX = solved.first.first
        kneeRY = solved.first.second
        ankleRX = solved.second.first
        ankleRY = solved.second.second
      }
    }

    // Rotate flips around Center of Mass (chest/pelvis midpoint) instead of waist edge so flips stay compact
    val comPivotY = pose.hipY + 0.22f * abs(sin(rot * 0.5f))
    val cosRot = cos(rot)
    val sinRot = sin(rot)
    fun localToWorld(lx: Float, ly: Float, lz: Float = 0f): Offset {
      val ay = ly + verticalGroundShift
      val dx = lx - pose.hipX
      val dy = ay - comPivotY
      val rx = dx * cosRot + dy * sinRot + pose.hipX
      val ry = -dx * sinRot + dy * cosRot + comPivotY
      return project(worldX + rx * dir * scale, worldY + ry * scale, lz)
    }

    // 4. Anatomical Feet (Heel -> Ankle -> Toe) respecting floor contact
    fun computeFootEndpoints(ax: Float, ay: Float, shinAng: Float, pitchHint: Float): Triple<Pair<Float, Float>, Pair<Float, Float>, Float> {
      val groundAnkleY = ay + verticalGroundShift
      val pitch =
        if (pose.clampFeetToGround && isUpright && groundAnkleY <= FOOT_SOLE_CLEARANCE + 0.03f) {
          pitchHint.coerceIn(-0.10f, 0.22f)
        } else {
          // Airborne / kicking: follow shin continuation subtly plus explicit pitchHint
          (pitchHint + (shinAng * 0.28f)).coerceIn(-0.95f, 0.55f)
        }
      val toeX = ax + cos(pitch) * FOOT_LEN
      val toeY = (ay + sin(pitch) * FOOT_LEN).let { ty ->
        if (pose.clampFeetToGround && isUpright && ty + verticalGroundShift < FOOT_SOLE_CLEARANCE * 0.65f) {
          FOOT_SOLE_CLEARANCE * 0.65f - verticalGroundShift
        } else {
          ty
        }
      }
      val heelX = ax - cos(pitch) * HEEL_LEN
      val heelY = (ay - sin(pitch) * HEEL_LEN).let { hy ->
        if (pose.clampFeetToGround && isUpright && hy + verticalGroundShift < FOOT_SOLE_CLEARANCE * 0.65f) {
          FOOT_SOLE_CLEARANCE * 0.65f - verticalGroundShift
        } else {
          hy
        }
      }
      return Triple(heelX to heelY, toeX to toeY, pitch)
    }

    val footGeomL = computeFootEndpoints(ankleLX, ankleLY, shinAngleL, pose.footPitchL)
    val footGeomR = computeFootEndpoints(ankleRX, ankleRY, shinAngleR, pose.footPitchR)

    val backZ = 0.14f + depthYaw * 0.09f
    val frontZ = -0.14f - depthYaw * 0.09f

    // 5. Hierarchical Parent-Relative Arms (ShoulderSocket -> UpperArm -> Elbow -> Forearm -> Hand)
    val armBaseAngle = upperAngle * 0.72f
    val upperArmAngL = armBaseAngle + pose.shoulderL
    val elbowLX = shoulderSocketLX + sin(upperArmAngL) * UPPER_ARM_LEN
    val elbowLY = shoulderSocketLY - cos(upperArmAngL) * UPPER_ARM_LEN
    val forearmAngL = upperArmAngL + pose.elbowL
    val handLX = elbowLX + sin(forearmAngL) * LOWER_ARM_LEN
    val handLY = elbowLY - cos(forearmAngL) * LOWER_ARM_LEN

    val upperArmAngR = armBaseAngle + pose.shoulderR
    val elbowRX = shoulderSocketRX + sin(upperArmAngR) * UPPER_ARM_LEN
    val elbowRY = shoulderSocketRY - cos(upperArmAngR) * UPPER_ARM_LEN
    val forearmAngR = upperArmAngR + pose.elbowR
    val handRX = elbowRX + sin(forearmAngR) * LOWER_ARM_LEN
    val handRY = elbowRY - cos(forearmAngR) * LOWER_ARM_LEN

    // Project all skeleton nodes cleanly in Z-sorted order
    val hip = localToWorld(pose.hipX, pose.hipY, 0f)
    val midSpine = localToWorld(midSpineX, midSpineY, 0f)
    val chest = localToWorld(chestX, chestY, 0f)
    val neck = localToWorld(neckX, neckY, 0f)
    val head = localToWorld(headX, headY, 0f)

    val shoulderSocketL = localToWorld(shoulderSocketLX, shoulderSocketLY, backZ * 0.7f)
    val elbowL = localToWorld(elbowLX, elbowLY, backZ)
    val handL = localToWorld(handLX, handLY, backZ)

    val shoulderSocketR = localToWorld(shoulderSocketRX, shoulderSocketRY, frontZ * 0.7f)
    val elbowR = localToWorld(elbowRX, elbowRY, frontZ)
    val handR = localToWorld(handRX, handRY, frontZ)

    val hipLPos = localToWorld(hipSocketLX, hipSocketLY, 0.10f)
    val kneeL = localToWorld(kneeLX, kneeLY, 0.12f)
    val ankleL = localToWorld(ankleLX, ankleLY, 0.12f)
    val heelL = localToWorld(footGeomL.first.first, footGeomL.first.second, 0.12f)
    val toeL = localToWorld(footGeomL.second.first, footGeomL.second.second, 0.12f)

    val hipRPos = localToWorld(hipSocketRX, hipSocketRY, -0.10f)
    val kneeR = localToWorld(kneeRX, kneeRY, -0.12f)
    val ankleR = localToWorld(ankleRX, ankleRY, -0.12f)
    val heelR = localToWorld(footGeomR.first.first, footGeomR.first.second, -0.12f)
    val toeR = localToWorld(footGeomR.second.first, footGeomR.second.second, -0.12f)

    val strokeCore = (0.118f * scale * pixelsPerMeter).coerceAtLeast(3.5f)
    val strokeRim = strokeCore * 1.30f
    val headR = (0.138f * scale * pixelsPerMeter).coerceAtLeast(5.0f)

    val backRim = rimColor.copy(alpha = alpha * 0.45f)
    val frontRim = rimColor.copy(alpha = alpha)
    val bodyCore = coreColor.copy(alpha = alpha)
    val backCore = Color(0xFF0A0E17).copy(alpha = alpha)

    with(scope) {
      // Back limbs (recessed in Z) — rim pass
      drawLine(backRim, shoulderSocketL, elbowL, strokeWidth = strokeRim * 0.94f, cap = StrokeCap.Round)
      drawLine(backRim, elbowL, handL, strokeWidth = strokeRim * 0.86f, cap = StrokeCap.Round)
      drawLine(backRim, hipLPos, kneeL, strokeWidth = strokeRim * 1.04f, cap = StrokeCap.Round)
      drawLine(backRim, kneeL, ankleL, strokeWidth = strokeRim * 0.90f, cap = StrokeCap.Round)
      drawLine(backRim, heelL, toeL, strokeWidth = strokeRim * 0.78f, cap = StrokeCap.Round)

      // Spine (pelvis -> lumbar -> chest -> neck) & clavicle bar — rim pass
      drawLine(frontRim, hip, midSpine, strokeWidth = strokeRim * 1.15f, cap = StrokeCap.Round)
      drawLine(frontRim, midSpine, chest, strokeWidth = strokeRim * 1.32f, cap = StrokeCap.Round)
      drawLine(frontRim, chest, neck, strokeWidth = strokeRim * 0.72f, cap = StrokeCap.Round)
      drawLine(frontRim, shoulderSocketL, shoulderSocketR, strokeWidth = strokeRim * 1.05f, cap = StrokeCap.Round)

      // Front limbs — rim pass
      drawLine(frontRim, hipRPos, kneeR, strokeWidth = strokeRim * 1.08f, cap = StrokeCap.Round)
      drawLine(frontRim, kneeR, ankleR, strokeWidth = strokeRim * 0.92f, cap = StrokeCap.Round)
      drawLine(frontRim, heelR, toeR, strokeWidth = strokeRim * 0.80f, cap = StrokeCap.Round)
      drawLine(frontRim, shoulderSocketR, elbowR, strokeWidth = strokeRim * 0.96f, cap = StrokeCap.Round)
      drawLine(frontRim, elbowR, handR, strokeWidth = strokeRim * 0.88f, cap = StrokeCap.Round)
      drawCircle(frontRim, radius = headR * 1.14f, center = head)

      // Back limbs — dark matte core
      drawLine(backCore, shoulderSocketL, elbowL, strokeWidth = strokeCore * 0.94f, cap = StrokeCap.Round)
      drawLine(backCore, elbowL, handL, strokeWidth = strokeCore * 0.84f, cap = StrokeCap.Round)
      drawLine(backCore, hipLPos, kneeL, strokeWidth = strokeCore * 1.02f, cap = StrokeCap.Round)
      drawLine(backCore, kneeL, ankleL, strokeWidth = strokeCore * 0.86f, cap = StrokeCap.Round)
      drawLine(backCore, heelL, toeL, strokeWidth = strokeCore * 0.74f, cap = StrokeCap.Round)

      // Spine & Front limbs — dark matte core
      drawLine(bodyCore, hip, midSpine, strokeWidth = strokeCore * 1.15f, cap = StrokeCap.Round)
      drawLine(bodyCore, midSpine, chest, strokeWidth = strokeCore * 1.30f, cap = StrokeCap.Round)
      drawLine(bodyCore, chest, neck, strokeWidth = strokeCore * 0.70f, cap = StrokeCap.Round)
      drawLine(bodyCore, shoulderSocketL, shoulderSocketR, strokeWidth = strokeCore * 1.02f, cap = StrokeCap.Round)
      drawLine(bodyCore, hipRPos, kneeR, strokeWidth = strokeCore * 1.04f, cap = StrokeCap.Round)
      drawLine(bodyCore, kneeR, ankleR, strokeWidth = strokeCore * 0.86f, cap = StrokeCap.Round)
      drawLine(bodyCore, heelR, toeR, strokeWidth = strokeCore * 0.76f, cap = StrokeCap.Round)
      drawLine(bodyCore, shoulderSocketR, elbowR, strokeWidth = strokeCore * 0.96f, cap = StrokeCap.Round)
      drawLine(bodyCore, elbowR, handR, strokeWidth = strokeCore * 0.84f, cap = StrokeCap.Round)
      drawCircle(bodyCore, radius = headR, center = head)

      // Flowing tactical scarf ribbon anchored at neck base
      if (drawScarf && alpha > 0.4f) {
        val trailDir = if (abs(velX) > 0.6f) (if (velX > 0f) -1f else 1f) else -dir
        val wave = sin(timeSec * 11f) * (0.075f * pixelsPerMeter)
        val mid = Offset(
          neck.x + trailDir * (0.15f + abs(velX) * 0.017f) * pixelsPerMeter,
          neck.y + 0.045f * pixelsPerMeter + wave * 0.5f,
        )
        val tip = Offset(mid.x + trailDir * (0.17f * pixelsPerMeter), mid.y + 0.06f * pixelsPerMeter + wave)
        reusableScarfPath.reset()
        reusableScarfPath.moveTo(neck.x, neck.y)
        reusableScarfPath.quadraticTo(mid.x, mid.y, tip.x, tip.y)
        drawPath(
          reusableScarfPath,
          color = rimColor.copy(alpha = alpha * 0.78f),
          style = Stroke(width = (0.042f * pixelsPerMeter).coerceAtLeast(3.0f), cap = StrokeCap.Round),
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

      // Weapon anchored directly to front hand joint (with two-hand staff alignment)
      if (weapon != WeaponType.UNARMED && alpha > 0.5f) {
        val ax: Float
        val ay: Float
        if (weapon == WeaponType.LONG_STAFF) {
          ax = handR.x - handL.x
          ay = handR.y - handL.y
        } else {
          ax = handR.x - elbowR.x
          ay = handR.y - elbowR.y
        }
        val len = hypot(ax, ay).coerceAtLeast(1f)
        val ux = ax / len
        val uy = ay / len
        val wLenPx =
          when (weapon) {
            WeaponType.SHORT_BLADE -> 0.54f * pixelsPerMeter
            WeaponType.LONG_STAFF -> 1.42f * pixelsPerMeter
            WeaponType.COMBAT_SWORD -> 0.96f * pixelsPerMeter
            WeaponType.ENERGY_WEAPON -> 0.92f * pixelsPerMeter
            WeaponType.UNARMED -> 0f
          }
        val wColor = Color(weapon.trailHex)
        val tip = Offset(handR.x + ux * wLenPx * (if (weapon == WeaponType.LONG_STAFF) 0.55f else 1f), handR.y + uy * wLenPx * (if (weapon == WeaponType.LONG_STAFF) 0.55f else 1f))
        val butt =
          if (weapon == WeaponType.LONG_STAFF) {
            Offset(handR.x - ux * wLenPx * 0.50f, handR.y - uy * wLenPx * 0.50f)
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
          // Metallic edge highlight and compact crossguard add readable weapon material
          // without changing the hand anchor, blade length, or combat hitbox geometry.
          if (weapon != WeaponType.LONG_STAFF) {
            val nx = -uy
            val ny = ux
            val edgeStart = Offset(butt.x + nx * 1.8f, butt.y + ny * 1.8f)
            val edgeEnd = Offset(tip.x + nx * 1.8f, tip.y + ny * 1.8f)
            drawLine(
              Color(0xFFDCE6F2).copy(alpha = if (weapon == WeaponType.ENERGY_WEAPON) 0.72f else 0.58f),
              edgeStart,
              edgeEnd,
              strokeWidth = (0.012f * pixelsPerMeter).coerceAtLeast(1.1f),
              cap = StrokeCap.Round,
            )
            val guardHalf = (0.075f * pixelsPerMeter).coerceIn(3f, 10f)
            val guardCenter = Offset(butt.x + ux * (0.10f * pixelsPerMeter), butt.y + uy * (0.10f * pixelsPerMeter))
            drawLine(
              Color(0xFF94A3B8),
              Offset(guardCenter.x - nx * guardHalf, guardCenter.y - ny * guardHalf),
              Offset(guardCenter.x + nx * guardHalf, guardCenter.y + ny * guardHalf),
              strokeWidth = (0.025f * pixelsPerMeter).coerceAtLeast(2f),
              cap = StrokeCap.Round,
            )
          }
        }
        // Material maps give each weapon a readable blade, grip, guard and staff surface.
        val material = textureLibrary?.weaponTexture(weapon)
        val nx = -uy
        val ny = ux
        if (weapon == WeaponType.LONG_STAFF) {
          val radius = (0.042f * pixelsPerMeter).coerceIn(2.6f, 7f)
          weaponShaftPath.reset()
          weaponShaftPath.moveTo(butt.x + nx * radius, butt.y + ny * radius)
          weaponShaftPath.lineTo(tip.x + nx * radius, tip.y + ny * radius)
          weaponShaftPath.lineTo(tip.x - nx * radius, tip.y - ny * radius)
          weaponShaftPath.lineTo(butt.x - nx * radius, butt.y - ny * radius)
          weaponShaftPath.close()
          drawPath(weaponShaftPath, color = Color(0xFF101821))
          if (material != null) {
            val bounds = Rect(minOf(butt.x,tip.x)-radius, minOf(butt.y,tip.y)-radius, maxOf(butt.x,tip.x)+radius, maxOf(butt.y,tip.y)+radius)
            drawMaterialTexture(weaponShaftPath, material, bounds, alpha = 0.9f, tileSize = 32f)
          }
          for (band in 1..8) {
            val t = band / 9f
            val cx = butt.x + (tip.x - butt.x) * t
            val cy = butt.y + (tip.y - butt.y) * t
            drawLine(if (band % 3 == 0) Color(0xFFD4DCE6) else Color(0xFF0A1018), Offset(cx + nx * radius, cy + ny * radius), Offset(cx - nx * radius, cy - ny * radius), strokeWidth = 1.5f)
          }
        } else {
          val gripLength = (0.18f * pixelsPerMeter).coerceIn(6f, 15f)
          val gripEnd = Offset(butt.x - ux * gripLength, butt.y - uy * gripLength)
          val gripHalf = (0.033f * pixelsPerMeter).coerceIn(2.5f, 5.5f)
          weaponGripPath.reset()
          weaponGripPath.moveTo(gripEnd.x + nx * gripHalf, gripEnd.y + ny * gripHalf)
          weaponGripPath.lineTo(butt.x + nx * gripHalf, butt.y + ny * gripHalf)
          weaponGripPath.lineTo(butt.x - nx * gripHalf, butt.y - ny * gripHalf)
          weaponGripPath.lineTo(gripEnd.x - nx * gripHalf, gripEnd.y - ny * gripHalf)
          weaponGripPath.close()
          drawPath(weaponGripPath, color = Color(0xFF10131A))
          if (material != null) {
            val gripBounds = Rect(minOf(gripEnd.x,butt.x)-gripHalf, minOf(gripEnd.y,butt.y)-gripHalf, maxOf(gripEnd.x,butt.x)+gripHalf, maxOf(gripEnd.y,butt.y)+gripHalf)
            drawMaterialTexture(weaponGripPath, material, gripBounds, alpha = 0.9f, tileSize = 32f)
          }
          for (band in 1..5) {
            val t = band / 6f
            val cx = butt.x - ux * gripLength * t
            val cy = butt.y - uy * gripLength * t
            drawLine(Color(0xFF9CA3AF).copy(alpha = 0.8f), Offset(cx + nx * gripHalf, cy + ny * gripHalf), Offset(cx - nx * gripHalf, cy - ny * gripHalf), strokeWidth = 1.1f)
          }
          val root = Offset(butt.x + ux * (0.09f * pixelsPerMeter), butt.y + uy * (0.09f * pixelsPerMeter))
          val mid = Offset(butt.x + ux * (wLenPx * 0.68f), butt.y + uy * (wLenPx * 0.68f))
          val half = (if (weapon == WeaponType.SHORT_BLADE) 0.048f else if (weapon == WeaponType.ENERGY_WEAPON) 0.07f else 0.06f).times(pixelsPerMeter).coerceIn(3.5f, 10f)
          val neck = half * 0.6f
          weaponBladePath.reset()
          weaponBladePath.moveTo(root.x + nx * half, root.y + ny * half)
          weaponBladePath.lineTo(mid.x + nx * neck, mid.y + ny * neck)
          weaponBladePath.lineTo(tip.x, tip.y)
          weaponBladePath.lineTo(mid.x - nx * neck, mid.y - ny * neck)
          weaponBladePath.lineTo(root.x - nx * half, root.y - ny * half)
          weaponBladePath.close()
          drawPath(weaponBladePath, color = if (weapon == WeaponType.ENERGY_WEAPON) Color(0xFF38145B) else Color(0xFF56677D))
          if (material != null) {
            val bounds = Rect(minOf(root.x,mid.x,tip.x)-half, minOf(root.y,mid.y,tip.y)-half, maxOf(root.x,mid.x,tip.x)+half, maxOf(root.y,mid.y,tip.y)+half)
            drawMaterialTexture(weaponBladePath, material, bounds, alpha = 0.86f, tileSize = 32f)
          }
          drawLine(Color(0xFFE8F0F8).copy(alpha = 0.92f), Offset(root.x + nx * half * 0.78f, root.y + ny * half * 0.78f), tip, strokeWidth = (0.013f * pixelsPerMeter).coerceAtLeast(1.2f), cap = StrokeCap.Round)
          drawLine(Color(0xFF172334), Offset(root.x - nx * half * 0.42f, root.y - ny * half * 0.42f), Offset(mid.x - nx * neck * 0.35f, mid.y - ny * neck * 0.35f), strokeWidth = (0.009f * pixelsPerMeter).coerceAtLeast(1f))
          val guard = (0.13f * pixelsPerMeter).coerceIn(4f, 13f)
          val center = Offset(butt.x + ux * (0.055f * pixelsPerMeter), butt.y + uy * (0.055f * pixelsPerMeter))
          drawLine(Color(0xFF0B111B), Offset(center.x - nx * guard, center.y - ny * guard), Offset(center.x + nx * guard, center.y + ny * guard), strokeWidth = (0.05f * pixelsPerMeter).coerceIn(3f, 7f), cap = StrokeCap.Round)
          drawLine(Color(0xFFCBD5E1), Offset(center.x - nx * guard * 0.82f, center.y - ny * guard * 0.82f), Offset(center.x + nx * guard * 0.82f, center.y + ny * guard * 0.82f), strokeWidth = 1.4f, cap = StrokeCap.Round)
          drawCircle(Color(0xFFCBD5E1), radius = (0.026f * pixelsPerMeter).coerceIn(2f, 4f), center = gripEnd)
          if (weapon == WeaponType.ENERGY_WEAPON) {
            drawLine(wColor.copy(alpha = 0.85f), root, tip, strokeWidth = (0.02f * pixelsPerMeter).coerceAtLeast(1.8f), cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = 0.95f), root, tip, strokeWidth = (0.009f * pixelsPerMeter).coerceAtLeast(1.1f), cap = StrokeCap.Round)
          }
        }
      }
    }
  }

  /**
   * Computes exact world-space joint anchors & anatomically aligned hurtbox regions
   * using the identical Forward/Inverse Kinematics math as drawStickman().
   * Keeps combat hitboxes, weapon sweeps, and hurtboxes 100% synchronized with visuals.
   */
  fun computeWorldSkeletonAnchors(
    worldX: Float,
    worldY: Float,
    facingRight: Boolean,
    pose: StickPose,
    scale: Float = 1f,
    weapon: WeaponType = WeaponType.UNARMED,
  ): WorldSkeletonAnchors {
    val dir = if (facingRight) 1f else -1f
    val rot = pose.bodyRot * dir
    val depthYaw = pose.twistYaw.coerceIn(-1f, 1f)
    val shoulderSpan = 0.075f * (1f - abs(depthYaw) * 0.62f)
    val hipSocketSpan = 0.036f * (1f - abs(depthYaw) * 0.55f)

    val midSpineX = pose.hipX + sin(pose.torsoLean) * TORSO_LOWER_LEN
    val midSpineY = pose.hipY + cos(pose.torsoLean) * TORSO_LOWER_LEN
    val upperAngle = pose.torsoLean + pose.upperSpineBend
    val chestX = midSpineX + sin(upperAngle) * TORSO_UPPER_LEN
    val chestY = midSpineY + cos(upperAngle) * TORSO_UPPER_LEN

    val neckAngle = upperAngle * 0.76f + pose.headTilt * 0.6f
    val neckX = chestX + sin(neckAngle) * NECK_LEN
    val neckY = chestY + cos(neckAngle) * NECK_LEN
    val headAngle = upperAngle * 0.68f + pose.headTilt
    val headX = neckX + sin(headAngle) * HEAD_OFFSET
    val headY = neckY + cos(headAngle) * HEAD_OFFSET

    val chestPerpX = cos(upperAngle)
    val chestPerpY = -sin(upperAngle)
    val shoulderSocketLX = chestX - chestPerpX * shoulderSpan - sin(depthYaw * 0.5f) * 0.02f
    val shoulderSocketLY = chestY - chestPerpY * shoulderSpan
    val shoulderSocketRX = chestX + chestPerpX * shoulderSpan + sin(depthYaw * 0.5f) * 0.02f
    val shoulderSocketRY = chestY + chestPerpY * shoulderSpan

    val hipSocketLX = pose.hipX - cos(pose.pelvisTilt) * hipSocketSpan
    val hipSocketLY = pose.hipY + sin(pose.pelvisTilt) * hipSocketSpan
    val hipSocketRX = pose.hipX + cos(pose.pelvisTilt) * hipSocketSpan
    val hipSocketRY = pose.hipY - sin(pose.pelvisTilt) * hipSocketSpan

    val thighAngleL = pose.hipL + pose.pelvisTilt * 0.25f
    var kneeLX = hipSocketLX + sin(thighAngleL) * THIGH_LEN
    var kneeLY = hipSocketLY - cos(thighAngleL) * THIGH_LEN
    val shinAngleL = thighAngleL + pose.kneeL
    var ankleLX = kneeLX + sin(shinAngleL) * SHIN_LEN
    var ankleLY = kneeLY - cos(shinAngleL) * SHIN_LEN

    val thighAngleR = pose.hipR - pose.pelvisTilt * 0.25f
    var kneeRX = hipSocketRX + sin(thighAngleR) * THIGH_LEN
    var kneeRY = hipSocketRY - cos(thighAngleR) * THIGH_LEN
    val shinAngleR = thighAngleR + pose.kneeR
    var ankleRX = kneeRX + sin(shinAngleR) * SHIN_LEN
    var ankleRY = kneeRY - cos(shinAngleR) * SHIN_LEN

    var verticalGroundShift = 0f
    val isUpright = abs(StickPose.wrapAngle(rot)) < 0.22f
    if (pose.clampFeetToGround && isUpright) {
      val lowestAnkleY = minOf(ankleLY, ankleRY)
      if (pose.hipY >= 0.50f) {
        if (lowestAnkleY < FOOT_SOLE_CLEARANCE) {
          verticalGroundShift = (FOOT_SOLE_CLEARANCE - lowestAnkleY).coerceAtMost(0.10f)
        } else if (!pose.allowFlightClearance && lowestAnkleY > FOOT_SOLE_CLEARANCE + 0.025f) {
          verticalGroundShift = -(lowestAnkleY - FOOT_SOLE_CLEARANCE).coerceAtMost(0.08f)
        }
      }
      if (ankleLY + verticalGroundShift < FOOT_SOLE_CLEARANCE) {
        val solved = solveTwoBoneIK(hipSocketLX, hipSocketLY, ankleLX, FOOT_SOLE_CLEARANCE - verticalGroundShift, THIGH_LEN, SHIN_LEN, bendDir = 1f)
        ankleLX = solved.second.first
        ankleLY = solved.second.second
      }
      if (ankleRY + verticalGroundShift < FOOT_SOLE_CLEARANCE) {
        val solved = solveTwoBoneIK(hipSocketRX, hipSocketRY, ankleRX, FOOT_SOLE_CLEARANCE - verticalGroundShift, THIGH_LEN, SHIN_LEN, bendDir = 1f)
        ankleRX = solved.second.first
        ankleRY = solved.second.second
      }
    }

    val armBaseAngle = upperAngle * 0.72f
    val upperArmAngL = armBaseAngle + pose.shoulderL
    val elbowLX = shoulderSocketLX + sin(upperArmAngL) * UPPER_ARM_LEN
    val elbowLY = shoulderSocketLY - cos(upperArmAngL) * UPPER_ARM_LEN
    val forearmAngL = upperArmAngL + pose.elbowL
    val handLX = elbowLX + sin(forearmAngL) * LOWER_ARM_LEN
    val handLY = elbowLY - cos(forearmAngL) * LOWER_ARM_LEN

    val upperArmAngR = armBaseAngle + pose.shoulderR
    val elbowRX = shoulderSocketRX + sin(upperArmAngR) * UPPER_ARM_LEN
    val elbowRY = shoulderSocketRY - cos(upperArmAngR) * UPPER_ARM_LEN
    val forearmAngR = upperArmAngR + pose.elbowR
    val handRX = elbowRX + sin(forearmAngR) * LOWER_ARM_LEN
    val handRY = elbowRY - cos(forearmAngR) * LOWER_ARM_LEN

    val comPivotY = pose.hipY + 0.22f * abs(sin(rot * 0.5f))
    val cosRot = cos(rot)
    val sinRot = sin(rot)
    fun toWorld(lx: Float, ly: Float): Pair<Float, Float> {
      val ay = ly + verticalGroundShift
      val dx = lx - pose.hipX
      val dy = ay - comPivotY
      val rx = dx * cosRot + dy * sinRot + pose.hipX
      val ry = -dx * sinRot + dy * cosRot + comPivotY
      return (worldX + rx * dir * scale) to (worldY + ry * scale)
    }

    val hipW = toWorld(pose.hipX, pose.hipY)
    val chestW = toWorld(chestX, chestY)
    val headW = toWorld(headX, headY)
    val elbowLW = toWorld(elbowLX, elbowLY)
    val handLW = toWorld(handLX, handLY)
    val elbowRW = toWorld(elbowRX, elbowRY)
    val handRW = toWorld(handRX, handRY)
    val footLW = toWorld(ankleLX, ankleLY)
    val footRW = toWorld(ankleRX, ankleRY)

    // Weapon segment in world coordinates
    val wLenMeters =
      when (weapon) {
        WeaponType.SHORT_BLADE -> 0.58f * scale
        WeaponType.LONG_STAFF -> 1.48f * scale
        WeaponType.COMBAT_SWORD -> 1.02f * scale
        WeaponType.ENERGY_WEAPON -> 0.96f * scale
        WeaponType.UNARMED -> 0.22f * scale
      }
    val wxAxis: Float
    val wyAxis: Float
    if (weapon == WeaponType.LONG_STAFF) {
      wxAxis = handRW.first - handLW.first
      wyAxis = handRW.second - handLW.second
    } else {
      wxAxis = handRW.first - elbowRW.first
      wyAxis = handRW.second - elbowRW.second
    }
    val wNorm = hypot(wxAxis, wyAxis).coerceAtLeast(0.001f)
    val uwx = wxAxis / wNorm
    val uwy = wyAxis / wNorm
    val weaponBaseX: Float
    val weaponBaseY: Float
    val weaponTipX: Float
    val weaponTipY: Float
    if (weapon == WeaponType.LONG_STAFF) {
      weaponBaseX = handRW.first - uwx * wLenMeters * 0.48f
      weaponBaseY = handRW.second - uwy * wLenMeters * 0.48f
      weaponTipX = handRW.first + uwx * wLenMeters * 0.60f
      weaponTipY = handRW.second + uwy * wLenMeters * 0.60f
    } else {
      weaponBaseX = handRW.first
      weaponBaseY = handRW.second
      weaponTipX = handRW.first + uwx * wLenMeters
      weaponTipY = handRW.second + uwy * wLenMeters
    }

    val headR = 0.19f * scale
    val headBox = WorldRectBox(headW.first - headR, headW.second - headR, headW.first + headR, headW.second + headR, "head")
    val torsoMinX = minOf(hipW.first, chestW.first) - 0.24f * scale
    val torsoMaxX = maxOf(hipW.first, chestW.first) + 0.24f * scale
    val torsoMinY = minOf(hipW.second, chestW.second) - 0.08f * scale
    val torsoMaxY = maxOf(hipW.second, chestW.second) + 0.14f * scale
    val torsoBox = WorldRectBox(torsoMinX, torsoMinY, torsoMaxX, torsoMaxY, "torso")
    val legsMinX = minOf(hipW.first, footLW.first, footRW.first) - 0.16f * scale
    val legsMaxX = maxOf(hipW.first, footLW.first, footRW.first) + 0.16f * scale
    val legsMinY = minOf(footLW.second, footRW.second, worldY)
    val legsMaxY = maxOf(hipW.second, legsMinY + 0.35f * scale)
    val legsBox = WorldRectBox(legsMinX, legsMinY, legsMaxX, legsMaxY, "legs")

    return WorldSkeletonAnchors(
      hipX = hipW.first,
      hipY = hipW.second,
      chestX = chestW.first,
      chestY = chestW.second,
      headX = headW.first,
      headY = headW.second,
      elbowLX = elbowLW.first,
      elbowLY = elbowLW.second,
      handLX = handLW.first,
      handLY = handLW.second,
      elbowRX = elbowRW.first,
      elbowRY = elbowRW.second,
      handRX = handRW.first,
      handRY = handRW.second,
      footLX = footLW.first,
      footLY = footLW.second,
      footRX = footRW.first,
      footRY = footRW.second,
      weaponBaseX = weaponBaseX,
      weaponBaseY = weaponBaseY,
      weaponTipX = weaponTipX,
      weaponTipY = weaponTipY,
      hurtboxes = listOf(headBox, torsoBox, legsBox),
    )
  }
}

