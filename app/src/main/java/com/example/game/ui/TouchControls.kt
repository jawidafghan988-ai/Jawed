package com.example.game.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SportsMartialArts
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
import com.example.ui.theme.ShadowAmber
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCyan
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowTextPrimary
import kotlin.math.hypot

private const val JOYSTICK_DEAD_ZONE = 0.09f

@Composable
fun TouchControlsOverlay(
  input: InputState,
  controlScale: Float,
  controlOpacity: Float,
  isEnergyEquipped: Boolean,
  throwableAmmo: Int = 3,
  modifier: Modifier = Modifier,
) {
  DisposableEffect(input) {
    onDispose {
      input.resetAll()
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val fitH = if (maxHeight < 395.dp) (maxHeight.value / 395f).coerceIn(0.84f, 1.0f) else 1.0f
    val fitW = if (maxWidth < 685.dp) (maxWidth.value / 685f).coerceIn(0.76f, 1.0f) else 1.0f
    val fitScale = minOf(fitH, fitW)
    val effScale = (controlScale * fitScale).coerceAtMost(if (maxWidth < 685.dp) 1.05f else 1.35f)
    val minBtn = if (maxWidth >= 600.dp) 48f else 44f
    val joySize = (120f * effScale).coerceAtLeast(94f).dp
    val btnSize = (48f * effScale).coerceAtLeast(minBtn).dp
    val primaryBtn = (56f * effScale).coerceAtLeast(52f).dp
    val gap = if (maxHeight < 390.dp || maxWidth < 685.dp) 6.dp else 8.dp

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
          .padding(horizontal = 16.dp, vertical = 8.dp)
          .alpha(controlOpacity),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Bottom,
    ) {
      // Bottom-Left: Virtual Analog Joystick + Sprint Pill
      Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(gap)) {
        VirtualJoystick(
          size = joySize,
          onAxisChange = { ax, ay ->
            input.joystickX = ax
            input.joystickY = ay
          },
        )
        HoldControlButton(
          tag = "ctrl_sprint",
          icon = Icons.AutoMirrored.Filled.DirectionsRun,
          label = "SPRINT",
          contentDesc = "Sprint",
          size = btnSize,
          accent = ShadowCyan,
          onPressChange = { pressed -> input.sprint = pressed },
        )
      }

      // Bottom-Right: Thumb-Ergonomic Action Arc
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(gap)) {
        // Top secondary arc: Throw, Weapon Action, Interact, Block, Dodge, Heavy
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
          TapControlButton(
            tag = "ctrl_throw",
            icon = Icons.Filled.LocalFireDepartment,
            label = "THW $throwableAmmo",
            contentDesc = "Throw Charge",
            size = btnSize,
            accent = ShadowAmber,
            onTap = { input.triggerThrow() },
          )
          TapControlButton(
            tag = "ctrl_weapon_action",
            icon = Icons.Filled.FlashOn,
            label = if (isEnergyEquipped) "FIRE" else "WEP",
            contentDesc = "Weapon Action",
            size = btnSize,
            accent = Color(0xFFA855F7),
            onTap = { input.triggerWeaponAction() },
          )
          TapControlButton(
            tag = "ctrl_interact",
            icon = Icons.Filled.PanTool,
            label = "ACT",
            contentDesc = "Interact or Climb",
            size = btnSize,
            accent = ShadowCyan,
            onTap = { input.triggerInteract() },
          )
          HoldControlButton(
            tag = "ctrl_block",
            icon = Icons.Filled.Shield,
            label = "BLOCK",
            contentDesc = "Block or Parry",
            size = btnSize,
            accent = Color(0xFF38BDF8),
            onPressChange = { pressed ->
              if (pressed) input.triggerBlockStart() else input.triggerBlockEnd()
            },
          )
          TapControlButton(
            tag = "ctrl_dodge",
            icon = Icons.Filled.Bolt,
            label = "DODGE",
            contentDesc = "Dodge Dash",
            size = btnSize,
            accent = ShadowAmber,
            onTap = { input.triggerDodge() },
          )
          TapControlButton(
            tag = "ctrl_heavy",
            icon = Icons.Filled.SportsMartialArts,
            label = "HEAVY",
            contentDesc = "Heavy Attack",
            size = btnSize,
            accent = ShadowCrimson,
            onTap = { input.triggerHeavyAttack() },
          )
        }

        // Primary lower arc: Slide, Attack, Jump
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
          TapControlButton(
            tag = "ctrl_slide",
            icon = Icons.Filled.KeyboardArrowDown,
            label = "SLIDE",
            contentDesc = "Slide or Vault",
            size = btnSize * 1.06f,
            accent = ShadowAmber,
            onTap = { input.triggerParkour() },
          )
          TapControlButton(
            tag = "ctrl_attack",
            icon = Icons.Filled.SportsMartialArts,
            label = "ATTACK",
            contentDesc = "Light Attack",
            size = primaryBtn,
            accent = ShadowCrimson,
            onTap = { input.triggerLightAttack() },
          )
          HoldControlButton(
            tag = "ctrl_jump",
            icon = Icons.Filled.KeyboardArrowUp,
            label = "JUMP",
            contentDesc = "Jump",
            size = primaryBtn * 1.08f,
            accent = ShadowCyan,
            onPressChange = { pressed ->
              if (pressed) input.triggerJump() else input.releaseJump()
            },
          )
        }
      }
    }
  }
}

@Composable
private fun VirtualJoystick(
  size: Dp,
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
      Modifier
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
                  val nx = dirX * clamped
                  val ny = dirY * clamped
                  knobOffset = Offset(nx, ny)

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
      drawCircle(Color(0xB806080C), radius = r, center = center)
      drawCircle(
        color = if (active) ShadowCyan else ShadowBorder,
        radius = r,
        center = center,
        style = Stroke(width = if (active) 3.2f else 1.8f),
      )
      drawCircle(ShadowCyan.copy(alpha = if (active) 0.24f else 0.12f), radius = r * 0.34f, center = center, style = Stroke(width = 1.5f))
      val knobPos = center + knobOffset
      drawCircle(if (active) ShadowCyan.copy(alpha = 0.88f) else Color(0xFF283244), radius = r * 0.35f, center = knobPos)
      drawCircle(Color.White.copy(alpha = 0.55f), radius = r * 0.35f, center = knobPos, style = Stroke(width = 1.8f))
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
      Modifier
        .size(size)
        .clip(CircleShape)
        .background(if (isPressed) accent.copy(alpha = 0.38f) else ShadowObsidian.copy(alpha = 0.78f))
        .border(
          width = if (isPressed) 2.dp else 1.2.dp,
          color = if (isPressed) accent else accent.copy(alpha = 0.48f),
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
        modifier = Modifier.size(19.dp),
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
  onTap: () -> Unit,
) {
  var isPressed by remember { mutableStateOf(false) }
  val latestOnTap by rememberUpdatedState(onTap)

  DisposableEffect(Unit) {
    onDispose {
      isPressed = false
    }
  }

  Box(
    modifier =
      Modifier
        .size(size)
        .clip(RoundedCornerShape(14.dp))
        .background(if (isPressed) accent.copy(alpha = 0.40f) else ShadowObsidian.copy(alpha = 0.78f))
        .border(
          width = if (isPressed) 2.dp else 1.2.dp,
          color = if (isPressed) accent else accent.copy(alpha = 0.50f),
          shape = RoundedCornerShape(14.dp),
        )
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
                  latestOnTap()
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
        tint = if (isPressed) Color.White else accent,
        modifier = Modifier.size(19.dp),
      )
      Spacer(Modifier.height(1.dp))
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
