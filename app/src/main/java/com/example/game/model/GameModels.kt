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
) {
  BASIC_FIGHTER("Sector Enforcer", 55f, 3.3f, 12f, 1.45f, 1.0f, 0xFFF43F5E),
  FAST_ATTACKER("Recon Striker", 44f, 4.9f, 10f, 1.35f, 0.94f, 0xFFFB923C),
  DEFENSIVE_FIGHTER("Riot Warden", 82f, 2.5f, 15f, 1.6f, 1.06f, 0xFF38BDF8),
  RANGED_TROOPER("Aegis Marksman", 46f, 2.7f, 11f, 8.8f, 0.96f, 0xFFA855F7, isRanged = true),
  HEAVY_BRUISER("Foundry Juggernaut", 115f, 2.0f, 20f, 1.85f, 1.18f, 0xFFF59E0B),
  ELITE_OPERATIVE("Shadow Hunter", 95f, 4.6f, 16f, 1.7f, 1.04f, 0xFF22D3EE),
  BOSS_ENFORCER("VANGUARD-01 // THE ENFORCER", 250f, 3.8f, 22f, 2.05f, 1.30f, 0xFFE11D48, isBoss = true),
}

enum class EnemyAIState {
  IDLE,
  PATROL,
  SUSPICIOUS,
  INVESTIGATE,
  ALERT,
  CHASE,
  ATTACK_WINDUP,
  ATTACK_ACTIVE,
  BLOCK,
  DODGE,
  STUNNED,
  KNOCKDOWN,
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
)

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
