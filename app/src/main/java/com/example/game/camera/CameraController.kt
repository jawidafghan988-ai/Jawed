package com.example.game.camera

import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.GameSettings
import com.example.game.model.PlayerState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object CameraConfig {
  const val BASE_VERTICAL_SPAN_METERS = 5.05f
  const val MIN_VERTICAL_SPAN_METERS = 3.50f
  const val MAX_VERTICAL_SPAN_METERS = 7.20f

  // Keeps character anchor slightly below screen vertical center (~63.5% screen height)
  const val SCREEN_CENTER_Y_RATIO = 0.50f
  const val FOOT_ANCHOR_VERTICAL_RATIO = 0.135f // 0.50 + 0.135 = 63.5% from top

  // Horizontal framing: keeps player around ~38-42% from trailing edge at idle/walk, expanding smoothly at sprint
  const val IDLE_LOOKAHEAD_RATIO = 0.102f // ~39.8% from trailing edge
  const val MAX_RUN_LOOKAHEAD_RATIO = 0.21f
  const val VELOCITY_LOOKAHEAD_GAIN = 0.125f

  // Dead zone thresholds (meters)
  const val DEAD_ZONE_HALF_X_IDLE = 0.32f
  const val DEAD_ZONE_UP_Y = 0.72f
  const val DEAD_ZONE_DOWN_Y = 0.42f
  const val GROUND_STEP_THRESHOLD_Y = 0.06f

  // Threat / combat framing
  const val COMBAT_THREAT_RADIUS_X = 9.5f
  const val COMBAT_THREAT_RADIUS_Y = 3.6f
  const val SINGLE_THREAT_RADIUS_X = 6.5f
  const val SINGLE_ENEMY_BIAS_WEIGHT = 0.18f
  const val MAX_SINGLE_ENEMY_BIAS_X = 0.72f
  const val BOSS_DETECT_RADIUS_X = 16.0f
  const val MAX_MULTI_ENEMY_BIAS_X = 1.15f
  const val BOSS_MIDPOINT_WEIGHT = 0.38f

  // Dynamic zoom bounds (reframed around 0.85x for broader tactical visibility)
  const val DEFAULT_ZOOM = 0.85f
  const val SPRINT_ZOOM = 0.82f
  const val WALL_RUN_ZOOM = 0.80f
  const val ACROBATIC_AIR_ZOOM = 0.77f
  const val MULTI_ENEMY_MIN_ZOOM = 0.76f
  const val BOSS_ZOOM = 0.73f
  const val MIN_ZOOM = 0.68f
  const val MAX_ZOOM = 1.02f

  // Damping time constants (seconds)
  const val LOOKAHEAD_SMOOTH_TIME = 0.28f
  const val GROUND_Y_SMOOTH_TIME = 0.20f
  const val AIR_Y_SMOOTH_TIME = 0.16f
  const val ZOOM_SMOOTH_TIME = 0.28f
  const val COMBAT_BIAS_SMOOTH_TIME = 0.32f

  // Shake decay (per second)
  const val SHAKE_DECAY_RATE = 2.15f

  val ACROBATIC_AIR_STATES: Set<PlayerState> =
    setOf(
      PlayerState.HIGH_JUMP,
      PlayerState.LONG_JUMP,
      PlayerState.FRONT_FLIP,
      PlayerState.BACK_FLIP,
      PlayerState.SIDE_FLIP,
      PlayerState.AERIAL_TWIST,
    )
}

class CameraController {
  var camX: Float = 2f
    private set
  var camY: Float = 1.5f
    private set
  var camZoom: Float = CameraConfig.DEFAULT_ZOOM
    private set

  var prevCamX: Float = 2f
    private set
  var prevCamY: Float = 1.5f
    private set
  var prevCamZoom: Float = CameraConfig.DEFAULT_ZOOM
    private set

  var viewportAspectRatio: Float = 16f / 9f
    private set

  var shakeTrauma: Float = 0f

  private var camVelX: Float = 0f
  private var camVelY: Float = 0f
  private var camZoomVel: Float = 0f
  private var leadOffsetX: Float = 0.92f
  private var leadVelX: Float = 0f
  private var combatBiasX: Float = 0f
  private var combatBiasVelX: Float = 0f

  private var deadZoneAnchorX: Float = 2f
  private var verticalAnchorY: Float = 0f
  private var lastFacingRight: Boolean = true
  private var wasGrounded: Boolean = true

