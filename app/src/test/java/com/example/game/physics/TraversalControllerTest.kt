package com.example.game.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TraversalControllerTest {
  @Test
  fun lowBarrierSelectsVaultAtRunningSpeed() {
    val action = TraversalController.selectAction(
      TraversalInput(moveX = 1f, grounded = true, obstacle = ObstacleClass.LOW_BARRIER),
      speed = 3.5f,
    )
    assertEquals(TraversalAction.VAULT, action)
  }

  @Test
  fun fastChestHighObstacleSelectsKongVault() {
    val action = TraversalController.selectAction(
      TraversalInput(moveX = 1f, grounded = true, obstacle = ObstacleClass.CHEST_HIGH),
      speed = 6.0f,
    )
    assertEquals(TraversalAction.KONG_VAULT, action)
  }

  @Test
  fun sprintCrouchEntersSlideAndUsesLowCollider() {
    val result = TraversalController.step(
      previous = TraversalState(),
      input = TraversalInput(moveX = 1f, sprintHeld = true, crouchHeld = true, grounded = true),
      horizontalVelocity = 6.0f,
      dt = 1f / 60f,
    )
    assertEquals(TraversalAction.SLIDE, result.state.action)
    assertEquals(BodyStance.SLIDING, result.state.stance)
    assertEquals(TraversalTuning.SLIDE_HEIGHT, result.colliderHeight, 0.0001f)
  }

  @Test
  fun slideLosesSpeedOverTime() {
    val first = TraversalController.step(
      TraversalState(),
      TraversalInput(moveX = 1f, sprintHeld = true, crouchHeld = true),
      horizontalVelocity = 7f,
      dt = 1f / 60f,
    )
    val second = TraversalController.step(
      first.state,
      TraversalInput(moveX = 1f, grounded = true),
      horizontalVelocity = first.state.slideSpeed,
      dt = 0.1f,
    )
    assertTrue(second.state.slideSpeed < first.state.slideSpeed)
    assertEquals(BodyStance.SLIDING, second.state.stance)
  }

  @Test
  fun standingRequiresEnoughHeadroom() {
    assertTrue(TraversalController.canStandInClearance(1.8f))
    assertTrue(!TraversalController.canStandInClearance(1.2f))
  }
}
