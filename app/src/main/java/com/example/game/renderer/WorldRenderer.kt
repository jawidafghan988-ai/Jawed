package com.example.game.renderer

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.example.game.camera.CameraConfig
import com.example.game.combat.AttackPhase
import com.example.game.combat.CombatSystem
import com.example.game.combat.HitboxAnchorKind
import com.example.game.engine.GameEngine
import com.example.game.model.CollectibleKind
import com.example.game.model.DebugBox
import com.example.game.model.EnemyAIState
import com.example.game.model.ObstacleKind
import com.example.game.model.PhysicsDebugSnapshot
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.model.PropKind
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object WorldRenderer {

  private val textPaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      typeface = Typeface.DEFAULT_BOLD
    }

  // Reusable scratch Path objects to eliminate per-frame allocations inside render loops
  private val topPath = Path()
  private val sidePath = Path()
  private val frontPath = Path()
  private val diamondPath = Path()
  private val beamPath = Path()
  private val slashPath = Path()
  private val skylinePath = Path()

  private val PLAYER_ATTACK_STATES =
    setOf(
      PlayerState.ATTACK_1,
      PlayerState.ATTACK_2,
      PlayerState.ATTACK_3,
      PlayerState.HEAVY_ATTACK,
      PlayerState.AIR_KICK,
      PlayerState.SLIDE_ATTACK,
    )

  fun render(scope: DrawScope, engine: GameEngine, timeSec: Float, dt: Float = 1f / 60f, textureLibrary: GameTextureLibrary? = null) {
    val w = scope.size.width
    val h = scope.size.height
    if (w <= 0f || h <= 0f) return

    engine.camera.setViewportAspectRatio(w / h)
    val interpAlpha = engine.renderAlpha
    val camX = engine.camera.renderCamX(interpAlpha)
    val camY = engine.camera.renderCamY(interpAlpha)
    val camZoom = engine.camera.renderCamZoom(interpAlpha)
    val verticalSpan = engine.camera.verticalSpanMeters(engine.saveData.settings)
    val ppm = ((h / verticalSpan) * camZoom).coerceAtLeast(h * 0.08f)
    engine.camera.updateVisualShakeOffsetPx(timeSec, ppm, engine.isPaused)
    val shakeX = engine.camera.shakeOffsetPxX
    val shakeY = engine.camera.shakeOffsetPxY

    val screenCenterX = w * 0.50f + shakeX
    val screenCenterY = h * CameraConfig.SCREEN_CENTER_Y_RATIO + shakeY

    val horizonY = h * 0.34f
    fun project(wx: Float, wy: Float, wz: Float): Offset {
      val depthScale = 1f / (1f + (wz * 0.085f).coerceAtLeast(-0.4f))
      val sx = screenCenterX + (wx - camX) * ppm * depthScale
      val sy = screenCenterY - (wy - camY) * ppm * depthScale + (horizonY - screenCenterY) * (1f - depthScale)
      return Offset(sx, sy)
    }

    val theme = engine.currentChapterTheme
    val themeAccent = Color(theme.accentHex)

    with(scope) {
      // 1. Chapter-Themed Sky & Atmospheric Fog Gradient
      drawRect(
        brush = Brush.verticalGradient(listOf(Color(theme.skyTopHex), Color(theme.skyMidHex), Color(theme.skyBotHex))),
      )

      val moonCenter = Offset(w * 0.80f - camX * 0.4f, h * 0.20f)
      drawCircle(
        brush = Brush.radialGradient(listOf(themeAccent.copy(alpha = 0.24f), Color.Transparent), center = moonCenter, radius = h * 0.32f),
        radius = h * 0.32f,
        center = moonCenter,
      )
      drawCircle(Color(0xFFE2E8F0), radius = h * 0.055f, center = moonCenter)

      // 2. Parallax Distant City Skyline
      drawParallaxSkyline(w, h, camX, factor = 0.16f, baseColor = Color(theme.skyTopHex).copy(alpha = 0.9f), windowAlpha = 0.08f, count = 18, seedOffset = 0, textureLibrary = textureLibrary, chapterIndex = engine.currentChapter)
      drawParallaxSkyline(w, h, camX, factor = 0.34f, baseColor = Color(theme.skyMidHex), windowAlpha = 0.18f, count = 14, seedOffset = 7, textureLibrary = textureLibrary, chapterIndex = engine.currentChapter)

      // Subtle horizon fog band
      drawRect(
        brush = Brush.verticalGradient(listOf(Color.Transparent, Color(0x331E293B), Color.Transparent)),
        topLeft = Offset(0f, h * 0.55f),
        size = Size(w, h * 0.45f),
      )

      // 3. 3D-Extruded Props behind main lane
      for (prop in engine.props) {
        drawWorldProp(prop, ::project, ppm, timeSec, textureLibrary, engine.currentChapter)
      }

      // 4. 3D-Extruded Platforms, Ladders, and Pipe Walkways
      for (plat in engine.platforms) {
        val frontZ = plat.z - plat.depth * 0.5f
        val backZ = plat.z + plat.depth * 0.5f

        val flTop = project(plat.left, plat.top, frontZ)
        val frTop = project(plat.right, plat.top, frontZ)
        val frBot = project(plat.right, plat.bottom, frontZ)
        val flBot = project(plat.left, plat.bottom, frontZ)
        if (frTop.x < -240f || flTop.x > w + 240f) continue

        if (plat.kind == PlatformKind.LADDER) {
          val lBot = project(plat.left + 0.15f, plat.bottom, 0f)
          val lTop = project(plat.left + 0.15f, plat.top, 0f)
          val rBot = project(plat.right - 0.15f, plat.bottom, 0f)
          val rTop = project(plat.right - 0.15f, plat.top, 0f)
          drawLine(Color(0xFF64748B), lBot, lTop, strokeWidth = 4f)
          drawLine(Color(0xFF64748B), rBot, rTop, strokeWidth = 4f)
          val rungs = ((plat.height / 0.42f).toInt()).coerceIn(2, 16)
          for (r in 1 until rungs) {
            val ry = plat.bottom + r * (plat.height / rungs)
            drawLine(Color(0xFF22D3EE).copy(alpha = 0.7f), project(plat.left + 0.15f, ry, 0f), project(plat.right - 0.15f, ry, 0f), strokeWidth = 3f)
          }
          continue
        }

        val blTop = project(plat.left, plat.top, backZ)
        val brTop = project(plat.right, plat.top, backZ)
        val brBot = project(plat.right, plat.bottom, backZ)

        val frontColor: Color
        val topColor: Color
        val rimGlow: Color
        when (plat.kind) {
          PlatformKind.ROOFTOP -> {
            frontColor = Color(theme.roofFrontHex)
            topColor = Color(theme.roofTopHex)
            rimGlow = themeAccent
          }
          PlatformKind.BRIDGE -> {
            frontColor = Color(0xFF1B2436)
            topColor = Color(0xFF334155)
            rimGlow = Color(0xFF38BDF8)
          }
          PlatformKind.CRANE_MOVING -> {
            frontColor = Color(0xFF332714)
            topColor = Color(0xFFF59E0B)
            rimGlow = Color(0xFFFBBF24)
          }
          PlatformKind.FIRE_ESCAPE -> {
            frontColor = Color(0xFF1A2232)
            topColor = Color(0xFF475569)
            rimGlow = Color(0xFF94A3B8)
          }
          PlatformKind.WALL_PILLAR -> {
            frontColor = Color(theme.roofFrontHex)
            topColor = Color(theme.roofTopHex)
            rimGlow = themeAccent
          }
          PlatformKind.HAZARD_ELECTRIC -> {
            frontColor = Color(0xFF3B0E18)
            topColor = Color(0xFFF43F5E)
            rimGlow = Color(0xFFF43F5E)
          }
          PlatformKind.PIPE_WALKWAY -> {
            frontColor = Color(0xFF1F2A3A)
            topColor = Color(0xFF475569)
            rimGlow = Color(0xFFF59E0B)
          }
          PlatformKind.LADDER -> {
            frontColor = Color(0xFF1E293B)
            topColor = Color(0xFF334155)
            rimGlow = themeAccent
          }
        }

        topPath.reset()
        topPath.moveTo(flTop.x, flTop.y)
        topPath.lineTo(frTop.x, frTop.y)
        topPath.lineTo(brTop.x, brTop.y)
        topPath.lineTo(blTop.x, blTop.y)
        topPath.close()
        drawPath(topPath, color = topColor)
        textureLibrary?.platformTexture(plat.kind, engine.currentChapter + 2)?.let { material ->
          val bounds = Rect(minOf(flTop.x, frTop.x, brTop.x, blTop.x), minOf(flTop.y, frTop.y, brTop.y, blTop.y), maxOf(flTop.x, frTop.x, brTop.x, blTop.x), maxOf(flTop.y, frTop.y, brTop.y, blTop.y))
          drawMaterialTexture(topPath, material, bounds, alpha = 0.24f)
        }

        sidePath.reset()
        sidePath.moveTo(frTop.x, frTop.y)
        sidePath.lineTo(brTop.x, brTop.y)
        sidePath.lineTo(brBot.x, brBot.y)
        sidePath.lineTo(frBot.x, frBot.y)
        sidePath.close()
        drawPath(sidePath, color = frontColor.copy(alpha = 0.85f))

        frontPath.reset()
        frontPath.moveTo(flTop.x, flTop.y)
        frontPath.lineTo(frTop.x, frTop.y)
        frontPath.lineTo(frBot.x, frBot.y)
        frontPath.lineTo(flBot.x, flBot.y)
        frontPath.close()
        drawPath(frontPath, color = frontColor)
        textureLibrary?.platformTexture(plat.kind, engine.currentChapter)?.let { material ->
          val bounds = Rect(minOf(flTop.x, frTop.x, frBot.x, flBot.x), minOf(flTop.y, frTop.y, frBot.y, flBot.y), maxOf(flTop.x, frTop.x, frBot.x, flBot.x), maxOf(flTop.y, frTop.y, frBot.y, flBot.y))
          drawMaterialTexture(frontPath, material, bounds, alpha = 0.38f)
        }

        if (plat.kind == PlatformKind.ROOFTOP && plat.height > 4f) {
          val cols = ((plat.width / 2.2f).toInt()).coerceIn(1, 14)
          for (c in 0 until cols) {
            val wx = plat.left + 1.0f + c * 2.1f
            for (r in 0..2) {
              val wy = plat.top - 1.6f - r * 1.9f
              val p1 = project(wx, wy, frontZ)
              val p2 = project(wx + 0.85f, wy - 0.9f, frontZ)
              val lit = ((c * 7 + r * 3) % 5 == 0)
              drawRect(
                color = if (lit) Color(0x3838BDF8) else Color(0x28050810),
                topLeft = p1,
                size = Size((p2.x - p1.x).coerceAtLeast(2f), (p2.y - p1.y).coerceAtLeast(2f)),
              )
            }
          }
        }

        if (plat.kind == PlatformKind.HAZARD_ELECTRIC) {
          val arcY = plat.top + 0.12f + abs(sin(timeSec * 18f)) * 0.25f
          drawLine(Color(0xFFFB7185), project(plat.left, arcY, 0f), project(plat.right, arcY, 0f), strokeWidth = 4f)
        }

        if (plat.kind == PlatformKind.CRANE_MOVING) {
          val cL = project(plat.left + 0.5f, plat.top, 0f)
          val cR = project(plat.right - 0.5f, plat.top, 0f)
          drawLine(Color(0xFF94A3B8), cL, Offset(cL.x, 0f), strokeWidth = 2.5f)
          drawLine(Color(0xFF94A3B8), cR, Offset(cR.x, 0f), strokeWidth = 2.5f)
        }

        drawLine(rimGlow.copy(alpha = 0.85f), flTop, frTop, strokeWidth = 2.6f)
      }

      // 5. Obstacles
      for (obs in engine.obstacles) {
        if (obs.destroyed) continue
        val fz = -0.55f
        val bz = 0.55f
        val flt = project(obs.x, obs.y + obs.height, fz)
        val frt = project(obs.x + obs.width, obs.y + obs.height, fz)
        if (frt.x < -140f || flt.x > w + 140f) continue
        val frb = project(obs.x + obs.width, obs.y, fz)
        val flb = project(obs.x, obs.y, fz)
        val blt = project(obs.x, obs.y + obs.height, bz)
        val brt = project(obs.x + obs.width, obs.y + obs.height, bz)

        val bodyC: Color
        val topC: Color
        val accentC: Color
        when (obs.kind) {
          ObstacleKind.VAULT_BARRIER -> {
            bodyC = Color(0xFF1E293B)
            topC = Color(0xFF38BDF8)
            accentC = Color(0xFF22D3EE)
          }
          ObstacleKind.HIGH_CLIMB_BLOCK -> {
            bodyC = Color(0xFF182234)
            topC = Color(0xFF2B3E5E)
            accentC = Color(0xFF38BDF8)
          }
          ObstacleKind.SLIDE_OVERHEAD -> {
            bodyC = Color(0xFF231829)
            topC = Color(0xFF3B1E45)
            accentC = Color(0xFFF43F5E)
          }
          ObstacleKind.BREAKABLE_CRATE -> {
            bodyC = Color(0xFF452C17)
            topC = Color(0xFF6E4726)
            accentC = Color(0xFFF59E0B)
          }
          ObstacleKind.EXPLOSIVE_CANISTER -> {
            bodyC = Color(0xFF5C1414)
            topC = Color(0xFF991B1B)
            accentC = Color(0xFFF97316)
          }
        }

        topPath.reset()
        topPath.moveTo(flt.x, flt.y)
        topPath.lineTo(frt.x, frt.y)
        topPath.lineTo(brt.x, brt.y)
        topPath.lineTo(blt.x, blt.y)
        topPath.close()
        drawPath(topPath, color = topC)

        frontPath.reset()
        frontPath.moveTo(flt.x, flt.y)
        frontPath.lineTo(frt.x, frt.y)
        frontPath.lineTo(frb.x, frb.y)
        frontPath.lineTo(flb.x, flb.y)
        frontPath.close()
        drawPath(frontPath, color = bodyC)
        textureLibrary?.obstacleTexture(obs.kind, engine.currentChapter)?.let { material ->
          val bounds = Rect(minOf(flt.x, frt.x, frb.x, flb.x), minOf(flt.y, frt.y, frb.y, flb.y), maxOf(flt.x, frt.x, frb.x, flb.x), maxOf(flt.y, frt.y, frb.y, flb.y))
          drawMaterialTexture(frontPath, material, bounds, alpha = 0.42f)
        }

        drawLine(accentC, flt, frt, strokeWidth = 3f)
        if (obs.kind == ObstacleKind.SLIDE_OVERHEAD) {
          drawLine(accentC, flb, frb, strokeWidth = 3f)
          drawLine(Color(0xFF475569), Offset((flt.x + frt.x) * 0.5f, flt.y), Offset((flt.x + frt.x) * 0.5f, flt.y - 60f), strokeWidth = 3f)
        }
      }

      // 6. Checkpoints
      for (cp in engine.checkpoints) {
        val base = project(cp.x, cp.y, 0.3f)
        if (base.x < -80f || base.x > w + 80f) continue
        val top = project(cp.x, cp.y + 2.1f, 0.3f)
        val glow = if (cp.activated) Color(0xFF22D3EE) else Color(0xFFF59E0B)
        drawLine(Color(0xFF334155), base, top, strokeWidth = (0.065f * ppm).coerceAtLeast(4f))
        drawCircle(glow.copy(alpha = 0.28f), radius = (0.22f * ppm) + sin(timeSec * 4f) * (0.04f * ppm), center = top)
        drawCircle(glow, radius = (0.075f * ppm).coerceAtLeast(5f), center = top)
      }

      // 7. Collectibles
      for (col in engine.collectibles) {
        if (col.collected) continue
        val bob = sin(timeSec * 3.5f + col.x) * 0.16f
        val p = project(col.x, col.y + bob, 0f)
        if (p.x < -60f || p.x > w + 60f) continue
        val colColor =
          when (col.kind) {
            CollectibleKind.UPGRADE_TOKEN -> Color(0xFFF59E0B)
            CollectibleKind.STORY_FRAGMENT -> Color(0xFF22D3EE)
            CollectibleKind.WEAPON_CACHE -> Color(0xFFA855F7)
          }
        drawCircle(colColor.copy(alpha = 0.25f), radius = (0.20f * ppm).coerceAtLeast(14f), center = p)
        val r = (0.105f * ppm).coerceAtLeast(7.5f)
        diamondPath.reset()
        diamondPath.moveTo(p.x, p.y - r)
        diamondPath.lineTo(p.x + r, p.y)
        diamondPath.lineTo(p.x, p.y + r)
        diamondPath.lineTo(p.x - r, p.y)
        diamondPath.close()
        drawPath(diamondPath, color = colColor)
      }

      // 8. Dynamic Ground Shadows (Medium & High)
      val drawPx = engine.renderPx
      val drawPy = engine.renderPy
      val showShadows = engine.saveData.settings.graphicsQuality.shadowsEnabled
      val simDt = if (engine.isPaused || engine.hitStopTimer > 0f) 0f else dt.coerceIn(0f, 0.033f)
      if (showShadows && engine.grounded) {
        val sp = project(drawPx, drawPy, 0f)
        val sw = (ppm * 0.62f).coerceIn(24f, 64f)
        drawOval(Color(0x66000000), topLeft = Offset(sp.x - sw * 0.5f, sp.y - 4f), size = Size(sw, 9f))
      }

      // 9. Enemies
      for (e in engine.enemies) {
        val enemyAlpha = if (e.aiState == EnemyAIState.DEFEATED) (e.stateTimer.coerceIn(0f, 1f)) else 1f
        if (enemyAlpha <= 0.02f) continue
        val ex = e.interpX(interpAlpha)
        val ey = e.interpY(interpAlpha)
        val esp = project(ex, ey, 0f)
        if (esp.x < -160f || esp.x > w + 160f) continue
        if (showShadows && e.aiState != EnemyAIState.DEFEATED) {
          val sw = (ppm * 0.58f * e.type.scale).coerceIn(22f, 70f)
          drawOval(Color(0x55000000), topLeft = Offset(esp.x - sw * 0.5f, esp.y - 4f), size = Size(sw, 8f))
        }
        if (e.aiState == EnemyAIState.BOSS_SLAM_WINDUP) {
          val ringCenter = project(ex, ey + 0.1f, 0f)
          val r = (1f - (e.stateTimer / 0.72f).coerceIn(0f, 1f)) * 4.5f * ppm
          drawCircle(Color(0x88F43F5E), radius = r.coerceAtLeast(8f), center = ringCenter, style = Stroke(width = 4f))
        }

        val rim =
          when {
            e.hitFlashTimer > 0f -> Color.White
            e.aiState == EnemyAIState.ATTACK_WINDUP || e.aiState == EnemyAIState.BOSS_SLAM_WINDUP -> Color(0xFFFACC15)
            e.aiState == EnemyAIState.STUNNED || e.aiState == EnemyAIState.BOSS_RECOVERY -> Color(0xFF22D3EE)
            e.aiState == EnemyAIState.PARRY -> Color(0xFF38BDF8)
            else -> Color(e.type.accentHex)
          }
        val pose = StickmanRig.blendedPoseForEnemy(e, simDt)
        StickmanRig.drawStickman(
          scope = this,
          worldX = ex,
          worldY = ey,
          facingRight = e.facingRight,
          pose = pose,
          scale = e.type.scale,
          pixelsPerMeter = ppm,
          project = ::project,
          rimColor = rim,
          coreColor = Color(0xFF0A0D14),
          alpha = enemyAlpha,
          weapon = if (e.type.isBoss) com.example.game.model.WeaponType.COMBAT_SWORD else com.example.game.model.WeaponType.UNARMED,
          isAttacking = e.aiState == EnemyAIState.ATTACK_ACTIVE,
          visorColor = rim,
          textureLibrary = textureLibrary,
        )

        // Awareness / Combat Status Badges
        if (e.aiState == EnemyAIState.SUSPICIOUS || e.aiState == EnemyAIState.INVESTIGATE || e.aiState == EnemyAIState.SEARCH) {
          val ap = project(ex, ey + 2.15f * e.type.scale, 0f)
          textPaint.color = Color(0xFFFACC15).toArgb()
          textPaint.alpha = 240
          textPaint.textSize = (ppm * 0.34f).coerceIn(22f, 40f)
          val sym = if (e.aiState == EnemyAIState.INVESTIGATE) "!?" else "?"
          drawContext.canvas.nativeCanvas.drawText(sym, ap.x, ap.y, textPaint)
        } else if (!e.type.isBoss && e.aiState != EnemyAIState.DEFEATED && e.hp < e.type.maxHp) {
          val barPos = project(ex, ey + 2.02f * e.type.scale, 0f)
          val bw = (0.56f * ppm).coerceAtLeast(36f)
          val bh = (0.055f * ppm).coerceAtLeast(4f)
          drawRect(Color(0xAA000000), Offset(barPos.x - bw * 0.5f, barPos.y), Size(bw, bh))
          drawRect(Color(e.type.accentHex), Offset(barPos.x - bw * 0.5f, barPos.y), Size(bw * (e.hp / e.type.maxHp).coerceIn(0f, 1f), bh))
        }
      }

      // 10. Energy Projectiles & Throwables
      for (pr in engine.projectiles) {
        val p = project(pr.x, pr.y, 0f)
        if (pr.isThrowable) {
          val pulse = if (((timeSec * 14f).toInt() % 2) == 0) 1f else 0.45f
          drawCircle(Color(0xFFF59E0B).copy(alpha = 0.35f * pulse), radius = 14f, center = p)
          drawCircle(Color(0xFFF59E0B), radius = 6.5f, center = p)
          drawCircle(Color.White, radius = 2.8f, center = p)
        } else {
          val tail = project(pr.x - pr.vx * 0.035f, pr.y - pr.vy * 0.035f, 0f)
          drawLine(Color(pr.colorHex).copy(alpha = 0.55f), tail, p, strokeWidth = 10f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
          drawCircle(Color.White, radius = 5.5f, center = p)
        }
      }

      // 11. Motion Afterimage Trails
      for (tr in engine.motionTrails) {
        val pose =
          StickmanRig.poseForPlayer(
            state = tr.state,
            t = tr.animTime,
            vx = tr.vx,
            vy = tr.vy,
            weapon = engine.saveData.equippedWeapon,
            progress = tr.progress,
            gaitPhase = tr.gaitPhase,
            impactIntensity = tr.impactIntensity,
            wallContactDir = tr.wallContactDir,
            facingRight = tr.facingRight,
          )
        StickmanRig.drawStickman(
          scope = this,
          worldX = tr.x,
          worldY = tr.y,
          facingRight = tr.facingRight,
          pose = pose,
          scale = 1f,
          pixelsPerMeter = ppm,
          project = ::project,
          rimColor = Color(tr.colorHex),
          coreColor = Color(tr.colorHex),
          alpha = tr.alpha * 0.18f,
        )
      }

      // 12. Protagonist — SHADOW (with blended 2-bone IK pose, weapon stance & scarf)
      val equipped = engine.saveData.equippedWeapon
      val shadowPose =
        StickmanRig.blendedPoseForPlayer(
          state = engine.playerState,
          t = engine.animTime,
          vx = engine.vx,
          vy = engine.vy,
          dt = simDt,
          weapon = equipped,
          progress = if (engine.stateDuration > 0.0001f) engine.stateProgress else -1f,
          gaitPhase = engine.interpGaitPhase(interpAlpha),
          impactIntensity = engine.landingImpactIntensity,
          wallContactDir = engine.wallContactDir,
          accelX = engine.locomotionAccelX,
          facingRight = engine.facingRight,
          isBraking = engine.isGroundBraking,
          climbPhase = engine.interpClimbPhase(interpAlpha),
        )
      val stateElapsed = (engine.stateDuration - engine.stateTimer).coerceAtLeast(0f)
      val dodgeIFrame = CombatSystem.isDodgeIFrameActive(engine.playerState, stateElapsed)
      val shadowAlpha = if ((engine.invulnTimer > 0f || dodgeIFrame) && ((timeSec * 20f).toInt() % 2 == 0) && !engine.isDead) 0.55f else 1f
      val isAttack = engine.playerState in PLAYER_ATTACK_STATES

      // Parry Shockwave Ring
      if (engine.playerState == PlayerState.PARRY) {
        val center = project(drawPx, drawPy + 1.05f, 0f)
        val pProgress = if (engine.stateDuration > 0.0001f) engine.stateProgress else (engine.animTime / 0.22f).coerceIn(0f, 1f)
        drawCircle(
          Color(0xFF22D3EE).copy(alpha = (1f - pProgress) * 0.75f),
          radius = (0.5f + pProgress * 1.4f) * ppm,
          center = center,
          style = Stroke(width = (0.048f * ppm).coerceAtLeast(3.5f)),
        )
      }

      StickmanRig.drawStickman(
        scope = this,
        worldX = drawPx,
        worldY = drawPy,
        facingRight = engine.facingRight,
        pose = shadowPose,
        scale = 1f,
        pixelsPerMeter = ppm,
        project = ::project,
        rimColor = if (engine.playerState == PlayerState.PARRY) Color.White else Color(0xFF38BDF8),
        coreColor = Color(0xFF030508),
        alpha = shadowAlpha,
        weapon = equipped,
        isAttacking = isAttack,
        drawScarf = true,
        velX = engine.vx,
        timeSec = timeSec,
        textureLibrary = textureLibrary,
      )

      // Strike / Weapon Arc Trail VFX synchronized strictly with AttackPhase.ACTIVE & skeletal strike anchor
      if (isAttack && engine.currentAttackPhase == AttackPhase.ACTIVE) {
        val atkProg = if (engine.stateDuration > 0.0001f) engine.stateProgress else (engine.animTime / 0.28f).coerceIn(0f, 1f)
        val dir = if (engine.facingRight) 1f else -1f
        val anchors = StickmanRig.computeWorldSkeletonAnchors(drawPx, drawPy, engine.facingRight, shadowPose, 1f, equipped)
        val activeAttack = engine.activePlayerAttack
        val def = activeAttack?.definition
        val tipX: Float
        val tipY: Float
        val pivotX: Float
        val pivotY: Float
        when (def?.anchorKind) {
          HitboxAnchorKind.FOOT_RIGHT -> {
            tipX = anchors.footRX + dir * def.reachOffset
            tipY = anchors.footRY
            pivotX = anchors.hipX
            pivotY = anchors.hipY
          }
          HitboxAnchorKind.FOOT_LEFT -> {
            tipX = anchors.footLX + dir * def.reachOffset
            tipY = anchors.footLY
            pivotX = anchors.hipX
            pivotY = anchors.hipY
          }
          HitboxAnchorKind.FIST_LEFT -> {
            tipX = anchors.handLX + dir * def.reachOffset
            tipY = anchors.handLY
            pivotX = anchors.chestX
            pivotY = anchors.chestY
          }
          HitboxAnchorKind.FIST_RIGHT -> {
            tipX = anchors.handRX + dir * def.reachOffset
            tipY = anchors.handRY
            pivotX = anchors.chestX
            pivotY = anchors.chestY
          }
          HitboxAnchorKind.WEAPON_BLADE -> {
            tipX = anchors.weaponTipX + dir * def.reachOffset
            tipY = anchors.weaponTipY
            pivotX = anchors.weaponBaseX
            pivotY = anchors.weaponBaseY
          }
          else -> {
            tipX = anchors.weaponTipX
            tipY = anchors.weaponTipY
            pivotX = anchors.chestX
            pivotY = anchors.chestY
          }
        }
        val prevTipX = if (activeAttack != null && activeAttack.hasPrevSample) activeAttack.prevWeaponTipX else (pivotX + dir * 0.18f)
        val prevTipY = if (activeAttack != null && activeAttack.hasPrevSample) activeAttack.prevWeaponTipY else (tipY + 0.28f)
        val midX = (prevTipX + tipX) * 0.5f + dir * 0.14f
        val midY = (prevTipY + tipY) * 0.5f
        val p0 = project(prevTipX, prevTipY, 0f)
        val p1 = project(midX, midY, 0f)
        val p2 = project(tipX, tipY, 0f)
        val slashAlpha = (1f - ((atkProg - 0.16f) / 0.62f)).coerceIn(0.18f, 0.88f)
        slashPath.reset()
        slashPath.moveTo(p0.x, p0.y)
        slashPath.quadraticTo(p1.x, p1.y, p2.x, p2.y)
        drawPath(slashPath, color = Color(equipped.trailHex).copy(alpha = slashAlpha), style = Stroke(width = (0.065f * ppm).coerceAtLeast(4.5f), cap = StrokeCap.Round))
      }

      // 13. Particles & Atmospheric Rain
      for (pt in engine.particles) {
        val p = project(pt.x, pt.y, pt.z)
        val a = (pt.life / pt.maxLife).coerceIn(0f, 1f)
        drawCircle(Color(pt.colorHex).copy(alpha = a), radius = pt.size, center = p)
      }

      if (theme.rainEnabled && engine.saveData.settings.graphicsQuality.rainEnabled) {
        val dropCount = if (engine.saveData.settings.graphicsQuality.maxParticles > 80) 52 else 24
        for (i in 0 until dropCount) {
          val rx = ((i * 97f + timeSec * 140f) % (w + 120f)) - 60f
          val ry = ((i * 151f + timeSec * 780f) % (h + 80f)) - 40f
          drawLine(Color(0x28BAE6FD), Offset(rx, ry), Offset(rx - 7f, ry + 20f), strokeWidth = 1.4f)
        }
      }

      // 14. Floating Callouts
      for (c in engine.callouts) {
        val p = project(c.x, c.y, 0f)
        val a = ((c.life / c.maxLife).coerceIn(0f, 1f) * 255).toInt()
        textPaint.color = Color(c.colorHex).toArgb()
        textPaint.alpha = a
        textPaint.textSize = (ppm * 0.28f).coerceIn(20f, 36f)
        drawContext.canvas.nativeCanvas.drawText(c.text, p.x, p.y, textPaint)
      }

      // 15. Optional Internal Physics & Combat Debug Overlay (disabled by default)
      if (engine.saveData.settings.debugPhysicsOverlay) {
        drawPhysicsDebugOverlay(engine.buildPhysicsDebugSnapshot(), ::project, ppm, w, h)
      }
    }
  }

  private fun DrawScope.drawDebugAabb(box: DebugBox, project: (Float, Float, Float) -> Offset, strokeW: Float, fillAlpha: Float = 0.08f) {
    val tl = project(box.minX, box.maxY, 0f)
    val br = project(box.maxX, box.minY, 0f)
    val rw = (br.x - tl.x).coerceAtLeast(2f)
    val rh = (br.y - tl.y).coerceAtLeast(2f)
    val col = Color(box.colorHex)
    drawRect(col.copy(alpha = fillAlpha), topLeft = tl, size = Size(rw, rh))
    drawRect(col.copy(alpha = 0.9f), topLeft = tl, size = Size(rw, rh), style = Stroke(width = strokeW))
    if (box.label.isNotEmpty()) {
      textPaint.color = col.toArgb()
      textPaint.alpha = 230
      textPaint.textSize = 16f
      drawContext.canvas.nativeCanvas.drawText(box.label, (tl.x + br.x) * 0.5f, tl.y - 5f, textPaint)
    }
  }

  private fun DrawScope.drawPhysicsDebugOverlay(
    snap: PhysicsDebugSnapshot,
    project: (Float, Float, Float) -> Offset,
    ppm: Float,
    screenW: Float,
    screenH: Float,
  ) {
    snap.hurtboxes.forEach { drawDebugAabb(it, project, strokeW = 1.5f, fillAlpha = 0.06f) }
    snap.enemyColliders.forEach { drawDebugAabb(it, project, strokeW = 2.2f, fillAlpha = 0.05f) }
    drawDebugAabb(snap.playerCollider, project, strokeW = 2.6f, fillAlpha = 0.07f)
    snap.activeHitboxes.forEach { drawDebugAabb(it, project, strokeW = 2.8f, fillAlpha = 0.14f) }
    snap.projectileBoxes.forEach { drawDebugAabb(it, project, strokeW = 2.0f, fillAlpha = 0.15f) }

    snap.activeSegments.forEach { seg ->
      val p1 = project(seg.x1, seg.y1, 0f)
      val p2 = project(seg.x2, seg.y2, 0f)
      drawLine(Color(seg.colorHex).copy(alpha = 0.72f), p1, p2, strokeWidth = (seg.thicknessMeters * ppm).coerceAtLeast(6f), cap = StrokeCap.Round)
    }
    snap.velocitySegments.forEach { seg ->
      val p1 = project(seg.x1, seg.y1, 0f)
      val p2 = project(seg.x2, seg.y2, 0f)
      drawLine(Color(seg.colorHex).copy(alpha = 0.92f), p1, p2, strokeWidth = 3f, cap = StrokeCap.Round)
    }

    if (snap.statusLines.isNotEmpty()) {
      val boxW = 390f.coerceAtMost(screenW * 0.5f)
      val boxH = 22f * snap.statusLines.size + 14f
      val bx = (screenW - boxW) * 0.5f
      val by = (screenH - boxH - 12f).coerceAtLeast(12f)
      drawRect(Color(0xBB020617), topLeft = Offset(bx, by), size = Size(boxW, boxH))
      drawRect(Color(0xFF22D3EE), topLeft = Offset(bx, by), size = Size(boxW, boxH), style = Stroke(width = 1.5f))
      textPaint.color = Color(0xFFBAE6FD).toArgb()
      textPaint.alpha = 245
      textPaint.textSize = 18f
      snap.statusLines.forEachIndexed { idx, line ->
        drawContext.canvas.nativeCanvas.drawText(line, screenW * 0.5f, by + 22f + idx * 21f, textPaint)
      }
    }
  }

  private fun DrawScope.drawParallaxSkyline(
    w: Float,
    h: Float,
    camX: Float,
    factor: Float,
    baseColor: Color,
    windowAlpha: Float,
    count: Int,
    seedOffset: Int,
    textureLibrary: GameTextureLibrary?,
    chapterIndex: Int,
  ) {
    val tileW = w * 1.4f
    val shift = (camX * factor * 24f) % tileW
    val colW = tileW / count
    for (pass in 0..1) {
      for (i in 0 until count) {
        val x = i * colW - shift + pass * tileW
        if (x + colW < 0 || x > w) continue
        val hash = ((i + seedOffset) * 37 + 13) % 10
        val bh = h * (0.34f + hash * 0.052f)
        val topY = h - bh
        drawRect(baseColor, topLeft = Offset(x, topY), size = Size(colW + 1f, bh))
        if (textureLibrary != null) {
          val bounds = Rect(x, topY, x + colW + 1f, h)
          skylinePath.reset()
          skylinePath.addRect(bounds)
          drawMaterialTexture(skylinePath, textureLibrary.material(i * 7 + seedOffset + chapterIndex * 11), bounds, alpha = 0.22f)
        }
        val roofSeed = (i * 17 + seedOffset + chapterIndex * 3) % 7
        if (roofSeed == 0) {
          drawRect(Color(0xFF263449), Offset(x + colW * 0.12f, topY - 5f), Size(colW * 0.76f, 5f))
          drawLine(Color(0xFF64748B).copy(alpha = 0.55f), Offset(x + colW * 0.18f, topY - 7f), Offset(x + colW * 0.82f, topY - 7f), strokeWidth = 1.2f)
        } else if (roofSeed == 3) {
          drawLine(Color(0xFF475569).copy(alpha = 0.65f), Offset(x + colW * 0.35f, topY), Offset(x + colW * 0.35f, topY - h * 0.08f), strokeWidth = 2f)
          drawCircle(Color(0xFFF59E0B).copy(alpha = 0.6f), radius = 2.4f, center = Offset(x + colW * 0.35f, topY - h * 0.08f))
        }
        if (windowAlpha > 0f && hash % 2 == 0) {
          val winW = colW * 0.16f
          for (wy in 0 until 3) {
            val yy = topY + 18f + wy * 24f
            if (yy < h - 24f) {
              drawRect(Color(0xFF38BDF8).copy(alpha = windowAlpha), topLeft = Offset(x + colW * 0.25f, yy), size = Size(winW, 8f))
              drawRect(Color(0xFFF59E0B).copy(alpha = windowAlpha * 0.65f), topLeft = Offset(x + colW * 0.58f, yy + 5f), size = Size(winW, 8f))
            }
          }
        }
      }
    }
  }

  private fun DrawScope.drawWorldProp(
    prop: com.example.game.model.WorldProp,
    project: (Float, Float, Float) -> Offset,
    ppm: Float,
    timeSec: Float,
    textureLibrary: GameTextureLibrary?,
    chapterIndex: Int,
  ) {
    val accent = Color(prop.accentColor)
    when (prop.kind) {
      PropKind.WATER_TANK -> {
        val legLBot = project(prop.x + 0.3f, prop.y, prop.z)
        val legLTop = project(prop.x + 0.3f, prop.y + 1.4f, prop.z)
        val legRBot = project(prop.x + prop.width - 0.3f, prop.y, prop.z)
        val legRTop = project(prop.x + prop.width - 0.3f, prop.y + 1.4f, prop.z)
        drawLine(Color(0xFF2B394F), legLBot, legLTop, strokeWidth = 4f)
        drawLine(Color(0xFF2B394F), legRBot, legRTop, strokeWidth = 4f)
        val tl = project(prop.x, prop.y + prop.height, prop.z)
        val br = project(prop.x + prop.width, prop.y + 1.3f, prop.z)
        drawRect(Color(0xFF1A2639), topLeft = tl, size = Size((br.x - tl.x).coerceAtLeast(4f), (br.y - tl.y).coerceAtLeast(4f)))
        val bounds = Rect(tl.x, tl.y, maxOf(tl.x + 4f, br.x), maxOf(tl.y + 4f, br.y))
        skylinePath.reset()
        skylinePath.addRect(bounds)
        textureLibrary?.let { drawMaterialTexture(skylinePath, it.material(12 + chapterIndex * 3), bounds, alpha = 0.5f) }
        drawLine(accent.copy(alpha = 0.5f), tl, Offset(br.x, tl.y), strokeWidth = 2.5f)
      }
      PropKind.NEON_BILLBOARD -> {
        val tl = project(prop.x, prop.y + prop.height, prop.z)
        val br = project(prop.x + prop.width, prop.y, prop.z)
        val sz = Size((br.x - tl.x).coerceAtLeast(8f), (br.y - tl.y).coerceAtLeast(8f))
        drawRect(Color(0xFF0E1729), topLeft = tl, size = sz)
        val bounds = Rect(tl.x, tl.y, tl.x + sz.width, tl.y + sz.height)
        skylinePath.reset()
        skylinePath.addRect(bounds)
        textureLibrary?.let { drawMaterialTexture(skylinePath, it.material(40 + chapterIndex * 5), bounds, alpha = 0.5f) }
        drawRect(accent.copy(alpha = 0.75f), topLeft = tl, size = sz, style = Stroke(width = 3f))
        if (prop.label.isNotEmpty()) {
          textPaint.color = accent.toArgb()
          textPaint.alpha = 210
          textPaint.textSize = (ppm * 0.28f).coerceIn(14f, 32f)
          drawContext.canvas.nativeCanvas.drawText(prop.label, tl.x + sz.width * 0.5f, tl.y + sz.height * 0.62f, textPaint)
        }
      }
      PropKind.ANTENNA -> {
        val bot = project(prop.x, prop.y, prop.z)
        val top = project(prop.x, prop.y + prop.height, prop.z)
        drawLine(Color(0xFF334155), bot, top, strokeWidth = 3f)
        if (sin(timeSec * 4.5f) > 0f) drawCircle(Color(0xFFF43F5E), radius = 5f, center = top)
      }
      PropKind.WARNING_LIGHT -> {
        val bot = project(prop.x, prop.y, prop.z)
        val top = project(prop.x, prop.y + prop.height, prop.z)
        drawLine(Color(0xFF334155), bot, top, strokeWidth = 3f)
        val pulse = 0.35f + abs(sin(timeSec * 5.2f)) * 0.65f
        drawCircle(accent.copy(alpha = pulse * 0.28f), radius = 22f, center = top)
        drawCircle(accent.copy(alpha = pulse), radius = 5.5f, center = top)
      }
      PropKind.STEAM_VENT -> {
        val tl = project(prop.x, prop.y + prop.height, prop.z)
        val br = project(prop.x + prop.width, prop.y, prop.z)
        drawRect(Color(0xFF1E293B), topLeft = tl, size = Size((br.x - tl.x).coerceAtLeast(6f), (br.y - tl.y).coerceAtLeast(4f)))
        val bounds = Rect(tl.x, tl.y, maxOf(tl.x + 6f, br.x), maxOf(tl.y + 4f, br.y))
        skylinePath.reset()
        skylinePath.addRect(bounds)
        textureLibrary?.let { drawMaterialTexture(skylinePath, it.material(48 + chapterIndex * 3), bounds, alpha = 0.48f) }
        for (i in 0..2) {
          val phase = ((timeSec * 0.9f + i * 0.33f) % 1f)
          val sp = project(prop.x + prop.width * 0.5f + sin(timeSec * 3f + i) * 0.2f, prop.y + prop.height + phase * 1.8f, prop.z)
          drawCircle(Color(0xFFCBD5E1).copy(alpha = (1f - phase) * 0.22f), radius = 10f + phase * 14f, center = sp)
        }
      }
      PropKind.PIPE_NETWORK -> {
        val tl = project(prop.x, prop.y + prop.height + 1.8f, prop.z)
        val br = project(prop.x + prop.width, prop.y + 1.8f, prop.z)
        drawRect(Color(0xFF283548), topLeft = tl, size = Size((br.x - tl.x).coerceAtLeast(8f), (br.y - tl.y).coerceAtLeast(4f)))
        val bounds = Rect(tl.x, tl.y, maxOf(tl.x + 8f, br.x), maxOf(tl.y + 4f, br.y))
        skylinePath.reset()
        skylinePath.addRect(bounds)
        textureLibrary?.let { drawMaterialTexture(skylinePath, it.material(16 + chapterIndex * 7), bounds, alpha = 0.42f) }
        drawLine(Color(0xFF64748B), tl, Offset(br.x, tl.y), strokeWidth = 2f)
      }
      PropKind.VENT_UNIT -> {
        val tl = project(prop.x, prop.y + prop.height, prop.z)
        val br = project(prop.x + prop.width, prop.y, prop.z)
        drawRect(Color(0xFF1E293B), topLeft = tl, size = Size((br.x - tl.x).coerceAtLeast(4f), (br.y - tl.y).coerceAtLeast(4f)))
        val bounds = Rect(tl.x, tl.y, maxOf(tl.x + 4f, br.x), maxOf(tl.y + 4f, br.y))
        skylinePath.reset()
        skylinePath.addRect(bounds)
        textureLibrary?.let { drawMaterialTexture(skylinePath, it.material(8 + chapterIndex * 5), bounds, alpha = 0.5f) }
      }
      PropKind.SEARCHLIGHT -> {
        val base = project(prop.x, prop.y, prop.z)
        val top = project(prop.x, prop.y + prop.height, prop.z)
        drawLine(Color(0xFF334155), base, top, strokeWidth = 4f)
        val sweepX = top.x + sin(timeSec * 1.1f) * 260f
        beamPath.reset()
        beamPath.moveTo(top.x, top.y)
        beamPath.lineTo(sweepX - 70f, 0f)
        beamPath.lineTo(sweepX + 70f, 0f)
        beamPath.close()
        drawPath(beamPath, brush = Brush.verticalGradient(listOf(Color(0x05F59E0B), Color(0x28F59E0B))))
      }
      PropKind.HELI_PAD -> {
        val fl = project(prop.x - prop.width * 0.5f, prop.y + 0.08f, -1.6f)
        val fr = project(prop.x + prop.width * 0.5f, prop.y + 0.08f, -1.6f)
        drawLine(accent, fl, fr, strokeWidth = 5f)
        val beacon = project(prop.x, prop.y + 1.4f, 0f)
        drawCircle(accent.copy(alpha = 0.24f + abs(sin(timeSec * 3f)) * 0.25f), radius = 32f, center = beacon)
        drawCircle(accent, radius = 8f, center = beacon)
      }
    }
  }
}
