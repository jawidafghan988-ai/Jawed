package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.LevelData
import com.example.game.model.ChapterMeta
import com.example.game.model.Difficulty
import com.example.game.model.GameSettings
import com.example.game.model.GraphicsQuality
import com.example.game.model.PlayerUpgrades
import com.example.game.model.WeaponType
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowBorderSubtle
import com.example.ui.theme.ShadowCharcoal
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCrimsonDeep
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowEmerald
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowSurfaceElevated
import com.example.ui.theme.ShadowTextMuted
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary

@Composable
private fun MenuSubScreenScaffold(
  title: String,
  subtitle: String,
  screenTag: String,
  onBack: () -> Unit,
  trailingAction: (@Composable () -> Unit)? = null,
  scrollable: Boolean = true,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Brush.verticalGradient(listOf(ShadowObsidian, ShadowCharcoal, ShadowObsidian)))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal = 24.dp, vertical = 12.dp)
        .testTag(screenTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier =
            Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(ShadowSurface)
              .border(1.dp, ShadowBorder, RoundedCornerShape(8.dp))
              .clickable(role = Role.Button, onClick = onBack)
              .padding(horizontal = 12.dp)
              .testTag("subscreen_back_button"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.btn_back),
            tint = ShadowCrimson,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.btn_back),
            style = MaterialTheme.typography.labelLarge,
            color = ShadowTextPrimary,
          )
        }
        Column {
          Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, letterSpacing = 2.sp),
            color = ShadowTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = ShadowTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (trailingAction != null) {
        trailingAction()
      }
    }

    Spacer(Modifier.height(8.dp))
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(1.dp)
          .background(Brush.horizontalGradient(listOf(ShadowCrimson, ShadowBorder, Color.Transparent))),
    )
    Spacer(Modifier.height(10.dp))

    Column(
      modifier =
        if (scrollable) {
          Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
        } else {
          Modifier.weight(1f).fillMaxWidth()
        },
      verticalArrangement = Arrangement.spacedBy(8.dp),
      content = content,
    )
  }
}

@Composable
fun ChapterSelectScreen(
  unlockedChapters: Set<Int>,
  completedChapters: Set<Int>,
  activeChapter: Int,
  hasActiveRun: Boolean,
  onDeployChapter: (Int) -> Unit,
  onBack: () -> Unit,
) {
  MenuSubScreenScaffold(
    title = "CAMPAIGN CHAPTERS",
    subtitle = "Select an unlocked extraction corridor (${unlockedChapters.size}/${LevelData.chapters.size} unlocked)",
    screenTag = "chapter_select_screen",
    onBack = onBack,
    scrollable = false,
  ) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("chapter_list"),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(LevelData.chapters, key = { it.index }) { ch ->
        val isUnlocked = ch.isPlayable && (ch.index == 1 || ch.index in unlockedChapters || ch.index in completedChapters)
        val isCompleted = ch.index in completedChapters
        val isActive = hasActiveRun && activeChapter == ch.index
        val chapterAccent = Color(ch.theme.accentHex)

        Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isUnlocked) ShadowSurface else ShadowCharcoal.copy(alpha = 0.72f))
            .border(
              1.dp,
              when {
                isActive -> ShadowCrimson
                isUnlocked -> ShadowBorder
                else -> ShadowBorderSubtle
              },
              RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("chapter_${ch.index}_card"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ChapterArtworkThumb(ch = ch, unlocked = isUnlocked)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "CH 0${ch.index} // ${ch.title.uppercase()}",
              style = MaterialTheme.typography.titleMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold),
              color = if (isUnlocked) ShadowTextPrimary else ShadowTextMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (isActive) {
              StatusTag(label = "ACTIVE RUN", bg = ShadowCrimsonDeep, textColor = Color.White)
            } else if (isCompleted) {
              StatusTag(label = "CLEARED", bg = ShadowEmerald.copy(alpha = 0.16f), textColor = ShadowEmerald)
            }
          }
          Spacer(Modifier.height(2.dp))
          Text(
            text = ch.summary,
            style = MaterialTheme.typography.labelSmall,
            color = if (isUnlocked) ShadowTextSecondary else ShadowTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Text(
            text = "${ch.environment}  •  TARGET: ${ch.bossTitle}",
            style = MaterialTheme.typography.labelSmall,
            color = if (isUnlocked) chapterAccent.copy(alpha = 0.90f) else ShadowTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(Modifier.width(12.dp))
        if (isUnlocked) {
          Button(
            onClick = { onDeployChapter(ch.index) },
            modifier = Modifier.height(48.dp).testTag("chapter_${ch.index}_play_button"),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
          ) {
            if (isCompleted) {
              Icon(Icons.Filled.CheckCircle, contentDescription = "Completed", modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
            }
            Text("DEPLOY", style = MaterialTheme.typography.labelLarge)
          }
        } else {
          Row(
            modifier =
              Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ShadowObsidian.copy(alpha = 0.7f))
                .border(1.dp, ShadowBorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp)
                .testTag("chapter_${ch.index}_locked_badge"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = ShadowTextMuted, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("CLEAR CH ${ch.index - 1}", style = MaterialTheme.typography.labelSmall, color = ShadowTextMuted)
          }
        }
      }
      }
    }
  }
}

