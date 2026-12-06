package com.example.game.ui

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.model.PlayerState
import com.example.game.model.SaveData
import com.example.game.renderer.StickmanRig
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary
import kotlin.math.sin

@Composable
fun MainMenuScreen(
  saveData: SaveData,
  onNewGame: () -> Unit,
  onContinue: () -> Unit,
  onOpenChapters: () -> Unit,
  onOpenWeapons: () -> Unit,
  onOpenSkills: () -> Unit,
  onOpenSettings: () -> Unit,
  onOpenCredits: () -> Unit,
) {
  var animSec by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    var last = withFrameNanos { it }
    while (true) {
      withFrameNanos { now ->
        val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
        last = now
        animSec += dt
      }
    }
  }

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(listOf(Color(0xFF04060A), Color(0xFF0A0F1A), Color(0xFF111827))),
        ),
  ) {
    // Full-screen animated 2.5D rooftop backdrop focused on the right half
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // Atmospheric crimson moon & tactical backlight
      val moonCenter = Offset(w * 0.78f, h * 0.24f)
      drawCircle(
        brush = Brush.radialGradient(listOf(ShadowCrimson.copy(alpha = 0.28f), Color.Transparent), center = moonCenter, radius = h * 0.62f),
        radius = h * 0.62f,
        center = moonCenter,
      )
      drawCircle(Color(0xFFE2E8F0).copy(alpha = 0.85f), radius = h * 0.075f, center = moonCenter)

      // Distant city silhouette towers
      val towerHeights = floatArrayOf(0.45f, 0.62f, 0.38f, 0.72f, 0.50f, 0.66f, 0.42f, 0.58f)
      val startX = w * 0.46f
      val spanW = (w - startX) / towerHeights.size
      for (i in towerHeights.indices) {
        val bx = startX + i * spanW
        val bh = h * towerHeights[i]
        drawRect(Color(0xFF080C14), topLeft = Offset(bx, h - bh), size = Size(spanW * 0.92f, bh))
        if (i % 2 == 1) {
          drawCircle(ShadowCrimson.copy(alpha = 0.55f + 0.35f * sin(animSec * 3f + i)), radius = 3.5f, center = Offset(bx + spanW * 0.45f, h - bh - 12f))
        }
      }

      // Main foreground rooftop ledge
      val roofY = h * 0.78f
      drawRect(Color(0xFF0B101B), topLeft = Offset(w * 0.56f, roofY), size = Size(w * 0.44f, h - roofY))
      drawLine(ShadowCrimson.copy(alpha = 0.85f), Offset(w * 0.56f, roofY), Offset(w, roofY), strokeWidth = 3.5f)
      drawLine(ShadowCyan.copy(alpha = 0.35f), Offset(w * 0.56f, roofY + 6f), Offset(w, roofY + 6f), strokeWidth = 1.5f)

      // Protagonist silhouette with current equipped weapon & flowing scarf
      val pose = StickmanRig.poseForPlayer(PlayerState.IDLE, animSec, 0f, 0f, saveData.equippedWeapon)
      val ppm = (h / 3.2f).coerceAtLeast(48f)
      StickmanRig.drawStickman(
        scope = this,
        worldX = 0f,
        worldY = 0f,
        facingRight = false,
        pose = pose,
        scale = 1.08f,
        pixelsPerMeter = ppm,
        project = { wx, wy, _ -> Offset(w * 0.78f + wx * ppm, roofY - wy * ppm) },
        rimColor = ShadowCyan,
        coreColor = Color(0xFF030508),
        weapon = saveData.equippedWeapon,
        drawScarf = true,
        velX = 1.8f,
        timeSec = animSec,
      )

      // Subtle atmospheric rain streaks
      for (i in 0 until 28) {
        val rx = ((i * 97f + animSec * 150f) % (w + 100f)) - 50f
        val ry = ((i * 151f + animSec * 720f) % (h + 80f)) - 40f
        drawLine(Color(0x1EBAE6FD), Offset(rx, ry), Offset(rx - 6f, ry + 18f), strokeWidth = 1.2f)
      }
    }

    // Left Tactical Command Column
    Row(
      modifier =
        Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 24.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(0.61f).fillMaxHeight().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
              modifier =
                Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(ShadowCrimson.copy(alpha = 0.18f))
                  .border(1.dp, ShadowCrimson.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                  .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
              Text(stringResource(R.string.subtitle_tagline), style = MaterialTheme.typography.labelSmall, color = ShadowCrimson)
            }
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.title_full),
            style = MaterialTheme.typography.headlineMedium,
            color = ShadowTextPrimary,
          )
          Spacer(Modifier.height(2.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = "LOADOUT: ${saveData.equippedWeapon.displayName.uppercase()}",
              style = MaterialTheme.typography.labelSmall,
              color = Color(saveData.equippedWeapon.trailHex),
            )
            if (saveData.bestScore > 0 || saveData.upgrades.tokens > 0) {
              Text(
                text = "BEST ${saveData.bestScore}  •  CORES ${saveData.upgrades.tokens}",
                style = MaterialTheme.typography.labelSmall,
                color = ShadowAmber,
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            if (saveData.hasActiveRun) {
              Button(
                onClick = onContinue,
                modifier = Modifier.weight(1f).height(48.dp).testTag("menu_continue_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
              ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.btn_continue), style = MaterialTheme.typography.titleMedium)
              }
            }

            Button(
              onClick = onNewGame,
              modifier = Modifier.weight(1f).height(48.dp).testTag("menu_new_game_button"),
              shape = RoundedCornerShape(10.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = if (saveData.hasActiveRun) ShadowSurface else ShadowCrimson,
                  contentColor = Color.White,
                ),
            ) {
              Icon(if (saveData.hasActiveRun) Icons.Filled.Refresh else Icons.Filled.PlayArrow, contentDescription = null)
              Spacer(Modifier.width(6.dp))
              Text(stringResource(R.string.btn_new_game), style = MaterialTheme.typography.titleMedium)
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            MenuTileButton(
              tag = "menu_chapters_button",
              icon = Icons.Filled.Map,
              label = stringResource(R.string.btn_chapters),
              accent = ShadowCyan,
              modifier = Modifier.weight(1f),
              onClick = onOpenChapters,
            )
            MenuTileButton(
              tag = "menu_weapons_button",
              icon = Icons.Filled.Shield,
              label = stringResource(R.string.btn_weapons),
              accent = ShadowCrimson,
              modifier = Modifier.weight(1f),
              onClick = onOpenWeapons,
            )
            MenuTileButton(
              tag = "menu_skills_button",
              icon = Icons.Filled.Bolt,
              label = "${stringResource(R.string.btn_skills)} (${saveData.upgrades.tokens})",
              accent = ShadowAmber,
              modifier = Modifier.weight(1f),
              onClick = onOpenSkills,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            MenuTileButton(
              tag = "menu_settings_button",
              icon = Icons.Filled.Settings,
              label = stringResource(R.string.btn_settings),
              accent = ShadowCyan,
              modifier = Modifier.weight(1f),
              onClick = onOpenSettings,
            )
            MenuTileButton(
              tag = "menu_credits_button",
              icon = Icons.Filled.Info,
              label = stringResource(R.string.btn_credits),
              accent = ShadowTextSecondary,
              modifier = Modifier.weight(1f),
              onClick = onOpenCredits,
            )
          }
        }

        Text(
          text = "LANDSCAPE PROTOCOL • 8 CHAPTERS • UNLOCKED ${saveData.unlockedChapters.size}/8 • ARSENAL ${saveData.unlockedWeapons.size}/5",
          style = MaterialTheme.typography.labelSmall,
          color = ShadowTextSecondary,
        )
      }

      Spacer(Modifier.weight(0.39f))
    }
  }
}

@Composable
private fun MenuTileButton(
  tag: String,
  icon: ImageVector,
  label: String,
  modifier: Modifier = Modifier,
  accent: Color = ShadowCyan,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      modifier
        .height(48.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(ShadowSurface.copy(alpha = 0.90f))
        .border(1.dp, ShadowBorder, RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
    Spacer(Modifier.width(4.dp))
    Text(
      label,
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp, letterSpacing = 0.5.sp),
      color = ShadowTextPrimary,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
