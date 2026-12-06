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
   * Continuous substepping AABB character movement solver.
   * Subdivides displacement whenever delta exceeds MAX_SUBSTEP_DISPLACEMENT so high-speed
   * dashes, falls, or knockbacks never tunnel through walls, floors, or ceilings.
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
  ): CollisionResult {
    var x = startX
    var y = startY
    var vx = startVx
    var vy = startVy
    var grounded = false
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

    for (step in 0 until subSteps) {
      val prevX = x
      x = (x + vx * subDt).coerceIn(minX, maxX)
      if (x <= minX + 0.0001f && vx < 0f) {
        maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
        vx = 0f
      } else if (x >= maxX - 0.0001f && vx > 0f) {
        maxWallImpactVx = maxOf(maxWallImpactVx, abs(vx))
        vx = 0f
      }

      // Horizontal pass against solid walls & solid obstacles
      val pBottom = y + 0.09f // slight step-up skin prevents floor seam catching
      val pTop = y + bodyHeight
      for (p in platforms) {
        if (!isSolidWallKind(p.kind)) continue
        if (pTop > p.bottom + 0.08f && pBottom < p.top - 0.08f) {
          val movingRightIntoWall = vx > 0f && prevX + halfWidth <= p.left + 0.14f && x + halfWidth > p.left
          val movingLeftIntoWall = vx < 0f && prevX - halfWidth >= p.right - 0.14f && x - halfWidth < p.right
          val overlapping = x + halfWidth > p.left && x - halfWidth < p.right

          if (movingRightIntoWall || (overlapping && abs(prevX - p.left) <= abs(prevX - p.right))) {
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

      for (obs in obstacles) {
        if (obs.destroyed) continue
        if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
          continue
        }
        val obsTop = obs.y + obs.height
        if (pTop > obs.y + 0.07f && pBottom < obsTop - 0.06f) {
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

      // Vertical pass (continuous floor & ceiling resolution)
      val prevY = y
      y += vy * subDt
      var subGrounded = false
      val footHalfW = (halfWidth - 0.02f).coerceAtLeast(0.14f)

      for (p in platforms) {
        if (p.kind == PlatformKind.LADDER) continue
        val isOneWay = isOneWayKind(p.kind)
        if (dropThroughOneWay && isOneWay) continue
        if (x + footHalfW <= p.left || x - footHalfW >= p.right) continue

        // Floor landing check: crossed top edge while descending (or resting inside tiny skin tolerance)
        if (vy <= 0f && prevY >= p.top - 0.16f && y <= p.top + PhysicsConfig.GROUND_SKIN) {
          if (!subGrounded || p.top >= y) {
            maxImpactVy = minOf(maxImpactVy, vy)
            y = p.top
            vy = 0f
            subGrounded = true
            groundPlatformId = p.id
          }
        } else if (!isOneWay && vy > 0f && prevY + bodyHeight <= p.bottom + 0.16f && y + bodyHeight >= p.bottom) {
          // Ceiling check for solid platforms (never snap onto one-way undersides)
          // Corner forgiveness: if character's center is very close to left/right edge and moving sideways, nudge past corner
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

      for (obs in obstacles) {
        if (obs.destroyed) continue
        val obsTop = obs.y + obs.height
        if (x + footHalfW <= obs.x || x - footHalfW >= obs.x + obs.width) continue

        if (obs.kind == ObstacleKind.SLIDE_OVERHEAD) {
          // Overhead duct has solid bottom ceiling edge blocking standing jump-ups
          if (vy > 0f && prevY + bodyHeight <= obs.y + 0.16f && y + bodyHeight >= obs.y) {
            y = obs.y - bodyHeight
            vy = 0f
            ceilingContact = true
          }
          continue
        }

        if (ignoreVaultObstacles && (obs.kind == ObstacleKind.VAULT_BARRIER || obs.kind == ObstacleKind.BREAKABLE_CRATE)) {
          continue
        }
        if (vy <= 0f && prevY >= obsTop - 0.16f && y <= obsTop + PhysicsConfig.GROUND_SKIN) {
          maxImpactVy = minOf(maxImpactVy, vy)
          y = obsTop
          vy = 0f
          subGrounded = true
          groundPlatformId = obs.id
        }
      }

      grounded = subGrounded
    }

    // Grounded contact stability check when vy == 0 so standing still keeps grounded=true consistently
    if (!grounded && vy <= 0.001f && vy >= -0.05f) {
      val footHalfW = (halfWidth - 0.02f).coerceAtLeast(0.14f)
      for (p in platforms) {
        if (p.kind == PlatformKind.LADDER) continue
        if (dropThroughOneWay && isOneWayKind(p.kind)) continue
        if (x + footHalfW > p.left && x - footHalfW < p.right && abs(y - p.top) <= PhysicsConfig.GROUND_SKIN) {
          y = p.top
          vy = 0f
          grounded = true
          groundPlatformId = p.id
          break
        }
      }
      if (!grounded) {
        for (obs in obstacles) {
          if (obs.destroyed || obs.kind == ObstacleKind.SLIDE_OVERHEAD) continue
          val obsTop = obs.y + obs.height
          if (x + footHalfW > obs.x && x - footHalfW < obs.x + obs.width && abs(y - obsTop) <= PhysicsConfig.GROUND_SKIN) {
            y = obsTop
            vy = 0f
            grounded = true
            groundPlatformId = obs.id
            break
          }
        }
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
    for (p in platforms) {
      if (p.kind == PlatformKind.LADDER || p.kind == PlatformKind.HAZARD_ELECTRIC) continue
      if (testX in (p.left + 0.08f)..(p.right - 0.08f) && p.top in (footY - toleranceDown)..(footY + 0.25f)) {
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

    val p = floatArrayOf(-dx, dx, -dy, dy)
    val q = floatArrayOf(x1 - minX, maxX - x1, y1 - minY, maxY - y1)

    for (i in 0 until 4) {
      val pi = p[i]
      val qi = q[i]
      if (abs(pi) < 1e-6f) {
        if (qi < 0f) return false
      } else {
        val t = qi / pi
        if (pi < 0f) {
          if (t > t1) return false
          if (t > t0) t0 = t
        } else {
          if (t < t0) return false
          if (t < t1) t1 = t
        }
      }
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
    val t = (((px - ax) * abx + (py - aby) * 0f + (py - ay) * aby) / lenSq).coerceIn(0f, 1f)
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
    // Sample closest points along segment (fast exact-enough check for small segments)
    var bestSq = Float.MAX_VALUE
    for (i in 0..4) {
      val t = i * 0.25f
      val sx = ax + (bx - ax) * t
      val sy = ay + (by - ay) * t
      val cx = sx.coerceIn(minX, maxX)
      val cy = sy.coerceIn(minY, maxY)
      val dSq = (sx - cx) * (sx - cx) + (sy - cy) * (sy - cy)
      if (dSq < bestSq) bestSq = dSq
    }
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
      PlayerState.CRAWL,
      PlayerState.DIVE_ROLL,
      PlayerState.LANDING_ROLL -> PhysicsConfig.PLAYER_LOW_HEIGHT
      else -> PhysicsConfig.PLAYER_STAND_HEIGHT
    }
}
