package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.audio.SoundEngine
import com.example.game.camera.CameraConfig
import com.example.game.data.SaveManager
import com.example.game.engine.GameEngine
import com.example.game.model.Enemy
import com.example.game.model.EnemyAIState
import com.example.game.model.EnemyType
import com.example.game.model.Platform
import com.example.game.model.PlatformKind
import com.example.game.model.PlayerState
import com.example.game.physics.PhysicsConfig
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CameraSystemTest {

  private lateinit var engine: GameEngine

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    context.getSharedPreferences("shadow_last_run_save_v1", Context.MODE_PRIVATE).edit().clear().commit()
    val saveManager = SaveManager(context)
    val sound = SoundEngine().apply {
      sfxVolume = 0f
      musicVolume = 0f
    }
    engine = GameEngine(saveManager, sound)
    engine.startChapter(1, fromCheckpoint = false)
    engine.skipIntro()
    engine.setRandomSeed(42L)
  }

  private fun clearToCameraArena() {
    engine.platforms.clear()
    engine.obstacles.clear()
    engine.enemies.clear()
    engine.collectibles.clear()
    engine.checkpoints.clear()
    engine.platforms.add(Platform("cam_floor", x = -4f, y = 0f, width = 100f, height = 12f, kind = PlatformKind.ROOFTOP))
    engine.minX = -3f
    engine.maxX = 95f
    engine.px = 30f
    engine.py = 0f
    engine.vx = 0f
    engine.vy = 0f
    engine.grounded = true
    engine.facingRight = true
    engine.playerState = PlayerState.IDLE
    engine.camera.setViewportAspectRatio(16f / 9f)
    engine.camera.snapTo(engine.px, engine.py, engine.facingRight, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)
  }

  private fun stepFixed(frames: Int) {
    repeat(frames) { engine.step(PhysicsConfig.FIXED_DT) }
  }

  private fun normalizedScreenX(wx: Float): Float {
    val spanY = engine.camera.verticalSpanMeters(engine.saveData.settings)
    val visW = (spanY * engine.camera.viewportAspectRatio) / engine.camZoom
    return 0.50f + (wx - engine.camX) / visW
  }

  private fun normalizedScreenY(wy: Float): Float {
    val spanY = engine.camera.verticalSpanMeters(engine.saveData.settings)
    val visH = spanY / engine.camZoom
    return CameraConfig.SCREEN_CENTER_Y_RATIO - (wy - engine.camY) / visH
  }

  @Test
  fun `01 player rests in 38-42 percent horizontal and 60-65 percent vertical framing`() {
    clearToCameraArena()
    stepFixed(15)
    val sx = normalizedScreenX(engine.px)
    val sy = normalizedScreenY(engine.py)
    assertTrue("Player horizontal framing ($sx) should sit near 38-42%", sx in 0.37f..0.43f)
    assertTrue("Player vertical framing ($sy) should sit in 60-65% height", sy in 0.60f..0.65f)
  }

  @Test
  fun `02 dead zone suppresses jitter during tiny idle micro-steps`() {
    clearToCameraArena()
    val startCamX = engine.camX
    val startCamY = engine.camY
    // Simulate tiny micro-step inside dead zone
    engine.px += 0.14f
    stepFixed(6)
    assertEquals("Camera X should stay calm inside subtle dead zone", startCamX, engine.camX, 0.02f)
    assertEquals("Camera Y should stay locked on stable ground", startCamY, engine.camY, 0.01f)
  }

  @Test
  fun `03 look-ahead expands smoothly while running and eases without snap on reversal`() {
    clearToCameraArena()
    engine.input.joystickX = 0.8f
    stepFixed(45)
    val leadRight = engine.camX - engine.px
    assertTrue("Running right should establish forward look-ahead ($leadRight)", leadRight > 1.0f)

    // Reverse direction abruptly and confirm smooth transition across frames without instant flip
    engine.input.joystickX = -0.9f
    stepFixed(3)
    val earlyDelta = abs(engine.camX - engine.prevPx)
    assertTrue("Direction reversal should transition smoothly without instant snap ($earlyDelta)", earlyDelta < 2.2f)

    stepFixed(60)
    val leadLeft = engine.px - engine.camX
    assertTrue("Running left should transition camera ahead on left ($leadLeft)", leadLeft > 0.9f)
  }

  @Test
  fun `04 jump and fall track smoothly while staying inside visible viewport bounds`() {
    clearToCameraArena()
    val groundCamY = engine.camY
    engine.input.triggerJump()
    stepFixed(35)
    assertTrue("High ascent should lift camera vertically", engine.camY > groundCamY + 0.5f)
    val syApex = normalizedScreenY(engine.py)
    assertTrue("Jumping player must stay comfortably visible inside vertical frame ($syApex)", syApex in 0.18f..0.82f)

    engine.input.releaseJump()
    stepFixed(60)
    assertTrue(engine.grounded)
    assertEquals("Landing should smoothly settle camera back toward ground focus", groundCamY, engine.camY, 0.15f)
  }

  @Test
  fun `05 multi-enemy combat and boss encounters zoom out smoothly and restore when clear`() {
    clearToCameraArena()
    val e1 = Enemy("m1", EnemyType.BASIC_FIGHTER, x = 33.5f, y = 0f, patrolMinX = 28f, patrolMaxX = 38f)
    val e2 = Enemy("m2", EnemyType.FAST_ATTACKER, x = 35.0f, y = 0f, patrolMinX = 28f, patrolMaxX = 38f)
    val e3 = Enemy("m3", EnemyType.DEFENSIVE_FIGHTER, x = 36.2f, y = 0f, patrolMinX = 28f, patrolMaxX = 38f)
    engine.enemies.addAll(listOf(e1, e2, e3))

    stepFixed(45)
    assertTrue("Multiple approaching enemies should trigger subtle zoom out (${engine.camZoom})", engine.camZoom < 0.81f)
    assertTrue("Camera X should frame player and enemies together", normalizedScreenX(engine.px) in 0.20f..0.75f)

    // Clear enemies -> zoom recovers back toward 1.0f
    engine.enemies.forEach { it.aiState = EnemyAIState.DEFEATED }
    stepFixed(90)
    assertEquals("Zoom should return smoothly to default after combat ends", CameraConfig.DEFAULT_ZOOM, engine.camZoom, 0.03f)

    // Boss framing
    val boss = Enemy("cam_boss", EnemyType.BOSS_ENFORCER, x = 36.5f, y = 0f, patrolMinX = 25f, patrolMaxX = 45f)
    engine.enemies.clear()
    engine.enemies.add(boss)
    stepFixed(50)
    assertTrue("Boss encounter should widen framing (${engine.camZoom})", engine.camZoom <= 0.75f)
    assertTrue("Player must remain clearly visible during boss framing", normalizedScreenX(engine.px) in 0.18f..0.82f)
  }

  @Test
  fun `06 level boundaries prevent void exposure across 16-9 and wide 20-9 aspects`() {
    clearToCameraArena()
    // Test ultra-wide 20:9 mobile screen (e.g., Galaxy S21 Ultra) at extreme left and right edges
    engine.camera.setViewportAspectRatio(20f / 9f)
    engine.px = engine.minX + 0.3f
    engine.facingRight = false
    engine.camera.snapTo(engine.px, engine.py, engine.facingRight, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)
    stepFixed(20)

    val spanY = engine.camera.verticalSpanMeters(engine.saveData.settings)
    val halfVisW = (spanY * engine.camera.viewportAspectRatio) / (2f * engine.camZoom)
    val visibleLeft = engine.camX - halfVisW
    assertTrue("Left viewport edge ($visibleLeft) must not expose void before worldLeft (${engine.minX - 0.8f})", visibleLeft >= (engine.minX - 0.85f))
    assertTrue("Player near left edge must remain visible on screen", normalizedScreenX(engine.px) >= 0.04f)

    engine.px = engine.maxX - 0.3f
    engine.facingRight = true
    stepFixed(35)
    val halfVisWRight = (spanY * engine.camera.viewportAspectRatio) / (2f * engine.camZoom)
    val visibleRight = engine.camX + halfVisWRight
    assertTrue("Right viewport edge ($visibleRight) must not expose void past worldRight (${engine.maxX + 0.8f})", visibleRight <= (engine.maxX + 0.85f))
  }

  @Test
  fun `07 camera shake stays isolated from tracking and interpolation smoothly blends`() {
    clearToCameraArena()
    stepFixed(5)
    val trackedX = engine.camX
    val trackedY = engine.camY
    engine.camera.addShake(0.6f, engine.saveData.settings)
    assertTrue(engine.camShake > 0.4f)
    stepFixed(10)
    assertEquals("Shake must never shift core camera tracking X", trackedX, engine.camX, 0.01f)
    assertEquals("Shake must never shift core camera tracking Y", trackedY, engine.camY, 0.01f)
    assertTrue("Shake trauma must decay steadily without continuous shaking", engine.camShake < 0.3f)

    // Verify render interpolation between prevCamX and camX
    engine.input.joystickX = 1.0f
    stepFixed(10)
    val midRender = engine.camera.renderCamX(0.5f)
    val expectedMid = (engine.camera.prevCamX + engine.camera.camX) * 0.5f
    assertEquals("Interpolated camera position should blend linearly with renderAlpha", expectedMid, midRender, 0.0001f)
  }

  @Test
  fun `08 stopping from sprint smoothly decays look-ahead without overshoot or snap`() {
    clearToCameraArena()
    engine.input.joystickX = 1.0f
    engine.input.sprint = true
    stepFixed(45)
    val runLead = engine.camX - engine.px
    assertTrue("Running sprint should create extended look-ahead ($runLead)", runLead > 1.3f)

    engine.input.joystickX = 0f
    engine.input.sprint = false
    stepFixed(60)
    val restLead = engine.camX - engine.px
    assertTrue("Stopping must smoothly reduce look-ahead back toward idle offset ($restLead < $runLead)", restLead < runLead - 0.3f)
    assertTrue("Stopped player must settle near 38-42% screen width", normalizedScreenX(engine.px) in 0.37f..0.43f)
  }

  @Test
  fun `09 frame rate independence produces matching camera framing across 30hz 60hz and 120hz`() {
    fun runAndReadCam(hz: Int): Float {
      setUp()
      clearToCameraArena()
      engine.input.joystickX = 0.85f
      val dt = 1f / hz
      repeat(hz) { engine.step(dt) }
      return engine.camX - engine.px
    }
    val lead30 = runAndReadCam(30)
    val lead60 = runAndReadCam(60)
    val lead120 = runAndReadCam(120)
    assertEquals("30Hz camera lead should match 60Hz closely", lead60, lead30, 0.14f)
    assertEquals("120Hz camera lead should match 60Hz closely", lead60, lead120, 0.08f)
  }

  @Test
  fun `10 single melee attack swing does not cause sudden camera zoom or jump`() {
    clearToCameraArena()
    val zoomBefore = engine.camZoom
    val camYBefore = engine.camY
    engine.input.triggerLightAttack()
    stepFixed(10)
    assertEquals("Attack swing must not trigger abrupt zoom change", zoomBefore, engine.camZoom, 0.01f)
    assertEquals("Grounded attack swing must not shift vertical camera", camYBefore, engine.camY, 0.01f)
  }

  @Test
  fun `11 pause suppresses visual shake offset and reducedScreenShake disables trauma`() {
    clearToCameraArena()
    engine.camera.addShake(0.75f, engine.saveData.settings)
    engine.camera.updateVisualShakeOffsetPx(timeSec = 1.25f, pixelsPerMeter = 160f, isPaused = true)
    assertEquals(0f, engine.camera.shakeOffsetPxX, 0.0001f)
    assertEquals(0f, engine.camera.shakeOffsetPxY, 0.0001f)

    engine.camera.snapTo(engine.px, engine.py, engine.facingRight, engine.minX, engine.maxX, engine.deathY, engine.saveData.settings)
    engine.updateSettings { it.copy(reducedScreenShake = true) }
    engine.camera.addShake(0.90f, engine.saveData.settings)
    assertEquals("reducedScreenShake=true must suppress all camera trauma", 0f, engine.camShake, 0.0001f)
  }

  @Test
  fun `12 single active engaged enemy gently improves awareness while preserving default zoom`() {
    clearToCameraArena()
    val threat = Enemy("solo_threat", EnemyType.BASIC_FIGHTER, x = 34.5f, y = 0f, patrolMinX = 28f, patrolMaxX = 38f)
    threat.aiState = EnemyAIState.CHASE
    engine.enemies.add(threat)
    stepFixed(30)
    assertTrue("Camera should maintain readable default zoom near 0.85f for solo enemy", engine.camZoom >= 0.83f)
    assertTrue("Player must remain clearly visible on screen", normalizedScreenX(engine.px) in 0.25f..0.55f)
  }
}