@Composable
private fun StatusTag(label: String, bg: Color, textColor: Color) {
  Box(
    modifier =
      Modifier
        .clip(RoundedCornerShape(4.dp))
        .background(bg)
        .padding(horizontal = 6.dp, vertical = 2.dp),
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp), color = textColor, maxLines = 1)
  }
}

@Composable
fun ChapterArtworkThumb(ch: ChapterMeta, unlocked: Boolean) {
  val accent = Color(ch.theme.accentHex)
  Box(
    modifier =
      Modifier
        .size(width = 82.dp, height = 54.dp)
        .clip(RoundedCornerShape(8.dp))
        .border(1.dp, if (unlocked) ShadowBorder else ShadowBorderSubtle, RoundedCornerShape(8.dp)),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      drawRect(Brush.verticalGradient(listOf(Color(ch.theme.skyTopHex), Color(ch.theme.skyMidHex), Color(ch.theme.skyBotHex))))
      drawCircle(accent.copy(alpha = if (unlocked) 0.48f else 0.15f), radius = h * 0.26f, center = Offset(w * 0.72f, h * 0.28f))
      drawRect(Color(ch.theme.roofFrontHex), topLeft = Offset(0f, h * 0.62f), size = Size(w * 0.36f, h * 0.38f))
      drawRect(Color(ch.theme.roofFrontHex), topLeft = Offset(w * 0.44f, h * 0.50f), size = Size(w * 0.56f, h * 0.50f))
      drawLine(accent.copy(alpha = if (unlocked) 0.85f else 0.35f), Offset(0f, h * 0.62f), Offset(w * 0.36f, h * 0.62f), strokeWidth = 2f)
      drawLine(accent.copy(alpha = if (unlocked) 0.85f else 0.35f), Offset(w * 0.44f, h * 0.50f), Offset(w, h * 0.50f), strokeWidth = 2f)
    }
  }
}

