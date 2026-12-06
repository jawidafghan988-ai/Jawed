package com.example.game.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicsConfigTest {
  @Test
  fun jumpVelocityReachesConfiguredApexHeight() {
    val targetHeight = PhysicsConfig.JUMP_HEIGHT_NORMAL
    val velocity = PhysicsConfig.jumpVelocityForHeight(targetHeight)
    val calculatedHeight = velocity * velocity / (2f * PhysicsConfig.GRAVITY)
    assertEquals(targetHeight, calculatedHeight, 0.0001f)
  }

  @Test
  fun nonPositiveJumpHeightProducesNoUpwardVelocity() {
    assertEquals(0f, PhysicsConfig.jumpVelocityForHeight(0f), 0f)
    assertEquals(0f, PhysicsConfig.jumpVelocityForHeight(-1f), 0f)
  }

  @Test
  fun exponentialDampingDoesNotChangeValueWhenDeltaIsZero() {
    assertEquals(8f, PhysicsConfig.expDamp(8f, 9.5f, 0f), 0f)
  }

  @Test
  fun exponentialDampingReducesMagnitudeWithoutChangingDirection() {
    val initial = -7.8f
    val damped = PhysicsConfig.expDamp(initial, 9.5f, PhysicsConfig.FIXED_DT)
    assertTrue(kotlin.math.abs(damped) < kotlin.math.abs(initial))
    assertTrue(damped < 0f)
  }
}
