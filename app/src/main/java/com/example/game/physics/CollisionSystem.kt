package com.example.game.physics

import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class CollisionResult(
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  var grounded: Boolean,
  var wallContactDir: Int,
  var ceilingContact: Boolean,
  var groundPlatformId: String? = null,
  var impactVy: Float = 0f,
  var wallImpactVx: Float = 0f,
)

object CollisionSystem {

  private fun isOneWayKind(kind: PlatformKind): Boolean =
    kind == PlatformKind.FIRE_ESCAPE || kind == PlatformKind.BRIDGE || kind == PlatformKind.PIPE_WALKWAY

  private fun isSolidWallKind(kind: PlatformKind): Boolean =
    kind == PlatformKind.ROOFTOP || kind == PlatformKind.WALL_PILLAR

  /**
   * Returns true if the body box `[centerX - bodyHalfW, centerX + bodyHalfW] x [footY + 0.02, footY + bodyHeight - STEP_HEADROOM_MARGIN]`
   * is free of solid walls, solid ceilings, and active obstacles. Zero per-frame allocations.
   */
  fun hasClearBodyBox(
    centerX: Float,
    footY: Float,
    halfWidth: Float,
    bodyHeight: Float,
    platforms: List<Platform>,
    obstacles: List<Obstacle>,
    ignoreVaultObstacles: Boolean = false,
    vaultingObstacleId: String? = null,
  ): Boolean {
    val boxLeft = centerX - halfWidth + 0.01f
    val boxRight = centerX + halfWidth - 0.01f
    val boxBottom = footY + 0.02f
    val boxTop = footY + bodyHeight - PhysicsConfig.STEP_HEADROOM_MARGIN
    if (boxRight <= boxLeft || boxTop <= boxBottom) return true

    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind == PlatformKind.LADDER) continue
      if (boxRight <= p.left || boxLeft >= p.right) continue
      if (isSolidWallKind(p.kind)) {
        if (boxTop > p.bottom + 0.01f && boxBottom < p.top - 0.01f) {
          return false
        }
      } else if (!isOneWayKind(p.kind)) {
        // Solid non-wall platforms (e.g. CRANE_MOVING) block ceilings/interiors too
        if (boxTop > p.bottom + 0.01f && boxBottom < p.top - 0.01f) {
          return false
        }
      }
    }

    for (i in obstacles.indices) {
      val obs = obstacles[i]
      if (obs.destroyed) continue
      if (vaultingObstacleId != null) {
        if (obs.id == vaultingObstacleId) continue
      } else if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
        continue
      }
      val obsTop = obs.y + obs.height
      if (boxRight > obs.x && boxLeft < obs.x + obs.width && boxTop > obs.y + 0.01f && boxBottom < obsTop - 0.01f) {
        return false
      }
    }
    return true
  }

  /**
   * Finds the highest walkable platform whose top surface supports the horizontal foot envelope `[testX - footHalfWidth, testX + footHalfWidth]`
   * within `[footY - toleranceDown, footY + toleranceUp]`. Zero per-frame allocations.
   */
  fun findHighestSupportPlatform(
    testX: Float,
    footY: Float,
    footHalfWidth: Float,
    platforms: List<Platform>,
    toleranceUp: Float = 0.14f,
    toleranceDown: Float = 0.14f,
    excludeOneWay: Boolean = false,
  ): Platform? {
    var best: Platform? = null
    var bestTop = -Float.MAX_VALUE
    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind == PlatformKind.LADDER) continue
      if (excludeOneWay && isOneWayKind(p.kind)) continue
      if (testX + footHalfWidth > p.left && testX - footHalfWidth < p.right) {
        if (p.top >= footY - toleranceDown && p.top <= footY + toleranceUp && p.top > bestTop) {
          bestTop = p.top
          best = p
        }
      }
    }
    return best
  }

  /**
   * Continuous substepping AABB character movement solver with bounded stair/step traversal,
   * highest-surface ground selection, and headroom-verified solid wall/platform/obstacle resolution.
   */
  fun stepCharacterPhysics(
    startX: Float,
    startY: Float,
    startVx: Float,
    startVy: Float,
    halfWidth: Float,
    bodyHeight: Float,
    dt: Float,
    minX: Float,
    maxX: Float,
    platforms: List<Platform>,
    obstacles: List<Obstacle>,
    dropThroughOneWay: Boolean = false,
    ignoreVaultObstacles: Boolean = false,
    recordWallOnRooftop: Boolean = false,
    wasGrounded: Boolean = false,
    vaultingObstacleId: String? = null,
  ): CollisionResult {
    var x = startX
    var y = startY
    var vx = startVx
    var vy = startVy
    var grounded = false
    var stepGrounded = wasGrounded
    var wallContactDir = 0
    var ceilingContact = false
    var groundPlatformId: String? = null
    var maxImpactVy = 0f
    var maxWallImpactVx = 0f

    val totalDx = vx * dt
    val totalDy = vy * dt
    val dist = hypot(totalDx, totalDy)
    val subSteps = ceil(dist / PhysicsConfig.MAX_SUBSTEP_DISPLACEMENT).toInt().coerceIn(1, 16)
    val subDt = dt / subSteps
    val footHalfW = (halfWidth - 0.02f).coerceAtLeast(0.14f)

    for (step in 0 until subSteps) {
      val prevX = x
      val preSubVy = vy
      val canAttemptStepUp = stepGrounded && preSubVy <= 0.05f && !dropThroughOneWay

      x = (x + vx * subDt).coerceIn(minX, maxX)
      if (x <= minX + 0.0001f && vx < 0f) {
        maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
        vx = 0f
      } else if (x >= maxX - 0.0001f && vx > 0f) {
        maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
        vx = 0f
      }

      // Controlled Step-Up pass for stairs & low raised platform edges (0 < deltaY <= MAX_STEP_UP_HEIGHT)
      var steppedUpThisSubstep = false
      if (canAttemptStepUp && abs(vx) > 0.001f) {
        var bestCandTop = -Float.MAX_VALUE
        var bestCandLeft = 0f
        var bestCandRight = 0f
        var foundCand = false

        for (i in platforms.indices) {
          val p = platforms[i]
          if (p.kind == PlatformKind.LADDER) continue
          if (dropThroughOneWay && isOneWayKind(p.kind)) continue
          val deltaY = p.top - y
          if (deltaY < PhysicsConfig.MIN_STEP_UP_HEIGHT || deltaY > PhysicsConfig.MAX_STEP_UP_HEIGHT) continue
          if (y + bodyHeight <= p.bottom + 0.02f) continue
          if (x + halfWidth <= p.left || x - halfWidth >= p.right) continue

          val enteringFromLeft = vx > 0f && prevX + footHalfW <= p.left + 0.10f && x + halfWidth > p.left
          val enteringFromRight = vx < 0f && prevX - footHalfW >= p.right - 0.10f && x - halfWidth < p.right
          if ((enteringFromLeft || enteringFromRight) && p.top > bestCandTop) {
            bestCandTop = p.top
            bestCandLeft = p.left
            bestCandRight = p.right
            foundCand = true
          }
        }

        for (i in obstacles.indices) {
          val obs = obstacles[i]
          if (obs.destroyed || obs.kind == ObstacleKind.SLIDE_OVERHEAD) continue
          if (vaultingObstacleId != null) {
            if (obs.id == vaultingObstacleId) continue
          } else if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
            continue
          }
          val obsTop = obs.y + obs.height
          val deltaY = obsTop - y
          if (deltaY < PhysicsConfig.MIN_STEP_UP_HEIGHT || deltaY > PhysicsConfig.MAX_STEP_UP_HEIGHT) continue
          if (y + bodyHeight <= obs.y + 0.02f) continue
          if (x + halfWidth <= obs.x || x - halfWidth >= obs.x + obs.width) continue

          val enteringFromLeft = vx > 0f && prevX + footHalfW <= obs.x + 0.10f && x + halfWidth > obs.x
          val enteringFromRight = vx < 0f && prevX - footHalfW >= (obs.x + obs.width) - 0.10f && x - halfWidth < obs.x + obs.width
          if ((enteringFromLeft || enteringFromRight) && obsTop > bestCandTop) {
            bestCandTop = obsTop
            bestCandLeft = obs.x
            bestCandRight = obs.x + obs.width
            foundCand = true
          }
        }

        if (foundCand) {
          var stepTestX = x
          if (vx > 0f && stepTestX + footHalfW <= bestCandLeft) {
            stepTestX = minOf(maxX, bestCandLeft - footHalfW + 0.004f)
          } else if (vx < 0f && stepTestX - footHalfW >= bestCandRight) {
            stepTestX = maxOf(minX, bestCandRight + footHalfW - 0.004f)
          }
          val hasSupportAtTestX = stepTestX + footHalfW > bestCandLeft && stepTestX - footHalfW < bestCandRight
          if (hasSupportAtTestX && hasClearBodyBox(stepTestX, bestCandTop, halfWidth, bodyHeight, platforms, obstacles, ignoreVaultObstacles, vaultingObstacleId)) {
            x = stepTestX
            y = bestCandTop
            if (vy > 0f) vy = 0f
            steppedUpThisSubstep = true
          }
        }
      }

      // Horizontal pass against solid walls & solid obstacles at current Y
      val pBottom = y + 0.02f
      val pTop = y + bodyHeight
      for (i in platforms.indices) {
        val p = platforms[i]
        if (!isSolidWallKind(p.kind)) continue
        if (pTop > p.bottom + 0.02f && pBottom < p.top - 0.02f) {
          val movingRightIntoWall = vx > 0f && prevX + halfWidth <= p.left + 0.08f && x + halfWidth > p.left
          val movingLeftIntoWall = vx < 0f && prevX - halfWidth >= p.right - 0.08f && x - halfWidth < p.right
          val overlapping = x + halfWidth > p.left && x - halfWidth < p.right

          if (movingRightIntoWall || (overlapping && abs((prevX + halfWidth) - p.left) <= abs((prevX - halfWidth) - p.right))) {
            x = p.left - halfWidth
            maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
            vx = 0f
            if (p.kind == PlatformKind.WALL_PILLAR || recordWallOnRooftop) {
              wallContactDir = 1
            }
          } else if (movingLeftIntoWall || overlapping) {
            x = p.right + halfWidth
            maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
            vx = 0f
            if (p.kind == PlatformKind.WALL_PILLAR || recordWallOnRooftop) {
              wallContactDir = -1
            }
          }
        }
      }

      for (i in obstacles.indices) {
        val obs = obstacles[i]
        if (obs.destroyed) continue
        if (vaultingObstacleId != null) {
          if (obs.id == vaultingObstacleId) continue
        } else if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
          continue
        }
        val obsTop = obs.y + obs.height
        if (pTop > obs.y + 0.02f && pBottom < obsTop - 0.02f) {
          if (x + halfWidth > obs.x && x - halfWidth < obs.x + obs.width) {
            val leftPen = abs((prevX + halfWidth) - obs.x)
            val rightPen = abs((prevX - halfWidth) - (obs.x + obs.width))
            if (leftPen <= rightPen) {
              x = obs.x - halfWidth
            } else {
              x = obs.x + obs.width + halfWidth
            }
            maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
            vx = 0f
          }
        }
      }

      // Vertical pass (continuous floor & ceiling resolution, highest valid surface priority)
      val prevY = y
      y += vy * subDt
      var subGrounded = false
      var bestGroundTop = -Float.MAX_VALUE
      var bestGroundId: String? = null

      for (i in platforms.indices) {
        val p = platforms[i]
        if (p.kind == PlatformKind.LADDER) continue
        val isOneWay = isOneWayKind(p.kind)
        if (dropThroughOneWay && isOneWay) continue
        if (x + footHalfW <= p.left || x - footHalfW >= p.right) continue

        // Floor landing check: crossed top edge while descending (or resting inside skin tolerance)
        if (vy <= 0f && prevY >= p.top - 0.16f && y <= p.top + PhysicsConfig.GROUND_SKIN) {
          if (!subGrounded || p.top >= bestGroundTop) {
            maxImpactVy = minOf(maxImpactVy, vy)
            bestGroundTop = p.top
            bestGroundId = p.id
            y = p.top
            vy = 0f
            subGrounded = true
          }
        } else if (!isOneWay && vy > 0f && prevY + bodyHeight <= p.bottom + 0.16f && y + bodyHeight >= p.bottom) {
          // Ceiling check for solid platforms (never snap onto one-way undersides)
          // Corner forgiveness: if character's center is very close to left/right edge, nudge past corner
          val leftOverlap = (x + footHalfW) - p.left
          val rightOverlap = p.right - (x - footHalfW)
          if (leftOverlap in 0.001f..0.10f && p.bottom > prevY + bodyHeight - 0.06f) {
            x = p.left - footHalfW - 0.01f
          } else if (rightOverlap in 0.001f..0.10f && p.bottom > prevY + bodyHeight - 0.06f) {
            x = p.right + footHalfW + 0.01f
          } else {
            y = p.bottom - bodyHeight
            vy = 0f
            ceilingContact = true
          }
        }
      }

      for (i in obstacles.indices) {
        val obs = obstacles[i]
        if (obs.destroyed) continue
        val obsTop = obs.y + obs.height
        if (x + footHalfW <= obs.x || x - footHalfW >= obs.x + obs.width) continue

        if (obs.kind == ObstacleKind.SLIDE_OVERHEAD) {
          if (vy > 0f && prevY + bodyHeight <= obs.y + 0.16f && y + bodyHeight >= obs.y) {
            y = obs.y - bodyHeight
            vy = 0f
            ceilingContact = true
          }
          continue
        }

        if (vaultingObstacleId != null) {
          if (obs.id == vaultingObstacleId) continue
        } else if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
          continue
        }
        if (vy <= 0f && prevY >= obsTop - 0.16f && y <= obsTop + PhysicsConfig.GROUND_SKIN) {
          if (!subGrounded || obsTop >= bestGroundTop) {
            maxImpactVy = minOf(maxImpactVy, vy)
            bestGroundTop = obsTop
            bestGroundId = obs.id
            y = obsTop
            vy = 0f
            subGrounded = true
          }
        }
      }

      // Controlled Step-Down ground snap for stairs & descending moving cranes (only when already grounded & not jumping/dropping)
      if (!subGrounded && !steppedUpThisSubstep && stepGrounded && preSubVy <= 0.05f && !dropThroughOneWay) {
        var snapTop = -Float.MAX_VALUE
        var snapId: String? = null
        var foundSnap = false

        for (i in platforms.indices) {
          val p = platforms[i]
          if (p.kind == PlatformKind.LADDER) continue
          if (x + footHalfW <= p.left || x - footHalfW >= p.right) continue
          val drop = prevY - p.top
          if (drop in 0.0001f..PhysicsConfig.MAX_STEP_UP_HEIGHT && p.top > snapTop) {
            snapTop = p.top
            snapId = p.id
            foundSnap = true
          }
        }
        for (i in obstacles.indices) {
          val obs = obstacles[i]
          if (obs.destroyed || obs.kind == ObstacleKind.SLIDE_OVERHEAD) continue
          if (vaultingObstacleId != null) {
            if (obs.id == vaultingObstacleId) continue
          } else if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
            continue
          }
          if (x + footHalfW <= obs.x || x - footHalfW >= obs.x + obs.width) continue
          val obsTop = obs.y + obs.height
          val drop = prevY - obsTop
          if (drop in 0.0001f..PhysicsConfig.MAX_STEP_UP_HEIGHT && obsTop > snapTop) {
            snapTop = obsTop
            snapId = obs.id
            foundSnap = true
          }
        }

        if (foundSnap && hasClearBodyBox(x, snapTop, halfWidth, bodyHeight, platforms, obstacles, ignoreVaultObstacles, vaultingObstacleId)) {
          y = snapTop
          vy = 0f
          subGrounded = true
          bestGroundId = snapId
        }
      }

      if (subGrounded) {
        groundPlatformId = bestGroundId
      }
      grounded = subGrounded
      stepGrounded = subGrounded
    }

    // Grounded contact stability check when vy == 0: always selects HIGHEST valid surface inside GROUND_SKIN
    if (!grounded && vy <= 0.001f && vy >= -0.05f) {
      var bestStableTop = -Float.MAX_VALUE
      var bestStableId: String? = null
      var foundStable = false

      for (i in platforms.indices) {
        val p = platforms[i]
        if (p.kind == PlatformKind.LADDER) continue
        if (dropThroughOneWay && isOneWayKind(p.kind)) continue
        if (x + footHalfW > p.left && x - footHalfW < p.right && abs(y - p.top) <= PhysicsConfig.GROUND_SKIN) {
          if (!foundStable || p.top > bestStableTop) {
            bestStableTop = p.top
            bestStableId = p.id
            foundStable = true
          }
        }
      }
      for (i in obstacles.indices) {
        val obs = obstacles[i]
        if (obs.destroyed || obs.kind == ObstacleKind.SLIDE_OVERHEAD) continue
        if (vaultingObstacleId != null) {
          if (obs.id == vaultingObstacleId) continue
        } else if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
          continue
        }
        val obsTop = obs.y + obs.height
        if (x + footHalfW > obs.x && x - footHalfW < obs.x + obs.width && abs(y - obsTop) <= PhysicsConfig.GROUND_SKIN) {
          if (!foundStable || obsTop > bestStableTop) {
            bestStableTop = obsTop
            bestStableId = obs.id
            foundStable = true
          }
        }
      }
      if (foundStable) {
        y = bestStableTop
        vy = 0f
        grounded = true
        groundPlatformId = bestStableId
      }
    }

    return CollisionResult(
      x = x,
      y = y,
      vx = vx,
      vy = vy,
      grounded = grounded,
      wallContactDir = wallContactDir,
      ceilingContact = ceilingContact,
      groundPlatformId = groundPlatformId,
      impactVy = maxImpactVy,
      wallImpactVx = maxWallImpactVx,
    )
  }

  /**
   * Checks if there is walkable floor directly ahead of an enemy so patrolling/repositioning
   * enemies don't blindly walk off lethal cliffs unless pushed by knockback physics.
   */
  fun hasGroundSupportAt(
    testX: Float,
    footY: Float,
    platforms: List<Platform>,
    toleranceDown: Float = 0.45f,
  ): Boolean {
    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind == PlatformKind.LADDER || p.kind == PlatformKind.HAZARD_ELECTRIC) continue
      if (testX in (p.left + 0.08f)..(p.right - 0.08f) &&
        p.top in (footY - toleranceDown)..(footY + PhysicsConfig.MAX_STEP_UP_HEIGHT + 0.02f)
      ) {
        return true
      }
    }
    return false
  }

  /**
   * Liang-Barsky ray/segment vs solid world AABB intersection.
   * Used both for AI line-of-sight and for weapon/strike wall occlusion.
   */
  fun isSegmentOccludedByWorld(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    platforms: List<Platform>,
  ): Boolean {
    for (p in platforms) {
      if (!isSolidWallKind(p.kind)) continue
      if (segmentIntersectsAabb(x1, y1, x2, y2, p.left, p.bottom, p.right, p.top)) {
        return true
      }
    }
    return false
  }

  fun segmentIntersectsAabb(
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    minX: Float,
    minY: Float,
    maxX: Float,
    maxY: Float,
  ): Boolean {
    val dx = x2 - x1
    val dy = y2 - y1
    var t0 = 0f
    var t1 = 1f

    if (abs(dx) < 1e-6f) {
      if (x1 < minX || x1 > maxX) return false
    } else {
      val invDx = 1f / dx
      var tx0 = (minX - x1) * invDx
      var tx1 = (maxX - x1) * invDx
      if (tx0 > tx1) {
        val tmp = tx0
        tx0 = tx1
        tx1 = tmp
      }
      if (tx0 > t0) t0 = tx0
      if (tx1 < t1) t1 = tx1
      if (t0 > t1) return false
    }

    if (abs(dy) < 1e-6f) {
      if (y1 < minY || y1 > maxY) return false
    } else {
      val invDy = 1f / dy
      var ty0 = (minY - y1) * invDy
      var ty1 = (maxY - y1) * invDy
      if (ty0 > ty1) {
        val tmp = ty0
        ty0 = ty1
        ty1 = tmp
      }
      if (ty0 > t0) t0 = ty0
      if (ty1 < t1) t1 = ty1
      if (t0 > t1) return false
    }

    return t0 <= t1
  }

  fun distanceSquaredPointToSegment(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
  ): Float {
    val abx = bx - ax
    val aby = by - ay
    val lenSq = abx * abx + aby * aby
    if (lenSq < 1e-6f) {
      val dx = px - ax
      val dy = py - ay
      return dx * dx + dy * dy
    }
    val t = (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
    val cx = ax + abx * t
    val cy = ay + aby * t
    val dx = px - cx
    val dy = py - cy
    return dx * dx + dy * dy
  }

  fun segmentDistanceToAabb(
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
    minX: Float,
    minY: Float,
    maxX: Float,
    maxY: Float,
  ): Float {
    if (segmentIntersectsAabb(ax, ay, bx, by, minX, minY, maxX, maxY)) return 0f

    val caX = ax.coerceIn(minX, maxX)
    val caY = ay.coerceIn(minY, maxY)
    var bestSq = (ax - caX) * (ax - caX) + (ay - caY) * (ay - caY)

    val cbX = bx.coerceIn(minX, maxX)
    val cbY = by.coerceIn(minY, maxY)
    val dB = (bx - cbX) * (bx - cbX) + (by - cbY) * (by - cbY)
    if (dB < bestSq) bestSq = dB

    val d0 = distanceSquaredPointToSegment(minX, minY, ax, ay, bx, by)
    if (d0 < bestSq) bestSq = d0
    val d1 = distanceSquaredPointToSegment(maxX, minY, ax, ay, bx, by)
    if (d1 < bestSq) bestSq = d1
    val d2 = distanceSquaredPointToSegment(minX, maxY, ax, ay, bx, by)
    if (d2 < bestSq) bestSq = d2
    val d3 = distanceSquaredPointToSegment(maxX, maxY, ax, ay, bx, by)
    if (d3 < bestSq) bestSq = d3

    return kotlin.math.sqrt(bestSq)
  }

  /**
   * Resolves horizontal overlap between living grounded enemies so they maintain realistic
   * spacing rather than stacking onto the exact same coordinate.
   */
  fun resolveEnemySeparation(enemies: List<Enemy>, dt: Float) {
    val count = enemies.size
    for (i in 0 until count) {
      val a = enemies[i]
      if (a.aiState == EnemyAIState.DEFEATED) continue
      for (j in i + 1 until count) {
        val b = enemies[j]
        if (b.aiState == EnemyAIState.DEFEATED) continue
        if (abs(a.y - b.y) > 1.2f) continue
        val minDist = (a.colliderHalfWidth + b.colliderHalfWidth) * 1.15f
        val dx = b.x - a.x
        val absDx = abs(dx)
        if (absDx < minDist) {
          val pushDir = if (dx >= 0f) 1f else -1f
          val overlap = minDist - absDx
          val totalMass = (a.mass + b.mass).coerceAtLeast(1f)
          val ratioA = b.mass / totalMass
          val ratioB = a.mass / totalMass
          val correction = min(overlap * 0.5f, PhysicsConfig.ENTITY_SEPARATION_STIFFNESS * dt * 0.1f)
          a.x -= pushDir * correction * ratioA
          b.x += pushDir * correction * ratioB
        }
      }
    }
  }

  fun playerHeightForState(state: PlayerState): Float =
    when (state) {
      PlayerState.SLIDE,
      PlayerState.SLIDE_ATTACK,
      PlayerState.CROUCH,
      PlayerState.REST_SIT,
      PlayerState.REST_LYING,
      PlayerState.CRAWL,
      PlayerState.DIVE_ROLL,
      PlayerState.REST_SIT -> 0.78f
      PlayerState.REST_LYING -> 0.42f
      PlayerState.LANDING_ROLL -> PhysicsConfig.PLAYER_LOW_HEIGHT
      PlayerState.VAULT,
      PlayerState.VAULT_TWO_HAND -> PhysicsConfig.PLAYER_VAULT_HEIGHT
      else -> PhysicsConfig.PLAYER_STAND_HEIGHT
    }
}
