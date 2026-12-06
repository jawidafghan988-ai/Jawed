package com.example.game.model

enum class PlayerState {
  IDLE,
  WALK,
  RUN,
  SPRINT,
  DECEL_STOP,
  PIVOT_TURN,
  JUMP,
  LONG_JUMP,
  HIGH_JUMP,
  RISING,
  FALLING,
  PRECISION_LAND,
  LANDING,
  LANDING_ROLL,
  HARD_RECOVERY,
  DIVE_ROLL,
  CROUCH,
  REST_SIT,
  REST_LYING,
  CRAWL,
  SLIDE,
  SLIDE_ATTACK,
  VAULT,
  VAULT_TWO_HAND,
  WALL_RUN,
  WALL_JUMP,
  LEDGE_GRAB,
  LEDGE_CLIMB,
  CLIMBING,
  DROP_DOWN,
  FRONT_FLIP,
  BACK_FLIP,
  SIDE_FLIP,
  AERIAL_TWIST,
  ATTACK_1,
  ATTACK_2,
  ATTACK_3,
  HEAVY_ATTACK,
  AIR_KICK,
  ENERGY_SHOT,
  THROW_GRENADE,
  BLOCK,
  PARRY,
  DODGE,
  HIT_REACTION,
  KNOCKDOWN,
  DEATH,
  VICTORY,
}

enum class WeaponType(
  val displayName: String,
  val damageMultiplier: Float,
  val reachMeters: Float,
  val speedMultiplier: Float,
  val staminaCost: Float,
  val trailHex: Long,
  val isRangedCapable: Boolean = false,
) {
  UNARMED("Unarmed", 1.0f, 1.38f, 1.05f, 7f, 0xFF22D3EE),
  SHORT_BLADE("Shadow Fang", 1.22f, 1.55f, 1.32f, 8f, 0xFF38BDF8),
  COMBAT_SWORD("Obsidian Blade", 1.58f, 1.98f, 0.96f, 13f, 0xFFF43F5E),
  LONG_STAFF("Carbon Staff", 1.30f, 2.38f, 1.08f, 11f, 0xFF34D399),
  ENERGY_WEAPON("Arc Pulse Blade", 1.48f, 1.92f, 1.12f, 12f, 0xFFA855F7, isRangedCapable = true),
}

enum class PlatformKind {
  ROOFTOP,
  BRIDGE,
  CRANE_MOVING,
  FIRE_ESCAPE,
  WALL_PILLAR,
  HAZARD_ELECTRIC,
  LADDER,
  PIPE_WALKWAY,
}

data class Platform(
  val id: String,
  val x: Float,
  val y: Float,
  val width: Float,
  val height: Float,
  val z: Float = 0f,
  val depth: Float = 4.5f,
  val kind: PlatformKind = PlatformKind.ROOFTOP,
  val moveAmpX: Float = 0f,
  val moveAmpY: Float = 0f,
  val moveSpeed: Float = 0f,
  val baseX: Float = x,
  val baseY: Float = y,
) {
  val left: Float get() = x
  val right: Float get() = x + width
  val bottom: Float get() = y - height
  val top: Float get() = y
}

enum class ObstacleKind {
  VAULT_BARRIER,
  SLIDE_OVERHEAD,
  BREAKABLE_CRATE,
  EXPLOSIVE_CANISTER,
  HIGH_CLIMB_BLOCK,
}

data class Obstacle(
  val id: String,
  val x: Float,
  val y: Float,
  val width: Float,
  val height: Float,
  val depth: Float = 2.0f,
  val kind: ObstacleKind,
  var hp: Float = 30f,
  var destroyed: Boolean = false,
)

enum class PropKind {
  WATER_TANK,
  NEON_BILLBOARD,
  ANTENNA,
  VENT_UNIT,
  SEARCHLIGHT,
  HELI_PAD,
  WARNING_LIGHT,
  STEAM_VENT,
  PIPE_NETWORK,
}

data class WorldProp(
  val x: Float,
  val y: Float,
  val z: Float,
  val width: Float,
  val height: Float,
  val depth: Float,
  val kind: PropKind,
  val label: String = "",
  val accentColor: Long = 0xFF22D3EE,
)

