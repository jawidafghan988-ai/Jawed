package com.example.game.engine

import com.example.game.audio.SfxType
import com.example.game.audio.SoundEngine
import com.example.game.camera.CameraController
import com.example.game.combat.AttackDefinition
import com.example.game.combat.AttackInstance
import com.example.game.combat.AttackPhase
import com.example.game.combat.AttackRegistry
import com.example.game.combat.BufferedAction
import com.example.game.combat.CombatDirector
import com.example.game.combat.CombatDirectorCallbacks
import com.example.game.combat.CombatInputBuffer
import com.example.game.combat.CombatSystem
import com.example.game.combat.EnemyAttackDefinition
import com.example.game.combat.HitStopTier
import com.example.game.data.LevelData
import com.example.game.data.SaveManager
import com.example.game.model.ChapterMeta
import com.example.game.model.ChapterThemeColors
import com.example.game.model.Checkpoint
import com.example.game.model.Collectible
import com.example.game.model.CollectibleKind
import com.example.game.model.DebugBox
import com.example.game.model.DebugSegment
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.FloatingCallout
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.model.MissionObjective
import com.example.game.model.MotionTrailSample
import com.example.game.model.Obstacle
import com.example.game.model.ObstacleKind
import com.example.game.model.Particle
import com.example.game.model.PhysicsDebugSnapshot
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.model.Projectile
import com.example.game.model.SaveData
import com.example.game.model.TutorialPrompt
import com.example.game.model.WeaponType
import com.example.game.model.WorldProp
import com.example.game.physics.CollisionSystem
import com.example.game.physics.PhysicsConfig
import com.example.game.physics.ObstacleClass
import com.example.game.physics.TraversalAction
import com.example.game.physics.TraversalController
import com.example.game.physics.TraversalInput
import com.example.game.physics.TraversalTuning
import com.example.game.renderer.StickmanRig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class InputState {
  @Volatile var moveLeft = false
  @Volatile var moveRight = false
  @Volatile var joystickX = 0f // -1f..1f analog horizontal axis
  @Volatile var joystickY = 0f // -1f (up) .. +1f (down)
  @Volatile var sprint = false
  @Volatile var crouch = false
  @Volatile var jumpHeld = false
  @Volatile var blockHeld = false

  @Volatile var jumpBufferedTimer = 0f
  @Volatile var parkourPressed = false
  @Volatile var interactPressed = false
  @Volatile var lightAttackPressed = false
  @Volatile var heavyAttackPressed = false
  @Volatile var dodgePressed = false
  @Volatile var weaponActionPressed = false
  @Volatile var throwPressed = false
  @Volatile var blockJustPressed = false

  fun effectiveMoveX(): Float {
    val digital = (if (moveRight) 1f else 0f) - (if (moveLeft) 1f else 0f)
    return if (abs(joystickX) > 0.08f) joystickX.coerceIn(-1f, 1f) else digital
  }

  fun isCrouchOrDown(): Boolean = crouch || joystickY > 0.55f

  fun isClimbUpHeld(): Boolean = jumpHeld || joystickY < -0.45f

  fun triggerJump() {
    jumpHeld = true
    jumpBufferedTimer = 0.16f
  }

  fun releaseJump() {
    jumpHeld = false
  }

  fun triggerParkour() {
    parkourPressed = true
  }

  fun triggerInteract() {
    interactPressed = true
  }

  fun triggerLightAttack() {
    lightAttackPressed = true
  }

  fun triggerHeavyAttack() {
    heavyAttackPressed = true
  }

  fun triggerDodge() {
    dodgePressed = true
  }

  fun triggerWeaponAction() {
    weaponActionPressed = true
  }

  fun triggerThrow() {
    throwPressed = true
  }

  fun triggerBlockStart() {
    if (!blockHeld) blockJustPressed = true
    blockHeld = true
  }

  fun triggerBlockEnd() {
    blockHeld = false
  }

  fun clearTransientEdges() {
    parkourPressed = false
    interactPressed = false
    lightAttackPressed = false
    heavyAttackPressed = false
    dodgePressed = false
    weaponActionPressed = false
    throwPressed = false
    blockJustPressed = false
  }

  fun resetAll() {
    moveLeft = false
    moveRight = false
    joystickX = 0f
    joystickY = 0f
    sprint = false
    crouch = false
    jumpHeld = false
    blockHeld = false
    jumpBufferedTimer = 0f
    clearTransientEdges()
  }
}