@Composable
fun WeaponsScreen(
  unlockedWeapons: Set<WeaponType>,
  equippedWeapon: WeaponType,
  onEquip: (WeaponType) -> Unit,
  onBack: () -> Unit,
) {
  MenuSubScreenScaffold(
    title = "TACTICAL ARSENAL",
    subtitle = "Equip weapons recovered in sector caches (${unlockedWeapons.size}/${WeaponType.entries.size} unlocked)",
    screenTag = "weapons_modal",
    onBack = onBack,
  ) {
    WeaponType.entries.forEach { w ->
      val isUnlocked = w in unlockedWeapons
      val isEquipped = w == equippedWeapon
      val accent = Color(w.trailHex)
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isUnlocked) ShadowSurface else ShadowCharcoal.copy(alpha = 0.7f))
            .border(1.dp, if (isEquipped) ShadowCrimson else ShadowBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = w.displayName.uppercase(),
              style = MaterialTheme.typography.titleMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold),
              color = if (isUnlocked) ShadowTextPrimary else ShadowTextMuted,
            )
            if (isEquipped) {
              StatusTag(label = "EQUIPPED", bg = ShadowCrimson, textColor = Color.White)
            }
            if (w.isRangedCapable) {
              StatusTag(label = "RANGED ARC", bg = ShadowSurfaceElevated, textColor = ShadowTextSecondary)
            }
          }
          Spacer(Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WeaponStatBar("DMG", (w.damageMultiplier / 1.65f).coerceIn(0.2f, 1f), ShadowCrimson, Modifier.weight(1f))
            WeaponStatBar("RCH", (w.reachMeters / 2.5f).coerceIn(0.2f, 1f), accent, Modifier.weight(1f))
            WeaponStatBar("SPD", (w.speedMultiplier / 1.4f).coerceIn(0.2f, 1f), ShadowTextSecondary, Modifier.weight(1f))
          }
        }
        Spacer(Modifier.width(12.dp))
        if (isUnlocked) {
          Button(
            onClick = { onEquip(w) },
            enabled = !isEquipped,
            modifier = Modifier.height(48.dp).testTag("weapon_${w.name.lowercase()}_button"),
            shape = RoundedCornerShape(8.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = ShadowCrimson,
                contentColor = Color.White,
                disabledContainerColor = ShadowSurfaceElevated,
                disabledContentColor = ShadowEmerald,
              ),
          ) {
            Text(if (isEquipped) "EQUIPPED" else "EQUIP", style = MaterialTheme.typography.labelLarge)
          }
        } else {
          Row(
            modifier =
              Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ShadowObsidian.copy(alpha = 0.7f))
                .border(1.dp, ShadowBorderSubtle, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Filled.Lock, contentDescription = "Locked", tint = ShadowTextMuted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("SECTOR CACHE", style = MaterialTheme.typography.labelSmall, color = ShadowTextMuted)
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
      trackColor = ShadowBorderSubtle,
    )
  }
}

@Composable
fun SkillsScreen(
  upgrades: PlayerUpgrades,
  onPurchase: (String) -> Unit,
  onBack: () -> Unit,
) {
  MenuSubScreenScaffold(
    title = "SKILLS & UPGRADES",
    subtitle = "Available Kinetic Cores: ${upgrades.tokens}",
    screenTag = "skills_screen",
    onBack = onBack,
    trailingAction = {
      Row(
        modifier =
          Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ShadowSurface)
            .border(1.dp, if (upgrades.tokens > 0) ShadowCrimson else ShadowBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("CORES ", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
        Text("${upgrades.tokens}", style = MaterialTheme.typography.titleMedium, color = ShadowCrimson)
      }
    },
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        UpgradeCard("Sprint & Stamina", "Lv ${upgrades.speedLevel}/4 (+move speed & stamina)", upgrades.tokens > 0 && upgrades.speedLevel < 4) { onPurchase("speed") }
        UpgradeCard("Jump Hydraulics", "Lv ${upgrades.jumpLevel}/4 (+vertical clearance)", upgrades.tokens > 0 && upgrades.jumpLevel < 4) { onPurchase("jump") }
        UpgradeCard("Armor Plating", "Lv ${upgrades.defenseLevel}/4 (-6% incoming dmg/lv)", upgrades.tokens > 0 && upgrades.defenseLevel < 4) { onPurchase("defense") }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        UpgradeCard("Strike Power", "Lv ${upgrades.attackLevel}/4 (+melee & heavy impact)", upgrades.tokens > 0 && upgrades.attackLevel < 4) { onPurchase("attack") }
        UpgradeCard("Parry Reflex", "Lv ${upgrades.parryLevel}/4 (+parry counter window)", upgrades.tokens > 0 && upgrades.parryLevel < 4) { onPurchase("parry") }
        UpgradeCard("Vitality Plating", "Lv ${upgrades.healthLevel}/4 (+20 max HP/lv)", upgrades.tokens > 0 && upgrades.healthLevel < 4) { onPurchase("health") }
      }
    }
    UpgradeCard(
      "Aerial Double Jump",
      if (upgrades.doubleJumpUnlocked) "Unlocked — Mid-air directional twist active" else "1 Core — Unlocks mid-air second jump",
      upgrades.tokens > 0 && !upgrades.doubleJumpUnlocked,
    ) { onPurchase("double_jump") }
  }
}