data class Checkpoint(
  val id: String,
  val x: Float,
  val y: Float,
  val title: String,
  var activated: Boolean = false,
)

enum class CollectibleKind {
  UPGRADE_TOKEN,
  STORY_FRAGMENT,
  WEAPON_CACHE,
}

data class Collectible(
  val id: String,
  val x: Float,
  val y: Float,
  val kind: CollectibleKind,
  val title: String,
  val storyText: String = "",
  val weaponGrant: WeaponType? = null,
  var collected: Boolean = false,
)

data class TutorialPrompt(
  val id: String,
  val minX: Float,
  val maxX: Float,
  val headline: String,
  val detail: String,
)

data class MissionObjective(
  val id: String,
  val title: String,
  val completed: Boolean,
)

enum class EnemyType(
  val label: String,
  val maxHp: Float,
  val speed: Float,
  val attackDamage: Float,
  val attackRange: Float,
  val scale: Float,
  val accentHex: Long,
  val isBoss: Boolean = false,
  val isRanged: Boolean = false,
  val mass: Float = 75f,
  val maxPoise: Float = 32f,
  val knockbackResist: Float = 0f,
  val colliderHalfWidth: Float = 0.30f,
  val colliderHeight: Float = 1.72f,
) {
  BASIC_FIGHTER("Sector Enforcer", 55f, 3.3f, 12f, 1.45f, 1.0f, 0xFFF43F5E, mass = 74f, maxPoise = 28f),
  FAST_ATTACKER("Recon Striker", 44f, 4.9f, 10f, 1.35f, 0.94f, 0xFFFB923C, mass = 62f, maxPoise = 20f, colliderHalfWidth = 0.27f, colliderHeight = 1.62f),
  DEFENSIVE_FIGHTER("Riot Warden", 82f, 2.5f, 15f, 1.6f, 1.06f, 0xFF38BDF8, mass = 88f, maxPoise = 52f, knockbackResist = 0.22f, colliderHalfWidth = 0.33f, colliderHeight = 1.80f),
  RANGED_TROOPER("Aegis Marksman", 46f, 2.7f, 11f, 8.8f, 0.96f, 0xFFA855F7, isRanged = true, mass = 66f, maxPoise = 22f, colliderHalfWidth = 0.28f, colliderHeight = 1.66f),
  HEAVY_BRUISER("Foundry Juggernaut", 115f, 2.0f, 20f, 1.85f, 1.18f, 0xFFF59E0B, mass = 135f, maxPoise = 85f, knockbackResist = 0.45f, colliderHalfWidth = 0.38f, colliderHeight = 1.98f),
  ELITE_OPERATIVE("Shadow Hunter", 95f, 4.6f, 16f, 1.7f, 1.04f, 0xFF22D3EE, mass = 72f, maxPoise = 42f, knockbackResist = 0.12f, colliderHalfWidth = 0.30f, colliderHeight = 1.76f),
  BOSS_ENFORCER("VANGUARD-01 // THE ENFORCER", 250f, 3.8f, 22f, 2.05f, 1.30f, 0xFFE11D48, isBoss = true, mass = 175f, maxPoise = 120f, knockbackResist = 0.55f, colliderHalfWidth = 0.42f, colliderHeight = 2.18f),
}

enum class EnemyAIState {
  IDLE,
  PATROL,
  SUSPICIOUS,
  INVESTIGATE,
  ALERT,
  APPROACH,
  CHASE,
  STRAFE,
  FLANK,
  ATTACK_WINDUP,
  ATTACK_ACTIVE,
  ATTACK_RECOVERY,
  BLOCK,
  PARRY,
  DODGE,
  RETREAT,
  STUNNED,
  KNOCKDOWN,
  GET_UP,
  SEARCH,
  BOSS_SLAM_WINDUP,
  BOSS_RECOVERY,
  DEFEATED,
}

