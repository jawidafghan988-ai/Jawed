package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.game.model.GameSettings
import com.example.game.model.HudSnapshot
import com.example.game.model.MissionObjective
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCrimsonDeep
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
          .widthIn(max = 760.dp)
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(ShadowSurface)
          .border(1.dp, ShadowBorder, RoundedCornerShape(12.dp)),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(Brush.horizontalGradient(listOf(ShadowCrimson, ShadowCrimsonDeep, Color.Transparent))),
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
  onCustomizeHud: () -> Unit = {},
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
      OutlinedButton(
        onClick = onCustomizeHud,
        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_customize_hud_button"),
      ) { Text("CUSTOMIZE HUD", style = MaterialTheme.typography.labelLarge, color = ShadowCyan) }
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
fun SettingsModal(
  settings: GameSettings,
  onUpdate: ((GameSettings) -> GameSettings) -> Unit,
  onCustomizeHud: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  ModalScrim(onDismiss = onDismiss) {
    Row(
      modifier = Modifier.fillMaxWidth().testTag("settings_modal"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text("SETTINGS", style = MaterialTheme.typography.headlineMedium, color = ShadowTextPrimary)
        Text("Changes apply and save immediately", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
          onClick = { onUpdate { GameSettings() } },
          modifier = Modifier.height(48.dp).testTag("settings_reset_button"),
        ) {
          Text("RESET", style = MaterialTheme.typography.labelLarge, color = ShadowTextPrimary)
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp).testTag("settings_close_button")) {
          Icon(Icons.Filled.Close, contentDescription = "Close", tint = ShadowTextPrimary)
        }
      }
    }
    Spacer(Modifier.height(6.dp))
    SettingsContent(settings = settings, onUpdate = onUpdate, onCustomizeHud = onCustomizeHud)
  }
}

