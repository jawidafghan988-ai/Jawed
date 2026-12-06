package com.example.game.combat

import com.example.game.model.Difficulty
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.Obstacle
import com.example.game.model.Platform
import com.example.game.model.PlayerState
import com.example.game.physics.CollisionSystem
import com.example.game.physics.PhysicsConfig
import kotlin.math.abs
import kotlin.random.Random

interface CombatDirectorCallbacks {
  fun onEnemyAlertSound()
  fun onEnemySwingSound()
  fun onEnemyRangedFire(enemy: Enemy)
  fun onEnemyBossShockwave(enemy: Enemy, damage: Float, knockDir: Float)
  fun onEnemyMeleeActiveCheck(enemy: Enemy, def: EnemyAttackDefinition)
  fun onEnemyCallout(x: Float, y: Float, text: String, colorHex: Long)
  fun onEnemyWallSlam(enemy: Enemy, impactSpeed: Float)
}

class CombatDirector {

  companion object {
    const val MAX_CONCURRENT_MELEE_ATTACKERS: Int = 2

    private val ATTACK_EXECUTION_STATES =
      setOf(EnemyAIState.ATTACK_WINDUP, EnemyAIState.ATTACK_ACTIVE, EnemyAIState.ATTACK_RECOVERY)
    private val ENGAGEMENT_CANDIDATE_STATES =
      setOf(EnemyAIState.CHASE, EnemyAIState.APPROACH, EnemyAIState.STRAFE, EnemyAIState.FLANK)
    private val TOKEN_RELEASE_STATES =
      setOf(EnemyAIState.PATROL, EnemyAIState.STUNNED, EnemyAIState.KNOCKDOWN)
    private val NO_POISE_REGEN_STATES =
      setOf(EnemyAIState.STUNNED, EnemyAIState.KNOCKDOWN, EnemyAIState.DEFEATED)
    private val NO_GUARD_REGEN_STATES =
      setOf(EnemyAIState.BLOCK, EnemyAIState.STUNNED, EnemyAIState.KNOCKDOWN, EnemyAIState.GET_UP)
    private val PLAYER_WINDUP_STATES =
      setOf(PlayerState.ATTACK_1, PlayerState.ATTACK_2, PlayerState.ATTACK_3, PlayerState.HEAVY_ATTACK)
    private val WALL_SLAM_ELIGIBLE_STATES =
      setOf(EnemyAIState.STUNNED, EnemyAIState.KNOCKDOWN)
  }

  private val candidateBuffer = ArrayList<Enemy>(8)

  /**
   * Coordinates active attacker slots across engaged melee enemies so multiple enemies
   * flank, strafe, and pace their strikes rather than attacking simultaneously on the same frame.
   */
  fun assignAttackerTokens(enemies: List<Enemy>, playerX: Float, playerY: Float) {
    var activeAttackers = 0
    candidateBuffer.clear()

    for (i in enemies.indices) {
      val e = enemies[i]
      if (e.aiState == EnemyAIState.DEFEATED) {
        e.hasAttackerToken = false
        continue
      }
      if (e.type.isBoss) {
        e.hasAttackerToken = true
        continue
      }
      if (!e.type.isRanged && (e.hasAttackerToken || e.aiState in ATTACK_EXECUTION_STATES)) {
        activeAttackers++
      }
      if (abs(e.x - playerX) > 13f ||
        abs(e.y - playerY) >= 2.8f ||
        e.aiState in TOKEN_RELEASE_STATES ||
        e.aiState == EnemyAIState.INVESTIGATE ||
        e.aiState == EnemyAIState.SEARCH
      ) {
        e.hasAttackerToken = false
      }
      if (!e.hasAttackerToken) {
        e.flankSide = if (e.x >= playerX) 1 else -1
      }
      if (!e.type.isRanged &&
        !e.hasAttackerToken &&
        abs(e.y - playerY) < 2.8f &&
        abs(e.x - playerX) < 11f &&
        e.aiState in ENGAGEMENT_CANDIDATE_STATES
      ) {
        candidateBuffer.add(e)
      }
    }

    var remainingBudget = (MAX_CONCURRENT_MELEE_ATTACKERS - activeAttackers).coerceAtLeast(0)
    if (remainingBudget == 0 || candidateBuffer.isEmpty()) return

    // Sort small candidate list in-place by proximity to player
    for (i in 1 until candidateBuffer.size) {
      val key = candidateBuffer[i]
      val keyDist = abs(key.x - playerX)
      var j = i - 1
      while (j >= 0 && abs(candidateBuffer[j].x - playerX) > keyDist) {
        candidateBuffer[j + 1] = candidateBuffer[j]
        j--
      }
      candidateBuffer[j + 1] = key
    }

    for (i in candidateBuffer.indices) {
      if (remainingBudget <= 0) break
      candidateBuffer[i].hasAttackerToken = true
      remainingBudget--
    }
  }