data class Enemy(
  val id: String,
  val type: EnemyType,
  var x: Float,
  var y: Float,
  val patrolMinX: Float,
  val patrolMaxX: Float,
  var vx: Float = 0f,
  var vy: Float = 0f,
  var facingRight: Boolean = false,
  var hp: Float = type.maxHp,
  var aiState: EnemyAIState = EnemyAIState.PATROL,
  var stateTimer: Float = 0f,
  var animTime: Float = 0f,
  var attackCooldown: Float = 0f,
  var hitFlashTimer: Float = 0f,
  var hasDealtHitThisSwing: Boolean = false,
  var grounded: Boolean = true,
  var suspicionTimer: Float = 0f,
  var bossPhase: Int = 1,
  var lastKnownPlayerX: Float = x,
  var prevX: Float = x,
  var prevY: Float = y,
  val mass: Float = type.mass,
  val maxPoise: Float = type.maxPoise,
  var poise: Float = type.maxPoise,
  var poiseRegenDelay: Float = 0f,
  var guardStability: Float = 100f,
  val knockbackResist: Float = type.knockbackResist,
  val colliderHalfWidth: Float = type.colliderHalfWidth,
  val colliderHeight: Float = type.colliderHeight,
  var hitStopTimer: Float = 0f,
  var dodgeCooldown: Float = 0f,
  var flankSide: Int = 1,
  var wallContactDir: Int = 0,
  var activeAttackId: Int = 0,
  var lastHitByAttackId: Int = -1,
  var lastHitIntervalCount: Int = 0,
  var activeAttackIsHeavy: Boolean = false,
  var lastHitImpulseDir: Float = 1f,
  var stateDuration: Float = 0f,
  var hasAttackerToken: Boolean = false,
  var bossComboStage: Int = 0,
  var prevStrikeX1: Float = x,
  var prevStrikeY1: Float = y,
  var prevStrikeX2: Float = x,
  var prevStrikeY2: Float = y,
  var hasPrevStrikeSample: Boolean = false,
  var lastReactedPlayerAttackId: Int = -1,
  var reactionCooldown: Float = 0f,
  var searchFlipTimer: Float = 0f,
) {
  fun interpX(alpha: Float): Float = prevX + (x - prevX) * alpha
  fun interpY(alpha: Float): Float = prevY + (y - prevY) * alpha
}

data class Projectile(
  var x: Float,
  var y: Float,
  var vx: Float,
  var vy: Float,
  val damage: Float,
  val colorHex: Long,
  var life: Float = 0.9f,
  val fromPlayer: Boolean = true,
  val isThrowable: Boolean = false,
  val explosionRadius: Float = 0f,
)

data class Particle(
  var x: Float,
  var y: Float,
  var z: Float,
  var vx: Float,
  var vy: Float,
  var life: Float,
  var maxLife: Float,
  var size: Float,
  var colorHex: Long,
  var gravityScale: Float = 1f,
)

data class MotionTrailSample(
  val x: Float,
  val y: Float,
  val facingRight: Boolean,
  val state: PlayerState,
  val animTime: Float,
  var alpha: Float,
  val colorHex: Long,
  val progress: Float = 0f,
  val gaitPhase: Float = 0f,
  val vx: Float = 0f,
  val vy: Float = 0f,
  val impactIntensity: Float = 0.5f,
  val wallContactDir: Int = 0,
)

data class FloatingCallout(
  var x: Float,
  var y: Float,
  val text: String,
  val colorHex: Long,
  var life: Float = 0.9f,
  val maxLife: Float = 0.9f,
)

enum class Difficulty(val label: String, val enemyDamageMult: Float, val enemyAggressionMult: Float, val playerRecoveryMult: Float) {
  EASY("Easy", 0.7f, 0.75f, 1.35f),
  NORMAL("Normal", 1.0f, 1.0f, 1.0f),
  HARD("Hard", 1.35f, 1.3f, 0.85f),
}

enum class GraphicsQuality(val label: String, val maxParticles: Int, val rainEnabled: Boolean, val trailsEnabled: Boolean, val shadowsEnabled: Boolean) {
  LOW("Low", 28, false, false, false),
  MEDIUM("Medium", 70, true, true, true),
  HIGH("High", 140, true, true, true),
}

