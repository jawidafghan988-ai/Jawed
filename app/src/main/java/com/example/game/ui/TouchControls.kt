package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.InputState
import com.example.game.model.CustomHudLayout
import com.example.game.model.HudControlId
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowTextMuted
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary
import kotlin.math.hypot

private const val JOYSTICK_DEAD_ZONE = 0.09f

@Composable
fun TouchControlsOverlay(
  input: InputState,
  controlScale: Float,
  controlOpacity: Float,
  isEnergyEquipped: Boolean,
  throwableAmmo: Int = 3,
  energyAmmo: Int = 4,
  interactionAvailable: Boolean = false,
  hudLayout: CustomHudLayout = CustomHudLayout(),
  modifier: Modifier = Modifier,
) {
  var utilityExpanded by remember { mutableStateOf(false) }

  DisposableEffect(input) {
    onDispose {
      utilityExpanded = false
      input.resetAll()
    }
  }

  val safeOpacity = controlOpacity.coerceIn(0.35f, 1.0f)
  val cleanLayout = remember(hudLayout) { hudLayout.sanitized() }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
  ) {
    val fitH = if (maxHeight < 395.dp) (maxHeight.value / 395f).coerceIn(0.84f, 1.0f) else 1.0f
    val fitW = if (maxWidth < 685.dp) (maxWidth.value / 685f).coerceIn(0.80f, 1.0f) else 1.0f
    val fitScale = minOf(fitH, fitW)
    val clampedGlobalScale = controlScale.coerceIn(0.75f, 1.35f)

    fun sizeFor(id: HudControlId): Dp {
      val itemScale = cleanLayout.configFor(id).scale
      val rawDp = id.baseDp * clampedGlobalScale * itemScale * fitScale
      val minDp = if (id == HudControlId.JOYSTICK) 92f else 48f
      val maxDp = if (id == HudControlId.JOYSTICK) 156f else 94f
      return rawDp.coerceIn(minDp, maxDp).dp
    }

    fun topLeftFor(id: HudControlId, sizeDp: Dp): Pair<Dp, Dp> {
      val cfg = cleanLayout.configFor(id)
      val half = sizeDp * 0.5f
      val minCenterX = 8.dp + half
      val maxCenterX = (maxWidth - 8.dp - half).coerceAtLeast(minCenterX)
      val minCenterY = (74.dp + half).coerceAtMost((maxHeight - 8.dp - half).coerceAtLeast(half))
      val maxCenterY = (maxHeight - 6.dp - half).coerceAtLeast(minCenterY)
      val cx = (maxWidth * cfg.posXRatio).coerceIn(minCenterX, maxCenterX)
      val cy = (maxHeight * cfg.posYRatio).coerceIn(minCenterY, maxCenterY)
      return (cx - half) to (cy - half)
    }

    // Determine which controls appear directly on screen vs inside the compact Utility Pod
    val directlyVisibleIds =
      remember(cleanLayout, interactionAvailable) {
        HudControlId.entries.filter { id ->
          val cfg = cleanLayout.configFor(id)
          id.isEssential || cfg.visible || (id == HudControlId.INTERACT && interactionAvailable)
        }
      }
    val utilityDrawerIds =
      remember(cleanLayout, interactionAvailable) {
        listOf(
          HudControlId.SPRINT,
          HudControlId.HEAVY,
          HudControlId.WEAPON_ACTION,
          HudControlId.THROW,
          HudControlId.INTERACT,
        ).filter { id ->
          val cfg = cleanLayout.configFor(id)
          !cfg.visible && !(id == HudControlId.INTERACT && interactionAvailable)
        }
      }

    // Render all active on-screen controls at their safe customized coordinates
    directlyVisibleIds.forEach { id ->
      val sizeDp = sizeFor(id)
      val (xDp, yDp) = topLeftFor(id, sizeDp)
      val posMod = Modifier.offset(x = xDp, y = yDp).alpha(safeOpacity)
      when (id) {
        HudControlId.JOYSTICK ->
          VirtualJoystick(
            size = sizeDp,
            modifier = posMod,
            onAxisChange = { ax, ay ->
              input.joystickX = ax
              input.joystickY = ay
            },
          )
        HudControlId.ATTACK ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.SportsMartialArts,
            label = "ATK",
            contentDesc = "Light Attack",
            size = sizeDp,
            accent = ShadowCrimson,
            isCircular = true,
            modifier = posMod,
            onTap = { input.triggerLightAttack() },
          )
        HudControlId.JUMP ->
          HoldControlButton(
            tag = id.tag,
            icon = Icons.Filled.KeyboardArrowUp,
            label = "JUMP",
            contentDesc = "Jump",
            size = sizeDp,
            accent = ShadowCyan,
            modifier = posMod,
            onPressChange = { pressed ->
              if (pressed) input.triggerJump() else input.releaseJump()
            },
          )
        HudControlId.DODGE ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.Bolt,
            label = "DODGE",
            contentDesc = "Dodge Dash",
            size = sizeDp,
            accent = ShadowAmber,
            modifier = posMod,
            onTap = { input.triggerDodge() },
          )
        HudControlId.BLOCK ->
          HoldControlButton(
            tag = id.tag,
            icon = Icons.Filled.Shield,
            label = "GUARD",
            contentDesc = "Block or Parry",
            size = sizeDp,
            accent = Color(0xFF38BDF8),
            modifier = posMod,
            onPressChange = { pressed ->
              if (pressed) input.triggerBlockStart() else input.triggerBlockEnd()
            },
          )
        HudControlId.SLIDE ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.KeyboardArrowDown,
            label = "SLIDE",
            contentDesc = "Slide or Vault",
            size = sizeDp,
            accent = ShadowAmber,
            modifier = posMod,
            onTap = { input.triggerParkour() },
          )
        HudControlId.INTERACT ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.PanTool,
            label = "ACT",
            contentDesc = "Interact or Climb",
            size = sizeDp,
            accent = ShadowCyan,
            highlighted = interactionAvailable,
            modifier = posMod,
            onTap = { input.triggerInteract() },
          )
        HudControlId.HEAVY ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.SportsMartialArts,
            label = "HEAVY",
            contentDesc = "Heavy Attack",
            size = sizeDp,
            accent = ShadowCrimson,
            modifier = posMod,
            onTap = { input.triggerHeavyAttack() },
          )
        HudControlId.WEAPON_ACTION ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.FlashOn,
            label = if (isEnergyEquipped) (if (energyAmmo > 0) "ARC $energyAmmo" else "LOW") else "WEP",
            contentDesc = "Weapon Action",
            size = sizeDp,
            accent = Color(0xFFA855F7),
            enabled = !isEnergyEquipped || energyAmmo > 0,
            modifier = posMod,
            onTap = { input.triggerWeaponAction() },
          )
        HudControlId.THROW ->
          TapControlButton(
            tag = id.tag,
            icon = Icons.Filled.LocalFireDepartment,
            label = if (throwableAmmo > 0) "CHG $throwableAmmo" else "CHG 0",
            contentDesc = "Throw Charge",
            size = sizeDp,
            accent = ShadowAmber,
            enabled = throwableAmmo > 0,
            modifier = posMod,
            onTap = { input.triggerThrow() },
          )
        HudControlId.SPRINT ->
          HoldControlButton(
            tag = id.tag,
            icon = Icons.AutoMirrored.Filled.DirectionsRun,
            label = "SPRINT",
            contentDesc = "Sprint",
            size = sizeDp,
            accent = ShadowCyan,
            modifier = posMod,
            onPressChange = { pressed -> input.sprint = pressed },
          )
      }
    }

    // Compact Expandable Utility Pod for secondary actions when hidden from main canvas
    if (utilityDrawerIds.isNotEmpty()) {
      val podTopY = (maxHeight * 0.30f).coerceIn(72.dp, (maxHeight - 170.dp).coerceAtLeast(72.dp))
      Row(
        modifier =
          Modifier
            .align(Alignment.TopEnd)
            .offset(x = (-10).dp, y = podTopY)
            .alpha(safeOpacity),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        AnimatedVisibility(
          visible = utilityExpanded,
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
          Row(
            modifier =
              Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(ShadowObsidian.copy(alpha = 0.88f))
                .border(1.dp, ShadowBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("ctrl_utility_drawer"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            utilityDrawerIds.forEach { id ->
              when (id) {
                HudControlId.SPRINT ->
                  HoldControlButton(
                    tag = id.tag,
                    icon = Icons.AutoMirrored.Filled.DirectionsRun,
                    label = "SPRINT",
                    contentDesc = "Sprint",
                    size = 48.dp,
                    accent = ShadowCyan,
                    onPressChange = { pressed -> input.sprint = pressed },
                  )
                HudControlId.HEAVY ->
                  TapControlButton(
                    tag = id.tag,
                    icon = Icons.Filled.SportsMartialArts,
                    label = "HEAVY",
                    contentDesc = "Heavy Attack",
                    size = 48.dp,
                    accent = ShadowCrimson,
                    onTap = { input.triggerHeavyAttack() },
                  )
                HudControlId.WEAPON_ACTION ->
                  TapControlButton(
                    tag = id.tag,
                    icon = Icons.Filled.FlashOn,
                    label = if (isEnergyEquipped) (if (energyAmmo > 0) "ARC $energyAmmo" else "LOW") else "WEP",
                    contentDesc = "Weapon Action",
                    size = 48.dp,
                    accent = Color(0xFFA855F7),
                    enabled = !isEnergyEquipped || energyAmmo > 0,
                    onTap = { input.triggerWeaponAction() },
                  )
                HudControlId.THROW ->
                  TapControlButton(
                    tag = id.tag,
                    icon = Icons.Filled.LocalFireDepartment,
                    label = if (throwableAmmo > 0) "CHG $throwableAmmo" else "CHG 0",
                    contentDesc = "Throw Charge",
                    size = 48.dp,
                    accent = ShadowAmber,
                    enabled = throwableAmmo > 0,
                    onTap = { input.triggerThrow() },
                  )
                HudControlId.INTERACT ->
                  TapControlButton(
                    tag = id.tag,
                    icon = Icons.Filled.PanTool,
                    label = "ACT",
                    contentDesc = "Interact or Climb",
                    size = 48.dp,
                    accent = ShadowCyan,
                    onTap = { input.triggerInteract() },
                  )
                else -> Unit
              }
            }
          }
        }

        Box(
          modifier =
            Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(if (utilityExpanded) ShadowCrimson.copy(alpha = 0.34f) else ShadowSurface.copy(alpha = 0.86f))
              .border(1.2.dp, if (utilityExpanded) ShadowCrimson else ShadowBorder, RoundedCornerShape(12.dp))
              .clickable { utilityExpanded = !utilityExpanded }
              .testTag("ctrl_utility_toggle"),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = if (utilityExpanded) Icons.Filled.Close else Icons.Filled.Tune,
              contentDescription = if (utilityExpanded) "Collapse Extra Controls" else "Expand Extra Controls",
              tint = if (utilityExpanded) Color.White else ShadowTextSecondary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = if (utilityExpanded) "LESS" else "MORE",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp, letterSpacing = 0.sp),
              color = ShadowTextPrimary,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VirtualJoystick(
  size: Dp,
  modifier: Modifier = Modifier,
  onAxisChange: (Float, Float) -> Unit,
) {
  var knobOffset by remember { mutableStateOf(Offset.Zero) }
  var active by remember { mutableStateOf(false) }
  val latestOnAxisChange by rememberUpdatedState(onAxisChange)

  DisposableEffect(Unit) {
    onDispose {
      active = false
      knobOffset = Offset.Zero
      latestOnAxisChange(0f, 0f)
    }
  }

  Box(
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .testTag("ctrl_joystick")
        .pointerInput(Unit) {
          awaitPointerEventScope {
            val radius = this.size.width * 0.5f
            val maxTravel = (radius * 0.68f).coerceAtLeast(1f)
            var activePointerId: PointerId? = null
            while (true) {
              val event = awaitPointerEvent()
              if (activePointerId == null) {
                val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                  ?: event.changes.firstOrNull { it.pressed }
                if (down != null) {
                  activePointerId = down.id
                }
              }

              val tracked = activePointerId?.let { id -> event.changes.firstOrNull { it.id == id } }
              if (tracked != null && tracked.pressed) {
                active = true
                val dx = tracked.position.x - radius
                val dy = tracked.position.y - radius
                val dist = hypot(dx, dy)
                if (dist <= 0.001f) {
                  knobOffset = Offset.Zero
                  latestOnAxisChange(0f, 0f)
                } else {
                  val clamped = minOf(dist, maxTravel)
                  val dirX = dx / dist
                  val dirY = dy / dist
                  knobOffset = Offset(dirX * clamped, dirY * clamped)

                  val rawNorm = (clamped / maxTravel).coerceIn(0f, 1f)
                  if (rawNorm <= JOYSTICK_DEAD_ZONE) {
                    latestOnAxisChange(0f, 0f)
                  } else {
                    val rescaled = ((rawNorm - JOYSTICK_DEAD_ZONE) / (1f - JOYSTICK_DEAD_ZONE)).coerceIn(0f, 1f)
                    latestOnAxisChange((dirX * rescaled).coerceIn(-1f, 1f), (dirY * rescaled).coerceIn(-1f, 1f))
                  }
                }
                tracked.consume()
              } else if (activePointerId != null && (tracked == null || !tracked.pressed)) {
                activePointerId = null
                if (active) {
                  active = false
                  knobOffset = Offset.Zero
                  latestOnAxisChange(0f, 0f)
                }
                tracked?.consume()
              }
            }
          }
        },
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
      val r = this.size.width * 0.46f
      drawCircle(Color(0xBC050608), radius = r, center = center)
      drawCircle(
        color = if (active) ShadowCrimson else ShadowBorder,
        radius = r,
        center = center,
        style = Stroke(width = if (active) 3.0f else 1.8f),
      )
      drawCircle(
        color = if (active) ShadowCyan.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
        radius = r * 0.36f,
        center = center,
        style = Stroke(width = 1.4f),
      )
      val knobPos = center + knobOffset
      drawCircle(if (active) ShadowCrimson.copy(alpha = 0.90f) else Color(0xFF1F2735), radius = r * 0.34f, center = knobPos)
      drawCircle(
        color = if (active) Color.White.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.40f),
        radius = r * 0.34f,
        center = knobPos,
        style = Stroke(width = 1.8f),
      )
    }
  }
}

@Composable
private fun HoldControlButton(
  tag: String,
  icon: ImageVector,
  contentDesc: String,
  size: Dp,
  accent: Color,
  label: String? = null,
  modifier: Modifier = Modifier,
  onPressChange: (Boolean) -> Unit,
) {
  var isPressed by remember { mutableStateOf(false) }
  val latestOnPressChange by rememberUpdatedState(onPressChange)

  DisposableEffect(Unit) {
    onDispose {
      if (isPressed) {
        isPressed = false
        latestOnPressChange(false)
      }
    }
  }

  Box(
    modifier =
      modifier
        .size(size)
        .clip(CircleShape)
        .background(if (isPressed) accent.copy(alpha = 0.42f) else ShadowObsidian.copy(alpha = 0.80f))
        .border(
          width = if (isPressed) 2.2.dp else 1.2.dp,
          color = if (isPressed) accent else accent.copy(alpha = 0.52f),
          shape = CircleShape,
        )
        .testTag(tag)
        .pointerInput(Unit) {
          awaitPointerEventScope {
            var activePointerId: PointerId? = null
            while (true) {
              val event = awaitPointerEvent()
              if (activePointerId == null) {
                val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                  ?: event.changes.firstOrNull { it.pressed }
                if (down != null) {
                  activePointerId = down.id
                }
              }
              val tracked = activePointerId?.let { id -> event.changes.firstOrNull { it.id == id } }
              val down = tracked != null && tracked.pressed
              if (down != isPressed) {
                isPressed = down
                latestOnPressChange(down)
              }
              if (!down) {
                activePointerId = null
              }
              tracked?.consume()
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = icon,
        contentDescription = contentDesc,
        tint = if (isPressed) Color.White else accent,
        modifier = Modifier.size((size.value * 0.36f).coerceIn(17f, 24f).dp),
      )
      if (label != null) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp, letterSpacing = 0.sp),
          color = ShadowTextPrimary,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}

@Composable
private fun TapControlButton(
  tag: String,
  icon: ImageVector,
  label: String,
  contentDesc: String,
  size: Dp,
  accent: Color,
  isCircular: Boolean = false,
  enabled: Boolean = true,
  highlighted: Boolean = false,
  modifier: Modifier = Modifier,
  onTap: () -> Unit,
) {
  var isPressed by remember { mutableStateOf(false) }
  val latestOnTap by rememberUpdatedState(onTap)
  val latestEnabled by rememberUpdatedState(enabled)

  DisposableEffect(Unit) {
    onDispose {
      isPressed = false
    }
  }

  val shape = if (isCircular) CircleShape else RoundedCornerShape(14.dp)
  val borderColor =
    when {
      !enabled -> ShadowBorder.copy(alpha = 0.55f)
      isPressed -> accent
      highlighted -> Color.White
      else -> accent.copy(alpha = 0.54f)
    }
  val bgColor =
    when {
      !enabled -> ShadowObsidian.copy(alpha = 0.45f)
      isPressed -> accent.copy(alpha = 0.44f)
      highlighted -> accent.copy(alpha = 0.24f)
      else -> ShadowObsidian.copy(alpha = 0.80f)
    }

  Box(
    modifier =
      modifier
        .size(size)
        .clip(shape)
        .background(bgColor)
        .border(width = if (isPressed || highlighted) 2.2.dp else 1.2.dp, color = borderColor, shape = shape)
        .testTag(tag)
        .pointerInput(Unit) {
          awaitPointerEventScope {
            var activePointerId: PointerId? = null
            while (true) {
              val event = awaitPointerEvent()
              if (activePointerId == null) {
                val freshDown = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                if (freshDown != null) {
                  activePointerId = freshDown.id
                  isPressed = true
                  if (latestEnabled) {
                    latestOnTap()
                  }
                  freshDown.consume()
                }
              } else {
                val tracked = event.changes.firstOrNull { it.id == activePointerId }
                if (tracked == null || !tracked.pressed) {
                  activePointerId = null
                  isPressed = false
                }
                tracked?.consume()
              }
            }
          }
        },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = icon,
        contentDescription = contentDesc,
        tint =
          when {
            !enabled -> ShadowTextMuted
            isPressed -> Color.White
            else -> accent
          },
        modifier = Modifier.size((size.value * 0.36f).coerceIn(17f, 24f).dp),
      )
      Spacer(Modifier.height(1.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp, letterSpacing = 0.sp),
        color = if (enabled) ShadowTextPrimary else ShadowTextMuted,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}