@Composable
private fun UpgradeCard(title: String, subtitle: String, enabled: Boolean, onBuy: () -> Unit) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .background(ShadowSurface)
        .border(1.dp, ShadowBorder, RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = ShadowTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.width(8.dp))
    Button(
      onClick = onBuy,
      enabled = enabled,
      modifier = Modifier.height(48.dp),
      shape = RoundedCornerShape(8.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = ShadowCrimson,
          contentColor = Color.White,
          disabledContainerColor = ShadowSurfaceElevated,
          disabledContentColor = ShadowTextMuted,
        ),
    ) { Text("UPGRADE", style = MaterialTheme.typography.labelLarge) }
  }
}

@Composable
fun SettingsScreen(
  settings: GameSettings,
  onUpdate: ((GameSettings) -> GameSettings) -> Unit,
  onBack: () -> Unit,
) {
  var showHudEditor by remember { mutableStateOf(false) }

  Box(modifier = Modifier.fillMaxSize()) {
    MenuSubScreenScaffold(
      title = "SETTINGS",
      subtitle = "All audio, control, camera, and gameplay preferences apply and save immediately",
      screenTag = "settings_screen",
      onBack = onBack,
      trailingAction = {
        OutlinedButton(
          onClick = { onUpdate { GameSettings() } },
          modifier = Modifier.height(48.dp).testTag("settings_reset_button"),
          shape = RoundedCornerShape(8.dp),
        ) {
          Text("RESET DEFAULTS", style = MaterialTheme.typography.labelLarge, color = ShadowTextPrimary)
        }
      },
    ) {
      SettingsContent(
        settings = settings,
        onUpdate = onUpdate,
        onCustomizeHud = { showHudEditor = true },
      )
    }

    if (showHudEditor) {
      HudEditorOverlay(
        initialSettings = settings,
        onSave = { newLayout, newOpacity ->
          onUpdate {
            it.copy(
              hudLayout = newLayout,
              controlOpacity = newOpacity,
            )
          }
          showHudEditor = false
        },
        onCancel = { showHudEditor = false },
      )
    }
  }
}