  fun stepEnemies(
    enemies: MutableList<Enemy>,
    playerX: Float,
    playerY: Float,
    playerState: PlayerState,
    playerStateProgress: Float,
    playerFacingRight: Boolean,
    difficulty: Difficulty,
    minX: Float,
    maxX: Float,
    deathY: Float,
    platforms: List<Platform>,
    obstacles: List<Obstacle>,
    dt: Float,
    rng: Random,
    callbacks: CombatDirectorCallbacks,
    playerAttackId: Int = -1,
  ) {
    assignAttackerTokens(enemies, playerX, playerY)

    for (e in enemies) {
      e.prevX = e.x
      e.prevY = e.y

      if (e.hitStopTimer > 0f) {
        e.hitStopTimer = (e.hitStopTimer - dt).coerceAtLeast(0f)
        continue
      }

      e.animTime += dt
      if (e.hitFlashTimer > 0f) e.hitFlashTimer = (e.hitFlashTimer - dt).coerceAtLeast(0f)
      if (e.attackCooldown > 0f) e.attackCooldown = (e.attackCooldown - dt).coerceAtLeast(0f)
      if (e.dodgeCooldown > 0f) e.dodgeCooldown = (e.dodgeCooldown - dt).coerceAtLeast(0f)
      if (e.reactionCooldown > 0f) e.reactionCooldown = (e.reactionCooldown - dt).coerceAtLeast(0f)

      if (e.poiseRegenDelay > 0f) {
        e.poiseRegenDelay = (e.poiseRegenDelay - dt).coerceAtLeast(0f)
      } else if (e.poise < e.maxPoise && e.aiState !in NO_POISE_REGEN_STATES) {
        e.poise = (e.poise + 18f * dt).coerceAtMost(e.maxPoise)
      }
      if (e.aiState !in NO_GUARD_REGEN_STATES && e.guardStability < 100f) {
        e.guardStability = (e.guardStability + 22f * dt).coerceAtMost(100f)
      }

      if (e.aiState == EnemyAIState.DEFEATED) {
        e.vx = PhysicsConfig.expDamp(e.vx, PhysicsConfig.KNOCKBACK_GROUND_DAMPING, dt)
        applyEnemyPhysicsStep(e, dt, minX, maxX, deathY, platforms, obstacles, callbacks)
        continue
      }

      val dist = abs(playerX - e.x)
      val dy = abs(playerY - e.y)
      val dirToPlayer = if (playerX >= e.x) 1f else -1f
      val canSeePlayer =
        dy < 3.4f &&
          !CollisionSystem.isSegmentOccludedByWorld(e.x, e.y + 1.15f, playerX, playerY + 1.0f, platforms)

      val playerAttackingWindup =
        playerState in PLAYER_WINDUP_STATES &&
          playerStateProgress in 0.02f..0.48f

      when (e.aiState) {
        EnemyAIState.STUNNED -> {
          e.stateTimer -= dt
          e.vx = PhysicsConfig.expDamp(e.vx, if (e.grounded) PhysicsConfig.KNOCKBACK_GROUND_DAMPING else PhysicsConfig.KNOCKBACK_AIR_DAMPING, dt)
          if (e.stateTimer <= 0f && (e.grounded || e.stateTimer <= -0.5f)) {
            e.poise = e.maxPoise * 0.6f
            setEnemyState(e, EnemyAIState.CHASE, 0f)
          }
        }

        EnemyAIState.KNOCKDOWN -> {
          e.stateTimer -= dt
          e.vx = PhysicsConfig.expDamp(e.vx, if (e.grounded) 7.2f else 1.1f, dt)
          if (e.stateTimer <= 0f && e.grounded) {
            setEnemyState(e, EnemyAIState.GET_UP, 0.36f)
            e.vx = 0f
          }
        }

        EnemyAIState.GET_UP -> {
          e.stateTimer -= dt
          e.vx = 0f
          if (e.stateTimer <= 0f) {
            e.poise = e.maxPoise
            e.guardStability = 100f
            setEnemyState(e, EnemyAIState.CHASE, 0f)
          }
        }

        EnemyAIState.DODGE -> {
          e.stateTimer -= dt
          e.vx = PhysicsConfig.expDamp(e.vx, 2.2f, dt)
          if (e.stateTimer <= 0f) {
            setEnemyState(e, EnemyAIState.CHASE, 0f)
          }
        }

        EnemyAIState.BLOCK, EnemyAIState.PARRY -> {
          e.stateTimer -= dt
          e.facingRight = dirToPlayer > 0f
          e.vx = PhysicsConfig.expDamp(e.vx, 9.5f, dt)
          if (e.stateTimer <= 0f) {
            if (e.type == EnemyType.DEFENSIVE_FIGHTER && e.grounded && dist < e.type.attackRange + 0.35f && e.attackCooldown <= 0f) {
              startEnemyAttack(e, isHeavy = false, difficulty = difficulty, callbacks = callbacks)
            } else {
              setEnemyState(e, EnemyAIState.CHASE, 0f)
            }
          }
        }

        EnemyAIState.BOSS_SLAM_WINDUP -> {
          e.stateTimer -= dt
          e.vx = 0f
          e.facingRight = dirToPlayer > 0f
          if (e.stateTimer <= 0f) {
            callbacks.onEnemyBossShockwave(e, 26f * difficulty.enemyDamageMult, dirToPlayer)
            setEnemyState(e, EnemyAIState.BOSS_RECOVERY, 1.05f)
          }
        }

        EnemyAIState.BOSS_RECOVERY -> {
          e.stateTimer -= dt
          e.vx = 0f
          if (e.stateTimer <= 0f) {
            e.attackCooldown = 0.75f
            setEnemyState(e, EnemyAIState.CHASE, 0f)
          }
        }

        EnemyAIState.ATTACK_WINDUP -> {
          e.stateTimer -= dt
          e.vx = PhysicsConfig.expDamp(e.vx, 9f, dt)
          if (e.stateTimer <= 0f) {
            val atkDef = AttackRegistry.forEnemy(e.type, e.activeAttackIsHeavy, e.bossPhase)
            setEnemyState(e, EnemyAIState.ATTACK_ACTIVE, atkDef.activeSeconds)
            e.hasDealtHitThisSwing = false
            e.activeAttackId = CombatSystem.allocateAttackId()
            if (e.type.isRanged) {
              e.vx = 0f
              callbacks.onEnemyRangedFire(e)
            } else {
              val lungeDir = if (e.facingRight) 1f else -1f
              e.vx = lungeDir * atkDef.lungeSpeed
              callbacks.onEnemySwingSound()
            }
          }
        }

        EnemyAIState.ATTACK_ACTIVE -> {
          e.stateTimer -= dt
          e.vx = PhysicsConfig.expDamp(e.vx, 5.5f, dt)
          val atkDef = AttackRegistry.forEnemy(e.type, e.activeAttackIsHeavy, e.bossPhase)
          if (!e.type.isRanged && !e.hasDealtHitThisSwing) {
            callbacks.onEnemyMeleeActiveCheck(e, atkDef)
          }
          if (e.stateTimer <= 0f) {
            setEnemyState(e, EnemyAIState.ATTACK_RECOVERY, atkDef.recoverySeconds)
          }
        }

        EnemyAIState.ATTACK_RECOVERY -> {
          e.stateTimer -= dt
          e.vx = PhysicsConfig.expDamp(e.vx, 10f, dt)
          if (e.stateTimer <= 0f) {
            val phaseMult = if (e.bossPhase == 2) 0.78f else 1f
            val baseCd = when {
              e.type.isBoss -> 0.85f
              e.type.isRanged -> 1.55f
              else -> 1.10f
            }
            e.attackCooldown = (baseCd * phaseMult) / difficulty.enemyAggressionMult
            if (e.type.isBoss && e.bossComboStage == 0 && e.bossPhase == 2 && dist < e.type.attackRange + 0.8f) {
              e.bossComboStage = 1
              startEnemyAttack(e, isHeavy = true, difficulty = difficulty, callbacks = callbacks)
            } else {
              e.bossComboStage = 0
              setEnemyState(e, EnemyAIState.CHASE, 0f)
            }
          }
        }

        EnemyAIState.PATROL, EnemyAIState.IDLE -> {
          if (e.patrolMaxX - e.patrolMinX < 0.25f) {
            e.vx = PhysicsConfig.expDamp(e.vx, 12f, dt)
          } else {
            val patrolSpeed = e.type.speed * 0.42f
            var desiredDir = if (e.facingRight) 1f else -1f
            if (e.x <= e.patrolMinX) desiredDir = 1f
            if (e.x >= e.patrolMaxX) desiredDir = -1f
            if (e.grounded && !CollisionSystem.hasGroundSupportAt(e.x + desiredDir * 0.55f, e.y, platforms)) {
              desiredDir = -desiredDir
            }
            e.facingRight = desiredDir > 0f
            e.vx = steerVelocity(e.vx, desiredDir * patrolSpeed, 18f, dt)
          }
          val suspiciousRange = if (e.type.isBoss) 16f else 12.2f
          if (dist < suspiciousRange && canSeePlayer) {
            setEnemyState(e, EnemyAIState.SUSPICIOUS, 0.45f)
            e.suspicionTimer = 0.45f
            e.lastKnownPlayerX = playerX
          }
        }

        EnemyAIState.SUSPICIOUS -> {
          e.vx = PhysicsConfig.expDamp(e.vx, 10f, dt)
          e.facingRight = dirToPlayer > 0f
          e.suspicionTimer -= dt
          if (canSeePlayer) e.lastKnownPlayerX = playerX
          if (canSeePlayer && (dist < 8.5f || e.suspicionTimer <= 0f)) {
            setEnemyState(e, EnemyAIState.CHASE, 0f)
            callbacks.onEnemyAlertSound()
          } else if (!canSeePlayer && e.suspicionTimer <= 0f) {
            setEnemyState(e, EnemyAIState.INVESTIGATE, 2.4f)
          } else if (dist > 15f) {
            setEnemyState(e, EnemyAIState.PATROL, 0f)
          }
        }

        EnemyAIState.INVESTIGATE -> {
          val toLast = e.lastKnownPlayerX - e.x
          val stepDir = if (toLast >= 0f) 1f else -1f
          e.facingRight = stepDir > 0f
          val canStep = !e.grounded || CollisionSystem.hasGroundSupportAt(e.x + stepDir * 0.55f, e.y, platforms)
          e.vx = if (canStep) steerVelocity(e.vx, stepDir * e.type.speed * 0.55f, 20f, dt) else 0f
          e.stateTimer -= dt
          if (canSeePlayer && dist < 13f) {
            setEnemyState(e, EnemyAIState.CHASE, 0f)
            callbacks.onEnemyAlertSound()
          } else if (abs(toLast) < 0.6f || e.stateTimer <= 0f) {
            setEnemyState(e, EnemyAIState.SEARCH, 1.6f)
          }
        }

        EnemyAIState.SEARCH -> {
          e.vx = PhysicsConfig.expDamp(e.vx, 10f, dt)
          e.stateTimer -= dt
          e.searchFlipTimer -= dt
          if (e.searchFlipTimer <= 0f) {
            e.facingRight = !e.facingRight
            e.searchFlipTimer = 0.55f
          }
          if (canSeePlayer && dist < 12f) {
            setEnemyState(e, EnemyAIState.CHASE, 0f)
            callbacks.onEnemyAlertSound()
          } else if (e.stateTimer <= 0f) {
            setEnemyState(e, EnemyAIState.PATROL, 0f)
          }
        }

        EnemyAIState.STRAFE, EnemyAIState.FLANK, EnemyAIState.RETREAT -> {
          e.facingRight = dirToPlayer > 0f
          e.stateTimer -= dt
          if (e.hasAttackerToken) {
            setEnemyState(e, EnemyAIState.CHASE, 0f)
          } else {
            val desiredDist =
              when {
                e.aiState == EnemyAIState.RETREAT -> 3.2f
                e.type.isRanged -> 6.5f
                else -> 2.8f
              }
            val moveDir =
              when {
                dist < desiredDist - 0.5f -> -dirToPlayer
                dist > desiredDist + 0.7f -> dirToPlayer
                else -> 0f
              }
            val canStep = moveDir == 0f || !e.grounded || CollisionSystem.hasGroundSupportAt(e.x + moveDir * 0.55f, e.y, platforms)
            e.vx = if (canStep) steerVelocity(e.vx, moveDir * e.type.speed * 0.68f, 18f, dt) else 0f
            if (e.stateTimer <= 0f || !canSeePlayer || dist > 15f) {
              setEnemyState(e, EnemyAIState.CHASE, 0f)
            }
          }
        }

        EnemyAIState.CHASE, EnemyAIState.APPROACH, EnemyAIState.ALERT -> {
          e.facingRight = dirToPlayer > 0f
          if (canSeePlayer) e.lastKnownPlayerX = playerX
          val phaseSpeed = if (e.bossPhase == 2) 1.2f else 1f

          // Context-aware defensive reaction evaluated once per incoming player attack (frame-rate independent)
          val playerInFront = CombatSystem.isWithinFrontalGuardArc(e.x, e.facingRight, playerX)
          if (playerAttackingWindup &&
            playerAttackId != -1 &&
            e.lastReactedPlayerAttackId != playerAttackId &&
            e.reactionCooldown <= 0f &&
            dist < 2.3f &&
            dy < 1.3f &&
            playerInFront &&
            e.grounded
          ) {
            e.lastReactedPlayerAttackId = playerAttackId
            e.reactionCooldown = 0.35f
            if ((e.type == EnemyType.ELITE_OPERATIVE || e.type == EnemyType.FAST_ATTACKER) && e.dodgeCooldown <= 0f && rng.nextFloat() < 0.42f) {
              setEnemyState(e, EnemyAIState.DODGE, 0.28f)
              e.dodgeCooldown = 2.4f
              e.vx = -dirToPlayer * 6.8f
              callbacks.onEnemyCallout(e.x, e.y + 1.9f, "EVADE", 0xFFFB923C)
              applyEnemyPhysicsStep(e, dt, minX, maxX, deathY, platforms, obstacles, callbacks)
              continue
            } else if ((e.type == EnemyType.DEFENSIVE_FIGHTER || e.type == EnemyType.ELITE_OPERATIVE) && e.guardStability > 25f && rng.nextFloat() < 0.38f) {
              setEnemyState(e, EnemyAIState.BLOCK, 0.55f)
              e.vx = 0f
              applyEnemyPhysicsStep(e, dt, minX, maxX, deathY, platforms, obstacles, callbacks)
              continue
            }
          }

          if (!canSeePlayer && dist > 4.5f && !e.type.isBoss) {
            setEnemyState(e, EnemyAIState.INVESTIGATE, 2.2f)
          } else if (e.type.isRanged) {
            val preferredMin = 4.2f
            val preferredMax = e.type.attackRange
            when {
              dist < preferredMin -> {
                val backDir = -dirToPlayer
                val canBack = !e.grounded || CollisionSystem.hasGroundSupportAt(e.x + backDir * 0.55f, e.y, platforms)
                e.vx = if (canBack) steerVelocity(e.vx, backDir * e.type.speed * 0.78f, 20f, dt) else 0f
              }
              dist > preferredMax -> {
                val canFwd = !e.grounded || CollisionSystem.hasGroundSupportAt(e.x + dirToPlayer * 0.55f, e.y, platforms)
                e.vx = if (canFwd) steerVelocity(e.vx, dirToPlayer * e.type.speed * difficulty.enemyAggressionMult, 20f, dt) else 0f
              }
              else -> {
                e.vx = PhysicsConfig.expDamp(e.vx, 12f, dt)
                if (e.grounded && e.attackCooldown <= 0f && canSeePlayer) {
                  setEnemyState(e, EnemyAIState.ATTACK_WINDUP, 0.46f / difficulty.enemyAggressionMult)
                }
              }
            }
          } else if (!e.hasAttackerToken && dist < 4.5f) {
            // Yield primary combat lane to token-holding teammates by strafing/holding tactical spacing
            setEnemyState(e, if (dist < 1.9f) EnemyAIState.RETREAT else EnemyAIState.STRAFE, 0.65f)
          } else if (dist > e.type.attackRange * 0.85f) {
            val canFwd = !e.grounded || CollisionSystem.hasGroundSupportAt(e.x + dirToPlayer * 0.55f, e.y, platforms)
            val targetVx = if (canFwd) dirToPlayer * e.type.speed * phaseSpeed * difficulty.enemyAggressionMult else 0f
            e.vx = steerVelocity(e.vx, targetVx, 22f, dt)
          } else {
            e.vx = PhysicsConfig.expDamp(e.vx, 12f, dt)
            if (e.grounded && e.attackCooldown <= 0f && dy < 1.6f) {
              if (e.type.isBoss && e.bossPhase == 2 && rng.nextFloat() < 0.36f) {
                setEnemyState(e, EnemyAIState.BOSS_SLAM_WINDUP, 0.68f)
                callbacks.onEnemyCallout(e.x, e.y + 2.4f, "SHOCKWAVE!", 0xFFF59E0B)
              } else if (e.type == EnemyType.DEFENSIVE_FIGHTER && e.guardStability > 35f && rng.nextFloat() < 0.25f) {
                setEnemyState(e, EnemyAIState.BLOCK, 0.68f)
              } else {
                val useHeavy = (e.type.isBoss && e.bossComboStage > 0) || (e.type == EnemyType.HEAVY_BRUISER)
                startEnemyAttack(e, isHeavy = useHeavy, difficulty = difficulty, callbacks = callbacks)
              }
            }
          }
          if (dist > 19f) setEnemyState(e, EnemyAIState.PATROL, 0f)
        }

        EnemyAIState.DEFEATED -> Unit
      }

      applyEnemyPhysicsStep(e, dt, minX, maxX, deathY, platforms, obstacles, callbacks)
    }

    // Separate overlapping enemies physically
    CollisionSystem.resolveEnemySeparation(enemies, dt)
  }

