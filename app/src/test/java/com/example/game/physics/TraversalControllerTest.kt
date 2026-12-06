package com.example.game.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TraversalControllerTest {
  @Test
  fun lowBarrierSelectsVaultAtRunningSpeed() {
    val action = TraversalController.selectAction(
      TraversalInput(moveX = 1f, obstacle = ObstacleClass.LOW_BARRIER),
      speed = 3.5f,
    )
    assertEquals(TraversalAction.VAULT, action)
  }

  @Test
  fun fastChestHighObstacleSelectsKongVault() {
    val action = TraversalController.selectAction(
      TraversalInput(moveX = 1f, obstacle = ObstacleClass.CHEST_HIGH),
      speed = 6.0f,
    )
    assertEquals(TraversalAction.KONG_VAULT, action)
  }

  @Test
  fun sprintCrouchEntersSlideWithSmoothLowColliderTransition() {
    val result = TraversalController.step(
      previous = TraversalState(),
      input = TraversalInput(moveX = 1f, sprintHeld = true, crouchHeld = true),
      horizontalVelocity = 6.0f,
      dt = 1f / 60f,
    )
    assertEquals(TraversalAction.SLIDE, result.state.action)
    assertEquals(BodyStance.SLIDING, result.state.stance)
    assertTrue(result.colliderHeight < PhysicsConfig.PLAYER_STAND_HEIGHT)
    assertTrue(result.colliderHeight > TraversalTuning.SLIDE_HEIGHT)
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
  @Test
  fun seatedAndLyingStatesUseDifferentCompactColliders() {
    assertEquals(0.78f, CollisionSystem.playerHeightForState(com.example.game.model.PlayerState.REST_SIT), 0.0001f)
    assertEquals(0.42f, CollisionSystem.playerHeightForState(com.example.game.model.PlayerState.REST_LYING), 0.0001f)
  }

  @Test
  fun lowCeilingPreventsStandingExpansion() {
    val previous = TraversalState(
      stance = BodyStance.CROUCHING,
      colliderHeight = TraversalTuning.CROUCH_HEIGHT,
    )
    val result = TraversalController.step(
      previous = previous,
      input = TraversalInput(
        moveX = 0f,
        crouchHeld = false,
        grounded = true,
        clearanceAboveFeet = 1.1f,
      ),
      horizontalVelocity = 0f,
      dt = 1f / 60f,
    )
    assertEquals(BodyStance.CROUCHING, result.state.stance)
    assertTrue(result.colliderHeight <= TraversalTuning.CROUCH_HEIGHT)
  }

  @Test
  fun completedSlideDoesNotRestartOnTheSameFrame() {
    val previous = TraversalState(
      stance = BodyStance.SLIDING,
      action = TraversalAction.SLIDE,
      actionTime = TraversalTuning.SLIDE_DURATION - 0.01f,
      slideSpeed = 7f,
      colliderHeight = TraversalTuning.SLIDE_HEIGHT,
    )
    val result = TraversalController.step(
      previous = previous,
      input = TraversalInput(moveX = 1f, sprintHeld = true, crouchHeld = true),
      horizontalVelocity = 7f,
      dt = 0.02f,
    )
    assertEquals(TraversalAction.NONE, result.state.action)
    assertTrue(result.state.cooldown > 0f)
  }

  @Test
  fun slideLaunchPreservesApproachDirectionAndMomentum() {
    assertEquals(6.48f, TraversalController.slideEntryVelocity(6f, false), 0.0001f)
    assertEquals(-6.48f, TraversalController.slideEntryVelocity(-6f, true), 0.0001f)
  }

  @Test
  fun slideLaunchUsesFacingWhenNearlyStationaryAndCapsSpeed() {
    assertEquals(-TraversalTuning.SLIDE_MIN_ENTRY_SPEED,
      TraversalController.slideEntryVelocity(0.1f, false), 0.0001f)
    assertEquals(TraversalTuning.SLIDE_MAX_SPEED,
      TraversalController.slideEntryVelocity(20f, true), 0.0001f)
  }

  @Test
  fun slideRequiresActualRunningMomentum() {
    assertTrue(!TraversalController.canEnterSlide(2.5f))
    assertTrue(!TraversalController.canEnterSlide(-4.39f))
    assertTrue(TraversalController.canEnterSlide(TraversalTuning.SLIDE_MIN_ENTRY_SPEED))
    assertTrue(TraversalController.canEnterSlide(-5.2f))
  }

  @Test
  fun wallRunRequiresContactSprintAndMinimumSpeed() {
    val input = TraversalInput(moveX = 1f, sprintHeld = true, wallContact = true)
    assertEquals(TraversalAction.WALL_RUN, TraversalController.selectAction(input, speed = 5f))
    assertEquals(TraversalAction.NONE, TraversalController.selectAction(input, speed = 3.5f))
    assertEquals(TraversalAction.NONE,
      TraversalController.selectAction(input.copy(wallContact = false), speed = 5f))
  }

  @Test
  fun wallJumpAndAirborneLedgeGrabAreContextual() {
    assertEquals(
      TraversalAction.WALL_JUMP,
      TraversalController.selectAction(
        TraversalInput(moveX = 0f, grounded = false, wallContact = true, jumpPressed = true),
      ),
    )
    assertEquals(
      TraversalAction.LEDGE_GRAB,
      TraversalController.selectAction(
        TraversalInput(moveX = 0f, grounded = false, ledgeAvailable = true),
      ),
    )
  }

}
