package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.data.LevelData
import com.example.game.model.PlayerState
import com.example.game.model.SaveData
import com.example.game.renderer.StickmanRig
import com.example.game.renderer.GameTextureLibrary
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowBorderSubtle
import com.example.ui.theme.ShadowCharcoal
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCrimsonDeep
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowSurfaceElevated
import com.example.ui.theme.ShadowSurfacePressed
import com.example.ui.theme.ShadowTextMuted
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
  onRequestExit: () -> Unit,
  textureLibrary: GameTextureLibrary? = null,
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

  val totalChapters = LevelData.chapters.size
  val continueHighlighted = saveData.hasActiveRun

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(listOf(ShadowObsidian, ShadowCharcoal, Color(0xFF10131A))),
        )
        .testTag("main_menu_screen"),
  ) {
    // Full-screen atmospheric 2.5D rooftop stage anchored on the right
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height

      // Restrained crimson eclipse backlight behind silhouette
      val moonCenter = Offset(w * 0.78f, h * 0.25f)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(ShadowCrimsonDeep.copy(alpha = 0.34f), Color.Transparent),
            center = moonCenter,
            radius = h * 0.68f,
          ),
        radius = h * 0.68f,
        center = moonCenter,
      )
      drawCircle(
        color = Color(0xFFDDE3EC).copy(alpha = 0.78f),
        radius = h * 0.068f,
        center = moonCenter,
      )
      drawCircle(
        color = ShadowCrimson.copy(alpha = 0.22f),
        radius = h * 0.088f,
        center = moonCenter,
      )

      // Distant city silhouette towers (minimal monochrome obsidian layers)
      val towerHeights = floatArrayOf(0.42f, 0.60f, 0.36f, 0.70f, 0.48f, 0.64f, 0.40f, 0.54f)
      val startX = w * 0.44f
      val spanW = (w - startX) / towerHeights.size
      for (i in towerHeights.indices) {
        val bx = startX + i * spanW
        val bh = h * towerHeights[i]
        drawRect(Color(0xFF07090E), topLeft = Offset(bx, h - bh), size = Size(spanW * 0.92f, bh))
        if (i % 2 == 1) {
          drawCircle(
            color = ShadowCrimson.copy(alpha = 0.42f + 0.32f * sin(animSec * 2.6f + i)),
            radius = 3.2f,
            center = Offset(bx + spanW * 0.45f, h - bh - 11f),
          )
        }
      }

      // Main foreground rooftop ledge with crisp crimson rim
      val roofY = h * 0.79f
      drawRect(Color(0xFF0A0D14), topLeft = Offset(w * 0.52f, roofY), size = Size(w * 0.48f, h - roofY))
      drawLine(ShadowCrimson.copy(alpha = 0.80f), Offset(w * 0.52f, roofY), Offset(w, roofY), strokeWidth = 3f)
      drawLine(Color(0xFF283244), Offset(w * 0.52f, roofY + 5f), Offset(w, roofY + 5f), strokeWidth = 1f)

      // Protagonist silhouette with restrained silver/crimson rim and equipped weapon
      val pose = StickmanRig.poseForPlayer(PlayerState.IDLE, animSec, 0f, 0f, saveData.equippedWeapon)
      val ppm = (h / 3.15f).coerceAtLeast(48f)
      StickmanRig.drawStickman(
        scope = this,
        worldX = 0f,
        worldY = 0f,
        facingRight = false,
        pose = pose,
        scale = 1.08f,
        pixelsPerMeter = ppm,
        project = { wx, wy, _ -> Offset(w * 0.78f + wx * ppm, roofY - wy * ppm) },
        rimColor = Color(0xFFCBD5E1),
        coreColor = Color(0xFF030406),
        weapon = saveData.equippedWeapon,
        drawScarf = true,
        velX = 1.5f,
        timeSec = animSec,
        textureLibrary = textureLibrary,
      )

      // Subtle atmospheric rain streaks in cool slate
      for (i in 0 until 24) {
        val rx = ((i * 107f + animSec * 145f) % (w + 100f)) - 50f
        val ry = ((i * 163f + animSec * 680f) % (h + 80f)) - 40f
        drawLine(Color(0x18CBD5E1), Offset(rx, ry), Offset(rx - 5.5f, ry + 16f), strokeWidth = 1.1f)
      }

      // Left-side vignette scrim so command menu stays razor-sharp against skyline
      drawRect(
        brush =
          Brush.horizontalGradient(
            0.0f to ShadowObsidian.copy(alpha = 0.94f),
            0.46f to ShadowObsidian.copy(alpha = 0.82f),
            0.72f to Color.Transparent,
          ),
      )
    }

    // Left Command Column
    Row(
      modifier =
        Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 24.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier =
          Modifier
            .weight(0.56f)
            .widthIn(max = 460.dp)
            .fillMaxHeight()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Brand & Title Lockup
        Column {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Image(
              painter = painterResource(R.drawable.ic_shadow_blade),
              contentDescription = null,
              modifier = Modifier.size(24.dp),
            )
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ShadowCrimson))
            Text(
              text = stringResource(R.string.branding_production),
              style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
              color = ShadowTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.title_primary),
            style =
              MaterialTheme.typography.displayLarge.copy(
                fontFamily = RajdhaniFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 40.sp,
                lineHeight = 40.sp,
                letterSpacing = 6.sp,
              ),
            color = ShadowTextPrimary,
            maxLines = 1,
          )
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.width(26.dp).height(2.dp).background(ShadowCrimson))
            Text(
              text = stringResource(R.string.title_subtitle),
              style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 3.5.sp),
              color = ShadowTextSecondary,
              maxLines = 1,
            )
          }
          Spacer(Modifier.height(6.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = "LOADOUT // ${saveData.equippedWeapon.displayName.uppercase()}",
              style = MaterialTheme.typography.labelSmall,
              color = ShadowTextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (saveData.bestScore > 0 || saveData.upgrades.tokens > 0) {
              Text(
                text = "BEST ${saveData.bestScore}  •  CORES ${saveData.upgrades.tokens}",
                style = MaterialTheme.typography.labelSmall,
                color = ShadowCrimson,
                maxLines = 1,
              )
            }
          }
        }

        // Primary Stack
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryMenuButton(
              tag = "menu_continue_button",
              label = stringResource(R.string.btn_continue),
              sublabel =
                if (continueHighlighted) {
                  "CH 0${saveData.currentChapter}"
                } else {
                  "NO RUN"
                },
              icon = Icons.Filled.PlayArrow,
              isPrimary = continueHighlighted,
              enabled = continueHighlighted,
              modifier = Modifier.weight(1f),
              onClick = onContinue,
            )

            PrimaryMenuButton(
              tag = "menu_new_game_button",
              label = stringResource(R.string.btn_new_game),
              sublabel = "CH 01",
              icon = if (continueHighlighted) Icons.Filled.Refresh else Icons.Filled.PlayArrow,
              isPrimary = !continueHighlighted,
              enabled = true,
              modifier = Modifier.weight(1f),
              onClick = onNewGame,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PrimaryMenuButton(
              tag = "menu_chapters_button",
              label = stringResource(R.string.btn_chapters),
              sublabel = "${saveData.unlockedChapters.size}/$totalChapters",
              icon = Icons.Filled.Map,
              isPrimary = false,
              enabled = true,
              modifier = Modifier.weight(1f),
              onClick = onOpenChapters,
            )

            PrimaryMenuButton(
              tag = "menu_settings_button",
              label = stringResource(R.string.btn_settings),
              sublabel = saveData.settings.difficulty.label.uppercase(),
              icon = Icons.Filled.Settings,
              isPrimary = false,
              enabled = true,
              modifier = Modifier.weight(1f),
              onClick = onOpenSettings,
            )
          }

          // Secondary Action Strip
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            SecondaryMenuTile(
              tag = "menu_weapons_button",
              icon = Icons.Filled.Shield,
              label = stringResource(R.string.btn_weapons),
              modifier = Modifier.weight(1f),
              onClick = onOpenWeapons,
            )
            SecondaryMenuTile(
              tag = "menu_skills_button",
              icon = Icons.Filled.Bolt,
              label =
                if (saveData.upgrades.tokens > 0) {
                  "${stringResource(R.string.btn_skills)} (${saveData.upgrades.tokens})"
                } else {
                  stringResource(R.string.btn_skills)
                },
              badgeActive = saveData.upgrades.tokens > 0,
              modifier = Modifier.weight(1f),
              onClick = onOpenSkills,
            )
            SecondaryMenuTile(
              tag = "menu_credits_button",
              icon = Icons.Filled.Info,
              label = stringResource(R.string.btn_credits),
              modifier = Modifier.weight(1f),
              onClick = onOpenCredits,
            )
            SecondaryMenuTile(
              tag = "menu_exit_button",
              icon = Icons.AutoMirrored.Filled.ExitToApp,
              label = stringResource(R.string.btn_exit),
              modifier = Modifier.weight(0.85f),
              onClick = onRequestExit,
            )
          }
        }

        // Restrained footer metadata
        Text(
          text = "${stringResource(R.string.branding_creator_credit).uppercase()}  •  UNLOCKED ${saveData.unlockedChapters.size}/$totalChapters  •  ARSENAL ${saveData.unlockedWeapons.size}/5",
          style = MaterialTheme.typography.labelSmall,
          color = ShadowTextMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(Modifier.weight(0.44f))
    }
  }
}