  private fun steerVelocity(currentVx: Float, targetVx: Float, accel: Float, dt: Float): Float {
    val diff = targetVx - currentVx
    val step = accel * dt
    return if (abs(diff) <= step) targetVx else currentVx + (if (diff > 0f) step else -step)
  }

  fun setEnemyState(e: Enemy, newState: EnemyAIState, duration: Float) {
    e.aiState = newState
    e.stateDuration = duration.coerceAtLeast(0f)
    e.stateTimer = e.stateDuration
    e.animTime = 0f
    e.hasPrevStrikeSample = false
    if (newState == EnemyAIState.SEARCH) {
      e.searchFlipTimer = 0.45f
    }
  }

  private fun startEnemyAttack(
    e: Enemy,
    isHeavy: Boolean,
    difficulty: Difficulty,
    callbacks: CombatDirectorCallbacks,
  ) {
    e.activeAttackIsHeavy = isHeavy
    val def = AttackRegistry.forEnemy(e.type, isHeavy, e.bossPhase)
    setEnemyState(e, EnemyAIState.ATTACK_WINDUP, def.windupSeconds / difficulty.enemyAggressionMult)
    if (isHeavy) {
      callbacks.onEnemyCallout(e.x, e.y + 2.0f * e.type.scale, "!", 0xFFFACC15)
    }
  }

