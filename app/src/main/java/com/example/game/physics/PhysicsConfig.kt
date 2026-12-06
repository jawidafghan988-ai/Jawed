package com.example.game.physics

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Calibrated physical constants for SHADOW: THE LAST RUN.
 * Scale: 1.0 world unit = 1.0 meter.
 * Fixed simulation step: 60 Hz (1/60 s) with deterministic accumulator & interpolation.
 */
object PhysicsConfig {
  const val FIXED_DT: Float = 1f / 60f
  const val MAX_RAW_DT: Float = 0.05f
  const val MAX_CATCHUP_STEPS: Int = 4

  // Earth gravitational acceleration (1 WU = 1 meter)
  const val GRAVITY: Float = 9.81f
  const val FALL_GRAVITY_MULT: Float = 1.60f
  const val JUMP_CUT_GRAVITY_MULT: Float = 2.45f
  const val WALL_SLIDE_MAX_FALL_SPEED: Float = -3.2f
  const val WALL_SLIDE_FRICTION_DECEL: Float = 14.0f
  const val TERMINAL_FALL_SPEED: Float = -24.0f

  // Player physical body dimensions (meters)
  const val PLAYER_HALF_WIDTH: Float = 0.30f
  const val PLAYER_STAND_HEIGHT: Float = 1.72f
  const val PLAYER_LOW_HEIGHT: Float = 0.80f
  const val PLAYER_MASS: Float = 72.0f
  const val PLAYER_MAX_POISE: Float = 45.0f

  // Calibrated jump target heights (meters) -> v_y = sqrt(2 * g * h)
  const val JUMP_HEIGHT_NORMAL: Float = 2.25f
  const val JUMP_HEIGHT_HIGH: Float = 3.05f
  const val JUMP_HEIGHT_LONG: Float = 1.65f
  const val JUMP_HEIGHT_SIDE_FLIP: Float = 2.15f
  const val JUMP_HEIGHT_BACK_FLIP: Float = 2.10f
  const val JUMP_HEIGHT_WALL: Float = 2.20f
  const val JUMP_HEIGHT_DOUBLE: Float = 1.95f
  const val JUMP_HEIGHT_VAULT: Float = 0.56f
  const val JUMP_HEIGHT_KONG_VAULT: Float = 0.74f

  // Locomotion speeds (m/s) & frame-rate-independent response rates (1/s)
  const val WALK_SPEED: Float = 4.2f
  const val RUN_SPEED: Float = 7.2f
  const val SPRINT_SPEED: Float = 9.2f
  const val CRAWL_SPEED: Float = 2.95f

  const val WALK_ACCEL_RATE: Float = 11.5f
  const val RUN_ACCEL_RATE: Float = 9.8f
  const val SPRINT_ACCEL_RATE: Float = 8.4f
  const val GROUND_ACCEL: Float = 40.0f // legacy scalar retained for air/additive reference
  const val GROUND_DECEL_DAMPING: Float = 14.5f
  const val GROUND_PIVOT_BRAKE_RATE: Float = 24.0f
  const val MIN_GROUND_SPEED_SNAP: Float = 0.08f
  const val AIR_ACCEL: Float = 20.0f
  const val AIR_ACCEL_RATE: Float = 4.6f
  const val AIR_TURN_RATE: Float = 5.2f
  const val AIR_DRAG_DAMPING: Float = 1.15f
  const val KNOCKBACK_GROUND_DAMPING: Float = 8.0f
  const val KNOCKBACK_AIR_DAMPING: Float = 1.5f

  // Continuous collision detection substep threshold (meters per substep <= 0.20m < halfWidth)
  const val MAX_SUBSTEP_DISPLACEMENT: Float = 0.18f
  const val GROUND_SKIN: Float = 0.03f
  const val LEDGE_CHECK_OFFSET: Float = 0.36f

  // Enemy separation & stability
  const val ENTITY_SEPARATION_STIFFNESS: Float = 18.0f
  const val WALL_SLAM_SPEED_THRESHOLD: Float = 6.2f
  const val WALL_SLAM_BONUS_DAMAGE: Float = 12.0f

  fun jumpVelocityForHeight(heightMeters: Float, gravity: Float = GRAVITY): Float {
    if (heightMeters <= 0f) return 0f
    return sqrt(2f * gravity * heightMeters)
  }

  /**
   * Frame-rate independent exponential damping factor.
   * Identical mathematical decay across 30/60/120 Hz fixed or variable sub-steps.
   */
  fun expDamp(value: Float, damping: Float, dt: Float): Float {
    if (damping <= 0f || dt <= 0f) return value
    val factor = exp(-damping * dt)
    val result = value * factor
    return if (abs(result) < 0.001f) 0f else result
  }

  /**
   * Frame-rate independent first-order exponential approach toward [target].
   * Exact analytical solution over dt: identical trajectory across 30/60/120 Hz.
   */
  fun approachExp(current: Float, target: Float, rate: Float, dt: Float): Float {
    if (rate <= 0f || dt <= 0f) return current
    val factor = exp(-rate * dt)
    val next = target + (current - target) * factor
    return if (abs(next - target) < 0.002f) target else next
  }

  /**
   * Shared zero-allocation gait kinematics matching StickmanRig stance sweep 1:1 to world velocity.
   * Half-stride stays within the 0.84m anatomical leg reach envelope to prevent knee hyperextension.
   */
  fun gaitStrideHalf(speedAbs: Float): Float {
    val walkFrac = (speedAbs / WALK_SPEED).coerceIn(0f, 1f)
    val runFrac = ((speedAbs - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED)).coerceIn(0f, 1f)
    return 0.15f + 0.20f * walkFrac + 0.12f * runFrac
  }

  /**
   * Fraction of one full 2-step gait cycle each foot remains planted on the ground.
   * > 0.50 during walk gives natural double-support contact; < 0.50 during run/sprint yields flight phase.
   */
  fun gaitStanceDuty(speedAbs: Float): Float {
    val runFrac = ((speedAbs - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED)).coerceIn(0f, 1f)
    return 0.57f - 0.20f * runFrac
  }

  /**
   * Exact distance traveled per full 2-step gait cycle so planted stance foot velocity equals -vx (zero foot slip).
   */
  fun gaitCycleLength(speedAbs: Float, isCrawl: Boolean = false): Float {
    if (isCrawl) return 1.05f
    val strideHalf = gaitStrideHalf(speedAbs)
    val stanceDuty = gaitStanceDuty(speedAbs).coerceAtLeast(0.25f)
    return (2f * strideHalf) / stanceDuty
  }

  /**
   * Compute knockback delta velocity from physical impulse (N*s) and mass (kg).
   */
  fun impulseToVelocity(impulse: Float, mass: Float): Float {
    return impulse / mass.coerceAtLeast(10f)
  }
}

data class PhysicsBody(
  var x: Float,
  var y: Float,
  var vx: Float = 0f,
  var vy: Float = 0f,
  val halfWidth: Float,
  val height: Float,
  val mass: Float = 72f,
  var grounded: Boolean = false,
  var wallContactDir: Int = 0,
  var ceilingContact: Boolean = false,
  var groundPlatformId: String? = null,
)
