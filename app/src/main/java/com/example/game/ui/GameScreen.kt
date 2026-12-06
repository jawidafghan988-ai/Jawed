package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.engine.GameEngine
import com.example.game.model.WeaponType
import com.example.game.renderer.WorldRenderer
import com.example.game.renderer.GameTextureLibrary
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowEmerald
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary

@Composable
fun GameScreen(
  engine: GameEngine,
  onExitToMenu: () -> Unit,
  textureLibrary: GameTextureLibrary? = null,
) {
  var hud by remember { mutableStateOf(engine.buildHudSnapshot()) }
  var frameTick by remember { mutableLongStateOf(0L) }
  var animTimeSec by remember { mutableFloatStateOf(0f) }
  var frameDt by remember { mutableFloatStateOf(1f / 60f) }
  var showPause by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showHudEditor by remember { mutableStateOf(false) }
  var showObjectives by remember { mutableStateOf(false) }
  var settingsVersion by remember { mutableLongStateOf(0L) }
  val focusRequester = remember { FocusRequester() }
  val haptic = LocalHapticFeedback.current

  BackHandler {
    if (showHudEditor) {
      showHudEditor = false
    } else {
      engine.input.resetAll()
      engine.isPaused = true
      showPause = true
    }
  }

  LaunchedEffect(showPause, showSettings, showHudEditor, hud.isDead, hud.isVictory) {
    if (showPause || showSettings || showHudEditor || hud.isDead || hud.isVictory) {
      engine.input.resetAll()
    }
  }

  // 60-120fps delta-time simulation loop decoupled from Compose HUD state
  LaunchedEffect(engine) {
    runCatching { focusRequester.requestFocus() }
    var lastNanos = withFrameNanos { it }
    var hudTimer = 0f
    while (true) {
      withFrameNanos { now ->
        val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastNanos = now
        frameDt = dt
        animTimeSec = (animTimeSec + dt) % 3600f
        engine.step(dt)
        frameTick = now
        hudTimer += dt
        if (hudTimer >= 0.06f) {
          hudTimer = 0f
          hud = engine.buildHudSnapshot()
        }
      }
    }
  }

  val currentSettings = remember(settingsVersion) { engine.saveData.settings }

  LaunchedEffect(hud.hapticPulseId) {
    if (hud.hapticPulseId > 0 && currentSettings.hapticFeedback) {
      runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
  }

  BoxWithConstraints(
    modifier =
      Modifier
        .fillMaxSize()
        .background(ShadowObsidian)
        .focusRequester(focusRequester)
        .focusable()
        .onPreviewKeyEvent { ev ->
          val down = ev.type == KeyEventType.KeyDown
          val up = ev.type == KeyEventType.KeyUp
          if (!down && !up) return@onPreviewKeyEvent false
          when (ev.key) {
            Key.A, Key.DirectionLeft -> { engine.input.moveLeft = down; true }
            Key.D, Key.DirectionRight -> { engine.input.moveRight = down; true }
            Key.W, Key.Spacebar -> {
              if (down) engine.input.triggerJump() else engine.input.releaseJump()
              true
            }
            Key.S, Key.DirectionDown -> { engine.input.crouch = down; true }
            Key.ShiftLeft, Key.ShiftRight -> { engine.input.sprint = down; true }
            Key.J -> { if (down) engine.input.triggerLightAttack(); true }
            Key.K -> { if (down) engine.input.triggerHeavyAttack(); true }
            Key.L -> { if (down) engine.input.triggerDodge(); true }
            Key.U -> { if (down) engine.input.triggerBlockStart() else engine.input.triggerBlockEnd(); true }
            Key.E -> { if (down) engine.input.triggerParkour(); true }
            Key.Q -> { if (down) engine.input.triggerWeaponAction(); true }
            Key.R -> { if (down) engine.input.triggerThrow(); true }
            else -> false
          }
        },
  ) {
    if (maxHeight > maxWidth) {
      Box(
        modifier = Modifier.fillMaxSize().background(ShadowObsidian).testTag("portrait_fallback_overlay"),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
          Icon(Icons.Filled.ScreenRotation, contentDescription = "Rotate to Landscape", tint = ShadowCyan, modifier = Modifier.size(48.dp))
          Spacer(Modifier.height(12.dp))
          Text("ROTATE DEVICE TO LANDSCAPE", style = MaterialTheme.typography.headlineMedium, color = ShadowCyan)
          Spacer(Modifier.height(6.dp))
          Text("SHADOW: THE LAST RUN requires horizontal 16:9+ landscape orientation.", style = MaterialTheme.typography.bodyMedium, color = ShadowTextSecondary)
        }
      }
      return@BoxWithConstraints
    }
    // 2.5D Game Viewport (full screen)
    Canvas(modifier = Modifier.fillMaxSize()) {
      @Suppress("UNUSED_VARIABLE")
      val tick = frameTick
      WorldRenderer.render(this, engine, animTimeSec, frameDt, textureLibrary)
    }

    // Multi-touch Landscape Controls (layered behind Top-Corners HUD so top bar stays unoccluded)
    if (!hud.introActive && !hud.isDead && !hud.isVictory && !showPause && !showSettings && !showHudEditor) {
      TouchControlsOverlay(
        input = engine.input,
        controlScale = currentSettings.controlScale,
        controlOpacity = currentSettings.controlOpacity,
        isEnergyEquipped = hud.weapon == WeaponType.ENERGY_WEAPON,
        throwableAmmo = hud.throwableAmmo,
        energyAmmo = hud.energyAmmo,
        interactionAvailable = hud.canInteract,
        hudLayout = currentSettings.hudLayout,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }

    // Landscape Top-Corners HUD
    val compactLandscape = maxWidth < 720.dp
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
          .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      // Top-Left: Chapter, Health, Stamina, Score, Weapon & Throwables
      Column(modifier = Modifier.widthIn(max = if (compactLandscape) 184.dp else 235.dp)) {
        Text(hud.chapterTitle.uppercase(), style = MaterialTheme.typography.labelSmall, color = ShadowCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("HP ${hud.hp.toInt()}/${hud.maxHp.toInt()}", style = MaterialTheme.typography.labelSmall, color = ShadowTextPrimary)
          Text("SCORE ${hud.score}", style = MaterialTheme.typography.labelSmall, color = ShadowAmber)
        }
        Spacer(Modifier.height(2.dp))
        LinearProgressIndicator(
          progress = { (hud.hp / hud.maxHp).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
          color = ShadowCrimson,
          trackColor = Color(0x881E293B),
        )
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
          progress = { (hud.stamina / hud.maxStamina).coerceIn(0f, 1f) },
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
          color = ShadowCyan,
          trackColor = Color(0x881E293B),
        )
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier =
              Modifier
                .heightIn(min = 32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ShadowSurface.copy(alpha = 0.84f))
                .border(1.dp, ShadowBorder, RoundedCornerShape(8.dp))
                .clickable {
                  engine.cycleWeapon()
                  hud = engine.buildHudSnapshot()
                }
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("hud_weapon_switch"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(hud.weapon.displayName.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color(hud.weapon.trailHex))
            if (hud.unlockedWeapons.size > 1) {
              Spacer(Modifier.width(4.dp))
              Icon(Icons.Filled.SwapHoriz, contentDescription = "Switch Weapon", tint = ShadowTextSecondary, modifier = Modifier.size(13.dp))
            }
          }
          if (hud.weapon == WeaponType.ENERGY_WEAPON) {
            Text("ARC ${hud.energyAmmo}/${hud.energyMaxAmmo}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFA855F7))
          }
          Text("CHG ${hud.throwableAmmo}", style = MaterialTheme.typography.labelSmall, color = ShadowAmber)
        }
      }

      // Top-Center: Compact Boss Bar or Brief Notice
      Column(
        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (hud.bossName != null) {
          Column(
            modifier =
              Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(ShadowObsidian.copy(alpha = 0.82f))
                .border(1.dp, ShadowCrimson.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(hud.bossName!!, style = MaterialTheme.typography.labelSmall, color = ShadowCrimson)
              if (hud.bossPhase == 2) {
                Text("OVERDRIVE", style = MaterialTheme.typography.labelSmall, color = ShadowAmber)
              }
            }
            Spacer(Modifier.height(2.dp))
            LinearProgressIndicator(
              progress = { (hud.bossHp / hud.bossMaxHp).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
              color = ShadowCrimson,
              trackColor = Color(0xFF1E293B),
            )
          }
        }

        val storyText = if (currentSettings.subtitlesEnabled) hud.storyNotice else null
        val bannerTitle = hud.checkpointNotice ?: if (storyText != null) "ENCRYPTED LOG" else if (hud.bossName == null) hud.tutorialHeadline else null
        val bannerDetail = if (hud.checkpointNotice != null) null else storyText ?: if (hud.bossName == null) hud.tutorialDetail else null
        if (bannerTitle != null && !hud.introActive) {
          Spacer(Modifier.height(4.dp))
          Column(
            modifier =
              Modifier
                .widthIn(max = 360.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ShadowObsidian.copy(alpha = 0.78f))
                .border(1.dp, ShadowCyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(bannerTitle, style = MaterialTheme.typography.labelSmall, color = ShadowCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (bannerDetail != null) {
              Text(bannerDetail, style = MaterialTheme.typography.labelSmall, color = ShadowTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
          }
        }

        if (hud.interactionHint != null && !hud.introActive) {
          Spacer(Modifier.height(4.dp))
          Text(
            text = hud.interactionHint!!,
            style = MaterialTheme.typography.labelSmall,
            color = ShadowAmber,
            modifier =
              Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(ShadowObsidian.copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }

      // Top-Right: Objectives Pill + Collectibles + Combo + Restart & Pause
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(horizontalAlignment = Alignment.End) {
          Row(
            modifier =
              Modifier
                .widthIn(max = if (compactLandscape) 168.dp else 220.dp)
                .heightIn(min = 32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ShadowSurface.copy(alpha = 0.82f))
                .border(1.dp, ShadowBorder, RoundedCornerShape(8.dp))
                .clickable { showObjectives = !showObjectives }
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("hud_objectives_toggle"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              hud.objective,
              style = MaterialTheme.typography.labelSmall,
              color = ShadowCyan,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(6.dp))
            Text("${hud.collectedCount}/${hud.totalCollectibles}", style = MaterialTheme.typography.labelSmall, color = ShadowAmber, maxLines = 1)
          }

          if (showObjectives) {
            Spacer(Modifier.height(4.dp))
            Column(
              modifier =
                Modifier
                  .widthIn(max = 260.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(ShadowObsidian.copy(alpha = 0.9f))
                  .border(1.dp, ShadowBorder, RoundedCornerShape(8.dp))
                  .padding(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              hud.objectives.forEach { obj ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = if (obj.completed) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (obj.completed) ShadowEmerald else ShadowTextSecondary,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(obj.title, style = MaterialTheme.typography.labelSmall, color = if (obj.completed) ShadowEmerald else ShadowTextPrimary)
                }
              }
            }
          }

          if (hud.comboCount > 1) {
            Spacer(Modifier.height(2.dp))
            Text("${hud.comboCount}x COMBO", style = MaterialTheme.typography.titleMedium, color = ShadowAmber)
          }
        }

        IconButton(
          onClick = {
            engine.respawnAtCheckpoint()
            hud = engine.buildHudSnapshot()
          },
          modifier =
            Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(ShadowSurface.copy(alpha = 0.82f))
              .testTag("hud_quick_restart_button"),
        ) {
          Icon(Icons.Filled.Refresh, contentDescription = "Restart Checkpoint", tint = ShadowTextPrimary)
        }
        IconButton(
          onClick = {
            engine.input.resetAll()
            engine.isPaused = true
            showPause = true
          },
          modifier =
            Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(ShadowSurface.copy(alpha = 0.82f))
              .testTag("hud_pause_button"),
        ) {
          Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = ShadowTextPrimary)
        }
      }
    }

    // Opening Cinematic Briefing Overlay (Short & Skippable)
    if (hud.introActive && !showPause) {
      val slide =
        engine.introSlides.getOrNull(hud.introStep)
          ?: (hud.chapterTitle.uppercase() to "Breach security and reach the extraction point.")
      val title = slide.first
      val body = if (currentSettings.subtitlesEnabled) slide.second else "Subtitles muted in Settings. Tap DEPLOY to begin."
      Row(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ShadowObsidian.copy(alpha = 0.92f))
            .border(1.dp, ShadowCyan.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(title, style = MaterialTheme.typography.titleMedium, color = ShadowCyan)
          Spacer(Modifier.height(3.dp))
          Text(body, style = MaterialTheme.typography.bodyMedium, color = ShadowTextPrimary)
        }
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { engine.skipIntro(); hud = engine.buildHudSnapshot() },
            modifier = Modifier.height(48.dp).testTag("intro_skip_button"),
          ) { Text("SKIP", style = MaterialTheme.typography.labelLarge) }
          Button(
            onClick = { engine.advanceIntro(); hud = engine.buildHudSnapshot() },
            modifier = Modifier.height(48.dp).testTag("intro_next_button"),
            colors = ButtonDefaults.buttonColors(containerColor = ShadowCyan, contentColor = ShadowObsidian),
          ) { Text(if (hud.introStep < (engine.introSlides.size - 1).coerceAtLeast(0)) "NEXT" else "DEPLOY", style = MaterialTheme.typography.labelLarge) }
        }
      }
    }

    // Overlays
    if (showHudEditor) {
      HudEditorOverlay(
        initialSettings = engine.saveData.settings,
        onSave = { newLayout, newOpacity ->
          engine.updateSettings {
            it.copy(
              hudLayout = newLayout,
              controlOpacity = newOpacity,
            )
          }
          settingsVersion++
          showHudEditor = false
        },
        onCancel = { showHudEditor = false },
      )
    } else if (showSettings) {
      SettingsModal(
        settings = engine.saveData.settings,
        onUpdate = { fn ->
          engine.updateSettings(fn)
          settingsVersion++
        },
        onCustomizeHud = {
          engine.input.resetAll()
          showHudEditor = true
        },
        onDismiss = { showSettings = false },
      )
    } else if (showPause) {
      PauseModal(
        chapterTitle = hud.chapterTitle,
        objectives = hud.objectives,
        onResume = {
          showPause = false
          engine.input.resetAll()
          engine.isPaused = false
          hud = engine.buildHudSnapshot()
        },
        onRestartCheckpoint = {
          showPause = false
          engine.respawnAtCheckpoint()
          hud = engine.buildHudSnapshot()
        },
        onRestartChapter = {
          showPause = false
          engine.startChapter(hud.chapterIndex, fromCheckpoint = false)
          hud = engine.buildHudSnapshot()
        },
        onOpenSettings = { showSettings = true },
        onCustomizeHud = {
          engine.input.resetAll()
          showHudEditor = true
        },
        onMainMenu = {
          showPause = false
          engine.input.resetAll()
          onExitToMenu()
        },
      )
    } else if (hud.isDead) {
      DeathModal(
        onRespawnCheckpoint = {
          engine.respawnAtCheckpoint()
          hud = engine.buildHudSnapshot()
        },
        onRestartChapter = {
          engine.startChapter(hud.chapterIndex, fromCheckpoint = false)
          hud = engine.buildHudSnapshot()
        },
        onMainMenu = onExitToMenu,
      )
    } else if (hud.isVictory) {
      VictoryModal(
        hud = hud,
        onNextChapter = {
          engine.startChapter((hud.chapterIndex + 1).coerceAtMost(8), fromCheckpoint = false)
          hud = engine.buildHudSnapshot()
        },
        onReplay = {
          engine.startChapter(hud.chapterIndex, fromCheckpoint = false)
          hud = engine.buildHudSnapshot()
        },
        onMainMenu = onExitToMenu,
      )
    }
  }
}