  private fun applyEnemyPhysicsStep(
    e: Enemy,
    dt: Float,
    minX: Float,
    maxX: Float,
    deathY: Float,
    platforms: List<Platform>,
    obstacles: List<Obstacle>,
    callbacks: CombatDirectorCallbacks,
  ) {
    // Apply gravity & terminal velocity
    val gravMult = if (e.vy < 0f) PhysicsConfig.FALL_GRAVITY_MULT else 1f
    e.vy = (e.vy - PhysicsConfig.GRAVITY * gravMult * dt).coerceAtLeast(PhysicsConfig.TERMINAL_FALL_SPEED)

    val preStepVx = e.vx
    val res =
      CollisionSystem.stepCharacterPhysics(
        startX = e.x,
        startY = e.y,
        startVx = e.vx,
        startVy = e.vy,
        halfWidth = e.colliderHalfWidth,
        bodyHeight = e.colliderHeight,
        dt = dt,
        minX = minX,
        maxX = maxX,
        platforms = platforms,
        obstacles = obstacles,
        dropThroughOneWay = false,
        ignoreVaultObstacles = false,
        recordWallOnRooftop = true,
        wasGrounded = e.grounded,
      )

    e.x = res.x
    e.y = res.y
    e.vx = res.vx
    e.vy = res.vy
    e.grounded = res.grounded
    e.wallContactDir = res.wallContactDir

    // Wall-slam physics feedback when stunned/knocked enemy slams hard into a wall
    if (res.wallImpactVx >= PhysicsConfig.WALL_SLAM_SPEED_THRESHOLD &&
      e.aiState in WALL_SLAM_ELIGIBLE_STATES &&
      e.hp > 0f
    ) {
      callbacks.onEnemyWallSlam(e, res.wallImpactVx)
    } else if (preStepVx != 0f && res.wallContactDir != 0 && e.aiState == EnemyAIState.PATROL) {
      e.facingRight = res.wallContactDir < 0
    }

    // Safety floor bound when enemy drops into abyss
    if (e.y < deathY && e.aiState != EnemyAIState.DEFEATED) {
      e.hp = 0f
      e.aiState = EnemyAIState.DEFEATED
      e.stateTimer = 0.8f
    }
  }
}
