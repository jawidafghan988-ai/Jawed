package com.example.game.data

import android.content.Context
import android.content.SharedPreferences
import com.example.game.model.ControlItemConfig
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.CustomHudLayout
import com.example.game.model.Difficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.example.game.model.HudControlId
import com.example.game.model.PlayerUpgrades
import com.example.game.model.SaveData
import com.example.game.model.WeaponType
import org.json.JSONObject

class SaveManager(context: Context) {
  private val prefs: SharedPreferences =
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE)

  fun load(): SaveData {
    val maxChapter = LevelData.chapters.size.coerceAtLeast(1)
    fun safeInt(key: String, default: Int, min: Int = Int.MIN_VALUE, max: Int = Int.MAX_VALUE): Int =
      runCatching { prefs.getInt(key, default) }.getOrDefault(default).coerceIn(min, max)

    fun safeFloat(key: String, default: Float, min: Float, max: Float): Float {
      val v = runCatching { prefs.getFloat(key, default) }.getOrDefault(default)
      return if (v.isFinite()) v.coerceIn(min, max) else default
    }

    fun safeBool(key: String, default: Boolean): Boolean =
      runCatching { prefs.getBoolean(key, default) }.getOrDefault(default)

    fun safeString(key: String, default: String): String =
      runCatching { prefs.getString(key, default) }.getOrNull() ?: default

    fun safeStringSet(key: String, default: Set<String>): Set<String> =
      runCatching { prefs.getStringSet(key, default) }.getOrNull()?.toSet() ?: default

    return try {
      val version = safeInt("version", 3)
      if (version !in 1..3) return SaveData()
      val unlockedChapRaw = safeStringSet("unlocked_chapters", setOf("1"))
      val unlockedChapters =
        unlockedChapRaw
          .mapNotNull { it.toIntOrNull() }
          .filter { it in 1..maxChapter }
          .toMutableSet()
          .apply { add(1) }
          .toSet()
      val completedRaw = safeStringSet("completed_chapters", emptySet())
      val completedChapters =
        completedRaw
          .mapNotNull { it.toIntOrNull() }
          .filter { it in 1..maxChapter }
          .toSet()
      val collectedIds = safeStringSet("collected_ids", emptySet())
      val weaponRaw = safeStringSet("unlocked_weapons", setOf(WeaponType.UNARMED.name))
      val unlockedWeapons =
        weaponRaw
          .mapNotNull { runCatching { WeaponType.valueOf(it) }.getOrNull() }
          .toMutableSet()
          .apply { add(WeaponType.UNARMED) }
      val equipped =
        runCatching { WeaponType.valueOf(safeString("equipped_weapon", WeaponType.UNARMED.name)) }
          .getOrDefault(WeaponType.UNARMED)

      val difficulty =
        runCatching { Difficulty.valueOf(safeString("difficulty", Difficulty.NORMAL.name)) }
          .getOrDefault(Difficulty.NORMAL)
      val quality =
        runCatching { GraphicsQuality.valueOf(safeString("graphics_quality", GraphicsQuality.HIGH.name)) }
          .getOrDefault(GraphicsQuality.HIGH)
      val hudLayout = decodeHudLayout(safeString("hud_layout_json", ""))

      SaveData(
        version = 3,
        hasActiveRun = safeBool("has_active_run", false),
        currentChapter = safeInt("current_chapter", 1, 1, maxChapter),
        lastCheckpointId = safeString("last_checkpoint_id", ""),
        unlockedChapters = unlockedChapters,
        completedChapters = completedChapters,
        collectedIds = collectedIds,
        unlockedWeapons = unlockedWeapons,
        equippedWeapon = if (equipped in unlockedWeapons) equipped else WeaponType.UNARMED,
        bestTimeSeconds = safeFloat("best_time", 0f, 0f, 86400f),
        bestScore = safeInt("best_score", 0, 0, Int.MAX_VALUE),
        upgrades =
          PlayerUpgrades(
            tokens = safeInt("upg_tokens", 0, 0, 999),
            speedLevel = safeInt("upg_speed", 0, 0, 4),
            jumpLevel = safeInt("upg_jump", 0, 0, 4),
            attackLevel = safeInt("upg_attack", 0, 0, 4),
            parryLevel = safeInt("upg_parry", 0, 0, 4),
            defenseLevel = safeInt("upg_defense", 0, 0, 4),
            healthLevel = safeInt("upg_health", 0, 0, 4),
            doubleJumpUnlocked = safeBool("upg_double_jump", false),
          ),
        settings =
          GameSettings(
            difficulty = difficulty,
            graphicsQuality = quality,
            masterVolume = safeFloat("master_vol", 1.0f, 0f, 1f),
            sfxVolume = safeFloat("sfx_vol", 0.8f, 0f, 1f),
            musicVolume = safeFloat("music_vol", 0.55f, 0f, 1f),
            controlScale = safeFloat("ctrl_scale", 1.0f, 0.75f, 1.35f),
            controlOpacity = safeFloat("ctrl_opacity", 0.85f, 0.35f, 1.0f),
            controlSensitivity = safeFloat("ctrl_sens", 1.0f, 0.6f, 1.5f),
            cameraDistance = safeFloat("cam_distance", 1.0f, 0.78f, 1.28f),
            cameraSensitivity = safeFloat("cam_sens", 1.0f, 0.6f, 1.5f),
            cameraShakeIntensity = safeFloat("cam_shake", 1.0f, 0f, 1.5f),
            reducedScreenShake = safeBool("reduced_shake", false),
            hapticFeedback = safeBool("haptic_feedback", true),
            subtitlesEnabled = safeBool("subtitles_enabled", true),
            combatAssist = safeBool("combat_assist", false),
            debugPhysicsOverlay = safeBool("debug_physics_overlay", false),
            hudLayout = hudLayout,
          ),
      )
    } catch (_: Exception) {
      SaveData()
    }
  }

  fun save(data: SaveData) {
    val cleanLayout = data.settings.hudLayout.sanitized()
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
      .putString("hud_layout_json", encodeHudLayout(cleanLayout))
      .apply()
  }

  companion object {
    fun encodeHudLayout(layout: CustomHudLayout): String {
      val clean = layout.sanitized()
      val root = JSONObject()
      root.put("preset", clean.preset.name)
      val itemsObj = JSONObject()
      HudControlId.entries.forEach { id ->
        val c = clean.configFor(id)
        val itemObj = JSONObject()
        itemObj.put("x", c.posXRatio.toDouble())
        itemObj.put("y", c.posYRatio.toDouble())
        itemObj.put("s", c.scale.toDouble())
        itemObj.put("v", c.visible)
        itemsObj.put(id.name, itemObj)
      }
      root.put("items", itemsObj)
      return root.toString()
    }

    fun decodeHudLayout(rawJson: String): CustomHudLayout {
      if (rawJson.isBlank()) return CustomHudLayout()
      return runCatching {
        val root = JSONObject(rawJson)
        val preset =
          runCatching { ControlLayoutPreset.valueOf(root.optString("preset", ControlLayoutPreset.DEFAULT.name)) }
            .getOrDefault(ControlLayoutPreset.DEFAULT)
        val baseDefaults = CustomHudLayout.defaultItemsFor(preset)
        val itemsObj = root.optJSONObject("items") ?: return@runCatching CustomHudLayout.preset(preset)
        val parsed =
          HudControlId.entries.associateWith { id ->
            val fallback = baseDefaults.getValue(id)
            val obj = itemsObj.optJSONObject(id.name)
            if (obj == null) {
              fallback
            } else {
              val x = obj.optDouble("x", fallback.posXRatio.toDouble()).toFloat()
              val y = obj.optDouble("y", fallback.posYRatio.toDouble()).toFloat()
              val s = obj.optDouble("s", fallback.scale.toDouble()).toFloat()
              val v = obj.optBoolean("v", fallback.visible)
              ControlItemConfig(x, y, s, v).sanitized(id)
            }
          }
        CustomHudLayout(preset = preset, items = parsed).sanitized()
      }.getOrElse {
        CustomHudLayout()
      }
    }
  }
}