class GameEngine(
  private val saveManager: SaveManager,
  val sound: SoundEngine,
) {
  var saveData: SaveData = saveManager.load()
    private set

  val input = InputState()
  val combatBuffer = CombatInputBuffer()
  private val combatDirector = CombatDirector()
  private var rng: Random = Random(1337)

  // World collections
  var platforms: MutableList<Platform> = mutableListOf()
    private set
  var obstacles: MutableList<Obstacle> = mutableListOf()
    private set
  var props: List<WorldProp> = emptyList()
    private set
  var checkpoints: MutableList<Checkpoint> = mutableListOf()
    private set
  var collectibles: MutableList<Collectible> = mutableListOf()
    private set
  var enemies: MutableList<Enemy> = mutableListOf()
    private set
  var tutorials: List<TutorialPrompt> = emptyList()
    private set

  val particles = mutableListOf<Particle>()
  val motionTrails = mutableListOf<MotionTrailSample>()
  val callouts = mutableListOf<FloatingCallout>()
  val projectiles = mutableListOf<Projectile>()

  // Chapter context
  var currentChapter = 1
    private set
  var currentChapterMeta: ChapterMeta = LevelData.chapters.first()
    private set
  var currentChapterTheme: ChapterThemeColors = LevelData.chapters.first().theme
    private set
  var introSlides: List<Pair<String, String>> = emptyList()
    private set

  // Level boundaries & spawn
  var spawnX = 2f
  var spawnY = 0.1f
  var exitX = 158f
  var exitY = 3.6f
  var minX = -3f
  var maxX = 165f
  var deathY = -12f

  // Fixed-timestep & interpolation state
  private var physicsAccumulator = 0f
  var prevPx = 2f
    private set
  var prevPy = 0.1f
    private set
  val renderAlpha: Float
    get() = (physicsAccumulator / PhysicsConfig.FIXED_DT).coerceIn(0f, 1f)
  val renderPx: Float
    get() = prevPx + (px - prevPx) * renderAlpha
  val renderPy: Float
    get() = prevPy + (py - prevPy) * renderAlpha

  // Player state
  var px = 2f
  var py = 0.1f
  var vx = 0f
  var vy = 0f
  var facingRight = true
  var playerState = PlayerState.IDLE
  var animTime = 0f
  var stateTimer = 0f
  var stateDuration = 0f
  val stateProgress: Float
    get() = if (stateDuration > 0.0001f) (1f - (stateTimer / stateDuration)).coerceIn(0f, 1f) else 0f
  var gaitPhase = 0f
  var prevGaitPhase = 0f
    private set
  fun interpGaitPhase(alpha: Float): Float = prevGaitPhase + (gaitPhase - prevGaitPhase) * alpha
  var ladderClimbPhase = 0f
    private set
  private var prevLadderClimbPhase = 0f
  fun interpClimbPhase(alpha: Float): Float =
    prevLadderClimbPhase + (ladderClimbPhase - prevLadderClimbPhase) * alpha
  var locomotionAccelX = 0f
    private set
  var isGroundBraking = false
    private set
  private var sprintLatched = false
  private var sprintExhausted = false
  private var restHoldTimer = 0f
  var landingImpactIntensity = 0.45f
  var grounded = false
  var groundPlatformId: String? = null
  var coyoteTimer = 0f
  var wallContactDir = 0
  private var ceilingContact = false
  private var wallCoyoteTimer = 0f
  private var lastWallContactDir = 0
  var airJumpsUsed = 0
  var footstepTimer = 0f
  var ladderStepTimer = 0f
  var ladderRegrabCooldown = 0f
  var ledgeGrabCooldown = 0f
  private var activeVaultObstacleId: String? = null
  var trailTimer = 0f
  var invulnTimer = 0f
  var parryWindowTimer = 0f
  var hitStopTimer = 0f
  var dropThroughTimer = 0f
  var ledgeTargetY = 0f
  var ledgeTargetX = 0f

  // Player stats, energy ammo & throwables
  var hp = 100f
  var maxHp = 100f
  var stamina = 100f
  var maxStamina = 100f
  var energyAmmo = 4
  val energyMaxAmmo = 4
  var throwableAmmo = 3
  val throwableMaxAmmo = 3
  private var energyRechargeTimer = 0f
  var comboCount = 0
  var comboResetTimer = 0f
  var score = 0
  var parkourScore = 0
  var elapsedSeconds = 0f
  var isPaused = false
  var isDead = false
  var isVictory = false
  var bossDefeated = false
  var hapticPulseId = 0
    private set

  // Story intro sequence
  var introActive = false
  var introStep = 0

  // Data-driven melee combat state
  private var attackChainIndex = 0
  private var comboWindowTimer = 0f
  var activePlayerAttack: AttackInstance? = null
    private set
  val currentAttackPhase: AttackPhase?
    get() = activePlayerAttack?.definition?.phaseAtProgress(stateProgress)

  // Professional Camera Controller (decoupled from physics simulation)
  val camera = CameraController()
  val camX: Float get() = camera.camX
  val camY: Float get() = camera.camY
  val camZoom: Float get() = camera.camZoom
  var camShake: Float
    get() = camera.shakeTrauma
    set(value) {
      camera.shakeTrauma = value
    }

  // Notices
  private var checkpointNotice: String? = null
  private var checkpointNoticeTimer = 0f
  private var storyNotice: String? = null
  private var storyNoticeTimer = 0f
  private var worldTime = 0f

  init {
    applyAudioFromSettings()
  }

  fun setRandomSeed(seed: Long) {
    rng = Random(seed)
  }

  private fun triggerHaptic() {
    hapticPulseId++
  }

  fun applyAudioFromSettings() {
    val master = saveData.settings.masterVolume
    sound.sfxVolume = saveData.settings.sfxVolume * master
    sound.musicVolume = saveData.settings.musicVolume * master
  }

  fun advanceIntro() {
    if (!introActive) return
    sound.play(SfxType.UI_CLICK)
    val maxStep = (introSlides.size - 1).coerceAtLeast(0)
    if (introStep < maxStep) {
      introStep++
    } else {
      introActive = false
    }
  }

  fun skipIntro() {
    if (!introActive) return
    sound.play(SfxType.UI_CLICK)
    introActive = false
  }

  fun startNewChapter1(fromCheckpoint: Boolean = false) {
    startChapter(1, fromCheckpoint)
  }

  fun startChapter(chapterIndex: Int = 1, fromCheckpoint: Boolean = false) {
    saveData = saveManager.load()
    applyAudioFromSettings()
    val idx = chapterIndex.coerceIn(1, LevelData.chapters.size)
    currentChapter = idx
    currentChapterMeta = LevelData.chapters[idx - 1]
    currentChapterTheme = currentChapterMeta.theme

    val bp = LevelData.buildChapter(idx, saveData.collectedIds)
    platforms = bp.platforms.toMutableList()
    obstacles = bp.obstacles.toMutableList()
    props = bp.props
    checkpoints = bp.checkpoints.toMutableList()
    collectibles = bp.collectibles.toMutableList()
    enemies = bp.enemies.toMutableList()
    tutorials = bp.tutorials
    introSlides = bp.introSlides
    exitX = bp.exitX
    exitY = bp.exitY
    minX = bp.minX
    maxX = bp.maxX
    deathY = bp.deathY

    spawnX = bp.spawnX
    spawnY = bp.spawnY
    if (fromCheckpoint && saveData.lastCheckpointId.isNotEmpty() && saveData.currentChapter == idx) {
      val cp = checkpoints.find { it.id == saveData.lastCheckpointId }
      if (cp != null) {
        cp.activated = true
        spawnX = cp.x
        spawnY = cp.y + 0.1f
      }
      introActive = false
    } else {
      saveData = saveData.copy(hasActiveRun = true, currentChapter = idx, lastCheckpointId = "")
      saveManager.save(saveData)
      introActive = true
      introStep = 0
    }

    resetPlayerAtSpawn(fullReset = true)
    elapsedSeconds = 0f
    score = 0
    parkourScore = 0
    bossDefeated = false
    isVictory = false
    isPaused = false
  }

  fun respawnAtCheckpoint() {
    resetPlayerAtSpawn(fullReset = false)
    isPaused = false
  }

  private fun resetPlayerAtSpawn(fullReset: Boolean) {
    val upg = saveData.upgrades
    maxHp = 100f + upg.healthLevel * 20f
    maxStamina = 100f + upg.speedLevel * 10f
    hp = maxHp
    stamina = maxStamina
    energyAmmo = energyMaxAmmo
    throwableAmmo = throwableMaxAmmo
    energyRechargeTimer = 0f
    px = spawnX
    py = spawnY
    prevPx = px
    prevPy = py
    physicsAccumulator = 0f
    vx = 0f
    vy = 0f
    facingRight = true
    playerState = PlayerState.IDLE
    animTime = 0f
    stateTimer = 0f
    stateDuration = 0f
    gaitPhase = 0f
    prevGaitPhase = 0f
    ladderClimbPhase = 0f
    prevLadderClimbPhase = 0f
    ladderRegrabCooldown = 0f
    ledgeGrabCooldown = 0f
    activeVaultObstacleId = null
    locomotionAccelX = 0f
    isGroundBraking = false
    sprintLatched = false
    sprintExhausted = false
    restHoldTimer = 0f
    landingImpactIntensity = 0.45f
    grounded = false
    groundPlatformId = null
    coyoteTimer = 0f
    wallContactDir = 0
    ceilingContact = false
    wallCoyoteTimer = 0f
    lastWallContactDir = 0
    airJumpsUsed = 0
    invulnTimer = 0.6f
    parryWindowTimer = 0f
    hitStopTimer = 0f
    dropThroughTimer = 0f
    comboCount = 0
    comboResetTimer = 0f
    attackChainIndex = 0
    comboWindowTimer = 0f
    activePlayerAttack = null
    combatBuffer.clear()
    isDead = false
    particles.clear()
    motionTrails.clear()
    callouts.clear()
    projectiles.clear()
    input.resetAll()
    StickmanRig.clearPoseCache()

    val bp = LevelData.buildChapter(currentChapter, saveData.collectedIds)
    if (fullReset) {
      obstacles = bp.obstacles.toMutableList()
      enemies = bp.enemies.toMutableList()
    } else {
      val bossBp = bp.enemies.firstOrNull { it.type.isBoss }
      enemies.forEach { e ->
        if (e.type.isBoss && !bossDefeated && bossBp != null) {
          e.hp = e.type.maxHp
          e.bossPhase = 1
          e.aiState = EnemyAIState.PATROL
          e.x = bossBp.x
          e.y = bossBp.y
          e.prevX = e.x
          e.prevY = e.y
          e.vx = 0f
          e.vy = 0f
          e.poise = e.maxPoise
        }
      }
    }

    // Snap spawn cleanly onto underlying floor if within 0.2m so character doesn't spawn mid-air
    val spawnFloor =
      platforms
        .filter { it.kind != PlatformKind.LADDER && px in (it.left - 0.15f)..(it.right + 0.15f) && py - it.top in -0.05f..0.22f }
        .maxByOrNull { it.top }
    if (spawnFloor != null) {
      py = spawnFloor.top
      prevPy = py
      grounded = true
      groundPlatformId = spawnFloor.id
    }
    camera.snapTo(
      px = px,
      py = py,
      facingRight = facingRight,
      minX = minX,
      maxX = maxX,
      deathY = deathY,
      settings = saveData.settings,
    )
  }

  fun cycleWeapon() {
    val unlocked = saveData.unlockedWeapons.toList().sortedBy { it.ordinal }
    if (unlocked.size <= 1) return
    val idx = unlocked.indexOf(saveData.equippedWeapon)
    val next = unlocked[(idx + 1) % unlocked.size]
    equipWeapon(next)
    addCallout(px, py + 2.1f, next.displayName.uppercase(), next.trailHex)
  }

  fun equipWeapon(weapon: WeaponType): Boolean {
    if (weapon !in saveData.unlockedWeapons) return false
    if (saveData.equippedWeapon == weapon) return true
    saveData = saveData.copy(equippedWeapon = weapon)
    saveManager.save(saveData)
    sound.play(SfxType.COLLECT)
    return true
  }

  fun updateSettings(transform: (GameSettings) -> GameSettings) {
    saveData = saveData.copy(settings = transform(saveData.settings))
    applyAudioFromSettings()
    saveManager.save(saveData)
  }

  fun purchaseUpgrade(kind: String): Boolean {
    val u = saveData.upgrades
    if (u.tokens <= 0) return false
    val next =
      when (kind) {
        "speed" -> if (u.speedLevel < 4) u.copy(tokens = u.tokens - 1, speedLevel = u.speedLevel + 1) else return false
        "jump" -> if (u.jumpLevel < 4) u.copy(tokens = u.tokens - 1, jumpLevel = u.jumpLevel + 1) else return false
        "attack" -> if (u.attackLevel < 4) u.copy(tokens = u.tokens - 1, attackLevel = u.attackLevel + 1) else return false
        "parry" -> if (u.parryLevel < 4) u.copy(tokens = u.tokens - 1, parryLevel = u.parryLevel + 1) else return false
        "defense" -> if (u.defenseLevel < 4) u.copy(tokens = u.tokens - 1, defenseLevel = u.defenseLevel + 1) else return false
        "health" -> if (u.healthLevel < 4) u.copy(tokens = u.tokens - 1, healthLevel = u.healthLevel + 1) else return false
        "double_jump" -> if (!u.doubleJumpUnlocked) u.copy(tokens = u.tokens - 1, doubleJumpUnlocked = true) else return false
        else -> return false
      }
    saveData = saveData.copy(upgrades = next)
    saveManager.save(saveData)
    maxHp = 100f + next.healthLevel * 20f
    hp = minOf(maxHp, hp + 20f)
    return true
  }

  /**
   * Fixed-timestep accumulator loop: ensures deterministic physics across 30/60/120 Hz.
   */
  fun step(rawDt: Float) {
    if (isPaused) return
    val clampedRaw = rawDt.coerceIn(0f, PhysicsConfig.MAX_RAW_DT)
    physicsAccumulator += clampedRaw

    var steps = 0
    while (physicsAccumulator + 1e-6f >= PhysicsConfig.FIXED_DT && steps < PhysicsConfig.MAX_CATCHUP_STEPS) {
      fixedStep(PhysicsConfig.FIXED_DT)
      physicsAccumulator = (physicsAccumulator - PhysicsConfig.FIXED_DT).coerceAtLeast(0f)
      steps++
    }
    if (steps >= PhysicsConfig.MAX_CATCHUP_STEPS && physicsAccumulator > PhysicsConfig.FIXED_DT) {
      physicsAccumulator = PhysicsConfig.FIXED_DT * 0.5f
    }
  }

  private fun captureInputsToBuffer() {
    if (input.lightAttackPressed) combatBuffer.push(BufferedAction.LIGHT_ATTACK)
    if (input.heavyAttackPressed) combatBuffer.push(BufferedAction.HEAVY_ATTACK)
    if (input.dodgePressed) combatBuffer.push(BufferedAction.DODGE)
    if (input.blockJustPressed) combatBuffer.push(BufferedAction.BLOCK_PARRY)
    if (input.parkourPressed) combatBuffer.push(BufferedAction.PARKOUR)
    if (input.weaponActionPressed) combatBuffer.push(BufferedAction.WEAPON_ACTION)
    if (input.throwPressed) combatBuffer.push(BufferedAction.THROW)
    // Consume edge flags now that they live safely in the input buffer
    val interactWasPressed = input.interactPressed
    input.clearTransientEdges()
    input.interactPressed = interactWasPressed
  }

  private fun fixedStep(dt: Float) {
    worldTime += dt
    captureInputsToBuffer()

    // Participant hit stop: freeze action actors briefly while preserving buffered player inputs & UI camera feel
    if (hitStopTimer > 0f) {
      hitStopTimer = (hitStopTimer - dt).coerceAtLeast(0f)
      updateParticlesAndTrails(dt * 0.35f)
      updateCamera(dt)
      input.interactPressed = false
      return
    }

    if (!isDead && !isVictory && !introActive) {
      elapsedSeconds += dt
    }

    combatBuffer.tick(dt)

    // Energy weapon ammo recharge
    if (energyAmmo < energyMaxAmmo) {
      energyRechargeTimer += dt
      if (energyRechargeTimer >= 2.2f) {
        energyRechargeTimer = 0f
        energyAmmo++
      }
    }

    prevPx = px
    prevPy = py
    prevGaitPhase = gaitPhase
    prevLadderClimbPhase = ladderClimbPhase

    // Update moving platforms cleanly and carry grounded riders by exact delta
    val playerFootHalfW = (PhysicsConfig.PLAYER_HALF_WIDTH - 0.02f).coerceAtLeast(0.14f)
    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind == PlatformKind.CRANE_MOVING) {
        val nx = p.baseX + sin(worldTime * p.moveSpeed) * p.moveAmpX
        val ny = p.baseY + cos(worldTime * p.moveSpeed * 0.8f) * p.moveAmpY
        val dx = nx - p.x
        val dy = ny - p.y
        val onCraneSurface =
          grounded &&
            px + playerFootHalfW > p.left &&
            px - playerFootHalfW < p.right &&
            abs(py - p.top) < 0.09f
        var otherPlatformSupportsPlayer = false
        if (onCraneSurface && groundPlatformId != null && groundPlatformId != p.id) {
          for (j in platforms.indices) {
            val q = platforms[j]
            if (q.id == groundPlatformId &&
              px + playerFootHalfW > q.left &&
              px - playerFootHalfW < q.right &&
              abs(py - q.top) <= 0.12f
            ) {
              otherPlatformSupportsPlayer = true
              break
            }
          }
        }
        val ridingCrane = onCraneSurface && (groundPlatformId == p.id || !otherPlatformSupportsPlayer)
        if (ridingCrane) {
          px = (px + dx).coerceIn(minX, maxX)
          py += dy
        }
        for (ei in enemies.indices) {
          val e = enemies[ei]
          if (e.aiState != EnemyAIState.DEFEATED && e.grounded &&
            e.x in (p.x - 0.2f)..(p.x + p.width + 0.2f) && abs(e.y - p.top) < 0.14f
          ) {
            e.x += dx
            e.y += dy
          }
        }
        platforms[i] = p.copy(x = nx, y = ny)
      }
    }

    // Timers
    if (input.jumpBufferedTimer > 0f) input.jumpBufferedTimer = (input.jumpBufferedTimer - dt).coerceAtLeast(0f)
    if (wallCoyoteTimer > 0f) wallCoyoteTimer = (wallCoyoteTimer - dt).coerceAtLeast(0f)
    if (invulnTimer > 0f) invulnTimer = (invulnTimer - dt).coerceAtLeast(0f)
    if (parryWindowTimer > 0f) parryWindowTimer = (parryWindowTimer - dt).coerceAtLeast(0f)
    if (comboWindowTimer > 0f) comboWindowTimer = (comboWindowTimer - dt).coerceAtLeast(0f)
    if (dropThroughTimer > 0f) dropThroughTimer = (dropThroughTimer - dt).coerceAtLeast(0f)
    if (ladderRegrabCooldown > 0f) ladderRegrabCooldown = (ladderRegrabCooldown - dt).coerceAtLeast(0f)
    if (ledgeGrabCooldown > 0f) ledgeGrabCooldown = (ledgeGrabCooldown - dt).coerceAtLeast(0f)
    if (comboResetTimer > 0f) {
      comboResetTimer -= dt
      if (comboResetTimer <= 0f) comboCount = 0
    }
    if (checkpointNoticeTimer > 0f) {
      checkpointNoticeTimer -= dt
      if (checkpointNoticeTimer <= 0f) checkpointNotice = null
    }
    if (storyNoticeTimer > 0f) {
      storyNoticeTimer -= dt
      if (storyNoticeTimer <= 0f) storyNotice = null
    }

    if (!isDead && !isVictory && !introActive) {
      updatePlayer(dt)
      updateProjectiles(dt)
      updateEnemies(dt)
      checkCheckpointsAndCollectibles()
      checkExit()
    } else {
      animTime += dt
      if (!grounded && !introActive) {
        val gMult = if (vy < 0f) PhysicsConfig.FALL_GRAVITY_MULT else 1f
        vy = (vy - PhysicsConfig.GRAVITY * gMult * dt).coerceAtLeast(PhysicsConfig.TERMINAL_FALL_SPEED)
        val res =
          CollisionSystem.stepCharacterPhysics(
            startX = px,
            startY = py,
            startVx = vx,
            startVy = vy,
            halfWidth = PhysicsConfig.PLAYER_HALF_WIDTH,
            bodyHeight = CollisionSystem.playerHeightForState(playerState),
            dt = dt,
            minX = minX,
            maxX = maxX,
            platforms = platforms,
            obstacles = obstacles,
            wasGrounded = grounded,
          )
        px = res.x
        py = res.y
        vx = res.vx
        vy = res.vy
        grounded = res.grounded
        groundPlatformId = res.groundPlatformId
      }
    }

    updateParticlesAndTrails(dt)
    updateCamera(dt)
    input.interactPressed = false
  }

  private fun enterPlayerState(newState: PlayerState, duration: Float = 0f, resetAnim: Boolean = true) {
    if (newState !in ATTACK_STATES && playerState in ATTACK_STATES) {
      activePlayerAttack = null
    }
    if (newState != PlayerState.BLOCK && newState != PlayerState.PARRY) {
      parryWindowTimer = 0f
    }
    if (newState in TRAVERSAL_LOCK_STATES ||
      newState == PlayerState.VAULT ||
      newState == PlayerState.VAULT_TWO_HAND ||
      newState == PlayerState.HARD_RECOVERY
    ) {
      comboWindowTimer = 0f
      attackChainIndex = 0
    }
    if (newState != PlayerState.VAULT && newState != PlayerState.VAULT_TWO_HAND) {
      activeVaultObstacleId = null
    }
    ceilingContact = false
    playerState = newState
    stateDuration = duration.coerceAtLeast(0f)
    stateTimer = stateDuration
    if (resetAnim) animTime = 0f
  }

  private fun startPlayerMeleeAttack(state: PlayerState, chainIdx: Int = attackChainIndex) {
    val weapon = saveData.equippedWeapon
    val def = AttackRegistry.forPlayer(state, weapon)
    stamina = (stamina - def.staminaCost).coerceAtLeast(0f)
    attackChainIndex = chainIdx
    val dur = def.totalDuration
    enterPlayerState(state, duration = dur)
    comboWindowTimer = dur + 0.34f
    activePlayerAttack =
      AttackInstance(
        attackId = CombatSystem.allocateAttackId(),
        definition = def,
        attackerId = "player",
        startFacingRight = facingRight,
      )
    val dir = if (facingRight) 1f else -1f
    vx = dir * def.lungeSpeed
    if (state == PlayerState.AIR_KICK) {
      vy = maxOf(vy, 1.5f)
    }
    sound.play(SfxType.SWING)
  }

  private fun isCommittedGroundOrCombatAction(state: PlayerState): Boolean =
    state in COMMITTED_ACTION_STATES

  private fun isAerialTimedState(state: PlayerState): Boolean =
    state in AERIAL_TIMED_STATES

  private fun addPlayerTrail(alpha: Float = 0.45f, colorHex: Long = saveData.equippedWeapon.trailHex) {
    motionTrails.add(
      MotionTrailSample(
        x = px,
        y = py,
        facingRight = facingRight,
        state = playerState,
        animTime = animTime,
        alpha = alpha,
        colorHex = colorHex,
        progress = stateProgress,
        gaitPhase = gaitPhase,
        vx = vx,
        vy = vy,
        impactIntensity = landingImpactIntensity,
        wallContactDir = wallContactDir,
      )
    )
  }

  private fun groundStateForSpeed(speedAbs: Float, holdingSprint: Boolean): PlayerState =
    when {
      speedAbs > PhysicsConfig.SPRINT_STATE_SPEED_THRESHOLD ||
        (holdingSprint && speedAbs > PhysicsConfig.RUN_SPEED * 0.92f) -> PlayerState.SPRINT
      speedAbs > PhysicsConfig.RUN_STATE_SPEED_THRESHOLD -> PlayerState.RUN
      speedAbs > PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD -> PlayerState.WALK
      else -> PlayerState.IDLE
    }

  private fun updatePlayer(dt: Float) {
    animTime += dt
    val upg = saveData.upgrades
    val diff = saveData.settings.difficulty
    val sens = saveData.settings.controlSensitivity
    val prevVxForAccel = vx
    isGroundBraking = false

    val regenRate = if (playerState == PlayerState.BLOCK) 8f else 24f * diff.playerRecoveryMult
    if (playerState !in STAMINA_NO_REGEN_STATES && !sprintLatched) {
      stamina = (stamina + regenRate * dt).coerceAtMost(maxStamina)
    }

    val moveDir = input.effectiveMoveX()
    val speedMult = 1f + upg.speedLevel * 0.08f
    val jumpMult = 1f + upg.jumpLevel * 0.06f
    val overheadBlocked = isOverheadBlocked()
    val inHitLock = playerState in HIT_LOCK_STATES

    // Hold crouch while stationary to sit; hold the down direction to lie down.
    if (playerState == PlayerState.REST_SIT || playerState == PlayerState.REST_LYING) {
      vx = 0f
      vy = 0f
      if (playerState == PlayerState.REST_SIT && input.joystickY > 0.82f &&
        CollisionSystem.hasClearBodyBox(px, py, PhysicsConfig.PLAYER_HALF_WIDTH, 0.42f, platforms, obstacles)
      ) {
        enterPlayerState(PlayerState.REST_LYING, duration = 0f)
      }
      val wantsToStand = !input.isCrouchOrDown() || abs(moveDir) > 0.12f || input.jumpBufferedTimer > 0f
      if (wantsToStand &&
        CollisionSystem.hasClearBodyBox(px, py, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)
      ) {
        restHoldTimer = 0f
        enterPlayerState(PlayerState.IDLE, duration = 0f)
      } else if (abs(moveDir) > 0.12f) {
        // If the ceiling is too low to stand, move out using the current compact collider.
        facingRight = moveDir > 0f
        val restMove = CollisionSystem.stepCharacterPhysics(
          startX = px,
          startY = py,
          startVx = moveDir * 1.15f,
          startVy = 0f,
          halfWidth = PhysicsConfig.PLAYER_HALF_WIDTH,
          bodyHeight = CollisionSystem.playerHeightForState(playerState),
          dt = dt,
          minX = minX,
          maxX = maxX,
          platforms = platforms,
          obstacles = obstacles,
          wasGrounded = grounded,
        )
        px = restMove.x
        py = restMove.y
        vx = restMove.vx
        vy = restMove.vy
        grounded = restMove.grounded
        groundPlatformId = restMove.groundPlatformId
      }
      return
    }

    if (grounded && input.isCrouchOrDown() && abs(moveDir) < 0.08f && abs(vx) < 0.35f && !overheadBlocked &&
      playerState !in ATTACK_STATES && playerState !in HIT_LOCK_STATES &&
      playerState !in TRAVERSAL_LOCK_STATES
    ) {
      restHoldTimer += dt
      if (restHoldTimer >= 0.72f) {
        val lieDown = input.joystickY > 0.82f
        val targetHeight = if (lieDown) 0.42f else 0.78f
        if (CollisionSystem.hasClearBodyBox(px, py, PhysicsConfig.PLAYER_HALF_WIDTH, targetHeight, platforms, obstacles)) {
          vx = 0f
          vy = 0f
          enterPlayerState(if (lieDown) PlayerState.REST_LYING else PlayerState.REST_SIT, duration = 0f)
          restHoldTimer = 0f
          return
        }
      }
    } else {
      restHoldTimer = 0f
    }

    // Weapon action button: fire Energy Bolt if Energy Weapon is equipped & has ammo, else cycle weapon
    if (!inHitLock &&
      playerState !in TRAVERSAL_LOCK_STATES &&
      combatBuffer.consume(BufferedAction.WEAPON_ACTION)
    ) {
      if (saveData.equippedWeapon.isRangedCapable && energyAmmo > 0 && stamina >= 10f) {
        energyAmmo--
        stamina -= 10f
        val dir = if (facingRight) 1f else -1f
        projectiles.add(
          Projectile(
            x = px + dir * 0.7f,
            y = py + 1.15f,
            vx = dir * 18.5f,
            vy = 0f,
            damage = 24f * (1f + upg.attackLevel * 0.16f),
            colorHex = WeaponType.ENERGY_WEAPON.trailHex,
          )
        )
        enterPlayerState(PlayerState.ENERGY_SHOT, duration = 0.24f)
        sound.play(SfxType.ENERGY_SHOT)
        spawnSparks(px + dir * 0.65f, py + 1.15f, 8, WeaponType.ENERGY_WEAPON.trailHex)
      } else {
        cycleWeapon()
      }
    }

    // Throwable explosive/shock charge
    if (!inHitLock &&
      throwableAmmo > 0 &&
      stamina >= 8f &&
      playerState !in TRAVERSAL_LOCK_STATES &&
      combatBuffer.consume(BufferedAction.THROW)
    ) {
      throwableAmmo--
      stamina -= 8f
      val dir = if (facingRight) 1f else -1f
      projectiles.add(
        Projectile(
          x = px + dir * 0.55f,
          y = py + 1.25f,
          vx = dir * 8.6f,
          vy = 3.8f,
          damage = 46f * (1f + upg.attackLevel * 0.14f),
          colorHex = 0xFFF59E0B,
          life = 1.5f,
          fromPlayer = true,
          isThrowable = true,
          explosionRadius = 3.8f,
        )
      )
      enterPlayerState(PlayerState.THROW_GRENADE, duration = 0.24f)
      sound.play(SfxType.SWING)
    }

    // Traversal Anchors: Ledge Grab, Ledge Climb, Ladder Climbing
    if (playerState == PlayerState.LEDGE_GRAB) {
      vx = 0f
      vy = 0f
      coyoteTimer = 0f
      if (input.jumpBufferedTimer > 0f || combatBuffer.consume(BufferedAction.PARKOUR) || input.interactPressed || input.isClimbUpHeld()) {
        input.jumpBufferedTimer = 0f
        if (CollisionSystem.hasClearBodyBox(ledgeTargetX, ledgeTargetY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_LOW_HEIGHT, platforms, obstacles)) {
          enterPlayerState(PlayerState.LEDGE_CLIMB, duration = 0.28f)
          parkourScore += 60
          score += 60
          sound.play(SfxType.VAULT)
          addCallout(px, py + 2.0f, "CLIMB +60", 0xFF22D3EE)
        } else {
          ledgeGrabCooldown = 0.28f
          enterPlayerState(PlayerState.FALLING, duration = 0f)
          vy = -1.5f
        }
      } else if (input.isCrouchOrDown()) {
        ledgeGrabCooldown = 0.30f
        enterPlayerState(PlayerState.FALLING, duration = 0f)
        vy = -2f
      }
      return
    }

    if (playerState == PlayerState.LEDGE_CLIMB) {
      stateTimer -= dt
      vx = 0f
      vy = 0f
      coyoteTimer = 0f
      val k = minOf(1f, dt * 14f)
      px += (ledgeTargetX - px) * k
      py += (ledgeTargetY - py) * k
      if (stateTimer <= 0f) {
        px = ledgeTargetX
        py = ledgeTargetY
        vy = 0f
        grounded = true
        val footHalfW = (PhysicsConfig.PLAYER_HALF_WIDTH - 0.02f).coerceAtLeast(0.14f)
        groundPlatformId = CollisionSystem.findHighestSupportPlatform(px, py, footHalfW, platforms)?.id
        if (isOverheadBlocked()) {
          enterPlayerState(if (abs(moveDir) > 0.1f) PlayerState.CRAWL else PlayerState.CROUCH, duration = 0f)
        } else {
          landingImpactIntensity = 0.25f
          enterPlayerState(PlayerState.PRECISION_LAND, duration = 0.14f)
        }
      }
      return
    }

    if (playerState == PlayerState.CLIMBING) {
      val activeLadder = findOverlappingLadder()
      if (activeLadder == null) {
        grounded = false
        groundPlatformId = null
        ladderRegrabCooldown = 0.18f
        enterPlayerState(PlayerState.FALLING, duration = 0f)
        return
      }
      val footHalfW = (PhysicsConfig.PLAYER_HALF_WIDTH - 0.02f).coerceAtLeast(0.14f)
      val ladderCenter = activeLadder.x + activeLadder.width * 0.5f
      val targetPx = (px + (ladderCenter - px) * minOf(1f, dt * PhysicsConfig.LADDER_CENTER_SNAP_RATE)).coerceIn(minX, maxX)
      if (CollisionSystem.hasClearBodyBox(targetPx, py, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)) {
        px = targetPx
      }
      vx = 0f

      val climbUp = input.joystickY < -0.35f || input.jumpHeld
      val climbDown = input.isCrouchOrDown()
      val climbDir =
        when {
          climbUp && !climbDown -> 1f
          climbDown && !climbUp -> -1f
          else -> 0f
        }
      vy =
        when {
          climbDir > 0f -> PhysicsConfig.LADDER_CLIMB_SPEED
          climbDir < 0f -> -PhysicsConfig.LADDER_DESCEND_SPEED
          else -> 0f
        }

      var nextPy = (py + vy * dt).coerceIn(activeLadder.bottom, activeLadder.top)
      if (climbDir > 0f &&
        !CollisionSystem.hasClearBodyBox(px, nextPy, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)
      ) {
        nextPy = py
        vy = 0f
      }
      val actualDy = nextPy - py
      py = nextPy
      if (abs(actualDy) > 0.0001f) {
        ladderClimbPhase += (actualDy / PhysicsConfig.LADDER_CYCLE_LENGTH_METERS) * (2f * PI).toFloat()
        ladderStepTimer -= dt
        if (ladderStepTimer <= 0f) {
          sound.play(SfxType.LADDER_STEP)
          ladderStepTimer = 0.22f
        }
      }

      // 1. Clean Top Transition: land squarely on top platform if one supports ladder top (no mid-air float)
      if (climbDir > 0f && py >= activeLadder.top - 0.02f) {
        val topPlat =
          CollisionSystem.findHighestSupportPlatform(px, activeLadder.top, footHalfW, platforms, toleranceUp = 0.18f, toleranceDown = 0.18f)
            ?: CollisionSystem.findHighestSupportPlatform(
              ladderCenter,
              activeLadder.top,
              activeLadder.width * 0.5f + 0.35f,
              platforms,
              toleranceUp = 0.18f,
              toleranceDown = 0.18f,
            )
        if (topPlat != null && abs(topPlat.top - activeLadder.top) <= 0.18f) {
          val minSafeX = minOf(topPlat.left + footHalfW + 0.03f, topPlat.x + topPlat.width * 0.5f)
          val maxSafeX = maxOf(topPlat.right - footHalfW - 0.03f, topPlat.x + topPlat.width * 0.5f)
          val minInsideX = minOf(topPlat.left + 0.06f, topPlat.x + topPlat.width * 0.5f)
          val maxInsideX = maxOf(topPlat.right - 0.06f, topPlat.x + topPlat.width * 0.5f)
          val stepX =
            if (px + footHalfW > topPlat.left + 0.03f && px - footHalfW < topPlat.right - 0.03f) {
              px.coerceIn(minInsideX, maxInsideX)
            } else {
              px.coerceIn(minSafeX, maxSafeX)
            }
          if (CollisionSystem.hasClearBodyBox(stepX, topPlat.top, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)) {
            px = stepX
            py = topPlat.top
            vy = 0f
            grounded = true
            groundPlatformId = topPlat.id
            ladderRegrabCooldown = 0.24f
            enterPlayerState(PlayerState.IDLE, duration = 0f)
            return
          } else if (CollisionSystem.hasClearBodyBox(stepX, topPlat.top, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_LOW_HEIGHT, platforms, obstacles)) {
            px = stepX
            py = topPlat.top
            vy = 0f
            grounded = true
            groundPlatformId = topPlat.id
            ladderRegrabCooldown = 0.24f
            enterPlayerState(PlayerState.CROUCH, duration = 0f)
            return
          }
        }
        // Open-top freestanding ladder: hold top rung safely without fake grounded state
        py = activeLadder.top
        vy = 0f
        grounded = false
      }

      // 2. Clean Bottom Exit: land grounded on floor if supported, else drop cleanly
      if (climbDir < 0f && py <= activeLadder.bottom + 0.04f) {
        val floorPlat = CollisionSystem.findHighestSupportPlatform(px, activeLadder.bottom, footHalfW, platforms, toleranceUp = 0.12f, toleranceDown = 0.12f)
        ladderRegrabCooldown = 0.24f
        if (floorPlat != null) {
          py = floorPlat.top
          vy = 0f
          grounded = true
          groundPlatformId = floorPlat.id
          enterPlayerState(if (abs(moveDir) > 0.15f) PlayerState.WALK else PlayerState.IDLE, duration = 0f)
        } else {
          py = activeLadder.bottom
          vy = 0f
          grounded = false
          groundPlatformId = null
          enterPlayerState(PlayerState.FALLING, duration = 0f)
        }
        return
      }

      // 3. Jump / Parkour Kick-Off from Ladder
      if (combatBuffer.consume(BufferedAction.PARKOUR) || (abs(moveDir) > 0.35f && input.jumpBufferedTimer > 0f)) {
        input.jumpBufferedTimer = 0f
        val jumpDir = if (abs(moveDir) > 0.1f) (if (moveDir > 0f) 1f else -1f) else if (facingRight) 1f else -1f
        facingRight = jumpDir > 0f
        vx = jumpDir * 6.5f
        vy = PhysicsConfig.jumpVelocityForHeight(1.75f)
        grounded = false
        groundPlatformId = null
        ladderRegrabCooldown = 0.24f
        enterPlayerState(PlayerState.JUMP, duration = (2f * vy / PhysicsConfig.GRAVITY * 0.72f))
        sound.play(SfxType.JUMP)
        return
      }

      // 4. Horizontal Step-Off onto Overlapping / Adjacent Platform (or intentional side release)
      if (climbDir == 0f && abs(moveDir) > 0.50f && abs(input.joystickY) < 0.35f && !input.crouch) {
        val sideDir = if (moveDir > 0f) 1f else -1f
        val stepOffX = (px + sideDir * 0.28f).coerceIn(minX, maxX)
        val sidePlat = CollisionSystem.findHighestSupportPlatform(stepOffX, py, footHalfW, platforms, toleranceUp = 0.18f, toleranceDown = 0.18f)
        if (sidePlat != null &&
          CollisionSystem.hasClearBodyBox(stepOffX, sidePlat.top, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)
        ) {
          px = stepOffX
          py = sidePlat.top
          facingRight = sideDir > 0f
          vx = sideDir * PhysicsConfig.WALK_SPEED * 0.65f
          vy = 0f
          grounded = true
          groundPlatformId = sidePlat.id
          ladderRegrabCooldown = 0.24f
          enterPlayerState(PlayerState.WALK, duration = 0f)
          return
        } else if (abs(moveDir) > 0.72f) {
          facingRight = sideDir > 0f
          vx = sideDir * 2.4f
          vy = 0f
          grounded = false
          groundPlatformId = null
          ladderRegrabCooldown = 0.24f
          enterPlayerState(PlayerState.FALLING, duration = 0f)
          return
        }
      }
      return
    }

    // Ladder Attachment (bottom/mid climb-up OR top platform climb-down)
    val wantClimbUp = input.joystickY < -0.45f
    val wantClimbDown = input.isCrouchOrDown() && input.jumpBufferedTimer <= 0f
    val wantClimbInteract = input.interactPressed
    if (ladderRegrabCooldown <= 0f &&
      dropThroughTimer <= 0f &&
      playerState != PlayerState.DROP_DOWN &&
      (wantClimbUp || wantClimbDown || wantClimbInteract) &&
      playerState !in ATTACK_STATES &&
      playerState !in DODGE_STATES &&
      !inHitLock
    ) {
      val candidateLadder = findAttachableLadder(wantUp = wantClimbUp, wantDown = wantClimbDown, wantInteract = wantClimbInteract)
      if (candidateLadder != null) {
        val ladderCenter = candidateLadder.x + candidateLadder.width * 0.5f
        val attachY =
          if ((wantClimbDown || wantClimbInteract) && py >= candidateLadder.top - 0.12f) {
            (candidateLadder.top - 0.16f).coerceAtLeast(candidateLadder.bottom + 0.02f)
          } else {
            py.coerceIn(candidateLadder.bottom, candidateLadder.top)
          }
        val currentXClear = CollisionSystem.hasClearBodyBox(px, attachY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)
        val centerXClear = CollisionSystem.hasClearBodyBox(ladderCenter, attachY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)
        if (currentXClear || centerXClear) {
          if (!currentXClear && centerXClear) {
            px = ladderCenter
          }
          py = attachY
          vx = 0f
          vy = 0f
          grounded = false
          groundPlatformId = null
          ladderClimbPhase = (py / PhysicsConfig.LADDER_CYCLE_LENGTH_METERS) * (2f * PI).toFloat()
          prevLadderClimbPhase = ladderClimbPhase
          enterPlayerState(PlayerState.CLIMBING, duration = 0f)
          return
        }
      }
    }

    // Defensive Block / Timed Parry (window ~9 frames = 0.15s + parry upgrade)
    val inAttackRecoveryForGuard =
      playerState in ATTACK_STATES &&
        (activePlayerAttack?.let { it.definition.phaseAtProgress(stateProgress) == AttackPhase.RECOVERY } ?: false)
    val blockAllowed =
      grounded &&
        !overheadBlocked &&
        !inHitLock &&
        playerState !in TRAVERSAL_LOCK_STATES &&
        playerState != PlayerState.WALL_RUN &&
        playerState != PlayerState.VAULT &&
        playerState != PlayerState.VAULT_TWO_HAND &&
        playerState != PlayerState.DODGE &&
        playerState != PlayerState.DIVE_ROLL &&
        playerState != PlayerState.LANDING_ROLL &&
        playerState != PlayerState.HARD_RECOVERY &&
        playerState != PlayerState.SLIDE &&
        playerState != PlayerState.SLIDE_ATTACK &&
        playerState != PlayerState.PARRY &&
        (playerState !in ATTACK_OR_SHOT_STATES || inAttackRecoveryForGuard)
    if (blockAllowed && combatBuffer.consume(BufferedAction.BLOCK_PARRY)) {
      parryWindowTimer = CombatSystem.PARRY_ACTIVE_FRAMES * PhysicsConfig.FIXED_DT + upg.parryLevel * 0.02f
      enterPlayerState(PlayerState.BLOCK, duration = 0.20f)
    }

    // Dodge / Dive Roll (explicit 8-frame I-frames, never全-animation invuln)
    val dodgeCancelableAttack =
      (playerState == PlayerState.ATTACK_1 || playerState == PlayerState.ATTACK_2 || playerState == PlayerState.ATTACK_3) &&
        (activePlayerAttack?.let { it.definition.canCancelAfterActive && it.definition.phaseAtProgress(stateProgress) == AttackPhase.RECOVERY } ?: false)
    val dodgeAllowed =
      stamina >= 16f &&
        !inHitLock &&
        playerState !in TRAVERSAL_LOCK_STATES &&
        playerState !in DODGE_OR_VAULT_STATES &&
        playerState != PlayerState.WALL_RUN &&
        playerState != PlayerState.HARD_RECOVERY &&
        playerState != PlayerState.LANDING_ROLL &&
        playerState != PlayerState.PARRY &&
        playerState != PlayerState.SLIDE_ATTACK &&
        (playerState !in ATTACK_OR_SHOT_STATES || dodgeCancelableAttack)
    if (dodgeAllowed && combatBuffer.consume(BufferedAction.DODGE)) {
      stamina -= 16f
      val dir = if (abs(moveDir) > 0.1f) (if (moveDir > 0f) 1f else -1f) else if (facingRight) 1f else -1f
      facingRight = dir > 0f
      val isHighMomentum = playerState == PlayerState.SPRINT || playerState == PlayerState.SLIDE || abs(vx) > PhysicsConfig.SPRINT_STATE_SPEED_THRESHOLD
      if (isHighMomentum && grounded) {
        vx = dir * 10.6f * speedMult
        enterPlayerState(PlayerState.DIVE_ROLL, duration = 0.38f)
        parkourScore += 30
        score += 30
      } else {
        vx = dir * 11.0f
        if (!grounded) vy = maxOf(vy, 2.2f)
        enterPlayerState(PlayerState.DODGE, duration = 0.28f)
      }
      sound.play(SfxType.SLIDE)
      spawnDust(px, py, 6)
    }

    // Slide Attack (Attack while sliding or dive rolling)
    val slideAtkDef = AttackRegistry.forPlayer(PlayerState.SLIDE_ATTACK, saveData.equippedWeapon)
    if ((playerState == PlayerState.SLIDE || playerState == PlayerState.DIVE_ROLL) &&
      stamina >= slideAtkDef.staminaCost &&
      combatBuffer.consume(BufferedAction.LIGHT_ATTACK)
    ) {
      if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
      startPlayerMeleeAttack(PlayerState.SLIDE_ATTACK, chainIdx = 0)
    }

    // Melee Attack Inputs, Combo Cancellation during recovery & Hit-Stop-buffered chaining
    val inAttack = playerState in ATTACK_OR_SHOT_STATES
    val canComboCancelNow =
      activePlayerAttack?.let { inst ->
        inst.definition.canCancelAfterActive &&
          inst.definition.phaseAtProgress(stateProgress) == AttackPhase.RECOVERY &&
          grounded &&
          !overheadBlocked
      } ?: false

    if (canComboCancelNow && combatBuffer.hasPending(BufferedAction.LIGHT_ATTACK)) {
      val nextIdx = (attackChainIndex + 1) % 3
      val defNext = AttackRegistry.forPlayer(
        when (nextIdx) {
          0 -> PlayerState.ATTACK_1
          1 -> PlayerState.ATTACK_2
          else -> PlayerState.ATTACK_3
        },
        saveData.equippedWeapon,
      )
      if (stamina >= defNext.staminaCost && combatBuffer.consume(BufferedAction.LIGHT_ATTACK)) {
        if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
        startPlayerMeleeAttack(defNext.state, nextIdx)
      }
    } else if (canComboCancelNow && combatBuffer.hasPending(BufferedAction.HEAVY_ATTACK)) {
      val defHeavy = AttackRegistry.forPlayer(PlayerState.HEAVY_ATTACK, saveData.equippedWeapon)
      if (stamina >= defHeavy.staminaCost && combatBuffer.consume(BufferedAction.HEAVY_ATTACK)) {
        if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
        startPlayerMeleeAttack(PlayerState.HEAVY_ATTACK, 0)
      }
    } else if (!inAttack && !overheadBlocked && !inHitLock &&
      playerState !in DODGE_OR_VAULT_STATES &&
      playerState !in TRAVERSAL_LOCK_STATES &&
      playerState != PlayerState.WALL_RUN &&
      playerState != PlayerState.HARD_RECOVERY &&
      playerState != PlayerState.LANDING_ROLL &&
      playerState != PlayerState.PARRY
    ) {
      if (combatBuffer.hasPending(BufferedAction.LIGHT_ATTACK)) {
        if (!grounded) {
          val airDef = AttackRegistry.forPlayer(PlayerState.AIR_KICK, saveData.equippedWeapon)
          if (stamina >= airDef.staminaCost && combatBuffer.consume(BufferedAction.LIGHT_ATTACK)) {
            if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
            startPlayerMeleeAttack(PlayerState.AIR_KICK, 0)
          }
        } else {
          val nextIdx = if (comboWindowTimer > 0f) (attackChainIndex + 1) % 3 else 0
          val nextState =
            when (nextIdx) {
              0 -> PlayerState.ATTACK_1
              1 -> PlayerState.ATTACK_2
              else -> PlayerState.ATTACK_3
            }
          val def = AttackRegistry.forPlayer(nextState, saveData.equippedWeapon)
          if (stamina >= def.staminaCost && combatBuffer.consume(BufferedAction.LIGHT_ATTACK)) {
            if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
            startPlayerMeleeAttack(nextState, nextIdx)
          }
        }
      } else if (grounded && combatBuffer.hasPending(BufferedAction.HEAVY_ATTACK)) {
        val heavyDef = AttackRegistry.forPlayer(PlayerState.HEAVY_ATTACK, saveData.equippedWeapon)
        if (stamina >= heavyDef.staminaCost && combatBuffer.consume(BufferedAction.HEAVY_ATTACK)) {
          if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
          startPlayerMeleeAttack(PlayerState.HEAVY_ATTACK, 0)
        }
      }
    }

    // Active skeletal melee hit detection synced to AttackDefinition Startup/Active/Recovery timeline
    evaluatePlayerActiveAttack(dt)

    // Momentum-cancelable micro-state (DECEL_STOP yields immediately to deliberate directional/action input without an IDLE flash)
    if (playerState == PlayerState.DECEL_STOP && (abs(moveDir) > 0.12f || input.jumpBufferedTimer > 0f || combatBuffer.hasPending(BufferedAction.PARKOUR))) {
      val cancelState =
        if (abs(moveDir) > 0.12f) {
          val cancelSprint = input.sprint && stamina > 5f
          groundStateForSpeed(abs(vx), cancelSprint)
        } else {
          PlayerState.IDLE
        }
      enterPlayerState(cancelState, duration = 0f, resetAnim = false)
    }

    // Advance & exit committed timed states cleanly
    var lockedState = isCommittedGroundOrCombatAction(playerState)
    if (lockedState) {
      stateTimer -= dt
      when (playerState) {
        PlayerState.SLIDE, PlayerState.SLIDE_ATTACK -> vx = PhysicsConfig.expDamp(vx, 1.55f, dt)
        PlayerState.VAULT, PlayerState.VAULT_TWO_HAND -> {
          val vMult = if (playerState == PlayerState.VAULT) 8.4f else 7.4f
          if (wallContactDir != 0 || ceilingContact) {
            stateTimer = 0f
          } else {
            vx = (if (facingRight) 1f else -1f) * vMult * speedMult
          }
          if (saveData.settings.graphicsQuality.trailsEnabled && trailTimer <= 0f) {
            trailTimer = 0.055f
            addPlayerTrail(alpha = 0.32f, colorHex = 0xFF38BDF8)
          }
        }
        PlayerState.LANDING_ROLL, PlayerState.DIVE_ROLL -> {
          val rollHeading = if (facingRight) 1f else -1f
          val alignedPush = abs(moveDir) > 0.2f && (moveDir > 0f) == facingRight
          if (alignedPush) {
            vx = rollHeading * maxOf(abs(vx), 8.2f * speedMult)
          } else {
            vx = PhysicsConfig.expDamp(vx, if (abs(moveDir) > 0.2f) 3.2f else 1.3f, dt)
          }
        }
        PlayerState.ATTACK_1, PlayerState.ATTACK_2, PlayerState.ATTACK_3, PlayerState.HEAVY_ATTACK -> {
          vx = PhysicsConfig.expDamp(vx, 9.5f, dt)
        }
        PlayerState.DECEL_STOP -> {
          isGroundBraking = true
          vx = PhysicsConfig.expDampCapped(vx, PhysicsConfig.GROUND_DECEL_DAMPING * 1.12f, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
          if (abs(vx) <= PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD) {
            vx = 0f
            stateTimer = 0f
          }
        }
        PlayerState.PIVOT_TURN -> {
          val turnDir = if (facingRight) 1f else -1f
          isGroundBraking = vx * turnDir < -0.05f
          val holdingTurnDir = abs(moveDir) > 0.12f && (moveDir > 0f) == facingRight
          val targetTurnVx =
            when {
              isGroundBraking && holdingTurnDir -> turnDir * PhysicsConfig.WALK_SPEED * 0.65f * speedMult
              holdingTurnDir -> turnDir * PhysicsConfig.WALK_SPEED * 0.85f * speedMult
              else -> 0f
            }
          vx = PhysicsConfig.approachSmooth(
            vx,
            targetTurnVx,
            PhysicsConfig.GROUND_PIVOT_BRAKE_RATE * sens,
            PhysicsConfig.GROUND_PIVOT_MAX_DECEL * sens,
            dt,
          )
          val elapsedPivot = stateDuration - stateTimer
          if (elapsedPivot >= 0.10f && (!holdingTurnDir && abs(vx) <= PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD || (holdingTurnDir && vx * turnDir >= 0.85f))) {
            stateTimer = 0f
          }
        }
        PlayerState.HARD_RECOVERY -> {
          vx = PhysicsConfig.expDamp(vx, 10.5f, dt)
        }
        PlayerState.PRECISION_LAND -> {
          if (abs(moveDir) > 0.12f) {
            val wantSprintLand = input.sprint && abs(moveDir) > 0.25f && (stamina > 5f || (sprintLatched && stamina > 0.5f))
            val targetLandSpeed = (if (moveDir > 0f) 1f else -1f) * PhysicsConfig.targetGroundSpeedForInput(abs(moveDir), wantSprintLand, speedMult)
            if (moveDir * vx < -0.15f && abs(vx) > 0.85f) {
              isGroundBraking = true
              vx = PhysicsConfig.approachSmooth(vx, 0f, PhysicsConfig.GROUND_PIVOT_BRAKE_RATE * sens, PhysicsConfig.GROUND_PIVOT_MAX_DECEL * sens, dt)
            } else {
              facingRight = moveDir > 0f
              val landAccel = if (wantSprintLand) PhysicsConfig.SPRINT_ACCEL_RATE else PhysicsConfig.RUN_ACCEL_RATE
              val landMax = if (wantSprintLand) PhysicsConfig.SPRINT_MAX_ACCEL else PhysicsConfig.RUN_MAX_ACCEL
              vx = PhysicsConfig.approachSmooth(vx, targetLandSpeed, landAccel * sens, landMax * sens, dt)
            }
          } else {
            isGroundBraking = abs(vx) > 0.5f
            vx = PhysicsConfig.expDampCapped(vx, PhysicsConfig.GROUND_DECEL_DAMPING, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
            if (abs(vx) <= PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD) vx = 0f
          }
        }
        else -> Unit
      }
      if (stateTimer <= 1e-5f) {
        val stayLow = isOverheadBlocked()
        val prevCommitted = playerState
        val finishedVaultObsId = activeVaultObstacleId
        if (prevCommitted == PlayerState.VAULT || prevCommitted == PlayerState.VAULT_TWO_HAND) {
          resolvePostVaultOverlap(finishedVaultObsId)
          activeVaultObstacleId = null
        }
        val holdingSprintNow = input.sprint && abs(moveDir) > 0.25f && (stamina > 5f || (sprintLatched && stamina > 0.5f))
        if (!grounded) {
          enterPlayerState(PlayerState.FALLING, duration = 0f)
        } else if (stayLow && abs(moveDir) > 0.1f) {
          enterPlayerState(PlayerState.CRAWL, duration = 0f)
        } else if (stayLow) {
          enterPlayerState(PlayerState.CROUCH, duration = 0f)
        } else if ((prevCommitted == PlayerState.LANDING_ROLL || prevCommitted == PlayerState.DIVE_ROLL || prevCommitted == PlayerState.VAULT || prevCommitted == PlayerState.VAULT_TWO_HAND) && abs(moveDir) > 0.6f) {
          vx = (if (moveDir > 0f) 1f else -1f) * (if (input.sprint) PhysicsConfig.SPRINT_SPEED else PhysicsConfig.RUN_SPEED) * speedMult
          enterPlayerState(if (input.sprint) PlayerState.SPRINT else PlayerState.RUN, duration = 0f, resetAnim = false)
        } else if (abs(moveDir) > 0.08f && (
            prevCommitted == PlayerState.PRECISION_LAND ||
              prevCommitted == PlayerState.HARD_RECOVERY ||
              prevCommitted == PlayerState.LANDING_ROLL ||
              prevCommitted == PlayerState.DIVE_ROLL ||
              prevCommitted == PlayerState.VAULT ||
              prevCommitted == PlayerState.VAULT_TWO_HAND ||
              prevCommitted == PlayerState.PIVOT_TURN ||
              prevCommitted == PlayerState.DECEL_STOP
            )
        ) {
          val resumeGround = groundStateForSpeed(abs(vx), holdingSprintNow)
          enterPlayerState(resumeGround, duration = 0f, resetAnim = false)
        } else if ((prevCommitted == PlayerState.PIVOT_TURN || prevCommitted == PlayerState.DECEL_STOP) && abs(vx) > PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD) {
          val resumeGround = groundStateForSpeed(abs(vx), holdingSprintNow)
          enterPlayerState(resumeGround, duration = 0f, resetAnim = false)
        } else {
          enterPlayerState(PlayerState.IDLE, duration = 0f)
        }

        if (grounded && !stayLow && prevCommitted !in HIT_LOCK_STATES && prevCommitted != PlayerState.HARD_RECOVERY) {
          if (combatBuffer.hasPending(BufferedAction.LIGHT_ATTACK)) {
            val nextIdx = if (prevCommitted in ATTACK_STATES || comboWindowTimer > 0f) (attackChainIndex + 1) % 3 else 0
            val nextAtk =
              when (nextIdx) {
                0 -> PlayerState.ATTACK_1
                1 -> PlayerState.ATTACK_2
                else -> PlayerState.ATTACK_3
              }
            val def = AttackRegistry.forPlayer(nextAtk, saveData.equippedWeapon)
            if (stamina >= def.staminaCost && combatBuffer.consume(BufferedAction.LIGHT_ATTACK)) {
              if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
              startPlayerMeleeAttack(nextAtk, nextIdx)
            }
          } else if (combatBuffer.hasPending(BufferedAction.HEAVY_ATTACK)) {
            val defHeavy = AttackRegistry.forPlayer(PlayerState.HEAVY_ATTACK, saveData.equippedWeapon)
            if (stamina >= defHeavy.staminaCost && combatBuffer.consume(BufferedAction.HEAVY_ATTACK)) {
              if (abs(moveDir) > 0.12f) facingRight = moveDir > 0f
              startPlayerMeleeAttack(PlayerState.HEAVY_ATTACK, 0)
            }
          }
        }
        lockedState = isCommittedGroundOrCombatAction(playerState)
      }
    }

    // Parkour / Interact triggers: Height-aware Vault, Two-Hand Kong Vault, High Climb, or Slide
    if (!lockedState && !overheadBlocked && (combatBuffer.consume(BufferedAction.PARKOUR) || input.interactPressed)) {
      val nearbyVault = findNearbyVaultObstacle()
      if (nearbyVault != null && grounded) {
        val dir = if ((nearbyVault.x + nearbyVault.width * 0.5f) >= px) 1f else -1f
        facingRight = dir > 0f
        val obstacleClass = when {
          nearbyVault.kind == ObstacleKind.HIGH_CLIMB_BLOCK -> ObstacleClass.TALL_WALL
          nearbyVault.height <= 0.75f -> ObstacleClass.LOW_BARRIER
          nearbyVault.height <= 1.15f -> ObstacleClass.WAIST_HIGH
          else -> ObstacleClass.CHEST_HIGH
        }
        val selectedTraversal = TraversalController.selectAction(
          TraversalInput(
            moveX = moveDir,
            sprintHeld = input.sprint,
            jumpPressed = input.jumpBufferedTimer > 0f,
            grounded = grounded,
            obstacle = obstacleClass,
          ),
          speed = abs(vx),
        )
        if (nearbyVault.kind == ObstacleKind.HIGH_CLIMB_BLOCK) {
          val climbX = (nearbyVault.x + nearbyVault.width * 0.5f).coerceIn(minX, maxX)
          val climbY = nearbyVault.y + nearbyVault.height
          if (CollisionSystem.hasClearBodyBox(climbX, climbY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_LOW_HEIGHT, platforms, obstacles)) {
            ledgeTargetX = climbX
            ledgeTargetY = climbY
            vx = 0f
            vy = 0f
            coyoteTimer = 0f
            grounded = false
            groundPlatformId = null
            enterPlayerState(PlayerState.LEDGE_CLIMB, duration = 0.28f)
            parkourScore += 65
            score += 65
            sound.play(SfxType.VAULT)
            addCallout(px, py + 2.0f, "CLIMB +65", 0xFF22D3EE)
            return
          }
        } else if (
          (selectedTraversal == TraversalAction.VAULT || selectedTraversal == TraversalAction.KONG_VAULT) &&
          hasVaultClearance(nearbyVault, dir)
        ) {
          val isKongVault = selectedTraversal == TraversalAction.KONG_VAULT
          val reqHeight = maxOf(
            if (isKongVault) PhysicsConfig.JUMP_HEIGHT_KONG_VAULT else PhysicsConfig.JUMP_HEIGHT_VAULT,
            (nearbyVault.y + nearbyVault.height - py) + 0.10f,
          )
          activeVaultObstacleId = nearbyVault.id
          enterPlayerState(
            if (isKongVault) PlayerState.VAULT_TWO_HAND else PlayerState.VAULT,
            duration = if (isKongVault) 0.40f else 0.36f,
          )
          vy = PhysicsConfig.jumpVelocityForHeight(reqHeight)
          vx = dir * (if (isKongVault) 7.4f else 8.4f) * speedMult
          grounded = false
          groundPlatformId = null
          coyoteTimer = 0f
          parkourScore += if (isKongVault) 60 else 50
          score += if (isKongVault) 60 else 50
          sound.play(SfxType.VAULT)
          addCallout(px, py + 1.9f, if (isKongVault) "KONG VAULT +60" else "VAULT +50", 0xFF22D3EE)
        }
      } else if (grounded && (abs(vx) > 2.0f || abs(moveDir) > 0.2f)) {
        if (abs(moveDir) > 0.1f) facingRight = moveDir > 0f
        enterPlayerState(PlayerState.SLIDE, duration = 0.44f)
        vx = TraversalController.slideEntryVelocity(vx, facingRight, speedMult)
        sound.play(SfxType.SLIDE)
        spawnDust(px, py, 6)
      }
      lockedState = isCommittedGroundOrCombatAction(playerState)
    }

    // Crouch / Crawl / Slide / Drop-down
    val forcedLow = grounded && overheadBlocked
    val crouchInterruptible = !lockedState || playerState == PlayerState.PRECISION_LAND
    if ((input.isCrouchOrDown() || forcedLow) && grounded && crouchInterruptible) {
      val onOneWay = findStandingOneWayPlatform()
      if (!forcedLow && onOneWay != null && input.jumpBufferedTimer > 0f) {
        input.jumpBufferedTimer = 0f
        coyoteTimer = 0f
        dropThroughTimer = 0.28f
        grounded = false
        groundPlatformId = null
        py -= 0.14f
        vy = -2.2f
        enterPlayerState(PlayerState.DROP_DOWN, duration = 0f)
        return
      } else if (abs(vx) >= TraversalTuning.SLIDE_MIN_ENTRY_SPEED && !forcedLow && playerState != PlayerState.CRAWL) {
        enterPlayerState(PlayerState.SLIDE, duration = 0.42f)
        vx = TraversalController.slideEntryVelocity(vx, facingRight, speedMult)
        sound.play(SfxType.SLIDE)
      } else if (abs(moveDir) > 0.12f) {
        facingRight = moveDir > 0f
        if (playerState != PlayerState.CRAWL) enterPlayerState(PlayerState.CRAWL, duration = 0f)
        val targetCrawl = (if (moveDir > 0f) 1f else -1f) * PhysicsConfig.CRAWL_SPEED * speedMult
        vx = PhysicsConfig.approachSmooth(vx, targetCrawl, PhysicsConfig.WALK_ACCEL_RATE * sens, PhysicsConfig.WALK_MAX_ACCEL * sens, dt)
      } else {
        if (playerState != PlayerState.CROUCH) enterPlayerState(PlayerState.CROUCH, duration = 0f)
        vx = PhysicsConfig.expDampCapped(vx, 12f, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
        if (abs(vx) <= PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD) vx = 0f
      }
    } else if ((playerState == PlayerState.CROUCH || playerState == PlayerState.CRAWL) && !input.isCrouchOrDown() && !forcedLow) {
      enterPlayerState(PlayerState.IDLE, duration = 0f, resetAnim = false)
    }

    // Horizontal Locomotion with frame-rate-independent acceleration, pivot braking & crisp stopping
    val canGroundLocomote =
      !lockedState &&
        playerState !in GROUND_LOCO_BLOCKED_STATES
    if (!input.sprint) {
      sprintExhausted = false
    } else if (sprintLatched && stamina <= 0.5f) {
      sprintExhausted = true
    } else if (sprintExhausted && stamina >= 18f) {
      sprintExhausted = false
    }
    val holdingSprintInput = input.sprint && !sprintExhausted && abs(moveDir) > 0.25f && (stamina > 5f || (sprintLatched && stamina > 0.5f))
    if (canGroundLocomote) {
      if (grounded && abs(moveDir) > 0.25f && moveDir * vx < -0.5f && abs(vx) > PhysicsConfig.PIVOT_TURN_MIN_SPEED) {
        facingRight = moveDir > 0f
        sprintLatched = false
        isGroundBraking = true
        enterPlayerState(PlayerState.PIVOT_TURN, duration = 0.24f)
        spawnDust(px, py, 5)
      } else if (grounded && abs(moveDir) <= 0.08f && abs(vx) > PhysicsConfig.DECEL_STOP_MIN_SPEED) {
        sprintLatched = false
        isGroundBraking = true
        enterPlayerState(PlayerState.DECEL_STOP, duration = 0.24f)
        vx = PhysicsConfig.expDampCapped(vx, PhysicsConfig.GROUND_DECEL_DAMPING * 1.12f, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
        spawnDust(px, py, 4)
      } else if (abs(moveDir) > 0.08f) {
        val reversingOnGround = grounded && moveDir * vx < -0.05f && abs(vx) > PhysicsConfig.GROUND_REVERSE_SNAP_SPEED
        if (reversingOnGround) {
          // Brake existing forward momentum cleanly before turning character facing to prevent moonwalking
          facingRight = vx > 0f
          sprintLatched = false
          isGroundBraking = true
          vx = PhysicsConfig.approachSmooth(vx, 0f, PhysicsConfig.GROUND_PIVOT_BRAKE_RATE * sens, PhysicsConfig.GROUND_PIVOT_MAX_DECEL * sens, dt)
        } else {
          val moveMag = abs(moveDir)
          val wantSprint = grounded && holdingSprintInput
          val wantRun = !wantSprint && moveMag > 0.48f
          val targetMag = PhysicsConfig.targetGroundSpeedForInput(moveMag, wantSprint, speedMult)
          val targetSpeed = (if (moveDir > 0f) 1f else -1f) * targetMag
          if (grounded) {
            facingRight = moveDir > 0f
            sprintLatched = wantSprint
            if (wantSprint) stamina = (stamina - 7.5f * dt).coerceAtLeast(0f)
            val isSlowingDown = abs(targetSpeed) + 0.25f < abs(vx)
            val rate =
              when {
                isSlowingDown -> PhysicsConfig.GROUND_DECEL_DAMPING
                wantSprint -> PhysicsConfig.SPRINT_ACCEL_RATE
                wantRun -> PhysicsConfig.RUN_ACCEL_RATE
                else -> PhysicsConfig.WALK_ACCEL_RATE
              }
            val maxAccel =
              when {
                isSlowingDown -> PhysicsConfig.GROUND_DECEL_MAX_RATE
                wantSprint -> PhysicsConfig.SPRINT_MAX_ACCEL
                wantRun -> PhysicsConfig.RUN_MAX_ACCEL
                else -> PhysicsConfig.WALK_MAX_ACCEL
              }
            vx = PhysicsConfig.approachSmooth(vx, targetSpeed, rate * sens, maxAccel * sens, dt)
          } else {
            sprintLatched = false
            val reversingInAir = moveDir * vx < -0.05f
            if (reversingInAir) {
              // Smooth airborne counter-steering without instant velocity/facing snap
              vx = PhysicsConfig.approachExp(vx, targetSpeed, PhysicsConfig.AIR_TURN_RATE * sens, dt)
              if (abs(vx) <= 1.6f) {
                facingRight = moveDir > 0f
              }
            } else {
              facingRight = moveDir > 0f
              if (abs(vx) <= abs(targetSpeed)) {
                vx = PhysicsConfig.approachExp(vx, targetSpeed, PhysicsConfig.AIR_ACCEL_RATE * sens, dt)
              } else {
                // Preserve existing forward jump momentum with minimal gentle drag
                val damped = PhysicsConfig.expDamp(vx, PhysicsConfig.AIR_DRAG_DAMPING * 0.45f, dt)
                vx = if (targetSpeed >= 0f) maxOf(damped, targetSpeed) else minOf(damped, targetSpeed)
              }
            }
          }
        }
      } else {
        sprintLatched = false
        // Acceleration-capped exponential damping when no horizontal input
        if (grounded) {
          if (abs(vx) > 0.35f) isGroundBraking = true
          vx = PhysicsConfig.expDampCapped(vx, PhysicsConfig.GROUND_DECEL_DAMPING, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
          if (abs(vx) <= PhysicsConfig.IDLE_STOP_SPEED_THRESHOLD) vx = 0f
        } else {
          vx = PhysicsConfig.expDamp(vx, PhysicsConfig.AIR_DRAG_DAMPING, dt)
        }
      }
    } else if (playerState == PlayerState.BLOCK) {
      sprintLatched = false
      vx = PhysicsConfig.expDampCapped(vx, 10f, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
      if (!input.blockHeld) enterPlayerState(PlayerState.IDLE, duration = 0f, resetAnim = false)
    } else {
      sprintLatched = false
    }

    if (grounded) {
      coyoteTimer = 0.13f
      airJumpsUsed = 0
    } else {
      coyoteTimer = (coyoteTimer - dt).coerceAtLeast(0f)
    }

    // Calibrated Jumps (v = sqrt(2 * g * targetHeight))
    if (input.jumpBufferedTimer > 0f && !overheadBlocked && !inHitLock) {
      if (playerState == PlayerState.PIVOT_TURN && grounded) {
        input.jumpBufferedTimer = 0f
        coyoteTimer = 0f
        grounded = false
        val dir = if (facingRight) 1f else -1f
        vx = dir * 7.0f * speedMult
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_SIDE_FLIP) * jumpMult
        enterPlayerState(PlayerState.SIDE_FLIP, duration = 0.64f)
        parkourScore += 60
        score += 60
        sound.play(SfxType.JUMP)
        addCallout(px, py + 2.0f, "SIDE FLIP +60", 0xFF22D3EE)
      } else if (playerState == PlayerState.SLIDE && grounded) {
        input.jumpBufferedTimer = 0f
        coyoteTimer = 0f
        grounded = false
        val dir = if (facingRight) 1f else -1f
        vx = dir * 9.8f * speedMult
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_LONG) * jumpMult
        enterPlayerState(PlayerState.LONG_JUMP, duration = 0.56f)
        parkourScore += 45
        score += 45
        sound.play(SfxType.JUMP)
        spawnDust(px, py, 6)
        addCallout(px, py + 1.9f, "LONG JUMP +45", 0xFF22D3EE)
      } else if (playerState == PlayerState.CROUCH && grounded) {
        input.jumpBufferedTimer = 0f
        coyoteTimer = 0f
        grounded = false
        vx *= 0.45f
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_HIGH) * jumpMult
        enterPlayerState(PlayerState.HIGH_JUMP, duration = 0.78f)
        parkourScore += 35
        score += 35
        sound.play(SfxType.JUMP)
        spawnDust(px, py, 7)
        addCallout(px, py + 1.9f, "HIGH JUMP +35", 0xFF22D3EE)
      } else if (playerState == PlayerState.DODGE || (playerState == PlayerState.BLOCK && grounded)) {
        input.jumpBufferedTimer = 0f
        coyoteTimer = 0f
        grounded = false
        val backDir = if (facingRight) -1f else 1f
        vx = backDir * 6.3f * speedMult
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_BACK_FLIP) * jumpMult
        enterPlayerState(PlayerState.BACK_FLIP, duration = 0.62f)
        invulnTimer = 0.16f
        parkourScore += 55
        score += 55
        sound.play(SfxType.JUMP)
        addCallout(px, py + 2.0f, "BACKFLIP +55", 0xFF22D3EE)
      } else if (coyoteTimer > 0f && playerState !in GROUND_JUMP_BLOCKED_STATES) {
        input.jumpBufferedTimer = 0f
        coyoteTimer = 0f
        grounded = false
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_NORMAL) * jumpMult
        val nextJumpState =
          when {
            abs(vx) > PhysicsConfig.SPRINT_SPEED * 0.85f -> PlayerState.FRONT_FLIP
            abs(vx) > PhysicsConfig.RUN_SPEED * 0.92f -> PlayerState.LONG_JUMP
            else -> PlayerState.JUMP
          }
        enterPlayerState(nextJumpState, duration = if (nextJumpState == PlayerState.JUMP) 0.12f else 0.66f)
        sound.play(SfxType.JUMP)
        spawnDust(px, py, 6)
      } else if ((wallContactDir != 0 || wallCoyoteTimer > 0f) && !grounded) {
        val activeWallDir = if (wallContactDir != 0) wallContactDir else lastWallContactDir
        input.jumpBufferedTimer = 0f
        wallCoyoteTimer = 0f
        vx = -activeWallDir * 7.2f * speedMult
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_WALL) * jumpMult
        facingRight = activeWallDir < 0
        enterPlayerState(PlayerState.WALL_JUMP, duration = 0.36f)
        parkourScore += 75
        score += 75
        sound.play(SfxType.WALL_KICK)
        spawnSparks(px + activeWallDir * 0.35f, py + 1.0f, 7, 0xFF22D3EE)
        addCallout(px, py + 2.0f, "WALL JUMP +75", 0xFF22D3EE)
        wallContactDir = 0
      } else if (upg.doubleJumpUnlocked && airJumpsUsed == 0 && !grounded && stamina >= 12f) {
        input.jumpBufferedTimer = 0f
        airJumpsUsed = 1
        stamina -= 12f
        vy = PhysicsConfig.jumpVelocityForHeight(PhysicsConfig.JUMP_HEIGHT_DOUBLE) * jumpMult
        enterPlayerState(PlayerState.AERIAL_TWIST, duration = 0.60f)
        sound.play(SfxType.JUMP)
        spawnDust(px, py, 5)
      }
    }

    // Midpoint (Velocity Verlet) gravity integration with responsive jump cut & fall acceleration
    val pushingIntoWall = wallContactDir != 0 && ((wallContactDir > 0 && moveDir > 0.2f) || (wallContactDir < 0 && moveDir < -0.2f))
    var halfGravStep = 0f
    if (pushingIntoWall && vy < 0f && !grounded) {
      vy = maxOf(vy - PhysicsConfig.WALL_SLIDE_FRICTION_DECEL * dt, PhysicsConfig.WALL_SLIDE_MAX_FALL_SPEED)
    } else {
      val jumpCutActive =
        !input.jumpHeld &&
          vy > 2.2f &&
          (isAerialTimedState(playerState) || playerState in JUMP_CUT_EXTRA_STATES)
      val gravMult =
        when {
          jumpCutActive -> PhysicsConfig.JUMP_CUT_GRAVITY_MULT
          vy < 0f -> PhysicsConfig.FALL_GRAVITY_MULT
          else -> 1f
        }
      halfGravStep = 0.5f * PhysicsConfig.GRAVITY * gravMult * dt
      vy = (vy - halfGravStep).coerceAtLeast(PhysicsConfig.TERMINAL_FALL_SPEED)
      if (jumpCutActive && isAerialTimedState(playerState) && stateTimer > 0.08f) {
        stateTimer -= dt * 0.85f
      }
    }

    val wasGrounded = grounded
    val ignoreVaultObs = playerState == PlayerState.VAULT || playerState == PlayerState.VAULT_TWO_HAND
    val vaultObsId = if (ignoreVaultObs) activeVaultObstacleId else null
    val res =
      CollisionSystem.stepCharacterPhysics(
        startX = px,
        startY = py,
        startVx = vx,
        startVy = vy,
        halfWidth = PhysicsConfig.PLAYER_HALF_WIDTH,
        bodyHeight = CollisionSystem.playerHeightForState(playerState),
        dt = dt,
        minX = minX,
        maxX = maxX,
        platforms = platforms,
        obstacles = obstacles,
        dropThroughOneWay = dropThroughTimer > 0f,
        ignoreVaultObstacles = ignoreVaultObs,
        recordWallOnRooftop = false,
        wasGrounded = wasGrounded,
        vaultingObstacleId = vaultObsId,
      )
    px = res.x
    py = res.y
    vx = res.vx
    vy =
      if (halfGravStep > 0f && !res.grounded && !res.ceilingContact) {
        (res.vy - halfGravStep).coerceAtLeast(PhysicsConfig.TERMINAL_FALL_SPEED)
      } else {
        res.vy
      }
    grounded = res.grounded
    groundPlatformId = res.groundPlatformId
    wallContactDir = res.wallContactDir
    ceilingContact = res.ceilingContact
    if (wallContactDir != 0 && !grounded) {
      wallCoyoteTimer = 0.14f
      lastWallContactDir = wallContactDir
    }
    val impactVy = res.impactVy

    // Automatic Ledge Grab check while airborne
    if (!grounded &&
      vy < 1.5f &&
      ledgeGrabCooldown <= 0f &&
      dropThroughTimer <= 0f &&
      !input.isCrouchOrDown() &&
      playerState !in LEDGE_GRAB_BLOCKED_STATES
    ) {
      checkLedgeGrab(moveDir)
    }

    val rawLocomotionAccelX = if (grounded && dt > 0.0001f) ((vx - prevVxForAccel) / dt).coerceIn(-35f, 35f) else 0f
    locomotionAccelX = if (grounded) PhysicsConfig.approachExp(locomotionAccelX, rawLocomotionAccelX, 16f, dt) else 0f
    if (res.wallContactDir != 0) locomotionAccelX = 0f

    // Impact-scaled Landing Resolution calibrated for Earth-gravity impact velocities
    if (!wasGrounded && grounded) {
      activeVaultObstacleId = null
      val explicitCushion = input.isCrouchOrDown() || combatBuffer.hasPending(BufferedAction.PARKOUR)
      val hasHorizontalRollMomentum = abs(vx) > 2.2f || abs(moveDir) > 0.25f
      landingImpactIntensity = ((-impactVy - 3.0f) / 10.5f).coerceIn(0.15f, 1.0f)
      if (impactVy < -12.8f && !explicitCushion && abs(moveDir) <= 0.45f) {
        enterPlayerState(PlayerState.HARD_RECOVERY, duration = 0.38f + landingImpactIntensity * 0.10f)
        vx *= 0.2f
        sound.play(SfxType.LAND)
        spawnDust(px, py, 12)
        camera.addShake(0.22f, saveData.settings)
      } else if ((impactVy < -9.6f && (hasHorizontalRollMomentum || explicitCushion)) || (impactVy < -7.5f && explicitCushion)) {
        enterPlayerState(PlayerState.LANDING_ROLL, duration = 0.30f + landingImpactIntensity * 0.10f)
        parkourScore += 40
        score += 40
        sound.play(SfxType.LAND)
        spawnDust(px, py, 10)
        addCallout(px, py + 1.8f, "TECH ROLL +40", 0xFF22D3EE)
      } else if (impactVy < -3.2f) {
        enterPlayerState(PlayerState.PRECISION_LAND, duration = 0.11f + landingImpactIntensity * 0.09f)
        if (abs(moveDir) <= 0.12f) {
          vx = PhysicsConfig.expDampCapped(vx, PhysicsConfig.GROUND_DECEL_DAMPING, PhysicsConfig.GROUND_DECEL_MAX_RATE, dt)
        }
        sound.play(SfxType.LAND)
        spawnDust(px, py, 6)
      } else {
        val nextLand = groundStateForSpeed(abs(vx), holdingSprintInput)
        enterPlayerState(nextLand, duration = 0f, resetAnim = false)
      }
    }

    for (p in platforms) {
      if (p.kind == PlatformKind.HAZARD_ELECTRIC &&
        px in (p.left - 0.15f)..(p.right + 0.15f) &&
        abs(py - p.top) < 0.35f &&
        invulnTimer <= 0f &&
        !CombatSystem.isDodgeIFrameActive(playerState, stateDuration - stateTimer)
      ) {
        damagePlayer(14f, knockDir = if (vx >= 0f) -1f else 1f, impulse = 360f)
        vy = 5.0f
      }
    }

    if (py < deathY) {
      hp = 0f
      triggerDeath()
      return
    }

    // Advance timed aerial states & resolve idle/locomotion/airborne fallbacks
    if (isAerialTimedState(playerState) && !grounded && wallContactDir == 0) {
      stateTimer = (stateTimer - dt).coerceAtLeast(0f)
    }

    if (!grounded && (
        playerState == PlayerState.DECEL_STOP ||
          playerState == PlayerState.PIVOT_TURN ||
          playerState == PlayerState.PRECISION_LAND ||
          playerState == PlayerState.CROUCH ||
          playerState == PlayerState.CRAWL ||
          playerState == PlayerState.BLOCK
        )
    ) {
      val airFromLedge = if (wallContactDir != 0) PlayerState.WALL_RUN else PlayerState.FALLING
      enterPlayerState(airFromLedge, duration = 0f, resetAnim = airFromLedge == PlayerState.WALL_RUN)
    }

    val stillLocked =
      isCommittedGroundOrCombatAction(playerState) ||
        playerState in STILL_LOCKED_EXTRA_STATES
    if (!stillLocked) {
      if (!grounded) {
        val nextAir =
          when {
            wallContactDir != 0 -> PlayerState.WALL_RUN
            playerState in FLIP_AIR_STATES &&
              (stateTimer > 0f || (stateDuration == 0f && vy > -2f)) -> playerState
            playerState in APEX_AIR_STATES &&
              (stateTimer > 0f || vy > 0.6f) -> playerState
            playerState == PlayerState.JUMP && stateTimer > 0f && vy > 0.6f -> PlayerState.JUMP
            vy > 0.6f -> PlayerState.RISING
            else -> PlayerState.FALLING
          }
        if (nextAir != playerState) {
          enterPlayerState(nextAir, duration = 0f, resetAnim = nextAir == PlayerState.WALL_RUN)
        }
      } else {
        val speed = abs(vx)
        val nextGround = groundStateForSpeed(speed, holdingSprintInput)
        if (nextGround != playerState) {
          if (playerState == PlayerState.IDLE && nextGround != PlayerState.IDLE) {
            gaitPhase = 0.20f
            prevGaitPhase = 0.20f
          } else if (nextGround == PlayerState.IDLE) {
            gaitPhase = 0f
            prevGaitPhase = 0f
          }
          enterPlayerState(nextGround, duration = 0f, resetAnim = nextGround == PlayerState.IDLE)
        }
      }
    }

    // Distance-locked gait phase synchronized 1:1 with StickmanRig stride sweep
    if (grounded && playerState in GAIT_ACTIVE_STATES) {
      val speed = abs(vx)
      val cycleLen = PhysicsConfig.gaitCycleLength(speed, isCrawl = playerState == PlayerState.CRAWL)
      val prevPhase = gaitPhase
      gaitPhase += (speed * dt / cycleLen) * (2f * PI).toFloat()
      if ((gaitPhase / PI.toFloat()).toInt() != (prevPhase / PI.toFloat()).toInt() && speed > 0.65f && !isGroundBraking) {
        sound.play(SfxType.FOOTSTEP)
        if (playerState == PlayerState.SPRINT) spawnDust(px, py, 2)
      }
    }

    if (playerState == PlayerState.WALL_RUN && wallContactDir != 0 && trailTimer <= 0f) {
      trailTimer = 0.085f
      spawnSparks(px + wallContactDir * 0.28f, py + 0.55f, 2, 0xFF38BDF8)
      if (saveData.settings.graphicsQuality.trailsEnabled) {
        addPlayerTrail(alpha = 0.30f, colorHex = 0xFF38BDF8)
      }
    }
    if (isAerialTimedState(playerState) && saveData.settings.graphicsQuality.trailsEnabled && trailTimer <= 0f) {
      trailTimer = 0.06f
      addPlayerTrail(alpha = 0.26f, colorHex = 0xFF38BDF8)
    }
  }

  private fun evaluatePlayerActiveAttack(dt: Float) {
    val inst = activePlayerAttack ?: return
    if (playerState !in ATTACK_STATES) {
      activePlayerAttack = null
      return
    }
    inst.elapsedSeconds += dt
    inst.frameElapsed++

    val pose =
      StickmanRig.poseForPlayer(
        state = playerState,
        t = animTime,
        vx = vx,
        vy = vy,
        weapon = inst.definition.weaponType,
        progress = stateProgress,
        gaitPhase = gaitPhase,
        impactIntensity = landingImpactIntensity,
        wallContactDir = wallContactDir,
      )
    val (anchors, strikeSeg) =
      CombatSystem.computePlayerStrikeSegment(
        px = px,
        py = py,
        facingRight = facingRight,
        pose = pose,
        weapon = inst.definition.weaponType,
        def = inst.definition,
      )

    val phase = inst.definition.phaseAtProgress(stateProgress)
    if (phase == AttackPhase.ACTIVE) {
      val atkMult = 1f + saveData.upgrades.attackLevel * 0.18f
      val dmg = inst.definition.baseDamage * atkMult
      val dir = if (facingRight) 1f else -1f
      var hitAnything = false

      for (e in enemies) {
        if (e.aiState == EnemyAIState.DEFEATED) continue
        val hitsSoFar = inst.hitTargetsCount[e.id] ?: 0
        if (hitsSoFar >= inst.definition.maxHitsPerTarget) continue
        if (!CombatSystem.isTargetInFront(px, facingRight, e.x, backAllowance = 0.20f)) continue
        if (CombatSystem.isBlockedBySolidGeometry(anchors.chestX, anchors.chestY, e.x, e.y + 1.0f, platforms)) continue

        val enemyPose = StickmanRig.poseForEnemy(e)
        val hurtboxes = CombatSystem.enemyHurtboxes(e, enemyPose)
        if (CombatSystem.doesSweptStrikeHitHurtboxes(strikeSeg, inst, hurtboxes)) {
          inst.hitTargetsCount[e.id] = hitsSoFar + 1
          hitAnything = true

          // Context-aware enemy evade only when idle/chasing and off dodge cooldown
          val dodgeEligible =
            (e.type == EnemyType.ELITE_OPERATIVE || e.type == EnemyType.FAST_ATTACKER) &&
              !inst.definition.isHeavy &&
              e.dodgeCooldown <= 0f &&
              e.grounded &&
              e.aiState in ENEMY_DODGE_ELIGIBLE_STATES
          if (dodgeEligible && rng.nextFloat() < 0.24f) {
            combatDirector.setEnemyState(e, EnemyAIState.DODGE, 0.28f)
            e.dodgeCooldown = 2.5f
            e.vx = dir * 6.8f
            sound.play(SfxType.SLIDE)
            addCallout(e.x, e.y + 1.9f, "EVADE", 0xFFFB923C)
          } else {
            applyAttackHitToEnemy(
              e = e,
              attackId = inst.attackId,
              baseDamage = dmg,
              dir = dir,
              def = inst.definition,
              impactPointX = strikeSeg.x2,
              impactPointY = strikeSeg.y2,
              attackerX = px,
            )
          }
          if (!inst.definition.multiTarget) break
        }
      }

      val hitObs = CombatSystem.findHittableObstacles(px, facingRight, strikeSeg, obstacles, inst.destroyedObstacleIds, platforms)
      for (obs in hitObs) {
        inst.destroyedObstacleIds.add(obs.id)
        hitAnything = true
        damageObstacle(obs, dmg)
      }

      if (hitAnything) {
        val tier = inst.definition.hitStopTier
        hitStopTimer = maxOf(hitStopTimer, tier.durationSeconds)
        if (inst.definition.isHeavy) triggerHaptic()
        camera.addShake(if (inst.definition.isHeavy) 0.28f else 0.12f, saveData.settings)
      }
    }

    inst.prevWeaponBaseX = strikeSeg.x1
    inst.prevWeaponBaseY = strikeSeg.y1
    inst.prevWeaponTipX = strikeSeg.x2
    inst.prevWeaponTipY = strikeSeg.y2
    inst.hasPrevSample = true

    if (saveData.settings.graphicsQuality.trailsEnabled && trailTimer <= 0f) {
      trailTimer = 0.045f
      addPlayerTrail(alpha = 0.45f, colorHex = saveData.equippedWeapon.trailHex)
    }
  }

  private fun isOverheadBlocked(): Boolean {
    val halfW = 0.28f
    val standingTop = py + 1.68f
    for (i in obstacles.indices) {
      val obs = obstacles[i]
      if (!obs.destroyed &&
        obs.kind == ObstacleKind.SLIDE_OVERHEAD &&
        px + halfW > obs.x &&
        px - halfW < obs.x + obs.width &&
        py <= obs.y + 0.1f &&
        standingTop > obs.y
      ) {
        return true
      }
    }
    for (i in platforms.indices) {
      val p = platforms[i]
      if ((p.kind == PlatformKind.ROOFTOP || p.kind == PlatformKind.WALL_PILLAR || p.kind == PlatformKind.CRANE_MOVING) &&
        px + halfW > p.left &&
        px - halfW < p.right &&
        py < p.bottom &&
        standingTop > p.bottom
      ) {
        return true
      }
    }
    return false
  }

  private fun hasVaultClearance(obs: Obstacle, dir: Float): Boolean {
    val obsLeft = obs.x
    val obsRight = obs.x + obs.width
    val corridorStart = if (dir > 0f) minOf(px, obsLeft) else obsLeft - 1.35f
    val corridorEnd = if (dir > 0f) obsRight + 1.35f else maxOf(px, obsRight)
    val checkBottom = obs.y + 0.15f
    val checkTop = obs.y + obs.height + PhysicsConfig.PLAYER_VAULT_HEIGHT + 0.35f

    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind == PlatformKind.LADDER) continue
      if (p.kind == PlatformKind.WALL_PILLAR || p.kind == PlatformKind.ROOFTOP || p.kind == PlatformKind.CRANE_MOVING) {
        val landZoneOverlap =
          if (dir > 0f) p.left < obsRight + 1.15f && p.right > obsRight - 0.10f
          else p.right > obsLeft - 1.15f && p.left < obsLeft + 0.10f
        if (landZoneOverlap && p.top > checkBottom && p.bottom < checkTop) {
          return false
        }
        // Check ceiling overhang directly above obstacle
        if (p.left < corridorEnd && p.right > corridorStart && p.bottom < checkTop && p.bottom > obs.y + obs.height - 0.10f) {
          return false
        }
      }
    }

    for (i in obstacles.indices) {
      val other = obstacles[i]
      if (other.destroyed || other.id == obs.id) continue
      val otherTop = other.y + other.height
      if (other.kind == ObstacleKind.SLIDE_OVERHEAD) {
        if (other.x < corridorEnd && other.x + other.width > corridorStart && other.y < checkTop && otherTop > obs.y + obs.height) {
          return false
        }
      } else {
        val blockingLanding =
          if (dir > 0f) other.x < obsRight + 1.05f && other.x + other.width > obsRight - 0.05f
          else other.x + other.width > obsLeft - 1.05f && other.x < obsLeft + 0.05f
        if (blockingLanding && otherTop > checkBottom && other.y < checkTop) {
          return false
        }
      }
    }
    return true
  }

  private fun resolvePostVaultOverlap(vaultObsId: String?) {
    if (vaultObsId == null) return
    var obs: Obstacle? = null
    for (i in obstacles.indices) {
      val candidate = obstacles[i]
      if (!candidate.destroyed && candidate.id == vaultObsId) {
        obs = candidate
        break
      }
    }
    if (obs == null) return
    val obsTop = obs.y + obs.height
    val bodyH = CollisionSystem.playerHeightForState(PlayerState.IDLE)
    if (px + PhysicsConfig.PLAYER_HALF_WIDTH > obs.x &&
      px - PhysicsConfig.PLAYER_HALF_WIDTH < obs.x + obs.width &&
      py < obsTop - 0.02f &&
      py + bodyH > obs.y + 0.02f
    ) {
      if (py >= obsTop - 0.42f &&
        CollisionSystem.hasClearBodyBox(px, obsTop, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_LOW_HEIGHT, platforms, obstacles)
      ) {
        py = obsTop
        vy = 0f
        grounded = true
      } else {
        val pushRight = (obs.x + obs.width + PhysicsConfig.PLAYER_HALF_WIDTH).coerceIn(minX, maxX)
        val pushLeft = (obs.x - PhysicsConfig.PLAYER_HALF_WIDTH).coerceIn(minX, maxX)
        val candX = if (facingRight) pushRight else pushLeft
        if (CollisionSystem.hasClearBodyBox(candX, py, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles)) {
          px = candX
        } else {
          px = if (abs(px - pushLeft) <= abs(pushRight - px)) pushLeft else pushRight
        }
        vx = 0f
      }
    }
  }

  private fun checkLedgeGrab(moveDir: Float) {
    val reachX = 0.58f
    val handY = py + 1.55f
    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind == PlatformKind.LADDER || p.kind == PlatformKind.HAZARD_ELECTRIC) continue
      if (abs(handY - p.top) < 0.34f) {
        if (moveDir > 0.2f && abs((px + reachX) - p.left) < 0.38f && px < p.left) {
          val hangX = (p.left - 0.34f).coerceIn(minX, maxX)
          val hangY = p.top - 1.55f
          val targetX = (p.left + 0.55f).coerceIn(minX, maxX)
          val targetY = p.top
          if (CollisionSystem.hasClearBodyBox(hangX, hangY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles) &&
            CollisionSystem.hasClearBodyBox(targetX, targetY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_LOW_HEIGHT, platforms, obstacles)
          ) {
            px = hangX
            py = hangY
            ledgeTargetX = targetX
            ledgeTargetY = targetY
            facingRight = true
            vx = 0f
            vy = 0f
            coyoteTimer = 0f
            enterPlayerState(PlayerState.LEDGE_GRAB, duration = 0f)
            sound.play(SfxType.LAND)
            return
          }
        }
        if (moveDir < -0.2f && abs((px - reachX) - p.right) < 0.38f && px > p.right) {
          val hangX = (p.right + 0.34f).coerceIn(minX, maxX)
          val hangY = p.top - 1.55f
          val targetX = (p.right - 0.55f).coerceIn(minX, maxX)
          val targetY = p.top
          if (CollisionSystem.hasClearBodyBox(hangX, hangY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_STAND_HEIGHT, platforms, obstacles) &&
            CollisionSystem.hasClearBodyBox(targetX, targetY, PhysicsConfig.PLAYER_HALF_WIDTH, PhysicsConfig.PLAYER_LOW_HEIGHT, platforms, obstacles)
          ) {
            px = hangX
            py = hangY
            ledgeTargetX = targetX
            ledgeTargetY = targetY
            facingRight = false
            vx = 0f
            vy = 0f
            coyoteTimer = 0f
            enterPlayerState(PlayerState.LEDGE_GRAB, duration = 0f)
            sound.play(SfxType.LAND)
            return
          }
        }
      }
    }
  }

  private fun findOverlappingLadder(): Platform? {
    var best: Platform? = null
    var bestDist = Float.MAX_VALUE
    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind != PlatformKind.LADDER) continue
      if (px in (p.left - PhysicsConfig.LADDER_ATTACH_HALF_RANGE)..(p.right + PhysicsConfig.LADDER_ATTACH_HALF_RANGE) &&
        py in (p.bottom - 0.18f)..(p.top + 0.16f)
      ) {
        val d = abs(px - (p.x + p.width * 0.5f))
        if (d < bestDist) {
          bestDist = d
          best = p
        }
      }
    }
    return best
  }

  private fun findAttachableLadder(wantUp: Boolean, wantDown: Boolean, wantInteract: Boolean): Platform? {
    var best: Platform? = null
    var bestDist = Float.MAX_VALUE
    for (i in platforms.indices) {
      val p = platforms[i]
      if (p.kind != PlatformKind.LADDER) continue
      if (px !in (p.left - PhysicsConfig.LADDER_ATTACH_HALF_RANGE)..(p.right + PhysicsConfig.LADDER_ATTACH_HALF_RANGE)) continue
      val canUp = (wantUp || wantInteract) && py in (p.bottom - 0.16f)..(p.top - 0.14f)
      val canDown = (wantDown || wantInteract) && py in (p.bottom + 0.22f)..(p.top + 0.16f)
      if (canUp || canDown) {
        val d = abs(px - (p.x + p.width * 0.5f))
        if (d < bestDist) {
          bestDist = d
          best = p
        }
      }
    }
    return best
  }

  private fun findStandingOneWayPlatform(): Platform? {
    val footHalfW = (PhysicsConfig.PLAYER_HALF_WIDTH - 0.02f).coerceAtLeast(0.14f)
    for (i in platforms.indices) {
      val p = platforms[i]
      if ((p.kind == PlatformKind.FIRE_ESCAPE || p.kind == PlatformKind.BRIDGE || p.kind == PlatformKind.PIPE_WALKWAY) &&
        px + footHalfW > p.left &&
        px - footHalfW < p.right &&
        abs(py - p.top) < 0.15f
      ) {
        return p
      }
    }
    return null
  }

  private fun findNearbyVaultObstacle(): Obstacle? {
    val dir = if (facingRight) 1f else -1f
    var best: Obstacle? = null
    var bestDist = Float.MAX_VALUE
    for (i in obstacles.indices) {
      val obs = obstacles[i]
      if (obs.destroyed) continue
      val validKind =
        obs.kind == ObstacleKind.VAULT_BARRIER ||
          obs.kind == ObstacleKind.BREAKABLE_CRATE ||
          obs.kind == ObstacleKind.HIGH_CLIMB_BLOCK
      if (!validKind) continue
      val validHeight =
        if (obs.kind == ObstacleKind.HIGH_CLIMB_BLOCK) obs.height in 0.90f..2.20f
        else obs.height in 0.42f..1.55f
      if (!validHeight) continue
      if (abs(py - obs.y) > 0.35f) continue
      val dist = if (dir > 0f) obs.x - px else px - (obs.x + obs.width)
      if (dist in -0.25f..1.85f && abs(dist) < bestDist) {
        bestDist = abs(dist)
        best = obs
      }
    }
    return best
  }

  private fun updateProjectiles(dt: Float) {
    val it = projectiles.iterator()
    while (it.hasNext()) {
      val pr = it.next()
      val prevPrX = pr.x
      val prevPrY = pr.y
      pr.life -= dt
      if (pr.isThrowable) {
        pr.vy += -15.5f * dt
      }
      pr.x += pr.vx * dt
      pr.y += pr.vy * dt

      // Solid wall occlusion stops non-throwable energy projectiles
      if (!pr.isThrowable && CollisionSystem.isSegmentOccludedByWorld(prevPrX, prevPrY, pr.x, pr.y, platforms)) {
        spawnSparks(pr.x, pr.y, 5, pr.colorHex)
        it.remove()
        continue
      }

      if (pr.life <= 0f) {
        if (pr.isThrowable) {
          triggerExplosion(pr.x, pr.y, pr.damage, pr.explosionRadius.coerceAtLeast(3.6f))
        }
        it.remove()
        continue
      }

      if (pr.isThrowable) {
        val hitSurface = platforms.firstOrNull { p ->
          p.kind != PlatformKind.LADDER &&
            pr.x in p.left..p.right &&
            pr.y <= p.top &&
            pr.y >= p.bottom - 0.5f &&
            pr.vy <= 0f
        }
        if (hitSurface != null) {
          triggerExplosion(pr.x, hitSurface.top + 0.15f, pr.damage, pr.explosionRadius.coerceAtLeast(3.6f))
          it.remove()
          continue
        }
      }

      var consumed = false
      if (pr.fromPlayer) {
        for (e in enemies) {
          if (e.aiState == EnemyAIState.DEFEATED) continue
          if (abs(pr.x - e.x) < 0.78f && abs(pr.y - (e.y + 1.0f)) < 1.05f) {
            if (pr.isThrowable) {
              triggerExplosion(pr.x, pr.y, pr.damage, pr.explosionRadius.coerceAtLeast(3.6f))
            } else {
              val def = AttackRegistry.forPlayer(PlayerState.HEAVY_ATTACK, WeaponType.ENERGY_WEAPON)
              applyAttackHitToEnemy(
                e = e,
                attackId = CombatSystem.allocateAttackId(),
                baseDamage = pr.damage,
                dir = if (pr.vx >= 0f) 1f else -1f,
                def = def.copy(causesKnockdown = false),
                impactPointX = pr.x,
                impactPointY = pr.y,
              )
            }
            consumed = true
            break
          }
        }
        if (!consumed) {
          for (obs in obstacles) {
            if (obs.destroyed) continue
            if ((obs.kind == ObstacleKind.BREAKABLE_CRATE || obs.kind == ObstacleKind.EXPLOSIVE_CANISTER) &&
              pr.x in obs.x..(obs.x + obs.width) && pr.y in obs.y..(obs.y + obs.height)
            ) {
              if (pr.isThrowable) {
                triggerExplosion(pr.x, pr.y, pr.damage, pr.explosionRadius.coerceAtLeast(3.6f))
              } else {
                damageObstacle(obs, pr.damage)
              }
              consumed = true
              break
            }
          }
        }
      } else {
        // Enemy ranged projectile check vs Player (swept segment vs state-aware crouch/stand hurtbox)
        val pHeight = CollisionSystem.playerHeightForState(playerState)
        if (CollisionSystem.segmentIntersectsAabb(
            prevPrX,
            prevPrY,
            pr.x,
            pr.y,
            px - 0.45f,
            py - 0.08f,
            px + 0.45f,
            py + pHeight,
          )
        ) {
          val knockDir = if (pr.vx >= 0f) 1f else -1f
          val dodgeEvade = CombatSystem.isDodgeIFrameActive(playerState, stateDuration - stateTimer) || invulnTimer > 0f || playerState == PlayerState.SLIDE
          val fromFront = CombatSystem.isWithinFrontalGuardArc(px, facingRight, pr.x - pr.vx * dt * 2f)
          if (dodgeEvade) {
            addCallout(px, py + 2.0f, "DODGED!", 0xFF22D3EE)
            consumed = true
          } else if (fromFront && parryWindowTimer > 0f) {
            parryWindowTimer = 0f
            enterPlayerState(PlayerState.PARRY, duration = 0.22f)
            sound.play(SfxType.PARRY)
            triggerHaptic()
            camera.addShake(0.10f, saveData.settings)
            score += 120
            addCallout(px, py + 2.1f, "DEFLECT! +120", 0xFF22D3EE)
            spawnSparks(pr.x, pr.y, 10, 0xFF22D3EE)
            projectiles.add(
              Projectile(
                x = pr.x,
                y = pr.y,
                vx = -pr.vx * 1.25f,
                vy = 0f,
                damage = pr.damage * 1.85f,
                colorHex = 0xFF22D3EE,
                life = 1.0f,
                fromPlayer = true,
              )
            )
            consumed = true
          } else if (fromFront && playerState == PlayerState.BLOCK && stamina >= 6f) {
            stamina -= 6f
            hp = (hp - pr.damage * 0.25f).coerceAtLeast(1f)
            sound.play(SfxType.BLOCK)
            spawnSparks(pr.x, pr.y, 6, 0xFF38BDF8)
            addCallout(px, py + 1.9f, "BLOCKED", 0xFF38BDF8)
            consumed = true
          } else {
            damagePlayer(pr.damage, knockDir, impulse = 240f)
            consumed = true
          }
        }
      }
      if (consumed) it.remove()
      if (isDead) break
    }
  }

  private fun applyAttackHitToEnemy(
    e: Enemy,
    attackId: Int,
    baseDamage: Float,
    dir: Float,
    def: AttackDefinition,
    impactPointX: Float,
    impactPointY: Float,
    attackerX: Float = impactPointX - dir * 0.8f,
  ) {
    val weapon = saveData.equippedWeapon
    val fromFront = CombatSystem.isWithinFrontalGuardArc(e.x, e.facingRight, attackerX)

    if (e.aiState == EnemyAIState.BLOCK && fromFront && !def.breaksGuard && e.guardStability > def.poiseDamage) {
      e.guardStability = (e.guardStability - def.poiseDamage * 1.2f).coerceAtLeast(0f)
      sound.play(SfxType.BLOCK)
      spawnSparks(e.x, e.y + 1.1f, 6, 0xFF38BDF8)
      e.vx = dir * PhysicsConfig.impulseToVelocity(def.impulseMagnitude * 0.45f, e.mass)
      addCallout(e.x, e.y + 1.9f, "BLOCKED", 0xFF38BDF8)
      return
    }

    val guardBroken = e.aiState == EnemyAIState.BLOCK && fromFront && (def.breaksGuard || e.guardStability <= def.poiseDamage)
    if (guardBroken) {
      e.guardStability = 0f
      addCallout(e.x, e.y + 2.2f, "GUARD BREAK!", 0xFFF59E0B)
    }

    val dmg =
      if (e.aiState == EnemyAIState.STUNNED || e.aiState == EnemyAIState.BOSS_RECOVERY || guardBroken) {
        baseDamage * 1.45f
      } else {
        baseDamage
      }
    e.hp -= dmg
    e.hitFlashTimer = 0.14f
    e.lastHitByAttackId = attackId
    e.lastHitImpulseDir = dir

    // Physics impulse-based knockback: dv = (impulse * (1 - resist)) / mass
    val effImpulse = def.impulseMagnitude * (1f - e.knockbackResist) * (if (guardBroken) 1.2f else 1f)
    e.vx = dir * PhysicsConfig.impulseToVelocity(effImpulse, e.mass)
    val liftDv = PhysicsConfig.impulseToVelocity(def.verticalImpulse * (1f - e.knockbackResist * 0.6f), e.mass)
    if (liftDv > 0.6f && def.causesKnockdown) {
      e.vy = maxOf(e.vy, liftDv)
      e.grounded = false
    }

    // Poise consumption & regeneration delay
    e.poise = (e.poise - def.poiseDamage).coerceAtLeast(0f)
    e.poiseRegenDelay = 1.6f

    comboCount++
    comboResetTimer = 2.6f
    val pts = ((if (def.isHeavy) 45 else 25) * (1f + comboCount * 0.1f)).toInt()
    score += pts
    spawnSparks(impactPointX, impactPointY.coerceAtLeast(e.y + 0.5f), if (def.isHeavy) 12 else 7, weapon.trailHex)
    addCallout(e.x, e.y + 2.0f, "-${dmg.toInt()}", if (def.isHeavy) 0xFFF59E0B else 0xFFF43F5E)

    // Boss Phase 2 transition at 50% HP (must not be overwritten by poise-break stun on the same hit)
    val enteredPhase2 = e.type.isBoss && e.bossPhase == 1 && e.hp > 0f && e.hp <= e.type.maxHp * 0.5f
    if (enteredPhase2) {
      e.bossPhase = 2
      combatDirector.setEnemyState(e, EnemyAIState.BOSS_SLAM_WINDUP, 0.72f)
      sound.play(SfxType.BOSS_ROAR)
      triggerHaptic()
      addCallout(e.x, e.y + 2.6f, "PHASE 2: OVERDRIVE!", 0xFFE11D48)
    }

    if (e.hp <= 0f) {
      handleEnemyDefeated(e)
    } else if (!enteredPhase2) {
      val poiseBroke = e.poise <= 0f || guardBroken
      if (e.aiState == EnemyAIState.KNOCKDOWN) {
        combatDirector.setEnemyState(e, EnemyAIState.KNOCKDOWN, maxOf(e.stateTimer, 0.45f))
      } else if (!e.type.isBoss && def.causesKnockdown && (poiseBroke || def.isHeavy)) {
        combatDirector.setEnemyState(e, EnemyAIState.KNOCKDOWN, 0.90f)
      } else if (poiseBroke || (e.type != EnemyType.HEAVY_BRUISER && !e.type.isBoss) || e.aiState == EnemyAIState.BOSS_RECOVERY) {
        if (!e.type.isBoss || e.aiState == EnemyAIState.BOSS_RECOVERY || poiseBroke) {
          combatDirector.setEnemyState(e, EnemyAIState.STUNNED, if (guardBroken) 0.75f else def.staggerDuration)
        }
      }
      sound.play(if (def.isHeavy) SfxType.HIT_HEAVY else SfxType.HIT_LIGHT)
    }
  }

  private fun damageObstacle(obs: Obstacle, dmg: Float) {
    val center = obs.x + obs.width * 0.5f
    obs.hp -= dmg
    spawnSparks(center, obs.y + 0.6f, 6, 0xFFF59E0B)
    if (obs.hp <= 0f) {
      obs.destroyed = true
      if (obs.kind == ObstacleKind.EXPLOSIVE_CANISTER) {
        triggerExplosion(center, obs.y + 0.5f)
      } else {
        sound.play(SfxType.HIT_HEAVY)
        score += 40
        addCallout(center, obs.y + 1.4f, "SMASH +40", 0xFFF59E0B)
      }
    }
  }

  private fun triggerExplosion(cx: Float, cy: Float, damage: Float = 45f, radius: Float = 4.5f) {
    sound.play(SfxType.HIT_HEAVY)
    triggerHaptic()
    spawnSparks(cx, cy, 24, 0xFFF97316)
    camera.addShake(0.45f, saveData.settings)
    val blastDef = AttackRegistry.forPlayer(PlayerState.HEAVY_ATTACK, saveData.equippedWeapon)
    val blastId = CombatSystem.allocateAttackId()
    for (e in enemies) {
      if (e.aiState == EnemyAIState.DEFEATED) continue
      if (abs(e.x - cx) < radius && abs(e.y - cy) < 2.8f) {
        applyAttackHitToEnemy(
          e = e,
          attackId = blastId,
          baseDamage = damage,
          dir = if (e.x >= cx) 1f else -1f,
          def = blastDef,
          impactPointX = e.x,
          impactPointY = e.y + 1.0f,
        )
      }
    }
    for (obs in obstacles) {
      if (obs.destroyed) continue
      if (obs.kind == ObstacleKind.BREAKABLE_CRATE && abs((obs.x + obs.width * 0.5f) - cx) < radius) {
        obs.destroyed = true
      }
    }
  }

  private fun handleEnemyDefeated(e: Enemy) {
    e.hp = 0f
    combatDirector.setEnemyState(e, EnemyAIState.DEFEATED, 1.2f)
    score += if (e.type.isBoss) 900 else 150
    if (e.type.isBoss) {
      bossDefeated = true
      triggerHaptic()
      addCallout(e.x, e.y + 2.5f, "${currentChapterMeta.bossTitle} DEFEATED!", 0xFF10B981)
      sound.play(SfxType.VICTORY)
    } else {
      sound.play(SfxType.HIT_HEAVY)
    }
  }

  private val combatDirectorCallbacks =
    object : CombatDirectorCallbacks {
      override fun onEnemyAlertSound() {
        sound.play(SfxType.ENEMY_ALERT)
      }

      override fun onEnemySwingSound() {
        sound.play(SfxType.SWING)
      }

      override fun onEnemyRangedFire(enemy: Enemy) {
        val fireDir = if (enemy.facingRight) 1f else -1f
        projectiles.add(
          Projectile(
            x = enemy.x + fireDir * 0.65f,
            y = enemy.y + 1.15f,
            vx = fireDir * 12.2f,
            vy = 0f,
            damage = enemy.type.attackDamage * saveData.settings.difficulty.enemyDamageMult,
            colorHex = enemy.type.accentHex,
            life = 1.4f,
            fromPlayer = false,
          )
        )
        sound.play(SfxType.ENERGY_SHOT)
      }

      override fun onEnemyBossShockwave(enemy: Enemy, damage: Float, knockDir: Float) {
        sound.play(SfxType.HIT_HEAVY)
        spawnSparks(enemy.x, enemy.y + 0.15f, 20, 0xFFE11D48)
        camera.addShake(0.42f, saveData.settings)
        if (abs(px - enemy.x) < 4.8f && abs(py - enemy.y) < 1.25f) {
          val dodgeEvade = CombatSystem.isDodgeIFrameActive(playerState, stateDuration - stateTimer) || invulnTimer > 0f
          if (!dodgeEvade) {
            damagePlayer(damage, knockDir, impulse = 420f)
          } else {
            addCallout(px, py + 2.0f, "EVADED!", 0xFF22D3EE)
          }
        }
      }

      override fun onEnemyMeleeActiveCheck(enemy: Enemy, def: EnemyAttackDefinition) {
        if (!CombatSystem.isTargetInFront(enemy.x, enemy.facingRight, px, backAllowance = 0.12f)) return
        if (CombatSystem.isBlockedBySolidGeometry(enemy.x, enemy.y + 1.1f, px, py + 1.0f, platforms)) return

        val enemyPose = StickmanRig.poseForEnemy(enemy)
        val strikeSeg = CombatSystem.computeEnemyStrikeSegment(enemy, enemyPose, def)
        val playerPose =
          StickmanRig.poseForPlayer(
            state = playerState,
            t = animTime,
            vx = vx,
            vy = vy,
            weapon = saveData.equippedWeapon,
            progress = stateProgress,
            gaitPhase = gaitPhase,
            impactIntensity = landingImpactIntensity,
            wallContactDir = wallContactDir,
            accelX = locomotionAccelX,
            facingRight = facingRight,
            isBraking = isGroundBraking,
            climbPhase = ladderClimbPhase,
          )
        val pHurtboxes = CombatSystem.playerHurtboxes(px, py, facingRight, playerPose, saveData.equippedWeapon)
        val hit =
          CombatSystem.doesSweptStrikeHitHurtboxes(
            seg = strikeSeg,
            hurtboxes = pHurtboxes,
            prevX1 = enemy.prevStrikeX1,
            prevY1 = enemy.prevStrikeY1,
            prevX2 = enemy.prevStrikeX2,
            prevY2 = enemy.prevStrikeY2,
            hasPrevSample = enemy.hasPrevStrikeSample,
          )
        enemy.prevStrikeX1 = strikeSeg.x1
        enemy.prevStrikeY1 = strikeSeg.y1
        enemy.prevStrikeX2 = strikeSeg.x2
        enemy.prevStrikeY2 = strikeSeg.y2
        enemy.hasPrevStrikeSample = true

        if (hit) {
          enemy.hasDealtHitThisSwing = true
          resolveEnemyHitOnPlayer(enemy, def)
        }
      }

      override fun onEnemyCallout(x: Float, y: Float, text: String, colorHex: Long) {
        addCallout(x, y, text, colorHex)
      }

      override fun onEnemyWallSlam(enemy: Enemy, impactSpeed: Float) {
        val slamDmg = PhysicsConfig.WALL_SLAM_BONUS_DAMAGE
        enemy.hp = (enemy.hp - slamDmg).coerceAtLeast(0f)
        enemy.hitFlashTimer = 0.16f
        spawnSparks(enemy.x, enemy.y + 1.0f, 10, 0xFFF59E0B)
        addCallout(enemy.x, enemy.y + 2.1f, "WALL SLAM -${slamDmg.toInt()}", 0xFFF59E0B)
        if (enemy.hp <= 0f) {
          handleEnemyDefeated(enemy)
        } else {
          val nextState = if (enemy.aiState == EnemyAIState.KNOCKDOWN) EnemyAIState.KNOCKDOWN else EnemyAIState.STUNNED
          combatDirector.setEnemyState(enemy, nextState, maxOf(enemy.stateTimer, 0.70f))
        }
      }
    }

  private fun updateEnemies(dt: Float) {
    combatDirector.stepEnemies(
      enemies = enemies,
      playerX = px,
      playerY = py,
      playerState = playerState,
      playerStateProgress = stateProgress,
      playerFacingRight = facingRight,
      difficulty = saveData.settings.difficulty,
      minX = minX,
      maxX = maxX,
      deathY = deathY,
      platforms = platforms,
      obstacles = obstacles,
      dt = dt,
      rng = rng,
      callbacks = combatDirectorCallbacks,
      playerAttackId = activePlayerAttack?.attackId ?: -1,
    )
  }

  private fun resolveEnemyHitOnPlayer(e: Enemy, def: EnemyAttackDefinition) {
    val stateElapsed = (stateDuration - stateTimer).coerceAtLeast(0f)
    if (invulnTimer > 0f || CombatSystem.isDodgeIFrameActive(playerState, stateElapsed)) {
      addCallout(px, py + 2.0f, "EVADED!", 0xFF22D3EE)
      return
    }
    val knockDir = if (px >= e.x) 1f else -1f
    val fromFront = CombatSystem.isWithinFrontalGuardArc(px, facingRight, e.x)

    if (fromFront && parryWindowTimer > 0f) {
      parryWindowTimer = 0f
      enterPlayerState(PlayerState.PARRY, duration = 0.22f)
      combatDirector.setEnemyState(e, EnemyAIState.STUNNED, 1.5f + saveData.upgrades.parryLevel * 0.25f)
      e.poise = 0f
      e.vx = -knockDir * PhysicsConfig.impulseToVelocity(340f, e.mass)
      score += 150
      comboCount += 2
      comboResetTimer = 3.0f
      sound.play(SfxType.PARRY)
      triggerHaptic()
      camera.addShake(0.16f, saveData.settings)
      spawnSparks(px + knockDir * 0.4f, py + 1.2f, 14, 0xFF22D3EE)
      addCallout(px, py + 2.2f, "PARRY! +150", 0xFF22D3EE)
      hitStopTimer = HitStopTier.HEAVY.durationSeconds
      return
    }

    val rawDamage = def.damage * saveData.settings.difficulty.enemyDamageMult
    if (fromFront && playerState == PlayerState.BLOCK) {
      val guardCost = 8f + def.poiseDamage * 0.25f
      if (stamina >= guardCost && !def.breaksGuard) {
        stamina -= guardCost
        val chip = rawDamage * (0.25f - saveData.upgrades.defenseLevel * 0.03f).coerceAtLeast(0.10f)
        hp = (hp - chip).coerceAtLeast(1f)
        vx = knockDir * PhysicsConfig.impulseToVelocity(def.impulse * 0.65f, PhysicsConfig.PLAYER_MASS)
        sound.play(SfxType.BLOCK)
        spawnSparks(px, py + 1.1f, 6, 0xFF38BDF8)
        addCallout(px, py + 1.9f, "GUARD", 0xFF38BDF8)
        return
      } else {
        stamina = 0f
        addCallout(px, py + 2.15f, "GUARD BREAK!", 0xFFF59E0B)
        damagePlayer(rawDamage * 0.85f, knockDir, impulse = def.impulse * 1.15f)
        return
      }
    }

    damagePlayer(rawDamage, knockDir, impulse = def.impulse)
  }

  private fun damagePlayer(amount: Float, knockDir: Float, impulse: Float = 320f) {
    val mitigated = amount * (1f - saveData.upgrades.defenseLevel * 0.06f).coerceAtLeast(0.65f)
    hp = (hp - mitigated).coerceAtLeast(0f)
    invulnTimer = 0.55f
    comboCount = 0
    comboWindowTimer = 0f
    attackChainIndex = 0
    vx = knockDir * PhysicsConfig.impulseToVelocity(impulse, PhysicsConfig.PLAYER_MASS)
    vy = 3.4f
    grounded = false
    groundPlatformId = null
    coyoteTimer = 0f
    activeVaultObstacleId = null
    sound.play(SfxType.HURT)
    triggerHaptic()
    spawnSparks(px, py + 1.0f, 10, 0xFFF43F5E)
    addCallout(px, py + 1.9f, "-${mitigated.toInt()}", 0xFFF43F5E)
    camera.addShake(0.30f, saveData.settings)

    if (hp <= 0f) {
      triggerDeath()
    } else {
      enterPlayerState(PlayerState.HIT_REACTION, duration = 0.26f)
    }
  }

  private fun triggerDeath() {
    isDead = true
    enterPlayerState(PlayerState.DEATH, duration = 0.45f)
    vx = 0f
    sound.play(SfxType.HURT)
    triggerHaptic()
  }

  private fun checkCheckpointsAndCollectibles() {
    for (cp in checkpoints) {
      if (!cp.activated && abs(px - cp.x) < 1.8f && abs(py - cp.y) < 2.2f) {
        cp.activated = true
        spawnX = cp.x
        spawnY = cp.y + 0.1f
        hp = minOf(maxHp, hp + 35f)
        throwableAmmo = throwableMaxAmmo
        checkpointNotice = "CHECKPOINT: ${cp.title.uppercase()}"
        checkpointNoticeTimer = 2.6f
        sound.play(SfxType.CHECKPOINT)
        spawnSparks(cp.x, cp.y + 1.2f, 16, 0xFF22D3EE)
        saveData = saveData.copy(hasActiveRun = true, currentChapter = currentChapter, lastCheckpointId = cp.id)
        saveManager.save(saveData)
      }
    }

    for (c in collectibles) {
      if (!c.collected && abs(px - c.x) < 1.35f && abs((py + 0.9f) - c.y) < 1.45f) {
        c.collected = true
        sound.play(SfxType.COLLECT)
        spawnSparks(c.x, c.y, 14, 0xFFF59E0B)
        score += 120
        val newCollected = saveData.collectedIds + c.id
        var newUpgrades = saveData.upgrades
        var newWeapons = saveData.unlockedWeapons
        var newEquipped = saveData.equippedWeapon

        when (c.kind) {
          CollectibleKind.UPGRADE_TOKEN -> {
            newUpgrades = newUpgrades.copy(tokens = newUpgrades.tokens + 1)
            addCallout(c.x, c.y + 0.8f, "KINETIC CORE +1", 0xFFF59E0B)
          }
          CollectibleKind.WEAPON_CACHE -> {
            val w = c.weaponGrant
            if (w != null) {
              newWeapons = newWeapons + w
              newEquipped = w
              addCallout(c.x, c.y + 0.8f, w.displayName.uppercase(), w.trailHex)
            }
          }
          CollectibleKind.STORY_FRAGMENT -> {
            storyNotice = c.storyText
            storyNoticeTimer = 5.5f
            addCallout(c.x, c.y + 0.8f, "LOG DECRYPTED", 0xFF22D3EE)
          }
        }
        saveData =
          saveData.copy(
            collectedIds = newCollected,
            upgrades = newUpgrades,
            unlockedWeapons = newWeapons,
            equippedWeapon = newEquipped,
          )
        saveManager.save(saveData)
      }
    }
  }

  private fun checkExit() {
    if (bossDefeated && abs(px - exitX) < 2.8f && abs(py - exitY) < 2.2f) {
      isVictory = true
      enterPlayerState(PlayerState.VICTORY, duration = 0f)
      vx = 0f
      score += 500 + parkourScore
      sound.play(SfxType.VICTORY)
      triggerHaptic()
      val bestT =
        if (saveData.bestTimeSeconds <= 0f) elapsedSeconds else minOf(saveData.bestTimeSeconds, elapsedSeconds)
      val nextChapter = (currentChapter + 1).coerceAtMost(LevelData.chapters.size)
      saveData =
        saveData.copy(
          hasActiveRun = false,
          unlockedChapters = saveData.unlockedChapters + nextChapter,
          completedChapters = saveData.completedChapters + currentChapter,
          bestTimeSeconds = bestT,
          bestScore = maxOf(saveData.bestScore, score),
          upgrades = saveData.upgrades.copy(tokens = saveData.upgrades.tokens + 1),
        )
      saveManager.save(saveData)
    }
  }

  private fun updateParticlesAndTrails(dt: Float) {
    val it = particles.iterator()
    while (it.hasNext()) {
      val pt = it.next()
      pt.life -= dt
      if (pt.life <= 0f) it.remove() else {
        pt.vy += -12f * pt.gravityScale * dt
        pt.x += pt.vx * dt
        pt.y += pt.vy * dt
      }
    }

    if (trailTimer > 0f) trailTimer = (trailTimer - dt).coerceAtLeast(0f)
    val tIt = motionTrails.iterator()
    while (tIt.hasNext()) {
      val t = tIt.next()
      t.alpha -= dt * 2.2f
      if (t.alpha <= 0f) tIt.remove()
    }

    val cIt = callouts.iterator()
    while (cIt.hasNext()) {
      val c = cIt.next()
      c.life -= dt
      c.y += dt * 1.1f
      if (c.life <= 0f) cIt.remove()
    }
  }

  private fun updateCamera(dt: Float) {
    camera.update(
      dt = dt,
      px = px,
      py = py,
      vx = vx,
      vy = vy,
      facingRight = facingRight,
      grounded = grounded,
      playerState = playerState,
      enemies = enemies,
      minX = minX,
      maxX = maxX,
      deathY = deathY,
      settings = saveData.settings,
    )
  }

  private fun spawnDust(x: Float, y: Float, count: Int) {
    val maxP = saveData.settings.graphicsQuality.maxParticles
    repeat(count) {
      if (particles.size >= maxP) return
      particles.add(
        Particle(
          x = x + (rng.nextFloat() - 0.5f) * 0.5f,
          y = y + 0.08f,
          z = (rng.nextFloat() - 0.5f) * 0.4f,
          vx = (rng.nextFloat() - 0.5f) * 3.2f,
          vy = 1.0f + rng.nextFloat() * 2.4f,
          life = 0.35f + rng.nextFloat() * 0.25f,
          maxLife = 0.6f,
          size = 4f + rng.nextFloat() * 4f,
          colorHex = 0xFF94A3B8,
          gravityScale = 0.35f,
        )
      )
    }
  }

  private fun spawnSparks(x: Float, y: Float, count: Int, colorHex: Long) {
    val maxP = saveData.settings.graphicsQuality.maxParticles
    repeat(count) {
      if (particles.size >= maxP) return
      particles.add(
        Particle(
          x = x,
          y = y,
          z = (rng.nextFloat() - 0.5f) * 0.4f,
          vx = (rng.nextFloat() - 0.5f) * 8.5f,
          vy = 1.5f + rng.nextFloat() * 5.5f,
          life = 0.28f + rng.nextFloat() * 0.28f,
          maxLife = 0.56f,
          size = 3f + rng.nextFloat() * 3.5f,
          colorHex = colorHex,
          gravityScale = 0.85f,
        )
      )
    }
  }

  private fun addCallout(x: Float, y: Float, text: String, colorHex: Long) {
    callouts.add(FloatingCallout(x, y, text, colorHex))
  }

  fun buildPhysicsDebugSnapshot(): PhysicsDebugSnapshot {
    val pHeight = CollisionSystem.playerHeightForState(playerState)
    val playerCollider =
      DebugBox(
        minX = px - PhysicsConfig.PLAYER_HALF_WIDTH,
        minY = py,
        maxX = px + PhysicsConfig.PLAYER_HALF_WIDTH,
        maxY = py + pHeight,
        colorHex = if (grounded) 0xFF22D3EE else 0xFFFACC15,
        label = "${playerState.name} (g=$grounded w=$wallContactDir)",
      )

    val playerPose =
      StickmanRig.poseForPlayer(
        playerState,
        animTime,
        vx,
        vy,
        saveData.equippedWeapon,
        stateProgress,
        gaitPhase,
        landingImpactIntensity,
        wallContactDir,
        climbPhase = ladderClimbPhase,
      )
    val hurtboxes = mutableListOf<DebugBox>()
    CombatSystem.playerHurtboxes(px, py, facingRight, playerPose, saveData.equippedWeapon).forEach { hb ->
      hurtboxes.add(DebugBox(hb.minX, hb.minY, hb.maxX, hb.maxY, 0xFF34D399, hb.label))
    }

    val activeHitboxes = mutableListOf<DebugBox>()
    val activeSegments = mutableListOf<DebugSegment>()
    val inst = activePlayerAttack
    if (inst != null) {
      val phase = inst.definition.phaseAtProgress(stateProgress)
      val (_, seg) = CombatSystem.computePlayerStrikeSegment(px, py, facingRight, playerPose, inst.definition.weaponType, inst.definition)
      val color = if (phase == AttackPhase.ACTIVE) 0xFFF43F5E else 0xFFF59E0B
      activeSegments.add(DebugSegment(seg.x1, seg.y1, seg.x2, seg.y2, color, seg.radius * 2f))
      activeHitboxes.add(
        DebugBox(
          minOf(seg.x1, seg.x2) - seg.radius,
          minOf(seg.y1, seg.y2) - seg.radius,
          maxOf(seg.x1, seg.x2) + seg.radius,
          maxOf(seg.y1, seg.y2) + seg.radius,
          color,
          "${phase.name}#${inst.attackId}",
        )
      )
    }

    val enemyColliders = mutableListOf<DebugBox>()
    val velocitySegs = mutableListOf<DebugSegment>()
    velocitySegs.add(DebugSegment(px, py + 0.85f, px + vx * 0.14f, py + 0.85f + vy * 0.14f, 0xFF38BDF8, 0.04f))

    for (e in enemies) {
      if (e.aiState == EnemyAIState.DEFEATED) continue
      enemyColliders.add(
        DebugBox(
          e.x - e.colliderHalfWidth,
          e.y,
          e.x + e.colliderHalfWidth,
          e.y + e.colliderHeight,
          if (e.hasAttackerToken) 0xFFF43F5E else 0xFFA855F7,
          "${e.aiState.name} P=${e.poise.toInt()}",
        )
      )
      velocitySegs.add(DebugSegment(e.x, e.y + 0.85f, e.x + e.vx * 0.14f, e.y + 0.85f + e.vy * 0.14f, 0xFFF97316, 0.04f))
      val ePose = StickmanRig.poseForEnemy(e)
      CombatSystem.enemyHurtboxes(e, ePose).forEach { hb ->
        hurtboxes.add(DebugBox(hb.minX, hb.minY, hb.maxX, hb.maxY, 0xFFFB923C, hb.label))
      }
      if (e.aiState == EnemyAIState.ATTACK_ACTIVE || e.aiState == EnemyAIState.ATTACK_WINDUP) {
        val eDef = AttackRegistry.forEnemy(e.type, e.activeAttackIsHeavy, e.bossPhase)
        val eSeg = CombatSystem.computeEnemyStrikeSegment(e, ePose, eDef)
        val ec = if (e.aiState == EnemyAIState.ATTACK_ACTIVE) 0xFFE11D48 else 0xFFFACC15
        activeSegments.add(DebugSegment(eSeg.x1, eSeg.y1, eSeg.x2, eSeg.y2, ec, eSeg.radius * 2f))
      }
    }

    val projectileBoxes =
      projectiles.map { pr ->
        DebugBox(pr.x - 0.18f, pr.y - 0.18f, pr.x + 0.18f, pr.y + 0.18f, 0xFFF59E0B, if (pr.fromPlayer) "P_PROJ" else "E_PROJ")
      }

    val stateElapsed = (stateDuration - stateTimer).coerceAtLeast(0f)
    val iFramesActive = CombatSystem.isDodgeIFrameActive(playerState, stateElapsed)
    val statusLines =
      listOf(
        "POS=(${"%.2f".format(px)}, ${"%.2f".format(py)}) VEL=(${"%.2f".format(vx)}, ${"%.2f".format(vy)})",
        "STATE=${playerState.name} PHASE=${currentAttackPhase?.name ?: "-"} STAM=${stamina.toInt()}",
        "PARRY=${"%.2f".format(parryWindowTimer)} IFR=${iFramesActive} HITSTOP=${"%.3f".format(hitStopTimer)}",
      )

    return PhysicsDebugSnapshot(
      playerCollider = playerCollider,
      enemyColliders = enemyColliders,
      activeHitboxes = activeHitboxes,
      activeSegments = activeSegments,
      hurtboxes = hurtboxes,
      projectileBoxes = projectileBoxes,
      velocitySegments = velocitySegs,
      statusLines = statusLines,
    )
  }

  fun buildHudSnapshot(): HudSnapshot {
    val activeBoss = enemies.firstOrNull { it.type.isBoss && it.aiState != EnemyAIState.DEFEATED && abs(px - it.x) < 18f }
    val activeTutorial = tutorials.firstOrNull { px in it.minX..it.maxX }
    val nearVault = findNearbyVaultObstacle() != null
    val nearLadder = findAttachableLadder(wantUp = true, wantDown = true, wantInteract = true) != null
    val interactionHint =
      when {
        playerState == PlayerState.LEDGE_GRAB -> "Tap JUMP / INTERACT to Climb Up"
        playerState == PlayerState.CRAWL -> "Overhead Duct — Stay Low to Clear"
        nearLadder && playerState != PlayerState.CLIMBING -> "Push UP, DOWN or INTERACT to Climb Ladder"
        nearVault -> "Tap PARKOUR / INTERACT to Vault"
        wallContactDir != 0 && !grounded -> "Tap JUMP to Wall-Kick"
        else -> null
      }

    val obj1Done = checkpoints.getOrNull(0)?.activated == true || px >= 64f
    val obj2Done = checkpoints.getOrNull(1)?.activated == true || px >= 113f
    val collectedInChapter = collectibles.count { it.collected }
    val obj3Done = collectibles.isEmpty() || collectedInChapter >= 2
    val obj4Done = bossDefeated && isVictory
    val bossLabel = currentChapterMeta.bossTitle
    val objectives =
      listOf(
        MissionObjective("obj_1", "Breach Perimeter & Reach Relay 01", obj1Done),
        MissionObjective("obj_2", "Ascend Wall Shaft & Cross Bridge", obj2Done),
        MissionObjective("obj_3", "Recover Sector Intel & Cores ($collectedInChapter/${collectibles.size})", obj3Done),
        MissionObjective("obj_4", "Neutralize $bossLabel & Extract", obj4Done),
      )

    val objective =
      when {
        isVictory -> "Extraction Complete"
        !bossDefeated && px > 136f -> "Defeat $bossLabel"
        bossDefeated -> "Reach the Extraction Point"
        !obj1Done -> "Breach Sector Perimeter"
        !obj2Done -> "Cross Wall Shaft & Crane Sector"
        else -> "Advance to Extraction Zone"
      }
    return HudSnapshot(
      chapterIndex = currentChapter,
      chapterTitle = currentChapterMeta.title,
      hp = hp,
      maxHp = maxHp,
      stamina = stamina,
      maxStamina = maxStamina,
      energyAmmo = energyAmmo,
      energyMaxAmmo = energyMaxAmmo,
      throwableAmmo = throwableAmmo,
      throwableMaxAmmo = throwableMaxAmmo,
      comboCount = comboCount,
      score = score,
      parkourScore = parkourScore,
      elapsedSeconds = elapsedSeconds,
      weapon = saveData.equippedWeapon,
      unlockedWeapons = saveData.unlockedWeapons.toList().sortedBy { it.ordinal },
      objective = objective,
      objectives = objectives,
      checkpointNotice = checkpointNotice,
      storyNotice = storyNotice,
      tutorialHeadline = activeTutorial?.headline,
      tutorialDetail = activeTutorial?.detail,
      interactionHint = interactionHint,
      canInteract = playerState == PlayerState.LEDGE_GRAB || (nearLadder && playerState != PlayerState.CLIMBING) || nearVault,
      bossName = if (activeBoss != null) bossLabel else null,
      bossHp = activeBoss?.hp ?: 0f,
      bossMaxHp = activeBoss?.type?.maxHp ?: 1f,
      bossPhase = activeBoss?.bossPhase ?: 1,
      collectedCount = collectedInChapter,
      totalCollectibles = collectibles.size,
      playerState = playerState,
      introActive = introActive,
      introStep = introStep,
      isDead = isDead,
      isVictory = isVictory,
      hasNextChapter = currentChapter < LevelData.chapters.size,
      hapticPulseId = hapticPulseId,
    )
  }

  companion object {
    private val ATTACK_STATES =
      setOf(
        PlayerState.ATTACK_1,
        PlayerState.ATTACK_2,
        PlayerState.ATTACK_3,
        PlayerState.HEAVY_ATTACK,
        PlayerState.AIR_KICK,
        PlayerState.SLIDE_ATTACK,
      )

    private val ATTACK_OR_SHOT_STATES =
      ATTACK_STATES + setOf(PlayerState.ENERGY_SHOT, PlayerState.THROW_GRENADE)

    private val COMMITTED_ACTION_STATES =
      setOf(
        PlayerState.VAULT,
        PlayerState.VAULT_TWO_HAND,
        PlayerState.SLIDE,
        PlayerState.SLIDE_ATTACK,
        PlayerState.DODGE,
        PlayerState.DIVE_ROLL,
        PlayerState.LANDING_ROLL,
        PlayerState.PRECISION_LAND,
        PlayerState.HARD_RECOVERY,
        PlayerState.DECEL_STOP,
        PlayerState.PIVOT_TURN,
        PlayerState.ATTACK_1,
        PlayerState.ATTACK_2,
        PlayerState.ATTACK_3,
        PlayerState.HEAVY_ATTACK,
        PlayerState.AIR_KICK,
        PlayerState.ENERGY_SHOT,
        PlayerState.THROW_GRENADE,
        PlayerState.HIT_REACTION,
        PlayerState.PARRY,
      )

    private val AERIAL_TIMED_STATES =
      setOf(
        PlayerState.JUMP,
        PlayerState.FRONT_FLIP,
        PlayerState.BACK_FLIP,
        PlayerState.SIDE_FLIP,
        PlayerState.AERIAL_TWIST,
        PlayerState.LONG_JUMP,
        PlayerState.HIGH_JUMP,
        PlayerState.WALL_JUMP,
      )

    private val STAMINA_NO_REGEN_STATES =
      setOf(
        PlayerState.SPRINT,
        PlayerState.SLIDE,
        PlayerState.SLIDE_ATTACK,
        PlayerState.HEAVY_ATTACK,
        PlayerState.DODGE,
        PlayerState.DIVE_ROLL,
        PlayerState.ATTACK_1,
        PlayerState.ATTACK_2,
        PlayerState.ATTACK_3,
        PlayerState.AIR_KICK,
      )

    private val HIT_LOCK_STATES =
      setOf(PlayerState.HIT_REACTION, PlayerState.DEATH, PlayerState.KNOCKDOWN)

    private val TRAVERSAL_LOCK_STATES =
      setOf(PlayerState.LEDGE_GRAB, PlayerState.LEDGE_CLIMB, PlayerState.CLIMBING)

    private val DODGE_STATES =
      setOf(PlayerState.DODGE, PlayerState.DIVE_ROLL)

    private val DODGE_OR_VAULT_STATES =
      setOf(PlayerState.DODGE, PlayerState.DIVE_ROLL, PlayerState.VAULT, PlayerState.VAULT_TWO_HAND)

    private val GROUND_LOCO_BLOCKED_STATES =
      setOf(PlayerState.BLOCK, PlayerState.CROUCH, PlayerState.CRAWL)

    private val GROUND_JUMP_BLOCKED_STATES =
      setOf(
        PlayerState.HARD_RECOVERY,
        PlayerState.DODGE,
        PlayerState.DIVE_ROLL,
        PlayerState.VAULT,
        PlayerState.VAULT_TWO_HAND,
        PlayerState.LEDGE_GRAB,
        PlayerState.LEDGE_CLIMB,
        PlayerState.CLIMBING,
        PlayerState.DROP_DOWN,
        PlayerState.SLIDE_ATTACK,
        PlayerState.ATTACK_1,
        PlayerState.ATTACK_2,
        PlayerState.ATTACK_3,
        PlayerState.HEAVY_ATTACK,
        PlayerState.ENERGY_SHOT,
        PlayerState.THROW_GRENADE,
        PlayerState.PARRY,
        PlayerState.KNOCKDOWN,
        PlayerState.DEATH,
      )

    private val JUMP_CUT_EXTRA_STATES =
      setOf(PlayerState.JUMP, PlayerState.RISING, PlayerState.AIR_KICK)

    private val LEDGE_GRAB_BLOCKED_STATES =
      setOf(PlayerState.LEDGE_GRAB, PlayerState.LEDGE_CLIMB, PlayerState.WALL_RUN, PlayerState.HIT_REACTION)

    private val STILL_LOCKED_EXTRA_STATES =
      setOf(
        PlayerState.BLOCK,
        PlayerState.CROUCH,
        PlayerState.CRAWL,
        PlayerState.LEDGE_GRAB,
        PlayerState.LEDGE_CLIMB,
        PlayerState.CLIMBING,
      )

    private val FLIP_AIR_STATES =
      setOf(PlayerState.FRONT_FLIP, PlayerState.BACK_FLIP, PlayerState.SIDE_FLIP, PlayerState.AERIAL_TWIST)

    private val APEX_AIR_STATES =
      setOf(PlayerState.HIGH_JUMP, PlayerState.LONG_JUMP, PlayerState.WALL_JUMP)

    private val GAIT_ACTIVE_STATES =
      setOf(PlayerState.WALK, PlayerState.RUN, PlayerState.SPRINT, PlayerState.CRAWL)

    private val ENEMY_DODGE_ELIGIBLE_STATES =
      setOf(EnemyAIState.CHASE, EnemyAIState.STRAFE, EnemyAIState.FLANK)
  }
}