  fun setViewportAspectRatio(aspect: Float) {
    if (aspect.isFinite() && aspect > 0.5f) {
      viewportAspectRatio = aspect.coerceIn(1.33f, 2.50f)
    }
  }

  fun snapTo(
    px: Float,
    py: Float,
    facingRight: Boolean,
    minX: Float,
    maxX: Float,
    deathY: Float,
    settings: GameSettings,
  ) {
    val spanY = verticalSpanMeters(settings)
    val baseLead = visibleWidthMeters(spanY, CameraConfig.DEFAULT_ZOOM) * CameraConfig.IDLE_LOOKAHEAD_RATIO
    leadOffsetX = if (facingRight) baseLead else -baseLead
    leadVelX = 0f
    combatBiasX = 0f
    combatBiasVelX = 0f
    deadZoneAnchorX = px
    verticalAnchorY = py
    lastFacingRight = facingRight
    wasGrounded = true

    val clampedX = clampCamX(px + leadOffsetX, px, minX, maxX, spanY, CameraConfig.DEFAULT_ZOOM)
    val targetY = clampCamY(py + spanY * CameraConfig.FOOT_ANCHOR_VERTICAL_RATIO, py, deathY, spanY, CameraConfig.DEFAULT_ZOOM)

    camX = clampedX
    camY = targetY
    camZoom = CameraConfig.DEFAULT_ZOOM
    prevCamX = clampedX
    prevCamY = targetY
    prevCamZoom = camZoom
    camVelX = 0f
    camVelY = 0f
    camZoomVel = 0f
    shakeTrauma = 0f
  }

  fun addShake(intensity: Float, settings: GameSettings) {
    if (settings.reducedScreenShake || intensity <= 0f) return
    val scaled = intensity * settings.cameraShakeIntensity.coerceIn(0f, 1.8f)
    shakeTrauma = maxOf(shakeTrauma, scaled).coerceIn(0f, 1.0f)
  }

  fun renderCamX(alpha: Float): Float = prevCamX + (camX - prevCamX) * alpha
  fun renderCamY(alpha: Float): Float = prevCamY + (camY - prevCamY) * alpha
  fun renderCamZoom(alpha: Float): Float = prevCamZoom + (camZoom - prevCamZoom) * alpha

  var shakeOffsetPxX: Float = 0f
    private set
  var shakeOffsetPxY: Float = 0f
    private set

  fun updateVisualShakeOffsetPx(timeSec: Float, pixelsPerMeter: Float, isPaused: Boolean = false) {
    if (isPaused || shakeTrauma <= 0.002f) {
      shakeOffsetPxX = 0f
      shakeOffsetPxY = 0f
      return
    }
    val safeTime = timeSec % 1000f
    val sq = shakeTrauma * shakeTrauma
    shakeOffsetPxX = sin(safeTime * 68f) * sq * pixelsPerMeter * 0.34f
    shakeOffsetPxY = cos(safeTime * 57f + 0.9f) * sq * pixelsPerMeter * 0.24f
  }

  fun computeVisualShakeOffsetPx(timeSec: Float, pixelsPerMeter: Float): Pair<Float, Float> {
    updateVisualShakeOffsetPx(timeSec, pixelsPerMeter, isPaused = false)
    return shakeOffsetPxX to shakeOffsetPxY
  }

  fun verticalSpanMeters(settings: GameSettings): Float =
    (CameraConfig.BASE_VERTICAL_SPAN_METERS * settings.cameraDistance.coerceIn(0.75f, 1.35f))
      .coerceIn(CameraConfig.MIN_VERTICAL_SPAN_METERS, CameraConfig.MAX_VERTICAL_SPAN_METERS)

  private fun visibleWidthMeters(verticalSpan: Float, zoom: Float): Float =
    (verticalSpan * viewportAspectRatio) / zoom.coerceAtLeast(0.5f)

