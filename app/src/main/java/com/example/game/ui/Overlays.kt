package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.data.LevelData
import com.example.game.model.ChapterMeta
import com.example.game.model.Difficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.example.game.model.HudSnapshot
import com.example.game.model.MissionObjective
import com.example.game.model.PlayerUpgrades
import com.example.game.model.WeaponType
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowEmerald
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowSurfaceElevated
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary

@Composable
fun ModalScrim(onDismiss: () -> Unit, content: @Composable () -> Unit) {
  BackHandler(onBack = onDismiss)
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color(0xDC030509))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 20.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 720.dp)
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(ShadowSurface)
          .border(1.dp, ShadowBorder, RoundedCornerShape(14.dp)),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(Brush.horizontalGradient(listOf(ShadowCrimson, ShadowCyan, Color.Transparent))),
      )
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
      ) {
        content()
      }
    }
  }
}

@Composable
fun PauseModal(
  chapterTitle: String = "",
  objectives: List<MissionObjective> = emptyList(),
  onResume: () -> Unit,
  onRestartCheckpoint: () -> Unit,
  onRestartChapter: () -> Unit,
  onOpenSettings: () -> Unit,
  onMainMenu: () -> Unit,
) {
  ModalScrim(onDismiss = onResume) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text("PAUSED", style = MaterialTheme.typography.headlineMedium, color = ShadowCrimson)
      if (chapterTitle.isNotEmpty()) {
        Text(chapterTitle.uppercase(), style = MaterialTheme.typography.labelLarge, color = ShadowCyan)
      }
    }
    if (objectives.isNotEmpty()) {
      Spacer(Modifier.height(8.dp))
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ShadowSurfaceElevated)
            .border(1.dp, ShadowBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("pause_objectives_list"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text("SECTOR OBJECTIVES", style = MaterialTheme.typography.labelSmall, color = ShadowAmber)
        objectives.forEach { obj ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = if (obj.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
              contentDescription = null,
              tint = if (obj.completed) ShadowEmerald else ShadowTextSecondary,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              obj.title,
              style = MaterialTheme.typography.labelSmall,
              color = if (obj.completed) ShadowEmerald else ShadowTextPrimary,
            )
          }
        }
      }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = onResume,
        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_resume_button"),
        colors = ButtonDefaults.buttonColors(containerColor = ShadowCyan, contentColor = ShadowObsidian),
      ) { Text("RESUME", style = MaterialTheme.typography.titleMedium) }
      OutlinedButton(
        onClick = onRestartCheckpoint,
        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_checkpoint_button"),
      ) { Text("CHECKPOINT", style = MaterialTheme.typography.labelLarge) }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = onRestartChapter,
        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_restart_chapter_button"),
      ) { Text("RESTART CHAPTER", style = MaterialTheme.typography.labelLarge) }
      OutlinedButton(
        onClick = onOpenSettings,
        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_settings_button"),
      ) { Text("SETTINGS", style = MaterialTheme.typography.labelLarge) }
      OutlinedButton(
        onClick = onMainMenu,
        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_main_menu_button"),
      ) { Text("MAIN MENU", style = MaterialTheme.typography.labelLarge, color = ShadowCrimson) }
    }
  }
}

@Composable
fun DeathModal(
  onRespawnCheckpoint: () -> Unit,
  onRestartChapter: () -> Unit,
  onMainMenu: () -> Unit,
) {
  ModalScrim(onDismiss = onRespawnCheckpoint) {
    Text("SHADOW DOWN", style = MaterialTheme.typography.headlineMedium, color = ShadowCrimson)
    Spacer(Modifier.height(4.dp))
    Text("Aegis security neutralized your run. Recover from your last beacon or restart the escape.", style = MaterialTheme.typography.bodyMedium, color = ShadowTextSecondary)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      Button(
        onClick = onRespawnCheckpoint,
        modifier = Modifier.weight(1.3f).height(48.dp).testTag("death_respawn_button"),
        colors = ButtonDefaults.buttonColors(containerColor = ShadowCyan, contentColor = ShadowObsidian),
      ) { Text("CHECKPOINT", style = MaterialTheme.typography.titleMedium) }
      OutlinedButton(
        onClick = onRestartChapter,
        modifier = Modifier.weight(1f).height(48.dp).testTag("death_restart_button"),
      ) { Text("RESTART", style = MaterialTheme.typography.labelLarge) }
      OutlinedButton(
        onClick = onMainMenu,
        modifier = Modifier.weight(1f).height(48.dp).testTag("death_menu_button"),
      ) { Text("MAIN MENU", style = MaterialTheme.typography.labelLarge) }
    }
  }
}

