package com.example.game.physics

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Deterministic traversal rules. Distances use metres; velocities use metres/second. */
enum class BodyStance { STANDING, CROUCHING, SLIDING, CRAWLING, SITTING, LYING }
enum class TraversalAction { NONE, SLIDE, CRAWL, VAULT, KONG_VAULT, WALL_RUN, WALL_JUMP, LEDGE_GRAB, LEDGE_CLIMB }
enum class ObstacleClass { NONE, LOW_BARRIER, WAIST_HIGH, CHEST_HIGH, TALL_WALL, OVERHEAD_GAP, LEDGE }

data class TraversalInput(
  val moveX: Float,
  val moveY: Float = 0f,
  val sprintHeld: Boolean = false,
  val crouchHeld: Boolean = false,
  val interactPressed: Boolean = false,
  val jumpPressed: Boolean = false,
  val grounded: Boolean = true,
  val wallContact: Boolean = false,
  val ledgeAvailable: Boolean = false,
  val obstacle: ObstacleClass = ObstacleClass.NONE,
  val clearanceAboveFeet: Float = Float.POSITIVE_INFINITY,
)

data class TraversalState(
  val stance: BodyStance = BodyStance.STANDING,
  val action: TraversalAction = TraversalAction.NONE,
  val actionTime: Float = 0f,
  val slideSpeed: Float = 0f,
  val cooldown: Float = 0f,
  val colliderHeight: Float = PhysicsConfig.PLAYER_STAND_HEIGHT,
)

data class TraversalOutput(
  val state: TraversalState,
  val colliderHeight: Float,
  val colliderHalfWidth: Float,
  val maxHorizontalSpeed: Float,
  val movementLocked: Boolean,
)

object TraversalTuning {
  const val CROUCH_HEIGHT = 1.02f
  const val CRAWL_HEIGHT = 0.62f
  const val SITTING_HEIGHT = 0.78f
  const val LYING_HEIGHT = 0.42f
  const val SLIDE_HEIGHT = 0.58f
  const val SLIDE_MIN_ENTRY_SPEED = 4.4f
  const val SLIDE_ENTRY_BOOST = 1.08f
  const val SLIDE_FRICTION = 2.1f
  const val SLIDE_MIN_SPEED = 1.15f
  const val SLIDE_MAX_SPEED = 9.0f
  const val SLIDE_DURATION = 1.05f
  const val COLLIDER_BLEND_RATE = 18.0f
  const val ACTION_COOLDOWN = 0.22f
  const val VAULT_SPEED_MIN = 2.2f
  const val KONG_VAULT_SPEED_MIN = 5.2f
  const val WALL_RUN_SPEED_MIN = 4.0f
  const val WALL_RUN_MAX_TIME = 0.72f
  const val WALL_JUMP_IMPULSE = 7.1f
}

object TraversalController {
  private const val EPSILON = 0.0001f

  fun canEnterSlide(horizontalVelocity: Float): Boolean =
    abs(horizontalVelocity) >= TraversalTuning.SLIDE_MIN_ENTRY_SPEED

  /** Preserves approach momentum instead of assigning every slide the same launch speed. */
  fun slideEntryVelocity(
    horizontalVelocity: Float,
    facingRight: Boolean,
    speedMultiplier: Float = 1f,
  ): Float {
    val direction = when {
      horizontalVelocity > 0.35f -> 1f
      horizontalVelocity < -0.35f -> -1f
      facingRight -> 1f
      else -> -1f
    }
    val approachSpeed = abs(horizontalVelocity)
    val launchSpeed = (approachSpeed * TraversalTuning.SLIDE_ENTRY_BOOST)
      .coerceIn(TraversalTuning.SLIDE_MIN_ENTRY_SPEED, TraversalTuning.SLIDE_MAX_SPEED)
    return direction * launchSpeed * speedMultiplier.coerceAtLeast(0f)
  }