  fun update(
    dt: Float,
    px: Float,
    py: Float,
    vx: Float,
    vy: Float,
    facingRight: Boolean,
    grounded: Boolean,
    playerState: PlayerState,
    enemies: List<Enemy>,
    minX: Float,
    maxX: Float,
    deathY: Float,
    settings: GameSettings,
  ) {
    if (dt <= 0f || !dt.isFinite()) return
    val safeDt = dt.coerceIn(0f, 0.05f)
    prevCamX = camX
    prevCamY = camY
    prevCamZoom = camZoom

    val camSens = settings.cameraSensitivity.coerceIn(0.6f, 1.5f)
    val spanY = verticalSpanMeters(settings)
    val visW = visibleWidthMeters(spanY, camZoom)

    // 1. Horizontal subtle dead-zone anchor (absorbs idle jitter/tiny turn adjustments)
    val isMovingFast = abs(vx) > 1.25f
    if (isMovingFast || facingRight != lastFacingRight) {
      deadZoneAnchorX = px
      lastFacingRight = facingRight
    } else {
      val dxFromAnchor = px - deadZoneAnchorX
      if (dxFromAnchor > CameraConfig.DEAD_ZONE_HALF_X_IDLE) {
        deadZoneAnchorX = px - CameraConfig.DEAD_ZONE_HALF_X_IDLE
      } else if (dxFromAnchor < -CameraConfig.DEAD_ZONE_HALF_X_IDLE) {
        deadZoneAnchorX = px + CameraConfig.DEAD_ZONE_HALF_X_IDLE
      }
    }

    // 2. Smooth velocity-scaled Look-Ahead System (preserve facing sightline on knockback/backflip)
    val keepFacingLookahead =
      playerState == PlayerState.HIT_REACTION ||
        playerState == PlayerState.KNOCKDOWN ||
        playerState == PlayerState.BACK_FLIP
    val dirSign =
      when {
        !keepFacingLookahead && abs(vx) > 1.1f -> if (vx > 0f) 1f else -1f
        else -> if (facingRight) 1f else -1f
      }
    val baseIdleLead = visW * CameraConfig.IDLE_LOOKAHEAD_RATIO
    val maxRunLead = visW * CameraConfig.MAX_RUN_LOOKAHEAD_RATIO
    val runExtra = (abs(vx) * CameraConfig.VELOCITY_LOOKAHEAD_GAIN).coerceIn(0f, maxRunLead - baseIdleLead)
    val desiredLead = dirSign * (baseIdleLead + runExtra)
    // Flip direction gradually without camera snapping
    val leadSmooth = (CameraConfig.LOOKAHEAD_SMOOTH_TIME / camSens).coerceIn(0.16f, 0.45f)
    smoothDampX(leadOffsetX, desiredLead, leadVelX, leadSmooth, safeDt)
    leadOffsetX = sdOutPos
    leadVelX = sdOutVel

    // 3. Single-Target, Multi-Enemy & Boss Combat Framing (computed without loop allocations)
    var activeBoss: Enemy? = null
    var nearbyEnemyCount = 0
    var threatSumX = 0f
    var singleEngagedEnemy: Enemy? = null
    var closestEngagedDist = Float.MAX_VALUE
    for (i in enemies.indices) {
      val e = enemies[i]
      if (e.aiState == EnemyAIState.DEFEATED) continue
      val distX = abs(e.x - px)
      val distY = abs(e.y - py)
      if (e.type.isBoss && distX < CameraConfig.BOSS_DETECT_RADIUS_X && distY < 6.5f) {
        activeBoss = e
      }
      if (distX < CameraConfig.COMBAT_THREAT_RADIUS_X && distY < CameraConfig.COMBAT_THREAT_RADIUS_Y) {
        nearbyEnemyCount++
        threatSumX += e.x
        if (distX < CameraConfig.SINGLE_THREAT_RADIUS_X &&
          e.aiState != EnemyAIState.PATROL &&
          e.aiState != EnemyAIState.IDLE &&
          distX < closestEngagedDist
        ) {
          closestEngagedDist = distX
          singleEngagedEnemy = e
        }
      }
    }

    var desiredCombatBias =
      when {
        activeBoss != null -> {
          val bossOffset = (activeBoss.x - px) * CameraConfig.BOSS_MIDPOINT_WEIGHT
          bossOffset.coerceIn(-visW * 0.22f, visW * 0.22f)
        }
        nearbyEnemyCount >= 2 -> {
          val centroid = threatSumX / nearbyEnemyCount
          (centroid - px).coerceIn(-CameraConfig.MAX_MULTI_ENEMY_BIAS_X, CameraConfig.MAX_MULTI_ENEMY_BIAS_X)
        }
        singleEngagedEnemy != null -> {
          ((singleEngagedEnemy.x - px) * CameraConfig.SINGLE_ENEMY_BIAS_WEIGHT)
            .coerceIn(-CameraConfig.MAX_SINGLE_ENEMY_BIAS_X, CameraConfig.MAX_SINGLE_ENEMY_BIAS_X)
        }
        else -> 0f
      }
    // Preserve forward gap visibility when sprinting directly away from trailing enemies
    if (activeBoss == null && playerState == PlayerState.SPRINT && desiredCombatBias * dirSign < 0f) {
      desiredCombatBias *= 0.35f
    }
    smoothDampX(combatBiasX, desiredCombatBias, combatBiasVelX, CameraConfig.COMBAT_BIAS_SMOOTH_TIME, safeDt)
    combatBiasX = sdOutPos
    combatBiasVelX = sdOutVel

    // 4. Vertical Dead Zone, Traversal & Grounded Platform Stability
    val isClimbingOrLedge =
      playerState == PlayerState.CLIMBING ||
        playerState == PlayerState.LEDGE_GRAB ||
        playerState == PlayerState.LEDGE_CLIMB
    if (grounded || isClimbingOrLedge) {
      val diffY = py - verticalAnchorY
      val justLanded = !wasGrounded && grounded
      if (justLanded || abs(diffY) > CameraConfig.GROUND_STEP_THRESHOLD_Y || isClimbingOrLedge) {
        verticalAnchorY = py
      }
    } else {
      val diffY = py - verticalAnchorY
      if (diffY > CameraConfig.DEAD_ZONE_UP_Y) {
        verticalAnchorY = py - CameraConfig.DEAD_ZONE_UP_Y
      } else if (diffY < -CameraConfig.DEAD_ZONE_DOWN_Y) {
        verticalAnchorY = py + CameraConfig.DEAD_ZONE_DOWN_Y
      }
    }
    wasGrounded = grounded

    val stanceOffsetY =
      when (playerState) {
        PlayerState.CROUCH, PlayerState.CRAWL, PlayerState.SLIDE, PlayerState.SLIDE_ATTACK, PlayerState.DIVE_ROLL -> -0.18f
        PlayerState.LANDING_ROLL, PlayerState.HARD_RECOVERY -> -0.12f
        else -> 0f
      }
    val fallLookDown = if (!grounded && !isClimbingOrLedge && vy < -4.0f) (vy * 0.045f).coerceIn(-0.55f, 0f) else 0f
    val riseLookUp = if (!grounded && !isClimbingOrLedge && vy > 4.5f) (vy * 0.035f).coerceIn(0f, 0.38f) else 0f

    val baseFocusOffsetY = spanY * CameraConfig.FOOT_ANCHOR_VERTICAL_RATIO
    val rawTargetY = verticalAnchorY + baseFocusOffsetY + stanceOffsetY + fallLookDown + riseLookUp

    // 5. Dynamic Zoom (never reacts abruptly to single attack swings)
    val isAcrobaticAir =
      !grounded &&
        !isClimbingOrLedge &&
        (playerState in CameraConfig.ACROBATIC_AIR_STATES || py > 3.2f || vy > 5.5f)
    val targetZoom =
      when {
        activeBoss != null -> CameraConfig.BOSS_ZOOM
        isAcrobaticAir -> CameraConfig.ACROBATIC_AIR_ZOOM
        nearbyEnemyCount >= 2 -> (0.805f - (nearbyEnemyCount - 2).coerceAtMost(3) * 0.015f).coerceAtLeast(CameraConfig.MULTI_ENEMY_MIN_ZOOM)
        playerState == PlayerState.WALL_RUN -> CameraConfig.WALL_RUN_ZOOM
        playerState == PlayerState.SPRINT -> CameraConfig.SPRINT_ZOOM
        else -> CameraConfig.DEFAULT_ZOOM
      }

    smoothDampX(camZoom, targetZoom, camZoomVel, CameraConfig.ZOOM_SMOOTH_TIME, safeDt)
    camZoom = sdOutPos.coerceIn(CameraConfig.MIN_ZOOM, CameraConfig.MAX_ZOOM)
    camZoomVel = sdOutVel

    val smoothXTime = (0.095f / camSens).coerceIn(0.06f, 0.16f)
    val smoothYTime = ((if (grounded || isClimbingOrLedge) CameraConfig.GROUND_Y_SMOOTH_TIME else CameraConfig.AIR_Y_SMOOTH_TIME) / camSens).coerceIn(0.10f, 0.28f)

    // 6. Clamp targets against level boundaries + player safe-screen visibility
    val velocityFeedForward = vx * smoothXTime * 0.65f
    val effectiveLead =
      if (activeBoss != null) {
        leadOffsetX * 0.55f + combatBiasX + velocityFeedForward * 0.5f
      } else {
        leadOffsetX + combatBiasX * 0.65f + velocityFeedForward
      }
    val rawTargetX = deadZoneAnchorX + effectiveLead
    val targetX = clampCamX(rawTargetX, px, minX, maxX, spanY, camZoom)
    val targetY = clampCamY(rawTargetY, py, deathY, spanY, camZoom)

    smoothDampX(camX, targetX, camVelX, smoothXTime, safeDt)
    val nextX = clampCamX(sdOutPos, px, minX, maxX, spanY, camZoom)
    camVelX = if (nextX != sdOutPos) 0f else sdOutVel
    camX = nextX

    smoothDampX(camY, targetY, camVelY, smoothYTime, safeDt)
    val nextY = clampCamY(sdOutPos, py, deathY, spanY, camZoom)
    camVelY = if (nextY != sdOutPos) 0f else sdOutVel
    camY = nextY

    // 7. Decay shake independently of tracking
    shakeTrauma = (shakeTrauma - safeDt * CameraConfig.SHAKE_DECAY_RATE).coerceAtLeast(0f)
  }

