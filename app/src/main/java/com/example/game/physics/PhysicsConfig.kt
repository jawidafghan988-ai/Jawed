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
  const val PLAYER_VAULT_HEIGHT: Float = 1.08f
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
  const val JUMP_HEIGHT_VAULT: Float = 1.12f
  const val JUMP_HEIGHT_KONG_VAULT: Float = 1.32f

  // Locomotion speeds (m/s) & frame-rate-independent response rates (1/s)
  // Viewport height ~5.05m (~9.0m wide at 16:9); 1.72m character walks briskly at 2.5 m/s, runs at 5.8 m/s, sprints at 7.8 m/s
  const val WALK_SPEED: Float = 2.5f
  const val RUN_SPEED: Float = 5.8f
  const val SPRINT_SPEED: Float = 7.8f
  const val CRAWL_SPEED: Float = 1.95f

  const val WALK_ACCEL_RATE: Float = 7.5f
  const val RUN_ACCEL_RATE: Float = 7.8f
  const val SPRINT_ACCEL_RATE: Float = 7.2f
  const val WALK_MAX_ACCEL: Float = 11.0f
  const val RUN_MAX_ACCEL: Float = 25.0f
  const val SPRINT_MAX_ACCEL: Float = 28.0f
  const val GROUND_ACCEL: Float = 40.0f // legacy scalar retained for air/additive reference
  const val GROUND_DECEL_DAMPING: Float = 9.5f
  const val GROUND_DECEL_MAX_RATE: Float = 24.0f
  const val GROUND_PIVOT_BRAKE_RATE: Float = 18.0f
  const val GROUND_PIVOT_MAX_DECEL: Float = 32.0f
  const val MIN_GROUND_SPEED_SNAP: Float = 0.08f
  const val IDLE_STOP_SPEED_THRESHOLD: Float = 0.12f
  const val RUN_STATE_SPEED_THRESHOLD: Float = 3.4f
  const val SPRINT_STATE_SPEED_THRESHOLD: Float = 6.3f
  const val PIVOT_TURN_MIN_SPEED: Float = 4.2f
  const val DECEL_STOP_MIN_SPEED: Float = 4.8f
  const val GROUND_REVERSE_SNAP_SPEED: Float = 0.25f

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

  // Stage 2: Surface, stair/step traversal & ladder climbing constants
  const val MAX_STEP_UP_HEIGHT: Float = 0.36f
  const val MIN_STEP_UP_HEIGHT: Float = 0.01f
  const val STEP_HEADROOM_MARGIN: Float = 0.03f
  const val LADDER_CLIMB_SPEED: Float = 4.6f
  const val LADDER_DESCEND_SPEED: Float = 4.2f
  const val LADDER_ATTACH_HALF_RANGE: Float = 0.24f
  const val LADDER_CENTER_SNAP_RATE: Float = 16.0f
  const val LADDER_CYCLE_LENGTH_METERS: Float = 0.84f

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
   * Capped-deceleration exponential damping for smooth stopping inertia without sudden frame-1 velocity snaps.
   */
  fun expDampCapped(value: Float, damping: Float, maxDecel: Float, dt: Float): Float {
    if (damping <= 0f || dt <= 0f) return value
    val expNext = expDamp(value, damping, dt)
    val maxDelta = (maxDecel * dt).coerceAtLeast(0.001f)
    val delta = (expNext - value).coerceIn(-maxDelta, maxDelta)
    val next = value + delta
    return if (abs(next) < 0.001f) 0f else next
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
   * Smooth acceleration-bounded exponential approach toward [target].
   * Prevents instant frame-1 push-off spikes while retaining crisp mid-range responsiveness.
   */
  fun approachSmooth(current: Float, target: Float, rate: Float, maxAccel: Float, dt: Float): Float {
    if (rate <= 0f || dt <= 0f) return current
    val expNext = target + (current - target) * exp(-rate * dt)
    val maxDelta = (maxAccel * dt).coerceAtLeast(0.001f)
    val delta = (expNext - current).coerceIn(-maxDelta, maxDelta)
    val next = current + delta
    return if (abs(target - next) < 0.002f) target else next
  }

  /**
   * Computes analog-proportional target horizontal ground speed for Walk, Run, and Sprint inputs.
   */
  fun targetGroundSpeedForInput(moveMag: Float, wantSprint: Boolean, speedMult: Float): Float {
    val mag = moveMag.coerceIn(0f, 1f)
    if (mag <= 0.08f) return 0f
    if (wantSprint && mag > 0.25f) return SPRINT_SPEED * speedMult
    return if (mag > 0.48f) {
      val runT = ((mag - 0.48f) / 0.24f).coerceIn(0f, 1f)
      RUN_SPEED * (0.80f + 0.20f * runT) * speedMult
    } else {
      val walkT = ((mag - 0.08f) / 0.27f).coerceIn(0f, 1f)
      WALK_SPEED * (0.58f + 0.42f * walkT) * speedMult
    }
  }

  /**
   * Shared zero-allocation gait kinematics matching StickmanRig stance sweep 1:1 to world velocity.
   * Half-stride stays comfortably inside the 0.835m anatomical leg reach envelope to prevent knee hyperextension.
   */
  fun gaitStrideHalf(speedAbs: Float): Float {
    val walkFrac = (speedAbs / WALK_SPEED).coerceIn(0f, 1f)
    val runFrac = ((speedAbs - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED)).coerceIn(0f, 1f)
    return 0.14f + 0.22f * walkFrac + 0.08f * runFrac
  }

  /**
   * Fraction of one full 2-step gait cycle each foot remains planted on the ground.
   * > 0.50 during walk gives natural double-support contact; < 0.50 during run/sprint yields flight phase.
   */
  fun gaitStanceDuty(speedAbs: Float): Float {
    val runFrac = ((speedAbs - WALK_SPEED) / (SPRINT_SPEED - WALK_SPEED)).coerceIn(0f, 1f)
    return 0.62f - 0.30f * runFrac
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