@Composable
fun VictoryModal(
  hud: HudSnapshot,
  onNextChapter: () -> Unit,
  onReplay: () -> Unit,
  onMainMenu: () -> Unit,
) {
  val rating =
    when {
      hud.score >= 2200 -> "S"
      hud.score >= 1500 -> "A"
      hud.score >= 950 -> "B"
      else -> "C"
    }
  val mins = (hud.elapsedSeconds / 60f).toInt()
  val secs = (hud.elapsedSeconds % 60f).toInt()

  ModalScrim(onDismiss = onMainMenu) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Column {
        Text("${hud.chapterTitle.uppercase()} COMPLETE", style = MaterialTheme.typography.headlineMedium, color = ShadowEmerald)
        Text("Extraction Successful", style = MaterialTheme.typography.bodyMedium, color = ShadowTextSecondary)
      }
      Text("RANK $rating", style = MaterialTheme.typography.headlineMedium, color = ShadowAmber)
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.weight(1f)) {
        StatRow("TOTAL SCORE", "${hud.score}", ShadowCyan)
        StatRow("PARKOUR SCORE", "${hud.parkourScore}", ShadowCyan)
      }
      Column(modifier = Modifier.weight(1f)) {
        StatRow("TIME", "%02d:%02d".format(mins, secs), ShadowTextPrimary)
        StatRow("COLLECTIBLES", "${hud.collectedCount} / ${hud.totalCollectibles}", ShadowAmber)
      }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      if (hud.hasNextChapter) {
        Button(
          onClick = onNextChapter,
          modifier = Modifier.weight(1.2f).height(48.dp).testTag("victory_next_button"),
          colors = ButtonDefaults.buttonColors(containerColor = ShadowEmerald, contentColor = ShadowObsidian),
        ) { Text("NEXT CHAPTER", style = MaterialTheme.typography.titleMedium) }
      }
      Button(
        onClick = onReplay,
        modifier = Modifier.weight(1f).height(48.dp).testTag("victory_replay_button"),
        colors = ButtonDefaults.buttonColors(containerColor = ShadowCyan, contentColor = ShadowObsidian),
      ) { Text("REPLAY", style = MaterialTheme.typography.titleMedium) }
      OutlinedButton(
        onClick = onMainMenu,
        modifier = Modifier.weight(1f).height(48.dp).testTag("victory_menu_button"),
      ) { Text("MAIN MENU", style = MaterialTheme.typography.labelLarge) }
    }
  }
}

@Composable
private fun StatRow(label: String, value: String, valueColor: Color) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
    Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor)
  }
}

@Composable
fun WeaponsModal(
  unlockedWeapons: Set<WeaponType>,
  equippedWeapon: WeaponType,
  onEquip: (WeaponType) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalScrim(onDismiss = onDismiss) {
    Row(
      modifier = Modifier.fillMaxWidth().testTag("weapons_modal"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("TACTICAL ARSENAL", style = MaterialTheme.typography.headlineMedium, color = ShadowCrimson)
        Text("Equip unlocked weapons found in sector caches (${unlockedWeapons.size}/5)", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
      }
      IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
    Spacer(Modifier.height(8.dp))
    WeaponType.entries.forEach { w ->
      val isUnlocked = w in unlockedWeapons
      val isEquipped = w == equippedWeapon
      val accent = Color(w.trailHex)
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isUnlocked) ShadowSurfaceElevated else ShadowObsidian.copy(alpha = 0.65f))
            .border(1.dp, if (isEquipped) accent else ShadowBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(w.displayName.uppercase(), style = MaterialTheme.typography.titleMedium, color = if (isUnlocked) accent else ShadowTextSecondary)
            if (w.isRangedCapable) {
              Text("RANGED ARC", style = MaterialTheme.typography.labelSmall, color = ShadowCyan)
            }
          }
          Spacer(Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WeaponStatBar("DMG", (w.damageMultiplier / 1.65f).coerceIn(0.2f, 1f), ShadowCrimson, Modifier.weight(1f))
            WeaponStatBar("RCH", (w.reachMeters / 2.5f).coerceIn(0.2f, 1f), ShadowCyan, Modifier.weight(1f))
            WeaponStatBar("SPD", (w.speedMultiplier / 1.4f).coerceIn(0.2f, 1f), ShadowAmber, Modifier.weight(1f))
          }
        }
        Spacer(Modifier.width(12.dp))
        if (isUnlocked) {
          Button(
            onClick = { onEquip(w) },
            enabled = !isEquipped,
            modifier = Modifier.height(48.dp).testTag("weapon_${w.name.lowercase()}_button"),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (isEquipped) ShadowEmerald else accent,
                contentColor = ShadowObsidian,
              ),
          ) {
            Text(if (isEquipped) "EQUIPPED" else "EQUIP", style = MaterialTheme.typography.labelLarge)
          }
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = ShadowTextSecondary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("SECTOR CACHE", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
          }
        }
      }
    }
  }
}