enum class HudControlId(
  val tag: String,
  val displayName: String,
  val isEssential: Boolean,
  val baseDp: Float,
) {
  JOYSTICK("ctrl_joystick", "Joystick", isEssential = true, baseDp = 114f),
  ATTACK("ctrl_attack", "Attack", isEssential = true, baseDp = 62f),
  JUMP("ctrl_jump", "Jump", isEssential = true, baseDp = 64f),
  DODGE("ctrl_dodge", "Dodge", isEssential = false, baseDp = 50f),
  BLOCK("ctrl_block", "Block", isEssential = false, baseDp = 50f),
  SLIDE("ctrl_slide", "Slide", isEssential = false, baseDp = 50f),
  INTERACT("ctrl_interact", "Interact", isEssential = false, baseDp = 50f),
  HEAVY("ctrl_heavy", "Heavy", isEssential = false, baseDp = 50f),
  WEAPON_ACTION("ctrl_weapon_action", "Weapon", isEssential = false, baseDp = 50f),
  THROW("ctrl_throw", "Charge", isEssential = false, baseDp = 50f),
  SPRINT("ctrl_sprint", "Sprint", isEssential = false, baseDp = 50f),
}

enum class ControlLayoutPreset(val label: String) {
  DEFAULT("Default"),
  COMPACT("Compact"),
  LARGE("Large"),
  CUSTOM("Custom"),
}

data class ControlItemConfig(
  val posXRatio: Float,
  val posYRatio: Float,
  val scale: Float = 1.0f,
  val visible: Boolean = true,
) {
  fun sanitized(id: HudControlId): ControlItemConfig {
    val safeX = if (posXRatio.isFinite()) posXRatio.coerceIn(0.06f, 0.94f) else 0.5f
    val safeY = if (posYRatio.isFinite()) posYRatio.coerceIn(0.24f, 0.90f) else 0.75f
    val safeScale = if (scale.isFinite()) scale.coerceIn(0.75f, 1.35f) else 1.0f
    return ControlItemConfig(
      posXRatio = safeX,
      posYRatio = safeY,
      scale = safeScale,
      visible = if (id.isEssential) true else visible,
    )
  }
}