@Composable
fun SettingsContent(
  settings: GameSettings,
  onUpdate: ((GameSettings) -> GameSettings) -> Unit,
  onCustomizeHud: (() -> Unit)? = null,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
    // Column 1: Gameplay & Display
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      SettingsGroupHeader("GAMEPLAY & DISPLAY")
      Text("DIFFICULTY", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Difficulty.entries.forEach { d ->
          TacticalChoicePill(
            label = d.label,
            selected = settings.difficulty == d,
            tag = "setting_difficulty_${d.name.lowercase()}",
            modifier = Modifier.weight(1f),
            onClick = { onUpdate { it.copy(difficulty = d) } },
          )
        }
      }
      Text("GRAPHICS QUALITY", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        GraphicsQuality.entries.forEach { q ->
          TacticalChoicePill(
            label = if (q == GraphicsQuality.MEDIUM) "Med" else q.label,
            selected = settings.graphicsQuality == q,
            tag = "setting_graphics_${q.name.lowercase()}",
            modifier = Modifier.weight(1f),
            onClick = { onUpdate { it.copy(graphicsQuality = q) } },
          )
        }
      }
      TacticalToggleSetting(
        label = "Combat Assist",
        checked = settings.combatAssist,
        tag = "toggle_combat_assist",
      ) { c -> onUpdate { it.copy(combatAssist = c) } }
      TacticalToggleSetting(
        label = "Reduced Shake",
        checked = settings.reducedScreenShake,
        tag = "toggle_reduced_shake",
      ) { c -> onUpdate { it.copy(reducedScreenShake = c) } }
      TacticalToggleSetting(
        label = "Subtitles",
        checked = settings.subtitlesEnabled,
        tag = "toggle_subtitles",
      ) { c -> onUpdate { it.copy(subtitlesEnabled = c) } }
    }

    // Column 2: Audio & Controls
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      SettingsGroupHeader("AUDIO & CONTROLS")
      if (onCustomizeHud != null) {
        Button(
          onClick = onCustomizeHud,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_customize_hud_button"),
          shape = RoundedCornerShape(8.dp),
          colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
        ) {
          Text("CUSTOMIZE HUD", style = MaterialTheme.typography.labelLarge)
        }
      }
      TacticalSliderSetting("Master Volume", settings.masterVolume, 0f..1f, tag = "slider_master_volume") { v -> onUpdate { it.copy(masterVolume = v) } }
      TacticalSliderSetting("SFX Volume", settings.sfxVolume, 0f..1f, tag = "slider_sfx_volume") { v -> onUpdate { it.copy(sfxVolume = v) } }
      TacticalSliderSetting("Music Volume", settings.musicVolume, 0f..1f, tag = "slider_music_volume") { v -> onUpdate { it.copy(musicVolume = v) } }
      TacticalSliderSetting("Control Size", settings.controlScale, 0.75f..1.35f, tag = "slider_control_scale") { v -> onUpdate { it.copy(controlScale = v) } }
      TacticalSliderSetting("Control Sens", settings.controlSensitivity, 0.6f..1.5f, tag = "slider_control_sensitivity") { v -> onUpdate { it.copy(controlSensitivity = v) } }
      TacticalSliderSetting("HUD Opacity", settings.controlOpacity, 0.35f..1f, tag = "slider_control_opacity") { v -> onUpdate { it.copy(controlOpacity = v) } }
    }

    // Column 3: Camera & System (Camera sliders positioned at top so always visible without scrolling)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      SettingsGroupHeader("CAMERA & SYSTEM")
      TacticalSliderSetting("Cam Distance", settings.cameraDistance, 0.78f..1.28f, tag = "slider_camera_distance") { v -> onUpdate { it.copy(cameraDistance = v) } }
      TacticalSliderSetting("Cam Sensitivity", settings.cameraSensitivity, 0.6f..1.5f, tag = "slider_camera_sensitivity") { v -> onUpdate { it.copy(cameraSensitivity = v) } }
      TacticalSliderSetting("Cam Shake", settings.cameraShakeIntensity, 0f..1.5f, tag = "slider_camera_shake") { v -> onUpdate { it.copy(cameraShakeIntensity = v) } }
      TacticalToggleSetting(
        label = "Haptic Feedback",
        checked = settings.hapticFeedback,
        tag = "toggle_haptics",
      ) { c -> onUpdate { it.copy(hapticFeedback = c) } }
      TacticalToggleSetting(
        label = "Physics Debug",
        checked = settings.debugPhysicsOverlay,
        tag = "toggle_physics_debug",
      ) { c -> onUpdate { it.copy(debugPhysicsOverlay = c) } }
    }
  }
}

@Composable
private fun SettingsGroupHeader(title: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(modifier = Modifier.size(width = 3.dp, height = 12.dp).background(ShadowCrimson))
    Text(title, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = ShadowTextPrimary)
  }
}