@Composable
private fun WeaponStatBar(label: String, fraction: Float, color: Color, modifier: Modifier = Modifier) {
  Column(modifier = modifier) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
    LinearProgressIndicator(
      progress = { fraction },
      modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
      color = color,
      trackColor = Color(0xFF1E293B),
    )
  }
}

@Composable
fun SkillsModal(
  upgrades: PlayerUpgrades,
  onPurchase: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalScrim(onDismiss = onDismiss) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Column {
        Text("SKILLS & UPGRADES", style = MaterialTheme.typography.headlineMedium, color = ShadowAmber)
        Text("Available Kinetic Cores: ${upgrades.tokens}", style = MaterialTheme.typography.bodyMedium, color = ShadowTextSecondary)
      }
      IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.weight(1f)) {
        UpgradeRow("Sprint & Stamina", "Lv ${upgrades.speedLevel}/4", upgrades.tokens > 0 && upgrades.speedLevel < 4) { onPurchase("speed") }
        UpgradeRow("Jump Hydraulics", "Lv ${upgrades.jumpLevel}/4", upgrades.tokens > 0 && upgrades.jumpLevel < 4) { onPurchase("jump") }
        UpgradeRow("Armor Plating", "Lv ${upgrades.defenseLevel}/4 (-6% dmg/lv)", upgrades.tokens > 0 && upgrades.defenseLevel < 4) { onPurchase("defense") }
      }
      Column(modifier = Modifier.weight(1f)) {
        UpgradeRow("Strike Power", "Lv ${upgrades.attackLevel}/4", upgrades.tokens > 0 && upgrades.attackLevel < 4) { onPurchase("attack") }
        UpgradeRow("Parry Reflex", "Lv ${upgrades.parryLevel}/4 (+window)", upgrades.tokens > 0 && upgrades.parryLevel < 4) { onPurchase("parry") }
        UpgradeRow("Vitality Plating", "Lv ${upgrades.healthLevel}/4", upgrades.tokens > 0 && upgrades.healthLevel < 4) { onPurchase("health") }
      }
    }
    UpgradeRow(
      "Aerial Double Jump",
      if (upgrades.doubleJumpUnlocked) "Unlocked" else "1 Core — Mid-air twist",
      upgrades.tokens > 0 && !upgrades.doubleJumpUnlocked,
    ) { onPurchase("double_jump") }
  }
}

@Composable
private fun UpgradeRow(title: String, subtitle: String, enabled: Boolean, onBuy: () -> Unit) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(ShadowSurfaceElevated)
        .padding(horizontal = 10.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = ShadowTextPrimary)
      Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
    }
    Spacer(Modifier.width(6.dp))
    Button(
      onClick = onBuy,
      enabled = enabled,
      colors = ButtonDefaults.buttonColors(containerColor = ShadowAmber, contentColor = ShadowObsidian),
    ) { Text("UP", style = MaterialTheme.typography.labelLarge) }
  }
}