data class CustomHudLayout(
  val preset: ControlLayoutPreset = ControlLayoutPreset.DEFAULT,
  val items: Map<HudControlId, ControlItemConfig> = defaultItemsFor(ControlLayoutPreset.DEFAULT),
) {
  fun configFor(id: HudControlId): ControlItemConfig {
    val fallback = defaultItemsFor(ControlLayoutPreset.DEFAULT).getValue(id)
    return (items[id] ?: fallback).sanitized(id)
  }

  fun sanitized(): CustomHudLayout {
    val cleanMap = HudControlId.entries.associateWith { id -> configFor(id) }
    return copy(items = cleanMap)
  }

  fun withUpdatedItem(
    id: HudControlId,
    transform: (ControlItemConfig) -> ControlItemConfig,
  ): CustomHudLayout {
    val next = transform(configFor(id)).sanitized(id)
    val nextMap = HudControlId.entries.associateWith { key -> if (key == id) next else configFor(key) }
    return CustomHudLayout(preset = ControlLayoutPreset.CUSTOM, items = nextMap)
  }

  companion object {
    fun preset(preset: ControlLayoutPreset): CustomHudLayout {
      val resolved = if (preset == ControlLayoutPreset.CUSTOM) ControlLayoutPreset.DEFAULT else preset
      return CustomHudLayout(preset = resolved, items = defaultItemsFor(resolved))
    }

    fun defaultItemsFor(preset: ControlLayoutPreset): Map<HudControlId, ControlItemConfig> =
      when (preset) {
        ControlLayoutPreset.COMPACT ->
          mapOf(
            HudControlId.JOYSTICK to ControlItemConfig(0.11f, 0.78f, scale = 0.88f, visible = true),
            HudControlId.ATTACK to ControlItemConfig(0.81f, 0.81f, scale = 0.88f, visible = true),
            HudControlId.JUMP to ControlItemConfig(0.92f, 0.78f, scale = 0.88f, visible = true),
            HudControlId.DODGE to ControlItemConfig(0.72f, 0.76f, scale = 0.88f, visible = true),
            HudControlId.BLOCK to ControlItemConfig(0.81f, 0.62f, scale = 0.88f, visible = true),
            HudControlId.SLIDE to ControlItemConfig(0.92f, 0.60f, scale = 0.88f, visible = true),
            HudControlId.INTERACT to ControlItemConfig(0.71f, 0.59f, scale = 0.88f, visible = false),
            HudControlId.HEAVY to ControlItemConfig(0.62f, 0.80f, scale = 0.88f, visible = false),
            HudControlId.WEAPON_ACTION to ControlItemConfig(0.61f, 0.63f, scale = 0.88f, visible = false),
            HudControlId.THROW to ControlItemConfig(0.52f, 0.79f, scale = 0.88f, visible = false),
            HudControlId.SPRINT to ControlItemConfig(0.24f, 0.83f, scale = 0.88f, visible = false),
          )
        ControlLayoutPreset.LARGE ->
          mapOf(
            HudControlId.JOYSTICK to ControlItemConfig(0.13f, 0.75f, scale = 1.18f, visible = true),
            HudControlId.ATTACK to ControlItemConfig(0.78f, 0.81f, scale = 1.18f, visible = true),
            HudControlId.JUMP to ControlItemConfig(0.91f, 0.74f, scale = 1.18f, visible = true),
            HudControlId.DODGE to ControlItemConfig(0.67f, 0.75f, scale = 1.08f, visible = true),
            HudControlId.BLOCK to ControlItemConfig(0.77f, 0.57f, scale = 1.08f, visible = true),
            HudControlId.SLIDE to ControlItemConfig(0.90f, 0.53f, scale = 1.08f, visible = true),
            HudControlId.INTERACT to ControlItemConfig(0.65f, 0.54f, scale = 1.06f, visible = false),
            HudControlId.HEAVY to ControlItemConfig(0.56f, 0.80f, scale = 1.06f, visible = true),
            HudControlId.WEAPON_ACTION to ControlItemConfig(0.54f, 0.58f, scale = 1.06f, visible = false),
            HudControlId.THROW to ControlItemConfig(0.45f, 0.78f, scale = 1.06f, visible = false),
            HudControlId.SPRINT to ControlItemConfig(0.29f, 0.82f, scale = 1.08f, visible = true),
          )
        ControlLayoutPreset.DEFAULT,
        ControlLayoutPreset.CUSTOM ->
          mapOf(
            HudControlId.JOYSTICK to ControlItemConfig(0.12f, 0.76f, scale = 1.0f, visible = true),
            HudControlId.ATTACK to ControlItemConfig(0.80f, 0.80f, scale = 1.0f, visible = true),
            HudControlId.JUMP to ControlItemConfig(0.92f, 0.76f, scale = 1.0f, visible = true),
            HudControlId.DODGE to ControlItemConfig(0.70f, 0.74f, scale = 1.0f, visible = true),
            HudControlId.BLOCK to ControlItemConfig(0.79f, 0.59f, scale = 1.0f, visible = true),
            HudControlId.SLIDE to ControlItemConfig(0.91f, 0.56f, scale = 1.0f, visible = true),
            HudControlId.INTERACT to ControlItemConfig(0.68f, 0.55f, scale = 1.0f, visible = false),
            HudControlId.HEAVY to ControlItemConfig(0.60f, 0.78f, scale = 1.0f, visible = false),
            HudControlId.WEAPON_ACTION to ControlItemConfig(0.58f, 0.59f, scale = 1.0f, visible = false),
            HudControlId.THROW to ControlItemConfig(0.50f, 0.76f, scale = 1.0f, visible = false),
            HudControlId.SPRINT to ControlItemConfig(0.26f, 0.82f, scale = 1.0f, visible = false),
          )
      }
  }
}

data class GameSettings(
  val difficulty: Difficulty = Difficulty.NORMAL,
  val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
  val masterVolume: Float = 1.0f,
  val sfxVolume: Float = 0.8f,
  val musicVolume: Float = 0.55f,
  val controlScale: Float = 1.0f,
  val controlOpacity: Float = 0.85f,
  val controlSensitivity: Float = 1.0f,
  val cameraDistance: Float = 1.0f,
  val cameraSensitivity: Float = 1.0f,
  val cameraShakeIntensity: Float = 1.0f,
  val reducedScreenShake: Boolean = false,
  val hapticFeedback: Boolean = true,
  val subtitlesEnabled: Boolean = true,
  val combatAssist: Boolean = false,
  val debugPhysicsOverlay: Boolean = false,
  val hudLayout: CustomHudLayout = CustomHudLayout(),
)

