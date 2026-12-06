package com.example.game.renderer

import com.example.game.model.PlayerState
import org.junit.Assert.assertTrue
import org.junit.Test

class StickmanRestPoseTest {
  @Test
  fun seatedPoseKeepsPelvisAboveLyingPose() {
    val seated = StickmanRig.poseForPlayer(
      state = PlayerState.REST_SIT,
      t = 0.4f,
      vx = 0f,
      vy = 0f,
    )
    val lying = StickmanRig.poseForPlayer(
      state = PlayerState.REST_LYING,
      t = 0.4f,
      vx = 0f,
      vy = 0f,
    )
    assertTrue(seated.hipY > lying.hipY)
    assertTrue(seated.clampFeetToGround)
    assertTrue(lying.clampFeetToGround)
  }
}
