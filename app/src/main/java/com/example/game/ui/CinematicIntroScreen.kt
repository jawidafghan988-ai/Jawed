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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.RajdhaniFontFamily
import com.example.ui.theme.ShadowBorder
import com.example.ui.theme.ShadowCrimson
import com.example.ui.theme.ShadowCrimsonDeep
import com.example.ui.theme.ShadowObsidian
import com.example.ui.theme.ShadowSurface
import com.example.ui.theme.ShadowTextMuted
import com.example.ui.theme.ShadowTextPrimary
import com.example.ui.theme.ShadowTextSecondary
import kotlin.math.PI
import kotlin.math.sin

object IntroTimeline {
  const val SCENE_1_END = 0.65f
  const val SCENE_2_END = 2.55f
  const val SCENE_3_END = 4.45f
  const val TOTAL_DURATION = 5.10f
}

@Composable
fun CinematicIntroScreen(
  isPaused: Boolean,
  onSkipClickSound: () -> Unit,
  onFinished: () -> Unit,
) {
  var elapsedSec by remember { mutableFloatStateOf(0f) }
  var hasCompleted by remember { mutableStateOf(false) }

  val completeOnce = {
    if (!hasCompleted) {
      hasCompleted = true
      onFinished()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      // Ensure no further callbacks after composition leaves tree
      hasCompleted = true
    }
  }

  LaunchedEffect(isPaused) {
    if (isPaused || hasCompleted) return@LaunchedEffect
    var lastNanos = withFrameNanos { it }
    while (!isPaused && !hasCompleted) {
      withFrameNanos { now ->
        val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastNanos = now
        elapsedSec += dt
        if (elapsedSec >= IntroTimeline.TOTAL_DURATION) {
          completeOnce()
        }
      }
    }
  }

  val t = elapsedSec.coerceIn(0f, IntroTimeline.TOTAL_DURATION)

  // Scene 1: Atmospheric haze breathing in
  val glowAlpha = smoothRamp(t, 0.08f, 0.70f) * (1f - 0.55f * smoothRamp(t, 4.45f, 5.10f))

  // Scene 2: SHADOW / THE LAST RUN
  val titleIn = smoothRamp(t, 0.65f, 1.15f)
  val titleOut = 1f - smoothRamp(t, 2.20f, 2.55f)
  val titleAlpha = (titleIn * titleOut).coerceIn(0f, 1f)
  val titleScale = 0.94f + 0.06f * smoothRamp(t, 0.65f, 2.45f)
  val ruleWidthFraction = smoothRamp(t, 0.85f, 1.45f)

  // Scene 3: CREATED BY JAWED / A BAMIK COMPANY PRODUCTION
  val creditIn = smoothRamp(t, 2.60f, 3.10f)
  val creditOut = 1f - smoothRamp(t, 4.15f, 4.55f)
  val creditAlpha = (creditIn * creditOut).coerceIn(0f, 1f)
  val creditScale = 0.96f + 0.04f * smoothRamp(t, 2.60f, 4.45f)

  // Scene 4: Fade out into main menu
  val overallFadeOut = 1f - smoothRamp(t, 4.55f, 5.10f)
  val skipAlpha = (0.35f + 0.65f * smoothRamp(t, 0.25f, 0.75f)) * overallFadeOut

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(ShadowObsidian)
        .testTag("cinematic_intro_screen"),
  ) {
    // Atmospheric obsidian canvas with subtle crimson vignette and drifting dust motes
    Canvas(modifier = Modifier.fillMaxSize().alpha(overallFadeOut)) {
      val w = size.width
      val h = size.height

      drawRect(
        brush =
          Brush.radialGradient(
            colors = listOf(ShadowCrimsonDeep.copy(alpha = 0.28f * glowAlpha), ShadowObsidian),
            center = Offset(w * 0.5f, h * 0.48f),
            radius = maxOf(w, h) * 0.58f,
          ),
      )

      // Subtle architectural rooftop horizon silhouette near bottom edge
      val baseRoofY = h * 0.84f
      drawRect(
        color = Color(0xFF080A0F).copy(alpha = 0.75f * glowAlpha),
        topLeft = Offset(0f, baseRoofY),
        size = androidx.compose.ui.geometry.Size(w, h - baseRoofY),
      )
      drawLine(
        color = ShadowCrimson.copy(alpha = 0.28f * glowAlpha),
        start = Offset(w * 0.14f, baseRoofY),
        end = Offset(w * 0.86f, baseRoofY),
        strokeWidth = 1.5f,
      )

      // Restrained drifting ash / dust motes
      for (i in 0 until 18) {
        val phase = (i * 0.37f) + t * (0.28f + (i % 3) * 0.08f)
        val px = ((i * 113f + t * (16f + (i % 4) * 5f)) % (w + 40f)) - 20f
        val py = ((i * 71f + sin(phase * PI.toFloat()) * 14f) % (h * 0.82f)) + h * 0.08f
        val dotAlpha = (0.14f + 0.18f * (i % 3) / 2f) * glowAlpha
        drawCircle(
          color = if (i % 5 == 0) ShadowCrimson.copy(alpha = dotAlpha * 1.3f) else Color(0xFFCBD5E1).copy(alpha = dotAlpha),
          radius = 1.3f + (i % 2) * 0.9f,
          center = Offset(px, py),
        )
      }
    }

    // Scene 2: Title Reveal
    if (t >= 0.55f && t <= 2.65f) {
      Column(
        modifier =
          Modifier
            .align(Alignment.Center)
            .graphicsLayer {
              alpha = titleAlpha * overallFadeOut
              scaleX = titleScale
              scaleY = titleScale
            }
            .padding(horizontal = 32.dp)
            .testTag("cinematic_intro_title"),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = stringResource(R.string.title_primary),
          style =
            MaterialTheme.typography.displayLarge.copy(
              fontFamily = RajdhaniFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 54.sp,
              letterSpacing = 12.sp,
            ),
          color = ShadowTextPrimary,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Box(
          modifier =
            Modifier
              .width((180f * ruleWidthFraction).dp)
              .height(2.dp)
              .background(
                Brush.horizontalGradient(
                  listOf(Color.Transparent, ShadowCrimson, ShadowCrimson, Color.Transparent),
                ),
              ),
        )
        Spacer(Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.title_subtitle),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontFamily = RajdhaniFontFamily,
              fontWeight = FontWeight.SemiBold,
              fontSize = 15.sp,
              letterSpacing = 6.sp,
            ),
          color = ShadowTextSecondary,
          textAlign = TextAlign.Center,
        )
      }
    }

    // Scene 3: Creator & Studio Branding
    if (t >= 2.50f && t <= 4.65f) {
      Column(
        modifier =
          Modifier
            .align(Alignment.Center)
            .graphicsLayer {
              alpha = creditAlpha * overallFadeOut
              scaleX = creditScale
              scaleY = creditScale
            }
            .padding(horizontal = 32.dp)
            .testTag("cinematic_intro_credits"),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = stringResource(R.string.branding_created_by_label),
          style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 4.sp),
          color = ShadowTextMuted,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.branding_creator_name),
          style =
            MaterialTheme.typography.headlineMedium.copy(
              fontFamily = RajdhaniFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 34.sp,
              letterSpacing = 8.sp,
            ),
          color = ShadowTextPrimary,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Box(
          modifier =
            Modifier
              .width(120.dp)
              .height(1.5.dp)
              .background(Brush.horizontalGradient(listOf(Color.Transparent, ShadowCrimson, Color.Transparent))),
        )
        Spacer(Modifier.height(12.dp))
        Text(
          text = stringResource(R.string.branding_production),
          style =
            MaterialTheme.typography.labelLarge.copy(
              fontFamily = RajdhaniFontFamily,
              fontWeight = FontWeight.SemiBold,
              fontSize = 14.sp,
              letterSpacing = 4.sp,
            ),
          color = ShadowTextSecondary,
          textAlign = TextAlign.Center,
        )
      }
    }

    // Persistent accessible Skip control inside safe area
    Row(
      modifier =
        Modifier
          .align(Alignment.BottomEnd)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .padding(horizontal = 24.dp, vertical = 18.dp)
          .alpha(skipAlpha.coerceIn(0f, 1f))
          .widthIn(min = 88.dp)
          .height(48.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(ShadowSurface.copy(alpha = 0.80f))
          .border(1.dp, ShadowBorder, RoundedCornerShape(8.dp))
          .clickable(
            role = Role.Button,
            onClick = {
              if (!hasCompleted) {
                onSkipClickSound()
                completeOnce()
              }
            },
          )
          .padding(horizontal = 16.dp)
          .testTag("cinematic_intro_skip_button"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(ShadowCrimson),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.btn_skip),
        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
        color = ShadowTextPrimary,
      )
    }
  }
}

private fun smoothRamp(t: Float, start: Float, end: Float): Float {
  if (end <= start) return if (t >= end) 1f else 0f
  val u = ((t - start) / (end - start)).coerceIn(0f, 1f)
  return u * u * (3f - 2f * u)
}
