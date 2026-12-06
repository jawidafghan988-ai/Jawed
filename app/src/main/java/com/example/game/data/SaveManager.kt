package com.example.game.data

import android.content.Context
import android.content.SharedPreferences
import com.example.game.model.Difficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.example.game.model.PlayerUpgrades
import com.example.game.model.SaveData
import com.example.game.model.WeaponType

class SaveManager(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE)

  fun load(): SaveData {
    return try {
      val version = prefs.getInt("version", 3)
      if (version !in 1..3) return SaveData()
      val unlockedChapRaw = prefs.getStringSet("unlocked_chapters", setOf("1")) ?: setOf("1")
      val unlockedChapters =
        unlockedChapRaw.mapNotNull { it.toIntOrNull() }.toMutableSet().apply { add(1) }.toSet()
      val completedRaw = prefs.getStringSet("completed_chapters", emptySet()) ?: emptySet()
      val completedChapters = completedRaw.mapNotNull { it.toIntOrNull() }.toSet()
      val collectedIds = prefs.getStringSet("collected_ids", emptySet()) ?: emptySet()
      val weaponRaw = prefs.getStringSet("unlocked_weapons", setOf(WeaponType.UNARMED.name)) ?: setOf(WeaponType.UNARMED.name)
      val unlockedWeapons =
        weaponRaw.mapNotNull { runCatching { WeaponType.valueOf(it) }.getOrNull() }.toMutableSet().apply {
          add(WeaponType.UNARMED)
        }
      val equipped =
        runCatching { WeaponType.valueOf(prefs.getString("equipped_weapon", WeaponType.UNARMED.name) ?: "") }
          .getOrDefault(WeaponType.UNARMED)

      val difficulty =
        runCatching { Difficulty.valueOf(prefs.getString("difficulty", Difficulty.NORMAL.name) ?: "") }
          .getOrDefault(Difficulty.NORMAL)
      val quality =
        runCatching { GraphicsQuality.valueOf(prefs.getString("graphics_quality", GraphicsQuality.HIGH.name) ?: "") }
          .getOrDefault(GraphicsQuality.HIGH)

      SaveData(
        version = 3,
        hasActiveRun = prefs.getBoolean("has_active_run", false),
        currentChapter = prefs.getInt("current_chapter", 1).coerceIn(1, 8),
        lastCheckpointId = prefs.getString("last_checkpoint_id", "") ?: "",
        unlockedChapters = unlockedChapters,
        completedChapters = completedChapters,
        collectedIds = collectedIds.toSet(),
        unlockedWeapons = unlockedWeapons,
        equippedWeapon = if (equipped in unlockedWeapons) equipped else WeaponType.UNARMED,
        bestTimeSeconds = prefs.getFloat("best_time", 0f),
        bestScore = prefs.getInt("best_score", 0),
        upgrades =
          PlayerUpgrades(
            tokens = prefs.getInt("upg_tokens", 0),
            speedLevel = prefs.getInt("upg_speed", 0),
            jumpLevel = prefs.getInt("upg_jump", 0),
            attackLevel = prefs.getInt("upg_attack", 0),
            parryLevel = prefs.getInt("upg_parry", 0),
            defenseLevel = prefs.getInt("upg_defense", 0),
            healthLevel = prefs.getInt("upg_health", 0),
            doubleJumpUnlocked = prefs.getBoolean("upg_double_jump", false),
          ),
        settings =
          GameSettings(
            difficulty = difficulty,
            graphicsQuality = quality,
            masterVolume = prefs.getFloat("master_vol", 1.0f).coerceIn(0f, 1f),
            sfxVolume = prefs.getFloat("sfx_vol", 0.8f).coerceIn(0f, 1f),
            musicVolume = prefs.getFloat("music_vol", 0.55f).coerceIn(0f, 1f),
            controlScale = prefs.getFloat("ctrl_scale", 1.0f).coerceIn(0.75f, 1.35f),
            controlOpacity = prefs.getFloat("ctrl_opacity", 0.85f).coerceIn(0.35f, 1.0f),
            controlSensitivity = prefs.getFloat("ctrl_sens", 1.0f).coerceIn(0.6f, 1.5f),
            cameraDistance = prefs.getFloat("cam_distance", 1.0f).coerceIn(0.78f, 1.28f),
            cameraSensitivity = prefs.getFloat("cam_sens", 1.0f).coerceIn(0.6f, 1.5f),
            cameraShakeIntensity = prefs.getFloat("cam_shake", 1.0f).coerceIn(0f, 1.5f),
            reducedScreenShake = prefs.getBoolean("reduced_shake", false),
            hapticFeedback = prefs.getBoolean("haptic_feedback", true),
            subtitlesEnabled = prefs.getBoolean("subtitles_enabled", true),
            combatAssist = prefs.getBoolean("combat_assist", false),
            debugPhysicsOverlay = prefs.getBoolean("debug_physics_overlay", false),
          ),
      )
    } catch (_: Exception) {
      SaveData()
    }
  }

  fun save(data: SaveData) {
    prefs
      .edit()
      .putInt("version", data.version)
      .putBoolean("has_active_run", data.hasActiveRun)
      .putInt("current_chapter", data.currentChapter)
      .putString("last_checkpoint_id", data.lastCheckpointId)
      .putStringSet("unlocked_chapters", data.unlockedChapters.map { it.toString() }.toSet())
      .putStringSet("completed_chapters", data.completedChapters.map { it.toString() }.toSet())
      .putStringSet("collected_ids", data.collectedIds)
      .putStringSet("unlocked_weapons", data.unlockedWeapons.map { it.name }.toSet())
      .putString("equipped_weapon", data.equippedWeapon.name)
      .putFloat("best_time", data.bestTimeSeconds)
      .putInt("best_score", data.bestScore)
      .putInt("upg_tokens", data.upgrades.tokens)
      .putInt("upg_speed", data.upgrades.speedLevel)
      .putInt("upg_jump", data.upgrades.jumpLevel)
      .putInt("upg_attack", data.upgrades.attackLevel)
      .putInt("upg_parry", data.upgrades.parryLevel)
      .putInt("upg_defense", data.upgrades.defenseLevel)
      .putInt("upg_health", data.upgrades.healthLevel)
      .putBoolean("upg_double_jump", data.upgrades.doubleJumpUnlocked)
      .putString("difficulty", data.settings.difficulty.name)
      .putString("graphics_quality", data.settings.graphicsQuality.name)
      .putFloat("master_vol", data.settings.masterVolume)
      .putFloat("sfx_vol", data.settings.sfxVolume)
      .putFloat("music_vol", data.settings.musicVolume)
      .putFloat("ctrl_scale", data.settings.controlScale)
      .putFloat("ctrl_opacity", data.settings.controlOpacity)
      .putFloat("ctrl_sens", data.settings.controlSensitivity)
      .putFloat("cam_distance", data.settings.cameraDistance)
      .putFloat("cam_sens", data.settings.cameraSensitivity)
      .putFloat("cam_shake", data.settings.cameraShakeIntensity)
      .putBoolean("reduced_shake", data.settings.reducedScreenShake)
      .putBoolean("haptic_feedback", data.settings.hapticFeedback)
      .putBoolean("subtitles_enabled", data.settings.subtitlesEnabled)
      .putBoolean("combat_assist", data.settings.combatAssist)
      .putBoolean("debug_physics_overlay", data.settings.debugPhysicsOverlay)
      .apply()
  }
}