@Composable
fun SettingsModal(
  settings: GameSettings,
  onUpdate: ((GameSettings) -> GameSettings) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalScrim(onDismiss = onDismiss) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text("SETTINGS", style = MaterialTheme.typography.headlineMedium, color = ShadowCyan)
      IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
    Spacer(Modifier.height(4.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
      // Column 1: Difficulty, Quality & Toggles
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("DIFFICULTY", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
          Difficulty.entries.forEach { d ->
            TacticalPill(
              label = d.label,
              selected = settings.difficulty == d,
              accent = ShadowCyan,
              modifier = Modifier.weight(1f),
              onClick = { onUpdate { it.copy(difficulty = d) } },
            )
          }
        }
        Text("GRAPHICS", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
          GraphicsQuality.entries.forEach { q ->
            TacticalPill(
              label = if (q == GraphicsQuality.MEDIUM) "Med" else q.label,
              selected = settings.graphicsQuality == q,
              accent = ShadowCyan,
              modifier = Modifier.weight(1f),
              onClick = { onUpdate { it.copy(graphicsQuality = q) } },
            )
          }
        }
        TacticalToggleRow("Reduced Shake", settings.reducedScreenShake) { c -> onUpdate { it.copy(reducedScreenShake = c) } }
        TacticalToggleRow("Haptics", settings.hapticFeedback) { c -> onUpdate { it.copy(hapticFeedback = c) } }
        TacticalToggleRow("Subtitles", settings.subtitlesEnabled) { c -> onUpdate { it.copy(subtitlesEnabled = c) } }
        TacticalToggleRow("Physics Debug", settings.debugPhysicsOverlay, tag = "toggle_physics_debug") { c -> onUpdate { it.copy(debugPhysicsOverlay = c) } }
      }

      // Column 2: Audio & Touch Controls
      Column(modifier = Modifier.weight(1f)) {
        Text("AUDIO & HUD", style = MaterialTheme.typography.labelSmall, color = ShadowAmber)
        Spacer(Modifier.height(2.dp))
        SliderSetting("Master Vol", settings.masterVolume, 0f..1f) { v -> onUpdate { it.copy(masterVolume = v) } }
        SliderSetting("SFX Vol", settings.sfxVolume, 0f..1f) { v -> onUpdate { it.copy(sfxVolume = v) } }
        SliderSetting("Music Vol", settings.musicVolume, 0f..1f) { v -> onUpdate { it.copy(musicVolume = v) } }
        SliderSetting("Control Size", settings.controlScale, 0.75f..1.35f) { v -> onUpdate { it.copy(controlScale = v) } }
      }

      // Column 3: Controls & Camera Framing
      Column(modifier = Modifier.weight(1f)) {
        Text("CAMERA & INPUT", style = MaterialTheme.typography.labelSmall, color = ShadowCyan)
        Spacer(Modifier.height(2.dp))
        SliderSetting("HUD Opacity", settings.controlOpacity, 0.35f..1f) { v -> onUpdate { it.copy(controlOpacity = v) } }
        SliderSetting("Cam Distance", settings.cameraDistance, 0.78f..1.28f, tag = "slider_camera_distance") { v -> onUpdate { it.copy(cameraDistance = v) } }
        SliderSetting("Cam Sens", settings.cameraSensitivity, 0.6f..1.5f, tag = "slider_camera_sensitivity") { v -> onUpdate { it.copy(cameraSensitivity = v) } }
        SliderSetting("Cam Shake", settings.cameraShakeIntensity, 0f..1.5f, tag = "slider_camera_shake") { v -> onUpdate { it.copy(cameraShakeIntensity = v) } }
      }
    }
  }
}

@Composable
private fun TacticalToggleRow(
  label: String,
  checked: Boolean,
  tag: String? = null,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      (if (tag != null) Modifier.testTag(tag) else Modifier)
        .fillMaxWidth()
        .height(32.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(ShadowSurfaceElevated)
        .border(1.dp, if (checked) ShadowCyan.copy(alpha = 0.5f) else ShadowBorder, RoundedCornerShape(8.dp))
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = ShadowTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
      if (checked) "ON" else "OFF",
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = if (checked) ShadowCyan else ShadowTextSecondary,
      maxLines = 1,
    )
  }
}

@Composable
private fun TacticalPill(
  label: String,
  selected: Boolean,
  accent: Color,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Box(
    modifier =
      modifier
        .height(34.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) accent.copy(alpha = 0.22f) else ShadowSurfaceElevated)
        .border(1.dp, if (selected) accent else ShadowBorder, RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, letterSpacing = 0.2.sp),
      color = if (selected) accent else ShadowTextSecondary,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun SliderSetting(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  tag: String? = null,
  onChange: (Float) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = ShadowTextPrimary, maxLines = 1)
      Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = ShadowCyan)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = range,
      modifier = (if (tag != null) Modifier.testTag(tag) else Modifier).height(34.dp),
    )
  }
}