@Composable
private fun PrimaryMenuButton(
  tag: String,
  label: String,
  sublabel: String,
  icon: ImageVector,
  isPrimary: Boolean,
  enabled: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val focused by interactionSource.collectIsFocusedAsState()

  val bg =
    when {
      !enabled -> ShadowCharcoal.copy(alpha = 0.65f)
      isPrimary && pressed -> ShadowCrimsonDeep
      isPrimary -> ShadowCrimson
      pressed -> ShadowSurfacePressed
      else -> ShadowSurface.copy(alpha = 0.94f)
    }

  val borderColor =
    when {
      !enabled -> ShadowBorderSubtle
      isPrimary && focused -> ShadowTextPrimary
      isPrimary -> ShadowCrimson
      pressed || focused -> ShadowCrimson
      else -> ShadowBorder
    }

  val textColor =
    when {
      !enabled -> ShadowTextMuted
      else -> ShadowTextPrimary
    }

  val subColor =
    when {
      !enabled -> ShadowTextMuted
      isPrimary -> Color.White.copy(alpha = 0.85f)
      else -> ShadowTextSecondary
    }

  Row(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(bg)
        .border(1.dp, borderColor, RoundedCornerShape(10.dp))
        .focusable(enabled = enabled, interactionSource = interactionSource)
        .clickable(
          enabled = enabled,
          interactionSource = interactionSource,
          indication = null,
          role = Role.Button,
          onClick = onClick,
        )
        .semantics { if (!enabled) disabled() }
        .padding(horizontal = 12.dp, vertical = 8.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (!enabled) ShadowTextMuted else if (isPrimary) Color.White else ShadowCrimson,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = RajdhaniFontFamily, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
        color = textColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(Modifier.width(6.dp))
    Text(
      text = sublabel,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = subColor,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
private fun SecondaryMenuTile(
  tag: String,
  icon: ImageVector,
  label: String,
  badgeActive: Boolean = false,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val focused by interactionSource.collectIsFocusedAsState()

  val bg = if (pressed) ShadowSurfacePressed else ShadowSurfaceElevated.copy(alpha = 0.88f)
  val border = if (pressed || focused) ShadowCrimson else if (badgeActive) ShadowCrimson.copy(alpha = 0.55f) else ShadowBorderSubtle

  Row(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(bg)
        .border(1.dp, border, RoundedCornerShape(8.dp))
        .focusable(interactionSource = interactionSource)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          role = Role.Button,
          onClick = onClick,
        )
        .padding(horizontal = 6.dp, vertical = 6.dp)
        .testTag(tag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (badgeActive || pressed || focused) ShadowCrimson else ShadowTextSecondary,
      modifier = Modifier.size(15.dp),
    )
    Spacer(Modifier.width(4.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, letterSpacing = 0.6.sp),
      color = ShadowTextPrimary,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