@Composable
private fun TacticalToggleSetting(
  label: String,
  checked: Boolean,
  tag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .testTag(tag)
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(ShadowSurface)
        .border(1.dp, if (checked) ShadowCrimson.copy(alpha = 0.7f) else ShadowBorder, RoundedCornerShape(8.dp))
        .clickable(role = Role.Switch) { onCheckedChange(!checked) }
        .padding(horizontal = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = ShadowTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Box(
      modifier =
        Modifier
          .clip(RoundedCornerShape(4.dp))
          .background(if (checked) ShadowCrimson.copy(alpha = 0.22f) else ShadowSurfaceElevated)
          .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
      Text(
        text = if (checked) "ON" else "OFF",
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
        color = if (checked) ShadowCrimson else ShadowTextMuted,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun TacticalChoicePill(
  label: String,
  selected: Boolean,
  tag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Box(
    modifier =
      modifier
        .height(48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) ShadowCrimson.copy(alpha = 0.22f) else ShadowSurface)
        .border(1.dp, if (selected) ShadowCrimson else ShadowBorder, RoundedCornerShape(8.dp))
        .clickable(role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 6.dp)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp, letterSpacing = 0.3.sp),
      color = if (selected) ShadowTextPrimary else ShadowTextSecondary,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun TacticalSliderSetting(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  tag: String,
  onChange: (Float) -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(ShadowSurface)
        .border(1.dp, ShadowBorderSubtle, RoundedCornerShape(8.dp))
        .padding(horizontal = 10.dp, vertical = 2.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = ShadowTextPrimary, maxLines = 1)
      Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = ShadowCrimson)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = range,
      colors =
        SliderDefaults.colors(
          thumbColor = ShadowCrimson,
          activeTrackColor = ShadowCrimson,
          inactiveTrackColor = ShadowBorder,
        ),
      modifier = Modifier.testTag(tag).height(24.dp),
    )
  }
}

@Composable
fun CreditsScreen(onBack: () -> Unit) {
  MenuSubScreenScaffold(
    title = "CREDITS",
    subtitle = "Production & authorship",
    screenTag = "credits_screen",
    onBack = onBack,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(ShadowSurface)
          .border(1.dp, ShadowBorder, RoundedCornerShape(12.dp))
          .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ShadowCrimson))
        Text(
          text = stringResource(R.string.branding_production),
          style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 3.sp),
          color = ShadowTextSecondary,
          textAlign = TextAlign.Center,
        )
      }
      Spacer(Modifier.height(10.dp))
      Text(
        text = stringResource(R.string.title_full),
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, letterSpacing = 3.sp),
        color = ShadowTextPrimary,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(10.dp))
      Box(
        modifier =
          Modifier
            .width(120.dp)
            .height(2.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, ShadowCrimson, Color.Transparent))),
      )
      Spacer(Modifier.height(12.dp))
      Text(
        text = stringResource(R.string.branding_created_by_label),
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 3.sp),
        color = ShadowTextMuted,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.branding_creator_name),
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, letterSpacing = 6.sp),
        color = ShadowTextPrimary,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        text = "${stringResource(R.string.branding_creator_credit)}  •  ${stringResource(R.string.branding_company_name)}",
        style = MaterialTheme.typography.bodyMedium,
        color = ShadowTextSecondary,
        textAlign = TextAlign.Center,
      )
    }

    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(ShadowCharcoal)
          .border(1.dp, ShadowBorderSubtle, RoundedCornerShape(12.dp))
          .padding(horizontal = 20.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text("ARCHITECTURE & SYSTEMS", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp), color = ShadowCrimson)
      Text(
        text = "Built natively for Android Landscape with Kotlin, Jetpack Compose, custom 2.5D perspective rendering, procedural IK stickman animation, combat & parkour physics, critically-damped camera tracking, and synthesized AudioTrack soundscapes.",
        style = MaterialTheme.typography.bodyMedium,
        color = ShadowTextSecondary,
      )
    }
  }
}

@Composable
fun ExitConfirmModal(
  onConfirmExit: () -> Unit,
  onDismiss: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color(0xD9030406))
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(24.dp)
        .testTag("exit_confirm_dialog"),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier =
        Modifier
          .widthIn(max = 420.dp)
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(ShadowSurface)
          .border(1.dp, ShadowBorder, RoundedCornerShape(12.dp)),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(Brush.horizontalGradient(listOf(ShadowCrimson, ShadowCrimsonDeep, Color.Transparent))),
      )
      Column(modifier = Modifier.padding(20.dp)) {
        Text(
          text = stringResource(R.string.exit_confirm_title),
          style = MaterialTheme.typography.headlineMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold),
          color = ShadowTextPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.exit_confirm_body),
          style = MaterialTheme.typography.bodyMedium,
          color = ShadowTextSecondary,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).height(48.dp).testTag("exit_cancel_button"),
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(stringResource(R.string.btn_cancel), style = MaterialTheme.typography.labelLarge, color = ShadowTextPrimary)
          }
          Button(
            onClick = onConfirmExit,
            modifier = Modifier.weight(1f).height(48.dp).testTag("exit_confirm_button"),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
          ) {
            Text(stringResource(R.string.btn_confirm_exit), style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }
  }
}