  private fun clampCamX(
    candidateX: Float,
    playerX: Float,
    minX: Float,
    maxX: Float,
    verticalSpan: Float,
    zoom: Float,
  ): Float {
    val worldLeft = minX - 0.8f
    val worldRight = maxX + 0.8f
    val halfVisW = visibleWidthMeters(verticalSpan, zoom) * 0.5f

    // Clamp strictly inside world boundaries so empty void past level edges is never exposed
    val worldMinCamX = worldLeft + halfVisW
    val worldMaxCamX = worldRight - halfVisW
    if (worldMinCamX > worldMaxCamX) {
      val worldCenter = (worldLeft + worldRight) * 0.5f
      val maxPlayerOffset = halfVisW * 0.82f
      return if (abs(playerX - worldCenter) > maxPlayerOffset) {
        if (playerX > worldCenter) playerX - maxPlayerOffset else playerX + maxPlayerOffset
      } else {
        worldCenter
      }
    }

    var clamped = candidateX.coerceIn(worldMinCamX, worldMaxCamX)

    // Guarantee player remains inside safe visible horizontal viewport bounds [16%, 84%]
    val maxPlayerOffset = halfVisW * 0.68f
    if (abs(playerX - clamped) > maxPlayerOffset) {
      clamped =
        if (playerX > clamped + maxPlayerOffset) {
          (playerX - maxPlayerOffset).coerceIn(worldMinCamX, worldMaxCamX)
        } else {
          (playerX + maxPlayerOffset).coerceIn(worldMinCamX, worldMaxCamX)
        }
    }
    return clamped
  }