  /**
   * Advances one fixed step. The caller must apply the returned collider dimensions
   * through CollisionSystem; this solver never teleports the player or skips collision checks.
   */
  fun step(
    previous: TraversalState,
    input: TraversalInput,
    horizontalVelocity: Float,
    dt: Float,
    standingHeight: Float = PhysicsConfig.PLAYER_STAND_HEIGHT,
    halfWidth: Float = PhysicsConfig.PLAYER_HALF_WIDTH,
  ): TraversalOutput {
    val step = dt.coerceIn(0f, PhysicsConfig.MAX_RAW_DT)
    val speed = abs(horizontalVelocity)
    val cooldown = max(0f, previous.cooldown - step)
    var stance = previous.stance
    var action = previous.action
    var actionTime = previous.actionTime
    var slideSpeed = previous.slideSpeed
    var justFinishedAction = false

    if (action != TraversalAction.NONE) {
      actionTime += step
      val finished = when (action) {
        TraversalAction.SLIDE -> actionTime >= TraversalTuning.SLIDE_DURATION ||
          slideSpeed <= TraversalTuning.SLIDE_MIN_SPEED
        TraversalAction.WALL_RUN -> actionTime >= TraversalTuning.WALL_RUN_MAX_TIME || !input.wallContact
        TraversalAction.LEDGE_GRAB -> !input.ledgeAvailable
        else -> actionTime >= 0.52f
      }
      if (finished) {
        action = TraversalAction.NONE
        actionTime = 0f
        justFinishedAction = true
      }
    }

    if (action == TraversalAction.SLIDE) {
      slideSpeed = max(0f, slideSpeed - TraversalTuning.SLIDE_FRICTION * step)
      stance = BodyStance.SLIDING
    } else if (action == TraversalAction.NONE && cooldown <= EPSILON && !justFinishedAction) {
      val wantsLowProfile = input.crouchHeld || input.moveY > 0.55f
      if (input.grounded && input.sprintHeld && wantsLowProfile && speed >= TraversalTuning.SLIDE_MIN_ENTRY_SPEED) {
        action = TraversalAction.SLIDE
        actionTime = 0f
        slideSpeed = min(TraversalTuning.SLIDE_MAX_SPEED, speed * TraversalTuning.SLIDE_ENTRY_BOOST)
        stance = BodyStance.SLIDING
      } else {
        stance = when {
          input.grounded && input.crouchHeld && speed > 0.45f -> BodyStance.CRAWLING
          input.grounded && input.crouchHeld -> BodyStance.CROUCHING
          canStandInClearance(input.clearanceAboveFeet, standingHeight) -> BodyStance.STANDING
          else -> previous.stance
        }
      }
    }

    if (action == TraversalAction.NONE && cooldown <= EPSILON && !justFinishedAction) {
      action = selectAction(input, speed)
      if (action != TraversalAction.NONE) actionTime = 0f
    }

    val targetHeight = when (stance) {
      BodyStance.STANDING -> standingHeight
      BodyStance.CROUCHING -> TraversalTuning.CROUCH_HEIGHT
      BodyStance.CRAWLING -> TraversalTuning.CRAWL_HEIGHT
      BodyStance.SLIDING -> TraversalTuning.SLIDE_HEIGHT
      BodyStance.SITTING -> TraversalTuning.SITTING_HEIGHT
      BodyStance.LYING -> TraversalTuning.LYING_HEIGHT
    }
    val blend = 1f - exp(-TraversalTuning.COLLIDER_BLEND_RATE * step)
    val nextHeight = previous.colliderHeight + (targetHeight - previous.colliderHeight) * blend
    val next = TraversalState(
      stance = stance,
      action = action,
      actionTime = actionTime,
      slideSpeed = slideSpeed,
      cooldown = if (previous.action != TraversalAction.NONE && action == TraversalAction.NONE)
        TraversalTuning.ACTION_COOLDOWN else cooldown,
      colliderHeight = nextHeight,
    )
    return TraversalOutput(
      state = next,
      colliderHeight = nextHeight,
      colliderHalfWidth = halfWidth,
      maxHorizontalSpeed = if (action == TraversalAction.SLIDE) slideSpeed else Float.POSITIVE_INFINITY,
      movementLocked = action == TraversalAction.LEDGE_GRAB || action == TraversalAction.LEDGE_CLIMB,
    )
  }

  /** Contextual parkour selection only; execution must still pass world collision checks. */
  fun selectAction(input: TraversalInput, speed: Float = abs(input.moveX)): TraversalAction {
    if (input.ledgeAvailable && input.interactPressed) return TraversalAction.LEDGE_GRAB
    if (input.wallContact && input.sprintHeld && speed >= TraversalTuning.WALL_RUN_SPEED_MIN)
      return TraversalAction.WALL_RUN
    if (input.wallContact && input.jumpPressed) return TraversalAction.WALL_JUMP
    if (!input.grounded && input.ledgeAvailable) return TraversalAction.LEDGE_GRAB
    if (!input.grounded || input.obstacle == ObstacleClass.NONE) return TraversalAction.NONE
    return when (input.obstacle) {
      ObstacleClass.LOW_BARRIER -> if (speed >= TraversalTuning.VAULT_SPEED_MIN) TraversalAction.VAULT else TraversalAction.NONE
      ObstacleClass.WAIST_HIGH, ObstacleClass.CHEST_HIGH ->
        if (speed >= TraversalTuning.KONG_VAULT_SPEED_MIN) TraversalAction.KONG_VAULT
        else if (speed >= TraversalTuning.VAULT_SPEED_MIN) TraversalAction.VAULT else TraversalAction.NONE
      ObstacleClass.TALL_WALL -> if (input.jumpPressed) TraversalAction.WALL_JUMP else TraversalAction.NONE
      ObstacleClass.LEDGE -> if (input.interactPressed) TraversalAction.LEDGE_GRAB else TraversalAction.NONE
      ObstacleClass.OVERHEAD_GAP, ObstacleClass.NONE -> TraversalAction.NONE
    }
  }

  /** Prevents a standing collider from expanding into a ceiling. */
  fun canStandInClearance(clearanceAboveFeet: Float, standingHeight: Float = PhysicsConfig.PLAYER_STAND_HEIGHT): Boolean =
    clearanceAboveFeet + 0.001f >= standingHeight
}
