package com.example.game.renderer

import org.junit.Assert.assertEquals
import org.junit.Test

class GameTextureLibraryTest {
  @Test fun textureCatalogContainsOneHundredMaterials() {
    assertEquals(100, GameTextureLibrary.TEXTURE_COUNT)
  }
}