@Composable
fun ChapterSelectModal(
  unlockedChapters: Set<Int>,
  completedChapters: Set<Int>,
  onDeployChapter: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalScrim(onDismiss = onDismiss) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Column {
        Text("CAMPAIGN SECTORS (1–8)", style = MaterialTheme.typography.headlineMedium, color = ShadowCyan)
        Text("Select an unlocked extraction corridor", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
      }
      IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
    Spacer(Modifier.height(6.dp))
    LevelData.chapters.forEach { ch ->
      val isUnlocked = ch.isPlayable && (ch.index == 1 || ch.index in unlockedChapters || ch.index in completedChapters)
      val accent = Color(ch.theme.accentHex)
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isUnlocked) ShadowSurfaceElevated else ShadowObsidian.copy(alpha = 0.6f))
            .border(1.dp, if (isUnlocked) accent.copy(alpha = 0.55f) else ShadowBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ChapterArtworkThumb(ch = ch, unlocked = isUnlocked)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text("CH 0${ch.index} // ${ch.title.uppercase()}", style = MaterialTheme.typography.titleMedium, color = if (isUnlocked) ShadowTextPrimary else ShadowTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(ch.summary, style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${ch.environment} • Target: ${ch.bossTitle}", style = MaterialTheme.typography.labelSmall, color = if (isUnlocked) accent else ShadowTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        if (isUnlocked) {
          Button(
            onClick = { onDeployChapter(ch.index) },
            modifier = Modifier.height(48.dp).testTag("chapter_${ch.index}_play_button"),
            colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
          ) {
            if (ch.index in completedChapters) {
              Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
            }
            Text("DEPLOY", style = MaterialTheme.typography.labelLarge)
          }
        } else {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = ShadowTextSecondary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("CLEAR CH ${ch.index - 1}", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
          }
        }
      }
    }
  }
}

@Composable
private fun ChapterArtworkThumb(ch: ChapterMeta, unlocked: Boolean) {
  val accent = Color(ch.theme.accentHex)
  Box(
    modifier =
      Modifier
        .size(width = 76.dp, height = 52.dp)
        .clip(RoundedCornerShape(8.dp))
        .border(1.dp, if (unlocked) accent.copy(alpha = 0.65f) else ShadowBorder, RoundedCornerShape(8.dp)),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      drawRect(Brush.verticalGradient(listOf(Color(ch.theme.skyTopHex), Color(ch.theme.skyMidHex), Color(ch.theme.skyBotHex))))
      drawCircle(accent.copy(alpha = if (unlocked) 0.55f else 0.2f), radius = h * 0.28f, center = Offset(w * 0.72f, h * 0.28f))
      // Rooftop skyline blocks
      drawRect(Color(ch.theme.roofFrontHex), topLeft = Offset(0f, h * 0.62f), size = Size(w * 0.36f, h * 0.38f))
      drawRect(Color(ch.theme.roofFrontHex), topLeft = Offset(w * 0.44f, h * 0.50f), size = Size(w * 0.56f, h * 0.50f))
      drawLine(accent.copy(alpha = 0.9f), Offset(0f, h * 0.62f), Offset(w * 0.36f, h * 0.62f), strokeWidth = 2f)
      drawLine(accent.copy(alpha = 0.9f), Offset(w * 0.44f, h * 0.50f), Offset(w, h * 0.50f), strokeWidth = 2f)
    }
  }
}

@Composable
fun CreditsModal(onDismiss: () -> Unit) {
  ModalScrim(onDismiss = onDismiss) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
      Text("CREDITS", style = MaterialTheme.typography.headlineMedium, color = ShadowCyan)
      IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
    }
    Spacer(Modifier.height(6.dp))
    Text("SHADOW: THE LAST RUN", style = MaterialTheme.typography.titleLarge, color = ShadowTextPrimary)
    Spacer(Modifier.height(4.dp))
    Text(
      "Built natively for Android Landscape with Kotlin, Jetpack Compose, custom 2.5D perspective renderer, procedural 2-bone IK stickman rig, critically-damped follow camera, parkour & martial arts engine, and synthesized AudioTrack soundscape.",
      style = MaterialTheme.typography.bodyMedium,
      color = ShadowTextSecondary,
    )
  }
}