data class PlayerUpgrades(
  val tokens: Int = 0,
  val speedLevel: Int = 0,
  val jumpLevel: Int = 0,
  val attackLevel: Int = 0,
  val parryLevel: Int = 0,
  val defenseLevel: Int = 0,
  val healthLevel: Int = 0,
  val doubleJumpUnlocked: Boolean = false,
)

data class ChapterThemeColors(
  val skyTopHex: Long,
  val skyMidHex: Long,
  val skyBotHex: Long,
  val accentHex: Long,
  val roofFrontHex: Long,
  val roofTopHex: Long,
  val rainEnabled: Boolean = true,
)

data class ChapterMeta(
  val index: Int,
  val title: String,
  val environment: String,
  val summary: String,
  val bossTitle: String,
  val theme: ChapterThemeColors,
  val isPlayable: Boolean = true,
)

data class SaveData(
  val version: Int = 3,
  val hasActiveRun: Boolean = false,
  val currentChapter: Int = 1,
  val lastCheckpointId: String = "",
  val unlockedChapters: Set<Int> = setOf(1),
  val completedChapters: Set<Int> = emptySet(),
  val collectedIds: Set<String> = emptySet(),
  val unlockedWeapons: Set<WeaponType> = setOf(WeaponType.UNARMED),
  val equippedWeapon: WeaponType = WeaponType.UNARMED,
  val bestTimeSeconds: Float = 0f,
  val bestScore: Int = 0,
  val upgrades: PlayerUpgrades = PlayerUpgrades(),
  val settings: GameSettings = GameSettings(),
)

data class HudSnapshot(
  val chapterIndex: Int = 1,
  val chapterTitle: String = "Chapter 1: City Escape",
  val hp: Float = 100f,
  val maxHp: Float = 100f,
  val stamina: Float = 100f,
  val maxStamina: Float = 100f,
  val energyAmmo: Int = 4,
  val energyMaxAmmo: Int = 4,
  val throwableAmmo: Int = 3,
  val throwableMaxAmmo: Int = 3,
  val comboCount: Int = 0,
  val score: Int = 0,
  val parkourScore: Int = 0,
  val elapsedSeconds: Float = 0f,
  val weapon: WeaponType = WeaponType.UNARMED,
  val unlockedWeapons: List<WeaponType> = listOf(WeaponType.UNARMED),
  val objective: String = "Escape Sector 4 Rooftops",
  val objectives: List<MissionObjective> = emptyList(),
  val checkpointNotice: String? = null,
  val storyNotice: String? = null,
  val tutorialHeadline: String? = null,
  val tutorialDetail: String? = null,
  val interactionHint: String? = null,
  val canInteract: Boolean = false,
  val bossName: String? = null,
  val bossHp: Float = 0f,
  val bossMaxHp: Float = 1f,
  val bossPhase: Int = 1,
  val collectedCount: Int = 0,
  val totalCollectibles: Int = 0,
  val playerState: PlayerState = PlayerState.IDLE,
  val introActive: Boolean = false,
  val introStep: Int = 0,
  val isDead: Boolean = false,
  val isVictory: Boolean = false,
  val hasNextChapter: Boolean = true,
  val hapticPulseId: Int = 0,
)

data class DebugBox(
  val minX: Float,
  val minY: Float,
  val maxX: Float,
  val maxY: Float,
  val colorHex: Long,
  val label: String = "",
)

data class DebugSegment(
  val x1: Float,
  val y1: Float,
  val x2: Float,
  val y2: Float,
  val colorHex: Long,
  val thicknessMeters: Float = 0.08f,
)

data class PhysicsDebugSnapshot(
  val playerCollider: DebugBox,
  val enemyColliders: List<DebugBox> = emptyList(),
  val activeHitboxes: List<DebugBox> = emptyList(),
  val activeSegments: List<DebugSegment> = emptyList(),
  val hurtboxes: List<DebugBox> = emptyList(),
  val projectileBoxes: List<DebugBox> = emptyList(),
  val velocitySegments: List<DebugSegment> = emptyList(),
  val statusLines: List<String> = emptyList(),
)