  private fun clampCamY(
    candidateY: Float,
    playerY: Float,
    deathY: Float,
    verticalSpan: Float,
    zoom: Float,
  ): Float {
    val halfVisH = (verticalSpan / zoom.coerceAtLeast(0.5f)) * 0.5f
    val floorCamMinY = deathY + halfVisH + 2.0f
    var clamped = maxOf(candidateY, floorCamMinY)
    // Keep player inside vertical safe bounds [18%, 85%]
    val maxAbovePlayer = halfVisH * 0.68f
    val maxBelowPlayer = halfVisH * 0.56f
    if (clamped < playerY - maxBelowPlayer) clamped = playerY - maxBelowPlayer
    if (clamped > playerY + maxAbovePlayer) clamped = playerY + maxAbovePlayer
    return clamped
  }

  // Scratch scalars to avoid Pair allocations per frame
  private var sdOutPos = 0f
  private var sdOutVel = 0f

  private fun smoothDampX(
    current: Float,
    target: Float,
    currentVelocity: Float,
    smoothTime: Float,
    dt: Float,
  ) {
    val st = smoothTime.coerceAtLeast(0.01f)
    val omega = 2f / st
    val x = omega * dt
    val expFactor = 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x)
    val change = current - target
    val temp = (currentVelocity + omega * change) * dt
    val nextVelocity = (currentVelocity - omega * temp) * expFactor
    val nextPos = target + (change + temp) * expFactor
    sdOutPos = nextPos
    sdOutVel = nextVelocity
  }
}
