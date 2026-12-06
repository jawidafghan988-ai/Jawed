package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.ControlLayoutPreset
import com.example.game.model.CustomHudLayout
import com.example.game.model.GameSettings
import com.example.game.model.HudControlId
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCharcoal
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCrimsonDeep
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowSurfaceElevated
import com.example.ui.theme.ShadowTextMuted
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary

@Composable
fun HudEditorOverlay(
  initialSettings: GameSettings,
  onSave: (CustomHudLayout, Float) -> Unit,
  onCancel: () -> Unit,
) {
  BackHandler(onBack = onCancel)

  var draftLayout by remember(initialSettings) { mutableStateOf(initialSettings.hudLayout.sanitized()) }
  var draftOpacity by remember(initialSettings) { mutableFloatStateOf(initialSettings.controlOpacity.coerceIn(0.35f, 1.0f)) }
  var selectedId by remember { mutableStateOf(HudControlId.ATTACK) }
  var showResetConfirm by remember { mutableStateOf(false) }

  val latestLayout by rememberUpdatedState(draftLayout)
  val selectedConfig = draftLayout.configFor(selectedId)
  val density = LocalDensity.current

  BoxWithConstraints(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color(0xEB05070B))
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .testTag("hud_editor_overlay"),
  ) {
    val boxW = maxWidth
    val boxH = maxHeight
    val fitH = if (boxH < 395.dp) (boxH.value / 395f).coerceIn(0.84f, 1.0f) else 1.0f
    val fitW = if (boxW < 685.dp) (boxW.value / 685f).coerceIn(0.80f, 1.0f) else 1.0f
    val fitScale = minOf(fitH, fitW)
    val clampedGlobalScale = initialSettings.controlScale.coerceIn(0.75f, 1.35f)

    // Subtle Blueprint Grid Backdrop & Playfield Safe Frame
    Canvas(modifier = Modifier.fillMaxSize()) {
      val step = 48.dp.toPx()
      var gx = step
      while (gx < size.width) {
        drawLine(Color(0x1622D3EE), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
        gx += step
      }
      var gy = step
      while (gy < size.height) {
        drawLine(Color(0x1622D3EE), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
        gy += step
      }
      val topReserveY = 98.dp.toPx().coerceAtMost(size.height * 0.40f)
      drawLine(Color(0x44D91E36), Offset(0f, topReserveY), Offset(size.width, topReserveY), strokeWidth = 2f)
    }

    // Live Draggable Preview Controls (all 11 controls accessible for customization)
    HudControlId.entries.forEach { id ->
      val cfg = draftLayout.configFor(id)
      val sizeDp = (id.baseDp * clampedGlobalScale * cfg.scale * fitScale)
        .coerceIn(if (id == HudControlId.JOYSTICK) 92f else 48f, if (id == HudControlId.JOYSTICK) 156f else 94f)
        .dp
      val half = sizeDp * 0.5f
      val minCenterX = 8.dp + half
      val maxCenterX = (boxW - 8.dp - half).coerceAtLeast(minCenterX)
      val minCenterY = (98.dp + half).coerceAtMost((boxH - 8.dp - half).coerceAtLeast(half))
      val maxCenterY = (boxH - 6.dp - half).coerceAtLeast(minCenterY)

      val cx = (boxW * cfg.posXRatio).coerceIn(minCenterX, maxCenterX)
      val cy = (boxH * cfg.posYRatio).coerceIn(minCenterY, maxCenterY)
      val isSelected = id == selectedId

      val itemAlpha = if (cfg.visible) draftOpacity else 0.40f
      val borderColor =
        when {
          isSelected -> ShadowCrimson
          cfg.visible -> ShadowCyan.copy(alpha = 0.65f)
          else -> ShadowBorder
        }
      val shape = if (id == HudControlId.JOYSTICK || id == HudControlId.ATTACK || id == HudControlId.JUMP || id == HudControlId.BLOCK || id == HudControlId.SPRINT) CircleShape else RoundedCornerShape(14.dp)

      Box(
        modifier =
          Modifier
            .offset(x = cx - half, y = cy - half)
            .size(sizeDp)
            .alpha(itemAlpha)
            .clip(shape)
            .background(if (isSelected) ShadowCrimson.copy(alpha = 0.28f) else ShadowSurface.copy(alpha = 0.85f))
            .border(width = if (isSelected) 2.5.dp else 1.4.dp, color = borderColor, shape = shape)
            .testTag("editor_item_${id.tag}")
            .clickable { selectedId = id }
            .pointerInput(id, boxW, boxH, sizeDp) {
              val wPx = with(density) { boxW.toPx().coerceAtLeast(1f) }
              val hPx = with(density) { boxH.toPx().coerceAtLeast(1f) }
              val minRx = with(density) { minCenterX.toPx() } / wPx
              val maxRx = with(density) { maxCenterX.toPx() } / wPx
              val minRy = with(density) { minCenterY.toPx() } / hPx
              val maxRy = with(density) { maxCenterY.toPx() } / hPx
              detectDragGestures(
                onDragStart = { selectedId = id },
                onDrag = { change, dragAmount ->
                  change.consume()
                  val cur = latestLayout.configFor(id)
                  val nextX = (cur.posXRatio + dragAmount.x / wPx).coerceIn(minRx, maxRx)
                  val nextY = (cur.posYRatio + dragAmount.y / hPx).coerceIn(minRy, maxRy)
                  draftLayout = latestLayout.withUpdatedItem(id) { it.copy(posXRatio = nextX, posYRatio = nextY) }
                },
              )
            },
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(
            imageVector = iconForControl(id),
            contentDescription = id.displayName,
            tint = if (isSelected) Color.White else if (cfg.visible) ShadowCyan else ShadowTextMuted,
            modifier = Modifier.size(if (id == HudControlId.JOYSTICK) 26.dp else 18.dp),
          )
          Text(
            text = if (cfg.visible) id.displayName.uppercase() else "${id.displayName.uppercase()} (POD)",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp, letterSpacing = 0.sp),
            color = if (cfg.visible) ShadowTextPrimary else ShadowTextSecondary,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }

    // Floating Top Tactical Control Bar (never obscures lower drag playfield)
    Column(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
          .padding(horizontal = 12.dp, vertical = 6.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(ShadowCharcoal.copy(alpha = 0.94f))
          .border(1.dp, ShadowBorder, RoundedCornerShape(12.dp))
          .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      // Top Actions Row: Selected Control, Presets, Reset, Cancel, Save
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text =
              if (selectedId.isEssential) {
                "${selectedId.displayName.uppercase()} • ESSENTIAL"
              } else {
                selectedId.displayName.uppercase()
              },
            style = MaterialTheme.typography.titleMedium,
            color = ShadowCrimson,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("editor_selected_label"),
          )
          PresetChip(
            label = "DEFAULT",
            selected = draftLayout.preset == ControlLayoutPreset.DEFAULT,
            tag = "editor_preset_default",
          ) { draftLayout = CustomHudLayout.preset(ControlLayoutPreset.DEFAULT) }
          PresetChip(
            label = "COMPACT",
            selected = draftLayout.preset == ControlLayoutPreset.COMPACT,
            tag = "editor_preset_compact",
          ) { draftLayout = CustomHudLayout.preset(ControlLayoutPreset.COMPACT) }
          PresetChip(
            label = "LARGE",
            selected = draftLayout.preset == ControlLayoutPreset.LARGE,
            tag = "editor_preset_large",
          ) { draftLayout = CustomHudLayout.preset(ControlLayoutPreset.LARGE) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedButton(
            onClick = { showResetConfirm = true },
            modifier = Modifier.height(48.dp).testTag("editor_reset_button"),
            shape = RoundedCornerShape(8.dp),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp), tint = ShadowAmber)
            Spacer(Modifier.width(4.dp))
            Text("RESET", style = MaterialTheme.typography.labelLarge, color = ShadowAmber)
          }
          OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.height(48.dp).testTag("editor_cancel_button"),
            shape = RoundedCornerShape(8.dp),
          ) {
            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(15.dp), tint = ShadowTextPrimary)
            Spacer(Modifier.width(4.dp))
            Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = ShadowTextPrimary)
          }
          Button(
            onClick = { onSave(draftLayout.sanitized(), draftOpacity.coerceIn(0.35f, 1.0f)) },
            modifier = Modifier.height(48.dp).testTag("editor_save_button"),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
          ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("SAVE", style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      // Inspector Row: Selected Size Slider, Opacity Slider, Visibility Toggle
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Selected Size Slider
        Column(modifier = Modifier.weight(1f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("CONTROL SIZE", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
            Text("${(selectedConfig.scale * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = ShadowCyan)
          }
          Slider(
            value = selectedConfig.scale,
            onValueChange = { nextScale ->
              draftLayout = draftLayout.withUpdatedItem(selectedId) { it.copy(scale = nextScale) }
            },
            valueRange = 0.75f..1.35f,
            colors = SliderDefaults.colors(thumbColor = ShadowCyan, activeTrackColor = ShadowCyan, inactiveTrackColor = ShadowBorder),
            modifier = Modifier.height(22.dp).testTag("editor_size_slider"),
          )
        }

        // HUD Opacity Slider
        Column(modifier = Modifier.weight(1f)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("HUD OPACITY", style = MaterialTheme.typography.labelSmall, color = ShadowTextSecondary)
            Text("${(draftOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = ShadowCrimson)
          }
          Slider(
            value = draftOpacity,
            onValueChange = { v -> draftOpacity = v.coerceIn(0.35f, 1.0f) },
            valueRange = 0.35f..1.0f,
            colors = SliderDefaults.colors(thumbColor = ShadowCrimson, activeTrackColor = ShadowCrimson, inactiveTrackColor = ShadowBorder),
            modifier = Modifier.height(22.dp).testTag("editor_opacity_slider"),
          )
        }

        // Visibility Toggle (Essential controls stay locked ON)
        Row(
          modifier =
            Modifier
              .height(48.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(if (selectedId.isEssential) ShadowSurfaceElevated else ShadowSurface)
              .border(
                1.dp,
                when {
                  selectedId.isEssential -> ShadowBorder
                  selectedConfig.visible -> ShadowCyan
                  else -> ShadowBorder
                },
                RoundedCornerShape(8.dp),
              )
              .clickable(enabled = !selectedId.isEssential) {
                if (!selectedId.isEssential) {
                  draftLayout = draftLayout.withUpdatedItem(selectedId) { it.copy(visible = !it.visible) }
                }
              }
              .padding(horizontal = 10.dp)
              .testTag("editor_visibility_toggle"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector =
              when {
                selectedId.isEssential -> Icons.Filled.Lock
                selectedConfig.visible -> Icons.Filled.Visibility
                else -> Icons.Filled.VisibilityOff
              },
            contentDescription = "Toggle Control Visibility",
            tint =
              when {
                selectedId.isEssential -> ShadowTextMuted
                selectedConfig.visible -> ShadowCyan
                else -> ShadowTextSecondary
              },
            modifier = Modifier.size(16.dp),
          )
          Text(
            text =
              when {
                selectedId.isEssential -> "ESSENTIAL"
                selectedConfig.visible -> "ON HUD"
                else -> "IN POD"
              },
            style = MaterialTheme.typography.labelSmall,
            color = if (selectedId.isEssential) ShadowTextMuted else ShadowTextPrimary,
            maxLines = 1,
          )
        }
      }
    }

    // Reset Confirmation Modal
    if (showResetConfirm) {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(Color(0xD8030406))
            .clickable {}
            .testTag("editor_reset_confirm_dialog"),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier =
            Modifier
              .widthIn(max = 400.dp)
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
          Column(modifier = Modifier.padding(18.dp)) {
            Text("RESET CONTROLS?", style = MaterialTheme.typography.headlineMedium, color = ShadowCrimson)
            Spacer(Modifier.height(6.dp))
            Text(
              "Restore default control placement, scale, visibility, and 85% HUD opacity?",
              style = MaterialTheme.typography.bodyMedium,
              color = ShadowTextSecondary,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(
                onClick = { showResetConfirm = false },
                modifier = Modifier.weight(1f).height(48.dp).testTag("editor_reset_confirm_cancel"),
                shape = RoundedCornerShape(8.dp),
              ) { Text("KEEP DRAFT", style = MaterialTheme.typography.labelLarge, color = ShadowTextPrimary) }
              Button(
                onClick = {
                  draftLayout = CustomHudLayout.preset(ControlLayoutPreset.DEFAULT)
                  draftOpacity = 0.85f
                  showResetConfirm = false
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("editor_reset_confirm_yes"),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ShadowCrimson, contentColor = Color.White),
              ) { Text("RESET", style = MaterialTheme.typography.labelLarge) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PresetChip(
  label: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .height(48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(if (selected) ShadowCrimson.copy(alpha = 0.24f) else ShadowSurface)
        .border(1.dp, if (selected) ShadowCrimson else ShadowBorder, RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (selected) ShadowTextPrimary else ShadowTextSecondary,
      maxLines = 1,
    )
  }
}

private fun iconForControl(id: HudControlId): ImageVector =
  when (id) {
    HudControlId.JOYSTICK -> Icons.Filled.PanTool
    HudControlId.ATTACK -> Icons.Filled.SportsMartialArts
    HudControlId.JUMP -> Icons.Filled.KeyboardArrowUp
    HudControlId.DODGE -> Icons.Filled.Bolt
    HudControlId.BLOCK -> Icons.Filled.Shield
    HudControlId.SLIDE -> Icons.Filled.KeyboardArrowDown
    HudControlId.INTERACT -> Icons.Filled.PanTool
    HudControlId.HEAVY -> Icons.Filled.SportsMartialArts
    HudControlId.WEAPON_ACTION -> Icons.Filled.FlashOn
    HudControlId.THROW -> Icons.Filled.LocalFireDepartment
    HudControlId.SPRINT -> Icons.AutoMirrored.Filled.DirectionsRun
  }
